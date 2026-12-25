import SwiftUI
import NeonAuraCore

private struct LyricsRowMidYPreferenceKey: PreferenceKey {
    static var defaultValue: [Int: CGFloat] = [:]
    static func reduce(value: inout [Int: CGFloat], nextValue: () -> [Int: CGFloat]) {
        value.merge(nextValue()) { _, new in new }
    }
}

struct MusicFullscreenStage: View {
    @EnvironmentObject private var store: NeonAuraStore
    @EnvironmentObject private var playback: PlaybackStateObserver
    @Environment(\.neonTheme) private var theme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    private enum CompactPane: Int {
        case cover = 0
        case lyrics = 1
    }

    private enum WideRightPane: String, CaseIterable, Identifiable {
        case lyrics = "实时歌词"
        case queue = "播放队列"
        var id: String { rawValue }
    }

    @State private var ambientPalette: AlbumBloomPalette? = nil
    @State private var compactPane: CompactPane = .cover
    @State private var wideRightPane: WideRightPane = .lyrics
    @State private var activeOverlaySheet: StageOverlaySheet? = nil
    @State private var showingSubtitleMount = false
    @State private var isScrubbing = false
    @State private var scrubPositionMs: Double = 0
    @State private var isBrowsingLyrics = false
    @State private var centerLyricIndex: Int? = nil
    @State private var lyricIdleDismissTask: Task<Void, Never>? = nil

    private var track: JellyfinTrack? { store.music.currentTrack }

    private var canReplaceSource: Bool {
        guard store.settings.chartBridgeConfig.isConfigured, let track else { return false }
        return !track.isAudiobook && !track.isChartPreview
    }

    private var isReplacingCurrentTrack: Bool {
        store.trackSourceReplace.isReplacingTrack(track?.id)
    }

    private var sheetHeightFraction: CGFloat {
        switch activeOverlaySheet {
        case .replaceSource: return 0.74
        case .queue: return 0.68
        default: return 0.62
        }
    }

    private func dismissActiveSheet() {
        if case .replaceSource = activeOverlaySheet {
            store.closeTrackSourceReplaceSheet()
        }
        activeOverlaySheet = nil
    }

    private func openReplaceSourceSheet(for target: JellyfinTrack) {
        if store.trackSourceReplace.targetTrack?.id != target.id {
            store.openTrackSourceReplaceSheet(target)
        }
        activeOverlaySheet = .replaceSource(target)
    }

    private func handleOpenArtistFromStage() {
        guard let rawArtist = track?.artist.trimmed, !rawArtist.isEmpty else { return }
        let candidates = JellyfinMetadataParser.extractArtistCandidates(
            rawArtist: rawArtist,
            knownArtistNames: store.music.artists.map(\.name)
        )
        guard !candidates.isEmpty else { return }
        if candidates.count == 1 {
            store.openArtistByNameFromPlayer(candidates[0])
        } else {
            activeOverlaySheet = .selectArtist(candidates)
        }
    }

    private func scheduleLyricPreviewAutoDismiss() {
        lyricIdleDismissTask?.cancel()
        lyricIdleDismissTask = Task {
            try? await Task.sleep(nanoseconds: 3_200_000_000)
            guard !Task.isCancelled else { return }
            await MainActor.run {
                withAnimation(.easeOut(duration: 0.22)) {
                    isBrowsingLyrics = false
                }
            }
        }
    }

