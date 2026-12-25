import Foundation

public struct JellyfinConfig: Codable, Equatable, Sendable {
    public var serverUrl: String
    public var username: String
    public var password: String
    public var apiKey: String
    public var userId: String
    public var serverName: String
    public var displayName: String
    public init(serverUrl: String = "", username: String = "", password: String = "", apiKey: String = "", userId: String = "", serverName: String = "Jellyfin 媒体库", displayName: String = "") {
        self.serverUrl = serverUrl
        self.username = username
        self.password = password
        self.apiKey = apiKey
        self.userId = userId
        self.serverName = serverName
        self.displayName = displayName
    }
    enum CodingKeys: String, CodingKey { case serverUrl, username, password, apiKey, userId, serverName, displayName }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        serverUrl = try c.decodeIfPresent(String.self, forKey: .serverUrl) ?? ""
        username = try c.decodeIfPresent(String.self, forKey: .username) ?? ""
        password = try c.decodeIfPresent(String.self, forKey: .password) ?? ""
        apiKey = try c.decodeIfPresent(String.self, forKey: .apiKey) ?? ""
        userId = try c.decodeIfPresent(String.self, forKey: .userId) ?? ""
        serverName = try c.decodeIfPresent(String.self, forKey: .serverName) ?? "Jellyfin 媒体库"
        displayName = try c.decodeIfPresent(String.self, forKey: .displayName) ?? ""
    }
}

public struct MusicPlaybackSchedule: Codable, Equatable, Sendable {
    public var enabled: Bool
    public var startEnabled: Bool
    public var startHour: Int
    public var startMinute: Int
    public var stopEnabled: Bool
    public var stopHour: Int
    public var stopMinute: Int
    public var repeatDaily: Bool
    public init(enabled: Bool = false, startEnabled: Bool = true, startHour: Int = 8, startMinute: Int = 0, stopEnabled: Bool = true, stopHour: Int = 9, stopMinute: Int = 0, repeatDaily: Bool = true) {
        self.enabled = enabled
        self.startEnabled = startEnabled
        self.startHour = startHour
        self.startMinute = startMinute
        self.stopEnabled = stopEnabled
        self.stopHour = stopHour
        self.stopMinute = stopMinute
        self.repeatDaily = repeatDaily
    }
    enum CodingKeys: String, CodingKey { case enabled, startEnabled, startHour, startMinute, stopEnabled, stopHour, stopMinute, repeatDaily }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        enabled = try c.decodeIfPresent(Bool.self, forKey: .enabled) ?? false
        startEnabled = try c.decodeIfPresent(Bool.self, forKey: .startEnabled) ?? true
        startHour = try c.decodeIfPresent(Int.self, forKey: .startHour) ?? 8
        startMinute = try c.decodeIfPresent(Int.self, forKey: .startMinute) ?? 0
        stopEnabled = try c.decodeIfPresent(Bool.self, forKey: .stopEnabled) ?? true
        stopHour = try c.decodeIfPresent(Int.self, forKey: .stopHour) ?? 9
        stopMinute = try c.decodeIfPresent(Int.self, forKey: .stopMinute) ?? 0
        repeatDaily = try c.decodeIfPresent(Bool.self, forKey: .repeatDaily) ?? true
    }
}

public struct JellyfinLibraryView: Codable, Equatable, Sendable, Identifiable {
    public var id: String
    public var name: String
    public var collectionType: String
    public var imageUrl: String?
    public init(id: String = "", name: String = "", collectionType: String = "music", imageUrl: String? = nil) {
        self.id = id
        self.name = name
        self.collectionType = collectionType
        self.imageUrl = imageUrl
    }
    enum CodingKeys: String, CodingKey { case id, name, collectionType, imageUrl }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        collectionType = try c.decodeIfPresent(String.self, forKey: .collectionType) ?? "music"
        imageUrl = try c.decodeIfPresent(String.self, forKey: .imageUrl)
    }
}

public struct JellyfinVideoLibrary: Codable, Equatable, Sendable, Identifiable {
    public var id: String
    public var name: String
    public var collectionType: String
    public var imageUrl: String?
    public init(id: String = "", name: String = "", collectionType: String = "movies", imageUrl: String? = nil) {
        self.id = id
        self.name = name
        self.collectionType = collectionType
        self.imageUrl = imageUrl
    }
    enum CodingKeys: String, CodingKey { case id, name, collectionType, imageUrl }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        collectionType = try c.decodeIfPresent(String.self, forKey: .collectionType) ?? "movies"
        imageUrl = try c.decodeIfPresent(String.self, forKey: .imageUrl)
    }
}

public struct JellyfinVideoItem: Codable, Equatable, Sendable, Identifiable {
    public var id: String
    public var title: String
    public var originalTitle: String
    public var itemType: String
    public var seriesId: String?
    public var seriesName: String?
    public var seasonId: String?
    public var seasonName: String?
    public var seasonNumber: Int?
    public var episodeNumber: Int?
    public var year: Int?
    public var communityRating: Double?
    public var durationMs: Int64
    public var playbackPositionMs: Int64
    public var overview: String
    public var imageUrl: String?
    public var backdropUrl: String?
    public var streamUrl: String
    public var authHeader: String?
    public var container: String?
    public init(id: String = "", title: String = "", originalTitle: String = "", itemType: String = "Movie", seriesId: String? = nil, seriesName: String? = nil, seasonId: String? = nil, seasonName: String? = nil, seasonNumber: Int? = nil, episodeNumber: Int? = nil, year: Int? = nil, communityRating: Double? = nil, durationMs: Int64 = 0, playbackPositionMs: Int64 = 0, overview: String = "", imageUrl: String? = nil, backdropUrl: String? = nil, streamUrl: String = "", authHeader: String? = nil, container: String? = nil) {
        self.id = id
        self.title = title
        self.originalTitle = originalTitle
        self.itemType = itemType
        self.seriesId = seriesId
        self.seriesName = seriesName
        self.seasonId = seasonId
        self.seasonName = seasonName
        self.seasonNumber = seasonNumber
        self.episodeNumber = episodeNumber
        self.year = year
        self.communityRating = communityRating
        self.durationMs = durationMs
        self.playbackPositionMs = playbackPositionMs
        self.overview = overview
        self.imageUrl = imageUrl
        self.backdropUrl = backdropUrl
        self.streamUrl = streamUrl
        self.authHeader = authHeader
        self.container = container
    }
    enum CodingKeys: String, CodingKey { case id, title, originalTitle, itemType, seriesId, seriesName, seasonId, seasonName, seasonNumber, episodeNumber, year, communityRating, durationMs, playbackPositionMs, overview, imageUrl, backdropUrl, streamUrl, authHeader, container }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        originalTitle = try c.decodeIfPresent(String.self, forKey: .originalTitle) ?? ""
        itemType = try c.decodeIfPresent(String.self, forKey: .itemType) ?? "Movie"
        seriesId = try c.decodeIfPresent(String.self, forKey: .seriesId)
        seriesName = try c.decodeIfPresent(String.self, forKey: .seriesName)
        seasonId = try c.decodeIfPresent(String.self, forKey: .seasonId)
        seasonName = try c.decodeIfPresent(String.self, forKey: .seasonName)
        seasonNumber = try c.decodeIfPresent(Int.self, forKey: .seasonNumber)
        episodeNumber = try c.decodeIfPresent(Int.self, forKey: .episodeNumber)
        year = try c.decodeIfPresent(Int.self, forKey: .year)
        communityRating = try c.decodeIfPresent(Double.self, forKey: .communityRating)
        durationMs = try c.decodeIfPresent(Int64.self, forKey: .durationMs) ?? 0
        playbackPositionMs = try c.decodeIfPresent(Int64.self, forKey: .playbackPositionMs) ?? 0
        overview = try c.decodeIfPresent(String.self, forKey: .overview) ?? ""
        imageUrl = try c.decodeIfPresent(String.self, forKey: .imageUrl)
        backdropUrl = try c.decodeIfPresent(String.self, forKey: .backdropUrl)
        streamUrl = try c.decodeIfPresent(String.self, forKey: .streamUrl) ?? ""
        authHeader = try c.decodeIfPresent(String.self, forKey: .authHeader)
        container = try c.decodeIfPresent(String.self, forKey: .container)
    }
}

public struct UnifiedVideoItem: Codable, Equatable, Sendable, Identifiable {
    public var mediaKey: String
    public var sourceType: VideoSourceType
    public var title: String
    public var subtitle: String
    public var streamUrl: String?
    public var localFilePath: String?
    public var contentUri: String?
    public var authHeader: String?
    public var artworkUrl: String?
    public var durationMs: Int64
    public var cachedSongId: Int64?
    public var serverId: Int64?
    public var remotePath: String?
    public var jellyfinItemId: String?
    public var localSubtitleUri: String?
    public var id: String { mediaKey }
    public init(mediaKey: String = "", sourceType: VideoSourceType = VideoSourceType.JELLYFIN, title: String = "", subtitle: String = "", streamUrl: String? = nil, localFilePath: String? = nil, contentUri: String? = nil, authHeader: String? = nil, artworkUrl: String? = nil, durationMs: Int64 = 0, cachedSongId: Int64? = nil, serverId: Int64? = nil, remotePath: String? = nil, jellyfinItemId: String? = nil, localSubtitleUri: String? = nil) {
        self.mediaKey = mediaKey
        self.sourceType = sourceType
        self.title = title
        self.subtitle = subtitle
        self.streamUrl = streamUrl
        self.localFilePath = localFilePath
        self.contentUri = contentUri
        self.authHeader = authHeader
        self.artworkUrl = artworkUrl
        self.durationMs = durationMs
        self.cachedSongId = cachedSongId
        self.serverId = serverId
        self.remotePath = remotePath
        self.jellyfinItemId = jellyfinItemId
        self.localSubtitleUri = localSubtitleUri
    }
    enum CodingKeys: String, CodingKey { case mediaKey, sourceType, title, subtitle, streamUrl, localFilePath, contentUri, authHeader, artworkUrl, durationMs, cachedSongId, serverId, remotePath, jellyfinItemId, localSubtitleUri }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        mediaKey = try c.decodeIfPresent(String.self, forKey: .mediaKey) ?? ""
        sourceType = try c.decodeIfPresent(VideoSourceType.self, forKey: .sourceType) ?? VideoSourceType.JELLYFIN
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        subtitle = try c.decodeIfPresent(String.self, forKey: .subtitle) ?? ""
        streamUrl = try c.decodeIfPresent(String.self, forKey: .streamUrl)
        localFilePath = try c.decodeIfPresent(String.self, forKey: .localFilePath)
        contentUri = try c.decodeIfPresent(String.self, forKey: .contentUri)
        authHeader = try c.decodeIfPresent(String.self, forKey: .authHeader)
        artworkUrl = try c.decodeIfPresent(String.self, forKey: .artworkUrl)
        durationMs = try c.decodeIfPresent(Int64.self, forKey: .durationMs) ?? 0
        cachedSongId = try c.decodeIfPresent(Int64.self, forKey: .cachedSongId)
        serverId = try c.decodeIfPresent(Int64.self, forKey: .serverId)
        remotePath = try c.decodeIfPresent(String.self, forKey: .remotePath)
        jellyfinItemId = try c.decodeIfPresent(String.self, forKey: .jellyfinItemId)
        localSubtitleUri = try c.decodeIfPresent(String.self, forKey: .localSubtitleUri)
    }
}

