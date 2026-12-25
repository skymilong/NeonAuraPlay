import SwiftUI
import NeonAuraCore

/// Lightweight amber/gold rating pill (`★ 9.2`) aligned with Jellyfin `CommunityRating`.
/// Renders nothing when `rating` is `nil` or non-positive.
struct MediaRatingBadge: View {
    let rating: Double?
    var compact: Bool = false
    var onDarkSurface: Bool = false

    private static let amberColor = Color(red: 0xF5 / 255.0, green: 0x9E / 255.0, blue: 0x0B / 255.0)
    private static let amberLight = Color(red: 0xFB / 255.0, green: 0xBF / 255.0, blue: 0x24 / 255.0)

    var body: some View {
        if let formatted = MediaListSorter.formatRatingBadge(rating) {
            let fg = onDarkSurface ? Self.amberLight : Self.amberColor
            HStack(spacing: compact ? 2 : 3) {
                Image(systemName: "star.fill")
                    .font(.system(size: compact ? 8.5 : 9.5, weight: .bold))
                Text(formatted)
                    .font(.system(size: compact ? 10 : 10.5, weight: .semibold, design: .rounded))
                    .monospacedDigit()
            }
            .foregroundStyle(fg)
            .lineLimit(1)
            .padding(.horizontal, compact ? 5 : 6)
            .padding(.vertical, compact ? 1.5 : 2)
            .background(
                Capsule().fill(
                    onDarkSurface
                        ? Color.black.opacity(0.42)
                        : Self.amberColor.opacity(0.14)
                )
            )
            .overlay(
                Capsule().stroke(
                    fg.opacity(onDarkSurface ? 0.50 : 0.36),
                    lineWidth: 0.65
                )
            )
            .accessibilityLabel("评分 \(formatted)")
        }
    }
}

/// Native iOS/iPadOS SwiftUI `Menu`-based sort selector chip for media lists.
struct MediaSortSelectorChip: View {
    @Environment(\.neonTheme) private var theme

    let selected: MediaListSortOption
    var options: [MediaListSortOption] = [.RATING, .NAME, .RECENT]
    var defaultOrderLabel: String = "默认顺序"
    var defaultOrderShortLabel: String = "默认"
    var onDarkSurface: Bool = false
    let onSelect: (MediaListSortOption) -> Void

    var body: some View {
        Menu {
            ForEach(options) { option in
                Button {
                    onSelect(option)
                } label: {
                    let title = option.menuLabel(defaultOrderLabel: defaultOrderLabel)
                    if option == selected {
                        Label(title, systemImage: "checkmark")
                    } else {
                        Text(title)
                    }
                }
            }
        } label: {
            HStack(spacing: 4) {
                Image(systemName: "arrow.up.arrow.down")
                    .font(.system(size: 10.5, weight: .semibold))
                Text(selected.chipLabel(defaultOrderShortLabel: defaultOrderShortLabel))
                    .font(theme.captionFont(11.5, weight: .semibold))
                    .lineLimit(1)
                Image(systemName: "chevron.down")
                    .font(.system(size: 9, weight: .bold))
                    .opacity(0.75)
            }
            .foregroundStyle(onDarkSurface ? Color.white.opacity(0.92) : theme.textPrimary)
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
            .background(
                Capsule().fill(
                    onDarkSurface
                        ? Color.white.opacity(0.16)
                        : theme.surfaceElevated
                )
            )
            .overlay(
                Capsule().stroke(
                    onDarkSurface
                        ? Color.white.opacity(0.26)
                        : theme.border,
                    lineWidth: 0.75
                )
            )
        }
        .accessibilityLabel("排序方式：\(selected.menuLabel(defaultOrderLabel: defaultOrderLabel))")
    }
}
