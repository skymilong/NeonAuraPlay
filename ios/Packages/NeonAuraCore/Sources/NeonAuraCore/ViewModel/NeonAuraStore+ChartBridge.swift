import Foundation

// MARK: - Chart Import Tasks Persistence Codec (v1.0.9)

public enum ChartImportTasksCodec {
    public static let maxTasks = 80

    public static func encode(_ tasks: [ChartImportTaskItem]) -> String {
        let capped = Array(tasks.prefix(maxTasks))
        guard let data = try? JSONEncoder().encode(capped),
              let text = String(data: data, encoding: .utf8) else {
            return "[]"
        }
        return text
    }

    public static func decode(_ rawJson: String?) -> [ChartImportTaskItem] {
        guard let raw = rawJson?.trimmed, !raw.isEmpty,
              let data = raw.data(using: .utf8),
              let decoded = try? JSONDecoder().decode([ChartImportTaskItem].self, from: data) else {
            return []
        }
        return decoded.prefix(maxTasks).compactMap { item in
            let tid = item.taskId.trimmed
            let title = item.title.trimmed
            guard !tid.isEmpty, !title.isEmpty else { return nil }
            var copy = item
            copy.taskId = tid
            copy.title = title
            copy.artist = item.artist.trimmed.isEmpty ? "未知歌手" : item.artist.trimmed
            if let jfId = item.jellyfinItemId?.trimmed, !jfId.isEmpty, item.status != .FAILED && item.status != .CANCELED {
                copy.jellyfinItemId = jfId
                copy.status = .DONE
            }
            return copy
        }
    }
}

// MARK: - Jellyfin Live Match Helper for Completed Imports Without ID (v1.0.9 / v1.0.10)

public enum ChartTrackMatchHelper {
    private static func normalizeTitle(_ raw: String) -> String {
        raw.lowercased().replacingRegex("[^\\p{L}\\p{N}]")
    }

    private static func normalizeBaseTitle(_ raw: String) -> String {
        let stripped = raw
            .replacingRegex("(?i)[（(][^）)]*(?:live|版|remix|feat|ft\\.|伴奏|纯音乐|dj)[^）)]*[)）]")
            .replacingRegex("(?i)\\s*-\\s*(?:live|remix).*$")
        let normalized = normalizeTitle(stripped)
        return normalized.isEmpty ? normalizeTitle(raw) : normalized
    }

    private static func extractArtistTokens(_ raw: String) -> [String] {
        raw.components(separatedBy: CharacterSet(charactersIn: "/,、&×;，"))
            .map {
                $0.trimmed.lowercased()
                    .replacingOccurrences(of: "未知歌手", with: "")
                    .replacingRegex("[^\\p{L}\\p{N}]")
            }
            .filter { !$0.isEmpty }
    }

    private static let djRegex = try? NSRegularExpression(pattern: "(?<![a-z])dj(?![a-z])", options: [])

    private static func extractVariantMarkers(_ raw: String) -> Set<String> {
        let lower = raw.lowercased()
        var markers = Set<String>()
        if lower.contains("live") || lower.contains("现场") { markers.insert("live") }
        let nsRange = NSRange(lower.startIndex..<lower.endIndex, in: lower)
        let hasDj = djRegex?.firstMatch(in: lower, options: [], range: nsRange) != nil
        if lower.contains("remix") || hasDj { markers.insert("remix") }
        if lower.contains("伴奏") || lower.contains("纯音乐") || lower.contains("instrumental") || lower.contains("inst.") {
            markers.insert("instrumental")
        }
        if lower.contains("acoustic") || lower.contains("不插电") { markers.insert("acoustic") }
        if lower.contains("翻唱") || lower.contains("cover") { markers.insert("cover") }
        if lower.contains("demo") { markers.insert("demo") }
        return markers
    }

    private static func containsCjk(_ text: String) -> Bool {
        text.unicodeScalars.contains { scalar in
            let v = scalar.value
            return (0x4E00...0x9FFF).contains(v)
                || (0x3400...0x4DBF).contains(v)
                || (0x3040...0x30FF).contains(v)
                || (0xAC00...0xD7AF).contains(v)
        }
    }

    private static func artistMatchScore(targetArtist: String, candidateArtist: String) -> Int {
        let targetArtists = extractArtistTokens(targetArtist)
        let candArtists = extractArtistTokens(candidateArtist)
        guard !targetArtists.isEmpty, !candArtists.isEmpty else { return 0 }
        if targetArtists.contains(where: { ta in candArtists.contains(where: { $0 == ta }) }) {
            return 40
        }
        if targetArtists.contains(where: { ta in
            candArtists.contains(where: { ca in
                min(ta.count, ca.count) >= 2 && (ca.contains(ta) || ta.contains(ca))
            })
        }) {
            return 30
        }
        return 0
    }

    /// Detects an obvious artist conflict between an external search result and a local Jellyfin track
    /// when both artist strings share the same script (e.g. both Chinese or both Latin), preventing
    /// false "已入库·无损" matches for same-title covers or different artists while still allowing
    /// cross-script aliases (e.g. "周杰伦" vs "Jay Chou").
    public static func isServerMatchArtistConflict(externalArtist: String, localArtist: String) -> Bool {
        let extTokens = extractArtistTokens(externalArtist)
        let locTokens = extractArtistTokens(localArtist)
        guard !extTokens.isEmpty, !locTokens.isEmpty else { return false }
        let extCjk = containsCjk(externalArtist)
        let locCjk = containsCjk(localArtist)
        guard extCjk == locCjk else { return false }
        return artistMatchScore(targetArtist: externalArtist, candidateArtist: localArtist) == 0
    }

    public static func findBestJellyfinMatch(
        targetTitle: String,
        targetArtist: String,
        candidates: [JellyfinTrack]
    ) -> JellyfinTrack? {
        let cleanTitle = normalizeTitle(targetTitle)
        guard !cleanTitle.isEmpty else { return nil }
        let baseTitle = normalizeBaseTitle(targetTitle)
        let targetArtists = extractArtistTokens(targetArtist)
        let targetVariants = extractVariantMarkers(targetTitle)

        var bestTrack: JellyfinTrack?
        var bestScore = 0

        for candidate in candidates {
            if candidate.isAudiobook || candidate.isChartPreview { continue }
            let candTitle = normalizeTitle(candidate.title)
            let candBaseTitle = normalizeBaseTitle(candidate.title)
            guard !candTitle.isEmpty else { continue }

            // Isolate Live / Remix / Instrumental / Cover / Demo versions from studio originals.
            let candVariants = extractVariantMarkers(candidate.title)
            if targetVariants != candVariants { continue }

            let titleScore: Int
            if candTitle == cleanTitle {
                titleScore = 60
            } else if candBaseTitle == baseTitle && baseTitle.count >= 2 {
                titleScore = 50
            } else if min(candTitle.count, cleanTitle.count) >= 2 && (candTitle.contains(cleanTitle) || cleanTitle.contains(candTitle)) {
                titleScore = 35
            } else {
                titleScore = 0
            }
            guard titleScore > 0 else { continue }

            let candArtists = extractArtistTokens(candidate.artist)
            let artistScore: Int
            if targetArtists.isEmpty && candArtists.isEmpty {
                // Only allow artist-less fallback on exact title match
                guard titleScore >= 60 else { continue }
                artistScore = 20
            } else if targetArtists.isEmpty || candArtists.isEmpty {
                // Never match a track with known artist against an artist-less item (or vice versa)
                continue
            } else {
                let score = artistMatchScore(targetArtist: targetArtist, candidateArtist: candidate.artist)
                // Reject different artists even when song titles are identical (same-title covers/songs)
                guard score > 0 else { continue }
                artistScore = score
            }

            // Fuzzy substring title match requires exact artist match
            if titleScore < 50 && artistScore < 40 { continue }

            let total = titleScore + artistScore
            if total > bestScore {
                bestScore = total
                bestTrack = candidate
            }
        }
        return bestScore >= 75 ? bestTrack : nil
    }

    /// Anti-duplicate guard (v1.0.12): locates an existing in-flight, completed, or pending-review
    /// import task for the same `(title, artist)` song key so users cannot accidentally double-submit.
    public static func findBlockingExistingImportTask(
        title: String,
        artist: String,
        tasks: [ChartImportTaskItem],
        ignoreTaskId: String? = nil
    ) -> ChartImportTaskItem? {
        let targetKey = MediaFileParser.normalizeSongKey(title: title, artist: artist)
        guard !targetKey.isEmpty else { return nil }
        let cleanIgnore = ignoreTaskId?.trimmed
        return tasks.first { task in
            if let cleanIgnore, !cleanIgnore.isEmpty, task.taskId == cleanIgnore { return false }
            let key = MediaFileParser.normalizeSongKey(title: task.title, artist: task.artist)
            guard key == targetKey else { return false }
            return task.status.isInFlight || task.status == .DONE || task.status == .NEEDS_REVIEW
        }
    }
}

// MARK: - Mainstream Music Queue Operations (v1.0.10)

public struct PreviewReplacementResult: Equatable, Sendable {
    public var queue: [JellyfinTrack]
    public var currentIndex: Int
    public var replacedAny: Bool
    public var replacedCurrent: Bool

    public init(queue: [JellyfinTrack], currentIndex: Int, replacedAny: Bool, replacedCurrent: Bool) {
        self.queue = queue
        self.currentIndex = currentIndex
        self.replacedAny = replacedAny
        self.replacedCurrent = replacedCurrent
    }
}

public enum MusicQueueOperations {
    /// Single-track search click: preserves existing queue; jumps if already present,
    /// otherwise inserts immediately after the currently playing track.
    public static func insertAndPlay(
        queue: [JellyfinTrack],
        currentIndex: Int,
        track: JellyfinTrack
    ) -> (queue: [JellyfinTrack], currentIndex: Int) {
        guard !queue.isEmpty else { return ([track], 0) }
        if let existingIdx = queue.firstIndex(where: { $0.id == track.id }) {
            return (queue, existingIdx)
        }
        let insertIdx = queue.indices.contains(currentIndex) ? currentIndex + 1 : 0
        var next = queue
        next.insert(track, at: insertIdx)
        return (next, insertIdx)
    }

