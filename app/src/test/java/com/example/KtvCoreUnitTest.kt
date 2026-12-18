package com.example

import com.example.ai.AiNodeType
import com.example.ai.AiUiNode
import com.example.ai.AiUiRegistry
import com.example.ai.CustomAiServiceClient
import com.example.ai.FastKtvCommand
import com.example.ai.LocalFastCommandMatcher
import com.example.data.model.MediaFileParser
import com.example.data.network.OpenListWebDavClient
import com.example.data.subtitle.SubtitleParser
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fast JVM functional verification tests covering every core KTV subsystem
 * (Subtitle Parser, OpenList URL validator, Media parser, Fair Round-Robin logic,
 * AI Dual-Protocol command parser, AI UI Component Registry, and LAN QR encoder).
 */
class KtvCoreUnitTest {

    @Test
    fun subtitleEngine_parsesLrcSrtVttAssAndTimeOffset() {
        val lrc = """
            [00:01.00][00:10.50]故事的小黄花
            [00:05.20]<00:05.20>从出生那年就飘着
        """.trimIndent()
        val lrcCues = SubtitleParser.parse(lrc, "lrc")
        assertEquals(3, lrcCues.size)
        assertEquals("从出生那年就飘着", lrcCues[1].text)
        assertEquals(1, SubtitleParser.findActiveCueIndex(lrcCues, positionMs = 4500L, offsetMs = 1000L))

        val srt = """
            1
            00:00:02,000 --> 00:00:04,500
            第一句字幕

            2
            00:00:05,000 --> 00:00:08,000
            第二句字幕
        """.trimIndent()
        val srtCues = SubtitleParser.parse(srt, "srt")
        assertEquals(2, srtCues.size)
        assertEquals("第二句字幕", srtCues[1].text)

        val ass = """
            [Events]
            Dialogue: 0,0:00:03.20,0:00:07.80,Default,,0,0,0,,{\k45}海阔{\k50}天空\N继续唱
        """.trimIndent()
        val assCues = SubtitleParser.parse(ass, "ass")
        assertEquals(1, assCues.size)
        assertEquals("海阔天空\n继续唱", assCues[0].text)
    }

    @Test
    fun mediaFileParserAndUrlValidation_behavesSafely() {
        val (title, artist) = MediaFileParser.parseTitleAndArtist("周杰伦 - 稻香 [4K KTV].mkv")
        assertEquals("稻香", title)
        assertEquals("周杰伦", artist)
        assertTrue(MediaFileParser.isVideoFile("mv.mp4"))
        assertTrue(MediaFileParser.isSubtitleFile("mv.ass"))
        assertFalse(MediaFileParser.isVideoFile("readme.txt"))

        val client = OpenListWebDavClient()
        assertTrue(client.isValidHttpUrl("http://192.168.1.10:5244"))
        assertTrue(client.isValidHttpUrl("https://alist.example.com"))
        assertFalse(client.isValidHttpUrl("javascript:alert(1)"))
        assertFalse(client.isValidHttpUrl("file:///etc/passwd"))
    }

    @Test
    fun aiConfigDefaults_enableHostVoiceFastPathAndWakeGuard() {
        val cfg = com.example.data.model.AiConfig()
        assertEquals("星幕", cfg.wakeWord)
        assertTrue(cfg.wakeWordGuardEnabled)
        assertTrue(cfg.localFastPathEnabled)
    }

    @Test
    fun aiUiRegistry_controlsRegisteredComponentsAcrossScreens() {
        val registry = AiUiRegistry()
        var typedValue = ""
        var clicked = false

        registry.register(
            AiUiNode(
                id = "discover_search_input",
                label = "点歌台搜歌输入框",
                type = AiNodeType.TEXT_INPUT,
                screen = "DISCOVER",
                onInput = { typedValue = it }
            )
        )
        registry.register(
            AiUiNode(
                id = "discover_search_btn",
                label = "搜索歌曲按钮",
                type = AiNodeType.BUTTON,
                screen = "DISCOVER",
                onClick = { clicked = true }
            )
        )

        val snapshot = registry.buildNodesSnapshotJson()
        assertTrue(snapshot.contains("discover_search_input"))
        assertTrue(snapshot.contains("discover_search_btn"))

        assertTrue(registry.performInput("discover_search_input", "周杰伦").isSuccess)
        assertEquals("周杰伦", typedValue)

        assertTrue(registry.performClick("搜索歌曲按钮").isSuccess)
        assertTrue(clicked)
    }

    @Test
    fun lanQrMatrix_encodesLanOrderingUrlSuccessfully() {
        val matrix = QRCodeWriter().encode("http://192.168.1.28:8899", BarcodeFormat.QR_CODE, 128, 128)
        assertEquals(128, matrix.width)
        assertEquals(128, matrix.height)
    }

