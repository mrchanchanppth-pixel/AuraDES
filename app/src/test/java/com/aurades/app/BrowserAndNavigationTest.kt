package com.aurades.app

import com.aurades.app.bluetooth.BluetoothCodecMapper
import com.aurades.app.browser.FaviconUrlHelper
import com.aurades.app.browser.GeckoBrowserManager
import com.aurades.app.browser.GeckoDownloadHelper
import com.aurades.app.browser.GeckoExtensionFilter
import com.aurades.app.browser.InstalledExtensionInfo
import com.aurades.app.data.AppLanguage
import com.aurades.app.data.BrowserBookmark
import com.aurades.app.data.BrowserBookmarkCodec
import com.aurades.app.data.BrowserHistoryCodec
import com.aurades.app.data.BrowserHistoryEntry
import com.aurades.app.data.MainNavigationPolicy
import com.aurades.app.ui.i18n.EnglishStrings
import com.aurades.app.ui.i18n.KhmerStrings
import com.aurades.app.ui.i18n.stringsForLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserAndNavigationTest {

    @Test
    fun browserHistoryCodec_roundTripsJsonDeduplicatesConsecutiveVisitsAndCapsSize() {
        var nextId = 1
        val genId = { "h${nextId++}" }

        var list = emptyList<BrowserHistoryEntry>()
        // Ignores non-HTTP(S) schemes like about:blank
        list = BrowserHistoryCodec.recordVisit(list, "Blank", "about:blank", 1_700_000_000_000L, genId)
        assertTrue(list.isEmpty())

        // Records valid visit
        list = BrowserHistoryCodec.recordVisit(list, null, "https://m.youtube.com/watch?v=1", 1_700_000_001_000L, genId)
        assertEquals(1, list.size)
        assertEquals("youtube.com", list[0].title)

        // Consecutive visit to same URL updates title & timestamp without creating duplicate row
        list = BrowserHistoryCodec.recordVisit(list, "Lofi Beats Live", "https://m.youtube.com/watch?v=1", 1_700_000_005_000L, genId)
        assertEquals(1, list.size)
        assertEquals("Lofi Beats Live", list[0].title)
        assertEquals(1_700_000_005_000L, list[0].visitedAtMs)

        // New URL prepends at index 0
        list = BrowserHistoryCodec.recordVisit(list, "TikTok", "https://www.tiktok.com/@music", 1_700_000_010_000L, genId)
        assertEquals(2, list.size)
        assertEquals("TikTok", list[0].title)
        assertEquals("Lofi Beats Live", list[1].title)

        // JSON encode/decode round-trip and corrupt-input safety
        val encoded = BrowserHistoryCodec.encode(list)
        assertEquals(list, BrowserHistoryCodec.decode(encoded))
        assertTrue(BrowserHistoryCodec.decode(null).isEmpty())
        assertTrue(BrowserHistoryCodec.decode("corrupt{").isEmpty())

        // Strict MAX_HISTORY_ENTRIES cap
        var capped = emptyList<BrowserHistoryEntry>()
        for (i in 1..250) {
            capped = BrowserHistoryCodec.recordVisit(
                existing = capped,
                title = "Page $i",
                url = "https://example.com/page/$i",
                timestampMs = 1_700_000_000_000L + i * 1000L,
                idGenerator = { "id-$i" }
            )
        }
        assertEquals(BrowserHistoryCodec.MAX_HISTORY_ENTRIES, capped.size)
        assertEquals("Page 250", capped.first().title)
        assertTrue(BrowserHistoryCodec.formatTimestamp(1_700_000_000_000L).isNotBlank())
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
    fun geckoDownloadHelper_extractsFilenamesFromContentDispositionAndUrlSafely() {
        val fromHeader = GeckoDownloadHelper.extractDownloadSpec(
            uri = "https://cdn.example.com/dl?id=42",
            headers = mapOf(
                "Content-Disposition" to "attachment; filename=\"AuraPod_Track.mp3\"",
                "Content-Type" to "audio/mpeg; charset=utf-8"
            )
        )
        assertNotNull(fromHeader)
        assertEquals("AuraPod_Track.mp3", fromHeader?.fileName)
        assertEquals("audio/mpeg", fromHeader?.mimeType)

        val fromUtf8Header = GeckoDownloadHelper.extractDownloadSpec(
            uri = "https://cdn.example.com/file",
            headers = mapOf(
                "content-disposition" to "attachment; filename*=UTF-8''my%20movie%202026.mp4",
                "content-type" to "video/mp4"
            )
        )
        assertEquals("my movie 2026.mp4", fromUtf8Header?.fileName)

        val fromUrl = GeckoDownloadHelper.extractDownloadSpec(
            uri = "https://releases.example.com/files/sample-audio.flac?token=abc",
            headers = emptyMap()
        )
        assertEquals("sample-audio.flac", fromUrl?.fileName)
        assertEquals("application/octet-stream", fromUrl?.mimeType)

        // Sanitizes unsafe path characters and rejects non-HTTP(S) schemes
        assertEquals("bad_name_.zip", GeckoDownloadHelper.sanitizeFileName("../bad/name*.zip"))
        assertNull(GeckoDownloadHelper.extractDownloadSpec("javascript:alert(1)", emptyMap()))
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

        // Manual back (< AuraPod / System Back) sets userNavigatedBack=true -> NO redirect loop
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

    @Test
    fun browserLocalization_bothEnglishAndKhmerInstantiateCleanlyUnderJvmLimits() {
        val en = stringsForLanguage(AppLanguage.ENGLISH)
        val km = stringsForLanguage(AppLanguage.KHMER)
        assertEquals(EnglishStrings, en)
        assertEquals(KhmerStrings, km)

        assertTrue(en.browser.tabBrowserLabel.isNotBlank())
        assertTrue(en.browser.browserMenuDesktopSite.isNotBlank())
        assertTrue(en.browser.browserMenuHistory.isNotBlank())
        assertTrue(en.browser.browserMenuDownloads.isNotBlank())
        assertTrue(en.browser.browserMenuExtensions.isNotBlank())
        assertTrue(en.browser.browserMenuDevTools.isNotBlank())
        assertTrue(en.browser.extensionsDevModeLabel.isNotBlank())
        assertTrue(en.browser.extensionsLoadUnpackedButton.isNotBlank())
        assertTrue(en.browser.devToolsInspectBadge.isNotBlank())

        assertTrue(km.browser.tabBrowserLabel.isNotBlank())
        assertTrue(km.browser.browserMenuDesktopSite.isNotBlank())
        assertTrue(km.browser.browserMenuHistory.isNotBlank())
        assertTrue(km.browser.browserMenuDownloads.isNotBlank())
        assertTrue(km.browser.browserMenuExtensions.isNotBlank())
        assertTrue(km.browser.browserMenuDevTools.isNotBlank())
        assertTrue(km.browser.extensionsDevModeLabel.isNotBlank())
        assertTrue(km.browser.extensionsLoadUnpackedButton.isNotBlank())
        assertTrue(km.browser.devToolsInspectBadge.isNotBlank())
    }

    @Test
    fun faviconUrlHelper_buildsGoogleS2FaviconUrlsAndMonogramFallbacksCleanly() {
        assertEquals(
            "https://www.google.com/s2/favicons?domain=www.twitch.tv&sz=128",
            FaviconUrlHelper.buildGoogleFaviconUrl("https://www.twitch.tv/directory")
        )
        assertEquals(
            "https://www.google.com/s2/favicons?domain=m.youtube.com&sz=128",
            FaviconUrlHelper.buildGoogleFaviconUrl("m.youtube.com/watch?v=123")
        )
        assertNull(FaviconUrlHelper.buildGoogleFaviconUrl("about:blank"))
        assertNull(FaviconUrlHelper.buildGoogleFaviconUrl("   "))

        assertEquals("T", FaviconUrlHelper.extractInitialLetter("Twitch", "https://www.twitch.tv"))
        assertEquals("Y", FaviconUrlHelper.extractInitialLetter("", "https://m.youtube.com"))
        assertEquals("W", FaviconUrlHelper.extractInitialLetter(null, "invalid"))
    }

    @Test
    fun geckoExtensionFilter_hidesInternalDevToolsPinsUBlockFirstAndProtectsBuiltInRemoval() {
        val uBlock = InstalledExtensionInfo(
            id = GeckoBrowserManager.UBLOCK_EXTENSION_ID,
            name = "uBlock Origin",
            version = "1.77.4",
            description = "Efficient wide-spectrum content blocker",
            enabled = true,
            isBuiltIn = true,
            optionsPageUrl = "moz-extension://abc/dashboard.html"
        )
        val devTools = InstalledExtensionInfo(
            id = GeckoBrowserManager.DEVTOOLS_EXTENSION_ID,
            name = "AuraPod DevTools Bridge",
            version = "1.0.0",
            description = "Internal bridge",
            enabled = true,
            isBuiltIn = true,
            optionsPageUrl = null
        )
        val darkReader = InstalledExtensionInfo(
            id = "addon@darkreader.org",
            name = "Dark Reader",
            version = "4.9.9",
            description = "Dark mode for every website",
            enabled = true,
            isBuiltIn = false,
            optionsPageUrl = "moz-extension://def/options.html"
        )
        val sponsorBlock = InstalledExtensionInfo(
            id = "sponsorBlocker@ajay.app",
            name = "SponsorBlock",
            version = "5.8",
            description = "Skip YouTube sponsorships",
            enabled = false,
            isBuiltIn = false,
            optionsPageUrl = "moz-extension://ghi/options.html"
        )

        val sorted = GeckoExtensionFilter.filterAndSortForUser(
            listOf(sponsorBlock, devTools, darkReader, uBlock)
        )
        assertEquals(3, sorted.size)
        assertEquals(GeckoBrowserManager.UBLOCK_EXTENSION_ID, sorted[0].id)
        assertEquals("Dark Reader", sorted[1].name)
        assertEquals("SponsorBlock", sorted[2].name)

        // Internal built-in uBlock Origin cannot be removed; user extensions can
        assertFalse(sorted[0].canRemove)
        assertTrue(sorted[1].canRemove)
        assertTrue(sorted[2].canRemove)
    }
}