    /// Mainstream "Play Next" (下一首播放): inserts/moves track right after current track without duplicating.
    public static func insertNextUp(
        queue: [JellyfinTrack],
        currentIndex: Int,
        track: JellyfinTrack
    ) -> (queue: [JellyfinTrack], currentIndex: Int) {
        guard !queue.isEmpty else { return ([track], 0) }
        if queue.indices.contains(currentIndex), queue[currentIndex].id == track.id {
            return (queue, currentIndex)
        }
        var next = queue
        var adjustedCur = currentIndex
        if let existingIdx = next.firstIndex(where: { $0.id == track.id }) {
            next.remove(at: existingIdx)
            if existingIdx < adjustedCur {
                adjustedCur -= 1
            }
        }
        let insertIdx = next.indices.contains(adjustedCur) ? adjustedCur + 1 : next.count
        next.insert(track, at: min(max(0, insertIdx), next.count))
        let clampedCur = next.isEmpty ? -1 : min(max(0, adjustedCur), next.count - 1)
        return (next, clampedCur)
    }

    /// Replaces any matching `ChartPreview` entries in the queue with the newly imported Jellyfin lossless track.
    public static func replaceMatchingPreviewInQueue(
        queue: [JellyfinTrack],
        currentIndex: Int,
        targetSongKey: String,
        losslessTrack: JellyfinTrack
    ) -> PreviewReplacementResult {
        guard !queue.isEmpty, !targetSongKey.trimmed.isEmpty else {
            return PreviewReplacementResult(queue: queue, currentIndex: currentIndex, replacedAny: false, replacedCurrent: false)
        }
        var replacedAny = false
        var replacedCurrent = false
        let nextQueue = queue.enumerated().map { idx, item -> JellyfinTrack in
            let matchesPreview = item.isChartPreview
                && MediaFileParser.normalizeSongKey(title: item.title, artist: item.artist) == targetSongKey
            if matchesPreview {
                replacedAny = true
                if idx == currentIndex { replacedCurrent = true }
                return losslessTrack
            }
            return item
        }
        return PreviewReplacementResult(
            queue: nextQueue,
            currentIndex: currentIndex,
            replacedAny: replacedAny,
            replacedCurrent: replacedCurrent
        )
    }
}

// MARK: - NeonAuraStore ChartBridge & Mainstream Queue Integration (v1.0.9 / v1.0.10)

extension NeonAuraStore {

    // MARK: - Mainstream Search Play, Play Next & Seamless Lossless Hot-Swap (v1.0.10)

    public func playTrackFromSearch(_ track: JellyfinTrack) {
        if appMode != .MUSIC {
            editSettings { $0.appMode = .MUSIC }
        }
        pendingRestoredLibraryTrackId = nil
        pendingRestoredPositionMs = 0
        music.audiobookQueueWindow = nil
        let result = MusicQueueOperations.insertAndPlay(
            queue: music.queue,
            currentIndex: music.currentIndex,
            track: track
        )
        music.queue = result.queue
        music.currentIndex = result.currentIndex
        music.currentLyrics = []
        loadMusicTrack(track, startPositionOverrideMs: 0)
        schedulePersistSession()
    }

    internal func performEnqueueMusicNextUp(_ track: JellyfinTrack) {
        if music.queue.isEmpty {
            playMusic(track, queue: [track])
            return
        }
        if music.queue.indices.contains(music.currentIndex), music.queue[music.currentIndex].id == track.id {
            toastMessage = "《\(track.title)》正在播放中"
            return
        }
        let alreadyQueued = music.queue.contains(where: { $0.id == track.id })
        let result = MusicQueueOperations.insertNextUp(
            queue: music.queue,
            currentIndex: music.currentIndex,
            track: track
        )
        music.queue = result.queue
        music.currentIndex = result.currentIndex
        schedulePersistSession()
        toastMessage = alreadyQueued
            ? "已移至下一首播放：《\(track.title)》"
            : "已添加到下一首播放：《\(track.title)》"
    }

    @discardableResult
    public func upgradeCurrentOrQueuedPreviewTrack(
        targetTitle: String,
        targetArtist: String,
        losslessTrack: JellyfinTrack
    ) -> Bool {
        guard !music.queue.isEmpty else { return false }
        let targetNorm = MediaFileParser.normalizeSongKey(title: targetTitle, artist: targetArtist)
        guard !targetNorm.trimmed.isEmpty else { return false }

        let result = MusicQueueOperations.replaceMatchingPreviewInQueue(
            queue: music.queue,
            currentIndex: music.currentIndex,
            targetSongKey: targetNorm,
            losslessTrack: losslessTrack
        )
        guard result.replacedAny else { return false }

        if result.replacedCurrent && appMode == .MUSIC {
            let livePos = playerState.positionMs
            let liveDur = playerState.durationMs
            let keepPosition = playerState.isPlaying
                && livePos > 3_000
                && (liveDur <= 0 || livePos < liveDur - 6_000)
            music.queue = result.queue
            music.currentIndex = result.currentIndex
            music.currentLyrics = []
            loadMusicTrack(losslessTrack, startPositionOverrideMs: keepPosition ? livePos : 0)
            schedulePersistSession()
            return true
        }

        music.queue = result.queue
        music.currentIndex = result.currentIndex
        schedulePersistSession()
        return false
    }

    // MARK: - ChartBridge Bootstrap & Persistence (v1.0.9)

    internal func bootstrapChartBridge() {
        let savedTasks = ChartImportTasksCodec.decode(settings.chartImportTasksJson)
        if !savedTasks.isEmpty {
            chartHub.importTasks = savedTasks
        }
        let cfg = settings.chartBridgeConfig
        guard cfg.isConfigured else { return }

        for task in chartHub.importTasks where task.status.isInFlight && !task.taskId.trimmed.isEmpty && chartImportPollTasks[task.taskId] == nil {
            startPollingChartImportTask(config: cfg, taskId: task.taskId, trackKey: task.trackKey, trackTitle: task.title)
        }
        let key = "\(cfg.baseUrl.trimmed)|\(cfg.token.trimmed)"
        if appMode == .MUSIC && (chartAutoLoadKey != key || chartHub.charts.isEmpty) {
            chartAutoLoadKey = key
            loadMusicCharts(configOverride: cfg, force: false)
        }
    }

    internal func cancelAllChartImportPolls() {
        for task in chartImportPollTasks.values { task.cancel() }
        chartImportPollTasks.removeAll()
    }

    private func persistChartImportTasks(_ tasks: [ChartImportTaskItem]) {
        let json = ChartImportTasksCodec.encode(tasks)
        editSettings { $0.chartImportTasksJson = json }
    }

    // MARK: - Config Test / Save / Clear

    public func clearChartBridgeTestStatus() {
        chartHub.isTesting = false
        chartHub.testState = .IDLE
        chartHub.testStatus = nil
    }

    public func testAndSaveChartBridgeConfig(_ config: ChartBridgeConfig) {
        let rawUrl = config.baseUrl.trimmed
        guard !rawUrl.isEmpty else {
            chartHub.isTesting = false
            chartHub.testState = .ERROR
            chartHub.testStatus = "连接失败：请先填写榜单服务地址"
            return
        }
        let normalized: String
        do {
            normalized = try ChartBridgeClient.normalizeBaseUrl(rawUrl)
        } catch {
            chartHub.isTesting = false
            chartHub.testState = .ERROR
            chartHub.testStatus = "连接失败：\(error.localizedDescription)"
            return
        }
        let cleanConfig = ChartBridgeConfig(
            baseUrl: normalized,
            token: config.token.trimmed,
            serviceName: config.serviceName.trimmed.isEmpty ? "热门榜单服务" : config.serviceName.trimmed
        )
        chartHub.isTesting = true
        chartHub.testState = .TESTING
        chartHub.testStatus = "正在连接榜单服务并校验接口..."

        Task {
            do {
                let charts = try await self.chartBridge.fetchCharts(config: cleanConfig, forceRefresh: false)
                self.editSettings { $0.chartBridgeConfig = cleanConfig }
                self.chartAutoLoadKey = "\(cleanConfig.baseUrl)|\(cleanConfig.token)"
                let msg = charts.isEmpty
                    ? "已连接榜单服务（当前暂无启用榜单）"
                    : "已连接 · 获取到 \(charts.count) 个精选榜单"
                self.chartHub.charts = charts
                self.chartHub.isLoadingCharts = false
                self.chartHub.chartsError = nil
                self.chartHub.isTesting = false
                self.chartHub.testState = .SUCCESS
                self.chartHub.testStatus = msg
                self.log("榜单服务连通成功：\(cleanConfig.baseUrl) (\(charts.count) 个榜单)")
                self.toastMessage = "榜单扩展服务已保存：\(msg)"
                if self.settings.jellyfinConfig.isConfigured {
                    self.loadSubscriptionsAndUpdates(force: true, silent: true)
                }
            } catch {
                let msg = error.localizedDescription
                self.chartHub.isTesting = false
                self.chartHub.testState = .ERROR
                self.chartHub.testStatus = "连接失败：\(msg)"
                self.toastMessage = "榜单服务连接失败：\(msg)"
            }
        }
    }

    public func clearChartBridgeConfig() {
        cancelAllChartImportPolls()
        replaceSourceSearchTask?.cancel()
        replaceSourceSearchTask = nil
        stopSourcePreviewIfActive()
        trackSourceReplace = TrackSourceReplaceUiState()
        autoResolvedReplaceTaskIds.removeAll()
        completedReplaceTaskIds.removeAll()
        chartDetailLoadTask?.cancel()
        chartDetailLoadTask = nil
        chartDetailLoadEpoch += 1
        chartDetailCache.clear()
        externalSearchTask?.cancel()
        subscriptionLoadTask?.cancel()
        chartAutoLoadKey = nil
        editSettings {
            $0.chartBridgeConfig = ChartBridgeConfig()
            $0.chartImportTasksJson = "[]"
        }
        chartHub = ChartHubUiState()
        subscriptionHub = SubscriptionHubUiState()
        mediaSearch.externalTracks = []
        mediaSearch.externalAvailableSources = []
        mediaSearch.selectedExternalSourceGroup = "all"
        mediaSearch.isSearchingExternal = false
        mediaSearch.externalSearchAttempted = false
        mediaSearch.externalSearchError = nil
        mediaSearch.externalSearchUnsupported = false
        if mediaSearch.musicTab == .EXTERNAL { mediaSearch.musicTab = .ALL }
        toastMessage = "已清除榜单扩展服务配置"
    }

