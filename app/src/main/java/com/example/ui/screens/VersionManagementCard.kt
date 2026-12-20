package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.MediaFileParser
import com.example.data.network.GitHubReleaseChecker
import com.example.data.network.UpdateCheckUiState
import com.example.data.settings.AppRuntimeBuildInfo
import com.example.data.settings.AppVersionCatalog
import com.example.ui.components.AppUpdatePromptDialog
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.ObsidianBorder

@Composable
internal fun VersionManagementCard(
    githubReleaseRepo: String,
    updateState: UpdateCheckUiState,
    onSaveGithubReleaseRepo: (String) -> Unit,
    onCheckForUpdates: (String) -> Unit,
    onShowNotice: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val buildInfo = remember { AppRuntimeBuildInfo() }

    val effectiveRepo = githubReleaseRepo.trim().ifBlank {
        com.example.data.model.AppSettings.DEFAULT_GITHUB_RELEASE_REPO
    }
    val isUsingDefaultRepo = effectiveRepo.equals(
        com.example.data.model.AppSettings.DEFAULT_GITHUB_RELEASE_REPO,
        ignoreCase = true
    )

    var showRepoDialog by remember { mutableStateOf(false) }
    var showChangelogDialog by remember { mutableStateOf(false) }
    var showUpdateDetailsDialog by remember { mutableStateOf(false) }

    fun openExternalUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        runCatching { context.startActivity(intent) }
            .onFailure { onShowNotice("无法打开浏览器，请手动访问：$url") }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.cardCorner))
            .background(tokens.surface)
            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
            .padding(14.dp)
            .testTag("settings_version_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = tokens.accent)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_version_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary
                )
                Text(
                    text = stringResource(R.string.settings_version_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
            Text(
                text = "v${buildInfo.versionName}",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.onAccent,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(tokens.accent)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("settings_version_badge")
            )
        }

        Spacer(Modifier.height(12.dp))

        // Runtime Version & ABI Info Panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.surfaceElevated)
                .border(tokens.borderWidth, tokens.border, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VersionInfoRow(
                label = "当前版本",
                value = "v${buildInfo.versionName} (Build ${buildInfo.versionCode} · ${buildInfo.buildType})"
            )
            VersionInfoRow(
                label = "设备与架构",
                value = "${buildInfo.deviceModel} · ${buildInfo.primaryAbi}"
            )
            VersionInfoRow(
                label = "系统环境",
                value = buildInfo.androidVersion
            )
            VersionInfoRow(
                label = "应用包名",
                value = buildInfo.applicationId,
                monospace = true
            )
        }

        Spacer(Modifier.height(10.dp))

        // GitHub Releases Source Config Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.surfaceElevated)
                .border(tokens.borderWidth, tokens.border, RoundedCornerShape(12.dp))
                .clickable { showRepoDialog = true }
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                .testTag("settings_version_repo_row"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "GitHub Releases 更新源",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary
                    )
                    if (isUsingDefaultRepo) {
                        Text(
                            text = "内置默认",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(tokens.accentSoft)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = effectiveRepo,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = { showRepoDialog = true },
                modifier = Modifier.testTag("settings_version_repo_edit_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "编辑 GitHub 更新源",
                    tint = tokens.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Check for Updates Primary Button
        val isChecking = updateState is UpdateCheckUiState.Checking
        Button(
            onClick = { onCheckForUpdates(effectiveRepo) },
            enabled = !isChecking,
            colors = ButtonDefaults.buttonColors(
                containerColor = tokens.accent,
                contentColor = tokens.onAccent
            ),
            shape = RoundedCornerShape(tokens.buttonCorner),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_check_update_btn")
        ) {
            if (isChecking) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = tokens.onAccent
                )
                Spacer(Modifier.width(8.dp))
                Text("正在检查 GitHub 最新版本...", fontWeight = FontWeight.SemiBold)
            } else {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "检查新版本",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Dynamic Update Check Status Result Banner
        when (updateState) {
            is UpdateCheckUiState.UpToDate -> {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(EmeraldReady.copy(alpha = 0.12f))
                        .border(1.dp, EmeraldReady.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                        .testTag("settings_update_uptodate_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldReady, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "当前已是最新版本（远端最新 ${updateState.release.tagName}）",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (updateState.release.publishedAt.isNotBlank()) {
                            Text(
                                text = "发布日期：${updateState.release.publishedAt}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                    TextButton(onClick = { openExternalUrl(updateState.release.htmlUrl) }) {
                        Text("查看页面")
                    }
                }
            }

            is UpdateCheckUiState.UpdateAvailable -> {
                val release = updateState.release
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.accentSoft.copy(alpha = 0.7f))
                        .border(1.dp, tokens.accent.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                        .testTag("settings_update_available_banner"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.NewReleases, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(20.dp))
                        Text(
                            text = "发现新版本 ${release.tagName}",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (release.publishedAt.isNotBlank()) {
                            Text(
                                text = release.publishedAt,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                    if (release.recommendedAsset != null) {
                        val sizeText = if (release.recommendedAsset.sizeBytes > 0L) {
                            " (${MediaFileParser.formatFileSize(release.recommendedAsset.sizeBytes)})"
                        } else ""
                        Text(
                            text = "推荐安装包（匹配本机 ${buildInfo.primaryAbi}）：${release.recommendedAsset.name}$sizeText",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (release.body.isNotBlank()) {
                        Text(
                            text = release.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showUpdateDetailsDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.onAccent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_update_open_release_btn")
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("查看更新与下载", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { openExternalUrl(release.htmlUrl) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Release 页面", maxLines = 1)
                        }
                    }
                    if (showUpdateDetailsDialog) {
                        AppUpdatePromptDialog(
                            release = release,
                            currentVersionName = buildInfo.versionName,
                            primaryAbi = buildInfo.primaryAbi,
                            allowIgnoreVersion = false,
                            onDismissLater = { showUpdateDetailsDialog = false },
                            onShowNotice = onShowNotice
                        )
                    }
                }
            }

            is UpdateCheckUiState.Error -> {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ErrorCrimson.copy(alpha = 0.12f))
                        .border(1.dp, ErrorCrimson.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(10.dp)
                        .testTag("settings_update_error_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ErrorCrimson, modifier = Modifier.size(18.dp))
                    Text(
                        text = updateState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorCrimson,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            else -> Unit
        }

        Spacer(Modifier.height(10.dp))

        // Secondary Actions: Changelog & Copy Diagnostic Info
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { showChangelogDialog = true },
                shape = RoundedCornerShape(tokens.buttonCorner),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_changelog_btn")
            ) {
                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("版本更新日志", maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    val report = buildInfo.formatDiagnosticReport(githubReleaseRepo)
                    clipboard.setText(AnnotatedString(report))
                    onShowNotice("已复制版本与设备架构信息到剪贴板")
                },
                shape = RoundedCornerShape(tokens.buttonCorner),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_copy_version_info_btn")
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("复制版本信息", maxLines = 1)
            }
        }
    }

    if (showRepoDialog) {
        ConfigureGithubRepoDialog(
            initialRepo = effectiveRepo,
            onDismiss = { showRepoDialog = false },
            onSaveAndCheck = { normalizedSlug ->
                onSaveGithubReleaseRepo(normalizedSlug)
                showRepoDialog = false
                val target = normalizedSlug.ifBlank {
                    com.example.data.model.AppSettings.DEFAULT_GITHUB_RELEASE_REPO
                }
                onCheckForUpdates(target)
            }
        )
    }

    if (showChangelogDialog) {
        VersionChangelogDialog(
            currentVersionName = buildInfo.versionName,
            onDismiss = { showChangelogDialog = false }
        )
    }
}

@Composable
private fun VersionInfoRow(
    label: String,
    value: String,
    monospace: Boolean = false
) {
    val tokens = KtvTheme.tokens
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tokens.textSecondary
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default
            ),
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ConfigureGithubRepoDialog(
    initialRepo: String,
    onDismiss: () -> Unit,
    onSaveAndCheck: (String) -> Unit
) {
    val tokens = KtvTheme.tokens
    var input by remember(initialRepo) { mutableStateOf(initialRepo) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(tokens.dialogCorner),
            color = tokens.surface,
            border = BorderStroke(tokens.borderWidth, tokens.border),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .testTag("github_repo_config_dialog")
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = tokens.accent)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "配置 GitHub Releases 更新仓库",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭", tint = tokens.textSecondary)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "填入公开仓库的 owner/repo 或完整 GitHub 地址，应用会通过 GitHub Releases API 查询最新版，并自动匹配当前设备的 CPU 架构安装包。",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        errorMsg = null
                    },
                    label = { Text("GitHub 仓库（如 username/neon-ktv）") },
                    placeholder = { Text("owner/repo 或 https://github.com/owner/repo") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("github_repo_input")
                )
                if (!errorMsg.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(text = errorMsg!!, style = MaterialTheme.typography.labelSmall, color = ErrorCrimson)
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val defaultRepo = com.example.data.model.AppSettings.DEFAULT_GITHUB_RELEASE_REPO
                    if (!initialRepo.equals(defaultRepo, ignoreCase = true)) {
                        TextButton(onClick = { onSaveAndCheck(defaultRepo) }) {
                            Text("恢复默认", color = tokens.accent)
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    TextButton(onClick = onDismiss) { Text("取消") }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = {
                            val trimmed = input.trim()
                            if (trimmed.isEmpty()) {
                                onSaveAndCheck("")
                                return@Button
                            }
                            val normalized = GitHubReleaseChecker.normalizeRepoSlug(trimmed)
                            if (normalized == null) {
                                errorMsg = "格式不正确，请输入 owner/repo 或 https://github.com/owner/repo"
                            } else {
                                onSaveAndCheck(normalized)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        ),
                        modifier = Modifier.testTag("github_repo_save_btn")
                    ) {
                        Text("保存并检查", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionChangelogDialog(
    currentVersionName: String,
    onDismiss: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val history = remember(currentVersionName) {
        AppVersionCatalog.buildHistory(currentVersionName)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(tokens.dialogCorner),
            color = tokens.surface,
            border = BorderStroke(tokens.borderWidth, tokens.border),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .heightIn(max = 680.dp)
                .testTag("version_changelog_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.History, contentDescription = null, tint = tokens.accent)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "版本演进与更新日志",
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
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    history.forEachIndexed { index, entry ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(tokens.surfaceElevated)
                                .border(
                                    width = if (index == 0) 1.5.dp else tokens.borderWidth,
                                    color = if (index == 0) tokens.accent.copy(alpha = 0.65f) else tokens.border,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = entry.versionName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (index == 0) tokens.onAccent else tokens.accent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (index == 0) tokens.accent else tokens.accentSoft)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            entry.highlights.forEach { bullet ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 7.dp)
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(tokens.accent)
                                    )
                                    Text(
                                        text = bullet,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = ObsidianBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        )
                    ) { Text("关闭", fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}
