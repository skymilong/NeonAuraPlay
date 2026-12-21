import SwiftUI
import NeonAuraCore

// MARK: - Shared Unified Collection Detail Scaffold (Artist / Album / Playlist — v1.0.4)

private struct CollectionDetailTopBar: View {
    @Environment(\.neonTheme) private var theme
    let backTitle: String
    @Binding var showInlineSearch: Bool
    @Binding var searchQuery: String
    var onBack: () -> Void
    var trailingDelete: (() -> Void)? = nil

    var body: some View {
        VStack(spacing: 8) {
            HStack(spacing: 8) {
                Button(action: onBack) {
                    Label(backTitle, systemImage: "chevron.left")
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true))

                Spacer()

                Button {
                    withAnimation(.easeInOut(duration: 0.18)) {
                        showInlineSearch.toggle()
                        if !showInlineSearch { searchQuery = "" }
                    }
                } label: {
                    Image(systemName: showInlineSearch ? "xmark" : "magnifyingglass")
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: showInlineSearch ? theme.accent : theme.textSecondary))
                .accessibilityLabel("筛选当前列表")

                if let trailingDelete {
                    Button(action: trailingDelete) {
                        Label("删除歌单", systemImage: "trash")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.error))
                }
            }

            if showInlineSearch {
                NeonSearchField(
                    text: $searchQuery,
                    placeholder: "在当前合集内快速筛选曲目...",
                    onSubmit: {},
                    onClear: { searchQuery = "" }
                )
            }
        }
    }
}

private func filterTracks(_ tracks: [JellyfinTrack], query: String) -> [JellyfinTrack] {
    let q = query.trimmed.lowercased()
    guard !q.isEmpty else { return tracks }
    return tracks.filter {
        $0.title.lowercased().contains(q)
            || $0.artist.lowercased().contains(q)
            || $0.album.lowercased().contains(q)
    }
}

// MARK: - Artist Detail View