    // MARK: - Chart List, Detail & Navigation

    public func loadMusicCharts(configOverride: ChartBridgeConfig? = nil, force: Bool = false) {
        let cfg = configOverride ?? settings.chartBridgeConfig
        guard cfg.isConfigured else {
            chartHub.charts = []
            chartHub.isLoadingCharts = false
            chartHub.chartsError = nil
            return
        }
        if !force && chartHub.isLoadingCharts { return }
        chartHub.isLoadingCharts = true
        chartHub.chartsError = nil
        Task {
            do {
                let charts = try await self.chartBridge.fetchCharts(config: cfg, forceRefresh: force)
                self.chartHub.charts = charts
                self.chartHub.isLoadingCharts = false
                self.chartHub.chartsError = nil
            } catch {
                self.chartHub.isLoadingCharts = false
                self.chartHub.chartsError = error.localizedDescription
            }
        }
    }

    public func openMusicChart(_ summary: MusicChartSummary) {
        let cfg = settings.chartBridgeConfig
        guard cfg.isConfigured else { return }
        chartDetailLoadTask?.cancel()
        chartDetailLoadTask = nil
        chartHub.showImportTasksScreen = false
        chartHub.onlyMatchedFilter = false
        chartHub.detailError = nil

        let cacheKey = MediaCacheKeys.chartKey(bridgeBaseUrl: cfg.baseUrl, chartId: summary.id)
        if let cached = chartDetailCache.get(cacheKey) {
            let enriched = enrichChartWithLocalAndTaskState(cached.detail)
            chartHub.selectedChart = enriched
            chartHub.isLoadingDetail = false
            if chartDetailCache.isStale(cached) {
                fetchChartDetailInternal(config: cfg, chartId: summary.id, forceRefresh: false, silentBackground: true)
            } else {
                chartDetailLoadEpoch += 1
            }
            return
        }

        chartHub.selectedChart = MusicChartDetail(
            id: summary.id,
            name: summary.name,
            source: summary.source,
            coverUrl: summary.coverUrl,
            updatedAt: summary.updatedAt,
            trackCount: summary.trackCount,
            matchedCount: summary.matchedCount,
            tracks: []
        )
        chartHub.isLoadingDetail = true
        fetchChartDetailInternal(config: cfg, chartId: summary.id, forceRefresh: false, silentBackground: false)
    }

    public func refreshSelectedChart() {
        let cfg = settings.chartBridgeConfig
        guard cfg.isConfigured, let activeId = chartHub.selectedChart?.id else { return }
        chartDetailCache.remove(MediaCacheKeys.chartKey(bridgeBaseUrl: cfg.baseUrl, chartId: activeId))
        chartHub.isLoadingDetail = true
        chartHub.detailError = nil
        fetchChartDetailInternal(config: cfg, chartId: activeId, forceRefresh: true, silentBackground: false)
    }

    public func closeMusicChart() {
        // Cancel in-flight detail fetch while keeping background import polls running continuously!
        chartDetailLoadTask?.cancel()
        chartDetailLoadTask = nil
        chartDetailLoadEpoch += 1
        chartHub.selectedChart = nil
        chartHub.isLoadingDetail = false
        chartHub.detailError = nil
        chartHub.onlyMatchedFilter = false
    }

    public func openChartImportTasksScreen() {
        chartHub.showImportTasksScreen = true
        refreshAllChartImportTasks(silentIfEmpty: true)
    }

    public func closeChartImportTasksScreen() {
        chartHub.showImportTasksScreen = false
    }

    public func toggleChartOnlyMatchedFilter() {
        chartHub.onlyMatchedFilter.toggle()
    }

    private func fetchChartDetailInternal(
        config: ChartBridgeConfig,
        chartId: String,
        forceRefresh: Bool,
        silentBackground: Bool = false
    ) {
        chartDetailLoadTask?.cancel()
        chartDetailLoadEpoch += 1
        let requestEpoch = chartDetailLoadEpoch
        let cacheKey = MediaCacheKeys.chartKey(bridgeBaseUrl: config.baseUrl, chartId: chartId)

        chartDetailLoadTask = Task { [weak self] in
            guard let self else { return }
            do {
                let detail = try await self.chartBridge.fetchChartDetail(config: config, chartId: chartId, forceRefresh: forceRefresh)
                self.chartDetailCache.put(cacheKey, value: CachedChartDetailEntry(detail: detail))
                guard self.chartDetailLoadEpoch == requestEpoch
                        && self.chartHub.selectedChart?.id == chartId
                        && !Task.isCancelled else { return }
                let enriched = self.enrichChartWithLocalAndTaskState(detail)
                self.chartHub.charts = self.chartHub.charts.map { summary in
                    guard summary.id == enriched.id else { return summary }
                    var updated = summary
                    updated.trackCount = enriched.effectiveTrackCount
                    updated.matchedCount = enriched.effectiveMatchedCount
                    if !enriched.updatedAt.trimmed.isEmpty { updated.updatedAt = enriched.updatedAt }
                    return updated
                }
                self.chartHub.selectedChart = enriched
                self.chartHub.isLoadingDetail = false
                self.chartHub.detailError = nil
            } catch is CancellationError {
            } catch {
                guard self.chartDetailLoadEpoch == requestEpoch
                        && self.chartHub.selectedChart?.id == chartId
                        && !Task.isCancelled else { return }
                self.chartHub.isLoadingDetail = false
                if !silentBackground {
                    self.chartHub.detailError = error.localizedDescription
                }
            }
        }
    }

    private func enrichChartWithLocalAndTaskState(_ detail: MusicChartDetail) -> MusicChartDetail {
        let pool = (music.tracks + music.dailyPicks + music.favoriteTracks + music.recentTracks)
            .filter { !$0.isChartPreview && !$0.isAudiobook }
        var knownJellyfinById: [String: JellyfinTrack] = [:]
        var keyToId: [String: String] = [:]
        for track in pool {
            if !track.id.trimmed.isEmpty, knownJellyfinById[track.id] == nil {
                knownJellyfinById[track.id] = track
            }
            let k = MediaFileParser.normalizeSongKey(title: track.title, artist: track.artist)
            if !k.isEmpty, keyToId[k] == nil { keyToId[k] = track.id }
        }
        var tasksBySongKey: [String: ChartImportTaskItem] = [:]
        for task in chartHub.importTasks {
            let k = MediaFileParser.normalizeSongKey(title: task.title, artist: task.artist)
            if !k.isEmpty, tasksBySongKey[k] == nil { tasksBySongKey[k] = task }
        }

        let patchedTracks = detail.tracks.map { ct -> MusicChartTrack in
            let songKey = MediaFileParser.normalizeSongKey(title: ct.title, artist: ct.artist)
            var current = ct
            if let serverId = current.jellyfinItemId?.trimmed, !serverId.isEmpty,
               let localTrack = knownJellyfinById[serverId],
               ChartTrackMatchHelper.isServerMatchArtistConflict(externalArtist: current.artist, localArtist: localTrack.artist) {
                current.jellyfinItemId = nil
                if current.importStatus == .DONE { current.importStatus = .NONE }
            }
            if (current.jellyfinItemId?.trimmed.isEmpty ?? true), let localId = keyToId[songKey] {
                current.jellyfinItemId = localId
                current.importStatus = .DONE
            }
            if let task = tasksBySongKey[songKey], (current.jellyfinItemId?.trimmed.isEmpty ?? true) {
                current.jellyfinItemId = task.jellyfinItemId ?? current.jellyfinItemId
                if task.status != .NONE { current.importStatus = task.status }
                current.importProgress = task.progress
                current.importTaskId = task.taskId
                let msg = task.errorMessage.trimmed.isEmpty ? task.message.trimmed : task.errorMessage.trimmed
                current.importMessage = msg.isEmpty ? nil : msg
            }
            return current
        }
        let matchedCount = patchedTracks.filter { !($0.jellyfinItemId?.trimmed.isEmpty ?? true) }.count
        var copy = detail
        copy.tracks = patchedTracks
        copy.matchedCount = max(detail.matchedCount, matchedCount)
        return copy
    }

    // MARK: - 3-Tier Chart Playback & Live Jellyfin Resolution

    private func resolvePlayableChartTrack(_ chartTrack: MusicChartTrack) -> JellyfinTrack? {
        let jfCfg = settings.jellyfinConfig
        let chartCfg = settings.chartBridgeConfig
        let favIds = Set(music.favoriteTracks.map(\.id))

        if let jfId = chartTrack.jellyfinItemId?.trimmed, !jfId.isEmpty, jfCfg.isConfigured {
            if var existing = (music.tracks + music.dailyPicks + music.favoriteTracks)
                .first(where: { $0.id == jfId && !$0.isChartPreview }) {
                existing.isFavorite = existing.isFavorite || favIds.contains(jfId)
                return existing
            }
            if let direct = jellyfin.buildDirectTrack(
                config: jfCfg,
                itemId: jfId,
                title: chartTrack.title,
                artist: chartTrack.artist,
                album: chartTrack.album,
                durationMs: chartTrack.durationMs,
                fallbackImageUrl: chartTrack.coverUrl,
                isFavorite: favIds.contains(jfId)
            ) {
                return direct
            }
        }

        if let streamUrl = chartTrack.streamUrl?.trimmed, !streamUrl.isEmpty {
            let bearer = ChartBridgeClient.buildBearerAuthHeader(chartCfg.token)
            return JellyfinTrack(
                id: "chart_preview:\(chartTrack.uniqueKey)",
                title: chartTrack.title,
                artist: chartTrack.artist,
                album: chartTrack.album.trimmed.isEmpty ? (chartHub.selectedChart?.name ?? "榜单试听") : chartTrack.album,
                durationMs: chartTrack.durationMs,
                imageUrl: chartTrack.coverUrl ?? chartHub.selectedChart?.coverUrl,
                streamUrl: streamUrl,
                authHeader: bearer.isEmpty ? nil : bearer,
                container: "试听",
                itemType: "ChartPreview",
                isFavorite: false
            )
        }
        return nil
    }

