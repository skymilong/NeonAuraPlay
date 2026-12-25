import SwiftUI
import NeonAuraCore

struct MediaSearchScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @FocusState private var isSearchFocused: Bool
    @State private var queryDraft = ""
    @State private var addToPlaylistTrack: JellyfinTrack? = nil
    @State private var orderingRemoteItem: RemoteMediaItem? = nil

    private var isRegular: Bool { horizontalSizeClass == .regular }
    private var state: MediaSearchUiState { store.mediaSearch }

    private var isAudiobookSearchScope: Bool {
        store.isSelectedLibrarySpecificallyAudiobook
    }

    private var activeLibraryName: String? {
        guard store.appMode == .MUSIC, let libId = store.music.selectedLibraryId else { return nil }
        return store.music.libraries.first(where: { $0.id == libId })?.name
    }

    var body: some View {
        VStack(spacing: 0) {
            searchHeaderBar

            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    if let err = state.error, !err.isEmpty {
                        Text(err)
                            .font(theme.captionFont(12.5))
                            .foregroundStyle(theme.error)
                            .neonCard(padding: 12)
                    }

                    switch state.phase {
                    case .IDLE:
                        idleHistoryAndSuggestionsView
                    case .SUGGESTING:
                        liveSuggestionsView
                    case .RESULTS:
                        resultsView
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 12)
                .padding(.bottom, 110)
            }
        }
        .neonAppBackground()
        .onAppear {
            queryDraft = state.query
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.12) {
                isSearchFocused = true
            }
        }
        .onChange(of: state.query) { updated in
            if updated != queryDraft { queryDraft = updated }
        }
        .sheet(item: $addToPlaylistTrack) { track in
            AddToPlaylistDialog(track: track)
        }
        .sheet(item: $orderingRemoteItem) { item in
            OrderSongDialog(item: item)
        }
    }

    // MARK: - Top Search Bar

    private var searchHeaderBar: some View {
        HStack(spacing: 10) {
            Button {
                isSearchFocused = false
                store.closeMediaSearch()
            } label: {
                Image(systemName: "chevron.left")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundStyle(theme.textPrimary)
                    .frame(width: 36, height: 36)
                    .background(Circle().fill(theme.surfaceElevated))
            }
            .buttonStyle(.plain)
            .accessibilityLabel("返回")

            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(theme.textMuted)

                TextField(searchPlaceholder, text: $queryDraft)
                    .font(theme.bodyFont(14.5))
                    .foregroundStyle(theme.textPrimary)
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)
                    .submitLabel(.search)
                    .focused($isSearchFocused)
                    .onChange(of: queryDraft) { val in
                        store.updateMediaSearchInput(val)
                    }
                    .onSubmit {
                        isSearchFocused = false
                        store.confirmMediaSearch(queryDraft)
                    }

                if !queryDraft.isEmpty {
                    Button {
                        queryDraft = ""
                        store.updateMediaSearchInput("")
                        isSearchFocused = true
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.system(size: 15))
                            .foregroundStyle(theme.textMuted)
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 9)
            .background(Capsule().fill(theme.surfaceElevated))
            .overlay(Capsule().stroke(isSearchFocused ? theme.accent : theme.border, lineWidth: isSearchFocused ? 1.2 : max(0.6, theme.borderWidth)))

            if state.phase == .RESULTS && (store.appMode == .MUSIC || store.videoSubMode == .CINEMA) {
                Button {
                    if store.appMode == .MUSIC {
                        store.setMediaSearchGridLayout(!state.useGridLayout)
                    } else {
                        store.toggleVideoGridLayout()
                    }
                } label: {
                    let isGrid = store.appMode == .MUSIC ? state.useGridLayout : store.settings.videoGridLayout
                    Image(systemName: isGrid ? "list.bullet" : "square.grid.2x2")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(theme.textPrimary)
                        .frame(width: 36, height: 36)
                        .background(Circle().fill(theme.surfaceElevated))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("切换网格与列表视图")
            }

            Button("搜索") {
                isSearchFocused = false
                store.confirmMediaSearch(queryDraft)
            }
            .buttonStyle(NeonPrimaryButtonStyle(compact: true))
            .disabled(queryDraft.trimmed.isEmpty)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background(theme.surface.opacity(0.92))
        .overlay(alignment: .bottom) {
            Rectangle().fill(theme.border.opacity(0.5)).frame(height: 0.6)
        }
    }

    private var searchPlaceholder: String {
        if store.appMode == .MUSIC {
            if let libName = activeLibraryName {
                return "在「\(libName)」中搜索..."
            }
            return "搜索歌曲、专辑、有声书、歌手、歌单..."
        } else if store.videoSubMode == .KTV {
            return "搜索 KTV 曲库歌名、歌手..."
        } else {
            return "搜索 Jellyfin 影视、网盘视频、本地视频..."
        }
    }

    // MARK: - Stage 0: History + Dynamic Catalog Suggestions

    private var idleHistoryAndSuggestionsView: some View {
        VStack(alignment: .leading, spacing: 18) {
            if !store.searchHistory.isEmpty {
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        NeonSectionHeader(title: "最近搜索", icon: "clock.arrow.circlepath")
                        Button("清空") {
                            store.clearSearchHistory()
                        }
                        .font(theme.captionFont(12, weight: .semibold))
                        .foregroundStyle(theme.textSecondary)
                        .buttonStyle(.plain)
                    }

                    FlowChipsGrid(items: store.searchHistory) { term in
                        HStack(spacing: 5) {
                            Text(term)
                                .font(theme.captionFont(12.5, weight: .medium))
                                .foregroundStyle(theme.textPrimary)
                                .lineLimit(1)
                            Button {
                                store.removeSearchHistoryItem(term)
                            } label: {
                                Image(systemName: "xmark")
                                    .font(.system(size: 9.5, weight: .bold))
                                    .foregroundStyle(theme.textMuted)
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.horizontal, 11)
                        .padding(.vertical, 6)
                        .background(Capsule().fill(theme.surfaceElevated))
                        .overlay(Capsule().stroke(theme.border.opacity(0.75), lineWidth: 0.7))
                        .onTapGesture {
                            queryDraft = term
                            isSearchFocused = false
                            store.confirmMediaSearch(term)
                        }
                    }
                }
            }

            let dynamicHints = buildDynamicSuggestions()
            if !dynamicHints.isEmpty {
                VStack(alignment: .leading, spacing: 10) {
                    NeonSectionHeader(title: "探索发现", subtitle: "来自当前媒体库", icon: "sparkles")
                    FlowChipsGrid(items: dynamicHints) { hint in
                        Button {
                            queryDraft = hint
                            isSearchFocused = false
                            store.confirmMediaSearch(hint)
                        } label: {
                            HStack(spacing: 5) {
                                Image(systemName: "magnifyingglass")
                                    .font(.system(size: 10.5))
                                    .foregroundStyle(theme.accent)
                                Text(hint)
                                    .font(theme.captionFont(12.5, weight: .medium))
                                    .foregroundStyle(theme.textPrimary)
                                    .lineLimit(1)
                            }
                            .padding(.horizontal, 11)
                            .padding(.vertical, 6)
                            .background(Capsule().fill(theme.surface))
                            .overlay(Capsule().stroke(theme.border, lineWidth: max(0.6, theme.borderWidth)))
                        }
                        .buttonStyle(.plain)
                    }
                }
            } else if store.searchHistory.isEmpty {
                NeonEmptyStateView(
                    icon: "magnifyingglass",
                    title: "键入关键词即时联想",
                    message: "支持两阶段搜索：输入时实时联想直达有声书与专辑，点击「搜索」查看全部分类结果。"
                )
            }
        }
    }

    private func buildDynamicSuggestions() -> [String] {
        var seen = Set<String>()
        var result: [String] = []
        func push(_ raw: String) {
            let clean = raw.trimmed
            guard clean.count >= 2, clean.count <= 28 else { return }
            let key = clean.lowercased()
            if seen.insert(key).inserted { result.append(clean) }
        }
        if store.appMode == .MUSIC {
            for a in store.music.latestAlbums.prefix(6) { push(a.name) }
            for ar in store.music.artists.prefix(6) { push(ar.name) }
            for t in store.music.recentTracks.prefix(4) { push(t.artist) }
        } else if store.videoSubMode == .CINEMA {
            for v in store.videoHub.jellyfinItems.prefix(8) { push(v.title) }
            for lv in store.localVideos.prefix(4) { push(lv.title) }
        } else {
            for item in store.discover.items.prefix(8) where !item.isDirectory {
                if !item.artist.isEmpty && item.artist != "未知歌手" { push(item.artist) }
                push(item.title)
            }
        }
        return Array(result.prefix(12))
    }

    // MARK: - Stage 1: Real-time Suggestions

    private var liveSuggestionsView: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("搜索建议")
                    .font(theme.captionFont(12, weight: .bold))
                    .foregroundStyle(theme.textSecondary)
                if state.isLoadingSuggestions {
                    ProgressView().scaleEffect(0.75)
                }
                Spacer()
                Button("查看「\(queryDraft.trimmed)」全部结果") {
                    isSearchFocused = false
                    store.confirmMediaSearch(queryDraft)
                }
                .font(theme.captionFont(12, weight: .semibold))
                .foregroundStyle(theme.accent)
                .buttonStyle(.plain)
            }

            if state.suggestions.isEmpty && !state.isLoadingSuggestions {
                Text("按回车或点击右上角「搜索」执行全库深度检索")
                    .font(theme.captionFont(12.5))
                    .foregroundStyle(theme.textMuted)
                    .neonCard(padding: 12)
            } else {
                LazyVStack(spacing: 8) {
                    ForEach(state.suggestions) { suggestion in
                        suggestionRow(suggestion)
                    }
                }
            }
        }
    }

    private func suggestionRow(_ suggestion: MusicSearchSuggestion) -> some View {
        let isBook = suggestion.directAlbum != nil || suggestion.typeBadge.contains("有声书")
        let icon: String = isBook ? "book.closed.fill" : (suggestion.typeBadge == "歌手" ? "person.fill" : "magnifyingglass")

        return HStack(spacing: 11) {
            if let direct = suggestion.directAlbum {
                AsyncArtworkImage(
                    urlString: direct.imageUrl,
                    cornerRadius: 8,
                    placeholderIcon: "book.closed.fill"
                )
                .frame(width: 42, height: 42)
            } else {
                Image(systemName: icon)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(theme.secondary)
                    .frame(width: 36, height: 36)
                    .background(Circle().fill(theme.surfaceElevated))
            }

            VStack(alignment: .leading, spacing: 3) {
                highlightedText(suggestion.keyword, matching: queryDraft.trimmed)
                    .font(theme.bodyFont(14, weight: .semibold))
                    .lineLimit(1)
                if !suggestion.subtitle.isEmpty {
                    Text(suggestion.subtitle)
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                        .lineLimit(1)
                }
            }

            Spacer(minLength: 4)

            if !suggestion.typeBadge.isEmpty {
                NeonStatusBadge(
                    text: suggestion.typeBadge,
                    color: isBook ? theme.tertiary : theme.secondary
                )
            }
            Image(systemName: suggestion.directAlbum != nil ? "chevron.right" : "arrow.up.left")
                .font(.system(size: 11, weight: .semibold))
                .foregroundStyle(theme.textMuted)
        }
        .neonCard(padding: 9)
        .contentShape(Rectangle())
        .onTapGesture {
            isSearchFocused = false
            if let direct = suggestion.directAlbum {
                store.closeMediaSearch()
                store.openAudiobookDetail(direct)
            } else {
                queryDraft = suggestion.keyword
                store.confirmMediaSearch(suggestion.keyword)
            }
        }
    }

    // MARK: - Stage 2: Categorized Results

    @ViewBuilder
    private var resultsView: some View {
        if state.isSearching {
            ProgressView("正在全库搜索「\(state.query)」...")
                .frame(maxWidth: .infinity)
                .padding(.vertical, 44)
        } else if store.appMode == .MUSIC {
            musicResultsView
        } else if store.videoSubMode == .KTV {
            ktvResultsView
        } else {
            cinemaResultsView
        }
    }

    private var canUseExternalSearch: Bool {
        store.settings.chartBridgeConfig.isConfigured && !isAudiobookSearchScope
    }

    private var visibleMusicTabs: [MusicSearchTab] {
        MusicSearchTab.allCases.filter { tab in
            tab != .EXTERNAL || canUseExternalSearch
        }
    }

    private var musicResultsView: some View {
        VStack(alignment: .leading, spacing: 14) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(visibleMusicTabs) { tab in
                        let count = musicTabCount(tab)
                        NeonPillChip(
                            title: tab.label(isAudiobook: isAudiobookSearchScope),
                            badge: count > 0 ? "\(count)" : nil,
                            isSelected: state.musicTab == tab
                        ) {
                            store.mediaSearch.musicTab = tab
                            if tab == .EXTERNAL && !state.externalSearchAttempted && !state.isSearchingExternal {
                                store.triggerExternalMusicSearch(state.query, autoFallback: false)
                            }
                        }
                        .fixedSize(horizontal: true, vertical: false)
                    }
                }
            }

            let jellyfinEmpty = state.musicTracks.isEmpty && state.musicAlbums.isEmpty && state.musicArtists.isEmpty && state.musicPlaylists.isEmpty

            if state.musicTab == .EXTERNAL {
                externalSearchSection
            } else if jellyfinEmpty {
                VStack(alignment: .leading, spacing: 14) {
                    NeonEmptyStateView(
                        icon: "magnifyingglass",
                        title: "Jellyfin 曲库未找到相关内容",
                        message: canUseExternalSearch
                            ? "已为您自动尝试通过音乐扩展服务检索外部曲源，或可切换其他媒体库试试。"
                            : "换个关键词，或在上方切换其他 Jellyfin 媒体库试试。"
                    )
                    if canUseExternalSearch {
                        externalSearchSection
                    }
                }
            } else {
                switch state.musicTab {
                case .ALL:
                    if !state.musicArtists.isEmpty {
                        searchArtistsSection(Array(state.musicArtists.prefix(8)))
                    }
                    if !state.musicAlbums.isEmpty {
                        searchAlbumsSection(
                            title: isAudiobookSearchScope ? "有声书" : "专辑与合集",
                            albums: Array(state.musicAlbums.prefix(8))
                        )
                    }
                    if !state.musicPlaylists.isEmpty {
                        searchPlaylistsSection(Array(state.musicPlaylists.prefix(6)))
                    }
                    if !state.musicTracks.isEmpty {
                        searchTracksSection(state.musicTracks, showLoadMore: state.hasMoreMusicTracks)
                    } else if canUseExternalSearch {
                        externalSearchSection
                    }
                    if canUseExternalSearch && !state.musicTracks.isEmpty {
                        if state.externalSearchAttempted {
                            externalSearchSection
                        } else {
                            Button {
                                store.mediaSearch.musicTab = .EXTERNAL
                                store.triggerExternalMusicSearch(state.query, autoFallback: false)
                            } label: {
                                Label("没找到想要的歌？去「外部扩展」搜一搜", systemImage: "globe")
                                    .frame(maxWidth: .infinity)
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.accent))
                        }
                    }
                case .TRACKS:
                    searchTracksSection(state.musicTracks, showLoadMore: state.hasMoreMusicTracks)
                case .ARTISTS:
                    searchArtistsSection(state.musicArtists)
                case .ALBUMS:
                    searchAlbumsSection(title: isAudiobookSearchScope ? "有声书" : "专辑", albums: state.musicAlbums)
                case .PLAYLISTS:
                    searchPlaylistsSection(state.musicPlaylists)
                case .EXTERNAL:
                    externalSearchSection
                }
            }
        }
    }

    private func musicTabCount(_ tab: MusicSearchTab) -> Int {
        switch tab {
        case .ALL: return state.musicTracks.count + state.musicAlbums.count + state.musicArtists.count + state.musicPlaylists.count
        case .TRACKS: return state.musicTracksTotalCount > 0 ? state.musicTracksTotalCount : state.musicTracks.count
        case .ARTISTS: return state.musicArtists.count
        case .ALBUMS: return state.musicAlbums.count
        case .PLAYLISTS: return state.musicPlaylists.count
        case .EXTERNAL: return state.externalTracks.count
        }
    }

    private var externalSearchSection: some View {
        let visibleTracks = state.filteredExternalTracks

        return VStack(alignment: .leading, spacing: 10) {
            NeonSectionHeader(
                title: "外部扩展搜索",
                subtitle: store.settings.chartBridgeConfig.serviceName,
                icon: "globe"
            ) {
                Button {
                    store.triggerExternalMusicSearch(state.query, autoFallback: false)
                } label: {
                    if state.isSearchingExternal {
                        ProgressView().scaleEffect(0.75)
                    } else {
                        Label("刷新", systemImage: "arrow.clockwise")
                    }
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                .disabled(state.isSearchingExternal)
            }

            if !state.externalAvailableSources.isEmpty {
                ExternalSourceFilterBar(
                    sources: state.externalAvailableSources,
                    selectedKey: state.selectedExternalSourceGroup,
                    onSelect: { store.selectExternalSearchSourceGroup($0) }
                )
            }

            if state.isSearchingExternal && visibleTracks.isEmpty {
                ProgressView("正在通过扩展服务检索外部曲目...")
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 28)
            } else if state.externalSearchUnsupported {
                NeonEmptyStateView(
                    icon: "exclamationmark.triangle",
                    title: "扩展服务暂未提供外部搜索接口",
                    message: state.externalSearchError ?? "请升级 music-bridge 服务端至支持 /api/v1/search 的版本。"
                )
            } else if let err = state.externalSearchError, !err.isEmpty, visibleTracks.isEmpty {
                VStack(alignment: .leading, spacing: 8) {
                    Text("外部搜索请求失败：\(err)")
                        .font(theme.captionFont(12.5))
                        .foregroundStyle(theme.error)
                    Button("重试") {
                        store.triggerExternalMusicSearch(state.query, autoFallback: false)
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.accent))
                }
                .neonCard(padding: 12)
            } else if state.externalTracks.isEmpty {
                NeonEmptyStateView(
                    icon: "music.note.list",
                    title: "未检索到外部匹配曲目",
                    message: "尝试输入更具体的「歌名 歌手」组合重新搜索。"
                )
            } else if visibleTracks.isEmpty {
                VStack(spacing: 10) {
                    Text("当前音源分类下暂无匹配曲目")
                        .font(theme.bodyFont(13.5, weight: .medium))
                        .foregroundStyle(theme.textSecondary)
                    Button("查看全部音源") {
                        store.selectExternalSearchSourceGroup("all")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.accent))
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 22)
                .neonCard(padding: 12)
            } else {
                LazyVStack(spacing: 8) {
                    ForEach(
                        Array(visibleTracks.enumerated()),
                        id: \.offset
                    ) { _, track in
                        externalTrackRow(track)
                    }
                }
            }
        }
    }

    private func externalTrackRow(_ track: MusicChartTrack) -> some View {
        return HStack(spacing: 10) {
            AsyncArtworkImage(
                urlString: track.coverUrl,
                cornerRadius: 8,
                placeholderIcon: "music.note"
            )
            .frame(width: 44, height: 44)

            VStack(alignment: .leading, spacing: 3) {
                Text(track.title)
                    .font(theme.bodyFont(14, weight: .semibold))
                    .foregroundStyle(theme.textPrimary)
                    .lineLimit(1)

                HStack(spacing: 6) {
                    Text(track.artist)
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                        .lineLimit(1)
                    if !track.album.trimmed.isEmpty {
                        Text("· \(track.album)")
                            .font(theme.captionFont(11))
                            .foregroundStyle(theme.textMuted)
                            .lineLimit(1)
                    }
                }

                ExternalSourceBadgeStrip(
                    track: track,
                    showMatchedBadge: true
                )
            }

            Spacer(minLength: 4)

            if track.isMatchedInLibrary {
                Button {
                    store.playExternalSearchTrack(track)
                } label: {
                    Label("播放", systemImage: "play.fill")
                }
                .buttonStyle(NeonPrimaryButtonStyle(compact: true))
            } else {
                if track.canPreviewStream {
                    Button {
                        store.playExternalSearchTrack(track)
                    } label: {
                        Image(systemName: "play.fill")
                            .font(.system(size: 12.5, weight: .bold))
                            .foregroundStyle(theme.accent)
                            .frame(width: 32, height: 32)
                            .background(Circle().fill(theme.accentSoft))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("试听")
                }

                if track.importStatus.isInFlight {
                    NeonStatusBadge(
                        text: track.importProgress.map { "\(track.importStatus.label) \($0)%" } ?? track.importStatus.label,
                        color: theme.accent
                    )
                } else if track.importStatus == .NEEDS_REVIEW {
                    Button {
                        store.closeMediaSearch()
                        store.openChartImportTasksScreen()
                    } label: {
                        Text("待审核")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.tertiary))
                } else {
                    Button {
                        store.requestExternalTrackImport(track)
                    } label: {
                        Label("补全", systemImage: "arrow.down.circle.fill")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.accent))
                }
            }
        }
        .neonCard(padding: 10)
        .contentShape(Rectangle())
        .onTapGesture {
            if track.isMatchedInLibrary || track.canPreviewStream {
                store.playExternalSearchTrack(track)
            }
        }
    }

    private func searchArtistsSection(_ artists: [JellyfinArtist]) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            NeonSectionHeader(title: "歌手 / 演播者", subtitle: "\(artists.count)", icon: "person.2.fill")
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 12) {
                    ForEach(artists) { artist in
                        Button {
                            store.closeMediaSearch()
                            store.selectedTab = .MUSIC_LIBRARY
                            store.openArtist(artist)
                        } label: {
                            VStack(spacing: 6) {
                                AsyncArtworkImage(urlString: artist.imageUrl, cornerRadius: 999, placeholderIcon: "person.fill")
                                    .frame(width: 74, height: 74)
                                    .clipShape(Circle())
                                Text(artist.name)
                                    .font(theme.captionFont(12, weight: .semibold))
                                    .foregroundStyle(theme.textPrimary)
                                    .lineLimit(1)
                                if let counts = formatArtistCountsSubtitle(albumCount: artist.albumCount, songCount: artist.songCount) {
                                    Text(counts)
                                        .font(theme.captionFont(10.5))
                                        .foregroundStyle(theme.textMuted)
                                        .lineLimit(1)
                                }
                                MediaRatingBadge(rating: artist.communityRating, compact: true)
                            }
                            .frame(width: 82)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }

    private func searchAlbumsSection(title: String, albums: [JellyfinAlbum]) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            NeonSectionHeader(title: title, subtitle: "\(albums.count)", icon: isAudiobookSearchScope ? "book.closed.fill" : "opticaldisc.fill")
            if albums.isEmpty {
                NeonEmptyStateView(icon: "opticaldisc", title: "暂无匹配结果", message: "尝试其他关键词或切换媒体库。")
            } else if state.useGridLayout {
                let minW: CGFloat = isRegular ? 160 : 138
                LazyVGrid(columns: [GridItem(.adaptive(minimum: minW), spacing: 12)], spacing: 12) {
                    ForEach(albums) { album in
                        Button {
                            openSearchAlbum(album)
                        } label: {
                            VStack(alignment: .leading, spacing: 6) {
                                AsyncArtworkImage(
                                    urlString: album.imageUrl,
                                    cornerRadius: theme.cardCorner - 2,
                                    placeholderIcon: store.isAudiobookAlbum(album) ? "book.closed.fill" : "opticaldisc"
                                )
                                .aspectRatio(1, contentMode: .fit)
                                Text(album.name)
                                    .font(theme.bodyFont(13.5, weight: .semibold))
                                    .foregroundStyle(theme.textPrimary)
                                    .lineLimit(1)
                                HStack(spacing: 4) {
                                    Text(album.artist)
                                        .font(theme.captionFont(11.5))
                                        .foregroundStyle(theme.textSecondary)
                                        .lineLimit(1)
                                    Spacer(minLength: 2)
                                    MediaRatingBadge(rating: album.communityRating, compact: true)
                                }
                            }
                        }
                        .buttonStyle(.plain)
                    }
                }
            } else {
                LazyVStack(spacing: 8) {
                    ForEach(albums) { album in
                        Button {
                            openSearchAlbum(album)
                        } label: {
                            HStack(spacing: 12) {
                                AsyncArtworkImage(
                                    urlString: album.imageUrl,
                                    cornerRadius: 10,
                                    placeholderIcon: store.isAudiobookAlbum(album) ? "book.closed.fill" : "opticaldisc"
                                )
                                .frame(width: 50, height: 50)
                                VStack(alignment: .leading, spacing: 3) {
                                    HStack(spacing: 6) {
                                        Text(album.name)
                                            .font(theme.bodyFont(14, weight: .semibold))
                                            .foregroundStyle(theme.textPrimary)
                                            .lineLimit(1)
                                        MediaRatingBadge(rating: album.communityRating, compact: true)
                                    }
                                    Text("\(album.artist)\(album.songCount > 0 ? " · \(album.songCount) 集/首" : "")")
                                        .font(theme.captionFont(11.5))
                                        .foregroundStyle(theme.textSecondary)
                                        .lineLimit(1)
                                }
                                Spacer()
                                Image(systemName: "chevron.right").foregroundStyle(theme.textMuted)
                            }
                            .neonCard(padding: 9)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }

    private func openSearchAlbum(_ album: JellyfinAlbum) {
        store.closeMediaSearch()
        if store.isAudiobookAlbum(album) {
            store.openAudiobookDetail(album)
        } else {
            store.selectedTab = .MUSIC_LIBRARY
            store.openAlbum(album)
        }
    }

    private func searchPlaylistsSection(_ playlists: [JellyfinPlaylist]) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            NeonSectionHeader(title: "歌单", subtitle: "\(playlists.count)", icon: "music.note.list")
            LazyVStack(spacing: 8) {
                ForEach(playlists) { pl in
                    Button {
                        store.closeMediaSearch()
                        store.selectedTab = .MUSIC_LIBRARY
                        store.openPlaylist(pl)
                    } label: {
                        HStack(spacing: 12) {
                            AsyncArtworkImage(urlString: pl.imageUrl, cornerRadius: 10, placeholderIcon: "music.note.list")
                                .frame(width: 48, height: 48)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(pl.name)
                                    .font(theme.bodyFont(14, weight: .semibold))
                                    .foregroundStyle(theme.textPrimary)
                                    .lineLimit(1)
                                Text("\(pl.songCount) 首歌曲")
                                    .font(theme.captionFont(11.5))
                                    .foregroundStyle(theme.textSecondary)
                            }
                            Spacer()
                            Image(systemName: "chevron.right").foregroundStyle(theme.textMuted)
                        }
                        .neonCard(padding: 9)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private func searchTracksSection(_ tracks: [JellyfinTrack], showLoadMore: Bool) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            NeonSectionHeader(
                title: isAudiobookSearchScope ? "匹配分集" : "单曲与章节",
                subtitle: state.musicTracksTotalCount > tracks.count ? "已加载 \(tracks.count) / \(state.musicTracksTotalCount)" : "\(tracks.count)",
                icon: "music.note"
            )
            if tracks.isEmpty {
                NeonEmptyStateView(icon: "music.note", title: "暂无匹配曲目", message: "换个关键词试试。")
            } else {
                LazyVStack(spacing: 8) {
                    ForEach(tracks) { track in
                        JellyfinTrackRow(
                            track: track,
                            isPlaying: store.music.currentTrack?.id == track.id,
                            onPlay: {
                                if track.isAudiobook || isAudiobookSearchScope {
                                    store.playAudiobookEpisode(track)
                                } else {
                                    store.playTrackFromSearch(track)
                                }
                            },
                            onAddToPlaylist: { addToPlaylistTrack = track }
                        )
                    }
                }
                if showLoadMore {
                    Button {
                        store.loadMoreMediaSearchTracks()
                    } label: {
                        HStack(spacing: 8) {
                            if state.isLoadingMoreMusicTracks { ProgressView() }
                            Text(state.isLoadingMoreMusicTracks ? "正在加载更多..." : "加载更多曲目")
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(NeonSecondaryButtonStyle())
                    .disabled(state.isLoadingMoreMusicTracks)
                }
            }
        }
    }

    // MARK: - Cinema & KTV Results

    private var cinemaResultsView: some View {
        VStack(alignment: .leading, spacing: 14) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(VideoSearchTab.allCases) { tab in
                        let cnt: Int = {
                            switch tab {
                            case .ALL: return state.jellyfinVideoResults.count + state.openListVideoResults.count + state.localVideoResults.count
                            case .JELLYFIN: return state.jellyfinVideoResults.count
                            case .OPENLIST: return state.openListVideoResults.count
                            case .LOCAL: return state.localVideoResults.count
                            }
                        }()
                        NeonPillChip(
                            title: tab.label,
                            badge: cnt > 0 ? "\(cnt)" : nil,
                            isSelected: state.videoTab == tab
                        ) {
                            store.mediaSearch.videoTab = tab
                        }
                    }
                }
            }

            let showJf = state.videoTab == .ALL || state.videoTab == .JELLYFIN
            let showOl = state.videoTab == .ALL || state.videoTab == .OPENLIST
            let showLo = state.videoTab == .ALL || state.videoTab == .LOCAL

            if state.jellyfinVideoResults.isEmpty && state.openListVideoResults.isEmpty && state.localVideoResults.isEmpty {
                NeonEmptyStateView(icon: "film", title: "未找到相关影视", message: "换个关键词或检查服务器连接。")
            } else {
                if showJf && !state.jellyfinVideoResults.isEmpty {
                    NeonSectionHeader(title: "Jellyfin 影视", subtitle: "\(state.jellyfinVideoResults.count) 部", icon: "play.tv")
                    if store.settings.videoGridLayout {
                        let minW: CGFloat = isRegular ? 156 : 132
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: minW), spacing: 12)], spacing: 12) {
                            ForEach(state.jellyfinVideoResults) { item in
                                Button {
                                    store.closeMediaSearch()
                                    store.playJellyfinVideo(item)
                                    if !item.isSeries && !item.isSeason { store.isFullscreen = true }
                                } label: {
                                    VStack(alignment: .leading, spacing: 5) {
                                        AsyncArtworkImage(urlString: item.imageUrl ?? item.backdropUrl, authHeader: item.authHeader, cornerRadius: theme.cardCorner - 2, placeholderIcon: "film")
                                            .aspectRatio(2.0 / 3.0, contentMode: .fit)
                                        Text(item.title)
                                            .font(theme.bodyFont(13, weight: .semibold))
                                            .foregroundStyle(theme.textPrimary)
                                            .lineLimit(1)
                                    }
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    } else {
                        LazyVStack(spacing: 8) {
                            ForEach(state.jellyfinVideoResults) { item in
                                HStack(spacing: 12) {
                                    AsyncArtworkImage(urlString: item.imageUrl ?? item.backdropUrl, authHeader: item.authHeader, cornerRadius: 8, placeholderIcon: "film")
                                        .frame(width: 48, height: 68)
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(item.title)
                                            .font(theme.bodyFont(14, weight: .semibold))
                                            .foregroundStyle(theme.textPrimary)
                                            .lineLimit(1)
                                        Text(item.displaySubtitle.isEmpty ? item.itemType : item.displaySubtitle)
                                            .font(theme.captionFont(11.5))
                                            .foregroundStyle(theme.textSecondary)
                                            .lineLimit(1)
                                    }
                                    Spacer()
                                    Image(systemName: "play.circle.fill").font(.system(size: 22)).foregroundStyle(theme.accent)
                                }
                                .neonCard(padding: 9)
                                .onTapGesture {
                                    store.closeMediaSearch()
                                    store.playJellyfinVideo(item)
                                    if !item.isSeries && !item.isSeason { store.isFullscreen = true }
                                }
                            }
                        }
                    }
                }

                if showOl && !state.openListVideoResults.isEmpty {
                    NeonSectionHeader(title: "OpenList 网盘", subtitle: "\(state.openListVideoResults.count)", icon: "externaldrive")
                    LazyVStack(spacing: 8) {
                        ForEach(state.openListVideoResults) { item in
                            HStack(spacing: 11) {
                                Image(systemName: "film.fill")
                                    .foregroundStyle(theme.accent)
                                    .frame(width: 38, height: 38)
                                    .background(RoundedRectangle(cornerRadius: 9).fill(theme.accentSoft))
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(item.title)
                                        .font(theme.bodyFont(14, weight: .semibold))
                                        .foregroundStyle(theme.textPrimary)
                                        .lineLimit(1)
                                    Text("\(item.artist) · \(MediaFileParser.formatFileSize(item.sizeBytes))")
                                        .font(theme.captionFont(11.5))
                                        .foregroundStyle(theme.textSecondary)
                                        .lineLimit(1)
                                }
                                Spacer()
                                Button("播放") {
                                    store.closeMediaSearch()
                                    store.playRemoteVideo(item)
                                    store.isFullscreen = true
                                }
                                .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                            }
                            .neonCard(padding: 9)
                        }
                    }
                }

                if showLo && !state.localVideoResults.isEmpty {
                    NeonSectionHeader(title: "本地视频", subtitle: "\(state.localVideoResults.count)", icon: "iphone")
                    LazyVStack(spacing: 8) {
                        ForEach(state.localVideoResults) { video in
                            HStack(spacing: 11) {
                                Image(systemName: "play.rectangle.fill")
                                    .foregroundStyle(theme.secondary)
                                    .frame(width: 38, height: 38)
                                    .background(RoundedRectangle(cornerRadius: 9).fill(theme.secondarySoft))
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(video.title)
                                        .font(theme.bodyFont(14, weight: .semibold))
                                        .foregroundStyle(theme.textPrimary)
                                        .lineLimit(1)
                                    Text(video.folderName)
                                        .font(theme.captionFont(11.5))
                                        .foregroundStyle(theme.textSecondary)
                                        .lineLimit(1)
                                }
                                Spacer()
                                Button("播放") {
                                    store.closeMediaSearch()
                                    store.playLocalVideo(video)
                                    store.isFullscreen = true
                                }
                                .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                            }
                            .neonCard(padding: 9)
                        }
                    }
                }
            }
        }
    }

    private var ktvResultsView: some View {
        VStack(alignment: .leading, spacing: 10) {
            if state.openListVideoResults.isEmpty {
                NeonEmptyStateView(icon: "mic.slash", title: "未搜索到匹配的 KTV 曲目", message: "请确认已添加 OpenList / WebDAV 曲库或尝试其他歌名/歌手。")
            } else {
                NeonSectionHeader(title: "KTV 点歌搜索结果", subtitle: "\(state.openListVideoResults.count) 首", icon: "mic.fill")
                LazyVStack(spacing: 8) {
                    ForEach(state.openListVideoResults) { item in
                        HStack(spacing: 10) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(item.title)
                                    .font(theme.bodyFont(14, weight: .semibold))
                                    .foregroundStyle(theme.textPrimary)
                                    .lineLimit(1)
                                Text("\(item.artist) · \(MediaFileParser.formatFileSize(item.sizeBytes))")
                                    .font(theme.captionFont(11.5))
                                    .foregroundStyle(theme.textSecondary)
                                    .lineLimit(1)
                            }
                            Spacer()
                            Button("顶歌") {
                                store.enqueueSong(item, pinToTop: true)
                                store.toastMessage = "已顶歌《\(item.title)》"
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.secondary))

                            Button("点歌") {
                                orderingRemoteItem = item
                            }
                            .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                        }
                        .neonCard(padding: 10)
                    }
                }
            }
        }
    }

    // MARK: - Highlighted Text Helper

    private func highlightedText(_ source: String, matching needle: String) -> Text {
        guard !needle.isEmpty,
              let range = source.range(of: needle, options: .caseInsensitive) else {
            return Text(source).foregroundColor(theme.textPrimary)
        }
        let prefix = String(source[..<range.lowerBound])
        let match = String(source[range])
        let suffix = String(source[range.upperBound...])
        return Text(prefix).foregroundColor(theme.textPrimary)
            + Text(match).foregroundColor(theme.accent).bold()
            + Text(suffix).foregroundColor(theme.textPrimary)
    }
}

// MARK: - Adaptive Wrap Chip Grid

private struct FlowChipsGrid<Content: View>: View {
    let items: [String]
    let content: (String) -> Content

    var body: some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 94), spacing: 8)], alignment: .leading, spacing: 8) {
            ForEach(items, id: \.self) { item in
                content(item)
            }
        }
    }
}
