import Foundation

// MARK: - In-Player Track Source Replacement ("换源") (v1.0.19)
//
// Full 6-step iOS-native workflow aligned with Android v1.0.19:
// 1. Open frosted replacement sheet from MusicFullscreenStage with current "title + artist" prefilled.
// 2. Search external candidate sources via `music-bridge` (`GET /api/v1/search`) and audition them
//    on an isolated lightweight `TrackSourcePreviewEngine` (AVPlayer on iOS) without disturbing the
//    main playback queue, playback progress, Now Playing info, or synced lyrics.
// 3. Submit replacement (`POST /api/v1/requests` with `force: true` and candidate `sourceRef`).
// 4. Automatically confirm `duplicate_conflict` reviews via `POST /resolve` (`action = "replace"`),
//    delegating old-file replacement & Jellyfin playlist migration to `music-bridge`.
// 5. Handle Jellyfin's 2~5s async library-scan window when format/path changes by re-polling
//    `GET /requests/{taskId}` and verifying via `fetchTrackById` / Jellyfin search (up to 3 retries).
// 6. Evict local audio stream cache & cached lyrics for both old & new IDs, silently refresh the
//    library, preserve favorite state (including server sync on ID change), and hot-swap playback
//    seamlessly if the replaced track is currently playing.

extension NeonAuraStore {

    internal func configureTrackSourcePreview() {
        trackSourcePreviewEngine?.onStateChange = { [weak self] preview in
            guard let self else { return }
            self.trackSourceReplace.previewCandidateKey = preview.activeCandidateKey
            self.trackSourceReplace.isPreviewBuffering = preview.isBuffering
            self.trackSourceReplace.isPreviewPlaying = preview.isPlaying
            if let err = preview.errorMessage?.trimmed, !err.isEmpty {
                self.toastMessage = err
            }
        }
    }

    internal func stopSourcePreviewIfActive() {
        trackSourcePreviewEngine?.stopAndRelease()
        if trackSourceReplace.previewCandidateKey != nil
            || trackSourceReplace.isPreviewBuffering
            || trackSourceReplace.isPreviewPlaying {
            trackSourceReplace.previewCandidateKey = nil
            trackSourceReplace.isPreviewBuffering = false
            trackSourceReplace.isPreviewPlaying = false
        }
    }

    public func openTrackSourceReplaceSheet(_ track: JellyfinTrack) {
        let cfg = settings.chartBridgeConfig
        guard cfg.isConfigured else {
            toastMessage = "请先在设置中配置音乐扩展服务"
            return
        }
        guard !track.isAudiobook && !track.isChartPreview else {
            toastMessage = "当前曲目不支持替换音源"
            return
        }
        stopSourcePreviewIfActive()
        let cleanTitle = track.title.trimmed
        let cleanArtist = track.artist.trimmed == "未知歌手" ? "" : track.artist.trimmed
        let defaultQuery = [cleanTitle, cleanArtist].filter { !$0.isEmpty }.joined(separator: " ")

        trackSourceReplace.targetTrack = track
        trackSourceReplace.query = defaultQuery
        trackSourceReplace.candidates = []
        trackSourceReplace.availableSources = []
        trackSourceReplace.selectedSourceGroup = "all"
        trackSourceReplace.isSearching = false
        trackSourceReplace.searchAttempted = false
        trackSourceReplace.searchError = nil
        trackSourceReplace.searchUnsupported = false
        trackSourceReplace.previewCandidateKey = nil
        trackSourceReplace.isPreviewBuffering = false
        trackSourceReplace.isPreviewPlaying = false

        if !defaultQuery.isEmpty {
            searchReplacementCandidates(defaultQuery)
        }
    }

    public func closeTrackSourceReplaceSheet() {
        replaceSourceSearchTask?.cancel()
        replaceSourceSearchTask = nil
        stopSourcePreviewIfActive()
        trackSourceReplace.targetTrack = nil
        trackSourceReplace.isSearching = false
        trackSourceReplace.previewCandidateKey = nil
        trackSourceReplace.isPreviewBuffering = false
        trackSourceReplace.isPreviewPlaying = false
    }

