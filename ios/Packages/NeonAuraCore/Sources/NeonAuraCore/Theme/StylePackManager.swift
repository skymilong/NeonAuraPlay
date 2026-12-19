import Foundation

public struct StylePackPalette: Codable, Equatable, Sendable {
    public var colors: [String: String]
    public init(_ colors: [String: String] = [:]) { self.colors = colors }
    public init(from decoder: Decoder) throws { colors = try decoder.singleValueContainer().decode([String: String].self) }
    public func encode(to encoder: Encoder) throws { var c = encoder.singleValueContainer(); try c.encode(colors) }
    public subscript(_ key: String) -> String? { get { colors[key] } set { colors[key] = newValue } }
    public var accent: String? { colors["accent"] }
    public var background: String? { colors["background"] }
}

public struct StylePackShapes: Codable, Equatable, Sendable {
    public var cardCornerDp: Double = 16, buttonCornerDp: Double = 12, inputCornerDp: Double = 24, dialogCornerDp: Double = 22, borderWidthDp: Double = 1
    public init(cardCornerDp: Double = 16, buttonCornerDp: Double = 12, inputCornerDp: Double = 24, dialogCornerDp: Double = 22, borderWidthDp: Double = 1) {
        self.cardCornerDp = cardCornerDp
        self.buttonCornerDp = buttonCornerDp
        self.inputCornerDp = inputCornerDp
        self.dialogCornerDp = dialogCornerDp
        self.borderWidthDp = borderWidthDp
    }
}

public struct StyleVisualTuning: Codable, Equatable, Sendable {
    public static let defaultGradientIntensity: Double = 0.26
    public static let minGradientIntensity: Double = 0.08
    public static let maxGradientIntensity: Double = 0.46
    public static let defaultSurfaceOpacity: Double = 1.0
    public static let minSurfaceOpacity: Double = 0.76
    public static let maxSurfaceOpacity: Double = 1.0
    public static let minCardCornerDp: Double = 4
    public static let maxCardCornerDp: Double = 24
    public static let minButtonCornerDp: Double = 6
    public static let maxButtonCornerDp: Double = 24
    public static let minBorderWidthDp: Double = 0
    public static let maxBorderWidthDp: Double = 2

    public var backgroundMode: BackgroundStyleMode
    public var gradientTintHex: String?
    public var gradientSecondaryHex: String?
    public var gradientDirection: GradientDirection
    public var gradientIntensity: Double
    public var surfaceOpacity: Double
    public var accentOverrideHex: String?
    public var cardCornerDp: Double?
    public var buttonCornerDp: Double?
    public var borderWidthDp: Double?

    public init(
        backgroundMode: BackgroundStyleMode = .SOLID,
        gradientTintHex: String? = nil,
        gradientSecondaryHex: String? = nil,
        gradientDirection: GradientDirection = .DIAGONAL_TL_BR,
        gradientIntensity: Double = StyleVisualTuning.defaultGradientIntensity,
        surfaceOpacity: Double = StyleVisualTuning.defaultSurfaceOpacity,
        accentOverrideHex: String? = nil,
        cardCornerDp: Double? = nil,
        buttonCornerDp: Double? = nil,
        borderWidthDp: Double? = nil
    ) {
        self.backgroundMode = backgroundMode
        self.gradientTintHex = gradientTintHex
        self.gradientSecondaryHex = gradientSecondaryHex
        self.gradientDirection = gradientDirection
        self.gradientIntensity = gradientIntensity
        self.surfaceOpacity = surfaceOpacity
        self.accentOverrideHex = accentOverrideHex
        self.cardCornerDp = cardCornerDp
        self.buttonCornerDp = buttonCornerDp
        self.borderWidthDp = borderWidthDp
    }

    public var hasAnyCustomization: Bool {
        backgroundMode != .SOLID
            || !(gradientTintHex ?? "").trimmed.isEmpty
            || !(gradientSecondaryHex ?? "").trimmed.isEmpty
            || gradientDirection != .DIAGONAL_TL_BR
            || abs(gradientIntensity - Self.defaultGradientIntensity) > 0.01
            || abs(surfaceOpacity - Self.defaultSurfaceOpacity) > 0.01
            || !(accentOverrideHex ?? "").trimmed.isEmpty
            || cardCornerDp != nil
            || buttonCornerDp != nil
            || borderWidthDp != nil
    }

