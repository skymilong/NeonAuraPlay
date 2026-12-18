import Foundation

public actor OfflineCacheManager {
    private let database: NeonAuraDatabase, client: OpenListWebDavClient, root: URL
    private var pending: [(CachedSongEntity, MediaServerEntity)] = []
    private var runner: Task<Void, Never>?
    private var activeID: Int64?
    public var onUpdate: (@Sendable () async -> Void)?
    public init(database: NeonAuraDatabase, client: OpenListWebDavClient, root: URL) { self.database = database; self.client = client; self.root = root }
    public func setUpdateHandler(_ handler: @escaping @Sendable () async -> Void) { onUpdate = handler }
    public func enqueue(_ song: CachedSongEntity, server: MediaServerEntity) async throws {
        guard song.downloadStatus != "COMPLETED", activeID != song.id, !pending.contains(where: { $0.0.id == song.id }) else { return }
        try await database.transaction { state in if let i = state.cachedSongs.firstIndex(where: { $0.id == song.id }) { state.cachedSongs[i].downloadStatus = "QUEUED"; state.cachedSongs[i].errorMessage = nil } }
        pending.append((song, server))
        if runner == nil { runner = Task { await self.run() } }
        await onUpdate?()
    }
    private func run() async {
        while !pending.isEmpty && !Task.isCancelled {
            let (song, server) = pending.removeFirst(); activeID = song.id
            do {
                try await database.transaction { state in if let i = state.cachedSongs.firstIndex(where: { $0.id == song.id }) { state.cachedSongs[i].downloadStatus = "DOWNLOADING" } }
                let ext = (song.fileName as NSString).pathExtension.lowercased(), target = root.appendingPathComponent("\(song.id).\(ext.isEmpty ? "mp4" : ext)")
                let url = try await client.downloadFile(server: server, remotePath: song.remotePath, target: target, allowedRoot: root) { [weak self] progress, downloaded, _, speed in
                    guard let self else { return }
                    try? await self.database.transaction { state in if let i = state.cachedSongs.firstIndex(where: { $0.id == song.id }) { state.cachedSongs[i].downloadProgress = progress; state.cachedSongs[i].downloadedBytes = downloaded; state.cachedSongs[i].downloadSpeedBytesPerSec = speed } }
                    await self.notify()
                }
                try await database.transaction { state in if let i = state.cachedSongs.firstIndex(where: { $0.id == song.id }) { state.cachedSongs[i].localVideoPath = url.path; state.cachedSongs[i].downloadStatus = "COMPLETED"; state.cachedSongs[i].downloadProgress = 100; state.cachedSongs[i].downloadSpeedBytesPerSec = 0 } }
            } catch {
                try? await database.transaction { state in if let i = state.cachedSongs.firstIndex(where: { $0.id == song.id }) { state.cachedSongs[i].downloadStatus = "FAILED"; state.cachedSongs[i].errorMessage = error.localizedDescription; state.cachedSongs[i].downloadSpeedBytesPerSec = 0 } }
            }
            activeID = nil; await onUpdate?()
        }
        runner = nil
    }
    private func notify() async { await onUpdate?() }
    public func storageSizeBytes() -> Int64 {
        guard let files = FileManager.default.enumerator(at: root, includingPropertiesForKeys: [.fileSizeKey, .isRegularFileKey]) else { return 0 }
        return files.compactMap { $0 as? URL }.reduce(0) { total, file in total + Int64((try? file.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0) }
    }
    public func deleteCache(songId: Int64) async throws {
        guard activeID != songId else { throw NeonError.invalid("请等待下载完成再删除") }; pending.removeAll { $0.0.id == songId }
        let song = await database.snapshot().cachedSongs.first { $0.id == songId }
        let files = (try? FileManager.default.contentsOfDirectory(at: root, includingPropertiesForKeys: nil)) ?? []
        let taskPaths = files.filter { $0.lastPathComponent.hasPrefix("\(songId).") }.map(\.path)
        for path in [song?.localVideoPath, song?.localSubtitlePath].compactMap({ $0 }) + taskPaths {
            let file = URL(fileURLWithPath: path).resolvingSymlinksInPath()
            if file.path.hasPrefix(root.resolvingSymlinksInPath().path + "/") && FileManager.default.fileExists(atPath: file.path) { try FileManager.default.removeItem(at: file) }
        }
        try await database.transaction { state in if let i = state.cachedSongs.firstIndex(where: { $0.id == songId }) { state.cachedSongs[i].localVideoPath = nil; state.cachedSongs[i].localSubtitlePath = nil; state.cachedSongs[i].downloadStatus = "NOT_CACHED"; state.cachedSongs[i].downloadProgress = 0; state.cachedSongs[i].downloadedBytes = 0 } }
        await onUpdate?()
    }
    public func cancelAll() async {
        let task = runner
        task?.cancel()
        pending.removeAll()
        await task?.value
    }
}
