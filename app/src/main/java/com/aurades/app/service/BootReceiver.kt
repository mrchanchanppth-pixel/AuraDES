package com.aurades.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aurades.app.audio.AuraAudioEngine
import com.aurades.app.audio.DumpSessionDiscoverer
import com.aurades.app.audio.SafeVolumeController
import com.aurades.app.bluetooth.BluetoothDeviceMonitor
import com.aurades.app.data.PreferencesRepository
import com.aurades.app.data.SoundMode
import com.aurades.app.data.UtilityHelpers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Starts [AuraAudioService] cleanly after device reboot when both Background Service and
 * Automatic Connection are enabled in preferences. Safely guards against Android 12-15
 * ForegroundServiceStartNotAllowedException restrictions.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                val prefs = PreferencesRepository(appContext).loadInitialPreferences()
                if (!prefs.backgroundService || !prefs.autoConnect) return@launch

                val effectiveSubBass = when (prefs.soundMode) {
                    SoundMode.NATURAL -> prefs.naturalSubBass
                    SoundMode.SPATIAL_3D -> prefs.spatialSubBass
                    SoundMode.AI_ADAPTIVE -> prefs.subBass
                }
                val effectiveSurround = when (prefs.soundMode) {
                    SoundMode.NATURAL -> prefs.naturalSurroundWidth
                    SoundMode.SPATIAL_3D -> prefs.spatialSurroundWidth
                    SoundMode.AI_ADAPTIVE -> prefs.surroundWidth
                }
                val effectiveVocal = when (prefs.soundMode) {
                    SoundMode.NATURAL -> prefs.naturalVocalClarity
                    SoundMode.SPATIAL_3D -> prefs.spatialVocalClarity
                    SoundMode.AI_ADAPTIVE -> prefs.vocalClarity
                }

                val engine = AuraAudioEngine.getInstance()
                engine.setDumpDiscoveryEnabled(
                    DumpSessionDiscoverer.isDumpPermissionGranted(appContext)
                )
                engine.setStereoBalance(UtilityHelpers.balanceToNormalized(prefs.audioBalance))
                engine.applySoundTuning(
                    soundMode = prefs.soundMode,
                    subBassPercent = effectiveSubBass,
                    surroundPercent = effectiveSurround,
                    vocalPercent = effectiveVocal
                )

                SafeVolumeController.getInstance(appContext).updateConfig(
                    enabled = prefs.safeVolumeEnabled,
                    limitPercent = prefs.safeVolumeLimit,
                    applyImmediately = false
                )

                val btMonitor = BluetoothDeviceMonitor.getInstance(appContext)
                btMonitor.startMonitoring()
                if (btMonitor.isTargetAuraConnectedNow()) {
                    engine.setDspProcessingEnabled(true)
                    try {
                        AuraAudioService.start(appContext, prefs.soundMode)
                    } catch (_: Exception) {
                        // Gracefully handle Android 12-15 ForegroundServiceStartNotAllowedException
                    }
                } else {
                    engine.setDspProcessingEnabled(false)
                }
            } catch (_: Exception) {
                // Never crash on boot
            } finally {
                pendingResult.finish()
            }
        }
    }
}
