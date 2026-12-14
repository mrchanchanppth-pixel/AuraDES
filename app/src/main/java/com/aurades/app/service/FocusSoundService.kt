package com.aurades.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.aurades.app.MainActivity
import com.aurades.app.R
import com.aurades.app.audio.AuraAudioEngine
import com.aurades.app.audio.ProceduralAmbientSynthesizer
import com.aurades.app.data.FocusSoundOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight Foreground Service driving continuous procedural ambient AudioTrack synthesis
 * (White Noise, Rain, Ocean Waves, Soft Fireplace) with screen-off / background continuity.
 *
 * Uses AudioAttributes.USAGE_MEDIA without claiming permanent audio focus so ambient layers
 * blend comfortably alongside other media.
 */
class FocusSoundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val synthesizer = ProceduralAmbientSynthesizer()
    private val trackLock = Any()

    private var audioLoopJob: Job? = null
    private var balanceSyncJob: Job? = null

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var attachedSessionId: Int = -1

    @Volatile
    private var useSoftwareBalanceFallback: Boolean = false

    private var currentSound: FocusSoundOption = FocusSoundOption.OFF
    private var isPlaying: Boolean = false
    private var volumePercent: Int = 65

    private val notificationManager: NotificationManager by lazy {
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        observeStereoBalance()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> {
                val sound = FocusSoundOption.fromId(intent.getStringExtra(EXTRA_SOUND_ID))
                val volume = intent.getIntExtra(EXTRA_VOLUME, volumePercent).coerceIn(0, 100)
                if (sound == FocusSoundOption.OFF) {
                    promoteToForeground(buildNotification(FocusSoundOption.OFF, playing = false))
                    stopPlaybackAndSelf(stoppedExternally = false)
                    return START_NOT_STICKY
                }
                startOrSwitchSound(sound, volume)
            }

            ACTION_TOGGLE_PAUSE -> {
                togglePause()
            }

            ACTION_PAUSE -> {
                pausePlayback()
            }

            ACTION_SET_VOLUME -> {
                val volume = intent.getIntExtra(EXTRA_VOLUME, volumePercent).coerceIn(0, 100)
                volumePercent = volume
                synthesizer.setVolumePercent(volume)
                if (currentSound != FocusSoundOption.OFF) {
                    publishState(serviceRunning = true)
                }
            }

            ACTION_STOP -> {
                val fromNotification = intent.getBooleanExtra(EXTRA_FROM_NOTIFICATION, false)
                stopPlaybackAndSelf(stoppedExternally = fromNotification)
            }

            else -> {
                if (currentSound == FocusSoundOption.OFF) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopAudioLoopAndReleaseTrack()
        balanceSyncJob?.cancel()
        serviceScope.cancel()
        if (FocusSoundStateHolder.isServiceRunning()) {
            FocusSoundStateHolder.reset(stoppedExternally = false)
        }
        super.onDestroy()
    }

    private fun observeStereoBalance() {
        balanceSyncJob = serviceScope.launch {
            AuraAudioEngine.getInstance().stereoBalanceFlow.collect { normalizedBalance ->
                synthesizer.setSoftwareBalance(
                    if (useSoftwareBalanceFallback) normalizedBalance else 0f
                )
            }
        }
    }

    private fun startOrSwitchSound(sound: FocusSoundOption, volume: Int) {
        currentSound = sound
        volumePercent = volume
        isPlaying = true
        synthesizer.setMode(sound)
        synthesizer.setVolumePercent(volume)

        publishState(serviceRunning = true)
        promoteToForeground(buildNotification(sound, playing = true))

        if (audioLoopJob?.isActive != true) {
            startAudioLoop()
        }
    }

    private fun togglePause() {
        if (currentSound == FocusSoundOption.OFF) {
            stopPlaybackAndSelf(stoppedExternally = false)
            return
        }
        if (isPlaying) {
            pausePlayback()
        } else {
            isPlaying = true
            synthesizer.resetFadeIn()
            synthesizer.setMode(currentSound)
            synthesizer.setVolumePercent(volumePercent)
            publishState(serviceRunning = true)
            updateNotification(currentSound, playing = true)
            startAudioLoop()
        }
    }

    private fun pausePlayback() {
        if (!isPlaying) return
        isPlaying = false
        stopAudioLoopAndReleaseTrack()
        if (currentSound != FocusSoundOption.OFF) {
            publishState(serviceRunning = true)
            updateNotification(currentSound, playing = false)
        }
    }

    private fun startAudioLoop() {
        stopAudioLoopAndReleaseTrack()
        synthesizer.resetFadeIn()

        audioLoopJob = serviceScope.launch(Dispatchers.IO) {
            val track = createStereoAudioTrack() ?: return@launch
            val sessionId = try {
                track.audioSessionId
            } catch (_: Exception) {
                -1
            }

            val engine = AuraAudioEngine.getInstance()
            val halAttached = engine.attachAudioSession(sessionId)
            useSoftwareBalanceFallback = !halAttached
            synthesizer.setSoftwareBalance(
                if (useSoftwareBalanceFallback) engine.getNormalizedBalance() else 0f
            )

            synchronized(trackLock) {
                if (!isPlaying || currentSound == FocusSoundOption.OFF) {
                    if (halAttached) engine.detachAudioSession(sessionId)
                    releaseTrackSafely(track)
                    return@launch
                }
                activeTrack = track
                attachedSessionId = if (halAttached) sessionId else -1
            }

            try {
                track.play()
                val pcmBuffer = ShortArray(CHUNK_FRAMES * 2)
                while (isActive && isPlaying && currentSound != FocusSoundOption.OFF) {
                    val sampleCount = synthesizer.fillStereoPcm(pcmBuffer, CHUNK_FRAMES)
                    val wrote = track.write(pcmBuffer, 0, sampleCount, AudioTrack.WRITE_BLOCKING)
                    if (wrote < 0) break
                }
            } catch (_: Exception) {
                // Exit cleanly if track is released concurrently during stop/pause
            } finally {
                releaseActiveTrackAndSession()
            }
        }
    }

    private fun stopAudioLoopAndReleaseTrack() {
        audioLoopJob?.cancel()
        audioLoopJob = null
        releaseActiveTrackAndSession()
    }

    private fun stopPlaybackAndSelf(stoppedExternally: Boolean) {
        isPlaying = false
        currentSound = FocusSoundOption.OFF
        synthesizer.setMode(FocusSoundOption.OFF)
        stopAudioLoopAndReleaseTrack()
        FocusSoundStateHolder.reset(stoppedExternally = stoppedExternally)
        stopForegroundAndSelf()
    }

    private fun createStereoAudioTrack(): AudioTrack? {
        return try {
            val minBufferBytes = AudioTrack.getMinBufferSize(
                ProceduralAmbientSynthesizer.SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(CHUNK_FRAMES * 4)

            val bufferSizeBytes = maxOf(minBufferBytes * 2, CHUNK_FRAMES * 4 * 2)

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
                        .setSampleRate(ProceduralAmbientSynthesizer.SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSizeBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Exception) {
            null
        }
    }

    private fun releaseActiveTrackAndSession() {
        val (trackToRelease, sessionToDetach) = synchronized(trackLock) {
            val currentTrack = activeTrack
            val currentSession = attachedSessionId
            activeTrack = null
            attachedSessionId = -1
            currentTrack to currentSession
        }
        if (sessionToDetach > 0) {
            AuraAudioEngine.getInstance().detachAudioSession(sessionToDetach)
        }
        if (trackToRelease != null) {
            releaseTrackSafely(trackToRelease)
        }
    }

    private fun releaseTrackSafely(track: AudioTrack) {
        try {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.pause()
            }
        } catch (_: IllegalStateException) {
            // Ignore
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

    private fun publishState(serviceRunning: Boolean) {
        FocusSoundStateHolder.update(
            sound = currentSound,
            isPlaying = isPlaying,
            volumePercent = volumePercent,
            isServiceRunning = serviceRunning,
            stoppedExternally = false
        )
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Background Focus Sounds",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps AuraPod Pro procedural ambient focus sounds playing quietly in the background."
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

    private fun updateNotification(sound: FocusSoundOption, playing: Boolean) {
        try {
            notificationManager.notify(NOTIFICATION_ID, buildNotification(sound, playing))
        } catch (_: SecurityException) {
            // Android 13+ notification permission denied; playback still continues cleanly
        }
    }

    private fun buildNotification(sound: FocusSoundOption, playing: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, FocusSoundService::class.java).apply {
            action = ACTION_TOGGLE_PAUSE
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            REQ_TOGGLE_PAUSE,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, FocusSoundService::class.java).apply {
            action = ACTION_STOP
            putExtra(EXTRA_FROM_NOTIFICATION, true)
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            REQ_STOP,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundTitle = when (sound) {
            FocusSoundOption.RAIN -> "Rain"
            FocusSoundOption.OCEAN_WAVES -> "Ocean Waves"
            FocusSoundOption.SOFT_FIREPLACE -> "Soft Fireplace"
            FocusSoundOption.WHITE_NOISE -> "White Noise"
            FocusSoundOption.OFF -> "Focus Sounds"
        }
        val statusText = if (playing) "Playing ambient sound" else "Paused"
        val toggleLabel = if (playing) "Pause" else "Resume"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_focus_sound)
            .setContentTitle("AuraPod Pro • $soundTitle")
            .setContentText(statusText)
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, toggleLabel, togglePendingIntent)
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    private fun stopForegroundAndSelf() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
            // Ignore
        }
        stopSelf()
    }

    companion object {
        private const val CHANNEL_ID = "aurapod_focus_sounds"
        private const val NOTIFICATION_ID = 4103
        private const val REQ_OPEN_APP = 201
        private const val REQ_TOGGLE_PAUSE = 202
        private const val REQ_STOP = 203
        private const val CHUNK_FRAMES = 2_048

        const val ACTION_PLAY = "com.aurades.app.action.FOCUS_SOUND_PLAY"
        const val ACTION_TOGGLE_PAUSE = "com.aurades.app.action.FOCUS_SOUND_TOGGLE_PAUSE"
        const val ACTION_PAUSE = "com.aurades.app.action.FOCUS_SOUND_PAUSE"
        const val ACTION_SET_VOLUME = "com.aurades.app.action.FOCUS_SOUND_SET_VOLUME"
        const val ACTION_STOP = "com.aurades.app.action.FOCUS_SOUND_STOP"

        const val EXTRA_SOUND_ID = "extra_focus_sound_id"
        const val EXTRA_VOLUME = "extra_focus_sound_volume"
        const val EXTRA_FROM_NOTIFICATION = "extra_focus_sound_from_notification"

        fun play(context: Context, sound: FocusSoundOption, volumePercent: Int) {
            val appContext = context.applicationContext
            if (sound == FocusSoundOption.OFF) {
                stop(appContext)
                return
            }

            FocusSoundStateHolder.update(
                sound = sound,
                isPlaying = true,
                volumePercent = volumePercent,
                isServiceRunning = true,
                stoppedExternally = false
            )

            val intent = Intent(appContext, FocusSoundService::class.java).apply {
                action = ACTION_PLAY
                putExtra(EXTRA_SOUND_ID, sound.id)
                putExtra(EXTRA_VOLUME, volumePercent.coerceIn(0, 100))
            }
            try {
                ContextCompat.startForegroundService(appContext, intent)
            } catch (_: Exception) {
                FocusSoundStateHolder.reset(stoppedExternally = false)
            }
        }

        fun togglePause(context: Context, fallbackSound: FocusSoundOption, volumePercent: Int) {
            val appContext = context.applicationContext
            if (!FocusSoundStateHolder.isServiceRunning()) {
                if (fallbackSound != FocusSoundOption.OFF) {
                    play(appContext, fallbackSound, volumePercent)
                }
                return
            }
            val intent = Intent(appContext, FocusSoundService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            }
            try {
                appContext.startService(intent)
            } catch (_: Exception) {
                if (fallbackSound != FocusSoundOption.OFF) {
                    play(appContext, fallbackSound, volumePercent)
                }
            }
        }

        fun pauseIfPlaying(context: Context) {
            val state = FocusSoundStateHolder.state.value
            if (!state.isServiceRunning || !state.isPlaying) return
            val appContext = context.applicationContext
            val intent = Intent(appContext, FocusSoundService::class.java).apply {
                action = ACTION_PAUSE
            }
            try {
                appContext.startService(intent)
            } catch (_: Exception) {
                // Ignore if already stopped
            }
        }

        fun setVolume(context: Context, volumePercent: Int) {
            if (!FocusSoundStateHolder.isServiceRunning()) return
            val appContext = context.applicationContext
            val intent = Intent(appContext, FocusSoundService::class.java).apply {
                action = ACTION_SET_VOLUME
                putExtra(EXTRA_VOLUME, volumePercent.coerceIn(0, 100))
            }
            try {
                appContext.startService(intent)
            } catch (_: Exception) {
                // Ignore
            }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            if (FocusSoundStateHolder.isServiceRunning()) {
                val intent = Intent(appContext, FocusSoundService::class.java).apply {
                    action = ACTION_STOP
                    putExtra(EXTRA_FROM_NOTIFICATION, false)
                }
                try {
                    appContext.startService(intent)
                } catch (_: Exception) {
                    appContext.stopService(Intent(appContext, FocusSoundService::class.java))
                }
            }
            FocusSoundStateHolder.reset(stoppedExternally = false)
        }
    }
}