    internal func resolveTrackFromJellyfinServer(
        title: String,
        artist: String,
        album: String = "",
        durationMs: Int64 = 0,
        coverUrl: String? = nil,
        preferredItemId: String? = nil
    ) async -> JellyfinTrack? {
        let jfCfg = settings.jellyfinConfig
        guard jfCfg.isConfigured else { return nil }
        let favIds = Set(music.favoriteTracks.map(\.id))

        if let cleanId = preferredItemId?.trimmed, !cleanId.isEmpty {
            if var existing = (music.tracks + music.dailyPicks + music.favoriteTracks)
                .first(where: { $0.id == cleanId && !$0.isChartPreview }) {
                existing.isFavorite = existing.isFavorite || favIds.contains(cleanId)
                return existing
            }
            if let direct = await jellyfin.buildDirectTrackResolved(
                config: jfCfg,
                itemId: cleanId,
                title: title,
                artist: artist,
                album: album,
                durationMs: durationMs,
                fallbackImageUrl: coverUrl,
                isFavorite: favIds.contains(cleanId)
            ) {
                return direct
            }
        }

        let selectedLibId = music.selectedLibraryId
        let primary = (try? await jellyfin.fetchTracksPaged(jfCfg, parentId: selectedLibId, searchTerm: title.trimmed, startIndex: 0, limit: 25))?.items ?? []
        if var matched = ChartTrackMatchHelper.findBestJellyfinMatch(targetTitle: title, targetArtist: artist, candidates: primary) {
            matched.isFavorite = matched.isFavorite || favIds.contains(matched.id)
            return matched
        }

        if let lib = selectedLibId, !lib.trimmed.isEmpty {
            let global = (try? await jellyfin.fetchTracksPaged(jfCfg, parentId: nil, searchTerm: title.trimmed, startIndex: 0, limit: 25))?.items ?? []
            if var matched = ChartTrackMatchHelper.findBestJellyfinMatch(targetTitle: title, targetArtist: artist, candidates: global) {
                matched.isFavorite = matched.isFavorite || favIds.contains(matched.id)
                return matched
            }
        }
        return nil
    }

    internal func backfillResolvedJellyfinId(
        trackKey: String,
        title: String,
        artist: String,
        jellyfinItemId: String,
        taskId: String? = nil
    ) {
        let cleanId = jellyfinItemId.trimmed
        guard !cleanId.isEmpty else { return }
        updateChartTrackInSelected(trackKey: trackKey, title: title, artist: artist) { cur in
            var copy = cur
            copy.jellyfinItemId = cleanId
            copy.importStatus = .DONE
            return copy
        }
        let targetNorm = MediaFileParser.normalizeSongKey(title: title, artist: artist)
        var changed = false
        let nextTasks = chartHub.importTasks.map { t -> ChartImportTaskItem in
            let matches = (taskId != nil && t.taskId == taskId)
                || (!targetNorm.isEmpty && MediaFileParser.normalizeSongKey(title: t.title, artist: t.artist) == targetNorm)
            if matches && t.jellyfinItemId != cleanId {
                changed = true
                var copy = t
                copy.jellyfinItemId = cleanId
                copy.status = .DONE
                copy.progress = 100
                copy.updatedAtMs = Date.nowMilliseconds
                return copy
            }
            return t
        }
        if changed {
            chartHub.importTasks = nextTasks
            persistChartImportTasks(nextTasks)
        }
    }

    public func playChartTrack(_ chartTrack: MusicChartTrack) {
        let detail = chartHub.selectedChart
        if let resolvedTarget = resolvePlayableChartTrack(chartTrack) {
            let filterMatched = chartHub.onlyMatchedFilter
            let sourceTracks = (detail?.tracks ?? []).filter { !filterMatched || $0.isMatchedInLibrary }
            let playableQueue = sourceTracks.compactMap { resolvePlayableChartTrack($0) }
            let finalQueue = playableQueue.contains(where: { $0.id == resolvedTarget.id }) ? playableQueue : [resolvedTarget]
            playMusic(resolvedTarget, queue: finalQueue)
            return
        }

        let jfCfg = settings.jellyfinConfig
        guard jfCfg.isConfigured else {
            toastMessage = chartTrack.isMatchedInLibrary
                ? "请先在设置中连接 Jellyfin 服务，即可无损直连播放"
                : "《\(chartTrack.title)》暂未入库，请点击右侧「补全」提交下载入库"
            return
        }
        guard chartTrack.isMatchedInLibrary else {
            toastMessage = "《\(chartTrack.title)》暂未入库，请点击右侧「补全」提交下载入库"
            return
        }

        Task {
            if let found = await self.resolveTrackFromJellyfinServer(
                title: chartTrack.title,
                artist: chartTrack.artist,
                album: chartTrack.album,
                durationMs: chartTrack.durationMs,
                coverUrl: chartTrack.coverUrl,
                preferredItemId: chartTrack.jellyfinItemId
            ) {
                self.backfillResolvedJellyfinId(
                    trackKey: chartTrack.uniqueKey,
                    title: chartTrack.title,
                    artist: chartTrack.artist,
                    jellyfinItemId: found.id,
                    taskId: chartTrack.importTaskId
                )
                let filterMatched = self.chartHub.onlyMatchedFilter
                let sourceTracks = (self.chartHub.selectedChart?.tracks ?? []).filter { !filterMatched || $0.isMatchedInLibrary }
                let playableQueue = sourceTracks.compactMap { t -> JellyfinTrack? in
                    t.uniqueKey == chartTrack.uniqueKey ? found : self.resolvePlayableChartTrack(t)
                }
                let finalQueue = playableQueue.contains(where: { $0.id == found.id }) ? playableQueue : [found]
                self.playMusic(found, queue: finalQueue)
            } else {
                self.toastMessage = "《\(chartTrack.title)》刚完成入库，Jellyfin 媒体库仍在刷新索引，请稍等几秒再试或点右上角刷新"
            }
        }
    }

    public func playAllChartTracks(onlyMatched: Bool? = nil) {
        guard let detail = chartHub.selectedChart else { return }
        let useMatched = onlyMatched ?? chartHub.onlyMatchedFilter
        let sourceTracks = useMatched ? detail.tracks.filter(\.isMatchedInLibrary) : detail.tracks
        let playableQueue = sourceTracks.compactMap { resolvePlayableChartTrack($0) }
        guard let first = playableQueue.first else {
            if let doneWithoutId = sourceTracks.first(where: { $0.isMatchedInLibrary && ($0.jellyfinItemId?.trimmed.isEmpty ?? true) }),
               settings.jellyfinConfig.isConfigured {
                playChartTrack(doneWithoutId)
                return
            }
            toastMessage = useMatched
                ? "该榜单当前暂无已入库曲目，可先点击「补全」入库"
                : "该榜单暂无可播放曲目，请先点击「补全」提交入库"
            return
        }
        playMusic(first, queue: playableQueue)
    }

    public func playCompletedImportTask(_ task: ChartImportTaskItem) {
        guard settings.jellyfinConfig.isConfigured else {
            toastMessage = "请先在设置中配置 Jellyfin 服务"
            return
        }
        Task {
            if let track = await self.resolveTrackFromJellyfinServer(
                title: task.title,
                artist: task.artist,
                album: task.album,
                coverUrl: task.coverUrl,
                preferredItemId: task.jellyfinItemId
            ) {
                self.backfillResolvedJellyfinId(
                    trackKey: task.trackKey,
                    title: task.title,
                    artist: task.artist,
                    jellyfinItemId: track.id,
                    taskId: task.taskId
                )
                self.playTrackFromSearch(track)
            } else {
                self.toastMessage = "未在 Jellyfin 曲库检索到《\(task.title)》，媒体库可能仍在扫描中，请稍后重试"
            }
        }
    }

    private func resolveCompletedImportAndAutoUpgrade(
        taskId: String,
        trackKey: String,
        title: String,
        artist: String,
        album: String,
        coverUrl: String?,
        preferredItemId: String?,
        maxAttempts: Int = 3
    ) async -> Bool {
        guard settings.jellyfinConfig.isConfigured else { return false }
        var resolved: JellyfinTrack?
        for attempt in 0..<maxAttempts {
            if attempt > 0 { try? await Task.sleep(nanoseconds: 2_500_000_000) }
            resolved = await resolveTrackFromJellyfinServer(
                title: title,
                artist: artist,
                album: album,
                coverUrl: coverUrl,
                preferredItemId: preferredItemId
            )
            if resolved != nil { break }
        }
        guard let resolved else { return false }
        backfillResolvedJellyfinId(
            trackKey: trackKey,
            title: title,
            artist: artist,
            jellyfinItemId: resolved.id,
            taskId: taskId
        )
        return upgradeCurrentOrQueuedPreviewTrack(
            targetTitle: title,
            targetArtist: artist,
            losslessTrack: resolved
        )
    }

    // MARK: - Import Requests, Polling & Retry

    public func requestChartTrackImport(_ chartTrack: MusicChartTrack) {
        let detail = chartHub.selectedChart
        submitChartImportInternal(
            trackKey: chartTrack.uniqueKey,
            title: chartTrack.title,
            artist: chartTrack.artist,
            album: chartTrack.album,
            coverUrl: chartTrack.coverUrl ?? detail?.coverUrl,
            sourceChartId: detail?.id ?? "",
            sourceChartName: detail?.name ?? "",
            sourceRef: chartTrack.sourceRef,
            alreadyMatched: chartTrack.isMatchedInLibrary,
            inFlightStatus: chartTrack.importStatus.isInFlight ? chartTrack.importStatus : nil,
            replaceTaskId: nil
        )
    }

