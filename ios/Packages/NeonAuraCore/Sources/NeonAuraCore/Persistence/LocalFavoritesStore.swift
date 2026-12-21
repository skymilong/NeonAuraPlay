import Foundation

public struct AccountFavoritesBucket: Codable, Equatable, Sendable {
    public var tracks: [JellyfinTrack]
    public var pendingAdd: [String]
    public var pendingRemove: [String]
    public var serverConfirmed: [String]

    public init(
        tracks: [JellyfinTrack] = [],
        pendingAdd: [String] = [],
        pendingRemove: [String] = [],
        serverConfirmed: [String] = []
    ) {
        self.tracks = tracks
        self.pendingAdd = pendingAdd
        self.pendingRemove = pendingRemove
        self.serverConfirmed = serverConfirmed
    }

    enum CodingKeys: String, CodingKey { case tracks, pendingAdd, pendingRemove, serverConfirmed }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        tracks = try c.decodeIfPresent([JellyfinTrack].self, forKey: .tracks) ?? []
        pendingAdd = try c.decodeIfPresent([String].self, forKey: .pendingAdd) ?? []
        pendingRemove = try c.decodeIfPresent([String].self, forKey: .pendingRemove) ?? []
        serverConfirmed = try c.decodeIfPresent([String].self, forKey: .serverConfirmed) ?? []
    }
}

public struct LocalFavoritesEnvelope: Codable, Equatable, Sendable {
    public var version: Int
    public var accounts: [String: AccountFavoritesBucket]

    public init(version: Int = 2, accounts: [String: AccountFavoritesBucket] = [:]) {
        self.version = version
        self.accounts = accounts
    }
}

/// Durable per-account local favorites cache + pending server sync queue.
/// Survives app restarts, account-key transitions (username -> resolved userId),
/// reverse-proxy quirks, and transient or empty Jellyfin IsFavorite responses.
public enum LocalFavoritesStore {
    public static func accountKey(for config: JellyfinConfig) -> String {
        let base = config.serverUrl.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/")).lowercased()
        let identity = (config.userId.trimmed.isEmpty ? config.username : config.userId).trimmed.lowercased()
        return "\(base)|\(identity)"
    }

    /// Returns all candidate keys for the same Jellyfin account (canonical key first,
    /// followed by legacy userId / username / displayName keys on the same server) so
    /// favorites saved before userId resolution are never orphaned.
    public static func accountKeyAliases(for config: JellyfinConfig) -> [String] {
        let server = config.serverUrl.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/")).lowercased()
        guard !server.isEmpty else { return [] }
        var keys: [String] = []
        var seen: Set<String> = []
        func append(_ key: String) {
            guard !key.isEmpty, seen.insert(key).inserted else { return }
            keys.append(key)
        }
        append(accountKey(for: config))
        let uid = config.userId.trimmed.lowercased()
        let uname = config.username.trimmed.lowercased()
        let dname = config.displayName.trimmed.lowercased()
        if !uid.isEmpty { append("\(server)|\(uid)") }
        if !uname.isEmpty { append("\(server)|\(uname)") }
        if !dname.isEmpty { append("\(server)|\(dname)") }
        return keys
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
        sanitized.version = 2
        for (key, bucket) in sanitized.accounts {
            var copy = bucket
            copy.tracks = bucket.tracks.map { sanitizeForPersistence($0) }
            sanitized.accounts[key] = copy
        }
        guard let data = try? JSONEncoder().encode(sanitized),
              let text = String(data: data, encoding: .utf8) else { return "" }
        return text
    }

    private static func resolveMergedBucket(
        in env: inout LocalFavoritesEnvelope,
        canonicalKey: String,
        aliases: [String]
    ) -> AccountFavoritesBucket {
        var candidates: [String] = []
        var seenKey: Set<String> = []
        for k in ([canonicalKey] + aliases) where !k.trimmed.isEmpty {
            if seenKey.insert(k).inserted { candidates.append(k) }
        }
        let matched = candidates.compactMap { k -> (String, AccountFavoritesBucket)? in
            guard let b = env.accounts[k] else { return nil }
            return (k, b)
        }
        guard !matched.isEmpty else { return AccountFavoritesBucket() }
        if matched.count == 1 && matched[0].0 == canonicalKey {
            return matched[0].1
        }
        var mergedTracks: [JellyfinTrack] = []
        var seenTrackIds: Set<String> = []
        var mergedPendingAdd: [String] = []
        var seenAdd: Set<String> = []
        var mergedPendingRemove: [String] = []
        var seenRemove: Set<String> = []
        var mergedConfirmed: [String] = []
        var seenConfirmed: Set<String> = []

        for (_, bucket) in matched {
            for t in bucket.tracks where seenTrackIds.insert(t.id).inserted {
                mergedTracks.append(t)
            }
            for id in bucket.pendingAdd where seenAdd.insert(id).inserted {
                mergedPendingAdd.append(id)
            }
            for id in bucket.pendingRemove where seenRemove.insert(id).inserted {
                mergedPendingRemove.append(id)
            }
            for id in bucket.serverConfirmed where seenConfirmed.insert(id).inserted {
                mergedConfirmed.append(id)
            }
        }
        // Pending add wins over pending remove on alias collision
        mergedPendingRemove.removeAll { seenAdd.contains($0) }
        let removeSet = Set(mergedPendingRemove)
        let merged = AccountFavoritesBucket(
            tracks: mergedTracks.filter { !removeSet.contains($0.id) },
            pendingAdd: mergedPendingAdd,
            pendingRemove: mergedPendingRemove,
            serverConfirmed: mergedConfirmed
        )
        for alias in aliases where alias != canonicalKey {
            env.accounts.removeValue(forKey: alias)
        }
        env.accounts[canonicalKey] = merged
        return merged
    }

