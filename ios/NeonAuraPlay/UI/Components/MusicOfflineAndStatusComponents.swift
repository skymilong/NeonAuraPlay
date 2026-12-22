import SwiftUI
import NeonAuraCore

/// Compact Home connectivity & unified refresh strip (`v1.0.13`):
/// displays live Jellyfin connection status (`已连接` / `正在刷新同步...` / `离线缓存模式`),
/// offline playable track count, last sync time, and a one-tap Refresh/Reconnect button.
struct HomeConnectionStatusBar: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    private var status: HomeConnectionStatus { store.music.connectionStatus }

    private var dotColor: Color {
        switch status {
        case .ONLINE: return theme.success
        case .SYNCING: return theme.secondary
        case .OFFLINE: return theme.tertiary
        case .IDLE: return theme.textMuted
        }
    }

    private var lastSyncLabel: String? {
        guard store.music.lastSyncAtMs > 0 else { return nil }
        let date = Date(timeIntervalSince1970: TimeInterval(store.music.lastSyncAtMs) / 1000.0)
        let fmt = DateFormatter()
        fmt.dateFormat = "HH:mm"
        return "同步于 \(fmt.string(from: date))"
    }

    var body: some View {
        HStack(spacing: 10) {
            HStack(spacing: 6) {
                Circle()
                    .fill(dotColor)
                    .frame(width: 8, height: 8)
                Text(status.shortLabel)
                    .font(theme.captionFont(12, weight: .bold))
                    .foregroundStyle(theme.textPrimary)
                    .lineLimit(1)
            }

            if store.musicCache.playableCount > 0 {
                NeonStatusBadge(
                    text: "离线可播 \(store.musicCache.playableCount) 首",
                    color: store.music.isOfflineFallback ? theme.tertiary : theme.accent
                )
            }

            if let syncText = lastSyncLabel {
                Text(syncText)
                    .font(theme.captionFont(11))
                    .foregroundStyle(theme.textMuted)
                    .lineLimit(1)
            }

            Spacer(minLength: 4)

            Button {
                store.refreshHomeAll()
            } label: {
                if status == .SYNCING || store.music.isLoading {
                    ProgressView().scaleEffect(0.72)
                } else {
                    Label(status == .OFFLINE ? "重连" : "刷新", systemImage: "arrow.clockwise")
                }
            }
            .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: status == .OFFLINE ? theme.tertiary : theme.accent))
            .disabled(status == .SYNCING || store.music.isLoading)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(
            RoundedRectangle(cornerRadius: theme.cardCorner, style: .continuous)
                .fill(theme.surfaceElevated.opacity(0.75))
        )
        .overlay(
            RoundedRectangle(cornerRadius: theme.cardCorner, style: .continuous)
                .stroke(
                    status == .OFFLINE ? theme.tertiary.opacity(0.55) : theme.border.opacity(0.55),
                    lineWidth: max(0.6, theme.borderWidth)
                )
        )
    }
}

