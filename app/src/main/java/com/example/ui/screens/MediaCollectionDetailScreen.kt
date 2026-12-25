package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.MediaFileParser
import com.example.data.model.MediaListSortOption
import com.example.data.network.SharedHttpClientPool
import com.example.ui.components.MediaRatingBadge
import com.example.ui.components.MediaSortSelectorChip
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import com.example.viewmodel.MusicUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private enum class ArtistDetailSubTab(val label: String) {
    MUSIC("音乐"),
    ALBUMS("专辑")
}

internal data class HeroFloatingPillAction(
    val icon: ImageVector,
    val label: String,
    val highlighted: Boolean = false,
    val enabled: Boolean = true,
    val loading: Boolean = false,
    val testTag: String? = null,
    val onClick: () -> Unit
)

/**
 * Shared atmospheric blurred cover backdrop for Album, Playlist, and Audiobook detail pages.
 * Guarantees crisp legibility for white hero typography on any light or dark album artwork.
 */
@Composable
internal fun ImmersiveBlurredHeroBackdrop(
    imageUrl: String?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF4B423B),
                        Color(0xFF332C26),
                        Color(0xFF231E1A)
                    )
                )
            )
    ) {
        if (!imageUrl.isNullOrBlank()) {
            val context = LocalContext.current
            val backdropRequest = remember(imageUrl, context) {
                val stableKey = "${SharedHttpClientPool.stableImageCacheKey(imageUrl)}#blur240"
                ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(240, 240)
                    .precision(Precision.INEXACT)
                    .memoryCacheKey(stableKey)
                    .diskCacheKey(SharedHttpClientPool.stableImageCacheKey(imageUrl))
                    .crossfade(160)
                    .build()
            }
            val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur(26.dp)
            } else {
                Modifier
            }
            AsyncImage(
                model = backdropRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .then(blurMod)
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x66171412),
                            Color(0x881A1613),
                            Color(0xBD1D1815)
                        )
                    )
                )
        )
    }
}

/**
 * Signature album artwork with a classic black vinyl disc crescent peeking from behind the top edge.
 */
