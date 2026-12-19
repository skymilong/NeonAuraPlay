package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

enum class ThemeAppearanceMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("日间"),
    DARK("夜间")
}

enum class BackgroundStyleMode(val label: String, val shortDesc: String) {
    SOLID("纯色", "纯净克制底色"),
    LINEAR_GRADIENT("线性渐变", "柔和双色渐变"),
    RADIAL_GLOW("氛围光晕", "顶部柔光氛围"),
    AURORA("极光双辉", "双角极光柔彩");

    companion object {
        fun fromStorage(raw: String?): BackgroundStyleMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SOLID
    }
}

enum class GradientDirection(val label: String) {
    TOP_TO_BOTTOM("上→下"),
    DIAGONAL_TL_BR("左上→右下"),
    DIAGONAL_TR_BL("右上→左下"),
    LEFT_TO_RIGHT("左→右");

    companion object {
        fun fromStorage(raw: String?): GradientDirection =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: DIAGONAL_TL_BR
    }
}

/**
 * Safe, bounded per-user visual style tuning layered cleanly over any built-in or custom Style Pack.
 * All ranges are strictly clamped to prevent unreadable contrast, broken shapes, or layout collapse.
 */
@Immutable
data class StyleVisualTuning(
    val backgroundMode: BackgroundStyleMode = BackgroundStyleMode.SOLID,
    val gradientTintHex: String? = null,
    val gradientSecondaryHex: String? = null,
    val gradientDirection: GradientDirection = GradientDirection.DIAGONAL_TL_BR,
    val gradientIntensity: Float = DEFAULT_GRADIENT_INTENSITY,
    val surfaceOpacity: Float = DEFAULT_SURFACE_OPACITY,
    val accentOverrideHex: String? = null,
    val cardCornerDp: Float? = null,
    val buttonCornerDp: Float? = null,
    val borderWidthDp: Float? = null
) {
    fun normalized(): StyleVisualTuning = copy(
        gradientTintHex = gradientTintHex?.trim()?.takeIf { StylePackManager.parseHexOrNull(it) != null },
        gradientSecondaryHex = gradientSecondaryHex?.trim()?.takeIf { StylePackManager.parseHexOrNull(it) != null },
        gradientIntensity = gradientIntensity.coerceIn(MIN_GRADIENT_INTENSITY, MAX_GRADIENT_INTENSITY),
        surfaceOpacity = surfaceOpacity.coerceIn(MIN_SURFACE_OPACITY, MAX_SURFACE_OPACITY),
        accentOverrideHex = accentOverrideHex?.trim()?.takeIf { StylePackManager.parseHexOrNull(it) != null },
        cardCornerDp = cardCornerDp?.coerceIn(MIN_CARD_CORNER_DP, MAX_CARD_CORNER_DP),
        buttonCornerDp = buttonCornerDp?.coerceIn(MIN_BUTTON_CORNER_DP, MAX_BUTTON_CORNER_DP),
        borderWidthDp = borderWidthDp?.coerceIn(MIN_BORDER_WIDTH_DP, MAX_BORDER_WIDTH_DP)
    )

    val hasAnyCustomization: Boolean
        get() = backgroundMode != BackgroundStyleMode.SOLID ||
            !gradientTintHex.isNullOrBlank() ||
            !gradientSecondaryHex.isNullOrBlank() ||
            gradientDirection != GradientDirection.DIAGONAL_TL_BR ||
            kotlin.math.abs(gradientIntensity - DEFAULT_GRADIENT_INTENSITY) > 0.01f ||
            kotlin.math.abs(surfaceOpacity - DEFAULT_SURFACE_OPACITY) > 0.01f ||
            !accentOverrideHex.isNullOrBlank() ||
            cardCornerDp != null ||
            buttonCornerDp != null ||
            borderWidthDp != null

    fun toJsonString(): String {
        val safe = normalized()
        if (!safe.hasAnyCustomization) return ""
        return JSONObject().apply {
            put("backgroundMode", safe.backgroundMode.name)
            safe.gradientTintHex?.let { put("gradientTintHex", it) }
            safe.gradientSecondaryHex?.let { put("gradientSecondaryHex", it) }
            put("gradientDirection", safe.gradientDirection.name)
            put("gradientIntensity", safe.gradientIntensity.toDouble())
            put("surfaceOpacity", safe.surfaceOpacity.toDouble())
            safe.accentOverrideHex?.let { put("accentOverrideHex", it) }
            safe.cardCornerDp?.let { put("cardCornerDp", it.toDouble()) }
            safe.buttonCornerDp?.let { put("buttonCornerDp", it.toDouble()) }
            safe.borderWidthDp?.let { put("borderWidthDp", it.toDouble()) }
        }.toString()
    }

    companion object {
        const val MIN_GRADIENT_INTENSITY = 0.08f
        const val MAX_GRADIENT_INTENSITY = 0.46f
        const val DEFAULT_GRADIENT_INTENSITY = 0.26f

        const val MIN_SURFACE_OPACITY = 0.76f
        const val MAX_SURFACE_OPACITY = 1.0f
        const val DEFAULT_SURFACE_OPACITY = 1.0f

        const val MIN_CARD_CORNER_DP = 4f
        const val MAX_CARD_CORNER_DP = 24f

        const val MIN_BUTTON_CORNER_DP = 6f
        const val MAX_BUTTON_CORNER_DP = 24f

        const val MIN_BORDER_WIDTH_DP = 0f
        const val MAX_BORDER_WIDTH_DP = 2f

        fun fromJson(raw: String?): StyleVisualTuning {
            if (raw.isNullOrBlank()) return StyleVisualTuning()
            return runCatching {
                val obj = JSONObject(raw)
                StyleVisualTuning(
                    backgroundMode = BackgroundStyleMode.fromStorage(obj.optString("backgroundMode", "")),
                    gradientTintHex = obj.optString("gradientTintHex", "").takeIf { it.isNotBlank() },
                    gradientSecondaryHex = obj.optString("gradientSecondaryHex", "").takeIf { it.isNotBlank() },
                    gradientDirection = GradientDirection.fromStorage(obj.optString("gradientDirection", "")),
                    gradientIntensity = obj.optDouble("gradientIntensity", DEFAULT_GRADIENT_INTENSITY.toDouble()).toFloat(),
                    surfaceOpacity = obj.optDouble("surfaceOpacity", DEFAULT_SURFACE_OPACITY.toDouble()).toFloat(),
                    accentOverrideHex = obj.optString("accentOverrideHex", "").takeIf { it.isNotBlank() },
                    cardCornerDp = if (obj.has("cardCornerDp") && !obj.isNull("cardCornerDp")) {
                        obj.optDouble("cardCornerDp").toFloat()
                    } else null,
                    buttonCornerDp = if (obj.has("buttonCornerDp") && !obj.isNull("buttonCornerDp")) {
                        obj.optDouble("buttonCornerDp").toFloat()
                    } else null,
                    borderWidthDp = if (obj.has("borderWidthDp") && !obj.isNull("borderWidthDp")) {
                        obj.optDouble("borderWidthDp").toFloat()
                    } else null
                ).normalized()
            }.getOrDefault(StyleVisualTuning())
        }
    }
}

