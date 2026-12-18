package com.aurades.app

import com.aurades.app.audio.AiAudioScene
import com.aurades.app.audio.AiSpectrumClassifier
import com.aurades.app.audio.AuraAudioEngine
import com.aurades.app.audio.AuraDspTuning
import com.aurades.app.bluetooth.BluetoothCodecMapper
import com.aurades.app.bluetooth.BluetoothDeviceSummary
import com.aurades.app.data.SoundMode
import com.aurades.app.data.SubBassPreset
import com.aurades.app.data.SurroundPreset
import com.aurades.app.data.UtilityHelpers
import com.aurades.app.data.VocalPreset
import com.aurades.app.ui.i18n.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AuraDspTuningTest {

    @Test
    fun preservedModeNames_strictlyMatchRequiredFourModes() {
        assertEquals(
            listOf("Natural", "3D Spatial", "AI Adaptive", "Sub-Bass 3D"),
            SoundMode.entries.map { EnglishStrings.soundModeLabel(it) }
        )
    }

    @Test
    fun android15AidlConstraints_strictly12EqBandsAnd3MbcBandsWithin16BandCap() {
        // Android 15 AIDL breaks > 32 bands; strictly enforce 12 Pre-EQ + 3 MBC = 15 <= 16
        assertEquals(12, AuraDspTuning.EQ_BAND_COUNT)
        assertEquals(3, AuraDspTuning.MBC_BAND_COUNT)
        assertTrue(AuraDspTuning.EQ_BAND_COUNT + AuraDspTuning.MBC_BAND_COUNT <= 16)
        assertEquals(12, AuraDspTuning.EQ_CENTER_FREQUENCIES_HZ.size)
        assertEquals(12, AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ.size)
        assertEquals(12, AuraDspTuning.NATURAL_BASELINE_EQ_GAINS_DB.size)
        assertEquals(12, AuraDspTuning.SPATIAL_3D_EQ_GAINS_DB.size)
        assertEquals(12, AuraDspTuning.SUB_BASS_3D_EQ_GAINS_DB.size)

        for (i in 1 until AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ.size) {
            assertTrue(
                "EQ cutoffs must be strictly ascending",
                AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ[i] > AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ[i - 1]
            )
        }
    }

    @Test
    fun naturalMode_deliversCleanLowFatigueReferenceBaselineAndSafeHeadroom() {
        val natural = AuraDspTuning.resolveProfile(
            soundMode = SoundMode.NATURAL,
            subBassPercent = SubBassPreset.OFF.targetPercent,
            surroundPercent = 0,
            vocalPercent = VocalPreset.NATURAL.targetPercent
        )

        assertEquals(SoundMode.NATURAL, natural.soundMode)
        assertEquals(-1.5f, natural.inputGainDb, 0.01f)
        assertEquals(0, natural.virtualizerStrength)
        assertFalse(natural.reverbEnabled)
        assertEquals(0.toShort(), natural.legacyBassBoostStrength)
        assertEquals(0.toShort(), AuraDspTuning.calculateFallbackBassBoostStrength(natural))

        // Verify smooth reference curve at anchor frequencies
        assertEquals(0.0f, AuraDspTuning.interpolateGainDbAtFrequency(natural.preEqGainsDb, 32f), 0.25f)
        assertEquals(0.8f, AuraDspTuning.interpolateGainDbAtFrequency(natural.preEqGainsDb, 64f), 0.25f)
        assertEquals(0.0f, AuraDspTuning.interpolateGainDbAtFrequency(natural.preEqGainsDb, 125f), 0.25f)
        assertEquals(-1.0f, AuraDspTuning.interpolateGainDbAtFrequency(natural.preEqGainsDb, 250f), 0.25f)
        assertEquals(0.0f, AuraDspTuning.interpolateGainDbAtFrequency(natural.preEqGainsDb, 500f), 0.25f)
        assertEquals(0.0f, AuraDspTuning.interpolateGainDbAtFrequency(natural.preEqGainsDb, 1000f), 0.25f)
        assertEquals(0.6f, AuraDspTuning.interpolateGainDbAtFrequency(natural.preEqGainsDb, 2500f), 0.25f)
        assertEquals(0.0f, AuraDspTuning.interpolateGainDbAtFrequency(natural.preEqGainsDb, 6000f), 0.25f)
        assertEquals(1.0f, AuraDspTuning.interpolateGainDbAtFrequency(natural.preEqGainsDb, 12000f), 0.15f)

        // Gentle 1.3:1 soft-knee MBC & -1.2 dB / -0.8 dB limiter
        assertTrue(natural.mbcEnabled)
        assertEquals(1.3f, natural.mbcBands[0].ratio, 0.01f)
        assertTrue(natural.limiter.enabled)
        assertEquals(-1.2f, natural.limiter.thresholdDb, 0.01f)
        assertEquals(-0.8f, natural.limiter.ceilingDb, 0.01f)
        assertTrue(natural.limiter.effectiveCeilingDb <= -0.79f)

        // Manual sub-bass boost in Natural lowers headroom automatically to prevent clipping
        val manualBoost = AuraDspTuning.resolveProfile(
            soundMode = SoundMode.NATURAL,
            subBassPercent = SubBassPreset.MAX_THUMP.targetPercent,
            surroundPercent = 0,
            vocalPercent = VocalPreset.NATURAL.targetPercent
        )
        assertTrue(manualBoost.inputGainDb < natural.inputGainDb)
        assertTrue(manualBoost.preEqGainsDb[AuraDspTuning.BAND_58_HZ] > natural.preEqGainsDb[AuraDspTuning.BAND_58_HZ] + 5.0f)
    }

    @Test
    fun spatial3dMode_deliversWidePanoramicCrispStageNeverBoomy() {
        val spatial = AuraDspTuning.resolveProfile(
            soundMode = SoundMode.SPATIAL_3D,
            subBassPercent = 0,
            surroundPercent = 0,
            vocalPercent = 0
        )

        assertEquals(SoundMode.SPATIAL_3D, spatial.soundMode)
        assertEquals(-2.0f, spatial.inputGainDb, 0.01f)
        assertEquals(700, spatial.virtualizerStrength)
        assertFalse(spatial.reverbEnabled)
        assertEquals(0.toShort(), spatial.legacyBassBoostStrength)

        // Controlled low end, a clear low-mid cut, and a smooth +2 dB air lift.
        assertTrue(AuraDspTuning.interpolateGainDbAtFrequency(spatial.preEqGainsDb, 32f) <= -0.5f)
        assertTrue(AuraDspTuning.interpolateGainDbAtFrequency(spatial.preEqGainsDb, 250f) in -2.1f..-1.8f)
        assertTrue(AuraDspTuning.interpolateGainDbAtFrequency(spatial.preEqGainsDb, 350f) <= -1.2f)
        assertEquals(2.0f, spatial.preEqGainsDb[AuraDspTuning.BAND_12000_HZ], 0.05f)
        assertTrue(spatial.preEqGainsDb[AuraDspTuning.BAND_58_HZ] <= 0.5f)
        assertTrue(spatial.preEqGainsDb[AuraDspTuning.BAND_2600_HZ] in 1.0f..1.6f)
        assertEquals(1.4f, spatial.mbcBands[0].ratio, 0.01f)
        assertEquals(-1.2f, spatial.limiter.thresholdDb, 0.01f)
        assertEquals(-0.8f, spatial.limiter.ceilingDb, 0.01f)
    }

    @Test
    fun subBass3dMode_deliversStudioSubwooferSignatureWithStrictHeadroomAndZeroVirtualizer() {
        val subBass = AuraDspTuning.resolveProfile(
            soundMode = SoundMode.SUB_BASS_3D,
            subBassPercent = 0,
            surroundPercent = 0,
            vocalPercent = 0
        )

        assertEquals(SoundMode.SUB_BASS_3D, subBass.soundMode)
        assertTrue("Sub-Bass 3D inputGain must preserve conservative headroom", subBass.inputGainDb <= -7.0f)
        assertEquals(-7.0f, subBass.inputGainDb, 0.01f)
        assertEquals("Sub-Bass 3D must keep Virtualizer strictly 0 (dead-center punch)", 0, subBass.virtualizerStrength)
        assertFalse("Sub-Bass 3D must be completely dry (Reverb OFF)", subBass.reverbEnabled)
        assertEquals("Legacy BassBoost must stay strictly 0", 0.toShort(), subBass.legacyBassBoostStrength)
        assertEquals(0.toShort(), AuraDspTuning.calculateFallbackBassBoostStrength(subBass))

        // Exact 12-band tight sub-bass curve with restrained maximum boost.
        val expected = floatArrayOf(
            -2.5f, 4.5f, 5.0f, 2.5f, 0.0f, -3.0f, -0.8f, 0.5f, 1.8f, 1.2f, -0.5f, 1.5f
        )
        for (i in expected.indices) {
            assertEquals("Sub-Bass 3D band $i mismatch", expected[i], subBass.preEqGainsDb[i], 0.01f)
        }
        assertTrue("Sub-Bass 3D must cap EQ boosts at +5 dB", subBass.preEqGainsDb.maxOrNull()!! <= 5.0f)

        // Sub-bass stays clearly separated from the 240 Hz clarity cut while vocals remain present.
        val subPeakDb = maxOf(
            subBass.preEqGainsDb[AuraDspTuning.BAND_38_HZ],
            subBass.preEqGainsDb[AuraDspTuning.BAND_58_HZ]
        )
        val mudCut240Db = subBass.preEqGainsDb[AuraDspTuning.BAND_240_HZ]
        assertTrue("Sub-bass peak must sit >= 7 dB above 240 Hz cut", subPeakDb - mudCut240Db >= 7.0f)
        assertTrue("2.6 kHz vocals must be crisp and forward", subBass.preEqGainsDb[AuraDspTuning.BAND_2600_HZ] >= 1.5f)

        // Tight Studio Subwoofer MBC (Low 20-130 Hz: -5 dB, 2:1, knee 6 dB, attack 20 ms, release 70 ms)
        val lowMbc = subBass.mbcBands[0]
        val midMbc = subBass.mbcBands[1]
        val highMbc = subBass.mbcBands[2]
        assertEquals(130f, lowMbc.cutoffFrequencyHz, 0.01f)
        assertEquals(-5.0f, lowMbc.thresholdDb, 0.01f)
        assertEquals(2.0f, lowMbc.ratio, 0.01f)
        assertEquals(6.0f, lowMbc.kneeWidthDb, 0.01f)
        assertEquals(20.0f, lowMbc.attackTimeMs, 0.01f)
        assertEquals(70.0f, lowMbc.releaseTimeMs, 0.01f)
        assertEquals(0.5f, lowMbc.postGainDb, 0.01f)
        assertTrue(
            "Sub-Bass peak plus low-band post gain must retain pre-limiter headroom",
            subBass.inputGainDb + subBass.preEqGainsDb[AuraDspTuning.BAND_58_HZ] + lowMbc.postGainDb <= -1.0f
        )
        assertEquals(4000f, midMbc.cutoffFrequencyHz, 0.01f)
        assertEquals(1.3f, midMbc.ratio, 0.01f)
        assertEquals(20.0f, midMbc.attackTimeMs, 0.01f)
        assertEquals(120.0f, midMbc.releaseTimeMs, 0.01f)
        assertEquals(1.5f, highMbc.ratio, 0.01f)
        assertEquals(10.0f, highMbc.attackTimeMs, 0.01f)
        assertEquals(80.0f, highMbc.releaseTimeMs, 0.01f)

        // Limiter: threshold -1.5 dB, ceiling -1.0 dB, postGain in 0.0..1.0 dB, attack 1 ms, release 60 ms
        val lim = subBass.limiter
        assertTrue(lim.enabled)
        assertEquals(-1.5f, lim.thresholdDb, 0.01f)
        assertEquals(-1.0f, lim.ceilingDb, 0.01f)
        assertTrue("postGain must stay in 0.0..+1.0 dB", lim.postGainDb in 0.0f..1.0f)
        assertTrue("Effective limiter ceiling must stay <= -1.0 dB (< 0 dB)", lim.effectiveCeilingDb <= -0.99f)
        assertEquals(1.0f, lim.attackTimeMs, 0.01f)
        assertEquals(60.0f, lim.releaseTimeMs, 0.01f)
    }

    @Test
    fun allFourModesAndAllFourYamnetScenes_haveClearSonicSeparationAndSafeHeadroom() {
        val natural = AuraDspTuning.resolveProfile(SoundMode.NATURAL, 0, 0, VocalPreset.NATURAL.targetPercent)
        val spatial = AuraDspTuning.resolveProfile(SoundMode.SPATIAL_3D, 0, 0, 0)
        val subBass = AuraDspTuning.resolveProfile(SoundMode.SUB_BASS_3D, 0, 0, 0)
        val aiScenes = AiAudioScene.entries.map { AuraDspTuning.resolveAiSceneProfile(it) }

        val allProfiles = listOf(natural, spatial, subBass) + aiScenes
        for (profile in allProfiles) {
            assertTrue("${profile.soundMode}/${profile.aiScene} inputGain must be < 0 dB", profile.inputGainDb < 0f)
            assertFalse("${profile.soundMode}/${profile.aiScene} reverb must be OFF", profile.reverbEnabled)
            assertEquals(0.toShort(), profile.legacyBassBoostStrength)
            assertEquals(0.toShort(), AuraDspTuning.calculateFallbackBassBoostStrength(profile))
            assertTrue("${profile.soundMode}/${profile.aiScene} limiter must be enabled", profile.limiter.enabled)
            assertTrue(
                "${profile.soundMode}/${profile.aiScene} effective ceiling must be < 0 dB",
                profile.limiter.effectiveCeilingDb < -0.5f
            )
        }

        // Unmistakable sonic separation across non-AI modes
        assertTrue("3D Spatial must have a clearly wider Virtualizer than Natural", spatial.virtualizerStrength - natural.virtualizerStrength >= 650)
        assertTrue("3D Spatial 12 kHz air must exceed Natural without harsh overboost", spatial.preEqGainsDb[AuraDspTuning.BAND_12000_HZ] - natural.preEqGainsDb[AuraDspTuning.BAND_12000_HZ] >= 0.9f)
        assertTrue("Sub-Bass 3D 58 Hz must hit >= 4 dB harder than Natural", subBass.preEqGainsDb[AuraDspTuning.BAND_58_HZ] - natural.preEqGainsDb[AuraDspTuning.BAND_58_HZ] >= 4.0f)
        assertTrue("Sub-Bass 3D 58 Hz must hit >= 5 dB harder than 3D Spatial", subBass.preEqGainsDb[AuraDspTuning.BAND_58_HZ] - spatial.preEqGainsDb[AuraDspTuning.BAND_58_HZ] >= 5.0f)

        // Verify all 4 YAMNet AI Adaptive scenes are mutually distinct
        val speech = AuraDspTuning.resolveAiSceneProfile(AiAudioScene.SPEECH_PODCAST_CALL)
        val bass = AuraDspTuning.resolveAiSceneProfile(AiAudioScene.BASS_HIGH_ENERGY)
        val acoustic = AuraDspTuning.resolveAiSceneProfile(AiAudioScene.ACOUSTIC_VOCAL_BALLAD)
        val cinema = AuraDspTuning.resolveAiSceneProfile(AiAudioScene.MOVIE_CINEMA_GAMING)

        assertTrue("Speech cuts low end deeply vs Bass music", speech.preEqGainsDb[AuraDspTuning.BAND_58_HZ] < -2.5f)
        assertEquals(0, speech.virtualizerStrength)
        assertTrue("Speech elevates 2.6 kHz vocal clarity", speech.preEqGainsDb[AuraDspTuning.BAND_2600_HZ] >= 3.0f)
        assertEquals(-1.2f, speech.preEqGainsDb[AuraDspTuning.BAND_6500_HZ], 0.1f)

        assertEquals(-4.5f, bass.inputGainDb, 0.01f)
        assertEquals(150, bass.virtualizerStrength)
        assertEquals(90f, bass.mbcBands[0].releaseTimeMs, 0.01f)
        assertTrue(bass.preEqGainsDb[AuraDspTuning.BAND_58_HZ] in 4.0f..4.6f)

        assertEquals(-2.0f, acoustic.inputGainDb, 0.01f)
        assertTrue(acoustic.virtualizerStrength in 250..350)

        assertEquals(-3.5f, cinema.inputGainDb, 0.01f)
        assertTrue(cinema.virtualizerStrength in 600..700)
        assertTrue(cinema.preEqGainsDb[AuraDspTuning.BAND_58_HZ] >= 3.2f)
        assertTrue(cinema.preEqGainsDb[AuraDspTuning.BAND_12000_HZ] >= 2.3f)
    }

    @Test
    fun smoothProfileInterpolationAndCombinedStereoBalanceInputGain_workCleanly() {
        val natural = AuraDspTuning.resolveProfile(SoundMode.NATURAL, 0, 0, VocalPreset.NATURAL.targetPercent)
        val subBass = AuraDspTuning.resolveProfile(SoundMode.SUB_BASS_3D, 0, 0, 0)

        assertEquals(natural, AuraDspTuning.interpolateProfile(natural, subBass, 0f))
        assertEquals(subBass, AuraDspTuning.interpolateProfile(natural, subBass, 1f))

        val mid = AuraDspTuning.interpolateProfile(natural, subBass, 0.5f)
        assertEquals((natural.inputGainDb + subBass.inputGainDb) * 0.5f, mid.inputGainDb, 0.01f)
        assertEquals(
            (natural.preEqGainsDb[AuraDspTuning.BAND_58_HZ] + subBass.preEqGainsDb[AuraDspTuning.BAND_58_HZ]) * 0.5f,
            mid.preEqGainsDb[AuraDspTuning.BAND_58_HZ],
            0.01f
        )
        val quarter = AuraDspTuning.interpolateProfile(natural, subBass, 0.25f)
        val easedQuarter = AuraDspTuning.smoothStepFraction(0.25f)
        assertEquals(
            natural.inputGainDb + (subBass.inputGainDb - natural.inputGainDb) * easedQuarter,
            quarter.inputGainDb,
            0.01f
        )

        // Stereo balance combines orthogonally with mode headroom inputGainDb
        val (centerL, centerR) = AuraDspTuning.computePerChannelInputGainDb(-6.0f, 0f)
        assertEquals(-6.0f, centerL, 0.001f)
        assertEquals(-6.0f, centerR, 0.001f)

        val (panL, panR) = AuraDspTuning.computePerChannelInputGainDb(-6.0f, -0.5f)
        assertEquals(-6.0f, panL, 0.01f)
        assertTrue("Right channel should attenuate ~6 dB below -6 dB headroom", panR < -11.5f)

        val (balL, balR) = UtilityHelpers.calculateStereoBalanceGainsDb(-0.5f)
        assertEquals(0f, balL, 0.01f)
        assertTrue(abs((panR - panL) - (balR - balL)) < 0.01f)

        assertEquals(0f, AuraDspTuning.smoothStepFraction(0f), 0.001f)
        assertEquals(0.5f, AuraDspTuning.smoothStepFraction(0.5f), 0.001f)
        assertEquals(1f, AuraDspTuning.smoothStepFraction(1f), 0.001f)
        assertEquals(120L, AuraDspTuning.PARAMETER_RAMP_DURATION_MS)
    }

    @Test
    fun zeroClickInPlaceDiffing_updatesOnlyChangedEqMbcAndLimiter() {
        val natural = AuraDspTuning.NATURAL_BASELINE_EQ_GAINS_DB
        val subBass = AuraDspTuning.SUB_BASS_3D_EQ_GAINS_DB

        assertEquals((0..11).toList(), AuraAudioEngine.computeChangedEqBandIndices(null, natural))
        assertEquals((0..2).toList(), AuraAudioEngine.computeChangedMbcBandIndices(null, AuraDspTuning.NATURAL_MBC_BANDS))

        assertTrue(AuraAudioEngine.computeChangedEqBandIndices(subBass, subBass.copyOf()).isEmpty())
        assertTrue(AuraAudioEngine.computeChangedMbcBandIndices(AuraDspTuning.SUB_BASS_3D_MBC_BANDS, AuraDspTuning.SUB_BASS_3D_MBC_BANDS).isEmpty())

        assertTrue(AuraAudioEngine.computeChangedEqBandIndices(natural, subBass).isNotEmpty())
        assertEquals(
            listOf(0, 1, 2),
            AuraAudioEngine.computeChangedMbcBandIndices(AuraDspTuning.NATURAL_MBC_BANDS, AuraDspTuning.SUB_BASS_3D_MBC_BANDS)
        )

        assertFalse(AuraAudioEngine.shouldUpdateLimiter(AuraDspTuning.STANDARD_LIMITER, AuraDspTuning.STANDARD_LIMITER))
        assertTrue(AuraAudioEngine.shouldUpdateLimiter(AuraDspTuning.STANDARD_LIMITER, AuraDspTuning.SUB_BASS_3D_LIMITER))
    }

    @Test
    fun aiSpectrumClassifierAndBluetoothMapper_remainHealthy() {
        val silentFft = ByteArray(256)
        assertNull(AiSpectrumClassifier.classifyFftToMusicBlend(silentFft, 44_100))

        assertEquals(85, BluetoothCodecMapper.sanitizeBatteryPercent(85))
        assertNull(BluetoothCodecMapper.sanitizeBatteryPercent(-1))
        assertEquals("AAC High Quality", BluetoothCodecMapper.codecTypeIdToLabel(1))
        assertTrue(BluetoothCodecMapper.isTargetAuraDevice("Monster  Aura fit D02"))

        val selected = BluetoothCodecMapper.selectPreferredDevice(
            listOf(
                BluetoothDeviceSummary(name = "Car Multimedia", address = "11:22:33:44:55:66", isAudioClass = true),
                BluetoothDeviceSummary(name = "Monster  Aura fit D02", address = "37:E1:F5:19:48:91", isAudioClass = true)
            )
        )
        assertEquals("Monster Aura fit D02", BluetoothCodecMapper.normalizeDeviceName(selected?.name))
        assertEquals(0, AuraDspTuning.calculateVirtualizerStrength(0))
        assertTrue(AuraDspTuning.calculateVirtualizerStrength(SurroundPreset.CINEMA_3D.targetPercent) >= 800)
    }
}
