package com.example

import com.example.ai.AppCapability
import com.example.ai.AppCapabilityRegistry
import com.example.ai.CapabilityDomain
import com.example.ai.FastKtvCommand
import com.example.ai.LocalFastCommandMatcher
import com.example.data.model.AppMode
import com.example.data.model.AppSettings
import com.example.data.model.MediaFileParser
import com.example.data.model.VideoSubMode
import com.example.data.settings.ConfigBackupBundle
import com.example.data.settings.EncryptedConfigBackup
import com.example.ui.theme.StylePackManager
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoModeCoreUnitTest {

    @Test
    fun appModeAndSubMode_storageBackwardCompatibility() {
        assertEquals(AppMode.VIDEO, AppMode.fromStorage("KTV"))
        assertEquals(AppMode.VIDEO, AppMode.fromStorage("VIDEO"))
        assertEquals(AppMode.MUSIC, AppMode.fromStorage("MUSIC"))
        assertEquals(AppMode.VIDEO, AppMode.fromStorage(null))
        assertEquals(AppMode.VIDEO, AppMode.fromStorage("unknown_future_mode"))

        assertEquals(VideoSubMode.CINEMA, VideoSubMode.fromStorage("CINEMA"))
        assertEquals(VideoSubMode.KTV, VideoSubMode.fromStorage("KTV"))
        assertEquals(VideoSubMode.CINEMA, VideoSubMode.fromStorage(null))
    }

    @Test
    fun encryptedConfigBackup_roundTripsVideoPreferencesAndLegacyKtvMode() {
        val original = AppSettings(
            appMode = AppMode.VIDEO,
            videoSubMode = VideoSubMode.KTV,
            videoDefaultSpeed = 1.5f,
            videoAutoResume = false
        )
        val bundle = ConfigBackupBundle(settings = original, servers = emptyList())
        val encrypted = EncryptedConfigBackup.encrypt(bundle, "pass1234").getOrThrow()
        val restored = EncryptedConfigBackup.decrypt(encrypted, "pass1234").getOrThrow()

        assertEquals(AppMode.VIDEO, restored.settings.appMode)
        assertEquals(VideoSubMode.KTV, restored.settings.videoSubMode)
        assertEquals(1.5f, restored.settings.videoDefaultSpeed, 0.001f)
        assertEquals(false, restored.settings.videoAutoResume)

        // Verify legacy backup JSON with appMode="KTV" migrates seamlessly to AppMode.VIDEO
        val legacyJson = EncryptedConfigBackup.serializeBundle(bundle)
        legacyJson.getJSONObject("settings").put("appMode", "KTV")
        val migrated = EncryptedConfigBackup.deserializeBundle(legacyJson)
        assertEquals(AppMode.VIDEO, migrated.settings.appMode)
    }

    @Test
    fun localFastCommandMatcher_recognizesCinemaEpisodeCommands() {
        assertEquals(
            FastKtvCommand.NEXT_SONG,
            LocalFastCommandMatcher.matchInstantPlaybackCommand("星幕下一集")
        )
        assertEquals(
            FastKtvCommand.NEXT_SONG,
            LocalFastCommandMatcher.matchInstantPlaybackCommand("下一集")
        )
    }

    @Test
    fun capabilityRegistry_marksVideoDomainAsCurrentMode() {
        val registry = AppCapabilityRegistry()
        registry.register(
            AppCapability(
                id = "switch_video_sub_mode",
                domain = CapabilityDomain.KTV,
                description = "切换观影或K歌子模式",
                applicableModes = setOf(AppMode.VIDEO),
                stateContributor = { "视频子模式=观影(CINEMA)" },
                execute = { "ok" }
            )
        )
        val prompt = registry.renderToolsPrompt(activeMode = AppMode.VIDEO)
        assertTrue(prompt.contains("[当前模式]"))
        assertTrue(prompt.contains("switch_video_sub_mode"))

        val snapshotVideo = registry.renderStateSnapshot(activeMode = AppMode.VIDEO)
        assertTrue(snapshotVideo.contains("视频子模式=观影(CINEMA)"))

        val snapshotMusic = registry.renderStateSnapshot(activeMode = AppMode.MUSIC)
        assertEquals("", snapshotMusic)
    }

    @Test
    fun mediaFileParser_normalizesLongFfmpegContainers() {
        assertEquals("M4A", MediaFileParser.formatShortContainer("mov,mp4,m4a,3gp,3g2,mj2", preferAudio = true))
        assertEquals("MP4", MediaFileParser.formatShortContainer("mov,mp4,m4a,3gp,3g2,mj2", preferAudio = false))
        assertEquals("MKV", MediaFileParser.formatShortContainer("matroska,webm", preferAudio = false))
        assertEquals("FLAC", MediaFileParser.formatShortContainer("flac", preferAudio = true))
        assertEquals("MP3", MediaFileParser.formatShortContainer("mp3", preferAudio = true))
        assertNull(MediaFileParser.formatShortContainer("   "))
        assertNull(MediaFileParser.formatShortContainer(null))
    }

    @Test
    fun stylePackManager_exportsParsesCodeFencedJsonAndMergesAiPatch() {
        val base = StylePackManager.builtInPacks.first()
        val exported = StylePackManager.exportPackJson(base)
        val fenced = "```json\n$exported\n```"
        val parsed = StylePackManager.parseStylePackJson(fenced).getOrThrow()
        assertEquals(base.name, parsed.name)
        assertFalse(parsed.isBuiltIn)

        val patch = JSONObject().apply {
            put("name", "抹茶纸感")
            put("description", "柔和护眼抹茶主题")
            put("light", JSONObject().put("accent", "#2E7D32").put("background", "#F4F8F2"))
            put("dark", JSONObject().put("accent", "#66BB6A"))
            put("shapes", JSONObject().put("cardCornerDp", 20).put("borderWidthDp", 1.5))
        }
        val merged = StylePackManager.mergeStylePackPatch(base, patch, preferKeepCustomId = false).getOrThrow()
        assertEquals("抹茶纸感", merged.name)
        assertEquals("#2E7D32", merged.light.accent)
        assertEquals("#F4F8F2", merged.light.background)
        assertEquals(base.light.surface, merged.light.surface)
        assertEquals("#66BB6A", merged.dark.accent)
        assertEquals(20f, merged.shapes.cardCornerDp, 0.001f)
        assertEquals(1.5f, merged.shapes.borderWidthDp, 0.001f)
        assertNotEquals(base.id, merged.id)

        // Tweaking an existing custom pack preserves its custom ID
        val tweak = JSONObject().put("shapes", JSONObject().put("buttonCornerDp", 18))
        val tweaked = StylePackManager.mergeStylePackPatch(merged, tweak, preferKeepCustomId = true).getOrThrow()
        assertEquals(merged.id, tweaked.id)
        assertEquals(18f, tweaked.shapes.buttonCornerDp, 0.001f)

        // Invalid hex color must fail validation cleanly
        val badPatch = JSONObject().put("light", JSONObject().put("accent", "not-a-color"))
        assertTrue(StylePackManager.mergeStylePackPatch(base, badPatch).isFailure)
    }

    @Test
    fun sidebarDisplayMode_cyclesAndParsesSafely() {
        val m1 = com.example.data.model.SidebarDisplayMode.EXPANDED
        val m2 = m1.next()
        val m3 = m2.next()
        assertEquals(com.example.data.model.SidebarDisplayMode.COMPACT, m2)
        assertEquals(com.example.data.model.SidebarDisplayMode.HIDDEN, m3)
        assertEquals(com.example.data.model.SidebarDisplayMode.EXPANDED, m3.next())
        assertEquals(com.example.data.model.SidebarDisplayMode.HIDDEN, com.example.data.model.SidebarDisplayMode.fromStorage("hidden"))
        assertEquals(com.example.data.model.SidebarDisplayMode.EXPANDED, com.example.data.model.SidebarDisplayMode.fromStorage(null))
    }

    @Test
    fun searchHistoryCodec_dedupsCapsAndRemovesEntries() {
        var json = "[]"
        json = com.example.data.model.SearchHistoryCodec.addQuery(json, "周杰伦")
        json = com.example.data.model.SearchHistoryCodec.addQuery(json, "Beyond")
        json = com.example.data.model.SearchHistoryCodec.addQuery(json, "周杰伦")
        assertEquals(listOf("周杰伦", "Beyond"), com.example.data.model.SearchHistoryCodec.decode(json))

        json = com.example.data.model.SearchHistoryCodec.removeQuery(json, "beyond")
        assertEquals(listOf("周杰伦"), com.example.data.model.SearchHistoryCodec.decode(json))

        for (i in 1..20) {
            json = com.example.data.model.SearchHistoryCodec.addQuery(json, "词条$i")
        }
        assertEquals(15, com.example.data.model.SearchHistoryCodec.decode(json).size)
        assertEquals("词条20", com.example.data.model.SearchHistoryCodec.decode(json).first())
    }

    @Test
    fun dynamicIslandBridge_detectsRomFamiliesAndFormatsShortCriticalText() {
        val oppo = com.example.player.DynamicIslandBridge.detectRomInfo("OnePlus", "OnePlus", 36)
        assertTrue(oppo.romFamily.contains("ColorOS"))
        assertTrue(oppo.supportsNativeLiveUpdates)

        val xiaomi = com.example.player.DynamicIslandBridge.detectRomInfo("Xiaomi", "Redmi", 35)
        assertTrue(xiaomi.romFamily.contains("HyperOS"))
        assertFalse(xiaomi.supportsNativeLiveUpdates)

        val shortText = com.example.player.DynamicIslandBridge.formatShortCriticalText(
            lyricLine = "这是一句非常长非常长需要被优雅截断的实时同步歌词文本",
            title = "默认标题"
        )
        assertTrue(shortText.length <= 14)
        assertTrue(shortText.endsWith("…"))

        val fallback = com.example.player.DynamicIslandBridge.formatShortCriticalText(null, "晴天")
        assertEquals("晴天", fallback)
    }
}
