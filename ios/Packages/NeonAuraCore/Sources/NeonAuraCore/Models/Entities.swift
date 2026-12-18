import Foundation

public struct MediaServerEntity: Codable, Equatable, Sendable, Identifiable {
    public var id: Int64
    public var name: String
    public var baseUrl: String
    public var webDavPath: String
    public var rootFolder: String
    public var username: String
    public var password: String
    public var token: String
    public var protocolMode: String
    public var isActive: Bool
    public var createdAt: Int64
    public init(id: Int64 = 0, name: String = "", baseUrl: String = "", webDavPath: String = "/dav", rootFolder: String = "/", username: String = "", password: String = "", token: String = "", protocolMode: String = ProtocolMode.OPENLIST_AUTO.rawValue, isActive: Bool = true, createdAt: Int64 = Date.nowMilliseconds) {
        self.id = id
        self.name = name
        self.baseUrl = baseUrl
        self.webDavPath = webDavPath
        self.rootFolder = rootFolder
        self.username = username
        self.password = password
        self.token = token
        self.protocolMode = protocolMode
        self.isActive = isActive
        self.createdAt = createdAt
    }
    enum CodingKeys: String, CodingKey { case id, name, baseUrl, webDavPath, rootFolder, username, password, token, protocolMode, isActive, createdAt }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int64.self, forKey: .id) ?? 0
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        baseUrl = try c.decodeIfPresent(String.self, forKey: .baseUrl) ?? ""
        webDavPath = try c.decodeIfPresent(String.self, forKey: .webDavPath) ?? "/dav"
        rootFolder = try c.decodeIfPresent(String.self, forKey: .rootFolder) ?? "/"
        username = try c.decodeIfPresent(String.self, forKey: .username) ?? ""
        password = try c.decodeIfPresent(String.self, forKey: .password) ?? ""
        token = try c.decodeIfPresent(String.self, forKey: .token) ?? ""
        protocolMode = try c.decodeIfPresent(String.self, forKey: .protocolMode) ?? ProtocolMode.OPENLIST_AUTO.rawValue
        isActive = try c.decodeIfPresent(Bool.self, forKey: .isActive) ?? true
        createdAt = try c.decodeIfPresent(Int64.self, forKey: .createdAt) ?? Date.nowMilliseconds
    }
}

public struct IndexedMediaEntity: Codable, Equatable, Sendable, Identifiable {
    public var id: Int64
    public var serverId: Int64
    public var remotePath: String
    public var name: String
    public var parentPath: String
    public var sizeBytes: Int64
    public var title: String
    public var artist: String
    public var searchText: String
    public var updatedAt: Int64
    public init(id: Int64 = 0, serverId: Int64 = 0, remotePath: String = "", name: String = "", parentPath: String = "", sizeBytes: Int64 = 0, title: String = "", artist: String = "", searchText: String = "", updatedAt: Int64 = Date.nowMilliseconds) {
        self.id = id
        self.serverId = serverId
        self.remotePath = remotePath
        self.name = name
        self.parentPath = parentPath
        self.sizeBytes = sizeBytes
        self.title = title
        self.artist = artist
        self.searchText = searchText
        self.updatedAt = updatedAt
    }
    enum CodingKeys: String, CodingKey { case id, serverId, remotePath, name, parentPath, sizeBytes, title, artist, searchText, updatedAt }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int64.self, forKey: .id) ?? 0
        serverId = try c.decodeIfPresent(Int64.self, forKey: .serverId) ?? 0
        remotePath = try c.decodeIfPresent(String.self, forKey: .remotePath) ?? ""
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        parentPath = try c.decodeIfPresent(String.self, forKey: .parentPath) ?? ""
        sizeBytes = try c.decodeIfPresent(Int64.self, forKey: .sizeBytes) ?? 0
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        artist = try c.decodeIfPresent(String.self, forKey: .artist) ?? ""
        searchText = try c.decodeIfPresent(String.self, forKey: .searchText) ?? ""
        updatedAt = try c.decodeIfPresent(Int64.self, forKey: .updatedAt) ?? Date.nowMilliseconds
    }
}

