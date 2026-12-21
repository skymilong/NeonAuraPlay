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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import com.example.ui.theme.KtvTheme

private val RankGold = Color(0xFFFFC107)
private val RankSilver = Color(0xFFB0BEC5)
private val RankBronze = Color(0xFFD48B57)
private val ReviewAmber = Color(0xFFFFB74D)

/**
 * Chart Detail Screen for music-bridge charts.
 * Reuses NeonAuraPlay's unified card/surface language and supports:
 * - Instant lossless playback for pre-matched Jellyfin items
 * - Proxy preview streaming fallback when streamUrl is available
 * - One-tap track import request + live queue/download progress badges
 * - Filter toggle ("仅看已入库") & one-tap "同步为歌单"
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("chart_detail_screen")
    ) {
        // Top navigation bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("chart_detail_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回发现页",
                    tint = tokens.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = detail.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = listOfNotNull(
                    detail.source.takeIf { it.isNotBlank() },
                    detail.updatedAt.takeIf { it.isNotBlank() }?.let { "更新 $it" }
                ).joinToString(" · ")
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            OutlinedButton(
                onClick = onOpenImportTasks,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.testTag("chart_detail_import_progress_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.CloudDownload,
                    contentDescription = "补全进度",
                    tint = if (chartHubState.activeImportCount > 0) ElectricCyan else tokens.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (chartHubState.activeImportCount > 0) {
                        "进度 (${chartHubState.activeImportCount})"
                    } else {
                        "补全进度"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (chartHubState.activeImportCount > 0) ElectricCyan else tokens.textPrimary
                )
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
                        color = tokens.accent
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "刷新榜单",
                        tint = tokens.textSecondary
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Chart Summary Card
            item(key = "chart_hero_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(tokens.cardCorner))
                        .background(tokens.surface)
                        .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AlbumArtThumb(imageUrl = detail.coverUrl, sizeDp = 92, cornerDp = 14)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (detail.source.isNotBlank()) {
                                    Text(
                                        text = detail.source,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.accent,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(tokens.accentSoft)
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = "共 $totalCount 首",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary
                                )
                            }

                            Text(
                                text = detail.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.textPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "曲库已收录 $matchedCount / $totalCount 首",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldReady,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${(matchRatio * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { matchRatio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = EmeraldReady,
                                trackColor = tokens.surfaceElevated
                            )
                        }
                    }

                    // Action controls row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onPlayAll,
                            enabled = displayedTracks.isNotEmpty(),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.onAccent
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("chart_play_all_btn")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (chartHubState.onlyMatchedFilter) "无损连播" else "播放全部",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        FilterChip(
                            selected = chartHubState.onlyMatchedFilter,
                            onClick = onToggleOnlyMatched,
                            label = {
                                Text(
                                    text = "仅看已入库",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.FilterList,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("chart_only_matched_chip")
                        )

                        Spacer(Modifier.weight(1f))

                        if (jellyfinConfigured) {
                            OutlinedButton(
                                onClick = onSyncPlaylist,
                                enabled = matchedCount > 0 && !chartHubState.isSyncingPlaylist,
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("chart_sync_playlist_btn")
                            ) {
                                if (chartHubState.isSyncingPlaylist) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        Icons.AutoMirrored.Filled.PlaylistAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Text("存歌单", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // Loading / Error / Empty states
            if (chartHubState.isLoadingDetail && detail.tracks.isEmpty()) {
                item(key = "chart_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = tokens.accent)
                            Text("正在加载榜单曲目与匹配状态...", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                        }
                    }
                }
            } else if (!chartHubState.detailError.isNullOrBlank() && detail.tracks.isEmpty()) {
                item(key = "chart_error") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(tokens.cardCorner))
                            .background(tokens.surface)
                            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(28.dp))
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
                            .clip(RoundedCornerShape(tokens.cardCorner))
                            .background(tokens.surface)
                            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                            .padding(24.dp),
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
                // Track List Container
                items(
                    items = displayedTracks,
                    key = { "chart_track_${it.uniqueKey}" }
                ) { track ->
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
                }
            }

            item { Spacer(Modifier.height(18.dp)) }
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
            .clip(RoundedCornerShape(14.dp))
            .background(if (isPlaying) tokens.accentSoft.copy(alpha = 0.45f) else tokens.surface)
            .border(
                width = if (isPlaying) 1.dp else tokens.borderWidth,
                color = if (isPlaying) tokens.accent.copy(alpha = 0.6f) else tokens.border,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 9.dp)
            .testTag("chart_track_row_${track.rank}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Rank number
        Box(
            modifier = Modifier.width(26.dp),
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
                    fontWeight = if (track.rank <= 3) FontWeight.ExtraBold else FontWeight.SemiBold
                )
            }
        }

        // Cover art
        AlbumArtThumb(imageUrl = track.coverUrl, sizeDp = 44, cornerDp = 8)

        // Track title + artist + quality badge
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
                    color = com.example.ui.theme.ErrorCrimson.copy(alpha = 0.16f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chart_track_retry_${track.rank}")
                ) {
                    Text(
                        text = "重试补全",
                        style = MaterialTheme.typography.labelSmall,
                        color = com.example.ui.theme.ErrorCrimson,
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
