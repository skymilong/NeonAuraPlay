import XCTest
@testable import NeonAuraCore

private final class RecordingTransport: HTTPTransport, @unchecked Sendable {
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

final class ExternalSourceFilterAndArtistCountTests: XCTestCase {

    func testParseExternalSearchResponseWithExplicitSourcesAndQualityTags() throws {
        let json = """
        {
          "availableSources": [
            {"key": "subsonic", "label": "OpenSubsonic", "count": 4},
            {"key": "hicn", "label": "HiCN", "count": 2},
            {"key": "musicapi", "label": "MusicAPI", "count": 5}
          ],
          "tracks": [
            {
              "rank": 1,
              "title": "晴天",
              "artist": "周杰伦",
              "album": "叶惠美",
              "source": "opensubsonic",
              "sourceRef": "sub:9981",
              "quality": "FLAC",
              "streamUrl": "/api/v1/stream/sub-9981"
            },
            {
              "rank": 2,
              "title": "晴天",
              "artist": "周杰伦",
              "source": "hicn",
              "source_group": "hicn",
              "quality_label": "Hi-Res",
              "source_ref": "hicn:abc"
            },
            {
              "rank": 3,
              "title": "晴天",
              "artist": "周杰伦",
              "source": "netease",
              "quality": "320k"
            }
          ]
        }
        """
        let response = try ChartBridgeClient.parseExternalSearchResponseJson(
            Data(json.utf8),
            baseUrl: "https://bridge.example.com"
        )

        XCTAssertEqual(response.tracks.count, 3)
        XCTAssertEqual(response.tracks[0].resolvedSourceGroup, "subsonic")
        XCTAssertTrue(response.tracks[0].isSubsonicSource)
        XCTAssertEqual(response.tracks[0].displayQualityTag, "FLAC")
        XCTAssertEqual(response.tracks[0].source, "OpenSubsonic")

        XCTAssertEqual(response.tracks[1].resolvedSourceGroup, "hicn")
        XCTAssertFalse(response.tracks[1].isSubsonicSource)
        XCTAssertEqual(response.tracks[1].displayQualityTag, "Hi-Res")

        XCTAssertEqual(response.tracks[2].resolvedSourceGroup, "musicapi")
        XCTAssertEqual(response.tracks[2].source, "网易云音乐")
        XCTAssertEqual(response.tracks[2].displayQualityTag, "320k")

        // Server omitted "all", so parser prepends it cleanly
        XCTAssertEqual(response.availableSources.map(\.key), ["all", "subsonic", "hicn", "musicapi"])
        XCTAssertEqual(response.availableSources[0].label, "全部")
        XCTAssertEqual(response.availableSources[0].count, 3)
        XCTAssertEqual(response.availableSources[1].count, 4)
    }

    func testDeriveAvailableSourcesFromTracksUsesPreferredOrder() throws {
        let json = """
        {
          "tracks": [
            {"title": "A", "artist": "X", "source": "youtube"},
            {"title": "B", "artist": "X", "source": "qq"},
            {"title": "C", "artist": "X", "sourceRef": "sub:1"},
            {"title": "D", "artist": "X", "source": "bilibili"},
            {"title": "E", "artist": "X", "source": "baidupan"}
          ]
        }
        """
        let response = try ChartBridgeClient.parseExternalSearchResponseJson(
            Data(json.utf8),
            baseUrl: "https://bridge.example.com"
        )
        XCTAssertEqual(
            response.availableSources.map(\.key),
            ["all", "subsonic", "musicapi", "cloud", "bilibili", "youtube"]
        )
        XCTAssertEqual(response.availableSources.first?.count, 5)
    }

