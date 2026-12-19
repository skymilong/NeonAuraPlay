import Foundation

public enum SubtitleParser {
    public static func parse(_ content: String, formatHint: String? = nil) -> [SubtitleCue] {
        let text = content.trimmed
        guard !text.isEmpty else { return [] }
        let format = formatHint?.lowercased().trimmingCharacters(in: CharacterSet(charactersIn: ".")) ?? (text.uppercased().hasPrefix("WEBVTT") ? "vtt" : text.contains("Dialogue:") ? "ass" : text.contains("-->") ? "srt" : "lrc")
        switch format { case "lrc": return parseLrc(text); case "srt": return parseSrt(text); case "vtt": return parseVtt(text); case "ass", "ssa": return parseAss(text); default: let lrc = parseLrc(text); return lrc.isEmpty ? parseSrt(text) : lrc }
    }
    static func milliseconds(_ time: String) -> Int64 {
        let parts = time.replacingOccurrences(of: ",", with: ".").split(separator: ":").map(String.init)
        guard parts.count >= 2, let seconds = Double(parts.last ?? "") else { return 0 }
        let minutes = Double(parts[parts.count - 2]) ?? 0, hours = parts.count == 3 ? Double(parts[0]) ?? 0 : 0
        return Int64((hours * 3600 + minutes * 60 + seconds) * 1000 + 0.001)
    }
    public static func parseLrc(_ text: String) -> [SubtitleCue] {
        var entries: [(Int64, String)] = []
        let pattern = "\\[(\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?)\\]"
        for line in text.components(separatedBy: .newlines) {
            let matches = line.matches(pattern)
            let lyric = line.replacingRegex(pattern).replacingRegex("<\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?>").trimmed
            guard !lyric.isEmpty else { continue }
            for match in matches {
                var time = match[1]
                if time.filter({ $0 == ":" }).count == 2, let r = time.range(of: ":", options: .backwards) { time.replaceSubrange(r, with: ".") }
                entries.append((milliseconds(time), lyric))
            }
        }
        entries.sort { $0.0 < $1.0 }
        return entries.enumerated().map { i, entry in SubtitleCue(startMs: entry.0, endMs: max((i + 1 < entries.count ? entries[i + 1].0 : entry.0 + 6000) - 60, entry.0 + 800), text: entry.1) }
    }
    public static func parseSrt(_ text: String) -> [SubtitleCue] {
        let normalized = text.replacingOccurrences(of: "\r\n", with: "\n")
        let blocks = normalized.components(separatedBy: "\n\n")
        return blocks.compactMap { block in
            let lines = block.components(separatedBy: "\n").map(\.trimmed).filter { !$0.isEmpty }
            guard let index = lines.firstIndex(where: { $0.contains("-->") }), index + 1 < lines.count,
                  let match = lines[index].matches("(\\d{1,2}:\\d{2}:\\d{2}[,.]\\d{1,3})\\s*-->\\s*(\\d{1,2}:\\d{2}:\\d{2}[,.]\\d{1,3})").first else { return nil }
            let start = milliseconds(match[1]), end = milliseconds(match[2]), body = lines.dropFirst(index + 1).joined(separator: "\n").replacingRegex("<[^>]+>").trimmed
            guard !body.isEmpty else { return nil }
            return SubtitleCue(startMs: start, endMs: max(end, start + 500), text: body)
        }.sorted { $0.startMs < $1.startMs }
    }
    public static func parseVtt(_ text: String) -> [SubtitleCue] {
        parseSrt(text.replacingRegex("(?m)(?<![:\\d])(\\d{2}:\\d{2}\\.\\d{3})", with: "00:$1"))
    }
    public static func parseAss(_ text: String) -> [SubtitleCue] {
        text.components(separatedBy: .newlines).compactMap { line in
            guard line.trimmed.lowercased().hasPrefix("dialogue:") else { return nil }
            let payload = String(line.dropFirst(line.firstIndex(of: ":").map { line.distance(from: line.startIndex, to: $0) + 1 } ?? 0))
            let fields = payload.split(separator: ",", maxSplits: 9, omittingEmptySubsequences: false).map(String.init)
            guard fields.count == 10 else { return nil }
            let start = milliseconds(fields[1].trimmed), end = milliseconds(fields[2].trimmed)
            let body = fields[9].replacingRegex("\\{[^}]*\\}").replacingOccurrences(of: "\\N", with: "\n").replacingOccurrences(of: "\\n", with: "\n").replacingOccurrences(of: "\\h", with: " ").trimmed
            return body.isEmpty ? nil : SubtitleCue(startMs: start, endMs: max(end, start + 500), text: body)
        }.sorted { $0.startMs < $1.startMs }
    }
    public static func findActiveCueIndex(_ cues: [SubtitleCue], positionMs: Int64, offsetMs: Int64 = 0) -> Int {
        let adjusted = positionMs + offsetMs
        var low = 0, high = cues.count - 1, candidate = -1
        while low <= high {
            let mid = (low + high) / 2
            if adjusted < cues[mid].startMs { high = mid - 1 } else { candidate = mid; low = mid + 1 }
        }
        return candidate >= 0 && adjusted <= cues[candidate].endMs + 2500 ? candidate : -1
    }
}

