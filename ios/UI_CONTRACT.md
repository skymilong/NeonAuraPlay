# NeonAuraPlay — Wave 2 SwiftUI UI Contract

## 1. Ownership and bootstrapping

`NeonAuraCore` is the only domain/state module. Import it in every UI file. `NeonAuraStore` (`AppViewModel` is an alias) is `@MainActor ObservableObject`.

Use `@EnvironmentObject var store: NeonAuraStore`. All published domain properties are read-only; mutate via actions. `selectedTab`, `isFullscreen`, `isQueueOverlayOpen`, `toastMessage`, `errorMessage`, `serverTestMessage`, `isTestingServer` are writable for presentation bindings. For text fields backed by read-only state, use a local `@State` draft and call the appropriate action, not a direct `$store.settings` binding.

App entry creates `IOSMediaPlayerEngine`, `IOSLocalFileImporter`, `IOSVoiceEngine`, `IOSNotificationScheduler` and `NeonAuraStore(rootDirectory:playerEngine:)`, injects `.environmentObject(store)`, then calls `await store.bootstrap()` once. Keep these bridges retained for the scene lifetime. Replace the placeholder root with `NeonAuraRootView()`; preserve `.environmentObject(store)` and `.task { await store.bootstrap() }`.

The store's `playerEngine` is an existential; iOS surface needs `guard let engine = store.playerEngine as? IOSMediaPlayerEngine`. Do not create a second engine for fullscreen or mini-player. One `VideoSurfaceView` may own the surface at a time; switch inline/fullscreen placement instead of rendering the same UIView twice.

## 2. Published state by screen

| Screen | Published state / computed state |
|---|---|
| Global navigation | `settings: AppSettings`, `selectedTab: AppTab`, `isReady`, `availableTabs`, `appMode`, `videoSubMode`, `isFullscreen`, `isQueueOverlayOpen`, `toastMessage`, `errorMessage` |
| VideoHub | `videoHub: VideoHubUiState` (source, libraries/items/resume, series/seasons/episodes, search, loading/error, currentVideo, playlist/index/resume notice), `localVideos`, `filteredLocalVideos`, `videoWatchHistory`, `servers`, `activeServer`, `discover` |
| Discover / KTV | `discover: DiscoverUiState` (query, browse path/mode, cache filter, loading/items/error), `visibleDiscoverItems`, `indexStatus`, `cachedSongs`, `servers`, `activeServer` |
| Queue & singers | `queueItems`, `currentQueueItem`, `currentCachedSong`, `singers`, `singerSongStats`, `personalPlaylists`, `settings.defaultUsername`, `settings.fairRoundRobinEnabled` |
| MusicDiscover / JellyfinMusic | `music: MusicUiState` (libraries/selection, section/layout, playlists/detail, daily/recent/favorites/latest, artists/albums/details/tracks, queue/currentIndex/currentTrack, lyrics, playMode, timer, speed, loading/error/test), `settings.jellyfinConfig` |
| Cache | `cachedSongs`, `cacheSizeBytes`, `indexStatus` |
| AI chat | `aiMessages: [AiChatMessage]`, `isAiThinking`, `voiceState: VoiceAgentState` (listening/speaking/transcript/error) |
| Settings | `settings`, `servers`, `serverTestMessage`, `isTestingServer`, `music.testStatus`, `music.isTesting`, `lanState`, `updateState`, `diagnostics`, `customStylePacks`, `availableStylePacks` |
| Video/KTV/Music stages | `playerState: PlayerUiState` (playing/position/duration/volume/duck/speed/vocal/resize/audio/subtitle tracks/error/warning), `subtitleCues`, `subtitleOffsetMs`, `activeSubtitleIndex`, `activeSubtitleText`, `music.currentLyrics`, `videoHub.currentVideo`, `currentQueueItem` |
| Mini-player | Same `playerState` and current media above; show when a loaded stream exists, route expand through `isFullscreen` |
| Overlays | `subtitleSheet: SubtitleSheetState`, `isQueueOverlayOpen`, `isFullscreen`, local state for import/backup/share/server edit confirmations |

