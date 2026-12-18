package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.CustomAiServiceClient
import com.example.data.local.KtvDatabase
import com.example.data.model.MediaFileParser
import com.example.data.model.RemoteMediaItem
import com.example.data.network.OpenListWebDavClient
import com.example.data.repo.KtvRepository
import com.example.data.settings.SettingsStore
import com.example.data.subtitle.SubtitleParser
import com.example.data.subtitle.SubtitleSearchService
import com.example.lan.LanPlaybackBridge
import com.example.lan.LanWebKtvServer
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.ServerSocket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CoreEnginesFunctionalTest {

    @Test
    fun subtitleParser_parsesLrcSrtVttAssAndOffsetLookup() {
        val lrc = """
            [00:01.00][00:10.50]故事的小黄花
            [00:05.20]<00:05.20>从出生那年就飘着
        """.trimIndent()
        val lrcCues = SubtitleParser.parse(lrc, "lrc")
        assertEquals(3, lrcCues.size)
        assertEquals(1000L, lrcCues[0].startMs)
        assertEquals("从出生那年就飘着", lrcCues[1].text)
        assertEquals(10500L, lrcCues[2].startMs)

        // Binary search lookup with +1000ms offset
        val idx = SubtitleParser.findActiveCueIndex(lrcCues, positionMs = 4500L, offsetMs = 1000L)
        assertEquals(1, idx)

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
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:03.20,0:00:07.80,Default,,0,0,0,,{\k45}海阔{\k50}天空\N继续唱
        """.trimIndent()
        val assCues = SubtitleParser.parse(ass, "ass")
        assertEquals(1, assCues.size)
        assertEquals("海阔天空\n继续唱", assCues[0].text)
    }

    @Test
    fun fairRoundRobinQueue_interleavesUsersOneSongPerRoundAndSupportsPinning() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KtvDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settingsStore = SettingsStore(context)
        settingsStore.setFairRoundRobin(true)
        val openList = OpenListWebDavClient()
        val repo = KtvRepository(context, db, settingsStore, openList, SubtitleSearchService(openList))

        fun fakeSong(idx: Int, title: String) = RemoteMediaItem(
            serverId = 1L,
            remotePath = "/ktv/$idx-$title.mp4",
            name = "$title.mp4",
            isDirectory = false,
            sizeBytes = 1024L,
            title = title,
            artist = "歌手",
            parentPath = "/ktv",
            isVideo = true,
            isSubtitle = false
        )

        // Alice orders 3 songs first, then Bob orders 1, then Charlie orders 1
        repo.enqueueRemoteSong(fakeSong(1, "A1"), orderedBy = "小明")
        repo.enqueueRemoteSong(fakeSong(2, "A2"), orderedBy = "小明")
        val a3 = repo.enqueueRemoteSong(fakeSong(3, "A3"), orderedBy = "小明")
        repo.enqueueRemoteSong(fakeSong(4, "B1"), orderedBy = "小红")
        repo.enqueueRemoteSong(fakeSong(5, "C1"), orderedBy = "小刚")

        val fairOrder = repo.getActiveQueueSnapshot().map { "${it.orderedBy}:${it.title}:R${it.roundIndex}" }
        assertEquals(
            listOf("小明:A1:R1", "小红:B1:R1", "小刚:C1:R1", "小明:A2:R2", "小明:A3:R3"),
            fairOrder
        )

        // Pin A3 -> jumps directly to head
        repo.pinQueueItem(a3.id)
        val pinnedHead = repo.getActiveQueueSnapshot().first()
        assertEquals("A3", pinnedHead.title)
        assertTrue(pinnedHead.isPinned)

        // Verify singer stats were recorded for every user
        val stats = repo.getAllSingerStatsSnapshot()
        assertEquals(5, stats.size)
        db.close()
    }

    @Test
    fun customAiClient_parsesMultiActionToolAndUiControlJson() {
        val client = CustomAiServiceClient()
        val raw = """
            ```json
            {
              "reply": "好的，已为你开启一人一首并填好搜索关键词。",
              "actions": [
                { "tool": "set_fair_round_robin", "args": { "enabled": true } },
                { "tool": "ui_input", "args": { "node_id": "discover_search_input", "text": "晴天" } },
                { "tool": "ui_click", "args": { "node_id": "discover_search_btn" } }
              ]
            }
            ```
        """.trimIndent()
        val plan = client.parseAiPlan(raw)
        assertEquals("好的，已为你开启一人一首并填好搜索关键词。", plan.reply)
        assertEquals(3, plan.actions.size)
        assertEquals("ui_input", plan.actions[1].tool)
        assertEquals("晴天", plan.actions[1].args.getString("text"))
    }

    @Test
    fun lanWebKtvServer_servesMobileWebPageAndProcessesGuestOrderingApi() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KtvDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settingsStore = SettingsStore(context)
        settingsStore.updateLanSettings(port = 8899, passcode = "2026", autoStart = false)
        val openList = OpenListWebDavClient()
        val repo = KtvRepository(context, db, settingsStore, openList, SubtitleSearchService(openList))

        val freePort = ServerSocket(0).use { it.localPort }
        val server = LanWebKtvServer(
            repository = repo,
            playbackBridge = object : LanPlaybackBridge {
                override fun getPlaybackSnapshot(): JSONObject = JSONObject().put("title", "测试曲目")
                override suspend fun handleControlAction(action: String, value: String?): String = "ok:$action"
            }
        )
        server.start(freePort)
        delay(250L)

        val http = OkHttpClient()
        try {
            // 1. Mobile web page loads cleanly without passcode
            http.newCall(Request.Builder().url("http://127.0.0.1:$freePort/").get().build()).execute().use { resp ->
                assertEquals(200, resp.code)
                val html = resp.body?.string().orEmpty()
                assertTrue(html.contains("NeonAuraPlay · 手机扫码点歌台"))
            }

            // 2. API rejects missing passcode with 401
            http.newCall(Request.Builder().url("http://127.0.0.1:$freePort/api/status").get().build()).execute().use { resp ->
                assertEquals(401, resp.code)
            }

            // 3. API accepts valid passcode and saves guest personal song list
            val payload = """{"username":"阿珍","title":"红豆","artist":"王菲"}"""
            val addReq = Request.Builder()
                .url("http://127.0.0.1:$freePort/api/playlist/add")
                .header("X-Room-Passcode", "2026")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            http.newCall(addReq).execute().use { resp ->
                assertEquals(200, resp.code)
                val body = JSONObject(resp.body?.string().orEmpty())
                assertTrue(body.getBoolean("ok"))
            }

            val savedPlaylists = repo.getAllPersonalPlaylistsSnapshot()
            assertEquals(1, savedPlaylists.size)
            assertEquals("阿珍", savedPlaylists[0].username)
            assertEquals("红豆", savedPlaylists[0].title)
        } finally {
            server.stop()
            db.close()
        }
    }

    @Test
    fun mediaFileParser_parsesArtistTitleAndExtensions() {
        val (title, artist) = MediaFileParser.parseTitleAndArtist("周杰伦 - 稻香 [4K KTV].mkv")
        assertEquals("稻香", title)
        assertEquals("周杰伦", artist)
        assertTrue(MediaFileParser.isVideoFile("song.mp4"))
        assertTrue(MediaFileParser.isSubtitleFile("song.ass"))
    }

    @Test
    fun aiClient_parsesHeadlessBottomLayerToolActions() {
        val raw = """
            ```json
            {
              "thought": "用户要验证 Jellyfin 并切换夜间模式，直接调底层接口",
              "continue_loop": true,
              "reply": "正在实测连接并更新外观。",
              "actions": [
                { "tool": "test_jellyfin_connection", "args": {} },
                { "tool": "configure_app_settings", "args": { "appearance": "DARK", "style_pack": "warm_atelier" } },
                { "tool": "jellyfin_library", "args": { "action": "switch", "library": "有声书" } }
              ]
            }
            ```
        """.trimIndent()
        val plan = CustomAiServiceClient().parseAiPlan(raw)
        assertTrue(plan.continueLoop)
        assertEquals(3, plan.actions.size)
        assertEquals("test_jellyfin_connection", plan.actions[0].tool)
        assertEquals("DARK", plan.actions[1].args.optString("appearance"))
        assertEquals("有声书", plan.actions[2].args.optString("library"))
    }

    @Test
    fun encryptedConfigBackup_roundTripAndSecurityChecks() {
        val originalSettings = com.example.data.model.AppSettings(
            appMode = com.example.data.model.AppMode.MUSIC,
            jellyfinConfig = com.example.data.model.JellyfinConfig(
                serverUrl = "http://192.168.5.208:30013",
                username = "gudong",
                password = "secret-jf-password",
                apiKey = "jf-token-999",
                userId = "uid-42",
                serverName = "家庭音乐库"
            ),
            aiConfig = com.example.data.model.AiConfig(
                protocol = com.example.data.model.AiProtocol.GEMINI_NATIVE,
                baseUrl = "https://generativelanguage.googleapis.com/v1beta",
                apiKey = "ai-secret-key",
                model = "gemini-2.5-flash",
                ttsEnabled = false,
                continuousBargeIn = true,
                wakeWord = "小助手",
                wakeWordGuardEnabled = false,
                localFastPathEnabled = true
            ),
            defaultUsername = "房主A",
            fairRoundRobinEnabled = false,
            lanServerPort = 9011,
            lanRoomPasscode = "8888",
            lanAutoStart = false,
            subtitleFontSizeSp = 30f,
            hdForceMode = true,
            uiScale = 0.85f,
            themeAppearanceMode = com.example.ui.theme.ThemeAppearanceMode.LIGHT,
            activeStylePackId = "warm_atelier",
            customStylePacksJson = """[{"id":"custom1","name":"Custom"}]"""
        )
        val originalServers = listOf(
            com.example.data.local.MediaServerEntity(
                id = 7L,
                name = "家庭 NAS",
                baseUrl = "http://192.168.1.50:5244",
                webDavPath = "/dav",
                rootFolder = "/KTV",
                username = "nasuser",
                password = "nas-password",
                token = "nas-token",
                protocolMode = com.example.data.model.ProtocolMode.OPENLIST_AUTO.name,
                isActive = true
            )
        )
        val bundle = com.example.data.settings.ConfigBackupBundle(
            settings = originalSettings,
            servers = originalServers,
            exportedAt = 1765000000000L
        )

        // Short password rejected
        assertTrue(com.example.data.settings.EncryptedConfigBackup.encrypt(bundle, "123").isFailure)

        // Encrypt with valid password
        val encrypted = com.example.data.settings.EncryptedConfigBackup.encrypt(bundle, "MyShare#2026").getOrThrow()
        assertTrue(encrypted.startsWith(com.example.data.settings.EncryptedConfigBackup.PREFIX))
        // Sensitive secrets must not appear in plaintext
        assertTrue(!encrypted.contains("secret-jf-password"))
        assertTrue(!encrypted.contains("ai-secret-key"))
        assertTrue(!encrypted.contains("nas-password"))

        // Decrypt with chat-wrapped linebreaks & spaces
        val wrapped = encrypted.chunked(24).joinToString("\n  ")
        val restored = com.example.data.settings.EncryptedConfigBackup.decrypt(wrapped, "MyShare#2026").getOrThrow()
        assertEquals(originalSettings, restored.settings)
        assertEquals(1, restored.servers.size)
        assertEquals("家庭 NAS", restored.servers[0].name)
        assertEquals("nas-password", restored.servers[0].password)
        assertEquals("nas-token", restored.servers[0].token)
        assertTrue(restored.servers[0].isActive)

        // Wrong password must fail cleanly
        val wrongPwd = com.example.data.settings.EncryptedConfigBackup.decrypt(encrypted, "WrongPass")
        assertTrue(wrongPwd.isFailure)

        // Tampered ciphertext must fail GCM authentication
        val tampered = encrypted.dropLast(2) + if (encrypted.endsWith("AA")) "BB" else "AA"
        assertTrue(com.example.data.settings.EncryptedConfigBackup.decrypt(tampered, "MyShare#2026").isFailure)

        // Non-app format must fail cleanly
        assertTrue(com.example.data.settings.EncryptedConfigBackup.decrypt("{\"plain\":true}", "MyShare#2026").isFailure)
    }
}