    public func normalized() -> StyleVisualTuning {
        func cleanHex(_ raw: String?) -> String? {
            guard let raw else { return nil }
            let trimmed = raw.trimmed
            guard !trimmed.isEmpty, StylePackManager.parseHexOrNull(trimmed) != nil else { return nil }
            return trimmed.hasPrefix("#") ? trimmed.uppercased() : "#" + trimmed.uppercased()
        }
        return StyleVisualTuning(
            backgroundMode: backgroundMode,
            gradientTintHex: cleanHex(gradientTintHex),
            gradientSecondaryHex: cleanHex(gradientSecondaryHex),
            gradientDirection: gradientDirection,
            gradientIntensity: min(Self.maxGradientIntensity, max(Self.minGradientIntensity, gradientIntensity)),
            surfaceOpacity: min(Self.maxSurfaceOpacity, max(Self.minSurfaceOpacity, surfaceOpacity)),
            accentOverrideHex: cleanHex(accentOverrideHex),
            cardCornerDp: cardCornerDp.map { min(Self.maxCardCornerDp, max(Self.minCardCornerDp, $0)) },
            buttonCornerDp: buttonCornerDp.map { min(Self.maxButtonCornerDp, max(Self.minButtonCornerDp, $0)) },
            borderWidthDp: borderWidthDp.map { min(Self.maxBorderWidthDp, max(Self.minBorderWidthDp, $0)) }
        )
    }

    public static func fromJson(_ raw: String?) -> StyleVisualTuning {
        guard let raw = raw?.trimmed, !raw.isEmpty,
              let data = raw.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return StyleVisualTuning()
        }
        func optionalDouble(_ key: String) -> Double? {
            guard let val = obj[key], !(val is NSNull) else { return nil }
            return (val as? NSNumber)?.doubleValue
        }
        return StyleVisualTuning(
            backgroundMode: BackgroundStyleMode.fromStorage(obj["backgroundMode"] as? String),
            gradientTintHex: obj["gradientTintHex"] as? String,
            gradientSecondaryHex: obj["gradientSecondaryHex"] as? String,
            gradientDirection: GradientDirection.fromStorage(obj["gradientDirection"] as? String),
            gradientIntensity: optionalDouble("gradientIntensity") ?? defaultGradientIntensity,
            surfaceOpacity: optionalDouble("surfaceOpacity") ?? defaultSurfaceOpacity,
            accentOverrideHex: obj["accentOverrideHex"] as? String,
            cardCornerDp: optionalDouble("cardCornerDp"),
            buttonCornerDp: optionalDouble("buttonCornerDp"),
            borderWidthDp: optionalDouble("borderWidthDp")
        ).normalized()
    }

    public func toJsonString() -> String {
        let safe = normalized()
        guard safe.hasAnyCustomization else { return "" }
        var dict: [String: Any] = [
            "backgroundMode": safe.backgroundMode.rawValue,
            "gradientDirection": safe.gradientDirection.rawValue,
            "gradientIntensity": safe.gradientIntensity,
            "surfaceOpacity": safe.surfaceOpacity
        ]
        if let v = safe.gradientTintHex, !v.isEmpty { dict["gradientTintHex"] = v }
        if let v = safe.gradientSecondaryHex, !v.isEmpty { dict["gradientSecondaryHex"] = v }
        if let v = safe.accentOverrideHex, !v.isEmpty { dict["accentOverrideHex"] = v }
        if let v = safe.cardCornerDp { dict["cardCornerDp"] = v }
        if let v = safe.buttonCornerDp { dict["buttonCornerDp"] = v }
        if let v = safe.borderWidthDp { dict["borderWidthDp"] = v }
        guard let data = try? JSONSerialization.data(withJSONObject: dict, options: [.sortedKeys]),
              let text = String(data: data, encoding: .utf8) else { return "" }
        return text
    }
}

public struct KtvStylePack: Codable, Equatable, Identifiable, Sendable {
    public var schemaVersion: Int = 1
    public var id: String
    public var name: String
    public var author: String = "NeonAuraPlay", description: String = ""
    public var isBuiltIn: Bool = false
    public var light: StylePackPalette = StylePackPalette(), dark: StylePackPalette = StylePackPalette()
    public var shapes: StylePackShapes = StylePackShapes()
    public init(id: String, name: String) { self.id = id; self.name = name }
}