/**
 * Draws the active solid or safe ambient gradient background using DrawScope size so it adapts cleanly
 * to portrait, landscape, foldables, and tablets without hardcoded screen dimensions.
 */
fun Modifier.ktvAppBackground(tokens: KtvThemeTokens): Modifier = drawBehind {
    drawRect(color = tokens.background)
    when (tokens.backgroundMode) {
        BackgroundStyleMode.SOLID -> Unit
        BackgroundStyleMode.LINEAR_GRADIENT -> {
            val (start, end) = when (tokens.gradientDirection) {
                GradientDirection.TOP_TO_BOTTOM -> Offset(size.width * 0.5f, 0f) to Offset(size.width * 0.5f, size.height)
                GradientDirection.DIAGONAL_TL_BR -> Offset(0f, 0f) to Offset(size.width, size.height)
                GradientDirection.DIAGONAL_TR_BL -> Offset(size.width, 0f) to Offset(0f, size.height)
                GradientDirection.LEFT_TO_RIGHT -> Offset(0f, size.height * 0.5f) to Offset(size.width, size.height * 0.5f)
            }
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        tokens.backgroundGradientStart,
                        tokens.backgroundGradientMid,
                        tokens.backgroundGradientEnd
                    ),
                    start = start,
                    end = end
                )
            )
        }
        BackgroundStyleMode.RADIAL_GLOW -> {
            val radius = maxOf(size.width, size.height) * 0.92f
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        tokens.backgroundGradientStart,
                        tokens.backgroundGradientMid,
                        tokens.background.copy(alpha = 0f)
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.08f),
                    radius = radius.coerceAtLeast(1f)
                )
            )
        }
        BackgroundStyleMode.AURORA -> {
            val radiusPrimary = maxOf(size.width, size.height) * 0.85f
            val radiusSecondary = maxOf(size.width, size.height) * 0.78f
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        tokens.backgroundGradientStart,
                        tokens.background.copy(alpha = 0f)
                    ),
                    center = Offset(size.width * 0.14f, size.height * 0.10f),
                    radius = radiusPrimary.coerceAtLeast(1f)
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        tokens.backgroundGradientEnd,
                        tokens.background.copy(alpha = 0f)
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.86f),
                    radius = radiusSecondary.coerceAtLeast(1f)
                )
            )
        }
    }
}

/**
 * Serializable color palette override block for either Light or Dark mode inside a Style Pack.
 * Any omitted/null hex field falls back cleanly to the default Light or Dark tokens.
 */
data class StylePackPalette(
    val background: String? = null,
    val surface: String? = null,
    val surfaceElevated: String? = null,
    val surfaceHighest: String? = null,
    val border: String? = null,
    val accent: String? = null,
    val accentSoft: String? = null,
    val accentBright: String? = null,
    val onAccent: String? = null,
    val secondary: String? = null,
    val secondarySoft: String? = null,
    val tertiary: String? = null,
    val tertiarySoft: String? = null,
    val success: String? = null,
    val error: String? = null,
    val textPrimary: String? = null,
    val textSecondary: String? = null,
    val textMuted: String? = null,
    val chatUserBubble: String? = null,
    val chatUserText: String? = null,
    val chatComposerBg: String? = null
)

