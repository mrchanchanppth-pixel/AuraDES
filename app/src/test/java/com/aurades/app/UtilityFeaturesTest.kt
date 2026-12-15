package com.aurades.app

import com.aurades.app.audio.ProceduralAmbientSynthesizer
import com.aurades.app.audio.SpeakerCleanerPcmGenerator
import com.aurades.app.data.AppLanguage
import com.aurades.app.data.FocusSoundOption
import com.aurades.app.data.SleepTimerPreset
import com.aurades.app.data.UtilityHelpers
import com.aurades.app.service.FocusSoundStateHolder
import com.aurades.app.service.SleepTimerStateHolder
import com.aurades.app.ui.i18n.stringsForLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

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
    fun focusSounds_providesAllUpgradedNaturalOptionsAndLegacyIdMigration() {
        assertEquals(5, FocusSoundOption.entries.size)
        val en = stringsForLanguage(AppLanguage.ENGLISH)
        val km = stringsForLanguage(AppLanguage.KHMER)

        assertEquals("Off", en.focusSoundLabel(FocusSoundOption.OFF))
        assertEquals("Soft Rain", en.focusSoundLabel(FocusSoundOption.SOFT_RAIN))
        assertEquals("Deep Brown Noise", en.focusSoundLabel(FocusSoundOption.DEEP_BROWN_NOISE))
        assertEquals("Ocean Waves", en.focusSoundLabel(FocusSoundOption.OCEAN_WAVES))
        assertEquals("Night Breeze", en.focusSoundLabel(FocusSoundOption.NIGHT_BREEZE))

        // Backward-compatible migration from legacy persisted IDs
        assertEquals(FocusSoundOption.SOFT_RAIN, FocusSoundOption.fromId("rain"))
        assertEquals(FocusSoundOption.DEEP_BROWN_NOISE, FocusSoundOption.fromId("white_noise"))
        assertEquals(FocusSoundOption.NIGHT_BREEZE, FocusSoundOption.fromId("soft_fireplace"))
        assertEquals(FocusSoundOption.OCEAN_WAVES, FocusSoundOption.fromId("ocean_waves"))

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
    fun safeVolumeMath_calculatesFlooredCeilingAndNeverExceedsLimit() {
        // Strict floor math on standard 15-step Android STREAM_MUSIC scale (never rounds above cap)
        assertEquals(12, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 15, limitPercent = 80))
        assertEquals(12, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 15, limitPercent = 85))
        assertEquals(10, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 15, limitPercent = 70))
        assertEquals(15, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 15, limitPercent = 100))

        // Higher-resolution 25-step and 150-step OEM scales
        assertEquals(21, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 25, limitPercent = 85))
        assertEquals(127, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 150, limitPercent = 85))

        // Out-of-range limit percent is clamped to 70..100
        assertEquals(10, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 15, limitPercent = 40))
        assertEquals(15, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 15, limitPercent = 140))

        // Respects non-zero minVolume
        assertEquals(12, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 15, limitPercent = 70, minVolume = 12))
        assertEquals(0, UtilityHelpers.calculateMaxAllowedVolumeIndex(maxVolume = 0, limitPercent = 85))

        // computeClampedVolume returns floored target only when current exceeds cap
        assertEquals(12, UtilityHelpers.computeClampedVolume(currentVolume = 15, maxVolume = 15, limitPercent = 85))
        assertEquals(12, UtilityHelpers.computeClampedVolume(currentVolume = 13, maxVolume = 15, limitPercent = 85))
        assertNull(UtilityHelpers.computeClampedVolume(currentVolume = 12, maxVolume = 15, limitPercent = 85))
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

    @Test
    fun speakerCleanerPcm_synthesizes165HzToneWithSmooth50msFades() {
        assertEquals(44_100, SpeakerCleanerPcmGenerator.SAMPLE_RATE)
        assertEquals(15, SpeakerCleanerPcmGenerator.DURATION_SECONDS)
        assertEquals(50, SpeakerCleanerPcmGenerator.FADE_MS)
        assertEquals(661_500, SpeakerCleanerPcmGenerator.TOTAL_SAMPLES)
        assertEquals(2_205, SpeakerCleanerPcmGenerator.FADE_SAMPLES)

        // Exact zero envelope at very start and very end (no clicks/pops)
        assertEquals(0.0, SpeakerCleanerPcmGenerator.envelopeAt(0), 1e-6)
        assertEquals(0.0, SpeakerCleanerPcmGenerator.envelopeAt(SpeakerCleanerPcmGenerator.TOTAL_SAMPLES - 1), 1e-6)
        assertEquals(1.0, SpeakerCleanerPcmGenerator.envelopeAt(SpeakerCleanerPcmGenerator.FADE_SAMPLES), 1e-6)
        assertTrue(
            SpeakerCleanerPcmGenerator.envelopeAt(SpeakerCleanerPcmGenerator.FADE_SAMPLES / 2) in 0.45..0.55
        )

        // Verify 1 second of steady-state tone has dominant 165 Hz frequency and strong clean amplitude
        val oneSecond = ShortArray(SpeakerCleanerPcmGenerator.SAMPLE_RATE)
        val written = SpeakerCleanerPcmGenerator.fillChunk(
            buffer = oneSecond,
            startSampleIndex = SpeakerCleanerPcmGenerator.SAMPLE_RATE,
            sampleCount = oneSecond.size
        )
        assertEquals(SpeakerCleanerPcmGenerator.SAMPLE_RATE, written)

        var peak = 0
        var risingZeroCrossings = 0
        for (i in 1 until written) {
            peak = maxOf(peak, abs(oneSecond[i].toInt()))
            if (oneSecond[i - 1] <= 0 && oneSecond[i] > 0) {
                risingZeroCrossings++
            }
        }
        assertTrue("Expected clean non-clipping peak amplitude, got $peak", peak in 28_000..32_767)
        assertTrue("Expected ~165 Hz rising zero crossings, got $risingZeroCrossings", risingZeroCrossings in 164..166)
    }

    @Test
    fun stereoBalanceGainsDb_restoresZeroAtCenterAndAttenuatesOppositeChannel() {
        assertEquals(0f, UtilityHelpers.balanceToNormalized(0), 1e-5f)
        assertEquals(0f, UtilityHelpers.balanceToNormalized(-2), 1e-5f)
        assertEquals(-1f, UtilityHelpers.balanceToNormalized(-50), 1e-5f)
        assertEquals(1f, UtilityHelpers.balanceToNormalized(50), 1e-5f)
        assertEquals(-0.5f, UtilityHelpers.balanceToNormalized(-25), 1e-5f)

        val (centerL, centerR) = UtilityHelpers.calculateStereoBalanceGainsDb(0f)
        assertEquals(0f, centerL, 1e-5f)
        assertEquals(0f, centerR, 1e-5f)

        val (left50L, left50R) = UtilityHelpers.calculateStereoBalanceGainsDb(-0.5f)
        assertEquals(0f, left50L, 1e-5f)
        assertTrue("Expected ~-6 dB on right channel, got $left50R", left50R in -6.5f..-5.5f)

        val (fullLeftL, fullLeftR) = UtilityHelpers.calculateStereoBalanceGainsDb(-1.0f)
        assertEquals(0f, fullLeftL, 1e-5f)
        assertEquals(UtilityHelpers.MAX_BALANCE_ATTENUATION_DB, fullLeftR, 1e-4f)

        val (right50L, right50R) = UtilityHelpers.calculateStereoBalanceGainsDb(0.5f)
        assertEquals(0f, right50R, 1e-5f)
        assertTrue("Expected ~-6 dB on left channel, got $right50L", right50L in -6.5f..-5.5f)

        for (step in -50..50 step 5) {
            val (l, r) = UtilityHelpers.calculateStereoBalanceGainsDb(UtilityHelpers.balanceToNormalized(step))
            assertTrue(l.isFinite() && l <= 0f && l >= UtilityHelpers.MAX_BALANCE_ATTENUATION_DB)
            assertTrue(r.isFinite() && r <= 0f && r >= UtilityHelpers.MAX_BALANCE_ATTENUATION_DB)
        }
    }

    @Test
    fun proceduralAmbientSynthesizer_producesCleanStereoAudioAcrossAllModes() {
        val synth = ProceduralAmbientSynthesizer(seed = 123456789L)
        val buffer = ShortArray(4096 * 2)

        // OFF must produce silence
        synth.setMode(FocusSoundOption.OFF)
        synth.fillStereoPcm(buffer, 4096)
        assertTrue(buffer.all { it == 0.toShort() })

        // Each active warm ambient mode produces smooth, non-silent, bounded stereo PCM with low HF harshness
        val activeModes = listOf(
            FocusSoundOption.SOFT_RAIN,
            FocusSoundOption.DEEP_BROWN_NOISE,
            FocusSoundOption.OCEAN_WAVES,
            FocusSoundOption.NIGHT_BREEZE
        )
        for (mode in activeModes) {
            synth.setMode(mode)
            synth.setVolumePercent(80)
            // Warm up multi-pole filters & smooth gain ramp
            repeat(4) { synth.fillStereoPcm(buffer, 4096) }

            var maxL = 0
            var maxR = 0
            var diffSum = 0.0
            var absSum = 0.0
            for (i in 0 until 4096) {
                val l = buffer[i * 2].toInt()
                val r = buffer[i * 2 + 1].toInt()
                maxL = maxOf(maxL, abs(l))
                maxR = maxOf(maxR, abs(r))
                if (i > 0) {
                    diffSum += abs(l - buffer[(i - 1) * 2].toInt())
                }
                absSum += abs(l)
            }
            assertTrue("Expected audible left channel for $mode, got $maxL", maxL > 50)
            assertTrue("Expected audible right channel for $mode, got $maxR", maxR > 50)
            assertTrue("Left channel clipped for $mode: $maxL", maxL <= Short.MAX_VALUE)
            assertTrue("Right channel clipped for $mode: $maxR", maxR <= Short.MAX_VALUE)

            // Smoothness metric: raw white noise has diff/abs ratio ~1.4; warm LP-filtered ambient stays < 0.65
            val roughnessRatio = diffSum / absSum.coerceAtLeast(1.0)
            assertTrue(
                "Expected warm low-pass smooth spectrum for $mode (no harsh hiss), got roughness=$roughnessRatio",
                roughnessRatio < 0.65
            )
        }

        // Volume 0% smoothly ramps down to silence
        synth.setVolumePercent(0)
        repeat(12) { synth.fillStereoPcm(buffer, 4096) }
        val residualPeak = buffer.maxOf { abs(it.toInt()) }
        assertTrue("Expected near-silence at 0% volume, got $residualPeak", residualPeak <= 5)

        // FocusSoundStateHolder transitions (built-in preset + custom uploaded track)
        FocusSoundStateHolder.reset()
        assertFalse(FocusSoundStateHolder.isServiceRunning())
        FocusSoundStateHolder.update(
            sound = FocusSoundOption.SOFT_RAIN,
            isPlaying = true,
            volumePercent = 70,
            isServiceRunning = true
        )
        assertTrue(FocusSoundStateHolder.isServiceRunning())
        assertTrue(FocusSoundStateHolder.state.value.isPlaying)
        assertEquals(FocusSoundOption.SOFT_RAIN, FocusSoundStateHolder.state.value.sound)

        FocusSoundStateHolder.update(
            sound = FocusSoundOption.OFF,
            isPlaying = true,
            volumePercent = 75,
            isServiceRunning = true,
            customTrackId = "track-1",
            customTrackName = "Lofi Rain"
        )
        assertTrue("Custom track should mark service playing even when built-in sound is OFF", FocusSoundStateHolder.state.value.isPlaying)
        assertEquals("track-1", FocusSoundStateHolder.state.value.customTrackId)
        assertEquals("Lofi Rain", FocusSoundStateHolder.state.value.customTrackName)

        FocusSoundStateHolder.reset(stoppedExternally = true)
        assertFalse(FocusSoundStateHolder.isServiceRunning())
        assertTrue(FocusSoundStateHolder.state.value.stoppedExternally)
        assertEquals(FocusSoundOption.OFF, FocusSoundStateHolder.state.value.sound)
        assertNull(FocusSoundStateHolder.state.value.customTrackId)
        FocusSoundStateHolder.reset()
    }
}
