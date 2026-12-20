package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.CreatePlaylistRequest
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.MusicPlaybackSchedule
import com.example.ui.screens.AlbumArtThumb
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.KtvThemeTokens
import kotlin.math.abs

val SLEEP_TIMER_PRESET_MINUTES = listOf(0, 5, 10, 20, 30, 60)
val PLAYBACK_SPEED_PRESETS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

enum class MusicTimerTab(val label: String, val tag: String) {
    COUNTDOWN("倒计时", "timer_tab_countdown"),
    SCHEDULE("定时计划", "timer_tab_schedule"),
    SPEED("倍速", "timer_tab_speed")
}

/**
 * Unified visual palette allowing overlay panels (Timer/Schedule/Speed, Add-to-Playlist, Queue)
 * to render identically in layout while switching cleanly between:
 * - [fromImmersiveGlass]: album-art tinted frosted glass inside the fullscreen music stage
 * - [fromAppTheme]: app light/dark theme when opened from the Music Home or Library screens
 */
data class MusicOverlayPalette(
    val isImmersiveGlass: Boolean,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val cardBg: Color,
    val cardBgSelected: Color,
    val tabTrackBg: Color,
    val tabSelectedBg: Color,
    val border: Color,
    val borderSelected: Color,
    val divider: Color,
    val accent: Color,
    val onAccent: Color,
    val pillBg: Color,
    val pillSelectedBg: Color,
    val pillSelectedText: Color
) {
    companion object {
        fun fromAppTheme(tokens: KtvThemeTokens): MusicOverlayPalette = MusicOverlayPalette(
            isImmersiveGlass = false,
            textPrimary = tokens.textPrimary,
            textSecondary = tokens.textSecondary,
            textMuted = tokens.textMuted,
            cardBg = tokens.surfaceElevated,
            cardBgSelected = tokens.accentSoft,
            tabTrackBg = tokens.surfaceElevated,
            tabSelectedBg = tokens.surface,
            border = tokens.border,
            borderSelected = tokens.accent.copy(alpha = 0.50f),
            divider = tokens.border,
            accent = tokens.accent,
            onAccent = tokens.onAccent,
            pillBg = tokens.surfaceElevated,
            pillSelectedBg = tokens.accent,
            pillSelectedText = tokens.onAccent
        )

        fun fromImmersiveGlass(
            ambientPalette: AlbumBloomPalette?,
            fallbackAccent: Color
        ): MusicOverlayPalette {
            // Blend album primary glow gently toward luminous mist-white for crisp contrast on dark glass
            val luminousAccent = if (ambientPalette != null) {
                lerp(ambientPalette.primaryGlow, Color(0xFFF6F7FB), 0.34f)
            } else {
                lerp(fallbackAccent, Color(0xFFF6F7FB), 0.25f)
            }
            return MusicOverlayPalette(
                isImmersiveGlass = true,
                textPrimary = Color(0xFFF6F7FB),
                textSecondary = Color(0xB8E2E6F0),
                textMuted = Color(0x78CBD2E0),
                cardBg = Color.White.copy(alpha = 0.08f),
                cardBgSelected = luminousAccent.copy(alpha = 0.20f),
                tabTrackBg = Color.White.copy(alpha = 0.08f),
                tabSelectedBg = Color.White.copy(alpha = 0.18f),
                border = Color.White.copy(alpha = 0.14f),
                borderSelected = luminousAccent.copy(alpha = 0.55f),
                divider = Color.White.copy(alpha = 0.11f),
                accent = luminousAccent,
                onAccent = Color(0xFF12141B),
                pillBg = Color.White.copy(alpha = 0.09f),
                pillSelectedBg = Color.White.copy(alpha = 0.90f),
                pillSelectedText = Color(0xFF141720)
            )
        }
    }
}

fun formatSleepTimerCountdown(remainingSec: Int): String {
    if (remainingSec <= 0) return "定时"
    val mins = remainingSec / 60
    val secs = remainingSec % 60
    return String.format("%02d:%02d", mins, secs)
}