    public func retryChartImportTask(_ task: ChartImportTaskItem) {
        let cfg = settings.chartBridgeConfig
        guard cfg.isConfigured else {
            toastMessage = "请先在设置中配置榜单扩展服务"
            return
        }
        let cleanTaskId = task.taskId.trimmed
        if !cleanTaskId.isEmpty && !cleanTaskId.hasPrefix("local_") {
            guard !chartHub.busyTaskIds.contains(cleanTaskId) else { return }
            chartHub.busyTaskIds.insert(cleanTaskId)
            Task { [weak self] in
                guard let self else { return }
                defer { self.chartHub.busyTaskIds.remove(cleanTaskId) }
                do {
                    let poll = try await self.chartBridge.retryImportTaskById(config: cfg, taskId: cleanTaskId)
                    self.applyPollResultToState(
                        taskId: cleanTaskId,
                        trackKey: task.trackKey,
                        trackTitle: task.title,
                        trackArtist: task.artist,
                        poll: poll
                    )
                    if poll.status.isInFlight {
                        self.startPollingChartImportTask(config: cfg, taskId: cleanTaskId, trackKey: task.trackKey, trackTitle: task.title)
                    }
                } catch {
                    // Fallback to fresh submit when server doesn't have the old task record
                    self.submitChartImportInternal(
                        trackKey: task.trackKey,
                        title: task.title,
                        artist: task.artist,
                        album: task.album,
                        coverUrl: task.coverUrl,
                        sourceChartId: task.sourceChartId,
                        sourceChartName: task.sourceChartName,
                        sourceRef: task.sourceRef,
                        alreadyMatched: false,
                        inFlightStatus: nil,
                        replaceTaskId: task.taskId
                    )
                }
            }
            return
        }
        submitChartImportInternal(
            trackKey: task.trackKey,
            title: task.title,
            artist: task.artist,
            album: task.album,
            coverUrl: task.coverUrl,
            sourceChartId: task.sourceChartId,
            sourceChartName: task.sourceChartName,
            sourceRef: task.sourceRef,
            alreadyMatched: false,
            inFlightStatus: nil,
            replaceTaskId: task.taskId
        )
    }

    /// Approves a metadata review task (`POST /api/v1/requests/{taskId}/approve`) and resumes polling
    /// so any currently playing preview still hot-swaps seamlessly to lossless upon completion.
    public func approveChartImportTask(
        taskId: String,
        title: String,
        artist: String,
        album: String
    ) {
        let cfg = settings.chartBridgeConfig
        let cleanId = taskId.trimmed
        guard cfg.isConfigured, !cleanId.isEmpty, !chartHub.busyTaskIds.contains(cleanId) else { return }
        guard let task = chartHub.importTasks.first(where: { $0.taskId == cleanId }) else { return }
        chartHub.busyTaskIds.insert(cleanId)
        Task { [weak self] in
            guard let self else { return }
            defer { self.chartHub.busyTaskIds.remove(cleanId) }
            do {
                let poll = try await self.chartBridge.approveImportTask(
                    config: cfg,
                    taskId: cleanId,
                    title: title,
                    artist: artist,
                    album: album
                )
                self.updateChartImportTaskById(cleanId) { cur in
                    var copy = cur
                    if !title.trimmed.isEmpty { copy.title = title.trimmed }
                    if !artist.trimmed.isEmpty { copy.artist = artist.trimmed }
                    copy.album = album.trimmed
                    copy.reviewType = .NONE
                    return copy
                }
                self.applyPollResultToState(
                    taskId: cleanId,
                    trackKey: task.trackKey,
                    trackTitle: title.trimmed.isEmpty ? task.title : title.trimmed,
                    trackArtist: artist.trimmed.isEmpty ? task.artist : artist.trimmed,
                    poll: poll
                )
                if poll.status == .DONE {
                    let switched = await self.resolveCompletedImportAndAutoUpgrade(
                        taskId: cleanId,
                        trackKey: task.trackKey,
                        title: title.trimmed.isEmpty ? task.title : title.trimmed,
                        artist: artist.trimmed.isEmpty ? task.artist : artist.trimmed,
                        album: album.trimmed,
                        coverUrl: task.coverUrl,
                        preferredItemId: poll.jellyfinItemId ?? task.jellyfinItemId,
                        maxAttempts: 3
                    )
                    self.toastMessage = switched
                        ? "已审核通过并自动切换为无损音源"
                        : "已审核通过，《\(title.trimmed.isEmpty ? task.title : title.trimmed)》已入库"
                } else {
                    self.startPollingChartImportTask(
                        config: cfg,
                        taskId: cleanId,
                        trackKey: task.trackKey,
                        trackTitle: title.trimmed.isEmpty ? task.title : title.trimmed
                    )
                }
            } catch {
                self.toastMessage = "审核提交失败：\(error.localizedDescription)"
            }
        }
    }

    /// Resolves a duplicate conflict review task (`replace` / `keep` / `cancel`).
    public func resolveChartImportConflict(
        taskId: String,
        action: String,
        title: String? = nil,
        artist: String? = nil,
        album: String? = nil
    ) {
        let cfg = settings.chartBridgeConfig
        let cleanId = taskId.trimmed
        guard cfg.isConfigured, !cleanId.isEmpty, !chartHub.busyTaskIds.contains(cleanId) else { return }
        guard let task = chartHub.importTasks.first(where: { $0.taskId == cleanId }) else { return }
        chartHub.busyTaskIds.insert(cleanId)
        let cleanAction = action.trimmed.lowercased()
        Task { [weak self] in
            guard let self else { return }
            defer { self.chartHub.busyTaskIds.remove(cleanId) }
            do {
                let poll = try await self.chartBridge.resolveImportConflict(
                    config: cfg,
                    taskId: cleanId,
                    action: cleanAction,
                    title: title,
                    artist: artist,
                    album: album
                )
                let nextTitle = (cleanAction == "keep" ? title?.trimmed.nilIfEmpty : nil) ?? task.title
                let nextArtist = (cleanAction == "keep" ? artist?.trimmed.nilIfEmpty : nil) ?? task.artist
                let nextAlbum = (cleanAction == "keep" ? album?.trimmed : nil) ?? task.album
                self.updateChartImportTaskById(cleanId) { cur in
                    var copy = cur
                    copy.title = nextTitle
                    copy.artist = nextArtist
                    copy.album = nextAlbum
                    copy.reviewType = .NONE
                    return copy
                }
                self.applyPollResultToState(
                    taskId: cleanId,
                    trackKey: task.trackKey,
                    trackTitle: nextTitle,
                    trackArtist: nextArtist,
                    poll: poll
                )
                if cleanAction == "cancel" || poll.status == .CANCELED {
                    self.chartImportPollTasks[cleanId]?.cancel()
                    self.chartImportPollTasks.removeValue(forKey: cleanId)
                } else if poll.status == .DONE {
                    let switched = await self.resolveCompletedImportAndAutoUpgrade(
                        taskId: cleanId,
                        trackKey: task.trackKey,
                        title: nextTitle,
                        artist: nextArtist,
                        album: nextAlbum,
                        coverUrl: task.coverUrl,
                        preferredItemId: poll.jellyfinItemId ?? task.jellyfinItemId,
                        maxAttempts: 3
                    )
                    self.toastMessage = switched
                        ? "冲突已处理并自动切换为无损音源"
                        : "冲突已处理，《\(nextTitle)》已入库"
                } else {
                    self.startPollingChartImportTask(config: cfg, taskId: cleanId, trackKey: task.trackKey, trackTitle: nextTitle)
                }
            } catch {
                self.toastMessage = "处理重名冲突失败：\(error.localizedDescription)"
            }
        }
    }

    /// Cancels an active or pending-review import task (`POST /api/v1/requests/{taskId}/cancel`).
    public func cancelChartImportTask(taskId: String) {
        let cfg = settings.chartBridgeConfig
        let cleanId = taskId.trimmed
        guard !cleanId.isEmpty, !chartHub.busyTaskIds.contains(cleanId) else { return }
        guard let task = chartHub.importTasks.first(where: { $0.taskId == cleanId }) else { return }
        chartImportPollTasks[cleanId]?.cancel()
        chartImportPollTasks.removeValue(forKey: cleanId)

        if !cfg.isConfigured || cleanId.hasPrefix("local_") {
            updateChartImportTaskById(cleanId) { cur in
                var copy = cur
                copy.status = .CANCELED
                copy.message = "已取消"
                copy.updatedAtMs = Date.nowMilliseconds
                return copy
            }
            return
        }

        chartHub.busyTaskIds.insert(cleanId)
        Task { [weak self] in
            guard let self else { return }
            defer { self.chartHub.busyTaskIds.remove(cleanId) }
            do {
                let poll = try await self.chartBridge.cancelImportTask(config: cfg, taskId: cleanId)
                self.applyPollResultToState(
                    taskId: cleanId,
                    trackKey: task.trackKey,
                    trackTitle: task.title,
                    trackArtist: task.artist,
                    poll: poll
                )
            } catch {
                self.toastMessage = "取消任务失败：\(error.localizedDescription)"
            }
        }
    }

    // MARK: - Optional External Music Search (v1.0.11 / v1.0.12 / source-filter)

    internal static func externalTrackDedupKey(_ track: MusicChartTrack) -> String {
        let ref = track.sourceRef?.trimmed.lowercased() ?? ""
        if !ref.isEmpty { return "ref:\(ref)" }
        let group = track.resolvedSourceGroup
        let norm = MediaFileParser.normalizeSongKey(title: track.title, artist: track.artist)
        return "\(group)|\(norm)|\(track.durationMs / 1000)"
    }