/// Settings card for local audio stream cache & lightweight offline metadata/lyrics cache (`v1.0.13`).
struct SettingsMusicCacheCard: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    @State private var showingCachedTracks = false
    @State private var showingClearAlert = false

    private let limitOptionsMb: [Int] = [512, 1024, 2048, 5120]

    private var cache: MusicCacheUiState { store.musicCache }

    private func formatBytes(_ bytes: Int64) -> String {
        ByteCountFormatter.string(fromByteCount: max(0, bytes), countStyle: .file)
    }

    private func formatLimit(_ mb: Int) -> String {
        mb >= 1024 ? "\(mb / 1024) GB" : "\(mb) MB"
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            NeonSectionHeader(
                title: "本地音频与离线元数据缓存",
                subtitle: "边播边存 · 断网自动切离线缓存模式",
                icon: "internaldrive.fill"
            )

            // Breakdown & capacity bar
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text("音频缓存 \(formatBytes(cache.audioUsedBytes)) / \(formatBytes(cache.maxBytes))")
                        .font(theme.bodyFont(13, weight: .semibold))
                        .foregroundStyle(theme.textPrimary)
                    Spacer()
                    Text("已缓存 \(cache.playableCount) 首")
                        .font(theme.captionFont(12, weight: .bold))
                        .foregroundStyle(theme.accent)
                }

                GeometryReader { proxy in
                    ZStack(alignment: .leading) {
                        Capsule()
                            .fill(theme.surfaceElevated)
                            .frame(height: 6)
                        Capsule()
                            .fill(cache.usageRatio > 0.85 ? theme.tertiary : theme.accent)
                            .frame(width: max(4, proxy.size.width * CGFloat(cache.usageRatio)), height: 6)
                    }
                }
                .frame(height: 6)

                Text("元数据与歌词快照：\(formatBytes(cache.metadataUsedBytes))（自动按最近使用 LRU 淘汰旧音频）")
                    .font(theme.captionFont(11.5))
                    .foregroundStyle(theme.textSecondary)
            }

            // Capacity limit selector
            VStack(alignment: .leading, spacing: 6) {
                Text("音频缓存空间上限")
                    .font(theme.captionFont(12, weight: .semibold))
                    .foregroundStyle(theme.textSecondary)
                HStack(spacing: 8) {
                    ForEach(limitOptionsMb, id: \.self) { mb in
                        let selected = store.settings.audioCacheMaxMb == mb
                        Button {
                            store.updateAudioCacheMaxMb(mb)
                        } label: {
                            Text(formatLimit(mb))
                                .font(theme.captionFont(12, weight: selected ? .bold : .medium))
                                .foregroundStyle(selected ? theme.onAccent : theme.textPrimary)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 6)
                                .background(
                                    RoundedRectangle(cornerRadius: 8, style: .continuous)
                                        .fill(selected ? theme.accent : theme.surfaceElevated)
                                )
                        }
                        .buttonStyle(.plain)
                    }
                }
            }

            HStack(spacing: 10) {
                Button {
                    store.refreshMusicCacheStats()
                    showingCachedTracks = true
                } label: {
                    Label("管理已缓存曲目 (\(cache.playableCount))", systemImage: "music.note.list")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.accent))

                Button {
                    showingClearAlert = true
                } label: {
                    Label("清空缓存", systemImage: "trash")
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.error))
                .disabled(cache.totalUsedBytes == 0)
            }
        }
        .neonCard(padding: 14)
        .onAppear {
            store.refreshMusicCacheStats()
        }
        .sheet(isPresented: $showingCachedTracks) {
            OfflineCachedTracksSheet()
                .environment(\.neonTheme, theme)
        }
        .alert("清空音乐离线缓存？", isPresented: $showingClearAlert) {
            Button("取消", role: .cancel) {}
            Button("清空", role: .destructive) {
                store.clearAllMusicCache()
            }
        } message: {
            Text("将删除所有本地音频文件、歌词缓存与离线曲库快照（不影响 Jellyfin 服务器上的原文件）。")
        }
    }
}

struct OfflineCachedTracksSheet: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    private func formatBytes(_ bytes: Int64) -> String {
        ByteCountFormatter.string(fromByteCount: max(0, bytes), countStyle: .file)
    }

    var body: some View {
        NavigationStack {
            Group {
                if store.musicCache.cachedTracks.isEmpty {
                    NeonEmptyStateView(
                        icon: "internaldrive",
                        title: "暂无已缓存的本地音频",
                        message: "在线播放 Jellyfin 曲目时会自动在后台边播边存；断网时可离线秒播。"
                    )
                    .padding(16)
                } else {
                    ScrollView {
                        LazyVStack(spacing: 8) {
                            ForEach(store.musicCache.cachedTracks) { track in
                                HStack(spacing: 10) {
                                    AsyncArtworkImage(
                                        urlString: track.imageUrl,
                                        cornerRadius: 8,
                                        placeholderIcon: "music.note"
                                    )
                                    .frame(width: 44, height: 44)

                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(track.title)
                                            .font(theme.bodyFont(14, weight: .semibold))
                                            .foregroundStyle(theme.textPrimary)
                                            .lineLimit(1)
                                        HStack(spacing: 6) {
                                            Text(track.artist)
                                                .font(theme.captionFont(11.5))
                                                .foregroundStyle(theme.textSecondary)
                                                .lineLimit(1)
                                            if let sz = store.musicCache.perTrackBytes[track.id] {
                                                Text("· \(formatBytes(sz))")
                                                    .font(theme.captionFont(11))
                                                    .foregroundStyle(theme.textMuted)
                                            }
                                        }
                                    }

                                    Spacer(minLength: 4)

                                    Button {
                                        store.playCachedTrackOffline(track)
                                        dismiss()
                                    } label: {
                                        Image(systemName: "play.fill")
                                            .font(.system(size: 13, weight: .bold))
                                            .foregroundStyle(theme.onAccent)
                                            .frame(width: 32, height: 32)
                                            .background(Circle().fill(theme.accent))
                                    }
                                    .buttonStyle(.plain)
                                    .accessibilityLabel("离线播放")

                                    Button {
                                        store.removeCachedAudioTrack(track.id)
                                    } label: {
                                        Image(systemName: "trash")
                                            .font(.system(size: 13))
                                            .foregroundStyle(theme.error)
                                            .frame(width: 32, height: 32)
                                            .background(Circle().fill(theme.error.opacity(0.14)))
                                    }
                                    .buttonStyle(.plain)
                                    .accessibilityLabel("删除本地缓存")
                                }
                                .neonCard(padding: 10)
                            }
                        }
                        .padding(16)
                    }
                }
            }
            .neonAppBackground()
            .navigationTitle("已缓存曲目 (\(store.musicCache.playableCount))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { dismiss() }
                }
            }
        }
    }
}
