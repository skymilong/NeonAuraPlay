package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.AppSettings
import com.example.ui.theme.KtvStylePack
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.StylePackManager
import com.example.ui.theme.ThemeAppearanceMode

/**
 * Appearance (Daylight / Night / System) & Extensible JSON Style Pack Management Card.
 * Supports built-in curated themes, AI-driven style generation/optimization & import,
 * zero-permission SAF .json style pack file import, direct JSON paste import,
 * and schema template copy for visual customization.
 */
@Composable
fun AppearanceAndStylePacksCard(
    settings: AppSettings,
    onSelectAppearance: (ThemeAppearanceMode) -> Unit,
    onSelectStylePack: (String) -> Unit,
    onImportStylePackJson: (String) -> Boolean,
    onDeleteCustomStylePack: (String) -> Unit,
    onUpdateStyleVisualTuning: (com.example.ui.theme.StyleVisualTuning) -> Unit = {},
    onResetStyleVisualTuning: () -> Unit = {},
    onRequestAiStyleDesign: ((String) -> Unit)? = null,
    onShowNotice: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val customPacks = remember(settings.customStylePacksJson) {
        StylePackManager.parseCustomPacksList(settings.customStylePacksJson)
    }
    val allPacks = remember(customPacks) {
        StylePackManager.allAvailablePacks(customPacks)
    }
    val activePack = remember(allPacks, settings.activeStylePackId) {
        allPacks.firstOrNull { it.id == settings.activeStylePackId } ?: StylePackManager.builtInPacks.first()
    }
    val visualTuning = remember(settings.styleVisualTuningJson) {
        com.example.ui.theme.StyleVisualTuning.fromJson(settings.styleVisualTuningJson)
    }

    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteJsonText by remember { mutableStateOf("") }
    var showAiDesignDialog by remember { mutableStateOf(false) }
    var aiDesignIdea by remember { mutableStateOf("") }

    // Zero-permission Android SAF Document Picker for importing .json Style Packs
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.onSuccess { raw ->
                if (!raw.isNullOrBlank()) {
                    onImportStylePackJson(raw)
                } else {
                    onShowNotice("所选样式包文件为空")
                }
            }.onFailure { err ->
                onShowNotice("读取文件失败：${err.message}")
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.cardCorner))
            .background(tokens.surface)
            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.cardCorner))
            .padding(14.dp)
            .testTag("settings_appearance_card")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Palette, contentDescription = null, tint = tokens.accent)
            Column {
                Text("外观主题与样式包", style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
                Text(
                    "支持日间 / 夜间模式，并预留 JSON 样式包导入扩展接口",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // 1. Light / Dark / System Segmented Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.surfaceElevated)
                .border(tokens.borderWidth, tokens.border, RoundedCornerShape(12.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ThemeAppearanceMode.entries.forEach { mode ->
                val selected = settings.themeAppearanceMode == mode
                val icon = when (mode) {
                    ThemeAppearanceMode.LIGHT -> Icons.Default.LightMode
                    ThemeAppearanceMode.DARK -> Icons.Default.DarkMode
                    ThemeAppearanceMode.SYSTEM -> Icons.Default.SettingsBrightness
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) tokens.surface else Color.Transparent)
                        .clickable { onSelectAppearance(mode) }
                        .padding(vertical = 9.dp, horizontal = 8.dp)
                        .testTag("theme_mode_${mode.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = mode.label,
                        tint = if (selected) tokens.accent else tokens.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) tokens.textPrimary else tokens.textSecondary,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("已安装样式包 (${allPacks.size})", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
        Spacer(Modifier.height(8.dp))

        // 2. Installed Built-in & Custom Style Packs
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            allPacks.forEach { pack ->
                val isSelected = pack.id == settings.activeStylePackId
                val previewTokens = remember(pack, tokens.isDark) {
                    StylePackManager.resolveTokens(pack, tokens.isDark)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(tokens.buttonCorner))
                        .background(if (isSelected) tokens.accentSoft.copy(alpha = 0.65f) else tokens.surfaceElevated.copy(alpha = 0.6f))
                        .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.buttonCorner))
                        .clickable { onSelectStylePack(pack.id) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("style_pack_item_${pack.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 4-color live swatch for the pack
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(
                            previewTokens.background,
                            previewTokens.surface,
                            previewTokens.accent,
                            previewTokens.secondary
                        ).forEach { swatchColor ->
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(0.5.dp, tokens.border, CircleShape)
                            )
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = pack.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (pack.isBuiltIn) "内置" else "已导入",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (pack.isBuiltIn) tokens.textMuted else tokens.secondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(tokens.surface)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        if (pack.description.isNotBlank()) {
                            Text(
                                text = pack.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!pack.isBuiltIn) {
                        IconButton(
                            onClick = { onDeleteCustomStylePack(pack.id) },
                            modifier = Modifier.testTag("style_pack_delete_${pack.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "删除样式包",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "已启用",
                            tint = tokens.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        StyleVisualCustomizerSection(
            activePack = activePack,
            tuning = visualTuning,
            onUpdateTuning = onUpdateStyleVisualTuning,
            onResetTuning = onResetStyleVisualTuning
        )

        HorizontalDivider(color = tokens.border, modifier = Modifier.padding(vertical = 12.dp))

        // 3. AI Style Design & Extensible Import / Template Export Actions
        if (onRequestAiStyleDesign != null) {
            Text("AI 智能设计 / 优化样式包", style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    aiDesignIdea = ""
                    showAiDesignDialog = true
                },
                shape = RoundedCornerShape(tokens.buttonCorner),
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.accent,
                    contentColor = tokens.onAccent
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("style_pack_ai_design_btn")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("让 AI 生成 / 优化样式并直接导入", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
        }

        Text("导入外部样式包（JSON v1 协议）", style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { filePickerLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                shape = RoundedCornerShape(tokens.buttonCorner),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (onRequestAiStyleDesign != null) tokens.surfaceElevated else tokens.accent,
                    contentColor = if (onRequestAiStyleDesign != null) tokens.textPrimary else tokens.onAccent
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                modifier = Modifier.weight(1f).testTag("style_pack_import_file_btn")
            ) {
                Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("导入 JSON 文件", maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    pasteJsonText = ""
                    showPasteDialog = true
                },
                shape = RoundedCornerShape(tokens.buttonCorner),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                modifier = Modifier.weight(1f).testTag("style_pack_paste_btn")
            ) {
                Text("粘贴 JSON", maxLines = 1)
            }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(
            onClick = {
                val template = StylePackManager.exportTemplateJson(activePack)
                clipboard.setText(AnnotatedString(template))
                onShowNotice("已复制样式包 JSON 模板到剪贴板，修改色值后即可导入")
            },
            shape = RoundedCornerShape(tokens.buttonCorner),
            modifier = Modifier.fillMaxWidth().testTag("style_pack_copy_template_btn")
        ) {
            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("复制当前样式包 JSON 模板（用于定制扩展）")
        }
    }

    if (showAiDesignDialog && onRequestAiStyleDesign != null) {
        val stylePresets = remember {
            listOf(
                "柔和护眼抹茶绿" to "设计一套柔和护眼的抹茶纸感主题（日间偏米白抹茶绿，夜间偏深苔藓暗绿），卡片圆角 18dp",
                "极简苹果玻璃白" to "设计一套极简通透的冷白玻璃质感主题（强调色用低饱和度靛蓝，夜间深空炭黑配柔和冰蓝）",
                "深海蓝调影院" to "设计一套适合影音播放的深海蓝调主题，高可读性低眩光，夜间接近纯黑深蓝",
                "优化当前样式" to "请先检查当前样式包的日夜配色与圆角，帮我优化文字对比度、卡片层次感和柔和圆角，直接覆盖优化"
            )
        }
        Dialog(onDismissRequest = { showAiDesignDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(tokens.dialogCorner))
                    .background(tokens.surface)
                    .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.dialogCorner))
                    .padding(18.dp)
                    .testTag("style_pack_ai_dialog")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = tokens.accent)
                    Text("AI 样式设计师", style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "描述你想要的配色、氛围或圆角质感，AI 会先读取当前样式包「${activePack.name}」，生成完整日/夜配色并自动导入生效。",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    stylePresets.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            pair.forEach { (label, idea) ->
                                FilterChip(
                                    selected = aiDesignIdea == idea,
                                    onClick = { aiDesignIdea = idea },
                                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = aiDesignIdea,
                    onValueChange = { aiDesignIdea = it },
                    placeholder = {
                        Text(
                            "例如：改成低饱和度奶茶暖灰风格，按钮更圆润，夜间模式不要太刺眼",
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("style_pack_ai_prompt_input")
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showAiDesignDialog = false },
                        modifier = Modifier.weight(1f)
                    ) { Text("取消") }
                    Button(
                        onClick = {
                            val req = aiDesignIdea.trim().ifEmpty {
                                "优化当前样式包的日/夜配色层次感、对比度与圆角细节"
                            }
                            val isOptimizeOnly = req.contains("优化当前")
                            val actionHint = if (isOptimizeOnly) "tweak_current" else "create_or_import"
                            val fullPrompt = "请先调用 manage_style_packs(action=inspect) 读取当前样式包「${activePack.name}」的完整色值与圆角，再按以下需求设计并直接调用 manage_style_packs(action=$actionHint) 导入并立即应用：\n$req"
                            showAiDesignDialog = false
                            onRequestAiStyleDesign(fullPrompt)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("style_pack_ai_submit_btn")
                    ) { Text("AI 生成并导入", fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }

    if (showPasteDialog) {
        Dialog(onDismissRequest = { showPasteDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(tokens.dialogCorner))
                    .background(tokens.surface)
                    .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.dialogCorner))
                    .padding(18.dp)
                    .testTag("style_pack_paste_dialog")
            ) {
                Text("粘贴样式包 JSON", style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "支持配置 light（日间）、dark（夜间）色值与 shapes 圆角，未填字段自动沿用默认值。",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = pasteJsonText,
                    onValueChange = { pasteJsonText = it },
                    placeholder = {
                        Text(
                            """{"name":"海盐薄荷","light":{"accent":"#0D9488"},"dark":{"accent":"#2DD4BF"}}""",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
                        )
                    },
                    minLines = 5,
                    maxLines = 10,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        color = tokens.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("style_pack_json_input")
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showPasteDialog = false },
                        modifier = Modifier.weight(1f)
                    ) { Text("取消") }
                    Button(
                        onClick = {
                            if (onImportStylePackJson(pasteJsonText)) {
                                showPasteDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        ),
                        modifier = Modifier.weight(1f).testTag("style_pack_confirm_import_btn")
                    ) { Text("导入并应用", fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}
