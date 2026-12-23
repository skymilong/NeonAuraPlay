import Foundation
import Combine
import XCTest
@testable import NeonAuraCore

private final class StubV118PlayerEngine: MediaPlayerEngine {
    let subject = CurrentValueSubject<PlayerUiState, Never>(PlayerUiState())
    var state: PlayerUiState { subject.value }
    var statePublisher: AnyPublisher<PlayerUiState, Never> { subject.eraseToAnyPublisher() }
    var onEnded: (() -> Void)?
    var onNext: (() -> Void)?
    var onPrevious: (() -> Void)?

    func load(_ request: MediaPlaybackRequest) async throws {}
    func play() { var s = subject.value; s.isPlaying = true; subject.send(s) }
    func pause() { var s = subject.value; s.isPlaying = false; subject.send(s) }
    func stop() { subject.send(PlayerUiState()) }
    func seek(toMs: Int64) { var s = subject.value; s.positionMs = toMs; subject.send(s) }
    func setVolume(_ volume: Double) { var s = subject.value; s.volume = volume; subject.send(s) }
    func setDucked(_ ducked: Bool) { var s = subject.value; s.isDucked = ducked; subject.send(s) }
    func setSpeed(_ speed: Double) { var s = subject.value; s.playbackSpeed = speed; subject.send(s) }
    func setVocalChannel(_ mode: VocalChannelMode) { var s = subject.value; s.vocalChannelMode = mode; subject.send(s) }
    func setResizeMode(_ mode: VideoResizeMode) { var s = subject.value; s.resizeMode = mode; subject.send(s) }
    func selectAudioTrack(id: String) {}
    func selectSubtitleTrack(id: String?) {}
    func startPictureInPicture() {}
    func setPausedSnapshotPosition(positionMs: Int64, durationMs: Int64) {
        var s = subject.value
        s.isPlaying = false
        s.positionMs = positionMs
        s.durationMs = durationMs
        subject.send(s)
    }
}

private final class CountingMockTransport: HTTPTransport {
    private let lock = NSLock()
    private var _counts: [String: Int] = [:]
    private let handler: (URLRequest) async throws -> HTTPResult

    init(handler: @escaping (URLRequest) async throws -> HTTPResult) {
        self.handler = handler
    }

    func count(matching substring: String) -> Int {
        lock.lock()
        defer { lock.unlock() }
        return _counts.reduce(0) { $0 + ($1.key.contains(substring) ? $1.value : 0) }
    }

    private func record(_ key: String) {
        lock.lock()
        _counts[key, default: 0] += 1
        lock.unlock()
    }

    func send(_ request: URLRequest) async throws -> HTTPResult {
        record(request.url?.absoluteString ?? "")
        return try await handler(request)
    }
}

final class V118PerformanceAndCacheTests: XCTestCase {

    // MARK: - BoundedLruTtlCache

    func testBoundedLruTtlCacheEvictsLeastRecentlyUsedAfterTouch() {
        let now: Int64 = 1_000
        let cache = BoundedLruTtlCache<CollectionDetailSnapshot>(
            maxEntries: 2,
            staleAfterMs: 30_000,
            timestampExtractor: { $0.cachedAtMs },
            nowProvider: { now }
        )

        cache.put("a", value: CollectionDetailSnapshot(key: "a", tracks: [], totalCount: 1, hasMore: false, cachedAtMs: now))
        cache.put("b", value: CollectionDetailSnapshot(key: "b", tracks: [], totalCount: 2, hasMore: false, cachedAtMs: now))
        // Touch "a" so "b" becomes least-recently-used
        XCTAssertNotNil(cache.get("a"))
        cache.put("c", value: CollectionDetailSnapshot(key: "c", tracks: [], totalCount: 3, hasMore: false, cachedAtMs: now))

        XCTAssertEqual(cache.count, 2)
        XCTAssertNotNil(cache.get("a"))
        XCTAssertNil(cache.get("b"))
        XCTAssertNotNil(cache.get("c"))
    }

    func testBoundedLruTtlCacheStalenessAndRemoveByPrefix() {
        var now: Int64 = 10_000
        let cache = BoundedLruTtlCache<CollectionDetailSnapshot>(
            maxEntries: 4,
            staleAfterMs: 30_000,
            timestampExtractor: { $0.cachedAtMs },
            nowProvider: { now }
        )

        let snapA = CollectionDetailSnapshot(key: "acct1|album:1", tracks: [], totalCount: 1, hasMore: false, cachedAtMs: now)
        let snapB = CollectionDetailSnapshot(key: "acct2|album:2", tracks: [], totalCount: 2, hasMore: false, cachedAtMs: now)
        cache.put(snapA.key, value: snapA)
        cache.put(snapB.key, value: snapB)

        XCTAssertFalse(cache.isStale(snapA))
        now += 30_000
        XCTAssertTrue(cache.isStale(snapA))

        cache.removeByPrefix("acct1|")
        XCTAssertNil(cache.get("acct1|album:1"))
        XCTAssertNotNil(cache.get("acct2|album:2"))
        XCTAssertEqual(cache.count, 1)
    }

