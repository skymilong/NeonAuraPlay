import SwiftUI
import UIKit
import NeonAuraCore

struct VideoFullscreenStage: View {
    @EnvironmentObject private var store: NeonAuraStore
    @EnvironmentObject private var platform: IOSPlatformServices
    @Environment(\.neonTheme) private var theme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    private enum VideoSheet: Equatable {
        case speed
        case audioTracks
        case subtitleTracks
    }

    private enum DragMode {
        case none
        case brightness
        case volume
        case seek
    }

    @State private var showHud = true
    @State private var isLocked = false
    @State private var isSideDrawerOpen = false
    @State private var activeSheet: VideoSheet? = nil
    @State private var showingLanQr = false
    @State private var showingSubtitleMount = false

    // Scrubber & gesture states
    @State private var isScrubbing = false
    @State private var scrubPositionMs: Double = 0
    @State private var dragMode: DragMode = .none
    @State private var dragStartValue: Double = 0
    @State private var gestureHudText: String? = nil
    @State private var gestureHudIcon: String = ""
    @State private var seekPreviewMs: Int64? = nil
    @State private var doubleTapFeedback: String? = nil
    @State private var hudHideTask: Task<Void, Never>? = nil

    private var currentTitle: String {
        if store.videoSubMode == .KTV {
            return store.currentQueueItem?.title ?? store.videoHub.currentVideo?.title ?? "KTV 舞台"
        }
        return store.videoHub.currentVideo?.title ?? "正在播放"
    }

    private var currentSubtitle: String {
        if store.videoSubMode == .KTV {
            if let q = store.currentQueueItem {
                return "\(q.artist) · 点歌: \(q.orderedBy)"
            }
        }
        return store.videoHub.currentVideo?.subtitle ?? ""
    }

