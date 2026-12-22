import SwiftUI
import NeonAuraCore

struct ChartImportTasksScreen: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    private enum TaskFilter: String, CaseIterable, Identifiable {
        case all = "全部"
        case active = "进行中"
        case done = "已完成"
        case attention = "异常"
        var id: String { rawValue }
    }

    @State private var filter: TaskFilter = .all
    @State private var reviewingTask: ChartImportTaskItem? = nil

    private let stages = ["排队", "下载", "打标", "归档", "扫描", "入库"]

    private var tasks: [ChartImportTaskItem] { store.chartHub.importTasks }

    private var filteredTasks: [ChartImportTaskItem] {
        switch filter {
        case .all: return tasks
        case .active: return tasks.filter { $0.status.isInFlight }
        case .done: return tasks.filter { $0.status == .DONE }
        case .attention: return tasks.filter { $0.status == .FAILED || $0.status == .NEEDS_REVIEW || $0.status == .CANCELED }
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            topBar

            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    filterStrip

                    if filteredTasks.isEmpty {
                        NeonEmptyStateView(
                            icon: "arrow.down.circle",
                            title: tasks.isEmpty ? "暂无补全入库任务" : "当前筛选下无任务",
                            message: tasks.isEmpty
                                ? "在榜单详情页或外部搜索结果中点击「补全」后，可在此实时追踪 6 阶段下载、审核确认与入库进度。"
                                : "切换上方状态筛选查看其他任务。"
                        )
                    } else {
                        LazyVStack(spacing: 10) {
                            ForEach(filteredTasks) { task in
                                taskCard(task)
                            }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 12)
                .padding(.bottom, 120)
            }
        }
        .neonAppBackground()
        .sheet(item: $reviewingTask) { task in
            ChartImportReviewSheet(task: task)
                .environment(\.neonTheme, theme)
        }
    }

    private var topBar: some View {
        HStack(spacing: 8) {
            Button {
                store.closeChartImportTasksScreen()
            } label: {
                Label("返回", systemImage: "chevron.left")
            }
            .buttonStyle(NeonSecondaryButtonStyle(compact: true))

            Text("补全入库进度")
                .font(theme.headlineFont(16, weight: .bold))
                .foregroundStyle(theme.textPrimary)

            Spacer()

            Button {
                store.refreshAllChartImportTasks(silentIfEmpty: false)
            } label: {
                if store.chartHub.isRefreshingImportTasks {
                    ProgressView().scaleEffect(0.75)
                } else {
                    Label("刷新", systemImage: "arrow.clockwise")
                }
            }
            .buttonStyle(NeonSecondaryButtonStyle(compact: true))
            .disabled(store.chartHub.isRefreshingImportTasks)

            if tasks.contains(where: { !$0.status.isInFlight }) {
                Button {
                    store.clearFinishedChartImportTasks()
                } label: {
                    Image(systemName: "trash")
                }
                .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.error))
                .accessibilityLabel("清理已完成记录")
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .background(theme.surface.opacity(0.92))
        .overlay(alignment: .bottom) {
            Rectangle().fill(theme.border.opacity(0.5)).frame(height: 0.6)
        }
    }

    private var filterStrip: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(TaskFilter.allCases) { item in
                    let count: Int = {
                        switch item {
                        case .all: return tasks.count
                        case .active: return tasks.filter { $0.status.isInFlight }.count
                        case .done: return tasks.filter { $0.status == .DONE }.count
                        case .attention: return tasks.filter { $0.status == .FAILED || $0.status == .NEEDS_REVIEW || $0.status == .CANCELED }.count
                        }
                    }()
                    NeonPillChip(
                        title: item.rawValue,
                        badge: count > 0 ? "\(count)" : nil,
                        isSelected: filter == item
                    ) {
                        filter = item
                    }
                    .fixedSize(horizontal: true, vertical: false)
                }
            }
        }
    }

    private func taskCard(_ task: ChartImportTaskItem) -> some View {
        let statusColor: Color = {
            switch task.status {
            case .DONE: return theme.success
            case .FAILED: return theme.error
            case .NEEDS_REVIEW: return theme.tertiary
            case .CANCELED: return theme.textMuted
            default: return theme.accent
            }
        }()
        let isBusy = store.chartHub.busyTaskIds.contains(task.taskId)

        return VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 10) {
                AsyncArtworkImage(
                    urlString: task.coverUrl,
                    cornerRadius: 8,
                    placeholderIcon: "music.note"
                )
                .frame(width: 44, height: 44)

                VStack(alignment: .leading, spacing: 3) {
                    Text(task.title)
                        .font(theme.bodyFont(14, weight: .semibold))
                        .foregroundStyle(theme.textPrimary)
                        .lineLimit(1)
                    HStack(spacing: 6) {
                        Text(task.artist)
                            .font(theme.captionFont(11.5))
                            .foregroundStyle(theme.textSecondary)
                            .lineLimit(1)
                        if !task.sourceChartName.isEmpty {
                            Text("· \(task.sourceChartName)")
                                .font(theme.captionFont(11))
                                .foregroundStyle(theme.textMuted)
                                .lineLimit(1)
                        }
                    }
                }

                Spacer(minLength: 4)

                NeonStatusBadge(
                    text: task.progress.map { "\(task.status.label) \($0)%" } ?? task.status.label,
                    color: statusColor
                )
            }

            if task.status.stageIndex >= 0 {
                HStack(spacing: 4) {
                    ForEach(Array(stages.enumerated()), id: \.offset) { idx, label in
                        let reached = idx <= task.status.stageIndex
                        VStack(spacing: 3) {
                            Capsule()
                                .fill(reached ? statusColor : theme.border.opacity(0.6))
                                .frame(height: 4)
                            Text(label)
                                .font(theme.captionFont(9.5, weight: reached ? .bold : .regular))
                                .foregroundStyle(reached ? statusColor : theme.textMuted)
                        }
                        .frame(maxWidth: .infinity)
                    }
                }
            }

            let detailText = !task.errorMessage.trimmed.isEmpty ? task.errorMessage : task.message
            if !detailText.trimmed.isEmpty {
                Text(detailText)
                    .font(theme.captionFont(11.5))
                    .foregroundStyle(task.status == .FAILED ? theme.error : theme.textSecondary)
                    .lineLimit(3)
            }

            HStack(spacing: 8) {
                if task.status == .NEEDS_REVIEW && task.effectiveReviewType != .NONE {
                    NeonStatusBadge(text: task.effectiveReviewType.label, color: theme.tertiary)
                }
                Spacer()
                if task.canPlayLossless {
                    Button {
                        store.playCompletedImportTask(task)
                    } label: {
                        Label("无损播放", systemImage: "play.fill")
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                } else if task.status == .NEEDS_REVIEW {
                    Button {
                        store.cancelChartImportTask(taskId: task.taskId)
                    } label: {
                        Label("取消", systemImage: "xmark")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.error))
                    .disabled(isBusy)

                    Button {
                        reviewingTask = task
                    } label: {
                        Label(
                            task.effectiveReviewType == .DUPLICATE_CONFLICT ? "处理冲突" : "审核确认",
                            systemImage: task.effectiveReviewType == .DUPLICATE_CONFLICT ? "exclamationmark.triangle.fill" : "checkmark.shield.fill"
                        )
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                    .disabled(isBusy)
                } else if task.status.isInFlight {
                    Button {
                        store.cancelChartImportTask(taskId: task.taskId)
                    } label: {
                        Label("取消任务", systemImage: "xmark.circle")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.error))
                    .disabled(isBusy)
                } else if task.status.isRetryable {
                    Button {
                        store.retryChartImportTask(task)
                    } label: {
                        Label("重试", systemImage: "arrow.clockwise")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.accent))
                    .disabled(isBusy)
                }
            }
        }
        .neonCard(padding: 12)
    }
}
