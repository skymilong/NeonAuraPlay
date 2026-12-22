import SwiftUI
import NeonAuraCore

struct SettingsScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @State private var showingJellyfinDialog = false
    @State private var showingChartBridgeDialog = false
    @State private var editingServer: MediaServerEntity? = nil
    @State private var showingAddServer = false
    @State private var showingAiDialog = false
    @State private var showingLanDialog = false
    @State private var defaultUsernameDraft = ""

    var body: some View {
        ScrollView {
            let isWide = horizontalSizeClass == .regular

            VStack(alignment: .leading, spacing: 16) {
                if isWide {
                    HStack(alignment: .top, spacing: 16) {
                        VStack(spacing: 16) {
                            servicesCard
                            SettingsMusicCacheCard()
                            openListServersCard
                            playbackPreferencesCard
                        }
                        .frame(maxWidth: .infinity)

                        VStack(spacing: 16) {
                            AppearanceSettingsCard()
                            ConfigBackupCard()
                            VersionManagementCard()
                            OpenSourceLicensesCard()
                        }
                        .frame(maxWidth: .infinity)
                    }
                } else {
                    servicesCard
                    SettingsMusicCacheCard()
                    openListServersCard
                    playbackPreferencesCard
                    AppearanceSettingsCard()
                    ConfigBackupCard()
                    VersionManagementCard()
                    OpenSourceLicensesCard()
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 10)
            .padding(.bottom, 120)
        }
        .background(Color.clear)
        .onAppear {
            defaultUsernameDraft = store.settings.defaultUsername
        }
        .sheet(isPresented: $showingJellyfinDialog) {
            JellyfinConfigDialog()
        }
        .sheet(isPresented: $showingChartBridgeDialog) {
            ChartBridgeConfigDialog()
        }
        .sheet(isPresented: $showingAddServer) {
            OpenListServerEditorDialog(editingServer: nil)
        }
        .sheet(item: $editingServer) { server in
            OpenListServerEditorDialog(editingServer: server)
        }
        .sheet(isPresented: $showingAiDialog) {
            AiConfigDialog()
        }
        .sheet(isPresented: $showingLanDialog) {
            LanServerConfigDialog()
        }
    }

    // MARK: - Core Services Summary Card

    private var servicesCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            NeonSectionHeader(title: "媒体与智能服务", subtitle: "Jellyfin · AI · 局域网点歌", icon: "server.rack")

            let jfState = store.music.isTesting ? .TESTING : ServiceTestState.classifyMessage(store.music.testStatus)
            let jfBadge: String = {
                if jfState == .TESTING { return "连接中" }
                if jfState == .ERROR { return "连接异常" }
                if store.settings.jellyfinConfig.isConfigured {
                    let user = store.settings.jellyfinConfig.effectiveUserDisplayName
                    return user.isEmpty ? "已配置" : user
                }
                return "待配置"
            }()
            let jfBadgeColor: Color = {
                if jfState == .TESTING { return theme.secondary }
                if jfState == .ERROR { return theme.error }
                return store.settings.jellyfinConfig.isConfigured ? theme.success : theme.tertiary
            }()

            serviceRow(
                icon: "play.tv.fill",
                tint: theme.accent,
                title: "Jellyfin 影视与音乐服务",
                subtitle: store.settings.jellyfinConfig.isConfigured
                    ? "\(store.settings.jellyfinConfig.serverName) · \(store.settings.jellyfinConfig.serverUrl)"
                    : "未配置 · 点击设置服务器与账号",
                badge: jfBadge,
                badgeColor: jfBadgeColor
            ) {
                showingJellyfinDialog = true
            }

            let chartCfg = store.settings.chartBridgeConfig
            let chartBadge: String = {
                if store.chartHub.isTesting { return "连接中" }
                if store.chartHub.testState == .ERROR { return "连接异常" }
                if chartCfg.isConfigured {
                    return store.chartHub.charts.isEmpty ? "已配置" : "\(store.chartHub.charts.count) 个榜单"
                }
                return "可选"
            }()
            let chartBadgeColor: Color = {
                if store.chartHub.isTesting { return theme.secondary }
                if store.chartHub.testState == .ERROR { return theme.error }
                return chartCfg.isConfigured ? theme.success : theme.textMuted
            }()

            serviceRow(
                icon: "chart.bar.doc.horizontal.fill",
                tint: theme.tertiary,
                title: "榜单扩展服务 (music-bridge)",
                subtitle: chartCfg.isConfigured
                    ? "\(chartCfg.serviceName) · \(chartCfg.baseUrl)"
                    : "未配置 · 可选接入自建榜单与自动补全入库",
                badge: chartBadge,
                badgeColor: chartBadgeColor
            ) {
                showingChartBridgeDialog = true
            }

            let aiState = store.isTestingAi ? .TESTING : ServiceTestState.classifyMessage(store.aiTestMessage)
            let aiBadge = aiState == .TESTING ? "验证中" : aiState == .ERROR ? "连接异常" : store.settings.aiConfig.apiKey.isEmpty ? "待配置" : "已就绪"
            let aiBadgeColor = aiState == .TESTING ? theme.secondary : aiState == .ERROR ? theme.error : store.settings.aiConfig.apiKey.isEmpty ? theme.tertiary : theme.success

            serviceRow(
                icon: "sparkles",
                tint: theme.secondary,
                title: "AI 语音与大模型服务",
                subtitle: store.settings.aiConfig.apiKey.isEmpty
                    ? "未配置 API Key · 支持 OpenAI 兼容与 Gemini"
                    : "\(store.settings.aiConfig.protocol.displayLabel) · \(store.settings.aiConfig.model)",
                badge: aiBadge,
                badgeColor: aiBadgeColor
            ) {
                showingAiDialog = true
            }

            serviceRow(
                icon: "qrcode",
                tint: theme.accentBright,
                title: "局域网扫码点歌 (LAN Web KTV)",
                subtitle: store.lanState.isRunning
                    ? "运行中: \(store.lanState.url)"
                    : "端口 \(store.settings.lanServerPort) · 点击启动或管理房间口令",
                badge: store.lanState.isRunning ? "运行中" : "已停止",
                badgeColor: store.lanState.isRunning ? theme.success : theme.textMuted
            ) {
                showingLanDialog = true
            }
        }
        .neonCard()
    }

    private func serviceRow(
        icon: String,
        tint: Color,
        title: String,
        subtitle: String,
        badge: String,
        badgeColor: Color,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                ZStack {
                    RoundedRectangle(cornerRadius: 11, style: .continuous)
                        .fill(tint.opacity(0.16))
                    Image(systemName: icon)
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(tint)
                }
                .frame(width: 40, height: 40)

                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(theme.bodyFont(14, weight: .semibold))
                        .foregroundStyle(theme.textPrimary)
                    Text(subtitle)
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                        .lineLimit(1)
                }

                Spacer(minLength: 4)

                NeonStatusBadge(text: badge, color: badgeColor)
                Image(systemName: "chevron.right")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(theme.textMuted)
            }
            .padding(10)
            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(theme.surfaceElevated))
        }
        .buttonStyle(.plain)
    }

    // MARK: - OpenList / WebDAV Servers CRUD Card

    private var openListServersCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                NeonSectionHeader(title: "OpenList / WebDAV 曲库", subtitle: "\(store.servers.count) 个服务器", icon: "externaldrive.connected.to.line.below.fill")
                Button {
                    showingAddServer = true
                } label: {
                    Label("添加", systemImage: "plus")
                }
                .buttonStyle(NeonPrimaryButtonStyle(compact: true))
            }

            if store.servers.isEmpty {
                Text("尚未添加网盘曲库，点击「添加」配置 OpenList 或 WebDAV 服务器用于 KTV 点歌与网盘观影。")
                    .font(theme.captionFont(12))
                    .foregroundStyle(theme.textSecondary)
            } else {
                VStack(spacing: 8) {
                    ForEach(store.servers) { server in
                        HStack(spacing: 10) {
                            Image(systemName: server.isActive ? "checkmark.circle.fill" : "circle")
                                .font(.system(size: 17))
                                .foregroundStyle(server.isActive ? theme.accent : theme.textMuted)
                                .onTapGesture { store.selectServer(id: server.id) }

                            VStack(alignment: .leading, spacing: 2) {
                                Text(server.name)
                                    .font(theme.bodyFont(14, weight: .semibold))
                                    .foregroundStyle(theme.textPrimary)
                                Text("\(ProtocolMode.fromStorage(server.protocolMode).displayLabel) · \(server.baseUrl)")
                                    .font(theme.captionFont(11.5))
                                    .foregroundStyle(theme.textSecondary)
                                    .lineLimit(1)
                            }

                            Spacer(minLength: 4)

                            Button {
                                editingServer = server
                            } label: {
                                Image(systemName: "pencil")
                                    .font(.system(size: 13))
                                    .foregroundStyle(theme.secondary)
                                    .frame(width: 30, height: 30)
                            }
                            .buttonStyle(.plain)

                            Button {
                                store.deleteServer(id: server.id)
                            } label: {
                                Image(systemName: "trash")
                                    .font(.system(size: 13))
                                    .foregroundStyle(theme.error)
                                    .frame(width: 30, height: 30)
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(10)
                        .background(RoundedRectangle(cornerRadius: 11, style: .continuous).fill(theme.surfaceElevated))
                        .contentShape(Rectangle())
                        .onTapGesture {
                            if !server.isActive { store.selectServer(id: server.id) }
                        }
                    }
                }

                HStack {
                    Text(store.indexStatus.isIndexing ? "正在扫描目录 (\(store.indexStatus.scannedDirs))..." : "已索引曲库: \(store.indexStatus.indexedCount) 首")
                        .font(theme.captionFont(12))
                        .foregroundStyle(theme.textSecondary)
                    Spacer()
                    Button {
                        store.startIndexing()
                    } label: {
                        Label("全库扫描索引", systemImage: "arrow.clockwise")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                    .disabled(store.indexStatus.isIndexing || store.activeServer == nil)
                }
            }
        }
        .neonCard()
    }

    // MARK: - Playback & General Preferences Card

    private var playbackPreferencesCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            NeonSectionHeader(title: "播放与 KTV 偏好设置", icon: "slider.horizontal.3")

            HStack(spacing: 10) {
                Text("默认点歌昵称")
                    .font(theme.bodyFont(13.5))
                    .foregroundStyle(theme.textPrimary)
                Spacer()
                TextField("房主", text: $defaultUsernameDraft)
                    .font(theme.bodyFont(13.5))
                    .multilineTextAlignment(.trailing)
                    .frame(width: 140)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(RoundedRectangle(cornerRadius: 8).fill(theme.surfaceElevated))
                    .onSubmit {
                        let clean = defaultUsernameDraft.trimmed
                        store.editSettings { $0.defaultUsername = clean.isEmpty ? "房主" : clean }
                    }
                    .onChange(of: defaultUsernameDraft) { val in
                        let clean = val.trimmed
                        if !clean.isEmpty {
                            store.editSettings { $0.defaultUsername = clean }
                        }
                    }
            }

            Toggle(isOn: Binding(
                get: { store.settings.videoAutoResume },
                set: { val in store.editSettings { $0.videoAutoResume = val } }
            )) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("观影自动断点续播")
                        .font(theme.bodyFont(13.5))
                        .foregroundStyle(theme.textPrimary)
                    Text("重新打开视频时自动跳到上次观看进度")
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                }
            }
            .tint(theme.accent)

            Toggle(isOn: Binding(
                get: { store.settings.fairRoundRobinEnabled },
                set: { store.setFairRoundRobin($0) }
            )) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("KTV 公平轮唱排麦")
                        .font(theme.bodyFont(13.5))
                        .foregroundStyle(theme.textPrimary)
                    Text("多人点歌时按轮次交错排序，防止霸屏")
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                }
            }
            .tint(theme.accent)

            Toggle(isOn: Binding(
                get: { store.settings.hdForceMode },
                set: { val in store.editSettings { $0.hdForceMode = val } }
            )) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("优先高码率原画直通 (HD Force)")
                        .font(theme.bodyFont(13.5))
                        .foregroundStyle(theme.textPrimary)
                    Text("优先请求 Jellyfin / 网盘原始高画质视频流")
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                }
            }
            .tint(theme.accent)

            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Text("视频默认倍速")
                        .font(theme.bodyFont(13.5))
                        .foregroundStyle(theme.textPrimary)
                    Spacer()
                    Text(String(format: "%.2gx", store.settings.videoDefaultSpeed))
                        .font(.system(size: 12.5, weight: .bold, design: .monospaced))
                        .foregroundStyle(theme.accent)
                }
                Slider(
                    value: Binding(
                        get: { store.settings.videoDefaultSpeed },
                        set: { val in store.editSettings { $0.videoDefaultSpeed = val } }
                    ),
                    in: 0.5...2.0,
                    step: 0.25
                )
                .tint(theme.accent)
            }

            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Text("外挂字幕默认字号")
                        .font(theme.bodyFont(13.5))
                        .foregroundStyle(theme.textPrimary)
                    Spacer()
                    Text("\(Int(store.settings.subtitleFontSizeSp)) pt")
                        .font(.system(size: 12.5, weight: .bold, design: .monospaced))
                        .foregroundStyle(theme.secondary)
                }
                Slider(
                    value: Binding(
                        get: { store.settings.subtitleFontSizeSp },
                        set: { val in store.editSettings { $0.subtitleFontSizeSp = val } }
                    ),
                    in: 16...44,
                    step: 1
                )
                .tint(theme.secondary)
            }
        }
        .neonCard()
    }
}
