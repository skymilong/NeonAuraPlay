import SwiftUI
import NeonAuraCore

/// Frosted glass sheet body for in-player audio source replacement ("换源").
/// Designed to live inside `StageFrostedSheetHost` so it inherits the album-art
/// ambient palette and adapts cleanly to both iPhone bottom sheets and iPad landscape drawers.
struct TrackSourceReplaceSheetBody: View {
    @Environment(\.neonTheme) private var theme

    let targetTrack: JellyfinTrack
    let replaceState: TrackSourceReplaceUiState
    let palette: MusicOverlayPalette
    let onQueryChange: (String) -> Void
    let onSearch: (String) -> Void
    let onSelectSourceGroup: (String) -> Void
    let onTogglePreview: (MusicChartTrack) -> Void
    let onConfirmReplace: (JellyfinTrack, MusicChartTrack) -> Void

    @FocusState private var isSearchFocused: Bool

    private var isReplacingThisTrack: Bool {
        replaceState.isReplacingTrack(targetTrack.id)
    }

    private var queryBinding: Binding<String> {
        Binding(
            get: { replaceState.query },
            set: { onQueryChange($0) }
        )
    }

    var body: some View {
        VStack(spacing: 10) {
            currentTrackBanner

            if isReplacingThisTrack {
                replacingProgressBanner
            }

            searchBar

            if !replaceState.availableSources.isEmpty {
                ExternalSourceFilterBar(
                    sources: replaceState.availableSources,
                    selectedKey: replaceState.selectedSourceGroup,
                    frostedPalette: palette,
                    onSelect: { group in
                        isSearchFocused = false
                        onSelectSourceGroup(group)
                    }
                )
            }

            contentArea
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }

    // MARK: - Current Track Pill

    private var currentTrackBanner: some View {
        HStack(spacing: 8) {
            if let codec = MediaFileParser.formatShortContainer(targetTrack.container, preferAudio: true) {
                Text(codec)
                    .font(.system(size: 10, weight: .bold))
                    .foregroundStyle(palette.accent)
                    .padding(.horizontal, 7)
                    .padding(.vertical, 2.5)
                    .background(Capsule().fill(palette.accent.opacity(0.20)))
                    .overlay(Capsule().stroke(palette.accent.opacity(0.45), lineWidth: 0.7))
            }

            Text("当前曲目：\(targetTrack.title)")
                .font(theme.captionFont(12, weight: .medium))
                .foregroundStyle(palette.textSecondary)
                .lineLimit(1)

            Spacer(minLength: 0)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(palette.cardBg)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(palette.border.opacity(0.65), lineWidth: 0.7)
        )
    }

    // MARK: - Active Replacement Progress Banner

    private var replacingProgressBanner: some View {
        let pctText = replaceState.activeProgress.map { " · \($0)%" } ?? ""
        let detailText = replaceState.activeMessage.trimmed.isEmpty
            ? "完成后将自动清理缓存、刷新曲库并无缝续播"
            : replaceState.activeMessage.trimmed

        return HStack(spacing: 10) {
            ProgressView()
                .controlSize(.small)
                .tint(palette.accent)

            VStack(alignment: .leading, spacing: 2) {
                Text("换源进行中：\(replaceState.activeStatus.label)\(pctText)")
                    .font(theme.bodyFont(12.5, weight: .bold))
                    .foregroundStyle(palette.textPrimary)
                    .lineLimit(1)
                Text(detailText)
                    .font(theme.captionFont(11.5))
                    .foregroundStyle(palette.textSecondary)
                    .lineLimit(2)
            }

            Spacer(minLength: 0)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 9)
        .background(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(palette.cardBgSelected)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(palette.borderSelected, lineWidth: 0.9)
        )
    }

    // MARK: - Search Bar

    private var searchBar: some View {
        let canSearch = !replaceState.query.trimmed.isEmpty && !replaceState.isSearching

        return HStack(spacing: 8) {
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 13.5, weight: .semibold))
                    .foregroundStyle(palette.textSecondary)

                TextField(
                    "",
                    text: queryBinding,
                    prompt: Text("输入歌名或歌手搜索候选音源")
                        .foregroundColor(palette.textSecondary.opacity(0.65))
                )
                .font(theme.bodyFont(13.5, weight: .medium))
                .foregroundStyle(palette.textPrimary)
                .tint(palette.accent)
                .focused($isSearchFocused)
                .submitLabel(.search)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .onSubmit {
                    if canSearch {
                        isSearchFocused = false
                        onSearch(replaceState.query)
                    }
                }

                if !replaceState.query.isEmpty {
                    Button {
                        onQueryChange("")
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.system(size: 15))
                            .foregroundStyle(palette.textSecondary.opacity(0.8))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("清空搜索关键词")
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 9)
            .background(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .fill(palette.pillBg)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .stroke(isSearchFocused ? palette.borderSelected : palette.border, lineWidth: 0.85)
            )

            Button {
                isSearchFocused = false
                onSearch(replaceState.query)
            } label: {
                Text("搜索")
                    .font(theme.bodyFont(13, weight: .bold))
                    .foregroundStyle(canSearch ? palette.textPrimary : palette.textSecondary.opacity(0.55))
                    .padding(.horizontal, 14)
                    .padding(.vertical, 9)
                    .background(
                        Capsule()
                            .fill(canSearch ? palette.accent.opacity(0.28) : palette.pillBg)
                    )
                    .overlay(
                        Capsule()
                            .stroke(canSearch ? palette.accent.opacity(0.68) : palette.border, lineWidth: 0.85)
                    )
            }
            .buttonStyle(.plain)
            .disabled(!canSearch)
        }
    }

    // MARK: - Results / Status Content

    @ViewBuilder
    private var contentArea: some View {
        let visibleCandidates = replaceState.filteredCandidates

        if replaceState.isSearching && visibleCandidates.isEmpty {
            VStack(spacing: 12) {
                ProgressView()
                    .tint(palette.accent)
                Text("正在检索外部候选音源...")
                    .font(theme.bodyFont(13.5, weight: .medium))
                    .foregroundStyle(palette.textSecondary)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if replaceState.searchUnsupported {
            VStack(spacing: 10) {
                Image(systemName: "waveform.slash")
                    .font(.system(size: 28, weight: .light))
                    .foregroundStyle(palette.textSecondary.opacity(0.75))
                Text("当前榜单扩展服务暂不支持外部音源搜索接口")
                    .font(theme.bodyFont(13.5, weight: .medium))
                    .foregroundStyle(palette.textSecondary)
                    .multilineTextAlignment(.center)
            }
            .padding(.horizontal, 18)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if let err = replaceState.searchError?.trimmed, !err.isEmpty, visibleCandidates.isEmpty {
            VStack(spacing: 12) {
                Image(systemName: "exclamationmark.triangle")
                    .font(.system(size: 26, weight: .light))
                    .foregroundStyle(palette.accent)
                Text(err)
                    .font(theme.bodyFont(13))
                    .foregroundStyle(palette.textSecondary)
                    .multilineTextAlignment(.center)
                Button {
                    onSearch(replaceState.query)
                } label: {
                    Text("重试搜索")
                        .font(theme.bodyFont(13, weight: .semibold))
                        .foregroundStyle(palette.textPrimary)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 8)
                        .background(Capsule().fill(palette.pillBg))
                        .overlay(Capsule().stroke(palette.border, lineWidth: 0.85))
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 18)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if replaceState.candidates.isEmpty {
            VStack(spacing: 10) {
                Image(systemName: "music.note.list")
                    .font(.system(size: 28, weight: .light))
                    .foregroundStyle(palette.textSecondary.opacity(0.65))
                Text(replaceState.searchAttempted
                     ? "未找到候选音源，可尝试精简关键词后重新搜索"
                     : "输入关键词搜索可替换的外部音源")
                    .font(theme.bodyFont(13.5, weight: .medium))
                    .foregroundStyle(palette.textSecondary)
                    .multilineTextAlignment(.center)
            }
            .padding(.horizontal, 18)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if visibleCandidates.isEmpty {
            VStack(spacing: 10) {
                Image(systemName: "line.3.horizontal.decrease.circle")
                    .font(.system(size: 26, weight: .light))
                    .foregroundStyle(palette.textSecondary.opacity(0.75))
                Text("当前音源分类下暂无候选结果")
                    .font(theme.bodyFont(13.5, weight: .medium))
                    .foregroundStyle(palette.textSecondary)
                Button {
                    onSelectSourceGroup("all")
                } label: {
                    Text("查看全部音源")
                        .font(theme.captionFont(12.5, weight: .semibold))
                        .foregroundStyle(palette.textPrimary)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 7)
                        .background(Capsule().fill(palette.pillBg))
                        .overlay(Capsule().stroke(palette.border, lineWidth: 0.85))
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 18)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            ScrollView(showsIndicators: true) {
                LazyVStack(spacing: 8) {
                    if replaceState.isSearching {
                        HStack(spacing: 8) {
                            ProgressView()
                                .controlSize(.small)
                                .tint(palette.accent)
                            Text("正在补充更多候选音源...")
                                .font(theme.captionFont(12))
                                .foregroundStyle(palette.textSecondary)
                        }
                        .padding(.vertical, 4)
                    }
                    ForEach(
                        Array(visibleCandidates.enumerated()),
                        id: \.offset
                    ) { _, candidate in
                        candidateRow(candidate)
                    }
                }
                .padding(.vertical, 2)
            }
        }
    }

    // MARK: - Candidate Row

    private func candidateRow(_ candidate: MusicChartTrack) -> some View {
        let isPreviewingThis = replaceState.previewCandidateKey == candidate.uniqueKey
        let isBufferingThis = isPreviewingThis && replaceState.isPreviewBuffering
        let isPlayingThis = isPreviewingThis && replaceState.isPreviewPlaying
        let canReplace = !replaceState.isSubmitting && !isReplacingThisTrack

        let metaParts: [String] = [
            candidate.artist.trimmed,
            candidate.album.trimmed,
            candidate.durationMs > 0 ? MediaFileParser.formatDurationMs(candidate.durationMs) : ""
        ].filter { !$0.isEmpty }
        let metaLine = metaParts.joined(separator: " · ")

        return HStack(spacing: 10) {
            // Tapping the main info area toggles audition preview when streamable
            Button {
                if candidate.canPreviewStream {
                    isSearchFocused = false
                    onTogglePreview(candidate)
                }
            } label: {
                HStack(spacing: 10) {
                    AsyncArtworkImage(
                        urlString: candidate.coverUrl,
                        authHeader: nil,
                        cornerRadius: 10,
                        placeholderIcon: "music.note"
                    )
                    .frame(width: 44, height: 44)

                    VStack(alignment: .leading, spacing: 3) {
                        Text(candidate.title)
                            .font(theme.bodyFont(14, weight: .semibold))
                            .foregroundStyle(isPreviewingThis ? palette.accent : palette.textPrimary)
                            .lineLimit(1)

                        if !metaLine.isEmpty {
                            Text(metaLine)
                                .font(theme.captionFont(11.5))
                                .foregroundStyle(palette.textSecondary)
                                .lineLimit(1)
                        }

                        ExternalSourceBadgeStrip(
                            track: candidate,
                            showMatchedBadge: false,
                            frostedPalette: palette
                        )
                    }

                    Spacer(minLength: 0)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            // Isolated Audition Preview Button
            Button {
                isSearchFocused = false
                onTogglePreview(candidate)
            } label: {
                ZStack {
                    Circle()
                        .fill(isPreviewingThis ? palette.accent.opacity(0.24) : palette.pillBg)
                        .frame(width: 34, height: 34)
                    if isBufferingThis {
                        ProgressView()
                            .controlSize(.mini)
                            .tint(palette.accent)
                    } else {
                        Image(systemName: isPlayingThis ? "stop.fill" : "play.fill")
                            .font(.system(size: 12.5, weight: .bold))
                            .foregroundStyle(
                                candidate.canPreviewStream
                                ? (isPreviewingThis ? palette.accent : palette.textPrimary)
                                : palette.textSecondary.opacity(0.40)
                            )
                    }
                }
                .frame(width: 40, height: 40)
                .contentShape(Circle())
            }
            .buttonStyle(.plain)
            .disabled(!candidate.canPreviewStream)
            .accessibilityLabel(isPlayingThis ? "停止试听" : "试听候选音源")

            // Confirm Replace Button
            Button {
                isSearchFocused = false
                onConfirmReplace(targetTrack, candidate)
            } label: {
                Text(replaceState.isSubmitting ? "提交中" : "替换")
                    .font(theme.captionFont(12.5, weight: .bold))
                    .foregroundStyle(canReplace ? palette.textPrimary : palette.textSecondary.opacity(0.55))
                    .padding(.horizontal, 12)
                    .padding(.vertical, 7)
                    .background(
                        Capsule()
                            .fill(canReplace ? palette.accent.opacity(0.24) : palette.pillBg)
                    )
                    .overlay(
                        Capsule()
                            .stroke(canReplace ? palette.accent.opacity(0.66) : palette.border, lineWidth: 0.85)
                    )
            }
            .buttonStyle(.plain)
            .disabled(!canReplace)
            .accessibilityLabel("替换为 \(candidate.title)")
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .background(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .fill(isPreviewingThis ? palette.cardBgSelected : palette.cardBg)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .stroke(isPreviewingThis ? palette.borderSelected : palette.border.opacity(0.55), lineWidth: 0.8)
        )
    }
}
