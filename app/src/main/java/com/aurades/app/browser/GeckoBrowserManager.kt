package com.aurades.app.browser

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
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
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Immutable UI model representing an installed GeckoView WebExtension displayed in the
 * Kiwi-style Extensions Manager.
 */
data class InstalledExtensionInfo(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val enabled: Boolean,
    val isBuiltIn: Boolean,
    val optionsPageUrl: String?,
    val iconBitmap: Bitmap? = null
) {
    val isUBlockOrigin: Boolean
        get() = id.equals(GeckoBrowserManager.UBLOCK_EXTENSION_ID, ignoreCase = true)

    val canRemove: Boolean
        get() = !isBuiltIn && !isUBlockOrigin
}

/**
 * Pure, unit-testable filtering and sorting rules for the Kiwi-style Extensions Manager.
 */
object GeckoExtensionFilter {
    fun filterAndSortForUser(raw: List<InstalledExtensionInfo>): List<InstalledExtensionInfo> {
        return raw
            .filterNot { it.id.equals(GeckoBrowserManager.DEVTOOLS_EXTENSION_ID, ignoreCase = true) }
            .sortedWith(
                compareByDescending<InstalledExtensionInfo> { it.isUBlockOrigin }
                    .thenBy { it.name.lowercase() }
            )
    }
}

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
                @Suppress("DEPRECATION")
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
 * (`uBlock0@raymondhill.net`), built-in offline Eruda DevTools bridge (`aurapod-devtools@aurades.app`),
 * Kiwi-style Extensions Manager operations (`list`, `enable`, `disable`, `update`, `uninstall`,
 * `.xpi`/`.zip` install, SAF `Load unpacked` bundling), remote debugging toggle, and cache/cookie clearing.
 *
 * GeckoView routes audio natively through Android's standard media pipeline so AuraPod Pro's
 * active DSP (`Natural`, `3D Spatial`, `AI Adaptive`, `Sub-Bass 3D`) enhances browser playback
 * automatically with zero audio controls inside the Browser UI.
 */
object GeckoBrowserManager {

    const val UBLOCK_EXTENSION_ID = "uBlock0@raymondhill.net"
    const val UBLOCK_ASSET_DIR = "extensions/ublock"
    const val UBLOCK_ASSET_URI = "resource://android/assets/extensions/ublock/"

    const val DEVTOOLS_EXTENSION_ID = "aurapod-devtools@aurades.app"
    const val DEVTOOLS_ASSET_DIR = "extensions/aurapod-devtools"
    const val DEVTOOLS_ASSET_URI = "resource://android/assets/extensions/aurapod-devtools/"
    const val DEVTOOLS_NATIVE_APP = "aurapod_devtools"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val extensionsBootstrapped = AtomicBoolean(false)
    private val devToolsPorts = Collections.newSetFromMap(ConcurrentHashMap<WebExtension.Port, Boolean>())
    private val extensionRefById = ConcurrentHashMap<String, WebExtension>()

    @Volatile
    private var runtimeInstance: GeckoRuntime? = null

    @Volatile
    private var devToolsExtension: WebExtension? = null

    @Volatile
    private var devToolsActive: Boolean = false

    @Volatile
    private var developerModeEnabled: Boolean = false

    @Volatile
    private var uBlockInstalled: Boolean = false

    fun isUBlockReady(): Boolean = uBlockInstalled

    fun isDevToolsActive(): Boolean = devToolsActive

    /**
     * Silently pre-warms the singleton [GeckoRuntime] and installs uBlock Origin + the offline
     * Eruda DevTools WebExtension on app launch so ad-blocking is active immediately.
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
            .webFontsEnabled(true)
            .doubleTapZoomingEnabled(true)
            .automaticFontSizeAdjustment(true)
            .remoteDebuggingEnabled(developerModeEnabled)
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

    fun attachDevToolsBridge(session: GeckoSession) {
        val ext = devToolsExtension ?: return
        try {
            session.webExtensionController.setMessageDelegate(
                ext,
                devToolsMessageDelegate,
                DEVTOOLS_NATIVE_APP
            )
        } catch (_: Exception) {
            // Optional if runtime still initializing
        }
    }

    /**
     * Toggles live remote USB debugging (`runtime.settings.setRemoteDebuggingEnabled`)
     * whenever the user flips `Developer mode` inside the Extensions Manager.
     */
    fun setDeveloperModeEnabled(context: Context, enabled: Boolean) {
        developerModeEnabled = enabled
        mainHandler.post {
            try {
                val runtime = runtimeInstance ?: getOrCreateRuntime(context)
                runtime.settings.setRemoteDebuggingEnabled(enabled)
            } catch (_: Exception) {
                // Ignore if runtime unavailable
            }
        }
    }

