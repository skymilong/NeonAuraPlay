import Foundation

public struct AiChatMessage: Codable, Equatable, Identifiable, Sendable {
    public var id = UUID().uuidString
    public var role: String, content: String
    public var timestamp = Date.nowMilliseconds
    public init(role: String, content: String) { self.role = role; self.content = content }
}
public struct VoiceAgentState: Equatable, Sendable {
    public var isListening = false, isSpeaking = false, transcript = "", error: String?
    public init() {}
}
public struct LanServerState: Equatable, Sendable {
    public var isRunning = false, hostIp = "", port = 8899, url = "", guestCount = 0, statusMessage = "未启动"
    public init() {}
}
