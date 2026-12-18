import XCTest
@testable import NeonAuraCore

private final class FixtureTransport: HTTPTransport {
    var requests: [URLRequest] = []
    var results: [HTTPResult]
    init(_ results: [HTTPResult]) { self.results = results }
    func send(_ request: URLRequest) async throws -> HTTPResult { requests.append(request); guard !results.isEmpty else { throw NeonError.invalid("Unexpected request") }; return results.removeFirst() }
}
final class AdvancedCoreTests: XCTestCase {
    func testAndroidPacketTamperRejected() throws {
        let packet = try EncryptedConfigBackup.encrypt(ConfigBackupBundle(), password: "1234")
        var encoded = String(packet.dropFirst(7)).replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        encoded += String(repeating: "=", count: (4 - encoded.count % 4) % 4)
        var bytes = Data(base64Encoded: encoded)!
        XCTAssertEqual(bytes[0], 1)
        bytes[bytes.count - 1] ^= 1
        let damaged = "NKCFG1:" + bytes.base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
        XCTAssertThrowsError(try EncryptedConfigBackup.decrypt(damaged, password: "1234"))
    }
    func testSubtitleEmptyBoundaryAndMetadata() {
        XCTAssertTrue(SubtitleParser.parse("").isEmpty)
        let cues = SubtitleParser.parse("[ar:artist]\n[00:01]one\n[00:04]two", formatHint: "lrc")
        XCTAssertEqual(cues.count, 2)
        XCTAssertEqual(SubtitleParser.findActiveCueIndex(cues, positionMs: 999), -1)
        XCTAssertEqual(SubtitleParser.findActiveCueIndex(cues, positionMs: 4000), 1)
        XCTAssertEqual(SubtitleParser.findActiveCueIndex(cues, positionMs: 20000), -1)
    }
    func testJellyfinUnauthorizedApiKeyFallback() async throws {
        let transport = FixtureTransport([HTTPResult(data: Data(), status: 401), HTTPResult(data: Data("{\"Items\":[]}".utf8))])
        _ = try await JellyfinApiClient(transport: transport).fetchTracks(JellyfinConfig(serverUrl: "http://localhost", apiKey: "token", userId: "user"))
        XCTAssertEqual(transport.requests.count, 2)
        XCTAssertEqual(URLComponents(url: transport.requests[1].url!, resolvingAgainstBaseURL: false)?.queryItems?.first(where: { $0.name == "api_key" })?.value, "token")
        XCTAssertEqual(transport.requests[0].value(forHTTPHeaderField: "X-Emby-Token"), "token")
    }
    func testOpenListLoginAndDirectoryListing() async throws {
        let transport = FixtureTransport([HTTPResult(data: Data("{\"code\":200,\"data\":{\"token\":\"jwt\"}}".utf8)), HTTPResult(data: Data("{\"code\":200,\"data\":{\"total\":1,\"content\":[{\"name\":\"Artist - Song.mkv\",\"is_dir\":false,\"size\":100}]}}".utf8))])
        let rows = try await OpenListWebDavClient(transport: transport).listDirectory(server: MediaServerEntity(baseUrl: "http://localhost", username: "user", password: "secret"), path: "/music")
        XCTAssertEqual(rows.first?.title, "Song")
        XCTAssertEqual(rows.first?.remotePath, "/music/Artist - Song.mkv")
        XCTAssertEqual(transport.requests.last?.value(forHTTPHeaderField: "Authorization"), "jwt")
    }
    func testOpenListAutomaticWebDavFallback() async throws {
        let xml = "<multistatus xmlns=\"DAV:\"><response><href>/dav/song.mp4</href><propstat><prop><getcontentlength>10</getcontentlength></prop></propstat></response></multistatus>"
        let transport = FixtureTransport([HTTPResult(data: Data(), status: 500), HTTPResult(data: Data(xml.utf8), status: 207)])
        let rows = try await OpenListWebDavClient(transport: transport).listDirectory(server: MediaServerEntity(baseUrl: "http://localhost"), path: "/")
        XCTAssertEqual(rows.first?.name, "song.mp4")
        XCTAssertEqual(transport.requests.last?.httpMethod, "PROPFIND")
        XCTAssertEqual(transport.requests.last?.value(forHTTPHeaderField: "Depth"), "1")
    }
    func testAIProtocolsAndEndpointNormalization() async throws {
        let openai = FixtureTransport([HTTPResult(data: Data("{\"choices\":[{\"message\":{\"content\":\"{\\\"reply\\\":\\\"ok\\\",\\\"actions\\\":[]}\"}}]}".utf8))])
        let plan = try await CustomAiServiceClient(transport: openai).requestAgentPlan(config: AiConfig(baseUrl: "https://example.com/v1", apiKey: "token"), userMessage: "pause", contextJson: "{}", history: [])
        XCTAssertEqual(plan.reply, "ok")
        XCTAssertEqual(openai.requests.first?.url?.path, "/v1/chat/completions")
        let gemini = FixtureTransport([HTTPResult(data: Data("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"reply\\\":\\\"ok\\\"}\"}]}}]}".utf8))])
        _ = try await CustomAiServiceClient(transport: gemini).requestAgentPlan(config: AiConfig(protocol: .GEMINI_NATIVE, baseUrl: "https://example.com/v1beta", apiKey: "token", model: "test"), userMessage: "pause", contextJson: "{}", history: [])
        XCTAssertEqual(gemini.requests.first?.url?.path, "/v1beta/models/test:generateContent")
        XCTAssertEqual(gemini.requests.first?.value(forHTTPHeaderField: "x-goog-api-key"), "token")
    }
    func testAllTablesAndRollback() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString); defer { try? FileManager.default.removeItem(at: root) }
        let database = try NeonAuraDatabase(url: root.appendingPathComponent("db.json"))
        try await database.transaction { state in
            state.mediaServers = [MediaServerEntity(id: 1)]
            state.indexedMedia = [IndexedMediaEntity(id: 1)]
            state.cachedSongs = [CachedSongEntity(id: 1)]
            state.queueItems = [QueueItemEntity(id: 1)]
            state.singerSongStats = [SingerSongStatEntity(id: 1)]
            state.personalPlaylists = [PersonalPlaylistItemEntity(id: 1)]
            state.localVideos = [LocalVideoEntity(id: 1)]
            state.videoWatchHistory = [VideoWatchHistoryEntity(mediaKey: "one")]
        }
        do { try await database.transaction { state in state.cachedSongs.removeAll(); throw NeonError.invalid("rollback") }; XCTFail("Mutation must throw") } catch { }
        let reopened = try NeonAuraDatabase(url: root.appendingPathComponent("db.json")), snapshot = await reopened.snapshot()
        XCTAssertEqual(snapshot.cachedSongs.count, 1)
        XCTAssertEqual(snapshot.videoWatchHistory.first?.mediaKey, "one")
        XCTAssertEqual(snapshot.personalPlaylists.count, 1)
    }
    @MainActor func testStoreAndEmbeddedWebpageContract() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString); defer { try? FileManager.default.removeItem(at: root) }
        let engine = MockMediaPlayerEngine(), store = try NeonAuraStore(rootDirectory: root, playerEngine: engine)
        var settings = AppSettings(); settings.lanAutoStart = false; try await store.updateSettings(settings); await store.bootstrap()
        let response = try await store.handleLANRequest(HTTPRequest.parse(Data("GET /api/status HTTP/1.1\r\n\r\n".utf8)))
        XCTAssertEqual(response["fairRoundRobin"] as? Bool, true)
        XCTAssertNotNil(response["playback"])
        let singers = try await store.handleLANRequest(HTTPRequest.parse(Data("GET /api/singers HTTP/1.1\r\n\r\n".utf8)))
        XCTAssertNotNil(singers["playlists"])
        store.shutdown()
    }
    func testStyleShapesAndLegacySubtitleEnum() throws {
        XCTAssertEqual(SubtitleSourceType.fromStorage("LOCAL_CACHE"), .LOCAL_CACHE)
        let pack = try StylePackManager.parseStylePackJson("{\"name\":\"shape\",\"shapes\":{\"cardCornerDp\":100,\"borderWidthDp\":-1}}")
        XCTAssertEqual(pack.shapes.cardCornerDp, 28)
        XCTAssertEqual(pack.shapes.borderWidthDp, 0)
        XCTAssertEqual(GitHubReleaseChecker.normalizeRepoSlug("https://github.com/owner/repo.git/releases"), "owner/repo")
        XCTAssertEqual(GitHubReleaseChecker.compareVersions("v1.2.0", "1.1.9"), 1)
    }
    @MainActor func testPausePersistsShortVideoHistory() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: root) }
        let engine = MockMediaPlayerEngine(), store = try NeonAuraStore(rootDirectory: root, playerEngine: engine)
        store.playVideo(UnifiedVideoItem(mediaKey: "video", title: "video", streamUrl: "https://example.com/a.mp4"))
        try await Task.sleep(nanoseconds: 50_000_000)
        engine.seek(toMs: 3500); store.pause()
        try await Task.sleep(nanoseconds: 50_000_000)
        let snapshot = await store.database.snapshot()
        XCTAssertEqual(snapshot.videoWatchHistory.first?.positionMs, 3500)
        store.shutdown()
    }
    @MainActor func testSettingsEditsAreVisibleImmediately() throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let store = try NeonAuraStore(rootDirectory: root, playerEngine: MockMediaPlayerEngine())
        store.editSettings { $0.appMode = .MUSIC }
        store.editSettings { $0.defaultUsername = "User" }
        XCTAssertEqual(store.appMode, .MUSIC)
        XCTAssertEqual(store.settings.defaultUsername, "User")
    }
    func testHTTPMalformedAndDuplicateLengthRejection() {
        XCTAssertThrowsError(try HTTPRequest.parse(Data("POST / HTTP/1.1\r\nContent-Length: 2\r\nContent-Length: 2\r\n\r\n{}".utf8)))
        XCTAssertThrowsError(try HTTPRequest.parse(Data("POST / HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n".utf8)))
    }
}
