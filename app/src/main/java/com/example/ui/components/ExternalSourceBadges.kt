package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ExternalSourceOption
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SpotlightGold
import com.example.ui.theme.TextSecondary

/**
 * Distinct accent colors per `music-bridge` `sourceGroup` so users can tell lossless/cloud/video
 * sources apart at a glance.
 */
fun sourceGroupAccentColor(sourceGroup: String): Color = when (sourceGroup.trim().lowercase()) {
    "subsonic" -> Color(0xFF818CF8) // Indigo / blue-violet for OpenSubsonic lossless
    "hicn" -> Color(0xFF10B981)     // Emerald green for HiCN lossless
    "musicapi" -> Color(0xFFF59E0B) // Warm amber for aggregated music APIs
    "cloud" -> Color(0xFF38BDF8)    // Sky blue for Baidu Cloud Drive
    "bilibili" -> Color(0xFFFB7299) // Bilibili pink
    "youtube" -> Color(0xFFEF4444)  // YouTube red
    else -> Color(0xFF22D3EE)
}

/**
 * Compact colored source badge + optional lossless/quality tag (e.g. FLAC / HQ) + daily quota hint
 * for OpenSubsonic (`每日20首`). Shared across External Search and In-Player Replace Source sheet.
 */
@Composable
fun ExternalSourceBadgeStrip(
    sourceName: String,
    sourceGroup: String,
    quality: String? = null,
    showSubsonicQuotaHint: Boolean = true,
    modifier: Modifier = Modifier
) {
    val group = sourceGroup.trim().lowercase()
    val tint = sourceGroupAccentColor(group)
    val label = sourceName.trim().ifEmpty { "外部源" }
    val cleanQuality = quality?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(5.dp),
            color = tint.copy(alpha = 0.16f),
            border = BorderStroke(0.6.dp, tint.copy(alpha = 0.36f))
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }

        if (cleanQuality != null) {
            val isLossless = cleanQuality.contains("FLAC", ignoreCase = true) ||
                cleanQuality.contains("SQ", ignoreCase = true) ||
                cleanQuality.contains("HR", ignoreCase = true) ||
                cleanQuality.contains("ALAC", ignoreCase = true) ||
                cleanQuality.contains("无损")
            val qualityColor = if (isLossless) SpotlightGold else ElectricCyan
            Surface(
                shape = RoundedCornerShape(5.dp),
                color = qualityColor.copy(alpha = 0.16f),
                border = BorderStroke(0.6.dp, qualityColor.copy(alpha = 0.42f))
            ) {
                Text(
                    text = cleanQuality.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = qualityColor,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }

        if (showSubsonicQuotaHint && group == "subsonic") {
            Surface(
                shape = RoundedCornerShape(5.dp),
                color = tint.copy(alpha = 0.10f)
            ) {
                Text(
                    text = "限20首/日",
                    style = MaterialTheme.typography.labelSmall,
                    color = tint.copy(alpha = 0.90f),
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
    }
}

/**
 * Horizontal source-group filter tabs rendered directly from `availableSources`, with per-source
 * hit counts and a contextual daily-quota notice when OpenSubsonic is selected.
 */
@Composable
fun ExternalSourceFilterBar(
    sources: List<ExternalSourceOption>,
    selectedKey: String,
    onSelectSource: (String) -> Unit,
    frostedPalette: MusicOverlayPalette? = null,
    testTagPrefix: String = "external_source_tab",
    modifier: Modifier = Modifier
) {
    if (sources.size <= 1) return
    val tokens = KtvTheme.tokens
    val normalizedSelected = selectedKey.trim().lowercase().ifEmpty { "all" }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            sources.forEach { option ->
                val key = option.key.trim().lowercase()
                val isSelected = normalizedSelected == key
                val accent = if (key == "all") {
                    frostedPalette?.accent ?: tokens.accent
                } else {
                    sourceGroupAccentColor(key)
                }
                val bgColor = when {
                    isSelected -> accent.copy(alpha = if (frostedPalette != null) 0.24f else 0.18f)
                    frostedPalette != null -> frostedPalette.cardBg
                    else -> ObsidianSurface
                }
                val borderColor = when {
                    isSelected -> accent.copy(alpha = 0.65f)
                    frostedPalette != null -> frostedPalette.border
                    else -> ObsidianBorder
                }
                val textColor = when {
                    isSelected -> accent
                    frostedPalette != null -> frostedPalette.textSecondary
                    else -> TextSecondary
                }
                val countSuffix = option.count?.takeIf { it > 0 || key != "all" }?.let { " $it" }.orEmpty()
                val quotaSuffix = if (key == "subsonic") " · 20/日" else ""
                val chipShape = RoundedCornerShape(999.dp)

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(chipShape)
                        .clickable { onSelectSource(key) }
                        .testTag("${testTagPrefix}_$key"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .clip(chipShape)
                            .background(bgColor)
                            .border(0.8.dp, borderColor, chipShape)
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (key != "all") {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                        }
                        Text(
                            text = "${option.label}$countSuffix$quotaSuffix",
                            style = MaterialTheme.typography.labelMedium,
                            color = textColor,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (normalizedSelected == "subsonic") {
            val subTint = sourceGroupAccentColor("subsonic")
            val noticeShape = RoundedCornerShape(10.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(noticeShape)
                    .background(subTint.copy(alpha = if (frostedPalette != null) 0.14f else 0.10f))
                    .border(0.7.dp, subTint.copy(alpha = 0.32f), noticeShape)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .testTag("${testTagPrefix}_subsonic_quota_notice"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = subTint,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "OpenSubsonic 无损源每日限额 20 首下载，建议先试听确认版本后再点选入库",
                    style = MaterialTheme.typography.labelSmall,
                    color = frostedPalette?.textPrimary ?: subTint,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
