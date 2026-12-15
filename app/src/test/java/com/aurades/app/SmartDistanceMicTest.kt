package com.aurades.app

import com.aurades.app.data.ActiveVoiceInputRoute
import com.aurades.app.data.AppLanguage
import com.aurades.app.data.SmartDistanceMicHysteresis
import com.aurades.app.data.SmartMicRoutingMode
import com.aurades.app.ui.i18n.stringsForLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartDistanceMicTest {

    @Test
    fun autoDistanceHysteresis_switchesOnlyAfterSustainedAwayDebounceAndHoldsDeadBand() {
        val h = SmartDistanceMicHysteresis(SmartMicRoutingMode.AUTO_DISTANCE)

        // Default near phone -> Phone Mic active
        assertEquals(ActiveVoiceInputRoute.PHONE_MIC, h.snapshot().activeRoute)
        assertTrue(h.snapshot().isNearPhone)

        // Strong near RSSI (-58 dBm) stays on Phone Mic
        var s = h.onRssiSample(-58, timestampMs = 1_000L)
        assertEquals(ActiveVoiceInputRoute.PHONE_MIC, s.activeRoute)
        assertTrue(s.isNearPhone)
        assertTrue(s.rssiAvailable)

        // Hysteresis dead-band (-67 dBm) must NOT flip
        s = h.onRssiSample(-67, timestampMs = 2_000L)
        assertEquals(ActiveVoiceInputRoute.PHONE_MIC, s.activeRoute)

        // Brief dip below -70 dBm (< 1.5s debounce) must NOT flip
        s = h.onRssiSample(-74, timestampMs = 3_000L)
        assertEquals(ActiveVoiceInputRoute.PHONE_MIC, s.activeRoute)
        s = h.onRssiSample(-73, timestampMs = 4_000L) // only 1.0s elapsed
        assertEquals(ActiveVoiceInputRoute.PHONE_MIC, s.activeRoute)

        // Sustained away (>= 1.5s elapsed since 3000 ms) switches cleanly to Earbud Mic
        s = h.onRssiSample(-72, timestampMs = 4_500L)
        assertEquals(ActiveVoiceInputRoute.EARBUD_MIC, s.activeRoute)
        assertFalse(s.isNearPhone)

        // Dead-band (-68 dBm) while away stays cleanly on Earbud Mic
        s = h.onRssiSample(-68, timestampMs = 6_000L)
        assertEquals(ActiveVoiceInputRoute.EARBUD_MIC, s.activeRoute)

        // Returning near phone (-62 dBm >= -65 dBm) confirms after 1.0s debounce
        s = h.onRssiSample(-62, timestampMs = 7_000L)
        assertEquals(ActiveVoiceInputRoute.EARBUD_MIC, s.activeRoute)
        s = h.onRssiSample(-60, timestampMs = 8_000L)
        assertEquals(ActiveVoiceInputRoute.PHONE_MIC, s.activeRoute)
        assertTrue(s.isNearPhone)
    }

    @Test
    fun manualPhoneAndEarbudModes_overrideRssiAndFallbackSafelyWhenRssiUnavailable() {
        val h = SmartDistanceMicHysteresis(SmartMicRoutingMode.AUTO_DISTANCE)

        // Explicit Phone Mic locks to Phone Mic even with weak RSSI
        var s = h.setMode(SmartMicRoutingMode.PHONE_MIC)
        assertEquals(ActiveVoiceInputRoute.PHONE_MIC, s.activeRoute)
        s = h.onRssiSample(-82, timestampMs = 1_000L)
        s = h.onRssiSample(-85, timestampMs = 5_000L)
        assertEquals(ActiveVoiceInputRoute.PHONE_MIC, s.activeRoute)

        // Explicit Earbud Mic locks to Earbud Mic even when right next to phone
        s = h.setMode(SmartMicRoutingMode.EARBUD_MIC)
        assertEquals(ActiveVoiceInputRoute.EARBUD_MIC, s.activeRoute)
        s = h.onRssiSample(-45, timestampMs = 6_000L)
        assertEquals(ActiveVoiceInputRoute.EARBUD_MIC, s.activeRoute)

        // Switching back to Auto with null/unavailable RSSI safely defaults to crisp Phone Mic
        h.setMode(SmartMicRoutingMode.AUTO_DISTANCE)
        s = h.onRssiSample(null, timestampMs = 9_000L)
        assertEquals(ActiveVoiceInputRoute.PHONE_MIC, s.activeRoute)
        assertFalse(s.rssiAvailable)
        assertNull(s.lastRssiDbm)
    }

    @Test
    fun smartMicLocalization_populatesEnglishAndKhmerLabelsAndStatusPills() {
        val en = stringsForLanguage(AppLanguage.ENGLISH)
        val km = stringsForLanguage(AppLanguage.KHMER)

        SmartMicRoutingMode.entries.forEach { mode ->
            assertEquals(mode, SmartMicRoutingMode.fromId(mode.id))
            assertTrue(en.smartMicModeLabel(mode).isNotBlank())
            assertTrue(en.smartMicModeDesc(mode).isNotBlank())
            assertTrue(km.smartMicModeLabel(mode).isNotBlank())
            assertTrue(km.smartMicModeDesc(mode).isNotBlank())
        }

        val h = SmartDistanceMicHysteresis(SmartMicRoutingMode.AUTO_DISTANCE)
        assertEquals("Near Phone • Phone Mic Active", en.smartMicLiveStatusLabel(h.snapshot()))

        h.onRssiSample(-75, 1_000L)
        val away = h.onRssiSample(-75, 3_000L)
        assertEquals("Away • Earbud Mic Active", en.smartMicLiveStatusLabel(away))
        assertTrue(km.smartMicLiveStatusLabel(away).isNotBlank())
    }
}