fun formatPlaybackSpeedLabel(speed: Float): String {
    val clean = (speed * 100).toInt()
    return when {
        clean % 100 == 0 -> "${clean / 100}.0x"
        clean % 10 == 0 -> "${clean / 100}.${(clean % 100) / 10}x"
        else -> "${speed}x"
    }
}

@Composable
fun CreatePlaylistDialog(
    initialTrack: JellyfinTrack? = null,
    onDismiss: () -> Unit,
    onConfirm: (CreatePlaylistRequest) -> Unit
) {
    val tokens = KtvTheme.tokens
    var name by remember { mutableStateOf("") }
    var overview by remember { mutableStateOf("") }
    var isPublic by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    MusicModalDialogShell(
        title = "新建 Jellyfin 歌单",
        icon = Icons.AutoMirrored.Filled.QueueMusic,
        accent = tokens.accent,
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text("取消") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isEmpty()) {
                            error = "请输入歌单名称"
                        } else {
                            onConfirm(
                                CreatePlaylistRequest(
                                    name = trimmed,
                                    isPublic = isPublic,
                                    overview = overview.trim(),
                                    initialTrack = initialTrack
                                )
                            )
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                    modifier = Modifier.testTag("create_playlist_confirm_btn")
                ) {
                    Text("创建", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) {
        if (initialTrack != null) {
            Text(
                text = "创建后将自动加入《${initialTrack.title}》",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary
            )
            Spacer(Modifier.height(10.dp))
        }
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it.take(40)
                error = null
            },
            label = { Text("歌单名称（同步至 Jellyfin）") },
            placeholder = { Text("如：通勤精选 / 深夜单曲") },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let { msg -> { Text(msg) } },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("create_playlist_name_input")
        )
        Spacer(Modifier.height(10.dp))
        PlaylistVisibilitySelector(
            isPublic = isPublic,
            onChange = { isPublic = it },
            palette = remember(tokens) { MusicOverlayPalette.fromAppTheme(tokens) }
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = overview,
            onValueChange = { overview = it.take(120) },
            label = { Text("歌单简介（可选）") },
            placeholder = { Text("记录歌单主题、心情或场景...") },
            maxLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("create_playlist_overview_input")
        )
    }
}