    public func updateReplaceSourceQuery(_ query: String) {
        trackSourceReplace.query = query
    }

    public func searchReplacementCandidates(_ rawQuery: String? = nil) {
        let cleanQuery = (rawQuery ?? trackSourceReplace.query).trimmed
        guard !cleanQuery.isEmpty else { return }
        let cfg = settings.chartBridgeConfig
        guard cfg.isConfigured else {
            toastMessage = "请先在设置中配置音乐扩展服务"
            return
        }

        replaceSourceSearchTask?.cancel()
        stopSourcePreviewIfActive()
        trackSourceReplace.query = cleanQuery
        trackSourceReplace.availableSources = []
        trackSourceReplace.selectedSourceGroup = "all"
        trackSourceReplace.isSearching = true
        trackSourceReplace.searchAttempted = true
        trackSourceReplace.searchError = nil
        trackSourceReplace.searchUnsupported = false

        replaceSourceSearchTask = Task { [weak self] in
            guard let self else { return }
            do {
                let response = try await self.chartBridge.searchExternalTracksResponse(
                    config: cfg,
                    query: cleanQuery,
                    limit: 50
                )
                guard !Task.isCancelled else { return }
                guard self.trackSourceReplace.query.trimmed == cleanQuery else { return }
                let sources = response.availableSources.isEmpty
                    ? ChartBridgeClient.deriveAvailableSourcesFromTracks(response.tracks)
                    : response.availableSources
                self.trackSourceReplace.candidates = response.tracks
                self.trackSourceReplace.availableSources = sources
                self.trackSourceReplace.selectedSourceGroup = "all"
                self.trackSourceReplace.isSearching = false
                self.trackSourceReplace.searchError = nil
                self.trackSourceReplace.searchUnsupported = false
            } catch is CancellationError {
            } catch let unavailable as ExternalSearchEndpointUnavailableError {
                guard self.trackSourceReplace.query.trimmed == cleanQuery else { return }
                self.trackSourceReplace.candidates = []
                self.trackSourceReplace.availableSources = []
                self.trackSourceReplace.selectedSourceGroup = "all"
                self.trackSourceReplace.isSearching = false
                self.trackSourceReplace.searchUnsupported = true
                self.trackSourceReplace.searchError = unavailable.message
            } catch {
                guard self.trackSourceReplace.query.trimmed == cleanQuery else { return }
                self.trackSourceReplace.candidates = []
                self.trackSourceReplace.availableSources = []
                self.trackSourceReplace.selectedSourceGroup = "all"
                self.trackSourceReplace.isSearching = false
                self.trackSourceReplace.searchError = error.localizedDescription.trimmed.isEmpty
                    ? "检索候选音源失败"
                    : error.localizedDescription
            }
        }
    }