Types have public member initializers, Codable conformance and Android-compatible storage enum raw values (`VIDEO`, `MUSIC`, `CINEMA`, `KTV`, etc.). Numeric database IDs are `Int64`. `RemoteMediaItem`, `SubtitleCue`, and track options expose `id`; `SingerSummary` is keyed by `username` in `ForEach`.

## 3. Actions by screen

All actions without `async throws` launch internal main-actor tasks and route failures to `errorMessage` / diagnostics. For operations requiring confirmation (delete, backup restore), show UI confirmation before calling the action.

### Navigation / settings

- `switchAppMode(_ mode: AppMode)`, `switchVideoSubMode(_ mode: VideoSubMode)`
- `editSettings(_ edit: @escaping (inout AppSettings) -> Void)` for individual settings; `updateSettings(_ value: AppSettings) async throws` for transactional form submit
- `saveServer(_ server: MediaServerEntity)`, `deleteServer(id: Int64)`, `selectServer(id: Int64)`, `testServer(_ server: MediaServerEntity)`
- `testJellyfin(_ config: JellyfinConfig)` authenticates and saves resolved API token + user ID, never require UI to perform networking
- `startLAN()`, `stopLAN()`; `lanState.url` is the QR target
- `checkForUpdates()`; `UpdateCheckUiState` cases `.idle`, `.checking`, `.upToDate(info)`, `.updateAvailable(info)`, `.error(message)`
- `clearDiagnostics()`, `exportDiagnostics() -> String`

### VideoHub

- `setVideoSource(_ source: VideoSourceTab)`, `loadVideoHub()`, `selectVideoLibrary(id: String?)`, `searchJellyfinVideo(_ query: String)`
- `openSeries(_ series: JellyfinVideoItem)`, `selectSeason(id: String?)`, `closeSeries()`
- `playJellyfinVideo(_ item: JellyfinVideoItem)` automatically opens a series/season rather than trying to play a collection
- `playVideo(_ video: UnifiedVideoItem, playlist: [UnifiedVideoItem] = [])`
- `playRemoteVideo(_ item: RemoteMediaItem)` / `playLocalVideo(_ video: LocalVideoEntity)`
- `setLocalSearch(_ query: String)`, `importLocalVideos(_ videos: [LocalVideoEntity])`, `deleteLocalVideo(id: Int64)`

### Discover / queue / singers / cache

- `browseDirectory(_ path: String? = nil)`, `browseParentDirectory()`, `searchSongs(_ query: String)` (250ms debounce/cancellation), `setOnlyCachedFilter(_ enabled: Bool)`, `startIndexing()`
- `enqueueSong(_ item: RemoteMediaItem, username: String? = nil, pinToTop: Bool = false)`
- `enqueueCachedSong(_ song: CachedSongEntity, username: String? = nil, pinToTop: Bool = false)`
- `pinQueueItem(id: Int64)`, `removeQueueItem(id: Int64)`, `clearQueue()`, `setFairRoundRobin(_ enabled: Bool)`
- `addPersonalPlaylist(title:artist:username:note:remotePath:serverId:)`, `removePersonalPlaylist(id:)`, `quickOrderPlaylist(_ item:)`
- `downloadSong(_ item: RemoteMediaItem)`, `retryDownload(_ song: CachedSongEntity)`, `deleteCache(songId: Int64)`

### Music

