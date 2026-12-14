package com.aurades.app

import com.aurades.app.data.UpdateManager
import com.aurades.app.ui.i18n.EnglishStrings
import com.aurades.app.ui.i18n.KhmerStrings
import com.aurades.app.ui.screens.sanitizeReleaseNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {

    @Test
    fun parseLatestReleaseJson_prefersSignedReleaseApkOverDebugApk() {
        val raw = """
            {
              "tag_name": "v1.0.2",
              "draft": false,
              "prerelease": false,
              "body": "• Hardened R8 build\n• Faster Bluetooth scanning",
              "assets": [
                {
                  "name": "app-debug.apk",
                  "browser_download_url": "https://github.com/mrchanchanppth-pixel/AuraDES/releases/download/v1.0.2/app-debug.apk"
                },
                {
                  "name": "AuraPodPro-v1.0.2.apk",
                  "browser_download_url": "https://github.com/mrchanchanppth-pixel/AuraDES/releases/download/v1.0.2/AuraPodPro-v1.0.2.apk"
                }
              ]
            }
        """.trimIndent()

        val info = UpdateManager.parseLatestReleaseJson(raw)
        assertNotNull(info)
        assertEquals("v1.0.2", info!!.tagName)
        assertEquals("1.0.2", info.latestVersionName)
        assertEquals("AuraPodPro-v1.0.2.apk", info.assetName)
        assertEquals(
            "https://github.com/mrchanchanppth-pixel/AuraDES/releases/download/v1.0.2/AuraPodPro-v1.0.2.apk",
            info.apkDownloadUrl
        )
        assertTrue(info.releaseNotes.contains("Hardened R8 build"))
    }

    @Test
    fun parseLatestReleaseJson_rejectsDraftsAndUntrustedUrls() {
        val draftJson = """
            {
              "tag_name": "v1.0.5",
              "draft": true,
              "assets": [
                {
                  "name": "AuraPodPro-v1.0.5.apk",
                  "browser_download_url": "https://github.com/mrchanchanppth-pixel/AuraDES/releases/download/v1.0.5/AuraPodPro-v1.0.5.apk"
                }
              ]
            }
        """.trimIndent()
        assertNull(UpdateManager.parseLatestReleaseJson(draftJson))

        val untrustedAssetJson = """
            {
              "tag_name": "v1.0.5",
              "draft": false,
              "assets": [
                {
                  "name": "AuraPodPro-v1.0.5.apk",
                  "browser_download_url": "https://evil.example.com/AuraPodPro-v1.0.5.apk"
                }
              ]
            }
        """.trimIndent()
        assertNull(UpdateManager.parseLatestReleaseJson(untrustedAssetJson))

        assertNull(UpdateManager.parseLatestReleaseJson("{malformed json"))
    }

    @Test
    fun semVerComparison_handlesStandardMultiDigitAndPreReleaseTags() {
        assertTrue(UpdateManager.isNewerVersion("v1.0.2", "1.0.0"))
        assertTrue(UpdateManager.isNewerVersion("v1.10.0", "1.2.9"))
        assertTrue(UpdateManager.isNewerVersion("v2.0.0", "1.99.99"))
        assertTrue(UpdateManager.isNewerVersion("v1.0.2", "1.0.2-beta"))

        assertFalse(UpdateManager.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(UpdateManager.isNewerVersion("1.0.0", "v1.0.0"))
        assertFalse(UpdateManager.isNewerVersion("v0.9.9", "1.0.0"))
        assertFalse(UpdateManager.isNewerVersion("v1.0.2-beta", "1.0.2"))
        assertFalse(UpdateManager.isNewerVersion("latest", "1.0.0"))
        assertFalse(UpdateManager.isNewerVersion("", "1.0.0"))
    }

    @Test
    fun trustedDownloadUrl_enforcesStrictHttpsGitHubRepoPrefix() {
        assertTrue(
            UpdateManager.isTrustedDownloadUrl(
                "https://github.com/mrchanchanppth-pixel/AuraDES/releases/download/v1.0.2/AuraPodPro-v1.0.2.apk"
            )
        )

        // HTTP downgrade blocked
        assertFalse(
            UpdateManager.isTrustedDownloadUrl(
                "http://github.com/mrchanchanppth-pixel/AuraDES/releases/download/v1.0.2/AuraPodPro-v1.0.2.apk"
            )
        )
        // Wrong owner/repo blocked
        assertFalse(
            UpdateManager.isTrustedDownloadUrl(
                "https://github.com/attacker/AuraDES/releases/download/v1.0.2/AuraPodPro-v1.0.2.apk"
            )
        )
        // Subdomain spoofing blocked
        assertFalse(
            UpdateManager.isTrustedDownloadUrl(
                "https://github.com.evil.com/mrchanchanppth-pixel/AuraDES/releases/download/v1.0.2/AuraPodPro-v1.0.2.apk"
            )
        )
        // Userinfo credential spoof blocked
        assertFalse(
            UpdateManager.isTrustedDownloadUrl(
                "https://github.com@evil.com/mrchanchanppth-pixel/AuraDES/releases/download/v1.0.2/AuraPodPro-v1.0.2.apk"
            )
        )
        // Path traversal blocked
        assertFalse(
            UpdateManager.isTrustedDownloadUrl(
                "https://github.com/mrchanchanppth-pixel/AuraDES/releases/download/../../evil/malware.apk"
            )
        )
        // Non-APK file blocked
        assertFalse(
            UpdateManager.isTrustedDownloadUrl(
                "https://github.com/mrchanchanppth-pixel/AuraDES/releases/download/v1.0.2/notes.txt"
            )
        )
    }

    @Test
    fun trustedRedirectUrl_allowsOnlyOfficialGitHubHttpsCdnHosts() {
        assertTrue(
            UpdateManager.isTrustedRedirectUrl(
                "https://release-assets.githubusercontent.com/github-production-release-asset/1234/abc"
            )
        )
        assertTrue(
            UpdateManager.isTrustedRedirectUrl(
                "https://objects.githubusercontent.com/github-production-release-asset-2e65be/123"
            )
        )
        assertFalse(
            UpdateManager.isTrustedRedirectUrl(
                "http://release-assets.githubusercontent.com/github-production-release-asset/1234/abc"
            )
        )
        assertFalse(
            UpdateManager.isTrustedRedirectUrl(
                "https://evil-cdn.example.com/AuraPodPro.apk"
            )
        )
        assertFalse(
            UpdateManager.isTrustedRedirectUrl(
                "https://release-assets.githubusercontent.com.evil.com/malware.apk"
            )
        )
    }

    @Test
    fun sanitizeReleaseNotes_stripsMarkdownCommitVersionCodeAndSha256() {
        val raw = """
            ### AuraPod Pro v1.0.8

            • **Audio Engine**: Improved `Spatial 3D` clarity
            - Fixed Bluetooth reconnect stability

            **Build Metadata**
            - Version: `1.0.8` (versionCode `10008`)
            - Commit: `39b9208`
            - Hardening: R8 obfuscation, resource shrinking, HTTPS-only OTA verification
            - SHA-256: `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855`
            8b57e33b5cde4beafaeeedc10dde6217055411fd829211d32c912f4e2f4c8ac4
        """.trimIndent()

        val cleaned = sanitizeReleaseNotes(raw)
        assertTrue(cleaned.contains("• Audio Engine: Improved Spatial 3D clarity"))
        assertTrue(cleaned.contains("• Fixed Bluetooth reconnect stability"))
        assertFalse(cleaned.contains("**"))
        assertFalse(cleaned.contains("###"))
        assertFalse(cleaned.contains("`"))
        assertFalse(cleaned.contains("Commit", ignoreCase = true))
        assertFalse(cleaned.contains("versionCode", ignoreCase = true))
        assertFalse(cleaned.contains("SHA-256", ignoreCase = true))
        assertFalse(cleaned.contains("e3b0c44298fc1c14"))
        assertFalse(cleaned.contains("8b57e33b5cde4bea"))
    }

    @Test
    fun sanitizeReleaseNotes_fallsBackWhenBlankOrMetadataOnly() {
        val metadataOnly = """
            ### AuraPod Pro v1.0.8
            **Build Metadata**
            - Version: `1.0.8` (versionCode `10008`)
            - Commit: `39b9208`
            - SHA-256: `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855`
        """.trimIndent()

        val cleaned = sanitizeReleaseNotes(metadataOnly)
        assertEquals("• Bug fixes, UI polish, and audio performance improvements", cleaned)
        assertEquals("• Bug fixes, UI polish, and audio performance improvements", sanitizeReleaseNotes("   "))
    }

    @Test
    fun updateDialogStrings_useClearDownloadAndInstallLabels() {
        assertEquals("Download Update", EnglishStrings.updateNowButton)
        assertEquals("Install Now", EnglishStrings.installUpdateButton)
        assertTrue(KhmerStrings.updateNowButton.isNotBlank())
        assertTrue(KhmerStrings.installUpdateButton.isNotBlank())
    }
}
