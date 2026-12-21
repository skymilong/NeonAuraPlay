import Foundation

/// Runtime playback snapshot for a single Jellyfin media library (e.g., Music vs Audiobook).
public struct LibraryPlaybackSnapshot: Equatable, Sendable {
    public var queue: [JellyfinTrack]
    public var currentIndex: Int
    public var playMode: MusicPlayMode
    public var playbackSpeed: Double
    public var savedPositionMs: Int64
    public var currentLyrics: [SubtitleCue]
    public var audiobookQueueWindow: AudiobookQueueWindow?

    public init(
        queue: [JellyfinTrack] = [],
        currentIndex: Int = -1,
        playMode: MusicPlayMode = .LOOP_ALL,
        playbackSpeed: Double = 1.0,
        savedPositionMs: Int64 = 0,
        currentLyrics: [SubtitleCue] = [],
        audiobookQueueWindow: AudiobookQueueWindow? = nil
    ) {
        self.queue = queue
        self.currentIndex = currentIndex
        self.playMode = playMode
        self.playbackSpeed = playbackSpeed
        self.savedPositionMs = savedPositionMs
        self.currentLyrics = currentLyrics
        self.audiobookQueueWindow = audiobookQueueWindow
    }
}

/// Pure, unit-testable per-library playback queue isolation store.
/// Ensures each Jellyfin library (Music vs Audiobook) keeps its own independent queue,
/// current track, play mode, playback speed, paused position, and audiobook rolling window.
public struct PerLibraryQueueIsolationStore: Equatable, Sendable {
    public static let allLibrariesKey = "__ALL__"
    private var snapshots: [String: LibraryPlaybackSnapshot] = [:]

    public init() {}

    public static func keyFor(_ libraryId: String?) -> String {
        let clean = libraryId?.trimmed ?? ""
        return clean.isEmpty ? allLibrariesKey : clean
    }

    public mutating func saveSnapshot(libraryId: String?, snapshot: LibraryPlaybackSnapshot) {
        snapshots[Self.keyFor(libraryId)] = snapshot
    }

    public func snapshot(for libraryId: String?) -> LibraryPlaybackSnapshot? {
        snapshots[Self.keyFor(libraryId)]
    }

    public mutating func switchLibrary(
        from outgoingLibraryId: String?,
        to incomingLibraryId: String?,
        outgoingSnapshot: LibraryPlaybackSnapshot
    ) -> LibraryPlaybackSnapshot {
        snapshots[Self.keyFor(outgoingLibraryId)] = outgoingSnapshot
        return snapshots[Self.keyFor(incomingLibraryId)] ?? LibraryPlaybackSnapshot()
    }

    public func exportAllSnapshots() -> [String: LibraryPlaybackSnapshot] {
        snapshots
    }

    public mutating func importAllSnapshots(_ restored: [String: LibraryPlaybackSnapshot]) {
        snapshots = restored
    }

    public mutating func clearAll() {
        snapshots.removeAll()
    }
}

public struct PersistedAudiobookWindow: Codable, Equatable, Sendable {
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

    public init(from window: AudiobookQueueWindow) {
        self.albumId = window.albumId
        self.albumName = window.albumName
        self.totalEpisodes = window.totalEpisodes
        self.windowStartIndex = window.windowStartIndex
        self.windowEndIndex = window.windowEndIndex
    }

    public var asRuntimeWindow: AudiobookQueueWindow {
        AudiobookQueueWindow(
            albumId: albumId,
            albumName: albumName,
            totalEpisodes: totalEpisodes,
            windowStartIndex: windowStartIndex,
            windowEndIndex: windowEndIndex
        )
    }
}

public struct PersistedLibrarySnapshot: Codable, Equatable, Sendable {
    public var queue: [JellyfinTrack]
    public var currentIndex: Int
    public var playMode: MusicPlayMode
    public var playbackSpeed: Double
    public var savedPositionMs: Int64
    public var audiobookWindow: PersistedAudiobookWindow?

    public init(
        queue: [JellyfinTrack] = [],
        currentIndex: Int = -1,
        playMode: MusicPlayMode = .LOOP_ALL,
        playbackSpeed: Double = 1.0,
        savedPositionMs: Int64 = 0,
        audiobookWindow: PersistedAudiobookWindow? = nil
    ) {
        self.queue = queue
        self.currentIndex = currentIndex
        self.playMode = playMode
        self.playbackSpeed = playbackSpeed
        self.savedPositionMs = savedPositionMs
        self.audiobookWindow = audiobookWindow
    }
}

public struct PersistedAppSessionState: Codable, Equatable, Sendable {
    public var schemaVersion: Int
    public var accountKey: String
    public var selectedTab: AppTab
    public var musicLibrarySectionName: String
    public var selectedMusicLibraryId: String?
    public var videoSourceTab: VideoSourceTab
    public var selectedVideoLibraryId: String?
    public var librarySnapshots: [String: PersistedLibrarySnapshot]
    public var updatedAtMs: Int64

