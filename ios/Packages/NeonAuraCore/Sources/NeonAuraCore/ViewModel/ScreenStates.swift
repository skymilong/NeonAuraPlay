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
    public var artistsTotalCount: Int
    public var hasMoreArtists: Bool
    public var isLoadingMoreArtists: Bool
    public var selectedArtist: JellyfinArtist?
    public var selectedArtistAlbums: [JellyfinAlbum]
    public var albums: [JellyfinAlbum]
    public var albumsTotalCount: Int
    public var hasMoreAlbums: Bool
    public var isLoadingMoreAlbums: Bool
    public var selectedAlbum: JellyfinAlbum?
    public var tracks: [JellyfinTrack]
    public var tracksTotalCount: Int
    public var hasMoreTracks: Bool
    public var isLoadingMoreTracks: Bool
    public var activeCollectionKey: String?
    public var collectionTracks: [JellyfinTrack]
    public var collectionTracksTotalCount: Int
    public var hasMoreCollectionTracks: Bool
    public var isLoadingCollection: Bool
    public var isLoadingMoreCollectionTracks: Bool
    public var detailSearchQuery: String
    public var collectionTrackSort: MediaListSortOption
    public var artistAlbumSort: MediaListSortOption
    public var libraryAlbumSort: MediaListSortOption
    public var libraryArtistSort: MediaListSortOption
    public var favoriteTrackSort: MediaListSortOption
    public var isLoading: Bool
    public var isRefreshingDaily: Bool
    public var error: String?
    public var queue: [JellyfinTrack]
    public var currentIndex: Int
    public var playMode: MusicPlayMode
    public var audiobookQueueWindow: AudiobookQueueWindow?
    public var currentLyrics: [SubtitleCue]
    public var sleepTimerRemainingSec: Int
    public var sleepTimerPresetMinutes: Int
    public var playbackSpeed: Double
    public var testStatus: String?
    public var isTesting: Bool
    public var connectionStatus: HomeConnectionStatus
    public var lastSyncAtMs: Int64
    public var isOfflineFallback: Bool

    public init(
        searchQuery: String = "",
        libraries: [JellyfinLibraryView] = [],
        selectedLibraryId: String? = nil,
        librarySection: MusicLibrarySection = .ALBUMS,
        libraryDisplayLayout: MusicLibraryDisplayLayout = .GRID,
        playlists: [JellyfinPlaylist] = [],
        selectedPlaylist: JellyfinPlaylist? = nil,
        dailyPicks: [JellyfinTrack] = [],
        recentTracks: [JellyfinTrack] = [],
        favoriteTracks: [JellyfinTrack] = [],
        latestAlbums: [JellyfinAlbum] = [],
        artists: [JellyfinArtist] = [],
        artistsTotalCount: Int = 0,
        hasMoreArtists: Bool = false,
        isLoadingMoreArtists: Bool = false,
        selectedArtist: JellyfinArtist? = nil,
        selectedArtistAlbums: [JellyfinAlbum] = [],
        albums: [JellyfinAlbum] = [],
        albumsTotalCount: Int = 0,
        hasMoreAlbums: Bool = false,
        isLoadingMoreAlbums: Bool = false,
        selectedAlbum: JellyfinAlbum? = nil,
        tracks: [JellyfinTrack] = [],
        tracksTotalCount: Int = 0,
        hasMoreTracks: Bool = false,
        isLoadingMoreTracks: Bool = false,
        activeCollectionKey: String? = nil,
        collectionTracks: [JellyfinTrack] = [],
        collectionTracksTotalCount: Int = 0,
        hasMoreCollectionTracks: Bool = false,
        isLoadingCollection: Bool = false,
        isLoadingMoreCollectionTracks: Bool = false,
        detailSearchQuery: String = "",
        collectionTrackSort: MediaListSortOption = .RATING,
        artistAlbumSort: MediaListSortOption = .RATING,
        libraryAlbumSort: MediaListSortOption = .RATING,
        libraryArtistSort: MediaListSortOption = .RATING,
        favoriteTrackSort: MediaListSortOption = .RATING,
        isLoading: Bool = false,
        isRefreshingDaily: Bool = false,
        error: String? = nil,
        queue: [JellyfinTrack] = [],
        currentIndex: Int = -1,
        playMode: MusicPlayMode = .LOOP_ALL,
        audiobookQueueWindow: AudiobookQueueWindow? = nil,
        currentLyrics: [SubtitleCue] = [],
        sleepTimerRemainingSec: Int = 0,
        sleepTimerPresetMinutes: Int = 0,
        playbackSpeed: Double = 1.0,
        testStatus: String? = nil,
        isTesting: Bool = false,
        connectionStatus: HomeConnectionStatus = .IDLE,
        lastSyncAtMs: Int64 = 0,
        isOfflineFallback: Bool = false
    ) {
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
        self.artistsTotalCount = artistsTotalCount
        self.hasMoreArtists = hasMoreArtists
        self.isLoadingMoreArtists = isLoadingMoreArtists
        self.selectedArtist = selectedArtist
        self.selectedArtistAlbums = selectedArtistAlbums
        self.albums = albums
        self.albumsTotalCount = albumsTotalCount
        self.hasMoreAlbums = hasMoreAlbums
        self.isLoadingMoreAlbums = isLoadingMoreAlbums
        self.selectedAlbum = selectedAlbum
        self.tracks = tracks
        self.tracksTotalCount = tracksTotalCount
        self.hasMoreTracks = hasMoreTracks
        self.isLoadingMoreTracks = isLoadingMoreTracks
        self.activeCollectionKey = activeCollectionKey
        self.collectionTracks = collectionTracks
        self.collectionTracksTotalCount = collectionTracksTotalCount
        self.hasMoreCollectionTracks = hasMoreCollectionTracks
        self.isLoadingCollection = isLoadingCollection
        self.isLoadingMoreCollectionTracks = isLoadingMoreCollectionTracks
        self.detailSearchQuery = detailSearchQuery
        self.collectionTrackSort = collectionTrackSort
        self.artistAlbumSort = artistAlbumSort
        self.libraryAlbumSort = libraryAlbumSort
        self.libraryArtistSort = libraryArtistSort
        self.favoriteTrackSort = favoriteTrackSort
        self.isLoading = isLoading
        self.isRefreshingDaily = isRefreshingDaily
        self.error = error
        self.queue = queue
        self.currentIndex = currentIndex
        self.playMode = playMode
        self.audiobookQueueWindow = audiobookQueueWindow
        self.currentLyrics = currentLyrics
        self.sleepTimerRemainingSec = sleepTimerRemainingSec
        self.sleepTimerPresetMinutes = sleepTimerPresetMinutes
        self.playbackSpeed = playbackSpeed
        self.testStatus = testStatus
        self.isTesting = isTesting
        self.connectionStatus = connectionStatus
        self.lastSyncAtMs = lastSyncAtMs
        self.isOfflineFallback = isOfflineFallback
    }

    enum CodingKeys: String, CodingKey {
        case searchQuery, libraries, selectedLibraryId, librarySection, libraryDisplayLayout
        case playlists, selectedPlaylist, dailyPicks, recentTracks, favoriteTracks, latestAlbums
        case artists, artistsTotalCount, hasMoreArtists, isLoadingMoreArtists, selectedArtist, selectedArtistAlbums
        case albums, albumsTotalCount, hasMoreAlbums, isLoadingMoreAlbums, selectedAlbum
        case tracks, tracksTotalCount, hasMoreTracks, isLoadingMoreTracks
        case activeCollectionKey, collectionTracks, collectionTracksTotalCount, hasMoreCollectionTracks
        case isLoadingCollection, isLoadingMoreCollectionTracks
        case detailSearchQuery, collectionTrackSort, artistAlbumSort, libraryAlbumSort, libraryArtistSort, favoriteTrackSort
        case isLoading, isRefreshingDaily, error, queue, currentIndex, playMode
        case audiobookQueueWindow, currentLyrics, sleepTimerRemainingSec, sleepTimerPresetMinutes
        case playbackSpeed, testStatus, isTesting, connectionStatus, lastSyncAtMs, isOfflineFallback
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.init(
            searchQuery: try c.decodeIfPresent(String.self, forKey: .searchQuery) ?? "",
            libraries: try c.decodeIfPresent([JellyfinLibraryView].self, forKey: .libraries) ?? [],
            selectedLibraryId: try c.decodeIfPresent(String.self, forKey: .selectedLibraryId),
            librarySection: try c.decodeIfPresent(MusicLibrarySection.self, forKey: .librarySection) ?? .ALBUMS,
            libraryDisplayLayout: try c.decodeIfPresent(MusicLibraryDisplayLayout.self, forKey: .libraryDisplayLayout) ?? .GRID,
            playlists: try c.decodeIfPresent([JellyfinPlaylist].self, forKey: .playlists) ?? [],
            selectedPlaylist: try c.decodeIfPresent(JellyfinPlaylist.self, forKey: .selectedPlaylist),
            dailyPicks: try c.decodeIfPresent([JellyfinTrack].self, forKey: .dailyPicks) ?? [],
            recentTracks: try c.decodeIfPresent([JellyfinTrack].self, forKey: .recentTracks) ?? [],
            favoriteTracks: try c.decodeIfPresent([JellyfinTrack].self, forKey: .favoriteTracks) ?? [],
            latestAlbums: try c.decodeIfPresent([JellyfinAlbum].self, forKey: .latestAlbums) ?? [],
            artists: try c.decodeIfPresent([JellyfinArtist].self, forKey: .artists) ?? [],
            artistsTotalCount: try c.decodeIfPresent(Int.self, forKey: .artistsTotalCount) ?? 0,
            hasMoreArtists: try c.decodeIfPresent(Bool.self, forKey: .hasMoreArtists) ?? false,
            isLoadingMoreArtists: try c.decodeIfPresent(Bool.self, forKey: .isLoadingMoreArtists) ?? false,
            selectedArtist: try c.decodeIfPresent(JellyfinArtist.self, forKey: .selectedArtist),
            selectedArtistAlbums: try c.decodeIfPresent([JellyfinAlbum].self, forKey: .selectedArtistAlbums) ?? [],
            albums: try c.decodeIfPresent([JellyfinAlbum].self, forKey: .albums) ?? [],
            albumsTotalCount: try c.decodeIfPresent(Int.self, forKey: .albumsTotalCount) ?? 0,
            hasMoreAlbums: try c.decodeIfPresent(Bool.self, forKey: .hasMoreAlbums) ?? false,
            isLoadingMoreAlbums: try c.decodeIfPresent(Bool.self, forKey: .isLoadingMoreAlbums) ?? false,
            selectedAlbum: try c.decodeIfPresent(JellyfinAlbum.self, forKey: .selectedAlbum),
            tracks: try c.decodeIfPresent([JellyfinTrack].self, forKey: .tracks) ?? [],
            tracksTotalCount: try c.decodeIfPresent(Int.self, forKey: .tracksTotalCount) ?? 0,
            hasMoreTracks: try c.decodeIfPresent(Bool.self, forKey: .hasMoreTracks) ?? false,
            isLoadingMoreTracks: try c.decodeIfPresent(Bool.self, forKey: .isLoadingMoreTracks) ?? false,
            activeCollectionKey: try c.decodeIfPresent(String.self, forKey: .activeCollectionKey),
            collectionTracks: try c.decodeIfPresent([JellyfinTrack].self, forKey: .collectionTracks) ?? [],
            collectionTracksTotalCount: try c.decodeIfPresent(Int.self, forKey: .collectionTracksTotalCount) ?? 0,
            hasMoreCollectionTracks: try c.decodeIfPresent(Bool.self, forKey: .hasMoreCollectionTracks) ?? false,
            isLoadingCollection: try c.decodeIfPresent(Bool.self, forKey: .isLoadingCollection) ?? false,
            isLoadingMoreCollectionTracks: try c.decodeIfPresent(Bool.self, forKey: .isLoadingMoreCollectionTracks) ?? false,
            detailSearchQuery: try c.decodeIfPresent(String.self, forKey: .detailSearchQuery) ?? "",
            collectionTrackSort: try c.decodeIfPresent(MediaListSortOption.self, forKey: .collectionTrackSort) ?? .RATING,
            artistAlbumSort: try c.decodeIfPresent(MediaListSortOption.self, forKey: .artistAlbumSort) ?? .RATING,
            libraryAlbumSort: try c.decodeIfPresent(MediaListSortOption.self, forKey: .libraryAlbumSort) ?? .RATING,
            libraryArtistSort: try c.decodeIfPresent(MediaListSortOption.self, forKey: .libraryArtistSort) ?? .RATING,
            favoriteTrackSort: try c.decodeIfPresent(MediaListSortOption.self, forKey: .favoriteTrackSort) ?? .RATING,
            isLoading: try c.decodeIfPresent(Bool.self, forKey: .isLoading) ?? false,
            isRefreshingDaily: try c.decodeIfPresent(Bool.self, forKey: .isRefreshingDaily) ?? false,
            error: try c.decodeIfPresent(String.self, forKey: .error),
            queue: try c.decodeIfPresent([JellyfinTrack].self, forKey: .queue) ?? [],
            currentIndex: try c.decodeIfPresent(Int.self, forKey: .currentIndex) ?? -1,
            playMode: try c.decodeIfPresent(MusicPlayMode.self, forKey: .playMode) ?? .LOOP_ALL,
            audiobookQueueWindow: try c.decodeIfPresent(AudiobookQueueWindow.self, forKey: .audiobookQueueWindow),
            currentLyrics: try c.decodeIfPresent([SubtitleCue].self, forKey: .currentLyrics) ?? [],
            sleepTimerRemainingSec: try c.decodeIfPresent(Int.self, forKey: .sleepTimerRemainingSec) ?? 0,
            sleepTimerPresetMinutes: try c.decodeIfPresent(Int.self, forKey: .sleepTimerPresetMinutes) ?? 0,
            playbackSpeed: try c.decodeIfPresent(Double.self, forKey: .playbackSpeed) ?? 1.0,
            testStatus: try c.decodeIfPresent(String.self, forKey: .testStatus),
            isTesting: try c.decodeIfPresent(Bool.self, forKey: .isTesting) ?? false,
            connectionStatus: try c.decodeIfPresent(HomeConnectionStatus.self, forKey: .connectionStatus) ?? .IDLE,
            lastSyncAtMs: try c.decodeIfPresent(Int64.self, forKey: .lastSyncAtMs) ?? 0,
            isOfflineFallback: try c.decodeIfPresent(Bool.self, forKey: .isOfflineFallback) ?? false
        )
    }
}

