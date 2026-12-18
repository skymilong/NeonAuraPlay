package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.ai.AiChatMessage
import com.example.ai.VoiceEngineState
import com.example.ai.VoiceUiStatus
import com.example.data.local.CachedSongEntity
import com.example.data.model.LanServerStatus
import com.example.data.model.SubtitleCandidate
import com.example.diagnostics.DiagLevel
import com.example.diagnostics.DiagLogEntry
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonMagentaSoft
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SpotlightGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.SubtitleSheetState

@Composable
fun SubtitleMountDialog(
    sheetState: SubtitleSheetState,
    targetSong: CachedSongEntity?,
    onDismiss: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onMountCandidate: (SubtitleCandidate) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onRemoveSubtitle: (Long) -> Unit
) {
    if (!sheetState.isOpen) return
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(ObsidianSurface)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(22.dp))
                .padding(16.dp)
                .testTag("subtitle_mount_dialog")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Subtitles, contentDescription = null, tint = ElectricCyan)
                    Text("字幕搜索与本地挂载", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "关闭", tint = TextSecondary)
                }
            }

            if (targetSong != null) {
                Text(
                    text = "当前歌曲：${targetSong.title} · ${targetSong.subtitleSource ?: "尚未挂载字幕"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (!targetSong.localSubtitlePath.isNullOrBlank()) EmeraldReady else TextSecondary,
                    maxLines = 2
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { onAdjustOffset(-200L) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("subtitle_offset_minus")
                    ) { Text("-0.2s") }
                    Text(
                        text = "偏移 ${targetSong.subtitleOffsetMs}ms",
                        style = MaterialTheme.typography.labelLarge,
                        color = SpotlightGold,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                    OutlinedButton(
                        onClick = { onAdjustOffset(200L) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("subtitle_offset_plus")
                    ) { Text("+0.2s") }
                    if (!targetSong.localSubtitlePath.isNullOrBlank()) {
                        IconButton(onClick = { onRemoveSubtitle(targetSong.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "卸载字幕", tint = ErrorCrimson)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = sheetState.query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("输入歌名搜 OpenList & LRCLIB") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("subtitle_search_input")
                )
                Button(
                    onClick = onSearch,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMagenta),
                    modifier = Modifier.testTag("subtitle_search_btn")
                ) {
                    Icon(Icons.Default.Search, contentDescription = "搜索字幕")
                }
            }

            if (!sheetState.statusMessage.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(sheetState.statusMessage, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
            }

            Spacer(Modifier.height(8.dp))
            if (sheetState.isSearching) {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricCyan)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sheetState.candidates, key = { it.id }) { cand ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianSurfaceElevated)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cand.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${cand.sourceType.label} · ${cand.artist} · .${cand.format}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { onMountCandidate(cand) },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("subtitle_mount_btn")
                            ) { Text("挂载", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LanQrDialog(
    isOpen: Boolean,
    lanStatus: LanServerStatus,
    qrBitmap: Bitmap?,
    onDismiss: () -> Unit,
    onToggleServer: (Boolean) -> Unit
) {
    if (!isOpen) return
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(ObsidianSurface)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(24.dp))
                .padding(20.dp)
                .testTag("lan_qr_dialog"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, tint = NeonMagenta)
                    Text("手机扫码 · 局域网点歌", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "关闭", tint = TextSecondary)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "手机连接同一 Wi-Fi 扫码，输入昵称即可开启「一人一首」公平点歌与个人常唱歌单",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))

            if (lanStatus.isRunning && qrBitmap != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White)
                        .padding(12.dp)
                ) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "局域网扫码点歌二维码",
                        modifier = Modifier.size(210.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = lanStatus.url,
                    style = MaterialTheme.typography.titleMedium,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("lan_qr_url_text")
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "在线点歌好友：${lanStatus.activeGuestCount} 人" +
                        if (lanStatus.passcodeRequired) " · 已启用包厢口令" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = SpotlightGold
                )
            } else {
                Text(
                    text = lanStatus.error ?: "局域网点歌服务未运行",
                    color = ErrorCrimson,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { onToggleServer(!lanStatus.isRunning) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (lanStatus.isRunning) ObsidianSurfaceElevated else NeonMagenta,
                    contentColor = if (lanStatus.isRunning) TextPrimary else Color.White
                ),
                modifier = Modifier.fillMaxWidth().testTag("lan_qr_toggle_btn")
            ) {
                Text(if (lanStatus.isRunning) "停止局域网服务" else "立即启动局域网点歌台")
            }
        }
    }
}

