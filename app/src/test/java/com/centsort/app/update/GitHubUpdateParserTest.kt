package com.centsort.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdateParserTest {

    // ---------- isNewerVersion ----------

    @Test
    fun `patch version is newer`() {
        assertTrue(isNewerVersion("1.0.1", "1.0.0"))
    }

    @Test
    fun `v prefix is stripped`() {
        assertTrue(isNewerVersion("v1.2.0", "1.1.9"))
    }

    @Test
    fun `same version is not newer`() {
        assertFalse(isNewerVersion("1.0.0", "1.0.0"))
    }

    @Test
    fun `older version is not newer`() {
        assertFalse(isNewerVersion("1.1.9", "1.2.0"))
    }

    @Test
    fun `major bump wins`() {
        assertTrue(isNewerVersion("2.0.0", "1.9.9"))
    }

    @Test
    fun `invalid version returns false`() {
        assertFalse(isNewerVersion("abc", "1.0.0"))
        assertFalse(isNewerVersion("1.0", "1.0.0"))
    }

    // ---------- parseGitHubRelease ----------

    private val sampleJson = """
        {
          "tag_name": "v1.2.0",
          "name": "Centsort 1.2.0",
          "body": "New features\n- Bug fixes",
          "assets": [
            {"name": "centsort-1.2.0-arm64.apk", "browser_download_url": "https://example.com/app.apk"},
            {"name": "centsort-1.2.0-universal.apk", "browser_download_url": "https://example.com/app2.apk"}
          ]
        }
    """.trimIndent()

    @Test
    fun `parses release with apk asset`() {
        val release = parseGitHubRelease(sampleJson)!!
        assertEquals("1.2.0", release.version)
        assertEquals("Centsort 1.2.0", release.name)
        assertEquals("New features\n- Bug fixes", release.changelog)
        // Без списка ABI приоритет у универсального ассета (universal в имени)
        assertEquals("https://example.com/app2.apk", release.apkUrl)
    }

    @Test
    fun `release without apk has null url`() {
        val json = """{"tag_name":"v2.0.0","name":"x","body":"notes","assets":[]}"""
        val release = parseGitHubRelease(json)!!
        assertEquals("2.0.0", release.version)
        assertNull(release.apkUrl)
    }

    @Test
    fun `invalid json returns null`() {
        assertNull(parseGitHubRelease("not json"))
        assertNull(parseGitHubRelease("{}"))
    }

    @Test
    fun `apk detection is case insensitive`() {
        val json = """{"tag_name":"v1.0.1","assets":[{"name":"APP.APK","browser_download_url":"https://x/a.apk"}]}"""
        assertEquals("https://x/a.apk", parseGitHubRelease(json)!!.apkUrl)
    }

    // ---------- ABI splits ----------

    private val splitJson = """
        {
          "tag_name": "v1.2.0",
          "name": "Centsort 1.2.0",
          "body": "",
          "assets": [
            {"name": "app-armeabi-v7a-release.apk", "browser_download_url": "https://x/v7a.apk"},
            {"name": "app-arm64-v8a-release.apk", "browser_download_url": "https://x/arm64.apk"},
            {"name": "app-x86_64-release.apk", "browser_download_url": "https://x/x64.apk"}
          ]
        }
    """.trimIndent()

    @Test
    fun `selects apk matching device abi`() {
        val release = parseGitHubRelease(splitJson, listOf("arm64-v8a", "armeabi-v7a"))!!
        assertEquals("https://x/arm64.apk", release.apkUrl)
    }

    @Test
    fun `falls back to second supported abi`() {
        val release = parseGitHubRelease(splitJson, listOf("armeabi", "armeabi-v7a"))!!
        assertEquals("https://x/v7a.apk", release.apkUrl)
    }

    @Test
    fun `emulator x86_64 selects x86 apk`() {
        val release = parseGitHubRelease(splitJson, listOf("x86_64"))!!
        assertEquals("https://x/x64.apk", release.apkUrl)
    }

    @Test
    fun `universal apk preferred when no abi matches`() {
        val json = """
            {"tag_name":"v1.2.0","assets":[
              {"name":"app-arm64-v8a-release.apk","browser_download_url":"https://x/arm64.apk"},
              {"name":"app-release.apk","browser_download_url":"https://x/universal.apk"}
            ]}
        """.trimIndent()
        val release = parseGitHubRelease(json, listOf("mips"))!!
        assertEquals("https://x/universal.apk", release.apkUrl)
    }

    @Test
    fun `first apk is last resort fallback`() {
        val release = parseGitHubRelease(splitJson, listOf("mips"))!!
        assertEquals("https://x/v7a.apk", release.apkUrl)
    }
}