public struct JellyfinPlaylist: Codable, Equatable, Sendable, Identifiable {
    public var id: String
    public var name: String
    public var overview: String
    public var imageUrl: String?
    public var songCount: Int
    public var isPublic: Bool
    public var canEdit: Bool
    public var canDelete: Bool
    public var isOwnedByCurrentUser: Bool
    public var ownerName: String
    public var isSharedSection: Bool { !isOwnedByCurrentUser || isPublic }
    public var visibilityLabel: String {
        if !isOwnedByCurrentUser && canEdit { return "共享 · 可编辑" }
        if !isOwnedByCurrentUser { return "共享 · 只读" }
        if isPublic { return "我共享的" }
        return "私有"
    }
    public init(id: String = "", name: String = "", overview: String = "", imageUrl: String? = nil, songCount: Int = 0, isPublic: Bool = false, canEdit: Bool = true, canDelete: Bool = true, isOwnedByCurrentUser: Bool = true, ownerName: String = "") {
        self.id = id
        self.name = name
        self.overview = overview
        self.imageUrl = imageUrl
        self.songCount = songCount
        self.isPublic = isPublic
        self.canEdit = canEdit
        self.canDelete = canDelete
        self.isOwnedByCurrentUser = isOwnedByCurrentUser
        self.ownerName = ownerName
    }
    enum CodingKeys: String, CodingKey { case id, name, overview, imageUrl, songCount, isPublic, canEdit, canDelete, isOwnedByCurrentUser, ownerName }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        overview = try c.decodeIfPresent(String.self, forKey: .overview) ?? ""
        imageUrl = try c.decodeIfPresent(String.self, forKey: .imageUrl)
        songCount = try c.decodeIfPresent(Int.self, forKey: .songCount) ?? 0
        isPublic = try c.decodeIfPresent(Bool.self, forKey: .isPublic) ?? false
        canEdit = try c.decodeIfPresent(Bool.self, forKey: .canEdit) ?? true
        canDelete = try c.decodeIfPresent(Bool.self, forKey: .canDelete) ?? true
        isOwnedByCurrentUser = try c.decodeIfPresent(Bool.self, forKey: .isOwnedByCurrentUser) ?? true
        ownerName = try c.decodeIfPresent(String.self, forKey: .ownerName) ?? ""
    }
}

public struct CreatePlaylistRequest: Equatable, Sendable {
    public var name: String
    public var isPublic: Bool
    public var overview: String
    public var initialTracks: [JellyfinTrack]
    public init(name: String, isPublic: Bool = false, overview: String = "", initialTracks: [JellyfinTrack] = []) {
        self.name = name
        self.isPublic = isPublic
        self.overview = overview
        self.initialTracks = initialTracks
    }
}

public enum JellyfinMetadataParser {
    public static func splitMetadataValues(_ raw: [String]) -> [String] {
        var seen: Set<String> = []
        var result: [String] = []
        let separators = CharacterSet(charactersIn: ";；,，/")
        for entry in raw {
            for part in entry.components(separatedBy: separators) {
                let clean = part.trimmingCharacters(in: .whitespacesAndNewlines)
                if !clean.isEmpty, seen.insert(clean.lowercased()).inserted {
                    result.append(clean)
                }
            }
        }
        return result
    }

    public static func extractArtistCandidates(rawArtist: String, knownArtistNames: [String] = []) -> [String] {
        let cleanRaw = rawArtist.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanRaw.isEmpty else { return [] }
        if knownArtistNames.contains(where: { $0.trimmingCharacters(in: .whitespacesAndNewlines).caseInsensitiveCompare(cleanRaw) == .orderedSame }) {
            return [cleanRaw]
        }
        let featNormalized: String
        if let regex = try? NSRegularExpression(pattern: "\\s+(?:feat\\.?|ft\\.?|featuring)\\s+", options: [.caseInsensitive]) {
            let range = NSRange(cleanRaw.startIndex..<cleanRaw.endIndex, in: cleanRaw)
            featNormalized = regex.stringByReplacingMatches(in: cleanRaw, options: [], range: range, withTemplate: "/")
        } else {
            featNormalized = cleanRaw
        }
        let separators = CharacterSet(charactersIn: "/、;；,，")
        var seen: Set<String> = []
        var result: [String] = []
        for token in featNormalized.components(separatedBy: separators) {
            let name = token.trimmingCharacters(in: .whitespacesAndNewlines)
            if !name.isEmpty, seen.insert(name.lowercased()).inserted {
                result.append(name)
            }
        }
        return result.isEmpty ? [cleanRaw] : result
    }
}

public struct JellyfinAlbum: Codable, Equatable, Sendable, Identifiable {
    public var id: String
    public var name: String
    public var artist: String
    public var year: Int?
    public var imageUrl: String?
    public var songCount: Int
    public var itemType: String
    public var overview: String
    public var genres: [String]
    public var tags: [String]
    public var communityRating: Double?

    public var isPodcast: Bool {
        let tagTokens = JellyfinMetadataParser.splitMetadataValues(tags)
        let genreTokens = JellyfinMetadataParser.splitMetadataValues(genres)
        return tagTokens.contains(where: { $0.caseInsensitiveCompare("podcast") == .orderedSame || $0.caseInsensitiveCompare("podcasts") == .orderedSame })
            || genreTokens.contains(where: {
                $0.caseInsensitiveCompare("podcast") == .orderedSame
                    || $0.caseInsensitiveCompare("podcasts") == .orderedSame
                    || $0.contains("播客")
            })
    }

    public var podcastSubGenres: [String] {
        JellyfinMetadataParser.splitMetadataValues(genres).filter {
            $0.caseInsensitiveCompare("podcast") != .orderedSame
                && $0.caseInsensitiveCompare("podcasts") != .orderedSame
        }
    }

    public init(id: String = "", name: String = "", artist: String = "", year: Int? = nil, imageUrl: String? = nil, songCount: Int = 0, itemType: String = "MusicAlbum", overview: String = "", genres: [String] = [], tags: [String] = [], communityRating: Double? = nil) {
        self.id = id
        self.name = name
        self.artist = artist
        self.year = year
        self.imageUrl = imageUrl
        self.songCount = songCount
        self.itemType = itemType
        self.overview = overview
        self.genres = genres
        self.tags = tags
        self.communityRating = communityRating.flatMap { $0.isFinite && $0 > 0 ? $0 : nil }
    }
    enum CodingKeys: String, CodingKey { case id, name, artist, year, imageUrl, songCount, itemType, overview, genres, tags, communityRating }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        artist = try c.decodeIfPresent(String.self, forKey: .artist) ?? ""
        year = try c.decodeIfPresent(Int.self, forKey: .year)
        imageUrl = try c.decodeIfPresent(String.self, forKey: .imageUrl)
        songCount = try c.decodeIfPresent(Int.self, forKey: .songCount) ?? 0
        itemType = try c.decodeIfPresent(String.self, forKey: .itemType) ?? "MusicAlbum"
        overview = try c.decodeIfPresent(String.self, forKey: .overview) ?? ""
        genres = try c.decodeIfPresent([String].self, forKey: .genres) ?? []
        tags = try c.decodeIfPresent([String].self, forKey: .tags) ?? []
        let rawRating = try c.decodeIfPresent(Double.self, forKey: .communityRating)
        communityRating = rawRating.flatMap { $0.isFinite && $0 > 0 ? $0 : nil }
    }
}

public struct JellyfinArtist: Codable, Equatable, Sendable, Identifiable {
    public var id: String
    public var name: String
    public var imageUrl: String?
    public var albumCount: Int
    public var songCount: Int
    public var overview: String
    public var communityRating: Double?
    public init(id: String = "", name: String = "", imageUrl: String? = nil, albumCount: Int = 0, songCount: Int = 0, overview: String = "", communityRating: Double? = nil) {
        self.id = id
        self.name = name
        self.imageUrl = imageUrl
        self.albumCount = albumCount
        self.songCount = songCount
        self.overview = overview
        self.communityRating = communityRating.flatMap { $0.isFinite && $0 > 0 ? $0 : nil }
    }
    enum CodingKeys: String, CodingKey { case id, name, imageUrl, albumCount, songCount, overview, communityRating }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        imageUrl = try c.decodeIfPresent(String.self, forKey: .imageUrl)
        albumCount = try c.decodeIfPresent(Int.self, forKey: .albumCount) ?? 0
        songCount = try c.decodeIfPresent(Int.self, forKey: .songCount) ?? 0
        overview = try c.decodeIfPresent(String.self, forKey: .overview) ?? ""
        let rawRating = try c.decodeIfPresent(Double.self, forKey: .communityRating)
        communityRating = rawRating.flatMap { $0.isFinite && $0 > 0 ? $0 : nil }
    }
}

public struct JellyfinTrack: Codable, Equatable, Sendable, Identifiable {
    public var id: String
    public var title: String
    public var artist: String
    public var album: String
    public var albumId: String?
    public var durationMs: Int64
    public var imageUrl: String?
    public var streamUrl: String
    public var authHeader: String?
    public var container: String?
    public var hasLyrics: Bool
    public var itemType: String
    public var isFavorite: Bool
    public var playCount: Int
    public var playbackPositionMs: Int64
    public var overview: String
    public var playlistItemId: String?
    public var indexNumber: Int?
    public var parentIndexNumber: Int?
    public var genres: [String]
    public var tags: [String]
    public var communityRating: Double?

    public var isPodcast: Bool {
        let tagTokens = JellyfinMetadataParser.splitMetadataValues(tags)
        let genreTokens = JellyfinMetadataParser.splitMetadataValues(genres)
        return tagTokens.contains(where: { $0.caseInsensitiveCompare("podcast") == .orderedSame || $0.caseInsensitiveCompare("podcasts") == .orderedSame })
            || genreTokens.contains(where: {
                $0.caseInsensitiveCompare("podcast") == .orderedSame
                    || $0.caseInsensitiveCompare("podcasts") == .orderedSame
                    || $0.contains("播客")
            })
    }

