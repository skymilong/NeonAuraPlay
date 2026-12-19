import SwiftUI
import NeonAuraCore

// MARK: - Unified Service Status Banner & Clearable Secret Field

private struct ServiceStatusBannerView: View {
    @Environment(\.neonTheme) private var theme
    let state: ServiceTestState
    let message: String

    var body: some View {
        let color = state.statusColor(in: theme)
        HStack(spacing: 8) {
            if state == .TESTING {
                ProgressView()
                    .scaleEffect(0.85)
                    .tint(color)
            } else {
                Image(systemName: state == .SUCCESS ? "checkmark.circle.fill" : state == .ERROR ? "exclamationmark.triangle.fill" : "info.circle.fill")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(color)
            }
            Text(message)
                .font(.footnote)
                .foregroundStyle(color)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.vertical, 4)
    }
}

private struct ClearableSecretField: View {
    let placeholder: String
    @Binding var text: String

    var body: some View {
        HStack(spacing: 6) {
            SecureField(placeholder, text: $text)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
            if !text.isEmpty {
                Button {
                    text = ""
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.system(size: 15))
                        .foregroundStyle(.secondary)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("清空密钥")
            }
        }
    }
}

private func extractHostSignature(_ rawUrl: String) -> String {
    let clean = rawUrl.trimmed
    guard !clean.isEmpty else { return "" }
    let normalized = clean.contains("://") ? clean : "https://\(clean)"
    guard let components = URLComponents(string: normalized), let host = components.host?.lowercased() else {
        return clean.lowercased()
    }
    if let port = components.port {
        return "\(host):\(port)"
    }
    return host
}

// MARK: - Jellyfin Service Config Dialog

