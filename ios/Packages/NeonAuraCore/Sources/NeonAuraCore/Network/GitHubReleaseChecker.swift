import Foundation

public struct ReleaseAssetInfo: Codable, Equatable, Identifiable, Sendable {
    public var name: String, sizeBytes: Int64, downloadUrl: String
    public var id: String { downloadUrl }
}
public struct GitHubReleaseInfo: Codable, Equatable, Sendable {
    public var repoSlug: String, tagName: String, releaseName: String, body: String, htmlUrl: String, publishedAt: String
    public var isPrerelease: Bool, assets: [ReleaseAssetInfo], recommendedAsset: ReleaseAssetInfo?, hasUpdate: Bool
}
public enum UpdateCheckUiState: Equatable, Sendable { case idle, checking, upToDate(GitHubReleaseInfo), updateAvailable(GitHubReleaseInfo), error(String) }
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
