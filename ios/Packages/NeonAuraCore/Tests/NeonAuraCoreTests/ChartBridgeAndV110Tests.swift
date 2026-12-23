import XCTest
@testable import NeonAuraCore

final class ChartBridgeAndV110Tests: XCTestCase {

    func testChartBridgeUrlNormalizationAndHelpers() throws {
        XCTAssertEqual(try ChartBridgeClient.normalizeBaseUrl("http://192.168.1.10:5290/api/v1/charts/"), "http://192.168.1.10:5290")
        XCTAssertEqual(try ChartBridgeClient.normalizeBaseUrl("192.168.1.10:5290/api/v1"), "http://192.168.1.10:5290")
        XCTAssertEqual(try ChartBridgeClient.normalizeBaseUrl("https://bridge.example.com/api/v1/requests"), "https://bridge.example.com")
        XCTAssertEqual(ChartBridgeClient.buildBearerAuthHeader("secret"), "Bearer secret")
        XCTAssertEqual(ChartBridgeClient.buildBearerAuthHeader("Bearer abc"), "Bearer abc")
        XCTAssertEqual(ChartBridgeClient.buildBearerAuthHeader("  "), "")
        XCTAssertEqual(ChartBridgeClient.resolveSourceDisplayName(sourceName: "网易云热歌榜", source: "netease"), "网易云热歌榜")
        XCTAssertEqual(ChartBridgeClient.resolveSourceDisplayName(sourceName: nil, source: "qq"), "QQ音乐")
        XCTAssertEqual(
            ChartBridgeClient.resolveUrl(baseUrl: "https://bridge.example.com/sub", rawUrl: "/api/v1/stream?id=1"),
            "https://bridge.example.com/api/v1/stream?id=1"
        )
    }

    func testChartBridgeJsonParsersAndStatusMapping() throws {
        let chartsJson = """
        {
          "charts": [
            {
              "id": "netease_hot",
              "name": "云音乐热歌榜",
              "source": "netease",
              "sourceName": "网易云音乐",
              "coverUrl": "/covers/hot.jpg",
              "updatedAt": "2026-12-21T03:45:00Z",
              "trackCount": 100,
              "matchedCount": 28,
              "previewTracks": [
                {"rank": 1, "title": "晴天", "artist": "周杰伦"}
              ]
            }
          ]
        }
        """.data(using: .utf8)!
        let charts = try ChartBridgeClient.parseChartsJson(chartsJson, baseUrl: "http://10.0.0.2:5290")
        XCTAssertEqual(charts.count, 1)
        XCTAssertEqual(charts[0].source, "网易云音乐")
        XCTAssertEqual(charts[0].coverUrl, "http://10.0.0.2:5290/covers/hot.jpg")
        XCTAssertEqual(charts[0].matchRatioText, "已收录 28 / 100 首")
        XCTAssertEqual(charts[0].previewTracks.first?.title, "晴天")

        let detailJson = """
        {
          "data": {
            "id": "netease_hot",
            "name": "云音乐热歌榜",
            "source": "netease",
            "tracks": [
              {"rank": 1, "title": "晴天", "artist": "周杰伦", "jellyfinItemId": "jf-1", "duration": 269},
              {"rank": 2, "title": "稻香", "artist": "周杰伦", "streamUrl": "/stream/2", "importStatus": "tagging"}
            ]
          }
        }
        """.data(using: .utf8)!
        let detail = try ChartBridgeClient.parseChartDetailJson(detailJson, baseUrl: "http://10.0.0.2:5290")
        XCTAssertEqual(detail.tracks.count, 2)
        XCTAssertEqual(detail.tracks[0].durationMs, 269_000)
        XCTAssertTrue(detail.tracks[0].isMatchedInLibrary)
        XCTAssertEqual(detail.tracks[1].streamUrl, "http://10.0.0.2:5290/stream/2")
        XCTAssertEqual(detail.tracks[1].importStatus, .TAGGING)
        XCTAssertTrue(detail.tracks[1].importStatus.isInFlight)

        let respJson = """
        {"taskId": "task-9", "status": "already_in_library", "jellyfinItemId": "jf-9", "message": "已存在"}
        """.data(using: .utf8)!
        let taskResp = try ChartBridgeClient.parseImportResponseJson(respJson)
        XCTAssertTrue(taskResp.alreadyInLibrary)
        XCTAssertEqual(taskResp.status, .DONE)
        XCTAssertEqual(taskResp.jellyfinItemId, "jf-9")

        let pollJson = """
        {"taskId": "task-9", "status": "downloading", "progress": 0.65, "message": "下载 FLAC"}
        """.data(using: .utf8)!
        let poll = try ChartBridgeClient.parseImportPollJson(pollJson)
        XCTAssertEqual(poll.status, .DOWNLOADING)
        XCTAssertEqual(poll.progress, 65)
    }

