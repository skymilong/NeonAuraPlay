package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BackgroundStyleMode
import com.example.ui.theme.GradientDirection
import com.example.ui.theme.KtvStylePack
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.StylePackManager
import com.example.ui.theme.StyleVisualTuning
import com.example.ui.theme.ktvAppBackground
import kotlin.math.roundToInt

private data class CuratedColorSwatch(
    val label: String,
    val hex: String
)

private val CURATED_ACCENT_SWATCHES = listOf(
    CuratedColorSwatch("珊瑚红", "#E1344D"),
    CuratedColorSwatch("晴空蓝", "#2563EB"),
    CuratedColorSwatch("暖琥珀", "#D97706"),
    CuratedColorSwatch("翡翠绿", "#059669"),
    CuratedColorSwatch("星云紫", "#7C3AED"),
    CuratedColorSwatch("玫瑰粉", "#DB2777"),
    CuratedColorSwatch("冰湖青", "#0891B2"),
    CuratedColorSwatch("落日橘", "#EA580C")
)

private val CURATED_GRADIENT_SWATCHES = listOf(
    CuratedColorSwatch("海湾蓝", "#2563EB"),
    CuratedColorSwatch("极光青", "#06B6D4"),
    CuratedColorSwatch("暮色紫", "#7C3AED"),
    CuratedColorSwatch("晚霞玫", "#E11D48"),
    CuratedColorSwatch("暖夕金", "#D97706"),
    CuratedColorSwatch("松林翠", "#10B981"),
    CuratedColorSwatch("烟雾靛", "#4F46E5"),
    CuratedColorSwatch("暖陶棕", "#B45309")
)

