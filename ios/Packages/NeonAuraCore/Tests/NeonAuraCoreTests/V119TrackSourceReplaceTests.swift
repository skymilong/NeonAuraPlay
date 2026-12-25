import XCTest
@testable import NeonAuraCore

private final class StubHTTPTransport: HTTPTransport, @unchecked Sendable {
    var capturedRequests: [URLRequest] = []
    var handler: ((URLRequest) throws -> HTTPResult)?

    func send(_ request: URLRequest) async throws -> HTTPResult {
        capturedRequests.append(request)
        if let handler {
            return try handler(request)
        }
        return HTTPResult(data: Data("{}".utf8), status: 200, headers: [:])
    }
}

final class V119TrackSourceReplaceTests: XCTestCase {

    func testChartTrackMatchHelperRejectsDifferentArtistAndVariantWithSameTitle() {
        let localTracks = [
            JellyfinTrack(id: "jf-chenli", title: "易燃易爆炸", artist: "陈粒", itemType: "Audio")
        ]

        XCTAssertEqual(
            ChartTrackMatchHelper.findBestJellyfinMatch(
                targetTitle: "易燃易爆炸",
                targetArtist: "陈粒",
                candidates: localTracks
            )?.id,
            "jf-chenli"
        )
        XCTAssertNil(
            ChartTrackMatchHelper.findBestJellyfinMatch(
                targetTitle: "易燃易爆炸",
                targetArtist: "懵懵的柳叶琴",
                candidates: localTracks
            )
        )
        XCTAssertNil(
            ChartTrackMatchHelper.findBestJellyfinMatch(
                targetTitle: "易燃易爆炸",
                targetArtist: "低沉的巴拉拉卡琴",
                candidates: localTracks
            )
        )
        XCTAssertNil(
            ChartTrackMatchHelper.findBestJellyfinMatch(
                targetTitle: "易燃易爆炸",
                targetArtist: "未知歌手",
                candidates: localTracks
            )
        )
        XCTAssertNil(
            ChartTrackMatchHelper.findBestJellyfinMatch(
                targetTitle: "易燃易爆炸 (Live)",
                targetArtist: "陈粒",
                candidates: localTracks
            )
        )
        XCTAssertNil(
            ChartTrackMatchHelper.findBestJellyfinMatch(
                targetTitle: "易燃易爆炸 (伴奏)",
                targetArtist: "陈粒",
                candidates: localTracks
            )
        )
        XCTAssertNil(
            ChartTrackMatchHelper.findBestJellyfinMatch(
                targetTitle: "易燃易爆炸 DJ Remix",
                targetArtist: "陈粒",
                candidates: localTracks
            )
        )

        // Same-script artist conflict detection vs cross-script alias allowance
        XCTAssertTrue(ChartTrackMatchHelper.isServerMatchArtistConflict(externalArtist: "懵懵的柳叶琴", localArtist: "陈粒"))
        XCTAssertTrue(ChartTrackMatchHelper.isServerMatchArtistConflict(externalArtist: "Taylor Swift", localArtist: "Ed Sheeran"))
        XCTAssertFalse(ChartTrackMatchHelper.isServerMatchArtistConflict(externalArtist: "陈粒", localArtist: "陈粒"))
        XCTAssertFalse(ChartTrackMatchHelper.isServerMatchArtistConflict(externalArtist: "G.E.M. 邓紫棋", localArtist: "邓紫棋"))
        XCTAssertFalse(ChartTrackMatchHelper.isServerMatchArtistConflict(externalArtist: "周杰伦", localArtist: "Jay Chou"))
    }