struct JellyfinConfigDialog: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    @State private var serverUrl = ""
    @State private var username = ""
    @State private var password = ""
    @State private var apiKey = ""
    @State private var userId = ""
    @State private var serverName = ""
    @State private var initialUrl = ""
    @State private var initialUsername = ""
    @State private var initialApiKey = ""
    @State private var autoClearNotice: String? = nil
    @State private var submittedFromDialog = false
    @State private var didLoadInitial = false

    private var effectiveState: ServiceTestState {
        if store.music.isTesting { return .TESTING }
        return ServiceTestState.classifyMessage(store.music.testStatus)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("服务器地址") {
                    TextField("https://jellyfin.example.com", text: $serverUrl)
                        .keyboardType(.URL)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                        .onChange(of: serverUrl) { _ in handleCredentialEdited() }
                    TextField("备注名称（如 客厅 NAS）", text: $serverName)
                }

                Section("账号登录认证（推荐）") {
                    TextField("用户名", text: $username)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                        .onChange(of: username) { _ in handleCredentialEdited() }
                    SecureField("密码", text: $password)
                        .onChange(of: password) { _ in handleCredentialEdited() }
                }

                Section("或直接填写 API Key / AccessToken") {
                    ClearableSecretField(placeholder: "API Key / Token（可选）", text: $apiKey)
                    TextField("User ID（留空测试时自动解析）", text: $userId)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                }

                if let notice = autoClearNotice {
                    Section {
                        ServiceStatusBannerView(state: .IDLE, message: notice)
                    }
                }

                Section {
                    Button {
                        submittedFromDialog = true
                        store.testJellyfin(buildConfig())
                    } label: {
                        HStack(spacing: 8) {
                            if store.music.isTesting {
                                ProgressView()
                            }
                            Text(store.music.isTesting ? "正在认证并连接..." : "连接并保存")
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .disabled(serverUrl.trimmed.isEmpty || store.music.isTesting)

                    if let status = store.music.testStatus, !status.isEmpty {
                        ServiceStatusBannerView(state: effectiveState, message: status)
                    }
                }
            }
            .navigationTitle("Jellyfin 影音服务配置")
            .navigationBarTitleDisplayMode(.inline)
            .interactiveDismissDisabled(store.music.isTesting)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                        .disabled(store.music.isTesting)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("仅保存") {
                        let cfg = buildConfig()
                        store.editSettings { $0.jellyfinConfig = cfg }
                        store.loadVideoHub()
                        store.loadMusicHub()
                        store.toastMessage = "Jellyfin 配置已保存"
                        dismiss()
                    }
                    .disabled(serverUrl.trimmed.isEmpty || store.music.isTesting)
                }
            }
            .onChange(of: store.music.isTesting) { testing in
                if !testing && submittedFromDialog && effectiveState == .SUCCESS {
                    submittedFromDialog = false
                    dismiss()
                }
            }
            .onChange(of: store.music.testStatus) { _ in
                if !store.music.isTesting && submittedFromDialog && effectiveState == .SUCCESS {
                    submittedFromDialog = false
                    dismiss()
                }
            }
            .onAppear {
                let c = store.settings.jellyfinConfig
                serverUrl = c.serverUrl
                username = c.username
                password = c.password
                apiKey = c.apiKey
                userId = c.userId
                serverName = c.serverName
                initialUrl = c.serverUrl.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/")).lowercased()
                initialUsername = c.username.trimmed.lowercased()
                initialApiKey = c.apiKey.trimmed
                autoClearNotice = nil
                submittedFromDialog = false
                didLoadInitial = true
            }
        }
    }

    private func handleCredentialEdited() {
        guard didLoadInitial else { return }
        if !apiKey.trimmed.isEmpty {
            apiKey = ""
            userId = ""
            autoClearNotice = "检测到账号或地址变更，已自动清空旧 AccessToken"
        }
        store.clearJellyfinTestStatus()
    }

    private func buildConfig() -> JellyfinConfig {
        var cfg = store.settings.jellyfinConfig
        let normUrl = serverUrl.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/")).lowercased()
        let sameIdentity = normUrl == initialUrl
            && username.trimmed.lowercased() == initialUsername
            && apiKey.trimmed == initialApiKey
        cfg.serverUrl = serverUrl.trimmed
        cfg.username = username.trimmed
        cfg.password = password
        cfg.apiKey = apiKey.trimmed
        cfg.userId = sameIdentity ? userId.trimmed : ""
        if !sameIdentity { cfg.displayName = "" }
        cfg.serverName = serverName.trimmed.isEmpty ? "Jellyfin 媒体库" : serverName.trimmed
        return cfg
    }
}

// MARK: - OpenList / WebDAV Server Editor Dialog

