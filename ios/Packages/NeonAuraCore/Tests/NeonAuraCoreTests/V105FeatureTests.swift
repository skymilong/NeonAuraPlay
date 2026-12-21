import XCTest
@testable import NeonAuraCore

final class V105FeatureTests: XCTestCase {

    func testStyleVisualTuningBoundsAndContrastGuarantee() {
        let extreme = StyleVisualTuning(
            backgroundMode: .AURORA,
            gradientTintHex: "#2563EB",
            gradientSecondaryHex: "invalid-hex",
            gradientDirection: .LEFT_TO_RIGHT,
            gradientIntensity: 9.0,
            surfaceOpacity: 0.2,
            accentOverrideHex: "#FDE047",
            cardCornerDp: 80,
            buttonCornerDp: 1,
            borderWidthDp: 10
        )
        let normalized = extreme.normalized()
        XCTAssertEqual(normalized.gradientIntensity, StyleVisualTuning.maxGradientIntensity, accuracy: 0.0001)
        XCTAssertEqual(normalized.surfaceOpacity, StyleVisualTuning.minSurfaceOpacity, accuracy: 0.0001)
        XCTAssertNil(normalized.gradientSecondaryHex)
        XCTAssertEqual(normalized.cardCornerDp, StyleVisualTuning.maxCardCornerDp)
        XCTAssertEqual(normalized.buttonCornerDp, StyleVisualTuning.minButtonCornerDp)
        XCTAssertEqual(normalized.borderWidthDp, StyleVisualTuning.maxBorderWidthDp)
        XCTAssertTrue(normalized.hasAnyCustomization)

        let json = normalized.toJsonString()
        XCTAssertFalse(json.isEmpty)
        XCTAssertEqual(StyleVisualTuning.fromJson(json), normalized)

        // Bright yellow accent must pick dark contrasting foreground (#141821)
        let tokens = StylePackManager.resolveTokens(
            activePackId: StylePackManager.defaultPackId,
            customPacks: [],
            isDark: true,
            visualTuning: normalized
        )
        XCTAssertEqual(tokens.accent, "#FDE047")
        XCTAssertEqual(tokens.onAccent, "#141821")
        XCTAssertEqual(tokens.backgroundMode, .AURORA)
        XCTAssertEqual(tokens.cardCorner, 24)
        XCTAssertEqual(tokens.buttonCorner, 6)
        XCTAssertEqual(tokens.borderWidth, 2)

        // Default tuning serializes to empty string
        XCTAssertEqual(StyleVisualTuning().toJsonString(), "")
    }

    func testServiceTestStateClassification() {
        XCTAssertEqual(ServiceTestState.classifyMessage("已登录「sky」，共 420 项音频"), .SUCCESS)
        XCTAssertEqual(ServiceTestState.classifyMessage("已连接，发现 12 项"), .SUCCESS)
        XCTAssertEqual(ServiceTestState.classifyMessage("连接成功: 响应正常"), .SUCCESS)
        XCTAssertEqual(ServiceTestState.classifyMessage("正在连接 Jellyfin 服务器..."), .TESTING)
        XCTAssertEqual(ServiceTestState.classifyMessage("连接失败: 请求超时"), .ERROR)
        XCTAssertEqual(ServiceTestState.classifyMessage(nil), .IDLE)
    }

    func testAudiobookPaginationAndReverseIndexMapping() {
        XCTAssertEqual(AudiobookPagination.segmentSizeForTotal(400), 50)
        XCTAssertEqual(AudiobookPagination.segmentSizeForTotal(1000), 50)
        XCTAssertEqual(AudiobookPagination.segmentSizeForTotal(4200), 100)

        let segments = AudiobookPagination.buildSegments(totalEpisodes: 4250)
        XCTAssertEqual(segments.count, 43)
        XCTAssertEqual(segments.first?.label, "1-100")
        XCTAssertEqual(segments.last?.label, "4201-4250")
        XCTAssertEqual(segments.last?.count, 50)

        // Descending browse: segment 0 index 0 is episode 4250 -> ascending offset 4249
        XCTAssertEqual(AudiobookPagination.displayEpisodeNumber(segmentStartOffset: 0, indexInSegment: 0, totalEpisodes: 4250, sortAscending: false), 4250)
        XCTAssertEqual(AudiobookPagination.ascendingIndexForSegmentItem(segmentStartOffset: 0, indexInSegment: 0, totalEpisodes: 4250, sortAscending: false), 4249)
        XCTAssertEqual(AudiobookPagination.ascendingIndexForSegmentItem(segmentStartOffset: 100, indexInSegment: 5, totalEpisodes: 4250, sortAscending: true), 105)

        XCTAssertEqual(AudiobookPagination.extractEpisodeNumberHint("128"), 128)
        XCTAssertEqual(AudiobookPagination.extractEpisodeNumberHint("第 305 集"), 305)
        XCTAssertEqual(AudiobookPagination.extractEpisodeNumberHint("第42章"), 42)
        XCTAssertNil(AudiobookPagination.extractEpisodeNumberHint("凡人修仙传"))
    }

