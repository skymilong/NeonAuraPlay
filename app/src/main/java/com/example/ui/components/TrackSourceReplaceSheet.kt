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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.JellyfinTrack
import com.example.data.model.MediaFileParser
import com.example.data.model.MusicChartTrack
import com.example.data.model.TrackSourceReplaceUiState

/**
 * Album-tinted frosted bottom sheet body for in-player audio source replacement ("换源").
 * Supports editable search, inline isolated candidate audition, and one-tap force replacement.
 */
@Composable
fun TrackSourceReplaceSheetBody(
    targetTrack: JellyfinTrack,
    replaceState: TrackSourceReplaceUiState,
    palette: MusicOverlayPalette,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onSelectSourceGroup: (String) -> Unit = {},
    onTogglePreview: (MusicChartTrack) -> Unit,
    onConfirmReplace: (JellyfinTrack, MusicChartTrack) -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val currentCodec = MediaFileParser.formatShortContainer(targetTrack.container, preferAudio = true)
    val isReplacingThisTrack = replaceState.isReplacingTrack(targetTrack.id)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("replace_source_sheet_body"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Current track summary pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.cardBg)
                .border(0.7.dp, palette.border, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.SwapHoriz,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(16.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "当前曲目：${targetTrack.title}",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val artistLine = listOfNotNull(
                    targetTrack.artist.trim().takeIf { it.isNotEmpty() },
                    targetTrack.album.trim().takeIf { it.isNotEmpty() }
                ).joinToString(" · ")
                if (artistLine.isNotEmpty()) {
                    Text(
                        text = artistLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (currentCodec != null) {
                Text(
                    text = currentCodec,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .border(0.7.dp, palette.border, RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        // 2. Live replacement progress banner when active for this track
        if (isReplacingThisTrack) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.cardBgSelected)
                    .border(0.8.dp, palette.borderSelected, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = palette.accent
                )
                Column(modifier = Modifier.weight(1f)) {
                    val pctText = replaceState.activeProgress?.let { " · $it%" }.orEmpty()
                    Text(
                        text = "换源进行中：${replaceState.activeStatus.label}$pctText",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val detailMsg = replaceState.activeMessage.ifBlank {
                        "完成后将自动清理缓存、刷新曲库并无缝续播"
                    }
                    Text(
                        text = detailMsg,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 3. Editable search bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.cardBg)
                    .border(0.8.dp, palette.border, RoundedCornerShape(14.dp))
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = palette.textMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (replaceState.query.isEmpty()) {
                        Text(
                            text = "输入歌名或歌手搜索候选音源",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = replaceState.query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboardController?.hide()
                                onSearch(replaceState.query)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("replace_source_query_input")
                    )
                }
                if (replaceState.query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.testTag("replace_source_clear_query_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "清空关键词",
                            tint = palette.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Surface(
                onClick = {
                    keyboardController?.hide()
                    onSearch(replaceState.query)
                },
                enabled = replaceState.query.isNotBlank() && !replaceState.isSearching,
                shape = RoundedCornerShape(14.dp),
                color = palette.accent.copy(alpha = 0.22f),
                border = BorderStroke(0.8.dp, palette.accent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .testTag("replace_source_search_btn")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 14.dp)
                ) {
                    Text(
                        text = "搜索",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 3.5 Multi-source filter chips (with OpenSubsonic daily 20-track quota notice)
        if (replaceState.availableSources.size > 1 && !replaceState.isSearching) {
            ExternalSourceFilterBar(
                sources = replaceState.availableSources,
                selectedKey = replaceState.selectedSourceGroup,
                onSelectSource = onSelectSourceGroup,
                frostedPalette = palette,
                testTagPrefix = "replace_source_tab"
            )
        }

        // 4. Candidate list / status states
        val visibleCandidates = replaceState.filteredCandidates
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                replaceState.isSearching -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.4.dp,
                            color = palette.accent
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "正在检索外部候选音源...",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }

                replaceState.searchUnsupported -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "当前榜单扩展服务暂不支持外部音源搜索接口",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }

                !replaceState.searchError.isNullOrBlank() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = replaceState.searchError,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            onClick = { onSearch(replaceState.query) },
                            shape = RoundedCornerShape(999.dp),
                            color = palette.pillBg,
                            border = BorderStroke(0.7.dp, palette.border),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("replace_source_retry_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "重试搜索",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.textPrimary
                                )
                            }
                        }
                    }
                }

                visibleCandidates.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = when {
                                replaceState.candidates.isNotEmpty() ->
                                    "当前音源下暂无候选结果，可切换上方其他音源查看"
                                replaceState.searchAttempted ->
                                    "未找到候选音源，可尝试精简关键词后重新搜索"
                                else ->
                                    "输入关键词搜索可替换的外部音源"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = visibleCandidates,
                            key = { idx, item -> "${idx}_${item.uniqueKey}_${item.sourceRef.orEmpty()}_${item.resolvedSourceGroup}" }
                        ) { idx, candidate ->
                            val isPreviewActive = replaceState.previewCandidateKey == candidate.uniqueKey
                            val isPreviewBuffering = isPreviewActive && replaceState.isPreviewBuffering
                            val isPreviewPlaying = isPreviewActive && replaceState.isPreviewPlaying
                            val canReplace = !replaceState.isSubmitting && !isReplacingThisTrack

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isPreviewActive) palette.cardBgSelected else palette.cardBg)
                                    .border(
                                        width = 0.7.dp,
                                        color = if (isPreviewActive) palette.borderSelected else palette.border,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable(enabled = candidate.canPreviewStream) {
                                        onTogglePreview(candidate)
                                    }
                                    .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Cover thumb
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.pillBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!candidate.coverUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = candidate.coverUrl,
                                            contentDescription = candidate.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.MusicNote,
                                            contentDescription = null,
                                            tint = palette.textMuted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                // Track info
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = candidate.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isPreviewActive) palette.accent else palette.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (candidate.source.isNotBlank() || candidate.displayQualityTag != null) {
                                        ExternalSourceBadgeStrip(
                                            sourceName = candidate.source.ifBlank { "外部源" },
                                            sourceGroup = candidate.resolvedSourceGroup,
                                            quality = candidate.displayQualityTag,
                                            showSubsonicQuotaHint = true
                                        )
                                    }
                                    val durationText = if (candidate.durationMs > 0L) {
                                        MediaFileParser.formatDurationMs(candidate.durationMs)
                                    } else {
                                        null
                                    }
                                    val subMeta = listOfNotNull(
                                        candidate.artist.trim().takeIf { it.isNotEmpty() },
                                        candidate.album.trim().takeIf { it.isNotEmpty() },
                                        durationText
                                    ).joinToString(" · ")
                                    if (subMeta.isNotEmpty()) {
                                        Text(
                                            text = subMeta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                // Inline audition button (48dp touch target)
                                if (candidate.canPreviewStream) {
                                    IconButton(
                                        onClick = { onTogglePreview(candidate) },
                                        modifier = Modifier.testTag("replace_source_preview_$idx")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isPreviewActive) palette.accent.copy(alpha = 0.22f)
                                                    else palette.pillBg
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            when {
                                                isPreviewBuffering -> {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp,
                                                        color = palette.accent
                                                    )
                                                }
                                                isPreviewPlaying -> {
                                                    Icon(
                                                        imageVector = Icons.Default.Stop,
                                                        contentDescription = "停止试听",
                                                        tint = palette.accent,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                else -> {
                                                    Icon(
                                                        imageVector = Icons.Default.PlayArrow,
                                                        contentDescription = "试听该音源",
                                                        tint = palette.textPrimary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Primary replace button (48dp min touch target)
                                Surface(
                                    onClick = { onConfirmReplace(targetTrack, candidate) },
                                    enabled = canReplace,
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (canReplace) palette.accent.copy(alpha = 0.22f) else palette.pillBg,
                                    border = BorderStroke(
                                        width = 0.8.dp,
                                        color = if (canReplace) palette.accent.copy(alpha = 0.62f) else palette.border
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("replace_source_apply_$idx")
                                ) {
                                    Text(
                                        text = if (replaceState.isSubmitting) "提交中" else "替换",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (canReplace) palette.accent else palette.textMuted,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
