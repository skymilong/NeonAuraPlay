import XCTest
@testable import NeonAuraCore

final class V121MediaSortAndRatingTests: XCTestCase {

    @MainActor
    private func makeTestStore() throws -> NeonAuraStore {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("neonaura-v121-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock {
            try? FileManager.default.removeItem(at: dir)
        }
        return try NeonAuraStore(rootDirectory: dir, playerEngine: MockMediaPlayerEngine())
    }

    // MARK: - MediaListSorter.formatRatingBadge

    func testFormatRatingBadgeHandlesValidAndInvalidValues() {
        XCTAssertNil(MediaListSorter.formatRatingBadge(nil))
        XCTAssertNil(MediaListSorter.formatRatingBadge(0))
        XCTAssertNil(MediaListSorter.formatRatingBadge(-2.5))
        XCTAssertNil(MediaListSorter.formatRatingBadge(.nan))
        XCTAssertNil(MediaListSorter.formatRatingBadge(.infinity))
        XCTAssertEqual(MediaListSorter.formatRatingBadge(8.0), "8.0")
        XCTAssertEqual(MediaListSorter.formatRatingBadge(9.26), "9.3")
    }

    // MARK: - Track Sorting

    func testSortTracksByRatingPlacesHigherRatingsFirstAndUnratedLast() {
        let t1 = JellyfinTrack(id: "1", title: "晴天", artist: "周杰伦", album: "叶惠美", indexNumber: 3, communityRating: 9.2)
        let t2 = JellyfinTrack(id: "2", title: "七里香", artist: "周杰伦", album: "七里香", indexNumber: 1, communityRating: 9.8)
        let t3 = JellyfinTrack(id: "3", title: "夜曲", artist: "周杰伦", album: "十一月的萧邦", indexNumber: 2, communityRating: nil)
        let t4 = JellyfinTrack(id: "4", title: "安静", artist: "周杰伦", album: "范特西", indexNumber: 4, communityRating: nil)

        let sorted = MediaListSorter.sortTracks([t1, t2, t3, t4], option: .RATING, preferTrackIndexFallback: false)
        XCTAssertEqual(sorted.map(\.id), ["2", "1", "4", "3"])
    }

    func testSortTracksByNameUsesChinesePinyinAndEnglishCollation() {
        let tracks = [
            JellyfinTrack(id: "z", title: "周杰伦", artist: "A", album: ""),
            JellyfinTrack(id: "a", title: "安静", artist: "A", album: ""),
            JellyfinTrack(id: "b", title: "Bravo", artist: "A", album: ""),
            JellyfinTrack(id: "c", title: "alpha", artist: "A", album: "")
        ]
        let sorted = MediaListSorter.sortTracks(tracks, option: .NAME)
        let ids = sorted.map(\.id)
        // alpha < Bravo and 安静 (anjing) < 周杰伦 (zhoujielun)
        XCTAssertLessThan(ids.firstIndex(of: "c")!, ids.firstIndex(of: "b")!)
        XCTAssertLessThan(ids.firstIndex(of: "a")!, ids.firstIndex(of: "z")!)
    }

    func testSortTracksByDefaultOrderRespectsDiscAndTrackIndex() {
        let d2t1 = JellyfinTrack(id: "d2t1", title: "Z", artist: "A", album: "X", indexNumber: 1, parentIndexNumber: 2)
        let d1t5 = JellyfinTrack(id: "d1t5", title: "A", artist: "A", album: "X", indexNumber: 5, parentIndexNumber: 1)
        let d1t2 = JellyfinTrack(id: "d1t2", title: "M", artist: "A", album: "X", indexNumber: 2, parentIndexNumber: 1)
        let sorted = MediaListSorter.sortTracks([d2t1, d1t5, d1t2], option: .DEFAULT_ORDER, preferTrackIndexFallback: true)
        XCTAssertEqual(sorted.map(\.id), ["d1t2", "d1t5", "d2t1"])
    }

    // MARK: - Album & Artist Sorting