    public init(id: String = "", title: String = "", artist: String = "", album: String = "", albumId: String? = nil, durationMs: Int64 = 0, imageUrl: String? = nil, streamUrl: String = "", authHeader: String? = nil, container: String? = nil, hasLyrics: Bool = false, itemType: String = "Audio", isFavorite: Bool = false, playCount: Int = 0, playbackPositionMs: Int64 = 0, overview: String = "", playlistItemId: String? = nil, indexNumber: Int? = nil, parentIndexNumber: Int? = nil, genres: [String] = [], tags: [String] = [], communityRating: Double? = nil) {
        self.id = id
        self.title = title
        self.artist = artist
        self.album = album
        self.albumId = albumId
        self.durationMs = durationMs
        self.imageUrl = imageUrl
        self.streamUrl = streamUrl
        self.authHeader = authHeader
        self.container = container
        self.hasLyrics = hasLyrics
        self.itemType = itemType
        self.isFavorite = isFavorite
        self.playCount = playCount
        self.playbackPositionMs = playbackPositionMs
        self.overview = overview
        self.playlistItemId = playlistItemId
        self.indexNumber = indexNumber
        self.parentIndexNumber = parentIndexNumber
        self.genres = genres
        self.tags = tags
        self.communityRating = communityRating.flatMap { $0.isFinite && $0 > 0 ? $0 : nil }
    }
    enum CodingKeys: String, CodingKey { case id, title, artist, album, albumId, durationMs, imageUrl, streamUrl, authHeader, container, hasLyrics, itemType, isFavorite, playCount, playbackPositionMs, overview, playlistItemId, indexNumber, parentIndexNumber, genres, tags, communityRating }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        artist = try c.decodeIfPresent(String.self, forKey: .artist) ?? ""
        album = try c.decodeIfPresent(String.self, forKey: .album) ?? ""
        albumId = try c.decodeIfPresent(String.self, forKey: .albumId)
        durationMs = try c.decodeIfPresent(Int64.self, forKey: .durationMs) ?? 0
        imageUrl = try c.decodeIfPresent(String.self, forKey: .imageUrl)
        streamUrl = try c.decodeIfPresent(String.self, forKey: .streamUrl) ?? ""
        authHeader = try c.decodeIfPresent(String.self, forKey: .authHeader)
        container = try c.decodeIfPresent(String.self, forKey: .container)
        hasLyrics = try c.decodeIfPresent(Bool.self, forKey: .hasLyrics) ?? false
        itemType = try c.decodeIfPresent(String.self, forKey: .itemType) ?? "Audio"
        isFavorite = try c.decodeIfPresent(Bool.self, forKey: .isFavorite) ?? false
        playCount = try c.decodeIfPresent(Int.self, forKey: .playCount) ?? 0
        playbackPositionMs = try c.decodeIfPresent(Int64.self, forKey: .playbackPositionMs) ?? 0
        overview = try c.decodeIfPresent(String.self, forKey: .overview) ?? ""
        playlistItemId = try c.decodeIfPresent(String.self, forKey: .playlistItemId)
        indexNumber = try c.decodeIfPresent(Int.self, forKey: .indexNumber)
        parentIndexNumber = try c.decodeIfPresent(Int.self, forKey: .parentIndexNumber)
        genres = try c.decodeIfPresent([String].self, forKey: .genres) ?? []
        tags = try c.decodeIfPresent([String].self, forKey: .tags) ?? []
        let rawRating = try c.decodeIfPresent(Double.self, forKey: .communityRating)
        communityRating = rawRating.flatMap { $0.isFinite && $0 > 0 ? $0 : nil }
    }
}

public enum MediaListSortOption: String, Codable, Equatable, Sendable, CaseIterable, Identifiable {
    case RATING
    case NAME
    case RECENT
    case DEFAULT_ORDER

    public var id: String { rawValue }

    public var label: String {
        switch self {
        case .RATING: return "按评分排序"
        case .NAME: return "按名称排序"
        case .RECENT: return "最新添加"
        case .DEFAULT_ORDER: return "默认顺序"
        }
    }

    public var shortLabel: String {
        switch self {
        case .RATING: return "评分"
        case .NAME: return "名称"
        case .RECENT: return "最新"
        case .DEFAULT_ORDER: return "默认"
        }
    }

    public var jellyfinSortBy: String {
        switch self {
        case .RATING: return "CommunityRating,SortName"
        case .NAME: return "SortName"
        case .RECENT: return "DateCreated,SortName"
        case .DEFAULT_ORDER: return "ParentIndexNumber,IndexNumber,SortName"
        }
    }

    public var jellyfinSortOrder: String {
        switch self {
        case .RATING, .RECENT: return "Descending"
        case .NAME, .DEFAULT_ORDER: return "Ascending"
        }
    }

    public func menuLabel(defaultOrderLabel: String = "默认顺序") -> String {
        switch self {
        case .RATING: return "按评分排序 (高→低)"
        case .NAME: return "按名称排序 (A→Z)"
        case .RECENT: return "最新添加"
        case .DEFAULT_ORDER: return defaultOrderLabel
        }
    }

    public func chipLabel(defaultOrderShortLabel: String = "默认") -> String {
        switch self {
        case .RATING: return "按评分"
        case .NAME: return "按名称"
        case .RECENT: return "按最新"
        case .DEFAULT_ORDER: return defaultOrderShortLabel
        }
    }
}

public enum MediaListSorter {
    private static let zhLocale = Locale(identifier: "zh_CN")
    private static let posixLocale = Locale(identifier: "en_US_POSIX")

    private static func compareText(_ lhs: String, _ rhs: String) -> ComparisonResult {
        lhs.compare(rhs, options: [.caseInsensitive, .diacriticInsensitive], locale: zhLocale)
    }

    public static func formatRatingBadge(_ rating: Double?) -> String? {
        guard let rating, rating.isFinite, rating > 0.0 else { return nil }
        let rounded = (rating * 10.0).rounded() / 10.0
        return String(format: "%.1f", locale: posixLocale, rounded)
    }

    public static func sortTracks(
        _ tracks: [JellyfinTrack],
        option: MediaListSortOption,
        preferTrackIndexFallback: Bool = false
    ) -> [JellyfinTrack] {
        guard tracks.count > 1 else { return tracks }
        switch option {
        case .RATING:
            return tracks.sorted { a, b in
                let ra = a.communityRating.flatMap { $0.isFinite && $0 > 0.0 ? $0 : nil } ?? -1.0
                let rb = b.communityRating.flatMap { $0.isFinite && $0 > 0.0 ? $0 : nil } ?? -1.0
                if ra != rb { return ra > rb }
                if preferTrackIndexFallback {
                    let da = a.parentIndexNumber ?? Int.max
                    let db = b.parentIndexNumber ?? Int.max
                    if da != db { return da < db }
                    let ia = a.indexNumber ?? Int.max
                    let ib = b.indexNumber ?? Int.max
                    if ia != ib { return ia < ib }
                }
                if a.playCount != b.playCount { return a.playCount > b.playCount }
                return compareText(a.title, b.title) == .orderedAscending
            }
        case .NAME:
            return tracks.sorted { a, b in
                let titleCmp = compareText(a.title, b.title)
                if titleCmp != .orderedSame { return titleCmp == .orderedAscending }
                return compareText(a.artist, b.artist) == .orderedAscending
            }
        case .DEFAULT_ORDER:
            guard preferTrackIndexFallback else { return tracks }
            return tracks.sorted { a, b in
                let da = a.parentIndexNumber ?? Int.max
                let db = b.parentIndexNumber ?? Int.max
                if da != db { return da < db }
                let ia = a.indexNumber ?? Int.max
                let ib = b.indexNumber ?? Int.max
                if ia != ib { return ia < ib }
                return compareText(a.title, b.title) == .orderedAscending
            }
        case .RECENT:
            return tracks
        }
    }

    public static func sortAlbums(
        _ albums: [JellyfinAlbum],
        option: MediaListSortOption
    ) -> [JellyfinAlbum] {
        guard albums.count > 1 else { return albums }
        switch option {
        case .RATING:
            return albums.sorted { a, b in
                let ra = a.communityRating.flatMap { $0.isFinite && $0 > 0.0 ? $0 : nil } ?? -1.0
                let rb = b.communityRating.flatMap { $0.isFinite && $0 > 0.0 ? $0 : nil } ?? -1.0
                if ra != rb { return ra > rb }
                let ya = a.year ?? 0
                let yb = b.year ?? 0
                if ya != yb { return ya > yb }
                return compareText(a.name, b.name) == .orderedAscending
            }
        case .NAME:
            return albums.sorted { a, b in
                let nameCmp = compareText(a.name, b.name)
                if nameCmp != .orderedSame { return nameCmp == .orderedAscending }
                return (a.year ?? 0) > (b.year ?? 0)
            }
        case .RECENT:
            return albums.sorted { a, b in
                let ya = a.year ?? 0
                let yb = b.year ?? 0
                if ya != yb { return ya > yb }
                return compareText(a.name, b.name) == .orderedAscending
            }
        case .DEFAULT_ORDER:
            return albums
        }
    }

    public static func sortArtists(
        _ artists: [JellyfinArtist],
        option: MediaListSortOption
    ) -> [JellyfinArtist] {
        guard artists.count > 1 else { return artists }
        switch option {
        case .RATING:
            return artists.sorted { a, b in
                let ra = a.communityRating.flatMap { $0.isFinite && $0 > 0.0 ? $0 : nil } ?? -1.0
                let rb = b.communityRating.flatMap { $0.isFinite && $0 > 0.0 ? $0 : nil } ?? -1.0
                if ra != rb { return ra > rb }
                if a.songCount != b.songCount { return a.songCount > b.songCount }
                return compareText(a.name, b.name) == .orderedAscending
            }
        case .NAME:
            return artists.sorted { a, b in
                compareText(a.name, b.name) == .orderedAscending
            }
        case .RECENT, .DEFAULT_ORDER:
            return artists
        }
    }
}

public struct LibraryIndexStatus: Codable, Equatable, Sendable {
    public var isIndexing: Bool
    public var indexedCount: Int
    public var scannedDirs: Int
    public var lastIndexedAt: Int64
    public var message: String?
    public init(isIndexing: Bool = false, indexedCount: Int = 0, scannedDirs: Int = 0, lastIndexedAt: Int64 = 0, message: String? = nil) {
        self.isIndexing = isIndexing
        self.indexedCount = indexedCount
        self.scannedDirs = scannedDirs
        self.lastIndexedAt = lastIndexedAt
        self.message = message
    }
    enum CodingKeys: String, CodingKey { case isIndexing, indexedCount, scannedDirs, lastIndexedAt, message }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        isIndexing = try c.decodeIfPresent(Bool.self, forKey: .isIndexing) ?? false
        indexedCount = try c.decodeIfPresent(Int.self, forKey: .indexedCount) ?? 0
        scannedDirs = try c.decodeIfPresent(Int.self, forKey: .scannedDirs) ?? 0
        lastIndexedAt = try c.decodeIfPresent(Int64.self, forKey: .lastIndexedAt) ?? 0
        message = try c.decodeIfPresent(String.self, forKey: .message)
    }
}

