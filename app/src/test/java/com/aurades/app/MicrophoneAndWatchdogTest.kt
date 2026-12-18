package com.aurades.app

import com.aurades.app.audio.AuraAudioEngine
import com.aurades.app.audio.AuraDspTuning
import com.aurades.app.audio.MicrophoneDspProcessor
import com.aurades.app.audio.MultiSessionRegistry
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.MicBoostMode
import com.aurades.app.data.PersistedPrefs
import com.aurades.app.data.SoundMode
import com.aurades.app.data.SubBassPreset
import com.aurades.app.data.SurroundPreset
import com.aurades.app.data.VocalPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class MicrophoneAndWatchdogTest {

    @Test
    fun micGainMapping_scalesSmoothlyFromZeroThroughUnityToBoost() {
        assertEquals(0.0f, MicrophoneDspProcessor.gainLinearForPercent(-10), 0.001f)
        assertEquals(0.0f, MicrophoneDspProcessor.gainLinearForPercent(0), 0.001f)
        assertEquals(0.5f, MicrophoneDspProcessor.gainLinearForPercent(25), 0.001f)
        assertEquals(1.0f, MicrophoneDspProcessor.gainLinearForPercent(50), 0.001f)
        assertEquals(1.7f, MicrophoneDspProcessor.gainLinearForPercent(75), 0.001f)
        assertEquals(2.4f, MicrophoneDspProcessor.gainLinearForPercent(100), 0.001f)
        assertEquals(2.4f, MicrophoneDspProcessor.gainLinearForPercent(140), 0.001f)
    }

    @Test
    fun normalMode_scalesVoiceCleanlyAndSoftClipsWithoutWraparound() {
        val sampleRate = MicrophoneDspProcessor.DEFAULT_SAMPLE_RATE
        val sampleCount = 4_800 // 300 ms so gain smoother fully settles

        val zeroBuf = generateSinePcm(1000.0, 0.30, sampleRate, sampleCount)
        val pZero = MicrophoneDspProcessor(sampleRate).apply {
            setMode(MicBoostMode.NORMAL)
            setGainPercent(0)
        }
        pZero.processInPlace(zeroBuf, zeroBuf.size)
        assertTrue("0% gain should silence output", steadyStateRms(zeroBuf) < 5.0)

        val unityBuf = generateSinePcm(1000.0, 0.30, sampleRate, sampleCount)
        val pUnity = MicrophoneDspProcessor(sampleRate).apply {
            setMode(MicBoostMode.NORMAL)
            setGainPercent(50)
        }
        pUnity.processInPlace(unityBuf, unityBuf.size)
        val rmsUnity = steadyStateRms(unityBuf)
        assertTrue("50% gain should pass clear voice signal", rmsUnity > 4_000.0)

        val boostBuf = generateSinePcm(1000.0, 0.30, sampleRate, sampleCount)
        val pBoost = MicrophoneDspProcessor(sampleRate).apply {
            setMode(MicBoostMode.NORMAL)
            setGainPercent(100)
        }
        pBoost.processInPlace(boostBuf, boostBuf.size)
        val rmsBoost = steadyStateRms(boostBuf)
        assertTrue("100% gain ($rmsBoost) must boost louder than 50% ($rmsUnity)", rmsBoost > rmsUnity * 1.5)

        // Overload safety: full-scale input at 100% gain stays soft-clipped with no wrap-around
        val hotBuf = generateSinePcm(1000.0, 1.0, sampleRate, sampleCount)
        val pHot = MicrophoneDspProcessor(sampleRate).apply {
            setMode(MicBoostMode.NORMAL)
            setGainPercent(100)
        }
        pHot.processInPlace(hotBuf, hotBuf.size)
        val maxAbs = hotBuf.maxOf { abs(it.toInt()) }
        assertTrue("Soft clipper must cap peak safely below Short.MAX_VALUE ($maxAbs)", maxAbs <= 32_150)
    }

    @Test
    fun clearVoiceMode_applies100HzHighPassAndGentleSoftNoiseGate() {
        val sampleRate = MicrophoneDspProcessor.DEFAULT_SAMPLE_RATE
        val sampleCount = 4_800

        // 50 Hz low-frequency rumble should be heavily attenuated relative to 1 kHz speech
        val rumble50 = generateSinePcm(50.0, 0.35, sampleRate, sampleCount)
        MicrophoneDspProcessor(sampleRate).apply {
            setMode(MicBoostMode.CLEAR_VOICE)
            setGainPercent(50)
        }.processInPlace(rumble50, rumble50.size)

        val speech1000 = generateSinePcm(1000.0, 0.35, sampleRate, sampleCount)
        MicrophoneDspProcessor(sampleRate).apply {
            setMode(MicBoostMode.CLEAR_VOICE)
            setGainPercent(50)
        }.processInPlace(speech1000, speech1000.size)

        val rms50 = steadyStateRms(rumble50)
        val rms1000 = steadyStateRms(speech1000)
        assertTrue(
            "100 Hz HPF + presence should make 1 kHz ($rms1000) much stronger than 50 Hz rumble ($rms50)",
            rms1000 > rms50 * 2.0
        )

        // Soft noise gate should attenuate very quiet hum compared to NORMAL mode
        val quietNormal = generateSinePcm(1000.0, 0.004, sampleRate, sampleCount)
        MicrophoneDspProcessor(sampleRate).apply {
            setMode(MicBoostMode.NORMAL)
            setGainPercent(50)
        }.processInPlace(quietNormal, quietNormal.size)

        val quietClear = generateSinePcm(1000.0, 0.004, sampleRate, sampleCount)
        MicrophoneDspProcessor(sampleRate).apply {
            setMode(MicBoostMode.CLEAR_VOICE)
            setGainPercent(50)
        }.processInPlace(quietClear, quietClear.size)

        val rmsQuietNormal = steadyStateRms(quietNormal)
        val rmsQuietClear = steadyStateRms(quietClear)
        assertTrue(
            "Clear Voice soft gate ($rmsQuietClear) must attenuate quiet floor vs Normal ($rmsQuietNormal)",
            rmsQuietClear < rmsQuietNormal * 0.45
        )
    }

    @Test
    fun outdoorEncMode_rejectsWindRumbleAndNoiseFloorMoreAggressivelyThanClearVoice() {
        val sampleRate = MicrophoneDspProcessor.DEFAULT_SAMPLE_RATE
        val sampleCount = 4_800

        // 60 Hz wind/street rumble: 2-stage 150 Hz HPF must beat 1-stage 100 Hz HPF decisively
        val windClear = generateSinePcm(60.0, 0.35, sampleRate, sampleCount)
        MicrophoneDspProcessor(sampleRate).apply {
            setMode(MicBoostMode.CLEAR_VOICE)
            setGainPercent(50)
        }.processInPlace(windClear, windClear.size)

        val windOutdoor = generateSinePcm(60.0, 0.35, sampleRate, sampleCount)
        MicrophoneDspProcessor(sampleRate).apply {
            setMode(MicBoostMode.OUTDOOR_ENC)
            setGainPercent(50)
        }.processInPlace(windOutdoor, windOutdoor.size)

        val rmsWindClear = steadyStateRms(windClear)
        val rmsWindOutdoor = steadyStateRms(windOutdoor)
        assertTrue(
            "Outdoor ENC 150 Hz 2nd-order HPF ($rmsWindOutdoor) must cut 60 Hz wind far deeper than Clear Voice ($rmsWindClear)",
            rmsWindOutdoor < rmsWindClear * 0.50
        )

        // Quiet outdoor ambient floor: tighter Outdoor ENC gate must beat Clear Voice gate
        val floorClear = generateSinePcm(1000.0, 0.006, sampleRate, sampleCount)
        MicrophoneDspProcessor(sampleRate).apply {
            setMode(MicBoostMode.CLEAR_VOICE)
            setGainPercent(50)
        }.processInPlace(floorClear, floorClear.size)

        val floorOutdoor = generateSinePcm(1000.0, 0.006, sampleRate, sampleCount)
        MicrophoneDspProcessor(sampleRate).apply {
            setMode(MicBoostMode.OUTDOOR_ENC)
            setGainPercent(50)
        }.processInPlace(floorOutdoor, floorOutdoor.size)

        val rmsFloorClear = steadyStateRms(floorClear)
        val rmsFloorOutdoor = steadyStateRms(floorOutdoor)
        assertTrue(
            "Outdoor ENC gate ($rmsFloorOutdoor) must attenuate quiet ambient noise deeper than Clear Voice ($rmsFloorClear)",
            rmsFloorOutdoor < rmsFloorClear * 0.60
        )
    }

    @Test
    fun dspWatchdog_detectsRevokedControlAndDisabledEffectsWithoutLoopingOnUnsupportedVirtualizer() {
        // Fully healthy session -> no reattach
        assertFalse(
            AuraAudioEngine.needsWatchdogReattach(
                dpExists = true,
                dpEnabled = true,
                dpHasControl = true,
                virtualizerExpected = true,
                virtualizerExists = true,
                virtualizerEnabled = true,
                virtualizerHasControl = true
            )
        )

        // Healthy DP on OEM lacking Virtualizer hardware -> do NOT glitch-loop DP
        assertFalse(
            AuraAudioEngine.needsWatchdogReattach(
                dpExists = true,
                dpEnabled = true,
                dpHasControl = true,
                virtualizerExpected = true,
                virtualizerExists = false,
                virtualizerEnabled = false,
                virtualizerHasControl = false
            )
        )

        // Healthy Natural flat mode (Virtualizer intentionally disabled) -> no reattach
        assertFalse(
            AuraAudioEngine.needsWatchdogReattach(
                dpExists = true,
                dpEnabled = true,
                dpHasControl = true,
                virtualizerExpected = false,
                virtualizerExists = true,
                virtualizerEnabled = false,
                virtualizerHasControl = true
            )
        )

        // A Virtualizer-only holder is a valid limited fallback and must not glitch-loop.
        assertFalse(
            AuraAudioEngine.needsWatchdogReattach(
                dpExists = false,
                dpEnabled = false,
                dpHasControl = false,
                virtualizerExpected = true,
                virtualizerExists = true,
                virtualizerEnabled = true
            )
        )

        // If the only available Virtualizer is expected but loses enable/control, heal it once the retry window permits.
        assertTrue(
            AuraAudioEngine.needsWatchdogReattach(
                dpExists = false,
                dpEnabled = false,
                dpHasControl = false,
                virtualizerExpected = true,
                virtualizerExists = true,
                virtualizerEnabled = false,
                virtualizerHasControl = true
            )
        )

        // OS silently disabled DynamicsProcessing -> must reattach
        assertTrue(
            AuraAudioEngine.needsWatchdogReattach(
                dpExists = true,
                dpEnabled = false,
                dpHasControl = true,
                virtualizerExpected = true,
                virtualizerExists = true,
                virtualizerEnabled = true
            )
        )

        assertFalse(AuraAudioEngine.shouldRetrySession(nowElapsedMs = 14_999L, retryAfterElapsedMs = 15_000L))
        assertTrue(AuraAudioEngine.shouldRetrySession(nowElapsedMs = 15_000L, retryAfterElapsedMs = 15_000L))

        // OS silently revoked DynamicsProcessing control -> must reattach
        assertTrue(
            AuraAudioEngine.needsWatchdogReattach(
                dpExists = true,
                dpEnabled = true,
                dpHasControl = false,
                virtualizerExpected = false,
                virtualizerExists = false,
                virtualizerEnabled = false
            )
        )

        // OS silently disabled active Virtualizer -> must reattach
        assertTrue(
            AuraAudioEngine.needsWatchdogReattach(
                dpExists = true,
                dpEnabled = true,
                dpHasControl = true,
                virtualizerExpected = true,
                virtualizerExists = true,
                virtualizerEnabled = false,
                virtualizerHasControl = true
            )
        )

        // OS silently revoked Virtualizer control -> must reattach
        assertTrue(
            AuraAudioEngine.needsWatchdogReattach(
                dpExists = true,
                dpEnabled = true,
                dpHasControl = true,
                virtualizerExpected = true,
                virtualizerExists = true,
                virtualizerEnabled = true,
                virtualizerHasControl = false
            )
        )

        // Healthy Global Mix fallback mode (Equalizer + Virtualizer; BassBoost remains disabled) -> no reattach
        assertFalse(
            AuraAudioEngine.needsWatchdogReattach(
                dpExists = false,
                dpEnabled = false,
                dpHasControl = false,
                virtualizerExpected = true,
                virtualizerExists = true,
                virtualizerEnabled = true,
                virtualizerHasControl = true,
                usingLegacyFallback = true,
                fallbackEqExists = true,
                fallbackEqEnabled = true,
                fallbackEqHasControl = true
            )
        )

        // Fallback Equalizer lost control -> must reattach
        assertTrue(
            AuraAudioEngine.needsWatchdogReattach(
                dpExists = false,
                dpEnabled = false,
                dpHasControl = false,
                virtualizerExpected = true,
                virtualizerExists = true,
                virtualizerEnabled = true,
                virtualizerHasControl = true,
                usingLegacyFallback = true,
                fallbackEqExists = true,
                fallbackEqEnabled = true,
                fallbackEqHasControl = false
            )
        )
    }

    @Test
    fun multiSessionRegistry_preservesGlobalSession0AlongsideSpotifyAndRefusesGlobalDetach() {
        val registry = MultiSessionRegistry<String>()

        // Attach Global Session 0 (YouTube, TikTok, Telegram, Browsers)
        assertNull(registry.put(MultiSessionRegistry.GLOBAL_OUTPUT_MIX_SESSION, "global_mix_0"))

        // Attach Spotify session 42 and another player session 77 -> Global Session 0 untouched
        assertNull(registry.put(42, "spotify_42"))
        assertNull(registry.put(77, "media_77"))

        assertEquals(3, registry.size())
        assertEquals("global_mix_0", registry.get(0))
        assertEquals("spotify_42", registry.get(42))
        assertEquals("media_77", registry.get(77))
        assertEquals(setOf(0, 42, 77), registry.sessionIdsSnapshot().toSet())

        // Attempting to detach Global Session 0 via detachNonGlobal is strictly ignored
        assertNull(registry.detachNonGlobal(0))
        assertTrue("Global Session 0 must stay permanently active", registry.contains(0))

        // Detaching Spotify session 42 leaves Global Session 0 and 77 intact
        assertEquals("spotify_42", registry.detachNonGlobal(42))
        assertFalse(registry.contains(42))
        assertTrue(registry.contains(0))
        assertTrue(registry.contains(77))
        assertEquals(2, registry.size())
    }

    @Test
    fun primaryPlayerSessionChoice_isStableAcrossRegistryIterationOrder() {
        assertEquals(42, AuraAudioEngine.selectPrimaryPlayerSessionId(listOf(77, 0, 42)))
        assertEquals(42, AuraAudioEngine.selectPrimaryPlayerSessionId(listOf(42, 77, 0)))
        assertNull(AuraAudioEngine.selectPrimaryPlayerSessionId(listOf(0, -1)))
    }

    @Test
    fun globalFallbackPolicyAndHardwareEqInterpolation_mapAirPodsPro3CurveCleanly() {
        // Primary DynamicsProcessing healthy -> do NOT fall back
        assertFalse(
            AuraAudioEngine.shouldEngageGlobalFallback(
                dpCreated = true,
                dpApplySucceeded = true,
                dpEnabled = true,
                dpHasControl = true
            )
        )
        // Any OEM Android 15 rejection (null, apply fail, disabled, or no control) -> engage fallback
        assertTrue(AuraAudioEngine.shouldEngageGlobalFallback(false, false, false, false))
        assertTrue(AuraAudioEngine.shouldEngageGlobalFallback(true, false, true, true))
        assertTrue(AuraAudioEngine.shouldEngageGlobalFallback(true, true, false, true))
        assertTrue(AuraAudioEngine.shouldEngageGlobalFallback(true, true, true, false))

        // Map the retuned Monster Aura Fit D02 Sub-Bass 3D curve onto a typical 5-band Android OEM Equalizer.
        val subBass3dProfile = AuraDspTuning.resolveProfile(
            soundMode = SoundMode.SUB_BASS_3D,
            subBassPercent = 85,
            surroundPercent = 92,
            vocalPercent = 90
        )
        val band60Hz = AuraDspTuning.interpolateGainDbAtFrequency(subBass3dProfile.preEqGainsDb, 60f)
        val band240Hz = AuraDspTuning.interpolateGainDbAtFrequency(subBass3dProfile.preEqGainsDb, 240f)
        val band1200Hz = AuraDspTuning.interpolateGainDbAtFrequency(subBass3dProfile.preEqGainsDb, 1200f)
        val band2600Hz = AuraDspTuning.interpolateGainDbAtFrequency(subBass3dProfile.preEqGainsDb, 2600f)
        val band12000Hz = AuraDspTuning.interpolateGainDbAtFrequency(subBass3dProfile.preEqGainsDb, 12000f)

        assertTrue("60 Hz fallback band should preserve tight sub-bass impact ($band60Hz)", band60Hz in 4.5f..5.1f)
        assertTrue("240 Hz fallback band should preserve the low-mid clarity cut ($band240Hz)", band240Hz <= -2.9f)
        assertTrue("1.2 kHz fallback band should keep vocals natural ($band1200Hz)", band1200Hz in 0.45f..0.55f)
        assertTrue("2.6 kHz fallback band should keep vocal presence clear ($band2600Hz)", band2600Hz in 1.7f..1.9f)
        assertTrue("12 kHz fallback band should retain smooth air without excess lift ($band12000Hz)", band12000Hz in 1.4f..1.6f)

        // Millibel conversion clamps cleanly to hardware bounds
        assertEquals(740.toShort(), AuraDspTuning.gainDbToMillibels(7.4f, (-1500).toShort(), 1500.toShort()))
        assertEquals(1000.toShort(), AuraDspTuning.gainDbToMillibels(12.0f, (-1000).toShort(), 1000.toShort()))
        assertEquals((-1000).toShort(), AuraDspTuning.gainDbToMillibels(-12.0f, (-1000).toShort(), 1000.toShort()))

        // Legacy BassBoost is strictly disabled (0) across ALL modes to prevent double-boosting/clipping
        for (mode in SoundMode.entries) {
            val profile = AuraDspTuning.resolveProfile(
                soundMode = mode,
                subBassPercent = SubBassPreset.MAX_THUMP.targetPercent,
                surroundPercent = SurroundPreset.CINEMA_3D.targetPercent,
                vocalPercent = VocalPreset.STUDIO_CRISP.targetPercent
            )
            assertEquals("Legacy BassBoost must stay 0 in $mode", 0.toShort(), profile.legacyBassBoostStrength)
            assertEquals("Fallback BassBoost must stay 0 in $mode", 0.toShort(), AuraDspTuning.calculateFallbackBassBoostStrength(profile))
        }
    }

    @Test
    fun sidetoneColdStartDefaults_alwaysDisabledToProtectBluetoothA2dp() {
        assertFalse("UI state must default sidetone OFF", AuraPodUiState().sidetoneEnabled)
        assertFalse("Persisted prefs must default sidetone OFF", PersistedPrefs().sidetoneEnabled)
        assertEquals(MicBoostMode.NORMAL, MicBoostMode.fromId("normal"))
        assertEquals(MicBoostMode.CLEAR_VOICE, MicBoostMode.fromId("clear_voice"))
        assertEquals(MicBoostMode.OUTDOOR_ENC, MicBoostMode.fromId("outdoor_enc"))
        assertEquals(50, MicBoostMode.NORMAL.defaultGain)
        assertEquals(72, MicBoostMode.CLEAR_VOICE.defaultGain)
        assertEquals(90, MicBoostMode.OUTDOOR_ENC.defaultGain)
    }

    private fun generateSinePcm(
        freqHz: Double,
        amplitude: Double,
        sampleRateHz: Int,
        count: Int
    ): ShortArray {
        val out = ShortArray(count)
        val scale = Short.MAX_VALUE * amplitude
        for (i in 0 until count) {
            val sample = sin(2.0 * PI * freqHz * i / sampleRateHz) * scale
            out[i] = sample.roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    private fun steadyStateRms(buffer: ShortArray): Double {
        val start = buffer.size / 2
        var sumSq = 0.0
        val count = buffer.size - start
        for (i in start until buffer.size) {
            val v = buffer[i].toDouble()
            sumSq += v * v
        }
        return sqrt(sumSq / count.coerceAtLeast(1))
    }
}
