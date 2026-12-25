import Foundation
import Combine

@MainActor public protocol NotificationScheduling: AnyObject { func updateSchedule(_ schedule: MusicPlaybackSchedule) async throws }
public struct DiagnosticsEntry: Identifiable, Sendable {
    public var id = UUID()
    public var date = Date()
    public var level: String
    public var message: String
}
/// The single UI state owner. Platform services are injected; no UIKit or SwiftUI dependency.
@MainActor public final class NeonAuraStore: ObservableObject, LanPlaybackBridge {
    @Published public private(set) var settings = AppSettings()
    @Published public var selectedTab: AppTab = .DISCOVER
    @Published public internal(set) var videoHub = VideoHubUiState()
    @Published public internal(set) var discover = DiscoverUiState()
    @Published public internal(set) var music = MusicUiState()
    @Published public internal(set) var chartHub = ChartHubUiState()
    @Published public internal(set) var trackSourceReplace = TrackSourceReplaceUiState()
    @Published public internal(set) var subscriptionHub = SubscriptionHubUiState()
    @Published public internal(set) var musicCache = MusicCacheUiState()
    @Published public internal(set) var audiobookDetail = AudiobookDetailState()
    @Published public var mediaSearch = MediaSearchUiState()
    public let playbackObserver = PlaybackStateObserver()
    public var playerState: PlayerUiState { playbackObserver.state }
    @Published public private(set) var servers: [MediaServerEntity] = []
    @Published public private(set) var cachedSongs: [CachedSongEntity] = []
    @Published public private(set) var queueItems: [QueueItemEntity] = []
    @Published public private(set) var singers: [SingerSummary] = []
    @Published public private(set) var singerSongStats: [SingerSongStatEntity] = []
    @Published public private(set) var personalPlaylists: [PersonalPlaylistItemEntity] = []
    @Published public private(set) var localVideos: [LocalVideoEntity] = []
    @Published public private(set) var videoWatchHistory: [VideoWatchHistoryEntity] = []
    @Published public private(set) var subtitleCues: [SubtitleCue] = []
    @Published public private(set) var subtitleOffsetMs: Int64 = 0
    @Published public private(set) var subtitleSheet = SubtitleSheetState()
    @Published public private(set) var lanState = LanServerState()
    @Published public private(set) var indexStatus = LibraryIndexStatus()
    @Published public private(set) var aiMessages: [AiChatMessage] = []
    @Published public private(set) var isAiThinking = false
    @Published public private(set) var voiceState = VoiceAgentState()
    @Published public private(set) var customStylePacks: [KtvStylePack] = []
    @Published public private(set) var diagnostics: [DiagnosticsEntry] = []
    @Published public internal(set) var updateState: UpdateCheckUiState = .idle
    @Published public internal(set) var pendingWhatsNewRelease: AppReleaseEntry?
    @Published public internal(set) var pendingUpdatePromptRelease: AppStoreUpdateInfo?
    @Published public private(set) var cacheSizeBytes: Int64 = 0
    @Published public private(set) var isReady = false
    @Published public var isFullscreen = false
    @Published public var isQueueOverlayOpen = false
    @Published public var toastMessage: String?
    @Published public var errorMessage: String?
    @Published public var serverTestMessage: String?
    @Published public var isTestingServer = false
    @Published public var aiTestMessage: String?
    @Published public var isTestingAi = false
    public let playerEngine: MediaPlayerEngine
    public let database: NeonAuraDatabase
    public let settingsStore: SettingsStore
    public let localFavoritesRepo: LocalFavoritesRepository
    public let sessionRepo: AppSessionRepository
    public let appStoreUpdateChecker: AppStoreUpdateChecker
    public let chartBridge: ChartBridgeClient
    public let jellyfin: JellyfinApiClient
    public let openList: OpenListWebDavClient
    public let cacheManager: OfflineCacheManager
    public let offlineCatalogStore: OfflineMusicCatalogStore
    public let audioStreamCache: AudioStreamCacheManager
    public let lanServer = LanWebKtvServer()
    public let capabilityRegistry = AppCapabilityRegistry()
    private let aiClient: CustomAiServiceClient
    private let subtitleSearch: SubtitleSearchService
    private let root: URL
    private var queueEngine = KtvQueueEngine()
    private var subscriptions: Set<AnyCancellable> = []
    private var ticker: Task<Void, Never>?
    private var searchTask: Task<Void, Never>?
    internal var suggestionSearchTask: Task<Void, Never>?
    internal var catalogSearchTask: Task<Void, Never>?
    internal var externalSearchTask: Task<Void, Never>?
    internal var subscriptionLoadTask: Task<Void, Never>?
    internal var audiobookSearchTask: Task<Void, Never>?
    internal var audiobookSegmentTask: Task<Void, Never>?
    internal var detailSearchTask: Task<Void, Never>?
    internal var libraryLoadTask: Task<Void, Never>?
    internal var libraryLoadEpoch: Int64 = 0
    internal var librarySectionLoadTask: Task<Void, Never>?
    internal var collectionLoadTask: Task<Void, Never>?
    internal var collectionLoadEpoch: Int64 = 0
    internal var openArtistLookupTask: Task<Void, Never>?
    internal var loadMoreAlbumsTask: Task<Void, Never>?
    internal var loadMoreArtistsTask: Task<Void, Never>?
    internal var loadMoreCollectionTracksTask: Task<Void, Never>?
    internal var chartDetailLoadTask: Task<Void, Never>?
    internal var chartDetailLoadEpoch: Int64 = 0
    internal var libraryCatalogCache = BoundedLruTtlCache<LibraryCatalogSnapshot>(maxEntries: 8, staleAfterMs: 90_000) { $0.cachedAtMs }
    internal var collectionDetailCache = BoundedLruTtlCache<CollectionDetailSnapshot>(maxEntries: 24, staleAfterMs: 180_000) { $0.cachedAtMs }
    internal var chartDetailCache = BoundedLruTtlCache<CachedChartDetailEntry>(maxEntries: 8, staleAfterMs: 120_000) { $0.cachedAtMs }
    internal var playlistOriginalTrackOrder: [String: Int] = [:]
    internal var lastCacheAccountScope: String = ""
    internal var sessionPersistTask: Task<Void, Never>?
    internal var startupUpdateTask: Task<Void, Never>?
    internal var chartImportPollTasks: [String: Task<Void, Never>] = [:]
    internal var inFlightImportSubmitKeys: Set<String> = []
    internal var replaceSourceSearchTask: Task<Void, Never>?
    internal var autoResolvedReplaceTaskIds: Set<String> = []
    internal var completedReplaceTaskIds: Set<String> = []
    internal var favoriteMutationSeq: Int = 0
    internal var lastForegroundSubSyncMs: Int64 = 0
    internal var hasHydratedOfflineCatalog = false
    internal var chartAutoLoadKey: String?
    internal var libraryQueueStore = PerLibraryQueueIsolationStore()
    internal var pendingRestoredLibraryTrackId: String?
    internal var pendingRestoredPositionMs: Int64 = 0
    internal var sessionRestoreCompleted = false
    internal var isExtendingAudiobookQueue = false
    private var settingsWriteTask: Task<Void, Never>?
    private var lastScheduleMinute = ""
    private var lastHistorySecond: Int64 = -1
    private var lastSessionPersistSecond: Int64 = -1
    public var voiceEngine: VoiceEngine? { didSet { configureVoice() } }
    public var trackSourcePreviewEngine: TrackSourcePreviewEngine? { didSet { configureTrackSourcePreview() } }
    public var notificationScheduler: NotificationScheduling?
    public var localURLResolver: ((String) -> URL?)?
    public var appMode: AppMode { settings.appMode }
    public var videoSubMode: VideoSubMode { settings.videoSubMode }
    public var activeServer: MediaServerEntity? { servers.first(where: \.isActive) ?? servers.first }
    public var currentQueueItem: QueueItemEntity? { queueItems.first }
    public var currentCachedSong: CachedSongEntity? { currentQueueItem.flatMap { item in cachedSongs.first { $0.id == item.cachedSongId } } }
    private var activeCachedSong: CachedSongEntity? { appMode == .VIDEO && videoSubMode == .KTV ? currentCachedSong : videoHub.currentVideo?.cachedSongId.flatMap { id in cachedSongs.first { $0.id == id } } }
    public var activeSubtitleIndex: Int { SubtitleParser.findActiveCueIndex(appMode == .MUSIC ? music.currentLyrics : subtitleCues, positionMs: playerState.positionMs, offsetMs: subtitleOffsetMs) }
    public var activeSubtitleText: String { let cues = appMode == .MUSIC ? music.currentLyrics : subtitleCues; return cues.indices.contains(activeSubtitleIndex) ? cues[activeSubtitleIndex].text : "" }
    public var availableStylePacks: [KtvStylePack] { StylePackManager.allAvailablePacks(customStylePacks) }
    public var availableTabs: [AppTab] {
        if appMode == .MUSIC {
            return isSelectedLibrarySpecificallyAudiobook
                ? [.DISCOVER, .PODCASTS, .MUSIC_LIBRARY, .SETTINGS]
                : [.DISCOVER, .MUSIC_LIBRARY, .SETTINGS]
        }
        return videoSubMode == .KTV
            ? [.DISCOVER, .QUEUE, .SINGERS, .CACHE, .AI_AGENT, .SETTINGS]
            : [.DISCOVER, .CACHE, .AI_AGENT, .SETTINGS]
    }
    public var visualTuning: StyleVisualTuning { StyleVisualTuning.fromJson(settings.styleVisualTuningJson) }
    public var searchHistory: [String] { SearchHistoryCodec.decode(settings.searchHistoryJson) }
    public var appVersionName: String {
        if let bundleId = Bundle.main.bundleIdentifier?.lowercased(),
           bundleId.contains("neonauraplay"),
           let infoVersion = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String,
           !infoVersion.trimmed.isEmpty {
            return infoVersion.trimmed
        }
        return AppSettings.defaultAppVersion
    }
    public var appBundleIdentifier: String {
        if let bundleId = Bundle.main.bundleIdentifier,
           bundleId.lowercased().contains("neonauraplay") {
            return bundleId
        }
        return "com.aistudio.neonauraplay.ios"
    }
    public var isTestFlightBuild: Bool {
        AppStoreUpdateChecker.isTestFlightReceipt(lastPathComponent: Bundle.main.appStoreReceiptURL?.lastPathComponent)
    }
    public func themeTokens(systemDark: Bool) -> KtvThemeTokens {
        StylePackManager.resolveTokens(
            activePackId: settings.activeStylePackId,
            customPacks: customStylePacks,
            isDark: settings.themeAppearanceMode == .DARK || (settings.themeAppearanceMode == .SYSTEM && systemDark),
            visualTuning: visualTuning
        )
    }
    public init(rootDirectory: URL, playerEngine: MediaPlayerEngine, transport: HTTPTransport = URLSessionTransport()) throws {
        root = rootDirectory; self.playerEngine = playerEngine
        database = try NeonAuraDatabase(url: rootDirectory.appendingPathComponent("database.json"))
        settingsStore = try SettingsStore(url: rootDirectory.appendingPathComponent("settings.json"))
        localFavoritesRepo = LocalFavoritesRepository(url: rootDirectory.appendingPathComponent("local-favorites.json"))
        sessionRepo = AppSessionRepository(url: rootDirectory.appendingPathComponent("session-state.json"))
        appStoreUpdateChecker = AppStoreUpdateChecker(transport: transport)
        chartBridge = ChartBridgeClient(transport: transport)
        jellyfin = JellyfinApiClient(transport: transport); openList = OpenListWebDavClient(transport: transport)
        cacheManager = OfflineCacheManager(database: database, client: openList, root: rootDirectory.appendingPathComponent("Cache"))
        offlineCatalogStore = OfflineMusicCatalogStore(rootDirectory: rootDirectory)
        audioStreamCache = AudioStreamCacheManager(rootDirectory: rootDirectory)
        subtitleSearch = SubtitleSearchService(openListClient: openList, transport: transport); aiClient = CustomAiServiceClient(transport: transport)
        audioStreamCache.onCacheStatusChanged = { [weak self] in
            Task { @MainActor [weak self] in
                self?.refreshMusicCacheStats()
            }
        }
        playerEngine.statePublisher.sink { [weak self] next in
            guard let self else { return }
            let previous = self.playbackObserver.state
            let paused = previous.isPlaying && !next.isPlaying && next.loadedStreamUrl == previous.loadedStreamUrl
            if previous != next {
                self.playbackObserver.state = next
            }
            if paused {
                self.persistCurrentPlayback()
                self.schedulePersistSession()
            }
        }.store(in: &subscriptions)
        $selectedTab.dropFirst().sink { [weak self] _ in
            self?.schedulePersistSession()
        }.store(in: &subscriptions)
        playerEngine.onEnded = { [weak self] in self?.next() }
        playerEngine.onNext = { [weak self] in self?.next() }; playerEngine.onPrevious = { [weak self] in self?.previous() }
        lanServer.bridge = self; lanServer.onState = { [weak self] in self?.lanState = $0 }
        registerCapabilities()
    }
    public func bootstrap() async {
        guard !isReady else { return }
        settings = await settingsStore.current(); customStylePacks = (try? JSONDecoder().decode([KtvStylePack].self, from: Data(settings.customStylePacksJson.utf8))) ?? []
        await refreshDatabase()
        await restorePersistedSession()
        isReady = true
        await cacheManager.setUpdateHandler { [weak self] in await self?.refreshDatabase() }
        if settings.lanAutoStart { startLAN() }
        _ = audioStreamCache.updateMaxBytes(Int64(max(256, settings.audioCacheMaxMb)) * 1024 * 1024)
        refreshMusicCacheStats()
        for song in cachedSongs.filter({ ["QUEUED", "DOWNLOADING"].contains($0.downloadStatus) }) { if let server = servers.first(where: { $0.id == song.serverId }) { try? await cacheManager.enqueue(song, server: server) } }
        if settings.jellyfinConfig.isConfigured {
            if appMode == .MUSIC {
                hydrateOfflineCatalogIfNeeded()
                loadMusicHub()
            } else {
                loadVideoHub()
            }
        }
        ticker = Task { [weak self] in while !Task.isCancelled { try? await Task.sleep(nanoseconds: 1_000_000_000); guard !Task.isCancelled else { break }; await self?.tick() } }
        bootstrapChartBridge()
        if settings.chartBridgeConfig.isConfigured && settings.jellyfinConfig.isConfigured {
            loadSubscriptionsAndUpdates(force: false, silent: true)
        }
        runStartupWhatsNewAndUpdateCheck()
        log("启动完成")
    }
    public func shutdown() {
        onAppBackgrounded()
        cancelAllChartImportPolls()
        cancelDrillDownAndPaginationTasks()
        libraryLoadTask?.cancel()
        librarySectionLoadTask?.cancel()
        chartDetailLoadTask?.cancel()
        audiobookSegmentTask?.cancel()
        ticker?.cancel(); searchTask?.cancel(); suggestionSearchTask?.cancel(); catalogSearchTask?.cancel(); externalSearchTask?.cancel(); subscriptionLoadTask?.cancel(); audiobookSearchTask?.cancel(); detailSearchTask?.cancel(); startupUpdateTask?.cancel()
        clearAllSessionCaches()
        voiceEngine?.stopListening(); lanServer.stop(); playerEngine.stop()
    }

