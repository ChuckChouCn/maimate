package com.maimai.favpoc.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun compareSemverHandlesPatchMinorMajorAndPrefix() {
        assertEquals(0, compareSemver("v0.4.4", "0.4.4"))
        assertTrue(compareSemver("0.4.5", "0.4.4") > 0)
        assertTrue(compareSemver("0.5.0", "0.4.9") > 0)
        assertTrue(compareSemver("1.0.0", "0.9.9") > 0)
        assertTrue(compareSemver("0.4.4", "0.4.5") < 0)
        assertTrue(compareSemver("0.4.10", "0.4.9") > 0)
    }

    @Test
    fun isNewerReleasePrefersVersionCodeThenSemver() {
        assertTrue(isNewerRelease(28, "0.4.4", 27, "0.4.4"))
        assertFalse(isNewerRelease(26, "0.5.0", 27, "0.4.4"))
        assertTrue(isNewerRelease(27, "0.4.5", 27, "0.4.4"))
        assertTrue(isNewerRelease(0, "0.4.5", 27, "0.4.4"))
        assertFalse(isNewerRelease(27, "0.4.4", 27, "0.4.4"))
    }

    @Test
    fun remoteReleaseProvidesBothDownloadSourcesAndAlternates() {
        val release = RemoteRelease(
            versionCode = 33,
            versionName = "0.4.5",
            publishedAt = "2026-12-09T10:20:57Z",
            r2ApkUrl = "https://maimate.chuckchou.me/maimate-0.4.5-release.apk",
            githubApkUrl = "https://github.com/ChuckChouCn/maimate/releases/download/v0.4.5/maimate-0.4.5-release.apk",
            sha256 = "abc",
            sizeBytes = 60537422L,
            changelog = "test",
        )
        assertEquals(
            listOf(UpdateDownloadSource.GITHUB_RELEASE, UpdateDownloadSource.CLOUDFLARE_R2),
            release.availableSources(),
        )
        assertEquals(
            UpdateDownloadSource.CLOUDFLARE_R2,
            release.alternateSource(UpdateDownloadSource.GITHUB_RELEASE),
        )
        assertEquals(
            UpdateDownloadSource.GITHUB_RELEASE,
            release.alternateSource(UpdateDownloadSource.CLOUDFLARE_R2),
        )
    }

    @Test
    fun formatFileSizeFormatsKbAndMb() {
        assertEquals("", formatFileSize(0L))
        assertEquals("512 KB", formatFileSize(512 * 1024L))
        assertEquals("25.5 MB", formatFileSize((25.5 * 1024 * 1024).toLong()))
    }
}
