import SwiftUI
import UIKit
import NeonAuraCore

// MARK: - One-Time "What's New" Release Notes Sheet (v1.0.8)

struct WhatsNewSheet: View {
    @Environment(\.neonTheme) private var theme

    let release: AppReleaseEntry
    let onDismiss: () -> Void

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    HStack(spacing: 12) {
                        ZStack {
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .fill(theme.accentSoft)
                                .frame(width: 48, height: 48)
                            Image(systemName: "sparkles")
                                .font(.system(size: 22, weight: .semibold))
                                .foregroundStyle(theme.accent)
                        }
                        VStack(alignment: .leading, spacing: 4) {
                            HStack(spacing: 8) {
                                Text("版本更新说明")
                                    .font(theme.headlineFont(19, weight: .bold))
                                    .foregroundStyle(theme.textPrimary)
                                NeonStatusBadge(text: release.versionName, color: theme.accent)
                            }
                            Text("\(release.title) · \(release.date)")
                                .font(theme.captionFont(12))
                                .foregroundStyle(theme.textSecondary)
                        }
                    }
                    .neonCard()

                    if !release.featureHighlights.isEmpty {
                        highlightSection(
                            title: "新特性",
                            icon: "star.fill",
                            tint: theme.accent,
                            items: release.featureHighlights
                        )
                    }