struct OpenListServerEditorDialog: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    let editingServer: MediaServerEntity?

    @State private var name = ""
    @State private var baseUrl = ""
    @State private var webDavPath = "/dav"
    @State private var rootFolder = "/"
    @State private var username = ""
    @State private var password = ""
    @State private var token = ""
    @State private var protocolMode: ProtocolMode = .OPENLIST_AUTO
    @State private var autoClearNotice: String? = nil
    @State private var shouldSaveAndCloseOnSuccess = false
    @State private var didLoadInitial = false

    private var effectiveState: ServiceTestState {
        if store.isTestingServer { return .TESTING }
        return ServiceTestState.classifyMessage(store.serverTestMessage)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("基本连接信息") {
                    TextField("服务器名称（如 家用 OpenList）", text: $name)
                    TextField("服务地址（如 http://192.168.1.10:5244）", text: $baseUrl)
                        .keyboardType(.URL)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                        .onChange(of: baseUrl) { _ in handleCredentialEdited() }
                    Picker("协议模式", selection: $protocolMode) {
                        ForEach(ProtocolMode.allCases) { mode in
                            Text(mode.displayLabel).tag(mode)
                        }
                    }
                    TextField("WebDAV 挂载路径", text: $webDavPath)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                    TextField("默认根目录", text: $rootFolder)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                }

                Section("认证凭据") {
                    TextField("用户名（可选）", text: $username)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                        .onChange(of: username) { _ in handleCredentialEdited() }
                    SecureField("密码（可选）", text: $password)
                        .onChange(of: password) { _ in handleCredentialEdited() }
                    ClearableSecretField(placeholder: "OpenList Token（可选）", text: $token)
                }

                if let notice = autoClearNotice {
                    Section {
                        ServiceStatusBannerView(state: .IDLE, message: notice)
                    }
                }

                Section {
                    HStack(spacing: 12) {
                        Button("测试") {
                            shouldSaveAndCloseOnSuccess = false
                            store.testServer(buildServer())
                        }
                        .frame(maxWidth: .infinity)
                        .disabled(baseUrl.trimmed.isEmpty || store.isTestingServer)

                        Button {
                            shouldSaveAndCloseOnSuccess = true
                            store.testServer(buildServer())
                        } label: {
                            HStack(spacing: 6) {
                                if store.isTestingServer { ProgressView() }
                                Text(store.isTestingServer ? "连接中..." : "连接并保存")
                            }
                            .frame(maxWidth: .infinity)
                        }
                        .disabled(baseUrl.trimmed.isEmpty || store.isTestingServer)
                    }

                    if let msg = store.serverTestMessage, !msg.isEmpty {
                        ServiceStatusBannerView(state: effectiveState, message: msg)
                    }
                }
            }
            .navigationTitle(editingServer == nil ? "添加 OpenList / WebDAV" : "编辑服务器")
            .navigationBarTitleDisplayMode(.inline)
            .interactiveDismissDisabled(store.isTestingServer)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                        .disabled(store.isTestingServer)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("仅保存") {
                        store.saveServer(buildServer())
                        store.toastMessage = "已保存服务器"
                        dismiss()
                    }
                    .disabled(baseUrl.trimmed.isEmpty || store.isTestingServer)
                }
            }
            .onChange(of: store.isTestingServer) { testing in
                if !testing && shouldSaveAndCloseOnSuccess && effectiveState == .SUCCESS {
                    shouldSaveAndCloseOnSuccess = false
                    store.saveServer(buildServer())
                    store.toastMessage = "连接通过并已保存服务器"
                    dismiss()
                }
            }
            .onAppear {
                store.clearServerTestStatus()
                if let s = editingServer {
                    name = s.name
                    baseUrl = s.baseUrl
                    webDavPath = s.webDavPath
                    rootFolder = s.rootFolder
                    username = s.username
                    password = s.password
                    token = s.token
                    protocolMode = ProtocolMode.fromStorage(s.protocolMode)
                }
                autoClearNotice = nil
                shouldSaveAndCloseOnSuccess = false
                didLoadInitial = true
            }
        }
    }

    private func handleCredentialEdited() {
        guard didLoadInitial else { return }
        if !token.trimmed.isEmpty {
            token = ""
            autoClearNotice = "检测到服务地址或账号变更，已自动清空旧 Token"
        }
        store.clearServerTestStatus()
    }

    private func buildServer() -> MediaServerEntity {
        MediaServerEntity(
            id: editingServer?.id ?? 0,
            name: name.trimmed.isEmpty ? "OpenList 曲库" : name.trimmed,
            baseUrl: baseUrl.trimmed,
            webDavPath: webDavPath.trimmed.isEmpty ? "/dav" : webDavPath.trimmed,
            rootFolder: rootFolder.trimmed.isEmpty ? "/" : rootFolder.trimmed,
            username: username.trimmed,
            password: password,
            token: token.trimmed,
            protocolMode: protocolMode.rawValue,
            isActive: editingServer?.isActive ?? store.servers.isEmpty
        )
    }
}

// MARK: - AI Service Config Dialog

