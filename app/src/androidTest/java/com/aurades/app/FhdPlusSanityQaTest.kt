package com.aurades.app

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.aurades.app.qa.QaTestHooks
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Lightweight secondary sanity check executed strictly on the `vivo-y21d-size` profile AFTER
 * the spotless 720x1608 MP4 screen recording has stopped, under temporary `1080x2400 / 420 dpi`
 * (`wm size` / `wm density`) to confirm tall FHD+ phones render cleanly without clipping.
 */
@RunWith(AndroidJUnit4::class)
class FhdPlusSanityQaTest {

    companion object {
        private const val TAG = "AuraPodQA-FHD"
    }

    private lateinit var device: UiDevice
    private lateinit var targetContext: Context
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        QaScreenshotHelper.configureFastUiAutomator()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        device = UiDevice.getInstance(instrumentation)
        targetContext = instrumentation.targetContext

        QaScreenshotHelper.prepareEmulatorPermissionsAndBattery(
            instrumentation = instrumentation,
            packageName = targetContext.packageName
        )
        QaTestHooks.suppressAutoOtaCheck = true
        QaTestHooks.setMockConnected(
            deviceName = "Monster Aura Fit D02",
            batteryPercent = 85,
            codecLabel = "AAC High Quality"
        )
    }

    @After
    fun tearDown() {
        try {
            scenario?.close()
        } catch (_: Throwable) {
            // Ignore
        }
        QaTestHooks.clearOverrides()
    }

    @Test
    fun resizedFhdPlusSanityCheck() {
        Log.i(
            TAG,
            "Capturing extra FHD+ sanity check on ${device.displayWidth}x${device.displayHeight} " +
                "(densityDpi=${targetContext.resources.displayMetrics.densityDpi})"
        )

        scenario = ActivityScenario.launch(MainActivity::class.java)
        val deadline = SystemClock.uptimeMillis() + 18_000L
        while (SystemClock.uptimeMillis() < deadline) {
            QaScreenshotHelper.dismissSystemDialogsIfAny(device)
            if (device.findObject(androidx.test.uiautomator.By.text("Open Sound Controls")) != null) {
                break
            }
            device.findObject(androidx.test.uiautomator.By.text("Continue to AuraPod"))?.let { btn ->
                btn.click()
                SystemClock.sleep(800L)
            }
            SystemClock.sleep(250L)
        }

        val openControls = QaScreenshotHelper.requireText(device, "Open Sound Controls", timeoutMs = 10_000L)
        QaScreenshotHelper.assertBoundsInsideScreen(device, openControls, "Open Sound Controls (1080x2400)")
        openControls.click()
        SystemClock.sleep(1_100L)

        QaScreenshotHelper.assertHorizontalTabsNonOverlapping(
            device,
            listOf("Natural", "3D Spatial", "AI Adaptive", "Sub-Bass 3D")
        )
        QaScreenshotHelper.takeScreenshot(device, targetContext, "extra_1080x2400_connected.png")

        QaScreenshotHelper.requireDesc(device, "App Settings", timeoutMs = 5_000L).click()
        QaScreenshotHelper.requireText(device, "App Settings", timeoutMs = 5_000L)
        SystemClock.sleep(900L)
        QaScreenshotHelper.takeScreenshot(device, targetContext, "extra_1080x2400_settings.png")
    }
}