/**
 * Interactive visual customizer allowing users to tune solid/gradient backgrounds,
 * accent colors, card/button corners, border thickness, and glass surface opacity
 * strictly inside contrast-safe and layout-safe bounds.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StyleVisualCustomizerSection(
    activePack: KtvStylePack,
    tuning: StyleVisualTuning,
    onUpdateTuning: (StyleVisualTuning) -> Unit,
    onResetTuning: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    var expanded by remember { mutableStateOf(tuning.hasAnyCustomization) }

    val previewTokens = remember(activePack, tokens.isDark, tuning) {
        StylePackManager.resolveTokens(
            pack = activePack,
            isDark = tokens.isDark,
            tuning = tuning
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.buttonCorner))
            .background(tokens.surfaceElevated.copy(alpha = 0.65f))
            .border(tokens.borderWidth, tokens.border, RoundedCornerShape(tokens.buttonCorner))
            .padding(12.dp)
            .testTag("style_visual_customizer_section")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 4.dp)
                .testTag("style_visual_customizer_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Tune,
                contentDescription = null,
                tint = tokens.accent,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "个性化视觉微调",
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (tuning.hasAnyCustomization) {
                        Text(
                            text = "已自定义",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.onAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(tokens.accent)
                                .padding(horizontal = 7.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = "纯色 / 渐变背景、主色调、圆角、描边与通透度（安全防崩坏范围）",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "收起视觉微调" else "展开视觉微调",
                tint = tokens.textSecondary
            )
        }

        if (expanded) {
            Spacer(Modifier.height(10.dp))

            // Live Mini Preview Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(previewTokens.cardCorner))
                    .ktvAppBackground(previewTokens)
                    .border(previewTokens.borderWidth, previewTokens.border, RoundedCornerShape(previewTokens.cardCorner))
                    .padding(12.dp)
                    .testTag("style_visual_preview")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(previewTokens.cardCorner))
                        .background(previewTokens.surface)
                        .border(previewTokens.borderWidth, previewTokens.border, RoundedCornerShape(previewTokens.cardCorner))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "实时效果预览 · ${tuning.backgroundMode.label}",
                            style = MaterialTheme.typography.labelLarge,
                            color = previewTokens.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "圆角 ${previewTokens.cardCorner.value.roundToInt()}dp · 描边 ${"%.1f".format(previewTokens.borderWidth.value)}dp · 通透 ${(previewTokens.surfaceOpacity * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = previewTokens.textSecondary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(previewTokens.buttonCorner))
                            .background(previewTokens.accent)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "按钮",
                            style = MaterialTheme.typography.labelSmall,
                            color = previewTokens.onAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 1. Background Fill Mode (Solid / Linear Gradient / Radial Glow / Aurora)
            Text("背景风格", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BackgroundStyleMode.entries.forEach { mode ->
                    FilterChip(
                        selected = tuning.backgroundMode == mode,
                        onClick = { onUpdateTuning(tuning.copy(backgroundMode = mode)) },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("style_bg_mode_${mode.name.lowercase()}")
                    )
                }
            }

            if (tuning.backgroundMode != BackgroundStyleMode.SOLID) {
                Spacer(Modifier.height(10.dp))
                Text("渐变主色氛围", style = MaterialTheme.typography.labelMedium, color = tokens.textSecondary)
                Spacer(Modifier.height(6.dp))
                ColorSwatchRow(
                    swatches = CURATED_GRADIENT_SWATCHES,
                    selectedHex = tuning.gradientTintHex,
                    followLabel = "跟随主色",
                    onSelectHex = { hex -> onUpdateTuning(tuning.copy(gradientTintHex = hex)) }
                )

                if (tuning.backgroundMode == BackgroundStyleMode.AURORA) {
                    Spacer(Modifier.height(8.dp))
                    Text("极光辅色氛围", style = MaterialTheme.typography.labelMedium, color = tokens.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    ColorSwatchRow(
                        swatches = CURATED_GRADIENT_SWATCHES,
                        selectedHex = tuning.gradientSecondaryHex,
                        followLabel = "跟随辅色",
                        onSelectHex = { hex -> onUpdateTuning(tuning.copy(gradientSecondaryHex = hex)) }
                    )
                }

                if (tuning.backgroundMode == BackgroundStyleMode.LINEAR_GRADIENT) {
                    Spacer(Modifier.height(8.dp))
                    Text("渐变方向", style = MaterialTheme.typography.labelMedium, color = tokens.textSecondary)
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GradientDirection.entries.forEach { dir ->
                            FilterChip(
                                selected = tuning.gradientDirection == dir,
                                onClick = { onUpdateTuning(tuning.copy(gradientDirection = dir)) },
                                label = { Text(dir.label) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                SafeTuningSliderRow(
                    label = "渐变氛围强度",
                    valueLabel = "${(tuning.gradientIntensity * 100).roundToInt()}%",
                    value = tuning.gradientIntensity,
                    valueRange = StyleVisualTuning.MIN_GRADIENT_INTENSITY..StyleVisualTuning.MAX_GRADIENT_INTENSITY,
                    onValueChange = { onUpdateTuning(tuning.copy(gradientIntensity = it)) }
                )
            }

            Spacer(Modifier.height(10.dp))

            // 2. Accent Color Override (Auto-contrast foreground)
            Text("强调主色调（自动保底文字对比度）", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
            Spacer(Modifier.height(6.dp))
            ColorSwatchRow(
                swatches = CURATED_ACCENT_SWATCHES,
                selectedHex = tuning.accentOverrideHex,
                followLabel = "跟随样式包",
                onSelectHex = { hex -> onUpdateTuning(tuning.copy(accentOverrideHex = hex)) }
            )

            Spacer(Modifier.height(10.dp))

            // 3. Safe Geometry & Glass Opacity Sliders
            val effectiveCardCorner = tuning.cardCornerDp ?: activePack.shapes.cardCornerDp
                .coerceIn(StyleVisualTuning.MIN_CARD_CORNER_DP, StyleVisualTuning.MAX_CARD_CORNER_DP)
            SafeTuningSliderRow(
                label = "卡片圆角",
                valueLabel = "${effectiveCardCorner.roundToInt()} dp",
                value = effectiveCardCorner,
                valueRange = StyleVisualTuning.MIN_CARD_CORNER_DP..StyleVisualTuning.MAX_CARD_CORNER_DP,
                onValueChange = { onUpdateTuning(tuning.copy(cardCornerDp = it.roundToInt().toFloat())) }
            )

            val effectiveButtonCorner = tuning.buttonCornerDp ?: activePack.shapes.buttonCornerDp
                .coerceIn(StyleVisualTuning.MIN_BUTTON_CORNER_DP, StyleVisualTuning.MAX_BUTTON_CORNER_DP)
            SafeTuningSliderRow(
                label = "按钮圆角",
                valueLabel = "${effectiveButtonCorner.roundToInt()} dp",
                value = effectiveButtonCorner,
                valueRange = StyleVisualTuning.MIN_BUTTON_CORNER_DP..StyleVisualTuning.MAX_BUTTON_CORNER_DP,
                onValueChange = { onUpdateTuning(tuning.copy(buttonCornerDp = it.roundToInt().toFloat())) }
            )

            val effectiveBorderWidth = tuning.borderWidthDp ?: activePack.shapes.borderWidthDp
                .coerceIn(StyleVisualTuning.MIN_BORDER_WIDTH_DP, StyleVisualTuning.MAX_BORDER_WIDTH_DP)
            SafeTuningSliderRow(
                label = "边框描边粗细",
                valueLabel = "${"%.1f".format(effectiveBorderWidth)} dp",
                value = effectiveBorderWidth,
                valueRange = StyleVisualTuning.MIN_BORDER_WIDTH_DP..StyleVisualTuning.MAX_BORDER_WIDTH_DP,
                onValueChange = {
                    val snapped = (it * 2f).roundToInt() / 2f
                    onUpdateTuning(tuning.copy(borderWidthDp = snapped))
                }
            )

            SafeTuningSliderRow(
                label = "卡片通透度（配合渐变背景更佳）",
                valueLabel = "${(tuning.surfaceOpacity * 100).roundToInt()}%",
                value = tuning.surfaceOpacity,
                valueRange = StyleVisualTuning.MIN_SURFACE_OPACITY..StyleVisualTuning.MAX_SURFACE_OPACITY,
                onValueChange = { onUpdateTuning(tuning.copy(surfaceOpacity = it)) }
            )

            if (tuning.hasAnyCustomization) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onResetTuning,
                        modifier = Modifier.testTag("style_visual_reset_btn")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("恢复样式包默认")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSwatchRow(
    swatches: List<CuratedColorSwatch>,
    selectedHex: String?,
    followLabel: String,
    onSelectHex: (String?) -> Unit
) {
    val tokens = KtvTheme.tokens
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        FilterChip(
            selected = selectedHex.isNullOrBlank(),
            onClick = { onSelectHex(null) },
            label = { Text(followLabel, style = MaterialTheme.typography.labelSmall) }
        )
        swatches.forEach { swatch ->
            val swatchColor = remember(swatch.hex) {
                StylePackManager.parseHexOrNull(swatch.hex) ?: tokens.accent
            }
            val selected = selectedHex.equals(swatch.hex, ignoreCase = true)
            val checkTint = remember(swatchColor) { StylePackManager.contrastingForegroundFor(swatchColor) }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) tokens.textPrimary else tokens.border,
                        shape = CircleShape
                    )
                    .semantics { contentDescription = "选择${swatch.label}" }
                    .clickable { onSelectHex(swatch.hex) },
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = checkTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SafeTuningSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val tokens = KtvTheme.tokens
    Column(modifier = Modifier.fillMaxWidth()) {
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
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = tokens.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