data class StylePackShapes(
    val cardCornerDp: Float = 16f,
    val buttonCornerDp: Float = 12f,
    val inputCornerDp: Float = 24f,
    val dialogCornerDp: Float = 22f,
    val borderWidthDp: Float = 1f
)

/**
 * Versioned, extensible NeonKTV Style Pack descriptor.
 * Designed so users and theme authors can import/export JSON style packs covering
 * both Daylight (Light) and Night (Dark) palettes as well as corner geometry.
 */
data class KtvStylePack(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val id: String,
    val name: String,
    val author: String = "NeonAuraPlay",
    val description: String = "",
    val isBuiltIn: Boolean = false,
    val light: StylePackPalette = StylePackPalette(),
    val dark: StylePackPalette = StylePackPalette(),
    val shapes: StylePackShapes = StylePackShapes()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

/**
 * Resolved runtime design tokens injected via [LocalKtvTheme].
 */
@Immutable
data class KtvThemeTokens(
    val isDark: Boolean,
    val packId: String,
    val packName: String,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHighest: Color,
    val border: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentBright: Color,
    val onAccent: Color,
    val secondary: Color,
    val secondarySoft: Color,
    val tertiary: Color,
    val tertiarySoft: Color,
    val success: Color,
    val error: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val chatUserBubble: Color,
    val chatUserText: Color,
    val chatComposerBg: Color,
    val cardCorner: Dp,
    val buttonCorner: Dp,
    val inputCorner: Dp,
    val dialogCorner: Dp,
    val borderWidth: Dp,
    val backgroundMode: BackgroundStyleMode = BackgroundStyleMode.SOLID,
    val backgroundGradientStart: Color = background,
    val backgroundGradientMid: Color = background,
    val backgroundGradientEnd: Color = background,
    val gradientDirection: GradientDirection = GradientDirection.DIAGONAL_TL_BR,
    val gradientIntensity: Float = StyleVisualTuning.DEFAULT_GRADIENT_INTENSITY,
    val surfaceOpacity: Float = StyleVisualTuning.DEFAULT_SURFACE_OPACITY
)

object StylePackManager {

    const val DEFAULT_PACK_ID = "studio_default"

    val defaultLightTokens = KtvThemeTokens(
        isDark = false,
        packId = DEFAULT_PACK_ID,
        packName = "极简雅致",
        background = Color(0xFFF6F7FA),
        surface = Color(0xFFFFFFFF),
        surfaceElevated = Color(0xFFEEF1F6),
        surfaceHighest = Color(0xFFE3E7F0),
        border = Color(0xFFE2E6EE),
        accent = Color(0xFFE1344D),
        accentSoft = Color(0xFFFDECEF),
        accentBright = Color(0xFFC81E39),
        onAccent = Color(0xFFFFFFFF),
        secondary = Color(0xFF0284C7),
        secondarySoft = Color(0xFFE0F2FE),
        tertiary = Color(0xFFC77D16),
        tertiarySoft = Color(0xFFFEF3C7),
        success = Color(0xFF0F9F6E),
        error = Color(0xFFDC2626),
        textPrimary = Color(0xFF141821),
        textSecondary = Color(0xFF566074),
        textMuted = Color(0xFF8791A5),
        chatUserBubble = Color(0xFF1F2430),
        chatUserText = Color(0xFFFFFFFF),
        chatComposerBg = Color(0xFFFFFFFF),
        cardCorner = 16.dp,
        buttonCorner = 12.dp,
        inputCorner = 24.dp,
        dialogCorner = 22.dp,
        borderWidth = 1.dp
    )

    val defaultDarkTokens = KtvThemeTokens(
        isDark = true,
        packId = DEFAULT_PACK_ID,
        packName = "极简雅致",
        background = Color(0xFF0F1116),
        surface = Color(0xFF171A21),
        surfaceElevated = Color(0xFF20242E),
        surfaceHighest = Color(0xFF2A303D),
        border = Color(0xFF282D3A),
        accent = Color(0xFFF43F5E),
        accentSoft = Color(0xFF2C171E),
        accentBright = Color(0xFFFB7185),
        onAccent = Color(0xFFFFFFFF),
        secondary = Color(0xFF38BDF8),
        secondarySoft = Color(0xFF122736),
        tertiary = Color(0xFFEAB308),
        tertiarySoft = Color(0xFF2D2411),
        success = Color(0xFF34D399),
        error = Color(0xFFF87171),
        textPrimary = Color(0xFFF3F5F8),
        textSecondary = Color(0xFF9CA5B8),
        textMuted = Color(0xFF687185),
        chatUserBubble = Color(0xFF252A36),
        chatUserText = Color(0xFFF5F7FA),
        chatComposerBg = Color(0xFF1B1F28),
        cardCorner = 16.dp,
        buttonCorner = 12.dp,
        inputCorner = 24.dp,
        dialogCorner = 22.dp,
        borderWidth = 1.dp
    )

    val builtInPacks: List<KtvStylePack> = listOf(
        KtvStylePack(
            id = DEFAULT_PACK_ID,
            name = "极简雅致",
            author = "NeonAuraPlay",
            description = "柔和炭黑夜间与纯净雅白日间，低噪中性分割线与克制珊瑚红主色。",
            isBuiltIn = true,
            light = StylePackPalette(
                background = "#F6F7FA",
                surface = "#FFFFFF",
                surfaceElevated = "#EEF1F6",
                surfaceHighest = "#E3E7F0",
                border = "#E2E6EE",
                accent = "#E1344D",
                accentSoft = "#FDECEF",
                accentBright = "#C81E39",
                onAccent = "#FFFFFF",
                secondary = "#0284C7",
                secondarySoft = "#E0F2FE",
                chatUserBubble = "#1F2430",
                chatUserText = "#FFFFFF",
                chatComposerBg = "#FFFFFF"
            ),
            dark = StylePackPalette(
                background = "#0F1116",
                surface = "#171A21",
                surfaceElevated = "#20242E",
                surfaceHighest = "#2A303D",
                border = "#282D3A",
                accent = "#F43F5E",
                accentSoft = "#2C171E",
                accentBright = "#FB7185",
                onAccent = "#FFFFFF",
                secondary = "#38BDF8",
                secondarySoft = "#122736",
                chatUserBubble = "#252A36",
                chatUserText = "#F5F7FA",
                chatComposerBg = "#1B1F28"
            ),
            shapes = StylePackShapes(cardCornerDp = 16f, buttonCornerDp = 12f, inputCornerDp = 24f)
        ),
        KtvStylePack(
            id = "modern_indigo",
            name = "现代对话蓝",
            author = "NeonAuraPlay",
            description = "现代 AI 工作台风格，清爽蓝灰层次与专注对话阅读感。",
            isBuiltIn = true,
            light = StylePackPalette(
                background = "#F8FAFC",
                surface = "#FFFFFF",
                surfaceElevated = "#F1F5F9",
                surfaceHighest = "#E2E8F0",
                border = "#E2E8F0",
                accent = "#2563EB",
                accentSoft = "#EFF6FF",
                accentBright = "#1D4ED8",
                onAccent = "#FFFFFF",
                secondary = "#0891B2",
                secondarySoft = "#ECFEFF",
                chatUserBubble = "#2563EB",
                chatUserText = "#FFFFFF",
                chatComposerBg = "#FFFFFF"
            ),
            dark = StylePackPalette(
                background = "#0D1117",
                surface = "#161B22",
                surfaceElevated = "#1F2630",
                surfaceHighest = "#2B3442",
                border = "#293240",
                accent = "#3B82F6",
                accentSoft = "#172540",
                accentBright = "#60A5FA",
                onAccent = "#FFFFFF",
                secondary = "#22D3EE",
                secondarySoft = "#102C36",
                chatUserBubble = "#1E3A5F",
                chatUserText = "#F8FAFC",
                chatComposerBg = "#161B22"
            ),
            shapes = StylePackShapes(cardCornerDp = 14f, buttonCornerDp = 10f, inputCornerDp = 26f)
        ),
        KtvStylePack(
            id = "warm_atelier",
            name = "暖调纸墨",
            author = "NeonAuraPlay",
            description = "护眼暖白纸感日间与深咖夜间，适合长时间音乐与点歌浏览。",
            isBuiltIn = true,
            light = StylePackPalette(
                background = "#FAF7F2",
                surface = "#FFFFFF",
                surfaceElevated = "#F2ECE3",
                surfaceHighest = "#E6DDD0",
                border = "#E6DFD5",
                accent = "#C26D22",
                accentSoft = "#FDF2E6",
                accentBright = "#9E5313",
                onAccent = "#FFFFFF",
                secondary = "#2F7D6D",
                secondarySoft = "#E6F4F0",
                textPrimary = "#1E1A16",
                textSecondary = "#635A50",
                textMuted = "#948A7E",
                chatUserBubble = "#2A241E",
                chatUserText = "#FAF7F2",
                chatComposerBg = "#FFFFFF"
            ),
            dark = StylePackPalette(
                background = "#141210",
                surface = "#1D1A17",
                surfaceElevated = "#27231E",
                surfaceHighest = "#332D27",
                border = "#312B25",
                accent = "#E69B42",
                accentSoft = "#2F2316",
                accentBright = "#F5BA6B",
                onAccent = "#141210",
                secondary = "#5CC8B0",
                secondarySoft = "#142B26",
                textPrimary = "#F6F1EA",
                textSecondary = "#ABA195",
                textMuted = "#756C62",
                chatUserBubble = "#2D2721",
                chatUserText = "#F6F1EA",
                chatComposerBg = "#1D1A17"
            ),
            shapes = StylePackShapes(cardCornerDp = 18f, buttonCornerDp = 14f, inputCornerDp = 24f)
        )
    )

    fun allAvailablePacks(customPacks: List<KtvStylePack>): List<KtvStylePack> {
        val byId = LinkedHashMap<String, KtvStylePack>()
        builtInPacks.forEach { byId[it.id] = it }
        customPacks.forEach { byId[it.id] = it.copy(isBuiltIn = false) }
        return byId.values.toList()
    }

    fun resolveTokens(
        activePackId: String,
        customPacks: List<KtvStylePack>,
        isDark: Boolean,
        tuning: StyleVisualTuning = StyleVisualTuning()
    ): KtvThemeTokens {
        val pack = allAvailablePacks(customPacks).firstOrNull { it.id == activePackId }
            ?: builtInPacks.first()
        return resolveTokens(pack, isDark, tuning)
    }

    fun resolveTokens(
        pack: KtvStylePack,
        isDark: Boolean,
        tuning: StyleVisualTuning = StyleVisualTuning()
    ): KtvThemeTokens {
        val base = if (isDark) defaultDarkTokens else defaultLightTokens
        val p = if (isDark) pack.dark else pack.light
        val shapes = pack.shapes
        val safeTuning = tuning.normalized()

        val bg = parseHexOrNull(p.background) ?: base.background
        val rawSurface = parseHexOrNull(p.surface) ?: base.surface
        val rawSurfaceElevated = parseHexOrNull(p.surfaceElevated) ?: base.surfaceElevated
        val rawSurfaceHighest = parseHexOrNull(p.surfaceHighest) ?: base.surfaceHighest

        val customAccent = parseHexOrNull(safeTuning.accentOverrideHex)
        val resolvedAccent = customAccent ?: parseHexOrNull(p.accent) ?: base.accent
        val resolvedOnAccent = if (customAccent != null) {
            contrastingForegroundFor(customAccent)
        } else {
            parseHexOrNull(p.onAccent) ?: base.onAccent
        }
        val resolvedAccentSoft = if (customAccent != null) {
            lerp(bg, customAccent, if (isDark) 0.22f else 0.13f)
        } else {
            parseHexOrNull(p.accentSoft) ?: base.accentSoft
        }
        val resolvedAccentBright = if (customAccent != null) {
            lerp(customAccent, if (isDark) Color.White else Color.Black, 0.20f)
        } else {
            parseHexOrNull(p.accentBright) ?: base.accentBright
        }

        val resolvedSecondary = parseHexOrNull(p.secondary) ?: base.secondary
        val effectiveSurfaceAlpha = safeTuning.surfaceOpacity.coerceIn(
            StyleVisualTuning.MIN_SURFACE_OPACITY,
            StyleVisualTuning.MAX_SURFACE_OPACITY
        )
        val surface = if (effectiveSurfaceAlpha < 0.995f) rawSurface.copy(alpha = effectiveSurfaceAlpha) else rawSurface
        val surfaceElevated = if (effectiveSurfaceAlpha < 0.995f) {
            rawSurfaceElevated.copy(alpha = (effectiveSurfaceAlpha + 0.04f).coerceAtMost(1f))
        } else {
            rawSurfaceElevated
        }

        val primaryTint = parseHexOrNull(safeTuning.gradientTintHex) ?: resolvedAccent
        val secondaryTint = parseHexOrNull(safeTuning.gradientSecondaryHex) ?: resolvedSecondary
        // Dampen blend ratio in Light mode so dark typography always keeps comfortable contrast
        val safeBlend = safeTuning.gradientIntensity * (if (isDark) 1.0f else 0.52f)
        val gradStart = when (safeTuning.backgroundMode) {
            BackgroundStyleMode.SOLID -> bg
            BackgroundStyleMode.LINEAR_GRADIENT -> lerp(bg, primaryTint, safeBlend)
            BackgroundStyleMode.RADIAL_GLOW -> lerp(bg, primaryTint, (safeBlend * 1.15f).coerceAtMost(0.55f))
            BackgroundStyleMode.AURORA -> lerp(bg, primaryTint, (safeBlend * 1.10f).coerceAtMost(0.52f))
        }
        val gradMid = when (safeTuning.backgroundMode) {
            BackgroundStyleMode.SOLID -> bg
            BackgroundStyleMode.LINEAR_GRADIENT -> lerp(bg, primaryTint, safeBlend * 0.42f)
            BackgroundStyleMode.RADIAL_GLOW -> lerp(bg, primaryTint, safeBlend * 0.35f)
            BackgroundStyleMode.AURORA -> bg
        }
        val gradEnd = when (safeTuning.backgroundMode) {
            BackgroundStyleMode.SOLID -> bg
            BackgroundStyleMode.LINEAR_GRADIENT -> lerp(bg, secondaryTint, safeBlend * 0.65f)
            BackgroundStyleMode.RADIAL_GLOW -> bg
            BackgroundStyleMode.AURORA -> lerp(bg, secondaryTint, (safeBlend * 1.0f).coerceAtMost(0.48f))
        }

        val resolvedCardCorner = (safeTuning.cardCornerDp ?: shapes.cardCornerDp)
            .coerceIn(StyleVisualTuning.MIN_CARD_CORNER_DP, StyleVisualTuning.MAX_CARD_CORNER_DP)
        val resolvedButtonCorner = (safeTuning.buttonCornerDp ?: shapes.buttonCornerDp)
            .coerceIn(StyleVisualTuning.MIN_BUTTON_CORNER_DP, StyleVisualTuning.MAX_BUTTON_CORNER_DP)
        val resolvedBorderWidth = (safeTuning.borderWidthDp ?: shapes.borderWidthDp)
            .coerceIn(StyleVisualTuning.MIN_BORDER_WIDTH_DP, StyleVisualTuning.MAX_BORDER_WIDTH_DP)

        return KtvThemeTokens(
            isDark = isDark,
            packId = pack.id,
            packName = pack.name,
            background = bg,
            surface = surface,
            surfaceElevated = surfaceElevated,
            surfaceHighest = rawSurfaceHighest,
            border = parseHexOrNull(p.border) ?: base.border,
            accent = resolvedAccent,
            accentSoft = resolvedAccentSoft,
            accentBright = resolvedAccentBright,
            onAccent = resolvedOnAccent,
            secondary = resolvedSecondary,
            secondarySoft = parseHexOrNull(p.secondarySoft) ?: base.secondarySoft,
            tertiary = parseHexOrNull(p.tertiary) ?: base.tertiary,
            tertiarySoft = parseHexOrNull(p.tertiarySoft) ?: base.tertiarySoft,
            success = parseHexOrNull(p.success) ?: base.success,
            error = parseHexOrNull(p.error) ?: base.error,
            textPrimary = parseHexOrNull(p.textPrimary) ?: base.textPrimary,
            textSecondary = parseHexOrNull(p.textSecondary) ?: base.textSecondary,
            textMuted = parseHexOrNull(p.textMuted) ?: base.textMuted,
            chatUserBubble = parseHexOrNull(p.chatUserBubble) ?: base.chatUserBubble,
            chatUserText = parseHexOrNull(p.chatUserText) ?: base.chatUserText,
            chatComposerBg = parseHexOrNull(p.chatComposerBg) ?: base.chatComposerBg,
            cardCorner = resolvedCardCorner.dp,
            buttonCorner = resolvedButtonCorner.dp,
            inputCorner = shapes.inputCornerDp.coerceIn(8f, 32f).dp,
            dialogCorner = shapes.dialogCornerDp.coerceIn(8f, 32f).dp,
            borderWidth = resolvedBorderWidth.dp,
            backgroundMode = safeTuning.backgroundMode,
            backgroundGradientStart = gradStart,
            backgroundGradientMid = gradMid,
            backgroundGradientEnd = gradEnd,
            gradientDirection = safeTuning.gradientDirection,
            gradientIntensity = safeTuning.gradientIntensity,
            surfaceOpacity = effectiveSurfaceAlpha
        )
    }

    fun contrastingForegroundFor(bgColor: Color): Color =
        if (bgColor.luminance() > 0.48f) Color(0xFF141821) else Color(0xFFFFFFFF)

    fun parseHexOrNull(raw: String?): Color? {
        if (raw.isNullOrBlank()) return null
        val hex = raw.trim().removePrefix("#")
        val value = when (hex.length) {
            6 -> hex.toLongOrNull(16)?.let { 0xFF000000L or it }
            8 -> hex.toLongOrNull(16)
            else -> null
        } ?: return null
        return Color(value)
    }

    /**
     * Parses a user-imported NeonKTV Style Pack JSON string into a validated [KtvStylePack].
     */
    fun parseStylePackJson(jsonText: String): Result<KtvStylePack> = runCatching {
        val trimmed = stripOptionalCodeFence(jsonText)
        require(trimmed.startsWith("{")) { "样式包内容必须是有效的 JSON 对象" }
        val root = JSONObject(trimmed)
        val schemaVersion = root.optInt("schemaVersion", KtvStylePack.CURRENT_SCHEMA_VERSION)
        val rawName = root.optString("name", "").trim()
        require(rawName.isNotEmpty()) { "样式包缺少必填字段 name（主题名称）" }

        val rawId = root.optString("id", "").trim()
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(40)
            .ifEmpty { "custom_${System.currentTimeMillis()}" }
        val safeId = if (builtInPacks.any { it.id == rawId }) "custom_$rawId" else rawId

        val lightObj = root.optJSONObject("light")
        val darkObj = root.optJSONObject("dark")
        val shapesObj = root.optJSONObject("shapes")

        require(lightObj != null || darkObj != null || shapesObj != null) {
            "样式包至少需要包含 light、dark 或 shapes 配置节点之一"
        }

        val lightPalette = parsePalette(lightObj)
        val darkPalette = parsePalette(darkObj)
        val shapes = parseShapes(shapesObj)

        KtvStylePack(
            schemaVersion = schemaVersion,
            id = safeId,
            name = rawName.take(28),
            author = root.optString("author", "自定义作者").trim().ifEmpty { "自定义作者" }.take(28),
            description = root.optString("description", "").trim().take(120),
            isBuiltIn = false,
            light = lightPalette,
            dark = darkPalette,
            shapes = shapes
        )
    }

    /**
     * Exports a complete JSON representation of any built-in or custom [KtvStylePack]
     * so users or the AI assistant can inspect exact tokens before generating or tweaking styles.
     */
    fun exportPackJson(pack: KtvStylePack): String = toJsonObject(pack).toString(2)

    /**
     * Merges partial AI/user overrides (`name`, `description`, `author`, `light`, `dark`, `shapes`)
     * onto an existing [base] style pack, validating every hex color and clamping shape radii.
     */
    fun mergeStylePackPatch(
        base: KtvStylePack,
        patch: JSONObject,
        preferKeepCustomId: Boolean = true
    ): Result<KtvStylePack> = runCatching {
        val lightPatchObj = patch.optJSONObject("light")
        val darkPatchObj = patch.optJSONObject("dark")
        val shapesPatchObj = patch.optJSONObject("shapes")
        val hasNameOrDesc = patch.optString("name", "").isNotBlank() ||
            patch.optString("description", "").isNotBlank()
        require(lightPatchObj != null || darkPatchObj != null || shapesPatchObj != null || hasNameOrDesc) {
            "请至少提供 light、dark 或 shapes 中的任意样式调整参数"
        }

        val lightOverride = parsePalette(lightPatchObj)
        val darkOverride = parsePalette(darkPatchObj)

        fun mergePalette(orig: StylePackPalette, over: StylePackPalette): StylePackPalette =
            StylePackPalette(
                background = over.background ?: orig.background,
                surface = over.surface ?: orig.surface,
                surfaceElevated = over.surfaceElevated ?: orig.surfaceElevated,
                surfaceHighest = over.surfaceHighest ?: orig.surfaceHighest,
                border = over.border ?: orig.border,
                accent = over.accent ?: orig.accent,
                accentSoft = over.accentSoft ?: orig.accentSoft,
                accentBright = over.accentBright ?: orig.accentBright,
                onAccent = over.onAccent ?: orig.onAccent,
                secondary = over.secondary ?: orig.secondary,
                secondarySoft = over.secondarySoft ?: orig.secondarySoft,
                tertiary = over.tertiary ?: orig.tertiary,
                tertiarySoft = over.tertiarySoft ?: orig.tertiarySoft,
                success = over.success ?: orig.success,
                error = over.error ?: orig.error,
                textPrimary = over.textPrimary ?: orig.textPrimary,
                textSecondary = over.textSecondary ?: orig.textSecondary,
                textMuted = over.textMuted ?: orig.textMuted,
                chatUserBubble = over.chatUserBubble ?: orig.chatUserBubble,
                chatUserText = over.chatUserText ?: orig.chatUserText,
                chatComposerBg = over.chatComposerBg ?: orig.chatComposerBg
            )

        val mergedShapes = if (shapesPatchObj == null) {
            base.shapes
        } else {
            StylePackShapes(
                cardCornerDp = if (shapesPatchObj.has("cardCornerDp")) {
                    shapesPatchObj.optDouble("cardCornerDp", base.shapes.cardCornerDp.toDouble()).toFloat().coerceIn(4f, 28f)
                } else base.shapes.cardCornerDp,
                buttonCornerDp = if (shapesPatchObj.has("buttonCornerDp")) {
                    shapesPatchObj.optDouble("buttonCornerDp", base.shapes.buttonCornerDp.toDouble()).toFloat().coerceIn(4f, 28f)
                } else base.shapes.buttonCornerDp,
                inputCornerDp = if (shapesPatchObj.has("inputCornerDp")) {
                    shapesPatchObj.optDouble("inputCornerDp", base.shapes.inputCornerDp.toDouble()).toFloat().coerceIn(8f, 32f)
                } else base.shapes.inputCornerDp,
                dialogCornerDp = if (shapesPatchObj.has("dialogCornerDp")) {
                    shapesPatchObj.optDouble("dialogCornerDp", base.shapes.dialogCornerDp.toDouble()).toFloat().coerceIn(8f, 32f)
                } else base.shapes.dialogCornerDp,
                borderWidthDp = if (shapesPatchObj.has("borderWidthDp")) {
                    shapesPatchObj.optDouble("borderWidthDp", base.shapes.borderWidthDp.toDouble()).toFloat().coerceIn(0f, 2f)
                } else base.shapes.borderWidthDp
            )
        }

        val resolvedName = patch.optString("name", "").trim()
            .ifEmpty {
                if (!base.isBuiltIn && preferKeepCustomId) base.name else "${base.name} · AI 优化"
            }
            .take(28)

        val resolvedDescription = patch.optString("description", "").trim()
            .ifEmpty {
                base.description.ifBlank { "由 AI 定制生成的主题样式包" }
            }
            .take(120)

        val resolvedAuthor = patch.optString("author", "").trim()
            .ifEmpty {
                if (!base.isBuiltIn && base.author.isNotBlank()) base.author else "AI 设计师"
            }
            .take(28)

        val requestedId = patch.optString("id", "").trim()
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(40)
        val resolvedId = when {
            requestedId.isNotEmpty() -> {
                if (builtInPacks.any { it.id == requestedId }) "custom_$requestedId" else requestedId
            }
            preferKeepCustomId && !base.isBuiltIn -> base.id
            else -> "ai_${System.currentTimeMillis()}"
        }

        KtvStylePack(
            schemaVersion = KtvStylePack.CURRENT_SCHEMA_VERSION,
            id = resolvedId,
            name = resolvedName,
            author = resolvedAuthor,
            description = resolvedDescription,
            isBuiltIn = false,
            light = mergePalette(base.light, lightOverride),
            dark = mergePalette(base.dark, darkOverride),
            shapes = mergedShapes
        )
    }

    private fun stripOptionalCodeFence(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val lines = trimmed.lines()
        if (lines.size < 2) return trimmed
        val body = lines.drop(1).let { rest ->
            if (rest.lastOrNull()?.trim()?.startsWith("```") == true) rest.dropLast(1) else rest
        }
        return body.joinToString("\n").trim()
    }

    fun exportTemplateJson(sourcePack: KtvStylePack = builtInPacks.first()): String {
        val template = sourcePack.copy(
            id = "my_custom_pack",
            name = "${sourcePack.name} · 自定义版",
            author = "我的主题",
            description = "可修改 light / dark 下的任意色值（#RRGGBB）或 shapes 圆角后直接导入 NeonAuraPlay。",
            isBuiltIn = false
        )
        return toJsonObject(template).toString(2)
    }

    fun serializeCustomPacksList(packs: List<KtvStylePack>): String {
        val arr = JSONArray()
        packs.filter { !it.isBuiltIn }.forEach { arr.put(toJsonObject(it)) }
        return arr.toString()
    }

    fun parseCustomPacksList(raw: String): List<KtvStylePack> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    parseStylePackJson(obj.toString()).getOrNull()?.let { pack ->
                        // Preserve exact stored custom id
                        val storedId = obj.optString("id", pack.id).trim().ifEmpty { pack.id }
                        add(pack.copy(id = storedId, isBuiltIn = false))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parsePalette(obj: JSONObject?): StylePackPalette {
        if (obj == null) return StylePackPalette()
        fun validColor(key: String): String? {
            if (!obj.has(key) || obj.isNull(key)) return null
            val raw = obj.optString(key, "").trim()
            if (raw.isEmpty()) return null
            require(parseHexOrNull(raw) != null) { "色值字段 $key 格式无效：$raw（请使用 #RRGGBB 或 #AARRGGBB）" }
            return raw
        }
        return StylePackPalette(
            background = validColor("background"),
            surface = validColor("surface"),
            surfaceElevated = validColor("surfaceElevated"),
            surfaceHighest = validColor("surfaceHighest"),
            border = validColor("border"),
            accent = validColor("accent"),
            accentSoft = validColor("accentSoft"),
            accentBright = validColor("accentBright"),
            onAccent = validColor("onAccent"),
            secondary = validColor("secondary"),
            secondarySoft = validColor("secondarySoft"),
            tertiary = validColor("tertiary"),
            tertiarySoft = validColor("tertiarySoft"),
            success = validColor("success"),
            error = validColor("error"),
            textPrimary = validColor("textPrimary"),
            textSecondary = validColor("textSecondary"),
            textMuted = validColor("textMuted"),
            chatUserBubble = validColor("chatUserBubble"),
            chatUserText = validColor("chatUserText"),
            chatComposerBg = validColor("chatComposerBg")
        )
    }

    private fun parseShapes(obj: JSONObject?): StylePackShapes {
        if (obj == null) return StylePackShapes()
        return StylePackShapes(
            cardCornerDp = obj.optDouble("cardCornerDp", 16.0).toFloat().coerceIn(4f, 28f),
            buttonCornerDp = obj.optDouble("buttonCornerDp", 12.0).toFloat().coerceIn(4f, 28f),
            inputCornerDp = obj.optDouble("inputCornerDp", 24.0).toFloat().coerceIn(8f, 32f),
            dialogCornerDp = obj.optDouble("dialogCornerDp", 22.0).toFloat().coerceIn(8f, 32f),
            borderWidthDp = obj.optDouble("borderWidthDp", 1.0).toFloat().coerceIn(0f, 2f)
        )
    }

    private fun toJsonObject(pack: KtvStylePack): JSONObject = JSONObject().apply {
        put("schemaVersion", pack.schemaVersion)
        put("id", pack.id)
        put("name", pack.name)
        put("author", pack.author)
        put("description", pack.description)
        put("light", paletteToJson(pack.light))
        put("dark", paletteToJson(pack.dark))
        put("shapes", JSONObject().apply {
            put("cardCornerDp", pack.shapes.cardCornerDp.toDouble())
            put("buttonCornerDp", pack.shapes.buttonCornerDp.toDouble())
            put("inputCornerDp", pack.shapes.inputCornerDp.toDouble())
            put("dialogCornerDp", pack.shapes.dialogCornerDp.toDouble())
            put("borderWidthDp", pack.shapes.borderWidthDp.toDouble())
        })
    }

    private fun paletteToJson(p: StylePackPalette): JSONObject = JSONObject().apply {
        p.background?.let { put("background", it) }
        p.surface?.let { put("surface", it) }
        p.surfaceElevated?.let { put("surfaceElevated", it) }
        p.surfaceHighest?.let { put("surfaceHighest", it) }
        p.border?.let { put("border", it) }
        p.accent?.let { put("accent", it) }
        p.accentSoft?.let { put("accentSoft", it) }
        p.accentBright?.let { put("accentBright", it) }
        p.onAccent?.let { put("onAccent", it) }
        p.secondary?.let { put("secondary", it) }
        p.secondarySoft?.let { put("secondarySoft", it) }
        p.tertiary?.let { put("tertiary", it) }
        p.tertiarySoft?.let { put("tertiarySoft", it) }
        p.success?.let { put("success", it) }
        p.error?.let { put("error", it) }
        p.textPrimary?.let { put("textPrimary", it) }
        p.textSecondary?.let { put("textSecondary", it) }
        p.textMuted?.let { put("textMuted", it) }
        p.chatUserBubble?.let { put("chatUserBubble", it) }
        p.chatUserText?.let { put("chatUserText", it) }
        p.chatComposerBg?.let { put("chatComposerBg", it) }
    }
}