    func testChartTrackMatchHelperAndQueueOperations() {
        let candidates = [
            JellyfinTrack(id: "preview1", title: "晴天", artist: "周杰伦", itemType: "ChartPreview"),
            JellyfinTrack(id: "jf-live", title: "晴天 (Live版)", artist: "周杰伦", itemType: "Audio"),
            JellyfinTrack(id: "jf-studio", title: "晴天", artist: "周杰伦", itemType: "Audio"),
            JellyfinTrack(id: "jf-other", title: "晴天", artist: "别人", itemType: "Audio")
        ]
        let matched = ChartTrackMatchHelper.findBestJellyfinMatch(targetTitle: "晴天", targetArtist: "周杰伦", candidates: candidates)
        XCTAssertEqual(matched?.id, "jf-studio")
        let matchedLive = ChartTrackMatchHelper.findBestJellyfinMatch(targetTitle: "晴天 (Live)", targetArtist: "周杰伦", candidates: candidates)
        XCTAssertEqual(matchedLive?.id, "jf-live")

        let t1 = JellyfinTrack(id: "1", title: "A", artist: "X")
        let t2 = JellyfinTrack(id: "2", title: "B", artist: "X")
        let t3 = JellyfinTrack(id: "3", title: "C", artist: "X")
        let t4 = JellyfinTrack(id: "4", title: "D", artist: "X")

        // Single search click preserves queue and inserts after current index
        let inserted = MusicQueueOperations.insertAndPlay(queue: [t1, t2, t3], currentIndex: 0, track: t4)
        XCTAssertEqual(inserted.queue.map(\.id), ["1", "4", "2", "3"])
        XCTAssertEqual(inserted.currentIndex, 1)

        // Clicking an already-queued song jumps without duplicating
        let jumped = MusicQueueOperations.insertAndPlay(queue: inserted.queue, currentIndex: 1, track: t3)
        XCTAssertEqual(jumped.queue.map(\.id), ["1", "4", "2", "3"])
        XCTAssertEqual(jumped.currentIndex, 3)

        // Play Next moves existing track immediately after current track
        let nextUp = MusicQueueOperations.insertNextUp(queue: [t1, t2, t3], currentIndex: 0, track: t3)
        XCTAssertEqual(nextUp.queue.map(\.id), ["1", "3", "2"])
        XCTAssertEqual(nextUp.currentIndex, 0)

        // Preview-to-lossless hot-swap in queue
        let preview = JellyfinTrack(id: "chart_preview:1_晴天_周杰伦", title: "晴天", artist: "周杰伦", streamUrl: "http://bridge/s", itemType: "ChartPreview")
        let lossless = JellyfinTrack(id: "jf-100", title: "晴天", artist: "周杰伦", streamUrl: "http://jf/Audio/jf-100/stream", itemType: "Audio")
        let swap = MusicQueueOperations.replaceMatchingPreviewInQueue(
            queue: [t1, preview, t2],
            currentIndex: 1,
            targetSongKey: MediaFileParser.normalizeSongKey(title: "晴天", artist: "周杰伦"),
            losslessTrack: lossless
        )
        XCTAssertTrue(swap.replacedAny)
        XCTAssertTrue(swap.replacedCurrent)
        XCTAssertEqual(swap.queue[1].id, "jf-100")
        XCTAssertFalse(swap.queue[1].isChartPreview)
    }

