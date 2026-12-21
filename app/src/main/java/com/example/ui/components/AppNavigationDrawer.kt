package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.model.AppMode
import com.example.data.model.VideoSubMode
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Classic Android left-edge swipeable Navigation Drawer (Material 3 ModalDrawerSheet).
 * Houses utility tools (Sleep Timer & Speed, Library Switcher, Chart Import Progress,
 * Dark/Light theme, Mode Switch, AI Assistant, and App Settings) so the top and bottom
 * bars stay airy and focused on playback and discovery.
 */
@Composable
fun AppNavigationDrawerSheet(
    brandTitle: String,
    appMode: AppMode,
    videoSubMode: VideoSubMode,
    isDark: Boolean,
    hasActiveMusicTimer: Boolean,
    musicTimerSummary: String,
    showLibraryPicker: Boolean,
    activeLibraryLabel: String,
    showChartImportTasks: Boolean,
    inFlightImportCount: Int,
    lanRunning: Boolean,
    guestCount: Int,
    onOpenMusicTimer: () -> Unit,
    onOpenLibraryPicker: () -> Unit,
    onOpenChartImportTasks: () -> Unit,
    onOpenQr: () -> Unit,
    onToggleDayNight: () -> Unit,
    onSwitchAppMode: (AppMode) -> Unit,
    onOpenAiPage: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val accent = tokens.accent
    val accentSoft = tokens.accentSoft
    val isVideoKtv = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.KTV
    val modeLabel = when {
        appMode == AppMode.MUSIC -> "音乐与有声书模式"
        isVideoKtv -> "视频 · K歌点唱模式"
        else -> "视频 · 全源观影模式"
    }

    ModalDrawerSheet(
        drawerContainerColor = ObsidianSurface,
        drawerContentColor = TextPrimary,
        modifier = Modifier
            .width(304.dp)
            .fillMaxHeight()
            .testTag("app_navigation_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Drawer Brand & User Header Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                accentSoft.copy(alpha = 0.85f),
                                ObsidianSurfaceElevated
                            )
                        )
                    )
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                appMode == AppMode.MUSIC -> Icons.Default.Headphones
                                isVideoKtv -> Icons.Default.Mic
                                else -> Icons.Default.Movie
                            },
                            contentDescription = null,
                            tint = tokens.onAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = brandTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = modeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(accentSoft)
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            // Section 1: Playback & Library Tools
            DrawerSectionLabel("播放与媒体工具")

            if (appMode == AppMode.MUSIC) {
                DrawerActionRow(
                    icon = Icons.Default.Timer,
                    title = "定时播放与倍速",
                    subtitle = musicTimerSummary.ifBlank { "睡眠定时关闭 · 每日定时启停 · 倍速调节" },
                    iconTint = if (hasActiveMusicTimer) accent else TextSecondary,
                    badgeText = if (hasActiveMusicTimer) "已开启" else null,
                    badgeColor = accent,
                    onClick = onOpenMusicTimer,
                    tag = "drawer_music_timer_btn"
                )
            }

            if (showLibraryPicker) {
                DrawerActionRow(
                    icon = Icons.AutoMirrored.Filled.LibraryBooks,
                    title = "切换媒体库",
                    subtitle = if (activeLibraryLabel.isNotBlank()) "当前：$activeLibraryLabel" else "选择音乐库或有声书库",
                    iconTint = accent,
                    onClick = onOpenLibraryPicker,
                    tag = "drawer_library_picker_btn"
                )
            }

            if (appMode == AppMode.MUSIC && showChartImportTasks) {
                DrawerActionRow(
                    icon = Icons.Default.CloudDownload,
                    title = "补全入库进度",
                    subtitle = if (inFlightImportCount > 0) "$inFlightImportCount 首歌曲正在后台入库" else "查看榜单缺歌补全记录",
                    iconTint = if (inFlightImportCount > 0) EmeraldReady else TextSecondary,
                    badgeText = if (inFlightImportCount > 0) "$inFlightImportCount" else null,
                    badgeColor = EmeraldReady,
                    onClick = onOpenChartImportTasks,
                    tag = "drawer_chart_imports_btn"
                )
            }

            if (isVideoKtv) {
                DrawerActionRow(
                    icon = Icons.Default.QrCode2,
                    title = "局域网扫码点歌",
                    subtitle = if (lanRunning) "服务运行中 · $guestCount 位歌友在线" else "开启手机浏览器扫码点歌",
                    iconTint = if (lanRunning) EmeraldReady else TextSecondary,
                    onClick = onOpenQr,
                    tag = "drawer_lan_qr_btn"
                )
            }

            // Theme Quick Toggle Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianSurfaceElevated.copy(alpha = 0.6f))
                    .clickable(onClick = onToggleDayNight)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("drawer_day_night_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isDark) Icons.Default.DarkMode else Icons.Default.LightMode,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(21.dp)
                    )
                    Column {
                        Text(
                            text = if (isDark) "深色外观" else "浅色外观",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "快速切换日间 / 夜间主题",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
                Switch(
                    checked = isDark,
                    onCheckedChange = { onToggleDayNight() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = tokens.onAccent,
                        checkedTrackColor = accent
                    )
                )
            }

            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.65f))

            // Section 2: Quick Mode Switcher
            DrawerSectionLabel("场景切换")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DrawerModeChip(
                    icon = Icons.Default.Headphones,
                    label = "音乐听书",
                    selected = appMode == AppMode.MUSIC,
                    onClick = { onSwitchAppMode(AppMode.MUSIC) },
                    modifier = Modifier.weight(1f).testTag("drawer_mode_music_btn")
                )
                DrawerModeChip(
                    icon = Icons.Default.Movie,
                    label = "影视 K歌",
                    selected = appMode == AppMode.VIDEO,
                    onClick = { onSwitchAppMode(AppMode.VIDEO) },
                    modifier = Modifier.weight(1f).testTag("drawer_mode_video_btn")
                )
            }

            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.65f))

            // Section 3: Settings & AI
            DrawerSectionLabel("应用管理")

            DrawerActionRow(
                icon = Icons.Default.Settings,
                title = "应用设置",
                subtitle = "媒体源、榜单服务、外观样式、备份与更新",
                iconTint = accent,
                onClick = onOpenSettings,
                tag = "drawer_settings_btn"
            )

            DrawerActionRow(
                icon = Icons.Default.AutoAwesome,
                title = "AI 助手与诊断",
                subtitle = "智能点歌对话、外观设计与运行日志",
                iconTint = TextSecondary,
                onClick = onOpenAiPage,
                tag = "drawer_ai_btn"
            )
        }
    }
}

@Composable
private fun DrawerSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = TextMuted,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 6.dp, top = 2.dp)
    )
}

@Composable
private fun DrawerActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color,
    badgeText: String? = null,
    badgeColor: Color = KtvTheme.tokens.accent,
    onClick: () -> Unit,
    tag: String
) {
    val tokens = KtvTheme.tokens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianSurfaceElevated.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = iconTint,
            modifier = Modifier.size(21.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!badgeText.isNullOrBlank()) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.onAccent,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(badgeColor)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun DrawerModeChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val accent = tokens.accent
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) tokens.accentSoft else ObsidianSurfaceElevated.copy(alpha = 0.55f),
        modifier = modifier
            .border(
                width = if (selected) 1.2.dp else 0.6.dp,
                color = if (selected) accent else ObsidianBorder,
                shape = RoundedCornerShape(14.dp)
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) accent else TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) accent else TextSecondary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}
