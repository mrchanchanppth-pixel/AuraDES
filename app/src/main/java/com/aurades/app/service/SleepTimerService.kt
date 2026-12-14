package com.aurades.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.aurades.app.MainActivity
import com.aurades.app.R
import com.aurades.app.audio.MediaPauseController
import com.aurades.app.audio.SafeVolumeController
import com.aurades.app.data.PreferencesRepository
import com.aurades.app.data.SleepTimerPreset
import com.aurades.app.data.UtilityHelpers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.ceil

/**
 * Foreground Service managing the AuraPod Pro Sleep Timer countdown.
 *
 * Displays a low-priority silent ongoing notification with the live mm:ss countdown,
 * keeps Safe Volume Limiter synchronized while active, and pauses cross-app media
 * playback reliably when the timer reaches 00:00.
 */
class SleepTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var countdownJob: Job? = null

    private var currentPreset: SleepTimerPreset = SleepTimerPreset.OFF
    private var remainingSeconds: Int = 0
    private var isPaused: Boolean = false
    private var endElapsedRealtimeMs: Long = 0L

    private val notificationManager: NotificationManager by lazy {
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        syncSafeVolumeFromPrefs()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val preset = SleepTimerPreset.fromId(intent.getStringExtra(EXTRA_PRESET_ID))
                if (preset == SleepTimerPreset.OFF) {
                    promoteToForeground(buildNotification(0, paused = false))
                    cancelAndStop()
                    return START_NOT_STICKY
                }
                startNewTimer(preset)
            }

            ACTION_TOGGLE_PAUSE -> {
                togglePauseState()
            }

            ACTION_CANCEL -> {
                cancelAndStop()
            }

            else -> {
                if (currentPreset == SleepTimerPreset.OFF || remainingSeconds <= 0) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        countdownJob?.cancel()
        serviceScope.cancel()
        if (SleepTimerStateHolder.isServiceRunning()) {
            SleepTimerStateHolder.reset()
        }
        super.onDestroy()
    }

    private fun startNewTimer(preset: SleepTimerPreset) {
        countdownJob?.cancel()
        currentPreset = preset
        remainingSeconds = preset.totalSeconds
        isPaused = false
        endElapsedRealtimeMs = SystemClock.elapsedRealtime() + remainingSeconds * 1000L

        publishState(serviceRunning = true)
        promoteToForeground(buildNotification(remainingSeconds, paused = false))
        SafeVolumeController.getInstance(applicationContext).enforceIfNeeded(bypassRoutingCheck = false)
        startCountdownLoop()
    }

    private fun togglePauseState() {
        if (currentPreset == SleepTimerPreset.OFF || remainingSeconds <= 0) {
            cancelAndStop()
            return
        }

        if (!isPaused) {
            countdownJob?.cancel()
            remainingSeconds = computeRemainingSeconds().coerceAtLeast(1)
            isPaused = true
            publishState(serviceRunning = true)
            updateNotification(remainingSeconds, paused = true)
        } else {
            isPaused = false
            endElapsedRealtimeMs = SystemClock.elapsedRealtime() + remainingSeconds * 1000L
            publishState(serviceRunning = true)
            updateNotification(remainingSeconds, paused = false)
            startCountdownLoop()
        }
    }

    private fun startCountdownLoop() {
        countdownJob?.cancel()
        countdownJob = serviceScope.launch {
            while (isActive && !isPaused) {
                delay(TICK_POLL_INTERVAL_MS)
                if (isPaused || currentPreset == SleepTimerPreset.OFF) break

                val nextRemaining = computeRemainingSeconds()
                if (nextRemaining != remainingSeconds) {
                    remainingSeconds = nextRemaining
                    if (remainingSeconds <= 0) {
                        onTimerFinished()
                        break
                    } else {
                        publishState(serviceRunning = true)
                        updateNotification(remainingSeconds, paused = false)
                    }
                }
            }
        }
    }

    private suspend fun onTimerFinished() {
        countdownJob = null
        currentPreset = SleepTimerPreset.OFF
        remainingSeconds = 0
        isPaused = false

        FocusSoundService.pauseIfPlaying(applicationContext)
        MediaPauseController.pauseActiveMedia(applicationContext)

        SleepTimerStateHolder.reset()
        stopForegroundAndSelf()
    }

    private fun cancelAndStop() {
        countdownJob?.cancel()
        countdownJob = null
        currentPreset = SleepTimerPreset.OFF
        remainingSeconds = 0
        isPaused = false
        SleepTimerStateHolder.reset()
        stopForegroundAndSelf()
    }

    private fun computeRemainingSeconds(): Int {
        val remainingMs = endElapsedRealtimeMs - SystemClock.elapsedRealtime()
        if (remainingMs <= 0L) return 0
        return ceil(remainingMs / 1000.0).toInt().coerceAtLeast(0)
    }

    private fun publishState(serviceRunning: Boolean) {
        SleepTimerStateHolder.update(
            preset = currentPreset,
            remainingSeconds = remainingSeconds,
            isPaused = isPaused,
            isServiceRunning = serviceRunning
        )
    }

    private fun syncSafeVolumeFromPrefs() {
        serviceScope.launch {
            try {
                val prefs = PreferencesRepository(applicationContext).loadInitialPreferences()
                SafeVolumeController.getInstance(applicationContext).updateConfig(
                    enabled = prefs.safeVolumeEnabled,
                    limitPercent = prefs.safeVolumeLimit,
                    applyImmediately = false
                )
            } catch (_: Exception) {
                // Keep current controller configuration if DataStore read is interrupted
            }
        }
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Sleep Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Displays the active AuraPod Pro Sleep Timer countdown."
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

    private fun updateNotification(secondsLeft: Int, paused: Boolean) {
        try {
            notificationManager.notify(NOTIFICATION_ID, buildNotification(secondsLeft, paused))
        } catch (_: SecurityException) {
            // Android 13+ notification permission denied; countdown still runs silently
        }
    }

    private fun buildNotification(secondsLeft: Int, paused: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(this, SleepTimerService::class.java).apply {
            action = ACTION_CANCEL
        }
        val cancelPendingIntent = PendingIntent.getService(
            this,
            REQ_CANCEL_TIMER,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val formatted = UtilityHelpers.formatCountdown(secondsLeft)
        val contentText = if (paused) {
            "Paused • $formatted remaining"
        } else {
            "Audio will pause in $formatted"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sleep_timer)
            .setContentTitle("AuraPod Pro • Sleep Timer")
            .setContentText(contentText)
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .addAction(0, "Cancel", cancelPendingIntent)
            .build()
    }

    private fun stopForegroundAndSelf() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
            // Ignore if not currently in foreground
        }
        stopSelf()
    }

    companion object {
        private const val CHANNEL_ID = "aurapod_sleep_timer"
        private const val NOTIFICATION_ID = 4102
        private const val REQ_OPEN_APP = 101
        private const val REQ_CANCEL_TIMER = 102
        private const val TICK_POLL_INTERVAL_MS = 250L

        const val ACTION_START = "com.aurades.app.action.SLEEP_TIMER_START"
        const val ACTION_TOGGLE_PAUSE = "com.aurades.app.action.SLEEP_TIMER_TOGGLE_PAUSE"
        const val ACTION_CANCEL = "com.aurades.app.action.SLEEP_TIMER_CANCEL"
        const val EXTRA_PRESET_ID = "extra_sleep_timer_preset_id"

        fun start(context: Context, preset: SleepTimerPreset) {
            val appContext = context.applicationContext
            if (preset == SleepTimerPreset.OFF) {
                cancel(appContext)
                return
            }

            SleepTimerStateHolder.update(
                preset = preset,
                remainingSeconds = preset.totalSeconds,
                isPaused = false,
                isServiceRunning = true
            )

            val intent = Intent(appContext, SleepTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PRESET_ID, preset.id)
            }
            try {
                ContextCompat.startForegroundService(appContext, intent)
            } catch (_: Exception) {
                SleepTimerStateHolder.reset()
            }
        }

        fun togglePause(context: Context) {
            if (!SleepTimerStateHolder.isServiceRunning()) return
            val appContext = context.applicationContext
            val intent = Intent(appContext, SleepTimerService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            }
            try {
                appContext.startService(intent)
            } catch (_: Exception) {
                // Ignore if service already stopped
            }
        }

        fun cancel(context: Context) {
            val appContext = context.applicationContext
            if (SleepTimerStateHolder.isServiceRunning()) {
                val intent = Intent(appContext, SleepTimerService::class.java).apply {
                    action = ACTION_CANCEL
                }
                try {
                    appContext.startService(intent)
                } catch (_: Exception) {
                    appContext.stopService(Intent(appContext, SleepTimerService::class.java))
                }
            }
            SleepTimerStateHolder.reset()
        }
    }
}
