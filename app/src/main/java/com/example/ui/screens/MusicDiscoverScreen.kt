package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChartBridgeConfig
import com.example.data.model.ChartHubUiState
import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinLibraryView
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.MediaFileParser
import com.example.data.model.MusicCacheUiState
import com.example.data.model.MusicChartSummary
import com.example.data.model.SubscriptionHubUiState
import com.example.ui.components.AudiobookSubscriptionUpdatesBanner
import com.example.ui.components.MusicHomeStatusRefreshBar
import com.example.ui.components.OfflineCachedTracksSection
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.KtvTheme
import com.example.viewmodel.MusicUiState
import java.util.Calendar

/**
 * Pure Music Mode Home / Discovery Screen (NetEase Cloud Music–inspired):
 * Zero KTV elements. Features:
 * - Multi-library switcher bar (All / Music / Audiobooks from Jellyfin /Views)
 * - NetEase-style Daily Recommendations hero card (with today's calendar day + instant play & refresh)
 * - Private Roam (Jellyfin InstantMix) + My Favorites quick cards
 * - Continue Listening / Audiobook Resume & Recently Played
 * - Recommended Playlists (Jellyfin Playlists)
 * - Latest Albums / New Releases (/Items/Latest)
 */
@Composable
fun MusicDiscoverScreen(
    musicState: MusicUiState,
    jellyfinConfig: JellyfinConfig,
    chartBridgeConfig: ChartBridgeConfig = ChartBridgeConfig(),
    chartHubState: ChartHubUiState = ChartHubUiState(),
    subscriptionState: SubscriptionHubUiState = SubscriptionHubUiState(),
    musicCacheState: MusicCacheUiState = MusicCacheUiState(),
    onOpenSubscriptionUpdates: () -> Unit = {},
    onMarkAllSubscriptionsRead: () -> Unit = {},
    onOpenChart: (MusicChartSummary) -> Unit = {},
    onRefreshCharts: () -> Unit = {},
    onOpenImportTasks: () -> Unit = {},
    onSelectLibrary: (String?) -> Unit,
    onRefreshLibrary: () -> Unit,
    onRefreshAllHome: () -> Unit = onRefreshLibrary,
    onPlayOfflineCachedTrack: (JellyfinTrack) -> Unit = {},
    onPlayAllOfflineCached: () -> Unit = {},
    onRefreshDaily: () -> Unit,
    onPlayTrack: (JellyfinTrack, List<JellyfinTrack>) -> Unit,
    onToggleFavorite: (JellyfinTrack) -> Unit,
    onStartInstantMix: () -> Unit,
    onOpenPlaylist: (JellyfinPlaylist) -> Unit,
    onOpenAlbum: (JellyfinAlbum) -> Unit,
    onOpenFavoritesTab: () -> Unit,
    onCreatePlaylist: () -> Unit = {},
    onAddToPlaylist: (JellyfinTrack) -> Unit = {},
    onToggleDisplayLayout: () -> Unit = {},
    onLoadMoreAlbums: () -> Unit = {},
    onGoToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val todayDay = remember { Calendar.getInstance().get(Calendar.DAY_OF_MONTH) }
    val isAudiobookLib = musicState.selectedLibrary?.let { lib ->
        lib.isAudiobook || lib.name.contains("书") || lib.name.contains("听")
    } == true

    if (!jellyfinConfig.isConfigured) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(20.dp)
                .testTag("music_discover_unconfigured"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(tokens.cardCorner))
                    .background(tokens.surface)
                    .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(tokens.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Headphones, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text("连接 Jellyfin 开启纯净听歌与听书", style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "支持切换音乐库与有声书库、每日推荐、私人漫游、歌单浏览、我喜欢的音乐、有声书断点续播与同步歌词。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onGoToSettings,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                    modifier = Modifier.testTag("music_go_settings_btn")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("前往配置 Jellyfin")
                }
            }
        }
        return
    }

    // Audiobook Library Home: show ONLY Audiobook Albums (plus top status/refresh bar, offline section, and subscription update banner when music-bridge is configured)
    if (isAudiobookLib) {
        val showSubBanner = chartBridgeConfig.isConfigured &&
            (subscriptionState.unreadCount > 0 || subscriptionState.updates.isNotEmpty())
        val isHomeRefreshing = musicState.isLoading || subscriptionState.isLoading
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("audiobook_discover_albums_only")
        ) {
            JellyfinAlbumsBrowser(
                albums = musicState.albums,
                totalCount = musicState.albumsTotalCount,
                isLoading = musicState.isLoading,
                isLoadingMore = musicState.isLoadingMoreAlbums,
                hasMore = musicState.hasMoreAlbums,
                onLoadMore = onLoadMoreAlbums,
                searchQuery = "",
                layout = musicState.libraryDisplayLayout,
                onToggleLayout = onToggleDisplayLayout,
                onSelectAlbum = onOpenAlbum,
                subscribedAlbumIds = if (chartBridgeConfig.isConfigured) subscriptionState.subscribedAlbumIds else emptySet(),
                unreadCountByAlbumId = if (chartBridgeConfig.isConfigured) subscriptionState.unreadCountByAlbumId else emptyMap(),
                topHeader = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MusicHomeStatusRefreshBar(
                            connectionStatus = musicState.connectionStatus,
                            serverName = jellyfinConfig.serverName,
                            lastSyncAtMs = musicState.lastSyncAtMs,
                            musicCacheState = musicCacheState,
                            isRefreshing = isHomeRefreshing,
                            onRefreshAll = onRefreshAllHome
                        )
                        if (musicState.isOfflineFallback) {
                            OfflineCachedTracksSection(
                                musicCacheState = musicCacheState,
                                currentTrackId = musicState.currentTrack?.id,
                                onPlayTrack = onPlayOfflineCachedTrack,
                                onPlayAll = onPlayAllOfflineCached
                            )
                        }
                        if (showSubBanner) {
                            AudiobookSubscriptionUpdatesBanner(
                                subscriptionState = subscriptionState,
                                onOpenUpdates = onOpenSubscriptionUpdates,
                                onMarkAllRead = onMarkAllSubscriptionsRead
                            )
                        }
                    }
                }
            )
        }
        return
    }

    val isHomeRefreshing = musicState.isLoading ||
        (chartBridgeConfig.isConfigured && (chartHubState.isLoadingCharts || subscriptionState.isLoading))

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("music_discover_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 0. Overall Home Status Indicator + Global Refresh Button
        item(key = "home_status_refresh_bar") {
            MusicHomeStatusRefreshBar(
                connectionStatus = musicState.connectionStatus,
                serverName = jellyfinConfig.serverName,
                lastSyncAtMs = musicState.lastSyncAtMs,
                musicCacheState = musicCacheState,
                isRefreshing = isHomeRefreshing,
                onRefreshAll = onRefreshAllHome
            )
        }

        // 0.5 Offline Mode: dedicated playable cached tracks card
        if (musicState.isOfflineFallback) {
            item(key = "offline_cached_tracks") {
                OfflineCachedTracksSection(
                    musicCacheState = musicCacheState,
                    currentTrackId = musicState.currentTrack?.id,
                    onPlayTrack = onPlayOfflineCachedTrack,
                    onPlayAll = onPlayAllOfflineCached
                )
            }
        }

        // 1. NetEase-Style Quick Feature Cards: 每日推荐 + 私人漫游 + 我喜欢
        item(key = "hero_cards") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Daily Recommendation Hero Card with Calendar Day Badge
                Column(
                    modifier = Modifier
                        .weight(1.25f)
                        .clip(RoundedCornerShape(tokens.cardCorner))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    tokens.accent,
                                    tokens.accent.copy(alpha = 0.78f)
                                )
                            )
                        )
                        .clickable {
                            if (musicState.dailyPicks.isNotEmpty()) {
                                onPlayTrack(musicState.dailyPicks.first(), musicState.dailyPicks)
                            } else {
                                onRefreshDaily()
                            }
                        }
                        .padding(14.dp)
                        .testTag("music_daily_hero_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.22f))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "$todayDay",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.onAccent,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "播放每日推荐", tint = tokens.onAccent, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (isAudiobookLib) "今日精选听书" else "每日推荐",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.onAccent,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (musicState.dailyPicks.isNotEmpty()) {
                            "共 ${musicState.dailyPicks.size} 首 · 根据曲库推荐"
                        } else "点击刷新今日推荐",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onAccent.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Right Stacked Quick Tiles: 私人漫游 (InstantMix) + 我喜欢的音乐
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(tokens.cardCorner))
                            .background(tokens.surface)
                            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                            .clickable(onClick = onStartInstantMix)
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .testTag("music_instant_mix_card"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(tokens.secondarySoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = tokens.secondary, modifier = Modifier.size(18.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("私人漫游", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("相似曲风 · 无限播", style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(tokens.cardCorner))
                            .background(tokens.surface)
                            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                            .clickable(onClick = onOpenFavoritesTab)
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .testTag("music_favorites_card"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(tokens.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Favorite, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("我喜欢的", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("${musicState.favoriteTracks.size} 首红心收藏", style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary, maxLines = 1)
                        }
                    }
                }
            }
        }

        // 3. Hot Charts (ONLY shown when optional music-bridge service is configured)
        if (chartBridgeConfig.isConfigured) {
            item(key = "hot_charts_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val chartSubtitle = chartBridgeConfig.serviceName.trim().let { name ->
                        if (name.isBlank() || name == "热门榜单" || name == "热门榜单服务") {
                            "曲库预匹配 · 无损秒开"
                        } else {
                            name
                        }
                    }
                    SectionHeaderRow(
                        title = "热门榜单",
                        subtitle = chartSubtitle
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onOpenImportTasks,
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("discover_import_progress_btn")
                        ) {
                            Icon(
                                Icons.Default.CloudDownload,
                                contentDescription = null,
                                tint = if (chartHubState.activeImportCount > 0) ElectricCyan else tokens.accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (chartHubState.activeImportCount > 0) {
                                    "进度 ${chartHubState.activeImportCount}"
                                } else {
                                    "补全进度"
                                },
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        OutlinedButton(
                            onClick = onRefreshCharts,
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("discover_refresh_charts_btn")
                        ) {
                            if (chartHubState.isLoadingCharts) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("刷新", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            when {
                chartHubState.charts.isNotEmpty() -> {
                    item(key = "hot_charts_row") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.testTag("discover_hot_charts_row")
                        ) {
                            items(chartHubState.charts, key = { "chart_${it.id}" }) { chart ->
                                DiscoverChartCard(
                                    chart = chart,
                                    onClick = { onOpenChart(chart) }
                                )
                            }
                        }
                    }
                }
                chartHubState.isLoadingCharts -> {
                    item(key = "hot_charts_loading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(tokens.cardCorner))
                                .background(tokens.surface)
                                .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.accent)
                            Text("正在拉取精选榜单与曲库匹配状态...", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                        }
                    }
                }
                !chartHubState.chartsError.isNullOrBlank() -> {
                    item(key = "hot_charts_error") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(tokens.cardCorner))
                                .background(tokens.surface)
                                .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                                .clickable(onClick = onRefreshCharts)
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Leaderboard, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(20.dp))
                            Text(
                                text = "${chartHubState.chartsError}（点击重试）",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 4. Daily Pick Song List (Promoted above playlists & recent plays for quick discovery)
        if (musicState.dailyPicks.isNotEmpty()) {
            item(key = "daily_list_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeaderRow(
                        title = "今日推荐单曲",
                        subtitle = "点击播放整组推荐"
                    )
                    OutlinedButton(
                        onClick = onRefreshDaily,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("music_refresh_daily_btn")
                    ) {
                        if (musicState.isRefreshingDaily) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("换一批", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            item(key = "daily_list_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(tokens.cardCorner))
                        .background(tokens.surface)
                        .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                        .padding(vertical = 4.dp)
                ) {
                    musicState.dailyPicks.take(6).forEachIndexed { idx, track ->
                        val isPlayingTrack = musicState.currentTrack?.id == track.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayTrack(track, musicState.dailyPicks) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AlbumArtThumb(imageUrl = track.imageUrl, sizeDp = 44, cornerDp = 8)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (isPlayingTrack) {
                                        Icon(Icons.Default.GraphicEq, contentDescription = "正在播放", tint = tokens.accent, modifier = Modifier.size(15.dp))
                                    }
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isPlayingTrack) tokens.accent else tokens.textPrimary,
                                        fontWeight = if (isPlayingTrack) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onToggleFavorite(track) }) {
                                Icon(
                                    imageVector = if (track.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = if (track.isFavorite) "取消喜欢" else "喜欢",
                                    tint = if (track.isFavorite) tokens.accent else tokens.textMuted,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(onClick = { onAddToPlaylist(track) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                    contentDescription = "加入歌单",
                                    tint = tokens.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (idx < musicState.dailyPicks.take(6).lastIndex) {
                            HorizontalDivider(color = tokens.border.copy(alpha = 0.5f), thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
                        }
                    }
                }
            }
        }

        // 5. Personal Playlists ("我的歌单") & Shared Playlists ("共享歌单" below)
        val myPlaylists = musicState.playlists.filterNot { it.isSharedSection }
        val sharedPlaylists = musicState.playlists.filter { it.isSharedSection }

        item(key = "playlists_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeaderRow(
                    title = "我的歌单",
                    subtitle = "${myPlaylists.size} 个私有歌单"
                )
                OutlinedButton(
                    onClick = onCreatePlaylist,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("discover_create_playlist_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("新建歌单", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (myPlaylists.isEmpty()) {
            item(key = "playlists_empty") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(tokens.cardCorner))
                        .background(tokens.surface)
                        .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                        .clickable { onCreatePlaylist() }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.QueueMusic, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(22.dp))
                    Text(
                        text = "还没有私有歌单，点击创建并同步到 Jellyfin 服务器",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
            }
        } else {
            item(key = "playlists_row") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(myPlaylists, key = { "pl_${it.id}" }) { playlist ->
                        DiscoverPlaylistCard(
                            playlist = playlist,
                            onClick = { onOpenPlaylist(playlist) }
                        )
                    }
                }
            }
        }

        if (sharedPlaylists.isNotEmpty()) {
            item(key = "shared_playlists_header") {
                SectionHeaderRow(
                    title = "共享歌单",
                    subtitle = "${sharedPlaylists.size} 个服务器共享歌单"
                )
            }
            item(key = "shared_playlists_row") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(sharedPlaylists, key = { "spl_${it.id}" }) { playlist ->
                        DiscoverPlaylistCard(
                            playlist = playlist,
                            onClick = { onOpenPlaylist(playlist) }
                        )
                    }
                }
            }
        }

        // 6. Recently Played / Continue Listening (Placed below discovery recommendations & playlists)
        if (musicState.recentTracks.isNotEmpty()) {
            item(key = "recent_header") {
                SectionHeaderRow(
                    title = "最近播放 · 续播",
                    subtitle = "同步 Jellyfin 播放进度"
                )
            }
            item(key = "recent_row") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(musicState.recentTracks.take(12), key = { "recent_${it.id}" }) { track ->
                        val hasResume = track.playbackPositionMs > 3_000L && track.durationMs > 0L
                        val progress = if (hasResume) (track.playbackPositionMs.toFloat() / track.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                        Column(
                            modifier = Modifier
                                .width(136.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.surface)
                                .border(tokens.borderWidth, tokens.border, RoundedCornerShape(12.dp))
                                .clickable { onPlayTrack(track, musicState.recentTracks) }
                                .padding(8.dp)
                        ) {
                            AlbumArtThumb(imageUrl = track.imageUrl, sizeDp = 120, cornerDp = 8)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.textPrimary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (hasResume) "续播 ${MediaFileParser.formatDurationMs(track.playbackPositionMs)}" else track.artist,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasResume) tokens.accent else tokens.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (hasResume) {
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.fillMaxWidth().height(2.5.dp).clip(RoundedCornerShape(999.dp)),
                                    color = tokens.accent,
                                    trackColor = tokens.surfaceElevated
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6. Latest Albums / New Additions (/Items/Latest)
        val latestList = musicState.latestAlbums.ifEmpty { musicState.albums }
        if (latestList.isNotEmpty()) {
            item(key = "latest_header") {
                SectionHeaderRow(
                    title = if (musicState.selectedLibrary?.isAudiobook == true) "最新上架" else "新专速递",
                    subtitle = "Jellyfin 最新入库"
                )
            }
            item(key = "latest_row") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(latestList.take(14), key = { "latest_${it.id}" }) { album ->
                        Column(
                            modifier = Modifier
                                .width(124.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenAlbum(album) }
                        ) {
                            AlbumArtThumb(imageUrl = album.imageUrl, sizeDp = 124, cornerDp = 12)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = album.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textPrimary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = album.artist,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun DiscoverChartCard(
    chart: MusicChartSummary,
    onClick: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val compactMatchText = if (chart.trackCount > 0) {
        "已收录 ${chart.matchedCount}/${chart.trackCount}"
    } else {
        "已收录 ${chart.matchedCount}首"
    }
    Column(
        modifier = Modifier
            .width(256.dp)
            .clip(RoundedCornerShape(tokens.cardCorner))
            .background(tokens.surface)
            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("discover_chart_card_${chart.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AlbumArtThumb(imageUrl = chart.coverUrl, sizeDp = 54, cornerDp = 10)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = chart.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (chart.source.isNotBlank()) {
                        Text(
                            text = chart.source,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = tokens.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(5.dp))
                                .background(tokens.accentSoft)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = compactMatchText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = EmeraldReady,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        if (chart.previewTracks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                chart.previewTracks.take(3).forEachIndexed { idx, preview ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${preview.rank}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (idx == 0) tokens.accent else tokens.textMuted,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = preview.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = "- ${preview.artist}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            Text(
                text = "点击查看完整榜单 · 无损播放与一键补全",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Reusable Jellyfin Media Library Switcher (Music / Audiobooks / Custom Views).
 * Only displays real Jellyfin libraries (no synthetic "全部音频" view).
 */
@Composable
fun JellyfinLibrarySwitcherRow(
    libraries: List<JellyfinLibraryView>,
    selectedLibraryId: String?,
    onSelectLibrary: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    if (libraries.isEmpty()) return
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        libraries.forEach { lib ->
            LibraryChip(
                label = lib.name,
                badge = if (lib.isAudiobook) "有声书" else null,
                icon = if (lib.isAudiobook) Icons.AutoMirrored.Filled.LibraryBooks else Icons.Default.Album,
                selected = selectedLibraryId == lib.id,
                onClick = { onSelectLibrary(lib.id) },
                modifier = Modifier.testTag("jf_lib_${lib.id}")
            )
        }
    }
}

@Composable
private fun LibraryChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    badge: String? = null,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val containerColor = if (selected) tokens.accent else tokens.surface
    val borderColor = if (selected) tokens.accent else tokens.border
    val contentColor = if (selected) tokens.onAccent else tokens.textPrimary
    val iconColor = if (selected) tokens.onAccent else tokens.textSecondary

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .height(36.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1
            )
            if (!badge.isNullOrBlank()) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (selected) tokens.onAccent else tokens.secondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (selected) tokens.onAccent.copy(alpha = 0.2f) else tokens.secondarySoft)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    subtitle: String
) {
    val tokens = KtvTheme.tokens
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = tokens.textPrimary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textMuted
        )
    }
}

@Composable
private fun DiscoverPlaylistCard(
    playlist: JellyfinPlaylist,
    onClick: () -> Unit
) {
    val tokens = KtvTheme.tokens
    Column(
        modifier = Modifier
            .width(126.dp)
            .clip(RoundedCornerShape(tokens.cardCorner))
            .background(tokens.surface)
            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
            .clickable(onClick = onClick)
            .padding(8.dp)
            .testTag("discover_playlist_${playlist.id}")
    ) {
        Box(modifier = Modifier.size(110.dp)) {
            AlbumArtThumb(imageUrl = playlist.imageUrl, sizeDp = 110, cornerDp = 10)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Text(
                    text = "${playlist.songCount} 首",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            if (playlist.isSharedSection) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (!playlist.canEdit) {
                        tokens.error.copy(alpha = 0.88f)
                    } else {
                        tokens.secondary.copy(alpha = 0.88f)
                    },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (!playlist.canEdit) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "只读歌单",
                                tint = Color.White,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                        Text(
                            text = if (!playlist.canEdit) "只读" else if (playlist.isOwnedByCurrentUser) "我共享的" else "可编辑",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = playlist.name,
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = playlist.visibilityLabel,
            style = MaterialTheme.typography.labelSmall,
            color = if (!playlist.canEdit) tokens.error else tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

