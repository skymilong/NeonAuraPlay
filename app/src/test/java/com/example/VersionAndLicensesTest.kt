package com.example

import com.example.data.network.GitHubReleaseChecker
import com.example.data.network.ReleaseAssetInfo
import com.example.data.settings.AppVersionCatalog
import com.example.data.settings.OpenSourceLicenseCatalog
import com.example.data.settings.OpenSourceLicenseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionAndLicensesTest {

    @Test
    fun normalizeRepoSlug_acceptsMultipleFormatsAndRejectsInvalid() {
        assertEquals("alice/neon-ktv", GitHubReleaseChecker.normalizeRepoSlug("alice/neon-ktv"))
        assertEquals("alice/neon-ktv", GitHubReleaseChecker.normalizeRepoSlug("https://github.com/alice/neon-ktv"))
        assertEquals("alice/neon-ktv", GitHubReleaseChecker.normalizeRepoSlug("https://github.com/alice/neon-ktv/releases/latest"))
        assertEquals("alice/neon-ktv", GitHubReleaseChecker.normalizeRepoSlug("git@github.com:alice/neon-ktv.git"))
        assertNull(GitHubReleaseChecker.normalizeRepoSlug(""))
        assertNull(GitHubReleaseChecker.normalizeRepoSlug("only-owner"))
        assertNull(GitHubReleaseChecker.normalizeRepoSlug("bad space/repo"))
    }

    @Test
    fun compareVersions_handlesSemanticAndPrefixedTags() {
        assertTrue(GitHubReleaseChecker.compareVersions("v9.0.1", "9.0") > 0)
        assertTrue(GitHubReleaseChecker.compareVersions("v10.0.0", "9.9.9") > 0)
        assertEquals(0, GitHubReleaseChecker.compareVersions("v9.0.0", "9.0"))
        assertEquals(0, GitHubReleaseChecker.compareVersions("9.0", "v9.0"))
        assertTrue(GitHubReleaseChecker.compareVersions("v8.5.0", "9.0") < 0)
    }

    @Test
    fun selectBestAssetForDevice_prefersMatchingAbiThenUniversal() {
        val assets = listOf(
            ReleaseAssetInfo("NeonKTV-v9.1.0-universal.apk", 30_000_000L, "https://example.com/universal.apk"),
            ReleaseAssetInfo("NeonKTV-v9.1.0-arm64-v8a.apk", 22_000_000L, "https://example.com/arm64.apk"),
            ReleaseAssetInfo("NeonKTV-v9.1.0-x86_64.apk", 24_000_000L, "https://example.com/x86_64.apk"),
            ReleaseAssetInfo("NeonKTV-v9.1.0.aab", 28_000_000L, "https://example.com/app.aab")
        )

        val arm64Pick = GitHubReleaseChecker.selectBestAssetForDevice(assets, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals("NeonKTV-v9.1.0-arm64-v8a.apk", arm64Pick?.name)

        val fallbackPick = GitHubReleaseChecker.selectBestAssetForDevice(assets, listOf("mips64"))
        assertEquals("NeonKTV-v9.1.0-universal.apk", fallbackPick?.name)
    }

    @Test
    fun openSourceCatalog_isCompleteAndValid() {
        val projects = OpenSourceLicenseCatalog.projects
        assertTrue("Expected at least 10 open-source projects", projects.size >= 10)
        assertTrue(projects.any { it.id == "androidx-media3" })
        assertTrue(projects.any { it.id == "jellyfin-media3-ffmpeg" && it.licenseType == OpenSourceLicenseType.GPL_3_0_LGPL_2_1 })
        assertTrue(projects.any { it.id == "jetpack-compose" && it.licenseType == OpenSourceLicenseType.APACHE_2_0 })
        projects.forEach { project ->
            assertTrue("Blank name for ${project.id}", project.name.isNotBlank())
            assertTrue("Blank artifact for ${project.id}", project.artifact.isNotBlank())
            assertTrue("Invalid URL for ${project.id}", project.websiteUrl.startsWith("https://"))
            assertTrue("Blank license text for ${project.id}", project.licenseType.licenseText.isNotBlank())
        }
        assertFalse(OpenSourceLicenseCatalog.formatCompactSummary().isBlank())
        assertNotNull(AppVersionCatalog.buildHistory("9.0").firstOrNull())
    }

    @Test
    fun whatsNew_showsOncePerVersionAndHandlesPrefix() {
        assertTrue(AppVersionCatalog.shouldShowWhatsNew("", "1.0.8"))
        assertTrue(AppVersionCatalog.shouldShowWhatsNew("1.0.7", "1.0.8"))
        assertFalse(AppVersionCatalog.shouldShowWhatsNew("1.0.8", "1.0.8"))
        assertFalse(AppVersionCatalog.shouldShowWhatsNew("v1.0.8", "1.0.8"))
        assertTrue(AppVersionCatalog.shouldShowWhatsNew("1.0.8", "1.0.9"))
    }

    @Test
    fun updatePrompt_respectsIgnoredTagAndPromptsAgainOnNewerRelease() {
        assertTrue(AppVersionCatalog.shouldPromptUpdate(hasUpdate = true, releaseTag = "v1.0.9", dismissedTag = ""))
        assertFalse(AppVersionCatalog.shouldPromptUpdate(hasUpdate = true, releaseTag = "v1.0.9", dismissedTag = "v1.0.9"))
        assertFalse(AppVersionCatalog.shouldPromptUpdate(hasUpdate = true, releaseTag = "v1.0.9", dismissedTag = "1.0.9"))
        assertTrue(AppVersionCatalog.shouldPromptUpdate(hasUpdate = true, releaseTag = "v1.1.0", dismissedTag = "v1.0.9"))
        assertFalse(AppVersionCatalog.shouldPromptUpdate(hasUpdate = false, releaseTag = "v1.0.8", dismissedTag = ""))
    }

    @Test
    fun releaseEntry_separatesFeaturesAndBugFixesCleanly() {
        val latest = AppVersionCatalog.buildHistory("1.0.8").first()
        assertTrue(latest.featureHighlights.isNotEmpty())
        assertTrue(latest.bugFixHighlights.isNotEmpty())
        assertTrue(latest.featureHighlights.none { it.startsWith("【新特性】") })
        assertTrue(latest.bugFixHighlights.none { it.startsWith("【修复】") })
    }
}