    func testSortAlbumsByRatingFallsBackToYearDescending() {
        let a1 = JellyfinAlbum(id: "1", name: "Old High", artist: "A", year: 2001, communityRating: 9.5)
        let a2 = JellyfinAlbum(id: "2", name: "New Unrated", artist: "A", year: 2024, communityRating: nil)
        let a3 = JellyfinAlbum(id: "3", name: "Mid Unrated", artist: "A", year: 2015, communityRating: nil)

        let sorted = MediaListSorter.sortAlbums([a3, a2, a1], option: .RATING)
        XCTAssertEqual(sorted.map(\.id), ["1", "2", "3"])
    }

    func testSortArtistsByRatingAndName() {
        let x = JellyfinArtist(id: "1", name: "陈奕迅", communityRating: 8.5)
        let y = JellyfinArtist(id: "2", name: "周杰伦", communityRating: 9.6)
        let z = JellyfinArtist(id: "3", name: "王菲", communityRating: nil)

        XCTAssertEqual(MediaListSorter.sortArtists([x, z, y], option: .RATING).map(\.id), ["2", "1", "3"])
        XCTAssertEqual(MediaListSorter.sortArtists([y, z, x], option: .NAME).map(\.id), ["1", "3", "2"])
    }

    // MARK: - JellyfinApiClient Rating Parsing & Query Params

    func testParseItemRatingUsesCommunityRatingWithCriticFallback() {
        XCTAssertEqual(JellyfinApiClient.parseItemRating(["CommunityRating": 8.7]), 8.7)
        XCTAssertEqual(JellyfinApiClient.parseItemRating(["CriticRating": 92]), 92.0)
        XCTAssertEqual(JellyfinApiClient.parseItemRating(["CommunityRating": 0, "CriticRating": 80]), 80.0)
        XCTAssertNil(JellyfinApiClient.parseItemRating(["CommunityRating": -1]))
        XCTAssertNil(JellyfinApiClient.parseItemRating([:]))
    }

    func testParseArtistRowIncludesCommunityRating() {
        let row: [String: Any] = [
            "Id": "art-1",
            "Name": "林俊杰",
            "AlbumCount": 14,
            "SongCount": 180,
            "CommunityRating": 9.1
        ]
        let parsed = JellyfinApiClient.parseArtistRow(row, imageUrl: "https://example.com/art-1")
        XCTAssertEqual(parsed.communityRating, 9.1)
        XCTAssertEqual(parsed.albumCount, 14)
        XCTAssertEqual(parsed.songCount, 180)
    }

    func testFavoriteFetchRequestsRequestCommunityRatingSortedByRating() {
        let requests = JellyfinApiClient.buildFavoriteFetchRequests(userId: "u1")
        XCTAssertFalse(requests.isEmpty)
        for req in requests {
            XCTAssertTrue((req.query["Fields"] ?? "").contains("CommunityRating"))
            XCTAssertEqual(req.query["SortBy"], "CommunityRating,SortName")
            XCTAssertEqual(req.query["SortOrder"], "Descending")
        }
    }

    // MARK: - Cache Key Sort Isolation

    func testMediaCacheKeysIsolateBySortKey() {
        let kRating = MediaCacheKeys.artistKey(accountScope: "s|u", artistId: "a1", sortKey: MediaListSortOption.RATING.rawValue)
        let kName = MediaCacheKeys.artistKey(accountScope: "s|u", artistId: "a1", sortKey: MediaListSortOption.NAME.rawValue)
        XCTAssertNotEqual(kRating, kName)

        let aRating = MediaCacheKeys.albumKey(accountScope: "s|u", albumId: "alb1", sortKey: MediaListSortOption.RATING.rawValue)
        let aDefault = MediaCacheKeys.albumKey(accountScope: "s|u", albumId: "alb1", sortKey: MediaListSortOption.DEFAULT_ORDER.rawValue)
        XCTAssertNotEqual(aRating, aDefault)
    }

    // MARK: - Offline Codable Persistence & Backward Compatibility