- `loadMusicHub()`, `selectMusicLibrary(id: String?)`, `refreshDailyPicks()`, `searchMusic(_ query: String)`
- `setMusicLibrarySection(_ section: MusicLibrarySection)`, `setMusicLayout(_ layout: MusicLibraryDisplayLayout)`
- `openArtist(_ artist:)`, `openAlbum(_ album:)`, `openPlaylist(_ playlist:)`, `closeMusicDetail()`
- `createMusicPlaylist(name: String, tracks: [JellyfinTrack] = [])`, `addToMusicPlaylist(playlistId:tracks:)`, `removeFromMusicPlaylist(playlistId:track:)`, `deleteMusicPlaylist(id:)`
- `toggleFavorite(_ track:)`, `instantMix(_ track:)`
- `playMusic(_ track: JellyfinTrack, queue: [JellyfinTrack] = [])`, `enqueueMusic(_ track:)`, `removeMusicQueueItem(index: Int)`
- `setMusicPlayMode(_ mode: MusicPlayMode)`, `setSleepTimer(minutes: Int)` (`0` cancels)

### Player / stages / subtitles

- `togglePlayPause()`, `pause()`, `resume()`, `replay()`, `next()`, `previous()`
- `seek(toMs: Int64)`, `setVolume(_ value: Double)` (0...1), `setPlaybackSpeed(_ speed: Double)` (0.5...2)
- `persistCurrentPlayback()` saves current cinema progress on pause, media switch, or scene deactivation; keep the app entry's scene-phase handler in Wave 2.
- `setVocalChannel(_ mode: VocalChannelMode)`, `toggleVocal()` (`LEFT_ONLY` = accompaniment; `RIGHT_ONLY` = original; `STEREO` = original stereo)
- `setResizeMode(_ mode: VideoResizeMode)`, `selectAudioTrack(id: String)`, `selectSubtitleTrack(id: String?)` (`nil` disables embedded subtitles), `startPictureInPicture()`
- `openSubtitleSheet(songId: Int64? = nil)`, `closeSubtitleSheet()`, `searchSubtitles(_ query: String)`, `selectSubtitle(_ candidate:)`
- `setExternalSubtitle(_ text: String, format: String, source: String = "LOCAL_CACHE") async throws`
- `adjustSubtitleOffset(_ deltaMs: Int64)`; positive offset advances lyrics relative to playback

### AI / backup / appearance

- `sendAiMessage(_ message: String)`, `clearAiChat()`, `startVoice()`, `stopVoice()`, `interruptVoice()`
- `exportBackup(password: String) throws -> String`, `previewBackup(_ payload: String, password: String) throws -> ConfigBackupBundle`, `applyBackup(_ bundle: ConfigBackupBundle) async throws`; preview then explicitly confirm restore. Never log secrets.
- `selectStylePack(id: String)`, `importStylePack(_ raw: String, activate: Bool = true) throws`, `deleteStylePack(id: String)`, `exportStylePack(id: String) -> String?`
- `themeTokens(systemDark: Bool) -> KtvThemeTokens`

## 4. iOS bridges and theme use

- `VideoSurfaceView(engine: IOSMediaPlayerEngine)` is `UIViewRepresentable`; embed with a desired frame. Supports the single KSPlayer/FFmpeg surface or AVPlayer fallback, PiP and media commands. `AirPlayButton(tint: UIColor = .white)` wraps `AVRoutePickerView`.
- `LocalFilePicker(subtitlesOnly: Bool = false, onPick: ([URL]) -> Void, onCancel: () -> Void = {})` is a sheet. Retain one `IOSLocalFileImporter`; call `try await importer.importVideos(urls)`, then `store.importLocalVideos(videos)`. For subtitles call `importer.readSubtitle(url)` then `try await store.setExternalSubtitle(text, format: format)`.
- `QRCodeRenderer.image(for: String, size: CGFloat = 256) -> UIImage?`; show `Image(uiImage:)` with no interpolation and a white quiet-zone margin. Pass `store.lanState.url`.
- `KtvThemeTokens` exposes hex strings for `background`, `surface`, `surfaceElevated`, `surfaceHighest`, `border`, `accent`, `accentSoft`, `accentBright`, `onAccent`, `secondary`, `secondarySoft`, `tertiary`, `tertiarySoft`, `success`, `error`, `textPrimary`, `textSecondary`, `textMuted`, `chatUserBubble`, `chatUserText`, `chatComposerBg`, plus `cardCorner`, `buttonCorner`, `inputCorner`, `dialogCorner`, `borderWidth`. Convert `#RRGGBB` / `#AARRGGBB` via `StylePackManager.parseHexOrNull`. Respect alpha in AARRGGBB. Use environment color scheme for SYSTEM mode; no fixed dark theme.
- Fonts are registered as `outfit.ttf`, `plus_jakarta_sans.ttf`; assets `stage.jpg`, `launcher.jpg` and universal `AppIcon` are bundled.