    public func selectReplaceSourceGroup(_ groupKey: String) {
        let rawKey = groupKey.trimmed.lowercased()
        let normalized = rawKey.isEmpty ? "all" : rawKey
        trackSourceReplace.selectedSourceGroup = normalized
        guard normalized != "all" else { return }

        let cleanQuery = trackSourceReplace.query.trimmed
        let cfg = settings.chartBridgeConfig
        guard !cleanQuery.isEmpty, cfg.isConfigured, !trackSourceReplace.isSearching else { return }

        let localCount = trackSourceReplace.candidates.filter { $0.resolvedSourceGroup == normalized }.count
        let reportedCount = trackSourceReplace.availableSources.first(where: { $0.key == normalized })?.count ?? 0
        guard localCount == 0 || (reportedCount > 0 && localCount < reportedCount) else { return }

        replaceSourceSearchTask?.cancel()
        trackSourceReplace.isSearching = true
        trackSourceReplace.searchError = nil

        replaceSourceSearchTask = Task { [weak self] in
            guard let self else { return }
            do {
                let response = try await self.chartBridge.searchExternalTracksResponse(
                    config: cfg,
                    query: cleanQuery,
                    limit: 50,
                    sourceFilter: normalized
                )
                guard !Task.isCancelled else { return }
                guard self.trackSourceReplace.query.trimmed == cleanQuery else { return }
                let merged = Self.mergeExternalTracks(
                    existing: self.trackSourceReplace.candidates,
                    incoming: response.tracks
                )
                self.trackSourceReplace.candidates = merged
                self.trackSourceReplace.availableSources = Self.refreshSourceOptionCounts(
                    options: self.trackSourceReplace.availableSources,
                    tracks: merged,
                    updatedGroup: normalized
                )
                self.trackSourceReplace.isSearching = false
            } catch is CancellationError {
            } catch {
                guard self.trackSourceReplace.query.trimmed == cleanQuery else { return }
                self.trackSourceReplace.isSearching = false
                if localCount == 0 {
                    self.trackSourceReplace.searchError = error.localizedDescription.trimmed.isEmpty
                        ? "检索候选音源失败"
                        : error.localizedDescription
                }
            }
        }
    }

    public func togglePreviewReplacementCandidate(_ candidate: MusicChartTrack) {
        guard let streamUrl = candidate.streamUrl?.trimmed, !streamUrl.isEmpty else {
            toastMessage = "该候选源暂不支持在线试听，可直接点击「替换」"
            return
        }
        guard let previewEngine = trackSourcePreviewEngine else {
            toastMessage = "试听播放器暂不可用，可直接点击「替换」"
            return
        }
        if trackSourceReplace.previewCandidateKey == candidate.uniqueKey
            && (trackSourceReplace.isPreviewPlaying || trackSourceReplace.isPreviewBuffering) {
            stopSourcePreviewIfActive()
            return
        }
        // Pause main playback cleanly without touching queue, progress, or lyrics.
        if playerState.isPlaying {
            pause()
        }
        configureTrackSourcePreview()
        let bearer = ChartBridgeClient.buildBearerAuthHeader(settings.chartBridgeConfig.token)
        previewEngine.togglePreview(
            candidateKey: candidate.uniqueKey,
            streamUrl: streamUrl,
            authHeader: bearer.isEmpty ? nil : bearer
        )
    }