    internal func ensureCacheAccountScope(_ config: JellyfinConfig) -> String {
        let userPart = config.userId.trimmed.isEmpty ? config.username.trimmed : config.userId.trimmed
        let scope = MediaCacheKeys.accountScope(serverUrl: config.serverUrl, userId: userPart)
        if !lastCacheAccountScope.isEmpty && lastCacheAccountScope != scope {
            libraryCatalogCache.clear()
            collectionDetailCache.clear()
        }
        lastCacheAccountScope = scope
        return scope
    }

    internal func cancelDrillDownAndPaginationTasks() {
        collectionLoadTask?.cancel()
        collectionLoadTask = nil
        detailSearchTask?.cancel()
        detailSearchTask = nil
        loadMoreCollectionTracksTask?.cancel()
        loadMoreCollectionTracksTask = nil
        loadMoreAlbumsTask?.cancel()
        loadMoreAlbumsTask = nil
        loadMoreArtistsTask?.cancel()
        loadMoreArtistsTask = nil
        openArtistLookupTask?.cancel()
        openArtistLookupTask = nil
    }

    internal func clearAllSessionCaches() {
        libraryCatalogCache.clear()
        collectionDetailCache.clear()
        chartDetailCache.clear()
    }

    internal func clearCollectionDetailState() {
        music.activeCollectionKey = nil
        music.collectionTracks = []
        music.collectionTracksTotalCount = 0
        music.hasMoreCollectionTracks = false
        music.isLoadingCollection = false
        music.isLoadingMoreCollectionTracks = false
        playlistOriginalTrackOrder = [:]
    }

