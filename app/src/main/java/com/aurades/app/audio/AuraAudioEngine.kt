package com.aurades.app.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import com.aurades.app.data.SoundMode
import com.aurades.app.data.UtilityHelpers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Holds the active Android AudioEffect stack attached to a single audio session (either Global
 * Output Mix session `0` for YouTube/TikTok/Telegram/Browsers, or a dedicated media session such
 * as Spotify).
 *
 * Uses primary 10-band [DynamicsProcessing] + [Virtualizer] when permitted by the HAL, and falls
 * back gracefully to [Equalizer] + [BassBoost] + [Virtualizer] if OEM Android 15 denies
 * [DynamicsProcessing] creation or control on Global Session `0`.
 */
class SessionDspHolder(
    val audioSessionId: Int,
    val dynamicsProcessing: DynamicsProcessing? = null,
    val virtualizer: Virtualizer? = null,
    val fallbackEqualizer: Equalizer? = null,
    val fallbackBassBoost: BassBoost? = null
) {
    val isUsingLegacyFallback: Boolean
        get() = dynamicsProcessing == null && (fallbackEqualizer != null || fallbackBassBoost != null)

    val hasAnyEffect: Boolean
        get() = dynamicsProcessing != null ||
            virtualizer != null ||
            fallbackEqualizer != null ||
            fallbackBassBoost != null
}

/**
 * Thread-safe multi-session registry backed by [ConcurrentHashMap] guaranteeing that attaching or
 * detaching a third-party app's audio session (e.g., Spotify) NEVER removes, detaches, or
 * overwrites Global Output Mix session `0`.
 */
class MultiSessionRegistry<T : Any> {
    private val map = ConcurrentHashMap<Int, T>()

    fun get(sessionId: Int): T? = map[sessionId]

    fun contains(sessionId: Int): Boolean = map.containsKey(sessionId)

    /**
     * Inserts or replaces the holder for [sessionId], returning any previous holder for that exact
     * session ID so the caller can release it. Other sessions (including session `0`) are untouched.
     */
    fun put(sessionId: Int, holder: T): T? = map.put(sessionId, holder)

    /**
     * Removes a dedicated player session. Strictly refuses to detach Global Session `0` (`null`).
     */
    fun detachNonGlobal(sessionId: Int): T? {
        if (sessionId == GLOBAL_OUTPUT_MIX_SESSION) return null
        return map.remove(sessionId)
    }

    /**
     * Removes any session (including session `0`) strictly for internal healing / full re-attach.
     */
    fun removeForReattach(sessionId: Int): T? = map.remove(sessionId)

    fun sessionIdsSnapshot(): List<Int> = map.keys.toList()

    fun entriesSnapshot(): List<Pair<Int, T>> = map.entries.map { it.key to it.value }

    fun clearAndDrain(): List<T> {
        val drained = ArrayList<T>(map.size)
        val iterator = map.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            drained.add(entry.value)
            iterator.remove()
        }
        return drained
    }

    fun size(): Int = map.size

    companion object {
        const val GLOBAL_OUTPUT_MIX_SESSION = 0
    }
}

/**
 * Reusable process-wide Android multi-session DSP manager built around API 28+ [DynamicsProcessing]
 * and [Virtualizer], with an automatic [Equalizer] + [BassBoost] + [Virtualizer] fallback stack on
 * Global Output Mix (`audioSessionId = 0`) when OEM Android 15 restricts `DynamicsProcessing(0)`.
 *
 * Shares a single Android 15-safe 10-band Pre-EQ + 3-band MBC + Output Limiter [DynamicsProcessing]
 * per session so Stage 2 (Stereo Balance L/R inputGain) and Stage 3 (Sub-Bass, Vocal Clarity,
 * Sound Modes, 3D Surround Width) operate atomically across Spotify, YouTube, TikTok, Telegram,
 * and Browsers simultaneously.
 */
class AuraAudioEngine private constructor() {

