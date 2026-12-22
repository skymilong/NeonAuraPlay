import SwiftUI
import NeonAuraCore

/// Compact Audiobook Discover banner surfacing unread episode updates from subscribed albums (`v1.0.13`).
struct AudiobookUpdatesBanner: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    var body: some View {
        let unread = store.subscriptionHub.unreadCount
        if store.settings.chartBridgeConfig.isConfigured && unread > 0 {
            Button {
                store.openSubscriptionUpdatesSheet()
            } label: {
                HStack(spacing: 10) {
                    Image(systemName: "bell.badge.fill")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundStyle(theme.accent)

                    VStack(alignment: .leading, spacing: 2) {
                        Text("订阅的有声书有 \(unread) 集新更新")
                            .font(theme.bodyFont(13.5, weight: .bold))
                            .foregroundStyle(theme.textPrimary)
                        if let first = store.subscriptionHub.updates.first(where: \.isUnread) ?? store.subscriptionHub.updates.first {
                            Text("\(first.albumName.isEmpty ? "已订阅专辑" : first.albumName) · \(first.title)")
                                .font(theme.captionFont(11.5))
                                .foregroundStyle(theme.textSecondary)
                                .lineLimit(1)
                        }
                    }

                    Spacer()

                    Image(systemName: "chevron.right")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundStyle(theme.textMuted)
                }
                .neonCard(padding: 12)
            }
            .buttonStyle(.plain)
        }
    }
}

/// Interactive Audiobook Subscription Updates center sheet (`v1.0.13`):
/// shows recent 7-day updates from subscribed albums, one-tap play (auto-acks read),
/// jump to album detail, and "全部已读".
struct SubscriptionUpdatesSheet: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    private var hub: SubscriptionHubUiState { store.subscriptionHub }

    private func formatDuration(_ sec: Int) -> String {
        guard sec > 0 else { return "" }
        let m = sec / 60
        let s = sec % 60
        return String(format: "%d:%02d", m, s)
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    HStack(spacing: 8) {
                        NeonStatusBadge(text: "已订阅 \(hub.subscribedCount) 本", color: theme.accent)
                        if hub.unreadCount > 0 {
                            NeonStatusBadge(text: "未读 \(hub.unreadCount) 集", color: theme.tertiary)
                        }
                        Spacer()
                        if hub.unreadCount > 0 {
                            Button {
                                store.markAllSubscriptionUpdatesRead()
                            } label: {
                                Label("全部已读", systemImage: "checkmark.circle")
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.accent))
                            .disabled(hub.isSyncingAck)
                        }
                        Button {
                            store.loadSubscriptionsAndUpdates(force: true, silent: false)
                        } label: {
                            if hub.isLoading {
                                ProgressView().scaleEffect(0.75)
                            } else {
                                Image(systemName: "arrow.clockwise")
                            }
                        }
                        .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                        .disabled(hub.isLoading)
                    }

                    if let err = hub.error, !err.isEmpty {
                        Text(err)
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.error)
                            .neonCard(padding: 10)
                    }

                    if hub.isLoading && hub.updates.isEmpty {
                        ProgressView("正在同步最近 7 天更新...")
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 44)
                    } else if hub.updates.isEmpty {
                        NeonEmptyStateView(
                            icon: "bell.slash",
                            title: hub.subscribedCount == 0 ? "暂未订阅有声书专辑" : "近 7 天暂无新剧集更新",
                            message: hub.subscribedCount == 0
                                ? "在任意有声书详情页点击「订阅更新」后，有新章节入库时将在此自动提醒。"
                                : "已订阅 \(hub.subscribedCount) 本有声书，稍后回到前台会自动为您检查更新。"
                        )
                    } else {
                        LazyVStack(spacing: 10) {
                            ForEach(hub.updates) { item in
                                updateRow(item)
                            }
                        }
                    }
                }
                .padding(16)
            }
            .neonAppBackground()
            .navigationTitle("订阅更新提醒")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") {
                        store.closeSubscriptionUpdatesSheet()
                        dismiss()
                    }
                }
            }
        }
    }

    private func updateRow(_ item: SubscriptionUpdateItem) -> some View {
        let coverUrl = JellyfinApiClient.buildPrimaryImageUrl(
            config: store.settings.jellyfinConfig,
            itemId: item.albumId.trimmed.isEmpty ? item.itemId : item.albumId,
            imageTag: item.primaryImageTag,
            maxWidth: 320
        )

        return HStack(spacing: 10) {
            ZStack(alignment: .topLeading) {
                AsyncArtworkImage(
                    urlString: coverUrl,
                    cornerRadius: 8,
                    placeholderIcon: "book.closed.fill"
                )
                .frame(width: 48, height: 48)

                if item.isUnread {
                    Circle()
                        .fill(theme.accent)
                        .frame(width: 9, height: 9)
                        .overlay(Circle().stroke(theme.surface, lineWidth: 1.5))
                        .offset(x: -2, y: -2)
                }
            }

            VStack(alignment: .leading, spacing: 3) {
                Text(item.title)
                    .font(theme.bodyFont(14, weight: item.isUnread ? .bold : .semibold))
                    .foregroundStyle(theme.textPrimary)
                    .lineLimit(2)

                HStack(spacing: 6) {
                    if !item.albumName.trimmed.isEmpty {
                        Text(item.albumName)
                            .font(theme.captionFont(11.5, weight: .medium))
                            .foregroundStyle(theme.secondary)
                            .lineLimit(1)
                    }
                    let dur = formatDuration(item.durationSec)
                    if !dur.isEmpty {
                        Text("· \(dur)")
                            .font(theme.captionFont(11))
                            .foregroundStyle(theme.textMuted)
                    }
                    if !item.formattedDate.trimmed.isEmpty {
                        Text("· \(item.formattedDate)")
                            .font(theme.captionFont(11))
                            .foregroundStyle(theme.textMuted)
                    }
                }
            }

            Spacer(minLength: 4)

            if !item.albumId.trimmed.isEmpty {
                Button {
                    store.openSubscriptionUpdateAlbum(item)
                    dismiss()
                } label: {
                    Image(systemName: "book.pages")
                        .font(.system(size: 13.5))
                        .foregroundStyle(theme.textSecondary)
                        .frame(width: 32, height: 32)
                        .background(Circle().fill(theme.surfaceElevated))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("打开专辑")
            }

            Button {
                store.playSubscriptionUpdateItem(item)
                dismiss()
            } label: {
                Image(systemName: "play.fill")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundStyle(theme.onAccent)
                    .frame(width: 34, height: 34)
                    .background(Circle().fill(theme.accent))
            }
            .buttonStyle(.plain)
            .accessibilityLabel("播放新剧集")
        }
        .neonCard(padding: 10)
    }
}