public struct CachedSongEntity: Codable, Equatable, Sendable, Identifiable {
    public var id: Int64
    public var serverId: Int64
    public var remotePath: String
    public var fileName: String
    public var title: String
    public var artist: String
    public var sizeBytes: Int64
    public var localVideoPath: String?
    public var localSubtitlePath: String?
    public var subtitleFormat: String?
    public var subtitleSource: String?
    public var subtitleOffsetMs: Int64
    public var downloadStatus: String
    public var downloadProgress: Int
    public var downloadedBytes: Int64
    public var downloadSpeedBytesPerSec: Int64
    public var errorMessage: String?
    public var lastPlayedAt: Int64
    public var updatedAt: Int64
    public init(id: Int64 = 0, serverId: Int64 = 0, remotePath: String = "", fileName: String = "", title: String = "", artist: String = "", sizeBytes: Int64 = 0, localVideoPath: String? = nil, localSubtitlePath: String? = nil, subtitleFormat: String? = nil, subtitleSource: String? = nil, subtitleOffsetMs: Int64 = 0, downloadStatus: String = DownloadStatus.NOT_CACHED.rawValue, downloadProgress: Int = 0, downloadedBytes: Int64 = 0, downloadSpeedBytesPerSec: Int64 = 0, errorMessage: String? = nil, lastPlayedAt: Int64 = 0, updatedAt: Int64 = Date.nowMilliseconds) {
        self.id = id
        self.serverId = serverId
        self.remotePath = remotePath
        self.fileName = fileName
        self.title = title
        self.artist = artist
        self.sizeBytes = sizeBytes
        self.localVideoPath = localVideoPath
        self.localSubtitlePath = localSubtitlePath
        self.subtitleFormat = subtitleFormat
        self.subtitleSource = subtitleSource
        self.subtitleOffsetMs = subtitleOffsetMs
        self.downloadStatus = downloadStatus
        self.downloadProgress = downloadProgress
        self.downloadedBytes = downloadedBytes
        self.downloadSpeedBytesPerSec = downloadSpeedBytesPerSec
        self.errorMessage = errorMessage
        self.lastPlayedAt = lastPlayedAt
        self.updatedAt = updatedAt
    }
    enum CodingKeys: String, CodingKey { case id, serverId, remotePath, fileName, title, artist, sizeBytes, localVideoPath, localSubtitlePath, subtitleFormat, subtitleSource, subtitleOffsetMs, downloadStatus, downloadProgress, downloadedBytes, downloadSpeedBytesPerSec, errorMessage, lastPlayedAt, updatedAt }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int64.self, forKey: .id) ?? 0
        serverId = try c.decodeIfPresent(Int64.self, forKey: .serverId) ?? 0
        remotePath = try c.decodeIfPresent(String.self, forKey: .remotePath) ?? ""
        fileName = try c.decodeIfPresent(String.self, forKey: .fileName) ?? ""
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        artist = try c.decodeIfPresent(String.self, forKey: .artist) ?? ""
        sizeBytes = try c.decodeIfPresent(Int64.self, forKey: .sizeBytes) ?? 0
        localVideoPath = try c.decodeIfPresent(String.self, forKey: .localVideoPath)
        localSubtitlePath = try c.decodeIfPresent(String.self, forKey: .localSubtitlePath)
        subtitleFormat = try c.decodeIfPresent(String.self, forKey: .subtitleFormat)
        subtitleSource = try c.decodeIfPresent(String.self, forKey: .subtitleSource)
        subtitleOffsetMs = try c.decodeIfPresent(Int64.self, forKey: .subtitleOffsetMs) ?? 0
        downloadStatus = try c.decodeIfPresent(String.self, forKey: .downloadStatus) ?? DownloadStatus.NOT_CACHED.rawValue
        downloadProgress = try c.decodeIfPresent(Int.self, forKey: .downloadProgress) ?? 0
        downloadedBytes = try c.decodeIfPresent(Int64.self, forKey: .downloadedBytes) ?? 0
        downloadSpeedBytesPerSec = try c.decodeIfPresent(Int64.self, forKey: .downloadSpeedBytesPerSec) ?? 0
        errorMessage = try c.decodeIfPresent(String.self, forKey: .errorMessage)
        lastPlayedAt = try c.decodeIfPresent(Int64.self, forKey: .lastPlayedAt) ?? 0
        updatedAt = try c.decodeIfPresent(Int64.self, forKey: .updatedAt) ?? Date.nowMilliseconds
    }
}

