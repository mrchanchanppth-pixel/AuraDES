package com.aurades.app

import com.aurades.app.bluetooth.BluetoothCodecMapper
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.CustomFocusTrack
import com.aurades.app.data.CustomFocusTrackCodec
import com.aurades.app.data.FocusSoundOption
import com.aurades.app.data.OnboardingWizardLogic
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
    fun onboardingWizard_enforcesMandatorySteps1And2ConfiguredStep3AndOptionalStep4() {
        assertEquals(4, OnboardingWizardLogic.TOTAL_STEPS)

        // Step 1 (Bluetooth): mandatory
        assertFalse(OnboardingWizardLogic.canAdvanceStep(0, bluetoothGranted = false, notificationsGranted = true, batteryConfigured = true))
        assertTrue(OnboardingWizardLogic.canAdvanceStep(0, bluetoothGranted = true, notificationsGranted = false, batteryConfigured = false))

        // Step 2 (Notifications): mandatory
        assertFalse(OnboardingWizardLogic.canAdvanceStep(1, bluetoothGranted = true, notificationsGranted = false, batteryConfigured = true))
        assertTrue(OnboardingWizardLogic.canAdvanceStep(1, bluetoothGranted = true, notificationsGranted = true, batteryConfigured = false))

        // Step 3 (Unrestricted Battery): requires configuration
        assertFalse(OnboardingWizardLogic.canAdvanceStep(2, bluetoothGranted = true, notificationsGranted = true, batteryConfigured = false))
        assertTrue(OnboardingWizardLogic.canAdvanceStep(2, bluetoothGranted = true, notificationsGranted = true, batteryConfigured = true))

        // Step 4 (DUMP / USB Debugging): optional — Start Using AuraPod is ALWAYS enabled
        assertTrue(OnboardingWizardLogic.canAdvanceStep(3, bluetoothGranted = true, notificationsGranted = true, batteryConfigured = true))
        assertTrue(OnboardingWizardLogic.canAdvanceStep(3, bluetoothGranted = false, notificationsGranted = false, batteryConfigured = false))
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
