package com.aurades.app.audio

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The 4 acoustic scenes classified offline by Google YAMNet (or safe spectral heuristic fallback)
 * inside `AI Adaptive` mode.
 */
enum class AiAudioScene(val displayName: String) {
    SPEECH_PODCAST_CALL("Speech / Podcast / Call"),
    BASS_HIGH_ENERGY("Bass / High-Energy Music"),
    ACOUSTIC_VOCAL_BALLAD("Acoustic / Vocal / Ballad"),
    MOVIE_CINEMA_GAMING("Movie / Cinema / Gaming")
}

/**
 * Normalized probability distribution across the 4 [AiAudioScene] targets.
 */
data class SceneProbabilities(
    val speech: Float,
    val bassHighEnergy: Float,
    val acousticVocal: Float,
    val movieCinema: Float
) {
    fun forScene(scene: AiAudioScene): Float = when (scene) {
        AiAudioScene.SPEECH_PODCAST_CALL -> speech
        AiAudioScene.BASS_HIGH_ENERGY -> bassHighEnergy
        AiAudioScene.ACOUSTIC_VOCAL_BALLAD -> acousticVocal
        AiAudioScene.MOVIE_CINEMA_GAMING -> movieCinema
    }

    fun dominantScene(): AiAudioScene {
        var best = AiAudioScene.ACOUSTIC_VOCAL_BALLAD
        var bestScore = acousticVocal
        if (speech > bestScore) {
            best = AiAudioScene.SPEECH_PODCAST_CALL
            bestScore = speech
        }
        if (bassHighEnergy > bestScore) {
            best = AiAudioScene.BASS_HIGH_ENERGY
            bestScore = bassHighEnergy
        }
        if (movieCinema > bestScore) {
            best = AiAudioScene.MOVIE_CINEMA_GAMING
        }
        return best
    }

    fun normalized(): SceneProbabilities {
        val s = speech.coerceAtLeast(0f)
        val b = bassHighEnergy.coerceAtLeast(0f)
        val a = acousticVocal.coerceAtLeast(0f)
        val m = movieCinema.coerceAtLeast(0f)
        val sum = s + b + a + m
        if (sum <= 1e-6f) {
            return SceneProbabilities(0.25f, 0.25f, 0.25f, 0.25f)
        }
        return SceneProbabilities(
            speech = s / sum,
            bassHighEnergy = b / sum,
            acousticVocal = a / sum,
            movieCinema = m / sum
        )
    }
}

/**
 * Pure, JVM-testable mapper converting Google YAMNet's 521 AudioSet output probabilities
 * (indices verified directly against `yamnet_label_list.txt` inside `yamnet.tflite`) into
 * the 4 [AiAudioScene] acoustic tuning targets, plus safe 16 kHz resampling and spectral fallback.
 */
object YamnetSceneMapper {

    const val YAMNET_CLASS_COUNT = 521
    const val YAMNET_SAMPLE_RATE_HZ = 16_000
    const val YAMNET_WINDOW_SAMPLES = 15_600 // 0.975s rolling window at 16 kHz mono float
    const val MODEL_ASSET_PATH = "models/yamnet.tflite"
    const val MIN_ACTIVE_SCORE_SUM = 0.02f

    // Verified indices from embedded yamnet_label_list.txt (521 AudioSet classes)
    private val SPEECH_CLASS_WEIGHTS: Map<Int, Float> = mapOf(
        0 to 1.35f,   // Speech
        1 to 0.90f,   // Child speech, kid speaking
        2 to 1.35f,   // Conversation
        3 to 1.40f,   // Narration, monologue
        4 to 0.70f,   // Babbling
        5 to 1.00f,   // Speech synthesizer
        12 to 0.95f,  // Whispering
        13 to 0.45f,  // Laughter
        63 to 0.95f,  // Chatter
        65 to 0.80f,  // Hubbub, speech noise, speech babble
        518 to 0.65f, // Television
        519 to 0.75f  // Radio
    )

