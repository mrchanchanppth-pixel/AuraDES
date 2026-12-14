package com.aurades.app.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.aurades.app.data.UtilityHelpers
import com.aurades.app.service.SleepTimerStateHolder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Real Android AudioManager volume ceiling enforcer for STREAM_MUSIC.
 *
 * Monitors volume changes via both VOLUME_CHANGED_ACTION BroadcastReceiver and a
 * Settings.System ContentObserver, plus AudioDeviceCallback when Bluetooth audio connects,
 * clamping STREAM_MUSIC silently (flags = 0) whenever it exceeds the user's cap.
 */
class SafeVolumeController private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val isClamping = AtomicBoolean(false)

    @Volatile
    private var enabled: Boolean = false

    @Volatile
    private var limitPercent: Int = 85

    @Volatile
    private var isMonitoringRegistered: Boolean = false

    private val absoluteVolumeRecheck = Runnable {
        enforceIfNeeded(bypassRoutingCheck = false)
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_VOLUME_CHANGED) return
            val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
            if (streamType == AudioManager.STREAM_MUSIC || streamType == -1) {
                enforceWithAbsoluteVolumeRetry()
            }
        }
    }

    private val volumeContentObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            super.onChange(selfChange)
            enforceWithAbsoluteVolumeRetry()
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (addedDevices.isNullOrEmpty()) return
            if (addedDevices.any { isBluetoothOutputDevice(it) }) {
                enforceWithAbsoluteVolumeRetry()
            }
        }
    }

    @Synchronized
    fun updateConfig(
        enabled: Boolean,
        limitPercent: Int,
        applyImmediately: Boolean
    ) {
        this.enabled = enabled
        this.limitPercent = UtilityHelpers.clampSafeVolume(limitPercent)

        if (enabled) {
            registerMonitoring()
            enforceIfNeeded(bypassRoutingCheck = applyImmediately)
        } else {
            unregisterMonitoring()
        }
    }

    /**
     * Checks strictly non-deprecated AudioManager output devices for Bluetooth A2DP or BLE Headset.
     */
    fun isBluetoothAudioRouted(): Boolean {
        val outputs = try {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        } catch (_: Exception) {
            emptyArray()
        }
        return outputs.any { isBluetoothOutputDevice(it) }
    }

    /**
     * Live status snapshot for Audio Engine Diagnostics Card #5.
     */
    fun getDiagnosticsStatus(): SafeVolumeDiagnostic {
        return try {
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val minVol = audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC)
            val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            val limitIdx = UtilityHelpers.calculateMaxAllowedVolumeIndex(
                maxVolume = maxVol,
                limitPercent = limitPercent,
                minVolume = minVol
            )
            SafeVolumeDiagnostic(
                enabled = enabled,
                bluetoothRouted = isBluetoothAudioRouted(),
                currentStep = currentVol,
                maxStep = maxVol,
                limitIndex = limitIdx,
                limitPercent = limitPercent
            )
        } catch (_: Exception) {
            SafeVolumeDiagnostic(
                enabled = enabled,
                bluetoothRouted = isBluetoothAudioRouted(),
                limitPercent = limitPercent
            )
        }
    }

    /**
     * Enforces the volume cap immediately and schedules a short follow-up check (80 ms) so
     * Android 15 Bluetooth Absolute Volume / earbud touch-control steps never slip above the ceiling.
     */
    fun enforceWithAbsoluteVolumeRetry() {
        enforceIfNeeded(bypassRoutingCheck = false)
        mainHandler.removeCallbacks(absoluteVolumeRecheck)
        mainHandler.postDelayed(absoluteVolumeRecheck, ABSOLUTE_VOLUME_RECHECK_MS)
    }

    fun enforceIfNeeded(bypassRoutingCheck: Boolean = false): Boolean {
        if (!enabled) return false
        if (!bypassRoutingCheck && !isBluetoothAudioRouted() && !SleepTimerStateHolder.isServiceRunning()) {
            return false
        }
        if (!isClamping.compareAndSet(false, true)) return false

        return try {
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val minVolume = audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC)
            val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            val clampedIndex = UtilityHelpers.computeClampedVolume(
                currentVolume = currentVolume,
                maxVolume = maxVolume,
                limitPercent = limitPercent,
                minVolume = minVolume
            )
            if (clampedIndex != null) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, clampedIndex, 0)
                true
            } else {
                false
            }
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        } finally {
            isClamping.set(false)
        }
    }

    @Synchronized
    private fun registerMonitoring() {
        if (isMonitoringRegistered) return
        try {
            ContextCompat.registerReceiver(
                appContext,
                volumeReceiver,
                IntentFilter(ACTION_VOLUME_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (_: Exception) {
            // ContentObserver below remains active as fallback
        }

        try {
            appContext.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                volumeContentObserver
            )
        } catch (_: Exception) {
            // Ignore on restricted profiles
        }

        try {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        } catch (_: Exception) {
            // Ignore if unavailable
        }

        isMonitoringRegistered = true
    }

    @Synchronized
    private fun unregisterMonitoring() {
        mainHandler.removeCallbacks(absoluteVolumeRecheck)
        if (!isMonitoringRegistered) return
        try {
            appContext.unregisterReceiver(volumeReceiver)
        } catch (_: IllegalArgumentException) {
            // Already unregistered
        }
        try {
            appContext.contentResolver.unregisterContentObserver(volumeContentObserver)
        } catch (_: Exception) {
            // Already unregistered
        }
        try {
            audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        } catch (_: Exception) {
            // Already unregistered
        }
        isMonitoringRegistered = false
    }

    private fun isBluetoothOutputDevice(device: AudioDeviceInfo): Boolean {
        return device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                device.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
    }

    companion object {
        const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        private const val ABSOLUTE_VOLUME_RECHECK_MS = 80L

        @Volatile
        private var instance: SafeVolumeController? = null

        fun getInstance(context: Context): SafeVolumeController {
            return instance ?: synchronized(this) {
                instance ?: SafeVolumeController(context.applicationContext).also { instance = it }
            }
        }
    }
}
