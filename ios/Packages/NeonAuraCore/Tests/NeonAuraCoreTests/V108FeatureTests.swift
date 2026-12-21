import XCTest
@testable import NeonAuraCore

private struct V108MockTransport: HTTPTransport {
    let handler: @Sendable (URLRequest) throws -> HTTPResult
    func send(_ request: URLRequest) async throws -> HTTPResult {
        try handler(request)
    }
}

final class V108FeatureTests: XCTestCase {

    // MARK: - v1.0.6: Playlist Permissions & Sections

    func testPlaylistPermissionResolver() {
        // 1. Owned private playlist
        let ownPrivate = JellyfinApiClient.resolvePlaylistPermissions(
            currentUserId: "user-1234-ABCD",
            itemCanDelete: true,
            dtoForbidden: false,
            dtoOpenAccess: false,
            dtoOwnerUserId: "user1234abcd",
            dtoShares: [],
            directUserCanEdit: nil,
            directUserForbidden: false
        )
        XCTAssertTrue(ownPrivate.isOwnedByCurrentUser)
        XCTAssertFalse(ownPrivate.isPublic)
        XCTAssertTrue(ownPrivate.canEdit)
        XCTAssertTrue(ownPrivate.canDelete)

        // 2. Owned shared playlist
        let ownShared = JellyfinApiClient.resolvePlaylistPermissions(
            currentUserId: "user-1",
            itemCanDelete: true,
            dtoForbidden: false,
            dtoOpenAccess: true,
            dtoOwnerUserId: "user-1",
            dtoShares: [],
            directUserCanEdit: nil,
            directUserForbidden: false
        )
        XCTAssertTrue(ownShared.isOwnedByCurrentUser)
        XCTAssertTrue(ownShared.isPublic)
        XCTAssertTrue(ownShared.canEdit)
        let ownSharedPl = JellyfinPlaylist(id: "p1", name: "My Public", isPublic: ownShared.isPublic, canEdit: ownShared.canEdit, canDelete: ownShared.canDelete, isOwnedByCurrentUser: ownShared.isOwnedByCurrentUser)
        XCTAssertTrue(ownSharedPl.isSharedSection)
        XCTAssertEqual(ownSharedPl.visibilityLabel, "我共享的")

        // 3. Another user's read-only shared playlist (403 on DTO)
        let readOnly = JellyfinApiClient.resolvePlaylistPermissions(
            currentUserId: "user-2",
            itemCanDelete: false,
            dtoForbidden: true,
            dtoOpenAccess: nil,
            dtoOwnerUserId: nil,
            dtoShares: [],
            directUserCanEdit: nil,
            directUserForbidden: false
        )
        XCTAssertFalse(readOnly.isOwnedByCurrentUser)
        XCTAssertTrue(readOnly.isPublic)
        XCTAssertFalse(readOnly.canEdit)
        XCTAssertFalse(readOnly.canDelete)
        let readOnlyPl = JellyfinPlaylist(id: "p2", name: "Other Shared", isPublic: readOnly.isPublic, canEdit: readOnly.canEdit, canDelete: readOnly.canDelete, isOwnedByCurrentUser: readOnly.isOwnedByCurrentUser)
        XCTAssertTrue(readOnlyPl.isSharedSection)
        XCTAssertEqual(readOnlyPl.visibilityLabel, "共享 · 只读")

        // 4. Another user's editable shared playlist
        let editableShared = JellyfinApiClient.resolvePlaylistPermissions(
            currentUserId: "user-2",
            itemCanDelete: false,
            dtoForbidden: false,
            dtoOpenAccess: false,
            dtoOwnerUserId: "user-1",
            dtoShares: [PlaylistShareEntry(userId: "USER2", canEdit: true)],
            directUserCanEdit: nil,
            directUserForbidden: false
        )
        XCTAssertFalse(editableShared.isOwnedByCurrentUser)
        XCTAssertTrue(editableShared.canEdit)
        XCTAssertFalse(editableShared.canDelete)
        let editablePl = JellyfinPlaylist(id: "p3", name: "Collab", isPublic: editableShared.isPublic, canEdit: editableShared.canEdit, canDelete: editableShared.canDelete, isOwnedByCurrentUser: editableShared.isOwnedByCurrentUser)
        XCTAssertEqual(editablePl.visibilityLabel, "共享 · 可编辑")
    }