                    if !release.bugFixHighlights.isEmpty {
                        highlightSection(
                            title: "问题修复与优化",
                            icon: "wrench.and.screwdriver.fill",
                            tint: theme.secondary,
                            items: release.bugFixHighlights
                        )
                    }
                }
                .padding(16)
            }
            .background(theme.background.ignoresSafeArea())
            .safeAreaInset(edge: .bottom) {
                Button(action: onDismiss) {
                    Text("我知道了，开始体验")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(NeonPrimaryButtonStyle())
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
                .background(theme.surface.opacity(0.95))
            }
            .navigationTitle("欢迎使用 \(release.versionName)")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭", action: onDismiss)
                }
            }
        }
    }

    private func highlightSection(title: String, icon: String, tint: Color, items: [String]) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 6) {
                Image(systemName: icon)
                    .font(.system(size: 13, weight: .bold))
                    .foregroundStyle(tint)
                Text(title)
                    .font(theme.bodyFont(14.5, weight: .bold))
                    .foregroundStyle(theme.textPrimary)
            }

            VStack(alignment: .leading, spacing: 8) {
                ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                    HStack(alignment: .top, spacing: 8) {
                        Circle()
                            .fill(tint)
                            .frame(width: 6, height: 6)
                            .padding(.top, 6)
                        Text(item)
                            .font(theme.bodyFont(13.5))
                            .foregroundStyle(theme.textPrimary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .neonCard()
    }
}

// MARK: - Update Prompt & Asset Details Sheet (v1.0.8)

struct AppUpdatePromptSheet: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.openURL) private var openURL

    let release: GitHubReleaseInfo
    var allowIgnoreVersion: Bool = true
    let onLater: () -> Void
    var onIgnoreVersion: (() -> Void)? = nil

    private var prioritizedAssets: [ReleaseAssetInfo] {
        let ipa = release.assets.filter { $0.name.lowercased().hasSuffix(".ipa") }
        let others = release.assets.filter { !$0.name.lowercased().hasSuffix(".ipa") }
        return ipa + others
    }

    private var formattedDate: String {
        String(release.publishedAt.prefix(10))
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    // Header Card
                    VStack(alignment: .leading, spacing: 8) {
                        HStack(spacing: 8) {
                            Image(systemName: "arrow.down.circle.fill")
                                .font(.system(size: 22))
                                .foregroundStyle(theme.accent)
                            Text("发现新版本 \(release.tagName)")
                                .font(theme.headlineFont(18, weight: .bold))
                                .foregroundStyle(theme.textPrimary)
                            Spacer()
                            if release.isPrerelease {
                                NeonStatusBadge(text: "预发布", color: theme.secondary)
                            }
                        }

                        if !release.releaseName.isEmpty && release.releaseName != release.tagName {
                            Text(release.releaseName)
                                .font(theme.bodyFont(14, weight: .semibold))
                                .foregroundStyle(theme.textPrimary)
                        }

                        HStack(spacing: 10) {
                            if !formattedDate.isEmpty {
                                Text("发布于 \(formattedDate)")
                            }
                            Text("当前版本 v\(store.appVersionName)")
                        }
                        .font(theme.captionFont(12))
                        .foregroundStyle(theme.textSecondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .neonCard()

                    // Release Notes
                    if !release.body.trimmed.isEmpty {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("更新日志")
                                .font(theme.bodyFont(14, weight: .bold))
                                .foregroundStyle(theme.textPrimary)
                            Text(release.body.trimmed)
                                .font(theme.bodyFont(13))
                                .foregroundStyle(theme.textSecondary)
                                .textSelection(.enabled)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .neonCard()
                    }

                    // Release Assets (iOS-friendly: prioritize IPA, allow browser download or copy URL)
                    if !prioritizedAssets.isEmpty {
                        VStack(alignment: .leading, spacing: 10) {
                            Text("发行安装包与附件")
                                .font(theme.bodyFont(14, weight: .bold))
                                .foregroundStyle(theme.textPrimary)

                            ForEach(prioritizedAssets) { asset in
                                let isIpa = asset.name.lowercased().hasSuffix(".ipa")
                                HStack(spacing: 10) {
                                    Image(systemName: isIpa ? "app.gift.fill" : "doc.zipper")
                                        .font(.system(size: 16))
                                        .foregroundStyle(isIpa ? theme.accent : theme.textSecondary)
                                    VStack(alignment: .leading, spacing: 2) {
                                        HStack(spacing: 6) {
                                            Text(asset.name)
                                                .font(theme.bodyFont(13, weight: .semibold))
                                                .foregroundStyle(theme.textPrimary)
                                                .lineLimit(1)
                                            if isIpa {
                                                NeonStatusBadge(text: "iOS", color: theme.accent)
                                            }
                                        }
                                        if asset.sizeBytes > 0 {
                                            Text(formatByteSize(asset.sizeBytes))
                                                .font(theme.captionFont(11.5))
                                                .foregroundStyle(theme.textSecondary)
                                        }
                                    }
                                    Spacer()
                                    Button {
                                        UIPasteboard.general.string = asset.downloadUrl
                                        store.toastMessage = "已复制下载链接"
                                    } label: {
                                        Image(systemName: "doc.on.doc")
                                    }
                                    .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                                    .accessibilityLabel("复制链接")

                                    if let url = URL(string: asset.downloadUrl) {
                                        Button {
                                            openURL(url)
                                        } label: {
                                            Image(systemName: "arrow.down.to.line")
                                        }
                                        .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                                        .accessibilityLabel("在浏览器中下载")
                                    }
                                }
                                .padding(10)
                                .background(RoundedRectangle(cornerRadius: 10).fill(theme.surfaceElevated))
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .neonCard()
                    }
                }
                .padding(16)
            }
            .background(theme.background.ignoresSafeArea())
            .safeAreaInset(edge: .bottom) {
                VStack(spacing: 8) {
                    if let url = URL(string: release.htmlUrl) {
                        Button {
                            openURL(url)
                        } label: {
                            Label("前往 GitHub Release 页面", systemImage: "safari")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(NeonPrimaryButtonStyle())
                    }

                    HStack(spacing: 10) {
                        Button("稍后再说", action: onLater)
                            .buttonStyle(NeonSecondaryButtonStyle())
                            .frame(maxWidth: .infinity)

                        if allowIgnoreVersion, let onIgnoreVersion {
                            Button("忽略此版本", action: onIgnoreVersion)
                                .buttonStyle(NeonSecondaryButtonStyle(tint: theme.textSecondary))
                                .frame(maxWidth: .infinity)
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
                .background(theme.surface.opacity(0.95))
            }
            .navigationTitle("版本更新详情")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭", action: onLater)
                }
            }
        }
    }

    private func formatByteSize(_ bytes: Int64) -> String {
        let formatter = ByteCountFormatter()
        formatter.allowedUnits = [.useMB, .useKB, .useGB]
        formatter.countStyle = .file
        return formatter.string(fromByteCount: bytes)
    }
}

// MARK: - Full Version History Sheet (v1.0.8)

struct VersionHistorySheet: View {
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    let history: [AppReleaseEntry]

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(spacing: 12) {
                    ForEach(Array(history.enumerated()), id: \.element.id) { index, entry in
                        VStack(alignment: .leading, spacing: 8) {
                            HStack(spacing: 8) {
                                Text(entry.versionName)
                                    .font(theme.headlineFont(16, weight: .bold))
                                    .foregroundStyle(theme.textPrimary)
                                if index == 0 {
                                    NeonStatusBadge(text: "当前版本", color: theme.accent)
                                }
                                Spacer()
                                Text(entry.date)
                                    .font(theme.captionFont(11.5))
                                    .foregroundStyle(theme.textSecondary)
                            }

                            Text(entry.title)
                                .font(theme.bodyFont(13.5, weight: .semibold))
                                .foregroundStyle(theme.textPrimary)

                            VStack(alignment: .leading, spacing: 5) {
                                ForEach(Array(entry.highlights.enumerated()), id: \.offset) { _, line in
                                    HStack(alignment: .top, spacing: 7) {
                                        Circle()
                                            .fill(line.hasPrefix("【修复】") ? theme.secondary : theme.accent)
                                            .frame(width: 5, height: 5)
                                            .padding(.top, 6)
                                        Text(line)
                                            .font(theme.captionFont(12.5))
                                            .foregroundStyle(theme.textSecondary)
                                            .fixedSize(horizontal: false, vertical: true)
                                    }
                                }
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .neonCard()
                    }
                }
                .padding(16)
            }
            .background(theme.background.ignoresSafeArea())
            .navigationTitle("版本更新记录")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { dismiss() }
                }
            }
        }
    }
}
