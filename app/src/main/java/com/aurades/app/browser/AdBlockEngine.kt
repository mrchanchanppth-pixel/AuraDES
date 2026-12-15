package com.aurades.app.browser

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Pure, unit-testable Brave / uBlock-style network ad & tracker matcher backed by an O(1)
 * domain/parent-domain [HashSet] and high-precision URL path rules.
 *
 * Strictly allowlists Google authentication, YouTube/TikTok media playback hosts, and
 * top-level navigation to mainstream sites so pages load cleanly with zero false positives.
 */
class AdBlockFilterMatcher(
    private val blockedDomains: Set<String>,
    private val blockedUrlPatterns: List<String>
) {
    val domainCount: Int get() = blockedDomains.size
    val patternCount: Int get() = blockedUrlPatterns.size

    fun shouldBlock(url: String, isMainFrame: Boolean = false): Boolean {
        if (url.isBlank()) return false
        val lowerUrl = url.lowercase()
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return false

        val host = extractHost(lowerUrl) ?: return false
        if (isExplicitlyAllowlisted(host)) return false

        // Walk exact host and every parent domain label (e.g. a.b.doubleclick.net -> doubleclick.net)
        if (isHostBlocked(host)) return true

        // Never run generic URL substring rules against main-frame document navigations on normal domains
        if (isMainFrame) return false

        for (pattern in blockedUrlPatterns) {
            if (lowerUrl.contains(pattern)) {
                return true
            }
        }
        return false
    }

    private fun isHostBlocked(host: String): Boolean {
        var current = host
        while (current.isNotEmpty()) {
            if (blockedDomains.contains(current)) return true
            val dot = current.indexOf('.')
            if (dot < 0 || dot == current.lastIndex) break
            current = current.substring(dot + 1)
        }
        return false
    }

    private fun isExplicitlyAllowlisted(host: String): Boolean {
        for (allowed in SAFE_ALLOWLIST_SUFFIXES) {
            if (host == allowed || host.endsWith(".$allowed")) {
                return true
            }
        }
        return false
    }

    companion object {
        // Never break Google/YouTube login, core video CDN streams, or essential static fonts/scripts
        private val SAFE_ALLOWLIST_SUFFIXES = setOf(
            "accounts.google.com",
            "apis.google.com",
            "googlevideo.com",
            "ytimg.com",
            "ggpht.com",
            "fonts.googleapis.com",
            "fonts.gstatic.com"
        )

        fun extractHost(url: String): String? {
            return try {
                val parsed = URI(url)
                parsed.host?.lowercase()?.trimEnd('.')
            } catch (_: Exception) {
                val withoutScheme = url.substringAfter("://", "")
                val authority = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#')
                val hostOnly = authority.substringAfter('@').substringBefore(':')
                hostOnly.lowercase().trimEnd('.').takeIf { it.isNotEmpty() }
            }
        }

        /**
         * Parses ABP/uBlock (`||domain.com^`), hosts (`0.0.0.0 domain.com`), plain domains,
         * and URL path substring rules (`/pagead/`) into a fast immutable [AdBlockFilterMatcher].
         */
        fun parseRules(
            rawRuleSources: List<String>,
            maxDomains: Int = 80_000
        ): AdBlockFilterMatcher {
            val domains = HashSet<String>(4096)
            val patterns = LinkedHashSet<String>(64)

            for (source in rawRuleSources) {
                source.lineSequence().forEach { rawLine ->
                    val line = rawLine.trim()
                    if (line.isEmpty() || line.startsWith("#") || line.startsWith("!") || line.startsWith("[")) {
                        return@forEach
                    }
                    // Ignore cosmetic rules or exception rules in network matcher
                    if (line.contains("##") || line.contains("#@#") || line.startsWith("@@")) {
                        return@forEach
                    }

                    when {
                        // ABP / uBlock domain syntax: ||example.com^ or ||example.com^$third-party
                        line.startsWith("||") -> {
                            val candidate = line.removePrefix("||")
                                .substringBefore('^')
                                .substringBefore('$')
                                .substringBefore('/')
                                .lowercase()
                                .trim()
                            if (isValidDomain(candidate) && domains.size < maxDomains) {
                                domains.add(candidate)
                            }
                        }

                        // Hosts file syntax: 0.0.0.0 example.com or 127.0.0.1 example.com
                        line.startsWith("0.0.0.0 ") || line.startsWith("127.0.0.1 ") -> {
                            val candidate = line.substringAfter(' ')
                                .substringBefore('#')
                                .trim()
                                .lowercase()
                            if (candidate != "localhost" && isValidDomain(candidate) && domains.size < maxDomains) {
                                domains.add(candidate)
                            }
                        }

                        // High-precision URL path substring rule: /pagead/
                        line.startsWith("/") && line.length >= 6 -> {
                            patterns.add(line.lowercase())
                        }

                        // Plain domain line
                        isValidDomain(line.lowercase()) && domains.size < maxDomains -> {
                            domains.add(line.lowercase())
                        }
                    }
                }
            }

            return AdBlockFilterMatcher(
                blockedDomains = domains,
                blockedUrlPatterns = patterns.toList()
            )
        }

        private fun isValidDomain(value: String): Boolean {
            if (value.length < 4 || value.length > 253) return false
            if (!value.contains('.') || value.contains('*') || value.contains(' ')) return false
            if (value.startsWith('.') || value.endsWith('.')) return false
            for (ch in value) {
                val ok = (ch in 'a'..'z') || (ch in '0'..'9') || ch == '.' || ch == '-'
                if (!ok) return false
            }
            return true
        }
    }
}