    internal static func mergeExternalTracks(
        existing: [MusicChartTrack],
        incoming: [MusicChartTrack]
    ) -> [MusicChartTrack] {
        var seen = Set(existing.map(externalTrackDedupKey))
        var merged = existing
        for track in incoming {
            let key = externalTrackDedupKey(track)
            if seen.insert(key).inserted {
                merged.append(track)
            }
        }
        return merged
    }

    internal static func refreshSourceOptionCounts(
        options: [ExternalSourceOption],
        tracks: [MusicChartTrack],
        updatedGroup: String
    ) -> [ExternalSourceOption] {
        let groupActualCount = tracks.filter { $0.resolvedSourceGroup == updatedGroup }.count
        return options.map { option in
            if option.key == "all" {
                return ExternalSourceOption(
                    key: option.key,
                    label: option.label,
                    count: max(option.count ?? 0, tracks.count)
                )
            } else if option.key == updatedGroup {
                return ExternalSourceOption(
                    key: option.key,
                    label: option.label,
                    count: max(option.count ?? 0, groupActualCount)
                )
            }
            return option
        }
    }

    public func triggerExternalMusicSearch(_ rawQuery: String? = nil, autoFallback: Bool = false) {
        let clean = (rawQuery ?? mediaSearch.query).trimmed
        guard !clean.isEmpty else { return }
        let cfg = settings.chartBridgeConfig
        guard cfg.isConfigured else {
            if !autoFallback { toastMessage = "请先在设置中配置音乐扩展服务" }
            return
        }
        guard !isSelectedLibrarySpecificallyAudiobook else { return }

        externalSearchTask?.cancel()
        mediaSearch.isSearchingExternal = true
        mediaSearch.externalSearchAttempted = true
        mediaSearch.externalSearchError = nil
        mediaSearch.externalSearchUnsupported = false
        mediaSearch.selectedExternalSourceGroup = "all"

        externalSearchTask = Task { [weak self] in
            guard let self else { return }
            defer { self.mediaSearch.isSearchingExternal = false }
            do {
                let response = try await self.chartBridge.searchExternalTracksResponse(
                    config: cfg,
                    query: clean,
                    limit: 50
                )
                guard !Task.isCancelled else { return }
                let enriched = self.enrichExternalTracksWithLocalAndTaskState(response.tracks)
                let sources = response.availableSources.isEmpty
                    ? ChartBridgeClient.deriveAvailableSourcesFromTracks(enriched)
                    : response.availableSources
                let curSelection = self.mediaSearch.selectedExternalSourceGroup
                let validSelection = (curSelection == "all" || sources.contains(where: { $0.key == curSelection }))
                    ? curSelection
                    : "all"
                self.mediaSearch.externalTracks = enriched
                self.mediaSearch.externalAvailableSources = sources
                self.mediaSearch.selectedExternalSourceGroup = validSelection
                self.mediaSearch.externalSearchError = nil
                self.mediaSearch.externalSearchUnsupported = false
            } catch is CancellationError {
            } catch let unavailable as ExternalSearchEndpointUnavailableError {
                self.mediaSearch.externalTracks = []
                self.mediaSearch.externalAvailableSources = []
                self.mediaSearch.selectedExternalSourceGroup = "all"
                self.mediaSearch.externalSearchUnsupported = true
                self.mediaSearch.externalSearchError = unavailable.message
            } catch {
                self.mediaSearch.externalTracks = []
                self.mediaSearch.externalAvailableSources = []
                self.mediaSearch.selectedExternalSourceGroup = "all"
                self.mediaSearch.externalSearchError = error.localizedDescription
            }
        }
    }

    public func selectExternalSearchSourceGroup(_ groupKey: String) {
        let rawKey = groupKey.trimmed.lowercased()
        let normalized = rawKey.isEmpty ? "all" : rawKey
        mediaSearch.selectedExternalSourceGroup = normalized
        guard normalized != "all" else { return }

        let cleanQuery = mediaSearch.query.trimmed
        let cfg = settings.chartBridgeConfig
        guard !cleanQuery.isEmpty, cfg.isConfigured, !mediaSearch.isSearchingExternal else { return }

        let localCount = mediaSearch.externalTracks.filter { $0.resolvedSourceGroup == normalized }.count
        let reportedCount = mediaSearch.externalAvailableSources.first(where: { $0.key == normalized })?.count ?? 0
        guard localCount == 0 || (reportedCount > 0 && localCount < reportedCount) else { return }

        externalSearchTask?.cancel()
        mediaSearch.isSearchingExternal = true
        mediaSearch.externalSearchError = nil

        externalSearchTask = Task { [weak self] in
            guard let self else { return }
            defer { self.mediaSearch.isSearchingExternal = false }
            do {
                let response = try await self.chartBridge.searchExternalTracksResponse(
                    config: cfg,
                    query: cleanQuery,
                    limit: 50,
                    sourceFilter: normalized
                )
                guard !Task.isCancelled else { return }
                guard self.mediaSearch.query.trimmed == cleanQuery else { return }
                let enriched = self.enrichExternalTracksWithLocalAndTaskState(response.tracks)
                let merged = Self.mergeExternalTracks(existing: self.mediaSearch.externalTracks, incoming: enriched)
                self.mediaSearch.externalTracks = merged
                self.mediaSearch.externalAvailableSources = Self.refreshSourceOptionCounts(
                    options: self.mediaSearch.externalAvailableSources,
                    tracks: merged,
                    updatedGroup: normalized
                )
            } catch is CancellationError {
            } catch {
                guard self.mediaSearch.query.trimmed == cleanQuery else { return }
                if localCount == 0 {
                    self.mediaSearch.externalSearchError = error.localizedDescription
                }
            }
        }
    }

    private func enrichExternalTracksWithLocalAndTaskState(_ tracks: [MusicChartTrack]) -> [MusicChartTrack] {
        let pool = (music.tracks + music.dailyPicks + music.favoriteTracks + music.recentTracks + mediaSearch.musicTracks)
            .filter { !$0.isChartPreview && !$0.isAudiobook }
        var knownJellyfinById: [String: JellyfinTrack] = [:]
        var keyToId: [String: String] = [:]
        for t in pool {
            if !t.id.trimmed.isEmpty, knownJellyfinById[t.id] == nil {
                knownJellyfinById[t.id] = t
            }
            let k = MediaFileParser.normalizeSongKey(title: t.title, artist: t.artist)
            if !k.isEmpty, keyToId[k] == nil { keyToId[k] = t.id }
        }
        var tasksByKey: [String: ChartImportTaskItem] = [:]
        for task in chartHub.importTasks {
            let k = MediaFileParser.normalizeSongKey(title: task.title, artist: task.artist)
            if !k.isEmpty, tasksByKey[k] == nil { tasksByKey[k] = task }
        }
        return tracks.map { item in
            var copy = item
            // Guard against server-side title-only false positives: if the server's jellyfinItemId
            // resolves to a known local track with a conflicting same-script artist, discard it.
            var discardedServerId = false
            if let serverId = copy.jellyfinItemId?.trimmed, !serverId.isEmpty,
               let localTrack = knownJellyfinById[serverId],
               ChartTrackMatchHelper.isServerMatchArtistConflict(externalArtist: copy.artist, localArtist: localTrack.artist) {
                copy.jellyfinItemId = nil
                discardedServerId = true
            }
            if discardedServerId && copy.importStatus == .DONE {
                copy.importStatus = .NONE
            }

            let songKey = MediaFileParser.normalizeSongKey(title: item.title, artist: item.artist)
            if (copy.jellyfinItemId?.trimmed.isEmpty ?? true), let localId = keyToId[songKey] {
                copy.jellyfinItemId = localId
                copy.importStatus = .DONE
            } else if (copy.jellyfinItemId?.trimmed.isEmpty ?? true),
                      let matched = ChartTrackMatchHelper.findBestJellyfinMatch(targetTitle: item.title, targetArtist: item.artist, candidates: pool) {
                copy.jellyfinItemId = matched.id
                copy.importStatus = .DONE
            }
            if let task = tasksByKey[songKey], (copy.jellyfinItemId?.trimmed.isEmpty ?? true) {
                copy.jellyfinItemId = task.jellyfinItemId ?? copy.jellyfinItemId
                if task.status != .NONE { copy.importStatus = task.status }
                copy.importProgress = task.progress
                copy.importTaskId = task.taskId
                let msg = task.errorMessage.trimmed.isEmpty ? task.message.trimmed : task.errorMessage.trimmed
                copy.importMessage = msg.isEmpty ? nil : msg
            }
            return copy
        }
    }

    public func playExternalSearchTrack(_ track: MusicChartTrack) {
        if let resolved = resolvePlayableChartTrack(track) {
            playTrackFromSearch(resolved)
            return
        }
        if track.isMatchedInLibrary && settings.jellyfinConfig.isConfigured {
            Task { [weak self] in
                guard let self else { return }
                if let found = await self.resolveTrackFromJellyfinServer(
                    title: track.title,
                    artist: track.artist,
                    album: track.album,
                    durationMs: track.durationMs,
                    coverUrl: track.coverUrl,
                    preferredItemId: track.jellyfinItemId
                ) {
                    self.backfillResolvedJellyfinId(
                        trackKey: track.uniqueKey,
                        title: track.title,
                        artist: track.artist,
                        jellyfinItemId: found.id,
                        taskId: track.importTaskId
                    )
                    self.playTrackFromSearch(found)
                } else {
                    self.toastMessage = "《\(track.title)》仍在 Jellyfin 扫描中，请稍后再试"
                }
            }
            return
        }
        toastMessage = "《\(track.title)》暂无可用试听流，请点击「补全」下载入库"
    }

    public func requestExternalTrackImport(_ track: MusicChartTrack) {
        submitChartImportInternal(
            trackKey: track.uniqueKey,
            title: track.title,
            artist: track.artist,
            album: track.album,
            coverUrl: track.coverUrl,
            sourceChartId: "external_search",
            sourceChartName: track.source.trimmed.isEmpty ? "外部扩展搜索" : "外部搜索 · \(track.source)",
            sourceRef: track.sourceRef,
            alreadyMatched: track.isMatchedInLibrary,
            inFlightStatus: track.importStatus.isInFlight ? track.importStatus : nil,
            replaceTaskId: nil
        )
    }

