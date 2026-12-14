package com.aurades.app.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DiagnosticLogLevel(val prefix: String) {
    INFO("INFO"),
    OK("OK"),
    WARN("WARN"),
    ERROR("ERR")
}

data class DiagnosticLogEntry(
    val timestamp: String,
    val level: DiagnosticLogLevel,
    val tag: String,
    val message: String
)

enum class SessionSource(val label: String) {
    GLOBAL_MIX("Global 0"),
    BROADCAST("Broadcast"),
    DUMP_PLAYBACK_CALLBACK("PlaybackCallback"),
    DUMP_AUDIO_FLINGER("AudioFlinger DUMP"),
    DUMP_AUDIO_SERVICE("AudioService DUMP"),
    APP_INTERNAL("App Internal")
}

data class TrackedSessionDiagnostic(
    val sessionId: Int,
    val packageName: String?,
    val source: SessionSource,
    val stackLabel: String,
    val healthy: Boolean
) {
    fun displayLabel(): String {
        val pkg = packageName?.takeIf { it.isNotBlank() }
        return when {
            sessionId == 0 -> "Session 0 • Global Mix ($stackLabel)"
            pkg != null -> "Session $sessionId • $pkg (${source.label} • $stackLabel)"
            else -> "Session $sessionId • ${source.label} ($stackLabel)"
        }
    }
}

data class GlobalSession0Diagnostic(
    val initialized: Boolean = false,
    val enabled: Boolean = false,
    val hasControl: Boolean = false,
    val usingFallback: Boolean = false,
    val fallbackHealthy: Boolean = false,
    val bypassedByDump: Boolean = false,
    val lastError: String? = null
) {
    val isDynamicsProcessingHealthy: Boolean
        get() = initialized && enabled && hasControl && !usingFallback

    val isHealthy: Boolean
        get() = isDynamicsProcessingHealthy || bypassedByDump

    val summaryText: String
        get() = when {
            isDynamicsProcessingHealthy -> "Initialized • enabled=true • hasControl=true"
            bypassedByDump -> "Bypassed — Using DUMP Per-App Sessions ✓"
            usingFallback && fallbackHealthy -> {
                val reason = lastError ?: "enabled=$enabled, hasControl=$hasControl"
                "Fallback EQ/BassBoost active (DP blocked: $reason)"
            }
            !initialized -> "Not Initialized (${lastError ?: "OEM HAL rejected DynamicsProcessing(0)"})"
            !hasControl -> "No Control (hasControl=false${lastError?.let { " • $it" }.orEmpty()})"
            !enabled -> "Disabled (enabled=false${lastError?.let { " • $it" }.orEmpty()})"
            else -> lastError ?: "Inactive"
        }
}

data class DumpDiscoveryDiagnostic(
    val granted: Boolean = false,
    val adbCommand: String = "",
    val discoveredCount: Int = 0,
    val lastStatus: String = ""
) {
    val summaryText: String
        get() = if (granted) {
            if (discoveredCount > 0) {
                "Granted (Active • $discoveredCount player session${if (discoveredCount == 1) "" else "s"} attached)"
            } else {
                "Granted (Active)"
            }
        } else {
            "Not Granted — Required on Android 15 for YouTube/TikTok/Telegram (Grant via ADB)"
        }
}

data class VirtualizerDiagnostic(
    val activeSessionCount: Int = 0,
    val attachedPlayerSessionCount: Int = 0,
    val supportedByHal: Boolean = true,
    val enabled: Boolean = false,
    val strength: Int = 0,
    val expectedActive: Boolean = false,
    val lastError: String? = null
) {
    val isHealthy: Boolean
        get() = when {
            activeSessionCount > 0 && enabled -> true
            !supportedByHal -> true
            !expectedActive && lastError == null -> true
            attachedPlayerSessionCount == 0 && lastError == null -> true
            else -> false
        }

    val summaryText: String
        get() = when {
            activeSessionCount > 0 && enabled -> {
                val noun = if (activeSessionCount == 1) "session" else "sessions"
                "Active on $activeSessionCount $noun ($strength / 1000)"
            }
            !supportedByHal -> "Unsupported by Device HAL — Using EQ Spatial Curve"
            !expectedActive -> "Supported • Idle (Natural 0%)"
            attachedPlayerSessionCount == 0 -> "Ready — Waiting for active media session"
            lastError != null -> "Error on active session: $lastError"
            else -> "Attached on $attachedPlayerSessionCount session(s) but disabled"
        }
}

data class SafeVolumeDiagnostic(
    val enabled: Boolean = false,
    val bluetoothRouted: Boolean = false,
    val currentStep: Int = 0,
    val maxStep: Int = 15,
    val limitIndex: Int = 12,
    val limitPercent: Int = 85
) {
    val isHealthy: Boolean
        get() = enabled && (!bluetoothRouted || currentStep <= limitIndex)

    val summaryText: String
        get() {
            val stateLabel = if (enabled) "Active" else "Off"
            val routeLabel = if (bluetoothRouted) "BT Audio" else "Phone Speaker"
            return "$stateLabel ($routeLabel) • Step $currentStep / $maxStep (Cap: $limitIndex at $limitPercent%)"
        }
}

data class PermissionsBatteryDiagnostic(
    val bluetoothGranted: Boolean = false,
    val notificationsGranted: Boolean = false,
    val batteryUnrestricted: Boolean = false
) {
    val allHealthy: Boolean
        get() = bluetoothGranted && notificationsGranted && batteryUnrestricted

    fun formattedSummary(): String {
        val bt = if (bluetoothGranted) "✓" else "✕"
        val notif = if (notificationsGranted) "✓" else "✕"
        val batt = if (batteryUnrestricted) "✓" else "✕"
        return "Bluetooth $bt • Notifications $notif • Battery Unrestricted $batt"
    }
}

