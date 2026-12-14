package com.aurades.app

import com.aurades.app.data.AppLanguage
import com.aurades.app.data.FocusSoundOption
import com.aurades.app.data.SleepTimerPreset
import com.aurades.app.data.UtilityHelpers
import com.aurades.app.service.SleepTimerStateHolder
import com.aurades.app.ui.i18n.stringsForLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun safeVolumeMath_calculatesRoundedCeilingAndClampsOnlyWhenExceeded() {
        // Standard 15-step Android STREAM_MUSIC scale
        assertEquals(13, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 15, limitPercent = 85))
        assertEquals(11, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 15, limitPercent = 70))
        assertEquals(15, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 15, limitPercent = 100))

        // Higher-resolution 25-step and 150-step OEM scales
        assertEquals(21, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 25, limitPercent = 85))
        assertEquals(128, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 150, limitPercent = 85))

        // Out-of-range limit percent is clamped to 70..100
        assertEquals(11, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 15, limitPercent = 40))
        assertEquals(15, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 15, limitPercent = 140))

        // Respects non-zero minVolume
        assertEquals(12, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 15, limitPercent = 70, minVolume = 12))
        assertEquals(0, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 0, limitPercent = 85))

        // computeClampedVolume returns target only when current exceeds ceiling
        assertEquals(13, UtilityHelpers.computeClampedVolume(currentVolume = 15, maxVolume = 15, limitPercent = 85))
        assertEquals(13, UtilityHelpers.computeClampedVolume(currentVolume = 14, maxVolume = 15, limitPercent = 85))
        assertNull(UtilityHelpers.computeClampedVolume(currentVolume = 13, maxVolume = 15, limitPercent = 85))
        assertNull(UtilityHelpers.computeClampedVolume(currentVolume = 8, maxVolume = 15, limitPercent = 85))
    }

    @Test
    fun sleepTimerPresetFromIdAndStateHolder_syncActivePausedAndResetStates() {
        assertEquals(SleepTimerPreset.OFF, SleepTimerPreset.fromId(null))
        assertEquals(SleepTimerPreset.OFF, SleepTimerPreset.fromId("unknown"))
        SleepTimerPreset.entries.forEach { preset ->
            assertEquals(preset, SleepTimerPreset.fromId(preset.id))
        }

        SleepTimerStateHolder.reset()
        assertFalse(SleepTimerStateHolder.state.value.isActive)
        assertFalse(SleepTimerStateHolder.isServiceRunning())

        SleepTimerStateHolder.update(
            preset = SleepTimerPreset.MIN_15,
            remainingSeconds = 900,
            isPaused = false,
            isServiceRunning = true
        )
        assertTrue(SleepTimerStateHolder.state.value.isActive)
        assertTrue(SleepTimerStateHolder.isServiceRunning())
        assertEquals(900, SleepTimerStateHolder.state.value.remainingSeconds)
        assertFalse(SleepTimerStateHolder.state.value.isPaused)

        SleepTimerStateHolder.update(
            preset = SleepTimerPreset.MIN_15,
            remainingSeconds = 842,
            isPaused = true,
            isServiceRunning = true
        )
        assertTrue(SleepTimerStateHolder.state.value.isActive)
        assertTrue(SleepTimerStateHolder.state.value.isPaused)
        assertEquals(842, SleepTimerStateHolder.state.value.remainingSeconds)

        // Reaching 0 seconds normalizes preset back to OFF and clears paused flag
        SleepTimerStateHolder.update(
            preset = SleepTimerPreset.MIN_15,
            remainingSeconds = 0,
            isPaused = true,
            isServiceRunning = false
        )
        assertEquals(SleepTimerPreset.OFF, SleepTimerStateHolder.state.value.preset)
        assertFalse(SleepTimerStateHolder.state.value.isActive)
        assertFalse(SleepTimerStateHolder.state.value.isPaused)
        assertFalse(SleepTimerStateHolder.isServiceRunning())

        SleepTimerStateHolder.reset()
    }
}
