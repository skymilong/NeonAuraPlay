package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.model.AppSettings
import com.example.data.model.ServiceTestState
import com.example.data.network.GitHubReleaseChecker
import com.example.ui.theme.BackgroundStyleMode
import com.example.ui.theme.GradientDirection
import com.example.ui.theme.StylePackManager
import com.example.ui.theme.StyleVisualTuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StyleTuningAndServiceStatusTest {

    @Test
    fun classifyMessage_treatsJellyfinLoggedInAsSuccess() {
        assertEquals(
            ServiceTestState.SUCCESS,
            ServiceTestState.classifyMessage("已登录「zdp」(df9cf8c570d4)，共发现 683 首曲目")
        )
        assertEquals(
            ServiceTestState.SUCCESS,
            ServiceTestState.classifyMessage("已连接「家庭媒体库」")
        )
        assertEquals(
            ServiceTestState.TESTING,
            ServiceTestState.classifyMessage("正在连接并验证 Jellyfin...")
        )
        assertEquals(
            ServiceTestState.ERROR,
            ServiceTestState.classifyMessage("连接失败：用户名或密码错误")
        )
    }

    @Test
    fun styleVisualTuning_clampsUnsafeValuesAndRoundTripsJson() {
        val raw = StyleVisualTuning(
            backgroundMode = BackgroundStyleMode.AURORA,
            gradientTintHex = "#2563EB",
            gradientSecondaryHex = "#7C3AED",
            gradientDirection = GradientDirection.TOP_TO_BOTTOM,
            gradientIntensity = 0.99f, // should clamp to MAX_GRADIENT_INTENSITY
            surfaceOpacity = 0.10f, // should clamp to MIN_SURFACE_OPACITY
            accentOverrideHex = "#FACC15",
            cardCornerDp = 99f, // should clamp to MAX_CARD_CORNER_DP
            buttonCornerDp = 1f, // should clamp to MIN_BUTTON_CORNER_DP
            borderWidthDp = 12f // should clamp to MAX_BORDER_WIDTH_DP
        )
        val normalized = raw.normalized()
        assertEquals(StyleVisualTuning.MAX_GRADIENT_INTENSITY, normalized.gradientIntensity, 0.001f)
        assertEquals(StyleVisualTuning.MIN_SURFACE_OPACITY, normalized.surfaceOpacity, 0.001f)
        assertEquals(StyleVisualTuning.MAX_CARD_CORNER_DP, normalized.cardCornerDp!!, 0.001f)
        assertEquals(StyleVisualTuning.MIN_BUTTON_CORNER_DP, normalized.buttonCornerDp!!, 0.001f)
        assertEquals(StyleVisualTuning.MAX_BORDER_WIDTH_DP, normalized.borderWidthDp!!, 0.001f)
        assertTrue(normalized.hasAnyCustomization)

        val decoded = StyleVisualTuning.fromJson(normalized.toJsonString())
        assertEquals(normalized, decoded)

        val resolved = StylePackManager.resolveTokens(
            pack = StylePackManager.builtInPacks.first(),
            isDark = true,
            tuning = decoded
        )
        assertEquals(BackgroundStyleMode.AURORA, resolved.backgroundMode)
        // Bright yellow accent (#FACC15) should automatically pick dark foreground for legibility
        assertEquals(Color(0xFF141821), resolved.onAccent)
    }

    @Test
    fun defaultStyleVisualTuning_reportsNoCustomization() {
        val defaultTuning = StyleVisualTuning()
        assertFalse(defaultTuning.hasAnyCustomization)
        assertEquals("", defaultTuning.toJsonString())
    }

    @Test
    fun builtInGithubReleaseRepo_isValidSlug() {
        val defaultRepo = AppSettings.DEFAULT_GITHUB_RELEASE_REPO
        assertTrue(defaultRepo.isNotBlank())
        assertNotNull(GitHubReleaseChecker.normalizeRepoSlug(defaultRepo))
        assertEquals(defaultRepo, AppSettings().githubReleaseRepo)
    }
}