    var body: some View {
        GeometryReader { proxy in
            let isWideLandscape = horizontalSizeClass == .regular && proxy.size.width > proxy.size.height

            HStack(spacing: 0) {
                // Video canvas + HUD
                ZStack {
                    Color.black.ignoresSafeArea()

                    VideoSurfaceView(engine: platform.engine)
                        .ignoresSafeArea()

                    // Interactive gesture overlay
                    gestureOverlay(size: proxy.size)

                    // Live External Subtitle Overlay
                    if !store.activeSubtitleText.isEmpty {
                        VStack {
                            Spacer()
                            Text(store.activeSubtitleText)
                                .font(.system(size: CGFloat(store.settings.subtitleFontSizeSp), weight: .semibold))
                                .foregroundStyle(.white)
                                .multilineTextAlignment(.center)
                                .shadow(color: .black, radius: 3, x: 0, y: 1)
                                .padding(.horizontal, 16)
                                .padding(.vertical, 7)
                                .background(
                                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                                        .fill(Color.black.opacity(0.55))
                                )
                                .padding(.horizontal, 28)
                                .padding(.bottom, showHud ? 128 : 34)
                                .animation(.easeInOut(duration: 0.2), value: showHud)
                        }
                        .allowsHitTesting(false)
                    }

                    // Resume Notice Banner
                    if store.videoHub.resumeNoticeMs > 1000 && store.videoSubMode == .CINEMA {
                        VStack {
                            HStack(spacing: 10) {
                                Image(systemName: "clock.arrow.circlepath")
                                    .foregroundStyle(theme.secondary)
                                Text("已续播至 \(MediaFileParser.formatDurationMs(store.videoHub.resumeNoticeMs))")
                                    .font(theme.bodyFont(13, weight: .semibold))
                                    .foregroundStyle(.white)
                                Button("从头播放") {
                                    store.replay()
                                    store.dismissResumeNotice()
                                }
                                .font(theme.labelFont(12, weight: .bold))
                                .foregroundStyle(theme.accentBright)
                                .buttonStyle(.plain)

                                Button {
                                    store.dismissResumeNotice()
                                } label: {
                                    Image(systemName: "xmark")
                                        .font(.system(size: 11, weight: .bold))
                                        .foregroundStyle(.white.opacity(0.75))
                                }
                                .buttonStyle(.plain)
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 8)
                            .background(Capsule().fill(Color.black.opacity(0.78)))
                            .overlay(Capsule().stroke(Color.white.opacity(0.18), lineWidth: 0.8))
                            .padding(.top, 70)
                            Spacer()
                        }
                        .transition(.move(edge: .top).combined(with: .opacity))
                    }

                    // Gesture feedback pill (Brightness / Volume / Horizontal Seek / Double-Tap)
                    if let hudText = gestureHudText ?? doubleTapFeedback {
                        VStack(spacing: 6) {
                            if !gestureHudIcon.isEmpty && gestureHudText != nil {
                                Image(systemName: gestureHudIcon)
                                    .font(.system(size: 24, weight: .semibold))
                                    .foregroundStyle(.white)
                            }
                            Text(hudText)
                                .font(.system(size: 15, weight: .bold, design: .monospaced))
                                .foregroundStyle(.white)
                        }
                        .padding(.horizontal, 20)
                        .padding(.vertical, 12)
                        .background(
                            RoundedRectangle(cornerRadius: 16, style: .continuous)
                                .fill(Color.black.opacity(0.72))
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: 16, style: .continuous)
                                .stroke(Color.white.opacity(0.18), lineWidth: 0.8)
                        )
                        .allowsHitTesting(false)
                    }

                    // Audio / Playback warning banners
                    if let err = store.playerState.playbackError ?? store.playerState.audioWarning {
                        VStack {
                            Text(err)
                                .font(theme.captionFont(12, weight: .semibold))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 6)
                                .background(Capsule().fill(theme.error.opacity(0.85)))
                                .padding(.top, 64)
                            Spacer()
                        }
                    }

                    // HUD Chrome
                    if showHud {
                        if isLocked {
                            lockedOverlay
                        } else {
                            fullHudOverlay(isWideLandscape: isWideLandscape)
                        }
                    }

                    // Compact / Portrait side drawer overlay
                    if isSideDrawerOpen && !isWideLandscape {
                        ZStack(alignment: .trailing) {
                            Color.black.opacity(0.45)
                                .ignoresSafeArea()
                                .onTapGesture { withAnimation { isSideDrawerOpen = false } }
                            sideDrawerPanel
                                .frame(width: min(340, proxy.size.width * 0.84))
                                .transition(.move(edge: .trailing))
                        }
                    }

                    // Frosted bottom sheets (Speed / Audio Tracks / Subtitle Tracks)
                    if let sheet = activeSheet {
                        videoOptionSheetOverlay(sheet)
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)

                // iPad Landscape side-by-side split drawer
                if isWideLandscape && isSideDrawerOpen {
                    sideDrawerPanel
                        .frame(width: 340)
                        .transition(.move(edge: .trailing))
                }
            }
            .animation(.easeInOut(duration: 0.24), value: isSideDrawerOpen)
            .animation(.easeInOut(duration: 0.2), value: showHud)
        }
        .statusBarHidden(!showHud)
        .sheet(isPresented: $showingLanQr) {
            LanQrDialog()
        }
        .sheet(isPresented: $showingSubtitleMount) {
            SubtitleMountDialog()
        }
        .onAppear {
            scrubPositionMs = Double(store.playerState.positionMs)
            scheduleAutoHideHud()
        }
        .onDisappear {
            hudHideTask?.cancel()
            store.persistCurrentPlayback()
        }
        .onChange(of: store.playerState.positionMs) { newPos in
            if !isScrubbing {
                scrubPositionMs = Double(newPos)
            }
        }
    }

    // MARK: - Gesture Layer

    private func gestureOverlay(size: CGSize) -> some View {
        Color.clear
            .contentShape(Rectangle())
            .onTapGesture(count: 2) { location in
                guard !isLocked else { return }
                let ratio = location.x / max(1, size.width)
                if ratio < 0.30 {
                    let target = max(0, store.playerState.positionMs - 10_000)
                    store.seek(toMs: target)
                    flashDoubleTap("⏪ -10s")
                } else if ratio > 0.70 {
                    let cap = store.playerState.durationMs > 0 ? store.playerState.durationMs : store.playerState.positionMs + 10_000
                    let target = min(cap, store.playerState.positionMs + 10_000)
                    store.seek(toMs: target)
                    flashDoubleTap("+10s ⏩")
                } else {
                    store.togglePlayPause()
                    flashDoubleTap(store.playerState.isPlaying ? "暂停" : "播放")
                }
            }
            .onTapGesture(count: 1) {
                withAnimation(.easeInOut(duration: 0.2)) {
                    showHud.toggle()
                }
                if showHud { scheduleAutoHideHud() }
            }
            .gesture(
                DragGesture(minimumDistance: 18)
                    .onChanged { value in
                        guard !isLocked else { return }
                        let dx = value.translation.width
                        let dy = value.translation.height
                        if dragMode == .none {
                            if abs(dx) > abs(dy) {
                                dragMode = .seek
                                dragStartValue = Double(store.playerState.positionMs)
                            } else if value.startLocation.x < size.width * 0.5 {
                                dragMode = .brightness
                                dragStartValue = Double(UIScreen.main.brightness)
                            } else {
                                dragMode = .volume
                                dragStartValue = store.playerState.volume
                            }
                        }

                        switch dragMode {
                        case .brightness:
                            let delta = -Double(dy / max(180, size.height * 0.55))
                            let next = min(1.0, max(0.05, dragStartValue + delta))
                            UIScreen.main.brightness = CGFloat(next)
                            gestureHudIcon = "sun.max.fill"
                            gestureHudText = "亮度 \(Int(next * 100))%"
                        case .volume:
                            let delta = -Double(dy / max(180, size.height * 0.55))
                            let next = min(1.0, max(0.0, dragStartValue + delta))
                            store.setVolume(next)
                            gestureHudIcon = next == 0 ? "speaker.slash.fill" : "speaker.wave.2.fill"
                            gestureHudText = "音量 \(Int(next * 100))%"
                        case .seek:
                            let deltaSec = Double(dx) * 0.35
                            let duration = Double(max(store.playerState.durationMs, 1))
                            let target = Int64(min(duration, max(0, dragStartValue + deltaSec * 1000)))
                            seekPreviewMs = target
                            let sign = deltaSec >= 0 ? "+" : ""
                            gestureHudIcon = deltaSec >= 0 ? "forward.fill" : "backward.fill"
                            gestureHudText = "\(MediaFileParser.formatDurationMs(target)) (\(sign)\(Int(deltaSec))s)"
                        case .none:
                            break
                        }
                    }
                    .onEnded { _ in
                        if dragMode == .seek, let target = seekPreviewMs {
                            store.seek(toMs: target)
                        }
                        dragMode = .none
                        seekPreviewMs = nil
                        gestureHudText = nil
                        gestureHudIcon = ""
                    }
            )
    }

    private func flashDoubleTap(_ label: String) {
        doubleTapFeedback = label
        Task {
            try? await Task.sleep(nanoseconds: 850_000_000)
            await MainActor.run {
                if doubleTapFeedback == label { doubleTapFeedback = nil }
            }
        }
    }

    private func scheduleAutoHideHud() {
        hudHideTask?.cancel()
        hudHideTask = Task {
            try? await Task.sleep(nanoseconds: 4_500_000_000)
            guard !Task.isCancelled else { return }
            await MainActor.run {
                if store.playerState.isPlaying && activeSheet == nil && !isScrubbing {
                    withAnimation(.easeInOut(duration: 0.25)) {
                        showHud = false
                    }
                }
            }
        }
    }

    // MARK: - Locked Overlay

    private var lockedOverlay: some View {
        VStack {
            Spacer()
            HStack {
                Button {
                    isLocked = false
                    scheduleAutoHideHud()
                } label: {
                    Label("已锁定 · 点击解锁", systemImage: "lock.fill")
                        .font(theme.labelFont(13, weight: .bold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 10)
                        .background(Capsule().fill(Color.black.opacity(0.75)))
                        .overlay(Capsule().stroke(Color.white.opacity(0.24), lineWidth: 1))
                }
                .buttonStyle(.plain)
                .padding(.leading, 22)
                Spacer()
            }
            Spacer()
        }
    }

    // MARK: - Full HUD Overlay

    private func fullHudOverlay(isWideLandscape: Bool) -> some View {
        VStack(spacing: 0) {
            // Top bar
            HStack(spacing: 10) {
                Button {
                    store.persistCurrentPlayback()
                    store.isFullscreen = false
                } label: {
                    Image(systemName: "chevron.down")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 38, height: 38)
                        .background(Circle().fill(Color.white.opacity(0.14)))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("退出全屏")

                VStack(alignment: .leading, spacing: 2) {
                    Text(currentTitle)
                        .font(theme.titleFont(16, weight: .bold))
                        .foregroundStyle(.white)
                        .lineLimit(1)
                    if !currentSubtitle.isEmpty {
                        Text(currentSubtitle)
                            .font(theme.captionFont(11.5))
                            .foregroundStyle(.white.opacity(0.76))
                            .lineLimit(1)
                    }
                }

                Spacer(minLength: 8)

                if store.videoSubMode == .KTV {
                    Button {
                        showingLanQr = true
                    } label: {
                        Image(systemName: "qrcode")
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundStyle(.white)
                            .frame(width: 36, height: 36)
                            .background(Circle().fill(Color.white.opacity(0.14)))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("扫码点歌")
                }

                AirPlayButton(tint: .white)
                    .frame(width: 36, height: 36)

                Button {
                    store.startPictureInPicture()
                } label: {
                    Image(systemName: "pip.enter")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(.white)
                        .frame(width: 36, height: 36)
                        .background(Circle().fill(Color.white.opacity(0.14)))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("画中画")

                Button {
                    withAnimation { isSideDrawerOpen.toggle() }
                } label: {
                    Image(systemName: "sidebar.right")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(isSideDrawerOpen ? theme.accentBright : .white)
                        .frame(width: 36, height: 36)
                        .background(Circle().fill(Color.white.opacity(0.14)))
                }
                .buttonStyle(.plain)
                .accessibilityLabel(store.videoSubMode == .KTV ? "已点队列" : "剧集与片单")

                Button {
                    isLocked = true
                } label: {
                    Image(systemName: "lock.open")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(.white)
                        .frame(width: 36, height: 36)
                        .background(Circle().fill(Color.white.opacity(0.14)))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("锁定手势")
            }
            .padding(.horizontal, 18)
            .padding(.top, 14)
            .padding(.bottom, 18)
            .background(
                LinearGradient(colors: [Color.black.opacity(0.78), .clear], startPoint: .top, endPoint: .bottom)
            )

            Spacer()

            // Bottom transport & controls
            VStack(spacing: 10) {
                // Scrubber
                HStack(spacing: 10) {
                    Text(MediaFileParser.formatDurationMs(Int64(scrubPositionMs)))
                        .font(.system(size: 12, weight: .medium, design: .monospaced))
                        .foregroundStyle(.white.opacity(0.9))
                        .frame(width: 48, alignment: .trailing)

                    Slider(
                        value: $scrubPositionMs,
                        in: 0...Double(max(store.playerState.durationMs, 1000)),
                        onEditingChanged: { editing in
                            isScrubbing = editing
                            if !editing {
                                store.seek(toMs: Int64(scrubPositionMs))
                                scheduleAutoHideHud()
                            }
                        }
                    )
                    .tint(theme.accentBright)

                    Text(MediaFileParser.formatDurationMs(store.playerState.durationMs))
                        .font(.system(size: 12, weight: .medium, design: .monospaced))
                        .foregroundStyle(.white.opacity(0.72))
                        .frame(width: 48, alignment: .leading)
                }

                // Controls Row
                HStack(spacing: 10) {
                    Button {
                        store.previous()
                        scheduleAutoHideHud()
                    } label: {
                        Image(systemName: "backward.end.fill")
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundStyle(.white)
                            .frame(width: 38, height: 38)
                    }
                    .buttonStyle(.plain)

                    Button {
                        store.togglePlayPause()
                        scheduleAutoHideHud()
                    } label: {
                        Image(systemName: store.playerState.isPlaying ? "pause.fill" : "play.fill")
                            .font(.system(size: 20, weight: .bold))
                            .foregroundStyle(theme.onAccent)
                            .frame(width: 44, height: 44)
                            .background(Circle().fill(theme.accent))
                    }
                    .buttonStyle(.plain)

                    Button {
                        store.next()
                        scheduleAutoHideHud()
                    } label: {
                        Image(systemName: "forward.end.fill")
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundStyle(.white)
                            .frame(width: 38, height: 38)
                    }
                    .buttonStyle(.plain)

                    Spacer(minLength: 4)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            // KTV zero-pause vocal channel pill
                            hudPillButton(
                                title: store.playerState.vocalChannelMode.displayLabel,
                                icon: "mic.fill",
                                highlighted: store.playerState.vocalChannelMode != .STEREO
                            ) {
                                store.setVocalChannel(store.playerState.vocalChannelMode.nextMode)
                                scheduleAutoHideHud()
                            }

                            // Playback Speed
                            hudPillButton(
                                title: String(format: "%.2gx", store.playerState.playbackSpeed),
                                icon: "gauge.medium",
                                highlighted: abs(store.playerState.playbackSpeed - 1.0) > 0.03
                            ) {
                                activeSheet = .speed
                            }

                            // Resize Mode
                            hudPillButton(
                                title: store.playerState.resizeMode.displayLabel,
                                icon: "aspectratio",
                                highlighted: store.playerState.resizeMode != .FIT
                            ) {
                                store.setResizeMode(store.playerState.resizeMode.nextMode)
                                scheduleAutoHideHud()
                            }

                            // Audio Tracks
                            hudPillButton(
                                title: "音轨",
                                icon: "waveform.and.mic",
                                highlighted: store.playerState.audioTracks.count > 1
                            ) {
                                activeSheet = .audioTracks
                            }

                            // Subtitles
                            hudPillButton(
                                title: "字幕",
                                icon: "captions.bubble",
                                highlighted: !store.subtitleCues.isEmpty || store.playerState.subtitleTracks.contains(where: \.isSelected)
                            ) {
                                activeSheet = .subtitleTracks
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, 18)
            .padding(.top, 24)
            .padding(.bottom, 20)
            .background(
                LinearGradient(colors: [.clear, Color.black.opacity(0.84)], startPoint: .top, endPoint: .bottom)
            )
        }
    }

    private func hudPillButton(title: String, icon: String, highlighted: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 5) {
                Image(systemName: icon)
                    .font(.system(size: 11.5, weight: .semibold))
                Text(title)
                    .font(theme.labelFont(12, weight: .semibold))
                    .lineLimit(1)
            }
            .foregroundStyle(highlighted ? theme.accentBright : .white)
            .padding(.horizontal, 10)
            .padding(.vertical, 6.5)
            .background(Capsule().fill(highlighted ? theme.accent.opacity(0.24) : Color.white.opacity(0.14)))
            .overlay(Capsule().stroke(highlighted ? theme.accentBright.opacity(0.6) : Color.white.opacity(0.16), lineWidth: 0.8))
        }
        .buttonStyle(.plain)
    }

    // MARK: - Side Drawer Panel (KTV Queue or Cinema Episodes/Playlist)

    private var sideDrawerPanel: some View {
        VStack(spacing: 0) {
            HStack {
                Text(store.videoSubMode == .KTV ? "KTV 已点队列 (\(store.queueItems.count))" : "片单与选集 (\(store.videoHub.activePlaylist.count))")
                    .font(theme.titleFont(15.5, weight: .bold))
                    .foregroundStyle(.white)
                Spacer()
                Button {
                    withAnimation { isSideDrawerOpen = false }
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundStyle(.white.opacity(0.8))
                        .frame(width: 30, height: 30)
                        .background(Circle().fill(Color.white.opacity(0.12)))
                }
                .buttonStyle(.plain)
            }
            .padding(14)

            Divider().background(Color.white.opacity(0.15))

            ScrollView {
                LazyVStack(spacing: 8) {
                    if store.videoSubMode == .KTV {
                        if store.queueItems.isEmpty {
                            Text("当前队列为空")
                                .font(theme.captionFont(13))
                                .foregroundStyle(.white.opacity(0.65))
                                .padding(.top, 36)
                        } else {
                            ForEach(Array(store.queueItems.enumerated()), id: \.element.id) { idx, item in
                                let isCurrent = idx == 0 && item.status == "PLAYING"
                                HStack(spacing: 8) {
                                    Text(isCurrent ? "▶" : "\(idx + 1)")
                                        .font(theme.labelFont(12, weight: .bold))
                                        .foregroundStyle(isCurrent ? theme.accentBright : .white.opacity(0.6))
                                        .frame(width: 22)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(item.title)
                                            .font(theme.bodyFont(13.5, weight: .semibold))
                                            .foregroundStyle(isCurrent ? theme.accentBright : .white)
                                            .lineLimit(1)
                                        Text("\(item.artist) · \(item.orderedBy)")
                                            .font(theme.captionFont(11))
                                            .foregroundStyle(.white.opacity(0.68))
                                            .lineLimit(1)
                                    }
                                    Spacer()
                                    if !isCurrent {
                                        Button {
                                            store.pinQueueItem(id: item.id)
                                        } label: {
                                            Image(systemName: "arrow.up.to.line")
                                                .font(.system(size: 12))
                                                .foregroundStyle(theme.secondary)
                                                .frame(width: 28, height: 28)
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                                .padding(10)
                                .background(
                                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                                        .fill(isCurrent ? theme.accent.opacity(0.22) : Color.white.opacity(0.08))
                                )
                                .onTapGesture {
                                    if !isCurrent { store.playQueueItemNow(id: item.id) }
                                }
                            }
                        }
                    } else {
                        if store.videoHub.activePlaylist.isEmpty {
                            Text("当前没有更多剧集")
                                .font(theme.captionFont(13))
                                .foregroundStyle(.white.opacity(0.65))
                                .padding(.top, 36)
                        } else {
                            ForEach(Array(store.videoHub.activePlaylist.enumerated()), id: \.element.id) { idx, item in
                                let isCurrent = idx == store.videoHub.activePlaylistIndex
                                HStack(spacing: 8) {
                                    Text(isCurrent ? "▶" : "\(idx + 1)")
                                        .font(theme.labelFont(12, weight: .bold))
                                        .foregroundStyle(isCurrent ? theme.accentBright : .white.opacity(0.6))
                                        .frame(width: 22)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(item.title)
                                            .font(theme.bodyFont(13.5, weight: .semibold))
                                            .foregroundStyle(isCurrent ? theme.accentBright : .white)
                                            .lineLimit(1)
                                        if !item.subtitle.isEmpty {
                                            Text(item.subtitle)
                                                .font(theme.captionFont(11))
                                                .foregroundStyle(.white.opacity(0.68))
                                                .lineLimit(1)
                                        }
                                    }
                                    Spacer()
                                }
                                .padding(10)
                                .background(
                                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                                        .fill(isCurrent ? theme.accent.opacity(0.22) : Color.white.opacity(0.08))
                                )
                                .onTapGesture {
                                    store.playCinemaPlaylistIndex(idx)
                                }
                            }
                        }
                    }
                }
                .padding(12)
            }
        }
        .background(
            ZStack {
                Color.black.opacity(0.88)
                theme.surfaceHighest.opacity(theme.isDark ? 0.55 : 0.18)
                theme.accent.opacity(0.06)
            }
        )
        .overlay(alignment: .leading) {
            Rectangle().fill(theme.accent.opacity(0.28)).frame(width: 0.8)
        }
    }

    // MARK: - Frosted Bottom Option Sheets

    private func videoOptionSheetOverlay(_ sheet: VideoSheet) -> some View {
        ZStack(alignment: .bottom) {
            Color.black.opacity(0.45)
                .ignoresSafeArea()
                .onTapGesture { activeSheet = nil }

            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Text(sheet == .speed ? "播放倍速" : sheet == .audioTracks ? "音轨与人声声道" : "字幕设置与挂载")
                        .font(theme.titleFont(16, weight: .bold))
                        .foregroundStyle(.white)
                    Spacer()
                    Button {
                        activeSheet = nil
                    } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundStyle(.white.opacity(0.8))
                            .frame(width: 30, height: 30)
                            .background(Circle().fill(Color.white.opacity(0.12)))
                    }
                    .buttonStyle(.plain)
                }

                switch sheet {
                case .speed:
                    let speeds: [Double] = [0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0]
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 74), spacing: 8)], spacing: 8) {
                        ForEach(speeds, id: \.self) { spd in
                            let selected = abs(store.playerState.playbackSpeed - spd) < 0.03
                            Button {
                                store.setPlaybackSpeed(spd)
                            } label: {
                                Text(String(format: "%.2gx", spd))
                                    .font(theme.bodyFont(14, weight: .semibold))
                                    .foregroundStyle(selected ? theme.onAccent : .white)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 10)
                                    .background(RoundedRectangle(cornerRadius: 10).fill(selected ? theme.accent : Color.white.opacity(0.10)))
                            }
                            .buttonStyle(.plain)
                        }
                    }

                case .audioTracks:
                    VStack(alignment: .leading, spacing: 10) {
                        Text("KTV 零暂停人声声道")
                            .font(theme.captionFont(12, weight: .semibold))
                            .foregroundStyle(.white.opacity(0.75))
                        HStack(spacing: 8) {
                            ForEach(VocalChannelMode.allCases) { mode in
                                let selected = store.playerState.vocalChannelMode == mode
                                Button {
                                    store.setVocalChannel(mode)
                                } label: {
                                    Text(mode.displayLabel)
                                        .font(theme.captionFont(12, weight: .semibold))
                                        .foregroundStyle(selected ? theme.onAccent : .white)
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 9)
                                        .background(RoundedRectangle(cornerRadius: 10).fill(selected ? theme.secondary : Color.white.opacity(0.10)))
                                }
                                .buttonStyle(.plain)
                            }
                        }

                        if !store.playerState.audioTracks.isEmpty {
                            Text("内嵌音轨")
                                .font(theme.captionFont(12, weight: .semibold))
                                .foregroundStyle(.white.opacity(0.75))
                                .padding(.top, 4)
                            ForEach(store.playerState.audioTracks) { track in
                                Button {
                                    store.selectAudioTrack(id: track.id)
                                } label: {
                                    HStack {
                                        Text(track.label.isEmpty ? "音轨 \(track.trackIndex)" : track.label)
                                            .font(theme.bodyFont(13.5))
                                            .foregroundStyle(.white)
                                        if let lang = track.language, !lang.isEmpty {
                                            Text("(\(lang))")
                                                .font(theme.captionFont(12))
                                                .foregroundStyle(.white.opacity(0.65))
                                        }
                                        Spacer()
                                        if track.isSelected {
                                            Image(systemName: "checkmark").foregroundStyle(theme.accentBright)
                                        }
                                    }
                                    .padding(10)
                                    .background(RoundedRectangle(cornerRadius: 10).fill(Color.white.opacity(0.08)))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                case .subtitleTracks:
                    VStack(alignment: .leading, spacing: 10) {
                        HStack(spacing: 8) {
                            Text("偏移: \(store.subtitleOffsetMs >= 0 ? "+" : "")\(store.subtitleOffsetMs)ms")
                                .font(theme.bodyFont(13, weight: .semibold))
                                .foregroundStyle(.white)
                            Spacer()
                            Button("-500ms") { store.adjustSubtitleOffset(-500) }
                                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                            Button("+500ms") { store.adjustSubtitleOffset(500) }
                                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                        }

                        HStack(spacing: 10) {
                            Text("字号 \(Int(store.settings.subtitleFontSizeSp))pt")
                                .font(theme.captionFont(12))
                                .foregroundStyle(.white.opacity(0.8))
                            Slider(
                                value: Binding(
                                    get: { store.settings.subtitleFontSizeSp },
                                    set: { val in store.editSettings { $0.subtitleFontSizeSp = val } }
                                ),
                                in: 16...44,
                                step: 1
                            )
                            .tint(theme.accentBright)
                        }

                        if !store.playerState.subtitleTracks.isEmpty {
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 8) {
                                    hudPillButton(title: "关闭内嵌", icon: "nosign", highlighted: !store.playerState.subtitleTracks.contains(where: \.isSelected)) {
                                        store.selectSubtitleTrack(id: nil)
                                    }
                                    ForEach(store.playerState.subtitleTracks) { track in
                                        hudPillButton(title: track.label.isEmpty ? "字幕 \(track.trackIndex)" : track.label, icon: "captions.bubble", highlighted: track.isSelected) {
                                            store.selectSubtitleTrack(id: track.id)
                                        }
                                    }
                                }
                            }
                        }

                        Button {
                            activeSheet = nil
                            store.openSubtitleSheet()
                            showingSubtitleMount = true
                        } label: {
                            Label("搜索 LRCLIB / OpenList 或挂载本地字幕", systemImage: "magnifyingglass")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(NeonPrimaryButtonStyle())
                    }
                }
            }
            .padding(20)
            .frame(maxWidth: 540)
            .background(
                ZStack {
                    PartialRoundedRectangle(topLeading: max(16, theme.dialogCorner), topTrailing: max(16, theme.dialogCorner), bottomLeading: 0, bottomTrailing: 0)
                        .fill(Color.black.opacity(0.90))
                    PartialRoundedRectangle(topLeading: max(16, theme.dialogCorner), topTrailing: max(16, theme.dialogCorner), bottomLeading: 0, bottomTrailing: 0)
                        .fill(theme.surfaceHighest.opacity(theme.isDark ? 0.48 : 0.14))
                    PartialRoundedRectangle(topLeading: max(16, theme.dialogCorner), topTrailing: max(16, theme.dialogCorner), bottomLeading: 0, bottomTrailing: 0)
                        .fill(theme.accent.opacity(0.07))
                }
            )
            .overlay(
                PartialRoundedRectangle(topLeading: max(16, theme.dialogCorner), topTrailing: max(16, theme.dialogCorner), bottomLeading: 0, bottomTrailing: 0)
                    .stroke(theme.accent.opacity(0.32), lineWidth: max(0.8, theme.borderWidth))
            )
        }
        .transition(.move(edge: .bottom).combined(with: .opacity))
    }
}
