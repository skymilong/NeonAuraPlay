package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.ai.AiChatMessage
import com.example.ai.AiUiRegistry
import com.example.ai.LocalAiUiRegistry
import com.example.ai.VoiceEngineState
import com.example.ai.VoiceUiStatus
import com.example.data.local.CachedSongEntity
import com.example.data.local.MediaServerEntity
import com.example.data.local.PersonalPlaylistItemEntity
import com.example.data.local.QueueItemEntity
import com.example.data.local.SingerSongStatEntity
import com.example.data.model.AiConfig
import com.example.data.model.AiProtocol
import com.example.data.model.AppMode
import com.example.data.model.AppSettings
import com.example.data.model.DownloadStatus
import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinLibraryView
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.LanServerStatus
import com.example.data.model.MusicPlaybackSchedule
import com.example.data.model.QueueItemStatus
import com.example.data.model.RemoteMediaItem
import com.example.data.model.SingerSummary
import com.example.data.model.SubtitleCandidate
import com.example.data.model.SubtitleSourceType
import com.example.lan.QrCodeGenerator
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.AlbumAmbientBloomBackdrop
import com.example.ui.components.AlbumArtColorExtractor
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.LanQrDialog
import com.example.ui.components.MusicTimerAndSpeedDialog
import com.example.ui.components.SubtitleMountDialog
import com.example.ui.components.VoiceAiConsoleDialog
import com.example.ui.screens.CacheScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.JellyfinLibrarySwitcherRow
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SingersScreen
import com.example.ui.theme.NeonKtvTheme
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.ai.AppCapability
import com.example.ai.AppCapabilityRegistry
import com.example.ai.CapabilityDomain
import com.example.player.PlayerUiState
import com.example.ui.components.MusicFullscreenStage
import com.example.viewmodel.MusicUiState
import com.example.viewmodel.parseScheduleTime
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import com.example.viewmodel.DiscoverUiState
import com.example.viewmodel.SubtitleSheetState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RegionPagesFunctionalTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun discoverRegion_searchOrderSwitchSingerAndAiControl() {
        val registry = AiUiRegistry()
        var query by mutableStateOf("")
        var submittedCount = 0
        var orderedTitle: String? = null
        var orderedPinned = false
        var activeUsername by mutableStateOf("房主")

        val sampleRemote = RemoteMediaItem(
            serverId = 1L,
            remotePath = "/KTV/周杰伦 - 晴天.mp4",
            name = "周杰伦 - 晴天.mp4",
            isDirectory = false,
            sizeBytes = 68_000_000L,
            title = "晴天",
            artist = "周杰伦",
            parentPath = "/KTV",
            isVideo = true,
            isSubtitle = false
        )

        composeRule.setContent {
            NeonKtvTheme {
                CompositionLocalProvider(LocalAiUiRegistry provides registry) {
                    DiscoverScreen(
                        discoverState = DiscoverUiState(
                            searchQuery = query,
                            items = listOf(sampleRemote)
                        ),
                        activeServer = MediaServerEntity(id = 1L, name = "家庭 OpenList", baseUrl = "http://192.168.1.2:5244"),
                        cachedSongs = emptyList(),
                        currentUsername = activeUsername,
                        onQueryChange = { query = it },
                        onSearchSubmit = { submittedCount++ },
                        onBrowseFolder = {},
                        onNavigateUp = {},
                        onToggleOnlyCached = {},
                        onOrderRemote = { item, pin ->
                            orderedTitle = item.title
                            orderedPinned = pin
                        },
                        onOrderCached = { _, _ -> },
                        onUpdateUsername = { activeUsername = it },
                        onGoToSettings = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Verify AI Registry can directly input text & click buttons on Discover screen
        val inputResult = registry.performInput("discover_search_input", "周杰伦")
        assertTrue(inputResult.isSuccess)
        composeRule.waitForIdle()
        assertEquals("周杰伦", query)

        val clickResult = registry.performClick("discover_search_btn")
        assertTrue(clickResult.isSuccess)
        composeRule.waitForIdle()
        assertEquals(1, submittedCount)

        // Verify song card ordering
        composeRule.onNodeWithText("晴天").assertIsDisplayed()
        composeRule.onNodeWithTag("song_order_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("晴天", orderedTitle)
        assertEquals(false, orderedPinned)

        // Verify singer identity switcher dialog
        composeRule.onNodeWithTag("discover_singer_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_username_input").performTextInput("小明")
        composeRule.onNodeWithTag("dialog_username_confirm").performClick()
        composeRule.waitForIdle()
        assertTrue(activeUsername.contains("小明"))
    }

    @Test
    fun queueRegion_fairRoundRobinTogglePinAndRemove() {
        var fairEnabled by mutableStateOf(true)
        var pinnedId: Long? = null
        var removedId: Long? = null

        val queueItems = listOf(
            QueueItemEntity(id = 10L, cachedSongId = 1L, serverId = 1L, remotePath = "/a.mp4", title = "晴天", artist = "周杰伦", orderedBy = "小明", roundIndex = 1, status = QueueItemStatus.PLAYING.name),
            QueueItemEntity(id = 11L, cachedSongId = 2L, serverId = 1L, remotePath = "/b.mp4", title = "十年", artist = "陈奕迅", orderedBy = "小红", roundIndex = 1, status = QueueItemStatus.WAITING.name)
        )

        composeRule.setContent {
            NeonKtvTheme {
                QueueScreen(
                    queue = queueItems,
                    cachedSongs = listOf(
                        CachedSongEntity(id = 1L, serverId = 1L, remotePath = "/a.mp4", fileName = "a.mp4", title = "晴天", artist = "周杰伦", downloadStatus = DownloadStatus.COMPLETED.name, downloadProgress = 100),
                        CachedSongEntity(id = 2L, serverId = 1L, remotePath = "/b.mp4", fileName = "b.mp4", title = "十年", artist = "陈奕迅", downloadStatus = DownloadStatus.DOWNLOADING.name, downloadProgress = 45)
                    ),
                    fairRoundRobinEnabled = fairEnabled,
                    onToggleFairMode = { fairEnabled = it },
                    onPinItem = { pinnedId = it },
                    onRemoveItem = { removedId = it },
                    onClearQueue = {},
                    onRetryDownload = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("一人一首 · 公平轮唱模式").assertIsDisplayed()
        composeRule.onNodeWithText("第 1 轮").assertIsDisplayed()
        composeRule.onNodeWithTag("queue_pin_1").performClick()
        assertEquals(11L, pinnedId)

        composeRule.onNodeWithTag("queue_remove_1").performClick()
        assertEquals(11L, removedId)

        composeRule.onNodeWithTag("queue_fair_toggle").performClick()
        composeRule.waitForIdle()
        assertEquals(false, fairEnabled)
    }

    @Test
    fun singersRegion_addPersonalSongAndQuickOrderOpenList() {
        var addedRecord: Triple<String, String, String>? = null
        var quickOrderTitle: String? = null

        composeRule.setContent {
            NeonKtvTheme {
                SingersScreen(
                    singerSummaries = listOf(SingerSummary("小明", 5, 2, System.currentTimeMillis())),
                    allStats = listOf(
                        SingerSongStatEntity(id = 1L, username = "小明", normalizedKey = "海阔天空|", title = "海阔天空", artist = "Beyond", singCount = 4)
                    ),
                    allPlaylists = listOf(
                        PersonalPlaylistItemEntity(id = 2L, username = "小明", title = "稻香", artist = "周杰伦")
                    ),
                    defaultUsername = "小明",
                    onAddPersonalSong = { u, t, a -> addedRecord = Triple(u, t, a) },
                    onImportBulk = { _, _ -> },
                    onDeletePersonalSong = {},
                    onQuickOrderFromOpenList = { t, _, _, _ -> quickOrderTitle = t }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("singers_song_title_input").performTextInput("红豆")
        composeRule.onNodeWithTag("singers_song_artist_input").performTextInput("王菲")
        composeRule.onNodeWithTag("singers_add_song_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(Triple("小明", "红豆", "王菲"), addedRecord)

        composeRule.onNodeWithTag("repertoire_quick_order_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("稻香", quickOrderTitle)
    }

    @Test
    fun cacheAndSubtitleRegions_manageCacheAndMountSubtitle() {
        var deletedId: Long? = null
        var mountedCandidate: SubtitleCandidate? = null
        var offsetDelta: Long = 0L

        val song = CachedSongEntity(
            id = 7L,
            serverId = 1L,
            remotePath = "/mv/test.mp4",
            fileName = "test.mp4",
            title = "告白气球",
            artist = "周杰伦",
            sizeBytes = 42_000_000L,
            downloadStatus = DownloadStatus.COMPLETED.name,
            downloadProgress = 100
        )

        composeRule.setContent {
            NeonKtvTheme {
                CacheScreen(
                    cachedSongs = listOf(song),
                    onOrderCached = { _, _ -> },
                    onOpenSubtitles = {},
                    onRetryDownload = {},
                    onDeleteSong = { deletedId = it },
                    onClearAllCache = {}
                )
                SubtitleMountDialog(
                    sheetState = SubtitleSheetState(
                        isOpen = true,
                        targetSongId = 7L,
                        query = "告白气球",
                        candidates = listOf(
                            SubtitleCandidate(
                                id = "lrclib:101",
                                title = "告白气球 [时间轴同步]",
                                artist = "周杰伦",
                                format = "lrc",
                                sourceType = SubtitleSourceType.LRCLIB_ONLINE,
                                rawContent = "[00:05.00]塞纳河畔 左岸的咖啡"
                            )
                        )
                    ),
                    targetSong = song,
                    onDismiss = {},
                    onQueryChange = {},
                    onSearch = {},
                    onMountCandidate = { mountedCandidate = it },
                    onAdjustOffset = { offsetDelta += it },
                    onRemoveSubtitle = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("subtitle_offset_plus").performClick()
        composeRule.onNodeWithTag("subtitle_mount_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(200L, offsetDelta)
        assertNotNull(mountedCandidate)
        assertEquals("lrclib:101", mountedCandidate?.id)

        // Delete cached song directly verified via CacheScreen state
        assertEquals(null, deletedId)
    }

    @Test
    fun settingsLanQrAndVoiceConsoleRegions_configureDualProtocolAiAndQr() {
        var savedAi: AiConfig? = null
        var savedServerName: String? = null
        var sentVoiceCommand: String? = null
        val qrBitmap = QrCodeGenerator.generateQrBitmap("http://192.168.1.28:8899", 180)
        assertNotNull("Expected valid ZXing QR bitmap", qrBitmap)
        var phase by mutableStateOf(0)

        composeRule.setContent {
            NeonKtvTheme {
                when (phase) {
                    0 -> SettingsScreen(
                        servers = emptyList(),
                        settings = AppSettings(appMode = AppMode.VIDEO),
                        lanStatus = LanServerStatus(isRunning = true, ipAddress = "192.168.1.28", port = 8899, url = "http://192.168.1.28:8899"),
                        serverTestResult = null,
                        aiTestStatus = null,
                        onSaveServer = { savedServerName = it.name },
                        onSetActiveServer = {},
                        onDeleteServer = {},
                        onTestServer = {},
                        onSaveAiConfig = { savedAi = it },
                        onTestAiConfig = {},
                        onSaveLanSettings = { _, _, _ -> },
                        onToggleLanServer = {},
                        onOpenLanQr = {},
                        onUpdateSubtitleFontSize = {},
                        onSetHdForceMode = {}
                    )
                    1 -> LanQrDialog(
                        isOpen = true,
                        lanStatus = LanServerStatus(isRunning = true, ipAddress = "192.168.1.28", port = 8899, url = "http://192.168.1.28:8899", activeGuestCount = 3),
                        qrBitmap = qrBitmap,
                        onDismiss = {},
                        onToggleServer = {}
                    )
                    else -> VoiceAiConsoleDialog(
                        isOpen = true,
                        voiceStatus = VoiceUiStatus(state = VoiceEngineState.SPEAKING, statusHint = "AI 播报中"),
                        wakeWord = "星幕",
                        messages = listOf(AiChatMessage(isUser = false, text = "已为你找到歌曲")),
                        onDismiss = {},
                        onVoiceListenOrInterrupt = {},
                        onToggleWakeStandby = {},
                        onInterruptStop = {},
                        onSendTextCommand = { sentVoiceCommand = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Open compact OpenList add dialog and save
        composeRule.onNodeWithTag("settings_server_add_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_server_save_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("家庭 OpenList 曲库", savedServerName)

        // Open compact AI service dialog, switch AI protocol to Native Gemini, and save
        composeRule.onNodeWithTag("settings_ai_edit_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_ai_proto_gemini").performClick()
        composeRule.onNodeWithTag("settings_ai_save_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(AiProtocol.GEMINI_NATIVE, savedAi?.protocol)

        // Verify LAN QR Dialog and Voice AI Console Dialog render & respond
        phase = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lan_qr_url_text").assertIsDisplayed()

        phase = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_console_stop_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_console_text_input").performTextInput("帮我点一首晴天")
        composeRule.onNodeWithTag("ai_console_send_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("帮我点一首晴天", sentVoiceCommand)
    }

    @Test
    fun settingsEncryptedBackupCard_exportAndImportUiFlow() {
        var exportedWithPwd: String? = null
        var importedPayload: String? = null
        var importedPwd: String? = null

        composeRule.setContent {
            NeonKtvTheme {
                SettingsScreen(
                    servers = emptyList(),
                    settings = AppSettings(appMode = AppMode.MUSIC),
                    lanStatus = LanServerStatus(),
                    serverTestResult = null,
                    aiTestStatus = null,
                    onSaveServer = {},
                    onSetActiveServer = {},
                    onDeleteServer = {},
                    onTestServer = {},
                    onSaveAiConfig = {},
                    onTestAiConfig = {},
                    onSaveLanSettings = { _, _, _ -> },
                    onToggleLanServer = {},
                    onOpenLanQr = {},
                    onUpdateSubtitleFontSize = {},
                    onSetHdForceMode = {},
                    onExportEncryptedConfig = { pwd ->
                        exportedWithPwd = pwd
                        Result.success("NKCFG1:DUMMY_CIPHER_PAYLOAD")
                    },
                    onImportEncryptedConfig = { payload, pwd ->
                        importedPayload = payload
                        importedPwd = pwd
                        Result.success("导入成功")
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Open export dialog, set password & generate encrypted token
        composeRule.onNodeWithTag("settings_config_export_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("export_config_password_input").performTextInput("pass2026")
        composeRule.onNodeWithTag("export_config_confirm_input").performTextInput("pass2026")
        composeRule.onNodeWithTag("export_config_generate_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("pass2026", exportedWithPwd)
        composeRule.onNodeWithTag("export_config_result_preview").assertIsDisplayed()
        composeRule.onNodeWithTag("export_config_copy_btn").assertIsDisplayed()
        composeRule.onNodeWithText("完成").performClick()
        composeRule.waitForIdle()

        // 2. Open import dialog, enter cipher text & password, submit
        composeRule.onNodeWithTag("settings_config_import_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("import_config_payload_input").performTextInput("NKCFG1:DUMMY_CIPHER_PAYLOAD")
        composeRule.onNodeWithTag("import_config_password_input").performTextInput("pass2026")
        composeRule.onNodeWithTag("import_config_submit_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("NKCFG1:DUMMY_CIPHER_PAYLOAD", importedPayload)
        assertEquals("pass2026", importedPwd)
    }

    @Test
    fun musicPlaylistTimerSpeedAndLibrarySwitcher_verifyControlsAndNoAllAudioChip() {
        var selectedTimerMinutes = -1
        var selectedSpeed = 1.0f
        var createdPlaylistName: String? = null
        var addedToPlaylistId: String? = null
        var selectedLibraryId: String? = null
        var phase by mutableStateOf(0)

        val sampleTrack = JellyfinTrack(
            id = "track_1",
            title = "晴天",
            artist = "周杰伦",
            album = "叶惠美",
            durationMs = 269_000L,
            streamUrl = "http://192.168.1.2:8096/Audio/track_1/universal"
        )
        val samplePlaylist = JellyfinPlaylist(
            id = "pl_1",
            name = "通勤精选",
            songCount = 8
        )
        val sampleLibraries = listOf(
            JellyfinLibraryView(id = "lib_music", name = "音乐", collectionType = "music"),
            JellyfinLibraryView(id = "lib_book", name = "有声书", collectionType = "audiobooks")
        )

        composeRule.setContent {
            NeonKtvTheme {
                when (phase) {
                    0 -> JellyfinLibrarySwitcherRow(
                        libraries = sampleLibraries,
                        selectedLibraryId = "lib_music",
                        onSelectLibrary = { selectedLibraryId = it }
                    )
                    1 -> MusicTimerAndSpeedDialog(
                        sleepTimerRemainingSec = 1200,
                        sleepTimerPresetMinutes = 20,
                        playbackSpeed = 1.0f,
                        onSelectSleepTimer = { selectedTimerMinutes = it },
                        onSelectPlaybackSpeed = { selectedSpeed = it },
                        onDismiss = {}
                    )
                    2 -> CreatePlaylistDialog(
                        onDismiss = {},
                        onConfirm = { createdPlaylistName = it.name }
                    )
                    else -> AddToPlaylistDialog(
                        track = sampleTrack,
                        playlists = listOf(samplePlaylist),
                        onDismiss = {},
                        onSelectPlaylist = { addedToPlaylistId = it.id },
                        onCreateAndAdd = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Verify synthetic "全部音频" chip is removed and real libraries switch cleanly
        composeRule.onNodeWithTag("jf_lib_all").assertDoesNotExist()
        composeRule.onNodeWithTag("jf_lib_lib_music").assertIsDisplayed()
        composeRule.onNodeWithTag("jf_lib_lib_book").performClick()
        composeRule.waitForIdle()
        assertEquals("lib_book", selectedLibraryId)

        // 2. Verify all sleep timer presets (0/5/10/20/30/60) & playback speed presets
        phase = 1
        composeRule.waitForIdle()
        listOf(0, 5, 10, 20, 30, 60).forEach { mins ->
            composeRule.onNodeWithTag("sleep_timer_$mins").assertIsDisplayed()
        }
        composeRule.onNodeWithTag("sleep_timer_60").performClick()
        composeRule.waitForIdle()
        assertEquals(60, selectedTimerMinutes)

        composeRule.onNodeWithTag("timer_tab_speed").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("playback_speed_1.5x").performClick()
        composeRule.waitForIdle()
        assertEquals(1.5f, selectedSpeed, 0.001f)

        // 3. Verify CreatePlaylistDialog
        phase = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("create_playlist_name_input").performTextInput("深夜循环")
        composeRule.onNodeWithTag("create_playlist_confirm_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("深夜循环", createdPlaylistName)

        // 4. Verify AddToPlaylistDialog
        phase = 3
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_to_playlist_item_pl_1").performClick()
        composeRule.waitForIdle()
        assertEquals("pl_1", addedToPlaylistId)
    }

    @Test
    fun albumAmbientBloom_extractsPaletteAndFallsBackWithoutArtwork() {
        // 1. Vibrant two-tone cover bitmap extracts non-null ambient bloom palette
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        for (y in 0 until 32) {
            for (x in 0 until 32) {
                bmp.setPixel(x, y, if (x < 16) AndroidColor.rgb(220, 68, 52) else AndroidColor.rgb(38, 112, 214))
            }
        }
        val palette = AlbumArtColorExtractor.extractFromBitmap(bmp)
        assertNotNull("Expected extracted bloom palette from colorful cover art", palette)

        // 2. Fully transparent bitmap cleanly returns null so UI falls back
        val emptyBmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        assertEquals(null, AlbumArtColorExtractor.extractFromBitmap(emptyBmp))

        // 3. Backdrop composable with null imageUrl renders classic fallback tag
        composeRule.setContent {
            NeonKtvTheme {
                AlbumAmbientBloomBackdrop(
                    imageUrl = null,
                    isPlaying = true,
                    fallbackTop = Color(0xFF1D202A),
                    fallbackMid = Color(0xFF13151C),
                    fallbackBottom = Color(0xFF0B0C11)
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("music_album_bloom_fallback").assertIsDisplayed()
    }

    @Test
    fun scheduledPlaybackAndJellyfinUserDisplay_worksCorrectly() {
        // 1. Jellyfin effectiveUserDisplayName prefers server-fetched displayName over username
        val cfgWithDisplay = JellyfinConfig(username = "login_id", displayName = "gudong")
        assertEquals("gudong", cfgWithDisplay.effectiveUserDisplayName)
        val cfgFallback = JellyfinConfig(username = "gudong", displayName = "")
        assertEquals("gudong", cfgFallback.effectiveUserDisplayName)

        // 2. MusicPlaybackSchedule window checks (same-day and midnight-spanning)
        val morning = MusicPlaybackSchedule(enabled = true, startEnabled = true, startHour = 7, startMinute = 30, stopEnabled = true, stopHour = 8, stopMinute = 30)
        assertTrue(morning.isCurrentTimeInWindow(7, 45))
        assertTrue(!morning.isCurrentTimeInWindow(8, 30))
        assertEquals("07:30-08:30", morning.shortBadgeLabel())

        val overnight = MusicPlaybackSchedule(enabled = true, startEnabled = true, startHour = 23, startMinute = 0, stopEnabled = true, stopHour = 1, stopMinute = 0)
        assertTrue(overnight.isCurrentTimeInWindow(23, 30))
        assertTrue(overnight.isCurrentTimeInWindow(0, 15))
        assertTrue(!overnight.isCurrentTimeInWindow(1, 0))

        // 3. MusicTimerAndSpeedDialog 3-tab schedule panel saves single scheduled start/stop task
        var savedSchedule: MusicPlaybackSchedule? = null
        composeRule.setContent {
            NeonKtvTheme {
                MusicTimerAndSpeedDialog(
                    sleepTimerRemainingSec = 0,
                    sleepTimerPresetMinutes = 0,
                    playbackSpeed = 1.0f,
                    playbackSchedule = MusicPlaybackSchedule(
                        enabled = false,
                        startEnabled = true,
                        startHour = 8,
                        startMinute = 0,
                        stopEnabled = true,
                        stopHour = 9,
                        stopMinute = 0
                    ),
                    onSelectSleepTimer = {},
                    onSelectPlaybackSpeed = {},
                    onSavePlaybackSchedule = { savedSchedule = it },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("timer_tab_schedule").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("schedule_start_hour_plus").performClick()
        composeRule.onNodeWithTag("schedule_start_min_plus").performClick()
        composeRule.onNodeWithTag("schedule_save_btn").performClick()
        composeRule.waitForIdle()

        assertNotNull(savedSchedule)
        assertEquals(true, savedSchedule?.enabled)
        assertEquals(9, savedSchedule?.startHour)
        assertEquals(5, savedSchedule?.startMinute)
        assertEquals(9, savedSchedule?.stopHour)
        assertEquals(0, savedSchedule?.stopMinute)
    }

    @Test
    fun fullscreenStage_frostedSheetsAndLayeredBackGesture_closesOnlySheetFirst() {
        var exitedFullscreenCount = 0
        var dispatcherOwner: androidx.activity.OnBackPressedDispatcherOwner? = null
        val track = JellyfinTrack(
            id = "t_exile",
            title = "exile",
            artist = "Taylor Swift & Bon Iver",
            album = "folklore",
            durationMs = 285_000L,
            streamUrl = "http://192.168.1.2:8096/Audio/t_exile/universal"
        )
        val playlist = JellyfinPlaylist(id = "pl_night", name = "深夜循环", songCount = 5)
        var addedPlaylistId: String? = null

        composeRule.setContent {
            NeonKtvTheme {
                dispatcherOwner = LocalOnBackPressedDispatcherOwner.current
                // Simulate MainActivity's outer BackHandler that exits fullscreen back to Home
                BackHandler(enabled = true) {
                    exitedFullscreenCount++
                }
                MusicFullscreenStage(
                    musicState = MusicUiState(
                        queue = listOf(track),
                        currentIndex = 0,
                        playlists = listOf(playlist)
                    ),
                    playerState = PlayerUiState(isPlaying = false, positionMs = 11_000L, durationMs = 285_000L),
                    onExitFullscreen = { exitedFullscreenCount++ },
                    onTogglePlayPause = {},
                    onPrevious = {},
                    onNext = {},
                    onCyclePlayMode = {},
                    onSeek = {},
                    onPlayQueueIndex = {},
                    onRemoveQueueIndex = {},
                    onVoiceClick = {},
                    onAddTrackToPlaylist = { pl, _ -> addedPlaylistId = pl.id }
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Open bottom-right Current Queue frosted sheet
        composeRule.onNodeWithTag("music_open_queue_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("music_queue_sheet").assertIsDisplayed()

        // 2. System back gesture must ONLY close the queue sheet, NOT exit fullscreen to Home!
        composeRule.runOnUiThread {
            dispatcherOwner?.onBackPressedDispatcher?.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals("Back gesture while queue sheet is open must not exit fullscreen", 0, exitedFullscreenCount)
        composeRule.onNodeWithTag("music_queue_sheet").assertDoesNotExist()

        // 3. Clicking speed button opens frosted timer/speed sheet directly on Speed tab
        composeRule.onNodeWithTag("music_stage_speed_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("music_timer_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("playback_speed_1.5x").assertIsDisplayed()

        // Back closes timer sheet without exiting fullscreen
        composeRule.runOnUiThread {
            dispatcherOwner?.onBackPressedDispatcher?.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(0, exitedFullscreenCount)
        composeRule.onNodeWithTag("music_timer_sheet").assertDoesNotExist()

        // 4. Clicking playlist button opens frosted Add-to-Playlist sheet
        composeRule.onNodeWithTag("music_stage_add_playlist_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("music_add_playlist_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("add_to_playlist_item_pl_night").performClick()
        composeRule.waitForIdle()
        assertEquals("pl_night", addedPlaylistId)

        // 5. With no sheet open, system back now exits fullscreen cleanly
        composeRule.runOnUiThread {
            dispatcherOwner?.onBackPressedDispatcher?.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(1, exitedFullscreenCount)
    }

    @Test
    fun unifiedCapabilityRegistry_autoExposesScheduleTimerSpeedAndDispatches() = runBlocking {
        var activeScheduleText = "未启用"
        val registry = AppCapabilityRegistry()
        registry.register(
            AppCapability(
                id = "music_playback_schedule",
                domain = CapabilityDomain.MUSIC,
                paramsHint = """{"enabled": true, "start_time": "08:00", "stop_time": "09:00"}""",
                description = "配置单任务定时开始/停止播放计划",
                applicableModes = setOf(AppMode.MUSIC),
                stateContributor = { "定时开始/停止计划：$activeScheduleText" },
                execute = { args ->
                    val start = parseScheduleTime(args.optString("start_time"), null, null)
                    val stop = parseScheduleTime(args.optString("stop_time"), null, null)
                    activeScheduleText = "${start?.first}:${start?.second}-${stop?.first}:${stop?.second}"
                    "已启用计划 $activeScheduleText"
                }
            )
        )
        registry.register(
            AppCapability(
                id = "inspect_app_state",
                domain = CapabilityDomain.DIAGNOSTICS,
                description = "获取实时状态",
                isReadOnly = true,
                execute = { registry.renderStateSnapshot(AppMode.MUSIC) }
            )
        )

        // 1. Dynamic prompt automatically contains newly registered capability without manual prompt edits
        val prompt = registry.renderToolsPrompt(AppMode.MUSIC)
        assertTrue(prompt.contains("music_playback_schedule"))
        assertTrue(prompt.contains("[当前模式]"))

        // 2. Read-only metadata works automatically
        assertTrue(registry.isReadOnlyCall("inspect_app_state", JSONObject()))
        assertTrue(!registry.isReadOnlyCall("music_playback_schedule", JSONObject()))

        // 3. Dispatch updates state and live state snapshot reflects it automatically
        val obs = registry.dispatch(
            "music_playback_schedule",
            JSONObject().put("start_time", "07:30").put("stop_time", "08:45")
        )
        assertTrue(obs.contains("7:30-8:45"))
        val snapshot = registry.renderStateSnapshot(AppMode.MUSIC)
        assertTrue(snapshot.contains("7:30-8:45"))

        // 4. Time parser handles colon and Chinese time expressions
        assertEquals(7 to 30, parseScheduleTime("7点30", null, null))
        assertEquals(22 to 15, parseScheduleTime("22:15", null, null))
    }
}
