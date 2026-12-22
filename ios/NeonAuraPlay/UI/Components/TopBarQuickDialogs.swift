import SwiftUI
import UIKit
import NeonAuraCore

// MARK: - Quick Search Dialog

struct QuickSearchDialog: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    @State private var query = ""

    var body: some View {
        NavigationStack {
            VStack(spacing: 12) {
                NeonSearchField(
                    text: $query,
                    placeholder: searchPlaceholder,
                    onSubmit: performSearch,
                    onClear: performSearch
                )
                .padding(.horizontal, 16)
                .padding(.top, 8)

                ScrollView {
                    LazyVStack(spacing: 8) {
                        if store.appMode == .MUSIC {
                            musicResults
                        } else if store.videoSubMode == .KTV {
                            ktvResults
                        } else {
                            cinemaResults
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.bottom, 20)
                }
            }
            .background(theme.background.ignoresSafeArea())
            .navigationTitle("快捷搜索")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("搜索") { performSearch() }
                        .disabled(query.trimmed.isEmpty)
                }
            }
        }
        .onAppear {
            if store.appMode == .MUSIC {
                query = store.music.searchQuery
            } else if store.videoSubMode == .KTV {
                query = store.discover.searchQuery
            } else {
                query = store.videoHub.jellyfinSearchQuery
            }
        }
    }

    private var searchPlaceholder: String {
        if store.appMode == .MUSIC { return "搜索 Jellyfin 音乐、艺人、专辑..." }
        if store.videoSubMode == .KTV { return "搜索 OpenList K歌 MV 曲库..." }
        return "搜索 Jellyfin 影视或本地视频..."
    }

    private func performSearch() {
        let q = query.trimmed
        if store.appMode == .MUSIC {
            store.searchMusic(q)
        } else if store.videoSubMode == .KTV {
            store.searchSongs(q)
        } else {
            store.searchJellyfinVideo(q)
            store.setLocalSearch(q)
        }
    }

    @ViewBuilder
    private var musicResults: some View {
        if store.music.isLoading {
            ProgressView("正在搜索音乐...").padding(.top, 24)
        } else if store.music.tracks.isEmpty {
            NeonEmptyStateView(icon: "music.magnifyingglass", title: "暂无匹配曲目", message: "输入歌名、歌手或专辑关键词开始搜索。")
        } else {
            ForEach(store.music.tracks.prefix(40)) { track in
                HStack(spacing: 10) {
                    AsyncArtworkImage(urlString: track.imageUrl, authHeader: track.authHeader, cornerRadius: 8)
                        .frame(width: 44, height: 44)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(track.title)
                            .font(theme.bodyFont(14, weight: .semibold))
                            .foregroundStyle(theme.textPrimary)
                            .lineLimit(1)
                        Text("\(track.artist)\(track.album.isEmpty ? "" : " · \(track.album)")")
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.textSecondary)
                            .lineLimit(1)
                    }
                    Spacer()
                    Button("播放") {
                        store.playMusic(track, queue: store.music.tracks)
                        dismiss()
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                }
                .neonCard(padding: 10)
            }
        }
    }

    @ViewBuilder
    private var ktvResults: some View {
        if store.discover.isLoading {
            ProgressView("正在搜索曲库...").padding(.top, 24)
        } else if store.visibleDiscoverItems.filter(\.isVideo).isEmpty {
            NeonEmptyStateView(icon: "music.mic", title: "暂无匹配 MV", message: "输入歌名或歌手搜索 OpenList 曲库。")
        } else {
            ForEach(store.visibleDiscoverItems.filter(\.isVideo).prefix(40)) { item in
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(item.title)
                            .font(theme.bodyFont(14, weight: .semibold))
                            .foregroundStyle(theme.textPrimary)
                            .lineLimit(1)
                        Text(item.artist)
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.textSecondary)
                            .lineLimit(1)
                    }
                    Spacer()
                    Button("点歌") {
                        store.enqueueSong(item)
                        store.toastMessage = "已点歌《\(item.title)》"
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                    Button("顶歌") {
                        store.enqueueSong(item, pinToTop: true)
                        store.toastMessage = "已置顶点歌《\(item.title)》"
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.secondary))
                }
                .neonCard(padding: 10)
            }
        }
    }

    @ViewBuilder
    private var cinemaResults: some View {
        if store.videoHub.isLoadingJellyfin {
            ProgressView("正在搜索影视...").padding(.top, 24)
        } else if store.videoHub.jellyfinItems.isEmpty && store.filteredLocalVideos.isEmpty {
            NeonEmptyStateView(icon: "film", title: "暂无匹配影片", message: "搜索 Jellyfin 影视或本地已导入视频。")
        } else {
            ForEach(store.videoHub.jellyfinItems.prefix(30)) { item in
                HStack(spacing: 10) {
                    AsyncArtworkImage(urlString: item.imageUrl, authHeader: item.authHeader, cornerRadius: 8, placeholderIcon: "film")
                        .frame(width: 44, height: 60)
                    VStack(alignment: .leading, spacing: 3) {
                        Text(item.title)
                            .font(theme.bodyFont(14, weight: .semibold))
                            .foregroundStyle(theme.textPrimary)
                            .lineLimit(1)
                        Text(item.displaySubtitle)
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.textSecondary)
                            .lineLimit(1)
                    }
                    Spacer()
                    Button(item.isSeries ? "查看剧集" : "播放") {
                        store.playJellyfinVideo(item)
                        dismiss()
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                }
                .neonCard(padding: 10)
            }

            ForEach(store.filteredLocalVideos.prefix(20)) { video in
                HStack(spacing: 10) {
                    Image(systemName: "folder.fill")
                        .foregroundStyle(theme.secondary)
                        .frame(width: 36, height: 36)
                        .background(RoundedRectangle(cornerRadius: 8).fill(theme.secondarySoft))
                    VStack(alignment: .leading, spacing: 2) {
                        Text(video.title)
                            .font(theme.bodyFont(14, weight: .semibold))
                            .foregroundStyle(theme.textPrimary)
                            .lineLimit(1)
                        Text("本地 · \(video.folderName)")
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.textSecondary)
                    }
                    Spacer()
                    Button("播放") {
                        store.playLocalVideo(video)
                        dismiss()
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                }
                .neonCard(padding: 10)
            }
        }
    }
}

