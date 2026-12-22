package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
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
import com.example.data.model.HomeConnectionStatus
import com.example.data.model.JellyfinTrack
import com.example.data.model.MediaFileParser
import com.example.data.model.MusicCacheUiState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val OfflineAmber = Color(0xFFF59E0B)

/**
 * Compact Home Screen top bar combining live server/offline connection status + cache summary
 * alongside a tactile overall refresh / reconnect button.
 */
@Composable
fun MusicHomeStatusRefreshBar(
    connectionStatus: HomeConnectionStatus,
    serverName: String,
    lastSyncAtMs: Long,
    musicCacheState: MusicCacheUiState,
    isRefreshing: Boolean,
    onRefreshAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val effectiveStatus = if (isRefreshing) HomeConnectionStatus.SYNCING else connectionStatus
    val dotColor = when (effectiveStatus) {
        HomeConnectionStatus.ONLINE -> EmeraldReady
        HomeConnectionStatus.SYNCING -> tokens.accent
        HomeConnectionStatus.OFFLINE -> OfflineAmber
        HomeConnectionStatus.IDLE -> tokens.textMuted
    }
    val statusHeadline = when (effectiveStatus) {
        HomeConnectionStatus.ONLINE -> "已连接 · ${serverName.ifBlank { "Jellyfin" }}"
        HomeConnectionStatus.SYNCING -> "正在刷新同步..."
        HomeConnectionStatus.OFFLINE -> "离线缓存模式 · 暂无法连接服务"
        HomeConnectionStatus.IDLE -> "准备连接 ${serverName.ifBlank { "Jellyfin" }}"
    }
    val syncTimeLabel = remember(lastSyncAtMs) {
        if (lastSyncAtMs <= 0L) "" else {
            runCatching {
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastSyncAtMs))
            }.getOrDefault("")
        }
    }
    val subtitleText = remember(
        musicCacheState.playableCount,
        musicCacheState.audioUsedBytes,
        syncTimeLabel,
        effectiveStatus
    ) {
        val parts = mutableListOf<String>()
        if (musicCacheState.playableCount > 0) {
            val sizeLabel = if (musicCacheState.audioUsedBytes > 0L) {
                " (${MediaFileParser.formatFileSize(musicCacheState.audioUsedBytes)})"
            } else {
                ""
            }
            parts += "本地可播 ${musicCacheState.playableCount} 首$sizeLabel"
        } else {
            parts += "边听边自动缓存，断网可播"
        }
        if (syncTimeLabel.isNotBlank() && effectiveStatus != HomeConnectionStatus.SYNCING) {
            parts += "更新于 $syncTimeLabel"
        }
        parts.joinToString(" · ")
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (effectiveStatus == HomeConnectionStatus.OFFLINE) {
            OfflineAmber.copy(alpha = 0.12f)
        } else {
            tokens.surface
        },
        border = BorderStroke(
            width = tokens.borderWidth,
            color = if (effectiveStatus == HomeConnectionStatus.OFFLINE) {
                OfflineAmber.copy(alpha = 0.45f)
            } else {
                tokens.border
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_status_refresh_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                when (effectiveStatus) {
                    HomeConnectionStatus.SYNCING -> CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = dotColor
                    )
                    HomeConnectionStatus.OFFLINE -> Icon(
                        imageVector = Icons.Default.CloudOff,
                        contentDescription = "离线状态",
                        tint = dotColor,
                        modifier = Modifier.size(18.dp)
                    )
                    HomeConnectionStatus.ONLINE -> Icon(
                        imageVector = Icons.Default.CloudDone,
                        contentDescription = "在线已连接",
                        tint = dotColor,
                        modifier = Modifier.size(18.dp)
                    )
                    HomeConnectionStatus.IDLE -> Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = statusHeadline,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (effectiveStatus == HomeConnectionStatus.OFFLINE) OfflineAmber else tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = onRefreshAll,
                enabled = !isRefreshing,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (effectiveStatus == HomeConnectionStatus.OFFLINE) {
                        OfflineAmber.copy(alpha = 0.65f)
                    } else {
                        tokens.accent.copy(alpha = 0.45f)
                    }
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("home_overall_refresh_btn")
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = tokens.accent
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = if (effectiveStatus == HomeConnectionStatus.OFFLINE) OfflineAmber else tokens.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (effectiveStatus == HomeConnectionStatus.OFFLINE) "重连" else "刷新",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (effectiveStatus == HomeConnectionStatus.OFFLINE) OfflineAmber else tokens.accent,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Dedicated offline playback section shown at the top of Discover when Jellyfin is unreachable,
 * letting the user immediately play any track cached via stream-and-cache.
 */
@Composable
fun OfflineCachedTracksSection(
    musicCacheState: MusicCacheUiState,
    currentTrackId: String?,
    onPlayTrack: (JellyfinTrack) -> Unit,
    onPlayAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.cardCorner))
            .background(tokens.surface)
            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
            .padding(14.dp)
            .testTag("offline_cached_tracks_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.OfflinePin,
                    contentDescription = null,
                    tint = EmeraldReady,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "本地已缓存 · 离线可播 (${musicCacheState.cachedTracks.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "以下曲目已完整缓存在本机，无需连接 Jellyfin 即可播放",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary
                    )
                }
            }
            if (musicCacheState.cachedTracks.isNotEmpty()) {
                Button(
                    onClick = onPlayAll,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = tokens.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("offline_play_all_btn")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("播放全部", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }

        if (musicCacheState.cachedTracks.isEmpty()) {
            Text(
                text = "还没有完整缓存到本地的曲目。恢复网络后正常听歌，App 会自动边听边缓存。",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                musicCacheState.cachedTracks.take(8).forEach { track ->
                    val isCurrent = track.id == currentTrackId
                    val bytes = musicCacheState.perTrackBytes[track.id] ?: 0L
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isCurrent) tokens.accentSoft else tokens.surfaceElevated)
                            .clickable { onPlayTrack(track) }
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                            .testTag("offline_cached_track_${track.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "播放离线缓存曲目",
                            tint = if (isCurrent) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCurrent) tokens.accent else tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = listOfNotNull(
                                    track.artist.takeIf { it.isNotBlank() },
                                    track.album.takeIf { it.isNotBlank() }
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (bytes > 0L) {
                            Text(
                                text = MediaFileParser.formatFileSize(bytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Settings card for inspecting local stream-and-cache audio storage + metadata/lyrics cache,
 * viewing individual cached tracks, adjusting the LRU space cap, and clearing local cache.
 */
@Composable
fun MusicCacheSettingsCard(
    musicCacheState: MusicCacheUiState,
    configuredMaxMb: Int,
    onRefreshStats: () -> Unit,
    onUpdateMaxMb: (Int) -> Unit,
    onPlayCachedTrack: (JellyfinTrack) -> Unit,
    onRemoveCachedTrack: (String) -> Unit,
    onClearAllCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showTracksDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    val totalText = if (musicCacheState.totalUsedBytes > 0L) {
        MediaFileParser.formatFileSize(musicCacheState.totalUsedBytes)
    } else {
        "0 B"
    }
    val audioText = if (musicCacheState.audioUsedBytes > 0L) {
        MediaFileParser.formatFileSize(musicCacheState.audioUsedBytes)
    } else {
        "0 B"
    }
    val metaText = if (musicCacheState.metadataUsedBytes > 0L) {
        MediaFileParser.formatFileSize(musicCacheState.metadataUsedBytes)
    } else {
        "0 B"
    }
    val limitLabel = if (configuredMaxMb >= 1024) "${configuredMaxMb / 1024} GB" else "$configuredMaxMb MB"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("settings_music_cache_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Storage,
                    contentDescription = null,
                    tint = EmeraldReady,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "本地音频与元数据缓存",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            IconButton(
                onClick = onRefreshStats,
                modifier = Modifier.testTag("settings_cache_refresh_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "刷新缓存统计",
                    tint = TextSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        // Storage usage summary box
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianSurfaceElevated)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "已占空间：$totalText / $limitLabel",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "可离线播放 ${musicCacheState.playableCount} 首",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldReady,
                    fontWeight = FontWeight.SemiBold
                )
            }
            LinearProgressIndicator(
                progress = { musicCacheState.usageRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = EmeraldReady,
                trackColor = ObsidianBorder
            )
            Text(
                text = buildString {
                    append("音频边听边存：$audioText · 元数据与歌词：$metaText")
                    if (musicCacheState.partialCachedCount > 0) {
                        append(" · 缓冲片段 ${musicCacheState.partialCachedCount} 项")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Text(
                text = "在线听歌或听有声书时自动落盘，连不上 Jellyfin 时已完整缓存的曲目与歌词可直接离线播放。",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }

        // Cache limit chips
        Text(
            text = "音频缓存空间上限（超出自动按 LRU 清理旧缓存）",
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                512 to "512 MB",
                1024 to "1 GB",
                2048 to "2 GB",
                5120 to "5 GB"
            ).forEach { (mb, label) ->
                FilterChip(
                    selected = configuredMaxMb == mb,
                    onClick = { onUpdateMaxMb(mb) },
                    label = { Text(label) },
                    modifier = Modifier.testTag("settings_cache_limit_$mb")
                )
            }
        }

        // Action buttons: Inspect cached list & Clear all cache
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    onRefreshStats()
                    showTracksDialog = true
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_view_cached_tracks_btn")
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(5.dp))
                Text("查看缓存 (${musicCacheState.playableCount})", maxLines = 1)
            }
            OutlinedButton(
                onClick = { showClearConfirmDialog = true },
                enabled = !musicCacheState.isClearing && musicCacheState.totalUsedBytes > 0L,
                border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorCrimson),
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_clear_music_cache_btn")
            ) {
                if (musicCacheState.isClearing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = ErrorCrimson
                    )
                } else {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(17.dp))
                }
                Spacer(Modifier.width(5.dp))
                Text("清理缓存", maxLines = 1)
            }
        }
    }

    if (showTracksDialog) {
        AlertDialog(
            onDismissRequest = { showTracksDialog = false },
            containerColor = ObsidianSurface,
            title = {
                Text(
                    text = "已缓存可离线播放曲目 (${musicCacheState.cachedTracks.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                if (musicCacheState.cachedTracks.isEmpty()) {
                    Text(
                        text = "当前还没有完整缓存到本地的曲目。平时听歌或听有声书时会自动边听边存，播完或缓冲完毕后就会出现在这里。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(musicCacheState.cachedTracks, key = { it.id }) { track ->
                            val sizeBytes = musicCacheState.perTrackBytes[track.id] ?: 0L
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ObsidianSurfaceElevated)
                                    .clickable {
                                        onPlayCachedTrack(track)
                                        showTracksDialog = false
                                    }
                                    .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "播放",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = listOfNotNull(
                                        track.artist.takeIf { it.isNotBlank() },
                                        sizeBytes.takeIf { it > 0L }?.let { MediaFileParser.formatFileSize(it) }
                                    ).joinToString(" · ")
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveCachedTrack(track.id) },
                                    modifier = Modifier.testTag("settings_remove_cached_${track.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "删除单曲缓存",
                                        tint = ErrorCrimson,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTracksDialog = false }) {
                    Text("关闭")
                }
            },
            dismissButton = if (musicCacheState.totalUsedBytes > 0L) {
                {
                    TextButton(
                        onClick = {
                            showTracksDialog = false
                            showClearConfirmDialog = true
                        }
                    ) {
                        Text("全部清理", color = ErrorCrimson)
                    }
                }
            } else {
                null
            }
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            containerColor = ObsidianSurface,
            title = {
                Text("清理本地缓存", color = TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = "将清空本机约 $totalText 的音频边听边存缓存、离线歌词与目录元数据快照（不会影响 Jellyfin 服务端文件、歌单与收藏）。确认清理吗？",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirmDialog = false
                        onClearAllCache()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorCrimson, contentColor = Color.White),
                    modifier = Modifier.testTag("settings_confirm_clear_music_cache_btn")
                ) {
                    Text("确认清理")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}
