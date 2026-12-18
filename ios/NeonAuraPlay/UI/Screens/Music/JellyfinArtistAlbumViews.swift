import SwiftUI
import NeonAuraCore

// MARK: - Artist Detail View

struct JellyfinArtistDetailView: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    let artist: JellyfinArtist
    @State private var addToPlaylistTrack: JellyfinTrack? = nil

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Button {
                    store.closeMusicDetail()
                } label: {
                    Label("返回音乐库", systemImage: "chevron.left")
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true))

                HStack(spacing: 16) {
                    AsyncArtworkImage(urlString: artist.imageUrl, cornerRadius: 999, placeholderIcon: "person.fill")
                        .frame(width: 88, height: 88)
                        .clipShape(Circle())

                    VStack(alignment: .leading, spacing: 6) {
                        Text(artist.name)
                            .font(theme.headlineFont(22, weight: .bold))
                            .foregroundStyle(theme.textPrimary)
                        HStack(spacing: 8) {
                            if artist.albumCount > 0 {
                                NeonStatusBadge(text: "\(artist.albumCount) 张专辑", color: theme.secondary)
                            }
                            if artist.songCount > 0 {
                                NeonStatusBadge(text: "\(artist.songCount) 首歌曲", color: theme.accent)
                            }
                        }
                        if !store.music.tracks.isEmpty {
                            HStack(spacing: 8) {
                                Button {
                                    if let first = store.music.tracks.first {
                                        store.playMusic(first, queue: store.music.tracks)
                                    }
                                } label: {
                                    Label("全部播放", systemImage: "play.fill")
                                }
                                .buttonStyle(NeonPrimaryButtonStyle(compact: true))

                                Button {
                                    store.setMusicPlayMode(.SHUFFLE)
                                    if let pick = store.music.tracks.randomElement() {
                                        store.playMusic(pick, queue: store.music.tracks)
                                    }
                                } label: {
                                    Label("随机", systemImage: "shuffle")
                                }
                                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                            }
                            .padding(.top, 2)
                        }
                    }
                    Spacer()
                }
                .neonCard()

                if !artist.overview.isEmpty {
                    Text(artist.overview)
                        .font(theme.bodyFont(13))
                        .foregroundStyle(theme.textSecondary)
                        .lineLimit(5)
                        .neonCard(padding: 12)
                }

                // Artist Albums
                if !store.music.selectedArtistAlbums.isEmpty {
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

                // Top Tracks
                NeonSectionHeader(title: "热门曲目", subtitle: "\(store.music.tracks.count) 首", icon: "music.note")
                LazyVStack(spacing: 8) {
                    ForEach(Array(store.music.tracks.enumerated()), id: \.element.id) { idx, track in
                        JellyfinTrackRow(
                            track: track,
                            isPlaying: store.music.currentTrack?.id == track.id,
                            indexNumber: idx + 1,
                            onPlay: { store.playMusic(track, queue: store.music.tracks) },
                            onAddToPlaylist: { addToPlaylistTrack = track }
                        )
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
    }
}

// MARK: - Album Detail View

struct JellyfinAlbumDetailView: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    let album: JellyfinAlbum
    @State private var addToPlaylistTrack: JellyfinTrack? = nil

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Button {
                    store.closeMusicDetail()
                } label: {
                    Label("返回音乐库", systemImage: "chevron.left")
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true))

                HStack(alignment: .top, spacing: 16) {
                    AsyncArtworkImage(urlString: album.imageUrl, cornerRadius: 16, placeholderIcon: "opticaldisc")
                        .frame(width: 118, height: 118)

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
                            Text("· \(store.music.tracks.count) 首曲目")
                        }
                        .font(theme.captionFont(12))
                        .foregroundStyle(theme.textSecondary)

                        HStack(spacing: 8) {
                            Button {
                                if let first = store.music.tracks.first {
                                    store.playMusic(first, queue: store.music.tracks)
                                }
                            } label: {
                                Label("全部播放", systemImage: "play.fill")
                            }
                            .buttonStyle(NeonPrimaryButtonStyle(compact: true))

                            Button {
                                store.setMusicPlayMode(.SHUFFLE)
                                if let pick = store.music.tracks.randomElement() {
                                    store.playMusic(pick, queue: store.music.tracks)
                                }
                            } label: {
                                Label("随机", systemImage: "shuffle")
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                        }
                        .padding(.top, 4)
                    }
                    Spacer()
                }
                .neonCard()

                LazyVStack(spacing: 8) {
                    ForEach(Array(store.music.tracks.enumerated()), id: \.element.id) { idx, track in
                        JellyfinTrackRow(
                            track: track,
                            isPlaying: store.music.currentTrack?.id == track.id,
                            indexNumber: idx + 1,
                            onPlay: { store.playMusic(track, queue: store.music.tracks) },
                            onAddToPlaylist: { addToPlaylistTrack = track }
                        )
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
    }
}

