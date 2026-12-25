import Foundation
import Combine

// MARK: - Playback Progress Isolation Observer (v1.0.18)

/// Isolates high-frequency playback state ticks (positionMs, durationMs, isPlaying) from
/// `NeonAuraStore`'s root `ObservableObject` publisher so non-player SwiftUI screens
/// (Home, Library, Detail, Search, Settings) do not re-evaluate their view hierarchies
/// 4×/sec during active playback.
@MainActor
public final class PlaybackStateObserver: ObservableObject {
    @Published public internal(set) var state: PlayerUiState

    public init(state: PlayerUiState = PlayerUiState()) {
        self.state = state
    }
}

// MARK: - Multi-Library & Collection Detail Session Caches (v1.0.18)

public struct LibraryCatalogSnapshot: Sendable {
    public var libraryId: String?
    public var playlists: [JellyfinPlaylist]
    public var dailyPicks: [JellyfinTrack]
    public var recentTracks: [JellyfinTrack]
    public var latestAlbums: [JellyfinAlbum]
    public var artists: [JellyfinArtist]
    public var artistsTotalCount: Int
    public var hasMoreArtists: Bool
    public var albums: [JellyfinAlbum]
    public var albumsTotalCount: Int
    public var hasMoreAlbums: Bool
    public var tracks: [JellyfinTrack]
    public var tracksTotalCount: Int
    public var hasMoreTracks: Bool
    public var cachedAtMs: Int64

    public init(
        libraryId: String?,
        playlists: [JellyfinPlaylist],
        dailyPicks: [JellyfinTrack],
        recentTracks: [JellyfinTrack],
        latestAlbums: [JellyfinAlbum],
        artists: [JellyfinArtist],
        artistsTotalCount: Int,
        hasMoreArtists: Bool,
        albums: [JellyfinAlbum],
        albumsTotalCount: Int,
        hasMoreAlbums: Bool,
        tracks: [JellyfinTrack],
        tracksTotalCount: Int,
        hasMoreTracks: Bool,
        cachedAtMs: Int64 = Date.nowMilliseconds
    ) {
        self.libraryId = libraryId
        self.playlists = playlists
        self.dailyPicks = dailyPicks
        self.recentTracks = recentTracks
        self.latestAlbums = latestAlbums
        self.artists = artists
        self.artistsTotalCount = artistsTotalCount
        self.hasMoreArtists = hasMoreArtists
        self.albums = albums
        self.albumsTotalCount = albumsTotalCount
        self.hasMoreAlbums = hasMoreAlbums
        self.tracks = tracks
        self.tracksTotalCount = tracksTotalCount
        self.hasMoreTracks = hasMoreTracks
        self.cachedAtMs = cachedAtMs
    }

    public var hasContent: Bool {
        !albums.isEmpty || !artists.isEmpty || !tracks.isEmpty || !dailyPicks.isEmpty || !latestAlbums.isEmpty
    }
}

public struct CollectionDetailSnapshot: Sendable {
    public var key: String
    public var tracks: [JellyfinTrack]
    public var totalCount: Int
    public var hasMore: Bool
    public var artistAlbums: [JellyfinAlbum]
    public var cachedAtMs: Int64

    public init(
        key: String,
        tracks: [JellyfinTrack],
        totalCount: Int,
        hasMore: Bool,
        artistAlbums: [JellyfinAlbum] = [],
        cachedAtMs: Int64 = Date.nowMilliseconds
    ) {
        self.key = key
        self.tracks = tracks
        self.totalCount = totalCount
        self.hasMore = hasMore
        self.artistAlbums = artistAlbums
        self.cachedAtMs = cachedAtMs
    }
}

public struct CachedChartDetailEntry: Sendable {
    public var detail: MusicChartDetail
    public var cachedAtMs: Int64

    public init(detail: MusicChartDetail, cachedAtMs: Int64 = Date.nowMilliseconds) {
        self.detail = detail
        self.cachedAtMs = cachedAtMs
    }
}

/// Bounded in-memory LRU cache with Stale-While-Revalidate (SWR) freshness checking.
/// Stale entries remain readable so screens render immediately while a background refresh runs.
public final class BoundedLruTtlCache<Value> {
    private let maxEntries: Int
    private let staleAfterMs: Int64
    private let timestampExtractor: (Value) -> Int64
    private let nowProvider: () -> Int64
    private let lock = NSLock()

    private var storage: [String: Value] = [:]
    private var accessOrder: [String] = [] // oldest at index 0, most-recent at end

