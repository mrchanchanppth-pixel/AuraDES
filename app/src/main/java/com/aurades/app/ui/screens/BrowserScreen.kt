package com.aurades.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aurades.app.browser.GeckoBrowserManager
import com.aurades.app.browser.GeckoDownloadHelper
import com.aurades.app.browser.WebsiteFavicon
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.BrowserBookmarkCodec
import com.aurades.app.data.BrowserHistoryCodec
import com.aurades.app.data.BrowserHistoryEntry
import com.aurades.app.ui.components.IosAmbientGlassBackdrop
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosNavigationBar
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette
import kotlinx.coroutines.delay
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebResponse

/**
 * Isolated mutable state holder for live browser navigation/progress so rapid progress or URL
 * updates recompose only [BrowserTopToolbar] and NEVER recompose the hardware-accelerated
 * [GeckoSurfaceHost] during 60-120fps scrolling.
 */
@Stable
private class BrowserTabState {
    var activeUrl by mutableStateOf<String?>(null)
    var urlInput by mutableStateOf("")
    var currentPageTitle by mutableStateOf("")
    var isLoading by mutableStateOf(false)
    var loadProgress by mutableIntStateOf(0)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)

    val showProgressBar: Boolean by derivedStateOf {
        isLoading && loadProgress in 1..99
    }

    val normalizedProgress: Float by derivedStateOf {
        (loadProgress / 100f).coerceIn(0f, 1f)
    }
}

/**
 * Standalone Mozilla GeckoView 133 In-App Browser optimized for 60-120fps hardware-accelerated
 * scrolling (zero blur/backdrop overdraw on the active GeckoView surface), featuring:
 * - Pre-warmed uBlock Origin ad-blocking
 * - Official brand logos & auto-cached real favicons (`BrowserHomeHub`)
 * - Kiwi Browser-style full `Extensions` Manager (`ExtensionsManagerScreen`) with `Developer mode`
 * - Desktop-style offline Eruda `Developer Tools (Inspect)` panel (`Console`, `Network`, `Elements`, `Storage`)
 * - History, Downloads (`DownloadManager`), Desktop Site, Bookmarks, Autofill, Fullscreen video,
 *   and uninterrupted background audio routed through AuraPod Pro's active DSP.
 */
