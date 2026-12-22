package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.JellyfinConfig
import com.example.data.model.SubscriptionHubUiState
import com.example.data.model.SubscriptionUpdateItem
import com.example.data.network.JellyfinApiClient
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme

/**
 * Compact banner shown at the top of the Audiobook library home screen ONLY when
 * `music-bridge` is configured and there are unread or recent subscription updates.
 */
@Composable
fun AudiobookSubscriptionUpdatesBanner(
    subscriptionState: SubscriptionHubUiState,
    onOpenUpdates: () -> Unit,
    onMarkAllRead: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val latest = subscriptionState.updates.firstOrNull()
    val hasUnread = subscriptionState.unreadCount > 0

    Surface(
        onClick = onOpenUpdates,
        shape = RoundedCornerShape(14.dp),
        color = if (hasUnread) tokens.accentSoft.copy(alpha = 0.65f) else tokens.surface,
        border = BorderStroke(
            width = tokens.borderWidth,
            color = if (hasUnread) tokens.accent.copy(alpha = 0.45f) else tokens.border
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .testTag("audiobook_subscription_updates_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (hasUnread) tokens.accent else tokens.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (hasUnread) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                    contentDescription = "订阅更新提醒",
                    tint = if (hasUnread) tokens.onAccent else tokens.accent,
                    modifier = Modifier.size(20.dp)
                )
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
                        text = if (hasUnread) {
                            "订阅更新 · ${subscriptionState.unreadCount} 条未读"
                        } else {
                            "订阅更新 · 近 7 天 ${subscriptionState.updates.size} 期"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hasUnread) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(ErrorCrimson)
                        )
                    }
                }
                if (latest != null) {
                    Text(
                        text = listOfNotNull(
                            latest.albumName.takeIf { it.isNotBlank() },
                            latest.title.takeIf { it.isNotBlank() }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (hasUnread) {
                TextButton(
                    onClick = onMarkAllRead,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("audiobook_banner_mark_all_read_btn")
                ) {
                    Text(
                        text = "全部已读",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.accent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "查看订阅更新",
                    tint = tokens.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Material 3 ModalBottomSheet showing recent audiobook/podcast subscription updates
 * synced via `music-bridge` (`GET /api/v1/subscriptions/updates`), with one-tap play + read ack
 * and multi-device "全部已读".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionUpdatesBottomSheet(
    subscriptionState: SubscriptionHubUiState,
    jellyfinConfig: JellyfinConfig,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onMarkAllRead: () -> Unit,
    onPlayUpdate: (SubscriptionUpdateItem) -> Unit,
    onOpenAlbum: (SubscriptionUpdateItem) -> Unit
) {
    val tokens = KtvTheme.tokens
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surface,
        contentColor = tokens.textPrimary,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(tokens.textMuted.copy(alpha = 0.45f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 280.dp, max = 620.dp)
                .padding(bottom = 16.dp)
                .testTag("subscription_updates_sheet")
        ) {
            // Header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 8.dp, top = 4.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "订阅更新提醒",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        if (subscriptionState.unreadCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(ErrorCrimson)
                                    .padding(horizontal = 7.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "${subscriptionState.unreadCount} 未读",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append("已订阅 ${subscriptionState.subscribedCount} 张专辑")
                            if (subscriptionState.updates.isNotEmpty()) {
                                append(" · 近 7 天更新 ${subscriptionState.updates.size} 期")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (subscriptionState.unreadCount > 0) {
                        TextButton(
                            onClick = onMarkAllRead,
                            enabled = !subscriptionState.isSyncingAck,
                            modifier = Modifier.testTag("subscription_mark_all_read_btn")
                        ) {
                            if (subscriptionState.isSyncingAck) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = tokens.accent
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.DoneAll,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "全部已读",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.accent,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !subscriptionState.isLoading,
                        modifier = Modifier.testTag("subscription_refresh_btn")
                    ) {
                        if (subscriptionState.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = tokens.accent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "刷新订阅更新",
                                tint = tokens.textSecondary
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = tokens.border.copy(alpha = 0.6f), thickness = 0.5.dp)

            if (!subscriptionState.error.isNullOrBlank()) {
                Text(
                    text = subscriptionState.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = ErrorCrimson,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                )
            }

            when {
                subscriptionState.isLoading && subscriptionState.updates.isEmpty() -> {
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
                                text = "正在同步有声书订阅更新...",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }

                subscriptionState.updates.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 44.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(tokens.surfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsNone,
                                    contentDescription = null,
                                    tint = tokens.textMuted,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = if (subscriptionState.subscribedCount == 0) {
                                    "还没有订阅有声书专辑"
                                } else {
                                    "近 7 天暂无新的更新节目"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (subscriptionState.subscribedCount == 0) {
                                    "打开任意有声书详情页点击「订阅更新」，新节目上架后每次打开 App 都会自动提醒你。"
                                } else {
                                    "已为你关注 ${subscriptionState.subscribedCount} 张专辑，有新节目时打开 App 会自动弹出红点提醒。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = subscriptionState.updates,
                            key = { it.itemId }
                        ) { item ->
                            SubscriptionUpdateRow(
                                item = item,
                                jellyfinConfig = jellyfinConfig,
                                onPlay = {
                                    onPlayUpdate(item)
                                    onDismiss()
                                },
                                onOpenAlbum = {
                                    onOpenAlbum(item)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubscriptionUpdateRow(
    item: SubscriptionUpdateItem,
    jellyfinConfig: JellyfinConfig,
    onPlay: () -> Unit,
    onOpenAlbum: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val coverUrl = remember(item.itemId, item.primaryImageTag, item.albumId, jellyfinConfig.serverUrl, jellyfinConfig.apiKey) {
        JellyfinApiClient.buildPrimaryImageUrl(
            config = jellyfinConfig,
            itemId = item.itemId,
            imageTag = item.primaryImageTag,
            maxWidth = 240
        ) ?: item.albumId.takeIf { it.isNotBlank() }?.let { aid ->
            JellyfinApiClient.buildPrimaryImageUrl(config = jellyfinConfig, itemId = aid, maxWidth = 240)
        }
    }
    val durationLabel = remember(item.durationSec) {
        formatSubscriptionDurationSec(item.durationSec)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (item.isUnread) tokens.accentSoft.copy(alpha = 0.48f) else tokens.surfaceElevated)
            .border(
                width = tokens.borderWidth,
                color = if (item.isUnread) tokens.accent.copy(alpha = 0.42f) else tokens.border,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onPlay)
            .padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
            .testTag("subscription_update_item_${item.itemId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Cover thumbnail with unread dot + subtle play badge
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Headphones,
                contentDescription = null,
                tint = tokens.textMuted,
                modifier = Modifier.size(24.dp)
            )
            if (!coverUrl.isNullOrBlank()) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
            if (item.isUnread) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(ErrorCrimson)
                )
            }
        }

        Spacer(Modifier.width(11.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (item.isUnread) FontWeight.Bold else FontWeight.Medium,
                color = tokens.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (item.albumName.isNotBlank()) {
                Text(
                    text = item.albumName,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val metaText = listOfNotNull(
                    durationLabel.takeIf { it.isNotEmpty() },
                    item.formattedDate.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                if (metaText.isNotEmpty()) {
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.hasLyrics) {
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
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "字幕",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.accent,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (item.albumId.isNotBlank()) {
            IconButton(
                onClick = onOpenAlbum,
                modifier = Modifier.testTag("subscription_open_album_${item.itemId}")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "进入专辑",
                    tint = tokens.textMuted
                )
            }
        }
    }
}

private fun formatSubscriptionDurationSec(totalSec: Int): String {
    if (totalSec <= 0) return ""
    val hours = totalSec / 3600
    val minutes = (totalSec % 3600) / 60
    val seconds = totalSec % 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%d:%02d", minutes, seconds)
    }
}
