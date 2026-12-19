import SwiftUI
import NeonAuraCore

struct StyleVisualCustomizerSection: View {
    @EnvironmentObject private var store: NeonAuraStore
    @Environment(\.neonTheme) private var theme

    @State private var isExpanded = false

    private struct ColorSwatch: Identifiable {
        let id: String
        let name: String
        let hex: String?
    }

    private let gradientSwatches: [ColorSwatch] = [
        ColorSwatch(id: "auto", name: "跟随主色", hex: nil),
        ColorSwatch(id: "#2563EB", name: "深蓝", hex: "#2563EB"),
        ColorSwatch(id: "#06B6D4", name: "青霓", hex: "#06B6D4"),
        ColorSwatch(id: "#7C3AED", name: "星紫", hex: "#7C3AED"),
        ColorSwatch(id: "#E11D48", name: "绯红", hex: "#E11D48"),
        ColorSwatch(id: "#D97706", name: "琥珀", hex: "#D97706"),
        ColorSwatch(id: "#10B981", name: "翠绿", hex: "#10B981"),
        ColorSwatch(id: "#4F46E5", name: "靛蓝", hex: "#4F46E5"),
        ColorSwatch(id: "#B45309", name: "赤铜", hex: "#B45309")
    ]

    private let secondarySwatches: [ColorSwatch] = [
        ColorSwatch(id: "auto_sec", name: "跟随辅色", hex: nil),
        ColorSwatch(id: "#06B6D4", name: "青霓", hex: "#06B6D4"),
        ColorSwatch(id: "#7C3AED", name: "星紫", hex: "#7C3AED"),
        ColorSwatch(id: "#E11D48", name: "绯红", hex: "#E11D48"),
        ColorSwatch(id: "#10B981", name: "翠绿", hex: "#10B981"),
        ColorSwatch(id: "#D97706", name: "琥珀", hex: "#D97706"),
        ColorSwatch(id: "#2563EB", name: "深蓝", hex: "#2563EB")
    ]

    private let accentSwatches: [ColorSwatch] = [
        ColorSwatch(id: "pack", name: "跟随样式包", hex: nil),
        ColorSwatch(id: "#E1344D", name: "绯红", hex: "#E1344D"),
        ColorSwatch(id: "#2563EB", name: "群青", hex: "#2563EB"),
        ColorSwatch(id: "#D97706", name: "暖金", hex: "#D97706"),
        ColorSwatch(id: "#059669", name: "翡翠", hex: "#059669"),
        ColorSwatch(id: "#7C3AED", name: "紫霓", hex: "#7C3AED"),
        ColorSwatch(id: "#DB2777", name: "洋红", hex: "#DB2777"),
        ColorSwatch(id: "#0891B2", name: "青岚", hex: "#0891B2"),
        ColorSwatch(id: "#EA580C", name: "日落", hex: "#EA580C")
    ]