    // MARK: - v1.0.6: Per-Library Queue Isolation

    func testPerLibraryQueueIsolationStore() {
        var store = PerLibraryQueueIsolationStore()
        let song = JellyfinTrack(id: "s1", title: "Night Drive", artist: "Artist A", durationMs: 200_000, streamUrl: "https://example.com/s1")
        let ep = JellyfinTrack(id: "ep1", title: "Chapter 1", artist: "Narrator", durationMs: 900_000, streamUrl: "https://example.com/ep1", itemType: "AudioBook")

        let musicSnap = LibraryPlaybackSnapshot(queue: [song], currentIndex: 0, playMode: .SHUFFLE, playbackSpeed: 1.0, savedPositionMs: 42_000)
        let toBooks = store.switchLibrary(from: "lib-music", to: "lib-books", outgoingSnapshot: musicSnap)
        XCTAssertTrue(toBooks.queue.isEmpty)
        XCTAssertEqual(toBooks.currentIndex, -1)

        let bookSnap = LibraryPlaybackSnapshot(
            queue: [ep],
            currentIndex: 0,
            playMode: .LOOP_ALL,
            playbackSpeed: 1.5,
            savedPositionMs: 310_000,
            audiobookQueueWindow: AudiobookQueueWindow(albumId: "bk1", albumName: "Three Body", totalEpisodes: 1200, windowStartIndex: 0, windowEndIndex: 150)
        )
        let backToMusic = store.switchLibrary(from: "lib-books", to: "lib-music", outgoingSnapshot: bookSnap)
        XCTAssertEqual(backToMusic.queue.map(\.id), ["s1"])
        XCTAssertEqual(backToMusic.savedPositionMs, 42_000)
        XCTAssertEqual(backToMusic.playMode, .SHUFFLE)

        let backToBooks = store.switchLibrary(from: "lib-music", to: "lib-books", outgoingSnapshot: backToMusic)
        XCTAssertEqual(backToBooks.queue.map(\.id), ["ep1"])
        XCTAssertEqual(backToBooks.savedPositionMs, 310_000)
        XCTAssertEqual(backToBooks.playbackSpeed, 1.5, accuracy: 0.001)
        XCTAssertEqual(backToBooks.audiobookQueueWindow?.albumId, "bk1")
    }

    // MARK: - v1.0.6: LocalFavoritesStore v2 (Aliases + ServerConfirmed Protection)

    func testLocalFavoritesAliasConsolidationAndUnconfirmedProtection() {
        let legacyConfig = JellyfinConfig(serverUrl: "https://jf.local/", username: "sky", apiKey: "tok")
        let resolvedConfig = JellyfinConfig(serverUrl: "https://jf.local", username: "sky", apiKey: "tok", userId: "uid-99", displayName: "Sky")
        let trackA = JellyfinTrack(id: "tA", title: "Local Unconfirmed", artist: "Singer", streamUrl: "https://jf.local/tA")
        let trackB = JellyfinTrack(id: "tB", title: "Confirmed On Server", artist: "Singer", streamUrl: "https://jf.local/tB")

        let legacyKey = LocalFavoritesStore.accountKey(for: legacyConfig)
        let step1 = LocalFavoritesStore.recordToggle(rawJson: "", accountKey: legacyKey, track: trackA, favorite: true, syncedToServer: true)

        // Now userId resolves to uid-99; server returns ONLY trackB (omits trackA due to proxy quirk)
        let canonicalKey = LocalFavoritesStore.accountKey(for: resolvedConfig)
        let aliases = LocalFavoritesStore.accountKeyAliases(for: resolvedConfig).filter { $0 != canonicalKey }
        let merged1 = LocalFavoritesStore.mergeWithServer(
            rawJson: step1.json,
            accountKey: canonicalKey,
            serverFavorites: [trackB],
            serverFetchSucceeded: true,
            rebuildUrls: { $0 },
            aliases: aliases
        )
        // trackA MUST survive because it was never in serverConfirmed!
        XCTAssertEqual(Set(merged1.mergedTracks.map(\.id)), Set(["tA", "tB"]))
        let bucketAfter1 = LocalFavoritesStore.bucket(in: merged1.json, config: resolvedConfig)
        XCTAssertTrue(bucketAfter1.serverConfirmed.contains("tB"))
        XCTAssertFalse(bucketAfter1.serverConfirmed.contains("tA"))
        XCTAssertTrue(bucketAfter1.pendingAdd.contains("tA"))

        // Next sync: trackB is unliked on another device (absent from serverFavorites), while trackA still unconfirmed
        let merged2 = LocalFavoritesStore.mergeWithServer(
            rawJson: merged1.json,
            accountKey: canonicalKey,
            serverFavorites: [],
            serverFetchSucceeded: true,
            rebuildUrls: { $0 },
            aliases: aliases
        )
        // trackB (was serverConfirmed) is dropped; trackA (never serverConfirmed) is preserved!
        XCTAssertEqual(merged2.mergedTracks.map(\.id), ["tA"])
    }