struct AiConfigDialog: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    @State private var apiProtocol: AiProtocol = .OPENAI_COMPATIBLE
    @State private var baseUrl = ""
    @State private var apiKey = ""
    @State private var model = ""
    @State private var systemPrompt = ""
    @State private var wakeWord = "星幕"
    @State private var wakeWordGuard = true
    @State private var localFastPath = true
    @State private var ttsEnabled = true
    @State private var lastHostSig = ""
    @State private var autoClearNotice: String? = nil
    @State private var shouldSaveAndCloseOnSuccess = false
    @State private var didLoadInitial = false

    private var effectiveState: ServiceTestState {
        if store.isTestingAi { return .TESTING }
        return ServiceTestState.classifyMessage(store.aiTestMessage)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("大模型接口") {
                    Picker("接口协议", selection: $apiProtocol) {
                        ForEach(AiProtocol.allCases) { proto in
                            Text(proto.displayLabel).tag(proto)
                        }
                    }
                    .onChange(of: apiProtocol) { _ in handleEndpointOrProtocolChanged(forceClear: true) }

                    TextField("Base URL", text: $baseUrl)
                        .keyboardType(.URL)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                        .onChange(of: baseUrl) { _ in handleEndpointOrProtocolChanged(forceClear: false) }

                    ClearableSecretField(placeholder: "API Key", text: $apiKey)

                    TextField("模型名称（如 gpt-4o-mini / gemini-2.5-flash）", text: $model)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                }

                if let notice = autoClearNotice {
                    Section {
                        ServiceStatusBannerView(state: .IDLE, message: notice)
                    }
                }

                Section("语音控制与本地快路径") {
                    TextField("唤醒词", text: $wakeWord)
                    Toggle("唤醒词保护（需说出唤醒词再发给 LLM）", isOn: $wakeWordGuard)
                    Toggle("本地极速播放指令快路径（免等待 LLM）", isOn: $localFastPath)
                    Toggle("回复完成后语音播报 (TTS)", isOn: $ttsEnabled)
                }

                Section("系统提示词 (System Prompt)") {
                    TextEditor(text: $systemPrompt)
                        .frame(minHeight: 96)
                        .font(.footnote)
                }

                Section {
                    HStack(spacing: 12) {
                        Button("测试") {
                            shouldSaveAndCloseOnSuccess = false
                            store.testAiConfig(buildConfig())
                        }
                        .frame(maxWidth: .infinity)
                        .disabled(apiKey.trimmed.isEmpty || store.isTestingAi)

                        Button {
                            shouldSaveAndCloseOnSuccess = true
                            store.testAiConfig(buildConfig())
                        } label: {
                            HStack(spacing: 6) {
                                if store.isTestingAi { ProgressView() }
                                Text(store.isTestingAi ? "验证中..." : "验证并保存")
                            }
                            .frame(maxWidth: .infinity)
                        }
                        .disabled(apiKey.trimmed.isEmpty || store.isTestingAi)
                    }

                    if let msg = store.aiTestMessage, !msg.isEmpty {
                        ServiceStatusBannerView(state: effectiveState, message: msg)
                    }
                }
            }
            .navigationTitle("AI 语音与大模型配置")
            .navigationBarTitleDisplayMode(.inline)
            .interactiveDismissDisabled(store.isTestingAi)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                        .disabled(store.isTestingAi)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("仅保存") {
                        let cfg = buildConfig()
                        store.editSettings { $0.aiConfig = cfg }
                        store.toastMessage = "AI 服务配置已保存"
                        dismiss()
                    }
                    .disabled(store.isTestingAi)
                }
            }
            .onChange(of: store.isTestingAi) { testing in
                if !testing && shouldSaveAndCloseOnSuccess && effectiveState == .SUCCESS {
                    shouldSaveAndCloseOnSuccess = false
                    let cfg = buildConfig()
                    store.editSettings { $0.aiConfig = cfg }
                    store.toastMessage = "AI 验证通过并已保存"
                    dismiss()
                }
            }
            .onAppear {
                store.clearAiTestStatus()
                let c = store.settings.aiConfig
                apiProtocol = c.protocol
                baseUrl = c.baseUrl
                apiKey = c.apiKey
                model = c.model
                systemPrompt = c.systemPrompt
                wakeWord = c.wakeWord
                wakeWordGuard = c.wakeWordGuardEnabled
                localFastPath = c.localFastPathEnabled
                ttsEnabled = c.ttsEnabled
                lastHostSig = extractHostSignature(c.baseUrl)
                autoClearNotice = nil
                shouldSaveAndCloseOnSuccess = false
                didLoadInitial = true
            }
        }
    }

    private func handleEndpointOrProtocolChanged(forceClear: Bool) {
        guard didLoadInitial else { return }
        let nextSig = extractHostSignature(baseUrl)
        let hostChanged = !lastHostSig.isEmpty && !nextSig.isEmpty && nextSig != lastHostSig
        if (forceClear || hostChanged), !apiKey.trimmed.isEmpty {
            apiKey = ""
            autoClearNotice = "检测到服务商或端点变更，已自动清空旧 API Key"
        }
        if !nextSig.isEmpty { lastHostSig = nextSig }
        store.clearAiTestStatus()
    }

    private func buildConfig() -> AiConfig {
        var c = store.settings.aiConfig
        c.protocol = apiProtocol
        c.baseUrl = baseUrl.trimmed
        c.apiKey = apiKey.trimmed
        c.model = model.trimmed
        c.systemPrompt = systemPrompt.trimmed
        c.wakeWord = wakeWord.trimmed.isEmpty ? "星幕" : wakeWord.trimmed
        c.wakeWordGuardEnabled = wakeWordGuard
        c.localFastPathEnabled = localFastPath
        c.ttsEnabled = ttsEnabled
        return c
    }
}

