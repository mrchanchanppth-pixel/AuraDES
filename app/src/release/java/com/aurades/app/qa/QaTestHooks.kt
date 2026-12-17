package com.aurades.app.qa

import com.aurades.app.bluetooth.BluetoothConnectionSnapshot

/**
 * Production release no-op stub.
 *
 * Compile-time [ENABLED] = false guarantees zero fake Bluetooth or test harness logic exists
 * in release bytecode (R8 dead-code-strips every guarded branch completely).
 */
object QaTestHooks {
    const val ENABLED: Boolean = false
    const val suppressAutoOtaCheck: Boolean = false

    fun currentBluetoothOverride(): BluetoothConnectionSnapshot? = null

    fun setOnOverrideChanged(listener: (() -> Unit)?) = Unit
}