    public func submitTrackSourceReplacement(targetTrack: JellyfinTrack, candidate: MusicChartTrack) {
        let cfg = settings.chartBridgeConfig
        guard cfg.isConfigured else {
            toastMessage = "请先在设置中配置音乐扩展服务"
            return
        }
        guard !trackSourceReplace.isSubmitting else { return }
        if trackSourceReplace.isReplacingTrack(targetTrack.id) {
            toastMessage = "《\(targetTrack.title)》正在换源中，请稍候"
            return
        }
        stopSourcePreviewIfActive()

        let effectiveTitle = targetTrack.title.trimmed.isEmpty ? candidate.title.trimmed : targetTrack.title.trimmed
        let rawTargetArtist = targetTrack.artist.trimmed
        let effectiveArtist = (rawTargetArtist.isEmpty || rawTargetArtist == "未知歌手")
            ? candidate.artist.trimmed
            : rawTargetArtist
        let effectiveAlbum = targetTrack.album.trimmed.isEmpty ? candidate.album.trimmed : targetTrack.album.trimmed

        trackSourceReplace.isSubmitting = true
        trackSourceReplace.activeTargetTrackId = targetTrack.id
        trackSourceReplace.activeCandidateTitle = candidate.title.trimmed.isEmpty ? effectiveTitle : candidate.title.trimmed
        trackSourceReplace.activeStatus = .PENDING
        trackSourceReplace.activeProgress = nil
        trackSourceReplace.activeMessage = "正在提交换源任务..."

        Task { [weak self] in
            guard let self else { return }
            do {
                let result = try await self.chartBridge.requestTrackImport(
                    config: cfg,
                    title: effectiveTitle,
                    artist: effectiveArtist,
                    album: effectiveAlbum.isEmpty ? nil : effectiveAlbum,
                    sourceRef: candidate.sourceRef,
                    force: true
                )
                let resolvedTaskId = !result.taskId.trimmed.isEmpty
                    ? result.taskId.trimmed
                    : "local_replace_\(Date.nowMilliseconds)_\(abs(targetTrack.id.hashValue))"
                let now = Date.nowMilliseconds
                let sourceLabel = candidate.source.trimmed.isEmpty ? "外部音源" : candidate.source.trimmed
                let trackKey = "replace:\(targetTrack.id):\(candidate.uniqueKey)"
                let taskItem = ChartImportTaskItem(
                    taskId: resolvedTaskId,
                    trackKey: trackKey,
                    title: effectiveTitle,
                    artist: effectiveArtist.isEmpty ? "未知歌手" : effectiveArtist,
                    album: effectiveAlbum,
                    coverUrl: targetTrack.imageUrl ?? candidate.coverUrl,
                    sourceChartId: "replace_source",
                    sourceChartName: "换源 · \(sourceLabel)",
                    sourceRef: candidate.sourceRef,
                    status: result.status,
                    progress: result.status == .DONE ? 100 : nil,
                    message: result.message.trimmed.isEmpty ? "正在下载替换音源..." : result.message,
                    errorMessage: result.errorMessage,
                    jellyfinItemId: result.jellyfinItemId,
                    isReplaceSource: true,
                    replaceTargetTrackId: targetTrack.id,
                    replaceTargetContainer: targetTrack.container,
                    createdAtMs: now,
                    updatedAtMs: now
                )
                self.upsertChartImportTask(taskItem)
                self.autoResolvedReplaceTaskIds.remove(resolvedTaskId)
                self.completedReplaceTaskIds.remove(resolvedTaskId)

                self.trackSourceReplace.isSubmitting = false
                self.trackSourceReplace.activeTaskId = resolvedTaskId
                self.trackSourceReplace.activeTargetTrackId = targetTrack.id
                self.trackSourceReplace.activeStatus = result.status
                self.trackSourceReplace.activeProgress = result.status == .DONE ? 100 : nil
                self.trackSourceReplace.activeMessage = result.errorMessage.trimmed.isEmpty
                    ? (result.message.trimmed.isEmpty ? "已提交换源任务，正在处理..." : result.message)
                    : result.errorMessage

                self.log("已提交换源任务：《\(effectiveTitle)》taskId=\(resolvedTaskId) status=\(result.status.wireValue)")

                switch result.status {
                case .DONE:
                    await self.completeTrackSourceReplacement(
                        config: cfg,
                        task: taskItem,
                        initialItemId: result.jellyfinItemId
                    )
                case .NEEDS_REVIEW:
                    self.autoResolveReplaceConflict(config: cfg, task: taskItem)
                case .FAILED:
                    let reason = result.errorMessage.trimmed.isEmpty
                        ? (result.message.trimmed.isEmpty ? "未找到可用替换音源" : result.message)
                        : result.errorMessage
                    self.toastMessage = "《\(effectiveTitle)》换源失败：\(reason)"
                default:
                    if !result.taskId.trimmed.isEmpty && result.status.isInFlight {
                        self.startPollingChartImportTask(
                            config: cfg,
                            taskId: result.taskId.trimmed,
                            trackKey: trackKey,
                            trackTitle: effectiveTitle
                        )
                    }
                }
            } catch {
                let errMsg = error.localizedDescription.trimmed.isEmpty ? "提交换源任务失败" : error.localizedDescription
                self.trackSourceReplace.isSubmitting = false
                self.trackSourceReplace.activeStatus = .FAILED
                self.trackSourceReplace.activeMessage = errMsg
                self.toastMessage = "提交换源失败：\(errMsg)"
            }
        }
    }

