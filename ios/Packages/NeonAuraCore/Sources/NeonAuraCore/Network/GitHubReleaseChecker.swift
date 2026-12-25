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
                title: "歌曲与媒体库列表全面支持排序（默认按评分排序）与评分角标",
                date: "2026-12-25",
                highlights: [
                    "【新特性】歌手歌曲、歌手专辑、专辑详情、歌单详情、我喜欢、媒体库专辑/歌手及本地搜索结果全面支持排序切换，默认按 Jellyfin 评分从高到低展示，并支持切换按名称排序（A→Z / 中文拼音）、最新添加及曲目/歌单默认顺序。",
                    "【优化】大列表分页排序自动联动 Jellyfin 服务端全局重排，小列表零等待即时排序，且排序状态独立缓存互不串台。",
                    "【优化】具备 Jellyfin 评分的歌曲与专辑自动显示轻量化 ★ 评分标识，高分热曲一目了然。",
                    "【修复】修复歌手、专辑、歌单与喜欢列表此前固定按名称排序而忽略 Jellyfin 评分的问题，并确保切换排序时保持页内筛选状态与正确曲目序号。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.20",
                title: "多音源分组筛选与无损徽章、顶部防遮挡提示优化及歌手歌曲数修复",
                date: "2026-12-25",
                highlights: [
                    "【新特性】外部搜索页与全屏播放换源面板新增横向音源筛选栏（全部 / OpenSubsonic无损 / HiCN无损 / 聚合音源 / 百度网盘 / B站 / YouTube），直观展示各音源命中数并支持按源拉取与即时筛选。",
                    "【新特性】候选曲目卡片新增按音源大类着色的彩色音源徽章与 FLAC / HQ 音质标，并为 OpenSubsonic 无损源补充每日 20 首下载额度标注与筛选提示。",
                    "【优化】全局 Toast 升级为顶部安全区下方轻浮胶囊展示（约 1.9 秒自动消失、轻点即关），同时精简按钮或页面已有明确反馈时的冗余提示，避免遮挡底部导航、迷你播放栏与换源操作。",
                    "【修复】修复歌手列表与搜索结果中歌手歌曲数、专辑数长期显示为 0 的问题：补全 Jellyfin 多字段计数拉取，并联动已加载曲库、专辑与歌手详情自动回填真实数量。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.19",
                title: "播放页一键换源试听与无缝热切续播、同名歌曲入库判定修复",
                date: "2026-12-23",
                highlights: [
                    "【新特性】全屏音乐播放页新增「替换音源（换源）」入口（配置 music-bridge 扩展服务时显示）：点开磨砂玻璃换源面板自动按当前「歌名 + 歌手」检索外部候选音源，支持编辑关键词重新搜索。",
                    "【新特性】候选音源支持独立试听（独立轻量 AVPlayer 播放、自动暂停主播放、不打乱队列/进度/歌词，退出面板或确认替换立即释放），点击「替换」后强制重下并自动确认替换旧文件与歌单迁移。",
                    "【新特性】换源完成后自动处理 Jellyfin 扫库切换窗口、定向清理旧/新曲目本地音频与歌词缓存、静默刷新曲库并保留收藏状态；若正在播放该曲目，无缝热切新音源并续播原进度。",
                    "【修复】修复外部搜索与本地曲库仅按歌名匹配导致同名不同歌手（翻唱/乐器/其他歌手）误判为「已入库·无损」的问题，同时精准区分原版与 Live / Remix / 伴奏版本。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.18",
                title: "详情页零闪屏切换、多库秒切缓存架构与渲染内存全面优化",
                date: "2026-12-22",
                highlights: [
                    "【新特性】二级详情页状态彻底隔离与零闪屏切换：拆分歌手、专辑、歌单曲目流至独立状态通道，引入 LRU + TTL 详情缓存与骨架屏占位，页面切换自动归零滚动且二次访问秒开。",
                    "【新特性】多媒体库无缝秒切架构（音乐 / 有声书 / 播客）：引入按账号与媒体库隔离的内存目录缓存与 Stale-While-Revalidate 静默刷新，切库自动取消旧请求并按版本号防竞态覆盖，无跨库内容串台。",
                    "【优化】高频播放进度流从全局 Store 精准下沉至独立 PlaybackStateObserver，仅播放页与底部迷你播放条按帧刷新；升级封面图加载引擎为鉴权脱敏缓存键 + ImageIO 像素降采样 + 80MB 磁盘缓存 + 系统内存告警自动清理。",
                    "【修复】修复从歌手曲目列表切到专辑列表瞬间闪现旧曲目与残留滚动位置、高频切库或快速点击详情页旧请求倒灌覆盖以及播放器释放残留定时任务/异步封面任务的问题。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.17",
                title: "榜单详情沉浸式改版、歌手页样式修复与首页精简去冗余",
                date: "2026-12-22",
                highlights: [
                    "【新特性】热门榜单详情页同步升级为毛玻璃封面背景 + 黑胶露边封套 + 曲库收录进度条 + 悬浮胶囊功能栏（播放全部 / 仅看已入库 / 存歌单）与无边框圆角榜单列表，并隐藏外层重复顶栏。",
                    "【优化】移除音乐发现页与有声书首页顶部的「本地已缓存 · 离线可播」大卡片，首屏更清爽简洁（缓存查看、点播与清理仍完整保留在设置页）。",
                    "【修复】修复歌手主页「最新专辑」横条与下方圆角浮起「音乐 / 专辑」分栏的间距遮挡问题，并优化专辑/歌单/有声书/榜单悬浮胶囊栏的居中对齐间距。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.16",
                title: "沉浸式歌手与专辑/有声书详情页、播放页直达歌手主页及歌词防误触",
                date: "2026-12-22",
                highlights: [
                    "【新特性】全屏播放页点击歌手名直达歌手主页（单歌手直接跳转，多歌手弹出磨砂选择面板；专辑详情页亦支持点击歌手直达）。",
                    "【新特性】重构歌手主页为全宽人物头图 + 居中操作按钮 + 最新专辑入口 + 圆角浮起「音乐 / 专辑」双分栏列表；统一升级音乐专辑、歌单与有声书/播客详情页为毛玻璃背景 + 黑胶露边封套 + 悬浮胶囊功能条。",
                    "【新特性】歌词页升级为滑动浮现居中定位线与「▶ 时间」显式跳转按钮，轻点歌词区任意位置顺畅切回唱片封面页，彻底避免浏览歌词时误触跳转进度。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.15",
                title: "播客标签与筛选栏样式修复、集数单位统一与订阅封面显示优化",
                date: "2026-12-22",
                highlights: [
                    "【新特性】播客与有声书卡片、列表及统计统一使用「集 / 档播客 / 部有声书」文案，播客顶部子分类筛选升级为统一圆角胶囊样式。",
                    "【修复】修复 Jellyfin 分号拼接流派（如「英语播客;podcast」）未拆分导致首页副标题与播客筛选标签带出「;podcast」后缀的问题，并修复账号密码登录下订阅更新点播封面缺失的问题。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.14",
                title: "有声书与播客三栏架构、播客倒序与台词徽章及顶栏极简刷新按钮",
                date: "2026-12-22",
                highlights: [
                    "【新特性】有声书库自动切换为「首页 / 播客 / 有声书」三栏布局（普通音乐库保持「发现 / 媒体库」不变）：首页聚合继续收听、最新更新与精选预览，播客栏按 Jellyfin Genres/Tags=podcast 自动聚合与子分类筛选，有声书栏专注长篇听书。",
                    "【新特性】播客专辑详情默认按最新一期倒序排列（「最新优先」），顶部展示子分类标签，带同步歌词的 AI 播客单集自动显示「台词」徽章，支持从三栏任意页面进入详情后原路返回。",
                    "【优化】移除首页顶部状态大卡片与更新横幅，在顶栏/侧边栏整合一枚带在线/离线圆点的极简刷新按钮，大幅释放首屏内容空间。"
                ]
            ),
            AppReleaseEntry(
                versionName: "v1.0.13",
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
