import Foundation

extension NeonAuraStore {

    // MARK: - Visual Tuning, Sidebar, Video Layout & Service Status Controls

    public func updateVisualTuning(_ tuning: StyleVisualTuning) {
        let json = tuning.normalized().toJsonString()
        editSettings { $0.styleVisualTuningJson = json }
    }

    public func resetVisualTuning() {
        editSettings { $0.styleVisualTuningJson = "" }
    }

    public func cycleSidebarDisplayMode() {
        editSettings { $0.sidebarDisplayMode = $0.sidebarDisplayMode.next() }
    }

    public func setSidebarDisplayMode(_ mode: SidebarDisplayMode) {
        editSettings { $0.sidebarDisplayMode = mode }
    }

    public func toggleVideoGridLayout() {
        editSettings { $0.videoGridLayout.toggle() }
    }

    public func setVideoGridLayout(_ enabled: Bool) {
        editSettings { $0.videoGridLayout = enabled }
    }

    public func clearJellyfinTestStatus() {
        music.testStatus = nil
    }

    public func clearServerTestStatus() {
        serverTestMessage = nil
    }

    public func clearAiTestStatus() {
        aiTestMessage = nil
    }

    // MARK: - Audiobook Detection Helpers

    public var isSelectedLibrarySpecificallyAudiobook: Bool {
        guard let lib = music.selectedLibrary else { return false }
        return lib.isAudiobook || lib.name.contains("书") || lib.name.contains("听")
    }

    public var isCurrentLibraryAudiobookLike: Bool {
        guard let lib = music.selectedLibrary else { return true }
        return isSelectedLibrarySpecificallyAudiobook || lib.collectionType.lowercased() == "mixed"
    }

    public func isAudiobookAlbum(_ album: JellyfinAlbum) -> Bool {
        isSelectedLibrarySpecificallyAudiobook
            || album.isPodcast
            || album.itemType.lowercased() == "book"
            || album.itemType.lowercased() == "folder"
            || album.songCount > 80
    }

    // MARK: - Durable Local Favorites & Pending Sync Queue

    internal func hydrateLocalFavorites(config: JellyfinConfig) async {
        let key = LocalFavoritesStore.accountKey(for: config)
        let aliases = LocalFavoritesStore.accountKeyAliases(for: config).filter { $0 != key }
        let raw = await localFavoritesRepo.currentJson()
        let bucket = LocalFavoritesStore.bucket(in: raw, accountKey: key, aliases: aliases)
        let removeSet = Set(bucket.pendingRemove)
        let hydrated = bucket.tracks
            .filter { !removeSet.contains($0.id) }
            .map { track -> JellyfinTrack in
                var rebuilt = jellyfin.rebuildTrackUrls(config: config, track: track)
                rebuilt.isFavorite = true
                return rebuilt
            }
        if !hydrated.isEmpty {
            music.favoriteTracks = MediaListSorter.sortTracks(hydrated, option: music.favoriteTrackSort)
            reconcileFavoriteFlags()
        }
    }

    internal func syncAndMergeFavorites(config: JellyfinConfig) async {
        let startSeq = favoriteMutationSeq
        let key = LocalFavoritesStore.accountKey(for: config)
        let aliases = LocalFavoritesStore.accountKeyAliases(for: config).filter { $0 != key }
        var raw = await localFavoritesRepo.currentJson()
        let bucket = LocalFavoritesStore.bucket(in: raw, accountKey: key, aliases: aliases)

        for id in bucket.pendingAdd {
            if (try? await jellyfin.setItemFavorite(config, itemId: id, favorite: true)) == true {
                raw = LocalFavoritesStore.clearPendingId(rawJson: raw, accountKey: key, trackId: id, wasAdd: true, aliases: aliases)
            }
        }
        for id in bucket.pendingRemove {
            if (try? await jellyfin.setItemFavorite(config, itemId: id, favorite: false)) == true {
                raw = LocalFavoritesStore.clearPendingId(rawJson: raw, accountKey: key, trackId: id, wasAdd: false, aliases: aliases)
            }
        }

        let serverFavorites: [JellyfinTrack]
        let serverFetchSucceeded: Bool
        do {
            serverFavorites = try await jellyfin.fetchFavoriteTracks(config, limit: 200)
            serverFetchSucceeded = true
        } catch {
            serverFavorites = []
            serverFetchSucceeded = false
        }

        // Guard against race: if the user toggled a favorite while this library sync was in flight,
        // do NOT overwrite the newer local state with stale server data.
        guard favoriteMutationSeq == startSeq else { return }

        let merged = LocalFavoritesStore.mergeWithServer(
            rawJson: raw,
            accountKey: key,
            serverFavorites: serverFavorites,
            serverFetchSucceeded: serverFetchSucceeded,
            rebuildUrls: { [jellyfin] track in jellyfin.rebuildTrackUrls(config: config, track: track) },
            aliases: aliases
        )
        try? await localFavoritesRepo.saveJson(merged.json)
        music.favoriteTracks = MediaListSorter.sortTracks(merged.mergedTracks, option: music.favoriteTrackSort)
        reconcileFavoriteFlags()
    }

    internal func performToggleFavorite(_ track: JellyfinTrack) async {
        if track.isChartPreview {
            toastMessage = "当前为榜单试听流，请先点击「补全」入库后再收藏"
            return
        }
        favoriteMutationSeq += 1
        let config = settings.jellyfinConfig
        let key = LocalFavoritesStore.accountKey(for: config)
        let aliases = LocalFavoritesStore.accountKeyAliases(for: config).filter { $0 != key }
        let currentlyFav = track.isFavorite || music.favoriteTracks.contains(where: { $0.id == track.id })
        let targetFavorite = !currentlyFav

        let rawBefore = await localFavoritesRepo.currentJson()
        let optimistic = LocalFavoritesStore.recordToggle(
            rawJson: rawBefore,
            accountKey: key,
            track: track,
            favorite: targetFavorite,
            syncedToServer: false,
            aliases: aliases
        )
        try? await localFavoritesRepo.saveJson(optimistic.json)
        let optimisticTracks = optimistic.bucket.tracks.map { t -> JellyfinTrack in
            var rebuilt = jellyfin.rebuildTrackUrls(config: config, track: t)
            rebuilt.isFavorite = true
            return rebuilt
        }
        music.favoriteTracks = MediaListSorter.sortTracks(optimisticTracks, option: music.favoriteTrackSort)
        reconcileFavoriteFlags()

        do {
            _ = try await jellyfin.setItemFavorite(config, itemId: track.id, favorite: targetFavorite)
            let latestRaw = await localFavoritesRepo.currentJson()
            let confirmed = LocalFavoritesStore.recordToggle(
                rawJson: latestRaw,
                accountKey: key,
                track: track,
                favorite: targetFavorite,
                syncedToServer: true,
                aliases: aliases
            )
            try? await localFavoritesRepo.saveJson(confirmed.json)
        } catch {
            log("收藏状态同步 Jellyfin 失败 (\(track.id)): \(error.localizedDescription)", level: "WARN")
            toastMessage = "已保存在本地收藏，同步服务端失败：\(error.localizedDescription)"
        }
    }

