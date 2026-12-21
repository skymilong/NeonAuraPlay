package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.data.model.ChartHubUiState
import com.example.data.model.ChartImportReviewType
import com.example.data.model.ChartImportStatus
import com.example.data.model.ChartImportTaskItem
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val ImportReviewAmber = Color(0xFFFFB74D)
private val PipelineSteps = listOf("排队", "下载", "打标", "归档", "扫描", "入库")

private enum class ImportTaskFilter(val label: String) {
    ALL("全部"),
    ACTIVE("进行中"),
    DONE("已入库"),
    ATTENTION("异常")
}

/**
 * Dedicated Import Progress & Review Center screen for music-bridge track imports.
 * Displays live 6-step backend pipeline progress (`pending -> downloading -> tagging -> moving -> scanning -> done`),
 * interactive review workflows (`metadata` approval/editing & `duplicate_conflict` replace/keep/cancel),
 * in-flight task cancellation, retry for failed/canceled tasks, and one-tap lossless playback.
 */
@Composable
fun ChartImportTasksScreen(
    chartHubState: ChartHubUiState,
    jellyfinConfigured: Boolean,
    onBack: () -> Unit,
    onRefreshAll: () -> Unit,
    onClearFinished: () -> Unit,
    onPlayCompleted: (ChartImportTaskItem) -> Unit,
    onRetryTask: (ChartImportTaskItem) -> Unit,
    onApproveTask: (ChartImportTaskItem, String?, String?, String?) -> Unit,
    onResolveConflict: (ChartImportTaskItem, String, String?, String?, String?) -> Unit,
    onCancelTask: (ChartImportTaskItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    var activeFilter by remember { mutableStateOf(ImportTaskFilter.ALL) }
    var metadataDialogTask by remember { mutableStateOf<ChartImportTaskItem?>(null) }
    var duplicateKeepDialogTask by remember { mutableStateOf<ChartImportTaskItem?>(null) }

    BackHandler(onBack = onBack)

    val allTasks = chartHubState.importTasks
    val activeCount = allTasks.count { it.status.isInFlight }
    val doneCount = allTasks.count { it.status == ChartImportStatus.DONE }
    val issueCount = allTasks.count {
        it.status == ChartImportStatus.FAILED ||
            it.status == ChartImportStatus.NEEDS_REVIEW ||
            it.status == ChartImportStatus.CANCELED
    }
    val filteredTasks = remember(allTasks, activeFilter) {
        when (activeFilter) {
            ImportTaskFilter.ALL -> allTasks
            ImportTaskFilter.ACTIVE -> allTasks.filter { it.status.isInFlight }
            ImportTaskFilter.DONE -> allTasks.filter { it.status == ChartImportStatus.DONE }
            ImportTaskFilter.ATTENTION -> allTasks.filter {
                it.status == ChartImportStatus.FAILED ||
                    it.status == ChartImportStatus.NEEDS_REVIEW ||
                    it.status == ChartImportStatus.CANCELED
            }
        }
    }

    metadataDialogTask?.let { editingTask ->
        ImportMetadataReviewDialog(
            task = editingTask,
            onDismiss = { metadataDialogTask = null },
            onConfirmApprove = { title, artist, album ->
                metadataDialogTask = null
                onApproveTask(editingTask, title, artist, album)
            }
        )
    }

    duplicateKeepDialogTask?.let { conflictTask ->
        ImportDuplicateKeepDialog(
            task = conflictTask,
            onDismiss = { duplicateKeepDialogTask = null },
            onConfirmKeep = { title, artist, album ->
                duplicateKeepDialogTask = null
                onResolveConflict(conflictTask, "keep", title, artist, album)
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("chart_import_tasks_screen")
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
                modifier = Modifier.testTag("import_tasks_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = tokens.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "补全入库进度",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "music-bridge 后台下载 · 打标 · 审核 · Jellyfin 扫描",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (doneCount + issueCount > 0) {
                IconButton(
                    onClick = onClearFinished,
                    modifier = Modifier.testTag("import_tasks_clear_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = "清理历史记录",
                        tint = tokens.textSecondary
                    )
                }
            }
            IconButton(
                onClick = onRefreshAll,
                enabled = !chartHubState.isRefreshingImportTasks,
                modifier = Modifier.testTag("import_tasks_refresh_btn")
            ) {
                if (chartHubState.isRefreshingImportTasks) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = tokens.accent
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "刷新全部进度",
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
            // Summary stats strip
            item(key = "import_stats_strip") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ImportStatTile(
                        label = "进行中",
                        value = activeCount,
                        accent = ElectricCyan,
                        modifier = Modifier.weight(1f)
                    )
                    ImportStatTile(
                        label = "已入库",
                        value = doneCount,
                        accent = EmeraldReady,
                        modifier = Modifier.weight(1f)
                    )
                    ImportStatTile(
                        label = "待审核 / 异常",
                        value = issueCount,
                        accent = if (issueCount > 0) ImportReviewAmber else tokens.textMuted,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Horizontally scrollable single-line filter chip strip (prevents awkward 2-line chip wrapping)
            item(key = "import_filter_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ImportTaskFilter.entries.forEach { filter ->
                        val count = when (filter) {
                            ImportTaskFilter.ALL -> allTasks.size
                            ImportTaskFilter.ACTIVE -> activeCount
                            ImportTaskFilter.DONE -> doneCount
                            ImportTaskFilter.ATTENTION -> issueCount
                        }
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = {
                                Text(
                                    text = "${filter.label} ($count)",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.testTag("import_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            if (filteredTasks.isEmpty()) {
                item(key = "import_tasks_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(tokens.cardCorner))
                            .background(tokens.surface)
                            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                            .padding(horizontal = 20.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(tokens.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = if (allTasks.isEmpty()) "还没有提交过缺歌补全任务" else "当前筛选下暂无任务记录",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "在任意榜单详情页或外部搜索结果点击「补全」，即可在此实时追踪下载、打标、审核与 Jellyfin 入库扫描进度。",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }
            } else {
                items(
                    items = filteredTasks,
                    key = { "import_task_${it.taskId}" }
                ) { task ->
                    val isBusy = task.taskId in chartHubState.busyTaskIds
                    ImportTaskProgressCard(
                        task = task,
                        jellyfinConfigured = jellyfinConfigured,
                        isBusy = isBusy,
                        onPlayCompleted = { onPlayCompleted(task) },
                        onRetryTask = { onRetryTask(task) },
                        onApproveQuick = { onApproveTask(task, null, null, null) },
                        onEditMetadata = { metadataDialogTask = task },
                        onResolveReplace = { onResolveConflict(task, "replace", null, null, null) },
                        onResolveKeep = { duplicateKeepDialogTask = task },
                        onResolveCancel = { onResolveConflict(task, "cancel", null, null, null) },
                        onCancelTask = { onCancelTask(task) }
                    )
                }
            }

            item { Spacer(Modifier.height(18.dp)) }
        }
    }
}

@Composable
private fun ImportStatTile(
    label: String,
    value: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.surface)
            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleLarge,
            color = accent,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportTaskProgressCard(
    task: ChartImportTaskItem,
    jellyfinConfigured: Boolean,
    isBusy: Boolean,
    onPlayCompleted: () -> Unit,
    onRetryTask: () -> Unit,
    onApproveQuick: () -> Unit,
    onEditMetadata: () -> Unit,
    onResolveReplace: () -> Unit,
    onResolveKeep: () -> Unit,
    onResolveCancel: () -> Unit,
    onCancelTask: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val statusColor = when {
        task.status == ChartImportStatus.DONE -> EmeraldReady
        task.status == ChartImportStatus.FAILED -> ErrorCrimson
        task.status == ChartImportStatus.NEEDS_REVIEW -> ImportReviewAmber
        task.status == ChartImportStatus.CANCELED -> tokens.textMuted
        task.status.isInFlight -> ElectricCyan
        else -> tokens.textMuted
    }
    val timeLabel = remember(task.updatedAtMs) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(task.updatedAtMs))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.cardCorner))
            .background(tokens.surface)
            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
            .padding(14.dp)
            .testTag("import_task_card_${task.taskId}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AlbumArtThumb(imageUrl = task.coverUrl, sizeDp = 48, cornerDp = 10)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOf(
                        task.artist,
                        task.sourceChartName.takeIf { it.isNotBlank() }
                    ).filterNotNull().filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "更新于 $timeLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
            }

            // Status pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(statusColor.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                when {
                    task.status.isInFlight -> CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.8.dp,
                        color = statusColor
                    )
                    task.status == ChartImportStatus.DONE -> Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(14.dp)
                    )
                    task.status == ChartImportStatus.FAILED || task.status == ChartImportStatus.NEEDS_REVIEW -> Icon(
                        Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(14.dp)
                    )
                    task.status == ChartImportStatus.CANCELED -> Icon(
                        Icons.Default.Cancel,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(14.dp)
                    )
                    else -> Icon(
                        Icons.Default.HourglassTop,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
                val pillText = if (task.status == ChartImportStatus.DOWNLOADING && task.progress != null) {
                    "下载中 ${task.progress}%"
                } else {
                    task.status.label
                }
                Text(
                    text = pillText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        // 6-step visual pipeline stepper (for in-flight or completed tasks)
        if (task.status.stageIndex >= 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PipelineSteps.forEachIndexed { idx, stepLabel ->
                    val reached = idx <= task.status.stageIndex
                    val isCurrent = idx == task.status.stageIndex && task.status != ChartImportStatus.DONE
                    val barColor = when {
                        task.status == ChartImportStatus.DONE -> EmeraldReady
                        isCurrent -> ElectricCyan
                        reached -> ElectricCyan.copy(alpha = 0.7f)
                        else -> tokens.surfaceElevated
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(barColor)
                        )
                        Text(
                            text = stepLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (reached) tokens.textPrimary else tokens.textMuted,
                            fontWeight = if (isCurrent || (task.status == ChartImportStatus.DONE && idx == 5)) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Structured review context panel when waiting for user approval/resolution
        if (task.status == ChartImportStatus.NEEDS_REVIEW) {
            ImportReviewContextPanel(task = task)
        }

        // Detail message or error message (avoid duplicating suggestion.reason if already rendered in review panel)
        val detailMsg = task.errorMessage.ifBlank { task.message }
        val shownInReviewPanel = task.status == ChartImportStatus.NEEDS_REVIEW &&
            !task.reviewSuggestion?.reason.isNullOrBlank() &&
            detailMsg.trim() == task.reviewSuggestion?.reason?.trim()
        if (detailMsg.isNotBlank() && !shownInReviewPanel) {
            Text(
                text = detailMsg,
                style = MaterialTheme.typography.bodySmall,
                color = if (task.status == ChartImportStatus.FAILED) ErrorCrimson else tokens.textSecondary
            )
        }

        // Status-driven action controls
        when {
            task.canPlayLossless && jellyfinConfigured -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onPlayCompleted,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("import_task_play_${task.taskId}")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("立即无损播放", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            task.status == ChartImportStatus.NEEDS_REVIEW &&
                task.effectiveReviewType == ChartImportReviewType.DUPLICATE_CONFLICT -> {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = onResolveCancel,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("import_task_conflict_cancel_${task.taskId}")
                    ) {
                        Text("取消", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onResolveKeep,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("import_task_conflict_keep_${task.taskId}")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("改名保留两首", style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = onResolveReplace,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("import_task_conflict_replace_${task.taskId}")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = tokens.onAccent
                            )
                        } else {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("替换旧歌", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            task.status == ChartImportStatus.NEEDS_REVIEW -> {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = onCancelTask,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("import_task_review_cancel_${task.taskId}")
                    ) {
                        Text("取消", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onEditMetadata,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("import_task_edit_meta_${task.taskId}")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("编辑元数据", style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = onApproveQuick,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("import_task_approve_${task.taskId}")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = tokens.onAccent
                            )
                        } else {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("确认入库", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            task.status.isRetryable -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onRetryTask,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("import_task_retry_${task.taskId}")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = tokens.accent
                            )
                        } else {
                            Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("重试", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            task.status.isInFlight -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onCancelTask,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("import_task_cancel_${task.taskId}")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = tokens.accent
                            )
                        } else {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("取消", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportReviewContextPanel(task: ChartImportTaskItem) {
    val tokens = KtvTheme.tokens
    val isConflict = task.effectiveReviewType == ChartImportReviewType.DUPLICATE_CONFLICT

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ImportReviewAmber.copy(alpha = 0.09f))
            .border(tokens.borderWidth, ImportReviewAmber.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isConflict) "重名冲突 · 请选择处理方式" else "元数据待确认",
                style = MaterialTheme.typography.labelMedium,
                color = ImportReviewAmber,
                fontWeight = FontWeight.SemiBold
            )
            val conf = task.reviewSuggestion?.confidence
            if (!isConflict && conf != null) {
                val pct = (conf.coerceIn(0.0, 1.0) * 100.0).roundToInt()
                Text(
                    text = "AI 建议置信度 $pct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
        }

        if (isConflict) {
            if (task.existingLibraryPath.isNotBlank()) {
                Text(
                    text = "已有曲库文件：${task.existingLibraryPath}",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textPrimary
                )
            }
            Text(
                text = "「替换旧歌」将覆盖旧文件并自动迁移所有歌单引用；「改名保留两首」可并存不同版本。",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary
            )
        } else {
            val titleVal = task.preferredReviewTitle.ifBlank { "未识别" }
            val artistVal = task.preferredReviewArtist.ifBlank { "未识别" }
            val albumVal = task.preferredReviewAlbum.ifBlank { "缺失（建议补充）" }
            Text(
                text = "曲名：$titleVal  ·  歌手：$artistVal",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "专辑：$albumVal",
                style = MaterialTheme.typography.bodySmall,
                color = if (task.preferredReviewAlbum.isBlank()) ImportReviewAmber else tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val reason = task.reviewSuggestion?.reason.orEmpty()
            if (reason.isNotBlank()) {
                Text(
                    text = reason,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
        }
    }
}