@Composable
private fun PlaylistVisibilitySelector(
    isPublic: Boolean,
    onChange: (Boolean) -> Unit,
    palette: MusicOverlayPalette
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "访问与共享权限",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textSecondary,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = { onChange(false) },
                shape = RoundedCornerShape(12.dp),
                color = if (!isPublic) palette.cardBgSelected else palette.cardBg,
                border = BorderStroke(1.dp, if (!isPublic) palette.borderSelected else palette.border),
                modifier = Modifier
                    .weight(1f)
                    .testTag("playlist_visibility_private")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (!isPublic) palette.accent else palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "私有歌单",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (!isPublic) palette.accent else palette.textPrimary
                        )
                    }
                    Text(
                        text = "仅自己可见与编辑",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                onClick = { onChange(true) },
                shape = RoundedCornerShape(12.dp),
                color = if (isPublic) palette.cardBgSelected else palette.cardBg,
                border = BorderStroke(1.dp, if (isPublic) palette.borderSelected else palette.border),
                modifier = Modifier
                    .weight(1f)
                    .testTag("playlist_visibility_shared")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Group,
                            contentDescription = null,
                            tint = if (isPublic) palette.accent else palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "共享歌单",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isPublic) palette.accent else palette.textPrimary
                        )
                    }
                    Text(
                        text = "同服用户可见（他人只读）",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistDialog(
    track: JellyfinTrack,
    playlists: List<JellyfinPlaylist>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (JellyfinPlaylist) -> Unit,
    onCreateAndAdd: (CreatePlaylistRequest) -> Unit
) {
    val tokens = KtvTheme.tokens
    val palette = remember(tokens) { MusicOverlayPalette.fromAppTheme(tokens) }

    MusicModalDialogShell(
        title = "添加到 Jellyfin 歌单",
        icon = Icons.AutoMirrored.Filled.PlaylistAdd,
        accent = tokens.accent,
        onDismiss = onDismiss,
        footer = null
    ) {
        AddToPlaylistContent(
            track = track,
            playlists = playlists,
            palette = palette,
            onSelectPlaylist = { pl ->
                onSelectPlaylist(pl)
                if (pl.canEdit) {
                    onDismiss()
                }
            },
            onCreateAndAdd = { req ->
                onCreateAndAdd(req)
                onDismiss()
            }
        )
    }
}

/**
 * Reusable Add-to-Playlist body used by BOTH the fullscreen frosted glass bottom sheet
 * and the library/discover theme-following modal dialog.
 * Groups personal playlists ("我的歌单") above shared playlists ("共享歌单"),
 * and clearly guards read-only shared playlists with inline permission notices.
 */
@Composable
fun AddToPlaylistContent(
    track: JellyfinTrack,
    playlists: List<JellyfinPlaylist>,
    palette: MusicOverlayPalette,
    onSelectPlaylist: (JellyfinPlaylist) -> Unit,
    onCreateAndAdd: (CreatePlaylistRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    var creatingNew by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newOverview by remember { mutableStateOf("") }
    var newIsPublic by remember { mutableStateOf(false) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var permissionNotice by remember { mutableStateOf<String?>(null) }

    val myPlaylists = remember(playlists) { playlists.filterNot { it.isSharedSection } }
    val sharedPlaylists = remember(playlists) { playlists.filter { it.isSharedSection } }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "${track.title}${if (track.artist.isNotBlank()) " · ${track.artist}" else ""}",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(12.dp))

        if (creatingNew) {
            val fieldColors = if (palette.isImmersiveGlass) {
                OutlinedTextFieldDefaults.colors(
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.border,
                    focusedLabelColor = palette.accent,
                    unfocusedLabelColor = palette.textSecondary,
                    focusedPlaceholderColor = palette.textMuted,
                    unfocusedPlaceholderColor = palette.textMuted,
                    cursorColor = palette.accent,
                    focusedContainerColor = Color.White.copy(alpha = 0.06f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.04f)
                )
            } else {
                OutlinedTextFieldDefaults.colors()
            }
            OutlinedTextField(
                value = newName,
                onValueChange = {
                    newName = it.take(40)
                    nameError = null
                },
                label = { Text("新歌单名称") },
                placeholder = { Text("如：深夜循环 / 通勤歌单") },
                singleLine = true,
                isError = nameError != null,
                supportingText = nameError?.let { msg -> { Text(msg) } },
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_to_playlist_new_name_input")
            )
            Spacer(Modifier.height(10.dp))
            PlaylistVisibilitySelector(
                isPublic = newIsPublic,
                onChange = { newIsPublic = it },
                palette = palette
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = newOverview,
                onValueChange = { newOverview = it.take(120) },
                label = { Text("歌单简介（可选）") },
                placeholder = { Text("可选填写描述...") },
                maxLines = 2,
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_to_playlist_new_overview_input")
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { creatingNew = false }) {
                    Text("返回已有歌单", color = palette.textSecondary)
                }
                Button(
                    onClick = {
                        val trimmed = newName.trim()
                        if (trimmed.isEmpty()) {
                            nameError = "请输入歌单名称"
                        } else {
                            onCreateAndAdd(
                                CreatePlaylistRequest(
                                    name = trimmed,
                                    isPublic = newIsPublic,
                                    overview = newOverview.trim(),
                                    initialTrack = track
                                )
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.pillSelectedBg,
                        contentColor = palette.pillSelectedText
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("add_to_playlist_confirm_new_btn")
                ) {
                    Text("创建并加入", fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            Surface(
                onClick = { creatingNew = true },
                shape = RoundedCornerShape(14.dp),
                color = palette.cardBgSelected,
                border = BorderStroke(1.dp, palette.borderSelected),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_to_playlist_create_new_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                    Text(
                        text = "新建歌单并加入此歌曲",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (!permissionNotice.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFEF5350).copy(alpha = 0.14f))
                        .border(0.8.dp, Color(0xFFEF5350).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("add_to_playlist_permission_notice"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFEF5350), modifier = Modifier.size(16.dp))
                    Text(
                        text = permissionNotice!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textPrimary
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (playlists.isEmpty()) {
                Text(
                    text = "暂无已有歌单，点击上方按钮新建第一个 Jellyfin 歌单。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (myPlaylists.isNotEmpty()) {
                        Text(
                            text = "我的歌单 (${myPlaylists.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                        myPlaylists.forEach { pl ->
                            AddToPlaylistOptionRow(
                                playlist = pl,
                                palette = palette,
                                onClick = {
                                    permissionNotice = null
                                    onSelectPlaylist(pl)
                                }
                            )
                        }
                    }

                    if (sharedPlaylists.isNotEmpty()) {
                        if (myPlaylists.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                        }
                        Text(
                            text = "共享歌单 (${sharedPlaylists.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                        sharedPlaylists.forEach { pl ->
                            AddToPlaylistOptionRow(
                                playlist = pl,
                                palette = palette,
                                onClick = {
                                    if (!pl.canEdit) {
                                        permissionNotice = "「${pl.name}」为他人共享的只读歌单，当前账号无编辑权限，无法添加歌曲"
                                        onSelectPlaylist(pl)
                                    } else {
                                        permissionNotice = null
                                        onSelectPlaylist(pl)
                                    }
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
private fun AddToPlaylistOptionRow(
    playlist: JellyfinPlaylist,
    palette: MusicOverlayPalette,
    onClick: () -> Unit
) {
    val editable = playlist.canEdit
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (editable) palette.cardBg else palette.cardBg.copy(alpha = 0.55f))
            .border(0.8.dp, palette.border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("add_to_playlist_item_${playlist.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArtThumb(imageUrl = playlist.imageUrl, sizeDp = 42, cornerDp = 9)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (editable) palette.textPrimary else palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = playlist.visibilityLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (editable) palette.accent else palette.textMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (editable) palette.cardBgSelected else palette.tabTrackBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Text(
                text = if (editable) {
                    "${playlist.songCount} 首曲目"
                } else {
                    "${playlist.songCount} 首曲目 · 无编辑权限"
                },
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
        }
        Icon(
            imageVector = if (editable) Icons.Default.Add else Icons.Default.Lock,
            contentDescription = if (editable) "加入此歌单" else "只读歌单无编辑权限",
            tint = if (editable) palette.accent else palette.textMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Home-screen / non-fullscreen Dialog for Timer, Scheduled Start/Stop, and Playback Speed.
 * Follows the app's light/dark theme and reuses the compact 3-tab single-screen layout.
 */
@Composable
fun MusicTimerAndSpeedDialog(
    sleepTimerRemainingSec: Int,
    sleepTimerPresetMinutes: Int,
    playbackSpeed: Float,
    playbackSchedule: MusicPlaybackSchedule = MusicPlaybackSchedule(),
    initialTab: MusicTimerTab = MusicTimerTab.COUNTDOWN,
    onSelectSleepTimer: (Int) -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onSavePlaybackSchedule: (MusicPlaybackSchedule) -> Unit = {},
    onDismiss: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val palette = remember(tokens) { MusicOverlayPalette.fromAppTheme(tokens) }

    MusicModalDialogShell(
        title = "定时与倍速",
        icon = Icons.Default.Timer,
        accent = tokens.accent,
        onDismiss = onDismiss,
        footer = null
    ) {
        MusicTimerAndSpeedContent(
            sleepTimerRemainingSec = sleepTimerRemainingSec,
            sleepTimerPresetMinutes = sleepTimerPresetMinutes,
            playbackSpeed = playbackSpeed,
            playbackSchedule = playbackSchedule,
            initialTab = initialTab,
            palette = palette,
            onSelectSleepTimer = onSelectSleepTimer,
            onSelectPlaybackSpeed = onSelectPlaybackSpeed,
            onSavePlaybackSchedule = onSavePlaybackSchedule
        )
    }
}

/**
 * Compact 3-tab single-screen control center (Countdown / Scheduled Start-Stop / Speed).
 * Zero scrolling required on portrait phones; renders cleanly in both album frosted glass
 * and standard app light/dark theme.
 */
@Composable
fun MusicTimerAndSpeedContent(
    sleepTimerRemainingSec: Int,
    sleepTimerPresetMinutes: Int,
    playbackSpeed: Float,
    playbackSchedule: MusicPlaybackSchedule,
    initialTab: MusicTimerTab = MusicTimerTab.COUNTDOWN,
    palette: MusicOverlayPalette,
    onSelectSleepTimer: (Int) -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onSavePlaybackSchedule: (MusicPlaybackSchedule) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var draftSchedule by remember(playbackSchedule) { mutableStateOf(playbackSchedule) }
    var editingStart by remember { mutableStateOf(true) }

    val countdownActive = sleepTimerRemainingSec > 0
    val scheduleActive = playbackSchedule.hasActiveRule
    val speedActive = abs(playbackSpeed - 1.0f) > 0.02f

    Column(modifier = modifier.fillMaxWidth()) {
        // Segmented 3-Tab Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.tabTrackBg)
                .border(0.7.dp, palette.border, RoundedCornerShape(14.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MusicTimerTab.entries.forEach { tab ->
                val selected = activeTab == tab
                val hasActiveDot = when (tab) {
                    MusicTimerTab.COUNTDOWN -> countdownActive
                    MusicTimerTab.SCHEDULE -> scheduleActive
                    MusicTimerTab.SPEED -> speedActive
                }
                val tabLabel = when (tab) {
                    MusicTimerTab.COUNTDOWN -> if (countdownActive) formatSleepTimerCountdown(sleepTimerRemainingSec) else "倒计时"
                    MusicTimerTab.SCHEDULE -> "定时计划"
                    MusicTimerTab.SPEED -> if (speedActive) formatPlaybackSpeedLabel(playbackSpeed) else "倍速"
                }
                Surface(
                    onClick = { activeTab = tab },
                    shape = RoundedCornerShape(11.dp),
                    color = if (selected) palette.tabSelectedBg else Color.Transparent,
                    border = if (selected) BorderStroke(0.7.dp, palette.border) else null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(tab.tag)
                ) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = tabLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) palette.textPrimary else palette.textSecondary,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (hasActiveDot) {
                            Spacer(Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = { fadeIn(tween(170)) togetherWith fadeOut(tween(130)) },
            label = "music_timer_tab_switch"
        ) { tab ->
            when (tab) {
                MusicTimerTab.COUNTDOWN -> {
                    CountdownTabBody(
                        sleepTimerRemainingSec = sleepTimerRemainingSec,
                        sleepTimerPresetMinutes = sleepTimerPresetMinutes,
                        palette = palette,
                        onSelectSleepTimer = onSelectSleepTimer
                    )
                }
                MusicTimerTab.SCHEDULE -> {
                    ScheduleTabBody(
                        draftSchedule = draftSchedule,
                        savedSchedule = playbackSchedule,
                        editingStart = editingStart,
                        palette = palette,
                        onSelectEditingStart = { editingStart = it },
                        onDraftChange = { draftSchedule = it },
                        onSaveSchedule = onSavePlaybackSchedule
                    )
                }
                MusicTimerTab.SPEED -> {
                    PlaybackSpeedTabBody(
                        playbackSpeed = playbackSpeed,
                        palette = palette,
                        onSelectPlaybackSpeed = onSelectPlaybackSpeed
                    )
                }
            }
        }
    }
}

@Composable
private fun CountdownTabBody(
    sleepTimerRemainingSec: Int,
    sleepTimerPresetMinutes: Int,
    palette: MusicOverlayPalette,
    onSelectSleepTimer: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (sleepTimerRemainingSec > 0) "倒计时运行中，到点自动暂停" else "选择时长，最长支持 1 小时",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            if (sleepTimerRemainingSec > 0) {
                Text(
                    text = formatSleepTimerCountdown(sleepTimerRemainingSec),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.accent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("sleep_timer_countdown_text")
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Uniform 3 x 2 grid (zero ragged wrapping)
        val rows = SLEEP_TIMER_PRESET_MINUTES.chunked(3)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { minutes ->
                        val isSelected = if (minutes == 0) {
                            sleepTimerRemainingSec <= 0
                        } else {
                            sleepTimerRemainingSec > 0 && sleepTimerPresetMinutes == minutes
                        }
                        val label = if (minutes == 0) "关闭" else "${minutes}分钟"
                        UniformGlassCell(
                            label = label,
                            selected = isSelected,
                            palette = palette,
                            onClick = { onSelectSleepTimer(minutes) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sleep_timer_$minutes")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleTabBody(
    draftSchedule: MusicPlaybackSchedule,
    savedSchedule: MusicPlaybackSchedule,
    editingStart: Boolean,
    palette: MusicOverlayPalette,
    onSelectEditingStart: (Boolean) -> Unit,
    onDraftChange: (MusicPlaybackSchedule) -> Unit,
    onSaveSchedule: (MusicPlaybackSchedule) -> Unit
) {
    val switchColors = if (palette.isImmersiveGlass) {
        SwitchDefaults.colors(
            checkedThumbColor = palette.pillSelectedText,
            checkedTrackColor = palette.pillSelectedBg,
            uncheckedThumbColor = palette.textSecondary,
            uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
            uncheckedBorderColor = Color.White.copy(alpha = 0.20f)
        )
    } else {
        SwitchDefaults.colors()
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Compact header with master switch
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "单任务自动播放计划",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "播放器运行中到点自动连播与暂停",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
            }
            Switch(
                checked = draftSchedule.enabled,
                onCheckedChange = { checked ->
                    val next = draftSchedule.copy(
                        enabled = checked,
                        startEnabled = if (checked && !draftSchedule.startEnabled && !draftSchedule.stopEnabled) true else draftSchedule.startEnabled
                    )
                    onDraftChange(next)
                    onSaveSchedule(next)
                },
                colors = switchColors,
                modifier = Modifier.testTag("schedule_enabled_switch")
            )
        }

        Spacer(Modifier.height(12.dp))

        // Side-by-Side 2-Column Start / Stop Time Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CompactScheduleCard(
                title = "定时开始",
                timeText = draftSchedule.formatStartTime(),
                enabled = draftSchedule.startEnabled,
                focused = editingStart,
                palette = palette,
                cardTag = "schedule_card_start",
                toggleTag = "schedule_start_toggle",
                timeTextTag = "schedule_start_time_text",
                onFocus = { onSelectEditingStart(true) },
                onToggleEnabled = {
                    val nextOn = !draftSchedule.startEnabled
                    onDraftChange(draftSchedule.copy(startEnabled = nextOn))
                    if (nextOn) onSelectEditingStart(true)
                },
                modifier = Modifier.weight(1f)
            )
            CompactScheduleCard(
                title = "定时停止",
                timeText = draftSchedule.formatStopTime(),
                enabled = draftSchedule.stopEnabled,
                focused = !editingStart,
                palette = palette,
                cardTag = "schedule_card_stop",
                toggleTag = "schedule_stop_toggle",
                timeTextTag = "schedule_stop_time_text",
                onFocus = { onSelectEditingStart(false) },
                onToggleEnabled = {
                    val nextOn = !draftSchedule.stopEnabled
                    onDraftChange(draftSchedule.copy(stopEnabled = nextOn))
                    if (nextOn) onSelectEditingStart(false)
                },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(10.dp))

        // Single Shared Compact Time Stepper Bar for whichever card is selected
        val activeHour = if (editingStart) draftSchedule.startHour else draftSchedule.stopHour
        val activeMin = if (editingStart) draftSchedule.startMinute else draftSchedule.stopMinute
        val activePrefix = if (editingStart) "schedule_start" else "schedule_stop"

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.cardBg)
                .border(0.8.dp, palette.border, RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Hour stepper
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (editingStart) "开始·时" else "停止·时",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
                IconButton(
                    onClick = {
                        onDraftChange(
                            if (editingStart) draftSchedule.copy(startHour = (draftSchedule.startHour + 23) % 24, startEnabled = true)
                            else draftSchedule.copy(stopHour = (draftSchedule.stopHour + 23) % 24, stopEnabled = true)
                        )
                    },
                    modifier = Modifier.testTag("${activePrefix}_hour_minus")
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "减少小时", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = String.format("%02d", activeHour),
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = {
                        onDraftChange(
                            if (editingStart) draftSchedule.copy(startHour = (draftSchedule.startHour + 1) % 24, startEnabled = true)
                            else draftSchedule.copy(stopHour = (draftSchedule.stopHour + 1) % 24, stopEnabled = true)
                        )
                    },
                    modifier = Modifier.testTag("${activePrefix}_hour_plus")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "增加小时", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                }
            }

            // Minute stepper (5-min increments)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "分",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
                IconButton(
                    onClick = {
                        onDraftChange(
                            if (editingStart) draftSchedule.copy(startMinute = (draftSchedule.startMinute + 55) % 60, startEnabled = true)
                            else draftSchedule.copy(stopMinute = (draftSchedule.stopMinute + 55) % 60, stopEnabled = true)
                        )
                    },
                    modifier = Modifier.testTag("${activePrefix}_min_minus")
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "减少5分钟", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = String.format("%02d", activeMin),
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = {
                        onDraftChange(
                            if (editingStart) draftSchedule.copy(startMinute = (draftSchedule.startMinute + 5) % 60, startEnabled = true)
                            else draftSchedule.copy(stopMinute = (draftSchedule.stopMinute + 5) % 60, stopEnabled = true)
                        )
                    },
                    modifier = Modifier.testTag("${activePrefix}_min_plus")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "增加5分钟", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Repeat daily + Save / Disable actions on a single balanced row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "每天重复",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textPrimary
                )
                Switch(
                    checked = draftSchedule.repeatDaily,
                    onCheckedChange = { onDraftChange(draftSchedule.copy(repeatDaily = it)) },
                    colors = switchColors,
                    modifier = Modifier.testTag("schedule_repeat_daily_switch")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (savedSchedule.hasActiveRule) {
                    OutlinedButton(
                        onClick = {
                            val disabled = draftSchedule.copy(enabled = false)
                            onDraftChange(disabled)
                            onSaveSchedule(disabled)
                        },
                        border = BorderStroke(0.9.dp, palette.border),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.testTag("schedule_clear_btn")
                    ) {
                        Text("关闭", color = palette.textSecondary)
                    }
                }
                Button(
                    onClick = {
                        val ensured = draftSchedule.copy(
                            enabled = true,
                            startEnabled = if (!draftSchedule.startEnabled && !draftSchedule.stopEnabled) true else draftSchedule.startEnabled
                        )
                        onDraftChange(ensured)
                        onSaveSchedule(ensured)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.pillSelectedBg,
                        contentColor = palette.pillSelectedText
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("schedule_save_btn")
                ) {
                    Text(
                        text = if (savedSchedule.hasActiveRule) "更新计划" else "启用计划",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactScheduleCard(
    title: String,
    timeText: String,
    enabled: Boolean,
    focused: Boolean,
    palette: MusicOverlayPalette,
    cardTag: String,
    toggleTag: String,
    timeTextTag: String,
    onFocus: () -> Unit,
    onToggleEnabled: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onFocus,
        shape = RoundedCornerShape(16.dp),
        color = if (focused) palette.cardBgSelected else palette.cardBg,
        border = BorderStroke(
            width = if (focused) 1.2.dp else 0.8.dp,
            color = if (focused) palette.borderSelected else palette.border
        ),
        modifier = modifier.testTag(cardTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (enabled) palette.textPrimary else palette.textSecondary,
                    fontWeight = FontWeight.Medium
                )
                Surface(
                    onClick = onToggleEnabled,
                    shape = RoundedCornerShape(999.dp),
                    color = if (enabled) palette.pillSelectedBg else palette.pillBg,
                    modifier = Modifier.testTag(toggleTag)
                ) {
                    Text(
                        text = if (enabled) "开" else "关",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (enabled) palette.pillSelectedText else palette.textMuted,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = timeText,
                fontSize = 26.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.Bold,
                color = if (enabled) palette.textPrimary else palette.textMuted,
                modifier = Modifier.testTag(timeTextTag)
            )
        }
    }
}

@Composable
private fun PlaybackSpeedTabBody(
    playbackSpeed: Float,
    palette: MusicOverlayPalette,
    onSelectPlaybackSpeed: (Float) -> Unit
) {
    val speedLabel = formatPlaybackSpeedLabel(playbackSpeed)
    val speedHint = when {
        abs(playbackSpeed - 1.0f) < 0.02f -> "原速播放 · 适合音乐欣赏"
        playbackSpeed > 1.0f -> "加速播放 · 适合有声书与播客"
        else -> "慢速播放 · 适合跟唱与精听"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = speedHint,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            Text(
                text = speedLabel,
                style = MaterialTheme.typography.titleLarge,
                color = palette.accent,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("playback_speed_active_text")
            )
        }

        Spacer(Modifier.height(14.dp))

        // Uniform 4 x 2 grid (7 presets + 1 Reset button = balanced 4x2 grid)
        val firstRow = PLAYBACK_SPEED_PRESETS.take(4)
        val secondRow = PLAYBACK_SPEED_PRESETS.drop(4)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                firstRow.forEach { speed ->
                    val label = formatPlaybackSpeedLabel(speed)
                    val selected = abs(playbackSpeed - speed) < 0.02f
                    UniformGlassCell(
                        label = label,
                        selected = selected,
                        palette = palette,
                        onClick = { onSelectPlaybackSpeed(speed) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("playback_speed_$label")
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                secondRow.forEach { speed ->
                    val label = formatPlaybackSpeedLabel(speed)
                    val selected = abs(playbackSpeed - speed) < 0.02f
                    UniformGlassCell(
                        label = label,
                        selected = selected,
                        palette = palette,
                        onClick = { onSelectPlaybackSpeed(speed) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("playback_speed_$label")
                    )
                }
                UniformGlassCell(
                    label = "原速",
                    selected = false,
                    palette = palette,
                    onClick = { onSelectPlaybackSpeed(1.0f) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("playback_speed_reset_btn")
                )
            }
        }
    }
}

@Composable
private fun UniformGlassCell(
    label: String,
    selected: Boolean,
    palette: MusicOverlayPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) palette.pillSelectedBg else palette.pillBg,
        border = BorderStroke(
            width = if (selected) 1.dp else 0.8.dp,
            color = if (selected) palette.pillSelectedBg else palette.border
        ),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) palette.pillSelectedText else palette.textPrimary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MusicModalDialogShell(
    title: String,
    icon: ImageVector,
    accent: Color,
    onDismiss: () -> Unit,
    footer: (@Composable () -> Unit)?,
    content: @Composable () -> Unit
) {
    val tokens = KtvTheme.tokens
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = tokens.surface,
            border = BorderStroke(1.dp, tokens.border),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 500.dp)
                .heightIn(max = 620.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 6.dp, top = 10.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭", tint = tokens.textSecondary)
                    }
                }
                HorizontalDivider(color = tokens.border, thickness = 0.7.dp)
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    content()
                }
                if (footer != null) {
                    HorizontalDivider(color = tokens.border, thickness = 0.7.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        footer()
                    }
                }
            }
        }
    }
}
