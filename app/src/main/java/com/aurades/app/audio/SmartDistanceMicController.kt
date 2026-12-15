package com.aurades.app.audio

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.aurades.app.bluetooth.BluetoothDeviceMonitor
import com.aurades.app.data.ActiveVoiceInputRoute
import com.aurades.app.data.SmartDistanceMicHysteresis
import com.aurades.app.data.SmartDistanceMicStatus
import com.aurades.app.data.SmartMicRoutingMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Smart Distance Auto-Switch Microphone controller for crystal-clear Discord, Messenger, Telegram,
 * and gaming voice calls on Android 12-15.
 *
 * - Near Phone (`RSSI >= -65 dBm`, ~< 1.5 m) or `Phone Mic` mode: keeps call/media audio playing on
 *   Monster Aura fit D02 while dropping Bluetooth SCO so Android routes voice input to the phone's
 *   high-bandwidth bottom microphone.
 * - Away From Phone (`RSSI <= -70 dBm`, confirmed for 1.5 s) or `Earbud Mic` mode: during active
 *   voice calls (`MODE_IN_COMMUNICATION` / `MODE_IN_CALL`), seamlessly routes communication input
 *   to the Bluetooth earbud mic (`setCommunicationDevice` / `startBluetoothSco`).
 * - Strictly protects A2DP stereo music quality during normal `MODE_NORMAL` playback.
 */
