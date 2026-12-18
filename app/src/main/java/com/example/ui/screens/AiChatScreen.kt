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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.AiChatMessage
import com.example.ai.VoiceEngineState
import com.example.ai.VoiceUiStatus
import com.example.data.model.AppMode
import com.example.data.model.VideoSubMode
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.DiagLevel
import com.example.diagnostics.DiagLogEntry
import com.example.ui.theme.KtvTheme

/**
 * Modern full-page conversational AI & Diagnostics workspace (modeled after clean modern AI chat frontends).
 * Replaces the cramped floating dialog with a spacious centered thread, pill bottom composer,
 * and structured developer logs view — adapting cleanly to Daylight, Night, and imported Style Packs.
 */
@Composable
fun AiChatScreen(
    voiceStatus: VoiceUiStatus,
    wakeWord: String,
    messages: List<AiChatMessage>,
    diagnosticLogs: List<DiagLogEntry>,
    onVoiceListenOrInterrupt: () -> Unit,
    onToggleWakeStandby: () -> Unit,
    onInterruptStop: () -> Unit,
    onSendTextCommand: (String) -> Unit,
    onClearMessages: () -> Unit,
    onClearLogs: () -> Unit,
    onShowNotice: (String) -> Unit = {},
    appMode: AppMode = AppMode.VIDEO,
    videoSubMode: VideoSubMode = VideoSubMode.CINEMA,
    modifier: Modifier = Modifier
) {
    val isMusicMode = appMode == AppMode.MUSIC
    val isCinemaMode = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.CINEMA
    val tokens = KtvTheme.tokens
    var inputText by remember { mutableStateOf("") }
    var showLogsTab by remember { mutableStateOf(false) }
    var selectedLogFilter by remember { mutableStateOf("ALL") }

    val isStandby = voiceStatus.state == VoiceEngineState.STANDBY_WAKE
    val isBusy = voiceStatus.state != VoiceEngineState.IDLE &&
        voiceStatus.state != VoiceEngineState.ERROR &&
        !isStandby

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && !showLogsTab) {
            listState.animateScrollToItem((messages.size - 1).coerceAtLeast(0))
        }
    }

    val clipboard = LocalClipboardManager.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
            .testTag("ai_chat_screen")
    ) {
        // Minimal modern workspace top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(tokens.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(tokens.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isMusicMode -> "音乐 AI 助手"
                            isCinemaMode -> "影音 AI 助手"
                            else -> "K歌 AI 助手与诊断"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isBusy -> tokens.accent
                                        isStandby -> tokens.tertiary
                                        else -> tokens.success
                                    }
                                )
                        )
                        Text(
                            text = voiceStatus.partialTranscript.ifBlank { voiceStatus.statusHint },
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Clean neutral segmented switcher (对话 | 实时日志)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(tokens.surfaceElevated)
                        .border(tokens.borderWidth, tokens.border, RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    AiWorkspaceSegment(
                        label = "对话",
                        selected = !showLogsTab,
                        onClick = { showLogsTab = false },
                        modifier = Modifier.testTag("ai_console_tab_agent")
                    )
                    AiWorkspaceSegment(
                        label = "日志 (${diagnosticLogs.size})",
                        selected = showLogsTab,
                        onClick = { showLogsTab = true },
                        modifier = Modifier.testTag("ai_console_tab_logs")
                    )
                }

                IconButton(
                    onClick = {
                        if (showLogsTab) onClearLogs() else onClearMessages()
                    },
                    modifier = Modifier.testTag(if (showLogsTab) "ai_logs_clear_btn" else "ai_chat_clear_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = if (showLogsTab) "清空日志" else "清空对话",
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = tokens.border, thickness = 0.5.dp)

        if (showLogsTab) {
            // Structured full-page runtime logs view
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 880.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState())
                        ) {
                            listOf(
                                "ALL" to "全部",
                                "ERROR" to "报错/告警",
                                DiagCategory.AUDIO.name to "音频",
                                DiagCategory.PLAYER.name to "播放器",
                                DiagCategory.AI.name to "AI",
                                DiagCategory.NETWORK.name to "网络"
                            ).forEach { (key, label) ->
                                val selected = selectedLogFilter == key
                                Surface(
                                    onClick = { selectedLogFilter = key },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) tokens.accentSoft else tokens.surfaceElevated,
                                    modifier = Modifier.border(
                                        tokens.borderWidth,
                                        if (selected) Color.Transparent else tokens.border,
                                        RoundedCornerShape(999.dp)
                                    )
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) tokens.accent else tokens.textSecondary,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        IconButton(
                            onClick = {
                                val text = diagnosticLogs.takeLast(80).joinToString("\n") {
                                    "[${it.timeText}][${it.level}][${it.category.label}] ${it.message}"
                                }
                                clipboard.setText(AnnotatedString(text.ifBlank { "暂无运行日志" }))
                                onShowNotice("已复制最近运行日志")
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "复制日志", tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                        }

                        Button(
                            onClick = {
                                showLogsTab = false
                                onSendTextCommand("请查看最近的运行日志并做一次音视频体检，分析当前播放状态和异常原因，如有无声或异常请尝试修复。")
                            },
                            shape = RoundedCornerShape(tokens.buttonCorner),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.onAccent
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("ai_logs_analyze_btn")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("AI 诊断日志", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    val filteredLogs = remember(diagnosticLogs, selectedLogFilter) {
                        diagnosticLogs.asReversed().filter { entry ->
                            when (selectedLogFilter) {
                                "ALL" -> true
                                "ERROR" -> entry.level == DiagLevel.ERROR || entry.level == DiagLevel.WARN
                                else -> entry.category.name == selectedLogFilter
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(tokens.cardCorner))
                            .background(tokens.surface)
                            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
                            .padding(12.dp)
                            .testTag("ai_runtime_logs_list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (filteredLogs.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "当前筛选下暂无运行日志",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.textMuted
                                    )
                                }
                            }
                        } else {
                            items(filteredLogs, key = { it.id }) { log ->
                                val badgeColor = when (log.level) {
                                    DiagLevel.ERROR -> tokens.error
                                    DiagLevel.WARN -> tokens.tertiary
                                    DiagLevel.INFO -> tokens.secondary
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(tokens.surfaceElevated.copy(alpha = 0.55f))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = log.timeText,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = tokens.textMuted
                                    )
                                    Text(
                                        text = log.category.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeColor,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(badgeColor.copy(alpha = 0.12f))
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                    Text(
                                        text = log.message,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            lineHeight = 18.sp
                                        ),
                                        color = tokens.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Modern ChatGPT / Gemini / AI Studio style conversational canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 780.dp)
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = 18.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Welcome Hero & Starter Grid when thread only has the default greeting
                    if (messages.size <= 1) {
                        item(key = "welcome_hero") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp, bottom = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(tokens.accentSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = tokens.accent,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = "有什么可以帮你？",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = tokens.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = when {
                                        isMusicMode -> "可语音或文字搜索音乐与有声书、控制播放，或排查音频解码与连接日志"
                                        isCinemaMode -> "可语音或文字切换观影/K歌、切三源片库、调倍速音轨字幕，或诊断播放日志"
                                        else -> "可直接对话点歌、控制 K 歌舞台播放，或调用工具检查日志与音频解码状态"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textSecondary
                                )
                                Spacer(Modifier.height(18.dp))

                                val starters = when {
                                    isMusicMode -> listOf(
                                        StarterPrompt(
                                            icon = Icons.Default.Palette,
                                            title = "AI 设计并导入主题样式",
                                            subtitle = "分析当前配色并生成导入新样式包",
                                            prompt = "请先用 manage_style_packs(action=inspect) 查看当前样式包，帮我设计一款柔和护眼、层级清晰的高级主题样式包，并直接调用 manage_style_packs(action=create_or_import) 导入应用"
                                        ),
                                        StarterPrompt(
                                            icon = Icons.Default.BugReport,
                                            title = "排查无声或播放异常",
                                            subtitle = "自动体检解码器并分析日志",
                                            prompt = "请调用 diagnose_audio_video 和 read_runtime_logs 分析当前播放与声音状态，如有异常给出原因并帮我修复"
                                        ),
                                        StarterPrompt(
                                            icon = Icons.Default.Terminal,
                                            title = "总结近期运行日志",
                                            subtitle = "查看网络、解码与连接状态",
                                            prompt = "请查看最近的运行日志，总结当前应用状态和有没有报错"
                                        ),
                                        StarterPrompt(
                                            icon = Icons.Default.AutoAwesome,
                                            title = "播放下一首音乐",
                                            subtitle = "控制当前播放队列切歌",
                                            prompt = "帮我切换下一首歌曲"
                                        )
                                    )

                                    isCinemaMode -> listOf(
                                        StarterPrompt(
                                            icon = Icons.Default.Palette,
                                            title = "AI 定制观影主题样式",
                                            subtitle = "生成并导入低眩光沉浸影院样式包",
                                            prompt = "请先用 manage_style_packs(action=inspect) 查看当前样式包，帮我设计一款适合观影的低眩光高级深海影院主题样式包，并直接导入应用"
                                        ),
                                        StarterPrompt(
                                            icon = Icons.Default.AutoAwesome,
                                            title = "调整为 1.5x 倍速观影",
                                            subtitle = "实时变速并记住续播进度",
                                            prompt = "帮我把当前视频调到 1.5 倍速播放"
                                        ),
                                        StarterPrompt(
                                            icon = Icons.Default.MusicNote,
                                            title = "一键切到 K 歌模式",
                                            subtitle = "不断流切换原伴唱与排麦",
                                            prompt = "帮我切换到 K 歌子模式"
                                        ),
                                        StarterPrompt(
                                            icon = Icons.Default.BugReport,
                                            title = "排查视频解码或无声",
                                            subtitle = "体检音视频轨与运行日志",
                                            prompt = "请调用 diagnose_audio_video 和 read_runtime_logs 分析当前视频播放状态"
                                        )
                                    )

                                    else -> listOf(
                                        StarterPrompt(
                                            icon = Icons.Default.Palette,
                                            title = "AI 优化当前主题样式",
                                            subtitle = "读取色值并微调配色与圆角导入",
                                            prompt = "请先用 manage_style_packs(action=inspect) 查看当前样式包，帮我优化当前的配色对比度与圆角质感，并调用 manage_style_packs(action=tweak_current) 直接应用"
                                        ),
                                        StarterPrompt(
                                            icon = Icons.Default.BugReport,
                                            title = "排查无声或播放异常",
                                            subtitle = "自动体检解码器并分析日志",
                                            prompt = "请调用 diagnose_audio_video 和 read_runtime_logs 分析当前播放与声音状态，如有异常给出原因并帮我修复"
                                        ),
                                        StarterPrompt(
                                            icon = Icons.Default.Subtitles,
                                            title = "搜索并挂载歌词字幕",
                                            subtitle = "为当前歌曲匹配 LRC / ASS",
                                            prompt = "搜字幕并挂载"
                                        ),
                                        StarterPrompt(
                                            icon = Icons.Default.MusicNote,
                                            title = "切歌或切换原伴唱",
                                            subtitle = "零暂停无缝切换音轨与伴奏",
                                            prompt = "帮我切换伴奏"
                                        )
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    starters.chunked(2).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowItems.forEach { starter ->
                                                StarterPromptCard(
                                                    starter = starter,
                                                    onClick = { onSendTextCommand(starter.prompt) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Conversation thread items
                    items(messages, key = { "${it.id}_${it.text.hashCode()}" }) { msg ->
                        if (msg.isUser) {
                            // Clean right-aligned modern user message pill
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(
                                        topStart = 20.dp,
                                        topEnd = 20.dp,
                                        bottomStart = 20.dp,
                                        bottomEnd = 6.dp
                                    ),
                                    color = tokens.chatUserBubble,
                                    modifier = Modifier.widthIn(max = 560.dp)
                                ) {
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 22.sp),
                                        color = tokens.chatUserText,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
                                    )
                                }
                            }
                        } else {
                            // Editorial full-width modern assistant message (ChatGPT / Gemini style)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(tokens.surfaceElevated)
                                        .border(tokens.borderWidth, tokens.border, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = tokens.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                                        color = tokens.textPrimary
                                    )
                                    if (msg.actionLogs.isNotEmpty()) {
                                        Spacer(Modifier.height(8.dp))
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(tokens.surface)
                                                .border(tokens.borderWidth, tokens.border, RoundedCornerShape(12.dp))
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            msg.actionLogs.forEach { log ->
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Terminal,
                                                        contentDescription = null,
                                                        tint = tokens.secondary,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Text(
                                                        text = log,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = tokens.textSecondary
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
            }

            // Modern floating pill composer anchored cleanly at bottom
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.background)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 780.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Active voice/agent live status bar (only visible when active)
                    if (isBusy) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(tokens.surface)
                                .border(tokens.borderWidth, tokens.border, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = voiceStatus.partialTranscript.ifBlank { voiceStatus.statusHint },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                onClick = onInterruptStop,
                                shape = RoundedCornerShape(999.dp),
                                color = tokens.surfaceElevated,
                                modifier = Modifier.testTag("ai_console_stop_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.Stop, contentDescription = "停止", tint = tokens.error, modifier = Modifier.size(15.dp))
                                    Text("停止", style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
                                }
                            }
                        }
                    }

                    // Main modern pill composer
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(tokens.inputCorner))
                            .background(tokens.chatComposerBg)
                            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.inputCorner))
                            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 8.dp)
                    ) {
                        val submitAction = {
                            if (inputText.isNotBlank()) {
                                onSendTextCommand(inputText.trim())
                                inputText = ""
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp, bottom = 6.dp)
                        ) {
                            if (inputText.isEmpty()) {
                                Text(
                                    text = when {
                                        isMusicMode -> "发消息给音乐助手，或让它控播、查日志、诊断解码..."
                                        isCinemaMode -> "发消息给影音助手，或让它调倍速、切K歌、查音轨与日志..."
                                        else -> "发消息给 NeonAuraPlay 助手，或让它排查日志、搜歌、切伴奏..."
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = tokens.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = tokens.textPrimary),
                                cursorBrush = SolidColor(tokens.accent),
                                maxLines = 4,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { submitAction() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_console_text_input")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Wake standby subtle pill
                            Surface(
                                onClick = onToggleWakeStandby,
                                shape = RoundedCornerShape(999.dp),
                                color = if (isStandby) tokens.tertiarySoft else tokens.surfaceElevated,
                                modifier = Modifier.testTag("ai_console_standby_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Hearing,
                                        contentDescription = null,
                                        tint = if (isStandby) tokens.tertiary else tokens.textSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (isStandby) "待命中「$wakeWord」" else "唤醒「$wakeWord」",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isStandby) tokens.tertiary else tokens.textSecondary,
                                        fontWeight = if (isStandby) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                // Voice input / barge-in icon button (48dp touch target)
                                IconButton(
                                    onClick = onVoiceListenOrInterrupt,
                                    modifier = Modifier.testTag("ai_console_voice_btn")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(if (isBusy) tokens.accentSoft else tokens.surfaceElevated),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isBusy) Icons.Default.GraphicEq else Icons.Default.Mic,
                                            contentDescription = if (isBusy) "打断并重说" else "语音输入",
                                            tint = if (isBusy) tokens.accent else tokens.textSecondary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }

                                // Modern circular Send button (48dp touch target)
                                val canSend = inputText.isNotBlank()
                                IconButton(
                                    onClick = submitAction,
                                    enabled = canSend,
                                    modifier = Modifier.testTag("ai_console_send_btn")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(if (canSend) tokens.accent else tokens.surfaceElevated),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "发送",
                                            tint = if (canSend) tokens.onAccent else tokens.textMuted,
                                            modifier = Modifier.size(17.dp)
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
}

private data class StarterPrompt(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val prompt: String
)

@Composable
private fun StarterPromptCard(
    starter: StarterPrompt,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(tokens.cardCorner))
            .background(tokens.surface)
            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = starter.icon,
            contentDescription = null,
            tint = tokens.textSecondary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = starter.title,
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textPrimary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = starter.subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AiWorkspaceSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) tokens.surface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) tokens.textPrimary else tokens.textSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}
