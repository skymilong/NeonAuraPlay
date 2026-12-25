import SwiftUI
import NeonAuraCore

/// Returns a distinct, readable accent color for each external `music-bridge` source group.
func externalSourceGroupAccentColor(_ groupKey: String, fallback: Color) -> Color {
    switch groupKey.trimmed.lowercased() {
    case "subsonic":
        return Color(red: 0x38 / 255.0, green: 0xBD / 255.0, blue: 0xF8 / 255.0)
    case "hicn":
        return Color(red: 0xF5 / 255.0, green: 0x9E / 255.0, blue: 0x0B / 255.0)
    case "musicapi":
        return Color(red: 0xA8 / 255.0, green: 0x55 / 255.0, blue: 0xF7 / 255.0)
    case "cloud":
        return Color(red: 0x34 / 255.0, green: 0xD3 / 255.0, blue: 0x99 / 255.0)
    case "bilibili":
        return Color(red: 0xFB / 255.0, green: 0x72 / 255.0, blue: 0x99 / 255.0)
    case "youtube":
        return Color(red: 0xEF / 255.0, green: 0x44 / 255.0, blue: 0x44 / 255.0)
    default:
        return fallback
    }
}

/// Compact horizontal strip of source group, audio quality, library match, and quota badges
/// shared by `MediaSearchScreen` and `TrackSourceReplaceSheetBody`.
struct ExternalSourceBadgeStrip: View {
    @Environment(\.neonTheme) private var theme

    let track: MusicChartTrack
    var showMatchedBadge: Bool = false
    var frostedPalette: MusicOverlayPalette? = nil

    private var sourceLabel: String {
        let explicit = track.source.trimmed
        if !explicit.isEmpty { return explicit }
        let group = track.resolvedSourceGroup
        return group.isEmpty ? "" : ChartBridgeClient.sourceGroupDefaultLabel(group)
    }

    var body: some View {
        let baseAccent = frostedPalette?.accent ?? theme.accent
        let groupColor = externalSourceGroupAccentColor(track.resolvedSourceGroup, fallback: baseAccent)
        let amber = Color(red: 0xF5 / 255.0, green: 0x9E / 255.0, blue: 0x0B / 255.0)
        let matchedGreen = theme.success

        HStack(spacing: 5) {
            if showMatchedBadge && track.isMatchedInLibrary {
                badgePill(
                    text: "曲库无损",
                    foreground: matchedGreen,
                    fill: matchedGreen.opacity(frostedPalette != nil ? 0.22 : 0.14),
                    stroke: matchedGreen.opacity(0.45)
                )
            }

            if !sourceLabel.isEmpty {
                badgePill(
                    text: sourceLabel,
                    foreground: groupColor,
                    fill: groupColor.opacity(frostedPalette != nil ? 0.22 : 0.14),
                    stroke: groupColor.opacity(0.42)
                )
            }

            if let quality = track.displayQualityTag {
                let qColor = isLosslessQualityTag(quality) ? amber : (frostedPalette?.textSecondary ?? theme.textSecondary)
                badgePill(
                    text: quality,
                    foreground: qColor,
                    fill: qColor.opacity(frostedPalette != nil ? 0.18 : 0.12),
                    stroke: qColor.opacity(0.35)
                )
            }

            if track.isSubsonicSource {
                badgePill(
                    text: "限20首/日",
                    foreground: amber,
                    fill: amber.opacity(frostedPalette != nil ? 0.20 : 0.13),
                    stroke: amber.opacity(0.42)
                )
            }
        }
    }

    private func isLosslessQualityTag(_ raw: String) -> Bool {
        let lower = raw.lowercased()
        return lower.contains("flac") || lower.contains("hi-res") || lower.contains("hires")
            || lower.contains("lossless") || lower.contains("无损") || lower.contains("母带")
            || lower.contains("wav") || lower.contains("dsd")
    }

