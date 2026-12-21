import Foundation

public struct ReleaseAssetInfo: Codable, Equatable, Identifiable, Sendable {
    public var name: String, sizeBytes: Int64, downloadUrl: String
    public var id: String { downloadUrl }
    public init(name: String, sizeBytes: Int64, downloadUrl: String) {
        self.name = name
        self.sizeBytes = sizeBytes
        self.downloadUrl = downloadUrl
    }
}
public struct GitHubReleaseInfo: Codable, Equatable, Sendable {
    public var repoSlug: String, tagName: String, releaseName: String, body: String, htmlUrl: String, publishedAt: String
    public var isPrerelease: Bool, assets: [ReleaseAssetInfo], recommendedAsset: ReleaseAssetInfo?, hasUpdate: Bool
    public init(repoSlug: String, tagName: String, releaseName: String, body: String, htmlUrl: String, publishedAt: String, isPrerelease: Bool = false, assets: [ReleaseAssetInfo] = [], recommendedAsset: ReleaseAssetInfo? = nil, hasUpdate: Bool = false) {
        self.repoSlug = repoSlug
        self.tagName = tagName
        self.releaseName = releaseName
        self.body = body
        self.htmlUrl = htmlUrl
        self.publishedAt = publishedAt
        self.isPrerelease = isPrerelease
        self.assets = assets
        self.recommendedAsset = recommendedAsset
        self.hasUpdate = hasUpdate
    }
}
public enum UpdateCheckUiState: Equatable, Sendable { case idle, checking, upToDate(GitHubReleaseInfo), updateAvailable(GitHubReleaseInfo), error(String) }

public struct AppReleaseEntry: Equatable, Identifiable, Sendable {
    public var versionName: String
    public var title: String
    public var date: String
    public var highlights: [String]
    public var id: String { versionName }

    public var featureHighlights: [String] {
        highlights
            .filter { !$0.hasPrefix("【修复】") }
            .map { $0.hasPrefix("【新特性】") ? String($0.dropFirst("【新特性】".count)).trimmed : $0 }
    }

    public var bugFixHighlights: [String] {
        highlights
            .filter { $0.hasPrefix("【修复】") }
            .map { String($0.dropFirst("【修复】".count)).trimmed }
    }

    public init(versionName: String, title: String, date: String, highlights: [String]) {
        self.versionName = versionName
        self.title = title
        self.date = date
        self.highlights = highlights
    }
}

public enum AppVersionCatalog {
    public static func normalizeVersionTag(_ raw: String) -> String {
        let trimmed = raw.trimmed
        if trimmed.hasPrefix("v") || trimmed.hasPrefix("V") {
            return String(trimmed.dropFirst()).trimmed
        }
        return trimmed
    }

    public static func shouldShowWhatsNew(lastSeenVersion: String, currentVersion: String) -> Bool {
        let cur = normalizeVersionTag(currentVersion)
        guard !cur.isEmpty else { return false }
        let seen = normalizeVersionTag(lastSeenVersion)
        return seen.caseInsensitiveCompare(cur) != .orderedSame
    }

    public static func shouldPromptUpdate(hasUpdate: Bool, releaseTag: String, dismissedTag: String) -> Bool {
        guard hasUpdate else { return false }
        let tag = normalizeVersionTag(releaseTag)
        guard !tag.isEmpty else { return false }
        let dismissed = normalizeVersionTag(dismissedTag)
        return dismissed.isEmpty || dismissed.caseInsensitiveCompare(tag) != .orderedSame
    }