class SmartDistanceMicController private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private val hysteresis = SmartDistanceMicHysteresis()

    private val _status = MutableStateFlow(hysteresis.snapshot())
    val status: StateFlow<SmartDistanceMicStatus> = _status.asStateFlow()

    @Volatile
    private var isMonitoring: Boolean = false

    @Volatile
    private var gattConnected: Boolean = false

    private var rssiGatt: BluetoothGatt? = null
    private var rssiPollJob: Job? = null
    private var modeChangedListener: Any? = null
    private var lastAppliedCallRoute: ActiveVoiceInputRoute? = null

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt?, status: Int, newState: Int) {
            synchronized(lock) {
                if (gatt !== rssiGatt) return
                gattConnected = (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED)
                if (!gattConnected) {
                    val updated = hysteresis.onRssiSample(null, SystemClock.elapsedRealtime())
                    publishAndApplyRoutingLocked(updated)
                }
            }
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt?, rssi: Int, status: Int) {
            synchronized(lock) {
                if (gatt !== rssiGatt) return
                val now = SystemClock.elapsedRealtime()
                val updated = if (status == BluetoothGatt.GATT_SUCCESS) {
                    hysteresis.onRssiSample(rssi, now)
                } else {
                    hysteresis.onRssiSample(null, now)
                }
                publishAndApplyRoutingLocked(updated)
            }
        }
    }

    fun setMode(mode: SmartMicRoutingMode) {
        synchronized(lock) {
            val updated = hysteresis.setMode(mode)
            publishAndApplyRoutingLocked(updated, forceRoutingSync = true)
            if (isMonitoring) {
                if (mode == SmartMicRoutingMode.AUTO_DISTANCE) {
                    startRssiMonitoringLocked()
                } else {
                    stopRssiMonitoringLocked()
                }
            }
        }
    }

    fun start(mode: SmartMicRoutingMode) {
        synchronized(lock) {
            if (!BluetoothDeviceMonitor.getInstance(appContext).isTargetAuraConnectedNow()) {
                stopLocked()
                return
            }
            if (isMonitoring && _status.value.mode == mode) {
                if (mode == SmartMicRoutingMode.AUTO_DISTANCE && rssiPollJob?.isActive != true) {
                    startRssiMonitoringLocked()
                }
                return
            }
            val updated = hysteresis.setMode(mode)
            _status.value = updated
            isMonitoring = true
            registerAudioModeListenerLocked()
            applyVoiceRouteIfInCallLocked(updated.activeRoute, force = true)
            if (mode == SmartMicRoutingMode.AUTO_DISTANCE) {
                startRssiMonitoringLocked()
            } else {
                stopRssiMonitoringLocked()
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            stopLocked()
        }
    }

    private fun stopLocked() {
        isMonitoring = false
        stopRssiMonitoringLocked()
        unregisterAudioModeListenerLocked()
        lastAppliedCallRoute = null
        _status.value = hysteresis.resetConnection()
    }

    private fun publishAndApplyRoutingLocked(
        updated: SmartDistanceMicStatus,
        forceRoutingSync: Boolean = false
    ) {
        val previousRoute = _status.value.activeRoute
        _status.value = updated
        if (isMonitoring && (forceRoutingSync || previousRoute != updated.activeRoute)) {
            applyVoiceRouteIfInCallLocked(updated.activeRoute, force = forceRoutingSync)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startRssiMonitoringLocked() {
        if (!hasBluetoothConnectPermission()) {
            val updated = hysteresis.onRssiSample(null, SystemClock.elapsedRealtime())
            _status.value = updated
            return
        }
        val device = BluetoothDeviceMonitor.getInstance(appContext).getConnectedTargetBluetoothDevice()
            ?: return

        if (rssiGatt == null) {
            rssiGatt = connectRssiGattSafely(device)
        }
        if (rssiPollJob?.isActive == true) return

        rssiPollJob = scope.launch {
            while (isActive) {
                delay(RSSI_POLL_INTERVAL_MS)
                val shouldPoll = synchronized(lock) {
                    isMonitoring && _status.value.mode == SmartMicRoutingMode.AUTO_DISTANCE
                }
                if (!shouldPoll) break

                val connectedNow = BluetoothDeviceMonitor.getInstance(appContext).isTargetAuraConnectedNow()
                if (!connectedNow) {
                    stop()
                    break
                }

                synchronized(lock) {
                    val gatt = rssiGatt
                    if (gatt != null && gattConnected && hasBluetoothConnectPermission()) {
                        try {
                            gatt.readRemoteRssi()
                        } catch (_: SecurityException) {
                            stopRssiMonitoringLocked()
                        } catch (_: Exception) {
                            // Gracefully keep last state on transient GATT error
                        }
                    } else if (gatt == null && hasBluetoothConnectPermission()) {
                        BluetoothDeviceMonitor.getInstance(appContext)
                            .getConnectedTargetBluetoothDevice()
                            ?.let { rssiGatt = connectRssiGattSafely(it) }
                    }
                    // Also re-verify communication routing if a Discord/gaming voice call started
                    applyVoiceRouteIfInCallLocked(_status.value.activeRoute, force = false)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectRssiGattSafely(device: BluetoothDevice): BluetoothGatt? {
        return try {
            device.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopRssiMonitoringLocked() {
        rssiPollJob?.cancel()
        rssiPollJob = null
        gattConnected = false
        val gatt = rssiGatt
        rssiGatt = null
        if (gatt != null) {
            try {
                gatt.disconnect()
            } catch (_: Exception) {
                // Ignore
            }
            try {
                gatt.close()
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    private fun registerAudioModeListenerLocked() {
        if (modeChangedListener != null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val listener = AudioManager.OnModeChangedListener { newMode ->
                    synchronized(lock) {
                        if (!isMonitoring) return@OnModeChangedListener
                        if (isVoiceCallMode(newMode)) {
                            applyVoiceRouteIfInCallLocked(_status.value.activeRoute, force = true)
                        } else {
                            lastAppliedCallRoute = null
                        }
                    }
                }
                audioManager.addOnModeChangedListener(appContext.mainExecutor, listener)
                modeChangedListener = listener
            } catch (_: Exception) {
                modeChangedListener = null
            }
        }
    }

    private fun unregisterAudioModeListenerLocked() {
        val existing = modeChangedListener ?: return
        modeChangedListener = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                audioManager.removeOnModeChangedListener(existing as AudioManager.OnModeChangedListener)
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    /**
     * Applies Android 12-15 communication routing strictly during active voice/VoIP call modes
     * (`MODE_IN_COMMUNICATION` / `MODE_IN_CALL`) so normal A2DP stereo music playback is NEVER degraded.
     */
    private fun applyVoiceRouteIfInCallLocked(route: ActiveVoiceInputRoute, force: Boolean) {
        val currentMode = try {
            audioManager.mode
        } catch (_: Exception) {
            AudioManager.MODE_NORMAL
        }
        if (!isVoiceCallMode(currentMode)) {
            lastAppliedCallRoute = null
            return
        }
        if (!force && lastAppliedCallRoute == route) return

        when (route) {
            ActiveVoiceInputRoute.PHONE_MIC -> {
                // Drop Bluetooth SCO so voice capture uses the phone's crisp bottom mic while
                // audio continues playing to Monster Aura fit D02.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        audioManager.clearCommunicationDevice()
                    } catch (_: Exception) {
                        // Ignore on restricted OEM builds
                    }
                }
                @Suppress("DEPRECATION")
                try {
                    audioManager.stopBluetoothSco()
                    audioManager.isBluetoothScoOn = false
                } catch (_: Exception) {
                    // Ignore
                }
                lastAppliedCallRoute = ActiveVoiceInputRoute.PHONE_MIC
                AuraDiagnosticsLog.info("MIC", "Smart Distance Mic -> Phone Mic active (clear call mode)")
            }

            ActiveVoiceInputRoute.EARBUD_MIC -> {
                var routed = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        val btCommDevice = audioManager.availableCommunicationDevices.firstOrNull { dev ->
                            dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                                dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                        }
                        if (btCommDevice != null) {
                            routed = audioManager.setCommunicationDevice(btCommDevice)
                        }
                    } catch (_: Exception) {
                        routed = false
                    }
                }
                if (!routed) {
                    @Suppress("DEPRECATION")
                    try {
                        audioManager.startBluetoothSco()
                        audioManager.isBluetoothScoOn = true
                    } catch (_: Exception) {
                        // Ignore
                    }
                }
                lastAppliedCallRoute = ActiveVoiceInputRoute.EARBUD_MIC
                AuraDiagnosticsLog.info("MIC", "Smart Distance Mic -> Earbud Mic active")
            }
        }
    }

    private fun isVoiceCallMode(audioMode: Int): Boolean {
        return audioMode == AudioManager.MODE_IN_COMMUNICATION ||
            audioMode == AudioManager.MODE_IN_CALL
    }

    private fun hasBluetoothConnectPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
    }

    companion object {
        private const val RSSI_POLL_INTERVAL_MS = 1_500L

        @Volatile
        private var instance: SmartDistanceMicController? = null

        fun getInstance(context: Context): SmartDistanceMicController {
            return instance ?: synchronized(this) {
                instance ?: SmartDistanceMicController(context.applicationContext).also { instance = it }
            }
        }
    }
}
