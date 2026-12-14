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
 * Holds the active Android AudioEffect stack and diagnostic metadata attached to a single audio
 * session (either Global Output Mix session `0` or a dedicated player session such as Spotify,
 * YouTube, TikTok, Telegram, or Chrome).
 *
 * Uses primary 10-band [DynamicsProcessing] + [Virtualizer] when permitted by the HAL, and falls
 * back gracefully to [Equalizer] + [BassBoost] + [Virtualizer] if OEM Android 15 denies
 * [DynamicsProcessing] creation or control on Global Session `0`.
 */
class SessionDspHolder(
    val audioSessionId: Int,
    val packageName: String? = null,
    val source: SessionSource = if (audioSessionId == 0) SessionSource.GLOBAL_MIX else SessionSource.APP_INTERNAL,
    val dynamicsProcessing: DynamicsProcessing? = null,
    val virtualizer: Virtualizer? = null,
    val fallbackEqualizer: Equalizer? = null,
    val fallbackBassBoost: BassBoost? = null
) {
    val isUsingLegacyFallback: Boolean
        get() = dynamicsProcessing == null && (fallbackEqualizer != null || fallbackBassBoost != null)

    val isDumpDiscovered: Boolean
        get() = source == SessionSource.DUMP_PLAYBACK_CALLBACK ||
            source == SessionSource.DUMP_AUDIO_FLINGER ||
            source == SessionSource.DUMP_AUDIO_SERVICE

    val hasAnyEffect: Boolean
        get() = dynamicsProcessing != null ||
            virtualizer != null ||
            fallbackEqualizer != null ||
            fallbackBassBoost != null

    val stackLabel: String
        get() = when {
            dynamicsProcessing != null -> "DynamicsProcessing"
            isUsingLegacyFallback -> "Fallback EQ+Bass"
            virtualizer != null -> "Virtualizer Only"
            else -> "None"
        }
}