    private val BASS_HIGH_ENERGY_CLASS_WEIGHTS: Map<Int, Float> = mapOf(
        137 to 0.85f, // Bass guitar
        157 to 1.05f, // Drum kit
        158 to 1.15f, // Drum machine
        159 to 0.90f, // Drum
        160 to 0.85f, // Snare drum
        162 to 0.85f, // Drum roll
        163 to 1.25f, // Bass drum
        212 to 1.45f, // Hip hop music
        213 to 1.10f, // Beatboxing
        214 to 0.95f, // Rock music
        215 to 1.15f, // Heavy metal
        216 to 1.00f, // Punk rock
        223 to 1.00f, // Reggae
        227 to 1.05f, // Funk
        231 to 1.10f, // Disco
        234 to 1.35f, // Electronic music
        235 to 1.40f, // House music
        236 to 1.40f, // Techno
        237 to 1.50f, // Dubstep
        238 to 1.50f, // Drum and bass
        239 to 1.25f, // Electronica
        240 to 1.50f, // Electronic dance music
        242 to 1.35f, // Trance music
        252 to 1.15f, // Afrobeat
        269 to 1.35f  // Dance music
    )

    private val ACOUSTIC_VOCAL_CLASS_WEIGHTS: Map<Int, Float> = mapOf(
        24 to 1.15f,  // Singing
        25 to 1.25f,  // Choir
        29 to 0.95f,  // Child singing
        132 to 0.22f, // Generic Music (low weight so specific sub-genres win cleanly)
        135 to 0.95f, // Guitar
        138 to 1.40f, // Acoustic guitar
        148 to 1.40f, // Piano
        149 to 1.10f, // Electric piano
        179 to 1.20f, // Orchestra
        186 to 1.35f, // Violin, fiddle
        188 to 1.35f, // Cello
        191 to 1.20f, // Flute
        192 to 1.20f, // Saxophone
        194 to 1.25f, // Harp
        211 to 0.65f, // Pop music
        221 to 0.85f, // Rhythm and blues
        222 to 1.15f, // Soul music
        228 to 1.35f, // Folk music
        230 to 1.35f, // Jazz
        232 to 1.45f, // Classical music
        233 to 1.30f, // Opera
        246 to 1.20f, // Blues
        249 to 1.40f, // Vocal music
        250 to 1.40f, // A capella
        266 to 1.25f, // Lullaby
        272 to 1.15f, // Sad music
        273 to 1.25f  // Tender music
    )

    private val MOVIE_CINEMA_GAMING_CLASS_WEIGHTS: Map<Int, Float> = mapOf(
        11 to 0.70f,  // Screaming
        105 to 0.85f, // Roar
        241 to 0.85f, // Ambient music
        263 to 1.20f, // Theme music
        265 to 1.45f, // Soundtrack music
        267 to 1.45f, // Video game music
        276 to 1.30f, // Scary music
        280 to 1.15f, // Thunderstorm
        281 to 1.25f, // Thunder
        317 to 1.00f, // Police car (siren)
        318 to 0.90f, // Ambulance (siren)
        331 to 1.10f, // Jet engine
        333 to 1.15f, // Helicopter
        390 to 1.00f, // Siren
        420 to 1.50f, // Explosion
        421 to 1.45f, // Gunshot, gunfire
        426 to 1.10f, // Fireworks
        430 to 1.35f, // Boom
        460 to 1.15f, // Bang
        463 to 1.25f, // Smash, crash
        498 to 1.35f  // Sound effect
    )

    /**
     * Maps a 521-class YAMNet probability array into normalized 4-scene probabilities.
     * Returns `null` when the audio frame carries negligible relevant energy (silence/noise)
     * so pauses never trigger erratic scene switches.
     */
    fun mapScoresToSceneProbabilities(scores: FloatArray): SceneProbabilities? {
        if (scores.isEmpty()) return null
        val speech = weightedSum(scores, SPEECH_CLASS_WEIGHTS)
        val bass = weightedSum(scores, BASS_HIGH_ENERGY_CLASS_WEIGHTS)
        val acoustic = weightedSum(scores, ACOUSTIC_VOCAL_CLASS_WEIGHTS)
        val cinema = weightedSum(scores, MOVIE_CINEMA_GAMING_CLASS_WEIGHTS)

        val total = speech + bass + acoustic + cinema
        if (!total.isFinite() || total < MIN_ACTIVE_SCORE_SUM) return null

        return SceneProbabilities(
            speech = speech / total,
            bassHighEnergy = bass / total,
            acousticVocal = acoustic / total,
            movieCinema = cinema / total
        )
    }