public struct QueueItemEntity: Codable, Equatable, Sendable, Identifiable {
    public var id: Int64
    public var cachedSongId: Int64
    public var serverId: Int64
    public var remotePath: String
    public var title: String
    public var artist: String
    public var orderedBy: String
    public var roundIndex: Int
    public var isPinned: Bool
    public var status: String
    public var createdAt: Int64
    public init(id: Int64 = 0, cachedSongId: Int64 = 0, serverId: Int64 = 0, remotePath: String = "", title: String = "", artist: String = "", orderedBy: String = "房主", roundIndex: Int = 1, isPinned: Bool = false, status: String = QueueItemStatus.WAITING.rawValue, createdAt: Int64 = Date.nowMilliseconds) {
        self.id = id
        self.cachedSongId = cachedSongId
        self.serverId = serverId
        self.remotePath = remotePath
        self.title = title
        self.artist = artist
        self.orderedBy = orderedBy
        self.roundIndex = roundIndex
        self.isPinned = isPinned
        self.status = status
        self.createdAt = createdAt
    }
    enum CodingKeys: String, CodingKey { case id, cachedSongId, serverId, remotePath, title, artist, orderedBy, roundIndex, isPinned, status, createdAt }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int64.self, forKey: .id) ?? 0
        cachedSongId = try c.decodeIfPresent(Int64.self, forKey: .cachedSongId) ?? 0
        serverId = try c.decodeIfPresent(Int64.self, forKey: .serverId) ?? 0
        remotePath = try c.decodeIfPresent(String.self, forKey: .remotePath) ?? ""
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        artist = try c.decodeIfPresent(String.self, forKey: .artist) ?? ""
        orderedBy = try c.decodeIfPresent(String.self, forKey: .orderedBy) ?? "房主"
        roundIndex = try c.decodeIfPresent(Int.self, forKey: .roundIndex) ?? 1
        isPinned = try c.decodeIfPresent(Bool.self, forKey: .isPinned) ?? false
        status = try c.decodeIfPresent(String.self, forKey: .status) ?? QueueItemStatus.WAITING.rawValue
        createdAt = try c.decodeIfPresent(Int64.self, forKey: .createdAt) ?? Date.nowMilliseconds
    }
}

public struct SingerSongStatEntity: Codable, Equatable, Sendable, Identifiable {
    public var id: Int64
    public var username: String
    public var normalizedKey: String
    public var title: String
    public var artist: String
    public var lastRemotePath: String?
    public var lastServerId: Int64?
    public var singCount: Int
    public var lastSungAt: Int64
    public init(id: Int64 = 0, username: String = "", normalizedKey: String = "", title: String = "", artist: String = "", lastRemotePath: String? = nil, lastServerId: Int64? = nil, singCount: Int = 1, lastSungAt: Int64 = Date.nowMilliseconds) {
        self.id = id
        self.username = username
        self.normalizedKey = normalizedKey
        self.title = title
        self.artist = artist
        self.lastRemotePath = lastRemotePath
        self.lastServerId = lastServerId
        self.singCount = singCount
        self.lastSungAt = lastSungAt
    }
    enum CodingKeys: String, CodingKey { case id, username, normalizedKey, title, artist, lastRemotePath, lastServerId, singCount, lastSungAt }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int64.self, forKey: .id) ?? 0
        username = try c.decodeIfPresent(String.self, forKey: .username) ?? ""
        normalizedKey = try c.decodeIfPresent(String.self, forKey: .normalizedKey) ?? ""
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        artist = try c.decodeIfPresent(String.self, forKey: .artist) ?? ""
        lastRemotePath = try c.decodeIfPresent(String.self, forKey: .lastRemotePath)
        lastServerId = try c.decodeIfPresent(Int64.self, forKey: .lastServerId)
        singCount = try c.decodeIfPresent(Int.self, forKey: .singCount) ?? 1
        lastSungAt = try c.decodeIfPresent(Int64.self, forKey: .lastSungAt) ?? Date.nowMilliseconds
    }
}

public struct PersonalPlaylistItemEntity: Codable, Equatable, Sendable, Identifiable {
    public var id: Int64
    public var username: String
    public var title: String
    public var artist: String
    public var note: String
    public var preferredRemotePath: String?
    public var createdAt: Int64
    public init(id: Int64 = 0, username: String = "", title: String = "", artist: String = "", note: String = "", preferredRemotePath: String? = nil, createdAt: Int64 = Date.nowMilliseconds) {
        self.id = id
        self.username = username
        self.title = title
        self.artist = artist
        self.note = note
        self.preferredRemotePath = preferredRemotePath
        self.createdAt = createdAt
    }
    enum CodingKeys: String, CodingKey { case id, username, title, artist, note, preferredRemotePath, createdAt }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int64.self, forKey: .id) ?? 0
        username = try c.decodeIfPresent(String.self, forKey: .username) ?? ""
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        artist = try c.decodeIfPresent(String.self, forKey: .artist) ?? ""
        note = try c.decodeIfPresent(String.self, forKey: .note) ?? ""
        preferredRemotePath = try c.decodeIfPresent(String.self, forKey: .preferredRemotePath)
        createdAt = try c.decodeIfPresent(Int64.self, forKey: .createdAt) ?? Date.nowMilliseconds
    }
}