    func testReplaceSourceCodecAndUiStateRoundTrip() {
        let task = ChartImportTaskItem(
            taskId: "replace-task-9",
            trackKey: "replace:jf-old-1:src-1",
            title: "易燃易爆炸",
            artist: "陈粒",
            album: "如也",
            sourceChartId: "replace_source",
            sourceChartName: "换源 · 网易云音乐",
            sourceRef: "netease:12345",
            status: .DOWNLOADING,
            progress: 40,
            message: "下载替换音源中",
            isReplaceSource: true,
            replaceTargetTrackId: "jf-old-1",
            replaceTargetContainer: "m4a"
        )
        let encoded = ChartImportTasksCodec.encode([task])
        let decoded = ChartImportTasksCodec.decode(encoded)
        XCTAssertEqual(decoded.count, 1)
        XCTAssertTrue(decoded[0].isReplaceSource)
        XCTAssertEqual(decoded[0].replaceTargetTrackId, "jf-old-1")
        XCTAssertEqual(decoded[0].replaceTargetContainer, "m4a")

        // Legacy task JSON without v1.0.19 fields still decodes cleanly
        let legacyJson = """
        [{"taskId":"legacy-1","trackKey":"k1","title":"晴天","artist":"周杰伦","status":"pending"}]
        """
        let legacyDecoded = ChartImportTasksCodec.decode(legacyJson)
        XCTAssertEqual(legacyDecoded.count, 1)
        XCTAssertFalse(legacyDecoded[0].isReplaceSource)
        XCTAssertNil(legacyDecoded[0].replaceTargetTrackId)
        XCTAssertNil(legacyDecoded[0].replaceTargetContainer)

        // TrackSourceReplaceUiState active tracking
        var uiState = TrackSourceReplaceUiState(
            activeTaskId: "replace-task-9",
            activeTargetTrackId: "jf-old-1",
            activeStatus: .DOWNLOADING
        )
        XCTAssertTrue(uiState.isActiveTaskRunning)
        XCTAssertTrue(uiState.isReplacingTrack("jf-old-1"))
        XCTAssertFalse(uiState.isReplacingTrack("jf-other"))

        uiState.activeStatus = .NEEDS_REVIEW
        XCTAssertTrue(uiState.isActiveTaskRunning)
        XCTAssertTrue(uiState.isReplacingTrack("jf-old-1"))

        uiState.activeStatus = .DONE
        XCTAssertFalse(uiState.isActiveTaskRunning)
        XCTAssertFalse(uiState.isReplacingTrack("jf-old-1"))
    }

    func testChartBridgeRequestTrackImportSendsForceFlagWhenEnabled() async throws {
        let transport = StubHTTPTransport()
        transport.handler = { _ in
            HTTPResult(
                data: Data("{\"taskId\":\"rep-1\",\"status\":\"pending\",\"message\":\"queued\"}".utf8),
                status: 200,
                headers: [:]
            )
        }
        let client = ChartBridgeClient(transport: transport)
        let cfg = ChartBridgeConfig(baseUrl: "http://127.0.0.1:5290", token: "secret-tok")

        _ = try await client.requestTrackImport(
            config: cfg,
            title: "晴天",
            artist: "周杰伦",
            album: "叶惠美",
            sourceRef: "qq:001",
            force: true
        )
        let forcedBody = try XCTUnwrap(transport.capturedRequests.last?.httpBody)
        let forcedJson = try XCTUnwrap(try JSONSerialization.jsonObject(with: forcedBody) as? [String: Any])
        XCTAssertEqual(forcedJson["force"] as? Bool, true)
        XCTAssertEqual(forcedJson["sourceRef"] as? String, "qq:001")

        _ = try await client.requestTrackImport(
            config: cfg,
            title: "晴天",
            artist: "周杰伦",
            force: false
        )
        let normalBody = try XCTUnwrap(transport.capturedRequests.last?.httpBody)
        let normalJson = try XCTUnwrap(try JSONSerialization.jsonObject(with: normalBody) as? [String: Any])
        XCTAssertNil(normalJson["force"])
    }

    func testJellyfinFetchTrackByIdHandlesSuccessAnd404() async throws {
        let transport = StubHTTPTransport()
        let client = JellyfinApiClient(transport: transport)
        let cfg = JellyfinConfig(
            serverUrl: "http://127.0.0.1:8096",
            apiKey: "jf-key",
            userId: "user-1"
        )

        transport.handler = { req in
            if req.url?.path.contains("missing-id") == true {
                return HTTPResult(data: Data(), status: 404, headers: [:])
            }
            let json = """
            {
              "Id": "jf-new-2",
              "Name": "易燃易爆炸",
              "Artists": ["陈粒"],
              "Album": "如也",
              "Container": "flac",
              "RunTimeTicks": 2000000000,
              "Type": "Audio",
              "UserData": {"IsFavorite": true}
            }
            """
            return HTTPResult(data: Data(json.utf8), status: 200, headers: [:])
        }

        let found = try await client.fetchTrackById(cfg, itemId: "jf-new-2")
        XCTAssertEqual(found?.id, "jf-new-2")
        XCTAssertEqual(found?.container, "flac")
        XCTAssertEqual(found?.artist, "陈粒")
        XCTAssertEqual(found?.isFavorite, true)

        let missing = try await client.fetchTrackById(cfg, itemId: "missing-id")
        XCTAssertNil(missing)
    }