    internal func autoResolveReplaceConflict(config: ChartBridgeConfig, task: ChartImportTaskItem) {
        let taskId = task.taskId.trimmed
        guard !taskId.isEmpty, !taskId.hasPrefix("local_") else { return }
        guard autoResolvedReplaceTaskIds.insert(taskId).inserted else { return }

        chartHub.busyTaskIds.insert(taskId)
        if trackSourceReplace.activeTaskId == taskId {
            trackSourceReplace.activeStatus = .MOVING
            trackSourceReplace.activeMessage = "正在确认替换旧音源并迁移歌单..."
        }

        Task { [weak self] in
            guard let self else { return }
            defer { self.chartHub.busyTaskIds.remove(taskId) }
            do {
                let poll = try await self.chartBridge.resolveImportConflict(
                    config: config,
                    taskId: taskId,
                    action: "replace"
                )
                self.applyPollResultToState(
                    taskId: taskId,
                    trackKey: task.trackKey,
                    trackTitle: task.title,
                    trackArtist: task.artist,
                    poll: poll
                )
                let latestTask = self.chartHub.importTasks.first(where: { $0.taskId == taskId }) ?? task
                if poll.status == .DONE {
                    await self.completeTrackSourceReplacement(
                        config: config,
                        task: latestTask,
                        initialItemId: poll.jellyfinItemId ?? latestTask.jellyfinItemId
                    )
                } else if poll.status.isInFlight {
                    self.startPollingChartImportTask(
                        config: config,
                        taskId: taskId,
                        trackKey: latestTask.trackKey,
                        trackTitle: latestTask.title
                    )
                } else if poll.status == .NEEDS_REVIEW && latestTask.effectiveReviewType == .METADATA {
                    self.toastMessage = "《\(latestTask.title)》需要补充元数据审核，请在「补全进度」确认"
                }
            } catch {
                self.autoResolvedReplaceTaskIds.remove(taskId)
                let reason = error.localizedDescription.trimmed.isEmpty ? "自动确认替换失败" : error.localizedDescription
                if self.trackSourceReplace.activeTaskId == taskId {
                    self.trackSourceReplace.activeStatus = .NEEDS_REVIEW
                    self.trackSourceReplace.activeMessage = reason
                }
                self.toastMessage = "《\(task.title)》自动确认替换失败，可在「补全进度」手动处理"
            }
        }
    }