public struct KtvThemeTokens: Equatable, Sendable {
    public let isDark: Bool, packId: String, packName: String
    public let colors: [String: String]
    public let shapes: StylePackShapes
    public let backgroundMode: BackgroundStyleMode
    public let backgroundGradientStart: String
    public let backgroundGradientMid: String
    public let backgroundGradientEnd: String
    public let gradientDirection: GradientDirection
    public let gradientIntensity: Double
    public let surfaceOpacity: Double

    public init(
        isDark: Bool,
        packId: String,
        packName: String,
        colors: [String: String],
        shapes: StylePackShapes,
        backgroundMode: BackgroundStyleMode = .SOLID,
        backgroundGradientStart: String? = nil,
        backgroundGradientMid: String? = nil,
        backgroundGradientEnd: String? = nil,
        gradientDirection: GradientDirection = .DIAGONAL_TL_BR,
        gradientIntensity: Double = StyleVisualTuning.defaultGradientIntensity,
        surfaceOpacity: Double = StyleVisualTuning.defaultSurfaceOpacity
    ) {
        self.isDark = isDark
        self.packId = packId
        self.packName = packName
        self.colors = colors
        self.shapes = shapes
        let bg = colors["background"] ?? "#000000"
        self.backgroundMode = backgroundMode
        self.backgroundGradientStart = backgroundGradientStart ?? bg
        self.backgroundGradientMid = backgroundGradientMid ?? bg
        self.backgroundGradientEnd = backgroundGradientEnd ?? bg
        self.gradientDirection = gradientDirection
        self.gradientIntensity = gradientIntensity
        self.surfaceOpacity = surfaceOpacity
    }

    public subscript(_ key: String) -> String { colors[key] ?? "#000000" }
    public var background: String { self["background"] }
    public var surface: String { self["surface"] }
    public var surfaceElevated: String { self["surfaceElevated"] }
    public var surfaceHighest: String { self["surfaceHighest"] }
    public var border: String { self["border"] }
    public var accent: String { self["accent"] }
    public var accentSoft: String { self["accentSoft"] }
    public var accentBright: String { self["accentBright"] }
    public var onAccent: String { self["onAccent"] }
    public var secondary: String { self["secondary"] }
    public var secondarySoft: String { self["secondarySoft"] }
    public var tertiary: String { self["tertiary"] }
    public var tertiarySoft: String { self["tertiarySoft"] }
    public var success: String { self["success"] }
    public var error: String { self["error"] }
    public var textPrimary: String { self["textPrimary"] }
    public var textSecondary: String { self["textSecondary"] }
    public var textMuted: String { self["textMuted"] }
    public var chatUserBubble: String { self["chatUserBubble"] }
    public var chatUserText: String { self["chatUserText"] }
    public var chatComposerBg: String { self["chatComposerBg"] }
    public var cardCorner: Double { shapes.cardCornerDp }
    public var buttonCorner: Double { shapes.buttonCornerDp }
    public var inputCorner: Double { shapes.inputCornerDp }
    public var dialogCorner: Double { shapes.dialogCornerDp }
    public var borderWidth: Double { shapes.borderWidthDp }
}

public enum StylePackManager {
    public static let defaultPackId = "studio_default"
    public static let builtInPacks: [KtvStylePack] = {
        guard let url = Bundle.module.url(forResource: "builtin-style-packs", withExtension: "json"), let data = try? Data(contentsOf: url), let packs = try? JSONDecoder().decode([KtvStylePack].self, from: data) else { preconditionFailure("Missing built-in style assets") }
        return packs
    }()
    public static func allAvailablePacks(_ custom: [KtvStylePack]) -> [KtvStylePack] { builtInPacks + custom.filter { pack in !builtInPacks.contains { $0.id == pack.id } } }