    /**
     * Toggles the bundled offline Eruda Developer Tools panel (Console, Network, Elements, Storage)
     * across active pages and dynamically enables/disables CSP stripping only while active.
     */
    fun setDevToolsEnabled(enabled: Boolean) {
        devToolsActive = enabled
        broadcastDevToolsState(enabled)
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

    // --- Kiwi-Style Extensions Manager Operations ---

    fun listUserExtensions(
        context: Context,
        onResult: (List<InstalledExtensionInfo>) -> Unit
    ) {
        val runtime = try {
            getOrCreateRuntime(context)
        } catch (_: Exception) {
            mainHandler.post { onResult(emptyList()) }
            return
        }

        try {
            runtime.webExtensionController.list().accept(
                { extensions ->
                    val all = extensions.orEmpty()
                    extensionRefById.clear()
                    all.forEach { ext -> extensionRefById[ext.id] = ext }

                    val visible = all.filterNot {
                        it.id.equals(DEVTOOLS_EXTENSION_ID, ignoreCase = true)
                    }
                    if (visible.isEmpty()) {
                        mainHandler.post { onResult(emptyList()) }
                        return@accept
                    }

                    val collected = Collections.synchronizedList(mutableListOf<InstalledExtensionInfo>())
                    val remaining = AtomicInteger(visible.size)

                    fun finishOne(info: InstalledExtensionInfo) {
                        collected.add(info)
                        if (remaining.decrementAndGet() == 0) {
                            val sorted = GeckoExtensionFilter.filterAndSortForUser(collected.toList())
                            mainHandler.post { onResult(sorted) }
                        }
                    }

                    visible.forEach { ext ->
                        val meta = ext.metaData
                        val fallbackName = if (ext.id.equals(UBLOCK_EXTENSION_ID, ignoreCase = true)) {
                            "uBlock Origin"
                        } else {
                            ext.id
                        }
                        val baseInfo = InstalledExtensionInfo(
                            id = ext.id,
                            name = meta.name?.takeIf { it.isNotBlank() } ?: fallbackName,
                            version = meta.version?.takeIf { it.isNotBlank() } ?: "1.0",
                            description = meta.description?.takeIf { it.isNotBlank() } ?: "",
                            enabled = meta.enabled,
                            isBuiltIn = ext.isBuiltIn,
                            optionsPageUrl = meta.optionsPageUrl?.takeIf { it.isNotBlank() },
                            iconBitmap = null
                        )
                        try {
                            meta.icon.getBitmap(96).accept(
                                { bmp -> finishOne(baseInfo.copy(iconBitmap = bmp)) },
                                { finishOne(baseInfo) }
                            )
                        } catch (_: Exception) {
                            finishOne(baseInfo)
                        }
                    }
                },
                {
                    mainHandler.post { onResult(emptyList()) }
                }
            )
        } catch (_: Exception) {
            mainHandler.post { onResult(emptyList()) }
        }
    }

    fun setExtensionEnabled(
        context: Context,
        extensionId: String,
        enabled: Boolean,
        onComplete: (Boolean) -> Unit
    ) {
        val runtime = try {
            getOrCreateRuntime(context)
        } catch (_: Exception) {
            mainHandler.post { onComplete(false) }
            return
        }
        val ext = extensionRefById[extensionId]
        if (ext == null) {
            mainHandler.post { onComplete(false) }
            return
        }

        val action = if (enabled) {
            runtime.webExtensionController.enable(ext, WebExtensionController.EnableSource.USER)
        } else {
            runtime.webExtensionController.disable(ext, WebExtensionController.EnableSource.USER)
        }
        action.accept(
            { updated ->
                if (updated != null) {
                    extensionRefById[updated.id] = updated
                }
                mainHandler.post { onComplete(true) }
            },
            {
                mainHandler.post { onComplete(false) }
            }
        )
    }

    fun uninstallExtension(
        context: Context,
        extensionId: String,
        onComplete: (Boolean) -> Unit
    ) {
        if (extensionId.equals(UBLOCK_EXTENSION_ID, ignoreCase = true) ||
            extensionId.equals(DEVTOOLS_EXTENSION_ID, ignoreCase = true)
        ) {
            mainHandler.post { onComplete(false) }
            return
        }
        val runtime = try {
            getOrCreateRuntime(context)
        } catch (_: Exception) {
            mainHandler.post { onComplete(false) }
            return
        }
        val ext = extensionRefById[extensionId]
        if (ext == null) {
            mainHandler.post { onComplete(false) }
            return
        }
        runtime.webExtensionController.uninstall(ext).accept(
            {
                extensionRefById.remove(extensionId)
                mainHandler.post { onComplete(true) }
            },
            {
                mainHandler.post { onComplete(false) }
            }
        )
    }

    fun updateAllExtensions(
        context: Context,
        onComplete: (checkedCount: Int, updatedCount: Int) -> Unit
    ) {
        val runtime = try {
            getOrCreateRuntime(context)
        } catch (_: Exception) {
            mainHandler.post { onComplete(0, 0) }
            return
        }

        val candidates = extensionRefById.values.filterNot {
            it.id.equals(DEVTOOLS_EXTENSION_ID, ignoreCase = true)
        }
        if (candidates.isEmpty()) {
            mainHandler.post { onComplete(0, 0) }
            return
        }

        val remaining = AtomicInteger(candidates.size)
        val updatedCount = AtomicInteger(0)

        fun stepDone(wasUpdated: Boolean) {
            if (wasUpdated) updatedCount.incrementAndGet()
            if (remaining.decrementAndGet() == 0) {
                mainHandler.post { onComplete(candidates.size, updatedCount.get()) }
            }
        }

        candidates.forEach { ext ->
            try {
                runtime.webExtensionController.update(ext).accept(
                    { updated ->
                        if (updated != null) {
                            extensionRefById[updated.id] = updated
                            stepDone(true)
                        } else {
                            stepDone(false)
                        }
                    },
                    {
                        stepDone(false)
                    }
                )
            } catch (_: Exception) {
                stepDone(false)
            }
        }
    }

    /**
     * Installs a user-selected `.xpi` or `.zip` Firefox WebExtension bundle via
     * [WebExtensionController.install], auto-granting permissions via our [PromptDelegate].
     */
    fun installXpiOrZipFromUri(
        context: Context,
        documentUri: Uri,
        onResult: (success: Boolean, extensionName: String?) -> Unit
    ) {
        val appContext = context.applicationContext
        val runtime = try {
            getOrCreateRuntime(appContext)
        } catch (_: Exception) {
            mainHandler.post { onResult(false, null) }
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
                mainHandler.post { onResult(false, null) }
                return
            }

            if (!targetFile.exists() || targetFile.length() <= 0L) {
                mainHandler.post { onResult(false, null) }
                return
            }

            val fileUri = Uri.fromFile(targetFile).toString()
            mainHandler.post {
                runtime.webExtensionController.install(fileUri).accept(
                    { ext ->
                        if (ext != null) {
                            extensionRefById[ext.id] = ext
                        }
                        onResult(ext != null, ext?.metaData?.name)
                    },
                    {
                        onResult(false, null)
                    }
                )
            }
        } catch (_: Exception) {
            mainHandler.post { onResult(false, null) }
        }
    }

