import Foundation

public struct DiscoverUiState: Codable, Equatable, Sendable {
    public var searchQuery: String
    public var currentBrowsePath: String
    public var isBrowseMode: Bool
    public var onlyCachedFilter: Bool
    public var isLoading: Bool
    public var items: [RemoteMediaItem]
    public var error: String?
    public init(searchQuery: String = "", currentBrowsePath: String = "/", isBrowseMode: Bool = false, onlyCachedFilter: Bool = false, isLoading: Bool = false, items: [RemoteMediaItem] = [], error: String? = nil) {
        self.searchQuery = searchQuery
        self.currentBrowsePath = currentBrowsePath
        self.isBrowseMode = isBrowseMode
        self.onlyCachedFilter = onlyCachedFilter
        self.isLoading = isLoading
        self.items = items
        self.error = error
    }
    enum CodingKeys: String, CodingKey { case searchQuery, currentBrowsePath, isBrowseMode, onlyCachedFilter, isLoading, items, error }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        searchQuery = try c.decodeIfPresent(String.self, forKey: .searchQuery) ?? ""
        currentBrowsePath = try c.decodeIfPresent(String.self, forKey: .currentBrowsePath) ?? "/"
        isBrowseMode = try c.decodeIfPresent(Bool.self, forKey: .isBrowseMode) ?? false
        onlyCachedFilter = try c.decodeIfPresent(Bool.self, forKey: .onlyCachedFilter) ?? false
        isLoading = try c.decodeIfPresent(Bool.self, forKey: .isLoading) ?? false
        items = try c.decodeIfPresent([RemoteMediaItem].self, forKey: .items) ?? []
        error = try c.decodeIfPresent(String.self, forKey: .error)
    }
}

