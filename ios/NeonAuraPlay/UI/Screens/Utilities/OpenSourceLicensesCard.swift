import SwiftUI
import NeonAuraCore

struct OpenSourceLicensesCard: View {
    @Environment(\.neonTheme) private var theme
    @State private var expanded = false

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                NeonSectionHeader(
                    title: "开源组件许可声明",
                    subtitle: "\(OpenSourceLicenseCatalog.projects.count) 项核心依赖",
                    icon: "doc.text.fill"
                )
                Button(expanded ? "收起" : "展开") {
                    withAnimation { expanded.toggle() }
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true))
            }

            if expanded {
                VStack(spacing: 8) {
                    ForEach(OpenSourceLicenseCatalog.projects) { project in
                        VStack(alignment: .leading, spacing: 4) {
                            HStack {
                                Text(project.name)
                                    .font(theme.bodyFont(13.5, weight: .bold))
                                    .foregroundStyle(theme.textPrimary)
                                Text(project.version)
                                    .font(theme.captionFont(11))
                                    .foregroundStyle(theme.textMuted)
                                Spacer()
                                NeonStatusBadge(text: project.license, color: theme.secondary)
                            }
                            Text(project.purpose)
                                .font(theme.captionFont(12))
                                .foregroundStyle(theme.textSecondary)
                            if let url = URL(string: project.websiteUrl) {
                                Link(project.websiteUrl, destination: url)
                                    .font(theme.captionFont(11))
                                    .foregroundStyle(theme.accent)
                            }
                        }
                        .padding(10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(RoundedRectangle(cornerRadius: 10).fill(theme.surfaceElevated))
                    }
                }
            }
        }
        .neonCard()
    }
}