// MARK: - Playlist Detail View

struct JellyfinPlaylistDetailView: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    let playlist: JellyfinPlaylist
    @State private var addToPlaylistTrack: JellyfinTrack? = nil
    @State private var confirmDelete = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    Button {
                        store.closeMusicDetail()
                    } label: {
                        Label("返回歌单", systemImage: "chevron.left")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true))

                    Spacer()

                    Button {
                        confirmDelete = true
                    } label: {
                        Label("删除歌单", systemImage: "trash")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.error))
                }

                HStack(spacing: 16) {
                    AsyncArtworkImage(urlString: playlist.imageUrl, cornerRadius: 16, placeholderIcon: "music.note.list")
                        .frame(width: 96, height: 96)

                    VStack(alignment: .leading, spacing: 6) {
                        Text(playlist.name)
                            .font(theme.headlineFont(20, weight: .bold))
                            .foregroundStyle(theme.textPrimary)
                        Text("\(store.music.tracks.count) 首歌曲")
                            .font(theme.captionFont(12.5))
                            .foregroundStyle(theme.textSecondary)
                        HStack(spacing: 8) {
                            Button {
                                if let first = store.music.tracks.first {
                                    store.playMusic(first, queue: store.music.tracks)
                                }
                            } label: {
                                Label("全部播放", systemImage: "play.fill")
                            }
                            .buttonStyle(NeonPrimaryButtonStyle(compact: true))

                            Button {
                                store.setMusicPlayMode(.SHUFFLE)
                                if let pick = store.music.tracks.randomElement() {
                                    store.playMusic(pick, queue: store.music.tracks)
                                }
                            } label: {
                                Label("随机", systemImage: "shuffle")
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                        }
                    }
                    Spacer()
                }
                .neonCard()

                if store.music.tracks.isEmpty {
                    NeonEmptyStateView(icon: "music.note", title: "歌单暂无曲目", message: "在曲目菜单中选择「添加到歌单」即可充实此歌单。")
                } else {
                    LazyVStack(spacing: 8) {
                        ForEach(Array(store.music.tracks.enumerated()), id: \.element.id) { idx, track in
                            JellyfinTrackRow(
                                track: track,
                                isPlaying: store.music.currentTrack?.id == track.id,
                                indexNumber: idx + 1,
                                onPlay: { store.playMusic(track, queue: store.music.tracks) },
                                onAddToPlaylist: { addToPlaylistTrack = track },
                                onRemoveFromPlaylist: {
                                    store.removeFromMusicPlaylist(playlistId: playlist.id, track: track)
                                }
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
                store.deleteMusicPlaylist(id: playlist.id)
                store.closeMusicDetail()
                store.toastMessage = "已删除歌单《\(playlist.name)》"
            }
        } message: {
            Text("确认从 Jellyfin 删除歌单《\(playlist.name)》？")
        }
    }
}
