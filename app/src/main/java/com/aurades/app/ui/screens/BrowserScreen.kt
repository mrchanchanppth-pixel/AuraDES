package com.aurades.app.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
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
import com.aurades.app.browser.AdBlockEngine
import com.aurades.app.browser.AdBlockScriptlets
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.BrowserBookmark
import com.aurades.app.data.BrowserBookmarkCodec
import com.aurades.app.ui.components.IosAmbientGlassBackdrop
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette
import kotlinx.coroutines.delay

private const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

private const val QUICK_URL_YOUTUBE_MOBILE = "https://m.youtube.com"
private const val QUICK_URL_YOUTUBE_DESKTOP = "https://www.youtube.com"
private const val QUICK_URL_TIKTOK = "https://www.tiktok.com"
private const val QUICK_URL_MOVIES = "https://www.justwatch.com"
private const val QUICK_URL_GOOGLE = "https://www.google.com"

/**
 * Custom WebView subclass supporting seamless background audio playback when
 * `Browser Background Audio` is enabled (screen off or switching back to AuraPod tab).
 */
private class AuraWebView(context: Context) : WebView(context) {
    @Volatile
    var allowBackgroundAudio: Boolean = true

    override fun onWindowVisibilityChanged(visibility: Int) {
        try {
            if (allowBackgroundAudio && visibility != View.VISIBLE) {
                super.onWindowVisibilityChanged(View.VISIBLE)
            } else {
                super.onWindowVisibilityChanged(visibility)
            }
        } catch (_: Exception) {
            // Protect against OEM WebView lifecycle quirks
        }
    }
}