public struct AudiobookDetailState: Equatable, Sendable {
    public var album: JellyfinAlbum?
    public var totalEpisodes: Int
    public var sortAscending: Bool
    public var selectedSegmentIndex: Int
    public var segments: [AudiobookEpisodeSegment]
    public var segmentTracks: [JellyfinTrack]
    public var isLoadingSegment: Bool
    public var isSearchOpen: Bool
    public var searchQuery: String
    public var searchResults: [JellyfinTrack]
    public var isSearching: Bool
    public var error: String?

    public init(
        album: JellyfinAlbum? = nil,
        totalEpisodes: Int = 0,
        sortAscending: Bool = true,
        selectedSegmentIndex: Int = 0,
        segments: [AudiobookEpisodeSegment] = [],
        segmentTracks: [JellyfinTrack] = [],
        isLoadingSegment: Bool = false,
        isSearchOpen: Bool = false,
        searchQuery: String = "",
        searchResults: [JellyfinTrack] = [],
        isSearching: Bool = false,
        error: String? = nil
    ) {
        self.album = album
        self.totalEpisodes = totalEpisodes
        self.sortAscending = sortAscending
        self.selectedSegmentIndex = selectedSegmentIndex
        self.segments = segments
        self.segmentTracks = segmentTracks
        self.isLoadingSegment = isLoadingSegment
        self.isSearchOpen = isSearchOpen
        self.searchQuery = searchQuery
        self.searchResults = searchResults
        self.isSearching = isSearching
        self.error = error
    }

