package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.MediaServerEntity
import com.example.data.model.AppSettings
import com.example.data.settings.ConfigBackupBundle
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
internal fun EncryptedConfigBackupCard(
    settings: AppSettings,
    servers: List<MediaServerEntity>,
    onExportEncryptedConfig: suspend (String) -> Result<String>,
    onImportEncryptedConfig: suspend (String, String) -> Result<String>,
    onShowNotice: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    var showExportDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
            .padding(14.dp)
            .testTag("settings_config_backup_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = tokens.accent)
            Column(modifier = Modifier.weight(1f)) {
                Text("加密配置分享与导入", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                Text(
                    text = "打包全部媒体源、Jellyfin、AI 与外观参数，仅限本应用内凭密码解密导入",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { showExportDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_config_export_btn")
            ) {
                Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("导出加密配置", fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            OutlinedButton(
                onClick = { showImportDialog = true },
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_config_import_btn")
            ) {
                Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("导入加密配置", fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }

    if (showExportDialog) {
        ExportEncryptedConfigDialog(
            summary = remember(settings, servers) {
                ConfigBackupBundle(settings = settings, servers = servers).buildSummary()
            },
            onDismiss = { showExportDialog = false },
            onExportEncryptedConfig = onExportEncryptedConfig,
            onShowNotice = onShowNotice
        )
    }

    if (showImportDialog) {
        ImportEncryptedConfigDialog(
            onDismiss = { showImportDialog = false },
            onImportEncryptedConfig = onImportEncryptedConfig,
            onShowNotice = onShowNotice
        )
    }
}

@Composable
private fun ExportEncryptedConfigDialog(
    summary: String,
    onDismiss: () -> Unit,
    onExportEncryptedConfig: suspend (String) -> Result<String>,
    onShowNotice: (String) -> Unit
) {
    val tokens = KtvTheme.tokens
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var encryptedPayload by remember { mutableStateOf<String?>(null) }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val payload = encryptedPayload ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(payload)
                } ?: error("无法打开写入流")
            }.onSuccess {
                onShowNotice("已保存加密配置文件")
            }.onFailure { err ->
                onShowNotice("保存文件失败：${err.message}")
            }
        }
    }

    BackupDialogShell(
        title = "导出加密配置包",
        icon = Icons.Default.Lock,
        accent = tokens.accent,
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (encryptedPayload != null) {
                    TextButton(
                        onClick = {
                            encryptedPayload = null
                            errorMsg = null
                        }
                    ) { Text("重设密码") }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent)
                    ) { Text("完成", fontWeight = FontWeight.Bold) }
                } else {
                    TextButton(onClick = onDismiss, enabled = !isWorking) { Text("取消") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val p1 = password.trim()
                            val p2 = confirmPassword.trim()
                            when {
                                p1.length < 4 -> errorMsg = "请设置至少 4 位分享密码"
                                p1 != p2 -> errorMsg = "两次输入的密码不一致"
                                else -> {
                                    errorMsg = null
                                    isWorking = true
                                    scope.launch {
                                        val res = onExportEncryptedConfig(p1)
                                        isWorking = false
                                        res.onSuccess { cipher ->
                                            encryptedPayload = cipher
                                        }.onFailure { err ->
                                            errorMsg = err.message ?: "加密导出失败"
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !isWorking,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                        modifier = Modifier.testTag("export_config_generate_btn")
                    ) {
                        if (isWorking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = tokens.onAccent
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("正在加密...")
                        } else {
                            Text("生成加密配置", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianSurfaceElevated)
                .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("包含内容", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
        }
        Spacer(Modifier.height(12.dp))

        val payload = encryptedPayload
        if (payload == null) {
            Text(
                text = "设置分享密码后，应用会使用专属 AES-256-GCM 加密打包全部设置。对方仅需在本应用内粘贴口令或导入文件，并输入该密码即可一键还原。",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    errorMsg = null
                },
                label = { Text("设置分享密码（至少 4 位）") },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showPassword) "隐藏密码" else "显示密码"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("export_config_password_input")
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = {
                    confirmPassword = it
                    errorMsg = null
                },
                label = { Text("确认分享密码") },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("export_config_confirm_input")
            )
            if (!errorMsg.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = errorMsg!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = ErrorCrimson,
                    modifier = Modifier.testTag("export_config_error_text")
                )
            }
        } else {
            val preview = if (payload.length > 72) {
                "${payload.take(40)}...${payload.takeLast(20)}"
            } else {
                payload
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(EmeraldReady.copy(alpha = 0.08f))
                    .border(1.dp, EmeraldReady.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "加密配置包已生成（${payload.length} 字符 · 仅本应用可解密）",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldReady,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = TextPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("export_config_result_preview")
                )
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    clipboard.setText(AnnotatedString(payload))
                    onShowNotice("已复制加密配置口令，可直接发给好友")
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("export_config_copy_btn")
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("复制加密口令", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { saveFileLauncher.launch("neon_config_backup.nkcfg") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_config_save_file_btn")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("保存文件", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "应用加密配置包")
                            putExtra(Intent.EXTRA_TEXT, payload)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(sendIntent, "分享加密配置口令"))
                        }.onFailure {
                            onShowNotice("无法唤起系统分享，请点击「复制加密口令」")
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_config_share_btn")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("系统分享", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun ImportEncryptedConfigDialog(
    onDismiss: () -> Unit,
    onImportEncryptedConfig: suspend (String, String) -> Result<String>,
    onShowNotice: (String) -> Unit
) {
    val tokens = KtvTheme.tokens
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var payloadText by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val pickFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.onSuccess { content ->
                if (!content.isNullOrBlank()) {
                    payloadText = content.trim()
                    errorMsg = null
                    onShowNotice("已读取加密配置文件，请输入密码解密导入")
                } else {
                    errorMsg = "所选配置文件为空"
                }
            }.onFailure { err ->
                errorMsg = "读取文件失败：${err.message}"
            }
        }
    }

    BackupDialogShell(
        title = "导入加密配置包",
        icon = Icons.Default.FileDownload,
        accent = NeonMagenta,
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss, enabled = !isWorking) { Text("取消") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        when {
                            payloadText.isBlank() -> errorMsg = "请先粘贴加密口令或选择 .nkcfg 配置文件"
                            password.isBlank() -> errorMsg = "请输入解密密码"
                            else -> {
                                errorMsg = null
                                isWorking = true
                                scope.launch {
                                    val res = onImportEncryptedConfig(payloadText, password)
                                    isWorking = false
                                    res.onSuccess {
                                        onDismiss()
                                    }.onFailure { err ->
                                        errorMsg = err.message ?: "解密失败，请检查密码"
                                    }
                                }
                            }
                        }
                    },
                    enabled = !isWorking,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMagenta, contentColor = tokens.onAccent),
                    modifier = Modifier.testTag("import_config_submit_btn")
                ) {
                    if (isWorking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = tokens.onAccent
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("正在解密...")
                    } else {
                        Text("解密并导入", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { pickFileLauncher.launch(arrayOf("*/*")) },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("import_config_pick_file_btn")
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("选择文件", maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    val clip = clipboard.getText()?.text.orEmpty().trim()
                    if (clip.isNotBlank()) {
                        payloadText = clip
                        errorMsg = null
                    } else {
                        errorMsg = "剪贴板为空"
                    }
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("import_config_paste_btn")
            ) {
                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("粘贴口令", maxLines = 1)
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = payloadText,
            onValueChange = {
                payloadText = it
                errorMsg = null
            },
            label = { Text("加密配置口令（NKCFG1:...）") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("import_config_payload_input")
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = password,
            onValueChange = {
                password = it
                errorMsg = null
            },
            label = { Text("输入解密密码") },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (showPassword) "隐藏密码" else "显示密码"
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("import_config_password_input")
        )
        if (!errorMsg.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = errorMsg!!,
                style = MaterialTheme.typography.bodySmall,
                color = ErrorCrimson,
                modifier = Modifier.testTag("import_config_error_text")
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "导入后将立即覆盖并生效全部服务配置、外观主题与参数设置。",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun BackupDialogShell(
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
