import SwiftUI
import NeonAuraCore

enum MusicTimerTab: String, CaseIterable, Identifiable {
    case sleepTimer = "睡眠定时"
    case schedule = "每日定时"
    case speed = "倍速"
    var id: String { rawValue }
}

enum StageOverlaySheet: Equatable {
    case queue
    case timerAndSpeed(MusicTimerTab)
    case addToPlaylist(JellyfinTrack)
    case selectArtist([String])
    case replaceSource(JellyfinTrack)
}

struct MusicOverlayPalette {
    let topBg: Color
    let bottomBg: Color
    let glow: Color
    let accent: Color
    let textPrimary: Color
    let textSecondary: Color
    let divider: Color
    let border: Color
    let borderSelected: Color
    let pillBg: Color
    let cardBg: Color
    let cardBgSelected: Color

    static func fromImmersiveGlass(_ palette: AlbumBloomPalette?, accent: Color) -> MusicOverlayPalette {
        MusicOverlayPalette(
            topBg: (palette?.baseTop ?? Color(hex: "#212430")).opacity(0.90),
            bottomBg: (palette?.baseBottom ?? Color(hex: "#13151E")).opacity(0.94),
            glow: palette?.primaryGlow ?? Color(hex: "#8C97B5"),
            accent: accent,
            textPrimary: Color(hex: "#F6F7FB"),
            textSecondary: Color(hex: "#CBD2E0").opacity(0.78),
            divider: Color.white.opacity(0.12),
            border: Color.white.opacity(0.16),
            borderSelected: accent.opacity(0.65),
            pillBg: Color.white.opacity(0.10),
            cardBg: Color.white.opacity(0.07),
            cardBgSelected: accent.opacity(0.18)
        )
    }
}

struct StageFrostedSheetHost<Header: View, Body: View>: View {
    @Environment(\.neonTheme) private var theme
    let isPresented: Bool
    let isWide: Bool
    let ambientPalette: AlbumBloomPalette?
    var fixedHeightFraction: CGFloat? = nil
    let onDismiss: () -> Void
    @ViewBuilder let header: (MusicOverlayPalette) -> Header
    @ViewBuilder let bodyContent: (MusicOverlayPalette) -> Body

    @State private var dragOffset: CGFloat = 0

