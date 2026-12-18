import Foundation

public struct DatabaseSnapshot: Codable, Equatable, Sendable {
    public var schemaVersion = 1
    public var mediaServers: [MediaServerEntity] = []
    public var indexedMedia: [IndexedMediaEntity] = []
    public var cachedSongs: [CachedSongEntity] = []
    public var queueItems: [QueueItemEntity] = []
    public var singerSongStats: [SingerSongStatEntity] = []
    public var personalPlaylists: [PersonalPlaylistItemEntity] = []
    public var localVideos: [LocalVideoEntity] = []
    public var videoWatchHistory: [VideoWatchHistoryEntity] = []
    public init() {}
    enum CodingKeys: String, CodingKey {
        case schemaVersion, mediaServers = "media_servers", indexedMedia = "indexed_media", cachedSongs = "cached_songs", queueItems = "queue_items", singerSongStats = "singer_song_stats", personalPlaylists = "personal_playlists", localVideos = "local_videos", videoWatchHistory = "video_watch_history"
    }
}
/// Actor-isolated atomic structured store. A failed write never commits in-memory mutations.
public actor NeonAuraDatabase {
    private let url: URL
    private var data: DatabaseSnapshot
    public init(url: URL) throws {
        self.url = url
        data = FileManager.default.fileExists(atPath: url.path) ? try JSONDecoder().decode(DatabaseSnapshot.self, from: Data(contentsOf: url)) : DatabaseSnapshot()
        guard data.schemaVersion == 1 else { throw NeonError.invalid("数据库版本不受支持") }
    }
    public func snapshot() -> DatabaseSnapshot { data }
    public func transaction<T>(_ mutation: (inout DatabaseSnapshot) throws -> T) throws -> T {
        var next = data
        let result = try mutation(&next)
        try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        try JSONEncoder().encode(next).write(to: url, options: .atomic)
        try FileManager.default.setAttributes([.posixPermissions: 0o600], ofItemAtPath: url.path)
        data = next
        return result
    }
    @discardableResult public func saveServer(_ server: MediaServerEntity) throws -> Int64 {
        try transaction { state in
            var row = server
            if row.id == 0 { row.id = (state.mediaServers.map(\.id).max() ?? 0) + 1 }
            if row.isActive { for i in state.mediaServers.indices { state.mediaServers[i].isActive = false } }
            state.mediaServers.removeAll { $0.id == row.id }; state.mediaServers.append(row)
            return row.id
        }
    }
    public func deleteServer(id: Int64) throws { try transaction { $0.mediaServers.removeAll { $0.id == id }; $0.indexedMedia.removeAll { $0.serverId == id } } }
    public func setActiveServer(id: Int64) throws { try transaction { state in for i in state.mediaServers.indices { state.mediaServers[i].isActive = state.mediaServers[i].id == id } } }
    public func saveLocalVideo(_ video: LocalVideoEntity) throws {
        try transaction { state in
            var row = video
            if row.id == 0 { row.id = state.localVideos.first(where: { $0.contentUri == row.contentUri })?.id ?? (state.localVideos.map(\.id).max() ?? 0) + 1 }
            state.localVideos.removeAll { $0.id == row.id || $0.contentUri == row.contentUri }; state.localVideos.append(row)
        }
    }
    public func saveHistory(_ history: VideoWatchHistoryEntity) throws { try transaction { $0.videoWatchHistory.removeAll { $0.mediaKey == history.mediaKey }; $0.videoWatchHistory.append(history) } }
    public func saveIndex(_ rows: [IndexedMediaEntity]) throws {
        try transaction { state in
            for var row in rows {
                let index = state.indexedMedia.firstIndex { $0.serverId == row.serverId && $0.remotePath == row.remotePath }
                row.id = index.map { state.indexedMedia[$0].id } ?? (state.indexedMedia.map(\.id).max() ?? 0) + 1
                if let index { state.indexedMedia[index] = row } else { state.indexedMedia.append(row) }
            }
        }
    }
}

public actor SettingsStore {
    private let url: URL
    private var settings: AppSettings
    public init(url: URL) throws {
        self.url = url
        settings = FileManager.default.fileExists(atPath: url.path) ? try JSONDecoder().decode(AppSettings.self, from: Data(contentsOf: url)) : AppSettings()
    }
    public func current() -> AppSettings { settings }
    public func save(_ value: AppSettings) throws {
        try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        try JSONEncoder().encode(value).write(to: url, options: .atomic)
        try FileManager.default.setAttributes([.posixPermissions: 0o600], ofItemAtPath: url.path)
        settings = value
    }
}
