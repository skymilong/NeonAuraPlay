import SwiftUI
import UIKit
import NeonAuraCore

struct VersionManagementCard: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    @State private var repoInput = ""
    @State private var showingDiagnostics = false
    @State private var shareDiagnosticsText: String? = nil

    private var appVersion: String {
        let short = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0"
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "1"
        return "v\(short) (\(build))"
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            NeonSectionHeader(
                title: "版本更新与运行诊断",
                subtitle: "NeonAuraPlay iOS \(appVersion)",
                icon: "arrow.triangle.2.circlepath.circle.fill"
            )

            // Device & Version Summary
            HStack(spacing: 10) {
                NeonStatusBadge(text: UIDevice.current.model, color: theme.secondary, icon: "iphone.and.ipad")
                NeonStatusBadge(text: "iOS \(UIDevice.current.systemVersion)", color: theme.accent, icon: "cpu")
                Spacer()
                Text(appVersion)
                    .font(.system(size: 12, weight: .semibold, design: .monospaced))
                    .foregroundStyle(theme.textSecondary)
            }

            // GitHub Release Repo + Check Button
            HStack(spacing: 8) {
                TextField("GitHub 仓库（owner/repo）", text: $repoInput)
                    .font(theme.bodyFont(13.5))
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 9)
                    .background(RoundedRectangle(cornerRadius: 10).fill(theme.surfaceElevated))
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(theme.border.opacity(0.7), lineWidth: 0.8))

                Button {
                    let trimmed = repoInput.trimmed
                    store.editSettings { $0.githubReleaseRepo = trimmed }
                    store.checkForUpdates()
                } label: {
                    if case .checking = store.updateState {
                        ProgressView().tint(theme.onAccent)
                    } else {
                        Text("检查更新")
                    }
                }
                .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                .disabled(repoInput.trimmed.isEmpty)
            }

            updateStatusView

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
        .onAppear {
            repoInput = store.settings.githubReleaseRepo
        }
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
    }

    @ViewBuilder
    private var updateStatusView: some View {
        switch store.updateState {
        case .idle:
            EmptyView()
        case .checking:
            HStack(spacing: 8) {
                ProgressView().tint(theme.accent)
                Text("正在查询 GitHub Latest Release...")
                    .font(theme.captionFont(12))
                    .foregroundStyle(theme.textSecondary)
            }
        case .upToDate(let rel):
            HStack(spacing: 8) {
                Image(systemName: "checkmark.circle.fill").foregroundStyle(theme.success)
                Text("当前已是最新版本（线上最新: \(rel.tagName)）")
                    .font(theme.captionFont(12.5, weight: .semibold))
                    .foregroundStyle(theme.success)
            }
        case .updateAvailable(let rel):
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Label("发现新版本 \(rel.tagName)", systemImage: "sparkles")
                        .font(theme.bodyFont(13.5, weight: .bold))
                        .foregroundStyle(theme.accent)
                    Spacer()
                    if let url = URL(string: rel.htmlUrl) {
                        Link("前往 Release", destination: url)
                            .font(theme.labelFont(12, weight: .bold))
                            .foregroundStyle(theme.secondary)
                    }
                }
                if !rel.body.isEmpty {
                    Text(rel.body)
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                        .lineLimit(5)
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
