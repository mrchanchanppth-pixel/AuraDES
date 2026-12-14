package com.aurades.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.aurades.app.data.UtilityHelpers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure PCM synthesizer for the 165 Hz Speaker Cleaner acoustic pulse (15 seconds, 44.1 kHz,
 * 16-bit mono PCM) with smooth 50 ms raised-cosine fade-in and fade-out to prevent clicks/pops.
 */
object SpeakerCleanerPcmGenerator {
    const val SAMPLE_RATE = 44_100
    const val FREQUENCY_HZ = 165.0
    const val DURATION_SECONDS = UtilityHelpers.SPEAKER_CLEAN_DURATION_SEC
    const val FADE_MS = 50
    const val TOTAL_SAMPLES = SAMPLE_RATE * DURATION_SECONDS
    const val FADE_SAMPLES = (SAMPLE_RATE * FADE_MS) / 1000

    private const val TWO_PI = 2.0 * PI
    private val PEAK_AMPLITUDE = Short.MAX_VALUE * 0.90

    fun envelopeAt(sampleIndex: Int): Double {
        if (sampleIndex < 0 || sampleIndex >= TOTAL_SAMPLES) return 0.0
        return when {
            sampleIndex < FADE_SAMPLES -> {
                0.5 * (1.0 - cos(PI * sampleIndex / FADE_SAMPLES.toDouble()))
            }

            sampleIndex >= TOTAL_SAMPLES - FADE_SAMPLES -> {
                val remaining = (TOTAL_SAMPLES - 1) - sampleIndex
                0.5 * (1.0 - cos(PI * remaining / FADE_SAMPLES.toDouble()))
            }

            else -> 1.0
        }
    }

    /**
     * Fills [buffer] starting at global [startSampleIndex] up to [sampleCount] samples.
     * Returns the number of PCM samples written.
     */
    fun fillChunk(buffer: ShortArray, startSampleIndex: Int, sampleCount: Int): Int {
        val available = (TOTAL_SAMPLES - startSampleIndex).coerceAtLeast(0)
        val count = minOf(sampleCount, buffer.size, available)
        for (i in 0 until count) {
            val idx = startSampleIndex + i
            val sample = sin(TWO_PI * FREQUENCY_HZ * idx / SAMPLE_RATE) *
                PEAK_AMPLITUDE *
                envelopeAt(idx)
            buffer[i] = sample.roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return count
    }
}

/**
 * Real Android AudioTrack driver for the 15-second 165 Hz Speaker Cleaner tone.
 * Streams PCM chunks on Dispatchers.IO and supports instant stop/release on user cancel or exit.
 */
class SpeakerCleanerEngine {

    private val trackLock = Any()
    private val isRunning = AtomicBoolean(false)
    private val activeSessionToken = AtomicLong(0L)

    @Volatile
    private var activeTrack: AudioTrack? = null

