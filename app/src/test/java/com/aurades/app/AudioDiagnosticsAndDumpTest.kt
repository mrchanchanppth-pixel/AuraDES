package com.aurades.app

import com.aurades.app.audio.AudioDiagnosticsSnapshot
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
                supported = true,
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
}
