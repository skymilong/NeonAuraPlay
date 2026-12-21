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

// MARK: - App Store Update Prompt Sheet (App Store / TestFlight Compliant)

struct AppUpdatePromptSheet: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.openURL) private var openURL

    let release: AppStoreUpdateInfo
    var allowIgnoreVersion: Bool = true
    let onLater: () -> Void
    var onIgnoreVersion: (() -> Void)? = nil

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    // Header Card
                    VStack(alignment: .leading, spacing: 8) {
                        HStack(spacing: 8) {
                            Image(systemName: "arrow.down.app.fill")
                                .font(.system(size: 22))
                                .foregroundStyle(theme.accent)
                            Text("App Store 发现新版本 v\(release.version)")
                                .font(theme.headlineFont(18, weight: .bold))
                                .foregroundStyle(theme.textPrimary)
                            Spacer()
                            NeonStatusBadge(text: "App Store", color: theme.accent)
                        }

                        HStack(spacing: 10) {
                            if !release.releaseDate.isEmpty {
                                Text("发布于 \(release.releaseDate)")
                            }
                            Text("当前版本 v\(store.appVersionName)")
                        }
                        .font(theme.captionFont(12))
                        .foregroundStyle(theme.textSecondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .neonCard()

                    // Official App Store Release Notes
                    if !release.releaseNotes.trimmed.isEmpty {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("版本更新内容")
                                .font(theme.bodyFont(14, weight: .bold))
                                .foregroundStyle(theme.textPrimary)
                            Text(release.releaseNotes.trimmed)
                                .font(theme.bodyFont(13))
                                .foregroundStyle(theme.textSecondary)
                                .textSelection(.enabled)
                                .fixedSize(horizontal: false, vertical: true)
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
                    if let url = URL(string: release.storeUrl), !release.storeUrl.isEmpty {
                        Button {
                            openURL(url)
                        } label: {
                            Label("前往 App Store 更新", systemImage: "bag.fill")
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
            .navigationTitle("App Store 更新")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭", action: onLater)
                }
            }
        }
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