struct JellyfinArtistDetailView: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    let artist: JellyfinArtist
    @State private var addToPlaylistTrack: JellyfinTrack? = nil
    @State private var showSearch = false
    @State private var inlineQuery = ""
    @State private var overviewExpanded = false

    private var visibleTracks: [JellyfinTrack] { filterTracks(store.music.tracks, query: inlineQuery) }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                CollectionDetailTopBar(
                    backTitle: "返回歌手",
                    showInlineSearch: $showSearch,
                    searchQuery: $inlineQuery,
                    onBack: { store.closeMusicDetail() }
                )

                // Unified Hero Card (circular 100pt artist avatar)
                VStack(alignment: .leading, spacing: 12) {
                    HStack(spacing: 16) {
                        AsyncArtworkImage(urlString: artist.imageUrl, cornerRadius: 999, placeholderIcon: "person.fill")
                            .frame(width: 100, height: 100)
                            .clipShape(Circle())

                        VStack(alignment: .leading, spacing: 6) {
                            Text(artist.name)
                                .font(theme.headlineFont(22, weight: .bold))
                                .foregroundStyle(theme.textPrimary)
                                .lineLimit(2)
                            HStack(spacing: 8) {
                                if artist.albumCount > 0 {
                                    NeonStatusBadge(text: "\(artist.albumCount) 张专辑", color: theme.secondary)
                                }
                                if artist.songCount > 0 {
                                    NeonStatusBadge(text: "\(artist.songCount) 首歌曲", color: theme.accent)
                                }
                            }
                            if !visibleTracks.isEmpty {
                                HStack(spacing: 8) {
                                    Button {
                                        if let first = visibleTracks.first {
                                            store.playMusic(first, queue: visibleTracks)
                                        }
                                    } label: {
                                        Label("全部播放", systemImage: "play.fill")
                                    }
                                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))

                                    Button {
                                        store.setMusicPlayMode(.SHUFFLE)
                                        if let pick = visibleTracks.randomElement() {
                                            store.playMusic(pick, queue: visibleTracks)
                                        }
                                    } label: {
                                        Label("随机", systemImage: "shuffle")
                                    }
                                    .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                                }
                                .padding(.top, 2)
                            }
                        }
                        Spacer(minLength: 0)
                    }

                    if !artist.overview.isEmpty {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(artist.overview)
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
                    }
                }
                .neonCard()

                // Artist Albums
                if !store.music.selectedArtistAlbums.isEmpty && inlineQuery.trimmed.isEmpty {
                    NeonSectionHeader(title: "专辑作品", subtitle: "\(store.music.selectedArtistAlbums.count) 张", icon: "opticaldisc.fill")
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 12) {
                            ForEach(store.music.selectedArtistAlbums) { album in
                                Button {
                                    store.openAlbum(album)
                                } label: {
                                    VStack(alignment: .leading, spacing: 6) {
                                        AsyncArtworkImage(urlString: album.imageUrl, cornerRadius: 12, placeholderIcon: "opticaldisc")
                                            .frame(width: 136, height: 136)
                                        Text(album.name)
                                            .font(theme.bodyFont(13, weight: .semibold))
                                            .foregroundStyle(theme.textPrimary)
                                            .lineLimit(1)
                                        if let year = album.year {
                                            Text("\(year)")
                                                .font(theme.captionFont(11.5))
                                                .foregroundStyle(theme.textSecondary)
                                        }
                                    }
                                    .frame(width: 136)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }

                // Tracks + Pagination
                NeonSectionHeader(title: "热门曲目", subtitle: "\(visibleTracks.count) 首", icon: "music.note")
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

                if store.music.hasMoreTracks && inlineQuery.trimmed.isEmpty {
                    Button {
                        store.loadMoreDetailTracks()
                    } label: {
                        HStack(spacing: 8) {
                            if store.music.isLoadingMoreTracks { ProgressView() }
                            Text(store.music.isLoadingMoreTracks ? "正在加载更多..." : "加载更多曲目（\(store.music.tracks.count) / \(store.music.tracksTotalCount)）")
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(NeonSecondaryButtonStyle())
                    .disabled(store.music.isLoadingMoreTracks)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 10)
            .padding(.bottom, 120)
        }
        .sheet(item: $addToPlaylistTrack) { track in
            AddToPlaylistDialog(track: track)
        }
    }
}

// MARK: - Album Detail View

struct JellyfinAlbumDetailView: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    let album: JellyfinAlbum
    @State private var addToPlaylistTrack: JellyfinTrack? = nil
    @State private var showSearch = false
    @State private var inlineQuery = ""
    @State private var overviewExpanded = false

    private var visibleTracks: [JellyfinTrack] { filterTracks(store.music.tracks, query: inlineQuery) }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                CollectionDetailTopBar(
                    backTitle: "返回专辑",
                    showInlineSearch: $showSearch,
                    searchQuery: $inlineQuery,
                    onBack: { store.closeMusicDetail() }
                )

                // Unified Hero Card (rounded 112pt album artwork)
                VStack(alignment: .leading, spacing: 12) {
                    HStack(alignment: .top, spacing: 16) {
                        AsyncArtworkImage(urlString: album.imageUrl, cornerRadius: theme.cardCorner, placeholderIcon: "opticaldisc")
                            .frame(width: 112, height: 112)

                        VStack(alignment: .leading, spacing: 6) {
                            Text(album.name)
                                .font(theme.headlineFont(20, weight: .bold))
                                .foregroundStyle(theme.textPrimary)
                                .lineLimit(2)
                            Text(album.artist)
                                .font(theme.bodyFont(14, weight: .medium))
                                .foregroundStyle(theme.secondary)
                            HStack(spacing: 6) {
                                if let year = album.year {
                                    Text("\(year)")
                                }
                                let total = store.music.tracksTotalCount > 0 ? store.music.tracksTotalCount : store.music.tracks.count
                                Text("· \(total) 首曲目")
                            }
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.textSecondary)

                            HStack(spacing: 8) {
                                Button {
                                    if let first = visibleTracks.first {
                                        store.playMusic(first, queue: visibleTracks)
                                    }
                                } label: {
                                    Label("全部播放", systemImage: "play.fill")
                                }
                                .buttonStyle(NeonPrimaryButtonStyle(compact: true))

                                Button {
                                    store.setMusicPlayMode(.SHUFFLE)
                                    if let pick = visibleTracks.randomElement() {
                                        store.playMusic(pick, queue: visibleTracks)
                                    }
                                } label: {
                                    Label("随机", systemImage: "shuffle")
                                }
                                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                            }
                            .padding(.top, 4)
                        }
                        Spacer(minLength: 0)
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
                    }
                }
                .neonCard()

                LazyVStack(spacing: 8) {
                    ForEach(Array(visibleTracks.enumerated()), id: \.element.id) { idx, track in
                        JellyfinTrackRow(
                            track: track,
                            isPlaying: store.music.currentTrack?.id == track.id,
                            indexNumber: track.indexNumber ?? (idx + 1),
                            onPlay: { store.playMusic(track, queue: visibleTracks) },
                            onAddToPlaylist: { addToPlaylistTrack = track }
                        )
                    }
                }

                if store.music.hasMoreTracks && inlineQuery.trimmed.isEmpty {
                    Button {
                        store.loadMoreDetailTracks()
                    } label: {
                        HStack(spacing: 8) {
                            if store.music.isLoadingMoreTracks { ProgressView() }
                            Text(store.music.isLoadingMoreTracks ? "正在加载更多..." : "加载更多曲目（\(store.music.tracks.count) / \(store.music.tracksTotalCount)）")
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(NeonSecondaryButtonStyle())
                    .disabled(store.music.isLoadingMoreTracks)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 10)
            .padding(.bottom, 120)
        }
        .sheet(item: $addToPlaylistTrack) { track in
            AddToPlaylistDialog(track: track)
        }
    }
}

