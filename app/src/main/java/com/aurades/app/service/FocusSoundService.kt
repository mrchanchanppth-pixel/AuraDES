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
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.aurades.app.MainActivity
import com.aurades.app.R
import com.aurades.app.audio.AuraAudioEngine
import com.aurades.app.audio.ProceduralAmbientSynthesizer
import com.aurades.app.audio.SessionSource
import com.aurades.app.data.CustomFocusTrack
import com.aurades.app.data.FocusSoundOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight Foreground Service driving BOTH:
 * 1. Continuous warm procedural ambient AudioTrack synthesis (`Soft Rain`, `Deep Brown Noise`,
 *    `Ocean Waves`, `Night Breeze`), and
 * 2. User-uploaded custom audio looping via [MediaPlayer] (`MP3`/`WAV`/`M4A`/`OGG`/`FLAC`)
 *    synced with the Focus Sounds volume slider and cross-feature Conflict Guards.
 */
class FocusSoundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val synthesizer = ProceduralAmbientSynthesizer()
    private val playbackLock = Any()

    private var audioLoopJob: Job? = null
    private var balanceSyncJob: Job? = null

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var activeMediaPlayer: MediaPlayer? = null

    @Volatile
    private var attachedSessionId: Int = -1

    @Volatile
    private var useSoftwareBalanceFallback: Boolean = false

    private var currentSound: FocusSoundOption = FocusSoundOption.OFF
    private var currentCustomId: String? = null
    private var currentCustomName: String? = null
    private var currentCustomUri: String? = null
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
                    promoteToForeground(buildNotification(titleLabel(), playing = false))
                    stopPlaybackAndSelf(stoppedExternally = false)
                    return START_NOT_STICKY
                }
                startOrSwitchBuiltInSound(sound, volume)
            }

            ACTION_PLAY_CUSTOM -> {
                val id = intent.getStringExtra(EXTRA_CUSTOM_ID).orEmpty()
                val name = intent.getStringExtra(EXTRA_CUSTOM_NAME).orEmpty()
                val uri = intent.getStringExtra(EXTRA_CUSTOM_URI).orEmpty()
                val volume = intent.getIntExtra(EXTRA_VOLUME, volumePercent).coerceIn(0, 100)
                if (id.isBlank() || uri.isBlank()) {
                    promoteToForeground(buildNotification(titleLabel(), playing = false))
                    stopPlaybackAndSelf(stoppedExternally = false)
                    return START_NOT_STICKY
                }
                startCustomTrack(id, name.ifBlank { "Custom Audio" }, uri, volume)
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
                applyMediaPlayerVolumeLocked()
                if (hasSelectedAudio()) {
                    publishState(serviceRunning = true)
                }
            }

            ACTION_STOP -> {
                val fromNotification = intent.getBooleanExtra(EXTRA_FROM_NOTIFICATION, false)
                stopPlaybackAndSelf(stoppedExternally = fromNotification)
            }

            else -> {
                if (!hasSelectedAudio()) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!isPlaying) {
            stopPlaybackAndSelf(stoppedExternally = false)
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        stopAudioLoopAndReleaseAll()
        balanceSyncJob?.cancel()
        serviceScope.cancel()
        if (FocusSoundStateHolder.isServiceRunning()) {
            FocusSoundStateHolder.reset(stoppedExternally = false)
        }
        super.onDestroy()
    }

    private fun hasSelectedAudio(): Boolean =
        currentSound != FocusSoundOption.OFF || !currentCustomId.isNullOrBlank()

    private fun observeStereoBalance() {
        balanceSyncJob = serviceScope.launch {
            AuraAudioEngine.getInstance().stereoBalanceFlow.collect { normalizedBalance ->
                synthesizer.setSoftwareBalance(
                    if (useSoftwareBalanceFallback) normalizedBalance else 0f
                )
                applyMediaPlayerVolumeLocked(normalizedBalance)
            }
        }
    }

    private fun startOrSwitchBuiltInSound(sound: FocusSoundOption, volume: Int) {
        releaseMediaPlayerAndSession()
        currentCustomId = null
        currentCustomName = null
        currentCustomUri = null
        currentSound = sound
        volumePercent = volume
        isPlaying = true
        synthesizer.setMode(sound)
        synthesizer.setVolumePercent(volume)

        publishState(serviceRunning = true)
        promoteToForeground(buildNotification(titleLabel(), playing = true))

        if (audioLoopJob?.isActive != true) {
            startBuiltInAudioLoop()
        }
    }

    private fun startCustomTrack(id: String, name: String, uriString: String, volume: Int) {
        stopAudioLoopAndReleaseAll()
        currentSound = FocusSoundOption.OFF
        currentCustomId = id
        currentCustomName = name
        currentCustomUri = uriString
        volumePercent = volume
        isPlaying = true

        publishState(serviceRunning = true)
        promoteToForeground(buildNotification(titleLabel(), playing = true))

        val started = prepareAndStartMediaPlayer(uriString)
        if (!started) {
            stopPlaybackAndSelf(stoppedExternally = false)
        }
    }

    private fun togglePause() {
        if (!hasSelectedAudio()) {
            stopPlaybackAndSelf(stoppedExternally = false)
            return
        }
        if (isPlaying) {
            pausePlayback()
        } else {
            isPlaying = true
            if (!currentCustomId.isNullOrBlank() && !currentCustomUri.isNullOrBlank()) {
                val resumed = resumeOrStartMediaPlayer(currentCustomUri!!)
                if (!resumed) {
                    stopPlaybackAndSelf(stoppedExternally = false)
                    return
                }
            } else {
                synthesizer.resetFadeIn()
                synthesizer.setMode(currentSound)
                synthesizer.setVolumePercent(volumePercent)
                startBuiltInAudioLoop()
            }
            publishState(serviceRunning = true)
            updateNotification(titleLabel(), playing = true)
        }
    }

    private fun pausePlayback() {
        if (!isPlaying) return
        isPlaying = false

        val mp = synchronized(playbackLock) { activeMediaPlayer }
        if (mp != null) {
            try {
                if (mp.isPlaying) {
                    mp.pause()
                }
            } catch (_: IllegalStateException) {
                // Ignore if already paused/released
            }
        } else {
            stopBuiltInLoopAndReleaseTrack()
        }

        if (hasSelectedAudio()) {
            publishState(serviceRunning = true)
            updateNotification(titleLabel(), playing = false)
        }
    }

    private fun resumeOrStartMediaPlayer(uriString: String): Boolean {
        val existing = synchronized(playbackLock) { activeMediaPlayer }
        if (existing != null) {
            return try {
                applyMediaPlayerVolumeLocked()
                existing.start()
                true
            } catch (_: Exception) {
                prepareAndStartMediaPlayer(uriString)
            }
        }
        return prepareAndStartMediaPlayer(uriString)
    }

    private fun prepareAndStartMediaPlayer(uriString: String): Boolean {
        releaseMediaPlayerAndSession()
        return try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(applicationContext, Uri.parse(uriString))
                isLooping = true
                setOnErrorListener { _, _, _ ->
                    stopPlaybackAndSelf(stoppedExternally = false)
                    true
                }
                prepare()
            }

            val sessionId = try {
                mp.audioSessionId
            } catch (_: Exception) {
                -1
            }
            val engine = AuraAudioEngine.getInstance()
            val halAttached = if (sessionId > 0) {
                engine.attachAudioSession(
                    audioSessionId = sessionId,
                    packageName = applicationContext.packageName,
                    source = SessionSource.APP_INTERNAL
                )
            } else {
                false
            }
            useSoftwareBalanceFallback = !halAttached

            synchronized(playbackLock) {
                if (!isPlaying || currentCustomUri != uriString) {
                    if (halAttached) engine.detachAudioSession(sessionId)
                    releaseMediaPlayerSafely(mp)
                    return false
                }
                activeMediaPlayer = mp
                attachedSessionId = if (halAttached) sessionId else -1
            }
            applyMediaPlayerVolumeLocked()
            mp.start()
            true
        } catch (_: Exception) {
            releaseMediaPlayerAndSession()
            false
        }
    }

    private fun applyMediaPlayerVolumeLocked(
        balanceOverride: Float = AuraAudioEngine.getInstance().getNormalizedBalance()
    ) {
        val mp = synchronized(playbackLock) { activeMediaPlayer } ?: return
        val baseGain = ProceduralAmbientSynthesizer.perceptualVolumeGain(volumePercent)
        val bal = if (useSoftwareBalanceFallback) balanceOverride.coerceIn(-1f, 1f) else 0f
        val left = (baseGain * if (bal > 0f) (1f - bal) else 1f).coerceIn(0f, 1f)
        val right = (baseGain * if (bal < 0f) (1f + bal) else 1f).coerceIn(0f, 1f)
        try {
            mp.setVolume(left, right)
        } catch (_: IllegalStateException) {
            // Ignore if player released concurrently
        }
    }

    private fun startBuiltInAudioLoop() {
        stopBuiltInLoopAndReleaseTrack()
        synthesizer.resetFadeIn()

        audioLoopJob = serviceScope.launch(Dispatchers.IO) {
            val track = createStereoAudioTrack() ?: return@launch
            val sessionId = try {
                track.audioSessionId
            } catch (_: Exception) {
                -1
            }

            val engine = AuraAudioEngine.getInstance()
            val halAttached = engine.attachAudioSession(
                audioSessionId = sessionId,
                packageName = applicationContext.packageName,
                source = SessionSource.APP_INTERNAL
            )
            useSoftwareBalanceFallback = !halAttached
            synthesizer.setSoftwareBalance(
                if (useSoftwareBalanceFallback) engine.getNormalizedBalance() else 0f
            )

            synchronized(playbackLock) {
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
                // Click-free smooth fade-out when stopping/pausing naturally
                if (isActive && currentSound != FocusSoundOption.OFF) {
                    val fadeSamples = synthesizer.fadeOutIntoBuffer(pcmBuffer, CHUNK_FRAMES)
                    try {
                        track.write(pcmBuffer, 0, fadeSamples, AudioTrack.WRITE_NON_BLOCKING)
                    } catch (_: Exception) {
                        // Ignore during teardown
                    }
                }
            } catch (_: Exception) {
                // Exit cleanly if track is released concurrently during stop/pause
            } finally {
                releaseActiveTrackAndSession()
            }
        }
    }

    private fun stopBuiltInLoopAndReleaseTrack() {
        audioLoopJob?.cancel()
        audioLoopJob = null
        releaseActiveTrackAndSession()
    }

    private fun stopAudioLoopAndReleaseAll() {
        stopBuiltInLoopAndReleaseTrack()
        releaseMediaPlayerAndSession()
    }

    private fun stopPlaybackAndSelf(stoppedExternally: Boolean) {
        isPlaying = false
        currentSound = FocusSoundOption.OFF
        currentCustomId = null
        currentCustomName = null
        currentCustomUri = null
        synthesizer.setMode(FocusSoundOption.OFF)
        stopAudioLoopAndReleaseAll()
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
        val (trackToRelease, sessionToDetach) = synchronized(playbackLock) {
            val currentTrack = activeTrack
            val currentSession = if (activeMediaPlayer == null) attachedSessionId else -1
            activeTrack = null
            if (activeMediaPlayer == null) {
                attachedSessionId = -1
            }
            currentTrack to currentSession
        }
        if (sessionToDetach > 0) {
            AuraAudioEngine.getInstance().detachAudioSession(sessionToDetach)
        }
        if (trackToRelease != null) {
            releaseTrackSafely(trackToRelease)
        }
    }

    private fun releaseMediaPlayerAndSession() {
        val (mpToRelease, sessionToDetach) = synchronized(playbackLock) {
            val currentMp = activeMediaPlayer
            val currentSession = if (activeTrack == null) attachedSessionId else -1
            activeMediaPlayer = null
            if (activeTrack == null) {
                attachedSessionId = -1
            }
            currentMp to currentSession
        }
        if (sessionToDetach > 0) {
            AuraAudioEngine.getInstance().detachAudioSession(sessionToDetach)
        }
        if (mpToRelease != null) {
            releaseMediaPlayerSafely(mpToRelease)
        }
    }

    private fun releaseMediaPlayerSafely(mp: MediaPlayer) {
        try {
            if (mp.isPlaying) {
                mp.stop()
            }
        } catch (_: IllegalStateException) {
            // Ignore
        }
        try {
            mp.reset()
        } catch (_: Exception) {
            // Ignore
        }
        try {
            mp.release()
        } catch (_: Exception) {
            // Ignore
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
            stoppedExternally = false,
            customTrackId = currentCustomId,
            customTrackName = currentCustomName
        )
    }

    private fun titleLabel(): String {
        currentCustomName?.takeIf { it.isNotBlank() }?.let { return it }
        return when (currentSound) {
            FocusSoundOption.SOFT_RAIN -> "Soft Rain"
            FocusSoundOption.DEEP_BROWN_NOISE -> "Deep Brown Noise"
            FocusSoundOption.OCEAN_WAVES -> "Ocean Waves"
            FocusSoundOption.NIGHT_BREEZE -> "Night Breeze"
            FocusSoundOption.OFF -> "Focus Sounds"
        }
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Background Focus Sounds",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps AuraPod Pro ambient focus sounds playing quietly in the background."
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

    private fun updateNotification(soundTitle: String, playing: Boolean) {
        try {
            notificationManager.notify(NOTIFICATION_ID, buildNotification(soundTitle, playing))
        } catch (_: SecurityException) {
            // Android 13+ notification permission denied; playback still continues cleanly
        }
    }

    private fun buildNotification(soundTitle: String, playing: Boolean): Notification {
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
        const val ACTION_PLAY_CUSTOM = "com.aurades.app.action.FOCUS_SOUND_PLAY_CUSTOM"
        const val ACTION_TOGGLE_PAUSE = "com.aurades.app.action.FOCUS_SOUND_TOGGLE_PAUSE"
        const val ACTION_PAUSE = "com.aurades.app.action.FOCUS_SOUND_PAUSE"
        const val ACTION_SET_VOLUME = "com.aurades.app.action.FOCUS_SOUND_SET_VOLUME"
        const val ACTION_STOP = "com.aurades.app.action.FOCUS_SOUND_STOP"

        const val EXTRA_SOUND_ID = "extra_focus_sound_id"
        const val EXTRA_CUSTOM_ID = "extra_focus_custom_id"
        const val EXTRA_CUSTOM_NAME = "extra_focus_custom_name"
        const val EXTRA_CUSTOM_URI = "extra_focus_custom_uri"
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
                stoppedExternally = false,
                customTrackId = null,
                customTrackName = null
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

        fun playCustom(context: Context, track: CustomFocusTrack, volumePercent: Int) {
            val appContext = context.applicationContext
            FocusSoundStateHolder.update(
                sound = FocusSoundOption.OFF,
                isPlaying = true,
                volumePercent = volumePercent,
                isServiceRunning = true,
                stoppedExternally = false,
                customTrackId = track.id,
                customTrackName = track.displayName
            )

            val intent = Intent(appContext, FocusSoundService::class.java).apply {
                action = ACTION_PLAY_CUSTOM
                putExtra(EXTRA_CUSTOM_ID, track.id)
                putExtra(EXTRA_CUSTOM_NAME, track.displayName)
                putExtra(EXTRA_CUSTOM_URI, track.uriString)
                putExtra(EXTRA_VOLUME, volumePercent.coerceIn(0, 100))
            }
            try {
                ContextCompat.startForegroundService(appContext, intent)
            } catch (_: Exception) {
                FocusSoundStateHolder.reset(stoppedExternally = false)
            }
        }

        fun togglePause(
            context: Context,
            fallbackSound: FocusSoundOption,
            fallbackCustomTrack: CustomFocusTrack?,
            volumePercent: Int
        ) {
            val appContext = context.applicationContext
            if (!FocusSoundStateHolder.isServiceRunning()) {
                when {
                    fallbackCustomTrack != null -> playCustom(appContext, fallbackCustomTrack, volumePercent)
                    fallbackSound != FocusSoundOption.OFF -> play(appContext, fallbackSound, volumePercent)
                }
                return
            }
            val intent = Intent(appContext, FocusSoundService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            }
            try {
                appContext.startService(intent)
            } catch (_: Exception) {
                when {
                    fallbackCustomTrack != null -> playCustom(appContext, fallbackCustomTrack, volumePercent)
                    fallbackSound != FocusSoundOption.OFF -> play(appContext, fallbackSound, volumePercent)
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
