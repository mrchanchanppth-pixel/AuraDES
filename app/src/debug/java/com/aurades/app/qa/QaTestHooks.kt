package com.aurades.app.qa

import com.aurades.app.bluetooth.BluetoothConnectionSnapshot
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Debug-only QA test harness completely excluded from `release` builds.
 *
 * Defaults to completely passive (`null` override, `suppressAutoOtaCheck = false`) so normal
 * debug app installs behave identically to production. Only instrumented tests (`src/androidTest`)
 * inject deterministic Bluetooth states or suppress background OTA checks during UI verification.
 */
object QaTestHooks {
    const val ENABLED: Boolean = true

    @Volatile
    var suppressAutoOtaCheck: Boolean = false

    @Volatile
    private var bluetoothOverride: BluetoothConnectionSnapshot? = null

    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    fun currentBluetoothOverride(): BluetoothConnectionSnapshot? = bluetoothOverride

    fun setOnOverrideChanged(listener: (() -> Unit)?) {
        if (listener == null) return
        if (!listeners.contains(listener)) {
            listeners.add(listener)
        }
    }

    fun setMockConnected(
        deviceName: String = "Monster Aura Fit D02",
        batteryPercent: Int = 85,
        codecLabel: String = "AAC High Quality"
    ) {
        bluetoothOverride = BluetoothConnectionSnapshot(
            hasPermission = true,
            isBluetoothEnabled = true,
            isConnected = true,
            isTargetAuraConnected = true,
            connectedDeviceName = deviceName,
            batteryPercent = batteryPercent,
            activeCodecLabel = codecLabel
        )
        notifyListeners()
    }

    fun setMockDisconnected() {
        bluetoothOverride = BluetoothConnectionSnapshot(
            hasPermission = true,
            isBluetoothEnabled = true,
            isConnected = false,
            isTargetAuraConnected = false,
            connectedDeviceName = null,
            batteryPercent = null,
            activeCodecLabel = null
        )
        notifyListeners()
    }

    fun clearOverrides() {
        bluetoothOverride = null
        suppressAutoOtaCheck = false
        notifyListeners()
    }

    private fun notifyListeners() {
        listeners.forEach { listener ->
            try {
                listener()
            } catch (_: Throwable) {
                // Ignore transient listener errors during test teardown
            }
        }
    }
}
