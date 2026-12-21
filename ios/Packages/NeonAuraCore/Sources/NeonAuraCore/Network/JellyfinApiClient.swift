import Foundation

public struct JellyfinAuthResult: Sendable { public var resolvedConfig: JellyfinConfig; public var message: String; public var trackCount: Int }

public struct PlaylistPermissionError: LocalizedError, Equatable, Sendable {
    public let message: String
    public init(_ message: String) { self.message = message }
    public var errorDescription: String? { message }
}

public struct PlaylistShareEntry: Equatable, Sendable {
    public let userId: String
    public let canEdit: Bool
    public init(userId: String, canEdit: Bool) {
        self.userId = userId
        self.canEdit = canEdit
    }
}

public struct PlaylistAccessInfo: Equatable, Sendable {
    public let isPublic: Bool
    public let canEdit: Bool
    public let canDelete: Bool
    public let isOwnedByCurrentUser: Bool
    public let ownerName: String
    public init(isPublic: Bool, canEdit: Bool, canDelete: Bool, isOwnedByCurrentUser: Bool, ownerName: String = "") {
        self.isPublic = isPublic
        self.canEdit = canEdit
        self.canDelete = canDelete
        self.isOwnedByCurrentUser = isOwnedByCurrentUser
        self.ownerName = ownerName
    }
}

public final class JellyfinApiClient {
    private let transport: HTTPTransport
    public init(transport: HTTPTransport = URLSessionTransport()) { self.transport = transport }

