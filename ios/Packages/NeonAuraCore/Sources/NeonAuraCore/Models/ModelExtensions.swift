import Foundation

public extension Date {
    static var nowMilliseconds: Int64 { Int64(Date().timeIntervalSince1970 * 1000) }
}
public extension String {
    var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
    func replacingRegex(_ pattern: String, with replacement: String = "") -> String {
        replacingOccurrences(of: pattern, with: replacement, options: .regularExpression)
    }
    func matches(_ pattern: String) -> [[String]] {
        guard let regex = try? NSRegularExpression(pattern: pattern) else { return [] }
        return regex.matches(in: self, range: NSRange(startIndex..., in: self)).map { match in
            (0..<match.numberOfRanges).map { Range(match.range(at: $0), in: self).map { String(self[$0]) } ?? "" }
        }
    }
}
public enum NeonError: LocalizedError, Equatable {
    case invalid(String), http(Int), unavailable(String)
    public var errorDescription: String? {
        switch self { case .invalid(let s), .unavailable(let s): return s; case .http(let c): return "HTTP \(c)" }
    }
}
public enum JSONValue: Codable, Equatable, Sendable {
    case string(String), number(Double), bool(Bool), object([String: JSONValue]), array([JSONValue]), null
    public init(from decoder: Decoder) throws {
        let c = try decoder.singleValueContainer()
        if c.decodeNil() { self = .null }
        else if let v = try? c.decode(Bool.self) { self = .bool(v) }
        else if let v = try? c.decode(Double.self) { self = .number(v) }
        else if let v = try? c.decode(String.self) { self = .string(v) }
        else if let v = try? c.decode([String: JSONValue].self) { self = .object(v) }
        else { self = .array(try c.decode([JSONValue].self)) }
    }
    public func encode(to encoder: Encoder) throws {
        var c = encoder.singleValueContainer()
        switch self { case .string(let v): try c.encode(v); case .number(let v): try c.encode(v); case .bool(let v): try c.encode(v); case .object(let v): try c.encode(v); case .array(let v): try c.encode(v); case .null: try c.encodeNil() }
    }
    public var string: String? { if case .string(let s) = self { return s }; return nil }
    public var number: Double? { if case .number(let s) = self { return s }; return nil }
    public var boolean: Bool? { if case .bool(let s) = self { return s }; return nil }
    public var object: [String: JSONValue] { if case .object(let s) = self { return s }; return [:] }
    public subscript(_ key: String) -> JSONValue { object[key] ?? .null }
}

