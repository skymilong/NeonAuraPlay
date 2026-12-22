import Foundation

public struct AudioStreamCacheStats: Equatable, Sendable {
    public var usedBytes: Int64
    public var maxBytes: Int64
    public var fullyCachedTrackIds: Set<String>
    public var partialCachedCount: Int
    public var perTrackBytes: [String: Int64]

    public init(
        usedBytes: Int64 = 0,
        maxBytes: Int64 = 2048 * 1024 * 1024,
        fullyCachedTrackIds: Set<String> = [],
        partialCachedCount: Int = 0,
        perTrackBytes: [String: Int64] = [:]
    ) {
        self.usedBytes = usedBytes
        self.maxBytes = maxBytes
        self.fullyCachedTrackIds = fullyCachedTrackIds
        self.partialCachedCount = partialCachedCount
        self.perTrackBytes = perTrackBytes
    }
}

/// Native iOS/iPadOS stream-and-cache local audio storage keyed by stable Jellyfin `itemId`
/// (independent of login token / stream query parameters) with automatic LRU eviction.
public final class AudioStreamCacheManager: @unchecked Sendable {
    private static let audioFileExtension = "audio"
    private static let partialFileExtension = "part"
    private static let indexFileName = "track_id_index.json"

    private let cacheDir: URL
    private let indexURL: URL
    private let fm = FileManager.default
    private let lock = NSLock()
    private let session: URLSession

    private var maxBytes: Int64
    private var inFlightDownloads: [String: URLSessionDownloadTask] = [:]
    /// Maps sanitized filename stem -> original Jellyfin itemId
    private var keyToTrackId: [String: String] = [:]

    public var onCacheStatusChanged: (@Sendable () -> Void)?

    public init(rootDirectory: URL, maxMb: Int = 2048, session: URLSession = .shared) {
        self.cacheDir = rootDirectory.appendingPathComponent("music_audio_cache", isDirectory: true)
        self.indexURL = cacheDir.appendingPathComponent(Self.indexFileName)
        self.maxBytes = Int64(min(16384, max(256, maxMb))) * 1024 * 1024
        self.session = session
        loadIndexUnlocked()
    }

    public static func sanitizeKey(_ trackId: String) -> String {
        let clean = trackId.trimmed.replacingRegex("[^a-zA-Z0-9._-]", with: "_")
        return String(clean.prefix(96))
    }

    private func fileURL(forKey key: String, ext: String) -> URL {
        cacheDir.appendingPathComponent("\(key).\(ext)")
    }

    private func loadIndexUnlocked() {
        guard fm.fileExists(atPath: indexURL.path),
              let data = try? Data(contentsOf: indexURL),
              let map = try? JSONDecoder().decode([String: String].self, from: data) else {
            return
        }
        keyToTrackId = map
    }

    private func saveIndexUnlocked() {
        try? fm.createDirectory(at: cacheDir, withIntermediateDirectories: true)
        if let data = try? JSONEncoder().encode(keyToTrackId) {
            try? data.write(to: indexURL, options: .atomic)
        }
    }

    /// Returns the local cached file URL if the track is completely cached on disk,
    /// touching its modification date for LRU recency tracking.
    public func localFileURL(forTrackId trackId: String) -> URL? {
        let cleanId = trackId.trimmed
        guard !cleanId.isEmpty else { return nil }
        let key = Self.sanitizeKey(cleanId)
        guard !key.isEmpty else { return nil }
        lock.lock()
        defer { lock.unlock() }
        let target = fileURL(forKey: key, ext: Self.audioFileExtension)
        guard fm.fileExists(atPath: target.path) else { return nil }
        let attrs = try? fm.attributesOfItem(atPath: target.path)
        let size = (attrs?[.size] as? NSNumber)?.int64Value ?? 0
        guard size > 0 else {
            try? fm.removeItem(at: target)
            return nil
        }
        // Touch mtime for LRU tracking
        try? fm.setAttributes([.modificationDate: Date()], ofItemAtPath: target.path)
        if keyToTrackId[key] == nil {
            keyToTrackId[key] = cleanId
            saveIndexUnlocked()
        }
        return target
    }

    public func isFullyCached(trackId: String) -> Bool {
        localFileURL(forTrackId: trackId) != nil
    }

