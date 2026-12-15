package com.aurades.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aurades.app.audio.AuraAudioEngine
import com.aurades.app.bluetooth.BluetoothDeviceMonitor

/**
 * Internal (exported = false) BroadcastReceiver triggered by [AuraAudioService]'s notification
 * deleteIntent. Re-posts the silent ongoing DSP notification ONLY while Monster Aura fit D02
 * is actively connected and Bluetooth is ON. Never re-posts while disconnected.
 */
class AuraNotificationRestoreReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        if (intent?.action != AuraAudioService.ACTION_REPOST_NOTIFICATION) return
        val btConnected = BluetoothDeviceMonitor.getInstance(context).isTargetAuraConnectedNow()
        if (AuraAudioService.isRunning && btConnected) {
            AuraAudioService.repostNotification(context)
        } else {
            AuraAudioEngine.getInstance().setDspProcessingEnabled(false)
            AuraAudioService.stop(context)
        }
    }
}