    internal func reconcileFavoriteFlags() {
        let favIds = Set(music.favoriteTracks.map(\.id))
        func sync(_ list: inout [JellyfinTrack]) {
            for i in list.indices {
                let flag = favIds.contains(list[i].id)
                if list[i].isFavorite != flag { list[i].isFavorite = flag }
            }
        }
        sync(&music.dailyPicks)
        sync(&music.recentTracks)
        sync(&music.tracks)
        sync(&music.collectionTracks)
        sync(&music.queue)
        sync(&audiobookDetail.segmentTracks)
        sync(&audiobookDetail.searchResults)
        sync(&mediaSearch.musicTracks)
    }

    // MARK: - Paginated Library & Collection Detail

    public func loadMoreAlbums() {
        guard !music.isLoadingMoreAlbums, music.hasMoreAlbums else { return }
        loadMoreAlbumsTask?.cancel()
        music.isLoadingMoreAlbums = true
        let requestEpoch = libraryLoadEpoch
        let activeLibId = music.selectedLibraryId
        let includeFolders = isCurrentLibraryAudiobookLike
        let albumSort = music.libraryAlbumSort
        let startIndex = music.albums.count
        let cfg = settings.jellyfinConfig

        loadMoreAlbumsTask = Task { [weak self] in
            guard let self else { return }
            defer {
                if self.libraryLoadEpoch == requestEpoch {
                    self.music.isLoadingMoreAlbums = false
                }
            }
            do {
                let page = try await self.jellyfin.fetchAlbumsPaged(
                    cfg,
                    parentId: activeLibId,
                    includeFolders: includeFolders,
                    startIndex: startIndex,
                    limit: 60,
                    sortBy: includeFolders ? nil : albumSort.jellyfinSortBy,
                    sortOrder: includeFolders ? nil : albumSort.jellyfinSortOrder
                )
                guard self.libraryLoadEpoch == requestEpoch && self.music.selectedLibraryId == activeLibId && !Task.isCancelled else { return }
                let existing = Set(self.music.albums.map(\.id))
                self.music.albums.append(contentsOf: page.items.filter { !existing.contains($0.id) })
                self.music.albumsTotalCount = page.totalCount
                self.music.hasMoreAlbums = page.hasMore
            } catch is CancellationError {
            } catch {
                guard self.libraryLoadEpoch == requestEpoch && !Task.isCancelled else { return }
                self.report(error)
            }
        }
    }

    public func loadMoreArtists() {
        guard !music.isLoadingMoreArtists, music.hasMoreArtists else { return }
        loadMoreArtistsTask?.cancel()
        music.isLoadingMoreArtists = true
        let requestEpoch = libraryLoadEpoch
        let activeLibId = music.selectedLibraryId
        let artistSort = music.libraryArtistSort
        let startIndex = music.artists.count
        let cfg = settings.jellyfinConfig

        loadMoreArtistsTask = Task { [weak self] in
            guard let self else { return }
            defer {
                if self.libraryLoadEpoch == requestEpoch {
                    self.music.isLoadingMoreArtists = false
                }
            }
            do {
                let page = try await self.jellyfin.fetchArtistsPaged(
                    cfg,
                    parentId: activeLibId,
                    startIndex: startIndex,
                    limit: 60,
                    sortBy: artistSort.jellyfinSortBy,
                    sortOrder: artistSort.jellyfinSortOrder
                )
                guard self.libraryLoadEpoch == requestEpoch && self.music.selectedLibraryId == activeLibId && !Task.isCancelled else { return }
                let existing = Set(self.music.artists.map(\.id))
                let enriched = self.enrichArtistsFromCurrentCatalog(page.items.filter { !existing.contains($0.id) })
                self.music.artists.append(contentsOf: enriched)
                self.music.artistsTotalCount = page.totalCount
                self.music.hasMoreArtists = page.hasMore
            } catch is CancellationError {
            } catch {
                guard self.libraryLoadEpoch == requestEpoch && !Task.isCancelled else { return }
                self.report(error)
            }
        }
    }

    public func loadMoreDetailTracks() {
        guard !music.isLoadingCollection,
              !music.isLoadingMoreCollectionTracks,
              music.hasMoreCollectionTracks else { return }
        let albumId = music.selectedAlbum?.id
        let artistId = music.selectedArtist?.id
        guard albumId != nil || artistId != nil else { return }
        loadMoreCollectionTracksTask?.cancel()
        music.isLoadingMoreCollectionTracks = true
        let requestEpoch = collectionLoadEpoch
        let activeKey = music.activeCollectionKey
        let searchTerm = music.detailSearchQuery.trimmed.isEmpty ? nil : music.detailSearchQuery.trimmed
        let startIndex = music.collectionTracks.count
        let effectiveSort: MediaListSortOption = (artistId != nil && albumId == nil && music.collectionTrackSort == .DEFAULT_ORDER)
            ? .RATING
            : music.collectionTrackSort
        let cfg = settings.jellyfinConfig

        loadMoreCollectionTracksTask = Task { [weak self] in
            guard let self else { return }
            defer {
                if self.collectionLoadEpoch == requestEpoch {
                    self.music.isLoadingMoreCollectionTracks = false
                }
            }
            do {
                let page = try await self.jellyfin.fetchTracksPaged(
                    cfg,
                    artistId: artistId,
                    albumId: albumId,
                    searchTerm: searchTerm,
                    startIndex: startIndex,
                    limit: 150,
                    sortOrder: effectiveSort.jellyfinSortOrder,
                    sortBy: effectiveSort.jellyfinSortBy
                )
                guard self.collectionLoadEpoch == requestEpoch
                        && self.music.activeCollectionKey == activeKey
                        && self.music.selectedAlbum?.id == albumId
                        && self.music.selectedArtist?.id == artistId
                        && !Task.isCancelled else { return }
                let existing = Set(self.music.collectionTracks.map(\.id))
                let favIds = Set(self.music.favoriteTracks.map(\.id))
                let appended = self.reconcileTrackList(page.items.filter { !existing.contains($0.id) }, favIds: favIds)
                self.music.collectionTracks.append(contentsOf: appended)
                self.music.collectionTracksTotalCount = page.totalCount
                self.music.hasMoreCollectionTracks = page.hasMore
                if searchTerm == nil, let activeKey {
                    self.collectionDetailCache.put(
                        activeKey,
                        value: CollectionDetailSnapshot(
                            key: activeKey,
                            tracks: self.music.collectionTracks,
                            totalCount: page.totalCount,
                            hasMore: page.hasMore,
                            artistAlbums: self.music.selectedArtistAlbums
                        )
                    )
                }
            } catch is CancellationError {
            } catch {
                guard self.collectionLoadEpoch == requestEpoch && !Task.isCancelled else { return }
                self.report(error)
            }
        }
    }

