package dev.obsidian.frameforge.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun betaBuildsCompareNumerically() {
        assertTrue(UpdateChecker.compareVersions("1.0.0-beta.2", "1.0.0-beta.1") > 0)
        assertTrue(UpdateChecker.compareVersions("1.0.0-beta.10", "1.0.0-beta.2") > 0)
        assertTrue(UpdateChecker.compareVersions("1.0.0-beta.1", "1.0.0-beta.2") < 0)
        assertEquals(0, UpdateChecker.compareVersions("1.0.0-beta.2", "1.0.0-beta.2"))
    }

    @Test
    fun stableIsNewerThanPrerelease() {
        assertTrue(UpdateChecker.compareVersions("1.0.0", "1.0.0-beta.9") > 0)
        assertTrue(UpdateChecker.compareVersions("1.0.0-beta.9", "1.0.0") < 0)
        assertTrue(UpdateChecker.compareVersions("1.0.1-beta.1", "1.0.0") > 0)
        assertTrue(UpdateChecker.compareVersions("2.0.0-beta.1", "1.9.9") > 0)
    }

    @Test
    fun newerCheckMatchesUpdaterPolicy() {
        assertTrue(UpdateChecker.isNewer("1.0.0-beta.2", "1.0.0-beta.1"))
        assertTrue(UpdateChecker.isNewer("1.0.0-beta.3", "1.0.0-beta.2"))
        assertTrue(UpdateChecker.isNewer("1.0.0-beta.4", "1.0.0-beta.3"))
        assertTrue(UpdateChecker.isNewer("1.0.0-beta.3", "1.0.0-beta.1"))
        assertTrue(UpdateChecker.isNewer("1.0.0", "1.0.0-beta.1"))
        assertFalse(UpdateChecker.isNewer("1.0.0-beta.1", "1.0.0-beta.1"))
        assertFalse(UpdateChecker.isNewer("1.0.0-beta.1", "1.0.0"))
        val bumpedCode = UpdateInfo(
            versionName = "1.0.0-beta.3",
            versionCode = 4,
            tag = "v1.0.0-beta.3",
            releaseUrl = "https://github.com/HM-dev3/Gamz/releases/tag/v1.0.0-beta.3",
            apkUrl = "https://github.com/HM-dev3/Gamz/releases/download/v1.0.0-beta.3/GameZ-v1.0.0-beta.3.apk",
            changelog = emptyList(),
            prerelease = false
        )
        assertTrue(UpdateChecker.isNewer(bumpedCode, "1.0.0-beta.3", 3))
        assertFalse(UpdateChecker.isNewer(bumpedCode, "1.0.0-beta.3", 4))
    }

    @Test
    fun versionJsonParsesChangelogAndLinks() {
        val body = """
            {
              "versionName": "1.0.0-beta.2",
              "versionCode": 3,
              "tag": "v1.0.0-beta.2",
              "releaseUrl": "https://github.com/HM-dev3/Gamz/releases/tag/v1.0.0-beta.2",
              "apkUrl": "https://github.com/HM-dev3/Gamz/releases/download/v1.0.0-beta.2/GameZ-v1.0.0-beta.2.apk",
              "changelog": ["Update banner", "Settings links"],
              "prerelease": true
            }
        """.trimIndent()
        val info = UpdateChecker.parseVersionJson(body)
        assertEquals("1.0.0-beta.2", info?.versionName)
        assertEquals(3, info?.versionCode)
        assertEquals("v1.0.0-beta.2", info?.tag)
        assertEquals(2, info?.changelog?.size)
        assertEquals("Update banner", info?.changelog?.first())
        assertTrue(info?.prerelease == true)
        assertTrue(info?.apkUrl?.endsWith("GameZ-v1.0.0-beta.2.apk") == true)
    }

    @Test
    fun releasesFallbackIgnoresDraftsAndPicksLatestPrerelease() {
        val body = """
            [
              {
                "tag_name": "v2.0.0-beta.1",
                "name": "Draft release",
                "draft": true,
                "prerelease": true,
                "html_url": "https://github.com/HM-dev3/Gamz/releases/tag/v2.0.0-beta.1",
                "assets": []
              },
              {
                "tag_name": "v1.0.0-beta.2",
                "name": "GameZ v1.0.0-beta.2 (Open Beta)",
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/HM-dev3/Gamz/releases/tag/v1.0.0-beta.2",
                "body": "# Notes\n- Update banner\n- Settings links\n- SHA-256: abcdef",
                "assets": [
                  {"name": "GameZ-v1.0.0-beta.2.apk", "browser_download_url": "https://github.com/HM-dev3/Gamz/releases/download/v1.0.0-beta.2/GameZ-v1.0.0-beta.2.apk"}
                ]
              },
              {
                "tag_name": "v1.0.0-beta.1",
                "name": "GameZ v1.0.0-beta.1 (Open Beta)",
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/HM-dev3/Gamz/releases/tag/v1.0.0-beta.1",
                "body": "- First beta",
                "assets": []
              }
            ]
        """.trimIndent()
        val info = UpdateChecker.parseReleasesJson(body)
        assertEquals("1.0.0-beta.2", info?.versionName)
        assertEquals("v1.0.0-beta.2", info?.tag)
        assertTrue(info?.prerelease == true)
        assertTrue(info?.apkUrl?.endsWith("GameZ-v1.0.0-beta.2.apk") == true)
        assertEquals(listOf("Update banner", "Settings links"), info?.changelog)
    }

    @Test
    fun releasesFallbackPrefersStableOverPrerelease() {
        val body = """
            [
              {
                "tag_name": "v1.0.0-beta.9",
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/HM-dev3/Gamz/releases/tag/v1.0.0-beta.9",
                "assets": []
              },
              {
                "tag_name": "v1.0.0",
                "draft": false,
                "prerelease": false,
                "html_url": "https://github.com/HM-dev3/Gamz/releases/tag/v1.0.0",
                "assets": []
              }
            ]
        """.trimIndent()
        val info = UpdateChecker.parseReleasesJson(body)
        assertEquals("1.0.0", info?.versionName)
        assertFalse(info?.prerelease == true)
    }
}
