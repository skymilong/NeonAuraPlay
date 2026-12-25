import SwiftUI
import NeonAuraCore

// MARK: - Video SubMode Toggle Pill

struct VideoSubModeTogglePill: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    var body: some View {
        HStack(spacing: 2) {
            ForEach(VideoSubMode.allCases) { mode in
                let isSelected = store.videoSubMode == mode
                Button {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        store.switchVideoSubMode(mode)
                    }
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: mode.systemIcon)
                            .font(.system(size: 11, weight: .bold))
                        Text(mode.displayTitle)
                            .font(theme.labelFont(12, weight: .semibold))
                    }
                    .foregroundStyle(isSelected ? theme.onAccent : theme.textSecondary)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5.5)
                    .background(
                        Capsule().fill(isSelected ? (mode == .KTV ? theme.accent : theme.secondary) : Color.clear)
                    )
                }
                .buttonStyle(.plain)
            }
        }
        .padding(3)
        .background(Capsule().fill(theme.surfaceElevated))
        .overlay(Capsule().stroke(theme.border, lineWidth: theme.borderWidth))
    }
}

// MARK: - Global Toast & Error Banners

struct GlobalToastBanner: View {
    @Environment(\.neonTheme) private var theme
    let message: String
    let onDismiss: () -> Void

    var body: some View {
        HStack(spacing: 7) {
            Image(systemName: "checkmark.circle.fill")
                .font(.system(size: 13.5, weight: .semibold))
                .foregroundStyle(theme.success)
            Text(message)
                .font(theme.bodyFont(12.5, weight: .medium))
                .foregroundStyle(theme.textPrimary)
                .lineLimit(2)
                .multilineTextAlignment(.leading)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 8.5)
        .background(
            Capsule()
                .fill(theme.surface.opacity(0.95))
                .shadow(color: Color.black.opacity(0.24), radius: 10, y: 4)
        )
        .overlay(Capsule().stroke(theme.success.opacity(0.42), lineWidth: 0.9))
        .frame(maxWidth: 420)
        .padding(.horizontal, 16)
        .contentShape(Capsule())
        .onTapGesture(perform: onDismiss)
        .transition(.move(edge: .top).combined(with: .opacity))
    }
}

struct GlobalErrorBanner: View {
    @Environment(\.neonTheme) private var theme
    let message: String
    let onDismiss: () -> Void

    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: "exclamationmark.triangle.fill")
                .foregroundStyle(theme.error)
            Text(message)
                .font(theme.bodyFont(13, weight: .medium))
                .foregroundStyle(theme.textPrimary)
                .lineLimit(3)
            Spacer(minLength: 4)
            Button("知道了", action: onDismiss)
                .font(theme.labelFont(12, weight: .bold))
                .foregroundStyle(theme.error)
                .buttonStyle(.plain)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 11)
        .background(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .fill(theme.surface.opacity(0.98))
                .shadow(color: Color.black.opacity(0.32), radius: 14, y: 6)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .stroke(theme.error.opacity(0.55), lineWidth: 1)
        )
    }
}

// MARK: - Order Song Dialog (Custom Singer Name & Pin)

struct OrderSongDialog: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    let item: RemoteMediaItem
    @State private var singerName = ""
    @State private var pinToTop = false

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 16) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(item.title)
                        .font(theme.titleFont(16, weight: .bold))
                        .foregroundStyle(theme.textPrimary)
                    Text(item.artist)
                        .font(theme.bodyFont(13))
                        .foregroundStyle(theme.textSecondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .neonCard(elevated: true)

                VStack(alignment: .leading, spacing: 6) {
                    Text("点歌人昵称（用于公平轮唱分组）")
                        .font(theme.captionFont(12.5, weight: .semibold))
                        .foregroundStyle(theme.textSecondary)
                    TextField("默认使用房主", text: $singerName)
                        .font(theme.bodyFont(14))
                        .padding(12)
                        .background(RoundedRectangle(cornerRadius: theme.inputCorner).fill(theme.surfaceElevated))
                        .overlay(RoundedRectangle(cornerRadius: theme.inputCorner).stroke(theme.border, lineWidth: theme.borderWidth))
                }

                if !store.singers.isEmpty {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(store.singers, id: \.username) { singer in
                                NeonPillChip(title: singer.username, isSelected: singerName == singer.username) {
                                    singerName = singer.username
                                }
                            }
                        }
                    }
                }

                Toggle("置顶插播（下一首立即唱）", isOn: $pinToTop)
                    .font(theme.bodyFont(14, weight: .medium))
                    .foregroundStyle(theme.textPrimary)
                    .tint(theme.accent)

                Spacer()
            }
            .padding(16)
            .background(theme.background.ignoresSafeArea())
            .navigationTitle("KTV 点歌")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("确认点歌") {
                        let user = singerName.trimmed.isEmpty ? store.settings.defaultUsername : singerName.trimmed
                        store.enqueueSong(item, username: user, pinToTop: pinToTop)
                        store.toastMessage = "已为 \(user) 点歌《\(item.title)》"
                        dismiss()
                    }
                }
            }
        }
        .onAppear {
            singerName = store.settings.defaultUsername
        }
    }
}

// MARK: - Personal Playlist Item Editor Dialog

struct PersonalPlaylistEditorDialog: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    var editingItem: PersonalPlaylistItemEntity? = nil
    @State private var title = ""
    @State private var artist = ""
    @State private var username = ""
    @State private var note = ""

    var body: some View {
        NavigationStack {
            Form {
                Section("歌曲信息") {
                    TextField("歌名（必填）", text: $title)
                    TextField("歌手", text: $artist)
                    TextField("所属歌手 / 昵称", text: $username)
                    TextField("备注（如：降 2 个半音 / 必唱）", text: $note)
                }
            }
            .navigationTitle(editingItem == nil ? "新增个人常唱歌单" : "编辑个人歌单")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        let cleanTitle = title.trimmed
                        guard !cleanTitle.isEmpty else { return }
                        let cleanArtist = artist.trimmed.isEmpty ? "未知歌手" : artist.trimmed
                        let cleanUser = username.trimmed.isEmpty ? store.settings.defaultUsername : username.trimmed
                        if let editing = editingItem {
                            store.updatePersonalPlaylist(
                                id: editing.id,
                                title: cleanTitle,
                                artist: cleanArtist,
                                username: cleanUser,
                                note: note.trimmed
                            )
                            store.toastMessage = "已更新个人歌单"
                        } else {
                            store.addPersonalPlaylist(
                                title: cleanTitle,
                                artist: cleanArtist,
                                username: cleanUser,
                                note: note.trimmed
                            )
                            store.toastMessage = "已加入个人常唱歌单"
                        }
                        dismiss()
                    }
                    .disabled(title.trimmed.isEmpty)
                }
            }
        }
        .onAppear {
            if let editingItem {
                title = editingItem.title
                artist = editingItem.artist
                username = editingItem.username
                note = editingItem.note
            } else {
                username = store.settings.defaultUsername
            }
        }
    }
}