@Composable
fun BrowserScreen(
    uiState: AuraPodUiState,
    isVisibleTab: Boolean,
    clearCacheSignal: Int,
    onSwitchToAuraPod: () -> Unit,
    onAddBookmark: (title: String, url: String) -> Unit,
    onRemoveBookmark: (id: String) -> Unit,
    onRecordHistory: (title: String?, url: String) -> Unit,
    onRemoveHistoryEntry: (id: String) -> Unit,
    onClearHistory: () -> Unit,
    onToggleDeveloperMode: (Boolean) -> Unit,
    onFullscreenChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findBrowserHostActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val strings = LocalAppStrings.current
    val browserStrings = strings.browser
    val palette = LocalAuraPalette.current

    val tabState = remember { BrowserTabState() }
    var isDesktopMode by remember { mutableStateOf(uiState.browserDesktopDefault) }
    var isPageFullscreen by remember { mutableStateOf(false) }
    var isActivityResumed by remember { mutableStateOf(true) }
    var isDevToolsOpen by remember { mutableStateOf(false) }

    var showHistoryOverlay by remember { mutableStateOf(false) }
    var showExtensionsManager by remember { mutableStateOf(false) }
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var statusPillMessage by remember { mutableStateOf<String?>(null) }

    var desktopDefaultSeen by remember { mutableStateOf(uiState.browserDesktopDefault) }

    fun showTransientStatus(message: String) {
        statusPillMessage = message
    }

    fun applyFullscreenChrome(enterFullscreen: Boolean) {
        isPageFullscreen = enterFullscreen
        onFullscreenChanged(enterFullscreen)
        activity?.let { act ->
            try {
                val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                if (enterFullscreen) {
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            } catch (_: Exception) {
                // Ignore on restricted windows
            }
        }
    }

    val geckoRuntime = remember(context) {
        GeckoBrowserManager.getOrCreateRuntime(context)
    }

    val geckoSession = remember(geckoRuntime) {
        GeckoBrowserManager.createSession(
            desktopMode = uiState.browserDesktopDefault,
            backgroundAudioEnabled = uiState.browserBackgroundAudio
        ).apply {
            contentDelegate = object : GeckoSession.ContentDelegate {
                override fun onTitleChange(session: GeckoSession, title: String?) {
                    val clean = title?.trim().orEmpty()
                    if (clean.isNotEmpty() && clean != "about:blank") {
                        tabState.currentPageTitle = clean
                        val currentUrl = tabState.urlInput
                        if (currentUrl.startsWith("http://") || currentUrl.startsWith("https://")) {
                            onRecordHistory(clean, currentUrl)
                        }
                    }
                }

                override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                    applyFullscreenChrome(fullScreen)
                }

                override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                    val started = GeckoDownloadHelper.enqueueSystemDownload(context, response)
                    if (started) {
                        showTransientStatus(browserStrings.browserDownloadStartedLabel)
                    }
                }
            }

            navigationDelegate = object : GeckoSession.NavigationDelegate {
                override fun onLocationChange(
                    session: GeckoSession,
                    url: String?,
                    perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                    hasUserGesture: Boolean
                ) {
                    if (!url.isNullOrBlank() && url != "about:blank") {
                        tabState.urlInput = url
                        tabState.activeUrl = url
                        if (url.startsWith("http://") || url.startsWith("https://")) {
                            onRecordHistory(tabState.currentPageTitle.takeIf { it.isNotBlank() }, url)
                        }
                    }
                }

                override fun onCanGoBack(session: GeckoSession, canGoBackNow: Boolean) {
                    tabState.canGoBack = canGoBackNow
                }

                override fun onCanGoForward(session: GeckoSession, canGoForwardNow: Boolean) {
                    tabState.canGoForward = canGoForwardNow
                }

                override fun onLoadRequest(
                    session: GeckoSession,
                    request: GeckoSession.NavigationDelegate.LoadRequest
                ): GeckoResult<AllowOrDeny> {
                    val lower = request.uri.lowercase()
                    val isAllowed = lower.startsWith("http://") ||
                        lower.startsWith("https://") ||
                        lower.startsWith("moz-extension://") ||
                        lower == "about:blank"
                    return if (isAllowed) {
                        GeckoResult.fromValue(AllowOrDeny.ALLOW)
                    } else {
                        GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                }
            }

            progressDelegate = object : GeckoSession.ProgressDelegate {
                override fun onPageStart(session: GeckoSession, url: String) {
                    if (url != "about:blank") {
                        tabState.isLoading = true
                        tabState.loadProgress = 12
                    }
                }

                override fun onProgressChange(session: GeckoSession, progress: Int) {
                    tabState.loadProgress = progress.coerceIn(0, 100)
                    if (progress >= 100) {
                        tabState.isLoading = false
                    }
                }

                override fun onPageStop(session: GeckoSession, success: Boolean) {
                    tabState.isLoading = false
                    tabState.loadProgress = 100
                }
            }

            open(geckoRuntime)
            GeckoBrowserManager.attachDevToolsBridge(this)
        }
    }

    val geckoView = remember(context, geckoSession) {
        GeckoView(context).apply {
            setBackgroundColor(AndroidColor.BLACK)
            coverUntilFirstPaint(AndroidColor.BLACK)
            setAutofillEnabled(true)
            setSession(geckoSession)
        }
    }

    // Keep background audio setting synced live on GeckoSession
    LaunchedEffect(uiState.browserBackgroundAudio, isVisibleTab, isActivityResumed, tabState.activeUrl) {
        try {
            geckoSession.settings.suspendMediaWhenInactive = !uiState.browserBackgroundAudio
            val keepSessionActive = if (uiState.browserBackgroundAudio && tabState.activeUrl != null) {
                true
            } else {
                isVisibleTab && isActivityResumed
            }
            geckoSession.setActive(keepSessionActive)
        } catch (_: Exception) {
            // Ignore session state transitions
        }
    }

    // Sync Developer Mode remote debugging setting with GeckoRuntime
    LaunchedEffect(uiState.browserDeveloperMode) {
        GeckoBrowserManager.setDeveloperModeEnabled(context, uiState.browserDeveloperMode)
    }

    // Sync Desktop Mode Default from App Settings when on Home Hub
    LaunchedEffect(uiState.browserDesktopDefault) {
        if (desktopDefaultSeen != uiState.browserDesktopDefault) {
            desktopDefaultSeen = uiState.browserDesktopDefault
            if (tabState.activeUrl == null) {
                isDesktopMode = uiState.browserDesktopDefault
                try {
                    geckoSession.settings.userAgentMode = if (isDesktopMode) {
                        GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                    } else {
                        GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                    }
                    geckoSession.settings.viewportMode = if (isDesktopMode) {
                        GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                    } else {
                        GeckoSessionSettings.VIEWPORT_MODE_MOBILE
                    }
                } catch (_: Exception) {
                    // Ignore
                }
            }
        }
    }

    // React to Clear Browser Cache & Cookies triggered from App Settings
    LaunchedEffect(clearCacheSignal) {
        if (clearCacheSignal > 0) {
            GeckoBrowserManager.clearCacheAndCookies()
        }
    }

    // Auto-dismiss transient status pills
    LaunchedEffect(statusPillMessage) {
        if (statusPillMessage != null) {
            delay(2300L)
            statusPillMessage = null
        }
    }

    // Activity lifecycle sync for background media policy
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isActivityResumed = true
                Lifecycle.Event.ON_PAUSE -> isActivityResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Strict leak-free GeckoSession teardown on composable disposal
    DisposableEffect(geckoView, geckoSession) {
        onDispose {
            GeckoBrowserManager.setDevToolsEnabled(false)
            if (isPageFullscreen) {
                applyFullscreenChrome(false)
            }
            try {
                geckoView.releaseSession()
            } catch (_: Exception) {
                // Ignore
            }
            try {
                if (geckoSession.isOpen) {
                    geckoSession.close()
                }
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    fun applyDesktopModeAndReload(enableDesktop: Boolean) {
        isDesktopMode = enableDesktop
        try {
            geckoSession.settings.userAgentMode = if (enableDesktop) {
                GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            }
            geckoSession.settings.viewportMode = if (enableDesktop) {
                GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            }
            val current = tabState.activeUrl
            if (!current.isNullOrBlank()) {
                val adjusted = if (enableDesktop && current.contains("://m.youtube.com")) {
                    current.replace("://m.youtube.com", "://www.youtube.com")
                } else if (!enableDesktop && current.contains("://www.youtube.com")) {
                    current.replace("://www.youtube.com", "://m.youtube.com")
                } else {
                    null
                }
                if (adjusted != null) {
                    geckoSession.loadUri(adjusted)
                } else {
                    geckoSession.reload()
                }
            }
        } catch (_: Exception) {
            // Ignore
        }
    }

    fun navigateToRawUri(targetUrl: String) {
        focusManager.clearFocus()
        showHistoryOverlay = false
        showExtensionsManager = false
        tabState.activeUrl = targetUrl
        tabState.urlInput = targetUrl
        tabState.isLoading = true
        tabState.loadProgress = 10
        try {
            geckoSession.settings.userAgentMode = if (isDesktopMode) {
                GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            }
            geckoSession.settings.viewportMode = if (isDesktopMode) {
                GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            }
            geckoSession.setActive(true)
            GeckoBrowserManager.attachDevToolsBridge(geckoSession)
            geckoSession.loadUri(targetUrl)
        } catch (_: Exception) {
            // Ignore
        }
    }

    fun navigateToInput(rawInput: String) {
        val trimmed = rawInput.trim()
        val targetUrl = if (trimmed.startsWith("moz-extension://", ignoreCase = true)) {
            trimmed
        } else {
            BrowserBookmarkCodec.normalizeInputToUrl(trimmed)
        }
        navigateToRawUri(targetUrl)
    }

    fun toggleDevTools() {
        val next = !isDevToolsOpen
        isDevToolsOpen = next
        GeckoBrowserManager.attachDevToolsBridge(geckoSession)
        GeckoBrowserManager.setDevToolsEnabled(next)
        showTransientStatus(
            if (next) browserStrings.devToolsEnabledToast else browserStrings.devToolsDisabledToast
        )
    }

    fun returnToHomeHub() {
        if (isDevToolsOpen) {
            isDevToolsOpen = false
            GeckoBrowserManager.setDevToolsEnabled(false)
        }
        if (isPageFullscreen) {
            try {
                geckoSession.exitFullScreen()
            } catch (_: Exception) {
                // Ignore
            }
            applyFullscreenChrome(false)
        }
        focusManager.clearFocus()
        showHistoryOverlay = false
        showExtensionsManager = false
        tabState.activeUrl = null
        tabState.urlInput = ""
        tabState.currentPageTitle = ""
        tabState.isLoading = false
        tabState.loadProgress = 0
        tabState.canGoBack = false
        tabState.canGoForward = false
        try {
            geckoSession.stop()
            geckoSession.loadUri("about:blank")
        } catch (_: Exception) {
            // Ignore
        }
    }

    // Hardware Back button chain: Extensions -> History -> Fullscreen -> goBack() -> Home Hub -> AuraPod tab
    BackHandler(enabled = isVisibleTab) {
        when {
            showExtensionsManager -> showExtensionsManager = false
            showHistoryOverlay -> showHistoryOverlay = false
            isPageFullscreen -> {
                try {
                    geckoSession.exitFullScreen()
                } catch (_: Exception) {
                    // Ignore
                }
                applyFullscreenChrome(false)
            }

            tabState.activeUrl != null && tabState.canGoBack -> {
                try {
                    geckoSession.goBack()
                } catch (_: Exception) {
                    returnToHomeHub()
                }
            }

            tabState.activeUrl != null -> returnToHomeHub()
            else -> onSwitchToAuraPod()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
    ) {
        if (tabState.activeUrl == null) {
            BrowserHomeHub(
                urlInput = tabState.urlInput,
                isDesktopMode = isDesktopMode,
                bookmarks = uiState.browserBookmarks,
                onUrlInputChange = { tabState.urlInput = it },
                onSubmitUrl = { navigateToInput(it) },
                onOpenBookmark = { navigateToInput(it) },
                onRemoveBookmark = onRemoveBookmark,
                onShowAddBookmarkDialog = { showAddBookmarkDialog = true }
            )
        } else {
            // Unobstructed pure-black hardware-accelerated GeckoView layout (zero blur/overdraw!)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(IosColors.PureBlack)
                    .then(
                        if (isPageFullscreen) {
                            Modifier
                        } else {
                            Modifier
                                .statusBarsPadding()
                                .navigationBarsPadding()
                        }
                    )
            ) {
                if (!isPageFullscreen) {
                    BrowserTopToolbar(
                        tabState = tabState,
                        isDesktopMode = isDesktopMode,
                        isDevToolsOpen = isDevToolsOpen,
                        onBackClick = {
                            if (tabState.canGoBack) {
                                geckoSession.goBack()
                            } else {
                                returnToHomeHub()
                            }
                        },
                        onForwardClick = {
                            if (tabState.canGoForward) geckoSession.goForward()
                        },
                        onUrlChange = { tabState.urlInput = it },
                        onSubmitUrl = { navigateToInput(tabState.urlInput) },
                        onReloadOrStop = {
                            if (tabState.isLoading) {
                                geckoSession.stop()
                                tabState.isLoading = false
                            } else {
                                geckoSession.reload()
                            }
                        },
                        onToggleDesktopMode = { applyDesktopModeAndReload(!isDesktopMode) },
                        onOpenHistory = { showHistoryOverlay = true },
                        onOpenDownloads = { GeckoDownloadHelper.openSystemDownloadsViewer(context) },
                        onOpenExtensions = { showExtensionsManager = true },
                        onToggleDevTools = { toggleDevTools() },
                        onAddCurrentBookmark = {
                            val pageUrl = tabState.activeUrl.orEmpty()
                            if (pageUrl.startsWith("http://") || pageUrl.startsWith("https://")) {
                                val title = tabState.currentPageTitle.ifBlank {
                                    BrowserHistoryCodec.extractHostLabel(pageUrl)
                                }
                                onAddBookmark(title, pageUrl)
                                showTransientStatus(browserStrings.browserBookmarkSavedLabel)
                            }
                        },
                        onGoHome = { returnToHomeHub() },
                        onClearPageCache = {
                            GeckoBrowserManager.clearCacheOnly()
                            showTransientStatus(browserStrings.browserCacheClearedLabel)
                        }
                    )
                }

                // Isolated hardware-accelerated GeckoView surface — zero blur, zero scroll recomposition
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(IosColors.PureBlack)
                        .padding(bottom = if (isPageFullscreen) 0.dp else 72.dp)
                ) {
                    GeckoSurfaceHost(
                        geckoView = geckoView,
                        modifier = Modifier.fillMaxSize()
                    )

                    androidx.compose.animation.AnimatedVisibility(
                        visible = statusPillMessage != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                    ) {
                        val msg = statusPillMessage.orEmpty()
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF1C1C1E).copy(alpha = 0.94f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelMedium,
                                color = IosColors.IosGreen
                            )
                        }
                    }

                    // Quick floating Inspect badge when Developer Tools is active
                    if (isDevToolsOpen && !isPageFullscreen) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 10.dp, end = 12.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1C1C1E).copy(alpha = 0.92f))
                                .border(0.9.dp, palette.accent.copy(alpha = 0.65f), CircleShape)
                                .clickable { toggleDevTools() }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BugReport,
                                contentDescription = browserStrings.devToolsInspectBadge,
                                tint = palette.accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = browserStrings.devToolsInspectBadge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Full-Screen iOS Frosted-Glass History Overlay (with cached website favicons)
        if (showHistoryOverlay) {
            BrowserHistoryOverlay(
                history = uiState.browserHistory,
                onBack = { showHistoryOverlay = false },
                onOpenUrl = { url -> navigateToInput(url) },
                onRemoveEntry = onRemoveHistoryEntry,
                onClearAll = onClearHistory
            )
        }

        // Full-Screen Kiwi Browser-Style Extensions Manager
        if (showExtensionsManager) {
            ExtensionsManagerScreen(
                developerModeEnabled = uiState.browserDeveloperMode,
                onToggleDeveloperMode = onToggleDeveloperMode,
                onOpenExtensionOptionsUrl = { optionsUrl ->
                    showExtensionsManager = false
                    navigateToRawUri(optionsUrl)
                },
                onBack = { showExtensionsManager = false }
            )
        }
    }

    // Add Bookmark Dialog
    if (showAddBookmarkDialog) {
        var siteTitle by remember { mutableStateOf("") }
        var siteUrl by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddBookmarkDialog = false },
            containerColor = IosColors.CardSurface,
            titleContentColor = Color.White,
            textContentColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = browserStrings.browserAddSiteDialogTitle,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = siteTitle,
                        onValueChange = { if (it.length <= 28) siteTitle = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = browserStrings.browserSiteNamePlaceholder,
                                color = palette.textSecondary
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = IosColors.Divider,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = palette.accent,
                            focusedContainerColor = IosColors.PureBlack,
                            unfocusedContainerColor = IosColors.PureBlack
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = siteUrl,
                        onValueChange = { siteUrl = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = browserStrings.browserSiteUrlPlaceholder,
                                color = palette.textSecondary
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = IosColors.Divider,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = palette.accent,
                            focusedContainerColor = IosColors.PureBlack,
                            unfocusedContainerColor = IosColors.PureBlack
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleanedUrl = siteUrl.trim()
                        if (cleanedUrl.isNotEmpty()) {
                            val normalized = BrowserBookmarkCodec.normalizeInputToUrl(cleanedUrl)
                            val finalTitle = siteTitle.trim().ifEmpty {
                                BrowserHistoryCodec.extractHostLabel(normalized)
                            }
                            onAddBookmark(finalTitle, normalized)
                            showAddBookmarkDialog = false
                        }
                    }
                ) {
                    Text(
                        text = strings.save,
                        color = palette.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddBookmarkDialog = false }) {
                    Text(text = strings.cancel, color = palette.textSecondary)
                }
            }
        )
    }
}