    var body: some View {
        let glass = MusicOverlayPalette.fromImmersiveGlass(ambientPalette, accent: theme.accentBright)
        GeometryReader { proxy in
            if isPresented {
                ZStack(alignment: isWide ? .trailing : .bottom) {
                    Color.black.opacity(0.45)
                        .ignoresSafeArea()
                        .onTapGesture { onDismiss() }
                        .transition(.opacity)

                    let sheetShape = isWide
                        ? PartialRoundedRectangle(topLeading: 26, topTrailing: 0, bottomLeading: 26, bottomTrailing: 0)
                        : PartialRoundedRectangle(topLeading: 26, topTrailing: 26, bottomLeading: 0, bottomTrailing: 0)

                    let portraitMaxHeight = min(max(proxy.size.height * (fixedHeightFraction ?? 0.72), 340), 580)

                    VStack(spacing: 0) {
                        if !isWide {
                            Capsule()
                                .fill(Color.white.opacity(0.30))
                                .frame(width: 40, height: 4)
                                .padding(.top, 10)
                                .padding(.bottom, 8)
                                .frame(maxWidth: .infinity)
                                .contentShape(Rectangle())
                                .gesture(
                                    DragGesture()
                                        .onChanged { value in
                                            if value.translation.height > 0 {
                                                dragOffset = value.translation.height
                                            }
                                        }
                                        .onEnded { value in
                                            if value.translation.height > 120 {
                                                onDismiss()
                                            }
                                            withAnimation(.spring(response: 0.28, dampingFraction: 0.85)) {
                                                dragOffset = 0
                                            }
                                        }
                                )
                        } else {
                            Spacer().frame(height: 16)
                        }

                        header(glass)
                            .padding(.horizontal, 20)
                            .padding(.bottom, 12)

                        Rectangle()
                            .fill(glass.divider)
                            .frame(height: 0.7)

                        bodyContent(glass)
                            .padding(.horizontal, 18)
                            .padding(.vertical, 14)
                    }
                    .frame(
                        width: isWide ? min(410, proxy.size.width * 0.48) : nil,
                        height: isWide ? nil : portraitMaxHeight,
                        alignment: .top
                    )
                    .frame(maxWidth: isWide ? nil : .infinity, maxHeight: isWide ? .infinity : nil)
                    .background(
                        ZStack {
                            LinearGradient(
                                colors: [glass.topBg, glass.bottomBg],
                                startPoint: .top,
                                endPoint: .bottom
                            )
                            RadialGradient(
                                colors: [glass.glow.opacity(0.24), .clear],
                                center: UnitPoint(x: 0.2, y: 0.0),
                                startRadius: 0,
                                endRadius: 340
                            )
                            LinearGradient(
                                colors: [Color.white.opacity(0.09), .clear],
                                startPoint: .top,
                                endPoint: UnitPoint(x: 0.5, y: 0.22)
                            )
                        }
                    )
                    .clipShape(sheetShape)
                    .overlay(
                        sheetShape
                            .stroke(
                                LinearGradient(
                                    colors: [Color.white.opacity(0.26), Color.white.opacity(0.06)],
                                    startPoint: .top,
                                    endPoint: .bottom
                                ),
                                lineWidth: 1
                            )
                    )
                    .offset(y: isWide ? 0 : dragOffset)
                    .transition(
                        isWide
                            ? .move(edge: .trailing).combined(with: .opacity)
                            : .move(edge: .bottom).combined(with: .opacity)
                    )
                }
            }
        }
        .animation(.spring(response: 0.30, dampingFraction: 0.88), value: isPresented)
    }
}

struct StageSheetTitleHeader<Trailing: View>: View {
    let title: String
    var subtitle: String? = nil
    let palette: MusicOverlayPalette
    let onClose: () -> Void
    @ViewBuilder var trailing: () -> Trailing

    init(
        title: String,
        subtitle: String? = nil,
        palette: MusicOverlayPalette,
        onClose: @escaping () -> Void,
        @ViewBuilder trailing: @escaping () -> Trailing
    ) {
        self.title = title
        self.subtitle = subtitle
        self.palette = palette
        self.onClose = onClose
        self.trailing = trailing
    }

    var body: some View {
        HStack(spacing: 10) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.custom("Outfit", size: 17).weight(.bold))
                    .foregroundStyle(palette.textPrimary)
                if let subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.custom("Plus Jakarta Sans", size: 12))
                        .foregroundStyle(palette.textSecondary)
                }
            }
            Spacer()
            trailing()
            Button(action: onClose) {
                Image(systemName: "xmark")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundStyle(palette.textSecondary)
                    .frame(width: 32, height: 32)
                    .background(Circle().fill(palette.pillBg))
            }
            .buttonStyle(.plain)
            .accessibilityLabel("关闭面板")
        }
    }
}

extension StageSheetTitleHeader where Trailing == EmptyView {
    init(
        title: String,
        subtitle: String? = nil,
        palette: MusicOverlayPalette,
        onClose: @escaping () -> Void
    ) {
        self.init(title: title, subtitle: subtitle, palette: palette, onClose: onClose) { EmptyView() }
    }
}

