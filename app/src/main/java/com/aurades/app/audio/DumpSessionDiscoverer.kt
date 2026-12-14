package com.aurades.app.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Debug
import android.os.ParcelFileDescriptor
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream

data class RawDiscoveredTrack(
    val sessionId: Int,
    val uid: Int,
    val source: SessionSource
)

data class DiscoveredAudioSession(
    val sessionId: Int,
    val uid: Int,
    val packageName: String?,
    val source: SessionSource
)

data class DumpDiscoveryResult(
    val granted: Boolean,
    val sessions: List<DiscoveredAudioSession>,
    val statusDetail: String
)

/**
 * Sanctioned `android.permission.DUMP`-gated media session discoverer for Android 15.
 *
 * Strictly checks `checkSelfPermission(Manifest.permission.DUMP) == PERMISSION_GRANTED` before
 * attempting session discovery. Uses a two-layer strategy matching Wavelet / Poweramp Equalizer:
 * 1. `AudioPlaybackConfiguration` reflection (`getSessionId()` / `getAudioSessionId()`, `getClientUid()`, `getPlayerState()`)
 * 2. Public `android.os.Debug.dumpService("media.audio_flinger" / "audio")` parsed via a deadlock-free
 *    bounded pipe on a background thread when `AudioPlaybackConfiguration` is anonymized.
 */
object DumpSessionDiscoverer {

    private const val MAX_DUMP_BYTES = 512 * 1024
    private const val READER_JOIN_TIMEOUT_MS = 1_500L
    private const val PLAYER_STATE_STARTED = 2

    // Matches AudioFlinger active track table rows across Android 10-15:
    // e.g. "     42    yes    24609/10387      145      88 A 0x000"
    // or   "  S  42    yes    24609/10387      145      88 A 0x000"
    // or   "     57    yes          10387      145      88 A 0x000"
    private val AUDIO_FLINGER_ACTIVE_TRACK_REGEX = Regex(
        """^\s*(?:[A-Za-z]\s+)?\d+\s+yes\s+(\d+)(?:/(\d+))?\s+(\d+)\s+\d+"""
    )

    // Matches AudioService AudioPlaybackConfiguration lines:
    // e.g. "AudioPlaybackConfiguration piid:123 ... u/pid:10387/24609 state:started ... sessionId:145"
    private val AUDIO_SERVICE_SESSION_REGEX = Regex("""\bsession(?:Id)?[:=](\d+)\b""", RegexOption.IGNORE_CASE)
    private val AUDIO_SERVICE_UID_REGEX = Regex("""\bu(?:id)?/pid[:=](\d+)/\d+\b""", RegexOption.IGNORE_CASE)
    private val AUDIO_SERVICE_STARTED_REGEX = Regex("""\bstate[:=]started\b""", RegexOption.IGNORE_CASE)

    fun buildAdbGrantCommand(packageName: String): String =
        "adb shell pm grant $packageName android.permission.DUMP"