// MARK: - LAN QR Dialog

struct LanQrDialog: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 18) {
                    HStack {
                        NeonStatusBadge(
                            text: store.lanState.isRunning ? "局域网服务运行中" : "服务未启动",
                            color: store.lanState.isRunning ? theme.success : theme.textMuted,
                            icon: store.lanState.isRunning ? "wifi" : "wifi.slash"
                        )
                        Spacer()
                        if store.lanState.isRunning {
                            NeonStatusBadge(
                                text: "\(store.lanState.guestCount) 位宾客在线",
                                color: theme.secondary,
                                icon: "person.2.fill"
                            )
                        }
                    }

                    if store.lanState.isRunning, !store.lanState.url.isEmpty {
                        VStack(spacing: 14) {
                            if let qr = QRCodeRenderer.image(for: store.lanState.url, size: 240) {
                                Image(uiImage: qr)
                                    .interpolation(.none)
                                    .resizable()
                                    .scaledToFit()
                                    .frame(width: 220, height: 220)
                                    .padding(16)
                                    .background(
                                        RoundedRectangle(cornerRadius: 20, style: .continuous)
                                            .fill(Color.white)
                                    )
                            }

                            Text("同一 Wi-Fi 下手机扫码即开网页点歌台")
                                .font(theme.bodyFont(14, weight: .semibold))
                                .foregroundStyle(theme.textPrimary)

                            Text(store.lanState.url)
                                .font(.system(size: 13, weight: .medium, design: .monospaced))
                                .foregroundStyle(theme.secondary)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(
                                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                                        .fill(theme.surfaceElevated)
                                )

                            if !store.settings.lanRoomPasscode.isEmpty {
                                NeonStatusBadge(
                                    text: "房间口令: \(store.settings.lanRoomPasscode)",
                                    color: theme.tertiary,
                                    icon: "lock.fill"
                                )
                            }

                            HStack(spacing: 12) {
                                Button {
                                    UIPasteboard.general.string = store.lanState.url
                                    store.toastMessage = "已复制点歌台链接"
                                } label: {
                                    Label("复制链接", systemImage: "doc.on.doc")
                                }
                                .buttonStyle(NeonSecondaryButtonStyle())

                                Button {
                                    store.stopLAN()
                                } label: {
                                    Label("停止服务", systemImage: "stop.circle")
                                }
                                .buttonStyle(NeonSecondaryButtonStyle(tint: theme.error))
                            }
                        }
                        .frame(maxWidth: .infinity)
                        .neonCard(padding: 18)
                    } else {
                        NeonEmptyStateView(
                            icon: "qrcode",
                            title: "局域网网页点歌未启动",
                            message: "启动后同局域网设备扫码即可通过浏览器搜索曲库、点歌、顶歌与切歌（需保持应用在前台运行）。",
                            actionTitle: "立即启动点歌服务"
                        ) {
                            store.startLAN()
                        }
                    }

