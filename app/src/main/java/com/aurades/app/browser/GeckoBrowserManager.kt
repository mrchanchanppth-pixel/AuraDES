package com.aurades.app.browser

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import org.mozilla.geckoview.WebResponse
import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure, unit-testable download metadata extractor & Android [DownloadManager] bridge
 * for GeckoView [GeckoSession.ContentDelegate.onExternalResponse].
 */
object GeckoDownloadHelper {

    data class DownloadSpec(
        val url: String,
        val fileName: String,
        val mimeType: String
    )

    fun extractDownloadSpec(
        uri: String,
        headers: Map<String, String>
    ): DownloadSpec? {
        val trimmedUrl = uri.trim()
        val lower = trimmedUrl.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null

        val contentDisposition = headers.entries.firstOrNull {
            it.key.equals("content-disposition", ignoreCase = true)
        }?.value
        val rawContentType = headers.entries.firstOrNull {
            it.key.equals("content-type", ignoreCase = true)
        }?.value

        val mimeType = rawContentType
            ?.substringBefore(';')
            ?.trim()
            ?.takeIf { it.contains('/') }
            ?: "application/octet-stream"

        val fileName = sanitizeFileName(
            extractFilenameFromContentDisposition(contentDisposition)
                ?: extractFilenameFromUrl(trimmedUrl)
                ?: "download"
        )

        return DownloadSpec(
            url = trimmedUrl,
            fileName = fileName,
            mimeType = mimeType
        )
    }

    fun extractFilenameFromContentDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null

        val utf8Match = Regex("""filename\*\s*=\s*(?:UTF-8''|utf-8'')([^;]+)""")
            .find(header)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
            ?.trim('"')
        if (!utf8Match.isNullOrBlank()) {
            return try {
                URLDecoder.decode(utf8Match, "UTF-8")
            } catch (_: Exception) {
                utf8Match
            }
        }

