package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.example.data.model.ChartImportTaskItem
import com.example.ui.theme.KtvTheme
import kotlin.math.roundToInt

private val ReviewDialogAmber = Color(0xFFFFB74D)

/**
 * Dialog for editing track metadata (`title`, `artist`, `album`) before approving
 * a `needs_review` (`metadata`) import task (`POST /api/v1/requests/{taskId}/approve`).
 */
@Composable
fun ImportMetadataReviewDialog(
    task: ChartImportTaskItem,
    onDismiss: () -> Unit,
    onConfirmApprove: (title: String?, artist: String?, album: String?) -> Unit
) {
    val tokens = KtvTheme.tokens
    var titleInput by remember(task.taskId) { mutableStateOf(task.preferredReviewTitle) }
    var artistInput by remember(task.taskId) { mutableStateOf(task.preferredReviewArtist) }
    var albumInput by remember(task.taskId) { mutableStateOf(task.preferredReviewAlbum) }

    val suggestion = task.reviewSuggestion?.takeIf { it.hasAnyField }
    val canConfirm = titleInput.trim().isNotEmpty() && artistInput.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceElevated,
        icon = {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = null,
                tint = tokens.accent
            )
        },
        title = {
            Text(
                text = "编辑元数据并入库",
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "确认或修正曲目信息后，后端将自动写入标签并完成 Jellyfin 归档入库。",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )

                if (suggestion != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.accentSoft)
                            .border(tokens.borderWidth, tokens.accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "服务端识别建议",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            suggestion.confidence?.let { conf ->
                                val pct = (conf.coerceIn(0.0, 1.0) * 100.0).roundToInt()
                                Text(
                                    text = "置信度 $pct%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary
                                )
                            }
                        }

                        val previewLine = listOf(
                            suggestion.title.takeIf { it.isNotBlank() }?.let { "曲名：$it" },
                            suggestion.artist.takeIf { it.isNotBlank() }?.let { "歌手：$it" },
                            suggestion.album.takeIf { it.isNotBlank() }?.let { "专辑：$it" }
                        ).filterNotNull().joinToString(" · ")
                        if (previewLine.isNotBlank()) {
                            Text(
                                text = previewLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textPrimary
                            )
                        }
                        if (suggestion.reason.isNotBlank()) {
                            Text(
                                text = suggestion.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                        if (suggestion.title.isNotBlank() || suggestion.artist.isNotBlank() || suggestion.album.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    if (suggestion.title.isNotBlank()) titleInput = suggestion.title
                                    if (suggestion.artist.isNotBlank()) artistInput = suggestion.artist
                                    if (suggestion.album.isNotBlank()) albumInput = suggestion.album
                                },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("import_review_apply_suggestion_btn")
                            ) {
                                Text("填入识别建议", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("曲名") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_review_title_input")
                )
                OutlinedTextField(
                    value = artistInput,
                    onValueChange = { artistInput = it },
                    label = { Text("歌手") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_review_artist_input")
                )
                OutlinedTextField(
                    value = albumInput,
                    onValueChange = { albumInput = it },
                    label = { Text("专辑（可选）") },
                    placeholder = { Text("留空则按单曲或服务端默认处理") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_review_album_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmApprove(
                        titleInput.trim().takeIf { it.isNotEmpty() },
                        artistInput.trim().takeIf { it.isNotEmpty() },
                        albumInput.trim().takeIf { it.isNotEmpty() }
                    )
                },
                enabled = canConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.accent,
                    contentColor = tokens.onAccent
                ),
                modifier = Modifier.testTag("import_review_approve_confirm_btn")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("保存并入库")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("import_review_cancel_dialog_btn")
            ) {
                Text("返回")
            }
        }
    )
}

/**
 * Dialog for renaming a conflicting import track so both the existing library file
 * and the new download are kept (`POST /api/v1/requests/{taskId}/resolve` with `action = "keep"`).
 */
@Composable
fun ImportDuplicateKeepDialog(
    task: ChartImportTaskItem,
    onDismiss: () -> Unit,
    onConfirmKeep: (title: String?, artist: String?, album: String?) -> Unit
) {
    val tokens = KtvTheme.tokens
    val initialTitle = remember(task.taskId) { task.preferredReviewTitle }
    var titleInput by remember(task.taskId) { mutableStateOf(initialTitle) }
    var artistInput by remember(task.taskId) { mutableStateOf(task.preferredReviewArtist) }
    var albumInput by remember(task.taskId) { mutableStateOf(task.preferredReviewAlbum) }

    val canConfirm = titleInput.trim().isNotEmpty() && artistInput.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceElevated,
        icon = {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = null,
                tint = ReviewDialogAmber
            )
        },
        title = {
            Text(
                text = "改名保留两首",
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "请修改新入库曲目的曲名或专辑名，以与曲库中已存在的版本区分。",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )

                if (task.existingLibraryPath.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ReviewDialogAmber.copy(alpha = 0.12f))
                            .border(tokens.borderWidth, ReviewDialogAmber.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "曲库中已有文件",
                            style = MaterialTheme.typography.labelSmall,
                            color = ReviewDialogAmber,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = task.existingLibraryPath,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textPrimary
                        )
                    }
                }

                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("新曲名") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_conflict_title_input")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("(Live)", "(新版)", "(无损版)").forEach { suffix ->
                        OutlinedButton(
                            onClick = {
                                val base = titleInput.trim()
                                if (!base.endsWith(suffix)) {
                                    titleInput = "$base $suffix"
                                }
                            },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text("+ $suffix", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                OutlinedTextField(
                    value = artistInput,
                    onValueChange = { artistInput = it },
                    label = { Text("歌手") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_conflict_artist_input")
                )
                OutlinedTextField(
                    value = albumInput,
                    onValueChange = { albumInput = it },
                    label = { Text("专辑（可选）") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_conflict_album_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmKeep(
                        titleInput.trim().takeIf { it.isNotEmpty() },
                        artistInput.trim().takeIf { it.isNotEmpty() },
                        albumInput.trim().takeIf { it.isNotEmpty() }
                    )
                },
                enabled = canConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.accent,
                    contentColor = tokens.onAccent
                ),
                modifier = Modifier.testTag("import_conflict_keep_confirm_btn")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("保留两首并入库")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("import_conflict_cancel_dialog_btn")
            ) {
                Text("返回")
            }
        }
    )
}
