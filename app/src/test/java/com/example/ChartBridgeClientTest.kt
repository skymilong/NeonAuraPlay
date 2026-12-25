package com.example

import com.example.data.model.AppSettings
import com.example.data.model.ChartBridgeConfig
import com.example.data.model.ChartImportMetadata
import com.example.data.model.ChartImportReviewType
import com.example.data.model.ChartImportStatus
import com.example.data.model.ChartImportSuggestion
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

    @Test
    fun chartTrackMatchHelper_resolvesCompletedTrackByTitleAndArtist() {
        val candidates = listOf(
            com.example.data.model.JellyfinTrack(
                id = "jf-wrong-artist",
                title = "我还想她",
                artist = "翻唱歌手",
                album = "翻唱合集",
                streamUrl = "http://jf/audio/1"
            ),
            com.example.data.model.JellyfinTrack(
                id = "jf-jj-lin-100",
                title = "我还想她",
                artist = "林俊杰",
                album = "JJ陆",
                streamUrl = "http://jf/audio/2"
            )
        )
        val matched = com.example.viewmodel.ChartTrackMatchHelper.findBestJellyfinMatch(
            targetTitle = "我还想她",
            targetArtist = "林俊杰",
            candidates = candidates
        )
        assertEquals("jf-jj-lin-100", matched?.id)
    }

    @Test
    fun musicQueueOperations_searchInsertAndPlay_preservesExistingQueueAndDeduplicates() {
        val a = com.example.data.model.JellyfinTrack(id = "a", title = "晴天", artist = "周杰伦", album = "叶惠美", streamUrl = "http://jf/a")
        val b = com.example.data.model.JellyfinTrack(id = "b", title = "兰亭序", artist = "周杰伦", album = "魔杰座", streamUrl = "http://jf/b")
        val c = com.example.data.model.JellyfinTrack(id = "c", title = "七里香", artist = "周杰伦", album = "七里香", streamUrl = "http://jf/c")
        val searched = com.example.data.model.JellyfinTrack(id = "x", title = "我还想她", artist = "林俊杰", album = "JJ陆", streamUrl = "http://jf/x")

        // Currently playing B (index 1): inserting searched track X places it at index 2 and preserves A, B, C
        val (queue1, idx1) = com.example.viewmodel.MusicQueueOperations.insertAndPlay(
            queue = listOf(a, b, c),
            currentIndex = 1,
            track = searched
        )
        assertEquals(listOf("a", "b", "x", "c"), queue1.map { it.id })
        assertEquals(2, idx1)

        // Searching an already-queued track A jumps directly to index 0 without duplicating
        val (queue2, idx2) = com.example.viewmodel.MusicQueueOperations.insertAndPlay(
            queue = queue1,
            currentIndex = idx1,
            track = a
        )
        assertEquals(listOf("a", "b", "x", "c"), queue2.map { it.id })
        assertEquals(0, idx2)

        // Play-next moves C right after current track A (index 0 -> inserted at index 1)
        val (queue3, idx3) = com.example.viewmodel.MusicQueueOperations.insertNextUp(
            queue = queue2,
            currentIndex = idx2,
            track = c
        )
        assertEquals(listOf("a", "c", "b", "x"), queue3.map { it.id })
        assertEquals(0, idx3)
    }

    @Test
    fun musicQueueOperations_previewToLosslessUpgrade_replacesActivePreviewInPlace() {
        val preview = com.example.data.model.JellyfinTrack(
            id = "chart_preview:4_雨爱_杨丞琳",
            title = "雨爱",
            artist = "杨丞琳",
            album = "Rainie & Love",
            itemType = "ChartPreview",
            streamUrl = "http://bridge/stream"
        )
        val other = com.example.data.model.JellyfinTrack(id = "jf-other", title = "晴天", artist = "周杰伦", album = "叶惠美", streamUrl = "http://jf/other")
        val lossless = com.example.data.model.JellyfinTrack(
            id = "jf-lossless-yuai",
            title = "雨爱",
            artist = "杨丞琳",
            album = "Rainie & Love",
            itemType = "Audio",
            container = "flac",
            streamUrl = "http://jf/lossless"
        )

        val key = com.example.data.model.MediaFileParser.normalizeSongKey("雨爱", "杨丞琳")
        val result = com.example.viewmodel.MusicQueueOperations.replaceMatchingPreviewInQueue(
            queue = listOf(other, preview),
            currentIndex = 1,
            targetSongKey = key,
            losslessTrack = lossless
        )
        assertTrue(result.replacedAny)
        assertTrue(result.replacedCurrent)
        assertEquals(1, result.currentIndex)
        assertEquals("jf-lossless-yuai", result.queue[1].id)
        assertFalse(result.queue[1].isChartPreview)
    }

    @Test
    fun parseExternalSearchJson_resolvesSourceLabelsAndFlexiblePayloads() {
        val base = "http://192.168.1.100:5290"
        val json = """
            {
              "tracks": [
                {
                  "title": "雨爱",
                  "artist": "杨丞琳",
                  "album": "Rainie & Love...?",
                  "durationMs": 259000,
                  "source": "migu",
                  "sourceName": "咪咕音乐",
                  "streamUrl": "/api/v1/charts/stream?id=123&source=migu",
                  "importStatus": "none",
                  "sourceRef": "gma:migu:123"
                },
                {
                  "title": "晴天",
                  "artist": "周杰伦",
                  "source": "netease",
                  "jellyfinItemId": "jf-qingtian-1",
                  "importStatus": "none"
                }
              ]
            }
        """.trimIndent()

        val tracks = ChartBridgeClient.parseExternalSearchJson(json, base)
        assertEquals(2, tracks.size)

        assertEquals("咪咕音乐", tracks[0].source)
        assertEquals("http://192.168.1.100:5290/api/v1/charts/stream?id=123&source=migu", tracks[0].streamUrl)
        assertTrue(tracks[0].canPreviewStream)
        assertFalse(tracks[0].isMatchedInLibrary)

        assertEquals("网易云音乐", tracks[1].source)
        assertTrue(tracks[1].isMatchedInLibrary)
        assertEquals(ChartImportStatus.DONE, tracks[1].importStatus)

        // Nested data.results wrapper also supported
        val nested = """{"data":{"results":[{"name":"夜曲","artist":"周杰伦","platform":"qq"}]}}"""
        val nestedTracks = ChartBridgeClient.parseExternalSearchJson(nested, base)
        assertEquals(1, nestedTracks.size)
        assertEquals("夜曲", nestedTracks[0].title)
        assertEquals("QQ音乐", nestedTracks[0].source)
    }

    @Test
    fun parseDirectImportQuery_andSearchUrlNormalization() {
        assertEquals("晴天" to "周杰伦", ChartBridgeClient.parseDirectImportQuery("晴天 - 周杰伦"))
        assertEquals("兰亭序" to "周杰伦", ChartBridgeClient.parseDirectImportQuery("兰亭序 / 周杰伦"))
        assertEquals("I Did Something Bad" to "", ChartBridgeClient.parseDirectImportQuery("I Did Something Bad"))
        assertEquals("http://192.168.1.100:5290", ChartBridgeClient.normalizeBaseUrl("http://192.168.1.100:5290/api/v1/search/"))
        assertEquals("http://192.168.1.100:5290", ChartBridgeClient.normalizeBaseUrl("http://192.168.1.100:5290/api/v1/charts/search"))
    }

    @Test
    fun findBlockingExistingImportTask_blocksDuplicatesButAllowsRetryingFailed() {
        val tasks = listOf(
            ChartImportTaskItem(
                taskId = "t-downloading",
                trackKey = "1_我的未来式_郭采洁",
                title = "我的未来式",
                artist = "郭采洁",
                sourceRef = "gma:migu:1001",
                status = ChartImportStatus.DOWNLOADING
            ),
            ChartImportTaskItem(
                taskId = "t-done",
                trackKey = "2_晴天_周杰伦",
                title = "晴天",
                artist = "周杰伦",
                status = ChartImportStatus.DONE,
                jellyfinItemId = "jf-1"
            ),
            ChartImportTaskItem(
                taskId = "t-failed",
                trackKey = "3_失败曲目_歌手",
                title = "失败曲目",
                artist = "歌手",
                status = ChartImportStatus.FAILED
            )
        )

        // Blocks duplicate by song key or sourceRef while in-flight
        assertEquals(
            "t-downloading",
            com.example.viewmodel.ChartTrackMatchHelper.findBlockingExistingImportTask(
                tasks = tasks,
                title = "我的未来式",
                artist = "郭采洁"
            )?.taskId
        )
        assertEquals(
            "t-downloading",
            com.example.viewmodel.ChartTrackMatchHelper.findBlockingExistingImportTask(
                tasks = tasks,
                title = "我的未来式 (Live)",
                artist = "未知歌手",
                sourceRef = "gma:migu:1001"
            )?.taskId
        )

        // Blocks duplicate when already DONE
        assertEquals(
            "t-done",
            com.example.viewmodel.ChartTrackMatchHelper.findBlockingExistingImportTask(
                tasks = tasks,
                title = "晴天",
                artist = "周杰伦"
            )?.taskId
        )

        // Allows re-submitting a previously FAILED track
        assertNull(
            com.example.viewmodel.ChartTrackMatchHelper.findBlockingExistingImportTask(
                tasks = tasks,
                title = "失败曲目",
                artist = "歌手"
            )
        )

        // Allows re-submitting a previously CANCELED track
        val canceledTasks = listOf(
            ChartImportTaskItem(
                taskId = "t-canceled",
                trackKey = "4_已取消曲目_歌手",
                title = "已取消曲目",
                artist = "歌手",
                status = ChartImportStatus.CANCELED
            )
        )
        assertNull(
            com.example.viewmodel.ChartTrackMatchHelper.findBlockingExistingImportTask(
                tasks = canceledTasks,
                title = "已取消曲目",
                artist = "歌手"
            )
        )
    }

    @Test
    fun parseImportPollJson_parsesMetadataAndDuplicateConflictReviewPayloadsAndCanceled() {
        val metadataReviewJson = """
            {
              "taskId": "uuid-review-1",
              "status": "needs_review",
              "reviewType": "metadata",
              "errorMessage": "Album tag is empty",
              "jellyfinItemId": "",
              "existingLibraryPath": "",
              "meta": {
                "artist": "陈鸿宇",
                "album": "《黑神话：悟空》游戏音乐精选集",
                "title": "看见"
              },
              "suggestion": {
                "artist": "陈鸿宇",
                "album": "",
                "title": "看见",
                "confidence": 0.9,
                "reason": "Filename and embedded artist tag both identify 陈鸿宇"
              }
            }
        """.trimIndent()
        val metaPoll = ChartBridgeClient.parseImportPollJson(metadataReviewJson)
        assertEquals(ChartImportStatus.NEEDS_REVIEW, metaPoll.status)
        assertEquals(ChartImportReviewType.METADATA, metaPoll.reviewType)
        assertEquals("看见", metaPoll.meta?.title)
        assertEquals("陈鸿宇", metaPoll.meta?.artist)
        assertEquals("《黑神话：悟空》游戏音乐精选集", metaPoll.meta?.album)
        assertEquals(0.9, metaPoll.suggestion?.confidence ?: 0.0, 0.001)
        assertEquals("Filename and embedded artist tag both identify 陈鸿宇", metaPoll.suggestion?.reason)

        val conflictJson = """
            {
              "taskId": "uuid-conflict-2",
              "status": "needs_review",
              "reviewType": "duplicate_conflict",
              "existingLibraryPath": "/music/周杰伦/魔杰座/兰亭序.flac",
              "meta": {
                "artist": "周杰伦",
                "album": "魔杰座",
                "title": "兰亭序"
              }
            }
        """.trimIndent()
        val conflictPoll = ChartBridgeClient.parseImportPollJson(conflictJson)
        assertEquals(ChartImportStatus.NEEDS_REVIEW, conflictPoll.status)
        assertEquals(ChartImportReviewType.DUPLICATE_CONFLICT, conflictPoll.reviewType)
        assertEquals("/music/周杰伦/魔杰座/兰亭序.flac", conflictPoll.existingLibraryPath)

        val canceledPoll = ChartBridgeClient.parseImportPollJson(
            """{"taskId":"uuid-3","status":"canceled","message":"任务已取消"}"""
        )
        assertEquals(ChartImportStatus.CANCELED, canceledPoll.status)
        assertTrue(canceledPoll.status.isRetryable)
        assertFalse(canceledPoll.status.isInFlight)
    }

    @Test
    fun importTasksCodec_roundTripsReviewFieldsAndCanceledStatus() {
        val tasks = listOf(
            ChartImportTaskItem(
                taskId = "review-meta-1",
                trackKey = "k1",
                title = "看见",
                artist = "陈鸿宇",
                album = "",
                status = ChartImportStatus.NEEDS_REVIEW,
                reviewType = ChartImportReviewType.METADATA,
                reviewMeta = ChartImportMetadata(
                    title = "看见",
                    artist = "陈鸿宇",
                    album = "《黑神话：悟空》游戏音乐精选集"
                ),
                reviewSuggestion = ChartImportSuggestion(
                    title = "看见",
                    artist = "陈鸿宇",
                    album = "",
                    confidence = 0.9,
                    reason = "Album tag is empty"
                )
            ),
            ChartImportTaskItem(
                taskId = "review-dup-2",
                trackKey = "k2",
                title = "兰亭序",
                artist = "周杰伦",
                status = ChartImportStatus.NEEDS_REVIEW,
                reviewType = ChartImportReviewType.DUPLICATE_CONFLICT,
                existingLibraryPath = "/music/周杰伦/魔杰座/兰亭序.flac"
            ),
            ChartImportTaskItem(
                taskId = "canceled-3",
                trackKey = "k3",
                title = "晴天",
                artist = "周杰伦",
                status = ChartImportStatus.CANCELED
            )
        )

        val decoded = ChartImportTasksCodec.decode(ChartImportTasksCodec.encode(tasks))
        assertEquals(3, decoded.size)

        assertEquals(ChartImportReviewType.METADATA, decoded[0].effectiveReviewType)
        assertEquals("《黑神话：悟空》游戏音乐精选集", decoded[0].preferredReviewAlbum)
        assertEquals(0.9, decoded[0].reviewSuggestion?.confidence ?: 0.0, 0.001)

        assertEquals(ChartImportReviewType.DUPLICATE_CONFLICT, decoded[1].effectiveReviewType)
        assertEquals("/music/周杰伦/魔杰座/兰亭序.flac", decoded[1].existingLibraryPath)

        assertEquals(ChartImportStatus.CANCELED, decoded[2].status)
    }

    @Test
    fun parseSubscriptionUpdatesJson_parsesBackendContractAndUnreadCounts() {
        val json = """
            {
              "user": "gudong",
              "subscribed_count": 4,
              "unread_count": 2,
              "ack_at": "2026-12-21T15:29:21Z",
              "updates": [
                {
                  "item_id": "07a385db4c40c37a38674d7cf55913ca",
                  "album_id": "63f24290dcec276fefd93c94013bdb09",
                  "album_name": "每日新闻 · 国内早报",
                  "title": "2026-12-21 国内早报",
                  "artist": "每日新闻",
                  "duration_sec": 391,
                  "has_lyrics": true,
                  "primary_image_tag": "bf0445db1c0a2a61b186d4a36ec04a5f",
                  "date_created": "2026-12-21T14:50:22Z",
                  "is_unread": true
                },
                {
                  "item_id": "item-bbc-2",
                  "album_id": "album-bbc-1",
                  "album_name": "每日英语 · BBC 6 Minute English",
                  "title": "AI in everyday life",
                  "artist": "BBC",
                  "duration_sec": 360,
                  "has_lyrics": false,
                  "primary_image_tag": "",
                  "date_created": "2026-12-21T06:00:00Z",
                  "is_unread": true
                },
                {
                  "item_id": "item-old-3",
                  "album_id": "63f24290dcec276fefd93c94013bdb09",
                  "album_name": "每日新闻 · 国内早报",
                  "title": "2026-12-20 国内早报",
                  "artist": "每日新闻",
                  "duration_sec": 380,
                  "has_lyrics": true,
                  "date_created": "2026-12-20T06:00:00Z",
                  "is_unread": false
                }
              ]
            }
        """.trimIndent()

        val parsed = ChartBridgeClient.parseSubscriptionUpdatesJson(json)
        assertEquals("gudong", parsed.user)
        assertEquals(4, parsed.subscribedCount)
        assertEquals(2, parsed.unreadCount)
        assertEquals("2026-12-21T15:29:21Z", parsed.ackAt)
        assertEquals(3, parsed.updates.size)

        val first = parsed.updates[0]
        assertEquals("07a385db4c40c37a38674d7cf55913ca", first.itemId)
        assertEquals("63f24290dcec276fefd93c94013bdb09", first.albumId)
        assertEquals("每日新闻 · 国内早报", first.albumName)
        assertEquals(391_000L, first.durationMs)
        assertTrue(first.hasLyrics)
        assertEquals("bf0445db1c0a2a61b186d4a36ec04a5f", first.primaryImageTag)
        assertTrue(first.isUnread)

        val hubState = com.example.data.model.SubscriptionHubUiState(
            subscribedAlbumIds = setOf("63f24290dcec276fefd93c94013bdb09", "album-bbc-1"),
            subscribedCount = parsed.subscribedCount,
            unreadCount = parsed.unreadCount,
            updates = parsed.updates
        )
        assertTrue(hubState.isAlbumSubscribed("63f24290dcec276fefd93c94013bdb09"))
        assertFalse(hubState.isAlbumSubscribed("unknown-album"))
        assertEquals(1, hubState.unreadCountByAlbumId["63f24290dcec276fefd93c94013bdb09"])
        assertEquals(1, hubState.unreadCountByAlbumId["album-bbc-1"])
    }

    @Test
    fun parseSubscribedAlbumIdsJson_handlesArrayAndObjectShapes() {
        val objJson = """
            {
              "user": "gudong",
              "subscriptions": [
                { "album_id": "alb-1", "album_name": "国内早报" },
                { "id": "alb-2", "name": "BBC Global News" }
              ]
            }
        """.trimIndent()
        assertEquals(setOf("alb-1", "alb-2"), ChartBridgeClient.parseSubscribedAlbumIdsJson(objJson))

        val arrayJson = """["alb-3", "alb-4"]"""
        assertEquals(setOf("alb-3", "alb-4"), ChartBridgeClient.parseSubscribedAlbumIdsJson(arrayJson))

        val nestedJson = """{"data":{"albums":[{"Id":"alb-5"}]}}"""
        assertEquals(setOf("alb-5"), ChartBridgeClient.parseSubscribedAlbumIdsJson(nestedJson))

        val imgUrl = com.example.data.network.JellyfinApiClient.buildPrimaryImageUrl(
            config = com.example.data.model.JellyfinConfig(
                serverUrl = "http://192.168.1.10:8096/",
                apiKey = "tok123"
            ),
            itemId = "07a385db",
            imageTag = "bf0445db",
            maxWidth = 240
        )
        assertEquals(
            "http://192.168.1.10:8096/Items/07a385db/Images/Primary?fillWidth=240&fillHeight=240&quality=90&tag=bf0445db&api_key=tok123",
            imgUrl
        )
    }

    @Test
    fun chartTrackMatchHelper_rejectsDifferentArtistAndVariantWithSameTitle() {
        val library = listOf(
            com.example.data.model.JellyfinTrack(
                id = "jf-chenli-1",
                title = "易燃易爆炸",
                artist = "陈粒",
                album = "如也",
                streamUrl = "http://jf/audio/chenli"
            )
        )

        // Exact title + same artist matches
        assertEquals(
            "jf-chenli-1",
            com.example.viewmodel.ChartTrackMatchHelper.findBestJellyfinMatch(
                targetTitle = "易燃易爆炸",
                targetArtist = "陈粒",
                candidates = library
            )?.id
        )

        // Exact title + different artists MUST NOT falsely match
        assertNull(
            com.example.viewmodel.ChartTrackMatchHelper.findBestJellyfinMatch(
                targetTitle = "易燃易爆炸",
                targetArtist = "懵懵的柳叶琴",
                candidates = library
            )
        )
        assertNull(
            com.example.viewmodel.ChartTrackMatchHelper.findBestJellyfinMatch(
                targetTitle = "易燃易爆炸",
                targetArtist = "低沉的巴拉拉卡琴",
                candidates = library
            )
        )
        assertNull(
            com.example.viewmodel.ChartTrackMatchHelper.findBestJellyfinMatch(
                targetTitle = "易燃易爆炸",
                targetArtist = "未知歌手",
                candidates = library
            )
        )

        // Live variant by same artist should not conflate with studio track
        assertNull(
            com.example.viewmodel.ChartTrackMatchHelper.findBestJellyfinMatch(
                targetTitle = "易燃易爆炸 (Live)",
                targetArtist = "陈粒",
                candidates = library
            )
        )

        // Server conflict guard detects same-script artist mismatch while preserving aliases
        assertTrue(
            com.example.viewmodel.ChartTrackMatchHelper.isServerMatchArtistConflict("懵懵的柳叶琴", "陈粒")
        )
        assertFalse(
            com.example.viewmodel.ChartTrackMatchHelper.isServerMatchArtistConflict("陈粒", "陈粒")
        )
        assertFalse(
            com.example.viewmodel.ChartTrackMatchHelper.isServerMatchArtistConflict("G.E.M. 邓紫棋", "邓紫棋")
        )
        assertFalse(
            com.example.viewmodel.ChartTrackMatchHelper.isServerMatchArtistConflict("周杰伦", "Jay Chou")
        )
    }

    @Test
    fun replaceSourceCodecAndUiState_roundTripAndTrackActiveState() {
        val task = ChartImportTaskItem(
            taskId = "replace-task-9",
            trackKey = "replace:jf-old-1:src-1",
            title = "易燃易爆炸",
            artist = "陈粒",
            album = "如也",
            sourceChartId = "replace_source",
            sourceChartName = "换源 · 咪咕音乐",
            sourceRef = "gma:migu:999",
            status = ChartImportStatus.DOWNLOADING,
            isReplaceSource = true,
            replaceTargetTrackId = "jf-old-1",
            replaceTargetContainer = "m4a"
        )
        val decoded = ChartImportTasksCodec.decode(ChartImportTasksCodec.encode(listOf(task)))
        assertEquals(1, decoded.size)
        assertTrue(decoded[0].isReplaceSource)
        assertEquals("jf-old-1", decoded[0].replaceTargetTrackId)
        assertEquals("m4a", decoded[0].replaceTargetContainer)

        val activeState = com.example.data.model.TrackSourceReplaceUiState(
            activeTaskId = "replace-task-9",
            activeTargetTrackId = "jf-old-1",
            activeStatus = ChartImportStatus.DOWNLOADING
        )
        assertTrue(activeState.isActiveTaskRunning)
        assertTrue(activeState.isReplacingTrack("jf-old-1"))
        assertFalse(activeState.isReplacingTrack("jf-other-2"))

        val finishedState = activeState.copy(activeStatus = ChartImportStatus.DONE)
        assertFalse(finishedState.isActiveTaskRunning)
        assertFalse(finishedState.isReplacingTrack("jf-old-1"))
    }

    @Test
    fun parseExternalSearchResponseJson_parsesAvailableSourcesSourceGroupAndQuality() {
        val json = """
            {
              "availableSources": [
                {"key": "all", "label": "全部"},
                {"key": "subsonic", "label": "OpenSubsonic无损", "count": 10},
                {"key": "hicn", "label": "HiCN无损", "count": 10},
                {"key": "musicapi", "label": "聚合音源", "count": 10},
                {"key": "cloud", "label": "百度网盘", "count": 5},
                {"key": "bilibili", "label": "B站", "count": 8},
                {"key": "youtube", "label": "YouTube", "count": 5}
              ],
              "tracks": [
                {
                  "rank": 1,
                  "title": "易燃易爆炸",
                  "artist": "陈粒",
                  "album": "如也",
                  "source": "subsonic",
                  "sourceName": "OpenSubsonic无损",
                  "sourceGroup": "subsonic",
                  "quality": "FLAC",
                  "sourceRef": "sub:abc123",
                  "streamUrl": "/api/v1/charts/stream?ref=sub:abc123"
                },
                {
                  "rank": 2,
                  "title": "易燃易爆炸",
                  "artist": "陈粒",
                  "album": "如也",
                  "source": "hicn",
                  "sourceName": "HiCN无损",
                  "sourceGroup": "hicn",
                  "quality": "FLAC",
                  "sourceRef": "hicn:netease:409650368"
                },
                {
                  "rank": 3,
                  "title": "易燃易爆炸 (Live)",
                  "artist": "陈粒",
                  "source": "migu",
                  "sourceName": "咪咕音乐",
                  "sourceGroup": "musicapi",
                  "quality": "HQ",
                  "sourceRef": "gma:migu:999"
                }
              ]
            }
        """.trimIndent()

        val resp = ChartBridgeClient.parseExternalSearchResponseJson(json, "http://10.0.0.2:5290")
        assertEquals(7, resp.availableSources.size)
        assertEquals("all", resp.availableSources[0].key)
        assertEquals(3, resp.availableSources[0].count)
        assertEquals("subsonic", resp.availableSources[1].key)
        assertEquals(10, resp.availableSources[1].count)
        assertEquals("OpenSubsonic无损", resp.availableSources[1].label)

        assertEquals(3, resp.tracks.size)
        val subTrack = resp.tracks[0]
        assertEquals("OpenSubsonic无损", subTrack.source)
        assertEquals("subsonic", subTrack.resolvedSourceGroup)
        assertEquals("FLAC", subTrack.displayQualityTag)
        assertTrue(subTrack.isSubsonicSource)
        assertEquals("sub:abc123", subTrack.sourceRef)

        val hicnTrack = resp.tracks[1]
        assertEquals("HiCN无损", hicnTrack.source)
        assertEquals("hicn", hicnTrack.resolvedSourceGroup)
        assertEquals("hicn:netease:409650368", hicnTrack.sourceRef)

        // Filtering on TrackSourceReplaceUiState & MusicSearchUiState
        val replaceState = com.example.data.model.TrackSourceReplaceUiState(
            candidates = resp.tracks,
            availableSources = resp.availableSources,
            selectedSourceGroup = "hicn"
        )
        assertEquals(1, replaceState.filteredCandidates.size)
        assertEquals("hicn:netease:409650368", replaceState.filteredCandidates.first().sourceRef)

        val searchState = com.example.viewmodel.MusicSearchUiState(
            externalTracks = resp.tracks,
            externalAvailableSources = resp.availableSources,
            selectedExternalSourceGroup = "musicapi"
        )
        assertEquals(1, searchState.filteredExternalTracks.size)
        assertEquals("咪咕音乐", searchState.filteredExternalTracks.first().source)
    }

    @Test
    fun jellyfinParseArtistArray_parsesSongAndAlbumCountsAcrossFallbacks() {
        val client = com.example.data.network.JellyfinApiClient()
        val arr = org.json.JSONArray(
            """
            [
              {"Id":"a1","Name":"陈粒","AlbumCount":6,"SongCount":42},
              {"Id":"a2","Name":"周杰伦","ItemCounts":{"AlbumCount":15,"SongCount":180}},
              {"Id":"a3","Name":"林俊杰","RecursiveItemCount":64,"ChildCount":12}
            ]
            """.trimIndent()
        )
        val artists = client.parseArtistArray(arr, "http://192.168.1.10:8096", "tok")
        assertEquals(3, artists.size)
        assertEquals(6, artists[0].albumCount)
        assertEquals(42, artists[0].songCount)
        assertEquals(15, artists[1].albumCount)
        assertEquals(180, artists[1].songCount)
        assertEquals(64, artists[2].songCount)
    }
}
