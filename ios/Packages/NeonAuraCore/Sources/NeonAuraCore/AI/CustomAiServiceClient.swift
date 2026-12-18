import Foundation

public enum FastKtvCommand: String, CaseIterable, Sendable {
    case NEXT_SONG, PREVIOUS, PAUSE, RESUME, REPLAY, TOGGLE_VOCAL, VOLUME_UP, VOLUME_DOWN, MUTE, FULLSCREEN, EXIT_FULLSCREEN, VIDEO_MODE, MUSIC_MODE, KTV_MODE
}
public enum LocalFastCommandMatcher {
    public static func extractAfterWakeWord(_ rawText: String, wakeWord: String) -> String? {
        let keyword = wakeWord.trimmed.isEmpty ? "星幕" : wakeWord.trimmed, text = rawText.trimmed
        for alias in keyword == "星幕" ? [keyword, "小幕", "新幕", "星木"] : [keyword] {
            if let range = text.range(of: alias, options: .caseInsensitive) { return String(text[range.upperBound...]).trimmingCharacters(in: CharacterSet(charactersIn: " ,，。！!、:：\n\t")) }
        }
        return nil
    }
    public static func matchInstantPlaybackCommand(_ rawText: String, wakeWord: String = "星幕") -> FastKtvCommand? {
        let candidate = (extractAfterWakeWord(rawText, wakeWord: wakeWord) ?? rawText).replacingRegex("[\\s,，。！？!?、·~]+").lowercased()
        guard !candidate.isEmpty, candidate.count <= 10, !["点歌", "点一首", "搜", "找", "查", "歌单", "常唱", "字幕", "歌词"].contains(where: candidate.contains) else { return nil }
        let commands: [(FastKtvCommand, [String])] = [
            (.NEXT_SONG, ["切歌", "下一首", "换一首", "跳过", "切下一首", "帮我切歌", "我要切歌", "下一集", "下集", "切下一集", "换下一集"]),
            (.PAUSE, ["暂停", "暂停播放", "先停一下", "停一下", "别放了", "停止播放", "停"]), (.RESUME, ["继续", "继续播放", "开始播放", "恢复播放", "继续唱", "播放"]),
            (.REPLAY, ["重唱", "重新唱", "重播", "从头唱", "再来一遍", "重头开始"]), (.TOGGLE_VOCAL, ["伴奏", "原唱", "切换伴奏", "切伴奏", "换伴奏", "切原唱", "开伴奏", "关原唱", "开原唱", "切换原伴唱", "原唱伴奏"]),
            (.VOLUME_UP, ["大声点", "声音大点", "音量大点", "调大音量", "加音量", "声音大一点"]), (.VOLUME_DOWN, ["小声点", "声音小点", "音量小点", "调小音量", "减音量", "声音小一点"]),
            (.MUTE, ["静音", "闭麦", "关声音"]), (.FULLSCREEN, ["全屏", "全屏播放", "放大画面"]), (.EXIT_FULLSCREEN, ["退出全屏", "缩小画面", "小窗"]),
            (.PREVIOUS, ["上一首", "上一集"]), (.VIDEO_MODE, ["电影模式", "视频模式"]), (.MUSIC_MODE, ["音乐模式"]), (.KTV_MODE, ["唱歌模式", "K歌模式", "ktv模式"])
        ]
        if let pair = commands.first(where: { $0.1.contains(candidate) }) { return pair.0 }
        if ["切歌", "下一首", "下一集"].contains(where: candidate.hasSuffix) { return .NEXT_SONG }
        return nil
    }
}

