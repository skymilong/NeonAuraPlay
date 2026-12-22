package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChartHubUiState
import com.example.data.model.ChartImportStatus
import com.example.data.model.MediaFileParser
import com.example.data.model.MusicChartTrack
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme

private val RankGold = Color(0xFFFFB300)
private val RankSilver = Color(0xFF90A4AE)
private val RankBronze = Color(0xFFD48B57)
private val ReviewAmber = Color(0xFFFFB74D)

/**
 * Chart Detail Screen for music-bridge charts.
 * Unified immersive visual language matching Album & Audiobook detail pages:
 * - Full-bleed blurred artwork backdrop + vinyl-peek sleeve cover
 * - Top overlay navigation bar with Import Progress pill & Refresh button
 * - Floating action pill straddling the hero/sheet seam (播放全部 | 仅看已入库 | 存歌单)
 * - Rising rounded sheet with circular play-all header and clean borderless ranked rows
 */
@Composable
fun ChartDetailScreen(
    chartHubState: ChartHubUiState,
    currentPlayingTrackId: String?,
    jellyfinConfigured: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenImportTasks: () -> Unit = {},
    onToggleOnlyMatched: () -> Unit,
    onPlayAll: () -> Unit,
    onSyncPlaylist: () -> Unit,
    onPlayTrack: (MusicChartTrack) -> Unit,
    onRequestImport: (MusicChartTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val detail = chartHubState.selectedChart ?: return

    BackHandler(onBack = onBack)

    val displayedTracks = if (chartHubState.onlyMatchedFilter) {
        detail.tracks.filter { it.isMatchedInLibrary }
    } else {
        detail.tracks
    }
    val totalCount = detail.effectiveTrackCount
    val matchedCount = detail.effectiveMatchedCount
    val matchRatio = if (totalCount > 0) (matchedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 0f

    val floatingActions = buildList {
        add(
            HeroFloatingPillAction(
                icon = Icons.Default.PlayArrow,
                label = if (chartHubState.onlyMatchedFilter) "无损连播" else "播放全部",
                highlighted = true,
                enabled = displayedTracks.isNotEmpty(),
                testTag = "chart_play_all_btn",
                onClick = onPlayAll
            )
        )
        add(
            HeroFloatingPillAction(
                icon = Icons.Default.FilterList,
                label = if (chartHubState.onlyMatchedFilter) "已看入库" else "仅看已入库",
                highlighted = chartHubState.onlyMatchedFilter,
                testTag = "chart_only_matched_chip",
                onClick = onToggleOnlyMatched
            )
        )
        if (jellyfinConfigured) {
            add(
                HeroFloatingPillAction(
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    label = "存歌单",
                    enabled = matchedCount > 0 && !chartHubState.isSyncingPlaylist,
                    loading = chartHubState.isSyncingPlaylist,
                    testTag = "chart_sync_playlist_btn",
                    onClick = onSyncPlaylist
                )
            )
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
            .testTag("chart_detail_screen"),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // 1. Immersive Blurred Cover Hero + Vinyl-Peek Cover + Floating Action Pill
        item(key = "chart_immersive_hero") {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        ImmersiveBlurredHeroBackdrop(
                            imageUrl = detail.coverUrl,
                            modifier = Modifier.matchParentSize()
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 60.dp)
                        ) {
                            // Top Hero Overlay Nav Bar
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
                                        modifier = Modifier.testTag("chart_detail_back_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "返回发现页",
                                            tint = Color.White
                                        )
                                    }
                                    Text(
                                        text = "榜单",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Surface(
                                        onClick = onOpenImportTasks,
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.White.copy(alpha = 0.16f),
                                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.24f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("chart_detail_import_progress_btn")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CloudDownload,
                                                contentDescription = "补全进度",
                                                tint = if (chartHubState.activeImportCount > 0) ElectricCyan else Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = if (chartHubState.activeImportCount > 0) {
                                                    "进度 (${chartHubState.activeImportCount})"
                                                } else {
                                                    "补全进度"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (chartHubState.activeImportCount > 0) ElectricCyan else Color.White,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = onRefresh,
                                        enabled = !chartHubState.isLoadingDetail,
                                        modifier = Modifier.testTag("chart_detail_refresh_btn")
                                    ) {
                                        if (chartHubState.isLoadingDetail) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = Color.White
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = "刷新榜单",
                                                tint = Color.White
                                            )
                                        }
                                    }
                                }
                            }

                            // Vinyl-Peek Cover + Right Metadata Block
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                VinylPeekCoverArtwork(
                                    imageUrl = detail.coverUrl,
                                    fallbackIcon = Icons.Default.Leaderboard,
                                    sizeDp = 112
                                )

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        if (detail.source.isNotBlank()) {
                                            Text(
                                                text = detail.source,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color.White.copy(alpha = 0.20f))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = "共 $totalCount 首",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.78f)
                                        )
                                    }

                                    Text(
                                        text = detail.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    if (detail.updatedAt.isNotBlank()) {
                                        Text(
                                            text = "更新 ${detail.updatedAt}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.70f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "曲库已收录 $matchedCount / $totalCount 首",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color(0xFF7CF4B8),
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "${(matchRatio * 100).toInt()}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.80f)
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { matchRatio },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(999.dp)),
                                            color = Color(0xFF5EE8A2),
                                            trackColor = Color.White.copy(alpha = 0.22f)
                                        )
                                    }
                                }
                            }
                        }

                        // Rising rounded sheet cap at the bottom of the hero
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

        // 2. Play All Header inside the rising sheet
        if (displayedTracks.isNotEmpty()) {
            item(key = "chart_play_all_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onPlayAll)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                            contentDescription = null,
                            tint = tokens.onAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (chartHubState.onlyMatchedFilter) "无损连播" else "播放全部",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "(${displayedTracks.size})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                    }
                    Text(
                        text = if (chartHubState.onlyMatchedFilter) "仅已入库" else "已收录 $matchedCount 首",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textMuted
                    )
                }
            }
        }

        // 3. Loading / Error / Empty / Ranked Track List
        if (chartHubState.isLoadingDetail && detail.tracks.isEmpty()) {
            item(key = "chart_loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(color = tokens.accent)
                        Text(
                            text = "正在加载榜单曲目与匹配状态...",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }
            }
        } else if (!chartHubState.detailError.isNullOrBlank() && detail.tracks.isEmpty()) {
            item(key = "chart_error") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(30.dp)
                    )
                    Text(
                        text = chartHubState.detailError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textPrimary
                    )
                    OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(999.dp)) {
                        Text("重试加载")
                    }
                }
            }
        } else if (displayedTracks.isEmpty()) {
            item(key = "chart_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (chartHubState.onlyMatchedFilter) {
                            "当前榜单暂无已入库曲目，关闭筛选后可试听或一键补全"
                        } else {
                            "该榜单暂无曲目"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }
        } else {
            itemsIndexed(
                items = displayedTracks,
                key = { _, it -> "chart_track_${it.uniqueKey}" }
            ) { index, track ->
                val isPlaying = currentPlayingTrackId != null && (
                    currentPlayingTrackId == track.jellyfinItemId ||
                        currentPlayingTrackId == "chart_preview:${track.uniqueKey}"
                    )
                ChartTrackRowItem(
                    track = track,
                    isPlaying = isPlaying,
                    onPlay = { onPlayTrack(track) },
                    onRequestImport = { onRequestImport(track) }
                )
                if (index < displayedTracks.lastIndex) {
                    HorizontalDivider(
                        color = tokens.border.copy(alpha = 0.42f),
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(start = 56.dp, end = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartTrackRowItem(
    track: MusicChartTrack,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onRequestImport: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val rankColor = when (track.rank) {
        1 -> RankGold
        2 -> RankSilver
        3 -> RankBronze
        else -> tokens.textMuted
    }
    val canPlayNow = track.isMatchedInLibrary || track.canPreviewStream

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isPlaying) tokens.accentSoft.copy(alpha = 0.35f) else Color.Transparent)
            .clickable(onClick = onPlay)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("chart_track_row_${track.rank}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Rank number or playing indicator
        Box(
            modifier = Modifier.width(28.dp),
            contentAlignment = Alignment.Center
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
                    text = track.rank.toString(),
                    style = MaterialTheme.typography.titleSmall,
                    color = rankColor,
                    fontWeight = if (track.rank <= 3) FontWeight.ExtraBold else FontWeight.Medium
                )
            }
        }

        // Cover art
        AlbumArtThumb(imageUrl = track.coverUrl, sizeDp = 46, cornerDp = 9)

        // Track title + quality badge + artist/album subtitle
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isPlaying) tokens.accent else tokens.textPrimary,
                fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val (badgeLabel, badgeColor) = when {
                    track.isMatchedInLibrary -> "无损" to EmeraldReady
                    track.canPreviewStream -> "试听" to ElectricCyan
                    else -> "未入库" to tokens.textMuted
                }
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
                val metaText = buildList {
                    if (track.artist.isNotBlank()) add(track.artist)
                    if (track.album.isNotBlank()) add(track.album)
                    if (track.durationMs > 0L) add(MediaFileParser.formatDurationMs(track.durationMs))
                }.joinToString(" · ")
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }

        // Trailing action: lossless play icon OR one-tap import / status pill
        when {
            track.isMatchedInLibrary -> {
                IconButton(
                    onClick = onPlay,
                    modifier = Modifier.testTag("chart_track_play_${track.rank}")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.GraphicEq else Icons.Default.PlayArrow,
                        contentDescription = "播放无损版本",
                        tint = tokens.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            track.importStatus.isInFlight -> {
                val label = when {
                    track.importStatus == ChartImportStatus.DOWNLOADING && track.importProgress != null ->
                        "${track.importProgress}%"
                    else -> track.importStatus.label
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(ElectricCyan.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.8.dp,
                        color = ElectricCyan
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            track.importStatus == ChartImportStatus.NEEDS_REVIEW -> {
                Text(
                    text = "待审核",
                    style = MaterialTheme.typography.labelSmall,
                    color = ReviewAmber,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(ReviewAmber.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            track.importStatus == ChartImportStatus.FAILED -> {
                Surface(
                    onClick = onRequestImport,
                    shape = RoundedCornerShape(999.dp),
                    color = ErrorCrimson.copy(alpha = 0.16f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chart_track_retry_${track.rank}")
                ) {
                    Text(
                        text = "重试补全",
                        style = MaterialTheme.typography.labelSmall,
                        color = ErrorCrimson,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canPlayNow) {
                        IconButton(
                            onClick = onPlay,
                            modifier = Modifier.testTag("chart_track_preview_${track.rank}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Headphones,
                                contentDescription = "试听",
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Surface(
                        onClick = onRequestImport,
                        shape = RoundedCornerShape(999.dp),
                        color = tokens.accentSoft,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chart_track_import_${track.rank}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = "一键补全入库",
                                tint = tokens.accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "补全",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
