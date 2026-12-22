import SwiftUI
import UIKit
import NeonAuraCore

// MARK: - Platform Services Bridge

@MainActor
final class IOSPlatformServices: ObservableObject {
    let engine: IOSMediaPlayerEngine
    let importer: IOSLocalFileImporter

    init(engine: IOSMediaPlayerEngine, importer: IOSLocalFileImporter) {
        self.engine = engine
        self.importer = importer
    }
}

// MARK: - Hex Color Conversion

extension Color {
    init(hex: String, fallback: Color = .clear) {
        guard let argb = StylePackManager.parseHexOrNull(hex) else {
            self = fallback
            return
        }
        let a = Double((argb >> 24) & 0xFF) / 255.0
        let r = Double((argb >> 16) & 0xFF) / 255.0
        let g = Double((argb >> 8) & 0xFF) / 255.0
        let b = Double(argb & 0xFF) / 255.0
        self = Color(.sRGB, red: r, green: g, blue: b, opacity: a)
    }

    init(uiColorHex hex: String, fallback: UIColor = .clear) {
        self.init(hex: hex, fallback: Color(uiColor: fallback))
    }
}

// MARK: - Resolved SwiftUI Theme Tokens

struct ResolvedNeonTheme: Equatable {
    let isDark: Bool
    let packId: String
    let packName: String
    let uiScale: CGFloat

    let background: Color
    let surface: Color
    let surfaceElevated: Color
    let surfaceHighest: Color
    let border: Color
    let accent: Color
    let accentSoft: Color
    let accentBright: Color
    let onAccent: Color
    let secondary: Color
    let secondarySoft: Color
    let tertiary: Color
    let tertiarySoft: Color
    let success: Color
    let error: Color
    let textPrimary: Color
    let textSecondary: Color
    let textMuted: Color
    let chatUserBubble: Color
    let chatUserText: Color
    let chatComposerBg: Color

    let cardCorner: CGFloat
    let buttonCorner: CGFloat
    let inputCorner: CGFloat
    let dialogCorner: CGFloat
    let borderWidth: CGFloat

    let backgroundMode: BackgroundStyleMode
    let backgroundGradientStart: Color
    let backgroundGradientMid: Color
    let backgroundGradientEnd: Color
    let gradientDirection: GradientDirection
    let gradientIntensity: Double
    let surfaceOpacity: Double

    init(tokens: KtvThemeTokens, uiScale: Double = 1.0) {
        self.isDark = tokens.isDark
        self.packId = tokens.packId
        self.packName = tokens.packName
        self.uiScale = CGFloat(min(1.15, max(0.75, uiScale)))

        let effectiveOpacity = min(1.0, max(0.76, tokens.surfaceOpacity))
        let rawSurface = Color(hex: tokens.surface)
        let rawElevated = Color(hex: tokens.surfaceElevated)

        self.background = Color(hex: tokens.background)
        self.surface = effectiveOpacity < 0.995 ? rawSurface.opacity(effectiveOpacity) : rawSurface
        self.surfaceElevated = effectiveOpacity < 0.995 ? rawElevated.opacity(min(1.0, effectiveOpacity + 0.04)) : rawElevated
        self.surfaceHighest = Color(hex: tokens.surfaceHighest)
        self.border = Color(hex: tokens.border)
        self.accent = Color(hex: tokens.accent)
        self.accentSoft = Color(hex: tokens.accentSoft)
        self.accentBright = Color(hex: tokens.accentBright)
        self.onAccent = Color(hex: tokens.onAccent)
        self.secondary = Color(hex: tokens.secondary)
        self.secondarySoft = Color(hex: tokens.secondarySoft)
        self.tertiary = Color(hex: tokens.tertiary)
        self.tertiarySoft = Color(hex: tokens.tertiarySoft)
        self.success = Color(hex: tokens.success)
        self.error = Color(hex: tokens.error)
        self.textPrimary = Color(hex: tokens.textPrimary)
        self.textSecondary = Color(hex: tokens.textSecondary)
        self.textMuted = Color(hex: tokens.textMuted)
        self.chatUserBubble = Color(hex: tokens.chatUserBubble)
        self.chatUserText = Color(hex: tokens.chatUserText)
        self.chatComposerBg = Color(hex: tokens.chatComposerBg)

        self.cardCorner = CGFloat(tokens.cardCorner)
        self.buttonCorner = CGFloat(tokens.buttonCorner)
        self.inputCorner = CGFloat(tokens.inputCorner)
        self.dialogCorner = CGFloat(tokens.dialogCorner)
        self.borderWidth = CGFloat(max(0.0, tokens.borderWidth))

        self.backgroundMode = tokens.backgroundMode
        self.backgroundGradientStart = Color(hex: tokens.backgroundGradientStart)
        self.backgroundGradientMid = Color(hex: tokens.backgroundGradientMid)
        self.backgroundGradientEnd = Color(hex: tokens.backgroundGradientEnd)
        self.gradientDirection = tokens.gradientDirection
        self.gradientIntensity = tokens.gradientIntensity
        self.surfaceOpacity = effectiveOpacity
    }

