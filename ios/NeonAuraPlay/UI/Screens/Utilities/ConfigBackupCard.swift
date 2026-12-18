import SwiftUI
import UIKit
import NeonAuraCore

struct ConfigBackupCard: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    @State private var exportPassword = ""
    @State private var exportedPayload = ""
    @State private var showingShareSheet = false

    @State private var importPayload = ""
    @State private var importPassword = ""
    @State private var previewBundle: ConfigBackupBundle? = nil
    @State private var statusError: String? = nil
    @State private var isApplying = false

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            NeonSectionHeader(
                title: "加密配置迁移与备份",
                subtitle: "AES-256-GCM · 与 Android NKCFG1 互通",
                icon: "lock.shield.fill"
            )

            Text("使用分享密码生成加密文本包（\(EncryptedConfigBackup.prefix)），完整迁移 Jellyfin、OpenList、AI、样式包与全部参数。凭据仅在本机加解密，不写入日志。")
                .font(theme.captionFont(12))
                .foregroundStyle(theme.textSecondary)

            // Export Section
            VStack(alignment: .leading, spacing: 8) {
                Text("导出加密配置包")
                    .font(theme.labelFont(13, weight: .bold))
                    .foregroundStyle(theme.textPrimary)

                HStack(spacing: 8) {
                    SecureField("设置至少 4 位分享密码", text: $exportPassword)
                        .font(theme.bodyFont(13.5))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 9)
                        .background(RoundedRectangle(cornerRadius: 10).fill(theme.surfaceElevated))
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(theme.border.opacity(0.7), lineWidth: 0.8))

                    Button("生成") {
                        statusError = nil
                        do {
                            let cipher = try store.exportBackup(password: exportPassword)
                            exportedPayload = cipher
                            UIPasteboard.general.string = cipher
                            store.toastMessage = "已生成加密配置包并复制到剪贴板"
                        } catch {
                            statusError = error.localizedDescription
                        }
                    }
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                    .disabled(exportPassword.trimmed.count < 4)
                }

                if !exportedPayload.isEmpty {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(exportedPayload)
                            .font(.system(size: 11, design: .monospaced))
                            .foregroundStyle(theme.textSecondary)
                            .lineLimit(3)
                            .padding(8)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(RoundedRectangle(cornerRadius: 8).fill(theme.surfaceHighest))

                        HStack(spacing: 8) {
                            Button {
                                UIPasteboard.general.string = exportedPayload
                                store.toastMessage = "已复制加密配置包"
                            } label: {
                                Label("复制密文", systemImage: "doc.on.doc")
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true))

                            Button {
                                showingShareSheet = true
                            } label: {
                                Label("分享给其他设备", systemImage: "square.and.arrow.up")
                            }
                            .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.secondary))
                        }
                    }
                }
            }

            Divider().background(theme.border.opacity(0.6))

            // Import Section
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text("导入并解密配置包")
                        .font(theme.labelFont(13, weight: .bold))
                        .foregroundStyle(theme.textPrimary)
                    Spacer()
                    Button("粘贴剪贴板") {
                        if let paste = UIPasteboard.general.string {
                            importPayload = paste
                        }
                    }
                    .font(theme.captionFont(11.5, weight: .semibold))
                    .foregroundStyle(theme.secondary)
                    .buttonStyle(.plain)
                }

                TextField("粘贴 NKCFG1:... 加密文本", text: $importPayload, axis: .vertical)
                    .font(.system(size: 12, design: .monospaced))
                    .lineLimit(2...4)
                    .padding(10)
                    .background(RoundedRectangle(cornerRadius: 10).fill(theme.surfaceElevated))
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(theme.border.opacity(0.7), lineWidth: 0.8))

                HStack(spacing: 8) {
                    SecureField("输入解密密码", text: $importPassword)
                        .font(theme.bodyFont(13.5))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 9)
                        .background(RoundedRectangle(cornerRadius: 10).fill(theme.surfaceElevated))
                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(theme.border.opacity(0.7), lineWidth: 0.8))

                    Button("解密预览") {
                        statusError = nil
                        do {
                            previewBundle = try store.previewBackup(importPayload, password: importPassword)
                        } catch {
                            previewBundle = nil
                            statusError = error.localizedDescription
                        }
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.accent))
                    .disabled(importPayload.trimmed.isEmpty || importPassword.trimmed.isEmpty)
                }
            }

            if let bundle = previewBundle {
                VStack(alignment: .leading, spacing: 8) {
                    Label("解密成功 · 待恢复配置预览", systemImage: "checkmark.seal.fill")
                        .font(theme.labelFont(13, weight: .bold))
                        .foregroundStyle(theme.success)

                    Text("包含：\(bundle.buildSummary())")
                        .font(theme.captionFont(12))
                        .foregroundStyle(theme.textPrimary)

                    if !bundle.settings.jellyfinConfig.serverUrl.isEmpty {
                        Text("Jellyfin: \(bundle.settings.jellyfinConfig.serverUrl)")
                            .font(theme.captionFont(11.5))
                            .foregroundStyle(theme.textSecondary)
                            .lineLimit(1)
                    }

                    HStack(spacing: 10) {
                        Button("取消") {
                            previewBundle = nil
                        }
                        .buttonStyle(NeonSecondaryButtonStyle(compact: true))

                        Button {
                            isApplying = true
                            Task {
                                do {
                                    try await store.applyBackup(bundle)
                                    previewBundle = nil
                                    importPayload = ""
                                    importPassword = ""
                                } catch {
                                    statusError = error.localizedDescription
                                }
                                isApplying = false
                            }
                        } label: {
                            Label(isApplying ? "正在恢复..." : "确认覆盖并恢复", systemImage: "arrow.down.doc.fill")
                        }
                        .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                        .disabled(isApplying)
                    }
                }
                .padding(12)
                .background(RoundedRectangle(cornerRadius: 12).fill(theme.surfaceHighest))
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(theme.success.opacity(0.6), lineWidth: 1))
            }

            if let err = statusError {
                Text(err)
                    .font(theme.captionFont(12))
                    .foregroundStyle(theme.error)
            }
        }
        .neonCard()
        .sheet(isPresented: $showingShareSheet) {
            ShareSheet(items: [exportedPayload])
        }
    }
}
