package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ChartBridgeConfig
import com.example.data.model.ServiceTestState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Configuration modal for optional external music-bridge Chart Service.
 * Consistent with Jellyfin / OpenList / AI dialogs:
 * - Auto-clears Token when Base URL changes (avoiding stale credentials).
 * - One-tap clear Token & show/hide toggle.
 * - Live connection verification spinner and auto-dismiss on ServiceTestState.SUCCESS.
 * - Optional "清除配置" action to disable and hide Charts completely.
 */
@Composable
fun ChartBridgeConfigDialog(
    initialConfig: ChartBridgeConfig,
    testStatus: String?,
    testState: ServiceTestState,
    isTesting: Boolean,
    onDismiss: () -> Unit,
    onTestAndSave: (ChartBridgeConfig) -> Unit,
    onClearConfig: () -> Unit,
    onClearTest: () -> Unit
) {
    val tokens = KtvTheme.tokens
    var serviceName by remember(initialConfig) {
        mutableStateOf(initialConfig.serviceName.ifBlank { "热门榜单服务" })
    }
    var baseUrl by remember(initialConfig) { mutableStateOf(initialConfig.baseUrl) }
    var token by remember(initialConfig) { mutableStateOf(initialConfig.token) }
    var tokenVisible by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onClearTest()
    }

    LaunchedEffect(submitted, isTesting, testState) {
        if (submitted && !isTesting && testState == ServiceTestState.SUCCESS) {
            submitted = false
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(22.dp))
                .border(1.dp, ObsidianBorder, RoundedCornerShape(22.dp))
                .testTag("chart_bridge_config_dialog"),
            color = ObsidianSurface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Leaderboard,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = if (initialConfig.isConfigured) "编辑榜单扩展服务" else "配置榜单扩展服务",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭", tint = TextSecondary)
                    }
                }

                Spacer(Modifier.height(6.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "对接自建 music-bridge 榜单接口（支持直接填写主机端口或 /api/v1 地址，Bearer Token 为可选鉴权）。配置后将在音乐首页展示精选榜单、支持「补全入库进度」独立页追踪下载/打标/归档/扫描全流程；清空配置后完全隐藏。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { nextUrl ->
                            if (nextUrl.trim() != baseUrl.trim() && token.isNotEmpty()) {
                                token = ""
                            }
                            baseUrl = nextUrl
                            if (testStatus != null) onClearTest()
                        },
                        label = { Text("服务地址（如 http://192.168.1.100:5290/api/v1）") },
                        placeholder = { Text("http://192.168.1.100:5290/api/v1") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chart_bridge_url_input")
                    )

                    OutlinedTextField(
                        value = token,
                        onValueChange = {
                            token = it
                            if (testStatus != null) onClearTest()
                        },
                        label = { Text("Bearer Token（可选，未启用鉴权可留空）") },
                        placeholder = { Text("可选：服务端启用鉴权后填写") },
                        singleLine = true,
                        visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (token.isNotEmpty()) {
                                    IconButton(onClick = {
                                        token = ""
                                        if (testStatus != null) onClearTest()
                                    }) {
                                        Icon(
                                            Icons.Default.Clear,
                                            contentDescription = "清空 Token",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                IconButton(onClick = { tokenVisible = !tokenVisible }) {
                                    Icon(
                                        imageVector = if (tokenVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (tokenVisible) "隐藏 Token" else "显示 Token",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chart_bridge_token_input")
                    )

                    OutlinedTextField(
                        value = serviceName,
                        onValueChange = { serviceName = it },
                        label = { Text("显示名称（可选）") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chart_bridge_name_input")
                    )

                    if (!testStatus.isNullOrBlank() || isTesting) {
                        val effectiveState = when {
                            isTesting -> ServiceTestState.TESTING
                            testState != ServiceTestState.IDLE -> testState
                            else -> ServiceTestState.classifyMessage(testStatus)
                        }
                        val statusColor = when (effectiveState) {
                            ServiceTestState.SUCCESS -> EmeraldReady
                            ServiceTestState.TESTING -> ElectricCyan
                            ServiceTestState.ERROR -> ErrorCrimson
                            ServiceTestState.IDLE -> TextSecondary
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianSurfaceElevated)
                                .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (effectiveState == ServiceTestState.TESTING) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = ElectricCyan
                                )
                            } else {
                                Icon(
                                    imageVector = if (effectiveState == ServiceTestState.SUCCESS) {
                                        Icons.Default.CheckCircle
                                    } else {
                                        Icons.Default.ErrorOutline
                                    },
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = testStatus ?: "正在连接榜单服务...",
                                style = MaterialTheme.typography.bodySmall,
                                color = statusColor,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (initialConfig.isConfigured) {
                        TextButton(
                            onClick = {
                                onClearConfig()
                                onDismiss()
                            },
                            enabled = !isTesting,
                            modifier = Modifier.testTag("chart_bridge_clear_btn")
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = ErrorCrimson,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("清除配置", color = ErrorCrimson)
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isTesting
                        ) {
                            Text("取消")
                        }
                        Button(
                            onClick = {
                                submitted = true
                                onTestAndSave(
                                    ChartBridgeConfig(
                                        baseUrl = baseUrl.trim(),
                                        token = token.trim(),
                                        serviceName = serviceName.trim().ifEmpty { "热门榜单服务" }
                                    )
                                )
                            },
                            enabled = !isTesting && baseUrl.isNotBlank(),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.onAccent
                            ),
                            modifier = Modifier.testTag("chart_bridge_save_btn")
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = tokens.onAccent
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(if (isTesting) "连接中..." else "连接并保存")
                        }
                    }
                }
            }
        }
    }
}
