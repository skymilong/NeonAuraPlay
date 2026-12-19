import SwiftUI
import NeonAuraCore

struct VideoHubScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @EnvironmentObject private var platform: IOSPlatformServices
    @Environment(\.neonTheme) private var theme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    var onOpenHistory: (() -> Void)? = nil

    @State private var jellyfinSearch = ""
    @State private var openListSearch = ""
    @State private var localSearch = ""
    @State private var showingVideoPicker = false
    @State private var showingFolderPicker = false
    @State private var subtitleTargetVideo: LocalVideoEntity? = nil
    @State private var deleteTargetVideo: LocalVideoEntity? = nil
    @State private var orderingRemoteItem: RemoteMediaItem? = nil

    private var isRegular: Bool { horizontalSizeClass == .regular }

    var body: some View {
        VStack(spacing: 0) {
            sourceHeaderBar
                .padding(.horizontal, 16)
                .padding(.top, 10)
                .padding(.bottom, 10)

            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    switch store.videoHub.activeSource {
                    case .JELLYFIN:
                        if let series = store.videoHub.selectedSeries {
                            seriesDetailView(series)
                        } else {
                            jellyfinContent
                        }
                    case .OPENLIST:
                        openListContent
                    case .LOCAL:
                        localVideosContent
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 120)
            }
        }
        .background(Color.clear)
        .sheet(isPresented: $showingVideoPicker) {
            LocalFilePicker(subtitlesOnly: false, foldersOnly: false) { urls in
                showingVideoPicker = false
                Task {
                    do {
                        let imported = try await platform.importer.importVideos(urls)
                        if imported.isEmpty {
                            store.toastMessage = "所选文件中没有支持的视频格式"
                        } else {
                            store.importLocalVideos(imported)
                            store.toastMessage = "已导入 \(imported.count) 个本地视频"
                        }
                    } catch {
                        store.errorMessage = error.localizedDescription
                    }
                }
            } onCancel: {
                showingVideoPicker = false
            }
        }
        .sheet(isPresented: $showingFolderPicker) {
            LocalFilePicker(subtitlesOnly: false, foldersOnly: true) { urls in
                showingFolderPicker = false
                guard let folder = urls.first else { return }
                Task {
                    do {
                        let imported = try await platform.importer.importFolder(folder)
                        if imported.isEmpty {
                            store.toastMessage = "文件夹内未找到支持的视频文件"
                        } else {
                            store.importLocalVideos(imported)
                            store.toastMessage = "从目录导入 \(imported.count) 个本地视频"
                        }
                    } catch {
                        store.errorMessage = error.localizedDescription
                    }
                }
            } onCancel: {
                showingFolderPicker = false
            }
        }
        .sheet(item: $subtitleTargetVideo) { video in
            LocalFilePicker(subtitlesOnly: true) { urls in
                subtitleTargetVideo = nil
                guard let first = urls.first else { return }
                Task {
                    do {
                        let loaded = try platform.importer.readSubtitle(first)
                        try await store.mountLocalVideoSubtitle(videoId: video.id, text: loaded.text, format: loaded.format)
                        store.toastMessage = "已为《\(video.title)》挂载字幕"
                    } catch {
                        store.errorMessage = error.localizedDescription
                    }
                }
            } onCancel: {
                subtitleTargetVideo = nil
            }
        }
        .sheet(item: $orderingRemoteItem) { item in
            OrderSongDialog(item: item)
        }
        .alert("删除本地视频记录", isPresented: Binding(
            get: { deleteTargetVideo != nil },
            set: { if !$0 { deleteTargetVideo = nil } }
        )) {
            Button("取消", role: .cancel) { deleteTargetVideo = nil }
            Button("移除", role: .destructive) {
                if let video = deleteTargetVideo {
                    store.deleteLocalVideo(id: video.id)
                    store.toastMessage = "已移除《\(video.title)》"
                }
                deleteTargetVideo = nil
            }
        } message: {
            Text("仅从 NeonAuraPlay 列表中移除，不会删除「文件」App 中的原始视频文件。")
        }
        .onAppear {
            jellyfinSearch = store.videoHub.jellyfinSearchQuery
            localSearch = store.videoHub.localSearchQuery
            if store.videoHub.activeSource == .JELLYFIN && store.videoHub.jellyfinItems.isEmpty && store.settings.jellyfinConfig.isConfigured {
                store.loadVideoHub()
            } else if store.videoHub.activeSource == .OPENLIST && store.discover.items.isEmpty && store.activeServer != nil {
                store.browseDirectory()
            }
        }
    }

    // MARK: - Top Source Switcher & SubMode Pill

    private var sourceHeaderBar: some View {
        VStack(spacing: 10) {
            HStack(spacing: 8) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(VideoSourceTab.allCases) { tab in
                            NeonPillChip(
                                title: tab.displayTitle,
                                icon: tab.systemIcon,
                                isSelected: store.videoHub.activeSource == tab
                            ) {
                                store.setVideoSource(tab)
                            }
                        }
                    }
                }

                Spacer(minLength: 4)

                Button {
                    store.toggleVideoGridLayout()
                } label: {
                    Image(systemName: store.settings.videoGridLayout ? "list.bullet" : "square.grid.2x2")
                        .font(.system(size: 13.5, weight: .semibold))
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                .accessibilityLabel(store.settings.videoGridLayout ? "切换为列表视图" : "切换为网格视图")

                if let onOpenHistory {
                    Button(action: onOpenHistory) {
                        Label("片单/历史", systemImage: "clock.arrow.circlepath")
                            .font(theme.captionFont(12, weight: .semibold))
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                }

                VideoSubModeTogglePill()
            }
        }
    }

    // MARK: - Jellyfin Cinema

    @ViewBuilder
    private var jellyfinContent: some View {
        if !store.settings.jellyfinConfig.isConfigured {
            NeonEmptyStateView(
                icon: "tv.slash",
                title: "尚未配置 Jellyfin 影视服务器",
                message: "前往「设置 → Jellyfin 媒体库」填入地址与账号或 API Key 后，即可畅享电影、剧集与跨端续播。",
                actionTitle: "前往设置"
            ) {
                store.selectedTab = .SETTINGS
            }
        } else {
            // Library chips
            if !store.videoHub.jellyfinLibraries.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        NeonPillChip(
                            title: "全部影视",
                            isSelected: store.videoHub.selectedJellyfinLibraryId == nil
                        ) {
                            store.selectVideoLibrary(id: nil)
                        }
                        ForEach(store.videoHub.jellyfinLibraries) { lib in
                            NeonPillChip(
                                title: lib.name,
                                badge: lib.typeBadge,
                                isSelected: store.videoHub.selectedJellyfinLibraryId == lib.id
                            ) {
                                store.selectVideoLibrary(id: lib.id)
                            }
                        }
                    }
                }
            }

            // Search bar + Refresh
            HStack(spacing: 8) {
                NeonSearchField(
                    text: $jellyfinSearch,
                    placeholder: "搜索电影、剧集名称...",
                    onSubmit: { store.searchJellyfinVideo(jellyfinSearch) },
                    onClear: { store.searchJellyfinVideo("") }
                )
                Button {
                    store.loadVideoHub()
                } label: {
                    Image(systemName: "arrow.clockwise")
                        .font(.system(size: 14, weight: .semibold))
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                .accessibilityLabel("刷新影视库")
            }

            // Resume Watching rail
            if !store.videoHub.jellyfinResumeItems.isEmpty && jellyfinSearch.trimmed.isEmpty {
                VStack(alignment: .leading, spacing: 10) {
                    NeonSectionHeader(title: "继续观看", subtitle: "从上次进度无缝续播", icon: "play.circle.fill")
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 12) {
                            ForEach(store.videoHub.jellyfinResumeItems) { item in
                                resumeVideoCard(item)
                            }
                        }
                    }
                }
            }

            // Error notice
            if let err = store.videoHub.jellyfinError, !err.isEmpty {
                Text(err)
                    .font(theme.captionFont(12.5))
                    .foregroundStyle(theme.error)
                    .neonCard(padding: 12)
            }

            // Main Poster Grid
            VStack(alignment: .leading, spacing: 10) {
                NeonSectionHeader(
                    title: jellyfinSearch.trimmed.isEmpty ? "影视片库" : "搜索结果",
                    subtitle: "\(store.videoHub.jellyfinItems.count) 部影片",
                    icon: "film.stack"
                )

                if store.videoHub.isLoadingJellyfin && store.videoHub.jellyfinItems.isEmpty {
                    ProgressView("正在加载 Jellyfin 影视...")
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 36)
                } else if store.videoHub.jellyfinItems.isEmpty {
                    NeonEmptyStateView(icon: "film", title: "暂无影视内容", message: "切换媒体库或清空搜索关键词后重试。")
                } else if store.settings.videoGridLayout {
                    let minWidth: CGFloat = isRegular ? 168 : 138
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: minWidth), spacing: 12)], spacing: 14) {
                        ForEach(store.videoHub.jellyfinItems) { item in
                            posterCard(item)
                        }
                    }
                } else {
                    LazyVStack(spacing: 8) {
                        ForEach(store.videoHub.jellyfinItems) { item in
                            posterListRow(item)
                        }
                    }
                }
            }
        }
    }

    private func resumeVideoCard(_ item: JellyfinVideoItem) -> some View {
        let progress: Double = item.durationMs > 0
            ? min(1.0, max(0.0, Double(item.playbackPositionMs) / Double(item.durationMs)))
            : 0
        return Button {
            store.playJellyfinVideo(item)
            store.isFullscreen = true
        } label: {
            VStack(alignment: .leading, spacing: 6) {
                ZStack(alignment: .bottomLeading) {
                    AsyncArtworkImage(
                        urlString: item.backdropUrl ?? item.imageUrl,
                        authHeader: item.authHeader,
                        cornerRadius: 12,
                        placeholderIcon: "film"
                    )
                    .frame(width: isRegular ? 240 : 204, height: isRegular ? 135 : 115)

                    LinearGradient(
                        colors: [.clear, Color.black.opacity(0.75)],
                        startPoint: .center,
                        endPoint: .bottom
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

                    VStack(alignment: .leading, spacing: 4) {
                        HStack {
                            Image(systemName: "play.fill")
                                .font(.system(size: 11, weight: .bold))
                                .foregroundStyle(.white)
                            Text(MediaFileParser.formatDurationMs(item.playbackPositionMs))
                                .font(theme.captionFont(10.5, weight: .semibold))
                                .foregroundStyle(.white.opacity(0.9))
                            Spacer()
                        }
                        GeometryReader { geo in
                            ZStack(alignment: .leading) {
                                Capsule().fill(Color.white.opacity(0.28))
                                Capsule().fill(theme.accent).frame(width: geo.size.width * progress)
                            }
                        }
                        .frame(height: 3)
                    }
                    .padding(8)
                }

                Text(item.title)
                    .font(theme.bodyFont(13, weight: .semibold))
                    .foregroundStyle(theme.textPrimary)
                    .lineLimit(1)
                Text(item.displaySubtitle)
                    .font(theme.captionFont(11))
                    .foregroundStyle(theme.textSecondary)
                    .lineLimit(1)
            }
            .frame(width: isRegular ? 240 : 204)
        }
        .buttonStyle(.plain)
    }

    private func posterCard(_ item: JellyfinVideoItem) -> some View {
        Button {
            store.playJellyfinVideo(item)
            if !item.isSeries && !item.isSeason {
                store.isFullscreen = true
            }
        } label: {
            VStack(alignment: .leading, spacing: 6) {
                ZStack(alignment: .topTrailing) {
                    AsyncArtworkImage(
                        urlString: item.imageUrl ?? item.backdropUrl,
                        authHeader: item.authHeader,
                        cornerRadius: theme.cardCorner - 2,
                        placeholderIcon: item.isSeries ? "tv" : "film"
                    )
                    .aspectRatio(2.0 / 3.0, contentMode: .fit)

                    if item.isSeries {
                        NeonStatusBadge(text: "剧集", color: theme.onAccent, softBackground: theme.secondary.opacity(0.92))
                            .padding(6)
                    } else if let rating = item.communityRating, rating > 0 {
                        NeonStatusBadge(text: String(format: "★ %.1f", rating), color: Color(hex: "#141210"), softBackground: theme.tertiary.opacity(0.95))
                            .padding(6)
                    }
                }

                Text(item.title)
                    .font(theme.bodyFont(13.5, weight: .semibold))
                    .foregroundStyle(theme.textPrimary)
                    .lineLimit(1)

                Text(item.displaySubtitle.isEmpty ? item.itemType : item.displaySubtitle)
                    .font(theme.captionFont(11.5))
                    .foregroundStyle(theme.textSecondary)
                    .lineLimit(1)
            }
        }
        .buttonStyle(.plain)
    }

    private func posterListRow(_ item: JellyfinVideoItem) -> some View {
        Button {
            store.playJellyfinVideo(item)
            if !item.isSeries && !item.isSeason {
                store.isFullscreen = true
            }
        } label: {
            HStack(spacing: 12) {
                AsyncArtworkImage(
                    urlString: item.imageUrl ?? item.backdropUrl,
                    authHeader: item.authHeader,
                    cornerRadius: 8,
                    placeholderIcon: item.isSeries ? "tv" : "film"
                )
                .frame(width: 52, height: 74)

                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        Text(item.title)
                            .font(theme.bodyFont(14.5, weight: .semibold))
                            .foregroundStyle(theme.textPrimary)
                            .lineLimit(1)
                        if item.isSeries {
                            NeonStatusBadge(text: "剧集", color: theme.secondary)
                        } else if let rating = item.communityRating, rating > 0 {
                            NeonStatusBadge(text: String(format: "★ %.1f", rating), color: theme.tertiary)
                        }
                    }
                    Text(item.displaySubtitle.isEmpty ? item.itemType : item.displaySubtitle)
                        .font(theme.captionFont(12))
                        .foregroundStyle(theme.textSecondary)
                        .lineLimit(1)
                    if !item.overview.isEmpty {
                        Text(item.overview)
                            .font(theme.captionFont(11.5))
                            .foregroundStyle(theme.textMuted)
                            .lineLimit(2)
                    }
                }
                Spacer(minLength: 4)
                Image(systemName: item.isSeries ? "chevron.right" : "play.circle.fill")
                    .font(.system(size: item.isSeries ? 13 : 24))
                    .foregroundStyle(item.isSeries ? theme.textMuted : theme.accent)
            }
            .neonCard(padding: 10)
        }
        .buttonStyle(.plain)
    }

    // MARK: - Series Detail View

    private func seriesDetailView(_ series: JellyfinVideoItem) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            Button {
                store.closeSeries()
            } label: {
                Label("返回影视列表", systemImage: "chevron.left")
            }
            .buttonStyle(NeonSecondaryButtonStyle(compact: true))

            // Hero header
            ZStack(alignment: .bottomLeading) {
                AsyncArtworkImage(
                    urlString: series.backdropUrl ?? series.imageUrl,
                    authHeader: series.authHeader,
                    cornerRadius: theme.cardCorner,
                    placeholderIcon: "tv"
                )
                .frame(height: isRegular ? 220 : 170)

                LinearGradient(
                    colors: [.clear, Color.black.opacity(0.84)],
                    startPoint: .top,
                    endPoint: .bottom
                )
                .clipShape(RoundedRectangle(cornerRadius: theme.cardCorner, style: .continuous))

                VStack(alignment: .leading, spacing: 4) {
                    Text(series.title)
                        .font(theme.headlineFont(20, weight: .bold))
                        .foregroundStyle(.white)
                    if !series.displaySubtitle.isEmpty {
                        Text(series.displaySubtitle)
                            .font(theme.captionFont(12))
                            .foregroundStyle(.white.opacity(0.82))
                    }
                }
                .padding(14)
            }

            if !series.overview.isEmpty {
                Text(series.overview)
                    .font(theme.bodyFont(13))
                    .foregroundStyle(theme.textSecondary)
                    .lineLimit(4)
                    .neonCard(padding: 12)
            }

            // Season selector chips
            if !store.videoHub.seriesSeasons.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        NeonPillChip(
                            title: "全部季",
                            isSelected: store.videoHub.selectedSeasonId == nil
                        ) {
                            store.selectSeason(id: nil)
                        }
                        ForEach(store.videoHub.seriesSeasons) { season in
                            NeonPillChip(
                                title: season.title,
                                isSelected: store.videoHub.selectedSeasonId == season.id
                            ) {
                                store.selectSeason(id: season.id)
                            }
                        }
                    }
                }
            }

            // Episode list
            NeonSectionHeader(
                title: "剧集选集",
                subtitle: "共 \(store.videoHub.seasonEpisodes.count) 集",
                icon: "list.number"
            )

            if store.videoHub.isLoadingEpisodes {
                ProgressView("正在加载剧集...").frame(maxWidth: .infinity).padding(.vertical, 24)
            } else {
                let episodePlaylist = store.videoHub.seasonEpisodes.map { ep in
                    UnifiedVideoItem(
                        mediaKey: "jellyfin:\(ep.id)",
                        sourceType: .JELLYFIN,
                        title: ep.title,
                        subtitle: ep.displaySubtitle,
                        streamUrl: ep.streamUrl,
                        authHeader: ep.authHeader,
                        artworkUrl: ep.backdropUrl ?? ep.imageUrl,
                        durationMs: ep.durationMs,
                        jellyfinItemId: ep.id
                    )
                }

                LazyVStack(spacing: 10) {
                    ForEach(Array(store.videoHub.seasonEpisodes.enumerated()), id: \.element.id) { idx, ep in
                        HStack(spacing: 12) {
                            AsyncArtworkImage(
                                urlString: ep.imageUrl ?? ep.backdropUrl,
                                authHeader: ep.authHeader,
                                cornerRadius: 10,
                                placeholderIcon: "play.rectangle"
                            )
                            .frame(width: 112, height: 64)

                            VStack(alignment: .leading, spacing: 4) {
                                Text(ep.episodeNumber.map { "第 \($0) 集 · \(ep.title)" } ?? ep.title)
                                    .font(theme.bodyFont(14, weight: .semibold))
                                    .foregroundStyle(theme.textPrimary)
                                    .lineLimit(1)
                                Text(ep.displaySubtitle)
                                    .font(theme.captionFont(11.5))
                                    .foregroundStyle(theme.textSecondary)
                                    .lineLimit(1)
                                if ep.playbackPositionMs > 0 && ep.durationMs > 0 {
                                    Text("已观看 \(MediaFileParser.formatDurationMs(ep.playbackPositionMs)) / \(MediaFileParser.formatDurationMs(ep.durationMs))")
                                        .font(theme.captionFont(11, weight: .medium))
                                        .foregroundStyle(theme.accent)
                                }
                            }

                            Spacer(minLength: 4)

                            Button {
                                store.playVideo(episodePlaylist[idx], playlist: episodePlaylist)
                                store.isFullscreen = true
                            } label: {
                                Image(systemName: "play.fill")
                                    .font(.system(size: 13, weight: .bold))
                            }
                            .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                        }
                        .neonCard(padding: 10)
                    }
                }
            }
        }
    }

    // MARK: - OpenList / WebDAV Videos

    @ViewBuilder
    private var openListContent: some View {
        if store.servers.isEmpty {
            NeonEmptyStateView(
                icon: "externaldrive.badge.plus",
                title: "尚未添加 OpenList / WebDAV 网盘",
                message: "前往「设置 → OpenList / WebDAV 服务器」添加一个媒体源即可在线观影、点歌与离线缓存。",
                actionTitle: "去添加服务器"
            ) {
                store.selectedTab = .SETTINGS
            }
        } else {
            // Active server switcher + breadcrumb
            HStack(spacing: 8) {
                Menu {
                    ForEach(store.servers) { server in
                        Button {
                            store.selectServer(id: server.id)
                        } label: {
                            HStack {
                                Text(server.name.isEmpty ? server.baseUrl : server.name)
                                if server.id == store.activeServer?.id {
                                    Image(systemName: "checkmark")
                                }
                            }
                        }
                    }
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "server.rack")
                            .foregroundStyle(theme.secondary)
                        Text(store.activeServer?.name.isEmpty == false ? store.activeServer!.name : (store.activeServer?.baseUrl ?? "选择服务器"))
                            .font(theme.bodyFont(13.5, weight: .semibold))
                            .foregroundStyle(theme.textPrimary)
                            .lineLimit(1)
                        Image(systemName: "chevron.down")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundStyle(theme.textMuted)
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(theme.surfaceElevated))
                    .overlay(RoundedRectangle(cornerRadius: 10, style: .continuous).stroke(theme.border, lineWidth: theme.borderWidth))
                }

                Spacer()

                if store.discover.currentBrowsePath != "/" && store.discover.isBrowseMode {
                    Button {
                        store.browseParentDirectory()
                    } label: {
                        Label("上级目录", systemImage: "arrow.up.left")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                }

                Button {
                    store.browseDirectory(store.discover.currentBrowsePath)
                } label: {
                    Image(systemName: "arrow.clockwise")
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
            }

            // Breadcrumb bar
            if store.discover.isBrowseMode {
                breadcrumbBar
            }

            // Search bar
            HStack(spacing: 8) {
                NeonSearchField(
                    text: $openListSearch,
                    placeholder: "搜索网盘视频 / MV 名称...",
                    onSubmit: { store.searchSongs(openListSearch) },
                    onClear: { store.browseDirectory() }
                )
                Button("搜索") {
                    if openListSearch.trimmed.isEmpty {
                        store.browseDirectory()
                    } else {
                        store.searchSongs(openListSearch)
                    }
                }
                .buttonStyle(NeonPrimaryButtonStyle(compact: true))
            }

            if let err = store.discover.error, !err.isEmpty {
                Text(err)
                    .font(theme.captionFont(12.5))
                    .foregroundStyle(theme.error)
                    .neonCard(padding: 12)
            }

            if store.discover.isLoading {
                ProgressView("正在读取网盘目录...")
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 32)
            } else if store.discover.items.isEmpty {
                NeonEmptyStateView(icon: "folder", title: "目录为空", message: "当前路径下暂无文件或未命中关键词。")
            } else if store.settings.videoGridLayout {
                let minW: CGFloat = isRegular ? 220 : 162
                LazyVGrid(columns: [GridItem(.adaptive(minimum: minW), spacing: 12)], spacing: 12) {
                    ForEach(store.discover.items) { item in
                        openListGridCard(item)
                    }
                }
            } else {
                LazyVStack(spacing: 8) {
                    ForEach(store.discover.items) { item in
                        openListRow(item)
                    }
                }
            }
        }
    }

    private var breadcrumbBar: some View {
        let rawPath = store.discover.currentBrowsePath
        let segments = rawPath.split(separator: "/").map(String.init)
        return ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 4) {
                Button {
                    store.browseDirectory("/")
                } label: {
                    Label("根目录", systemImage: "house.fill")
                        .font(theme.captionFont(12, weight: .semibold))
                        .foregroundStyle(segments.isEmpty ? theme.accent : theme.textSecondary)
                }
                .buttonStyle(.plain)

                ForEach(Array(segments.enumerated()), id: \.offset) { idx, seg in
                    Image(systemName: "chevron.right")
                        .font(.system(size: 10))
                        .foregroundStyle(theme.textMuted)
                    let targetPath = "/" + segments.prefix(idx + 1).joined(separator: "/")
                    Button(seg) {
                        store.browseDirectory(targetPath)
                    }
                    .font(theme.captionFont(12, weight: idx == segments.count - 1 ? .bold : .medium))
                    .foregroundStyle(idx == segments.count - 1 ? theme.accent : theme.textSecondary)
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 7)
            .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(theme.surfaceElevated))
        }
    }

    private func openListRow(_ item: RemoteMediaItem) -> some View {
        let isCached = store.cachedSongs.contains {
            $0.serverId == item.serverId && $0.remotePath == item.remotePath && $0.downloadStatus == "COMPLETED"
        }
        return HStack(spacing: 12) {
            Image(systemName: item.isDirectory ? "folder.fill" : (item.isVideo ? "film.fill" : "doc.text"))
                .font(.system(size: 18, weight: .medium))
                .foregroundStyle(item.isDirectory ? theme.tertiary : (item.isVideo ? theme.accent : theme.textMuted))
                .frame(width: 40, height: 40)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(item.isDirectory ? theme.tertiarySoft : (item.isVideo ? theme.accentSoft : theme.surfaceElevated))
                )

            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Text(item.isDirectory ? item.name : item.title)
                        .font(theme.bodyFont(14, weight: .semibold))
                        .foregroundStyle(theme.textPrimary)
                        .lineLimit(1)
                    if isCached {
                        NeonStatusBadge(text: "已缓存", color: theme.success)
                    }
                }
                Text(item.isDirectory ? item.remotePath : "\(item.artist) · \(MediaFileParser.formatFileSize(item.sizeBytes))")
                    .font(theme.captionFont(11.5))
                    .foregroundStyle(theme.textSecondary)
                    .lineLimit(1)
            }

            Spacer(minLength: 4)

            if item.isDirectory {
                Image(systemName: "chevron.right")
                    .foregroundStyle(theme.textMuted)
            } else if item.isVideo {
                HStack(spacing: 6) {
                    Button("播放") {
                        store.playRemoteVideo(item)
                        store.isFullscreen = true
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))

                    Menu {
                        Button {
                            orderingRemoteItem = item
                        } label: {
                            Label("KTV 点歌（指定歌手）", systemImage: "mic.fill")
                        }
                        Button {
                            store.enqueueSong(item, pinToTop: true)
                            store.toastMessage = "已顶歌《\(item.title)》"
                        } label: {
                            Label("KTV 置顶插播", systemImage: "arrow.up.to.line")
                        }
                        Button {
                            store.downloadSong(item)
                            store.toastMessage = "已加入离线缓存队列"
                        } label: {
                            Label("离线缓存到本地", systemImage: "arrow.down.circle")
                        }
                    } label: {
                        Image(systemName: "ellipsis.circle")
                            .font(.system(size: 18))
                            .foregroundStyle(theme.textSecondary)
                            .frame(width: 32, height: 32)
                    }
                }
            }
        }
        .neonCard(padding: 10)
        .contentShape(Rectangle())
        .onTapGesture {
            if item.isDirectory {
                store.browseDirectory(item.remotePath)
            } else if item.isVideo {
                store.playRemoteVideo(item)
                store.isFullscreen = true
            }
        }
    }

    private func openListGridCard(_ item: RemoteMediaItem) -> some View {
        let isCached = store.cachedSongs.contains {
            $0.serverId == item.serverId && $0.remotePath == item.remotePath && $0.downloadStatus == "COMPLETED"
        }
        return VStack(alignment: .leading, spacing: 8) {
            ZStack {
                RoundedRectangle(cornerRadius: max(8, theme.cardCorner - 2), style: .continuous)
                    .fill(item.isDirectory ? theme.tertiarySoft : theme.accentSoft)
                Image(systemName: item.isDirectory ? "folder.fill" : (item.isVideo ? "play.rectangle.fill" : "doc.text"))
                    .font(.system(size: 30, weight: .semibold))
                    .foregroundStyle(item.isDirectory ? theme.tertiary : (item.isVideo ? theme.accent : theme.textMuted))
            }
            .aspectRatio(16.0 / 9.0, contentMode: .fit)
            .overlay(alignment: .topTrailing) {
                if isCached {
                    NeonStatusBadge(text: "已缓存", color: theme.success)
                        .padding(6)
                }
            }

            Text(item.isDirectory ? item.name : item.title)
                .font(theme.bodyFont(13.5, weight: .semibold))
                .foregroundStyle(theme.textPrimary)
                .lineLimit(1)

            Text(item.isDirectory ? "文件夹" : "\(item.artist) · \(MediaFileParser.formatFileSize(item.sizeBytes))")
                .font(theme.captionFont(11))
                .foregroundStyle(theme.textSecondary)
                .lineLimit(1)
        }
        .neonCard(padding: 9)
        .contentShape(Rectangle())
        .onTapGesture {
            if item.isDirectory {
                store.browseDirectory(item.remotePath)
            } else if item.isVideo {
                store.playRemoteVideo(item)
                store.isFullscreen = true
            }
        }
    }

    // MARK: - Local Videos

    @ViewBuilder
    private var localVideosContent: some View {
        HStack(spacing: 10) {
            Button {
                showingVideoPicker = true
            } label: {
                Label("导入视频", systemImage: "plus.rectangle.on.folder")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(NeonPrimaryButtonStyle())

            Button {
                showingFolderPicker = true
            } label: {
                Label("导入文件夹", systemImage: "folder.badge.plus")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(NeonSecondaryButtonStyle())
        }

        NeonSearchField(
            text: $localSearch,
            placeholder: "搜索本地已导入视频或文件夹...",
            onSubmit: { store.setLocalSearch(localSearch) },
            onClear: { store.setLocalSearch("") }
        )
        .onChange(of: localSearch) { newVal in
            store.setLocalSearch(newVal)
        }

        if store.filteredLocalVideos.isEmpty {
            NeonEmptyStateView(
                icon: "film.stack",
                title: "还没有本地视频",
                message: "点击上方「导入视频」或「导入文件夹」，从 iPhone / iPad「文件」App、外接 U 盘或 iCloud Drive 直接零拷贝加载播放。"
            )
        } else if store.settings.videoGridLayout {
            let minW: CGFloat = isRegular ? 220 : 162
            LazyVGrid(columns: [GridItem(.adaptive(minimum: minW), spacing: 12)], spacing: 12) {
                ForEach(store.filteredLocalVideos) { video in
                    VStack(alignment: .leading, spacing: 8) {
                        ZStack {
                            RoundedRectangle(cornerRadius: max(8, theme.cardCorner - 2), style: .continuous)
                                .fill(theme.accentSoft)
                            Image(systemName: "play.circle.fill")
                                .font(.system(size: 32))
                                .foregroundStyle(theme.accent)
                        }
                        .aspectRatio(16.0 / 9.0, contentMode: .fit)

                        Text(video.title)
                            .font(theme.bodyFont(13.5, weight: .semibold))
                            .foregroundStyle(theme.textPrimary)
                            .lineLimit(1)

                        Text("\(video.folderName)\(video.durationMs > 0 ? " · \(MediaFileParser.formatDurationMs(video.durationMs))" : "")")
                            .font(theme.captionFont(11))
                            .foregroundStyle(theme.textSecondary)
                            .lineLimit(1)
                    }
                    .neonCard(padding: 9)
                    .contentShape(Rectangle())
                    .onTapGesture {
                        store.playLocalVideo(video)
                        store.isFullscreen = true
                    }
                    .contextMenu {
                        Button { subtitleTargetVideo = video } label: { Label("挂载外挂字幕", systemImage: "captions.bubble") }
                        Button(role: .destructive) { deleteTargetVideo = video } label: { Label("从列表移除", systemImage: "trash") }
                    }
                }
            }
        } else {
            LazyVStack(spacing: 10) {
                ForEach(store.filteredLocalVideos) { video in
                    HStack(spacing: 12) {
                        Image(systemName: "play.rectangle.fill")
                            .font(.system(size: 20))
                            .foregroundStyle(theme.accent)
                            .frame(width: 44, height: 44)
                            .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(theme.accentSoft))

                        VStack(alignment: .leading, spacing: 3) {
                            Text(video.title)
                                .font(theme.bodyFont(14, weight: .semibold))
                                .foregroundStyle(theme.textPrimary)
                                .lineLimit(1)
                            HStack(spacing: 6) {
                                Text(video.folderName)
                                if video.durationMs > 0 {
                                    Text("· \(MediaFileParser.formatDurationMs(video.durationMs))")
                                }
                                if video.sizeBytes > 0 {
                                    Text("· \(MediaFileParser.formatFileSize(video.sizeBytes))")
                                }
                            }
                            .font(theme.captionFont(11.5))
                            .foregroundStyle(theme.textSecondary)
                            .lineLimit(1)
                        }

                        Spacer(minLength: 4)

                        Button("播放") {
                            store.playLocalVideo(video)
                            store.isFullscreen = true
                        }
                        .buttonStyle(NeonPrimaryButtonStyle(compact: true))

                        Menu {
                            Button {
                                subtitleTargetVideo = video
                            } label: {
                                Label("挂载外挂字幕", systemImage: "captions.bubble")
                            }
                            Button(role: .destructive) {
                                deleteTargetVideo = video
                            } label: {
                                Label("从列表移除", systemImage: "trash")
                            }
                        } label: {
                            Image(systemName: "ellipsis.circle")
                                .font(.system(size: 18))
                                .foregroundStyle(theme.textSecondary)
                                .frame(width: 32, height: 32)
                        }
                    }
                    .neonCard(padding: 10)
                }
            }
        }
    }
}