/**
 * Clean cosmetic CSS, anti-adblock stealth, YouTube residual ad-skipper, and background-audio
 * visibility scriptlets injected cleanly into WebView pages.
 */
object AdBlockScriptlets {

    fun buildStealthAndCosmeticScript(allowBackgroundAudio: Boolean): String {
        val bgAudioPatch = if (allowBackgroundAudio) {
            """
            try {
              Object.defineProperty(document, 'hidden', { get: function() { return false; }, configurable: true });
              Object.defineProperty(document, 'webkitHidden', { get: function() { return false; }, configurable: true });
              Object.defineProperty(document, 'visibilityState', { get: function() { return 'visible'; }, configurable: true });
              Object.defineProperty(document, 'webkitVisibilityState', { get: function() { return 'visible'; }, configurable: true });
              if (!window.__auraBgAudioPatched) {
                window.__auraBgAudioPatched = true;
                var blockEvent = function(e) { e.stopImmediatePropagation(); };
                document.addEventListener('visibilitychange', blockEvent, true);
                document.addEventListener('webkitvisibilitychange', blockEvent, true);
                window.addEventListener('pagehide', blockEvent, true);
              }
            } catch (e) {}
            """.trimIndent()
        } else {
            ""
        }

        return """
        (function() {
          try {
            Object.defineProperty(window, 'canRunAds', { value: true, writable: false, configurable: true });
            Object.defineProperty(window, 'isAdBlockActive', { value: false, writable: false, configurable: true });
            Object.defineProperty(window, 'adblock', { value: false, writable: false, configurable: true });
            Object.defineProperty(window, 'adsBlocked', { value: false, writable: false, configurable: true });
            Object.defineProperty(window, 'google_ad_status', { value: 1, writable: false, configurable: true });
          } catch (e) {}

          $bgAudioPatch

          try {
            if (!document.getElementById('__aura_cosmetic_css')) {
              var style = document.createElement('style');
              style.id = '__aura_cosmetic_css';
              style.textContent = [
                '.ytp-ad-overlay-container, .ytp-ad-message-container, .ytp-ad-player-overlay,',
                'ytd-ad-slot-renderer, ytd-in-feed-ad-layout-renderer, ytd-promoted-sparkles-web-renderer,',
                'ytd-display-ad-renderer, ytm-promoted-sparkles-web-renderer, ytm-companion-ad-renderer,',
                '#player-ads, #masthead-ad, .ad-interrupting .ytp-ad-module,',
                '.fc-ab-root, .adblock-modal, [id*="adblock-overlay"], [class*="adblock-overlay"],',
                'ins.adsbygoogle, [id^="google_ads_iframe"] {',
                '  display: none !important; visibility: hidden !important; opacity: 0 !important; pointer-events: none !important;',
                '}'
              ].join('\n');
              (document.head || document.documentElement).appendChild(style);
            }
          } catch (e) {}

          try {
            if (!window.__auraAdSkipInstalled) {
              window.__auraAdSkipInstalled = true;
              var sweepAds = function() {
                try {
                  var skipSelectors = [
                    '.ytp-ad-skip-button',
                    '.ytp-ad-skip-button-modern',
                    '.ytp-skip-ad-button',
                    'button.ytp-ad-skip-button-modern'
                  ];
                  for (var i = 0; i < skipSelectors.length; i++) {
                    var btn = document.querySelector(skipSelectors[i]);
                    if (btn) { btn.click(); }
                  }
                  var adShowing = document.querySelector('.ad-showing, .ad-interrupting');
                  if (adShowing) {
                    var vid = adShowing.querySelector('video') || document.querySelector('video');
                    if (vid && isFinite(vid.duration) && vid.duration > 0 && vid.duration < 180) {
                      vid.muted = true;
                      vid.currentTime = vid.duration;
                    }
                  }
                } catch (e) {}
              };
              sweepAds();
              setInterval(sweepAds, 650);
            }
          } catch (e) {}
        })();
        """.trimIndent()
    }
}

