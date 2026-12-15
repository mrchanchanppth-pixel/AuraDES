package com.aurades.app

import com.aurades.app.bluetooth.BluetoothCodecMapper
import com.aurades.app.browser.AdBlockFilterMatcher
import com.aurades.app.browser.AdBlockScriptlets
import com.aurades.app.data.BrowserBookmark
import com.aurades.app.data.BrowserBookmarkCodec
import com.aurades.app.data.MainNavigationPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserAndNavigationTest {

    @Test
    fun adBlockFilterMatcher_blocksDomainsSubdomainsAbpHostsAndPathsWhileAllowingCoreStreamsAndAuth() {
        val sampleRules = """
            ! EasyList / uBlock sample
            # Comment line
            ||doubleclick.net^
            ||googlesyndication.com^${'$'}third-party
            0.0.0.0 googleadservices.com
            127.0.0.1 popads.net
            taboola.com
            /pagead/
            /api/stats/ads
            ##.sponsored-box
            @@||allowed.example.com^
        """.trimIndent()

        val matcher = AdBlockFilterMatcher.parseRules(listOf(sampleRules))
        assertTrue(matcher.domainCount >= 5)
        assertTrue(matcher.patternCount >= 2)

        // Exact & parent-domain blocking (O(1) HashSet lookup)
        assertTrue(matcher.shouldBlock("https://doubleclick.net/pixel.gif", isMainFrame = false))
        assertTrue(matcher.shouldBlock("https://pubads.g.doubleclick.net/gampad/ads?sz=640x480", isMainFrame = false))
        assertTrue(matcher.shouldBlock("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", isMainFrame = false))
        assertTrue(matcher.shouldBlock("https://www.googleadservices.com/pagead/conversion.js", isMainFrame = false))
        assertTrue(matcher.shouldBlock("https://cdn.popads.net/pop.js", isMainFrame = false))
        assertTrue(matcher.shouldBlock("https://cdn.taboola.com/libtrc/impl.js", isMainFrame = false))

        // URL path rules block subresource ad endpoints, never breaking normal main-frame navigations
        assertTrue(matcher.shouldBlock("https://www.youtube.com/api/stats/ads?v=123", isMainFrame = false))
        assertTrue(matcher.shouldBlock("https://m.youtube.com/pagead/viewthroughconversion", isMainFrame = false))
        assertFalse(matcher.shouldBlock("https://www.youtube.com/watch?v=dQw4w9WgXcQ", isMainFrame = true))
        assertFalse(matcher.shouldBlock("https://www.tiktok.com/@creator/video/123", isMainFrame = true))

        // Explicit safe allowlist preserves Google logins and YouTube video CDN streams
        assertFalse(matcher.shouldBlock("https://accounts.google.com/ServiceLogin?continue=https://youtube.com", isMainFrame = true))
        assertFalse(matcher.shouldBlock("https://rr3---sn-abc.googlevideo.com/videoplayback?id=123", isMainFrame = false))
        assertFalse(matcher.shouldBlock("https://i.ytimg.com/vi/abc/hqdefault.jpg", isMainFrame = false))
        assertFalse(matcher.shouldBlock("https://fonts.gstatic.com/s/roboto/v30/font.woff2", isMainFrame = false))

        // Non-HTTP schemes are ignored cleanly
        assertFalse(matcher.shouldBlock("about:blank", isMainFrame = true))
        assertFalse(matcher.shouldBlock("data:text/html,<h1>Hi</h1>", isMainFrame = false))
    }

    @Test
    fun adBlockScriptlets_includeStealthAndConditionalBackgroundAudioVisibilityPatch() {
        val withBgAudio = AdBlockScriptlets.buildStealthAndCosmeticScript(allowBackgroundAudio = true)
        assertTrue(withBgAudio.contains("canRunAds"))
        assertTrue(withBgAudio.contains("ytp-ad-skip-button"))
        assertTrue(withBgAudio.contains("visibilityState"))
        assertTrue(withBgAudio.contains("__auraBgAudioPatched"))

        val withoutBgAudio = AdBlockScriptlets.buildStealthAndCosmeticScript(allowBackgroundAudio = false)
        assertTrue(withoutBgAudio.contains("canRunAds"))
        assertTrue(withoutBgAudio.contains("ytp-ad-skip-button"))
        assertFalse(withoutBgAudio.contains("__auraBgAudioPatched"))
    }

    @Test
    fun browserBookmarkCodec_roundTripsJsonAndNormalizesSearchOrUrlInputs() {
        val bookmarks = listOf(
            BrowserBookmark(id = "b1", title = "Twitch", url = "https://www.twitch.tv"),
            BrowserBookmark(id = "b2", title = "SoundCloud", url = "https://soundcloud.com")
        )
        val json = BrowserBookmarkCodec.encode(bookmarks)
        assertEquals(bookmarks, BrowserBookmarkCodec.decode(json))
        assertTrue(BrowserBookmarkCodec.decode(null).isEmpty())
        assertTrue(BrowserBookmarkCodec.decode("corrupt{").isEmpty())

        assertEquals("https://youtube.com", BrowserBookmarkCodec.normalizeInputToUrl("youtube.com"))
        assertEquals("https://example.org/watch", BrowserBookmarkCodec.normalizeInputToUrl("https://example.org/watch"))
        assertEquals("http://localhost:8080", BrowserBookmarkCodec.normalizeInputToUrl("http://localhost:8080"))
        assertEquals(
            "https://www.google.com/search?q=lofi+hip+hop+beats",
            BrowserBookmarkCodec.normalizeInputToUrl("lofi hip hop beats")
        )
        assertEquals("https://www.google.com", BrowserBookmarkCodec.normalizeInputToUrl("   "))
    }

    @Test
    fun mainNavigationPolicy_preventsAutoRedirectLoopOnManualBackAndResetsAfterDisconnect() {
        // Initial fresh connection on SCANNING auto-opens CONNECTED
        assertTrue(
            MainNavigationPolicy.shouldAutoOpenConnected(
                isBluetoothConnected = true,
                userNavigatedBack = false,
                currentRoute = "scanning"
            )
        )

        // Manual back (< AuraPod / System Back) sets userNavigatedBack=true -> NO redirect loop!
        assertFalse(
            MainNavigationPolicy.shouldAutoOpenConnected(
                isBluetoothConnected = true,
                userNavigatedBack = true,
                currentRoute = "scanning"
            )
        )
        assertTrue(
            MainNavigationPolicy.nextUserNavigatedBackFlag(
                wasConnected = true,
                isConnectedNow = true,
                currentFlag = true
            )
        )

        // Physical Bluetooth disconnect resets flag so next fresh connection auto-opens again
        assertFalse(
            MainNavigationPolicy.nextUserNavigatedBackFlag(
                wasConnected = true,
                isConnectedNow = false,
                currentFlag = true
            )
        )
        assertFalse(
            MainNavigationPolicy.nextUserNavigatedBackFlag(
                wasConnected = false,
                isConnectedNow = true,
                currentFlag = true
            )
        )

        // Disconnect forces return from device/tuning/utility routes, but NOT from settings
        assertTrue(MainNavigationPolicy.shouldForceReturnToScanningOnDisconnect(false, "connected"))
        assertTrue(MainNavigationPolicy.shouldForceReturnToScanningOnDisconnect(false, "tuning_sub_bass"))
        assertTrue(MainNavigationPolicy.shouldForceReturnToScanningOnDisconnect(false, "utility_sleep_timer"))
        assertFalse(MainNavigationPolicy.shouldForceReturnToScanningOnDisconnect(false, "settings/home"))
        assertFalse(MainNavigationPolicy.shouldForceReturnToScanningOnDisconnect(true, "connected"))
    }

    @Test
    fun universalBluetoothMode_acceptsAnyConnectedHeadsetWhileDefaultRemainsMonsterOnly() {
        // Default mode: strictly Monster Aura fit D02
        assertFalse(BluetoothCodecMapper.isTargetAuraConnected(true, "Sony WH-1000XM5", universalMode = false))
        assertTrue(BluetoothCodecMapper.isTargetAuraConnected(true, "Monster Aura fit D02", universalMode = false))

        // Universal Bluetooth Devices mode ON: accepts any real connected Bluetooth audio device name
        assertTrue(BluetoothCodecMapper.isTargetAuraConnected(true, "Sony WH-1000XM5", universalMode = true))
        assertTrue(BluetoothCodecMapper.isTargetAuraConnected(true, "AirPods Pro", universalMode = true))
        assertFalse(BluetoothCodecMapper.isTargetAuraConnected(true, "", universalMode = true))
        assertFalse(BluetoothCodecMapper.isTargetAuraConnected(true, null, universalMode = true))
        assertFalse(BluetoothCodecMapper.isTargetAuraConnected(false, "Sony WH-1000XM5", universalMode = true))
    }
}