    func testOfflineCatalogAndMusicUiStateRoundTripRatingAndSortFields() throws {
        let track = JellyfinTrack(id: "t1", title: "稻香", artist: "周杰伦", album: "魔杰座", communityRating: 9.4)
        let album = JellyfinAlbum(id: "alb1", name: "魔杰座", artist: "周杰伦", year: 2008, communityRating: 9.1)
        let artist = JellyfinArtist(id: "art1", name: "周杰伦", albumCount: 15, songCount: 200, communityRating: 9.7)

        let encodedTrack = try JSONEncoder().encode(track)
        let decodedTrack = try JSONDecoder().decode(JellyfinTrack.self, from: encodedTrack)
        XCTAssertEqual(decodedTrack.communityRating, 9.4)

        let encodedAlbum = try JSONEncoder().encode(album)
        let decodedAlbum = try JSONDecoder().decode(JellyfinAlbum.self, from: encodedAlbum)
        XCTAssertEqual(decodedAlbum.communityRating, 9.1)

        let encodedArtist = try JSONEncoder().encode(artist)
        let decodedArtist = try JSONDecoder().decode(JellyfinArtist.self, from: encodedArtist)
        XCTAssertEqual(decodedArtist.communityRating, 9.7)

        // Legacy payload without communityRating or sort fields decodes cleanly
        let legacyStateJson = "{}".data(using: .utf8)!
        let decodedState = try JSONDecoder().decode(MusicUiState.self, from: legacyStateJson)
        XCTAssertEqual(decodedState.collectionTrackSort, .RATING)
        XCTAssertEqual(decodedState.artistAlbumSort, .RATING)
        XCTAssertEqual(decodedState.libraryAlbumSort, .RATING)
        XCTAssertEqual(decodedState.libraryArtistSort, .RATING)
        XCTAssertEqual(decodedState.favoriteTrackSort, .RATING)
    }

    // MARK: - Store Sort State & Playlist Original Order Restore

    @MainActor
    func testPlaylistDefaultOrderRestoresOriginalServerOrderAfterSortingByRating() throws {
        let store = try makeTestStore()
        let t1 = JellyfinTrack(id: "t1", title: "Alpha", artist: "A", album: "", communityRating: 7.0)
        let t2 = JellyfinTrack(id: "t2", title: "Beta", artist: "A", album: "", communityRating: 9.8)
        let t3 = JellyfinTrack(id: "t3", title: "Gamma", artist: "A", album: "", communityRating: 8.5)

        store.music.selectedPlaylist = JellyfinPlaylist(id: "pl-1", name: "Roadtrip", songCount: 3)
        store.recordPlaylistOriginalOrder([t1, t2, t3])
        store.music.collectionTrackSort = .DEFAULT_ORDER
        store.music.collectionTracks = [t1, t2, t3]

        store.setCollectionTrackSort(.RATING)
        XCTAssertEqual(store.music.collectionTrackSort, .RATING)
        XCTAssertEqual(store.music.collectionTracks.map(\.id), ["t2", "t3", "t1"])

        store.setCollectionTrackSort(.DEFAULT_ORDER)
        XCTAssertEqual(store.music.collectionTrackSort, .DEFAULT_ORDER)
        XCTAssertEqual(store.music.collectionTracks.map(\.id), ["t1", "t2", "t3"])
    }

    @MainActor
    func testFavoriteTrackSortReordersFavoritesLocally() throws {
        let store = try makeTestStore()
        let t1 = JellyfinTrack(id: "1", title: "Zebra", artist: "A", album: "", communityRating: 9.5)
        let t2 = JellyfinTrack(id: "2", title: "Apple", artist: "A", album: "", communityRating: 7.0)
        store.music.favoriteTrackSort = .RATING
        store.music.favoriteTracks = [t1, t2]

        store.setFavoriteTrackSort(.NAME)
        XCTAssertEqual(store.music.favoriteTrackSort, .NAME)
        XCTAssertEqual(store.music.favoriteTracks.map(\.id), ["2", "1"])

        store.setFavoriteTrackSort(.RATING)
        XCTAssertEqual(store.music.favoriteTrackSort, .RATING)
        XCTAssertEqual(store.music.favoriteTracks.map(\.id), ["1", "2"])
    }

    // MARK: - Version History & Metadata

    func testVersionHistoryIncludesV1021AsLatest() {
        let history = AppVersionCatalog.buildHistory()
        XCTAssertEqual(history.first?.versionName, "v1.0.21")
        XCTAssertEqual(history.dropFirst().first?.versionName, "v1.0.20")
        XCTAssertEqual(AppSettings.defaultAppVersion, "1.0.21")
    }
}
