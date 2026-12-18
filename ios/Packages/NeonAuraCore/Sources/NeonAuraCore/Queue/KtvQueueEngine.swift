import Foundation

public struct KtvQueueEngine: Sendable {
    public var items: [QueueItemEntity]
    public var singerStats: [SingerSongStatEntity]
    public var fairRoundRobinEnabled: Bool { didSet { recomputeRounds() } }
    public init(items: [QueueItemEntity] = [], singerStats: [SingerSongStatEntity] = [], fairRoundRobinEnabled: Bool = true) {
        self.items = items; self.singerStats = singerStats; self.fairRoundRobinEnabled = fairRoundRobinEnabled
        recomputeRounds()
    }
    public var activeQueue: [QueueItemEntity] {
        items.filter { $0.status != QueueItemStatus.COMPLETED.rawValue }.sorted {
            if ($0.status == "PLAYING") != ($1.status == "PLAYING") { return $0.status == "PLAYING" }
            if $0.isPinned != $1.isPinned { return $0.isPinned }
            if $0.roundIndex != $1.roundIndex { return $0.roundIndex < $1.roundIndex }
            if $0.createdAt != $1.createdAt { return $0.createdAt < $1.createdAt }
            return $0.id < $1.id
        }
    }
    @discardableResult public mutating func enqueue(_ item: QueueItemEntity) -> QueueItemEntity {
        var row = item
        row.id = (items.map(\.id).max() ?? 0) + 1
        row.orderedBy = String(row.orderedBy.trimmed.prefix(24)); if row.orderedBy.isEmpty { row.orderedBy = "房主" }
        items.append(row)
        let key = MediaFileParser.normalizeSongKey(title: row.title, artist: row.artist)
        if let i = singerStats.firstIndex(where: { $0.username == row.orderedBy && $0.normalizedKey == key }) {
            singerStats[i].singCount += 1; singerStats[i].lastSungAt = Date.nowMilliseconds
            singerStats[i].lastRemotePath = row.remotePath; singerStats[i].lastServerId = row.serverId
        } else {
            singerStats.append(SingerSongStatEntity(id: (singerStats.map(\.id).max() ?? 0) + 1, username: row.orderedBy, normalizedKey: key, title: row.title, artist: row.artist, lastRemotePath: row.remotePath, lastServerId: row.serverId))
        }
        recomputeRounds()
        return items.first { $0.id == row.id }!
    }
    public mutating func recomputeRounds() {
        var counts: [String: Int] = [:]
        // Played and playing entries still consume their singer's turn. Re-numbering only
        // WAITING entries after every cut lets the first singer jump ahead repeatedly.
        let indices = items.indices.sorted { items[$0].createdAt == items[$1].createdAt ? items[$0].id < items[$1].id : items[$0].createdAt < items[$1].createdAt }
        for i in indices {
            if items[i].isPinned { items[i].roundIndex = 0 }
            else if fairRoundRobinEnabled {
                let key = items[i].orderedBy.trimmed.lowercased(); counts[key, default: 0] += 1
                items[i].roundIndex = counts[key]!
            } else { items[i].roundIndex = 1 }
        }
    }
    public mutating func pin(id: Int64) { if let i = items.firstIndex(where: { $0.id == id }) { items[i].isPinned = true }; recomputeRounds() }
    public mutating func remove(id: Int64) { items.removeAll { $0.id == id }; recomputeRounds() }
    public mutating func clear() { items.removeAll { $0.status != "COMPLETED" } }
    public mutating func markPlaying(id: Int64) {
        for i in items.indices { if items[i].id == id { items[i].status = "PLAYING" } else if items[i].status == "PLAYING" { items[i].status = "COMPLETED" } }
        recomputeRounds()
    }
    @discardableResult public mutating func advance() -> QueueItemEntity? {
        if let current = activeQueue.first, let i = items.firstIndex(where: { $0.id == current.id }) { items[i].status = "COMPLETED" }
        recomputeRounds(); return activeQueue.first
    }
    public var singerSummaries: [SingerSummary] {
        Dictionary(grouping: singerStats, by: \.username).map { name, stats in SingerSummary(username: name, totalSings: stats.reduce(0) { $0 + $1.singCount }, distinctSongs: stats.count, lastSungAt: stats.map(\.lastSungAt).max() ?? 0) }.sorted { $0.totalSings > $1.totalSings }
    }
}