    public static func resolveTokens(
        activePackId: String,
        customPacks: [KtvStylePack],
        isDark: Bool,
        visualTuning: StyleVisualTuning = StyleVisualTuning()
    ) -> KtvThemeTokens {
        let pack = allAvailablePacks(customPacks).first { $0.id == activePackId } ?? builtInPacks[0]
        let url = Bundle.module.url(forResource: "default-" + (isDark ? "dark" : "light"), withExtension: "json")!
        let base = (try? JSONDecoder().decode([String: String].self, from: Data(contentsOf: url))) ?? [:]
        var colors = base.merging((isDark ? pack.dark : pack.light).colors) { _, new in new }

        let safeTuning = visualTuning.normalized()
        let bgHex = colors["background"] ?? (isDark ? "#0F1116" : "#F6F7FA")

        if let accentHex = safeTuning.accentOverrideHex, parseHexOrNull(accentHex) != nil {
            colors["accent"] = accentHex
            colors["onAccent"] = contrastingForegroundHex(for: accentHex)
            colors["accentSoft"] = lerpHex(bgHex, accentHex, fraction: isDark ? 0.22 : 0.13)
            colors["accentBright"] = lerpHex(accentHex, isDark ? "#FFFFFF" : "#000000", fraction: 0.20)
        }

        let resolvedAccent = colors["accent"] ?? "#E1344D"
        let resolvedSecondary = colors["secondary"] ?? "#38BDF8"
        let primaryTint = safeTuning.gradientTintHex ?? resolvedAccent
        let secondaryTint = safeTuning.gradientSecondaryHex ?? resolvedSecondary
        let safeBlend = safeTuning.gradientIntensity * (isDark ? 1.0 : 0.52)

        let gradStart: String
        let gradMid: String
        let gradEnd: String
        switch safeTuning.backgroundMode {
        case .SOLID:
            gradStart = bgHex
            gradMid = bgHex
            gradEnd = bgHex
        case .LINEAR_GRADIENT:
            gradStart = lerpHex(bgHex, primaryTint, fraction: safeBlend)
            gradMid = lerpHex(bgHex, primaryTint, fraction: safeBlend * 0.42)
            gradEnd = lerpHex(bgHex, secondaryTint, fraction: safeBlend * 0.65)
        case .RADIAL_GLOW:
            gradStart = lerpHex(bgHex, primaryTint, fraction: min(0.55, safeBlend * 1.15))
            gradMid = lerpHex(bgHex, primaryTint, fraction: safeBlend * 0.35)
            gradEnd = bgHex
        case .AURORA:
            gradStart = lerpHex(bgHex, primaryTint, fraction: min(0.52, safeBlend * 1.10))
            gradMid = bgHex
            gradEnd = lerpHex(bgHex, secondaryTint, fraction: min(0.48, safeBlend * 1.0))
        }

        var shapes = pack.shapes
        shapes.cardCornerDp = min(StyleVisualTuning.maxCardCornerDp, max(StyleVisualTuning.minCardCornerDp, safeTuning.cardCornerDp ?? pack.shapes.cardCornerDp))
        shapes.buttonCornerDp = min(StyleVisualTuning.maxButtonCornerDp, max(StyleVisualTuning.minButtonCornerDp, safeTuning.buttonCornerDp ?? pack.shapes.buttonCornerDp))
        shapes.borderWidthDp = min(StyleVisualTuning.maxBorderWidthDp, max(StyleVisualTuning.minBorderWidthDp, safeTuning.borderWidthDp ?? pack.shapes.borderWidthDp))

        return KtvThemeTokens(
            isDark: isDark,
            packId: pack.id,
            packName: pack.name,
            colors: colors,
            shapes: shapes,
            backgroundMode: safeTuning.backgroundMode,
            backgroundGradientStart: gradStart,
            backgroundGradientMid: gradMid,
            backgroundGradientEnd: gradEnd,
            gradientDirection: safeTuning.gradientDirection,
            gradientIntensity: safeTuning.gradientIntensity,
            surfaceOpacity: safeTuning.surfaceOpacity
        )
    }

    public static func parseHexOrNull(_ raw: String?) -> UInt32? {
        guard let raw else { return nil }
        let hex = raw.trimmed.replacingOccurrences(of: "#", with: "")
        guard [6, 8].contains(hex.count), let value = UInt32(hex, radix: 16) else { return nil }
        return hex.count == 6 ? value | 0xFF000000 : value
    }

    public static func rgbComponents(_ hex: String) -> (r: Double, g: Double, b: Double, a: Double) {
        let argb = parseHexOrNull(hex) ?? 0xFF000000
        let a = Double((argb >> 24) & 0xFF) / 255.0
        let r = Double((argb >> 16) & 0xFF) / 255.0
        let g = Double((argb >> 8) & 0xFF) / 255.0
        let b = Double(argb & 0xFF) / 255.0
        return (r, g, b, a)
    }