    /**
     * Safe offline FFT spectral fallback used when `yamnet.tflite` is absent or DRM/permissions
     * restrict PCM waveform capture. Returns `null` on silence.
     */
    fun classifySpectrumToSceneProbabilities(
        fftBytes: ByteArray,
        sampleRateHz: Int = 44_100
    ): SceneProbabilities? {
        val n = fftBytes.size
        if (n < 8 || sampleRateHz <= 0) return null

        val binHz = sampleRateHz.toFloat() / n.toFloat()
        val halfBins = n / 2

        var subBass = 0.0
        var lowMid = 0.0
        var vocalMid = 0.0
        var presence = 0.0
        var airHigh = 0.0

        for (k in 1 until halfBins) {
            val reIdx = k * 2
            val imIdx = reIdx + 1
            if (imIdx >= n) break
            val mag = hypot(fftBytes[reIdx].toDouble(), fftBytes[imIdx].toDouble())
            val freq = k * binHz
            when {
                freq in 20f..140f -> subBass += mag
                freq > 140f && freq <= 400f -> lowMid += mag
                freq > 400f && freq <= 2_500f -> vocalMid += mag
                freq > 2_500f && freq <= 6_000f -> presence += mag
                freq > 6_000f && freq <= 16_000f -> airHigh += mag
            }
        }

        val total = subBass + lowMid + vocalMid + presence + airHigh
        if (total < AiSpectrumClassifier.SILENCE_ENERGY_FLOOR) return null

        val subFrac = (subBass / total).toFloat()
        val lowMidFrac = (lowMid / total).toFloat()
        val vocalFrac = (vocalMid / total).toFloat()
        val presFrac = (presence / total).toFloat()
        val airFrac = (airHigh / total).toFloat()

        // Heuristic acoustic affinities matching our 4 scenes
        val speechScore = ((vocalFrac + presFrac * 0.7f) * 1.45f - subFrac * 1.6f - airFrac * 0.8f)
            .coerceAtLeast(0.05f)
        val bassScore = ((subFrac * 2.2f) + (airFrac * 0.65f) - vocalFrac * 0.35f)
            .coerceAtLeast(0.05f)
        val acousticScore = ((lowMidFrac * 0.85f + vocalFrac * 0.90f + airFrac * 0.95f) * (1f - subFrac * 0.6f))
            .coerceAtLeast(0.08f)
        val cinemaScore = ((subFrac * 1.15f + presFrac * 1.15f + airFrac * 1.10f) * 0.95f)
            .coerceAtLeast(0.05f)

        return SceneProbabilities(
            speech = speechScore,
            bassHighEnergy = bassScore,
            acousticVocal = acousticScore,
            movieCinema = cinemaScore
        ).normalized()
    }

    /**
     * Converts Android [android.media.audiofx.Visualizer.getWaveForm] unsigned 8-bit PCM bytes
     * (`0..255`, centered at `128`) into normalized `[-1.0f..+1.0f]` mono float samples linearly
     * resampled to 16 kHz for YAMNet.
     */
    fun resampleUnsigned8BitPcmTo16kHz(
        waveformBytes: ByteArray,
        sourceSampleRateHz: Int
    ): FloatArray {
        if (waveformBytes.isEmpty() || sourceSampleRateHz <= 0) return FloatArray(0)
        val ratio = YAMNET_SAMPLE_RATE_HZ.toDouble() / sourceSampleRateHz.toDouble()
        val outLen = (waveformBytes.size * ratio).roundToInt().coerceAtLeast(1)
        val out = FloatArray(outLen)
        val lastSrcIdx = waveformBytes.lastIndex
        val step = if (outLen > 1) lastSrcIdx.toDouble() / (outLen - 1).toDouble() else 0.0

        for (i in 0 until outLen) {
            val srcPos = i * step
            val idx0 = srcPos.toInt().coerceIn(0, lastSrcIdx)
            val idx1 = (idx0 + 1).coerceIn(0, lastSrcIdx)
            val frac = (srcPos - idx0).toFloat()
            val s0 = ((waveformBytes[idx0].toInt() and 0xFF) - 128) / 128f
            val s1 = ((waveformBytes[idx1].toInt() and 0xFF) - 128) / 128f
            out[i] = (s0 + (s1 - s0) * frac).coerceIn(-1f, 1f)
        }
        return out
    }

    private fun weightedSum(scores: FloatArray, weights: Map<Int, Float>): Float {
        var acc = 0f
        for ((idx, weight) in weights) {
            if (idx in scores.indices) {
                val p = scores[idx]
                if (p.isFinite() && p > 0f) {
                    acc += p * weight
                }
            }
        }
        return acc
    }
}

