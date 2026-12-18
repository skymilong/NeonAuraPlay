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
    func testIndependentAndroidFormatJVMFixture() throws {
        // Independently generated with the Android codec's PBKDF2/HMAC and
        // javax.crypto AES-GCM, rather than round-tripping the Swift encoder.
        let fixture = "NKCFG1:AQABAgMEBQYHCAkKCwwNDg8gISIjJCUmJygpKivdU3j2PK3bb0-pKUV5SvPxfnTwJaCqG_ggTgs0D9qoJ_q31MRUQJUh7YbL3uQS6C-N-wZIHQwmLjKalx566prtCyckPXSv_LJDvrgd56nHHTmZeHtxsK_-dRfP9yvx15djR0CI1G-kOn1qnGeP9mb1DZwmLo16ozpOqXc3prJKylnhog"
        let bundle = try EncryptedConfigBackup.decrypt(fixture, password: "1234")
        XCTAssertEqual(bundle.schemaVersion, 1)
        XCTAssertEqual(bundle.servers.first?.name, "Android fixture")
        XCTAssertEqual(bundle.servers.first?.baseUrl, "https://example.com")
        XCTAssertThrowsError(try EncryptedConfigBackup.decrypt(fixture, password: "wrong"))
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
    func testFairQueueAdvancesAcrossCompletedRounds() {
        var queue = KtvQueueEngine()
        let a1 = queue.enqueue(QueueItemEntity(title: "A1", orderedBy: "A", createdAt: 1))
        _ = queue.enqueue(QueueItemEntity(title: "A2", orderedBy: "A", createdAt: 2))
        _ = queue.enqueue(QueueItemEntity(title: "B1", orderedBy: "B", createdAt: 3))
        _ = queue.enqueue(QueueItemEntity(title: "B2", orderedBy: "B", createdAt: 4))
        queue.markPlaying(id: a1.id)
        XCTAssertEqual(queue.activeQueue.map(\.title), ["A1", "B1", "A2", "B2"])
        XCTAssertEqual(queue.advance()?.title, "B1")
        queue.markPlaying(id: queue.activeQueue[0].id)
        XCTAssertEqual(queue.advance()?.title, "A2")
    }
    @MainActor func testDuplicateMusicQueuePreservesOccurrence() throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let store = try NeonAuraStore(rootDirectory: root, playerEngine: MockMediaPlayerEngine())
        let a = JellyfinTrack(id: "a"), b = JellyfinTrack(id: "b"), c = JellyfinTrack(id: "c")
        store.editSettings { $0.appMode = .MUSIC }
        store.playMusic(a, queue: [a, b, a, c])
        store.playMusicQueueIndex(1)
        store.next()
        XCTAssertEqual(store.music.currentIndex, 2)
        store.next()
        XCTAssertEqual(store.music.currentTrack?.id, "c")
        store.previous()
        XCTAssertEqual(store.music.currentIndex, 2)
        store.shutdown()
    }
    @MainActor func testAlbumNavigationClearsArtist() throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let store = try NeonAuraStore(rootDirectory: root, playerEngine: MockMediaPlayerEngine())
        store.openArtist(JellyfinArtist(id: "artist"))
        store.openAlbum(JellyfinAlbum(id: "album"))
        XCTAssertNil(store.music.selectedArtist)
        XCTAssertEqual(store.music.selectedAlbum?.id, "album")
        store.shutdown()
    }
    @MainActor func testJellyfinResumeUsesServerPosition() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let engine = MockMediaPlayerEngine(), store = try NeonAuraStore(rootDirectory: root, playerEngine: engine)
        store.playJellyfinVideo(JellyfinVideoItem(id: "video", playbackPositionMs: 42000, streamUrl: "https://example.com/video"))
        for _ in 0..<100 where engine.state.loadedStreamUrl == nil { await Task.yield() }
        XCTAssertEqual(engine.state.positionMs, 42000)
        store.shutdown()
    }
    func testFailedCacheDeletionRemovesPartialFile() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: root) }
        let database = try NeonAuraDatabase(url: root.appendingPathComponent("database.json"))
        let cacheRoot = root.appendingPathComponent("Cache")
        try FileManager.default.createDirectory(at: cacheRoot, withIntermediateDirectories: true)
        let part = cacheRoot.appendingPathComponent("1.mp4.part")
        try Data("partial video".utf8).write(to: part)
        try await database.transaction { $0.cachedSongs = [CachedSongEntity(id: 1, fileName: "video.mp4", downloadStatus: "FAILED")] }
        let cache = OfflineCacheManager(database: database, client: OpenListWebDavClient(), root: cacheRoot)
        try await cache.deleteCache(songId: 1)
        XCTAssertFalse(FileManager.default.fileExists(atPath: part.path))
        let size = await cache.storageSizeBytes()
        XCTAssertEqual(size, 0)
    }
    @MainActor func testBackupDoesNotReuseExistingServerIdentifiers() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let store = try NeonAuraStore(rootDirectory: root, playerEngine: MockMediaPlayerEngine())
        try await store.database.transaction { state in
            state.mediaServers = [MediaServerEntity(id: 1, baseUrl: "https://old.example.com")]
            state.cachedSongs = [CachedSongEntity(id: 1, serverId: 1)]
            state.queueItems = [QueueItemEntity(id: 1, serverId: 1)]
        }
        try await store.applyBackup(ConfigBackupBundle(servers: [MediaServerEntity(baseUrl: "https://new.example.com")]))
        XCTAssertNotEqual(store.servers.first?.id, 1)
        XCTAssertEqual(store.cachedSongs.first?.serverId, 1)
        store.shutdown()
    }
    @MainActor func testWatchHistoryReResolvesWebDAVAuthentication() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let engine = MockMediaPlayerEngine()
        let store = try NeonAuraStore(rootDirectory: root, playerEngine: engine)
        let server = MediaServerEntity(id: 1, baseUrl: "https://new.example.com", username: "u", password: "p", protocolMode: "WEBDAV_ONLY")
        _ = try await store.database.saveServer(server)
        await store.refreshDatabase()
        store.playFromWatchHistory(VideoWatchHistoryEntity(mediaKey: "openlist:1:/a.mp4", sourceType: "OPENLIST", streamOrUri: "https://expired.example.com/a.mp4", serverId: 1, remotePath: "/a.mp4"))
        for _ in 0..<100 where engine.state.loadedStreamUrl == nil { await Task.yield() }
        XCTAssertEqual(URL(string: engine.state.loadedStreamUrl ?? "")?.host, "new.example.com")
        XCTAssertNotNil(store.videoHub.currentVideo?.authHeader)
        store.shutdown()
    }
    @MainActor func testRunningLANImmediatelyUsesEditedPasscode() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let store = try NeonAuraStore(rootDirectory: root, playerEngine: MockMediaPlayerEngine())
        defer { store.shutdown(); try? FileManager.default.removeItem(at: root) }
        let port = Int.random(in: 40000...60000)
        store.editSettings { $0.lanServerPort = port; $0.lanRoomPasscode = "" }
        store.startLAN()
        for _ in 0..<500 where !store.lanState.isRunning { try await Task.sleep(nanoseconds: 10_000_000) }
        XCTAssertTrue(store.lanState.isRunning, store.lanState.statusMessage)
        store.editSettings { $0.lanRoomPasscode = "new-code" }
        let (_, denied) = try await URLSession.shared.data(from: URL(string: "http://127.0.0.1:\(port)/api/status")!)
        XCTAssertEqual((denied as? HTTPURLResponse)?.statusCode, 401)
        var request = URLRequest(url: URL(string: "http://127.0.0.1:\(port)/api/status")!)
        request.setValue("new-code", forHTTPHeaderField: "X-Room-Passcode")
        let (_, accepted) = try await URLSession.shared.data(for: request)
        XCTAssertEqual((accepted as? HTTPURLResponse)?.statusCode, 200)
    }
    @MainActor func testCachedCinemaSubtitleDoesNotModifyKTVQueueSong() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let store = try NeonAuraStore(rootDirectory: root, playerEngine: MockMediaPlayerEngine())
        store.editSettings { $0.videoSubMode = .CINEMA }
        try await store.database.transaction { state in
            state.cachedSongs = [CachedSongEntity(id: 1), CachedSongEntity(id: 2)]
            state.queueItems = [QueueItemEntity(id: 1, cachedSongId: 1)]
        }
        await store.refreshDatabase()
        store.playVideo(UnifiedVideoItem(mediaKey: "cache:2", streamUrl: "https://example.com/a", cachedSongId: 2))
        for _ in 0..<100 where store.videoHub.currentVideo == nil { await Task.yield() }
        store.openSubtitleSheet()
        try await store.setExternalSubtitle("[00:01]Cinema", format: "lrc")
        let snapshot = await store.database.snapshot()
        XCTAssertNil(snapshot.cachedSongs.first(where: { $0.id == 1 })?.localSubtitlePath)
        XCTAssertNotNil(snapshot.cachedSongs.first(where: { $0.id == 2 })?.localSubtitlePath)
        store.shutdown()
    }
    @MainActor func testLocalVideoRestoresMountedSubtitle() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let subtitleURL = root.appendingPathComponent("mounted.lrc")
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
        try "[00:01]Mounted".write(to: subtitleURL, atomically: true, encoding: .utf8)
        let engine = MockMediaPlayerEngine(), store = try NeonAuraStore(rootDirectory: root, playerEngine: engine)
        store.playLocalVideo(LocalVideoEntity(id: 1, contentUri: "file:///video.mp4", subtitleUri: subtitleURL.absoluteString))
        for _ in 0..<100 where engine.state.loadedStreamUrl == nil { await Task.yield() }
        XCTAssertEqual(store.subtitleCues.first?.text, "Mounted")
        store.shutdown()
    }
    @MainActor func testExternalPausePersistsCinemaPosition() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let engine = MockMediaPlayerEngine(), store = try NeonAuraStore(rootDirectory: root, playerEngine: engine)
        store.playVideo(UnifiedVideoItem(mediaKey: "remote-pause", streamUrl: "https://example.com/a.mp4"))
        for _ in 0..<100 where !engine.state.isPlaying { await Task.yield() }
        engine.seek(toMs: 7500)
        engine.pause() // Remote command / audio-session interruption bypasses the view.
        for _ in 0..<100 {
            if await store.database.snapshot().videoWatchHistory.first?.positionMs == 7500 { break }
            try await Task.sleep(nanoseconds: 1_000_000)
        }
        let snapshot = await store.database.snapshot()
        XCTAssertEqual(snapshot.videoWatchHistory.first?.positionMs, 7500)
        store.shutdown()
    }
    @MainActor func testLocalHistoryRestoresMountedSubtitle() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: root) }
        let engine = MockMediaPlayerEngine(), store = try NeonAuraStore(rootDirectory: root, playerEngine: engine)
        defer { store.shutdown() }
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
        let subtitle = root.appendingPathComponent("history.lrc")
        try "[00:01]History subtitle".write(to: subtitle, atomically: true, encoding: .utf8)
        try await store.database.saveLocalVideo(LocalVideoEntity(id: 1, contentUri: "file:///video.mp4", subtitleUri: subtitle.absoluteString))
        await store.refreshDatabase()
        store.playFromWatchHistory(VideoWatchHistoryEntity(mediaKey: "local:1", sourceType: "LOCAL", streamOrUri: "file:///video.mp4"))
        for _ in 0..<100 where engine.state.loadedStreamUrl == nil { await Task.yield() }
        XCTAssertEqual(store.subtitleCues.first?.text, "History subtitle")
    }
    @MainActor func testQueueAdvanceResetsSubtitleTarget() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: root) }
        let engine = MockMediaPlayerEngine(), store = try NeonAuraStore(rootDirectory: root, playerEngine: engine)
        defer { store.shutdown() }
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
        let video = root.appendingPathComponent("video.mp4")
        try Data().write(to: video)
        try await store.database.transaction { state in
            state.cachedSongs = [CachedSongEntity(id: 1, localVideoPath: video.path), CachedSongEntity(id: 2, localVideoPath: video.path)]
            state.queueItems = [QueueItemEntity(id: 1, cachedSongId: 1), QueueItemEntity(id: 2, cachedSongId: 2)]
        }
        store.editSettings { $0.appMode = .VIDEO; $0.videoSubMode = .KTV }
        await store.refreshDatabase()
        store.openSubtitleSheet()
        store.closeSubtitleSheet()
        store.next()
        for _ in 0..<500 where engine.state.loadedStreamUrl == nil { try await Task.sleep(nanoseconds: 1_000_000) }
        XCTAssertEqual(store.currentCachedSong?.id, 2)
        try await store.setExternalSubtitle("[00:01]Second song", format: "lrc")
        let snapshot = await store.database.snapshot()
        XCTAssertNil(snapshot.cachedSongs.first(where: { $0.id == 1 })?.localSubtitlePath)
        XCTAssertNotNil(snapshot.cachedSongs.first(where: { $0.id == 2 })?.localSubtitlePath)
    }
    @MainActor func testCachedHistoryPlaysOfflineAndRestoresSubtitle() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: root) }
        let engine = MockMediaPlayerEngine(), store = try NeonAuraStore(rootDirectory: root, playerEngine: engine)
        defer { store.shutdown() }
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
        let video = root.appendingPathComponent("cached.mp4"), subtitle = root.appendingPathComponent("cached.lrc")
        try Data().write(to: video)
        try "[00:01]Offline subtitle".write(to: subtitle, atomically: true, encoding: .utf8)
        try await store.database.transaction { $0.cachedSongs = [CachedSongEntity(id: 1, serverId: 99, localVideoPath: video.path, localSubtitlePath: subtitle.path, subtitleFormat: "lrc")] }
        await store.refreshDatabase()
        store.playFromWatchHistory(VideoWatchHistoryEntity(mediaKey: "cache:1", sourceType: "OPENLIST", streamOrUri: video.path, serverId: 99, remotePath: "/deleted-server.mp4"))
        for _ in 0..<500 where engine.state.loadedStreamUrl == nil { try await Task.sleep(nanoseconds: 1_000_000) }
        XCTAssertEqual(engine.state.loadedStreamUrl, video.absoluteString)
        XCTAssertEqual(store.subtitleCues.first?.text, "Offline subtitle")
    }
    @MainActor func testMountLocalSubtitlePersistsForReplay() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: root) }
        let engine = MockMediaPlayerEngine(), store = try NeonAuraStore(rootDirectory: root, playerEngine: engine)
        defer { store.shutdown() }
        try await store.database.saveLocalVideo(LocalVideoEntity(id: 1, contentUri: "file:///local.mp4"))
        try await store.mountLocalVideoSubtitle(videoId: 1, text: "[00:01]Persisted subtitle", format: "lrc")
        for _ in 0..<500 where engine.state.loadedStreamUrl == nil { try await Task.sleep(nanoseconds: 1_000_000) }
        let snapshot = await store.database.snapshot()
        let uri = try XCTUnwrap(snapshot.localVideos.first?.subtitleUri)
        XCTAssertEqual(try String(contentsOf: XCTUnwrap(URL(string: uri)), encoding: .utf8), "[00:01]Persisted subtitle")
        XCTAssertEqual(store.subtitleCues.first?.text, "Persisted subtitle")
    }
    func testHTTPMalformedAndDuplicateLengthRejection() {
        XCTAssertThrowsError(try HTTPRequest.parse(Data("POST / HTTP/1.1\r\nContent-Length: 2\r\nContent-Length: 2\r\n\r\n{}".utf8)))
        XCTAssertThrowsError(try HTTPRequest.parse(Data("POST / HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n".utf8)))
    }
}
