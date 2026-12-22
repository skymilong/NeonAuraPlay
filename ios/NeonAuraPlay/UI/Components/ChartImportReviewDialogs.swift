import SwiftUI
import NeonAuraCore

/// Interactive review sheet for `NEEDS_REVIEW` import tasks (`v1.0.12`):
/// - `.METADATA`: edit Title / Artist / Album (with optional one-tap suggestion apply) and approve.
/// - `.DUPLICATE_CONFLICT`: inspect existing library path and choose Replace / Keep Both / Cancel.
struct ChartImportReviewSheet: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    let task: ChartImportTaskItem

    @State private var titleDraft: String
    @State private var artistDraft: String
    @State private var albumDraft: String
    @State private var showKeepEditor = false

    init(task: ChartImportTaskItem) {
        self.task = task
        _titleDraft = State(initialValue: task.preferredReviewTitle)
        _artistDraft = State(initialValue: task.preferredReviewArtist)
        _albumDraft = State(initialValue: task.preferredReviewAlbum)
    }

    private var isDuplicateConflict: Bool {
        task.effectiveReviewType == .DUPLICATE_CONFLICT
    }

    private var isBusy: Bool {
        store.chartHub.busyTaskIds.contains(task.taskId)
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    headerCard

                    if isDuplicateConflict {
                        duplicateConflictSection
                    } else {
                        metadataReviewSection
                    }
                }
                .padding(16)
            }
            .neonAppBackground()
            .navigationTitle(isDuplicateConflict ? "处理重名冲突" : "审核曲目信息")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
            }
        }
    }

    private var headerCard: some View {
        HStack(spacing: 12) {
            AsyncArtworkImage(
                urlString: task.coverUrl,
                cornerRadius: 10,
                placeholderIcon: "music.note"
            )
            .frame(width: 52, height: 52)

            VStack(alignment: .leading, spacing: 4) {
                Text(task.title)
                    .font(theme.bodyFont(15, weight: .bold))
                    .foregroundStyle(theme.textPrimary)
                    .lineLimit(2)
                Text(task.artist)
                    .font(theme.captionFont(12.5))
                    .foregroundStyle(theme.textSecondary)
                    .lineLimit(1)
                NeonStatusBadge(
                    text: isDuplicateConflict ? "曲库重名冲突" : "元数据待确认",
                    color: theme.tertiary
                )
            }
            Spacer(minLength: 0)
        }
        .neonCard(padding: 12)
    }

    private var metadataReviewSection: some View {
        VStack(alignment: .leading, spacing: 14) {
            if let suggestion = task.reviewSuggestion, suggestion.hasAnyField {
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Label("服务端智能匹配建议", systemImage: "sparkles")
                            .font(theme.captionFont(12.5, weight: .bold))
                            .foregroundStyle(theme.accent)
                        Spacer()
                        if let conf = suggestion.confidence {
                            NeonStatusBadge(text: "置信度 \(Int(round(conf * 100)))%", color: theme.secondary)
                        }
                    }
                    if !suggestion.title.trimmed.isEmpty {
                        Text("歌名：\(suggestion.title)  ·  歌手：\(suggestion.artist.isEmpty ? "—" : suggestion.artist)")
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.textPrimary)
                    }
                    if !suggestion.album.trimmed.isEmpty {
                        Text("专辑：\(suggestion.album)")
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.textSecondary)
                    }
                    if !suggestion.reason.trimmed.isEmpty {
                        Text(suggestion.reason)
                            .font(theme.captionFont(11.5))
                            .foregroundStyle(theme.textMuted)
                    }
                    Button {
                        if !suggestion.title.trimmed.isEmpty { titleDraft = suggestion.title.trimmed }
                        if !suggestion.artist.trimmed.isEmpty { artistDraft = suggestion.artist.trimmed }
                        if !suggestion.album.trimmed.isEmpty { albumDraft = suggestion.album.trimmed }
                    } label: {
                        Label("一键采用建议信息", systemImage: "wand.and.stars")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.accent))
                }
                .neonCard(padding: 12)
            }

            metadataFieldsCard

            HStack(spacing: 10) {
                Button {
                    store.cancelChartImportTask(taskId: task.taskId)
                    dismiss()
                } label: {
                    Label("取消任务", systemImage: "xmark.circle")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(NeonSecondaryButtonStyle(tint: theme.error))
                .disabled(isBusy)

                Button {
                    store.approveChartImportTask(
                        taskId: task.taskId,
                        title: titleDraft.trimmed,
                        artist: artistDraft.trimmed,
                        album: albumDraft.trimmed
                    )
                    dismiss()
                } label: {
                    Label("确认并入库", systemImage: "checkmark.circle.fill")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(NeonPrimaryButtonStyle())
                .disabled(isBusy || titleDraft.trimmed.isEmpty)
            }
        }
    }

    private var duplicateConflictSection: some View {
        VStack(alignment: .leading, spacing: 14) {
            VStack(alignment: .leading, spacing: 6) {
                Label("媒体库中已存在同名文件", systemImage: "exclamationmark.triangle.fill")
                    .font(theme.bodyFont(14, weight: .bold))
                    .foregroundStyle(theme.tertiary)
                if !task.existingLibraryPath.trimmed.isEmpty {
                    Text(task.existingLibraryPath)
                        .font(.system(size: 11.5, design: .monospaced))
                        .foregroundStyle(theme.textSecondary)
                        .padding(8)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(RoundedRectangle(cornerRadius: 8).fill(theme.surfaceElevated))
                }
                Text("请选择覆盖旧文件、重命名保留两版，或取消本次入库。")
                    .font(theme.captionFont(12))
                    .foregroundStyle(theme.textSecondary)
            }
            .neonCard(padding: 12)

            if showKeepEditor {
                metadataFieldsCard
            }

            VStack(spacing: 10) {
                Button {
                    store.resolveChartImportConflict(taskId: task.taskId, action: "replace")
                    dismiss()
                } label: {
                    Label("覆盖曲库原文件 (Replace)", systemImage: "arrow.triangle.2.circlepath")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(NeonPrimaryButtonStyle())
                .disabled(isBusy)

                if showKeepEditor {
                    Button {
                        store.resolveChartImportConflict(
                            taskId: task.taskId,
                            action: "keep",
                            title: titleDraft.trimmed,
                            artist: artistDraft.trimmed,
                            album: albumDraft.trimmed
                        )
                        dismiss()
                    } label: {
                        Label("确认按新名称保留两版 (Keep)", systemImage: "plus.rectangle.on.rectangle")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(tint: theme.accent))
                    .disabled(isBusy || titleDraft.trimmed.isEmpty)
                } else {
                    Button {
                        withAnimation(.easeInOut(duration: 0.18)) { showKeepEditor = true }
                    } label: {
                        Label("修改歌名并保留两版 (Keep)", systemImage: "pencil.and.outline")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(tint: theme.accent))
                    .disabled(isBusy)
                }

                Button {
                    store.resolveChartImportConflict(taskId: task.taskId, action: "cancel")
                    dismiss()
                } label: {
                    Label("放弃入库并取消任务", systemImage: "trash")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(NeonSecondaryButtonStyle(tint: theme.error))
                .disabled(isBusy)
            }
        }
    }

    private var metadataFieldsCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("入库标签元数据")
                .font(theme.bodyFont(13.5, weight: .bold))
                .foregroundStyle(theme.textPrimary)

            labeledField("歌名（必填）", text: $titleDraft, placeholder: "输入规范歌名")
            labeledField("歌手", text: $artistDraft, placeholder: "输入歌手名")
            labeledField("专辑", text: $albumDraft, placeholder: "可选，留空按单曲归档")
        }
        .neonCard(padding: 12)
    }

    private func labeledField(_ label: String, text: Binding<String>, placeholder: String) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(label)
                .font(theme.captionFont(11.5, weight: .semibold))
                .foregroundStyle(theme.textSecondary)
            TextField(placeholder, text: text)
                .font(theme.bodyFont(14))
                .foregroundStyle(theme.textPrimary)
                .padding(.horizontal, 10)
                .padding(.vertical, 8)
                .background(RoundedRectangle(cornerRadius: 10).fill(theme.surfaceElevated))
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(theme.border, lineWidth: 0.8))
        }
    }
}