public struct AiConfig: Codable, Equatable, Sendable {
    public var `protocol`: AiProtocol
    public var baseUrl: String
    public var apiKey: String
    public var model: String
    public var systemPrompt: String
    public var ttsEnabled: Bool
    public var continuousBargeIn: Bool
    public var wakeWord: String
    public var wakeWordGuardEnabled: Bool
    public var localFastPathEnabled: Bool
    public init(`protocol`: AiProtocol = AiProtocol.OPENAI_COMPATIBLE, baseUrl: String = "https://api.openai.com/v1", apiKey: String = "", model: String = "gpt-4o-mini", systemPrompt: String = "你是 NeonAuraPlay 的智能影音管家，支持音乐模式与视频模式（视频内可一键切换观影/K歌子模式）。请用简洁热情的中文回复，并积极调用提供的媒体工具或 UI 操控指令，帮用户完成音乐播放、三源视频搜片与续播、K歌点歌排麦、倍速音轨字幕调节、自定义外观样式包设计/优化/导入及界面操作。", ttsEnabled: Bool = true, continuousBargeIn: Bool = false, wakeWord: String = "星幕", wakeWordGuardEnabled: Bool = true, localFastPathEnabled: Bool = true) {
        self.`protocol` = `protocol`
        self.baseUrl = baseUrl
        self.apiKey = apiKey
        self.model = model
        self.systemPrompt = systemPrompt
        self.ttsEnabled = ttsEnabled
        self.continuousBargeIn = continuousBargeIn
        self.wakeWord = wakeWord
        self.wakeWordGuardEnabled = wakeWordGuardEnabled
        self.localFastPathEnabled = localFastPathEnabled
    }
    enum CodingKeys: String, CodingKey { case `protocol`, baseUrl, apiKey, model, systemPrompt, ttsEnabled, continuousBargeIn, wakeWord, wakeWordGuardEnabled, localFastPathEnabled }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        `protocol` = try c.decodeIfPresent(AiProtocol.self, forKey: .`protocol`) ?? AiProtocol.OPENAI_COMPATIBLE
        baseUrl = try c.decodeIfPresent(String.self, forKey: .baseUrl) ?? "https://api.openai.com/v1"
        apiKey = try c.decodeIfPresent(String.self, forKey: .apiKey) ?? ""
        model = try c.decodeIfPresent(String.self, forKey: .model) ?? "gpt-4o-mini"
        systemPrompt = try c.decodeIfPresent(String.self, forKey: .systemPrompt) ?? "你是 NeonAuraPlay 的智能影音管家，支持音乐模式与视频模式（视频内可一键切换观影/K歌子模式）。请用简洁热情的中文回复，并积极调用提供的媒体工具或 UI 操控指令，帮用户完成音乐播放、三源视频搜片与续播、K歌点歌排麦、倍速音轨字幕调节、自定义外观样式包设计/优化/导入及界面操作。"
        ttsEnabled = try c.decodeIfPresent(Bool.self, forKey: .ttsEnabled) ?? true
        continuousBargeIn = try c.decodeIfPresent(Bool.self, forKey: .continuousBargeIn) ?? false
        wakeWord = try c.decodeIfPresent(String.self, forKey: .wakeWord) ?? "星幕"
        wakeWordGuardEnabled = try c.decodeIfPresent(Bool.self, forKey: .wakeWordGuardEnabled) ?? true
        localFastPathEnabled = try c.decodeIfPresent(Bool.self, forKey: .localFastPathEnabled) ?? true
    }
}

public struct AppSettings: Codable, Equatable, Sendable {
    public static let defaultGitHubReleaseRepo = "skymilong/NeonAuraPlay"
    public static let defaultAppVersion = "1.0.21"
    public var appMode: AppMode
    public var videoSubMode: VideoSubMode
    public var videoDefaultSpeed: Double
    public var videoAutoResume: Bool
    public var jellyfinConfig: JellyfinConfig
    public var chartBridgeConfig: ChartBridgeConfig
    public var aiConfig: AiConfig
    public var defaultUsername: String
    public var fairRoundRobinEnabled: Bool
    public var lanServerPort: Int
    public var lanRoomPasscode: String
    public var lanAutoStart: Bool
    public var subtitleFontSizeSp: Double
    public var hdForceMode: Bool
    public var uiScale: Double
    public var themeAppearanceMode: ThemeAppearanceMode
    public var activeStylePackId: String
    public var customStylePacksJson: String
    public var styleVisualTuningJson: String
    public var musicPlaybackSchedule: MusicPlaybackSchedule
    public var githubReleaseRepo: String
    public var sidebarDisplayMode: SidebarDisplayMode
    public var videoGridLayout: Bool
    public var searchHistoryJson: String
    public var dynamicIslandEnabled: Bool
    public var statusBarLyricEnabled: Bool
    public var lastSeenWhatsNewVersion: String
    public var dismissedUpdateTag: String
    public var chartImportTasksJson: String
    public var audioCacheMaxMb: Int
    public init(appMode: AppMode = AppMode.VIDEO, videoSubMode: VideoSubMode = VideoSubMode.CINEMA, videoDefaultSpeed: Double = 1.0, videoAutoResume: Bool = true, jellyfinConfig: JellyfinConfig = JellyfinConfig(), chartBridgeConfig: ChartBridgeConfig = ChartBridgeConfig(), aiConfig: AiConfig = AiConfig(), defaultUsername: String = "房主", fairRoundRobinEnabled: Bool = true, lanServerPort: Int = 8899, lanRoomPasscode: String = "", lanAutoStart: Bool = true, subtitleFontSizeSp: Double = 24, hdForceMode: Bool = false, uiScale: Double = 0.92, themeAppearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.DARK, activeStylePackId: String = "studio_default", customStylePacksJson: String = "", styleVisualTuningJson: String = "", musicPlaybackSchedule: MusicPlaybackSchedule = MusicPlaybackSchedule(), githubReleaseRepo: String = AppSettings.defaultGitHubReleaseRepo, sidebarDisplayMode: SidebarDisplayMode = .EXPANDED, videoGridLayout: Bool = true, searchHistoryJson: String = "[]", dynamicIslandEnabled: Bool = true, statusBarLyricEnabled: Bool = true, lastSeenWhatsNewVersion: String = "", dismissedUpdateTag: String = "", chartImportTasksJson: String = "[]", audioCacheMaxMb: Int = 2048) {
        self.appMode = appMode
        self.videoSubMode = videoSubMode
        self.videoDefaultSpeed = videoDefaultSpeed
        self.videoAutoResume = videoAutoResume
        self.jellyfinConfig = jellyfinConfig
        self.chartBridgeConfig = chartBridgeConfig
        self.aiConfig = aiConfig
        self.defaultUsername = defaultUsername
        self.fairRoundRobinEnabled = fairRoundRobinEnabled
        self.lanServerPort = lanServerPort
        self.lanRoomPasscode = lanRoomPasscode
        self.lanAutoStart = lanAutoStart
        self.subtitleFontSizeSp = subtitleFontSizeSp
        self.hdForceMode = hdForceMode
        self.uiScale = uiScale
        self.themeAppearanceMode = themeAppearanceMode
        self.activeStylePackId = activeStylePackId
        self.customStylePacksJson = customStylePacksJson
        self.styleVisualTuningJson = styleVisualTuningJson
        self.musicPlaybackSchedule = musicPlaybackSchedule
        let cleanRepo = githubReleaseRepo.trimmingCharacters(in: .whitespacesAndNewlines)
        self.githubReleaseRepo = cleanRepo.isEmpty ? AppSettings.defaultGitHubReleaseRepo : cleanRepo
        self.sidebarDisplayMode = sidebarDisplayMode
        self.videoGridLayout = videoGridLayout
        self.searchHistoryJson = searchHistoryJson
        self.dynamicIslandEnabled = dynamicIslandEnabled
        self.statusBarLyricEnabled = statusBarLyricEnabled
        self.lastSeenWhatsNewVersion = lastSeenWhatsNewVersion
        self.dismissedUpdateTag = dismissedUpdateTag
        self.chartImportTasksJson = chartImportTasksJson
        self.audioCacheMaxMb = min(16384, max(256, audioCacheMaxMb))
    }
    enum CodingKeys: String, CodingKey { case appMode, videoSubMode, videoDefaultSpeed, videoAutoResume, jellyfinConfig, chartBridgeConfig, aiConfig, defaultUsername, fairRoundRobinEnabled, lanServerPort, lanRoomPasscode, lanAutoStart, subtitleFontSizeSp, hdForceMode, uiScale, themeAppearanceMode, activeStylePackId, customStylePacksJson, styleVisualTuningJson, musicPlaybackSchedule, githubReleaseRepo, sidebarDisplayMode, videoGridLayout, searchHistoryJson, dynamicIslandEnabled, statusBarLyricEnabled, lastSeenWhatsNewVersion, dismissedUpdateTag, chartImportTasksJson, audioCacheMaxMb }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        appMode = try c.decodeIfPresent(AppMode.self, forKey: .appMode) ?? AppMode.VIDEO
        videoSubMode = try c.decodeIfPresent(VideoSubMode.self, forKey: .videoSubMode) ?? VideoSubMode.CINEMA
        videoDefaultSpeed = try c.decodeIfPresent(Double.self, forKey: .videoDefaultSpeed) ?? 1.0
        videoAutoResume = try c.decodeIfPresent(Bool.self, forKey: .videoAutoResume) ?? true
        jellyfinConfig = try c.decodeIfPresent(JellyfinConfig.self, forKey: .jellyfinConfig) ?? JellyfinConfig()
        chartBridgeConfig = try c.decodeIfPresent(ChartBridgeConfig.self, forKey: .chartBridgeConfig) ?? ChartBridgeConfig()
        aiConfig = try c.decodeIfPresent(AiConfig.self, forKey: .aiConfig) ?? AiConfig()
        defaultUsername = try c.decodeIfPresent(String.self, forKey: .defaultUsername) ?? "房主"
        fairRoundRobinEnabled = try c.decodeIfPresent(Bool.self, forKey: .fairRoundRobinEnabled) ?? true
        lanServerPort = try c.decodeIfPresent(Int.self, forKey: .lanServerPort) ?? 8899
        lanRoomPasscode = try c.decodeIfPresent(String.self, forKey: .lanRoomPasscode) ?? ""
        lanAutoStart = try c.decodeIfPresent(Bool.self, forKey: .lanAutoStart) ?? true
        subtitleFontSizeSp = try c.decodeIfPresent(Double.self, forKey: .subtitleFontSizeSp) ?? 24
        hdForceMode = try c.decodeIfPresent(Bool.self, forKey: .hdForceMode) ?? false
        uiScale = try c.decodeIfPresent(Double.self, forKey: .uiScale) ?? 0.92
        themeAppearanceMode = try c.decodeIfPresent(ThemeAppearanceMode.self, forKey: .themeAppearanceMode) ?? ThemeAppearanceMode.DARK
        activeStylePackId = try c.decodeIfPresent(String.self, forKey: .activeStylePackId) ?? "studio_default"
        customStylePacksJson = try c.decodeIfPresent(String.self, forKey: .customStylePacksJson) ?? ""
        styleVisualTuningJson = try c.decodeIfPresent(String.self, forKey: .styleVisualTuningJson) ?? ""
        musicPlaybackSchedule = try c.decodeIfPresent(MusicPlaybackSchedule.self, forKey: .musicPlaybackSchedule) ?? MusicPlaybackSchedule()
        let rawRepo = (try c.decodeIfPresent(String.self, forKey: .githubReleaseRepo) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        githubReleaseRepo = rawRepo.isEmpty ? AppSettings.defaultGitHubReleaseRepo : rawRepo
        sidebarDisplayMode = try c.decodeIfPresent(SidebarDisplayMode.self, forKey: .sidebarDisplayMode) ?? .EXPANDED
        videoGridLayout = try c.decodeIfPresent(Bool.self, forKey: .videoGridLayout) ?? true
        searchHistoryJson = try c.decodeIfPresent(String.self, forKey: .searchHistoryJson) ?? "[]"
        dynamicIslandEnabled = try c.decodeIfPresent(Bool.self, forKey: .dynamicIslandEnabled) ?? true
        statusBarLyricEnabled = try c.decodeIfPresent(Bool.self, forKey: .statusBarLyricEnabled) ?? true
        lastSeenWhatsNewVersion = try c.decodeIfPresent(String.self, forKey: .lastSeenWhatsNewVersion) ?? ""
        dismissedUpdateTag = try c.decodeIfPresent(String.self, forKey: .dismissedUpdateTag) ?? ""
        chartImportTasksJson = try c.decodeIfPresent(String.self, forKey: .chartImportTasksJson) ?? "[]"
        let decodedCacheMb = try c.decodeIfPresent(Int.self, forKey: .audioCacheMaxMb) ?? 2048
        audioCacheMaxMb = min(16384, max(256, decodedCacheMb))
    }
}

