import SwiftUI
import NeonAuraCore

// MARK: - Minimalist Top-Bar Connection Status & Refresh Button (v1.0.14)

struct TopBarStatusRefreshButton: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    private var statusColor: Color {
        switch store.music.connectionStatus {
        case .ONLINE: return theme.success
        case .SYNCING: return theme.accent
        case .OFFLINE: return theme.tertiary
        case .IDLE: return theme.textMuted
        }
    }

    private var isRefreshing: Bool {
        store.music.isLoading || store.music.connectionStatus == .SYNCING
    }

    var body: some View {
        Button {
            store.refreshHomeAll()
        } label: {
            ZStack(alignment: .topTrailing) {
                Group {
                    if isRefreshing {
                        ProgressView()
                            .scaleEffect(0.7)
                    } else {
                        Image(systemName: "arrow.clockwise")
                            .font(.system(size: 13.5, weight: .semibold))
                            .foregroundStyle(store.music.connectionStatus == .OFFLINE ? theme.tertiary : theme.textPrimary)
                    }
                }
                .frame(width: 34, height: 34)
                .background(Circle().fill(theme.surfaceElevated))
                .overlay(Circle().stroke(theme.border.opacity(0.6), lineWidth: 0.7))

                Circle()
                    .fill(statusColor)
                    .frame(width: 8, height: 8)
                    .overlay(Circle().stroke(theme.surface, lineWidth: 1.4))
                    .offset(x: -1, y: 1)
            }
        }
        .buttonStyle(.plain)
        .disabled(isRefreshing)
        .accessibilityLabel(store.music.connectionStatus == .OFFLINE ? "离线模式，点击重试同步" : "刷新全部数据")
    }
}

// MARK: - Floating Pill Action Model & Centered Bar (v1.0.16 / v1.0.17)

struct HeroFloatingPillAction: Identifiable {
    let id: String
    let icon: String
    let label: String
    var highlighted: Bool = false
    var isLoading: Bool = false
    var isEnabled: Bool = true
    var accentTint: Color? = nil
    let action: () -> Void
}

struct HeroFloatingPillBar: View {
    @Environment(\.neonTheme) private var theme
    let actions: [HeroFloatingPillAction]

    var body: some View {
        HStack(spacing: 0) {
            ForEach(Array(actions.enumerated()), id: \.element.id) { idx, item in
                if idx > 0 {
                    Rectangle()
                        .fill(theme.border.opacity(0.55))
                        .frame(width: 0.8, height: 18)
                }

                Button(action: item.action) {
                    HStack(spacing: 5) {
                        if item.isLoading {
                            ProgressView().scaleEffect(0.72)
                        } else {
                            Image(systemName: item.icon)
                                .font(.system(size: 13, weight: .bold))
                        }
                        Text(item.label)
                            .font(theme.labelFont(12.5, weight: item.highlighted ? .bold : .semibold))
                            .lineLimit(1)
                            .fixedSize(horizontal: true, vertical: false)
                    }
                    .foregroundStyle(
                        !item.isEnabled
                            ? theme.textMuted
                            : (item.highlighted ? (item.accentTint ?? theme.accent) : theme.textPrimary)
                    )
                    .frame(maxWidth: .infinity)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 11)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .disabled(!item.isEnabled || item.isLoading)
            }
        }
        .background(
            Capsule()
                .fill(theme.surfaceElevated)
                .shadow(color: Color.black.opacity(theme.isDark ? 0.34 : 0.14), radius: 14, y: 6)
        )
        .overlay(
            Capsule()
                .stroke(theme.border.opacity(0.7), lineWidth: 0.8)
        )
        .padding(.horizontal, 18)
    }
}

// MARK: - Vinyl-Peek Album / Chart / Audiobook Sleeve Cover (v1.0.16 / v1.0.17)

struct VinylPeekCoverArtwork: View {
    let imageUrl: String?
    var placeholderIcon: String = "opticaldisc.fill"
    var size: CGFloat = 110

    var body: some View {
        ZStack(alignment: .trailing) {
            // Subtle vinyl disc peeking out on the right side
            Circle()
                .fill(
                    RadialGradient(
                        colors: [Color(hex: "#2B2E3A"), Color(hex: "#12131A"), Color(hex: "#1E202B"), Color(hex: "#0D0E14")],
                        center: .center,
                        startRadius: 4,
                        endRadius: size * 0.48
                    )
                )
                .overlay(
                    Circle()
                        .fill(Color.white.opacity(0.18))
                        .frame(width: size * 0.24, height: size * 0.24)
                )
                .overlay(
                    Circle()
                        .fill(Color(hex: "#101218"))
                        .frame(width: size * 0.07, height: size * 0.07)
                )
                .overlay(Circle().stroke(Color.white.opacity(0.14), lineWidth: 0.8))
                .frame(width: size * 0.86, height: size * 0.86)
                .offset(x: size * 0.14)

            AsyncArtworkImage(
                urlString: imageUrl,
                cornerRadius: 16,
                placeholderIcon: placeholderIcon,
                maxPixelSize: 320
            )
            .frame(width: size, height: size)
            .shadow(color: Color.black.opacity(0.35), radius: 16, y: 8)
        }
        .padding(.trailing, size * 0.15)
    }
}

