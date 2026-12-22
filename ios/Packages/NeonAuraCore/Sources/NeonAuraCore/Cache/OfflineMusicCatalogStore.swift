import Foundation

/// Lightweight local metadata snapshot persisted for fast cold start and graceful
/// offline fallback when Jellyfin is temporarily unreachable.
public struct OfflineMusicCatalogSnapshot: Codable, Equatable, Sendable {
    public var serverKey: String
    public var savedAtMs: Int64
    public var libraries: [JellyfinLibraryView]
    public var selectedLibraryId: String?
    public var playlists: [JellyfinPlaylist]
    public var dailyPicks: [JellyfinTrack]
    public var recentTracks: [JellyfinTrack]
    public var latestAlbums: [JellyfinAlbum]
    public var albums: [JellyfinAlbum]
    public var artists: [JellyfinArtist]
    public var tracks: [JellyfinTrack]
    public var playedTracksMeta: [JellyfinTrack]

    public init(
        serverKey: String = "",
        savedAtMs: Int64 = 0,
        libraries: [JellyfinLibraryView] = [],
        selectedLibraryId: String? = nil,
        playlists: [JellyfinPlaylist] = [],
        dailyPicks: [JellyfinTrack] = [],
        recentTracks: [JellyfinTrack] = [],
        latestAlbums: [JellyfinAlbum] = [],
        albums: [JellyfinAlbum] = [],
        artists: [JellyfinArtist] = [],
        tracks: [JellyfinTrack] = [],
        playedTracksMeta: [JellyfinTrack] = []
    ) {
        self.serverKey = serverKey
        self.savedAtMs = savedAtMs
        self.libraries = libraries
        self.selectedLibraryId = selectedLibraryId
        self.playlists = playlists
        self.dailyPicks = dailyPicks
        self.recentTracks = recentTracks
        self.latestAlbums = latestAlbums
        self.albums = albums
        self.artists = artists
        self.tracks = tracks
        self.playedTracksMeta = playedTracksMeta
    }

    enum CodingKeys: String, CodingKey {
        case serverKey, savedAtMs, libraries, selectedLibraryId, playlists, dailyPicks, recentTracks, latestAlbums, albums, artists, tracks, playedTracksMeta
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        serverKey = try c.decodeIfPresent(String.self, forKey: .serverKey) ?? ""
        savedAtMs = try c.decodeIfPresent(Int64.self, forKey: .savedAtMs) ?? 0
        libraries = try c.decodeIfPresent([JellyfinLibraryView].self, forKey: .libraries) ?? []
        selectedLibraryId = try c.decodeIfPresent(String.self, forKey: .selectedLibraryId)
        playlists = try c.decodeIfPresent([JellyfinPlaylist].self, forKey: .playlists) ?? []
        dailyPicks = try c.decodeIfPresent([JellyfinTrack].self, forKey: .dailyPicks) ?? []
        recentTracks = try c.decodeIfPresent([JellyfinTrack].self, forKey: .recentTracks) ?? []
        latestAlbums = try c.decodeIfPresent([JellyfinAlbum].self, forKey: .latestAlbums) ?? []
        albums = try c.decodeIfPresent([JellyfinAlbum].self, forKey: .albums) ?? []
        artists = try c.decodeIfPresent([JellyfinArtist].self, forKey: .artists) ?? []
        tracks = try c.decodeIfPresent([JellyfinTrack].self, forKey: .tracks) ?? []
        playedTracksMeta = try c.decodeIfPresent([JellyfinTrack].self, forKey: .playedTracksMeta) ?? []
    }
}

/// Disk-backed lightweight metadata & synced-lyrics cache for Jellyfin Music & Audiobooks.
/// Stores compact JSON metadata only (raw audio files live in `AudioStreamCacheManager`).
public final class OfflineMusicCatalogStore: @unchecked Sendable {
    public static let maxPlaylists = 80
    public static let maxDailyPicks = 30
    public static let maxRecentTracks = 30
    public static let maxLatestAlbums = 30
    public static let maxAlbums = 100
    public static let maxArtists = 100
    public static let maxTracks = 120
    public static let maxPlayedTracksMeta = 500
    public static let maxLyricFiles = 500

    private let rootDir: URL
    private let snapshotURL: URL
    private let lyricsDir: URL
    private let lock = NSLock()
    private let fm = FileManager.default

    public init(rootDirectory: URL) {
        self.rootDir = rootDirectory.appendingPathComponent("music_offline_cache", isDirectory: true)
        self.snapshotURL = rootDir.appendingPathComponent("catalog_snapshot_v1.json")
        self.lyricsDir = rootDir.appendingPathComponent("lyrics", isDirectory: true)
    }