/**
 * Builds a chronological YAMNet window from overlapping Visualizer waveform snapshots.
 * Snapshots are trimmed to newly elapsed samples; short missing intervals are zero-filled and a
 * gap longer than two snapshot durations resets the window instead of time-compressing old audio.
 */
class YamnetWaveformWindowAssembler(
    private val windowSamples: Int = YamnetSceneMapper.YAMNET_WINDOW_SAMPLES,
    private val targetSampleRateHz: Int = YamnetSceneMapper.YAMNET_SAMPLE_RATE_HZ
) {
    private val ring = FloatArray(windowSamples.coerceAtLeast(1))
    private var writePosition = 0
    private var filledSamples = 0
    private var lastFrameTimestampNs: Long? = null

    @Synchronized
    fun appendFrame(
        frame: FloatArray,
        frameDurationNs: Long,
        timestampNs: Long
    ): Boolean {
        if (frame.isEmpty() || frameDurationNs <= 0L) {
            reset()
            return false
        }

        val previousTimestamp = lastFrameTimestampNs
        var missingSamples = 0
        val newSampleCount = if (previousTimestamp == null) {
            frame.size
        } else {
            val elapsedNs = timestampNs - previousTimestamp
            if (elapsedNs <= 0L || elapsedNs > frameDurationNs * 2L) {
                reset()
                frame.size
            } else {
                val elapsedSamples = ((elapsedNs.toDouble() * targetSampleRateHz) / 1_000_000_000.0)
                    .roundToInt()
                    .coerceAtLeast(1)
                if (elapsedSamples > frame.size) {
                    missingSamples = elapsedSamples - frame.size
                    frame.size
                } else {
                    elapsedSamples
                }
            }
        }

        repeat(missingSamples) {
            ring[writePosition] = 0f
            writePosition = (writePosition + 1) % ring.size
            if (filledSamples < ring.size) filledSamples++
        }
        val firstNewSample = frame.size - newSampleCount
        for (index in firstNewSample until frame.size) {
            ring[writePosition] = frame[index].coerceIn(-1f, 1f)
            writePosition = (writePosition + 1) % ring.size
            if (filledSamples < ring.size) filledSamples++
        }
        lastFrameTimestampNs = timestampNs
        return filledSamples == ring.size
    }

    @Synchronized
    fun windowOrNull(): FloatArray? {
        if (filledSamples < ring.size) return null
        return FloatArray(ring.size) { offset -> ring[(writePosition + offset) % ring.size] }
    }

    @Synchronized
    fun reset() {
        writePosition = 0
        filledSamples = 0
        lastFrameTimestampNs = null
    }
}

/**
 * Pure, JVM-testable anti-flicker Exponential Moving Average (EMA) + minimum hysteresis hold
 * controller preventing nervous scene flapping in `AI Adaptive` mode.
 */
