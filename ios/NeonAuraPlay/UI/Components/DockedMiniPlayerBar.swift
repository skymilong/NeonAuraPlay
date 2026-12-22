import SwiftUI
import NeonAuraCore

struct DockedMiniPlayerBar: View {
    @EnvironmentObject private var store: NeonAuraStore
    @EnvironmentObject private var playback: PlaybackStateObserver
    @Environment(\.neonTheme) private var theme
    var onOpenQueue: (() -> Void)? = nil

    private var hasActiveMedia: Bool {
        if store.appMode == .MUSIC {
            return store.music.currentTrack != nil || playback.state.loadedStreamUrl != nil
        } else if store.videoSubMode == .KTV {
            return store.currentQueueItem != nil || playback.state.loadedStreamUrl != nil || playback.state.loadedVideoPath != nil
        } else {
            return store.videoHub.currentVideo != nil || playback.state.loadedStreamUrl != nil || playback.state.loadedVideoPath != nil
        }
    }

    private var currentTitle: String {
        if store.appMode == .MUSIC {
            return store.music.currentTrack?.title ?? "正在播放音乐"
        } else if store.videoSubMode == .KTV {
            return store.currentQueueItem?.title ?? store.videoHub.currentVideo?.title ?? "KTV 正在播放"
        } else {
            return store.videoHub.currentVideo?.title ?? "正在播放视频"
        }
    }

    private var currentSubtitle: String {
        if store.appMode == .MUSIC {
            let track = store.music.currentTrack
            let parts = [track?.artist, track?.album].compactMap { $0 }.filter { !$0.isEmpty }
            return parts.isEmpty ? "Jellyfin 音乐" : parts.joined(separator: " · ")
        } else if store.videoSubMode == .KTV {
            if let q = store.currentQueueItem {
                return "\(q.artist) · 点歌: \(q.orderedBy)"
            }
            return "KTV 舞台"
        } else {
            return store.videoHub.currentVideo?.subtitle.isEmpty == false
                ? store.videoHub.currentVideo!.subtitle
                : "观影模式"
        }
    }

    private var artworkUrl: String? {
        if store.appMode == .MUSIC {
            return store.music.currentTrack?.imageUrl
        }
        return store.videoHub.currentVideo?.artworkUrl
    }

    private var artworkAuth: String? {
        if store.appMode == .MUSIC {
            return store.music.currentTrack?.authHeader
        }
        return store.videoHub.currentVideo?.authHeader
    }

    private var progressFraction: Double {
        guard playback.state.durationMs > 0 else { return 0 }
        return min(1.0, max(0.0, Double(playback.state.positionMs) / Double(playback.state.durationMs)))
    }

    private var modeBadgeText: String {
        if store.appMode == .MUSIC {
            if store.music.currentTrack?.isChartPreview == true { return "试听" }
            return store.music.currentTrack?.isAudiobook == true ? "有声书" : "音乐"
        } else if store.videoSubMode == .KTV {
            return playback.state.vocalChannelMode.shortLabel
        } else {
            return "观影"
        }
    }

    var body: some View {
        if hasActiveMedia {
            VStack(spacing: 0) {
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Rectangle()
                            .fill(theme.border.opacity(0.6))
                        Rectangle()
                            .fill(
                                LinearGradient(
                                    colors: [theme.accent, theme.secondary],
                                    startPoint: .leading,
                                    endPoint: .trailing
                                )
                            )
                            .frame(width: geo.size.width * progressFraction)
                    }
                }
                .frame(height: 2.5)

                HStack(spacing: 11) {
                    AsyncArtworkImage(
                        urlString: artworkUrl,
                        authHeader: artworkAuth,
                        cornerRadius: 10,
                        placeholderIcon: store.appMode == .MUSIC ? "music.note" : (store.videoSubMode == .KTV ? "mic.fill" : "film"),
                        maxPixelSize: 160
                    )
                    .frame(width: 44, height: 44)

                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 6) {
                            Text(currentTitle)
                                .font(theme.bodyFont(13.5, weight: .semibold))
                                .foregroundStyle(theme.textPrimary)
                                .lineLimit(1)

                            Text(modeBadgeText)
                                .font(theme.captionFont(10, weight: .bold))
                                .foregroundStyle(store.videoSubMode == .KTV && store.appMode == .VIDEO ? theme.secondary : theme.accent)
                                .padding(.horizontal, 6)
                                .padding(.vertical, 1.5)
                                .background(
                                    Capsule().fill(
                                        (store.videoSubMode == .KTV && store.appMode == .VIDEO ? theme.secondarySoft : theme.accentSoft)
                                    )
                                )
                        }

                        Text(currentSubtitle)
                            .font(theme.captionFont(11.5))
                            .foregroundStyle(theme.textSecondary)
                            .lineLimit(1)
                    }

                    Spacer(minLength: 4)

                    if store.appMode == .VIDEO && store.videoSubMode == .KTV {
                        Button {
                            store.toggleVocal()
                        } label: {
                            Image(systemName: playback.state.vocalChannelMode == .LEFT_ONLY ? "mic.slash.fill" : "mic.fill")
                                .font(.system(size: 14, weight: .semibold))
                                .foregroundStyle(playback.state.vocalChannelMode == .LEFT_ONLY ? theme.secondary : theme.textSecondary)
                                .frame(width: 34, height: 34)
                                .background(Circle().fill(theme.surfaceElevated))
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("切换原伴唱")
                    }

                    Button {
                        store.togglePlayPause()
                    } label: {
                        Image(systemName: playback.state.isPlaying ? "pause.fill" : "play.fill")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(theme.onAccent)
                            .frame(width: 36, height: 36)
                            .background(Circle().fill(theme.accent))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(playback.state.isPlaying ? "暂停" : "播放")

                    Button {
                        store.next()
                    } label: {
                        Image(systemName: "forward.end.fill")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(theme.textPrimary)
                            .frame(width: 34, height: 34)
                            .background(Circle().fill(theme.surfaceElevated))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("下一首")

                    if let onOpenQueue {
                        Button(action: onOpenQueue) {
                            Image(systemName: "list.bullet")
                                .font(.system(size: 14, weight: .semibold))
                                .foregroundStyle(theme.textSecondary)
                                .frame(width: 32, height: 32)
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("播放列表")
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
            }
            .background(
                RoundedRectangle(cornerRadius: theme.cardCorner, style: .continuous)
                    .fill(theme.surface.opacity(0.95))
                    .shadow(color: Color.black.opacity(theme.isDark ? 0.42 : 0.14), radius: 14, y: 6)
            )
            .clipShape(RoundedRectangle(cornerRadius: theme.cardCorner, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: theme.cardCorner, style: .continuous)
                    .stroke(theme.border, lineWidth: theme.borderWidth)
            )
            .contentShape(Rectangle())
            .onTapGesture {
                store.isFullscreen = true
            }
        }
    }
}
