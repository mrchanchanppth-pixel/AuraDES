package com.aurades.app.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.exp
import kotlin.math.hypot

/**
 * Pure, unit-testable FFT spectral energy helper & exponential smoother retained for lightweight
 * silence detection and compatibility.
 */
object AiSpectrumClassifier {

    const val DEFAULT_SMOOTHING_TAU_MS = 400f
    const val SILENCE_ENERGY_FLOOR = 18.0
    private const val SPEECH_MEDIA_FLOOR = 0.22f
    private const val MUSIC_MEDIA_CEILING = 0.58f

    fun classifyFftToMusicBlend(
        fftBytes: ByteArray,
        sampleRateHz: Int = 44_100
    ): Float? {
        val n = fftBytes.size
        if (n < 8 || sampleRateHz <= 0) return null

        val binHz = sampleRateHz.toFloat() / n.toFloat()
        val halfBins = n / 2

        var lowEnergy = 0.0
        var midEnergy = 0.0
        var highEnergy = 0.0

        for (k in 1 until halfBins) {
            val reIdx = k * 2
            val imIdx = reIdx + 1
            if (imIdx >= n) break

            val re = fftBytes[reIdx].toDouble()
            val im = fftBytes[imIdx].toDouble()
            val mag = hypot(re, im)
            val freqHz = k * binHz

            when {
                freqHz in 20f..250f -> lowEnergy += mag
                freqHz in 300f..4000f -> midEnergy += mag
                freqHz > 4000f && freqHz <= 16_000f -> highEnergy += mag
            }
        }

        val totalEnergy = lowEnergy + midEnergy + highEnergy
        if (totalEnergy < SILENCE_ENERGY_FLOOR) return null

        val mediaFraction = ((lowEnergy + highEnergy) / totalEnergy).toFloat()
        return ((mediaFraction - SPEECH_MEDIA_FLOOR) / (MUSIC_MEDIA_CEILING - SPEECH_MEDIA_FLOOR))
            .coerceIn(0f, 1f)
    }

    fun smoothStep(
        currentBlend: Float,
        targetBlend: Float,
        elapsedMs: Long,
        tauMs: Float = DEFAULT_SMOOTHING_TAU_MS
    ): Float {
        val safeCurrent = currentBlend.coerceIn(0f, 1f)
        val safeTarget = targetBlend.coerceIn(0f, 1f)
        val dt = elapsedMs.coerceIn(0L, 2_000L).toDouble()
        if (dt <= 0.0 || tauMs <= 0f) return safeCurrent
        val alpha = (1.0 - exp(-dt / tauMs.toDouble())).toFloat().coerceIn(0f, 1f)
        return (safeCurrent + (safeTarget - safeCurrent) * alpha).coerceIn(0f, 1f)
    }
}

/**
 * Low-priority background audio scene analyzer for `AI Adaptive` mode powered by Google's offline
 * quantized **YAMNet** LiteRT model (`yamnet.tflite`, 16 kHz mono float, 521 AudioSet classes)
 * with graceful spectral/adaptive fallback when DRM or permissions block live capture.
 *
 * Key safeguards:
 * - Never requests nagging runtime permissions during playback.
 * - Runs inference strictly on a dedicated low-priority background coroutine (never UI or audio thread).
 * - Samples short waveform snapshots every `20 ms` only while YAMNet is available, joining only
 *   their non-overlapping, time-adjacent PCM. Gaps reset the YAMNet window and leave the safe FFT
 *   scene fallback active. Without the model, capture remains throttled at `160 ms` for FFT only.
 * - Runs YAMNet inference on complete ~1-second windows, throttled every `1.75 s` (`1.5-2.0 s`).
 * - Applies EMA (`alpha = 0.35`) + `3.5 s` hysteresis hold via [YamnetSceneSmoother] to prevent flapping.
 * - Automatically pauses inference when audio stops/idles, another mode is active, or screen is off with no playback.
 */
