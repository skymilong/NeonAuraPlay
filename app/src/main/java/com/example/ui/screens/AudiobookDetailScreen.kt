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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SwapVert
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
 * Minimalist Audiobook Detail Screen:
 * - Clean top bar: Back + Audiobook Title
 * - Single-row toolbar: Sort (从旧到新 / 从新到旧) | In-Book Search (🔍) | Segmented Range Picker (共 N 集 ∨)
 * - Expandable 50/100-episode range grid (≤1000 episodes -> 50/seg, >1000 episodes -> 100/seg)
 * - Numbered episode list with direct sequential playback into Fullscreen Player
 * - Dedicated In-Book Search view (e.g. searching "258" -> click to play right from ep 258 in ascending order)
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
    LaunchedEffect(state.selectedSegmentIndex, state.sortAscending) {
        listState.scrollToItem(0)
    }

    val segments = state.segments
    val activeSegment = state.activeSegment
    val segStartOffset = activeSegment?.startOffset ?: 0

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("audiobook_detail_screen")
    ) {
        // 1. Minimalist Top Title Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("audiobook_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回有声书列表",
                    tint = tokens.textPrimary
                )
            }
            Text(
                text = album.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            )
        }

        // 1b. Clean Audiobook Visual Info Header (Cover + Title + Narrator + Count + Overview)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AlbumArtThumb(imageUrl = album.imageUrl, sizeDp = 84, cornerDp = 12)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = album.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val metaParts = listOfNotNull(
                    album.artist.takeIf { it.isNotBlank() },
                    album.year?.toString(),
                    state.totalEpisodes.takeIf { it > 0 }?.let { "共 $it 集" }
                )
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
                                color = tokens.accent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(tokens.accentSoft)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (album.overview.isNotBlank()) {
                    Text(
                        text = album.overview,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (showSubscriptionAction) {
                    Spacer(Modifier.height(4.dp))
                    if (isSubscribed) {
                        OutlinedButton(
                            onClick = onToggleSubscription,
                            enabled = !isTogglingSubscription,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = tokens.accentSoft.copy(alpha = 0.55f),
                                contentColor = tokens.accent
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("audiobook_subscribe_btn")
                        ) {
                            if (isTogglingSubscription) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = tokens.accent
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "已订阅更新",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    } else {
                        Button(
                            onClick = onToggleSubscription,
                            enabled = !isTogglingSubscription,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.onAccent
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("audiobook_subscribe_btn")
                        ) {
                            if (isTogglingSubscription) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = tokens.onAccent
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.NotificationsNone,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "订阅更新提醒",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = tokens.border.copy(alpha = 0.6f), thickness = 0.5.dp)

        // 2. Single-Row Utility Toolbar: Sort | Search | Segmented Range Trigger
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Sort Order Toggle
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleSortOrder)
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .testTag("audiobook_sort_toggle_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SwapVert,
                    contentDescription = "切换正倒序",
                    tint = tokens.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (album.isPodcast) {
                        if (state.sortAscending) "最早优先" else "最新优先"
                    } else {
                        if (state.sortAscending) "从旧到新" else "从新到旧"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = onOpenInBookSearch,
                    modifier = Modifier.testTag("audiobook_inbook_search_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "在当前有声书中搜索集数",
                        tint = tokens.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }

                // Segmented Range Picker Trigger (e.g. "共4000集 ∨" or active range)
                val rangeTriggerLabel = when {
                    state.totalEpisodes <= 0 -> "加载中"
                    segments.size <= 1 -> "共${state.totalEpisodes}集"
                    state.isRangePanelExpanded -> "共${state.totalEpisodes}集"
                    else -> "${activeSegment?.label ?: ""} · 共${state.totalEpisodes}集"
                }
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = segments.size > 1) {
                            onToggleRangePanel(!state.isRangePanelExpanded)
                        }
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                        .testTag("audiobook_range_picker_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = rangeTriggerLabel,
                        style = MaterialTheme.typography.labelLarge,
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
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 3. Expandable Segmented Range Grid (1-50 / 1-100 ... 3901-4000)
        AnimatedVisibility(
            visible = state.isRangePanelExpanded && segments.size > 1,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.surface.copy(alpha = 0.92f))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                val columns = when {
                    maxWidth >= 780.dp -> 6
                    maxWidth >= 540.dp -> 4
                    else -> 3
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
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

        HorizontalDivider(color = tokens.border.copy(alpha = 0.45f), thickness = 0.5.dp)

        // 4. Numbered Episode List
        when {
            state.isLoadingSegment -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = tokens.accent)
                }
            }

            state.error != null && state.episodes.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = state.error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }

            state.episodes.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "当前有声书暂无分集",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("audiobook_episode_list"),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    itemsIndexed(state.episodes, key = { idx, track -> "${segStartOffset}_${idx}_${track.id}" }) { idx, track ->
                        val isPlaying = currentPlayingTrackId == track.id
                        val displayNum = AudiobookPagination.displayEpisodeNumber(
                            segmentStartOffset = segStartOffset,
                            indexInSegment = idx,
                            totalEpisodes = state.totalEpisodes.coerceAtLeast(state.episodes.size),
                            sortAscending = state.sortAscending
                        )
                        val ascendingOffset = AudiobookPagination.ascendingIndexForSegmentItem(
                            segmentStartOffset = segStartOffset,
                            indexInSegment = idx,
                            totalEpisodes = state.totalEpisodes.coerceAtLeast(state.episodes.size),
                            sortAscending = state.sortAscending
                        )
                        val hasResume = track.playbackPositionMs > 3_000L

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isPlaying) tokens.accentSoft.copy(alpha = 0.35f) else Color.Transparent
                                )
                                .clickable { onPlayEpisode(track, ascendingOffset) }
                                .padding(horizontal = 14.dp, vertical = 13.dp)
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
                                                .background(tokens.accentSoft)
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
                            modifier = Modifier.padding(start = 52.dp)
                        )
                    }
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
