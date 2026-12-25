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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinArtist
import com.example.data.model.MediaListSortOption
import com.example.ui.components.MediaRatingBadge
import com.example.ui.components.MediaSortSelectorChip
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.viewmodel.MusicLibraryDisplayLayout

/**
 * Shared header row for Artists and Albums sections with a quick 1-tap toggle button
 * switching between Square Grid (方块) and List (列表) layouts.
 */
@Composable
internal fun LibraryLayoutHeaderRow(
    title: String,
    layout: MusicLibraryDisplayLayout,
    onToggleLayout: () -> Unit,
    sortOption: MediaListSortOption? = null,
    sortOptions: List<MediaListSortOption> = emptyList(),
    onSelectSort: ((MediaListSortOption) -> Unit)? = null,
    sortTestTag: String = "library_sort_btn",
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val isGrid = layout == MusicLibraryDisplayLayout.GRID

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (sortOption != null && sortOptions.isNotEmpty() && onSelectSort != null) {
                MediaSortSelectorChip(
                    selectedOption = sortOption,
                    options = sortOptions,
                    onSelectOption = onSelectSort,
                    testTag = sortTestTag
                )
            }
            OutlinedButton(
                onClick = onToggleLayout,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(tokens.borderWidth, tokens.border),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("music_library_layout_toggle_btn")
            ) {
                Icon(
                    imageVector = if (isGrid) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                    contentDescription = if (isGrid) "切换为列表视图" else "切换为方块视图",
                    tint = tokens.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (isGrid) "切列表" else "切方块",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
internal fun PaginationFooter(
    loadedCount: Int,
    totalCount: Int,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    unitLabel: String = "项",
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val safeTotal = maxOf(loadedCount, totalCount)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            isLoadingMore -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        color = tokens.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "正在加载更多（已加载 $loadedCount / $safeTotal $unitLabel）...",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
            }
            hasMore -> {
                OutlinedButton(
                    onClick = onLoadMore,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(tokens.borderWidth, tokens.accent.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("pagination_load_more_btn")
                ) {
                    Text(
                        text = "加载更多（已加载 $loadedCount / $safeTotal $unitLabel）",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.accent
                    )
                }
            }
            loadedCount > 0 -> {
                Text(
                    text = "已加载全部 $safeTotal $unitLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
            }
        }
    }
}

@Composable
internal fun JellyfinArtistsBrowser(
    artists: List<JellyfinArtist>,
    totalCount: Int = artists.size,
    isLoading: Boolean,
    isLoadingMore: Boolean = false,
    hasMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    searchQuery: String,
    layout: MusicLibraryDisplayLayout,
    onToggleLayout: () -> Unit,
    sortOption: MediaListSortOption? = null,
    onSelectSort: ((MediaListSortOption) -> Unit)? = null,
    onSelectArtist: (JellyfinArtist) -> Unit,
    topHeader: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val safeTotal = maxOf(artists.size, totalCount)
    val countLabel = if (hasMore && safeTotal > artists.size) "${artists.size} / $safeTotal" else "$safeTotal"
    val headerTitle = if (searchQuery.isBlank()) "全部歌手 ($countLabel)" else "歌手搜索结果 ($countLabel)"
    val artistSortOptions = listOf(MediaListSortOption.RATING, MediaListSortOption.NAME)

    when {
        isLoading && artists.isEmpty() -> {
            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (topHeader != null) item(key = "top_header") { topHeader() }
                item(key = "layout_header") {
                    LibraryLayoutHeaderRow(
                        title = headerTitle,
                        layout = layout,
                        onToggleLayout = onToggleLayout,
                        sortOption = sortOption,
                        sortOptions = artistSortOptions,
                        onSelectSort = onSelectSort,
                        sortTestTag = "library_artists_sort_btn"
                    )
                }
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = tokens.accent)
                    }
                }
            }
        }
        artists.isEmpty() -> {
            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (topHeader != null) item(key = "top_header") { topHeader() }
                item(key = "layout_header") {
                    LibraryLayoutHeaderRow(
                        title = headerTitle,
                        layout = layout,
                        onToggleLayout = onToggleLayout,
                        sortOption = sortOption,
                        sortOptions = artistSortOptions,
                        onSelectSort = onSelectSort,
                        sortTestTag = "library_artists_sort_btn"
                    )
                }
                item(key = "empty") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (searchQuery.isNotBlank()) "未找到匹配「$searchQuery」的歌手" else "当前媒体库暂无歌手信息",
                            color = tokens.textSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
        layout == MusicLibraryDisplayLayout.GRID -> {
            val gridState = rememberLazyGridState()
            if (hasMore && !isLoadingMore) {
                LaunchedEffect(gridState, artists.size, hasMore, isLoadingMore) {
                    snapshotFlow {
                        val info = gridState.layoutInfo
                        val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                        last to info.totalItemsCount
                    }
                        .distinctUntilChanged()
                        .filter { (last, total) -> total > 0 && last >= total - 8 }
                        .collect { onLoadMore() }
                }
            }
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 140.dp),
                modifier = modifier
                    .fillMaxSize()
                    .testTag("music_artists_grid"),
                contentPadding = PaddingValues(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (topHeader != null) {
                    item(key = "top_header", span = { GridItemSpan(maxLineSpan) }) {
                        topHeader()
                    }
                }
                item(key = "layout_header", span = { GridItemSpan(maxLineSpan) }) {
                    LibraryLayoutHeaderRow(
                        title = headerTitle,
                        layout = layout,
                        onToggleLayout = onToggleLayout,
                        sortOption = sortOption,
                        sortOptions = artistSortOptions,
                        onSelectSort = onSelectSort,
                        sortTestTag = "library_artists_sort_btn"
                    )
                }
                items(artists, key = { it.id }) { artist ->
                    ArtistSquareCard(
                        artist = artist,
                        onClick = { onSelectArtist(artist) }
                    )
                }
                item(key = "artists_footer", span = { GridItemSpan(maxLineSpan) }) {
                    PaginationFooter(
                        loadedCount = artists.size,
                        totalCount = safeTotal,
                        isLoadingMore = isLoadingMore,
                        hasMore = hasMore,
                        unitLabel = "位歌手",
                        onLoadMore = onLoadMore
                    )
                }
            }
        }
        else -> {
            val listState = rememberLazyListState()
            if (hasMore && !isLoadingMore) {
                LaunchedEffect(listState, artists.size, hasMore, isLoadingMore) {
                    snapshotFlow {
                        val info = listState.layoutInfo
                        val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                        last to info.totalItemsCount
                    }
                        .distinctUntilChanged()
                        .filter { (last, total) -> total > 0 && last >= total - 8 }
                        .collect { onLoadMore() }
                }
            }
            LazyColumn(
                state = listState,
                modifier = modifier
                    .fillMaxSize()
                    .testTag("music_artists_list"),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (topHeader != null) item(key = "top_header") { topHeader() }
                item(key = "layout_header") {
                    LibraryLayoutHeaderRow(
                        title = headerTitle,
                        layout = layout,
                        onToggleLayout = onToggleLayout,
                        sortOption = sortOption,
                        sortOptions = artistSortOptions,
                        onSelectSort = onSelectSort,
                        sortTestTag = "library_artists_sort_btn"
                    )
                }
                items(artists, key = { it.id }) { artist ->
                    ArtistListRow(
                        artist = artist,
                        onClick = { onSelectArtist(artist) }
                    )
                }
                item(key = "artists_footer") {
                    PaginationFooter(
                        loadedCount = artists.size,
                        totalCount = safeTotal,
                        isLoadingMore = isLoadingMore,
                        hasMore = hasMore,
                        unitLabel = "位歌手",
                        onLoadMore = onLoadMore
                    )
                }
            }
        }
    }
}

