package com.example

import com.example.data.model.AppSettings
import com.example.data.model.ChartBridgeConfig
import com.example.data.model.ChartImportStatus
import com.example.data.model.ChartImportTaskItem
import com.example.data.network.ChartBridgeClient
import com.example.data.settings.ConfigBackupBundle
import com.example.data.settings.EncryptedConfigBackup
import com.example.viewmodel.ChartImportTasksCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChartBridgeClientTest {

    @Test
    fun normalizeBaseUrl_stripsApiSuffixAndAddsScheme() {
        assertEquals("http://192.168.1.100:5290", ChartBridgeClient.normalizeBaseUrl("192.168.1.100:5290/"))
        assertEquals("http://192.168.1.100:5290", ChartBridgeClient.normalizeBaseUrl("http://192.168.1.100:5290/api/v1"))
        assertEquals("https://charts.example.com", ChartBridgeClient.normalizeBaseUrl("https://charts.example.com/api/v1/charts/"))
    }

    @Test
    fun resolveUrl_handlesAbsoluteAndRelativePaths() {
        val base = "http://192.168.1.100:5290"
        assertEquals(
            "http://192.168.1.100:5290/api/v1/charts/stream?id=123",
            ChartBridgeClient.resolveUrl(base, "/api/v1/charts/stream?id=123")
        )
        assertEquals(
            "https://cdn.example.com/cover.jpg",
            ChartBridgeClient.resolveUrl(base, "https://cdn.example.com/cover.jpg")
        )
        assertNull(ChartBridgeClient.resolveUrl(base, "null"))
        assertNull(ChartBridgeClient.resolveUrl(base, "  "))
    }

    @Test
    fun parseChartsJson_prefersSourceNameAndFormatsIsoDate() {
        val json = """
            {
              "charts": [
                {
                  "id": "migu:27186466",
                  "name": "咪咕热歌榜",
                  "source": "migu",
                  "sourceName": "咪咕音乐",
                  "coverUrl": "https://cdn.example.com/migu.jpg",
                  "updatedAt": "2026-12-21T03:45:00Z",
                  "trackCount": 100,
                  "matchedCount": 28,
                  "previewTracks": [
                    { "rank": 1, "title": "兰亭序", "artist": "周杰伦" },
                    { "rank": 2, "title": "晴天", "artist": "周杰伦" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val charts = ChartBridgeClient.parseChartsJson(json, "http://192.168.1.100:5290")
        assertEquals(1, charts.size)
        val first = charts.first()
        assertEquals("migu:27186466", first.id)
        assertEquals("咪咕音乐", first.source)
        assertFalse(first.updatedAt.contains("T"))
        assertEquals(100, first.trackCount)
        assertEquals(28, first.matchedCount)
        assertEquals("已收录 28 / 100 首", first.matchRatioText)
        assertEquals(2, first.previewTracks.size)
    }

    @Test
    fun parseChartDetailJson_parsesLivePayloadAndAllStatuses() {
        val json = """
            {
              "id": "migu:27186466",
              "name": "咪咕热歌榜",
              "source": "migu",
              "sourceName": "咪咕音乐",
              "trackCount": 3,
              "matchedCount": 1,
              "tracks": [
                {
                  "rank": 1,
                  "title": "兰亭序",
                  "artist": "周杰伦",
                  "album": "魔杰座",
                  "durationMs": 253000,
                  "jellyfinItemId": "16773134fa09614d905d36129e6853e7",
                  "importStatus": "done",
                  "sourceRef": "gma:migu:600902000006889030|2|ZQ24"
                },
                {
                  "rank": 4,
                  "title": "雨爱",
                  "artist": "杨丞琳",
                  "streamUrl": "http://192.168.1.100:5290/api/v1/charts/stream?id=abc&quality=high&source=migu",
                  "importStatus": "none",
                  "sourceRef": "gma:migu:abc"
                },
                {
                  "rank": 5,
                  "title": "孤勇者",
                  "artist": "陈奕迅",
                  "importStatus": "tagging"
                }
              ]
            }
        """.trimIndent()

        val detail = ChartBridgeClient.parseChartDetailJson(json, "http://192.168.1.100:5290")
        assertEquals("migu:27186466", detail.id)
        assertEquals("咪咕音乐", detail.source)
        assertEquals(1, detail.effectiveMatchedCount)

        val t1 = detail.tracks[0]
        assertTrue(t1.isMatchedInLibrary)
        assertEquals(ChartImportStatus.DONE, t1.importStatus)

        val t2 = detail.tracks[1]
        assertFalse(t2.isMatchedInLibrary)
        assertTrue(t2.canPreviewStream)
        assertEquals(ChartImportStatus.NONE, t2.importStatus)

        val t3 = detail.tracks[2]
        assertEquals(ChartImportStatus.TAGGING, t3.importStatus)
        assertTrue(t3.importStatus.isInFlight)
    }

    @Test
    fun parseImportAndPollJson_handlesAlreadyInLibraryAndAllEightLiveStates() {
        val already = ChartBridgeClient.parseImportResponseJson(
            """{"status":"already_in_library","jellyfinItemId":"jf-existing-7","message":"曲库已收录"}"""
        )
        assertTrue(already.alreadyInLibrary)
        assertEquals(ChartImportStatus.DONE, already.status)
        assertEquals("jf-existing-7", already.jellyfinItemId)

        val submitted = ChartBridgeClient.parseImportResponseJson(
            """{"taskId":"uuid-1","batchId":"batch-1","status":"pending","source":"musicapi","message":"已提交后台补全入库"}"""
        )
        assertEquals("uuid-1", submitted.taskId)
        assertEquals(ChartImportStatus.PENDING, submitted.status)

        assertEquals(ChartImportStatus.TAGGING, ChartBridgeClient.parseImportPollJson("""{"taskId":"uuid-1","status":"tagging"}""").status)
        assertEquals(ChartImportStatus.MOVING, ChartBridgeClient.parseImportPollJson("""{"taskId":"uuid-1","status":"moving"}""").status)
        assertEquals(ChartImportStatus.SCANNING, ChartBridgeClient.parseImportPollJson("""{"taskId":"uuid-1","status":"scanning"}""").status)

        val failed = ChartBridgeClient.parseImportPollJson(
            """{"taskId":"uuid-1","status":"failed","errorMessage":"未匹配到无损音源"}"""
        )
        assertEquals(ChartImportStatus.FAILED, failed.status)
        assertEquals("未匹配到无损音源", failed.errorMessage)
        assertFalse(failed.status.isInFlight)

        val done = ChartBridgeClient.parseImportPollJson(
            """{"taskId":"uuid-1","status":"done","jellyfinItemId":"jf-new-88"}"""
        )
        assertEquals(ChartImportStatus.DONE, done.status)
        assertEquals("jf-new-88", done.jellyfinItemId)
    }

    @Test
    fun importTasksCodec_andEncryptedBackup_roundTripCleanly() {
        val tasks = listOf(
            ChartImportTaskItem(
                taskId = "task-100",
                trackKey = "4_雨爱_杨丞琳",
                title = "雨爱",
                artist = "杨丞琳",
                sourceChartId = "migu:27186466",
                sourceChartName = "咪咕热歌榜",
                status = ChartImportStatus.SCANNING,
                message = "正在触发 Jellyfin 扫描"
            ),
            ChartImportTaskItem(
                taskId = "task-101",
                trackKey = "1_七里香_周杰伦",
                title = "七里香",
                artist = "周杰伦",
                status = ChartImportStatus.DONE,
                jellyfinItemId = "jf-777"
            )
        )
        val encoded = ChartImportTasksCodec.encode(tasks)
        val decoded = ChartImportTasksCodec.decode(encoded)
        assertEquals(2, decoded.size)
        assertEquals(ChartImportStatus.SCANNING, decoded[0].status)
        assertEquals("咪咕热歌榜", decoded[0].sourceChartName)
        assertTrue(decoded[1].canPlayLossless)

        val original = ConfigBackupBundle(
            settings = AppSettings(
                chartBridgeConfig = ChartBridgeConfig(
                    baseUrl = "http://192.168.1.100:5290",
                    token = "",
                    serviceName = "我的精选榜单"
                )
            ),
            servers = emptyList()
        )
        val encrypted = EncryptedConfigBackup.encrypt(original, "pass1234").getOrThrow()
        val restored = EncryptedConfigBackup.decrypt(encrypted, "pass1234").getOrThrow()
        assertEquals("http://192.168.1.100:5290", restored.settings.chartBridgeConfig.baseUrl)
        assertEquals("我的精选榜单", restored.settings.chartBridgeConfig.serviceName)
    }
}
