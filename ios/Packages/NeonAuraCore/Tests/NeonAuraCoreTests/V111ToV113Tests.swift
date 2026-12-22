import XCTest
@testable import NeonAuraCore

private final class StubHTTPTransport: HTTPTransport, @unchecked Sendable {
    var handler: @Sendable (URLRequest) async throws -> HTTPResult

    init(handler: @escaping @Sendable (URLRequest) async throws -> HTTPResult) {
        self.handler = handler
    }

    func send(_ request: URLRequest) async throws -> HTTPResult {
        try await handler(request)
    }
}

final class V111ToV113Tests: XCTestCase {

    // MARK: - v1.0.11 External Search & Non-JSON Fallback

    func testNormalizeBaseUrlStripsSearchSuffixes() throws {
        XCTAssertEqual(try ChartBridgeClient.normalizeBaseUrl("https://bridge.example.com/api/v1/search/"), "https://bridge.example.com")
        XCTAssertEqual(try ChartBridgeClient.normalizeBaseUrl("https://bridge.example.com/api/v1/charts/search"), "https://bridge.example.com")
        XCTAssertEqual(try ChartBridgeClient.normalizeBaseUrl("https://bridge.example.com/search"), "https://bridge.example.com")
    }

    func testExternalSearchParsesSourceAndFallback() async throws {
        let transport = StubHTTPTransport { req in
            let path = req.url?.path ?? ""
            if path == "/api/v1/search" {
                return HTTPResult(data: Data(), status: 404, headers: [:])
            }
            let json = """
            {
              "results": [
                {
                  "title": "晴天",
                  "artist": "周杰伦",
                  "album": "叶惠美",
                  "duration_ms": 269000,
                  "source": "netease",
                  "stream_url": "/preview/123",
                  "source_ref": "ncm:123"
                }
              ]
            }
            """
            return HTTPResult(data: Data(json.utf8), status: 200, headers: ["Content-Type": "application/json"])
        }
        let client = ChartBridgeClient(transport: transport)
        let cfg = ChartBridgeConfig(baseUrl: "https://bridge.example.com", token: "tok")
        let tracks = try await client.searchExternalTracks(config: cfg, query: "晴天", limit: 15)
        XCTAssertEqual(tracks.count, 1)
        XCTAssertEqual(tracks[0].title, "晴天")
        XCTAssertEqual(tracks[0].source, "网易云音乐")
        XCTAssertEqual(tracks[0].streamUrl, "https://bridge.example.com/preview/123")
        XCTAssertEqual(tracks[0].sourceRef, "ncm:123")
    }

    func testExternalSearchThrowsUnavailableOnSpaHtml200() async throws {
        let transport = StubHTTPTransport { _ in
            HTTPResult(data: Data("<!doctype html><html><body>SPA</body></html>".utf8), status: 200, headers: ["Content-Type": "text/html"])
        }
        let client = ChartBridgeClient(transport: transport)
        let cfg = ChartBridgeConfig(baseUrl: "https://bridge.example.com")
        do {
            _ = try await client.searchExternalTracks(config: cfg, query: "test")
            XCTFail("Expected ExternalSearchEndpointUnavailableError")
        } catch is ExternalSearchEndpointUnavailableError {
            // Expected
        }
    }

    // MARK: - v1.0.11 Jellyfin Favorites Reliability

    func testFavoriteWriteEndpointsPrioritizeStandardUserFavoritePath() {
        let endpoints = JellyfinApiClient.buildFavoriteWriteEndpoints(userId: "u1", itemId: "item9", favorite: true)
        XCTAssertEqual(endpoints.first?.path, "/Users/u1/FavoriteItems/item9")
        XCTAssertEqual(endpoints.first?.method, "POST")
        XCTAssertEqual(endpoints.last?.path, "/UserItems/item9/UserData")
        XCTAssertTrue(endpoints.last?.useJsonUserDataBody == true)
    }

    func testFavoriteFetchRequestsIncludePureAudioFallback() {
        let requests = JellyfinApiClient.buildFavoriteFetchRequests(userId: "u1", parentId: nil, limit: 100)
        XCTAssertTrue(requests.contains(where: { $0.path == "/Users/u1/Items" && $0.query["IncludeItemTypes"] == "Audio" && $0.query["Filters"] == "IsFavorite" }))
    }