@Composable
fun FloatingVoiceAiOrb(
    voiceStatus: VoiceUiStatus,
    onOrbClick: () -> Unit,
    onOpenConsole: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isStandby = voiceStatus.state == VoiceEngineState.STANDBY_WAKE
    val isActive = voiceStatus.state != VoiceEngineState.IDLE &&
        voiceStatus.state != VoiceEngineState.ERROR &&
        !isStandby
    val infiniteTransition = rememberInfiniteTransition(label = "voice_orb")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = when {
            isActive -> 1.14f
            isStandby -> 1.07f
            else -> 1.03f
        },
        animationSpec = infiniteRepeatable(tween(if (isStandby) 900 else 520), RepeatMode.Reverse),
        label = "orb_scale"
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isActive || isStandby || voiceStatus.partialTranscript.isNotBlank()) {
            Surface(
                onClick = onOpenConsole,
                shape = RoundedCornerShape(999.dp),
                color = ObsidianSurface.copy(alpha = 0.94f),
                modifier = Modifier
                    .border(
                        1.dp,
                        when {
                            isActive -> ElectricCyan
                            isStandby -> SpotlightGold.copy(alpha = 0.7f)
                            else -> ObsidianBorder
                        },
                        RoundedCornerShape(999.dp)
                    )
                    .testTag("voice_status_pill")
            ) {
                Text(
                    text = voiceStatus.partialTranscript.ifBlank { voiceStatus.statusHint },
                    style = MaterialTheme.typography.labelLarge,
                    color = when {
                        isActive -> ElectricCyan
                        isStandby -> SpotlightGold
                        else -> TextPrimary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        // Primary Voice Barge-In Orb (60dp touch target)
        Box(
            modifier = Modifier
                .size(60.dp)
                .scale(pulse)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = when {
                            isActive -> listOf(ElectricCyan, NeonMagenta)
                            isStandby -> listOf(Color(0xFF0099CC), Color(0xFF4F46E5))
                            else -> listOf(NeonMagenta, Color(0xFF8B2CF5))
                        }
                    )
                )
                .border(
                    2.dp,
                    if (isStandby) ElectricCyan.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.25f),
                    CircleShape
                )
                .clickable(onClick = onOrbClick)
                .testTag("voice_ai_orb_btn"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when (voiceStatus.state) {
                    VoiceEngineState.STANDBY_WAKE -> Icons.Default.Hearing
                    VoiceEngineState.LISTENING -> Icons.Default.GraphicEq
                    VoiceEngineState.THINKING,
                    VoiceEngineState.EXECUTING,
                    VoiceEngineState.SPEAKING -> Icons.Default.Stop
                    else -> Icons.Default.Mic
                },
                contentDescription = when {
                    isStandby -> "唤醒待命中，点击直接说话打断"
                    isActive -> "打断并重新说话"
                    else -> "按此语音控制 KTV"
                },
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
fun VoiceAiConsoleDialog(
    isOpen: Boolean,
    voiceStatus: VoiceUiStatus,
    wakeWord: String,
    messages: List<AiChatMessage>,
    diagnosticLogs: List<DiagLogEntry> = emptyList(),
    onClearLogs: () -> Unit = {},
    onDismiss: () -> Unit,
    onVoiceListenOrInterrupt: () -> Unit,
    onToggleWakeStandby: () -> Unit,
    onInterruptStop: () -> Unit,
    onSendTextCommand: (String) -> Unit
) {
    if (!isOpen) return
    var inputText by remember { mutableStateOf("") }
    var showLogsTab by remember { mutableStateOf(false) }
    val isStandby = voiceStatus.state == VoiceEngineState.STANDBY_WAKE
    val isBusy = voiceStatus.state != VoiceEngineState.IDLE &&
        voiceStatus.state != VoiceEngineState.ERROR &&
        !isStandby

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(ObsidianSurface)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
                .padding(14.dp)
                .testTag("voice_ai_console_dialog")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("NeonAuraPlay AI Agent & 日志诊断", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text(voiceStatus.statusHint, style = MaterialTheme.typography.labelSmall, color = ElectricCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "关闭", tint = TextSecondary)
                }
            }

            Spacer(Modifier.height(6.dp))

            // Mode Switch: AI Agent vs Live Runtime Logs
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = { showLogsTab = false },
                    shape = RoundedCornerShape(10.dp),
                    color = if (!showLogsTab) NeonMagentaSoft else ObsidianSurfaceElevated,
                    modifier = Modifier.weight(1f).testTag("ai_console_tab_agent")
                ) {
                    Text(
                        "AI Agent 对话",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (!showLogsTab) NeonMagenta else TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                Surface(
                    onClick = { showLogsTab = true },
                    shape = RoundedCornerShape(10.dp),
                    color = if (showLogsTab) ElectricCyan.copy(alpha = 0.2f) else ObsidianSurfaceElevated,
                    modifier = Modifier.weight(1f).testTag("ai_console_tab_logs")
                ) {
                    Text(
                        "实时日志 (${diagnosticLogs.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (showLogsTab) ElectricCyan else TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            if (showLogsTab) {
                // Live Runtime Diagnostics Log Viewer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = {
                            showLogsTab = false
                            onSendTextCommand("请查看最近的运行日志并做一次音视频体检，分析当前播放状态和异常原因，如有无声或异常请尝试修复。")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).testTag("ai_logs_analyze_btn")
                    ) {
                        Text("一键让 AI 分析日志并修复", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onClearLogs,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("ai_logs_clear_btn")
                    ) {
                        Text("清空", color = TextSecondary, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 300.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianBg)
                        .padding(8.dp)
                        .testTag("ai_runtime_logs_list"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val reversed = diagnosticLogs.asReversed()
                    if (reversed.isEmpty()) {
                        item {
                            Text("暂无运行日志", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        items(reversed, key = { it.id }) { log ->
                            val lvlColor = when (log.level) {
                                DiagLevel.ERROR -> ErrorCrimson
                                DiagLevel.WARN -> SpotlightGold
                                DiagLevel.INFO -> ElectricCyan
                            }
                            Text(
                                text = "[${log.timeText}][${log.category.label}] ${log.message}",
                                style = MaterialTheme.typography.labelSmall,
                                color = lvlColor
                            )
                        }
                    }
                }
            } else {
                // Quick Agent & Diagnostic chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    listOf(
                        "诊断当前无声/播放异常" to "请调用 diagnose_audio_video 和 read_runtime_logs 分析当前播放与声音状态，如有异常给出原因并帮我修复",
                        "查看近期报错日志" to "请查看最近的运行日志，总结当前应用状态和有没有报错",
                        "搜字幕并挂载" to "搜字幕并挂载",
                        "切歌" to "切歌"
                    ).forEach { (label, prompt) ->
                        Surface(
                            onClick = { onSendTextCommand(prompt) },
                            shape = RoundedCornerShape(999.dp),
                            color = ObsidianSurfaceElevated
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(messages, key = { "${it.id}_${it.text.hashCode()}" }) { msg ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (msg.isUser) NeonMagentaSoft else ObsidianSurfaceElevated)
                                .padding(9.dp)
                        ) {
                            Text(
                                text = if (msg.isUser) "你：${msg.text}" else "Agent：${msg.text}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            if (msg.actionLogs.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                msg.actionLogs.forEach { log ->
                                    Text("⚡ $log", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onVoiceListenOrInterrupt,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isBusy) ElectricCyan else NeonMagenta,
                            contentColor = if (isBusy) ObsidianBg else Color.White
                        ),
                        modifier = Modifier.weight(1f).testTag("ai_console_voice_btn")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (isBusy) "打断并重说" else "语音指令", fontWeight = FontWeight.Bold)
                    }
                    if (isBusy) {
                        OutlinedButton(
                            onClick = onInterruptStop,
                            modifier = Modifier.testTag("ai_console_stop_btn")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, tint = ErrorCrimson)
                            Text("停止", color = ErrorCrimson)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onToggleWakeStandby,
                            modifier = Modifier.testTag("ai_console_standby_btn")
                        ) {
                            Icon(
                                Icons.Default.Hearing,
                                contentDescription = null,
                                tint = if (isStandby) SpotlightGold else ElectricCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (isStandby) "关待命" else "喊「$wakeWord」",
                                color = if (isStandby) SpotlightGold else ElectricCyan
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("输入指令或让 Agent 查日志诊断...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("ai_console_text_input")
                    )
                    IconButton(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                onSendTextCommand(inputText)
                                inputText = ""
                            }
                        },
                        modifier = Modifier.testTag("ai_console_send_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送指令", tint = NeonMagenta)
                    }
                }
            }
        }
    }
}