    var body: some View {
        GeometryReader { proxy in
            let isWideLandscape = horizontalSizeClass == .regular && proxy.size.width > proxy.size.height

            ZStack {
                AlbumAmbientBloomBackdrop(
                    imageUrl: track?.imageUrl,
                    authHeader: track?.authHeader,
                    isPlaying: playback.state.isPlaying
                ) { extracted in
                    ambientPalette = extracted
                }

                VStack(spacing: 0) {
                    topBar
                        .padding(.horizontal, 18)
                        .padding(.top, 10)
                        .padding(.bottom, 8)

                    if isWideLandscape {
                        iPadLandscapeContent(size: proxy.size)
                    } else {
                        iPhonePortraitContent(size: proxy.size)
                    }
                }

                // Exclusive Frosted Sheet Host (Queue / Timer & Speed / Add to Playlist / Replace Source)
                StageFrostedSheetHost(
                    isPresented: activeOverlaySheet != nil,
                    isWide: isWideLandscape,
                    ambientPalette: ambientPalette,
                    fixedHeightFraction: sheetHeightFraction,
                    onDismiss: dismissActiveSheet
                ) { palette in
                    sheetHeader(palette: palette)
                } bodyContent: { palette in
                    sheetBody(palette: palette)
                }
            }
        }
        .sheet(isPresented: $showingSubtitleMount) {
            SubtitleMountDialog()
        }
        .onAppear {
            scrubPositionMs = Double(playback.state.positionMs)
        }
        .onDisappear {
            store.closeTrackSourceReplaceSheet()
        }
        .onChange(of: playback.state.positionMs) { newPos in
            if !isScrubbing {
                scrubPositionMs = Double(newPos)
            }
        }
    }

    // MARK: - Top Bar

    private var topBar: some View {
        HStack(spacing: 10) {
            Button {
                store.closeTrackSourceReplaceSheet()
                store.isFullscreen = false
            } label: {
                Image(systemName: "chevron.down")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundStyle(.white)
                    .frame(width: 38, height: 38)
                    .background(Circle().fill(Color.white.opacity(0.12)))
            }
            .buttonStyle(.plain)
            .accessibilityLabel("收起音乐舞台")

            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    if isReplacingCurrentTrack, let track {
                        Button {
                            openReplaceSourceSheet(for: track)
                        } label: {
                            HStack(spacing: 5) {
                                ProgressView()
                                    .controlSize(.mini)
                                    .tint(.white)
                                Text("换源中 · \(store.trackSourceReplace.activeStatus.label)")
                                    .font(theme.labelFont(11.5, weight: .bold))
                                    .foregroundStyle(.white)
                                    .lineLimit(1)
                            }
                            .padding(.horizontal, 8)
                            .padding(.vertical, 2.5)
                            .background(Capsule().fill(theme.accentBright.opacity(0.28)))
                            .overlay(Capsule().stroke(theme.accentBright.opacity(0.60), lineWidth: 0.7))
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("查看换源进度")
                    } else {
                        Text(track?.isAudiobook == true ? "有声书播放" : "正在播放")
                            .font(theme.labelFont(12, weight: .semibold))
                            .foregroundStyle(.white.opacity(0.82))
                    }
                    if let fmt = MediaFileParser.formatShortContainer(track?.container, preferAudio: true) {
                        Text(fmt)
                            .font(.system(size: 10, weight: .bold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 1.5)
                            .background(Capsule().fill(Color.white.opacity(0.16)))
                    }
                }
                let artistText = track?.artist.trimmed ?? ""
                let albumText = track?.album.trimmed ?? ""
                if !artistText.isEmpty && track?.isAudiobook != true {
                    HStack(spacing: 4) {
                        Button(action: handleOpenArtistFromStage) {
                            HStack(spacing: 2) {
                                Text(artistText)
                                    .font(theme.captionFont(11.5, weight: .medium))
                                    .foregroundStyle(.white.opacity(0.85))
                                    .lineLimit(1)
                                Image(systemName: "chevron.right")
                                    .font(.system(size: 9.5, weight: .bold))
                                    .foregroundStyle(.white.opacity(0.55))
                            }
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("查看歌手 \(artistText)")

                        if !albumText.isEmpty {
                            Text("· \(albumText)")
                                .font(theme.captionFont(11.5))
                                .foregroundStyle(.white.opacity(0.62))
                                .lineLimit(1)
                        }
                    }
                } else if !albumText.isEmpty {
                    Text(albumText)
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(.white.opacity(0.65))
                        .lineLimit(1)
                }
            }

            Spacer()

            if canReplaceSource, let track {
                Button {
                    openReplaceSourceSheet(for: track)
                } label: {
                    ZStack {
                        Circle()
                            .fill(isReplacingCurrentTrack ? theme.accentBright.opacity(0.24) : Color.white.opacity(0.12))
                            .frame(width: 36, height: 36)
                        if isReplacingCurrentTrack {
                            ProgressView()
                                .controlSize(.mini)
                                .tint(theme.accentBright)
                        } else {
                            Image(systemName: "arrow.left.arrow.right")
                                .font(.system(size: 14, weight: .semibold))
                                .foregroundStyle(.white)
                        }
                    }
                }
                .buttonStyle(.plain)
                .accessibilityLabel("替换音源")
            }

            AirPlayButton(tint: .white)
                .frame(width: 36, height: 36)

            Button {
                activeOverlaySheet = .queue
            } label: {
                Image(systemName: "list.bullet")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(.white)
                    .frame(width: 36, height: 36)
                    .background(Circle().fill(Color.white.opacity(0.12)))
            }
            .buttonStyle(.plain)
            .accessibilityLabel("播放队列")
        }
    }

    // MARK: - iPhone Portrait Layout (Swipeable Cover <-> Synced Lyrics)

    private func iPhonePortraitContent(size: CGSize) -> some View {
        VStack(spacing: 12) {
            // Segmented Switcher for Cover / Lyrics
            HStack(spacing: 6) {
                paneChip(title: "封面", selected: compactPane == .cover) {
                    withAnimation { compactPane = .cover }
                }
                paneChip(title: "歌词", selected: compactPane == .lyrics) {
                    withAnimation { compactPane = .lyrics }
                }
            }

            TabView(selection: $compactPane) {
                coverArtView(maxSide: min(size.width - 56, size.height * 0.36))
                    .tag(CompactPane.cover)

                syncedLyricsView
                    .padding(.horizontal, 16)
                    .tag(CompactPane.lyrics)
            }
            .tabViewStyle(.page(indexDisplayMode: .never))

            transportAndUtilityBlock
                .padding(.horizontal, 20)
                .padding(.bottom, 18)
        }
    }

    private func paneChip(title: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(theme.labelFont(12.5, weight: selected ? .bold : .medium))
                .foregroundStyle(selected ? .white : .white.opacity(0.60))
                .padding(.horizontal, 14)
                .padding(.vertical, 5)
                .background(Capsule().fill(selected ? Color.white.opacity(0.18) : Color.clear))
        }
        .buttonStyle(.plain)
    }

