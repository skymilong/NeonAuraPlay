package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * Reactive theme color aliases backed by [LocalKtvTheme].
 * Every screen referencing these tokens automatically adapts to
 * Daylight (Light), Night (Dark), System mode, and imported JSON Style Packs.
 */
val ObsidianBg: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.background

val ObsidianSurface: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.surface

val ObsidianSurfaceElevated: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.surfaceElevated

val ObsidianSurfaceHighest: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.surfaceHighest

val ObsidianBorder: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.border

val NeonMagenta: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.accent

val NeonMagentaSoft: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.accentSoft

val NeonMagentaBright: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.accentBright

val ElectricCyan: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.secondary

val ElectricCyanSoft: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.secondarySoft

val SpotlightGold: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.tertiary

val SpotlightGoldSoft: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.tertiarySoft

val EmeraldReady: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.success

val ErrorCrimson: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.error

val TextPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.textPrimary

val TextSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.textSecondary

val TextMuted: Color
    @Composable @ReadOnlyComposable get() = LocalKtvTheme.current.textMuted