@Composable
internal fun JellyfinAlbumsBrowser(
    albums: List<JellyfinAlbum>,
    totalCount: Int = albums.size,
    isLoading: Boolean,
    isLoadingMore: Boolean = false,
    hasMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    searchQuery: String,
    layout: MusicLibraryDisplayLayout,
    onToggleLayout: () -> Unit,
    sortOption: MediaListSortOption? = null,
    onSelectSort: ((MediaListSortOption) -> Unit)? = null,
    onSelectAlbum: (JellyfinAlbum) -> Unit,
    subscribedAlbumIds: Set<String> = emptySet(),
    unreadCountByAlbumId: Map<String, Int> = emptyMap(),
    headerTitleOverride: String? = null,
    trackCountUnit: String = "首",
    albumUnitLabel: String = "张专辑",
    topHeader: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val safeTotal = maxOf(albums.size, totalCount)
    val countLabel = if (hasMore && safeTotal > albums.size) "${albums.size} / $safeTotal" else "$safeTotal"
    val headerTitle = when {
        !headerTitleOverride.isNullOrBlank() -> "$headerTitleOverride ($countLabel)"
        searchQuery.isBlank() -> "全部专辑 ($countLabel)"
        else -> "专辑搜索结果 ($countLabel)"
    }
    val albumSortOptions = listOf(MediaListSortOption.RATING, MediaListSortOption.NAME, MediaListSortOption.RECENT)

    when {
        isLoading && albums.isEmpty() -> {
            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (topHeader != null) item(key = "top_header") { topHeader() }
                item(key = "layout_header") {
                    LibraryLayoutHeaderRow(
                        title = headerTitle,
                        layout = layout,
                        onToggleLayout = onToggleLayout,
                        sortOption = sortOption,
                        sortOptions = albumSortOptions,
                        onSelectSort = onSelectSort,
                        sortTestTag = "library_albums_sort_btn"
                    )
                }
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = tokens.accent)
                    }
                }
            }
        }
        albums.isEmpty() -> {
            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (topHeader != null) item(key = "top_header") { topHeader() }
                item(key = "layout_header") {
                    LibraryLayoutHeaderRow(
                        title = headerTitle,
                        layout = layout,
                        onToggleLayout = onToggleLayout,
                        sortOption = sortOption,
                        sortOptions = albumSortOptions,
                        onSelectSort = onSelectSort,
                        sortTestTag = "library_albums_sort_btn"
                    )
                }
                item(key = "empty") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (searchQuery.isNotBlank()) "未找到匹配「$searchQuery」的专辑" else "当前媒体库暂无专辑分组",
                            color = tokens.textSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
        layout == MusicLibraryDisplayLayout.GRID -> {
            val gridState = rememberLazyGridState()
            if (hasMore && !isLoadingMore) {
                LaunchedEffect(gridState, albums.size, hasMore, isLoadingMore) {
                    snapshotFlow {
                        val info = gridState.layoutInfo
                        val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                        last to info.totalItemsCount
                    }
                        .distinctUntilChanged()
                        .filter { (last, total) -> total > 0 && last >= total - 8 }
                        .collect { onLoadMore() }
                }
            }
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 140.dp),
                modifier = modifier
                    .fillMaxSize()
                    .testTag("music_albums_grid"),
                contentPadding = PaddingValues(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (topHeader != null) {
                    item(key = "top_header", span = { GridItemSpan(maxLineSpan) }) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            topHeader()
                        }
                    }
                }
                item(key = "layout_header", span = { GridItemSpan(maxLineSpan) }) {
                    LibraryLayoutHeaderRow(
                        title = headerTitle,
                        layout = layout,
                        onToggleLayout = onToggleLayout,
                        sortOption = sortOption,
                        sortOptions = albumSortOptions,
                        onSelectSort = onSelectSort,
                        sortTestTag = "library_albums_sort_btn"
                    )
                }
                items(albums, key = { it.id }) { album ->
                    val unreadForAlbum = unreadCountByAlbumId[album.id] ?: 0
                    AlbumSquareCard(
                        album = album,
                        isSubscribed = album.id in subscribedAlbumIds,
                        unreadCount = unreadForAlbum,
                        trackCountUnit = trackCountUnit,
                        onClick = { onSelectAlbum(album) }
                    )
                }
                item(key = "albums_footer", span = { GridItemSpan(maxLineSpan) }) {
                    PaginationFooter(
                        loadedCount = albums.size,
                        totalCount = safeTotal,
                        isLoadingMore = isLoadingMore,
                        hasMore = hasMore,
                        unitLabel = albumUnitLabel,
                        onLoadMore = onLoadMore
                    )
                }
            }
        }
        else -> {
            val listState = rememberLazyListState()
            if (hasMore && !isLoadingMore) {
                LaunchedEffect(listState, albums.size, hasMore, isLoadingMore) {
                    snapshotFlow {
                        val info = listState.layoutInfo
                        val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                        last to info.totalItemsCount
                    }
                        .distinctUntilChanged()
                        .filter { (last, total) -> total > 0 && last >= total - 8 }
                        .collect { onLoadMore() }
                }
            }
            LazyColumn(
                state = listState,
                modifier = modifier
                    .fillMaxSize()
                    .testTag("music_albums_list"),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (topHeader != null) item(key = "top_header") { topHeader() }
                item(key = "layout_header") {
                    LibraryLayoutHeaderRow(
                        title = headerTitle,
                        layout = layout,
                        onToggleLayout = onToggleLayout,
                        sortOption = sortOption,
                        sortOptions = albumSortOptions,
                        onSelectSort = onSelectSort,
                        sortTestTag = "library_albums_sort_btn"
                    )
                }
                items(albums, key = { it.id }) { album ->
                    val isSub = album.id in subscribedAlbumIds
                    val unreadForAlbum = unreadCountByAlbumId[album.id] ?: 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.surface)
                            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(12.dp))
                            .clickable { onSelectAlbum(album) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AlbumArtThumb(imageUrl = album.imageUrl, sizeDp = 56, cornerDp = 10)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = album.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (unreadForAlbum > 0) {
                                    Text(
                                        text = "$unreadForAlbum 新",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0xFFE53935))
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                } else if (isSub) {
                                    Text(
                                        text = "已订阅",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.accent,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(tokens.accentSoft)
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MediaRatingBadge(rating = album.communityRating)
                                Text(
                                    text = listOfNotNull(album.artist.takeIf { it.isNotBlank() }, album.year?.toString())
                                        .joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (album.songCount > 0) {
                            Text("${album.songCount} $trackCountUnit", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                        }
                    }
                }
                item(key = "albums_footer") {
                    PaginationFooter(
                        loadedCount = albums.size,
                        totalCount = safeTotal,
                        isLoadingMore = isLoadingMore,
                        hasMore = hasMore,
                        unitLabel = albumUnitLabel,
                        onLoadMore = onLoadMore
                    )
                }
            }
        }
    }
}