    func testSearchHistoryCodecAndSidebarCycle() {
        var json = "[]"
        for i in 1...20 {
            json = SearchHistoryCodec.addQuery(currentJson: json, query: "Query \(i)")
        }
        let decoded = SearchHistoryCodec.decode(json)
        XCTAssertEqual(decoded.count, 15)
        XCTAssertEqual(decoded.first, "Query 20")

        json = SearchHistoryCodec.addQuery(currentJson: json, query: "query 10")
        let deduped = SearchHistoryCodec.decode(json)
        XCTAssertEqual(deduped.first, "query 10")
        XCTAssertEqual(deduped.filter { $0.lowercased() == "query 10" }.count, 1)

        json = SearchHistoryCodec.removeQuery(currentJson: json, query: "QUERY 10")
        XCTAssertFalse(SearchHistoryCodec.decode(json).contains { $0.lowercased() == "query 10" })

        XCTAssertEqual(SidebarDisplayMode.EXPANDED.next(), .COMPACT)
        XCTAssertEqual(SidebarDisplayMode.COMPACT.next(), .HIDDEN)
        XCTAssertEqual(SidebarDisplayMode.HIDDEN.next(), .EXPANDED)
    }

    func testLocalFavoritesPersistenceAndServerMerge() {
        let cfg = JellyfinConfig(serverUrl: "https://media.example.com/", username: "alice", apiKey: "secret-tok", userId: "u1")
        let key = LocalFavoritesStore.accountKey(for: cfg)
        let t1 = JellyfinTrack(id: "t1", title: "Song A", authHeader: "MediaBrowser Token=\"secret-tok\"", isFavorite: false)
        let t2 = JellyfinTrack(id: "t2", title: "Song B", isFavorite: true)

        let afterAdd = LocalFavoritesStore.recordToggle(rawJson: "", accountKey: key, track: t1, favorite: true, syncedToServer: false)
        XCTAssertFalse(afterAdd.json.contains("secret-tok"))
        XCTAssertEqual(afterAdd.bucket.pendingAdd, ["t1"])

        // When server fetch fails, local favorite must NOT be wiped
        let offlineMerge = LocalFavoritesStore.mergeWithServer(
            rawJson: afterAdd.json,
            accountKey: key,
            serverFavorites: [],
            serverFetchSucceeded: false,
            rebuildUrls: { $0 }
        )
        XCTAssertEqual(offlineMerge.mergedTracks.map(\.id), ["t1"])

        // When server fetch succeeds with t2, pendingAdd t1 stays at top
        let onlineMerge = LocalFavoritesStore.mergeWithServer(
            rawJson: afterAdd.json,
            accountKey: key,
            serverFavorites: [t2],
            serverFetchSucceeded: true,
            rebuildUrls: { $0 }
        )
        XCTAssertEqual(onlineMerge.mergedTracks.map(\.id), ["t1", "t2"])
    }

    func testEncryptedBackupCarriesVisualTuningAndDefaultRepo() throws {
        let tuning = StyleVisualTuning(backgroundMode: .RADIAL_GLOW, gradientTintHex: "#06B6D4", gradientIntensity: 0.34, surfaceOpacity: 0.88, cardCornerDp: 18)
        var settings = AppSettings()
        settings.styleVisualTuningJson = tuning.toJsonString()
        settings.githubReleaseRepo = ""

        let encoded = try EncryptedConfigBackup.encrypt(ConfigBackupBundle(settings: settings, servers: []), password: "pass1234")
        let restored = try EncryptedConfigBackup.decrypt(encoded, password: "pass1234")
        XCTAssertEqual(StyleVisualTuning.fromJson(restored.settings.styleVisualTuningJson), tuning.normalized())
        XCTAssertEqual(restored.settings.githubReleaseRepo, AppSettings.defaultGitHubReleaseRepo)
        XCTAssertEqual(MusicLibrarySection.fromStorage("ALL_TRACKS"), .ALBUMS)
    }

    func testJellyfinParentIdFallbackAndFavoriteHtmlRejection() async throws {
        final class MockTransport: HTTPTransport {
            var paths: [String] = []
            func send(_ request: URLRequest) async throws -> HTTPResult {
                let path = request.url?.path ?? ""
                paths.append("\(request.httpMethod ?? "GET") \(path)")
                if path.contains("/UserFavoriteItems/t1") {
                    // Simulate reverse proxy returning HTML 200 login page on first candidate
                    return HTTPResult(data: Data("<html>login</html>".utf8), status: 200, headers: ["Content-Type": "text/html"])
                }
                if path.contains("/Users/u1/FavoriteItems/t1") {
                    return HTTPResult(data: Data("{\"IsFavorite\":true}".utf8), status: 200, headers: ["Content-Type": "application/json"])
                }
                let itemsJson = """
                {"TotalRecordCount":1,"Items":[{"Id":"ep1","Name":"第01集","ParentId":"folder-book-1","Type":"AudioBook","IndexNumber":1,"RunTimeTicks":600000000}]}
                """
                return HTTPResult(data: Data(itemsJson.utf8), status: 200, headers: ["Content-Type": "application/json"])
            }
        }
        let mock = MockTransport()
        let client = JellyfinApiClient(transport: mock)
        let cfg = JellyfinConfig(serverUrl: "https://jf.local", apiKey: "tok", userId: "u1")

        let page = try await client.fetchTracksPaged(cfg, albumId: "folder-book-1", startIndex: 0, limit: 50)
        XCTAssertEqual(page.totalCount, 1)
        XCTAssertEqual(page.items.first?.albumId, "folder-book-1")
        XCTAssertEqual(page.items.first?.indexNumber, 1)

        let ok = try await client.setItemFavorite(cfg, itemId: "t1", favorite: true)
        XCTAssertTrue(ok)
        XCTAssertTrue(mock.paths.contains("POST /Users/u1/FavoriteItems/t1"))
        XCTAssertTrue(mock.paths.contains("POST /UserFavoriteItems/t1"))
    }
}
