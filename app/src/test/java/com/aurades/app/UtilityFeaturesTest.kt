package com.aurades.app

import com.aurades.app.data.AppLanguage
import com.aurades.app.data.FocusSoundOption
import com.aurades.app.data.SleepTimerPreset
import com.aurades.app.data.UtilityHelpers
import com.aurades.app.ui.i18n.stringsForLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UtilityFeaturesTest {

    @Test
    fun safeVolumeLimiter_clamps70To100AndFormatsUnbracketedMainRowValue() {
        assertEquals(70, UtilityHelpers.clampSafeVolume(40))
        assertEquals(85, UtilityHelpers.clampSafeVolume(85))
        assertEquals(100, UtilityHelpers.clampSafeVolume(130))

        val en = stringsForLanguage(AppLanguage.ENGLISH)
        assertEquals("85% Max", en.safeVolumeRowValue(enabled = true, limitPercent = 85))
        assertEquals("Off", en.safeVolumeRowValue(enabled = false, limitPercent = 85))
        assertFalse(en.safeVolumeRowValue(true, 85).contains("("))
    }

    @Test
    fun sleepTimer_formatsCountdownAndPopulatesAllFivePresets() {
        assertEquals(5, SleepTimerPreset.entries.size)
        assertEquals(0, SleepTimerPreset.OFF.totalSeconds)
        assertEquals(900, SleepTimerPreset.MIN_15.totalSeconds)
        assertEquals(1800, SleepTimerPreset.MIN_30.totalSeconds)
        assertEquals(2700, SleepTimerPreset.MIN_45.totalSeconds)
        assertEquals(3600, SleepTimerPreset.HOUR_1.totalSeconds)

        assertEquals("00:00", UtilityHelpers.formatCountdown(0))
        assertEquals("15:00", UtilityHelpers.formatCountdown(900))
        assertEquals("04:09", UtilityHelpers.formatCountdown(249))

        val en = stringsForLanguage(AppLanguage.ENGLISH)
        val km = stringsForLanguage(AppLanguage.KHMER)
        assertEquals("Off", en.sleepTimerRowValue(SleepTimerPreset.OFF, 0))
        assertEquals("14:55", en.sleepTimerRowValue(SleepTimerPreset.MIN_15, 895))

        SleepTimerPreset.entries.forEach { preset ->
            assertTrue(en.sleepTimerPresetLabel(preset).isNotBlank())
            assertTrue(km.sleepTimerPresetLabel(preset).isNotBlank())
        }
    }

    @Test
    fun focusSounds_providesAllAmbientOptionsInEnglishAndKhmer() {
        assertEquals(5, FocusSoundOption.entries.size)
        val en = stringsForLanguage(AppLanguage.ENGLISH)
        val km = stringsForLanguage(AppLanguage.KHMER)

        assertEquals("Off", en.focusSoundLabel(FocusSoundOption.OFF))
        assertEquals("Rain", en.focusSoundLabel(FocusSoundOption.RAIN))
        assertEquals("Ocean Waves", en.focusSoundLabel(FocusSoundOption.OCEAN_WAVES))
        assertEquals("Soft Fireplace", en.focusSoundLabel(FocusSoundOption.SOFT_FIREPLACE))
        assertEquals("White Noise", en.focusSoundLabel(FocusSoundOption.WHITE_NOISE))

        FocusSoundOption.entries.forEach { option ->
            assertTrue(en.focusSoundLabel(option).isNotBlank())
            assertTrue(en.focusSoundDesc(option).isNotBlank())
            assertTrue(km.focusSoundLabel(option).isNotBlank())
            assertTrue(km.focusSoundDesc(option).isNotBlank())
        }
    }

    @Test
    fun audioBalance_snapsNearCenterAndFormatsUnbracketedLabels() {
        assertEquals(0, UtilityHelpers.snapAudioBalance(0))
        assertEquals(0, UtilityHelpers.snapAudioBalance(2))
        assertEquals(0, UtilityHelpers.snapAudioBalance(-2))
        assertEquals(-25, UtilityHelpers.snapAudioBalance(-25))
        assertEquals(50, UtilityHelpers.snapAudioBalance(80))
        assertEquals(-50, UtilityHelpers.snapAudioBalance(-80))

        val en = stringsForLanguage(AppLanguage.ENGLISH)
        assertEquals("Center", en.balanceRowValue(balance = 0, isCleaning = false))
        assertEquals("L 20%", en.balanceRowValue(balance = -20, isCleaning = false))
        assertEquals("R 35%", en.balanceRowValue(balance = 35, isCleaning = false))
        assertEquals("Cleaning", en.balanceRowValue(balance = 0, isCleaning = true))
        assertFalse(en.balanceRowValue(-20, false).contains("("))
    }
}
