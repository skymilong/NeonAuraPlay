import SwiftUI
import NeonAuraCore

// MARK: - KTV Queue Screen

struct QueueScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    @State private var confirmClearQueue = false

    var body: some View {
        if store.videoSubMode == .CINEMA {
            CinemaQueueAndHistoryScreen()
        } else {
            ktvQueueBody
        }
    }

    private var ktvQueueBody: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                // Header & Fair Round-Robin toggle
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("KTV 已点歌单")
                                .font(theme.headlineFont(20, weight: .bold))
                                .foregroundStyle(theme.textPrimary)
                            Text("共 \(store.queueItems.count) 首待唱")
                                .font(theme.captionFont(12))
                                .foregroundStyle(theme.textSecondary)
                        }
                        Spacer()
                        if !store.queueItems.isEmpty {
                            Button("清空队列") {
                                confirmClearQueue = true
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.error))
                        }
                    }

                    Toggle(isOn: Binding(
                        get: { store.settings.fairRoundRobinEnabled },
                        set: { store.setFairRoundRobin($0) }
                    )) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("公平轮唱排麦（Round-Robin）")
                                .font(theme.bodyFont(14, weight: .semibold))
                                .foregroundStyle(theme.textPrimary)
                            Text("按点歌人轮次穿插排序，避免单人连霸多首")
                                .font(theme.captionFont(11.5))
                                .foregroundStyle(theme.textSecondary)
                        }
                    }
                    .tint(theme.accent)
                }
                .neonCard()

                // Current Playing Card
                if let current = store.currentQueueItem {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            NeonStatusBadge(text: "正在演唱", color: theme.accent, icon: "waveform")
                            NeonStatusBadge(text: "点歌: \(current.orderedBy)", color: theme.secondary)
                            Spacer()
                            Button("全屏舞台") {
                                store.isFullscreen = true
                            }
                            .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                        }

                        Text(current.title)
                            .font(theme.titleFont(18, weight: .bold))
                            .foregroundStyle(theme.textPrimary)
                        Text(current.artist)
                            .font(theme.bodyFont(13.5))
                            .foregroundStyle(theme.textSecondary)

                        HStack(spacing: 8) {
                            Button {
                                store.togglePlayPause()
                            } label: {
                                Label(store.playerState.isPlaying ? "暂停" : "播放", systemImage: store.playerState.isPlaying ? "pause.fill" : "play.fill")
                            }
                            .buttonStyle(NeonPrimaryButtonStyle(compact: true))

                            Button {
                                store.toggleVocal()
                            } label: {
                                Label(store.playerState.vocalChannelMode.shortLabel, systemImage: "mic.fill")
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.secondary))

                            Button {
                                store.replay()
                            } label: {
                                Label("重唱", systemImage: "gobackward")
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true))

                            Button {
                                store.next()
                            } label: {
                                Label("切歌", systemImage: "forward.end.fill")
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                        }
                    }
                    .neonCard(elevated: true)
                }

                // Queue Items
                if store.queueItems.isEmpty {
                    NeonEmptyStateView(
                        icon: "music.note.list",
                        title: "点歌队列空空如也",
                        message: "前往「点歌台」点歌，或打开右上角局域网二维码邀请朋友扫码点歌。",
                        actionTitle: "去点歌台"
                    ) {
                        store.selectedTab = .DISCOVER
                    }
                } else {
                    NeonSectionHeader(title: "待唱列表", subtitle: "支持置顶插播、立即开唱或移除", icon: "list.number")
                    LazyVStack(spacing: 8) {
                        ForEach(Array(store.queueItems.enumerated()), id: \.element.id) { index, item in
                            queueItemRow(item, index: index)
                        }
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 10)
            .padding(.bottom, 120)
        }
        .background(theme.background.ignoresSafeArea())
        .alert("清空点歌队列", isPresented: $confirmClearQueue) {
            Button("取消", role: .cancel) {}
            Button("确认清空", role: .destructive) {
                store.clearQueue()
                store.toastMessage = "已清空 KTV 队列"
            }
        } message: {
            Text("将停止当前 KTV 播放并移除所有待唱歌曲。")
        }
    }

    private func queueItemRow(_ item: QueueItemEntity, index: Int) -> some View {
        let isPlaying = index == 0 && item.status == "PLAYING"
        let cached = store.cachedSongs.first { $0.id == item.cachedSongId }

        return HStack(spacing: 10) {
            Text(isPlaying ? "▶" : "\(index + 1)")
                .font(theme.labelFont(13, weight: .bold))
                .foregroundStyle(isPlaying ? theme.accent : theme.textMuted)
                .frame(width: 24)

            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Text(item.title)
                        .font(theme.bodyFont(14, weight: .semibold))
                        .foregroundStyle(isPlaying ? theme.accent : theme.textPrimary)
                        .lineLimit(1)
                    if item.isPinned {
                        NeonStatusBadge(text: "顶", color: theme.tertiary)
                    }
                }
                HStack(spacing: 6) {
                    Text(item.artist)
                    Text("·")
                    Text("点歌: \(item.orderedBy)")
                    Text("· 第 \(item.roundIndex) 轮")
                    if let cached {
                        if cached.downloadStatus == "COMPLETED" {
                            Text("· 已缓存").foregroundStyle(theme.success)
                        } else if cached.downloadStatus == "DOWNLOADING" {
                            Text("· 缓存 \(cached.downloadProgress)%").foregroundStyle(theme.secondary)
                        }
                    }
                }
                .font(theme.captionFont(11.5))
                .foregroundStyle(theme.textSecondary)
                .lineLimit(1)
            }

            Spacer(minLength: 4)

            if !isPlaying {
                HStack(spacing: 6) {
                    Button {
                        store.playQueueItemNow(id: item.id)
                    } label: {
                        Image(systemName: "play.fill")
                            .font(.system(size: 12))
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                    .accessibilityLabel("立即演唱")

                    Button {
                        store.pinQueueItem(id: item.id)
                        store.toastMessage = "已置顶《\(item.title)》"
                    } label: {
                        Image(systemName: "arrow.up.to.line")
                            .font(.system(size: 12))
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.secondary))
                    .accessibilityLabel("顶歌")
                }
            }

            Button {
                store.removeQueueItem(id: item.id)
            } label: {
                Image(systemName: "trash")
                    .font(.system(size: 13))
                    .foregroundStyle(theme.textMuted)
                    .frame(width: 30, height: 30)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("移除")
        }
        .neonCard(elevated: isPlaying, padding: 10)
    }
}

