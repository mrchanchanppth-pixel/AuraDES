package com.aurades.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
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
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.BrowserBookmark
import com.aurades.app.data.BrowserBookmarkCodec
import com.aurades.app.data.BrowserHistoryCodec
import com.aurades.app.data.BrowserHistoryEntry
import com.aurades.app.ui.components.IosAmbientGlassBackdrop
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosNavigationBar
import com.aurades.app.ui.components.IosSectionHeader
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

private const val QUICK_URL_YOUTUBE_MOBILE = "https://m.youtube.com"
private const val QUICK_URL_YOUTUBE_DESKTOP = "https://www.youtube.com"
private const val QUICK_URL_TIKTOK = "https://www.tiktok.com"
private const val QUICK_URL_MOVIES = "https://www.justwatch.com"
private const val QUICK_URL_GOOGLE = "https://www.google.com"

/**
 * Standalone Mozilla GeckoView In-App Browser with pre-warmed uBlock Origin ad-blocking,
 * minimalist iOS Frosted-Glass UI, Three-Dot Menu (Desktop Site, History, Downloads,
 * Bookmarks, Home, .xpi Extensions & Custom JS), fullscreen landscape video, Android Autofill,
 * persistent logins, and uninterrupted background audio routed through AuraPod Pro's DSP.
 *
 * Strictly contains ZERO audio sliders/controls and ZERO boast banners.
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
    onSaveCustomJs: (script: String) -> Unit,
    onFullscreenChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findBrowserHostActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val strings = LocalAppStrings.current
    val browserStrings = strings.browser
    val palette = LocalAuraPalette.current

    var activeUrl by remember { mutableStateOf<String?>(null) }
    var urlInput by remember { mutableStateOf("") }
    var currentPageTitle by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var isDesktopMode by remember { mutableStateOf(uiState.browserDesktopDefault) }
    var isPageFullscreen by remember { mutableStateOf(false) }
    var isActivityResumed by remember { mutableStateOf(true) }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showHistoryOverlay by remember { mutableStateOf(false) }
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var showCustomJsDialog by remember { mutableStateOf(false) }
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
                        currentPageTitle = clean
                        val currentUrl = urlInput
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
                        urlInput = url
                        activeUrl = url
                        onRecordHistory(currentPageTitle.takeIf { it.isNotBlank() }, url)
                    }
                }

                override fun onCanGoBack(session: GeckoSession, canGoBackNow: Boolean) {
                    canGoBack = canGoBackNow
                }

                override fun onCanGoForward(session: GeckoSession, canGoForwardNow: Boolean) {
                    canGoForward = canGoForwardNow
                }

                override fun onLoadRequest(
                    session: GeckoSession,
                    request: GeckoSession.NavigationDelegate.LoadRequest
                ): GeckoResult<AllowOrDeny> {
                    val lower = request.uri.lowercase()
                    val isSupportedScheme = lower.startsWith("http://") ||
                        lower.startsWith("https://") ||
                        lower == "about:blank"
                    return if (isSupportedScheme) {
                        GeckoResult.fromValue(AllowOrDeny.ALLOW)
                    } else {
                        // Block intent:// or ad-redirect app hijacks silently
                        GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                }
            }

            progressDelegate = object : GeckoSession.ProgressDelegate {
                override fun onPageStart(session: GeckoSession, url: String) {
                    if (url != "about:blank") {
                        isLoading = true
                        loadProgress = 12
                    }
                }

                override fun onProgressChange(session: GeckoSession, progress: Int) {
                    loadProgress = progress.coerceIn(0, 100)
                    if (progress >= 100) {
                        isLoading = false
                    }
                }

                override fun onPageStop(session: GeckoSession, success: Boolean) {
                    isLoading = false
                    loadProgress = 100
                }
            }

            open(geckoRuntime)
            GeckoBrowserManager.attachUserScriptBridge(this)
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

    val xpiPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            GeckoBrowserManager.installXpiFromUri(context, uri) { success, extName ->
                if (success) {
                    val label = extName?.takeIf { it.isNotBlank() } ?: "Extension"
                    showTransientStatus(browserStrings.browserXpiInstalledTemplate.format(label))
                } else {
                    showTransientStatus(browserStrings.browserXpiInstallFailedLabel)
                }
            }
        }
    }

    // Keep Custom JS bridge synced with persisted script
    LaunchedEffect(uiState.browserCustomJs) {
        GeckoBrowserManager.setCustomJsCode(uiState.browserCustomJs, executeImmediately = false)
    }

    // Keep background audio setting synced live on GeckoSession
    LaunchedEffect(uiState.browserBackgroundAudio, isVisibleTab, isActivityResumed, activeUrl) {
        try {
            geckoSession.settings.suspendMediaWhenInactive = !uiState.browserBackgroundAudio
            val keepSessionActive = if (uiState.browserBackgroundAudio && activeUrl != null) {
                true
            } else {
                isVisibleTab && isActivityResumed
            }
            geckoSession.setActive(keepSessionActive)
        } catch (_: Exception) {
            // Ignore session state transitions
        }
    }

    // Sync Desktop Mode Default from App Settings when on Home Hub
    LaunchedEffect(uiState.browserDesktopDefault) {
        if (desktopDefaultSeen != uiState.browserDesktopDefault) {
            desktopDefaultSeen = uiState.browserDesktopDefault
            if (activeUrl == null) {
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

    // Observe Activity pause/resume for clean background media policy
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
            val current = activeUrl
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

    fun navigateToInput(rawInput: String) {
        val targetUrl = BrowserBookmarkCodec.normalizeInputToUrl(rawInput)
        focusManager.clearFocus()
        showHistoryOverlay = false
        activeUrl = targetUrl
        urlInput = targetUrl
        isLoading = true
        loadProgress = 10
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
            GeckoBrowserManager.attachUserScriptBridge(geckoSession)
            geckoSession.loadUri(targetUrl)
        } catch (_: Exception) {
            // Ignore
        }
    }

    fun returnToHomeHub() {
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
        activeUrl = null
        urlInput = ""
        currentPageTitle = ""
        isLoading = false
        loadProgress = 0
        canGoBack = false
        canGoForward = false
        try {
            geckoSession.stop()
            geckoSession.loadUri("about:blank")
        } catch (_: Exception) {
            // Ignore
        }
    }

    // Clean hardware Back button priority: History overlay -> Fullscreen -> Browser History -> Home Hub -> AuraPod tab
    BackHandler(enabled = isVisibleTab) {
        when {
            showHistoryOverlay -> showHistoryOverlay = false
            isPageFullscreen -> {
                try {
                    geckoSession.exitFullScreen()
                } catch (_: Exception) {
                    // Ignore
                }
                applyFullscreenChrome(false)
            }

            activeUrl != null && canGoBack -> {
                try {
                    geckoSession.goBack()
                } catch (_: Exception) {
                    returnToHomeHub()
                }
            }

            activeUrl != null -> returnToHomeHub()
            else -> onSwitchToAuraPod()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
    ) {
        if (activeUrl == null) {
            // --- MINIMALIST iOS FROSTED-GLASS BROWSER HOME HUB ---
            IosAmbientGlassBackdrop(glowCenterYFraction = 0.22f, glowIntensity = 0.72f)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                Spacer(modifier = Modifier.height(18.dp))

                FrostedSearchBar(
                    value = urlInput,
                    placeholder = browserStrings.browserSearchPlaceholder,
                    onValueChange = { urlInput = it },
                    onSubmit = { navigateToInput(urlInput) },
                    onClear = { urlInput = "" }
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Clean 2x2 Frosted-Glass Quick Launch Tiles: YouTube, TikTok, Movies, Google
                val youtubeUrl = if (isDesktopMode) QUICK_URL_YOUTUBE_DESKTOP else QUICK_URL_YOUTUBE_MOBILE
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickLaunchGlassTile(
                        title = browserStrings.browserQuickYouTube,
                        icon = Icons.Rounded.PlayArrow,
                        iconTint = Color(0xFFFF3B30),
                        onClick = { navigateToInput(youtubeUrl) },
                        modifier = Modifier.weight(1f)
                    )
                    QuickLaunchGlassTile(
                        title = browserStrings.browserQuickTikTok,
                        icon = Icons.Rounded.MusicNote,
                        iconTint = Color(0xFF64D2FF),
                        onClick = { navigateToInput(QUICK_URL_TIKTOK) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickLaunchGlassTile(
                        title = browserStrings.browserQuickMovies,
                        icon = Icons.Rounded.Movie,
                        iconTint = Color(0xFFFFD60A),
                        onClick = { navigateToInput(QUICK_URL_MOVIES) },
                        modifier = Modifier.weight(1f)
                    )
                    QuickLaunchGlassTile(
                        title = browserStrings.browserQuickGoogle,
                        icon = Icons.Rounded.Public,
                        iconTint = palette.accent,
                        onClick = { navigateToInput(QUICK_URL_GOOGLE) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                // Editable Bookmarks / Favorites row with Add Site (+)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IosSectionHeader(
                        text = browserStrings.browserBookmarksHeader,
                        modifier = Modifier.weight(1f)
                    )

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .clickable { showAddBookmarkDialog = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = browserStrings.browserAddSiteButton,
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = browserStrings.browserAddSiteButton,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp
                            ),
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (uiState.browserBookmarks.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF2C2C2E).copy(alpha = 0.42f),
                                        Color(0xFF161618).copy(alpha = 0.58f)
                                    )
                                )
                            )
                            .border(
                                width = 1.dp,
                                brush = Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.18f),
                                        Color.White.copy(alpha = 0.04f)
                                    )
                                ),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { showAddBookmarkDialog = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = browserStrings.browserAddSiteButton,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp
                            ),
                            color = Color(0xFFD1D1D6)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        uiState.browserBookmarks.forEach { bookmark ->
                            BookmarkGlassChip(
                                bookmark = bookmark,
                                accentColor = palette.accent,
                                onOpen = { navigateToInput(bookmark.url) },
                                onRemove = { onRemoveBookmark(bookmark.id) }
                            )
                        }
                    }
                }

                // Bottom clearance above floating AuraPod | Browser switcher
                Spacer(modifier = Modifier.height(104.dp))
            }
        } else {
            // --- ACTIVE GECKOVIEW PAGE WITH COMPACT FROSTED TOP BAR & THREE-DOT MENU (⋮) ---
            Column(
                modifier = Modifier
                    .fillMaxSize()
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF1F1F22).copy(alpha = 0.94f),
                                        Color(0xFF121214).copy(alpha = 0.96f)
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
                                    onClick = {
                                        if (canGoBack) {
                                            geckoSession.goBack()
                                        } else {
                                            returnToHomeHub()
                                        }
                                    },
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
                                    onClick = { if (canGoForward) geckoSession.goForward() },
                                    enabled = canGoForward,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = if (canGoForward) Color.White else Color.White.copy(alpha = 0.28f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }

                                // Compact frosted URL / Search input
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
                                        value = urlInput,
                                        onValueChange = { urlInput = it },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Normal
                                        ),
                                        cursorBrush = SolidColor(palette.accent),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                        keyboardActions = KeyboardActions(
                                            onGo = { navigateToInput(urlInput) },
                                            onSearch = { navigateToInput(urlInput) },
                                            onDone = { navigateToInput(urlInput) }
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        if (isLoading) {
                                            geckoSession.stop()
                                            isLoading = false
                                        } else {
                                            geckoSession.reload()
                                        }
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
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
                                                applyDesktopModeAndReload(!isDesktopMode)
                                            }
                                        )

                                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                                        // 2. History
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
                                                showHistoryOverlay = true
                                            }
                                        )

                                        // 3. Downloads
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
                                                GeckoDownloadHelper.openSystemDownloadsViewer(context)
                                            }
                                        )

                                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                                        // 4. Add to Bookmarks & Home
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
                                                val pageUrl = activeUrl.orEmpty()
                                                if (pageUrl.isNotBlank()) {
                                                    val title = currentPageTitle.ifBlank {
                                                        BrowserHistoryCodec.extractHostLabel(pageUrl)
                                                    }
                                                    onAddBookmark(title, pageUrl)
                                                    showTransientStatus(browserStrings.browserBookmarkSavedLabel)
                                                }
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
                                                returnToHomeHub()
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
                                                GeckoBrowserManager.clearCacheOnly()
                                                showTransientStatus(browserStrings.browserCacheClearedLabel)
                                            }
                                        )

                                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                                        // 5. Optional Power-User Tools: Import Extension (.xpi) & Custom JS Script
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = browserStrings.browserMenuImportXpi,
                                                    color = Color(0xFFE5E5EA),
                                                    fontSize = 14.sp
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Extension,
                                                    contentDescription = null,
                                                    tint = palette.accent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                try {
                                                    xpiPickerLauncher.launch(
                                                        arrayOf(
                                                            "application/x-xpinstall",
                                                            "application/octet-stream",
                                                            "*/*"
                                                        )
                                                    )
                                                } catch (_: Exception) {
                                                    showTransientStatus(browserStrings.browserXpiInstallFailedLabel)
                                                }
                                            }
                                        )

                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = browserStrings.browserMenuCustomJs,
                                                    color = Color(0xFFE5E5EA),
                                                    fontSize = 14.sp
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Code,
                                                    contentDescription = null,
                                                    tint = palette.accent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                showCustomJsDialog = true
                                            }
                                        )
                                    }
                                }
                            }

                            if (isLoading && loadProgress in 1..99) {
                                LinearProgressIndicator(
                                    progress = { loadProgress / 100f },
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

                // Live GeckoView Surface (padded above floating switcher pill when not fullscreen)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = if (isPageFullscreen) 0.dp else 72.dp)
                ) {
                    AndroidView<GeckoView>(
                        factory = {
                            (geckoView.parent as? ViewGroup)?.removeView(geckoView)
                            geckoView
                        },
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
                }
            }
        }

        // Full-Screen iOS Frosted-Glass History Overlay
        if (showHistoryOverlay) {
            BrowserHistoryOverlay(
                history = uiState.browserHistory,
                onBack = { showHistoryOverlay = false },
                onOpenUrl = { url -> navigateToInput(url) },
                onRemoveEntry = onRemoveHistoryEntry,
                onClearAll = onClearHistory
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

    // Custom JS Script Dialog (powered by built-in aurapod-userscript@aurades.app bridge)
    if (showCustomJsDialog) {
        var draftJs by remember(uiState.browserCustomJs) { mutableStateOf(uiState.browserCustomJs) }

        AlertDialog(
            onDismissRequest = { showCustomJsDialog = false },
            containerColor = IosColors.CardSurface,
            titleContentColor = Color.White,
            textContentColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = browserStrings.browserCustomJsDialogTitle,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = draftJs,
                    onValueChange = { if (it.length <= 8000) draftJs = it },
                    minLines = 5,
                    maxLines = 8,
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        color = Color.White
                    ),
                    placeholder = {
                        Text(
                            text = browserStrings.browserCustomJsPlaceholder,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.5.sp,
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
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveCustomJs(draftJs)
                        GeckoBrowserManager.setCustomJsCode(draftJs, executeImmediately = true)
                        showCustomJsDialog = false
                        showTransientStatus(browserStrings.browserCustomJsAppliedLabel)
                    }
                ) {
                    Text(
                        text = browserStrings.browserCustomJsRunSaveButton,
                        color = palette.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                Row {
                    if (draftJs.isNotBlank()) {
                        TextButton(
                            onClick = {
                                draftJs = ""
                                onSaveCustomJs("")
                                GeckoBrowserManager.setCustomJsCode("", executeImmediately = false)
                                showCustomJsDialog = false
                            }
                        ) {
                            Text(
                                text = browserStrings.browserCustomJsClearButton,
                                color = IosColors.DestructiveRed
                            )
                        }
                    }
                    TextButton(onClick = { showCustomJsDialog = false }) {
                        Text(text = strings.cancel, color = palette.textSecondary)
                    }
                }
            }
        )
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

                FrostedSearchBar(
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
                                IosHairlineDivider(startIndent = 16.dp)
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

@Composable
private fun FrostedSearchBar(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit
) {
    val palette = LocalAuraPalette.current
    val shape = RoundedCornerShape(22.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF2C2C2E).copy(alpha = 0.56f),
                        Color(0xFF18181B).copy(alpha = 0.72f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.05f)
                    )
                ),
                shape = shape
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = Color(0xFFA1A1AA),
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                    color = Color(0xFF8E8E93),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal
                ),
                cursorBrush = SolidColor(palette.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { onSubmit() },
                    onGo = { onSubmit() },
                    onDone = { onSubmit() }
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = null,
                tint = Color(0xFF8E8E93),
                modifier = Modifier
                    .size(18.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClear
                    )
            )
        }
    }
}

@Composable
private fun QuickLaunchGlassTile(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .height(106.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF2C2C2E).copy(alpha = 0.48f),
                        Color(0xFF161618).copy(alpha = 0.64f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.05f)
                    )
                ),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconTint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }

        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BookmarkGlassChip(
    bookmark: BrowserBookmark,
    accentColor: Color,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF2C2C2E).copy(alpha = 0.48f),
                        Color(0xFF161618).copy(alpha = 0.64f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.18f),
                        Color.White.copy(alpha = 0.05f)
                    )
                ),
                shape = shape
            )
            .clickable(onClick = onOpen)
            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Language,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = bookmark.title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = null,
                tint = Color(0xFFAEAEB2),
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

private tailrec fun Context.findBrowserHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findBrowserHostActivity()
    else -> null
}
