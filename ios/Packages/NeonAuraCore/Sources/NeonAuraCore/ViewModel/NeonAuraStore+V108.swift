import Foundation

extension NeonAuraStore {

    // MARK: - Per-Library Queue Isolation (v1.0.6)

    internal func currentMusicLivePositionMs() -> Int64 {
        guard let current = music.currentTrack else { return 0 }
        let livePos = appMode == .MUSIC ? playerState.positionMs : 0
        if pendingRestoredLibraryTrackId == current.id && livePos <= 0 {
            return pendingRestoredPositionMs
        }
        if livePos > 0 { return livePos }
        return current.playbackPositionMs
    }

    internal func performSelectMusicLibrary(id libraryId: String?) {
        let previousLibId = music.selectedLibraryId
        let targetLib = music.libraries.first(where: { $0.id == libraryId })
        let isTargetAudiobook = targetLib.map { $0.isAudiobook || $0.name.contains("书") || $0.name.contains("听") } ?? false
        let libName = targetLib?.name ?? "全部音频库"
        log("切换 Jellyfin 媒体库：\(libName)")

        audiobookSearchTask?.cancel()
        audiobookSegmentTask?.cancel()
        suggestionSearchTask?.cancel()
        catalogSearchTask?.cancel()
        libraryLoadTask?.cancel()
        librarySectionLoadTask?.cancel()
        cancelDrillDownAndPaginationTasks()
        collectionLoadEpoch += 1
        audiobookDetail = AudiobookDetailState()
        mediaSearch = MediaSearchUiState()
        if !isTargetAudiobook && selectedTab == .PODCASTS {
            selectedTab = .DISCOVER
        }
        if isTargetAudiobook && chartHub.selectedChart != nil {
            closeMusicChart()
        }

        let cfg = settings.jellyfinConfig
        let accountScope = cfg.isConfigured ? ensureCacheAccountScope(cfg) : ""

        if previousLibId != libraryId {
            // Snapshot outgoing library catalog before switching so returning is instantaneous
            if !accountScope.isEmpty {
                let outgoingCatalog = LibraryCatalogSnapshot(
                    libraryId: previousLibId,
                    playlists: music.playlists,
                    dailyPicks: music.dailyPicks,
                    recentTracks: music.recentTracks,
                    latestAlbums: music.latestAlbums,
                    artists: music.artists,
                    artistsTotalCount: music.artistsTotalCount,
                    hasMoreArtists: music.hasMoreArtists,
                    albums: music.albums,
                    albumsTotalCount: music.albumsTotalCount,
                    hasMoreAlbums: music.hasMoreAlbums,
                    tracks: music.tracks,
                    tracksTotalCount: music.tracksTotalCount,
                    hasMoreTracks: music.hasMoreTracks,
                    cachedAtMs: music.lastSyncAtMs > 0 ? music.lastSyncAtMs : Date.nowMilliseconds
                )
                if outgoingCatalog.hasContent {
                    libraryCatalogCache.put(
                        MediaCacheKeys.libraryKey(accountScope: accountScope, libraryId: previousLibId),
                        value: outgoingCatalog
                    )
                }
            }

            let outgoingTrack = music.currentTrack
            let savedOutgoingPos = currentMusicLivePositionMs()

            if appMode == .MUSIC {
                playerEngine.pause()
                playerEngine.stop()
            }

            if cfg.isConfigured, let outgoingTrack, !outgoingTrack.isChartPreview, savedOutgoingPos > 0 {
                Task { [jellyfin] in
                    try? await jellyfin.reportPlaybackProgress(cfg, itemId: outgoingTrack.id, positionMs: savedOutgoingPos, paused: true)
                }
            }

            let outgoingSnapshot = LibraryPlaybackSnapshot(
                queue: music.queue,
                currentIndex: music.currentIndex,
                playMode: music.playMode,
                playbackSpeed: music.playbackSpeed,
                savedPositionMs: savedOutgoingPos,
                currentLyrics: music.currentLyrics,
                audiobookQueueWindow: music.audiobookQueueWindow
            )
            let restored = libraryQueueStore.switchLibrary(
                from: previousLibId,
                to: libraryId,
                outgoingSnapshot: outgoingSnapshot
            )

            music.queue = restored.queue
            music.currentIndex = restored.currentIndex
            music.playMode = restored.playMode
            music.playbackSpeed = restored.playbackSpeed
            music.currentLyrics = restored.currentLyrics
            music.audiobookQueueWindow = restored.audiobookQueueWindow

            if let restoredTrack = restored.queue.indices.contains(restored.currentIndex) ? restored.queue[restored.currentIndex] : nil {
                pendingRestoredLibraryTrackId = restoredTrack.id
                pendingRestoredPositionMs = restored.savedPositionMs
                if appMode == .MUSIC {
                    playerEngine.setSpeed(restored.playbackSpeed)
                    playerEngine.setPausedSnapshotPosition(positionMs: restored.savedPositionMs, durationMs: restoredTrack.durationMs)
                }
            } else {
                pendingRestoredLibraryTrackId = nil
                pendingRestoredPositionMs = 0
                if appMode == .MUSIC {
                    playerEngine.setSpeed(restored.playbackSpeed)
                }
            }
        }

        music.selectedLibraryId = libraryId
        if isTargetAudiobook {
            music.librarySection = .ALBUMS
        }
        music.selectedArtist = nil
        music.selectedArtistAlbums = []
        music.selectedAlbum = nil
        music.selectedPlaylist = nil
        music.searchQuery = ""
        music.detailSearchQuery = ""
        clearCollectionDetailState()
        music.isLoadingMoreAlbums = false
        music.isLoadingMoreArtists = false
        music.isLoadingMoreTracks = false

        let cachedTarget: LibraryCatalogSnapshot? = !accountScope.isEmpty
            ? libraryCatalogCache.get(MediaCacheKeys.libraryKey(accountScope: accountScope, libraryId: libraryId))
            : nil

        if let cachedTarget, cachedTarget.hasContent {
            let favIds = Set(music.favoriteTracks.map(\.id))
            music.playlists = cachedTarget.playlists
            music.dailyPicks = reconcileTrackList(cachedTarget.dailyPicks, favIds: favIds)
            music.recentTracks = reconcileTrackList(cachedTarget.recentTracks, favIds: favIds)
            music.latestAlbums = cachedTarget.latestAlbums
            music.artists = cachedTarget.artists
            music.artistsTotalCount = cachedTarget.artistsTotalCount
            music.hasMoreArtists = cachedTarget.hasMoreArtists
            music.albums = cachedTarget.albums
            music.albumsTotalCount = cachedTarget.albumsTotalCount
            music.hasMoreAlbums = cachedTarget.hasMoreAlbums
            music.tracks = reconcileTrackList(cachedTarget.tracks, favIds: favIds)
            music.tracksTotalCount = cachedTarget.tracksTotalCount
            music.hasMoreTracks = cachedTarget.hasMoreTracks
            music.isLoading = false
            music.error = nil
            music.lastSyncAtMs = cachedTarget.cachedAtMs
        } else if previousLibId != libraryId {
            // Clear outgoing library content immediately so Music and Audiobook never bleed across switches
            music.dailyPicks = []
            music.recentTracks = []
            music.latestAlbums = []
            music.artists = []
            music.artistsTotalCount = 0
            music.hasMoreArtists = false
            music.albums = []
            music.albumsTotalCount = 0
            music.hasMoreAlbums = false
            music.tracks = []
            music.tracksTotalCount = 0
            music.hasMoreTracks = false
            music.isLoading = cfg.isConfigured
            music.error = nil
        }

        schedulePersistSession(immediate: true)

        if let cachedTarget, cachedTarget.hasContent {
            if libraryCatalogCache.isStale(cachedTarget) {
                loadMusicHub(userInitiatedRefresh: false, silentBackgroundRefresh: true)
            } else {
                libraryLoadEpoch += 1
            }
        } else {
            loadMusicHub(userInitiatedRefresh: false, silentBackgroundRefresh: false)
        }
    }