    suspend fun runCleaningCycle(
        onSecondsRemaining: (Int) -> Unit,
        onCompleted: () -> Unit
    ) {
        stop()
        val sessionToken = activeSessionToken.incrementAndGet()
        isRunning.set(true)

        var completedNaturally = false
        try {
            withContext(Dispatchers.IO) {
                val track = createAudioTrack() ?: return@withContext
                synchronized(trackLock) {
                    if (!isRunning.get() || activeSessionToken.get() != sessionToken) {
                        releaseTrackSafely(track)
                        return@withContext
                    }
                    activeTrack = track
                }

                try {
                    track.play()
                    val chunkBuffer = ShortArray(CHUNK_SAMPLES)
                    var writtenSamples = 0
                    var lastReportedSeconds = SpeakerCleanerPcmGenerator.DURATION_SECONDS
                    onSecondsRemaining(lastReportedSeconds)

                    while (
                        currentCoroutineContext().isActive &&
                        isRunning.get() &&
                        activeSessionToken.get() == sessionToken &&
                        writtenSamples < SpeakerCleanerPcmGenerator.TOTAL_SAMPLES
                    ) {
                        val count = SpeakerCleanerPcmGenerator.fillChunk(
                            buffer = chunkBuffer,
                            startSampleIndex = writtenSamples,
                            sampleCount = CHUNK_SAMPLES
                        )
                        if (count <= 0) break

                        val wrote = track.write(chunkBuffer, 0, count, AudioTrack.WRITE_BLOCKING)
                        if (wrote < 0) break

                        writtenSamples += count

                        val remainingSamples = (SpeakerCleanerPcmGenerator.TOTAL_SAMPLES - writtenSamples)
                            .coerceAtLeast(0)
                        val remainingSeconds = ceil(
                            remainingSamples.toDouble() / SpeakerCleanerPcmGenerator.SAMPLE_RATE
                        ).toInt().coerceIn(0, SpeakerCleanerPcmGenerator.DURATION_SECONDS)

                        if (remainingSeconds in 1 until lastReportedSeconds) {
                            lastReportedSeconds = remainingSeconds
                            onSecondsRemaining(remainingSeconds)
                        }
                    }

                    if (
                        currentCoroutineContext().isActive &&
                        isRunning.get() &&
                        activeSessionToken.get() == sessionToken &&
                        writtenSamples >= SpeakerCleanerPcmGenerator.TOTAL_SAMPLES
                    ) {
                        // Allow the final buffered samples (including the 50 ms fade-out) to drain cleanly
                        var waitedMs = 0L
                        while (
                            currentCoroutineContext().isActive &&
                            isRunning.get() &&
                            activeSessionToken.get() == sessionToken &&
                            waitedMs < DRAIN_TIMEOUT_MS
                        ) {
                            val head = try {
                                track.playbackHeadPosition
                            } catch (_: IllegalStateException) {
                                SpeakerCleanerPcmGenerator.TOTAL_SAMPLES
                            }
                            if (head >= SpeakerCleanerPcmGenerator.TOTAL_SAMPLES) break
                            delay(25L)
                            waitedMs += 25L
                        }
                        if (currentCoroutineContext().isActive &&
                            isRunning.get() &&
                            activeSessionToken.get() == sessionToken
                        ) {
                            completedNaturally = true
                        }
                    }
                } finally {
                    if (activeSessionToken.get() == sessionToken) {
                        releaseActiveTrack()
                    }
                }
            }
        } catch (ce: CancellationException) {
            if (activeSessionToken.get() == sessionToken) {
                releaseActiveTrack()
            }
            throw ce
        } finally {
            if (activeSessionToken.get() == sessionToken) {
                isRunning.set(false)
                releaseActiveTrack()
            }
        }

        if (completedNaturally) {
            onCompleted()
        }
    }

    fun stop() {
        activeSessionToken.incrementAndGet()
        isRunning.set(false)
        releaseActiveTrack()
    }

    private fun createAudioTrack(): AudioTrack? {
        return try {
            val minBufferBytes = AudioTrack.getMinBufferSize(
                SpeakerCleanerPcmGenerator.SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(CHUNK_SAMPLES * 2)

            val bufferSizeBytes = maxOf(minBufferBytes * 2, CHUNK_SAMPLES * 2 * 2)

            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SpeakerCleanerPcmGenerator.SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSizeBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Exception) {
            null
        }
    }

    private fun releaseActiveTrack() {
        val toRelease = synchronized(trackLock) {
            val current = activeTrack
            activeTrack = null
            current
        }
        if (toRelease != null) {
            releaseTrackSafely(toRelease)
        }
    }

    private fun releaseTrackSafely(track: AudioTrack) {
        try {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.pause()
            }
        } catch (_: IllegalStateException) {
            // Track may already be uninitialized or stopped
        }
        try {
            track.flush()
        } catch (_: IllegalStateException) {
            // Ignore
        }
        try {
            track.stop()
        } catch (_: IllegalStateException) {
            // Ignore
        }
        try {
            track.release()
        } catch (_: Exception) {
            // Ignore
        }
    }

    companion object {
        // 100 ms per chunk for responsive stop/cancel and low memory footprint
        private const val CHUNK_SAMPLES = SpeakerCleanerPcmGenerator.SAMPLE_RATE / 10
        private const val DRAIN_TIMEOUT_MS = 450L
    }
}