    public func updateDetailSearchQuery(_ query: String) {
        music.detailSearchQuery = query
        guard music.selectedPlaylist == nil else { return } // Playlist filters client-side
        detailSearchTask?.cancel()
        let albumId = music.selectedAlbum?.id
        let artistId = music.selectedArtist?.id
        guard albumId != nil || artistId != nil else { return }
        let requestEpoch = collectionLoadEpoch
        let activeKey = music.activeCollectionKey
        let cleanQuery = query.trimmed
        let effectiveSort: MediaListSortOption = (artistId != nil && albumId == nil && music.collectionTrackSort == .DEFAULT_ORDER)
            ? .RATING
            : music.collectionTrackSort

        if cleanQuery.isEmpty, let activeKey, let cached = collectionDetailCache.get(activeKey) {
            let favIds = Set(music.favoriteTracks.map(\.id))
            music.collectionTracks = reconcileTrackList(cached.tracks, favIds: favIds)
            music.collectionTracksTotalCount = cached.totalCount
            music.hasMoreCollectionTracks = cached.hasMore
            music.isLoadingCollection = false
            return
        }

        let cfg = settings.jellyfinConfig
        detailSearchTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 260_000_000)
            guard !Task.isCancelled, let self else { return }
            let term = cleanQuery.isEmpty ? nil : cleanQuery
            do {
                let page = try await self.jellyfin.fetchTracksPaged(
                    cfg,
                    artistId: artistId,
                    albumId: albumId,
                    searchTerm: term,
                    startIndex: 0,
                    limit: 150,
                    sortOrder: effectiveSort.jellyfinSortOrder,
                    sortBy: effectiveSort.jellyfinSortBy
                )
                guard self.collectionLoadEpoch == requestEpoch
                        && self.music.activeCollectionKey == activeKey
                        && self.music.selectedAlbum?.id == albumId
                        && self.music.selectedArtist?.id == artistId
                        && !Task.isCancelled else { return }
                let favIds = Set(self.music.favoriteTracks.map(\.id))
                var reconciled = self.reconcileTrackList(page.items, favIds: favIds)
                if !page.hasMore && effectiveSort != .RECENT {
                    reconciled = MediaListSorter.sortTracks(
                        reconciled,
                        option: effectiveSort,
                        preferTrackIndexFallback: albumId != nil
                    )
                }
                self.music.collectionTracks = reconciled
                self.music.collectionTracksTotalCount = page.totalCount
                self.music.hasMoreCollectionTracks = page.hasMore
                if term == nil, let activeKey {
                    self.collectionDetailCache.put(
                        activeKey,
                        value: CollectionDetailSnapshot(
                            key: activeKey,
                            tracks: reconciled,
                            totalCount: page.totalCount,
                            hasMore: page.hasMore,
                            artistAlbums: self.music.selectedArtistAlbums
                        )
                    )
                }
            } catch is CancellationError {
            } catch {
                guard self.collectionLoadEpoch == requestEpoch && !Task.isCancelled else { return }
                self.report(error)
            }
        }
    }

    // MARK: - Media List Sorting Controls (v1.0.21)

    internal func recordPlaylistOriginalOrder(_ tracks: [JellyfinTrack]) {
        var order: [String: Int] = [:]
        order.reserveCapacity(tracks.count)
        for (idx, track) in tracks.enumerated() {
            if order[track.id] == nil {
                order[track.id] = idx
            }
        }
        playlistOriginalTrackOrder = order
    }

    internal func applyPlaylistTrackSort(_ tracks: [JellyfinTrack], option: MediaListSortOption) -> [JellyfinTrack] {
        switch option {
        case .DEFAULT_ORDER:
            guard !playlistOriginalTrackOrder.isEmpty else { return tracks }
            let orderMap = playlistOriginalTrackOrder
            return tracks.enumerated().sorted { lhs, rhs in
                let lIdx = orderMap[lhs.element.id] ?? Int.max
                let rIdx = orderMap[rhs.element.id] ?? Int.max
                if lIdx != rIdx { return lIdx < rIdx }
                return lhs.offset < rhs.offset
            }.map(\.element)
        case .RATING, .NAME, .RECENT:
            return MediaListSorter.sortTracks(tracks, option: option, preferTrackIndexFallback: false)
        }
    }

    public func setCollectionTrackSort(_ option: MediaListSortOption) {
        if music.selectedPlaylist != nil {
            let effective: MediaListSortOption = option == .RECENT ? .RATING : option
            guard music.collectionTrackSort != effective else { return }
            music.collectionTrackSort = effective
            music.collectionTracks = applyPlaylistTrackSort(music.collectionTracks, option: effective)
            return
        }

        let artistId = music.selectedArtist?.id
        let albumId = music.selectedAlbum?.id
        let effective: MediaListSortOption = (artistId != nil && albumId == nil && option == .DEFAULT_ORDER) ? .RATING : option
        guard music.collectionTrackSort != effective else { return }
        music.collectionTrackSort = effective

        guard artistId != nil || albumId != nil else { return }
        let cfg = settings.jellyfinConfig
        let scope = ensureCacheAccountScope(cfg)
        let newCacheKey: String
        if let artistId {
            newCacheKey = MediaCacheKeys.artistKey(accountScope: scope, artistId: artistId, sortKey: effective.rawValue)
        } else {
            newCacheKey = MediaCacheKeys.albumKey(accountScope: scope, albumId: albumId ?? "", sortKey: effective.rawValue)
        }
        let cleanSearch = music.detailSearchQuery.trimmed
        let preferIndex = albumId != nil

        // Fast-path: fully loaded collection without server search & not needing server-side DateCreated
        if !music.hasMoreCollectionTracks && effective != .RECENT && cleanSearch.isEmpty && !music.collectionTracks.isEmpty {
            let sorted = MediaListSorter.sortTracks(music.collectionTracks, option: effective, preferTrackIndexFallback: preferIndex)
            music.activeCollectionKey = newCacheKey
            music.collectionTracks = sorted
            collectionDetailCache.put(
                newCacheKey,
                value: CollectionDetailSnapshot(
                    key: newCacheKey,
                    tracks: sorted,
                    totalCount: max(music.collectionTracksTotalCount, sorted.count),
                    hasMore: false,
                    artistAlbums: music.selectedArtistAlbums
                )
            )
            return
        }

        // Optimistic immediate local reorder for instant UI response
        if effective != .RECENT && !music.collectionTracks.isEmpty {
            music.collectionTracks = MediaListSorter.sortTracks(
                music.collectionTracks,
                option: effective,
                preferTrackIndexFallback: preferIndex
            )
        }

        music.activeCollectionKey = newCacheKey
        if cleanSearch.isEmpty, let cached = collectionDetailCache.get(newCacheKey) {
            let favIds = Set(music.favoriteTracks.map(\.id))
            music.collectionTracks = reconcileTrackList(cached.tracks, favIds: favIds)
            music.collectionTracksTotalCount = cached.totalCount
            music.hasMoreCollectionTracks = cached.hasMore
            music.isLoadingCollection = false
            if !collectionDetailCache.isStale(cached) {
                return
            }
        }

        guard cfg.isConfigured else { return }
        collectionLoadTask?.cancel()
        detailSearchTask?.cancel()
        loadMoreCollectionTracksTask?.cancel()
        collectionLoadEpoch += 1
        let requestEpoch = collectionLoadEpoch
        let term = cleanSearch.isEmpty ? nil : cleanSearch
        music.isLoadingMoreCollectionTracks = false

        collectionLoadTask = Task { [weak self] in
            guard let self else { return }
            do {
                let page = try await self.jellyfin.fetchTracksPaged(
                    cfg,
                    artistId: artistId,
                    albumId: albumId,
                    searchTerm: term,
                    startIndex: 0,
                    limit: 150,
                    sortOrder: effective.jellyfinSortOrder,
                    sortBy: effective.jellyfinSortBy
                )
                guard self.collectionLoadEpoch == requestEpoch
                        && self.music.activeCollectionKey == newCacheKey
                        && self.music.selectedArtist?.id == artistId
                        && self.music.selectedAlbum?.id == albumId
                        && !Task.isCancelled else { return }
                let favIds = Set(self.music.favoriteTracks.map(\.id))
                var reconciled = self.reconcileTrackList(page.items, favIds: favIds)
                if !page.hasMore && effective != .RECENT {
                    reconciled = MediaListSorter.sortTracks(reconciled, option: effective, preferTrackIndexFallback: preferIndex)
                }
                self.music.collectionTracks = reconciled
                self.music.collectionTracksTotalCount = page.totalCount
                self.music.hasMoreCollectionTracks = page.hasMore
                self.music.isLoadingCollection = false
                if term == nil {
                    self.collectionDetailCache.put(
                        newCacheKey,
                        value: CollectionDetailSnapshot(
                            key: newCacheKey,
                            tracks: reconciled,
                            totalCount: page.totalCount,
                            hasMore: page.hasMore,
                            artistAlbums: self.music.selectedArtistAlbums
                        )
                    )
                }
            } catch is CancellationError {
            } catch {
                guard self.collectionLoadEpoch == requestEpoch && !Task.isCancelled else { return }
                self.music.isLoadingCollection = false
                self.report(error)
            }
        }
    }

    public func setArtistAlbumSort(_ option: MediaListSortOption) {
        let effective: MediaListSortOption = option == .DEFAULT_ORDER ? .RATING : option
        guard music.artistAlbumSort != effective else { return }
        music.artistAlbumSort = effective

        if effective != .RECENT {
            music.selectedArtistAlbums = MediaListSorter.sortAlbums(music.selectedArtistAlbums, option: effective)
            return
        }

        guard let artistId = music.selectedArtist?.id, settings.jellyfinConfig.isConfigured else { return }
        let cfg = settings.jellyfinConfig
        let requestEpoch = collectionLoadEpoch
        Task { [weak self] in
            guard let self else { return }
            do {
                let page = try await self.jellyfin.fetchAlbumsPaged(
                    cfg,
                    artistId: artistId,
                    startIndex: 0,
                    limit: 60,
                    sortBy: effective.jellyfinSortBy,
                    sortOrder: effective.jellyfinSortOrder
                )
                guard self.collectionLoadEpoch == requestEpoch
                        && self.music.selectedArtist?.id == artistId
                        && self.music.artistAlbumSort == effective
                        && !Task.isCancelled else { return }
                self.music.selectedArtistAlbums = page.items
            } catch is CancellationError {
            } catch {
                guard self.collectionLoadEpoch == requestEpoch && !Task.isCancelled else { return }
                self.report(error)
            }
        }
    }

    public func setFavoriteTrackSort(_ option: MediaListSortOption) {
        let effective: MediaListSortOption = option == .DEFAULT_ORDER ? .RATING : option
        guard music.favoriteTrackSort != effective else { return }
        music.favoriteTrackSort = effective
        music.favoriteTracks = MediaListSorter.sortTracks(music.favoriteTracks, option: effective)
    }

    public func setLibraryAlbumSort(_ option: MediaListSortOption) {
        let effective: MediaListSortOption = option == .DEFAULT_ORDER ? .RATING : option
        guard music.libraryAlbumSort != effective else { return }
        music.libraryAlbumSort = effective

        if effective != .RECENT && !music.albums.isEmpty {
            music.albums = MediaListSorter.sortAlbums(music.albums, option: effective)
        }

        let cfg = settings.jellyfinConfig
        let activeLibId = music.selectedLibraryId
        let includeFolders = isCurrentLibraryAudiobookLike

        if !music.hasMoreAlbums && effective != .RECENT {
            updateCachedLibraryCatalogSortSnapshot(config: cfg, libraryId: activeLibId)
            return
        }

        guard cfg.isConfigured else { return }
        librarySectionLoadTask?.cancel()
        loadMoreAlbumsTask?.cancel()
        music.isLoadingMoreAlbums = false
        let requestEpoch = libraryLoadEpoch

        librarySectionLoadTask = Task { [weak self] in
            guard let self else { return }
            do {
                let page = try await self.jellyfin.fetchAlbumsPaged(
                    cfg,
                    parentId: activeLibId,
                    includeFolders: includeFolders,
                    startIndex: 0,
                    limit: 60,
                    sortBy: includeFolders ? nil : effective.jellyfinSortBy,
                    sortOrder: includeFolders ? nil : effective.jellyfinSortOrder
                )
                guard self.libraryLoadEpoch == requestEpoch
                        && self.music.selectedLibraryId == activeLibId
                        && self.music.libraryAlbumSort == effective
                        && !Task.isCancelled else { return }
                self.music.albums = (!page.hasMore && effective != .RECENT)
                    ? MediaListSorter.sortAlbums(page.items, option: effective)
                    : page.items
                self.music.albumsTotalCount = page.totalCount
                self.music.hasMoreAlbums = page.hasMore
                self.updateCachedLibraryCatalogSortSnapshot(config: cfg, libraryId: activeLibId)
            } catch is CancellationError {
            } catch {
                guard self.libraryLoadEpoch == requestEpoch && !Task.isCancelled else { return }
                self.report(error)
            }
        }
    }

    public func setLibraryArtistSort(_ option: MediaListSortOption) {
        let effective: MediaListSortOption = option == .DEFAULT_ORDER ? .RATING : option
        guard music.libraryArtistSort != effective else { return }
        music.libraryArtistSort = effective

        if effective != .RECENT && !music.artists.isEmpty {
            music.artists = MediaListSorter.sortArtists(music.artists, option: effective)
        }

        let cfg = settings.jellyfinConfig
        let activeLibId = music.selectedLibraryId

        if !music.hasMoreArtists && effective != .RECENT {
            updateCachedLibraryCatalogSortSnapshot(config: cfg, libraryId: activeLibId)
            return
        }

        guard cfg.isConfigured else { return }
        librarySectionLoadTask?.cancel()
        loadMoreArtistsTask?.cancel()
        music.isLoadingMoreArtists = false
        let requestEpoch = libraryLoadEpoch

        librarySectionLoadTask = Task { [weak self] in
            guard let self else { return }
            do {
                let page = try await self.jellyfin.fetchArtistsPaged(
                    cfg,
                    parentId: activeLibId,
                    startIndex: 0,
                    limit: 60,
                    sortBy: effective.jellyfinSortBy,
                    sortOrder: effective.jellyfinSortOrder
                )
                guard self.libraryLoadEpoch == requestEpoch
                        && self.music.selectedLibraryId == activeLibId
                        && self.music.libraryArtistSort == effective
                        && !Task.isCancelled else { return }
                let enriched = self.enrichArtistsFromCurrentCatalog(page.items)
                self.music.artists = (!page.hasMore && effective != .RECENT)
                    ? MediaListSorter.sortArtists(enriched, option: effective)
                    : enriched
                self.music.artistsTotalCount = page.totalCount
                self.music.hasMoreArtists = page.hasMore
                self.updateCachedLibraryCatalogSortSnapshot(config: cfg, libraryId: activeLibId)
            } catch is CancellationError {
            } catch {
                guard self.libraryLoadEpoch == requestEpoch && !Task.isCancelled else { return }
                self.report(error)
            }
        }
    }

    private func updateCachedLibraryCatalogSortSnapshot(config: JellyfinConfig, libraryId: String?) {
        guard config.isConfigured else { return }
        let scope = ensureCacheAccountScope(config)
        let key = MediaCacheKeys.libraryKey(accountScope: scope, libraryId: libraryId)
        guard var snap = libraryCatalogCache.get(key) else { return }
        snap.albums = music.albums
        snap.albumsTotalCount = music.albumsTotalCount
        snap.hasMoreAlbums = music.hasMoreAlbums
        snap.artists = music.artists
        snap.artistsTotalCount = music.artistsTotalCount
        snap.hasMoreArtists = music.hasMoreArtists
        libraryCatalogCache.put(key, value: snap)
    }

    // MARK: - Audiobook Detail & Forward-Ordered Paginated Queue

    public func openAudiobookDetail(_ album: JellyfinAlbum, initialTotal: Int? = nil) {
        let validTabs: Set<AppTab> = [.DISCOVER, .PODCASTS, .MUSIC_LIBRARY]
        if !validTabs.contains(selectedTab) {
            selectedTab = album.isPodcast ? .PODCASTS : .MUSIC_LIBRARY
        }
        cancelDrillDownAndPaginationTasks()
        collectionLoadEpoch += 1
        music.selectedArtist = nil
        music.selectedArtistAlbums = []
        music.selectedAlbum = nil
        music.selectedPlaylist = nil
        clearCollectionDetailState()
        let initialCount = max(album.songCount, initialTotal ?? 0)
        let defaultAscending = !album.isPodcast
        audiobookDetail = AudiobookDetailState(
            album: album,
            totalEpisodes: initialCount,
            sortAscending: defaultAscending,
            selectedSegmentIndex: 0,
            segments: AudiobookPagination.buildSegments(totalEpisodes: initialCount),
            segmentTracks: [],
            isLoadingSegment: true
        )
        loadAudiobookSegment(index: 0)
    }

    public func closeAudiobookDetail() {
        audiobookSearchTask?.cancel()
        audiobookSegmentTask?.cancel()
        audiobookDetail = AudiobookDetailState()
    }

    public func loadAudiobookSegment(index: Int) {
        guard let album = audiobookDetail.album else { return }
        audiobookSegmentTask?.cancel()
        let safeIndex = max(0, index)
        let priorTotal = audiobookDetail.totalEpisodes
        let expectedSize = AudiobookPagination.segmentSizeForTotal(priorTotal)
        let startOffset = safeIndex * expectedSize
        let sortAscending = audiobookDetail.sortAscending
        let sortOrder = sortAscending ? "Ascending" : "Descending"
        let effectiveSortBy: String? = album.isPodcast ? "SortName" : nil

        audiobookDetail.selectedSegmentIndex = safeIndex
        audiobookDetail.isLoadingSegment = true
        audiobookDetail.error = nil

        audiobookSegmentTask = Task { [weak self] in
            guard let self else { return }
            do {
                let config = self.settings.jellyfinConfig
                var page = try await self.jellyfin.fetchTracksPaged(
                    config,
                    albumId: album.id,
                    startIndex: startOffset,
                    limit: expectedSize,
                    sortOrder: sortOrder,
                    sortBy: effectiveSortBy
                )
                let realTotal = max(page.totalCount, page.items.count + startOffset)
                let realSize = AudiobookPagination.segmentSizeForTotal(realTotal)
                if safeIndex == 0 && expectedSize != realSize && realTotal > 1000 {
                    page = try await self.jellyfin.fetchTracksPaged(
                        config,
                        albumId: album.id,
                        startIndex: 0,
                        limit: realSize,
                        sortOrder: sortOrder,
                        sortBy: effectiveSortBy
                    )
                }
                guard !Task.isCancelled,
                      self.audiobookDetail.album?.id == album.id,
                      self.audiobookDetail.selectedSegmentIndex == safeIndex,
                      self.audiobookDetail.sortAscending == sortAscending else { return }
                self.audiobookDetail.totalEpisodes = max(realTotal, page.totalCount)
                self.audiobookDetail.segments = AudiobookPagination.buildSegments(totalEpisodes: self.audiobookDetail.totalEpisodes)
                self.audiobookDetail.segmentTracks = page.items
                self.audiobookDetail.isLoadingSegment = false
                self.reconcileFavoriteFlags()
            } catch is CancellationError {
            } catch {
                guard !Task.isCancelled, self.audiobookDetail.album?.id == album.id else { return }
                self.audiobookDetail.isLoadingSegment = false
                self.audiobookDetail.error = error.localizedDescription
            }
        }
    }

    // MARK: - Direct Artist Navigation from Fullscreen Player & Album Detail (v1.0.16)

    public func openArtistByNameFromPlayer(_ artistName: String) {
        let cleanName = artistName.trimmed
        guard !cleanName.isEmpty else { return }
        let cfg = settings.jellyfinConfig
        guard cfg.isConfigured else {
            toastMessage = "请先配置 Jellyfin 媒体服务器"
            return
        }

        openArtistLookupTask?.cancel()
        if let loadedExact = music.artists.first(where: { $0.name.trimmed.caseInsensitiveCompare(cleanName) == .orderedSame }) {
            navigateToResolvedArtist(loadedExact)
            return
        }

        openArtistLookupTask = Task { [weak self] in
            guard let self else { return }
            let currentLibId = self.music.selectedLibraryId
            let primaryItems = (try? await self.jellyfin.fetchArtistsPaged(
                cfg,
                parentId: currentLibId,
                searchTerm: cleanName,
                startIndex: 0,
                limit: 20
            ))?.items ?? []
            guard !Task.isCancelled else { return }

            let searchItems: [JellyfinArtist]
            if !primaryItems.isEmpty || currentLibId == nil {
                searchItems = primaryItems
            } else {
                searchItems = (try? await self.jellyfin.fetchArtistsPaged(
                    cfg,
                    parentId: nil,
                    searchTerm: cleanName,
                    startIndex: 0,
                    limit: 20
                ))?.items ?? []
            }
            guard !Task.isCancelled else { return }

            let resolved = searchItems.first(where: { $0.name.trimmed.caseInsensitiveCompare(cleanName) == .orderedSame })
                ?? searchItems.first(where: { $0.name.trimmed.localizedCaseInsensitiveContains(cleanName) })
                ?? searchItems.first

            if let resolved {
                self.navigateToResolvedArtist(resolved)
            } else {
                self.toastMessage = "未在 Jellyfin 曲库中找到歌手「\(cleanName)」"
            }
        }
    }

    private func navigateToResolvedArtist(_ artist: JellyfinArtist) {
        closeAudiobookDetail()
        isFullscreen = false
        if appMode != .MUSIC {
            editSettings { $0.appMode = .MUSIC }
        }
        if selectedTab != .MUSIC_LIBRARY {
            selectedTab = .MUSIC_LIBRARY
        }
        openArtist(artist)
    }

    public func toggleAudiobookSortOrder() {
        guard audiobookDetail.album != nil else { return }
        audiobookDetail.sortAscending.toggle()
        audiobookDetail.selectedSegmentIndex = 0
        loadAudiobookSegment(index: 0)
    }

    public func setAudiobookSearchOpen(_ open: Bool) {
        audiobookDetail.isSearchOpen = open
        if !open {
            audiobookSearchTask?.cancel()
            audiobookDetail.searchQuery = ""
            audiobookDetail.searchResults = []
            audiobookDetail.isSearching = false
        }
    }

    public func searchInAudiobook(_ query: String) {
        audiobookDetail.searchQuery = query
        audiobookSearchTask?.cancel()
        let clean = query.trimmed
        guard !clean.isEmpty, let album = audiobookDetail.album else {
            audiobookDetail.searchResults = []
            audiobookDetail.isSearching = false
            return
        }
        audiobookDetail.isSearching = true
        audiobookSearchTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 220_000_000)
            guard !Task.isCancelled, let self else { return }
            defer { self.audiobookDetail.isSearching = false }
            do {
                let config = self.settings.jellyfinConfig
                var items = try await self.jellyfin.fetchTracksPaged(
                    config,
                    albumId: album.id,
                    searchTerm: clean,
                    startIndex: 0,
                    limit: 80,
                    sortOrder: "Ascending"
                ).items
                if items.isEmpty, let epNum = AudiobookPagination.extractEpisodeNumberHint(clean) {
                    let safeTotal = max(1, self.audiobookDetail.totalEpisodes)
                    let start = min(max(0, safeTotal - 1), epNum - 1)
                    items = try await self.jellyfin.fetchTracksPaged(
                        config,
                        albumId: album.id,
                        startIndex: start,
                        limit: 5,
                        sortOrder: "Ascending"
                    ).items
                }
                guard self.audiobookDetail.album?.id == album.id else { return }
                self.audiobookDetail.searchResults = items
                self.reconcileFavoriteFlags()
            } catch is CancellationError {
            } catch {
                self.audiobookDetail.error = error.localizedDescription
            }
        }
    }

    public func playAudiobookEpisode(_ track: JellyfinTrack, knownAscendingIndex: Int? = nil, openFullscreen: Bool = true) {
        if music.playMode == .SHUFFLE {
            music.playMode = .LOOP_ALL
        }
        music.queue = [track]
        music.currentIndex = 0
        loadMusicTrack(track)
        if openFullscreen { isFullscreen = true }

        let albumId = (track.albumId?.trimmed.isEmpty == false ? track.albumId : audiobookDetail.album?.id) ?? ""
        let albumName = audiobookDetail.album?.name ?? track.album
        guard !albumId.isEmpty else {
            music.audiobookQueueWindow = nil
            return
        }

        let hintTotal = max(audiobookDetail.totalEpisodes, audiobookDetail.album?.songCount ?? 0)
        let isPodcastContext = (audiobookDetail.album?.id == albumId && audiobookDetail.album?.isPodcast == true) || track.isPodcast
        let podcastSortAscending = (audiobookDetail.album?.id == albumId) ? audiobookDetail.sortAscending : false
        perform {
            let config = self.settings.jellyfinConfig
            if isPodcastContext {
                let page = try await self.jellyfin.fetchTracksPaged(
                    config,
                    albumId: albumId,
                    startIndex: 0,
                    limit: 150,
                    sortOrder: podcastSortAscending ? "Ascending" : "Descending",
                    sortBy: "SortName"
                )
                guard self.music.currentTrack?.id == track.id else { return }
                var queueItems = page.items
                let idx: Int
                if let existing = queueItems.firstIndex(where: { $0.id == track.id }) {
                    idx = existing
                } else {
                    queueItems.insert(track, at: 0)
                    idx = 0
                }
                self.music.queue = queueItems
                self.music.currentIndex = idx
                self.music.audiobookQueueWindow = nil
                self.reconcileFavoriteFlags()
                self.schedulePersistSession()
                return
            }
            var total = hintTotal
            if total <= 0 {
                let probe = try await self.jellyfin.fetchTracksPaged(config, albumId: albumId, startIndex: 0, limit: 1, sortOrder: "Ascending")
                total = max(1, probe.totalCount)
            }
            let ascIndex: Int
            if let known = knownAscendingIndex {
                ascIndex = max(0, known)
            } else {
                ascIndex = await self.jellyfin.resolveTrackAscendingOffset(config, albumId: albumId, track: track, totalCount: total)
            }
            let windowPage = try await self.jellyfin.fetchTracksPaged(
                config,
                albumId: albumId,
                startIndex: ascIndex,
                limit: 150,
                sortOrder: "Ascending"
            )
            guard self.music.currentTrack?.id == track.id else { return }
            let resolvedTotal = max(total, windowPage.totalCount, ascIndex + windowPage.items.count)
            var queueItems = windowPage.items
            let idx: Int
            if let existing = queueItems.firstIndex(where: { $0.id == track.id }) {
                idx = existing
            } else {
                queueItems.insert(track, at: 0)
                idx = 0
            }
            self.music.queue = queueItems
            self.music.currentIndex = idx
            self.music.audiobookQueueWindow = AudiobookQueueWindow(
                albumId: albumId,
                albumName: albumName,
                totalEpisodes: resolvedTotal,
                windowStartIndex: ascIndex,
                windowEndIndex: ascIndex + windowPage.items.count
            )
            self.reconcileFavoriteFlags()
            self.schedulePersistSession()
        }
    }

    internal func maybeExtendAudiobookQueueForward() {
        guard !isExtendingAudiobookQueue,
              let window = music.audiobookQueueWindow,
              window.windowEndIndex < window.totalEpisodes,
              music.currentIndex >= music.queue.count - 5 else { return }
        isExtendingAudiobookQueue = true
        perform {
            defer { self.isExtendingAudiobookQueue = false }
            let page = try await self.jellyfin.fetchTracksPaged(
                self.settings.jellyfinConfig,
                albumId: window.albumId,
                startIndex: window.windowEndIndex,
                limit: 150,
                sortOrder: "Ascending"
            )
            guard var active = self.music.audiobookQueueWindow, active.albumId == window.albumId else { return }
            let existing = Set(self.music.queue.map(\.id))
            let appended = page.items.filter { !existing.contains($0.id) }
            self.music.queue.append(contentsOf: appended)
            active.windowEndIndex = window.windowEndIndex + page.items.count
            active.totalEpisodes = max(active.totalEpisodes, page.totalCount)
            self.music.audiobookQueueWindow = active
            self.reconcileFavoriteFlags()
        }
    }

    internal func playNextMusicTrack() {
        guard !music.queue.isEmpty else { return }
        if music.playMode == .LOOP_ONE {
            playMusicQueueIndex(max(0, music.currentIndex))
            return
        }
        if let window = music.audiobookQueueWindow {
            let nextIdx = music.currentIndex + 1
            if music.queue.indices.contains(nextIdx) {
                playMusicQueueIndex(nextIdx)
                maybeExtendAudiobookQueueForward()
            } else if window.windowEndIndex < window.totalEpisodes {
                perform {
                    let page = try await self.jellyfin.fetchTracksPaged(
                        self.settings.jellyfinConfig,
                        albumId: window.albumId,
                        startIndex: window.windowEndIndex,
                        limit: 150,
                        sortOrder: "Ascending"
                    )
                    guard var active = self.music.audiobookQueueWindow, active.albumId == window.albumId else { return }
                    let existing = Set(self.music.queue.map(\.id))
                    let appended = page.items.filter { !existing.contains($0.id) }
                    let targetIndex = self.music.queue.count
                    self.music.queue.append(contentsOf: appended)
                    active.windowEndIndex = window.windowEndIndex + page.items.count
                    active.totalEpisodes = max(active.totalEpisodes, page.totalCount)
                    self.music.audiobookQueueWindow = active
                    self.reconcileFavoriteFlags()
                    if self.music.queue.indices.contains(targetIndex) {
                        self.playMusicQueueIndex(targetIndex)
                    } else {
                        self.toastMessage = "已播完本书最后一集"
                    }
                }
            } else {
                toastMessage = "已播完本书最后一集"
            }
            return
        }
        if music.isOfflineFallback {
            let cachedIndices = music.queue.indices.filter { isTrackAudioCached(music.queue[$0].id) }
            guard !cachedIndices.isEmpty else {
                toastMessage = "离线缓存模式：队列中没有已缓存的本地曲目"
                return
            }
            if music.playMode == .SHUFFLE {
                let target = cachedIndices.randomElement() ?? cachedIndices[0]
                playMusicQueueIndex(target)
                return
            }
            let count = music.queue.count
            for offset in 1...count {
                let candidate = (music.currentIndex + offset) % count
                if isTrackAudioCached(music.queue[candidate].id) {
                    playMusicQueueIndex(candidate)
                    return
                }
            }
        }
        let nextIndex = music.playMode == .SHUFFLE
            ? Int.random(in: music.queue.indices)
            : (music.currentIndex + 1) % music.queue.count
        playMusicQueueIndex(max(0, nextIndex))
    }

    internal func playPreviousMusicTrack() {
        guard !music.queue.isEmpty else { return }
        if let window = music.audiobookQueueWindow, music.currentIndex <= 0, window.windowStartIndex > 0 {
            let prevStart = max(0, window.windowStartIndex - 50)
            let count = window.windowStartIndex - prevStart
            perform {
                let page = try await self.jellyfin.fetchTracksPaged(
                    self.settings.jellyfinConfig,
                    albumId: window.albumId,
                    startIndex: prevStart,
                    limit: count,
                    sortOrder: "Ascending"
                )
                guard var active = self.music.audiobookQueueWindow, active.albumId == window.albumId, !page.items.isEmpty else { return }
                let existing = Set(self.music.queue.map(\.id))
                let prepended = page.items.filter { !existing.contains($0.id) }
                guard !prepended.isEmpty else { return }
                self.music.queue.insert(contentsOf: prepended, at: 0)
                active.windowStartIndex = prevStart
                self.music.audiobookQueueWindow = active
                self.reconcileFavoriteFlags()
                self.playMusicQueueIndex(prepended.count - 1)
            }
            return
        }
        if music.isOfflineFallback {
            let count = music.queue.count
            for offset in 1...count {
                let candidate = (music.currentIndex - offset + count) % count
                if isTrackAudioCached(music.queue[candidate].id) {
                    playMusicQueueIndex(candidate)
                    return
                }
            }
            toastMessage = "离线缓存模式：队列中没有已缓存的本地曲目"
            return
        }
        let prevIdx = (music.currentIndex - 1 + music.queue.count) % music.queue.count
        playMusicQueueIndex(prevIdx)
    }

    // MARK: - Two-Stage Global Media Search

    public func openMediaSearch() {
        mediaSearch.isOpen = true
        mediaSearch.error = nil
    }

    public func closeMediaSearch() {
        suggestionSearchTask?.cancel()
        catalogSearchTask?.cancel()
        mediaSearch.isOpen = false
    }

    public func setMediaSearchGridLayout(_ grid: Bool) {
        mediaSearch.useGridLayout = grid
    }

    public func removeSearchHistoryItem(_ item: String) {
        editSettings { $0.searchHistoryJson = SearchHistoryCodec.removeQuery(currentJson: $0.searchHistoryJson, query: item) }
    }

    public func clearSearchHistory() {
        editSettings { $0.searchHistoryJson = "[]" }
    }

    public func updateMediaSearchInput(_ query: String) {
        mediaSearch.query = query
        suggestionSearchTask?.cancel()
        let clean = query.trimmed
        if clean.isEmpty {
            mediaSearch.phase = .IDLE
            mediaSearch.suggestions = []
            mediaSearch.isLoadingSuggestions = false
            return
        }
        guard appMode == .MUSIC, settings.jellyfinConfig.isConfigured else {
            return
        }
        mediaSearch.phase = .SUGGESTING
        mediaSearch.isLoadingSuggestions = true
        mediaSearch.searchAllLibraries = false
        let parentId = music.selectedLibraryId
        let isAudiobook = isSelectedLibrarySpecificallyAudiobook
        suggestionSearchTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 200_000_000)
            guard !Task.isCancelled, let self else { return }
            defer { self.mediaSearch.isLoadingSuggestions = false }
            do {
                let items = try await self.jellyfin.fetchSearchSuggestions(
                    self.settings.jellyfinConfig,
                    query: clean,
                    parentId: parentId,
                    isAudiobookLibrary: isAudiobook,
                    limit: 12
                )
                self.mediaSearch.suggestions = items
            } catch is CancellationError {
            } catch {
                self.mediaSearch.suggestions = []
            }
        }
    }

    public func confirmMediaSearch(_ rawQuery: String? = nil) {
        let clean = (rawQuery ?? mediaSearch.query).trimmed
        guard !clean.isEmpty else { return }
        suggestionSearchTask?.cancel()
        catalogSearchTask?.cancel()
        externalSearchTask?.cancel()
        mediaSearch.query = clean
        mediaSearch.phase = .RESULTS
        mediaSearch.isSearching = true
        mediaSearch.error = nil
        mediaSearch.searchAllLibraries = false
        mediaSearch.externalTracks = []
        mediaSearch.externalAvailableSources = []
        mediaSearch.selectedExternalSourceGroup = "all"
        mediaSearch.isSearchingExternal = false
        mediaSearch.externalSearchAttempted = false
        mediaSearch.externalSearchError = nil
        mediaSearch.externalSearchUnsupported = false
        if mediaSearch.musicTab == .EXTERNAL && (!settings.chartBridgeConfig.isConfigured || isSelectedLibrarySpecificallyAudiobook) {
            mediaSearch.musicTab = .ALL
        }
        editSettings { $0.searchHistoryJson = SearchHistoryCodec.addQuery(currentJson: $0.searchHistoryJson, query: clean) }

        if appMode == .MUSIC {
            let parentId = music.selectedLibraryId
            let includeFolders = isCurrentLibraryAudiobookLike
            catalogSearchTask = Task { [weak self] in
                guard let self else { return }
                defer { self.mediaSearch.isSearching = false }
                guard self.settings.jellyfinConfig.isConfigured else {
                    self.mediaSearch.error = "请先在设置中配置 Jellyfin 服务器"
                    return
                }
                let config = self.settings.jellyfinConfig
                async let tracksTask = try? self.jellyfin.fetchTracksPaged(
                    config,
                    parentId: parentId,
                    searchTerm: clean,
                    startIndex: 0,
                    limit: 150,
                    sortOrder: MediaListSortOption.RATING.jellyfinSortOrder,
                    sortBy: MediaListSortOption.RATING.jellyfinSortBy
                )
                async let artistsTask = try? self.jellyfin.fetchArtistsPaged(
                    config,
                    parentId: parentId,
                    searchTerm: clean,
                    startIndex: 0,
                    limit: 60,
                    sortBy: MediaListSortOption.RATING.jellyfinSortBy,
                    sortOrder: MediaListSortOption.RATING.jellyfinSortOrder
                )
                async let albumsTask = try? self.jellyfin.fetchAlbumsPaged(
                    config,
                    parentId: parentId,
                    searchTerm: clean,
                    includeFolders: includeFolders,
                    startIndex: 0,
                    limit: 60,
                    sortBy: includeFolders ? nil : MediaListSortOption.RATING.jellyfinSortBy,
                    sortOrder: includeFolders ? nil : MediaListSortOption.RATING.jellyfinSortOrder
                )

                let trackPage = await tracksTask
                let artistPage = await artistsTask
                let albumPage = await albumsTask
                guard !Task.isCancelled else { return }

                self.mediaSearch.musicTracks = trackPage?.items ?? []
                self.mediaSearch.musicTracksTotalCount = trackPage?.totalCount ?? 0
                self.mediaSearch.hasMoreMusicTracks = trackPage?.hasMore ?? false
                self.mediaSearch.musicAlbums = albumPage?.items ?? []
                self.mediaSearch.musicArtists = self.enrichArtistsFromCurrentCatalog(artistPage?.items ?? [])
                self.mediaSearch.musicPlaylists = self.music.playlists.filter {
                    $0.name.localizedCaseInsensitiveContains(clean) || $0.overview.localizedCaseInsensitiveContains(clean)
                }
                self.reconcileFavoriteFlags()

                // Auto-fallback to optional external music-bridge search when Jellyfin finds 0 tracks
                // (strictly gated on chartBridgeConfig.isConfigured and non-Audiobook library).
                if self.settings.chartBridgeConfig.isConfigured
                    && !self.isSelectedLibrarySpecificallyAudiobook
                    && (self.mediaSearch.musicTracks.isEmpty || self.mediaSearch.musicTab == .EXTERNAL) {
                    self.triggerExternalMusicSearch(clean, autoFallback: true)
                }
            }
        } else {
            catalogSearchTask = Task { [weak self] in
                guard let self else { return }
                defer { self.mediaSearch.isSearching = false }
                let jfConfig = self.settings.jellyfinConfig
                let server = self.activeServer
                let jfClient = self.jellyfin
                let olClient = self.openList
                async let jfTask: [JellyfinVideoItem] = {
                    guard jfConfig.isConfigured else { return [] }
                    return (try? await jfClient.fetchVideoItems(jfConfig, searchTerm: clean, limit: 80)) ?? []
                }()
                async let olTask: [RemoteMediaItem] = {
                    guard let server else { return [] }
                    return (try? await olClient.searchMedia(server: server, keyword: clean)) ?? []
                }()
                let jfItems = await jfTask
                let olItems = await olTask
                guard !Task.isCancelled else { return }
                self.mediaSearch.jellyfinVideoResults = jfItems
                self.mediaSearch.openListVideoResults = olItems
                self.mediaSearch.localVideoResults = self.localVideos.filter {
                    $0.title.localizedCaseInsensitiveContains(clean) || $0.folderName.localizedCaseInsensitiveContains(clean)
                }
            }
        }
    }

    public func switchMediaSearchLibrary(_ libraryId: String?) {
        if let libraryId {
            mediaSearch.searchAllLibraries = false
            if music.selectedLibraryId != libraryId {
                selectMusicLibrary(id: libraryId)
            }
        } else {
            mediaSearch.searchAllLibraries = true
        }
        let current = mediaSearch.query.trimmed
        guard !current.isEmpty else { return }
        if mediaSearch.phase == .SUGGESTING {
            updateMediaSearchInput(current)
        } else if mediaSearch.phase == .RESULTS {
            confirmMediaSearch(current)
        }
    }

    public func loadMoreMediaSearchTracks() {
        guard !mediaSearch.isLoadingMoreMusicTracks, mediaSearch.hasMoreMusicTracks else { return }
        let clean = mediaSearch.query.trimmed
        guard !clean.isEmpty else { return }
        mediaSearch.isLoadingMoreMusicTracks = true
        let parentId = mediaSearch.searchAllLibraries ? nil : music.selectedLibraryId
        perform {
            defer { self.mediaSearch.isLoadingMoreMusicTracks = false }
            let page = try await self.jellyfin.fetchTracksPaged(
                self.settings.jellyfinConfig,
                parentId: parentId,
                searchTerm: clean,
                startIndex: self.mediaSearch.musicTracks.count,
                limit: 150,
                sortOrder: MediaListSortOption.RATING.jellyfinSortOrder,
                sortBy: MediaListSortOption.RATING.jellyfinSortBy
            )
            let existing = Set(self.mediaSearch.musicTracks.map(\.id))
            self.mediaSearch.musicTracks.append(contentsOf: page.items.filter { !existing.contains($0.id) })
            self.mediaSearch.musicTracksTotalCount = page.totalCount
            self.mediaSearch.hasMoreMusicTracks = page.hasMore
            self.reconcileFavoriteFlags()
        }
    }
}