// MARK: - Cinema Queue & Watch History Screen

struct CinemaQueueAndHistoryScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    @State private var confirmClearHistory = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                // Active Cinema Playlist
                VStack(alignment: .leading, spacing: 10) {
                    NeonSectionHeader(
                        title: "当前观影片单",
                        subtitle: "\(store.videoHub.activePlaylist.count) 个条目",
                        icon: "film.stack"
                    )

                    if store.videoHub.activePlaylist.isEmpty {
                        Text("开始播放剧集或电影后，将在此显示当前片单并支持快速切集。")
                            .font(theme.captionFont(12.5))
                            .foregroundStyle(theme.textMuted)
                            .neonCard(padding: 12)
                    } else {
                        LazyVStack(spacing: 8) {
                            ForEach(Array(store.videoHub.activePlaylist.enumerated()), id: \.element.id) { idx, video in
                                let isCurrent = idx == store.videoHub.activePlaylistIndex
                                HStack(spacing: 10) {
                                    Text(isCurrent ? "▶" : "\(idx + 1)")
                                        .font(theme.labelFont(12.5, weight: .bold))
                                        .foregroundStyle(isCurrent ? theme.accent : theme.textMuted)
                                        .frame(width: 24)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(video.title)
                                            .font(theme.bodyFont(14, weight: .semibold))
                                            .foregroundStyle(isCurrent ? theme.accent : theme.textPrimary)
                                            .lineLimit(1)
                                        if !video.subtitle.isEmpty {
                                            Text(video.subtitle)
                                                .font(theme.captionFont(11.5))
                                                .foregroundStyle(theme.textSecondary)
                                                .lineLimit(1)
                                        }
                                    }
                                    Spacer()
                                    if isCurrent {
                                        Button("全屏") { store.isFullscreen = true }
                                            .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                                    } else {
                                        Button("播放") {
                                            store.playCinemaPlaylistIndex(idx)
                                            store.isFullscreen = true
                                        }
                                        .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                                    }
                                }
                                .neonCard(elevated: isCurrent, padding: 10)
                            }
                        }
                    }
                }

                // Watch History
                VStack(alignment: .leading, spacing: 10) {
                    NeonSectionHeader(
                        title: "观影历史与断点续播",
                        subtitle: "\(store.videoWatchHistory.count) 条记录",
                        icon: "clock.arrow.circlepath"
                    ) {
                        if !store.videoWatchHistory.isEmpty {
                            Button("清空历史") {
                                confirmClearHistory = true
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.error))
                        }
                    }

                    if store.videoWatchHistory.isEmpty {
                        NeonEmptyStateView(
                            icon: "clock",
                            title: "暂无观影历史",
                            message: "在 Jellyfin、OpenList 或本地视频观看的进度会自动保存于此。"
                        )
                    } else {
                        LazyVStack(spacing: 10) {
                            ForEach(store.videoWatchHistory) { history in
                                historyRow(history)
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 10)
            .padding(.bottom, 120)
        }
        .background(theme.background.ignoresSafeArea())
        .alert("清空观影历史", isPresented: $confirmClearHistory) {
            Button("取消", role: .cancel) {}
            Button("确认清空", role: .destructive) {
                store.clearWatchHistory()
                store.toastMessage = "已清空观影历史"
            }
        } message: {
            Text("清空后将不再保留本地续播进度。")
        }
    }

    private func historyRow(_ history: VideoWatchHistoryEntity) -> some View {
        let progress: Double = history.durationMs > 0
            ? min(1.0, max(0.0, Double(history.positionMs) / Double(history.durationMs)))
            : 0
        return HStack(spacing: 12) {
            AsyncArtworkImage(urlString: history.artworkUrl, cornerRadius: 10, placeholderIcon: "film")
                .frame(width: 84, height: 54)

            VStack(alignment: .leading, spacing: 4) {
                Text(history.title)
                    .font(theme.bodyFont(14, weight: .semibold))
                    .foregroundStyle(theme.textPrimary)
                    .lineLimit(1)
                HStack(spacing: 6) {
                    Text(history.sourceType)
                        .font(theme.captionFont(10.5, weight: .bold))
                        .foregroundStyle(theme.secondary)
                    if history.durationMs > 0 {
                        Text("\(MediaFileParser.formatDurationMs(history.positionMs)) / \(MediaFileParser.formatDurationMs(history.durationMs))")
                            .font(theme.captionFont(11.5))
                            .foregroundStyle(theme.textSecondary)
                    }
                    if history.completed {
                        NeonStatusBadge(text: "已看完", color: theme.success)
                    }
                }
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule().fill(theme.surfaceHighest)
                        Capsule().fill(theme.accent).frame(width: geo.size.width * progress)
                    }
                }
                .frame(height: 3.5)
            }

            Spacer(minLength: 4)

            VStack(spacing: 6) {
                Button("续播") {
                    store.playFromWatchHistory(history)
                    store.isFullscreen = true
                }
                .buttonStyle(NeonPrimaryButtonStyle(compact: true))

                Button {
                    store.deleteWatchHistory(mediaKey: history.mediaKey)
                } label: {
                    Image(systemName: "trash")
                        .font(.system(size: 12))
                        .foregroundStyle(theme.textMuted)
                }
                .buttonStyle(.plain)
            }
        }
        .neonCard(padding: 10)
    }
}

