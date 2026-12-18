package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

enum class ThemeAppearanceMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("日间"),
    DARK("夜间")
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
    val borderWidth: Dp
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
        isDark: Boolean
    ): KtvThemeTokens {
        val pack = allAvailablePacks(customPacks).firstOrNull { it.id == activePackId }
            ?: builtInPacks.first()
        return resolveTokens(pack, isDark)
    }

    fun resolveTokens(pack: KtvStylePack, isDark: Boolean): KtvThemeTokens {
        val base = if (isDark) defaultDarkTokens else defaultLightTokens
        val p = if (isDark) pack.dark else pack.light
        val shapes = pack.shapes
        return KtvThemeTokens(
            isDark = isDark,
            packId = pack.id,
            packName = pack.name,
            background = parseHexOrNull(p.background) ?: base.background,
            surface = parseHexOrNull(p.surface) ?: base.surface,
            surfaceElevated = parseHexOrNull(p.surfaceElevated) ?: base.surfaceElevated,
            surfaceHighest = parseHexOrNull(p.surfaceHighest) ?: base.surfaceHighest,
            border = parseHexOrNull(p.border) ?: base.border,
            accent = parseHexOrNull(p.accent) ?: base.accent,
            accentSoft = parseHexOrNull(p.accentSoft) ?: base.accentSoft,
            accentBright = parseHexOrNull(p.accentBright) ?: base.accentBright,
            onAccent = parseHexOrNull(p.onAccent) ?: base.onAccent,
            secondary = parseHexOrNull(p.secondary) ?: base.secondary,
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
            cardCorner = shapes.cardCornerDp.coerceIn(4f, 28f).dp,
            buttonCorner = shapes.buttonCornerDp.coerceIn(4f, 28f).dp,
            inputCorner = shapes.inputCornerDp.coerceIn(8f, 32f).dp,
            dialogCorner = shapes.dialogCornerDp.coerceIn(8f, 32f).dp,
            borderWidth = shapes.borderWidthDp.coerceIn(0f, 2f).dp
        )
    }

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
