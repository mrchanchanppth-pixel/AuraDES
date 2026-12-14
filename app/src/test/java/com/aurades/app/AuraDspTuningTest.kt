package com.aurades.app

import com.aurades.app.audio.AuraDspTuning
import com.aurades.app.data.SoundMode
import com.aurades.app.data.SubBassPreset
import com.aurades.app.data.SurroundPreset
import com.aurades.app.data.UtilityHelpers
import com.aurades.app.data.VocalPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraDspTuningTest {

    @Test
    fun android15AidlConstraints_strictly10EqBandsAnd3MbcBandsWithAscendingCutoffs() {
        // Android 15 AIDL DynamicsProcessing silently breaks > 32 bands; strictly enforce 10 bands (<= 16)
        assertEquals(10, AuraDspTuning.EQ_BAND_COUNT)
        assertTrue(AuraDspTuning.EQ_BAND_COUNT <= 16)
        assertEquals(10, AuraDspTuning.EQ_CENTER_FREQUENCIES_HZ.size)
        assertEquals(10, AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ.size)
        assertEquals(10, AuraDspTuning.AI_ADAPTIVE_EQ_GAINS_DB.size)

        for (i in 1 until AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ.size) {
            assertTrue(
                "EQ cutoffs must be strictly ascending",
                AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ[i] > AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ[i - 1]
            )
        }

        // 3-band Multi-Band Compressor (Low 20-180Hz, Mid 180-2500Hz, High 2500-20000Hz)
        assertEquals(3, AuraDspTuning.MBC_BAND_COUNT)
        assertEquals(3, AuraDspTuning.DEFAULT_MBC_BANDS.size)
        assertEquals(180f, AuraDspTuning.DEFAULT_MBC_BANDS[0].cutoffFrequencyHz, 0.01f)
        assertEquals(2500f, AuraDspTuning.DEFAULT_MBC_BANDS[1].cutoffFrequencyHz, 0.01f)
        assertEquals(20000f, AuraDspTuning.DEFAULT_MBC_BANDS[2].cutoffFrequencyHz, 0.01f)
        assertEquals(2.2f, AuraDspTuning.DEFAULT_MBC_BANDS[0].ratio, 0.01f)
        assertEquals(1.8f, AuraDspTuning.DEFAULT_MBC_BANDS[1].ratio, 0.01f)
        assertEquals(1.8f, AuraDspTuning.DEFAULT_MBC_BANDS[2].ratio, 0.01f)

        // Brick-wall Output Limiter protecting the 13 mm dynamic driver
        val limiter = AuraDspTuning.DEFAULT_LIMITER
        assertTrue(limiter.enabled)
        assertEquals(-1.0f, limiter.thresholdDb, 0.01f)
        assertEquals(10.0f, limiter.ratio, 0.01f)
        assertEquals(1.0f, limiter.attackTimeMs, 0.01f)
        assertEquals(60.0f, limiter.releaseTimeMs, 0.01f)
        assertEquals(0.0f, limiter.postGainDb, 0.01f)
    }

    @Test
    fun subBassPresetsAndIntensitySlider_matchMonsterAuraFitD02CurvesAndScaleSmoothly() {
        val neutralVocal = VocalPreset.NATURAL.targetPercent
        val neutralSurround = SurroundPreset.NATURAL.targetPercent

        val off = AuraDspTuning.calculateManualEqGainsDb(SubBassPreset.OFF.targetPercent, neutralSurround, neutralVocal)
        assertEquals(0.0f, off[AuraDspTuning.BAND_32_HZ], 0.01f)
        assertEquals(0.0f, off[AuraDspTuning.BAND_64_HZ], 0.01f)
        assertEquals(0.0f, off[AuraDspTuning.BAND_125_HZ], 0.01f)
        assertEquals(0.0f, off[AuraDspTuning.BAND_250_HZ], 0.01f)

        val balanced = AuraDspTuning.calculateManualEqGainsDb(SubBassPreset.BALANCED.targetPercent, neutralSurround, neutralVocal)
        assertEquals(2.5f, balanced[AuraDspTuning.BAND_32_HZ], 0.01f)
        assertEquals(3.0f, balanced[AuraDspTuning.BAND_64_HZ], 0.01f)
        assertEquals(-1.0f, balanced[AuraDspTuning.BAND_250_HZ], 0.01f)

        val punchy = AuraDspTuning.calculateManualEqGainsDb(SubBassPreset.PUNCHY.targetPercent, neutralSurround, neutralVocal)
        assertEquals(3.5f, punchy[AuraDspTuning.BAND_32_HZ], 0.01f)
        assertEquals(5.0f, punchy[AuraDspTuning.BAND_64_HZ], 0.01f)
        assertEquals(2.0f, punchy[AuraDspTuning.BAND_125_HZ], 0.01f)
        assertEquals(-1.5f, punchy[AuraDspTuning.BAND_250_HZ], 0.01f)

        val deep = AuraDspTuning.calculateManualEqGainsDb(SubBassPreset.DEEP_BASS.targetPercent, neutralSurround, neutralVocal)
        assertEquals(6.5f, deep[AuraDspTuning.BAND_32_HZ], 0.01f)
        assertEquals(7.5f, deep[AuraDspTuning.BAND_64_HZ], 0.01f)
        assertEquals(1.5f, deep[AuraDspTuning.BAND_125_HZ], 0.01f)
        assertEquals(-2.5f, deep[AuraDspTuning.BAND_250_HZ], 0.01f)

        val maxThump = AuraDspTuning.calculateManualEqGainsDb(SubBassPreset.MAX_THUMP.targetPercent, neutralSurround, neutralVocal)
        assertEquals(9.0f, maxThump[AuraDspTuning.BAND_32_HZ], 0.01f)
        assertEquals(10.0f, maxThump[AuraDspTuning.BAND_64_HZ], 0.01f)
        assertEquals(2.5f, maxThump[AuraDspTuning.BAND_125_HZ], 0.01f)
        assertEquals(-3.0f, maxThump[AuraDspTuning.BAND_250_HZ], 0.01f)

        // Smooth monotonic increase on 32 Hz and 64 Hz across 0..100% slider sweep
        var prev32 = -100f
        var prev64 = -100f
        for (pct in 0..100 step 5) {
            val g = AuraDspTuning.calculateManualEqGainsDb(pct, neutralSurround, neutralVocal)
            assertTrue("32 Hz should scale monotonically at $pct%", g[AuraDspTuning.BAND_32_HZ] >= prev32 - 0.001f)
            assertTrue("64 Hz should scale monotonically at $pct%", g[AuraDspTuning.BAND_64_HZ] >= prev64 - 0.001f)
            prev32 = g[AuraDspTuning.BAND_32_HZ]
            prev64 = g[AuraDspTuning.BAND_64_HZ]
        }
    }

    @Test
    fun vocalClarityPresets_matchTargetCurvesAndScaleCleanly() {
        val noBass = SubBassPreset.OFF.targetPercent
        val neutralSurround = SurroundPreset.NATURAL.targetPercent

        val warm = AuraDspTuning.calculateManualEqGainsDb(noBass, neutralSurround, VocalPreset.WARM.targetPercent)
        assertEquals(1.0f, warm[AuraDspTuning.BAND_500_HZ], 0.01f)
        assertEquals(-1.5f, warm[AuraDspTuning.BAND_4000_HZ], 0.01f)
        assertEquals(-2.0f, warm[AuraDspTuning.BAND_8000_HZ], 0.01f)

        val natural = AuraDspTuning.calculateManualEqGainsDb(noBass, neutralSurround, VocalPreset.NATURAL.targetPercent)
        for (band in 0 until AuraDspTuning.EQ_BAND_COUNT) {
            assertEquals(0.0f, natural[band], 0.01f)
        }

        val enhanced = AuraDspTuning.calculateManualEqGainsDb(noBass, neutralSurround, VocalPreset.ENHANCED.targetPercent)
        assertEquals(-1.5f, enhanced[AuraDspTuning.BAND_250_HZ], 0.01f)
        assertEquals(2.5f, enhanced[AuraDspTuning.BAND_2000_HZ], 0.01f)
        assertEquals(3.0f, enhanced[AuraDspTuning.BAND_4000_HZ], 0.01f)
        assertEquals(1.5f, enhanced[AuraDspTuning.BAND_8000_HZ], 0.01f)

        val crisp = AuraDspTuning.calculateManualEqGainsDb(noBass, neutralSurround, VocalPreset.STUDIO_CRISP.targetPercent)
        assertEquals(-2.0f, crisp[AuraDspTuning.BAND_250_HZ], 0.01f)
        assertEquals(3.5f, crisp[AuraDspTuning.BAND_2000_HZ], 0.01f)
        assertEquals(4.0f, crisp[AuraDspTuning.BAND_4000_HZ], 0.01f)
        assertEquals(3.5f, crisp[AuraDspTuning.BAND_8000_HZ], 0.01f)
        assertEquals(3.0f, crisp[AuraDspTuning.BAND_16000_HZ], 0.01f)
    }

    @Test
    fun virtualizer3dSurround_mapsAllPresetsWithinBoundsAndProtectsCinema3dVocals() {
        assertEquals(0, AuraDspTuning.calculateVirtualizerStrength(0))
        assertEquals(200, AuraDspTuning.calculateVirtualizerStrength(SurroundPreset.STUDIO.targetPercent))
        assertEquals(400, AuraDspTuning.calculateVirtualizerStrength(SurroundPreset.NATURAL.targetPercent))
        assertEquals(680, AuraDspTuning.calculateVirtualizerStrength(SurroundPreset.WIDE.targetPercent))
        assertEquals(880, AuraDspTuning.calculateVirtualizerStrength(SurroundPreset.CINEMA_3D.targetPercent))
        assertEquals(1000, AuraDspTuning.calculateVirtualizerStrength(100))

        // Cinema 3D keeps 2 kHz - 4 kHz vocal presence intact even when vocal slider is Natural/Warm
        val cinemaEq = AuraDspTuning.calculateManualEqGainsDb(
            subBassPercent = SubBassPreset.PUNCHY.targetPercent,
            surroundPercent = SurroundPreset.CINEMA_3D.targetPercent,
            vocalPercent = VocalPreset.NATURAL.targetPercent
        )
        assertTrue(cinemaEq[AuraDspTuning.BAND_2000_HZ] >= 1.0f)
        assertTrue(cinemaEq[AuraDspTuning.BAND_4000_HZ] >= 1.5f)
    }

    @Test
    fun soundModes_resolveNaturalSpatial3dAndAudiophileAiAdaptiveProfiles() {
        // 1. AI Adaptive: exact audiophile profile
        val ai = AuraDspTuning.resolveProfile(
            soundMode = SoundMode.AI_ADAPTIVE,
            subBassPercent = 0,
            surroundPercent = 0,
            vocalPercent = 0
        )
        assertEquals(SoundMode.AI_ADAPTIVE, ai.soundMode)
        assertEquals(5.5f, ai.preEqGainsDb[AuraDspTuning.BAND_32_HZ], 0.01f)
        assertEquals(6.5f, ai.preEqGainsDb[AuraDspTuning.BAND_64_HZ], 0.01f)
        assertEquals(-2.5f, ai.preEqGainsDb[AuraDspTuning.BAND_250_HZ], 0.01f)
        assertEquals(2.5f, ai.preEqGainsDb[AuraDspTuning.BAND_2000_HZ], 0.01f)
        assertEquals(3.5f, ai.preEqGainsDb[AuraDspTuning.BAND_4000_HZ], 0.01f)
        assertEquals(2.5f, ai.preEqGainsDb[AuraDspTuning.BAND_8000_HZ], 0.01f)
        assertEquals(2.0f, ai.preEqGainsDb[AuraDspTuning.BAND_16000_HZ], 0.01f)
        assertEquals(650, ai.virtualizerStrength)
        assertTrue(ai.mbcEnabled)
        assertTrue(ai.limiter.enabled)

        // 2. 3D Spatial default: Punchy Sub-Bass + Cinema 3D Surround + Enhanced Vocal
        val spatial = AuraDspTuning.resolveProfile(
            soundMode = SoundMode.SPATIAL_3D,
            subBassPercent = SubBassPreset.PUNCHY.targetPercent,
            surroundPercent = SurroundPreset.CINEMA_3D.targetPercent,
            vocalPercent = VocalPreset.ENHANCED.targetPercent
        )
        assertEquals(3.5f, spatial.preEqGainsDb[AuraDspTuning.BAND_32_HZ], 0.01f)
        assertEquals(5.0f, spatial.preEqGainsDb[AuraDspTuning.BAND_64_HZ], 0.01f)
        assertEquals(2.5f, spatial.preEqGainsDb[AuraDspTuning.BAND_2000_HZ], 0.01f)
        assertEquals(3.0f, spatial.preEqGainsDb[AuraDspTuning.BAND_4000_HZ], 0.01f)
        assertEquals(880, spatial.virtualizerStrength)

        // 3. Natural mode honors manual settings & preserves Stage 2 Stereo Balance math independently
        val natural = AuraDspTuning.resolveProfile(
            soundMode = SoundMode.NATURAL,
            subBassPercent = SubBassPreset.BALANCED.targetPercent,
            surroundPercent = SurroundPreset.STUDIO.targetPercent,
            vocalPercent = VocalPreset.STUDIO_CRISP.targetPercent
        )
        assertEquals(2.5f, natural.preEqGainsDb[AuraDspTuning.BAND_32_HZ], 0.01f)
        assertEquals(200, natural.virtualizerStrength)
        assertEquals(3.0f, natural.preEqGainsDb[AuraDspTuning.BAND_16000_HZ], 0.01f)

        // Verify Stage 2 Stereo Balance gain calculations remain orthogonal to Stage 3 EQ curves
        val (leftDb, rightDb) = UtilityHelpers.calculateStereoBalanceGainsDb(-0.5f)
        assertEquals(0f, leftDb, 0.01f)
        assertTrue(rightDb < -5.5f)
        val (centerL, centerR) = UtilityHelpers.calculateStereoBalanceGainsDb(0f)
        assertEquals(0f, centerL, 0.01f)
        assertEquals(0f, centerR, 0.01f)
    }
}