    public var activeSegment: AudiobookEpisodeSegment? {
        segments.indices.contains(selectedSegmentIndex) ? segments[selectedSegmentIndex] : segments.first
    }
}

public struct MediaSearchUiState: Equatable, Sendable {
    public var isOpen: Bool
    public var query: String
    public var phase: MusicSearchPhase
    public var suggestions: [MusicSearchSuggestion]
    public var isLoadingSuggestions: Bool
    public var isSearching: Bool
    public var searchAllLibraries: Bool
    public var musicTab: MusicSearchTab
    public var videoTab: VideoSearchTab
    public var useGridLayout: Bool
    public var musicTracks: [JellyfinTrack]
    public var musicTracksTotalCount: Int
    public var hasMoreMusicTracks: Bool
    public var isLoadingMoreMusicTracks: Bool
    public var musicArtists: [JellyfinArtist]
    public var musicAlbums: [JellyfinAlbum]
    public var musicPlaylists: [JellyfinPlaylist]
    public var jellyfinVideoResults: [JellyfinVideoItem]
    public var openListVideoResults: [RemoteMediaItem]
    public var localVideoResults: [LocalVideoEntity]
    public var error: String?
    public var externalTracks: [MusicChartTrack]
    public var externalAvailableSources: [ExternalSourceOption]
    public var selectedExternalSourceGroup: String
    public var isSearchingExternal: Bool
    public var externalSearchAttempted: Bool
    public var externalSearchError: String?
    public var externalSearchUnsupported: Bool