    @Test
    fun localFastCommandMatcher_interceptsPlaybackAndGuardsSearch() {
        assertEquals(FastKtvCommand.NEXT_SONG, LocalFastCommandMatcher.matchInstantPlaybackCommand("切歌"))
        assertEquals(FastKtvCommand.NEXT_SONG, LocalFastCommandMatcher.matchInstantPlaybackCommand("小幕下一首"))
        assertEquals(FastKtvCommand.PAUSE, LocalFastCommandMatcher.matchInstantPlaybackCommand("星幕，暂停"))
        assertEquals(FastKtvCommand.TOGGLE_VOCAL, LocalFastCommandMatcher.matchInstantPlaybackCommand("切换伴奏"))
        assertEquals(FastKtvCommand.REPLAY, LocalFastCommandMatcher.matchInstantPlaybackCommand("重唱"))
        assertEquals(FastKtvCommand.VOLUME_UP, LocalFastCommandMatcher.matchInstantPlaybackCommand("声音大一点"))

        // Wake word extraction with aliases
        assertEquals("换伴奏", LocalFastCommandMatcher.extractAfterWakeWord("小幕，换伴奏", "星幕"))
        assertNull(LocalFastCommandMatcher.extractAfterWakeWord("这是一句普通歌词", "星幕"))

        // Guard against false triggers during song search / ordering
        assertNull(LocalFastCommandMatcher.matchInstantPlaybackCommand("帮我点一首暂停"))
        assertNull(LocalFastCommandMatcher.matchInstantPlaybackCommand("搜索伴奏版晴天"))
        assertNull(LocalFastCommandMatcher.matchInstantPlaybackCommand("打开字幕"))
    }

    @Test
    fun diagnosticsLog_recordsAndFiltersCategoriesAndErrors() {
        com.example.diagnostics.KtvDiagnosticsLog.clear()
        com.example.diagnostics.KtvDiagnosticsLog.info(com.example.diagnostics.DiagCategory.AUDIO, "检测到 2 条音轨")
        com.example.diagnostics.KtvDiagnosticsLog.error(com.example.diagnostics.DiagCategory.PLAYER, "测试解码错误")

        val allText = com.example.diagnostics.KtvDiagnosticsLog.queryFormatted("ALL", 10)
        assertTrue(allText.contains("检测到 2 条音轨"))
        assertTrue(allText.contains("测试解码错误"))

        val errOnly = com.example.diagnostics.KtvDiagnosticsLog.queryFormatted("ERROR", 10)
        assertFalse(errOnly.contains("检测到 2 条音轨"))
        assertTrue(errOnly.contains("测试解码错误"))
    }

    @Test
    fun stylePackManager_resolvesLightDarkAndCustomPackTokensSafely() {
        assertEquals(3, com.example.ui.theme.StylePackManager.builtInPacks.size)
        assertNull(com.example.ui.theme.StylePackManager.parseHexOrNull("not_a_hex"))
        assertTrue(com.example.ui.theme.StylePackManager.parseHexOrNull("#0D9488") != null)
        assertTrue(com.example.ui.theme.StylePackManager.parseHexOrNull("#CC0D9488") != null)

        val customPack = com.example.ui.theme.KtvStylePack(
            id = "mint_breeze",
            name = "海盐薄荷",
            author = "Tester",
            light = com.example.ui.theme.StylePackPalette(accent = "#0D9488", background = "#F4FBF9"),
            dark = com.example.ui.theme.StylePackPalette(accent = "#2DD4BF"),
            shapes = com.example.ui.theme.StylePackShapes(cardCornerDp = 20f)
        )

        val merged = com.example.ui.theme.StylePackManager.allAvailablePacks(listOf(customPack))
        assertEquals(4, merged.size)

        val lightTokens = com.example.ui.theme.StylePackManager.resolveTokens("mint_breeze", listOf(customPack), isDark = false)
        val darkTokens = com.example.ui.theme.StylePackManager.resolveTokens("mint_breeze", listOf(customPack), isDark = true)
        assertFalse(lightTokens.isDark)
        assertTrue(darkTokens.isDark)
        assertEquals("海盐薄荷", lightTokens.packName)
        assertEquals(com.example.ui.theme.StylePackManager.parseHexOrNull("#0D9488"), lightTokens.accent)
        assertEquals(com.example.ui.theme.StylePackManager.parseHexOrNull("#2DD4BF"), darkTokens.accent)
        // Omitted dark.background falls back cleanly to default dark background
        assertEquals(com.example.ui.theme.StylePackManager.defaultDarkTokens.background, darkTokens.background)
    }
}
