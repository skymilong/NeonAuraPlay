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
    public init() {}
}
public struct KtvStylePack: Codable, Equatable, Identifiable, Sendable {
    public var schemaVersion: Int = 1
    public var id: String
    public var name: String
    public var author: String = "NeonKTV", description: String = ""
    public var isBuiltIn: Bool = false
    public var light: StylePackPalette = StylePackPalette(), dark: StylePackPalette = StylePackPalette()
    public var shapes: StylePackShapes = StylePackShapes()
    public init(id: String, name: String) { self.id = id; self.name = name }
}
public struct KtvThemeTokens: Equatable, Sendable {
    public let isDark: Bool, packId: String, packName: String
    public let colors: [String: String]
    public let shapes: StylePackShapes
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
    public static func resolveTokens(activePackId: String, customPacks: [KtvStylePack], isDark: Bool) -> KtvThemeTokens {
        let pack = allAvailablePacks(customPacks).first { $0.id == activePackId } ?? builtInPacks[0]
        let url = Bundle.module.url(forResource: "default-" + (isDark ? "dark" : "light"), withExtension: "json")!
        let base = (try? JSONDecoder().decode([String: String].self, from: Data(contentsOf: url))) ?? [:]
        return KtvThemeTokens(isDark: isDark, packId: pack.id, packName: pack.name, colors: base.merging((isDark ? pack.dark : pack.light).colors) { _, new in new }, shapes: pack.shapes)
    }
    public static func parseHexOrNull(_ raw: String?) -> UInt32? {
        guard let raw else { return nil }
        let hex = raw.trimmed.replacingOccurrences(of: "#", with: "")
        guard [6, 8].contains(hex.count), let value = UInt32(hex, radix: 16) else { return nil }
        return hex.count == 6 ? value | 0xFF000000 : value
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
