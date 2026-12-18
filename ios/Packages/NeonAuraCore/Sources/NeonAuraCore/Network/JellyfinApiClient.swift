import Foundation

public struct JellyfinAuthResult: Sendable { public var resolvedConfig: JellyfinConfig; public var message: String; public var trackCount: Int }
public final class JellyfinApiClient {
    private let transport: HTTPTransport
    public init(transport: HTTPTransport = URLSessionTransport()) { self.transport = transport }
    public func authHeaders(token: String = "") -> [String: String] {
        let auth = "MediaBrowser Client=\"NeonAuraPlay\", Device=\"iOS\", DeviceId=\"neonaura-ios-01\", Version=\"1.0\"" + (token.isEmpty ? "" : ", Token=\"\(token.replacingOccurrences(of: "\"", with: ""))\"")
        return ["Authorization": auth, "X-Emby-Authorization": auth, "X-Emby-Token": token, "Accept": "application/json"]
    }
    public func streamURL(config: JellyfinConfig, itemId: String, video: Bool = false) throws -> URL { try HTTPUtilities.url(base: config.serverUrl, path: "/\(video ? "Videos" : "Audio")/\(itemId)/stream", query: ["static": "true", "api_key": config.apiKey]) }
    public func imageURL(config: JellyfinConfig, itemId: String, backdrop: Bool = false) throws -> URL { try HTTPUtilities.url(base: config.serverUrl, path: "/Items/\(itemId)/Images/\(backdrop ? "Backdrop/0" : "Primary")", query: ["maxWidth": backdrop ? "960" : "480", "quality": "90", "api_key": config.apiKey]) }
    private func send(_ config: JellyfinConfig, path: String, query: [String: String] = [:], method: String = "GET", body: [String: Any]? = nil) async throws -> HTTPResult {
        let url = try HTTPUtilities.url(base: config.serverUrl, path: path, query: query)
        let request = try HTTPUtilities.request(url: url, method: method, json: body, headers: authHeaders(token: config.apiKey))
        var response = try await transport.send(request)
        if response.status == 401, !config.apiKey.isEmpty {
            var fallback = query; fallback["api_key"] = config.apiKey
            response = try await transport.send(HTTPUtilities.request(url: HTTPUtilities.url(base: config.serverUrl, path: path, query: fallback), method: method, json: body, headers: authHeaders(token: config.apiKey)))
        }
        try response.requireSuccess(); return response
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
    public func fetchCurrentUserName(_ config: JellyfinConfig) async throws -> String { try await send(config, path: "/Users/\(config.userId.isEmpty ? "Me" : config.userId)").json().string("Name") }
    private func itemRows(_ data: Data) throws -> [[String: Any]] { let value = try JSONSerialization.jsonObject(with: data); return (value as? [String: Any])?.array("Items") ?? value as? [[String: Any]] ?? [] }
    public func parseVideoItems(_ data: Data, config: JellyfinConfig) throws -> [JellyfinVideoItem] {
        try itemRows(data).filter { !$0.string("Id").isEmpty }.map { item in
            let user = item.object("UserData"), tags = item.object("ImageTags")
            return JellyfinVideoItem(id: item.string("Id"), title: item.string("Name"), originalTitle: item.string("OriginalTitle"), itemType: item.string("Type", "Movie"), seriesId: item["SeriesId"] as? String, seriesName: item["SeriesName"] as? String, seasonId: item["SeasonId"] as? String, seasonName: item["SeasonName"] as? String, seasonNumber: item["ParentIndexNumber"] as? Int, episodeNumber: item["IndexNumber"] as? Int, year: item["ProductionYear"] as? Int, communityRating: (item["CommunityRating"] as? NSNumber)?.doubleValue, durationMs: item.int64("RunTimeTicks") / 10000, playbackPositionMs: user.int64("PlaybackPositionTicks") / 10000, overview: item.string("Overview"), imageUrl: tags["Primary"] == nil ? nil : try imageURL(config: config, itemId: item.string("Id")).absoluteString, backdropUrl: try imageURL(config: config, itemId: item.string("Id"), backdrop: true).absoluteString, streamUrl: try streamURL(config: config, itemId: item.string("Id"), video: true).absoluteString, authHeader: authHeaders(token: config.apiKey)["Authorization"], container: item["Container"] as? String)
        }
    }
    public func parseTracks(_ data: Data, config: JellyfinConfig) throws -> [JellyfinTrack] {
        try itemRows(data).filter { !$0.string("Id").isEmpty }.map { item in
            let user = item.object("UserData"), artist = (item["Artists"] as? [String])?.joined(separator: " / ") ?? item.string("AlbumArtist", "未知歌手")
            return JellyfinTrack(id: item.string("Id"), title: item.string("Name"), artist: artist, album: item.string("Album"), albumId: item["AlbumId"] as? String, durationMs: item.int64("RunTimeTicks") / 10000, imageUrl: try imageURL(config: config, itemId: item.string("Id")).absoluteString, streamUrl: try streamURL(config: config, itemId: item.string("Id")).absoluteString, authHeader: authHeaders(token: config.apiKey)["Authorization"], container: item["Container"] as? String, hasLyrics: item["HasLyrics"] as? Bool ?? false, itemType: item.string("Type", "Audio"), isFavorite: user["IsFavorite"] as? Bool ?? false, playCount: user.int("PlayCount"), playbackPositionMs: user.int64("PlaybackPositionTicks") / 10000, overview: item.string("Overview"), playlistItemId: item["PlaylistItemId"] as? String)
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
    public func fetchResumeVideoItems(_ config: JellyfinConfig, limit: Int = 16) async throws -> [JellyfinVideoItem] { try parseVideoItems(await send(config, path: "/Users/\(config.userId)/Items/Resume", query: ["MediaTypes": "Video", "Limit": String(limit)]).data, config: config) }
    public func fetchSeriesSeasons(_ config: JellyfinConfig, seriesId: String) async throws -> [JellyfinVideoItem] { try parseVideoItems(await send(config, path: "/Shows/\(seriesId)/Seasons", query: ["UserId": config.userId]).data, config: config) }
    public func fetchSeasonEpisodes(_ config: JellyfinConfig, seriesId: String, seasonId: String? = nil) async throws -> [JellyfinVideoItem] { var query = ["UserId": config.userId]; query["SeasonId"] = seasonId; return try parseVideoItems(await send(config, path: "/Shows/\(seriesId)/Episodes", query: query).data, config: config) }
    public func fetchVideoItemDetail(_ config: JellyfinConfig, itemId: String) async throws -> JellyfinVideoItem {
        let response = try await send(config, path: "/Users/\(config.userId)/Items/\(itemId)")
        let data = try JSONSerialization.data(withJSONObject: ["Items": [response.json()]])
        guard let item = try parseVideoItems(data, config: config).first else { throw NeonError.invalid("影片不存在") }; return item
    }
    public func fetchTracks(_ config: JellyfinConfig, parentId: String? = nil, searchTerm: String? = nil, artistId: String? = nil, limit: Int = 200) async throws -> [JellyfinTrack] {
        var query = ["IncludeItemTypes": "Audio,AudioBook", "Recursive": "true", "Limit": String(limit), "SortBy": "SortName", "Fields": "MediaSources,Overview,Genres"]
        query["ParentId"] = parentId; query["SearchTerm"] = searchTerm; query["ArtistIds"] = artistId
        return try await tracks(config, query: query)
    }
    private func tracks(_ config: JellyfinConfig, path: String? = nil, query: [String: String]) async throws -> [JellyfinTrack] { try parseTracks(await send(config, path: path ?? "/Users/\(config.userId)/Items", query: query).data, config: config) }
    public func fetchDailyRecommendations(_ config: JellyfinConfig, parentId: String? = nil, limit: Int = 20) async throws -> [JellyfinTrack] { var query = ["IncludeItemTypes": "Audio,AudioBook", "Recursive": "true", "SortBy": "Random", "Limit": String(limit)]; query["ParentId"] = parentId; return try await tracks(config, query: query) }
    public func fetchResumeAndRecent(_ config: JellyfinConfig, parentId: String? = nil, limit: Int = 20) async throws -> [JellyfinTrack] {
        var query = ["IncludeItemTypes": "Audio,AudioBook", "Limit": String(limit)]; query["ParentId"] = parentId
        let resume = (try? await tracks(config, path: "/Users/\(config.userId)/Items/Resume", query: query)) ?? []
        query["SortBy"] = "DatePlayed"; query["SortOrder"] = "Descending"; query["Recursive"] = "true"; query["Filters"] = "IsPlayed"
        let recent = try await tracks(config, query: query)
        var seen: Set<String> = []; return (resume + recent).filter { seen.insert($0.id).inserted }
    }
    public func fetchFavoriteTracks(_ config: JellyfinConfig, parentId: String? = nil, limit: Int = 150) async throws -> [JellyfinTrack] { var query = ["IncludeItemTypes": "Audio,AudioBook", "Recursive": "true", "Filters": "IsFavorite", "Limit": String(limit)]; query["ParentId"] = parentId; return try await tracks(config, query: query) }
    public func fetchInstantMix(_ config: JellyfinConfig, itemId: String, limit: Int = 50) async throws -> [JellyfinTrack] { try await tracks(config, path: "/Items/\(itemId)/InstantMix", query: ["UserId": config.userId, "Limit": String(limit)]) }
    public func setItemFavorite(_ config: JellyfinConfig, itemId: String, favorite: Bool) async throws { _ = try await send(config, path: "/Users/\(config.userId)/FavoriteItems/\(itemId)", method: favorite ? "POST" : "DELETE") }
    public func fetchArtists(_ config: JellyfinConfig, parentId: String? = nil, searchTerm: String? = nil) async throws -> [JellyfinArtist] {
        var query = ["UserId": config.userId, "Recursive": "true", "Limit": "150"]; query["ParentId"] = parentId; query["SearchTerm"] = searchTerm
        return try await send(config, path: "/Artists", query: query).json().array("Items").map { JellyfinArtist(id: $0.string("Id"), name: $0.string("Name"), imageUrl: try imageURL(config: config, itemId: $0.string("Id")).absoluteString, albumCount: $0.int("AlbumCount"), songCount: $0.int("SongCount"), overview: $0.string("Overview")) }
    }
    public func fetchAlbums(_ config: JellyfinConfig, parentId: String? = nil, artistId: String? = nil) async throws -> [JellyfinAlbum] {
        var query = ["IncludeItemTypes": "MusicAlbum", "Recursive": "true", "Limit": "150"]; query["ParentId"] = parentId; query["ArtistIds"] = artistId
        return try await send(config, path: "/Users/\(config.userId)/Items", query: query).json().array("Items").map { JellyfinAlbum(id: $0.string("Id"), name: $0.string("Name"), artist: $0.string("AlbumArtist"), year: $0["ProductionYear"] as? Int, imageUrl: try imageURL(config: config, itemId: $0.string("Id")).absoluteString, songCount: $0.int("ChildCount")) }
    }
    public func fetchLatestAdditions(_ config: JellyfinConfig, parentId: String? = nil, limit: Int = 20) async throws -> [JellyfinAlbum] {
        var query = ["IncludeItemTypes": "MusicAlbum,AudioBook", "Limit": String(limit)]; query["ParentId"] = parentId
        return try itemRows(await send(config, path: "/Users/\(config.userId)/Items/Latest", query: query).data).map { JellyfinAlbum(id: $0.string("Id"), name: $0.string("Name"), artist: $0.string("AlbumArtist"), year: $0["ProductionYear"] as? Int, imageUrl: try imageURL(config: config, itemId: $0.string("Id")).absoluteString, songCount: $0.int("ChildCount"), itemType: $0.string("Type", "MusicAlbum")) }
    }
    public func fetchPlaylists(_ config: JellyfinConfig, limit: Int = 50) async throws -> [JellyfinPlaylist] {
        try await send(config, path: "/Users/\(config.userId)/Items", query: ["IncludeItemTypes": "Playlist", "Recursive": "true", "Limit": String(limit)]).json().array("Items").map { JellyfinPlaylist(id: $0.string("Id"), name: $0.string("Name"), overview: $0.string("Overview"), imageUrl: try imageURL(config: config, itemId: $0.string("Id")).absoluteString, songCount: $0.int("ChildCount")) }
    }
    public func fetchPlaylistTracks(_ config: JellyfinConfig, playlistId: String) async throws -> [JellyfinTrack] { try await tracks(config, path: "/Playlists/\(playlistId)/Items", query: ["UserId": config.userId]) }
    public func createPlaylist(_ config: JellyfinConfig, name: String, itemIds: [String] = []) async throws -> String {
        guard !name.trimmed.isEmpty else { throw NeonError.invalid("歌单名称不能为空") }
        return try await send(config, path: "/Playlists", query: ["Name": name.trimmed, "Ids": itemIds.joined(separator: ","), "UserId": config.userId, "MediaType": "Audio"], method: "POST", body: ["Name": name.trimmed, "Ids": itemIds, "UserId": config.userId, "MediaType": "Audio"]).json().string("Id")
    }
    public func addTracksToPlaylist(_ config: JellyfinConfig, playlistId: String, itemIds: [String]) async throws { _ = try await send(config, path: "/Playlists/\(playlistId)/Items", query: ["Ids": itemIds.joined(separator: ","), "UserId": config.userId], method: "POST") }
    public func removeTrackFromPlaylist(_ config: JellyfinConfig, playlistId: String, playlistItemId: String) async throws { _ = try await send(config, path: "/Playlists/\(playlistId)/Items", query: ["EntryIds": playlistItemId], method: "DELETE") }
    public func deletePlaylist(_ config: JellyfinConfig, playlistId: String) async throws { _ = try await send(config, path: "/Items/\(playlistId)", method: "DELETE") }
    public func reportPlaybackProgress(_ config: JellyfinConfig, itemId: String, positionMs: Int64, paused: Bool, event: String = "Progress") async throws {
        _ = try await send(config, path: "/Sessions/Playing" + (event == "Start" ? "" : "/" + (event == "Stop" ? "Stopped" : "Progress")), method: "POST", body: ["ItemId": itemId, "PositionTicks": positionMs * 10000, "IsPaused": paused, "PlayMethod": "DirectStream", "CanSeek": true])
    }
    public func fetchTrackLyrics(_ config: JellyfinConfig, itemId: String) async throws -> [SubtitleCue] {
        let lyrics = try await send(config, path: "/Audio/\(itemId)/Lyrics").json().array("Lyrics")
        return lyrics.enumerated().compactMap { i, line in let start = line.int64("Start") / 10000; let text = line.string("Text"); return text.isEmpty ? nil : SubtitleCue(startMs: start, endMs: i + 1 < lyrics.count ? lyrics[i + 1].int64("Start") / 10000 : start + 6000, text: text) }
    }
}