    /// Directly stores bytes for a track (also used by unit tests and offline pre-warming).
    @discardableResult
    public func storeCachedData(trackId: String, data: Data) -> Int64 {
        let cleanId = trackId.trimmed
        let key = Self.sanitizeKey(cleanId)
        guard !cleanId.isEmpty, !key.isEmpty, !data.isEmpty else { return 0 }
        lock.lock()
        try? fm.createDirectory(at: cacheDir, withIntermediateDirectories: true)
        let dest = fileURL(forKey: key, ext: Self.audioFileExtension)
        do {
            try data.write(to: dest, options: .atomic)
            keyToTrackId[key] = cleanId
            saveIndexUnlocked()
            _ = evictIfNeededUnlocked()
        } catch {
            lock.unlock()
            return 0
        }
        let callback = onCacheStatusChanged
        lock.unlock()
        callback?()
        return Int64(data.count)
    }

    /// Starts a non-blocking background download of the Jellyfin audio stream while AVPlayer streams it.
    /// Safe to call repeatedly; deduplicates per `trackId`.
    public func cacheTrackInBackground(trackId: String, streamURL: URL, headers: [String: String]) {
        let cleanId = trackId.trimmed
        let key = Self.sanitizeKey(cleanId)
        guard !cleanId.isEmpty, !key.isEmpty, !streamURL.isFileURL else { return }

        lock.lock()
        let dest = fileURL(forKey: key, ext: Self.audioFileExtension)
        if fm.fileExists(atPath: dest.path) || inFlightDownloads[cleanId] != nil {
            lock.unlock()
            return
        }
        try? fm.createDirectory(at: cacheDir, withIntermediateDirectories: true)

        var req = URLRequest(url: streamURL)
        req.httpMethod = "GET"
        for (k, v) in headers { req.setValue(v, forHTTPHeaderField: k) }

        let task = session.downloadTask(with: req) { [weak self] tempURL, response, error in
            guard let self else { return }
            self.lock.lock()
            self.inFlightDownloads.removeValue(forKey: cleanId)
            guard error == nil,
                  let tempURL,
                  let http = response as? HTTPURLResponse,
                  (200..<300).contains(http.statusCode) else {
                self.lock.unlock()
                return
            }
            let partURL = self.fileURL(forKey: key, ext: Self.partialFileExtension)
            let finalURL = self.fileURL(forKey: key, ext: Self.audioFileExtension)
            var saved = false
            do {
                try self.fm.createDirectory(at: self.cacheDir, withIntermediateDirectories: true)
                if self.fm.fileExists(atPath: partURL.path) { try? self.fm.removeItem(at: partURL) }
                try self.fm.moveItem(at: tempURL, to: partURL)
                let size = ((try? self.fm.attributesOfItem(atPath: partURL.path))?[.size] as? NSNumber)?.int64Value ?? 0
                if size > 1024 {
                    if self.fm.fileExists(atPath: finalURL.path) { try? self.fm.removeItem(at: finalURL) }
                    try self.fm.moveItem(at: partURL, to: finalURL)
                    self.keyToTrackId[key] = cleanId
                    self.saveIndexUnlocked()
                    _ = self.evictIfNeededUnlocked()
                    saved = true
                } else {
                    try? self.fm.removeItem(at: partURL)
                }
            } catch {
                try? self.fm.removeItem(at: partURL)
            }
            let callback = self.onCacheStatusChanged
            self.lock.unlock()
            if saved {
                callback?()
            }
        }
        inFlightDownloads[cleanId] = task
        lock.unlock()
        task.resume()
    }