@Composable
internal fun VinylPeekCoverArtwork(
    imageUrl: String?,
    fallbackIcon: ImageVector,
    sizeDp: Int = 114,
    modifier: Modifier = Modifier
) {
    val coverSize = sizeDp.dp
    val peekHeight = 13.dp
    Box(
        modifier = modifier
            .width(coverSize)
            .height(coverSize + peekHeight),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Subtle vinyl record peeking behind the top edge of the album sleeve
        Canvas(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(coverSize * 0.86f)
        ) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, radius)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF23252C), Color(0xFF0A0B0E)),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = radius * 0.84f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.06f),
                radius = radius * 0.68f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // Foreground square album sleeve
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF2B2724),
            shadowElevation = 8.dp,
            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.24f)),
            modifier = Modifier.size(coverSize)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.size(38.dp)
                )
                if (!imageUrl.isNullOrBlank()) {
                    val context = LocalContext.current
                    val targetPx = with(LocalDensity.current) { coverSize.roundToPx().coerceIn(96, 512) }
                    val coverRequest = remember(imageUrl, targetPx, context) {
                        val baseKey = SharedHttpClientPool.stableImageCacheKey(imageUrl)
                        ImageRequest.Builder(context)
                            .data(imageUrl)
                            .size(targetPx, targetPx)
                            .precision(Precision.INEXACT)
                            .memoryCacheKey("$baseKey#$targetPx")
                            .diskCacheKey(baseKey)
                            .crossfade(140)
                            .build()
                    }
                    AsyncImage(
                        model = coverRequest,
                        contentDescription = "封面",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

/**
 * Floating pill action bar straddling the hero/sheet seam (adapted to KtvTheme.tokens).
 */
@Composable
internal fun FloatingHeroActionPill(
    actions: List<HeroFloatingPillAction>,
    modifier: Modifier = Modifier
) {
    if (actions.isEmpty()) return
    val tokens = KtvTheme.tokens
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = tokens.surface,
        shadowElevation = 6.dp,
        border = BorderStroke(tokens.borderWidth, tokens.border),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            actions.forEachIndexed { idx, action ->
                val isInteractive = action.enabled && !action.loading
                val contentTint = when {
                    !action.enabled -> tokens.textMuted
                    action.highlighted -> tokens.accent
                    else -> tokens.textPrimary
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(enabled = isInteractive, onClick = action.onClick)
                        .padding(horizontal = 6.dp, vertical = 10.dp)
                        .then(if (action.testTag != null) Modifier.testTag(action.testTag) else Modifier),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (action.loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = tokens.accent
                        )
                    } else {
                        Icon(
                            imageVector = action.icon,
                            contentDescription = action.label,
                            tint = contentTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = contentTint,
                        fontWeight = if (action.highlighted && action.enabled) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (idx < actions.lastIndex) {
                    VerticalDivider(
                        modifier = Modifier.height(20.dp),
                        thickness = 0.8.dp,
                        color = tokens.border.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

/**
 * Unified Media Detail View for Album, Playlist, and Artist:
 * - Artist Detail: Full-bleed portrait hero + centered name & dual CTAs + latest album strip + rising rounded sheet with "音乐 | 专辑" tabs
 * - Album / Playlist Detail: Blurred artwork backdrop + vinyl-peek sleeve + metadata + floating pill bar straddling rising rounded sheet + clean numbered tracklist
 */
@Composable
internal fun MediaCollectionDetailView(
    musicState: MusicUiState,
    onBack: () -> Unit,
    onSelectAlbum: (JellyfinAlbum) -> Unit,
    onOpenArtistByName: (String) -> Unit = {},
    onPlayTrack: (JellyfinTrack, List<JellyfinTrack>) -> Unit,
    onAddToQueue: (JellyfinTrack) -> Unit,
    onToggleFavorite: (JellyfinTrack) -> Unit,
    onAddToPlaylist: (JellyfinTrack) -> Unit,
    onRemoveFromPlaylist: (JellyfinPlaylist, JellyfinTrack) -> Unit,
    onRequestDeletePlaylist: (JellyfinPlaylist) -> Unit,
    onDrillDownSearchChange: (String) -> Unit,
    onSelectCollectionTrackSort: (MediaListSortOption) -> Unit = {},
    onSelectArtistAlbumSort: (MediaListSortOption) -> Unit = {},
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
    val collectionKey = musicState.activeCollectionKey
        ?: "${selectedArtist?.id.orEmpty()}|${selectedAlbum?.id.orEmpty()}|${selectedPlaylist?.id.orEmpty()}"
    val activeTracks = musicState.collectionTracks
    val totalTrackCount = maxOf(
        activeTracks.size,
        musicState.collectionTracksTotalCount,
        if (isArtistDetail) (selectedArtist?.songCount ?: 0) else 0
    )

    val filteredTracks = remember(activeTracks, musicState.drillDownSearchQuery, isPlaylistDetail) {
        val q = musicState.drillDownSearchQuery.trim()
        if (!isPlaylistDetail || q.isEmpty()) {
            activeTracks
        } else {
            activeTracks.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            }
        }
    }

    val totalDurationLabel = remember(filteredTracks) {
        val totalMs = filteredTracks.sumOf { it.durationMs.coerceAtLeast(0L) }
        formatCollectionDuration(totalMs)
    }

    val entityScopeKey = "${selectedArtist?.id.orEmpty()}|${selectedAlbum?.id.orEmpty()}|${selectedPlaylist?.id.orEmpty()}"
    var showOverviewDialog by remember(entityScopeKey) { mutableStateOf(false) }
    var showInlineSearch by remember(entityScopeKey) { mutableStateOf(musicState.drillDownSearchQuery.isNotBlank()) }
    var artistSubTab by remember(selectedArtist?.id) { mutableStateOf(ArtistDetailSubTab.MUSIC) }

    if (showOverviewDialog && overview.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { showOverviewDialog = false },
            title = {
                Text(
                    text = "$title · 简介",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = overview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showOverviewDialog = false }) {
                    Text("知道了")
                }
            }
        )
    }

    // Key the LazyColumn and its scroll state by collectionKey so navigating Artist -> Album -> Playlist
    // always starts cleanly at scroll offset (0, 0) with zero ghost frames or stale row flash.
    key(collectionKey) {
        val listState = rememberLazyListState()

        if (musicState.hasMoreCollectionTracks &&
            !musicState.isLoadingMoreCollectionTracks &&
            !musicState.isLoadingCollection &&
            (!isArtistDetail || artistSubTab == ArtistDetailSubTab.MUSIC)
        ) {
            LaunchedEffect(listState, filteredTracks.size, musicState.hasMoreCollectionTracks, musicState.isLoadingMoreCollectionTracks) {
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
                .background(tokens.background)
                .testTag("media_collection_detail_screen"),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
        if (isArtistDetail && selectedArtist != null) {
            // =========================================================================
            // ARTIST HOMEPAGE — Full-bleed Portrait Hero + Rising Rounded Sheet + Tabs
            // =========================================================================
            item(key = "artist_immersive_hero") {
                val albumCount = musicState.selectedArtistAlbums.size.takeIf { it > 0 } ?: selectedArtist.albumCount
                val latestAlbum = remember(musicState.selectedArtistAlbums) {
                    musicState.selectedArtistAlbums.sortedByDescending { it.year ?: 0 }.firstOrNull()
                }
                Box(modifier = Modifier.fillMaxWidth()) {
                    // Full-bleed artist portrait photo + atmospheric scrim naturally sized to foreground
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xFF473E37), Color(0xFF231F1C))
                                )
                            )
                    ) {
                        if (!artworkUrl.isNullOrBlank()) {
                            val context = LocalContext.current
                            val portraitRequest = remember(artworkUrl, context) {
                                val baseKey = SharedHttpClientPool.stableImageCacheKey(artworkUrl)
                                ImageRequest.Builder(context)
                                    .data(artworkUrl)
                                    .size(720, 720)
                                    .precision(Precision.INEXACT)
                                    .memoryCacheKey("$baseKey#720")
                                    .diskCacheKey(baseKey)
                                    .crossfade(160)
                                    .build()
                            }
                            AsyncImage(
                                model = portraitRequest,
                                contentDescription = selectedArtist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.20f),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(96.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color(0x6612100E),
                                        0.28f to Color(0x2E12100E),
                                        0.62f to Color(0x9E161310),
                                        1.0f to Color(0xE8181411)
                                    )
                                )
                        )
                    }

                    // Foreground column — guarantees zero overlap between latestAlbum card and rising sheet
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Top overlay bar: Back & Search
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("music_drilldown_back_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "返回",
                                    tint = Color.White
                                )
                            }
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
                                    contentDescription = if (showInlineSearch) "关闭筛选" else "筛选歌手歌曲",
                                    tint = Color.White
                                )
                            }
                        }

                        // Portrait breathing space so the artist's face shows cleanly above identity text
                        Spacer(Modifier.height(92.dp))

                        // Centered Artist Identity + Dual CTAs + Latest Album strip
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = selectedArtist.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val statsLabel = buildList {
                                    if (totalTrackCount > 0) add("$totalTrackCount 首歌曲")
                                    if (albumCount > 0) add("$albumCount 张专辑")
                                }.joinToString(" · ").ifBlank { "Jellyfin 歌手主页" }
                                Text(
                                    text = statsLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.84f)
                                )
                                if (overview.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { showOverviewDialog = true }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "简介",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.9f)
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "查看歌手简介",
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            if (filteredTracks.isNotEmpty()) {
                                Spacer(Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = { onPlayTrack(filteredTracks.first(), filteredTracks) },
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = tokens.accent,
                                            contentColor = tokens.onAccent
                                        ),
                                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 44.dp)
                                            .testTag("detail_play_all_btn")
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("播放热门", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                    }
                                    Surface(
                                        onClick = {
                                            val shuffled = filteredTracks.shuffled()
                                            if (shuffled.isNotEmpty()) onPlayTrack(shuffled.first(), shuffled)
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.White.copy(alpha = 0.22f),
                                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.26f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 44.dp)
                                            .testTag("detail_shuffle_play_btn")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Shuffle,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                text = "随机播放",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }

                            if (latestAlbum != null) {
                                Spacer(Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.16f))
                                        .clickable { onSelectAlbum(latestAlbum) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AlbumArtThumb(imageUrl = latestAlbum.imageUrl, sizeDp = 32, cornerDp = 7)
                                    Text(
                                        text = "最新专辑 · ${latestAlbum.name}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.94f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color.White.copy(alpha = 0.20f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "去看看",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        // Rising rounded sheet cap sits cleanly below the hero content
                        Surface(
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                            color = tokens.background,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ArtistDetailSubTab.entries.forEach { tab ->
                                        val selected = artistSubTab == tab
                                        val label = when (tab) {
                                            ArtistDetailSubTab.MUSIC -> tab.label
                                            ArtistDetailSubTab.ALBUMS -> if (musicState.selectedArtistAlbums.isNotEmpty()) {
                                                "${tab.label} (${musicState.selectedArtistAlbums.size})"
                                            } else {
                                                tab.label
                                            }
                                        }
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { artistSubTab = tab }
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                                .testTag("artist_subtab_${tab.name.lowercase()}")
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (selected) tokens.textPrimary else tokens.textSecondary,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                            Spacer(Modifier.height(5.dp))
                                            Box(
                                                modifier = Modifier
                                                    .width(24.dp)
                                                    .height(3.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(if (selected) tokens.accent else Color.Transparent)
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = tokens.border.copy(alpha = 0.55f), thickness = 0.5.dp)
                            }
                        }
                    }
                }
            }
        } else {
            // =========================================================================
            // ALBUM / PLAYLIST DETAIL — Blurred Backdrop + Vinyl-Peek Cover + Floating Pill
            // =========================================================================
            item(key = "album_immersive_hero") {
                val floatingActions = buildList {
                    if (filteredTracks.isNotEmpty()) {
                        add(
                            HeroFloatingPillAction(
                                icon = Icons.Default.PlayArrow,
                                label = "播放全部",
                                highlighted = true,
                                testTag = "detail_play_all_btn",
                                onClick = { onPlayTrack(filteredTracks.first(), filteredTracks) }
                            )
                        )
                        add(
                            HeroFloatingPillAction(
                                icon = Icons.Default.Shuffle,
                                label = "随机播放",
                                testTag = "detail_shuffle_play_btn",
                                onClick = {
                                    val shuffled = filteredTracks.shuffled()
                                    if (shuffled.isNotEmpty()) onPlayTrack(shuffled.first(), shuffled)
                                }
                            )
                        )
                    }
                    add(
                        HeroFloatingPillAction(
                            icon = if (showInlineSearch) Icons.Default.Close else Icons.Default.Search,
                            label = if (showInlineSearch) "收起筛选" else "筛选歌曲",
                            highlighted = showInlineSearch,
                            testTag = "detail_pill_search_btn",
                            onClick = {
                                if (showInlineSearch && musicState.drillDownSearchQuery.isNotEmpty()) {
                                    onDrillDownSearchChange("")
                                }
                                showInlineSearch = !showInlineSearch
                            }
                        )
                    )
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            ImmersiveBlurredHeroBackdrop(
                                imageUrl = artworkUrl,
                                modifier = Modifier.matchParentSize()
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 60.dp)
                            ) {
                                // Top Hero Nav Bar
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = onBack,
                                            modifier = Modifier.testTag("music_drilldown_back_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = "返回",
                                                tint = Color.White
                                            )
                                        }
                                        Text(
                                            text = typeBadge,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White,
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
                                                contentDescription = if (showInlineSearch) "关闭筛选" else "筛选歌曲",
                                                tint = Color.White,
                                                modifier = Modifier.size(21.dp)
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
                                                    tint = Color(0xFFFF8A8A),
                                                    modifier = Modifier.size(21.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Cover with Vinyl-Peek + Right Metadata Block
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    VinylPeekCoverArtwork(
                                        imageUrl = artworkUrl,
                                        fallbackIcon = if (isPlaylistDetail) Icons.Default.QueueMusic else Icons.Default.Album,
                                        sizeDp = 114
                                    )

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        if (selectedAlbum != null && selectedAlbum.artist.isNotBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable { onOpenArtistByName(selectedAlbum.artist) }
                                                    .padding(vertical = 2.dp)
                                                    .testTag("album_detail_artist_link")
                                            ) {
                                                Text(
                                                    text = "歌手：${selectedAlbum.artist}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color.White.copy(alpha = 0.88f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                    contentDescription = "查看歌手主页",
                                                    tint = Color.White.copy(alpha = 0.78f),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else if (selectedPlaylist != null) {
                                            val plMeta = when {
                                                !selectedPlaylist.isOwnedByCurrentUser && selectedPlaylist.canEdit -> "共享歌单 · 可编辑"
                                                !selectedPlaylist.isOwnedByCurrentUser -> "共享歌单 · 只读"
                                                selectedPlaylist.isPublic -> "我创建的共享歌单"
                                                else -> "我的私有歌单"
                                            }
                                            Text(
                                                text = plMeta,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White.copy(alpha = 0.84f),
                                                maxLines = 1
                                            )
                                        }

                                        if (selectedAlbum?.year != null) {
                                            Text(
                                                text = "发行年份：${selectedAlbum.year}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White.copy(alpha = 0.68f),
                                                maxLines = 1
                                            )
                                        }

                                        if (overview.isNotBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable { showOverviewDialog = true }
                                                    .padding(vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = overview,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White.copy(alpha = 0.70f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                    contentDescription = "查看完整简介",
                                                    tint = Color.White.copy(alpha = 0.68f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Rising rounded sheet top surface at the bottom of the hero
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(24.dp)
                                    .align(Alignment.BottomCenter)
                                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                                    .background(tokens.background)
                            )
                        }

                        // Spacer below seam so floating pill straddles 50/50 cleanly
                        Spacer(Modifier.height(14.dp))
                    }

                    // Floating Pill Action Bar straddling the hero/sheet seam symmetrically
                    FloatingHeroActionPill(
                        actions = floatingActions,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                    )
                }
            }
        }

        // Optional Inline Search Input inside the rising sheet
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
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("music_drilldown_search_input")
                )
            }
        }

        if (isArtistDetail && artistSubTab == ArtistDetailSubTab.ALBUMS) {
            // Artist Detail -> Albums Tab
            val artistAlbums = musicState.selectedArtistAlbums
            if (musicState.isLoadingCollection && artistAlbums.isEmpty()) {
                item(key = "artist_albums_loading") {
                    CollectionTrackSkeletonRows(showCover = true)
                }
            } else if (artistAlbums.isEmpty()) {
                item(key = "artist_albums_empty") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "暂无可展示的专辑",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                }
            } else {
                item(key = "artist_albums_sort_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "全部专辑 (${artistAlbums.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.textSecondary,
                            fontWeight = FontWeight.Medium
                        )
                        MediaSortSelectorChip(
                            selectedOption = musicState.artistAlbumSort,
                            options = listOf(
                                MediaListSortOption.RATING,
                                MediaListSortOption.NAME,
                                MediaListSortOption.RECENT
                            ),
                            onSelectOption = onSelectArtistAlbumSort,
                            testTag = "artist_albums_sort_btn"
                        )
                    }
                }
                itemsIndexed(artistAlbums, key = { _, alb -> "artist_alb_${alb.id}" }) { _, album ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectAlbum(album) }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("artist_album_row_${album.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AlbumArtThumb(imageUrl = album.imageUrl, sizeDp = 56, cornerDp = 10)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = album.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MediaRatingBadge(rating = album.communityRating)
                                Text(
                                    text = listOfNotNull(
                                        album.year?.toString(),
                                        album.songCount.takeIf { it > 0 }?.let { "$it 首歌曲" }
                                    ).joinToString(" · ").ifBlank { album.artist },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "查看专辑",
                            tint = tokens.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    HorizontalDivider(
                        color = tokens.border.copy(alpha = 0.4f),
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(start = 84.dp, end = 16.dp)
                    )
                }
            }
        } else {
            // Play All / Hot Songs Action Bar (NetEase signature [▶] 播放全部 (N) / 播放热门歌曲)
            item(key = "detail_play_all_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = filteredTracks.isNotEmpty()) {
                            if (filteredTracks.isNotEmpty()) {
                                onPlayTrack(filteredTracks.first(), filteredTracks)
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(tokens.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "播放全部",
                                tint = tokens.onAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isArtistDetail) "播放热门歌曲" else "播放全部",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                if (!isArtistDetail) {
                                    Text(
                                        text = "($totalTrackCount)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textMuted
                                    )
                                }
                            }
                            if (isArtistDetail) {
                                Text(
                                    text = listOfNotNull(
                                        "${totalTrackCount}首",
                                        totalDurationLabel.takeIf { it.isNotBlank() }
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textMuted
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val sortOptions = when {
                            isArtistDetail -> listOf(
                                MediaListSortOption.RATING,
                                MediaListSortOption.NAME,
                                MediaListSortOption.RECENT
                            )
                            selectedAlbum != null -> listOf(
                                MediaListSortOption.RATING,
                                MediaListSortOption.NAME,
                                MediaListSortOption.DEFAULT_ORDER
                            )
                            else -> listOf(
                                MediaListSortOption.RATING,
                                MediaListSortOption.NAME,
                                MediaListSortOption.DEFAULT_ORDER
                            )
                        }
                        val defaultOrderLabel = if (selectedAlbum != null) "按曲目序号" else "按歌单顺序"
                        val defaultOrderShort = if (selectedAlbum != null) "曲目" else "默认"
                        MediaSortSelectorChip(
                            selectedOption = musicState.collectionTrackSort,
                            options = sortOptions,
                            onSelectOption = onSelectCollectionTrackSort,
                            defaultOrderLabel = defaultOrderLabel,
                            defaultOrderShortLabel = defaultOrderShort,
                            testTag = "collection_tracks_sort_btn"
                        )
                        if (filteredTracks.size > 1) {
                            IconButton(
                                onClick = {
                                    val shuffled = filteredTracks.shuffled()
                                    if (shuffled.isNotEmpty()) onPlayTrack(shuffled.first(), shuffled)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Shuffle,
                                    contentDescription = "随机播放",
                                    tint = tokens.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Songs List Content
            if (musicState.isLoadingCollection && filteredTracks.isEmpty()) {
                item(key = "detail_tracks_loading") {
                    CollectionTrackSkeletonRows(showCover = selectedAlbum == null)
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
                    val displayIndex = if (selectedAlbum != null && musicState.collectionTrackSort == MediaListSortOption.DEFAULT_ORDER) {
                        track.indexNumber?.takeIf { it > 0 } ?: (index + 1)
                    } else {
                        index + 1
                    }
                    val shortCodec = MediaFileParser.formatShortContainer(track.container, preferAudio = true)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isPlayingTrack) tokens.accentSoft.copy(alpha = 0.45f) else Color.Transparent)
                            .clickable { onPlayTrack(track, filteredTracks) }
                            .padding(start = 10.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Track Number or Playing Indicator
                        Box(
                            modifier = Modifier.width(34.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isPlayingTrack) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = "正在播放",
                                    tint = tokens.accent,
                                    modifier = Modifier.size(17.dp)
                                )
                            } else {
                                Text(
                                    text = "$displayIndex",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Show 44dp rounded cover thumbnail on Artist / Playlist details (matching Screenshot 2)
                        if (selectedAlbum == null) {
                            AlbumArtThumb(imageUrl = track.imageUrl, sizeDp = 44, cornerDp = 8)
                            Spacer(Modifier.width(12.dp))
                        } else {
                            Spacer(Modifier.width(4.dp))
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isPlayingTrack) tokens.accent else tokens.textPrimary,
                                fontWeight = if (isPlayingTrack) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (shortCodec != null) {
                                    Text(
                                        text = shortCodec,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.accent,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .border(0.7.dp, tokens.accent.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 4.dp, vertical = 0.5.dp)
                                    )
                                }
                                MediaRatingBadge(rating = track.communityRating)
                                if (hasResume) {
                                    Text(
                                        text = "续播 ${MediaFileParser.formatDurationMs(track.playbackPositionMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.accent
                                    )
                                }
                                val metaLine = if (isArtistDetail) {
                                    track.album.ifBlank { track.artist }
                                } else {
                                    listOf(track.artist, track.album)
                                        .filter { it.isNotBlank() && it != selectedAlbum?.name }
                                        .joinToString(" · ")
                                        .ifBlank { track.artist }
                                }
                                if (metaLine.isNotBlank()) {
                                    Text(
                                        text = metaLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        IconButton(onClick = { onToggleFavorite(track) }) {
                            Icon(
                                imageVector = if (track.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (track.isFavorite) "取消喜欢" else "喜欢",
                                tint = if (track.isFavorite) Color(0xFFE55365) else tokens.textMuted,
                                modifier = Modifier.size(19.dp)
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
                                    tint = tokens.textSecondary,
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
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    HorizontalDivider(
                        color = tokens.border.copy(alpha = 0.35f),
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(start = if (selectedAlbum == null) 100.dp else 48.dp, end = 16.dp)
                    )
                }

                if (musicState.hasMoreCollectionTracks || musicState.isLoadingMoreCollectionTracks) {
                    item(key = "detail_tracks_footer") {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            PaginationFooter(
                                loadedCount = filteredTracks.size,
                                totalCount = totalTrackCount,
                                isLoadingMore = musicState.isLoadingMoreCollectionTracks,
                                hasMore = musicState.hasMoreCollectionTracks,
                                unitLabel = "首",
                                onLoadMore = onLoadMoreTracks
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun CollectionTrackSkeletonRows(showCover: Boolean) {
    val tokens = KtvTheme.tokens
    val blockColor = tokens.surfaceElevated.copy(alpha = 0.72f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        repeat(6) { index ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 20.dp, height = 14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(blockColor)
                )
                if (showCover) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(blockColor)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (index % 2 == 0) 0.68f else 0.54f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(blockColor)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (index % 2 == 0) 0.42f else 0.36f)
                            .height(11.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(blockColor.copy(alpha = 0.55f))
                    )
                }
            }
        }
    }
}

private fun formatCollectionDuration(totalMs: Long): String {
    if (totalMs <= 0L) return ""
    val totalMinutes = (totalMs / 60_000L).toInt()
    if (totalMinutes <= 0) return ""
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours}小时${minutes}分钟"
        hours > 0 -> "${hours}小时"
        else -> "${minutes}分钟"
    }
}