class AiAdaptiveSpectrumAnalyzer(
    context: Context,
    private val onSceneChanged: (AiAudioScene) -> Unit
) {
    private val appContext = context.applicationContext
    private val powerManager: PowerManager? by lazy {
        appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }
    private val yamnetRunner = YamnetTfliteRunner(appContext)
    private val sceneSmoother = YamnetSceneSmoother(
        initialScene = AuraDspTuning.DEFAULT_AI_SCENE,
        emaAlpha = YamnetSceneSmoother.DEFAULT_EMA_ALPHA,
        minHoldMs = YamnetSceneSmoother.DEFAULT_MIN_HOLD_MS
    )

    private val analyzerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()

    private var pollJob: Job? = null
    private var visualizer: Visualizer? = null
    private var attachedSessionId: Int = -1
    private var fallbackLogged: Boolean = false
    private var lastEmittedScene: AiAudioScene = AuraDspTuning.DEFAULT_AI_SCENE

    @Volatile
    private var playbackActive: Boolean = false

    fun setPlaybackActive(active: Boolean) {
        playbackActive = active
    }

    fun startIfEligible(preferredSessionId: Int?) {
        synchronized(lock) {
            if (!hasRecordAudioPermission()) {
                releaseVisualizerLocked()
                logFallbackOnce("RECORD_AUDIO not granted — using calibrated AI Adaptive music profile")
                return
            }
            val targetSession = preferredSessionId?.takeIf { it > 0 } ?: 0
            if (pollJob?.isActive == true && visualizer != null && attachedSessionId == targetSession) {
                return
            }
            stopLocked()

            val created = createVisualizerSafely(targetSession)
                ?: if (targetSession != 0) createVisualizerSafely(0) else null

            if (created == null) {
                logFallbackOnce("Audio capture restricted by OS/DRM — using calibrated AI Adaptive music profile")
                return
            }

            val (viz, actualSession, captureSize, sampleRateHz) = created
            visualizer = viz
            attachedSessionId = actualSession
            fallbackLogged = false

            AuraDiagnosticsLog.ok(
                "AI",
                "AI Adaptive YAMNet background analyzer active (session=$actualSession, sr=${sampleRateHz}Hz)"
            )

            pollJob = analyzerScope.launch {
                try {
                    Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                } catch (_: Throwable) {
                    // Ignore thread priority restriction
                }

                val waveformBuffer = ByteArray(captureSize)
                val fftBuffer = ByteArray(captureSize)
                val waveformWindow = YamnetWaveformWindowAssembler()
                var lastInferenceMs = 0L
                var modelAvailabilityChecked = false
                var modelAvailable = false

                while (isActive) {
                    // Battery guard: pause capture & inference when audio is idle or screen is off with no playback
                    val isScreenInteractive = try {
                        powerManager?.isInteractive != false
                    } catch (_: Exception) {
                        true
                    }
                    if (!playbackActive || (!isScreenInteractive && !playbackActive)) {
                        waveformWindow.reset()
                        delay(IDLE_SLEEP_MS)
                        continue
                    }

                    delay(if (modelAvailable) YAMNET_CAPTURE_POLL_INTERVAL_MS else FFT_CAPTURE_POLL_INTERVAL_MS)
                    val activeViz = synchronized(lock) { visualizer } ?: break

                    if (modelAvailable) {
                        val waveStatus = try {
                            activeViz.getWaveForm(waveformBuffer)
                        } catch (_: RuntimeException) {
                            Visualizer.ERROR
                        }
                        if (waveStatus == Visualizer.SUCCESS) {
                            val resampled = YamnetSceneMapper.resampleUnsigned8BitPcmTo16kHz(
                                waveformBytes = waveformBuffer,
                                sourceSampleRateHz = sampleRateHz
                            )
                            val frameDurationNs =
                                (waveformBuffer.size.toDouble() * 1_000_000_000.0 / sampleRateHz).toLong()
                            waveformWindow.appendFrame(
                                frame = resampled,
                                frameDurationNs = frameDurationNs,
                                timestampNs = SystemClock.elapsedRealtimeNanos()
                            )
                        } else {
                            waveformWindow.reset()
                        }
                    } else {
                        waveformWindow.reset()
                    }

                    val nowMs = SystemClock.elapsedRealtime()
                    if (nowMs - lastInferenceMs < INFERENCE_INTERVAL_MS) {
                        continue
                    }
                    lastInferenceMs = nowMs

                    // 1. Primary path: Offline Google YAMNet LiteRT inference on ~1s 16 kHz rolling window
                    var probs: SceneProbabilities? = null
                    if (!modelAvailabilityChecked) {
                        modelAvailable = yamnetRunner.isModelAvailable()
                        modelAvailabilityChecked = true
                    }
                    val orderedWindow = if (modelAvailable) waveformWindow.windowOrNull() else null
                    if (orderedWindow != null) {
                        if (hasAudibleRms(orderedWindow)) {
                            val scores521 = yamnetRunner.classify(orderedWindow)
                            if (scores521 != null) {
                                probs = YamnetSceneMapper.mapScoresToSceneProbabilities(scores521)
                            }
                        }
                    }

                    // 2. Graceful fallback: Safe FFT spectral scene heuristic when YAMNet model is absent/DRM-zeroed
                    if (probs == null) {
                        val fftStatus = try {
                            activeViz.getFft(fftBuffer)
                        } catch (_: RuntimeException) {
                            Visualizer.ERROR
                        }
                        if (fftStatus == Visualizer.SUCCESS) {
                            probs = YamnetSceneMapper.classifySpectrumToSceneProbabilities(
                                fftBytes = fftBuffer,
                                sampleRateHz = sampleRateHz
                            )
                        }
                    }

                    if (probs == null) continue

                    val nextScene = sceneSmoother.update(probs, nowMs)
                    if (nextScene != lastEmittedScene) {
                        lastEmittedScene = nextScene
                        AuraDiagnosticsLog.info(
                            "AI",
                            "AI Adaptive scene -> ${nextScene.displayName}"
                        )
                        onSceneChanged(nextScene)
                    }
                }
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            stopLocked()
        }
    }

    fun destroy() {
        stop()
        yamnetRunner.close()
        analyzerScope.cancel()
    }

    private fun stopLocked() {
        pollJob?.cancel()
        pollJob = null
        releaseVisualizerLocked()
    }

    private fun logFallbackOnce(message: String) {
        if (!fallbackLogged) {
            fallbackLogged = true
            AuraDiagnosticsLog.info("AI", message)
        }
    }

    private fun releaseVisualizerLocked() {
        val viz = visualizer
        visualizer = null
        attachedSessionId = -1
        if (viz != null) {
            try {
                viz.enabled = false
            } catch (_: Exception) {
                // Ignore
            }
            try {
                viz.release()
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    private fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun createVisualizerSafely(sessionId: Int): VisualizerBundle? {
        var viz: Visualizer? = null
        return try {
            viz = Visualizer(sessionId)
            val range = Visualizer.getCaptureSizeRange()
            val desired = 1024.coerceIn(range.getOrElse(0) { 128 }, range.getOrElse(1) { 1024 })
            viz.captureSize = desired
            viz.scalingMode = Visualizer.SCALING_MODE_NORMALIZED
            val sampleRateHz = (viz.samplingRate / 1000).coerceIn(16_000, 96_000)
            viz.enabled = true
            VisualizerBundle(viz, sessionId, desired, sampleRateHz)
        } catch (_: SecurityException) {
            safeRelease(viz)
            null
        } catch (_: UnsupportedOperationException) {
            safeRelease(viz)
            null
        } catch (_: RuntimeException) {
            safeRelease(viz)
            null
        }
    }

    private fun safeRelease(viz: Visualizer?) {
        if (viz == null) return
        try {
            viz.enabled = false
        } catch (_: Exception) {
            // Ignore
        }
        try {
            viz.release()
        } catch (_: Exception) {
            // Ignore
        }
    }

    private fun hasAudibleRms(samples: FloatArray): Boolean {
        var sumSq = 0.0
        val step = 4
        var count = 0
        var i = 0
        while (i < samples.size) {
            val s = samples[i].toDouble()
            sumSq += s * s
            count++
            i += step
        }
        if (count == 0) return false
        return (sumSq / count) >= SILENCE_RMS_SQ_THRESHOLD
    }

    private data class VisualizerBundle(
        val visualizer: Visualizer,
        val sessionId: Int,
        val captureSize: Int,
        val sampleRateHz: Int
    )

    companion object {
        private const val YAMNET_CAPTURE_POLL_INTERVAL_MS = 20L
        private const val FFT_CAPTURE_POLL_INTERVAL_MS = 160L
        private const val INFERENCE_INTERVAL_MS = 1_750L // Throttled 1.5-2.0s rolling window inference
        private const val IDLE_SLEEP_MS = 650L
        private const val SILENCE_RMS_SQ_THRESHOLD = 0.00012
    }
}