    public init(
        maxEntries: Int,
        staleAfterMs: Int64,
        timestampExtractor: @escaping (Value) -> Int64,
        nowProvider: @escaping () -> Int64 = { Date.nowMilliseconds }
    ) {
        precondition(maxEntries > 0, "maxEntries must be > 0")
        self.maxEntries = maxEntries
        self.staleAfterMs = staleAfterMs
        self.timestampExtractor = timestampExtractor
        self.nowProvider = nowProvider
    }

    public func get(_ key: String) -> Value? {
        lock.lock()
        defer { lock.unlock() }
        guard let value = storage[key] else { return nil }
        touchLocked(key)
        return value
    }

    public func isStale(_ value: Value) -> Bool {
        (nowProvider() - timestampExtractor(value)) >= staleAfterMs
    }

    public func put(_ key: String, value: Value) {
        lock.lock()
        defer { lock.unlock() }
        storage[key] = value
        touchLocked(key)
        while accessOrder.count > maxEntries {
            let eldest = accessOrder.removeFirst()
            storage.removeValue(forKey: eldest)
        }
    }

    public func remove(_ key: String) {
        lock.lock()
        defer { lock.unlock() }
        storage.removeValue(forKey: key)
        if let idx = accessOrder.firstIndex(of: key) {
            accessOrder.remove(at: idx)
        }
    }

    public func removeByPrefix(_ prefix: String) {
        lock.lock()
        defer { lock.unlock() }
        let matched = storage.keys.filter { $0.hasPrefix(prefix) }
        for k in matched {
            storage.removeValue(forKey: k)
        }
        accessOrder.removeAll { $0.hasPrefix(prefix) }
    }

    public func clear() {
        lock.lock()
        defer { lock.unlock() }
        storage.removeAll()
        accessOrder.removeAll()
    }

    public var count: Int {
        lock.lock()
        defer { lock.unlock() }
        return storage.count
    }

    private func touchLocked(_ key: String) {
        if let idx = accessOrder.firstIndex(of: key) {
            accessOrder.remove(at: idx)
        }
        accessOrder.append(key)
    }
}

public enum MediaCacheKeys {
    public static func accountScope(serverUrl: String, userId: String) -> String {
        let host = serverUrl.trimmed
            .trimmingCharacters(in: CharacterSet(charactersIn: "/"))
            .lowercased()
        let user = userId.trimmed
        return "\(host)|\(user)"
    }

    public static func libraryKey(accountScope: String, libraryId: String?) -> String {
        let cleanLib = libraryId?.trimmed ?? ""
        return "\(accountScope)|lib:\(cleanLib.isEmpty ? "__default__" : cleanLib)"
    }

    public static func artistKey(accountScope: String, artistId: String, sortKey: String = "RATING") -> String {
        "\(accountScope)|artist:\(artistId.trimmed)|sort:\(sortKey)"
    }

    public static func albumKey(accountScope: String, albumId: String, sortKey: String = "RATING") -> String {
        "\(accountScope)|album:\(albumId.trimmed)|sort:\(sortKey)"
    }

    public static func playlistKey(accountScope: String, playlistId: String) -> String {
        "\(accountScope)|playlist:\(playlistId.trimmed)"
    }

    public static func chartKey(bridgeBaseUrl: String, chartId: String) -> String {
        let base = bridgeBaseUrl.trimmed
            .trimmingCharacters(in: CharacterSet(charactersIn: "/"))
            .lowercased()
        return "\(base)|chart:\(chartId.trimmed)"
    }
}

public enum ImageCacheKeyHelper {
    private static let volatileAuthParams: Set<String> = ["api_key", "token", "x-emby-token"]

    /// Strips volatile authentication query parameters (`api_key`, `token`, `X-Emby-Token`) from
    /// artwork URLs so memory & disk caches persist across re-authentication and token rotations,
    /// while preserving cache-busting parameters like `tag`, `maxWidth`, and `quality`.
    public static func stableImageCacheKey(_ rawUrl: String) -> String {
        let trimmed = rawUrl.trimmed
        guard !trimmed.isEmpty,
              let qIndex = trimmed.firstIndex(of: "?") else {
            return trimmed
        }
        let base = String(trimmed[..<qIndex])
        let queryStart = trimmed.index(after: qIndex)
        let queryPart = String(trimmed[queryStart...])
        let keptPairs = queryPart
            .split(separator: "&", omittingEmptySubsequences: true)
            .filter { pair in
                let name = pair.split(separator: "=", maxSplits: 1, omittingEmptySubsequences: false)
                    .first
                    .map { String($0).lowercased() } ?? ""
                return !volatileAuthParams.contains(name)
            }
        if keptPairs.isEmpty {
            return base
        }
        return "\(base)?\(keptPairs.joined(separator: "&"))"
    }
}