    internal func reconcileTrackList(_ list: [JellyfinTrack], favIds: Set<String>) -> [JellyfinTrack] {
        guard !list.isEmpty else { return list }
        return list.map { track in
            let flag = favIds.contains(track.id)
            if track.isFavorite == flag { return track }
            var copy = track
            copy.isFavorite = flag
            return copy
        }
    }
    public func refreshDatabase() async {
        let snapshot = await database.snapshot()
        servers = snapshot.mediaServers; cachedSongs = snapshot.cachedSongs; singerSongStats = snapshot.singerSongStats; personalPlaylists = snapshot.personalPlaylists
        localVideos = snapshot.localVideos; videoWatchHistory = snapshot.videoWatchHistory.sorted { $0.lastWatchedAt > $1.lastWatchedAt }
        queueEngine = KtvQueueEngine(items: snapshot.queueItems, singerStats: snapshot.singerSongStats, fairRoundRobinEnabled: settings.fairRoundRobinEnabled)
        queueItems = queueEngine.activeQueue; singers = queueEngine.singerSummaries; cacheSizeBytes = await cacheManager.storageSizeBytes()
    }
    internal func perform(_ body: @escaping @MainActor () async throws -> Void) { Task { do { try await body() } catch is CancellationError { } catch { report(error) } } }
    internal func report(_ error: Error) { errorMessage = error.localizedDescription; log(error.localizedDescription, level: "ERROR") }
    public func log(_ message: String, level: String = "INFO") { diagnostics.append(DiagnosticsEntry(level: level, message: message)); if diagnostics.count > 500 { diagnostics.removeFirst(diagnostics.count - 500) } }
    public func clearDiagnostics() { diagnostics.removeAll() }
    public func exportDiagnostics() -> String { diagnostics.map { "\($0.date.ISO8601Format()) [\($0.level)] \($0.message)" }.joined(separator: "\n") }
    public func updateSettings(_ value: AppSettings) async throws {
        await settingsWriteTask?.value
        try await settingsStore.save(value); settings = value; lanServer.updatePasscode(value.lanRoomPasscode); queueEngine.fairRoundRobinEnabled = value.fairRoundRobinEnabled
        try await persistQueue(); try await notificationScheduler?.updateSchedule(value.musicPlaybackSchedule)
    }
    public func editSettings(_ edit: @escaping (inout AppSettings) -> Void) {
        var next = settings; edit(&next); settings = next
        lanServer.updatePasscode(next.lanRoomPasscode)
        queueEngine.fairRoundRobinEnabled = next.fairRoundRobinEnabled
        let previous = settingsWriteTask
        settingsWriteTask = Task { [weak self] in
            await previous?.value
            guard let self else { return }
            do {
                try await self.settingsStore.save(next)
                if self.settings == next {
                    try await self.persistQueue()
                    try await self.notificationScheduler?.updateSchedule(next.musicPlaybackSchedule)
                }
            } catch { self.report(error) }
        }
    }
    public func switchAppMode(_ mode: AppMode) {
        if appMode == .MUSIC && mode != .MUSIC {
            if let current = music.currentTrack {
                let savedPos = currentMusicLivePositionMs()
                pendingRestoredLibraryTrackId = current.id
                pendingRestoredPositionMs = savedPos
            }
            schedulePersistSession(immediate: true)
        }
        persistCurrentPlayback()
        playerEngine.pause()
        selectedTab = .DISCOVER
        editSettings { $0.appMode = mode }
        if mode == .MUSIC {
            if let current = music.currentTrack, pendingRestoredLibraryTrackId == current.id {
                playerEngine.setSpeed(music.playbackSpeed)
                playerEngine.setPausedSnapshotPosition(positionMs: pendingRestoredPositionMs, durationMs: current.durationMs)
            }
            loadMusicHub()
            bootstrapChartBridge()
        } else {
            loadVideoHub()
        }
        schedulePersistSession(immediate: true)
    }
    public func switchVideoSubMode(_ mode: VideoSubMode) { selectedTab = .DISCOVER; editSettings { $0.appMode = .VIDEO; $0.videoSubMode = mode }; if mode == .CINEMA { loadVideoHub() } else { browseDirectory() }; schedulePersistSession() }
    public func setVideoSource(_ source: VideoSourceTab) { videoHub.activeSource = source; if source == .JELLYFIN { loadVideoHub() } else if source == .OPENLIST { browseDirectory() }; schedulePersistSession() }
    public func saveServer(_ server: MediaServerEntity) { perform { _ = try await self.database.saveServer(server); await self.refreshDatabase() } }
    public func deleteServer(id: Int64) { perform { try await self.database.deleteServer(id: id); await self.refreshDatabase() } }
    public func selectServer(id: Int64) { perform { try await self.database.setActiveServer(id: id); await self.refreshDatabase(); self.browseDirectory() } }
    public func testServer(_ server: MediaServerEntity) {
        isTestingServer = true
        serverTestMessage = "正在测试连接..."
        Task {
            let result = await openList.testConnection(server)
            serverTestMessage = result.message
            isTestingServer = false
        }
    }
    public func testAiConfig(_ config: AiConfig) {
        isTestingAi = true
        aiTestMessage = "正在验证 AI 服务..."
        Task {
            defer { self.isTestingAi = false }
            do {
                let plan = try await self.aiClient.requestAgentPlan(config: config, userMessage: "连接测试，请简短回复正常", contextJson: "{}", history: [], toolPrompt: "")
                self.aiTestMessage = "连接成功: \(plan.reply.isEmpty ? "响应正常" : String(plan.reply.prefix(40)))"
            } catch {
                self.aiTestMessage = "连接失败: \(error.localizedDescription)"
            }
        }
    }
    public func testJellyfin(_ config: JellyfinConfig) {
        music.isTesting = true
        music.testStatus = "正在连接 Jellyfin 服务器..."
        Task {
            defer { self.music.isTesting = false }
            do {
                let previousCfg = self.settings.jellyfinConfig
                let result = try await self.jellyfin.authenticateAndTest(config)
                let prevHost = previousCfg.serverUrl.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/")).lowercased()
                let nextHost = result.resolvedConfig.serverUrl.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/")).lowercased()
                let switchedAccount = prevHost != nextHost || (!previousCfg.userId.trimmed.isEmpty && previousCfg.userId != result.resolvedConfig.userId)
                var next = self.settings
                next.jellyfinConfig = result.resolvedConfig
                try await self.updateSettings(next)
                if switchedAccount {
                    self.libraryLoadTask?.cancel()
                    self.librarySectionLoadTask?.cancel()
                    self.cancelDrillDownAndPaginationTasks()
                    self.libraryLoadEpoch += 1
                    self.collectionLoadEpoch += 1
                    self.clearAllSessionCaches()
                    self.libraryQueueStore.clearAll()
                    self.pendingRestoredLibraryTrackId = nil
                    self.pendingRestoredPositionMs = 0
                    self.music.selectedLibraryId = nil
                    self.music.selectedAlbum = nil
                    self.music.selectedArtist = nil
                    self.music.selectedArtistAlbums = []
                    self.music.selectedPlaylist = nil
                    self.clearCollectionDetailState()
                    self.music.queue = []
                    self.music.currentIndex = -1
                    self.music.audiobookQueueWindow = nil
                    self.music.currentLyrics = []
                    self.audiobookDetail = AudiobookDetailState()
                    self.videoHub.selectedJellyfinLibraryId = nil
                    self.videoHub.selectedSeries = nil
                    self.schedulePersistSession(immediate: true)
                }
                self.music.testStatus = result.message
                self.loadVideoHub()
                self.loadMusicHub()
            } catch {
                self.music.testStatus = "连接失败: \(error.localizedDescription)"
                self.report(error)
            }
        }
    }
    public func loadVideoHub() {
        guard settings.jellyfinConfig.isConfigured else { return }; videoHub.isLoadingJellyfin = true
        perform { defer { self.videoHub.isLoadingJellyfin = false }; let config = self.settings.jellyfinConfig; self.videoHub.jellyfinLibraries = try await self.jellyfin.fetchVideoLibraries(config); self.videoHub.jellyfinResumeItems = try await self.jellyfin.fetchResumeVideoItems(config); self.videoHub.jellyfinItems = try await self.jellyfin.fetchVideoItems(config, parentId: self.videoHub.selectedJellyfinLibraryId); self.videoHub.jellyfinError = nil }
    }
    public func selectVideoLibrary(id: String?) { videoHub.selectedJellyfinLibraryId = id; loadVideoHub(); schedulePersistSession() }
    public func searchJellyfinVideo(_ query: String) { videoHub.jellyfinSearchQuery = query; perform { self.videoHub.jellyfinItems = try await self.jellyfin.fetchVideoItems(self.settings.jellyfinConfig, parentId: self.videoHub.selectedJellyfinLibraryId, searchTerm: query) } }
    public func openSeries(_ series: JellyfinVideoItem) { videoHub.selectedSeries = series; videoHub.isLoadingEpisodes = true; perform { defer { self.videoHub.isLoadingEpisodes = false }; self.videoHub.seriesSeasons = try await self.jellyfin.fetchSeriesSeasons(self.settings.jellyfinConfig, seriesId: series.id); self.videoHub.seasonEpisodes = try await self.jellyfin.fetchSeasonEpisodes(self.settings.jellyfinConfig, seriesId: series.id) } }
    public func selectSeason(id: String?) { videoHub.selectedSeasonId = id; guard let series = videoHub.selectedSeries else { return }; perform { self.videoHub.seasonEpisodes = try await self.jellyfin.fetchSeasonEpisodes(self.settings.jellyfinConfig, seriesId: series.id, seasonId: id) } }
    public func closeSeries() { videoHub.selectedSeries = nil }
    public func setLocalSearch(_ query: String) { videoHub.localSearchQuery = query }
    public var filteredLocalVideos: [LocalVideoEntity] { localVideos.filter { videoHub.localSearchQuery.isEmpty || ($0.title + " " + $0.folderName).localizedCaseInsensitiveContains(videoHub.localSearchQuery) } }
    public func importLocalVideos(_ videos: [LocalVideoEntity]) { perform { for video in videos { try await self.database.saveLocalVideo(video) }; await self.refreshDatabase() } }
    public func deleteLocalVideo(id: Int64) { perform { try await self.database.transaction { $0.localVideos.removeAll { $0.id == id } }; await self.refreshDatabase() } }
    public func playLocalVideo(_ video: LocalVideoEntity) { playVideo(UnifiedVideoItem(mediaKey: "local:\(video.id)", sourceType: .LOCAL, title: video.title, subtitle: video.folderName, contentUri: video.contentUri, durationMs: video.durationMs, localSubtitleUri: video.subtitleUri)) }
    public func playJellyfinVideo(_ item: JellyfinVideoItem) { if item.isSeries { openSeries(item); return }; if item.isSeason { selectSeason(id: item.id); return }; playVideo(UnifiedVideoItem(mediaKey: "jellyfin:\(item.id)", sourceType: .JELLYFIN, title: item.title, subtitle: item.displaySubtitle, streamUrl: item.streamUrl, authHeader: item.authHeader, artworkUrl: item.backdropUrl ?? item.imageUrl, durationMs: item.durationMs, jellyfinItemId: item.id), serverPositionMs: item.playbackPositionMs) }
    public func playVideo(_ video: UnifiedVideoItem, playlist: [UnifiedVideoItem] = [], serverPositionMs: Int64 = 0) {
        persistCurrentPlayback()
        perform {
            let history = self.videoWatchHistory.first { $0.mediaKey == video.mediaKey }, resume = self.settings.videoAutoResume && history?.completed != true ? history?.positionMs ?? serverPositionMs : 0
            self.videoHub.currentVideo = video; self.videoHub.activePlaylist = playlist.isEmpty ? [video] : playlist; self.videoHub.activePlaylistIndex = self.videoHub.activePlaylist.firstIndex { $0.mediaKey == video.mediaKey } ?? 0; self.videoHub.resumeNoticeMs = resume
            let raw = video.localFilePath.map { URL(fileURLWithPath: $0) } ?? video.contentUri.flatMap { self.localURLResolver?($0) ?? URL(string: $0) } ?? video.streamUrl.flatMap(URL.init(string:))
            guard let url = raw else { throw NeonError.invalid("视频没有可用地址") }
            let subtitleSong = video.cachedSongId.flatMap { id in self.cachedSongs.first { $0.id == id } }
            self.subtitleCues = subtitleSong?.localSubtitlePath.flatMap { try? String(contentsOfFile: $0, encoding: .utf8) }.map { SubtitleParser.parse($0, formatHint: subtitleSong?.subtitleFormat) } ?? []
            if let subtitle = video.localSubtitleUri, let url = self.localURLResolver?(subtitle) ?? URL(string: subtitle), let text = try? String(contentsOf: url, encoding: .utf8) {
                self.subtitleCues = SubtitleParser.parse(text, formatHint: url.pathExtension)
            }
            self.subtitleOffsetMs = subtitleSong?.subtitleOffsetMs ?? 0
            self.subtitleSheet.targetSongId = video.cachedSongId
            try await self.playerEngine.load(MediaPlaybackRequest(url: url, headers: video.authHeader.map { ["Authorization": $0] } ?? [:], title: video.title, artist: video.subtitle, artworkURL: video.artworkUrl.flatMap(URL.init(string:)), startPositionMs: resume))
            self.playerEngine.setSpeed(history?.playbackSpeed ?? self.settings.videoDefaultSpeed)
            if let item = video.jellyfinItemId { try? await self.jellyfin.reportPlaybackProgress(self.settings.jellyfinConfig, itemId: item, positionMs: resume, paused: false, event: "Start") }
        }
    }
    public func browseDirectory(_ path: String? = nil) { guard let server = activeServer else { return }; discover.isLoading = true; discover.isBrowseMode = true; discover.currentBrowsePath = path ?? server.rootFolder; perform { defer { self.discover.isLoading = false }; self.discover.items = try await self.openList.listDirectory(server: server, path: self.discover.currentBrowsePath); self.discover.error = nil } }
    public func browseParentDirectory() { browseDirectory((discover.currentBrowsePath as NSString).deletingLastPathComponent) }
    public func setOnlyCachedFilter(_ enabled: Bool) { discover.onlyCachedFilter = enabled }
    public var visibleDiscoverItems: [RemoteMediaItem] { discover.onlyCachedFilter ? discover.items.filter { item in cachedSongs.contains { $0.serverId == item.serverId && $0.remotePath == item.remotePath && $0.downloadStatus == "COMPLETED" } } : discover.items }
    public func searchSongs(_ query: String) { discover.searchQuery = query; discover.isBrowseMode = false; searchTask?.cancel(); searchTask = Task { guard let server = activeServer else { return }; discover.isLoading = true; defer { discover.isLoading = false }; do { try await Task.sleep(nanoseconds: 250_000_000); discover.items = try await openList.searchMedia(server: server, keyword: query); discover.error = nil } catch is CancellationError { } catch { discover.error = error.localizedDescription } } }
    public func startIndexing() { guard let server = activeServer else { return }; perform { let rows = try await self.openList.indexRecursively(server: server) { status in await MainActor.run { self.indexStatus = status } }; try await self.database.saveIndex(rows); self.toastMessage = "已索引 \(rows.count) 首" } }
    public func playRemoteVideo(_ item: RemoteMediaItem) { if item.isDirectory { browseDirectory(item.remotePath); return }; perform { guard let server = self.servers.first(where: { $0.id == item.serverId }) else { throw NeonError.invalid("服务器不存在") }; let endpoint = try await self.openList.resolveStreamEndpoint(server: server, remotePath: item.remotePath); self.playVideo(UnifiedVideoItem(mediaKey: "openlist:\(item.serverId):\(item.remotePath)", sourceType: .OPENLIST, title: item.title, subtitle: item.artist, streamUrl: endpoint.url.absoluteString, authHeader: endpoint.headers["Authorization"], serverId: item.serverId, remotePath: item.remotePath)) } }
    private func ensureCached(_ item: RemoteMediaItem) async throws -> CachedSongEntity {
        try await database.transaction { state in
            if let row = state.cachedSongs.first(where: { $0.serverId == item.serverId && $0.remotePath == item.remotePath }) { return row }
            let row = CachedSongEntity(id: (state.cachedSongs.map(\.id).max() ?? 0) + 1, serverId: item.serverId, remotePath: item.remotePath, fileName: item.name, title: item.title, artist: item.artist, sizeBytes: item.sizeBytes)
            state.cachedSongs.append(row); return row
        }
    }
    public func enqueueSong(_ item: RemoteMediaItem, username: String? = nil, pinToTop: Bool = false) { perform { let song = try await self.ensureCached(item); try await self.enqueueCachedSongNow(song, username: username, pin: pinToTop) } }
    public func enqueueCachedSong(_ song: CachedSongEntity, username: String? = nil, pinToTop: Bool = false) { perform { try await self.enqueueCachedSongNow(song, username: username, pin: pinToTop) } }
    private func enqueueCachedSongNow(_ song: CachedSongEntity, username: String?, pin: Bool) async throws {
        // The database transaction serializes concurrent LAN/UI order requests.
        try await database.transaction { state in
            var engine = KtvQueueEngine(items: state.queueItems, singerStats: state.singerSongStats, fairRoundRobinEnabled: settings.fairRoundRobinEnabled)
            _ = engine.enqueue(QueueItemEntity(cachedSongId: song.id, serverId: song.serverId, remotePath: song.remotePath, title: song.title, artist: song.artist, orderedBy: username ?? settings.defaultUsername, isPinned: pin))
            state.queueItems = engine.items; state.singerSongStats = engine.singerStats
        }
        await refreshDatabase()
        if let server = servers.first(where: { $0.id == song.serverId }) { try await cacheManager.enqueue(song, server: server) }
        if !queueItems.contains(where: { $0.status == "PLAYING" }) { playQueueFirst() }
    }
    private func persistQueue() async throws { let items = queueEngine.items, stats = queueEngine.singerStats; try await database.transaction { $0.queueItems = items; $0.singerSongStats = stats }; await refreshDatabase() }
    public func pinQueueItem(id: Int64) { perform { self.queueEngine.pin(id: id); try await self.persistQueue() } }
    public func removeQueueItem(id: Int64) { let playing = queueItems.first { $0.id == id }?.status == "PLAYING"; perform { self.queueEngine.remove(id: id); try await self.persistQueue(); if playing { self.playQueueFirst() } } }
    public func clearQueue() { perform { self.queueEngine.clear(); try await self.persistQueue(); self.playerEngine.stop() } }
    private func playQueueFirst() {
        guard let item = queueItems.first, let song = cachedSongs.first(where: { $0.id == item.cachedSongId }) else { playerEngine.stop(); return }
        perform {
            self.queueEngine.markPlaying(id: item.id); try await self.persistQueue()
            let url: URL, headers: [String: String]
            if let path = song.localVideoPath, FileManager.default.fileExists(atPath: path) { url = URL(fileURLWithPath: path); headers = [:] }
            else { guard let server = self.servers.first(where: { $0.id == song.serverId }) else { throw NeonError.invalid("曲库服务器已删除") }; let endpoint = try await self.openList.resolveStreamEndpoint(server: server, remotePath: song.remotePath); url = endpoint.url; headers = endpoint.headers }
            self.subtitleSheet.targetSongId = song.id
            self.subtitleCues = song.localSubtitlePath.flatMap { try? String(contentsOfFile: $0, encoding: .utf8) }.map { SubtitleParser.parse($0, formatHint: song.subtitleFormat) } ?? []; self.subtitleOffsetMs = song.subtitleOffsetMs
            try await self.playerEngine.load(MediaPlaybackRequest(url: url, headers: headers, title: song.title, artist: song.artist)); self.playerEngine.setVocalChannel(.LEFT_ONLY)
        }
    }
    public func setFairRoundRobin(_ enabled: Bool) { editSettings { $0.fairRoundRobinEnabled = enabled } }
    public func addPersonalPlaylist(title: String, artist: String, username: String? = nil, note: String = "", remotePath: String? = nil, serverId: Int64? = nil) { perform { try await self.database.transaction { state in guard !state.personalPlaylists.contains(where: { $0.username == (username ?? self.settings.defaultUsername) && MediaFileParser.normalizeSongKey(title: $0.title, artist: $0.artist) == MediaFileParser.normalizeSongKey(title: title, artist: artist) }) else { return }; state.personalPlaylists.append(PersonalPlaylistItemEntity(id: (state.personalPlaylists.map(\.id).max() ?? 0) + 1, username: username ?? self.settings.defaultUsername, title: title, artist: artist, note: note, preferredRemotePath: remotePath)) }; await self.refreshDatabase() } }
    public func removePersonalPlaylist(id: Int64) { perform { try await self.database.transaction { $0.personalPlaylists.removeAll { $0.id == id } }; await self.refreshDatabase() } }
    public func quickOrderPlaylist(_ item: PersonalPlaylistItemEntity) { if let path = item.preferredRemotePath, let server = activeServer?.id { enqueueSong(RemoteMediaItem(serverId: server, remotePath: path, name: (path as NSString).lastPathComponent, title: item.title, artist: item.artist), username: item.username) } else { searchSongs(item.artist + " " + item.title); selectedTab = .DISCOVER } }
    public func downloadSong(_ item: RemoteMediaItem) { perform { let song = try await self.ensureCached(item); guard let server = self.servers.first(where: { $0.id == item.serverId }) else { return }; try await self.cacheManager.enqueue(song, server: server); await self.refreshDatabase() } }
    public func retryDownload(_ song: CachedSongEntity) { perform { guard let server = self.servers.first(where: { $0.id == song.serverId }) else { return }; try await self.cacheManager.enqueue(song, server: server) } }
    public func deleteCache(songId: Int64) { perform { try await self.cacheManager.deleteCache(songId: songId); await self.refreshDatabase() } }
    public func openSubtitleSheet(songId: Int64? = nil) { subtitleSheet = SubtitleSheetState(isOpen: true, targetSongId: songId ?? activeCachedSong?.id, query: activeCachedSong?.title ?? videoHub.currentVideo?.title ?? "") }
    public func closeSubtitleSheet() { subtitleSheet.isOpen = false }
    public func searchSubtitles(_ query: String) { subtitleSheet.query = query; subtitleSheet.isSearching = true; perform { defer { self.subtitleSheet.isSearching = false }; var candidates: [SubtitleCandidate] = []; if let server = self.activeServer { if let song = self.currentCachedSong { candidates += (try? await self.subtitleSearch.findSameDirectorySubtitles(server: server, videoRemotePath: song.remotePath)) ?? [] }; candidates += (try? await self.subtitleSearch.searchOpenListSubtitles(server: server, keyword: query)) ?? [] }; candidates += (try? await self.subtitleSearch.searchLrcLibOnline(query: query)) ?? []; self.subtitleSheet.candidates = candidates; self.subtitleSheet.statusMessage = "找到 \(candidates.count) 个字幕" } }
    public func selectSubtitle(_ candidate: SubtitleCandidate) { perform { let text: String; if let raw = candidate.rawContent { text = raw } else if let path = candidate.remotePath, let id = candidate.serverId, let server = self.servers.first(where: { $0.id == id }) { text = try await self.openList.downloadSubtitleText(server: server, remotePath: path) } else { throw NeonError.invalid("字幕没有可用内容") }; try await self.setExternalSubtitle(text, format: candidate.format, source: candidate.sourceType.rawValue); self.subtitleSheet.isOpen = false } }
    public func dismissResumeNotice() { videoHub.resumeNoticeMs = 0 }
    public func playCinemaPlaylistIndex(_ index: Int) {
        guard videoHub.activePlaylist.indices.contains(index) else { return }
        playVideo(videoHub.activePlaylist[index], playlist: videoHub.activePlaylist)
    }
    public func playFromWatchHistory(_ history: VideoWatchHistoryEntity) {
        let source = VideoSourceType.fromStorage(history.sourceType)
        if source == .LOCAL, let video = localVideos.first(where: { "local:\($0.id)" == history.mediaKey }) {
            playLocalVideo(video)
            return
        }
        if history.mediaKey.hasPrefix("cache:"), let song = cachedSongs.first(where: { "cache:\($0.id)" == history.mediaKey }), let path = song.localVideoPath, FileManager.default.fileExists(atPath: path) {
            playCachedSongOffline(song)
            return
        }
        if source == .OPENLIST, let serverId = history.serverId, let path = history.remotePath {
            perform {
                guard let server = self.servers.first(where: { $0.id == serverId }) else { throw NeonError.invalid("原曲库服务器已删除，请重新选择媒体源") }
                let endpoint = try await self.openList.resolveStreamEndpoint(server: server, remotePath: path)
                self.playVideo(UnifiedVideoItem(mediaKey: history.mediaKey, sourceType: source, title: history.title, subtitle: history.subtitle, streamUrl: endpoint.url.absoluteString, authHeader: endpoint.headers["Authorization"], artworkUrl: history.artworkUrl, durationMs: history.durationMs, serverId: serverId, remotePath: path))
            }
            return
        }
        if source == .JELLYFIN, let id = history.jellyfinItemId {
            perform {
                let config = self.settings.jellyfinConfig
                let url = try self.jellyfin.streamURL(config: config, itemId: id, video: true)
                self.playVideo(UnifiedVideoItem(mediaKey: history.mediaKey, sourceType: source, title: history.title, subtitle: history.subtitle, streamUrl: url.absoluteString, authHeader: config.apiKey.isEmpty ? nil : "MediaBrowser Token=\"\(config.apiKey)\"", artworkUrl: history.artworkUrl, durationMs: history.durationMs, jellyfinItemId: id))
            }
            return
        }
        let item = UnifiedVideoItem(
            mediaKey: history.mediaKey,
            sourceType: source,
            title: history.title,
            subtitle: history.subtitle,
            streamUrl: source != .LOCAL ? history.streamOrUri : nil,
            contentUri: source == .LOCAL ? history.streamOrUri : nil,
            artworkUrl: history.artworkUrl,
            durationMs: history.durationMs,
            serverId: history.serverId,
            remotePath: history.remotePath,
            jellyfinItemId: history.jellyfinItemId
        )
        playVideo(item)
    }
    public func deleteWatchHistory(mediaKey: String) {
        perform {
            try await self.database.transaction { $0.videoWatchHistory.removeAll { $0.mediaKey == mediaKey } }
            await self.refreshDatabase()
        }
    }
    public func clearWatchHistory() {
        perform {
            try await self.database.transaction { $0.videoWatchHistory.removeAll() }
            await self.refreshDatabase()
        }
    }
    public func playQueueItemNow(id: Int64) {
        perform {
            self.queueEngine.pin(id: id)
            try await self.persistQueue()
            if self.queueItems.first?.id != id {
                _ = self.queueEngine.advance()
                try await self.persistQueue()
            }
            self.playQueueFirst()
        }
    }
    public func updatePersonalPlaylist(id: Int64, title: String, artist: String, username: String, note: String) {
        perform {
            try await self.database.transaction { state in
                if let i = state.personalPlaylists.firstIndex(where: { $0.id == id }) {
                    state.personalPlaylists[i].title = title.trimmed
                    state.personalPlaylists[i].artist = artist.trimmed
                    state.personalPlaylists[i].username = username.trimmed.isEmpty ? self.settings.defaultUsername : username.trimmed
                    state.personalPlaylists[i].note = note.trimmed
                }
            }
            await self.refreshDatabase()
        }
    }
    public func playCachedSongOffline(_ song: CachedSongEntity) {
        guard let path = song.localVideoPath, FileManager.default.fileExists(atPath: path) else {
            enqueueCachedSong(song)
            return
        }
        playVideo(UnifiedVideoItem(mediaKey: "cache:\(song.id)", sourceType: .OPENLIST, title: song.title, subtitle: song.artist, localFilePath: path, cachedSongId: song.id, serverId: song.serverId, remotePath: song.remotePath))
    }
    public func cancelAllDownloads() {
        perform {
            await self.cacheManager.cancelAll()
            try await self.database.transaction { state in
                for i in state.cachedSongs.indices where ["QUEUED", "DOWNLOADING"].contains(state.cachedSongs[i].downloadStatus) {
                    state.cachedSongs[i].downloadStatus = DownloadStatus.NOT_CACHED.rawValue
                    state.cachedSongs[i].downloadSpeedBytesPerSec = 0
                }
            }
            await self.refreshDatabase()
        }
    }
    public func clearAllCache() {
        perform {
            await self.cacheManager.cancelAll()
            let ids = self.cachedSongs.map(\.id)
            for id in ids { try await self.cacheManager.deleteCache(songId: id) }
            await self.refreshDatabase()
            self.toastMessage = "离线缓存已清空"
        }
    }
    public func playMusicNext(_ track: JellyfinTrack) {
        if music.queue.isEmpty || music.currentIndex < 0 {
            playMusic(track, queue: [track])
            return
        }
        let insertIndex = min(music.queue.count, music.currentIndex + 1)
        music.queue.insert(track, at: insertIndex)
        toastMessage = "已设为下一首播放"
        schedulePersistSession()
    }
    public func playMusicQueueIndex(_ index: Int) {
        guard music.queue.indices.contains(index) else { return }
        music.currentIndex = index
        loadMusicTrack(music.queue[index])
        schedulePersistSession()
    }
    public func clearMusicQueue() {
        pendingRestoredLibraryTrackId = nil
        pendingRestoredPositionMs = 0
        music.queue.removeAll()
        music.currentIndex = -1
        music.audiobookQueueWindow = nil
        music.currentLyrics = []
        playerEngine.stop()
        schedulePersistSession(immediate: true)
    }
    public func mountLocalVideoSubtitle(videoId: Int64, text: String, format: String) async throws {
        let file = root.appendingPathComponent("Subtitles/local-\(videoId).\(format)")
        try FileManager.default.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
        try text.write(to: file, atomically: true, encoding: .utf8)
        try await database.transaction { state in
            guard let i = state.localVideos.firstIndex(where: { $0.id == videoId }) else { throw NeonError.invalid("本地视频不存在") }
            state.localVideos[i].subtitleUri = file.absoluteString
        }
        await refreshDatabase()
        if let video = localVideos.first(where: { $0.id == videoId }) { playLocalVideo(video) }
    }
    public func setExternalSubtitle(_ text: String, format: String, source: String = "LOCAL_CACHE") async throws {
        let parsed = SubtitleParser.parse(text, formatHint: format)
        if appMode == .MUSIC { music.currentLyrics = parsed }
        subtitleCues = parsed
        guard appMode == .VIDEO, let id = subtitleSheet.targetSongId ?? activeCachedSong?.id else { return }
        let file = root.appendingPathComponent("Cache/\(id).\(format)")
        try FileManager.default.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
        try text.write(to: file, atomically: true, encoding: .utf8)
        try await database.transaction { state in
            if let i = state.cachedSongs.firstIndex(where: { $0.id == id }) {
                state.cachedSongs[i].localSubtitlePath = file.path
                state.cachedSongs[i].subtitleFormat = format
                state.cachedSongs[i].subtitleSource = source
            }
        }
        await refreshDatabase()
    }
    public func adjustSubtitleOffset(_ deltaMs: Int64) { subtitleOffsetMs += deltaMs; if let id = activeCachedSong?.id { perform { try await self.database.transaction { state in if let i = state.cachedSongs.firstIndex(where: { $0.id == id }) { state.cachedSongs[i].subtitleOffsetMs = self.subtitleOffsetMs } } } } }
    public func loadMusicHub(userInitiatedRefresh: Bool = false, silentBackgroundRefresh: Bool = false) {
        let c = settings.jellyfinConfig
        guard c.isConfigured else { return }
        let accountScope = ensureCacheAccountScope(c)
        if userInitiatedRefresh {
            libraryCatalogCache.clear()
            collectionDetailCache.clear()
        }
        libraryLoadTask?.cancel()
        librarySectionLoadTask?.cancel()
        libraryLoadEpoch += 1
        let requestEpoch = libraryLoadEpoch

        if !silentBackgroundRefresh {
            hydrateOfflineCatalogIfNeeded()
            music.isLoading = true
            music.connectionStatus = .SYNCING
        }

        libraryLoadTask = Task { [weak self] in
            guard let self else { return }
            defer {
                if self.libraryLoadEpoch == requestEpoch {
                    self.music.isLoading = false
                }
            }
            await self.hydrateLocalFavorites(config: c)
            guard self.libraryLoadEpoch == requestEpoch && !Task.isCancelled else { return }
            do {
                let libs = try await self.jellyfin.fetchMediaLibraries(c)
                guard self.libraryLoadEpoch == requestEpoch && !Task.isCancelled else { return }
                self.music.libraries = libs
                if let sel = self.music.selectedLibraryId, !libs.contains(where: { $0.id == sel }) {
                    self.music.selectedLibraryId = nil
                }
                let libId = self.music.selectedLibraryId
                let includeFolders = self.isCurrentLibraryAudiobookLike
                let isActiveAudiobook = self.isSelectedLibrarySpecificallyAudiobook
                let needsArtists = !isActiveAudiobook && self.music.librarySection == .ARTISTS
                let albumSort = self.music.libraryAlbumSort
                let artistSort = self.music.libraryArtistSort

                async let dailyTask = self.jellyfin.fetchDailyRecommendations(c, parentId: libId)
                async let recentTask = try? self.jellyfin.fetchResumeAndRecent(c, parentId: libId)
                async let latestTask = try? self.jellyfin.fetchLatestAdditions(c, parentId: libId)
                async let playlistTask = try? self.jellyfin.fetchPlaylists(c)
                async let albumPageTask = try? self.jellyfin.fetchAlbumsPaged(
                    c,
                    parentId: libId,
                    includeFolders: includeFolders,
                    startIndex: 0,
                    limit: 60,
                    sortBy: includeFolders ? nil : albumSort.jellyfinSortBy,
                    sortOrder: includeFolders ? nil : albumSort.jellyfinSortOrder
                )
                async let artistPageTask: JellyfinPage<JellyfinArtist>? = needsArtists
                    ? (try? await self.jellyfin.fetchArtistsPaged(
                        c,
                        parentId: libId,
                        startIndex: 0,
                        limit: 60,
                        sortBy: artistSort.jellyfinSortBy,
                        sortOrder: artistSort.jellyfinSortOrder
                    ))
                    : nil
                async let latestEpisodesTask: JellyfinPage<JellyfinTrack>? = isActiveAudiobook
                    ? (try? await self.jellyfin.fetchTracksPaged(
                        c,
                        parentId: libId,
                        startIndex: 0,
                        limit: 24,
                        sortOrder: "Descending",
                        sortBy: "DateCreated,SortName"
                    ))
                    : nil

                let daily = (try? await dailyTask) ?? self.music.dailyPicks
                let recent = (await recentTask) ?? self.music.recentTracks
                let latest = (await latestTask) ?? self.music.latestAlbums
                let playlists = (await playlistTask) ?? self.music.playlists
                let albumPage = await albumPageTask
                let artistPage = await artistPageTask
                let episodesPage = await latestEpisodesTask

                guard self.libraryLoadEpoch == requestEpoch && !Task.isCancelled else { return }

                self.music.dailyPicks = daily
                self.music.recentTracks = recent
                self.music.latestAlbums = latest
                self.music.playlists = playlists
                if let albumPage {
                    self.music.albums = albumPage.items
                    self.music.albumsTotalCount = albumPage.totalCount
                    self.music.hasMoreAlbums = albumPage.hasMore
                }
                if let artistPage {
                    self.music.artists = self.enrichArtistsFromCurrentCatalog(artistPage.items)
                    self.music.artistsTotalCount = artistPage.totalCount
                    self.music.hasMoreArtists = artistPage.hasMore
                }
                if let episodesPage {
                    self.music.tracks = episodesPage.items
                    self.music.tracksTotalCount = episodesPage.totalCount
                    self.music.hasMoreTracks = episodesPage.hasMore
                }
                await self.syncAndMergeFavorites(config: c)
                guard self.libraryLoadEpoch == requestEpoch && !Task.isCancelled else { return }

                let nowMs = Date.nowMilliseconds
                self.music.error = nil
                self.music.connectionStatus = .ONLINE
                self.music.isOfflineFallback = false
                self.music.lastSyncAtMs = nowMs

                let snapshot = LibraryCatalogSnapshot(
                    libraryId: libId,
                    playlists: self.music.playlists,
                    dailyPicks: self.music.dailyPicks,
                    recentTracks: self.music.recentTracks,
                    latestAlbums: self.music.latestAlbums,
                    artists: self.music.artists,
                    artistsTotalCount: self.music.artistsTotalCount,
                    hasMoreArtists: self.music.hasMoreArtists,
                    albums: self.music.albums,
                    albumsTotalCount: self.music.albumsTotalCount,
                    hasMoreAlbums: self.music.hasMoreAlbums,
                    tracks: self.music.tracks,
                    tracksTotalCount: self.music.tracksTotalCount,
                    hasMoreTracks: self.music.hasMoreTracks,
                    cachedAtMs: nowMs
                )
                self.libraryCatalogCache.put(
                    MediaCacheKeys.libraryKey(accountScope: accountScope, libraryId: libId),
                    value: snapshot
                )
                self.persistOfflineCatalogSnapshot()
                self.refreshMusicCacheStats()
            } catch is CancellationError {
            } catch {
                guard self.libraryLoadEpoch == requestEpoch && !Task.isCancelled else { return }
                if !silentBackgroundRefresh && !self.fallbackToOfflineCatalogIfAvailable(error: error) {
                    self.music.connectionStatus = .OFFLINE
                    self.music.error = error.localizedDescription
                    self.report(error)
                }
            }
        }
    }
    public func selectMusicLibrary(id: String?) {
        performSelectMusicLibrary(id: id)
    }
    public func refreshDailyPicks() {
        music.isRefreshingDaily = true
        perform {
            defer { self.music.isRefreshingDaily = false }
            self.music.dailyPicks = try await self.jellyfin.fetchDailyRecommendations(self.settings.jellyfinConfig, parentId: self.music.selectedLibraryId)
            self.reconcileFavoriteFlags()
        }
    }
    public func setMusicLibrarySection(_ section: MusicLibrarySection) {
        cancelDrillDownAndPaginationTasks()
        collectionLoadEpoch += 1
        music.selectedArtist = nil
        music.selectedArtistAlbums = []
        music.selectedAlbum = nil
        music.selectedPlaylist = nil
        music.detailSearchQuery = ""
        clearCollectionDetailState()
        music.librarySection = section
        schedulePersistSession()

        librarySectionLoadTask?.cancel()
        let requestEpoch = libraryLoadEpoch
        let activeLibId = music.selectedLibraryId
        let c = settings.jellyfinConfig
        let accountScope = ensureCacheAccountScope(c)

        librarySectionLoadTask = Task { [weak self] in
            guard let self else { return }
            do {
                switch section {
                case .ARTISTS:
                    let artistSort = self.music.libraryArtistSort
                    let page = try await self.jellyfin.fetchArtistsPaged(
                        c,
                        parentId: activeLibId,
                        startIndex: 0,
                        limit: 60,
                        sortBy: artistSort.jellyfinSortBy,
                        sortOrder: artistSort.jellyfinSortOrder
                    )
                    guard self.libraryLoadEpoch == requestEpoch && self.music.selectedLibraryId == activeLibId && !Task.isCancelled else { return }
                    self.music.artists = self.enrichArtistsFromCurrentCatalog(page.items)
                    self.music.artistsTotalCount = page.totalCount
                    self.music.hasMoreArtists = page.hasMore
                case .ALBUMS:
                    let includeFolders = self.isCurrentLibraryAudiobookLike
                    let albumSort = self.music.libraryAlbumSort
                    let page = try await self.jellyfin.fetchAlbumsPaged(
                        c,
                        parentId: activeLibId,
                        includeFolders: includeFolders,
                        startIndex: 0,
                        limit: 60,
                        sortBy: includeFolders ? nil : albumSort.jellyfinSortBy,
                        sortOrder: includeFolders ? nil : albumSort.jellyfinSortOrder
                    )
                    guard self.libraryLoadEpoch == requestEpoch && self.music.selectedLibraryId == activeLibId && !Task.isCancelled else { return }
                    self.music.albums = page.items
                    self.music.albumsTotalCount = page.totalCount
                    self.music.hasMoreAlbums = page.hasMore
                case .PLAYLISTS:
                    let lists = try await self.jellyfin.fetchPlaylists(c)
                    guard self.libraryLoadEpoch == requestEpoch && !Task.isCancelled else { return }
                    self.music.playlists = lists
                case .FAVORITES:
                    await self.syncAndMergeFavorites(config: c)
                }
                guard self.libraryLoadEpoch == requestEpoch && self.music.selectedLibraryId == activeLibId && !Task.isCancelled else { return }
                let libKey = MediaCacheKeys.libraryKey(accountScope: accountScope, libraryId: activeLibId)
                if var cached = self.libraryCatalogCache.get(libKey) {
                    cached.artists = self.music.artists
                    cached.artistsTotalCount = self.music.artistsTotalCount
                    cached.hasMoreArtists = self.music.hasMoreArtists
                    cached.albums = self.music.albums
                    cached.albumsTotalCount = self.music.albumsTotalCount
                    cached.hasMoreAlbums = self.music.hasMoreAlbums
                    cached.playlists = self.music.playlists
                    self.libraryCatalogCache.put(libKey, value: cached)
                }
            } catch is CancellationError {
            } catch {
                guard self.libraryLoadEpoch == requestEpoch && !Task.isCancelled else { return }
                self.report(error)
            }
        }
    }
    public func setMusicLayout(_ layout: MusicLibraryDisplayLayout) { music.libraryDisplayLayout = layout }
    public func searchMusic(_ query: String) {
        music.searchQuery = query
        perform {
            let page = try await self.jellyfin.fetchTracksPaged(self.settings.jellyfinConfig, parentId: self.music.selectedLibraryId, searchTerm: query, startIndex: 0, limit: 150)
            self.music.tracks = page.items
            self.music.tracksTotalCount = page.totalCount
            self.music.hasMoreTracks = page.hasMore
            self.reconcileFavoriteFlags()
        }
    }
    public func openArtist(_ artist: JellyfinArtist) {
        cancelDrillDownAndPaginationTasks()
        collectionLoadEpoch += 1
        let requestEpoch = collectionLoadEpoch
        let cfg = settings.jellyfinConfig
        let scope = ensureCacheAccountScope(cfg)
        let effectiveTrackSort: MediaListSortOption = music.collectionTrackSort == .DEFAULT_ORDER ? .RATING : music.collectionTrackSort
        let effectiveAlbumSort: MediaListSortOption = music.artistAlbumSort == .DEFAULT_ORDER ? .RATING : music.artistAlbumSort
        let cacheKey = MediaCacheKeys.artistKey(accountScope: scope, artistId: artist.id, sortKey: effectiveTrackSort.rawValue)
        let cached = collectionDetailCache.get(cacheKey)
        let favIds = Set(music.favoriteTracks.map(\.id))

        music.selectedArtist = artist
        music.selectedAlbum = nil
        music.selectedPlaylist = nil
        music.detailSearchQuery = ""
        music.collectionTrackSort = effectiveTrackSort
        music.artistAlbumSort = effectiveAlbumSort
        playlistOriginalTrackOrder = [:]
        audiobookDetail = AudiobookDetailState()
        music.activeCollectionKey = cacheKey
        music.isLoadingMoreCollectionTracks = false

        if let cached {
            music.selectedArtistAlbums = MediaListSorter.sortAlbums(cached.artistAlbums, option: effectiveAlbumSort)
            music.collectionTracks = reconcileTrackList(cached.tracks, favIds: favIds)
            music.collectionTracksTotalCount = cached.totalCount
            music.hasMoreCollectionTracks = cached.hasMore
            music.isLoadingCollection = false
            updateKnownArtistCounts(
                artistId: artist.id,
                songCount: max(cached.totalCount, cached.tracks.count),
                albumCount: cached.artistAlbums.count
            )
            if !collectionDetailCache.isStale(cached) {
                return
            }
        } else {
            music.selectedArtistAlbums = []
            music.collectionTracks = []
            music.collectionTracksTotalCount = 0
            music.hasMoreCollectionTracks = false
            music.isLoadingCollection = true
        }

        let silentRevalidate = cached != nil
        collectionLoadTask = Task { [weak self] in
            guard let self else { return }
            do {
                async let albumsTask = self.jellyfin.fetchAlbumsPaged(
                    cfg,
                    artistId: artist.id,
                    startIndex: 0,
                    limit: 60,
                    sortBy: effectiveAlbumSort.jellyfinSortBy,
                    sortOrder: effectiveAlbumSort.jellyfinSortOrder
                )
                async let tracksTask = self.jellyfin.fetchTracksPaged(
                    cfg,
                    artistId: artist.id,
                    startIndex: 0,
                    limit: 150,
                    sortOrder: effectiveTrackSort.jellyfinSortOrder,
                    sortBy: effectiveTrackSort.jellyfinSortBy
                )
                let (albumsPage, tracksPage) = try await (albumsTask, tracksTask)
                guard self.collectionLoadEpoch == requestEpoch && self.music.selectedArtist?.id == artist.id && !Task.isCancelled else { return }
                let latestFavs = Set(self.music.favoriteTracks.map(\.id))
                var reconciled = self.reconcileTrackList(tracksPage.items, favIds: latestFavs)
                if !tracksPage.hasMore && effectiveTrackSort != .RECENT {
                    reconciled = MediaListSorter.sortTracks(reconciled, option: effectiveTrackSort, preferTrackIndexFallback: false)
                }
                let sortedAlbums = effectiveAlbumSort == .RECENT
                    ? albumsPage.items
                    : MediaListSorter.sortAlbums(albumsPage.items, option: effectiveAlbumSort)
                let snap = CollectionDetailSnapshot(
                    key: cacheKey,
                    tracks: reconciled,
                    totalCount: tracksPage.totalCount,
                    hasMore: tracksPage.hasMore,
                    artistAlbums: sortedAlbums
                )
                self.collectionDetailCache.put(cacheKey, value: snap)
                self.music.selectedArtistAlbums = sortedAlbums
                self.music.collectionTracks = reconciled
                self.music.collectionTracksTotalCount = tracksPage.totalCount
                self.music.hasMoreCollectionTracks = tracksPage.hasMore
                self.music.isLoadingCollection = false
                self.updateKnownArtistCounts(
                    artistId: artist.id,
                    songCount: max(tracksPage.totalCount, reconciled.count),
                    albumCount: max(albumsPage.totalCount, sortedAlbums.count)
                )
            } catch is CancellationError {
            } catch {
                guard self.collectionLoadEpoch == requestEpoch && self.music.selectedArtist?.id == artist.id && !Task.isCancelled else { return }
                self.music.isLoadingCollection = false
                if !silentRevalidate {
                    self.report(error)
                }
            }
        }
    }

