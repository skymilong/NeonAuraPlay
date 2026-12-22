import Foundation
import XCTest
@testable import NeonAuraCore

final class V114ToV117Tests: XCTestCase {

    func testSplitJellyfinMetadataValuesAndPodcastSubGenres() {
        let split = JellyfinMetadataParser.splitMetadataValues([
            "英语播客;podcast",
            "新闻播客；Podcast",
            "科技, 财经 / 英语播客"
        ])
        XCTAssertEqual(split, ["英语播客", "podcast", "新闻播客", "科技", "财经"])

        let album = JellyfinAlbum(
            id: "pod-1",
            name: "Daily English News",
            artist: "AI Host",
            genres: ["英语播客;podcast", "新闻播客;Podcast"],
            tags: ["podcast"]
        )
        XCTAssertTrue(album.isPodcast)
        XCTAssertEqual(album.podcastSubGenres, ["英语播客", "新闻播客"])

        let nonPodcast = JellyfinAlbum(
            id: "book-1",
            name: "三体",
            artist: "刘慈欣",
            genres: ["科幻", "长篇小说"],
            tags: ["audiobook"]
        )
        XCTAssertFalse(nonPodcast.isPodcast)
        XCTAssertEqual(nonPodcast.podcastSubGenres, ["科幻", "长篇小说"])
    }

    func testTrackIsPodcastDetectionAndCodableBackwardsCompatibility() throws {
        let legacyJson = """
        {"id":"t1","title":"旧缓存曲目","artist":"歌手","album":"专辑","durationMs":120000,"streamUrl":"https://ex.com/a.mp3"}
        """.data(using: .utf8)!
        let decoded = try JSONDecoder().decode(JellyfinTrack.self, from: legacyJson)
        XCTAssertEqual(decoded.genres, [])
        XCTAssertEqual(decoded.tags, [])
        XCTAssertFalse(decoded.isPodcast)

        let podTrack = JellyfinTrack(
            id: "p1",
            title: "EP01",
            genres: ["科技播客;podcast"],
            tags: []
        )
        XCTAssertTrue(podTrack.isPodcast)

        let encoded = try JSONEncoder().encode(podTrack)
        let roundTripped = try JSONDecoder().decode(JellyfinTrack.self, from: encoded)
        XCTAssertEqual(roundTripped.genres, ["科技播客;podcast"])
        XCTAssertTrue(roundTripped.isPodcast)
    }

    func testExtractArtistCandidatesSplitsCollaborationsAndPreservesKnownArtists() {
        XCTAssertEqual(
            JellyfinMetadataParser.extractArtistCandidates(
                rawArtist: "周杰伦 / 费玉清",
                knownArtistNames: []
            ),
            ["周杰伦", "费玉清"]
        )
        XCTAssertEqual(
            JellyfinMetadataParser.extractArtistCandidates(
                rawArtist: "Taylor Swift feat. Post Malone",
                knownArtistNames: []
            ),
            ["Taylor Swift", "Post Malone"]
        )
        XCTAssertEqual(
            JellyfinMetadataParser.extractArtistCandidates(
                rawArtist: "AC/DC",
                knownArtistNames: ["AC/DC", "Queen"]
            ),
            ["AC/DC"]
        )
        XCTAssertEqual(
            JellyfinMetadataParser.extractArtistCandidates(
                rawArtist: "林俊杰、蔡卓妍；林俊杰",
                knownArtistNames: []
            ),
            ["林俊杰", "蔡卓妍"]
        )
    }

    func testAppTabPodcastsStorageRoundTrip() throws {
        XCTAssertEqual(AppTab.fromStorage("PODCASTS"), .PODCASTS)
        XCTAssertEqual(AppTab.fromStorage("podcasts"), .PODCASTS)
        let data = try JSONEncoder().encode(AppTab.PODCASTS)
        let decoded = try JSONDecoder().decode(AppTab.self, from: data)
        XCTAssertEqual(decoded, .PODCASTS)
    }

    func testAppVersionCatalogReflectsV1017() {
        XCTAssertEqual(AppSettings.defaultAppVersion, "1.0.17")
        let history = AppVersionCatalog.buildHistory(currentVersionName: AppSettings.defaultAppVersion)
        XCTAssertEqual(history.first?.versionName, "v1.0.17")
        XCTAssertTrue(history.contains(where: { $0.versionName == "v1.0.16" }))
        XCTAssertTrue(history.contains(where: { $0.versionName == "v1.0.15" }))
        XCTAssertTrue(history.contains(where: { $0.versionName == "v1.0.14" }))
    }

    func testOfflineMusicCatalogStorePreservesAlbumAndTrackGenresAndTags() throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("v114-catalog-\(UUID().uuidString)")
        defer { try? FileManager.default.removeItem(at: dir) }

        let store = OfflineMusicCatalogStore(rootDirectory: dir)
        let podAlbum = JellyfinAlbum(
            id: "pod-42",
            name: "AI 每日简报",
            artist: "主播",
            songCount: 12,
            genres: ["科技播客", "新闻播客"],
            tags: ["podcast"]
        )
        let epTrack = JellyfinTrack(
            id: "ep-1",
            title: "2026-12-22 简报",
            artist: "主播",
            album: "AI 每日简报",
            albumId: "pod-42",
            hasLyrics: true,
            itemType: "AudioBook",
            genres: ["科技播客"],
            tags: ["podcast"]
        )
        let snapshot = OfflineMusicCatalogSnapshot(
            serverKey: "acct-1",
            savedAtMs: 1_760_000_000_000,
            selectedLibraryId: "lib-ab",
            recentTracks: [epTrack],
            albums: [podAlbum]
        )
        store.saveSnapshot(snapshot)
        let loaded = store.loadSnapshot(expectedServerKey: "acct-1")
        XCTAssertEqual(loaded?.albums.first?.isPodcast, true)
        XCTAssertEqual(loaded?.albums.first?.podcastSubGenres, ["科技播客", "新闻播客"])
        XCTAssertEqual(loaded?.recentTracks.first?.isPodcast, true)
        XCTAssertEqual(loaded?.recentTracks.first?.hasLyrics, true)
    }
}
