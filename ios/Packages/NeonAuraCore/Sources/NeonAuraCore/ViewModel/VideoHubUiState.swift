import Foundation

public struct VideoHubUiState: Codable, Equatable, Sendable {
    public var activeSource: VideoSourceTab
    public var jellyfinLibraries: [JellyfinVideoLibrary]
    public var selectedJellyfinLibraryId: String?
    public var jellyfinItems: [JellyfinVideoItem]
    public var jellyfinResumeItems: [JellyfinVideoItem]
    public var selectedSeries: JellyfinVideoItem?
    public var seriesSeasons: [JellyfinVideoItem]
    public var selectedSeasonId: String?
    public var seasonEpisodes: [JellyfinVideoItem]
    public var jellyfinSearchQuery: String
    public var localSearchQuery: String
    public var isLoadingJellyfin: Bool
    public var isLoadingEpisodes: Bool
    public var jellyfinError: String?
    public var currentVideo: UnifiedVideoItem?
    public var activePlaylist: [UnifiedVideoItem]
    public var activePlaylistIndex: Int
    public var resumeNoticeMs: Int64
    public init(activeSource: VideoSourceTab = VideoSourceTab.JELLYFIN, jellyfinLibraries: [JellyfinVideoLibrary] = [], selectedJellyfinLibraryId: String? = nil, jellyfinItems: [JellyfinVideoItem] = [], jellyfinResumeItems: [JellyfinVideoItem] = [], selectedSeries: JellyfinVideoItem? = nil, seriesSeasons: [JellyfinVideoItem] = [], selectedSeasonId: String? = nil, seasonEpisodes: [JellyfinVideoItem] = [], jellyfinSearchQuery: String = "", localSearchQuery: String = "", isLoadingJellyfin: Bool = false, isLoadingEpisodes: Bool = false, jellyfinError: String? = nil, currentVideo: UnifiedVideoItem? = nil, activePlaylist: [UnifiedVideoItem] = [], activePlaylistIndex: Int = -1, resumeNoticeMs: Int64 = 0) {
        self.activeSource = activeSource
        self.jellyfinLibraries = jellyfinLibraries
        self.selectedJellyfinLibraryId = selectedJellyfinLibraryId
        self.jellyfinItems = jellyfinItems
        self.jellyfinResumeItems = jellyfinResumeItems
        self.selectedSeries = selectedSeries
        self.seriesSeasons = seriesSeasons
        self.selectedSeasonId = selectedSeasonId
        self.seasonEpisodes = seasonEpisodes
        self.jellyfinSearchQuery = jellyfinSearchQuery
        self.localSearchQuery = localSearchQuery
        self.isLoadingJellyfin = isLoadingJellyfin
        self.isLoadingEpisodes = isLoadingEpisodes
        self.jellyfinError = jellyfinError
        self.currentVideo = currentVideo
        self.activePlaylist = activePlaylist
        self.activePlaylistIndex = activePlaylistIndex
        self.resumeNoticeMs = resumeNoticeMs
    }
    enum CodingKeys: String, CodingKey { case activeSource, jellyfinLibraries, selectedJellyfinLibraryId, jellyfinItems, jellyfinResumeItems, selectedSeries, seriesSeasons, selectedSeasonId, seasonEpisodes, jellyfinSearchQuery, localSearchQuery, isLoadingJellyfin, isLoadingEpisodes, jellyfinError, currentVideo, activePlaylist, activePlaylistIndex, resumeNoticeMs }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        activeSource = try c.decodeIfPresent(VideoSourceTab.self, forKey: .activeSource) ?? VideoSourceTab.JELLYFIN
        jellyfinLibraries = try c.decodeIfPresent([JellyfinVideoLibrary].self, forKey: .jellyfinLibraries) ?? []
        selectedJellyfinLibraryId = try c.decodeIfPresent(String.self, forKey: .selectedJellyfinLibraryId)
        jellyfinItems = try c.decodeIfPresent([JellyfinVideoItem].self, forKey: .jellyfinItems) ?? []
        jellyfinResumeItems = try c.decodeIfPresent([JellyfinVideoItem].self, forKey: .jellyfinResumeItems) ?? []
        selectedSeries = try c.decodeIfPresent(JellyfinVideoItem.self, forKey: .selectedSeries)
        seriesSeasons = try c.decodeIfPresent([JellyfinVideoItem].self, forKey: .seriesSeasons) ?? []
        selectedSeasonId = try c.decodeIfPresent(String.self, forKey: .selectedSeasonId)
        seasonEpisodes = try c.decodeIfPresent([JellyfinVideoItem].self, forKey: .seasonEpisodes) ?? []
        jellyfinSearchQuery = try c.decodeIfPresent(String.self, forKey: .jellyfinSearchQuery) ?? ""
        localSearchQuery = try c.decodeIfPresent(String.self, forKey: .localSearchQuery) ?? ""
        isLoadingJellyfin = try c.decodeIfPresent(Bool.self, forKey: .isLoadingJellyfin) ?? false
        isLoadingEpisodes = try c.decodeIfPresent(Bool.self, forKey: .isLoadingEpisodes) ?? false
        jellyfinError = try c.decodeIfPresent(String.self, forKey: .jellyfinError)
        currentVideo = try c.decodeIfPresent(UnifiedVideoItem.self, forKey: .currentVideo)
        activePlaylist = try c.decodeIfPresent([UnifiedVideoItem].self, forKey: .activePlaylist) ?? []
        activePlaylistIndex = try c.decodeIfPresent(Int.self, forKey: .activePlaylistIndex) ?? -1
        resumeNoticeMs = try c.decodeIfPresent(Int64.self, forKey: .resumeNoticeMs) ?? 0
    }
}

