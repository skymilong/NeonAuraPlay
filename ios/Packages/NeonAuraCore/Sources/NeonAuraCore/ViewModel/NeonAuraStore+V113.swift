import Foundation

internal extension String {
    var nilIfEmpty: String? {
        let s = trimmed
        return s.isEmpty ? nil : s
    }
}

// MARK: - NeonAuraStore v1.0.13: Offline Audio & Metadata Cache, Home Status, Audiobook Subscriptions

extension NeonAuraStore {

    // MARK: - Home Unified Refresh & App Foreground Lifecycle

    /// Unified Home refresh button (`HomeConnectionStatusBar`): reconnects Jellyfin,
    /// refreshes active charts, and syncs audiobook subscription updates.
    public func refreshHomeAll() {
        if appMode == .MUSIC {
            if settings.jellyfinConfig.isConfigured {
                loadMusicHub(userInitiatedRefresh: true, silentBackgroundRefresh: false)
            } else {
                toastMessage = "请先在设置中配置 Jellyfin 服务器"
            }
            if settings.chartBridgeConfig.isConfigured {
                loadMusicCharts(force: true)
                loadSubscriptionsAndUpdates(force: true, silent: true)
            }
        } else {
            loadVideoHub()
        }
    }

    /// Invoked by SwiftUI when `scenePhase` returns to `.active`.
    /// Throttled to avoid redundant traffic while keeping unread subscription alerts fresh.
    public func onAppForegrounded() {
        guard isReady else { return }
        refreshMusicCacheStats()
        guard settings.chartBridgeConfig.isConfigured && settings.jellyfinConfig.isConfigured else { return }
        let now = Date.nowMilliseconds
        if now - lastForegroundSubSyncMs >= 45_000 {
            lastForegroundSubSyncMs = now
            loadSubscriptionsAndUpdates(force: false, silent: true)
        }
    }

    // MARK: - Offline Metadata Snapshot & Audio Stream Cache

    internal func currentOfflineServerKey() -> String? {
        let cfg = settings.jellyfinConfig
        guard cfg.isConfigured else { return nil }
        let user = cfg.userId.nilIfEmpty ?? cfg.username.trimmed
        return OfflineMusicCatalogStore.buildServerKey(serverUrl: cfg.serverUrl, userIdOrName: user)
    }

    public func isTrackAudioCached(_ trackId: String) -> Bool {
        let clean = trackId.trimmed
        guard !clean.isEmpty else { return false }
        if musicCache.fullyCachedTrackIds.contains(clean) { return true }
        return audioStreamCache.isFullyCached(trackId: clean)
    }

    internal func hydrateOfflineCatalogIfNeeded() {
        guard !hasHydratedOfflineCatalog else { return }
        guard let serverKey = currentOfflineServerKey(),
              let snapshot = offlineCatalogStore.loadSnapshot(expectedServerKey: serverKey) else {
            return
        }
        hasHydratedOfflineCatalog = true
        if music.libraries.isEmpty { music.libraries = snapshot.libraries }
        if music.selectedLibraryId == nil { music.selectedLibraryId = snapshot.selectedLibraryId }
        if music.playlists.isEmpty { music.playlists = snapshot.playlists }
        if music.dailyPicks.isEmpty { music.dailyPicks = snapshot.dailyPicks }
        if music.recentTracks.isEmpty { music.recentTracks = snapshot.recentTracks }
        if music.latestAlbums.isEmpty { music.latestAlbums = snapshot.latestAlbums }
        if music.albums.isEmpty { music.albums = snapshot.albums }
        if music.artists.isEmpty { music.artists = snapshot.artists }
        if music.tracks.isEmpty { music.tracks = snapshot.tracks }
        if music.lastSyncAtMs <= 0 { music.lastSyncAtMs = snapshot.savedAtMs }
        refreshMusicCacheStats()
    }

    internal func persistOfflineCatalogSnapshot() {
        guard let serverKey = currentOfflineServerKey() else { return }
        let existing = offlineCatalogStore.loadSnapshot(expectedServerKey: serverKey)
        let snapshot = OfflineMusicCatalogSnapshot(
            serverKey: serverKey,
            savedAtMs: Date.nowMilliseconds,
            libraries: music.libraries,
            selectedLibraryId: music.selectedLibraryId,
            playlists: music.playlists,
            dailyPicks: music.dailyPicks,
            recentTracks: music.recentTracks,
            latestAlbums: music.latestAlbums,
            albums: music.albums,
            artists: music.artists,
            tracks: music.tracks,
            playedTracksMeta: existing?.playedTracksMeta ?? []
        )
        offlineCatalogStore.saveSnapshot(snapshot)
    }