    public func authHeaders(token: String = "") -> [String: String] {
        let auth = "MediaBrowser Client=\"NeonAuraPlay\", Device=\"iOS\", DeviceId=\"neonaura-ios-01\", Version=\"\(AppSettings.defaultAppVersion)\"" + (token.isEmpty ? "" : ", Token=\"\(token.replacingOccurrences(of: "\"", with: ""))\"")
        return ["Authorization": auth, "X-Emby-Authorization": auth, "X-Emby-Token": token, "Accept": "application/json"]
    }

    public func streamURL(config: JellyfinConfig, itemId: String, video: Bool = false) throws -> URL {
        try HTTPUtilities.url(base: config.serverUrl, path: "/\(video ? "Videos" : "Audio")/\(itemId)/stream", query: ["static": "true", "api_key": config.apiKey])
    }

    public func imageURL(config: JellyfinConfig, itemId: String, backdrop: Bool = false, maxWidth: Int? = nil) throws -> URL {
        let width = maxWidth ?? (backdrop ? 960 : 480)
        return try HTTPUtilities.url(base: config.serverUrl, path: "/Items/\(itemId)/Images/\(backdrop ? "Backdrop/0" : "Primary")", query: ["maxWidth": String(width), "quality": "90", "api_key": config.apiKey])
    }

    public func rebuildTrackUrls(config: JellyfinConfig, track: JellyfinTrack) -> JellyfinTrack {
        if track.isChartPreview { return track }
        var copy = track
        if let stream = try? streamURL(config: config, itemId: track.id) {
            copy.streamUrl = stream.absoluteString
        }
        copy.authHeader = authHeaders(token: config.apiKey)["Authorization"]
        let albumId = track.albumId ?? ""
        let imageTarget: String
        if !albumId.isEmpty, let oldImg = track.imageUrl, oldImg.contains("/Items/\(albumId)/") {
            imageTarget = albumId
        } else {
            imageTarget = track.id.isEmpty ? albumId : track.id
        }
        if !imageTarget.isEmpty, let img = try? imageURL(config: config, itemId: imageTarget, maxWidth: 360) {
            copy.imageUrl = img.absoluteString
        }
        return copy
    }

    public func buildDirectTrack(
        config: JellyfinConfig,
        itemId: String,
        title: String,
        artist: String,
        album: String = "",
        durationMs: Int64 = 0,
        fallbackImageUrl: String? = nil,
        isFavorite: Bool = false
    ) -> JellyfinTrack? {
        let cleanId = itemId.trimmed
        let token = config.apiKey.trimmed
        guard !cleanId.isEmpty, !token.isEmpty else { return nil }
        guard let stream = try? streamURL(config: config, itemId: cleanId) else { return nil }
        let fallback = fallbackImageUrl?.trimmed
        let primaryImage = (fallback?.isEmpty == false ? fallback : nil)
            ?? (try? imageURL(config: config, itemId: cleanId, maxWidth: 480).absoluteString)
        return JellyfinTrack(
            id: cleanId,
            title: title.trimmed.isEmpty ? "未知曲目" : title.trimmed,
            artist: artist.trimmed.isEmpty ? "未知歌手" : artist.trimmed,
            album: album.trimmed,
            durationMs: max(0, durationMs),
            imageUrl: primaryImage,
            streamUrl: stream.absoluteString,
            authHeader: authHeaders(token: token)["Authorization"],
            itemType: "Audio",
            isFavorite: isFavorite
        )
    }

    public func buildDirectTrackResolved(
        config: JellyfinConfig,
        itemId: String,
        title: String,
        artist: String,
        album: String = "",
        durationMs: Int64 = 0,
        fallbackImageUrl: String? = nil,
        isFavorite: Bool = false
    ) async -> JellyfinTrack? {
        if let direct = buildDirectTrack(
            config: config,
            itemId: itemId,
            title: title,
            artist: artist,
            album: album,
            durationMs: durationMs,
            fallbackImageUrl: fallbackImageUrl,
            isFavorite: isFavorite
        ) {
            return direct
        }
        guard let auth = try? await authenticateAndTest(config) else { return nil }
        return buildDirectTrack(
            config: auth.resolvedConfig,
            itemId: itemId,
            title: title,
            artist: artist,
            album: album,
            durationMs: durationMs,
            fallbackImageUrl: fallbackImageUrl,
            isFavorite: isFavorite
        )
    }

    private func sendRaw(_ config: JellyfinConfig, path: String, query: [String: String] = [:], method: String = "GET", body: [String: Any]? = nil) async throws -> HTTPResult {
        let url = try HTTPUtilities.url(base: config.serverUrl, path: path, query: query)
        let request = try HTTPUtilities.request(url: url, method: method, json: body, headers: authHeaders(token: config.apiKey))
        var response = try await transport.send(request)
        if response.status == 401, !config.apiKey.isEmpty {
            var fallback = query; fallback["api_key"] = config.apiKey
            response = try await transport.send(HTTPUtilities.request(url: HTTPUtilities.url(base: config.serverUrl, path: path, query: fallback), method: method, json: body, headers: authHeaders(token: config.apiKey)))
        }
        return response
    }

    private func send(_ config: JellyfinConfig, path: String, query: [String: String] = [:], method: String = "GET", body: [String: Any]? = nil) async throws -> HTTPResult {
        let response = try await sendRaw(config, path: path, query: query, method: method, body: body)
        try response.requireSuccess()
        return response
    }

    public func authenticateAndTest(_ config: JellyfinConfig) async throws -> JellyfinAuthResult {
        var resolved = config
        if resolved.apiKey.trimmed.isEmpty {
            guard !resolved.username.trimmed.isEmpty else { throw NeonError.invalid("请填写用户名或 API Key") }
            let auth = try await send(config, path: "/Users/AuthenticateByName", method: "POST", body: ["Username": config.username.trimmed, "Pw": config.password]).json()
            resolved.apiKey = auth.string("AccessToken"); resolved.userId = auth.object("User").string("Id"); resolved.displayName = auth.object("User").string("Name")
            guard !resolved.apiKey.isEmpty else { throw NeonError.invalid("未返回 AccessToken") }
        }
        if let info = try? await send(resolved, path: "/System/Info").json(), !info.string("ServerName").isEmpty { resolved.serverName = info.string("ServerName") }
        if resolved.userId.isEmpty {
            if let me = try? await send(resolved, path: "/Users/Me").json(), !me.string("Id").isEmpty { resolved.userId = me.string("Id"); resolved.displayName = me.string("Name") }
            else {
                let response = try await send(resolved, path: "/Users")
                let users = try JSONSerialization.jsonObject(with: response.data) as? [[String: Any]] ?? []
                guard let user = users.first(where: { $0.string("Name").lowercased() == config.username.lowercased() }) ?? users.first else { throw NeonError.invalid("服务器未返回用户") }
                resolved.userId = user.string("Id"); resolved.displayName = user.string("Name")
            }
        }
        guard !resolved.userId.isEmpty else { throw NeonError.invalid("无法获取 Jellyfin 用户 ID") }
        let count = try await send(resolved, path: "/Users/\(resolved.userId)/Items", query: ["IncludeItemTypes": "Audio,AudioBook", "Recursive": "true", "Limit": "1"]).json().int("TotalRecordCount")
        return JellyfinAuthResult(resolvedConfig: resolved, message: "已登录「\(resolved.effectiveUserDisplayName)」，共 \(count) 项音频", trackCount: count)
    }

    public func fetchCurrentUserName(_ config: JellyfinConfig) async throws -> String {
        try await send(config, path: "/Users/\(config.userId.isEmpty ? "Me" : config.userId)").json().string("Name")
    }

    private func itemRows(_ data: Data) throws -> [[String: Any]] {
        let value = try JSONSerialization.jsonObject(with: data)
        return (value as? [String: Any])?.array("Items") ?? value as? [[String: Any]] ?? []
    }

    private func totalRecordCount(_ data: Data, fallback: Int) -> Int {
        guard let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { return fallback }
        let total = obj.int("TotalRecordCount")
        return total > 0 ? total : fallback
    }

    public func parseVideoItems(_ data: Data, config: JellyfinConfig) throws -> [JellyfinVideoItem] {
        try itemRows(data).filter { !$0.string("Id").isEmpty }.map { item in
            let user = item.object("UserData"), tags = item.object("ImageTags")
            return JellyfinVideoItem(id: item.string("Id"), title: item.string("Name"), originalTitle: item.string("OriginalTitle"), itemType: item.string("Type", "Movie"), seriesId: item["SeriesId"] as? String, seriesName: item["SeriesName"] as? String, seasonId: item["SeasonId"] as? String, seasonName: item["SeasonName"] as? String, seasonNumber: item["ParentIndexNumber"] as? Int, episodeNumber: item["IndexNumber"] as? Int, year: item["ProductionYear"] as? Int, communityRating: (item["CommunityRating"] as? NSNumber)?.doubleValue, durationMs: item.int64("RunTimeTicks") / 10000, playbackPositionMs: user.int64("PlaybackPositionTicks") / 10000, overview: item.string("Overview"), imageUrl: tags["Primary"] == nil ? nil : try imageURL(config: config, itemId: item.string("Id")).absoluteString, backdropUrl: try imageURL(config: config, itemId: item.string("Id"), backdrop: true).absoluteString, streamUrl: try streamURL(config: config, itemId: item.string("Id"), video: true).absoluteString, authHeader: authHeaders(token: config.apiKey)["Authorization"], container: item["Container"] as? String)
        }
    }

    public func parseTracks(_ data: Data, config: JellyfinConfig) throws -> [JellyfinTrack] {
        try itemRows(data).filter { !$0.string("Id").isEmpty }.map { item in
            let user = item.object("UserData")
            let artist = (item["Artists"] as? [String])?.filter { !$0.trimmed.isEmpty }.joined(separator: " / ").nonEmpty ?? item.string("AlbumArtist", "未知歌手")
            let rawAlbumId = item.string("AlbumId").trimmed
            let rawParentId = item.string("ParentId").trimmed
            let resolvedAlbumId: String? = (!rawAlbumId.isEmpty && rawAlbumId.lowercased() != "null")
                ? rawAlbumId
                : ((!rawParentId.isEmpty && rawParentId.lowercased() != "null") ? rawParentId : nil)
            let rawIndex = (item["IndexNumber"] as? NSNumber)?.intValue
            let rawParentIndex = (item["ParentIndexNumber"] as? NSNumber)?.intValue
            return JellyfinTrack(
                id: item.string("Id"),
                title: item.string("Name"),
                artist: artist,
                album: item.string("Album"),
                albumId: resolvedAlbumId,
                durationMs: item.int64("RunTimeTicks") / 10000,
                imageUrl: try imageURL(config: config, itemId: item.string("Id")).absoluteString,
                streamUrl: try streamURL(config: config, itemId: item.string("Id")).absoluteString,
                authHeader: authHeaders(token: config.apiKey)["Authorization"],
                container: item["Container"] as? String,
                hasLyrics: item["HasLyrics"] as? Bool ?? false,
                itemType: item.string("Type", "Audio"),
                isFavorite: user["IsFavorite"] as? Bool ?? false,
                playCount: user.int("PlayCount"),
                playbackPositionMs: user.int64("PlaybackPositionTicks") / 10000,
                overview: item.string("Overview"),
                playlistItemId: item["PlaylistItemId"] as? String,
                indexNumber: rawIndex.flatMap { $0 > 0 ? $0 : nil },
                parentIndexNumber: rawParentIndex.flatMap { $0 > 0 ? $0 : nil }
            )
        }
    }

    private func parseAlbums(_ data: Data, config: JellyfinConfig) throws -> [JellyfinAlbum] {
        try itemRows(data).filter { !$0.string("Id").isEmpty }.map { item in
            JellyfinAlbum(
                id: item.string("Id"),
                name: item.string("Name"),
                artist: item.string("AlbumArtist"),
                year: item["ProductionYear"] as? Int,
                imageUrl: try imageURL(config: config, itemId: item.string("Id")).absoluteString,
                songCount: item.int("ChildCount"),
                itemType: item.string("Type", "MusicAlbum"),
                overview: item.string("Overview")
            )
        }
    }

    public func fetchMediaLibraries(_ config: JellyfinConfig) async throws -> [JellyfinLibraryView] {
        let rows = try await send(config, path: "/Users/\(config.userId)/Views").json().array("Items")
        let excluded = ["movies", "tvshows", "boxsets", "homevideos", "photos", "livetv", "trailers", "playlists"]
        return try rows.filter { !excluded.contains($0.string("CollectionType").lowercased()) }.map { JellyfinLibraryView(id: $0.string("Id"), name: $0.string("Name"), collectionType: $0.string("CollectionType", "music"), imageUrl: try imageURL(config: config, itemId: $0.string("Id")).absoluteString) }
    }

    public func fetchVideoLibraries(_ config: JellyfinConfig) async throws -> [JellyfinVideoLibrary] {
        try await send(config, path: "/Users/\(config.userId)/Views").json().array("Items").filter { ["movies", "tvshows", "homevideos", "musicvideos", "boxsets"].contains($0.string("CollectionType").lowercased()) }.map { JellyfinVideoLibrary(id: $0.string("Id"), name: $0.string("Name"), collectionType: $0.string("CollectionType"), imageUrl: try imageURL(config: config, itemId: $0.string("Id")).absoluteString) }
    }

    public func fetchVideoItems(_ config: JellyfinConfig, parentId: String? = nil, searchTerm: String? = nil, limit: Int = 150) async throws -> [JellyfinVideoItem] {
        var query = ["IncludeItemTypes": "Movie,Series,Season,Episode,Video,MusicVideo", "Recursive": "true", "Limit": String(limit), "Fields": "Overview,MediaSources,PrimaryImageAspectRatio", "SortBy": "SortName", "SortOrder": "Ascending"]
        query["ParentId"] = parentId; query["SearchTerm"] = searchTerm
        return try parseVideoItems(await send(config, path: "/Users/\(config.userId)/Items", query: query).data, config: config)
    }

    public func fetchResumeVideoItems(_ config: JellyfinConfig, limit: Int = 16) async throws -> [JellyfinVideoItem] {
        try parseVideoItems(await send(config, path: "/Users/\(config.userId)/Items/Resume", query: ["MediaTypes": "Video", "Limit": String(limit)]).data, config: config)
    }

    public func fetchSeriesSeasons(_ config: JellyfinConfig, seriesId: String) async throws -> [JellyfinVideoItem] {
        try parseVideoItems(await send(config, path: "/Shows/\(seriesId)/Seasons", query: ["UserId": config.userId]).data, config: config)
    }

    public func fetchSeasonEpisodes(_ config: JellyfinConfig, seriesId: String, seasonId: String? = nil) async throws -> [JellyfinVideoItem] {
        var query = ["UserId": config.userId]; query["SeasonId"] = seasonId
        return try parseVideoItems(await send(config, path: "/Shows/\(seriesId)/Episodes", query: query).data, config: config)
    }

    public func fetchVideoItemDetail(_ config: JellyfinConfig, itemId: String) async throws -> JellyfinVideoItem {
        let response = try await send(config, path: "/Users/\(config.userId)/Items/\(itemId)")
        let data = try JSONSerialization.data(withJSONObject: ["Items": [response.json()]])
        guard let item = try parseVideoItems(data, config: config).first else { throw NeonError.invalid("影片不存在") }
        return item
    }

    private let trackFields = "RunTimeTicks,AlbumId,ParentId,Artists,Container,HasLyrics,UserData,Overview,MediaSources,Genres"

    public func fetchTracks(_ config: JellyfinConfig, parentId: String? = nil, searchTerm: String? = nil, artistId: String? = nil, limit: Int = 200) async throws -> [JellyfinTrack] {
        try await fetchTracksPaged(config, parentId: parentId, artistId: artistId, searchTerm: searchTerm, startIndex: 0, limit: limit).items
    }

    public func fetchTracksPaged(
        _ config: JellyfinConfig,
        parentId: String? = nil,
        artistId: String? = nil,
        albumId: String? = nil,
        searchTerm: String? = nil,
        startIndex: Int = 0,
        limit: Int = 150,
        sortOrder: String = "Ascending"
    ) async throws -> JellyfinPage<JellyfinTrack> {
        let safeStart = max(0, startIndex)
        let safeLimit = max(1, limit)
        let effectiveParent = albumId?.trimmed.nonEmpty ?? parentId?.trimmed.nonEmpty
        var query: [String: String] = [
            "IncludeItemTypes": "Audio,AudioBook",
            "Recursive": "true",
            "EnableUserData": "true",
            "Fields": trackFields,
            "SortBy": "ParentIndexNumber,IndexNumber,SortName",
            "SortOrder": sortOrder,
            "StartIndex": String(safeStart),
            "Limit": String(safeLimit)
        ]
        if let effectiveParent { query["ParentId"] = effectiveParent }
        if let artistId = artistId?.trimmed.nonEmpty { query["ArtistIds"] = artistId }
        if let term = searchTerm?.trimmed.nonEmpty { query["SearchTerm"] = term }

        let response = try await send(config, path: "/Users/\(config.userId)/Items", query: query)
        var items = try parseTracks(response.data, config: config)
        var total = totalRecordCount(response.data, fallback: safeStart + items.count)

        if items.isEmpty, let term = searchTerm?.trimmed.nonEmpty, safeStart == 0 {
            // Fallback 1: Jellyfin 10.10+ /Items?UserId=...
            var fallbackQuery = query
            fallbackQuery["UserId"] = config.userId
            if let fallbackResp = try? await send(config, path: "/Items", query: fallbackQuery) {
                let fallbackItems = (try? parseTracks(fallbackResp.data, config: config)) ?? []
                if !fallbackItems.isEmpty {
                    items = fallbackItems
                    total = totalRecordCount(fallbackResp.data, fallback: fallbackItems.count)
                }
            }
            // Fallback 2: /Search/Hints
            if items.isEmpty {
                let hinted = (try? await searchTracksViaHints(config, searchTerm: term, parentId: effectiveParent, limit: safeLimit)) ?? []
                if !hinted.isEmpty {
                    items = hinted
                    total = hinted.count
                }
            }
        }
        return JellyfinPage(items: items, totalCount: total, startIndex: safeStart)
    }

    private func searchTracksViaHints(_ config: JellyfinConfig, searchTerm: String, parentId: String?, limit: Int) async throws -> [JellyfinTrack] {
        var query: [String: String] = [
            "UserId": config.userId,
            "SearchTerm": searchTerm,
            "IncludeItemTypes": "Audio,AudioBook",
            "Limit": String(min(100, max(1, limit)))
        ]
        if let parentId = parentId?.trimmed.nonEmpty { query["ParentId"] = parentId }
        let json = try await send(config, path: "/Search/Hints", query: query).json()
        let hints = json.array("SearchHints")
        let ids = Array(hints.compactMap { $0.string("ItemId").nonEmpty ?? $0.string("Id").nonEmpty }.prefix(100))
        guard !ids.isEmpty else { return [] }
        let hydrate = try await send(config, path: "/Users/\(config.userId)/Items", query: [
            "Ids": ids.joined(separator: ","),
            "EnableUserData": "true",
            "Fields": trackFields
        ])
        return try parseTracks(hydrate.data, config: config)
    }

    private func tracks(_ config: JellyfinConfig, path: String? = nil, query: [String: String]) async throws -> [JellyfinTrack] {
        try parseTracks(await send(config, path: path ?? "/Users/\(config.userId)/Items", query: query).data, config: config)
    }

    public func fetchDailyRecommendations(_ config: JellyfinConfig, parentId: String? = nil, limit: Int = 20) async throws -> [JellyfinTrack] {
        var query = ["IncludeItemTypes": "Audio,AudioBook", "Recursive": "true", "EnableUserData": "true", "Fields": trackFields, "SortBy": "Random", "Limit": String(limit)]
        query["ParentId"] = parentId
        return try await tracks(config, query: query)
    }

    public func fetchResumeAndRecent(_ config: JellyfinConfig, parentId: String? = nil, limit: Int = 20) async throws -> [JellyfinTrack] {
        var query = ["IncludeItemTypes": "Audio,AudioBook", "EnableUserData": "true", "Fields": trackFields, "Limit": String(limit)]
        query["ParentId"] = parentId
        let resume = (try? await tracks(config, path: "/Users/\(config.userId)/Items/Resume", query: query)) ?? []
        query["SortBy"] = "DatePlayed"; query["SortOrder"] = "Descending"; query["Recursive"] = "true"; query["Filters"] = "IsPlayed"
        let recent = try await tracks(config, query: query)
        var seen: Set<String> = []
        return (resume + recent).filter { seen.insert($0.id).inserted }
    }

    public func fetchFavoriteTracks(_ config: JellyfinConfig, parentId: String? = nil, limit: Int = 200) async throws -> [JellyfinTrack] {
        var query: [String: String] = [
            "IncludeItemTypes": "Audio,AudioBook",
            "Recursive": "true",
            "Filters": "IsFavorite",
            "EnableUserData": "true",
            "Fields": trackFields,
            "SortBy": "DateCreated",
            "SortOrder": "Descending",
            "Limit": String(limit)
        ]
        if let parentId = parentId?.trimmed.nonEmpty { query["ParentId"] = parentId }
        var primaryError: Error?
        var list: [JellyfinTrack] = []
        do {
            list = try await tracks(config, path: "/Users/\(config.userId)/Items", query: query)
        } catch {
            primaryError = error
        }
        if !list.isEmpty {
            return list.map { var t = $0; t.isFavorite = true; return t }
        }

        // Second fallback: Jellyfin 10.10+ root /Items?UserId=...&IsFavorite=true
        var v10Query = query
        v10Query.removeValue(forKey: "Filters")
        v10Query["UserId"] = config.userId
        v10Query["IsFavorite"] = "true"
        let modernList = try? await tracks(config, path: "/Items", query: v10Query)
        if let modernList, !modernList.isEmpty {
            return modernList.map { var t = $0; t.isFavorite = true; return t }
        }

        // Third fallback: MediaTypes=Audio without IncludeItemTypes (handles custom audio subtypes)
        var mediaTypeQuery: [String: String] = [
            "MediaTypes": "Audio",
            "Recursive": "true",
            "EnableUserData": "true",
            "Filters": "IsFavorite",
            "SortBy": "SortName",
            "SortOrder": "Ascending",
            "Fields": trackFields,
            "Limit": String(limit)
        ]
        if let parentId = parentId?.trimmed.nonEmpty { mediaTypeQuery["ParentId"] = parentId }
        if let mediaTypeList = try? await tracks(config, path: "/Users/\(config.userId)/Items", query: mediaTypeQuery), !mediaTypeList.isEmpty {
            return mediaTypeList.map { var t = $0; t.isFavorite = true; return t }
        }
        if let modernList {
            return modernList.map { var t = $0; t.isFavorite = true; return t }
        }
        if let primaryError { throw primaryError }
        return list.map { var t = $0; t.isFavorite = true; return t }
    }

    public func fetchInstantMix(_ config: JellyfinConfig, itemId: String, limit: Int = 50) async throws -> [JellyfinTrack] {
        try await tracks(config, path: "/Items/\(itemId)/InstantMix", query: ["UserId": config.userId, "EnableUserData": "true", "Fields": trackFields, "Limit": String(limit)])
    }

    @discardableResult
    public func setItemFavorite(_ config: JellyfinConfig, itemId: String, favorite: Bool) async throws -> Bool {
        let method = favorite ? "POST" : "DELETE"
        let candidates: [(path: String, query: [String: String], method: String, body: [String: Any]?)] = [
            ("/UserFavoriteItems/\(itemId)", ["userId": config.userId], method, nil),
            ("/Users/\(config.userId)/FavoriteItems/\(itemId)", [:], method, nil),
            ("/UserFavoriteItems/\(itemId)", [:], method, nil),
            ("/UserItems/\(itemId)/UserData", ["userId": config.userId], "POST", ["IsFavorite": favorite])
        ]
        for candidate in candidates {
            guard let response = try? await sendRaw(config, path: candidate.path, query: candidate.query, method: candidate.method, body: candidate.body),
                  (200...299).contains(response.status) else { continue }
            let contentType = response.headers.first(where: { $0.key.lowercased() == "content-type" })?.value.lowercased() ?? ""
            let text = (String(data: response.data, encoding: .utf8) ?? "").trimmed
            if contentType.contains("text/html") || text.hasPrefix("<") { continue }
            if !text.isEmpty {
                guard let obj = (try? JSONSerialization.jsonObject(with: response.data)) as? [String: Any] else { continue }
                if let confirmed = obj["IsFavorite"] as? Bool {
                    if confirmed == favorite { return true }
                    continue
                }
            }
            // HTTP 204 or JSON without explicit IsFavorite field: MUST verify readback on server
            if let readBack = await verifyItemFavoriteOnServer(config, itemId: itemId), readBack == favorite {
                return true
            }
        }
        return false
    }

    private func verifyItemFavoriteOnServer(_ config: JellyfinConfig, itemId: String) async -> Bool? {
        // 1. Direct UserData endpoint
        if let resp = try? await send(config, path: "/UserItems/\(itemId)/UserData", query: ["userId": config.userId]),
           let json = try? resp.json(),
           let value = json["IsFavorite"] as? Bool {
            return value
        }
        // 2. Universal /Users/{userId}/Items/{itemId}?EnableUserData=true&Fields=UserData
        if let resp = try? await send(config, path: "/Users/\(config.userId)/Items/\(itemId)", query: ["EnableUserData": "true", "Fields": "UserData"]),
           let json = try? resp.json(),
           let value = json.object("UserData")["IsFavorite"] as? Bool {
            return value
        }
        // 3. Jellyfin 10.10+ /Items/{itemId}?userId=...&EnableUserData=true&Fields=UserData
        if let resp = try? await send(config, path: "/Items/\(itemId)", query: ["userId": config.userId, "EnableUserData": "true", "Fields": "UserData"]),
           let json = try? resp.json(),
           let value = json.object("UserData")["IsFavorite"] as? Bool {
            return value
        }
        return nil
    }

    public func fetchArtists(_ config: JellyfinConfig, parentId: String? = nil, searchTerm: String? = nil) async throws -> [JellyfinArtist] {
        try await fetchArtistsPaged(config, parentId: parentId, searchTerm: searchTerm, startIndex: 0, limit: 150).items
    }

    public func fetchArtistsPaged(_ config: JellyfinConfig, parentId: String? = nil, searchTerm: String? = nil, startIndex: Int = 0, limit: Int = 60) async throws -> JellyfinPage<JellyfinArtist> {
        let safeStart = max(0, startIndex), safeLimit = max(1, limit)
        var query: [String: String] = ["UserId": config.userId, "Recursive": "true", "StartIndex": String(safeStart), "Limit": String(safeLimit)]
        if let parentId = parentId?.trimmed.nonEmpty { query["ParentId"] = parentId }
        if let term = searchTerm?.trimmed.nonEmpty { query["SearchTerm"] = term }
        let response = try await send(config, path: "/Artists", query: query)
        let rows = try response.json().array("Items")
        let items = try rows.map {
            JellyfinArtist(
                id: $0.string("Id"),
                name: $0.string("Name"),
                imageUrl: try imageURL(config: config, itemId: $0.string("Id")).absoluteString,
                albumCount: $0.int("AlbumCount"),
                songCount: $0.int("SongCount"),
                overview: $0.string("Overview")
            )
        }
        return JellyfinPage(items: items, totalCount: totalRecordCount(response.data, fallback: safeStart + items.count), startIndex: safeStart)
    }

    public func fetchAlbums(_ config: JellyfinConfig, parentId: String? = nil, artistId: String? = nil) async throws -> [JellyfinAlbum] {
        try await fetchAlbumsPaged(config, parentId: parentId, artistId: artistId, includeFolders: false, startIndex: 0, limit: 150).items
    }

    public func fetchAlbumsPaged(
        _ config: JellyfinConfig,
        parentId: String? = nil,
        artistId: String? = nil,
        searchTerm: String? = nil,
        includeFolders: Bool = false,
        startIndex: Int = 0,
        limit: Int = 60
    ) async throws -> JellyfinPage<JellyfinAlbum> {
        let safeStart = max(0, startIndex), safeLimit = max(1, limit)
        let types = (includeFolders && (artistId?.trimmed.isEmpty ?? true)) ? "MusicAlbum,Book" : "MusicAlbum"
        var query: [String: String] = [
            "IncludeItemTypes": types,
            "Recursive": "true",
            "Fields": "PrimaryImageAspectRatio,ChildCount,Overview",
            "SortBy": "SortName",
            "SortOrder": "Ascending",
            "StartIndex": String(safeStart),
            "Limit": String(safeLimit)
        ]
        if let parentId = parentId?.trimmed.nonEmpty { query["ParentId"] = parentId }
        if let artistId = artistId?.trimmed.nonEmpty { query["ArtistIds"] = artistId }
        if let term = searchTerm?.trimmed.nonEmpty { query["SearchTerm"] = term }

        let response = try await send(config, path: "/Users/\(config.userId)/Items", query: query)
        var items = try parseAlbums(response.data, config: config)
        var total = totalRecordCount(response.data, fallback: safeStart + items.count)

        if items.isEmpty && includeFolders && (artistId?.trimmed.isEmpty ?? true) && safeStart == 0 {
            var folderQuery = query
            folderQuery["IncludeItemTypes"] = "Folder,Book,MusicAlbum"
            let recursiveBrowse = (searchTerm?.trimmed.nonEmpty != nil) || (parentId?.trimmed.nonEmpty == nil)
            folderQuery["Recursive"] = recursiveBrowse ? "true" : "false"
            if let fallbackResp = try? await send(config, path: "/Users/\(config.userId)/Items", query: folderQuery) {
                let fallbackItems = (try? parseAlbums(fallbackResp.data, config: config)) ?? []
                if !fallbackItems.isEmpty {
                    items = fallbackItems
                    total = totalRecordCount(fallbackResp.data, fallback: fallbackItems.count)
                }
            }
        }
        return JellyfinPage(items: items, totalCount: total, startIndex: safeStart)
    }

    public func fetchSearchSuggestions(
        _ config: JellyfinConfig,
        query: String,
        parentId: String? = nil,
        isAudiobookLibrary: Bool = false,
        limit: Int = 12
    ) async throws -> [MusicSearchSuggestion] {
        let clean = query.trimmed
        guard !clean.isEmpty else { return [] }
        var out: [MusicSearchSuggestion] = []
        var seen: Set<String> = []
        func appendUnique(_ suggestion: MusicSearchSuggestion) {
            let key = "\(suggestion.keyword.lowercased())::\(suggestion.directAlbum?.id ?? "")"
            if seen.insert(key).inserted { out.append(suggestion) }
        }

        if isAudiobookLibrary {
            let books = (try? await fetchAlbumsPaged(config, parentId: parentId, searchTerm: clean, includeFolders: true, startIndex: 0, limit: 8).items) ?? []
            for book in books {
                appendUnique(MusicSearchSuggestion(keyword: book.name, subtitle: book.artist.isEmpty ? "有声书" : book.artist, typeBadge: "有声书", directAlbum: book))
            }
            if out.count < limit {
                let remaining = limit - out.count
                let episodes = (try? await fetchTracksPaged(config, parentId: parentId, searchTerm: clean, startIndex: 0, limit: remaining).items) ?? []
                for ep in episodes {
                    appendUnique(MusicSearchSuggestion(keyword: ep.title, subtitle: ep.album.nonEmpty ?? ep.artist, typeBadge: "分集"))
                }
            }
        } else {
            var hintQuery: [String: String] = [
                "UserId": config.userId,
                "SearchTerm": clean,
                "IncludeItemTypes": "Audio,MusicArtist,MusicAlbum",
                "Limit": String(limit)
            ]
            if let parentId = parentId?.trimmed.nonEmpty { hintQuery["ParentId"] = parentId }
            if let json = try? await send(config, path: "/Search/Hints", query: hintQuery).json() {
                for row in json.array("SearchHints") {
                    let name = row.string("Name").trimmed
                    guard !name.isEmpty else { continue }
                    let type = row.string("Type")
                    let badge = type == "MusicArtist" ? "歌手" : type == "MusicAlbum" ? "专辑" : "歌曲"
                    let subtitle = (row["Artists"] as? [String])?.first ?? row.string("Album")
                    appendUnique(MusicSearchSuggestion(keyword: name, subtitle: subtitle, typeBadge: badge))
                }
            }
            if out.count < 4 {
                let fallback = (try? await fetchTracksPaged(config, parentId: parentId, searchTerm: clean, startIndex: 0, limit: 8).items) ?? []
                for track in fallback {
                    appendUnique(MusicSearchSuggestion(keyword: track.title, subtitle: track.artist, typeBadge: "歌曲"))
                }
            }
        }
        return Array(out.prefix(limit))
    }

    public func resolveTrackAscendingOffset(
        _ config: JellyfinConfig,
        albumId: String,
        track: JellyfinTrack,
        totalCount: Int
    ) async -> Int {
        let safeTotal = max(1, totalCount)
        let titleDigits = track.title.matches("(\\d{1,5})").first.flatMap { $0.count > 1 ? Int($0[1]) : nil }
        let guessNum = (track.indexNumber.flatMap { $0 > 0 ? $0 : nil }) ?? titleDigits
        if let guess = guessNum {
            let start = min(max(0, safeTotal - 1), max(0, guess - 25))
            if let probe = try? await fetchTracksPaged(config, albumId: albumId, startIndex: start, limit: 80, sortOrder: "Ascending"),
               let idx = probe.items.firstIndex(where: { $0.id == track.id }) {
                return start + idx
            }
        }
        let scanLimit = min(safeTotal, 20_000)
        var offset = 0
        while offset < scanLimit {
            guard let page = try? await fetchTracksPaged(config, albumId: albumId, startIndex: offset, limit: 500, sortOrder: "Ascending"),
                  !page.items.isEmpty else { break }
            if let idx = page.items.firstIndex(where: { $0.id == track.id }) {
                return offset + idx
            }
            offset += page.items.count
            if !page.hasMore { break }
        }
        return 0
    }

    public func fetchLatestAdditions(_ config: JellyfinConfig, parentId: String? = nil, limit: Int = 20) async throws -> [JellyfinAlbum] {
        var query = ["IncludeItemTypes": "MusicAlbum,AudioBook", "Fields": "Overview,ChildCount", "Limit": String(limit)]; query["ParentId"] = parentId
        return try parseAlbums(await send(config, path: "/Users/\(config.userId)/Items/Latest", query: query).data, config: config)
    }

    public static func normalizeUuid(_ raw: String?) -> String {
        (raw ?? "").trimmed.replacingOccurrences(of: "-", with: "").lowercased()
    }

    /// Pure, unit-testable resolver for Jellyfin 10.9/10.10+ playlist ownership & edit permissions.
    public static func resolvePlaylistPermissions(
        currentUserId: String,
        itemCanDelete: Bool?,
        dtoForbidden: Bool,
        dtoOpenAccess: Bool?,
        dtoOwnerUserId: String?,
        dtoShares: [PlaylistShareEntry],
        directUserCanEdit: Bool?,
        directUserForbidden: Bool
    ) -> PlaylistAccessInfo {
        let myId = normalizeUuid(currentUserId)
        if dtoForbidden {
            return PlaylistAccessInfo(isPublic: true, canEdit: false, canDelete: false, isOwnedByCurrentUser: false)
        }
        let openAccess = dtoOpenAccess == true
        let myShare = dtoShares.first { normalizeUuid($0.userId) == myId }
        let ownerNorm = normalizeUuid(dtoOwnerUserId)

        let isOwner: Bool
        if !ownerNorm.isEmpty {
            isOwner = ownerNorm == myId
        } else if itemCanDelete == false {
            isOwner = false
        } else if directUserForbidden {
            isOwner = false
        } else if let myShare, !myShare.canEdit {
            isOwner = false
        } else if directUserCanEdit == false {
            isOwner = false
        } else if openAccess && myShare == nil && directUserCanEdit == nil && itemCanDelete != true {
            isOwner = false
        } else {
            isOwner = true
        }

        let canEdit: Bool
        if isOwner {
            canEdit = true
        } else if let myShare {
            canEdit = myShare.canEdit
        } else if let directUserCanEdit {
            canEdit = directUserCanEdit
        } else if directUserForbidden {
            canEdit = false
        } else if openAccess {
            canEdit = false
        } else {
            canEdit = itemCanDelete == true
        }

        let canDelete = itemCanDelete ?? isOwner
        let isPublic = openAccess || !isOwner
        return PlaylistAccessInfo(
            isPublic: isPublic,
            canEdit: canEdit,
            canDelete: canDelete,
            isOwnedByCurrentUser: isOwner
        )
    }

    private func fetchPlaylistAccessInfo(_ config: JellyfinConfig, playlistId: String, itemCanDelete: Bool?) async -> PlaylistAccessInfo {
        var dtoForbidden = false
        var dtoOpenAccess: Bool?
        var dtoOwnerUserId: String?
        var dtoShares: [PlaylistShareEntry] = []

        if let resp = try? await sendRaw(config, path: "/Playlists/\(playlistId)") {
            if resp.status == 403 {
                dtoForbidden = true
            } else if (200...299).contains(resp.status), let dto = try? resp.json() {
                dtoOpenAccess = dto["OpenAccess"] as? Bool
                dtoOwnerUserId = (dto["OwnerUserId"] as? String)?.nonEmpty ?? (dto["UserId"] as? String)?.nonEmpty
                dtoShares = dto.array("Shares").compactMap { row in
                    let uid = row.string("UserId").trimmed
                    guard !uid.isEmpty else { return nil }
                    return PlaylistShareEntry(userId: uid, canEdit: row["CanEdit"] as? Bool ?? false)
                }
            }
        }

        let myId = Self.normalizeUuid(config.userId)
        let hasMyShare = dtoShares.contains { Self.normalizeUuid($0.userId) == myId }
        var directUserCanEdit: Bool?
        var directUserForbidden = false

        if !dtoForbidden && !hasMyShare && !config.userId.trimmed.isEmpty {
            if let userResp = try? await sendRaw(config, path: "/Playlists/\(playlistId)/Users/\(config.userId)") {
                if userResp.status == 403 {
                    directUserForbidden = true
                } else if (200...299).contains(userResp.status), let json = try? userResp.json() {
                    directUserCanEdit = json["CanEdit"] as? Bool
                }
            }
        }

        return Self.resolvePlaylistPermissions(
            currentUserId: config.userId,
            itemCanDelete: itemCanDelete,
            dtoForbidden: dtoForbidden,
            dtoOpenAccess: dtoOpenAccess,
            dtoOwnerUserId: dtoOwnerUserId,
            dtoShares: dtoShares,
            directUserCanEdit: directUserCanEdit,
            directUserForbidden: directUserForbidden
        )
    }

    private func requirePlaylistWriteSuccess(_ response: HTTPResult) throws {
        if response.status == 403 {
            throw PlaylistPermissionError("没有该歌单的编辑权限（可能为他人共享的只读歌单）")
        }
        if !(200...299).contains(response.status) {
            let bodyText = (String(data: response.data, encoding: .utf8) ?? "").lowercased()
            if bodyText.contains("permission") || bodyText.contains("forbidden") || bodyText.contains("unauthorized") {
                throw PlaylistPermissionError("没有该歌单的编辑权限（可能为他人共享的只读歌单）")
            }
        }
        try response.requireSuccess()
    }

    public func fetchPlaylists(_ config: JellyfinConfig, limit: Int = 80) async throws -> [JellyfinPlaylist] {
        let rows = try await send(
            config,
            path: "/Users/\(config.userId)/Items",
            query: [
                "IncludeItemTypes": "Playlist",
                "Recursive": "true",
                "Fields": "Overview,ChildCount,CanDelete",
                "Limit": String(limit)
            ]
        ).json().array("Items")

        struct RawPlaylistRow {
            let index: Int
            let id: String
            let name: String
            let overview: String
            let imageUrl: String?
            let songCount: Int
            let canDelete: Bool?
        }

        let rawRows: [RawPlaylistRow] = try rows.enumerated().compactMap { idx, row in
            let id = row.string("Id").trimmed
            guard !id.isEmpty else { return nil }
            return RawPlaylistRow(
                index: idx,
                id: id,
                name: row.string("Name"),
                overview: row.string("Overview"),
                imageUrl: try imageURL(config: config, itemId: id).absoluteString,
                songCount: row.int("ChildCount"),
                canDelete: row["CanDelete"] as? Bool
            )
        }

        var indexedResults: [(Int, JellyfinPlaylist)] = []
        indexedResults.reserveCapacity(rawRows.count)
        await withTaskGroup(of: (Int, JellyfinPlaylist).self) { group in
            for row in rawRows {
                group.addTask {
                    let access = await self.fetchPlaylistAccessInfo(config, playlistId: row.id, itemCanDelete: row.canDelete)
                    let playlist = JellyfinPlaylist(
                        id: row.id,
                        name: row.name,
                        overview: row.overview,
                        imageUrl: row.imageUrl,
                        songCount: row.songCount,
                        isPublic: access.isPublic,
                        canEdit: access.canEdit,
                        canDelete: access.canDelete,
                        isOwnedByCurrentUser: access.isOwnedByCurrentUser,
                        ownerName: access.ownerName
                    )
                    return (row.index, playlist)
                }
            }
            for await pair in group {
                indexedResults.append(pair)
            }
        }
        return indexedResults.sorted { $0.0 < $1.0 }.map(\.1)
    }

    public func fetchPlaylistTracks(_ config: JellyfinConfig, playlistId: String) async throws -> [JellyfinTrack] {
        try await tracks(config, path: "/Playlists/\(playlistId)/Items", query: ["UserId": config.userId, "EnableUserData": "true", "Fields": trackFields])
    }

    @discardableResult
    public func createPlaylist(_ config: JellyfinConfig, name: String, itemIds: [String] = [], isPublic: Bool = false, overview: String = "") async throws -> JellyfinPlaylist {
        let cleanName = name.trimmed
        guard !cleanName.isEmpty else { throw NeonError.invalid("歌单名称不能为空") }
        let cleanOverview = overview.trimmed
        let createdId = try await send(
            config,
            path: "/Playlists",
            query: [
                "Name": cleanName,
                "Ids": itemIds.joined(separator: ","),
                "UserId": config.userId,
                "MediaType": "Audio",
                "IsPublic": isPublic ? "true" : "false"
            ],
            method: "POST",
            body: [
                "Name": cleanName,
                "Ids": itemIds,
                "UserId": config.userId,
                "MediaType": "Audio",
                "IsPublic": isPublic
            ]
        ).json().string("Id")

        if !createdId.isEmpty && !cleanOverview.isEmpty {
            _ = try? await sendRaw(
                config,
                path: "/Items/\(createdId)",
                method: "POST",
                body: ["Id": createdId, "Name": cleanName, "Overview": cleanOverview]
            )
        }
        let img = createdId.isEmpty ? nil : (try? imageURL(config: config, itemId: createdId).absoluteString)
        return JellyfinPlaylist(
            id: createdId,
            name: cleanName,
            overview: cleanOverview,
            imageUrl: img,
            songCount: itemIds.count,
            isPublic: isPublic,
            canEdit: true,
            canDelete: true,
            isOwnedByCurrentUser: true
        )
    }

    public func addTracksToPlaylist(_ config: JellyfinConfig, playlistId: String, itemIds: [String]) async throws {
        let resp = try await sendRaw(config, path: "/Playlists/\(playlistId)/Items", query: ["Ids": itemIds.joined(separator: ","), "UserId": config.userId], method: "POST")
        try requirePlaylistWriteSuccess(resp)
    }

    public func removeTrackFromPlaylist(_ config: JellyfinConfig, playlistId: String, playlistItemId: String) async throws {
        let resp = try await sendRaw(config, path: "/Playlists/\(playlistId)/Items", query: ["EntryIds": playlistItemId], method: "DELETE")
        try requirePlaylistWriteSuccess(resp)
    }

    public func deletePlaylist(_ config: JellyfinConfig, playlistId: String) async throws {
        let resp = try await sendRaw(config, path: "/Items/\(playlistId)", method: "DELETE")
        try requirePlaylistWriteSuccess(resp)
    }

    public func reportPlaybackProgress(_ config: JellyfinConfig, itemId: String, positionMs: Int64, paused: Bool, event: String = "Progress") async throws {
        _ = try await send(config, path: "/Sessions/Playing" + (event == "Start" ? "" : "/" + (event == "Stop" ? "Stopped" : "Progress")), method: "POST", body: ["ItemId": itemId, "PositionTicks": positionMs * 10000, "IsPaused": paused, "PlayMethod": "DirectStream", "CanSeek": true])
    }

    public func fetchTrackLyrics(_ config: JellyfinConfig, itemId: String) async throws -> [SubtitleCue] {
        let lyrics = try await send(config, path: "/Audio/\(itemId)/Lyrics").json().array("Lyrics")
        return lyrics.enumerated().compactMap { i, line in let start = line.int64("Start") / 10000; let text = line.string("Text"); return text.isEmpty ? nil : SubtitleCue(startMs: start, endMs: i + 1 < lyrics.count ? lyrics[i + 1].int64("Start") / 10000 : start + 6000, text: text) }
    }
}

private extension String {
    var nonEmpty: String? { trimmed.isEmpty ? nil : self }
}