    /**
     * Developer Mode "Load unpacked": packages a user-selected SAF directory containing
     * `manifest.json` into a clean `.xpi` archive in app-private storage and installs it via GeckoView.
     */
    fun installUnpackedFromTreeUri(
        context: Context,
        treeUri: Uri,
        onResult: (success: Boolean, extensionName: String?) -> Unit
    ) {
        val appContext = context.applicationContext
        val runtime = try {
            getOrCreateRuntime(appContext)
        } catch (_: Exception) {
            mainHandler.post { onResult(false, null) }
            return
        }

        try {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val extDir = File(appContext.filesDir, "extensions").apply { mkdirs() }
            val outXpi = File(extDir, "unpacked_${System.currentTimeMillis()}.xpi")
            var foundManifest = false

            ZipOutputStream(outXpi.outputStream().buffered()).use { zos ->
                fun packDirectory(parentDocId: String, relativePrefix: String) {
                    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                    val projection = arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE
                    )
                    appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                        val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                        val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                        while (cursor.moveToNext()) {
                            val childId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                            val childName = if (nameIdx >= 0) cursor.getString(nameIdx) else continue
                            val childMime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else ""
                            if (childName.isNullOrBlank()) continue
                            val entryPath = if (relativePrefix.isEmpty()) childName else "$relativePrefix/$childName"

                            if (childMime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                packDirectory(childId, entryPath)
                            } else {
                                if (entryPath.equals("manifest.json", ignoreCase = true)) {
                                    foundManifest = true
                                }
                                val fileDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                                appContext.contentResolver.openInputStream(fileDocUri)?.use { input ->
                                    zos.putNextEntry(ZipEntry(entryPath))
                                    input.copyTo(zos)
                                    zos.closeEntry()
                                }
                            }
                        }
                    }
                }
                packDirectory(rootDocId, "")
            }

