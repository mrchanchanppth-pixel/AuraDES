package com.aurades.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Internal (exported = false) BroadcastReceiver triggered by [AuraAudioService]'s notification
 * deleteIntent. Immediately re-posts the silent ongoing DSP notification if the user swipes it
 * or taps "Clear All" on Android 14/15 while AuraPod Pro DSP is running.
 */
class AuraNotificationRestoreReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        if (intent?.action != AuraAudioService.ACTION_REPOST_NOTIFICATION) return
        if (AuraAudioService.isRunning) {
            AuraAudioService.repostNotification(context)
        }
    }
}