                    Text("说明：受 iOS 后台策略限制，局域网点歌 HTTP 服务在应用处于前台活跃时持续提供访问。")
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textMuted)
                        .multilineTextAlignment(.center)
                }
                .padding(18)
            }
            .background(theme.background.ignoresSafeArea())
            .navigationTitle("局域网扫码点歌")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { dismiss() }
                }
            }
        }
    }
}

// MARK: - Library Picker Dialog

struct LibraryPickerDialog: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(spacing: 10) {
                    if store.appMode == .MUSIC {
                        libraryRow(
                            title: "全部音乐与音频库",
                            badge: "全部",
                            icon: "music.note.house.fill",
                            selected: store.music.selectedLibraryId == nil
                        ) {
                            store.selectMusicLibrary(id: nil)
                            dismiss()
                        }

                        ForEach(store.music.libraries) { lib in
                            libraryRow(
                                title: lib.name,
                                badge: lib.typeBadge,
                                icon: lib.isAudiobook ? "book.closed.fill" : "music.note.list",
                                selected: store.music.selectedLibraryId == lib.id
                            ) {
                                store.selectMusicLibrary(id: lib.id)
                                dismiss()
                            }
                        }
                    } else {
                        libraryRow(
                            title: "全部影视媒体库",
                            badge: "全部",
                            icon: "film.stack",
                            selected: store.videoHub.selectedJellyfinLibraryId == nil
                        ) {
                            store.selectVideoLibrary(id: nil)
                            dismiss()
                        }

                        ForEach(store.videoHub.jellyfinLibraries) { lib in
                            libraryRow(
                                title: lib.name,
                                badge: lib.typeBadge,
                                icon: "tv",
                                selected: store.videoHub.selectedJellyfinLibraryId == lib.id
                            ) {
                                store.selectVideoLibrary(id: lib.id)
                                dismiss()
                            }
                        }
                    }
                }
                .padding(16)
            }
            .background(theme.background.ignoresSafeArea())
            .navigationTitle(store.appMode == .MUSIC ? "选择音乐媒体库" : "选择影视媒体库")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
            }
        }
    }

    private func libraryRow(title: String, badge: String, icon: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon)
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(selected ? theme.accent : theme.textSecondary)
                    .frame(width: 36, height: 36)
                    .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(selected ? theme.accentSoft : theme.surfaceElevated))

                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(theme.bodyFont(14.5, weight: .semibold))
                        .foregroundStyle(theme.textPrimary)
                    Text(badge)
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                }

                Spacer()

                if selected {
                    Image(systemName: "checkmark.circle.fill")
                        .foregroundStyle(theme.accent)
                        .font(.system(size: 18))
                }
            }
            .neonCard(elevated: selected, padding: 12)
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Subtitle & Lyrics Mount Dialog