    public var filteredExternalTracks: [MusicChartTrack] {
        let key = selectedExternalSourceGroup.trimmed.lowercased()
        if key.isEmpty || key == "all" { return externalTracks }
        return externalTracks.filter { $0.resolvedSourceGroup == key }
    }

    public init(
        isOpen: Bool = false,
        query: String = "",
        phase: MusicSearchPhase = .IDLE,
        suggestions: [MusicSearchSuggestion] = [],
        isLoadingSuggestions: Bool = false,
        isSearching: Bool = false,
        searchAllLibraries: Bool = false,
        musicTab: MusicSearchTab = .ALL,
        videoTab: VideoSearchTab = .ALL,
        useGridLayout: Bool = false,
        musicTracks: [JellyfinTrack] = [],
        musicTracksTotalCount: Int = 0,
        hasMoreMusicTracks: Bool = false,
        isLoadingMoreMusicTracks: Bool = false,
        musicArtists: [JellyfinArtist] = [],
        musicAlbums: [JellyfinAlbum] = [],
        musicPlaylists: [JellyfinPlaylist] = [],
        jellyfinVideoResults: [JellyfinVideoItem] = [],
        openListVideoResults: [RemoteMediaItem] = [],
        localVideoResults: [LocalVideoEntity] = [],
        error: String? = nil,
        externalTracks: [MusicChartTrack] = [],
        externalAvailableSources: [ExternalSourceOption] = [],
        selectedExternalSourceGroup: String = "all",
        isSearchingExternal: Bool = false,
        externalSearchAttempted: Bool = false,
        externalSearchError: String? = nil,
        externalSearchUnsupported: Bool = false
    ) {
        self.isOpen = isOpen
        self.query = query
        self.phase = phase
        self.suggestions = suggestions
        self.isLoadingSuggestions = isLoadingSuggestions
        self.isSearching = isSearching
        self.searchAllLibraries = searchAllLibraries
        self.musicTab = musicTab
        self.videoTab = videoTab
        self.useGridLayout = useGridLayout
        self.musicTracks = musicTracks
        self.musicTracksTotalCount = musicTracksTotalCount
        self.hasMoreMusicTracks = hasMoreMusicTracks
        self.isLoadingMoreMusicTracks = isLoadingMoreMusicTracks
        self.musicArtists = musicArtists
        self.musicAlbums = musicAlbums
        self.musicPlaylists = musicPlaylists
        self.jellyfinVideoResults = jellyfinVideoResults
        self.openListVideoResults = openListVideoResults
        self.localVideoResults = localVideoResults
        self.error = error
        self.externalTracks = externalTracks
        self.externalAvailableSources = externalAvailableSources
        self.selectedExternalSourceGroup = selectedExternalSourceGroup
        self.isSearchingExternal = isSearchingExternal
        self.externalSearchAttempted = externalSearchAttempted
        self.externalSearchError = externalSearchError
        self.externalSearchUnsupported = externalSearchUnsupported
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