// MARK: - Optional music-bridge Chart Integration Models (v1.0.9 / v1.0.10)

public struct ChartBridgeConfig: Codable, Equatable, Sendable {
    public var baseUrl: String
    public var token: String
    public var serviceName: String

    public var isConfigured: Bool { !baseUrl.trimmed.isEmpty }

    public init(baseUrl: String = "", token: String = "", serviceName: String = "热门榜单服务") {
        self.baseUrl = baseUrl
        self.token = token
        self.serviceName = serviceName
    }

    enum CodingKeys: String, CodingKey { case baseUrl, token, serviceName }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        baseUrl = try c.decodeIfPresent(String.self, forKey: .baseUrl) ?? ""
        token = try c.decodeIfPresent(String.self, forKey: .token) ?? ""
        let rawName = (try c.decodeIfPresent(String.self, forKey: .serviceName) ?? "").trimmed
        serviceName = rawName.isEmpty ? "热门榜单服务" : rawName
    }
}

public struct ChartPreviewTrack: Codable, Equatable, Sendable, Identifiable {
    public var id: String { "\(rank)_\(title)_\(artist)" }
    public var rank: Int
    public var title: String
    public var artist: String

    public init(rank: Int, title: String, artist: String) {
        self.rank = rank
        self.title = title
        self.artist = artist
    }
}

public struct MusicChartSummary: Codable, Equatable, Sendable, Identifiable {
    public var id: String
    public var name: String
    public var source: String
    public var coverUrl: String?
    public var updatedAt: String
    public var trackCount: Int
    public var matchedCount: Int
    public var previewTracks: [ChartPreviewTrack]

    public var matchRatioText: String {
        trackCount > 0 ? "已收录 \(matchedCount) / \(trackCount) 首" : "已收录 \(matchedCount) 首"
    }

    public init(
        id: String,
        name: String,
        source: String = "",
        coverUrl: String? = nil,
        updatedAt: String = "",
        trackCount: Int = 0,
        matchedCount: Int = 0,
        previewTracks: [ChartPreviewTrack] = []
    ) {
        self.id = id
        self.name = name
        self.source = source
        self.coverUrl = coverUrl
        self.updatedAt = updatedAt
        self.trackCount = trackCount
        self.matchedCount = matchedCount
        self.previewTracks = previewTracks
    }
}

public enum ChartImportStatus: String, Codable, Equatable, Sendable, CaseIterable {
    case NONE = "none"
    case PENDING = "pending"
    case DOWNLOADING = "downloading"
    case TAGGING = "tagging"
    case MOVING = "moving"
    case SCANNING = "scanning"
    case DONE = "done"
    case NEEDS_REVIEW = "needs_review"
    case FAILED = "failed"
    case CANCELED = "canceled"

    public var wireValue: String { rawValue }

    public var label: String {
        switch self {
        case .NONE: return "未入库"
        case .PENDING: return "排队中"
        case .DOWNLOADING: return "下载中"
        case .TAGGING: return "打标中"
        case .MOVING: return "归档中"
        case .SCANNING: return "扫描入库"
        case .DONE: return "已入库"
        case .NEEDS_REVIEW: return "待审核"
        case .FAILED: return "补全失败"
        case .CANCELED: return "已取消"
        }
    }

    public var stageIndex: Int {
        switch self {
        case .PENDING: return 0
        case .DOWNLOADING: return 1
        case .TAGGING: return 2
        case .MOVING: return 3
        case .SCANNING: return 4
        case .DONE: return 5
        case .NONE, .NEEDS_REVIEW, .FAILED, .CANCELED: return -1
        }
    }

    public var isInFlight: Bool {
        switch self {
        case .PENDING, .DOWNLOADING, .TAGGING, .MOVING, .SCANNING:
            return true
        case .NONE, .DONE, .NEEDS_REVIEW, .FAILED, .CANCELED:
            return false
        }
    }

    public var isRetryable: Bool {
        self == .FAILED || self == .CANCELED
    }

    public static func fromWire(_ raw: String?) -> ChartImportStatus {
        let clean = raw?.trimmed.lowercased() ?? ""
        switch clean {
        case "pending", "queued", "waiting": return .PENDING
        case "downloading", "running", "processing", "importing": return .DOWNLOADING
        case "tagging", "metadata", "tag": return .TAGGING
        case "moving", "archiving", "archive", "organizing": return .MOVING
        case "scanning", "indexing", "jellyfin_scan": return .SCANNING
        case "done", "already_in_library", "completed", "success", "matched", "imported": return .DONE
        case "needs_review", "review", "manual_review", "ambiguous": return .NEEDS_REVIEW
        case "canceled", "cancelled": return .CANCELED
        case "failed", "error": return .FAILED
        default: return .NONE
        }
    }
}

public enum ChartImportReviewType: String, Codable, Equatable, Sendable {
    case NONE = ""
    case METADATA = "metadata"
    case DUPLICATE_CONFLICT = "duplicate_conflict"

    public var wireValue: String { rawValue }

    public var label: String {
        switch self {
        case .NONE: return ""
        case .METADATA: return "元数据待确认"
        case .DUPLICATE_CONFLICT: return "曲库重名冲突"
        }
    }

    public static func fromWire(_ raw: String?) -> ChartImportReviewType {
        switch raw?.trimmed.lowercased() ?? "" {
        case "metadata", "meta", "tag_review": return .METADATA
        case "duplicate_conflict", "duplicate", "conflict": return .DUPLICATE_CONFLICT
        default: return .NONE
        }
    }
}

public struct ChartImportMetadata: Codable, Equatable, Sendable {
    public var title: String
    public var artist: String
    public var album: String

    public var hasAnyField: Bool {
        !title.trimmed.isEmpty || !artist.trimmed.isEmpty || !album.trimmed.isEmpty
    }

    public init(title: String = "", artist: String = "", album: String = "") {
        self.title = title
        self.artist = artist
        self.album = album
    }
}

public struct ChartImportSuggestion: Codable, Equatable, Sendable {
    public var title: String
    public var artist: String
    public var album: String
    public var confidence: Double?
    public var reason: String

    public var hasAnyField: Bool {
        !title.trimmed.isEmpty || !artist.trimmed.isEmpty || !album.trimmed.isEmpty || !reason.trimmed.isEmpty
    }

    public init(title: String = "", artist: String = "", album: String = "", confidence: Double? = nil, reason: String = "") {
        self.title = title
        self.artist = artist
        self.album = album
        self.confidence = confidence
        self.reason = reason
    }
}

public struct ExternalSourceOption: Codable, Equatable, Sendable, Identifiable {
    public var id: String { key }
    public var key: String
    public var label: String
    public var count: Int?

    public init(key: String, label: String, count: Int? = nil) {
        self.key = key
        self.label = label
        self.count = count
    }
}

public struct ExternalSearchResponse: Codable, Equatable, Sendable {
    public var tracks: [MusicChartTrack]
    public var availableSources: [ExternalSourceOption]

    public init(tracks: [MusicChartTrack] = [], availableSources: [ExternalSourceOption] = []) {
        self.tracks = tracks
        self.availableSources = availableSources
    }
}

public struct MusicChartTrack: Codable, Equatable, Sendable, Identifiable {
    public var id: String { uniqueKey }
    public var rank: Int
    public var title: String
    public var artist: String
    public var album: String
    public var durationMs: Int64
    public var coverUrl: String?
    public var jellyfinItemId: String?
    public var streamUrl: String?
    public var importStatus: ChartImportStatus
    public var sourceRef: String?
    public var source: String
    public var sourceGroup: String
    public var quality: String
    public var importProgress: Int?
    public var importTaskId: String?
    public var importMessage: String?

    public var isMatchedInLibrary: Bool {
        !(jellyfinItemId?.trimmed.isEmpty ?? true) || importStatus == .DONE
    }

    public var canPreviewStream: Bool {
        !(streamUrl?.trimmed.isEmpty ?? true)
    }

    public var resolvedSourceGroup: String {
        let explicit = sourceGroup.trimmed.lowercased()
        if !explicit.isEmpty && explicit != "null" { return explicit }
        let ref = sourceRef?.trimmed.lowercased() ?? ""
        if ref.hasPrefix("sub:") { return "subsonic" }
        if ref.hasPrefix("hicn:") { return "hicn" }
        let src = source.trimmed.lowercased()
        if src.contains("subsonic") { return "subsonic" }
        if src.contains("hicn") { return "hicn" }
        if src.contains("网盘") || src == "cloud" || src.contains("baidu") { return "cloud" }
        if src.contains("b站") || src.contains("bilibili") || src == "bili" { return "bilibili" }
        if src.contains("youtube") || src == "yt" { return "youtube" }
        if !src.isEmpty { return "musicapi" }
        return ""
    }

    public var isSubsonicSource: Bool {
        resolvedSourceGroup == "subsonic"
    }

    public var displayQualityTag: String? {
        let clean = quality.trimmed
        guard !clean.isEmpty, clean.caseInsensitiveCompare("null") != .orderedSame else { return nil }
        return clean
    }

    public var uniqueKey: String {
        "\(rank)_\(title.trimmed)_\(artist.trimmed)"
    }

    public init(
        rank: Int,
        title: String,
        artist: String,
        album: String = "",
        durationMs: Int64 = 0,
        coverUrl: String? = nil,
        jellyfinItemId: String? = nil,
        streamUrl: String? = nil,
        importStatus: ChartImportStatus = .NONE,
        sourceRef: String? = nil,
        source: String = "",
        sourceGroup: String = "",
        quality: String = "",
        importProgress: Int? = nil,
        importTaskId: String? = nil,
        importMessage: String? = nil
    ) {
        self.rank = rank
        self.title = title
        self.artist = artist
        self.album = album
        self.durationMs = durationMs
        self.coverUrl = coverUrl
        self.jellyfinItemId = jellyfinItemId
        self.streamUrl = streamUrl
        self.importStatus = importStatus
        self.sourceRef = sourceRef
        self.source = source
        self.sourceGroup = sourceGroup
        self.quality = quality
        self.importProgress = importProgress
        self.importTaskId = importTaskId
        self.importMessage = importMessage
    }

