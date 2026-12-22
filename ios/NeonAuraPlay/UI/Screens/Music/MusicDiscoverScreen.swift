import SwiftUI
import NeonAuraCore

struct MusicDiscoverScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    var onOpenLibraryPicker: (() -> Void)? = nil
    var onOpenTimerDialog: (() -> Void)? = nil

    @State private var addToPlaylistTrack: JellyfinTrack? = nil
    private var isRegular: Bool { horizontalSizeClass == .regular }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                // Header & Library Picker
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(store.isSelectedLibrarySpecificallyAudiobook ? "有声首页" : "音乐发现")
                            .font(theme.headlineFont(20, weight: .bold))
                            .foregroundStyle(theme.textPrimary)
                        Text(store.music.selectedLibrary?.name ?? "全部 Jellyfin 音乐与有声书库")
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.textSecondary)
                    }
                    Spacer()

                    if let onOpenLibraryPicker, !store.music.libraries.isEmpty {
                        Button(action: onOpenLibraryPicker) {
                            Label(store.music.selectedLibrary?.name ?? "媒体库", systemImage: "books.vertical")
                        }
                        .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                    }

                    if let onOpenTimerDialog {
                        Button(action: onOpenTimerDialog) {
                            let badge = store.music.sleepTimerRemainingSec > 0
                                ? "\(store.music.sleepTimerRemainingSec / 60)m"
                                : store.settings.musicPlaybackSchedule.shortBadgeLabel()
                            Label(badge.isEmpty ? "定时" : badge, systemImage: "timer")
                        }
                        .buttonStyle(
                            NeonSecondaryButtonStyle(
                                compact: true,
                                tint: (store.music.sleepTimerRemainingSec > 0 || store.settings.musicPlaybackSchedule.hasActiveRule) ? theme.accent : theme.textSecondary
                            )
                        )
                    }
                }

                if !store.settings.jellyfinConfig.isConfigured {
                    NeonEmptyStateView(
                        icon: "music.note.house",
                        title: "尚未连接 Jellyfin 音乐库",
                        message: "前往「设置 → Jellyfin 媒体库」配置您的服务器后，即可享受每日推荐、有声书续播、无损播放、实时歌词与漫游电台。",
                        actionTitle: "配置 Jellyfin"
                    ) {
                        store.selectedTab = .SETTINGS
                    }
                } else if store.music.isLoading && store.music.dailyPicks.isEmpty && store.music.tracks.isEmpty {
                    ProgressView("正在同步 Jellyfin 音乐发现...")
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 48)
                } else {
                    if let err = store.music.error, !err.isEmpty {
                        Text(err)
                            .font(theme.captionFont(12.5))
                            .foregroundStyle(theme.error)
                            .neonCard(padding: 12)
                    }

                    if store.isSelectedLibrarySpecificallyAudiobook {
                        // Audiobook & Podcast Home Hub (v1.0.14 / v1.0.15 / v1.0.17)
                        if !store.music.recentTracks.isEmpty {
                            recentAndAudiobooksSection
                        }
                        if store.settings.chartBridgeConfig.isConfigured && !store.subscriptionHub.updates.isEmpty {
                            audiobookSubscriptionUpdatesCard
                        } else if !store.music.tracks.isEmpty {
                            audiobookLatestEpisodesSection
                        }
                        audiobookLibraryShowcaseSection
                    } else {
                        // 1. Optional Hot Charts (music-bridge — hidden when unconfigured)
                        if store.settings.chartBridgeConfig.isConfigured {
                            hotChartsSection
                        }

                        // 2. Daily Recommendations
                        dailyPicksSection

                        // 3. Latest Additions Albums
                        if !store.music.latestAlbums.isEmpty {
                            latestAlbumsSection
                        }

                        // 4. Favorites Showcase
                        if !store.music.favoriteTracks.isEmpty {
                            favoritesSection
                        }

                        // 5. Resume & Recent (moved below recommendations & playlists in v1.0.9)
                        if !store.music.recentTracks.isEmpty {
                            recentAndAudiobooksSection
                        }
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 10)
            .padding(.bottom, 120)
        }
        .background(Color.clear)
        .sheet(item: $addToPlaylistTrack) { track in
            AddToPlaylistDialog(track: track)
        }
        .onAppear {
            if store.settings.jellyfinConfig.isConfigured && store.music.dailyPicks.isEmpty && store.music.tracks.isEmpty {
                store.loadMusicHub()
            }
        }
    }

    // MARK: - Optional Hot Charts (music-bridge — v1.0.9 / v1.0.10)

    private var hotChartsSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            NeonSectionHeader(
                title: "热门榜单",
                subtitle: store.settings.chartBridgeConfig.serviceName,
                icon: "chart.bar.fill"
            ) {
                HStack(spacing: 6) {
                    Button {
                        store.openChartImportTasksScreen()
                    } label: {
                        let active = store.chartHub.activeImportCount
                        Label(active > 0 ? "补全进度 (\(active))" : "补全进度", systemImage: "arrow.down.circle")
                    }
                    .buttonStyle(
                        NeonSecondaryButtonStyle(
                            compact: true,
                            tint: store.chartHub.activeImportCount > 0 ? theme.accent : theme.textSecondary
                        )
                    )

                    Button {
                        store.loadMusicCharts(force: true)
                    } label: {
                        if store.chartHub.isLoadingCharts {
                            ProgressView().scaleEffect(0.75)
                        } else {
                            Image(systemName: "arrow.clockwise")
                        }
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                }
            }

            if let err = store.chartHub.chartsError, !err.isEmpty {
                Text(err)
                    .font(theme.captionFont(12))
                    .foregroundStyle(theme.error)
                    .neonCard(padding: 10)
            } else if store.chartHub.isLoadingCharts && store.chartHub.charts.isEmpty {
                ProgressView("正在加载热门榜单...")
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 24)
            } else if store.chartHub.charts.isEmpty {
                Text("暂无可用榜单，点击右上角刷新或检查榜单服务配置。")
                    .font(theme.captionFont(12.5))
                    .foregroundStyle(theme.textMuted)
                    .neonCard(padding: 12)
            } else {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 12) {
                        ForEach(store.chartHub.charts) { chart in
                            hotChartCard(chart)
                        }
                    }
                }
            }
        }
    }

    private func hotChartCard(_ chart: MusicChartSummary) -> some View {
        let width: CGFloat = isRegular ? 248 : 228
        return VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 10) {
                AsyncArtworkImage(
                    urlString: chart.coverUrl,
                    cornerRadius: 10,
                    placeholderIcon: "chart.bar.fill"
                )
                .frame(width: 52, height: 52)

                VStack(alignment: .leading, spacing: 3) {
                    Text(chart.name)
                        .font(theme.bodyFont(14, weight: .bold))
                        .foregroundStyle(theme.textPrimary)
                        .lineLimit(1)

                    HStack(spacing: 5) {
                        if !chart.source.isEmpty {
                            NeonStatusBadge(text: chart.source, color: theme.accent)
                        }
                        if !chart.updatedAt.isEmpty {
                            Text(chart.updatedAt)
                                .font(theme.captionFont(10.5))
                                .foregroundStyle(theme.textMuted)
                                .lineLimit(1)
                        }
                    }

                    Text(chart.matchRatioText)
                        .font(theme.captionFont(11, weight: .semibold))
                        .foregroundStyle(theme.success)
                }
            }

            if !chart.previewTracks.isEmpty {
                VStack(alignment: .leading, spacing: 3) {
                    ForEach(chart.previewTracks.prefix(3)) { preview in
                        HStack(spacing: 5) {
                            Text("\(preview.rank).")
                                .font(theme.captionFont(11, weight: .bold))
                                .foregroundStyle(theme.accent)
                                .frame(width: 16, alignment: .leading)
                            Text(preview.title)
                                .font(theme.captionFont(11.5, weight: .medium))
                                .foregroundStyle(theme.textPrimary)
                                .lineLimit(1)
                            Text("- \(preview.artist)")
                                .font(theme.captionFont(11))
                                .foregroundStyle(theme.textSecondary)
                                .lineLimit(1)
                        }
                    }
                }
            }
        }
        .frame(width: width, alignment: .leading)
        .neonCard(padding: 11)
        .contentShape(Rectangle())
        .onTapGesture {
            store.openMusicChart(chart)
        }
    }

    // MARK: - Daily Recommendations

    private var dailyPicksSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            NeonSectionHeader(
                title: "每日推荐",
                subtitle: "根据您的 Jellyfin 曲库精选",
                icon: "sparkles"
            ) {
                HStack(spacing: 6) {
                    if !store.music.dailyPicks.isEmpty {
                        Button("全部播放") {
                            if let first = store.music.dailyPicks.first {
                                store.playMusic(first, queue: store.music.dailyPicks)
                            }
                        }
                        .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                    }
                    Button {
                        store.refreshDailyPicks()
                    } label: {
                        if store.music.isRefreshingDaily {
                            ProgressView().scaleEffect(0.75)
                        } else {
                            Image(systemName: "arrow.clockwise")
                        }
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                }
            }

            if store.music.dailyPicks.isEmpty {
                Text("暂无推荐曲目，点击右上角刷新试试。")
                    .font(theme.captionFont(12.5))
                    .foregroundStyle(theme.textMuted)
                    .neonCard(padding: 12)
            } else {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 12) {
                        ForEach(store.music.dailyPicks.prefix(16)) { track in
                            dailyPickCard(track)
                        }
                    }
                }
            }
        }
    }

    private func dailyPickCard(_ track: JellyfinTrack) -> some View {
        let width: CGFloat = isRegular ? 168 : 146
        return VStack(alignment: .leading, spacing: 7) {
            ZStack(alignment: .bottomTrailing) {
                AsyncArtworkImage(
                    urlString: track.imageUrl,
                    authHeader: track.authHeader,
                    cornerRadius: theme.cardCorner - 2,
                    placeholderIcon: track.isAudiobook ? "book.closed.fill" : "music.note"
                )
                .frame(width: width, height: width)

                Button {
                    store.instantMix(track)
                    store.toastMessage = "正在开启「\(track.title)」漫游电台"
                } label: {
                    Image(systemName: "dot.radiowaves.left.and.right")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 30, height: 30)
                        .background(Circle().fill(theme.accent.opacity(0.92)))
                }
                .buttonStyle(.plain)
                .padding(8)
                .accessibilityLabel("漫游电台")
            }

            Text(track.title)
                .font(theme.bodyFont(13.5, weight: .semibold))
                .foregroundStyle(theme.textPrimary)
                .lineLimit(1)

            HStack(spacing: 4) {
                Text(track.artist)
                    .font(theme.captionFont(11.5))
                    .foregroundStyle(theme.textSecondary)
                    .lineLimit(1)
                Spacer(minLength: 2)
                Button {
                    store.toggleFavorite(track)
                } label: {
                    Image(systemName: track.isFavorite ? "heart.fill" : "heart")
                        .font(.system(size: 12))
                        .foregroundStyle(track.isFavorite ? theme.accent : theme.textMuted)
                }
                .buttonStyle(.plain)
            }
        }
        .frame(width: width)
        .contentShape(Rectangle())
        .onTapGesture {
            store.playMusic(track, queue: store.music.dailyPicks)
        }
        .contextMenu {
            trackContextMenu(track, queue: store.music.dailyPicks)
        }
    }

    // MARK: - Resume & Recent (including Audiobooks)

    private var recentAndAudiobooksSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            NeonSectionHeader(
                title: "最近收听与有声书续播",
                subtitle: "记录上次进度，一键回到原处",
                icon: "clock.fill"
            )

            let cols = isRegular ? [GridItem(.adaptive(minimum: 280), spacing: 10)] : [GridItem(.flexible())]
            LazyVGrid(columns: cols, spacing: 8) {
                ForEach(store.music.recentTracks.prefix(8)) { track in
                    let progress: Double = track.durationMs > 0
                        ? min(1.0, max(0.0, Double(track.playbackPositionMs) / Double(track.durationMs)))
                        : 0
                    HStack(spacing: 11) {
                        AsyncArtworkImage(
                            urlString: track.imageUrl,
                            authHeader: track.authHeader,
                            cornerRadius: 10,
                            placeholderIcon: track.isAudiobook ? "book.closed.fill" : "music.note"
                        )
                        .frame(width: 52, height: 52)

                        VStack(alignment: .leading, spacing: 3) {
                            HStack(spacing: 6) {
                                Text(track.title)
                                    .font(theme.bodyFont(14, weight: .semibold))
                                    .foregroundStyle(theme.textPrimary)
                                    .lineLimit(1)
                                if track.isAudiobook {
                                    NeonStatusBadge(text: "有声书", color: theme.tertiary)
                                }
                            }
                            Text(track.artist)
                                .font(theme.captionFont(11.5))
                                .foregroundStyle(theme.textSecondary)
                                .lineLimit(1)
                            if track.playbackPositionMs > 0 && track.durationMs > 0 {
                                HStack(spacing: 6) {
                                    GeometryReader { geo in
                                        ZStack(alignment: .leading) {
                                            Capsule().fill(theme.surfaceHighest)
                                            Capsule().fill(theme.secondary).frame(width: geo.size.width * progress)
                                        }
                                    }
                                    .frame(height: 3.5)
                                    Text(MediaFileParser.formatDurationMs(track.playbackPositionMs))
                                        .font(theme.captionFont(10.5))
                                        .foregroundStyle(theme.secondary)
                                }
                            }
                        }

                        Spacer(minLength: 4)

                        Button {
                            store.playMusic(track, queue: store.music.recentTracks)
                        } label: {
                            Image(systemName: "play.fill")
                                .font(.system(size: 12, weight: .bold))
                        }
                        .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                    }
                    .neonCard(padding: 10)
                    .contextMenu {
                        trackContextMenu(track, queue: store.music.recentTracks)
                    }
                }
            }
        }
    }

    // MARK: - Audiobook & Podcast Home Sections (v1.0.14 / v1.0.15)

    private var audiobookSubscriptionUpdatesCard: some View {
        let updates = store.subscriptionHub.updates
        return VStack(alignment: .leading, spacing: 10) {
            NeonSectionHeader(
                title: "订阅更新",
                subtitle: store.subscriptionHub.unreadCount > 0 ? "\(store.subscriptionHub.unreadCount) 集未读" : "最近 7 天更新",
                icon: "bell.badge.fill"
            ) {
                HStack(spacing: 6) {
                    if store.subscriptionHub.unreadCount > 0 {
                        Button("全部已读") {
                            store.markAllSubscriptionUpdatesRead()
                        }
                        .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                    }
                    Button("查看全部") {
                        store.openSubscriptionUpdatesSheet()
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.accent))
                }
            }

            LazyVStack(spacing: 8) {
                ForEach(Array(updates.prefix(4))) { item in
                    Button {
                        store.playSubscriptionUpdateItem(item)
                    } label: {
                        HStack(spacing: 10) {
                            Image(systemName: "play.circle.fill")
                                .font(.system(size: 26))
                                .foregroundStyle(theme.accent)

                            VStack(alignment: .leading, spacing: 2) {
                                Text(item.title)
                                    .font(theme.bodyFont(13.5, weight: .semibold))
                                    .foregroundStyle(theme.textPrimary)
                                    .lineLimit(1)
                                HStack(spacing: 6) {
                                    Text(item.albumName)
                                        .lineLimit(1)
                                    if item.durationSec > 0 {
                                        Text("· \(MediaFileParser.formatDurationMs(item.durationMs))")
                                    }
                                }
                                .font(theme.captionFont(11.5))
                                .foregroundStyle(theme.textSecondary)
                            }
                            Spacer(minLength: 4)
                        }
                        .neonCard(padding: 10)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private var audiobookLatestEpisodesSection: some View {
        let podcastEpisodes = store.music.tracks.filter(\.isPodcast)
        let displayed = podcastEpisodes.isEmpty ? Array(store.music.tracks.prefix(6)) : Array(podcastEpisodes.prefix(6))
        return VStack(alignment: .leading, spacing: 10) {
            NeonSectionHeader(
                title: "最新更新剧集",
                subtitle: "点击立即收听",
                icon: "sparkles"
            )
            LazyVStack(spacing: 8) {
                ForEach(displayed) { ep in
                    Button {
                        store.playMusic(ep, queue: displayed)
                    } label: {
                        HStack(spacing: 11) {
                            AsyncArtworkImage(
                                urlString: ep.imageUrl,
                                authHeader: ep.authHeader,
                                cornerRadius: 9,
                                placeholderIcon: ep.isPodcast ? "dot.radiowaves.left.and.right" : "book.closed.fill"
                            )
                            .frame(width: 46, height: 46)

                            VStack(alignment: .leading, spacing: 3) {
                                HStack(spacing: 6) {
                                    Text(ep.title)
                                        .font(theme.bodyFont(13.5, weight: .semibold))
                                        .foregroundStyle(theme.textPrimary)
                                        .lineLimit(1)
                                    if ep.hasLyrics {
                                        NeonStatusBadge(text: "台词", color: theme.secondary)
                                    }
                                }
                                Text(ep.album.isEmpty ? ep.artist : ep.album)
                                    .font(theme.captionFont(11.5))
                                    .foregroundStyle(theme.textSecondary)
                                    .lineLimit(1)
                            }
                            Spacer(minLength: 4)
                            Image(systemName: "play.fill")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundStyle(theme.accent)
                        }
                        .neonCard(padding: 9)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private var audiobookLibraryShowcaseSection: some View {
        let allItems = store.music.albums.isEmpty ? store.music.latestAlbums : store.music.albums
        let podcasts = allItems.filter(\.isPodcast)
        let books = allItems.filter { !$0.isPodcast }

        return VStack(alignment: .leading, spacing: 18) {
            if !podcasts.isEmpty {
                VStack(alignment: .leading, spacing: 10) {
                    NeonSectionHeader(
                        title: "精选播客",
                        subtitle: "共 \(podcasts.count) 档播客",
                        icon: "dot.radiowaves.left.and.right"
                    ) {
                        Button("全部") {
                            store.selectedTab = .PODCASTS
                        }
                        .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.accent))
                    }

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 12) {
                            ForEach(podcasts.prefix(12)) { pod in
                                let width: CGFloat = isRegular ? 160 : 138
                                Button {
                                    store.openAudiobookDetail(pod)
                                } label: {
                                    VStack(alignment: .leading, spacing: 6) {
                                        AsyncArtworkImage(
                                            urlString: pod.imageUrl,
                                            cornerRadius: theme.cardCorner - 2,
                                            placeholderIcon: "dot.radiowaves.left.and.right"
                                        )
                                        .frame(width: width, height: width)
                                        Text(pod.name)
                                            .font(theme.bodyFont(13.5, weight: .semibold))
                                            .foregroundStyle(theme.textPrimary)
                                            .lineLimit(1)
                                        Text(pod.podcastSubGenres.first ?? (pod.songCount > 0 ? "\(pod.songCount) 集" : "播客"))
                                            .font(theme.captionFont(11.5))
                                            .foregroundStyle(theme.textSecondary)
                                            .lineLimit(1)
                                    }
                                    .frame(width: width)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
            }

            VStack(alignment: .leading, spacing: 10) {
                NeonSectionHeader(
                    title: "有声书架",
                    subtitle: "共 \(books.count) 部有声书 · 点击进入章节选集",
                    icon: "books.vertical.fill"
                ) {
                    if !books.isEmpty {
                        Button("全部") {
                            store.selectedTab = .MUSIC_LIBRARY
                        }
                        .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.accent))
                    }
                }

                if books.isEmpty && podcasts.isEmpty {
                    NeonEmptyStateView(icon: "book.closed", title: "暂无有声内容", message: "请确认该 Jellyfin 库已完成扫描或切换其他媒体库。")
                } else if !books.isEmpty {
                    let minW: CGFloat = isRegular ? 168 : 144
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: minW), spacing: 12)], spacing: 14) {
                        ForEach(books.prefix(12)) { book in
                            Button {
                                store.openAudiobookDetail(book)
                            } label: {
                                VStack(alignment: .leading, spacing: 6) {
                                    AsyncArtworkImage(
                                        urlString: book.imageUrl,
                                        cornerRadius: theme.cardCorner - 2,
                                        placeholderIcon: "book.closed.fill"
                                    )
                                    .aspectRatio(1, contentMode: .fit)
                                    Text(book.name)
                                        .font(theme.bodyFont(13.5, weight: .semibold))
                                        .foregroundStyle(theme.textPrimary)
                                        .lineLimit(1)
                                    Text(book.songCount > 0 ? "\(book.songCount) 集" : (book.artist.isEmpty ? "有声书" : book.artist))
                                        .font(theme.captionFont(11.5))
                                        .foregroundStyle(theme.textSecondary)
                                        .lineLimit(1)
                                }
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
        }
    }

    // MARK: - Latest Albums

    private var latestAlbumsSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            NeonSectionHeader(title: "最新入库专辑", subtitle: "点击查看曲目详情", icon: "opticaldisc.fill")
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 12) {
                    ForEach(store.music.latestAlbums.prefix(16)) { album in
                        let width: CGFloat = isRegular ? 160 : 138
                        Button {
                            store.openAlbum(album)
                            if store.audiobookDetail.album == nil {
                                store.selectedTab = .MUSIC_LIBRARY
                            }
                        } label: {
                            VStack(alignment: .leading, spacing: 6) {
                                AsyncArtworkImage(
                                    urlString: album.imageUrl,
                                    cornerRadius: theme.cardCorner - 2,
                                    placeholderIcon: "opticaldisc"
                                )
                                .frame(width: width, height: width)

                                Text(album.name)
                                    .font(theme.bodyFont(13.5, weight: .semibold))
                                    .foregroundStyle(theme.textPrimary)
                                    .lineLimit(1)
                                Text("\(album.artist)\(album.year.map { " · \($0)" } ?? "")")
                                    .font(theme.captionFont(11.5))
                                    .foregroundStyle(theme.textSecondary)
                                    .lineLimit(1)
                            }
                            .frame(width: width)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }

    // MARK: - Favorites Showcase

    private var favoritesSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            NeonSectionHeader(
                title: "我的收藏",
                subtitle: "\(store.music.favoriteTracks.count) 首红心单曲",
                icon: "heart.fill"
            ) {
                HStack(spacing: 6) {
                    Button("随机播") {
                        store.setMusicPlayMode(.SHUFFLE)
                        if let pick = store.music.favoriteTracks.randomElement() {
                            store.playMusic(pick, queue: store.music.favoriteTracks)
                        }
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.secondary))

                    Button("播放全部") {
                        if let first = store.music.favoriteTracks.first {
                            store.playMusic(first, queue: store.music.favoriteTracks)
                        }
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                }
            }

            LazyVStack(spacing: 8) {
                ForEach(store.music.favoriteTracks.prefix(12)) { track in
                    HStack(spacing: 10) {
                        AsyncArtworkImage(urlString: track.imageUrl, authHeader: track.authHeader, cornerRadius: 8)
                            .frame(width: 44, height: 44)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(track.title)
                                .font(theme.bodyFont(14, weight: .semibold))
                                .foregroundStyle(theme.textPrimary)
                                .lineLimit(1)
                            Text("\(track.artist)\(track.album.isEmpty ? "" : " · \(track.album)")")
                                .font(theme.captionFont(11.5))
                                .foregroundStyle(theme.textSecondary)
                                .lineLimit(1)
                        }
                        Spacer()
                        Button {
                            store.instantMix(track)
                        } label: {
                            Image(systemName: "dot.radiowaves.left.and.right")
                                .foregroundStyle(theme.secondary)
                                .frame(width: 30, height: 30)
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("漫游电台")

                        Button {
                            store.playMusic(track, queue: store.music.favoriteTracks)
                        } label: {
                            Image(systemName: "play.fill")
                                .font(.system(size: 12))
                        }
                        .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                    }
                    .neonCard(padding: 9)
                    .contextMenu {
                        trackContextMenu(track, queue: store.music.favoriteTracks)
                    }
                }
            }
        }
    }

    @ViewBuilder
    private func trackContextMenu(_ track: JellyfinTrack, queue: [JellyfinTrack]) -> some View {
        Button {
            store.playMusic(track, queue: queue)
        } label: {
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
            store.toastMessage = "已启动漫游电台"
        } label: {
            Label("相似歌曲漫游", systemImage: "dot.radiowaves.left.and.right")
        }
        Button {
            store.toggleFavorite(track)
        } label: {
            Label(track.isFavorite ? "取消收藏" : "加入收藏", systemImage: track.isFavorite ? "heart.slash" : "heart")
        }
        Button {
            addToPlaylistTrack = track
        } label: {
            Label("添加到歌单...", systemImage: "music.note.list")
        }
    }
}
