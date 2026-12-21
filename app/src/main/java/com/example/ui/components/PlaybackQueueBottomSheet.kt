package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.QueueItemEntity
import com.example.data.model.AppMode
import com.example.data.model.MusicPlayMode
import com.example.data.model.QueueItemStatus
import com.example.data.model.VideoSubMode
import com.example.ui.screens.AlbumArtThumb
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SpotlightGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MusicUiState
import com.example.viewmodel.VideoHubUiState

/**
 * Mainstream player bottom sheet launched directly from the Docked Mini Player Bar's
 * queue button — supports Music Queue, Video Cinema Playlist, and KTV Queue cleanly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackQueueBottomSheet(
    appMode: AppMode,
    videoSubMode: VideoSubMode,
    musicState: MusicUiState,
    videoHubState: VideoHubUiState,
    ktvQueue: List<QueueItemEntity>,
    onDismiss: () -> Unit,
    onPlayMusicIndex: (Int) -> Unit,
    onRemoveMusicIndex: (Int) -> Unit,
    onCycleMusicPlayMode: () -> Unit,
    onClearMusicQueue: () -> Unit,
    onPlayCinemaIndex: (Int) -> Unit,
    onPinKtvItem: (Long) -> Unit,
    onRemoveKtvItem: (Long) -> Unit,
    onClearKtvQueue: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tokens = KtvTheme.tokens
    val accent = tokens.accent
    val accentSoft = tokens.accentSoft
    val isVideoCinema = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA
    val isVideoKtv = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.KTV

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("mini_player_queue_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.68f)
                .navigationBarsPadding()
        ) {
            when {
                appMode == AppMode.MUSIC -> {
                    val listState = rememberLazyListState()
                    LaunchedEffect(musicState.currentIndex, musicState.queue.size) {
                        if (musicState.currentIndex in musicState.queue.indices) {
                            runCatching {
                                listState.scrollToItem((musicState.currentIndex - 2).coerceAtLeast(0))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "当前播放列表 (${musicState.queue.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = musicState.selectedLibrary?.name?.let { "媒体库：$it" } ?: "当前队列",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                onClick = onCycleMusicPlayMode,
                                shape = RoundedCornerShape(999.dp),
                                color = ObsidianSurfaceElevated,
                                modifier = Modifier
                                    .border(0.8.dp, ObsidianBorder, RoundedCornerShape(999.dp))
                                    .testTag("queue_sheet_play_mode_btn")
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
                                        tint = accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = musicState.playMode.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            if (musicState.queue.isNotEmpty()) {
                                IconButton(
                                    onClick = onClearMusicQueue,
                                    modifier = Modifier.testTag("queue_sheet_clear_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteSweep,
                                        contentDescription = "清空播放列表",
                                        tint = ErrorCrimson
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        color = ObsidianBorder.copy(alpha = 0.65f),
                        modifier = Modifier.padding(top = 8.dp)
                    )

                    if (musicState.queue.isEmpty()) {
                        EmptyQueueSheetState(
                            title = "播放列表为空",
                            subtitle = "去发现页、榜单或搜索选一首歌开始播放吧"
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            itemsIndexed(
                                items = musicState.queue,
                                key = { idx, track -> "${idx}_${track.id}" }
                            ) { idx, track ->
                                val isCurrent = idx == musicState.currentIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isCurrent) accentSoft.copy(alpha = 0.72f) else Color.Transparent)
                                        .clickable { onPlayMusicIndex(idx) }
                                        .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp)
                                        .testTag("queue_sheet_item_$idx"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AlbumArtThumb(imageUrl = track.imageUrl, sizeDp = 42, cornerDp = 8)
                                    Spacer(Modifier.width(11.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (isCurrent) {
                                                Icon(
                                                    imageVector = Icons.Default.GraphicEq,
                                                    contentDescription = "正在播放",
                                                    tint = accent,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                            Text(
                                                text = track.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isCurrent) accent else TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (track.isChartPreview) {
                                                Text(
                                                    text = "试听",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SpotlightGold,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(SpotlightGold.copy(alpha = 0.14f))
                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = listOf(track.artist, track.album)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" · ")
                                                .ifBlank { "未知歌手" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveMusicIndex(idx) },
                                        modifier = Modifier.testTag("queue_sheet_remove_$idx")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "从播放列表移除",
                                            tint = TextMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    color = ObsidianBorder.copy(alpha = 0.35f),
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                )
                            }
                        }
                    }
                }

                isVideoCinema -> {
                    val playlist = videoHubState.activePlaylist
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "当前片单 (${playlist.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.65f))
                    if (playlist.isEmpty()) {
                        EmptyQueueSheetState(
                            title = "当前片单为空",
                            subtitle = "从视频库选择影片或剧集开始观影"
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            itemsIndexed(playlist, key = { idx, item -> "${idx}_${item.mediaKey}" }) { idx, item ->
                                val isCurrent = idx == videoHubState.activePlaylistIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isCurrent) accentSoft.copy(alpha = 0.7f) else Color.Transparent)
                                        .clickable {
                                            onPlayCinemaIndex(idx)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isCurrent) Icons.Default.GraphicEq else Icons.Default.Movie,
                                        contentDescription = null,
                                        tint = if (isCurrent) accent else TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isCurrent) accent else TextPrimary,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.subtitle.isNotBlank()) {
                                            Text(
                                                text = item.subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(
                                    color = ObsidianBorder.copy(alpha = 0.35f),
                                    thickness = 0.5.dp
                                )
                            }
                        }
                    }
                }

                isVideoKtv -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "已点排麦 (${ktvQueue.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        if (ktvQueue.isNotEmpty()) {
                            IconButton(onClick = onClearKtvQueue) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = "清空排麦", tint = ErrorCrimson)
                            }
                        }
                    }
                    HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.65f))
                    if (ktvQueue.isEmpty()) {
                        EmptyQueueSheetState(
                            title = "排麦队列为空",
                            subtitle = "去点歌台或扫码点歌添加想唱的曲目"
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            itemsIndexed(ktvQueue, key = { _, item -> item.id }) { idx, item ->
                                val isPlaying = item.status == QueueItemStatus.PLAYING.name
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isPlaying) accentSoft.copy(alpha = 0.7f) else Color.Transparent)
                                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isPlaying) accent else TextMuted,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.width(24.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isPlaying) accent else TextPrimary,
                                            fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.orderedBy} · ${if (isPlaying) "演唱中" else "第 ${item.roundIndex} 轮"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isPlaying) EmeraldReady else ElectricCyan
                                        )
                                    }
                                    if (!isPlaying) {
                                        IconButton(onClick = { onPinKtvItem(item.id) }) {
                                            Icon(Icons.Default.VerticalAlignTop, contentDescription = "置顶插播", tint = SpotlightGold, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onRemoveKtvItem(item.id) }) {
                                            Icon(Icons.Default.Close, contentDescription = "移除", tint = TextMuted, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.35f), thickness = 0.5.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyQueueSheetState(
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}
