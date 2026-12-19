package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

val LocalKtvTheme = staticCompositionLocalOf { StylePackManager.defaultDarkTokens }

object KtvTheme {
    val tokens: KtvThemeTokens
        @Composable @ReadOnlyComposable
        get() = LocalKtvTheme.current
}

@Composable
fun NeonKtvTheme(
    appearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.DARK,
    stylePackId: String = StylePackManager.DEFAULT_PACK_ID,
    customStylePacks: List<KtvStylePack> = emptyList(),
    styleVisualTuning: StyleVisualTuning = StyleVisualTuning(),
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (appearanceMode) {
        ThemeAppearanceMode.SYSTEM -> systemDark
        ThemeAppearanceMode.LIGHT -> false
        ThemeAppearanceMode.DARK -> true
    }

    val tokens = remember(stylePackId, customStylePacks, isDark, styleVisualTuning) {
        StylePackManager.resolveTokens(
            activePackId = stylePackId,
            customPacks = customStylePacks,
            isDark = isDark,
            tuning = styleVisualTuning
        )
    }

    val colorScheme = remember(tokens) {
        if (tokens.isDark) {
            darkColorScheme(
                primary = tokens.accent,
                onPrimary = tokens.onAccent,
                primaryContainer = tokens.accentSoft,
                onPrimaryContainer = tokens.accentBright,
                secondary = tokens.secondary,
                onSecondary = tokens.background,
                secondaryContainer = tokens.secondarySoft,
                onSecondaryContainer = tokens.secondary,
                tertiary = tokens.tertiary,
                onTertiary = tokens.background,
                tertiaryContainer = tokens.tertiarySoft,
                onTertiaryContainer = tokens.tertiary,
                background = tokens.background,
                onBackground = tokens.textPrimary,
                surface = tokens.surface,
                onSurface = tokens.textPrimary,
                surfaceVariant = tokens.surfaceElevated,
                onSurfaceVariant = tokens.textSecondary,
                surfaceContainerLowest = tokens.background,
                surfaceContainerLow = tokens.surface,
                surfaceContainer = tokens.surfaceElevated,
                surfaceContainerHigh = tokens.surfaceHighest,
                surfaceContainerHighest = tokens.surfaceHighest,
                outline = tokens.border,
                outlineVariant = tokens.border,
                error = tokens.error,
                onError = tokens.onAccent
            )
        } else {
            lightColorScheme(
                primary = tokens.accent,
                onPrimary = tokens.onAccent,
                primaryContainer = tokens.accentSoft,
                onPrimaryContainer = tokens.accentBright,
                secondary = tokens.secondary,
                onSecondary = tokens.onAccent,
                secondaryContainer = tokens.secondarySoft,
                onSecondaryContainer = tokens.secondary,
                tertiary = tokens.tertiary,
                onTertiary = tokens.onAccent,
                tertiaryContainer = tokens.tertiarySoft,
                onTertiaryContainer = tokens.tertiary,
                background = tokens.background,
                onBackground = tokens.textPrimary,
                surface = tokens.surface,
                onSurface = tokens.textPrimary,
                surfaceVariant = tokens.surfaceElevated,
                onSurfaceVariant = tokens.textSecondary,
                surfaceContainerLowest = tokens.surface,
                surfaceContainerLow = tokens.background,
                surfaceContainer = tokens.surfaceElevated,
                surfaceContainerHigh = tokens.surfaceHighest,
                surfaceContainerHighest = tokens.surfaceHighest,
                outline = tokens.border,
                outlineVariant = tokens.border,
                error = tokens.error,
                onError = tokens.onAccent
            )
        }
    }

    val shapes = remember(tokens) {
        Shapes(
            small = RoundedCornerShape(tokens.buttonCorner * 0.75f),
            medium = RoundedCornerShape(tokens.buttonCorner),
            large = RoundedCornerShape(tokens.cardCorner),
            extraLarge = RoundedCornerShape(tokens.dialogCorner)
        )
    }

    CompositionLocalProvider(LocalKtvTheme provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = shapes,
            content = content
        )
    }
}
