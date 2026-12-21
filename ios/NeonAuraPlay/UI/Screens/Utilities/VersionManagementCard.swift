import SwiftUI
import UIKit
import NeonAuraCore

struct VersionManagementCard: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.openURL) private var openURL

    @State private var showingDiagnostics = false
    @State private var shareDiagnosticsText: String? = nil
    @State private var showingVersionHistory = false
    @State private var inspectingUpdateRelease: AppStoreUpdateInfo? = nil

    private var appVersion: String {
        let short = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? AppSettings.defaultAppVersion
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "17"
        return "v\(short) (\(build))"
    }

    private var distributionBadgeText: String {
        store.isTestFlightBuild ? "TestFlight" : "App Store"
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            NeonSectionHeader(
                title: "版本更新与运行诊断",
                subtitle: "NeonAuraPlay iOS \(appVersion)",
                icon: "arrow.triangle.2.circlepath.circle.fill"
            )

            // Device, Distribution Channel & Version Summary
            HStack(spacing: 8) {
                NeonStatusBadge(text: UIDevice.current.model, color: theme.secondary, icon: "iphone.and.ipad")
                NeonStatusBadge(text: "iOS \(UIDevice.current.systemVersion)", color: theme.accent, icon: "cpu")
                NeonStatusBadge(text: distributionBadgeText, color: theme.success)
                Spacer()
                Text(appVersion)
                    .font(.system(size: 12, weight: .semibold, design: .monospaced))
                    .foregroundStyle(theme.textSecondary)
            }

            // App Store / TestFlight Update Channel Row
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 3) {
                    Text("官方商店更新通道")
                        .font(theme.bodyFont(13.5, weight: .semibold))
                        .foregroundStyle(theme.textPrimary)
                    Text("正式版通过 App Store 检查更新，测试版由 TestFlight 推送")
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                }
                Spacer(minLength: 8)
                Button {
                    store.checkForUpdates()
                } label: {
                    if case .checking = store.updateState {
                        ProgressView().tint(theme.onAccent)
                    } else {
                        Text("检查更新")
                    }
                }
                .buttonStyle(NeonPrimaryButtonStyle(compact: true))
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(RoundedRectangle(cornerRadius: 10).fill(theme.surfaceElevated))

            updateStatusView

            Button {
                showingVersionHistory = true
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: "clock.arrow.circlepath")
                        .foregroundStyle(theme.accent)
                    Text("查看版本更新记录")
                        .font(theme.bodyFont(13.5, weight: .semibold))
                        .foregroundStyle(theme.textPrimary)
                    Spacer()
                    Text("\(store.versionHistory.count) 个版本")
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                    Image(systemName: "chevron.right")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(theme.textMuted)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(RoundedRectangle(cornerRadius: 10).fill(theme.surfaceElevated))
            }
            .buttonStyle(.plain)

            Divider().background(theme.border.opacity(0.6))

            // Diagnostics Log Section
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("运行诊断日志")
                        .font(theme.labelFont(13.5, weight: .bold))
                        .foregroundStyle(theme.textPrimary)
                    Text("已记录 \(store.diagnostics.count) 条脱敏事件（不含密钥/密码）")
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                }
                Spacer()
                Button(showingDiagnostics ? "收起" : "查看") {
                    withAnimation { showingDiagnostics.toggle() }
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true))

                Button {
                    let exported = store.exportDiagnostics()
                    UIPasteboard.general.string = exported
                    shareDiagnosticsText = exported
                    store.toastMessage = "诊断日志已复制"
                } label: {
                    Image(systemName: "square.and.arrow.up")
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.secondary))
                .disabled(store.diagnostics.isEmpty)

                Button {
                    store.clearDiagnostics()
                } label: {
                    Image(systemName: "trash")
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.error))
                .disabled(store.diagnostics.isEmpty)
            }

            if showingDiagnostics {
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 5) {
                        if store.diagnostics.isEmpty {
                            Text("暂无诊断记录")
                                .font(theme.captionFont(12))
                                .foregroundStyle(theme.textMuted)
                        } else {
                            ForEach(store.diagnostics.reversed()) { entry in
                                HStack(alignment: .top, spacing: 6) {
                                    Text("[\(entry.level)]")
                                        .font(.system(size: 10.5, weight: .bold, design: .monospaced))
                                        .foregroundStyle(entry.level == "ERROR" ? theme.error : theme.secondary)
                                    Text(entry.message)
                                        .font(.system(size: 11, design: .monospaced))
                                        .foregroundStyle(theme.textPrimary)
                                        .textSelection(.enabled)
                                }
                            }
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .frame(maxHeight: 190)
                .padding(10)
                .background(RoundedRectangle(cornerRadius: 10).fill(theme.surfaceHighest))
            }
        }
        .neonCard()
        .sheet(
            isPresented: Binding(
                get: { shareDiagnosticsText != nil },
                set: { if !$0 { shareDiagnosticsText = nil } }
            )
        ) {
            if let text = shareDiagnosticsText {
                ShareSheet(items: [text])
            }
        }
        .sheet(isPresented: $showingVersionHistory) {
            VersionHistorySheet(history: store.versionHistory)
                .environment(\.neonTheme, theme)
        }
        .sheet(
            isPresented: Binding(
                get: { inspectingUpdateRelease != nil },
                set: { if !$0 { inspectingUpdateRelease = nil } }
            )
        ) {
            if let rel = inspectingUpdateRelease {
                AppUpdatePromptSheet(
                    release: rel,
                    allowIgnoreVersion: false,
                    onLater: { inspectingUpdateRelease = nil }
                )
                .environment(\.neonTheme, theme)
            }
        }
    }

    @ViewBuilder
    private var updateStatusView: some View {
        switch store.updateState {
        case .idle:
            EmptyView()
        case .checking:
            HStack(spacing: 8) {
                ProgressView().tint(theme.accent)
                Text("正在查询 App Store 版本信息...")
                    .font(theme.captionFont(12))
                    .foregroundStyle(theme.textSecondary)
            }
        case .upToDate(let info):
            HStack(spacing: 8) {
                Image(systemName: "checkmark.circle.fill").foregroundStyle(theme.success)
                Text("当前已是 App Store 最新版本（v\(info.version)）")
                    .font(theme.captionFont(12.5, weight: .semibold))
                    .foregroundStyle(theme.success)
            }
        case .testFlightOrUnreleased(let currentVersion):
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 8) {
                    Image(systemName: "airplane.circle.fill")
                        .foregroundStyle(theme.secondary)
                    Text("TestFlight / 预发布通道（v\(currentVersion)）")
                        .font(theme.bodyFont(13, weight: .bold))
                        .foregroundStyle(theme.textPrimary)
                    Spacer()
                    if let tfUrl = URL(string: "itms-beta://") {
                        Button("打开 TestFlight") {
                            openURL(tfUrl)
                        }
                        .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.secondary))
                    }
                }
                Text("当前应用尚未在 App Store 公开上架，请直接在 TestFlight 中获取测试更新；正式上架后将自动通过 App Store 检查更新。")
                    .font(theme.captionFont(11.5))
                    .foregroundStyle(theme.textSecondary)
            }
            .padding(10)
            .background(RoundedRectangle(cornerRadius: 10).fill(theme.surfaceElevated))
        case .updateAvailable(let info):
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Label("App Store 已有新版本 v\(info.version)", systemImage: "sparkles")
                        .font(theme.bodyFont(13.5, weight: .bold))
                        .foregroundStyle(theme.accent)
                    Spacer()
                    Button("查看更新详情") {
                        inspectingUpdateRelease = info
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                }
                if !info.releaseNotes.isEmpty {
                    Text(info.releaseNotes)
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                        .lineLimit(4)
                }
            }
            .padding(10)
            .background(RoundedRectangle(cornerRadius: 10).fill(theme.accentSoft.opacity(0.4)))
        case .error(let msg):
            Text("检查失败: \(msg)")
                .font(theme.captionFont(12))
                .foregroundStyle(theme.error)
        }
    }
}