class YamnetSceneSmoother(
    initialScene: AiAudioScene = AiAudioScene.ACOUSTIC_VOCAL_BALLAD,
    private val emaAlpha: Float = DEFAULT_EMA_ALPHA,
    private val minHoldMs: Long = DEFAULT_MIN_HOLD_MS,
    private val switchMargin: Float = DEFAULT_SWITCH_MARGIN,
    private val minConfidenceToSwitch: Float = DEFAULT_MIN_CONFIDENCE
) {
    private var activeScene: AiAudioScene = initialScene
    private var emaProbs: SceneProbabilities = initialDistribution(initialScene)
    private var lastSwitchMs: Long = Long.MIN_VALUE
    private var pendingCandidate: AiAudioScene? = null
    private var pendingCandidateSinceMs: Long = Long.MIN_VALUE

    @Synchronized
    fun update(observation: SceneProbabilities, timestampMs: Long): AiAudioScene {
        val norm = observation.normalized()
        val alpha = emaAlpha.coerceIn(0.05f, 0.95f)
        val inv = 1f - alpha

        emaProbs = SceneProbabilities(
            speech = emaProbs.speech * inv + norm.speech * alpha,
            bassHighEnergy = emaProbs.bassHighEnergy * inv + norm.bassHighEnergy * alpha,
            acousticVocal = emaProbs.acousticVocal * inv + norm.acousticVocal * alpha,
            movieCinema = emaProbs.movieCinema * inv + norm.movieCinema * alpha
        ).normalized()

        val candidate = emaProbs.dominantScene()
        val candidateProb = emaProbs.forScene(candidate)
        val currentProb = emaProbs.forScene(activeScene)

        if (candidate == activeScene ||
            candidateProb < minConfidenceToSwitch ||
            candidateProb < currentProb + switchMargin
        ) {
            pendingCandidate = null
            pendingCandidateSinceMs = Long.MIN_VALUE
            return activeScene
        }

        // Require the challenger scene to stay continuously dominant for minHoldMs (3.5s)
        // so alternating bursts or brief transients never cause nervous scene flapping.
        if (pendingCandidate != candidate) {
            pendingCandidate = candidate
            pendingCandidateSinceMs = timestampMs
            return activeScene
        }

        val pendingHeldMs = (timestampMs - pendingCandidateSinceMs).coerceAtLeast(0L)
        val cooldownElapsedMs = if (lastSwitchMs == Long.MIN_VALUE) {
            minHoldMs
        } else {
            (timestampMs - lastSwitchMs).coerceAtLeast(0L)
        }

        if (pendingHeldMs >= minHoldMs && cooldownElapsedMs >= minHoldMs) {
            activeScene = candidate
            lastSwitchMs = timestampMs
            pendingCandidate = null
            pendingCandidateSinceMs = Long.MIN_VALUE
        }
        return activeScene
    }

    @Synchronized
    fun getActiveScene(): AiAudioScene = activeScene

    @Synchronized
    fun getSmoothedProbabilities(): SceneProbabilities = emaProbs

    @Synchronized
    fun reset(
        scene: AiAudioScene = AiAudioScene.ACOUSTIC_VOCAL_BALLAD,
        timestampMs: Long = Long.MIN_VALUE
    ) {
        activeScene = scene
        emaProbs = initialDistribution(scene)
        lastSwitchMs = timestampMs
        pendingCandidate = null
        pendingCandidateSinceMs = Long.MIN_VALUE
    }

    private fun initialDistribution(scene: AiAudioScene): SceneProbabilities = when (scene) {
        AiAudioScene.SPEECH_PODCAST_CALL -> SceneProbabilities(0.55f, 0.15f, 0.15f, 0.15f)
        AiAudioScene.BASS_HIGH_ENERGY -> SceneProbabilities(0.15f, 0.55f, 0.15f, 0.15f)
        AiAudioScene.ACOUSTIC_VOCAL_BALLAD -> SceneProbabilities(0.15f, 0.15f, 0.55f, 0.15f)
        AiAudioScene.MOVIE_CINEMA_GAMING -> SceneProbabilities(0.15f, 0.15f, 0.15f, 0.55f)
    }

    companion object {
        const val DEFAULT_EMA_ALPHA = 0.35f
        const val DEFAULT_MIN_HOLD_MS = 3_500L // 3-4s hysteresis hold prevents nervous scene flapping
        const val DEFAULT_SWITCH_MARGIN = 0.08f
        const val DEFAULT_MIN_CONFIDENCE = 0.32f
    }
}

/**
 * Guarded offline LiteRT (`com.google.ai.edge.litert`) runner for Google's quantized YAMNet model
 * (`assets/models/yamnet.tflite`, 16 kHz mono float input -> 521 AudioSet class probabilities).
 *
 * Strictly safe on Android 12-15 (`arm64-v8a`):
 * - Lazily initialized only on a low-priority background thread (never UI/audio callback thread).
 * - Never crashes if `yamnet.tflite` is missing or if native LiteRT initialization fails.
 */
class YamnetTfliteRunner(context: Context) {

    private val appContext = context.applicationContext
    private val lock = Any()

    @Volatile
    private var interpreter: Interpreter? = null

    @Volatile
    private var initAttempted: Boolean = false

    @Volatile
    private var inputRank: Int = 1

    fun isModelAvailable(): Boolean = synchronized(lock) {
        ensureLoadedLocked()
        interpreter != null
    }