    func testEncryptedBackupRoundTripPreservesChartBridgeConfig() throws {
        var settings = AppSettings()
        settings.chartBridgeConfig = ChartBridgeConfig(
            baseUrl: "http://192.168.1.9:5290/",
            token: "my-token",
            serviceName: "家用榜单桥"
        )
        let bundle = ConfigBackupBundle(settings: settings, servers: [])
        XCTAssertTrue(bundle.buildSummary().contains("榜单(家用榜单桥)"))
        let encrypted = try EncryptedConfigBackup.encrypt(bundle, password: "pass1234")
        let decrypted = try EncryptedConfigBackup.decrypt(encrypted, password: "pass1234")
        XCTAssertEqual(decrypted.settings.chartBridgeConfig.baseUrl, "http://192.168.1.9:5290")
        XCTAssertEqual(decrypted.settings.chartBridgeConfig.token, "my-token")
        XCTAssertEqual(decrypted.settings.chartBridgeConfig.serviceName, "家用榜单桥")
    }

    @MainActor
    func testChartPreviewGuardsAndLosslessUpgradeInStore() async throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("neonaura-v110-\(UUID().uuidString)")
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: dir) }

        let mock = V110MockTransport { req in
            let path = req.url?.path ?? ""
            if path == "/api/v1/charts" {
                let body = """
                {"charts":[{"id":"c1","name":"热歌榜","source":"netease","trackCount":2,"matchedCount":0}]}
                """
                return HTTPResult(data: Data(body.utf8), status: 200, headers: [:])
            }
            if path == "/api/v1/charts/c1" {
                let body = """
                {"id":"c1","name":"热歌榜","source":"netease","tracks":[{"rank":1,"title":"七里香","artist":"周杰伦","streamUrl":"/stream/qilixiang"}]}
                """
                return HTTPResult(data: Data(body.utf8), status: 200, headers: [:])
            }
            return HTTPResult(data: Data("{}".utf8), status: 200, headers: [:])
        }

        let engine = MockMediaPlayerEngine()
        let store = try NeonAuraStore(rootDirectory: dir, playerEngine: engine, transport: mock)
        await store.bootstrap()
        store.editSettings {
            $0.appMode = AppMode.MUSIC
            $0.jellyfinConfig = JellyfinConfig(serverUrl: "http://jf.local:8096", username: "sky", apiKey: "tok", userId: "u1")
        }

        // Play preview track and verify favorite / playlist guards block ChartPreview
        let preview = JellyfinTrack(
            id: "chart_preview:1_七里香_周杰伦",
            title: "七里香",
            artist: "周杰伦",
            durationMs: 240_000,
            streamUrl: "http://bridge.local/stream/qilixiang",
            itemType: "ChartPreview"
        )
        store.playMusic(preview, queue: [preview])
        await store.performToggleFavorite(preview)
        XCTAssertTrue(store.toastMessage?.contains("榜单试听流") == true)
        store.addToMusicPlaylist(playlistId: "pl-1", tracks: [preview])
        XCTAssertTrue(store.toastMessage?.contains("尚未入库") == true)

        // Seamless lossless upgrade replaces active preview track in queue
        let lossless = JellyfinTrack(
            id: "jf-qlx",
            title: "七里香",
            artist: "周杰伦",
            durationMs: 240_000,
            streamUrl: "http://jf.local:8096/Audio/jf-qlx/stream?static=true&api_key=tok",
            itemType: "Audio"
        )
        let switched = store.upgradeCurrentOrQueuedPreviewTrack(targetTitle: "七里香", targetArtist: "周杰伦", losslessTrack: lossless)
        XCTAssertTrue(switched)
        XCTAssertEqual(store.music.currentTrack?.id, "jf-qlx")
        XCTAssertEqual(store.music.currentTrack?.isChartPreview, false)

        // Test & save chart bridge config + load detail
        store.testAndSaveChartBridgeConfig(ChartBridgeConfig(baseUrl: "http://bridge.local:5290/api/v1", token: "tk"))
        try await Task.sleep(nanoseconds: 150_000_000)
        XCTAssertEqual(store.chartHub.testState, ServiceTestState.SUCCESS)
        XCTAssertEqual(store.chartHub.charts.count, 1)
        XCTAssertEqual(store.settings.chartBridgeConfig.baseUrl, "http://bridge.local:5290")

        store.shutdown()
    }
}

private final class V110MockTransport: HTTPTransport, @unchecked Sendable {
    private let handler: (URLRequest) throws -> HTTPResult
    init(_ handler: @escaping (URLRequest) throws -> HTTPResult) { self.handler = handler }
    func send(_ request: URLRequest) async throws -> HTTPResult { try handler(request) }
}
