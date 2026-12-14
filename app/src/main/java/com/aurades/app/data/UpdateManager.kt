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
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

object UpdateManager {

    const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/mrchanchanppth-pixel/AuraDES/main/version.json"

    private const val UPDATE_APK_FILENAME = "AuraPodPro-update.apk"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun isUpdateAvailable(latestVersionCode: Int, currentVersionCode: Int): Boolean {
        return latestVersionCode > currentVersionCode
    }

    fun parseVersionJson(rawJson: String): UpdateInfo? {
        return try {
            val json = JSONObject(rawJson)
            val versionCode = json.optInt("latestVersionCode", -1)
            val versionName = json.optString("latestVersionName", "").trim()
            val apkUrl = json.optString("apkDownloadUrl", "").trim()
            val releaseNotes = json.optString("releaseNotes", "").trim()

            if (versionCode <= 0 || versionName.isEmpty() || apkUrl.isEmpty()) {
                null
            } else {
                UpdateInfo(
                    latestVersionCode = versionCode,
                    latestVersionName = versionName,
                    apkDownloadUrl = apkUrl,
                    releaseNotes = releaseNotes
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun checkForUpdate(
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        currentVersionName: String = BuildConfig.VERSION_NAME,
        endpointUrl: String = VERSION_JSON_URL
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(endpointUrl)
                .header("Cache-Control", "no-cache")
                .header("Accept", "application/json")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.NetworkError(
                        "Server returned HTTP ${response.code}"
                    )
                }

                val body = response.body?.string().orEmpty()
                val parsed = parseVersionJson(body)
                    ?: return@withContext UpdateCheckResult.NetworkError(
                        "Invalid update manifest format"
                    )

                if (isUpdateAvailable(parsed.latestVersionCode, currentVersionCode)) {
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
            val targetDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: context.cacheDir
            if (!targetDir.exists()) {
                targetDir.mkdirs()
            }

            val partFile = File(targetDir, "$UPDATE_APK_FILENAME.part")
            val finalFile = File(targetDir, UPDATE_APK_FILENAME)
            if (partFile.exists()) partFile.delete()

            val request = Request.Builder()
                .url(apkUrl)
                .header("Cache-Control", "no-cache")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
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

                if (downloadedBytes <= 0L) {
                    partFile.delete()
                    return@withContext Result.failure(
                        IllegalStateException("Downloaded APK file is empty")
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
