import SwiftUI
import NeonAuraCore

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

    var body: some View {
        NavigationStack {
            Form {
                Section("服务器地址") {
                    TextField("https://jellyfin.example.com", text: $serverUrl)
                        .keyboardType(.URL)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                    TextField("备注名称（如 客厅 NAS）", text: $serverName)
                }

                Section("账号登录认证（推荐）") {
                    TextField("用户名", text: $username)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                    SecureField("密码", text: $password)
                }

                Section("或直接填写 API Key / AccessToken") {
                    SecureField("API Key / Token（可选）", text: $apiKey)
                        .textInputAutocapitalization(.never)
                    TextField("User ID（留空测试时自动解析）", text: $userId)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                }

                Section {
                    Button {
                        let cfg = buildConfig()
                        store.testJellyfin(cfg)
                    } label: {
                        HStack {
                            if store.music.isTesting {
                                ProgressView().padding(.trailing, 4)
                            }
                            Text(store.music.isTesting ? "正在认证并连接..." : "测试连接并保存")
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .disabled(serverUrl.trimmed.isEmpty || store.music.isTesting)

                    if let status = store.music.testStatus, !status.isEmpty {
                        Text(status)
                            .font(.footnote)
                            .foregroundStyle(status.contains("成功") || status.contains("已连接") ? theme.success : theme.error)
                    }
                }
            }
            .navigationTitle("Jellyfin 影音服务配置")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        let cfg = buildConfig()
                        store.editSettings { $0.jellyfinConfig = cfg }
                        store.loadVideoHub()
                        store.loadMusicHub()
                        store.toastMessage = "Jellyfin 配置已保存"
                        dismiss()
                    }
                    .disabled(serverUrl.trimmed.isEmpty)
                }
            }
            .onChange(of: store.settings.jellyfinConfig) { config in
                // Authentication saves a resolved token/UserId into the store. Keep the
                // visible form in sync so a later Save cannot overwrite them with blanks.
                guard config.serverUrl == serverUrl.trimmed, config.username == username.trimmed else { return }
                apiKey = config.apiKey
                userId = config.userId
            }
            .onAppear {
                let c = store.settings.jellyfinConfig
                serverUrl = c.serverUrl
                username = c.username
                password = c.password
                apiKey = c.apiKey
                userId = c.userId
                serverName = c.serverName
            }
        }
    }

    private func buildConfig() -> JellyfinConfig {
        var cfg = store.settings.jellyfinConfig
        cfg.serverUrl = serverUrl.trimmed
        cfg.username = username.trimmed
        cfg.password = password
        cfg.apiKey = apiKey.trimmed
        cfg.userId = userId.trimmed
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

    var body: some View {
        NavigationStack {
            Form {
                Section("基本连接信息") {
                    TextField("服务器名称（如 家用 OpenList）", text: $name)
                    TextField("服务地址（如 http://192.168.1.10:5244）", text: $baseUrl)
                        .keyboardType(.URL)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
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
                    SecureField("密码（可选）", text: $password)
                    SecureField("OpenList Token（可选）", text: $token)
                        .textInputAutocapitalization(.never)
                }

                Section {
                    Button {
                        store.testServer(buildServer())
                    } label: {
                        HStack {
                            if store.isTestingServer {
                                ProgressView().padding(.trailing, 4)
                            }
                            Text(store.isTestingServer ? "正在测试连通性..." : "测试连接")
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .disabled(baseUrl.trimmed.isEmpty || store.isTestingServer)

                    if let msg = store.serverTestMessage, !msg.isEmpty {
                        Text(msg)
                            .font(.footnote)
                            .foregroundStyle(msg.contains("成功") || msg.contains("通过") ? theme.success : theme.textSecondary)
                    }
                }
            }
            .navigationTitle(editingServer == nil ? "添加 OpenList / WebDAV" : "编辑服务器")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        store.saveServer(buildServer())
                        store.toastMessage = "已保存服务器"
                        dismiss()
                    }
                    .disabled(baseUrl.trimmed.isEmpty)
                }
            }
            .onAppear {
                store.serverTestMessage = nil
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
            }
        }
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

    var body: some View {
        NavigationStack {
            Form {
                Section("大模型接口") {
                    Picker("接口协议", selection: $apiProtocol) {
                        ForEach(AiProtocol.allCases) { proto in
                            Text(proto.displayLabel).tag(proto)
                        }
                    }
                    TextField("Base URL", text: $baseUrl)
                        .keyboardType(.URL)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                    SecureField("API Key", text: $apiKey)
                        .textInputAutocapitalization(.never)
                    TextField("模型名称（如 gpt-4o-mini / gemini-2.5-flash）", text: $model)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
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
                    Button {
                        store.testAiConfig(buildConfig())
                    } label: {
                        HStack {
                            if store.isTestingAi {
                                ProgressView().padding(.trailing, 4)
                            }
                            Text(store.isTestingAi ? "正在测试模型响应..." : "测试 AI 连接")
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .disabled(apiKey.trimmed.isEmpty || store.isTestingAi)

                    if let msg = store.aiTestMessage, !msg.isEmpty {
                        Text(msg)
                            .font(.footnote)
                            .foregroundStyle(msg.contains("成功") ? theme.success : theme.error)
                    }
                }
            }
            .navigationTitle("AI 语音与大模型配置")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        let cfg = buildConfig()
                        store.editSettings { $0.aiConfig = cfg }
                        store.toastMessage = "AI 服务配置已保存"
                        dismiss()
                    }
                }
            }
            .onAppear {
                store.aiTestMessage = nil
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
            }
        }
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
