package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicVideo
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiNodeType
import com.example.ai.aiControllable
import com.example.data.local.CachedSongEntity
import com.example.data.local.MediaServerEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.LibraryIndexStatus
import com.example.data.model.MediaFileParser
import com.example.data.model.RemoteMediaItem
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonMagentaSoft
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SpotlightGold
import com.example.ui.theme.SpotlightGoldSoft
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.DiscoverUiState

/**
 * Plan B Restrained KTV Song-Ordering Screen:
 * Full viewport dedicated to seamless search & browsing (no permanently squeezed split player).
 * Uses silent local indexing so OpenList & pure WebDAV libraries search instantaneously as you type.
 */
@Composable
fun DiscoverScreen(
    discoverState: DiscoverUiState,
    indexStatus: LibraryIndexStatus = LibraryIndexStatus(),
    activeServer: MediaServerEntity?,
    cachedSongs: List<CachedSongEntity>,
    currentUsername: String,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onExitBrowseToSearch: () -> Unit = {},
    onBrowseFolder: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onToggleOnlyCached: (Boolean) -> Unit,
    onRebuildIndex: () -> Unit = {},
    onOrderRemote: (RemoteMediaItem, Boolean) -> Unit,
    onOrderCached: (CachedSongEntity, Boolean) -> Unit,
    onUpdateUsername: (String) -> Unit,
    onGoToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showUserSwitchDialog by remember { mutableStateOf(false) }
    var tempUsername by remember(currentUsername) { mutableStateOf(currentUsername) }

    val cachedByPath = remember(cachedSongs) {
        cachedSongs.associateBy { "${it.serverId}:${it.remotePath}" }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("discover_screen")
    ) {
        // Clean Seamless Search Bar (type to search instantly via local index + OpenList merge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = discoverState.searchQuery,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        text = if (activeServer != null) "输入歌名或歌手，即时无感搜索曲库..." else "先在服务设置配置 OpenList / WebDAV",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = TextMuted
                    )
                },
                leadingIcon = {
                    IconButton(
                        onClick = onSearchSubmit,
                        modifier = Modifier
                            .testTag("discover_search_btn")
                            .aiControllable(
                                id = "discover_search_btn",
                                label = "执行点歌台搜索",
                                type = AiNodeType.BUTTON,
                                screen = "DISCOVER",
                                onClick = onSearchSubmit
                            )
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "搜索", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                },
                trailingIcon = {
                    if (discoverState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "清空搜索", tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    } else if (discoverState.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = NeonMagenta
                        )
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TextSecondary,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedContainerColor = ObsidianSurfaceElevated,
                    unfocusedContainerColor = ObsidianSurface,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("discover_search_input")
                    .aiControllable(
                        id = "discover_search_input",
                        label = "点歌台搜歌输入框",
                        type = AiNodeType.TEXT_INPUT,
                        screen = "DISCOVER",
                        currentValue = discoverState.searchQuery,
                        onInput = onQueryChange
                    )
            )

            // Current Singer Switcher Chip (compact, non-intrusive)
            Surface(
                onClick = {
                    tempUsername = currentUsername
                    showUserSwitchDialog = true
                },
                shape = RoundedCornerShape(12.dp),
                color = ObsidianSurface,
                modifier = Modifier
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                    .testTag("discover_singer_chip")
                    .aiControllable(
                        id = "discover_singer_chip",
                        label = "切换当前点歌用户名",
                        type = AiNodeType.BUTTON,
                        screen = "DISCOVER",
                        currentValue = currentUsername,
                        onClick = {
                            tempUsername = currentUsername
                            showUserSwitchDialog = true
                        }
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Default.Person, contentDescription = "点歌人", tint = NeonMagenta, modifier = Modifier.size(16.dp))
                    Text(currentUsername, style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Restrained Filter Pills + Quiet Silent-Index Status
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !discoverState.onlyCachedFilter && !discoverState.isBrowseMode,
                    onClick = onExitBrowseToSearch,
                    label = { Text("全部曲库") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeonMagentaSoft,
                        selectedLabelColor = NeonMagenta,
                        containerColor = ObsidianSurface,
                        labelColor = TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = !discoverState.onlyCachedFilter && !discoverState.isBrowseMode,
                        borderColor = ObsidianBorder,
                        selectedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier.testTag("discover_tab_search")
                )
                FilterChip(
                    selected = discoverState.onlyCachedFilter,
                    onClick = { onToggleOnlyCached(!discoverState.onlyCachedFilter) },
                    label = {
                        val readyCount = cachedSongs.count { it.downloadStatus == DownloadStatus.COMPLETED.name }
                        Text(if (readyCount > 0) "本地已缓存 ($readyCount)" else "本地已缓存")
                    },
                    leadingIcon = { Icon(Icons.Default.DownloadDone, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ObsidianSurfaceElevated,
                        selectedLabelColor = EmeraldReady,
                        selectedLeadingIconColor = EmeraldReady,
                        containerColor = ObsidianSurface,
                        labelColor = TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = discoverState.onlyCachedFilter,
                        borderColor = ObsidianBorder,
                        selectedBorderColor = EmeraldReady.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.testTag("discover_tab_cached")
                )
                FilterChip(
                    selected = discoverState.isBrowseMode && !discoverState.onlyCachedFilter,
                    onClick = {
                        onToggleOnlyCached(false)
                        onBrowseFolder(activeServer?.rootFolder ?: "/")
                    },
                    label = { Text("目录浏览") },
                    leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ObsidianSurfaceElevated,
                        selectedLabelColor = TextPrimary,
                        selectedLeadingIconColor = SpotlightGold,
                        containerColor = ObsidianSurface,
                        labelColor = TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = discoverState.isBrowseMode && !discoverState.onlyCachedFilter,
                        borderColor = ObsidianBorder,
                        selectedBorderColor = TextSecondary
                    ),
                    modifier = Modifier
                        .testTag("discover_tab_browse")
                        .aiControllable(
                            id = "discover_browse_btn",
                            label = "浏览 OpenList 目录",
                            type = AiNodeType.BUTTON,
                            screen = "DISCOVER",
                            onClick = {
                                onToggleOnlyCached(false)
                                onBrowseFolder(activeServer?.rootFolder ?: "/")
                            }
                        )
                )
            }

            if (activeServer != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (indexStatus.isIndexing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.8.dp,
                            color = ElectricCyan
                        )
                        Text(
                            text = "索引中 ${indexStatus.indexedCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    } else if (indexStatus.indexedCount > 0) {
                        Text(
                            text = "已索引 ${indexStatus.indexedCount} 首",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    IconButton(onClick = onRebuildIndex, modifier = Modifier.testTag("discover_refresh_index_btn")) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新本地曲库索引", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Folder Breadcrumb only in Browse Mode
        if (discoverState.isBrowseMode && !discoverState.onlyCachedFilter) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianSurface)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onNavigateUp, modifier = Modifier.testTag("discover_folder_up_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回上级目录", tint = TextPrimary, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = discoverState.currentBrowsePath,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Main Song List (Clean, restrained, scannable table-style rows)
        if (discoverState.onlyCachedFilter) {
            val localCompleted = cachedSongs.filter {
                it.downloadStatus == DownloadStatus.COMPLETED.name &&
                    (discoverState.searchQuery.isBlank() ||
                        it.title.contains(discoverState.searchQuery, true) ||
                        it.artist.contains(discoverState.searchQuery, true))
            }
            if (localCompleted.isEmpty()) {
                EmptyDiscoverCard(
                    title = "暂无已完成的本地缓存 MV",
                    subtitle = "在曲库点歌后会自动完整下载 MV 与字幕到本地，离线零卡顿播放。",
                    actionLabel = "返回全部曲库",
                    onAction = { onToggleOnlyCached(false) }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(localCompleted, key = { it.id }) { song ->
                        RestrainedSongRow(
                            title = song.title,
                            artist = song.artist,
                            metaText = "本地秒播 · ${MediaFileParser.formatFileSize(song.sizeBytes)}",
                            metaColor = EmeraldReady,
                            isCachedReady = true,
                            hasSubtitle = !song.localSubtitlePath.isNullOrBlank(),
                            onOrder = { onOrderCached(song, false) },
                            onPinOrder = { onOrderCached(song, true) }
                        )
                        HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
                    }
                }
            }
        } else if (activeServer == null) {
            EmptyDiscoverCard(
                title = "尚未连接 OpenList / WebDAV 曲库",
                subtitle = "前往「服务设置」添加你的 OpenList 或纯 WebDAV 地址，保存后系统会自动静默建立本地索引，配完即可无感秒搜。",
                actionLabel = "前往配置曲库源",
                onAction = onGoToSettings
            )
        } else if (discoverState.isLoading && discoverState.items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = NeonMagenta, strokeWidth = 2.5.dp)
                    Spacer(Modifier.height(10.dp))
                    Text("正在检索 ${activeServer.name}...", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else if (discoverState.items.isEmpty()) {
            EmptyDiscoverCard(
                title = discoverState.error ?: if (indexStatus.isIndexing) "正在后台建立本地曲库索引..." else "未匹配到曲目",
                subtitle = if (indexStatus.isIndexing) {
                    "已扫描 ${indexStatus.scannedDirs} 个目录 · 随时可直接输入关键词或切到目录浏览"
                } else {
                    "当前媒体源：${activeServer.name} · 试试更短关键词或直接浏览文件夹"
                },
                actionLabel = "浏览根目录文件夹",
                onAction = { onBrowseFolder(activeServer.rootFolder) }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(discoverState.items, key = { it.remotePath }) { item ->
                    if (item.isDirectory) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onBrowseFolder(item.remotePath) }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SpotlightGoldSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Folder, contentDescription = "文件夹", tint = SpotlightGold, modifier = Modifier.size(19.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
                    } else {
                        val cached = cachedByPath["${item.serverId}:${item.remotePath}"]
                        val isCachedReady = cached?.downloadStatus == DownloadStatus.COMPLETED.name
                        val (meta, metaColor) = when (cached?.downloadStatus) {
                            DownloadStatus.COMPLETED.name -> "已缓存" to EmeraldReady
                            DownloadStatus.DOWNLOADING.name -> "缓存中 ${cached.downloadProgress}%" to ElectricCyan
                            DownloadStatus.QUEUED.name -> "排队下载" to SpotlightGold
                            else -> MediaFileParser.formatFileSize(item.sizeBytes) to TextMuted
                        }
                        RestrainedSongRow(
                            title = item.title,
                            artist = item.artist,
                            metaText = meta,
                            metaColor = metaColor,
                            isCachedReady = isCachedReady,
                            hasSubtitle = !cached?.localSubtitlePath.isNullOrBlank(),
                            onOrder = { onOrderRemote(item, false) },
                            onPinOrder = { onOrderRemote(item, true) }
                        )
                        HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
                    }
                }
            }
        }
    }

    if (showUserSwitchDialog) {
        AlertDialog(
            onDismissRequest = { showUserSwitchDialog = false },
            containerColor = ObsidianSurface,
            title = { Text("设置本机点歌人昵称", color = TextPrimary) },
            text = {
                Column {
                    Text(
                        "系统将按昵称执行「一人一首」公平排麦，并自动统计你的常唱歌单。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = tempUsername,
                        onValueChange = { tempUsername = it },
                        label = { Text("昵称") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_username_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateUsername(tempUsername)
                        showUserSwitchDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMagenta),
                    modifier = Modifier.testTag("dialog_username_confirm")
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showUserSwitchDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun RestrainedSongRow(
    title: String,
    artist: String,
    metaText: String,
    metaColor: Color,
    isCachedReady: Boolean,
    hasSubtitle: Boolean,
    onOrder: () -> Unit,
    onPinOrder: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOrder)
            .padding(horizontal = 6.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isCachedReady) EmeraldReady.copy(alpha = 0.14f) else ObsidianSurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isCachedReady) Icons.Default.DownloadDone else Icons.Default.MusicVideo,
                contentDescription = null,
                tint = if (isCachedReady) EmeraldReady else TextSecondary,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Box(
                    modifier = Modifier
                        .size(3.dp)
                        .clip(CircleShape)
                        .background(TextMuted)
                )
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = metaColor,
                    maxLines = 1
                )
                if (hasSubtitle) {
                    Text(
                        text = "词",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(ElectricCyan.copy(alpha = 0.14f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }
        IconButton(onClick = onPinOrder, modifier = Modifier.testTag("song_pin_btn")) {
            Icon(Icons.Default.VerticalAlignTop, contentDescription = "插播置顶", tint = TextSecondary, modifier = Modifier.size(19.dp))
        }
        Button(
            onClick = onOrder,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = NeonMagenta,
                contentColor = com.example.ui.theme.KtvTheme.tokens.onAccent
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            modifier = Modifier.testTag("song_order_btn")
        ) {
            Text("点歌", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun EmptyDiscoverCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.CloudQueue, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = onAction,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.testTag("discover_empty_action_btn")
        ) {
            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(actionLabel)
        }
    }
}