    private func submitChartImportInternal(
        trackKey: String,
        title: String,
        artist: String,
        album: String,
        coverUrl: String?,
        sourceChartId: String,
        sourceChartName: String,
        sourceRef: String?,
        alreadyMatched: Bool,
        inFlightStatus: ChartImportStatus?,
        replaceTaskId: String?
    ) {
        let cfg = settings.chartBridgeConfig
        guard cfg.isConfigured else {
            toastMessage = "请先在设置中配置榜单扩展服务"
            return
        }
        if alreadyMatched {
            toastMessage = "《\(title)》已在 Jellyfin 曲库中，点击即可无损播放"
            return
        }
        if let inFlight = inFlightStatus {
            toastMessage = "《\(title)》正在\(inFlight.label)，可在「补全进度」页查看详情"
            return
        }

        // Layer 1 anti-duplicate guard: in-flight submission lock per normalized song key
        let lockKey = MediaFileParser.normalizeSongKey(title: title, artist: artist)
        if !lockKey.isEmpty && inFlightImportSubmitKeys.contains(lockKey) {
            toastMessage = "《\(title)》正在提交补全，请勿重复点击"
            return
        }

        // Layer 2 anti-duplicate guard: existing blocking task (in-flight / DONE / NEEDS_REVIEW)
        if let blocking = ChartTrackMatchHelper.findBlockingExistingImportTask(
            title: title,
            artist: artist,
            tasks: chartHub.importTasks,
            ignoreTaskId: replaceTaskId
        ) {
            if blocking.status == .DONE {
                toastMessage = "《\(title)》已完成补全入库，无需重复提交"
            } else if blocking.status == .NEEDS_REVIEW {
                toastMessage = "《\(title)》正在等待人工审核确认，请前往「补全进度」处理"
            } else {
                toastMessage = "《\(title)》已在补全队列中（\(blocking.status.label)），请勿重复提交"
            }
            return
        }

        // Layer 3 anti-duplicate guard: already exists in loaded Jellyfin music library
        let localPool = (music.tracks + music.dailyPicks + music.favoriteTracks + music.recentTracks + mediaSearch.musicTracks)
            .filter { !$0.isChartPreview && !$0.isAudiobook }
        if let existingLocal = ChartTrackMatchHelper.findBestJellyfinMatch(targetTitle: title, targetArtist: artist, candidates: localPool) {
            backfillResolvedJellyfinId(trackKey: trackKey, title: title, artist: artist, jellyfinItemId: existingLocal.id)
            toastMessage = "《\(title)》已在 Jellyfin 曲库中，可直接无损播放"
            return
        }

        if !lockKey.isEmpty { inFlightImportSubmitKeys.insert(lockKey) }

        updateChartTrackInSelected(trackKey: trackKey, title: title, artist: artist) { cur in
            var copy = cur
            copy.importStatus = .PENDING
            copy.importProgress = nil
            copy.importMessage = "提交中..."
            return copy
        }

        Task {
            defer {
                if !lockKey.isEmpty { self.inFlightImportSubmitKeys.remove(lockKey) }
            }
            do {
                let result = try await self.chartBridge.requestTrackImport(
                    config: cfg,
                    title: title,
                    artist: artist,
                    album: album.trimmed.isEmpty ? nil : album,
                    sourceRef: sourceRef
                )
                let resolvedTaskId = !result.taskId.trimmed.isEmpty
                    ? result.taskId
                    : (replaceTaskId ?? "local_\(Date.nowMilliseconds)_\(abs(title.hashValue))")
                let now = Date.nowMilliseconds
                let defaultMsg = result.alreadyInLibrary ? "曲库已收录，可直接无损播放" : "已提交后台补全入库"
                let taskItem = ChartImportTaskItem(
                    taskId: resolvedTaskId,
                    trackKey: trackKey,
                    title: title,
                    artist: artist,
                    album: album,
                    coverUrl: coverUrl,
                    sourceChartId: sourceChartId,
                    sourceChartName: sourceChartName,
                    sourceRef: sourceRef,
                    status: result.status,
                    progress: result.status == .DONE ? 100 : nil,
                    message: result.message.trimmed.isEmpty ? defaultMsg : result.message,
                    errorMessage: result.errorMessage,
                    jellyfinItemId: result.jellyfinItemId,
                    createdAtMs: now,
                    updatedAtMs: now
                )
                self.upsertChartImportTask(taskItem, replaceTaskId: replaceTaskId)
                self.updateChartTrackInSelected(trackKey: trackKey, title: title, artist: artist) { cur in
                    var copy = cur
                    copy.jellyfinItemId = result.jellyfinItemId ?? cur.jellyfinItemId
                    copy.importStatus = result.status
                    copy.importTaskId = resolvedTaskId
                    let msg = result.errorMessage.trimmed.isEmpty ? result.message.trimmed : result.errorMessage.trimmed
                    copy.importMessage = msg.isEmpty ? nil : msg
                    return copy
                }

                let isImmediatelyDone = result.alreadyInLibrary || result.status == .DONE
                let autoSwitched = isImmediatelyDone
                    ? await self.resolveCompletedImportAndAutoUpgrade(
                        taskId: resolvedTaskId,
                        trackKey: trackKey,
                        title: title,
                        artist: artist,
                        album: album,
                        coverUrl: coverUrl,
                        preferredItemId: result.jellyfinItemId,
                        maxAttempts: 1
                    )
                    : false

                if autoSwitched {
                    self.toastMessage = "《\(title)》已在曲库中，已自动切换为无损音源"
                } else if result.status == .NEEDS_REVIEW {
                    self.toastMessage = result.message.trimmed.isEmpty ? "《\(title)》需人工审核确认（已记录到补全进度）" : result.message
                } else if result.status == .FAILED {
                    let detail = result.errorMessage.trimmed.isEmpty ? result.message : result.errorMessage
                    self.toastMessage = "《\(title)》补全失败：\(detail)"
                }

                if !result.taskId.trimmed.isEmpty && result.status.isInFlight {
                    self.startPollingChartImportTask(config: cfg, taskId: result.taskId, trackKey: trackKey, trackTitle: title)
                }
            } catch {
                self.updateChartTrackInSelected(trackKey: trackKey, title: title, artist: artist) { cur in
                    var copy = cur
                    copy.importStatus = .NONE
                    copy.importProgress = nil
                    copy.importMessage = nil
                    return copy
                }
                self.toastMessage = "提交补全失败：\(error.localizedDescription)"
            }
        }
    }

    internal func upsertChartImportTask(_ item: ChartImportTaskItem, replaceTaskId: String? = nil) {
        let targetKey = MediaFileParser.normalizeSongKey(title: item.title, artist: item.artist)
        let filtered = chartHub.importTasks.filter { existing in
            existing.taskId != item.taskId
                && (replaceTaskId == nil || existing.taskId != replaceTaskId)
                && MediaFileParser.normalizeSongKey(title: existing.title, artist: existing.artist) != targetKey
        }
        let nextList = Array(([item] + filtered).prefix(ChartImportTasksCodec.maxTasks))
        chartHub.importTasks = nextList
        persistChartImportTasks(nextList)
    }

    private func updateChartImportTaskById(_ taskId: String, transform: (ChartImportTaskItem) -> ChartImportTaskItem) {
        guard chartHub.importTasks.contains(where: { $0.taskId == taskId }) else { return }
        let next = chartHub.importTasks.map { $0.taskId == taskId ? transform($0) : $0 }
        chartHub.importTasks = next
        persistChartImportTasks(next)
    }

    public func refreshAllChartImportTasks(silentIfEmpty: Bool = false) {
        let cfg = settings.chartBridgeConfig
        guard cfg.isConfigured else { return }
        let inFlight = chartHub.importTasks.filter {
            !$0.taskId.trimmed.isEmpty && !$0.taskId.hasPrefix("local_")
                && ($0.status.isInFlight || $0.status == .NEEDS_REVIEW)
        }
        if inFlight.isEmpty {
            if !silentIfEmpty { toastMessage = "当前没有进行中的补全任务" }
            return
        }
        chartHub.isRefreshingImportTasks = true
        Task {
            var updatedCount = 0
            for task in inFlight {
                guard let poll = try? await self.chartBridge.pollImportTask(config: cfg, taskId: task.taskId) else { continue }
                updatedCount += 1
                self.applyPollResultToState(taskId: task.taskId, trackKey: task.trackKey, trackTitle: task.title, trackArtist: task.artist, poll: poll)
                let latestTask = self.chartHub.importTasks.first(where: { $0.taskId == task.taskId }) ?? task
                if poll.status == .DONE {
                    if latestTask.isReplaceSource {
                        await self.completeTrackSourceReplacement(
                            config: cfg,
                            task: latestTask,
                            initialItemId: poll.jellyfinItemId ?? latestTask.jellyfinItemId
                        )
                    } else {
                        let switched = await self.resolveCompletedImportAndAutoUpgrade(
                            taskId: latestTask.taskId,
                            trackKey: latestTask.trackKey,
                            title: latestTask.title,
                            artist: latestTask.artist,
                            album: latestTask.album,
                            coverUrl: latestTask.coverUrl,
                            preferredItemId: poll.jellyfinItemId ?? latestTask.jellyfinItemId,
                            maxAttempts: 2
                        )
                        if switched {
                            self.toastMessage = "《\(latestTask.title)》补全完成，已自动切换为无损音源"
                        }
                    }
                } else if poll.status == .NEEDS_REVIEW
                            && latestTask.isReplaceSource
                            && (latestTask.effectiveReviewType == .DUPLICATE_CONFLICT
                                || poll.reviewType == .DUPLICATE_CONFLICT
                                || !(poll.existingLibraryPath?.trimmed.isEmpty ?? true)) {
                    self.autoResolveReplaceConflict(config: cfg, task: latestTask)
                } else if poll.status.isInFlight && self.chartImportPollTasks[task.taskId] == nil {
                    self.startPollingChartImportTask(config: cfg, taskId: task.taskId, trackKey: task.trackKey, trackTitle: task.title)
                }
            }
            self.chartHub.isRefreshingImportTasks = false
        }
    }

