package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.CachedSongEntity
import com.example.data.local.LocalVideoEntity
import com.example.data.local.MediaServerEntity
import com.example.data.local.VideoWatchHistoryEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinVideoItem
import com.example.data.model.LibraryIndexStatus
import com.example.data.model.MediaFileParser
import com.example.data.model.RemoteMediaItem
import com.example.data.model.VideoSourceTab
import com.example.data.model.VideoSourceType
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SpotlightGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.DiscoverUiState
import com.example.viewmodel.VideoHubUiState

/**
 * Three-Source Video Hub Screen (Cinema Sub-Mode):
 * Unifies Jellyfin Movies/Shows, OpenList/WebDAV direct streaming (+ optional offline cache),
 * and zero-permission SAF Local Videos with a unified Continue Watching strip.
 */
@Composable
fun VideoHubScreen(
    videoHubState: VideoHubUiState,
    discoverState: DiscoverUiState,
    indexStatus: LibraryIndexStatus,
    jellyfinConfig: JellyfinConfig,
    activeOpenListServer: MediaServerEntity?,
    cachedSongs: List<CachedSongEntity>,
    localVideos: List<LocalVideoEntity>,
    watchHistory: List<VideoWatchHistoryEntity>,
    onSelectSource: (VideoSourceTab) -> Unit,
    // Jellyfin Video callbacks
    onRefreshJellyfin: () -> Unit,
    onSelectJellyfinLibrary: (String?) -> Unit,
    onJellyfinSearchChange: (String) -> Unit,
    onPlayJellyfinVideo: (JellyfinVideoItem, List<JellyfinVideoItem>) -> Unit,
    onOpenJellyfinSeries: (JellyfinVideoItem) -> Unit,
    onSelectJellyfinSeason: (String) -> Unit,
    onCloseJellyfinSeries: () -> Unit,
    // OpenList Video callbacks
    onOpenListQueryChange: (String) -> Unit,
    onOpenListSearchSubmit: () -> Unit,
    onExitBrowseToSearch: () -> Unit,
    onBrowseFolder: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onToggleOnlyCached: (Boolean) -> Unit,
    onRebuildIndex: () -> Unit,
    onStreamOpenListVideo: (RemoteMediaItem, List<RemoteMediaItem>) -> Unit,
    onCacheOpenListVideo: (RemoteMediaItem) -> Unit,
    // Local Video SAF callbacks
    onLocalSearchChange: (String) -> Unit,
    onImportLocalUris: (List<Uri>) -> Unit,
    onImportLocalFolder: (Uri) -> Unit,
    onPlayLocalVideo: (LocalVideoEntity, List<LocalVideoEntity>) -> Unit,
    onDeleteLocalVideo: (Long) -> Unit,
    // History & Settings
    onPlayWatchHistory: (VideoWatchHistoryEntity) -> Unit,
    onDeleteWatchHistory: (String) -> Unit,
    onGoToSettings: () -> Unit,
    videoGridLayout: Boolean = true,
    onToggleVideoGridLayout: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val unfinishedHistory = remember(watchHistory) {
        watchHistory.filter { !it.completed && it.positionMs >= 3_000L }.take(12)
    }

    val openVideosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onImportLocalUris(uris)
    }

    val openFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        treeUri?.let { onImportLocalFolder(it) }
    }

    BackHandler(enabled = videoHubState.activeSource == VideoSourceTab.JELLYFIN && videoHubState.selectedSeries != null) {
        onCloseJellyfinSeries()
    }

    val hubHeader: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Unified Continue Watching Strip
            if (unfinishedHistory.isNotEmpty() && videoHubState.selectedSeries == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp))
                        Text(
                            "继续观看",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    }
                    Text(
                        "${unfinishedHistory.size} 项未看完",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
                Spacer(Modifier.height(6.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(end = 6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("video_continue_watching_row")
                ) {
                    items(unfinishedHistory, key = { it.mediaKey }) { entry ->
                        ContinueWatchingCard(
                            entry = entry,
                            onPlay = { onPlayWatchHistory(entry) },
                            onDismiss = { onDeleteWatchHistory(entry.mediaKey) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            // Three-Source Segmented Switcher + Grid/List Layout Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabsOuterShape = RoundedCornerShape(tokens.cardCorner)
                val tabInnerShape = RoundedCornerShape(tokens.buttonCorner)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(tabsOuterShape)
                        .background(ObsidianSurface)
                        .border(tokens.borderWidth, ObsidianBorder, tabsOuterShape)
                        .padding(4.dp)
                        .testTag("video_source_tabs"),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VideoSourceTab.entries.forEach { tab ->
                        val selected = videoHubState.activeSource == tab
                        val badgeCount = when (tab) {
                            VideoSourceTab.JELLYFIN -> videoHubState.jellyfinItems.size.takeIf { it > 0 }
                            VideoSourceTab.OPENLIST -> indexStatus.indexedCount.takeIf { it > 0 }
                            VideoSourceTab.LOCAL -> localVideos.size.takeIf { it > 0 }
                        }
                        val icon = when (tab) {
                            VideoSourceTab.JELLYFIN -> Icons.Default.Movie
                            VideoSourceTab.OPENLIST -> Icons.Default.LiveTv
                            VideoSourceTab.LOCAL -> Icons.Default.VideoLibrary
                        }
                        Surface(
                            onClick = { onSelectSource(tab) },
                            shape = tabInnerShape,
                            color = if (selected) tokens.accentSoft else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("video_source_tab_${tab.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) tokens.accent else TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = when (tab) {
                                        VideoSourceTab.JELLYFIN -> "Jellyfin"
                                        VideoSourceTab.OPENLIST -> "网盘"
                                        VideoSourceTab.LOCAL -> "本地"
                                    } + (badgeCount?.let { " $it" }.orEmpty()),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) tokens.accent else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onToggleVideoGridLayout,
                    modifier = Modifier
                        .clip(tabInnerShape)
                        .background(ObsidianSurface)
                        .border(tokens.borderWidth, ObsidianBorder, tabInnerShape)
                        .testTag("video_layout_toggle_btn")
                ) {
                    Icon(
                        imageVector = if (videoGridLayout) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                        contentDescription = if (videoGridLayout) "切换列表视图" else "切换网格海报视图",
                        tint = tokens.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("video_hub_screen")
    ) {
        when (videoHubState.activeSource) {
            VideoSourceTab.JELLYFIN -> JellyfinVideoSourcePane(
                videoHubState = videoHubState,
                jellyfinConfig = jellyfinConfig,
                isGridLayout = videoGridLayout,
                hubHeader = hubHeader,
                onRefresh = onRefreshJellyfin,
                onSelectLibrary = onSelectJellyfinLibrary,
                onSearchChange = onJellyfinSearchChange,
                onPlayVideo = onPlayJellyfinVideo,
                onOpenSeries = onOpenJellyfinSeries,
                onSelectSeason = onSelectJellyfinSeason,
                onCloseSeries = onCloseJellyfinSeries,
                onGoToSettings = onGoToSettings,
                modifier = Modifier.fillMaxSize()
            )

            VideoSourceTab.OPENLIST -> OpenListCinemaSourcePane(
                discoverState = discoverState,
                indexStatus = indexStatus,
                activeServer = activeOpenListServer,
                cachedSongs = cachedSongs,
                isGridLayout = videoGridLayout,
                hubHeader = hubHeader,
                onQueryChange = onOpenListQueryChange,
                onSearchSubmit = onOpenListSearchSubmit,
                onExitBrowseToSearch = onExitBrowseToSearch,
                onBrowseFolder = onBrowseFolder,
                onNavigateUp = onNavigateUp,
                onToggleOnlyCached = onToggleOnlyCached,
                onRebuildIndex = onRebuildIndex,
                onStreamVideo = onStreamOpenListVideo,
                onCacheVideo = onCacheOpenListVideo,
                onGoToSettings = onGoToSettings,
                modifier = Modifier.fillMaxSize()
            )

            VideoSourceTab.LOCAL -> LocalVideoSourcePane(
                localVideos = localVideos,
                searchQuery = videoHubState.localSearchQuery,
                isGridLayout = videoGridLayout,
                hubHeader = hubHeader,
                onSearchChange = onLocalSearchChange,
                onPickVideos = { openVideosLauncher.launch(arrayOf("video/*")) },
                onPickFolder = { openFolderLauncher.launch(null) },
                onPlayVideo = onPlayLocalVideo,
                onDeleteVideo = onDeleteLocalVideo,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    entry: VideoWatchHistoryEntity,
    onPlay: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val cardShape = RoundedCornerShape(tokens.cardCorner)
    val progress = if (entry.durationMs > 0L) {
        (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0.02f, 0.99f)
    } else 0.15f
    val sourceLabel = runCatching { VideoSourceType.valueOf(entry.sourceType).label }.getOrDefault("视频")

    Box(
        modifier = Modifier
            .width(196.dp)
            .clip(cardShape)
            .background(ObsidianSurface)
            .border(tokens.borderWidth, ObsidianBorder, cardShape)
            .clickable(onClick = onPlay)
            .testTag("continue_watching_card")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .background(ObsidianSurfaceElevated)
            ) {
                if (!entry.artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = entry.artworkUrl,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(tokens.accent.copy(alpha = 0.22f), ObsidianSurfaceElevated)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))
                        )
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = sourceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accentBright,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "移除续播记录",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = "续播 ${MediaFileParser.formatDurationMs(entry.positionMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = tokens.accent,
                trackColor = ObsidianBorder
            )
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (entry.subtitle.isNotBlank()) {
                    Text(
                        text = entry.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun JellyfinVideoSourcePane(
    videoHubState: VideoHubUiState,
    jellyfinConfig: JellyfinConfig,
    isGridLayout: Boolean,
    hubHeader: @Composable () -> Unit,
    onRefresh: () -> Unit,
    onSelectLibrary: (String?) -> Unit,
    onSearchChange: (String) -> Unit,
    onPlayVideo: (JellyfinVideoItem, List<JellyfinVideoItem>) -> Unit,
    onOpenSeries: (JellyfinVideoItem) -> Unit,
    onSelectSeason: (String) -> Unit,
    onCloseSeries: () -> Unit,
    onGoToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!jellyfinConfig.isConfigured) {
        LazyColumn(modifier = modifier.fillMaxSize()) {
            item(key = "hub_header") { hubHeader() }
            item(key = "empty") {
                EmptySourceCard(
                    title = "尚未连接 Jellyfin 影视库",
                    description = "在「服务设置」配置 Jellyfin 服务器后，音乐库与电影/剧集影视库将同时解锁直连播放与多端进度同步。",
                    actionLabel = "前往服务设置",
                    onAction = onGoToSettings,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        return
    }

    val tokens = KtvTheme.tokens
    val cardShape = RoundedCornerShape(tokens.cardCorner)
    val buttonShape = RoundedCornerShape(tokens.buttonCorner)
    // Series Seasons & Episodes Drill-Down View
    val selectedSeries = videoHubState.selectedSeries
    if (selectedSeries != null) {
        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onCloseSeries) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回影视库", tint = TextPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedSeries.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (selectedSeries.displaySubtitle.isNotBlank()) {
                        Text(selectedSeries.displaySubtitle, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    }
                }
            }
            if (videoHubState.seriesSeasons.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    videoHubState.seriesSeasons.forEach { season ->
                        val active = videoHubState.selectedSeasonId == season.id
                        FilterChip(
                            selected = active,
                            onClick = { onSelectSeason(season.id) },
                            label = { Text(season.title) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.accentSoft,
                                selectedLabelColor = tokens.accent
                            )
                        )
                    }
                }
            }
            if (videoHubState.isLoadingEpisodes) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = tokens.accent)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(videoHubState.seasonEpisodes, key = { it.id }) { ep ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(ObsidianSurface)
                                .border(tokens.borderWidth, ObsidianBorder, cardShape)
                                .clickable { onPlayVideo(ep, videoHubState.seasonEpisodes) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(96.dp)
                                    .height(56.dp)
                                    .clip(RoundedCornerShape(tokens.buttonCorner.coerceAtMost(10.dp)))
                                    .background(ObsidianSurfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!ep.imageUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = ep.imageUrl,
                                        contentDescription = ep.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = tokens.accent)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = buildString {
                                        ep.episodeNumber?.let { append("第 $it 集 · ") }
                                        append(ep.title)
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (ep.durationMs > 0L) {
                                    Text(
                                        text = MediaFileParser.formatDurationMs(ep.durationMs) +
                                            if (ep.playbackPositionMs >= 5_000L) " · 已看 ${MediaFileParser.formatDurationMs(ep.playbackPositionMs)}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ep.playbackPositionMs >= 5_000L) tokens.accent else TextSecondary
                                    )
                                }
                                if (ep.overview.isNotBlank()) {
                                    Text(
                                        text = ep.overview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(Icons.Default.PlayArrow, contentDescription = "播放分集", tint = tokens.accent)
                        }
                    }
                }
            }
        }
        return
    }

    val activeSearchChip: @Composable () -> Unit = {
        if (videoHubState.jellyfinSearchQuery.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(buttonShape)
                    .background(tokens.accentSoft)
                    .border(tokens.borderWidth, tokens.accent.copy(alpha = 0.4f), buttonShape)
                    .padding(start = 12.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "筛选：${videoHubState.jellyfinSearchQuery}",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onSearchChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "清除筛选", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    when {
        videoHubState.isLoadingJellyfin -> {
            LazyColumn(modifier = modifier.fillMaxSize()) {
                item(key = "hub_header") { hubHeader() }
                item(key = "search_chip") { activeSearchChip() }
                item(key = "loading") {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = tokens.accent)
                    }
                }
            }
        }
        !videoHubState.jellyfinError.isNullOrBlank() -> {
            LazyColumn(modifier = modifier.fillMaxSize()) {
                item(key = "hub_header") { hubHeader() }
                item(key = "search_chip") { activeSearchChip() }
                item(key = "error") {
                    EmptySourceCard(
                        title = "影视库加载异常",
                        description = videoHubState.jellyfinError,
                        actionLabel = "重试加载",
                        onAction = onRefresh,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        videoHubState.jellyfinItems.isEmpty() -> {
            LazyColumn(modifier = modifier.fillMaxSize()) {
                item(key = "hub_header") { hubHeader() }
                item(key = "search_chip") { activeSearchChip() }
                item(key = "empty") {
                    EmptySourceCard(
                        title = "当前影视库暂无视频",
                        description = "请点击顶部媒体库图标切换或刷新 Jellyfin 电影、剧集或家庭视频库。",
                        actionLabel = "刷新影视库",
                        onAction = onRefresh,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        else -> {
            if (isGridLayout) {
                BoxWithConstraints(modifier = modifier.fillMaxSize()) {
                    val columns = when {
                        maxWidth >= 900.dp -> 5
                        maxWidth >= 640.dp -> 4
                        maxWidth >= 420.dp -> 3
                        else -> 2
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(bottom = 84.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item(key = "hub_header", span = { GridItemSpan(maxLineSpan) }) { hubHeader() }
                        if (videoHubState.jellyfinSearchQuery.isNotBlank()) {
                            item(key = "search_chip", span = { GridItemSpan(maxLineSpan) }) { activeSearchChip() }
                        }
                        items(videoHubState.jellyfinItems, key = { it.id }) { item ->
                            JellyfinVideoPosterCard(
                                item = item,
                                onClick = {
                                    if (item.isSeries) onOpenSeries(item)
                                    else onPlayVideo(item, videoHubState.jellyfinItems)
                                }
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    modifier = modifier.fillMaxSize()
                ) {
                    item(key = "hub_header") { hubHeader() }
                    if (videoHubState.jellyfinSearchQuery.isNotBlank()) {
                        item(key = "search_chip") { activeSearchChip() }
                    }
                    items(videoHubState.jellyfinItems, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(ObsidianSurface)
                                .border(tokens.borderWidth, ObsidianBorder, cardShape)
                                .clickable {
                                    if (item.isSeries) onOpenSeries(item)
                                    else onPlayVideo(item, videoHubState.jellyfinItems)
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(78.dp)
                                    .clip(RoundedCornerShape(tokens.buttonCorner.coerceAtMost(10.dp)))
                                    .background(ObsidianSurfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!item.imageUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = item.imageUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Default.Movie, contentDescription = null, tint = TextMuted, modifier = Modifier.size(24.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = item.displaySubtitle.ifBlank { if (item.isSeries) "剧集" else "影片" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.overview.isNotBlank()) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = item.overview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(Icons.Default.PlayArrow, contentDescription = "观看", tint = tokens.accent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JellyfinVideoPosterCard(
    item: JellyfinVideoItem,
    onClick: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val cardShape = RoundedCornerShape(tokens.cardCorner)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ObsidianSurface)
            .border(tokens.borderWidth, ObsidianBorder, cardShape)
            .clickable(onClick = onClick)
            .testTag("jellyfin_video_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .background(ObsidianSurfaceElevated)
        ) {
            if (!item.imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.imageUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Movie, contentDescription = null, tint = TextMuted, modifier = Modifier.size(34.dp))
                }
            }

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.68f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            ) {
                Text(
                    text = when {
                        item.isSeries -> "剧集"
                        item.itemType.equals("MusicVideo", true) -> "MV"
                        item.itemType.equals("Video", true) -> "视频"
                        else -> "电影"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.isSeries) SpotlightGold else tokens.accentBright,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            item.communityRating?.takeIf { it > 0f }?.let { rating ->
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.68f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "★ %.1f".format(rating),
                        style = MaterialTheme.typography.labelSmall,
                        color = SpotlightGold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (item.playbackPositionMs >= 5_000L && item.durationMs > 0L) {
                LinearProgressIndicator(
                    progress = { (item.playbackPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0.03f, 1f) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp),
                    color = tokens.accent,
                    trackColor = Color.Black.copy(alpha = 0.5f)
                )
            }
        }
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.displaySubtitle.ifBlank { "点击观看" },
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OpenListCinemaSourcePane(
    discoverState: DiscoverUiState,
    indexStatus: LibraryIndexStatus,
    activeServer: MediaServerEntity?,
    cachedSongs: List<CachedSongEntity>,
    isGridLayout: Boolean,
    hubHeader: @Composable () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onExitBrowseToSearch: () -> Unit,
    onBrowseFolder: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onToggleOnlyCached: (Boolean) -> Unit,
    onRebuildIndex: () -> Unit,
    onStreamVideo: (RemoteMediaItem, List<RemoteMediaItem>) -> Unit,
    onCacheVideo: (RemoteMediaItem) -> Unit,
    onGoToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (activeServer == null) {
        LazyColumn(modifier = modifier.fillMaxSize()) {
            item(key = "hub_header") { hubHeader() }
            item(key = "empty_server") {
                EmptySourceCard(
                    title = "尚未配置 OpenList / WebDAV 网盘",
                    description = "配置 OpenList 或 WebDAV 源后，观影模式支持流式直连秒播，并可随时手动离线缓存或切入 K 歌模式。",
                    actionLabel = "前往服务设置",
                    onAction = onGoToSettings,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        return
    }

    val cachedByPath = remember(cachedSongs) {
        cachedSongs.associateBy { "${it.serverId}:${it.remotePath}" }
    }
    val filteredItems = remember(discoverState.items, discoverState.onlyCachedFilter, cachedByPath) {
        if (!discoverState.onlyCachedFilter) discoverState.items
        else discoverState.items.filter { item ->
            item.isDirectory || cachedByPath["${item.serverId}:${item.remotePath}"]?.downloadStatus == DownloadStatus.COMPLETED.name
        }
    }

    val tokens = KtvTheme.tokens
    val cardShape = RoundedCornerShape(tokens.cardCorner)
    val buttonShape = RoundedCornerShape(tokens.buttonCorner)
    val filterControlsHeader: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (discoverState.searchQuery.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(buttonShape)
                        .background(tokens.accentSoft)
                        .border(tokens.borderWidth, tokens.accent.copy(alpha = 0.4f), buttonShape)
                        .padding(start = 12.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "筛选：${discoverState.searchQuery}",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "清除筛选", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            val chipColors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = tokens.accentSoft,
                selectedLabelColor = tokens.accent
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !discoverState.isBrowseMode,
                    onClick = onExitBrowseToSearch,
                    colors = chipColors,
                    label = { Text("全局秒搜 (${indexStatus.indexedCount})") }
                )
                FilterChip(
                    selected = discoverState.isBrowseMode,
                    onClick = { onBrowseFolder(discoverState.currentBrowsePath) },
                    colors = chipColors,
                    label = { Text("目录浏览") }
                )
                FilterChip(
                    selected = discoverState.onlyCachedFilter,
                    onClick = { onToggleOnlyCached(!discoverState.onlyCachedFilter) },
                    colors = chipColors,
                    label = { Text("仅已缓存") }
                )
                IconButton(onClick = onRebuildIndex) {
                    Icon(Icons.Default.Refresh, contentDescription = "刷新网盘索引", tint = tokens.accent)
                }
            }

            if (discoverState.isBrowseMode && discoverState.currentBrowsePath != "/") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回上级目录", tint = TextPrimary)
                    }
                    Text(
                        text = discoverState.currentBrowsePath,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (discoverState.isLoading || filteredItems.isEmpty() || !isGridLayout) {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 84.dp),
            modifier = modifier.fillMaxSize()
        ) {
            item(key = "hub_header") { hubHeader() }
            item(key = "openlist_controls") { filterControlsHeader() }

            if (discoverState.isLoading) {
                item(key = "openlist_loading") {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = tokens.accent)
                    }
                }
            } else if (filteredItems.isEmpty()) {
                item(key = "openlist_empty") {
                    EmptySourceCard(
                        title = "未找到匹配的视频",
                        description = discoverState.error ?: "试试调整搜索关键词，或刷新 OpenList/WebDAV 媒体索引。",
                        actionLabel = "刷新索引",
                        onAction = onRebuildIndex,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                items(filteredItems, key = { "${it.serverId}:${it.remotePath}" }) { item ->
                    val cached = cachedByPath["${item.serverId}:${item.remotePath}"]
                    val isCached = cached?.downloadStatus == DownloadStatus.COMPLETED.name
                    val isDownloading = cached?.downloadStatus == DownloadStatus.DOWNLOADING.name ||
                        cached?.downloadStatus == DownloadStatus.QUEUED.name

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(ObsidianSurface)
                            .border(tokens.borderWidth, ObsidianBorder, cardShape)
                            .clickable {
                                if (item.isDirectory) onBrowseFolder(item.remotePath)
                                else onStreamVideo(item, filteredItems)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(buttonShape)
                                .background(
                                    if (item.isDirectory) SpotlightGold.copy(alpha = 0.14f)
                                    else tokens.accentSoft
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (item.isDirectory) Icons.Default.Folder else Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = if (item.isDirectory) SpotlightGold else tokens.accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (item.isDirectory) item.name else item.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (item.isDirectory) {
                                    "文件夹 · 点击进入"
                                } else {
                                    buildList {
                                        if (item.artist.isNotBlank() && item.artist != "未知歌手") add(item.artist)
                                        if (item.sizeBytes > 0L) add(MediaFileParser.formatFileSize(item.sizeBytes))
                                        add(if (isCached) "已缓存 · 秒开" else if (isDownloading) "缓存中 ${cached?.downloadProgress ?: 0}%" else "点击流式秒播")
                                    }.joinToString(" · ")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCached) EmeraldReady else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!item.isDirectory) {
                            IconButton(
                                onClick = { onCacheVideo(item) },
                                modifier = Modifier.testTag("openlist_video_cache_btn")
                            ) {
                                Icon(
                                    imageVector = if (isCached) Icons.Default.DownloadDone else Icons.Default.CloudDownload,
                                    contentDescription = if (isCached) "已离线缓存" else "离线缓存到本地",
                                    tint = when {
                                        isCached -> EmeraldReady
                                        isDownloading -> tokens.accent
                                        else -> TextSecondary
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        // TV-grade multi-column 16:9 card wall for OpenList / WebDAV
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val columns = when {
                maxWidth >= 960.dp -> 4
                maxWidth >= 640.dp -> 3
                else -> 2
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 84.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "hub_header", span = { GridItemSpan(maxLineSpan) }) { hubHeader() }
                item(key = "openlist_controls", span = { GridItemSpan(maxLineSpan) }) { filterControlsHeader() }
                items(filteredItems, key = { "${it.serverId}:${it.remotePath}" }) { item ->
                    val cached = cachedByPath["${item.serverId}:${item.remotePath}"]
                    val isCached = cached?.downloadStatus == DownloadStatus.COMPLETED.name
                    val isDownloading = cached?.downloadStatus == DownloadStatus.DOWNLOADING.name ||
                        cached?.downloadStatus == DownloadStatus.QUEUED.name
                    val accentColor = if (item.isDirectory) SpotlightGold else tokens.accent

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(ObsidianSurface)
                            .border(tokens.borderWidth, ObsidianBorder, cardShape)
                            .clickable {
                                if (item.isDirectory) onBrowseFolder(item.remotePath)
                                else onStreamVideo(item, filteredItems)
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .background(
                                    Brush.linearGradient(
                                        listOf(accentColor.copy(alpha = 0.22f), ObsidianSurfaceElevated)
                                    )
                                )
                        ) {
                            Icon(
                                imageVector = if (item.isDirectory) Icons.Default.Folder else Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(34.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.62f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                            ) {
                                Text(
                                    text = when {
                                        item.isDirectory -> "目录"
                                        isCached -> "已缓存"
                                        isDownloading -> "缓存 ${cached?.downloadProgress ?: 0}%"
                                        else -> "网盘秒播"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCached) EmeraldReady else accentColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (!item.isDirectory) {
                                IconButton(
                                    onClick = { onCacheVideo(item) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .testTag("openlist_video_cache_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isCached) Icons.Default.DownloadDone else Icons.Default.CloudDownload,
                                        contentDescription = if (isCached) "已离线缓存" else "离线缓存到本地",
                                        tint = if (isCached) EmeraldReady else Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (!item.isDirectory && item.sizeBytes > 0L) {
                                Text(
                                    text = MediaFileParser.formatFileSize(item.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.88f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(
                                text = if (item.isDirectory) item.name else item.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (item.isDirectory) {
                                    "文件夹 · 点击进入"
                                } else {
                                    item.artist.takeIf { it.isNotBlank() && it != "未知歌手" } ?: "OpenList / WebDAV"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalVideoSourcePane(
    localVideos: List<LocalVideoEntity>,
    searchQuery: String,
    isGridLayout: Boolean,
    hubHeader: @Composable () -> Unit,
    onSearchChange: (String) -> Unit,
    onPickVideos: () -> Unit,
    onPickFolder: () -> Unit,
    onPlayVideo: (LocalVideoEntity, List<LocalVideoEntity>) -> Unit,
    onDeleteVideo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val filtered = remember(localVideos, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) localVideos
        else localVideos.filter { it.title.lowercase().contains(q) || it.folderName.lowercase().contains(q) }
    }

    val tokens = KtvTheme.tokens
    val cardShape = RoundedCornerShape(tokens.cardCorner)
    val buttonShape = RoundedCornerShape(tokens.buttonCorner)
    val localControlsHeader: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPickVideos,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                    shape = buttonShape,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("local_video_import_files_btn")
                ) {
                    Icon(Icons.Default.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("导入视频文件", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onPickFolder,
                    shape = buttonShape,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("local_video_import_folder_btn")
                ) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("导入视频目录", color = TextPrimary, maxLines = 1)
                }
            }

            if (searchQuery.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(buttonShape)
                        .background(tokens.accentSoft)
                        .border(tokens.borderWidth, tokens.accent.copy(alpha = 0.4f), buttonShape)
                        .padding(start = 12.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "筛选：$searchQuery",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "清除筛选", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    if (filtered.isEmpty() || !isGridLayout) {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 84.dp),
            modifier = modifier.fillMaxSize()
        ) {
            item(key = "hub_header") { hubHeader() }
            item(key = "local_controls") { localControlsHeader() }

            if (filtered.isEmpty()) {
                item(key = "local_empty") {
                    EmptySourceCard(
                        title = if (localVideos.isEmpty()) "尚未导入本地视频" else "没有匹配的本地视频",
                        description = if (localVideos.isEmpty()) {
                            "通过系统安全文件选择器导入单个视频或整个目录（零存储权限），自动记忆播放进度并支持挂载本地 SRT/ASS/LRC 字幕。"
                        } else {
                            "尝试清空关键词查看全部 ${localVideos.size} 个已导入视频。"
                        },
                        actionLabel = if (localVideos.isEmpty()) "选择本地视频" else "清空搜索",
                        onAction = if (localVideos.isEmpty()) onPickVideos else { { onSearchChange("") } },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                items(filtered, key = { it.id }) { video ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(ObsidianSurface)
                            .border(tokens.borderWidth, ObsidianBorder, cardShape)
                            .clickable { onPlayVideo(video, filtered) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(buttonShape)
                                .background(EmeraldReady.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.VideoFile, contentDescription = null, tint = EmeraldReady, modifier = Modifier.size(22.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = video.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = buildList {
                                    add(video.folderName)
                                    if (video.durationMs > 0L) add(MediaFileParser.formatDurationMs(video.durationMs))
                                    if (video.sizeBytes > 0L) add(MediaFileParser.formatFileSize(video.sizeBytes))
                                    if (!video.subtitleUri.isNullOrBlank()) add("已挂载字幕")
                                }.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!video.subtitleUri.isNullOrBlank()) {
                            Icon(Icons.Default.Subtitles, contentDescription = "已挂载字幕", tint = EmeraldReady, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onDeleteVideo(video.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "移除记录", tint = TextMuted, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    } else {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val columns = when {
                maxWidth >= 960.dp -> 4
                maxWidth >= 640.dp -> 3
                else -> 2
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 84.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "hub_header", span = { GridItemSpan(maxLineSpan) }) { hubHeader() }
                item(key = "local_controls", span = { GridItemSpan(maxLineSpan) }) { localControlsHeader() }
                items(filtered, key = { it.id }) { video ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(ObsidianSurface)
                            .border(tokens.borderWidth, ObsidianBorder, cardShape)
                            .clickable { onPlayVideo(video, filtered) }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .background(
                                    Brush.linearGradient(
                                        listOf(EmeraldReady.copy(alpha = 0.22f), ObsidianSurfaceElevated)
                                    )
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Default.VideoFile,
                                contentDescription = null,
                                tint = EmeraldReady,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(34.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.62f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                            ) {
                                Text(
                                    text = if (!video.subtitleUri.isNullOrBlank()) "本地 · 有字幕" else "本地视频",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldReady,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteVideo(video.id) },
                                modifier = Modifier.align(Alignment.TopEnd)
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "移除记录",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (video.durationMs > 0L) {
                                Text(
                                    text = MediaFileParser.formatDurationMs(video.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(
                                text = video.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = buildList {
                                    add(video.folderName)
                                    if (video.sizeBytes > 0L) add(MediaFileParser.formatFileSize(video.sizeBytes))
                                }.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySourceCard(
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val cardShape = RoundedCornerShape(tokens.cardCorner)
    val buttonShape = RoundedCornerShape(tokens.buttonCorner)
    Box(
        modifier = modifier
            .clip(cardShape)
            .background(ObsidianSurface)
            .border(tokens.borderWidth, ObsidianBorder, cardShape)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.Movie, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(34.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                shape = buttonShape
            ) {
                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(actionLabel)
            }
        }
    }
}

/**
 * Cinema Queue & Watch History Screen (shown under QUEUE tab when VideoSubMode == CINEMA).
 */
@Composable
fun CinemaQueueAndHistoryScreen(
    videoHubState: VideoHubUiState,
    watchHistory: List<VideoWatchHistoryEntity>,
    onPlayPlaylistIndex: (Int) -> Unit,
    onPlayWatchHistory: (VideoWatchHistoryEntity) -> Unit,
    onDeleteWatchHistory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val cardShape = RoundedCornerShape(tokens.cardCorner)
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("cinema_queue_history_screen"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 84.dp)
    ) {
        if (videoHubState.activePlaylist.isNotEmpty()) {
            item {
                Text(
                    text = "当前播单 / 选集（${videoHubState.activePlaylist.size}）",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }
            itemsIndexed(videoHubState.activePlaylist, key = { idx, it -> "pl_${idx}_${it.mediaKey}" }) { index, item ->
                val isCurrent = index == videoHubState.activePlaylistIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(if (isCurrent) tokens.accentSoft else ObsidianSurface)
                        .border(tokens.borderWidth, if (isCurrent) tokens.accent.copy(alpha = 0.5f) else ObsidianBorder, cardShape)
                        .clickable { onPlayPlaylistIndex(index) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isCurrent) tokens.accent else TextMuted,
                        modifier = Modifier.width(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            color = if (isCurrent) tokens.accent else TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.subtitle.isNotBlank()) {
                            Text(item.subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1)
                        }
                    }
                    if (isCurrent) {
                        Text("正在播放", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                    } else {
                        Icon(Icons.Default.PlayArrow, contentDescription = "播放", tint = TextSecondary)
                    }
                }
            }
            item { HorizontalDivider(color = ObsidianBorder) }
        }

        item {
            Text(
                text = "最近观看历史（${watchHistory.size}）",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        }

        if (watchHistory.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(ObsidianSurface)
                        .border(tokens.borderWidth, ObsidianBorder, cardShape)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("暂无观看历史，在视频库点选任意影片即可自动记忆进度", color = TextSecondary)
                }
            }
        } else {
            items(watchHistory, key = { it.mediaKey }) { entry ->
                val src = runCatching { VideoSourceType.valueOf(entry.sourceType).label }.getOrDefault("视频")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(ObsidianSurface)
                        .border(tokens.borderWidth, ObsidianBorder, cardShape)
                        .clickable { onPlayWatchHistory(entry) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ObsidianSurfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(20.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildList {
                                add(src)
                                if (entry.completed) add("已看完")
                                else if (entry.positionMs > 0L) add("看到 ${MediaFileParser.formatDurationMs(entry.positionMs)}")
                                if (entry.durationMs > 0L) add("共 ${MediaFileParser.formatDurationMs(entry.durationMs)}")
                            }.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (entry.completed) EmeraldReady else TextSecondary,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = { onDeleteWatchHistory(entry.mediaKey) }) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "删除历史", tint = ErrorCrimson, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
