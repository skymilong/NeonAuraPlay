import SwiftUI
import UserNotifications
import NeonAuraCore

// MARK: - Create Playlist Dialog

struct CreatePlaylistDialog: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    var seedTracks: [JellyfinTrack] = []
    @State private var name = ""
    @State private var isPublic = false
    @State private var overview = ""

    private let maxOverviewLength = 120

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    Text("新建 Jellyfin 歌单")
                        .font(theme.titleFont(16, weight: .bold))
                        .foregroundStyle(theme.textPrimary)

                    VStack(alignment: .leading, spacing: 6) {
                        Text("歌单名称")
                            .font(theme.captionFont(12, weight: .semibold))
                            .foregroundStyle(theme.textSecondary)
                        TextField("输入歌单名称（例如：深夜驾驶 / 运动燃曲）", text: $name)
                            .font(theme.bodyFont(14.5))
                            .foregroundStyle(theme.textPrimary)
                            .padding(12)
                            .background(
                                RoundedRectangle(cornerRadius: theme.inputCorner, style: .continuous)
                                    .fill(theme.surfaceElevated)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: theme.inputCorner, style: .continuous)
                                    .stroke(theme.border, lineWidth: theme.borderWidth)
                            )
                    }

                    // Privacy Selector (v1.0.6)
                    VStack(alignment: .leading, spacing: 8) {
                        Text("可见范围")
                            .font(theme.captionFont(12, weight: .semibold))
                            .foregroundStyle(theme.textSecondary)

                        HStack(spacing: 10) {
                            privacyOptionCard(
                                title: "私有歌单",
                                subtitle: "仅当前账号可见与管理",
                                icon: "lock.fill",
                                selected: !isPublic
                            ) {
                                isPublic = false
                            }
                            privacyOptionCard(
                                title: "共享歌单",
                                subtitle: "同服务器其他用户可浏览",
                                icon: "person.2.fill",
                                selected: isPublic
                            ) {
                                isPublic = true
                            }
                        }
                    }

                    // Optional Overview (v1.0.6, max 120 chars)
                    VStack(alignment: .leading, spacing: 6) {
                        HStack {
                            Text("歌单简介（可选）")
                                .font(theme.captionFont(12, weight: .semibold))
                                .foregroundStyle(theme.textSecondary)
                            Spacer()
                            Text("\(overview.count)/\(maxOverviewLength)")
                                .font(theme.captionFont(11))
                                .foregroundStyle(theme.textMuted)
                        }
                        TextField("写一段简短描述，方便回忆歌单风格...", text: $overview, axis: .vertical)
                            .lineLimit(2...4)
                            .font(theme.bodyFont(13.5))
                            .foregroundStyle(theme.textPrimary)
                            .padding(12)
                            .background(
                                RoundedRectangle(cornerRadius: theme.inputCorner, style: .continuous)
                                    .fill(theme.surfaceElevated)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: theme.inputCorner, style: .continuous)
                                    .stroke(theme.border, lineWidth: theme.borderWidth)
                            )
                            .onChange(of: overview) { val in
                                if val.count > maxOverviewLength {
                                    overview = String(val.prefix(maxOverviewLength))
                                }
                            }
                    }

                    if !seedTracks.isEmpty {
                        Text("将自动加入 \(seedTracks.count) 首初始曲目。")
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.textSecondary)
                    }
                }
                .padding(18)
            }
            .background(theme.background.ignoresSafeArea())
            .navigationTitle("新建歌单")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("创建") {
                        let clean = name.trimmed
                        guard !clean.isEmpty else { return }
                        store.createMusicPlaylist(
                            name: clean,
                            tracks: seedTracks,
                            isPublic: isPublic,
                            overview: String(overview.trimmed.prefix(maxOverviewLength))
                        )
                        dismiss()
                    }
                    .disabled(name.trimmed.isEmpty)
                }
            }
        }
    }

    private func privacyOptionCard(title: String, subtitle: String, icon: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: 6) {
                HStack(spacing: 6) {
                    Image(systemName: icon)
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(selected ? theme.accent : theme.textSecondary)
                    Text(title)
                        .font(theme.bodyFont(13.5, weight: .bold))
                        .foregroundStyle(selected ? theme.accent : theme.textPrimary)
                }
                Text(subtitle)
                    .font(theme.captionFont(11))
                    .foregroundStyle(theme.textSecondary)
                    .multilineTextAlignment(.leading)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(12)
            .background(
                RoundedRectangle(cornerRadius: theme.cardCorner, style: .continuous)
                    .fill(selected ? theme.accentSoft.opacity(0.6) : theme.surfaceElevated)
            )
            .overlay(
                RoundedRectangle(cornerRadius: theme.cardCorner, style: .continuous)
                    .stroke(selected ? theme.accent : theme.border, lineWidth: selected ? 1.4 : max(0.6, theme.borderWidth))
            )
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Add To Playlist Dialog

struct AddToPlaylistDialog: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    let track: JellyfinTrack
    @State private var showingCreate = false

    private var myPlaylists: [JellyfinPlaylist] {
        store.music.playlists.filter { !$0.isSharedSection }
    }

    private var sharedPlaylists: [JellyfinPlaylist] {
        store.music.playlists.filter { $0.isSharedSection }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    HStack(spacing: 10) {
                        AsyncArtworkImage(urlString: track.imageUrl, authHeader: track.authHeader, cornerRadius: 8)
                            .frame(width: 46, height: 46)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(track.title)
                                .font(theme.bodyFont(14, weight: .semibold))
                                .foregroundStyle(theme.textPrimary)
                                .lineLimit(1)
                            Text(track.artist)
                                .font(theme.captionFont(12))
                                .foregroundStyle(theme.textSecondary)
                                .lineLimit(1)
                        }
                        Spacer()
                    }
                    .neonCard(padding: 10)

                    Button {
                        showingCreate = true
                    } label: {
                        HStack {
                            Image(systemName: "plus.circle.fill")
                                .foregroundStyle(theme.accent)
                            Text("新建歌单并加入此曲")
                                .font(theme.bodyFont(14, weight: .semibold))
                                .foregroundStyle(theme.accent)
                            Spacer()
                        }
                        .neonCard(elevated: true, padding: 12)
                    }
                    .buttonStyle(.plain)

                    if store.music.playlists.isEmpty {
                        NeonEmptyStateView(icon: "music.note.list", title: "暂无歌单", message: "点击上方按钮创建您的第一个 Jellyfin 歌单。")
                    } else {
                        if !myPlaylists.isEmpty {
                            playlistSectionHeader("我的歌单", count: myPlaylists.count, icon: "lock.fill")
                            ForEach(myPlaylists) { playlist in
                                playlistRow(playlist)
                            }
                        }
                        if !sharedPlaylists.isEmpty {
                            playlistSectionHeader("共享歌单", count: sharedPlaylists.count, icon: "person.2.fill")
                            ForEach(sharedPlaylists) { playlist in
                                playlistRow(playlist)
                            }
                        }
                    }
                }
                .padding(16)
            }
            .background(theme.background.ignoresSafeArea())
            .navigationTitle("添加到歌单")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
            }
            .sheet(isPresented: $showingCreate) {
                CreatePlaylistDialog(seedTracks: [track])
            }
        }
    }

    private func playlistSectionHeader(_ title: String, count: Int, icon: String) -> some View {
        HStack(spacing: 6) {
            Image(systemName: icon)
                .font(.system(size: 11.5, weight: .semibold))
                .foregroundStyle(theme.accent)
            Text(title)
                .font(theme.captionFont(12.5, weight: .bold))
                .foregroundStyle(theme.textSecondary)
            Text("(\(count))")
                .font(theme.captionFont(11.5))
                .foregroundStyle(theme.textMuted)
            Spacer()
        }
        .padding(.top, 4)
    }

    private func playlistRow(_ playlist: JellyfinPlaylist) -> some View {
        Button {
            if playlist.canEdit {
                store.addToMusicPlaylist(playlistId: playlist.id, tracks: [track])
                dismiss()
            } else {
                store.toastMessage = "「\(playlist.name)」为共享只读歌单，无编辑权限"
            }
        } label: {
            HStack(spacing: 12) {
                AsyncArtworkImage(urlString: playlist.imageUrl, cornerRadius: 8, placeholderIcon: "music.note.list")
                    .frame(width: 42, height: 42)
                    .opacity(playlist.canEdit ? 1.0 : 0.65)
                VStack(alignment: .leading, spacing: 3) {
                    HStack(spacing: 6) {
                        Text(playlist.name)
                            .font(theme.bodyFont(14, weight: .semibold))
                            .foregroundStyle(playlist.canEdit ? theme.textPrimary : theme.textSecondary)
                            .lineLimit(1)
                        NeonStatusBadge(
                            text: playlist.visibilityLabel,
                            color: playlist.canEdit ? (playlist.isSharedSection ? theme.secondary : theme.accent) : theme.textMuted
                        )
                    }
                    Text("\(playlist.songCount) 首歌曲")
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                }
                Spacer()
                Image(systemName: playlist.canEdit ? "plus" : "lock.fill")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(playlist.canEdit ? theme.accent : theme.textMuted)
            }
            .neonCard(padding: 10)
            .opacity(playlist.canEdit ? 1.0 : 0.75)
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Music Timer, Schedule & Speed Content + Dialog

struct MusicTimerAndSpeedContent: View {
    @EnvironmentObject private var store: NeonAuraStore
    @EnvironmentObject private var playback: PlaybackStateObserver
    @Environment(\.neonTheme) private var theme

    @State private var selectedTab: MusicTimerTab
    let frosted: Bool

    init(selectedTab: MusicTimerTab = .sleepTimer, frosted: Bool = false) {
        _selectedTab = State(initialValue: selectedTab)
        self.frosted = frosted
    }

    @State private var scheduleDraft = MusicPlaybackSchedule()
    @State private var notificationStatusText = "检查中..."

    private let sleepPresets = [0, 15, 30, 45, 60, 90]
    private let speedPresets: [Double] = [0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0]

    private var primaryText: Color { frosted ? .white : theme.textPrimary }
    private var secondaryText: Color { frosted ? Color.white.opacity(0.75) : theme.textSecondary }
    private var cardBg: Color { frosted ? Color.white.opacity(0.08) : theme.surfaceElevated }

    var body: some View {
        VStack(spacing: 14) {
            Picker("模式", selection: $selectedTab) {
                ForEach(MusicTimerTab.allCases) { tab in
                    Text(tab.rawValue).tag(tab)
                }
            }
            .pickerStyle(.segmented)

            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    switch selectedTab {
                    case .sleepTimer:
                        sleepTimerSection
                    case .schedule:
                        scheduleSection
                    case .speed:
                        speedSection
                    }
                }
                .padding(.bottom, 12)
            }
        }
        .onAppear {
            scheduleDraft = store.settings.musicPlaybackSchedule
            refreshNotificationStatus()
        }
    }

    private var sleepTimerSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            if store.music.sleepTimerRemainingSec > 0 {
                HStack {
                    Image(systemName: "moon.zzz.fill")
                        .foregroundStyle(theme.accentBright)
                    Text("剩余 \(store.music.sleepTimerRemainingSec / 60) 分 \(String(format: "%02d", store.music.sleepTimerRemainingSec % 60)) 秒后自动暂停")
                        .font(theme.bodyFont(13.5, weight: .semibold))
                        .foregroundStyle(primaryText)
                    Spacer()
                    Button("取消") { store.setSleepTimer(minutes: 0) }
                        .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.error))
                }
                .padding(12)
                .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(cardBg))
            }

            LazyVGrid(columns: [GridItem(.adaptive(minimum: 92), spacing: 10)], spacing: 10) {
                ForEach(sleepPresets, id: \.self) { mins in
                    let isSelected = (mins == 0 && store.music.sleepTimerRemainingSec == 0)
                        || (mins > 0 && store.music.sleepTimerPresetMinutes == mins && store.music.sleepTimerRemainingSec > 0)
                    Button {
                        store.setSleepTimer(minutes: mins)
                        store.toastMessage = mins == 0 ? "已关闭睡眠定时" : "已设置 \(mins) 分钟后停止播放"
                    } label: {
                        Text(mins == 0 ? "不开启" : "\(mins) 分钟")
                            .font(theme.bodyFont(13.5, weight: .semibold))
                            .foregroundStyle(isSelected ? theme.onAccent : primaryText)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .fill(isSelected ? theme.accent : cardBg)
                            )
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private var scheduleSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            Toggle(isOn: $scheduleDraft.enabled) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("启用定时播放计划")
                        .font(theme.bodyFont(14, weight: .semibold))
                        .foregroundStyle(primaryText)
                    Text("通知权限: \(notificationStatusText)")
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(secondaryText)
                }
            }
            .tint(theme.accent)

            if scheduleDraft.enabled {
                VStack(spacing: 10) {
                    Toggle("定时开始播放", isOn: $scheduleDraft.startEnabled)
                        .font(theme.bodyFont(13.5))
                        .foregroundStyle(primaryText)
                        .tint(theme.accent)
                    if scheduleDraft.startEnabled {
                        HStack {
                            Text("开始时间")
                                .font(theme.captionFont(12.5))
                                .foregroundStyle(secondaryText)
                            Spacer()
                            Stepper("\(String(format: "%02d", scheduleDraft.startHour)) 时", value: $scheduleDraft.startHour, in: 0...23)
                                .labelsHidden()
                            Text("\(String(format: "%02d", scheduleDraft.startHour)):\(String(format: "%02d", scheduleDraft.startMinute))")
                                .font(.system(size: 16, weight: .bold, design: .monospaced))
                                .foregroundStyle(theme.accentBright)
                                .frame(width: 58)
                            Stepper("\(String(format: "%02d", scheduleDraft.startMinute)) 分", value: $scheduleDraft.startMinute, in: 0...59)
                                .labelsHidden()
                        }
                    }

                    Divider().opacity(0.3)

                    Toggle("定时停止播放", isOn: $scheduleDraft.stopEnabled)
                        .font(theme.bodyFont(13.5))
                        .foregroundStyle(primaryText)
                        .tint(theme.accent)
                    if scheduleDraft.stopEnabled {
                        HStack {
                            Text("停止时间")
                                .font(theme.captionFont(12.5))
                                .foregroundStyle(secondaryText)
                            Spacer()
                            Stepper("\(String(format: "%02d", scheduleDraft.stopHour)) 时", value: $scheduleDraft.stopHour, in: 0...23)
                                .labelsHidden()
                            Text("\(String(format: "%02d", scheduleDraft.stopHour)):\(String(format: "%02d", scheduleDraft.stopMinute))")
                                .font(.system(size: 16, weight: .bold, design: .monospaced))
                                .foregroundStyle(theme.secondary)
                                .frame(width: 58)
                            Stepper("\(String(format: "%02d", scheduleDraft.stopMinute)) 分", value: $scheduleDraft.stopMinute, in: 0...59)
                                .labelsHidden()
                        }
                    }

                    Divider().opacity(0.3)

                    Toggle("每日重复执行", isOn: $scheduleDraft.repeatDaily)
                        .font(theme.bodyFont(13.5))
                        .foregroundStyle(primaryText)
                        .tint(theme.accent)
                }
                .padding(12)
                .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(cardBg))
            }

            Button {
                let saved = scheduleDraft
                store.editSettings { $0.musicPlaybackSchedule = saved }
                store.toastMessage = saved.enabled ? "已保存定时计划 (\(saved.shortBadgeLabel()))" : "已关闭定时计划"
                refreshNotificationStatus()
            } label: {
                Text("应用定时计划")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(NeonPrimaryButtonStyle())

            Text("iOS 平台说明：应用在前台时按分钟自动执行播放/暂停；应用挂起时系统不允许后台自启播放，将通过本地通知准时提醒打开。")
                .font(theme.captionFont(11.5))
                .foregroundStyle(secondaryText)
        }
    }

    private var speedSection: some View {
        let currentSpeed = store.appMode == .MUSIC ? store.music.playbackSpeed : playback.state.playbackSpeed
        return VStack(alignment: .leading, spacing: 14) {
            HStack {
                Text("当前播放倍速")
                    .font(theme.bodyFont(14, weight: .semibold))
                    .foregroundStyle(primaryText)
                Spacer()
                Text(String(format: "%.2fx", currentSpeed))
                    .font(.system(size: 18, weight: .bold, design: .monospaced))
                    .foregroundStyle(theme.accentBright)
            }

            Slider(
                value: Binding(
                    get: { currentSpeed },
                    set: { store.setPlaybackSpeed(($0 * 20).rounded() / 20) }
                ),
                in: 0.5...2.0,
                step: 0.05
            )
            .tint(theme.accent)

            LazyVGrid(columns: [GridItem(.adaptive(minimum: 74), spacing: 8)], spacing: 8) {
                ForEach(speedPresets, id: \.self) { speed in
                    let isSelected = abs(currentSpeed - speed) < 0.03
                    Button {
                        store.setPlaybackSpeed(speed)
                    } label: {
                        Text(String(format: "%.2gx", speed))
                            .font(theme.bodyFont(13.5, weight: .semibold))
                            .foregroundStyle(isSelected ? theme.onAccent : primaryText)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(
                                RoundedRectangle(cornerRadius: 10, style: .continuous)
                                    .fill(isSelected ? theme.accent : cardBg)
                            )
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private func refreshNotificationStatus() {
        UNUserNotificationCenter.current().getNotificationSettings { settings in
            let text: String
            switch settings.authorizationStatus {
            case .authorized, .provisional, .ephemeral: text = "已授权"
            case .denied: text = "未开启（可在系统设置开启）"
            case .notDetermined: text = "未请求（保存开启后申请）"
            @unknown default: text = "未知"
            }
            DispatchQueue.main.async {
                notificationStatusText = text
            }
        }
    }
}

struct MusicTimerAndSpeedDialog: View {
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss
    var initialTab: MusicTimerTab = .sleepTimer

    var body: some View {
        NavigationStack {
            MusicTimerAndSpeedContent(selectedTab: initialTab, frosted: false)
                .padding(16)
                .background(theme.background.ignoresSafeArea())
                .navigationTitle("定时与倍速")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("完成") { dismiss() }
                    }
                }
        }
    }
}