    private var tuning: StyleVisualTuning { store.visualTuning }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Button {
                withAnimation(.easeInOut(duration: 0.2)) { isExpanded.toggle() }
            } label: {
                HStack(spacing: 10) {
                    Image(systemName: "slider.horizontal.below.square.and.square.filled")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(theme.accent)
                        .frame(width: 28, height: 28)
                        .background(RoundedRectangle(cornerRadius: 8, style: .continuous).fill(theme.accentSoft))
                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 6) {
                            Text("个性化视觉微调")
                                .font(theme.bodyFont(14, weight: .bold))
                                .foregroundStyle(theme.textPrimary)
                            if tuning.hasAnyCustomization {
                                NeonStatusBadge(text: "已自定义", color: theme.accent)
                            }
                        }
                        Text("渐变/光晕/极光背景 · 强调色 · 圆角 · 描边 · 通透度")
                            .font(theme.captionFont(11))
                            .foregroundStyle(theme.textSecondary)
                    }
                    Spacer()
                    Image(systemName: isExpanded ? "chevron.up" : "chevron.down")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(theme.textMuted)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            if isExpanded {
                livePreviewCard

                // 1. Background Mode
                VStack(alignment: .leading, spacing: 8) {
                    Text("页面背景质感")
                        .font(theme.captionFont(12, weight: .semibold))
                        .foregroundStyle(theme.textSecondary)

                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 120), spacing: 8)], spacing: 8) {
                        ForEach(BackgroundStyleMode.allCases) { mode in
                            let selected = tuning.backgroundMode == mode
                            Button {
                                update { $0.backgroundMode = mode }
                            } label: {
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(mode.label)
                                        .font(theme.labelFont(12.5, weight: .bold))
                                        .foregroundStyle(selected ? theme.onAccent : theme.textPrimary)
                                    Text(mode.shortDesc)
                                        .font(theme.captionFont(10.5))
                                        .foregroundStyle(selected ? theme.onAccent.opacity(0.85) : theme.textSecondary)
                                        .lineLimit(1)
                                }
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 8)
                                .background(
                                    RoundedRectangle(cornerRadius: theme.buttonCorner, style: .continuous)
                                        .fill(selected ? theme.accent : theme.surfaceElevated)
                                )
                                .overlay(
                                    RoundedRectangle(cornerRadius: theme.buttonCorner, style: .continuous)
                                        .stroke(selected ? Color.clear : theme.border, lineWidth: max(0.6, theme.borderWidth))
                                )
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }

                // 2. Linear Gradient Direction
                if tuning.backgroundMode == .LINEAR_GRADIENT {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("渐变方向")
                            .font(theme.captionFont(12, weight: .semibold))
                            .foregroundStyle(theme.textSecondary)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(GradientDirection.allCases) { dir in
                                    NeonPillChip(title: dir.label, isSelected: tuning.gradientDirection == dir) {
                                        update { $0.gradientDirection = dir }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Gradient Colors + Intensity
                if tuning.backgroundMode != .SOLID {
                    swatchRow(
                        title: tuning.backgroundMode == .AURORA ? "主极光色相" : "氛围渐变主色",
                        swatches: gradientSwatches,
                        selectedHex: tuning.gradientTintHex
                    ) { hex in
                        update { $0.gradientTintHex = hex }
                    }

                    if tuning.backgroundMode == .AURORA {
                        swatchRow(
                            title: "副极光色相（右下角）",
                            swatches: secondarySwatches,
                            selectedHex: tuning.gradientSecondaryHex
                        ) { hex in
                            update { $0.gradientSecondaryHex = hex }
                        }
                    }

                    sliderRow(
                        title: "氛围渐变强度",
                        valueLabel: "\(Int(tuning.gradientIntensity * 100))%",
                        value: Binding(
                            get: { tuning.gradientIntensity },
                            set: { val in update { $0.gradientIntensity = val } }
                        ),
                        range: StyleVisualTuning.minGradientIntensity...StyleVisualTuning.maxGradientIntensity,
                        step: 0.02
                    )
                }

                // 4. Accent Override
                swatchRow(
                    title: "强调主色（自动保底文字对比度）",
                    swatches: accentSwatches,
                    selectedHex: tuning.accentOverrideHex
                ) { hex in
                    update { $0.accentOverrideHex = hex }
                }

                // 5. Surface Opacity + Geometry
                sliderRow(
                    title: "卡片通透度",
                    valueLabel: "\(Int(tuning.surfaceOpacity * 100))%",
                    value: Binding(
                        get: { tuning.surfaceOpacity },
                        set: { val in update { $0.surfaceOpacity = val } }
                    ),
                    range: StyleVisualTuning.minSurfaceOpacity...StyleVisualTuning.maxSurfaceOpacity,
                    step: 0.02
                )

                sliderRow(
                    title: "卡片圆角",
                    valueLabel: "\(Int(round(tuning.cardCornerDp ?? Double(theme.cardCorner)))) pt",
                    value: Binding(
                        get: { tuning.cardCornerDp ?? Double(theme.cardCorner) },
                        set: { val in update { $0.cardCornerDp = round(val) } }
                    ),
                    range: StyleVisualTuning.minCardCornerDp...StyleVisualTuning.maxCardCornerDp,
                    step: 1
                )

                sliderRow(
                    title: "按钮圆角",
                    valueLabel: "\(Int(round(tuning.buttonCornerDp ?? Double(theme.buttonCorner)))) pt",
                    value: Binding(
                        get: { tuning.buttonCornerDp ?? Double(theme.buttonCorner) },
                        set: { val in update { $0.buttonCornerDp = round(val) } }
                    ),
                    range: StyleVisualTuning.minButtonCornerDp...StyleVisualTuning.maxButtonCornerDp,
                    step: 1
                )

                sliderRow(
                    title: "边框描边粗细",
                    valueLabel: String(format: "%.1f pt", tuning.borderWidthDp ?? Double(theme.borderWidth)),
                    value: Binding(
                        get: { tuning.borderWidthDp ?? Double(theme.borderWidth) },
                        set: { val in update { $0.borderWidthDp = round(val * 2.0) / 2.0 } }
                    ),
                    range: StyleVisualTuning.minBorderWidthDp...StyleVisualTuning.maxBorderWidthDp,
                    step: 0.5
                )

                if tuning.hasAnyCustomization {
                    HStack {
                        Spacer()
                        Button {
                            store.resetVisualTuning()
                            store.toastMessage = "已恢复样式包默认视觉参数"
                        } label: {
                            Label("恢复样式包默认", systemImage: "arrow.counterclockwise")
                        }
                        .buttonStyle(NeonSecondaryButtonStyle(compact: true, tint: theme.accent))
                    }
                }
            }
        }
        .padding(12)
        .background(
            RoundedRectangle(cornerRadius: max(8, theme.cardCorner - 2), style: .continuous)
                .fill(theme.surfaceElevated.opacity(0.65))
        )
        .overlay(
            RoundedRectangle(cornerRadius: max(8, theme.cardCorner - 2), style: .continuous)
                .stroke(theme.border, lineWidth: max(0.5, theme.borderWidth))
        )
        .onAppear {
            isExpanded = tuning.hasAnyCustomization
        }
    }

    private var livePreviewCard: some View {
        ZStack {
            NeonAppBackgroundView(theme: theme)
                .clipShape(RoundedRectangle(cornerRadius: theme.cardCorner, style: .continuous))

            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("实时视觉预览")
                        .font(theme.labelFont(13, weight: .bold))
                        .foregroundStyle(theme.textPrimary)
                    Text("\(tuning.backgroundMode.label) · 圆角 \(Int(theme.cardCorner))pt · 通透 \(Int(theme.surfaceOpacity * 100))%")
                        .font(theme.captionFont(11))
                        .foregroundStyle(theme.textSecondary)
                }
                Spacer()
                Text("主按钮")
                    .font(theme.labelFont(11.5, weight: .bold))
                    .foregroundStyle(theme.onAccent)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 6)
                    .background(
                        RoundedRectangle(cornerRadius: theme.buttonCorner, style: .continuous)
                            .fill(theme.accent)
                    )
            }
            .padding(12)
            .background(
                RoundedRectangle(cornerRadius: theme.cardCorner, style: .continuous)
                    .fill(theme.surface)
            )
            .overlay(
                RoundedRectangle(cornerRadius: theme.cardCorner, style: .continuous)
                    .stroke(theme.border, lineWidth: theme.borderWidth)
            )
            .padding(10)
        }
        .frame(height: 86)
        .overlay(
            RoundedRectangle(cornerRadius: theme.cardCorner, style: .continuous)
                .stroke(theme.border.opacity(0.8), lineWidth: 0.8)
        )
    }

    private func swatchRow(
        title: String,
        swatches: [ColorSwatch],
        selectedHex: String?,
        onSelect: @escaping (String?) -> Void
    ) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(theme.captionFont(12, weight: .semibold))
                .foregroundStyle(theme.textSecondary)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(swatches) { swatch in
                        let isSelected = (swatch.hex?.uppercased() == selectedHex?.uppercased())
                        Button {
                            onSelect(swatch.hex)
                        } label: {
                            HStack(spacing: 6) {
                                if let hex = swatch.hex {
                                    Circle()
                                        .fill(Color(hex: hex))
                                        .frame(width: 14, height: 14)
                                        .overlay(Circle().stroke(Color.white.opacity(0.35), lineWidth: 0.7))
                                } else {
                                    Image(systemName: "sparkles")
                                        .font(.system(size: 11, weight: .semibold))
                                        .foregroundStyle(isSelected ? theme.onAccent : theme.accent)
                                }
                                Text(swatch.name)
                                    .font(theme.captionFont(11.5, weight: isSelected ? .bold : .medium))
                                    .foregroundStyle(isSelected ? theme.onAccent : theme.textPrimary)
                            }
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(
                                Capsule().fill(isSelected ? theme.accent : theme.surface)
                            )
                            .overlay(
                                Capsule().stroke(isSelected ? Color.clear : theme.border, lineWidth: 0.8)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }

    private func sliderRow(
        title: String,
        valueLabel: String,
        value: Binding<Double>,
        range: ClosedRange<Double>,
        step: Double
    ) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            HStack {
                Text(title)
                    .font(theme.captionFont(12, weight: .semibold))
                    .foregroundStyle(theme.textSecondary)
                Spacer()
                Text(valueLabel)
                    .font(.system(size: 12, weight: .bold, design: .monospaced))
                    .foregroundStyle(theme.accent)
            }
            Slider(value: value, in: range, step: step)
                .tint(theme.accent)
        }
    }

    private func update(_ mutate: (inout StyleVisualTuning) -> Void) {
        var next = tuning
        mutate(&next)
        store.updateVisualTuning(next)
    }
}
