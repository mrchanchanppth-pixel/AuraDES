package com.aurades.app.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.aurades.app.data.MicBoostMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Low-latency in-app Sidetone & Microphone Boost engine (`AudioRecord` -> [MicrophoneDspProcessor]
 * -> `AudioTrack`) with Android [NoiseSuppressor] & [AcousticEchoCanceler] and strict Bluetooth
 * A2DP restoration so stereo music playback is never degraded after Sidetone ends.
 */
class MicrophoneBoostEngine(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val processor = MicrophoneDspProcessor(MicrophoneDspProcessor.DEFAULT_SAMPLE_RATE)

    private val lock = Any()
    private val isRunning = AtomicBoolean(false)
    private val activeSessionToken = AtomicLong(0L)

    private var loopJob: Job? = null

    @Volatile
    private var activeRecord: AudioRecord? = null

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var noiseSuppressor: NoiseSuppressor? = null

    @Volatile
    private var echoCanceler: AcousticEchoCanceler? = null

    private val reattachMusicDspRunnable = Runnable {
        AuraAudioEngine.getInstance().reattachAllSessions()
    }

    fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isActive(): Boolean = isRunning.get()

    fun updateConfig(mode: MicBoostMode, gainPercent: Int) {
        processor.setMode(mode)
        processor.setGainPercent(gainPercent)
        synchronized(lock) {
            try {
                noiseSuppressor?.enabled = mode != MicBoostMode.NORMAL
            } catch (_: Exception) {
                // Ignore OEM audiofx error
            }
        }
    }

    /**
     * Starts live low-latency voice monitoring when RECORD_AUDIO is granted.
     * Returns true if capture started cleanly, false if permission missing or hardware unavailable.
     */
    @SuppressLint("MissingPermission")
    fun start(mode: MicBoostMode, gainPercent: Int): Boolean {
        if (!hasRecordAudioPermission()) return false

        stopAndRestoreBluetoothA2dp(reattachMusicDsp = false)
        mainHandler.removeCallbacks(reattachMusicDspRunnable)

        processor.resetState()
        processor.setMode(mode)
        processor.setGainPercent(gainPercent)

        val sampleRate = MicrophoneDspProcessor.DEFAULT_SAMPLE_RATE
        val minRecBytes = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val minPlayBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minRecBytes <= 0 || minPlayBytes <= 0) return false

        val recBufferBytes = maxOf(minRecBytes * 2, CHUNK_SAMPLES * 2 * 2)
        val playBufferBytes = maxOf(minPlayBytes * 2, CHUNK_SAMPLES * 2 * 2)

        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                recBufferBytes
            )
        } catch (_: Exception) {
            null
        }

        if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
            try {
                record?.release()
            } catch (_: Exception) {
                // Ignore
            }
            restoreBluetoothA2dpRoute(reattachMusicDsp = true)
            return false
        }

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(playBufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
        } catch (_: Exception) {
            null
        }

        if (track == null || track.state != AudioTrack.STATE_INITIALIZED) {
            try {
                track?.release()
            } catch (_: Exception) {
                // Ignore
            }
            try {
                record.release()
            } catch (_: Exception) {
                // Ignore
            }
            restoreBluetoothA2dpRoute(reattachMusicDsp = true)
            return false
        }

        val ns = try {
            if (NoiseSuppressor.isAvailable()) {
                NoiseSuppressor.create(record.audioSessionId)?.apply {
                    enabled = mode != MicBoostMode.NORMAL
                }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }

        val aec = try {
            if (AcousticEchoCanceler.isAvailable()) {
                AcousticEchoCanceler.create(record.audioSessionId)?.apply {
                    enabled = true
                }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }

        val sessionToken = activeSessionToken.incrementAndGet()
        synchronized(lock) {
            activeRecord = record
            activeTrack = track
            noiseSuppressor = ns
            echoCanceler = aec
            isRunning.set(true)
        }

        loopJob = engineScope.launch {
            val pcmBuffer = ShortArray(CHUNK_SAMPLES)
            try {
                record.startRecording()
                track.play()
                while (isActive && isRunning.get() && activeSessionToken.get() == sessionToken) {
                    val read = record.read(pcmBuffer, 0, pcmBuffer.size)
                    if (read <= 0) {
                        if (read == AudioRecord.ERROR_INVALID_OPERATION || read == AudioRecord.ERROR_BAD_VALUE) {
                            break
                        }
                        continue
                    }
                    processor.processInPlace(pcmBuffer, read)
                    val wrote = track.write(pcmBuffer, 0, read, AudioTrack.WRITE_BLOCKING)
                    if (wrote < 0) break
                }
            } catch (_: Exception) {
                // Exit cleanly if stopped/released concurrently
            } finally {
                if (activeSessionToken.get() == sessionToken && isRunning.getAndSet(false)) {
                    releaseHardwareResourcesLocked()
                    restoreBluetoothA2dpRoute(reattachMusicDsp = true)
                }
            }
        }
        return true
    }

    /**
     * CRITICAL BLUETOOTH PROTECTION: Immediately tears down AudioRecord, AudioTrack,
     * NoiseSuppressor, AcousticEchoCanceler, clears Android communication/SCO routing, and
     * restores high-quality AAC Stereo A2DP + AirPods Pro 3 DSP.
     *
     * Guarded so calling stop when Sidetone was never active does not disrupt ongoing phone/VoIP calls.
     */
    fun stopAndRestoreBluetoothA2dp(reattachMusicDsp: Boolean = true) {
        activeSessionToken.incrementAndGet()
        val wasRunning = isRunning.getAndSet(false)
        loopJob?.cancel()
        loopJob = null
        val hadHandles = releaseHardwareResourcesLocked()
        if (!reattachMusicDsp) {
            mainHandler.removeCallbacks(reattachMusicDspRunnable)
        }
        if (wasRunning || hadHandles) {
            restoreBluetoothA2dpRoute(reattachMusicDsp = reattachMusicDsp)
        }
    }

    /**
     * Releases all audio handles, cancels pending handler callbacks, and tears down engine coroutines.
     */
    fun destroy() {
        stopAndRestoreBluetoothA2dp(reattachMusicDsp = false)
        mainHandler.removeCallbacksAndMessages(null)
        engineScope.cancel()
    }

    private fun releaseHardwareResourcesLocked(): Boolean {
        val (rec, trk, ns, aec) = synchronized(lock) {
            val quad = HardwareHandles(activeRecord, activeTrack, noiseSuppressor, echoCanceler)
            activeRecord = null
            activeTrack = null
            noiseSuppressor = null
            echoCanceler = null
            quad
        }
        val hadAny = rec != null || trk != null || ns != null || aec != null

        ns?.let {
            try {
                it.enabled = false
            } catch (_: Exception) {
                // Ignore
            }
            try {
                it.release()
            } catch (_: Exception) {
                // Ignore
            }
        }

        aec?.let {
            try {
                it.enabled = false
            } catch (_: Exception) {
                // Ignore
            }
            try {
                it.release()
            } catch (_: Exception) {
                // Ignore
            }
        }

        rec?.let {
            try {
                if (it.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    it.stop()
                }
            } catch (_: IllegalStateException) {
                // Ignore
            }
            try {
                it.release()
            } catch (_: Exception) {
                // Ignore
            }
        }

        trk?.let {
            try {
                if (it.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    it.pause()
                }
            } catch (_: IllegalStateException) {
                // Ignore
            }
            try {
                it.flush()
            } catch (_: IllegalStateException) {
                // Ignore
            }
            try {
                it.stop()
            } catch (_: IllegalStateException) {
                // Ignore
            }
            try {
                it.release()
            } catch (_: Exception) {
                // Ignore
            }
        }
        return hadAny
    }

    private fun restoreBluetoothA2dpRoute(reattachMusicDsp: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                audioManager.clearCommunicationDevice()
            } catch (_: Exception) {
                // Ignore on OEMs without active comm device
            }
        }
        @Suppress("DEPRECATION")
        try {
            audioManager.stopBluetoothSco()
            audioManager.isBluetoothScoOn = false
        } catch (_: Exception) {
            // Ignore
        }
        try {
            if (audioManager.mode != AudioManager.MODE_NORMAL) {
                audioManager.mode = AudioManager.MODE_NORMAL
            }
        } catch (_: Exception) {
            // Ignore
        }

        if (reattachMusicDsp) {
            mainHandler.removeCallbacks(reattachMusicDspRunnable)
            mainHandler.postDelayed(reattachMusicDspRunnable, A2DP_RESTORE_REATTACH_DELAY_MS)
        }
    }

    private data class HardwareHandles(
        val record: AudioRecord?,
        val track: AudioTrack?,
        val ns: NoiseSuppressor?,
        val aec: AcousticEchoCanceler?
    )

    companion object {
        // 20 ms chunks at 16 kHz = 320 samples for ultra-low sidetone latency
        private const val CHUNK_SAMPLES = 320
        private const val A2DP_RESTORE_REATTACH_DELAY_MS = 250L
    }
}