## 5. Wave 2 files to implement

All new `.swift` files under `ios/NeonAuraPlay/UI/` are automatically included by `project.yml`; no project editing needed.

- `UI/NeonAuraRootView.swift` — iPhone tab navigation, iPad sidebar/split view, responsive global theme, error/toast presentation
- `UI/Theme/NeonAuraTheme.swift` — color conversion, tokens/environment, typography and shared buttons/cards
- `UI/Screens/VideoHubScreen.swift`
- `UI/Screens/DiscoverScreen.swift`
- `UI/Screens/QueueAndSingersScreens.swift`
- `UI/Screens/MusicDiscoverScreen.swift`
- `UI/Screens/JellyfinMusicScreen.swift`
- `UI/Screens/JellyfinArtistAlbumViews.swift`
- `UI/Screens/CacheScreen.swift`
- `UI/Screens/AiChatScreen.swift`
- `UI/Screens/SettingsScreen.swift`
- `UI/Screens/SettingsServiceDialogs.swift`
- `UI/Screens/AppearanceSettingsCard.swift`
- `UI/Screens/ConfigBackupCard.swift`
- `UI/Screens/VersionManagementCard.swift`
- `UI/Screens/OpenSourceLicensesCard.swift`
- `UI/Components/MiniPlayer.swift`
- `UI/Components/VideoFullscreenStage.swift`
- `UI/Components/KtvStageSection.swift`
- `UI/Components/MusicFullscreenStage.swift`
- `UI/Components/StageFrostedSheet.swift`
- `UI/Components/OverlaysAndDialogs.swift`
- `UI/Components/MusicPlaylistAndTimerDialogs.swift`
- `UI/Components/TopBarQuickDialogs.swift`

## 6. Verification and platform limits

Core: `swift build --package-path ios/Packages/NeonAuraCore`, `swift test --package-path ios/Packages/NeonAuraCore` on full Xcode hosts. This CLT-only host has no XCTest framework; a separate executable verification runner is provided, not presented as a successful `swift test`.

iOS-only sources: `find ios/NeonAuraPlay -name '*.swift' -exec swiftc -parse {} \;`. Parsing is **not** SDK type-checking, dependency compilation, simulator execution or an iOS archive. Actual archive/IPA is gated in the added GitHub workflow; no remote push/run was performed locally.

Scheduling: foreground timer enforces play/pause; iOS cannot wake a suspended app at an arbitrary minute to start media. Notification reminders are explicit rather than claiming unsupported background autoplay. Voice recognition is foreground opt-in and tap-to-interrupt, not an always-on background microphone. LAN server runs while the app is active; background audio entitlement does not guarantee a persistent HTTP server. Unsigned IPA must be signed by AltStore/SideStore or installed under a compatible entitlement mechanism.

Dependency decision: KSPlayer **2.3.4** and kingslay/FFmpegKit **6.1.3** are pinned (Swift tools 5.9). The latter provides `FFmpegKit` and `libmpv`; do not add a second MPVKit/retired CocoaPods FFmpeg distribution with duplicate FFmpeg symbols. The primary adapter uses KSPlayer's FFmpeg engine; `libmpv` is linked from the same package for a future compatible backend, not falsely advertised as the active backend.