    @MainActor
    func testStorePreviewIsolationAndApplyReplacedTrackEverywhere() async throws {
        let tmpDir = FileManager.default.temporaryDirectory.appendingPathComponent("neonaura-v119-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: tmpDir, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: tmpDir) }

        let mockPlayer = MockMediaPlayerEngine()
        let mockPreview = MockTrackSourcePreviewEngine()
        let store = try NeonAuraStore(rootDirectory: tmpDir, playerEngine: mockPlayer)
        store.trackSourcePreviewEngine = mockPreview
        store.editSettings {
            $0.appMode = .MUSIC
            $0.chartBridgeConfig = ChartBridgeConfig(baseUrl: "http://127.0.0.1:5290", token: "bridge-tok")
        }

        let oldTrack = JellyfinTrack(
            id: "jf-old-1",
            title: "易燃易爆炸",
            artist: "陈粒",
            album: "如也",
            durationMs: 200_000,
            streamUrl: "http://127.0.0.1:8096/Audio/jf-old-1/stream",
            container: "mp3",
            isFavorite: true,
            playlistItemId: "pli-42"
        )
        let otherTrack = JellyfinTrack(
            id: "jf-other-2",
            title: "小半",
            artist: "陈粒",
            durationMs: 240_000,
            streamUrl: "http://127.0.0.1:8096/Audio/jf-other-2/stream",
            container: "flac"
        )

        store.music.tracks = [oldTrack, otherTrack]
        store.music.collectionTracks = [oldTrack]
        store.music.dailyPicks = [oldTrack]
        store.music.recentTracks = [oldTrack]
        store.music.favoriteTracks = [oldTrack]
        store.mediaSearch.musicTracks = [oldTrack]
        store.music.queue = [oldTrack, otherTrack]
        store.music.currentIndex = 0
        try await mockPlayer.load(MediaPlaybackRequest(
            url: URL(string: oldTrack.streamUrl)!,
            title: oldTrack.title,
            artist: oldTrack.artist,
            audioOnly: true,
            startPositionMs: 45_000
        ))
        // Allow Combine sink to propagate playerState
        try await Task.sleep(nanoseconds: 50_000_000)

        // Auditioning a replacement candidate pauses main playback without touching queue
        let candidate = MusicChartTrack(
            rank: 1,
            title: "易燃易爆炸",
            artist: "陈粒",
            streamUrl: "http://127.0.0.1:5290/api/v1/stream/cand-1",
            sourceRef: "netease:cand-1",
            source: "网易云音乐"
        )
        store.togglePreviewReplacementCandidate(candidate)
        XCTAssertFalse(mockPlayer.state.isPlaying)
        XCTAssertEqual(mockPreview.state.activeCandidateKey, candidate.uniqueKey)
        XCTAssertTrue(mockPreview.state.isPlaying)
        XCTAssertEqual(mockPreview.lastAuthHeader, "Bearer bridge-tok")
        XCTAssertEqual(store.music.queue.map(\.id), ["jf-old-1", "jf-other-2"])
        XCTAssertEqual(store.music.currentIndex, 0)

        // Resuming main playback stops the isolated preview player
        store.resume()
        XCTAssertNil(mockPreview.state.activeCandidateKey)
        XCTAssertTrue(mockPlayer.state.isPlaying)

        // Hot-swapping the replaced track updates every list, preserves favorite & playlistItemId, and keeps position
        let newTrack = JellyfinTrack(
            id: "jf-new-9",
            title: "易燃易爆炸",
            artist: "陈粒",
            album: "如也",
            durationMs: 200_000,
            streamUrl: "http://127.0.0.1:8096/Audio/jf-new-9/stream",
            container: "flac",
            isFavorite: false
        )
        let hotSwapped = store.applyReplacedTrackEverywhere(
            oldTrackId: "jf-old-1",
            targetTitle: "易燃易爆炸",
            targetArtist: "陈粒",
            newTrack: newTrack
        )
        XCTAssertTrue(hotSwapped)
        XCTAssertEqual(store.music.queue[0].id, "jf-new-9")
        XCTAssertEqual(store.music.queue[0].container, "flac")
        XCTAssertTrue(store.music.queue[0].isFavorite)
        XCTAssertEqual(store.music.queue[0].playlistItemId, "pli-42")
        XCTAssertEqual(store.music.tracks[0].id, "jf-new-9")
        XCTAssertEqual(store.music.collectionTracks[0].id, "jf-new-9")
        XCTAssertEqual(store.music.dailyPicks[0].id, "jf-new-9")
        XCTAssertEqual(store.music.recentTracks[0].id, "jf-new-9")
        XCTAssertEqual(store.music.favoriteTracks[0].id, "jf-new-9")
        XCTAssertEqual(store.mediaSearch.musicTracks[0].id, "jf-new-9")

        // Closing replace sheet stops any active preview and clears targetTrack
        store.closeTrackSourceReplaceSheet()
        XCTAssertNil(store.trackSourceReplace.targetTrack)
    }

    func testVersionHistoryIncludesV1019() {
        let versions = AppVersionCatalog.buildHistory().map(\.versionName)
        guard let idx19 = versions.firstIndex(of: "v1.0.19"),
              let idx18 = versions.firstIndex(of: "v1.0.18") else {
            XCTFail("Expected v1.0.19 and v1.0.18 entries in AppVersionCatalog")
            return
        }
        XCTAssertLessThan(idx19, idx18)
    }
}
