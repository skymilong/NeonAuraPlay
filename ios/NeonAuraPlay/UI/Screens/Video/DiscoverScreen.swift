import SwiftUI
import NeonAuraCore

struct DiscoverScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    @State private var searchText = ""
    @State private var orderingItem: RemoteMediaItem? = nil

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                // Header with SubMode toggle
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("KTV 点歌台")
                            .font(theme.headlineFont(20, weight: .bold))
                            .foregroundStyle(theme.textPrimary)
                        Text(store.activeServer.map { "当前曲库: \($0.name.isEmpty ? $0.baseUrl : $0.name)" } ?? "尚未连接曲库服务器")
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.textSecondary)
                            .lineLimit(1)
                    }
                    Spacer()
                    VideoSubModeTogglePill()
                }

                // Inline KTV Stage preview (when not fullscreen)
                KtvStageSection()

                if store.servers.isEmpty {
                    NeonEmptyStateView(
                        icon: "music.mic.circle",
                        title: "未配置 KTV 曲库",
                        message: "前往「设置 → OpenList / WebDAV 服务器」添加曲库后，即可快速搜索、点歌、离线缓存与局域网扫码点歌。",
                        actionTitle: "配置曲库服务器"
                    ) {
                        store.selectedTab = .SETTINGS
                    }
                } else {
                    // Index status & Quick server switcher
                    indexStatusCard

                    // Search & Filters
                    HStack(spacing: 8) {
                        NeonSearchField(
                            text: $searchText,
                            placeholder: "输入歌名、歌手搜索 MV...",
                            onSubmit: { store.searchSongs(searchText) },
                            onClear: { store.browseDirectory() }
                        )
                        .onChange(of: searchText) { newVal in
                            if !newVal.trimmed.isEmpty {
                                store.searchSongs(newVal)
                            }
                        }

                        Button {
                            store.setOnlyCachedFilter(!store.discover.onlyCachedFilter)
                        } label: {
                            Image(systemName: store.discover.onlyCachedFilter ? "checkmark.circle.fill" : "arrow.down.circle")
                                .font(.system(size: 14, weight: .semibold))
                            Text("仅已缓存")
                                .font(theme.captionFont(12, weight: .semibold))
                        }
                        .buttonStyle(
                            NeonSecondaryButtonStyle(
                                compact: true,
                                tint: store.discover.onlyCachedFilter ? theme.success : theme.textSecondary
                            )
                        )
                    }

                    // Browse path bar when in browse mode
                    if store.discover.isBrowseMode {
                        HStack(spacing: 8) {
                            Image(systemName: "folder.fill")
                                .foregroundStyle(theme.tertiary)
                            Text(store.discover.currentBrowsePath)
                                .font(.system(size: 12.5, design: .monospaced))
                                .foregroundStyle(theme.textSecondary)
                                .lineLimit(1)
                            Spacer()
                            if store.discover.currentBrowsePath != "/" {
                                Button("返回上级") {
                                    store.browseParentDirectory()
                                }
                                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                            }
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(theme.surfaceElevated))
                    }

                    if let err = store.discover.error, !err.isEmpty {
                        Text(err)
                            .font(theme.captionFont(12.5))
                            .foregroundStyle(theme.error)
                            .neonCard(padding: 12)
                    }

                    if store.discover.isLoading {
                        ProgressView("正在检索曲库...")
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 28)
                    } else if store.visibleDiscoverItems.isEmpty {
                        NeonEmptyStateView(
                            icon: "magnifyingglass",
                            title: store.discover.onlyCachedFilter ? "暂无已缓存曲目" : "未找到歌曲",
                            message: store.discover.onlyCachedFilter
                                ? "关闭「仅已缓存」筛选可查看全部在线曲库。"
                                : "尝试更换关键词，或点击上方「重建曲库索引」扫描全部目录。"
                        )
                    } else {
                        LazyVStack(spacing: 8) {
                            ForEach(store.visibleDiscoverItems) { item in
                                discoverSongRow(item)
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
        .sheet(item: $orderingItem) { item in
            OrderSongDialog(item: item)
        }
        .onAppear {
            searchText = store.discover.searchQuery
            if store.discover.items.isEmpty && store.activeServer != nil {
                store.browseDirectory()
            }
        }
    }

    private var indexStatusCard: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Image(systemName: store.indexStatus.isIndexing ? "arrow.triangle.2.circlepath" : "cylinder.split.1x2.fill")
                        .foregroundStyle(theme.secondary)
                    Text(store.indexStatus.isIndexing ? "正在索引曲库..." : "曲库索引")
                        .font(theme.bodyFont(13.5, weight: .semibold))
                        .foregroundStyle(theme.textPrimary)
                }
                Text("已索引 \(store.indexStatus.indexedCount) 首 · 扫描 \(store.indexStatus.scannedDirs) 个目录\(store.indexStatus.message.map { " · \($0)" } ?? "")")
                    .font(theme.captionFont(11.5))
                    .foregroundStyle(theme.textSecondary)
                    .lineLimit(1)
            }
            Spacer()
            if store.indexStatus.isIndexing {
                ProgressView()
            } else {
                Button("扫描索引") {
                    store.startIndexing()
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.secondary))
            }
        }
        .neonCard(padding: 12)
    }

    private func discoverSongRow(_ item: RemoteMediaItem) -> some View {
        let cached = store.cachedSongs.first { $0.serverId == item.serverId && $0.remotePath == item.remotePath }
        let isCompleted = cached?.downloadStatus == "COMPLETED"

        return HStack(spacing: 11) {
            Image(systemName: item.isDirectory ? "folder.fill" : "music.note.tv.fill")
                .font(.system(size: 18))
                .foregroundStyle(item.isDirectory ? theme.tertiary : theme.accent)
                .frame(width: 40, height: 40)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(item.isDirectory ? theme.tertiarySoft : theme.accentSoft)
                )

            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Text(item.isDirectory ? item.name : item.title)
                        .font(theme.bodyFont(14, weight: .semibold))
                        .foregroundStyle(theme.textPrimary)
                        .lineLimit(1)
                    if isCompleted {
                        NeonStatusBadge(text: "已离线", color: theme.success)
                    } else if cached?.downloadStatus == "DOWNLOADING" {
                        NeonStatusBadge(text: "\(cached?.downloadProgress ?? 0)%", color: theme.secondary)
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
                    Button("点歌") {
                        store.enqueueSong(item)
                        store.toastMessage = "已点歌《\(item.title)》"
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))

                    Menu {
                        Button {
                            orderingItem = item
                        } label: {
                            Label("指定点歌人 / 顶歌", systemImage: "person.badge.plus")
                        }
                        Button {
                            store.enqueueSong(item, pinToTop: true)
                            store.toastMessage = "已置顶《\(item.title)》"
                        } label: {
                            Label("立即顶歌", systemImage: "arrow.up.to.line")
                        }
                        Button {
                            store.playRemoteVideo(item)
                            store.isFullscreen = true
                        } label: {
                            Label("直接串流播放", systemImage: "play.circle")
                        }
                        Button {
                            store.downloadSong(item)
                            store.toastMessage = "已加入离线缓存"
                        } label: {
                            Label("离线缓存到本地", systemImage: "arrow.down.circle")
                        }
                        Button {
                            store.addPersonalPlaylist(
                                title: item.title,
                                artist: item.artist,
                                remotePath: item.remotePath,
                                serverId: item.serverId
                            )
                            store.toastMessage = "已加入个人常唱歌单"
                        } label: {
                            Label("收藏到个人歌单", systemImage: "heart")
                        }
                    } label: {
                        Image(systemName: "ellipsis.circle")
                            .font(.system(size: 18))
                            .foregroundStyle(theme.textSecondary)
                            .frame(width: 30, height: 30)
                    }
                }
            }
        }
        .neonCard(padding: 10)
        .contentShape(Rectangle())
        .onTapGesture {
            if item.isDirectory {
                store.browseDirectory(item.remotePath)
            }
        }
    }
}