// MARK: - Playlist Detail View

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

    private var visibleTracks: [JellyfinTrack] { filterTracks(store.music.tracks, query: inlineQuery) }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                CollectionDetailTopBar(
                    backTitle: "返回歌单",
                    showInlineSearch: $showSearch,
                    searchQuery: $inlineQuery,
                    onBack: { store.closeMusicDetail() },
                    trailingDelete: activePlaylist.canDelete ? { confirmDelete = true } : nil
                )

                // Unified Hero Card (rounded 112pt playlist artwork)
                VStack(alignment: .leading, spacing: 12) {
                    HStack(spacing: 16) {
                        AsyncArtworkImage(urlString: activePlaylist.imageUrl, cornerRadius: theme.cardCorner, placeholderIcon: "music.note.list")
                            .frame(width: 112, height: 112)

                        VStack(alignment: .leading, spacing: 6) {
                            Text(activePlaylist.name)
                                .font(theme.headlineFont(20, weight: .bold))
                                .foregroundStyle(theme.textPrimary)
                                .lineLimit(2)
                            HStack(spacing: 6) {
                                NeonStatusBadge(
                                    text: activePlaylist.visibilityLabel,
                                    color: !activePlaylist.canEdit ? theme.textMuted : (activePlaylist.isSharedSection ? theme.secondary : theme.accent),
                                    icon: !activePlaylist.canEdit ? "lock.fill" : (activePlaylist.isSharedSection ? "person.2.fill" : "lock.fill")
                                )
                                Text("\(store.music.tracks.count) 首歌曲")
                                    .font(theme.captionFont(12.5))
                                    .foregroundStyle(theme.textSecondary)
                            }
                            HStack(spacing: 8) {
                                Button {
                                    if let first = visibleTracks.first {
                                        store.playMusic(first, queue: visibleTracks)
                                    }
                                } label: {
                                    Label("全部播放", systemImage: "play.fill")
                                }
                                .buttonStyle(NeonPrimaryButtonStyle(compact: true))

                                Button {
                                    store.setMusicPlayMode(.SHUFFLE)
                                    if let pick = visibleTracks.randomElement() {
                                        store.playMusic(pick, queue: visibleTracks)
                                    }
                                } label: {
                                    Label("随机", systemImage: "shuffle")
                                }
                                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                            }
                        }
                        Spacer(minLength: 0)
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
                    }
                }
                .neonCard()

                if visibleTracks.isEmpty {
                    NeonEmptyStateView(icon: "music.note", title: inlineQuery.trimmed.isEmpty ? "歌单暂无曲目" : "未筛选到匹配歌曲", message: "在曲目菜单中选择「添加到歌单」即可充实此歌单。")
                } else {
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