    // MARK: - v1.0.7: AppSessionStateStore Codec, Queue Trimming & Account Matching

    func testAppSessionStateStoreRoundTripAndQueueTrimming() throws {
        let cfg = JellyfinConfig(serverUrl: "https://jf.local", username: "sky", apiKey: "k", userId: "u-1")
        let hugeQueue = (0..<400).map { i in
            JellyfinTrack(id: "ep-\(i)", title: "Ep \(i)", artist: "Narrator", durationMs: 60_000, streamUrl: "https://jf.local/ep-\(i)", authHeader: "SECRET", overview: String(repeating: "x", count: 320))
        }
        let snap = PersistedLibrarySnapshot(
            queue: hugeQueue,
            currentIndex: 200,
            playMode: .LOOP_ALL,
            playbackSpeed: 4.5,
            savedPositionMs: 123_456,
            audiobookWindow: PersistedAudiobookWindow(albumId: "alb1", albumName: "Epic", totalEpisodes: 4000, windowStartIndex: 1000, windowEndIndex: 1400)
        )
        let session = PersistedAppSessionState(
            accountKey: LocalFavoritesStore.accountKey(for: cfg),
            selectedTab: .AI_AGENT,
            musicLibrarySectionName: MusicLibrarySection.PLAYLISTS.rawValue,
            selectedMusicLibraryId: "lib-books",
            videoSourceTab: .OPENLIST,
            selectedVideoLibraryId: "vlib-1",
            librarySnapshots: ["lib-books": snap]
        )

        let json = AppSessionStateStore.encode(session)
        XCTAssertFalse(json.contains("SECRET"))
        let decoded = try XCTUnwrap(AppSessionStateStore.decode(json))
        // AI_AGENT tab is sanitized back to DISCOVER on restore
        XCTAssertEqual(decoded.selectedTab, .DISCOVER)
        XCTAssertEqual(decoded.musicLibrarySectionName, MusicLibrarySection.PLAYLISTS.rawValue)
        XCTAssertEqual(decoded.selectedMusicLibraryId, "lib-books")
        XCTAssertEqual(decoded.videoSourceTab, .OPENLIST)
        XCTAssertEqual(decoded.selectedVideoLibraryId, "vlib-1")
        XCTAssertTrue(AppSessionStateStore.matchesAccount(savedAccountKey: decoded.accountKey, config: cfg))

        let restoredSnap = try XCTUnwrap(decoded.librarySnapshots["lib-books"])
        XCTAssertEqual(restoredSnap.queue.count, AppSessionStateStore.maxPersistedQueueItems)
        XCTAssertEqual(restoredSnap.playbackSpeed, 3.0, accuracy: 0.001)
        XCTAssertEqual(restoredSnap.savedPositionMs, 123_456)
        XCTAssertEqual(restoredSnap.queue[restoredSnap.currentIndex].id, "ep-200")
        XCTAssertLessThanOrEqual(restoredSnap.queue[0].overview.count, 240)
        XCTAssertEqual(restoredSnap.audiobookWindow?.windowStartIndex, 1150)
        XCTAssertEqual(restoredSnap.audiobookWindow?.windowEndIndex, 1400)
    }