    private func badgePill(text: String, foreground: Color, fill: Color, stroke: Color) -> some View {
        Text(text)
            .font(.system(size: 10, weight: .semibold))
            .foregroundStyle(foreground)
            .lineLimit(1)
            .padding(.horizontal, 6)
            .padding(.vertical, 2)
            .background(Capsule().fill(fill))
            .overlay(Capsule().stroke(stroke, lineWidth: 0.65))
    }
}

/// Horizontally scrollable source group filter bar with contextual OpenSubsonic quota notice.
struct ExternalSourceFilterBar: View {
    @Environment(\.neonTheme) private var theme

    let sources: [ExternalSourceOption]
    let selectedKey: String
    var frostedPalette: MusicOverlayPalette? = nil
    let onSelect: (String) -> Void

    private var normalizedSelected: String {
        let clean = selectedKey.trimmed.lowercased()
        return clean.isEmpty ? "all" : clean
    }

    var body: some View {
        if sources.count > 1 {
            VStack(alignment: .leading, spacing: 7) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(sources) { option in
                            sourceChip(option)
                        }
                    }
                    .padding(.vertical, 1)
                }

                if normalizedSelected == "subsonic" {
                    subsonicQuotaBanner
                }
            }
        }
    }

    private func sourceChip(_ option: ExternalSourceOption) -> some View {
        let isSelected = normalizedSelected == option.key
        let baseAccent = frostedPalette?.accent ?? theme.accent
        let chipAccent = option.key == "all"
            ? baseAccent
            : externalSourceGroupAccentColor(option.key, fallback: baseAccent)
        let unselectedFill = frostedPalette?.pillBg ?? theme.surfaceElevated
        let unselectedBorder = frostedPalette?.border ?? theme.border
        let unselectedText = frostedPalette?.textSecondary ?? theme.textSecondary

        let countSuffix = option.count.map { $0 > 0 ? " (\($0))" : "" } ?? ""
        let quotaSuffix = option.key == "subsonic" ? " · 20/日" : ""
        let title = "\(option.label)\(countSuffix)\(quotaSuffix)"

        return Button {
            onSelect(option.key)
        } label: {
            Text(title)
                .font(theme.captionFont(11.5, weight: isSelected ? .bold : .medium))
                .foregroundStyle(isSelected ? chipAccent : unselectedText)
                .lineLimit(1)
                .padding(.horizontal, 10)
                .padding(.vertical, 5.5)
                .background(
                    Capsule()
                        .fill(isSelected ? chipAccent.opacity(frostedPalette != nil ? 0.24 : 0.16) : unselectedFill)
                )
                .overlay(
                    Capsule()
                        .stroke(isSelected ? chipAccent.opacity(0.68) : unselectedBorder, lineWidth: isSelected ? 0.95 : 0.7)
                )
        }
        .buttonStyle(.plain)
    }

    private var subsonicQuotaBanner: some View {
        let amber = Color(red: 0xF5 / 255.0, green: 0x9E / 255.0, blue: 0x0B / 255.0)
        return HStack(spacing: 6) {
            Image(systemName: "info.circle.fill")
                .font(.system(size: 12, weight: .semibold))
                .foregroundStyle(amber)
            Text("OpenSubsonic 音源受服务端配额限制，每日最多试听或下载 20 首；其余音源不受此限制。")
                .font(theme.captionFont(11, weight: .medium))
                .foregroundStyle(frostedPalette?.textSecondary ?? theme.textSecondary)
                .lineLimit(2)
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 6.5)
        .background(
            RoundedRectangle(cornerRadius: 10, style: .continuous)
                .fill(amber.opacity(frostedPalette != nil ? 0.16 : 0.10))
        )
        .overlay(
            RoundedRectangle(cornerRadius: 10, style: .continuous)
                .stroke(amber.opacity(0.36), lineWidth: 0.7)
        )
    }
}

/// Formats an artist's album & song counts omitting zero values without stray separators.
func formatArtistCountsSubtitle(albumCount: Int, songCount: Int) -> String? {
    var parts: [String] = []
    if albumCount > 0 { parts.append("\(albumCount) 张专辑") }
    if songCount > 0 { parts.append("\(songCount) 首歌曲") }
    return parts.isEmpty ? nil : parts.joined(separator: " · ")
}