    static let fallbackDark = ResolvedNeonTheme(
        tokens: StylePackManager.resolveTokens(
            activePackId: StylePackManager.defaultPackId,
            customPacks: [],
            isDark: true
        ),
        uiScale: 0.96
    )

    // MARK: Typography Helpers (Outfit + Plus Jakarta Sans with graceful fallback)

    func displayFont(_ base: CGFloat = 26, weight: Font.Weight = .bold) -> Font {
        let size = base * uiScale
        return Font.custom("Outfit", size: size).weight(weight)
    }

    func headlineFont(_ base: CGFloat = 20, weight: Font.Weight = .bold) -> Font {
        let size = base * uiScale
        return Font.custom("Outfit", size: size).weight(weight)
    }

    func titleFont(_ base: CGFloat = 16, weight: Font.Weight = .semibold) -> Font {
        let size = base * uiScale
        return Font.custom("Outfit", size: size).weight(weight)
    }

    func bodyFont(_ base: CGFloat = 14, weight: Font.Weight = .regular) -> Font {
        let size = base * uiScale
        return Font.custom("Plus Jakarta Sans", size: size).weight(weight)
    }

    func captionFont(_ base: CGFloat = 12, weight: Font.Weight = .medium) -> Font {
        let size = base * uiScale
        return Font.custom("Plus Jakarta Sans", size: size).weight(weight)
    }

    func labelFont(_ base: CGFloat = 11.5, weight: Font.Weight = .semibold) -> Font {
        let size = base * uiScale
        return Font.custom("Outfit", size: size).weight(weight)
    }
}

// MARK: - Environment Key

private struct NeonThemeEnvironmentKey: EnvironmentKey {
    static let defaultValue: ResolvedNeonTheme = .fallbackDark
}

extension EnvironmentValues {
    var neonTheme: ResolvedNeonTheme {
        get { self[NeonThemeEnvironmentKey.self] }
        set { self[NeonThemeEnvironmentKey.self] = newValue }
    }
}

// MARK: - Card & Surface View Modifiers

struct NeonCardModifier: ViewModifier {
    @Environment(\.neonTheme) private var theme
    var elevated: Bool = false
    var padding: CGFloat = 14
    var cornerOverride: CGFloat? = nil

    func body(content: Content) -> some View {
        let radius = cornerOverride ?? theme.cardCorner
        content
            .padding(padding)
            .background(
                RoundedRectangle(cornerRadius: radius, style: .continuous)
                    .fill(elevated ? theme.surfaceElevated : theme.surface)
            )
            .overlay(
                RoundedRectangle(cornerRadius: radius, style: .continuous)
                    .stroke(theme.border, lineWidth: theme.borderWidth)
            )
    }
}