    public static func splitArtistTokensForCounting(_ raw: String) -> [String] {
        let cleaned = raw.trimmed
        guard !cleaned.isEmpty, cleaned != "未知歌手" else { return [] }
        let normalized = cleaned
            .replacingOccurrences(of: "feat.", with: ",", options: .caseInsensitive)
            .replacingOccurrences(of: "ft.", with: ",", options: .caseInsensitive)
            .replacingOccurrences(of: "、", with: ",")
            .replacingOccurrences(of: "，", with: ",")
            .replacingOccurrences(of: "；", with: ",")
            .replacingOccurrences(of: ";", with: ",")
            .replacingOccurrences(of: "/", with: ",")
            .replacingOccurrences(of: "&", with: ",")
            .replacingOccurrences(of: "×", with: ",")
        var seen = Set<String>()
        var result: [String] = []
        for part in normalized.split(separator: ",") {
            let token = String(part).trimmed.lowercased()
            if !token.isEmpty && token != "未知歌手" && seen.insert(token).inserted {
                result.append(token)
            }
        }
        return result
    }

    public static func enrichArtistsWithKnownCounts(
        incoming: [JellyfinArtist],
        existing: [JellyfinArtist] = [],
        albums: [JellyfinAlbum] = [],
        tracks: [JellyfinTrack] = []
    ) -> [JellyfinArtist] {
        guard !incoming.isEmpty else { return incoming }
        var existingById: [String: JellyfinArtist] = [:]
        var existingByName: [String: JellyfinArtist] = [:]
        for item in existing {
            if !item.id.trimmed.isEmpty {
                if let cur = existingById[item.id] {
                    existingById[item.id] = JellyfinArtist(
                        id: cur.id,
                        name: cur.name,
                        imageUrl: cur.imageUrl,
                        albumCount: max(cur.albumCount, item.albumCount),
                        songCount: max(cur.songCount, item.songCount),
                        overview: cur.overview,
                        communityRating: cur.communityRating ?? item.communityRating
                    )
                } else {
                    existingById[item.id] = item
                }
            }
            let norm = item.name.trimmed.lowercased()
            if !norm.isEmpty {
                if let cur = existingByName[norm] {
                    existingByName[norm] = JellyfinArtist(
                        id: cur.id,
                        name: cur.name,
                        imageUrl: cur.imageUrl,
                        albumCount: max(cur.albumCount, item.albumCount),
                        songCount: max(cur.songCount, item.songCount),
                        overview: cur.overview,
                        communityRating: cur.communityRating ?? item.communityRating
                    )
                } else {
                    existingByName[norm] = item
                }
            }
        }

        var seenAlbumIds = Set<String>()
        var albumCountByName: [String: Int] = [:]
        var albumSongCountByName: [String: Int] = [:]
        for album in albums {
            let dedupKey = album.id.trimmed.isEmpty ? "\(album.name)|\(album.artist)" : album.id
            guard seenAlbumIds.insert(dedupKey).inserted else { continue }
            for token in splitArtistTokensForCounting(album.artist) {
                albumCountByName[token, default: 0] += 1
                if album.songCount > 0 {
                    albumSongCountByName[token, default: 0] += album.songCount
                }
            }
        }

        var seenTrackIds = Set<String>()
        var trackCountByName: [String: Int] = [:]
        for track in tracks where !track.isChartPreview {
            let dedupKey = track.id.trimmed.isEmpty ? "\(track.title)|\(track.artist)" : track.id
            guard seenTrackIds.insert(dedupKey).inserted else { continue }
            for token in splitArtistTokensForCounting(track.artist) {
                trackCountByName[token, default: 0] += 1
            }
        }

        return incoming.map { artist in
            let norm = artist.name.trimmed.lowercased()
            let prev = existingById[artist.id] ?? existingByName[norm]
            let resolvedAlbumCount = max(
                artist.albumCount,
                prev?.albumCount ?? 0,
                albumCountByName[norm] ?? 0
            )
            let resolvedSongCount = max(
                artist.songCount,
                prev?.songCount ?? 0,
                albumSongCountByName[norm] ?? 0,
                trackCountByName[norm] ?? 0
            )
            let resolvedRating = artist.communityRating ?? prev?.communityRating
            guard resolvedAlbumCount != artist.albumCount
                    || resolvedSongCount != artist.songCount
                    || resolvedRating != artist.communityRating else {
                return artist
            }
            var copy = artist
            copy.albumCount = resolvedAlbumCount
            copy.songCount = resolvedSongCount
            copy.communityRating = resolvedRating
            return copy
        }
    }