public struct AiToolAction: Codable, Equatable, Sendable {
    public var tool: String
    public var args: JSONValue
    public init(tool: String, args: JSONValue = .object([:])) { self.tool = tool; self.args = args }
}
public struct AiAgentPlan: Equatable, Sendable {
    public var thought: String, continueLoop: Bool, reply: String, actions: [AiToolAction]
}
public final class CustomAiServiceClient {
    private let transport: HTTPTransport
    public init(transport: HTTPTransport = URLSessionTransport()) { self.transport = transport }
    public static func parseAiPlan(_ raw: String) -> AiAgentPlan {
        let text = raw.trimmed.replacingRegex("^```(?:json)?\\s*").replacingRegex("\\s*```$")
        guard let start = text.firstIndex(of: "{"), let end = text.lastIndex(of: "}"), start <= end,
              let root = try? JSONDecoder().decode(JSONValue.self, from: Data(text[start...end].utf8)) else { return AiAgentPlan(thought: "", continueLoop: false, reply: raw, actions: []) }
        let actions: [AiToolAction]
        if case .array(let values) = root["actions"] { actions = values.compactMap { value in guard let tool = value["tool"].string, !tool.trimmed.isEmpty else { return nil }; return AiToolAction(tool: tool, args: value["args"] == .null ? .object([:]) : value["args"]) } } else { actions = [] }
        return AiAgentPlan(thought: root["thought"].string ?? "", continueLoop: root["continue_loop"].boolean ?? false, reply: root["reply"].string ?? "", actions: actions)
    }
    public func requestAgentPlan(config: AiConfig, userMessage: String, contextJson: String, history: [AiChatMessage], toolPrompt: String = "") async throws -> AiAgentPlan {
        guard !config.baseUrl.trimmed.isEmpty, !config.apiKey.trimmed.isEmpty else { throw NeonError.invalid("请先配置 AI 地址与 API Key") }
        let prompt = config.systemPrompt + "\n必须只返回 JSON: {\"thought\":\"\",\"continue_loop\":false,\"reply\":\"\",\"actions\":[{\"tool\":\"\",\"args\":{}}]}。禁止编造工具。\n" + toolPrompt + "\n应用状态: " + contextJson
        let base = config.baseUrl.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/")), url: URL, body: [String: Any], headers: [String: String]
        if config.protocol == .GEMINI_NATIVE {
            let root = base.replacingRegex("/v1beta(?:/.*)?$")
            url = try HTTPUtilities.url(base: root, path: "/v1beta/models/\(config.model.replacingOccurrences(of: "models/", with: "")):generateContent")
            body = ["system_instruction": ["parts": [["text": prompt]]], "contents": history.suffix(12).filter { ["user", "assistant"].contains($0.role) }.map { ["role": $0.role == "assistant" ? "model" : "user", "parts": [["text": $0.content]]] } + [["role": "user", "parts": [["text": userMessage]]]], "generationConfig": ["temperature": 0.7, "responseMimeType": "application/json"]]
            headers = ["x-goog-api-key": config.apiKey]
        } else {
            if base.hasSuffix("/chat/completions") { guard let direct = URL(string: base) else { throw NeonError.invalid("AI 地址无效") }; url = direct }
            else { url = try HTTPUtilities.url(base: base, path: base.hasSuffix("/v1") ? "/chat/completions" : "/v1/chat/completions") }
            body = ["model": config.model, "temperature": 0.7, "stream": false, "messages": [["role": "system", "content": prompt]] + history.suffix(12).filter { ["user", "assistant"].contains($0.role) }.map { ["role": $0.role, "content": $0.content] } + [["role": "user", "content": userMessage]]]
            headers = ["Authorization": "Bearer " + config.apiKey]
        }
        let response = try await transport.send(HTTPUtilities.request(url: url, method: "POST", json: body, headers: headers)); try response.requireSuccess(); let json = try response.json()
        let content = config.protocol == .GEMINI_NATIVE ? json.array("candidates").first?.object("content").array("parts").map { $0.string("text") }.joined(separator: "\n") : json.array("choices").first?.object("message").string("content")
        guard let content, !content.trimmed.isEmpty else { throw NeonError.invalid("AI 返回为空") }; return Self.parseAiPlan(content)
    }
}
public enum CapabilityDomain: String, CaseIterable { case DIAGNOSTICS, SETTINGS, MUSIC, KTV, NAVIGATION, VIDEO, STYLE }
public struct AppCapability {
    public var id: String, domain: CapabilityDomain, description: String, paramsHint: String, isReadOnly: Bool
    public var execute: @MainActor (JSONValue) async throws -> String
    public init(id: String, domain: CapabilityDomain, description: String, paramsHint: String = "{}", isReadOnly: Bool = false, execute: @escaping @MainActor (JSONValue) async throws -> String) { self.id = id; self.domain = domain; self.description = description; self.paramsHint = paramsHint; self.isReadOnly = isReadOnly; self.execute = execute }
}
@MainActor public final class AppCapabilityRegistry {
    public private(set) var capabilities: [AppCapability] = []
    public init() {}
    public func register(_ capability: AppCapability) { capabilities.removeAll { $0.id == capability.id }; capabilities.append(capability) }
    public func renderToolPrompt() -> String { capabilities.map { "\($0.id) \($0.paramsHint): \($0.description)" }.joined(separator: "\n") }
    public func dispatch(_ action: AiToolAction) async throws -> String {
        guard let capability = capabilities.first(where: { $0.id == action.tool }) else { throw NeonError.invalid("未知工具: \(action.tool)") }
        return try await capability.execute(action.args)
    }
}
@MainActor public protocol VoiceEngine: AnyObject {
    var onTranscript: ((String, Bool) -> Void)? { get set }
    var onState: ((VoiceAgentState) -> Void)? { get set }
    func startListening() async throws
    func stopListening()
    func speak(_ text: String)
    func interrupt()
}
