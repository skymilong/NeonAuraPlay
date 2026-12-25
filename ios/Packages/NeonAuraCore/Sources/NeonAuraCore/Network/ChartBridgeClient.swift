import Foundation

/// Thrown when the configured `music-bridge` service responds with 404/405/501 or
/// non-JSON catch-all HTML on all external search endpoints.
public struct ExternalSearchEndpointUnavailableError: LocalizedError, Equatable, Sendable {
    public let message: String
    public init(_ message: String) { self.message = message }
    public var errorDescription: String? { message }
}

/// Client for the optional `music-bridge` extension service protocol:
/// - Optional `Authorization: Bearer <token>`
/// - `GET    /api/v1/charts[?refresh=1]`
/// - `GET    /api/v1/charts/{id}[?refresh=1]`
/// - `GET    /api/v1/search?q={query}&limit={limit}`
/// - `POST   /api/v1/requests`
/// - `GET    /api/v1/requests/{taskId}`
/// - `POST   /api/v1/requests/{taskId}/approve`
/// - `POST   /api/v1/requests/{taskId}/resolve`
/// - `POST   /api/v1/requests/{taskId}/cancel`
/// - `POST   /api/v1/requests/{taskId}/retry`
/// - `POST   /api/v1/subscriptions/{albumId}?user={user}`
/// - `DELETE /api/v1/subscriptions/{albumId}?user={user}`
/// - `GET    /api/v1/subscriptions?user={user}`
/// - `GET    /api/v1/subscriptions/updates?user={user}&days=7&limit=30`
/// - `POST   /api/v1/subscriptions/ack`
public final class ChartBridgeClient: @unchecked Sendable {
    private let transport: HTTPTransport

    public init(transport: HTTPTransport = URLSessionTransport()) {
        self.transport = transport
    }

    // MARK: - Charts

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

    // MARK: - Import Tasks & Review Lifecycle (v1.0.9 / v1.0.12)