    public func clearFinishedChartImportTasks() {
        let remaining = chartHub.importTasks.filter { $0.status.isInFlight }
        let removed = chartHub.importTasks.count - remaining.count
        guard removed > 0 else { return }
        chartHub.importTasks = remaining
        persistChartImportTasks(remaining)
    }

    internal func startPollingChartImportTask(
        config: ChartBridgeConfig,
        taskId: String,
        trackKey: String,
        trackTitle: String
    ) {
        guard !taskId.trimmed.isEmpty, !taskId.hasPrefix("local_") else { return }
        chartImportPollTasks[taskId]?.cancel()
        chartImportPollTasks[taskId] = Task { [weak self] in
            defer { self?.chartImportPollTasks.removeValue(forKey: taskId) }
            for attempt in 0..<60 {
                let waitNs: UInt64 = attempt < 15 ? 3_000_000_000 : 5_000_000_000
                try? await Task.sleep(nanoseconds: waitNs)
                guard !Task.isCancelled, let self else { return }
                guard let poll = try? await self.chartBridge.pollImportTask(config: config, taskId: taskId) else { continue }
                let taskRef = self.chartHub.importTasks.first(where: { $0.taskId == taskId })
                let effectiveTitle = taskRef?.title ?? trackTitle
                self.applyPollResultToState(
                    taskId: taskId,
                    trackKey: trackKey,
                    trackTitle: effectiveTitle,
                    trackArtist: taskRef?.artist ?? "",
                    poll: poll
                )
                let latestTask = self.chartHub.importTasks.first(where: { $0.taskId == taskId }) ?? taskRef
                switch poll.status {
                case .DONE:
                    if let replaceTask = latestTask, replaceTask.isReplaceSource {
                        await self.completeTrackSourceReplacement(
                            config: config,
                            task: replaceTask,
                            initialItemId: poll.jellyfinItemId ?? replaceTask.jellyfinItemId
                        )
                        return
                    }
                    let switched = await self.resolveCompletedImportAndAutoUpgrade(
                        taskId: taskId,
                        trackKey: trackKey,
                        title: effectiveTitle,
                        artist: latestTask?.artist ?? "",
                        album: latestTask?.album ?? "",
                        coverUrl: latestTask?.coverUrl,
                        preferredItemId: poll.jellyfinItemId ?? latestTask?.jellyfinItemId,
                        maxAttempts: 3
                    )
                    self.toastMessage = switched
                        ? "《\(effectiveTitle)》补全完成，已自动切换为无损音源"
                        : "《\(effectiveTitle)》补全入库完成，已解锁无损播放"
                    return
                case .NEEDS_REVIEW:
                    if let replaceTask = latestTask,
                       replaceTask.isReplaceSource,
                       replaceTask.effectiveReviewType == .DUPLICATE_CONFLICT
                        || poll.reviewType == .DUPLICATE_CONFLICT
                        || !(poll.existingLibraryPath?.trimmed.isEmpty ?? true) {
                        self.autoResolveReplaceConflict(config: config, task: replaceTask)
                        return
                    }
                    let reviewHint = poll.reviewType == .DUPLICATE_CONFLICT
                        ? "《\(effectiveTitle)》存在曲库重名冲突，请前往「补全进度」确认"
                        : "《\(effectiveTitle)》需要审核曲目信息，请前往「补全进度」确认"
                    self.toastMessage = reviewHint
                    return
                case .CANCELED:
                    self.toastMessage = latestTask?.isReplaceSource == true
                        ? "《\(effectiveTitle)》换源任务已取消"
                        : "《\(effectiveTitle)》补全任务已取消"
                    return
                case .FAILED:
                    let reason = poll.errorMessage ?? poll.message ?? "未找到可用音源"
                    self.toastMessage = latestTask?.isReplaceSource == true
                        ? "《\(effectiveTitle)》换源失败：\(reason)"
                        : "《\(effectiveTitle)》补全失败：\(reason)"
                    return
                case .NONE:
                    if let msg = poll.message, !msg.trimmed.isEmpty {
                        self.toastMessage = "《\(effectiveTitle)》：\(msg)"
                    }
                    return
                case .PENDING, .DOWNLOADING, .TAGGING, .MOVING, .SCANNING:
                    continue
                }
            }
        }
    }

    internal func applyPollResultToState(
        taskId: String,
        trackKey: String,
        trackTitle: String,
        trackArtist: String,
        poll: ChartImportPollResult
    ) {
        let now = Date.nowMilliseconds
        updateChartImportTaskById(taskId) { cur in
            var copy = cur
            if poll.status != .NONE { copy.status = poll.status }
            if let p = poll.progress {
                copy.progress = p
            } else if poll.status == .DONE {
                copy.progress = 100
            }
            if let jfId = poll.jellyfinItemId { copy.jellyfinItemId = jfId }
            if let msg = poll.message { copy.message = msg }
            if let err = poll.errorMessage {
                copy.errorMessage = err
            } else if poll.status != .FAILED {
                copy.errorMessage = ""
            }
            if poll.reviewType != .NONE {
                copy.reviewType = poll.reviewType
            } else if poll.status != .NEEDS_REVIEW {
                copy.reviewType = .NONE
            }
            if let path = poll.existingLibraryPath { copy.existingLibraryPath = path }
            if let m = poll.meta { copy.reviewMeta = m }
            if let s = poll.suggestion { copy.reviewSuggestion = s }
            copy.updatedAtMs = now
            return copy
        }
        if trackSourceReplace.activeTaskId == taskId {
            if poll.status != .NONE {
                trackSourceReplace.activeStatus = poll.status
            }
            if let p = poll.progress {
                trackSourceReplace.activeProgress = p
            } else if poll.status == .DONE {
                trackSourceReplace.activeProgress = 100
            }
            if let msg = (poll.errorMessage?.trimmed.nilIfEmpty ?? poll.message?.trimmed.nilIfEmpty) {
                trackSourceReplace.activeMessage = msg
            }
        }
        updateChartTrackInSelected(trackKey: trackKey, title: trackTitle, artist: trackArtist) { cur in
            var copy = cur
            if let jfId = poll.jellyfinItemId { copy.jellyfinItemId = jfId }
            if poll.status != .NONE { copy.importStatus = poll.status }
            if let p = poll.progress { copy.importProgress = p }
            if let msg = poll.errorMessage ?? poll.message { copy.importMessage = msg }
            return copy
        }
    }

    private func updateChartTrackInSelected(
        trackKey: String,
        title: String,
        artist: String,
        transform: (MusicChartTrack) -> MusicChartTrack
    ) {
        let targetNorm = MediaFileParser.normalizeSongKey(title: title, artist: artist)
        if !mediaSearch.externalTracks.isEmpty {
            mediaSearch.externalTracks = mediaSearch.externalTracks.map { track in
                let matches = track.uniqueKey == trackKey
                    || (!targetNorm.isEmpty && MediaFileParser.normalizeSongKey(title: track.title, artist: track.artist) == targetNorm)
                return matches ? transform(track) : track
            }
        }
        guard var curDetail = chartHub.selectedChart else { return }
        let updatedTracks = curDetail.tracks.map { track -> MusicChartTrack in
            let matches = track.uniqueKey == trackKey
                || (!targetNorm.isEmpty && MediaFileParser.normalizeSongKey(title: track.title, artist: track.artist) == targetNorm)
            return matches ? transform(track) : track
        }
        let nextMatched = updatedTracks.filter { !($0.jellyfinItemId?.trimmed.isEmpty ?? true) }.count
        curDetail.tracks = updatedTracks
        curDetail.matchedCount = max(curDetail.matchedCount, nextMatched)
        chartHub.selectedChart = curDetail
        chartHub.charts = chartHub.charts.map { summary in
            guard summary.id == curDetail.id else { return summary }
            var copy = summary
            copy.matchedCount = curDetail.effectiveMatchedCount
            return copy
        }
    }

    // MARK: - Sync Matched Chart Tracks to Private Jellyfin Playlist

    public func syncChartMatchedToJellyfinPlaylist() {
        let jfCfg = settings.jellyfinConfig
        guard let detail = chartHub.selectedChart else { return }
        guard jfCfg.isConfigured else {
            toastMessage = "请先在设置中配置 Jellyfin 服务"
            return
        }
        var seen = Set<String>()
        let matchedIds = detail.tracks.compactMap { $0.jellyfinItemId?.trimmed }.filter { !$0.isEmpty && seen.insert($0).inserted }
        guard !matchedIds.isEmpty else {
            toastMessage = "该榜单暂无已入库 Jellyfin 的曲目，无法创建歌单"
            return
        }
        guard !chartHub.isSyncingPlaylist else { return }
        chartHub.isSyncingPlaylist = true

        Task {
            let playlistName = "榜单 · \(detail.name)"
            var overview = "来自 \(detail.source.trimmed.isEmpty ? "热门榜单" : detail.source)"
            if !detail.updatedAt.trimmed.isEmpty {
                overview += " · 更新于 \(detail.updatedAt)"
            }
            overview += " · 收录 \(matchedIds.count) 首"
            do {
                let created = try await self.jellyfin.createPlaylist(
                    jfCfg,
                    name: playlistName,
                    itemIds: matchedIds,
                    isPublic: false,
                    overview: overview
                )
                if let refreshed = try? await self.jellyfin.fetchPlaylists(jfCfg, limit: 80) {
                    self.music.playlists = refreshed
                } else {
                    self.music.playlists = [created] + self.music.playlists.filter { $0.id != created.id }
                }
                self.chartHub.isSyncingPlaylist = false
                self.toastMessage = "已创建私有歌单「\(playlistName)」（共 \(matchedIds.count) 首）"
            } catch {
                self.chartHub.isSyncingPlaylist = false
                self.toastMessage = "同步歌单失败：\(error.localizedDescription)"
            }
        }
    }
}
