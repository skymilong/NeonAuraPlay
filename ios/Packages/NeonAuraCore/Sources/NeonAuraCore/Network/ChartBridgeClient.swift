import Foundation

/// Client for the optional `music-bridge` Chart Service protocol:
/// - Optional `Authorization: Bearer <token>`
/// - `GET  /api/v1/charts[?refresh=1]` (fallback `/charts`)
/// - `GET  /api/v1/charts/{id}[?refresh=1]` (fallback `/charts/{id}`)
/// - `POST /api/v1/requests` (fallbacks `/api/v1/charts/requests`, `/requests`)
/// - `GET  /api/v1/requests/{taskId}` (fallbacks `/api/v1/charts/requests/{taskId}`, `/requests/{taskId}`)
public final class ChartBridgeClient: @unchecked Sendable {
    private let transport: HTTPTransport

    public init(transport: HTTPTransport = URLSessionTransport()) {
        self.transport = transport
    }

    public func fetchCharts(config: ChartBridgeConfig, forceRefresh: Bool = false) async throws -> [MusicChartSummary] {
        let base = try Self.normalizeBaseUrl(config.baseUrl)
        let suffix = forceRefresh ? "?refresh=1" : ""
        let data = try await executeGetWithFallbacks(
            urls: [
                "\(base)/api/v1/charts\(suffix)",
                "\(base)/charts\(suffix)"
            ],
            token: config.token,
            actionLabel: "获取榜单列表"
        )
        return try Self.parseChartsJson(data, baseUrl: base)
    }

    public func fetchChartDetail(config: ChartBridgeConfig, chartId: String, forceRefresh: Bool = false) async throws -> MusicChartDetail {
        let base = try Self.normalizeBaseUrl(config.baseUrl)
        let encodedId = Self.encodePathSegment(chartId.trimmed)
        let suffix = forceRefresh ? "?refresh=1" : ""
        let data = try await executeGetWithFallbacks(
            urls: [
                "\(base)/api/v1/charts/\(encodedId)\(suffix)",
                "\(base)/charts/\(encodedId)\(suffix)"
            ],
            token: config.token,
            actionLabel: "获取榜单详情"
        )
        return try Self.parseChartDetailJson(data, baseUrl: base, fallbackId: chartId)
    }

    public func requestTrackImport(
        config: ChartBridgeConfig,
        title: String,
        artist: String,
        album: String? = nil,
        sourceRef: String? = nil
    ) async throws -> ChartImportTaskResult {
        let base = try Self.normalizeBaseUrl(config.baseUrl)
        var payload: [String: Any] = ["title": title.trimmed]
        let cleanArtist = artist.trimmed
        if !cleanArtist.isEmpty && cleanArtist != "未知歌手" {
            payload["artist"] = cleanArtist
        }
        if let cleanAlbum = album?.trimmed, !cleanAlbum.isEmpty {
            payload["album"] = cleanAlbum
        }
        if let cleanRef = sourceRef?.trimmed, !cleanRef.isEmpty {
            payload["sourceRef"] = cleanRef
        }
        let data = try await executePostWithFallbacks(
            urls: [
                "\(base)/api/v1/requests",
                "\(base)/api/v1/charts/requests",
                "\(base)/requests"
            ],
            token: config.token,
            body: payload,
            actionLabel: "提交补全任务"
        )
        return try Self.parseImportResponseJson(data)
    }

    public func pollImportTask(config: ChartBridgeConfig, taskId: String) async throws -> ChartImportPollResult {
        let base = try Self.normalizeBaseUrl(config.baseUrl)
        let encodedId = Self.encodePathSegment(taskId.trimmed)
        let data = try await executeGetWithFallbacks(
            urls: [
                "\(base)/api/v1/requests/\(encodedId)",
                "\(base)/api/v1/charts/requests/\(encodedId)",
                "\(base)/requests/\(encodedId)"
            ],
            token: config.token,
            actionLabel: "查询补全进度"
        )
        return try Self.parseImportPollJson(data, fallbackTaskId: taskId)
    }

    // MARK: - HTTP Execution with 404 Path Fallbacks

    private func buildHeaders(token: String) -> [String: String] {
        var headers = ["Accept": "application/json"]
        let bearer = Self.buildBearerAuthHeader(token)
        if !bearer.isEmpty {
            headers["Authorization"] = bearer
        }
        return headers
    }