    // MARK: - Playlist Permissions & Guards (v1.0.6)

    private func markPlaylistReadOnlyLocally(_ playlistId: String) {
        for idx in music.playlists.indices where music.playlists[idx].id == playlistId {
            music.playlists[idx].canEdit = false
            music.playlists[idx].canDelete = false
            music.playlists[idx].isOwnedByCurrentUser = false
            music.playlists[idx].isPublic = true
        }
        if music.selectedPlaylist?.id == playlistId {
            music.selectedPlaylist?.canEdit = false
            music.selectedPlaylist?.canDelete = false
            music.selectedPlaylist?.isOwnedByCurrentUser = false
            music.selectedPlaylist?.isPublic = true
        }
    }

    internal func performCreateMusicPlaylist(name: String, tracks: [JellyfinTrack], isPublic: Bool, overview: String) {
        let cfg = settings.jellyfinConfig
        guard cfg.isConfigured else {
            toastMessage = "请先在设置中配置 Jellyfin 服务"
            return
        }
        let cleanName = name.trimmed
        guard !cleanName.isEmpty else {
            toastMessage = "请输入歌单名称"
            return
        }
        perform {
            let created = try await self.jellyfin.createPlaylist(
                cfg,
                name: cleanName,
                itemIds: tracks.map(\.id),
                isPublic: isPublic,
                overview: overview
            )
            let refreshed = try? await self.jellyfin.fetchPlaylists(cfg, limit: 80)
            if let refreshed {
                self.music.playlists = refreshed
            } else {
                self.music.playlists = [created] + self.music.playlists.filter { $0.id != created.id }
            }
            let scopeTag = isPublic ? "共享歌单" : "私有歌单"
            if let first = tracks.first, tracks.count == 1 {
                self.toastMessage = "已创建\(scopeTag)「\(cleanName)」并加入《\(first.title)》"
            } else if !tracks.isEmpty {
                self.toastMessage = "已创建\(scopeTag)「\(cleanName)」并加入 \(tracks.count) 首歌曲"
            } else {
                self.toastMessage = "已创建\(scopeTag)「\(cleanName)」"
            }
        }
    }