    // MARK: - v1.0.8: AppVersionCatalog What's New & Update Prompt Rules

    func testAppVersionCatalogRulesAndHighlightSplit() {
        XCTAssertEqual(AppVersionCatalog.normalizeVersionTag(" v1.0.8 "), "1.0.8")
        XCTAssertEqual(AppVersionCatalog.normalizeVersionTag("V1.0.8"), "1.0.8")

        XCTAssertTrue(AppVersionCatalog.shouldShowWhatsNew(lastSeenVersion: "", currentVersion: "1.0.8"))
        XCTAssertTrue(AppVersionCatalog.shouldShowWhatsNew(lastSeenVersion: "1.0.7", currentVersion: "1.0.8"))
        XCTAssertFalse(AppVersionCatalog.shouldShowWhatsNew(lastSeenVersion: "v1.0.8", currentVersion: "1.0.8"))

        XCTAssertTrue(AppVersionCatalog.shouldPromptUpdate(hasUpdate: true, releaseTag: "v1.0.9", dismissedTag: ""))
        XCTAssertFalse(AppVersionCatalog.shouldPromptUpdate(hasUpdate: true, releaseTag: "v1.0.9", dismissedTag: "1.0.9"))
        XCTAssertTrue(AppVersionCatalog.shouldPromptUpdate(hasUpdate: true, releaseTag: "v1.0.10", dismissedTag: "v1.0.9"))
        XCTAssertFalse(AppVersionCatalog.shouldPromptUpdate(hasUpdate: false, releaseTag: "v1.0.8", dismissedTag: ""))

        let history = AppVersionCatalog.buildHistory(currentVersionName: "1.0.8")
        XCTAssertEqual(history.first?.versionName, "v1.0.8")
        XCTAssertFalse(history.first?.featureHighlights.isEmpty ?? true)
        XCTAssertFalse(history.first?.bugFixHighlights.isEmpty ?? true)
    }

    // MARK: - App Store / TestFlight Update Checker (Route B)

