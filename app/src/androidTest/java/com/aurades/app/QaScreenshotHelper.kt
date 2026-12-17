package com.aurades.app

import android.app.Instrumentation
import android.content.Context
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import com.aurades.app.ui.screens.CorePermissionChecker
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import java.io.File
import java.io.FileInputStream
import java.util.regex.Pattern
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Shared UIAutomator & API 34/35-safe visual QA helper for AuraPod Pro emulator verification.
 */
object QaScreenshotHelper {

    private const val TAG = "AuraPodQA"
    const val SCREENSHOT_SUBDIR = "aurapod_qa"

    fun screenshotDir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, SCREENSHOT_SUBDIR).apply {
            if (!exists()) mkdirs()
        }
    }

    fun clearPreviousScreenshots(context: Context) {
        val dir = screenshotDir(context)
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".png")) {
                file.delete()
            }
        }
    }

    fun configureFastUiAutomator() {
        // AuraPod Pro runs continuous 60fps 3D rememberInfiniteTransition animations on screen.
        // Setting waitForIdleTimeout = 0L prevents UIAutomator from stalling 10s on every
        // findObject/click/swipe/pressBack while keeping all real-time 3D animations live in video.
        Configurator.getInstance().apply {
            waitForIdleTimeout = 0L
            waitForSelectorTimeout = 500L
            actionAcknowledgmentTimeout = 250L
            scrollAcknowledgmentTimeout = 200L
        }
    }

    fun prepareEmulatorPermissionsAndBattery(
        instrumentation: Instrumentation,
        packageName: String
    ) {
        val commands = listOf(
            "pm grant $packageName android.permission.BLUETOOTH_CONNECT",
            "pm grant $packageName android.permission.BLUETOOTH_SCAN",
            "pm grant $packageName android.permission.POST_NOTIFICATIONS",
            "pm grant $packageName android.permission.RECORD_AUDIO",
            "dumpsys deviceidle whitelist +$packageName",
            "appops set $packageName RUN_IN_BACKGROUND allow"
        )
        commands.forEach { cmd ->
            runShellCommandSafely(instrumentation, cmd)
        }
        val ctx = instrumentation.targetContext
        Log.i(
            TAG,
            "Core OS grants after setup: bt=${CorePermissionChecker.hasBluetoothPermissions(ctx)}, " +
                "notif=${CorePermissionChecker.hasNotificationPermission(ctx)}, " +
                "battery=${CorePermissionChecker.isBatteryUnrestricted(ctx)}"
        )
    }

    fun runShellCommandSafely(instrumentation: Instrumentation, command: String): String {
        return try {
            val pfd: ParcelFileDescriptor = instrumentation.uiAutomation.executeShellCommand(command)
            FileInputStream(pfd.fileDescriptor).use { fis ->
                fis.bufferedReader().readText().trim()
            }.also {
                pfd.close()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Shell command failed ($command): ${t.message}")
            ""
        }
    }

    fun takeScreenshot(
        device: UiDevice,
        context: Context,
        filename: String,
        settleMs: Long = 160L
    ): File {
        if (settleMs > 0L) {
            SystemClock.sleep(settleMs)
        }
        val outFile = File(screenshotDir(context), filename)
        val captured = device.takeScreenshot(outFile)
        assertTrue(
            "Failed to capture screenshot $filename at ${outFile.absolutePath}",
            captured && outFile.exists() && outFile.length() > 4_096L
        )
        Log.i(TAG, "Captured $filename (${outFile.length()} bytes) -> ${outFile.absolutePath}")
        return outFile
    }

    fun visibleTextsSummary(device: UiDevice, limit: Int = 18): String {
        return try {
            device.findObjects(By.text(Pattern.compile(".+")))
                .mapNotNull { it.text?.trim()?.takeIf(String::isNotEmpty) }
                .distinct()
                .take(limit)
                .joinToString(" | ")
        } catch (_: Throwable) {
            "<unavailable>"
        }
    }

    fun waitForText(
        device: UiDevice,
        text: String,
        timeoutMs: Long = 8_000L
    ): UiObject2? {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            device.findObject(By.text(text))?.let { return it }
            SystemClock.sleep(150L)
        }
        return device.findObject(By.text(text))
    }

    fun waitForTextContains(
        device: UiDevice,
        substring: String,
        timeoutMs: Long = 8_000L
    ): UiObject2? {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            device.findObject(By.textContains(substring))?.let { return it }
            SystemClock.sleep(150L)
        }
        return device.findObject(By.textContains(substring))
    }

    fun requireText(
        device: UiDevice,
        text: String,
        timeoutMs: Long = 10_000L
    ): UiObject2 {
        dismissSystemDialogsIfAny(device)
        val obj = waitForText(device, text, timeoutMs)
        assertNotNull(
            "Expected UI text '$text' was not found within ${timeoutMs}ms " +
                "(screen ${device.displayWidth}x${device.displayHeight}, visible=[${visibleTextsSummary(device)}])",
            obj
        )
        return obj!!
    }

    fun requireDesc(
        device: UiDevice,
        contentDescription: String,
        timeoutMs: Long = 10_000L
    ): UiObject2 {
        dismissSystemDialogsIfAny(device)
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        var obj: UiObject2? = null
        while (SystemClock.uptimeMillis() < deadline) {
            obj = device.findObject(By.desc(contentDescription))
            if (obj != null) break
            SystemClock.sleep(150L)
        }
        assertNotNull(
            "Expected contentDescription '$contentDescription' was not found within ${timeoutMs}ms " +
                "(visible=[${visibleTextsSummary(device)}])",
            obj
        )
        return obj!!
    }

    /**
     * Smoothly scrolls downward until [text] is visibly positioned well clear of the bottom
     * navigation bar so both tap reliability and recorded video clarity stay spotless.
     */
    fun scrollDownUntilVisible(
        device: UiDevice,
        text: String,
        maxSwipes: Int = 7
    ): UiObject2 {
        val safeTopLimit = (device.displayHeight * 0.08f).roundToInt()
        val safeBottomLimit = (device.displayHeight * 0.87f).roundToInt()

        fun findFullyVisible(): UiObject2? {
            val found = device.findObject(By.text(text)) ?: return null
            val bounds = found.visibleBounds
            return if (
                bounds.height() > 0 &&
                bounds.width() > 0 &&
                bounds.top >= safeTopLimit &&
                bounds.bottom <= safeBottomLimit
            ) {
                found
            } else {
                null
            }
        }

        for (attempt in 0..maxSwipes) {
            findFullyVisible()?.let { return it }
            if (attempt < maxSwipes) {
                swipeVertical(device, startFraction = 0.74f, endFraction = 0.30f, steps = 20)
                SystemClock.sleep(300L)
            }
        }

        // Recovery pass: item may have been scrolled above the top edge on compact displays -> return to top and scan down
        device.findObject(By.text(text))?.let { return it }
        scrollUpToTop(device, swipes = 4)
        for (attempt in 0..maxSwipes) {
            findFullyVisible()?.let { return it }
            if (attempt < maxSwipes) {
                swipeVertical(device, startFraction = 0.74f, endFraction = 0.30f, steps = 20)
                SystemClock.sleep(300L)
            }
        }

        val finalObj = device.findObject(By.text(text))
        assertNotNull(
            "Unable to scroll to '$text' after downward + top-reset passes (screen ${device.displayWidth}x${device.displayHeight}, visible=[${visibleTextsSummary(device)}])",
            finalObj
        )
        return finalObj!!
    }

    fun scrollUpToTop(device: UiDevice, swipes: Int = 4) {
        repeat(swipes) {
            swipeVertical(device, startFraction = 0.28f, endFraction = 0.78f, steps = 16)
            SystemClock.sleep(240L)
        }
    }

    fun scrollDownOnce(device: UiDevice, startFraction: Float = 0.76f, endFraction: Float = 0.26f) {
        swipeVertical(device, startFraction = startFraction, endFraction = endFraction, steps = 20)
        SystemClock.sleep(380L)
    }

    fun swipeVertical(
        device: UiDevice,
        startFraction: Float,
        endFraction: Float,
        steps: Int = 20
    ) {
        val x = device.displayWidth / 2
        val startY = (device.displayHeight * startFraction).roundToInt()
        val endY = (device.displayHeight * endFraction).roundToInt()
        device.swipe(x, startY, x, endY, steps)
    }

    /**
     * Smoothly drags an `IosCapsuleSlider` positioned directly beneath [labelText].
     */
    fun dragSliderBelowLabel(
        device: UiDevice,
        context: Context,
        labelText: String,
        startXFraction: Float = 0.32f,
        endXFraction: Float = 0.70f
    ) {
        val labelObj = scrollDownUntilVisible(device, labelText, maxSwipes = 4)
        val density = context.resources.displayMetrics.density
        val sliderY = (labelObj.visibleBounds.bottom + (28f * density).roundToInt())
            .coerceIn(60, device.displayHeight - 60)
        val startX = (device.displayWidth * startXFraction).roundToInt()
        val endX = (device.displayWidth * endXFraction).roundToInt()
        device.swipe(startX, sliderY, endX, sliderY, 18)
        SystemClock.sleep(450L)
    }

    fun assertBoundsInsideScreen(
        device: UiDevice,
        obj: UiObject2,
        label: String
    ) {
        val b: Rect = obj.visibleBounds
        assertTrue(
            "Element '$label' has empty bounds: $b",
            b.width() > 0 && b.height() > 0
        )
        assertTrue(
            "Element '$label' is clipped horizontally ($b vs displayWidth=${device.displayWidth})",
            b.left >= 0 && b.right <= device.displayWidth
        )
        assertTrue(
            "Element '$label' is clipped vertically ($b vs displayHeight=${device.displayHeight})",
            b.top >= 0 && b.bottom <= device.displayHeight
        )
    }

    /**
     * Verifies all horizontal items (e.g. the 4 SOUND MODE tabs) are visible, unclipped,
     * and non-overlapping in left-to-right order.
     */
    fun assertHorizontalTabsNonOverlapping(
        device: UiDevice,
        tabLabels: List<String>
    ) {
        val rects = tabLabels.map { label ->
            val obj = requireText(device, label, timeoutMs = 5_000L)
            assertBoundsInsideScreen(device, obj, "Tab '$label'")
            label to obj.visibleBounds
        }
        for (i in 0 until rects.size - 1) {
            val (leftLabel, leftRect) = rects[i]
            val (rightLabel, rightRect) = rects[i + 1]
            assertTrue(
                "Tabs '$leftLabel' ($leftRect) and '$rightLabel' ($rightRect) overlap horizontally!",
                leftRect.right <= rightRect.left + 4
            )
        }
    }

    fun pressBackAndVerifyAny(
        device: UiDevice,
        expectedCandidates: List<String>,
        timeoutMs: Long = 6_000L
    ) {
        device.pressBack()
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            for (candidate in expectedCandidates) {
                if (device.findObject(By.text(candidate)) != null) {
                    return
                }
            }
            SystemClock.sleep(200L)
        }
        // Fallback: gently scroll up in case the anchor header was scrolled off-screen
        scrollUpToTop(device, swipes = 3)
        for (candidate in expectedCandidates) {
            if (waitForText(device, candidate, timeoutMs = 1_500L) != null) {
                return
            }
        }
        requireText(device, expectedCandidates.first(), timeoutMs = 2_000L)
    }

    fun pressBackAndVerify(
        device: UiDevice,
        expectedDestinationText: String,
        timeoutMs: Long = 6_000L
    ) {
        pressBackAndVerifyAny(device, listOf(expectedDestinationText), timeoutMs)
    }

    fun dismissSystemDialogsIfAny(device: UiDevice) {
        // Dismiss Android system ANR / crash popups (e.g. "Pixel Launcher isn't responding")
        try {
            val aerrClose = device.findObject(By.res("android:id/aerr_close"))
            if (aerrClose != null) {
                Log.w(TAG, "Dismissing system ANR dialog via aerr_close")
                aerrClose.click()
                SystemClock.sleep(350L)
            } else if (device.findObject(By.textContains("isn't responding")) != null) {
                val closeApp = device.findObject(By.text("Close app"))
                    ?: device.findObject(By.text("Wait"))
                if (closeApp != null) {
                    Log.w(TAG, "Dismissing system ANR dialog button: ${closeApp.text}")
                    closeApp.click()
                    SystemClock.sleep(350L)
                }
            }
        } catch (_: Throwable) {
            // Ignore transient UI tree updates
        }

        val allowButtons = listOf("While using the app", "Allow", "ALLOW")
        for (label in allowButtons) {
            val btn = device.findObject(By.text(label))
            if (btn != null && btn.applicationPackage?.contains("permissioncontroller") == true) {
                Log.i(TAG, "Dismissing OS permission dialog button: $label")
                btn.click()
                SystemClock.sleep(350L)
            }
        }
    }

    fun isTabletLayout(device: UiDevice): Boolean {
        return min(device.displayWidth, device.displayHeight) >= 1200
    }
}