extension View {
    func neonCard(elevated: Bool = false, padding: CGFloat = 14, cornerRadius: CGFloat? = nil) -> some View {
        modifier(NeonCardModifier(elevated: elevated, padding: padding, cornerOverride: cornerRadius))
    }

    func neonAppBackground(ignoresSafeArea: Bool = true) -> some View {
        background(NeonAppBackgroundHost(ignoresSafeArea: ignoresSafeArea))
    }
}

struct NeonAppBackgroundHost: View {
    @Environment(\.neonTheme) private var theme
    var ignoresSafeArea: Bool = true

    var body: some View {
        if ignoresSafeArea {
            NeonAppBackgroundView(theme: theme).ignoresSafeArea()
        } else {
            NeonAppBackgroundView(theme: theme)
        }
    }
}

struct NeonAppBackgroundView: View {
    let theme: ResolvedNeonTheme

    var body: some View {
        GeometryReader { proxy in
            let maxDim = max(1, max(proxy.size.width, proxy.size.height))
            ZStack {
                theme.background

                switch theme.backgroundMode {
                case .SOLID:
                    EmptyView()
                case .LINEAR_GRADIENT:
                    let endpoints = linearEndpoints(for: theme.gradientDirection)
                    LinearGradient(
                        colors: [theme.backgroundGradientStart, theme.backgroundGradientMid, theme.backgroundGradientEnd],
                        startPoint: endpoints.start,
                        endPoint: endpoints.end
                    )
                case .RADIAL_GLOW:
                    RadialGradient(
                        colors: [theme.backgroundGradientStart, theme.backgroundGradientMid, theme.background.opacity(0)],
                        center: UnitPoint(x: 0.5, y: 0.08),
                        startRadius: 0,
                        endRadius: maxDim * 0.92
                    )
                case .AURORA:
                    RadialGradient(
                        colors: [theme.backgroundGradientStart, theme.background.opacity(0)],
                        center: UnitPoint(x: 0.14, y: 0.10),
                        startRadius: 0,
                        endRadius: maxDim * 0.85
                    )
                    RadialGradient(
                        colors: [theme.backgroundGradientEnd, theme.background.opacity(0)],
                        center: UnitPoint(x: 0.88, y: 0.86),
                        startRadius: 0,
                        endRadius: maxDim * 0.78
                    )
                }
            }
        }
    }

    private func linearEndpoints(for dir: GradientDirection) -> (start: UnitPoint, end: UnitPoint) {
        switch dir {
        case .TOP_TO_BOTTOM: return (.top, .bottom)
        case .DIAGONAL_TL_BR: return (.topLeading, .bottomTrailing)
        case .DIAGONAL_TR_BL: return (.topTrailing, .bottomLeading)
        case .LEFT_TO_RIGHT: return (.leading, .trailing)
        }
    }
}

// MARK: - Button Styles

struct NeonPrimaryButtonStyle: ButtonStyle {
    @Environment(\.neonTheme) private var theme
    var compact: Bool = false

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(theme.labelFont(compact ? 12.5 : 14, weight: .semibold))
            .foregroundStyle(theme.onAccent)
            .padding(.horizontal, compact ? 12 : 16)
            .padding(.vertical, compact ? 7 : 10)
            .background(
                RoundedRectangle(cornerRadius: theme.buttonCorner, style: .continuous)
                    .fill(theme.accent.opacity(configuration.isPressed ? 0.82 : 1.0))
            )
            .scaleEffect(configuration.isPressed ? 0.98 : 1.0)
            .animation(.easeOut(duration: 0.14), value: configuration.isPressed)
    }
}

struct NeonSecondaryButtonStyle: ButtonStyle {
    @Environment(\.neonTheme) private var theme
    var compact: Bool = false
    var tint: Color? = nil