    func testAppStoreUpdateCheckerPublishedAndTestFlightStates() async throws {
        // 1. TestFlight / unreleased (resultCount == 0) must not throw and must not flag update
        let unreleasedChecker = AppStoreUpdateChecker(transport: V108MockTransport { _ in
            HTTPResult(data: Data(#"{"resultCount":0,"results":[]}"#.utf8), status: 200, headers: ["Content-Type": "application/json"])
        })
        let tfInfo = try await unreleasedChecker.checkLatestVersion(
            bundleId: "com.aistudio.neonauraplay.ios",
            currentVersionName: "1.0.8",
            preferredRegionCode: "CN"
        )
        XCTAssertFalse(tfInfo.isPublishedOnAppStore)
        XCTAssertFalse(tfInfo.hasUpdate)
        XCTAssertTrue(AppStoreUpdateChecker.isTestFlightReceipt(lastPathComponent: "sandboxReceipt"))
        XCTAssertFalse(AppStoreUpdateChecker.isTestFlightReceipt(lastPathComponent: "receipt"))

        // 2. Published on App Store with newer version
        let publishedChecker = AppStoreUpdateChecker(transport: V108MockTransport { _ in
            let body = #"{"resultCount":1,"results":[{"trackId":6740000001,"version":"1.2.0","releaseNotes":"性能优化与新特性","trackViewUrl":"https://apps.apple.com/cn/app/id6740000001","currentVersionReleaseDate":"2026-12-28T08:00:00Z"}]}"#
            return HTTPResult(data: Data(body.utf8), status: 200, headers: ["Content-Type": "application/json"])
        })
        let liveInfo = try await publishedChecker.checkLatestVersion(
            bundleId: "com.aistudio.neonauraplay.ios",
            currentVersionName: "1.0.8",
            preferredRegionCode: "CN"
        )
        XCTAssertTrue(liveInfo.isPublishedOnAppStore)
        XCTAssertTrue(liveInfo.hasUpdate)
        XCTAssertEqual(liveInfo.version, "1.2.0")
        XCTAssertEqual(liveInfo.trackId, 6740000001)
        XCTAssertEqual(liveInfo.storeUrl, "https://apps.apple.com/cn/app/id6740000001")
    }

    // MARK: - End-to-End Store: Session Restore, Paused Seek, App Store Silent Update

    @MainActor
    func testStoreSessionRestorePausedSeekAndSilentUpdate() async throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("neonaura-v108-\(UUID().uuidString)")
        defer { try? FileManager.default.removeItem(at: dir) }

        let mockTransport = V108MockTransport { req in
            let url = req.url?.absoluteString ?? ""
            if url.contains("itunes.apple.com/lookup") {
                let body = #"{"resultCount":1,"results":[{"trackId":6740000001,"version":"1.1.0","releaseNotes":"App Store 正式版更新说明","trackViewUrl":"https://apps.apple.com/app/id6740000001","currentVersionReleaseDate":"2026-12-25T00:00:00Z"}]}"#
                return HTTPResult(data: Data(body.utf8), status: 200, headers: ["Content-Type": "application/json"])
            }
            return HTTPResult(data: Data(#"{"Items":[],"TotalRecordCount":0}"#.utf8), status: 200, headers: ["Content-Type": "application/json"])
        }

        let player1 = MockMediaPlayerEngine()
        let store1 = try NeonAuraStore(rootDirectory: dir, playerEngine: player1, transport: mockTransport)
        await store1.bootstrap()
        let cfg = JellyfinConfig(serverUrl: "https://jf.test", username: "sky", apiKey: "tok", userId: "uid-1")
        var st = store1.settings
        st.appMode = .MUSIC
        st.jellyfinConfig = cfg
        try await store1.updateSettings(st)

        let t1 = JellyfinTrack(id: "trk-1", title: "Midnight Echo", artist: "Neon", durationMs: 240_000, streamUrl: "https://jf.test/Audio/trk-1/stream?static=true&api_key=tok")
        store1.playMusic(t1, queue: [t1])
        store1.seek(toMs: 77_000)
        store1.setPlaybackSpeed(1.25)
        store1.selectedTab = .MUSIC_LIBRARY
        store1.setMusicLibrarySection(.FAVORITES)
        store1.onAppBackgrounded()
        try await Task.sleep(nanoseconds: 120_000_000)
        store1.shutdown()

        // Cold restart in a fresh store instance
        let player2 = MockMediaPlayerEngine()
        let store2 = try NeonAuraStore(rootDirectory: dir, playerEngine: player2, transport: mockTransport)
        await store2.bootstrap()
        XCTAssertEqual(store2.selectedTab, .MUSIC_LIBRARY)
        XCTAssertEqual(store2.music.librarySection, .FAVORITES)
        XCTAssertEqual(store2.music.currentTrack?.id, "trk-1")
        XCTAssertEqual(store2.music.playbackSpeed, 1.25, accuracy: 0.001)
        XCTAssertFalse(store2.playerState.isPlaying)
        XCTAssertEqual(store2.playerState.positionMs, 77_000)

        // Seeking while paused updates the paused snapshot without auto-playing
        store2.seek(toMs: 95_000)
        XCTAssertFalse(store2.playerState.isPlaying)
        XCTAssertEqual(store2.playerState.positionMs, 95_000)

        // Check What's New & App Store silent update check
        XCTAssertNotNil(store2.pendingWhatsNewRelease)
        store2.dismissWhatsNewAndMarkSeen()
        XCTAssertNil(store2.pendingWhatsNewRelease)

        let rel = await store2.checkForUpdatesAsync(silent: true)
        XCTAssertEqual(rel?.version, "1.1.0")
        XCTAssertEqual(store2.pendingUpdatePromptRelease?.version, "1.1.0")

        store2.ignoreUpdatePromptVersion("1.1.0")
        XCTAssertNil(store2.pendingUpdatePromptRelease)
        let relAgain = await store2.checkForUpdatesAsync(silent: true)
        XCTAssertEqual(relAgain?.version, "1.1.0")
        // Ignored version must NOT re-prompt on silent check
        XCTAssertNil(store2.pendingUpdatePromptRelease)
        store2.shutdown()
    }
}