    @discardableResult
    internal func fallbackToOfflineCatalogIfAvailable(error: Error) -> Bool {
        guard let serverKey = currentOfflineServerKey() else { return false }
        let snapshot = offlineCatalogStore.loadSnapshot(expectedServerKey: serverKey)
        let hasExistingUI = !music.dailyPicks.isEmpty || !music.albums.isEmpty || !music.recentTracks.isEmpty || !music.favoriteTracks.isEmpty || !musicCache.cachedTracks.isEmpty
        if let snapshot {
            if music.libraries.isEmpty { music.libraries = snapshot.libraries }
            if music.selectedLibraryId == nil { music.selectedLibraryId = snapshot.selectedLibraryId }
            if music.playlists.isEmpty { music.playlists = snapshot.playlists }
            if music.dailyPicks.isEmpty { music.dailyPicks = snapshot.dailyPicks }
            if music.recentTracks.isEmpty { music.recentTracks = snapshot.recentTracks }
            if music.latestAlbums.isEmpty { music.latestAlbums = snapshot.latestAlbums }
            if music.albums.isEmpty { music.albums = snapshot.albums }
            if music.artists.isEmpty { music.artists = snapshot.artists }
            if music.tracks.isEmpty { music.tracks = snapshot.tracks }
            music.lastSyncAtMs = snapshot.savedAtMs
        }
        guard snapshot != nil || hasExistingUI else { return false }
        music.connectionStatus = .OFFLINE
        music.isOfflineFallback = true
        music.error = nil
        refreshMusicCacheStats()
        log("Jellyfin 暂不可达，已切换至离线缓存模式：\(error.localizedDescription)", level: "WARN")
        toastMessage = "服务器暂不可达，已切换至离线缓存模式"
        return true
    }

    public func refreshMusicCacheStats() {
        let maxBytes = Int64(min(16384, max(256, settings.audioCacheMaxMb))) * 1024 * 1024
        let audioStats = audioStreamCache.inspectStats(maxBytesOverride: maxBytes)
        let metadataBytes = offlineCatalogStore.computeStorageBytes()
        let snapshot = currentOfflineServerKey().flatMap { offlineCatalogStore.loadSnapshot(expectedServerKey: $0) }
        let metaPool = (snapshot?.playedTracksMeta ?? [])
            + music.queue
            + music.favoriteTracks
            + music.dailyPicks
            + music.recentTracks
            + music.tracks
            + music.collectionTracks
        var byId: [String: JellyfinTrack] = [:]
        for t in metaPool where !t.isChartPreview && !t.id.trimmed.isEmpty {
            if byId[t.id] == nil { byId[t.id] = t }
        }
        let cachedList: [JellyfinTrack] = audioStats.fullyCachedTrackIds
            .map { id in
                if let known = byId[id] { return known }
                return JellyfinTrack(
                    id: id,
                    title: "已缓存曲目 (\(id.prefix(8)))",
                    artist: "本地离线音频",
                    streamUrl: audioStreamCache.localFileURL(forTrackId: id)?.absoluteString ?? ""
                )
            }
            .sorted { ($0.title.localizedCaseInsensitiveCompare($1.title)) == .orderedAscending }

        var next = MusicCacheUiState()
        next.audioUsedBytes = audioStats.usedBytes
        next.metadataUsedBytes = metadataBytes
        next.maxBytes = audioStats.maxBytes
        next.fullyCachedTrackIds = audioStats.fullyCachedTrackIds
        next.partialCachedCount = audioStats.partialCachedCount
        next.cachedTracks = cachedList
        next.perTrackBytes = audioStats.perTrackBytes
        musicCache = next
    }

    public func updateAudioCacheMaxMb(_ maxMb: Int) {
        let clamped = min(16384, max(256, maxMb))
        editSettings { $0.audioCacheMaxMb = clamped }
        let freed = audioStreamCache.updateMaxBytes(Int64(clamped) * 1024 * 1024)
        refreshMusicCacheStats()
        let label = clamped >= 1024 ? "\(clamped / 1024) GB" : "\(clamped) MB"
        if freed > 0 {
            toastMessage = "音频缓存上限已调整为 \(label)，已自动释放过期缓存"
        } else {
            toastMessage = "音频缓存上限已更新为 \(label)"
        }
    }

    public func removeCachedAudioTrack(_ trackId: String) {
        _ = audioStreamCache.removeTrack(trackId: trackId)
        offlineCatalogStore.removeLyrics(trackId: trackId)
        refreshMusicCacheStats()
        toastMessage = "已删除该曲目的本地音频缓存"
    }

    public func clearAllMusicCache() {
        _ = audioStreamCache.clearAll()
        _ = offlineCatalogStore.clearAll()
        hasHydratedOfflineCatalog = false
        refreshMusicCacheStats()
        toastMessage = "已清空本地音频与离线元数据缓存"
    }