    func testSearchExternalTracksResponseSendsSourceFilterAndHighLimit() async throws {
        let transport = RecordingTransport()
        transport.handler = { _ in
            HTTPResult(
                data: Data("{\"tracks\":[{\"title\":\"七里香\",\"artist\":\"周杰伦\",\"source\":\"hicn\",\"quality\":\"FLAC\"}]}".utf8),
                status: 200,
                headers: [:]
            )
        }
        let client = ChartBridgeClient(transport: transport)
        let cfg = ChartBridgeConfig(baseUrl: "https://bridge.example.com", token: "tok")

        _ = try await client.searchExternalTracksResponse(config: cfg, query: "七里香", limit: 50, sourceFilter: "hicn")
        _ = try await client.searchExternalTracksResponse(config: cfg, query: "七里香", limit: 150, sourceFilter: "all")

        XCTAssertEqual(transport.capturedRequests.count, 2)
        let url1 = transport.capturedRequests[0].url?.absoluteString ?? ""
        XCTAssertTrue(url1.contains("limit=50"))
        XCTAssertTrue(url1.contains("source=hicn"))

        let url2 = transport.capturedRequests[1].url?.absoluteString ?? ""
        XCTAssertTrue(url2.contains("limit=100"))
        XCTAssertFalse(url2.contains("source="))
    }

    func testUiStateSourceGroupFiltering() {
        let tracks = [
            MusicChartTrack(rank: 1, title: "T1", artist: "A", source: "OpenSubsonic", sourceGroup: "subsonic", quality: "FLAC"),
            MusicChartTrack(rank: 2, title: "T2", artist: "A", source: "HiCN", sourceGroup: "hicn", quality: "Hi-Res"),
            MusicChartTrack(rank: 3, title: "T3", artist: "A", source: "网易云音乐", sourceGroup: "musicapi")
        ]

        var searchState = MediaSearchUiState(externalTracks: tracks, selectedExternalSourceGroup: "all")
        XCTAssertEqual(searchState.filteredExternalTracks.count, 3)
        searchState.selectedExternalSourceGroup = "hicn"
        XCTAssertEqual(searchState.filteredExternalTracks.map(\.title), ["T2"])

        var replaceState = TrackSourceReplaceUiState(candidates: tracks, selectedSourceGroup: "subsonic")
        XCTAssertEqual(replaceState.filteredCandidates.map(\.title), ["T1"])
        replaceState.selectedSourceGroup = "all"
        XCTAssertEqual(replaceState.filteredCandidates.count, 3)
    }

    func testJellyfinFetchArtistsPagedRequestsCountFieldsAndFallbacks() async throws {
        let transport = RecordingTransport()
        transport.handler = { _ in
            let body = """
            {
              "TotalRecordCount": 4,
              "Items": [
                {"Id": "a1", "Name": "Direct", "AlbumCount": 5, "SongCount": 42},
                {"Id": "a2", "Name": "ItemCountsOnly", "AlbumCount": 0, "SongCount": 0, "ItemCounts": {"AlbumCount": 3, "SongCount": 27}},
                {"Id": "a3", "Name": "RecursiveFallback", "RecursiveItemCount": 18},
                {"Id": "a4", "Name": "ChildFallback", "ChildCount": 9}
              ]
            }
            """
            return HTTPResult(data: Data(body.utf8), status: 200, headers: [:])
        }

        let client = JellyfinApiClient(transport: transport)
        let cfg = JellyfinConfig(serverUrl: "https://jf.example.com", username: "sky", apiKey: "k", userId: "u1")
        let page = try await client.fetchArtistsPaged(cfg, parentId: "lib-1", startIndex: 0, limit: 60)

        let reqUrl = transport.capturedRequests.first?.url?.absoluteString ?? ""
        XCTAssertTrue(reqUrl.contains("Fields="))
        XCTAssertTrue(reqUrl.contains("ItemCounts"))
        XCTAssertTrue(reqUrl.contains("RecursiveItemCount"))
        XCTAssertTrue(reqUrl.contains("ChildCount"))
        XCTAssertTrue(reqUrl.contains("CommunityRating"))
        XCTAssertTrue(reqUrl.contains("SortOrder=Descending"))

        XCTAssertEqual(page.items.count, 4)
        XCTAssertEqual(page.items[0].albumCount, 5)
        XCTAssertEqual(page.items[0].songCount, 42)
        XCTAssertEqual(page.items[1].albumCount, 3)
        XCTAssertEqual(page.items[1].songCount, 27)
        XCTAssertEqual(page.items[2].albumCount, 0)
        XCTAssertEqual(page.items[2].songCount, 18)
        XCTAssertEqual(page.items[3].albumCount, 0)
        XCTAssertEqual(page.items[3].songCount, 9)
    }

