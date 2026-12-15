package com.aurades.app.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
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
 * Pure, unit-testable FFT spectral energy classifier & exponential smoother for AI Adaptive mode.
 *
 * Maps live FFT energy ratios into a normalized `musicBlend` in `[0.0f..1.0f]`:
 * - `0.0f`: Speech / Gaming Focus (mid-range 300-4000 Hz vocal & footstep energy dominates)
 * - `1.0f`: Music / Media Richness (sub-bass 20-250 Hz & treble 4-16 kHz energy active)
 */
object AiSpectrumClassifier {

    const val DEFAULT_SMOOTHING_TAU_MS = 400f
    const val SILENCE_ENERGY_FLOOR = 18.0
    private const val SPEECH_MEDIA_FLOOR = 0.22f
    private const val MUSIC_MEDIA_CEILING = 0.58f

    /**
     * Classifies an Android [Visualizer] FFT byte array (`[DC, Nyquist, Re1, Im1, Re2, Im2, ...]`)
     * into a target `musicBlend` (`0.0f` = Speech/Gaming, `1.0f` = Music/Media), or returns `null`
     * when the audio frame is near silence so pauses never cause pumping or jitter.
     */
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

    /**
     * Exponentially damps [currentBlend] toward [targetBlend] over [elapsedMs] with time constant
     * [tauMs] (~300-500 ms settling) so real-time AI Adaptive EQ updates stay silky and pump-free.
     */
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
 * Lightweight, zero-crash real-time audio spectrum analyzer backed by Android's [Visualizer].
 *
 * Strictly guarded for Android 15:
 * - Only runs while earbuds are connected, AI Adaptive mode is active, and `RECORD_AUDIO` is granted.
 * - Gracefully falls back to [AuraDspTuning.DEFAULT_AI_ADAPTIVE_BLEND] if restricted by OEM/OS.
 * - Guarantees deterministic `Visualizer.release()` on stop, mode switch, disconnect, or destroy.
 */
class AiAdaptiveSpectrumAnalyzer(
    context: Context,
    private val onBlendUpdated: (Float) -> Unit
) {
    private val appContext = context.applicationContext
    private val analyzerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()

    private var pollJob: Job? = null
    private var visualizer: Visualizer? = null
    private var attachedSessionId: Int = -1
    private var fallbackLogged: Boolean = false

    @Volatile
    private var smoothedBlend: Float = AuraDspTuning.DEFAULT_AI_ADAPTIVE_BLEND

    fun startIfEligible(preferredSessionId: Int?) {
        synchronized(lock) {
            if (!hasRecordAudioPermission()) {
                releaseVisualizerLocked()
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
                if (!fallbackLogged) {
                    fallbackLogged = true
                    AuraDiagnosticsLog.info(
                        "AI",
                        "Visualizer restricted on device — using calibrated AI Adaptive curve"
                    )
                }
                smoothedBlend = AuraDspTuning.DEFAULT_AI_ADAPTIVE_BLEND
                onBlendUpdated(smoothedBlend)
                return
            }

            val (viz, actualSession, captureSize, sampleRateHz) = created
            visualizer = viz
            attachedSessionId = actualSession
            fallbackLogged = false

            AuraDiagnosticsLog.ok(
                "AI",
                "AI Adaptive live spectrum analyzer active (session=$actualSession, fft=$captureSize)"
            )

            pollJob = analyzerScope.launch {
                val fftBuffer = ByteArray(captureSize)
                var lastTickMs = SystemClock.elapsedRealtime()
                while (isActive) {
                    delay(POLL_INTERVAL_MS)
                    val activeViz = synchronized(lock) { visualizer } ?: break
                    val status = try {
                        activeViz.getFft(fftBuffer)
                    } catch (_: RuntimeException) {
                        Visualizer.ERROR
                    }
                    if (status != Visualizer.SUCCESS) continue

                    val nowMs = SystemClock.elapsedRealtime()
                    val elapsedMs = (nowMs - lastTickMs).coerceAtLeast(1L)
                    lastTickMs = nowMs

                    val targetBlend = AiSpectrumClassifier.classifyFftToMusicBlend(
                        fftBytes = fftBuffer,
                        sampleRateHz = sampleRateHz
                    ) ?: continue

                    val nextBlend = AiSpectrumClassifier.smoothStep(
                        currentBlend = smoothedBlend,
                        targetBlend = targetBlend,
                        elapsedMs = elapsedMs,
                        tauMs = AiSpectrumClassifier.DEFAULT_SMOOTHING_TAU_MS
                    )
                    smoothedBlend = nextBlend
                    onBlendUpdated(nextBlend)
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
        analyzerScope.cancel()
    }

    private fun stopLocked() {
        pollJob?.cancel()
        pollJob = null
        releaseVisualizerLocked()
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
            val desired = 256.coerceIn(range.getOrElse(0) { 128 }, range.getOrElse(1) { 1024 })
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

    private data class VisualizerBundle(
        val visualizer: Visualizer,
        val sessionId: Int,
        val captureSize: Int,
        val sampleRateHz: Int
    )

    companion object {
        private const val POLL_INTERVAL_MS = 120L
    }
}
