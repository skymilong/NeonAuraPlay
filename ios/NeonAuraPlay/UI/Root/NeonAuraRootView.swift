import SwiftUI
import NeonAuraCore

struct NeonAuraRootView: View {
    @EnvironmentObject private var store: NeonAuraStore
    @EnvironmentObject private var platform: IOSPlatformServices
    @Environment(\.colorScheme) private var systemColorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @State private var showingQuickSearch = false
    @State private var showingLanQr = false
    @State private var showingLibraryPicker = false
    @State private var showingTimerDialog = false
    @State private var showingCinemaHistory = false
    @State private var columnVisibility: NavigationSplitViewVisibility = .all

    private var theme: ResolvedNeonTheme {
        ResolvedNeonTheme(
            tokens: store.themeTokens(systemDark: systemColorScheme == .dark),
            uiScale: store.settings.uiScale
        )
    }

    private var preferredScheme: ColorScheme? {
        switch store.settings.themeAppearanceMode {
        case .DARK: return .dark
        case .LIGHT: return .light
        case .SYSTEM: return nil
        }
    }

    private var activeTab: AppTab {
        store.availableTabs.contains(store.selectedTab) ? store.selectedTab : .DISCOVER
    }

    private var activeDownloadCount: Int {
        store.cachedSongs.filter { ["QUEUED", "DOWNLOADING"].contains($0.downloadStatus) }.count
    }