    public func loadSnapshot(expectedServerKey: String? = nil) -> OfflineMusicCatalogSnapshot? {
        lock.lock()
        defer { lock.unlock() }
        return loadSnapshotUnlocked(expectedServerKey: expectedServerKey)
    }

    private func loadSnapshotUnlocked(expectedServerKey: String?) -> OfflineMusicCatalogSnapshot? {
        guard fm.fileExists(atPath: snapshotURL.path),
              let data = try? Data(contentsOf: snapshotURL),
              let decoded = Self.decodeSnapshot(data) else {
            return nil
        }
        if let expected = expectedServerKey?.trimmed, !expected.isEmpty,
           !decoded.serverKey.trimmed.isEmpty,
           decoded.serverKey.caseInsensitiveCompare(expected) != .orderedSame {
            return nil
        }
        return decoded
    }

    public func saveSnapshot(_ snapshot: OfflineMusicCatalogSnapshot) {
        lock.lock()
        defer { lock.unlock() }
        saveSnapshotUnlocked(snapshot)
    }

    private func saveSnapshotUnlocked(_ snapshot: OfflineMusicCatalogSnapshot) {
        do {
            try fm.createDirectory(at: rootDir, withIntermediateDirectories: true)
            let existingMeta = loadSnapshotUnlocked(expectedServerKey: snapshot.serverKey)?.playedTracksMeta ?? []
            let mergedPlayed = Self.mergePlayedTracksMeta(existing: existingMeta, incoming: snapshot.playedTracksMeta)
            var normalized = snapshot
            normalized.savedAtMs = snapshot.savedAtMs > 0 ? snapshot.savedAtMs : Date.nowMilliseconds
            normalized.playlists = Array(snapshot.playlists.prefix(Self.maxPlaylists))
            normalized.dailyPicks = Array(snapshot.dailyPicks.prefix(Self.maxDailyPicks))
            normalized.recentTracks = Array(snapshot.recentTracks.prefix(Self.maxRecentTracks))
            normalized.latestAlbums = Array(snapshot.latestAlbums.prefix(Self.maxLatestAlbums))
            normalized.albums = Array(snapshot.albums.prefix(Self.maxAlbums))
            normalized.artists = Array(snapshot.artists.prefix(Self.maxArtists))
            normalized.tracks = Array(snapshot.tracks.prefix(Self.maxTracks))
            normalized.playedTracksMeta = mergedPlayed
            if let data = Self.encodeSnapshot(normalized) {
                try data.write(to: snapshotURL, options: .atomic)
            }
        } catch {
            // Non-fatal metadata cache write failure
        }
    }

    public func recordPlayedTrack(serverKey: String, track: JellyfinTrack) {
        guard !track.isChartPreview, !track.id.trimmed.isEmpty else { return }
        lock.lock()
        defer { lock.unlock() }
        let existing = loadSnapshotUnlocked(expectedServerKey: serverKey) ?? OfflineMusicCatalogSnapshot(serverKey: serverKey)
        let merged = Self.mergePlayedTracksMeta(existing: existing.playedTracksMeta, incoming: [track])
        var updated = existing
        updated.serverKey = serverKey
        updated.playedTracksMeta = merged
        saveSnapshotUnlocked(updated)
    }

    public func saveLyrics(trackId: String, cues: [SubtitleCue]) {
        let cleanId = Self.sanitizeTrackFileKey(trackId)
        guard !cleanId.isEmpty, !cues.isEmpty else { return }
        lock.lock()
        defer { lock.unlock() }
        do {
            try fm.createDirectory(at: lyricsDir, withIntermediateDirectories: true)
            let fileURL = lyricsDir.appendingPathComponent("\(cleanId).json")
            if let data = Self.encodeLyrics(cues) {
                try data.write(to: fileURL, options: .atomic)
                trimLyricsDirIfNeededUnlocked()
            }
        } catch {
            // Non-fatal lyrics cache write failure
        }
    }

    public func loadLyrics(trackId: String) -> [SubtitleCue] {
        let cleanId = Self.sanitizeTrackFileKey(trackId)
        guard !cleanId.isEmpty else { return [] }
        lock.lock()
        defer { lock.unlock() }
        let fileURL = lyricsDir.appendingPathComponent("\(cleanId).json")
        guard fm.fileExists(atPath: fileURL.path),
              let data = try? Data(contentsOf: fileURL) else {
            return []
        }
        return Self.decodeLyrics(data)
    }

