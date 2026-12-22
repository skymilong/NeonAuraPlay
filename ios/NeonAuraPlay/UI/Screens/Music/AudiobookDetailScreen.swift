import SwiftUI
import NeonAuraCore

struct AudiobookDetailScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    @State private var searchDraft = ""
    @State private var overviewExpanded = false
    @State private var addToPlaylistTrack: JellyfinTrack? = nil
    @FocusState private var searchFocused: Bool

    private var detail: AudiobookDetailState { store.audiobookDetail }
    private var segmentSize: Int { AudiobookPagination.segmentSizeForTotal(detail.totalEpisodes) }

    var body: some View {
        VStack(spacing: 0) {
            if detail.isSearchOpen {
                topNavBar
                inBookSearchBar
            }

            if detail.isSearchOpen && !searchDraft.trimmed.isEmpty {
                searchResultsList
            } else {
                mainChapterView
            }
        }
        .neonAppBackground()
        .onAppear {
            searchDraft = detail.searchQuery
        }
        .sheet(item: $addToPlaylistTrack) { track in
            AddToPlaylistDialog(track: track)
        }
    }

    // MARK: - Top Navigation Bar

    private var topNavBar: some View {
        HStack(spacing: 10) {
            Button {
                store.closeAudiobookDetail()
            } label: {
                Image(systemName: "chevron.left")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundStyle(theme.textPrimary)
                    .frame(width: 36, height: 36)
                    .background(Circle().fill(theme.surfaceElevated))
            }
            .buttonStyle(.plain)
            .accessibilityLabel("返回")

            VStack(alignment: .leading, spacing: 1) {
                Text(detail.album?.name ?? "有声书详情")
                    .font(theme.bodyFont(15.5, weight: .bold))
                    .foregroundStyle(theme.textPrimary)
                    .lineLimit(1)
                if detail.totalEpisodes > 0 {
                    Text("共 \(detail.totalEpisodes) 集 · 每段 \(segmentSize) 集")
                        .font(theme.captionFont(11))
                        .foregroundStyle(theme.textSecondary)
                }
            }

            Spacer(minLength: 4)

            Button {
                store.toggleAudiobookSortOrder()
            } label: {
                let isPodcast = detail.album?.isPodcast == true
                Label(
                    isPodcast
                        ? (detail.sortAscending ? "最早优先" : "最新优先")
                        : (detail.sortAscending ? "正序" : "倒序"),
                    systemImage: detail.sortAscending ? "arrow.up.circle" : "arrow.down.circle"
                )
                .font(theme.captionFont(12, weight: .semibold))
            }
            .buttonStyle(NeonSecondaryButtonStyle(compact: true))

            Button {
                let nextOpen = !detail.isSearchOpen
                withAnimation(.easeInOut(duration: 0.18)) {
                    store.setAudiobookSearchOpen(nextOpen)
                }
                if nextOpen {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) { searchFocused = true }
                } else {
                    searchDraft = ""
                }
            } label: {
                Image(systemName: detail.isSearchOpen ? "xmark" : "magnifyingglass")
                    .font(.system(size: 14.5, weight: .semibold))
                    .foregroundStyle(detail.isSearchOpen ? theme.accent : theme.textPrimary)
                    .frame(width: 36, height: 36)
                    .background(Circle().fill(detail.isSearchOpen ? theme.accentSoft : theme.surfaceElevated))
            }
            .buttonStyle(.plain)
            .accessibilityLabel("书内搜索")
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background(theme.surface.opacity(0.92))
        .overlay(alignment: .bottom) {
            Rectangle().fill(theme.border.opacity(0.5)).frame(height: 0.6)
        }
    }

    // MARK: - In-Book Search Bar

    private var inBookSearchBar: some View {
        VStack(spacing: 6) {
            HStack(spacing: 8) {
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 13.5))
                        .foregroundStyle(theme.textMuted)
                    TextField("搜索章节名或集数（如 第123集 / 123）", text: $searchDraft)
                        .font(theme.bodyFont(14))
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                        .submitLabel(.search)
                        .focused($searchFocused)
                        .onChange(of: searchDraft) { val in
                            store.searchInAudiobook(val)
                        }
                        .onSubmit {
                            searchFocused = false
                            store.searchInAudiobook(searchDraft)
                        }
                    if !searchDraft.isEmpty {
                        Button {
                            searchDraft = ""
                            store.searchInAudiobook("")
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .foregroundStyle(theme.textMuted)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(Capsule().fill(theme.surfaceElevated))
                .overlay(Capsule().stroke(theme.border, lineWidth: 0.8))

                Button("搜章节") {
                    searchFocused = false
                    store.searchInAudiobook(searchDraft)
                }
                .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                .disabled(searchDraft.trimmed.isEmpty)
            }

            if let epHint = AudiobookPagination.extractEpisodeNumberHint(searchDraft),
               detail.totalEpisodes > 0,
               epHint >= 1,
               epHint <= detail.totalEpisodes {
                let rawOffset = detail.sortAscending ? (epHint - 1) : (detail.totalEpisodes - epHint)
                let segIdx = max(0, rawOffset / max(1, segmentSize))
                HStack(spacing: 8) {
                    Image(systemName: "arrow.turn.down.right")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundStyle(theme.accent)
                    Text("直达第 \(epHint) 集（位于分段 \(segIdx + 1)）")
                        .font(theme.captionFont(12, weight: .semibold))
                        .foregroundStyle(theme.textPrimary)
                    Spacer()
                    Button("跳转分段") {
                        searchDraft = ""
                        store.setAudiobookSearchOpen(false)
                        store.loadAudiobookSegment(index: segIdx)
                    }
                    .font(theme.captionFont(12, weight: .bold))
                    .foregroundStyle(theme.accent)
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(RoundedRectangle(cornerRadius: 10).fill(theme.accentSoft.opacity(0.45)))
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 8)
        .background(theme.surface.opacity(0.85))
    }

    // MARK: - Search Results Mode

    private var searchResultsList: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                if detail.isSearching {
                    ProgressView("正在检索全书章节...")
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 36)
                } else if detail.searchResults.isEmpty {
                    NeonEmptyStateView(
                        icon: "text.magnifyingglass",
                        title: "未找到匹配章节",
                        message: "尝试输入章节关键词或纯数字集数（如 88）。"
                    )
                } else {
                    NeonSectionHeader(title: "书内搜索结果", subtitle: "命中 \(detail.searchResults.count) 集", icon: "magnifyingglass")
                    LazyVStack(spacing: 8) {
                        ForEach(Array(detail.searchResults.enumerated()), id: \.element.id) { idx, track in
                            episodeRow(track, displayNum: track.indexNumber ?? (idx + 1), knownAscIndex: nil)
                        }
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 12)
            .padding(.bottom, 100)
        }
    }

    // MARK: - Main Immersive Chapter View (v1.0.14 / v1.0.16)

    private var mainChapterView: some View {
        GeometryReader { proxy in
            ScrollViewReader { scrollProxy in
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        Color.clear
                            .frame(height: 0)
                            .id("audiobook_top")

                        if let album = detail.album {
                            immersiveBookHero(album)
                        }

                    VStack(alignment: .leading, spacing: 14) {
                        if let album = detail.album, !album.overview.isEmpty {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(album.overview)
                                    .font(theme.captionFont(12.5))
                                    .foregroundStyle(theme.textSecondary)
                                    .lineLimit(overviewExpanded ? nil : 3)
                                Button(overviewExpanded ? "收起简介" : "展开简介") {
                                    withAnimation(.easeInOut(duration: 0.18)) { overviewExpanded.toggle() }
                                }
                                .font(theme.captionFont(11.5, weight: .semibold))
                                .foregroundStyle(theme.accent)
                                .buttonStyle(.plain)
                            }
                            .neonCard(padding: 12)
                        }

                        if let err = detail.error, !err.isEmpty {
                            Text(err)
                                .font(theme.captionFont(12.5))
                                .foregroundStyle(theme.error)
                                .neonCard(padding: 12)
                        }

                        if detail.segments.count > 1 {
                            segmentPickerSection(width: proxy.size.width)
                        }

                        let activeSeg = detail.activeSegment
                        let isPodcast = detail.album?.isPodcast == true
                        NeonSectionHeader(
                            title: activeSeg.map { "选集 · 第 \($0.label) 集" } ?? (isPodcast ? "节目剧集" : "全部章节"),
                            subtitle: isPodcast
                                ? (detail.sortAscending ? "最早优先" : "最新优先")
                                : (detail.sortAscending ? "正序连播" : "倒序浏览（播放自动按正序续播）"),
                            icon: "list.number"
                        )

                        if detail.isLoadingSegment && detail.segmentTracks.isEmpty {
                            CollectionTrackSkeletonRows(showCover: false)
                        } else if detail.isLoadingSegment {
                            ProgressView("正在加载剧集...")
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 36)
                        } else if detail.segmentTracks.isEmpty {
                            NeonEmptyStateView(
                                icon: "book.closed",
                                title: "该分段暂无剧集",
                                message: "点击上方其他分段或刷新重试。"
                            )
                        } else {
                            let startOffset = activeSeg?.startOffset ?? 0
                            LazyVStack(spacing: 8) {
                                ForEach(Array(detail.segmentTracks.enumerated()), id: \.element.id) { idx, track in
                                    let displayNum = AudiobookPagination.displayEpisodeNumber(
                                        segmentStartOffset: startOffset,
                                        indexInSegment: idx,
                                        totalEpisodes: max(detail.totalEpisodes, detail.segmentTracks.count),
                                        sortAscending: detail.sortAscending
                                    )
                                    let ascIdx = AudiobookPagination.ascendingIndexForSegmentItem(
                                        segmentStartOffset: startOffset,
                                        indexInSegment: idx,
                                        totalEpisodes: max(detail.totalEpisodes, detail.segmentTracks.count),
                                        sortAscending: detail.sortAscending
                                    )
                                    episodeRow(track, displayNum: displayNum, knownAscIndex: ascIdx)
                                }
                            }
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, 10)
                    .padding(.bottom, 100)
                }
                }
                .id("audiobook:\(detail.album?.id ?? "")")
                .onChange(of: detail.selectedSegmentIndex) { _ in
                    scrollProxy.scrollTo("audiobook_top", anchor: .top)
                }
                .onChange(of: detail.sortAscending) { _ in
                    scrollProxy.scrollTo("audiobook_top", anchor: .top)
                }
            }
        }
    }

    private func immersiveBookHero(_ album: JellyfinAlbum) -> some View {
        let isPodcast = album.isPodcast
        let resumeIdx = detail.segmentTracks.firstIndex(where: { $0.playbackPositionMs > 5_000 })
        let targetTrack = resumeIdx.map { detail.segmentTracks[$0] } ?? detail.segmentTracks.first
        let startOffset = detail.activeSegment?.startOffset ?? 0
        let knownAsc = AudiobookPagination.ascendingIndexForSegmentItem(
            segmentStartOffset: startOffset,
            indexInSegment: resumeIdx ?? 0,
            totalEpisodes: max(detail.totalEpisodes, detail.segmentTracks.count),
            sortAscending: detail.sortAscending
        )

        var pillActions: [HeroFloatingPillAction] = [
            HeroFloatingPillAction(
                id: "play",
                icon: "play.fill",
                label: resumeIdx != nil ? "继续收听" : "开始收听",
                highlighted: true,
                isEnabled: targetTrack != nil
            ) {
                if let targetTrack {
                    store.playAudiobookEpisode(targetTrack, knownAscendingIndex: knownAsc)
                }
            },
            HeroFloatingPillAction(
                id: "sort",
                icon: detail.sortAscending ? "arrow.up.circle" : "arrow.down.circle",
                label: isPodcast ? (detail.sortAscending ? "最早优先" : "最新优先") : (detail.sortAscending ? "正序" : "倒序")
            ) {
                store.toggleAudiobookSortOrder()
            }
        ]

        if store.settings.chartBridgeConfig.isConfigured {
            let isSub = store.isAlbumSubscribed(album.id)
            let isBusy = store.subscriptionHub.togglingAlbumIds.contains(album.id)
            pillActions.append(
                HeroFloatingPillAction(
                    id: "subscribe",
                    icon: isSub ? "bell.fill" : "bell",
                    label: isSub ? "已订阅" : "订阅更新",
                    highlighted: isSub,
                    isLoading: isBusy
                ) {
                    store.toggleAlbumSubscription(album)
                }
            )
        } else {
            pillActions.append(
                HeroFloatingPillAction(
                    id: "search",
                    icon: "magnifyingglass",
                    label: "搜剧集"
                ) {
                    withAnimation(.easeInOut(duration: 0.18)) {
                        store.setAudiobookSearchOpen(true)
                    }
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) { searchFocused = true }
                }
            )
        }

        return ImmersiveBlurredCoverHero(
            coverUrl: album.imageUrl,
            placeholderIcon: isPodcast ? "dot.radiowaves.left.and.right" : "book.closed.fill",
            title: album.name,
            onBack: { store.closeAudiobookDetail() },
            topTrailing: {
                Button {
                    let nextOpen = !detail.isSearchOpen
                    withAnimation(.easeInOut(duration: 0.18)) {
                        store.setAudiobookSearchOpen(nextOpen)
                    }
                    if nextOpen {
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) { searchFocused = true }
                    } else {
                        searchDraft = ""
                    }
                } label: {
                    Image(systemName: detail.isSearchOpen ? "xmark" : "magnifyingglass")
                        .font(.system(size: 14.5, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 36, height: 36)
                        .background(Circle().fill(Color.black.opacity(0.34)))
                        .overlay(Circle().stroke(Color.white.opacity(0.18), lineWidth: 0.7))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("书内搜索")
            },
            metaContent: {
                Text(album.artist.isEmpty ? (isPodcast ? "播客频道" : "有声读物") : album.artist)
                    .font(theme.bodyFont(13.5, weight: .medium))
                    .foregroundStyle(.white.opacity(0.84))
                    .lineLimit(1)

                HStack(spacing: 6) {
                    if detail.totalEpisodes > 0 {
                        Text("\(detail.totalEpisodes) 集")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 2.5)
                            .background(Capsule().fill(theme.accent.opacity(0.85)))
                    }
                    if isPodcast {
                        ForEach(album.podcastSubGenres.prefix(2), id: \.self) { g in
                            Text(g)
                                .font(.system(size: 10.5, weight: .semibold))
                                .foregroundStyle(.white.opacity(0.92))
                                .padding(.horizontal, 7)
                                .padding(.vertical, 2.5)
                                .background(Capsule().fill(Color.white.opacity(0.18)))
                        }
                    } else if let year = album.year {
                        Text("\(year)")
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundStyle(.white.opacity(0.85))
                            .padding(.horizontal, 7)
                            .padding(.vertical, 2.5)
                            .background(Capsule().fill(Color.white.opacity(0.16)))
                    }
                }
            },
            pillActions: pillActions
        )
    }

    private func segmentPickerSection(width: CGFloat) -> some View {
        let colCount: Int = width >= 920 ? 6 : (width >= 600 ? 4 : 3)
        let columns = Array(repeating: GridItem(.flexible(), spacing: 8), count: colCount)

        return VStack(alignment: .leading, spacing: 8) {
            NeonSectionHeader(
                title: "快速选集分段",
                subtitle: "共 \(detail.segments.count) 段",
                icon: "square.grid.3x3.fill"
            )

            LazyVGrid(columns: columns, spacing: 8) {
                ForEach(detail.segments) { seg in
                    let selected = seg.index == detail.selectedSegmentIndex
                    Button {
                        store.loadAudiobookSegment(index: seg.index)
                    } label: {
                        Text(seg.label)
                            .font(.system(size: 12.5, weight: selected ? .bold : .medium, design: .monospaced))
                            .foregroundStyle(selected ? theme.onAccent : theme.textPrimary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 8)
                            .background(
                                RoundedRectangle(cornerRadius: theme.buttonCorner, style: .continuous)
                                    .fill(selected ? theme.accent : theme.surface)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: theme.buttonCorner, style: .continuous)
                                    .stroke(selected ? Color.clear : theme.border, lineWidth: max(0.6, theme.borderWidth))
                            )
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private func episodeRow(_ track: JellyfinTrack, displayNum: Int, knownAscIndex: Int?) -> some View {
        let isPlaying = store.music.currentTrack?.id == track.id
        let hasResume = track.playbackPositionMs > 5_000 && track.durationMs > 0
        let progress = hasResume ? min(1.0, max(0.0, Double(track.playbackPositionMs) / Double(track.durationMs))) : 0

        return HStack(spacing: 11) {
            Text("\(displayNum)")
                .font(.system(size: 12.5, weight: isPlaying ? .bold : .semibold, design: .monospaced))
                .foregroundStyle(isPlaying ? theme.accent : theme.textMuted)
                .frame(minWidth: 32, alignment: .trailing)

            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    if isPlaying {
                        Image(systemName: "waveform")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundStyle(theme.accent)
                    }
                    Text(track.title)
                        .font(theme.bodyFont(14, weight: isPlaying ? .bold : .semibold))
                        .foregroundStyle(isPlaying ? theme.accent : theme.textPrimary)
                        .lineLimit(1)
                    if track.hasLyrics {
                        NeonStatusBadge(text: "台词", color: theme.secondary)
                    }
                }

                HStack(spacing: 6) {
                    if track.durationMs > 0 {
                        Text(MediaFileParser.formatDurationMs(track.durationMs))
                    }
                    if hasResume {
                        Text("· 已播 \(MediaFileParser.formatDurationMs(track.playbackPositionMs))")
                            .foregroundStyle(theme.secondary)
                    }
                }
                .font(theme.captionFont(11.5))
                .foregroundStyle(theme.textSecondary)

                if hasResume {
                    GeometryReader { geo in
                        ZStack(alignment: .leading) {
                            Capsule().fill(theme.surfaceHighest)
                            Capsule().fill(theme.secondary).frame(width: geo.size.width * progress)
                        }
                    }
                    .frame(height: 3)
                }
            }

            Spacer(minLength: 4)

            Button {
                store.toggleFavorite(track)
            } label: {
                Image(systemName: track.isFavorite ? "heart.fill" : "heart")
                    .font(.system(size: 14))
                    .foregroundStyle(track.isFavorite ? theme.accent : theme.textMuted)
                    .frame(width: 30, height: 30)
            }
            .buttonStyle(.plain)

            Menu {
                Button {
                    store.playAudiobookEpisode(track, knownAscendingIndex: knownAscIndex)
                } label: {
                    Label("从此集开始正序连播", systemImage: "play.fill")
                }
                Button {
                    store.playMusicNext(track)
                } label: {
                    Label("下一集播放", systemImage: "text.insert")
                }
                Button {
                    addToPlaylistTrack = track
                } label: {
                    Label("添加到歌单...", systemImage: "music.note.list")
                }
            } label: {
                Image(systemName: "ellipsis")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(theme.textSecondary)
                    .frame(width: 30, height: 30)
            }
        }
        .neonCard(elevated: isPlaying, padding: 10)
        .contentShape(Rectangle())
        .onTapGesture {
            store.playAudiobookEpisode(track, knownAscendingIndex: knownAscIndex)
        }
    }
}
