package com.aurades.app

import com.aurades.app.audio.AiAudioScene
import com.aurades.app.audio.SceneProbabilities
import com.aurades.app.audio.YamnetSceneMapper
import com.aurades.app.audio.YamnetSceneSmoother
import com.aurades.app.audio.YamnetWaveformWindowAssembler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-Kotlin JVM unit tests for Google YAMNet 521-class scene mapping, EMA + hysteresis
 * anti-flicker smoothing, 16 kHz resampling, and spectral fallback (zero native JNI calls).
 */
class YamnetSceneMapperTest {

    @Test
    fun mapScoresToSceneProbabilities_classifiesAllFourAudioSetScenesAccurately() {
        // 1. Speech / Podcast / Call (idx 0 = Speech, 2 = Conversation, 3 = Narration)
        val speechScores = FloatArray(YamnetSceneMapper.YAMNET_CLASS_COUNT)
        speechScores[0] = 0.72f
        speechScores[3] = 0.25f
        val speechProbs = YamnetSceneMapper.mapScoresToSceneProbabilities(speechScores)
        assertNotNull(speechProbs)
        assertEquals(AiAudioScene.SPEECH_PODCAST_CALL, speechProbs!!.dominantScene())
        assertTrue(speechProbs.speech > 0.85f)

        // 2. Bass / High-Energy Music (idx 212 = Hip hop, 240 = EDM, 163 = Bass drum + generic 132 = Music)
        val bassScores = FloatArray(YamnetSceneMapper.YAMNET_CLASS_COUNT)
        bassScores[132] = 0.60f // Generic Music must NOT override specific EDM/Hip-hop classes
        bassScores[212] = 0.45f
        bassScores[240] = 0.40f
        bassScores[163] = 0.30f
        val bassProbs = YamnetSceneMapper.mapScoresToSceneProbabilities(bassScores)
        assertNotNull(bassProbs)
        assertEquals(AiAudioScene.BASS_HIGH_ENERGY, bassProbs!!.dominantScene())
        assertTrue(bassProbs.bassHighEnergy > 0.75f)

        // 3. Acoustic / Vocal / Ballad (idx 138 = Acoustic guitar, 148 = Piano, 249 = Vocal music)
        val acousticScores = FloatArray(YamnetSceneMapper.YAMNET_CLASS_COUNT)
        acousticScores[138] = 0.50f
        acousticScores[148] = 0.45f
        acousticScores[249] = 0.35f
        val acousticProbs = YamnetSceneMapper.mapScoresToSceneProbabilities(acousticScores)
        assertNotNull(acousticProbs)
        assertEquals(AiAudioScene.ACOUSTIC_VOCAL_BALLAD, acousticProbs!!.dominantScene())
        assertTrue(acousticProbs.acousticVocal > 0.85f)

        // 4. Movie / Cinema / Gaming (idx 265 = Soundtrack, 267 = Video game music, 420 = Explosion, 498 = Sound effect)
        val cinemaScores = FloatArray(YamnetSceneMapper.YAMNET_CLASS_COUNT)
        cinemaScores[265] = 0.40f
        cinemaScores[420] = 0.55f
        cinemaScores[498] = 0.35f
        val cinemaProbs = YamnetSceneMapper.mapScoresToSceneProbabilities(cinemaScores)
        assertNotNull(cinemaProbs)
        assertEquals(AiAudioScene.MOVIE_CINEMA_GAMING, cinemaProbs!!.dominantScene())
        assertTrue(cinemaProbs.movieCinema > 0.85f)

        // Silence / empty / NaN arrays return null safely
        assertNull(YamnetSceneMapper.mapScoresToSceneProbabilities(FloatArray(0)))
        assertNull(YamnetSceneMapper.mapScoresToSceneProbabilities(FloatArray(YamnetSceneMapper.YAMNET_CLASS_COUNT)))
        val nanScores = FloatArray(YamnetSceneMapper.YAMNET_CLASS_COUNT) { Float.NaN }
        assertNull(YamnetSceneMapper.mapScoresToSceneProbabilities(nanScores))
    }

