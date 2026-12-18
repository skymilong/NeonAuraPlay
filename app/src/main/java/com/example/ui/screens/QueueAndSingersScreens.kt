package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiNodeType
import com.example.ai.aiControllable
import com.example.data.local.CachedSongEntity
import com.example.data.local.PersonalPlaylistItemEntity
import com.example.data.local.QueueItemEntity
import com.example.data.local.SingerSongStatEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.QueueItemStatus
import com.example.data.model.SingerSummary
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonMagentaSoft
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SpotlightGold
import com.example.ui.theme.SpotlightGoldSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun QueueScreen(
    queue: List<QueueItemEntity>,
    cachedSongs: List<CachedSongEntity>,
    fairRoundRobinEnabled: Boolean,
    onToggleFairMode: (Boolean) -> Unit,
    onPinItem: (Long) -> Unit,
    onRemoveItem: (Long) -> Unit,
    onClearQueue: () -> Unit,
    onRetryDownload: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val cachedMap = remember(cachedSongs) { cachedSongs.associateBy { it.id } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("queue_screen")
    ) {
        // Fair Round-Robin ("一人一首") Control Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianSurface)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (fairRoundRobinEnabled) "一人一首 · 公平轮唱模式" else "先点先唱 · 顺序模式",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (fairRoundRobinEnabled) ElectricCyan else TextPrimary
                )
                Text(
                    text = if (fairRoundRobinEnabled) "按用户名轮次自动穿插排麦，防止单人霸麦" else "严格按照点歌提交时间依次播放",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
            Switch(
                checked = fairRoundRobinEnabled,
                onCheckedChange = onToggleFairMode,
                colors = SwitchDefaults.colors(checkedThumbColor = ElectricCyan, checkedTrackColor = ObsidianSurfaceElevated),
                modifier = Modifier
                    .testTag("queue_fair_toggle")
                    .aiControllable(
                        id = "queue_fair_toggle",
                        label = "一人一首公平轮唱开关",
                        type = AiNodeType.TOGGLE,
                        screen = "QUEUE",
                        currentValue = if (fairRoundRobinEnabled) "开启" else "关闭",
                        onClick = { onToggleFairMode(!fairRoundRobinEnabled) }
                    )
            )
            if (queue.isNotEmpty()) {
                IconButton(
                    onClick = onClearQueue,
                    modifier = Modifier
                        .testTag("queue_clear_btn")
                        .aiControllable("queue_clear_btn", "清空队列", AiNodeType.BUTTON, "QUEUE", onClick = onClearQueue)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "清空队列", tint = ErrorCrimson)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (queue.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ObsidianSurface)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
                    .padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.QueueMusic, contentDescription = null, tint = NeonMagenta, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("排麦队列为空", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text("点歌或手机扫码点歌后，将按排麦顺序自动完整缓存到本地播放", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 84.dp)
            ) {
                itemsIndexed(queue, key = { _, item -> item.id }) { idx, item ->
                    val song = cachedMap[item.cachedSongId]
                    val isPlaying = item.status == QueueItemStatus.PLAYING.name
                    val dlStatus = song?.downloadStatus ?: DownloadStatus.QUEUED.name
                    val progress = song?.downloadProgress ?: 0

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isPlaying) NeonMagentaSoft.copy(alpha = 0.65f) else ObsidianSurface)
                            .border(
                                width = 1.dp,
                                color = ObsidianBorder,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .padding(12.dp)
                            .testTag("queue_item_$idx")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isPlaying) NeonMagenta else ObsidianSurfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isPlaying) com.example.ui.theme.KtvTheme.tokens.onAccent else TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    BadgePill(text = item.orderedBy, bg = NeonMagentaSoft, fg = NeonMagenta)
                                    when {
                                        isPlaying -> BadgePill(text = "演唱中", bg = EmeraldReady.copy(alpha = 0.2f), fg = EmeraldReady)
                                        item.isPinned -> BadgePill(text = "置顶插播", bg = SpotlightGoldSoft, fg = SpotlightGold)
                                        else -> BadgePill(text = "第 ${item.roundIndex} 轮", bg = ObsidianSurfaceElevated, fg = ElectricCyan)
                                    }
                                    val cacheText = when (dlStatus) {
                                        DownloadStatus.COMPLETED.name -> "本地已就绪"
                                        DownloadStatus.DOWNLOADING.name -> "缓存中 $progress%"
                                        DownloadStatus.FAILED.name -> "下载失败"
                                        else -> "排队缓存"
                                    }
                                    Text(cacheText, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                            }

                            if (!isPlaying) {
                                IconButton(onClick = { onPinItem(item.id) }, modifier = Modifier.testTag("queue_pin_$idx")) {
                                    Icon(Icons.Default.VerticalAlignTop, contentDescription = "置顶插播", tint = SpotlightGold)
                                }
                                IconButton(onClick = { onRemoveItem(item.id) }, modifier = Modifier.testTag("queue_remove_$idx")) {
                                    Icon(Icons.Default.Delete, contentDescription = "移除队列", tint = TextSecondary)
                                }
                            } else if (dlStatus == DownloadStatus.FAILED.name && song != null) {
                                TextButton(onClick = { onRetryDownload(song.id) }) {
                                    Text("重试下载", color = ElectricCyan)
                                }
                            }
                        }

                        if (dlStatus == DownloadStatus.DOWNLOADING.name) {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { progress.coerceIn(0, 100) / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = ElectricCyan,
                                trackColor = ObsidianSurfaceElevated
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SingersScreen(
    singerSummaries: List<SingerSummary>,
    allStats: List<SingerSongStatEntity>,
    allPlaylists: List<PersonalPlaylistItemEntity>,
    defaultUsername: String,
    onAddPersonalSong: (username: String, title: String, artist: String) -> Unit,
    onImportBulk: (username: String, multiline: String) -> Unit,
    onDeletePersonalSong: (Long) -> Unit,
    onQuickOrderFromOpenList: (title: String, artist: String, username: String, pin: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedUser by remember { mutableStateOf<String?>(null) }
    var newSongTitle by remember { mutableStateOf("") }
    var newSongArtist by remember { mutableStateOf("") }
    var showBulkDialog by remember { mutableStateOf(false) }
    var bulkText by remember { mutableStateOf("") }

    val allUsernames = remember(singerSummaries, allPlaylists, defaultUsername) {
        (listOf(defaultUsername) + singerSummaries.map { it.username } + allPlaylists.map { it.username })
            .distinct()
    }
    val activeUserForInput = selectedUser ?: defaultUsername

    val filteredStats = remember(allStats, selectedUser) {
        if (selectedUser == null) allStats else allStats.filter { it.username.equals(selectedUser, true) }
    }
    val filteredPlaylists = remember(allPlaylists, selectedUser) {
        if (selectedUser == null) allPlaylists else allPlaylists.filter { it.username.equals(selectedUser, true) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("singers_screen")
    ) {
        // Member Filter Strip
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                FilterChip(
                    selected = selectedUser == null,
                    onClick = { selectedUser = null },
                    label = { Text("全部成员") },
                    modifier = Modifier.testTag("singers_filter_all")
                )
            }
            items(allUsernames) { user ->
                val summary = singerSummaries.firstOrNull { it.username == user }
                val suffix = if (summary != null) " (${summary.totalSings})" else ""
                FilterChip(
                    selected = selectedUser == user,
                    onClick = { selectedUser = user },
                    label = { Text("$user$suffix") },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("singers_filter_$user")
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Add to Personal Repertoire Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianSurface)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "录入「$activeUserForInput」的常唱/想唱歌单",
                    style = MaterialTheme.typography.titleMedium,
                    color = SpotlightGold
                )
                TextButton(
                    onClick = { showBulkDialog = true },
                    modifier = Modifier.testTag("singers_bulk_import_btn")
                ) {
                    Icon(Icons.Default.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("批量导入")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newSongTitle,
                    onValueChange = { newSongTitle = it },
                    placeholder = { Text("歌名（如：十年）") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("singers_song_title_input")
                        .aiControllable("singers_song_title_input", "常唱歌单歌名输入框", AiNodeType.TEXT_INPUT, "SINGERS", newSongTitle, onInput = { newSongTitle = it })
                )
                OutlinedTextField(
                    value = newSongArtist,
                    onValueChange = { newSongArtist = it },
                    placeholder = { Text("歌手") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("singers_song_artist_input")
                        .aiControllable("singers_song_artist_input", "常唱歌单歌手输入框", AiNodeType.TEXT_INPUT, "SINGERS", newSongArtist, onInput = { newSongArtist = it })
                )
                Button(
                    onClick = {
                        if (newSongTitle.isNotBlank()) {
                            onAddPersonalSong(activeUserForInput, newSongTitle, newSongArtist)
                            newSongTitle = ""
                            newSongArtist = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMagenta),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    modifier = Modifier
                        .testTag("singers_add_song_btn")
                        .aiControllable("singers_add_song_btn", "保存歌曲到常唱歌单", AiNodeType.BUTTON, "SINGERS", onClick = {
                            if (newSongTitle.isNotBlank()) {
                                onAddPersonalSong(activeUserForInput, newSongTitle, newSongArtist)
                                newSongTitle = ""
                                newSongArtist = ""
                            }
                        })
                ) {
                    Icon(Icons.Default.Add, contentDescription = "保存")
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 84.dp)
        ) {
            if (filteredPlaylists.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                        Text("个人想唱歌单 · 一键回查 OpenList 下载点播", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                    }
                }
                items(filteredPlaylists, key = { "pl_${it.id}" }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianSurface)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(3.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                BadgePill(item.username, NeonMagentaSoft, NeonMagenta)
                                if (item.artist.isNotBlank()) {
                                    Text(item.artist, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                }
                            }
                        }
                        IconButton(onClick = { onDeletePersonalSong(item.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "删除歌单项", tint = TextSecondary)
                        }
                        Button(
                            onClick = { onQuickOrderFromOpenList(item.title, item.artist, item.username, false) },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianSurface),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("repertoire_quick_order_btn")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("找歌点播", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = SpotlightGold, modifier = Modifier.size(18.dp))
                    Text("包厢常唱统计榜", style = MaterialTheme.typography.titleMedium, color = SpotlightGold)
                }
            }

            if (filteredStats.isEmpty()) {
                item {
                    Text(
                        text = "暂无历史演唱统计，点歌开唱后将自动统计每个人的拿手好歌。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            } else {
                items(filteredStats, key = { "st_${it.id}" }) { stat ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianSurface)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stat.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                BadgePill(stat.username, NeonMagentaSoft, NeonMagenta)
                                BadgePill("唱过 ${stat.singCount} 次", SpotlightGoldSoft, SpotlightGold)
                                Text(stat.artist, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = { onQuickOrderFromOpenList(stat.title, stat.artist, selectedUser ?: stat.username, false) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("stat_quick_order_btn")
                        ) {
                            Text("再唱一次")
                        }
                    }
                }
            }
        }
    }

    if (showBulkDialog) {
        AlertDialog(
            onDismissRequest = { showBulkDialog = false },
            containerColor = ObsidianSurface,
            title = { Text("批量导入「$activeUserForInput」常唱歌单", color = TextPrimary) },
            text = {
                Column {
                    Text("每行输入一首歌，支持「歌手 - 歌名」或纯「歌名」格式：", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = bulkText,
                        onValueChange = { bulkText = it },
                        minLines = 5,
                        maxLines = 8,
                        placeholder = { Text("周杰伦 - 晴天\n陈奕迅 - 十年\n海阔天空") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("singers_bulk_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportBulk(activeUserForInput, bulkText)
                        bulkText = ""
                        showBulkDialog = false
                    },
                    modifier = Modifier.testTag("singers_bulk_confirm")
                ) { Text("导入歌单") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun BadgePill(text: String, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = fg,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}