    @MainActor
    func testEnrichArtistsWithKnownCountsBackfillsFromCatalogAndPreservesHigherCounts() {
        let incoming = [
            JellyfinArtist(id: "ar-jay", name: "周杰伦", albumCount: 0, songCount: 0),
            JellyfinArtist(id: "ar-fei", name: "费玉清", albumCount: 0, songCount: 0),
            JellyfinArtist(id: "ar-eason", name: "陈奕迅", albumCount: 12, songCount: 120)
        ]
        let existing = [
            JellyfinArtist(id: "ar-eason", name: "陈奕迅", albumCount: 8, songCount: 80)
        ]
        let albums = [
            JellyfinAlbum(id: "al-1", name: "依然范特西", artist: "周杰伦", songCount: 10),
            JellyfinAlbum(id: "al-2", name: "叶惠美", artist: "周杰伦", songCount: 11)
        ]
        let tracks = [
            JellyfinTrack(id: "tr-1", title: "千里之外", artist: "周杰伦 / 费玉清", itemType: "Audio"),
            JellyfinTrack(id: "tr-2", title: "一剪梅", artist: "费玉清", itemType: "Audio")
        ]

        let enriched = NeonAuraStore.enrichArtistsWithKnownCounts(
            incoming: incoming,
            existing: existing,
            albums: albums,
            tracks: tracks
        )

        XCTAssertEqual(enriched[0].albumCount, 2)
        XCTAssertEqual(enriched[0].songCount, 21) // sum of album songCount beats single track count
        XCTAssertEqual(enriched[1].albumCount, 0)
        XCTAssertEqual(enriched[1].songCount, 2)  // counted from split collab + solo track
        XCTAssertEqual(enriched[2].albumCount, 12)
        XCTAssertEqual(enriched[2].songCount, 120)
    }

    @MainActor
    func testMergeExternalTracksDeduplicatesBySourceRefAndUpdatesCounts() {
        let t1 = MusicChartTrack(rank: 1, title: "晴天", artist: "周杰伦", sourceRef: "sub:1", source: "OpenSubsonic", sourceGroup: "subsonic")
        let t2 = MusicChartTrack(rank: 1, title: "晴天", artist: "周杰伦", sourceRef: "sub:1", source: "OpenSubsonic", sourceGroup: "subsonic")
        let t3 = MusicChartTrack(rank: 2, title: "晴天", artist: "周杰伦", sourceRef: "sub:2", source: "OpenSubsonic", sourceGroup: "subsonic")

        let merged = NeonAuraStore.mergeExternalTracks(existing: [t1], incoming: [t2, t3])
        XCTAssertEqual(merged.count, 2)

        let options = [
            ExternalSourceOption(key: "all", label: "全部", count: 1),
            ExternalSourceOption(key: "subsonic", label: "OpenSubsonic", count: 1)
        ]
        let refreshed = NeonAuraStore.refreshSourceOptionCounts(
            options: options,
            tracks: merged,
            updatedGroup: "subsonic"
        )
        XCTAssertEqual(refreshed[0].count, 2)
        XCTAssertEqual(refreshed[1].count, 2)
    }

    func testVersionHistoryIncludesV1020() {
        let history = AppVersionCatalog.buildHistory()
        let names = history.map(\.versionName)
        XCTAssertTrue(names.contains("v1.0.20"))
        XCTAssertTrue(names.contains("v1.0.19"))
    }
}