/**
 * Isolated hardware-accelerated [GeckoView] host with zero reactive state reads so page scrolling
 * and toolbar progress ticks never trigger parent recompositions.
 */
@Composable
private fun GeckoSurfaceHost(
    geckoView: GeckoView,
    modifier: Modifier = Modifier
) {
    AndroidView<GeckoView>(
        factory = {
            (geckoView.parent as? ViewGroup)?.removeView(geckoView)
            geckoView
        },
        modifier = modifier
    )
}

@Composable
private fun BrowserTopToolbar(
    tabState: BrowserTabState,
    isDesktopMode: Boolean,
    isDevToolsOpen: Boolean,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    onUrlChange: (String) -> Unit,
    onSubmitUrl: () -> Unit,
    onReloadOrStop: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenExtensions: () -> Unit,
    onToggleDevTools: () -> Unit,
    onAddCurrentBookmark: () -> Unit,
    onGoHome: () -> Unit,
    onClearPageCache: () -> Unit
) {
    val strings = LocalAppStrings.current
    val browserStrings = strings.browser
    val palette = LocalAuraPalette.current
    var showOverflowMenu by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF1F1F22).copy(alpha = 0.96f),
                        Color(0xFF121214).copy(alpha = 0.98f)
                    )
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = strings.back,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = onForwardClick,
                    enabled = tabState.canGoForward,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = if (tabState.canGoForward) Color.White else Color.White.copy(alpha = 0.28f),
                        modifier = Modifier.size(24.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(
                            0.7.dp,
                            Color.White.copy(alpha = 0.14f),
                            RoundedCornerShape(18.dp)
                        )
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    BasicTextField(
                        value = tabState.urlInput,
                        onValueChange = onUrlChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Normal
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(
                            onGo = { onSubmitUrl() },
                            onSearch = { onSubmitUrl() },
                            onDone = { onSubmitUrl() }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                IconButton(
                    onClick = onReloadOrStop,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (tabState.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }

                // Three-Dot Menu (⋮)
                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        shape = RoundedCornerShape(14.dp),
                        containerColor = Color(0xFF1C1C1E),
                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        // 1. Desktop Site toggle
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = browserStrings.browserMenuDesktopSite,
                                        color = Color.White,
                                        fontSize = 14.5.sp
                                    )
                                    if (isDesktopMode) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.DesktopWindows,
                                    contentDescription = null,
                                    tint = if (isDesktopMode) palette.accent else Color(0xFFD1D1D6),
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onToggleDesktopMode()
                            }
                        )

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                        // 2. History & Downloads
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = browserStrings.browserMenuHistory,
                                    color = Color.White,
                                    fontSize = 14.5.sp
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = Color(0xFFD1D1D6),
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onOpenHistory()
                            }
                        )

                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = browserStrings.browserMenuDownloads,
                                    color = Color.White,
                                    fontSize = 14.5.sp
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = Color(0xFFD1D1D6),
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onOpenDownloads()
                            }
                        )

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                        // 3. Bookmarks, Home & Clear Cache
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = browserStrings.browserMenuAddBookmark,
                                    color = Color.White,
                                    fontSize = 14.5.sp
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkAdd,
                                    contentDescription = null,
                                    tint = Color(0xFFD1D1D6),
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onAddCurrentBookmark()
                            }
                        )

                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = browserStrings.browserMenuHome,
                                    color = Color.White,
                                    fontSize = 14.5.sp
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Home,
                                    contentDescription = null,
                                    tint = Color(0xFFD1D1D6),
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onGoHome()
                            }
                        )

                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = browserStrings.browserMenuClearCache,
                                    color = Color.White,
                                    fontSize = 14.5.sp
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = null,
                                    tint = Color(0xFFD1D1D6),
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onClearPageCache()
                            }
                        )

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                        // 4. Kiwi Extensions Manager & Desktop-Style Developer Tools (Inspect)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = browserStrings.browserMenuExtensions,
                                    color = Color.White,
                                    fontSize = 14.5.sp
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Extension,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onOpenExtensions()
                            }
                        )

                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = browserStrings.browserMenuDevTools,
                                        color = Color.White,
                                        fontSize = 14.sp
                                    )
                                    if (isDevToolsOpen) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.BugReport,
                                    contentDescription = null,
                                    tint = if (isDevToolsOpen) palette.accent else Color(0xFFD1D1D6),
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onToggleDevTools()
                            }
                        )
                    }
                }
            }

            if (tabState.showProgressBar) {
                LinearProgressIndicator(
                    progress = { tabState.normalizedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = palette.accent,
                    trackColor = Color.Transparent
                )
            } else {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = Color.White.copy(alpha = 0.10f)
                )
            }
        }
    }
}