    internal func performAddToMusicPlaylist(playlistId: String, tracks: [JellyfinTrack]) {
        if tracks.allSatisfy(\.isChartPreview) && !tracks.isEmpty {
            toastMessage = "该曲目尚未入库 Jellyfin，点击「补全」入库后即可加入歌单"
            return
        }
        let eligibleTracks = tracks.filter { !$0.isChartPreview }
        guard !eligibleTracks.isEmpty else { return }
        let cfg = settings.jellyfinConfig
        guard cfg.isConfigured else { return }
        let playlist = music.playlists.first(where: { $0.id == playlistId })
            ?? (music.selectedPlaylist?.id == playlistId ? music.selectedPlaylist : nil)
        let playlistName = playlist?.name ?? "歌单"
        if let playlist, !playlist.canEdit {
            toastMessage = "无法添加：「\(playlist.name)」为共享只读歌单，当前账号没有编辑权限"
            return
        }
        Task {
            do {
                try await self.jellyfin.addTracksToPlaylist(cfg, playlistId: playlistId, itemIds: eligibleTracks.map(\.id))
                if let refreshed = try? await self.jellyfin.fetchPlaylists(cfg, limit: 80) {
                    self.music.playlists = refreshed
                }
                let scope = self.ensureCacheAccountScope(cfg)
                let playlistCacheKey = MediaCacheKeys.playlistKey(accountScope: scope, playlistId: playlistId)
                self.collectionDetailCache.remove(playlistCacheKey)
                if self.music.selectedPlaylist?.id == playlistId,
                   let updatedTracks = try? await self.jellyfin.fetchPlaylistTracks(cfg, playlistId: playlistId) {
                    let favIds = Set(self.music.favoriteTracks.map(\.id))
                    let reconciled = self.reconcileTrackList(updatedTracks, favIds: favIds)
                    self.music.collectionTracks = reconciled
                    self.music.collectionTracksTotalCount = reconciled.count
                    self.music.hasMoreCollectionTracks = false
                    self.collectionDetailCache.put(
                        playlistCacheKey,
                        value: CollectionDetailSnapshot(
                            key: playlistCacheKey,
                            tracks: reconciled,
                            totalCount: reconciled.count,
                            hasMore: false
                        )
                    )
                }
                if let first = tracks.first, tracks.count == 1 {
                    self.toastMessage = "已将《\(first.title)》加入歌单「\(playlistName)」"
                } else {
                    self.toastMessage = "已添加到歌单「\(playlistName)」"
                }
            } catch let permError as PlaylistPermissionError {
                self.markPlaylistReadOnlyLocally(playlistId)
                self.toastMessage = "无编辑权限：「\(playlistName)」为他人共享的只读歌单，无法添加歌曲"
                self.log(permError.message, level: "WARN")
            } catch {
                self.toastMessage = "加入歌单失败：\(error.localizedDescription)"
                self.report(error)
            }
        }
    }

