package com.aurades.app.audio

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Virtualizer
import com.aurades.app.data.SoundMode
import com.aurades.app.data.UtilityHelpers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Reusable process-wide Android DSP manager built around API 28+ [DynamicsProcessing] and [Virtualizer].
 *
 * Shares a single Android 15-safe 10-band Pre-EQ + 3-band MBC + Output Limiter [DynamicsProcessing]
 * instance per audio session so Stage 2 (Stereo Balance L/R inputGain) and Stage 3 (Sub-Bass,
 * Vocal Clarity, Sound Modes, 3D Surround Width) operate atomically without conflicting effects.
 */
class AuraAudioEngine private constructor() {

    private data class SessionEffects(
        val dynamicsProcessing: DynamicsProcessing?,
        val virtualizer: Virtualizer?
    )

    private val lock = Any()
    private val sessionsById = LinkedHashMap<Int, SessionEffects>()

    @Volatile
    private var normalizedBalance: Float = 0f

    @Volatile
    private var activeProfile: AuraDspProfile = AuraDspTuning.resolveProfile(
        soundMode = SoundMode.AI_ADAPTIVE,
        subBassPercent = 85,
        surroundPercent = 75,
        vocalPercent = 62
    )

    private val _stereoBalanceFlow = MutableStateFlow(0f)
    val stereoBalanceFlow: StateFlow<Float> = _stereoBalanceFlow.asStateFlow()