        val plainMatch = Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE)
            .find(header)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
        return plainMatch?.takeIf { it.isNotBlank() }
    }

    fun extractFilenameFromUrl(url: String): String? {
        return try {
            val path = URI(url).path ?: return null
            val lastSegment = path.substringAfterLast('/').trim()
            if (lastSegment.isBlank()) null else URLDecoder.decode(lastSegment, "UTF-8")
        } catch (_: Exception) {
            url.substringBefore('?').substringBefore('#').substringAfterLast('/').takeIf { it.isNotBlank() }
        }
    }

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .replace(Regex("""[\\/:*?"<>|\r\n]"""), "_")
            .trim()
            .trim('.', '_')
        return cleaned.ifBlank { "download" }.take(120)
    }

    fun enqueueSystemDownload(context: Context, response: WebResponse): Boolean {
        val spec = extractDownloadSpec(response.uri, response.headers) ?: return false
        return try {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                ?: return false
            val request = DownloadManager.Request(Uri.parse(spec.url)).apply {
                setTitle(spec.fileName)
                setMimeType(spec.mimeType)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, spec.fileName)
                allowScanningByMediaScanner()
            }
            dm.enqueue(request)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openSystemDownloadsViewer(context: Context): Boolean {
        return try {
            val intent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * Process-wide singleton managing the pre-warmed Mozilla [GeckoRuntime], bundled uBlock Origin
 * (`uBlock0@raymondhill.net`) WebExtension, built-in Custom JS bridge (`aurapod-userscript@aurades.app`),
 * optional `.xpi` installation, and storage/cache cleanup.
 *
 * GeckoView plays media natively through Android's standard audio pipeline so AuraPod Pro's
 * active DSP (`Natural`, `3D Spatial`, `AI Adaptive`, `Sub-Bass 3D`) enhances all browser audio
 * automatically without any audio controls inside the Browser UI.
 */
object GeckoBrowserManager {

    const val UBLOCK_EXTENSION_ID = "uBlock0@raymondhill.net"
    const val UBLOCK_ASSET_DIR = "extensions/ublock"
    const val UBLOCK_ASSET_URI = "resource://android/assets/extensions/ublock/"

    const val USERSCRIPT_EXTENSION_ID = "aurapod-userscript@aurades.app"
    const val USERSCRIPT_ASSET_URI = "resource://android/assets/extensions/aurapod-userscript/"
    const val USERSCRIPT_NATIVE_APP = "aurapod_js"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val extensionsBootstrapped = AtomicBoolean(false)
    private val activePorts = Collections.newSetFromMap(ConcurrentHashMap<WebExtension.Port, Boolean>())

    @Volatile
    private var runtimeInstance: GeckoRuntime? = null

    @Volatile
    private var userScriptExtension: WebExtension? = null

    @Volatile
    private var activeCustomJsCode: String = ""

    @Volatile
    private var uBlockInstalled: Boolean = false

    fun isUBlockReady(): Boolean = uBlockInstalled

    /**
     * Silently pre-warms the singleton [GeckoRuntime] and installs uBlock Origin + the Custom JS
     * bridge on app launch so ad-blocking is active immediately when the user opens Browser.
     */
    fun prewarm(context: Context) {
        val appContext = context.applicationContext
        if (Looper.myLooper() == Looper.getMainLooper()) {
            getOrCreateRuntime(appContext)
        } else {
            mainHandler.post {
                try {
                    getOrCreateRuntime(appContext)
                } catch (_: Exception) {
                    // Protect startup against OEM WebView/GeckoView init edge cases
                }
            }
        }
    }

    @Synchronized
    fun getOrCreateRuntime(context: Context): GeckoRuntime {
        runtimeInstance?.let { return it }

        val appContext = context.applicationContext
        val settings = GeckoRuntimeSettings.Builder()
            .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_DARK)
            .loginAutofillEnabled(true)
            .extensionsProcessEnabled(true)
            .extensionsWebAPIEnabled(true)
            .globalPrivacyControlEnabled(true)
            .javaScriptEnabled(true)
            .automaticFontSizeAdjustment(true)
            .consoleOutput(false)
            .build()

        val runtime = GeckoRuntime.create(appContext, settings)
        runtimeInstance = runtime
        installAutoGrantPromptDelegate(runtime)
        bootstrapBuiltInExtensions(appContext, runtime)
        return runtime
    }

    fun createSession(
        desktopMode: Boolean,
        backgroundAudioEnabled: Boolean
    ): GeckoSession {
        val sessionSettings = GeckoSessionSettings.Builder()
            .usePrivateMode(false)
            .allowJavascript(true)
            .useTrackingProtection(true)
            .suspendMediaWhenInactive(!backgroundAudioEnabled)
            .userAgentMode(
                if (desktopMode) {
                    GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                } else {
                    GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                }
            )
            .viewportMode(
                if (desktopMode) {
                    GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                } else {
                    GeckoSessionSettings.VIEWPORT_MODE_MOBILE
                }
            )
            .build()
        return GeckoSession(sessionSettings)
    }

    fun attachUserScriptBridge(session: GeckoSession) {
        val ext = userScriptExtension ?: return
        try {
            session.webExtensionController.setMessageDelegate(
                ext,
                userScriptMessageDelegate,
                USERSCRIPT_NATIVE_APP
            )
        } catch (_: Exception) {
            // Extension bridge optional if runtime not ready
        }
    }

    fun setCustomJsCode(code: String, executeImmediately: Boolean) {
        activeCustomJsCode = code
        if (executeImmediately && code.isNotBlank()) {
            broadcastCustomJs(code)
        }
    }

    fun clearCacheOnly() {
        val runtime = runtimeInstance ?: return
        mainHandler.post {
            try {
                runtime.storageController.clearData(StorageController.ClearFlags.ALL_CACHES)
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    fun clearCacheAndCookies() {
        val runtime = runtimeInstance ?: return
        mainHandler.post {
            try {
                runtime.storageController.clearData(StorageController.ClearFlags.ALL)
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    /**
     * Copies a user-selected `.xpi` extension document to app-private storage and installs it
     * via [WebExtensionController.install], auto-granting permissions via our [PromptDelegate].
     */
    fun installXpiFromUri(
        context: Context,
        documentUri: Uri,
        onResult: (success: Boolean, extensionName: String?) -> Unit
    ) {
        val appContext = context.applicationContext
        val runtime = try {
            getOrCreateRuntime(appContext)
        } catch (_: Exception) {
            onResult(false, null)
            return
        }

        try {
            val extDir = File(appContext.filesDir, "extensions").apply { mkdirs() }
            val targetFile = File(extDir, "user_ext_${System.currentTimeMillis()}.xpi")
            appContext.contentResolver.openInputStream(documentUri)?.use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: run {
                onResult(false, null)
                return
            }

            if (!targetFile.exists() || targetFile.length() <= 0L) {
                onResult(false, null)
                return
            }

            val fileUri = Uri.fromFile(targetFile).toString()
            runtime.webExtensionController.install(fileUri).accept(
                { ext ->
                    onResult(ext != null, ext?.metaData?.name)
                },
                {
                    onResult(false, null)
                }
            )
        } catch (_: Exception) {
            onResult(false, null)
        }
    }

    private fun installAutoGrantPromptDelegate(runtime: GeckoRuntime) {
        runtime.webExtensionController.promptDelegate = object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<out String>,
                origins: Array<out String>
            ): GeckoResult<WebExtension.PermissionPromptResponse> {
                return GeckoResult.fromValue(
                    WebExtension.PermissionPromptResponse(
                        true, // isPermissionsGranted
                        true  // isPrivateModeGranted
                    )
                )
            }

            override fun onOptionalPrompt(
                extension: WebExtension,
                permissions: Array<out String>,
                origins: Array<out String>
            ): GeckoResult<AllowOrDeny> {
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onUpdatePrompt(
                currentlyInstalled: WebExtension,
                updatedExtension: WebExtension,
                newPermissions: Array<out String>,
                newOrigins: Array<out String>
            ): GeckoResult<AllowOrDeny> {
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }
        }
    }

    private fun bootstrapBuiltInExtensions(context: Context, runtime: GeckoRuntime) {
        if (!extensionsBootstrapped.compareAndSet(false, true)) return

        // 1. Pre-warm uBlock Origin if bundled in assets/extensions/ublock/
        if (assetExists(context, "$UBLOCK_ASSET_DIR/manifest.json")) {
            try {
                runtime.webExtensionController
                    .ensureBuiltIn(UBLOCK_ASSET_URI, UBLOCK_EXTENSION_ID)
                    .accept(
                        { ext ->
                            uBlockInstalled = ext != null
                        },
                        {
                            uBlockInstalled = false
                        }
                    )
            } catch (_: Exception) {
                uBlockInstalled = false
            }
        }

        // 2. Install lightweight built-in Custom JS bridge WebExtension
        if (assetExists(context, "extensions/aurapod-userscript/manifest.json")) {
            try {
                runtime.webExtensionController
                    .ensureBuiltIn(USERSCRIPT_ASSET_URI, USERSCRIPT_EXTENSION_ID)
                    .accept(
                        { ext ->
                            if (ext != null) {
                                userScriptExtension = ext
                                try {
                                    ext.setMessageDelegate(
                                        userScriptMessageDelegate,
                                        USERSCRIPT_NATIVE_APP
                                    )
                                } catch (_: Exception) {
                                    // Session-level attach handles fallback
                                }
                            }
                        },
                        {
                            // Optional bridge
                        }
                    )
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    private val userScriptMessageDelegate = object : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            activePorts.add(port)
            port.setDelegate(object : WebExtension.PortDelegate {
                override fun onPortMessage(message: Any, port: WebExtension.Port) {
                    val code = activeCustomJsCode
                    if (code.isNotBlank()) {
                        postJsToPort(port, code)
                    }
                }

                override fun onDisconnect(port: WebExtension.Port) {
                    activePorts.remove(port)
                }
            })
            val code = activeCustomJsCode
            if (code.isNotBlank()) {
                postJsToPort(port, code)
            }
        }

        override fun onMessage(
            nativeApp: String,
            message: Any,
            sender: WebExtension.MessageSender
        ): GeckoResult<Any>? {
            val code = activeCustomJsCode
            if (code.isBlank()) return null
            val payload = JSONObject().put("code", code)
            return GeckoResult.fromValue(payload)
        }
    }

    private fun broadcastCustomJs(code: String) {
        mainHandler.post {
            activePorts.forEach { port ->
                postJsToPort(port, code)
            }
        }
    }

    private fun postJsToPort(port: WebExtension.Port, code: String) {
        try {
            val payload = JSONObject()
                .put("type", "RUN_USER_JS")
                .put("code", code)
            port.postMessage(payload)
        } catch (_: Exception) {
            activePorts.remove(port)
        }
    }

    private fun assetExists(context: Context, assetPath: String): Boolean {
        return try {
            context.assets.open(assetPath).use { true }
        } catch (_: Exception) {
            false
        }
    }
}