    public func playCachedTrackOffline(_ track: JellyfinTrack) {
        let queue = musicCache.cachedTracks.contains(where: { $0.id == track.id })
            ? musicCache.cachedTracks
            : [track]
        if appMode != .MUSIC {
            editSettings { $0.appMode = .MUSIC }
        }
        playMusic(track, queue: queue)
    }

    // MARK: - Audiobook Album Subscriptions & Foreground Alerts (v1.0.13)

    public func resolveSubscriptionUserIdentifier() -> String? {
        let cfg = settings.jellyfinConfig
        guard cfg.isConfigured else { return nil }
        if let name = cfg.username.nilIfEmpty { return name }
        if let uid = cfg.userId.nilIfEmpty { return uid }
        return nil
    }

    public func isAlbumSubscribed(_ albumId: String) -> Bool {
        subscriptionHub.isAlbumSubscribed(albumId)
    }

    public func loadSubscriptionsAndUpdates(force: Bool = false, silent: Bool = false) {
        let bridgeCfg = settings.chartBridgeConfig
        guard bridgeCfg.isConfigured, let user = resolveSubscriptionUserIdentifier() else {
            subscriptionHub.subscribedAlbumIds = []
            subscriptionHub.subscribedCount = 0
            subscriptionHub.updates = []
            subscriptionHub.unreadCount = 0
            subscriptionHub.isLoading = false
            return
        }
        if !force && subscriptionHub.isLoading { return }
        subscriptionLoadTask?.cancel()
        subscriptionHub.isLoading = true
        subscriptionHub.error = nil

        subscriptionLoadTask = Task { [weak self] in
            guard let self else { return }
            defer { self.subscriptionHub.isLoading = false }
            do {
                async let idsTask = self.chartBridge.fetchSubscribedAlbumIds(config: bridgeCfg, user: user)
                async let updatesTask = self.chartBridge.fetchSubscriptionUpdates(config: bridgeCfg, user: user, days: 7, limit: 30)
                let ids = (try? await idsTask) ?? self.subscriptionHub.subscribedAlbumIds
                let updatesResp = try await updatesTask
                guard !Task.isCancelled else { return }
                self.subscriptionHub.subscribedAlbumIds = ids
                self.subscriptionHub.subscribedCount = max(ids.count, updatesResp.subscribedCount)
                self.subscriptionHub.updates = updatesResp.updates
                self.subscriptionHub.unreadCount = updatesResp.unreadCount
                self.subscriptionHub.ackAt = updatesResp.ackAt
                self.subscriptionHub.lastSyncedAtMs = Date.nowMilliseconds
                self.subscriptionHub.error = nil
            } catch is CancellationError {
            } catch {
                self.subscriptionHub.error = error.localizedDescription
                if !silent {
                    self.toastMessage = "获取订阅更新失败：\(error.localizedDescription)"
                }
            }
        }
    }

    public func toggleAlbumSubscription(_ album: JellyfinAlbum) {
        let bridgeCfg = settings.chartBridgeConfig
        guard bridgeCfg.isConfigured else {
            toastMessage = "请先在设置中配置音乐扩展服务 (music-bridge)"
            return
        }
        guard let user = resolveSubscriptionUserIdentifier() else {
            toastMessage = "请先连接 Jellyfin 账号后再订阅专辑"
            return
        }
        let albumId = album.id.trimmed
        guard !albumId.isEmpty, !subscriptionHub.togglingAlbumIds.contains(albumId) else { return }
        let currentlySubscribed = subscriptionHub.subscribedAlbumIds.contains(albumId)
        subscriptionHub.togglingAlbumIds.insert(albumId)

        Task { [weak self] in
            guard let self else { return }
            defer { self.subscriptionHub.togglingAlbumIds.remove(albumId) }
            do {
                if currentlySubscribed {
                    try await self.chartBridge.unsubscribeAlbum(config: bridgeCfg, albumId: albumId, user: user)
                    self.subscriptionHub.subscribedAlbumIds.remove(albumId)
                    self.subscriptionHub.subscribedCount = self.subscriptionHub.subscribedAlbumIds.count
                    self.toastMessage = "已取消订阅《\(album.name)》"
                } else {
                    try await self.chartBridge.subscribeAlbum(config: bridgeCfg, albumId: albumId, user: user)
                    self.subscriptionHub.subscribedAlbumIds.insert(albumId)
                    self.subscriptionHub.subscribedCount = self.subscriptionHub.subscribedAlbumIds.count
                    self.toastMessage = "已订阅《\(album.name)》，有新剧集更新时将自动提醒"
                }
                self.loadSubscriptionsAndUpdates(force: true, silent: true)
            } catch {
                self.toastMessage = (currentlySubscribed ? "取消订阅失败：" : "订阅失败：") + error.localizedDescription
            }
        }
    }

