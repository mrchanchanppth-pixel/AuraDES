package com.aurades.app

import com.aurades.app.audio.AudioDiagnosticsSnapshot
import com.aurades.app.audio.AuraAudioEngine
import com.aurades.app.audio.DiagnosticLogEntry
import com.aurades.app.audio.DiagnosticLogLevel
import com.aurades.app.audio.DiagnosticRingBuffer
import com.aurades.app.audio.DumpDiscoveryDiagnostic
import com.aurades.app.audio.DumpSessionDiscoverer
import com.aurades.app.audio.GlobalSession0Diagnostic
import com.aurades.app.audio.PermissionsBatteryDiagnostic
import com.aurades.app.audio.RawDiscoveredTrack
import com.aurades.app.audio.SafeVolumeDiagnostic
import com.aurades.app.audio.SessionSource
import com.aurades.app.audio.TrackedSessionDiagnostic
import com.aurades.app.audio.VirtualizerDiagnostic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioDiagnosticsAndDumpTest {

    @Test
    fun diagnosticRingBuffer_enforces50EntryFifoCapAndFormatsCleanLines() {
        val buffer = DiagnosticRingBuffer(maxCapacity = DiagnosticRingBuffer.MAX_ENTRIES)
        assertEquals(50, buffer.maxCapacity)

        for (i in 1..65) {
            buffer.append(
                level = if (i % 2 == 0) DiagnosticLogLevel.OK else DiagnosticLogLevel.INFO,
                tag = "DSP",
                message = "Event #$i\nline2",
                timestamp = "12:00:%02d".format(i % 60)
            )
        }

        val entries = buffer.snapshot()
        assertEquals(50, entries.size)
        assertEquals("Event #16 line2", entries.first().message)
        assertEquals("Event #65 line2", entries.last().message)

        val formatted = DiagnosticRingBuffer.formatEntry(entries.first())
        assertEquals("[12:00:16] [OK/DSP] Event #16 line2", formatted)
        assertFalse("Formatted terminal line must be single-line", formatted.contains('\n'))
    }

    @Test
    fun diagnosticFullReport_includesAllSixCardsAdbCommandAndTerminalEntries() {
        val adbCmd = DumpSessionDiscoverer.buildAdbGrantCommand("com.aurades.app")
        assertEquals("adb shell pm grant com.aurades.app android.permission.DUMP", adbCmd)

        val snapshot = AudioDiagnosticsSnapshot(
            refreshedAt = "23:30:00",
            globalSession0 = GlobalSession0Diagnostic(
                initialized = true,
                enabled = true,
                hasControl = true,
                usingFallback = false
            ),
            dumpDiscovery = DumpDiscoveryDiagnostic(
                granted = false,
                adbCommand = adbCmd
            ),
            activeSessions = listOf(
                TrackedSessionDiagnostic(
                    sessionId = 0,
                    packageName = null,
                    source = SessionSource.GLOBAL_MIX,
                    stackLabel = "DynamicsProcessing",
                    healthy = true
                ),
                TrackedSessionDiagnostic(
                    sessionId = 145,
                    packageName = "com.spotify.music",
                    source = SessionSource.BROADCAST,
                    stackLabel = "DynamicsProcessing",
                    healthy = true
                )
            ),
            virtualizer = VirtualizerDiagnostic(
                activeSessionCount = 1,
                attachedPlayerSessionCount = 1,
                supportedByHal = true,
                enabled = true,
                strength = 500,
                expectedActive = true
            ),
            safeVolume = SafeVolumeDiagnostic(
                enabled = true,
                bluetoothRouted = true,
                currentStep = 10,
                maxStep = 15,
                limitIndex = 12,
                limitPercent = 85
            ),
            permissionsAndBattery = PermissionsBatteryDiagnostic(
                bluetoothGranted = true,
                notificationsGranted = true,
                batteryUnrestricted = false
            )
        )

        assertTrue(snapshot.globalSession0.isDynamicsProcessingHealthy)
        assertTrue(snapshot.virtualizer.isHealthy)
        assertTrue(snapshot.safeVolume.isHealthy)
        assertFalse(snapshot.permissionsAndBattery.allHealthy)
        assertEquals("Bluetooth ✓ • Notifications ✓ • Battery Unrestricted ✕", snapshot.permissionsAndBattery.formattedSummary())

        val report = DiagnosticRingBuffer.formatFullReport(
            snapshot = snapshot,
            entries = listOf(
                DiagnosticLogEntry("23:29:58", DiagnosticLogLevel.OK, "DSP", "Attached DynamicsProcessing(session=0)")
            )
        )
        assertTrue(report.contains("1. Global Session 0: OK"))
        assertTrue(report.contains("2. DUMP Discovery: MISSING"))
        assertTrue(report.contains(adbCmd))
        assertTrue(report.contains("Session 145 • com.spotify.music (Broadcast • DynamicsProcessing)"))
        assertTrue(report.contains("Step 10 / 15 (Cap: 12 at 85%)"))
        assertTrue(report.contains("[23:29:58] [OK/DSP] Attached DynamicsProcessing(session=0)"))
    }

    @Test
    fun parseAudioFlingerTracks_extractsOnlyActivePositiveSessionsAcrossAndroidFormats() {
        val sampleDump = """
            Output thread 0xb400007a12345600, name AudioOut_2D, tid 1234, type 0 (MIXER):
              3 Tracks of which 2 are active
              Type Id Active Client(pid/uid) Session Port Id S Flags Format Chn mask SRate
                   42    yes    24609/10387      208      88 A 0x000 00000001 00000003 48000
              S    43     no    12345/10210      146      89 I 0x000 00000001 00000003 44100
                   44    yes          10402      315      91 A 0x000 00000001 00000003 48000
                   45    yes    99999/10500        0      92 A 0x000 00000001 00000003 48000
              malformed garbage line yes abc/def xyz
        """.trimIndent()

        val parsed = DumpSessionDiscoverer.parseAudioFlingerTracks(sampleDump)
        assertEquals(2, parsed.size)
        assertEquals(208, parsed[0].sessionId)
        assertEquals(10387, parsed[0].uid)
        assertEquals(SessionSource.DUMP_AUDIO_FLINGER, parsed[0].source)

        assertEquals(315, parsed[1].sessionId)
        assertEquals(10402, parsed[1].uid)
        assertEquals(SessionSource.DUMP_AUDIO_FLINGER, parsed[1].source)
    }

    @Test
    fun parseAudioServiceDump_extractsStartedPlayersAndSkipsPausedOrZeroSessions() {
        val sampleAudioDump = """
            PlaybackActivityMonitor:
              AudioPlaybackConfiguration piid:101 deviceIds:[4] type:android.media.AudioTrack u/pid:10387/24609 state:started attr:AudioAttributes: usage=USAGE_MEDIA sessionId:208
              AudioPlaybackConfiguration piid:102 deviceIds:[4] type:android.media.AudioTrack u/pid:10411/25000 state:paused attr:AudioAttributes: usage=USAGE_MEDIA sessionId:209
              AudioPlaybackConfiguration piid:103 deviceIds:[4] type:android.media.AudioTrack u/pid:10412/25100 state:started attr:AudioAttributes: usage=USAGE_MEDIA sessionId:0
              AudioPlaybackConfiguration piid:104 deviceIds:[4] type:android.media.MediaPlayer uid/pid:10515/26000 state:started session:412
        """.trimIndent()

        val parsed = DumpSessionDiscoverer.parseAudioServiceDump(sampleAudioDump)
        assertEquals(2, parsed.size)
        assertEquals(208, parsed[0].sessionId)
        assertEquals(10387, parsed[0].uid)
        assertEquals(SessionSource.DUMP_AUDIO_SERVICE, parsed[0].source)

        assertEquals(412, parsed[1].sessionId)
        assertEquals(10515, parsed[1].uid)
    }

    @Test
    fun filterDiscoveredSessions_deduplicatesAndExcludesOwnAppAndInvalidSessions() {
        val raw = listOf(
            RawDiscoveredTrack(sessionId = 0, uid = 10387, source = SessionSource.DUMP_AUDIO_FLINGER),
            RawDiscoveredTrack(sessionId = -5, uid = 10387, source = SessionSource.DUMP_AUDIO_FLINGER),
            RawDiscoveredTrack(sessionId = 199, uid = 10999, source = SessionSource.DUMP_AUDIO_FLINGER),
            RawDiscoveredTrack(sessionId = 208, uid = -1, source = SessionSource.DUMP_PLAYBACK_CALLBACK),
            RawDiscoveredTrack(sessionId = 208, uid = 10387, source = SessionSource.DUMP_AUDIO_FLINGER),
            RawDiscoveredTrack(sessionId = 301, uid = 10410, source = SessionSource.DUMP_AUDIO_FLINGER)
        )

        val uidMap = mapOf(
            10999 to "com.aurades.app",
            10387 to "com.google.android.youtube",
            10410 to "com.zhiliaoapp.musically"
        )

        val filtered = DumpSessionDiscoverer.filterDiscoveredSessions(
            rawTracks = raw,
            ownPackageName = "com.aurades.app",
            uidToPackage = { uid -> uidMap[uid] }
        )

        assertEquals(2, filtered.size)
        assertEquals(208, filtered[0].sessionId)
        assertEquals("com.google.android.youtube", filtered[0].packageName)
        assertEquals(301, filtered[1].sessionId)
        assertEquals("com.zhiliaoapp.musically", filtered[1].packageName)
    }

    @Test
    fun globalSession0OemBypass_stopsRetrySpamAndReportsHealthyWhenDumpActive() {
        assertTrue(
            AuraAudioEngine.isOemBlockedGlobalSessionError(
                "RuntimeException: Cannot initialize effect engine for type: 7261676f-6d75-7369-6364-28e2fd3ac39e Error: -3"
            )
        )
        assertTrue(AuraAudioEngine.isOemBlockedGlobalSessionError("AudioEffect INVALID_OPERATION"))
        assertTrue(AuraAudioEngine.isOemBlockedGlobalSessionError("UnsupportedOperationException: no UUID"))
        assertFalse(AuraAudioEngine.isOemBlockedGlobalSessionError(null))
        assertFalse(AuraAudioEngine.isOemBlockedGlobalSessionError("hasControl=false"))

        // When session=0 is OEM-blocked and DUMP is enabled, skip retrying session=0
        assertTrue(
            AuraAudioEngine.shouldSkipGlobalSession0Attach(
                globalSession0OemBlocked = true,
                dumpDiscoveryEnabled = true,
                hasActiveNonGlobalSessions = false
            )
        )
        // If session=0 is NOT blocked, never skip it even when DUMP is enabled
        assertFalse(
            AuraAudioEngine.shouldSkipGlobalSession0Attach(
                globalSession0OemBlocked = false,
                dumpDiscoveryEnabled = true,
                hasActiveNonGlobalSessions = true
            )
        )

        // Diagnostic card #1 shows healthy Green checkmark & exact bypassed label
        val bypassed = GlobalSession0Diagnostic(
            initialized = false,
            enabled = false,
            hasControl = false,
            bypassedByDump = true,
            lastError = "RuntimeException: Error: -3"
        )
        assertTrue(bypassed.isHealthy)
        assertEquals("Bypassed — Using DUMP Per-App Sessions ✓", bypassed.summaryText)

        val report = DiagnosticRingBuffer.formatFullReport(
            snapshot = AudioDiagnosticsSnapshot(
                refreshedAt = "00:10:00",
                globalSession0 = bypassed,
                dumpDiscovery = DumpDiscoveryDiagnostic(granted = true, discoveredCount = 1)
            ),
            entries = emptyList()
        )
        assertTrue(report.contains("1. Global Session 0: OK - Bypassed — Using DUMP Per-App Sessions ✓"))
    }

    @Test
    fun virtualizerDiagnostic_reportsActiveAttachedPlayerSessionsAndCleanHalFallback() {
        // Active on 1 player session (e.g., Session 9369)
        val activeOne = VirtualizerDiagnostic(
            activeSessionCount = 1,
            attachedPlayerSessionCount = 1,
            supportedByHal = true,
            enabled = true,
            strength = 500,
            expectedActive = true
        )
        assertTrue(activeOne.isHealthy)
        assertEquals("Active on 1 session (500 / 1000)", activeOne.summaryText)

        // Active on 2 player sessions
        val activeTwo = VirtualizerDiagnostic(
            activeSessionCount = 2,
            attachedPlayerSessionCount = 2,
            supportedByHal = true,
            enabled = true,
            strength = 800,
            expectedActive = true
        )
        assertTrue(activeTwo.isHealthy)
        assertEquals("Active on 2 sessions (800 / 1000)", activeTwo.summaryText)

        // Device HAL lacks Virtualizer UUID completely -> graceful EQ Spatial Curve report without red error
        val halUnsupported = VirtualizerDiagnostic(
            activeSessionCount = 0,
            attachedPlayerSessionCount = 1,
            supportedByHal = false,
            enabled = false,
            strength = 500,
            expectedActive = true,
            lastError = null
        )
        assertTrue(halUnsupported.isHealthy)
        assertEquals("Unsupported by Device HAL — Using EQ Spatial Curve", halUnsupported.summaryText)

        // Natural 0% mode -> idle
        val naturalIdle = VirtualizerDiagnostic(
            activeSessionCount = 0,
            attachedPlayerSessionCount = 1,
            supportedByHal = true,
            enabled = false,
            strength = 0,
            expectedActive = false
        )
        assertTrue(naturalIdle.isHealthy)
        assertEquals("Supported • Idle (Natural 0%)", naturalIdle.summaryText)

        // Real error on active player session -> unhealthy
        val activeError = VirtualizerDiagnostic(
            activeSessionCount = 0,
            attachedPlayerSessionCount = 1,
            supportedByHal = true,
            enabled = false,
            strength = 500,
            expectedActive = true,
            lastError = "IllegalStateException"
        )
        assertFalse(activeError.isHealthy)
        assertEquals("Error on active session: IllegalStateException", activeError.summaryText)
    }
}