    public static func relativeLuminance(_ hex: String) -> Double {
        let c = rgbComponents(hex)
        func linearize(_ channel: Double) -> Double {
            channel <= 0.03928 ? channel / 12.92 : pow((channel + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * linearize(c.r) + 0.7152 * linearize(c.g) + 0.0722 * linearize(c.b)
    }

    public static func contrastingForegroundHex(for bgHex: String) -> String {
        relativeLuminance(bgHex) > 0.48 ? "#141821" : "#FFFFFF"
    }

    public static func lerpHex(_ fromHex: String, _ toHex: String, fraction: Double) -> String {
        let t = min(1.0, max(0.0, fraction))
        let a = rgbComponents(fromHex)
        let b = rgbComponents(toHex)
        let r = Int((a.r + (b.r - a.r) * t) * 255.0 + 0.5)
        let g = Int((a.g + (b.g - a.g) * t) * 255.0 + 0.5)
        let bl = Int((a.b + (b.b - a.b) * t) * 255.0 + 0.5)
        return String(format: "#%02X%02X%02X", max(0, min(255, r)), max(0, min(255, g)), max(0, min(255, bl)))
    }

    public static func parseStylePackJson(_ raw: String) throws -> KtvStylePack {
        let clean = raw.trimmed.replacingRegex("^```(?:json)?\\s*").replacingRegex("\\s*```$")
        guard let root = try JSONSerialization.jsonObject(with: Data(clean.utf8)) as? [String: Any], let name = root["name"] as? String, !name.trimmed.isEmpty else { throw NeonError.invalid("样式包缺少 name") }
        guard root["light"] != nil || root["dark"] != nil || root["shapes"] != nil else { throw NeonError.invalid("样式包至少需要 light、dark 或 shapes") }
        var id = String((root["id"] as? String ?? "custom_\(Date.nowMilliseconds)").replacingRegex("[^a-zA-Z0-9_-]", with: "_").prefix(40))
        if builtInPacks.contains(where: { $0.id == id }) { id = "custom_" + id }
        var pack = KtvStylePack(id: id, name: String(name.trimmed.prefix(28)))
        pack.schemaVersion = root["schemaVersion"] as? Int ?? 1
        pack.author = String((root["author"] as? String ?? "自定义作者").prefix(28)); pack.description = String((root["description"] as? String ?? "").prefix(120))
        for mode in ["light", "dark"] {
            let colors = root[mode] as? [String: String] ?? [:]
            for (key, color) in colors { guard parseHexOrNull(color) != nil else { throw NeonError.invalid("色值字段 \(key) 无效") } }
            if mode == "light" { pack.light = StylePackPalette(colors) } else { pack.dark = StylePackPalette(colors) }
        }
        let shapes = root["shapes"] as? [String: Double] ?? [:]
        pack.shapes.cardCornerDp = min(28, max(4, shapes["cardCornerDp"] ?? 16)); pack.shapes.buttonCornerDp = min(28, max(4, shapes["buttonCornerDp"] ?? 12))
        pack.shapes.inputCornerDp = min(32, max(8, shapes["inputCornerDp"] ?? 24)); pack.shapes.dialogCornerDp = min(32, max(8, shapes["dialogCornerDp"] ?? 22)); pack.shapes.borderWidthDp = min(2, max(0, shapes["borderWidthDp"] ?? 1))
        return pack
    }

    public static func exportPackJson(_ pack: KtvStylePack) -> String {
        let encoder = JSONEncoder(); encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        return String(data: (try? encoder.encode(pack)) ?? Data(), encoding: .utf8) ?? "{}"
    }

    public static func mergeStylePackPatch(base: KtvStylePack, patch: [String: Any]) throws -> KtvStylePack {
        var root = try JSONSerialization.jsonObject(with: JSONEncoder().encode(base)) as! [String: Any]
        for (key, value) in patch {
            if ["light", "dark", "shapes"].contains(key), let partial = value as? [String: Any] { root[key] = (root[key] as? [String: Any] ?? [:]).merging(partial) { _, new in new } } else { root[key] = value }
        }
        if base.isBuiltIn { root["id"] = "ai_\(Date.nowMilliseconds)" }
        return try parseStylePackJson(String(data: JSONSerialization.data(withJSONObject: root), encoding: .utf8)!)
    }
}
