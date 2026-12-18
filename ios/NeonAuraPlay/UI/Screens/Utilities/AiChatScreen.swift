import SwiftUI
import NeonAuraCore

struct AiChatScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    @State private var inputText = ""
    @State private var expandedToolMessageIds: Set<String> = []
    @State private var showingAiConfigSheet = false

    private let quickSuggestions: [String] = [
        "切到音乐模式并推荐几首放松的歌",
        "搜一下周杰伦的歌并点一首",
        "切换到伴奏声道，把音量调到 70%",
        "帮我设计一个赛博青紫暗黑风的外观样式包",
        "查看当前播放状态与队列",
        "打开全屏舞台"
    ]

    var body: some View {
        VStack(spacing: 0) {
            // Voice & AI Status Header
            voiceStatusBanner
                .padding(.horizontal, 16)
                .padding(.top, 10)
                .padding(.bottom, 8)

            // Chat Messages List
            ScrollViewReader { reader in
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 12) {
                        if store.aiMessages.isEmpty {
                            welcomeCard
                        } else {
                            ForEach(store.aiMessages) { msg in
                                messageBubble(msg)
                                    .id(msg.id)
                            }
                        }

                        if store.isAiThinking {
                            HStack(spacing: 8) {
                                ProgressView().tint(theme.accent)
                                Text("AI 影音管家正在调用工具并思考...")
                                    .font(theme.captionFont(12.5))
                                    .foregroundStyle(theme.textSecondary)
                            }
                            .padding(12)
                            .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(theme.surfaceElevated))
                            .id("thinking-indicator")
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, 6)
                    .padding(.bottom, 20)
                }
                .onChange(of: store.aiMessages.count) { _ in
                    if let last = store.aiMessages.last {
                        withAnimation { reader.scrollTo(last.id, anchor: .bottom) }
                    }
                }
                .onChange(of: store.isAiThinking) { thinking in
                    if thinking {
                        withAnimation { reader.scrollTo("thinking-indicator", anchor: .bottom) }
                    }
                }
            }

            // Quick Suggestion Chips
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(quickSuggestions, id: \.self) { prompt in
                        Button {
                            sendPrompt(prompt)
                        } label: {
                            Text(prompt)
                                .font(theme.captionFont(12, weight: .medium))
                                .foregroundStyle(theme.textSecondary)
                                .padding(.horizontal, 11)
                                .padding(.vertical, 6)
                                .background(Capsule().fill(theme.surfaceElevated))
                                .overlay(Capsule().stroke(theme.border.opacity(0.6), lineWidth: 0.7))
                        }
                        .buttonStyle(.plain)
                        .disabled(store.isAiThinking)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 6)
            }

            // Input Composer Bar
            composerBar
                .padding(.horizontal, 16)
                .padding(.bottom, 108)
        }
        .background(theme.background.ignoresSafeArea())
        .sheet(isPresented: $showingAiConfigSheet) {
            AiConfigDialog()
        }
    }

    // MARK: - Voice Barge-In Banner

    private var voiceStatusBanner: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 10) {
                ZStack {
                    Circle()
                        .fill(store.voiceState.isListening ? theme.accentSoft : theme.surfaceHighest)
                    Image(systemName: store.voiceState.isSpeaking ? "speaker.wave.3.fill" : store.voiceState.isListening ? "mic.fill" : "sparkles")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(store.voiceState.isListening ? theme.accent : theme.secondary)
                }
                .frame(width: 38, height: 38)

                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text("AI 影音管家 · 语音插话")
                            .font(theme.titleFont(15, weight: .bold))
                            .foregroundStyle(theme.textPrimary)
                        if store.voiceState.isListening {
                            NeonStatusBadge(text: "聆听中", color: theme.success)
                        } else if store.voiceState.isSpeaking {
                            NeonStatusBadge(text: "播报中", color: theme.secondary)
                        }
                    }
                    Text(
                        store.settings.aiConfig.apiKey.isEmpty
                            ? "尚未配置 AI API Key · 点击右侧按钮配置"
                            : "模型: \(store.settings.aiConfig.model) · 唤醒词: 「\(store.settings.aiConfig.wakeWord)」"
                    )
                    .font(theme.captionFont(11.5))
                    .foregroundStyle(theme.textSecondary)
                    .lineLimit(1)
                }

                Spacer()

                Button {
                    showingAiConfigSheet = true
                } label: {
                    Image(systemName: "slider.horizontal.3")
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                .accessibilityLabel("AI 服务配置")

                if !store.aiMessages.isEmpty {
                    Button {
                        store.clearAiChat()
                    } label: {
                        Image(systemName: "trash")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.error))
                    .accessibilityLabel("清空对话")
                }
            }

            // Voice Controls + Live RMS Visualizer + Continuous Foreground Standby Toggle
            HStack(spacing: 8) {
                Button {
                    if store.voiceState.isListening {
                        store.stopVoice()
                    } else {
                        store.startVoice()
                    }
                } label: {
                    Label(
                        store.voiceState.isListening ? "停止聆听" : "开始语音",
                        systemImage: store.voiceState.isListening ? "stop.circle.fill" : "mic.fill"
                    )
                }
                .buttonStyle(NeonPrimaryButtonStyle(compact: true))

                if store.voiceState.isSpeaking || store.voiceState.isListening {
                    Button {
                        store.interruptVoice()
                    } label: {
                        Label("打断播报", systemImage: "hand.raised.fill")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.tertiary))
                }

                if store.voiceState.isListening {
                    rmsVisualizer(level: store.voiceState.rmsLevel)
                }

                Spacer(minLength: 4)

                Toggle(isOn: Binding(
                    get: { store.settings.aiConfig.continuousBargeIn },
                    set: { enabled in
                        store.editSettings { $0.aiConfig.continuousBargeIn = enabled }
                        if enabled && !store.voiceState.isListening {
                            store.startVoice()
                        } else if !enabled && store.voiceState.isListening {
                            store.stopVoice()
                        }
                    }
                )) {
                    Text("前台常驻")
                        .font(theme.captionFont(11.5, weight: .semibold))
                        .foregroundStyle(theme.textSecondary)
                }
                .toggleStyle(.switch)
                .tint(theme.accent)
                .fixedSize()
            }

            if !store.voiceState.transcript.isEmpty {
                HStack(spacing: 6) {
                    Image(systemName: "waveform")
                        .font(.system(size: 11))
                        .foregroundStyle(theme.accent)
                    Text("实时识别: \(store.voiceState.transcript)")
                        .font(theme.captionFont(12, weight: .medium))
                        .foregroundStyle(theme.textPrimary)
                        .lineLimit(2)
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 6)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(RoundedRectangle(cornerRadius: 10).fill(theme.surfaceHighest))
            }

            if let vErr = store.voiceState.error, !vErr.isEmpty {
                Text(vErr)
                    .font(theme.captionFont(11.5))
                    .foregroundStyle(theme.error)
            }
        }
        .neonCard(padding: 12)
    }

    private func rmsVisualizer(level: Float) -> some View {
        let clamped = CGFloat(min(1, max(0.08, level)))
        let weights: [CGFloat] = [0.45, 0.85, 1.0, 0.75, 0.5]
        return HStack(spacing: 3) {
            ForEach(0..<weights.count, id: \.self) { idx in
                RoundedRectangle(cornerRadius: 2)
                    .fill(theme.accent)
                    .frame(width: 3, height: max(5, 22 * clamped * weights[idx]))
            }
        }
        .frame(height: 22)
        .animation(.easeOut(duration: 0.1), value: level)
    }

    // MARK: - Welcome Card & Message Bubbles

    private var welcomeCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Label("你好！我是星幕 AI 影音管家", systemImage: "sparkles")
                .font(theme.titleFont(16, weight: .bold))
                .foregroundStyle(theme.accent)
            Text("我可以直接调用本机全部 24 项影音与外观能力：")
                .font(theme.bodyFont(13.5))
                .foregroundStyle(theme.textSecondary)
            VStack(alignment: .leading, spacing: 5) {
                Text("• 音乐点播、切歌、音量/倍速/睡眠定时与随机漫游")
                Text("• Jellyfin 影视搜索、OpenList 曲库搜索与 KTV 排麦点歌")
                Text("• KTV 零暂停人声/伴奏声道切换与字幕偏移校准")
                Text("• 用自然语言即时设计并应用自定义外观 StylePack 主题")
            }
            .font(theme.captionFont(12.5))
            .foregroundStyle(theme.textPrimary)

            if store.settings.aiConfig.apiKey.isEmpty {
                Button {
                    showingAiConfigSheet = true
                } label: {
                    Label("立即配置 OpenAI / Gemini 接口", systemImage: "key.fill")
                }
                .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                .padding(.top, 4)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .neonCard()
    }

    private func messageBubble(_ msg: AiChatMessage) -> some View {
        let isUser = msg.role == "user"
        let logsExpanded = expandedToolMessageIds.contains(msg.id)

        return HStack {
            if isUser { Spacer(minLength: 42) }

            VStack(alignment: isUser ? .trailing : .leading, spacing: 6) {
                Text(msg.content)
                    .font(theme.bodyFont(14))
                    .foregroundStyle(isUser ? theme.chatUserText : theme.textPrimary)
                    .textSelection(.enabled)
                    .padding(.horizontal, 13)
                    .padding(.vertical, 10)
                    .background(
                        RoundedRectangle(cornerRadius: 16, style: .continuous)
                            .fill(isUser ? theme.chatUserBubble : theme.surfaceElevated)
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 16, style: .continuous)
                            .stroke(isUser ? Color.clear : theme.border.opacity(0.6), lineWidth: 0.7)
                    )

                if !msg.toolLogs.isEmpty {
                    VStack(alignment: .leading, spacing: 4) {
                        Button {
                            if logsExpanded {
                                expandedToolMessageIds.remove(msg.id)
                            } else {
                                expandedToolMessageIds.insert(msg.id)
                            }
                        } label: {
                            HStack(spacing: 5) {
                                Image(systemName: "wrench.and.screwdriver.fill")
                                    .font(.system(size: 10.5))
                                Text("已执行 \(msg.toolLogs.count) 项工具动作")
                                    .font(theme.captionFont(11, weight: .semibold))
                                Image(systemName: logsExpanded ? "chevron.up" : "chevron.down")
                                    .font(.system(size: 9.5, weight: .bold))
                            }
                            .foregroundStyle(theme.secondary)
                            .padding(.horizontal, 9)
                            .padding(.vertical, 4)
                            .background(Capsule().fill(theme.secondarySoft))
                        }
                        .buttonStyle(.plain)

                        if logsExpanded {
                            VStack(alignment: .leading, spacing: 4) {
                                ForEach(Array(msg.toolLogs.enumerated()), id: \.offset) { _, log in
                                    Text("• \(log)")
                                        .font(.system(size: 11.5, design: .monospaced))
                                        .foregroundStyle(theme.textSecondary)
                                        .lineLimit(4)
                                }
                            }
                            .padding(9)
                            .background(RoundedRectangle(cornerRadius: 10).fill(theme.surface))
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(theme.border.opacity(0.5), lineWidth: 0.6))
                        }
                    }
                }
            }

            if !isUser { Spacer(minLength: 42) }
        }
    }

    // MARK: - Composer Bar

    private var composerBar: some View {
        HStack(spacing: 8) {
            TextField("对 AI 影音管家说些什么...", text: $inputText, axis: .vertical)
                .font(theme.bodyFont(14))
                .foregroundStyle(theme.textPrimary)
                .lineLimit(1...4)
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(
                    RoundedRectangle(cornerRadius: theme.inputCorner, style: .continuous)
                        .fill(theme.chatComposerBg)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: theme.inputCorner, style: .continuous)
                        .stroke(theme.border.opacity(0.8), lineWidth: 0.9)
                )
                .onSubmit { sendPrompt(inputText) }

            Button {
                sendPrompt(inputText)
            } label: {
                Image(systemName: "paperplane.fill")
                    .font(.system(size: 15, weight: .bold))
                    .foregroundStyle(theme.onAccent)
                    .frame(width: 42, height: 42)
                    .background(Circle().fill(inputText.trimmed.isEmpty || store.isAiThinking ? theme.textMuted : theme.accent))
            }
            .buttonStyle(.plain)
            .disabled(inputText.trimmed.isEmpty || store.isAiThinking)
            .accessibilityLabel("发送指令")
        }
    }

    private func sendPrompt(_ text: String) {
        let trimmed = text.trimmed
        guard !trimmed.isEmpty else { return }
        inputText = ""
        store.sendAiMessage(trimmed)
    }
}