    private val lifecycleLock = Any()
    private val sessionsRegistry = MultiSessionRegistry<SessionDspHolder>()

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
     * Applies Stage 2 Stereo Balance across Global Session `0` and all attached media sessions
     * simultaneously without disturbing active 10-band EQ, 3-band MBC, Output Limiter, or Virtualizer.
     * Range: -1.0f (Full Left) .. 0.0f (Center) .. +1.0f (Full Right).
     */
    fun setStereoBalance(balance: Float) {
        val clamped = balance.coerceIn(-1f, 1f)
        val clean = if (abs(clamped) < 0.001f) 0f else clamped

        synchronized(lifecycleLock) {
            normalizedBalance = clean
            _stereoBalanceFlow.value = clean
            ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION)
            applyStateToAllSessionsLocked()
        }
    }

    fun getNormalizedBalance(): Float = normalizedBalance

    /**
     * Applies Stage 3 real-time Sound Mode & Tuning DSP (10-band Pre-EQ, 3-band MBC, Output Limiter,
     * Virtualizer, and Global Mix fallback EQ/BassBoost if active) across Global Session `0` and all
     * attached media sessions simultaneously while preserving Stage 2 Stereo Balance channel gains.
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
        synchronized(lifecycleLock) {
            activeProfile = resolved
            ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION)
            applyStateToAllSessionsLocked()
        }
    }

    fun getCurrentProfile(): AuraDspProfile = activeProfile

    fun getTrackedSessionIds(): Set<Int> = sessionsRegistry.sessionIdsSnapshot().toSet()

    fun isGlobalSessionUsingFallback(): Boolean =
        sessionsRegistry.get(GLOBAL_OUTPUT_MIX_SESSION)?.isUsingLegacyFallback == true

    /**
     * Attaches DSP effects to a dedicated media or app-owned audio session (Spotify, FocusSoundService,
     * etc.) inside the multi-session [ConcurrentHashMap] WITHOUT ever detaching or overwriting Global
     * Output Mix session `0`.
     * Returns true if [DynamicsProcessing] attached cleanly on that session.
     */
    fun attachAudioSession(audioSessionId: Int): Boolean {
        if (audioSessionId < 0) return false
        synchronized(lifecycleLock) {
            // Always keep Global Session 0 permanently active alongside dedicated player sessions
            ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION)
            val holder = ensureSessionLocked(audioSessionId)
            if (holder != null) {
                applyStateToHolder(holder)
            }
            return holder?.dynamicsProcessing != null
        }
    }

    /**
     * Detaches and cleanly releases effects when a third-party or app audio session closes.
     * Global Output Mix session `0` is NEVER detached so YouTube, TikTok, Telegram, and Browsers
     * remain processed continuously.
     */
    fun detachAudioSession(audioSessionId: Int) {
        if (audioSessionId == GLOBAL_OUTPUT_MIX_SESSION) return
        synchronized(lifecycleLock) {
            val removed = sessionsRegistry.detachNonGlobal(audioSessionId) ?: return
            releaseHolderSafely(removed)
        }
    }

    /**
     * Ensures Global Output Mix session `0` is attached and healthy (for YouTube, TikTok, Telegram,
     * Chrome, and any player that does not broadcast audio effect control sessions).
     */
    fun ensureGlobalSessionActive() {
        verifyAndHealActiveSessions()
    }

    /**
     * Invoked when Android's AudioPlaybackCallback detects playback transitioning from idle to active
     * (e.g. YouTube/TikTok/Telegram/Browser starts playing on Bluetooth A2DP). Verifies control on
     * Global Session `0` + all tracked sessions, healing or engaging fallback if revoked, and
     * re-applies the active tuning and Stereo Balance across the entire session map.
     */
    fun onPlaybackStarted() {
        synchronized(lifecycleLock) {
            verifyAndHealActiveSessionsLocked()
            applyStateToAllSessionsLocked()
        }
    }

    /**
     * DSP Watchdog: verifies `enabled == true` and `hasControl() == true` on `DynamicsProcessing`
     * (or `Equalizer` in fallback mode) and active `Virtualizer` across Global Session `0` and all
     * tracked media sessions. If Android 15 / Funtouch OS silently revoked control, cleanly releases
     * and re-attaches fresh handles (automatically engaging the Global Mix Equalizer + BassBoost +
     * Virtualizer fallback if `DynamicsProcessing(0)` is blocked by the OEM HAL).
     */
    fun verifyAndHealActiveSessions() {
        synchronized(lifecycleLock) {
            verifyAndHealActiveSessionsLocked()
        }
    }

    private fun verifyAndHealActiveSessionsLocked() {
        if (!sessionsRegistry.contains(GLOBAL_OUTPUT_MIX_SESSION)) {
            ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION)
        }

        val virtualizerExpected = activeProfile.virtualizerStrength > 0
        val sessionsToHeal = mutableListOf<Int>()

        for ((sessionId, holder) in sessionsRegistry.entriesSnapshot()) {
            val dp = holder.dynamicsProcessing
            val virt = holder.virtualizer
            val eq = holder.fallbackEqualizer

            val dpEnabled = safeAudioFxFlag { dp?.enabled == true }
            val dpHasControl = safeAudioFxFlag { dp?.hasControl() == true }
            val virtEnabled = safeAudioFxFlag { virt?.enabled == true }
            val virtHasControl = safeAudioFxFlag { virt?.hasControl() == true }
            val eqEnabled = safeAudioFxFlag { eq?.enabled == true }
            val eqHasControl = safeAudioFxFlag { eq?.hasControl() == true }

            if (needsWatchdogReattach(
                    dpExists = dp != null,
                    dpEnabled = dpEnabled,
                    dpHasControl = dpHasControl,
                    virtualizerExpected = virtualizerExpected,
                    virtualizerExists = virt != null,
                    virtualizerEnabled = virtEnabled,
                    virtualizerHasControl = virtHasControl,
                    usingLegacyFallback = holder.isUsingLegacyFallback,
                    fallbackEqExists = eq != null,
                    fallbackEqEnabled = eqEnabled,
                    fallbackEqHasControl = eqHasControl
                )
            ) {
                sessionsToHeal.add(sessionId)
            }
        }

        for (sessionId in sessionsToHeal) {
            sessionsRegistry.removeForReattach(sessionId)?.let { releaseHolderSafely(it) }
            ensureSessionLocked(sessionId)
        }
    }

    /**
     * Releases and cleanly re-attaches Global Session `0` and all active session holders after
     * Bluetooth audio route switches (e.g., Speaker <-> Monster Aura Fit D02 A2DP on Android 15).
     */
    fun reattachAllSessions() {
        synchronized(lifecycleLock) {
            val trackedSessionIds = sessionsRegistry.sessionIdsSnapshot().toMutableSet().apply {
                add(GLOBAL_OUTPUT_MIX_SESSION)
            }
            for (holder in sessionsRegistry.clearAndDrain()) {
                releaseHolderSafely(holder)
            }
            for (sessionId in trackedSessionIds) {
                ensureSessionLocked(sessionId)
            }
        }
    }

    /**
     * Exposes the shared [DynamicsProcessing] instance for a session if needed by callers.
     */
    fun getOrCreateDynamicsProcessing(audioSessionId: Int = GLOBAL_OUTPUT_MIX_SESSION): DynamicsProcessing? {
        if (audioSessionId < 0) return null
        synchronized(lifecycleLock) {
            return ensureSessionLocked(audioSessionId)?.dynamicsProcessing
        }
    }

    private fun ensureSessionLocked(audioSessionId: Int): SessionDspHolder? {
        sessionsRegistry.get(audioSessionId)?.let { existing ->
            if (existing.hasAnyEffect) {
                return existing
            }
            sessionsRegistry.removeForReattach(audioSessionId)
        }

        val virt = createVirtualizerWithPriority(audioSessionId)
        val dp = createDynamicsProcessingWithPriority(audioSessionId)

        val dpApplied = dp != null && applyDynamicsProcessing(dp, activeProfile, normalizedBalance)
        val dpEnabled = safeAudioFxFlag { dp?.enabled == true }
        val dpHasControl = safeAudioFxFlag { dp?.hasControl() == true }

        val useFallback = shouldEngageGlobalFallback(
            dpCreated = dp != null,
            dpApplySucceeded = dpApplied,
            dpEnabled = dpEnabled,
            dpHasControl = dpHasControl
        )

        val holder = if (!useFallback) {
            virt?.let { applyVirtualizer(it, activeProfile.virtualizerStrength) }
            SessionDspHolder(
                audioSessionId = audioSessionId,
                dynamicsProcessing = dp,
                virtualizer = virt
            )
        } else {
            // Release non-controlling / failed DynamicsProcessing cleanly before spinning up fallback
            dp?.let { releaseDynamicsProcessingSafely(it) }

            val fallbackEq = createEqualizerWithPriority(audioSessionId)
            val fallbackBass = createBassBoostWithPriority(audioSessionId)
            fallbackEq?.let { applyFallbackEqualizer(it, activeProfile) }
            fallbackBass?.let { applyFallbackBassBoost(it, activeProfile) }
            virt?.let { applyVirtualizer(it, activeProfile.virtualizerStrength) }

            SessionDspHolder(
                audioSessionId = audioSessionId,
                dynamicsProcessing = null,
                virtualizer = virt,
                fallbackEqualizer = fallbackEq,
                fallbackBassBoost = fallbackBass
            )
        }

        if (!holder.hasAnyEffect) return null

        val previous = sessionsRegistry.put(audioSessionId, holder)
        if (previous != null && previous !== holder) {
            releaseHolderSafely(previous)
        }
        return holder
    }

    private fun applyStateToAllSessionsLocked() {
        val brokenSessions = mutableListOf<Int>()
        for ((sessionId, holder) in sessionsRegistry.entriesSnapshot()) {
            val ok = applyStateToHolder(holder)
            if (!ok) {
                brokenSessions.add(sessionId)
            }
        }
        for (sessionId in brokenSessions) {
            sessionsRegistry.removeForReattach(sessionId)?.let { releaseHolderSafely(it) }
            ensureSessionLocked(sessionId)
        }
    }

    private fun applyStateToHolder(holder: SessionDspHolder): Boolean {
        val primaryOk = if (holder.dynamicsProcessing != null) {
            val applied = applyDynamicsProcessing(holder.dynamicsProcessing, activeProfile, normalizedBalance)
            applied &&
                safeAudioFxFlag { holder.dynamicsProcessing.enabled } &&
                safeAudioFxFlag { holder.dynamicsProcessing.hasControl() }
        } else {
            val eqOk = holder.fallbackEqualizer?.let { applyFallbackEqualizer(it, activeProfile) } ?: true
            holder.fallbackBassBoost?.let { applyFallbackBassBoost(it, activeProfile) }
            eqOk
        }
        holder.virtualizer?.let { applyVirtualizer(it, activeProfile.virtualizerStrength) }
        return primaryOk
    }

    private fun createDynamicsProcessingWithPriority(audioSessionId: Int): DynamicsProcessing? {
        val config = buildSharedConfig(activeProfile)
        return createWithPriorityFallback { priority ->
            DynamicsProcessing(priority, audioSessionId, config)
        }
    }

    @Suppress("DEPRECATION")
    private fun createVirtualizerWithPriority(audioSessionId: Int): Virtualizer? {
        return createWithPriorityFallback { priority ->
            Virtualizer(priority, audioSessionId)
        }
    }

    private fun createEqualizerWithPriority(audioSessionId: Int): Equalizer? {
        return createWithPriorityFallback { priority ->
            Equalizer(priority, audioSessionId)
        }
    }

    private fun createBassBoostWithPriority(audioSessionId: Int): BassBoost? {
        return createWithPriorityFallback { priority ->
            BassBoost(priority, audioSessionId)
        }
    }

    private inline fun <T> createWithPriorityFallback(factory: (priority: Int) -> T): T? {
        for (priority in EFFECT_PRIORITIES) {
            try {
                return factory(priority)
            } catch (_: IllegalArgumentException) {
                // Retry with next lower priority if OEM rejects Int.MAX_VALUE
            } catch (_: RuntimeException) {
                // Retry or give up cleanly
            } catch (_: UnsupportedOperationException) {
                return null
            }
        }
        return null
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

    private fun applyFallbackEqualizer(eq: Equalizer, profile: AuraDspProfile): Boolean {
        return try {
            val bandCount = eq.numberOfBands.toInt()
            if (bandCount <= 0) return false
            val levelRange = eq.bandLevelRange
            val minMb = levelRange.getOrElse(0) { (-1200).toShort() }
            val maxMb = levelRange.getOrElse(1) { (1200).toShort() }

            for (band in 0 until bandCount) {
                val bandIdx = band.toShort()
                val centerHz = (eq.getCenterFreq(bandIdx) / 1000f).coerceAtLeast(20f)
                val targetDb = AuraDspTuning.interpolateGainDbAtFrequency(profile.preEqGainsDb, centerHz)
                val levelMb = AuraDspTuning.gainDbToMillibels(targetDb, minMb, maxMb)
                eq.setBandLevel(bandIdx, levelMb)
            }
            eq.enabled = profile.preEqEnabled
            if (profile.preEqEnabled && !eq.enabled) {
                eq.enabled = true
            }
            true
        } catch (_: RuntimeException) {
            false
        } catch (_: UnsupportedOperationException) {
            false
        }
    }

    private fun applyFallbackBassBoost(bassBoost: BassBoost, profile: AuraDspProfile) {
        try {
            val strength = AuraDspTuning.calculateFallbackBassBoostStrength(profile)
            if (strength <= 0) {
                bassBoost.enabled = false
            } else {
                if (bassBoost.strengthSupported) {
                    bassBoost.setStrength(strength)
                }
                bassBoost.enabled = true
                if (!bassBoost.enabled) {
                    bassBoost.enabled = true
                }
            }
        } catch (_: RuntimeException) {
            // Gracefully ignore OEM BassBoost quirks
        } catch (_: UnsupportedOperationException) {
            // Gracefully ignore if BassBoost strength unsupported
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

    private fun releaseDynamicsProcessingSafely(dp: DynamicsProcessing) {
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

    @Suppress("DEPRECATION")
    private fun releaseHolderSafely(holder: SessionDspHolder) {
        holder.dynamicsProcessing?.let { releaseDynamicsProcessingSafely(it) }
        holder.fallbackEqualizer?.let { eq ->
            try {
                eq.enabled = false
            } catch (_: Exception) {
                // Ignore
            }
            try {
                eq.release()
            } catch (_: Exception) {
                // Ignore
            }
        }
        holder.fallbackBassBoost?.let { bass ->
            try {
                bass.enabled = false
            } catch (_: Exception) {
                // Ignore
            }
            try {
                bass.release()
            } catch (_: Exception) {
                // Ignore
            }
        }
        holder.virtualizer?.let { virt ->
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

    private inline fun safeAudioFxFlag(block: () -> Boolean): Boolean {
        return try {
            block()
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val GLOBAL_OUTPUT_MIX_SESSION = MultiSessionRegistry.GLOBAL_OUTPUT_MIX_SESSION
        private const val STEREO_CHANNEL_COUNT = 2
        private const val CHANNEL_LEFT = 0
        private const val CHANNEL_RIGHT = 1

        // Prefer Int.MAX_VALUE to claim control over OEM global system audio effects on session 0
        private val EFFECT_PRIORITIES = intArrayOf(Int.MAX_VALUE, 1_000, 0)

        @Volatile
        private var instance: AuraAudioEngine? = null

        fun getInstance(): AuraAudioEngine {
            return instance ?: synchronized(this) {
                instance ?: AuraAudioEngine().also { instance = it }
            }
        }

        /**
         * Pure, unit-testable policy deciding whether to fall back from [DynamicsProcessing] to
         * standard Android [Equalizer] + [BassBoost] + [Virtualizer] on an audio session.
         */
        fun shouldEngageGlobalFallback(
            dpCreated: Boolean,
            dpApplySucceeded: Boolean,
            dpEnabled: Boolean,
            dpHasControl: Boolean
        ): Boolean {
            return !dpCreated || !dpApplySucceeded || !dpEnabled || !dpHasControl
        }

        /**
         * Pure, unit-testable watchdog health check deciding whether an audio session's DSP
         * effects need clean release + re-attachment (supports both primary DynamicsProcessing
         * and Global Mix Equalizer/BassBoost fallback modes).
         */
        fun needsWatchdogReattach(
            dpExists: Boolean,
            dpEnabled: Boolean,
            dpHasControl: Boolean,
            virtualizerExpected: Boolean,
            virtualizerExists: Boolean,
            virtualizerEnabled: Boolean,
            virtualizerHasControl: Boolean = true,
            usingLegacyFallback: Boolean = false,
            fallbackEqExists: Boolean = false,
            fallbackEqEnabled: Boolean = false,
            fallbackEqHasControl: Boolean = false
        ): Boolean {
            if (usingLegacyFallback) {
                if (!fallbackEqExists || !fallbackEqEnabled || !fallbackEqHasControl) return true
            } else {
                if (!dpExists || !dpEnabled || !dpHasControl) return true
            }
            if (virtualizerExpected && virtualizerExists && (!virtualizerEnabled || !virtualizerHasControl)) {
                return true
            }
            return false
        }
    }
}