public struct LocalVideoEntity: Codable, Equatable, Sendable, Identifiable {
    public var id: Int64
    public var contentUri: String
    public var title: String
    public var folderName: String
    public var sizeBytes: Int64
    public var durationMs: Int64
    public var subtitleUri: String?
    public var addedAt: Int64
    public init(id: Int64 = 0, contentUri: String = "", title: String = "", folderName: String = "本地导入", sizeBytes: Int64 = 0, durationMs: Int64 = 0, subtitleUri: String? = nil, addedAt: Int64 = Date.nowMilliseconds) {
        self.id = id
        self.contentUri = contentUri
        self.title = title
        self.folderName = folderName
        self.sizeBytes = sizeBytes
        self.durationMs = durationMs
        self.subtitleUri = subtitleUri
        self.addedAt = addedAt
    }
    enum CodingKeys: String, CodingKey { case id, contentUri, title, folderName, sizeBytes, durationMs, subtitleUri, addedAt }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int64.self, forKey: .id) ?? 0
        contentUri = try c.decodeIfPresent(String.self, forKey: .contentUri) ?? ""
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        folderName = try c.decodeIfPresent(String.self, forKey: .folderName) ?? "本地导入"
        sizeBytes = try c.decodeIfPresent(Int64.self, forKey: .sizeBytes) ?? 0
        durationMs = try c.decodeIfPresent(Int64.self, forKey: .durationMs) ?? 0
        subtitleUri = try c.decodeIfPresent(String.self, forKey: .subtitleUri)
        addedAt = try c.decodeIfPresent(Int64.self, forKey: .addedAt) ?? Date.nowMilliseconds
    }
}

public struct VideoWatchHistoryEntity: Codable, Equatable, Sendable, Identifiable {
    public var mediaKey: String
    public var sourceType: String
    public var title: String
    public var subtitle: String
    public var artworkUrl: String?
    public var streamOrUri: String
    public var serverId: Int64?
    public var remotePath: String?
    public var jellyfinItemId: String?
    public var positionMs: Int64
    public var durationMs: Int64
    public var playbackSpeed: Double
    public var completed: Bool
    public var lastWatchedAt: Int64
    public var id: String { mediaKey }
    public init(mediaKey: String = "", sourceType: String = "", title: String = "", subtitle: String = "", artworkUrl: String? = nil, streamOrUri: String = "", serverId: Int64? = nil, remotePath: String? = nil, jellyfinItemId: String? = nil, positionMs: Int64 = 0, durationMs: Int64 = 0, playbackSpeed: Double = 1.0, completed: Bool = false, lastWatchedAt: Int64 = Date.nowMilliseconds) {
        self.mediaKey = mediaKey
        self.sourceType = sourceType
        self.title = title
        self.subtitle = subtitle
        self.artworkUrl = artworkUrl
        self.streamOrUri = streamOrUri
        self.serverId = serverId
        self.remotePath = remotePath
        self.jellyfinItemId = jellyfinItemId
        self.positionMs = positionMs
        self.durationMs = durationMs
        self.playbackSpeed = playbackSpeed
        self.completed = completed
        self.lastWatchedAt = lastWatchedAt
    }
    enum CodingKeys: String, CodingKey { case mediaKey, sourceType, title, subtitle, artworkUrl, streamOrUri, serverId, remotePath, jellyfinItemId, positionMs, durationMs, playbackSpeed, completed, lastWatchedAt }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        mediaKey = try c.decodeIfPresent(String.self, forKey: .mediaKey) ?? ""
        sourceType = try c.decodeIfPresent(String.self, forKey: .sourceType) ?? ""
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        subtitle = try c.decodeIfPresent(String.self, forKey: .subtitle) ?? ""
        artworkUrl = try c.decodeIfPresent(String.self, forKey: .artworkUrl)
        streamOrUri = try c.decodeIfPresent(String.self, forKey: .streamOrUri) ?? ""
        serverId = try c.decodeIfPresent(Int64.self, forKey: .serverId)
        remotePath = try c.decodeIfPresent(String.self, forKey: .remotePath)
        jellyfinItemId = try c.decodeIfPresent(String.self, forKey: .jellyfinItemId)
        positionMs = try c.decodeIfPresent(Int64.self, forKey: .positionMs) ?? 0
        durationMs = try c.decodeIfPresent(Int64.self, forKey: .durationMs) ?? 0
        playbackSpeed = try c.decodeIfPresent(Double.self, forKey: .playbackSpeed) ?? 1.0
        completed = try c.decodeIfPresent(Bool.self, forKey: .completed) ?? false
        lastWatchedAt = try c.decodeIfPresent(Int64.self, forKey: .lastWatchedAt) ?? Date.nowMilliseconds
    }
}

