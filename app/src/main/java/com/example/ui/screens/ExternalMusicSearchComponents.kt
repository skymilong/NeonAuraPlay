package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.model.ChartImportStatus
import com.example.data.model.MediaFileParser
import com.example.data.model.MusicChartTrack
import com.example.data.network.ChartBridgeClient
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SpotlightGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Compact source indicator badge shown on Jellyfin sections when external search is active,
 * visually separating open-source Jellyfin local library results from external bridge results.
 */
@Composable
internal fun LibrarySourceBadge(
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = 0.14f),
        modifier = modifier.border(0.75.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

/**
 * Notice shown when Jellyfin library returned zero songs for the query and external fallback is active.
 */
@Composable
internal fun JellyfinNoMatchFallbackNotice(
    query: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(KtvTheme.tokens.cardCorner)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ObsidianSurface)
            .border(KtvTheme.tokens.borderWidth, ObsidianBorder, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("search_jellyfin_empty_notice"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LibrarySourceBadge(label = "Jellyfin 曲库", tint = EmeraldReady)
        Text(
            text = "本地曲库未找到「$query」，已自动展示外部扩展源结果",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * Distinct header for the external search section, clearly marking non-Jellyfin external origin.
 */
@Composable
internal fun ExternalSearchSectionHeader(
    serviceName: String,
    resultCount: Int,
    activeImportCount: Int,
    isSearching: Boolean,
    onRefreshExternal: () -> Unit,
    onOpenImportTasks: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp)
            .testTag("search_external_section_header"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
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
                    imageVector = Icons.Default.Public,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (resultCount > 0) "外部扩展源 ($resultCount)" else "外部扩展源",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                LibrarySourceBadge(label = "外部来源", tint = ElectricCyan)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onOpenImportTasks,
                    modifier = Modifier.testTag("search_open_import_tasks_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (activeImportCount > 0) "补全进度 ($activeImportCount)" else "补全进度",
                        color = tokens.accent,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(
                    onClick = onRefreshExternal,
                    enabled = !isSearching,
                    modifier = Modifier.testTag("search_external_refresh_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "刷新外部搜索结果",
                        tint = if (isSearching) TextMuted else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Text(
            text = "由自建扩展服务「${serviceName.ifBlank { "外部曲库扩展" }}」提供 · 与 Jellyfin 本地无损库独立区分，支持试听与一键补全入库",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * On-demand CTA shown below Jellyfin hits when Jellyfin found some matches, letting the user
 * optionally expand search to their configured external bridge service.
 */
@Composable
internal fun ExternalSearchPromptBanner(
    query: String,
    serviceName: String,
    onSearchExternal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val shape = RoundedCornerShape(tokens.cardCorner)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(shape)
            .background(ObsidianSurface)
            .border(1.dp, ElectricCyan.copy(alpha = 0.35f), shape)
            .clickable(onClick = onSearchExternal)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("search_external_prompt_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ElectricCyan.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Public,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "没找到想要的歌曲？",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                LibrarySourceBadge(label = "外部来源", tint = ElectricCyan)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "通过「${serviceName.ifBlank { "自建扩展服务" }}」搜索「$query」并一键补全入库",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = tokens.accentSoft,
            modifier = Modifier.border(0.75.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = tokens.accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "搜外部源",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
internal fun ExternalSearchLoadingCard(
    query: String,
    serviceName: String,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val shape = RoundedCornerShape(tokens.cardCorner)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ObsidianSurface)
            .border(tokens.borderWidth, ObsidianBorder, shape)
            .padding(horizontal = 16.dp, vertical = 18.dp)
            .testTag("search_external_loading"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(
            color = ElectricCyan,
            strokeWidth = 2.4.dp,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "正在外部扩展源检索「$query」...",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            Text(
                text = "服务：${serviceName.ifBlank { "外部曲库扩展" }}",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}

/**
 * Individual external search result row with explicit platform badge, library status pill,
 * preview/lossless tap-to-play, and one-tap import ("补全") with live stage feedback.
 */
@Composable
internal fun ExternalSearchTrackRow(
    track: MusicChartTrack,
    onPlay: () -> Unit,
    onRequestImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val cardShape = RoundedCornerShape(tokens.cardCorner)
    val isMatched = track.isMatchedInLibrary
    val isInFlight = track.importStatus.isInFlight
    val sourceBadgeText = track.source.trim().ifEmpty { "外部源" }
    val statusBadgeText = when {
        isMatched -> "已入库·无损"
        isInFlight -> {
            val pct = track.importProgress?.takeIf { it in 1..99 }?.let { " $it%" }.orEmpty()
            "${track.importStatus.label}$pct"
        }
        track.importStatus == ChartImportStatus.NEEDS_REVIEW -> "待审核"
        track.importStatus == ChartImportStatus.FAILED -> "补全失败"
        track.canPreviewStream -> "外部试听"
        else -> "未入库"
    }
    val statusTint = when {
        isMatched -> EmeraldReady
        isInFlight -> tokens.accent
        track.importStatus == ChartImportStatus.FAILED -> MaterialTheme.colorScheme.error
        track.importStatus == ChartImportStatus.NEEDS_REVIEW -> SpotlightGold
        track.canPreviewStream -> ElectricCyan
        else -> TextMuted
    }
    val subtitleText = listOfNotNull(
        track.artist.takeIf { it.isNotBlank() },
        track.album.takeIf { it.isNotBlank() },
        track.durationMs.takeIf { it > 0L }?.let { MediaFileParser.formatDurationMs(it) }
    ).joinToString(" · ")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ObsidianSurface)
            .border(
                width = tokens.borderWidth,
                color = if (isMatched) EmeraldReady.copy(alpha = 0.35f) else ObsidianBorder,
                shape = cardShape
            )
            .clickable(onClick = onPlay)
            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
            .testTag("search_external_track_${track.uniqueKey}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArtThumb(imageUrl = track.coverUrl, sizeDp = 44, cornerDp = 8)
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = ElectricCyan.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = sourceBadgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = statusTint.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = statusBadgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusTint,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            if (subtitleText.isNotBlank()) {
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.width(6.dp))

        when {
            isMatched -> {
                IconButton(
                    onClick = onPlay,
                    modifier = Modifier.testTag("search_external_play_${track.uniqueKey}")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "无损播放 ${track.title}",
                        tint = EmeraldReady,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            isInFlight -> {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = tokens.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            else -> {
                val pillShape = RoundedCornerShape(999.dp)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(pillShape)
                        .clickable(onClick = onRequestImport)
                        .testTag("search_external_import_${track.uniqueKey}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(pillShape)
                            .background(tokens.accentSoft)
                            .border(0.75.dp, tokens.accent.copy(alpha = 0.38f), pillShape)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (track.importStatus == ChartImportStatus.FAILED) {
                                Icons.Default.Refresh
                            } else {
                                Icons.Default.CloudDownload
                            },
                            contentDescription = "补全入库 ${track.title}",
                            tint = tokens.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (track.importStatus == ChartImportStatus.FAILED) "重试" else "补全",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Fallback card allowing direct keyword import submission via `POST /api/v1/requests`
 * when external search returns empty, errors out, or the server hasn't enabled `/api/v1/search` yet.
 */
@Composable
internal fun ExternalSearchFallbackCard(
    query: String,
    serviceName: String,
    isEndpointUnsupported: Boolean,
    errorMessage: String?,
    onRetrySearch: () -> Unit,
    onSubmitDirectImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val shape = RoundedCornerShape(tokens.cardCorner)
    val (parsedTitle, parsedArtist) = ChartBridgeClient.parseDirectImportQuery(query)
    val targetLabel = if (parsedArtist.isNotBlank()) "$parsedTitle · $parsedArtist" else parsedTitle

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ObsidianSurface)
            .border(tokens.borderWidth, ObsidianBorder, shape)
            .padding(14.dp)
            .testTag("search_external_fallback_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isEndpointUnsupported) Icons.Default.CloudDone else Icons.Default.TaskAlt,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = when {
                    errorMessage != null -> "外部扩展源检索遇到异常"
                    isEndpointUnsupported -> "当前服务暂未开启外部搜索列表"
                    else -> "外部扩展源暂无列表匹配"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
        }

        Text(
            text = when {
                errorMessage != null ->
                    "$errorMessage。你也可以直接提交关键词，由后端「${serviceName.ifBlank { "music-bridge" }}」自动检索并补全入库。"
                isEndpointUnsupported ->
                    "服务端尚未开放 GET /api/v1/search?q=... 接口，仍可直接将「$targetLabel」提交至 POST /api/v1/requests 由后台自动找源补全入库（支持「歌名 - 歌手」格式）。"
                else ->
                    "未从外部搜索接口返回匹配项，可直接提交「$targetLabel」让后台按网盘/多平台兜底补全入库。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!isEndpointUnsupported) {
                OutlinedButton(
                    onClick = onRetrySearch,
                    modifier = Modifier.testTag("search_external_retry_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("重试搜索")
                }
            }
            Button(
                onClick = onSubmitDirectImport,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                modifier = Modifier
                    .weight(1f)
                    .testTag("search_external_direct_import_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "提交「$targetLabel」补全入库",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