data class AudioDiagnosticsSnapshot(
    val refreshedAt: String = "--:--:--",
    val globalSession0: GlobalSession0Diagnostic = GlobalSession0Diagnostic(),
    val dumpDiscovery: DumpDiscoveryDiagnostic = DumpDiscoveryDiagnostic(),
    val activeSessions: List<TrackedSessionDiagnostic> = emptyList(),
    val virtualizer: VirtualizerDiagnostic = VirtualizerDiagnostic(),
    val safeVolume: SafeVolumeDiagnostic = SafeVolumeDiagnostic(),
    val permissionsAndBattery: PermissionsBatteryDiagnostic = PermissionsBatteryDiagnostic()
)

/**
 * Pure, thread-safe fixed-capacity ring buffer capturing the last [maxCapacity] engine events.
 */
class DiagnosticRingBuffer(val maxCapacity: Int = MAX_ENTRIES) {
    private val lock = Any()
    private val deque = ArrayDeque<DiagnosticLogEntry>(maxCapacity)
    private val _entries = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    val entries: StateFlow<List<DiagnosticLogEntry>> = _entries.asStateFlow()

    fun append(
        level: DiagnosticLogLevel,
        tag: String,
        message: String,
        timestamp: String = currentTimestamp()
    ) {
        val cleanMessage = message.replace('\n', ' ').trim().take(240)
        val entry = DiagnosticLogEntry(
            timestamp = timestamp,
            level = level,
            tag = tag.trim().take(20),
            message = cleanMessage
        )
        val snapshot = synchronized(lock) {
            while (deque.size >= maxCapacity) {
                deque.removeFirst()
            }
            deque.addLast(entry)
            deque.toList()
        }
        _entries.value = snapshot
    }

    fun snapshot(): List<DiagnosticLogEntry> = synchronized(lock) { deque.toList() }

    fun clear() {
        synchronized(lock) {
            deque.clear()
        }
        _entries.value = emptyList()
    }

    companion object {
        const val MAX_ENTRIES = 50

        fun currentTimestamp(): String {
            return SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        }

        fun formatEntry(entry: DiagnosticLogEntry): String {
            return "[${entry.timestamp}] [${entry.level.prefix}/${entry.tag}] ${entry.message}"
        }

        fun formatFullReport(
            snapshot: AudioDiagnosticsSnapshot,
            entries: List<DiagnosticLogEntry>
        ): String {
            return buildString {
                appendLine("=== AuraPod Pro Audio Engine Diagnostics (${snapshot.refreshedAt}) ===")
                appendLine("1. Global Session 0: ${if (snapshot.globalSession0.isHealthy) "OK" else "ISSUE"} - ${snapshot.globalSession0.summaryText}")
                appendLine("2. DUMP Discovery: ${if (snapshot.dumpDiscovery.granted) "OK" else "MISSING"} - ${snapshot.dumpDiscovery.summaryText}")
                if (!snapshot.dumpDiscovery.granted && snapshot.dumpDiscovery.adbCommand.isNotBlank()) {
                    appendLine("   ADB Command: ${snapshot.dumpDiscovery.adbCommand}")
                }
                appendLine("3. Active Media Sessions (${snapshot.activeSessions.size}):")
                if (snapshot.activeSessions.isEmpty()) {
                    appendLine("   (none)")
                } else {
                    snapshot.activeSessions.forEach { session ->
                        val mark = if (session.healthy) "✓" else "✕"
                        appendLine("   $mark ${session.displayLabel()}")
                    }
                }
                appendLine("4. 3D Virtualizer: ${if (snapshot.virtualizer.isHealthy) "OK" else "ISSUE"} - ${snapshot.virtualizer.summaryText}")
                appendLine("5. Safe Volume Limiter: ${if (snapshot.safeVolume.isHealthy) "OK" else "ISSUE"} - ${snapshot.safeVolume.summaryText}")
                appendLine("6. Permissions & Battery: ${snapshot.permissionsAndBattery.formattedSummary()}")
                appendLine()
                appendLine("--- Live Diagnostic Terminal (last ${entries.size} events) ---")
                if (entries.isEmpty()) {
                    appendLine("(no events recorded yet)")
                } else {
                    entries.forEach { entry ->
                        appendLine(formatEntry(entry))
                    }
                }
            }.trimEnd()
        }
    }
}

/**
 * Process-wide diagnostic terminal singleton capturing the last 50 audio engine events.
 */
object AuraDiagnosticsLog {
    private val ringBuffer = DiagnosticRingBuffer(DiagnosticRingBuffer.MAX_ENTRIES)
    val entries: StateFlow<List<DiagnosticLogEntry>> = ringBuffer.entries

    fun info(tag: String, message: String) {
        ringBuffer.append(DiagnosticLogLevel.INFO, tag, message)
    }

    fun ok(tag: String, message: String) {
        ringBuffer.append(DiagnosticLogLevel.OK, tag, message)
    }

    fun warn(tag: String, message: String) {
        ringBuffer.append(DiagnosticLogLevel.WARN, tag, message)
    }

    fun error(tag: String, message: String, throwable: Throwable? = null) {
        val detail = if (throwable != null) {
            val type = throwable.javaClass.simpleName
            val reason = throwable.message?.takeIf { it.isNotBlank() }
            if (reason != null) "$message ($type: $reason)" else "$message ($type)"
        } else {
            message
        }
        ringBuffer.append(DiagnosticLogLevel.ERROR, tag, detail)
    }

    fun snapshot(): List<DiagnosticLogEntry> = ringBuffer.snapshot()
}