    // MARK: - MediaCacheKeys & ImageCacheKeyHelper

    func testMediaCacheKeysNormalization() {
        let s1 = MediaCacheKeys.accountScope(serverUrl: "HTTPS://JF.Example.com///", userId: " user-1 ")
        let s2 = MediaCacheKeys.accountScope(serverUrl: "https://jf.example.com", userId: "user-1")
        XCTAssertEqual(s1, s2)
        XCTAssertEqual(s1, "https://jf.example.com|user-1")

        XCTAssertEqual(
            MediaCacheKeys.libraryKey(accountScope: s1, libraryId: nil),
            MediaCacheKeys.libraryKey(accountScope: s1, libraryId: "   ")
        )
        XCTAssertEqual(
            MediaCacheKeys.libraryKey(accountScope: s1, libraryId: "lib-music"),
            "https://jf.example.com|user-1|lib:lib-music"
        )
        XCTAssertEqual(
            MediaCacheKeys.chartKey(bridgeBaseUrl: "http://10.0.0.2:8080/", chartId: " hot-100 "),
            "http://10.0.0.2:8080|chart:hot-100"
        )
    }

    func testStableImageCacheKeyStripsVolatileAuthParamsAndPreservesCacheBusters() {
        let url1 = "https://jf.example.com/Items/123/Images/Primary?tag=abc123&maxWidth=480&api_key=SECRET_ONE"
        let url2 = "https://jf.example.com/Items/123/Images/Primary?tag=abc123&maxWidth=480&X-Emby-Token=SECRET_TWO"
        let url3 = "https://jf.example.com/Items/123/Images/Primary?tag=abc123&maxWidth=480&token=SECRET_THREE"
        let expected = "https://jf.example.com/Items/123/Images/Primary?tag=abc123&maxWidth=480"

        XCTAssertEqual(ImageCacheKeyHelper.stableImageCacheKey(url1), expected)
        XCTAssertEqual(ImageCacheKeyHelper.stableImageCacheKey(url2), expected)
        XCTAssertEqual(ImageCacheKeyHelper.stableImageCacheKey(url3), expected)

        let authOnly = "https://jf.example.com/Items/123/Images/Primary?api_key=ONLY_SECRET"
        XCTAssertEqual(
            ImageCacheKeyHelper.stableImageCacheKey(authOnly),
            "https://jf.example.com/Items/123/Images/Primary"
        )
    }

    // MARK: - PlaybackStateObserver Isolation

    @MainActor
    func testPlaybackProgressTicksIsolateFromRootStoreObjectWillChange() throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("v118-pb-\(UUID().uuidString)")
        defer { try? FileManager.default.removeItem(at: dir) }

        let engine = StubV118PlayerEngine()
        let store = try NeonAuraStore(rootDirectory: dir, playerEngine: engine)

        var storeChanges = 0
        var playbackChanges = 0
        var cancellables: Set<AnyCancellable> = []

        store.objectWillChange.sink { storeChanges += 1 }.store(in: &cancellables)
        store.playbackObserver.objectWillChange.sink { playbackChanges += 1 }.store(in: &cancellables)

        var tick = PlayerUiState()
        tick.isPlaying = true
        tick.durationMs = 200_000
        tick.positionMs = 1_000
        engine.subject.send(tick)

        tick.positionMs = 1_250
        engine.subject.send(tick)

        // Duplicate identical tick should not even fire playbackObserver
        engine.subject.send(tick)