    public init(
        schemaVersion: Int = AppSessionStateStore.schemaVersion,
        accountKey: String = "",
        selectedTab: AppTab = .DISCOVER,
        musicLibrarySectionName: String = MusicLibrarySection.ALBUMS.rawValue,
        selectedMusicLibraryId: String? = nil,
        videoSourceTab: VideoSourceTab = .JELLYFIN,
        selectedVideoLibraryId: String? = nil,
        librarySnapshots: [String: PersistedLibrarySnapshot] = [:],
        updatedAtMs: Int64 = Date.nowMilliseconds
    ) {
        self.schemaVersion = schemaVersion
        self.accountKey = accountKey
        self.selectedTab = selectedTab
        self.musicLibrarySectionName = musicLibrarySectionName
        self.selectedMusicLibraryId = selectedMusicLibraryId
        self.videoSourceTab = videoSourceTab
        self.selectedVideoLibraryId = selectedVideoLibraryId
        self.librarySnapshots = librarySnapshots
        self.updatedAtMs = updatedAtMs
    }
}

/// Pure, unit-testable JSON codec & trimmer for full app session persistence and auto-restore.
/// Persists last active tab, media library section, active music/audiobook/video library,
/// and per-library playback queues (trimmed around currentIndex, never storing auth tokens).
public enum AppSessionStateStore {
    public static let schemaVersion = 1
    public static let maxPersistedQueueItems = 250

    public static func sanitizeTrack(_ track: JellyfinTrack) -> JellyfinTrack {
        var copy = track
        copy.authHeader = nil
        if copy.overview.count > 240 {
            copy.overview = String(copy.overview.prefix(240))
        }
        return copy
    }

    public static func trimQueueForStorage(_ snapshot: PersistedLibrarySnapshot) -> PersistedLibrarySnapshot {
        let queue = snapshot.queue.map(sanitizeTrack)
        let speed = min(3.0, max(0.5, snapshot.playbackSpeed))
        let pos = max(0, snapshot.savedPositionMs)
        guard queue.count > maxPersistedQueueItems else {
            let safeIdx = queue.isEmpty ? -1 : min(max(0, snapshot.currentIndex), queue.count - 1)
            return PersistedLibrarySnapshot(
                queue: queue,
                currentIndex: safeIdx,
                playMode: snapshot.playMode,
                playbackSpeed: speed,
                savedPositionMs: pos,
                audiobookWindow: snapshot.audiobookWindow
            )
        }
        let safeCur = min(max(0, snapshot.currentIndex), queue.count - 1)
        let halfBefore = 50
        let rawStart = max(0, safeCur - halfBefore)
        let end = min(queue.count, rawStart + maxPersistedQueueItems)
        let start = max(0, end - maxPersistedQueueItems)
        let trimmed = Array(queue[start..<end])
        let adjustedIdx = max(0, min(trimmed.count - 1, safeCur - start))
        let adjustedWindow = snapshot.audiobookWindow.map { w in
            PersistedAudiobookWindow(
                albumId: w.albumId,
                albumName: w.albumName,
                totalEpisodes: w.totalEpisodes,
                windowStartIndex: w.windowStartIndex + start,
                windowEndIndex: w.windowStartIndex + end
            )
        }
        return PersistedLibrarySnapshot(
            queue: trimmed,
            currentIndex: adjustedIdx,
            playMode: snapshot.playMode,
            playbackSpeed: speed,
            savedPositionMs: pos,
            audiobookWindow: adjustedWindow
        )
    }

    public static func encode(_ state: PersistedAppSessionState) -> String {
        var clean = state
        clean.schemaVersion = schemaVersion
        var trimmedSnapshots: [String: PersistedLibrarySnapshot] = [:]
        for (key, snap) in state.librarySnapshots {
            guard !snap.queue.isEmpty || snap.savedPositionMs > 0 else { continue }
            trimmedSnapshots[key] = trimQueueForStorage(snap)
        }
        clean.librarySnapshots = trimmedSnapshots
        guard let data = try? JSONEncoder().encode(clean),
              let text = String(data: data, encoding: .utf8) else { return "" }
        return text
    }

    public static func decode(_ rawJson: String?) -> PersistedAppSessionState? {
        guard let rawJson,
              let data = rawJson.trimmed.data(using: .utf8),
              !data.isEmpty,
              var state = try? JSONDecoder().decode(PersistedAppSessionState.self, from: data) else {
            return nil
        }
        guard state.schemaVersion == schemaVersion else { return nil }
        if state.selectedTab == .AI_AGENT || state.selectedTab == .QUEUE {
            state.selectedTab = .DISCOVER
        }
        var sanitized: [String: PersistedLibrarySnapshot] = [:]
        for (key, snap) in state.librarySnapshots {
            var copy = snap
            copy.playbackSpeed = min(3.0, max(0.5, snap.playbackSpeed))
            copy.savedPositionMs = max(0, snap.savedPositionMs)
            copy.currentIndex = snap.queue.isEmpty ? -1 : min(max(0, snap.currentIndex), snap.queue.count - 1)
            sanitized[key] = copy
        }
        state.librarySnapshots = sanitized
        return state
    }

    public static func matchesAccount(savedAccountKey: String, config: JellyfinConfig) -> Bool {
        let saved = savedAccountKey.trimmed.lowercased()
        guard !saved.isEmpty, config.isConfigured else { return false }
        return LocalFavoritesStore.accountKeyAliases(for: config).contains { $0.lowercased() == saved }
    }
}

public actor AppSessionRepository {
    private let url: URL
    private var rawJson: String

    public init(url: URL) {
        self.url = url
        self.rawJson = (try? String(contentsOf: url, encoding: .utf8)) ?? ""
    }

    public func currentJson() -> String { rawJson }

    public func saveJson(_ json: String) throws {
        try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        try Data(json.utf8).write(to: url, options: .atomic)
        try FileManager.default.setAttributes([.posixPermissions: 0o600], ofItemAtPath: url.path)
        rawJson = json
    }
}
