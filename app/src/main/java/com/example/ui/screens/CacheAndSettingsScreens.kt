package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiNodeType
import com.example.ai.aiControllable
import com.example.data.local.CachedSongEntity
import com.example.data.local.MediaServerEntity
import com.example.data.model.AiConfig
import com.example.data.model.AiProtocol
import com.example.data.model.AppMode
import com.example.data.model.AppSettings
import com.example.data.model.ChartBridgeConfig
import com.example.data.model.ChartHubUiState
import com.example.data.model.DownloadStatus
import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinTrack
import com.example.data.model.LanServerStatus
import com.example.data.model.LibraryIndexStatus
import com.example.data.model.MediaFileParser
import com.example.data.model.MusicCacheUiState
import com.example.data.model.ProtocolMode
import com.example.data.model.VideoSubMode
import com.example.data.network.ServerConnectionResult
import com.example.data.network.UpdateCheckUiState
import com.example.ui.components.ChartBridgeConfigDialog
import com.example.ui.components.MusicCacheSettingsCard
import com.example.viewmodel.formatVideoSpeedLabel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonMagentaSoft
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SpotlightGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CacheScreen(
    cachedSongs: List<CachedSongEntity>,
    onOrderCached: (CachedSongEntity, Boolean) -> Unit,
    onOpenSubtitles: (Long) -> Unit,
    onRetryDownload: (Long) -> Unit,
    onDeleteSong: (Long) -> Unit,
    onClearAllCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalBytes = remember(cachedSongs) {
        cachedSongs.filter { it.downloadStatus == DownloadStatus.COMPLETED.name }.sumOf { it.sizeBytes }
    }
    val completedCount = remember(cachedSongs) {
        cachedSongs.count { it.downloadStatus == DownloadStatus.COMPLETED.name }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("cache_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianSurface)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.DownloadDone, contentDescription = null, tint = EmeraldReady, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("已完整缓存 $completedCount 个视频 / MV", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text("已占用本地空间：${MediaFileParser.formatFileSize(totalBytes)} · 优先本地秒播防卡顿", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            if (cachedSongs.isNotEmpty()) {
                OutlinedButton(
                    onClick = onClearAllCache,
                    modifier = Modifier
                        .testTag("cache_clear_all_btn")
                        .aiControllable("cache_clear_all_btn", "清空全部本地缓存", AiNodeType.BUTTON, "CACHE", onClick = onClearAllCache)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = ErrorCrimson, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("清空", color = ErrorCrimson)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (cachedSongs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ObsidianSurface)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
                    .padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("本地缓存目录为空，在视频库手动缓存或在 K 歌模式点歌后将保存在这里", color = TextSecondary)
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 84.dp)
            ) {
                items(cachedSongs, key = { it.id }) { song ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(ObsidianSurface)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(song.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "${song.artist} · ${MediaFileParser.formatFileSize(song.sizeBytes)} · ${
                                        if (!song.localSubtitlePath.isNullOrBlank()) "已挂载字幕(${song.subtitleFormat ?: "lrc"})" else "未挂载字幕"
                                    }",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (song.downloadStatus == DownloadStatus.FAILED.name) {
                                IconButton(onClick = { onRetryDownload(song.id) }) {
                                    Icon(Icons.Default.Refresh, contentDescription = "重试下载", tint = ElectricCyan)
                                }
                            } else {
                                IconButton(onClick = { onOrderCached(song, true) }, modifier = Modifier.testTag("cache_play_btn")) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "立即播放", tint = NeonMagenta)
                                }
                            }
                            IconButton(onClick = { onOpenSubtitles(song.id) }, modifier = Modifier.testTag("cache_sub_btn")) {
                                Icon(
                                    Icons.Default.Subtitles,
                                    contentDescription = "管理字幕",
                                    tint = if (!song.localSubtitlePath.isNullOrBlank()) EmeraldReady else TextSecondary
                                )
                            }
                            IconButton(onClick = { onDeleteSong(song.id) }, modifier = Modifier.testTag("cache_delete_btn")) {
                                Icon(Icons.Default.Delete, contentDescription = "删除缓存", tint = ErrorCrimson)
                            }
                        }

                        if (song.downloadStatus == DownloadStatus.DOWNLOADING.name) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { song.downloadProgress.coerceIn(0, 100) / 100f },
                                modifier = Modifier.fillMaxWidth().height(4.dp),
                                color = ElectricCyan
                            )
                        } else if (!song.errorMessage.isNullOrBlank()) {
                            Text(song.errorMessage, style = MaterialTheme.typography.labelSmall, color = ErrorCrimson)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    servers: List<MediaServerEntity>,
    settings: AppSettings,
    lanStatus: LanServerStatus,
    indexStatus: LibraryIndexStatus = LibraryIndexStatus(),
    serverTestResult: ServerConnectionResult?,
    serverTestState: com.example.data.model.ServiceTestState = com.example.data.model.ServiceTestState.IDLE,
    jellyfinTestStatus: String? = null,
    jellyfinTestState: com.example.data.model.ServiceTestState = com.example.data.model.ServiceTestState.IDLE,
    isTestingJellyfin: Boolean = false,
    aiTestStatus: String?,
    aiTestState: com.example.data.model.ServiceTestState = com.example.data.model.ServiceTestState.IDLE,
    onSaveServer: (MediaServerEntity) -> Unit,
    onTestAndSaveServer: ((MediaServerEntity) -> Unit)? = null,
    onSetActiveServer: (Long) -> Unit,
    onDeleteServer: (Long) -> Unit,
    onTestServer: (MediaServerEntity) -> Unit,
    onClearServerTest: () -> Unit = {},
    onRebuildKtvIndex: () -> Unit = {},
    onTestAndSaveJellyfin: (JellyfinConfig) -> Unit = {},
    onClearJellyfinTest: () -> Unit = {},
    chartHubState: ChartHubUiState = ChartHubUiState(),
    onTestAndSaveChartBridge: (ChartBridgeConfig) -> Unit = {},
    onClearChartBridge: () -> Unit = {},
    onClearChartBridgeTest: () -> Unit = {},
    onSaveAiConfig: (AiConfig) -> Unit,
    onTestAndSaveAiConfig: ((AiConfig) -> Unit)? = null,
    onTestAiConfig: (AiConfig) -> Unit,
    onClearAiTest: () -> Unit = {},
    onSaveLanSettings: (Int, String, Boolean) -> Unit,
    onToggleLanServer: (Boolean) -> Unit,
    onOpenLanQr: () -> Unit,
    onUpdateSubtitleFontSize: (Float) -> Unit,
    onSetHdForceMode: (Boolean) -> Unit,
    onUpdateUiScale: (Float) -> Unit = {},
    onSelectAppearance: (com.example.ui.theme.ThemeAppearanceMode) -> Unit = {},
    onSelectStylePack: (String) -> Unit = {},
    onImportStylePackJson: (String) -> Boolean = { false },
    onDeleteCustomStylePack: (String) -> Unit = {},
    onUpdateStyleVisualTuning: (com.example.ui.theme.StyleVisualTuning) -> Unit = {},
    onResetStyleVisualTuning: () -> Unit = {},
    onRequestAiStyleDesign: ((String) -> Unit)? = null,
    onSwitchAppMode: (AppMode) -> Unit = {},
    onSwitchVideoSubMode: (VideoSubMode) -> Unit = {},
    onSetVideoDefaultSpeed: (Float) -> Unit = {},
    onSetVideoAutoResume: (Boolean) -> Unit = {},
    onExportEncryptedConfig: suspend (String) -> Result<String> = { Result.failure(IllegalStateException("未绑定导出服务")) },
    onImportEncryptedConfig: suspend (String, String) -> Result<String> = { _, _ -> Result.failure(IllegalStateException("未绑定导入服务")) },
    updateCheckState: UpdateCheckUiState = UpdateCheckUiState.Idle,
    onSaveGithubReleaseRepo: (String) -> Unit = {},
    onCheckForUpdates: (String) -> Unit = {},
    onSetDynamicIslandEnabled: (Boolean) -> Unit = {},
    onSetStatusBarLyricEnabled: (Boolean) -> Unit = {},
    canPostPromotedLiveUpdates: Boolean = false,
    musicCacheState: MusicCacheUiState = MusicCacheUiState(),
    onRefreshAudioCacheStats: () -> Unit = {},
    onUpdateAudioCacheMaxMb: (Int) -> Unit = {},
    onPlayCachedTrack: (JellyfinTrack) -> Unit = {},
    onRemoveCachedTrack: (String) -> Unit = {},
    onClearAllMusicCache: () -> Unit = {},
    onShowNotice: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        onRefreshAudioCacheStats()
    }
    val romInfo = remember { com.example.player.DynamicIslandBridge.detectRomInfo() }
    // Modal dialog visibility state for OpenList, Jellyfin, ChartBridge, and AI configs
    var showOpenListDialog by remember { mutableStateOf(false) }
    var editingOpenListServer by remember { mutableStateOf<MediaServerEntity?>(null) }
    var showJellyfinDialog by remember { mutableStateOf(false) }
    var showChartBridgeDialog by remember { mutableStateOf(false) }
    var showAiDialog by remember { mutableStateOf(false) }

    // LAN form state
    var lanPortText by remember(settings.lanServerPort) { mutableStateOf(settings.lanServerPort.toString()) }
    var lanPasscode by remember(settings.lanRoomPasscode) { mutableStateOf(settings.lanRoomPasscode) }
    var lanAutoStart by remember(settings.lanAutoStart) { mutableStateOf(settings.lanAutoStart) }

    val isMusicMode = settings.appMode == AppMode.MUSIC

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("settings_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Section -1: Prominent Application Mode Switcher (Music vs Video with Cinema/KTV)
        AppModeSwitchCard(
            currentMode = settings.appMode,
            videoSubMode = settings.videoSubMode,
            onSwitchAppMode = onSwitchAppMode
        )

        // Section -0.5 (Video Mode): Default Video Sub-Mode, Speed & Auto-Resume Preferences
        if (!isMusicMode) {
            SettingsCard(
                title = "视频观影与 K 歌偏好",
                icon = Icons.Default.Speed,
                accent = ElectricCyan
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("自动断点续播记忆", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("跨 Jellyfin / OpenList / 本地视频自动记住观看进度", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Switch(
                        checked = settings.videoAutoResume,
                        onCheckedChange = onSetVideoAutoResume,
                        modifier = Modifier.testTag("settings_video_auto_resume_toggle")
                    )
                }
                HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 10.dp))
                Text("当前视频子模式", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    VideoSubMode.entries.forEach { sub ->
                        FilterChip(
                            selected = settings.videoSubMode == sub,
                            onClick = { onSwitchVideoSubMode(sub) },
                            label = { Text(if (sub == VideoSubMode.CINEMA) "观影（默认流式秒播）" else "K歌（离线缓存防卡顿）") }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("默认观影倍速：${formatVideoSpeedLabel(settings.videoDefaultSpeed)}", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                        FilterChip(
                            selected = kotlin.math.abs(settings.videoDefaultSpeed - spd) < 0.04f,
                            onClick = { onSetVideoDefaultSpeed(spd) },
                            label = { Text(formatVideoSpeedLabel(spd)) }
                        )
                    }
                }
            }
        }

        // Section 0: Appearance (Daylight / Night / System) & Extensible Style Packs
        AppearanceAndStylePacksCard(
            settings = settings,
            onSelectAppearance = onSelectAppearance,
            onSelectStylePack = onSelectStylePack,
            onImportStylePackJson = onImportStylePackJson,
            onDeleteCustomStylePack = onDeleteCustomStylePack,
            onUpdateStyleVisualTuning = onUpdateStyleVisualTuning,
            onResetStyleVisualTuning = onResetStyleVisualTuning,
            onRequestAiStyleDesign = onRequestAiStyleDesign,
            onShowNotice = onShowNotice
        )

        // Section 1 (KTV Mode ONLY): OpenList / WebDAV Server Config (Compact List + Add/Edit Dialog)
        if (!isMusicMode) {
            SettingsCard(
                title = "OpenList / WebDAV 媒体源",
                icon = Icons.Default.Cloud,
                accent = ElectricCyan,
                trailingAction = {
                    TextButton(
                        onClick = {
                            editingOpenListServer = null
                            showOpenListDialog = true
                        },
                        modifier = Modifier.testTag("settings_server_add_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("添加")
                    }
                }
            ) {
                if (servers.isEmpty()) {
                    CompactEmptyServiceRow(
                        text = "尚未配置曲库源，点击右上角「添加」配置 OpenList / WebDAV",
                        onClick = {
                            editingOpenListServer = null
                            showOpenListDialog = true
                        }
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        servers.forEach { server ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ObsidianSurfaceElevated)
                                    .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                                    .clickable {
                                        editingOpenListServer = server
                                        showOpenListDialog = true
                                    }
                                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (server.isActive) EmeraldReady else TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = server.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (server.isActive) {
                                            CompactStatusTag(text = "当前启用", color = EmeraldReady)
                                        }
                                    }
                                    Text(
                                        text = "${server.baseUrl} · ${if (server.protocolMode == ProtocolMode.WEBDAV_ONLY.name) "WebDAV" else "OpenList"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!server.isActive) {
                                    TextButton(onClick = { onSetActiveServer(server.id) }) { Text("启用") }
                                }
                                IconButton(
                                    onClick = {
                                        editingOpenListServer = server
                                        showOpenListDialog = true
                                    },
                                    modifier = Modifier.testTag("settings_server_edit_${server.id}")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "编辑媒体源", tint = ElectricCyan, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteServer(server.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "删除媒体源", tint = ErrorCrimson, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (indexStatus.isIndexing) "正在静默扫描曲库索引..." else "本地搜索索引：已收录 ${indexStatus.indexedCount} 首",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                            if (!indexStatus.message.isNullOrBlank()) {
                                Text(
                                    text = indexStatus.message,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(
                            onClick = onRebuildKtvIndex,
                            modifier = Modifier.testTag("settings_rebuild_index_btn")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("刷新索引")
                        }
                    }
                }
            }
        } // end KTV-only OpenList/WebDAV section

        // Section 1.5 (Shared by Music & Video Modes): Jellyfin Media Server Config (Music, Audiobooks, Movies & Shows)
        run {
            val jfCfg = settings.jellyfinConfig
            SettingsCard(
                title = "Jellyfin 媒体服务（音乐 / 影视）",
                icon = Icons.Default.Album,
                accent = NeonMagenta,
                trailingAction = {
                    TextButton(
                        onClick = { showJellyfinDialog = true },
                        modifier = Modifier.testTag("settings_jellyfin_edit_btn")
                    ) {
                        Icon(
                            if (jfCfg.isConfigured) Icons.Default.Edit else Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(if (jfCfg.isConfigured) "编辑" else "添加")
                    }
                }
            ) {
                if (jfCfg.isConfigured) {
                    val effectiveJfState = when {
                        isTestingJellyfin -> com.example.data.model.ServiceTestState.TESTING
                        jellyfinTestState != com.example.data.model.ServiceTestState.IDLE -> jellyfinTestState
                        else -> com.example.data.model.ServiceTestState.classifyMessage(jellyfinTestStatus)
                    }
                    val hasErr = effectiveJfState == com.example.data.model.ServiceTestState.ERROR
                    val isTestingNow = effectiveJfState == com.example.data.model.ServiceTestState.TESTING
                    val isConnected = effectiveJfState == com.example.data.model.ServiceTestState.SUCCESS
                    val statusTint = when {
                        hasErr -> ErrorCrimson
                        isTestingNow -> ElectricCyan
                        else -> EmeraldReady
                    }
                    val statusBadge = when {
                        hasErr -> "连接异常"
                        isTestingNow -> "连接中"
                        isConnected -> "已连接"
                        else -> "已配置"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianSurfaceElevated)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                            .clickable { showJellyfinDialog = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = statusTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = jfCfg.serverName.ifBlank { "Jellyfin 媒体库" },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                CompactStatusTag(
                                    text = statusBadge,
                                    color = statusTint
                                )
                            }
                            Text(
                                text = "${jfCfg.serverUrl} · ${jfCfg.effectiveUserDisplayName.ifBlank { "API Key 认证" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!jellyfinTestStatus.isNullOrBlank()) {
                                Text(
                                    text = jellyfinTestStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusTint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else {
                    CompactEmptyServiceRow(
                        text = "尚未连接 Jellyfin（支持音乐库、有声书与电影剧集续播），点击添加",
                        onClick = { showJellyfinDialog = true }
                    )
                }
            }
        } // end Jellyfin section

        // Section 1.8: Optional Music Charts Extension Service (music-bridge)
        run {
            val chartCfg = settings.chartBridgeConfig
            SettingsCard(
                title = "榜单扩展服务（可选 · music-bridge）",
                icon = Icons.Default.Leaderboard,
                accent = ElectricCyan,
                trailingAction = {
                    TextButton(
                        onClick = { showChartBridgeDialog = true },
                        modifier = Modifier.testTag("settings_chart_bridge_edit_btn")
                    ) {
                        Icon(
                            if (chartCfg.isConfigured) Icons.Default.Edit else Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(if (chartCfg.isConfigured) "编辑" else "配置")
                    }
                }
            ) {
                if (chartCfg.isConfigured) {
                    val effectiveState = when {
                        chartHubState.isTesting -> com.example.data.model.ServiceTestState.TESTING
                        chartHubState.testState != com.example.data.model.ServiceTestState.IDLE -> chartHubState.testState
                        !chartHubState.chartsError.isNullOrBlank() -> com.example.data.model.ServiceTestState.ERROR
                        chartHubState.charts.isNotEmpty() -> com.example.data.model.ServiceTestState.SUCCESS
                        else -> com.example.data.model.ServiceTestState.IDLE
                    }
                    val statusTint = when (effectiveState) {
                        com.example.data.model.ServiceTestState.ERROR -> ErrorCrimson
                        com.example.data.model.ServiceTestState.TESTING -> ElectricCyan
                        else -> EmeraldReady
                    }
                    val statusBadge = when (effectiveState) {
                        com.example.data.model.ServiceTestState.ERROR -> "连接异常"
                        com.example.data.model.ServiceTestState.TESTING -> "连接中"
                        com.example.data.model.ServiceTestState.SUCCESS -> "已连接"
                        com.example.data.model.ServiceTestState.IDLE -> "已配置"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianSurfaceElevated)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                            .clickable { showChartBridgeDialog = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = statusTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = chartCfg.serviceName.ifBlank { "热门榜单服务" },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                CompactStatusTag(text = statusBadge, color = statusTint)
                            }
                            Text(
                                text = "${chartCfg.baseUrl} · ${if (chartCfg.token.isNotBlank()) "Bearer Token 鉴权" else "无鉴权"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val detailLine = chartHubState.testStatus
                                ?: chartHubState.chartsError
                                ?: if (chartHubState.charts.isNotEmpty()) "已拉取 ${chartHubState.charts.size} 个精选榜单" else null
                            if (!detailLine.isNullOrBlank()) {
                                Text(
                                    text = detailLine,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusTint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else {
                    CompactEmptyServiceRow(
                        text = "未配置（完全隐藏）。接入自建 music-bridge 后可在音乐首页浏览精选榜单、试听与一键补全入库",
                        onClick = { showChartBridgeDialog = true }
                    )
                }
            }
        } // end ChartBridge section

        // Section 1.8: Local Stream-and-Cache Audio & Metadata Storage Management
        MusicCacheSettingsCard(
            musicCacheState = musicCacheState,
            configuredMaxMb = settings.audioCacheMaxMb,
            onRefreshStats = onRefreshAudioCacheStats,
            onUpdateMaxMb = onUpdateAudioCacheMaxMb,
            onPlayCachedTrack = onPlayCachedTrack,
            onRemoveCachedTrack = onRemoveCachedTrack,
            onClearAllCache = onClearAllMusicCache
        )

        // Section 2: Custom Dual-Protocol AI Service (Compact Summary + Edit Dialog)
        run {
            val aiCfg = settings.aiConfig
            val isLocalAi = aiCfg.baseUrl.contains("127.0.0.1") || aiCfg.baseUrl.contains("localhost") || aiCfg.baseUrl.contains(":11434")
            val isAiConfigured = aiCfg.baseUrl.isNotBlank() && aiCfg.model.isNotBlank() && (aiCfg.apiKey.isNotBlank() || isLocalAi)
            val protoLabel = if (aiCfg.protocol == AiProtocol.GEMINI_NATIVE) "原生 Gemini" else "OpenAI 兼容"
            SettingsCard(
                title = "自定义 AI 语音服务",
                icon = Icons.Default.SmartToy,
                accent = NeonMagenta,
                trailingAction = {
                    TextButton(
                        onClick = { showAiDialog = true },
                        modifier = Modifier.testTag("settings_ai_edit_btn")
                    ) {
                        Icon(
                            if (isAiConfigured) Icons.Default.Edit else Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(if (isAiConfigured) "编辑" else "配置")
                    }
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianSurfaceElevated)
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                        .clickable { showAiDialog = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (isAiConfigured) EmeraldReady else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = aiCfg.model.ifBlank { "未配置模型" },
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            CompactStatusTag(text = protoLabel, color = NeonMagenta)
                            CompactStatusTag(
                                text = when {
                                    aiCfg.apiKey.isNotBlank() -> "已填 Key"
                                    isLocalAi -> "本地免 Key"
                                    else -> "未填 Key"
                                },
                                color = if (isAiConfigured) EmeraldReady else TextSecondary
                            )
                        }
                        Text(
                            text = aiCfg.baseUrl.ifBlank { "点击配置 API 端点与模型" },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "唤醒词「${aiCfg.wakeWord}」· 播报${if (aiCfg.ttsEnabled) "开" else "关"} · 快通道${if (aiCfg.localFastPathEnabled) "开" else "关"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!aiTestStatus.isNullOrBlank()) {
                            val effectiveAiState = if (aiTestState != com.example.data.model.ServiceTestState.IDLE) {
                                aiTestState
                            } else {
                                com.example.data.model.ServiceTestState.classifyMessage(aiTestStatus)
                            }
                            val aiStatusColor = when (effectiveAiState) {
                                com.example.data.model.ServiceTestState.SUCCESS -> EmeraldReady
                                com.example.data.model.ServiceTestState.TESTING -> ElectricCyan
                                com.example.data.model.ServiceTestState.ERROR -> ErrorCrimson
                                com.example.data.model.ServiceTestState.IDLE -> ElectricCyan
                            }
                            Text(
                                text = aiTestStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = aiStatusColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Section 2.5: Encrypted Full Configuration Export / Import (Available in both Music & KTV modes)
        EncryptedConfigBackupCard(
            settings = settings,
            servers = servers,
            onExportEncryptedConfig = onExportEncryptedConfig,
            onImportEncryptedConfig = onImportEncryptedConfig,
            onShowNotice = onShowNotice
        )

        // Section 3: Mode-Aware Display Settings (KTV adds LAN QR + Karaoke Subtitle Size; Music stays pure)
        SettingsCard(
            title = if (isMusicMode) "大屏分栏与界面缩放设置" else "局域网扫码点歌与 HD 大屏设置",
            icon = if (isMusicMode) Icons.Default.Tv else Icons.Default.QrCode2,
            accent = if (isMusicMode) ElectricCyan else SpotlightGold
        ) {
            if (!isMusicMode) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (lanStatus.isRunning) "局域网点歌台运行中" else "局域网点歌台已停止",
                            color = if (lanStatus.isRunning) EmeraldReady else TextPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (lanStatus.isRunning) lanStatus.url else "启动后手机扫码即可网页点歌",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Switch(
                        checked = lanStatus.isRunning,
                        onCheckedChange = onToggleLanServer,
                        modifier = Modifier.testTag("settings_lan_toggle")
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lanPortText,
                        onValueChange = { lanPortText = it.filter(Char::isDigit).take(5) },
                        label = { Text("服务端口") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("settings_lan_port_input")
                    )
                    OutlinedTextField(
                        value = lanPasscode,
                        onValueChange = { lanPasscode = it.take(12) },
                        label = { Text("包厢口令（可选）") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("settings_lan_passcode_input")
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val port = lanPortText.toIntOrNull() ?: 8899
                            onSaveLanSettings(port, lanPasscode, lanAutoStart)
                        },
                        modifier = Modifier.weight(1f).testTag("settings_lan_save_btn")
                    ) { Text("保存局域网设置") }
                    OutlinedButton(
                        onClick = onOpenLanQr,
                        modifier = Modifier.weight(1f).testTag("settings_open_qr_btn")
                    ) {
                        Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("显示扫码二维码")
                    }
                }

                HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 12.dp))
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Tv, contentDescription = null, tint = ElectricCyan)
                    Column {
                        Text("强制 HD 平板/电视分屏布局", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                        Text("大屏与电视自动启用，手机横屏亦可强制体验", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Switch(
                    checked = settings.hdForceMode,
                    onCheckedChange = onSetHdForceMode,
                    modifier = Modifier.testTag("settings_hd_mode_toggle")
                )
            }
            if (!isMusicMode) {
                Spacer(Modifier.height(10.dp))
                Text("卡拉 OK 字幕字号：${settings.subtitleFontSizeSp.toInt()} sp", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = settings.subtitleFontSizeSp,
                    onValueChange = onUpdateSubtitleFontSize,
                    valueRange = 16f..40f,
                    modifier = Modifier.testTag("settings_subtitle_size_slider")
                )
            }
            Spacer(Modifier.height(8.dp))
            Text("界面整体缩放（越高显示越大，越低视野更宽）：${(settings.uiScale * 100).toInt()}%", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                listOf(0.75f to "75%超宽", 0.85f to "85%紧凑", 0.92f to "92%", 1.0f to "100%标准").forEach { (sc, label) ->
                    FilterChip(
                        selected = kotlin.math.abs(settings.uiScale - sc) < 0.03f,
                        onClick = { onUpdateUiScale(sc) },
                        label = { Text(label) }
                    )
                }
            }
            Slider(
                value = settings.uiScale,
                onValueChange = onUpdateUiScale,
                valueRange = 0.70f..1.05f,
                modifier = Modifier.testTag("settings_ui_scale_slider")
            )
        }

        // Section 3.5: Android Dynamic Island / Live Updates & Status-Bar Lyrics
        SettingsCard(
            title = "灵动岛 / 实况窗与状态栏歌词",
            icon = Icons.Default.NotificationsActive,
            accent = ElectricCyan
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianSurfaceElevated)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = romInfo.romFamily,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        CompactStatusTag(text = romInfo.capsuleFeatureName, color = ElectricCyan)
                    }
                    Text(
                        text = romInfo.guidanceText,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("灵动岛 / 系统实况通知胶囊", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text("适配 Android 16 实况通知及 ColorOS 流体云 / HyperOS 超级岛 / OriginOS 原子岛", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Switch(
                    checked = settings.dynamicIslandEnabled,
                    onCheckedChange = onSetDynamicIslandEnabled,
                    modifier = Modifier.testTag("settings_dynamic_island_toggle")
                )
            }

            HorizontalDivider(color = ObsidianBorder, modifier = Modifier.padding(vertical = 8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("状态栏实时歌词推送", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text("随播放进度同步刷新当前歌词（逐行节流，不频繁打扰）", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Switch(
                    checked = settings.statusBarLyricEnabled,
                    onCheckedChange = onSetStatusBarLyricEnabled,
                    modifier = Modifier.testTag("settings_status_bar_lyric_toggle")
                )
            }

            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(com.example.player.DynamicIslandBridge.buildSettingsIntent(context))
                    }.onFailure {
                        onShowNotice("无法直接打开系统通知权限页，请在系统设置 → 通知管理中开启")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_dynamic_island_permission_btn")
            ) {
                Text(
                    text = when {
                        romInfo.supportsNativeLiveUpdates && canPostPromotedLiveUpdates -> "已获 Android 16 实况通知授权 · 前往管理"
                        romInfo.supportsNativeLiveUpdates -> "前往开启 Android 16 实况通知权限"
                        else -> "前往系统通知与胶囊设置"
                    }
                )
            }
        }

        // Section 4: Version Management & GitHub Releases Update Checker
        VersionManagementCard(
            githubReleaseRepo = settings.githubReleaseRepo,
            updateState = updateCheckState,
            onSaveGithubReleaseRepo = onSaveGithubReleaseRepo,
            onCheckForUpdates = onCheckForUpdates,
            onShowNotice = onShowNotice
        )

        // Section 5: Open-Source Projects & License Attributions
        OpenSourceLicensesCard(
            onShowNotice = onShowNotice
        )

        Spacer(Modifier.height(80.dp))
    }

    if (showOpenListDialog) {
        OpenListServerDialog(
            initialServer = editingOpenListServer,
            serverTestResult = serverTestResult,
            serverTestState = serverTestState,
            onDismiss = { showOpenListDialog = false },
            onTestServer = onTestServer,
            onSaveServer = onSaveServer,
            onTestAndSaveServer = onTestAndSaveServer,
            onClearServerTest = onClearServerTest
        )
    }
    if (showJellyfinDialog) {
        JellyfinConfigDialog(
            initialConfig = settings.jellyfinConfig,
            jellyfinTestStatus = jellyfinTestStatus,
            jellyfinTestState = jellyfinTestState,
            isTestingJellyfin = isTestingJellyfin,
            onDismiss = { showJellyfinDialog = false },
            onTestAndSaveJellyfin = onTestAndSaveJellyfin,
            onClearJellyfinTest = onClearJellyfinTest
        )
    }
    if (showChartBridgeDialog) {
        ChartBridgeConfigDialog(
            initialConfig = settings.chartBridgeConfig,
            testStatus = chartHubState.testStatus,
            testState = chartHubState.testState,
            isTesting = chartHubState.isTesting,
            onDismiss = { showChartBridgeDialog = false },
            onTestAndSave = onTestAndSaveChartBridge,
            onClearConfig = onClearChartBridge,
            onClearTest = onClearChartBridgeTest
        )
    }
    if (showAiDialog) {
        AiConfigDialog(
            initialConfig = settings.aiConfig,
            isMusicMode = isMusicMode,
            aiTestStatus = aiTestStatus,
            aiTestState = aiTestState,
            onDismiss = { showAiDialog = false },
            onTestAiConfig = onTestAiConfig,
            onSaveAiConfig = onSaveAiConfig,
            onTestAndSaveAiConfig = onTestAndSaveAiConfig,
            onClearAiTest = onClearAiTest
        )
    }
}

@Composable
private fun AppModeSwitchCard(
    currentMode: AppMode,
    videoSubMode: VideoSubMode = VideoSubMode.CINEMA,
    onSwitchAppMode: (AppMode) -> Unit
) {
    val tokens = KtvTheme.tokens
    SettingsCard(
        title = "应用工作模式（音乐 / 视频工具）",
        icon = Icons.Default.SwapHoriz,
        accent = tokens.accent
    ) {
        Text(
            text = "音乐模式专注 Jellyfin 音乐与有声书；视频模式聚合 Jellyfin 影视、OpenList 与本地视频，并可随时一键切换「观影 / K歌」子模式。",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ModeOptionCard(
                title = "音乐模式",
                subtitle = "每日推荐 · 歌单 · 有声书续播",
                icon = Icons.Default.Headphones,
                selected = currentMode == AppMode.MUSIC,
                onClick = { if (currentMode != AppMode.MUSIC) onSwitchAppMode(AppMode.MUSIC) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_switch_music")
            )
            ModeOptionCard(
                title = "视频模式",
                subtitle = if (videoSubMode == VideoSubMode.KTV) "当前：K歌 · 支持一键切观影" else "全源观影 · 支持一键切K歌",
                icon = Icons.Default.Movie,
                selected = currentMode == AppMode.VIDEO,
                onClick = { if (currentMode != AppMode.VIDEO) onSwitchAppMode(AppMode.VIDEO) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_switch_ktv")
            )
        }
    }
}

@Composable
private fun ModeOptionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val cardShape = RoundedCornerShape(tokens.cardCorner)
    Column(
        modifier = modifier
            .clip(cardShape)
            .background(if (selected) tokens.accentSoft else ObsidianSurfaceElevated)
            .border(
                width = if (selected) (tokens.borderWidth + 0.5.dp) else tokens.borderWidth,
                color = if (selected) tokens.accent else ObsidianBorder,
                shape = cardShape
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) NeonMagenta else TextSecondary,
                modifier = Modifier.size(22.dp)
            )
            if (selected) {
                Text(
                    text = "当前",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.onAccent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(NeonMagenta)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CompactEmptyServiceRow(
    text: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianSurfaceElevated)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CompactStatusTag(
    text: String,
    color: androidx.compose.ui.graphics.Color
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val tokens = KtvTheme.tokens
    val cardShape = RoundedCornerShape(tokens.cardCorner)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ObsidianSurface)
            .border(tokens.borderWidth, ObsidianBorder, cardShape)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent)
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (trailingAction != null) {
                trailingAction()
            }
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}