/**
 * Thread-safe multi-session registry backed by [ConcurrentHashMap] guaranteeing that attaching or
 * detaching a third-party app's audio session (e.g., Spotify, YouTube, TikTok) NEVER removes,
 * detaches, or overwrites Global Output Mix session `0`.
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
 * and [Virtualizer], with automatic [Equalizer] + [BassBoost] + [Virtualizer] fallback on Global
 * Output Mix (`audioSessionId = 0`) and `android.permission.DUMP` multi-player session attachment.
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

    @Volatile
    private var lastGlobalDpError: String? = null

    @Volatile
    private var lastVirtualizerError: String? = null

    @Volatile
    private var lastLoggedMode: SoundMode? = null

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
            ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION, packageName = null, source = SessionSource.GLOBAL_MIX)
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
            val modeChanged = lastLoggedMode != soundMode
            lastLoggedMode = soundMode
            activeProfile = resolved
            ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION, packageName = null, source = SessionSource.GLOBAL_MIX)
            applyStateToAllSessionsLocked()
            if (modeChanged) {
                AuraDiagnosticsLog.info(
                    "DSP",
                    "Applied ${soundMode.name} across ${sessionsRegistry.size()} session(s) (virt=${resolved.virtualizerStrength})"
                )
            }
        }
    }

    fun getCurrentProfile(): AuraDspProfile = activeProfile

    fun getTrackedSessionIds(): Set<Int> = sessionsRegistry.sessionIdsSnapshot().toSet()

    fun isGlobalSessionUsingFallback(): Boolean =
        sessionsRegistry.get(GLOBAL_OUTPUT_MIX_SESSION)?.isUsingLegacyFallback == true

    /**
     * Attaches DSP effects to a dedicated media or app-owned audio session (Spotify, FocusSoundService,
     * YouTube, TikTok, etc.) inside the multi-session [ConcurrentHashMap] WITHOUT ever detaching or
     * overwriting Global Output Mix session `0`.
     * Returns true if [DynamicsProcessing] attached cleanly on that session.
     */
    fun attachAudioSession(
        audioSessionId: Int,
        packageName: String? = null,
        source: SessionSource = if (audioSessionId == GLOBAL_OUTPUT_MIX_SESSION) {
            SessionSource.GLOBAL_MIX
        } else {
            SessionSource.APP_INTERNAL
        }
    ): Boolean {
        if (audioSessionId < 0) return false
        synchronized(lifecycleLock) {
            ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION, packageName = null, source = SessionSource.GLOBAL_MIX)
            val holder = ensureSessionLocked(audioSessionId, packageName = packageName, source = source)
            if (holder != null) {
                applyStateToHolder(holder)
            }
            return holder?.dynamicsProcessing != null
        }
    }

    /**
     * Synchronizes active third-party sessions discovered via `android.permission.DUMP`
     * (YouTube, TikTok, Telegram, Chrome, etc.) into the multi-session map.
     *
     * Never detaches Global Session `0` or broadcast-owned sessions (Spotify), and cleanly releases
     * previously DUMP-discovered sessions once those players stop playing.
     */
    fun syncDumpDiscoveredSessions(discovered: List<DiscoveredAudioSession>) {
        synchronized(lifecycleLock) {
            ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION, packageName = null, source = SessionSource.GLOBAL_MIX)

            val discoveredIds = discovered.mapTo(HashSet()) { it.sessionId }

            // Release stale DUMP-owned sessions that are no longer active
            for ((sessionId, holder) in sessionsRegistry.entriesSnapshot()) {
                if (sessionId > 0 && holder.isDumpDiscovered && sessionId !in discoveredIds) {
                    sessionsRegistry.detachNonGlobal(sessionId)?.let { removed ->
                        releaseHolderSafely(removed)
                        AuraDiagnosticsLog.info(
                            "DUMP",
                            "Detached ended session $sessionId (${removed.packageName ?: removed.source.label})"
                        )
                    }
                }
            }

            // Attach newly discovered active media sessions
            for (session in discovered) {
                if (session.sessionId <= 0) continue
                val existing = sessionsRegistry.get(session.sessionId)
                if (existing != null && existing.hasAnyEffect) {
                    continue
                }
                val attached = ensureSessionLocked(
                    audioSessionId = session.sessionId,
                    packageName = session.packageName,
                    source = session.source
                )
                if (attached != null) {
                    AuraDiagnosticsLog.ok(
                        "DUMP",
                        "Attached session ${session.sessionId} (${session.packageName ?: session.source.label}) -> ${attached.stackLabel}"
                    )
                }
            }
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
            AuraDiagnosticsLog.info(
                "DSP",
                "Detached session $audioSessionId (${removed.packageName ?: removed.source.label})"
            )
        }
    }

    /**
     * Ensures Global Output Mix session `0` is attached and healthy.
     */
    fun ensureGlobalSessionActive() {
        verifyAndHealActiveSessions()
    }

    /**
     * Invoked when Android's AudioPlaybackCallback detects playback transitioning from idle to active.
     */
    fun onPlaybackStarted() {
        synchronized(lifecycleLock) {
            verifyAndHealActiveSessionsLocked()
            applyStateToAllSessionsLocked()
        }
    }

    /**
     * DSP Watchdog: verifies `enabled == true` and `hasControl() == true` across Global Session `0`
     * and all tracked media sessions, cleanly healing any revoked or disabled effect handles.
     */
    fun verifyAndHealActiveSessions() {
        synchronized(lifecycleLock) {
            verifyAndHealActiveSessionsLocked()
        }
    }

    private fun verifyAndHealActiveSessionsLocked() {
        if (!sessionsRegistry.contains(GLOBAL_OUTPUT_MIX_SESSION)) {
            ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION, packageName = null, source = SessionSource.GLOBAL_MIX)
        }

        val virtualizerExpected = activeProfile.virtualizerStrength > 0
        val sessionsToHeal = mutableListOf<Triple<Int, String?, SessionSource>>()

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
                sessionsToHeal.add(Triple(sessionId, holder.packageName, holder.source))
            }
        }

        for ((sessionId, pkg, source) in sessionsToHeal) {
            AuraDiagnosticsLog.warn("WATCHDOG", "Healing session $sessionId (${pkg ?: source.label})")
            sessionsRegistry.removeForReattach(sessionId)?.let { releaseHolderSafely(it) }
            ensureSessionLocked(sessionId, packageName = pkg, source = source)
        }
    }

    /**
     * Releases and cleanly re-attaches Global Session `0` and all active session holders after
     * Bluetooth audio route switches (e.g., Speaker <-> Monster Aura Fit D02 A2DP on Android 15).
     */
    fun reattachAllSessions() {
        synchronized(lifecycleLock) {
            val previousMeta = LinkedHashMap<Int, Pair<String?, SessionSource>>()
            previousMeta[GLOBAL_OUTPUT_MIX_SESSION] = null to SessionSource.GLOBAL_MIX
            for ((sessionId, holder) in sessionsRegistry.entriesSnapshot()) {
                previousMeta[sessionId] = holder.packageName to holder.source
            }
            for (holder in sessionsRegistry.clearAndDrain()) {
                releaseHolderSafely(holder)
            }
            AuraDiagnosticsLog.info("DSP", "Re-attaching ${previousMeta.size} session(s) for audio route")
            for ((sessionId, meta) in previousMeta) {
                ensureSessionLocked(sessionId, packageName = meta.first, source = meta.second)
            }
        }
    }

    /**
     * Exposes the shared [DynamicsProcessing] instance for a session if needed by callers.
     */
    fun getOrCreateDynamicsProcessing(audioSessionId: Int = GLOBAL_OUTPUT_MIX_SESSION): DynamicsProcessing? {
        if (audioSessionId < 0) return null
        synchronized(lifecycleLock) {
            return ensureSessionLocked(
                audioSessionId = audioSessionId,
                packageName = null,
                source = if (audioSessionId == GLOBAL_OUTPUT_MIX_SESSION) SessionSource.GLOBAL_MIX else SessionSource.APP_INTERNAL
            )?.dynamicsProcessing
        }
    }

    /**
     * Collects live health status for Diagnostics Cards #1 (Global Session 0), #3 (Active Media
     * Sessions), and #4 (3D Virtualizer).
     */
    fun collectDiagnostics(): Triple<GlobalSession0Diagnostic, List<TrackedSessionDiagnostic>, VirtualizerDiagnostic> {
        synchronized(lifecycleLock) {
            val globalHolder = sessionsRegistry.get(GLOBAL_OUTPUT_MIX_SESSION)
            val globalDp = globalHolder?.dynamicsProcessing
            val globalEq = globalHolder?.fallbackEqualizer
            val globalDiag = GlobalSession0Diagnostic(
                initialized = globalDp != null,
                enabled = safeAudioFxFlag { globalDp?.enabled == true },
                hasControl = safeAudioFxFlag { globalDp?.hasControl() == true },
                usingFallback = globalHolder?.isUsingLegacyFallback == true,
                fallbackHealthy = globalEq != null &&
                    safeAudioFxFlag { globalEq.enabled } &&
                    safeAudioFxFlag { globalEq.hasControl() },
                lastError = lastGlobalDpError
            )

            val trackedList = sessionsRegistry.entriesSnapshot()
                .sortedBy { it.first }
                .map { (sessionId, holder) ->
                    val healthy = if (holder.dynamicsProcessing != null) {
                        safeAudioFxFlag { holder.dynamicsProcessing.enabled } &&
                            safeAudioFxFlag { holder.dynamicsProcessing.hasControl() }
                    } else if (holder.fallbackEqualizer != null) {
                        safeAudioFxFlag { holder.fallbackEqualizer.enabled } &&
                            safeAudioFxFlag { holder.fallbackEqualizer.hasControl() }
                    } else {
                        safeAudioFxFlag { holder.virtualizer?.enabled == true }
                    }
                    TrackedSessionDiagnostic(
                        sessionId = sessionId,
                        packageName = holder.packageName,
                        source = holder.source,
                        stackLabel = holder.stackLabel,
                        healthy = healthy
                    )
                }

            val anyVirt = sessionsRegistry.entriesSnapshot()
                .mapNotNull { it.second.virtualizer }
                .firstOrNull()
            val expectedVirt = activeProfile.virtualizerStrength > 0
            val virtSupported = anyVirt != null && safeAudioFxFlag { anyVirt.strengthSupported }
            val virtEnabled = anyVirt != null && safeAudioFxFlag { anyVirt.enabled }
            val virtDiag = VirtualizerDiagnostic(
                supported = virtSupported || (anyVirt != null && lastVirtualizerError == null),
                enabled = virtEnabled,
                strength = activeProfile.virtualizerStrength,
                expectedActive = expectedVirt,
                lastError = lastVirtualizerError
            )

            return Triple(globalDiag, trackedList, virtDiag)
        }
    }

    private fun ensureSessionLocked(
        audioSessionId: Int,
        packageName: String?,
        source: SessionSource
    ): SessionDspHolder? {
        sessionsRegistry.get(audioSessionId)?.let { existing ->
            if (existing.hasAnyEffect) {
                return existing
            }
            sessionsRegistry.removeForReattach(audioSessionId)
        }

        val (virt, virtErr) = createVirtualizerWithPriority(audioSessionId)
        if (audioSessionId == GLOBAL_OUTPUT_MIX_SESSION) {
            lastVirtualizerError = virtErr
        }

        val (dp, dpCreateErr) = createDynamicsProcessingWithPriority(audioSessionId)
        var dpApplyErr: String? = dpCreateErr
        val dpApplied = if (dp != null) {
            val (ok, err) = applyDynamicsProcessing(dp, activeProfile, normalizedBalance)
            if (err != null) dpApplyErr = err
            ok
        } else {
            false
        }
        val dpEnabled = safeAudioFxFlag { dp?.enabled == true }
        val dpHasControl = safeAudioFxFlag { dp?.hasControl() == true }

        val useFallback = shouldEngageGlobalFallback(
            dpCreated = dp != null,
            dpApplySucceeded = dpApplied,
            dpEnabled = dpEnabled,
            dpHasControl = dpHasControl
        )

        val holder = if (!useFallback) {
            if (audioSessionId == GLOBAL_OUTPUT_MIX_SESSION) {
                lastGlobalDpError = null
            }
            virt?.let { applyVirtualizer(it, activeProfile.virtualizerStrength, audioSessionId == GLOBAL_OUTPUT_MIX_SESSION) }
            AuraDiagnosticsLog.ok(
                "DSP",
                "Attached DynamicsProcessing(session=$audioSessionId, ${packageName ?: source.label}, enabled=$dpEnabled, hasControl=$dpHasControl)"
            )
            SessionDspHolder(
                audioSessionId = audioSessionId,
                packageName = packageName,
                source = source,
                dynamicsProcessing = dp,
                virtualizer = virt
            )
        } else {
            val failureReason = dpApplyErr ?: when {
                dp == null -> "DynamicsProcessing constructor returned null"
                !dpEnabled -> "enabled=false after apply"
                !dpHasControl -> "hasControl=false (blocked by OEM/Android 15)"
                else -> "apply failed"
            }
            if (audioSessionId == GLOBAL_OUTPUT_MIX_SESSION) {
                lastGlobalDpError = failureReason
            }
            AuraDiagnosticsLog.warn(
                "DSP",
                "DP(session=$audioSessionId) unavailable ($failureReason) -> engaging Equalizer+BassBoost fallback"
            )
            dp?.let { releaseDynamicsProcessingSafely(it) }

            val fallbackEq = createEqualizerWithPriority(audioSessionId)
            val fallbackBass = createBassBoostWithPriority(audioSessionId)
            val eqOk = fallbackEq?.let { applyFallbackEqualizer(it, activeProfile) } == true
            fallbackBass?.let { applyFallbackBassBoost(it, activeProfile) }
            virt?.let { applyVirtualizer(it, activeProfile.virtualizerStrength, audioSessionId == GLOBAL_OUTPUT_MIX_SESSION) }

            if (eqOk || fallbackBass != null) {
                AuraDiagnosticsLog.info(
                    "DSP",
                    "Fallback active on session=$audioSessionId (EQ=$eqOk, BassBoost=${fallbackBass != null}, Virt=${virt != null})"
                )
            } else {
                AuraDiagnosticsLog.error(
                    "DSP",
                    "Both DynamicsProcessing & Fallback EQ failed on session=$audioSessionId"
                )
            }

            SessionDspHolder(
                audioSessionId = audioSessionId,
                packageName = packageName,
                source = source,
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
        val brokenSessions = mutableListOf<Triple<Int, String?, SessionSource>>()
        for ((sessionId, holder) in sessionsRegistry.entriesSnapshot()) {
            val ok = applyStateToHolder(holder)
            if (!ok) {
                brokenSessions.add(Triple(sessionId, holder.packageName, holder.source))
            }
        }
        for ((sessionId, pkg, source) in brokenSessions) {
            sessionsRegistry.removeForReattach(sessionId)?.let { releaseHolderSafely(it) }
            ensureSessionLocked(sessionId, packageName = pkg, source = source)
        }
    }

    private fun applyStateToHolder(holder: SessionDspHolder): Boolean {
        val isGlobal = holder.audioSessionId == GLOBAL_OUTPUT_MIX_SESSION
        val primaryOk = if (holder.dynamicsProcessing != null) {
            val (applied, err) = applyDynamicsProcessing(holder.dynamicsProcessing, activeProfile, normalizedBalance)
            val enabled = safeAudioFxFlag { holder.dynamicsProcessing.enabled }
            val hasControl = safeAudioFxFlag { holder.dynamicsProcessing.hasControl() }
            if (isGlobal) {
                lastGlobalDpError = when {
                    err != null -> err
                    !enabled -> "enabled=false"
                    !hasControl -> "hasControl=false"
                    else -> null
                }
            }
            applied && enabled && hasControl
        } else {
            val eqOk = holder.fallbackEqualizer?.let { applyFallbackEqualizer(it, activeProfile) } ?: true
            holder.fallbackBassBoost?.let { applyFallbackBassBoost(it, activeProfile) }
            eqOk
        }
        holder.virtualizer?.let { applyVirtualizer(it, activeProfile.virtualizerStrength, isGlobal) }
        return primaryOk
    }

    private fun createDynamicsProcessingWithPriority(audioSessionId: Int): Pair<DynamicsProcessing?, String?> {
        val config = buildSharedConfig(activeProfile)
        return createWithPriorityFallback("DynamicsProcessing(s=$audioSessionId)") { priority ->
            DynamicsProcessing(priority, audioSessionId, config)
        }
    }

    @Suppress("DEPRECATION")
    private fun createVirtualizerWithPriority(audioSessionId: Int): Pair<Virtualizer?, String?> {
        return createWithPriorityFallback("Virtualizer(s=$audioSessionId)") { priority ->
            Virtualizer(priority, audioSessionId)
        }
    }

    private fun createEqualizerWithPriority(audioSessionId: Int): Equalizer? {
        return createWithPriorityFallback("Equalizer(s=$audioSessionId)") { priority ->
            Equalizer(priority, audioSessionId)
        }.first
    }

    private fun createBassBoostWithPriority(audioSessionId: Int): BassBoost? {
        return createWithPriorityFallback("BassBoost(s=$audioSessionId)") { priority ->
            BassBoost(priority, audioSessionId)
        }.first
    }

    private inline fun <T> createWithPriorityFallback(
        label: String,
        factory: (priority: Int) -> T
    ): Pair<T?, String?> {
        var lastError: String? = null
        for (priority in EFFECT_PRIORITIES) {
            try {
                return factory(priority) to null
            } catch (e: IllegalArgumentException) {
                lastError = "${e.javaClass.simpleName}: ${e.message ?: "invalid arg"}"
            } catch (e: RuntimeException) {
                lastError = "${e.javaClass.simpleName}: ${e.message ?: "runtime error"}"
            } catch (e: UnsupportedOperationException) {
                val msg = "${e.javaClass.simpleName}: ${e.message ?: "unsupported"}"
                AuraDiagnosticsLog.warn("FX", "$label unsupported: $msg")
                return null to msg
            }
        }
        if (lastError != null) {
            AuraDiagnosticsLog.error("FX", "$label failed: $lastError")
        }
        return null to lastError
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
    ): Pair<Boolean, String?> {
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
            true to null
        } catch (e: RuntimeException) {
            val msg = "${e.javaClass.simpleName}: ${e.message ?: "apply error"}"
            AuraDiagnosticsLog.error("DSP", "applyDynamicsProcessing failed", e)
            false to msg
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
        } catch (e: RuntimeException) {
            AuraDiagnosticsLog.error("FX", "Fallback Equalizer apply failed", e)
            false
        } catch (e: UnsupportedOperationException) {
            AuraDiagnosticsLog.error("FX", "Fallback Equalizer unsupported", e)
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
        } catch (e: RuntimeException) {
            AuraDiagnosticsLog.warn("FX", "Fallback BassBoost error: ${e.javaClass.simpleName}")
        } catch (_: UnsupportedOperationException) {
            // Gracefully ignore if BassBoost strength unsupported
        }
    }

    @Suppress("DEPRECATION")
    private fun applyVirtualizer(virtualizer: Virtualizer, strength: Int, recordGlobalDiag: Boolean) {
        try {
            val clamped = strength.coerceIn(0, AuraDspTuning.MAX_VIRTUALIZER_STRENGTH)
            if (clamped <= 0) {
                virtualizer.enabled = false
            } else {
                if (virtualizer.strengthSupported) {
                    virtualizer.setStrength(clamped.toShort())
                }
                virtualizer.enabled = true
                if (!virtualizer.enabled) {
                    virtualizer.enabled = true
                }
            }
            if (recordGlobalDiag) {
                lastVirtualizerError = null
            }
        } catch (e: RuntimeException) {
            if (recordGlobalDiag) {
                lastVirtualizerError = "${e.javaClass.simpleName}: ${e.message ?: "Virtualizer error"}"
            }
            AuraDiagnosticsLog.warn("VIRT", "Virtualizer apply error: ${e.javaClass.simpleName}")
        } catch (e: UnsupportedOperationException) {
            if (recordGlobalDiag) {
                lastVirtualizerError = "${e.javaClass.simpleName}: ${e.message ?: "unsupported"}"
            }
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