    func makeBody(configuration: Configuration) -> some View {
        let accentColor = tint ?? theme.textPrimary
        configuration.label
            .font(theme.labelFont(compact ? 12 : 13.5, weight: .semibold))
            .foregroundStyle(accentColor)
            .padding(.horizontal, compact ? 10 : 14)
            .padding(.vertical, compact ? 6 : 9)
            .background(
                RoundedRectangle(cornerRadius: theme.buttonCorner, style: .continuous)
                    .fill(theme.surfaceElevated.opacity(configuration.isPressed ? 0.72 : 1.0))
            )
            .overlay(
                RoundedRectangle(cornerRadius: theme.buttonCorner, style: .continuous)
                    .stroke(theme.border, lineWidth: theme.borderWidth)
            )
            .scaleEffect(configuration.isPressed ? 0.98 : 1.0)
            .animation(.easeOut(duration: 0.14), value: configuration.isPressed)
    }
}

struct NeonPillChip: View {
    @Environment(\.neonTheme) private var theme
    let title: String
    var icon: String? = nil
    var badge: String? = nil
    var isSelected: Bool
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 5) {
                if let icon {
                    Image(systemName: icon)
                        .font(.system(size: 12, weight: .semibold))
                }
                Text(title)
                    .font(theme.labelFont(12.5, weight: isSelected ? .semibold : .medium))
                    .lineLimit(1)
                if let badge, !badge.isEmpty {
                    Text(badge)
                        .font(theme.captionFont(10, weight: .bold))
                        .padding(.horizontal, 5)
                        .padding(.vertical, 1.5)
                        .background(
                            Capsule().fill(isSelected ? theme.onAccent.opacity(0.22) : theme.surfaceHighest)
                        )
                }
            }
            .foregroundStyle(isSelected ? theme.onAccent : theme.textSecondary)
            .padding(.horizontal, 12)
            .padding(.vertical, 7)
            .background(
                Capsule()
                    .fill(isSelected ? theme.accent : theme.surfaceElevated)
            )
            .overlay(
                Capsule()
                    .stroke(isSelected ? Color.clear : theme.border, lineWidth: theme.borderWidth)
            )
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Shared Structural Components

struct NeonSectionHeader<Trailing: View>: View {
    @Environment(\.neonTheme) private var theme
    let title: String
    var subtitle: String? = nil
    var icon: String? = nil
    @ViewBuilder var trailing: () -> Trailing

    init(
        title: String,
        subtitle: String? = nil,
        icon: String? = nil,
        @ViewBuilder trailing: @escaping () -> Trailing
    ) {
        self.title = title
        self.subtitle = subtitle
        self.icon = icon
        self.trailing = trailing
    }

    var body: some View {
        HStack(alignment: .center, spacing: 10) {
            if let icon {
                Image(systemName: icon)
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(theme.accent)
                    .frame(width: 28, height: 28)
                    .background(
                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                            .fill(theme.accentSoft)
                    )
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(theme.titleFont(16, weight: .bold))
                    .foregroundStyle(theme.textPrimary)
                if let subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(theme.captionFont(12))
                        .foregroundStyle(theme.textSecondary)
                }
            }
            Spacer(minLength: 8)
            trailing()
        }
    }
}

extension NeonSectionHeader where Trailing == EmptyView {
    init(title: String, subtitle: String? = nil, icon: String? = nil) {
        self.init(title: title, subtitle: subtitle, icon: icon) { EmptyView() }
    }
}

struct BundledResourceImage: View {
    let name: String
    var ext: String = "jpg"
    var fallbackSystemName: String = "sparkles"
    var contentMode: ContentMode = .fill

    private var uiImage: UIImage? {
        if let img = UIImage(named: name) { return img }
        if let img = UIImage(named: "\(name).\(ext)") { return img }
        if let url = Bundle.main.url(forResource: name, withExtension: ext) {
            return UIImage(contentsOfFile: url.path)
        }
        return nil
    }

