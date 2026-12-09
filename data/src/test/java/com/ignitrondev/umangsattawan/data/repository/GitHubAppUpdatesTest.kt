/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.repository

import com.ignitrondev.umangsattawan.domain.update.AppInfo
import com.ignitrondev.umangsattawan.domain.update.AppRelease
import com.ignitrondev.umangsattawan.domain.update.AppReleaseRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubAppUpdatesTest {

    @Test
    fun parsesLatestReleaseStrippingVPrefixAndPreferringApkAsset() {
        val payload = """
            {
              "tag_name": "v1.0.4",
              "html_url": "https://github.com/UmangSattawan/Velvet/releases/tag/v1.0.4",
              "body": "## What's Changed\n- Smooth 144Hz Liquid Glass\n- Fixed paused artwork sizing",
              "draft": false,
              "prerelease": false,
              "published_at": "2026-12-06T12:00:00Z",
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://github.com/UmangSattawan/Velvet/releases/download/v1.0.4/checksums.txt"
                },
                {
                  "name": "Velvet-v1.0.4.apk",
                  "browser_download_url": "https://github.com/UmangSattawan/Velvet/releases/download/v1.0.4/Velvet-v1.0.4.apk"
                }
              ]
            }
        """.trimIndent()

        val release = parseGitHubLatestRelease(payload)
        assertNotNull(release)
        assertEquals("1.0.4", release!!.version.toString())
        assertEquals(
            "https://github.com/UmangSattawan/Velvet/releases/download/v1.0.4/Velvet-v1.0.4.apk",
            release.downloadUrl,
        )
        assertEquals(2, release.notes.size)
        assertEquals("Smooth 144Hz Liquid Glass", release.notes[0].text)
    }

    @Test
    fun fallsBackToHtmlUrlWhenNoApkAssetExists() {
        val payload = """
            {
              "tag_name": "v1.1.0",
              "html_url": "https://github.com/UmangSattawan/Velvet/releases/tag/v1.1.0",
              "body": "Major audio engine improvements.",
              "draft": false,
              "assets": []
            }
        """.trimIndent()

        val release = parseGitHubLatestRelease(payload)
        assertNotNull(release)
        assertNull(release!!.apkUrl)
        assertEquals("https://github.com/UmangSattawan/Velvet/releases/tag/v1.1.0", release.downloadUrl)
        assertEquals(listOf("Major audio engine improvements."), release.notes.map { it.text })
    }

    @Test
    fun draftReleasesAreIgnored() {
        val payload = """
            {
              "tag_name": "v2.0.0",
              "html_url": "https://github.com/UmangSattawan/Velvet/releases/tag/v2.0.0",
              "draft": true,
              "assets": []
            }
        """.trimIndent()

        assertNull(parseGitHubLatestRelease(payload))
    }

    @Test
    fun startupCheckShowsPromptForNewerVersionAndDismissesForSession() = runTest {
        val newer = parseGitHubLatestRelease(
            """
            {
              "tag_name": "v1.0.4",
              "html_url": "https://github.com/UmangSattawan/Velvet/releases/tag/v1.0.4",
              "body": "- Faster startup",
              "assets": [
                { "name": "Velvet-v1.0.4.apk", "browser_download_url": "https://example.com/Velvet-v1.0.4.apk" }
              ]
            }
            """.trimIndent(),
        )!!
        val updates = DefaultAppUpdates(
            appInfo = AppInfo(versionName = "1.0.3"),
            repository = FakeReleaseRepository { listOf(newer) },
        )

        updates.checkIfDue()
        assertEquals("1.0.4", updates.available.value?.version?.toString())
        assertTrue(updates.promptVisible.value)

        updates.dismissPromptForSession()
        assertFalse(updates.promptVisible.value)
        assertNotNull(updates.available.value)

        updates.showPrompt()
        assertTrue(updates.promptVisible.value)
    }

    @Test
    fun startupCheckIgnoresNetworkAndRateLimitFailuresSilently() = runTest {
        val updates = DefaultAppUpdates(
            appInfo = AppInfo(versionName = "1.0.3"),
            repository = FakeReleaseRepository {
                throw GitHubUpdateException("Rate limit exceeded", isRateLimited = true)
            },
        )

        updates.checkIfDue()
        assertNull(updates.available.value)
        assertFalse(updates.promptVisible.value)
    }

    @Test
    fun sameOrOlderRemoteVersionDoesNotShowPrompt() = runTest {
        val same = parseGitHubLatestRelease(
            """
            {
              "tag_name": "v1.0.3",
              "html_url": "https://github.com/UmangSattawan/Velvet/releases/tag/v1.0.3",
              "assets": []
            }
            """.trimIndent(),
        )!!
        val updates = DefaultAppUpdates(
            appInfo = AppInfo(versionName = "1.0.3"),
            repository = FakeReleaseRepository { listOf(same) },
        )

        updates.checkIfDue()
        assertNull(updates.available.value)
        assertFalse(updates.promptVisible.value)
    }

    @Test
    fun extractsReleaseMediaFromBodyAndBinaryAssetsWithoutLeakingUrls() {
        val payload = """
            {
              "tag_name": "v1.0.6",
              "html_url": "https://github.com/UmangSattawan/Velvet/releases/tag/v1.0.6",
              "body": "<img width=\"500\" alt=\"New Home UI\" src=\"https://github.com/user-attachments/assets/1111-2222\" />\n- Fixed Quick Picks stability",
              "draft": false,
              "assets": [
                {
                  "name": "Velvet-v1.0.6.apk",
                  "content_type": "application/vnd.android.package-archive",
                  "browser_download_url": "https://github.com/UmangSattawan/Velvet/releases/download/v1.0.6/Velvet-v1.0.6.apk"
                },
                {
                  "name": "Lyrics_Demo.mp4",
                  "content_type": "video/mp4",
                  "browser_download_url": "https://github.com/UmangSattawan/Velvet/releases/download/v1.0.6/Lyrics_Demo.mp4"
                },
                {
                  "name": "Player_Card.png",
                  "content_type": "image/png",
                  "browser_download_url": "https://github.com/UmangSattawan/Velvet/releases/download/v1.0.6/Player_Card.png"
                }
              ]
            }
        """.trimIndent()

        val release = parseGitHubLatestRelease(payload)
        assertNotNull(release)
        assertEquals(listOf("Fixed Quick Picks stability"), release!!.notes.map { it.text })
        assertEquals(3, release.media.size)
        assertEquals("https://github.com/user-attachments/assets/1111-2222", release.media[0].url)
        assertEquals("New Home UI", release.media[0].caption)
        assertEquals("Lyrics Demo", release.media[1].caption)
        assertEquals("Player Card", release.media[2].caption)
    }

    private class FakeReleaseRepository(
        private val block: suspend () -> List<AppRelease>,
    ) : AppReleaseRepository {
        override suspend fun releases(): List<AppRelease> = block()
    }
}
