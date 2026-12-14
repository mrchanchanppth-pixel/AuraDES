package com.aurades.app

import com.aurades.app.data.UpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {

    @Test
    fun parseVersionJson_validManifest_returnsExpectedUpdateInfo() {
        val raw = """
            {
              "latestVersionCode": 2,
              "latestVersionName": "1.1.0",
              "apkDownloadUrl": "https://github.com/mrchanchanppth-pixel/AuraDES/releases/download/v1.1.0/app-debug.apk",
              "releaseNotes": "• Added Real Bluetooth DSP\n• Bug fixes"
            }
        """.trimIndent()

        val info = UpdateManager.parseVersionJson(raw)
        assertNotNull(info)
        assertEquals(2, info!!.latestVersionCode)
        assertEquals("1.1.0", info.latestVersionName)
        assertTrue(info.apkDownloadUrl.endsWith("app-debug.apk"))
        assertTrue(info.releaseNotes.contains("Bluetooth DSP"))
    }

    @Test
    fun parseVersionJson_malformedOrIncompleteJson_returnsNullSafely() {
        assertNull(UpdateManager.parseVersionJson("{not valid json"))
        assertNull(UpdateManager.parseVersionJson("""{"latestVersionCode": 0}"""))
        assertNull(
            UpdateManager.parseVersionJson(
                """{"latestVersionCode": 2, "latestVersionName": "1.1.0", "apkDownloadUrl": ""}"""
            )
        )
    }

    @Test
    fun isUpdateAvailable_comparesVersionCodesCorrectly() {
        assertTrue(UpdateManager.isUpdateAvailable(latestVersionCode = 2, currentVersionCode = 1))
        assertFalse(UpdateManager.isUpdateAvailable(latestVersionCode = 1, currentVersionCode = 1))
        assertFalse(UpdateManager.isUpdateAvailable(latestVersionCode = 1, currentVersionCode = 2))
    }
}
