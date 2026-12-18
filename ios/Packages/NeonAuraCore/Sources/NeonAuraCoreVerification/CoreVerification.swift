import Foundation
import NeonAuraCore

@main struct CoreVerification {
    static var passed = 0
    static func check(_ condition: @autoclosure () -> Bool, _ name: String) throws {
        guard condition() else { throw NeonError.invalid("FAIL: " + name) }; passed += 1; print("PASS: " + name)
    }
    static func reject(_ name: String, _ block: () throws -> Void) throws { do { try block() } catch { try check(true, name); return }; throw NeonError.invalid("FAIL: " + name) }
    @MainActor static func main() async throws {
        let parsed = MediaFileParser.parseTitleAndArtist("周杰伦 - 晴天 [1080P].mkv")
        try check(parsed.title == "晴天" && parsed.artist == "周杰伦", "media title and artist")
        try check(MediaFileParser.isVideoFile("MV.MKV") && MediaFileParser.isSubtitleFile("MV.SSA"), "media extensions")
        try check(MediaFileParser.formatDurationMs(125000) == "02:05", "duration formatting")
        try check(AppMode.fromStorage("KTV") == .VIDEO && VideoSubMode.fromStorage("K歌") == .KTV, "legacy enum compatibility")
        let lrc = SubtitleParser.parse("[00:01.5]<00:01.6>你<00:01.7>好\n[00:05.00]再见", formatHint: "lrc")
        try check(lrc.first?.text == "你好" && lrc.first?.startMs == 1500, "LRC word tags")
        try check(SubtitleParser.findActiveCueIndex(lrc, positionMs: 1000, offsetMs: 500) == 0, "subtitle offset lookup")
        try check(SubtitleParser.parse("1\n00:00:01,000 --> 00:00:03,000\n<b>Hello</b>", formatHint: "srt").first?.text == "Hello", "SRT parsing")
        try check(SubtitleParser.parse("WEBVTT\n\n00:01.000 --> 00:03.000\nHello", formatHint: "vtt").first?.startMs == 1000, "VTT parsing")
        for ext in ["ass", "ssa"] { try check(SubtitleParser.parse("[Events]\nDialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,{\\b1}Hi\\Nthere", formatHint: ext).first?.text == "Hi\nthere", ext.uppercased() + " parsing") }
        var queue = KtvQueueEngine()
        for singer in ["A", "A", "B", "C", "B"] { _ = queue.enqueue(QueueItemEntity(title: singer, orderedBy: singer)) }
        try check(queue.activeQueue.map(\.orderedBy) == ["A", "B", "C", "A", "B"], "fair round robin")
        queue.pin(id: 4); try check(queue.activeQueue.first?.id == 4, "pin to top")
        try check(queue.singerStats.first(where: { $0.username == "A" })?.singCount == 2, "singer stats")
        queue.fairRoundRobinEnabled = false; try check(queue.activeQueue.map(\.id) == [4, 1, 2, 3, 5], "FIFO mode")
        _ = queue.advance(); try check(queue.activeQueue.first?.id == 1, "cut queue")
        var settings = AppSettings(); settings.lanAutoStart = false
        settings.jellyfinConfig = JellyfinConfig(serverUrl: "http://192.168.1.2:8096", username: "张三", password: "秘密")
        let bundle = ConfigBackupBundle(settings: settings, servers: [MediaServerEntity(name: "曲库", baseUrl: "http://localhost:5244")])
        let packet = try EncryptedConfigBackup.encrypt(bundle, password: " 1234 ")
        try check(packet.hasPrefix("NKCFG1:") && !packet.contains("="), "NKCFG1 Base64URL format")
        let recovered = try EncryptedConfigBackup.decrypt(packet, password: "1234")
        try check(recovered.settings.jellyfinConfig.password == "秘密" && recovered.servers.first?.name == "曲库", "AES256 GCM gzip round trip")
        try reject("wrong password rejection") { _ = try EncryptedConfigBackup.decrypt(packet, password: "wrong") }
        try reject("malformed packet rejection") { _ = try EncryptedConfigBackup.decrypt("NKCFG1:AQ", password: "1234") }
        let json = try JSONSerialization.jsonObject(with: EncryptedConfigBackup.serializeBundle(bundle)) as! [String: Any]
        try check(json["schemaVersion"] as? Int == 1 && (json["servers"] as? [[String: Any]])?.first?["id"] == nil, "Android JSON schema")
        let key = try EncryptedConfigBackup.deriveAppKey(password: "1234", salt: Data(0..<16))
        try check(key.map { String(format: "%02x", $0) }.joined() == "d5dbd0139317ad9b984c04ff1961890fba49cb4418e0fe3479489284e277f619", "independent Android PBKDF2 vector")
        try check(LocalFastCommandMatcher.matchInstantPlaybackCommand("星幕，暂停播放") == .PAUSE, "instant local command")
        try check(LocalFastCommandMatcher.matchInstantPlaybackCommand("点一首叫暂停的歌") == nil, "song name false trigger guard")
        try check(LocalFastCommandMatcher.extractAfterWakeWord("小幕，下一首", wakeWord: "星幕") == "下一首", "wakeword alias")
        let plan = CustomAiServiceClient.parseAiPlan("```json\n{\"reply\":\"好\",\"continue_loop\":true,\"actions\":[{\"tool\":\"pause\",\"args\":{}}]}\n```")
        try check(plan.actions.first?.tool == "pause" && plan.continueLoop, "AI structured plan")
        try check(StylePackManager.builtInPacks.count == 3, "built in style count")
        try check(StylePackManager.resolveTokens(activePackId: "studio_default", customPacks: [], isDark: true).background == "#0F1116", "exact Android theme palette")
        let pack = try StylePackManager.parseStylePackJson("{\"id\":\"custom\",\"name\":\"测试\",\"dark\":{\"accent\":\"#123456\"}}")
        let roundtrip = try StylePackManager.parseStylePackJson(StylePackManager.exportPackJson(pack))
        try check(roundtrip.dark.accent == "#123456", "style round trip")
        try reject("invalid style color") { _ = try StylePackManager.parseStylePackJson("{\"name\":\"bad\",\"dark\":{\"accent\":\"oops\"}}") }
        let client = JellyfinApiClient(), config = JellyfinConfig(serverUrl: "http://localhost:8096/jellyfin", apiKey: "a+b &", userId: "u")
        let url = try client.streamURL(config: config, itemId: "123", video: true)
        try check(URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems?.first(where: { $0.name == "api_key" })?.value == "a+b &", "Jellyfin URL escaping")
        let videos = try client.parseVideoItems(Data("{\"Items\":[{\"Id\":\"1\",\"Name\":\"Movie\",\"RunTimeTicks\":10000000}]}".utf8), config: config)
        try check(videos.first?.durationMs == 1000, "Jellyfin ticks parsing")
        let dav = OpenListWebDavClient(), server = MediaServerEntity(name: "DAV", baseUrl: "http://localhost/dav", webDavPath: "/dav")
        let davURL = try dav.webDavURL(server: server, remotePath: "/A+B 文件.mkv")
        try check(davURL.absoluteString == "http://localhost/dav/A+B%20%E6%96%87%E4%BB%B6.mkv", "WebDAV URL prefix and unicode")
        let xml = "<D:multistatus xmlns:D=\"DAV:\"><D:response><D:href>/dav/A%2BB.mkv</D:href><D:propstat><D:prop><D:getcontentlength>42</D:getcontentlength></D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat></D:response></D:multistatus>"
        let rows = try dav.parseWebDavPropfind(Data(xml.utf8), server: server, requestedPath: "/")
        try check(rows.first?.name == "A+B.mkv" && rows.first?.sizeBytes == 42, "WebDAV XML parsing")
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString); defer { try? FileManager.default.removeItem(at: directory) }
        let database = try NeonAuraDatabase(url: directory.appendingPathComponent("database.json")), id = try await database.saveServer(server)
        try check(id > 0, "database create")
        let reopened = try NeonAuraDatabase(url: directory.appendingPathComponent("database.json")), snapshot = await reopened.snapshot()
        try check(snapshot.mediaServers.first?.name == "DAV", "database persistence")
        try await database.saveLocalVideo(LocalVideoEntity(contentUri: "file:///a.mp4", title: "A")); try await database.saveLocalVideo(LocalVideoEntity(contentUri: "file:///a.mp4", title: "B"))
        let locals = await database.snapshot(); try check(locals.localVideos.count == 1 && locals.localVideos.first?.title == "B", "local video unique upsert")
        do { try await database.transaction { state in state.mediaServers.removeAll(); throw NeonError.invalid("rollback") } } catch { }
        let rolled = await database.snapshot(); try check(rolled.mediaServers.count == 1, "database rollback")
        try await database.deleteServer(id: id); let deleted = await database.snapshot(); try check(deleted.mediaServers.isEmpty, "database delete")
        let request = try HTTPRequest.parse(Data("POST /api/control?user=A HTTP/1.1\r\nContent-Length: 2\r\nX-Room-Passcode: 1234\r\n\r\n{}".utf8))
        try check(request.path == "/api/control" && request.query["user"] == "A" && request.headers["x-room-passcode"] == "1234", "LAN request parsing")
        try reject("truncated HTTP body") { _ = try HTTPRequest.parse(Data("POST / HTTP/1.1\r\nContent-Length: 9\r\n\r\n{}".utf8)) }
        let router = LanHTTPRouter(passcode: { "1234" }, handler: { _ in ["ok": true] })
        let unauthorized = await router.route(try HTTPRequest.parse(Data("GET /api/status HTTP/1.1\r\n\r\n".utf8))), authorized = await router.route(request)
        try check(unauthorized.status == 401 && authorized.status == 200, "LAN passcode routing")
        let options = await router.route(try HTTPRequest.parse(Data("OPTIONS /api/status HTTP/1.1\r\n\r\n".utf8)))
        try check(options.status == 204 && String(data: options.wireData, encoding: .utf8)?.contains("Access-Control-Allow-Origin: *") == true, "LAN CORS preflight")
        let schedule = MusicPlaybackSchedule(enabled: true, startHour: 23, stopHour: 1)
        try check(schedule.isCurrentTimeInWindow(nowHour: 0, nowMinute: 30) && !schedule.isCurrentTimeInWindow(nowHour: 12, nowMinute: 0), "midnight schedule")
        let engine = MockMediaPlayerEngine(); try await engine.load(MediaPlaybackRequest(url: URL(string: "https://example.com/a.mp4")!)); engine.setVocalChannel(.LEFT_ONLY); engine.setSpeed(1.5); engine.pause()
        try check(engine.state.vocalChannelMode == .LEFT_ONLY && engine.state.playbackSpeed == 1.5 && !engine.state.isPlaying, "mock playback contract")
        let store = try NeonAuraStore(rootDirectory: directory.appendingPathComponent("store"), playerEngine: engine)
        var disabled = AppSettings(); disabled.lanAutoStart = false; try await store.updateSettings(disabled); await store.bootstrap()
        try check(store.isReady && store.availableTabs.contains(.DISCOVER), "store bootstrap")
        let status = try await store.handleLANRequest(HTTPRequest.parse(Data("GET /api/status HTTP/1.1\r\n\r\n".utf8)))
        try check(status["fairRoundRobin"] as? Bool == true && status["playback"] as? [String: Any] != nil, "embedded webpage status contract")
        let singersResponse = try await store.handleLANRequest(HTTPRequest.parse(Data("GET /api/singers HTTP/1.1\r\n\r\n".utf8)))
        try check(singersResponse["playlists"] != nil, "embedded webpage singer contract")
        let offsetBody = Data("{\"action\":\"sub_offset\",\"value\":\"200\"}".utf8)
        _ = try await store.handleLANRequest(HTTPRequest.parse(Data("POST /api/control HTTP/1.1\r\nContent-Length: \(offsetBody.count)\r\n\r\n".utf8) + offsetBody))
        try check(store.subtitleOffsetMs == 200, "embedded webpage subtitle value contract")
        store.shutdown()
        let fixtureURL = directory.appendingPathComponent("ios-export.nkcfg"); try packet.write(to: fixtureURL, atomically: true, encoding: .utf8)
        if let target = ProcessInfo.processInfo.environment["NEONAURA_EXPORT_FIXTURE"] { try packet.write(toFile: target, atomically: true, encoding: .utf8) }
        if let fixture = ProcessInfo.processInfo.environment["NEONAURA_ANDROID_FIXTURE"] { let value = try EncryptedConfigBackup.decrypt(String(contentsOfFile: fixture), password: "1234"); try check(value.servers.first?.name == "Android fixture", "independent Android-format decrypt") }
        print("\(passed) verification checks passed. This executable is not XCTest; swift test requires full Xcode on this host.")
    }
}