    func testParseFavoriteFlagFromJsonCaseInsensitiveAndNested() {
        XCTAssertEqual(JellyfinApiClient.parseFavoriteFlagFromJson(Data(#"{"isFavorite": true}"#.utf8)), true)
        XCTAssertEqual(JellyfinApiClient.parseFavoriteFlagFromJson(Data(#"{"IsFavorite": false}"#.utf8)), false)
        XCTAssertEqual(JellyfinApiClient.parseFavoriteFlagFromJson(Data(#"{"UserData": {"isFavorite": true}}"#.utf8)), true)
        XCTAssertNil(JellyfinApiClient.parseFavoriteFlagFromJson(Data(#"{"Name": "Song"}"#.utf8)))
    }

    func testSetItemFavoriteThrowsWhenAllEndpointsFail() async {
        let transport = StubHTTPTransport { _ in
            HTTPResult(data: Data("Server Error".utf8), status: 500, headers: [:])
        }
        let client = JellyfinApiClient(transport: transport)
        let cfg = JellyfinConfig(serverUrl: "https://jf.example.com", apiKey: "key", userId: "u1")
        do {
            _ = try await client.setItemFavorite(cfg, itemId: "t1", favorite: true)
            XCTFail("Expected error when all favorite endpoints fail")
        } catch {
            XCTAssertFalse(error.localizedDescription.isEmpty)
        }
    }

    // MARK: - v1.0.12 Import Review, Conflict Resolution, Cancel, Retry & Anti-Duplicate

    func testParseImportPollJsonSupportsReviewAndSuggestionAndCanceled() throws {
        let reviewJson = """
        {
          "task_id": "t-42",
          "status": "needs_review",
          "review_type": "duplicate_conflict",
          "existing_library_path": "/music/Jay/Qingtian.flac",
          "meta": { "title": "晴天", "artist": "周杰伦", "album": "叶惠美" },
          "suggestion": { "title": "晴天 (Live)", "artist": "周杰伦", "album": "地表最强", "confidence": 0.92, "reason": "匹配度高" }
        }
        """
        let poll = try ChartBridgeClient.parseImportPollJson(Data(reviewJson.utf8))
        XCTAssertEqual(poll.taskId, "t-42")
        XCTAssertEqual(poll.status, .NEEDS_REVIEW)
        XCTAssertEqual(poll.reviewType, .DUPLICATE_CONFLICT)
        XCTAssertEqual(poll.existingLibraryPath, "/music/Jay/Qingtian.flac")
        XCTAssertEqual(poll.meta?.title, "晴天")
        XCTAssertEqual(poll.suggestion?.title, "晴天 (Live)")
        XCTAssertEqual(poll.suggestion?.confidence ?? 0, 0.92, accuracy: 0.001)

        let canceledJson = #"{"task_id":"t-43","status":"cancelled","message":"用户取消"}"#
        let canceled = try ChartBridgeClient.parseImportPollJson(Data(canceledJson.utf8))
        XCTAssertEqual(canceled.status, .CANCELED)
        XCTAssertTrue(canceled.status.isRetryable)
    }

    func testApproveResolveCancelRetryEndpoints() async throws {
        let transport = StubHTTPTransport { req in
            let path = req.url?.path ?? ""
            if path.hasSuffix("/approve") {
                return HTTPResult(data: Data(#"{"task_id":"t1","status":"scanning","progress":85}"#.utf8), status: 200, headers: [:])
            }
            if path.hasSuffix("/resolve") {
                return HTTPResult(data: Data(#"{"task_id":"t1","status":"done","jellyfin_item_id":"jf99"}"#.utf8), status: 200, headers: [:])
            }
            if path.hasSuffix("/cancel") {
                return HTTPResult(data: Data(#"{"task_id":"t1","status":"canceled"}"#.utf8), status: 200, headers: [:])
            }
            if path.hasSuffix("/retry") {
                return HTTPResult(data: Data(#"{"task_id":"t1","status":"pending"}"#.utf8), status: 200, headers: [:])
            }
            return HTTPResult(data: Data(), status: 404, headers: [:])
        }
        let client = ChartBridgeClient(transport: transport)
        let cfg = ChartBridgeConfig(baseUrl: "https://bridge.example.com", token: "tok")

        let approved = try await client.approveImportTask(config: cfg, taskId: "t1", title: "晴天", artist: "周杰伦", album: "叶惠美")
        XCTAssertEqual(approved.status, .SCANNING)

        let resolved = try await client.resolveImportConflict(config: cfg, taskId: "t1", action: "replace")
        XCTAssertEqual(resolved.status, .DONE)
        XCTAssertEqual(resolved.jellyfinItemId, "jf99")

        let canceled = try await client.cancelImportTask(config: cfg, taskId: "t1")
        XCTAssertEqual(canceled.status, .CANCELED)

        let retried = try await client.retryImportTaskById(config: cfg, taskId: "t1")
        XCTAssertEqual(retried.status, .PENDING)
    }

    func testFindBlockingExistingImportTaskGuard() {
        let tasks = [
            ChartImportTaskItem(taskId: "t1", trackKey: "k1", title: "稻香", artist: "周杰伦", status: .DOWNLOADING),
            ChartImportTaskItem(taskId: "t2", trackKey: "k2", title: "夜曲", artist: "周杰伦", status: .FAILED),
            ChartImportTaskItem(taskId: "t3", trackKey: "k3", title: "七里香", artist: "周杰伦", status: .NEEDS_REVIEW),
            ChartImportTaskItem(taskId: "t4", trackKey: "k4", title: "花海", artist: "周杰伦", status: .CANCELED)
        ]
        XCTAssertEqual(ChartTrackMatchHelper.findBlockingExistingImportTask(title: "稻香", artist: "周杰伦", tasks: tasks)?.taskId, "t1")
        XCTAssertNil(ChartTrackMatchHelper.findBlockingExistingImportTask(title: "夜曲", artist: "周杰伦", tasks: tasks))
        XCTAssertEqual(ChartTrackMatchHelper.findBlockingExistingImportTask(title: "七里香", artist: "周杰伦", tasks: tasks)?.taskId, "t3")
        XCTAssertNil(ChartTrackMatchHelper.findBlockingExistingImportTask(title: "花海", artist: "周杰伦", tasks: tasks))
        XCTAssertNil(ChartTrackMatchHelper.findBlockingExistingImportTask(title: "稻香", artist: "周杰伦", tasks: tasks, ignoreTaskId: "t1"))
    }

    // MARK: - v1.0.13 Offline Metadata & Audio Stream Cache

    func testOfflineMusicCatalogStoreSnapshotAndLyrics() throws {
        let tmp = FileManager.default.temporaryDirectory.appendingPathComponent("offline-cat-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: tmp) }
        let store = OfflineMusicCatalogStore(rootDirectory: tmp)
        let key = OfflineMusicCatalogStore.buildServerKey(serverUrl: "https://jf.local/", userIdOrName: "Sky")
        let track = JellyfinTrack(id: "tr-1", title: "晴天", artist: "周杰伦", streamUrl: "https://jf.local/audio/tr-1")

        store.saveSnapshot(OfflineMusicCatalogSnapshot(serverKey: key, dailyPicks: [track]))
        store.recordPlayedTrack(serverKey: key, track: track)
        store.saveLyrics(trackId: "tr-1", cues: [SubtitleCue(startMs: 1000, endMs: 4000, text: "故事的小黄花")])

        let loaded = store.loadSnapshot(expectedServerKey: key)
        XCTAssertEqual(loaded?.dailyPicks.count, 1)
        XCTAssertEqual(loaded?.playedTracksMeta.first?.id, "tr-1")
        XCTAssertNil(store.loadSnapshot(expectedServerKey: "https://other.local|sky"))

        let cues = store.loadLyrics(trackId: "tr-1")
        XCTAssertEqual(cues.count, 1)
        XCTAssertEqual(cues[0].text, "故事的小黄花")
        XCTAssertGreaterThan(store.computeStorageBytes(), 0)

        let cleared = store.clearAll()
        XCTAssertGreaterThan(cleared, 0)
        XCTAssertNil(store.loadSnapshot(expectedServerKey: key))
        XCTAssertTrue(store.loadLyrics(trackId: "tr-1").isEmpty)
    }

    func testAudioStreamCacheManagerStoreLruEvictAndClear() throws {
        let tmp = FileManager.default.temporaryDirectory.appendingPathComponent("audio-cache-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: tmp) }
        let mgr = AudioStreamCacheManager(rootDirectory: tmp, maxMb: 256)

        let payloadA = Data(repeating: 0xAA, count: 4096)
        let payloadB = Data(repeating: 0xBB, count: 4096)
        mgr.storeCachedData(trackId: "track-A", data: payloadA)
        Thread.sleep(forTimeInterval: 0.02)
        mgr.storeCachedData(trackId: "track-B", data: payloadB)

        XCTAssertTrue(mgr.isFullyCached(trackId: "track-A"))
        XCTAssertTrue(mgr.isFullyCached(trackId: "track-B"))
        XCTAssertNotNil(mgr.localFileURL(forTrackId: "track-A"))

        let stats = mgr.inspectStats()
        XCTAssertEqual(stats.fullyCachedTrackIds.count, 2)
        XCTAssertEqual(stats.usedBytes, 8192)

        // Evict down to 5000 bytes -> oldest (track-B since track-A was touched via localFileURL) evicted
        let freed = mgr.updateMaxBytes(5000)
        XCTAssertEqual(freed, 4096)
        XCTAssertTrue(mgr.isFullyCached(trackId: "track-A"))
        XCTAssertFalse(mgr.isFullyCached(trackId: "track-B"))

        _ = mgr.clearAll()
        XCTAssertEqual(mgr.inspectStats().fullyCachedTrackIds.count, 0)
    }

    // MARK: - v1.0.13 Audiobook Subscriptions & Updates

    func testSubscriptionsEndpointsAndJsonParsers() async throws {
        let transport = StubHTTPTransport { req in
            let method = req.httpMethod ?? "GET"
            let path = req.url?.path ?? ""
            if method == "POST" && path == "/api/v1/subscriptions/alb-1" {
                return HTTPResult(data: Data(#"{"ok":true}"#.utf8), status: 200, headers: [:])
            }
            if method == "DELETE" && path == "/api/v1/subscriptions/alb-1" {
                return HTTPResult(data: Data(#"{"ok":true}"#.utf8), status: 200, headers: [:])
            }
            if method == "GET" && path == "/api/v1/subscriptions" {
                return HTTPResult(data: Data(#"{"subscriptions":[{"album_id":"alb-1"},{"album_id":"alb-2"}]}"#.utf8), status: 200, headers: [:])
            }
            if method == "GET" && path == "/api/v1/subscriptions/updates" {
                let json = """
                {
                  "user": "sky",
                  "subscribed_count": 2,
                  "unread_count": 1,
                  "updates": [
                    {
                      "item_id": "ep-101",
                      "album_id": "alb-1",
                      "album_name": "三体广播剧",
                      "title": "第 101 集",
                      "artist": "729声工场",
                      "duration_sec": 1820,
                      "has_lyrics": false,
                      "primary_image_tag": "tag1",
                      "date_created": "2026-12-22T03:00:00Z",
                      "is_unread": true
                    }
                  ]
                }
                """
                return HTTPResult(data: Data(json.utf8), status: 200, headers: [:])
            }
            if method == "POST" && path == "/api/v1/subscriptions/ack" {
                return HTTPResult(data: Data(#"{"ok":true}"#.utf8), status: 200, headers: [:])
            }
            return HTTPResult(data: Data(), status: 404, headers: [:])
        }
        let client = ChartBridgeClient(transport: transport)
        let cfg = ChartBridgeConfig(baseUrl: "https://bridge.example.com", token: "tok")

        try await client.subscribeAlbum(config: cfg, albumId: "alb-1", user: "sky")
        let ids = try await client.fetchSubscribedAlbumIds(config: cfg, user: "sky")
        XCTAssertEqual(ids, Set(["alb-1", "alb-2"]))

        let updates = try await client.fetchSubscriptionUpdates(config: cfg, user: "sky")
        XCTAssertEqual(updates.subscribedCount, 2)
        XCTAssertEqual(updates.unreadCount, 1)
        XCTAssertEqual(updates.updates.first?.itemId, "ep-101")
        XCTAssertEqual(updates.updates.first?.albumName, "三体广播剧")
        XCTAssertTrue(updates.updates.first?.isUnread == true)

        try await client.ackSubscriptionUpdates(config: cfg, user: "sky", itemIds: ["ep-101"], all: false)
        try await client.unsubscribeAlbum(config: cfg, albumId: "alb-1", user: "sky")
    }

    func testAppVersionCatalogAndSettingsDefaults() throws {
        XCTAssertEqual(AppSettings.defaultAppVersion, "1.0.13")
        let legacyJson = #"{"defaultUsername":"Guest"}"#
        let decoded = try JSONDecoder().decode(AppSettings.self, from: Data(legacyJson.utf8))
        XCTAssertEqual(decoded.audioCacheMaxMb, 2048)

        let history = AppVersionCatalog.buildHistory(currentVersionName: "1.0.13")
        XCTAssertEqual(history.first?.versionName, "v1.0.13")
        XCTAssertTrue(history.contains(where: { $0.versionName == "v1.0.12" }))
        XCTAssertTrue(history.contains(where: { $0.versionName == "v1.0.11" }))
    }
}
