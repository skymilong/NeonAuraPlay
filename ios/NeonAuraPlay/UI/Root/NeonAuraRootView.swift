import SwiftUI
import NeonAuraCore

struct NeonAuraRootView: View {
    @EnvironmentObject private var store: NeonAuraStore
    @EnvironmentObject private var platform: IOSPlatformServices
    @Environment(\.colorScheme) private var systemColorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.scenePhase) private var scenePhase

    @State private var showingLanQr = false
    @State private var showingLibraryPicker = false
    @State private var showingTimerDialog = false
    @State private var showingCinemaHistory = false
    @State private var showingAiSheet = false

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

    private var isMusicCollectionDetailOpen: Bool {
        store.appMode == .MUSIC
            && activeTab == .MUSIC_LIBRARY
            && (store.music.selectedArtist != nil || store.music.selectedAlbum != nil || store.music.selectedPlaylist != nil)
    }

    private var isImmersiveSubscreenOpen: Bool {
        store.mediaSearch.isOpen
            || store.audiobookDetail.album != nil
            || store.chartHub.showImportTasksScreen
            || store.chartHub.selectedChart != nil
            || isMusicCollectionDetailOpen
    }

    var body: some View {
        Group {
            if horizontalSizeClass == .regular {
                iPadAdaptiveLayout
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
            ZStack(alignment: .top) {
                if store.appMode == .MUSIC {
                    MusicFullscreenStage()
                } else {
                    VideoFullscreenStage()
                }

                // v1.0.12: Mount toast & error banners inside fullScreenCover so Favorite /
                // Add-to-Playlist feedback is immediately visible while playing fullscreen.
                VStack(spacing: 8) {
                    if let err = store.errorMessage, !err.isEmpty {
                        GlobalErrorBanner(message: err) {
                            store.errorMessage = nil
                        }
                    }
                    if let toast = store.toastMessage, !toast.isEmpty {
                        GlobalToastBanner(message: toast) {
                            store.toastMessage = nil
                        }
                    }
                }
                .padding(.top, horizontalSizeClass == .regular ? 18 : 54)
                .animation(.easeInOut(duration: 0.22), value: store.toastMessage)
                .animation(.easeInOut(duration: 0.22), value: store.errorMessage)
            }
            .environment(\.neonTheme, theme)
        }
        .sheet(
            isPresented: Binding(
                get: { store.subscriptionHub.isSheetOpen },
                set: { if !$0 { store.closeSubscriptionUpdatesSheet() } }
            )
        ) {
            SubscriptionUpdatesSheet().environment(\.neonTheme, theme)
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
        .sheet(isPresented: $showingAiSheet) {
            NavigationStack {
                AiChatScreen()
                    .navigationTitle("AI 智能助手")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .confirmationAction) {
                            Button("完成") { showingAiSheet = false }
                        }
                    }
            }
            .environment(\.neonTheme, theme)
        }
        .sheet(
            isPresented: Binding(
                get: { store.pendingWhatsNewRelease != nil },
                set: { if !$0 { store.dismissWhatsNewAndMarkSeen() } }
            )
        ) {
            if let release = store.pendingWhatsNewRelease {
                WhatsNewSheet(release: release) {
                    store.dismissWhatsNewAndMarkSeen()
                }
                .environment(\.neonTheme, theme)
            }
        }
        .sheet(
            isPresented: Binding(
                get: { store.pendingUpdatePromptRelease != nil && store.pendingWhatsNewRelease == nil },
                set: { if !$0 { store.dismissUpdatePromptForSession() } }
            )
        ) {
            if let release = store.pendingUpdatePromptRelease {
                AppUpdatePromptSheet(
                    release: release,
                    allowIgnoreVersion: true,
                    onLater: { store.dismissUpdatePromptForSession() },
                    onIgnoreVersion: { store.ignoreUpdatePromptVersion(release.version) }
                )
                .environment(\.neonTheme, theme)
            }
        }
        .onChange(of: scenePhase) { phase in
            if phase == .background || phase == .inactive {
                store.onAppBackgrounded()
            } else if phase == .active {
                store.onAppForegrounded()
            }
        }
    }

    // MARK: - iPhone Compact Layout

    private var iPhoneTabLayout: some View {
        ZStack(alignment: .bottom) {
            if store.mediaSearch.isOpen {
                MediaSearchScreen()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .transition(.opacity)
            } else if store.chartHub.showImportTasksScreen {
                ChartImportTasksScreen()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .transition(.move(edge: .trailing))
            } else if store.chartHub.selectedChart != nil {
                ChartDetailScreen()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .transition(.move(edge: .trailing))
            } else if store.audiobookDetail.album != nil {
                AudiobookDetailScreen()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .transition(.move(edge: .trailing))
            } else {
                VStack(spacing: 0) {
                    if !isMusicCollectionDetailOpen {
                        compactTopBar
                    }
                    activeScreenView
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
                .neonAppBackground()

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
        }
        .animation(.easeInOut(duration: 0.2), value: store.mediaSearch.isOpen)
        .animation(.easeInOut(duration: 0.2), value: store.audiobookDetail.album?.id)
        .ignoresSafeArea(.keyboard, edges: .bottom)
    }

    private var compactTopBar: some View {
        HStack(spacing: 8) {
            HStack(spacing: 2) {
                modeChip(mode: .VIDEO, title: "视频", icon: "film.fill")
                modeChip(mode: .MUSIC, title: "音乐", icon: "music.note")
            }
            .padding(3)
            .background(Capsule().fill(theme.surfaceElevated))
            .overlay(Capsule().stroke(theme.border.opacity(0.65), lineWidth: 0.8))

            Spacer(minLength: 4)

            if store.settings.jellyfinConfig.isConfigured {
                if store.appMode == .MUSIC {
                    TopBarStatusRefreshButton()
                }
                topBarIconButton(icon: "books.vertical.fill", label: "切换媒体库") {
                    showingLibraryPicker = true
                }
            }

            topBarIconButton(icon: "magnifyingglass", label: "全局搜索") {
                store.openMediaSearch()
            }

            if store.appMode == .MUSIC {
                if store.settings.chartBridgeConfig.isConfigured {
                    topBarIconButton(
                        icon: store.subscriptionHub.unreadCount > 0 ? "bell.badge.fill" : "bell",
                        label: "订阅更新提醒",
                        highlighted: store.subscriptionHub.unreadCount > 0
                    ) {
                        store.openSubscriptionUpdatesSheet()
                    }
                    topBarIconButton(
                        icon: "arrow.down.circle.fill",
                        label: "补全入库进度",
                        highlighted: store.chartHub.activeImportCount > 0
                    ) {
                        store.openChartImportTasksScreen()
                    }
                }
                topBarIconButton(
                    icon: "timer",
                    label: "定时与倍速",
                    highlighted: store.music.sleepTimerRemainingSec > 0 || store.settings.musicPlaybackSchedule.hasActiveRule
                ) {
                    showingTimerDialog = true
                }
                topBarIconButton(
                    icon: "sparkles",
                    label: "AI 助手"
                ) {
                    showingAiSheet = true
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
        .background(theme.surface.opacity(0.92))
        .overlay(alignment: .bottom) {
            Rectangle().fill(theme.border.opacity(0.5)).frame(height: 0.6)
        }
    }

    private var compactBottomTabBar: some View {
        let isAudiobookLib = store.isSelectedLibrarySpecificallyAudiobook
        return HStack(spacing: 2) {
            ForEach(store.availableTabs) { tab in
                let selected = activeTab == tab
                let badge = badgeCount(for: tab)
                Button {
                    store.closeAudiobookDetail()
                    store.selectedTab = tab
                } label: {
                    VStack(spacing: 3) {
                        ZStack(alignment: .topTrailing) {
                            Image(systemName: tab.systemIcon(appMode: store.appMode, videoSubMode: store.videoSubMode, isAudiobookLib: isAudiobookLib))
                                .font(.system(size: 17, weight: selected ? .bold : .medium))
                                .foregroundStyle(selected ? theme.accent : theme.textSecondary)
                                .frame(height: 22)

                            if badge > 0 {
                                Text(badge > 99 ? "99+" : "\(badge)")
                                    .font(.system(size: 9, weight: .bold))
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 4)
                                    .padding(.vertical, 1)
                                    .background(Capsule().fill(tab == .PODCASTS ? theme.error : theme.accent))
                                    .offset(x: 9, y: -4)
                            }
                        }
                        Text(tab.displayTitle(appMode: store.appMode, videoSubMode: store.videoSubMode, isAudiobookLib: isAudiobookLib))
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

    // MARK: - iPad Regular Adaptive Layout with SidebarDisplayMode (EXPANDED / COMPACT / HIDDEN)

    private var sidebarMode: SidebarDisplayMode { store.settings.sidebarDisplayMode }

    private var iPadAdaptiveLayout: some View {
        HStack(spacing: 0) {
            if sidebarMode == .EXPANDED {
                iPadExpandedSidebar
                    .frame(width: 252)
                    .transition(.move(edge: .leading))
                Rectangle().fill(theme.border.opacity(0.5)).frame(width: 0.6)
            } else if sidebarMode == .COMPACT {
                iPadCompactRail
                    .frame(width: 72)
                    .transition(.move(edge: .leading))
                Rectangle().fill(theme.border.opacity(0.5)).frame(width: 0.6)
            }

            ZStack(alignment: .bottom) {
                if store.mediaSearch.isOpen {
                    MediaSearchScreen()
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if store.chartHub.showImportTasksScreen {
                    ChartImportTasksScreen()
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if store.chartHub.selectedChart != nil {
                    ChartDetailScreen()
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if store.audiobookDetail.album != nil {
                    AudiobookDetailScreen()
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else {
                    VStack(spacing: 0) {
                        if !isMusicCollectionDetailOpen {
                            iPadDetailHeader
                        }
                        activeScreenView
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                    }
                }

                if !store.isFullscreen && !store.mediaSearch.isOpen {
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
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .overlay(alignment: .topLeading) {
                if sidebarMode == .HIDDEN && !isImmersiveSubscreenOpen {
                    Button {
                        withAnimation(.easeInOut(duration: 0.2)) {
                            store.cycleSidebarDisplayMode()
                        }
                    } label: {
                        Image(systemName: "sidebar.left")
                            .font(.system(size: 14, weight: .bold))
                            .foregroundStyle(theme.textPrimary)
                            .frame(width: 36, height: 36)
                            .background(Circle().fill(theme.surfaceElevated))
                            .overlay(Circle().stroke(theme.border, lineWidth: 0.8))
                    }
                    .buttonStyle(.plain)
                    .padding(.leading, 14)
                    .padding(.top, 10)
                    .accessibilityLabel("展开侧边栏")
                }
            }
        }
        .neonAppBackground()
        .animation(.easeInOut(duration: 0.22), value: sidebarMode)
    }

    private var iPadExpandedSidebar: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 10) {
                BundledResourceImage(name: "launcher", ext: "jpg", fallbackSystemName: "sparkles.tv.fill", contentMode: .fit)
                    .frame(width: 36, height: 36)
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                VStack(alignment: .leading, spacing: 1) {
                    Text("NeonAuraPlay")
                        .font(theme.headlineFont(16.5, weight: .bold))
                        .foregroundStyle(theme.textPrimary)
                    Text("星幕影音 · iPad")
                        .font(theme.captionFont(11))
                        .foregroundStyle(theme.textSecondary)
                }
                Spacer()
                Button {
                    withAnimation(.easeInOut(duration: 0.2)) { store.cycleSidebarDisplayMode() }
                } label: {
                    Image(systemName: "sidebar.leading")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(theme.textSecondary)
                        .frame(width: 30, height: 30)
                        .background(Circle().fill(theme.surfaceElevated))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("切换精简侧边栏")
            }
            .padding(.horizontal, 14)
            .padding(.top, 14)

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

            ScrollView {
                VStack(alignment: .leading, spacing: 4) {
                    Text("导航")
                        .font(theme.captionFont(11, weight: .bold))
                        .foregroundStyle(theme.textMuted)
                        .padding(.horizontal, 14)
                        .padding(.bottom, 2)

                    let isAudiobookLib = store.isSelectedLibrarySpecificallyAudiobook
                    ForEach(store.availableTabs) { tab in
                        let selected = activeTab == tab && !isImmersiveSubscreenOpen
                        let badge = badgeCount(for: tab)
                        Button {
                            store.closeMediaSearch()
                            store.closeAudiobookDetail()
                            store.selectedTab = tab
                        } label: {
                            HStack(spacing: 10) {
                                Image(systemName: tab.systemIcon(appMode: store.appMode, videoSubMode: store.videoSubMode, isAudiobookLib: isAudiobookLib))
                                    .font(.system(size: 15, weight: selected ? .bold : .medium))
                                    .foregroundStyle(selected ? theme.onAccent : theme.textSecondary)
                                    .frame(width: 22)
                                Text(tab.displayTitle(appMode: store.appMode, videoSubMode: store.videoSubMode, isAudiobookLib: isAudiobookLib))
                                    .font(theme.bodyFont(14, weight: selected ? .bold : .medium))
                                    .foregroundStyle(selected ? theme.onAccent : theme.textPrimary)
                                Spacer()
                                if badge > 0 {
                                    Text(badge > 99 ? "99+" : "\(badge)")
                                        .font(theme.captionFont(11, weight: .bold))
                                        .foregroundStyle(selected ? theme.accent : .white)
                                        .padding(.horizontal, 7)
                                        .padding(.vertical, 2)
                                        .background(Capsule().fill(selected ? theme.onAccent : (tab == .PODCASTS ? theme.error : theme.accent)))
                                }
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 10)
                            .background(
                                RoundedRectangle(cornerRadius: theme.buttonCorner, style: .continuous)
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

                    sidebarToolRow(icon: "magnifyingglass", title: "全局搜索", badge: "⌘K") {
                        store.openMediaSearch()
                    }
                    if store.settings.jellyfinConfig.isConfigured {
                        sidebarToolRow(icon: "books.vertical.fill", title: "切换媒体库") {
                            showingLibraryPicker = true
                        }
                    }
                    if store.appMode == .MUSIC {
                        if store.settings.chartBridgeConfig.isConfigured {
                            sidebarToolRow(
                                icon: store.subscriptionHub.unreadCount > 0 ? "bell.badge.fill" : "bell",
                                title: "订阅更新提醒",
                                badge: store.subscriptionHub.unreadCount > 0 ? "\(store.subscriptionHub.unreadCount)" : nil,
                                badgeColor: theme.tertiary
                            ) {
                                store.openSubscriptionUpdatesSheet()
                            }
                            sidebarToolRow(
                                icon: "arrow.down.circle.fill",
                                title: "补全入库进度",
                                badge: store.chartHub.activeImportCount > 0 ? "\(store.chartHub.activeImportCount)" : nil,
                                badgeColor: theme.accent
                            ) {
                                store.openChartImportTasksScreen()
                            }
                        }
                        sidebarToolRow(
                            icon: "timer",
                            title: "定时与倍速",
                            badge: store.music.sleepTimerRemainingSec > 0 ? "\(store.music.sleepTimerRemainingSec / 60)m" : nil
                        ) {
                            showingTimerDialog = true
                        }
                        sidebarToolRow(icon: "sparkles", title: "AI 智能助手") {
                            showingAiSheet = true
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
        .background(theme.surface.opacity(0.92).ignoresSafeArea())
    }

    private var iPadCompactRail: some View {
        VStack(spacing: 12) {
            Button {
                withAnimation(.easeInOut(duration: 0.2)) { store.cycleSidebarDisplayMode() }
            } label: {
                Image(systemName: "sidebar.left")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(theme.textPrimary)
                    .frame(width: 42, height: 42)
                    .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(theme.surfaceElevated))
            }
            .buttonStyle(.plain)
            .padding(.top, 12)
            .accessibilityLabel("隐藏侧边栏")

            Button {
                store.switchAppMode(store.appMode == .MUSIC ? .VIDEO : .MUSIC)
            } label: {
                Image(systemName: store.appMode == .MUSIC ? "music.note" : "film.fill")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundStyle(theme.onAccent)
                    .frame(width: 42, height: 42)
                    .background(Circle().fill(theme.accent))
            }
            .buttonStyle(.plain)
            .accessibilityLabel("切换视频与音乐模式")

            Divider().background(theme.border.opacity(0.5)).padding(.horizontal, 14)

            ScrollView(showsIndicators: false) {
                let isAudiobookLib = store.isSelectedLibrarySpecificallyAudiobook
                VStack(spacing: 8) {
                    ForEach(store.availableTabs) { tab in
                        let selected = activeTab == tab && !isImmersiveSubscreenOpen
                        let badge = badgeCount(for: tab)
                        Button {
                            store.closeMediaSearch()
                            store.closeAudiobookDetail()
                            store.selectedTab = tab
                        } label: {
                            ZStack(alignment: .topTrailing) {
                                Image(systemName: tab.systemIcon(appMode: store.appMode, videoSubMode: store.videoSubMode, isAudiobookLib: isAudiobookLib))
                                    .font(.system(size: 17, weight: selected ? .bold : .medium))
                                    .foregroundStyle(selected ? theme.onAccent : theme.textSecondary)
                                    .frame(width: 44, height: 44)
                                    .background(
                                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                                            .fill(selected ? theme.accent : Color.clear)
                                    )
                                if badge > 0 {
                                    Text(badge > 99 ? "99+" : "\(badge)")
                                        .font(.system(size: 9, weight: .bold))
                                        .foregroundStyle(.white)
                                        .padding(.horizontal, 4)
                                        .padding(.vertical, 1)
                                        .background(Capsule().fill(tab == .PODCASTS ? theme.error : theme.secondary))
                                        .offset(x: 4, y: -2)
                                }
                            }
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(tab.displayTitle(appMode: store.appMode, videoSubMode: store.videoSubMode, isAudiobookLib: isAudiobookLib))
                    }
                }
            }

            Spacer()

            Button {
                store.openMediaSearch()
            } label: {
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(theme.secondary)
                    .frame(width: 42, height: 42)
                    .background(Circle().fill(theme.surfaceElevated))
            }
            .buttonStyle(.plain)
            .padding(.bottom, 14)
        }
        .background(theme.surface.opacity(0.92).ignoresSafeArea())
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
            if sidebarMode == .HIDDEN {
                Spacer().frame(width: 38)
            }

            Text(activeTab.displayTitle(appMode: store.appMode, videoSubMode: store.videoSubMode, isAudiobookLib: store.isSelectedLibrarySpecificallyAudiobook))
                .font(theme.headlineFont(19, weight: .bold))
                .foregroundStyle(theme.textPrimary)

            Spacer()

            if store.appMode == .MUSIC && store.settings.jellyfinConfig.isConfigured {
                TopBarStatusRefreshButton()
            }

            AirPlayButton(tint: theme.isDark ? .white : .darkGray)
                .frame(width: 34, height: 34)

            topBarIconButton(icon: "magnifyingglass", label: "全局搜索") {
                store.openMediaSearch()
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
        .background(theme.surface.opacity(0.88))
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
                MusicDiscoverScreen(
                    onOpenLibraryPicker: { showingLibraryPicker = true },
                    onOpenTimerDialog: { showingTimerDialog = true }
                )
            } else if store.videoSubMode == .KTV {
                DiscoverScreen()
            } else {
                VideoHubScreen(onOpenHistory: { showingCinemaHistory = true })
            }
        case .PODCASTS:
            PodcastCatalogScreen()
        case .MUSIC_LIBRARY:
            if store.isSelectedLibrarySpecificallyAudiobook
                && store.music.selectedArtist == nil
                && store.music.selectedAlbum == nil
                && store.music.selectedPlaylist == nil {
                AudiobookShelfScreen()
            } else {
                JellyfinMusicScreen()
            }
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
        case .PODCASTS:
            return store.settings.chartBridgeConfig.isConfigured ? store.subscriptionHub.unreadCount : 0
        case .QUEUE:
            return store.queueItems.count
        case .CACHE:
            return activeDownloadCount
        default:
            return 0
        }
    }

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
            Button("") { store.openMediaSearch() }
                .keyboardShortcut("k", modifiers: .command)
        }
        .frame(width: 0, height: 0)
        .opacity(0.001)
        .allowsHitTesting(false)
    }
}