    @Test
    fun yamnetSceneSmoother_blocksRapidFlappingWithEmaAndHysteresisHoldThenTransitionsCleanly() {
        val smoother = YamnetSceneSmoother(
            initialScene = AiAudioScene.ACOUSTIC_VOCAL_BALLAD,
            emaAlpha = 0.35f,
            minHoldMs = 3_500L,
            switchMargin = 0.08f
        )

        val speechBurst = SceneProbabilities(speech = 0.92f, bassHighEnergy = 0.03f, acousticVocal = 0.03f, movieCinema = 0.02f)
        val bassBurst = SceneProbabilities(speech = 0.03f, bassHighEnergy = 0.92f, acousticVocal = 0.03f, movieCinema = 0.02f)

        // Alternating 1-second bursts (0s..6s) must NOT rapidly flap scenes
        var switches = 0
        var last = smoother.getActiveScene()
        for (sec in 0..6) {
            val obs = if (sec % 2 == 0) speechBurst else bassBurst
            val next = smoother.update(obs, timestampMs = sec * 1_000L)
            if (next != last) {
                switches++
                last = next
            }
        }
        assertEquals("Alternating 1s bursts must not cause scene flapping", 0, switches)
        assertEquals(AiAudioScene.ACOUSTIC_VOCAL_BALLAD, smoother.getActiveScene())

        // Sustained Speech signal: must HOLD during < 3.5s continuous window, then switch cleanly
        smoother.reset(scene = AiAudioScene.ACOUSTIC_VOCAL_BALLAD, timestampMs = 10_000L)
        assertEquals(AiAudioScene.ACOUSTIC_VOCAL_BALLAD, smoother.update(speechBurst, 10_000L))
        // Starts continuous pending hold at 11_500ms once EMA crosses margin
        assertEquals(AiAudioScene.ACOUSTIC_VOCAL_BALLAD, smoother.update(speechBurst, 11_500L))
        assertEquals(AiAudioScene.ACOUSTIC_VOCAL_BALLAD, smoother.update(speechBurst, 13_000L))
        assertEquals(AiAudioScene.ACOUSTIC_VOCAL_BALLAD, smoother.update(speechBurst, 14_500L))
        // Sustained >= 3.5s continuously (15_100 - 11_500 = 3.6s) -> switches cleanly to Speech!
        assertEquals(AiAudioScene.SPEECH_PODCAST_CALL, smoother.update(speechBurst, 15_100L))

        // Immediately sending Bass bursts must stay locked on Speech during the 3.5s hold window
        assertEquals(AiAudioScene.SPEECH_PODCAST_CALL, smoother.update(bassBurst, 16_000L))
        assertEquals(AiAudioScene.SPEECH_PODCAST_CALL, smoother.update(bassBurst, 17_500L))
        assertEquals(AiAudioScene.SPEECH_PODCAST_CALL, smoother.update(bassBurst, 19_500L))
        // Sustained Bass past continuous 3.5s hold transitions cleanly to Bass / High-Energy Music
        assertEquals(AiAudioScene.BASS_HIGH_ENERGY, smoother.update(bassBurst, 21_200L))
    }

    @Test
    fun waveformResamplingAndSpectralFallback_handleAudioAndSilenceSafely() {
        // 48 kHz -> 16 kHz resampling (3:1 downsampling) stays bounded in [-1f..+1f]
        val src48k = ByteArray(480) { i ->
            when (i % 4) {
                0 -> 255.toByte() // +1.0
                2 -> 0.toByte()   // -1.0
                else -> 128.toByte() // 0.0
            }
        }
        val resampled16k = YamnetSceneMapper.resampleUnsigned8BitPcmTo16kHz(src48k, 48_000)
        assertEquals(160, resampled16k.size)
        assertTrue(resampled16k.all { it in -1.0f..1.0f })

        // Silence FFT returns null
        assertNull(YamnetSceneMapper.classifySpectrumToSceneProbabilities(ByteArray(256), 44_100))

        // Mid-dominant speech FFT maps to Speech / Podcast / Call
        val speechFft = ByteArray(256)
        for (k in 4..18) {
            speechFft[k * 2] = 55
            speechFft[k * 2 + 1] = 20
        }
        val speechFallback = YamnetSceneMapper.classifySpectrumToSceneProbabilities(speechFft, 44_100)
        assertNotNull(speechFallback)
        assertEquals(AiAudioScene.SPEECH_PODCAST_CALL, speechFallback!!.dominantScene())

        // Sub-bass dominant EDM/hip-hop FFT (k=1: ~86 Hz sub-bass + k=75..95: ~6.5-8.2 kHz hi-hat air)
        val bassFft = ByteArray(256)
        bassFft[2] = 120 // k=1 (~86 Hz) Re
        bassFft[3] = 80  // k=1 (~86 Hz) Im -> mag ~144
        for (k in 75..90) {
            bassFft[k * 2] = 5 // ~6.5-7.8 kHz air -> total ~80
        }
        val bassFallback = YamnetSceneMapper.classifySpectrumToSceneProbabilities(bassFft, 22_050)
        assertNotNull(bassFallback)
        assertEquals(AiAudioScene.BASS_HIGH_ENERGY, bassFallback!!.dominantScene())
    }

    @Test
    fun waveformAssembler_trimsOverlapAndResetsOnCaptureGap() {
        val assembler = YamnetWaveformWindowAssembler(windowSamples = 640, targetSampleRateHz = 16_000)
        val frame = FloatArray(371) { 0.5f }
        val frameDurationNs = 23_220_000L // 1024 samples at 44.1 kHz

        assertFalse(assembler.appendFrame(frame, frameDurationNs, timestampNs = 1_000_000_000L))
        assertTrue(assembler.appendFrame(frame, frameDurationNs, timestampNs = 1_020_000_000L))
        val complete = assembler.windowOrNull()
        assertNotNull(complete)
        assertEquals(640, complete!!.size)
        assertTrue(complete.all { it == 0.5f })

        // A 160 ms polling gap cannot be concatenated as if the waveform were continuous.
        val postGapFrame = FloatArray(371) { -0.5f }
        assertFalse(assembler.appendFrame(postGapFrame, frameDurationNs, timestampNs = 1_180_000_000L))
        assertNull(assembler.windowOrNull())
        assertTrue(assembler.appendFrame(postGapFrame, frameDurationNs, timestampNs = 1_200_000_000L))
        assertTrue(assembler.windowOrNull()!!.all { it == -0.5f })
    }
}
