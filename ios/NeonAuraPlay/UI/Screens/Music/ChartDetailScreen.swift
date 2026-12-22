import SwiftUI
import NeonAuraCore

struct ChartDetailScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    private var hub: ChartHubUiState { store.chartHub }
    private var detail: MusicChartDetail? { hub.selectedChart }

    private var displayedTracks: [MusicChartTrack] {
        guard let detail else { return [] }
        return hub.onlyMatchedFilter ? detail.tracks.filter(\.isMatchedInLibrary) : detail.tracks
    }

    var body: some View {
        Group {
            if let detail {
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        immersiveChartHero(detail)

                        VStack(alignment: .leading, spacing: 12) {
                            if let err = hub.detailError, !err.isEmpty {
                                HStack(spacing: 8) {
                                    Image(systemName: "exclamationmark.triangle.fill")
                                        .foregroundStyle(theme.error)
                                    Text(err)
                                        .font(theme.captionFont(12.5))
                                        .foregroundStyle(theme.error)
                                }
                                .neonCard(padding: 12)
                            }

                            if hub.isLoadingDetail && detail.tracks.isEmpty {
                                ProgressView("正在拉取榜单曲目与曲库匹配结果...")
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 48)
                            } else if displayedTracks.isEmpty {
                                NeonEmptyStateView(
                                    icon: hub.onlyMatchedFilter ? "line.3.horizontal.decrease.circle" : "music.note.list",
                                    title: hub.onlyMatchedFilter ? "当前榜单暂无已入库曲目" : "榜单暂无曲目数据",
                                    message: hub.onlyMatchedFilter ? "关闭「仅看已入库」可查看全部上榜歌曲并一键补全入库。" : "点击右上角刷新重试。"
                                )
                            } else {
                                LazyVStack(spacing: 6) {
                                    ForEach(displayedTracks) { track in
                                        chartTrackRow(track)
                                    }
                                }
                            }
                        }
                        .padding(.horizontal, 16)
                        .padding(.top, 10)
                        .padding(.bottom, 120)
                    }
                }
            }
        }
        .neonAppBackground()
    }

    private func immersiveChartHero(_ detail: MusicChartDetail) -> some View {
        let total = max(1, detail.effectiveTrackCount)
        let matched = detail.effectiveMatchedCount
        let ratio = min(1.0, max(0.0, Double(matched) / Double(total)))

        let pillActions: [HeroFloatingPillAction] = [
            HeroFloatingPillAction(
                id: "play_all",
                icon: "play.fill",
                label: "播放全部",
                highlighted: true,
                isEnabled: !displayedTracks.isEmpty
            ) {
                store.playAllChartTracks()
            },
            HeroFloatingPillAction(
                id: "only_matched",
                icon: hub.onlyMatchedFilter ? "checkmark.circle.fill" : "line.3.horizontal.decrease.circle",
                label: hub.onlyMatchedFilter ? "已入库(\(matched))" : "仅看已入库",
                highlighted: hub.onlyMatchedFilter,
                accentTint: theme.success
            ) {
                store.toggleChartOnlyMatchedFilter()
            },
            HeroFloatingPillAction(
                id: "sync_playlist",
                icon: "music.note.list",
                label: "存歌单",
                isLoading: hub.isSyncingPlaylist,
                isEnabled: matched > 0,
                accentTint: theme.secondary
            ) {
                store.syncChartMatchedToJellyfinPlaylist()
            }
        ]

        return ImmersiveBlurredCoverHero(
            coverUrl: detail.coverUrl,
            placeholderIcon: "chart.bar.fill",
            title: detail.name,
            onBack: { store.closeMusicChart() },
            topTrailing: {
                HStack(spacing: 8) {
                    Button {
                        store.openChartImportTasksScreen()
                    } label: {
                        HStack(spacing: 5) {
                            Image(systemName: "arrow.down.circle.fill")
                                .font(.system(size: 12.5, weight: .bold))
                            Text(hub.activeImportCount > 0 ? "补全 (\(hub.activeImportCount))" : "补全进度")
                                .font(theme.captionFont(12, weight: .semibold))
                                .lineLimit(1)
                                .fixedSize(horizontal: true, vertical: false)
                        }
                        .foregroundStyle(.white)
                        .padding(.horizontal, 11)
                        .padding(.vertical, 7)
                        .background(
                            Capsule().fill(hub.activeImportCount > 0 ? theme.accent.opacity(0.85) : Color.black.opacity(0.36))
                        )
                        .overlay(Capsule().stroke(Color.white.opacity(0.18), lineWidth: 0.7))
                    }
                    .buttonStyle(.plain)

                    Button {
                        store.refreshSelectedChart()
                    } label: {
                        Group {
                            if hub.isLoadingDetail {
                                ProgressView().tint(.white).scaleEffect(0.72)
                            } else {
                                Image(systemName: "arrow.clockwise")
                                    .font(.system(size: 14, weight: .bold))
                                    .foregroundStyle(.white)
                            }
                        }
                        .frame(width: 34, height: 34)
                        .background(Circle().fill(Color.black.opacity(0.36)))
                        .overlay(Circle().stroke(Color.white.opacity(0.18), lineWidth: 0.7))
                    }
                    .buttonStyle(.plain)
                    .disabled(hub.isLoadingDetail)
                    .accessibilityLabel("刷新榜单")
                }
            },
            metaContent: {
                HStack(spacing: 6) {
                    if !detail.source.isEmpty {
                        Text(detail.source)
                            .font(.system(size: 10.5, weight: .bold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 7)
                            .padding(.vertical, 2)
                            .background(Capsule().fill(theme.accent.opacity(0.85)))
                    }
                    if !detail.updatedAt.isEmpty {
                        Text("更新于 \(detail.updatedAt)")
                            .font(theme.captionFont(11.5))
                            .foregroundStyle(.white.opacity(0.76))
                            .lineLimit(1)
                    }
                }

                VStack(alignment: .leading, spacing: 5) {
                    Text("曲库已收录 \(matched) / \(detail.effectiveTrackCount) 首")
                        .font(theme.captionFont(12, weight: .semibold))
                        .foregroundStyle(Color(hex: "#6EF2B2"))
                    GeometryReader { geo in
                        ZStack(alignment: .leading) {
                            Capsule().fill(Color.white.opacity(0.18))
                            Capsule()
                                .fill(Color(hex: "#6EF2B2"))
                                .frame(width: geo.size.width * ratio)
                        }
                    }
                    .frame(height: 5)
                }
                .padding(.top, 4)
            },
            pillActions: pillActions
        )
    }

    private func chartTrackRow(_ track: MusicChartTrack) -> some View {
        let rankColor: Color = {
            switch track.rank {
            case 1: return theme.accent
            case 2: return theme.secondary
            case 3: return theme.tertiary
            default: return theme.textMuted
            }
        }()
        let isCurrentlyPlaying: Bool = {
            guard let cur = store.music.currentTrack else { return false }
            if let jfId = track.jellyfinItemId, !jfId.isEmpty, cur.id == jfId { return true }
            return cur.id == "chart_preview:\(track.uniqueKey)"
        }()

        return HStack(spacing: 10) {
            Text("\(track.rank)")
                .font(theme.bodyFont(14, weight: .bold))
                .foregroundStyle(rankColor)
                .frame(width: 28, alignment: .center)

            AsyncArtworkImage(
                urlString: track.coverUrl ?? detail?.coverUrl,
                cornerRadius: 8,
                placeholderIcon: "music.note"
            )
            .frame(width: 44, height: 44)

            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Text(track.title)
                        .font(theme.bodyFont(14, weight: .semibold))
                        .foregroundStyle(isCurrentlyPlaying ? theme.accent : theme.textPrimary)
                        .lineLimit(1)

                    if track.isMatchedInLibrary {
                        NeonStatusBadge(text: "无损", color: theme.success)
                    } else if track.canPreviewStream {
                        NeonStatusBadge(text: "试听", color: theme.secondary)
                    }
                }

                HStack(spacing: 6) {
                    Text(track.album.isEmpty ? track.artist : "\(track.artist) · \(track.album)")
                        .font(theme.captionFont(11.5))
                        .foregroundStyle(theme.textSecondary)
                        .lineLimit(1)

                    if let msg = track.importMessage, !msg.isEmpty, !track.isMatchedInLibrary {
                        Text("· \(msg)")
                            .font(theme.captionFont(11))
                            .foregroundStyle(track.importStatus == .FAILED ? theme.error : theme.tertiary)
                            .lineLimit(1)
                    }
                }
            }

            Spacer(minLength: 4)

            trailingAction(for: track)
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 9)
        .background(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(isCurrentlyPlaying ? theme.accentSoft.opacity(0.65) : theme.surfaceElevated)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(isCurrentlyPlaying ? theme.accent.opacity(0.55) : theme.border.opacity(0.45), lineWidth: 0.8)
        )
        .contentShape(Rectangle())
        .onTapGesture {
            store.playChartTrack(track)
        }
    }

    @ViewBuilder
    private func trailingAction(for track: MusicChartTrack) -> some View {
        if track.isMatchedInLibrary {
            Button {
                store.playChartTrack(track)
            } label: {
                Image(systemName: "play.circle.fill")
                    .font(.system(size: 24))
                    .foregroundStyle(theme.success)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("无损播放")
        } else if track.importStatus.isInFlight {
            Button {
                store.openChartImportTasksScreen()
            } label: {
                let pct = track.importProgress.map { " \($0)%" } ?? ""
                Text("\(track.importStatus.label)\(pct)")
                    .font(theme.captionFont(11, weight: .bold))
                    .foregroundStyle(theme.accent)
                    .padding(.horizontal, 9)
                    .padding(.vertical, 5)
                    .background(Capsule().fill(theme.accentSoft))
            }
            .buttonStyle(.plain)
        } else {
            Button {
                store.requestChartTrackImport(track)
            } label: {
                Label(track.importStatus == .FAILED ? "重试" : "补全", systemImage: track.importStatus == .FAILED ? "arrow.clockwise" : "arrow.down.to.line")
                    .font(theme.captionFont(11.5, weight: .bold))
            }
            .buttonStyle(
                NeonSecondaryButtonStyle(
                    compact: true,
                    tint: track.importStatus == .FAILED ? theme.error : theme.accent
                )
            )
        }
    }
}