    var body: some View {
        Group {
            if horizontalSizeClass == .regular {
                iPadSplitLayout
            } else {
                iPhoneTabLayout
            }
        }
        .environment(\.neonTheme, theme)
        .preferredColorScheme(preferredScheme)
        .background(keyboardShortcutHooks)
        .overlay(alignment: .top) {
            VStack(spacing: 8) {
                if let err = store.errorMessage, !err.isEmpty {
                    GlobalErrorBanner(message: err) {
                        store.errorMessage = nil
                    }
                    .environment(\.neonTheme, theme)
                }
                if let toast = store.toastMessage, !toast.isEmpty {
                    GlobalToastBanner(message: toast) {
                        store.toastMessage = nil
                    }
                    .environment(\.neonTheme, theme)
                }
            }
            .padding(.top, horizontalSizeClass == .regular ? 12 : 56)
            .animation(.easeInOut(duration: 0.22), value: store.toastMessage)
            .animation(.easeInOut(duration: 0.22), value: store.errorMessage)
        }
        .onChange(of: store.toastMessage) { msg in
            guard let msg, !msg.isEmpty else { return }
            Task {
                try? await Task.sleep(nanoseconds: 2_600_000_000)
                await MainActor.run {
                    if store.toastMessage == msg { store.toastMessage = nil }
                }
            }
        }
        .fullScreenCover(isPresented: $store.isFullscreen) {
            Group {
                if store.appMode == .MUSIC {
                    MusicFullscreenStage()
                } else {
                    VideoFullscreenStage()
                }
            }
            .environment(\.neonTheme, theme)
        }
        .sheet(isPresented: $showingQuickSearch) {
            QuickSearchDialog().environment(\.neonTheme, theme)
        }
        .sheet(isPresented: $showingLanQr) {
            LanQrDialog().environment(\.neonTheme, theme)
        }
        .sheet(isPresented: $showingLibraryPicker) {
            LibraryPickerDialog().environment(\.neonTheme, theme)
        }
        .sheet(isPresented: $showingTimerDialog) {
            MusicTimerAndSpeedDialog().environment(\.neonTheme, theme)
        }
        .sheet(
            isPresented: Binding(
                get: { store.subtitleSheet.isOpen && !store.isFullscreen },
                set: { if !$0 { store.closeSubtitleSheet() } }
            )
        ) {
            SubtitleMountDialog().environment(\.neonTheme, theme)
        }
        .sheet(isPresented: $store.isQueueOverlayOpen) {
            NavigationStack {
                Group {
                    if store.appMode == .MUSIC {
                        MusicQueueScreen(onOpenTimerDialog: {
                            store.isQueueOverlayOpen = false
                            showingTimerDialog = true
                        })
                    } else if store.videoSubMode == .KTV {
                        QueueScreen()
                    } else {
                        CinemaQueueAndHistoryScreen()
                    }
                }
                .navigationTitle(store.appMode == .MUSIC ? "音乐队列" : store.videoSubMode == .KTV ? "KTV 队列" : "观影片单与历史")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("完成") { store.isQueueOverlayOpen = false }
                    }
                }
            }
            .environment(\.neonTheme, theme)
        }
        .sheet(isPresented: $showingCinemaHistory) {
            NavigationStack {
                CinemaQueueAndHistoryScreen()
                    .navigationTitle("观影历史与片单")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .confirmationAction) {
                            Button("完成") { showingCinemaHistory = false }
                        }
                    }
            }
            .environment(\.neonTheme, theme)
        }
    }

    // MARK: - iPhone Compact Layout

    private var iPhoneTabLayout: some View {
        ZStack(alignment: .bottom) {
            VStack(spacing: 0) {
                compactTopBar
                activeScreenView
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            .background(theme.background.ignoresSafeArea())

            VStack(spacing: 8) {
                if !store.isFullscreen {
                    DockedMiniPlayerBar(
                        onOpenQueue: {
                            if store.appMode == .VIDEO && store.videoSubMode == .KTV {
                                store.selectedTab = .QUEUE
                            } else {
                                store.isQueueOverlayOpen = true
                            }
                        }
                    )
                    .padding(.horizontal, 12)
                }

                compactBottomTabBar
            }
        }
        .ignoresSafeArea(.keyboard, edges: .bottom)
    }

    private var compactTopBar: some View {
        HStack(spacing: 8) {
            // App Mark + Mode Toggle
            HStack(spacing: 2) {
                modeChip(mode: .VIDEO, title: "视频", icon: "film.fill")
                modeChip(mode: .MUSIC, title: "音乐", icon: "music.note")
            }
            .padding(3)
            .background(Capsule().fill(theme.surfaceElevated))
            .overlay(Capsule().stroke(theme.border.opacity(0.65), lineWidth: 0.8))

            Spacer(minLength: 4)

            if store.settings.jellyfinConfig.isConfigured {
                topBarIconButton(icon: "books.vertical.fill", label: "切换媒体库") {
                    showingLibraryPicker = true
                }
            }

            topBarIconButton(icon: "magnifyingglass", label: "快速搜索") {
                showingQuickSearch = true
            }

            if store.appMode == .MUSIC {
                topBarIconButton(
                    icon: "timer",
                    label: "定时与倍速",
                    highlighted: store.music.sleepTimerRemainingSec > 0 || store.settings.musicPlaybackSchedule.hasActiveRule
                ) {
                    showingTimerDialog = true
                }
            } else {
                topBarIconButton(
                    icon: "qrcode",
                    label: "扫码点歌",
                    highlighted: store.lanState.isRunning
                ) {
                    showingLanQr = true
                }
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 8)
        .background(theme.surface.opacity(0.95))
        .overlay(alignment: .bottom) {
            Rectangle().fill(theme.border.opacity(0.5)).frame(height: 0.6)
        }
    }

    private var compactBottomTabBar: some View {
        HStack(spacing: 2) {
            ForEach(store.availableTabs) { tab in
                let selected = activeTab == tab
                let badge = badgeCount(for: tab)
                Button {
                    store.selectedTab = tab
                } label: {
                    VStack(spacing: 3) {
                        ZStack(alignment: .topTrailing) {
                            Image(systemName: tab.systemIcon(appMode: store.appMode, videoSubMode: store.videoSubMode))
                                .font(.system(size: 17, weight: selected ? .bold : .medium))
                                .foregroundStyle(selected ? theme.accent : theme.textSecondary)
                                .frame(height: 22)

                            if badge > 0 {
                                Text("\(min(badge, 99))")
                                    .font(.system(size: 9, weight: .bold))
                                    .foregroundStyle(theme.onAccent)
                                    .padding(.horizontal, 4)
                                    .padding(.vertical, 1)
                                    .background(Capsule().fill(theme.accent))
                                    .offset(x: 9, y: -4)
                            }
                        }
                        Text(tab.displayTitle(appMode: store.appMode, videoSubMode: store.videoSubMode))
                            .font(theme.captionFont(10.5, weight: selected ? .bold : .medium))
                            .foregroundStyle(selected ? theme.accent : theme.textSecondary)
                            .lineLimit(1)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 7)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 8)
        .padding(.bottom, 4)
        .background(.ultraThinMaterial)
        .background(theme.surface.opacity(0.84))
        .overlay(alignment: .top) {
            Rectangle().fill(theme.border.opacity(0.55)).frame(height: 0.6)
        }
    }

    // MARK: - iPad Regular Adaptive Split Layout

    private var iPadSplitLayout: some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            iPadSidebar
                .navigationSplitViewColumnWidth(min: 230, ideal: 256, max: 290)
        } detail: {
            ZStack(alignment: .bottom) {
                VStack(spacing: 0) {
                    iPadDetailHeader
                    activeScreenView
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
                .background(theme.background.ignoresSafeArea())

                if !store.isFullscreen {
                    DockedMiniPlayerBar(
                        onOpenQueue: {
                            if store.appMode == .VIDEO && store.videoSubMode == .KTV {
                                store.selectedTab = .QUEUE
                            } else {
                                store.isQueueOverlayOpen = true
                            }
                        }
                    )
                    .frame(maxWidth: 760)
                    .padding(.horizontal, 20)
                    .padding(.bottom, 14)
                }
            }
        }
        .navigationSplitViewStyle(.balanced)
    }

    private var iPadSidebar: some View {
        VStack(alignment: .leading, spacing: 14) {
            // Brand Header
            HStack(spacing: 10) {
                BundledResourceImage(name: "launcher", ext: "jpg", fallbackSystemName: "sparkles.tv.fill", contentMode: .fit)
                    .frame(width: 38, height: 38)
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                VStack(alignment: .leading, spacing: 1) {
                    Text("NeonAuraPlay")
                        .font(theme.headlineFont(17, weight: .bold))
                        .foregroundStyle(theme.textPrimary)
                    Text("星幕影音 · iPad")
                        .font(theme.captionFont(11))
                        .foregroundStyle(theme.textSecondary)
                }
                Spacer()
            }
            .padding(.horizontal, 14)
            .padding(.top, 14)

            // Primary Mode Switcher
            VStack(spacing: 8) {
                HStack(spacing: 4) {
                    modeChip(mode: .VIDEO, title: "视频", icon: "film.fill", fullWidth: true)
                    modeChip(mode: .MUSIC, title: "音乐", icon: "music.note", fullWidth: true)
                }
                .padding(3)
                .background(Capsule().fill(theme.surfaceElevated))
                .overlay(Capsule().stroke(theme.border.opacity(0.6), lineWidth: 0.8))

                if store.appMode == .VIDEO {
                    VideoSubModeTogglePill()
                }
            }
            .padding(.horizontal, 12)

            // Tab Navigation List
            ScrollView {
                VStack(alignment: .leading, spacing: 4) {
                    Text("导航")
                        .font(theme.captionFont(11, weight: .bold))
                        .foregroundStyle(theme.textMuted)
                        .padding(.horizontal, 14)
                        .padding(.bottom, 2)

                    ForEach(store.availableTabs) { tab in
                        let selected = activeTab == tab
                        let badge = badgeCount(for: tab)
                        Button {
                            store.selectedTab = tab
                        } label: {
                            HStack(spacing: 10) {
                                Image(systemName: tab.systemIcon(appMode: store.appMode, videoSubMode: store.videoSubMode))
                                    .font(.system(size: 15, weight: selected ? .bold : .medium))
                                    .foregroundStyle(selected ? theme.onAccent : theme.textSecondary)
                                    .frame(width: 22)
                                Text(tab.displayTitle(appMode: store.appMode, videoSubMode: store.videoSubMode))
                                    .font(theme.bodyFont(14, weight: selected ? .bold : .medium))
                                    .foregroundStyle(selected ? theme.onAccent : theme.textPrimary)
                                Spacer()
                                if badge > 0 {
                                    Text("\(badge)")
                                        .font(theme.captionFont(11, weight: .bold))
                                        .foregroundStyle(selected ? theme.accent : theme.onAccent)
                                        .padding(.horizontal, 7)
                                        .padding(.vertical, 2)
                                        .background(Capsule().fill(selected ? theme.onAccent : theme.accent))
                                }
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 10)
                            .background(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .fill(selected ? theme.accent : Color.clear)
                            )
                        }
                        .buttonStyle(.plain)
                    }

                    Divider()
                        .background(theme.border.opacity(0.5))
                        .padding(.vertical, 10)

                    Text("快捷工具")
                        .font(theme.captionFont(11, weight: .bold))
                        .foregroundStyle(theme.textMuted)
                        .padding(.horizontal, 14)
                        .padding(.bottom, 2)

                    sidebarToolRow(icon: "magnifyingglass", title: "快速搜索", badge: "⌘K") {
                        showingQuickSearch = true
                    }
                    if store.settings.jellyfinConfig.isConfigured {
                        sidebarToolRow(icon: "books.vertical.fill", title: "切换媒体库") {
                            showingLibraryPicker = true
                        }
                    }
                    if store.appMode == .MUSIC {
                        sidebarToolRow(
                            icon: "timer",
                            title: "定时与倍速",
                            badge: store.music.sleepTimerRemainingSec > 0 ? "\(store.music.sleepTimerRemainingSec / 60)m" : nil
                        ) {
                            showingTimerDialog = true
                        }
                    }
                    sidebarToolRow(
                        icon: "qrcode",
                        title: "局域网扫码点歌",
                        badge: store.lanState.isRunning ? "运行中" : nil,
                        badgeColor: theme.success
                    ) {
                        showingLanQr = true
                    }
                }
                .padding(.horizontal, 10)
            }

            // Bottom LAN / Server Status Pill
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Circle()
                        .fill(store.lanState.isRunning ? theme.success : theme.textMuted)
                        .frame(width: 8, height: 8)
                    Text(store.lanState.isRunning ? "LAN 点歌服务在线" : "LAN 服务未开启")
                        .font(theme.captionFont(11.5, weight: .semibold))
                        .foregroundStyle(theme.textPrimary)
                }
                Text(store.lanState.isRunning ? store.lanState.url : (store.activeServer?.name ?? "在设置中配置媒体源"))
                    .font(.system(size: 10.5, design: .monospaced))
                    .foregroundStyle(theme.textSecondary)
                    .lineLimit(1)
            }
            .padding(10)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(theme.surfaceElevated))
            .padding(.horizontal, 12)
            .padding(.bottom, 12)
            .onTapGesture { showingLanQr = true }
        }
        .background(theme.surface.ignoresSafeArea())
    }

    private func sidebarToolRow(
        icon: String,
        title: String,
        badge: String? = nil,
        badgeColor: Color? = nil,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(spacing: 10) {
                Image(systemName: icon)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(theme.secondary)
                    .frame(width: 22)
                Text(title)
                    .font(theme.bodyFont(13.5, weight: .medium))
                    .foregroundStyle(theme.textPrimary)
                Spacer()
                if let badge {
                    Text(badge)
                        .font(theme.captionFont(10.5, weight: .bold))
                        .foregroundStyle(badgeColor ?? theme.textMuted)
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 9)
        }
        .buttonStyle(.plain)
    }

    private var iPadDetailHeader: some View {
        HStack(spacing: 12) {
            Text(activeTab.displayTitle(appMode: store.appMode, videoSubMode: store.videoSubMode))
                .font(theme.headlineFont(19, weight: .bold))
                .foregroundStyle(theme.textPrimary)

            Spacer()

            AirPlayButton(tint: theme.isDark ? .white : .darkGray)
                .frame(width: 34, height: 34)

            topBarIconButton(icon: "magnifyingglass", label: "快速搜索") {
                showingQuickSearch = true
            }

            if store.appMode == .MUSIC {
                topBarIconButton(
                    icon: "timer",
                    label: "定时与倍速",
                    highlighted: store.music.sleepTimerRemainingSec > 0
                ) {
                    showingTimerDialog = true
                }
            } else {
                topBarIconButton(
                    icon: "qrcode",
                    label: "扫码点歌",
                    highlighted: store.lanState.isRunning
                ) {
                    showingLanQr = true
                }
            }
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 10)
        .background(theme.surface.opacity(0.92))
        .overlay(alignment: .bottom) {
            Rectangle().fill(theme.border.opacity(0.5)).frame(height: 0.6)
        }
    }

    // MARK: - Active Screen Router

    @ViewBuilder
    private var activeScreenView: some View {
        switch activeTab {
        case .DISCOVER:
            if store.appMode == .MUSIC {
                MusicDiscoverScreen(onOpenTimerDialog: { showingTimerDialog = true })
            } else if store.videoSubMode == .KTV {
                DiscoverScreen()
            } else {
                VideoHubScreen(onOpenHistory: { showingCinemaHistory = true })
            }
        case .MUSIC_LIBRARY:
            JellyfinMusicScreen()
        case .QUEUE:
            QueueScreen()
        case .SINGERS:
            SingersScreen()
        case .CACHE:
            CacheScreen()
        case .AI_AGENT:
            AiChatScreen()
        case .SETTINGS:
            SettingsScreen()
        }
    }

    // MARK: - Shared Helpers & Keyboard Shortcuts

    private func modeChip(mode: AppMode, title: String, icon: String, fullWidth: Bool = false) -> some View {
        let selected = store.appMode == mode
        return Button {
            if !selected { store.switchAppMode(mode) }
        } label: {
            HStack(spacing: 5) {
                Image(systemName: icon)
                    .font(.system(size: 11.5, weight: .bold))
                Text(title)
                    .font(theme.labelFont(12.5, weight: selected ? .bold : .medium))
            }
            .foregroundStyle(selected ? theme.onAccent : theme.textSecondary)
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .frame(maxWidth: fullWidth ? .infinity : nil)
            .background(Capsule().fill(selected ? theme.accent : Color.clear))
        }
        .buttonStyle(.plain)
    }

    private func topBarIconButton(
        icon: String,
        label: String,
        highlighted: Bool = false,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: 14.5, weight: .semibold))
                .foregroundStyle(highlighted ? theme.accent : theme.textPrimary)
                .frame(width: 34, height: 34)
                .background(Circle().fill(highlighted ? theme.accentSoft : theme.surfaceElevated))
                .overlay(Circle().stroke(highlighted ? theme.accent.opacity(0.6) : theme.border.opacity(0.55), lineWidth: 0.7))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }

    private func badgeCount(for tab: AppTab) -> Int {
        switch tab {
        case .QUEUE:
            return store.queueItems.count
        case .CACHE:
            return activeDownloadCount
        default:
            return 0
        }
    }

    // External Keyboard Shortcuts (iPad Magic Keyboard & hardware keyboards)
    private var keyboardShortcutHooks: some View {
        Group {
            Button("") { store.togglePlayPause() }
                .keyboardShortcut(.space, modifiers: .command)
            Button("") { store.previous() }
                .keyboardShortcut(.leftArrow, modifiers: [.command, .option])
            Button("") { store.next() }
                .keyboardShortcut(.rightArrow, modifiers: [.command, .option])
            Button("") { store.isFullscreen.toggle() }
                .keyboardShortcut("f", modifiers: .command)
            Button("") { store.switchAppMode(.VIDEO) }
                .keyboardShortcut("1", modifiers: .command)
            Button("") { store.switchAppMode(.MUSIC) }
                .keyboardShortcut("2", modifiers: .command)
            Button("") { showingQuickSearch = true }
                .keyboardShortcut("k", modifiers: .command)
        }
        .frame(width: 0, height: 0)
        .opacity(0.001)
        .allowsHitTesting(false)
    }
}