    /**
     * Runs YAMNet inference on a 16 kHz mono float waveform window (`[-1f..+1f]`) and returns the
     * frame-averaged 521-class probability array, or `null` if the model is unavailable/failed.
     */
    fun classify(waveform16kHz: FloatArray): FloatArray? {
        if (waveform16kHz.size < 4_000) return null
        return synchronized(lock) {
            ensureLoadedLocked()
            val activeInterpreter = interpreter ?: return@synchronized null
            try {
                val window = if (waveform16kHz.size == YamnetSceneMapper.YAMNET_WINDOW_SAMPLES) {
                    waveform16kHz
                } else {
                    FloatArray(YamnetSceneMapper.YAMNET_WINDOW_SAMPLES).also { dst ->
                        val copyLen = minOf(waveform16kHz.size, dst.size)
                        System.arraycopy(
                            waveform16kHz,
                            waveform16kHz.size - copyLen,
                            dst,
                            dst.size - copyLen,
                            copyLen
                        )
                    }
                }

                val inputObj: Any = if (inputRank == 2) arrayOf(window) else window
                val outShape = activeInterpreter.getOutputTensor(0).shape()
                val numClasses = outShape.lastOrNull()?.takeIf { it > 0 } ?: YamnetSceneMapper.YAMNET_CLASS_COUNT

                if (outShape.size == 2) {
                    val frames = outShape[0].coerceAtLeast(1)
                    val output = Array(frames) { FloatArray(numClasses) }
                    activeInterpreter.run(inputObj, output)
                    averageFrames(output, numClasses)
                } else {
                    val output = FloatArray(numClasses)
                    activeInterpreter.run(inputObj, output)
                    output
                }
            } catch (t: Throwable) {
                AuraDiagnosticsLog.warn("YAMNET", "Inference fallback (${t.javaClass.simpleName})")
                null
            }
        }
    }

    fun close() {
        synchronized(lock) {
            try {
                interpreter?.close()
            } catch (_: Throwable) {
                // Ignore cleanup errors
            }
            interpreter = null
            initAttempted = false
        }
    }

    private fun ensureLoadedLocked() {
        if (initAttempted) return
        initAttempted = true
        try {
            val modelBuffer = loadModelBufferSafely() ?: run {
                AuraDiagnosticsLog.info(
                    "YAMNET",
                    "yamnet.tflite not bundled — using adaptive spectral heuristic fallback"
                )
                return
            }
            val options = Interpreter.Options().apply {
                setNumThreads(2)
            }
            val created = Interpreter(modelBuffer, options)
            val inTensor = created.getInputTensor(0)
            val inShape = inTensor.shape()
            inputRank = inShape.size.coerceIn(1, 2)
            if (inShape.size == 1 && inShape[0] != YamnetSceneMapper.YAMNET_WINDOW_SAMPLES) {
                created.resizeInput(0, intArrayOf(YamnetSceneMapper.YAMNET_WINDOW_SAMPLES))
                created.allocateTensors()
            } else if (inShape.size == 2 && inShape[1] != YamnetSceneMapper.YAMNET_WINDOW_SAMPLES) {
                created.resizeInput(0, intArrayOf(1, YamnetSceneMapper.YAMNET_WINDOW_SAMPLES))
                created.allocateTensors()
            }
            interpreter = created
            AuraDiagnosticsLog.ok(
                "YAMNET",
                "Offline Google YAMNet loaded via LiteRT (inputShape=${created.getInputTensor(0).shape().contentToString()})"
            )
        } catch (t: Throwable) {
            AuraDiagnosticsLog.warn(
                "YAMNET",
                "LiteRT init unavailable (${t.javaClass.simpleName}) — using adaptive heuristic fallback"
            )
            interpreter = null
        }
    }

    private fun loadModelBufferSafely(): ByteBuffer? {
        // Primary zero-copy mmap path (requires noCompress += "tflite")
        try {
            appContext.assets.openFd(YamnetSceneMapper.MODEL_ASSET_PATH).use { afd ->
                FileInputStream(afd.fileDescriptor).use { fis ->
                    val mapped: MappedByteBuffer = fis.channel.map(
                        FileChannel.MapMode.READ_ONLY,
                        afd.startOffset,
                        afd.declaredLength
                    )
                    return mapped
                }
            }
        } catch (_: Throwable) {
            // Fall through to stream loader if asset was compressed or openFd unsupported
        }

        return try {
            appContext.assets.open(YamnetSceneMapper.MODEL_ASSET_PATH).use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size < 1024) return null
                ByteBuffer.allocateDirect(bytes.size).apply {
                    order(ByteOrder.nativeOrder())
                    put(bytes)
                    rewind()
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun averageFrames(frames: Array<FloatArray>, numClasses: Int): FloatArray {
        if (frames.size == 1) return frames[0]
        val avg = FloatArray(numClasses)
        val inv = 1f / frames.size.toFloat()
        for (frame in frames) {
            val limit = minOf(numClasses, frame.size)
            for (i in 0 until limit) {
                avg[i] += frame[i] * inv
            }
        }
        return avg
    }
}