@Composable
internal fun ArtistAlbumsStrip(
    albums: List<JellyfinAlbum>,
    onSelectAlbum: (JellyfinAlbum) -> Unit,
    modifier: Modifier = Modifier
) {
    if (albums.isEmpty()) return
    val tokens = KtvTheme.tokens

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "专辑 (${albums.size})",
            style = MaterialTheme.typography.labelLarge,
            color = tokens.textSecondary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(end = 6.dp)
        ) {
            items(albums, key = { it.id }) { album ->
                Column(
                    modifier = Modifier
                        .width(110.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.surface)
                        .border(tokens.borderWidth, tokens.border, RoundedCornerShape(12.dp))
                        .clickable { onSelectAlbum(album) }
                        .padding(6.dp)
                ) {
                    SquareArtworkTile(
                        imageUrl = album.imageUrl,
                        isArtist = false,
                        badgeText = album.year?.toString(),
                        cornerDp = 9
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = album.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun ArtistSquareCard(
    artist: JellyfinArtist,
    onClick: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val metaText = formatArtistMeta(artist)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.surface)
            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
            .testTag("artist_grid_card_${artist.id}")
    ) {
        SquareArtworkTile(
            imageUrl = artist.imageUrl,
            isArtist = true,
            badgeText = if (artist.songCount > 0) "${artist.songCount} 首" else null,
            cornerDp = 10
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = artist.name,
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = metaText,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ArtistListRow(
    artist: JellyfinArtist,
    onClick: () -> Unit
) {
    val tokens = KtvTheme.tokens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.surface)
            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(10.dp)
            .testTag("artist_list_row_${artist.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(listOf(ObsidianSurfaceElevated, ObsidianSurface))
                )
                .border(0.5.dp, ObsidianBorder, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(26.dp)
            )
            if (!artist.imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artist.imageUrl,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatArtistMeta(artist),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (artist.songCount > 0) {
            Text("${artist.songCount} 首", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
        }
    }
}

@Composable
private fun AlbumSquareCard(
    album: JellyfinAlbum,
    isSubscribed: Boolean = false,
    unreadCount: Int = 0,
    trackCountUnit: String = "首",
    onClick: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val badge = when {
        album.songCount > 0 -> "${album.songCount} $trackCountUnit"
        album.year != null -> album.year.toString()
        else -> null
    }
    val topBadgeText = when {
        unreadCount > 0 -> "$unreadCount 新"
        isSubscribed -> "已订阅"
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.surface)
            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
            .testTag("album_grid_card_${album.id}")
    ) {
        SquareArtworkTile(
            imageUrl = album.imageUrl,
            isArtist = false,
            badgeText = badge,
            topBadgeText = topBadgeText,
            topBadgeIsAlert = unreadCount > 0,
            cornerDp = 10
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = album.name,
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = listOfNotNull(album.artist.takeIf { it.isNotBlank() }, album.year?.toString())
                .joinToString(" · ")
                .ifBlank { "专辑" },
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SquareArtworkTile(
    imageUrl: String?,
    isArtist: Boolean,
    badgeText: String?,
    topBadgeText: String? = null,
    topBadgeIsAlert: Boolean = false,
    cornerDp: Int
) {
    val tokens = KtvTheme.tokens
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(cornerDp.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        tokens.surfaceElevated,
                        tokens.accentSoft.copy(alpha = 0.45f)
                    )
                )
            )
            .border(0.5.dp, tokens.border, RoundedCornerShape(cornerDp.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isArtist) Icons.Default.Person else Icons.Default.Album,
            contentDescription = null,
            tint = tokens.textMuted,
            modifier = Modifier.size(40.dp)
        )
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = if (isArtist) "歌手封面" else "专辑封面",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (!topBadgeText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (topBadgeIsAlert) Color(0xFFE53935) else tokens.accent.copy(alpha = 0.90f)
                    )
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = topBadgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (topBadgeIsAlert) Color.White else tokens.onAccent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
        if (!badgeText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

private fun formatArtistMeta(artist: JellyfinArtist): String {
    val parts = mutableListOf<String>()
    if (artist.albumCount > 0) parts += "${artist.albumCount} 张专辑"
    if (artist.songCount > 0) parts += "${artist.songCount} 首曲目"
    return if (parts.isEmpty()) "歌手" else parts.joinToString(" · ")
}