    var body: some View {
        if let img = uiImage {
            Image(uiImage: img)
                .resizable()
                .aspectRatio(contentMode: contentMode)
        } else {
            ZStack {
                LinearGradient(
                    colors: [Color(hex: "#261B47"), Color(hex: "#121521")],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
                Image(systemName: fallbackSystemName)
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundStyle(.white.opacity(0.85))
            }
        }
    }
}

struct NeonStatusBadge: View {
    @Environment(\.neonTheme) private var theme
    let text: String
    var color: Color? = nil
    var softBackground: Color? = nil
    var icon: String? = nil

    var body: some View {
        let fg = color ?? theme.accent
        let bg = softBackground ?? fg.opacity(0.14)
        HStack(spacing: 4) {
            if let icon {
                Image(systemName: icon)
                    .font(.system(size: 10, weight: .bold))
            }
            Text(text)
                .font(theme.captionFont(11, weight: .semibold))
                .lineLimit(1)
        }
        .foregroundStyle(fg)
        .padding(.horizontal, 8)
        .padding(.vertical, 3.5)
        .background(Capsule().fill(bg))
    }
}

struct NeonSearchField: View {
    @Environment(\.neonTheme) private var theme
    @Binding var text: String
    let placeholder: String
    var onSubmit: () -> Void = {}
    var onClear: (() -> Void)? = nil

    var body: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(theme.textMuted)
            TextField(placeholder, text: $text)
                .font(theme.bodyFont(14))
                .foregroundStyle(theme.textPrimary)
                .submitLabel(.search)
                .onSubmit(onSubmit)
            if !text.isEmpty {
                Button {
                    text = ""
                    onClear?()
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.system(size: 15))
                        .foregroundStyle(theme.textMuted)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 9)
        .background(
            RoundedRectangle(cornerRadius: theme.inputCorner, style: .continuous)
                .fill(theme.surfaceElevated)
        )
        .overlay(
            RoundedRectangle(cornerRadius: theme.inputCorner, style: .continuous)
                .stroke(theme.border, lineWidth: theme.borderWidth)
        )
    }
}

struct NeonEmptyStateView: View {
    @Environment(\.neonTheme) private var theme
    let icon: String
    let title: String
    let message: String
    var actionTitle: String? = nil
    var action: (() -> Void)? = nil

    var body: some View {
        VStack(spacing: 12) {
            Image(systemName: icon)
                .font(.system(size: 36, weight: .light))
                .foregroundStyle(theme.textMuted)
                .frame(width: 64, height: 64)
                .background(Circle().fill(theme.surfaceElevated))
            Text(title)
                .font(theme.titleFont(16, weight: .semibold))
                .foregroundStyle(theme.textPrimary)
            Text(message)
                .font(theme.bodyFont(13))
                .foregroundStyle(theme.textSecondary)
                .multilineTextAlignment(.center)
                .frame(maxWidth: 320)
            if let actionTitle, let action {
                Button(actionTitle, action: action)
                    .buttonStyle(NeonPrimaryButtonStyle(compact: true))
                    .padding(.top, 4)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 36)
        .padding(.horizontal, 20)
    }
}

// MARK: - iOS 16 Safe Partial Rounded Rectangle

struct PartialRoundedRectangle: Shape {
    var topLeading: CGFloat = 0
    var topTrailing: CGFloat = 0
    var bottomLeading: CGFloat = 0
    var bottomTrailing: CGFloat = 0

