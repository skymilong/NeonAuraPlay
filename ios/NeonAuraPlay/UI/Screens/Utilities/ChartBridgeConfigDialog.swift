import SwiftUI
import NeonAuraCore

struct ChartBridgeConfigDialog: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    @State private var serviceName = "热门榜单服务"
    @State private var baseUrl = ""
    @State private var token = ""
    @State private var initialBaseUrl = ""
    @State private var showToken = false
    @State private var confirmClear = false
    @State private var hasTriggeredTest = false

    private var urlChangedFromSaved: Bool {
        !initialBaseUrl.isEmpty && baseUrl.trimmed.lowercased() != initialBaseUrl.lowercased()
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    Text("对接自建 music-bridge 榜单扩展服务（完全可选，未配置时首页不会展示榜单板块，无任何内置私有地址）。修改服务地址时会自动清空旧 Bearer Token，防止跨服鉴权串号。")
                        .font(theme.captionFont(12))
                        .foregroundStyle(theme.textSecondary)

                    VStack(alignment: .leading, spacing: 6) {
                        Text("服务显示名称")
                            .font(theme.captionFont(12, weight: .semibold))
                            .foregroundStyle(theme.textSecondary)
                        TextField("热门榜单服务", text: $serviceName)
                            .textFieldStyle(.plain)
                            .padding(11)
                            .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(theme.surfaceElevated))
                            .overlay(RoundedRectangle(cornerRadius: 10, style: .continuous).stroke(theme.border, lineWidth: 0.8))
                    }

                    VStack(alignment: .leading, spacing: 6) {
                        Text("服务地址 (Base URL)")
                            .font(theme.captionFont(12, weight: .semibold))
                            .foregroundStyle(theme.textSecondary)
                        TextField("例如 http://192.168.1.10:5290", text: $baseUrl)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .keyboardType(.URL)
                            .textFieldStyle(.plain)
                            .padding(11)
                            .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(theme.surfaceElevated))
                            .overlay(RoundedRectangle(cornerRadius: 10, style: .continuous).stroke(theme.border, lineWidth: 0.8))
                            .onChange(of: baseUrl) { newVal in
                                let oldNorm = initialBaseUrl.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/")).lowercased()
                                let newNorm = newVal.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/")).lowercased()
                                if !oldNorm.isEmpty && newNorm != oldNorm && !token.isEmpty {
                                    token = ""
                                }
                            }
                        Text("支持直接填写根地址或带 /api/v1 后缀，保存时会自动规范化。")
                            .font(theme.captionFont(11))
                            .foregroundStyle(theme.textMuted)
                    }

                    VStack(alignment: .leading, spacing: 6) {
                        HStack {
                            Text("Bearer Token（可选，内网免鉴权可留空）")
                                .font(theme.captionFont(12, weight: .semibold))
                                .foregroundStyle(theme.textSecondary)
                            Spacer()
                            if !token.isEmpty {
                                Button("清空") { token = "" }
                                    .font(theme.captionFont(11.5, weight: .semibold))
                                    .foregroundStyle(theme.error)
                                    .buttonStyle(.plain)
                            }
                        }
                        HStack(spacing: 8) {
                            Group {
                                if showToken {
                                    TextField("留空表示不携带 Authorization 头", text: $token)
                                } else {
                                    SecureField("留空表示不携带 Authorization 头", text: $token)
                                }
                            }
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .textFieldStyle(.plain)

                            Button {
                                showToken.toggle()
                            } label: {
                                Image(systemName: showToken ? "eye.slash" : "eye")
                                    .foregroundStyle(theme.textSecondary)
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(11)
                        .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(theme.surfaceElevated))
                        .overlay(RoundedRectangle(cornerRadius: 10, style: .continuous).stroke(theme.border, lineWidth: 0.8))
                    }

                    if let status = store.chartHub.testStatus, !status.isEmpty {
                        let color: Color = {
                            switch store.chartHub.testState {
                            case .SUCCESS: return theme.success
                            case .ERROR: return theme.error
                            case .TESTING: return theme.secondary
                            case .IDLE: return theme.textSecondary
                            }
                        }()
                        HStack(spacing: 8) {
                            if store.chartHub.isTesting {
                                ProgressView().scaleEffect(0.8)
                            } else {
                                Image(systemName: store.chartHub.testState == .SUCCESS ? "checkmark.circle.fill" : "exclamationmark.triangle.fill")
                                    .foregroundStyle(color)
                            }
                            Text(status)
                                .font(theme.captionFont(12.5, weight: .medium))
                                .foregroundStyle(color)
                        }
                        .padding(10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(color.opacity(0.12)))
                    }

                    Button {
                        hasTriggeredTest = true
                        store.testAndSaveChartBridgeConfig(
                            ChartBridgeConfig(
                                baseUrl: baseUrl,
                                token: token,
                                serviceName: serviceName
                            )
                        )
                    } label: {
                        HStack(spacing: 8) {
                            if store.chartHub.isTesting {
                                ProgressView().tint(theme.onAccent)
                            } else {
                                Image(systemName: "checkmark.shield.fill")
                            }
                            Text(store.chartHub.isTesting ? "正在校验接口..." : "测试连接并保存")
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(NeonPrimaryButtonStyle())
                    .disabled(store.chartHub.isTesting || baseUrl.trimmed.isEmpty)

                    if store.settings.chartBridgeConfig.isConfigured {
                        Button {
                            confirmClear = true
                        } label: {
                            Label("清除榜单扩展服务配置", systemImage: "trash")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(NeonSecondaryButtonStyle(tint: theme.error))
                    }
                }
                .padding(16)
            }
            .neonAppBackground()
            .navigationTitle("榜单扩展服务 (music-bridge)")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
            }
            .onAppear {
                let cfg = store.settings.chartBridgeConfig
                serviceName = cfg.serviceName.trimmed.isEmpty ? "热门榜单服务" : cfg.serviceName
                baseUrl = cfg.baseUrl
                initialBaseUrl = cfg.baseUrl
                token = cfg.token
                store.clearChartBridgeTestStatus()
            }
            .onChange(of: store.chartHub.testState) { state in
                if hasTriggeredTest && state == .SUCCESS {
                    Task {
                        try? await Task.sleep(nanoseconds: 550_000_000)
                        await MainActor.run { dismiss() }
                    }
                }
            }
            .alert("清除榜单服务配置？", isPresented: $confirmClear) {
                Button("取消", role: .cancel) {}
                Button("确认清除", role: .destructive) {
                    store.clearChartBridgeConfig()
                    dismiss()
                }
            } message: {
                Text("清除后将停止正在追踪的补全轮询，并隐藏首页热门榜单入口。")
            }
        }
    }
}