public struct MusicUiState: Codable, Equatable, Sendable {
    public var searchQuery: String
    public var libraries: [JellyfinLibraryView]
    public var selectedLibraryId: String?
    public var librarySection: MusicLibrarySection
    public var libraryDisplayLayout: MusicLibraryDisplayLayout
    public var playlists: [JellyfinPlaylist]
    public var selectedPlaylist: JellyfinPlaylist?
    public var dailyPicks: [JellyfinTrack]
    public var recentTracks: [JellyfinTrack]
    public var favoriteTracks: [JellyfinTrack]
    public var latestAlbums: [JellyfinAlbum]
    public var artists: [JellyfinArtist]
    public var selectedArtist: JellyfinArtist?
    public var selectedArtistAlbums: [JellyfinAlbum]
    public var albums: [JellyfinAlbum]
    public var selectedAlbum: JellyfinAlbum?
    public var tracks: [JellyfinTrack]
    public var isLoading: Bool
    public var isRefreshingDaily: Bool
    public var error: String?
    public var queue: [JellyfinTrack]
    public var currentIndex: Int
    public var playMode: MusicPlayMode
    public var currentLyrics: [SubtitleCue]
    public var sleepTimerRemainingSec: Int
    public var sleepTimerPresetMinutes: Int
    public var playbackSpeed: Double
    public var testStatus: String?
    public var isTesting: Bool
    public init(searchQuery: String = "", libraries: [JellyfinLibraryView] = [], selectedLibraryId: String? = nil, librarySection: MusicLibrarySection = MusicLibrarySection.ALL_TRACKS, libraryDisplayLayout: MusicLibraryDisplayLayout = MusicLibraryDisplayLayout.GRID, playlists: [JellyfinPlaylist] = [], selectedPlaylist: JellyfinPlaylist? = nil, dailyPicks: [JellyfinTrack] = [], recentTracks: [JellyfinTrack] = [], favoriteTracks: [JellyfinTrack] = [], latestAlbums: [JellyfinAlbum] = [], artists: [JellyfinArtist] = [], selectedArtist: JellyfinArtist? = nil, selectedArtistAlbums: [JellyfinAlbum] = [], albums: [JellyfinAlbum] = [], selectedAlbum: JellyfinAlbum? = nil, tracks: [JellyfinTrack] = [], isLoading: Bool = false, isRefreshingDaily: Bool = false, error: String? = nil, queue: [JellyfinTrack] = [], currentIndex: Int = -1, playMode: MusicPlayMode = MusicPlayMode.LOOP_ALL, currentLyrics: [SubtitleCue] = [], sleepTimerRemainingSec: Int = 0, sleepTimerPresetMinutes: Int = 0, playbackSpeed: Double = 1.0, testStatus: String? = nil, isTesting: Bool = false) {
        self.searchQuery = searchQuery
        self.libraries = libraries
        self.selectedLibraryId = selectedLibraryId
        self.librarySection = librarySection
        self.libraryDisplayLayout = libraryDisplayLayout
        self.playlists = playlists
        self.selectedPlaylist = selectedPlaylist
        self.dailyPicks = dailyPicks
        self.recentTracks = recentTracks
        self.favoriteTracks = favoriteTracks
        self.latestAlbums = latestAlbums
        self.artists = artists
        self.selectedArtist = selectedArtist
        self.selectedArtistAlbums = selectedArtistAlbums
        self.albums = albums
        self.selectedAlbum = selectedAlbum
        self.tracks = tracks
        self.isLoading = isLoading
        self.isRefreshingDaily = isRefreshingDaily
        self.error = error
        self.queue = queue
        self.currentIndex = currentIndex
        self.playMode = playMode
        self.currentLyrics = currentLyrics
        self.sleepTimerRemainingSec = sleepTimerRemainingSec
        self.sleepTimerPresetMinutes = sleepTimerPresetMinutes
        self.playbackSpeed = playbackSpeed
        self.testStatus = testStatus
        self.isTesting = isTesting
    }
    enum CodingKeys: String, CodingKey { case searchQuery, libraries, selectedLibraryId, librarySection, libraryDisplayLayout, playlists, selectedPlaylist, dailyPicks, recentTracks, favoriteTracks, latestAlbums, artists, selectedArtist, selectedArtistAlbums, albums, selectedAlbum, tracks, isLoading, isRefreshingDaily, error, queue, currentIndex, playMode, currentLyrics, sleepTimerRemainingSec, sleepTimerPresetMinutes, playbackSpeed, testStatus, isTesting }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        searchQuery = try c.decodeIfPresent(String.self, forKey: .searchQuery) ?? ""
        libraries = try c.decodeIfPresent([JellyfinLibraryView].self, forKey: .libraries) ?? []
        selectedLibraryId = try c.decodeIfPresent(String.self, forKey: .selectedLibraryId)
        librarySection = try c.decodeIfPresent(MusicLibrarySection.self, forKey: .librarySection) ?? MusicLibrarySection.ALL_TRACKS
        libraryDisplayLayout = try c.decodeIfPresent(MusicLibraryDisplayLayout.self, forKey: .libraryDisplayLayout) ?? MusicLibraryDisplayLayout.GRID
        playlists = try c.decodeIfPresent([JellyfinPlaylist].self, forKey: .playlists) ?? []
        selectedPlaylist = try c.decodeIfPresent(JellyfinPlaylist.self, forKey: .selectedPlaylist)
        dailyPicks = try c.decodeIfPresent([JellyfinTrack].self, forKey: .dailyPicks) ?? []
        recentTracks = try c.decodeIfPresent([JellyfinTrack].self, forKey: .recentTracks) ?? []
        favoriteTracks = try c.decodeIfPresent([JellyfinTrack].self, forKey: .favoriteTracks) ?? []
        latestAlbums = try c.decodeIfPresent([JellyfinAlbum].self, forKey: .latestAlbums) ?? []
        artists = try c.decodeIfPresent([JellyfinArtist].self, forKey: .artists) ?? []
        selectedArtist = try c.decodeIfPresent(JellyfinArtist.self, forKey: .selectedArtist)
        selectedArtistAlbums = try c.decodeIfPresent([JellyfinAlbum].self, forKey: .selectedArtistAlbums) ?? []
        albums = try c.decodeIfPresent([JellyfinAlbum].self, forKey: .albums) ?? []
        selectedAlbum = try c.decodeIfPresent(JellyfinAlbum.self, forKey: .selectedAlbum)
        tracks = try c.decodeIfPresent([JellyfinTrack].self, forKey: .tracks) ?? []
        isLoading = try c.decodeIfPresent(Bool.self, forKey: .isLoading) ?? false
        isRefreshingDaily = try c.decodeIfPresent(Bool.self, forKey: .isRefreshingDaily) ?? false
        error = try c.decodeIfPresent(String.self, forKey: .error)
        queue = try c.decodeIfPresent([JellyfinTrack].self, forKey: .queue) ?? []
        currentIndex = try c.decodeIfPresent(Int.self, forKey: .currentIndex) ?? -1
        playMode = try c.decodeIfPresent(MusicPlayMode.self, forKey: .playMode) ?? MusicPlayMode.LOOP_ALL
        currentLyrics = try c.decodeIfPresent([SubtitleCue].self, forKey: .currentLyrics) ?? []
        sleepTimerRemainingSec = try c.decodeIfPresent(Int.self, forKey: .sleepTimerRemainingSec) ?? 0
        sleepTimerPresetMinutes = try c.decodeIfPresent(Int.self, forKey: .sleepTimerPresetMinutes) ?? 0
        playbackSpeed = try c.decodeIfPresent(Double.self, forKey: .playbackSpeed) ?? 1.0
        testStatus = try c.decodeIfPresent(String.self, forKey: .testStatus)
        isTesting = try c.decodeIfPresent(Bool.self, forKey: .isTesting) ?? false
    }
}

public struct SubtitleSheetState: Codable, Equatable, Sendable {
    public var isOpen: Bool
    public var targetSongId: Int64?
    public var query: String
    public var isSearching: Bool
    public var candidates: [SubtitleCandidate]
    public var statusMessage: String?
    public init(isOpen: Bool = false, targetSongId: Int64? = nil, query: String = "", isSearching: Bool = false, candidates: [SubtitleCandidate] = [], statusMessage: String? = nil) {
        self.isOpen = isOpen
        self.targetSongId = targetSongId
        self.query = query
        self.isSearching = isSearching
        self.candidates = candidates
        self.statusMessage = statusMessage
    }
    enum CodingKeys: String, CodingKey { case isOpen, targetSongId, query, isSearching, candidates, statusMessage }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        isOpen = try c.decodeIfPresent(Bool.self, forKey: .isOpen) ?? false
        targetSongId = try c.decodeIfPresent(Int64.self, forKey: .targetSongId)
        query = try c.decodeIfPresent(String.self, forKey: .query) ?? ""
        isSearching = try c.decodeIfPresent(Bool.self, forKey: .isSearching) ?? false
        candidates = try c.decodeIfPresent([SubtitleCandidate].self, forKey: .candidates) ?? []
        statusMessage = try c.decodeIfPresent(String.self, forKey: .statusMessage)
    }
}