struct SubtitleMountDialog: View {
    @EnvironmentObject private var store: NeonAuraStore
    @EnvironmentObject private var playback: PlaybackStateObserver
    @EnvironmentObject private var platform: IOSPlatformServices
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    @State private var query = ""
    @State private var showingLocalSubtitlePicker = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    // Offset & Font Size controls
                    VStack(alignment: .leading, spacing: 12) {
                        NeonSectionHeader(title: "时间轴偏移与字号", icon: "textformat.size")

                        HStack(spacing: 8) {
                            Text("偏移: \(store.subtitleOffsetMs >= 0 ? "+" : "")\(store.subtitleOffsetMs) ms")
                                .font(theme.bodyFont(13, weight: .semibold))
                                .foregroundStyle(theme.textPrimary)
                            Spacer()
                            Button("-500ms") { store.adjustSubtitleOffset(-500) }
                                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                            Button("归零") { store.adjustSubtitleOffset(-store.subtitleOffsetMs) }
                                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                            Button("+500ms") { store.adjustSubtitleOffset(500) }
                                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                        }

                        HStack(spacing: 10) {
                            Text("字号 \(Int(store.settings.subtitleFontSizeSp))pt")
                                .font(theme.captionFont(12.5))
                                .foregroundStyle(theme.textSecondary)
                                .frame(width: 72, alignment: .leading)
                            Slider(
                                value: Binding(
                                    get: { store.settings.subtitleFontSizeSp },
                                    set: { val in store.editSettings { $0.subtitleFontSizeSp = val } }
                                ),
                                in: 16...44,
                                step: 1
                            )
                            .tint(theme.accent)
                        }
                    }
                    .neonCard()

