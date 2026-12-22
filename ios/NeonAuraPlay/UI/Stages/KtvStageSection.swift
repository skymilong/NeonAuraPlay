import SwiftUI
import NeonAuraCore

struct KtvStageSection: View {
    @EnvironmentObject private var store: NeonAuraStore
    @EnvironmentObject private var playback: PlaybackStateObserver
    @EnvironmentObject private var platform: IOSPlatformServices
    @Environment(\.neonTheme) private var theme

    private var hasKtvMedia: Bool {
        store.currentQueueItem != nil || playback.state.loadedStreamUrl != nil || playback.state.loadedVideoPath != nil
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            ZStack {
                if !store.isFullscreen && hasKtvMedia {
                    VideoSurfaceView(engine: platform.engine)
                        .frame(maxWidth: .infinity)
                        .aspectRatio(16.0 / 9.0, contentMode: .fit)
                        .background(Color.black)
                } else {
                    ZStack {
                        BundledResourceImage(name: "stage", ext: "jpg", fallbackSystemName: "music.mic")
                            .opacity(0.38)
                        LinearGradient(
                            colors: [theme.surface.opacity(0.6), Color.black.opacity(0.85)],
                            startPoint: .top,
                            endPoint: .bottom
                        )
                        VStack(spacing: 8) {
                            Image(systemName: store.isFullscreen ? "arrow.up.left.and.arrow.down.right" : "music.mic")
                                .font(.system(size: 32, weight: .light))
                                .foregroundStyle(theme.accentBright)
                            Text(store.isFullscreen ? "正在全屏舞台播放" : "KTV 预览舞台就绪")
                                .font(theme.titleFont(15, weight: .semibold))
                                .foregroundStyle(.white)
                            Text(store.isFullscreen ? "点击返回小窗" : "从下方点歌后将自动开始播放并切换伴奏声道")
                                .font(theme.captionFont(12))
                                .foregroundStyle(.white.opacity(0.76))
                        }
                        .padding()
                    }
                    .aspectRatio(16.0 / 9.0, contentMode: .fit)
                }

                // Live subtitle line overlay
                if !store.activeSubtitleText.isEmpty && !store.isFullscreen {
                    VStack {
                        Spacer()
                        Text(store.activeSubtitleText)
                            .font(.system(size: max(14, CGFloat(store.settings.subtitleFontSizeSp) * 0.72), weight: .semibold))
                            .foregroundStyle(.white)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 5)
                            .background(Capsule().fill(Color.black.opacity(0.62)))
                            .padding(.bottom, 10)
                            .padding(.horizontal, 12)
                    }
                }

                // Top badges & Fullscreen button
                VStack {
                    HStack(spacing: 8) {
                        if let q = store.currentQueueItem {
                            NeonStatusBadge(
                                text: "正在演唱: \(q.title) · \(q.orderedBy)",
                                color: .white,
                                softBackground: Color.black.opacity(0.58),
                                icon: "waveform"
                            )
                        }
                        Spacer()
                        if hasKtvMedia {
                            Button {
                                store.isFullscreen = true
                            } label: {
                                Image(systemName: "arrow.up.left.and.arrow.down.right")
                                    .font(.system(size: 13, weight: .bold))
                                    .foregroundStyle(.white)
                                    .frame(width: 32, height: 32)
                                    .background(Circle().fill(Color.black.opacity(0.58)))
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel("全屏舞台")
                        }
                    }
                    .padding(10)
                    Spacer()
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: theme.cardCorner - 2, style: .continuous))

            // Quick KTV control strip
            HStack(spacing: 8) {
                Button {
                    store.togglePlayPause()
                } label: {
                    Image(systemName: playback.state.isPlaying ? "pause.fill" : "play.fill")
                        .font(.system(size: 13, weight: .bold))
                }
                .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                .disabled(!hasKtvMedia)

                Button {
                    store.setVocalChannel(playback.state.vocalChannelMode.nextMode)
                } label: {
                    Label(playback.state.vocalChannelMode.displayLabel, systemImage: "mic.fill")
                }
                .buttonStyle(
                    NeonSecondaryButtonStyle(
                        compact: true,
                        tint: playback.state.vocalChannelMode == .LEFT_ONLY ? theme.secondary : theme.textPrimary
                    )
                )

                Button {
                    store.replay()
                } label: {
                    Image(systemName: "gobackward")
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                .disabled(!hasKtvMedia)

                Button {
                    store.next()
                } label: {
                    Label("切歌", systemImage: "forward.end.fill")
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                .disabled(!hasKtvMedia)

                Spacer(minLength: 2)

                Button {
                    store.openSubtitleSheet()
                } label: {
                    Image(systemName: "captions.bubble")
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                .accessibilityLabel("字幕与歌词")
            }
        }
        .neonCard(padding: 10)
    }
}
