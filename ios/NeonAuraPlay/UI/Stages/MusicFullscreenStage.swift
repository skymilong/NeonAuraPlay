import SwiftUI
import NeonAuraCore

struct MusicFullscreenStage: View {
    @EnvironmentObject private var store: NeonAuraStore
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
    @State private var lyricPreviewIndex: Int? = nil
    @State private var lyricIdleDismissTask: Task<Void, Never>? = nil

    private var track: JellyfinTrack? { store.music.currentTrack }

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
            try? await Task.sleep(nanoseconds: 3_000_000_000)
            guard !Task.isCancelled else { return }
            await MainActor.run {
                withAnimation(.easeOut(duration: 0.2)) {
                    lyricPreviewIndex = nil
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
                    isPlaying: store.playerState.isPlaying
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

                // Exclusive Frosted Sheet Host (Queue / Timer & Speed / Add to Playlist)
                StageFrostedSheetHost(
                    isPresented: activeOverlaySheet != nil,
                    isWide: isWideLandscape,
                    ambientPalette: ambientPalette,
                    fixedHeightFraction: activeOverlaySheet == .queue ? 0.68 : 0.62,
                    onDismiss: { activeOverlaySheet = nil }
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
            scrubPositionMs = Double(store.playerState.positionMs)
        }
        .onChange(of: store.playerState.positionMs) { newPos in
            if !isScrubbing {
                scrubPositionMs = Double(newPos)
            }
        }
    }

    // MARK: - Top Bar

    private var topBar: some View {
        HStack(spacing: 12) {
            Button {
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
                    Text(track?.isAudiobook == true ? "有声书播放" : "正在播放")
                        .font(theme.labelFont(12, weight: .semibold))
                        .foregroundStyle(.white.opacity(0.82))
                    if let fmt = MediaFileParser.formatShortContainer(track?.container, preferAudio: true) {
                        Text(fmt)
                            .font(.system(size: 10, weight: .bold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 1.5)
                            .background(Capsule().fill(Color.white.opacity(0.16)))
                    }
                }
                if let album = track?.album, !album.isEmpty {
                    Text(album)
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(.white.opacity(0.65))
                        .lineLimit(1)
                }
            }

            Spacer()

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
            .scaleEffect(store.playerState.isPlaying ? 1.0 : 0.93)
            .animation(.spring(response: 0.45, dampingFraction: 0.78), value: store.playerState.isPlaying)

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
                    Button {
                        store.openSubtitleSheet()
                        showingSubtitleMount = true
                    } label: {
                        Label("在线匹配同步歌词 (LRCLIB)", systemImage: "sparkles")
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                // v1.0.16 Anti-Misclick Synced Lyrics:
                // - Tapping anywhere on the lyrics area returns to Cover in portrait (never accidental seek).
                // - Dragging/long-pressing or stepping reveals a center seek guide with explicit "▶ MM:SS" button.
                let cues = store.music.currentLyrics
                ZStack {
                    ScrollViewReader { reader in
                        ScrollView(showsIndicators: false) {
                            LazyVStack(alignment: .leading, spacing: 14) {
                                Spacer().frame(height: 36)
                                ForEach(Array(cues.enumerated()), id: \.offset) { idx, cue in
                                    let isActive = idx == store.activeSubtitleIndex
                                    let isPreview = idx == lyricPreviewIndex
                                    Text(cue.text)
                                        .font(theme.headlineFont(isActive ? 21 : (isPreview ? 18 : 16), weight: (isActive || isPreview) ? .bold : .medium))
                                        .foregroundStyle(isActive ? .white : (isPreview ? .white.opacity(0.88) : .white.opacity(0.44)))
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                        .padding(.vertical, 2)
                                        .scaleEffect(isActive ? 1.02 : 1.0, anchor: .leading)
                                        .animation(.easeInOut(duration: 0.22), value: isActive)
                                        .contentShape(Rectangle())
                                        .onTapGesture {
                                            if lyricPreviewIndex != nil {
                                                withAnimation(.easeOut(duration: 0.18)) {
                                                    lyricPreviewIndex = nil
                                                }
                                                lyricIdleDismissTask?.cancel()
                                            } else if compactPane == .lyrics {
                                                withAnimation(.easeInOut(duration: 0.22)) {
                                                    compactPane = .cover
                                                }
                                            }
                                        }
                                        .onLongPressGesture(minimumDuration: 0.22) {
                                            withAnimation(.easeInOut(duration: 0.18)) {
                                                lyricPreviewIndex = idx
                                                reader.scrollTo(idx, anchor: .center)
                                            }
                                            scheduleLyricPreviewAutoDismiss()
                                        }
                                        .id(idx)
                                }
                                Spacer().frame(height: 80)
                            }
                            .padding(.horizontal, 6)
                        }
                        .simultaneousGesture(
                            DragGesture(minimumDistance: 12)
                                .onChanged { value in
                                    let base = lyricPreviewIndex ?? max(0, store.activeSubtitleIndex)
                                    let deltaLines = Int((-value.translation.height) / 38.0)
                                    let candidate = min(max(0, base + deltaLines), max(0, cues.count - 1))
                                    if lyricPreviewIndex != candidate {
                                        lyricPreviewIndex = candidate
                                    }
                                    scheduleLyricPreviewAutoDismiss()
                                }
                        )
                        .onChange(of: store.activeSubtitleIndex) { newIdx in
                            if lyricPreviewIndex == nil, cues.indices.contains(newIdx) {
                                withAnimation(.easeInOut(duration: 0.35)) {
                                    reader.scrollTo(newIdx, anchor: .center)
                                }
                            }
                        }
                    }

                    // Center horizontal guide line + explicit "▶ MM:SS" seek pill while browsing lyrics
                    if let previewIdx = lyricPreviewIndex, cues.indices.contains(previewIdx) {
                        let targetCue = cues[previewIdx]
                        HStack(spacing: 10) {
                            Rectangle()
                                .fill(Color.white.opacity(0.28))
                                .frame(height: 1)

                            Button {
                                store.seek(toMs: targetCue.startMs)
                                lyricIdleDismissTask?.cancel()
                                withAnimation(.easeOut(duration: 0.18)) {
                                    lyricPreviewIndex = nil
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
                                .background(Capsule().fill(theme.accent.opacity(0.92)))
                                .shadow(color: Color.black.opacity(0.35), radius: 8, y: 3)
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.horizontal, 4)
                        .transition(.opacity)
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
                    in: 0...Double(max(store.playerState.durationMs, 1000)),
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
                    Text(MediaFileParser.formatDurationMs(store.playerState.durationMs))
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
                    Image(systemName: store.playerState.isPlaying ? "pause.fill" : "play.fill")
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
                onClose: { activeOverlaySheet = nil }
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
                            activeOverlaySheet = nil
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
        case .none:
            EmptyView()
        }
    }
}
