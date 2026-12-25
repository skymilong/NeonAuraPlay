import SwiftUI
import NeonAuraCore

struct JellyfinMusicScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @State private var showingCreatePlaylist = false
    @State private var addToPlaylistTrack: JellyfinTrack? = nil
    @State private var deleteTargetPlaylist: JellyfinPlaylist? = nil

    private var isRegular: Bool { horizontalSizeClass == .regular }
    private var isAudiobookLibrary: Bool { store.music.selectedLibrary?.isAudiobook == true }

    var body: some View {
        Group {
            if let artist = store.music.selectedArtist {
                JellyfinArtistDetailView(artist: artist)
                    .id("artist:\(artist.id)")
            } else if let album = store.music.selectedAlbum {
                JellyfinAlbumDetailView(album: album)
                    .id("album:\(album.id)")
            } else if let playlist = store.music.selectedPlaylist {
                JellyfinPlaylistDetailView(playlist: playlist)
                    .id("playlist:\(playlist.id)")
            } else {
                mainLibraryView
            }
        }
        .background(Color.clear)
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
            if store.settings.jellyfinConfig.isConfigured && store.music.albums.isEmpty && store.music.latestAlbums.isEmpty {
                store.loadMusicHub()
            }
        }
    }

    private var mainLibraryView: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                // Header + Search Entry + Layout Switch
                HStack(spacing: 8) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(isAudiobookLibrary ? "有声书库" : "Jellyfin 音乐库")
                            .font(theme.headlineFont(20, weight: .bold))
                            .foregroundStyle(theme.textPrimary)
                        Text(store.music.selectedLibrary?.name ?? "全部音频媒体库")
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.textSecondary)
                    }
                    Spacer()

                    Button {
                        store.openMediaSearch()
                    } label: {
                        Image(systemName: "magnifyingglass")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                    .accessibilityLabel("搜索音乐与有声书")

                    Button {
                        let next: MusicLibraryDisplayLayout = store.music.libraryDisplayLayout == .GRID ? .LIST : .GRID
                        store.setMusicLayout(next)
                    } label: {
                        Image(systemName: store.music.libraryDisplayLayout == .GRID ? "list.bullet" : "square.grid.2x2")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                    .accessibilityLabel("切换布局")

                    if !isAudiobookLibrary && store.music.librarySection == .PLAYLISTS {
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

                    // 4-tab simplified navigation (ALBUMS / ARTISTS / PLAYLISTS / FAVORITES), hidden in Audiobook-only mode
                    if !isAudiobookLibrary {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(MusicLibrarySection.allCases) { section in
                                    NeonPillChip(
                                        title: section.displayLabel,
                                        badge: section == .FAVORITES && !store.music.favoriteTracks.isEmpty ? "\(store.music.favoriteTracks.count)" : nil,
                                        isSelected: store.music.librarySection == section
                                    ) {
                                        store.setMusicLibrarySection(section)
                                    }
                                }
                            }
                        }
                    }

                    if store.music.isLoading {
                        ProgressView("加载中...")
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 32)
                    } else if isAudiobookLibrary {
                        albumsView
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
        case .ALBUMS:
            albumsView
        case .ARTISTS:
            artistsView
        case .PLAYLISTS:
            playlistsView
        case .FAVORITES:
            favoritesView
        }
    }

    @ViewBuilder
    private var favoritesView: some View {
        let tracks = store.music.favoriteTracks
        if tracks.isEmpty {
            NeonEmptyStateView(icon: "heart", title: "还没有喜欢的歌曲", message: "点亮任意单曲红心即可本地即时收藏，并自动同步至 Jellyfin。")
        } else {
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 8) {
                    Button {
                        if let first = tracks.first { store.playMusic(first, queue: tracks) }
                    } label: {
                        Label("播放全部 (\(tracks.count))", systemImage: "play.fill")
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))

                    Button {
                        store.setMusicPlayMode(.SHUFFLE)
                        if let pick = tracks.randomElement() { store.playMusic(pick, queue: tracks) }
                    } label: {
                        Label("随机播放", systemImage: "shuffle")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                    Spacer()
                    MediaSortSelectorChip(
                        selected: store.music.favoriteTrackSort,
                        options: [.RATING, .NAME, .RECENT]
                    ) { option in
                        store.setFavoriteTrackSort(option)
                    }
                }

                LazyVStack(spacing: 8) {
                    ForEach(Array(tracks.enumerated()), id: \.element.id) { idx, track in
                        JellyfinTrackRow(
                            track: track,
                            isPlaying: store.music.currentTrack?.id == track.id,
                            indexNumber: idx + 1,
                            onPlay: { store.playMusic(track, queue: tracks) },
                            onAddToPlaylist: { addToPlaylistTrack = track }
                        )
                    }
                }
            }
        }
    }

    @ViewBuilder
    private var albumsView: some View {
        let list = store.music.albums.isEmpty ? store.music.latestAlbums : store.music.albums
        if list.isEmpty {
            NeonEmptyStateView(
                icon: isAudiobookLibrary ? "book.closed" : "opticaldisc",
                title: isAudiobookLibrary ? "暂无有声书" : "暂无专辑",
                message: "正在加载或当前库无专辑条目。"
            )
        } else {
            VStack(alignment: .leading, spacing: 12) {
                if !isAudiobookLibrary {
                    HStack {
                        let total = max(list.count, store.music.albumsTotalCount)
                        Text("共 \(total) 张专辑")
                            .font(theme.captionFont(12, weight: .medium))
                            .foregroundStyle(theme.textSecondary)
                        Spacer()
                        MediaSortSelectorChip(
                            selected: store.music.libraryAlbumSort,
                            options: [.RATING, .NAME, .RECENT]
                        ) { option in
                            store.setLibraryAlbumSort(option)
                        }
                    }
                }
                if store.music.libraryDisplayLayout == .GRID {
                    let minWidth: CGFloat = isRegular ? 168 : 144
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: minWidth), spacing: 12)], spacing: 14) {
                        ForEach(list) { album in
                            Button {
                                if isAudiobookLibrary {
                                    store.openAudiobookDetail(album)
                                } else {
                                    store.openAlbum(album)
                                }
                            } label: {
                                VStack(alignment: .leading, spacing: 6) {
                                    AsyncArtworkImage(
                                        urlString: album.imageUrl,
                                        cornerRadius: theme.cardCorner - 2,
                                        placeholderIcon: isAudiobookLibrary ? "book.closed.fill" : "opticaldisc"
                                    )
                                    .aspectRatio(1, contentMode: .fit)
                                    Text(album.name)
                                        .font(theme.bodyFont(13.5, weight: .semibold))
                                        .foregroundStyle(theme.textPrimary)
                                        .lineLimit(1)
                                    HStack(spacing: 5) {
                                        Text("\(album.artist)\(album.year.map { " · \($0)" } ?? "")")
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
                        ForEach(list) { album in
                            Button {
                                if isAudiobookLibrary {
                                    store.openAudiobookDetail(album)
                                } else {
                                    store.openAlbum(album)
                                }
                            } label: {
                                HStack(spacing: 12) {
                                    AsyncArtworkImage(
                                        urlString: album.imageUrl,
                                        cornerRadius: 10,
                                        placeholderIcon: isAudiobookLibrary ? "book.closed.fill" : "opticaldisc"
                                    )
                                    .frame(width: 52, height: 52)
                                    VStack(alignment: .leading, spacing: 3) {
                                        HStack(spacing: 6) {
                                            Text(album.name)
                                                .font(theme.bodyFont(14, weight: .semibold))
                                                .foregroundStyle(theme.textPrimary)
                                                .lineLimit(1)
                                            MediaRatingBadge(rating: album.communityRating, compact: true)
                                        }
                                        Text("\(album.artist)\(album.year.map { " · \($0)" } ?? "")\(album.songCount > 0 ? " · \(album.songCount) \(isAudiobookLibrary ? "集" : "首")" : "")")
                                            .font(theme.captionFont(12))
                                            .foregroundStyle(theme.textSecondary)
                                            .lineLimit(1)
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

                if store.music.hasMoreAlbums {
                    Button {
                        store.loadMoreAlbums()
                    } label: {
                        HStack(spacing: 8) {
                            if store.music.isLoadingMoreAlbums { ProgressView() }
                            Text(store.music.isLoadingMoreAlbums ? "正在加载更多..." : "加载更多（已显示 \(list.count) / \(store.music.albumsTotalCount)）")
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(NeonSecondaryButtonStyle())
                    .disabled(store.music.isLoadingMoreAlbums)
                }
            }
        }
    }

    @ViewBuilder
    private var artistsView: some View {
        if store.music.artists.isEmpty {
            NeonEmptyStateView(icon: "person.2.fill", title: "暂无歌手", message: "切换媒体库或刷新加载歌手目录。")
        } else {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    let total = max(store.music.artists.count, store.music.artistsTotalCount)
                    Text("共 \(total) 位歌手")
                        .font(theme.captionFont(12, weight: .medium))
                        .foregroundStyle(theme.textSecondary)
                    Spacer()
                    MediaSortSelectorChip(
                        selected: store.music.libraryArtistSort,
                        options: [.RATING, .NAME, .RECENT]
                    ) { option in
                        store.setLibraryArtistSort(option)
                    }
                }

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
                                HStack(spacing: 5) {
                                    if let counts = formatArtistCountsSubtitle(albumCount: artist.albumCount, songCount: artist.songCount) {
                                        Text(counts)
                                            .font(theme.captionFont(11))
                                            .foregroundStyle(theme.textMuted)
                                            .lineLimit(1)
                                    }
                                    MediaRatingBadge(rating: artist.communityRating, compact: true)
                                }
                            }
                            .neonCard(padding: 10)
                        }
                        .buttonStyle(.plain)
                    }
                }

                if store.music.hasMoreArtists {
                    Button {
                        store.loadMoreArtists()
                    } label: {
                        HStack(spacing: 8) {
                            if store.music.isLoadingMoreArtists { ProgressView() }
                            Text(store.music.isLoadingMoreArtists ? "正在加载更多..." : "加载更多歌手（\(store.music.artists.count) / \(store.music.artistsTotalCount)）")
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(NeonSecondaryButtonStyle())
                    .disabled(store.music.isLoadingMoreArtists)
                }
            }
        }
    }

    @ViewBuilder
    private var playlistsView: some View {
        let myPlaylists = store.music.playlists.filter { !$0.isSharedSection }
        let sharedPlaylists = store.music.playlists.filter { $0.isSharedSection }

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
            LazyVStack(alignment: .leading, spacing: 10) {
                if !myPlaylists.isEmpty {
                    playlistGroupHeader(title: "我的歌单", count: myPlaylists.count, icon: "lock.fill")
                    ForEach(myPlaylists) { playlist in
                        playlistRowCard(playlist)
                    }
                }

                if !sharedPlaylists.isEmpty {
                    playlistGroupHeader(title: "共享歌单", count: sharedPlaylists.count, icon: "person.2.fill")
                        .padding(.top, myPlaylists.isEmpty ? 0 : 6)
                    ForEach(sharedPlaylists) { playlist in
                        playlistRowCard(playlist)
                    }
                }
            }
        }
    }

    private func playlistGroupHeader(title: String, count: Int, icon: String) -> some View {
        HStack(spacing: 6) {
            Image(systemName: icon)
                .font(.system(size: 12, weight: .semibold))
                .foregroundStyle(theme.accent)
            Text(title)
                .font(theme.labelFont(13, weight: .bold))
                .foregroundStyle(theme.textSecondary)
            Text("\(count)")
                .font(theme.captionFont(11.5, weight: .semibold))
                .foregroundStyle(theme.textMuted)
            Spacer()
        }
        .padding(.horizontal, 2)
    }

    private func playlistRowCard(_ playlist: JellyfinPlaylist) -> some View {
        HStack(spacing: 12) {
            AsyncArtworkImage(urlString: playlist.imageUrl, cornerRadius: 10, placeholderIcon: "music.note.list")
                .frame(width: 52, height: 52)
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(playlist.name)
                        .font(theme.bodyFont(14.5, weight: .semibold))
                        .foregroundStyle(theme.textPrimary)
                        .lineLimit(1)
                    NeonStatusBadge(
                        text: playlist.visibilityLabel,
                        color: !playlist.canEdit ? theme.textMuted : (playlist.isSharedSection ? theme.secondary : theme.accent)
                    )
                }
                Text("\(playlist.songCount) 首歌曲\(playlist.overview.isEmpty ? "" : " · \(playlist.overview)")")
                    .font(theme.captionFont(12))
                    .foregroundStyle(theme.textSecondary)
                    .lineLimit(1)
            }
            Spacer()
            if playlist.canDelete {
                Button {
                    deleteTargetPlaylist = playlist
                } label: {
                    Image(systemName: "trash")
                        .font(.system(size: 13))
                        .foregroundStyle(theme.textMuted)
                        .frame(width: 32, height: 32)
                }
                .buttonStyle(.plain)
            } else if !playlist.canEdit {
                Image(systemName: "lock.fill")
                    .font(.system(size: 12))
                    .foregroundStyle(theme.textMuted)
                    .frame(width: 28, height: 28)
            }
            Image(systemName: "chevron.right").foregroundStyle(theme.textMuted)
        }
        .neonCard(padding: 10)
        .contentShape(Rectangle())
        .onTapGesture {
            store.openPlaylist(playlist)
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
                    .frame(width: 26, alignment: .trailing)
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

                    MediaRatingBadge(rating: track.communityRating, compact: true)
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
