package com.aurades.app.audio

import android.media.audiofx.DynamicsProcessing
import com.aurades.app.data.UtilityHelpers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Reusable process-wide Android DSP manager built around API 28+ [DynamicsProcessing].
 *
 * Stage 2 uses channel input gain (channel 0 = Left, channel 1 = Right) for smooth Stereo Balance,
 * while pre-allocating a neutral 5-band Pre-EQ and Limiter layout so Stage 3 (Sub-Bass, 3D Spatial,
 * Vocal Clarity) can share the exact same DynamicsProcessing instance per session without conflicts.
 */
class AuraAudioEngine private constructor() {

    private val lock = Any()
    private val effectsBySession = LinkedHashMap<Int, DynamicsProcessing>()

    @Volatile
    private var normalizedBalance: Float = 0f

    private val _stereoBalanceFlow = MutableStateFlow(0f)
    val stereoBalanceFlow: StateFlow<Float> = _stereoBalanceFlow.asStateFlow()

    /**
     * Applies Stereo Balance across global session 0 (external media playback) and any attached
     * app-owned audio sessions. Range: -1.0f (Full Left) .. 0.0f (Center) .. +1.0f (Full Right).
     */
    fun setStereoBalance(balance: Float) {
        val clamped = balance.coerceIn(-1f, 1f)
        val clean = if (abs(clamped) < 0.001f) 0f else clamped

        synchronized(lock) {
            normalizedBalance = clean
            _stereoBalanceFlow.value = clean

            // Lazily ensure global output mix session 0 is attached when balance is configured
            ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION)
            applyBalanceToAllSessionsLocked()
        }
    }

    fun getNormalizedBalance(): Float = normalizedBalance

    /**
     * Attaches a shared [DynamicsProcessing] instance to an app-owned audio session
     * (e.g., FocusSoundService's AudioTrack). Returns true if DynamicsProcessing attached
     * successfully so callers know whether HAL-level balance is active for that session.
     */
    fun attachAudioSession(audioSessionId: Int): Boolean {
        if (audioSessionId < 0) return false
        synchronized(lock) {
            val dp = ensureSessionLocked(audioSessionId) ?: return false
            applyBalanceToEffect(dp, normalizedBalance)
            return true
        }
    }

    /**
     * Detaches and releases a per-session [DynamicsProcessing] instance when its AudioTrack stops.
     * Global session 0 is kept managed by [AuraAudioEngine] for system-wide media balance.
     */
    fun detachAudioSession(audioSessionId: Int) {
        if (audioSessionId == GLOBAL_OUTPUT_MIX_SESSION) return
        synchronized(lock) {
            val removed = effectsBySession.remove(audioSessionId) ?: return
            releaseEffectSafely(removed)
        }
    }

    /**
     * Exposes the shared [DynamicsProcessing] instance for a session so Stage 3 tuning controls
     * can configure Pre-EQ / Limiter on the same effect without creating conflicting instances.
     */
    fun getOrCreateDynamicsProcessing(audioSessionId: Int = GLOBAL_OUTPUT_MIX_SESSION): DynamicsProcessing? {
        if (audioSessionId < 0) return null
        synchronized(lock) {
            return ensureSessionLocked(audioSessionId)
        }
    }

    private fun ensureSessionLocked(audioSessionId: Int): DynamicsProcessing? {
        effectsBySession[audioSessionId]?.let { existing ->
            return existing
        }
        return try {
            val config = buildSharedConfig()
            val dp = DynamicsProcessing(0, audioSessionId, config)
            effectsBySession[audioSessionId] = dp
            applyBalanceToEffect(dp, normalizedBalance)
            dp
        } catch (_: RuntimeException) {
            null
        } catch (_: UnsupportedOperationException) {
            null
        }
    }

    private fun applyBalanceToAllSessionsLocked() {
        val brokenSessions = mutableListOf<Int>()
        for ((sessionId, effect) in effectsBySession) {
            val ok = applyBalanceToEffect(effect, normalizedBalance)
            if (!ok) {
                brokenSessions.add(sessionId)
            }
        }
        brokenSessions.forEach { sessionId ->
            effectsBySession.remove(sessionId)?.let { releaseEffectSafely(it) }
        }
    }

    private fun applyBalanceToEffect(dp: DynamicsProcessing, balance: Float): Boolean {
        return try {
            if (abs(balance) < 0.001f) {
                dp.setInputGainAllChannelsTo(0f)
                dp.enabled = false
            } else {
                val (leftDb, rightDb) = UtilityHelpers.calculateStereoBalanceGainsDb(balance)
                dp.enabled = true
                dp.setInputGainbyChannel(CHANNEL_LEFT, leftDb)
                dp.setInputGainbyChannel(CHANNEL_RIGHT, rightDb)
            }
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun buildSharedConfig(): DynamicsProcessing.Config {
        return DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            STEREO_CHANNEL_COUNT,
            true,
            STAGE3_PRE_EQ_BAND_COUNT,
            false,
            0,
            false,
            0,
            true
        ).build()
    }

    private fun releaseEffectSafely(dp: DynamicsProcessing) {
        try {
            dp.setInputGainAllChannelsTo(0f)
            dp.enabled = false
        } catch (_: Exception) {
            // Ignore cleanup errors
        }
        try {
            dp.release()
        } catch (_: Exception) {
            // Ignore
        }
    }

    companion object {
        const val GLOBAL_OUTPUT_MIX_SESSION = 0
        private const val STEREO_CHANNEL_COUNT = 2
        private const val CHANNEL_LEFT = 0
        private const val CHANNEL_RIGHT = 1
        private const val STAGE3_PRE_EQ_BAND_COUNT = 5

        @Volatile
        private var instance: AuraAudioEngine? = null

        fun getInstance(): AuraAudioEngine {
            return instance ?: synchronized(this) {
                instance ?: AuraAudioEngine().also { instance = it }
            }
        }
    }
}
