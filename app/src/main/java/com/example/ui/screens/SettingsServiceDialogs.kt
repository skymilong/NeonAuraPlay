package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.AiNodeType
import com.example.ai.aiControllable
import com.example.data.local.MediaServerEntity
import com.example.data.model.AiConfig
import com.example.data.model.AiProtocol
import com.example.data.model.JellyfinConfig
import com.example.data.model.ProtocolMode
import com.example.data.network.ServerConnectionResult
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
internal fun OpenListServerDialog(
    initialServer: MediaServerEntity?,
    serverTestResult: ServerConnectionResult?,
    onDismiss: () -> Unit,
    onTestServer: (MediaServerEntity) -> Unit,
    onSaveServer: (MediaServerEntity) -> Unit
) {
    val isEditing = initialServer != null
    var srvName by remember(initialServer) { mutableStateOf(initialServer?.name ?: "家庭 OpenList 曲库") }
    var srvUrl by remember(initialServer) { mutableStateOf(initialServer?.baseUrl ?: "http://192.168.1.100:5244") }
    var srvDavPath by remember(initialServer) { mutableStateOf(initialServer?.webDavPath ?: "/dav") }
    var srvRoot by remember(initialServer) { mutableStateOf(initialServer?.rootFolder ?: "/") }
    var srvUser by remember(initialServer) { mutableStateOf(initialServer?.username ?: "") }
    var srvPass by remember(initialServer) { mutableStateOf(initialServer?.password ?: "") }
    var srvToken by remember(initialServer) { mutableStateOf(initialServer?.token ?: "") }
    var srvMode by remember(initialServer) {
        mutableStateOf(
            runCatching { ProtocolMode.valueOf(initialServer?.protocolMode ?: ProtocolMode.OPENLIST_AUTO.name) }
                .getOrDefault(ProtocolMode.OPENLIST_AUTO)
        )
    }

    val draftServer = MediaServerEntity(
        id = initialServer?.id ?: 0L,
        name = srvName.ifBlank { "OpenList 曲库" },
        baseUrl = srvUrl.trim(),
        webDavPath = srvDavPath.trim().ifEmpty { "/dav" },
        rootFolder = srvRoot.trim().ifEmpty { "/" },
        username = srvUser.trim(),
        password = srvPass,
        token = srvToken.trim(),
        protocolMode = srvMode.name,
        isActive = initialServer?.isActive ?: true
    )

    ServiceConfigDialogShell(
        title = if (isEditing) "编辑 OpenList / WebDAV 媒体源" else "添加 OpenList / WebDAV 媒体源",
        icon = Icons.Default.Cloud,
        accent = ElectricCyan,
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onTestServer(draftServer) },
                    modifier = Modifier
                        .testTag("settings_server_test_btn")
                        .aiControllable("settings_server_test", "测试 OpenList 连接", AiNodeType.BUTTON, "SETTINGS", onClick = { onTestServer(draftServer) })
                ) { Text("测试连接") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("取消") }
                Button(
                    onClick = {
                        onSaveServer(draftServer)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianSurface),
                    modifier = Modifier
                        .testTag("settings_server_save_btn")
                        .aiControllable("settings_server_save", "保存并启用 OpenList", AiNodeType.BUTTON, "SETTINGS", onClick = {
                            onSaveServer(draftServer)
                            onDismiss()
                        })
                ) {
                    Text(if (isEditing) "保存修改" else "保存并启用", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = srvMode == ProtocolMode.OPENLIST_AUTO,
                onClick = { srvMode = ProtocolMode.OPENLIST_AUTO },
                label = { Text("OpenList + WebDAV") },
                modifier = Modifier.testTag("settings_mode_openlist")
            )
            FilterChip(
                selected = srvMode == ProtocolMode.WEBDAV_ONLY,
                onClick = { srvMode = ProtocolMode.WEBDAV_ONLY },
                label = { Text("纯 WebDAV 协议") },
                modifier = Modifier.testTag("settings_mode_webdav")
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = srvName,
            onValueChange = { srvName = it },
            label = { Text("曲库名称") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_server_name_input")
                .aiControllable("settings_server_name", "OpenList 名称输入框", AiNodeType.TEXT_INPUT, "SETTINGS", srvName, onInput = { srvName = it })
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = srvUrl,
            onValueChange = { srvUrl = it },
            label = { Text("服务地址 (如 http://192.168.1.10:5244)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_server_url_input")
                .aiControllable("settings_server_url", "OpenList 服务地址输入框", AiNodeType.TEXT_INPUT, "SETTINGS", srvUrl, onInput = { srvUrl = it })
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = srvDavPath,
                onValueChange = { srvDavPath = it },
                label = { Text("WebDAV 路径") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = srvRoot,
                onValueChange = { srvRoot = it },
                label = { Text("MV 根目录") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = srvUser,
                onValueChange = { srvUser = it },
                label = { Text("用户名") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_server_user_input")
                    .aiControllable("settings_server_user", "OpenList 用户名输入框", AiNodeType.TEXT_INPUT, "SETTINGS", srvUser, onInput = { srvUser = it })
            )
            OutlinedTextField(
                value = srvPass,
                onValueChange = { srvPass = it },
                label = { Text("密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = srvToken,
            onValueChange = { srvToken = it },
            label = { Text("OpenList Token（可选，填了可免登录）") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        if (serverTestResult != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = serverTestResult.message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (serverTestResult.success) EmeraldReady else ErrorCrimson,
                modifier = Modifier.testTag("settings_server_test_result")
            )
        }
    }
}

@Composable
internal fun JellyfinConfigDialog(
    initialConfig: JellyfinConfig,
    jellyfinTestStatus: String?,
    isTestingJellyfin: Boolean,
    onDismiss: () -> Unit,
    onTestAndSaveJellyfin: (JellyfinConfig) -> Unit
) {
    var jfUrl by remember(initialConfig) { mutableStateOf(initialConfig.serverUrl.ifBlank { "http://192.168.1.100:8096" }) }
    var jfUser by remember(initialConfig) { mutableStateOf(initialConfig.username) }
    var jfPass by remember(initialConfig) { mutableStateOf(initialConfig.password) }
    var jfApiKey by remember(initialConfig) { mutableStateOf(initialConfig.apiKey) }
    var submittedFromDialog by remember { mutableStateOf(false) }

    LaunchedEffect(isTestingJellyfin, jellyfinTestStatus, submittedFromDialog) {
        if (submittedFromDialog && !isTestingJellyfin && jellyfinTestStatus?.startsWith("已连接") == true) {
            submittedFromDialog = false
            onDismiss()
        }
    }

    val cleanUrl = jfUrl.trim()
    val cleanUser = jfUser.trim()
    val cleanKey = jfApiKey.trim()
    val sameIdentity = cleanUrl == initialConfig.serverUrl &&
        cleanUser == initialConfig.username &&
        cleanKey.isNotBlank() &&
        cleanKey == initialConfig.apiKey
    val draftJf = initialConfig.copy(
        serverUrl = cleanUrl,
        username = cleanUser,
        password = jfPass,
        apiKey = cleanKey,
        userId = if (sameIdentity) initialConfig.userId else ""
    )

    ServiceConfigDialogShell(
        title = if (initialConfig.isConfigured) "编辑 Jellyfin 服务" else "添加 Jellyfin 媒体服务",
        icon = Icons.Default.Album,
        accent = NeonMagenta,
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss, enabled = !isTestingJellyfin) { Text("取消") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        submittedFromDialog = true
                        onTestAndSaveJellyfin(draftJf)
                    },
                    enabled = !isTestingJellyfin,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMagenta),
                    modifier = Modifier.testTag("settings_jellyfin_save_btn")
                ) {
                    Text(
                        text = if (isTestingJellyfin) "正在连接..." else "连接并保存",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) {
        Text(
            text = "支持多媒体库切换（音乐库、有声书库）、每日推荐、歌单、我喜欢同步与断点续播。支持账号密码或直接填 API Key。",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = jfUrl,
            onValueChange = { jfUrl = it },
            label = { Text("Jellyfin 服务地址 (如 http://192.168.1.100:8096)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_jellyfin_url_input")
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = jfUser,
                onValueChange = { jfUser = it },
                label = { Text("用户名") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_jellyfin_user_input")
            )
            OutlinedTextField(
                value = jfPass,
                onValueChange = { jfPass = it },
                label = { Text("密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = jfApiKey,
            onValueChange = { jfApiKey = it },
            label = { Text("API Key / AccessToken（可选，填了可免密连接）") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_jellyfin_key_input")
        )
        if (!jellyfinTestStatus.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = jellyfinTestStatus,
                style = MaterialTheme.typography.bodyMedium,
                color = if (jellyfinTestStatus.startsWith("已连接")) EmeraldReady else ErrorCrimson
            )
        }
    }
}

@Composable
internal fun AiConfigDialog(
    initialConfig: AiConfig,
    isMusicMode: Boolean,
    aiTestStatus: String?,
    onDismiss: () -> Unit,
    onTestAiConfig: (AiConfig) -> Unit,
    onSaveAiConfig: (AiConfig) -> Unit
) {
    var aiProtocol by remember(initialConfig) { mutableStateOf(initialConfig.protocol) }
    var aiBaseUrl by remember(initialConfig) { mutableStateOf(initialConfig.baseUrl) }
    var aiApiKey by remember(initialConfig) { mutableStateOf(initialConfig.apiKey) }
    var aiModel by remember(initialConfig) { mutableStateOf(initialConfig.model) }
    var aiTts by remember(initialConfig) { mutableStateOf(initialConfig.ttsEnabled) }
    var aiBargeIn by remember(initialConfig) { mutableStateOf(initialConfig.continuousBargeIn) }
    var aiWakeWord by remember(initialConfig) { mutableStateOf(initialConfig.wakeWord) }
    var aiWakeGuard by remember(initialConfig) { mutableStateOf(initialConfig.wakeWordGuardEnabled) }
    var aiLocalFastPath by remember(initialConfig) { mutableStateOf(initialConfig.localFastPathEnabled) }

    val draftAi = initialConfig.copy(
        protocol = aiProtocol,
        baseUrl = aiBaseUrl.trim(),
        apiKey = aiApiKey.trim(),
        model = aiModel.trim(),
        ttsEnabled = aiTts,
        continuousBargeIn = aiBargeIn,
        wakeWord = aiWakeWord.trim().ifEmpty { "星幕" },
        wakeWordGuardEnabled = aiWakeGuard,
        localFastPathEnabled = aiLocalFastPath
    )

    ServiceConfigDialogShell(
        title = "编辑自定义 AI 语音服务",
        icon = Icons.Default.SmartToy,
        accent = NeonMagenta,
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onTestAiConfig(draftAi) },
                    modifier = Modifier.testTag("settings_ai_test_btn")
                ) { Text("测试连通") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("取消") }
                Button(
                    onClick = {
                        onSaveAiConfig(draftAi)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMagenta),
                    modifier = Modifier
                        .testTag("settings_ai_save_btn")
                        .aiControllable("settings_ai_save", "保存 AI 配置", AiNodeType.BUTTON, "SETTINGS", onClick = {
                            onSaveAiConfig(draftAi)
                            onDismiss()
                        })
                ) { Text("保存配置", fontWeight = FontWeight.Bold) }
            }
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = aiProtocol == AiProtocol.OPENAI_COMPATIBLE,
                onClick = {
                    aiProtocol = AiProtocol.OPENAI_COMPATIBLE
                    if (aiBaseUrl.contains("generativelanguage.googleapis.com")) {
                        aiBaseUrl = "https://api.openai.com/v1"
                        aiModel = "gpt-4o-mini"
                    }
                },
                label = { Text("OpenAI 兼容") },
                modifier = Modifier.testTag("settings_ai_proto_openai")
            )
            FilterChip(
                selected = aiProtocol == AiProtocol.GEMINI_NATIVE,
                onClick = {
                    aiProtocol = AiProtocol.GEMINI_NATIVE
                    if (!aiBaseUrl.contains("googleapis")) {
                        aiBaseUrl = "https://generativelanguage.googleapis.com/v1beta"
                        aiModel = "gemini-2.5-flash"
                    }
                },
                label = { Text("原生 Gemini") },
                modifier = Modifier.testTag("settings_ai_proto_gemini")
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    aiProtocol = AiProtocol.OPENAI_COMPATIBLE
                    aiBaseUrl = "https://api.deepseek.com/v1"
                    aiModel = "deepseek-chat"
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) { Text("DeepSeek", style = MaterialTheme.typography.labelSmall) }
            OutlinedButton(
                onClick = {
                    aiProtocol = AiProtocol.OPENAI_COMPATIBLE
                    aiBaseUrl = "http://192.168.1.100:11434/v1"
                    aiModel = "qwen2.5:7b"
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) { Text("局域网 Ollama", style = MaterialTheme.typography.labelSmall) }
            OutlinedButton(
                onClick = {
                    aiProtocol = AiProtocol.GEMINI_NATIVE
                    aiBaseUrl = "https://generativelanguage.googleapis.com/v1beta"
                    aiModel = "gemini-2.5-flash"
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) { Text("Gemini 2.5", style = MaterialTheme.typography.labelSmall) }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = aiBaseUrl,
            onValueChange = { aiBaseUrl = it },
            label = { Text("AI API 端点 Base URL") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_ai_url_input")
                .aiControllable("settings_ai_url", "AI 端点地址输入框", AiNodeType.TEXT_INPUT, "SETTINGS", aiBaseUrl, onInput = { aiBaseUrl = it })
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = aiModel,
            onValueChange = { aiModel = it },
            label = { Text("模型名称 (如 gpt-4o-mini / deepseek-chat / gemini-2.5-flash)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_ai_model_input")
                .aiControllable("settings_ai_model", "AI 模型名输入框", AiNodeType.TEXT_INPUT, "SETTINGS", aiModel, onInput = { aiModel = it })
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = aiApiKey,
            onValueChange = { aiApiKey = it },
            label = { Text("API Key（仅存本机私有存储，Ollama 可留空）") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_ai_key_input")
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = aiWakeWord,
            onValueChange = { aiWakeWord = it.take(12) },
            label = { Text("本机语音打断唤醒词（默认：星幕）") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_ai_wake_word_input")
                .aiControllable("settings_ai_wake_word", "AI 唤醒词输入框", AiNodeType.TEXT_INPUT, "SETTINGS", aiWakeWord, onInput = { aiWakeWord = it.take(12) })
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("AI 语音播报回复（支持随时打断）", color = TextPrimary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = aiTts, onCheckedChange = { aiTts = it })
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isMusicMode) "毫秒级本地快通道（切歌/暂停/继续直达）" else "毫秒级本地快通道（切歌/暂停/伴奏直达）",
                color = TextPrimary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = aiLocalFastPath,
                onCheckedChange = { aiLocalFastPath = it },
                modifier = Modifier.testTag("settings_ai_fast_path_toggle")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("播放期唤醒词防误触（过滤歌曲人声）", color = TextPrimary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(
                checked = aiWakeGuard,
                onCheckedChange = { aiWakeGuard = it },
                modifier = Modifier.testTag("settings_ai_wake_guard_toggle")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("连续唤醒待命（说完自动回到待命）", color = TextPrimary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = aiBargeIn, onCheckedChange = { aiBargeIn = it })
        }
        if (!aiTestStatus.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(aiTestStatus, style = MaterialTheme.typography.bodyMedium, color = ElectricCyan)
        }
    }
}

@Composable
private fun ServiceConfigDialogShell(
    title: String,
    icon: ImageVector,
    accent: Color,
    onDismiss: () -> Unit,
    footer: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val tokens = KtvTheme.tokens
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = tokens.surface,
            border = BorderStroke(1.dp, tokens.border),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .heightIn(max = 680.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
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
                HorizontalDivider(color = ObsidianBorder)
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    content()
                }
                HorizontalDivider(color = ObsidianBorder)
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