    public static func bucket(
        in rawJson: String,
        accountKey: String,
        aliases: [String] = []
    ) -> AccountFavoritesBucket {
        var env = decode(rawJson)
        return resolveMergedBucket(in: &env, canonicalKey: accountKey, aliases: aliases)
    }

    public static func bucket(in rawJson: String, config: JellyfinConfig) -> AccountFavoritesBucket {
        let key = accountKey(for: config)
        let aliases = accountKeyAliases(for: config).filter { $0 != key }
        return bucket(in: rawJson, accountKey: key, aliases: aliases)
    }

    public static func recordToggle(
        rawJson: String,
        accountKey: String,
        track: JellyfinTrack,
        favorite: Bool,
        syncedToServer: Bool,
        aliases: [String] = []
    ) -> (json: String, bucket: AccountFavoritesBucket) {
        var env = decode(rawJson)
        var bucket = resolveMergedBucket(in: &env, canonicalKey: accountKey, aliases: aliases)
        if favorite {
            bucket.tracks.removeAll { $0.id == track.id }
            bucket.tracks.insert(sanitizeForPersistence(track), at: 0)
            bucket.pendingRemove.removeAll { $0 == track.id }
            if syncedToServer {
                bucket.pendingAdd.removeAll { $0 == track.id }
                // Do NOT add to serverConfirmed until fetchFavoriteTracks actually observes it,
                // so a server query quirk can never silently wipe a newly-favorited song.
            } else if !bucket.pendingAdd.contains(track.id) {
                bucket.pendingAdd.append(track.id)
            }
        } else {
            bucket.tracks.removeAll { $0.id == track.id }
            bucket.pendingAdd.removeAll { $0 == track.id }
            bucket.serverConfirmed.removeAll { $0 == track.id }
            if syncedToServer {
                bucket.pendingRemove.removeAll { $0 == track.id }
            } else if !bucket.pendingRemove.contains(track.id) {
                bucket.pendingRemove.append(track.id)
            }
        }
        env.accounts[accountKey] = bucket
        return (encode(env), bucket)
    }

    public static func clearPendingId(
        rawJson: String,
        accountKey: String,
        trackId: String,
        wasAdd: Bool,
        aliases: [String] = []
    ) -> String {
        var env = decode(rawJson)
        var bucket = resolveMergedBucket(in: &env, canonicalKey: accountKey, aliases: aliases)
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
        rebuildUrls: (JellyfinTrack) -> JellyfinTrack,
        aliases: [String] = []
    ) -> (json: String, mergedTracks: [JellyfinTrack]) {
        var env = decode(rawJson)
        var bucket = resolveMergedBucket(in: &env, canonicalKey: accountKey, aliases: aliases)
        let removeSet = Set(bucket.pendingRemove)

        if serverFetchSucceeded {
            let serverById = Dictionary(uniqueKeysWithValues: serverFavorites.map { ($0.id, $0) })
            let serverIds = Set(serverFavorites.map(\.id))
            let pendingAddSet = Set(bucket.pendingAdd)
            let confirmedSet = Set(bucket.serverConfirmed)

            var merged: [JellyfinTrack] = []
            var seen: Set<String> = []
            var remainingPendingAdd: [String] = []
            var seenPendingAdd: Set<String> = []

            // Keep local favorites that are pending addition OR have not yet been observed in serverFavorites.
            // Drop a local track only if it was previously serverConfirmed and is now absent from serverFavorites.
            for localTrack in bucket.tracks {
                guard !removeSet.contains(localTrack.id) else { continue }
                let keepLocally = pendingAddSet.contains(localTrack.id) || !confirmedSet.contains(localTrack.id)
                guard keepLocally else { continue }
                guard seen.insert(localTrack.id).inserted else { continue }
                if var serverTrack = serverById[localTrack.id] {
                    serverTrack.isFavorite = true
                    merged.append(serverTrack)
                } else {
                    var rebuilt = rebuildUrls(localTrack)
                    rebuilt.isFavorite = true
                    merged.append(rebuilt)
                    if seenPendingAdd.insert(localTrack.id).inserted {
                        remainingPendingAdd.append(localTrack.id)
                    }
                }
            }

            // Defensive: retain pendingAdd IDs not yet returned by server even if track metadata was missing
            for id in bucket.pendingAdd where !serverIds.contains(id) && !removeSet.contains(id) {
                if seenPendingAdd.insert(id).inserted {
                    remainingPendingAdd.append(id)
                }
            }

            for var track in serverFavorites {
                guard !removeSet.contains(track.id), seen.insert(track.id).inserted else { continue }
                track.isFavorite = true
                merged.append(track)
            }

            bucket.pendingAdd = remainingPendingAdd
            bucket.pendingRemove.removeAll { !serverIds.contains($0) }
            bucket.serverConfirmed = serverIds.filter { !removeSet.contains($0) }.sorted()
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
            env.accounts[accountKey] = bucket
            return (encode(env), kept)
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
