package com.aurades.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.aurades.app.MainActivity
import com.aurades.app.R
import com.aurades.app.audio.AiAdaptiveSpectrumAnalyzer
import com.aurades.app.audio.AuraAudioEngine
import com.aurades.app.audio.AuraDiagnosticsLog
import com.aurades.app.audio.DumpSessionDiscoverer
import com.aurades.app.audio.SafeVolumeController
import com.aurades.app.audio.SessionSource
import com.aurades.app.audio.SmartDistanceMicController
import com.aurades.app.bluetooth.BluetoothDeviceMonitor
import com.aurades.app.data.PreferencesRepository
import com.aurades.app.data.SoundMode
import com.aurades.app.data.SoundModeReducer
import com.aurades.app.data.UtilityHelpers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight Foreground Service keeping AuraPod Pro's real-time 10-band DynamicsProcessing
 * and Virtualizer DSP alive across Spotify, YouTube, TikTok, and browsers on memory-constrained
 * devices such as Vivo Y21d (Android 15 / Funtouch OS 15, 4 GB RAM).
 *
 * Monitors:
 * - Third-party media sessions via ACTION_OPEN / ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION
 * - Active playback changes via AudioManager.AudioPlaybackCallback (global session 0 fallback)
 * - Bluetooth route changes via AudioDeviceCallback (safe release & re-attach)
 */