@Composable
private fun BrowserHistoryOverlay(
    history: List<BrowserHistoryEntry>,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onRemoveEntry: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val strings = LocalAppStrings.current
    val browserStrings = strings.browser
    val palette = LocalAuraPalette.current

    var searchQuery by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filtered = remember(history, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            history
        } else {
            history.filter {
                it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
    ) {
        IosAmbientGlassBackdrop(glowCenterYFraction = 0.16f, glowIntensity = 0.72f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            IosNavigationBar(
                title = browserStrings.browserHistoryTitle,
                backLabel = browserStrings.tabBrowserLabel,
                onBack = onBack,
                showBottomDivider = true,
                trailingAction = {
                    if (history.isNotEmpty()) {
                        TextButton(onClick = { showClearConfirm = true }) {
                            Text(
                                text = browserStrings.browserHistoryClearAction,
                                color = IosColors.DestructiveRed,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp)
            ) {
                Spacer(modifier = Modifier.height(14.dp))

                BrowserFrostedSearchBar(
                    value = searchQuery,
                    placeholder = browserStrings.browserHistorySearchPlaceholder,
                    onValueChange = { searchQuery = it },
                    onSubmit = {},
                    onClear = { searchQuery = "" }
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = browserStrings.browserHistoryEmptyLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                } else {
                    IosGroupedCard(
                        cornerRadius = 16.dp,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        LazyColumn(modifier = Modifier.fillMaxWidth()) {
                            items(filtered, key = { it.id }) { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenUrl(entry.url) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    WebsiteFavicon(
                                        url = entry.url,
                                        title = entry.title,
                                        accentColor = palette.accent,
                                        size = 28.dp,
                                        cornerRadius = 7.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.title,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "${BrowserHistoryCodec.extractHostLabel(entry.url)} • ${BrowserHistoryCodec.formatTimestamp(entry.visitedAtMs)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    IconButton(
                                        onClick = { onRemoveEntry(entry.id) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = null,
                                            tint = Color(0xFF8E8E93),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                IosHairlineDivider(startIndent = 56.dp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(86.dp))
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = IosColors.CardSurface,
            titleContentColor = Color.White,
            textContentColor = palette.textSecondary,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = browserStrings.browserHistoryClearConfirmTitle,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(text = browserStrings.browserHistoryClearConfirmMessage)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearAll()
                    }
                ) {
                    Text(
                        text = browserStrings.browserHistoryClearAction,
                        color = IosColors.DestructiveRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(text = strings.cancel, color = palette.textSecondary)
                }
            }
        )
    }
}

private tailrec fun Context.findBrowserHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findBrowserHostActivity()
    else -> null
}