    internal func performRemoveFromMusicPlaylist(playlistId: String, track: JellyfinTrack) {
        let cfg = settings.jellyfinConfig
        guard cfg.isConfigured else { return }
        let playlist = music.playlists.first(where: { $0.id == playlistId })
            ?? (music.selectedPlaylist?.id == playlistId ? music.selectedPlaylist : nil)
        let playlistName = playlist?.name ?? "歌单"
        if let playlist, !playlist.canEdit {
            toastMessage = "无编辑权限：「\(playlist.name)」为共享只读歌单，无法移除歌曲"
            return
        }
        let entryId = (track.playlistItemId?.trimmed.isEmpty == false ? track.playlistItemId! : track.id)
        Task {
            do {
                try await self.jellyfin.removeTrackFromPlaylist(cfg, playlistId: playlistId, playlistItemId: entryId)
                let scope = self.ensureCacheAccountScope(cfg)
                let playlistCacheKey = MediaCacheKeys.playlistKey(accountScope: scope, playlistId: playlistId)
                if self.music.selectedPlaylist?.id == playlistId {
                    self.music.collectionTracks.removeAll { $0.id == track.id && ($0.playlistItemId == nil || $0.playlistItemId == entryId) }
                    self.music.collectionTracksTotalCount = self.music.collectionTracks.count
                    self.collectionDetailCache.put(
                        playlistCacheKey,
                        value: CollectionDetailSnapshot(
                            key: playlistCacheKey,
                            tracks: self.music.collectionTracks,
                            totalCount: self.music.collectionTracks.count,
                            hasMore: false
                        )
                    )
                } else {
                    self.collectionDetailCache.remove(playlistCacheKey)
                }
                if let refreshed = try? await self.jellyfin.fetchPlaylists(cfg, limit: 80) {
                    self.music.playlists = refreshed
                }
                self.toastMessage = "已从歌单「\(playlistName)」移除《\(track.title)》"
            } catch let permError as PlaylistPermissionError {
                self.markPlaylistReadOnlyLocally(playlistId)
                self.toastMessage = "无编辑权限：「\(playlistName)」为共享只读歌单，无法移除歌曲"
                self.log(permError.message, level: "WARN")
            } catch {
                self.toastMessage = "移除歌曲失败：\(error.localizedDescription)"
                self.report(error)
            }
        }
    }

    internal func performDeleteMusicPlaylist(id playlistId: String) {
        let cfg = settings.jellyfinConfig
        guard cfg.isConfigured else { return }
        let playlist = music.playlists.first(where: { $0.id == playlistId })
            ?? (music.selectedPlaylist?.id == playlistId ? music.selectedPlaylist : nil)
        let playlistName = playlist?.name ?? "歌单"
        if let playlist, !playlist.canDelete {
            toastMessage = "无删除权限：无法删除他人共享歌单「\(playlist.name)」"
            return
        }
        Task {
            do {
                try await self.jellyfin.deletePlaylist(cfg, playlistId: playlistId)
                let scope = self.ensureCacheAccountScope(cfg)
                self.collectionDetailCache.remove(MediaCacheKeys.playlistKey(accountScope: scope, playlistId: playlistId))
                self.music.playlists.removeAll { $0.id == playlistId }
                if self.music.selectedPlaylist?.id == playlistId {
                    self.music.selectedPlaylist = nil
                    self.clearCollectionDetailState()
                }
                self.toastMessage = "已删除歌单「\(playlistName)」"
            } catch let permError as PlaylistPermissionError {
                self.markPlaylistReadOnlyLocally(playlistId)
                self.toastMessage = "无删除权限：无法删除共享歌单「\(playlistName)」"
                self.log(permError.message, level: "WARN")
            } catch {
                self.toastMessage = "删除歌单失败：\(error.localizedDescription)"
                self.report(error)
            }
        }
    }

    // MARK: - Full Session State Persistence & Auto-Restore (v1.0.7)