// MARK: - LAN Web KTV Service Dialog

struct LanServerConfigDialog: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    @State private var portText = "8899"
    @State private var passcode = ""
    @State private var autoStart = true
    @State private var showingQr = false

    var body: some View {
        NavigationStack {
            Form {
                Section("局域网扫码点歌服务") {
                    Toggle("启动 App 时自动开启服务", isOn: $autoStart)
                    TextField("端口 (1024 - 65535)", text: $portText)
                        .keyboardType(.numberPad)
                    TextField("房间口令（留空则免密）", text: $passcode)
                        .autocorrectionDisabled()
                }

                Section("实时运行状态") {
                    HStack {
                        Text("状态")
                        Spacer()
                        Text(store.lanState.isRunning ? "运行中" : "已停止")
                            .foregroundStyle(store.lanState.isRunning ? theme.success : theme.textSecondary)
                    }
                    if !store.lanState.url.isEmpty {
                        HStack {
                            Text("点歌地址")
                            Spacer()
                            Text(store.lanState.url)
                                .font(.system(.footnote, design: .monospaced))
                                .foregroundStyle(theme.accent)
                                .textSelection(.enabled)
                        }
                    }

                    HStack(spacing: 12) {
                        Button(store.lanState.isRunning ? "停止服务" : "启动服务") {
                            saveValues()
                            if store.lanState.isRunning {
                                store.stopLAN()
                            } else {
                                store.startLAN()
                            }
                        }
                        .frame(maxWidth: .infinity)

                        if store.lanState.isRunning {
                            Button("查看二维码") {
                                showingQr = true
                            }
                            .frame(maxWidth: .infinity)
                        }
                    }

                    Text("说明：受 iOS 系统网络生命周期限制，局域网 Web 点歌服务在 App 前台活跃期间持续响应。")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            .navigationTitle("局域网扫码点歌配置")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        saveValues()
                        store.toastMessage = "局域网服务配置已保存"
                        dismiss()
                    }
                }
            }
            .sheet(isPresented: $showingQr) {
                LanQrDialog()
            }
            .onAppear {
                portText = "\(store.settings.lanServerPort)"
                passcode = store.settings.lanRoomPasscode
                autoStart = store.settings.lanAutoStart
            }
        }
    }

    private func saveValues() {
        let port = min(65535, max(1024, Int(portText) ?? 8899))
        store.editSettings { s in
            s.lanServerPort = port
            s.lanRoomPasscode = passcode.trimmed
            s.lanAutoStart = autoStart
        }
    }
}