/**
 * Clean, minimalist iOS Frosted-Glass In-App Browser:
 * - Zero audio controls/sliders inside Browser (all audio routes automatically via active AuraPod DSP).
 * - Zero boast banners or redundant title headers.
 * - Home Hub: frosted URL/search bar, 2x2 Quick Launch tiles (YouTube, TikTok, Movies, Google),
 *   and editable persisted Bookmarks / Favorites with Add Site (+).
 * - Active Page View: compact frosted toolbar (<, >, Reload, URL bar, Three-Dot Menu ⋮ with
 *   Desktop Site toggle, Add to Bookmarks, Home, and Clear Page Cache).
 * - Brave/uBlock-style network ad-blocking, stealth scriptlets, YouTube ad-skip, persistent
 *   CookieManager logins, fullscreen landscape video, and background audio playback.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    uiState: AuraPodUiState,
    isVisibleTab: Boolean,
    clearCacheSignal: Int,
    onSwitchToAuraPod: () -> Unit,
    onAddBookmark: (title: String, url: String) -> Unit,
    onRemoveBookmark: (id: String) -> Unit,
    onFullscreenChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current

    val adBlockEngine = remember(context) {
        AdBlockEngine.getInstance(context).also { it.ensureInitialized() }
    }

    var activeUrl by remember { mutableStateOf<String?>(null) }
    var urlInput by remember { mutableStateOf("") }
    var currentPageTitle by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var isDesktopMode by remember { mutableStateOf(uiState.browserDesktopDefault) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var showCacheClearedToast by remember { mutableStateOf(false) }

    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    var bgAudioSetting by remember { mutableStateOf(uiState.browserBackgroundAudio) }
    var desktopDefaultSeen by remember { mutableStateOf(uiState.browserDesktopDefault) }

    // Keep live references for callbacks
    val mobileUserAgent = remember(context) {
        try {
            WebSettings.getDefaultUserAgent(context).replace("; wv", "")
        } catch (_: Exception) {
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        }
    }

    fun exitFullscreenSafely() {
        try {
            customViewCallback?.onCustomViewHidden()
        } catch (_: Exception) {
            // Ignore
        }
        customViewCallback = null
        customFullscreenView = null
        onFullscreenChanged(false)
        activity?.let { act ->
            try {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            } catch (_: Exception) {
                // Ignore on restricted windows
            }
        }
    }

    val webView = remember(context) {
        AuraWebView(context).apply {
            setBackgroundColor(AndroidColor.BLACK)
            allowBackgroundAudio = uiState.browserBackgroundAudio
            isFocusable = true
            isFocusableInTouchMode = true

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = true
                displayZoomControls = false
                setSupportZoom(true)
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                allowFileAccess = false
                allowContentAccess = false
                userAgentString = if (uiState.browserDesktopDefault) DESKTOP_CHROME_UA else mobileUserAgent
            }

            try {
                val cookieManager = CookieManager.getInstance()
                cookieManager.setAcceptCookie(true)
                cookieManager.setAcceptThirdPartyCookies(this, true)
            } catch (_: Exception) {
                // Ignore if CookieManager unavailable
            }

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val uri = request?.url ?: return null
                    val mainFrame = request.isForMainFrame
                    if (adBlockEngine.shouldBlock(uri, mainFrame)) {
                        return adBlockEngine.emptyBlockedResponse()
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase() ?: return true
                    // Prevent ad pop-out schemes (intent://, market://, etc.) from hijacking the browser
                    if (scheme != "http" && scheme != "https") {
                        return true
                    }
                    // Block forced top-level redirects to known ad networks
                    if (adBlockEngine.shouldBlock(uri, isMainFrame = true)) {
                        return true
                    }
                    return false
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    if (!url.isNullOrBlank() && url != "about:blank") {
                        urlInput = url
                        isLoading = true
                        canGoBack = view?.canGoBack() == true
                        canGoForward = view?.canGoForward() == true
                        try {
                            view?.evaluateJavascript(
                                AdBlockScriptlets.buildStealthAndCosmeticScript(bgAudioSetting),
                                null
                            )
                        } catch (_: Exception) {
                            // Ignore early injection error
                        }
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    isLoading = false
                    loadProgress = 100
                    canGoBack = view?.canGoBack() == true
                    canGoForward = view?.canGoForward() == true
                    if (!url.isNullOrBlank() && url != "about:blank") {
                        urlInput = url
                        currentPageTitle = view?.title?.takeIf { it.isNotBlank() } ?: url
                        try {
                            view?.evaluateJavascript(
                                AdBlockScriptlets.buildStealthAndCosmeticScript(bgAudioSetting),
                                null
                            )
                            CookieManager.getInstance().flush()
                        } catch (_: Exception) {
                            // Ignore
                        }
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    loadProgress = newProgress
                    if (newProgress >= 100) {
                        isLoading = false
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank() && title != "about:blank") {
                        currentPageTitle = title
                    }
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    if (customFullscreenView != null) {
                        exitFullscreenSafely()
                    }
                    customFullscreenView = view
                    customViewCallback = callback
                    onFullscreenChanged(true)
                    activity?.let { act ->
                        try {
                            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                            controller.systemBarsBehavior =
                                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                            controller.hide(WindowInsetsCompat.Type.systemBars())
                        } catch (_: Exception) {
                            // Ignore
                        }
                    }
                }

                override fun onHideCustomView() {
                    exitFullscreenSafely()
                }
            }
        }
    }

    // Sync Browser Background Audio preference live
    LaunchedEffect(uiState.browserBackgroundAudio) {
        bgAudioSetting = uiState.browserBackgroundAudio
        webView.allowBackgroundAudio = uiState.browserBackgroundAudio
        if (!uiState.browserBackgroundAudio && !isVisibleTab) {
            try {
                webView.onPause()
            } catch (_: Exception) {
                // Ignore
            }
        } else if (uiState.browserBackgroundAudio && activeUrl != null) {
            try {
                webView.onResume()
                webView.evaluateJavascript(
                    AdBlockScriptlets.buildStealthAndCosmeticScript(true),
                    null
                )
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    // Sync Desktop Mode default when user toggles it in App Settings while on Home Hub
    LaunchedEffect(uiState.browserDesktopDefault) {
        if (desktopDefaultSeen != uiState.browserDesktopDefault) {
            desktopDefaultSeen = uiState.browserDesktopDefault
            if (activeUrl == null) {
                isDesktopMode = uiState.browserDesktopDefault
                webView.settings.userAgentString =
                    if (isDesktopMode) DESKTOP_CHROME_UA else mobileUserAgent
            }
        }
    }

    // Pause/resume WebView across tab visibility changes respecting Browser Background Audio
    LaunchedEffect(isVisibleTab) {
        try {
            if (isVisibleTab) {
                webView.onResume()
            } else if (!uiState.browserBackgroundAudio) {
                webView.onPause()
            }
        } catch (_: Exception) {
            // Ignore
        }
    }

    // Clear WebView cache & history whenever triggered from App Settings
    LaunchedEffect(clearCacheSignal) {
        if (clearCacheSignal > 0) {
            try {
                webView.clearCache(true)
                webView.clearFormData()
                webView.clearHistory()
                canGoBack = false
                canGoForward = false
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    // Auto-hide brief cache cleared banner
    LaunchedEffect(showCacheClearedToast) {
        if (showCacheClearedToast) {
            delay(2000L)
            showCacheClearedToast = false
        }
    }

    // Activity lifecycle sync (keep audio playing when screen locks if Browser Background Audio is ON)
    DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
            try {
                when (event) {
                    Lifecycle.Event.ON_RESUME -> webView.onResume()
                    Lifecycle.Event.ON_PAUSE -> {
                        if (!bgAudioSetting) {
                            webView.onPause()
                        } else {
                            webView.onResume()
                        }
                    }

                    else -> Unit
                }
            } catch (_: Exception) {
                // Ignore
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Clean leak-free WebView teardown on composable disposal
    DisposableEffect(webView) {
        onDispose {
            exitFullscreenSafely()
            try {
                webView.stopLoading()
                webView.loadUrl("about:blank")
                webView.onPause()
                webView.removeAllViews()
                (webView.parent as? ViewGroup)?.removeView(webView)
                webView.destroy()
            } catch (_: Exception) {
                // Ignore teardown error
            }
        }
    }

    fun applyDesktopModeAndReload(enableDesktop: Boolean) {
        isDesktopMode = enableDesktop
        try {
            webView.settings.apply {
                userAgentString = if (enableDesktop) DESKTOP_CHROME_UA else mobileUserAgent
                useWideViewPort = true
                loadWithOverviewMode = true
            }
            val current = webView.url?.takeIf { it.isNotBlank() && it != "about:blank" } ?: activeUrl
            if (!current.isNullOrBlank()) {
                val adjustedUrl = if (enableDesktop && current.contains("://m.youtube.com")) {
                    current.replace("://m.youtube.com", "://www.youtube.com")
                } else if (!enableDesktop && current.contains("://www.youtube.com")) {
                    current.replace("://www.youtube.com", "://m.youtube.com")
                } else {
                    current
                }
                webView.loadUrl(adjustedUrl)
            }
        } catch (_: Exception) {
            // Ignore
        }
    }

    fun navigateToInput(rawInput: String) {
        val targetUrl = BrowserBookmarkCodec.normalizeInputToUrl(rawInput)
        focusManager.clearFocus()
        activeUrl = targetUrl
        urlInput = targetUrl
        isLoading = true
        try {
            webView.settings.userAgentString = if (isDesktopMode) DESKTOP_CHROME_UA else mobileUserAgent
            webView.onResume()
            webView.loadUrl(targetUrl)
        } catch (_: Exception) {
            // Ignore
        }
    }

    fun returnToHomeHub() {
        exitFullscreenSafely()
        focusManager.clearFocus()
        activeUrl = null
        urlInput = ""
        currentPageTitle = ""
        isLoading = false
        loadProgress = 0
        try {
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.clearHistory()
        } catch (_: Exception) {
            // Ignore
        }
        canGoBack = false
        canGoForward = false
    }

    // Handle Android Back button cleanly inside the Browser tab
    BackHandler(enabled = isVisibleTab) {
        when {
            customFullscreenView != null -> exitFullscreenSafely()
            activeUrl != null && webView.canGoBack() -> {
                try {
                    webView.goBack()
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

                // Clean frosted-glass URL / Google Search bar
                FrostedSearchBar(
                    value = urlInput,
                    placeholder = strings.browserSearchPlaceholder,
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
                        title = strings.browserQuickYouTube,
                        icon = Icons.Rounded.PlayArrow,
                        iconTint = Color(0xFFFF3B30),
                        onClick = { navigateToInput(youtubeUrl) },
                        modifier = Modifier.weight(1f)
                    )
                    QuickLaunchGlassTile(
                        title = strings.browserQuickTikTok,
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
                        title = strings.browserQuickMovies,
                        icon = Icons.Rounded.Movie,
                        iconTint = Color(0xFFFFD60A),
                        onClick = { navigateToInput(QUICK_URL_MOVIES) },
                        modifier = Modifier.weight(1f)
                    )
                    QuickLaunchGlassTile(
                        title = strings.browserQuickGoogle,
                        icon = Icons.Rounded.Public,
                        iconTint = palette.accent,
                        onClick = { navigateToInput(QUICK_URL_GOOGLE) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                // Editable Bookmarks / Favorites row with Add Site (+) button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IosSectionHeader(
                        text = strings.browserBookmarksHeader,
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
                            contentDescription = strings.browserAddSiteButton,
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.browserAddSiteButton,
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
                    // Minimal single frosted Add Site pill when no custom bookmarks saved yet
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
                            text = strings.browserAddSiteButton,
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
            // --- ACTIVE WEB PAGE VIEW WITH COMPACT FROSTED TOP BAR & THREE-DOT MENU (⋮) ---
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Compact frosted-glass browser toolbar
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
                                    if (webView.canGoBack()) {
                                        webView.goBack()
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
                                onClick = { if (webView.canGoForward()) webView.goForward() },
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
                                        webView.stopLoading()
                                        isLoading = false
                                    } else {
                                        webView.reload()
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
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = strings.browserMenuDesktopSite,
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

                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = strings.browserMenuAddBookmark,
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
                                            val pageUrl = webView.url?.takeIf { it.isNotBlank() && it != "about:blank" }
                                                ?: activeUrl.orEmpty()
                                            if (pageUrl.isNotBlank()) {
                                                val fallbackTitle = AdBlockFilterHostLabel(pageUrl)
                                                val title = currentPageTitle.ifBlank { fallbackTitle }
                                                onAddBookmark(title, pageUrl)
                                            }
                                        }
                                    )

                                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = strings.browserMenuHome,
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

                                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = strings.browserMenuClearCache,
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
                                            try {
                                                webView.clearCache(true)
                                                showCacheClearedToast = true
                                            } catch (_: Exception) {
                                                // Ignore
                                            }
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

                // Live WebView Canvas (padded above floating switcher pill when not fullscreen)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = 72.dp)
                ) {
                    AndroidView<WebView>(
                        factory = {
                            (webView.parent as? ViewGroup)?.removeView(webView)
                            webView
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Subtle auto-dismissing cache cleared confirmation pill
                    AnimatedVisibility(
                        visible = showCacheClearedToast,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF1C1C1E).copy(alpha = 0.92f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = strings.browserCacheClearedLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = IosColors.IosGreen
                            )
                        }
                    }
                }
            }
        }

        // Fullscreen Landscape Video Overlay
        val fsView = customFullscreenView
        if (fsView != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            setBackgroundColor(AndroidColor.BLACK)
                            (fsView.parent as? ViewGroup)?.removeView(fsView)
                            addView(
                                fsView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    // Clean OLED Add Site Bookmark Dialog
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
                    text = strings.browserAddSiteDialogTitle,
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
                                text = strings.browserSiteNamePlaceholder,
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
                                text = strings.browserSiteUrlPlaceholder,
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
                                AdBlockFilterHostLabel(normalized)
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

private fun AdBlockFilterHostLabel(url: String): String {
    return com.aurades.app.browser.AdBlockFilterMatcher.extractHost(url)
        ?.removePrefix("www.")
        ?.removePrefix("m.")
        ?.replaceFirstChar { it.uppercase() }
        ?: "Website"
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
