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
    case DISCOVER, MUSIC_LIBRARY, QUEUE, SINGERS, CACHE, AI_AGENT, SETTINGS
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
    case ALL_TRACKS, ARTISTS, ALBUMS, PLAYLISTS, FAVORITES
    public var id: String { rawValue }
    public static func fromStorage(_ raw: String?) -> Self {
        let value = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return Self(rawValue: value) ?? .ALL_TRACKS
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