public enum MediaFileParser {
    public static let videoExtensions: Set<String> = ["mp4", "mkv", "mov", "webm", "avi", "m4v", "ts", "flv", "mpg", "mpeg"]
    public static let audioExtensions: Set<String> = ["flac", "mp3", "m4a", "aac", "ogg", "opus", "wav", "alac", "wma"]
    public static let subtitleExtensions: Set<String> = ["lrc", "srt", "ass", "ssa", "vtt"]
    public static func isVideoFile(_ name: String) -> Bool { videoExtensions.contains((name as NSString).pathExtension.lowercased()) }
    public static func isAudioFile(_ name: String) -> Bool { audioExtensions.contains((name as NSString).pathExtension.lowercased()) }
    public static func isSubtitleFile(_ name: String) -> Bool { subtitleExtensions.contains((name as NSString).pathExtension.lowercased()) }
    public static func parseTitleAndArtist(_ fileName: String) -> (title: String, artist: String) {
        let base = (fileName as NSString).deletingPathExtension.trimmed
        let clean = base.replacingRegex("(?i)\\[(?:4K|1080P|720P|KTV|MV|HD|原版|伴奏|国语|粤语|Hi-Res).*?\\]").replacingRegex("(?i)\\((?:KTV|MV|Official.*?|HD|4K)\\)").trimmed
        for separator in [" - ", " – ", " — ", "-"] {
            if let r = clean.range(of: separator) {
                let artist = String(clean[..<r.lowerBound]).trimmed, title = String(clean[r.upperBound...]).trimmed
                if !artist.isEmpty && !title.isEmpty { return (title, artist) }
            }
        }
        return (clean.isEmpty ? base : clean, "未知歌手")
    }
    public static func normalizeSongKey(title: String, artist: String) -> String {
        title.lowercased().replacingRegex("[^\\p{L}\\p{N}]") + "|" + artist.lowercased().replacingOccurrences(of: "未知歌手", with: "").replacingRegex("[^\\p{L}\\p{N}]")
    }
    public static func formatDurationMs(_ ms: Int64) -> String { ms <= 0 ? "--:--" : String(format: "%02lld:%02lld", ms / 60000, ms / 1000 % 60) }
    public static func formatFileSize(_ bytes: Int64) -> String {
        guard bytes > 0 else { return "--" }
        if bytes >= 1_073_741_824 { return String(format: "%.2f GB", Double(bytes) / 1_073_741_824) }
        if bytes >= 1_048_576 { return String(format: "%.1f MB", Double(bytes) / 1_048_576) }
        if bytes >= 1024 { return String(format: "%.0f KB", Double(bytes) / 1024) }
        return "\(bytes) B"
    }
    public static func formatShortContainer(_ raw: String?, preferAudio: Bool = true) -> String? {
        guard let raw, !raw.trimmed.isEmpty else { return nil }
        let tokens = raw.lowercased().components(separatedBy: CharacterSet(charactersIn: ",;/ ")).filter { !$0.isEmpty }
        let priority = preferAudio ? ["flac", "alac", "m4a", "aac", "mp3", "opus", "ogg", "wav", "wma", "mp4", "mkv", "mov"] : ["mkv", "matroska", "mp4", "mov", "webm", "avi", "m4v", "ts", "flv"]
        let picked = priority.first(where: tokens.contains) ?? tokens.first ?? ""
        return picked == "matroska" ? "MKV" : picked == "mpegts" ? "TS" : String(picked.uppercased().prefix(6))
    }
}
public extension JellyfinConfig {
    var isConfigured: Bool { !serverUrl.trimmed.isEmpty && (!apiKey.trimmed.isEmpty || !username.trimmed.isEmpty) }
    var effectiveUserDisplayName: String { displayName.trimmed.isEmpty ? username.trimmed : displayName.trimmed }
}
public extension MusicPlaybackSchedule {
    var hasActiveRule: Bool { enabled && (startEnabled || stopEnabled) }
    func formatStartTime() -> String { String(format: "%02d:%02d", min(23, max(0, startHour)), min(59, max(0, startMinute))) }
    func formatStopTime() -> String { String(format: "%02d:%02d", min(23, max(0, stopHour)), min(59, max(0, stopMinute))) }
    func shortBadgeLabel() -> String { !hasActiveRule ? "" : startEnabled && stopEnabled ? "\(formatStartTime())-\(formatStopTime())" : startEnabled ? "开 \(formatStartTime())" : "停 \(formatStopTime())" }
    func isCurrentTimeInWindow(nowHour: Int, nowMinute: Int) -> Bool {
        guard enabled && startEnabled && stopEnabled else { return false }
        let now = max(0, min(23, nowHour)) * 60 + max(0, min(59, nowMinute)), start = startHour * 60 + startMinute, stop = stopHour * 60 + stopMinute
        return start == stop ? false : start < stop ? now >= start && now < stop : now >= start || now < stop
    }
}
public extension JellyfinVideoItem {
    var isSeries: Bool { itemType.lowercased() == "series" }
    var isSeason: Bool { itemType.lowercased() == "season" }
    var isEpisode: Bool { itemType.lowercased() == "episode" }
    var displaySubtitle: String {
        if isEpisode { return [seriesName, seasonNumber.map { String(format: "S%02d", $0) }, episodeNumber.map { String(format: "E%02d", $0) }].compactMap { $0 }.joined(separator: " · ") }
        return [year.map(String.init), communityRating.map { String(format: "★ %.1f", $0) }, durationMs > 0 ? MediaFileParser.formatDurationMs(durationMs) : nil].compactMap { $0 }.joined(separator: " · ")
    }
}
public extension JellyfinLibraryView {
    var isAudiobook: Bool { ["books", "audiobooks"].contains(collectionType.lowercased()) || ["有声", "听书", "book"].contains(where: name.lowercased().contains) }
    var typeBadge: String { isAudiobook ? "有声书" : collectionType == "music" ? "音乐" : collectionType == "playlists" ? "歌单" : "音频库" }
}
public extension JellyfinVideoLibrary { var typeBadge: String { ["movies": "电影", "tvshows": "剧集", "homevideos": "视频", "musicvideos": "MV"][collectionType.lowercased()] ?? "影视" } }
public extension JellyfinTrack {
    var isAudiobook: Bool { itemType.lowercased() == "audiobook" }
    var isChartPreview: Bool { itemType.lowercased() == "chartpreview" }
}
public extension RemoteMediaItem { var id: String { "\(serverId):\(remotePath)" } }
extension RemoteMediaItem: Identifiable {}
public extension SubtitleCue { var id: String { "\(startMs):\(endMs):\(text)" } }
extension SubtitleCue: Identifiable {}
public extension MusicUiState {
    var currentTrack: JellyfinTrack? { queue.indices.contains(currentIndex) ? queue[currentIndex] : nil }
    var selectedLibrary: JellyfinLibraryView? { libraries.first { $0.id == selectedLibraryId } }
}