    // MARK: - iPad Landscape Side-by-Side Layout

    private func iPadLandscapeContent(size: CGSize) -> some View {
        HStack(spacing: 28) {
            // Left: Artwork + Track Info + Transport + Utility Deck
            VStack(spacing: 18) {
                Spacer(minLength: 4)
                coverArtView(maxSide: min(size.width * 0.33, size.height * 0.42))
                transportAndUtilityBlock
                Spacer(minLength: 4)
            }
            .frame(maxWidth: size.width * 0.46)
            .padding(.leading, 28)
            .padding(.bottom, 18)

            // Right: Live Synced Lyrics / Queue Panel
            VStack(spacing: 12) {
                Picker("右侧面板", selection: $wideRightPane) {
                    ForEach(WideRightPane.allCases) { p in
                        Text(p.rawValue).tag(p)
                    }
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 12)

                if wideRightPane == .lyrics {
                    syncedLyricsView
                } else {
                    let glass = MusicOverlayPalette.fromImmersiveGlass(ambientPalette, accent: theme.accentBright)
                    StageFrostedQueueBody(
                        queue: store.music.queue,
                        currentIndex: store.music.currentIndex,
                        palette: glass,
                        onPlayIndex: { store.playMusicQueueIndex($0) },
                        onRemoveIndex: { store.removeMusicQueueItem(index: $0) }
                    )
                    .padding(.horizontal, 6)
                }
            }
            .padding(14)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(
                RoundedRectangle(cornerRadius: 24, style: .continuous)
                    .fill(Color.white.opacity(0.07))
            )
            .overlay(
                RoundedRectangle(cornerRadius: 24, style: .continuous)
                    .stroke(Color.white.opacity(0.14), lineWidth: 0.9)
            )
            .padding(.trailing, 24)
            .padding(.bottom, 22)
        }
    }