    private func executeGetWithFallbacks(urls: [String], token: String, actionLabel: String) async throws -> Data {
        let candidates = Self.deduplicated(urls)
        var lastStatus = 0
        var lastBody = ""
        for (idx, rawUrl) in candidates.enumerated() {
            guard let url = URL(string: rawUrl) else { continue }
            let req = try HTTPUtilities.request(url: url, method: "GET", headers: buildHeaders(token: token))
            let resp = try await transport.send(req)
            if (200..<300).contains(resp.status) {
                return resp.data
            }
            let bodyText = String(data: resp.data, encoding: .utf8) ?? ""
            lastStatus = resp.status
            lastBody = bodyText
            if resp.status != 404 || idx == candidates.count - 1 {
                throw NeonError.invalid(Self.buildHttpErrorMessage(actionLabel: actionLabel, status: resp.status, body: bodyText))
            }
        }
        throw NeonError.invalid(Self.buildHttpErrorMessage(actionLabel: actionLabel, status: lastStatus, body: lastBody))
    }

    private func executePostWithFallbacks(urls: [String], token: String, body: [String: Any], actionLabel: String) async throws -> Data {
        let candidates = Self.deduplicated(urls)
        var lastStatus = 0
        var lastBody = ""
        for (idx, rawUrl) in candidates.enumerated() {
            guard let url = URL(string: rawUrl) else { continue }
            let req = try HTTPUtilities.request(url: url, method: "POST", json: body, headers: buildHeaders(token: token))
            let resp = try await transport.send(req)
            if (200..<300).contains(resp.status) {
                return resp.data
            }
            let bodyText = String(data: resp.data, encoding: .utf8) ?? ""
            lastStatus = resp.status
            lastBody = bodyText
            if resp.status != 404 || idx == candidates.count - 1 {
                throw NeonError.invalid(Self.buildHttpErrorMessage(actionLabel: actionLabel, status: resp.status, body: bodyText))
            }
        }
        throw NeonError.invalid(Self.buildHttpErrorMessage(actionLabel: actionLabel, status: lastStatus, body: lastBody))
    }

    private static func deduplicated(_ list: [String]) -> [String] {
        var seen = Set<String>()
        return list.filter { seen.insert($0).inserted }
    }

    private static func encodePathSegment(_ raw: String) -> String {
        var allowed = CharacterSet.urlPathAllowed
        allowed.remove(charactersIn: "/?&#+")
        return raw.addingPercentEncoding(withAllowedCharacters: allowed) ?? raw
    }