    public func captureCurrentSessionState() -> PersistedAppSessionState {
        let cfg = settings.jellyfinConfig
        let accountKey = cfg.isConfigured ? LocalFavoritesStore.accountKey(for: cfg) : ""
        let livePos = currentMusicLivePositionMs()

        var allSnapshots = libraryQueueStore.exportAllSnapshots()
        let activeKey = PerLibraryQueueIsolationStore.keyFor(music.selectedLibraryId)
        allSnapshots[activeKey] = LibraryPlaybackSnapshot(
            queue: music.queue,
            currentIndex: music.currentIndex,
            playMode: music.playMode,
            playbackSpeed: music.playbackSpeed,
            savedPositionMs: livePos,
            currentLyrics: music.currentLyrics,
            audiobookQueueWindow: music.audiobookQueueWindow
        )

        var persistedMap: [String: PersistedLibrarySnapshot] = [:]
        for (libKey, snap) in allSnapshots {
            guard !snap.queue.isEmpty || snap.savedPositionMs > 0 else { continue }
            persistedMap[libKey] = PersistedLibrarySnapshot(
                queue: snap.queue,
                currentIndex: snap.currentIndex,
                playMode: snap.playMode,
                playbackSpeed: snap.playbackSpeed,
                savedPositionMs: snap.savedPositionMs,
                audiobookWindow: snap.audiobookQueueWindow.map(PersistedAudiobookWindow.init(from:))
            )
        }

        return PersistedAppSessionState(
            accountKey: accountKey,
            selectedTab: selectedTab == .AI_AGENT ? .DISCOVER : selectedTab,
            musicLibrarySectionName: music.librarySection.rawValue,
            selectedMusicLibraryId: music.selectedLibraryId,
            videoSourceTab: videoHub.activeSource,
            selectedVideoLibraryId: videoHub.selectedJellyfinLibraryId,
            librarySnapshots: persistedMap,
            updatedAtMs: Date.nowMilliseconds
        )
    }

    internal func restorePersistedSession() async {
        defer { sessionRestoreCompleted = true }
        let raw = await sessionRepo.currentJson()
        guard let saved = AppSessionStateStore.decode(raw) else { return }

        if availableTabs.contains(saved.selectedTab) {
            selectedTab = saved.selectedTab
        }
        videoHub.activeSource = saved.videoSourceTab
        videoHub.selectedJellyfinLibraryId = saved.selectedVideoLibraryId

        let restoredSection = MusicLibrarySection.fromStorage(saved.musicLibrarySectionName)
        music.librarySection = restoredSection

        let cfg = settings.jellyfinConfig
        guard AppSessionStateStore.matchesAccount(savedAccountKey: saved.accountKey, config: cfg) else {
            return
        }

        music.selectedLibraryId = saved.selectedMusicLibraryId

        let chartBearer = ChartBridgeClient.buildBearerAuthHeader(settings.chartBridgeConfig.token)
        var restoredMap: [String: LibraryPlaybackSnapshot] = [:]
        for (libKey, snap) in saved.librarySnapshots {
            let rebuiltQueue = snap.queue.map { track -> JellyfinTrack in
                if track.isChartPreview {
                    var copy = track
                    copy.authHeader = chartBearer.isEmpty ? nil : chartBearer
                    return copy
                }
                return jellyfin.rebuildTrackUrls(config: cfg, track: track)
            }
            let safeIdx = rebuiltQueue.isEmpty ? -1 : min(max(0, snap.currentIndex), rebuiltQueue.count - 1)
            restoredMap[libKey] = LibraryPlaybackSnapshot(
                queue: rebuiltQueue,
                currentIndex: safeIdx,
                playMode: snap.playMode,
                playbackSpeed: snap.playbackSpeed,
                savedPositionMs: snap.savedPositionMs,
                currentLyrics: [],
                audiobookQueueWindow: snap.audiobookWindow?.asRuntimeWindow
            )
        }
        libraryQueueStore.importAllSnapshots(restoredMap)

        let activeKey = PerLibraryQueueIsolationStore.keyFor(saved.selectedMusicLibraryId)
        if let activeSnap = restoredMap[activeKey] {
            music.queue = activeSnap.queue
            music.currentIndex = activeSnap.currentIndex
            music.playMode = activeSnap.playMode
            music.playbackSpeed = activeSnap.playbackSpeed
            music.audiobookQueueWindow = activeSnap.audiobookQueueWindow

            if let track = activeSnap.queue.indices.contains(activeSnap.currentIndex) ? activeSnap.queue[activeSnap.currentIndex] : nil {
                pendingRestoredLibraryTrackId = track.id
                pendingRestoredPositionMs = activeSnap.savedPositionMs
                if appMode == .MUSIC && playerState.loadedStreamUrl == nil {
                    playerEngine.setSpeed(activeSnap.playbackSpeed)
                    playerEngine.setPausedSnapshotPosition(positionMs: activeSnap.savedPositionMs, durationMs: track.durationMs)
                }
                if !track.isChartPreview {
                    Task { [weak self, jellyfin] in
                        let cues = (try? await jellyfin.fetchTrackLyrics(cfg, itemId: track.id)) ?? []
                        await MainActor.run {
                            guard let self, self.music.currentTrack?.id == track.id else { return }
                            self.music.currentLyrics = cues
                        }
                    }
                }
            }
        }
        log("已恢复上次会话：页面=\(selectedTab.rawValue) 媒体库=\(music.selectedLibraryId ?? "全部") 队列=\(music.queue.count)")
    }

