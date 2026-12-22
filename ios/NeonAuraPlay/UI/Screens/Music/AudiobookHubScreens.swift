import SwiftUI
import NeonAuraCore

// MARK: - Podcast Catalog Screen (v1.0.14 / v1.0.15)

struct PodcastCatalogScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @State private var selectedSubGenre: String? = nil
    @State private var isGridView = true

    private var isRegular: Bool { horizontalSizeClass == .regular }

    private var allPodcasts: [JellyfinAlbum] {
        let source = store.music.albums.isEmpty ? store.music.latestAlbums : store.music.albums
        return source.filter(\.isPodcast)
    }

    private var availableSubGenres: [String] {
        var set: Set<String> = []
        for pod in allPodcasts {
            for g in pod.podcastSubGenres { set.insert(g) }
        }
        return set.sorted()
    }

    private var filteredPodcasts: [JellyfinAlbum] {
        guard let selectedSubGenre else { return allPodcasts }
        return allPodcasts.filter { $0.podcastSubGenres.contains(selectedSubGenre) }
    }

    private var unreadByAlbumId: [String: Int] {
        guard store.settings.chartBridgeConfig.isConfigured else { return [:] }
        return store.subscriptionHub.unreadCountByAlbumId
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack(alignment: .center, spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("播客频道")
                            .font(theme.headlineFont(20, weight: .bold))
                            .foregroundStyle(theme.textPrimary)
                        Text("共 \(filteredPodcasts.count) 档播客 · 默认按最新更新倒序排列")
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.textSecondary)
                    }
                    Spacer()

                    Button {
                        withAnimation(.easeInOut(duration: 0.18)) { isGridView.toggle() }
                    } label: {
                        Image(systemName: isGridView ? "list.bullet" : "square.grid.2x2")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(theme.textPrimary)
                            .frame(width: 34, height: 34)
                            .background(Circle().fill(theme.surfaceElevated))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(isGridView ? "切换列表视图" : "切换网格视图")
                }

                // Rounded-capsule sub-genre filter bar (left-aligned, never clipped — v1.0.15)
                if !availableSubGenres.isEmpty {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            podcastFilterChip(title: "全部", isSelected: selectedSubGenre == nil) {
                                selectedSubGenre = nil
                            }
                            ForEach(availableSubGenres, id: \.self) { genre in
                                podcastFilterChip(title: genre, isSelected: selectedSubGenre == genre) {
                                    selectedSubGenre = (selectedSubGenre == genre) ? nil : genre
                                }
                            }
                        }
                        .padding(.vertical, 2)
                    }
                }

                if store.music.isLoading && allPodcasts.isEmpty {
                    ProgressView("正在加载播客频道...")
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 48)
                } else if filteredPodcasts.isEmpty {
                    NeonEmptyStateView(
                        icon: "dot.radiowaves.left.and.right",
                        title: selectedSubGenre == nil ? "暂无播客频道" : "该分类下暂无播客",
                        message: selectedSubGenre == nil
                            ? "在 Jellyfin 中为播客专辑添加「podcast」标签或「播客」流派后，会自动归类到此页面。"
                            : "点击「全部」查看全部播客节目。"
                    )
                } else if isGridView {
                    let minW: CGFloat = isRegular ? 168 : 148
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: minW), spacing: 12)], spacing: 14) {
                        ForEach(filteredPodcasts) { pod in
                            podcastGridCard(pod)
                        }
                    }
                } else {
                    LazyVStack(spacing: 8) {
                        ForEach(filteredPodcasts) { pod in
                            podcastListRow(pod)
                        }
                    }
                }

                if store.music.hasMoreAlbums {
                    Button {
                        store.loadMoreAlbums()
                    } label: {
                        HStack(spacing: 8) {
                            if store.music.isLoadingMoreAlbums { ProgressView() }
                            Text(store.music.isLoadingMoreAlbums ? "正在加载更多..." : "加载更多节目")
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(NeonSecondaryButtonStyle())
                    .disabled(store.music.isLoadingMoreAlbums)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 12)
            .padding(.bottom, 120)
        }
        .onChange(of: store.music.selectedLibraryId) { _ in
            selectedSubGenre = nil
        }
    }

    private func podcastFilterChip(title: String, isSelected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(theme.labelFont(12.5, weight: isSelected ? .bold : .medium))
                .foregroundStyle(isSelected ? theme.onAccent : theme.textPrimary)
                .lineLimit(1)
                .fixedSize(horizontal: true, vertical: false)
                .padding(.horizontal, 13)
                .padding(.vertical, 7)
                .background(Capsule().fill(isSelected ? theme.accent : theme.surfaceElevated))
                .overlay(Capsule().stroke(isSelected ? Color.clear : theme.border.opacity(0.6), lineWidth: 0.7))
        }
        .buttonStyle(.plain)
    }

    private func podcastGridCard(_ pod: JellyfinAlbum) -> some View {
        let unreadCount = unreadByAlbumId[pod.id] ?? 0
        return Button {
            store.openAudiobookDetail(pod)
        } label: {
            VStack(alignment: .leading, spacing: 6) {
                ZStack(alignment: .topTrailing) {
                    AsyncArtworkImage(
                        urlString: pod.imageUrl,
                        cornerRadius: theme.cardCorner - 2,
                        placeholderIcon: "dot.radiowaves.left.and.right"
                    )
                    .aspectRatio(1, contentMode: .fit)

                    if unreadCount > 0 {
                        Text(unreadCount > 1 ? "+\(min(unreadCount, 99))" : "更新")
                            .font(.system(size: 10, weight: .bold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2)
                            .background(Capsule().fill(theme.error))
                            .padding(6)
                    }
                }

                Text(pod.name)
                    .font(theme.bodyFont(13.5, weight: .semibold))
                    .foregroundStyle(theme.textPrimary)
                    .lineLimit(1)

                HStack(spacing: 4) {
                    if let firstGenre = pod.podcastSubGenres.first {
                        Text(firstGenre)
                            .font(theme.captionFont(10.5, weight: .semibold))
                            .foregroundStyle(theme.accent)
                            .lineLimit(1)
                        Text("·")
                            .foregroundStyle(theme.textMuted)
                    }
                    Text(pod.songCount > 0 ? "\(pod.songCount) 集" : (pod.artist.isEmpty ? "播客" : pod.artist))
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                        .lineLimit(1)
                }
            }
        }
        .buttonStyle(.plain)
    }

    private func podcastListRow(_ pod: JellyfinAlbum) -> some View {
        let unreadCount = unreadByAlbumId[pod.id] ?? 0
        return Button {
            store.openAudiobookDetail(pod)
        } label: {
            HStack(spacing: 12) {
                AsyncArtworkImage(
                    urlString: pod.imageUrl,
                    cornerRadius: 10,
                    placeholderIcon: "dot.radiowaves.left.and.right"
                )
                .frame(width: 56, height: 56)

                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        Text(pod.name)
                            .font(theme.bodyFont(14.5, weight: .semibold))
                            .foregroundStyle(theme.textPrimary)
                            .lineLimit(1)
                        if unreadCount > 0 {
                            NeonStatusBadge(text: unreadCount > 1 ? "\(unreadCount) 集更新" : "有更新", color: theme.error)
                        }
                    }
                    HStack(spacing: 6) {
                        if !pod.artist.isEmpty {
                            Text(pod.artist)
                        }
                        if pod.songCount > 0 {
                            Text("· \(pod.songCount) 集")
                        }
                    }
                    .font(theme.captionFont(12))
                    .foregroundStyle(theme.textSecondary)
                    .lineLimit(1)

                    if !pod.podcastSubGenres.isEmpty {
                        HStack(spacing: 4) {
                            ForEach(pod.podcastSubGenres.prefix(3), id: \.self) { g in
                                NeonStatusBadge(text: g, color: theme.secondary)
                            }
                        }
                    }
                }
                Spacer(minLength: 4)
                Image(systemName: "chevron.right")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(theme.textMuted)
            }
            .neonCard(padding: 10)
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Audiobook Shelf Screen (v1.0.14 / v1.0.15)

struct AudiobookShelfScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @State private var isGridView = true
    private var isRegular: Bool { horizontalSizeClass == .regular }

    private var audiobooks: [JellyfinAlbum] {
        let source = store.music.albums.isEmpty ? store.music.latestAlbums : store.music.albums
        return source.filter { !$0.isPodcast }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack(alignment: .center, spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("有声书架")
                            .font(theme.headlineFont(20, weight: .bold))
                            .foregroundStyle(theme.textPrimary)
                        Text("共 \(audiobooks.count) 部有声书 · 点击进入章节选集")
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.textSecondary)
                    }
                    Spacer()

                    Button {
                        withAnimation(.easeInOut(duration: 0.18)) { isGridView.toggle() }
                    } label: {
                        Image(systemName: isGridView ? "list.bullet" : "square.grid.2x2")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(theme.textPrimary)
                            .frame(width: 34, height: 34)
                            .background(Circle().fill(theme.surfaceElevated))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(isGridView ? "切换列表视图" : "切换网格视图")
                }

                if store.music.isLoading && audiobooks.isEmpty {
                    ProgressView("正在加载有声书架...")
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 48)
                } else if audiobooks.isEmpty {
                    NeonEmptyStateView(
                        icon: "books.vertical",
                        title: "暂无有声书",
                        message: "请确认该 Jellyfin 媒体库已完成扫描或前往「播客」查看播客节目。"
                    )
                } else if isGridView {
                    let minW: CGFloat = isRegular ? 168 : 148
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: minW), spacing: 12)], spacing: 14) {
                        ForEach(audiobooks) { book in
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
                } else {
                    LazyVStack(spacing: 8) {
                        ForEach(audiobooks) { book in
                            Button {
                                store.openAudiobookDetail(book)
                            } label: {
                                HStack(spacing: 12) {
                                    AsyncArtworkImage(
                                        urlString: book.imageUrl,
                                        cornerRadius: 10,
                                        placeholderIcon: "book.closed.fill"
                                    )
                                    .frame(width: 56, height: 56)

                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(book.name)
                                            .font(theme.bodyFont(14.5, weight: .semibold))
                                            .foregroundStyle(theme.textPrimary)
                                            .lineLimit(1)
                                        HStack(spacing: 6) {
                                            if !book.artist.isEmpty { Text(book.artist) }
                                            if book.songCount > 0 { Text("· \(book.songCount) 集") }
                                        }
                                        .font(theme.captionFont(12))
                                        .foregroundStyle(theme.textSecondary)
                                        .lineLimit(1)
                                    }
                                    Spacer(minLength: 4)
                                    Image(systemName: "chevron.right")
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundStyle(theme.textMuted)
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
                            Text(store.music.isLoadingMoreAlbums ? "正在加载更多..." : "加载更多有声书")
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(NeonSecondaryButtonStyle())
                    .disabled(store.music.isLoadingMoreAlbums)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 12)
            .padding(.bottom, 120)
        }
    }
}
