import XCTest
@testable import NeonAuraCore

final class CoreTests: XCTestCase {
    func testMediaParserAndLegacyModes() {
        let result = MediaFileParser.parseTitleAndArtist("周杰伦 - 晴天 [1080P].mkv")
        XCTAssertEqual(result.title, "晴天")
        XCTAssertEqual(result.artist, "周杰伦")
        XCTAssertTrue(MediaFileParser.isVideoFile("MV.MKV"))
        XCTAssertTrue(MediaFileParser.isSubtitleFile("song.SSA"))
        XCTAssertEqual(MediaFileParser.formatDurationMs(125_000), "02:05")
        XCTAssertEqual(AppMode.fromStorage("KTV"), .VIDEO)
        XCTAssertEqual(VideoSubMode.fromStorage("K歌"), .KTV)
    }
    func testSubtitleFormatsAndOffset() {
        let lrc = SubtitleParser.parse("[00:01.5]<00:01.6>你<00:01.7>好\n[00:05.00]再见", formatHint: "lrc")
        XCTAssertEqual(lrc.first?.text, "你好")
        XCTAssertEqual(lrc.first?.startMs, 1500)
        XCTAssertEqual(SubtitleParser.findActiveCueIndex(lrc, positionMs: 1000, offsetMs: 500), 0)
        XCTAssertEqual(SubtitleParser.parse("1\n00:00:01,000 --> 00:00:03,000\n<b>Hello</b>", formatHint: "srt").first?.text, "Hello")
        XCTAssertEqual(SubtitleParser.parse("WEBVTT\n\n00:01.000 --> 00:03.000\nHello", formatHint: "vtt").first?.startMs, 1000)
        for ext in ["ass", "ssa"] {
            XCTAssertEqual(SubtitleParser.parse("[Events]\nDialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,{\\b1}Hi\\Nthere", formatHint: ext).first?.text, "Hi\nthere")
        }
    }
    func testFairQueuePinAndStats() {
        var queue = KtvQueueEngine()
        for singer in ["A", "A", "B", "C", "B"] {
            _ = queue.enqueue(QueueItemEntity(title: singer, orderedBy: singer))
        }
        XCTAssertEqual(queue.activeQueue.map(\.orderedBy), ["A", "B", "C", "A", "B"])
        queue.pin(id: 4)
        XCTAssertEqual(queue.activeQueue.first?.id, 4)
        XCTAssertEqual(queue.singerStats.first(where: { $0.username == "A" })?.singCount, 2)
        queue.fairRoundRobinEnabled = false
        XCTAssertEqual(queue.activeQueue.map(\.id), [4, 1, 2, 3, 5])
        _ = queue.advance()
        XCTAssertEqual(queue.activeQueue.first?.id, 1)
    }
    func testBackupRoundTripAndSchema() throws {
        var settings = AppSettings()
        settings.jellyfinConfig = JellyfinConfig(serverUrl: "http://192.168.1.2:8096", username: "张三", password: "秘密")
        let bundle = ConfigBackupBundle(settings: settings, servers: [MediaServerEntity(name: "曲库", baseUrl: "http://localhost:5244")])
        let payload = try EncryptedConfigBackup.encrypt(bundle, password: "  1234  ")
        XCTAssertTrue(payload.hasPrefix("NKCFG1:"))
        XCTAssertFalse(payload.contains("="))
        let decoded = try EncryptedConfigBackup.decrypt(payload, password: "1234")
        XCTAssertEqual(decoded.settings.jellyfinConfig.password, "秘密")
        XCTAssertEqual(decoded.servers.first?.name, "曲库")
        XCTAssertThrowsError(try EncryptedConfigBackup.decrypt(payload, password: "wrong"))
        XCTAssertThrowsError(try EncryptedConfigBackup.decrypt("NKCFG1:AQ", password: "1234"))
        let root = try JSONSerialization.jsonObject(with: EncryptedConfigBackup.serializeBundle(bundle)) as! [String: Any]
        XCTAssertEqual(root["schemaVersion"] as? Int, 1)
        XCTAssertNotNil((root["settings"] as? [String: Any])?["musicPlaybackSchedule"])
        XCTAssertNil((root["servers"] as? [[String: Any]])?.first?["id"])
        XCTAssertEqual(EncryptedConfigBackup.appAAD, "NEONKTV_PRIVATE_CONFIG_V1::com.aistudio.neonktv.vqmrxz")
    }
    func testPBKDF2AndroidVector() throws {
        let salt = Data(0..<16)
        let key = try EncryptedConfigBackup.deriveAppKey(password: "1234", salt: salt)
        XCTAssertEqual(key.map { String(format: "%02x", $0) }.joined(), "d5dbd0139317ad9b984c04ff1961890fba49cb4418e0fe3479489284e277f619")
    }
    func testFastCommandsAndAiPlan() throws {
        XCTAssertEqual(LocalFastCommandMatcher.matchInstantPlaybackCommand("星幕，暂停播放"), .PAUSE)
        XCTAssertNil(LocalFastCommandMatcher.matchInstantPlaybackCommand("点一首叫暂停的歌"))
        XCTAssertEqual(LocalFastCommandMatcher.extractAfterWakeWord("小幕，下一首", wakeWord: "星幕"), "下一首")
        let plan = CustomAiServiceClient.parseAiPlan("```json\n{\"reply\":\"好\",\"continue_loop\":true,\"actions\":[{\"tool\":\"pause\",\"args\":{}}]}\n```")
        XCTAssertEqual(plan.actions.first?.tool, "pause")
        XCTAssertTrue(plan.continueLoop)
    }
    func testThemeRoundTripAndValidation() throws {
        XCTAssertEqual(StylePackManager.builtInPacks.count, 3)
        XCTAssertEqual(StylePackManager.resolveTokens(activePackId: "studio_default", customPacks: [], isDark: true).background, "#0F1116")
        let pack = try StylePackManager.parseStylePackJson("{\"id\":\"custom\",\"name\":\"测试\",\"dark\":{\"accent\":\"#123456\"}}")
        XCTAssertEqual(try StylePackManager.parseStylePackJson(StylePackManager.exportPackJson(pack)).dark.accent, "#123456")
        XCTAssertThrowsError(try StylePackManager.parseStylePackJson("{\"name\":\"bad\",\"dark\":{\"accent\":\"oops\"}}"))
    }
    func testNetworkURLsAndParsing() throws {
        let config = JellyfinConfig(serverUrl: "http://localhost:8096/jellyfin", apiKey: "a+b &", userId: "u")
        let client = JellyfinApiClient()
        let url = try client.streamURL(config: config, itemId: "123", video: true)
        XCTAssertEqual(URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems?.first(where: { $0.name == "api_key" })?.value, "a+b &")
        let videos = try client.parseVideoItems(Data("{\"Items\":[{\"Id\":\"1\",\"Name\":\"Movie\",\"RunTimeTicks\":10000000}]}".utf8), config: config)
        XCTAssertEqual(videos.first?.durationMs, 1000)
        let server = MediaServerEntity(name: "DAV", baseUrl: "http://localhost/dav", webDavPath: "/dav")
        let dav = OpenListWebDavClient()
        XCTAssertEqual(try dav.webDavURL(server: server, remotePath: "/A+B 文件.mkv").absoluteString, "http://localhost/dav/A+B%20%E6%96%87%E4%BB%B6.mkv")
        let xml = "<D:multistatus xmlns:D=\"DAV:\"><D:response><D:href>/dav/A%2BB.mkv</D:href><D:propstat><D:prop><D:getcontentlength>42</D:getcontentlength></D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat></D:response></D:multistatus>"
        XCTAssertEqual(try dav.parseWebDavPropfind(Data(xml.utf8), server: server, requestedPath: "/").first?.name, "A+B.mkv")
    }
    func testDatabasePersistenceAndRollback() async throws {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: directory) }
        let url = directory.appendingPathComponent("database.json")
        let db = try NeonAuraDatabase(url: url)
        let id = try await db.saveServer(MediaServerEntity(name: "server", baseUrl: "http://localhost"))
        XCTAssertGreaterThan(id, 0)
        let reopened = try NeonAuraDatabase(url: url)
        let snapshot = await reopened.snapshot()
        XCTAssertEqual(snapshot.mediaServers.first?.name, "server")
        try await db.saveLocalVideo(LocalVideoEntity(contentUri: "file:///a.mp4", title: "A"))
        let latest = await db.snapshot()
        XCTAssertEqual(latest.localVideos.count, 1)
        try await db.deleteServer(id: id)
        let deleted = await db.snapshot()
        XCTAssertTrue(deleted.mediaServers.isEmpty)
    }
    @MainActor func testHTTPParserAndRoute() async throws {
        let request = try HTTPRequest.parse(Data("POST /api/control?user=A HTTP/1.1\r\nContent-Length: 2\r\nX-Room-Passcode: 1234\r\n\r\n{}".utf8))
        XCTAssertEqual(request.path, "/api/control")
        XCTAssertEqual(request.headers["x-room-passcode"], "1234")
        XCTAssertEqual(request.query["user"], "A")
        XCTAssertThrowsError(try HTTPRequest.parse(Data("POST / HTTP/1.1\r\nContent-Length: 9\r\n\r\n{}".utf8)))
        let router = LanHTTPRouter(passcode: { "1234" }, handler: { _ in ["ok": true] })
        let unauthorized = await router.route(try HTTPRequest.parse(Data("GET /api/status HTTP/1.1\r\n\r\n".utf8)))
        XCTAssertEqual(unauthorized.status, 401)
        let authorized = await router.route(request)
        XCTAssertEqual(authorized.status, 200)
    }
    func testMidnightSchedule() {
        let schedule = MusicPlaybackSchedule(enabled: true, startHour: 23, stopHour: 1)
        XCTAssertTrue(schedule.isCurrentTimeInWindow(nowHour: 0, nowMinute: 30))
        XCTAssertFalse(schedule.isCurrentTimeInWindow(nowHour: 12, nowMinute: 0))
    }
}
