import SwiftUI
import NeonAuraCore

struct MusicQueueScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    var onOpenTimerDialog: (() -> Void)? = nil
    @State private var confirmClear = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                // Header & Play Mode Selector
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("音乐播放队列")
                                .font(theme.headlineFont(20, weight: .bold))
                                .foregroundStyle(theme.textPrimary)
                            Text("共 \(store.music.queue.count) 首曲目")
                                .font(theme.captionFont(12))
                                .foregroundStyle(theme.textSecondary)
                        }
                        Spacer()
                        if let onOpenTimerDialog {
                            Button(action: onOpenTimerDialog) {
                                Label("定时/倍速", systemImage: "timer")
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                        }
                        if !store.music.queue.isEmpty {
                            Button("清空") {
                                confirmClear = true
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.error))
                        }
                    }

                    HStack(spacing: 8) {
                        ForEach(MusicPlayMode.allCases) { mode in
                            NeonPillChip(
                                title: mode.displayLabel,
                                icon: mode.systemIcon,
                                isSelected: store.music.playMode == mode
                            ) {
                                store.setMusicPlayMode(mode)
                            }
                        }
                    }
                }
                .neonCard()

                if store.music.queue.isEmpty {
                    NeonEmptyStateView(
                        icon: "music.note.list",
                        title: "当前播放队列为空",
                        message: "前往「发现」或「音乐库」选择歌曲或专辑即可开始播放。",
                        actionTitle: "去发现音乐"
                    ) {
                        store.selectedTab = .DISCOVER
                    }
                } else {
                    LazyVStack(spacing: 8) {
                        ForEach(Array(store.music.queue.enumerated()), id: \.offset) { idx, track in
                            let isCurrent = idx == store.music.currentIndex
                            HStack(spacing: 10) {
                                if isCurrent {
                                    Image(systemName: "waveform")
                                        .font(.system(size: 14, weight: .bold))
                                        .foregroundStyle(theme.accent)
                                        .frame(width: 26)
                                } else {
                                    Text("\(idx + 1)")
                                        .font(theme.labelFont(12.5, weight: .semibold))
                                        .foregroundStyle(theme.textMuted)
                                        .frame(width: 26)
                                }

                                AsyncArtworkImage(urlString: track.imageUrl, authHeader: track.authHeader, cornerRadius: 8)
                                    .frame(width: 44, height: 44)

                                VStack(alignment: .leading, spacing: 2) {
                                    Text(track.title)
                                        .font(theme.bodyFont(14, weight: .semibold))
                                        .foregroundStyle(isCurrent ? theme.accent : theme.textPrimary)
                                        .lineLimit(1)
                                    Text("\(track.artist)\(track.album.isEmpty ? "" : " · \(track.album)")")
                                        .font(theme.captionFont(11.5))
                                        .foregroundStyle(theme.textSecondary)
                                        .lineLimit(1)
                                }

                                Spacer(minLength: 4)

                                Button {
                                    store.removeMusicQueueItem(index: idx)
                                } label: {
                                    Image(systemName: "xmark.circle.fill")
                                        .font(.system(size: 16))
                                        .foregroundStyle(theme.textMuted)
                                        .frame(width: 30, height: 30)
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel("移除曲目")
                            }
                            .neonCard(elevated: isCurrent, padding: 10)
                            .contentShape(Rectangle())
                            .onTapGesture {
                                store.playMusicQueueIndex(idx)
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
        .alert("清空播放队列", isPresented: $confirmClear) {
            Button("取消", role: .cancel) {}
            Button("清空", role: .destructive) {
                store.clearMusicQueue()
                store.toastMessage = "已清空音乐播放队列"
            }
        } message: {
            Text("将停止播放并移除队列中的所有歌曲。")
        }
    }
}
