package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.model.AudiobookPagination
import com.example.data.model.JellyfinTrack
import com.example.data.model.MediaFileParser
import com.example.ui.theme.KtvTheme
import com.example.viewmodel.AudiobookDetailState

/**
 * Shared keyword-highlighting helper used by both Audiobook In-Book Search and Two-Step Global Search.
 */
internal fun buildHighlightedText(
    text: String,
    query: String,
    highlightColor: Color
): AnnotatedString {
    val clean = query.trim()
    if (clean.isEmpty()) return AnnotatedString(text)
    val lowerText = text.lowercase()
    val lowerQuery = clean.lowercase()
    return buildAnnotatedString {
        var cursor = 0
        while (cursor < text.length) {
            val idx = lowerText.indexOf(lowerQuery, startIndex = cursor)
            if (idx < 0) {
                append(text.substring(cursor))
                break
            }
            if (idx > cursor) {
                append(text.substring(cursor, idx))
            }
            withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold)) {
                append(text.substring(idx, idx + clean.length))
            }
            cursor = idx + clean.length
        }
    }
}

/**
 * Immersive Audiobook & Podcast Detail Screen (matching the unified NetEase-style Album layout):
 * - Blurred cover backdrop hero + vinyl-peek sleeve + metadata + podcast sub-genre pills
 * - Floating pill bar straddling the rising rounded sheet (Play/Resume | Sort | Subscribe/Search)
 * - Play-all & segmented range trigger bar + expandable 50/100-episode range grid
 * - Scrollable numbered episode list with synced transcript badges & resume indicators
 * - Dedicated In-Book Search view
 */