// MARK: - Immersive Blurred Cover Hero Scaffold (v1.0.16 / v1.0.17)

struct ImmersiveBlurredCoverHero<TopTrailing: View, MetaContent: View>: View {
    @Environment(\.neonTheme) private var theme

    let coverUrl: String?
    var placeholderIcon: String = "music.note"
    let title: String
    var onBack: () -> Void
    @ViewBuilder var topTrailing: () -> TopTrailing
    @ViewBuilder var metaContent: () -> MetaContent
    let pillActions: [HeroFloatingPillAction]

    var body: some View {
        VStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 16) {
                // Overlay top navigation bar
                HStack(spacing: 10) {
                    Button(action: onBack) {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(.white)
                            .frame(width: 36, height: 36)
                            .background(Circle().fill(Color.black.opacity(0.34)))
                            .overlay(Circle().stroke(Color.white.opacity(0.18), lineWidth: 0.7))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("返回")

                    Spacer(minLength: 8)

                    topTrailing()
                }

                // Cover + Metadata
                HStack(alignment: .top, spacing: 16) {
                    VinylPeekCoverArtwork(
                        imageUrl: coverUrl,
                        placeholderIcon: placeholderIcon,
                        size: 106
                    )

                    VStack(alignment: .leading, spacing: 6) {
                        Text(title)
                            .font(theme.headlineFont(20, weight: .bold))
                            .foregroundStyle(.white)
                            .lineLimit(2)

                        metaContent()
                    }
                    Spacer(minLength: 0)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 12)
            .padding(.bottom, pillActions.isEmpty ? 30 : 56)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background {
                // Full-bleed blurred artwork backdrop inside .background so .scaledToFill never inflates layout width/height
                GeometryReader { geo in
                    ZStack {
                        AsyncArtworkImage(
                            urlString: coverUrl,
                            cornerRadius: 0,
                            placeholderIcon: placeholderIcon,
                            maxPixelSize: 240
                        )
                        .scaledToFill()
                        .frame(width: geo.size.width, height: geo.size.height)
                        .blur(radius: 36)
                        .scaleEffect(1.22)

                        LinearGradient(
                            colors: [
                                Color.black.opacity(0.40),
                                Color.black.opacity(0.60),
                                theme.background.opacity(0.96)
                            ],
                            startPoint: .top,
                            endPoint: .bottom
                        )
                    }
                    .clipped()
                }
            }
            .overlay(alignment: .bottom) {
                RoundedRectangle(cornerRadius: 24, style: .continuous)
                    .fill(theme.background)
                    .frame(height: 24)
                    .offset(y: 12)
            }
            .clipped()

            // Symmetric floating pill bar straddling the hero / content seam (v1.0.17)
            if !pillActions.isEmpty {
                HeroFloatingPillBar(actions: pillActions)
                    .padding(.top, -22)
                    .padding(.bottom, 6)
            }
        }
    }
}

// MARK: - Collection Track Skeleton Rows (v1.0.18)

struct CollectionTrackSkeletonRows: View {
    @Environment(\.neonTheme) private var theme
    var showCover: Bool = true
    var rowCount: Int = 6
    @State private var pulse = false

    var body: some View {
        VStack(spacing: 8) {
            ForEach(0..<rowCount, id: \.self) { index in
                HStack(spacing: 12) {
                    RoundedRectangle(cornerRadius: 4, style: .continuous)
                        .fill(theme.surfaceElevated.opacity(pulse ? 0.5 : 0.85))
                        .frame(width: 20, height: 14)

                    if showCover {
                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                            .fill(theme.surfaceElevated.opacity(pulse ? 0.5 : 0.85))
                            .frame(width: 44, height: 44)
                    }

                    VStack(alignment: .leading, spacing: 7) {
                        RoundedRectangle(cornerRadius: 5, style: .continuous)
                            .fill(theme.surfaceElevated.opacity(pulse ? 0.5 : 0.85))
                            .frame(height: 14)
                            .frame(maxWidth: index.isMultiple(of: 2) ? 210 : 165, alignment: .leading)

                        RoundedRectangle(cornerRadius: 4, style: .continuous)
                            .fill(theme.surfaceElevated.opacity(pulse ? 0.35 : 0.65))
                            .frame(height: 11)
                            .frame(maxWidth: index.isMultiple(of: 2) ? 130 : 105, alignment: .leading)
                    }

                    Spacer(minLength: 0)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(
                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                        .fill(theme.surface.opacity(0.65))
                )
            }
        }
        .onAppear {
            withAnimation(.easeInOut(duration: 0.95).repeatForever(autoreverses: true)) {
                pulse = true
            }
        }
    }
}
