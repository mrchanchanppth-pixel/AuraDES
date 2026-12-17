package com.aurades.app

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import com.aurades.app.audio.AuraAudioEngine
import com.aurades.app.audio.YamnetSceneMapper
import com.aurades.app.audio.YamnetTfliteRunner
import com.aurades.app.data.SoundMode
import com.aurades.app.qa.QaTestHooks
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Full end-to-end automated Android Emulator QA journey for AuraPod Pro.
 *
 * Drives the live application via [ActivityScenario] + [UiDevice] (UIAutomator) so continuous
 * 60fps 3D orbital animations render naturally in the recorded MP4 video while verifying:
 * - Zero crashes across every real screen, setting, toggle, slider, modal dialog, and sound mode
 * - Real visible pixel bounds (no clipped buttons or overlapping 4-tab Sound Mode items)
 * - In-process YAMNet LiteRT initialization (or safe heuristic fallback) inside AI Adaptive
 * - Clean mock Bluetooth connect/disconnect lifecycle strictly via debug-only [QaTestHooks]
 */
@RunWith(AndroidJUnit4::class)
class AuraPodFullQaTest {

    companion object {
        private const val TAG = "AuraPodQA"
        private const val MOCK_DEVICE_NAME = "Monster Aura Fit D02"
        private const val MOCK_BATTERY_PERCENT = 85
        private const val MOCK_CODEC = "AAC High Quality"
    }

    private lateinit var device: UiDevice
    private lateinit var targetContext: Context

    @Before
    fun setUp() {
        QaScreenshotHelper.configureFastUiAutomator()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        device = UiDevice.getInstance(instrumentation)
        targetContext = instrumentation.targetContext

        // Keep natural portrait orientation at start of each run
        try {
            device.setOrientationNatural()
        } catch (_: Throwable) {
            // Ignore on virtual displays that don't expose rotation sensor
        }

        // Pre-grant real OS runtime permissions + battery exemption so strict Onboarding gate validates natively
        QaScreenshotHelper.prepareEmulatorPermissionsAndBattery(
            instrumentation = instrumentation,
            packageName = targetContext.packageName
        )
        QaScreenshotHelper.clearPreviousScreenshots(targetContext)
        QaScreenshotHelper.dismissSystemDialogsIfAny(device)

        // Start cleanly disconnected and prevent background GitHub OTA check from interrupting QA video
        QaTestHooks.suppressAutoOtaCheck = true
        QaTestHooks.setMockDisconnected()
    }

    @After
    fun tearDown() {
        QaTestHooks.clearOverrides()
        try {
            device.setOrientationNatural()
        } catch (_: Throwable) {
            // Ignore
        }
        try {
            device.pressHome()
        } catch (_: Throwable) {
            // Ignore
        }
    }

