package com.aurades.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import com.aurades.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

object UpdateManager {

    const val GITHUB_LATEST_RELEASE_URL =
        "https://api.github.com/repos/mrchanchanppth-pixel/AuraDES/releases/latest"

    const val TRUSTED_APK_URL_PREFIX =
        "https://github.com/mrchanchanppth-pixel/AuraDES/releases/download/"

    private const val TRUSTED_APK_PATH_PREFIX =
        "/mrchanchanppth-pixel/AuraDES/releases/download/"

    private val TRUSTED_REDIRECT_HOSTS = setOf(
        "release-assets.githubusercontent.com",
        "objects.githubusercontent.com",
        "github-releases.githubusercontent.com"
    )

    private const val MAX_TRUSTED_REDIRECTS = 3
    private const val UPDATE_APK_FILENAME = "AuraPodPro-update.apk"

    // Strict clients with automatic redirects disabled so every redirect hop is explicitly verified
    private val apiHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val downloadHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    /**
     * Strictly verifies that the initial APK download URL is served over HTTPS from the exact
     * official AuraDES GitHub Releases path with no path traversal or embedded credentials.
     */
    fun isTrustedDownloadUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith(TRUSTED_APK_URL_PREFIX)) return false
        if (trimmed.contains("..") || trimmed.contains("\\")) return false

        val parsed = trimmed.toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps) return false
        if (!parsed.host.equals("github.com", ignoreCase = true)) return false
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
        if (!parsed.encodedPath.startsWith(TRUSTED_APK_PATH_PREFIX)) return false
        if (!parsed.encodedPath.endsWith(".apk", ignoreCase = true)) return false

        return true
    }

    /**
     * Verifies redirect targets emitted by GitHub Releases (e.g., 302 to GitHub's signed CDN).
     * Blocks HTTP downgrades, arbitrary external hosts, and subdomain spoofing.
     */
    fun isTrustedRedirectUrl(url: String): Boolean {
        val trimmed = url.trim()
        val parsed = trimmed.toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps) return false
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false

        val host = parsed.host.lowercase()
        return isTrustedDownloadUrl(trimmed) || host in TRUSTED_REDIRECT_HOSTS
    }

    /**
     * Compares two semantic version strings (with optional leading 'v' and optional pre-release suffix).
     * Returns > 0 if [remoteTag] is newer than [currentVersionName], 0 if equal, < 0 if older.
     * Returns null if either version cannot be parsed safely.
     */
    fun compareSemanticVersions(remoteTag: String, currentVersionName: String): Int? {
        val remote = parseSemVer(remoteTag) ?: return null
        val current = parseSemVer(currentVersionName) ?: return null

        val maxLen = maxOf(remote.core.size, current.core.size)
        for (i in 0 until maxLen) {
            val r = remote.core.getOrElse(i) { 0 }
            val c = current.core.getOrElse(i) { 0 }
            if (r != c) return r.compareTo(c)
        }

        // Stable release (no pre-release suffix) is newer than pre-release of the same core version
        return when {
            remote.preRelease == null && current.preRelease != null -> 1
            remote.preRelease != null && current.preRelease == null -> -1
            remote.preRelease != null && current.preRelease != null ->
                remote.preRelease.compareTo(current.preRelease)
            else -> 0
        }
    }

    fun isNewerVersion(remoteTag: String, currentVersionName: String): Boolean {
        return (compareSemanticVersions(remoteTag, currentVersionName) ?: 0) > 0
    }

    private data class ParsedSemVer(
        val core: List<Int>,
        val preRelease: String?
    )

    private fun parseSemVer(raw: String): ParsedSemVer? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isEmpty()) return null

        val withoutBuild = cleaned.substringBefore("+")
        val dashIdx = withoutBuild.indexOf('-')
        val corePart = if (dashIdx >= 0) withoutBuild.substring(0, dashIdx) else withoutBuild
        val preRelease = if (dashIdx >= 0) {
            withoutBuild.substring(dashIdx + 1).takeIf { it.isNotBlank() }
        } else {
            null
        }

        val segments = corePart.split('.')
        if (segments.isEmpty()) return null

        val numbers = mutableListOf<Int>()
        for (segment in segments) {
            val parsed = segment.toIntOrNull() ?: return null
            if (parsed < 0) return null
            numbers.add(parsed)
        }
        return ParsedSemVer(core = numbers, preRelease = preRelease)
    }

    /**
     * Parses a GitHub Releases API `/releases/latest` JSON payload, enforces trusted APK URL
     * validation, and prefers signed release APKs over debug APKs when multiple assets exist.
     */
    fun parseLatestReleaseJson(rawJson: String): UpdateInfo? {
        return try {
            val json = JSONObject(rawJson)
            if (json.optBoolean("draft", false)) return null

            val tagName = json.optString("tag_name", "").trim()
            if (tagName.isEmpty() || parseSemVer(tagName) == null) return null

            val normalizedVersion = tagName.removePrefix("v").removePrefix("V")
            val releaseNotes = json.optString("body", "").trim()
            val assets = json.optJSONArray("assets") ?: return null

            var preferredReleaseAsset: Pair<String, String>? = null
            var fallbackTrustedApkAsset: Pair<String, String>? = null

            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name", "").trim()
                val downloadUrl = asset.optString("browser_download_url", "").trim()

                if (!assetName.endsWith(".apk", ignoreCase = true)) continue
                if (!isTrustedDownloadUrl(downloadUrl)) continue

                if (fallbackTrustedApkAsset == null) {
                    fallbackTrustedApkAsset = assetName to downloadUrl
                }
                if (!assetName.contains("debug", ignoreCase = true) && preferredReleaseAsset == null) {
                    preferredReleaseAsset = assetName to downloadUrl
                }
            }

            val selected = preferredReleaseAsset ?: fallbackTrustedApkAsset ?: return null

            UpdateInfo(
                tagName = tagName,
                latestVersionName = normalizedVersion,
                apkDownloadUrl = selected.second,
                releaseNotes = releaseNotes,
                assetName = selected.first
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun checkForUpdate(
        currentVersionName: String = BuildConfig.VERSION_NAME,
        endpointUrl: String = GITHUB_LATEST_RELEASE_URL
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val parsedEndpoint = endpointUrl.toHttpUrlOrNull()
            if (parsedEndpoint == null || !parsedEndpoint.isHttps ||
                !parsedEndpoint.host.equals("api.github.com", ignoreCase = true)
            ) {
                return@withContext UpdateCheckResult.NetworkError("Untrusted update endpoint blocked")
            }

            val request = Request.Builder()
                .url(parsedEndpoint)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "AuraPodPro-Android/$currentVersionName")
                .header("Cache-Control", "no-cache")
                .get()
                .build()

            apiHttpClient.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@withContext UpdateCheckResult.UpToDate(currentVersionName)
                }
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.NetworkError(
                        "GitHub API returned HTTP ${response.code}"
                    )
                }

                val body = response.body?.string().orEmpty()
                val parsed = parseLatestReleaseJson(body)
                    ?: return@withContext UpdateCheckResult.UpToDate(currentVersionName)

                if (isNewerVersion(parsed.tagName, currentVersionName)) {
                    UpdateCheckResult.UpdateAvailable(parsed)
                } else {
                    UpdateCheckResult.UpToDate(currentVersionName)
                }
            }
        } catch (e: Exception) {
            UpdateCheckResult.NetworkError(e.localizedMessage ?: "Network unavailable")
        }
    }

    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (percent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            // Security Gate 1: Reject any URL that does not strictly match our GitHub Releases path
            if (!isTrustedDownloadUrl(apkUrl)) {
                return@withContext Result.failure(
                    SecurityException("Blocked untrusted APK download URL")
                )
            }

            val targetDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: context.cacheDir
            if (!targetDir.exists()) {
                targetDir.mkdirs()
            }

            val partFile = File(targetDir, "$UPDATE_APK_FILENAME.part")
            val finalFile = File(targetDir, UPDATE_APK_FILENAME)
            if (partFile.exists()) partFile.delete()

            // Security Gate 2: Manually validate every redirect hop over HTTPS against GitHub CDN allowlist
            val finalResponse = executeWithVerifiedRedirects(apkUrl)
                ?: return@withContext Result.failure(
                    SecurityException("Too many redirects while downloading update")
                )

            finalResponse.use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Download failed (HTTP ${response.code})")
                    )
                }

                val body = response.body
                    ?: return@withContext Result.failure(
                        IllegalStateException("Empty download response")
                    )

                val totalBytes = body.contentLength()
                var downloadedBytes = 0L
                var lastReportedPercent = -1
                var lastReportTime = 0L

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val bytesRead = input.read(buffer)
                            if (bytesRead == -1) break
                            output.write(buffer, 0, bytesRead)
                            downloadedBytes += bytesRead

                            val percent = if (totalBytes > 0L) {
                                ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                -1
                            }

                            val now = System.currentTimeMillis()
                            if (percent != lastReportedPercent || now - lastReportTime >= 120L) {
                                lastReportedPercent = percent
                                lastReportTime = now
                                onProgress(percent, downloadedBytes, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }

                // Security Gate 3: Verify downloaded payload is a valid ZIP/APK archive ("PK\x03\x04")
                if (downloadedBytes <= 4L || !hasValidApkSignature(partFile)) {
                    partFile.delete()
                    return@withContext Result.failure(
                        SecurityException("Downloaded file failed APK integrity verification")
                    )
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }

                onProgress(100, downloadedBytes, if (totalBytes > 0) totalBytes else downloadedBytes)
                Result.success(finalFile)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun executeWithVerifiedRedirects(initialUrl: String): Response? {
        var currentUrl = initialUrl
        for (hop in 0..MAX_TRUSTED_REDIRECTS) {
            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "AuraPodPro-Android/${BuildConfig.VERSION_NAME}")
                .header("Cache-Control", "no-cache")
                .get()
                .build()

            val response = downloadHttpClient.newCall(request).execute()
            if (response.code in setOf(301, 302, 303, 307, 308)) {
                val locationHeader = response.header("Location")
                val resolvedUrl = locationHeader?.let { response.request.url.resolve(it)?.toString() }
                response.close()

                if (resolvedUrl.isNullOrBlank() || !isTrustedRedirectUrl(resolvedUrl)) {
                    throw SecurityException("Blocked untrusted redirect destination")
                }
                currentUrl = resolvedUrl
            } else {
                return response
            }
        }
        return null
    }

    private fun hasValidApkSignature(file: File): Boolean {
        return try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                val read = fis.read(header)
                read == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        } catch (_: Exception) {
            false
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun createInstallPermissionIntent(context: Context): Intent {
        return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> {
        return try {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${BuildConfig.APPLICATION_ID}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
