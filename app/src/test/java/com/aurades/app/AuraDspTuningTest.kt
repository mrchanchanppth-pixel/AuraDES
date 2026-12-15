package com.aurades.app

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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraDspTuningTest {

    @Test
    fun android15AidlConstraints_strictly10EqBandsAnd3MbcBandsWithLimiterProtection() {
        // Android 15 AIDL DynamicsProcessing breaks > 32 bands; strictly enforce 10 bands (<= 16)
        assertEquals(10, AuraDspTuning.EQ_BAND_COUNT)
        assertTrue(AuraDspTuning.EQ_BAND_COUNT <= 16)
        assertEquals(10, AuraDspTuning.EQ_CENTER_FREQUENCIES_HZ.size)
        assertEquals(10, AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ.size)
        assertEquals(10, AuraDspTuning.AI_ADAPTIVE_EQ_GAINS_DB.size)
        assertEquals(10, AuraDspTuning.SUB_BASS_3D_EQ_GAINS_DB.size)

        for (i in 1 until AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ.size) {
            assertTrue(
                "EQ cutoffs must be strictly ascending",
                AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ[i] > AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ[i - 1]
            )
        }

        // 3-band Multi-Band Compressor (Low 20-180Hz, Mid 180-2500Hz, High 2500-20000Hz)
        assertEquals(3, AuraDspTuning.MBC_BAND_COUNT)
        assertEquals(3, AuraDspTuning.DEFAULT_MBC_BANDS.size)
        assertEquals(3, AuraDspTuning.UNITY_MBC_BANDS.size)
        assertEquals(3, AuraDspTuning.SPATIAL_3D_MBC_BANDS.size)
        assertEquals(3, AuraDspTuning.AI_ADAPTIVE_MBC_BANDS.size)
        assertEquals(3, AuraDspTuning.SUB_BASS_3D_MBC_BANDS.size)
        assertTrue(AuraDspTuning.EQ_BAND_COUNT + AuraDspTuning.MBC_BAND_COUNT <= 16)
        assertEquals(180f, AuraDspTuning.DEFAULT_MBC_BANDS[0].cutoffFrequencyHz, 0.01f)
        assertEquals(2500f, AuraDspTuning.DEFAULT_MBC_BANDS[1].cutoffFrequencyHz, 0.01f)
        assertEquals(20000f, AuraDspTuning.DEFAULT_MBC_BANDS[2].cutoffFrequencyHz, 0.01f)
        assertEquals(2.0f, AuraDspTuning.SUB_BASS_3D_MBC_BANDS[0].ratio, 0.01f)
        assertEquals(1.0f, AuraDspTuning.UNITY_MBC_BANDS[0].ratio, 0.01f)

        // Upgraded brick-wall Output Limiter (-0.5 dB threshold, 10:1 ratio)
        val limiter = AuraDspTuning.DEFAULT_LIMITER
        assertTrue(limiter.enabled)
        assertEquals(-0.5f, limiter.thresholdDb, 0.01f)
        assertEquals(10.0f, limiter.ratio, 0.01f)
        assertEquals(1.0f, limiter.attackTimeMs, 0.01f)
        assertEquals(60.0f, limiter.releaseTimeMs, 0.01f)
        assertEquals(0.0f, limiter.postGainDb, 0.01f)
    }

    @Test
    fun subBassPresetsAndIntensitySlider_matchUpgradedCurvesAndScaleMonotonically() {
        val neutralVocal = VocalPreset.NATURAL.targetPercent
        val neutralSurround = SurroundPreset.NATURAL.targetPercent

        val off = AuraDspTuning.calculateManualEqGainsDb(SubBassPreset.OFF.targetPercent, neutralSurround, neutralVocal)
        assertEquals(0.0f, off[AuraDspTuning.BAND_32_HZ], 0.01f)
        assertEquals(0.0f, off[AuraDspTuning.BAND_64_HZ], 0.01f)
        assertEquals(0.0f, off[AuraDspTuning.BAND_125_HZ], 0.01f)
        assertEquals(0.0f, off[AuraDspTuning.BAND_250_HZ], 0.01f)

        val balanced = AuraDspTuning.calculateManualEqGainsDb(SubBassPreset.BALANCED.targetPercent, neutralSurround, neutralVocal)
        assertEquals(3.5f, balanced[AuraDspTuning.BAND_32_HZ], 0.01f)
        assertEquals(4.0f, balanced[AuraDspTuning.BAND_64_HZ], 0.01f)
        assertEquals(-1.5f, balanced[AuraDspTuning.BAND_250_HZ], 0.01f)

        val punchy = AuraDspTuning.calculateManualEqGainsDb(SubBassPreset.PUNCHY.targetPercent, neutralSurround, neutralVocal)
        assertEquals(5.0f, punchy[AuraDspTuning.BAND_32_HZ], 0.01f)
        assertEquals(6.5f, punchy[AuraDspTuning.BAND_64_HZ], 0.01f)
        assertEquals(2.5f, punchy[AuraDspTuning.BAND_125_HZ], 0.01f)
        assertEquals(-2.5f, punchy[AuraDspTuning.BAND_250_HZ], 0.01f)

        val deep = AuraDspTuning.calculateManualEqGainsDb(SubBassPreset.DEEP_BASS.targetPercent, neutralSurround, neutralVocal)
        assertEquals(8.5f, deep[AuraDspTuning.BAND_32_HZ], 0.01f)
        assertEquals(9.5f, deep[AuraDspTuning.BAND_64_HZ], 0.01f)
        assertEquals(-3.5f, deep[AuraDspTuning.BAND_250_HZ], 0.01f)

        val maxThump = AuraDspTuning.calculateManualEqGainsDb(SubBassPreset.MAX_THUMP.targetPercent, neutralSurround, neutralVocal)
        assertEquals(11.0f, maxThump[AuraDspTuning.BAND_32_HZ], 0.01f)
        assertEquals(12.0f, maxThump[AuraDspTuning.BAND_64_HZ], 0.01f)
        assertEquals(-4.0f, maxThump[AuraDspTuning.BAND_250_HZ], 0.01f)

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
    fun vocalClarityPresets_matchUpgradedCurves() {
        val noBass = SubBassPreset.OFF.targetPercent
        val neutralSurround = SurroundPreset.NATURAL.targetPercent

        val warm = AuraDspTuning.calculateManualEqGainsDb(noBass, neutralSurround, VocalPreset.WARM.targetPercent)
        assertEquals(1.5f, warm[AuraDspTuning.BAND_500_HZ], 0.01f)
        assertEquals(-2.0f, warm[AuraDspTuning.BAND_4000_HZ], 0.01f)
        assertEquals(-2.5f, warm[AuraDspTuning.BAND_8000_HZ], 0.01f)

        val natural = AuraDspTuning.calculateManualEqGainsDb(noBass, neutralSurround, VocalPreset.NATURAL.targetPercent)
        for (band in 0 until AuraDspTuning.EQ_BAND_COUNT) {
            assertEquals(0.0f, natural[band], 0.01f)
        }

        val enhanced = AuraDspTuning.calculateManualEqGainsDb(noBass, neutralSurround, VocalPreset.ENHANCED.targetPercent)
        assertEquals(-1.5f, enhanced[AuraDspTuning.BAND_250_HZ], 0.01f)
        assertEquals(3.5f, enhanced[AuraDspTuning.BAND_2000_HZ], 0.01f)
        assertEquals(3.5f, enhanced[AuraDspTuning.BAND_4000_HZ], 0.01f)
        assertEquals(2.0f, enhanced[AuraDspTuning.BAND_8000_HZ], 0.01f)

        val crisp = AuraDspTuning.calculateManualEqGainsDb(noBass, neutralSurround, VocalPreset.STUDIO_CRISP.targetPercent)
        assertEquals(-2.5f, crisp[AuraDspTuning.BAND_250_HZ], 0.01f)
        assertEquals(4.0f, crisp[AuraDspTuning.BAND_2000_HZ], 0.01f)
        assertEquals(5.0f, crisp[AuraDspTuning.BAND_4000_HZ], 0.01f)
        assertEquals(4.5f, crisp[AuraDspTuning.BAND_8000_HZ], 0.01f)
        assertEquals(4.0f, crisp[AuraDspTuning.BAND_16000_HZ], 0.01f)
    }

    @Test
    fun soundModes_deliverAirPodsStandardAiAdaptiveWide3dSpatialAndFlatNaturalBaseline() {
        // 1. Natural default baseline: exact 0 dB flat, Virtualizer off, unity MBC, Limiter off
        val naturalFlat = AuraDspTuning.resolveProfile(
            soundMode = SoundMode.NATURAL,
            subBassPercent = SubBassPreset.OFF.targetPercent,
            surroundPercent = 0,
            vocalPercent = VocalPreset.NATURAL.targetPercent
        )
        for (band in 0 until AuraDspTuning.EQ_BAND_COUNT) {
            assertEquals(0.0f, naturalFlat.preEqGainsDb[band], 0.01f)
        }
        assertEquals(0, naturalFlat.virtualizerStrength)
        assertFalse(naturalFlat.mbcEnabled)
        assertEquals(AuraDspTuning.UNITY_MBC_BANDS, naturalFlat.mbcBands)
        assertFalse(naturalFlat.limiter.enabled)

        // Natural with extreme manual Sub-Bass engages soft peak protection automatically
        val naturalMaxBass = AuraDspTuning.resolveProfile(
            soundMode = SoundMode.NATURAL,
            subBassPercent = SubBassPreset.MAX_THUMP.targetPercent,
            surroundPercent = 0,
            vocalPercent = VocalPreset.NATURAL.targetPercent
        )
        assertTrue(naturalMaxBass.limiter.enabled)
        assertEquals(AuraDspTuning.NATURAL_HIGH_BASS_LIMITER, naturalMaxBass.limiter)

        // 2. AI Adaptive: Real-time Speech/Gaming (0.0) <-> Music/Media (1.0) endpoints & blend
        val aiSpeech = AuraDspTuning.resolveProfile(
            soundMode = SoundMode.AI_ADAPTIVE,
            subBassPercent = 0,
            surroundPercent = 0,
            vocalPercent = 0,
            aiAdaptiveBlend = 0.0f
        )
        val expectedSpeech = floatArrayOf(0.0f, 0.0f, -1.5f, -2.5f, 0.0f, 2.5f, 4.0f, 3.5f, 0.0f, 0.0f)
        for (i in expectedSpeech.indices) {
            assertEquals("AI Speech band $i mismatch", expectedSpeech[i], aiSpeech.preEqGainsDb[i], 0.01f)
        }
        val aiMusic = AuraDspTuning.resolveProfile(
            soundMode = SoundMode.AI_ADAPTIVE,
            subBassPercent = 0,
            surroundPercent = 0,
            vocalPercent = 0,
            aiAdaptiveBlend = 1.0f
        )
        val expectedMusic = floatArrayOf(0.0f, 4.5f, 2.0f, 0.0f, 0.0f, 0.0f, 0.0f, 3.5f, 4.5f, 4.0f)
        for (i in expectedMusic.indices) {
            assertEquals("AI Music band $i mismatch", expectedMusic[i], aiMusic.preEqGainsDb[i], 0.01f)
        }
        assertEquals(500, aiMusic.virtualizerStrength)
        assertTrue(aiMusic.mbcEnabled)
        assertEquals(AuraDspTuning.AI_ADAPTIVE_MBC_BANDS, aiMusic.mbcBands)
        assertTrue(aiMusic.limiter.enabled)

        // 3. 3D Spatial: Holographic AirPods Pro+ Stage (800/1000 + gentle mastering MBC)
        val spatial = AuraDspTuning.resolveProfile(
            soundMode = SoundMode.SPATIAL_3D,
            subBassPercent = SubBassPreset.PUNCHY.targetPercent,
            surroundPercent = SurroundPreset.CINEMA_3D.targetPercent,
            vocalPercent = VocalPreset.ENHANCED.targetPercent
        )
        val expectedSpatial = floatArrayOf(2.0f, 2.5f, 0.0f, -2.5f, 0.0f, 0.0f, 3.5f, 5.0f, 6.5f, 6.0f)
        for (i in expectedSpatial.indices) {
            assertEquals("3D Spatial band $i mismatch", expectedSpatial[i], spatial.preEqGainsDb[i], 0.01f)
        }
        assertEquals(800, spatial.virtualizerStrength)
        assertTrue(spatial.mbcEnabled)
        assertEquals(AuraDspTuning.SPATIAL_3D_MBC_BANDS, spatial.mbcBands)
        assertTrue(spatial.limiter.enabled)

        // Stage 2 Stereo Balance math remains completely orthogonal
        val (leftDb, rightDb) = UtilityHelpers.calculateStereoBalanceGainsDb(-0.5f)
        assertEquals(0f, leftDb, 0.01f)
        assertTrue(rightDb < -5.5f)
    }

    @Test
    fun subBass3dMode_appliesStudio10BandEqCurveWideStageAndAntiDistortionLimiter() {
        val profile = AuraDspTuning.resolveProfile(
            soundMode = SoundMode.SUB_BASS_3D,
            subBassPercent = 0,
            surroundPercent = 0,
            vocalPercent = 0
        )

        assertEquals(SoundMode.SUB_BASS_3D, profile.soundMode)
        assertTrue(profile.preEqEnabled)
        assertTrue(profile.mbcEnabled)
        assertEquals(AuraDspTuning.SUB_BASS_3D_MBC_BANDS, profile.mbcBands)
        assertEquals(800, profile.virtualizerStrength)

        // Exact 10-band studio Sub-Bass 3D EQ curve
        val expectedGains = floatArrayOf(
            10.0f, 9.0f, 3.0f, -4.5f, -1.5f, 0.0f, 4.0f, 5.0f, 6.0f, 5.0f
        )
        assertEquals(AuraDspTuning.EQ_BAND_COUNT, profile.preEqGainsDb.size)
        for (i in expectedGains.indices) {
            assertEquals("Band $i gain mismatch", expectedGains[i], profile.preEqGainsDb[i], 0.01f)
        }

        // Anti-distortion Soft-Knee Limiter calibrated for Sub-Bass 3D
        val limiter = profile.limiter
        assertTrue(limiter.enabled)
        assertEquals(-2.5f, limiter.thresholdDb, 0.01f)
        assertEquals(4.0f, limiter.ratio, 0.01f)
        assertEquals(5.0f, limiter.attackTimeMs, 0.01f)
        assertEquals(60.0f, limiter.releaseTimeMs, 0.01f)
        assertEquals(0.0f, limiter.postGainDb, 0.01f)
    }

    @Test
    fun zeroClickInPlaceDiffing_updatesOnlyChangedEqMbcAndLimiter() {
        val naturalGains = FloatArray(AuraDspTuning.EQ_BAND_COUNT) { 0.0f }
        val speechGains = AuraDspTuning.AI_SPEECH_GAMING_EQ_GAINS_DB
        val subBass3dGains = AuraDspTuning.SUB_BASS_3D_EQ_GAINS_DB

        // First apply with null cache updates all 10 EQ bands & all 3 MBC bands
        assertEquals((0..9).toList(), AuraAudioEngine.computeChangedEqBandIndices(null, naturalGains))
        assertEquals((0..2).toList(), AuraAudioEngine.computeChangedMbcBandIndices(null, AuraDspTuning.UNITY_MBC_BANDS))

        // Identical gains / MBC bands produce zero updates (zero IPC)
        assertTrue(AuraAudioEngine.computeChangedEqBandIndices(speechGains, speechGains.copyOf()).isEmpty())
        assertTrue(AuraAudioEngine.computeChangedMbcBandIndices(AuraDspTuning.SUB_BASS_3D_MBC_BANDS, AuraDspTuning.SUB_BASS_3D_MBC_BANDS).isEmpty())

        // Natural -> AI Speech/Gaming updates ONLY the 5 non-zero bands (125, 250, 1k, 2k, 4k Hz)
        assertEquals(
            listOf(
                AuraDspTuning.BAND_125_HZ,
                AuraDspTuning.BAND_250_HZ,
                AuraDspTuning.BAND_1000_HZ,
                AuraDspTuning.BAND_2000_HZ,
                AuraDspTuning.BAND_4000_HZ
            ),
            AuraAudioEngine.computeChangedEqBandIndices(naturalGains, speechGains)
        )

        // Natural -> Sub-Bass 3D updates all 9 non-zero bands (1kHz stays 0.0 dB)
        assertEquals(
            listOf(0, 1, 2, 3, 4, 6, 7, 8, 9),
            AuraAudioEngine.computeChangedEqBandIndices(naturalGains, subBass3dGains)
        )

        // MBC diff detects mode switch from Unity -> Sub-Bass 3D
        assertEquals(
            listOf(0, 1, 2),
            AuraAudioEngine.computeChangedMbcBandIndices(AuraDspTuning.UNITY_MBC_BANDS, AuraDspTuning.SUB_BASS_3D_MBC_BANDS)
        )

        // Limiter diff skips redundant IPC when unchanged (e.g., 3D Spatial <-> AI Adaptive)
        assertFalse(AuraAudioEngine.shouldUpdateLimiter(AuraDspTuning.DEFAULT_LIMITER, AuraDspTuning.DEFAULT_LIMITER))
        assertFalse(AuraAudioEngine.shouldUpdateLimiter(AuraDspTuning.SUB_BASS_3D_LIMITER, AuraDspTuning.SUB_BASS_3D_LIMITER))
        assertTrue(AuraAudioEngine.shouldUpdateLimiter(null, AuraDspTuning.LIMITER_OFF))
        assertTrue(AuraAudioEngine.shouldUpdateLimiter(AuraDspTuning.LIMITER_OFF, AuraDspTuning.SUB_BASS_3D_LIMITER))
        assertTrue(AuraAudioEngine.shouldUpdateLimiter(AuraDspTuning.DEFAULT_LIMITER, AuraDspTuning.SUB_BASS_3D_LIMITER))
    }

    @Test
    fun aiSpectrumClassifier_distinguishesSpeechFromMusicIgnoresSilenceAndSmoothsWithoutPumping() {
        // 256-bin FFT at 44100 Hz -> 172.26 Hz per bin
        val silentFft = ByteArray(256)
        assertNull("Silent frame must return null to prevent EQ pumping", AiSpectrumClassifier.classifyFftToMusicBlend(silentFft, 44_100))

        // Speech/Gaming dominant frame: strong mid-band bins k=3..18 (~500 Hz - 3.1 kHz)
        val speechFft = ByteArray(256)
        for (k in 3..18) {
            speechFft[k * 2] = 45
            speechFft[k * 2 + 1] = 20
        }
        val speechScore = AiSpectrumClassifier.classifyFftToMusicBlend(speechFft, 44_100)!!
        assertTrue("Speech/gaming mid-heavy FFT should classify near 0.0, got $speechScore", speechScore < 0.15f)

        // Music/Media rich frame: strong bass (k=1: 172 Hz) + treble/air (k=30..75: 5.1 kHz - 12.9 kHz)
        val musicFft = ByteArray(256)
        musicFft[2] = 90
        musicFft[3] = 50
        for (k in 30..75) {
            musicFft[k * 2] = 28
            musicFft[k * 2 + 1] = 16
        }
        val musicScore = AiSpectrumClassifier.classifyFftToMusicBlend(musicFft, 44_100)!!
        assertTrue("Music bass+treble FFT should classify near 1.0, got $musicScore", musicScore > 0.85f)

        // Exponential damping smooths cleanly over 400 ms tau without overshooting
        var blend = 0.0f
        blend = AiSpectrumClassifier.smoothStep(blend, 1.0f, elapsedMs = 120L, tauMs = 400f)
        assertTrue("120 ms damped step should move ~26% toward target, got $blend", blend in 0.20f..0.32f)
        val after400ms = AiSpectrumClassifier.smoothStep(0.0f, 1.0f, elapsedMs = 400L, tauMs = 400f)
        assertEquals(0.632f, after400ms, 0.02f)
    }

    @Test
    fun stage4BluetoothMapper_sanitizesBatteryMapsCodecsAndPrioritizesAuraFitD02() {
        // Real battery sanitization: valid 0..100, never fakes numbers for -1 / out-of-range
        assertNull(BluetoothCodecMapper.sanitizeBatteryPercent(null))
        assertNull(BluetoothCodecMapper.sanitizeBatteryPercent(-1))
        assertNull(BluetoothCodecMapper.sanitizeBatteryPercent(101))
        assertEquals(0, BluetoothCodecMapper.sanitizeBatteryPercent(0))
        assertEquals(85, BluetoothCodecMapper.sanitizeBatteryPercent(85))
        assertEquals(100, BluetoothCodecMapper.sanitizeBatteryPercent(100))

        // Standard Android A2DP codec IDs
        assertEquals("SBC Standard", BluetoothCodecMapper.codecTypeIdToLabel(0))
        assertEquals("AAC High Quality", BluetoothCodecMapper.codecTypeIdToLabel(1))
        assertEquals("aptX", BluetoothCodecMapper.codecTypeIdToLabel(2))
        assertEquals("aptX HD", BluetoothCodecMapper.codecTypeIdToLabel(3))
        assertEquals("LDAC", BluetoothCodecMapper.codecTypeIdToLabel(4))
        assertEquals("LC3", BluetoothCodecMapper.codecTypeIdToLabel(5))
        assertEquals("Opus", BluetoothCodecMapper.codecTypeIdToLabel(6))
        assertNull(BluetoothCodecMapper.codecTypeIdToLabel(99))

        // Whitespace-normalized & case-insensitive Monster Aura fit D02 matching
        assertEquals("Monster Aura fit D02", BluetoothCodecMapper.normalizeDeviceName("  Monster   Aura  fit   D02  "))
        assertTrue(BluetoothCodecMapper.isTargetAuraDevice("Monster  Aura fit D02"))
        assertTrue(BluetoothCodecMapper.isTargetAuraDevice("aura fit d02"))
        assertTrue(BluetoothCodecMapper.isTargetAuraDevice("MONSTER   AURA FIT D02"))
        assertFalse(BluetoothCodecMapper.isTargetAuraDevice("Car Multimedia"))
        assertFalse(BluetoothCodecMapper.isTargetAuraDevice(null))

        // Preferred earbud selection prioritizes Aura fit D02 over generic Bluetooth peripherals
        val selected = BluetoothCodecMapper.selectPreferredDevice(
            listOf(
                BluetoothDeviceSummary(name = "Car Multimedia", address = "11:22:33:44:55:66", isAudioClass = true),
                BluetoothDeviceSummary(name = "Smart Watch", address = "AA:BB:CC:DD:EE:FF", isAudioClass = false),
                BluetoothDeviceSummary(name = "Monster  Aura fit D02", address = "37:E1:F5:19:48:91", isAudioClass = true)
            )
        )
        assertEquals("Monster Aura fit D02", BluetoothCodecMapper.normalizeDeviceName(selected?.name))
        assertNull(BluetoothCodecMapper.selectPreferredDevice(emptyList()))
    }
}