    public func openSubscriptionUpdatesSheet() {
        subscriptionHub.isSheetOpen = true
        loadSubscriptionsAndUpdates(force: true, silent: true)
    }

    public func closeSubscriptionUpdatesSheet() {
        subscriptionHub.isSheetOpen = false
    }

    public func playSubscriptionUpdateItem(_ item: SubscriptionUpdateItem) {
        let jfCfg = settings.jellyfinConfig
        guard jfCfg.isConfigured else {
            toastMessage = "请先配置 Jellyfin 服务"
            return
        }
        let existingAlbumCover = (music.albums + music.latestAlbums)
            .first(where: { $0.id == item.albumId })?
            .imageUrl?
            .nilIfEmpty
        let imageUrl: String?
        if !jfCfg.apiKey.trimmed.isEmpty {
            imageUrl = JellyfinApiClient.buildPrimaryImageUrl(
                config: jfCfg,
                itemId: item.itemId,
                imageTag: item.primaryImageTag,
                maxWidth: 480
            ) ?? existingAlbumCover
                ?? JellyfinApiClient.buildPrimaryImageUrl(config: jfCfg, itemId: item.albumId, maxWidth: 480)
        } else {
            imageUrl = existingAlbumCover
        }
        let favIds = Set(music.favoriteTracks.map(\.id))

        Task { [weak self] in
            guard let self else { return }
            guard let track = await self.jellyfin.buildDirectTrackResolved(
                config: jfCfg,
                itemId: item.itemId,
                title: item.title,
                artist: item.artist.trimmed.isEmpty ? item.albumName : item.artist,
                album: item.albumName,
                durationMs: Int64(max(0, item.durationSec)) * 1000,
                fallbackImageUrl: imageUrl,
                isFavorite: favIds.contains(item.itemId),
                albumId: item.albumId.nilIfEmpty,
                hasLyrics: item.hasLyrics,
                itemType: "AudioBook"
            ) else {
                self.toastMessage = "无法解析剧集《\(item.title)》的播放地址"
                return
            }
            if self.appMode != .MUSIC {
                self.editSettings { $0.appMode = .MUSIC }
            }
            self.subscriptionHub.isSheetOpen = false
            self.playTrackFromSearch(track)
            self.toastMessage = "正在播放新剧集：《\(item.title)》"
            if item.isUnread {
                await self.ackSubscriptionItemsInternal(itemIds: [item.itemId], all: false)
            }
        }
    }

    public func openSubscriptionUpdateAlbum(_ item: SubscriptionUpdateItem) {
        let cleanAlbumId = item.albumId.trimmed
        guard !cleanAlbumId.isEmpty else {
            playSubscriptionUpdateItem(item)
            return
        }
        let jfCfg = settings.jellyfinConfig
        let coverUrl = JellyfinApiClient.buildPrimaryImageUrl(
            config: jfCfg,
            itemId: cleanAlbumId,
            imageTag: item.primaryImageTag,
            maxWidth: 480
        )
        let album = (music.albums + music.latestAlbums).first(where: { $0.id == cleanAlbumId })
            ?? JellyfinAlbum(
                id: cleanAlbumId,
                name: item.albumName.trimmed.isEmpty ? item.title : item.albumName,
                artist: item.artist,
                imageUrl: coverUrl,
                itemType: "Book"
            )
        subscriptionHub.isSheetOpen = false
        selectedTab = .MUSIC_LIBRARY
        openAudiobookDetail(album)
    }

    public func markAllSubscriptionUpdatesRead() {
        Task { [weak self] in
            guard let self else { return }
            await self.ackSubscriptionItemsInternal(itemIds: [], all: true)
            self.toastMessage = "全部更新已标记为已读"
        }
    }

    private func ackSubscriptionItemsInternal(itemIds: [String], all: Bool) async {
        let bridgeCfg = settings.chartBridgeConfig
        guard bridgeCfg.isConfigured, let user = resolveSubscriptionUserIdentifier() else { return }
        subscriptionHub.isSyncingAck = true
        defer { subscriptionHub.isSyncingAck = false }
        let ackSet = Set(itemIds)
        subscriptionHub.updates = subscriptionHub.updates.map { u in
            var copy = u
            if all || ackSet.contains(u.itemId) {
                copy.isUnread = false
            }
            return copy
        }
        subscriptionHub.unreadCount = subscriptionHub.updates.filter(\.isUnread).count
        try? await chartBridge.ackSubscriptionUpdates(config: bridgeCfg, user: user, itemIds: itemIds, all: all)
    }
}