    enum CodingKeys: String, CodingKey {
        case rank, title, artist, album, durationMs, coverUrl, jellyfinItemId, streamUrl, importStatus, sourceRef, source, sourceGroup, quality, importProgress, importTaskId, importMessage
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        rank = try c.decodeIfPresent(Int.self, forKey: .rank) ?? 1
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        artist = try c.decodeIfPresent(String.self, forKey: .artist) ?? "未知歌手"
        album = try c.decodeIfPresent(String.self, forKey: .album) ?? ""
        durationMs = try c.decodeIfPresent(Int64.self, forKey: .durationMs) ?? 0
        coverUrl = try c.decodeIfPresent(String.self, forKey: .coverUrl)
        jellyfinItemId = try c.decodeIfPresent(String.self, forKey: .jellyfinItemId)
        streamUrl = try c.decodeIfPresent(String.self, forKey: .streamUrl)
        importStatus = try c.decodeIfPresent(ChartImportStatus.self, forKey: .importStatus) ?? .NONE
        sourceRef = try c.decodeIfPresent(String.self, forKey: .sourceRef)
        source = try c.decodeIfPresent(String.self, forKey: .source) ?? ""
        sourceGroup = try c.decodeIfPresent(String.self, forKey: .sourceGroup) ?? ""
        quality = try c.decodeIfPresent(String.self, forKey: .quality) ?? ""
        importProgress = try c.decodeIfPresent(Int.self, forKey: .importProgress)
        importTaskId = try c.decodeIfPresent(String.self, forKey: .importTaskId)
        importMessage = try c.decodeIfPresent(String.self, forKey: .importMessage)
    }
}

public struct MusicChartDetail: Codable, Equatable, Sendable, Identifiable {
    public var id: String
    public var name: String
    public var source: String
    public var coverUrl: String?
    public var updatedAt: String
    public var trackCount: Int
    public var matchedCount: Int
    public var tracks: [MusicChartTrack]

    public var effectiveTrackCount: Int {
        trackCount > 0 ? trackCount : tracks.count
    }

    public var effectiveMatchedCount: Int {
        if !tracks.isEmpty {
            return tracks.filter { !($0.jellyfinItemId?.trimmed.isEmpty ?? true) }.count
        }
        return matchedCount
    }

    public init(
        id: String,
        name: String,
        source: String = "",
        coverUrl: String? = nil,
        updatedAt: String = "",
        trackCount: Int = 0,
        matchedCount: Int = 0,
        tracks: [MusicChartTrack] = []
    ) {
        self.id = id
        self.name = name
        self.source = source
        self.coverUrl = coverUrl
        self.updatedAt = updatedAt
        self.trackCount = trackCount
        self.matchedCount = matchedCount
        self.tracks = tracks
    }
}

public struct ChartImportTaskResult: Equatable, Sendable {
    public var taskId: String
    public var status: ChartImportStatus
    public var message: String
    public var errorMessage: String
    public var jellyfinItemId: String?
    public var alreadyInLibrary: Bool

    public init(
        taskId: String,
        status: ChartImportStatus,
        message: String = "",
        errorMessage: String = "",
        jellyfinItemId: String? = nil,
        alreadyInLibrary: Bool = false
    ) {
        self.taskId = taskId
        self.status = status
        self.message = message
        self.errorMessage = errorMessage
        self.jellyfinItemId = jellyfinItemId
        self.alreadyInLibrary = alreadyInLibrary
    }
}

public struct ChartImportPollResult: Equatable, Sendable {
    public var taskId: String
    public var status: ChartImportStatus
    public var progress: Int?
    public var jellyfinItemId: String?
    public var message: String?
    public var errorMessage: String?
    public var reviewType: ChartImportReviewType
    public var existingLibraryPath: String?
    public var meta: ChartImportMetadata?
    public var suggestion: ChartImportSuggestion?

    public init(
        taskId: String,
        status: ChartImportStatus,
        progress: Int? = nil,
        jellyfinItemId: String? = nil,
        message: String? = nil,
        errorMessage: String? = nil,
        reviewType: ChartImportReviewType = .NONE,
        existingLibraryPath: String? = nil,
        meta: ChartImportMetadata? = nil,
        suggestion: ChartImportSuggestion? = nil
    ) {
        self.taskId = taskId
        self.status = status
        self.progress = progress
        self.jellyfinItemId = jellyfinItemId
        self.message = message
        self.errorMessage = errorMessage
        self.reviewType = reviewType
        self.existingLibraryPath = existingLibraryPath
        self.meta = meta
        self.suggestion = suggestion
    }
}

public struct ChartImportTaskItem: Codable, Equatable, Sendable, Identifiable {
    public var id: String { taskId }
    public var taskId: String
    public var trackKey: String
    public var title: String
    public var artist: String
    public var album: String
    public var coverUrl: String?
    public var sourceChartId: String
    public var sourceChartName: String
    public var sourceRef: String?
    public var status: ChartImportStatus
    public var progress: Int?
    public var message: String
    public var errorMessage: String
    public var jellyfinItemId: String?
    public var reviewType: ChartImportReviewType
    public var existingLibraryPath: String
    public var reviewMeta: ChartImportMetadata?
    public var reviewSuggestion: ChartImportSuggestion?
    public var isReplaceSource: Bool
    public var replaceTargetTrackId: String?
    public var replaceTargetContainer: String?
    public var createdAtMs: Int64
    public var updatedAtMs: Int64

    public var canPlayLossless: Bool { status == .DONE }

    public var effectiveReviewType: ChartImportReviewType {
        if reviewType != .NONE { return reviewType }
        if !existingLibraryPath.trimmed.isEmpty { return .DUPLICATE_CONFLICT }
        if status == .NEEDS_REVIEW { return .METADATA }
        return .NONE
    }

    public var preferredReviewTitle: String {
        if let t = reviewMeta?.title.trimmed, !t.isEmpty { return t }
        if let t = reviewSuggestion?.title.trimmed, !t.isEmpty { return t }
        return title
    }

    public var preferredReviewArtist: String {
        if let a = reviewMeta?.artist.trimmed, !a.isEmpty { return a }
        if let a = reviewSuggestion?.artist.trimmed, !a.isEmpty { return a }
        return artist == "未知歌手" ? "" : artist
    }

    public var preferredReviewAlbum: String {
        if let a = reviewMeta?.album.trimmed, !a.isEmpty { return a }
        if let a = reviewSuggestion?.album.trimmed, !a.isEmpty { return a }
        return album
    }

    public init(
        taskId: String,
        trackKey: String,
        title: String,
        artist: String,
        album: String = "",
        coverUrl: String? = nil,
        sourceChartId: String = "",
        sourceChartName: String = "",
        sourceRef: String? = nil,
        status: ChartImportStatus = .PENDING,
        progress: Int? = nil,
        message: String = "",
        errorMessage: String = "",
        jellyfinItemId: String? = nil,
        reviewType: ChartImportReviewType = .NONE,
        existingLibraryPath: String = "",
        reviewMeta: ChartImportMetadata? = nil,
        reviewSuggestion: ChartImportSuggestion? = nil,
        isReplaceSource: Bool = false,
        replaceTargetTrackId: String? = nil,
        replaceTargetContainer: String? = nil,
        createdAtMs: Int64 = Date.nowMilliseconds,
        updatedAtMs: Int64 = Date.nowMilliseconds
    ) {
        self.taskId = taskId
        self.trackKey = trackKey
        self.title = title
        self.artist = artist
        self.album = album
        self.coverUrl = coverUrl
        self.sourceChartId = sourceChartId
        self.sourceChartName = sourceChartName
        self.sourceRef = sourceRef
        self.status = status
        self.progress = progress
        self.message = message
        self.errorMessage = errorMessage
        self.jellyfinItemId = jellyfinItemId
        self.reviewType = reviewType
        self.existingLibraryPath = existingLibraryPath
        self.reviewMeta = reviewMeta
        self.reviewSuggestion = reviewSuggestion
        self.isReplaceSource = isReplaceSource
        self.replaceTargetTrackId = replaceTargetTrackId
        self.replaceTargetContainer = replaceTargetContainer
        self.createdAtMs = createdAtMs
        self.updatedAtMs = updatedAtMs
    }

    enum CodingKeys: String, CodingKey {
        case taskId, trackKey, title, artist, album, coverUrl, sourceChartId, sourceChartName, sourceRef, status, progress, message, errorMessage, jellyfinItemId, reviewType, existingLibraryPath, reviewMeta, reviewSuggestion, isReplaceSource, replaceTargetTrackId, replaceTargetContainer, createdAtMs, updatedAtMs
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        taskId = try c.decodeIfPresent(String.self, forKey: .taskId) ?? ""
        trackKey = try c.decodeIfPresent(String.self, forKey: .trackKey) ?? ""
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        artist = try c.decodeIfPresent(String.self, forKey: .artist) ?? "未知歌手"
        album = try c.decodeIfPresent(String.self, forKey: .album) ?? ""
        coverUrl = try c.decodeIfPresent(String.self, forKey: .coverUrl)
        sourceChartId = try c.decodeIfPresent(String.self, forKey: .sourceChartId) ?? ""
        sourceChartName = try c.decodeIfPresent(String.self, forKey: .sourceChartName) ?? ""
        sourceRef = try c.decodeIfPresent(String.self, forKey: .sourceRef)
        status = try c.decodeIfPresent(ChartImportStatus.self, forKey: .status) ?? .PENDING
        progress = try c.decodeIfPresent(Int.self, forKey: .progress)
        message = try c.decodeIfPresent(String.self, forKey: .message) ?? ""
        errorMessage = try c.decodeIfPresent(String.self, forKey: .errorMessage) ?? ""
        jellyfinItemId = try c.decodeIfPresent(String.self, forKey: .jellyfinItemId)
        reviewType = try c.decodeIfPresent(ChartImportReviewType.self, forKey: .reviewType) ?? .NONE
        existingLibraryPath = try c.decodeIfPresent(String.self, forKey: .existingLibraryPath) ?? ""
        reviewMeta = try c.decodeIfPresent(ChartImportMetadata.self, forKey: .reviewMeta)
        reviewSuggestion = try c.decodeIfPresent(ChartImportSuggestion.self, forKey: .reviewSuggestion)
        isReplaceSource = try c.decodeIfPresent(Bool.self, forKey: .isReplaceSource) ?? false
        let rawTargetId = (try c.decodeIfPresent(String.self, forKey: .replaceTargetTrackId) ?? "").trimmed
        replaceTargetTrackId = rawTargetId.isEmpty ? nil : rawTargetId
        let rawContainer = (try c.decodeIfPresent(String.self, forKey: .replaceTargetContainer) ?? "").trimmed
        replaceTargetContainer = rawContainer.isEmpty ? nil : rawContainer
        createdAtMs = try c.decodeIfPresent(Int64.self, forKey: .createdAtMs) ?? Date.nowMilliseconds
        updatedAtMs = try c.decodeIfPresent(Int64.self, forKey: .updatedAtMs) ?? Date.nowMilliseconds
    }
}

public struct TrackSourceReplaceUiState: Equatable, Sendable {
    public var targetTrack: JellyfinTrack? = nil
    public var query: String = ""
    public var candidates: [MusicChartTrack] = []
    public var availableSources: [ExternalSourceOption] = []
    public var selectedSourceGroup: String = "all"
    public var isSearching: Bool = false
    public var searchAttempted: Bool = false
    public var searchError: String? = nil
    public var searchUnsupported: Bool = false
    public var isSubmitting: Bool = false
    public var previewCandidateKey: String? = nil
    public var isPreviewBuffering: Bool = false
    public var isPreviewPlaying: Bool = false
    public var activeTaskId: String? = nil
    public var activeTargetTrackId: String? = nil
    public var activeCandidateTitle: String = ""
    public var activeStatus: ChartImportStatus = .NONE
    public var activeProgress: Int? = nil
    public var activeMessage: String = ""

