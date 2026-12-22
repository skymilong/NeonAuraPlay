package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChartBridgeConfig
import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinTrack
import com.example.data.model.MediaFileParser
import com.example.data.model.MusicCacheUiState
import com.example.data.model.SubscriptionHubUiState
import com.example.data.model.SubscriptionUpdateItem
import com.example.ui.components.OfflineCachedTracksSection
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import com.example.viewmodel.MusicUiState

/**
 * Scheme B — Tab 1 ("首页") for Audiobook & Podcast Libraries:
 * - Clean daily listening hub (inspired by Audiobookshelf):
 *   1. Offline playable section (only when offline)
 *   2. Continue Listening (resumable audiobooks / recent episodes with progress bar)
 *   3. Latest Updates (music-bridge subscription updates when configured, else Jellyfin newest episodes)
 *   4. Quick preview rows for Podcasts ("精选播客") and Audiobooks ("有声书架") linking to Tab 2 & Tab 3
 */
@Composable
fun AudiobookHomeScreen(
    musicState: MusicUiState,
    jellyfinConfig: JellyfinConfig,
    chartBridgeConfig: ChartBridgeConfig,
    subscriptionState: SubscriptionHubUiState,
    musicCacheState: MusicCacheUiState,
    onPlayTrack: (JellyfinTrack, List<JellyfinTrack>) -> Unit,
    onPlaySubscriptionUpdate: (SubscriptionUpdateItem) -> Unit,
    onOpenSubscriptionUpdates: () -> Unit,
    onMarkAllSubscriptionsRead: () -> Unit,
    onOpenAlbum: (JellyfinAlbum) -> Unit,
    onGoToPodcastsTab: () -> Unit,
    onGoToAudiobooksTab: () -> Unit,
    onPlayOfflineCachedTrack: (JellyfinTrack) -> Unit,
    onPlayAllOfflineCached: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val podcastAlbums = remember(musicState.albums) { musicState.albums.filter { it.isPodcast } }
    val bookAlbums = remember(musicState.albums) { musicState.albums.filterNot { it.isPodcast } }

    // Continue listening: prioritize tracks with active playback progress, then recent plays
    val continueTracks = remember(musicState.recentTracks, musicState.currentTrack) {
        val list = LinkedHashMap<String, JellyfinTrack>()
        musicState.recentTracks
            .sortedByDescending { it.playbackPositionMs > 3_000L }
            .forEach { list[it.id] = it }
        musicState.currentTrack?.let { cur ->
            if (!cur.isChartPreview && cur.id !in list) {
                list[cur.id] = cur
            }
        }
        list.values.take(6)
    }

    val useBridgeUpdates = chartBridgeConfig.isConfigured && subscriptionState.updates.isNotEmpty()
    val fallbackLatestEpisodes = remember(musicState.tracks) {
        // Prefer podcast episodes first, then other recent audiobook tracks
        val podcasts = musicState.tracks.filter { it.isPodcast }
        if (podcasts.isNotEmpty()) podcasts.take(6) else musicState.tracks.take(6)
    }
    val subscribedIds = if (chartBridgeConfig.isConfigured) subscriptionState.subscribedAlbumIds else emptySet()
    val unreadByAlbum = if (chartBridgeConfig.isConfigured) subscriptionState.unreadCountByAlbumId else emptyMap()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("audiobook_home_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        if (musicState.isOfflineFallback) {
            item(key = "audiobook_home_offline") {
                OfflineCachedTracksSection(
                    musicCacheState = musicCacheState,
                    currentTrackId = musicState.currentTrack?.id,
                    onPlayTrack = onPlayOfflineCachedTrack,
                    onPlayAll = onPlayAllOfflineCached
                )
            }
        }

        // 1. Continue Listening
        if (continueTracks.isNotEmpty()) {
            item(key = "audiobook_continue_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AudiobookSectionHeader(
                        title = "继续收听",
                        subtitle = "${continueTracks.size} 条进度",
                        actionLabel = null,
                        onAction = null
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(continueTracks, key = { it.id }) { track ->
                            val isPlaying = musicState.currentTrack?.id == track.id
                            ContinueListeningCard(
                                track = track,
                                isPlaying = isPlaying,
                                onClick = { onPlayTrack(track, continueTracks) }
                            )
                        }
                    }
                }
            }
        }

        // 2. Latest Updates (music-bridge subscriptions when configured, else Jellyfin latest episodes)
        if (useBridgeUpdates || fallbackLatestEpisodes.isNotEmpty()) {
            item(key = "audiobook_latest_updates_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (useBridgeUpdates) "最新更新" else "近期新集",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                            if (useBridgeUpdates && subscriptionState.unreadCount > 0) {
                                Text(
                                    text = "${subscriptionState.unreadCount} 未听",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(ErrorCrimson)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (useBridgeUpdates) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (subscriptionState.unreadCount > 0) {
                                    TextButton(
                                        onClick = onMarkAllSubscriptionsRead,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("audiobook_home_mark_all_read_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DoneAll,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text("全部已读", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                TextButton(
                                    onClick = onOpenSubscriptionUpdates,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("audiobook_home_all_updates_btn")
                                ) {
                                    Text("全部", style = MaterialTheme.typography.labelMedium)
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(tokens.cardCorner))
                            .background(tokens.surface)
                            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                    ) {
                        if (useBridgeUpdates) {
                            val shown = subscriptionState.updates.take(6)
                            shown.forEachIndexed { idx, update ->
                                val isCurrent = musicState.currentTrack?.id == update.itemId
                                val imageUrl = remember(update.itemId, update.albumId, update.primaryImageTag, jellyfinConfig.serverUrl, jellyfinConfig.apiKey) {
                                    buildSubscriptionImageUrl(jellyfinConfig, update)
                                }
                                HomeEpisodeUpdateRow(
                                    title = update.title,
                                    subtitle = buildString {
                                        append(update.albumName)
                                        if (update.durationSec > 0) {
                                            append(" · ")
                                            append(MediaFileParser.formatDurationMs(update.durationSec * 1000L))
                                        }
                                    },
                                    imageUrl = imageUrl,
                                    hasLyrics = update.hasLyrics,
                                    isUnread = update.isUnread,
                                    isPlaying = isCurrent,
                                    onClick = { onPlaySubscriptionUpdate(update) },
                                    testTag = "home_update_ep_${update.itemId}"
                                )
                                if (idx < shown.lastIndex) {
                                    HorizontalDivider(
                                        color = tokens.border.copy(alpha = 0.45f),
                                        thickness = 0.5.dp,
                                        modifier = Modifier.padding(start = 66.dp, end = 12.dp)
                                    )
                                }
                            }
                        } else {
                            fallbackLatestEpisodes.forEachIndexed { idx, track ->
                                val isCurrent = musicState.currentTrack?.id == track.id
                                HomeEpisodeUpdateRow(
                                    title = track.title,
                                    subtitle = buildString {
                                        append(track.album.ifBlank { track.artist })
                                        if (track.durationMs > 0L) {
                                            append(" · ")
                                            append(MediaFileParser.formatDurationMs(track.durationMs))
                                        }
                                    },
                                    imageUrl = track.imageUrl,
                                    hasLyrics = track.hasLyrics,
                                    isUnread = false,
                                    isPlaying = isCurrent,
                                    onClick = { onPlayTrack(track, fallbackLatestEpisodes) },
                                    testTag = "home_latest_ep_${track.id}"
                                )
                                if (idx < fallbackLatestEpisodes.lastIndex) {
                                    HorizontalDivider(
                                        color = tokens.border.copy(alpha = 0.45f),
                                        thickness = 0.5.dp,
                                        modifier = Modifier.padding(start = 66.dp, end = 12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Podcasts Preview
        if (podcastAlbums.isNotEmpty()) {
            item(key = "audiobook_home_podcasts_preview") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AudiobookSectionHeader(
                        title = "精选播客",
                        subtitle = "${podcastAlbums.size} 档节目",
                        actionLabel = "全部",
                        onAction = onGoToPodcastsTab,
                        actionTestTag = "home_go_podcasts_tab_btn"
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(podcastAlbums.take(10), key = { it.id }) { album ->
                            AudiobookMiniAlbumCard(
                                album = album,
                                isSubscribed = album.id in subscribedIds,
                                unreadCount = unreadByAlbum[album.id] ?: 0,
                                badgeLabel = album.podcastSubGenres.firstOrNull(),
                                onClick = { onOpenAlbum(album) }
                            )
                        }
                    }
                }
            }
        }

        // 4. Audiobooks Shelf Preview
        if (bookAlbums.isNotEmpty()) {
            item(key = "audiobook_home_books_preview") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AudiobookSectionHeader(
                        title = "有声书架",
                        subtitle = "${bookAlbums.size} 部作品",
                        actionLabel = "全部",
                        onAction = onGoToAudiobooksTab,
                        actionTestTag = "home_go_audiobooks_tab_btn"
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(bookAlbums.take(10), key = { it.id }) { album ->
                            AudiobookMiniAlbumCard(
                                album = album,
                                isSubscribed = album.id in subscribedIds,
                                unreadCount = unreadByAlbum[album.id] ?: 0,
                                badgeLabel = null,
                                onClick = { onOpenAlbum(album) }
                            )
                        }
                    }
                }
            }
        }

        if (continueTracks.isEmpty() && !useBridgeUpdates && fallbackLatestEpisodes.isEmpty() && podcastAlbums.isEmpty() && bookAlbums.isEmpty()) {
            item(key = "audiobook_home_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (musicState.isLoading) "正在加载播客与有声书..." else "当前媒体库暂无可展示的播客或有声书",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }
        }
    }
}

/**
 * Scheme B — Tab 2 ("播客") for Audiobook & Podcast Libraries:
 * - Exclusively displays albums tagged with `podcast` (in Jellyfin Tags or Genres)
 * - Auto-builds sub-genre filter chips (e.g. 全部 / 新闻播客 / 英语播客) from live Jellyfin metadata
 */
@Composable
fun PodcastCatalogScreen(
    musicState: MusicUiState,
    chartBridgeConfig: ChartBridgeConfig,
    subscriptionState: SubscriptionHubUiState,
    onToggleDisplayLayout: () -> Unit,
    onOpenAlbum: (JellyfinAlbum) -> Unit,
    onLoadMoreAlbums: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val podcastAlbums = remember(musicState.albums) { musicState.albums.filter { it.isPodcast } }
    val subGenres = remember(podcastAlbums) {
        podcastAlbums.flatMap { it.podcastSubGenres }.distinct()
    }
    var selectedGenre by remember { mutableStateOf<String?>(null) }
    val activeGenre = selectedGenre?.takeIf { it in subGenres }
    val filteredAlbums = remember(podcastAlbums, activeGenre) {
        if (activeGenre == null) podcastAlbums
        else podcastAlbums.filter { album ->
            album.podcastSubGenres.any { it.equals(activeGenre, ignoreCase = true) }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("podcast_catalog_screen")
    ) {
        if (!musicState.isLoading && podcastAlbums.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(tokens.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Podcasts,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "暂无播客节目",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "在 Jellyfin 中为专辑添加 Genres=podcast 或 Tags=podcast 后，将自动归类到这里。",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
        } else {
            JellyfinAlbumsBrowser(
                albums = filteredAlbums,
                totalCount = filteredAlbums.size,
                isLoading = musicState.isLoading,
                isLoadingMore = musicState.isLoadingMoreAlbums,
                hasMore = musicState.hasMoreAlbums && activeGenre == null,
                onLoadMore = onLoadMoreAlbums,
                searchQuery = "",
                layout = musicState.libraryDisplayLayout,
                onToggleLayout = onToggleDisplayLayout,
                onSelectAlbum = onOpenAlbum,
                subscribedAlbumIds = if (chartBridgeConfig.isConfigured) subscriptionState.subscribedAlbumIds else emptySet(),
                unreadCountByAlbumId = if (chartBridgeConfig.isConfigured) subscriptionState.unreadCountByAlbumId else emptyMap(),
                headerTitleOverride = activeGenre ?: "播客节目",
                trackCountUnit = "集",
                albumUnitLabel = "档播客",
                topHeader = if (subGenres.isNotEmpty()) {
                    {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("podcast_genre_filter_row"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            item(key = "genre_all") {
                                FilterChip(
                                    selected = activeGenre == null,
                                    onClick = { selectedGenre = null },
                                    shape = RoundedCornerShape(999.dp),
                                    label = { Text("全部 (${podcastAlbums.size})", maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = tokens.surface,
                                        labelColor = tokens.textSecondary,
                                        selectedContainerColor = tokens.accentSoft,
                                        selectedLabelColor = tokens.accent
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = activeGenre == null,
                                        borderColor = tokens.border,
                                        selectedBorderColor = tokens.accent.copy(alpha = 0.35f),
                                        borderWidth = tokens.borderWidth,
                                        selectedBorderWidth = tokens.borderWidth
                                    ),
                                    modifier = Modifier.testTag("podcast_genre_chip_all")
                                )
                            }
                            items(subGenres, key = { it }) { genre ->
                                val count = podcastAlbums.count { alb ->
                                    alb.podcastSubGenres.any { it.equals(genre, ignoreCase = true) }
                                }
                                val isSelected = activeGenre == genre
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedGenre = if (isSelected) null else genre },
                                    shape = RoundedCornerShape(999.dp),
                                    label = { Text("$genre ($count)", maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = tokens.surface,
                                        labelColor = tokens.textSecondary,
                                        selectedContainerColor = tokens.accentSoft,
                                        selectedLabelColor = tokens.accent
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = tokens.border,
                                        selectedBorderColor = tokens.accent.copy(alpha = 0.35f),
                                        borderWidth = tokens.borderWidth,
                                        selectedBorderWidth = tokens.borderWidth
                                    ),
                                    modifier = Modifier.testTag("podcast_genre_chip_$genre")
                                )
                            }
                        }
                    }
                } else {
                    null
                }
            )
        }
    }
}

/**
 * Scheme B — Tab 3 ("有声书") for Audiobook & Podcast Libraries:
 * - Exclusively displays non-podcast audiobook series (default ascending chapter playback)
 */
@Composable
fun AudiobookShelfScreen(
    musicState: MusicUiState,
    chartBridgeConfig: ChartBridgeConfig,
    subscriptionState: SubscriptionHubUiState,
    onToggleDisplayLayout: () -> Unit,
    onOpenAlbum: (JellyfinAlbum) -> Unit,
    onLoadMoreAlbums: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val bookAlbums = remember(musicState.albums) { musicState.albums.filterNot { it.isPodcast } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("audiobook_shelf_screen")
    ) {
        if (!musicState.isLoading && bookAlbums.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(tokens.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "暂无有声书",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "普通有声书专辑将集中展示在这里，与播客节目清晰隔离。",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
        } else {
            JellyfinAlbumsBrowser(
                albums = bookAlbums,
                totalCount = bookAlbums.size,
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
                headerTitleOverride = "有声书架",
                trackCountUnit = "集",
                albumUnitLabel = "部有声书"
            )
        }
    }
}

@Composable
private fun AudiobookSectionHeader(
    title: String,
    subtitle: String?,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    actionTestTag: String? = null
) {
    val tokens = KtvTheme.tokens
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
            }
        }
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ContinueListeningCard(
    track: JellyfinTrack,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val progress = remember(track.playbackPositionMs, track.durationMs) {
        if (track.durationMs > 0L && track.playbackPositionMs > 0L) {
            (track.playbackPositionMs.toFloat() / track.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(tokens.cardCorner),
        color = if (isPlaying) tokens.accentSoft.copy(alpha = 0.55f) else tokens.surface,
        border = BorderStroke(
            width = tokens.borderWidth,
            color = if (isPlaying) tokens.accent.copy(alpha = 0.5f) else tokens.border
        ),
        modifier = Modifier
            .width(248.dp)
            .testTag("audiobook_continue_card_${track.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AlbumArtThumb(imageUrl = track.imageUrl, sizeDp = 48, cornerDp = 10)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isPlaying) tokens.accent else tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.album.ifBlank { track.artist },
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(tokens.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.GraphicEq else Icons.Default.PlayArrow,
                        contentDescription = "继续播放",
                        tint = tokens.onAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (progress > 0f) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = tokens.accent,
                        trackColor = tokens.border.copy(alpha = 0.5f)
                    )
                    Text(
                        text = "已播 ${MediaFileParser.formatDurationMs(track.playbackPositionMs)} / ${MediaFileParser.formatDurationMs(track.durationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                        maxLines = 1
                    )
                }
            } else if (track.durationMs > 0L) {
                Text(
                    text = "时长 ${MediaFileParser.formatDurationMs(track.durationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun HomeEpisodeUpdateRow(
    title: String,
    subtitle: String,
    imageUrl: String?,
    hasLyrics: Boolean,
    isUnread: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val tokens = KtvTheme.tokens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isPlaying) tokens.accentSoft.copy(alpha = 0.32f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box {
            AlbumArtThumb(imageUrl = imageUrl, sizeDp = 44, cornerDp = 9)
            if (isUnread) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(ErrorCrimson)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isPlaying || isUnread) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isPlaying) tokens.accent else tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (hasLyrics) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(tokens.accentSoft)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Subtitles,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "台词",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
        Icon(
            imageVector = if (isPlaying) Icons.Default.GraphicEq else Icons.Default.PlayArrow,
            contentDescription = "播放单集",
            tint = if (isPlaying) tokens.accent else tokens.textSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun AudiobookMiniAlbumCard(
    album: JellyfinAlbum,
    isSubscribed: Boolean,
    unreadCount: Int,
    badgeLabel: String?,
    onClick: () -> Unit
) {
    val tokens = KtvTheme.tokens
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(tokens.cardCorner),
        color = tokens.surface,
        border = BorderStroke(tokens.borderWidth, tokens.border),
        modifier = Modifier
            .width(136.dp)
            .testTag("audiobook_mini_album_${album.id}")
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(modifier = Modifier.fillMaxWidth()) {
                AlbumArtThumb(imageUrl = album.imageUrl, sizeDp = 120, cornerDp = 10)
                if (unreadCount > 0) {
                    Text(
                        text = "${unreadCount}新",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(ErrorCrimson)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                } else if (isSubscribed) {
                    Text(
                        text = "已订阅",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = tokens.onAccent,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(tokens.accent.copy(alpha = 0.88f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (album.songCount > 0) {
                    Text(
                        text = "${album.songCount} 集",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = album.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = badgeLabel?.takeIf { it.isNotBlank() } ?: album.artist,
                style = MaterialTheme.typography.labelSmall,
                color = if (!badgeLabel.isNullOrBlank()) tokens.accent else tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun buildSubscriptionImageUrl(
    cfg: JellyfinConfig,
    update: SubscriptionUpdateItem
): String? {
    val base = cfg.serverUrl.trim().trimEnd('/')
    if (base.isBlank()) return null
    val targetId = update.itemId.ifBlank { update.albumId }
    if (targetId.isBlank()) return null
    val tagPart = update.primaryImageTag?.takeIf { it.isNotBlank() }?.let { "&tag=$it" }.orEmpty()
    val keyPart = cfg.apiKey.takeIf { it.isNotBlank() }?.let { "&api_key=$it" }.orEmpty()
    return "$base/Items/$targetId/Images/Primary?maxWidth=240$tagPart$keyPart"
}