    public func schedulePersistSession(immediate: Bool = false) {
        guard sessionRestoreCompleted else { return }
        sessionPersistTask?.cancel()
        if immediate {
            let encoded = AppSessionStateStore.encode(captureCurrentSessionState())
            sessionPersistTask = Task { [sessionRepo] in
                try? await sessionRepo.saveJson(encoded)
            }
            return
        }
        sessionPersistTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 350_000_000)
            guard !Task.isCancelled, let self else { return }
            let encoded = AppSessionStateStore.encode(self.captureCurrentSessionState())
            try? await self.sessionRepo.saveJson(encoded)
        }
    }

    public func onAppBackgrounded() {
        persistCurrentPlayback()
        schedulePersistSession(immediate: true)
    }

    // MARK: - Startup What's New & Silent Update Check (v1.0.8)

    public var versionHistory: [AppReleaseEntry] {
        AppVersionCatalog.buildHistory(currentVersionName: appVersionName)
    }

    internal func runStartupWhatsNewAndUpdateCheck() {
        startupUpdateTask?.cancel()
        let currentVer = appVersionName
        if AppVersionCatalog.shouldShowWhatsNew(lastSeenVersion: settings.lastSeenWhatsNewVersion, currentVersion: currentVer) {
            pendingWhatsNewRelease = versionHistory.first
        }
        startupUpdateTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 900_000_000)
            guard !Task.isCancelled, let self else { return }
            await self.checkForUpdatesAsync(silent: true)
        }
    }

    public func dismissWhatsNewAndMarkSeen() {
        let currentVer = AppVersionCatalog.normalizeVersionTag(appVersionName)
        pendingWhatsNewRelease = nil
        editSettings { $0.lastSeenWhatsNewVersion = currentVer }
    }

    public func dismissUpdatePromptForSession() {
        pendingUpdatePromptRelease = nil
    }

    public func ignoreUpdatePromptVersion(_ version: String) {
        let clean = AppVersionCatalog.normalizeVersionTag(version)
        pendingUpdatePromptRelease = nil
        editSettings { $0.dismissedUpdateTag = clean }
        toastMessage = "已忽略 v\(clean) 的更新提醒"
    }

    internal func performCheckForUpdates(silent: Bool) {
        Task { [weak self] in
            await self?.checkForUpdatesAsync(silent: silent)
        }
    }

    @discardableResult
    public func checkForUpdatesAsync(bundleIdOverride: String? = nil, silent: Bool = false) async -> AppStoreUpdateInfo? {
        if !silent {
            updateState = .checking
        }
        let targetBundleId = (bundleIdOverride ?? appBundleIdentifier).trimmed
        let version = appVersionName
        do {
            let info = try await appStoreUpdateChecker.checkLatestVersion(
                bundleId: targetBundleId,
                currentVersionName: version
            )
            if !info.isPublishedOnAppStore {
                updateState = .testFlightOrUnreleased(currentVersion: version)
                return info
            }
            updateState = info.hasUpdate ? .updateAvailable(info) : .upToDate(info)
            if info.hasUpdate {
                if !silent || AppVersionCatalog.shouldPromptUpdate(
                    hasUpdate: info.hasUpdate,
                    releaseTag: info.version,
                    dismissedTag: settings.dismissedUpdateTag
                ) {
                    pendingUpdatePromptRelease = info
                }
            }
            return info
        } catch {
            if !silent {
                updateState = .error(error.localizedDescription)
            }
            log("App Store 检查更新失败(\(silent ? "静默" : "手动")): \(error.localizedDescription)", level: silent ? "INFO" : "WARN")
            return nil
        }
    }
}
