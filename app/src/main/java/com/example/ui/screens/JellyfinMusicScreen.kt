package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinArtist
import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.MediaFileParser
import com.example.data.model.MediaListSortOption
import com.example.data.model.MediaListSorter
import com.example.data.model.MusicPlayMode
import com.example.data.network.SharedHttpClientPool
import com.example.ui.components.MediaRatingBadge
import com.example.ui.components.MediaSortSelectorChip
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonMagentaSoft
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MusicLibrarySection
import com.example.viewmodel.MusicUiState

/**
 * Pure Jellyfin Media Library Explorer (Music & Audiobooks):
 * - Media Library View Switcher (All / Music / Audiobooks)
 * - Live Search + Sub-tabs (全部曲目 | 专辑 | 歌单 | 我喜欢)
 * - Album & Playlist detail drill-down with "播放全部"
 * - Favorite heart sync + Audiobook resume timestamp badges
 */
@Composable
fun JellyfinMusicScreen(
    musicState: MusicUiState,
    jellyfinConfig: JellyfinConfig,
    onSelectLibrary: (String?) -> Unit = {},
    onSelectSection: (MusicLibrarySection) -> Unit = {},
    onToggleDisplayLayout: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onOpenSearchPopup: () -> Unit = {},
    onRefreshLibrary: () -> Unit,
    onSelectArtist: (JellyfinArtist?) -> Unit = {},
    onOpenArtistByName: (String) -> Unit = {},
    onSelectAlbum: (JellyfinAlbum?) -> Unit,
    onSelectPlaylist: (JellyfinPlaylist?) -> Unit = {},
    onPlayTrack: (JellyfinTrack, List<JellyfinTrack>) -> Unit,
    onAddToQueue: (JellyfinTrack) -> Unit,
    onToggleFavorite: (JellyfinTrack) -> Unit = {},
    onCreatePlaylist: () -> Unit = {},
    onAddToPlaylist: (JellyfinTrack) -> Unit = {},
    onRemoveFromPlaylist: (JellyfinPlaylist, JellyfinTrack) -> Unit = { _, _ -> },
    onDeletePlaylist: (JellyfinPlaylist) -> Unit = {},
    onLoadMoreTracks: () -> Unit = {},
    onLoadMoreAlbums: () -> Unit = {},
    onLoadMoreArtists: () -> Unit = {},
    onDrillDownSearchChange: (String) -> Unit = {},
    onSelectCollectionTrackSort: (MediaListSortOption) -> Unit = {},
    onSelectArtistAlbumSort: (MediaListSortOption) -> Unit = {},
    onSelectLibraryAlbumSort: (MediaListSortOption) -> Unit = {},
    onSelectLibraryArtistSort: (MediaListSortOption) -> Unit = {},
    onSelectFavoriteTrackSort: (MediaListSortOption) -> Unit = {},
    subscribedAlbumIds: Set<String> = emptySet(),
    unreadCountByAlbumId: Map<String, Int> = emptyMap(),
    onGoToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    var pendingDeletePlaylist by remember { mutableStateOf<JellyfinPlaylist?>(null) }

    val hasDrillDown = musicState.selectedAlbum != null ||
        musicState.selectedPlaylist != null ||
        musicState.selectedArtist != null

    BackHandler(enabled = hasDrillDown) {
        when {
            musicState.selectedAlbum != null -> onSelectAlbum(null)
            musicState.selectedPlaylist != null -> onSelectPlaylist(null)
            musicState.selectedArtist != null -> onSelectArtist(null)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .then(if (hasDrillDown) Modifier else Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            .testTag("jellyfin_music_screen")
    ) {
        if (!jellyfinConfig.isConfigured) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 28.dp)
                    .clip(RoundedCornerShape(tokens.cardCorner))
                    .background(tokens.surface)
                    .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.Headphones, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(10.dp))
                Text("接入 Jellyfin 个人媒体库", style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "在设置中填写 Jellyfin 服务器地址与账号或 API Key 后，即可切换音乐库/有声书库、浏览专辑歌单并直连播放。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )
                Spacer(Modifier.height(16.dp))
                OutlinedButton(
                    onClick = onGoToSettings,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("music_go_settings_btn")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("前往配置 Jellyfin")
                }
            }
            return
        }

        // Dedicated Unified Detail View for Album, Playlist, and Artist (Top Artwork + Info Header -> Songs List)
        if (hasDrillDown) {
            MediaCollectionDetailView(
                musicState = musicState,
                onBack = {
                    when {
                        musicState.selectedAlbum != null -> onSelectAlbum(null)
                        musicState.selectedPlaylist != null -> onSelectPlaylist(null)
                        musicState.selectedArtist != null -> onSelectArtist(null)
                    }
                },
                onSelectAlbum = { album -> onSelectAlbum(album) },
                onOpenArtistByName = onOpenArtistByName,
                onPlayTrack = onPlayTrack,
                onAddToQueue = onAddToQueue,
                onToggleFavorite = onToggleFavorite,
                onAddToPlaylist = onAddToPlaylist,
                onRemoveFromPlaylist = onRemoveFromPlaylist,
                onRequestDeletePlaylist = { pendingDeletePlaylist = it },
                onDrillDownSearchChange = onDrillDownSearchChange,
                onSelectCollectionTrackSort = onSelectCollectionTrackSort,
                onSelectArtistAlbumSort = onSelectArtistAlbumSort,
                onLoadMoreTracks = onLoadMoreTracks,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val isAudiobookLib = musicState.selectedLibrary?.let { lib ->
                lib.isAudiobook || lib.name.contains("书") || lib.name.contains("听")
            } == true

        // Scrollable Page Header Block (Active Search Filter + 4-Section Switcher for Music, Albums-only for Audiobooks)
        val topHeaderBlock: @Composable () -> Unit = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (musicState.searchQuery.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tokens.accentSoft)
                            .border(tokens.borderWidth, tokens.accent.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenSearchPopup)
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                            .testTag("music_active_search_chip"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp))
                            Text(
                                text = "搜索筛选：${musicState.searchQuery}",
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "清除搜索筛选", tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                if (!isAudiobookLib) {
                    // 4-Section Switcher: 专辑 | 歌手 | 歌单 | 喜欢 (No "全部曲目" tab)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.surfaceElevated)
                            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(12.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        MusicLibrarySection.entries.forEach { sec ->
                            val selected = musicState.librarySection == sec
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (selected) tokens.surface else Color.Transparent)
                                    .clickable { onSelectSection(sec) }
                                    .padding(vertical = 8.dp)
                                    .testTag("music_section_${sec.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = sec.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) tokens.textPrimary else tokens.textSecondary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }

        val activeSection = if (isAudiobookLib) MusicLibrarySection.ALBUMS else musicState.librarySection

        when (activeSection) {
            MusicLibrarySection.ARTISTS -> {
                JellyfinArtistsBrowser(
                    artists = musicState.artists,
                    totalCount = musicState.artistsTotalCount,
                    isLoading = musicState.isLoading,
                    isLoadingMore = musicState.isLoadingMoreArtists,
                    hasMore = musicState.hasMoreArtists,
                    onLoadMore = onLoadMoreArtists,
                    searchQuery = musicState.searchQuery,
                    layout = musicState.libraryDisplayLayout,
                    onToggleLayout = onToggleDisplayLayout,
                    sortOption = musicState.libraryArtistSort,
                    onSelectSort = onSelectLibraryArtistSort,
                    onSelectArtist = onSelectArtist,
                    topHeader = topHeaderBlock
                )
            }

            MusicLibrarySection.ALBUMS -> {
                JellyfinAlbumsBrowser(
                    albums = musicState.albums,
                    totalCount = musicState.albumsTotalCount,
                    isLoading = musicState.isLoading,
                    isLoadingMore = musicState.isLoadingMoreAlbums,
                    hasMore = musicState.hasMoreAlbums,
                    onLoadMore = onLoadMoreAlbums,
                    searchQuery = musicState.searchQuery,
                    layout = musicState.libraryDisplayLayout,
                    onToggleLayout = onToggleDisplayLayout,
                    sortOption = if (isAudiobookLib) null else musicState.libraryAlbumSort,
                    onSelectSort = if (isAudiobookLib) null else onSelectLibraryAlbumSort,
                    onSelectAlbum = onSelectAlbum,
                    subscribedAlbumIds = subscribedAlbumIds,
                    unreadCountByAlbumId = unreadCountByAlbumId,
                    topHeader = topHeaderBlock
                )
            }

            MusicLibrarySection.PLAYLISTS -> {
                val filteredPlaylists = remember(musicState.playlists, musicState.searchQuery) {
                    val q = musicState.searchQuery.trim()
                    if (q.isEmpty()) musicState.playlists
                    else musicState.playlists.filter {
                        it.name.contains(q, ignoreCase = true) || it.overview.contains(q, ignoreCase = true)
                    }
                }
                val myPlaylists = remember(filteredPlaylists) {
                    filteredPlaylists.filterNot { it.isSharedSection }
                }
                val sharedPlaylists = remember(filteredPlaylists) {
                    filteredPlaylists.filter { it.isSharedSection }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "page_top_header") { topHeaderBlock() }
                    item(key = "playlists_toolbar") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "我的歌单 (${myPlaylists.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Button(
                                onClick = onCreatePlaylist,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("library_create_playlist_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("新建歌单", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (myPlaylists.isEmpty()) {
                        item(key = "my_playlists_empty") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 22.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (musicState.searchQuery.isNotBlank()) "未找到匹配「${musicState.searchQuery}」的私有歌单"
                                    else "还没有私有歌单，点击右上角「新建歌单」即可创建",
                                    color = tokens.textSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    } else {
                        items(myPlaylists, key = { "my_${it.id}" }) { playlist ->
                            LibraryPlaylistRow(
                                playlist = playlist,
                                onSelect = { onSelectPlaylist(playlist) },
                                onRequestDelete = { pendingDeletePlaylist = playlist }
                            )
                        }
                    }

                    if (sharedPlaylists.isNotEmpty()) {
                        item(key = "shared_playlists_header") {
                            Text(
                                text = "共享歌单 (${sharedPlaylists.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                            )
                        }
                        items(sharedPlaylists, key = { "shared_${it.id}" }) { playlist ->
                            LibraryPlaylistRow(
                                playlist = playlist,
                                onSelect = { onSelectPlaylist(playlist) },
                                onRequestDelete = { pendingDeletePlaylist = playlist }
                            )
                        }
                    }
                }
            }

            MusicLibrarySection.FAVORITES -> {
                val displayTracks = remember(
                    musicState.favoriteTracks,
                    musicState.searchQuery,
                    musicState.favoriteTrackSort
                ) {
                    val q = musicState.searchQuery.trim()
                    val base = if (q.isEmpty()) musicState.favoriteTracks
                    else musicState.favoriteTracks.filter {
                        it.title.contains(q, ignoreCase = true) ||
                            it.artist.contains(q, ignoreCase = true) ||
                            it.album.contains(q, ignoreCase = true)
                    }
                    MediaListSorter.sortTracks(base, musicState.favoriteTrackSort)
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("music_tracks_list"),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    item(key = "page_top_header") { topHeaderBlock() }

                    if (displayTracks.isNotEmpty()) {
                        item(key = "favorites_sort_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { onPlayTrack(displayTracks.first(), displayTracks) }
                                        .padding(vertical = 6.dp, horizontal = 4.dp)
                                        .testTag("favorites_play_all_btn")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(tokens.accent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "播放全部喜欢",
                                            tint = tokens.onAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = "播放全部 (${displayTracks.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = tokens.textPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                MediaSortSelectorChip(
                                    selectedOption = musicState.favoriteTrackSort,
                                    options = listOf(MediaListSortOption.RATING, MediaListSortOption.NAME),
                                    onSelectOption = onSelectFavoriteTrackSort,
                                    testTag = "favorites_tracks_sort_btn"
                                )
                            }
                        }
                    }

                    if (musicState.isLoading && displayTracks.isEmpty()) {
                        item(key = "tracks_loading") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = tokens.accent)
                            }
                        }
                    } else if (displayTracks.isEmpty()) {
                        item(key = "tracks_empty") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (musicState.searchQuery.isNotBlank()) "未在喜欢的曲目中找到「${musicState.searchQuery}」"
                                    else "还没有红心喜欢的曲目，点击歌曲右侧爱心即可收藏",
                                    color = tokens.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    } else {
                        items(displayTracks, key = { "FAVORITES_${it.id}" }) { track ->
                            val isPlayingTrack = musicState.currentTrack?.id == track.id
                            val hasResume = track.playbackPositionMs > 3_000L
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isPlayingTrack) NeonMagentaSoft.copy(alpha = 0.5f) else Color.Transparent)
                                    .clickable { onPlayTrack(track, displayTracks) }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AlbumArtThumb(imageUrl = track.imageUrl, sizeDp = 42, cornerDp = 8)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (isPlayingTrack) {
                                            Icon(Icons.Default.GraphicEq, contentDescription = "正在播放", tint = NeonMagenta, modifier = Modifier.size(15.dp))
                                        }
                                        Text(
                                            text = track.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (isPlayingTrack) NeonMagenta else TextPrimary,
                                            fontWeight = if (isPlayingTrack) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        MediaRatingBadge(rating = track.communityRating)
                                        if (track.isAudiobook) {
                                            Text(
                                                text = "有声书",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.secondary,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(tokens.secondarySoft)
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                        if (hasResume) {
                                            Text(
                                                text = "续播 ${MediaFileParser.formatDurationMs(track.playbackPositionMs)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.accent
                                            )
                                        }
                                        Text(
                                            text = listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                val shortCodec = MediaFileParser.formatShortContainer(track.container, preferAudio = true)
                                if (shortCodec != null) {
                                    Text(
                                        text = shortCodec,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(ElectricCyan.copy(alpha = 0.12f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = MediaFileParser.formatDurationMs(track.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                IconButton(onClick = { onToggleFavorite(track) }) {
                                    Icon(
                                        imageVector = if (track.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = if (track.isFavorite) "取消喜欢" else "喜欢",
                                        tint = if (track.isFavorite) NeonMagenta else TextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onAddToPlaylist(track) },
                                    modifier = Modifier.testTag("music_add_playlist_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "加入歌单", tint = TextSecondary, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { onAddToQueue(track) }, modifier = Modifier.testTag("music_add_queue_btn")) {
                                    Icon(Icons.Default.Add, contentDescription = "加入播放列表", tint = TextSecondary, modifier = Modifier.size(20.dp))
                                }
                            }
                            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.45f), thickness = 0.5.dp)
                        }
                    }
                }
            }
        }
        }
    }

    pendingDeletePlaylist?.let { pl ->
        AlertDialog(
            onDismissRequest = { pendingDeletePlaylist = null },
            title = { Text("删除歌单") },
            text = { Text("确认从 Jellyfin 服务器永久删除歌单「${pl.name}」吗？（不会删除原始音频文件）") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePlaylist(pl)
                        pendingDeletePlaylist = null
                    }
                ) { Text("确认删除", color = ErrorCrimson, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePlaylist = null }) { Text("取消") }
            }
        )
    }
}

@Composable
fun MusicQueueScreen(
    musicState: MusicUiState,
    onPlayIndex: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onCyclePlayMode: () -> Unit,
    onClearQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("music_queue_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ObsidianSurface)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("当前播放列表 (${musicState.queue.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text("Jellyfin 无损直连播放", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            Surface(
                onClick = onCyclePlayMode,
                shape = RoundedCornerShape(999.dp),
                color = ObsidianSurfaceElevated
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = when (musicState.playMode) {
                            MusicPlayMode.LOOP_ALL -> Icons.Default.Repeat
                            MusicPlayMode.SHUFFLE -> Icons.Default.Shuffle
                            MusicPlayMode.LOOP_ONE -> Icons.Default.RepeatOne
                        },
                        contentDescription = "切换播放模式",
                        tint = NeonMagenta,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(musicState.playMode.label, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                }
            }
            if (musicState.queue.isNotEmpty()) {
                IconButton(onClick = onClearQueue) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "清空列表", tint = ErrorCrimson)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (musicState.queue.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("当前播放列表为空，去发现或媒体库选一首吧", color = TextSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                itemsIndexed(musicState.queue, key = { idx, t -> "${idx}_${t.id}" }) { idx, track ->
                    val isCurrent = idx == musicState.currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isCurrent) NeonMagentaSoft.copy(alpha = 0.55f) else Color.Transparent)
                            .clickable { onPlayIndex(idx) }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AlbumArtThumb(imageUrl = track.imageUrl, sizeDp = 40, cornerDp = 8)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isCurrent) NeonMagenta else TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1
                            )
                        }
                        IconButton(onClick = { onRemoveIndex(idx) }) {
                            Icon(Icons.Default.Delete, contentDescription = "移除", tint = TextMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                    HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.45f), thickness = 0.5.dp)
                }
            }
        }
    }
}

@Composable
fun AlbumArtThumb(
    imageUrl: String?,
    sizeDp: Int,
    cornerDp: Int = 8,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(cornerDp.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(ObsidianSurfaceElevated, ObsidianSurface)
                )
            )
            .border(0.5.dp, ObsidianBorder, RoundedCornerShape(cornerDp.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size((sizeDp * 0.42f).dp)
        )
        if (!imageUrl.isNullOrBlank()) {
            val context = LocalContext.current
            val targetPx = with(LocalDensity.current) { sizeDp.dp.roundToPx().coerceIn(48, 512) }
            val imageRequest = remember(imageUrl, targetPx, context) {
                val baseKey = SharedHttpClientPool.stableImageCacheKey(imageUrl)
                ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(targetPx, targetPx)
                    .precision(Precision.INEXACT)
                    .memoryCacheKey("$baseKey#$targetPx")
                    .diskCacheKey(baseKey)
                    .crossfade(120)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = "专辑封面",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun LibraryPlaylistRow(
    playlist: JellyfinPlaylist,
    onSelect: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val tokens = KtvTheme.tokens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.cardCorner))
            .background(tokens.surface)
            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("library_playlist_${playlist.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArtThumb(imageUrl = playlist.imageUrl, sizeDp = 48, cornerDp = 10)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = when {
                        !playlist.canEdit -> tokens.error.copy(alpha = 0.14f)
                        playlist.isSharedSection -> tokens.secondarySoft
                        else -> tokens.accentSoft
                    }
                ) {
                    Text(
                        text = playlist.visibilityLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            !playlist.canEdit -> tokens.error
                            playlist.isSharedSection -> tokens.secondary
                            else -> tokens.accent
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            val subtitle = buildString {
                append("${playlist.songCount} 首曲目")
                if (playlist.overview.isNotBlank()) {
                    append(" · ")
                    append(playlist.overview)
                } else if (!playlist.canEdit) {
                    append(" · 无编辑权限，仅可播放")
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (playlist.canDelete) {
            IconButton(
                onClick = onRequestDelete,
                modifier = Modifier.testTag("delete_playlist_${playlist.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "删除歌单",
                    tint = tokens.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else if (!playlist.canEdit) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "只读共享歌单",
                    tint = tokens.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