public final class SubtitleSearchService {
    private let openList: OpenListWebDavClient
    private let http: HTTPTransport
    public init(openListClient: OpenListWebDavClient, transport: HTTPTransport = URLSessionTransport()) { openList = openListClient; http = transport }
    public func findSameDirectorySubtitles(server: MediaServerEntity, videoRemotePath: String) async throws -> [SubtitleCandidate] {
        let parent = (videoRemotePath as NSString).deletingLastPathComponent, base = ((videoRemotePath as NSString).lastPathComponent as NSString).deletingPathExtension.lowercased()
        return try await openList.listDirectory(server: server, path: parent).filter(\.isSubtitle).sorted { a, b in
            func score(_ item: RemoteMediaItem) -> Int { let s = (item.name as NSString).deletingPathExtension.lowercased(); return s == base ? 100 : s.hasPrefix(base) || base.hasPrefix(s) ? 80 : 20 }
            return score(a) > score(b)
        }.map { SubtitleCandidate(id: "openlist_dir:\($0.remotePath)", title: $0.name, artist: parent, format: ($0.name as NSString).pathExtension, sourceType: .OPENLIST_SAME_DIR, remotePath: $0.remotePath, serverId: server.id) }
    }
    public func searchOpenListSubtitles(server: MediaServerEntity, keyword: String) async throws -> [SubtitleCandidate] {
        try await openList.searchMedia(server: server, keyword: keyword, videosOnly: false).filter(\.isSubtitle).prefix(20).map { SubtitleCandidate(id: "openlist_search:\($0.remotePath)", title: $0.name, artist: $0.parentPath, format: ($0.name as NSString).pathExtension, sourceType: .OPENLIST_SEARCH, remotePath: $0.remotePath, serverId: server.id) }
    }
    public func searchLrcLibOnline(query: String) async throws -> [SubtitleCandidate] {
        let url = try HTTPUtilities.url(base: "https://lrclib.net", path: "/api/search", query: ["q": query.trimmed])
        var request = URLRequest(url: url); request.setValue("NeonAuraPlay/1.0.5", forHTTPHeaderField: "User-Agent")
        let response = try await http.send(request); try response.requireSuccess()
        let rows = try JSONSerialization.jsonObject(with: response.data) as? [[String: Any]] ?? []
        return rows.enumerated().compactMap { index, row in
            let synced = row["syncedLyrics"] as? String, plain = row["plainLyrics"] as? String
            guard let content = synced?.isEmpty == false ? synced : plain, !content.isEmpty else { return nil }
            let lrc = synced?.isEmpty == false ? content : content.components(separatedBy: .newlines).filter { !$0.trimmed.isEmpty }.enumerated().map { String(format: "[%02d:%02d.00]%@", $0.offset * 4 / 60, $0.offset * 4 % 60, $0.element) }.joined(separator: "\n")
            return SubtitleCandidate(id: "lrclib:\(row["id"] ?? index)", title: row["trackName"] as? String ?? query, artist: row["artistName"] as? String ?? "未知歌手", format: "lrc", sourceType: .LRCLIB_ONLINE, rawContent: lrc, durationSec: (row["duration"] as? NSNumber)?.intValue)
        }
    }
}
