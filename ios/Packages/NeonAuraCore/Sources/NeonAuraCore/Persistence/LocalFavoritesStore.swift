import Foundation

public struct AccountFavoritesBucket: Codable, Equatable, Sendable {
    public var tracks: [JellyfinTrack]
    public var pendingAdd: [String]
    public var pendingRemove: [String]

    public init(tracks: [JellyfinTrack] = [], pendingAdd: [String] = [], pendingRemove: [String] = []) {
        self.tracks = tracks
        self.pendingAdd = pendingAdd
        self.pendingRemove = pendingRemove
    }
}

public struct LocalFavoritesEnvelope: Codable, Equatable, Sendable {
    public var version: Int
    public var accounts: [String: AccountFavoritesBucket]

    public init(version: Int = 1, accounts: [String: AccountFavoritesBucket] = [:]) {
        self.version = version
        self.accounts = accounts
    }
}

/// Durable per-account local favorites cache + pending server sync queue.
/// Never persists Jellyfin auth tokens; rebuilds stream/image URLs on hydration.
public enum LocalFavoritesStore {
    public static func accountKey(for config: JellyfinConfig) -> String {
        let base = config.serverUrl.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/")).lowercased()
        let identity = (config.userId.trimmed.isEmpty ? config.username : config.userId).trimmed.lowercased()
        return "\(base)|\(identity)"
    }

    public static func sanitizeForPersistence(_ track: JellyfinTrack) -> JellyfinTrack {
        var copy = track
        copy.authHeader = nil
        copy.isFavorite = true
        return copy
    }

    public static func decode(_ rawJson: String) -> LocalFavoritesEnvelope {
        guard let data = rawJson.trimmed.data(using: .utf8), !data.isEmpty,
              var env = try? JSONDecoder().decode(LocalFavoritesEnvelope.self, from: data) else {
            return LocalFavoritesEnvelope()
        }
        for (key, bucket) in env.accounts {
            var fixed = bucket
            fixed.tracks = bucket.tracks.map { sanitizeForPersistence($0) }
            env.accounts[key] = fixed
        }
        return env
    }

    public static func encode(_ envelope: LocalFavoritesEnvelope) -> String {
        var sanitized = envelope
        for (key, bucket) in sanitized.accounts {
            var copy = bucket
            copy.tracks = bucket.tracks.map { sanitizeForPersistence($0) }
            sanitized.accounts[key] = copy
        }
        guard let data = try? JSONEncoder().encode(sanitized),
              let text = String(data: data, encoding: .utf8) else { return "" }
        return text
    }

    public static func bucket(in rawJson: String, accountKey: String) -> AccountFavoritesBucket {
        decode(rawJson).accounts[accountKey] ?? AccountFavoritesBucket()
    }

    public static func recordToggle(
        rawJson: String,
        accountKey: String,
        track: JellyfinTrack,
        favorite: Bool,
        syncedToServer: Bool
    ) -> (json: String, bucket: AccountFavoritesBucket) {
        var env = decode(rawJson)
        var bucket = env.accounts[accountKey] ?? AccountFavoritesBucket()
        if favorite {
            bucket.tracks.removeAll { $0.id == track.id }
            bucket.tracks.insert(sanitizeForPersistence(track), at: 0)
            bucket.pendingRemove.removeAll { $0 == track.id }
            if syncedToServer {
                bucket.pendingAdd.removeAll { $0 == track.id }
            } else if !bucket.pendingAdd.contains(track.id) {
                bucket.pendingAdd.append(track.id)
            }
        } else {
            bucket.tracks.removeAll { $0.id == track.id }
            bucket.pendingAdd.removeAll { $0 == track.id }
            if syncedToServer {
                bucket.pendingRemove.removeAll { $0 == track.id }
            } else if !bucket.pendingRemove.contains(track.id) {
                bucket.pendingRemove.append(track.id)
            }
        }
        env.accounts[accountKey] = bucket
        return (encode(env), bucket)
    }

    public static func clearPendingId(rawJson: String, accountKey: String, trackId: String, wasAdd: Bool) -> String {
        var env = decode(rawJson)
        var bucket = env.accounts[accountKey] ?? AccountFavoritesBucket()
        if wasAdd {
            bucket.pendingAdd.removeAll { $0 == trackId }
        } else {
            bucket.pendingRemove.removeAll { $0 == trackId }
        }
        env.accounts[accountKey] = bucket
        return encode(env)
    }

    public static func mergeWithServer(
        rawJson: String,
        accountKey: String,
        serverFavorites: [JellyfinTrack],
        serverFetchSucceeded: Bool,
        rebuildUrls: (JellyfinTrack) -> JellyfinTrack
    ) -> (json: String, mergedTracks: [JellyfinTrack]) {
        var env = decode(rawJson)
        var bucket = env.accounts[accountKey] ?? AccountFavoritesBucket()
        let removeSet = Set(bucket.pendingRemove)

        if serverFetchSucceeded {
            let serverById = Dictionary(uniqueKeysWithValues: serverFavorites.map { ($0.id, $0) })
            let localById = Dictionary(uniqueKeysWithValues: bucket.tracks.map { ($0.id, $0) })
            let serverIds = Set(serverFavorites.map(\.id))

            var merged: [JellyfinTrack] = []
            var seen: Set<String> = []

            for id in bucket.pendingAdd {
                guard seen.insert(id).inserted else { continue }
                if var serverTrack = serverById[id] {
                    serverTrack.isFavorite = true
                    merged.append(serverTrack)
                } else if let localTrack = localById[id] {
                    var rebuilt = rebuildUrls(localTrack)
                    rebuilt.isFavorite = true
                    merged.append(rebuilt)
                }
            }
            for var track in serverFavorites {
                guard !removeSet.contains(track.id), seen.insert(track.id).inserted else { continue }
                track.isFavorite = true
                merged.append(track)
            }

            bucket.pendingAdd.removeAll { serverIds.contains($0) }
            bucket.pendingRemove.removeAll { !serverIds.contains($0) }
            bucket.tracks = merged.map { sanitizeForPersistence($0) }
            env.accounts[accountKey] = bucket
            return (encode(env), merged)
        } else {
            let kept = bucket.tracks
                .filter { !removeSet.contains($0.id) }
                .map { track -> JellyfinTrack in
                    var rebuilt = rebuildUrls(track)
                    rebuilt.isFavorite = true
                    return rebuilt
                }
            return (rawJson, kept)
        }
    }
}

public actor LocalFavoritesRepository {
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