class AuraAudioService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var routeReattachJob: Job? = null
    private var dumpDiscoveryJob: Job? = null
    private var periodicWatchdogJob: Job? = null
    private var bluetoothGateJob: Job? = null
    private var monitorsRegistered: Boolean = false
    private var activeSoundMode: SoundMode = SoundMode.AI_ADAPTIVE

    @Volatile
    private var wasPlaybackActive: Boolean = false

    @Volatile
    private var lastDumpStatusLogged: String? = null

    private val audioManager: AudioManager by lazy {
        getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private val notificationManager: NotificationManager by lazy {
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    private val aiSpectrumAnalyzer: AiAdaptiveSpectrumAnalyzer by lazy {
        AiAdaptiveSpectrumAnalyzer(applicationContext) { blend ->
            AuraAudioEngine.getInstance().updateAiAdaptiveBlend(blend)
        }
    }

    private val audioSessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == SafeVolumeController.ACTION_VOLUME_CHANGED) {
                val streamType = intent.getIntExtra(SafeVolumeController.EXTRA_VOLUME_STREAM_TYPE, -1)
                if (streamType == AudioManager.STREAM_MUSIC || streamType == -1) {
                    SafeVolumeController.getInstance(applicationContext).enforceWithAbsoluteVolumeRetry()
                }
                return
            }

            val sessionId = intent.getIntExtra(
                AudioEffect.EXTRA_AUDIO_SESSION,
                AudioEffect.ERROR_BAD_VALUE
            )
            if (sessionId <= 0) return

            // App-owned tracks (FocusSoundService / SpeakerCleanerEngine) manage their own session policy
            val packageName = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)
            if (packageName == applicationContext.packageName) return

            when (action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                    AuraDiagnosticsLog.info("SVC", "Broadcast OPEN session=$sessionId pkg=${packageName ?: "unknown"}")
                    AuraAudioEngine.getInstance().attachAudioSession(
                        audioSessionId = sessionId,
                        packageName = packageName,
                        source = SessionSource.BROADCAST
                    )
                }

                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                    AuraDiagnosticsLog.info("SVC", "Broadcast CLOSE session=$sessionId pkg=${packageName ?: "unknown"}")
                    AuraAudioEngine.getInstance().detachAudioSession(sessionId)
                }
            }
        }
    }

    private val systemVolumeContentObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            super.onChange(selfChange)
            SafeVolumeController.getInstance(applicationContext).enforceWithAbsoluteVolumeRetry()
        }
    }

    private val audioPlaybackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            val snapshot = configs?.toList().orEmpty()
            val isNowActive = snapshot.isNotEmpty()
            val justStarted = isNowActive && !wasPlaybackActive
            wasPlaybackActive = isNowActive
            if (justStarted) {
                AuraDiagnosticsLog.info("PLAYBACK", "Active playback started (${snapshot.size} config(s))")
                AuraAudioEngine.getInstance().onPlaybackStarted()
            } else if (isNowActive) {
                AuraAudioEngine.getInstance().verifyAndHealActiveSessions()
            }
            scheduleDumpSessionDiscovery(snapshot)
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (addedDevices.isNullOrEmpty()) return
            if (addedDevices.any { isBluetoothOutputDevice(it) }) {
                scheduleRouteReattach()
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            if (removedDevices.isNullOrEmpty()) return
            if (removedDevices.any { isBluetoothOutputDevice(it) }) {
                scheduleRouteReattach()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        val btMonitor = BluetoothDeviceMonitor.getInstance(applicationContext)
        btMonitor.startMonitoring()
        AuraAudioEngine.getInstance().setDumpDiscoveryEnabled(
            DumpSessionDiscoverer.isDumpPermissionGranted(applicationContext)
        )
        AuraDiagnosticsLog.info("SVC", "AuraAudioService created")
        ensureNotificationChannel()
        registerAudioMonitors()
        observeBluetoothConnectionGate()
        hydrateEnginesFromPrefs()
        startPeriodicDumpWatchdog()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val btConnected = BluetoothDeviceMonitor.getInstance(applicationContext).isTargetAuraConnectedNow()
        when (intent?.action) {
            ACTION_START -> {
                intent.getStringExtra(EXTRA_SOUND_MODE_ID)?.let { modeId ->
                    activeSoundMode = SoundMode.fromId(modeId)
                }
                if (!btConnected) {
                    // Satisfy startForegroundService contract then immediately remove notification & stop
                    promoteToForeground(buildNotification(activeSoundMode))
                    disableDspAndStopSelf("Target earbuds not connected")
                    return START_NOT_STICKY
                }
                AuraAudioEngine.getInstance().setDspProcessingEnabled(true)
                promoteToForeground(buildNotification(activeSoundMode))
                AuraAudioEngine.getInstance().ensureGlobalSessionActive()
                syncAiAdaptiveAnalyzerState()
                scheduleDumpSessionDiscovery(null)
            }

            ACTION_UPDATE_MODE -> {
                intent.getStringExtra(EXTRA_SOUND_MODE_ID)?.let { modeId ->
                    activeSoundMode = SoundMode.fromId(modeId)
                }
                if (!btConnected) {
                    disableDspAndStopSelf("Disconnected during mode update")
                    return START_NOT_STICKY
                }
                syncAiAdaptiveAnalyzerState()
                if (isRunning && BluetoothDeviceMonitor.getInstance(applicationContext).isTargetAuraConnectedNow()) {
                    updateNotification(activeSoundMode)
                }
            }

            ACTION_REPOST_NOTIFICATION -> {
                if (!btConnected) {
                    disableDspAndStopSelf("Blocked notification restore while disconnected")
                    return START_NOT_STICKY
                }
                val notification = buildNotification(activeSoundMode)
                promoteToForeground(notification)
                try {
                    notificationManager.notify(NOTIFICATION_ID, notification)
                } catch (_: SecurityException) {
                    // Android 13+ notification permission denied
                }
            }

            ACTION_STOP -> {
                disableDspAndStopSelf("Stopped by user/app")
            }

            else -> {
                if (!btConnected) {
                    disableDspAndStopSelf("Target earbuds not connected")
                    return START_NOT_STICKY
                }
                AuraAudioEngine.getInstance().setDspProcessingEnabled(true)
                promoteToForeground(buildNotification(activeSoundMode))
                AuraAudioEngine.getInstance().ensureGlobalSessionActive()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        bluetoothGateJob?.cancel()
        routeReattachJob?.cancel()
        dumpDiscoveryJob?.cancel()
        periodicWatchdogJob?.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        aiSpectrumAnalyzer.destroy()
        SmartDistanceMicController.getInstance(applicationContext).stop()
        unregisterAudioMonitors()
        AuraAudioEngine.getInstance().setDspProcessingEnabled(false)
        serviceScope.cancel()
        AuraDiagnosticsLog.info("SVC", "AuraAudioService stopped")
        super.onDestroy()
    }

    private fun observeBluetoothConnectionGate() {
        bluetoothGateJob?.cancel()
        bluetoothGateJob = serviceScope.launch {
            BluetoothDeviceMonitor.getInstance(applicationContext).state.collect { bt ->
                if (!bt.isBluetoothEnabled || !bt.isTargetAuraConnected) {
                    disableDspAndStopSelf("Bluetooth OFF or Monster Aura fit D02 disconnected")
                }
            }
        }
    }

    private fun disableDspAndStopSelf(reason: String) {
        aiSpectrumAnalyzer.stop()
        SmartDistanceMicController.getInstance(applicationContext).stop()
        AuraAudioEngine.getInstance().setDspProcessingEnabled(false)
        AuraDiagnosticsLog.info("SVC", "Stopping DSP service: $reason")
        stopForegroundAndSelf()
    }

    private fun syncAiAdaptiveAnalyzerState() {
        val btConnected = BluetoothDeviceMonitor.getInstance(applicationContext).isTargetAuraConnectedNow()
        if (btConnected && activeSoundMode == SoundMode.AI_ADAPTIVE) {
            aiSpectrumAnalyzer.startIfEligible(AuraAudioEngine.getInstance().getPrimaryPlayerSessionId())
        } else {
            aiSpectrumAnalyzer.stop()
        }
    }

    private fun hydrateEnginesFromPrefs() {
        serviceScope.launch {
            try {
                val prefs = PreferencesRepository(applicationContext).loadInitialPreferences()
                BluetoothDeviceMonitor.getInstance(applicationContext)
                    .setUniversalBluetoothEnabled(prefs.universalBluetoothEnabled)
                activeSoundMode = prefs.soundMode

                val effectiveSubBass = when (prefs.soundMode) {
                    SoundMode.NATURAL -> prefs.naturalSubBass
                    SoundMode.SPATIAL_3D -> SoundModeReducer.SPATIAL_SUB_BASS
                    SoundMode.AI_ADAPTIVE -> prefs.subBass
                    SoundMode.SUB_BASS_3D -> SoundModeReducer.SUB_BASS_3D_SUB_BASS
                }
                val effectiveSurround = when (prefs.soundMode) {
                    SoundMode.NATURAL -> prefs.naturalSurroundWidth
                    SoundMode.SPATIAL_3D -> SoundModeReducer.SPATIAL_SURROUND
                    SoundMode.AI_ADAPTIVE -> prefs.surroundWidth
                    SoundMode.SUB_BASS_3D -> SoundModeReducer.SUB_BASS_3D_SURROUND
                }
                val effectiveVocal = when (prefs.soundMode) {
                    SoundMode.NATURAL -> prefs.naturalVocalClarity
                    SoundMode.SPATIAL_3D -> SoundModeReducer.SPATIAL_VOCAL
                    SoundMode.AI_ADAPTIVE -> prefs.vocalClarity
                    SoundMode.SUB_BASS_3D -> SoundModeReducer.SUB_BASS_3D_VOCAL
                }

                val engine = AuraAudioEngine.getInstance()
                engine.setDumpDiscoveryEnabled(
                    DumpSessionDiscoverer.isDumpPermissionGranted(applicationContext)
                )
                engine.setStereoBalance(UtilityHelpers.balanceToNormalized(prefs.audioBalance))
                engine.applySoundTuning(
                    soundMode = prefs.soundMode,
                    subBassPercent = effectiveSubBass,
                    surroundPercent = effectiveSurround,
                    vocalPercent = effectiveVocal
                )
                val activePlaybackNow = try {
                    audioManager.activePlaybackConfigurations.isNotEmpty()
                } catch (_: Exception) {
                    false
                }
                wasPlaybackActive = activePlaybackNow
                if (activePlaybackNow) {
                    engine.onPlaybackStarted()
                }
                scheduleDumpSessionDiscovery(null)

                SafeVolumeController.getInstance(applicationContext).updateConfig(
                    enabled = prefs.safeVolumeEnabled,
                    limitPercent = prefs.safeVolumeLimit,
                    applyImmediately = false
                )

                if (isRunning && BluetoothDeviceMonitor.getInstance(applicationContext).isTargetAuraConnectedNow()) {
                    SmartDistanceMicController.getInstance(applicationContext).start(prefs.smartMicMode)
                    syncAiAdaptiveAnalyzerState()
                    updateNotification(activeSoundMode)
                }
            } catch (_: Exception) {
                AuraAudioEngine.getInstance().ensureGlobalSessionActive()
            }
        }
    }

    private fun scheduleRouteReattach() {
        routeReattachJob?.cancel()
        routeReattachJob = serviceScope.launch {
            delay(ROUTE_REATTACH_DEBOUNCE_MS)
            val btMonitor = BluetoothDeviceMonitor.getInstance(applicationContext)
            btMonitor.refresh()
            if (!btMonitor.isTargetAuraConnectedNow()) {
                disableDspAndStopSelf("Audio route left Monster Aura fit D02")
                return@launch
            }
            AuraDiagnosticsLog.info("ROUTE", "Bluetooth audio route changed -> re-attaching sessions")
            val engine = AuraAudioEngine.getInstance()
            engine.setDspProcessingEnabled(true)
            engine.reattachAllSessions()
            engine.verifyAndHealActiveSessions()
            SafeVolumeController.getInstance(applicationContext).enforceWithAbsoluteVolumeRetry()
            scheduleDumpSessionDiscovery(null)
        }
    }

    private fun scheduleDumpSessionDiscovery(configs: List<AudioPlaybackConfiguration>?) {
        if (!DumpSessionDiscoverer.isDumpPermissionGranted(applicationContext)) return
        dumpDiscoveryJob?.cancel()
        dumpDiscoveryJob = serviceScope.launch(Dispatchers.IO) {
            delay(DUMP_DISCOVERY_DEBOUNCE_MS)
            runDumpDiscoveryPass(configs)
        }
    }

    private fun startPeriodicDumpWatchdog() {
        periodicWatchdogJob?.cancel()
        periodicWatchdogJob = serviceScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(PERIODIC_WATCHDOG_INTERVAL_MS)
                if (wasPlaybackActive) {
                    AuraAudioEngine.getInstance().verifyAndHealActiveSessions()
                    if (DumpSessionDiscoverer.isDumpPermissionGranted(applicationContext)) {
                        runDumpDiscoveryPass(null)
                    }
                }
            }
        }
    }

    private fun runDumpDiscoveryPass(configs: List<AudioPlaybackConfiguration>?) {
        val dumpGranted = DumpSessionDiscoverer.isDumpPermissionGranted(applicationContext)
        AuraAudioEngine.getInstance().setDumpDiscoveryEnabled(dumpGranted)
        if (!dumpGranted) return
        val result = DumpSessionDiscoverer.discoverActiveSessions(
            context = applicationContext,
            configs = configs
        )
        if (!result.granted) return
        AuraAudioEngine.getInstance().syncDumpDiscoveredSessions(result.sessions)
        syncAiAdaptiveAnalyzerState()
        if (result.statusDetail != lastDumpStatusLogged) {
            lastDumpStatusLogged = result.statusDetail
            if (result.sessions.isNotEmpty()) {
                AuraDiagnosticsLog.ok("DUMP", result.statusDetail)
            } else {
                AuraDiagnosticsLog.info("DUMP", result.statusDetail)
            }
        }
    }

    private fun registerAudioMonitors() {
        if (monitorsRegistered) return

        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(SafeVolumeController.ACTION_VOLUME_CHANGED)
        }
        try {
            ContextCompat.registerReceiver(
                this,
                audioSessionReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (_: Exception) {
            // Global session 0 fallback remains active
        }

        try {
            contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                systemVolumeContentObserver
            )
        } catch (_: Exception) {
            // Ignore on restricted profiles
        }

        try {
            audioManager.registerAudioPlaybackCallback(audioPlaybackCallback, mainHandler)
        } catch (_: Exception) {
            // Ignore on restricted profiles
        }

        try {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        } catch (_: Exception) {
            // Ignore if unavailable
        }

        monitorsRegistered = true
    }

    private fun unregisterAudioMonitors() {
        if (!monitorsRegistered) return
        try {
            unregisterReceiver(audioSessionReceiver)
        } catch (_: IllegalArgumentException) {
            // Already unregistered
        }
        try {
            contentResolver.unregisterContentObserver(systemVolumeContentObserver)
        } catch (_: Exception) {
            // Ignore
        }
        try {
            audioManager.unregisterAudioPlaybackCallback(audioPlaybackCallback)
        } catch (_: Exception) {
            // Ignore
        }
        try {
            audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        } catch (_: Exception) {
            // Ignore
        }
        monitorsRegistered = false
    }

    private fun isBluetoothOutputDevice(device: AudioDeviceInfo): Boolean {
        return device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                device.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Audio DSP Engine",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps AuraPod Pro 10-band EQ, 3D Spatial, and AI Adaptive DSP active in the background."
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun promoteToForeground(notification: Notification) {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        } catch (_: Exception) {
            // Gracefully handle foreground restriction edge cases
        }
    }

    private fun updateNotification(mode: SoundMode) {
        try {
            notificationManager.notify(NOTIFICATION_ID, buildNotification(mode))
        } catch (_: SecurityException) {
            // Android 13+ notification permission denied; DSP still runs cleanly
        }
    }

    private fun buildNotification(mode: SoundMode): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val restoreIntent = Intent(this, AuraNotificationRestoreReceiver::class.java).apply {
            action = ACTION_REPOST_NOTIFICATION
        }
        val deletePendingIntent = PendingIntent.getBroadcast(
            this,
            REQ_REPOST_NOTIFICATION,
            restoreIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val modeLabel = when (mode) {
            SoundMode.NATURAL -> "Natural Mode"
            SoundMode.SPATIAL_3D -> "3D Spatial Mode"
            SoundMode.AI_ADAPTIVE -> "AI Adaptive Mode"
            SoundMode.SUB_BASS_3D -> "Sub-Bass 3D Mode"
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_audio_dsp)
            .setContentTitle("AuraPod Pro • Audio DSP Active")
            .setContentText(modeLabel)
            .setContentIntent(contentPendingIntent)
            .setDeleteIntent(deletePendingIntent)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

        notification.flags = notification.flags or
            Notification.FLAG_NO_CLEAR or
            Notification.FLAG_ONGOING_EVENT
        return notification
    }

    private fun stopForegroundAndSelf() {
        isRunning = false
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
            // Ignore
        }
        stopSelf()
    }

    companion object {
        private const val CHANNEL_ID = "aurapod_audio_dsp"
        private const val NOTIFICATION_ID = 4104
        private const val REQ_OPEN_APP = 301
        private const val REQ_REPOST_NOTIFICATION = 302
        private const val ROUTE_REATTACH_DEBOUNCE_MS = 350L
        private const val DUMP_DISCOVERY_DEBOUNCE_MS = 250L
        private const val PERIODIC_WATCHDOG_INTERVAL_MS = 4_000L

        const val ACTION_START = "com.aurades.app.action.AURA_AUDIO_DSP_START"
        const val ACTION_UPDATE_MODE = "com.aurades.app.action.AURA_AUDIO_DSP_UPDATE_MODE"
        const val ACTION_REPOST_NOTIFICATION = "com.aurades.app.action.AURA_AUDIO_DSP_REPOST_NOTIFICATION"
        const val ACTION_STOP = "com.aurades.app.action.AURA_AUDIO_DSP_STOP"
        const val EXTRA_SOUND_MODE_ID = "extra_aura_sound_mode_id"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context, soundMode: SoundMode) {
            val appContext = context.applicationContext
            if (!BluetoothDeviceMonitor.getInstance(appContext).isTargetAuraConnectedNow()) {
                AuraAudioEngine.getInstance().setDspProcessingEnabled(false)
                stop(appContext)
                return
            }
            AuraAudioEngine.getInstance().setDspProcessingEnabled(true)
            val intent = Intent(appContext, AuraAudioService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SOUND_MODE_ID, soundMode.id)
            }
            try {
                ContextCompat.startForegroundService(appContext, intent)
            } catch (_: Exception) {
                // Fall back gracefully to in-process DSP if OS restricts background FGS start
                AuraAudioEngine.getInstance().ensureGlobalSessionActive()
            }
        }

        fun updateMode(context: Context, soundMode: SoundMode) {
            if (!isRunning) return
            val appContext = context.applicationContext
            if (!BluetoothDeviceMonitor.getInstance(appContext).isTargetAuraConnectedNow()) {
                stop(appContext)
                return
            }
            val intent = Intent(appContext, AuraAudioService::class.java).apply {
                action = ACTION_UPDATE_MODE
                putExtra(EXTRA_SOUND_MODE_ID, soundMode.id)
            }
            try {
                appContext.startService(intent)
            } catch (_: Exception) {
                // Ignore if service was stopped by system
            }
        }

        fun repostNotification(context: Context) {
            val appContext = context.applicationContext
            if (!isRunning || !BluetoothDeviceMonitor.getInstance(appContext).isTargetAuraConnectedNow()) {
                AuraAudioEngine.getInstance().setDspProcessingEnabled(false)
                stop(appContext)
                return
            }
            val intent = Intent(appContext, AuraAudioService::class.java).apply {
                action = ACTION_REPOST_NOTIFICATION
            }
            try {
                appContext.startService(intent)
            } catch (_: Exception) {
                // Ignore if service was stopped by system
            }
        }

        fun stop(context: Context) {
            if (!isRunning) return
            val appContext = context.applicationContext
            val intent = Intent(appContext, AuraAudioService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                appContext.startService(intent)
            } catch (_: Exception) {
                appContext.stopService(Intent(appContext, AuraAudioService::class.java))
            }
        }
    }
}