    public func inspectStats(maxBytesOverride: Int64? = nil) -> AudioStreamCacheStats {
        lock.lock()
        defer { lock.unlock() }
        if let override = maxBytesOverride, override > 0 {
            maxBytes = override
        }
        guard let files = try? fm.contentsOfDirectory(
            at: cacheDir,
            includingPropertiesForKeys: [.fileSizeKey, .isRegularFileKey],
            options: .skipsHiddenFiles
        ) else {
            return AudioStreamCacheStats(maxBytes: maxBytes)
        }
        var totalUsed: Int64 = 0
        var fullIds = Set<String>()
        var partialCount = 0
        var perTrack: [String: Int64] = [:]

        for url in files {
            guard (try? url.resourceValues(forKeys: [.isRegularFileKey]).isRegularFile) == true else { continue }
            let ext = url.pathExtension.lowercased()
            let size = Int64(max(0, (try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0))
            if ext == Self.audioFileExtension && size > 0 {
                let stem = url.deletingPathExtension().lastPathComponent
                let trackId = keyToTrackId[stem] ?? stem
                totalUsed += size
                fullIds.insert(trackId)
                perTrack[trackId] = size
            } else if ext == Self.partialFileExtension {
                totalUsed += size
                partialCount += 1
            }
        }
        partialCount += inFlightDownloads.count
        return AudioStreamCacheStats(
            usedBytes: totalUsed,
            maxBytes: maxBytes,
            fullyCachedTrackIds: fullIds,
            partialCachedCount: partialCount,
            perTrackBytes: perTrack
        )
    }

    @discardableResult
    public func updateMaxBytes(_ newMaxBytes: Int64) -> Int64 {
        lock.lock()
        defer { lock.unlock() }
        maxBytes = max(1, newMaxBytes)
        return evictIfNeededUnlocked()
    }

    @discardableResult
    public func removeTrack(trackId: String) -> Int64 {
        let cleanId = trackId.trimmed
        let key = Self.sanitizeKey(cleanId)
        guard !key.isEmpty else { return 0 }
        lock.lock()
        defer { lock.unlock() }
        inFlightDownloads.removeValue(forKey: cleanId)?.cancel()
        var freed: Int64 = 0
        for ext in [Self.audioFileExtension, Self.partialFileExtension] {
            let url = fileURL(forKey: key, ext: ext)
            if let sz = ((try? fm.attributesOfItem(atPath: url.path))?[.size] as? NSNumber)?.int64Value {
                freed += max(0, sz)
            }
            try? fm.removeItem(at: url)
        }
        keyToTrackId.removeValue(forKey: key)
        saveIndexUnlocked()
        return freed
    }

    @discardableResult
    public func clearAll() -> Int64 {
        lock.lock()
        defer { lock.unlock() }
        for task in inFlightDownloads.values { task.cancel() }
        inFlightDownloads.removeAll()
        var freed: Int64 = 0
        if let files = try? fm.contentsOfDirectory(at: cacheDir, includingPropertiesForKeys: [.fileSizeKey, .isRegularFileKey]) {
            for url in files {
                if let sz = (try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize) {
                    freed += Int64(max(0, sz))
                }
                try? fm.removeItem(at: url)
            }
        }
        keyToTrackId.removeAll()
        return freed
    }

    @discardableResult
    private func evictIfNeededUnlocked() -> Int64 {
        guard let files = try? fm.contentsOfDirectory(
            at: cacheDir,
            includingPropertiesForKeys: [.fileSizeKey, .contentModificationDateKey, .isRegularFileKey],
            options: .skipsHiddenFiles
        ) else {
            return 0
        }
        struct Entry {
            let url: URL
            let stem: String
            let size: Int64
            let mtime: Date
        }
        var entries: [Entry] = []
        var total: Int64 = 0
        for url in files where url.pathExtension.lowercased() == Self.audioFileExtension {
            guard let vals = try? url.resourceValues(forKeys: [.fileSizeKey, .contentModificationDateKey, .isRegularFileKey]),
                  vals.isRegularFile == true else { continue }
            let sz = Int64(max(0, vals.fileSize ?? 0))
            total += sz
            entries.append(Entry(
                url: url,
                stem: url.deletingPathExtension().lastPathComponent,
                size: sz,
                mtime: vals.contentModificationDate ?? .distantPast
            ))
        }
        guard total > maxBytes else { return 0 }
        entries.sort { $0.mtime < $1.mtime }
        var freed: Int64 = 0
        for entry in entries where total > maxBytes {
            try? fm.removeItem(at: entry.url)
            keyToTrackId.removeValue(forKey: entry.stem)
            total -= entry.size
            freed += entry.size
        }
        if freed > 0 {
            saveIndexUnlocked()
        }
        return freed
    }
}
