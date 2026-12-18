import SwiftUI
import NeonAuraCore

struct CacheScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    @State private var searchQuery = ""
    @State private var confirmClearAll = false

    private var activeDownloads: [CachedSongEntity] {
        store.cachedSongs.filter { ["QUEUED", "DOWNLOADING", "FAILED"].contains($0.downloadStatus) }
    }

    private var completedSongs: [CachedSongEntity] {
        let base = store.cachedSongs.filter { $0.downloadStatus == "COMPLETED" }
        guard !searchQuery.trimmed.isEmpty else { return base }
        return base.filter { ($0.title + " " + $0.artist + " " + $0.fileName).localizedCaseInsensitiveContains(searchQuery) }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                // Storage Summary Card
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        VStack(alignment: .leading, spacing: 3) {
                            Text("离线缓存管理")
                                .font(theme.headlineFont(20, weight: .bold))
                                .foregroundStyle(theme.textPrimary)
                            Text("已缓存 \(store.cachedSongs.filter { $0.downloadStatus == "COMPLETED" }.count) 首 · 占用 \(MediaFileParser.formatFileSize(store.cacheSizeBytes))")
                                .font(theme.captionFont(12.5))
                                .foregroundStyle(theme.textSecondary)
                        }
                        Spacer()
                        if !activeDownloads.isEmpty {
                            Button("取消下载") {
                                store.cancelAllDownloads()
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.tertiary))
                        }
                        if !store.cachedSongs.isEmpty {
                            Button("清空全部") {
                                confirmClearAll = true
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.error))
                        }
                    }

                    HStack(spacing: 10) {
                        NeonStatusBadge(
                            text: "进行中 \(activeDownloads.filter { $0.downloadStatus != "FAILED" }.count)",
                            color: theme.secondary,
                            icon: "arrow.down.circle.fill"
                        )
                        NeonStatusBadge(
                            text: "已完成 \(store.cachedSongs.filter { $0.downloadStatus == "COMPLETED" }.count)",
                            color: theme.success,
                            icon: "checkmark.circle.fill"
                        )
                        let failedCount = activeDownloads.filter { $0.downloadStatus == "FAILED" }.count
                        if failedCount > 0 {
                            NeonStatusBadge(
                                text: "失败 \(failedCount)",
                                color: theme.error,
                                icon: "exclamationmark.triangle.fill"
                            )
                        }
                    }
                }
                .neonCard()

                // Active / Failed Downloads
                if !activeDownloads.isEmpty {
                    NeonSectionHeader(title: "下载队列与任务", subtitle: "\(activeDownloads.count) 项", icon: "arrow.down.circle")
                    LazyVStack(spacing: 8) {
                        ForEach(activeDownloads) { song in
                            downloadTaskRow(song)
                        }
                    }
                }

                // Completed Offline Cache
                NeonSectionHeader(title: "已完成离线媒体", subtitle: "\(completedSongs.count) 项", icon: "internaldrive.fill")

                if !store.cachedSongs.filter({ $0.downloadStatus == "COMPLETED" }).isEmpty {
                    NeonSearchField(text: $searchQuery, placeholder: "筛选已缓存歌名 / 歌手...")
                }

                if completedSongs.isEmpty {
                    NeonEmptyStateView(
                        icon: "arrow.down.circle",
                        title: searchQuery.isEmpty ? "暂无离线缓存" : "没有匹配的缓存文件",
                        message: "在 KTV 点歌台点播或下载歌曲后，将保存在本机缓存目录，断网也可离线播放。"
                    )
                } else {
                    LazyVStack(spacing: 8) {
                        ForEach(completedSongs) { song in
                            completedSongRow(song)
                        }
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 10)
            .padding(.bottom, 120)
        }
        .background(theme.background.ignoresSafeArea())
        .alert("清空全部离线缓存", isPresented: $confirmClearAll) {
            Button("取消", role: .cancel) {}
            Button("确认清空", role: .destructive) {
                store.clearAllCache()
            }
        } message: {
            Text("将删除所有本地已下载的视频与字幕缓存文件，释放 \(MediaFileParser.formatFileSize(store.cacheSizeBytes)) 空间。")
        }
    }

    private func downloadTaskRow(_ song: CachedSongEntity) -> some View {
        let isFailed = song.downloadStatus == "FAILED"
        let speedText = formatSpeed(song.downloadSpeedBytesPerSec)

        return VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 10) {
                Image(systemName: isFailed ? "exclamationmark.triangle.fill" : "arrow.down.circle.fill")
                    .font(.system(size: 18))
                    .foregroundStyle(isFailed ? theme.error : theme.secondary)

                VStack(alignment: .leading, spacing: 2) {
                    Text(song.title)
                        .font(theme.bodyFont(14, weight: .semibold))
                        .foregroundStyle(theme.textPrimary)
                        .lineLimit(1)
                    HStack(spacing: 6) {
                        Text(song.artist)
                        Text("· \(song.downloadStatus == "DOWNLOADING" ? "下载中" : song.downloadStatus == "QUEUED" ? "排队中" : "下载失败")")
                        if song.downloadStatus == "DOWNLOADING" && !speedText.isEmpty {
                            Text("· \(speedText)")
                                .foregroundStyle(theme.secondary)
                        }
                    }
                    .font(theme.captionFont(11.5))
                    .foregroundStyle(theme.textSecondary)
                }

                Spacer()

                if isFailed {
                    Button {
                        store.retryDownload(song)
                    } label: {
                        Label("重试", systemImage: "arrow.clockwise")
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                } else {
                    Text("\(song.downloadProgress)%")
                        .font(.system(size: 12.5, weight: .bold, design: .monospaced))
                        .foregroundStyle(theme.accent)
                }

                Button {
                    store.deleteCache(songId: song.id)
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.system(size: 16))
                        .foregroundStyle(theme.textMuted)
                }
                .buttonStyle(.plain)
            }

            if !isFailed {
                ProgressView(value: Double(song.downloadProgress), total: 100)
                    .tint(theme.accent)
            }

            if let err = song.errorMessage, !err.isEmpty, isFailed {
                Text(err)
                    .font(theme.captionFont(11.5))
                    .foregroundStyle(theme.error)
                    .lineLimit(2)
            }
        }
        .neonCard(padding: 12)
    }

    private func completedSongRow(_ song: CachedSongEntity) -> some View {
        HStack(spacing: 10) {
            ZStack {
                RoundedRectangle(cornerRadius: 10, style: .continuous)
                    .fill(theme.accentSoft)
                Image(systemName: "film.fill")
                    .font(.system(size: 16))
                    .foregroundStyle(theme.accent)
            }
            .frame(width: 42, height: 42)

            VStack(alignment: .leading, spacing: 2) {
                Text(song.title)
                    .font(theme.bodyFont(14, weight: .semibold))
                    .foregroundStyle(theme.textPrimary)
                    .lineLimit(1)
                HStack(spacing: 6) {
                    Text(song.artist)
                    if song.sizeBytes > 0 {
                        Text("· \(MediaFileParser.formatFileSize(song.sizeBytes))")
                    }
                    if song.localSubtitlePath != nil {
                        Text("· 含字幕")
                            .foregroundStyle(theme.success)
                    }
                }
                .font(theme.captionFont(11.5))
                .foregroundStyle(theme.textSecondary)
                .lineLimit(1)
            }

            Spacer(minLength: 4)

            Button {
                store.playCachedSongOffline(song)
            } label: {
                Label("播放", systemImage: "play.fill")
            }
            .buttonStyle(NeonPrimaryButtonStyle(compact: true))

            if store.videoSubMode == .KTV {
                Button {
                    store.enqueueCachedSong(song)
                    store.toastMessage = "已点播《\(song.title)》"
                } label: {
                    Image(systemName: "plus.circle")
                        .font(.system(size: 16))
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                .accessibilityLabel("加入 KTV 队列")
            }

            Button {
                store.deleteCache(songId: song.id)
            } label: {
                Image(systemName: "trash")
                    .font(.system(size: 13))
                    .foregroundStyle(theme.error)
                    .frame(width: 30, height: 30)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("删除缓存")
        }
        .neonCard(padding: 10)
    }

    private func formatSpeed(_ bytesPerSec: Int64) -> String {
        guard bytesPerSec > 0 else { return "" }
        if bytesPerSec >= 1024 * 1024 {
            return String(format: "%.1f MB/s", Double(bytesPerSec) / 1024.0 / 1024.0)
        }
        return String(format: "%.0f KB/s", Double(bytesPerSec) / 1024.0)
    }
}