    public static func buildHttpErrorMessage(actionLabel: String, status: Int, body: String) -> String {
        var serverMsg = ""
        if let data = body.data(using: .utf8),
           let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] {
            let candidates = [obj.string("errorMessage"), obj.string("message"), obj.string("error")]
            serverMsg = candidates.first(where: { !$0.trimmed.isEmpty })?.trimmed ?? ""
        }
        if status == 401 || status == 403 {
            return "\(actionLabel) 鉴权失败 (HTTP \(status))，请检查 Bearer Token"
        }
        if !serverMsg.isEmpty {
            return "\(actionLabel) 失败：\(serverMsg) (HTTP \(status))"
        }
        return "\(actionLabel) 失败 (HTTP \(status))"
    }

    // MARK: - Pure Static Helpers & Parsers

    public static func buildBearerAuthHeader(_ token: String) -> String {
        let clean = token.trimmed
        guard !clean.isEmpty else { return "" }
        if clean.lowercased().hasPrefix("bearer ") {
            return clean
        }
        return "Bearer \(clean)"
    }

    /// Normalizes user-entered service URL, stripping trailing slashes and accidental
    /// `/api/v1`, `/api/v1/charts`, `/api/v1/requests`, or `/charts` suffixes.
    public static func normalizeBaseUrl(_ raw: String) throws -> String {
        var cleaned = raw.trimmed
        guard !cleaned.isEmpty else { throw NeonError.invalid("请输入榜单服务地址") }
        let lowerPrefix = cleaned.lowercased()
        if !lowerPrefix.hasPrefix("http://") && !lowerPrefix.hasPrefix("https://") {
            cleaned = "http://\(cleaned)"
        }
        cleaned = cleaned.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        let lower = cleaned.lowercased()
        for suffix in ["/api/v1/charts", "/api/v1/requests", "/api/v1", "/charts"] {
            if lower.hasSuffix(suffix) {
                cleaned = String(cleaned.dropLast(suffix.count))
                break
            }
        }
        cleaned = cleaned.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        guard URL(string: cleaned)?.host != nil else {
            throw NeonError.invalid("服务地址格式不正确")
        }
        return cleaned
    }

    public static func resolveSourceDisplayName(sourceName: String?, source: String?) -> String {
        let explicit = sourceName?.trimmed ?? ""
        if !explicit.isEmpty && explicit.lowercased() != "null" { return explicit }
        let code = source?.trimmed ?? ""
        switch code.lowercased() {
        case "netease", "wy", "ncm": return "网易云音乐"
        case "qq", "qqmusic", "tx": return "QQ音乐"
        case "migu", "mg": return "咪咕音乐"
        case "kuwo", "kw": return "酷我音乐"
        case "kugou", "kg": return "酷狗音乐"
        case "apple", "applemusic": return "Apple Music"
        case "spotify": return "Spotify"
        default: return code
        }
    }

    public static func formatUpdatedAt(_ raw: String?) -> String {
        let trimmed = raw?.trimmed ?? ""
        if trimmed.isEmpty || trimmed.lowercased() == "null" { return "" }
        if trimmed.contains("T") {
            let isoFrac = ISO8601DateFormatter()
            isoFrac.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
            let isoPlain = ISO8601DateFormatter()
            isoPlain.formatOptions = [.withInternetDateTime]
            if let date = isoFrac.date(from: trimmed) ?? isoPlain.date(from: trimmed) {
                let out = DateFormatter()
                out.locale = Locale.current
                out.timeZone = TimeZone.current
                out.dateFormat = "MM-dd HH:mm"
                return out.string(from: date)
            }
        }
        return trimmed
    }

    public static func resolveUrl(baseUrl: String, rawUrl: String?) -> String? {
        let trimmed = rawUrl?.trimmed ?? ""
        if trimmed.isEmpty || trimmed.lowercased() == "null" { return nil }
        let lower = trimmed.lowercased()
        if lower.hasPrefix("http://") || lower.hasPrefix("https://") {
            return trimmed
        }
        let cleanBase = baseUrl.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        if cleanBase.isEmpty { return trimmed }
        if trimmed.hasPrefix("//") {
            let scheme = cleanBase.lowercased().hasPrefix("https://") ? "https:" : "http:"
            return "\(scheme)\(trimmed)"
        }
        if trimmed.hasPrefix("/") {
            if let comps = URLComponents(string: cleanBase), let scheme = comps.scheme, let host = comps.host {
                let portPart = comps.port.map { ":\($0)" } ?? ""
                return "\(scheme)://\(host)\(portPart)\(trimmed)"
            }
            return "\(cleanBase)\(trimmed)"
        }
        return "\(cleanBase)/\(trimmed)"
    }

    private static func firstNonEmpty(_ dict: [String: Any], keys: [String]) -> String {
        for key in keys {
            let val = dict.string(key).trimmed
            if !val.isEmpty && val.lowercased() != "null" { return val }
        }
        return ""
    }

    private static func firstInt(_ dict: [String: Any], keys: [String], defaultValue: Int = 0) -> Int {
        for key in keys {
            if let n = dict[key] as? NSNumber { return n.intValue }
            if let s = dict[key] as? String, let i = Int(s.trimmed) { return i }
        }
        return defaultValue
    }

    private static func firstInt64(_ dict: [String: Any], keys: [String]) -> Int64? {
        for key in keys {
            if let n = dict[key] as? NSNumber { return n.int64Value }
            if let s = dict[key] as? String, let i = Int64(s.trimmed) { return i }
        }
        return nil
    }

    private static func firstBool(_ dict: [String: Any], keys: [String]) -> Bool {
        for key in keys {
            if let b = dict[key] as? Bool { return b }
            if let n = dict[key] as? NSNumber { return n.boolValue }
        }
        return false
    }

    public static func parseChartsJson(_ data: Data, baseUrl: String) throws -> [MusicChartSummary] {
        guard !data.isEmpty else { return [] }
        let raw = try JSONSerialization.jsonObject(with: data)
        let array: [[String: Any]]
        if let list = raw as? [[String: Any]] {
            array = list
        } else if let root = raw as? [String: Any] {
            if let charts = root["charts"] as? [[String: Any]] {
                array = charts
            } else if let nested = (root["data"] as? [String: Any])?["charts"] as? [[String: Any]] {
                array = nested
            } else if let items = root["items"] as? [[String: Any]] {
                array = items
            } else {
                array = []
            }
        } else {
            array = []
        }

        return array.compactMap { obj in
            let id = obj.string("id").trimmed
            let name = obj.string("name").trimmed
            guard !id.isEmpty && !name.isEmpty else { return nil }

            let previewsRaw = (obj["previewTracks"] as? [[String: Any]])
                ?? (obj["preview_tracks"] as? [[String: Any]])
                ?? (obj["previews"] as? [[String: Any]])
                ?? []
            let previews: [ChartPreviewTrack] = previewsRaw.enumerated().compactMap { idx, pObj in
                let pTitle = pObj.string("title").trimmed
                guard !pTitle.isEmpty else { return nil }
                let rank = max(1, firstInt(pObj, keys: ["rank"], defaultValue: idx + 1))
                let artist = pObj.string("artist").trimmed
                return ChartPreviewTrack(rank: rank, title: pTitle, artist: artist.isEmpty ? "未知歌手" : artist)
            }

            let displaySource = resolveSourceDisplayName(
                sourceName: firstNonEmpty(obj, keys: ["sourceName", "source_name"]),
                source: obj.string("source")
            )
            return MusicChartSummary(
                id: id,
                name: name,
                source: displaySource,
                coverUrl: resolveUrl(baseUrl: baseUrl, rawUrl: firstNonEmpty(obj, keys: ["coverUrl", "cover_url"])),
                updatedAt: formatUpdatedAt(firstNonEmpty(obj, keys: ["updatedAt", "updated_at"])),
                trackCount: max(0, firstInt(obj, keys: ["trackCount", "track_count"], defaultValue: 0)),
                matchedCount: max(0, firstInt(obj, keys: ["matchedCount", "matched_count"], defaultValue: 0)),
                previewTracks: Array(previews.prefix(4))
            )
        }
    }

    public static func parseChartDetailJson(_ data: Data, baseUrl: String, fallbackId: String = "") throws -> MusicChartDetail {
        let rawObj = (try JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        let root: [String: Any]
        if let nested = rawObj["data"] as? [String: Any], (nested["tracks"] != nil || nested["id"] != nil) {
            root = nested
        } else {
            root = rawObj
        }
        let tracksArr = (root["tracks"] as? [[String: Any]]) ?? (root["items"] as? [[String: Any]]) ?? []
        let tracks: [MusicChartTrack] = tracksArr.enumerated().compactMap { idx, obj in
            let title = obj.string("title").trimmed
            guard !title.isEmpty else { return nil }
            let jfIdStr = firstNonEmpty(obj, keys: ["jellyfinItemId", "jellyfin_item_id"])
            let jfId = jfIdStr.isEmpty ? nil : jfIdStr
            let streamUrl = resolveUrl(baseUrl: baseUrl, rawUrl: firstNonEmpty(obj, keys: ["streamUrl", "stream_url"]))
            let rawStatus = ChartImportStatus.fromWire(firstNonEmpty(obj, keys: ["importStatus", "import_status"]))
            let effectiveStatus: ChartImportStatus = jfId != nil ? .DONE : rawStatus
            let durationMs: Int64
            if let d = firstInt64(obj, keys: ["durationMs", "duration_ms"]) {
                durationMs = max(0, d)
            } else if let d = firstInt64(obj, keys: ["duration"]) {
                durationMs = max(0, (1...10_000).contains(d) ? d * 1000 : d)
            } else {
                durationMs = 0
            }
            let artistRaw = obj.string("artist").trimmed
            let sourceRefRaw = firstNonEmpty(obj, keys: ["sourceRef", "source_ref"])
            return MusicChartTrack(
                rank: max(1, firstInt(obj, keys: ["rank"], defaultValue: idx + 1)),
                title: title,
                artist: artistRaw.isEmpty ? "未知歌手" : artistRaw,
                album: obj.string("album").trimmed,
                durationMs: durationMs,
                coverUrl: resolveUrl(baseUrl: baseUrl, rawUrl: firstNonEmpty(obj, keys: ["coverUrl", "cover_url"])),
                jellyfinItemId: jfId,
                streamUrl: streamUrl,
                importStatus: effectiveStatus,
                sourceRef: sourceRefRaw.isEmpty ? nil : sourceRefRaw
            )
        }

        let matchedFromTracks = tracks.filter { !($0.jellyfinItemId?.trimmed.isEmpty ?? true) }.count
        let displaySource = resolveSourceDisplayName(
            sourceName: firstNonEmpty(root, keys: ["sourceName", "source_name"]),
            source: root.string("source")
        )
        let id = root.string("id").trimmed
        let name = root.string("name").trimmed
        let parsedTrackCount = firstInt(root, keys: ["trackCount", "track_count"], defaultValue: tracks.count)
        let parsedMatchedCount = firstInt(root, keys: ["matchedCount", "matched_count"], defaultValue: matchedFromTracks)
        return MusicChartDetail(
            id: id.isEmpty ? fallbackId : id,
            name: name.isEmpty ? "热门榜单" : name,
            source: displaySource,
            coverUrl: resolveUrl(baseUrl: baseUrl, rawUrl: firstNonEmpty(root, keys: ["coverUrl", "cover_url"])),
            updatedAt: formatUpdatedAt(firstNonEmpty(root, keys: ["updatedAt", "updated_at"])),
            trackCount: parsedTrackCount > 0 ? parsedTrackCount : tracks.count,
            matchedCount: max(parsedMatchedCount, matchedFromTracks),
            tracks: tracks
        )
    }

    public static func parseImportResponseJson(_ data: Data) throws -> ChartImportTaskResult {
        let rawObj = (try JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        let root = (rawObj["data"] as? [String: Any]) ?? rawObj
        let taskId = firstNonEmpty(root, keys: ["taskId", "task_id"])
        let rawStatusStr = root.string("status").trimmed
        let alreadyInLib = rawStatusStr.lowercased() == "already_in_library"
            || firstBool(root, keys: ["alreadyInLibrary", "already_in_library"])
        let jfIdStr = firstNonEmpty(root, keys: ["jellyfinItemId", "jellyfin_item_id"])
        let jfId = jfIdStr.isEmpty ? nil : jfIdStr
        let parsedStatus = ChartImportStatus.fromWire(rawStatusStr)
        let effectiveStatus: ChartImportStatus
        if alreadyInLib || jfId != nil {
            effectiveStatus = .DONE
        } else if parsedStatus != .NONE {
            effectiveStatus = parsedStatus
        } else {
            effectiveStatus = .PENDING
        }
        return ChartImportTaskResult(
            taskId: taskId,
            status: effectiveStatus,
            message: root.string("message").trimmed,
            errorMessage: firstNonEmpty(root, keys: ["errorMessage", "error_message"]),
            jellyfinItemId: jfId,
            alreadyInLibrary: alreadyInLib
        )
    }

    public static func parseImportPollJson(_ data: Data, fallbackTaskId: String = "") throws -> ChartImportPollResult {
        let rawObj = (try JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        let root = (rawObj["data"] as? [String: Any]) ?? rawObj
        let parsedId = firstNonEmpty(root, keys: ["taskId", "task_id"])
        let taskId = parsedId.isEmpty ? fallbackTaskId : parsedId
        let jfIdStr = firstNonEmpty(root, keys: ["jellyfinItemId", "jellyfin_item_id"])
        let jfId = jfIdStr.isEmpty ? nil : jfIdStr

        var rawProgress: Int? = nil
        if let num = root["progress"] as? NSNumber {
            let p = num.doubleValue
            if p > 0.0 && p <= 1.0 {
                rawProgress = min(100, max(0, Int(p * 100.0)))
            } else if p >= 0.0 {
                rawProgress = min(100, max(0, Int(p)))
            }
        }

        let parsedStatus = ChartImportStatus.fromWire(root.string("status"))
        let effectiveStatus: ChartImportStatus = (jfId != nil && parsedStatus != .FAILED) ? .DONE : parsedStatus
        let msgRaw = root.string("message").trimmed
        let errRaw = firstNonEmpty(root, keys: ["errorMessage", "error_message"])
        return ChartImportPollResult(
            taskId: taskId,
            status: effectiveStatus,
            progress: rawProgress,
            jellyfinItemId: jfId,
            message: (!msgRaw.isEmpty && msgRaw.lowercased() != "null") ? msgRaw : nil,
            errorMessage: errRaw.isEmpty ? nil : errRaw
        )
    }
}
