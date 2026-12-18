import SwiftUI
import NeonAuraCore

struct JellyfinMusicScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @State private var searchQuery = ""
    @State private var showingCreatePlaylist = false
    @State private var addToPlaylistTrack: JellyfinTrack? = nil
    @State private var deleteTargetPlaylist: JellyfinPlaylist? = nil

    private var isRegular: Bool { horizontalSizeClass == .regular }

    var body: some View {
        Group {
            if let artist = store.music.selectedArtist {
                JellyfinArtistDetailView(artist: artist)
            } else if let album = store.music.selectedAlbum {
                JellyfinAlbumDetailView(album: album)
            } else if let playlist = store.music.selectedPlaylist {
                JellyfinPlaylistDetailView(playlist: playlist)
            } else {
                mainLibraryView
            }
        }
        .background(theme.background.ignoresSafeArea())
        .sheet(isPresented: $showingCreatePlaylist) {
            CreatePlaylistDialog()
        }
        .sheet(item: $addToPlaylistTrack) { track in
            AddToPlaylistDialog(track: track)
        }
        .alert("删除歌单", isPresented: Binding(
            get: { deleteTargetPlaylist != nil },
            set: { if !$0 { deleteTargetPlaylist = nil } }
        )) {
            Button("取消", role: .cancel) { deleteTargetPlaylist = nil }
            Button("删除", role: .destructive) {
                if let pl = deleteTargetPlaylist {
                    store.deleteMusicPlaylist(id: pl.id)
                    store.toastMessage = "已删除歌单《\(pl.name)》"
                }
                deleteTargetPlaylist = nil
            }
        } message: {
            Text("将从 Jellyfin 服务器删除此歌单，不会删除原始音频文件。")
        }
        .onAppear {
            searchQuery = store.music.searchQuery
            if store.settings.jellyfinConfig.isConfigured && store.music.tracks.isEmpty {
                store.loadMusicHub()
            }
        }
    }

    private var mainLibraryView: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                // Header + Layout switch
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Jellyfin 音乐库")
                            .font(theme.headlineFont(20, weight: .bold))
                            .foregroundStyle(theme.textPrimary)
                        Text(store.music.selectedLibrary?.name ?? "全部音频媒体库")
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.textSecondary)
                    }
                    Spacer()
                    Button {
                        let next: MusicLibraryDisplayLayout = store.music.libraryDisplayLayout == .GRID ? .LIST : .GRID
                        store.setMusicLayout(next)
                    } label: {
                        Image(systemName: store.music.libraryDisplayLayout == .GRID ? "list.bullet" : "square.grid.2x2")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                    .accessibilityLabel("切换布局")

                    if store.music.librarySection == .PLAYLISTS {
                        Button {
                            showingCreatePlaylist = true
                        } label: {
                            Label("新建歌单", systemImage: "plus")
                        }
                        .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                    }
                }

                if !store.settings.jellyfinConfig.isConfigured {
                    NeonEmptyStateView(
                        icon: "music.note.list",
                        title: "尚未配置 Jellyfin",
                        message: "请先在「设置 → Jellyfin 媒体库」完成服务器连接与测试。",
                        actionTitle: "前往设置"
                    ) {
                        store.selectedTab = .SETTINGS
                    }
                } else {
                    // Library picker chips (Music / Audiobook badges)
                    if !store.music.libraries.isEmpty {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                NeonPillChip(
                                    title: "全部库",
                                    isSelected: store.music.selectedLibraryId == nil
                                ) {
                                    store.selectMusicLibrary(id: nil)
                                }
                                ForEach(store.music.libraries) { lib in
                                    NeonPillChip(
                                        title: lib.name,
                                        icon: lib.isAudiobook ? "book.closed.fill" : "music.note",
                                        badge: lib.typeBadge,
                                        isSelected: store.music.selectedLibraryId == lib.id
                                    ) {
                                        store.selectMusicLibrary(id: lib.id)
                                    }
                                }
                            }
                        }
                    }

                    // Section tabs
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(MusicLibrarySection.allCases) { section in
                                NeonPillChip(
                                    title: section.displayLabel,
                                    isSelected: store.music.librarySection == section
                                ) {
                                    store.setMusicLibrarySection(section)
                                }
                            }
                        }
                    }

                    // Search bar
                    HStack(spacing: 8) {
                        NeonSearchField(
                            text: $searchQuery,
                            placeholder: "搜索曲目、艺人、专辑...",
                            onSubmit: { store.searchMusic(searchQuery) },
                            onClear: { store.searchMusic("") }
                        )
                        Button("搜索") {
                            store.searchMusic(searchQuery)
                        }
                        .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                    }

                    if store.music.isLoading {
                        ProgressView("加载中...")
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 32)
                    } else {
                        sectionContent
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 10)
            .padding(.bottom, 120)
        }
    }

    @ViewBuilder
    private var sectionContent: some View {
        switch store.music.librarySection {
        case .ALL_TRACKS:
            tracksListView(store.music.tracks, emptyTitle: "暂无曲目")
        case .FAVORITES:
            tracksListView(store.music.favoriteTracks, emptyTitle: "还没有收藏歌曲")
        case .ALBUMS:
            albumsView
        case .ARTISTS:
            artistsView
        case .PLAYLISTS:
            playlistsView
        }
    }

    @ViewBuilder
    private func tracksListView(_ tracks: [JellyfinTrack], emptyTitle: String) -> some View {
        if tracks.isEmpty {
            NeonEmptyStateView(icon: "music.note", title: emptyTitle, message: "尝试切换媒体库或清空搜索关键词。")
        } else {
            LazyVStack(spacing: 8) {
                ForEach(tracks) { track in
                    JellyfinTrackRow(
                        track: track,
                        isPlaying: store.music.currentTrack?.id == track.id,
                        onPlay: { store.playMusic(track, queue: tracks) },
                        onAddToPlaylist: { addToPlaylistTrack = track }
                    )
                }
            }
        }
    }

    @ViewBuilder
    private var albumsView: some View {
        let list = store.music.albums.isEmpty ? store.music.latestAlbums : store.music.albums
        if list.isEmpty {
            NeonEmptyStateView(icon: "opticaldisc", title: "暂无专辑", message: "正在加载或当前库无专辑条目。")
        } else if store.music.libraryDisplayLayout == .GRID {
            let minWidth: CGFloat = isRegular ? 168 : 144
            LazyVGrid(columns: [GridItem(.adaptive(minimum: minWidth), spacing: 12)], spacing: 14) {
                ForEach(list) { album in
                    Button {
                        store.openAlbum(album)
                    } label: {
                        VStack(alignment: .leading, spacing: 6) {
                            AsyncArtworkImage(urlString: album.imageUrl, cornerRadius: theme.cardCorner - 2, placeholderIcon: "opticaldisc")
                                .aspectRatio(1, contentMode: .fit)
                            Text(album.name)
                                .font(theme.bodyFont(13.5, weight: .semibold))
                                .foregroundStyle(theme.textPrimary)
                                .lineLimit(1)
                            Text("\(album.artist)\(album.year.map { " · \($0)" } ?? "")")
                                .font(theme.captionFont(11.5))
                                .foregroundStyle(theme.textSecondary)
                                .lineLimit(1)
                        }
                    }
                    .buttonStyle(.plain)
                }
            }
        } else {
            LazyVStack(spacing: 8) {
                ForEach(list) { album in
                    Button {
                        store.openAlbum(album)
                    } label: {
                        HStack(spacing: 12) {
                            AsyncArtworkImage(urlString: album.imageUrl, cornerRadius: 10, placeholderIcon: "opticaldisc")
                                .frame(width: 52, height: 52)
                            VStack(alignment: .leading, spacing: 3) {
                                Text(album.name)
                                    .font(theme.bodyFont(14, weight: .semibold))
                                    .foregroundStyle(theme.textPrimary)
                                    .lineLimit(1)
                                Text("\(album.artist)\(album.year.map { " · \($0)" } ?? "")")
                                    .font(theme.captionFont(12))
                                    .foregroundStyle(theme.textSecondary)
                            }
                            Spacer()
                            Image(systemName: "chevron.right").foregroundStyle(theme.textMuted)
                        }
                        .neonCard(padding: 10)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    @ViewBuilder
    private var artistsView: some View {
        if store.music.artists.isEmpty {
            NeonEmptyStateView(icon: "person.2.fill", title: "暂无艺人", message: "切换媒体库或刷新加载艺人目录。")
        } else {
            let minWidth: CGFloat = isRegular ? 156 : 132
            LazyVGrid(columns: [GridItem(.adaptive(minimum: minWidth), spacing: 12)], spacing: 14) {
                ForEach(store.music.artists) { artist in
                    Button {
                        store.openArtist(artist)
                    } label: {
                        VStack(spacing: 8) {
                            AsyncArtworkImage(urlString: artist.imageUrl, cornerRadius: 999, placeholderIcon: "person.fill")
                                .aspectRatio(1, contentMode: .fit)
                                .clipShape(Circle())
                            Text(artist.name)
                                .font(theme.bodyFont(13.5, weight: .semibold))
                                .foregroundStyle(theme.textPrimary)
                                .lineLimit(1)
                        }
                        .neonCard(padding: 10)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    @ViewBuilder
    private var playlistsView: some View {
        if store.music.playlists.isEmpty {
            NeonEmptyStateView(
                icon: "music.note.list",
                title: "还没有歌单",
                message: "点击右上角「新建歌单」，整理属于自己的音乐合集。",
                actionTitle: "新建歌单"
            ) {
                showingCreatePlaylist = true
            }
        } else {
            LazyVStack(spacing: 8) {
                ForEach(store.music.playlists) { playlist in
                    HStack(spacing: 12) {
                        AsyncArtworkImage(urlString: playlist.imageUrl, cornerRadius: 10, placeholderIcon: "music.note.list")
                            .frame(width: 52, height: 52)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(playlist.name)
                                .font(theme.bodyFont(14.5, weight: .semibold))
                                .foregroundStyle(theme.textPrimary)
                                .lineLimit(1)
                            Text("\(playlist.songCount) 首歌曲\(playlist.overview.isEmpty ? "" : " · \(playlist.overview)")")
                                .font(theme.captionFont(12))
                                .foregroundStyle(theme.textSecondary)
                                .lineLimit(1)
                        }
                        Spacer()
                        Button {
                            deleteTargetPlaylist = playlist
                        } label: {
                            Image(systemName: "trash")
                                .font(.system(size: 13))
                                .foregroundStyle(theme.textMuted)
                                .frame(width: 32, height: 32)
                        }
                        .buttonStyle(.plain)
                        Image(systemName: "chevron.right").foregroundStyle(theme.textMuted)
                    }
                    .neonCard(padding: 10)
                    .contentShape(Rectangle())
                    .onTapGesture {
                        store.openPlaylist(playlist)
                    }
                }
            }
        }
    }
}

// MARK: - Shared Jellyfin Track Row

struct JellyfinTrackRow: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    let track: JellyfinTrack
    let isPlaying: Bool
    var indexNumber: Int? = nil
    var onPlay: () -> Void
    var onAddToPlaylist: () -> Void
    var onRemoveFromPlaylist: (() -> Void)? = nil

    var body: some View {
        HStack(spacing: 10) {
            if let indexNumber {
                Text("\(indexNumber)")
                    .font(theme.labelFont(12.5, weight: .semibold))
                    .foregroundStyle(isPlaying ? theme.accent : theme.textMuted)
                    .frame(width: 24)
            } else {
                AsyncArtworkImage(
                    urlString: track.imageUrl,
                    authHeader: track.authHeader,
                    cornerRadius: 8,
                    placeholderIcon: track.isAudiobook ? "book.closed.fill" : "music.note"
                )
                .frame(width: 46, height: 46)
            }

            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Text(track.title)
                        .font(theme.bodyFont(14, weight: .semibold))
                        .foregroundStyle(isPlaying ? theme.accent : theme.textPrimary)
                        .lineLimit(1)

                    if let fmt = MediaFileParser.formatShortContainer(track.container, preferAudio: true) {
                        Text(fmt)
                            .font(theme.captionFont(9.5, weight: .bold))
                            .foregroundStyle(theme.secondary)
                            .padding(.horizontal, 5)
                            .padding(.vertical, 1)
                            .background(RoundedRectangle(cornerRadius: 4).fill(theme.secondarySoft))
                    }
                }

                HStack(spacing: 5) {
                    Text(track.artist)
                    if !track.album.isEmpty {
                        Text("· \(track.album)")
                    }
                    if track.durationMs > 0 {
                        Text("· \(MediaFileParser.formatDurationMs(track.durationMs))")
                    }
                }
                .font(theme.captionFont(11.5))
                .foregroundStyle(theme.textSecondary)
                .lineLimit(1)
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
                Button(action: onPlay) {
                    Label("立即播放", systemImage: "play.fill")
                }
                Button {
                    store.playMusicNext(track)
                } label: {
                    Label("下一首播放", systemImage: "text.insert")
                }
                Button {
                    store.enqueueMusic(track)
                    store.toastMessage = "已加入播放队列"
                } label: {
                    Label("加入播放队列", systemImage: "text.append")
                }
                Button {
                    store.instantMix(track)
                    store.toastMessage = "已开启相似歌曲漫游"
                } label: {
                    Label("漫游电台", systemImage: "dot.radiowaves.left.and.right")
                }
                Button(action: onAddToPlaylist) {
                    Label("添加到歌单...", systemImage: "music.note.list")
                }
                if let onRemoveFromPlaylist {
                    Divider()
                    Button(role: .destructive, action: onRemoveFromPlaylist) {
                        Label("从本歌单移除", systemImage: "minus.circle")
                    }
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
        .onTapGesture(perform: onPlay)
    }
}