    public func requestTrackImport(
        config: ChartBridgeConfig,
        title: String,
        artist: String,
        album: String? = nil,
        sourceRef: String? = nil,
        force: Bool = false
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
        if force {
            payload["force"] = true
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

    /// Approves a metadata review task (`POST /api/v1/requests/{taskId}/approve`).
    public func approveImportTask(
        config: ChartBridgeConfig,
        taskId: String,
        title: String? = nil,
        artist: String? = nil,
        album: String? = nil
    ) async throws -> ChartImportPollResult {
        let base = try Self.normalizeBaseUrl(config.baseUrl)
        let encodedId = Self.encodePathSegment(taskId.trimmed)
        var payload: [String: Any] = [:]
        if let t = title?.trimmed, !t.isEmpty { payload["title"] = t }
        if let a = artist?.trimmed, !a.isEmpty { payload["artist"] = a }
        if let al = album?.trimmed, !al.isEmpty { payload["album"] = al }
        let data = try await executePostWithFallbacks(
            urls: [
                "\(base)/api/v1/requests/\(encodedId)/approve",
                "\(base)/api/v1/charts/requests/\(encodedId)/approve",
                "\(base)/requests/\(encodedId)/approve"
            ],
            token: config.token,
            body: payload,
            actionLabel: "审核通过入库"
        )
        if data.isEmpty || (String(data: data, encoding: .utf8)?.trimmed.isEmpty ?? true) {
            return ChartImportPollResult(taskId: taskId, status: .SCANNING)
        }
        return try Self.parseImportPollJson(data, fallbackTaskId: taskId)
    }

    /// Resolves a duplicate conflict review task (`POST /api/v1/requests/{taskId}/resolve`).
    /// `action` must be `"replace"`, `"keep"`, or `"cancel"`.
    public func resolveImportConflict(
        config: ChartBridgeConfig,
        taskId: String,
        action: String,
        title: String? = nil,
        artist: String? = nil,
        album: String? = nil
    ) async throws -> ChartImportPollResult {
        let base = try Self.normalizeBaseUrl(config.baseUrl)
        let encodedId = Self.encodePathSegment(taskId.trimmed)
        let cleanAction = action.trimmed.lowercased()
        var payload: [String: Any] = ["action": cleanAction]
        if cleanAction == "keep" {
            if let t = title?.trimmed, !t.isEmpty { payload["title"] = t }
            if let a = artist?.trimmed, !a.isEmpty { payload["artist"] = a }
            if let al = album?.trimmed, !al.isEmpty { payload["album"] = al }
        }
        let data = try await executePostWithFallbacks(
            urls: [
                "\(base)/api/v1/requests/\(encodedId)/resolve",
                "\(base)/api/v1/charts/requests/\(encodedId)/resolve",
                "\(base)/requests/\(encodedId)/resolve"
            ],
            token: config.token,
            body: payload,
            actionLabel: "处理重名冲突"
        )
        if data.isEmpty || (String(data: data, encoding: .utf8)?.trimmed.isEmpty ?? true) {
            return ChartImportPollResult(taskId: taskId, status: cleanAction == "cancel" ? .CANCELED : .SCANNING)
        }
        var parsed = try Self.parseImportPollJson(data, fallbackTaskId: taskId)
        if cleanAction == "cancel" && parsed.status == .NONE {
            parsed.status = .CANCELED
        }
        return parsed
    }

    /// Cancels an in-flight or pending-review import task (`POST /api/v1/requests/{taskId}/cancel`).
    public func cancelImportTask(
        config: ChartBridgeConfig,
        taskId: String
    ) async throws -> ChartImportPollResult {
        let base = try Self.normalizeBaseUrl(config.baseUrl)
        let encodedId = Self.encodePathSegment(taskId.trimmed)
        let data = try await executePostWithFallbacks(
            urls: [
                "\(base)/api/v1/requests/\(encodedId)/cancel",
                "\(base)/api/v1/charts/requests/\(encodedId)/cancel",
                "\(base)/requests/\(encodedId)/cancel"
            ],
            token: config.token,
            body: [:],
            actionLabel: "取消补全任务"
        )
        if data.isEmpty || (String(data: data, encoding: .utf8)?.trimmed.isEmpty ?? true) {
            return ChartImportPollResult(taskId: taskId, status: .CANCELED, message: "已取消")
        }
        var parsed = try Self.parseImportPollJson(data, fallbackTaskId: taskId)
        if parsed.status == .NONE {
            parsed.status = .CANCELED
        }
        return parsed
    }

    /// Retries a failed or canceled import task in-place (`POST /api/v1/requests/{taskId}/retry`).
    public func retryImportTaskById(
        config: ChartBridgeConfig,
        taskId: String
    ) async throws -> ChartImportPollResult {
        let base = try Self.normalizeBaseUrl(config.baseUrl)
        let encodedId = Self.encodePathSegment(taskId.trimmed)
        let data = try await executePostWithFallbacks(
            urls: [
                "\(base)/api/v1/requests/\(encodedId)/retry",
                "\(base)/api/v1/charts/requests/\(encodedId)/retry",
                "\(base)/requests/\(encodedId)/retry"
            ],
            token: config.token,
            body: [:],
            actionLabel: "重试补全任务"
        )
        if data.isEmpty || (String(data: data, encoding: .utf8)?.trimmed.isEmpty ?? true) {
            return ChartImportPollResult(taskId: taskId, status: .PENDING, message: "已重新排队")
        }
        var parsed = try Self.parseImportPollJson(data, fallbackTaskId: taskId)
        if parsed.status == .NONE {
            parsed.status = .PENDING
        }
        return parsed
    }

    // MARK: - External Music Search (v1.0.11 / v1.0.12 / source-filter)

    public func searchExternalTracks(
        config: ChartBridgeConfig,
        query: String,
        limit: Int = 50,
        sourceFilter: String? = nil
    ) async throws -> [MusicChartTrack] {
        try await searchExternalTracksResponse(
            config: config,
            query: query,
            limit: limit,
            sourceFilter: sourceFilter
        ).tracks
    }

    public func searchExternalTracksResponse(
        config: ChartBridgeConfig,
        query: String,
        limit: Int = 50,
        sourceFilter: String? = nil
    ) async throws -> ExternalSearchResponse {
        let cleanQuery = query.trimmed
        guard !cleanQuery.isEmpty else { return ExternalSearchResponse() }
        let base = try Self.normalizeBaseUrl(config.baseUrl)
        let encodedQuery = Self.encodeQueryValue(cleanQuery)
        let safeLimit = min(100, max(1, limit))
        let cleanSource = sourceFilter?.trimmed.lowercased() ?? ""
        let sourceParam = (!cleanSource.isEmpty && cleanSource != "all")
            ? "&source=\(Self.encodeQueryValue(cleanSource))"
            : ""
        let candidates = Self.deduplicated([
            "\(base)/api/v1/search?q=\(encodedQuery)&limit=\(safeLimit)\(sourceParam)",
            "\(base)/api/v1/charts/search?q=\(encodedQuery)&limit=\(safeLimit)\(sourceParam)",
            "\(base)/search?q=\(encodedQuery)&limit=\(safeLimit)\(sourceParam)"
        ])

        var lastStatus = 0
        var lastBody = ""
        var allNotImplemented = true

        for (idx, rawUrl) in candidates.enumerated() {
            guard let url = URL(string: rawUrl) else { continue }
            let req = try HTTPUtilities.request(url: url, method: "GET", headers: buildHeaders(token: config.token))
            let resp = try await transport.send(req)
            let bodyText = String(data: resp.data, encoding: .utf8) ?? ""
            let trimmedBody = bodyText.trimmed
            if (200..<300).contains(resp.status) {
                let isJsonBody = trimmedBody.hasPrefix("{") || trimmedBody.hasPrefix("[")
                if isJsonBody {
                    return try Self.parseExternalSearchResponseJson(resp.data, baseUrl: base)
                }
                // Non-JSON 200 (e.g. SPA HTML catch-all) means route is unavailable
                lastStatus = 404
                lastBody = bodyText
                if idx == candidates.count - 1 && allNotImplemented {
                    throw ExternalSearchEndpointUnavailableError("当前扩展服务暂未提供外部搜索接口")
                }
                continue
            }
            lastStatus = resp.status
            lastBody = bodyText
            let isMissingRoute = resp.status == 404 || resp.status == 405 || resp.status == 501
            if !isMissingRoute {
                allNotImplemented = false
                throw NeonError.invalid(Self.buildHttpErrorMessage(actionLabel: "外部扩展搜索", status: resp.status, body: bodyText))
            }
            if idx == candidates.count - 1 && allNotImplemented {
                throw ExternalSearchEndpointUnavailableError("当前扩展服务暂未提供外部搜索接口 (HTTP \(lastStatus))")
            }
        }
        throw NeonError.invalid(Self.buildHttpErrorMessage(actionLabel: "外部扩展搜索", status: lastStatus, body: lastBody))
    }

    // MARK: - Audiobook Album Subscriptions & Updates (v1.0.13)

    public func subscribeAlbum(
        config: ChartBridgeConfig,
        albumId: String,
        user: String
    ) async throws {
        let base = try Self.normalizeBaseUrl(config.baseUrl)
        let cleanAlbum = albumId.trimmed
        let cleanUser = user.trimmed
        guard !cleanAlbum.isEmpty else { throw NeonError.invalid("缺少专辑 ID") }
        guard !cleanUser.isEmpty else { throw NeonError.invalid("缺少 Jellyfin 用户名或用户 ID") }
        let encodedAlbum = Self.encodePathSegment(cleanAlbum)
        let encodedUser = Self.encodeQueryValue(cleanUser)
        _ = try await executePostWithFallbacks(
            urls: [
                "\(base)/api/v1/subscriptions/\(encodedAlbum)?user=\(encodedUser)",
                "\(base)/subscriptions/\(encodedAlbum)?user=\(encodedUser)"
            ],
            token: config.token,
            body: [:],
            actionLabel: "订阅专辑"
        )
    }

    public func unsubscribeAlbum(
        config: ChartBridgeConfig,
        albumId: String,
        user: String
    ) async throws {
        let base = try Self.normalizeBaseUrl(config.baseUrl)
        let cleanAlbum = albumId.trimmed
        let cleanUser = user.trimmed
        guard !cleanAlbum.isEmpty else { throw NeonError.invalid("缺少专辑 ID") }
        guard !cleanUser.isEmpty else { throw NeonError.invalid("缺少 Jellyfin 用户名或用户 ID") }
        let encodedAlbum = Self.encodePathSegment(cleanAlbum)
        let encodedUser = Self.encodeQueryValue(cleanUser)
        _ = try await executeDeleteWithFallbacks(
            urls: [
                "\(base)/api/v1/subscriptions/\(encodedAlbum)?user=\(encodedUser)",
                "\(base)/subscriptions/\(encodedAlbum)?user=\(encodedUser)"
            ],
            token: config.token,
            actionLabel: "取消订阅专辑"
        )
    }

    public func fetchSubscribedAlbumIds(
        config: ChartBridgeConfig,
        user: String
    ) async throws -> Set<String> {
        let base = try Self.normalizeBaseUrl(config.baseUrl)
        let cleanUser = user.trimmed
        guard !cleanUser.isEmpty else { throw NeonError.invalid("缺少 Jellyfin 用户名或用户 ID") }
        let encodedUser = Self.encodeQueryValue(cleanUser)
        let data = try await executeGetWithFallbacks(
            urls: [
                "\(base)/api/v1/subscriptions?user=\(encodedUser)",
                "\(base)/subscriptions?user=\(encodedUser)"
            ],
            token: config.token,
            actionLabel: "获取已订阅专辑"
        )
        return try Self.parseSubscribedAlbumIdsJson(data)
    }

    public func fetchSubscriptionUpdates(
        config: ChartBridgeConfig,
        user: String,
        days: Int = 7,
        limit: Int = 30
    ) async throws -> SubscriptionUpdatesResponse {
        let base = try Self.normalizeBaseUrl(config.baseUrl)
        let cleanUser = user.trimmed
        guard !cleanUser.isEmpty else { throw NeonError.invalid("缺少 Jellyfin 用户名或用户 ID") }
        let encodedUser = Self.encodeQueryValue(cleanUser)
        let safeDays = min(90, max(1, days))
        let safeLimit = min(100, max(1, limit))
        let data = try await executeGetWithFallbacks(
            urls: [
                "\(base)/api/v1/subscriptions/updates?user=\(encodedUser)&days=\(safeDays)&limit=\(safeLimit)",
                "\(base)/subscriptions/updates?user=\(encodedUser)&days=\(safeDays)&limit=\(safeLimit)"
            ],
            token: config.token,
            actionLabel: "获取订阅更新提醒"
        )
        return try Self.parseSubscriptionUpdatesJson(data)
    }

    public func ackSubscriptionUpdates(
        config: ChartBridgeConfig,
        user: String,
        itemIds: [String] = [],
        all: Bool = false
    ) async throws {
        let base = try Self.normalizeBaseUrl(config.baseUrl)
        let cleanUser = user.trimmed
        guard !cleanUser.isEmpty else { throw NeonError.invalid("缺少 Jellyfin 用户名或用户 ID") }
        var payload: [String: Any] = ["user": cleanUser]
        if all {
            payload["all"] = true
        } else {
            var seen = Set<String>()
            payload["item_ids"] = itemIds.map(\.trimmed).filter { !$0.isEmpty && seen.insert($0).inserted }
        }
        _ = try await executePostWithFallbacks(
            urls: [
                "\(base)/api/v1/subscriptions/ack",
                "\(base)/subscriptions/ack"
            ],
            token: config.token,
            body: payload,
            actionLabel: "同步已读状态"
        )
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

    private func executeDeleteWithFallbacks(urls: [String], token: String, actionLabel: String) async throws -> Data {
        let candidates = Self.deduplicated(urls)
        var lastStatus = 0
        var lastBody = ""
        for (idx, rawUrl) in candidates.enumerated() {
            guard let url = URL(string: rawUrl) else { continue }
            let req = try HTTPUtilities.request(url: url, method: "DELETE", headers: buildHeaders(token: token))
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

    private static func encodeQueryValue(_ raw: String) -> String {
        var allowed = CharacterSet.urlQueryAllowed
        allowed.remove(charactersIn: ":/?#[]@!$&'()*+,;=")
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
    /// API path suffixes (`/api/v1/charts/search`, `/api/v1/charts`, `/api/v1/requests`, `/api/v1/search`, `/api/v1`, `/charts`, `/search`).
    public static func normalizeBaseUrl(_ raw: String) throws -> String {
        var cleaned = raw.trimmed
        guard !cleaned.isEmpty else { throw NeonError.invalid("请输入榜单服务地址") }
        let lowerPrefix = cleaned.lowercased()
        if !lowerPrefix.hasPrefix("http://") && !lowerPrefix.hasPrefix("https://") {
            cleaned = "http://\(cleaned)"
        }
        cleaned = cleaned.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        let lower = cleaned.lowercased()
        for suffix in ["/api/v1/charts/search", "/api/v1/charts", "/api/v1/requests", "/api/v1/search", "/api/v1", "/charts", "/search"] {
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
        case "qianqian": return "千千音乐"
        case "subsonic", "opensubsonic": return "OpenSubsonic"
        case "hicn": return "HiCN"
        case "musicapi": return "MusicAPI"
        case "cloud", "baidupan", "baidu": return "网盘"
        case "bilibili", "bili": return "B站"
        case "youtube", "yt", "ytmusic": return "YouTube"
        case "apple", "applemusic": return "Apple Music"
        case "spotify": return "Spotify"
        default: return code
        }
    }

    public static func resolveSourceGroup(
        rawGroup: String?,
        rawSource: String?,
        rawSourceRef: String?
    ) -> String {
        let explicit = rawGroup?.trimmed.lowercased() ?? ""
        if !explicit.isEmpty && explicit != "null" { return explicit }
        let ref = rawSourceRef?.trimmed.lowercased() ?? ""
        if ref.hasPrefix("sub:") { return "subsonic" }
        if ref.hasPrefix("hicn:") { return "hicn" }
        let src = rawSource?.trimmed.lowercased() ?? ""
        switch src {
        case "subsonic", "opensubsonic": return "subsonic"
        case "hicn": return "hicn"
        case "cloud", "baidupan", "baidu": return "cloud"
        case "bilibili", "bili": return "bilibili"
        case "youtube", "yt", "ytmusic": return "youtube"
        case "netease", "wy", "ncm", "qq", "qqmusic", "tx", "kuwo", "kw",
             "kugou", "kg", "migu", "mg", "qianqian", "musicapi",
             "apple", "applemusic", "spotify":
            return "musicapi"
        default:
            return ""
        }
    }

    public static func sourceGroupDefaultLabel(_ key: String) -> String {
        switch key.trimmed.lowercased() {
        case "all": return "全部"
        case "subsonic": return "OpenSubsonic"
        case "hicn": return "HiCN"
        case "musicapi": return "MusicAPI"
        case "cloud": return "网盘"
        case "bilibili": return "B站"
        case "youtube": return "YouTube"
        default: return key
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

    /// Splits a raw user search query into `(title, artist)` when explicit separators
    /// like `" - "` or `" / "` are present, preserving plain song titles with spaces intact.
    public static func parseDirectImportQuery(_ rawQuery: String) -> (title: String, artist: String) {
        let clean = rawQuery.trimmed
        guard !clean.isEmpty else { return ("", "") }
        let delimiters = [" - ", " — ", " – ", " / ", " | ", "｜"]
        for sep in delimiters {
            if let range = clean.range(of: sep) {
                let left = String(clean[..<range.lowerBound]).trimmed
                let right = String(clean[range.upperBound...]).trimmed
                if !left.isEmpty && !right.isEmpty {
                    return (left, right)
                }
            }
        }
        return (clean, "")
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

    private static func parseChartTrackObject(
        _ obj: [String: Any],
        index: Int,
        baseUrl: String,
        defaultSource: String = ""
    ) -> MusicChartTrack? {
        let title = firstNonEmpty(obj, keys: ["title", "name"])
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
        let rawSourceCode = firstNonEmpty(obj, keys: ["source", "platform"])
        let resolvedSource = resolveSourceDisplayName(
            sourceName: firstNonEmpty(obj, keys: ["sourceName", "source_name"]),
            source: rawSourceCode
        )
        let resolvedGroup = resolveSourceGroup(
            rawGroup: firstNonEmpty(obj, keys: ["sourceGroup", "source_group"]),
            rawSource: rawSourceCode,
            rawSourceRef: sourceRefRaw
        )
        let quality = firstNonEmpty(obj, keys: ["quality", "qualityLabel", "quality_label"])
        return MusicChartTrack(
            rank: max(1, firstInt(obj, keys: ["rank"], defaultValue: index + 1)),
            title: title,
            artist: artistRaw.isEmpty ? "未知歌手" : artistRaw,
            album: obj.string("album").trimmed,
            durationMs: durationMs,
            coverUrl: resolveUrl(baseUrl: baseUrl, rawUrl: firstNonEmpty(obj, keys: ["coverUrl", "cover_url"])),
            jellyfinItemId: jfId,
            streamUrl: streamUrl,
            importStatus: effectiveStatus,
            sourceRef: sourceRefRaw.isEmpty ? nil : sourceRefRaw,
            source: resolvedSource.isEmpty ? defaultSource : resolvedSource,
            sourceGroup: resolvedGroup,
            quality: quality
        )
    }

    public static func parseExternalSearchJson(_ data: Data, baseUrl: String) throws -> [MusicChartTrack] {
        try parseExternalSearchResponseJson(data, baseUrl: baseUrl).tracks
    }

    public static func parseExternalSearchResponseJson(_ data: Data, baseUrl: String) throws -> ExternalSearchResponse {
        guard !data.isEmpty else { return ExternalSearchResponse() }
        let raw = try JSONSerialization.jsonObject(with: data)
        let array: [[String: Any]]
        var parsedSources: [ExternalSourceOption] = []

        if let list = raw as? [[String: Any]] {
            array = list
        } else if let root = raw as? [String: Any] {
            let dataObj = root["data"] as? [String: Any]
            array = (root["tracks"] as? [[String: Any]])
                ?? (root["results"] as? [[String: Any]])
                ?? (root["items"] as? [[String: Any]])
                ?? (root["songs"] as? [[String: Any]])
                ?? (dataObj?["tracks"] as? [[String: Any]])
                ?? (dataObj?["results"] as? [[String: Any]])
                ?? (dataObj?["items"] as? [[String: Any]])
                ?? (dataObj?["songs"] as? [[String: Any]])
                ?? (root["data"] as? [[String: Any]])
                ?? []

            let rawSources = (root["availableSources"] as? [[String: Any]])
                ?? (root["available_sources"] as? [[String: Any]])
                ?? (root["sources"] as? [[String: Any]])
                ?? (dataObj?["availableSources"] as? [[String: Any]])
                ?? (dataObj?["available_sources"] as? [[String: Any]])
                ?? (dataObj?["sources"] as? [[String: Any]])
                ?? []

            var seenKeys = Set<String>()
            for item in rawSources {
                let key = firstNonEmpty(item, keys: ["key", "id", "source"]).lowercased()
                guard !key.isEmpty, seenKeys.insert(key).inserted else { continue }
                let rawLabel = firstNonEmpty(item, keys: ["label", "name"])
                let label = rawLabel.isEmpty ? sourceGroupDefaultLabel(key) : rawLabel
                let parsedCount = firstInt(item, keys: ["count"], defaultValue: -1)
                parsedSources.append(ExternalSourceOption(
                    key: key,
                    label: label,
                    count: parsedCount >= 0 ? parsedCount : nil
                ))
            }
        } else {
            array = []
        }

        let tracks = array.enumerated().compactMap { idx, obj in
            parseChartTrackObject(obj, index: idx, baseUrl: baseUrl)
        }

        let availableSources: [ExternalSourceOption]
        if !parsedSources.isEmpty {
            if parsedSources.contains(where: { $0.key == "all" }) {
                availableSources = parsedSources
            } else {
                availableSources = [
                    ExternalSourceOption(key: "all", label: "全部", count: tracks.count)
                ] + parsedSources
            }
        } else {
            availableSources = deriveAvailableSourcesFromTracks(tracks)
        }

        return ExternalSearchResponse(tracks: tracks, availableSources: availableSources)
    }

    public static func deriveAvailableSourcesFromTracks(_ tracks: [MusicChartTrack]) -> [ExternalSourceOption] {
        var counts: [String: Int] = [:]
        for track in tracks {
            let group = track.resolvedSourceGroup
            if !group.isEmpty {
                counts[group, default: 0] += 1
            }
        }
        guard !counts.isEmpty else { return [] }
        let preferredOrder = ["subsonic", "hicn", "musicapi", "cloud", "bilibili", "youtube"]
        var result: [ExternalSourceOption] = [
            ExternalSourceOption(key: "all", label: "全部", count: tracks.count)
        ]
        var emitted = Set<String>(["all"])
        for key in preferredOrder {
            if let count = counts[key] {
                result.append(ExternalSourceOption(
                    key: key,
                    label: sourceGroupDefaultLabel(key),
                    count: count
                ))
                emitted.insert(key)
            }
        }
        for key in counts.keys.sorted() where !emitted.contains(key) {
            result.append(ExternalSourceOption(
                key: key,
                label: sourceGroupDefaultLabel(key),
                count: counts[key]
            ))
        }
        return result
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
        let displaySource = resolveSourceDisplayName(
            sourceName: firstNonEmpty(root, keys: ["sourceName", "source_name"]),
            source: root.string("source")
        )
        let tracksArr = (root["tracks"] as? [[String: Any]]) ?? (root["items"] as? [[String: Any]]) ?? []
        let tracks: [MusicChartTrack] = tracksArr.enumerated().compactMap { idx, obj in
            parseChartTrackObject(obj, index: idx, baseUrl: baseUrl, defaultSource: displaySource)
        }

        let matchedFromTracks = tracks.filter { !($0.jellyfinItemId?.trimmed.isEmpty ?? true) }.count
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
        let effectiveStatus: ChartImportStatus = (jfId != nil && parsedStatus != .FAILED && parsedStatus != .CANCELED) ? .DONE : parsedStatus
        let msgRaw = root.string("message").trimmed
        let errRaw = firstNonEmpty(root, keys: ["errorMessage", "error_message"])
        let reviewType = ChartImportReviewType.fromWire(firstNonEmpty(root, keys: ["reviewType", "review_type"]))
        let existingPathRaw = firstNonEmpty(root, keys: ["existingLibraryPath", "existing_library_path"])

        var parsedMeta: ChartImportMetadata? = nil
        if let mObj = root["meta"] as? [String: Any] {
            let candidate = ChartImportMetadata(
                title: firstNonEmpty(mObj, keys: ["title"]),
                artist: firstNonEmpty(mObj, keys: ["artist"]),
                album: firstNonEmpty(mObj, keys: ["album"])
            )
            if candidate.hasAnyField { parsedMeta = candidate }
        }

        var parsedSuggestion: ChartImportSuggestion? = nil
        if let sObj = root["suggestion"] as? [String: Any] {
            let conf: Double? = (sObj["confidence"] as? NSNumber)?.doubleValue
            let candidate = ChartImportSuggestion(
                title: firstNonEmpty(sObj, keys: ["title"]),
                artist: firstNonEmpty(sObj, keys: ["artist"]),
                album: firstNonEmpty(sObj, keys: ["album"]),
                confidence: conf,
                reason: firstNonEmpty(sObj, keys: ["reason"])
            )
            if candidate.hasAnyField { parsedSuggestion = candidate }
        }

        return ChartImportPollResult(
            taskId: taskId,
            status: effectiveStatus,
            progress: rawProgress,
            jellyfinItemId: jfId,
            message: (!msgRaw.isEmpty && msgRaw.lowercased() != "null") ? msgRaw : nil,
            errorMessage: errRaw.isEmpty ? nil : errRaw,
            reviewType: reviewType,
            existingLibraryPath: existingPathRaw.isEmpty ? nil : existingPathRaw,
            meta: parsedMeta,
            suggestion: parsedSuggestion
        )
    }

    public static func parseSubscribedAlbumIdsJson(_ data: Data) throws -> Set<String> {
        guard !data.isEmpty else { return [] }
        let raw = try JSONSerialization.jsonObject(with: data)
        let list: [Any]
        if let direct = raw as? [Any] {
            list = direct
        } else if let obj = raw as? [String: Any] {
            let root = (obj["data"] as? [String: Any]) ?? obj
            list = (root["subscriptions"] as? [Any])
                ?? (root["albums"] as? [Any])
                ?? (root["items"] as? [Any])
                ?? (root["album_ids"] as? [Any])
                ?? (root["albumIds"] as? [Any])
                ?? []
        } else {
            list = []
        }
        var out = Set<String>()
        for elem in list {
            if let str = elem as? String {
                let clean = str.trimmed
                if !clean.isEmpty && clean.lowercased() != "null" { out.insert(clean) }
            } else if let dict = elem as? [String: Any] {
                let id = firstNonEmpty(dict, keys: ["album_id", "albumId", "id", "Id"])
                if !id.isEmpty { out.insert(id) }
            }
        }
        return out
    }

    public static func parseSubscriptionUpdatesJson(_ data: Data) throws -> SubscriptionUpdatesResponse {
        guard !data.isEmpty else { return SubscriptionUpdatesResponse() }
        let rawObj = (try JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        let root = (rawObj["data"] as? [String: Any]) ?? rawObj
        let updatesArr = (root["updates"] as? [[String: Any]]) ?? (root["items"] as? [[String: Any]]) ?? []
        let updates: [SubscriptionUpdateItem] = updatesArr.compactMap { obj in
            let itemId = firstNonEmpty(obj, keys: ["item_id", "itemId", "id"])
            let title = firstNonEmpty(obj, keys: ["title", "name"])
            guard !itemId.isEmpty, !title.isEmpty else { return nil }
            let albumId = firstNonEmpty(obj, keys: ["album_id", "albumId"])
            let albumName = firstNonEmpty(obj, keys: ["album_name", "albumName", "album"])
            let artist = obj.string("artist").trimmed
            let durationSec = max(0, firstInt(obj, keys: ["duration_sec", "durationSec"], defaultValue: 0))
            let hasLyrics = firstBool(obj, keys: ["has_lyrics", "hasLyrics"])
            let imageTagRaw = firstNonEmpty(obj, keys: ["primary_image_tag", "primaryImageTag"])
            let rawDate = firstNonEmpty(obj, keys: ["date_created", "dateCreated"])
            let isUnread = firstBool(obj, keys: ["is_unread", "isUnread"])
            return SubscriptionUpdateItem(
                itemId: itemId,
                albumId: albumId,
                albumName: albumName,
                title: title,
                artist: artist,
                durationSec: durationSec,
                hasLyrics: hasLyrics,
                primaryImageTag: imageTagRaw.isEmpty ? nil : imageTagRaw,
                dateCreated: rawDate,
                formattedDate: formatUpdatedAt(rawDate),
                isUnread: isUnread
            )
        }
        let parsedUnread: Int
        if root["unread_count"] != nil || root["unreadCount"] != nil {
            parsedUnread = max(0, firstInt(root, keys: ["unread_count", "unreadCount"], defaultValue: updates.filter(\.isUnread).count))
        } else {
            parsedUnread = updates.filter(\.isUnread).count
        }
        return SubscriptionUpdatesResponse(
            user: root.string("user").trimmed,
            subscribedCount: max(0, firstInt(root, keys: ["subscribed_count", "subscribedCount"], defaultValue: 0)),
            unreadCount: parsedUnread,
            ackAt: firstNonEmpty(root, keys: ["ack_at", "ackAt"]),
            updates: updates
        )
    }
}