    func path(in rect: CGRect) -> Path {
        let path = UIBezierPath()
        let tl = min(topLeading, min(rect.width, rect.height) / 2)
        let tr = min(topTrailing, min(rect.width, rect.height) / 2)
        let bl = min(bottomLeading, min(rect.width, rect.height) / 2)
        let br = min(bottomTrailing, min(rect.width, rect.height) / 2)

        path.move(to: CGPoint(x: rect.minX + tl, y: rect.minY))
        path.addLine(to: CGPoint(x: rect.maxX - tr, y: rect.minY))
        if tr > 0 {
            path.addArc(withCenter: CGPoint(x: rect.maxX - tr, y: rect.minY + tr), radius: tr, startAngle: -.pi / 2, endAngle: 0, clockwise: true)
        }
        path.addLine(to: CGPoint(x: rect.maxX, y: rect.maxY - br))
        if br > 0 {
            path.addArc(withCenter: CGPoint(x: rect.maxX - br, y: rect.maxY - br), radius: br, startAngle: 0, endAngle: .pi / 2, clockwise: true)
        }
        path.addLine(to: CGPoint(x: rect.minX + bl, y: rect.maxY))
        if bl > 0 {
            path.addArc(withCenter: CGPoint(x: rect.minX + bl, y: rect.maxY - bl), radius: bl, startAngle: .pi / 2, endAngle: .pi, clockwise: true)
        }
        path.addLine(to: CGPoint(x: rect.minX, y: rect.minY + tl))
        if tl > 0 {
            path.addArc(withCenter: CGPoint(x: rect.minX + tl, y: rect.minY + tl), radius: tl, startAngle: .pi, endAngle: 3 * .pi / 2, clockwise: true)
        }
        path.close()
        return Path(path.cgPath)
    }
}

// MARK: - Activity Share Sheet

struct ShareSheet: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}

// MARK: - Domain Enum Display Metadata

extension AppMode {
    var displayTitle: String {
        switch self {
        case .VIDEO: return "视频"
        case .MUSIC: return "音乐"
        }
    }

    var systemIcon: String {
        switch self {
        case .VIDEO: return "film"
        case .MUSIC: return "music.note"
        }
    }
}

extension VideoSubMode {
    var displayTitle: String {
        switch self {
        case .CINEMA: return "观影"
        case .KTV: return "K歌"
        }
    }

    var systemIcon: String {
        switch self {
        case .CINEMA: return "play.tv"
        case .KTV: return "mic.fill"
        }
    }
}

extension VideoSourceTab {
    var displayTitle: String {
        switch self {
        case .JELLYFIN: return "Jellyfin 影视"
        case .OPENLIST: return "OpenList 网盘"
        case .LOCAL: return "本地视频"
        }
    }

    var systemIcon: String {
        switch self {
        case .JELLYFIN: return "tv"
        case .OPENLIST: return "externaldrive.connected.to.line.below"
        case .LOCAL: return "folder.fill"
        }
    }
}

extension AppTab {
    func displayTitle(appMode: AppMode, videoSubMode: VideoSubMode, isAudiobookLib: Bool = false) -> String {
        switch self {
        case .DISCOVER:
            if appMode == .MUSIC { return isAudiobookLib ? "首页" : "发现" }
            return videoSubMode == .KTV ? "点歌台" : "影视库"
        case .PODCASTS:
            return "播客"
        case .MUSIC_LIBRARY:
            return isAudiobookLib ? "有声书" : "音乐库"
        case .QUEUE:
            if appMode == .MUSIC { return "播放队列" }
            return videoSubMode == .KTV ? "已点" : "片单"
        case .SINGERS: return "歌手榜"
        case .CACHE: return "离线"
        case .AI_AGENT: return "AI 管家"
        case .SETTINGS: return "设置"
        }
    }

    func systemIcon(appMode: AppMode, videoSubMode: VideoSubMode, isAudiobookLib: Bool = false) -> String {
        switch self {
        case .DISCOVER:
            if appMode == .MUSIC { return isAudiobookLib ? "house.fill" : "sparkles" }
            return videoSubMode == .KTV ? "music.mic" : "film.stack"
        case .PODCASTS:
            return "dot.radiowaves.left.and.right"
        case .MUSIC_LIBRARY:
            return isAudiobookLib ? "books.vertical.fill" : "square.stack.fill"
        case .QUEUE: return "list.bullet.rectangle"
        case .SINGERS: return "person.2.wave.2.fill"
        case .CACHE: return "arrow.down.circle.fill"
        case .AI_AGENT: return "waveform.circle.fill"
        case .SETTINGS: return "gearshape.fill"
        }
    }
}

