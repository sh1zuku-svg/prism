package com.lampa.nativeapp.data.remote

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Test
    fun `compareVersions handles multi-digit and v prefix correctly`() {
        assertEquals("prism", AppUpdater.GITHUB_REPO)
        assertTrue(AppUpdater.compareVersions("v1.0.3", "1.0.2") > 0)
        assertTrue(AppUpdater.compareVersions("v1.0.10", "v1.0.2") > 0)
        assertTrue(AppUpdater.compareVersions("v2.0.0", "1.9.99") > 0)
        assertEquals(0, AppUpdater.compareVersions("v1.0.2", "1.0.2"))
        assertTrue(AppUpdater.compareVersions("1.0.1", "v1.0.2") < 0)
    }

    @Test
    fun `parseReleasesJson skips drafts and builds combined changelog for newer versions`() {
        val sampleJson = """
            [
              {
                "tag_name": "v1.0.5-draft",
                "name": "Draft release",
                "draft": true,
                "prerelease": false,
                "body": "Should be ignored"
              },
              {
                "tag_name": "v1.0.4",
                "name": "Lampa Native v1.0.4",
                "draft": false,
                "prerelease": false,
                "published_at": "2026-12-31T23:55:00Z",
                "html_url": "https://github.com/sh1zuku-svg/lampa-native/releases/tag/v1.0.4",
                "body": "### Новое\n- Автообновление",
                "assets": [
                  {
                    "name": "lampa-native-v1.0.4-debug.apk",
                    "size": 23400000,
                    "browser_download_url": "https://example.com/v1.0.4.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.0.3",
                "name": "Lampa Native v1.0.3",
                "draft": false,
                "prerelease": false,
                "published_at": "2026-12-31T23:50:00Z",
                "html_url": "https://github.com/sh1zuku-svg/lampa-native/releases/tag/v1.0.3",
                "body": "- Новая иконка",
                "assets": []
              },
              {
                "tag_name": "v1.0.2",
                "name": "Lampa Native v1.0.2",
                "draft": false,
                "prerelease": false,
                "body": "- Старая версия"
              }
            ]
        """.trimIndent()

        val releases = AppUpdater.parseReleasesJson(sampleJson, json)
        assertEquals(3, releases.size)

        val result = AppUpdater.buildUpdateCheckResult("1.0.2", releases)
        assertTrue(result.isUpdateAvailable)
        assertEquals("v1.0.4", result.latestRelease?.tagName)
        assertEquals("https://example.com/v1.0.4.apk", result.latestRelease?.apkDownloadUrl)
        assertTrue(result.combinedChangelog.contains("v1.0.4"))
        assertTrue(result.combinedChangelog.contains("Автообновление"))
        assertTrue(result.combinedChangelog.contains("v1.0.3"))
        assertFalse(result.combinedChangelog.contains("Старая версия"))
    }

    @Test
    fun `buildUpdateCheckResult reports up to date when current equals latest`() {
        val sampleJson = """
            [
              {
                "tag_name": "v1.0.3",
                "name": "Lampa Native v1.0.3",
                "draft": false,
                "prerelease": false,
                "body": "- История изменений",
                "assets": []
              }
            ]
        """.trimIndent()

        val releases = AppUpdater.parseReleasesJson(sampleJson, json)
        val result = AppUpdater.buildUpdateCheckResult("1.0.3", releases)
        assertFalse(result.isUpdateAvailable)
        assertTrue(result.combinedChangelog.contains("История изменений"))
    }
}