    // MARK: - Cover Art & Track Meta

    private func coverArtView(maxSide: CGFloat) -> some View {
        let side = max(170, maxSide)
        return VStack(spacing: 16) {
            AsyncArtworkImage(
                urlString: track?.imageUrl,
                authHeader: track?.authHeader,
                cornerRadius: 24,
                placeholderIcon: track?.isAudiobook == true ? "book.closed.fill" : "music.note"
            )
            .frame(width: side, height: side)
            .shadow(color: Color.black.opacity(0.45), radius: 26, y: 12)
            .scaleEffect(playback.state.isPlaying ? 1.0 : 0.93)
            .animation(.spring(response: 0.45, dampingFraction: 0.78), value: playback.state.isPlaying)

            HStack(alignment: .center, spacing: 12) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(track?.title ?? "未选择歌曲")
                        .font(theme.headlineFont(21, weight: .bold))
                        .foregroundStyle(.white)
                        .lineLimit(1)
                    if let artistText = track?.artist, !artistText.trimmed.isEmpty, track?.isAudiobook != true {
                        Button(action: handleOpenArtistFromStage) {
                            HStack(spacing: 3) {
                                Text(artistText)
                                    .font(theme.bodyFont(14.5, weight: .medium))
                                    .foregroundStyle(.white.opacity(0.84))
                                    .lineLimit(1)
                                Image(systemName: "chevron.right")
                                    .font(.system(size: 11, weight: .bold))
                                    .foregroundStyle(.white.opacity(0.55))
                            }
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("查看歌手 \(artistText)")
                    } else {
                        Text(track?.artist ?? "Jellyfin 音乐")
                            .font(theme.bodyFont(14.5, weight: .medium))
                            .foregroundStyle(.white.opacity(0.78))
                            .lineLimit(1)
                    }
                }
                Spacer()
                if let track {
                    Button {
                        store.toggleFavorite(track)
                    } label: {
                        Image(systemName: track.isFavorite ? "heart.fill" : "heart")
                            .font(.system(size: 21, weight: .semibold))
                            .foregroundStyle(track.isFavorite ? theme.accentBright : .white.opacity(0.8))
                            .frame(width: 40, height: 40)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("收藏歌曲")
                }
            }
            .padding(.horizontal, 6)

            // 1-line active lyric teaser on cover view
            if !store.activeSubtitleText.isEmpty {
                Text(store.activeSubtitleText)
                    .font(theme.bodyFont(13.5, weight: .medium))
                    .foregroundStyle(.white.opacity(0.86))
                    .lineLimit(1)
                    .onTapGesture {
                        withAnimation { compactPane = .lyrics }
                    }
            }
        }
        .padding(.horizontal, 16)
    }

    // MARK: - Synced Lyrics View