    public static func buildHistory(currentVersionName: String = AppSettings.defaultAppVersion) -> [AppReleaseEntry] {
        let cleanCurrent = normalizeVersionTag(currentVersionName)
        let currentTag = cleanCurrent.isEmpty ? "v\(AppSettings.defaultAppVersion)" : "v\(cleanCurrent)"
        return [
            AppReleaseEntry(
                versionName: currentTag,
                title: "启动静默检查更新、应用内更新详情与一次性版本更新说明",
                date: "2026-12-20",
                highlights: [
                    "【新特性】应用启动自动静默检查 GitHub 新版本并弹出更新提醒（支持「稍后再说」与「忽略此版本」）。",
                    "【新特性】内置更新详情与下载页：可直接浏览 Release 更新日志、复制直链或前往下载页面。",
                    "【新特性】新增首页一次性「版本更新说明」弹窗，升级后自动展示本次新特性与重点问题修复。",
                    "【修复】静默检查更新在离线或 GitHub API 限流时完全静默降级，不打扰正常听歌观影。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.7",
                title: "全链路会话持久化与冷启动自动恢复",
                date: "2026-12-20",
                highlights: [
                    "【新特性】退出重进自动恢复上次导航页面、音乐库分区、当前媒体库与影视来源。",
                    "【新特性】各媒体库独立队列、播放进度、倍速、循环模式与有声书连续分段窗口持久化并默认暂停恢复，支持暂停态拖动进度条。",
                    "【新特性】支持播放中 5 秒周期保存、切换前后台即时保存与模式切换防丢失。",
                    "【修复】修复冷启动时 Jellyfin 自动加载与会话恢复竞态导致有声书库被重置回默认音乐库的问题。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.6",
                title: "歌单权限分区、多媒体库独立队列与收藏持久化修复",
                date: "2026-12-20",
                highlights: [
                    "【新特性】音乐库与有声书库拥有各自独立播放队列，切换媒体库自动暂停当前播放并保留进度。",
                    "【新特性】创建歌单支持选择「私有歌单 / 共享歌单」及可选简介；歌单页按「我的歌单 / 共享歌单」分区展示并识别只读权限。",
                    "【新特性】搜索页回归当前媒体库精准检索，避免有声书与普通音乐混搜。",
                    "【修复】彻底修复「喜欢歌曲」偶发不持久化的 4 类根因（搜索/有声书红心同步、204 读回校验、服务端未确认保护、账号别名合并）。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.5",
                title: "沉浸背景视觉自定义、超长有声书分页与两阶段全局搜索",
                date: "2026-12-19",
                highlights: [
                    "【新特性】支持 4 种全局背景模式、自定义底图与智能文字对比度保护。",
                    "【新特性】支持 4000+ 章节超长有声书自动分段、正序/倒序切换与前向滚动播放队列。",
                    "【新特性】两阶段全局媒体搜索、本地离线收藏同步与默认更新源预置。"
                ]
            )
        ]
    }
}

public final class GitHubReleaseChecker {
    private let transport: HTTPTransport
    public init(transport: HTTPTransport = URLSessionTransport()) { self.transport = transport }
    public static func normalizeRepoSlug(_ input: String) -> String? {
        var value = input.trimmed
        for prefix in ["https://", "http://", "www.github.com/", "github.com/", "git@github.com:"] { if value.hasPrefix(prefix) { value = String(value.dropFirst(prefix.count)) } }
        let parts = value.split(separator: "/"); guard parts.count >= 2 else { return nil }
        let slug = String(parts[0]) + "/" + String(parts[1]).replacingRegex("\\.git$")
        return slug.matches("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$").isEmpty ? nil : slug
    }
    public static func compareVersions(_ candidate: String, _ current: String) -> Int {
        func parts(_ text: String) -> [Int] { text.replacingRegex("^[vV]").components(separatedBy: "-")[0].components(separatedBy: "+")[0].split(separator: ".").map { Int($0.prefix(while: \.isNumber)) ?? 0 } }
        let a = parts(candidate), b = parts(current)
        for i in 0..<max(a.count, b.count) { let x = i < a.count ? a[i] : 0, y = i < b.count ? b[i] : 0; if x != y { return x > y ? 1 : -1 } }; return 0
    }
    public func fetchLatestRelease(repoInput: String, currentVersionName: String = AppSettings.defaultAppVersion) async throws -> GitHubReleaseInfo {
        guard let slug = Self.normalizeRepoSlug(repoInput) else { throw NeonError.invalid("仓库格式无效，请填写 owner/repo") }
        let response = try await transport.send(HTTPUtilities.request(url: HTTPUtilities.url(base: "https://api.github.com", path: "/repos/\(slug)/releases/latest"), headers: ["Accept": "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28", "User-Agent": "NeonAuraPlay-iOS/\(currentVersionName)"]))
        try response.requireSuccess(); let json = try response.json()
        let assets = json.array("assets").map { ReleaseAssetInfo(name: $0.string("name"), sizeBytes: $0.int64("size"), downloadUrl: $0.string("browser_download_url")) }, tag = json.string("tag_name")
        return GitHubReleaseInfo(repoSlug: slug, tagName: tag, releaseName: json.string("name", tag), body: json.string("body"), htmlUrl: json.string("html_url"), publishedAt: String(json.string("published_at").prefix(10)), isPrerelease: json["prerelease"] as? Bool ?? false, assets: assets, recommendedAsset: assets.first { $0.name.lowercased().hasSuffix(".ipa") }, hasUpdate: Self.compareVersions(tag, currentVersionName) > 0)
    }
}
public struct OpenSourceProjectInfo: Identifiable, Sendable {
    public var id: String, name: String, version: String, license: String, websiteUrl: String, purpose: String
}
public enum OpenSourceLicenseCatalog {
    public static let projects = [
        OpenSourceProjectInfo(id: "ksplayer", name: "KSPlayer", version: "2.x", license: "MIT", websiteUrl: "https://github.com/kingslay/KSPlayer", purpose: "FFmpeg / AVPlayer 播放"),
        OpenSourceProjectInfo(id: "ffmpeg", name: "FFmpegKit", version: "6.x", license: "LGPL/GPL（取决于构建配置）", websiteUrl: "https://github.com/kingslay/FFmpegKit", purpose: "软件音视频解码与声道处理"),
        OpenSourceProjectInfo(id: "zlib", name: "zlib", version: "system", license: "zlib", websiteUrl: "https://zlib.net", purpose: "跨平台 GZIP 配置包"),
        OpenSourceProjectInfo(id: "fonts", name: "Outfit / Plus Jakarta Sans", version: "bundled", license: "SIL Open Font License 1.1", websiteUrl: "https://fonts.google.com", purpose: "界面字体")
    ]
}