    internal func completeTrackSourceReplacement(
        config: ChartBridgeConfig,
        task: ChartImportTaskItem,
        initialItemId: String?
    ) async {
        let taskId = task.taskId.trimmed
        if !taskId.isEmpty {
            guard completedReplaceTaskIds.insert(taskId).inserted else { return }
        }

        let jfCfg = settings.jellyfinConfig
        guard jfCfg.isConfigured else {
            toastMessage = "《\(task.title)》新音源已入库"
            return
        }

        let oldId = task.replaceTargetTrackId?.trimmed ?? ""
        let oldContainer = task.replaceTargetContainer?.trimmed ?? ""
        let selectedLibId = music.selectedLibraryId

        var candidateId = initialItemId?.trimmed.nilIfEmpty ?? task.jellyfinItemId?.trimmed.nilIfEmpty
        var resolvedTrack: JellyfinTrack? = nil

        // Handle Jellyfin's 2~5s async library scan window when format/path changes
        for attempt in 0...3 {
            if attempt > 0 {
                if trackSourceReplace.activeTaskId == taskId {
                    trackSourceReplace.activeStatus = .SCANNING
                    trackSourceReplace.activeMessage = "等待 Jellyfin 扫库索引新音源 (\(attempt)/3)..."
                }
                try? await Task.sleep(nanoseconds: 2_000_000_000)
                if !taskId.isEmpty && !taskId.hasPrefix("local_") {
                    if let polled = try? await chartBridge.pollImportTask(config: config, taskId: taskId),
                       let freshId = polled.jellyfinItemId?.trimmed.nilIfEmpty {
                        candidateId = freshId
                    }
                }
            }

            if let id = candidateId, !id.isEmpty {
                if let directTrack = try? await jellyfin.fetchTrackById(jfCfg, itemId: id) {
                    let isNewId = oldId.isEmpty || directTrack.id != oldId
                    let containerChanged = !oldContainer.isEmpty
                        && (directTrack.container?.trimmed ?? "").caseInsensitiveCompare(oldContainer) != .orderedSame
                    // If neither ItemId nor container changed on the first check, wait one 2s scan cycle
                    // in case Jellyfin hasn't indexed the replaced file yet.
                    if isNewId || containerChanged || attempt >= 1 {
                        resolvedTrack = directTrack
                        break
                    }
                }
            }

            if let searched = try? await jellyfin.fetchTracks(
                jfCfg,
                parentId: selectedLibId,
                searchTerm: task.title.trimmed,
                limit: 25
            ) {
                let newIdOnly = oldId.isEmpty ? searched : searched.filter { $0.id != oldId }
                let preferNewIdPool = newIdOnly.isEmpty ? searched : newIdOnly
                if let matched = ChartTrackMatchHelper.findBestJellyfinMatch(
                    targetTitle: task.title,
                    targetArtist: task.artist,
                    candidates: preferNewIdPool
                ) {
                    if oldId.isEmpty || matched.id != oldId || attempt >= 2 {
                        resolvedTrack = matched
                        break
                    }
                }
            }
        }

        if resolvedTrack == nil {
            resolvedTrack = await resolveTrackFromJellyfinServer(
                title: task.title,
                artist: task.artist,
                album: task.album,
                coverUrl: task.coverUrl,
                preferredItemId: candidateId
            )
        }

        // Targeted local cache eviction (audio stream + cached lyrics) for both old & new IDs
        var idsToEvict = Set<String>()
        if !oldId.isEmpty { idsToEvict.insert(oldId) }
        if let newId = resolvedTrack?.id.trimmed, !newId.isEmpty { idsToEvict.insert(newId) }
        if let candId = candidateId?.trimmed, !candId.isEmpty { idsToEvict.insert(candId) }

        for id in idsToEvict {
            _ = audioStreamCache.removeTrack(trackId: id)
            offlineCatalogStore.removeLyrics(trackId: id)
        }
        refreshMusicCacheStats()

        guard let finalTrack = resolvedTrack else {
            if trackSourceReplace.activeTaskId == taskId {
                trackSourceReplace.activeStatus = .DONE
                trackSourceReplace.activeProgress = 100
                trackSourceReplace.activeMessage = "已替换源文件，等待曲库刷新"
            }
            loadMusicHub(userInitiatedRefresh: false, silentBackgroundRefresh: true)
            toastMessage = "《\(task.title)》新音源已归档，Jellyfin 仍在扫库，正在刷新曲库"
            return
        }

        backfillResolvedJellyfinId(
            trackKey: task.trackKey,
            title: task.title,
            artist: task.artist,
            jellyfinItemId: finalTrack.id,
            taskId: taskId.isEmpty ? nil : taskId
        )

        let hotSwapped = applyReplacedTrackEverywhere(
            oldTrackId: oldId.isEmpty ? nil : oldId,
            targetTitle: task.title,
            targetArtist: task.artist,
            newTrack: finalTrack
        )

        loadMusicHub(userInitiatedRefresh: false, silentBackgroundRefresh: true)

        if trackSourceReplace.activeTaskId == taskId {
            trackSourceReplace.activeStatus = .DONE
            trackSourceReplace.activeProgress = 100
            trackSourceReplace.activeMessage = "换源完成"
        }

        let fmtTag = MediaFileParser.formatShortContainer(finalTrack.container, preferAudio: true)
            .map { " (\($0))" } ?? ""
        log("换源完成：《\(finalTrack.title)》oldId=\(oldId) -> newId=\(finalTrack.id)\(fmtTag) hotSwapped=\(hotSwapped)")
        toastMessage = hotSwapped
            ? "《\(finalTrack.title)》已替换为新音源\(fmtTag) 并无缝续播"
            : "《\(finalTrack.title)》已替换为新音源\(fmtTag) 并刷新曲库"
    }