    /**
     * Applies Stage 2 Stereo Balance across global session 0 and all attached media sessions
     * without disturbing the active 10-band EQ, 3-band MBC, Output Limiter, or Virtualizer.
     * Range: -1.0f (Full Left) .. 0.0f (Center) .. +1.0f (Full Right).
     */
    fun setStereoBalance(balance: Float) {
        val clamped = balance.coerceIn(-1f, 1f)
        val clean = if (abs(clamped) < 0.001f) 0f else clamped

        synchronized(lock) {
            normalizedBalance = clean
            _stereoBalanceFlow.value = clean
            ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION)
            applyStateToAllSessionsLocked()
        }
    }

    fun getNormalizedBalance(): Float = normalizedBalance

    /**
     * Applies Stage 3 real-time Sound Mode & Tuning DSP (10-band Pre-EQ, 3-band MBC, Output Limiter,
     * and Virtualizer) across global session 0 and all attached media sessions while strictly preserving
     * Stage 2 Stereo Balance channel gains.
     */
    fun applySoundTuning(
        soundMode: SoundMode,
        subBassPercent: Int,
        surroundPercent: Int,
        vocalPercent: Int
    ) {
        val resolved = AuraDspTuning.resolveProfile(
            soundMode = soundMode,
            subBassPercent = subBassPercent,
            surroundPercent = surroundPercent,
            vocalPercent = vocalPercent
        )
        synchronized(lock) {
            activeProfile = resolved
            ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION)
            applyStateToAllSessionsLocked()
        }
    }

    fun getCurrentProfile(): AuraDspProfile = activeProfile

    /**
     * Attaches the shared [DynamicsProcessing] + [Virtualizer] stack to a media or app-owned
     * audio session (Spotify, YouTube, FocusSoundService, etc.).
     * Returns true if [DynamicsProcessing] attached cleanly on that session.
     */
    fun attachAudioSession(audioSessionId: Int): Boolean {
        if (audioSessionId < 0) return false
        synchronized(lock) {
            val bundle = ensureSessionLocked(audioSessionId)
            if (bundle != null) {
                applyStateToSessionBundle(bundle)
            }
            return bundle?.dynamicsProcessing != null
        }
    }

    /**
     * Detaches and cleanly releases effects when a third-party or app audio session closes.
     * Global output mix session 0 stays managed as fallback for apps without session broadcasts.
     */
    fun detachAudioSession(audioSessionId: Int) {
        if (audioSessionId == GLOBAL_OUTPUT_MIX_SESSION) return
        synchronized(lock) {
            val removed = sessionsById.remove(audioSessionId) ?: return
            releaseSessionEffectsSafely(removed)
        }
    }

    /**
     * Ensures global output mix session 0 is attached and active (for TikTok, browsers, etc.).
     */
    fun ensureGlobalSessionActive() {
        verifyAndHealActiveSessions()
    }

    /**
     * DSP Watchdog: verifies `dynamicsProcessing.enabled == true` and `hasControl() == true`
     * (plus Virtualizer health when surround is active) across Global Session 0 and all tracked
     * media sessions. If Android 15 / Funtouch OS silently revoked control, cleanly releases and
     * re-attaches fresh DynamicsProcessing + Virtualizer handles so AirPods Pro 3 DSP never drops.
     */
    fun verifyAndHealActiveSessions() {
        synchronized(lock) {
            if (!sessionsById.containsKey(GLOBAL_OUTPUT_MIX_SESSION)) {
                ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION)
            }

            val virtualizerExpected = activeProfile.virtualizerStrength > 0
            val sessionsToHeal = mutableListOf<Int>()

            for ((sessionId, bundle) in sessionsById) {
                val dp = bundle.dynamicsProcessing
                val virt = bundle.virtualizer

                val dpEnabled = try {
                    dp?.enabled == true
                } catch (_: Exception) {
                    false
                }
                val dpHasControl = try {
                    dp?.hasControl() == true
                } catch (_: Exception) {
                    false
                }
                val virtEnabled = try {
                    virt?.enabled == true
                } catch (_: Exception) {
                    false
                }
                val virtHasControl = try {
                    virt?.hasControl() == true
                } catch (_: Exception) {
                    false
                }

                if (needsWatchdogReattach(
                        dpExists = dp != null,
                        dpEnabled = dpEnabled,
                        dpHasControl = dpHasControl,
                        virtualizerExpected = virtualizerExpected,
                        virtualizerExists = virt != null,
                        virtualizerEnabled = virtEnabled,
                        virtualizerHasControl = virtHasControl
                    )
                ) {
                    sessionsToHeal.add(sessionId)
                }
            }

            for (sessionId in sessionsToHeal) {
                sessionsById.remove(sessionId)?.let { releaseSessionEffectsSafely(it) }
                ensureSessionLocked(sessionId)?.let { applyStateToSessionBundle(it) }
            }
        }
    }

    /**
     * Releases and cleanly re-attaches all active session effects after Bluetooth audio route switches
     * (e.g., Speaker <-> Monster Aura Fit D02 A2DP on Android 15 / Funtouch OS 15).
     */
    fun reattachAllSessions() {
        synchronized(lock) {
            val trackedSessionIds = sessionsById.keys.toList().ifEmpty {
                listOf(GLOBAL_OUTPUT_MIX_SESSION)
            }
            for (effects in sessionsById.values) {
                releaseSessionEffectsSafely(effects)
            }
            sessionsById.clear()

            for (sessionId in trackedSessionIds) {
                ensureSessionLocked(sessionId)?.let { applyStateToSessionBundle(it) }
            }
        }
    }

    /**
     * Exposes the shared [DynamicsProcessing] instance for a session if needed by callers.
     */
    fun getOrCreateDynamicsProcessing(audioSessionId: Int = GLOBAL_OUTPUT_MIX_SESSION): DynamicsProcessing? {
        if (audioSessionId < 0) return null
        synchronized(lock) {
            return ensureSessionLocked(audioSessionId)?.dynamicsProcessing
        }
    }

    private fun ensureSessionLocked(audioSessionId: Int): SessionEffects? {
        sessionsById[audioSessionId]?.let { existing ->
            if (existing.dynamicsProcessing != null || existing.virtualizer != null) {
                return existing
            }
            sessionsById.remove(audioSessionId)
        }

        val dp = createDynamicsProcessingSafely(audioSessionId)
        val virt = createVirtualizerSafely(audioSessionId)
        if (dp == null && virt == null) return null

        val bundle = SessionEffects(dynamicsProcessing = dp, virtualizer = virt)
        sessionsById[audioSessionId] = bundle
        applyStateToSessionBundle(bundle)
        return bundle
    }

    private fun applyStateToAllSessionsLocked() {
        val brokenSessions = mutableListOf<Int>()
        for ((sessionId, bundle) in sessionsById) {
            val ok = applyStateToSessionBundle(bundle)
            if (!ok) {
                brokenSessions.add(sessionId)
            }
        }
        brokenSessions.forEach { sessionId ->
            sessionsById.remove(sessionId)?.let { releaseSessionEffectsSafely(it) }
            if (sessionId == GLOBAL_OUTPUT_MIX_SESSION) {
                ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION)
            }
        }
    }

    private fun applyStateToSessionBundle(bundle: SessionEffects): Boolean {
        val dpOk = bundle.dynamicsProcessing?.let { applyDynamicsProcessing(it, activeProfile, normalizedBalance) }
            ?: true
        bundle.virtualizer?.let { applyVirtualizer(it, activeProfile.virtualizerStrength) }
        return dpOk
    }

    private fun createDynamicsProcessingSafely(audioSessionId: Int): DynamicsProcessing? {
        return try {
            val config = buildSharedConfig(activeProfile)
            DynamicsProcessing(0, audioSessionId, config)
        } catch (_: RuntimeException) {
            null
        } catch (_: UnsupportedOperationException) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun createVirtualizerSafely(audioSessionId: Int): Virtualizer? {
        return try {
            Virtualizer(0, audioSessionId)
        } catch (_: RuntimeException) {
            null
        } catch (_: UnsupportedOperationException) {
            null
        }
    }

    private fun buildSharedConfig(profile: AuraDspProfile): DynamicsProcessing.Config {
        val preEq = buildPreEqStage(profile)
        val mbc = buildMbcStage(profile)
        val limiter = buildLimiterStage(profile.limiter)

        return DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            STEREO_CHANNEL_COUNT,
            true,
            AuraDspTuning.EQ_BAND_COUNT,
            true,
            AuraDspTuning.MBC_BAND_COUNT,
            false,
            0,
            true
        )
            .setPreEqAllChannelsTo(preEq)
            .setMbcAllChannelsTo(mbc)
            .setLimiterAllChannelsTo(limiter)
            .build()
    }

    private fun applyDynamicsProcessing(
        dp: DynamicsProcessing,
        profile: AuraDspProfile,
        balance: Float
    ): Boolean {
        return try {
            dp.enabled = true

            // 1. Preserve Stage 2 Stereo Balance per-channel input gain (0 = Left, 1 = Right)
            if (abs(balance) < 0.001f) {
                dp.setInputGainAllChannelsTo(0f)
            } else {
                val (leftDb, rightDb) = UtilityHelpers.calculateStereoBalanceGainsDb(balance)
                dp.setInputGainbyChannel(CHANNEL_LEFT, leftDb)
                dp.setInputGainbyChannel(CHANNEL_RIGHT, rightDb)
            }

            // 2. Apply 10-band Pre-EQ tuned for Monster Aura Fit D02
            dp.setPreEqAllChannelsTo(buildPreEqStage(profile))

            // 3. Apply 3-band Multi-Band Compressor (Low / Mid / High)
            dp.setMbcAllChannelsTo(buildMbcStage(profile))

            // 4. Apply Output Limiter (-0.5 dB threshold, 10:1 ratio) to prevent 13mm driver clipping
            dp.setLimiterAllChannelsTo(buildLimiterStage(profile.limiter))

            // 5. Explicitly re-verify DynamicsProcessing remains enabled after config updates
            dp.enabled = true
            if (!dp.enabled) {
                dp.enabled = true
            }
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun applyVirtualizer(virtualizer: Virtualizer, strength: Int) {
        try {
            val clamped = strength.coerceIn(0, AuraDspTuning.MAX_VIRTUALIZER_STRENGTH)
            if (clamped <= 0) {
                virtualizer.enabled = false
            } else {
                if (virtualizer.strengthSupported) {
                    virtualizer.setStrength(clamped.toShort())
                }
                // Explicitly re-verify Virtualizer stays enabled after strength updates
                virtualizer.enabled = true
                if (!virtualizer.enabled) {
                    virtualizer.enabled = true
                }
            }
        } catch (_: RuntimeException) {
            // Gracefully ignore OEM Virtualizer quirks on Android 15
        } catch (_: UnsupportedOperationException) {
            // Gracefully ignore if Virtualizer strength unsupported
        }
    }

    private fun buildPreEqStage(profile: AuraDspProfile): DynamicsProcessing.Eq {
        val eq = DynamicsProcessing.Eq(true, profile.preEqEnabled, AuraDspTuning.EQ_BAND_COUNT)
        for (bandIdx in 0 until AuraDspTuning.EQ_BAND_COUNT) {
            val cutoffHz = AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ[bandIdx]
            val gainDb = profile.preEqGainsDb.getOrElse(bandIdx) { 0f }
                .coerceIn(AuraDspTuning.MIN_EQ_GAIN_DB, AuraDspTuning.MAX_EQ_GAIN_DB)
            eq.setBand(bandIdx, DynamicsProcessing.EqBand(true, cutoffHz, gainDb))
        }
        return eq
    }

    private fun buildMbcStage(profile: AuraDspProfile): DynamicsProcessing.Mbc {
        val mbc = DynamicsProcessing.Mbc(true, profile.mbcEnabled, AuraDspTuning.MBC_BAND_COUNT)
        for (bandIdx in 0 until AuraDspTuning.MBC_BAND_COUNT) {
            val spec = profile.mbcBands.getOrElse(bandIdx) { AuraDspTuning.DEFAULT_MBC_BANDS[bandIdx] }
            mbc.setBand(
                bandIdx,
                DynamicsProcessing.MbcBand(
                    spec.enabled && profile.mbcEnabled,
                    spec.cutoffFrequencyHz,
                    spec.attackTimeMs,
                    spec.releaseTimeMs,
                    spec.ratio,
                    spec.thresholdDb,
                    spec.kneeWidthDb,
                    spec.noiseGateThresholdDb,
                    spec.expanderRatio,
                    spec.preGainDb,
                    spec.postGainDb
                )
            )
        }
        return mbc
    }

    private fun buildLimiterStage(spec: LimiterSpec): DynamicsProcessing.Limiter {
        return DynamicsProcessing.Limiter(
            true,
            spec.enabled,
            spec.linkGroup,
            spec.attackTimeMs,
            spec.releaseTimeMs,
            spec.ratio,
            spec.thresholdDb,
            spec.postGainDb
        )
    }

    @Suppress("DEPRECATION")
    private fun releaseSessionEffectsSafely(bundle: SessionEffects) {
        bundle.dynamicsProcessing?.let { dp ->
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
        bundle.virtualizer?.let { virt ->
            try {
                virt.enabled = false
            } catch (_: Exception) {
                // Ignore
            }
            try {
                virt.release()
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    companion object {
        const val GLOBAL_OUTPUT_MIX_SESSION = 0
        private const val STEREO_CHANNEL_COUNT = 2
        private const val CHANNEL_LEFT = 0
        private const val CHANNEL_RIGHT = 1

        @Volatile
        private var instance: AuraAudioEngine? = null

        fun getInstance(): AuraAudioEngine {
            return instance ?: synchronized(this) {
                instance ?: AuraAudioEngine().also { instance = it }
            }
        }

        /**
         * Pure, unit-testable watchdog health check deciding whether an audio session's DSP
         * effects need clean release + re-attachment.
         */
        fun needsWatchdogReattach(
            dpExists: Boolean,
            dpEnabled: Boolean,
            dpHasControl: Boolean,
            virtualizerExpected: Boolean,
            virtualizerExists: Boolean,
            virtualizerEnabled: Boolean,
            virtualizerHasControl: Boolean = true
        ): Boolean {
            if (!dpExists || !dpEnabled || !dpHasControl) return true
            if (virtualizerExpected && virtualizerExists && (!virtualizerEnabled || !virtualizerHasControl)) {
                return true
            }
            return false
        }
    }
}