extension VocalChannelMode {
    var displayLabel: String {
        switch self {
        case .STEREO: return "立体声"
        case .LEFT_ONLY: return "左声道(伴奏)"
        case .RIGHT_ONLY: return "右声道(原唱)"
        }
    }

    var shortLabel: String {
        switch self {
        case .STEREO: return "立体声"
        case .LEFT_ONLY: return "伴奏"
        case .RIGHT_ONLY: return "原唱"
        }
    }

    var nextMode: VocalChannelMode {
        switch self {
        case .STEREO: return .LEFT_ONLY
        case .LEFT_ONLY: return .RIGHT_ONLY
        case .RIGHT_ONLY: return .STEREO
        }
    }
}

extension VideoResizeMode {
    var displayLabel: String {
        switch self {
        case .FIT: return "适应"
        case .ZOOM: return "铺满"
        case .FILL: return "拉伸"
        }
    }

    var nextMode: VideoResizeMode {
        switch self {
        case .FIT: return .ZOOM
        case .ZOOM: return .FILL
        case .FILL: return .FIT
        }
    }
}

extension MusicPlayMode {
    var displayLabel: String {
        switch self {
        case .LOOP_ALL: return "列表循环"
        case .SHUFFLE: return "随机播放"
        case .LOOP_ONE: return "单曲循环"
        }
    }

    var systemIcon: String {
        switch self {
        case .LOOP_ALL: return "repeat"
        case .SHUFFLE: return "shuffle"
        case .LOOP_ONE: return "repeat.1"
        }
    }

    var nextMode: MusicPlayMode {
        switch self {
        case .LOOP_ALL: return .SHUFFLE
        case .SHUFFLE: return .LOOP_ONE
        case .LOOP_ONE: return .LOOP_ALL
        }
    }
}

extension ThemeAppearanceMode {
    var displayLabel: String {
        switch self {
        case .SYSTEM: return "跟随系统"
        case .LIGHT: return "日间"
        case .DARK: return "夜间"
        }
    }

    var systemIcon: String {
        switch self {
        case .SYSTEM: return "circle.lefthalf.filled"
        case .LIGHT: return "sun.max.fill"
        case .DARK: return "moon.stars.fill"
        }
    }

    var nextMode: ThemeAppearanceMode {
        switch self {
        case .DARK: return .LIGHT
        case .LIGHT: return .SYSTEM
        case .SYSTEM: return .DARK
        }
    }
}

extension MusicLibrarySection {
    var displayLabel: String {
        switch self {
        case .ALBUMS: return "专辑"
        case .ARTISTS: return "歌手"
        case .PLAYLISTS: return "歌单"
        case .FAVORITES: return "喜欢"
        }
    }
}

extension ServiceTestState {
    func statusColor(in theme: ResolvedNeonTheme) -> Color {
        switch self {
        case .SUCCESS: return theme.success
        case .TESTING: return theme.secondary
        case .ERROR: return theme.error
        case .IDLE: return theme.textSecondary
        }
    }
}

extension ProtocolMode {
    var displayLabel: String {
        switch self {
        case .OPENLIST_AUTO: return "OpenList API + WebDAV 自动回退"
        case .WEBDAV_ONLY: return "仅标准 WebDAV"
        }
    }
}

extension AiProtocol {
    var displayLabel: String {
        switch self {
        case .OPENAI_COMPATIBLE: return "OpenAI 兼容协议"
        case .GEMINI_NATIVE: return "Gemini 原生协议"
        }
    }
}