    public func removeLyrics(trackId: String) {
        let cleanId = Self.sanitizeTrackFileKey(trackId)
        guard !cleanId.isEmpty else { return }
        lock.lock()
        defer { lock.unlock() }
        let fileURL = lyricsDir.appendingPathComponent("\(cleanId).json")
        try? fm.removeItem(at: fileURL)
    }

    public func computeStorageBytes() -> Int64 {
        lock.lock()
        defer { lock.unlock() }
        return computeStorageBytesUnlocked()
    }

    private func computeStorageBytesUnlocked() -> Int64 {
        var total: Int64 = 0
        if let attrs = try? fm.attributesOfItem(atPath: snapshotURL.path),
           let size = attrs[.size] as? NSNumber {
            total += max(0, size.int64Value)
        }
        if let files = try? fm.contentsOfDirectory(at: lyricsDir, includingPropertiesForKeys: [.fileSizeKey], options: .skipsHiddenFiles) {
            for url in files {
                if let vals = try? url.resourceValues(forKeys: [.fileSizeKey, .isRegularFileKey]),
                   vals.isRegularFile == true,
                   let sz = vals.fileSize {
                    total += Int64(max(0, sz))
                }
            }
        }
        return total
    }

    @discardableResult
    public func clearAll() -> Int64 {
        lock.lock()
        defer { lock.unlock() }
        let before = computeStorageBytesUnlocked()
        try? fm.removeItem(at: snapshotURL)
        if let files = try? fm.contentsOfDirectory(at: lyricsDir, includingPropertiesForKeys: nil) {
            for f in files { try? fm.removeItem(at: f) }
        }
        return before
    }

    private func trimLyricsDirIfNeededUnlocked() {
        guard let files = try? fm.contentsOfDirectory(at: lyricsDir, includingPropertiesForKeys: [.contentModificationDateKey, .isRegularFileKey], options: .skipsHiddenFiles) else { return }
        let regulars = files.filter { (try? $0.resourceValues(forKeys: [.isRegularFileKey]).isRegularFile) == true }
        guard regulars.count > Self.maxLyricFiles else { return }
        let sorted = regulars.sorted { lhs, rhs in
            let d1 = (try? lhs.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate) ?? .distantPast
            let d2 = (try? rhs.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate) ?? .distantPast
            return d1 < d2
        }
        for victim in sorted.prefix(regulars.count - Self.maxLyricFiles) {
            try? fm.removeItem(at: victim)
        }
    }

    // MARK: - Pure Static Helpers

    public static func buildServerKey(serverUrl: String, userIdOrName: String) -> String {
        let base = serverUrl.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/")).lowercased()
        let user = userIdOrName.trimmed.lowercased()
        return "\(base)|\(user)"
    }

    public static func sanitizeTrackFileKey(_ trackId: String) -> String {
        let clean = trackId.trimmed.replacingRegex("[^a-zA-Z0-9._-]", with: "_")
        return String(clean.prefix(96))
    }

    public static func mergePlayedTracksMeta(
        existing: [JellyfinTrack],
        incoming: [JellyfinTrack]
    ) -> [JellyfinTrack] {
        var seen = Set<String>()
        var result: [JellyfinTrack] = []
        for track in incoming where !track.id.trimmed.isEmpty && !track.isChartPreview {
            if seen.insert(track.id).inserted {
                result.append(track)
                if result.count >= maxPlayedTracksMeta { return result }
            }
        }
        for track in existing where !track.id.trimmed.isEmpty && !track.isChartPreview {
            if seen.insert(track.id).inserted {
                result.append(track)
                if result.count >= maxPlayedTracksMeta { return result }
            }
        }
        return result
    }

    public static func encodeSnapshot(_ snapshot: OfflineMusicCatalogSnapshot) -> Data? {
        try? JSONEncoder().encode(snapshot)
    }

    public static func decodeSnapshot(_ data: Data) -> OfflineMusicCatalogSnapshot? {
        try? JSONDecoder().decode(OfflineMusicCatalogSnapshot.self, from: data)
    }

    private struct CompactCue: Codable {
        var s: Int64
        var e: Int64
        var t: String
    }

    public static func encodeLyrics(_ cues: [SubtitleCue]) -> Data? {
        let compact = cues.map { CompactCue(s: $0.startMs, e: $0.endMs, t: $0.text) }
        return try? JSONEncoder().encode(compact)
    }

    public static func decodeLyrics(_ data: Data) -> [SubtitleCue] {
        guard let compact = try? JSONDecoder().decode([CompactCue].self, from: data) else { return [] }
        return compact.filter { !$0.t.trimmed.isEmpty }.map { SubtitleCue(startMs: $0.s, endMs: $0.e, text: $0.t) }
    }
}
