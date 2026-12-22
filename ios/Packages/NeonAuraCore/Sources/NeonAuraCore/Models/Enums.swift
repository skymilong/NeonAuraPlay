import Foundation

public enum AppMode: String, Codable, CaseIterable, Sendable, Identifiable {
    case VIDEO, MUSIC
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        if value == "音乐" { return .MUSIC }
        return Self(rawValue: value) ?? .VIDEO
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum VideoSubMode: String, Codable, CaseIterable, Sendable, Identifiable {
    case CINEMA, KTV
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        if value == "K歌" { return .KTV }
        return Self(rawValue: value) ?? .CINEMA
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum VideoSourceTab: String, Codable, CaseIterable, Sendable, Identifiable {
    case JELLYFIN, OPENLIST, LOCAL
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .JELLYFIN
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum VideoSourceType: String, Codable, CaseIterable, Sendable, Identifiable {
    case JELLYFIN, OPENLIST, LOCAL
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .JELLYFIN
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum MusicPlayMode: String, Codable, CaseIterable, Sendable, Identifiable {
    case LOOP_ALL, SHUFFLE, LOOP_ONE
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .LOOP_ALL
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum AppTab: String, Codable, CaseIterable, Sendable, Identifiable {
    case DISCOVER, PODCASTS, MUSIC_LIBRARY, QUEUE, SINGERS, CACHE, AI_AGENT, SETTINGS
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .DISCOVER
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum ProtocolMode: String, Codable, CaseIterable, Sendable, Identifiable {
    case OPENLIST_AUTO, WEBDAV_ONLY
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .OPENLIST_AUTO
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum DownloadStatus: String, Codable, CaseIterable, Sendable, Identifiable {
    case NOT_CACHED, QUEUED, DOWNLOADING, COMPLETED, FAILED
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .NOT_CACHED
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum QueueItemStatus: String, Codable, CaseIterable, Sendable, Identifiable {
    case WAITING, PLAYING, COMPLETED
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .WAITING
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum AiProtocol: String, Codable, CaseIterable, Sendable, Identifiable {
    case OPENAI_COMPATIBLE, GEMINI_NATIVE
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .OPENAI_COMPATIBLE
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum VideoResizeMode: String, Codable, CaseIterable, Sendable, Identifiable {
    case FIT, ZOOM, FILL
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .FIT
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum VocalChannelMode: String, Codable, CaseIterable, Sendable, Identifiable {
    case STEREO, LEFT_ONLY, RIGHT_ONLY
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .STEREO
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum SubtitleSourceType: String, Codable, CaseIterable, Sendable, Identifiable {
    case OPENLIST_SAME_DIR, OPENLIST_SEARCH, LRCLIB_ONLINE, LOCAL_CACHE
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .OPENLIST_SAME_DIR
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum ThemeAppearanceMode: String, Codable, CaseIterable, Sendable, Identifiable {
    case SYSTEM, LIGHT, DARK
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .DARK
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum MusicLibrarySection: String, Codable, CaseIterable, Sendable, Identifiable {
    case ALBUMS, ARTISTS, PLAYLISTS, FAVORITES
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        if value == "ALL_TRACKS" { return .ALBUMS }
        return Self(rawValue: value) ?? .ALBUMS
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum MusicLibraryDisplayLayout: String, Codable, CaseIterable, Sendable, Identifiable {
    case GRID, LIST
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .GRID
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum SidebarDisplayMode: String, Codable, CaseIterable, Sendable, Identifiable {
    case EXPANDED, COMPACT, HIDDEN
    public var id: String { rawValue }
    public var label: String {
        switch self {
        case .EXPANDED: return "展开"
        case .COMPACT: return "极简"
        case .HIDDEN: return "隐藏"
        }
    }
    public func next() -> Self {
        switch self {
        case .EXPANDED: return .COMPACT
        case .COMPACT: return .HIDDEN
        case .HIDDEN: return .EXPANDED
        }
    }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .EXPANDED
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum BackgroundStyleMode: String, Codable, CaseIterable, Sendable, Identifiable {
    case SOLID, LINEAR_GRADIENT, RADIAL_GLOW, AURORA
    public var id: String { rawValue }
    public var label: String {
        switch self {
        case .SOLID: return "纯色"
        case .LINEAR_GRADIENT: return "线性渐变"
        case .RADIAL_GLOW: return "氛围光晕"
        case .AURORA: return "极光双辉"
        }
    }
    public var shortDesc: String {
        switch self {
        case .SOLID: return "纯净克制底色"
        case .LINEAR_GRADIENT: return "柔和双色渐变"
        case .RADIAL_GLOW: return "顶部柔光氛围"
        case .AURORA: return "双角极光柔彩"
        }
    }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .SOLID
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum GradientDirection: String, Codable, CaseIterable, Sendable, Identifiable {
    case TOP_TO_BOTTOM, DIAGONAL_TL_BR, DIAGONAL_TR_BL, LEFT_TO_RIGHT
    public var id: String { rawValue }
    public var label: String {
        switch self {
        case .TOP_TO_BOTTOM: return "上→下"
        case .DIAGONAL_TL_BR: return "左上→右下"
        case .DIAGONAL_TR_BL: return "右上→左下"
        case .LEFT_TO_RIGHT: return "左→右"
        }
    }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .DIAGONAL_TL_BR
    }
    public init(from decoder: Decoder) throws { self = Self.fromStorage(try decoder.singleValueContainer().decode(String.self)) }
}

public enum ServiceTestState: String, Codable, Equatable, Sendable {
    case IDLE, TESTING, SUCCESS, ERROR
    public static func classifyMessage(_ message: String?, explicitSuccess: Bool? = nil) -> ServiceTestState {
        if explicitSuccess == true { return .SUCCESS }
        let text = (message ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if text.isEmpty { return explicitSuccess == false ? .ERROR : .IDLE }
        if text.hasPrefix("正在") { return .TESTING }
        if explicitSuccess == false { return .ERROR }
        let looksFailed = text.hasPrefix("连接失败")
            || text.hasPrefix("失败")
            || text.contains("异常")
            || text.contains("错误")
            || text.contains("超时")
        if looksFailed { return .ERROR }
        let looksSuccess = text.hasPrefix("已连接")
            || text.hasPrefix("已登录")
            || text.hasPrefix("连通成功")
            || text.hasPrefix("连接成功")
            || text.contains("测试通过")
            || text.contains("校验成功")
        return looksSuccess ? .SUCCESS : .ERROR
    }
}

public enum MusicSearchPhase: String, Codable, Equatable, Sendable {
    case IDLE, SUGGESTING, RESULTS
}

public enum MusicSearchTab: String, Codable, CaseIterable, Equatable, Sendable, Identifiable {
    case ALL, TRACKS, ARTISTS, ALBUMS, PLAYLISTS, EXTERNAL
    public var id: String { rawValue }
    public func label(isAudiobook: Bool) -> String {
        switch self {
        case .ALL: return "综合"
        case .TRACKS: return isAudiobook ? "匹配分集" : "歌曲"
        case .ARTISTS: return "歌手"
        case .ALBUMS: return isAudiobook ? "有声书" : "专辑"
        case .PLAYLISTS: return "歌单"
        case .EXTERNAL: return "外部扩展"
        }
    }
}

public enum VideoSearchTab: String, Codable, CaseIterable, Equatable, Sendable, Identifiable {
    case ALL, JELLYFIN, OPENLIST, LOCAL
    public var id: String { rawValue }
    public var label: String {
        switch self {
        case .ALL: return "全部"
        case .JELLYFIN: return "Jellyfin"
        case .OPENLIST: return "网盘"
        case .LOCAL: return "本地"
        }
    }
}
