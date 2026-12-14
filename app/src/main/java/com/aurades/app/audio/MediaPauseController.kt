package com.aurades.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import kotlinx.coroutines.delay

/**
 * Reliably pauses active media playback across third-party apps (Spotify, YouTube, etc.)
 * using both standard MEDIA_PAUSE key events and a brief permanent AUDIOFOCUS_GAIN fallback.
 */
object MediaPauseController {

    private const val MEDIA_KEY_SETTLE_MS = 220L
    private const val AUDIO_FOCUS_HOLD_MS = 400L

    suspend fun pauseActiveMedia(context: Context) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return

        // 1. Dispatch standard KEYCODE_MEDIA_PAUSE (ACTION_DOWN + ACTION_UP)
        val eventTime = SystemClock.uptimeMillis()
        try {
            audioManager.dispatchMediaKeyEvent(
                KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0)
            )
            audioManager.dispatchMediaKeyEvent(
                KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0)
            )
        } catch (_: Exception) {
            // Proceed to AudioFocus fallback below
        }

        delay(MEDIA_KEY_SETTLE_MS)

        // 2. Request permanent AUDIOFOCUS_GAIN briefly and abandon it so stubborn players
        // receive AUDIOFOCUS_LOSS (permanent pause rather than transient duck/auto-resume)
        val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAcceptsDelayedFocusGain(false)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { /* Short-lived focus claim to pause playback */ }
            .build()

        val focusResult = try {
            audioManager.requestAudioFocus(focusRequest)
        } catch (_: Exception) {
            AudioManager.AUDIOFOCUS_REQUEST_FAILED
        }

        if (focusResult == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            delay(AUDIO_FOCUS_HOLD_MS)
            try {
                audioManager.abandonAudioFocusRequest(focusRequest)
            } catch (_: Exception) {
                // Ignore cleanup failure
            }
        }
    }
}