@Composable
fun AudiobookDetailScreen(
    state: AudiobookDetailState,
    currentPlayingTrackId: String?,
    onBack: () -> Unit,
    onToggleSortOrder: () -> Unit,
    onToggleRangePanel: (Boolean) -> Unit,
    onSelectSegment: (Int) -> Unit,
    onOpenInBookSearch: () -> Unit,
    onCloseInBookSearch: () -> Unit,
    onInBookSearchQueryChange: (String) -> Unit,
    onPlayEpisode: (track: JellyfinTrack, knownAscendingIndex: Int?) -> Unit,
    showSubscriptionAction: Boolean = false,
    isSubscribed: Boolean = false,
    isTogglingSubscription: Boolean = false,
    onToggleSubscription: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val album = state.album ?: return
    val tokens = KtvTheme.tokens

    BackHandler(enabled = true) {
        if (state.isInBookSearchActive) {
            onCloseInBookSearch()
        } else if (state.isRangePanelExpanded) {
            onToggleRangePanel(false)
        } else {
            onBack()
        }
    }

    if (state.isInBookSearchActive) {
        AudiobookInBookSearchView(
            bookTitle = album.name,
            query = state.inBookSearchQuery,
            results = state.inBookSearchResults,
            isSearching = state.isSearchingInBook,
            currentPlayingTrackId = currentPlayingTrackId,
            onQueryChange = onInBookSearchQueryChange,
            onCancel = onCloseInBookSearch,
            onPlayHit = { track -> onPlayEpisode(track, null) },
            modifier = modifier
        )
        return
    }

    val listState = rememberLazyListState()
    LaunchedEffect(album.id, state.selectedSegmentIndex, state.sortAscending) {
        listState.scrollToItem(0)
    }

    var showOverviewDialog by remember(album.id) { mutableStateOf(false) }

    val segments = state.segments
    val activeSegment = state.activeSegment
    val segStartOffset = activeSegment?.startOffset ?: 0
    val totalSafe = state.totalEpisodes.coerceAtLeast(state.episodes.size)

    val resumableEntry = remember(state.episodes) {
        state.episodes.withIndex().firstOrNull { it.value.playbackPositionMs > 3_000L }
    }
    val playPrimaryEpisode: () -> Unit = {
        val target = resumableEntry ?: state.episodes.withIndex().firstOrNull()
        if (target != null) {
            val ascIdx = AudiobookPagination.ascendingIndexForSegmentItem(
                segmentStartOffset = segStartOffset,
                indexInSegment = target.index,
                totalEpisodes = totalSafe,
                sortAscending = state.sortAscending
            )
            onPlayEpisode(target.value, ascIdx)
        }
    }

    val sortLabel = if (album.isPodcast) {
        if (state.sortAscending) "最早优先" else "最新优先"
    } else {
        if (state.sortAscending) "从旧到新" else "从新到旧"
    }

    val floatingActions = buildList {
        add(
            HeroFloatingPillAction(
                icon = Icons.Default.PlayArrow,
                label = if (resumableEntry != null) "继续收听" else "开始播放",
                highlighted = true,
                testTag = "audiobook_play_primary_btn",
                onClick = playPrimaryEpisode
            )
        )
        add(
            HeroFloatingPillAction(
                icon = Icons.Default.SwapVert,
                label = sortLabel,
                testTag = "audiobook_sort_toggle_btn",
                onClick = onToggleSortOrder
            )
        )
        if (showSubscriptionAction) {
            add(
                HeroFloatingPillAction(
                    icon = if (isSubscribed) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                    label = if (isSubscribed) "已订阅" else "订阅更新",
                    highlighted = isSubscribed,
                    loading = isTogglingSubscription,
                    testTag = "audiobook_subscribe_btn",
                    onClick = onToggleSubscription
                )
            )
        } else {
            add(
                HeroFloatingPillAction(
                    icon = Icons.Default.Search,
                    label = "搜集数",
                    testTag = "audiobook_pill_search_btn",
                    onClick = onOpenInBookSearch
                )
            )
        }
    }

    if (showOverviewDialog && album.overview.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { showOverviewDialog = false },
            title = {
                Text(
                    text = "${album.name} · 简介",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = album.overview,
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

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
            .testTag("audiobook_detail_screen"),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // 1. Immersive Blurred Cover Hero + Vinyl-Peek Cover + Floating Action Pill
        item(key = "audiobook_immersive_hero") {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        ImmersiveBlurredHeroBackdrop(
                            imageUrl = album.imageUrl,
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
                                        modifier = Modifier.testTag("audiobook_back_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "返回列表",
                                            tint = Color.White
                                        )
                                    }
                                    Text(
                                        text = if (album.isPodcast) "播客" else "有声书",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                IconButton(
                                    onClick = onOpenInBookSearch,
                                    modifier = Modifier.testTag("audiobook_inbook_search_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "在当前专辑中搜索集数",
                                        tint = Color.White,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }

                            // Vinyl-Peek Cover + Right Metadata
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                VinylPeekCoverArtwork(
                                    imageUrl = album.imageUrl,
                                    fallbackIcon = if (album.isPodcast) Icons.Default.Podcasts else Icons.AutoMirrored.Filled.MenuBook,
                                    sizeDp = 112
                                )

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = album.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    if (album.artist.isNotBlank()) {
                                        Text(
                                            text = "${if (album.isPodcast) "频道" else "演播"}：${album.artist}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.86f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    val metaParts = listOfNotNull(
                                        state.totalEpisodes.takeIf { it > 0 }?.let { "共 $it 集" },
                                        album.year?.let { "${it}年" }
                                    )
                                    if (metaParts.isNotEmpty()) {
                                        Text(
                                            text = metaParts.joinToString(" · "),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.70f),
                                            maxLines = 1
                                        )
                                    }

                                    if (album.isPodcast && album.podcastSubGenres.isNotEmpty()) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            album.podcastSubGenres.take(3).forEach { genre ->
                                                Text(
                                                    text = genre,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color.White.copy(alpha = 0.18f))
                                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }

                                    if (album.overview.isNotBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { showOverviewDialog = true }
                                                .padding(vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = album.overview,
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

                        // Rising rounded sheet top surface
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(24.dp)
                                .align(Alignment.BottomCenter)
                                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                                .background(tokens.background)
                        )
                    }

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

        // 2. Play All + Segmented Range Picker Bar inside the rising sheet
        item(key = "audiobook_play_and_range_bar") {
            val rangeTriggerLabel = when {
                state.totalEpisodes <= 0 -> "加载中"
                segments.size <= 1 -> "共${state.totalEpisodes}集"
                state.isRangePanelExpanded -> "收起选集"
                else -> "选集 ${activeSegment?.label ?: ""}"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = state.episodes.isNotEmpty(), onClick = playPrimaryEpisode)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                    Text(
                        text = if (album.isPodcast) "播放全部" else "播放本段",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    if (state.totalEpisodes > 0) {
                        Text(
                            text = "(${state.totalEpisodes})",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (state.isRangePanelExpanded) tokens.accentSoft else tokens.surface)
                        .border(
                            width = tokens.borderWidth,
                            color = if (state.isRangePanelExpanded) tokens.accent.copy(alpha = 0.45f) else tokens.border,
                            shape = RoundedCornerShape(999.dp)
                        )
                        .clickable(enabled = segments.size > 1) {
                            onToggleRangePanel(!state.isRangePanelExpanded)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("audiobook_range_picker_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = rangeTriggerLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.isRangePanelExpanded) tokens.accent else tokens.textSecondary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    if (segments.size > 1) {
                        Icon(
                            imageVector = if (state.isRangePanelExpanded) {
                                Icons.Default.KeyboardArrowUp
                            } else {
                                Icons.Default.KeyboardArrowDown
                            },
                            contentDescription = if (state.isRangePanelExpanded) "收起选集" else "展开选集",
                            tint = if (state.isRangePanelExpanded) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // 3. Expandable Segmented Range Grid (1-50 / 1-100 ... 3901-4000)
        if (segments.size > 1) {
            item(key = "audiobook_segment_grid_host") {
                AnimatedVisibility(
                    visible = state.isRangePanelExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(tokens.surface)
                            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(16.dp))
                            .padding(12.dp)
                    ) {
                        val columns = when {
                            maxWidth >= 780.dp -> 6
                            maxWidth >= 540.dp -> 4
                            else -> 3
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp)
                                .testTag("audiobook_segment_grid")
                        ) {
                            items(segments, key = { it.index }) { seg ->
                                val isSelected = seg.index == state.selectedSegmentIndex
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (isSelected) tokens.accentSoft else tokens.surfaceElevated
                                        )
                                        .border(
                                            width = if (isSelected) 1.dp else tokens.borderWidth,
                                            color = if (isSelected) tokens.accent else tokens.border,
                                            shape = RoundedCornerShape(999.dp)
                                        )
                                        .clickable { onSelectSegment(seg.index) }
                                        .padding(horizontal = 8.dp, vertical = 10.dp)
                                        .testTag("audiobook_segment_${seg.index}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = seg.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) tokens.accent else tokens.textPrimary,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Numbered Episode List
        when {
            state.isLoadingSegment -> {
                item(key = "audiobook_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 56.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = tokens.accent)
                    }
                }
            }

            state.error != null && state.episodes.isEmpty() -> {
                item(key = "audiobook_error") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = state.error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                }
            }

            state.episodes.isEmpty() -> {
                item(key = "audiobook_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (album.isPodcast) "当前播客暂无节目单集" else "当前有声书暂无分集",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                }
            }

            else -> {
                itemsIndexed(
                    items = state.episodes,
                    key = { idx, track -> "${segStartOffset}_${idx}_${track.id}" }
                ) { idx, track ->
                    val isPlaying = currentPlayingTrackId == track.id
                    val displayNum = AudiobookPagination.displayEpisodeNumber(
                        segmentStartOffset = segStartOffset,
                        indexInSegment = idx,
                        totalEpisodes = totalSafe,
                        sortAscending = state.sortAscending
                    )
                    val ascendingOffset = AudiobookPagination.ascendingIndexForSegmentItem(
                        segmentStartOffset = segStartOffset,
                        indexInSegment = idx,
                        totalEpisodes = totalSafe,
                        sortAscending = state.sortAscending
                    )
                    val hasResume = track.playbackPositionMs > 3_000L

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (isPlaying) tokens.accentSoft.copy(alpha = 0.42f) else Color.Transparent
                            )
                            .clickable { onPlayEpisode(track, ascendingOffset) }
                            .padding(horizontal = 16.dp, vertical = 13.dp)
                            .testTag("audiobook_episode_row_$displayNum"),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(min = 38.dp)
                                .padding(top = 2.dp, end = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (isPlaying) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = "正在播放",
                                    tint = tokens.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text(
                                    text = displayNum.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textMuted,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isPlaying) tokens.accent else tokens.textPrimary,
                                fontWeight = if (isPlaying) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(5.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (track.hasLyrics) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .border(0.7.dp, tokens.accent.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Subtitles,
                                            contentDescription = "含同步台词",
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
                                if (track.durationMs > 0L) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Schedule,
                                            contentDescription = null,
                                            tint = tokens.textMuted,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = MediaFileParser.formatDurationMs(track.durationMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.textMuted
                                        )
                                    }
                                }
                                if (hasResume) {
                                    Text(
                                        text = "已播至 ${MediaFileParser.formatDurationMs(track.playbackPositionMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.accent
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(
                        color = tokens.border.copy(alpha = 0.35f),
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(start = 54.dp, end = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AudiobookInBookSearchView(
    bookTitle: String,
    query: String,
    results: List<JellyfinTrack>,
    isSearching: Boolean,
    currentPlayingTrackId: String?,
    onQueryChange: (String) -> Unit,
    onCancel: () -> Unit,
    onPlayHit: (JellyfinTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
            .testTag("audiobook_inbook_search_view")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier.testTag("audiobook_search_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "退出书内搜索",
                    tint = tokens.textPrimary
                )
            }

            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        text = "搜索集数或标题（如 258）...",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.testTag("audiobook_search_clear_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "清空输入",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.border,
                    focusedContainerColor = tokens.surface,
                    unfocusedContainerColor = tokens.surface
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .testTag("audiobook_search_input")
            )

            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("audiobook_search_cancel_btn")
            ) {
                Text("取消", color = tokens.textPrimary)
            }
        }

        HorizontalDivider(color = tokens.border.copy(alpha = 0.5f), thickness = 0.5.dp)

        when {
            query.trim().isEmpty() -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "在《$bookTitle》中搜索集数（如 258）或章节关键词，点击直接从该集正序连播",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            isSearching -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = tokens.accent)
                }
            }

            results.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "未在《$bookTitle》中找到匹配「${query.trim()}」的分集",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("audiobook_search_results_list"),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    items(results, key = { "ab_hit_${it.id}" }) { track ->
                        val isPlaying = currentPlayingTrackId == track.id
                        val highlightedTitle = remember(track.title, query, tokens.accent) {
                            buildHighlightedText(track.title, query, tokens.accent)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isPlaying) tokens.accentSoft.copy(alpha = 0.35f) else Color.Transparent
                                )
                                .clickable {
                                    keyboardController?.hide()
                                    onPlayHit(track)
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("audiobook_search_hit_${track.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AlbumArtThumb(imageUrl = track.imageUrl, sizeDp = 46, cornerDp = 8)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isPlaying) {
                                        Icon(
                                            imageVector = Icons.Default.GraphicEq,
                                            contentDescription = "正在播放",
                                            tint = tokens.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = highlightedTitle,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (isPlaying) tokens.accent else tokens.textPrimary,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = track.album.ifBlank { bookTitle },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (track.durationMs > 0L) {
                                        Text(
                                            text = MediaFileParser.formatDurationMs(track.durationMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.textMuted
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(
                            color = tokens.border.copy(alpha = 0.35f),
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(start = 74.dp)
                        )
                    }
                }
            }
        }
    }
}
