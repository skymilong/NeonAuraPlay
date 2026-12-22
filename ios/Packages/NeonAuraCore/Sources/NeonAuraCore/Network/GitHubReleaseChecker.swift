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
public struct AppStoreUpdateInfo: Codable, Equatable, Sendable {
    public var bundleId: String
    public var trackId: Int64
    public var version: String
    public var releaseNotes: String
    public var storeUrl: String
    public var releaseDate: String
    public var hasUpdate: Bool
    public var isPublishedOnAppStore: Bool

    public init(
        bundleId: String,
        trackId: Int64 = 0,
        version: String,
        releaseNotes: String = "",
        storeUrl: String = "",
        releaseDate: String = "",
        hasUpdate: Bool = false,
        isPublishedOnAppStore: Bool = false
    ) {
        self.bundleId = bundleId
        self.trackId = trackId
        self.version = version
        self.releaseNotes = releaseNotes
        self.storeUrl = storeUrl
        self.releaseDate = releaseDate
        self.hasUpdate = hasUpdate
        self.isPublishedOnAppStore = isPublishedOnAppStore
    }
}

public enum UpdateCheckUiState: Equatable, Sendable {
    case idle
    case checking
    case upToDate(AppStoreUpdateInfo)
    case updateAvailable(AppStoreUpdateInfo)
    case testFlightOrUnreleased(currentVersion: String)
    case error(String)
}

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
                title: "轻量化元数据与音频边听边存离线播放、首页状态刷新栏与有声书订阅提醒",
                date: "2026-12-22",
                highlights: [
                    "【新特性】轻量化元数据缓存 + 边听边缓存离线播放：持久化缓存 Jellyfin 媒体库目录与同步歌词；音频播放按稳定 itemId 边听边存到本地缓存（支持 512 MB / 1 GB / 2 GB / 5 GB 上限与自动 LRU 淘汰），离线或服务暂不可达时自动降级至「离线缓存模式」，已缓存曲目与歌词直接播放并自动跳过未缓存项。",
                    "【新特性】首页顶部状态与总体刷新栏：实时展示连接状态（已连接 / 正在刷新同步 / 离线缓存模式）、可离线播放曲目数与最近同步时间，一键总体刷新媒体库、热门榜单、订阅提醒与缓存统计。",
                    "【新特性】设置页「本地音频与元数据缓存」管理卡片：支持空间分解展示、容量上限调整、「查看缓存」逐首点播/单项删除及一键清空。",
                    "【新特性】有声书专辑订阅与更新提醒（仅配置 music-bridge 时启用）：支持在有声书详情页订阅/取消订阅、切回前台自动同步提醒、顶栏/发现页提醒入口与更新抽屉一键点播并自动标已读。",
                    "【修复】修复网络临时中断或 Jellyfin 暂不可达时首页目录清空且无法继续播放已听曲目的问题。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.12",
                title: "补全审核与重名冲突处理、防重复提交保护与全屏提示修复",
                date: "2026-12-21",
                highlights: [
                    "【新特性】补全进度中心全面接入审核与任务管理：支持元数据待审核一键「确认入库」或「编辑元数据并入库」（含服务端建议与置信度）、重名冲突「替换旧歌 / 改名保留两首 / 取消」、进行中「取消」与失败/已取消原单「重试」，审核入库后继续自动无缝切无损。",
                    "【新特性】多层级防重复提交保护：提交请求锁 + 在途/待审核/已入库任务校验 + 本地 Jellyfin 曲库匹配拦截，避免重复排队。",
                    "【修复】修复全屏音乐播放页点击「收藏」或「加入歌单」时顶部提示被遮挡、退出播放页才可见的问题，以及补全进度筛选标签在窄屏下折行的问题。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.11",
                title: "可选外部曲库检索与一键补全、Jellyfin 收藏同步可靠性修复",
                date: "2026-12-21",
                highlights: [
                    "【新特性】搜索接入可选外部曲库检索与一键补全：未配置扩展服务时保持纯 Jellyfin 体验；配置后无匹配单曲自动检索外部源（也可手动切「外部扩展」标签），带来源徽章、外部试听与一键补全入库。",
                    "【修复】修复「我喜欢的」未能可靠写入与同步到 Jellyfin 的问题：优先标准 /Users/{userId}/FavoriteItems/{itemId} 与 /UserFavoriteItems/{itemId}、增加纯 Audio 拉取、并发写保护与 401 自动重鉴权。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.10",
                title: "榜单无损无缝热切、主流搜索插队队列与精简播放栏",
                date: "2026-12-21",
                highlights: [
                    "【新特性】试听补全完成自动无缝切无损：在榜单试听歌曲期间提交补全入库后，后台检测到入库完成即自动替换为 Jellyfin 无损音源并衔接当前进度续播。",
                    "【新特性】主流播放器搜索播放与队列逻辑：搜索单曲点击播放不再清空覆盖原有队列，自动插入当前播放曲目之后并立即开播；「加入队列」升级为「下一首播放」插队语义。",
                    "【新特性】精简导航与迷你播放栏：音乐模式底部导航去冗余，将 AI 助手与补全入库进度收拢至顶栏/侧边栏快捷入口；迷你播放栏轻点封面/曲名直达全屏，右侧一键展开队列面板。",
                    "【修复】修复榜单曲目补全入库显示「已入库」但服务端尚未回填 jellyfinItemId 时误提示暂未入库的问题，支持实时检索 Jellyfin 曲库回填 ID 并无损直连播放。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.9",
                title: "可选榜单扩展服务（music-bridge）与补全入库进度中心",
                date: "2026-12-21",
                highlights: [
                    "【新特性】可选榜单扩展服务（music-bridge 协议）：设置页支持配置榜单服务地址与可选 Bearer Token（未配置时完全隐藏、零内置私有地址），并纳入加密配置备份迁移。",
                    "【新特性】三层榜单播放与独立「补全入库进度」中心：支持 Jellyfin 无损直连、代理试听、一键同步为私有歌单，以及 6 阶段流水线进度追踪（排队→下载→打标→归档→扫描→入库）、重试与重启持久化。",
                    "【新特性】音乐发现页重排：「热门榜单」（配置后可见）与「今日推荐单曲」上移至顶部推荐区，「最近播放 · 续播」下移至推荐与歌单板块下方。",
                    "【修复】隔离榜单试听代理流（ChartPreview），避免误向 Jellyfin 上报播放进度、触发收藏/歌单报错或在会话恢复时覆写试听流地址。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.8",
                title: "App Store / TestFlight 版本更新检查与一次性版本更新说明",
                date: "2026-12-21",
                highlights: [
                    "【新特性】接入官方 App Store 版本检查（iTunes Lookup API），应用正式上架后启动自动静默提醒并支持跳转 App Store 更新。",
                    "【新特性】智能识别 TestFlight / 预发布通道：测试版自动静默，设置页可一键跳转 TestFlight 获取测试更新。",
                    "【新特性】新增首页一次性「版本更新说明」弹窗与设置页完整版本更新记录，升级后清晰展示新特性与问题修复。",
                    "【修复】静默检查更新在离线或商店查询异常时完全静默降级，不打扰正常听歌观影。"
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

public final class AppStoreUpdateChecker {
    private let transport: HTTPTransport
    public init(transport: HTTPTransport = URLSessionTransport()) { self.transport = transport }

    public static func isTestFlightReceipt(lastPathComponent: String?) -> Bool {
        lastPathComponent?.caseInsensitiveCompare("sandboxReceipt") == .orderedSame
    }

    public func checkLatestVersion(
        bundleId: String,
        currentVersionName: String = AppSettings.defaultAppVersion,
        preferredRegionCode: String? = Locale.current.region?.identifier
    ) async throws -> AppStoreUpdateInfo {
        let cleanBundleId = bundleId.trimmed
        guard !cleanBundleId.isEmpty else {
            throw NeonError.invalid("应用 Bundle ID 不能为空")
        }

        // Query region-specific storefront first (e.g. CN / US), then fall back to global lookup.
        var candidateQueries: [[String: String]] = []
        if let region = preferredRegionCode?.trimmed.lowercased(), region.count == 2 {
            candidateQueries.append(["bundleId": cleanBundleId, "country": region])
        }
        candidateQueries.append(["bundleId": cleanBundleId])
        if candidateQueries.first?["country"] != "cn" {
            candidateQueries.append(["bundleId": cleanBundleId, "country": "cn"])
        }

        var lastError: Error?
        var anyLookupSucceeded = false
        for query in candidateQueries {
            do {
                let url = try HTTPUtilities.url(base: "https://itunes.apple.com", path: "/lookup", query: query)
                let req = try HTTPUtilities.request(
                    url: url,
                    headers: [
                        "Accept": "application/json",
                        "User-Agent": "NeonAuraPlay-iOS/\(currentVersionName)"
                    ]
                )
                let response = try await transport.send(req)
                try response.requireSuccess()
                let json = try response.json()
                anyLookupSucceeded = true
                let results = json.array("results")
                if let first = results.first {
                    let storeVersion = first.string("version").trimmed
                    let trackId = first.int64("trackId")
                    let rawUrl = first.string("trackViewUrl").trimmed
                    let storeUrl = rawUrl.isEmpty && trackId > 0
                        ? "https://apps.apple.com/app/id\(trackId)"
                        : rawUrl
                    let notes = first.string("releaseNotes").trimmed
                    let releaseDate = String(first.string("currentVersionReleaseDate").prefix(10))
                    let hasUpdate = !storeVersion.isEmpty && GitHubReleaseChecker.compareVersions(storeVersion, currentVersionName) > 0
                    return AppStoreUpdateInfo(
                        bundleId: cleanBundleId,
                        trackId: trackId,
                        version: storeVersion.isEmpty ? currentVersionName : storeVersion,
                        releaseNotes: notes,
                        storeUrl: storeUrl,
                        releaseDate: releaseDate,
                        hasUpdate: hasUpdate,
                        isPublishedOnAppStore: true
                    )
                }
            } catch {
                lastError = error
            }
        }

        if !anyLookupSucceeded, let lastError {
            throw lastError
        }

        // Lookup succeeded with 0 results -> TestFlight / not yet live on the App Store.
        return AppStoreUpdateInfo(
            bundleId: cleanBundleId,
            trackId: 0,
            version: currentVersionName,
            releaseNotes: "",
            storeUrl: "",
            releaseDate: "",
            hasUpdate: false,
            isPublishedOnAppStore: false
        )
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
