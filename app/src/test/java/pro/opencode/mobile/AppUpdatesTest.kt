package pro.opencode.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pro.opencode.mobile.data.compareVersions
import pro.opencode.mobile.data.isNewerVersion
import pro.opencode.mobile.data.latestStableRelease
import pro.opencode.mobile.data.normalizeVersion
import pro.opencode.mobile.data.parseAppReleases
import pro.opencode.mobile.data.parseSha256Sums

class AppUpdatesTest {

    @Test
    fun versionsNormalizeAndCompare() {
        assertEquals("2.4.1", normalizeVersion("v2.4.1"))
        assertEquals("2.4.1", normalizeVersion("V2.4.1"))
        assertEquals("2.4.1", normalizeVersion("2.4.1-beta"))
        assertNull(normalizeVersion("latest"))
        assertNull(normalizeVersion(""))

        assertTrue(isNewerVersion("2.10.0", "2.9.9"))
        assertFalse(isNewerVersion("2.4.1", "2.4.1"))
        assertFalse(isNewerVersion("2.4.0", "2.4"))
        assertEquals(0, compareVersions("v2.4", "2.4.0"))
        assertTrue(compareVersions("2.4.1", "2.4.0") > 0)
    }

    @Test
    fun parsesStableReleasesWithApkAssets() {
        val json = """
            [
              {
                "tag_name": "v2.5.0",
                "name": "OC V2 2.5.0",
                "draft": false,
                "prerelease": false,
                "body": "Проверка обновлений из GitHub Releases",
                "published_at": "2026-12-20T10:00:00Z",
                "html_url": "https://github.com/StandarterDF/OCV2/releases/tag/v2.5.0",
                "assets": [
                  {"name": "SHA256SUMS.txt", "browser_download_url": "https://example.com/SHA256SUMS.txt", "size": 100},
                  {"name": "OCV2-2.5.0-release.apk", "browser_download_url": "https://example.com/OCV2-2.5.0-release.apk", "size": 12345678}
                ]
              },
              {
                "tag_name": "v2.6.0",
                "draft": false,
                "prerelease": true,
                "assets": [
                  {"name": "OCV2-2.6.0-release.apk", "browser_download_url": "https://example.com/2.6.0.apk", "size": 1}
                ]
              },
              {
                "tag_name": "v2.7.0",
                "draft": true,
                "prerelease": false,
                "assets": [
                  {"name": "OCV2-2.7.0-release.apk", "browser_download_url": "https://example.com/2.7.0.apk", "size": 1}
                ]
              },
              {
                "tag_name": "v2.4.0",
                "draft": false,
                "prerelease": false,
                "assets": []
              }
            ]
        """.trimIndent()
        val releases = parseAppReleases(json)
        assertEquals(1, releases.size)
        val release = releases.single()
        assertEquals("2.5.0", release.version)
        assertEquals("OCV2-2.5.0-release.apk", release.apkName)
        assertEquals(12345678L, release.apkSize)
        assertEquals("Проверка обновлений из GitHub Releases", release.notes)
        assertEquals("https://example.com/SHA256SUMS.txt", release.sumsUrl)
        assertEquals(release, latestStableRelease(releases))
    }

    @Test
    fun parsesSha256FromChecksumAsset() {
        val hash = "a".repeat(64)
        val sums = """
            $hash *OCV2-2.5.0-release.apk
            ${"b".repeat(64)}  OCV2-2.5.0-debug.apk
        """.trimIndent()
        assertEquals(hash, parseSha256Sums(sums, "OCV2-2.5.0-release.apk"))
        assertEquals("b".repeat(64), parseSha256Sums(sums, "OCV2-2.5.0-debug.apk"))
        assertNull(parseSha256Sums(sums, "OCV2-2.6.0-release.apk"))
        assertNull(parseSha256Sums("not a checksum", "a.apk"))
    }

    @Test
    fun picksHighestVersionAndReleaseApk() {
        val json = """
            [
              {
                "tag_name": "v2.4.1",
                "assets": [
                  {"name": "OCV2-2.4.1-release.apk", "browser_download_url": "https://example.com/2.4.1.apk", "size": 10}
                ]
              },
              {
                "tag_name": "v2.10.0",
                "assets": [
                  {"name": "OCV2-debug.apk", "browser_download_url": "https://example.com/debug.apk", "size": 5},
                  {"name": "OCV2-2.10.0-release.apk", "browser_download_url": "https://example.com/2.10.0.apk", "size": 20}
                ]
              }
            ]
        """.trimIndent()
        val latest = latestStableRelease(parseAppReleases(json))
        val release = requireNotNull(latest)
        assertEquals("2.10.0", release.version)
        assertEquals("OCV2-2.10.0-release.apk", release.apkName)
        assertEquals("https://example.com/2.10.0.apk", release.apkUrl)
    }

    @Test
    fun parsesSingleLatestReleaseObject() {
        val json = """
            {
              "tag_name": "v2.4.2",
              "assets": [
                {"name": "OCV2-2.4.2-release.apk", "browser_download_url": "https://example.com/2.4.2.apk", "size": 42}
              ]
            }
        """.trimIndent()
        val release = parseAppReleases(json).single()
        assertEquals("2.4.2", release.version)
        assertTrue(isNewerVersion(release.version, "2.4.1"))
    }
}
