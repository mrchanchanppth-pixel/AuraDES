package com.aurades.app

import com.aurades.app.bluetooth.BluetoothCodecMapper
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.CustomFocusTrack
import com.aurades.app.data.CustomFocusTrackCodec
import com.aurades.app.data.FocusSoundOption
import com.aurades.app.data.PermissionGateLogic
import com.aurades.app.data.RequiredPermissionItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingAndConnectionGateTest {

    @Test
    fun connectionGate_requiresBluetoothOnAndTargetMonsterAuraFitD02Connected() {
        // Bluetooth OFF -> ALWAYS false even if cached device name matches
        assertFalse(BluetoothCodecMapper.isTargetAuraConnected(false, "Monster Aura fit D02"))
        assertFalse(BluetoothCodecMapper.isTargetAuraConnected(false, "Aura fit D02"))

        // Bluetooth ON but non-target device or null -> false (never apply DSP to phone speakers or random devices)
        assertFalse(BluetoothCodecMapper.isTargetAuraConnected(true, null))
        assertFalse(BluetoothCodecMapper.isTargetAuraConnected(true, ""))
        assertFalse(BluetoothCodecMapper.isTargetAuraConnected(true, "Car Multimedia"))
        assertFalse(BluetoothCodecMapper.isTargetAuraConnected(true, "JBL Flip 6"))

        // Bluetooth ON AND Monster Aura fit D02 connected -> true
        assertTrue(BluetoothCodecMapper.isTargetAuraConnected(true, "Monster Aura fit D02"))
        assertTrue(BluetoothCodecMapper.isTargetAuraConnected(true, "Monster  Aura fit D02"))
        assertTrue(BluetoothCodecMapper.isTargetAuraConnected(true, "Aura fit D02"))
        assertTrue(BluetoothCodecMapper.isTargetAuraConnected(true, "aura fit d02"))
    }

    @Test
    fun strictOsPermissionGate_locksUntilAllThreeGrantedAndChainsSequentiallyWithZeroBypass() {
        // Sequential nextMissingPermission ordering: Bluetooth -> Notifications -> Unrestricted Battery -> null
        assertEquals(
            RequiredPermissionItem.BLUETOOTH,
            PermissionGateLogic.nextMissingPermission(
                bluetoothGranted = false,
                notificationsGranted = false,
                batteryUnrestricted = false
            )
        )
        assertEquals(
            RequiredPermissionItem.NOTIFICATIONS,
            PermissionGateLogic.nextMissingPermission(
                bluetoothGranted = true,
                notificationsGranted = false,
                batteryUnrestricted = false
            )
        )
        assertEquals(
            RequiredPermissionItem.UNRESTRICTED_BATTERY,
            PermissionGateLogic.nextMissingPermission(
                bluetoothGranted = true,
                notificationsGranted = true,
                batteryUnrestricted = false
            )
        )
        assertNull(
            PermissionGateLogic.nextMissingPermission(
                bluetoothGranted = true,
                notificationsGranted = true,
                batteryUnrestricted = true
            )
        )

        // Zero fake bypass: if ANY of the 3 OS grants is false, gate stays locked even if onboardingCompleted=true
        assertFalse(PermissionGateLogic.allGranted(false, true, true))
        assertFalse(PermissionGateLogic.allGranted(true, false, true))
        assertFalse(PermissionGateLogic.allGranted(true, true, false))
        assertTrue(PermissionGateLogic.allGranted(true, true, true))

        assertTrue(PermissionGateLogic.shouldShowPermissionGate(onboardingCompleted = true, bluetoothGranted = false, notificationsGranted = true, batteryUnrestricted = true))
        assertTrue(PermissionGateLogic.shouldShowPermissionGate(onboardingCompleted = true, bluetoothGranted = true, notificationsGranted = false, batteryUnrestricted = true))
        assertTrue(PermissionGateLogic.shouldShowPermissionGate(onboardingCompleted = true, bluetoothGranted = true, notificationsGranted = true, batteryUnrestricted = false))

        // First-time launch with all 3 already granted still shows Welcome until Continue tapped
        assertTrue(PermissionGateLogic.shouldShowPermissionGate(onboardingCompleted = false, bluetoothGranted = true, notificationsGranted = true, batteryUnrestricted = true))

        // Subsequent launches automatically skip Welcome gate while all 3 OS grants remain true
        assertFalse(PermissionGateLogic.shouldShowPermissionGate(onboardingCompleted = true, bluetoothGranted = true, notificationsGranted = true, batteryUnrestricted = true))
    }

    @Test
    fun customFocusTrackCodec_roundTripsJsonCleanlyAndHandlesCorruptInputSafely() {
        val tracks = listOf(
            CustomFocusTrack(
                id = "t1",
                displayName = "Midnight Rain (Lo-Fi)",
                uriString = "content://com.android.externalstorage.documents/document/primary%3AMusic%2Frain.mp3"
            ),
            CustomFocusTrack(
                id = "t2",
                displayName = "Forest Breeze",
                uriString = "content://com.android.providers.downloads.documents/document/42"
            )
        )

        val encoded = CustomFocusTrackCodec.encode(tracks)
        val decoded = CustomFocusTrackCodec.decode(encoded)
        assertEquals(tracks, decoded)

        // Empty & malformed JSON never throws
        assertTrue(CustomFocusTrackCodec.decode(null).isEmpty())
        assertTrue(CustomFocusTrackCodec.decode("").isEmpty())
        assertTrue(CustomFocusTrackCodec.decode("{invalid json").isEmpty())

        // UI state helpers resolve active uploaded track cleanly
        val idleState = AuraPodUiState(customFocusTracks = tracks, focusSound = FocusSoundOption.OFF, activeCustomFocusTrackId = null)
        assertNull(idleState.activeCustomFocusTrack)
        assertFalse(idleState.hasActiveFocusAudio)

        val customActiveState = idleState.copy(activeCustomFocusTrackId = "t1")
        assertEquals("Midnight Rain (Lo-Fi)", customActiveState.activeCustomFocusTrack?.displayName)
        assertTrue(customActiveState.hasActiveFocusAudio)
    }
}