    internal func enrichArtistsFromCurrentCatalog(_ incoming: [JellyfinArtist]) -> [JellyfinArtist] {
        Self.enrichArtistsWithKnownCounts(
            incoming: incoming,
            existing: music.artists + mediaSearch.musicArtists,
            albums: music.albums + music.latestAlbums + mediaSearch.musicAlbums,
            tracks: music.tracks + music.dailyPicks + music.recentTracks + music.favoriteTracks + mediaSearch.musicTracks
        )
    }

    internal func updateKnownArtistCounts(artistId: String, songCount: Int, albumCount: Int) {
        let cleanId = artistId.trimmed
        guard !cleanId.isEmpty, (songCount > 0 || albumCount > 0) else { return }

        if var selected = music.selectedArtist, selected.id == cleanId {
            let nextSongs = max(selected.songCount, songCount)
            let nextAlbums = max(selected.albumCount, albumCount)
            if nextSongs != selected.songCount || nextAlbums != selected.albumCount {
                selected.songCount = nextSongs
                selected.albumCount = nextAlbums
                music.selectedArtist = selected
            }
        }

        var updatedMusicArtists = false
        for i in music.artists.indices where music.artists[i].id == cleanId {
            let nextSongs = max(music.artists[i].songCount, songCount)
            let nextAlbums = max(music.artists[i].albumCount, albumCount)
            if nextSongs != music.artists[i].songCount || nextAlbums != music.artists[i].albumCount {
                music.artists[i].songCount = nextSongs
                music.artists[i].albumCount = nextAlbums
                updatedMusicArtists = true
            }
        }

        for i in mediaSearch.musicArtists.indices where mediaSearch.musicArtists[i].id == cleanId {
            let nextSongs = max(mediaSearch.musicArtists[i].songCount, songCount)
            let nextAlbums = max(mediaSearch.musicArtists[i].albumCount, albumCount)
            if nextSongs != mediaSearch.musicArtists[i].songCount || nextAlbums != mediaSearch.musicArtists[i].albumCount {
                mediaSearch.musicArtists[i].songCount = nextSongs
                mediaSearch.musicArtists[i].albumCount = nextAlbums
            }
        }

        if updatedMusicArtists {
            let scope = ensureCacheAccountScope(settings.jellyfinConfig)
            let libKey = MediaCacheKeys.libraryKey(accountScope: scope, libraryId: music.selectedLibraryId)
            if var cached = libraryCatalogCache.get(libKey) {
                cached.artists = music.artists
                libraryCatalogCache.put(libKey, value: cached)
            }
        }
    }
    public func openAlbum(_ album: JellyfinAlbum) {
        if isAudiobookAlbum(album) {
            openAudiobookDetail(album)
            return
        }
        cancelDrillDownAndPaginationTasks()
        collectionLoadEpoch += 1
        let requestEpoch = collectionLoadEpoch
        let cfg = settings.jellyfinConfig
        let scope = ensureCacheAccountScope(cfg)
        let trackSort = music.collectionTrackSort
        let cacheKey = MediaCacheKeys.albumKey(accountScope: scope, albumId: album.id, sortKey: trackSort.rawValue)
        let cached = collectionDetailCache.get(cacheKey)
        let favIds = Set(music.favoriteTracks.map(\.id))

        music.selectedArtist = nil
        music.selectedArtistAlbums = []
        music.selectedPlaylist = nil
        music.selectedAlbum = album
        music.detailSearchQuery = ""
        playlistOriginalTrackOrder = [:]
        audiobookDetail = AudiobookDetailState()
        music.activeCollectionKey = cacheKey
        music.isLoadingMoreCollectionTracks = false

        if let cached {
            music.collectionTracks = reconcileTrackList(cached.tracks, favIds: favIds)
            music.collectionTracksTotalCount = cached.totalCount
            music.hasMoreCollectionTracks = cached.hasMore
            music.isLoadingCollection = false
            if !collectionDetailCache.isStale(cached) {
                return
            }
        } else {
            music.collectionTracks = []
            music.collectionTracksTotalCount = 0
            music.hasMoreCollectionTracks = false
            music.isLoadingCollection = true
        }

        let silentRevalidate = cached != nil
        collectionLoadTask = Task { [weak self] in
            guard let self else { return }
            do {
                let page = try await self.jellyfin.fetchTracksPaged(
                    cfg,
                    albumId: album.id,
                    startIndex: 0,
                    limit: 150,
                    sortOrder: trackSort.jellyfinSortOrder,
                    sortBy: trackSort.jellyfinSortBy
                )
                guard self.collectionLoadEpoch == requestEpoch && self.music.selectedAlbum?.id == album.id && !Task.isCancelled else { return }
                if page.totalCount > 80 || page.items.contains(where: \.isAudiobook) {
                    self.music.selectedAlbum = nil
                    self.clearCollectionDetailState()
                    self.openAudiobookDetail(album, initialTotal: page.totalCount)
                    return
                }
                let latestFavs = Set(self.music.favoriteTracks.map(\.id))
                var reconciled = self.reconcileTrackList(page.items, favIds: latestFavs)
                if !page.hasMore && trackSort != .RECENT {
                    reconciled = MediaListSorter.sortTracks(reconciled, option: trackSort, preferTrackIndexFallback: true)
                }
                let snap = CollectionDetailSnapshot(
                    key: cacheKey,
                    tracks: reconciled,
                    totalCount: page.totalCount,
                    hasMore: page.hasMore
                )
                self.collectionDetailCache.put(cacheKey, value: snap)
                self.music.collectionTracks = reconciled
                self.music.collectionTracksTotalCount = page.totalCount
                self.music.hasMoreCollectionTracks = page.hasMore
                self.music.isLoadingCollection = false
            } catch is CancellationError {
            } catch {
                guard self.collectionLoadEpoch == requestEpoch && self.music.selectedAlbum?.id == album.id && !Task.isCancelled else { return }
                self.music.isLoadingCollection = false
                if !silentRevalidate {
                    self.report(error)
                }
            }
        }
    }
    public func openPlaylist(_ playlist: JellyfinPlaylist) {
        cancelDrillDownAndPaginationTasks()
        collectionLoadEpoch += 1
        let requestEpoch = collectionLoadEpoch
        let cfg = settings.jellyfinConfig
        let scope = ensureCacheAccountScope(cfg)
        let cacheKey = MediaCacheKeys.playlistKey(accountScope: scope, playlistId: playlist.id)
        let cached = collectionDetailCache.get(cacheKey)
        let favIds = Set(music.favoriteTracks.map(\.id))
        let playlistSort: MediaListSortOption = music.collectionTrackSort == .RECENT ? .RATING : music.collectionTrackSort

        music.selectedArtist = nil
        music.selectedArtistAlbums = []
        music.selectedAlbum = nil
        music.selectedPlaylist = playlist
        music.detailSearchQuery = ""
        music.collectionTrackSort = playlistSort
        audiobookDetail = AudiobookDetailState()
        music.activeCollectionKey = cacheKey
        music.isLoadingMoreCollectionTracks = false

        if let cached {
            let reconciled = reconcileTrackList(cached.tracks, favIds: favIds)
            recordPlaylistOriginalOrder(reconciled)
            music.collectionTracks = applyPlaylistTrackSort(reconciled, option: playlistSort)
            music.collectionTracksTotalCount = cached.totalCount
            music.hasMoreCollectionTracks = false
            music.isLoadingCollection = false
            if !collectionDetailCache.isStale(cached) {
                return
            }
        } else {
            playlistOriginalTrackOrder = [:]
            music.collectionTracks = []
            music.collectionTracksTotalCount = 0
            music.hasMoreCollectionTracks = false
            music.isLoadingCollection = true
        }

        let silentRevalidate = cached != nil
        collectionLoadTask = Task { [weak self] in
            guard let self else { return }
            do {
                let items = try await self.jellyfin.fetchPlaylistTracks(cfg, playlistId: playlist.id)
                guard self.collectionLoadEpoch == requestEpoch && self.music.selectedPlaylist?.id == playlist.id && !Task.isCancelled else { return }
                let latestFavs = Set(self.music.favoriteTracks.map(\.id))
                let reconciled = self.reconcileTrackList(items, favIds: latestFavs)
                let snap = CollectionDetailSnapshot(
                    key: cacheKey,
                    tracks: reconciled,
                    totalCount: reconciled.count,
                    hasMore: false
                )
                self.collectionDetailCache.put(cacheKey, value: snap)
                self.recordPlaylistOriginalOrder(reconciled)
                let activeSort: MediaListSortOption = self.music.collectionTrackSort == .RECENT ? .RATING : self.music.collectionTrackSort
                self.music.collectionTracks = self.applyPlaylistTrackSort(reconciled, option: activeSort)
                self.music.collectionTracksTotalCount = reconciled.count
                self.music.hasMoreCollectionTracks = false
                self.music.isLoadingCollection = false
            } catch is CancellationError {
            } catch {
                guard self.collectionLoadEpoch == requestEpoch && self.music.selectedPlaylist?.id == playlist.id && !Task.isCancelled else { return }
                self.music.isLoadingCollection = false
                if !silentRevalidate {
                    self.report(error)
                }
            }
        }
    }
    public func closeMusicDetail() {
        cancelDrillDownAndPaginationTasks()
        collectionLoadEpoch += 1
        music.selectedArtist = nil
        music.selectedArtistAlbums = []
        music.selectedAlbum = nil
        music.selectedPlaylist = nil
        music.detailSearchQuery = ""
        clearCollectionDetailState()
        audiobookDetail = AudiobookDetailState()
    }
    public func createMusicPlaylist(name: String, tracks: [JellyfinTrack] = [], isPublic: Bool = false, overview: String = "") {
        performCreateMusicPlaylist(name: name, tracks: tracks, isPublic: isPublic, overview: overview)
    }
    public func createMusicPlaylist(_ request: CreatePlaylistRequest) {
        performCreateMusicPlaylist(name: request.name, tracks: request.initialTracks, isPublic: request.isPublic, overview: request.overview)
    }
    public func addToMusicPlaylist(playlistId: String, tracks: [JellyfinTrack]) {
        performAddToMusicPlaylist(playlistId: playlistId, tracks: tracks)
    }
    public func removeFromMusicPlaylist(playlistId: String, track: JellyfinTrack) {
        performRemoveFromMusicPlaylist(playlistId: playlistId, track: track)
    }
    public func deleteMusicPlaylist(id: String) {
        performDeleteMusicPlaylist(id: id)
    }
    public func toggleFavorite(_ track: JellyfinTrack) {
        perform { await self.performToggleFavorite(track) }
    }
    public func instantMix(_ track: JellyfinTrack) { perform { let tracks = try await self.jellyfin.fetchInstantMix(self.settings.jellyfinConfig, itemId: track.id); if let first = tracks.first { self.playMusic(first, queue: tracks) } } }
    public func playMusic(_ track: JellyfinTrack, queue: [JellyfinTrack] = []) {
        pendingRestoredLibraryTrackId = nil
        pendingRestoredPositionMs = 0
        music.audiobookQueueWindow = nil
        music.queue = queue.isEmpty ? [track] : queue; music.currentIndex = music.queue.firstIndex { $0.id == track.id } ?? 0
        loadMusicTrack(track)
        schedulePersistSession()
    }
    internal func loadMusicTrack(_ track: JellyfinTrack, startPositionOverrideMs: Int64? = nil) {
        stopSourcePreviewIfActive()
        pendingRestoredLibraryTrackId = nil
        pendingRestoredPositionMs = 0
        music.currentLyrics = []
        let startPos = max(0, startPositionOverrideMs ?? track.playbackPositionMs)
        let localCachedURL = track.isChartPreview ? nil : audioStreamCache.localFileURL(forTrackId: track.id)

        if !track.isChartPreview, let key = currentOfflineServerKey() {
            offlineCatalogStore.recordPlayedTrack(serverKey: key, track: track)
        }
        if localCachedURL == nil && music.isOfflineFallback && !track.isChartPreview {
            toastMessage = "离线缓存模式：该曲目尚未缓存到本地，请播放带「已缓存」标记的歌曲"
            return
        }

        perform {
            let playURL: URL
            let playHeaders: [String: String]
            if let cachedURL = localCachedURL {
                playURL = cachedURL
                playHeaders = [:]
            } else {
                guard let remoteURL = URL(string: track.streamUrl) else { throw NeonError.invalid("歌曲地址无效") }
                playURL = remoteURL
                playHeaders = track.authHeader.map { ["Authorization": $0] } ?? [:]
                if !track.isChartPreview {
                    self.audioStreamCache.cacheTrackInBackground(trackId: track.id, streamURL: remoteURL, headers: playHeaders)
                }
            }
            try await self.playerEngine.load(MediaPlaybackRequest(url: playURL, headers: playHeaders, title: track.title, artist: track.artist, artworkURL: track.imageUrl.flatMap(URL.init(string:)), audioOnly: true, startPositionMs: startPos))
            self.playerEngine.setSpeed(self.music.playbackSpeed)
            if !track.isChartPreview {
                let cachedLyrics = self.offlineCatalogStore.loadLyrics(trackId: track.id)
                if !cachedLyrics.isEmpty {
                    self.music.currentLyrics = cachedLyrics
                }
                if !self.music.isOfflineFallback {
                    if let remoteLyrics = try? await self.jellyfin.fetchTrackLyrics(self.settings.jellyfinConfig, itemId: track.id), !remoteLyrics.isEmpty {
                        self.music.currentLyrics = remoteLyrics
                        self.offlineCatalogStore.saveLyrics(trackId: track.id, cues: remoteLyrics)
                    }
                    try? await self.jellyfin.reportPlaybackProgress(self.settings.jellyfinConfig, itemId: track.id, positionMs: startPos, paused: false, event: "Start")
                }
            }
        }
    }
    public func enqueueMusic(_ track: JellyfinTrack) { performEnqueueMusicNextUp(track) }
    public func removeMusicQueueItem(index: Int) { guard music.queue.indices.contains(index) else { return }; music.queue.remove(at: index); if index < music.currentIndex { music.currentIndex -= 1 } else if index == music.currentIndex { music.currentIndex = min(index, music.queue.count - 1); if music.queue.indices.contains(music.currentIndex) { playMusicQueueIndex(music.currentIndex) } else { pendingRestoredLibraryTrackId = nil; pendingRestoredPositionMs = 0; playerEngine.stop() } }; schedulePersistSession() }
    public func setMusicPlayMode(_ mode: MusicPlayMode) { music.playMode = mode; schedulePersistSession() }
    public func setSleepTimer(minutes: Int) { music.sleepTimerPresetMinutes = max(0, minutes); music.sleepTimerRemainingSec = max(0, minutes) * 60 }
    public func persistCurrentPlayback() {
        let position = playerState.positionMs, duration = playerState.durationMs, speed = playerState.playbackSpeed
        if appMode == .VIDEO && videoSubMode == .CINEMA, let video = videoHub.currentVideo {
            let history = VideoWatchHistoryEntity(mediaKey: video.mediaKey, sourceType: video.sourceType.rawValue, title: video.title, subtitle: video.subtitle, artworkUrl: video.artworkUrl, streamOrUri: video.contentUri ?? video.streamUrl ?? video.localFilePath ?? "", serverId: video.serverId, remotePath: video.remotePath, jellyfinItemId: video.jellyfinItemId, positionMs: position, durationMs: duration, playbackSpeed: speed, completed: duration > 10000 && Double(position) >= Double(duration) * 0.95)
            videoWatchHistory.removeAll { $0.mediaKey == history.mediaKey }; videoWatchHistory.insert(history, at: 0)
            perform { try await self.database.saveHistory(history); if let id = video.jellyfinItemId { try? await self.jellyfin.reportPlaybackProgress(self.settings.jellyfinConfig, itemId: id, positionMs: position, paused: true) } }
        }
    }
    public func togglePlayPause() {
        if playerState.isPlaying {
            pause()
        } else {
            stopSourcePreviewIfActive()
            resume()
        }
    }
    public func pause() { persistCurrentPlayback(); playerEngine.pause(); schedulePersistSession() }
    public func resume() {
        stopSourcePreviewIfActive()
        if appMode == .MUSIC, let current = music.currentTrack,
           pendingRestoredLibraryTrackId == current.id || playerState.loadedStreamUrl == nil {
            let resumePos = pendingRestoredLibraryTrackId == current.id ? pendingRestoredPositionMs : current.playbackPositionMs
            loadMusicTrack(current, startPositionOverrideMs: resumePos)
            schedulePersistSession()
            return
        }
        playerEngine.play()
        schedulePersistSession()
    }
    public func replay() { seek(toMs: 0); resume() }
    public func seek(toMs: Int64) {
        let clamped = max(0, toMs)
        if appMode == .MUSIC, let current = music.currentTrack, !playerState.isPlaying,
           pendingRestoredLibraryTrackId == current.id || playerState.loadedStreamUrl == nil {
            pendingRestoredLibraryTrackId = current.id
            pendingRestoredPositionMs = clamped
            playerEngine.setPausedSnapshotPosition(positionMs: clamped, durationMs: current.durationMs)
            schedulePersistSession()
            return
        }
        playerEngine.seek(toMs: clamped)
        schedulePersistSession()
    }
    public func setVolume(_ value: Double) { playerEngine.setVolume(value) }
    public func setPlaybackSpeed(_ speed: Double) { playerEngine.setSpeed(speed); if appMode == .MUSIC { music.playbackSpeed = speed; schedulePersistSession() } }
    public func setVocalChannel(_ mode: VocalChannelMode) { playerEngine.setVocalChannel(mode) }
    public func toggleVocal() { setVocalChannel(playerState.vocalChannelMode == .LEFT_ONLY ? .RIGHT_ONLY : .LEFT_ONLY) }
    public func setResizeMode(_ mode: VideoResizeMode) { playerEngine.setResizeMode(mode) }
    public func selectAudioTrack(id: String) { playerEngine.selectAudioTrack(id: id) }
    public func selectSubtitleTrack(id: String?) { playerEngine.selectSubtitleTrack(id: id) }
    public func startPictureInPicture() { playerEngine.startPictureInPicture() }
    public func next() {
        if appMode == .MUSIC {
            playNextMusicTrack()
        } else if videoSubMode == .KTV { perform { _ = self.queueEngine.advance(); try await self.persistQueue(); self.playQueueFirst() } }
        else if videoHub.activePlaylist.indices.contains(videoHub.activePlaylistIndex + 1) { let playlist = videoHub.activePlaylist; playVideo(playlist[videoHub.activePlaylistIndex + 1], playlist: playlist) }
    }
    public func previous() {
        if appMode == .MUSIC && !music.queue.isEmpty {
            playPreviousMusicTrack()
        } else if videoHub.activePlaylist.indices.contains(videoHub.activePlaylistIndex - 1) { let playlist = videoHub.activePlaylist; playVideo(playlist[videoHub.activePlaylistIndex - 1], playlist: playlist) } else { replay() }
    }
    public func startLAN() { do { try lanServer.start(port: settings.lanServerPort, passcode: settings.lanRoomPasscode) } catch { report(error) } }
    public func stopLAN() { lanServer.stop() }
    public func exportBackup(password: String) throws -> String { try EncryptedConfigBackup.encrypt(ConfigBackupBundle(settings: settings, servers: servers), password: password) }
    public func previewBackup(_ payload: String, password: String) throws -> ConfigBackupBundle { try EncryptedConfigBackup.decrypt(payload, password: password) }
    public func applyBackup(_ bundle: ConfigBackupBundle) async throws {
        await cacheManager.cancelAll()
        try await database.transaction { state in
            // Imported server IDs are not serialized by Android. Allocate fresh IDs above
            // every retained reference so old cache/history can never address a new host.
            let referenced = state.mediaServers.map(\.id) + state.cachedSongs.map(\.serverId) + state.queueItems.map(\.serverId) + state.indexedMedia.map(\.serverId) + state.videoWatchHistory.compactMap(\.serverId) + state.singerSongStats.compactMap(\.lastServerId)
            let firstID = (referenced.max() ?? 0) + 1
            state.mediaServers = bundle.servers.enumerated().map { index, row in var row = row; row.id = firstID + Int64(index); return row }
        }
        try await updateSettings(bundle.settings)
        customStylePacks = (try? JSONDecoder().decode([KtvStylePack].self, from: Data(settings.customStylePacksJson.utf8))) ?? []
        bootstrapChartBridge()
        await refreshDatabase(); toastMessage = "配置已恢复"
    }
    public func selectStylePack(id: String) { editSettings { $0.activeStylePackId = id } }
    public func importStylePack(_ raw: String, activate: Bool = true) throws { let pack = try StylePackManager.parseStylePackJson(raw); customStylePacks.removeAll { $0.id == pack.id }; customStylePacks.append(pack); let json = String(data: try JSONEncoder().encode(customStylePacks), encoding: .utf8)!; editSettings { $0.customStylePacksJson = json; if activate { $0.activeStylePackId = pack.id } } }
    public func deleteStylePack(id: String) { customStylePacks.removeAll { $0.id == id }; let json = String(data: (try? JSONEncoder().encode(customStylePacks)) ?? Data("[]".utf8), encoding: .utf8)!; editSettings { $0.customStylePacksJson = json; if $0.activeStylePackId == id { $0.activeStylePackId = StylePackManager.defaultPackId } } }
    public func exportStylePack(id: String) -> String? { availableStylePacks.first { $0.id == id }.map(StylePackManager.exportPackJson) }
    public func checkForUpdates(silent: Bool = false) {
        performCheckForUpdates(silent: silent)
    }
    private func configureVoice() { voiceEngine?.onState = { [weak self] in self?.voiceState = $0; self?.playerEngine.setDucked($0.isSpeaking) }; voiceEngine?.onTranscript = { [weak self] text, final in guard let self else { return }; if self.settings.aiConfig.localFastPathEnabled, let command = LocalFastCommandMatcher.matchInstantPlaybackCommand(text, wakeWord: self.settings.aiConfig.wakeWord) { self.handleFastCommand(command); self.voiceEngine?.interrupt() } else if final { let guarded = self.settings.aiConfig.wakeWordGuardEnabled; if !guarded || LocalFastCommandMatcher.extractAfterWakeWord(text, wakeWord: self.settings.aiConfig.wakeWord) != nil { self.sendAiMessage(LocalFastCommandMatcher.extractAfterWakeWord(text, wakeWord: self.settings.aiConfig.wakeWord) ?? text) } } } }
    public func startVoice() { perform { guard let voice = self.voiceEngine else { throw NeonError.unavailable("语音服务不可用") }; try await voice.startListening() } }
    public func stopVoice() { voiceEngine?.stopListening() }
    public func interruptVoice() { voiceEngine?.interrupt() }
    public func handleFastCommand(_ command: FastKtvCommand) { switch command { case .NEXT_SONG: next(); case .PREVIOUS: previous(); case .PAUSE: pause(); case .RESUME: resume(); case .REPLAY: replay(); case .TOGGLE_VOCAL: toggleVocal(); case .VOLUME_UP: setVolume(playerState.volume + 0.1); case .VOLUME_DOWN: setVolume(playerState.volume - 0.1); case .MUTE: setVolume(0); case .FULLSCREEN: isFullscreen = true; case .EXIT_FULLSCREEN: isFullscreen = false; case .VIDEO_MODE: switchVideoSubMode(.CINEMA); case .MUSIC_MODE: switchAppMode(.MUSIC); case .KTV_MODE: switchVideoSubMode(.KTV) } }
    public func clearAiChat() { aiMessages.removeAll() }
    public func sendAiMessage(_ message: String) {
        guard !message.trimmed.isEmpty, !isAiThinking else { return }; let history = aiMessages; aiMessages.append(AiChatMessage(role: "user", content: message)); isAiThinking = true
        perform { defer { self.isAiThinking = false }; var input = message, replies: [String] = [], allLogs: [String] = []
            for _ in 0..<6 { let plan = try await self.aiClient.requestAgentPlan(config: self.settings.aiConfig, userMessage: input, contextJson: self.stateSnapshotJSON(), history: history, toolPrompt: self.capabilityRegistry.renderToolPrompt()); if !plan.reply.isEmpty { replies.append(plan.reply) }; var results: [String] = []; for action in plan.actions.prefix(12) { do { let entry = action.tool + ": " + (try await self.capabilityRegistry.dispatch(action)); results.append(entry); allLogs.append(entry) } catch { let entry = action.tool + ": " + error.localizedDescription; results.append(entry); allLogs.append(entry) } }; if !plan.continueLoop || plan.actions.isEmpty { break }; input = "工具执行结果:\n" + results.joined(separator: "\n") }
            let reply = replies.joined(separator: "\n"); self.aiMessages.append(AiChatMessage(role: "assistant", content: reply.isEmpty ? "操作已完成" : reply, toolLogs: allLogs)); if self.settings.aiConfig.ttsEnabled { self.voiceEngine?.speak(reply) }
        }
    }
    public func stateSnapshotJSON() -> String { let object: [String: Any] = ["mode": appMode.rawValue, "videoSubMode": videoSubMode.rawValue, "playing": playerState.isPlaying, "positionMs": playerState.positionMs, "title": music.currentTrack?.title ?? videoHub.currentVideo?.title ?? currentQueueItem?.title ?? "", "queue": queueItems.map { ["id": $0.id, "title": $0.title, "singer": $0.orderedBy] as [String: Any] }, "volume": playerState.volume, "speed": playerState.playbackSpeed, "vocal": playerState.vocalChannelMode.rawValue]; return String(data: (try? JSONSerialization.data(withJSONObject: object)) ?? Data("{}".utf8), encoding: .utf8)! }
    private func registerCapabilities() {
        func add(_ id: String, _ domain: CapabilityDomain, _ description: String, _ args: String = "{}", _ execute: @escaping @MainActor (JSONValue) async throws -> String) { capabilityRegistry.register(AppCapability(id: id, domain: domain, description: description, paramsHint: args, execute: execute)) }
        add("pause", .MUSIC, "暂停播放") { [weak self] _ in self?.pause(); return "已暂停" }
        add("resume", .MUSIC, "恢复播放") { [weak self] _ in self?.resume(); return "已播放" }
        add("next", .KTV, "下一首/下一集") { [weak self] _ in self?.next(); return "已切换" }
        add("previous", .MUSIC, "上一首/上一集") { [weak self] _ in self?.previous(); return "已切换" }
        add("replay", .KTV, "从头播放") { [weak self] _ in self?.replay(); return "已重播" }
        add("set_volume", .SETTINGS, "设置音量0到1", "{value:number}") { [weak self] args in self?.setVolume(args["value"].number ?? 0.8); return "已设置" }
        add("set_speed", .SETTINGS, "设置速度0.5到2", "{value:number}") { [weak self] args in self?.setPlaybackSpeed(args["value"].number ?? 1); return "已设置" }
        add("set_vocal_channel", .KTV, "STEREO/LEFT_ONLY/RIGHT_ONLY", "{mode:string}") { [weak self] args in self?.setVocalChannel(.fromStorage(args["mode"].string)); return "已设置" }
        add("seek", .MUSIC, "跳转到毫秒位置", "{positionMs:number}") { [weak self] args in self?.seek(toMs: Int64(args["positionMs"].number ?? 0)); return "已跳转" }
        add("subtitle_offset", .KTV, "调整字幕偏移毫秒", "{deltaMs:number}") { [weak self] args in self?.adjustSubtitleOffset(Int64(args["deltaMs"].number ?? 0)); return "已调整" }
        add("search_subtitles", .KTV, "搜索字幕", "{query:string}") { [weak self] args in self?.searchSubtitles(args["query"].string ?? ""); return "搜索已开始" }
        add("switch_mode", .NAVIGATION, "VIDEO/MUSIC/KTV", "{mode:string}") { [weak self] args in let mode = args["mode"].string ?? "VIDEO"; if mode == "KTV" { self?.switchVideoSubMode(.KTV) } else { self?.switchAppMode(.fromStorage(mode)) }; return "已切换" }
        add("search_music", .MUSIC, "音乐搜索并返回结果", "{query:string}") { [weak self] args in guard let self else { return "不可用" }; self.music.tracks = try await self.jellyfin.fetchTracks(self.settings.jellyfinConfig, searchTerm: args["query"].string ?? ""); return self.music.tracks.map { "\($0.id):\($0.artist)-\($0.title)" }.joined(separator: "\n") }
        add("play_music", .MUSIC, "播放歌曲ID", "{id:string}") { [weak self] args in guard let self, let track = (self.music.tracks + self.music.dailyPicks).first(where: { $0.id == args["id"].string }) else { throw NeonError.invalid("歌曲不存在") }; self.playMusic(track); return "已播放" }
        add("search_video", .VIDEO, "影视搜索", "{query:string}") { [weak self] args in guard let self else { return "不可用" }; self.videoHub.jellyfinItems = try await self.jellyfin.fetchVideoItems(self.settings.jellyfinConfig, searchTerm: args["query"].string); return self.videoHub.jellyfinItems.map { "\($0.id):\($0.title)" }.joined(separator: "\n") }
        add("play_video", .VIDEO, "播放影片ID", "{id:string}") { [weak self] args in guard let self, let item = self.videoHub.jellyfinItems.first(where: { $0.id == args["id"].string }) else { throw NeonError.invalid("影片不存在") }; self.playJellyfinVideo(item); return "已播放" }
        add("search_ktv", .KTV, "点歌曲库搜索", "{query:string}") { [weak self] args in guard let self, let server = self.activeServer else { throw NeonError.invalid("未配置曲库") }; self.discover.items = try await self.openList.searchMedia(server: server, keyword: args["query"].string ?? ""); return self.discover.items.map { "\($0.remotePath):\($0.artist)-\($0.title)" }.joined(separator: "\n") }
        add("enqueue_song", .KTV, "点歌", "{path:string,user:string,pin:bool}") { [weak self] args in guard let self, let item = self.discover.items.first(where: { $0.remotePath == args["path"].string }) else { throw NeonError.invalid("请先搜索并使用真实路径") }; let song = try await self.ensureCached(item); try await self.enqueueCachedSongNow(song, username: args["user"].string, pin: args["pin"].boolean ?? false); return "已点歌" }
        add("pin_queue", .KTV, "置顶队列ID", "{id:number}") { [weak self] args in self?.pinQueueItem(id: Int64(args["id"].number ?? 0)); return "已置顶" }
        add("remove_queue", .KTV, "移除队列ID", "{id:number}") { [weak self] args in self?.removeQueueItem(id: Int64(args["id"].number ?? 0)); return "已移除" }
        add("set_fair_queue", .KTV, "公平轮唱开关", "{enabled:bool}") { [weak self] args in self?.setFairRoundRobin(args["enabled"].boolean ?? true); return "已设置" }
        add("import_style_pack", .STYLE, "导入完整样式JSON", "{json:string}") { [weak self] args in try self?.importStylePack(args["json"].string ?? ""); return "样式已应用" }
        add("generate_style_pack", .STYLE, "基于当前样式颜色与形状生成局部补丁", "{name:string,dark:object,light:object,shapes:object}") { [weak self] args in guard let self else { return "不可用" }; let data = try JSONEncoder().encode(args), patch = try JSONSerialization.jsonObject(with: data) as? [String: Any] ?? [:], base = self.availableStylePacks.first { $0.id == self.settings.activeStylePackId } ?? StylePackManager.builtInPacks[0], pack = try StylePackManager.mergeStylePackPatch(base: base, patch: patch); try self.importStylePack(StylePackManager.exportPackJson(pack)); return "样式已生成" }
        add("get_state", .DIAGNOSTICS, "读取无凭据运行状态") { [weak self] _ in self?.stateSnapshotJSON() ?? "{}" }
        add("fullscreen", .NAVIGATION, "全屏开关", "{enabled:bool}") { [weak self] args in self?.isFullscreen = args["enabled"].boolean ?? true; return "已切换" }
    }
    private func tick() async {
        if music.sleepTimerRemainingSec > 0 { music.sleepTimerRemainingSec -= 1; if music.sleepTimerRemainingSec == 0 { pause(); toastMessage = "睡眠定时已停止播放" } }
        let now = Date(), c = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute], from: now), key = "\(c.year ?? 0)-\(c.month ?? 0)-\(c.day ?? 0)-\(c.hour ?? 0)-\(c.minute ?? 0)", schedule = settings.musicPlaybackSchedule
        if key != lastScheduleMinute { lastScheduleMinute = key; if schedule.enabled { if schedule.startEnabled && c.hour == schedule.startHour && c.minute == schedule.startMinute { if appMode == .MUSIC { resume() } }; if schedule.stopEnabled && c.hour == schedule.stopHour && c.minute == schedule.stopMinute { pause(); if !schedule.repeatDaily { editSettings { $0.musicPlaybackSchedule.enabled = false } } } } }
        let second = playerState.positionMs / 1000
        if playerState.isPlaying && second > 0 && second % 5 == 0 && second != lastSessionPersistSecond {
            lastSessionPersistSecond = second
            schedulePersistSession()
        }
        if playerState.isPlaying && second % 15 == 0 && second != lastHistorySecond { lastHistorySecond = second
            if let video = videoHub.currentVideo, appMode == .VIDEO && videoSubMode == .CINEMA { try? await database.saveHistory(VideoWatchHistoryEntity(mediaKey: video.mediaKey, sourceType: video.sourceType.rawValue, title: video.title, subtitle: video.subtitle, artworkUrl: video.artworkUrl, streamOrUri: video.contentUri ?? video.streamUrl ?? video.localFilePath ?? "", serverId: video.serverId, remotePath: video.remotePath, jellyfinItemId: video.jellyfinItemId, positionMs: playerState.positionMs, durationMs: playerState.durationMs, playbackSpeed: playerState.playbackSpeed, completed: playerState.durationMs > 0 && playerState.positionMs >= playerState.durationMs - 5000)); if let id = video.jellyfinItemId { try? await jellyfin.reportPlaybackProgress(settings.jellyfinConfig, itemId: id, positionMs: playerState.positionMs, paused: false) } }
            if let track = music.currentTrack, appMode == .MUSIC, !track.isChartPreview { try? await jellyfin.reportPlaybackProgress(settings.jellyfinConfig, itemId: track.id, positionMs: playerState.positionMs, paused: false) }
        }
    }
    public func handleLANRequest(_ request: HTTPRequest) async throws -> [String: Any] {
        let body = request.jsonBody, user = body.string("user", body.string("username", request.query["user"] ?? "访客"))
        switch request.path {
        case "/api/passcode": return ["ok": true]
        case "/api/status", "/api/queue": return ["ok": true, "mode": appMode.rawValue, "videoSubMode": videoSubMode.rawValue, "isPlaying": playerState.isPlaying, "volume": playerState.volume, "vocalMode": playerState.vocalChannelMode.rawValue, "fairRoundRobinEnabled": settings.fairRoundRobinEnabled, "fairRoundRobin": settings.fairRoundRobinEnabled, "guestCount": lanState.guestCount, "playback": ["title": currentQueueItem?.title ?? "", "artist": currentQueueItem?.artist ?? "", "isPlaying": playerState.isPlaying, "audioLabel": playerState.activeAudioLabel, "vocalChannelMode": playerState.vocalChannelMode.rawValue, "volume": playerState.volume] as [String: Any], "roomPasscodeRequired": !settings.lanRoomPasscode.isEmpty, "queue": queueItems.map { item in let cached = cachedSongs.first { $0.id == item.cachedSongId }; return ["id": item.id, "title": item.title, "artist": item.artist, "orderedBy": item.orderedBy, "roundIndex": item.roundIndex, "isPinned": item.isPinned, "status": item.status, "downloadStatus": cached?.downloadStatus ?? "NOT_CACHED", "downloadProgress": cached?.downloadProgress ?? 0] as [String: Any] }, "currentTitle": currentQueueItem?.title ?? "", "currentArtist": currentQueueItem?.artist ?? "", "singers": singers.map { ["username": $0.username, "totalSings": $0.totalSings, "distinctSongs": $0.distinctSongs] as [String: Any] }]
        case "/api/search", "/api/browse":
            let query = request.query["q"] ?? "", path = request.query["path"] ?? activeServer?.rootFolder ?? "/"
            let completed = cachedSongs.filter { $0.downloadStatus == "COMPLETED" && (query.isEmpty || ($0.title + " " + $0.artist).localizedCaseInsensitiveContains(query)) }
            var rows: [RemoteMediaItem] = []
            if let server = activeServer { rows = query.isEmpty ? try await openList.listDirectory(server: server, path: path) : try await openList.searchMedia(server: server, keyword: query) }
            if request.path == "/api/search" { rows = rows.filter(\.isVideo) }
            let cachedItems: [[String: Any]] = completed.map { ["source": "cache", "cachedSongId": $0.id, "serverId": $0.serverId, "remotePath": $0.remotePath, "name": $0.fileName, "title": $0.title, "artist": $0.artist, "cached": true] }
            let remoteItems: [[String: Any]] = rows.filter { row in !completed.contains { $0.serverId == row.serverId && $0.remotePath == row.remotePath } }.map { ["source": "remote", "serverId": $0.serverId, "remotePath": $0.remotePath, "name": $0.name, "title": $0.title, "artist": $0.artist, "isDirectory": $0.isDirectory, "isVideo": $0.isVideo, "sizeBytes": $0.sizeBytes, "cached": false] }
            return ["ok": true, "items": cachedItems + remoteItems, "currentPath": path]
        case "/api/queue/add":
            let song: CachedSongEntity
            if body.int64("cachedSongId") > 0 {
                guard let cached = cachedSongs.first(where: { $0.id == body.int64("cachedSongId") }) else { throw NeonError.invalid("本地缓存歌曲不存在") }; song = cached
            } else {
                let serverId = body.int64("serverId") > 0 ? body.int64("serverId") : activeServer?.id ?? 0
                guard servers.contains(where: { $0.id == serverId }) else { throw NeonError.invalid("曲库服务器不存在") }
                let path = body.string("remotePath"), name = body.string("name", (path as NSString).lastPathComponent)
                guard !path.isEmpty else { throw NeonError.invalid("歌曲路径不能为空") }
                song = try await ensureCached(RemoteMediaItem(serverId: serverId, remotePath: path, name: name, sizeBytes: body.int64("sizeBytes"), title: body.string("title", name), artist: body.string("artist", "未知歌手")))
            }
            try await enqueueCachedSongNow(song, username: user, pin: body["pin"] as? Bool ?? body["pinToTop"] as? Bool ?? false)
            return ["ok": true, "message": "已为 \(user) 点歌《\(song.title)》"]
        case "/api/queue/pin": pinQueueItem(id: body.int64("id")); return ["ok": true]
        case "/api/queue/remove": removeQueueItem(id: body.int64("id")); return ["ok": true]
        case "/api/control": switch body.string("action") { case "play_pause": togglePlayPause(); case "next": next(); case "replay": replay(); case "toggle_vocal": toggleVocal(); case "volume_up": setVolume(playerState.volume + 0.1); case "volume_down": setVolume(playerState.volume - 0.1); case "toggle_fair": setFairRoundRobin(!settings.fairRoundRobinEnabled); case "sub_offset": adjustSubtitleOffset(Int64(body.string("value")) ?? body.int64("deltaMs")); default: throw NeonError.invalid("未知控制动作") }; return ["ok": true]
        case "/api/singers": return ["ok": true, "singers": singers.map { ["username": $0.username, "totalSings": $0.totalSings] as [String: Any] }, "stats": singerSongStats.filter { request.query["user"] == nil || $0.username == request.query["user"] }.map { ["username": $0.username, "title": $0.title, "artist": $0.artist, "singCount": $0.singCount, "remotePath": $0.lastRemotePath ?? "", "serverId": $0.lastServerId ?? 0] as [String: Any] }, "playlists": personalPlaylists.filter { request.query["user"] == nil || $0.username == user }.map { ["id": $0.id, "username": $0.username, "title": $0.title, "artist": $0.artist] as [String: Any] }]
        case "/api/playlist/add": addPersonalPlaylist(title: body.string("title"), artist: body.string("artist"), username: user, remotePath: body["remotePath"] as? String, serverId: body["serverId"] as? Int64); return ["ok": true]
        case "/api/playlist/quick-order":
            if let item = personalPlaylists.first(where: { $0.id == body.int64("id") && body.int64("id") > 0 }) { quickOrderPlaylist(item); return ["ok": true, "message": "已匹配个人歌单"] }
            let title = body.string("title").trimmed, artist = body.string("artist").trimmed
            guard !title.isEmpty, let server = activeServer else { throw NeonError.invalid("缺少歌名或曲库服务器") }
            let matches = try await openList.searchMedia(server: server, keyword: artist.isEmpty ? title : artist + " " + title)
            guard let item = matches.first else { throw NeonError.invalid("未在 OpenList 找到匹配 MV") }
            let song = try await ensureCached(item); try await enqueueCachedSongNow(song, username: user, pin: body["pin"] as? Bool ?? false)
            return ["ok": true, "message": "已自动匹配并点播《\(song.title)》"]
        default: throw NeonError.invalid("未知端点")
        }
    }
}
public typealias AppViewModel = NeonAuraStore