    public var filteredCandidates: [MusicChartTrack] {
        let key = selectedSourceGroup.trimmed.lowercased()
        if key.isEmpty || key == "all" { return candidates }
        return candidates.filter { $0.resolvedSourceGroup == key }
    }

    public var isActiveTaskRunning: Bool {
        !(activeTaskId?.trimmed.isEmpty ?? true)
            && (activeStatus.isInFlight || activeStatus == .NEEDS_REVIEW)
    }

    public func isReplacingTrack(_ trackId: String?) -> Bool {
        guard let clean = trackId?.trimmed, !clean.isEmpty else { return false }
        return (isSubmitting || isActiveTaskRunning) && activeTargetTrackId?.trimmed == clean
    }

    public init(
        targetTrack: JellyfinTrack? = nil,
        query: String = "",
        candidates: [MusicChartTrack] = [],
        availableSources: [ExternalSourceOption] = [],
        selectedSourceGroup: String = "all",
        isSearching: Bool = false,
        searchAttempted: Bool = false,
        searchError: String? = nil,
        searchUnsupported: Bool = false,
        isSubmitting: Bool = false,
        previewCandidateKey: String? = nil,
        isPreviewBuffering: Bool = false,
        isPreviewPlaying: Bool = false,
        activeTaskId: String? = nil,
        activeTargetTrackId: String? = nil,
        activeCandidateTitle: String = "",
        activeStatus: ChartImportStatus = .NONE,
        activeProgress: Int? = nil,
        activeMessage: String = ""
    ) {
        self.targetTrack = targetTrack
        self.query = query
        self.candidates = candidates
        self.availableSources = availableSources
        self.selectedSourceGroup = selectedSourceGroup
        self.isSearching = isSearching
        self.searchAttempted = searchAttempted
        self.searchError = searchError
        self.searchUnsupported = searchUnsupported
        self.isSubmitting = isSubmitting
        self.previewCandidateKey = previewCandidateKey
        self.isPreviewBuffering = isPreviewBuffering
        self.isPreviewPlaying = isPreviewPlaying
        self.activeTaskId = activeTaskId
        self.activeTargetTrackId = activeTargetTrackId
        self.activeCandidateTitle = activeCandidateTitle
        self.activeStatus = activeStatus
        self.activeProgress = activeProgress
        self.activeMessage = activeMessage
    }
}

public struct ChartHubUiState: Equatable, Sendable {
    public var charts: [MusicChartSummary] = []
    public var isLoadingCharts: Bool = false
    public var chartsError: String? = nil
    public var selectedChart: MusicChartDetail? = nil
    public var isLoadingDetail: Bool = false
    public var detailError: String? = nil
    public var onlyMatchedFilter: Bool = false
    public var isSyncingPlaylist: Bool = false
    public var importTasks: [ChartImportTaskItem] = []
    public var busyTaskIds: Set<String> = []
    public var showImportTasksScreen: Bool = false
    public var isRefreshingImportTasks: Bool = false
    public var isTesting: Bool = false
    public var testState: ServiceTestState = .IDLE
    public var testStatus: String? = nil

    public var activeImportCount: Int {
        importTasks.filter { $0.status.isInFlight }.count
    }

    public init() {}
}

// MARK: - Audiobook Album Subscriptions & Foreground Update Notifications (v1.0.13)

public struct SubscriptionUpdateItem: Codable, Equatable, Sendable, Identifiable {
    public var id: String { itemId }
    public var itemId: String
    public var albumId: String
    public var albumName: String
    public var title: String
    public var artist: String
    public var durationSec: Int
    public var hasLyrics: Bool
    public var primaryImageTag: String?
    public var dateCreated: String
    public var formattedDate: String
    public var isUnread: Bool

    public var durationMs: Int64 {
        Int64(max(0, durationSec)) * 1000
    }

    public init(
        itemId: String,
        albumId: String = "",
        albumName: String = "",
        title: String,
        artist: String = "",
        durationSec: Int = 0,
        hasLyrics: Bool = false,
        primaryImageTag: String? = nil,
        dateCreated: String = "",
        formattedDate: String = "",
        isUnread: Bool = false
    ) {
        self.itemId = itemId
        self.albumId = albumId
        self.albumName = albumName
        self.title = title
        self.artist = artist
        self.durationSec = durationSec
        self.hasLyrics = hasLyrics
        self.primaryImageTag = primaryImageTag
        self.dateCreated = dateCreated
        self.formattedDate = formattedDate
        self.isUnread = isUnread
    }
}

public struct SubscriptionUpdatesResponse: Codable, Equatable, Sendable {
    public var user: String
    public var subscribedCount: Int
    public var unreadCount: Int
    public var ackAt: String
    public var updates: [SubscriptionUpdateItem]

    public init(
        user: String = "",
        subscribedCount: Int = 0,
        unreadCount: Int = 0,
        ackAt: String = "",
        updates: [SubscriptionUpdateItem] = []
    ) {
        self.user = user
        self.subscribedCount = subscribedCount
        self.unreadCount = unreadCount
        self.ackAt = ackAt
        self.updates = updates
    }
}

public struct SubscriptionHubUiState: Equatable, Sendable {
    public var subscribedAlbumIds: Set<String> = []
    public var subscribedCount: Int = 0
    public var unreadCount: Int = 0
    public var ackAt: String = ""
    public var updates: [SubscriptionUpdateItem] = []
    public var isLoading: Bool = false
    public var isSyncingAck: Bool = false
    public var isSheetOpen: Bool = false
    public var togglingAlbumIds: Set<String> = []
    public var error: String? = nil
    public var lastSyncedAtMs: Int64 = 0

    public var unreadCountByAlbumId: [String: Int] {
        var counts: [String: Int] = [:]
        for item in updates where item.isUnread && !item.albumId.trimmed.isEmpty {
            counts[item.albumId, default: 0] += 1
        }
        return counts
    }

    public func isAlbumSubscribed(_ albumId: String) -> Bool {
        let clean = albumId.trimmed
        return !clean.isEmpty && subscribedAlbumIds.contains(clean)
    }

    public init() {}
}

// MARK: - Home Connectivity Status & Offline Music Cache State (v1.0.13)

public enum HomeConnectionStatus: String, Codable, Equatable, Sendable {
    case IDLE
    case SYNCING
    case ONLINE
    case OFFLINE

    public var shortLabel: String {
        switch self {
        case .IDLE: return "等待连接"
        case .SYNCING: return "正在刷新同步..."
        case .ONLINE: return "已连接"
        case .OFFLINE: return "离线缓存模式"
        }
    }
}

public struct MusicCacheUiState: Equatable, Sendable {
    public var audioUsedBytes: Int64 = 0
    public var metadataUsedBytes: Int64 = 0
    public var maxBytes: Int64 = 2048 * 1024 * 1024
    public var fullyCachedTrackIds: Set<String> = []
    public var partialCachedCount: Int = 0
    public var cachedTracks: [JellyfinTrack] = []
    public var perTrackBytes: [String: Int64] = [:]
    public var isRefreshing: Bool = false
    public var isClearing: Bool = false

    public var totalUsedBytes: Int64 { max(0, audioUsedBytes + metadataUsedBytes) }

    public var usageRatio: Double {
        guard maxBytes > 0 else { return 0 }
        return min(1.0, max(0.0, Double(audioUsedBytes) / Double(maxBytes)))
    }

    public var playableCount: Int { fullyCachedTrackIds.count }

    public func isTrackPlayableOffline(_ trackId: String) -> Bool {
        fullyCachedTrackIds.contains(trackId)
    }

    public init() {}
}

public struct JellyfinPage<T: Sendable>: Sendable {
    public var items: [T]
    public var totalCount: Int
    public var startIndex: Int
    public var nextStartIndex: Int { startIndex + items.count }
    public var hasMore: Bool { !items.isEmpty && nextStartIndex < totalCount }
    public init(items: [T] = [], totalCount: Int = 0, startIndex: Int = 0) {
        self.items = items
        self.totalCount = totalCount
        self.startIndex = startIndex
    }
}

public struct MusicSearchSuggestion: Codable, Equatable, Sendable, Identifiable {
    public var id: String { "\(keyword.lowercased())::\(directAlbum?.id ?? typeBadge)" }
    public var keyword: String
    public var subtitle: String
    public var typeBadge: String
    public var directAlbum: JellyfinAlbum?
    public init(keyword: String, subtitle: String = "", typeBadge: String = "", directAlbum: JellyfinAlbum? = nil) {
        self.keyword = keyword
        self.subtitle = subtitle
        self.typeBadge = typeBadge
        self.directAlbum = directAlbum
    }
}

public struct AudiobookEpisodeSegment: Codable, Equatable, Sendable, Identifiable {
    public var id: Int { index }
    public var index: Int
    public var startOffset: Int
    public var count: Int
    public var label: String
    public init(index: Int, startOffset: Int, count: Int, label: String) {
        self.index = index
        self.startOffset = startOffset
        self.count = count
        self.label = label
    }
}

public enum AudiobookPagination {
    public static func segmentSizeForTotal(_ totalEpisodes: Int) -> Int {
        totalEpisodes > 1000 ? 100 : 50
    }
    public static func buildSegments(totalEpisodes: Int) -> [AudiobookEpisodeSegment] {
        guard totalEpisodes > 0 else { return [] }
        let size = segmentSizeForTotal(totalEpisodes)
        let segmentCount = (totalEpisodes + size - 1) / size
        return (0..<segmentCount).map { idx in
            let startOffset = idx * size
            let endNumber = min((idx + 1) * size, totalEpisodes)
            let count = max(0, endNumber - startOffset)
            return AudiobookEpisodeSegment(index: idx, startOffset: startOffset, count: count, label: "\(startOffset + 1)-\(endNumber)")
        }
    }
    public static func displayEpisodeNumber(segmentStartOffset: Int, indexInSegment: Int, totalEpisodes: Int, sortAscending: Bool) -> Int {
        let rawPos = segmentStartOffset + indexInSegment
        return sortAscending ? (rawPos + 1) : max(1, totalEpisodes - rawPos)
    }
    public static func ascendingIndexForSegmentItem(segmentStartOffset: Int, indexInSegment: Int, totalEpisodes: Int, sortAscending: Bool) -> Int {
        let rawPos = segmentStartOffset + indexInSegment
        return sortAscending ? max(0, rawPos) : max(0, totalEpisodes - 1 - rawPos)
    }
    public static func extractEpisodeNumberHint(_ input: String) -> Int? {
        let clean = input.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return nil }
        if let direct = Int(clean), direct > 0 { return direct }
        let groups = clean.matches("^(?:第)?\\s*(\\d{1,5})\\s*(?:集|章|回|话)?$")
        if let match = groups.first, match.count > 1, let num = Int(match[1]), num > 0 {
            return num
        }
        return nil
    }
}

