package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.MediaListSortOption
import com.example.data.model.MediaListSorter
import com.example.ui.theme.KtvTheme

private val RatingStarGold = Color(0xFFD97706)

/**
 * Compact pill sort selector with an accessible 48dp minimum touch target
 * and a themed Material 3 DropdownMenu for switching list sort order
 * (e.g., Rating / Name / Recent / Track Order).
 */
@Composable
fun MediaSortSelectorChip(
    selectedOption: MediaListSortOption,
    options: List<MediaListSortOption>,
    onSelectOption: (MediaListSortOption) -> Unit,
    defaultOrderLabel: String = "默认顺序",
    defaultOrderShortLabel: String = "默认",
    testTag: String = "media_sort_selector_btn",
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(999.dp))
                .clickable { expanded = true }
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(tokens.surfaceElevated.copy(alpha = 0.85f))
                    .border(tokens.borderWidth, tokens.border, RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Sort,
                    contentDescription = "切换排序方式",
                    tint = tokens.accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = selectedOption.chipLabel(defaultOrderShortLabel),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = tokens.textMuted,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(tokens.surface)
        ) {
            options.forEach { option ->
                val isSelected = option == selectedOption
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = option.menuLabel(defaultOrderLabel),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isSelected) tokens.accent else tokens.textPrimary,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "当前选中",
                                tint = tokens.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        expanded = false
                        onSelectOption(option)
                    },
                    modifier = Modifier.testTag("${testTag}_${option.name.lowercase()}")
                )
            }
        }
    }
}

/**
 * Subtle inline rating badge (e.g., "★ 8.6") shown only when Jellyfin reports
 * a positive CommunityRating / CriticRating.
 */
@Composable
fun MediaRatingBadge(
    rating: Double?,
    modifier: Modifier = Modifier
) {
    val formatted = MediaListSorter.formatRatingBadge(rating) ?: return
    val tokens = KtvTheme.tokens
    val badgeColor = if (tokens.isDark) Color(0xFFF59E0B) else RatingStarGold
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = badgeColor.copy(alpha = 0.13f),
        border = BorderStroke(0.6.dp, badgeColor.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = null,
                tint = badgeColor,
                modifier = Modifier.size(10.dp)
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = formatted,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}