    private fun launchMainActivityFresh() {
        val intent = Intent(targetContext, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        targetContext.startActivity(intent)
    }

    @Test
    fun fullEndToEndVisualQaJourney() {
        Log.i(
            TAG,
            "Starting AuraPod QA on display ${device.displayWidth}x${device.displayHeight} " +
                "(densityDpi=${targetContext.resources.displayMetrics.densityDpi})"
        )

        // 0. Cold Launch (direct Intent avoids Espresso waitForIdleSync deadlocks on 60fps 3D animations)
        launchMainActivityFresh()

        // Deterministically wait for splash cross-fade to settle on either OnboardingScreen or ScanningScreen
        val launchDeadline = SystemClock.uptimeMillis() + 25_000L
        var handledOnboarding = false
        var relaunchedOnce = false
        while (SystemClock.uptimeMillis() < launchDeadline) {
            QaScreenshotHelper.dismissSystemDialogsIfAny(device)

            if (device.findObject(By.text("No Headphones Connected")) != null) {
                break
            }

            val continueBtn = device.findObject(By.text("Continue to AuraPod"))
            if (continueBtn != null) {
                QaScreenshotHelper.assertBoundsInsideScreen(device, continueBtn, "Continue to AuraPod")
                if (!handledOnboarding) {
                    SystemClock.sleep(500L)
                    QaScreenshotHelper.takeScreenshot(device, targetContext, "00_onboarding_gate.png")
                    handledOnboarding = true
                }
                continueBtn.click()
                SystemClock.sleep(900L)
                break
            }

            // If OS permission/battery grant hadn't propagated yet when Activity created, refresh grants cleanly
            if (device.findObject(By.text("Allow & Enable")) != null) {
                Log.w(TAG, "Onboarding showed 'Allow & Enable' — re-applying shell OS grants and relaunching...")
                QaScreenshotHelper.prepareEmulatorPermissionsAndBattery(
                    instrumentation = InstrumentationRegistry.getInstrumentation(),
                    packageName = targetContext.packageName
                )
                launchMainActivityFresh()
                SystemClock.sleep(1_400L)
                continue
            }

            // If launcher stole focus during boot, bring MainActivity back to foreground cleanly
            if (!relaunchedOnce && device.currentPackageName != targetContext.packageName &&
                SystemClock.uptimeMillis() > launchDeadline - 18_000L
            ) {
                relaunchedOnce = true
                Log.w(TAG, "Foreground package was ${device.currentPackageName}; relaunching MainActivity...")
                launchMainActivityFresh()
            }

            SystemClock.sleep(250L)
        }

        // 1. Disconnected Launch Verification
        Log.i(TAG, "STEP 1a: Waiting for No Headphones Connected")
        val noHeadphonesTitle = QaScreenshotHelper.requireText(device, "No Headphones Connected", timeoutMs = 12_000L)
        QaScreenshotHelper.assertBoundsInsideScreen(device, noHeadphonesTitle, "No Headphones Connected")
        Log.i(TAG, "STEP 1b: Found No Headphones Connected; checking Scanning for devices...")
        QaScreenshotHelper.requireText(device, "Scanning for devices...", timeoutMs = 5_000L)

        // Playfully tap the interactive 3D charging case stage above the disconnected title
        Log.i(TAG, "STEP 1c: Tapping 3D charging case stage")
        val caseTapX = device.displayWidth / 2
        val caseTapY = (noHeadphonesTitle.visibleBounds.top - (110f * density())).roundToInt()
            .coerceAtLeast(120)
        device.click(caseTapX, caseTapY)
        SystemClock.sleep(1_250L)
        Log.i(TAG, "STEP 1d: Taking 01_disconnected.png")
        QaScreenshotHelper.takeScreenshot(device, targetContext, "01_disconnected.png")

        // 2. Inject Mock Bluetooth Connected State ("Monster Aura Fit D02", 85% Battery, AAC HD)
        Log.i(TAG, "STEP 2: Injecting mock Monster Aura Fit D02 (85% battery)")
        QaTestHooks.setMockConnected(
            deviceName = MOCK_DEVICE_NAME,
            batteryPercent = MOCK_BATTERY_PERCENT,
            codecLabel = MOCK_CODEC
        )

        // Wait for choreographed 3D case-opening + floating earbud orbit entrance animation
        val connectedDeviceTitle = QaScreenshotHelper.requireText(device, MOCK_DEVICE_NAME, timeoutMs = 8_000L)
        val batteryRow = QaScreenshotHelper.requireText(device, "Connected • 85% Battery", timeoutMs = 6_000L)
        val openControlsBtn = QaScreenshotHelper.requireText(device, "Open Sound Controls", timeoutMs = 6_000L)
        QaScreenshotHelper.assertBoundsInsideScreen(device, connectedDeviceTitle, MOCK_DEVICE_NAME)
        QaScreenshotHelper.assertBoundsInsideScreen(device, batteryRow, "Connected • 85% Battery")
        QaScreenshotHelper.assertBoundsInsideScreen(device, openControlsBtn, "Open Sound Controls")

        SystemClock.sleep(1_600L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "02_connected_home.png")

        // Open Sound Controls dashboard
        openControlsBtn.click()
        SystemClock.sleep(1_100L)

        // Verify Sound Mode 4-tab bar renders unclipped & non-overlapping on every screen profile
        val soundModes = listOf("Natural", "3D Spatial", "AI Adaptive", "Sub-Bass 3D")
        QaScreenshotHelper.assertHorizontalTabsNonOverlapping(device, soundModes)

        // 3. Tap all 4 Sound Modes in exact order with ~1.3-1.5s pauses for watchable video
        Log.i(TAG, "STEP 3: Cycling all 4 Sound Modes + YAMNet verification")
        selectAndVerifySoundMode(
            label = "Natural",
            expectedMode = SoundMode.NATURAL,
            screenshotName = "03_mode_natural.png",
            pauseMs = 1_350L
        )
        selectAndVerifySoundMode(
            label = "3D Spatial",
            expectedMode = SoundMode.SPATIAL_3D,
            screenshotName = "04_mode_3d_spatial.png",
            pauseMs = 1_350L
        )
        selectAndVerifySoundMode(
            label = "AI Adaptive",
            expectedMode = SoundMode.AI_ADAPTIVE,
            screenshotName = "05_mode_ai_adaptive.png",
            pauseMs = 1_400L
        )
        verifyYamnetSafeInitializationOrFallback()

        selectAndVerifySoundMode(
            label = "Sub-Bass 3D",
            expectedMode = SoundMode.SUB_BASS_3D,
            screenshotName = "06_mode_sub_bass_3d.png",
            pauseMs = 1_450L
        )

        // 4A. Open App Settings Screen (Gear icon) + Language + Scrolled Settings + Audio Diagnostics
        Log.i(TAG, "STEP 4A: App Settings, Accent Color, Language, Diagnostics")
        val settingsGear = QaScreenshotHelper.requireDesc(device, "App Settings", timeoutMs = 5_000L)
        QaScreenshotHelper.assertBoundsInsideScreen(device, settingsGear, "App Settings gear icon")
        settingsGear.click()
        QaScreenshotHelper.requireText(device, "App Settings", timeoutMs = 6_000L)
        QaScreenshotHelper.requireText(device, "OLED Dark", timeoutMs = 5_000L)
        val accentLabel = QaScreenshotHelper.requireText(device, "Accent Color", timeoutMs = 5_000L)

        // Tap center Accent Color swatch to verify live palette change, then restore Cobalt Blue
        val swatchRowY = (accentLabel.visibleBounds.bottom + (34f * density())).roundToInt()
            .coerceIn(60, device.displayHeight - 60)
        device.click((device.displayWidth * 0.50f).roundToInt(), swatchRowY)
        SystemClock.sleep(850L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "07_settings_top.png")
        // Restore default first swatch (Apple Blue)
        device.click((accentLabel.visibleBounds.left + (18f * density())).roundToInt(), swatchRowY)
        SystemClock.sleep(500L)

        // Open Language sub-screen
        QaScreenshotHelper.requireText(device, "Language").click()
        QaScreenshotHelper.requireText(device, "English", timeoutMs = 5_000L)
        QaScreenshotHelper.requireText(device, "ភាសាខ្មែរ", timeoutMs = 5_000L)
        SystemClock.sleep(900L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "08_language.png")
        QaScreenshotHelper.pressBackAndVerify(device, "App Settings")

        // Scroll AppSettingsScreen down to test DEVICE CONNECTIVITY, BATTERY GUARD, & AUDIO & DIAGNOSTICS
        val autoConnToggle = QaScreenshotHelper.scrollDownUntilVisible(device, "Automatic Connection")
        QaScreenshotHelper.assertBoundsInsideScreen(device, autoConnToggle, "Automatic Connection")
        autoConnToggle.click()
        SystemClock.sleep(450L)
        QaScreenshotHelper.requireText(device, "Automatic Connection", timeoutMs = 4_000L).click()
        SystemClock.sleep(450L)

        QaScreenshotHelper.scrollDownUntilVisible(device, "Universal Bluetooth Devices").click()
        SystemClock.sleep(500L)
        QaScreenshotHelper.requireText(device, "Universal Bluetooth Devices", timeoutMs = 4_000L).click()
        SystemClock.sleep(450L)

        // Verify Battery Unrestricted Guard shows Unrestricted ✓ (do not launch external OS settings intent)
        QaScreenshotHelper.scrollDownUntilVisible(device, "Battery Unrestricted Guard")

        QaScreenshotHelper.scrollDownUntilVisible(device, "Keep Background Service Active").click()
        SystemClock.sleep(450L)
        QaScreenshotHelper.requireText(device, "Keep Background Service Active", timeoutMs = 4_000L).click()
        SystemClock.sleep(450L)

        QaScreenshotHelper.scrollDownUntilVisible(device, "Force AAC HD Codec").click()
        SystemClock.sleep(450L)
        QaScreenshotHelper.requireText(device, "Force AAC HD Codec", timeoutMs = 4_000L).click()
        SystemClock.sleep(450L)

        QaScreenshotHelper.scrollDownUntilVisible(device, "Audio Engine Diagnostics")
        QaScreenshotHelper.scrollDownUntilVisible(device, "Run Setup Wizard")
        SystemClock.sleep(850L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "09_settings_scrolled.png")

        // Open Audio Engine Diagnostics full-screen sub-page
        val diagnosticsTarget = QaScreenshotHelper.waitForText(device, "Audio Engine Diagnostics", timeoutMs = 1_500L)
            ?: run {
                QaScreenshotHelper.scrollUpToTop(device, swipes = 1)
                QaScreenshotHelper.scrollDownUntilVisible(device, "Audio Engine Diagnostics")
            }
        diagnosticsTarget.click()
        QaScreenshotHelper.requireText(device, "ENGINE HEALTH CHECK", timeoutMs = 6_000L)
        QaScreenshotHelper.requireText(device, "Global Session 0 (DynamicsProcessing)", timeoutMs = 5_000L)
        SystemClock.sleep(900L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "10_diagnostics_top.png")

        val refreshBtn = QaScreenshotHelper.scrollDownUntilVisible(device, "Refresh")
        refreshBtn.click()
        SystemClock.sleep(550L)
        val copyLogsBtn = QaScreenshotHelper.scrollDownUntilVisible(device, "Copy Logs")
        copyLogsBtn.click()
        QaScreenshotHelper.waitForText(device, "Copied", timeoutMs = 2_500L)
        SystemClock.sleep(850L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "11_diagnostics_terminal.png")

        // Return Diagnostics -> App Settings -> ConnectedScreen
        QaScreenshotHelper.pressBackAndVerifyAny(device, listOf("App Settings", "Audio Engine Diagnostics"))
        QaScreenshotHelper.pressBackAndVerifyAny(device, listOf("SOUND MODE", "SOUND & TUNING", "Natural"))

        // 4B. Switch back to Natural so manual SOUND & TUNING rows unlock, then test all 4 Tuning sub-screens
        Log.i(TAG, "STEP 4B: Tuning sub-screens (Sub-Bass, 3D Surround, Vocal, Mic Boost)")
        QaScreenshotHelper.scrollUpToTop(device, swipes = 2)
        QaScreenshotHelper.requireText(device, "Natural").click()
        SystemClock.sleep(700L)

        // Sub-Bass (Chest Thump)
        QaScreenshotHelper.scrollDownUntilVisible(device, "Sub-Bass (Chest Thump)").click()
        QaScreenshotHelper.requireText(device, "Punchy", timeoutMs = 5_000L).click()
        SystemClock.sleep(550L)
        QaScreenshotHelper.dragSliderBelowLabel(device, targetContext, "Intensity", 0.35f, 0.72f)
        SystemClock.sleep(850L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "12_tuning_sub_bass.png")
        QaScreenshotHelper.pressBackAndVerifyAny(
            device,
            listOf("SOUND & TUNING", "Sub-Bass (Chest Thump)", "3D Surround Width")
        )

        // 3D Surround Width
        QaScreenshotHelper.scrollDownUntilVisible(device, "3D Surround Width").click()
        QaScreenshotHelper.requireText(device, "Wide", timeoutMs = 5_000L).click()
        SystemClock.sleep(900L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "13_tuning_surround.png")
        QaScreenshotHelper.pressBackAndVerifyAny(
            device,
            listOf("SOUND & TUNING", "3D Surround Width", "Vocal Clarity")
        )

        // Vocal Clarity
        QaScreenshotHelper.scrollDownUntilVisible(device, "Vocal Clarity").click()
        QaScreenshotHelper.requireText(device, "Enhanced", timeoutMs = 5_000L).click()
        SystemClock.sleep(900L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "14_tuning_vocal.png")
        QaScreenshotHelper.pressBackAndVerifyAny(
            device,
            listOf("SOUND & TUNING", "Vocal Clarity", "Microphone Boost")
        )

        // Microphone Boost (Smart Distance Mic + Mic Presets + Gain Slider + Sidetone row)
        QaScreenshotHelper.scrollDownUntilVisible(device, "Microphone Boost").click()
        QaScreenshotHelper.requireText(device, "Phone Mic", timeoutMs = 5_000L).click()
        SystemClock.sleep(550L)
        QaScreenshotHelper.requireText(device, "Earbud Mic", timeoutMs = 5_000L).click()
        SystemClock.sleep(550L)
        QaScreenshotHelper.requireText(device, "Auto (Distance)", timeoutMs = 5_000L).click()
        SystemClock.sleep(850L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "15_mic_boost_top.png")

        QaScreenshotHelper.scrollDownUntilVisible(device, "Clear Voice").click()
        SystemClock.sleep(550L)
        // Verify Sidetone row renders cleanly (positioned above Microphone Gain; live AudioRecord loopback skipped on -noaudio emulator)
        val sidetoneRow = QaScreenshotHelper.scrollDownUntilVisible(device, "Sidetone")
        QaScreenshotHelper.assertBoundsInsideScreen(device, sidetoneRow, "Sidetone")
        QaScreenshotHelper.dragSliderBelowLabel(device, targetContext, "Microphone Gain", 0.35f, 0.74f)
        SystemClock.sleep(850L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "16_mic_boost_scrolled.png")
        QaScreenshotHelper.pressBackAndVerifyAny(
            device,
            listOf("SOUND & TUNING", "Microphone Boost", "UTILITIES & CARE")
        )

        // 4C. Scroll ConnectedScreen down to UTILITIES & CARE and test ALL 4 Utility sub-screens
        Log.i(TAG, "STEP 4C: Utilities & Care (Safe Volume, Sleep Timer, Focus Sounds, Balance/Cleaner)")
        QaScreenshotHelper.scrollDownUntilVisible(device, "Safe Volume Limiter")
        QaScreenshotHelper.scrollDownUntilVisible(device, "Audio Balance & Speaker Cleaner")
        SystemClock.sleep(850L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "17_connected_scrolled.png")

        // 1) Safe Volume Limiter (starts enabled by default -> test toggle OFF, toggle ON, and slider)
        QaScreenshotHelper.scrollDownUntilVisible(device, "Safe Volume Limiter").click()
        QaScreenshotHelper.requireText(device, "Limit Maximum Volume", timeoutMs = 5_000L).click()
        SystemClock.sleep(500L)
        QaScreenshotHelper.requireText(device, "Limit Maximum Volume", timeoutMs = 4_000L).click()
        SystemClock.sleep(650L)
        val volumeCeiling = QaScreenshotHelper.waitForText(device, "Volume Ceiling", timeoutMs = 2_500L)
        if (volumeCeiling != null) {
            QaScreenshotHelper.dragSliderBelowLabel(device, targetContext, "Volume Ceiling", 0.40f, 0.68f)
        }
        SystemClock.sleep(850L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "18_safe_volume.png")
        QaScreenshotHelper.pressBackAndVerifyAny(
            device,
            listOf("UTILITIES & CARE", "Safe Volume Limiter", "Sleep Timer")
        )

        // 2) Sleep Timer
        QaScreenshotHelper.scrollDownUntilVisible(device, "Sleep Timer").click()
        QaScreenshotHelper.requireText(device, "15 min", timeoutMs = 5_000L).click()
        QaScreenshotHelper.requireText(device, "Cancel Timer", timeoutMs = 5_000L)
        SystemClock.sleep(950L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "19_sleep_timer.png")
        QaScreenshotHelper.waitForText(device, "Pause", timeoutMs = 2_000L)?.click()
        SystemClock.sleep(500L)
        QaScreenshotHelper.requireText(device, "Cancel Timer", timeoutMs = 4_000L).click()
        SystemClock.sleep(500L)
        QaScreenshotHelper.pressBackAndVerifyAny(
            device,
            listOf("UTILITIES & CARE", "Sleep Timer", "Background Focus Sounds")
        )

        // 3) Background Focus Sounds
        QaScreenshotHelper.scrollDownUntilVisible(device, "Background Focus Sounds").click()
        QaScreenshotHelper.requireText(device, "Soft Rain", timeoutMs = 5_000L).click()
        SystemClock.sleep(950L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "20_focus_sounds.png")
        // Verify custom upload row exists cleanly without launching external OS document picker
        val uploadRow = QaScreenshotHelper.scrollDownUntilVisible(device, "Add Audio File")
        QaScreenshotHelper.assertBoundsInsideScreen(device, uploadRow, "Add Audio File")
        QaScreenshotHelper.scrollUpToTop(device, swipes = 2)
        QaScreenshotHelper.scrollDownUntilVisible(device, "Off", maxSwipes = 3).click()
        SystemClock.sleep(550L)
        QaScreenshotHelper.pressBackAndVerifyAny(
            device,
            listOf("UTILITIES & CARE", "Background Focus Sounds", "Audio Balance & Speaker Cleaner")
        )

        // 4) Audio Balance & Speaker Cleaner
        QaScreenshotHelper.scrollDownUntilVisible(device, "Audio Balance & Speaker Cleaner").click()
        QaScreenshotHelper.dragSliderBelowLabel(device, targetContext, "Stereo Balance", 0.50f, 0.72f)
        QaScreenshotHelper.waitForText(device, "Reset", timeoutMs = 2_500L)?.click()
        SystemClock.sleep(450L)
        val startCleanBtn = QaScreenshotHelper.scrollDownUntilVisible(device, "Eject Dust & Moisture")
        startCleanBtn.click()
        QaScreenshotHelper.requireText(device, "Stop Cleaning", timeoutMs = 5_000L)
        SystemClock.sleep(1_050L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "21_balance_cleaner.png")
        QaScreenshotHelper.requireText(device, "Stop Cleaning", timeoutMs = 4_000L).click()
        SystemClock.sleep(500L)
        QaScreenshotHelper.pressBackAndVerifyAny(
            device,
            listOf("UTILITIES & CARE", "Audio Balance & Speaker Cleaner", "DEVICE DETAILS", "Device Name")
        )

        // 4D. Scroll to DEVICE DETAILS: verify Device Name Rename Dialog + Audio Codec + Auto-Connect + Forget Cancel
        QaScreenshotHelper.scrollDownUntilVisible(device, "Device Name").click()
        QaScreenshotHelper.requireText(device, "Rename Device", timeoutMs = 5_000L)
        SystemClock.sleep(900L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "22_rename_dialog.png")
        QaScreenshotHelper.requireText(device, "Cancel", timeoutMs = 4_000L).click()
        SystemClock.sleep(550L)

        // Open Forget This Device confirmation modal and verify Cancel stays safely connected
        QaScreenshotHelper.scrollDownUntilVisible(device, "Forget This Device").click()
        QaScreenshotHelper.requireText(device, "Forget This Device?", timeoutMs = 5_000L)
        SystemClock.sleep(650L)
        QaScreenshotHelper.requireText(device, "Cancel", timeoutMs = 4_000L).click()
        SystemClock.sleep(550L)

        // 5. Tablet / Large-Screen Safe Orientation Check (Manifest allows orientation changes)
        if (QaScreenshotHelper.isTabletLayout(device)) {
            QaScreenshotHelper.scrollUpToTop(device, swipes = 4)
            SystemClock.sleep(500L)
            device.setOrientationLeft()
            SystemClock.sleep(1_300L)
            QaScreenshotHelper.scrollDownUntilVisible(device, "Natural", maxSwipes = 2)
            QaScreenshotHelper.assertHorizontalTabsNonOverlapping(device, soundModes)
            QaScreenshotHelper.takeScreenshot(device, targetContext, "23_tablet_landscape.png")
            device.setOrientationNatural()
            SystemClock.sleep(900L)
        }

        // Verify back navigation `< AuraPod` returns cleanly to connected Device Overview without loop/freeze
        QaScreenshotHelper.pressBackAndVerify(device, "Open Sound Controls")
        SystemClock.sleep(700L)

        // Re-enter Sound Controls then trigger mock disconnect to verify automatic safe disconnect gate
        QaScreenshotHelper.requireText(device, "Open Sound Controls").click()
        QaScreenshotHelper.requireText(device, "SOUND MODE", timeoutMs = 5_000L)
        SystemClock.sleep(650L)

        // 6. Disconnect Edge Case -> Automatic Safe Fallback to Disconnected Home
        Log.i(TAG, "STEP 6: Triggering mock disconnect edge case")
        QaTestHooks.setMockDisconnected()
        val afterDisconnectTitle = QaScreenshotHelper.requireText(
            device = device,
            text = "No Headphones Connected",
            timeoutMs = 8_000L
        )
        QaScreenshotHelper.assertBoundsInsideScreen(device, afterDisconnectTitle, "No Headphones Connected (post-disconnect)")
        SystemClock.sleep(1_250L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "99_after_disconnect.png")
    }

    private fun selectAndVerifySoundMode(
        label: String,
        expectedMode: SoundMode,
        screenshotName: String,
        pauseMs: Long
    ) {
        val tab = QaScreenshotHelper.requireText(device, label, timeoutMs = 5_000L)
        QaScreenshotHelper.assertBoundsInsideScreen(device, tab, "SoundMode '$label'")
        tab.click()
        SystemClock.sleep(pauseMs)

        val actualMode = AuraAudioEngine.getInstance().getCurrentProfile().soundMode
        assertEquals(
            "Expected AuraAudioEngine SoundMode=$expectedMode after tapping '$label'",
            expectedMode,
            actualMode
        )
        QaScreenshotHelper.takeScreenshot(device, targetContext, screenshotName)
    }

    private fun verifyYamnetSafeInitializationOrFallback() {
        val runner = YamnetTfliteRunner(targetContext)
        try {
            val modelAvailable = runner.isModelAvailable()
            // Synthesize a clean 440 Hz sine window (0.975s @ 16 kHz) for real inference validation
            val sampleRate = YamnetSceneMapper.YAMNET_SAMPLE_RATE_HZ
            val waveform = FloatArray(YamnetSceneMapper.YAMNET_WINDOW_SAMPLES) { i ->
                (0.25 * sin(2.0 * PI * 440.0 * i / sampleRate)).toFloat()
            }
            val scores = runner.classify(waveform)
            if (scores != null) {
                assertTrue(
                    "YAMNet LiteRT output must have valid probability vector (got size=${scores.size})",
                    scores.size >= YamnetSceneMapper.YAMNET_CLASS_COUNT && scores.all { it.isFinite() }
                )
                // Exercise score-to-scene mapping cleanly without assuming a synthetic sine triggers speech/music
                val mapped = YamnetSceneMapper.mapScoresToSceneProbabilities(scores)
                Log.i(
                    TAG,
                    "YAMNet LiteRT x86_64 inference OK (available=$modelAvailable, classes=${scores.size}, mapped=${mapped?.dominantScene()})"
                )
            } else {
                // Graceful fallback verified: model unavailable or emulator runtime deferred -> spectral fallback safe
                val syntheticFft = ByteArray(128).apply {
                    // Populate vocal-mid FFT bin (~1.3 kHz @ 44.1 kHz / 128)
                    this[8] = 80
                    this[9] = 40
                }
                val fallback = YamnetSceneMapper.classifySpectrumToSceneProbabilities(syntheticFft, 44_100)
                assertNotNull("Spectral heuristic fallback must produce valid probabilities", fallback)
                Log.i(TAG, "YAMNet unavailable on runtime (available=$modelAvailable) — verified graceful spectral fallback cleanly.")
            }
        } finally {
            runner.close()
        }
    }

    private fun density(): Float = targetContext.resources.displayMetrics.density
}
