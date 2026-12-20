package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MediaFileParser
import com.example.data.network.GitHubReleaseInfo
import com.example.data.settings.AppReleaseEntry
import com.example.data.settings.AppRuntimeBuildInfo
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.KtvTheme

/**
 * One-time home screen popup summarizing features & bug fixes for the newly installed version.
 * Automatically remembers dismissal per version so it only appears once.
 */
@Composable
fun WhatsNewDialog(
    releaseEntry: AppReleaseEntry,
    onDismissAndMarkSeen: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val features = remember(releaseEntry) { releaseEntry.featureHighlights }
    val bugFixes = remember(releaseEntry) { releaseEntry.bugFixHighlights }

    AlertDialog(
        onDismissRequest = onDismissAndMarkSeen,
        containerColor = tokens.surfaceElevated,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.testTag("whats_new_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(tokens.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "版本更新说明",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = tokens.accentSoft
                        ) {
                            Text(
                                text = releaseEntry.versionName,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accent,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (releaseEntry.title.isNotBlank()) {
                        Text(
                            text = releaseEntry.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (bugFixes.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(EmeraldReady.copy(alpha = 0.08f))
                            .border(1.dp, EmeraldReady.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BugReport,
                                contentDescription = null,
                                tint = EmeraldReady,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "重点问题修复",
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldReady,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        bugFixes.forEach { line ->
                            Text(
                                text = "• $line",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textPrimary
                            )
                        }
                    }
                }

                if (features.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.surface)
                            .border(1.dp, tokens.border, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NewReleases,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "新增功能与优化",
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.accent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        features.forEach { line ->
                            Text(
                                text = "• $line",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }

                Text(
                    text = "本提示每个版本仅展示一次，后续可随时在「设置 → 版本管理 → 版本更新记录」中回看。",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismissAndMarkSeen,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.accent,
                    contentColor = tokens.onAccent
                ),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.testTag("whats_new_dismiss_btn")
            ) {
                Text("知道了", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

/**
 * Google Play Creator Program-compliant in-app Update Prompt & Asset Picker dialog.
 * Lets users inspect release notes, pick their preferred architecture APK, copy the direct URL,
 * and hand off the download via zero-permission Intent(ACTION_VIEW) without REQUEST_INSTALL_PACKAGES.
 */
@Composable
fun AppUpdatePromptDialog(
    release: GitHubReleaseInfo,
    currentVersionName: String,
    primaryAbi: String = AppRuntimeBuildInfo().primaryAbi,
    allowIgnoreVersion: Boolean = true,
    onDismissLater: () -> Unit,
    onIgnoreThisVersion: (String) -> Unit = {},
    onShowNotice: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val tokens = KtvTheme.tokens
    val apkAssets = remember(release.assets) {
        release.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
    }
    var selectedAssetUrl by remember(release.tagName) {
        mutableStateOf(
            release.recommendedAsset?.downloadUrl
                ?: apkAssets.firstOrNull()?.downloadUrl
                ?: release.htmlUrl
        )
    }

    fun openExternalUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            onShowNotice("无法打开系统浏览器：${it.message ?: "请手动访问 GitHub Releases"}")
        }
    }

    fun copyDownloadUrl(url: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("NeonAuraPlay Update URL", url))
        onShowNotice("已复制安装包下载链接")
    }

    AlertDialog(
        onDismissRequest = onDismissLater,
        containerColor = tokens.surfaceElevated,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.testTag("app_update_prompt_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(tokens.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "发现新版本",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = tokens.accentSoft
                        ) {
                            Text(
                                text = "v$currentVersionName → ${release.tagName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accent,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (release.publishedAt.isNotBlank()) {
                        Text(
                            text = "发布日期：${release.publishedAt} · 来源：${release.repoSlug}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 390.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (release.body.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.surface)
                            .border(1.dp, tokens.border, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "本次更新内容",
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = release.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }

                if (apkAssets.isNotEmpty()) {
                    Text(
                        text = "选择下载安装包（本机架构：$primaryAbi）",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        apkAssets.forEach { asset ->
                            val isSelected = selectedAssetUrl == asset.downloadUrl
                            val isRecommended = release.recommendedAsset?.downloadUrl == asset.downloadUrl
                            val sizeLabel = if (asset.sizeBytes > 0L) {
                                MediaFileParser.formatFileSize(asset.sizeBytes)
                            } else ""
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) tokens.accentSoft.copy(alpha = 0.55f) else tokens.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) tokens.accent else tokens.border
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedAssetUrl = asset.downloadUrl }
                                    .testTag("update_asset_${asset.name}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (isSelected) tokens.accent else tokens.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = asset.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = tokens.textPrimary,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (isRecommended) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = ElectricCyan.copy(alpha = 0.16f)
                                                ) {
                                                    Text(
                                                        text = "推荐",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ElectricCyan,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                        if (sizeLabel.isNotBlank()) {
                                            Text(
                                                text = sizeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.textMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = tokens.border.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { copyDownloadUrl(selectedAssetUrl) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("update_copy_link_btn")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("复制链接", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { openExternalUrl(release.htmlUrl) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Release 页面", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    }
                }

                Text(
                    text = "为遵循安全与分发合规规范，下载将自动调用系统浏览器打开直链完成。",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    openExternalUrl(selectedAssetUrl)
                    onDismissLater()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.accent,
                    contentColor = tokens.onAccent
                ),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.testTag("update_prompt_download_btn")
            ) {
                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("浏览器下载", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (allowIgnoreVersion) {
                    TextButton(
                        onClick = { onIgnoreThisVersion(release.tagName) },
                        modifier = Modifier.testTag("update_prompt_ignore_btn")
                    ) {
                        Text("忽略此版本", color = tokens.textMuted)
                    }
                }
                TextButton(
                    onClick = onDismissLater,
                    modifier = Modifier.testTag("update_prompt_later_btn")
                ) {
                    Text("稍后再说")
                }
            }
        }
    )
}