// MARK: - Singers & Personal Playlists Screen

struct SingersScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    private enum Segment: String, CaseIterable, Identifiable {
        case leaderboard = "歌手榜 & 常唱"
        case personal = "个人常唱歌单"
        var id: String { rawValue }
    }

    @State private var segment: Segment = .leaderboard
    @State private var selectedSingerFilter: String? = nil
    @State private var showingAddPlaylist = false
    @State private var editingPlaylist: PersonalPlaylistItemEntity? = nil

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Text("歌手榜与个人歌单")
                        .font(theme.headlineFont(20, weight: .bold))
                        .foregroundStyle(theme.textPrimary)
                    Spacer()
                    if segment == .personal {
                        Button {
                            showingAddPlaylist = true
                        } label: {
                            Label("新增歌单", systemImage: "plus")
                        }
                        .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                    }
                }

                Picker("视图", selection: $segment) {
                    ForEach(Segment.allCases) { s in
                        Text(s.rawValue).tag(s)
                    }
                }
                .pickerStyle(.segmented)

                if segment == .leaderboard {
                    leaderboardView
                } else {
                    personalPlaylistsView
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 10)
            .padding(.bottom, 120)
        }
        .background(theme.background.ignoresSafeArea())
        .sheet(isPresented: $showingAddPlaylist) {
            PersonalPlaylistEditorDialog()
        }
        .sheet(item: $editingPlaylist) { item in
            PersonalPlaylistEditorDialog(editingItem: item)
        }
    }

    @ViewBuilder
    private var leaderboardView: some View {
        if store.singers.isEmpty {
            NeonEmptyStateView(
                icon: "person.2.wave.2",
                title: "还没有演唱统计",
                message: "在 KTV 点歌并开始演唱后，将自动记录每位歌手的点唱次数与常唱曲目。"
            )
        } else {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    NeonPillChip(title: "全部歌手", isSelected: selectedSingerFilter == nil) {
                        selectedSingerFilter = nil
                    }
                    ForEach(Array(store.singers.enumerated()), id: \.element.username) { idx, singer in
                        NeonPillChip(
                            title: "#\(idx + 1) \(singer.username)",
                            badge: "\(singer.totalSings)次",
                            isSelected: selectedSingerFilter == singer.username
                        ) {
                            selectedSingerFilter = selectedSingerFilter == singer.username ? nil : singer.username
                        }
                    }
                }
            }

            // Leaderboard Summary Cards
            LazyVStack(spacing: 8) {
                ForEach(Array(store.singers.enumerated()), id: \.element.username) { idx, singer in
                    HStack(spacing: 12) {
                        Text("\(idx + 1)")
                            .font(theme.headlineFont(18, weight: .bold))
                            .foregroundStyle(idx == 0 ? theme.tertiary : (idx == 1 ? theme.secondary : theme.textMuted))
                            .frame(width: 28)

                        VStack(alignment: .leading, spacing: 2) {
                            Text(singer.username)
                                .font(theme.bodyFont(15, weight: .semibold))
                                .foregroundStyle(theme.textPrimary)
                            Text("累计演唱 \(singer.totalSings) 次 · \(singer.distinctSongs) 首不同曲目")
                                .font(theme.captionFont(12))
                                .foregroundStyle(theme.textSecondary)
                        }
                        Spacer()
                        NeonStatusBadge(
                            text: idx == 0 ? "麦霸" : "歌手",
                            color: idx == 0 ? theme.tertiary : theme.accent
                        )
                    }
                    .neonCard(padding: 12)
                }
            }

            let filteredStats = store.singerSongStats.filter {
                selectedSingerFilter == nil || $0.username == selectedSingerFilter
            }.sorted { $0.singCount > $1.singCount }

            if !filteredStats.isEmpty {
                NeonSectionHeader(title: "常唱金曲", subtitle: "点击一键复点", icon: "flame.fill")
                LazyVStack(spacing: 8) {
                    ForEach(filteredStats) { stat in
                        HStack(spacing: 10) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(stat.title)
                                    .font(theme.bodyFont(14, weight: .semibold))
                                    .foregroundStyle(theme.textPrimary)
                                    .lineLimit(1)
                                Text("\(stat.artist) · 演唱者: \(stat.username) · 唱过 \(stat.singCount) 次")
                                    .font(theme.captionFont(11.5))
                                    .foregroundStyle(theme.textSecondary)
                                    .lineLimit(1)
                            }
                            Spacer()
                            Button("复点") {
                                if let path = stat.lastRemotePath, let sid = stat.lastServerId {
                                    store.enqueueSong(
                                        RemoteMediaItem(
                                            serverId: sid,
                                            remotePath: path,
                                            name: (path as NSString).lastPathComponent,
                                            title: stat.title,
                                            artist: stat.artist,
                                            isVideo: true
                                        ),
                                        username: stat.username
                                    )
                                    store.toastMessage = "已为 \(stat.username) 复点《\(stat.title)》"
                                } else {
                                    store.searchSongs("\(stat.artist) \(stat.title)")
                                    store.selectedTab = .DISCOVER
                                }
                            }
                            .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                        }
                        .neonCard(padding: 10)
                    }
                }
            }
        }
    }

    @ViewBuilder
    private var personalPlaylistsView: some View {
        if store.personalPlaylists.isEmpty {
            NeonEmptyStateView(
                icon: "heart.text.square",
                title: "还没有个人常唱歌单",
                message: "把拿手曲目保存在个人歌单中，下次聚会一键快速匹配点歌。",
                actionTitle: "新增一首"
            ) {
                showingAddPlaylist = true
            }
        } else {
            LazyVStack(spacing: 8) {
                ForEach(store.personalPlaylists) { item in
                    HStack(spacing: 10) {
                        VStack(alignment: .leading, spacing: 3) {
                            HStack(spacing: 6) {
                                Text(item.title)
                                    .font(theme.bodyFont(14, weight: .semibold))
                                    .foregroundStyle(theme.textPrimary)
                                    .lineLimit(1)
                                NeonStatusBadge(text: item.username, color: theme.secondary)
                            }
                            Text("\(item.artist)\(item.note.isEmpty ? "" : " · \(item.note)")")
                                .font(theme.captionFont(11.5))
                                .foregroundStyle(theme.textSecondary)
                                .lineLimit(1)
                        }

                        Spacer(minLength: 4)

                        Button("一键点") {
                            store.quickOrderPlaylist(item)
                            store.toastMessage = "正在点播《\(item.title)》"
                        }
                        .buttonStyle(NeonPrimaryButtonStyle(compact: true))

                        Menu {
                            Button {
                                editingPlaylist = item
                            } label: {
                                Label("编辑", systemImage: "pencil")
                            }
                            Button(role: .destructive) {
                                store.removePersonalPlaylist(id: item.id)
                                store.toastMessage = "已从个人歌单删除"
                            } label: {
                                Label("删除", systemImage: "trash")
                            }
                        } label: {
                            Image(systemName: "ellipsis.circle")
                                .font(.system(size: 18))
                                .foregroundStyle(theme.textSecondary)
                                .frame(width: 30, height: 30)
                        }
                    }
                    .neonCard(padding: 10)
                }
            }
        }
    }
}