            if (!foundManifest || !outXpi.exists() || outXpi.length() <= 0L) {
                outXpi.delete()
                mainHandler.post { onResult(false, null) }
                return
            }

            val fileUri = Uri.fromFile(outXpi).toString()
            mainHandler.post {
                runtime.webExtensionController.install(fileUri).accept(
                    { ext ->
                        if (ext != null) {
                            extensionRefById[ext.id] = ext
                        }
                        onResult(ext != null, ext?.metaData?.name)
                    },
                    {
                        onResult(false, null)
                    }
                )
            }
        } catch (_: Exception) {
            mainHandler.post { onResult(false, null) }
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

        // 1. Pre-warm uBlock Origin bundled in assets/extensions/ublock/
        if (assetExists(context, "$UBLOCK_ASSET_DIR/manifest.json")) {
            try {
                runtime.webExtensionController
                    .ensureBuiltIn(UBLOCK_ASSET_URI, UBLOCK_EXTENSION_ID)
                    .accept(
                        { ext ->
                            if (ext != null) {
                                extensionRefById[ext.id] = ext
                                uBlockInstalled = true
                            }
                        },
                        {
                            uBlockInstalled = false
                        }
                    )
            } catch (_: Exception) {
                uBlockInstalled = false
            }
        }

        // 2. Install built-in offline Eruda DevTools bridge WebExtension
        if (assetExists(context, "$DEVTOOLS_ASSET_DIR/manifest.json")) {
            try {
                runtime.webExtensionController
                    .ensureBuiltIn(DEVTOOLS_ASSET_URI, DEVTOOLS_EXTENSION_ID)
                    .accept(
                        { ext ->
                            if (ext != null) {
                                devToolsExtension = ext
                                try {
                                    ext.setMessageDelegate(
                                        devToolsMessageDelegate,
                                        DEVTOOLS_NATIVE_APP
                                    )
                                } catch (_: Exception) {
                                    // Session-level attach provides fallback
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

    private val devToolsMessageDelegate = object : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            devToolsPorts.add(port)
            port.setDelegate(object : WebExtension.PortDelegate {
                override fun onPortMessage(message: Any, port: WebExtension.Port) {
                    postDevToolsState(port, devToolsActive)
                }

                override fun onDisconnect(port: WebExtension.Port) {
                    devToolsPorts.remove(port)
                }
            })
            postDevToolsState(port, devToolsActive)
        }

        override fun onMessage(
            nativeApp: String,
            message: Any,
            sender: WebExtension.MessageSender
        ): GeckoResult<Any> {
            return GeckoResult.fromValue(JSONObject().put("enabled", devToolsActive))
        }
    }

    private fun broadcastDevToolsState(enabled: Boolean) {
        mainHandler.post {
            devToolsPorts.forEach { port ->
                postDevToolsState(port, enabled)
            }
        }
    }

    private fun postDevToolsState(port: WebExtension.Port, enabled: Boolean) {
        try {
            val payload = JSONObject()
                .put("type", "SET_DEVTOOLS")
                .put("enabled", enabled)
            port.postMessage(payload)
        } catch (_: Exception) {
            devToolsPorts.remove(port)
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