struct StageUtilityDeckButton: View {
    let icon: String
    let label: String
    var isActive: Bool = false
    var activeTint: Color = .white
    var isEnabled: Bool = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(spacing: 5) {
                Image(systemName: icon)
                    .font(.system(size: 18, weight: .semibold))
                Text(label)
                    .font(.custom("Plus Jakarta Sans", size: 10.5).weight(.medium))
                    .lineLimit(1)
            }
            .foregroundStyle(
                !isEnabled
                    ? Color.white.opacity(0.32)
                    : isActive
                        ? activeTint
                        : Color.white.opacity(0.84)
            )
            .frame(maxWidth: .infinity, minHeight: 52)
            .background(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .fill(isActive ? activeTint.opacity(0.16) : Color.white.opacity(0.06))
            )
        }
        .buttonStyle(.plain)
        .disabled(!isEnabled)
    }
}

struct StagePlayModeGlassPill: View {
    let playMode: MusicPlayMode
    let palette: MusicOverlayPalette
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: playMode.systemIcon)
                    .font(.system(size: 12, weight: .semibold))
                Text(playMode.displayLabel)
                    .font(.custom("Plus Jakarta Sans", size: 12).weight(.semibold))
            }
            .foregroundStyle(palette.textPrimary)
            .padding(.horizontal, 11)
            .padding(.vertical, 6)
            .background(Capsule().fill(palette.pillBg))
            .overlay(Capsule().stroke(palette.border, lineWidth: 0.7))
        }
        .buttonStyle(.plain)
    }
}

struct StageFrostedQueueBody: View {
    let queue: [JellyfinTrack]
    let currentIndex: Int
    let palette: MusicOverlayPalette
    let onPlayIndex: (Int) -> Void
    let onRemoveIndex: (Int) -> Void

    var body: some View {
        if queue.isEmpty {
            VStack(spacing: 10) {
                Image(systemName: "music.note.list")
                    .font(.system(size: 32, weight: .light))
                    .foregroundStyle(palette.textSecondary)
                Text("当前播放列表为空")
                    .font(.custom("Plus Jakarta Sans", size: 14))
                    .foregroundStyle(palette.textSecondary)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            ScrollViewReader { reader in
                ScrollView {
                    LazyVStack(spacing: 6) {
                        ForEach(Array(queue.enumerated()), id: \.offset) { idx, item in
                            let isCurrent = idx == currentIndex
                            HStack(spacing: 10) {
                                if isCurrent {
                                    Image(systemName: "waveform")
                                        .font(.system(size: 13, weight: .bold))
                                        .foregroundStyle(palette.accent)
                                        .frame(width: 22)
                                } else {
                                    Text("\(idx + 1)")
                                        .font(.custom("Outfit", size: 12).weight(.semibold))
                                        .foregroundStyle(palette.textSecondary)
                                        .frame(width: 22)
                                }

                                VStack(alignment: .leading, spacing: 2) {
                                    Text(item.title)
                                        .font(.custom("Plus Jakarta Sans", size: 14).weight(isCurrent ? .semibold : .regular))
                                        .foregroundStyle(isCurrent ? palette.accent : palette.textPrimary)
                                        .lineLimit(1)
                                    Text("\(item.artist)\(item.album.isEmpty ? "" : " · \(item.album)")")
                                        .font(.custom("Plus Jakarta Sans", size: 11.5))
                                        .foregroundStyle(palette.textSecondary)
                                        .lineLimit(1)
                                }
                                Spacer(minLength: 4)
                                Button {
                                    onRemoveIndex(idx)
                                } label: {
                                    Image(systemName: "trash")
                                        .font(.system(size: 13))
                                        .foregroundStyle(palette.textSecondary)
                                        .frame(width: 32, height: 32)
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel("从队列移除")
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .fill(isCurrent ? palette.cardBgSelected : palette.cardBg)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .stroke(isCurrent ? palette.borderSelected : Color.clear, lineWidth: 0.8)
                            )
                            .contentShape(Rectangle())
                            .onTapGesture { onPlayIndex(idx) }
                            .id(idx)
                        }
                    }
                    .padding(.bottom, 12)
                }
                .onAppear {
                    let target = max(0, currentIndex - 2)
                    if queue.indices.contains(target) {
                        reader.scrollTo(target, anchor: .top)
                    }
                }
            }
        }
    }
}
