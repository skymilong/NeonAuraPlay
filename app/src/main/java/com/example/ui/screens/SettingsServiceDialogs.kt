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
import androidx.compose.material3.CircularProgressIndicator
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
import com.example.data.model.ServiceTestState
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
import java.net.URI

private fun extractHostSignature(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return ""
    val normalized = if ("://" in trimmed) trimmed else "https://$trimmed"
    return runCatching {
        val uri = URI(normalized)
        val host = uri.host?.lowercase().orEmpty()
        if (host.isNotEmpty()) {
            if (uri.port > 0) "$host:${uri.port}" else host
        } else {
            trimmed.lowercase().substringBefore('/')
        }
    }.getOrDefault(trimmed.lowercase())
}

@Composable
private fun serviceStatusColor(state: ServiceTestState): Color = when (state) {
    ServiceTestState.SUCCESS -> EmeraldReady
    ServiceTestState.TESTING -> ElectricCyan
    ServiceTestState.ERROR -> ErrorCrimson
    ServiceTestState.IDLE -> TextSecondary
}

@Composable
internal fun OpenListServerDialog(
    initialServer: MediaServerEntity?,
    serverTestResult: ServerConnectionResult?,
    serverTestState: ServiceTestState = ServiceTestState.IDLE,
    onDismiss: () -> Unit,
    onTestServer: (MediaServerEntity) -> Unit,
    onSaveServer: (MediaServerEntity) -> Unit,
    onTestAndSaveServer: ((MediaServerEntity) -> Unit)? = null,
    onClearServerTest: () -> Unit = {}
) {
    val isEditing = initialServer != null
    val isTesting = serverTestState == ServiceTestState.TESTING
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
    var tokenClearedNotice by remember(initialServer) { mutableStateOf(false) }
    var submittedFromDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialServer) {
        onClearServerTest()
    }

    LaunchedEffect(serverTestState, submittedFromDialog) {
        if (submittedFromDialog && serverTestState == ServiceTestState.SUCCESS) {
            submittedFromDialog = false
            onDismiss()
        } else if (submittedFromDialog && serverTestState == ServiceTestState.ERROR) {
            submittedFromDialog = false
        }
    }

    fun invalidateTokenOnCredentialEdit() {
        if (srvToken.isNotBlank()) {
            srvToken = ""
            tokenClearedNotice = true
        }
        onClearServerTest()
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

    val effectiveTestState = if (serverTestState != ServiceTestState.IDLE) {
        serverTestState
    } else {
        ServiceTestState.classifyMessage(serverTestResult?.message, serverTestResult?.success)
    }

    ServiceConfigDialogShell(
        title = if (isEditing) "编辑 OpenList / WebDAV 媒体源" else "添加 OpenList / WebDAV 媒体源",
        icon = Icons.Default.Cloud,
        accent = ElectricCyan,
        onDismiss = { if (!isTesting) onDismiss() },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onTestServer(draftServer) },
                    enabled = !isTesting,
                    modifier = Modifier
                        .testTag("settings_server_test_btn")
                        .aiControllable("settings_server_test", "测试 OpenList 连接", AiNodeType.BUTTON, "SETTINGS", onClick = { onTestServer(draftServer) })
                ) {
                    if (isTesting && !submittedFromDialog) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text("测试")
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = {
                        onSaveServer(draftServer)
                        onDismiss()
                    },
                    enabled = !isTesting
                ) { Text("仅保存") }
                Button(
                    onClick = {
                        if (onTestAndSaveServer != null) {
                            submittedFromDialog = true
                            onTestAndSaveServer(draftServer)
                        } else {
                            onSaveServer(draftServer)
                            onDismiss()
                        }
                    },
                    enabled = !isTesting,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianSurface),
                    modifier = Modifier
                        .testTag("settings_server_save_btn")
                        .aiControllable("settings_server_save", "连接并保存 OpenList", AiNodeType.BUTTON, "SETTINGS", onClick = {
                            onSaveServer(draftServer)
                            onDismiss()
                        })
                ) {
                    if (isTesting && submittedFromDialog) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = ObsidianSurface
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("正在连接...", fontWeight = FontWeight.Bold)
                    } else {
                        Text(if (onTestAndSaveServer != null) "连接并保存" else if (isEditing) "保存修改" else "保存并启用", fontWeight = FontWeight.Bold)
                    }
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
            onValueChange = { next ->
                if (next != srvUrl) {
                    srvUrl = next
                    invalidateTokenOnCredentialEdit()
                }
            },
            label = { Text("服务地址 (如 http://192.168.1.10:5244)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_server_url_input")
                .aiControllable("settings_server_url", "OpenList 服务地址输入框", AiNodeType.TEXT_INPUT, "SETTINGS", srvUrl, onInput = {
                    if (it != srvUrl) {
                        srvUrl = it
                        invalidateTokenOnCredentialEdit()
                    }
                })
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
                onValueChange = { next ->
                    if (next != srvUser) {
                        srvUser = next
                        invalidateTokenOnCredentialEdit()
                    }
                },
                label = { Text("用户名") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_server_user_input")
                    .aiControllable("settings_server_user", "OpenList 用户名输入框", AiNodeType.TEXT_INPUT, "SETTINGS", srvUser, onInput = {
                        if (it != srvUser) {
                            srvUser = it
                            invalidateTokenOnCredentialEdit()
                        }
                    })
            )
            OutlinedTextField(
                value = srvPass,
                onValueChange = { next ->
                    if (next != srvPass) {
                        srvPass = next
                        invalidateTokenOnCredentialEdit()
                    }
                },
                label = { Text("密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = srvToken,
            onValueChange = {
                srvToken = it
                tokenClearedNotice = false
            },
            label = { Text("OpenList Token（可选，填了可免登录）") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            trailingIcon = if (srvToken.isNotBlank()) {
                {
                    IconButton(
                        onClick = {
                            srvToken = ""
                            tokenClearedNotice = false
                        },
                        modifier = Modifier.testTag("settings_server_token_clear_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "清空 Token", tint = TextSecondary)
                    }
                }
            } else null,
            supportingText = if (tokenClearedNotice) {
                { Text("检测到服务地址或账号变更，已自动清空旧 Token", color = ElectricCyan) }
            } else null,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_server_token_input")
        )
        if (serverTestResult != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = serverTestResult.message,
                style = MaterialTheme.typography.bodyMedium,
                color = serviceStatusColor(effectiveTestState),
                modifier = Modifier.testTag("settings_server_test_result")
            )
        }
    }
}

@Composable
internal fun JellyfinConfigDialog(
    initialConfig: JellyfinConfig,
    jellyfinTestStatus: String?,
    jellyfinTestState: ServiceTestState = ServiceTestState.IDLE,
    isTestingJellyfin: Boolean,
    onDismiss: () -> Unit,
    onTestAndSaveJellyfin: (JellyfinConfig) -> Unit,
    onClearJellyfinTest: () -> Unit = {}
) {
    var jfUrl by remember(initialConfig) { mutableStateOf(initialConfig.serverUrl.ifBlank { "http://192.168.1.100:8096" }) }
    var jfUser by remember(initialConfig) { mutableStateOf(initialConfig.username) }
    var jfPass by remember(initialConfig) { mutableStateOf(initialConfig.password) }
    var jfApiKey by remember(initialConfig) { mutableStateOf(initialConfig.apiKey) }
    var tokenClearedNotice by remember(initialConfig) { mutableStateOf(false) }
    var submittedFromDialog by remember { mutableStateOf(false) }

    val effectiveTestState = remember(isTestingJellyfin, jellyfinTestState, jellyfinTestStatus) {
        when {
            isTestingJellyfin -> ServiceTestState.TESTING
            jellyfinTestState != ServiceTestState.IDLE -> jellyfinTestState
            else -> ServiceTestState.classifyMessage(jellyfinTestStatus)
        }
    }

    LaunchedEffect(isTestingJellyfin, effectiveTestState, submittedFromDialog) {
        if (submittedFromDialog && !isTestingJellyfin && effectiveTestState == ServiceTestState.SUCCESS) {
            submittedFromDialog = false
            onDismiss()
        } else if (submittedFromDialog && !isTestingJellyfin && effectiveTestState == ServiceTestState.ERROR) {
            submittedFromDialog = false
        }
    }

    fun invalidateTokenOnCredentialEdit() {
        if (jfApiKey.isNotBlank()) {
            jfApiKey = ""
            tokenClearedNotice = true
        }
        onClearJellyfinTest()
    }

    val cleanUrl = jfUrl.trim().trimEnd('/')
    val cleanUser = jfUser.trim()
    val cleanKey = jfApiKey.trim()
    val sameIdentity = cleanUrl == initialConfig.serverUrl.trim().trimEnd('/') &&
        cleanUser == initialConfig.username.trim() &&
        cleanKey.isNotBlank() &&
        cleanKey == initialConfig.apiKey.trim()
    val draftJf = initialConfig.copy(
        serverUrl = cleanUrl,
        username = cleanUser,
        password = jfPass,
        apiKey = cleanKey,
        userId = if (sameIdentity) initialConfig.userId else "",
        displayName = if (sameIdentity) initialConfig.displayName else ""
    )

    ServiceConfigDialogShell(
        title = if (initialConfig.isConfigured) "编辑 Jellyfin 服务" else "添加 Jellyfin 媒体服务",
        icon = Icons.Default.Album,
        accent = NeonMagenta,
        onDismiss = { if (!isTestingJellyfin) onDismiss() },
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
                    if (isTestingJellyfin) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = KtvTheme.tokens.onAccent
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("正在连接...", fontWeight = FontWeight.Bold)
                    } else {
                        Text("连接并保存", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) {
        Text(
            text = "支持多媒体库切换（音乐库、有声书库）、每日推荐、歌单、我喜欢同步与断点续播。修改地址、用户名或密码会自动清理旧 Token，确保切换账号准确登录。",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = jfUrl,
            onValueChange = { next ->
                if (next != jfUrl) {
                    jfUrl = next
                    invalidateTokenOnCredentialEdit()
                }
            },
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
                onValueChange = { next ->
                    if (next != jfUser) {
                        jfUser = next
                        invalidateTokenOnCredentialEdit()
                    }
                },
                label = { Text("用户名") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_jellyfin_user_input")
            )
            OutlinedTextField(
                value = jfPass,
                onValueChange = { next ->
                    if (next != jfPass) {
                        jfPass = next
                        invalidateTokenOnCredentialEdit()
                    }
                },
                label = { Text("密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_jellyfin_pass_input")
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = jfApiKey,
            onValueChange = {
                jfApiKey = it
                tokenClearedNotice = false
            },
            label = { Text("API Key / AccessToken（可选，填了可免密连接）") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            trailingIcon = if (jfApiKey.isNotBlank()) {
                {
                    IconButton(
                        onClick = {
                            jfApiKey = ""
                            tokenClearedNotice = false
                        },
                        modifier = Modifier.testTag("settings_jellyfin_key_clear_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "清空 API Key / Token", tint = TextSecondary)
                    }
                }
            } else null,
            supportingText = if (tokenClearedNotice) {
                { Text("检测到账号或地址变更，已自动清空旧 AccessToken", color = ElectricCyan) }
            } else null,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_jellyfin_key_input")
        )
        if (!jellyfinTestStatus.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = jellyfinTestStatus,
                style = MaterialTheme.typography.bodyMedium,
                color = serviceStatusColor(effectiveTestState),
                modifier = Modifier.testTag("settings_jellyfin_test_result")
            )
        }
    }
}

@Composable
internal fun AiConfigDialog(
    initialConfig: AiConfig,
    isMusicMode: Boolean,
    aiTestStatus: String?,
    aiTestState: ServiceTestState = ServiceTestState.IDLE,
    onDismiss: () -> Unit,
    onTestAiConfig: (AiConfig) -> Unit,
    onSaveAiConfig: (AiConfig) -> Unit,
    onTestAndSaveAiConfig: ((AiConfig) -> Unit)? = null,
    onClearAiTest: () -> Unit = {}
) {
    val isTesting = aiTestState == ServiceTestState.TESTING
    var aiProtocol by remember(initialConfig) { mutableStateOf(initialConfig.protocol) }
    var aiBaseUrl by remember(initialConfig) { mutableStateOf(initialConfig.baseUrl) }
    var aiApiKey by remember(initialConfig) { mutableStateOf(initialConfig.apiKey) }
    var aiModel by remember(initialConfig) { mutableStateOf(initialConfig.model) }
    var aiTts by remember(initialConfig) { mutableStateOf(initialConfig.ttsEnabled) }
    var aiBargeIn by remember(initialConfig) { mutableStateOf(initialConfig.continuousBargeIn) }
    var aiWakeWord by remember(initialConfig) { mutableStateOf(initialConfig.wakeWord) }
    var aiWakeGuard by remember(initialConfig) { mutableStateOf(initialConfig.wakeWordGuardEnabled) }
    var aiLocalFastPath by remember(initialConfig) { mutableStateOf(initialConfig.localFastPathEnabled) }
    var keyClearedNotice by remember(initialConfig) { mutableStateOf(false) }
    var submittedFromDialog by remember { mutableStateOf(false) }

    val effectiveTestState = remember(aiTestState, aiTestStatus) {
        if (aiTestState != ServiceTestState.IDLE) aiTestState else ServiceTestState.classifyMessage(aiTestStatus)
    }

    LaunchedEffect(aiTestState, submittedFromDialog) {
        if (submittedFromDialog && aiTestState == ServiceTestState.SUCCESS) {
            submittedFromDialog = false
            onDismiss()
        } else if (submittedFromDialog && aiTestState == ServiceTestState.ERROR) {
            submittedFromDialog = false
        }
    }

    fun clearKeyIfEndpointSwitched(newUrl: String, newProtocol: AiProtocol = aiProtocol) {
        val oldHost = extractHostSignature(aiBaseUrl)
        val newHost = extractHostSignature(newUrl)
        val switchedHost = oldHost.isNotEmpty() && newHost.isNotEmpty() && oldHost != newHost
        val switchedProtocol = newProtocol != aiProtocol
        if ((switchedHost || switchedProtocol) && aiApiKey.isNotBlank()) {
            aiApiKey = ""
            keyClearedNotice = true
        }
        onClearAiTest()
    }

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
        onDismiss = { if (!isTesting) onDismiss() },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onTestAiConfig(draftAi) },
                    enabled = !isTesting,
                    modifier = Modifier.testTag("settings_ai_test_btn")
                ) {
                    if (isTesting && !submittedFromDialog) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text("测试")
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = {
                        onSaveAiConfig(draftAi)
                        onDismiss()
                    },
                    enabled = !isTesting
                ) { Text("仅保存") }
                Button(
                    onClick = {
                        if (onTestAndSaveAiConfig != null) {
                            submittedFromDialog = true
                            onTestAndSaveAiConfig(draftAi)
                        } else {
                            onSaveAiConfig(draftAi)
                            onDismiss()
                        }
                    },
                    enabled = !isTesting,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMagenta),
                    modifier = Modifier
                        .testTag("settings_ai_save_btn")
                        .aiControllable("settings_ai_save", "保存 AI 配置", AiNodeType.BUTTON, "SETTINGS", onClick = {
                            onSaveAiConfig(draftAi)
                            onDismiss()
                        })
                ) {
                    if (isTesting && submittedFromDialog) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = KtvTheme.tokens.onAccent
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("验证中...", fontWeight = FontWeight.Bold)
                    } else {
                        Text(if (onTestAndSaveAiConfig != null) "验证并保存" else "保存配置", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = aiProtocol == AiProtocol.OPENAI_COMPATIBLE,
                onClick = {
                    val nextUrl = if (aiBaseUrl.contains("generativelanguage.googleapis.com")) {
                        "https://api.openai.com/v1"
                    } else aiBaseUrl
                    clearKeyIfEndpointSwitched(nextUrl, AiProtocol.OPENAI_COMPATIBLE)
                    aiProtocol = AiProtocol.OPENAI_COMPATIBLE
                    if (nextUrl != aiBaseUrl) {
                        aiBaseUrl = nextUrl
                        aiModel = "gpt-4o-mini"
                    }
                },
                label = { Text("OpenAI 兼容") },
                modifier = Modifier.testTag("settings_ai_proto_openai")
            )
            FilterChip(
                selected = aiProtocol == AiProtocol.GEMINI_NATIVE,
                onClick = {
                    val nextUrl = if (!aiBaseUrl.contains("googleapis")) {
                        "https://generativelanguage.googleapis.com/v1beta"
                    } else aiBaseUrl
                    clearKeyIfEndpointSwitched(nextUrl, AiProtocol.GEMINI_NATIVE)
                    aiProtocol = AiProtocol.GEMINI_NATIVE
                    if (nextUrl != aiBaseUrl) {
                        aiBaseUrl = nextUrl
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
                    val targetUrl = "https://api.deepseek.com/v1"
                    clearKeyIfEndpointSwitched(targetUrl, AiProtocol.OPENAI_COMPATIBLE)
                    aiProtocol = AiProtocol.OPENAI_COMPATIBLE
                    aiBaseUrl = targetUrl
                    aiModel = "deepseek-chat"
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) { Text("DeepSeek", style = MaterialTheme.typography.labelSmall) }
            OutlinedButton(
                onClick = {
                    val targetUrl = "http://192.168.1.100:11434/v1"
                    clearKeyIfEndpointSwitched(targetUrl, AiProtocol.OPENAI_COMPATIBLE)
                    aiProtocol = AiProtocol.OPENAI_COMPATIBLE
                    aiBaseUrl = targetUrl
                    aiModel = "qwen2.5:7b"
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) { Text("局域网 Ollama", style = MaterialTheme.typography.labelSmall) }
            OutlinedButton(
                onClick = {
                    val targetUrl = "https://generativelanguage.googleapis.com/v1beta"
                    clearKeyIfEndpointSwitched(targetUrl, AiProtocol.GEMINI_NATIVE)
                    aiProtocol = AiProtocol.GEMINI_NATIVE
                    aiBaseUrl = targetUrl
                    aiModel = "gemini-2.5-flash"
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) { Text("Gemini 2.5", style = MaterialTheme.typography.labelSmall) }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = aiBaseUrl,
            onValueChange = { next ->
                if (next != aiBaseUrl) {
                    clearKeyIfEndpointSwitched(next, aiProtocol)
                    aiBaseUrl = next
                }
            },
            label = { Text("AI API 端点 Base URL") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_ai_url_input")
                .aiControllable("settings_ai_url", "AI 端点地址输入框", AiNodeType.TEXT_INPUT, "SETTINGS", aiBaseUrl, onInput = {
                    if (it != aiBaseUrl) {
                        clearKeyIfEndpointSwitched(it, aiProtocol)
                        aiBaseUrl = it
                    }
                })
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
            onValueChange = {
                aiApiKey = it
                keyClearedNotice = false
            },
            label = { Text("API Key（仅存本机私有存储，Ollama 可留空）") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            trailingIcon = if (aiApiKey.isNotBlank()) {
                {
                    IconButton(
                        onClick = {
                            aiApiKey = ""
                            keyClearedNotice = false
                        },
                        modifier = Modifier.testTag("settings_ai_key_clear_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "清空 API Key", tint = TextSecondary)
                    }
                }
            } else null,
            supportingText = if (keyClearedNotice) {
                { Text("检测到服务商或端点变更，已自动清空旧 API Key", color = ElectricCyan) }
            } else null,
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
            Text(
                text = aiTestStatus,
                style = MaterialTheme.typography.bodyMedium,
                color = serviceStatusColor(effectiveTestState),
                modifier = Modifier.testTag("settings_ai_test_result")
            )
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
            shape = RoundedCornerShape(tokens.dialogCorner),
            color = tokens.surface.copy(alpha = 1f),
            border = BorderStroke(tokens.borderWidth, tokens.border),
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