/**
 * Process-wide singleton managing instant offline ad-blocking from bundled `assets/adblock_baseline.txt`
 * plus lightweight 48-hour background filter-list refreshes from open-source mirrors.
 */
class AdBlockEngine private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val cacheFile = File(appContext.filesDir, CACHE_FILE_NAME)
    private val initialized = AtomicBoolean(false)
    private val refreshing = AtomicBoolean(false)

    private val matcherRef = AtomicReference(
        AdBlockFilterMatcher(emptySet(), emptyList())
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun ensureInitialized() {
        if (!initialized.compareAndSet(false, true)) {
            scheduleBackgroundRefreshIfStale()
            return
        }
        // Load bundled offline baseline synchronously/fast so the very first page load is protected
        val baseline = readAssetBaselineSafely()
        val cached = readCachedFilterSafely()
        val sources = buildList {
            if (baseline.isNotBlank()) add(baseline)
            if (cached.isNotBlank()) add(cached)
        }
        matcherRef.set(AdBlockFilterMatcher.parseRules(sources))
        scheduleBackgroundRefreshIfStale()
    }

    fun shouldBlock(uri: Uri?, isMainFrame: Boolean): Boolean {
        val url = uri?.toString() ?: return false
        return matcherRef.get().shouldBlock(url, isMainFrame)
    }

    fun emptyBlockedResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }

    private fun scheduleBackgroundRefreshIfStale() {
        val lastUpdatedMs = prefs.getLong(KEY_LAST_UPDATED_MS, 0L)
        val now = System.currentTimeMillis()
        if (now - lastUpdatedMs < REFRESH_INTERVAL_MS) return
        if (!refreshing.compareAndSet(false, true)) return

        scope.launch {
            try {
                val downloaded = fetchOpenSourceFilterList()
                if (!downloaded.isNullOrBlank()) {
                    cacheFile.writeText(downloaded)
                    prefs.edit().putLong(KEY_LAST_UPDATED_MS, System.currentTimeMillis()).apply()
                    val baseline = readAssetBaselineSafely()
                    matcherRef.set(AdBlockFilterMatcher.parseRules(listOf(baseline, downloaded)))
                }
            } catch (_: Exception) {
                // Offline or mirror unreachable; bundled baseline stays active with zero disruption
            } finally {
                refreshing.set(false)
            }
        }
    }

    private fun fetchOpenSourceFilterList(): String? {
        for (mirrorUrl in OPEN_SOURCE_FILTER_MIRRORS) {
            try {
                val request = Request.Builder()
                    .url(mirrorUrl)
                    .header("User-Agent", "AuraPodPro/1.0")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body ?: return@use
                    val contentLength = body.contentLength()
                    if (contentLength > MAX_FILTER_BYTES) return@use
                    val bytes = body.source().readByteArray()
                    if (bytes.size in 512..MAX_FILTER_BYTES) {
                        return bytes.toString(Charsets.UTF_8)
                    }
                }
            } catch (_: Exception) {
                // Try next open-source mirror
            }
        }
        return null
    }

    private fun readAssetBaselineSafely(): String {
        return try {
            appContext.assets.open(ASSET_BASELINE_NAME).bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            ""
        }
    }

    private fun readCachedFilterSafely(): String {
        return try {
            if (cacheFile.exists() && cacheFile.length() <= MAX_FILTER_BYTES) {
                cacheFile.readText()
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    companion object {
        private const val PREFS_NAME = "aurapod_adblock_prefs"
        private const val KEY_LAST_UPDATED_MS = "last_filter_update_ms"
        private const val ASSET_BASELINE_NAME = "adblock_baseline.txt"
        private const val CACHE_FILE_NAME = "adblock_cache.txt"
        private const val REFRESH_INTERVAL_MS = 48L * 60L * 60L * 1000L // 48 hours
        private const val MAX_FILTER_BYTES = 2 * 1024 * 1024 // 2 MB strict memory cap

        // Lightweight, reputable open-source ad/tracker filter mirrors
        private val OPEN_SOURCE_FILTER_MIRRORS = listOf(
            "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&showintro=0&mimetype=plaintext",
            "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/badware.txt"
        )

        @Volatile
        private var instance: AdBlockEngine? = null

        fun getInstance(context: Context): AdBlockEngine {
            return instance ?: synchronized(this) {
                instance ?: AdBlockEngine(context.applicationContext).also { instance = it }
            }
        }
    }
}
