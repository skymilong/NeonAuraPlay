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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.MediaFileParser
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonMagentaSoft
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MusicUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/**
 * Unified Media Detail View for Album, Playlist, and Artist:
 * - Top section: Visual Hero Card (large cover / circular portrait + title + metadata + expandable overview + Play All / Shuffle)
 * - Middle section (optional): Inline search filter & Artist's albums strip
 * - Bottom section: Clean numbered track list with infinite pagination and quick actions
 */
@Composable
internal fun MediaCollectionDetailView(
    musicState: MusicUiState,
    onBack: () -> Unit,
    onSelectAlbum: (JellyfinAlbum) -> Unit,
    onPlayTrack: (JellyfinTrack, List<JellyfinTrack>) -> Unit,
    onAddToQueue: (JellyfinTrack) -> Unit,
    onToggleFavorite: (JellyfinTrack) -> Unit,
    onAddToPlaylist: (JellyfinTrack) -> Unit,
    onRemoveFromPlaylist: (JellyfinPlaylist, JellyfinTrack) -> Unit,
    onRequestDeletePlaylist: (JellyfinPlaylist) -> Unit,
    onDrillDownSearchChange: (String) -> Unit,
    onLoadMoreTracks: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val selectedAlbum = musicState.selectedAlbum
    val selectedPlaylist = musicState.selectedPlaylist
    val selectedArtist = musicState.selectedArtist

    val isArtistDetail = selectedArtist != null && selectedAlbum == null && selectedPlaylist == null
    val isPlaylistDetail = selectedPlaylist != null && selectedAlbum == null

    val typeBadge = when {
        selectedAlbum != null -> "专辑"
        selectedPlaylist != null -> "歌单"
        else -> "歌手"
    }
    val title = when {
        selectedAlbum != null -> selectedAlbum.name
        selectedPlaylist != null -> selectedPlaylist.name
        else -> selectedArtist?.name.orEmpty()
    }
    val artworkUrl = when {
        selectedAlbum != null -> selectedAlbum.imageUrl
        selectedPlaylist != null -> selectedPlaylist.imageUrl
        else -> selectedArtist?.imageUrl
    }
    val overview = when {
        selectedAlbum != null -> selectedAlbum.overview
        selectedPlaylist != null -> selectedPlaylist.overview
        else -> selectedArtist?.overview.orEmpty()
    }
    val totalTrackCount = maxOf(musicState.tracks.size, musicState.tracksTotalCount)
    val trackCountText = if (musicState.hasMoreTracks && totalTrackCount > musicState.tracks.size) {
        "已加载 ${musicState.tracks.size} / $totalTrackCount 首"
    } else {
        "$totalTrackCount 首歌曲"
    }
    val subtitlePrimary = when {
        selectedAlbum != null -> listOfNotNull(
            selectedAlbum.artist.takeIf { it.isNotBlank() },
            selectedAlbum.year?.toString()
        ).joinToString(" · ")
        selectedPlaylist != null -> when {
            !selectedPlaylist.isOwnedByCurrentUser && selectedPlaylist.canEdit -> "共享歌单 · 可编辑"
            !selectedPlaylist.isOwnedByCurrentUser -> "共享歌单 · 只读（无编辑权限）"
            selectedPlaylist.isPublic -> "我创建的共享歌单"
            else -> "我的私有歌单"
        }
        selectedArtist != null -> {
            val albumCnt = musicState.selectedArtistAlbums.size.takeIf { it > 0 } ?: selectedArtist.albumCount
            if (albumCnt > 0) "$albumCnt 张专辑 · $trackCountText" else trackCountText
        }
        else -> ""
    }
    val subtitleSecondary = when {
        selectedAlbum != null -> trackCountText
        selectedPlaylist != null -> trackCountText
        else -> ""
    }

    val filteredTracks = remember(musicState.tracks, musicState.drillDownSearchQuery, isPlaylistDetail) {
        val q = musicState.drillDownSearchQuery.trim()
        if (!isPlaylistDetail || q.isEmpty()) {
            musicState.tracks
        } else {
            musicState.tracks.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            }
        }
    }

    var isOverviewExpanded by remember(title) { mutableStateOf(false) }
    var showInlineSearch by remember(title) { mutableStateOf(musicState.drillDownSearchQuery.isNotBlank()) }
    val listState = rememberLazyListState()

    if (musicState.hasMoreTracks && !musicState.isLoadingMoreTracks) {
        LaunchedEffect(listState, filteredTracks.size, musicState.hasMoreTracks, musicState.isLoadingMoreTracks) {
            snapshotFlow {
                val info = listState.layoutInfo
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                lastVisible to info.totalItemsCount
            }
                .distinctUntilChanged()
                .filter { (lastVisible, total) -> total > 0 && lastVisible >= total - 10 }
                .collect { onLoadMoreTracks() }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("media_collection_detail_screen"),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // 1. Unified Hero Media Info Header (Cover Art + Title + Metadata + Overview + Play Actions)
        item(key = "detail_hero_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(tokens.cardCorner))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                tokens.accent.copy(alpha = 0.16f),
                                tokens.surface
                            )
                        )
                    )
                    .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                    .padding(bottom = 14.dp)
            ) {
                // Top navigation row inside detail page
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("music_drilldown_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "返回",
                                tint = tokens.textPrimary
                            )
                        }
                        Text(
                            text = "${typeBadge}详情",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.textSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (showInlineSearch && musicState.drillDownSearchQuery.isNotEmpty()) {
                                    onDrillDownSearchChange("")
                                }
                                showInlineSearch = !showInlineSearch
                            },
                            modifier = Modifier.testTag("detail_toggle_search_btn")
                        ) {
                            Icon(
                                imageVector = if (showInlineSearch) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = if (showInlineSearch) "关闭歌单内搜索" else "搜索列表内歌曲",
                                tint = if (showInlineSearch) tokens.accent else tokens.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (selectedPlaylist != null && selectedPlaylist.canDelete) {
                            IconButton(
                                onClick = { onRequestDeletePlaylist(selectedPlaylist) },
                                modifier = Modifier.testTag("music_delete_current_playlist_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "删除歌单",
                                    tint = ErrorCrimson,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Cover Art + Media Information Block
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DetailHeroArtwork(
                        imageUrl = artworkUrl,
                        isArtist = isArtistDetail,
                        isPlaylist = isPlaylistDetail
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(tokens.accentSoft)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = typeBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (subtitlePrimary.isNotBlank()) {
                            Text(
                                text = subtitlePrimary,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (subtitleSecondary.isNotBlank()) {
                            Text(
                                text = subtitleSecondary,
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textMuted,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Optional Overview / Bio text (real Jellyfin Overview when available)
                if (overview.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isOverviewExpanded = !isOverviewExpanded }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = overview,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary,
                            maxLines = if (isOverviewExpanded) 12 else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (overview.length > 56) {
                            Text(
                                text = if (isOverviewExpanded) "收起简介" else "展开简介",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accent,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }

                // Primary Actions: Play All & Shuffle
                if (filteredTracks.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onPlayTrack(filteredTracks.first(), filteredTracks) },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.onAccent
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_play_all_btn")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "播放全部 (${filteredTracks.size})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val shuffled = filteredTracks.shuffled()
                                if (shuffled.isNotEmpty()) {
                                    onPlayTrack(shuffled.first(), shuffled)
                                }
                            },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("detail_shuffle_play_btn")
                        ) {
                            Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("随机播放", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // 2. Optional Inline Search Input
        if (showInlineSearch || musicState.drillDownSearchQuery.isNotBlank()) {
            item(key = "detail_inline_search") {
                OutlinedTextField(
                    value = musicState.drillDownSearchQuery,
                    onValueChange = onDrillDownSearchChange,
                    placeholder = {
                        Text(
                            text = "在当前${typeBadge}内筛选歌曲...",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (musicState.drillDownSearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onDrillDownSearchChange("") },
                                modifier = Modifier.testTag("music_drilldown_search_clear_btn")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "清空搜索", tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(tokens.inputCorner),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.border,
                        focusedContainerColor = tokens.surface,
                        unfocusedContainerColor = tokens.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("music_drilldown_search_input")
                )
            }
        }

        // 3. Artist Detail: Albums Strip above Songs List
        if (isArtistDetail && musicState.selectedArtistAlbums.isNotEmpty()) {
            item(key = "artist_albums_strip") {
                ArtistAlbumsStrip(
                    albums = musicState.selectedArtistAlbums,
                    onSelectAlbum = onSelectAlbum
                )
            }
        }

        // 4. Songs List Section Title
        item(key = "detail_songs_section_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isArtistDetail) "热门歌曲 ($totalTrackCount)" else "歌曲列表 ($totalTrackCount)",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                if (musicState.hasMoreTracks) {
                    Text(
                        text = "已加载 ${filteredTracks.size} 首",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                }
            }
        }

        // 5. Songs List Content
        if (musicState.isLoading && filteredTracks.isEmpty()) {
            item(key = "detail_tracks_loading") {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = tokens.accent)
                }
            }
        } else if (filteredTracks.isEmpty()) {
            item(key = "detail_tracks_empty") {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (musicState.drillDownSearchQuery.isNotBlank()) {
                            "未找到包含「${musicState.drillDownSearchQuery}」的歌曲"
                        } else {
                            "当前${typeBadge}暂无歌曲"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }
        } else {
            itemsIndexed(filteredTracks, key = { _, track -> "detail_track_${track.id}" }) { index, track ->
                val isPlayingTrack = musicState.currentTrack?.id == track.id
                val hasResume = track.playbackPositionMs > 3_000L
                val displayIndex = track.indexNumber?.takeIf { selectedAlbum != null && it > 0 } ?: (index + 1)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isPlayingTrack) NeonMagentaSoft.copy(alpha = 0.48f) else Color.Transparent)
                        .clickable { onPlayTrack(track, filteredTracks) }
                        .padding(start = 4.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Track Number or Playing Indicator
                    Box(
                        modifier = Modifier.width(30.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isPlayingTrack) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = "正在播放",
                                tint = NeonMagenta,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text(
                                text = "$displayIndex",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // Show track thumbnail on Playlist / Artist details (Album tracks share the hero cover)
                    if (selectedAlbum == null) {
                        AlbumArtThumb(imageUrl = track.imageUrl, sizeDp = 42, cornerDp = 8)
                        Spacer(Modifier.width(10.dp))
                    } else {
                        Spacer(Modifier.width(4.dp))
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isPlayingTrack) NeonMagenta else TextPrimary,
                            fontWeight = if (isPlayingTrack) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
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

                    if (selectedPlaylist != null && selectedPlaylist.canEdit) {
                        IconButton(
                            onClick = { onRemoveFromPlaylist(selectedPlaylist, track) },
                            modifier = Modifier.testTag("music_remove_from_playlist_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.RemoveCircleOutline,
                                contentDescription = "从歌单移除",
                                tint = ErrorCrimson,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { onAddToPlaylist(track) },
                            modifier = Modifier.testTag("music_add_playlist_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = "加入歌单",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = { onAddToQueue(track) },
                        modifier = Modifier.testTag("music_add_queue_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "加入播放列表",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.45f), thickness = 0.5.dp)
            }

            if (musicState.hasMoreTracks || musicState.isLoadingMoreTracks) {
                item(key = "detail_tracks_footer") {
                    PaginationFooter(
                        loadedCount = filteredTracks.size,
                        totalCount = totalTrackCount,
                        isLoadingMore = musicState.isLoadingMoreTracks,
                        hasMore = musicState.hasMoreTracks,
                        unitLabel = "首",
                        onLoadMore = onLoadMoreTracks
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailHeroArtwork(
    imageUrl: String?,
    isArtist: Boolean,
    isPlaylist: Boolean
) {
    val tokens = KtvTheme.tokens
    val shape = if (isArtist) CircleShape else RoundedCornerShape(14.dp)
    val artSize = if (isArtist) 100.dp else 112.dp
    val placeholderIcon = when {
        isArtist -> Icons.Default.Person
        isPlaylist -> Icons.Default.QueueMusic
        else -> Icons.Default.Album
    }

    Box(
        modifier = Modifier
            .size(artSize)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(tokens.surfaceElevated, tokens.surface)
                )
            )
            .border(
                width = if (isArtist) 1.5.dp else 1.dp,
                color = if (isArtist) tokens.accent.copy(alpha = 0.45f) else tokens.border,
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = placeholderIcon,
            contentDescription = null,
            tint = tokens.textMuted,
            modifier = Modifier.size(40.dp)
        )
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = if (isArtist) "歌手头像" else "封面",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
