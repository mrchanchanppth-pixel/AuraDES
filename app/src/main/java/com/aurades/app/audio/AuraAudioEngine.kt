package com.aurades.app.audio

import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.os.SystemClock
import com.aurades.app.data.SoundMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Holds the active Android AudioEffect stack and diagnostic metadata attached to a single audio
 * session (either Global Output Mix session `0` or a dedicated player session such as Spotify,
 * YouTube, TikTok, Telegram, or Chrome).
 *
 * Uses primary 12-band [DynamicsProcessing] + guarded [Virtualizer] when permitted by the HAL,
 * and falls back gracefully to [Equalizer] + [Virtualizer] if OEM Android 15 denies
 * [DynamicsProcessing] creation or control on Global Session `0`. Legacy `BassBoost` is strictly
 * disabled (`0`) across all modes to prevent double-boosting and clipping.
 */
class SessionDspHolder(
    val audioSessionId: Int,
    val packageName: String? = null,
    val source: SessionSource = if (audioSessionId == 0) SessionSource.GLOBAL_MIX else SessionSource.APP_INTERNAL,
    val dynamicsProcessing: DynamicsProcessing? = null,
    val virtualizer: Virtualizer? = null,
    val fallbackEqualizer: Equalizer? = null
) {
    // Live parameter cache (accessed under AuraAudioEngine.lifecycleLock) to enable click-free
    // in-place per-band Pre-EQ, MBC, InputGain, & Limiter updates with zero session recreation.
    var lastAppliedGainsDb: FloatArray? = null
    var lastAppliedMbcBands: List<MbcBandSpec>? = null
    var lastAppliedLimiter: LimiterSpec? = null
    var lastAppliedLeftInputGainDb: Float? = null
    var lastAppliedRightInputGainDb: Float? = null
    var lastAppliedVirtualizerStrength: Int? = null

    val isUsingLegacyFallback: Boolean
        get() = dynamicsProcessing == null && fallbackEqualizer != null

    val isDumpDiscovered: Boolean
        get() = source == SessionSource.DUMP_PLAYBACK_CALLBACK ||
            source == SessionSource.DUMP_AUDIO_FLINGER ||
            source == SessionSource.DUMP_AUDIO_SERVICE

    val hasAnyEffect: Boolean
        get() = dynamicsProcessing != null ||
            virtualizer != null ||
            fallbackEqualizer != null

    val stackLabel: String
        get() = when {
            dynamicsProcessing != null -> "DynamicsProcessing"
            isUsingLegacyFallback -> "Fallback EQ"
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
    private val rampScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var rampJob: Job? = null
    private val sessionRetryAfterElapsedMs = mutableMapOf<Int, Long>()

    @Volatile
    private var normalizedBalance: Float = 0f

    // Value currently applied to effect handles; normalizedBalance is the latest requested target.
    private var appliedBalance: Float = 0f

    @Volatile
    private var activeAiScene: AiAudioScene = AuraDspTuning.DEFAULT_AI_SCENE

    @Volatile
    private var activeProfile: AuraDspProfile = AuraDspTuning.resolveProfile(
        soundMode = SoundMode.AI_ADAPTIVE,
        subBassPercent = 85,
        surroundPercent = 75,
        vocalPercent = 62,
        aiScene = AuraDspTuning.DEFAULT_AI_SCENE
    )

    @Volatile
    private var appliedProfile: AuraDspProfile = activeProfile

    @Volatile
    private var lastGlobalDpError: String? = null

    @Volatile
    private var globalSession0OemBlocked: Boolean = false

    @Volatile
    private var globalSession0BypassLogged: Boolean = false

    @Volatile
    private var dumpDiscoveryEnabled: Boolean = false

    @Volatile
    private var virtualizerHalUnsupported: Boolean = false

    @Volatile
    private var virtualizerHalChecked: Boolean = false

    @Volatile
    private var virtualizerHalNoticeLogged: Boolean = false

    @Volatile
    private var lastActiveVirtualizerError: String? = null

    @Volatile
    private var lastLoggedMode: SoundMode? = null

    @Volatile
    private var lastSubBassPercent: Int = 85

    @Volatile
    private var lastSurroundPercent: Int = 75

    @Volatile
    private var lastVocalPercent: Int = 62

    @Volatile
    private var dspProcessingEnabled: Boolean = false

    private val _stereoBalanceFlow = MutableStateFlow(0f)
    val stereoBalanceFlow: StateFlow<Float> = _stereoBalanceFlow.asStateFlow()

    /**
     * Informs the engine whether `android.permission.DUMP` per-app session discovery is granted.
     * When granted and `session=0` is OEM-blocked (`Error: -3`), `session=0` is cleanly marked as
     * bypassed so the engine stops retrying it and keeps the Diagnostic Terminal free of spam.
     */
    fun setDumpDiscoveryEnabled(enabled: Boolean) {
        synchronized(lifecycleLock) {
            dumpDiscoveryEnabled = enabled
            if (enabled && globalSession0OemBlocked && !globalSession0BypassLogged) {
                globalSession0BypassLogged = true
                AuraDiagnosticsLog.ok(
                    "DSP",
                    "Global Session 0 bypassed (OEM blocked) — using DUMP per-app sessions"
                )
            }
        }
    }

    fun isDspProcessingEnabled(): Boolean = dspProcessingEnabled

    /**
     * Strictly gates all DSP & 3D Spatial processing on whether Bluetooth is ON and
     * Monster Aura fit D02 is actively connected. When false, immediately releases all attached
     * audio effect sessions so phone speakers remain 100% unprocessed.
     */
    fun setDspProcessingEnabled(enabled: Boolean) {
        synchronized(lifecycleLock) {
            if (!enabled) {
                rampJob?.cancel()
                rampJob = null
                sessionRetryAfterElapsedMs.clear()
                val wasEnabled = dspProcessingEnabled
                dspProcessingEnabled = false
                val drained = sessionsRegistry.clearAndDrain()
                for (holder in drained) {
                    releaseHolderSafely(holder)
                }
                if (wasEnabled || drained.isNotEmpty()) {
                    AuraDiagnosticsLog.info(
                        "DSP",
                        "DSP disabled (earbuds disconnected / BT off) — released ${drained.size} session(s)"
                    )
                }
            } else {
                val wasDisabled = !dspProcessingEnabled
                dspProcessingEnabled = true
                if (wasDisabled) {
                    AuraDiagnosticsLog.ok("DSP", "DSP enabled for connected Monster Aura fit D02")
                    appliedProfile = activeProfile
                    appliedBalance = normalizedBalance
                    ensureGlobalSessionIfAllowedLocked()
                    applyStateToAllSessionsLocked(activeProfile, appliedBalance)
                }
            }
        }
    }

    /**
     * Applies Stage 2 Stereo Balance across Global Session `0` (if supported) and all attached
     * media sessions simultaneously without disturbing active 12-band EQ, 3-band MBC, Output Limiter,
     * or Virtualizer. Range: -1.0f (Full Left) .. 0.0f (Center) .. +1.0f (Full Right).
     */
    fun setStereoBalance(balance: Float) {
        val clamped = balance.coerceIn(-1f, 1f)
        val clean = if (abs(clamped) < 0.001f) 0f else clamped

        synchronized(lifecycleLock) {
            if (abs(normalizedBalance - clean) < 0.001f) return
            normalizedBalance = clean
            _stereoBalanceFlow.value = clean
            if (!dspProcessingEnabled) {
                appliedBalance = clean
                return
            }
            ensureGlobalSessionIfAllowedLocked()
            val hadActiveRamp = rampJob?.isActive == true
            val duration = when {
                hadActiveRamp && activeProfile.soundMode == SoundMode.AI_ADAPTIVE -> AuraDspTuning.AI_SCENE_RAMP_DURATION_MS
                hadActiveRamp -> AuraDspTuning.MANUAL_MODE_RAMP_DURATION_MS
                else -> AuraDspTuning.PARAMETER_RAMP_DURATION_MS
            }
            startSmoothProfileRampLocked(
                from = appliedProfile,
                to = activeProfile,
                fromBalance = appliedBalance,
                toBalance = clean,
                durationMs = duration,
                stepIntervalMs = MANUAL_RAMP_STEP_MS
            )
        }
    }

    fun getNormalizedBalance(): Float = normalizedBalance

    /**
     * Applies real-time Sound Mode & Tuning DSP (mode headroom inputGain, 12-band studio Pre-EQ,
     * 3-band tight MBC, Output Limiter, and guarded Virtualizer — legacy BassBoost strictly `0`)
     * across all attached media sessions while preserving Stage 2 Stereo Balance channel gains.
     *
     * Smoothly ramps mode switches and live tuning changes without recreating attached sessions.
     */
    fun applySoundTuning(
        soundMode: SoundMode,
        subBassPercent: Int,
        surroundPercent: Int,
        vocalPercent: Int
    ) {
        synchronized(lifecycleLock) {
            lastSubBassPercent = subBassPercent
            lastSurroundPercent = surroundPercent
            lastVocalPercent = vocalPercent
            val resolved = AuraDspTuning.resolveProfile(
                soundMode = soundMode,
                subBassPercent = subBassPercent,
                surroundPercent = surroundPercent,
                vocalPercent = vocalPercent,
                aiScene = activeAiScene
            )
            val modeChanged = lastLoggedMode != soundMode
            val hadPreviousMode = lastLoggedMode != null
            lastLoggedMode = soundMode
            val startProfile = appliedProfile
            activeProfile = resolved
            if (!dspProcessingEnabled) {
                appliedProfile = resolved
                appliedBalance = normalizedBalance
                return
            }
            ensureGlobalSessionIfAllowedLocked()
            val profileChanged = startProfile != resolved
            if (profileChanged && hadPreviousMode && sessionsRegistry.size() > 0) {
                val durationMs = when {
                    modeChanged -> AuraDspTuning.MANUAL_MODE_RAMP_DURATION_MS
                    resolved.soundMode == SoundMode.AI_ADAPTIVE && resolved.aiScene != startProfile.aiScene ->
                        AuraDspTuning.AI_SCENE_RAMP_DURATION_MS
                    else -> AuraDspTuning.PARAMETER_RAMP_DURATION_MS
                }
                startSmoothProfileRampLocked(
                    from = startProfile,
                    to = resolved,
                    fromBalance = appliedBalance,
                    toBalance = normalizedBalance,
                    durationMs = durationMs,
                    stepIntervalMs = MANUAL_RAMP_STEP_MS
                )
            } else {
                rampJob?.cancel()
                rampJob = null
                appliedProfile = resolved
                appliedBalance = normalizedBalance
                applyStateToAllSessionsLocked(resolved, appliedBalance)
            }
            if (modeChanged) {
                val sceneSuffix = resolved.aiScene?.let { " [${it.displayName}]" }.orEmpty()
                AuraDiagnosticsLog.info(
                    "DSP",
                    "Applied ${soundMode.name}$sceneSuffix across ${sessionsRegistry.size()} session(s) (in=${resolved.inputGainDb}dB, virt=${resolved.virtualizerStrength})"
                )
            }
        }
    }

    /**
     * Smooth ~500 ms crossfade update driven by offline Google YAMNet [AiAdaptiveSpectrumAnalyzer]
     * whenever the detected audio scene transitions after EMA + hysteresis hold.
     */
    fun updateAiAdaptiveScene(scene: AiAudioScene) {
        synchronized(lifecycleLock) {
            if (activeAiScene == scene && activeProfile.aiScene == scene) return
            activeAiScene = scene
            if (!dspProcessingEnabled) return
            if (activeProfile.soundMode != SoundMode.AI_ADAPTIVE) return
            val startProfile = appliedProfile
            val target = AuraDspTuning.resolveAiSceneProfile(scene)
            activeProfile = target
            if (sessionsRegistry.size() > 0) {
                startSmoothProfileRampLocked(
                    from = startProfile,
                    to = target,
                    fromBalance = appliedBalance,
                    toBalance = normalizedBalance,
                    durationMs = AuraDspTuning.AI_SCENE_RAMP_DURATION_MS,
                    stepIntervalMs = AI_SCENE_RAMP_STEP_MS
                )
            } else {
                appliedProfile = target
            }
        }
    }

    fun getActiveAiScene(): AiAudioScene = activeAiScene

    private fun startSmoothProfileRampLocked(
        from: AuraDspProfile,
        to: AuraDspProfile,
        fromBalance: Float,
        toBalance: Float,
        durationMs: Long,
        stepIntervalMs: Long
    ) {
        rampJob?.cancel()
        val steps = (durationMs / stepIntervalMs).toInt().coerceIn(2, 30)
        rampJob = rampScope.launch {
            for (step in 1..steps) {
                if (!isActive) return@launch
                val fraction = step.toFloat() / steps.toFloat()
                val interpolated = AuraDspTuning.interpolateProfile(from, to, fraction)
                val interpolatedBalance = fromBalance + (toBalance - fromBalance) *
                    AuraDspTuning.smoothStepFraction(fraction)
                synchronized(lifecycleLock) {
                    if (!dspProcessingEnabled) return@launch
                    appliedProfile = interpolated
                    appliedBalance = interpolatedBalance
                    applyStateToAllSessionsLocked(interpolated, interpolatedBalance)
                }
                if (step < steps) {
                    delay(stepIntervalMs)
                }
            }
        }
    }

    /**
     * Returns the first active non-global player session ID (Spotify / DUMP YouTube / TikTok / Game)
     * for attaching [AiAdaptiveSpectrumAnalyzer] cleanly without touching blocked session `0`.
     */
    fun getPrimaryPlayerSessionId(): Int? = synchronized(lifecycleLock) {
        selectPrimaryPlayerSessionId(sessionsRegistry.sessionIdsSnapshot())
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
            if (!dspProcessingEnabled) return false
            ensureGlobalSessionIfAllowedLocked()
            if (audioSessionId == GLOBAL_OUTPUT_MIX_SESSION && shouldSkipGlobalSession0Locked()) {
                return false
            }
            val holder = ensureSessionLocked(audioSessionId, packageName = packageName, source = source)
            if (holder != null) {
                applyStateToHolder(holder, appliedProfile)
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
            dumpDiscoveryEnabled = true
            if (!dspProcessingEnabled) return
            ensureGlobalSessionIfAllowedLocked()

            val discoveredIds = discovered.mapTo(HashSet()) { it.sessionId }

            // Release stale DUMP-owned sessions that are no longer active
            for ((sessionId, holder) in sessionsRegistry.entriesSnapshot()) {
                if (sessionId > 0 && holder.isDumpDiscovered && sessionId !in discoveredIds) {
                    sessionsRegistry.detachNonGlobal(sessionId)?.let { removed ->
                        sessionRetryAfterElapsedMs.remove(sessionId)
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
            sessionRetryAfterElapsedMs.remove(audioSessionId)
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
            if (!dspProcessingEnabled) return
            verifyAndHealActiveSessionsLocked()
            applyStateToAllSessionsLocked(appliedProfile)
        }
    }

    /**
     * DSP Watchdog: verifies `enabled == true` and `hasControl() == true` across Global Session `0`
     * and all tracked media sessions, cleanly healing any revoked or disabled effect handles.
     */
    fun verifyAndHealActiveSessions() {
        synchronized(lifecycleLock) {
            if (!dspProcessingEnabled) return
            verifyAndHealActiveSessionsLocked()
        }
    }

    private fun verifyAndHealActiveSessionsLocked() {
        ensureGlobalSessionIfAllowedLocked()

        val virtualizerExpected = activeProfile.virtualizerStrength > 0
        val sessionsToHeal = mutableListOf<Triple<Int, String?, SessionSource>>()
        val nowElapsedMs = SystemClock.elapsedRealtime()

        for ((sessionId, holder) in sessionsRegistry.entriesSnapshot()) {
            if (sessionId == GLOBAL_OUTPUT_MIX_SESSION && shouldSkipGlobalSession0Locked()) {
                continue
            }
            val dp = holder.dynamicsProcessing
            val virt = holder.virtualizer
            val eq = holder.fallbackEqualizer

            var dpEnabled = safeAudioFxFlag { dp?.enabled == true }
            val dpHasControl = safeAudioFxFlag { dp?.hasControl() == true }
            // Prefer click-free in-place re-enable over tearing down a live session when control is intact
            if (dp != null && dpHasControl && !dpEnabled) {
                try {
                    dp.enabled = true
                    dpEnabled = safeAudioFxFlag { dp.enabled }
                } catch (_: RuntimeException) {
                    // Fall through to watchdog heal if re-enable throws
                }
            }
            val virtEnabled = safeAudioFxFlag { virt?.enabled == true }
            val virtHasControl = safeAudioFxFlag { virt?.hasControl() == true }
            val eqEnabled = safeAudioFxFlag { eq?.enabled == true }
            val eqHasControl = safeAudioFxFlag { eq?.hasControl() == true }

            val needsReattach = needsWatchdogReattach(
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
            if (needsReattach) {
                val retryAt = sessionRetryAfterElapsedMs[sessionId] ?: 0L
                if (shouldRetrySession(nowElapsedMs, retryAt)) {
                    sessionsToHeal.add(Triple(sessionId, holder.packageName, holder.source))
                }
            } else {
                sessionRetryAfterElapsedMs.remove(sessionId)
            }
        }

        for ((sessionId, pkg, source) in sessionsToHeal) {
            AuraDiagnosticsLog.warn("WATCHDOG", "Healing session $sessionId (${pkg ?: source.label})")
            sessionsRegistry.removeForReattach(sessionId)?.let { releaseHolderSafely(it) }
            ensureSessionLocked(sessionId, packageName = pkg, source = source)
            sessionRetryAfterElapsedMs[sessionId] = nowElapsedMs + SESSION_REATTACH_BACKOFF_MS
        }
    }

    /**
     * Releases and cleanly re-attaches Global Session `0` and all active session holders after
     * Bluetooth audio route switches (e.g., Speaker <-> Monster Aura Fit D02 A2DP on Android 15).
     */
    fun reattachAllSessions() {
        synchronized(lifecycleLock) {
            if (!dspProcessingEnabled) return
            rampJob?.cancel()
            rampJob = null
            appliedProfile = activeProfile
            appliedBalance = normalizedBalance
            sessionRetryAfterElapsedMs.clear()
            val previousMeta = LinkedHashMap<Int, Pair<String?, SessionSource>>()
            if (!shouldSkipGlobalSession0Locked()) {
                previousMeta[GLOBAL_OUTPUT_MIX_SESSION] = null to SessionSource.GLOBAL_MIX
            }
            for ((sessionId, holder) in sessionsRegistry.entriesSnapshot()) {
                if (sessionId == GLOBAL_OUTPUT_MIX_SESSION && shouldSkipGlobalSession0Locked()) continue
                previousMeta[sessionId] = holder.packageName to holder.source
            }
            for (holder in sessionsRegistry.clearAndDrain()) {
                releaseHolderSafely(holder)
            }
            if (previousMeta.isNotEmpty()) {
                AuraDiagnosticsLog.info("DSP", "Re-attaching ${previousMeta.size} session(s) for audio route")
            }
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
            if (!dspProcessingEnabled) return null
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
            checkVirtualizerHalDescriptorLocked()

            val entries = sessionsRegistry.entriesSnapshot()
            val globalHolder = sessionsRegistry.get(GLOBAL_OUTPUT_MIX_SESSION)
            val globalDp = globalHolder?.dynamicsProcessing
            val globalEq = globalHolder?.fallbackEqualizer
            val bypassedByDump = globalSession0OemBlocked && dumpDiscoveryEnabled && globalHolder == null

            val globalDiag = GlobalSession0Diagnostic(
                initialized = globalDp != null,
                enabled = safeAudioFxFlag { globalDp?.enabled == true },
                hasControl = safeAudioFxFlag { globalDp?.hasControl() == true },
                usingFallback = globalHolder?.isUsingLegacyFallback == true,
                fallbackHealthy = globalEq != null &&
                    safeAudioFxFlag { globalEq.enabled } &&
                    safeAudioFxFlag { globalEq.hasControl() },
                bypassedByDump = bypassedByDump,
                lastError = lastGlobalDpError
            )

            val trackedList = entries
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

            // Evaluate 3D Virtualizer strictly on real attached player sessions (e.g., Session 9369 / Spotify)
            // rather than letting blocked session=0 poison the status card.
            val playerHolders = entries.filter { it.first > GLOBAL_OUTPUT_MIX_SESSION }.map { it.second }
            val inspectedHolders = when {
                playerHolders.isNotEmpty() -> playerHolders
                globalHolder != null -> listOf(globalHolder)
                else -> emptyList()
            }
            val enabledVirtCount = inspectedHolders.count { holder ->
                val v = holder.virtualizer
                v != null && safeAudioFxFlag { v.enabled }
            }
            val anyVirtAttached = inspectedHolders.any { it.virtualizer != null }
            val supportedByHal = anyVirtAttached || !virtualizerHalUnsupported
            val expectedVirt = activeProfile.virtualizerStrength > 0

            val virtDiag = VirtualizerDiagnostic(
                activeSessionCount = enabledVirtCount,
                attachedPlayerSessionCount = playerHolders.size,
                supportedByHal = supportedByHal,
                enabled = enabledVirtCount > 0,
                strength = activeProfile.virtualizerStrength,
                expectedActive = expectedVirt,
                lastError = if (enabledVirtCount > 0 || !supportedByHal) null else lastActiveVirtualizerError
            )

            return Triple(globalDiag, trackedList, virtDiag)
        }
    }

    private fun shouldSkipGlobalSession0Locked(): Boolean {
        if (!globalSession0OemBlocked) return false
        val hasActivePlayers = sessionsRegistry.sessionIdsSnapshot().any { it > GLOBAL_OUTPUT_MIX_SESSION }
        return shouldSkipGlobalSession0Attach(
            globalSession0OemBlocked = globalSession0OemBlocked,
            dumpDiscoveryEnabled = dumpDiscoveryEnabled,
            hasActiveNonGlobalSessions = hasActivePlayers
        )
    }

    private fun ensureGlobalSessionIfAllowedLocked() {
        if (sessionsRegistry.contains(GLOBAL_OUTPUT_MIX_SESSION)) return
        // Once Global Session 0 is proven OEM-blocked (Error: -3), stop retrying it every tick
        if (globalSession0OemBlocked) {
            if (dumpDiscoveryEnabled && !globalSession0BypassLogged) {
                globalSession0BypassLogged = true
                AuraDiagnosticsLog.ok(
                    "DSP",
                    "Global Session 0 bypassed (OEM blocked) — using DUMP per-app sessions"
                )
            }
            return
        }
        ensureSessionLocked(GLOBAL_OUTPUT_MIX_SESSION, packageName = null, source = SessionSource.GLOBAL_MIX)
    }

    @Suppress("DEPRECATION")
    private fun checkVirtualizerHalDescriptorLocked() {
        if (virtualizerHalChecked) return
        virtualizerHalChecked = true
        try {
            val descriptors = AudioEffect.queryEffects()
            if (!descriptors.isNullOrEmpty()) {
                val hasVirtualizerUuid = descriptors.any { it.type == AudioEffect.EFFECT_TYPE_VIRTUALIZER }
                if (!hasVirtualizerUuid) {
                    virtualizerHalUnsupported = true
                    if (!virtualizerHalNoticeLogged) {
                        virtualizerHalNoticeLogged = true
                        AuraDiagnosticsLog.info(
                            "VIRT",
                            "Virtualizer UUID absent in device HAL — using AirPods Pro 3 EQ Spatial Curve"
                        )
                    }
                }
            }
        } catch (_: Throwable) {
            // Leave virtualizerHalUnsupported=false so active sessions can still attempt attachment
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
        val retryAt = sessionRetryAfterElapsedMs[audioSessionId] ?: 0L
        if (!shouldRetrySession(SystemClock.elapsedRealtime(), retryAt)) return null

        val isGlobal = audioSessionId == GLOBAL_OUTPUT_MIX_SESSION
        if (isGlobal && globalSession0OemBlocked) {
            return null
        }

        checkVirtualizerHalDescriptorLocked()

        val (virt, virtErr) = if (virtualizerHalUnsupported) {
            null to null
        } else {
            createVirtualizerWithPriority(audioSessionId, logOnFailure = false)
        }
        if (!isGlobal) {
            if (virt != null) {
                virtualizerHalUnsupported = false
                lastActiveVirtualizerError = null
            } else if (virtErr != null) {
                if (isOemBlockedGlobalSessionError(virtErr)) {
                    virtualizerHalUnsupported = true
                    lastActiveVirtualizerError = null
                    if (!virtualizerHalNoticeLogged) {
                        virtualizerHalNoticeLogged = true
                        AuraDiagnosticsLog.info(
                            "VIRT",
                            "Virtualizer unsupported by device HAL — using EQ Spatial Curve"
                        )
                    }
                } else {
                    lastActiveVirtualizerError = virtErr
                    AuraDiagnosticsLog.warn("VIRT", "Virtualizer(s=$audioSessionId) unavailable: $virtErr")
                }
            }
        }

        val (dp, dpCreateErr) = createDynamicsProcessingWithPriority(audioSessionId, logOnFailure = !isGlobal)
        var dpApplyErr: String? = dpCreateErr
        val dpApplied = if (dp != null) {
            val (ok, err) = initializeNewDynamicsProcessing(dp, appliedProfile, appliedBalance)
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
            if (isGlobal) {
                lastGlobalDpError = null
                globalSession0OemBlocked = false
            }
            val (initLeftDb, initRightDb) = AuraDspTuning.computePerChannelInputGainDb(
                profileInputGainDb = appliedProfile.inputGainDb,
                normalizedBalance = appliedBalance
            )
            val createdHolder = SessionDspHolder(
                audioSessionId = audioSessionId,
                packageName = packageName,
                source = source,
                dynamicsProcessing = dp,
                virtualizer = virt
            ).apply {
                // Config constructor already applied initial 12-band Pre-EQ, 3-band MBC, and Limiter cleanly
                lastAppliedGainsDb = clampGainsCopy(appliedProfile.preEqGainsDb)
                lastAppliedMbcBands = appliedProfile.mbcBands
                lastAppliedLimiter = appliedProfile.limiter
                lastAppliedLeftInputGainDb = initLeftDb
                lastAppliedRightInputGainDb = initRightDb
            }
            virt?.let {
                applyVirtualizer(
                    holder = createdHolder,
                    virtualizer = it,
                    strength = appliedProfile.virtualizerStrength,
                    recordActiveDiag = !isGlobal
                )
            }
            AuraDiagnosticsLog.ok(
                "DSP",
                "Attached DynamicsProcessing(session=$audioSessionId, ${packageName ?: source.label}, enabled=$dpEnabled, hasControl=$dpHasControl)"
            )
            createdHolder
        } else {
            val failureReason = dpApplyErr ?: when {
                dp == null -> "DynamicsProcessing constructor returned null"
                !dpEnabled -> "enabled=false after apply"
                !dpHasControl -> "hasControl=false (blocked by OEM/Android 15)"
                else -> "apply failed"
            }
            if (isGlobal) {
                lastGlobalDpError = failureReason
            }
            dp?.let { releaseDynamicsProcessingSafely(it) }

            // Legacy BassBoost strictly disabled (0) across all modes — fallback uses Equalizer + Virtualizer only
            val fallbackEq = createEqualizerWithPriority(audioSessionId, logOnFailure = !isGlobal)
            val eqOk = fallbackEq?.let { applyFallbackEqualizer(it, appliedProfile) } == true

            val fallbackHolder = SessionDspHolder(
                audioSessionId = audioSessionId,
                packageName = packageName,
                source = source,
                dynamicsProcessing = null,
                virtualizer = virt,
                fallbackEqualizer = fallbackEq
            )
            virt?.let {
                applyVirtualizer(
                    holder = fallbackHolder,
                    virtualizer = it,
                    strength = appliedProfile.virtualizerStrength,
                    recordActiveDiag = !isGlobal
                )
            }

            if (eqOk) {
                AuraDiagnosticsLog.info(
                    "DSP",
                    "Fallback active on session=$audioSessionId (EQ=$eqOk, BassBoost=OFF, Virt=${virt != null})"
                )
            } else if (isGlobal && isOemBlockedGlobalSessionError(failureReason)) {
                globalSession0OemBlocked = true
                if (dumpDiscoveryEnabled) {
                    if (!globalSession0BypassLogged) {
                        globalSession0BypassLogged = true
                        AuraDiagnosticsLog.ok(
                            "DSP",
                            "Global Session 0 bypassed (OEM blocked: $failureReason) — using DUMP per-app sessions"
                        )
                    }
                } else {
                    AuraDiagnosticsLog.warn(
                        "DSP",
                        "Global Session 0 blocked by OEM ($failureReason) — grant DUMP for YouTube/TikTok/Telegram"
                    )
                }
            } else {
                AuraDiagnosticsLog.error(
                    "DSP",
                    "Both DynamicsProcessing & Fallback EQ failed on session=$audioSessionId ($failureReason)"
                )
            }

            fallbackHolder
        }

        if (!holder.hasAnyEffect) {
            sessionRetryAfterElapsedMs[audioSessionId] =
                SystemClock.elapsedRealtime() + SESSION_REATTACH_BACKOFF_MS
            return null
        }

        val previous = sessionsRegistry.put(audioSessionId, holder)
        sessionRetryAfterElapsedMs.remove(audioSessionId)
        if (previous != null && previous !== holder) {
            releaseHolderSafely(previous)
        }
        return holder
    }

    /**
     * Applies [profile] & Stereo Balance IN-PLACE across all attached sessions without ever
     * calling release() or recreating live DynamicsProcessing instances during mode/scene ramps.
     */
    private fun applyStateToAllSessionsLocked(
        profile: AuraDspProfile = appliedProfile,
        balance: Float = appliedBalance
    ) {
        for ((_, holder) in sessionsRegistry.entriesSnapshot()) {
            applyStateToHolder(holder, profile, balance)
        }
    }

    private fun applyStateToHolder(
        holder: SessionDspHolder,
        profile: AuraDspProfile = appliedProfile,
        balance: Float = appliedBalance
    ): Boolean {
        val isGlobal = holder.audioSessionId == GLOBAL_OUTPUT_MIX_SESSION
        val primaryOk = if (holder.dynamicsProcessing != null) {
            val (applied, err) = applyDynamicsProcessingInPlace(
                holder = holder,
                dp = holder.dynamicsProcessing,
                profile = profile,
                balance = balance
            )
            if (isGlobal) {
                val enabled = safeAudioFxFlag { holder.dynamicsProcessing.enabled }
                val hasControl = safeAudioFxFlag { holder.dynamicsProcessing.hasControl() }
                lastGlobalDpError = when {
                    err != null -> err
                    !enabled -> "enabled=false"
                    !hasControl -> "hasControl=false"
                    else -> null
                }
            }
            applied
        } else {
            holder.fallbackEqualizer?.let { applyFallbackEqualizer(it, profile) } ?: true
        }
        holder.virtualizer?.let {
            applyVirtualizer(
                holder = holder,
                virtualizer = it,
                strength = profile.virtualizerStrength,
                recordActiveDiag = !isGlobal
            )
        }
        return primaryOk
    }

    private fun createDynamicsProcessingWithPriority(
        audioSessionId: Int,
        logOnFailure: Boolean = true
    ): Pair<DynamicsProcessing?, String?> {
        val config = buildSharedConfig(appliedProfile)
        return createWithPriorityFallback("DynamicsProcessing(s=$audioSessionId)", logOnFailure) { priority ->
            DynamicsProcessing(priority, audioSessionId, config)
        }
    }

    @Suppress("DEPRECATION")
    private fun createVirtualizerWithPriority(
        audioSessionId: Int,
        logOnFailure: Boolean = true
    ): Pair<Virtualizer?, String?> {
        return createWithPriorityFallback("Virtualizer(s=$audioSessionId)", logOnFailure) { priority ->
            Virtualizer(priority, audioSessionId)
        }
    }

    private fun createEqualizerWithPriority(
        audioSessionId: Int,
        logOnFailure: Boolean = true
    ): Equalizer? {
        return createWithPriorityFallback("Equalizer(s=$audioSessionId)", logOnFailure) { priority ->
            Equalizer(priority, audioSessionId)
        }.first
    }

    private inline fun <T> createWithPriorityFallback(
        label: String,
        logOnFailure: Boolean,
        factory: (priority: Int) -> T
    ): Pair<T?, String?> {
        var lastError: String? = null
        for (priority in EFFECT_PRIORITIES) {
            try {
                return factory(priority) to null
            } catch (e: IllegalArgumentException) {
                lastError = "${e.javaClass.simpleName}: ${e.message ?: "invalid arg"}"
            } catch (e: UnsupportedOperationException) {
                val msg = "${e.javaClass.simpleName}: ${e.message ?: "unsupported"}"
                if (logOnFailure) {
                    AuraDiagnosticsLog.warn("FX", "$label unsupported: $msg")
                }
                return null to msg
            } catch (e: RuntimeException) {
                lastError = "${e.javaClass.simpleName}: ${e.message ?: "runtime error"}"
                // Error: -3 (INVALID_OPERATION / OEM blocked) will not change at lower priorities
                if (isOemBlockedGlobalSessionError(lastError)) break
            }
        }
        if (logOnFailure && lastError != null) {
            AuraDiagnosticsLog.error("FX", "$label failed: $lastError")
        }
        return null to lastError
    }

    private fun buildSharedConfig(profile: AuraDspProfile): DynamicsProcessing.Config {
        val preEq = buildPreEqStage(profile)
        val mbc = buildMbcStage(profile)
        val limiter = buildLimiterStage(profile.limiter)

        // Strictly 12 Pre-EQ + 3 MBC = 15 bands (<= 16 for Android 15 AIDL).
        // Both Pre-EQ and MBC stay structurally enabled (0 dB flat + 1:1 unity MBC in Natural)
        // so live mode switches update bands in-place with zero stage-toggle clicks or volume drops.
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

    /**
     * One-time activation of a freshly created [DynamicsProcessing] instance whose initial 12-band
     * Pre-EQ, 3-band MBC, and Limiter were already loaded via [buildSharedConfig].
     */
    private fun initializeNewDynamicsProcessing(
        dp: DynamicsProcessing,
        profile: AuraDspProfile,
        balance: Float
    ): Pair<Boolean, String?> {
        return try {
            val (leftDb, rightDb) = AuraDspTuning.computePerChannelInputGainDb(
                profileInputGainDb = profile.inputGainDb,
                normalizedBalance = balance
            )
            if (abs(leftDb - rightDb) < 0.001f) {
                dp.setInputGainAllChannelsTo(leftDb)
            } else {
                dp.setInputGainbyChannel(CHANNEL_LEFT, leftDb)
                dp.setInputGainbyChannel(CHANNEL_RIGHT, rightDb)
            }
            if (!safeAudioFxFlag { dp.enabled }) {
                dp.enabled = true
            }
            true to null
        } catch (e: RuntimeException) {
            val msg = "${e.javaClass.simpleName}: ${e.message ?: "init error"}"
            AuraDiagnosticsLog.error("DSP", "initializeNewDynamicsProcessing failed", e)
            false to msg
        }
    }

    /**
     * Zero-click live parameter update on an ALREADY-ATTACHED [DynamicsProcessing] instance.
     * Updates combined headroom + Stereo Balance inputGain, changed 12-band Pre-EQ bands, changed
     * 3-band MBC bands, and Limiter in-place without ever releasing or recreating the session.
     */
    private fun applyDynamicsProcessingInPlace(
        holder: SessionDspHolder,
        dp: DynamicsProcessing,
        profile: AuraDspProfile,
        balance: Float
    ): Pair<Boolean, String?> {
        return try {
            // 1. Combined mode headroom inputGain + Stage 2 Stereo Balance per-channel gain
            val (targetLeftDb, targetRightDb) = AuraDspTuning.computePerChannelInputGainDb(
                profileInputGainDb = profile.inputGainDb,
                normalizedBalance = balance
            )
            val prevL = holder.lastAppliedLeftInputGainDb
            val prevR = holder.lastAppliedRightInputGainDb
            if (prevL == null || prevR == null ||
                abs(prevL - targetLeftDb) >= 0.01f ||
                abs(prevR - targetRightDb) >= 0.01f
            ) {
                if (abs(targetLeftDb - targetRightDb) < 0.001f) {
                    dp.setInputGainAllChannelsTo(targetLeftDb)
                } else {
                    dp.setInputGainbyChannel(CHANNEL_LEFT, targetLeftDb)
                    dp.setInputGainbyChannel(CHANNEL_RIGHT, targetRightDb)
                }
                holder.lastAppliedLeftInputGainDb = targetLeftDb
                holder.lastAppliedRightInputGainDb = targetRightDb
            }

            // 2. Click-free in-place 12-band Pre-EQ gain updates (changed bands only)
            val targetGains = clampGainsCopy(profile.preEqGainsDb)
            val changedBands = computeChangedEqBandIndices(holder.lastAppliedGainsDb, targetGains)
            for (bandIdx in changedBands) {
                val cutoffHz = AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ[bandIdx]
                dp.setPreEqBandAllChannelsTo(
                    bandIdx,
                    DynamicsProcessing.EqBand(true, cutoffHz, targetGains[bandIdx])
                )
            }
            if (changedBands.isNotEmpty() || holder.lastAppliedGainsDb == null) {
                holder.lastAppliedGainsDb = targetGains
            }

            // 3. Click-free in-place 3-band MBC updates (changed bands only)
            val targetMbcBands = profile.mbcBands
            val changedMbcBands = computeChangedMbcBandIndices(holder.lastAppliedMbcBands, targetMbcBands)
            for (bandIdx in changedMbcBands) {
                val spec = targetMbcBands.getOrElse(bandIdx) { AuraDspTuning.NATURAL_MBC_BANDS[bandIdx] }
                dp.setMbcBandAllChannelsTo(bandIdx, buildMbcBand(spec))
            }
            if (changedMbcBands.isNotEmpty() || holder.lastAppliedMbcBands == null) {
                holder.lastAppliedMbcBands = targetMbcBands
            }

            // 4. In-place Output Limiter update (only when limiter parameters or enabled state changed)
            if (shouldUpdateLimiter(holder.lastAppliedLimiter, profile.limiter)) {
                dp.setLimiterAllChannelsTo(buildLimiterStage(profile.limiter))
                holder.lastAppliedLimiter = profile.limiter
            }

            // 5. Avoid redundant EFFECT_CMD_ENABLE IPC when already enabled
            if (!safeAudioFxFlag { dp.enabled }) {
                dp.enabled = true
            }
            true to null
        } catch (e: RuntimeException) {
            val msg = "${e.javaClass.simpleName}: ${e.message ?: "apply error"}"
            AuraDiagnosticsLog.error("DSP", "applyDynamicsProcessingInPlace failed", e)
            false to msg
        }
    }

    private fun clampGainsCopy(gainsDb: FloatArray): FloatArray {
        return FloatArray(AuraDspTuning.EQ_BAND_COUNT) { idx ->
            gainsDb.getOrElse(idx) { 0f }
                .coerceIn(AuraDspTuning.MIN_EQ_GAIN_DB, AuraDspTuning.MAX_EQ_GAIN_DB)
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
        } catch (e: UnsupportedOperationException) {
            AuraDiagnosticsLog.error("FX", "Fallback Equalizer unsupported", e)
            false
        } catch (e: RuntimeException) {
            AuraDiagnosticsLog.error("FX", "Fallback Equalizer apply failed", e)
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun applyVirtualizer(
        holder: SessionDspHolder,
        virtualizer: Virtualizer,
        strength: Int,
        recordActiveDiag: Boolean
    ) {
        try {
            val clamped = strength.coerceIn(0, AuraDspTuning.MAX_VIRTUALIZER_STRENGTH)
            val prevStrength = holder.lastAppliedVirtualizerStrength
            val currentlyEnabled = safeAudioFxFlag { virtualizer.enabled }
            if (clamped <= 0) {
                if (currentlyEnabled) {
                    virtualizer.enabled = false
                }
            } else {
                if (prevStrength != clamped && safeAudioFxFlag { virtualizer.strengthSupported }) {
                    // OEM-safe strength clamping fallback (handles devices with lower max virtualizer caps)
                    var applied = false
                    for (candidate in intArrayOf(clamped, minOf(clamped, 850), minOf(clamped, 700))) {
                        try {
                            virtualizer.setStrength(candidate.toShort())
                            applied = true
                            break
                        } catch (_: IllegalArgumentException) {
                            // Try safer lower ceiling
                        }
                    }
                    if (!applied) {
                        virtualizer.setStrength(minOf(clamped, 500).toShort())
                    }
                }
                if (!currentlyEnabled) {
                    virtualizer.enabled = true
                }
            }
            holder.lastAppliedVirtualizerStrength = clamped
            if (recordActiveDiag) {
                lastActiveVirtualizerError = null
            }
        } catch (e: UnsupportedOperationException) {
            if (recordActiveDiag) {
                virtualizerHalUnsupported = true
                lastActiveVirtualizerError = null
            }
        } catch (e: RuntimeException) {
            if (recordActiveDiag) {
                lastActiveVirtualizerError = "${e.javaClass.simpleName}: ${e.message ?: "Virtualizer error"}"
            }
            AuraDiagnosticsLog.warn("VIRT", "Virtualizer apply error: ${e.javaClass.simpleName}")
        }
    }

    private fun buildPreEqStage(profile: AuraDspProfile): DynamicsProcessing.Eq {
        // Keep 12-band Pre-EQ permanently enabled so mode/scene ramps never toggle stage enable
        val eq = DynamicsProcessing.Eq(true, true, AuraDspTuning.EQ_BAND_COUNT)
        for (bandIdx in 0 until AuraDspTuning.EQ_BAND_COUNT) {
            val cutoffHz = AuraDspTuning.EQ_CUTOFF_FREQUENCIES_HZ[bandIdx]
            val gainDb = profile.preEqGainsDb.getOrElse(bandIdx) { 0f }
                .coerceIn(AuraDspTuning.MIN_EQ_GAIN_DB, AuraDspTuning.MAX_EQ_GAIN_DB)
            eq.setBand(bandIdx, DynamicsProcessing.EqBand(true, cutoffHz, gainDb))
        }
        return eq
    }

    private fun buildMbcStage(profile: AuraDspProfile): DynamicsProcessing.Mbc {
        // Keep 3-band MBC structurally enabled so mode/scene ramps update cleanly in-place
        val mbc = DynamicsProcessing.Mbc(true, true, AuraDspTuning.MBC_BAND_COUNT)
        for (bandIdx in 0 until AuraDspTuning.MBC_BAND_COUNT) {
            val spec = profile.mbcBands.getOrElse(bandIdx) { AuraDspTuning.NATURAL_MBC_BANDS[bandIdx] }
            mbc.setBand(bandIdx, buildMbcBand(spec))
        }
        return mbc
    }

    private fun buildMbcBand(spec: MbcBandSpec): DynamicsProcessing.MbcBand {
        return DynamicsProcessing.MbcBand(
            spec.enabled,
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
        private const val MANUAL_RAMP_STEP_MS = 20L
        private const val AI_SCENE_RAMP_STEP_MS = 25L
        private const val SESSION_REATTACH_BACKOFF_MS = 15_000L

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
         * Pure, unit-testable diff helper returning only the Pre-EQ band indices whose gain changed
         * by at least [epsilonDb] so live mode switches update bands in-place with minimal IPC.
         */
        fun computeChangedEqBandIndices(
            previousGainsDb: FloatArray?,
            targetGainsDb: FloatArray,
            epsilonDb: Float = 0.01f
        ): List<Int> {
            val bandCount = minOf(AuraDspTuning.EQ_BAND_COUNT, targetGainsDb.size)
            if (previousGainsDb == null || previousGainsDb.size < bandCount) {
                return (0 until bandCount).toList()
            }
            val changed = ArrayList<Int>(bandCount)
            for (i in 0 until bandCount) {
                if (abs(targetGainsDb[i] - previousGainsDb[i]) >= epsilonDb) {
                    changed.add(i)
                }
            }
            return changed
        }

        /**
         * Pure, unit-testable diff helper returning only MBC band indices whose parameters changed
         * so live mode switches update MBC bands in-place with zero stage reset.
         */
        fun computeChangedMbcBandIndices(
            previousBands: List<MbcBandSpec>?,
            targetBands: List<MbcBandSpec>
        ): List<Int> {
            val bandCount = minOf(AuraDspTuning.MBC_BAND_COUNT, targetBands.size)
            if (previousBands == null || previousBands.size < bandCount) {
                return (0 until bandCount).toList()
            }
            val changed = ArrayList<Int>(bandCount)
            for (i in 0 until bandCount) {
                if (previousBands[i] != targetBands[i]) {
                    changed.add(i)
                }
            }
            return changed
        }

        /**
         * Pure, unit-testable diff helper ensuring [DynamicsProcessing.setLimiterAllChannelsTo]
         * is called only when the Limiter configuration actually changes.
         */
        fun shouldUpdateLimiter(previous: LimiterSpec?, target: LimiterSpec): Boolean {
            return previous == null || previous != target
        }

        /**
         * Pure, unit-testable policy deciding whether to fall back from [DynamicsProcessing] to
         * standard Android [Equalizer] + [Virtualizer] on an audio session.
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
         * Detects OEM Audio HAL rejection errors (e.g., `Error: -3` / `ERROR_INVALID_OPERATION` /
         * `Cannot initialize effect engine`) on Android 15 so blocked `session=0` retries stop cleanly.
         */
        fun isOemBlockedGlobalSessionError(errorMessage: String?): Boolean {
            if (errorMessage.isNullOrBlank()) return false
            return errorMessage.contains("Error: -3", ignoreCase = true) ||
                errorMessage.contains("Cannot initialize effect engine", ignoreCase = true) ||
                errorMessage.contains("INVALID_OPERATION", ignoreCase = true) ||
                errorMessage.contains("UnsupportedOperation", ignoreCase = true)
        }

        /**
         * Pure, unit-testable policy deciding when to bypass `session=0` completely because OEM
         * HAL rejected it and `DUMP` per-app session discovery (or active player sessions) handles DSP.
         */
        fun shouldSkipGlobalSession0Attach(
            globalSession0OemBlocked: Boolean,
            dumpDiscoveryEnabled: Boolean,
            hasActiveNonGlobalSessions: Boolean
        ): Boolean {
            return globalSession0OemBlocked && (dumpDiscoveryEnabled || hasActiveNonGlobalSessions)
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
            if (usingLegacyFallback || (!dpExists && fallbackEqExists)) {
                if (!fallbackEqExists || !fallbackEqEnabled || !fallbackEqHasControl) return true
            } else if (dpExists) {
                if (!dpEnabled || !dpHasControl) return true
            } else if (!virtualizerExists) {
                // A holder without a primary DSP may still be a valid Virtualizer-only fallback.
                // A holder with no effects is never registered, so there is nothing to heal here.
                return false
            }
            if (virtualizerExpected && virtualizerExists && (!virtualizerEnabled || !virtualizerHasControl)) {
                return true
            }
            return false
        }

        /** Retry after a per-session cooldown, preventing repeated callback-driven effect thrash. */
        fun shouldRetrySession(nowElapsedMs: Long, retryAfterElapsedMs: Long): Boolean =
            nowElapsedMs >= retryAfterElapsedMs

        /** Stable choice prevents hash-map iteration order from rebinding the AI Visualizer. */
        fun selectPrimaryPlayerSessionId(sessionIds: Iterable<Int>): Int? =
            sessionIds.asSequence().filter { it > GLOBAL_OUTPUT_MIX_SESSION }.minOrNull()
    }
}