        XCTAssertEqual(storeChanges, 0, "High-frequency playback ticks must not invalidate root NeonAuraStore observers")
        XCTAssertEqual(playbackChanges, 2, "PlaybackStateObserver should emit only on distinct player state updates")
        XCTAssertEqual(store.playerState.positionMs, 1_250)
        XCTAssertTrue(store.playerState.isPlaying)
    }

    // MARK: - Detail Isolation, Cache Hit & Multi-Library Switching

    @MainActor
    func testCollectionDetailIsolationAndCacheHit() async throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("v118-col-\(UUID().uuidString)")
        defer { try? FileManager.default.removeItem(at: dir) }

        let transport = CountingMockTransport { req in
            let url = req.url?.absoluteString ?? ""
            if url.contains("ArtistIds=art-1") && url.contains("IncludeItemTypes=MusicAlbum") {
                let json = #"{"Items":[{"Id":"alb-1","Name":"Album One","AlbumArtist":"Singer A","ChildCount":2}],"TotalRecordCount":1}"#
                return HTTPResult(data: Data(json.utf8), status: 200)
            }
            if url.contains("ArtistIds=art-1") {
                let json = #"{"Items":[{"Id":"t-art-1","Name":"Artist Track 1","Artists":["Singer A"],"Album":"Album One","RunTimeTicks":1800000000}],"TotalRecordCount":1}"#
                return HTTPResult(data: Data(json.utf8), status: 200)
            }
            if url.contains("ParentId=alb-1") {
                let json = #"{"Items":[{"Id":"t-alb-1","Name":"Album Track 1","Artists":["Singer A"],"Album":"Album One","RunTimeTicks":2000000000}],"TotalRecordCount":1}"#
                return HTTPResult(data: Data(json.utf8), status: 200)
            }
            return HTTPResult(data: Data(#"{"Items":[],"TotalRecordCount":0}"#.utf8), status: 200)
        }

        let engine = StubV118PlayerEngine()
        let store = try NeonAuraStore(rootDirectory: dir, playerEngine: engine, transport: transport)
        var settings = AppSettings()
        settings.jellyfinConfig = JellyfinConfig(serverUrl: "https://jf.example.com", apiKey: "k1", userId: "u1")
        try await store.updateSettings(settings)

        // Seed top-level library tracks to verify drill-down never overwrites them
        store.music.tracks = [JellyfinTrack(id: "top-1", title: "Top Library Track", streamUrl: "https://jf.example.com/top")]

        let artist = JellyfinArtist(id: "art-1", name: "Singer A")
        store.openArtist(artist)
        try await Task.sleep(nanoseconds: 120_000_000)

        XCTAssertEqual(store.music.collectionTracks.map(\.id), ["t-art-1"])
        XCTAssertEqual(store.music.selectedArtistAlbums.map(\.id), ["alb-1"])
        XCTAssertEqual(store.music.tracks.map(\.id), ["top-1"], "Top-level tracks must remain isolated from drill-down collectionTracks")
        XCTAssertFalse(store.music.isLoadingCollection)

        // Switch immediately to album: old artist tracks must clear synchronously before network returns
        let album = JellyfinAlbum(id: "alb-1", name: "Album One", artist: "Singer A", songCount: 2)
        store.openAlbum(album)
        XCTAssertTrue(store.music.collectionTracks.isEmpty, "Switching to an uncached album must clear previous artist tracks immediately to prevent flicker")
        XCTAssertTrue(store.music.isLoadingCollection)

        try await Task.sleep(nanoseconds: 120_000_000)
        XCTAssertEqual(store.music.collectionTracks.map(\.id), ["t-alb-1"])
        XCTAssertFalse(store.music.isLoadingCollection)

        // Re-opening artist hits fresh cache with ZERO additional network calls
        let artistCallsBefore = transport.count(matching: "ArtistIds=art-1")
        store.openArtist(artist)
        XCTAssertEqual(store.music.collectionTracks.map(\.id), ["t-art-1"])
        XCTAssertFalse(store.music.isLoadingCollection)
        try await Task.sleep(nanoseconds: 60_000_000)
        XCTAssertEqual(transport.count(matching: "ArtistIds=art-1"), artistCallsBefore)
    }

    @MainActor
    func testChartDetailCacheHitAndForceRefreshEviction() async throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("v118-chart-\(UUID().uuidString)")
        defer { try? FileManager.default.removeItem(at: dir) }

        let transport = CountingMockTransport { req in
            let json = #"{"id":"hot-1","name":"热歌榜","source":"netease","tracks":[{"rank":1,"title":"晴天","artist":"周杰伦"}]}"#
            return HTTPResult(data: Data(json.utf8), status: 200)
        }
        let store = try NeonAuraStore(rootDirectory: dir, playerEngine: StubV118PlayerEngine(), transport: transport)
        var settings = AppSettings()
        settings.chartBridgeConfig = ChartBridgeConfig(baseUrl: "http://127.0.0.1:8787", token: "tok")
        try await store.updateSettings(settings)

        let summary = MusicChartSummary(id: "hot-1", name: "热歌榜", source: "netease", trackCount: 1, matchedCount: 0)
        store.openMusicChart(summary)
        try await Task.sleep(nanoseconds: 120_000_000)
        XCTAssertEqual(store.chartHub.selectedChart?.tracks.count, 1)
        XCTAssertEqual(transport.count(matching: "hot-1"), 1)

        // Close & reopen -> instant cache hit, zero extra network calls
        store.closeMusicChart()
        store.openMusicChart(summary)
        XCTAssertEqual(store.chartHub.selectedChart?.tracks.count, 1)
        XCTAssertFalse(store.chartHub.isLoadingDetail)
        try await Task.sleep(nanoseconds: 60_000_000)
        XCTAssertEqual(transport.count(matching: "hot-1"), 1)

        // Manual refresh evicts cache and fetches fresh
        store.refreshSelectedChart()
        try await Task.sleep(nanoseconds: 120_000_000)
        XCTAssertEqual(transport.count(matching: "hot-1"), 2)
    }

    @MainActor
    func testMultiLibrarySeamlessSwitchSnapshotsAndRestoresFromCacheWithoutCrossBleed() async throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("v118-lib-\(UUID().uuidString)")
        defer { try? FileManager.default.removeItem(at: dir) }

        let transport = CountingMockTransport { req in
            let url = req.url?.absoluteString ?? ""
            if url.contains("/Views") {
                let json = #"{"Items":[{"Id":"lib-music","Name":"音乐库","CollectionType":"music"},{"Id":"lib-book","Name":"有声书","CollectionType":"books"}]}"#
                return HTTPResult(data: Data(json.utf8), status: 200)
            }
            if url.contains("ParentId=lib-book") && url.contains("IncludeItemTypes=MusicAlbum") {
                let json = #"{"Items":[{"Id":"book-1","Name":"三体","AlbumArtist":"刘慈欣","ChildCount":120}],"TotalRecordCount":1}"#
                return HTTPResult(data: Data(json.utf8), status: 200)
            }
            if url.contains("ParentId=lib-music") && url.contains("IncludeItemTypes=MusicAlbum") {
                let json = #"{"Items":[{"Id":"mus-1","Name":"范特西","AlbumArtist":"周杰伦","ChildCount":10}],"TotalRecordCount":1}"#
                return HTTPResult(data: Data(json.utf8), status: 200)
            }
            return HTTPResult(data: Data(#"{"Items":[],"TotalRecordCount":0}"#.utf8), status: 200)
        }

        let store = try NeonAuraStore(rootDirectory: dir, playerEngine: StubV118PlayerEngine(), transport: transport)
        var settings = AppSettings()
        settings.jellyfinConfig = JellyfinConfig(serverUrl: "https://jf.example.com", apiKey: "k1", userId: "u1")
        try await store.updateSettings(settings)

        store.music.libraries = [
            JellyfinLibraryView(id: "lib-music", name: "音乐库", collectionType: "music"),
            JellyfinLibraryView(id: "lib-book", name: "有声书", collectionType: "books")
        ]
        store.music.selectedLibraryId = "lib-music"
        store.music.albums = [JellyfinAlbum(id: "mus-1", name: "范特西", artist: "周杰伦", songCount: 10)]
        store.music.lastSyncAtMs = Date.nowMilliseconds

        // Switch from music -> uncached audiobook: outgoing music albums must clear synchronously (no cross-bleed!)
        store.selectMusicLibrary(id: "lib-book")
        XCTAssertTrue(store.music.albums.isEmpty, "Uncached target library must clear outgoing albums immediately")
        XCTAssertTrue(store.music.isLoading)

        try await Task.sleep(nanoseconds: 150_000_000)
        XCTAssertEqual(store.music.albums.map(\.id), ["book-1"])
        XCTAssertFalse(store.music.isLoading)

        // Switch back to music -> instant cache restore with zero extra network calls
        let musicAlbumCallsBefore = transport.count(matching: "ParentId=lib-music")
        store.selectMusicLibrary(id: "lib-music")
        XCTAssertEqual(store.music.albums.map(\.id), ["mus-1"])
        XCTAssertFalse(store.music.isLoading)
        try await Task.sleep(nanoseconds: 80_000_000)
        XCTAssertEqual(transport.count(matching: "ParentId=lib-music"), musicAlbumCallsBefore)
    }

    // MARK: - Version Catalog & Codable Compatibility

    func testAppVersionCatalogReflectsV1018() {
        let history = AppVersionCatalog.buildHistory(currentVersionName: AppSettings.defaultAppVersion)
        let versions = history.map(\.versionName)
        guard let idx18 = versions.firstIndex(of: "v1.0.18"),
              let idx17 = versions.firstIndex(of: "v1.0.17") else {
            XCTFail("Expected v1.0.18 and v1.0.17 entries in AppVersionCatalog")
            return
        }
        XCTAssertLessThan(idx18, idx17)
    }

    func testMusicUiStateLegacyJsonBackwardsCompatibility() throws {
        let legacyJson = #"{"searchQuery":"hello","tracksTotalCount":3,"hasMoreTracks":true}"#
        let decoded = try JSONDecoder().decode(MusicUiState.self, from: Data(legacyJson.utf8))
        XCTAssertEqual(decoded.searchQuery, "hello")
        XCTAssertEqual(decoded.tracksTotalCount, 3)
        XCTAssertTrue(decoded.hasMoreTracks)
        XCTAssertNil(decoded.activeCollectionKey)
        XCTAssertTrue(decoded.collectionTracks.isEmpty)
        XCTAssertFalse(decoded.isLoadingCollection)
    }
}
