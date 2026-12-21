import SwiftUI
import UIKit
import NeonAuraCore

struct VersionManagementCard: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    @State private var repoInput = ""
    @State private var showingDiagnostics = false
    @State private var shareDiagnosticsText: String? = nil
    @State private var showingVersionHistory = false
    @State private var inspectingUpdateRelease: GitHubReleaseInfo? = nil

    private var appVersion: String {
        let short = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? AppSettings.defaultAppVersion
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "15"
        return "v\(short) (\(build))"
    }

    private var effectiveRepo: String {
        let clean = repoInput.trimmed
        return clean.isEmpty ? AppSettings.defaultGitHubReleaseRepo : clean
    }

    private var isUsingDefaultRepo: Bool {
        effectiveRepo.caseInsensitiveCompare(AppSettings.defaultGitHubReleaseRepo) == .orderedSame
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
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 6) {
                    Text("GitHub 更新源")
                        .font(theme.captionFont(12, weight: .semibold))
                        .foregroundStyle(theme.textSecondary)
                    if isUsingDefaultRepo {
                        NeonStatusBadge(text: "内置默认", color: theme.success)
                    }
                    Spacer()
                    if !isUsingDefaultRepo {
                        Button("恢复默认") {
                            repoInput = AppSettings.defaultGitHubReleaseRepo
                            store.editSettings { $0.githubReleaseRepo = AppSettings.defaultGitHubReleaseRepo }
                            store.toastMessage = "已恢复默认更新源"
                        }
                        .font(theme.captionFont(11.5, weight: .semibold))
                        .foregroundStyle(theme.accent)
                        .buttonStyle(.plain)
                    }
                }

                HStack(spacing: 8) {
                    TextField(AppSettings.defaultGitHubReleaseRepo, text: $repoInput)
                        .font(theme.bodyFont(13.5))
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 9)
                        .background(RoundedRectangle(cornerRadius: 10).fill(theme.surfaceElevated))
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(theme.border.opacity(0.7), lineWidth: 0.8))

                    Button {
                        let target = effectiveRepo
                        repoInput = target
                        store.editSettings { $0.githubReleaseRepo = target }
                        store.checkForUpdates()
                    } label: {
                        if case .checking = store.updateState {
                            ProgressView().tint(theme.onAccent)
                        } else {
                            Text("检查新版本")
                        }
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                }
            }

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
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Label("发现新版本 \(rel.tagName)", systemImage: "sparkles")
                        .font(theme.bodyFont(13.5, weight: .bold))
                        .foregroundStyle(theme.accent)
                    Spacer()
                    Button("查看更新与下载") {
                        inspectingUpdateRelease = rel
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                }
                if !rel.body.isEmpty {
                    Text(rel.body)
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