    private var syncedLyricsView: some View {
        VStack(spacing: 10) {
            HStack(spacing: 8) {
                Text("偏移 \(store.subtitleOffsetMs >= 0 ? "+" : "")\(store.subtitleOffsetMs)ms")
                    .font(theme.captionFont(11.5, weight: .semibold))
                    .foregroundStyle(.white.opacity(0.75))
                Button("-500ms") { store.adjustSubtitleOffset(-500) }
                    .font(theme.captionFont(11, weight: .bold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(Capsule().fill(Color.white.opacity(0.12)))
                    .buttonStyle(.plain)
                Button("+500ms") { store.adjustSubtitleOffset(500) }
                    .font(theme.captionFont(11, weight: .bold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(Capsule().fill(Color.white.opacity(0.12)))
                    .buttonStyle(.plain)
                Spacer()
                Button {
                    store.openSubtitleSheet()
                    showingSubtitleMount = true
                } label: {
                    Label("搜索 LRCLIB", systemImage: "magnifyingglass")
                        .font(theme.captionFont(11.5, weight: .semibold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(Capsule().fill(theme.accent.opacity(0.75)))
                }
                .buttonStyle(.plain)
            }

            if store.music.currentLyrics.isEmpty {
                VStack(spacing: 12) {
                    Image(systemName: "text.quote")
                        .font(.system(size: 32, weight: .light))
                        .foregroundStyle(.white.opacity(0.45))
                    Text("当前曲目暂无内嵌歌词")
                        .font(theme.bodyFont(14, weight: .medium))
                        .foregroundStyle(.white.opacity(0.75))
                    if compactPane == .lyrics {
                        Text("轻点空白处返回唱片页")
                            .font(theme.captionFont(11.5))
                            .foregroundStyle(.white.opacity(0.5))
                    }
                    Button {
                        store.openSubtitleSheet()
                        showingSubtitleMount = true
                    } label: {
                        Label("在线匹配同步歌词 (LRCLIB)", systemImage: "sparkles")
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .contentShape(Rectangle())
                .onTapGesture {
                    if compactPane == .lyrics {
                        withAnimation(.easeInOut(duration: 0.22)) {
                            compactPane = .cover
                        }
                    }
                }
            } else {
                // v1.0.16 Anti-Misclick Synced Lyrics:
                // - Tapping anywhere on the lyrics area returns to Cover in portrait (never accidental seek).
                // - Manually scrolling tracks the exact viewport-centered cue and reveals a center hairline
                //   with an explicit "▶ MM:SS" seek pill for 3.2s.
                let cues = store.music.currentLyrics
                GeometryReader { viewportGeo in
                    let viewportCenterY = viewportGeo.size.height * 0.5
                    let edgePadding = max(48, viewportGeo.size.height * 0.38)
                    let activeTargetIdx = centerLyricIndex ?? max(0, min(store.activeSubtitleIndex, cues.count - 1))

                    ZStack {
                        ScrollViewReader { reader in
                            ScrollView(showsIndicators: false) {
                                LazyVStack(alignment: .leading, spacing: 16) {
                                    Spacer().frame(height: edgePadding)
                                    ForEach(Array(cues.enumerated()), id: \.offset) { idx, cue in
                                        let isActive = idx == store.activeSubtitleIndex
                                        let isCenterFocused = isBrowsingLyrics && idx == activeTargetIdx
                                        Text(cue.text)
                                            .font(theme.headlineFont(isActive ? 21 : (isCenterFocused ? 18 : 16), weight: (isActive || isCenterFocused) ? .bold : .medium))
                                            .foregroundStyle(isActive ? .white : (isCenterFocused ? .white.opacity(0.88) : .white.opacity(0.42)))
                                            .frame(maxWidth: .infinity, alignment: .leading)
                                            .padding(.vertical, 2)
                                            .scaleEffect(isActive ? 1.02 : 1.0, anchor: .leading)
                                            .animation(.easeInOut(duration: 0.22), value: isActive)
                                            .background(
                                                GeometryReader { rowGeo in
                                                    Color.clear.preference(
                                                        key: LyricsRowMidYPreferenceKey.self,
                                                        value: [idx: rowGeo.frame(in: .named("lyricsViewport")).midY]
                                                    )
                                                }
                                            )
                                            .id(idx)
                                    }
                                    Spacer().frame(height: edgePadding)
                                }
                                .padding(.horizontal, 6)
                            }
                            .coordinateSpace(name: "lyricsViewport")
                            .contentShape(Rectangle())
                            .onTapGesture {
                                if isBrowsingLyrics {
                                    lyricIdleDismissTask?.cancel()
                                    withAnimation(.easeOut(duration: 0.18)) {
                                        isBrowsingLyrics = false
                                    }
                                } else if compactPane == .lyrics {
                                    withAnimation(.easeInOut(duration: 0.22)) {
                                        compactPane = .cover
                                    }
                                }
                            }
                            .simultaneousGesture(
                                DragGesture(minimumDistance: 8)
                                    .onChanged { _ in
                                        if !isBrowsingLyrics {
                                            withAnimation(.easeOut(duration: 0.15)) {
                                                isBrowsingLyrics = true
                                            }
                                        }
                                        scheduleLyricPreviewAutoDismiss()
                                    }
                                    .onEnded { _ in
                                        if isBrowsingLyrics {
                                            scheduleLyricPreviewAutoDismiss()
                                        }
                                    }
                            )
                            .onPreferenceChange(LyricsRowMidYPreferenceKey.self) { positions in
                                guard !positions.isEmpty else { return }
                                if let closest = positions.min(by: { abs($0.value - viewportCenterY) < abs($1.value - viewportCenterY) })?.key {
                                    if centerLyricIndex != closest {
                                        centerLyricIndex = closest
                                    }
                                }
                            }
                            .onChange(of: store.activeSubtitleIndex) { newIdx in
                                if !isBrowsingLyrics, cues.indices.contains(newIdx) {
                                    withAnimation(.easeInOut(duration: 0.35)) {
                                        reader.scrollTo(newIdx, anchor: .center)
                                    }
                                }
                            }
                        }

                        // Center horizontal guide line + explicit "▶ MM:SS" seek pill while scrolling lyrics
                        if isBrowsingLyrics, cues.indices.contains(activeTargetIdx) {
                            let targetCue = cues[activeTargetIdx]
                            HStack(spacing: 10) {
                                Rectangle()
                                    .fill(
                                        LinearGradient(
                                            colors: [Color.clear, Color.white.opacity(0.32)],
                                            startPoint: .leading,
                                            endPoint: .trailing
                                        )
                                    )
                                    .frame(height: 1)

                                Button {
                                    store.seek(toMs: targetCue.startMs)
                                    lyricIdleDismissTask?.cancel()
                                    withAnimation(.easeOut(duration: 0.18)) {
                                        isBrowsingLyrics = false
                                    }
                                } label: {
                                    HStack(spacing: 4) {
                                        Image(systemName: "play.fill")
                                            .font(.system(size: 10, weight: .bold))
                                        Text(MediaFileParser.formatDurationMs(targetCue.startMs))
                                            .font(.system(size: 11.5, weight: .bold, design: .monospaced))
                                    }
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 11)
                                    .padding(.vertical, 5)
                                    .background(Capsule().fill(Color(hex: "#1E222E").opacity(0.86)))
                                    .overlay(Capsule().stroke(Color.white.opacity(0.32), lineWidth: 0.8))
                                    .shadow(color: Color.black.opacity(0.35), radius: 8, y: 3)
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel("定位到此句歌词播放")
                            }
                            .padding(.horizontal, 4)
                            .transition(.opacity)
                        }
                    }
                }
            }
        }
    }

    // MARK: - Transport & Utility Deck

    private var transportAndUtilityBlock: some View {
        VStack(spacing: 14) {
            // Progress Scrubber
            VStack(spacing: 4) {
                Slider(
                    value: $scrubPositionMs,
                    in: 0...Double(max(playback.state.durationMs, 1000)),
                    onEditingChanged: { editing in
                        isScrubbing = editing
                        if !editing {
                            store.seek(toMs: Int64(scrubPositionMs))
                        }
                    }
                )
                .tint(.white)

                HStack {
                    Text(MediaFileParser.formatDurationMs(Int64(scrubPositionMs)))
                    Spacer()
                    Text(MediaFileParser.formatDurationMs(playback.state.durationMs))
                }
                .font(.system(size: 11.5, weight: .medium, design: .monospaced))
                .foregroundStyle(.white.opacity(0.72))
            }

            // Main Transport Row
            HStack(spacing: 22) {
                Button {
                    store.setMusicPlayMode(store.music.playMode.nextMode)
                } label: {
                    Image(systemName: store.music.playMode.systemIcon)
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundStyle(.white.opacity(0.84))
                        .frame(width: 40, height: 40)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(store.music.playMode.displayLabel)

                Button {
                    store.previous()
                } label: {
                    Image(systemName: "backward.fill")
                        .font(.system(size: 24, weight: .semibold))
                        .foregroundStyle(.white)
                        .frame(width: 48, height: 48)
                }
                .buttonStyle(.plain)

                Button {
                    store.togglePlayPause()
                } label: {
                    Image(systemName: playback.state.isPlaying ? "pause.fill" : "play.fill")
                        .font(.system(size: 26, weight: .bold))
                        .foregroundStyle(Color(hex: "#14161F"))
                        .frame(width: 64, height: 64)
                        .background(Circle().fill(Color.white))
                        .shadow(color: Color.black.opacity(0.32), radius: 14, y: 6)
                }
                .buttonStyle(.plain)

                Button {
                    store.next()
                } label: {
                    Image(systemName: "forward.fill")
                        .font(.system(size: 24, weight: .semibold))
                        .foregroundStyle(.white)
                        .frame(width: 48, height: 48)
                }
                .buttonStyle(.plain)

                Button {
                    if let track {
                        store.instantMix(track)
                        store.toastMessage = "已启动相似歌曲漫游"
                    }
                } label: {
                    Image(systemName: "dot.radiowaves.left.and.right")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundStyle(.white.opacity(0.84))
                        .frame(width: 40, height: 40)
                }
                .buttonStyle(.plain)
                .disabled(track == nil)
                .accessibilityLabel("漫游电台")
            }

            // Utility Deck (5 actions)
            HStack(spacing: 8) {
                StageUtilityDeckButton(
                    icon: "timer",
                    label: store.music.sleepTimerRemainingSec > 0 ? "\(store.music.sleepTimerRemainingSec / 60)m" : "定时",
                    isActive: store.music.sleepTimerRemainingSec > 0 || store.settings.musicPlaybackSchedule.hasActiveRule,
                    activeTint: theme.accentBright
                ) {
                    activeOverlaySheet = .timerAndSpeed(.sleepTimer)
                }

                StageUtilityDeckButton(
                    icon: "gauge.medium",
                    label: String(format: "%.2gx", store.music.playbackSpeed),
                    isActive: abs(store.music.playbackSpeed - 1.0) > 0.03,
                    activeTint: theme.secondary
                ) {
                    activeOverlaySheet = .timerAndSpeed(.speed)
                }

                StageUtilityDeckButton(
                    icon: "text.quote",
                    label: "歌词",
                    isActive: !store.music.currentLyrics.isEmpty,
                    activeTint: theme.secondary
                ) {
                    store.openSubtitleSheet()
                    showingSubtitleMount = true
                }

                StageUtilityDeckButton(
                    icon: "music.note.list",
                    label: "加歌单",
                    isEnabled: track != nil
                ) {
                    if let track { activeOverlaySheet = .addToPlaylist(track) }
                }

                StageUtilityDeckButton(
                    icon: "list.bullet",
                    label: "队列(\(store.music.queue.count))",
                    isActive: activeOverlaySheet == .queue,
                    activeTint: theme.accentBright
                ) {
                    activeOverlaySheet = .queue
                }
            }
        }
    }

    // MARK: - Frosted Overlay Sheet Content

    @ViewBuilder
    private func sheetHeader(palette: MusicOverlayPalette) -> some View {
        switch activeOverlaySheet {
        case .queue:
            StageSheetTitleHeader(
                title: "播放队列",
                subtitle: "共 \(store.music.queue.count) 首",
                palette: palette,
                onClose: { activeOverlaySheet = nil }
            ) {
                StagePlayModeGlassPill(playMode: store.music.playMode, palette: palette) {
                    store.setMusicPlayMode(store.music.playMode.nextMode)
                }
            }
        case .timerAndSpeed:
            StageSheetTitleHeader(
                title: "定时与倍速",
                subtitle: "睡眠定时 · 每日计划 · 播放速度",
                palette: palette,
                onClose: { activeOverlaySheet = nil }
            )
        case .addToPlaylist(let t):
            StageSheetTitleHeader(
                title: "添加到歌单",
                subtitle: "\(t.title) · \(t.artist)",
                palette: palette,
                onClose: { activeOverlaySheet = nil }
            )
        case .selectArtist(let candidates):
            StageSheetTitleHeader(
                title: "查看歌手主页",
                subtitle: "共 \(candidates.count) 位合作歌手",
                palette: palette,
                onClose: dismissActiveSheet
            )
        case .replaceSource:
            StageSheetTitleHeader(
                title: "替换音源",
                subtitle: store.trackSourceReplace.candidates.isEmpty
                    ? "检索外部候选音源并独立试听"
                    : "找到 \(store.trackSourceReplace.candidates.count) 个候选音源",
                palette: palette,
                onClose: dismissActiveSheet
            )
        case .none:
            EmptyView()
        }
    }

    @ViewBuilder
    private func sheetBody(palette: MusicOverlayPalette) -> some View {
        switch activeOverlaySheet {
        case .queue:
            StageFrostedQueueBody(
                queue: store.music.queue,
                currentIndex: store.music.currentIndex,
                palette: palette,
                onPlayIndex: { store.playMusicQueueIndex($0) },
                onRemoveIndex: { store.removeMusicQueueItem(index: $0) }
            )
        case .timerAndSpeed(let initialTab):
            MusicTimerAndSpeedContent(selectedTab: initialTab, frosted: true)
        case .addToPlaylist(let t):
            ScrollView {
                LazyVStack(spacing: 8) {
                    if store.music.playlists.isEmpty {
                        Text("暂无 Jellyfin 歌单，请在音乐库中新建。")
                            .font(theme.bodyFont(13.5))
                            .foregroundStyle(palette.textSecondary)
                            .padding(.top, 24)
                    } else {
                        ForEach(store.music.playlists) { pl in
                            Button {
                                store.addToMusicPlaylist(playlistId: pl.id, tracks: [t])
                                activeOverlaySheet = nil
                            } label: {
                                HStack {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(pl.name)
                                            .font(theme.bodyFont(14, weight: .semibold))
                                            .foregroundStyle(palette.textPrimary)
                                        Text("\(pl.songCount) 首歌曲")
                                            .font(theme.captionFont(11.5))
                                            .foregroundStyle(palette.textSecondary)
                                    }
                                    Spacer()
                                    Image(systemName: "plus.circle.fill")
                                        .foregroundStyle(palette.accent)
                                }
                                .padding(12)
                                .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(palette.cardBg))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
        case .selectArtist(let candidates):
            ScrollView {
                LazyVStack(spacing: 8) {
                    ForEach(candidates, id: \.self) { artistName in
                        Button {
                            dismissActiveSheet()
                            store.openArtistByNameFromPlayer(artistName)
                        } label: {
                            HStack(spacing: 12) {
                                Image(systemName: "person.circle.fill")
                                    .font(.system(size: 22))
                                    .foregroundStyle(palette.accent)
                                Text(artistName)
                                    .font(theme.bodyFont(15, weight: .semibold))
                                    .foregroundStyle(palette.textPrimary)
                                Spacer()
                                Image(systemName: "chevron.right")
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundStyle(palette.textSecondary)
                            }
                            .padding(14)
                            .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(palette.cardBg))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        case .replaceSource(let target):
            TrackSourceReplaceSheetBody(
                targetTrack: target,
                replaceState: store.trackSourceReplace,
                palette: palette,
                onQueryChange: { store.updateReplaceSourceQuery($0) },
                onSearch: { store.searchReplacementCandidates($0) },
                onSelectSourceGroup: { store.selectReplaceSourceGroup($0) },
                onTogglePreview: { store.togglePreviewReplacementCandidate($0) },
                onConfirmReplace: { targetTrack, candidate in
                    store.submitTrackSourceReplacement(targetTrack: targetTrack, candidate: candidate)
                }
            )
        case .none:
            EmptyView()
        }
    }
}