    /// Replaces every reference to the old track across queue, library lists, collection detail,
    /// favorites, and search results, invalidates session caches, syncs favorite status when the
    /// Jellyfin ItemId changed, and seamlessly hot-swaps playback if this is the active track.
    @discardableResult
    public func applyReplacedTrackEverywhere(
        oldTrackId: String?,
        targetTitle: String,
        targetArtist: String,
        newTrack: JellyfinTrack
    ) -> Bool {
        libraryCatalogCache.clear()
        collectionDetailCache.clear()

        let cleanOldId = oldTrackId?.trimmed ?? ""
        let targetNorm = MediaFileParser.normalizeSongKey(title: targetTitle, artist: targetArtist)

        func matchesTarget(_ item: JellyfinTrack) -> Bool {
            if item.isChartPreview || item.isAudiobook { return false }
            if !cleanOldId.isEmpty && item.id == cleanOldId { return true }
            if item.id == newTrack.id { return true }
            if cleanOldId.isEmpty && !targetNorm.isEmpty {
                return MediaFileParser.normalizeSongKey(title: item.title, artist: item.artist) == targetNorm
            }
            return false
        }

        let wasFavorite = newTrack.isFavorite
            || (!cleanOldId.isEmpty && music.favoriteTracks.contains(where: { $0.id == cleanOldId }))
            || music.queue.contains(where: { matchesTarget($0) && $0.isFavorite })
            || music.tracks.contains(where: { matchesTarget($0) && $0.isFavorite })
            || music.collectionTracks.contains(where: { matchesTarget($0) && $0.isFavorite })

        var upgraded = newTrack
        upgraded.isFavorite = wasFavorite

        func replaceInList(_ list: [JellyfinTrack]) -> [JellyfinTrack] {
            list.map { item in
                guard matchesTarget(item) else { return item }
                var next = upgraded
                next.playlistItemId = item.playlistItemId ?? upgraded.playlistItemId
                return next
            }
        }

        let oldQueue = music.queue
        let activeIdx = music.currentIndex
        var replacedCurrent = false
        let nextQueue = oldQueue.enumerated().map { idx, item -> JellyfinTrack in
            guard matchesTarget(item) else { return item }
            if idx == activeIdx { replacedCurrent = true }
            var next = upgraded
            next.playlistItemId = item.playlistItemId ?? upgraded.playlistItemId
            return next
        }

        music.queue = nextQueue
        music.tracks = replaceInList(music.tracks)
        music.collectionTracks = replaceInList(music.collectionTracks)
        music.dailyPicks = replaceInList(music.dailyPicks)
        music.recentTracks = replaceInList(music.recentTracks)
        music.favoriteTracks = replaceInList(music.favoriteTracks)
        if !mediaSearch.musicTracks.isEmpty {
            mediaSearch.musicTracks = replaceInList(mediaSearch.musicTracks)
        }

        // Sync favorite flag to Jellyfin when the replaced file received a new ItemId
        if wasFavorite && !cleanOldId.isEmpty && cleanOldId != upgraded.id && settings.jellyfinConfig.isConfigured {
            let jfCfg = settings.jellyfinConfig
            let newId = upgraded.id
            Task { [weak self] in
                guard let self else { return }
                _ = try? await self.jellyfin.setItemFavorite(jfCfg, itemId: newId, favorite: true)
            }
        }

        if replacedCurrent && appMode == .MUSIC && nextQueue.indices.contains(activeIdx) {
            let livePos = playerState.positionMs
            let liveDur = playerState.durationMs
            let keepPosition = playerState.isPlaying
                && livePos > 3_000
                && (liveDur <= 0 || livePos < liveDur - 6_000)
            music.currentLyrics = []
            loadMusicTrack(nextQueue[activeIdx], startPositionOverrideMs: keepPosition ? livePos : 0)
            schedulePersistSession()
            return true
        }

        schedulePersistSession()
        return false
    }
}
