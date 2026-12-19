import SwiftUI
import UIKit
import NeonAuraCore

struct AppearanceSettingsCard: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    @State private var showingImportSheet = false
    @State private var importJsonText = ""
    @State private var importError: String? = nil
    @State private var exportedJsonToShare: String? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            NeonSectionHeader(title: "外观主题与样式包", subtitle: theme.packName, icon: "paintpalette.fill")

            // Theme Appearance Mode
            VStack(alignment: .leading, spacing: 6) {
                Text("色彩模式")
                    .font(theme.captionFont(12, weight: .semibold))
                    .foregroundStyle(theme.textSecondary)
                Picker(
                    "色彩模式",
                    selection: Binding(
                        get: { store.settings.themeAppearanceMode },
                        set: { mode in store.editSettings { $0.themeAppearanceMode = mode } }
                    )
                ) {
                    ForEach(ThemeAppearanceMode.allCases) { mode in
                        Text(mode.displayLabel).tag(mode)
                    }
                }
                .pickerStyle(.segmented)
            }

            // UI Scale Slider
            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Text("界面缩放比例")
                        .font(theme.captionFont(12, weight: .semibold))
                        .foregroundStyle(theme.textSecondary)
                    Spacer()
                    Text("\(Int(store.settings.uiScale * 100))%")
                        .font(.system(size: 12.5, weight: .bold, design: .monospaced))
                        .foregroundStyle(theme.accent)
                }
                Slider(
                    value: Binding(
                        get: { store.settings.uiScale },
                        set: { val in store.editSettings { $0.uiScale = val } }
                    ),
                    in: 0.75...1.10,
                    step: 0.02
                )
                .tint(theme.accent)
            }

            // Style Pack Grid
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text("内置与自定义样式包")
                        .font(theme.captionFont(12, weight: .semibold))
                        .foregroundStyle(theme.textSecondary)
                    Spacer()
                    Button {
                        importJsonText = ""
                        importError = nil
                        showingImportSheet = true
                    } label: {
                        Label("导入 JSON", systemImage: "square.and.arrow.down")
                    }
                    .buttonStyle(NeonSecondaryButtonStyle(compact: true))
                }

                LazyVGrid(columns: [GridItem(.adaptive(minimum: 150), spacing: 10)], spacing: 10) {
                    ForEach(store.availableStylePacks) { pack in
                        stylePackCard(pack)
                    }
                }
            }

            // Personalized Visual Tuning (v1.0.5)
            StyleVisualCustomizerSection()
        }
        .neonCard()
        .sheet(isPresented: $showingImportSheet) {
            NavigationStack {
                VStack(alignment: .leading, spacing: 12) {
                    Text("粘贴 StylePack JSON（也可直接让 AI 影音管家帮你生成）")
                        .font(theme.captionFont(12.5))
                        .foregroundStyle(theme.textSecondary)

                    TextEditor(text: $importJsonText)
                        .font(.system(size: 12.5, design: .monospaced))
                        .padding(8)
                        .background(RoundedRectangle(cornerRadius: 12).fill(theme.surfaceElevated))
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(theme.border, lineWidth: 0.8))

                    if let err = importError {
                        Text(err)
                            .font(theme.captionFont(12))
                            .foregroundStyle(theme.error)
                    }
                }
                .padding(16)
                .background(theme.background.ignoresSafeArea())
                .navigationTitle("导入外观样式包")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("取消") { showingImportSheet = false }
                    }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("导入并应用") {
                            do {
                                try store.importStylePack(importJsonText, activate: true)
                                store.toastMessage = "样式包已导入并激活"
                                showingImportSheet = false
                            } catch {
                                importError = error.localizedDescription
                            }
                        }
                        .disabled(importJsonText.trimmed.isEmpty)
                    }
                }
            }
        }
        .sheet(
            isPresented: Binding(
                get: { exportedJsonToShare != nil },
                set: { if !$0 { exportedJsonToShare = nil } }
            )
        ) {
            if let text = exportedJsonToShare {
                ShareSheet(items: [text])
            }
        }
    }

    private func stylePackCard(_ pack: KtvStylePack) -> some View {
        let isActive = store.settings.activeStylePackId == pack.id
        let palette = theme.isDark ? pack.dark : pack.light
        let bgHex = palette["background"] ?? (theme.isDark ? "#0D0F18" : "#F5F7FC")
        let accentHex = palette["accent"] ?? "#FF3E8A"
        let secondaryHex = palette["secondary"] ?? "#2DD4BF"
        let surfaceHex = palette["surface"] ?? (theme.isDark ? "#171A26" : "#FFFFFF")

        return VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 6) {
                Circle().fill(Color(hex: bgHex)).frame(width: 14, height: 14)
                    .overlay(Circle().stroke(Color.white.opacity(0.3), lineWidth: 0.6))
                Circle().fill(Color(hex: surfaceHex)).frame(width: 14, height: 14)
                    .overlay(Circle().stroke(Color.white.opacity(0.3), lineWidth: 0.6))
                Circle().fill(Color(hex: accentHex)).frame(width: 14, height: 14)
                Circle().fill(Color(hex: secondaryHex)).frame(width: 14, height: 14)
                Spacer()
                if isActive {
                    Image(systemName: "checkmark.circle.fill")
                        .font(.system(size: 14))
                        .foregroundStyle(theme.accent)
                }
            }

            Text(pack.name)
                .font(theme.bodyFont(13.5, weight: .semibold))
                .foregroundStyle(theme.textPrimary)
                .lineLimit(1)

            Text(pack.description.isEmpty ? "作者: \(pack.author)" : pack.description)
                .font(theme.captionFont(11))
                .foregroundStyle(theme.textSecondary)
                .lineLimit(1)

            HStack(spacing: 8) {
                Button("导出") {
                    if let json = store.exportStylePack(id: pack.id) {
                        UIPasteboard.general.string = json
                        exportedJsonToShare = json
                        store.toastMessage = "已复制样式包 JSON"
                    }
                }
                .font(theme.captionFont(11, weight: .semibold))
                .foregroundStyle(theme.secondary)
                .buttonStyle(.plain)

                if !pack.isBuiltIn {
                    Spacer()
                    Button("删除") {
                        store.deleteStylePack(id: pack.id)
                        store.toastMessage = "已删除样式包"
                    }
                    .font(theme.captionFont(11, weight: .semibold))
                    .foregroundStyle(theme.error)
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(11)
        .background(
            RoundedRectangle(cornerRadius: theme.cardCorner - 2, style: .continuous)
                .fill(isActive ? theme.accentSoft.opacity(0.45) : theme.surfaceElevated)
        )
        .overlay(
            RoundedRectangle(cornerRadius: theme.cardCorner - 2, style: .continuous)
                .stroke(isActive ? theme.accent : theme.border.opacity(0.7), lineWidth: isActive ? 1.5 : 0.8)
        )
        .contentShape(Rectangle())
        .onTapGesture {
            store.selectStylePack(id: pack.id)
        }
    }
}