    fun isDumpPermissionGranted(context: Context): Boolean {
        return try {
            ContextCompat.checkSelfPermission(
                context.applicationContext,
                Manifest.permission.DUMP
            ) == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Discovers active third-party media audio sessions when `android.permission.DUMP` is granted.
     * Must be invoked off the main thread (e.g. `Dispatchers.IO`).
     */
    fun discoverActiveSessions(
        context: Context,
        configs: List<AudioPlaybackConfiguration>? = null,
        ownPackageName: String = context.applicationContext.packageName
    ): DumpDiscoveryResult {
        val appContext = context.applicationContext
        if (!isDumpPermissionGranted(appContext)) {
            return DumpDiscoveryResult(
                granted = false,
                sessions = emptyList(),
                statusDetail = "android.permission.DUMP not granted"
            )
        }

        val rawTracks = mutableListOf<RawDiscoveredTrack>()
        var reflectionNotes: String? = null

        // Layer 1: AudioPlaybackConfiguration reflection
        val effectiveConfigs = configs ?: try {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.activePlaybackConfigurations
        } catch (t: Throwable) {
            AuraDiagnosticsLog.warn("DUMP", "activePlaybackConfigurations failed: ${t.javaClass.simpleName}")
            emptyList()
        }

        if (effectiveConfigs.isNotEmpty()) {
            val reflected = inspectPlaybackConfigurations(effectiveConfigs) { err ->
                reflectionNotes = err
            }
            rawTracks.addAll(reflected)
        }

        // Layer 2: Public Debug.dumpService("media.audio_flinger") & ("audio") when Layer 1 yields none
        var dumpError: String? = null
        if (rawTracks.isEmpty()) {
            val flingerResult = dumpServiceText("media.audio_flinger")
            if (flingerResult.error != null) {
                dumpError = "audio_flinger: ${flingerResult.error}"
            } else if (!flingerResult.text.isNullOrBlank()) {
                val parsed = parseAudioFlingerTracks(flingerResult.text)
                rawTracks.addAll(parsed)
            }

            if (rawTracks.isEmpty()) {
                val audioResult = dumpServiceText("audio")
                if (audioResult.error != null) {
                    dumpError = listOfNotNull(dumpError, "audio: ${audioResult.error}").joinToString("; ")
                } else if (!audioResult.text.isNullOrBlank()) {
                    val parsed = parseAudioServiceDump(audioResult.text)
                    rawTracks.addAll(parsed)
                }
            }
        }

        val pm = appContext.packageManager
        val filtered = filterDiscoveredSessions(
            rawTracks = rawTracks,
            ownPackageName = ownPackageName,
            uidToPackage = { uid ->
                if (uid > 0) {
                    try {
                        pm.getPackagesForUid(uid)?.firstOrNull()
                    } catch (_: Exception) {
                        null
                    }
                } else {
                    null
                }
            }
        )

        val statusDetail = when {
            filtered.isNotEmpty() -> {
                val summary = filtered.joinToString(", ") { s ->
                    "${s.sessionId}(${s.packageName ?: s.source.label})"
                }
                "Discovered ${filtered.size} active session(s): $summary"
            }
            dumpError != null -> "DUMP active, 0 sessions ($dumpError)"
            reflectionNotes != null -> "DUMP active, 0 active media sessions ($reflectionNotes)"
            else -> "DUMP active, no third-party playback right now"
        }

        return DumpDiscoveryResult(
            granted = true,
            sessions = filtered,
            statusDetail = statusDetail
        )
    }

    private fun inspectPlaybackConfigurations(
        configs: List<AudioPlaybackConfiguration>,
        onFirstError: (String) -> Unit
    ): List<RawDiscoveredTrack> {
        val found = mutableListOf<RawDiscoveredTrack>()
        var reportedError = false

        for (config in configs) {
            try {
                // Skip non-started players if getPlayerState() is accessible
                val state = invokeIntMethodSafely(config, "getPlayerState")
                if (state != null && state != PLAYER_STATE_STARTED) {
                    continue
                }

                val sessionId = invokeIntMethodSafely(config, "getSessionId")
                    ?: invokeIntMethodSafely(config, "getAudioSessionId")
                    ?: 0
                val uid = invokeIntMethodSafely(config, "getClientUid") ?: -1

                if (sessionId > 0) {
                    found.add(
                        RawDiscoveredTrack(
                            sessionId = sessionId,
                            uid = uid,
                            source = SessionSource.DUMP_PLAYBACK_CALLBACK
                        )
                    )
                }
            } catch (t: Throwable) {
                if (!reportedError) {
                    reportedError = true
                    val msg = "${t.javaClass.simpleName}: ${t.message ?: "reflection blocked"}"
                    onFirstError(msg)
                    AuraDiagnosticsLog.warn("DUMP", "AudioPlaybackConfiguration reflection: $msg")
                }
            }
        }
        return found
    }

    private fun invokeIntMethodSafely(target: Any, methodName: String): Int? {
        return try {
            val method = target.javaClass.getMethod(methodName)
            (method.invoke(target) as? Number)?.toInt()
        } catch (_: NoSuchMethodException) {
            try {
                val declared = target.javaClass.getDeclaredMethod(methodName).apply {
                    isAccessible = true
                }
                (declared.invoke(target) as? Number)?.toInt()
            } catch (_: Throwable) {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private data class ServiceDumpOutput(val text: String?, val error: String?)

    /**
     * Reads a system service dump via public [Debug.dumpService] using a dedicated reader thread
     * draining a pipe so dumps larger than the kernel 64 KB pipe buffer can never deadlock.
     */
    private fun dumpServiceText(serviceName: String): ServiceDumpOutput {
        var readFd: ParcelFileDescriptor? = null
        var writeFd: ParcelFileDescriptor? = null
        return try {
            val pipe = ParcelFileDescriptor.createPipe()
            readFd = pipe[0]
            writeFd = pipe[1]

            val output = ByteArrayOutputStream()
            var readerFailure: Throwable? = null
            val captureReadFd = readFd

            val readerThread = Thread {
                try {
                    ParcelFileDescriptor.AutoCloseInputStream(captureReadFd).use { input ->
                        val chunk = ByteArray(8_192)
                        var captured = 0
                        while (true) {
                            val n = input.read(chunk)
                            if (n < 0) break
                            if (captured < MAX_DUMP_BYTES) {
                                val toWrite = minOf(n, MAX_DUMP_BYTES - captured)
                                output.write(chunk, 0, toWrite)
                                captured += toWrite
                            }
                        }
                    }
                } catch (t: Throwable) {
                    readerFailure = t
                }
            }.apply {
                isDaemon = true
                name = "AuraDumpReader-$serviceName"
                start()
            }

            val dumped = try {
                Debug.dumpService(serviceName, writeFd.fileDescriptor, emptyArray())
            } finally {
                try {
                    writeFd.close()
                } catch (_: Exception) {
                    // Ignore
                }
                writeFd = null
            }

            readerThread.join(READER_JOIN_TIMEOUT_MS)
            // readFd is owned and closed by AutoCloseInputStream inside readerThread
            readFd = null

            val text = output.toString(Charsets.UTF_8.name())
            when {
                readerFailure != null -> ServiceDumpOutput(null, readerFailure?.javaClass?.simpleName)
                text.contains("Permission Denial", ignoreCase = true) ->
                    ServiceDumpOutput(null, "Permission Denial (DUMP rejected by SELinux/HAL)")
                !dumped && text.isBlank() ->
                    ServiceDumpOutput(null, "Debug.dumpService returned false")
                else -> ServiceDumpOutput(text, null)
            }
        } catch (t: Throwable) {
            AuraDiagnosticsLog.error("DUMP", "dumpService($serviceName) failed", t)
            ServiceDumpOutput(null, "${t.javaClass.simpleName}: ${t.message ?: "failed"}")
        } finally {
            try {
                writeFd?.close()
            } catch (_: Exception) {
                // Ignore
            }
            try {
                readFd?.close()
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    /**
     * Pure, JVM-testable parser extracting active playback tracks (`Active = yes`, `Session > 0`)
     * from `dumpsys media.audio_flinger` output.
     */
    fun parseAudioFlingerTracks(dumpText: String): List<RawDiscoveredTrack> {
        if (dumpText.isBlank()) return emptyList()
        val tracks = mutableListOf<RawDiscoveredTrack>()
        for (rawLine in dumpText.lineSequence()) {
            if (!rawLine.contains("yes")) continue
            val match = AUDIO_FLINGER_ACTIVE_TRACK_REGEX.find(rawLine) ?: continue
            val firstClientNum = match.groupValues[1].toIntOrNull() ?: -1
            val secondClientNum = match.groupValues[2].toIntOrNull()
            val uid = secondClientNum ?: firstClientNum
            val sessionId = match.groupValues[3].toIntOrNull() ?: 0
            if (sessionId > 0) {
                tracks.add(
                    RawDiscoveredTrack(
                        sessionId = sessionId,
                        uid = uid,
                        source = SessionSource.DUMP_AUDIO_FLINGER
                    )
                )
            }
        }
        return tracks
    }

    /**
     * Pure, JVM-testable secondary parser extracting started `AudioPlaybackConfiguration` entries
     * with positive `sessionId` from `dumpsys audio` output.
     */
    fun parseAudioServiceDump(dumpText: String): List<RawDiscoveredTrack> {
        if (dumpText.isBlank()) return emptyList()
        val tracks = mutableListOf<RawDiscoveredTrack>()
        for (rawLine in dumpText.lineSequence()) {
            if (!AUDIO_SERVICE_STARTED_REGEX.containsMatchIn(rawLine)) continue
            val sessionMatch = AUDIO_SERVICE_SESSION_REGEX.find(rawLine) ?: continue
            val sessionId = sessionMatch.groupValues[1].toIntOrNull() ?: 0
            if (sessionId <= 0) continue
            val uid = AUDIO_SERVICE_UID_REGEX.find(rawLine)?.groupValues?.get(1)?.toIntOrNull() ?: -1
            tracks.add(
                RawDiscoveredTrack(
                    sessionId = sessionId,
                    uid = uid,
                    source = SessionSource.DUMP_AUDIO_SERVICE
                )
            )
        }
        return tracks
    }

    /**
     * Pure, JVM-testable deduplication & self-exclusion filter for discovered audio sessions.
     * Excludes invalid `sessionId <= 0` and any track belonging to [ownPackageName].
     */
    fun filterDiscoveredSessions(
        rawTracks: List<RawDiscoveredTrack>,
        ownPackageName: String,
        uidToPackage: (Int) -> String?
    ): List<DiscoveredAudioSession> {
        val bySession = LinkedHashMap<Int, DiscoveredAudioSession>()
        for (track in rawTracks) {
            if (track.sessionId <= 0) continue
            val resolvedPkg = uidToPackage(track.uid)?.takeIf { it.isNotBlank() }
            if (resolvedPkg != null && resolvedPkg == ownPackageName) continue

            val candidate = DiscoveredAudioSession(
                sessionId = track.sessionId,
                uid = track.uid,
                packageName = resolvedPkg,
                source = track.source
            )
            val existing = bySession[track.sessionId]
            if (existing == null || (existing.packageName == null && candidate.packageName != null)) {
                bySession[track.sessionId] = candidate
            }
        }
        return bySession.values.toList()
    }
}
