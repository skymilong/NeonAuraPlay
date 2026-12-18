package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.settings.OpenSourceLicenseCatalog
import com.example.data.settings.OpenSourceLicenseType
import com.example.data.settings.OpenSourceProjectInfo
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.SpotlightGold

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OpenSourceLicensesCard(
    onShowNotice: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val projects = remember { OpenSourceLicenseCatalog.projects }
    val licenseCounts = remember { OpenSourceLicenseCatalog.countByLicense() }

    var showListDialog by remember { mutableStateOf(false) }
    var selectedProjectForDetail by remember { mutableStateOf<OpenSourceProjectInfo?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.cardCorner))
            .background(tokens.surface)
            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
            .padding(14.dp)
            .testTag("settings_open_source_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.Code, contentDescription = null, tint = ElectricCyan)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_opensource_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary
                )
                Text(
                    text = OpenSourceLicenseCatalog.formatCompactSummary(),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // License Distribution Summary Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LicenseStatPill(
                label = "Apache 2.0",
                count = licenseCounts[OpenSourceLicenseType.APACHE_2_0] ?: 0,
                tint = EmeraldReady,
                modifier = Modifier.weight(1f)
            )
            LicenseStatPill(
                label = "GPLv3 / LGPLv2.1+",
                count = licenseCounts[OpenSourceLicenseType.GPL_3_0_LGPL_2_1] ?: 0,
                tint = SpotlightGold,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(10.dp))

        // Compact Preview of Core Open-Source Libraries (clickable to inspect)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            projects.take(6).forEach { project ->
                Text(
                    text = project.name.substringBefore(" ("),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(tokens.surfaceElevated)
                        .border(tokens.borderWidth, tokens.border, RoundedCornerShape(8.dp))
                        .clickable { selectedProjectForDetail = project }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Text(
            text = "本应用严格遵守所有上游开源协议并完整保留版权声明；其中 FFmpeg 音频软解能力由 Jellyfin Media3 FFmpeg Decoder 提供（GPLv3 / LGPLv2.1+）。",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary
        )

        Spacer(Modifier.height(12.dp))

        OutlinedButton(
            onClick = { showListDialog = true },
            shape = RoundedCornerShape(tokens.buttonCorner),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_open_source_list_btn")
        ) {
            Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("查看全部开源项目与许可全文（${projects.size} 项）", fontWeight = FontWeight.SemiBold)
        }
    }

    if (showListDialog) {
        OpenSourceLicensesDialog(
            projects = projects,
            onDismiss = { showListDialog = false },
            onInspectLicense = { selectedProjectForDetail = it },
            onShowNotice = onShowNotice
        )
    }

    val detail = selectedProjectForDetail
    if (detail != null) {
        LicenseFullTextDialog(
            project = detail,
            onDismiss = { selectedProjectForDetail = null },
            onShowNotice = onShowNotice
        )
    }
}

@Composable
private fun LicenseStatPill(
    label: String,
    count: Int,
    tint: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.12f))
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textPrimary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${count}项",
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun OpenSourceLicensesDialog(
    projects: List<OpenSourceProjectInfo>,
    onDismiss: () -> Unit,
    onInspectLicense: (OpenSourceProjectInfo) -> Unit,
    onShowNotice: (String) -> Unit
) {
    val tokens = KtvTheme.tokens
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf<OpenSourceLicenseType?>(null) }

    val filteredProjects = remember(projects, searchQuery, selectedFilter) {
        val q = searchQuery.trim().lowercase()
        projects.filter { item ->
            val matchFilter = selectedFilter == null || item.licenseType == selectedFilter
            val matchQuery = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.artifact.lowercase().contains(q) ||
                item.author.lowercase().contains(q) ||
                item.purpose.lowercase().contains(q)
            matchFilter && matchQuery
        }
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
                .fillMaxWidth(0.95f)
                .widthIn(max = 580.dp)
                .heightIn(max = 720.dp)
                .testTag("open_source_licenses_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Code, contentDescription = null, tint = ElectricCyan)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "开源项目许可清单",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "按实际编译依赖列举，共 ${filteredProjects.size}/${projects.size} 项",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭", tint = tokens.textSecondary)
                    }
                }

                HorizontalDivider(color = ObsidianBorder)

                // Search & License Filter Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("搜索开源库名、Maven 坐标或用途...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_source_search_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedFilter == null,
                            onClick = { selectedFilter = null },
                            label = { Text("全部 (${projects.size})") },
                            modifier = Modifier.testTag("open_source_filter_all")
                        )
                        FilterChip(
                            selected = selectedFilter == OpenSourceLicenseType.APACHE_2_0,
                            onClick = { selectedFilter = OpenSourceLicenseType.APACHE_2_0 },
                            label = { Text("Apache 2.0") },
                            modifier = Modifier.testTag("open_source_filter_apache")
                        )
                        FilterChip(
                            selected = selectedFilter == OpenSourceLicenseType.GPL_3_0_LGPL_2_1,
                            onClick = { selectedFilter = OpenSourceLicenseType.GPL_3_0_LGPL_2_1 },
                            label = { Text("GPL / LGPL") },
                            modifier = Modifier.testTag("open_source_filter_gpl")
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredProjects, key = { it.id }) { project ->
                        val badgeColor = if (project.licenseType == OpenSourceLicenseType.GPL_3_0_LGPL_2_1) {
                            SpotlightGold
                        } else {
                            EmeraldReady
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(tokens.surfaceElevated)
                                .border(tokens.borderWidth, tokens.border, RoundedCornerShape(14.dp))
                                .clickable { onInspectLicense(project) }
                                .padding(12.dp)
                                .testTag("open_source_item_${project.id}"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = project.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = project.licenseType.shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(badgeColor.copy(alpha = 0.14f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = "${project.artifact} · ${project.version}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = ElectricCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = project.purpose,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                            Text(
                                text = project.copyrightNotice,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { onInspectLicense(project) }) {
                                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("许可全文")
                                }
                                TextButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(project.websiteUrl))
                                        runCatching { context.startActivity(intent) }
                                            .onFailure { onShowNotice("无法打开浏览器：${project.websiteUrl}") }
                                    }
                                ) {
                                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("项目主页")
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(6.dp)) }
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
                    ) { Text("完成", fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

@Composable
private fun LicenseFullTextDialog(
    project: OpenSourceProjectInfo,
    onDismiss: () -> Unit,
    onShowNotice: (String) -> Unit
) {
    val tokens = KtvTheme.tokens
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(tokens.dialogCorner),
            color = tokens.surface,
            border = BorderStroke(tokens.borderWidth, tokens.border),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .heightIn(max = 680.dp)
                .testTag("license_full_text_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = project.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${project.licenseType.fullName} · v${project.version}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary
                        )
                    }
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.surfaceElevated)
                            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "依赖坐标：${project.artifact} (${project.version})",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = ElectricCyan
                        )
                        Text(
                            text = "版权归属：${project.copyrightNotice}",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "使用说明：${project.purpose}",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                    Text(
                        text = project.licenseType.licenseText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = tokens.textSecondary
                    )
                }
                HorizontalDivider(color = ObsidianBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(project.websiteUrl))
                            runCatching { context.startActivity(intent) }
                                .onFailure { onShowNotice("无法打开浏览器：${project.websiteUrl}") }
                        }
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("访问上游项目")
                    }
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
