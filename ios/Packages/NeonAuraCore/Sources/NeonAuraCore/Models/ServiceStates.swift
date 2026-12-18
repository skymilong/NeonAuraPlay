import Foundation

public struct AiChatMessage: Codable, Equatable, Identifiable, Sendable {
    public var id = UUID().uuidString
    public var role: String, content: String
    public var toolLogs: [String] = []
    public var timestamp = Date.nowMilliseconds
    public init(role: String, content: String, toolLogs: [String] = []) { self.role = role; self.content = content; self.toolLogs = toolLogs }
    enum CodingKeys: String, CodingKey { case id, role, content, toolLogs, timestamp }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? UUID().uuidString
        role = try c.decodeIfPresent(String.self, forKey: .role) ?? "assistant"
        content = try c.decodeIfPresent(String.self, forKey: .content) ?? ""
        toolLogs = try c.decodeIfPresent([String].self, forKey: .toolLogs) ?? []
        timestamp = try c.decodeIfPresent(Int64.self, forKey: .timestamp) ?? Date.nowMilliseconds
    }
}
public struct VoiceAgentState: Equatable, Sendable {
    public var isListening = false, isSpeaking = false, transcript = "", error: String?
    public var rmsLevel: Float = 0
    public init() {}
}
public struct LanServerState: Equatable, Sendable {
    public var isRunning = false, hostIp = "", port = 8899, url = "", guestCount = 0, statusMessage = "未启动"
    public init() {}
}