public struct AudiobookQueueWindow: Codable, Equatable, Sendable {
    public var albumId: String
    public var albumName: String
    public var totalEpisodes: Int
    public var windowStartIndex: Int
    public var windowEndIndex: Int
    public init(albumId: String, albumName: String, totalEpisodes: Int, windowStartIndex: Int, windowEndIndex: Int) {
        self.albumId = albumId
        self.albumName = albumName
        self.totalEpisodes = totalEpisodes
        self.windowStartIndex = windowStartIndex
        self.windowEndIndex = windowEndIndex
    }
}

public enum SearchHistoryCodec {
    public static let maxItems = 15
    public static func decode(_ json: String?) -> [String] {
        guard let raw = json, let data = raw.data(using: .utf8),
              let arr = try? JSONDecoder().decode([String].self, from: data) else { return [] }
        var seen: Set<String> = []
        var result: [String] = []
        for item in arr {
            let clean = item.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !clean.isEmpty else { continue }
            if seen.insert(clean.lowercased()).inserted {
                result.append(clean)
                if result.count >= maxItems { break }
            }
        }
        return result
    }
    public static func encode(_ items: [String]) -> String {
        let capped = Array(items.prefix(maxItems))
        guard let data = try? JSONEncoder().encode(capped),
              let text = String(data: data, encoding: .utf8) else { return "[]" }
        return text
    }
    public static func addQuery(currentJson: String, query: String) -> String {
        let clean = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return currentJson }
        var items = decode(currentJson).filter { $0.lowercased() != clean.lowercased() }
        items.insert(clean, at: 0)
        return encode(items)
    }
    public static func removeQuery(currentJson: String, query: String) -> String {
        let clean = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let items = decode(currentJson).filter { $0.lowercased() != clean }
        return encode(items)
    }
}

public struct SubtitleTrackOption: Codable, Equatable, Sendable {
    public var groupIndex: Int
    public var trackIndex: Int
    public var label: String
    public var language: String?
    public var isSelected: Bool
    public var mimeType: String?
    public init(groupIndex: Int = 0, trackIndex: Int = 0, label: String = "", language: String? = nil, isSelected: Bool = false, mimeType: String? = nil) {
        self.groupIndex = groupIndex
        self.trackIndex = trackIndex
        self.label = label
        self.language = language
        self.isSelected = isSelected
        self.mimeType = mimeType
    }
    enum CodingKeys: String, CodingKey { case groupIndex, trackIndex, label, language, isSelected, mimeType }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        groupIndex = try c.decodeIfPresent(Int.self, forKey: .groupIndex) ?? 0
        trackIndex = try c.decodeIfPresent(Int.self, forKey: .trackIndex) ?? 0
        label = try c.decodeIfPresent(String.self, forKey: .label) ?? ""
        language = try c.decodeIfPresent(String.self, forKey: .language)
        isSelected = try c.decodeIfPresent(Bool.self, forKey: .isSelected) ?? false
        mimeType = try c.decodeIfPresent(String.self, forKey: .mimeType)
    }
}

public struct RemoteMediaItem: Codable, Equatable, Sendable {
    public var serverId: Int64
    public var remotePath: String
    public var name: String
    public var isDirectory: Bool
    public var sizeBytes: Int64
    public var title: String
    public var artist: String
    public var parentPath: String
    public var isVideo: Bool
    public var isSubtitle: Bool
    public init(serverId: Int64 = 0, remotePath: String = "", name: String = "", isDirectory: Bool = false, sizeBytes: Int64 = 0, title: String = "", artist: String = "", parentPath: String = "", isVideo: Bool = false, isSubtitle: Bool = false) {
        self.serverId = serverId
        self.remotePath = remotePath
        self.name = name
        self.isDirectory = isDirectory
        self.sizeBytes = sizeBytes
        self.title = title
        self.artist = artist
        self.parentPath = parentPath
        self.isVideo = isVideo
        self.isSubtitle = isSubtitle
    }
    enum CodingKeys: String, CodingKey { case serverId, remotePath, name, isDirectory, sizeBytes, title, artist, parentPath, isVideo, isSubtitle }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        serverId = try c.decodeIfPresent(Int64.self, forKey: .serverId) ?? 0
        remotePath = try c.decodeIfPresent(String.self, forKey: .remotePath) ?? ""
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        isDirectory = try c.decodeIfPresent(Bool.self, forKey: .isDirectory) ?? false
        sizeBytes = try c.decodeIfPresent(Int64.self, forKey: .sizeBytes) ?? 0
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        artist = try c.decodeIfPresent(String.self, forKey: .artist) ?? ""
        parentPath = try c.decodeIfPresent(String.self, forKey: .parentPath) ?? ""
        isVideo = try c.decodeIfPresent(Bool.self, forKey: .isVideo) ?? false
        isSubtitle = try c.decodeIfPresent(Bool.self, forKey: .isSubtitle) ?? false
    }
}

public struct SubtitleCue: Codable, Equatable, Sendable {
    public var startMs: Int64
    public var endMs: Int64
    public var text: String
    public init(startMs: Int64 = 0, endMs: Int64 = 0, text: String = "") {
        self.startMs = startMs
        self.endMs = endMs
        self.text = text
    }
    enum CodingKeys: String, CodingKey { case startMs, endMs, text }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        startMs = try c.decodeIfPresent(Int64.self, forKey: .startMs) ?? 0
        endMs = try c.decodeIfPresent(Int64.self, forKey: .endMs) ?? 0
        text = try c.decodeIfPresent(String.self, forKey: .text) ?? ""
    }
}

public struct SubtitleCandidate: Codable, Equatable, Sendable, Identifiable {
    public var id: String
    public var title: String
    public var artist: String
    public var format: String
    public var sourceType: SubtitleSourceType
    public var remotePath: String?
    public var serverId: Int64?
    public var rawContent: String?
    public var durationSec: Int?
    public init(id: String = "", title: String = "", artist: String = "", format: String = "", sourceType: SubtitleSourceType = SubtitleSourceType.OPENLIST_SAME_DIR, remotePath: String? = nil, serverId: Int64? = nil, rawContent: String? = nil, durationSec: Int? = nil) {
        self.id = id
        self.title = title
        self.artist = artist
        self.format = format
        self.sourceType = sourceType
        self.remotePath = remotePath
        self.serverId = serverId
        self.rawContent = rawContent
        self.durationSec = durationSec
    }
    enum CodingKeys: String, CodingKey { case id, title, artist, format, sourceType, remotePath, serverId, rawContent, durationSec }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        artist = try c.decodeIfPresent(String.self, forKey: .artist) ?? ""
        format = try c.decodeIfPresent(String.self, forKey: .format) ?? ""
        sourceType = try c.decodeIfPresent(SubtitleSourceType.self, forKey: .sourceType) ?? SubtitleSourceType.OPENLIST_SAME_DIR
        remotePath = try c.decodeIfPresent(String.self, forKey: .remotePath)
        serverId = try c.decodeIfPresent(Int64.self, forKey: .serverId)
        rawContent = try c.decodeIfPresent(String.self, forKey: .rawContent)
        durationSec = try c.decodeIfPresent(Int.self, forKey: .durationSec)
    }
}

public struct SingerSummary: Codable, Equatable, Sendable {
    public var username: String
    public var totalSings: Int
    public var distinctSongs: Int
    public var lastSungAt: Int64
    public init(username: String = "", totalSings: Int = 0, distinctSongs: Int = 0, lastSungAt: Int64 = 0) {
        self.username = username
        self.totalSings = totalSings
        self.distinctSongs = distinctSongs
        self.lastSungAt = lastSungAt
    }
    enum CodingKeys: String, CodingKey { case username, totalSings, distinctSongs, lastSungAt }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        username = try c.decodeIfPresent(String.self, forKey: .username) ?? ""
        totalSings = try c.decodeIfPresent(Int.self, forKey: .totalSings) ?? 0
        distinctSongs = try c.decodeIfPresent(Int.self, forKey: .distinctSongs) ?? 0
        lastSungAt = try c.decodeIfPresent(Int64.self, forKey: .lastSungAt) ?? 0
    }
}

public struct AudioTrackOption: Codable, Equatable, Sendable {
    public var groupIndex: Int
    public var trackIndex: Int
    public var label: String
    public var language: String?
    public var isSelected: Bool
    public var isSupported: Bool
    public var mimeType: String?
    public var channelCount: Int
    public var sampleRate: Int
    public init(groupIndex: Int = 0, trackIndex: Int = 0, label: String = "", language: String? = nil, isSelected: Bool = false, isSupported: Bool = true, mimeType: String? = nil, channelCount: Int = 2, sampleRate: Int = 44100) {
        self.groupIndex = groupIndex
        self.trackIndex = trackIndex
        self.label = label
        self.language = language
        self.isSelected = isSelected
        self.isSupported = isSupported
        self.mimeType = mimeType
        self.channelCount = channelCount
        self.sampleRate = sampleRate
    }
    enum CodingKeys: String, CodingKey { case groupIndex, trackIndex, label, language, isSelected, isSupported, mimeType, channelCount, sampleRate }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        groupIndex = try c.decodeIfPresent(Int.self, forKey: .groupIndex) ?? 0
        trackIndex = try c.decodeIfPresent(Int.self, forKey: .trackIndex) ?? 0
        label = try c.decodeIfPresent(String.self, forKey: .label) ?? ""
        language = try c.decodeIfPresent(String.self, forKey: .language)
        isSelected = try c.decodeIfPresent(Bool.self, forKey: .isSelected) ?? false
        isSupported = try c.decodeIfPresent(Bool.self, forKey: .isSupported) ?? true
        mimeType = try c.decodeIfPresent(String.self, forKey: .mimeType)
        channelCount = try c.decodeIfPresent(Int.self, forKey: .channelCount) ?? 2
        sampleRate = try c.decodeIfPresent(Int.self, forKey: .sampleRate) ?? 44100
    }
}

public struct LanServerStatus: Codable, Equatable, Sendable {
    public var isRunning: Bool
    public var ipAddress: String
    public var port: Int
    public var url: String
    public var passcodeRequired: Bool
    public var activeGuestCount: Int
    public var error: String?
    public init(isRunning: Bool = false, ipAddress: String = "", port: Int = 8899, url: String = "", passcodeRequired: Bool = false, activeGuestCount: Int = 0, error: String? = nil) {
        self.isRunning = isRunning
        self.ipAddress = ipAddress
        self.port = port
        self.url = url
        self.passcodeRequired = passcodeRequired
        self.activeGuestCount = activeGuestCount
        self.error = error
    }
    enum CodingKeys: String, CodingKey { case isRunning, ipAddress, port, url, passcodeRequired, activeGuestCount, error }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        isRunning = try c.decodeIfPresent(Bool.self, forKey: .isRunning) ?? false
        ipAddress = try c.decodeIfPresent(String.self, forKey: .ipAddress) ?? ""
        port = try c.decodeIfPresent(Int.self, forKey: .port) ?? 8899
        url = try c.decodeIfPresent(String.self, forKey: .url) ?? ""
        passcodeRequired = try c.decodeIfPresent(Bool.self, forKey: .passcodeRequired) ?? false
        activeGuestCount = try c.decodeIfPresent(Int.self, forKey: .activeGuestCount) ?? 0
        error = try c.decodeIfPresent(String.self, forKey: .error)
    }
}
