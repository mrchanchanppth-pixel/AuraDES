package com.aurades.app

import com.aurades.app.bluetooth.BluetoothCodecMapper
import com.aurades.app.data.AppLanguage
import com.aurades.app.data.MainNavigationPolicy
import com.aurades.app.ui.components.CaseOpenOrbitPose
import com.aurades.app.ui.components.ChargingCase3DMotionSpec
import com.aurades.app.ui.components.EarbudOrbitPose
import com.aurades.app.ui.i18n.EnglishStrings
import com.aurades.app.ui.i18n.KhmerStrings
import com.aurades.app.ui.i18n.stringsForLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationAndArtworkTest {

    @Test
    fun mainNavigationPolicy_suppressesStaleConnectedStateAfterForgetUntilRealDisconnect() {
        // Normal connected state without forget -> effective connected is true
        assertTrue(
            MainNavigationPolicy.resolveEffectiveConnection(
                rawConnected = true,
                forgottenWhileConnected = false
            )
        )

        // Immediately after tapping Forget This Device while OS is still dropping ACL ->
        // effective connected MUST stay false (zero bounce-back into Sound Controls)
        assertFalse(
            MainNavigationPolicy.resolveEffectiveConnection(
                rawConnected = true,
                forgottenWhileConnected = true
            )
        )
        assertTrue(
            MainNavigationPolicy.nextForgottenSuppression(
                rawConnected = true,
                currentForgotten = true
            )
        )

        // Once Android finishes physically disconnecting Bluetooth, suppression resets automatically
        val afterDisconnect = MainNavigationPolicy.nextForgottenSuppression(
            rawConnected = false,
            currentForgotten = true
        )
        assertFalse(afterDisconnect)
        assertFalse(
            MainNavigationPolicy.resolveEffectiveConnection(
                rawConnected = false,
                forgottenWhileConnected = afterDisconnect
            )
        )

        // Subsequent fresh Bluetooth reconnection works cleanly again
        assertTrue(
            MainNavigationPolicy.resolveEffectiveConnection(
                rawConnected = true,
                forgottenWhileConnected = afterDisconnect
            )
        )
    }

    @Test
    fun mainNavigationPolicy_enforcesDisconnectGateWithoutAffectingSettings() {
        assertTrue(MainNavigationPolicy.shouldForceReturnToScanningOnDisconnect(false, "connected"))
        assertTrue(MainNavigationPolicy.shouldForceReturnToScanningOnDisconnect(false, "tuning_sub_bass"))
        assertTrue(MainNavigationPolicy.shouldForceReturnToScanningOnDisconnect(false, "utility_sleep_timer"))
        assertFalse(MainNavigationPolicy.shouldForceReturnToScanningOnDisconnect(false, "settings/home"))
        assertFalse(MainNavigationPolicy.shouldForceReturnToScanningOnDisconnect(false, "scanning"))
        assertFalse(MainNavigationPolicy.shouldForceReturnToScanningOnDisconnect(true, "connected"))

        // Legacy manual back helper behavior remains sound
        assertFalse(
            MainNavigationPolicy.shouldAutoOpenConnected(
                isBluetoothConnected = true,
                userNavigatedBack = true,
                currentRoute = "scanning"
            )
        )
        assertFalse(
            MainNavigationPolicy.nextUserNavigatedBackFlag(
                wasConnected = true,
                isConnectedNow = false,
                currentFlag = true
            )
        )
    }

    @Test
    fun chargingCase3DMotionSpec_clampsDragTiltComputesLidPeekAndScalesShadowInversely() {
        assertEquals(0.52f, ChargingCase3DMotionSpec.TOUCH_SPRING_DAMPING, 0.001f)
        assertEquals(200f, ChargingCase3DMotionSpec.TOUCH_SPRING_STIFFNESS, 0.01f)

        val (zeroRx, zeroRy) = ChargingCase3DMotionSpec.computeDragTilt(0f, 0f, 600f)
        assertEquals(0f, zeroRx, 0.001f)
        assertEquals(0f, zeroRy, 0.001f)

        // Large drag clamps safely within configured 3D tilt limits
        val (maxRx, maxRy) = ChargingCase3DMotionSpec.computeDragTilt(5000f, -5000f, 600f)
        assertEquals(ChargingCase3DMotionSpec.MAX_DRAG_ROT_X_DEG, maxRx, 0.001f)
        assertEquals(ChargingCase3DMotionSpec.MAX_DRAG_ROT_Y_DEG, maxRy, 0.001f)

        val (minRx, minRy) = ChargingCase3DMotionSpec.computeDragTilt(-5000f, 5000f, 600f)
        assertEquals(-ChargingCase3DMotionSpec.MAX_DRAG_ROT_X_DEG, minRx, 0.001f)
        assertEquals(-ChargingCase3DMotionSpec.MAX_DRAG_ROT_Y_DEG, minRy, 0.001f)

        // Lid peek increases on touch/drag and stays cleanly bounded
        val idleLid = ChargingCase3DMotionSpec.computeLidPeekDeg(0f, 0f)
        val tappedLid = ChargingCase3DMotionSpec.computeLidPeekDeg(0.5f, 1f)
        assertTrue("Tap/drag should open case lid wider than idle", tappedLid > idleLid)
        assertTrue(tappedLid <= ChargingCase3DMotionSpec.BASE_LID_PEEK_DEG + ChargingCase3DMotionSpec.MAX_LID_PEEK_EXTRA_DEG + 0.01f)

        // Lifting case upward (negative Y) shrinks shadow slightly; dipping downward widens shadow
        val shadowHigh = ChargingCase3DMotionSpec.computeShadowScale(-5.5f)
        val shadowLow = ChargingCase3DMotionSpec.computeShadowScale(5.5f)
        assertTrue(shadowHigh < shadowLow)
    }

    @Test
    fun caseOpenOrbitPose_opensLidSmoothlyLiftsEarbudsOutAndFadesCaseCleanly() {
        val caseStart = CaseOpenOrbitPose.computeCaseState(0f)
        val caseMid = CaseOpenOrbitPose.computeCaseState(0.35f)
        val caseEnd = CaseOpenOrbitPose.computeCaseState(1f)

        assertTrue("Lid should start nearly closed", caseStart.lidOpenDeg < 15f)
        assertTrue("Lid should open wide past 95 degrees", caseMid.lidOpenDeg >= 95f)
        assertEquals(1f, caseStart.alpha, 0.001f)
        assertEquals(0f, caseEnd.alpha, 0.001f)

        val leftStart = CaseOpenOrbitPose.computeEarbudState(0f, isRight = false)
        val rightStart = CaseOpenOrbitPose.computeEarbudState(0f, isRight = true)
        val leftEnd = CaseOpenOrbitPose.computeEarbudState(1f, isRight = false)
        val rightEnd = CaseOpenOrbitPose.computeEarbudState(1f, isRight = true)

        // Earbuds start nestled closely inside the case, then glide symmetrically outward and upward
        assertTrue("Left bud must widen outward from case cradle", leftEnd.translationXDp < leftStart.translationXDp)
        assertTrue("Right bud must widen outward from case cradle", rightEnd.translationXDp > rightStart.translationXDp)
        assertEquals(-leftEnd.translationXDp, rightEnd.translationXDp, 0.01f)
        assertTrue("Earbuds must rise higher than initial cradle position", leftEnd.translationYDp < leftStart.translationYDp)
        assertEquals(1f, leftEnd.scale, 0.001f)
        assertEquals(1f, rightEnd.scale, 0.001f)
    }

    @Test
    fun soundControlsEarbudStage_usesWiderHorizontalSeparationSoEarbudsNeverCrowd() {
        assertTrue(
            "Sound Controls resting half-span should be >= 74dp for wide acoustic wave spacing",
            EarbudOrbitPose.DEFAULT_REST_HALF_SPAN_DP >= 74f
        )
        val leftRest = EarbudOrbitPose.compute(0f, isRight = false)
        val rightRest = EarbudOrbitPose.compute(0f, isRight = true)
        val totalCenterSpanDp = rightRest.translationXDp - leftRest.translationXDp
        assertTrue("Center-to-center span must be at least 148dp", totalCenterSpanDp >= 148f)
    }

    @Test
    fun universalBluetoothMode_acceptsAnyConnectedHeadsetWhileDefaultRemainsMonsterOnly() {
        assertFalse(BluetoothCodecMapper.isTargetAuraConnected(true, "Sony WH-1000XM5", universalMode = false))
        assertTrue(BluetoothCodecMapper.isTargetAuraConnected(true, "Monster Aura fit D02", universalMode = false))

        assertTrue(BluetoothCodecMapper.isTargetAuraConnected(true, "Sony WH-1000XM5", universalMode = true))
        assertTrue(BluetoothCodecMapper.isTargetAuraConnected(true, "AirPods Pro", universalMode = true))
        assertFalse(BluetoothCodecMapper.isTargetAuraConnected(true, "", universalMode = true))
        assertFalse(BluetoothCodecMapper.isTargetAuraConnected(true, null, universalMode = true))
        assertFalse(BluetoothCodecMapper.isTargetAuraConnected(false, "Sony WH-1000XM5", universalMode = true))
    }

    @Test
    fun overviewAndHeadphoneSettingsLocalization_bothEnglishAndKhmerInstantiateCleanly() {
        val en = stringsForLanguage(AppLanguage.ENGLISH)
        val km = stringsForLanguage(AppLanguage.KHMER)
        assertEquals(EnglishStrings, en)
        assertEquals(KhmerStrings, km)

        assertTrue(en.overviewSettings.openSoundControlsButton.isNotBlank())
        assertTrue(en.overviewSettings.deviceConnectivityHeader.isNotBlank())
        assertTrue(en.overviewSettings.universalBluetoothLabel.isNotBlank())
        assertTrue(en.overviewSettings.batteryUnrestrictedGuardLabel.isNotBlank())
        assertTrue(en.overviewSettings.keepBackgroundServiceLabel.isNotBlank())
        assertTrue(en.overviewSettings.audioAndDiagnosticsHeader.isNotBlank())

        assertTrue(km.overviewSettings.openSoundControlsButton.isNotBlank())
        assertTrue(km.overviewSettings.deviceConnectivityHeader.isNotBlank())
        assertTrue(km.overviewSettings.universalBluetoothLabel.isNotBlank())
        assertTrue(km.overviewSettings.batteryUnrestrictedGuardLabel.isNotBlank())
        assertTrue(km.overviewSettings.keepBackgroundServiceLabel.isNotBlank())
        assertTrue(km.overviewSettings.audioAndDiagnosticsHeader.isNotBlank())
    }
}