                    // Embedded tracks (when in video mode)
                    if !playback.state.subtitleTracks.isEmpty {
                        VStack(alignment: .leading, spacing: 10) {
                            NeonSectionHeader(title: "内嵌字幕轨道", icon: "captions.bubble")
                            Button {
                                store.selectSubtitleTrack(id: nil)
                            } label: {
                                HStack {
                                    Text("关闭内嵌字幕")
                                        .font(theme.bodyFont(13.5))
                                        .foregroundStyle(theme.textPrimary)
                                    Spacer()
                                    if !playback.state.subtitleTracks.contains(where: \.isSelected) {
                                        Image(systemName: "checkmark").foregroundStyle(theme.accent)
                                    }
                                }
                                .padding(.vertical, 6)
                            }
                            .buttonStyle(.plain)

                            ForEach(playback.state.subtitleTracks) { track in
                                Button {
                                    store.selectSubtitleTrack(id: track.id)
                                } label: {
                                    HStack {
                                        Text(track.label.isEmpty ? "轨道 \(track.trackIndex)" : track.label)
                                            .font(theme.bodyFont(13.5))
                                            .foregroundStyle(theme.textPrimary)
                                        if let lang = track.language, !lang.isEmpty {
                                            NeonStatusBadge(text: lang, color: theme.secondary)
                                        }
                                        Spacer()
                                        if track.isSelected {
                                            Image(systemName: "checkmark").foregroundStyle(theme.accent)
                                        }
                                    }
                                    .padding(.vertical, 6)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .neonCard()
                    }

                    // Local mount & Online LRCLIB / OpenList search
                    VStack(alignment: .leading, spacing: 12) {
                        NeonSectionHeader(
                            title: "挂载外部字幕 / 搜索歌词",
                            subtitle: "支持 OpenList 同目录、全局检索、LRCLIB 在线与本地 LRC/SRT/VTT/ASS",
                            icon: "magnifyingglass"
                        ) {
                            Button {
                                showingLocalSubtitlePicker = true
                            } label: {
                                Label("本地导入", systemImage: "folder")
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.secondary))
                        }

                        HStack(spacing: 8) {
                            NeonSearchField(
                                text: $query,
                                placeholder: "输入歌名或影片名搜索字幕/歌词...",
                                onSubmit: { store.searchSubtitles(query) }
                            )
                            Button("搜索") {
                                store.searchSubtitles(query)
                            }
                            .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                        }

                        if let status = store.subtitleSheet.statusMessage, !status.isEmpty {
                            Text(status)
                                .font(theme.captionFont(12))
                                .foregroundStyle(theme.textSecondary)
                        }

                        if store.subtitleSheet.isSearching {
                            HStack {
                                ProgressView()
                                Text("正在多源检索字幕与歌词...")
                                    .font(theme.bodyFont(13))
                                    .foregroundStyle(theme.textSecondary)
                            }
                            .padding(.vertical, 12)
                        } else if store.subtitleSheet.candidates.isEmpty {
                            Text("点击「搜索」以查找同目录字幕、OpenList 字幕或 LRCLIB 在线同步歌词。")
                                .font(theme.captionFont(12.5))
                                .foregroundStyle(theme.textMuted)
                                .padding(.vertical, 8)
                        } else {
                            ForEach(store.subtitleSheet.candidates) { candidate in
                                HStack(spacing: 10) {
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(candidate.title)
                                            .font(theme.bodyFont(13.5, weight: .semibold))
                                            .foregroundStyle(theme.textPrimary)
                                            .lineLimit(1)
                                        HStack(spacing: 6) {
                                            NeonStatusBadge(
                                                text: candidate.format.uppercased(),
                                                color: theme.secondary
                                            )
                                            Text(sourceLabel(candidate.sourceType))
                                                .font(theme.captionFont(11.5))
                                                .foregroundStyle(theme.textSecondary)
                                            if !candidate.artist.isEmpty {
                                                Text("· \(candidate.artist)")
                                                    .font(theme.captionFont(11.5))
                                                    .foregroundStyle(theme.textMuted)
                                                    .lineLimit(1)
                                            }
                                        }
                                    }
                                    Spacer()
                                    Button("挂载") {
                                        store.selectSubtitle(candidate)
                                        store.toastMessage = "已挂载字幕: \(candidate.title)"
                                        dismiss()
                                    }
                                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                                }
                                .padding(10)
                                .background(
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .fill(theme.surfaceElevated)
                                )
                            }
                        }
                    }
                    .neonCard()
                }
                .padding(16)
            }
            .background(theme.background.ignoresSafeArea())
            .navigationTitle("字幕与歌词管理")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") {
                        store.closeSubtitleSheet()
                        dismiss()
                    }
                }
            }
            .sheet(isPresented: $showingLocalSubtitlePicker) {
                LocalFilePicker(subtitlesOnly: true) { urls in
                    showingLocalSubtitlePicker = false
                    guard let first = urls.first else { return }
                    Task {
                        do {
                            let loaded = try platform.importer.readSubtitle(first)
                            try await store.setExternalSubtitle(loaded.text, format: loaded.format, source: "LOCAL_CACHE")
                            store.toastMessage = "已挂载本地字幕: \(first.lastPathComponent)"
                            dismiss()
                        } catch {
                            store.errorMessage = error.localizedDescription
                        }
                    }
                } onCancel: {
                    showingLocalSubtitlePicker = false
                }
            }
        }
        .onAppear {
            if query.isEmpty {
                query = store.subtitleSheet.query.isEmpty
                    ? (store.appMode == .MUSIC
                        ? "\(store.music.currentTrack?.artist ?? "") \(store.music.currentTrack?.title ?? "")".trimmed
                        : (store.currentCachedSong?.title ?? store.videoHub.currentVideo?.title ?? ""))
                    : store.subtitleSheet.query
            }
        }
    }

    private func sourceLabel(_ type: SubtitleSourceType) -> String {
        switch type {
        case .OPENLIST_SAME_DIR: return "同目录"
        case .OPENLIST_SEARCH: return "网盘搜索"
        case .LRCLIB_ONLINE: return "LRCLIB"
        case .LOCAL_CACHE: return "本地"
        }
    }
}
