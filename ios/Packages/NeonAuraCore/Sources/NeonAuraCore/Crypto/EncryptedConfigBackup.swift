import Foundation
import CryptoKit
import CNeonSupport

public struct ConfigBackupBundle: Codable, Equatable, Sendable {
    public var settings: AppSettings
    public var servers: [MediaServerEntity]
    public var exportedAt: Int64
    public var schemaVersion: Int
    public init(settings: AppSettings = AppSettings(), servers: [MediaServerEntity] = [], exportedAt: Int64 = Date.nowMilliseconds, schemaVersion: Int = 1) {
        self.settings = settings; self.servers = servers; self.exportedAt = exportedAt; self.schemaVersion = schemaVersion
    }
    public func buildSummary() -> String {
        var parts: [String] = []
        if settings.jellyfinConfig.isConfigured {
            parts.append("Jellyfin(\(settings.jellyfinConfig.serverName.trimmed.isEmpty ? "已配置" : settings.jellyfinConfig.serverName.trimmed))")
        }
        if settings.chartBridgeConfig.isConfigured {
            parts.append("榜单(\(settings.chartBridgeConfig.serviceName.trimmed.isEmpty ? "music-bridge" : settings.chartBridgeConfig.serviceName.trimmed))")
        }
        if !servers.isEmpty {
            parts.append("OpenList/WebDAV \(servers.count) 个")
        }
        parts.append("AI、外观与全部参数")
        return parts.joined(separator: "、")
    }
}
public enum EncryptedConfigBackup {
    public static let prefix = "NKCFG1:"
    public static let appAAD = "NEONKTV_PRIVATE_CONFIG_V1::com.aistudio.neonktv.vqmrxz"
    public static func deriveAppKey(password: String, salt: Data) throws -> Data {
        let password = Array(password.utf8), salt = Array(Data("NKTV-KDF-PEPPER-V1".utf8) + salt)
        var key = [UInt8](repeating: 0, count: 32)
        let result = neon_pbkdf2(password, password.count, salt, salt.count, &key)
        guard result == 0 else { throw NeonError.invalid("密钥派生失败") }
        return Data(key)
    }
    static func gzip(_ data: Data, decompress: Bool = false) throws -> Data {
        var output: UnsafeMutablePointer<UInt8>?, count = 0
        let result = data.withUnsafeBytes { raw in neon_gzip(raw.bindMemory(to: UInt8.self).baseAddress, data.count, &output, &count, decompress ? 1 : 0) }
        guard result == 0, let output else { throw NeonError.invalid("配置压缩数据无效或过大") }
        defer { neon_free(output) }
        return Data(bytes: output, count: count)
    }
    public static func serializeBundle(_ bundle: ConfigBackupBundle) throws -> Data {
        var root = try JSONSerialization.jsonObject(with: JSONEncoder().encode(bundle)) as! [String: Any]
        root["servers"] = bundle.servers.map { server -> [String: Any] in
            ["name": server.name, "baseUrl": server.baseUrl, "webDavPath": server.webDavPath, "rootFolder": server.rootFolder, "username": server.username, "password": server.password, "token": server.token, "protocolMode": server.protocolMode, "isActive": server.isActive]
        }
        return try JSONSerialization.data(withJSONObject: root, options: [.sortedKeys, .withoutEscapingSlashes])
    }
    public static func deserializeBundle(_ data: Data) throws -> ConfigBackupBundle {
        guard let root = try JSONSerialization.jsonObject(with: data) as? [String: Any] else { throw NeonError.invalid("配置 JSON 无效") }
        let settings = try JSONDecoder().decode(AppSettings.self, from: JSONSerialization.data(withJSONObject: root["settings"] as? [String: Any] ?? [:]))
        var normalized = settings
        normalized.videoDefaultSpeed = min(2, max(0.5, settings.videoDefaultSpeed))
        normalized.lanServerPort = min(65535, max(1024, settings.lanServerPort))
        normalized.subtitleFontSizeSp = min(44, max(16, settings.subtitleFontSizeSp))
        normalized.uiScale = min(1.1, max(0.7, settings.uiScale))
        normalized.defaultUsername = String(settings.defaultUsername.trimmed.prefix(24)); if normalized.defaultUsername.isEmpty { normalized.defaultUsername = "房主" }
        normalized.lanRoomPasscode = String(settings.lanRoomPasscode.trimmed.prefix(12))
        normalized.musicPlaybackSchedule.startHour = min(23, max(0, settings.musicPlaybackSchedule.startHour))
        normalized.musicPlaybackSchedule.stopHour = min(23, max(0, settings.musicPlaybackSchedule.stopHour))
        normalized.musicPlaybackSchedule.startMinute = min(59, max(0, settings.musicPlaybackSchedule.startMinute))
        normalized.musicPlaybackSchedule.stopMinute = min(59, max(0, settings.musicPlaybackSchedule.stopMinute))
        normalized.styleVisualTuningJson = StyleVisualTuning.fromJson(settings.styleVisualTuningJson).toJsonString()
        let cleanRepo = settings.githubReleaseRepo.trimmed
        normalized.githubReleaseRepo = cleanRepo.isEmpty ? AppSettings.defaultGitHubReleaseRepo : cleanRepo
        normalized.chartBridgeConfig.baseUrl = settings.chartBridgeConfig.baseUrl.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        normalized.chartBridgeConfig.token = settings.chartBridgeConfig.token.trimmed
        let cleanChartName = settings.chartBridgeConfig.serviceName.trimmed
        normalized.chartBridgeConfig.serviceName = cleanChartName.isEmpty ? "热门榜单服务" : cleanChartName
        let servers = try (root["servers"] as? [[String: Any]] ?? []).filter { !($0["baseUrl"] as? String ?? "").trimmed.isEmpty }.map { object -> MediaServerEntity in
            var server = try JSONDecoder().decode(MediaServerEntity.self, from: JSONSerialization.data(withJSONObject: object))
            server.id = 0; server.protocolMode = ProtocolMode.fromStorage(server.protocolMode).rawValue
            return server
        }
        return ConfigBackupBundle(settings: normalized, servers: servers, exportedAt: root["exportedAt"] as? Int64 ?? Date.nowMilliseconds, schemaVersion: root["schemaVersion"] as? Int ?? 1)
    }
    public static func encrypt(_ bundle: ConfigBackupBundle, password: String) throws -> String {
        let password = password.trimmed
        guard password.utf16.count >= 4 else { throw NeonError.invalid("请设置至少 4 位分享密码") }
        let salt = Data((0..<16).map { _ in UInt8.random(in: 0...255) })
        let nonce = AES.GCM.Nonce()
        let key = SymmetricKey(data: try deriveAppKey(password: password, salt: salt))
        let sealed = try AES.GCM.seal(gzip(serializeBundle(bundle)), using: key, nonce: nonce, authenticating: Data(appAAD.utf8))
        let packet = Data([1]) + salt + nonce.withUnsafeBytes { Data($0) } + sealed.ciphertext + sealed.tag
        return prefix + packet.base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
    }
    public static func decrypt(_ raw: String, password: String) throws -> ConfigBackupBundle {
        let normalized = raw.replacingRegex("\\s+"), password = password.trimmed
        guard !password.isEmpty, normalized.hasPrefix(prefix) else { throw NeonError.invalid("不是本应用的加密配置包或密码为空") }
        var base64 = String(normalized.dropFirst(prefix.count)).replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        base64 += String(repeating: "=", count: (4 - base64.count % 4) % 4)
        guard let packet = Data(base64Encoded: base64), packet.count >= 45, packet[0] == 1 else { throw NeonError.invalid("配置包编码、长度或版本无效") }
        let salt = packet.subdata(in: 1..<17), nonce = try AES.GCM.Nonce(data: packet.subdata(in: 17..<29))
        let sealed = try AES.GCM.SealedBox(nonce: nonce, ciphertext: packet.subdata(in: 29..<(packet.count - 16)), tag: packet.suffix(16))
        let key = SymmetricKey(data: try deriveAppKey(password: password, salt: salt))
        let compressed: Data
        do { compressed = try AES.GCM.open(sealed, using: key, authenticating: Data(appAAD.utf8)) }
        catch { throw NeonError.invalid("密码错误或配置包已被修改") }
        return try deserializeBundle(gzip(compressed, decompress: true))
    }
}
