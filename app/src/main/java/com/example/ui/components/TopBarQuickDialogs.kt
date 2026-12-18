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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ui.theme.KtvTheme

data class LibraryPickerOption(
    val id: String,
    val name: String,
    val collectionType: String = "",
    val isAudiobook: Boolean = false,
    val isVideo: Boolean = false
)

/**
 * Clean modal dialog for selecting Jellyfin Media Libraries (Music/Audiobooks or Video Libraries),
 * triggered from the top bar / sidebar beside Settings so pages stay clean and 100% scrollable.
 */
@Composable
fun LibraryPickerDialog(
    title: String,
    subtitle: String,
    libraries: List<LibraryPickerOption>,
    selectedLibraryId: String?,
    allowAllOption: Boolean = false,
    allOptionLabel: String = "全部媒体库",
    isLoading: Boolean = false,
    onSelectLibrary: (String?) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = KtvTheme.tokens
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(tokens.dialogCorner))
                .background(tokens.surface)
                .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.dialogCorner))
                .padding(18.dp)
                .testTag("library_picker_dialog")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("library_picker_refresh_btn")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = tokens.accent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "刷新媒体库",
                            tint = tokens.textSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("library_picker_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "关闭",
                        tint = tokens.textSecondary
                    )
                }
            }

            HorizontalDivider(color = tokens.border, modifier = Modifier.padding(vertical = 10.dp))

            if (libraries.isEmpty() && !allowAllOption) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "暂无可选媒体库，请先配置并刷新 Jellyfin 服务",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (allowAllOption) {
                        item(key = "all_libs") {
                            LibraryPickerRow(
                                name = allOptionLabel,
                                badge = null,
                                icon = Icons.Default.VideoLibrary,
                                selected = selectedLibraryId == null,
                                onClick = {
                                    onSelectLibrary(null)
                                    onDismiss()
                                },
                                modifier = Modifier.testTag("library_picker_item_all")
                            )
                        }
                    }
                    items(libraries, key = { it.id }) { lib ->
                        val icon = when {
                            lib.isAudiobook -> Icons.AutoMirrored.Filled.LibraryBooks
                            lib.isVideo -> Icons.Default.Movie
                            else -> Icons.Default.Album
                        }
                        val badge = when {
                            lib.isAudiobook -> "有声书"
                            lib.collectionType.equals("tvshows", ignoreCase = true) -> "剧集"
                            lib.collectionType.equals("movies", ignoreCase = true) -> "电影"
                            else -> null
                        }
                        LibraryPickerRow(
                            name = lib.name,
                            badge = badge,
                            icon = icon,
                            selected = selectedLibraryId == lib.id,
                            onClick = {
                                onSelectLibrary(lib.id)
                                onDismiss()
                            },
                            modifier = Modifier.testTag("library_picker_item_${lib.id}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryPickerRow(
    name: String,
    badge: String?,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.buttonCorner))
            .background(if (selected) tokens.accentSoft else tokens.surfaceElevated.copy(alpha = 0.7f))
            .border(
                tokens.borderWidth,
                if (selected) tokens.accent else tokens.border,
                RoundedCornerShape(tokens.buttonCorner)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (selected) tokens.accent else tokens.surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) tokens.onAccent else tokens.textSecondary,
                modifier = Modifier.size(19.dp)
            )
        }
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (!badge.isNullOrBlank()) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = tokens.secondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(tokens.secondarySoft)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "已选中",
                tint = tokens.accent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Clean modal search popup triggered beside Settings so content screens do not lose vertical height
 * to a permanently docked search field (especially critical on landscape phones).
 */
@Composable
fun QuickSearchDialog(
    title: String,
    placeholder: String,
    initialQuery: String,
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = KtvTheme.tokens
    var draft by remember(initialQuery) { mutableStateOf(initialQuery) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(tokens.dialogCorner))
                .background(tokens.surface)
                .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.dialogCorner))
                .padding(18.dp)
                .testTag("quick_search_dialog")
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
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("quick_search_close_btn")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "关闭搜索", tint = tokens.textSecondary)
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = draft,
                onValueChange = {
                    draft = it
                    onQueryChange(it)
                },
                placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = tokens.textSecondary) },
                trailingIcon = {
                    if (draft.isNotEmpty()) {
                        IconButton(onClick = {
                            draft = ""
                            onClear()
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "清空", tint = tokens.textSecondary)
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    onSubmit(draft.trim())
                    onDismiss()
                }),
                shape = RoundedCornerShape(tokens.inputCorner),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.border,
                    focusedContainerColor = tokens.surfaceElevated,
                    unfocusedContainerColor = tokens.surfaceElevated
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("quick_search_input")
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        draft = ""
                        onClear()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(tokens.buttonCorner),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_search_clear_btn")
                ) {
                    Text("清空筛选")
                }
                Button(
                    onClick = {
                        onSubmit(draft.trim())
                        onDismiss()
                    },
                    shape = RoundedCornerShape(tokens.buttonCorner),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = tokens.onAccent
                    ),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_search_confirm_btn")
                ) {
                    Text("搜索", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
