import SwiftUI
import NeonAuraCore

// MARK: - Shared Filtering Helper

private func filterTracks(_ tracks: [JellyfinTrack], query: String) -> [JellyfinTrack] {
    let q = query.trimmed.lowercased()
    guard !q.isEmpty else { return tracks }
    return tracks.filter {
        $0.title.lowercased().contains(q)
            || $0.artist.lowercased().contains(q)
            || $0.album.lowercased().contains(q)
    }
}

// MARK: - Immersive Artist Detail View (v1.0.16 / v1.0.17)

struct JellyfinArtistDetailView: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    private enum ArtistTab: String, CaseIterable, Identifiable {
        case songs = "音乐"
        case albums = "专辑"
        var id: String { rawValue }
    }

    let artist: JellyfinArtist
    @State private var selectedTab: ArtistTab = .songs
    @State private var addToPlaylistTrack: JellyfinTrack? = nil
    @State private var showSearch = false
    @State private var inlineQuery = ""
    @State private var overviewExpanded = false

    private var isRegular: Bool { horizontalSizeClass == .regular }
    private var visibleTracks: [JellyfinTrack] { filterTracks(store.music.collectionTracks, query: inlineQuery) }
    private var latestAlbum: JellyfinAlbum? {
        store.music.selectedArtistAlbums.max(by: { ($0.year ?? 0) < ($1.year ?? 0) })
            ?? store.music.selectedArtistAlbums.first
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                artistHeroSection

                // Rising content sheet (cleanly spaced below hero — no overlap with latest album strip, v1.0.17)
                VStack(alignment: .leading, spacing: 14) {
                    if showSearch {
                        NeonSearchField(
                            text: $inlineQuery,
                            placeholder: "在歌手曲目中快速筛选...",
                            onSubmit: {},
                            onClear: { inlineQuery = "" }
                        )
                    }

                    if !artist.overview.isEmpty {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(artist.overview)
                                .font(theme.bodyFont(13))
                                .foregroundStyle(theme.textSecondary)
                                .lineLimit(overviewExpanded ? nil : 2)
                            Button(overviewExpanded ? "收起简介" : "展开简介") {
                                withAnimation { overviewExpanded.toggle() }
                            }
                            .font(theme.captionFont(11.5, weight: .semibold))
                            .foregroundStyle(theme.accent)
                            .buttonStyle(.plain)
                        }
                        .neonCard(padding: 12)
                    }

                    // Latest Album Strip (v1.0.16 / v1.0.17 non-overlapping flow position)
                    if let latest = latestAlbum, inlineQuery.trimmed.isEmpty {
                        Button {
                            store.openAlbum(latest)
                        } label: {
                            HStack(spacing: 12) {
                                AsyncArtworkImage(urlString: latest.imageUrl, cornerRadius: 10, placeholderIcon: "opticaldisc", maxPixelSize: 160)
                                    .frame(width: 48, height: 48)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("最新专辑")
                                        .font(theme.captionFont(10.5, weight: .bold))
                                        .foregroundStyle(theme.accent)
                                    Text(latest.name)
                                        .font(theme.bodyFont(14, weight: .semibold))
                                        .foregroundStyle(theme.textPrimary)
                                        .lineLimit(1)
                                    if let y = latest.year {
                                        HStack(spacing: 6) {
                                            Text("\(y) · \(latest.songCount > 0 ? "\(latest.songCount) 首" : "专辑")")
                                                .font(theme.captionFont(11.5))
                                                .foregroundStyle(theme.textSecondary)
                                            MediaRatingBadge(rating: latest.communityRating, compact: true)
                                        }
                                    } else {
                                        MediaRatingBadge(rating: latest.communityRating, compact: true)
                                    }
                                }
                                Spacer()
                                Image(systemName: "chevron.right")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundStyle(theme.textMuted)
                            }
                            .neonCard(padding: 10)
                        }
                        .buttonStyle(.plain)
                    }

                    // Segmented Tab Bar: 音乐 / 专辑 + Sort Selector
                    HStack(spacing: 8) {
                        ForEach(ArtistTab.allCases) { tab in
                            let active = selectedTab == tab
                            let songTabCount = inlineQuery.trimmed.isEmpty
                                ? max(visibleTracks.count, store.music.collectionTracksTotalCount, artist.songCount)
                                : visibleTracks.count
                            let albumTabCount = max(store.music.selectedArtistAlbums.count, artist.albumCount)
                            let countLabel = tab == .songs ? "\(songTabCount)" : "\(albumTabCount)"
                            Button {
                                withAnimation(.easeInOut(duration: 0.18)) { selectedTab = tab }
                            } label: {
                                HStack(spacing: 5) {
                                    Text(tab.rawValue)
                                        .font(theme.labelFont(13.5, weight: active ? .bold : .medium))
                                    Text(countLabel)
                                        .font(theme.captionFont(11, weight: .semibold))
                                        .opacity(0.8)
                                }
                                .foregroundStyle(active ? theme.onAccent : theme.textSecondary)
                                .padding(.horizontal, 16)
                                .padding(.vertical, 8)
                                .background(Capsule().fill(active ? theme.accent : theme.surfaceElevated))
                            }
                            .buttonStyle(.plain)
                        }
                        Spacer()
                        if selectedTab == .songs || !inlineQuery.trimmed.isEmpty {
                            MediaSortSelectorChip(
                                selected: store.music.collectionTrackSort == .DEFAULT_ORDER ? .RATING : store.music.collectionTrackSort,
                                options: [.RATING, .NAME, .RECENT]
                            ) { option in
                                store.setCollectionTrackSort(option)
                            }
                        } else {
                            MediaSortSelectorChip(
                                selected: store.music.artistAlbumSort == .DEFAULT_ORDER ? .RATING : store.music.artistAlbumSort,
                                options: [.RATING, .NAME, .RECENT]
                            ) { option in
                                store.setArtistAlbumSort(option)
                            }
                        }
                    }
                    .padding(.top, 2)

                    if selectedTab == .songs || !inlineQuery.trimmed.isEmpty {
                        if store.music.isLoadingCollection && visibleTracks.isEmpty {
                            CollectionTrackSkeletonRows(showCover: true)
                        } else if visibleTracks.isEmpty {
                            NeonEmptyStateView(icon: "music.note", title: inlineQuery.trimmed.isEmpty ? "暂无曲目" : "未筛选到匹配歌曲", message: "尝试清空筛选词或切换其他歌手。")
                        } else {
                            LazyVStack(spacing: 8) {
                                ForEach(Array(visibleTracks.enumerated()), id: \.element.id) { idx, track in
                                    JellyfinTrackRow(
                                        track: track,
                                        isPlaying: store.music.currentTrack?.id == track.id,
                                        indexNumber: idx + 1,
                                        onPlay: { store.playMusic(track, queue: visibleTracks) },
                                        onAddToPlaylist: { addToPlaylistTrack = track }
                                    )
                                }
                            }
                        }

                        if store.music.hasMoreCollectionTracks && !store.music.isLoadingCollection && inlineQuery.trimmed.isEmpty {
                            Button {
                                store.loadMoreDetailTracks()
                            } label: {
                                HStack(spacing: 8) {
                                    if store.music.isLoadingMoreCollectionTracks { ProgressView() }
                                    Text(store.music.isLoadingMoreCollectionTracks ? "正在加载更多..." : "加载更多曲目（\(store.music.collectionTracks.count) / \(store.music.collectionTracksTotalCount)）")
                                }
                                .frame(maxWidth: .infinity)
                            }
                            .buttonStyle(NeonSecondaryButtonStyle())
                            .disabled(store.music.isLoadingMoreCollectionTracks)
                        }
                    } else {
                        if store.music.selectedArtistAlbums.isEmpty {
                            NeonEmptyStateView(icon: "opticaldisc", title: "暂无专辑", message: "该歌手在当前媒体库下暂无专辑记录。")
                        } else {
                            let minW: CGFloat = isRegular ? 168 : 148
                            LazyVGrid(columns: [GridItem(.adaptive(minimum: minW), spacing: 12)], spacing: 14) {
                                ForEach(store.music.selectedArtistAlbums) { album in
                                    Button {
                                        store.openAlbum(album)
                                    } label: {
                                        VStack(alignment: .leading, spacing: 6) {
                                            AsyncArtworkImage(urlString: album.imageUrl, cornerRadius: 12, placeholderIcon: "opticaldisc")
                                                .aspectRatio(1, contentMode: .fit)
                                            Text(album.name)
                                                .font(theme.bodyFont(13.5, weight: .semibold))
                                                .foregroundStyle(theme.textPrimary)
                                                .lineLimit(1)
                                            HStack(spacing: 6) {
                                                if let year = album.year {
                                                    Text("\(year)")
                                                        .font(theme.captionFont(11.5))
                                                        .foregroundStyle(theme.textSecondary)
                                                }
                                                MediaRatingBadge(rating: album.communityRating, compact: true)
                                            }
                                        }
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 10)
                .padding(.bottom, 120)
            }
        }
        .sheet(item: $addToPlaylistTrack) { track in
            AddToPlaylistDialog(track: track)
        }
    }

    private var artistHeroSection: some View {
        VStack(spacing: 14) {
            HStack {
                Button {
                    store.closeMusicDetail()
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 36, height: 36)
                        .background(Circle().fill(Color.black.opacity(0.34)))
                        .overlay(Circle().stroke(Color.white.opacity(0.18), lineWidth: 0.7))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("返回歌手")

                Spacer()

                Button {
                    withAnimation(.easeInOut(duration: 0.18)) {
                        showSearch.toggle()
                        if !showSearch { inlineQuery = "" }
                    }
                } label: {
                    Image(systemName: showSearch ? "xmark" : "magnifyingglass")
                        .font(.system(size: 14.5, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 36, height: 36)
                        .background(Circle().fill(Color.black.opacity(0.34)))
                        .overlay(Circle().stroke(Color.white.opacity(0.18), lineWidth: 0.7))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("筛选曲目")
            }

            AsyncArtworkImage(urlString: artist.imageUrl, cornerRadius: 999, placeholderIcon: "person.fill", maxPixelSize: 512)
                .frame(width: 112, height: 112)
                .clipShape(Circle())
                .overlay(Circle().stroke(Color.white.opacity(0.28), lineWidth: 2))
                .shadow(color: Color.black.opacity(0.45), radius: 20, y: 10)

            VStack(spacing: 5) {
                Text(artist.name)
                    .font(theme.headlineFont(24, weight: .bold))
                    .foregroundStyle(.white)
                    .multilineTextAlignment(.center)
                    .lineLimit(2)

                let effectiveAlbums = max(artist.albumCount, store.music.selectedArtistAlbums.count)
                let effectiveSongs = max(
                    artist.songCount,
                    store.music.collectionTracksTotalCount,
                    store.music.collectionTracks.count
                )
                HStack(spacing: 8) {
                    if let subtitle = formatArtistCountsSubtitle(albumCount: effectiveAlbums, songCount: effectiveSongs) {
                        Text(subtitle)
                            .font(theme.captionFont(12.5, weight: .medium))
                            .foregroundStyle(.white.opacity(0.8))
                    }
                    MediaRatingBadge(rating: artist.communityRating, onDarkSurface: true)
                }
            }

            if !visibleTracks.isEmpty {
                HStack(spacing: 12) {
                    Button {
                        if let first = visibleTracks.first {
                            store.playMusic(first, queue: visibleTracks)
                        }
                    } label: {
                        Label("播放热门", systemImage: "play.fill")
                            .font(theme.labelFont(13.5, weight: .bold))
                            .foregroundStyle(theme.onAccent)
                            .padding(.horizontal, 20)
                            .padding(.vertical, 10)
                            .background(Capsule().fill(theme.accent))
                    }
                    .buttonStyle(.plain)

                    Button {
                        store.setMusicPlayMode(.SHUFFLE)
                        if let pick = visibleTracks.randomElement() {
                            store.playMusic(pick, queue: visibleTracks)
                        }
                    } label: {
                        Label("随机播放", systemImage: "shuffle")
                            .font(theme.labelFont(13.5, weight: .semibold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 18)
                            .padding(.vertical, 10)
                            .background(Capsule().fill(Color.white.opacity(0.16)))
                            .overlay(Capsule().stroke(Color.white.opacity(0.25), lineWidth: 0.8))
                    }
                    .buttonStyle(.plain)
                }
                .padding(.top, 2)
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 12)
        .padding(.bottom, 26)
        .frame(maxWidth: .infinity)
        .background {
            // Full-bleed blurred artist photo backdrop inside .background so .scaledToFill never inflates layout width/height
            GeometryReader { geo in
                ZStack {
                    AsyncArtworkImage(urlString: artist.imageUrl, cornerRadius: 0, placeholderIcon: "person.fill", maxPixelSize: 240)
                        .scaledToFill()
                        .frame(width: geo.size.width, height: geo.size.height)
                        .blur(radius: 26)
                        .scaleEffect(1.2)

                    LinearGradient(
                        colors: [
                            Color.black.opacity(0.32),
                            Color.black.opacity(0.58),
                            theme.background
                        ],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                }
                .clipped()
            }
        }
        .clipped()
    }
}

// MARK: - Immersive Album Detail View (v1.0.16)

struct JellyfinAlbumDetailView: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    let album: JellyfinAlbum
    @State private var addToPlaylistTrack: JellyfinTrack? = nil
    @State private var showSearch = false
    @State private var inlineQuery = ""
    @State private var overviewExpanded = false
    @State private var artistPickerCandidates: [String] = []
    @State private var showArtistPicker = false

    private var visibleTracks: [JellyfinTrack] { filterTracks(store.music.collectionTracks, query: inlineQuery) }

    private func handleArtistTap() {
        let candidates = JellyfinMetadataParser.extractArtistCandidates(
            rawArtist: album.artist,
            knownArtistNames: store.music.artists.map(\.name)
        )
        guard !candidates.isEmpty else { return }
        if candidates.count == 1 {
            store.openArtistByNameFromPlayer(candidates[0])
        } else {
            artistPickerCandidates = candidates
            showArtistPicker = true
        }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                ImmersiveBlurredCoverHero(
                    coverUrl: album.imageUrl,
                    placeholderIcon: "opticaldisc",
                    title: album.name,
                    onBack: { store.closeMusicDetail() },
                    topTrailing: {
                        Button {
                            withAnimation(.easeInOut(duration: 0.18)) {
                                showSearch.toggle()
                                if !showSearch { inlineQuery = "" }
                            }
                        } label: {
                            Image(systemName: showSearch ? "xmark" : "magnifyingglass")
                                .font(.system(size: 14.5, weight: .bold))
                                .foregroundStyle(.white)
                                .frame(width: 36, height: 36)
                                .background(Circle().fill(Color.black.opacity(0.34)))
                                .overlay(Circle().stroke(Color.white.opacity(0.18), lineWidth: 0.7))
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("筛选曲目")
                    },
                    metaContent: {
                        if !album.artist.trimmed.isEmpty {
                            Button(action: handleArtistTap) {
                                HStack(spacing: 3) {
                                    Text(album.artist)
                                        .font(theme.bodyFont(14, weight: .semibold))
                                        .foregroundStyle(.white.opacity(0.92))
                                        .lineLimit(1)
                                    Image(systemName: "chevron.right")
                                        .font(.system(size: 10.5, weight: .bold))
                                        .foregroundStyle(.white.opacity(0.68))
                                }
                            }
                            .buttonStyle(.plain)
                        }

                        HStack(spacing: 6) {
                            if let year = album.year {
                                Text("\(year)")
                            }
                            let total = store.music.collectionTracksTotalCount > 0 ? store.music.collectionTracksTotalCount : store.music.collectionTracks.count
                            Text("· \(total) 首曲目")
                            MediaRatingBadge(rating: album.communityRating, onDarkSurface: true)
                        }
                        .font(theme.captionFont(12))
                        .foregroundStyle(.white.opacity(0.75))
                    },
                    pillActions: [
                        HeroFloatingPillAction(
                            id: "play_all",
                            icon: "play.fill",
                            label: "播放全部",
                            highlighted: true,
                            isEnabled: !visibleTracks.isEmpty
                        ) {
                            if let first = visibleTracks.first {
                                store.playMusic(first, queue: visibleTracks)
                            }
                        },
                        HeroFloatingPillAction(
                            id: "shuffle",
                            icon: "shuffle",
                            label: "随机播放",
                            isEnabled: !visibleTracks.isEmpty
                        ) {
                            store.setMusicPlayMode(.SHUFFLE)
                            if let pick = visibleTracks.randomElement() {
                                store.playMusic(pick, queue: visibleTracks)
                            }
                        }
                    ]
                )

                VStack(alignment: .leading, spacing: 12) {
                    if showSearch {
                        NeonSearchField(
                            text: $inlineQuery,
                            placeholder: "在当前专辑内快速筛选曲目...",
                            onSubmit: {},
                            onClear: { inlineQuery = "" }
                        )
                    }

                    if !album.overview.isEmpty {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(album.overview)
                                .font(theme.bodyFont(13))
                                .foregroundStyle(theme.textSecondary)
                                .lineLimit(overviewExpanded ? nil : 3)
                            Button(overviewExpanded ? "收起简介" : "展开简介") {
                                withAnimation { overviewExpanded.toggle() }
                            }
                            .font(theme.captionFont(11.5, weight: .semibold))
                            .foregroundStyle(theme.accent)
                            .buttonStyle(.plain)
                        }
                        .neonCard(padding: 12)
                    }

                    if store.music.isLoadingCollection && visibleTracks.isEmpty {
                        CollectionTrackSkeletonRows(showCover: false)
                    } else if visibleTracks.isEmpty {
                        NeonEmptyStateView(icon: "opticaldisc", title: inlineQuery.trimmed.isEmpty ? "专辑暂无曲目" : "未筛选到匹配歌曲", message: "尝试清空筛选词或刷新媒体库。")
                    } else {
                        HStack {
                            let total = inlineQuery.trimmed.isEmpty
                                ? max(visibleTracks.count, store.music.collectionTracksTotalCount)
                                : visibleTracks.count
                            Text("曲目列表 (\(total))")
                                .font(theme.captionFont(12, weight: .medium))
                                .foregroundStyle(theme.textSecondary)
                            Spacer()
                            MediaSortSelectorChip(
                                selected: store.music.collectionTrackSort,
                                options: [.RATING, .NAME, .RECENT, .DEFAULT_ORDER],
                                defaultOrderLabel: "专辑曲序",
                                defaultOrderShortLabel: "曲序"
                            ) { option in
                                store.setCollectionTrackSort(option)
                            }
                        }

                        LazyVStack(spacing: 8) {
                            ForEach(Array(visibleTracks.enumerated()), id: \.element.id) { idx, track in
                                JellyfinTrackRow(
                                    track: track,
                                    isPlaying: store.music.currentTrack?.id == track.id,
                                    indexNumber: store.music.collectionTrackSort == .DEFAULT_ORDER
                                        ? (track.indexNumber ?? (idx + 1))
                                        : (idx + 1),
                                    onPlay: { store.playMusic(track, queue: visibleTracks) },
                                    onAddToPlaylist: { addToPlaylistTrack = track }
                                )
                            }
                        }
                    }

                    if store.music.hasMoreCollectionTracks && !store.music.isLoadingCollection && inlineQuery.trimmed.isEmpty {
                        Button {
                            store.loadMoreDetailTracks()
                        } label: {
                            HStack(spacing: 8) {
                                if store.music.isLoadingMoreCollectionTracks { ProgressView() }
                                Text(store.music.isLoadingMoreCollectionTracks ? "正在加载更多..." : "加载更多曲目（\(store.music.collectionTracks.count) / \(store.music.collectionTracksTotalCount)）")
                            }
                            .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(NeonSecondaryButtonStyle())
                        .disabled(store.music.isLoadingMoreCollectionTracks)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 10)
                .padding(.bottom, 120)
            }
        }
        .sheet(item: $addToPlaylistTrack) { track in
            AddToPlaylistDialog(track: track)
        }
        .confirmationDialog("选择要查看的歌手", isPresented: $showArtistPicker, titleVisibility: .visible) {
            ForEach(artistPickerCandidates, id: \.self) { name in
                Button(name) {
                    store.openArtistByNameFromPlayer(name)
                }
            }
            Button("取消", role: .cancel) {}
        }
    }
}

// MARK: - Immersive Playlist Detail View (v1.0.16)

struct JellyfinPlaylistDetailView: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    let playlist: JellyfinPlaylist
    @State private var addToPlaylistTrack: JellyfinTrack? = nil
    @State private var confirmDelete = false
    @State private var showSearch = false
    @State private var inlineQuery = ""
    @State private var overviewExpanded = false

    private var activePlaylist: JellyfinPlaylist {
        store.music.playlists.first(where: { $0.id == playlist.id })
            ?? (store.music.selectedPlaylist?.id == playlist.id ? store.music.selectedPlaylist : nil)
            ?? playlist
    }

    private var visibleTracks: [JellyfinTrack] { filterTracks(store.music.collectionTracks, query: inlineQuery) }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                ImmersiveBlurredCoverHero(
                    coverUrl: activePlaylist.imageUrl,
                    placeholderIcon: "music.note.list",
                    title: activePlaylist.name,
                    onBack: { store.closeMusicDetail() },
                    topTrailing: {
                        HStack(spacing: 8) {
                            Button {
                                withAnimation(.easeInOut(duration: 0.18)) {
                                    showSearch.toggle()
                                    if !showSearch { inlineQuery = "" }
                                }
                            } label: {
                                Image(systemName: showSearch ? "xmark" : "magnifyingglass")
                                    .font(.system(size: 14.5, weight: .bold))
                                    .foregroundStyle(.white)
                                    .frame(width: 36, height: 36)
                                    .background(Circle().fill(Color.black.opacity(0.34)))
                                    .overlay(Circle().stroke(Color.white.opacity(0.18), lineWidth: 0.7))
                            }
                            .buttonStyle(.plain)

                            if activePlaylist.canDelete {
                                Button {
                                    confirmDelete = true
                                } label: {
                                    Image(systemName: "trash")
                                        .font(.system(size: 14, weight: .bold))
                                        .foregroundStyle(Color(hex: "#FF7B89"))
                                        .frame(width: 36, height: 36)
                                        .background(Circle().fill(Color.black.opacity(0.34)))
                                        .overlay(Circle().stroke(Color.white.opacity(0.18), lineWidth: 0.7))
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel("删除歌单")
                            }
                        }
                    },
                    metaContent: {
                        HStack(spacing: 6) {
                            Text(activePlaylist.visibilityLabel)
                                .font(.system(size: 10.5, weight: .bold))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 7)
                                .padding(.vertical, 2)
                                .background(Capsule().fill(Color.white.opacity(0.2)))
                            Text("\(store.music.collectionTracks.count) 首歌曲")
                                .font(theme.captionFont(12))
                                .foregroundStyle(.white.opacity(0.82))
                        }
                    },
                    pillActions: [
                        HeroFloatingPillAction(
                            id: "play_all",
                            icon: "play.fill",
                            label: "播放全部",
                            highlighted: true,
                            isEnabled: !visibleTracks.isEmpty
                        ) {
                            if let first = visibleTracks.first {
                                store.playMusic(first, queue: visibleTracks)
                            }
                        },
                        HeroFloatingPillAction(
                            id: "shuffle",
                            icon: "shuffle",
                            label: "随机播放",
                            isEnabled: !visibleTracks.isEmpty
                        ) {
                            store.setMusicPlayMode(.SHUFFLE)
                            if let pick = visibleTracks.randomElement() {
                                store.playMusic(pick, queue: visibleTracks)
                            }
                        }
                    ]
                )

                VStack(alignment: .leading, spacing: 12) {
                    if showSearch {
                        NeonSearchField(
                            text: $inlineQuery,
                            placeholder: "在当前歌单内快速筛选曲目...",
                            onSubmit: {},
                            onClear: { inlineQuery = "" }
                        )
                    }

                    if !activePlaylist.canEdit {
                        HStack(spacing: 6) {
                            Image(systemName: "lock.fill")
                                .font(.system(size: 11.5))
                                .foregroundStyle(theme.textMuted)
                            Text("此歌单由其他用户共享，当前账号仅可播放与收藏，无法增删曲目或删除歌单。")
                                .font(theme.captionFont(11.5))
                                .foregroundStyle(theme.textSecondary)
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 7)
                        .background(RoundedRectangle(cornerRadius: 8).fill(theme.surfaceElevated))
                    }

                    if !activePlaylist.overview.isEmpty {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(activePlaylist.overview)
                                .font(theme.bodyFont(13))
                                .foregroundStyle(theme.textSecondary)
                                .lineLimit(overviewExpanded ? nil : 3)
                            Button(overviewExpanded ? "收起简介" : "展开简介") {
                                withAnimation { overviewExpanded.toggle() }
                            }
                            .font(theme.captionFont(11.5, weight: .semibold))
                            .foregroundStyle(theme.accent)
                            .buttonStyle(.plain)
                        }
                        .neonCard(padding: 12)
                    }

                    if store.music.isLoadingCollection && visibleTracks.isEmpty {
                        CollectionTrackSkeletonRows(showCover: true)
                    } else if visibleTracks.isEmpty {
                        NeonEmptyStateView(icon: "music.note", title: inlineQuery.trimmed.isEmpty ? "歌单暂无曲目" : "未筛选到匹配歌曲", message: "在曲目菜单中选择「添加到歌单」即可充实此歌单。")
                    } else {
                        HStack {
                            Text("歌单曲目 (\(visibleTracks.count))")
                                .font(theme.captionFont(12, weight: .medium))
                                .foregroundStyle(theme.textSecondary)
                            Spacer()
                            MediaSortSelectorChip(
                                selected: store.music.collectionTrackSort == .RECENT ? .RATING : store.music.collectionTrackSort,
                                options: [.RATING, .NAME, .DEFAULT_ORDER],
                                defaultOrderLabel: "歌单顺序",
                                defaultOrderShortLabel: "原序"
                            ) { option in
                                store.setCollectionTrackSort(option)
                            }
                        }

                        LazyVStack(spacing: 8) {
                            ForEach(Array(visibleTracks.enumerated()), id: \.element.id) { idx, track in
                                JellyfinTrackRow(
                                    track: track,
                                    isPlaying: store.music.currentTrack?.id == track.id,
                                    indexNumber: idx + 1,
                                    onPlay: { store.playMusic(track, queue: visibleTracks) },
                                    onAddToPlaylist: { addToPlaylistTrack = track },
                                    onRemoveFromPlaylist: activePlaylist.canEdit ? {
                                        store.removeFromMusicPlaylist(playlistId: activePlaylist.id, track: track)
                                    } : nil
                                )
                            }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 10)
                .padding(.bottom, 120)
            }
        }
        .sheet(item: $addToPlaylistTrack) { track in
            AddToPlaylistDialog(track: track)
        }
        .alert("删除歌单", isPresented: $confirmDelete) {
            Button("取消", role: .cancel) {}
            Button("删除", role: .destructive) {
                store.deleteMusicPlaylist(id: activePlaylist.id)
                store.closeMusicDetail()
            }
        } message: {
            Text("确认从 Jellyfin 删除歌单《\(activePlaylist.name)》？")
        }
    }
}
