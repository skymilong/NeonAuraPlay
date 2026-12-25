package com.example.data.settings

import android.os.Build
import com.example.BuildConfig

/**
 * Runtime application version & device environment summary for Settings → Version Management.
 */
data class AppRuntimeBuildInfo(
    val appName: String = "NeonAuraPlay",
    val versionName: String = BuildConfig.VERSION_NAME,
    val versionCode: Int = BuildConfig.VERSION_CODE,
    val applicationId: String = BuildConfig.APPLICATION_ID,
    val buildType: String = BuildConfig.BUILD_TYPE,
    val supportedAbis: List<String> = Build.SUPPORTED_ABIS?.toList().orEmpty(),
    val androidVersion: String = "Android ${Build.VERSION.RELEASE ?: "?"} (API ${Build.VERSION.SDK_INT})",
    val deviceModel: String = listOfNotNull(
        Build.MANUFACTURER?.takeIf { it.isNotBlank() },
        Build.MODEL?.takeIf { it.isNotBlank() }
    ).distinct().joinToString(" ").ifBlank { "Android Device" }
) {
    val primaryAbi: String
        get() = supportedAbis.firstOrNull().orEmpty().ifBlank { "universal" }

    fun formatDiagnosticReport(githubRepo: String): String = buildString {
        appendLine("应用名称：$appName")
        appendLine("版本号：v$versionName (Build $versionCode / $buildType)")
        appendLine("包名：$applicationId")
        appendLine("设备型号：$deviceModel")
        appendLine("系统版本：$androidVersion")
        appendLine("支持架构：${supportedAbis.joinToString(", ").ifBlank { "未知" }}")
        if (githubRepo.isNotBlank()) {
            appendLine("更新仓库：https://github.com/$githubRepo")
        }
    }.trim()
}

data class AppReleaseEntry(
    val versionName: String,
    val title: String,
    val highlights: List<String>
) {
    val featureHighlights: List<String>
        get() = highlights
            .filter { !it.startsWith("【修复】") }
            .map { it.removePrefix("【新特性】").trim() }

    val bugFixHighlights: List<String>
        get() = highlights
            .filter { it.startsWith("【修复】") }
            .map { it.removePrefix("【修复】").trim() }
}

enum class OpenSourceLicenseType(
    val shortLabel: String,
    val fullName: String,
    val licenseText: String
) {
    APACHE_2_0(
        shortLabel = "Apache 2.0",
        fullName = "Apache License, Version 2.0",
        licenseText = """
            Apache License
            Version 2.0, January 2004
            https://www.apache.org/licenses/LICENSE-2.0

            TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION

            1. Grant of Copyright License. Subject to the terms and conditions of this License, each Contributor hereby grants to You a perpetual, worldwide, non-exclusive, no-charge, royalty-free, irrevocable copyright license to reproduce, prepare Derivative Works of, publicly display, publicly perform, sublicense, and distribute the Work and such Derivative Works in Source or Object form.

            2. Grant of Patent License. Each Contributor grants You a perpetual, worldwide, non-exclusive, no-charge, royalty-free, irrevocable patent license to make, have made, use, offer to sell, sell, import, and otherwise transfer the Work.

            3. Redistribution. You may reproduce and distribute copies of the Work or Derivative Works thereof in any medium, with or without modifications, and in Source or Object form, provided that You give any other recipients of the Work or Derivative Works a copy of this License, retain all copyright, patent, trademark, and attribution notices from the Source form of the Work, and state any significant changes made to the files.

            4. Disclaimer of Warranty & Limitation of Liability. Unless required by applicable law or agreed to in writing, Licensor provides the Work on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
        """.trimIndent()
    ),
    GPL_3_0_LGPL_2_1(
        shortLabel = "GPLv3 / LGPLv2.1+",
        fullName = "GNU GPL v3.0 / LGPL v2.1+ (FFmpeg Audio Decoder)",
        licenseText = """
            GNU General Public License v3.0 / GNU Lesser General Public License v2.1+
            https://www.gnu.org/licenses/gpl-3.0.html
            https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html

            This application integrates the Jellyfin Media3 FFmpeg Decoder extension (`org.jellyfin.media3:media3-ffmpeg-decoder`), which bundles FFmpeg software audio decoders (such as FLAC, ALAC, Vorbis, Opus, AC-3, and DTS) for Media3 ExoPlayer.

            1. Freedom & Attribution: Copyright belongs to the Jellyfin Contributors and the FFmpeg project authors. You are entitled to inspect, modify, and redistribute the corresponding open-source decoder library under the terms of the GNU GPL v3.0 / LGPL v2.1+ licenses.

            2. Source Code Availability: Complete upstream source code and build scripts for this decoder component are publicly maintained at:
            - https://github.com/jellyfin/jellyfin-androidx-media
            - https://ffmpeg.org/download.html

            3. Disclaimer of Warranty: This library is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
        """.trimIndent()
    )
}

data class OpenSourceProjectInfo(
    val id: String,
    val name: String,
    val artifact: String,
    val version: String,
    val author: String,
    val licenseType: OpenSourceLicenseType,
    val purpose: String,
    val websiteUrl: String,
    val copyrightNotice: String
)

object AppVersionCatalog {
    fun normalizeVersionTag(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    /**
     * Returns true when the current installed version has not yet been shown in the
     * one-time home screen What's New popup.
     */
    fun shouldShowWhatsNew(lastSeenVersion: String, currentVersion: String): Boolean {
        val current = normalizeVersionTag(currentVersion)
        if (current.isEmpty()) return false
        val seen = normalizeVersionTag(lastSeenVersion)
        return !seen.equals(current, ignoreCase = true)
    }

    /**
     * Returns true when a remote release is newer than current and has not been ignored by the user.
     */
    fun shouldPromptUpdate(hasUpdate: Boolean, releaseTag: String, dismissedTag: String): Boolean {
        if (!hasUpdate) return false
        val target = normalizeVersionTag(releaseTag)
        if (target.isEmpty()) return false
        val dismissed = normalizeVersionTag(dismissedTag)
        return !dismissed.equals(target, ignoreCase = true)
    }

    fun buildHistory(currentVersionName: String = BuildConfig.VERSION_NAME): List<AppReleaseEntry> = listOf(
        AppReleaseEntry(
            versionName = "v$currentVersionName",
            title = "歌曲与媒体库列表全面支持排序（默认按评分排序）与评分角标",
            highlights = listOf(
                "【新特性】歌手歌曲、歌手专辑、专辑详情、歌单详情、我喜欢、媒体库专辑/歌手以及搜索结果全面支持排序切换，默认按 Jellyfin 评分从高到低排序，并支持切换按名称排序（A→Z / 中文拼音）、最新添加及曲目/歌单默认顺序",
                "【优化】大列表分页排序自动联动 Jellyfin 服务端全局重排，小列表零等待即时排序，且排序状态独立缓存互不串台",
                "【优化】具备 Jellyfin 评分的歌曲与专辑自动显示轻量化 ★ 评分标识，高分热曲一目了然",
                "【修复】修复歌手、专辑、歌单与喜欢列表此前固定按名称排序而忽略 Jellyfin 评分，以及切换排序时页内搜索栏意外收起的问题"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.20",
            title = "多音源分组筛选与无损徽章、顶部防遮挡提示优化及歌手歌曲数修复",
            highlights = listOf(
                "【新特性】外部搜索页与播放页换源面板新增横向音源筛选 Tab（全部 / OpenSubsonic无损 / HiCN无损 / 聚合音源 / 百度网盘 / B站 / YouTube），直观展示各音源命中数并支持按源拉取与筛选",
                "【新特性】候选曲目卡片新增按音源大类着色的彩色音源徽章与 FLAC/HQ 音质标，并为 OpenSubsonic 无损源标注每日 20 首下载限额提示",
                "【优化】全局 Toast 移至顶部安全区轻浮展示并支持轻点关闭，同时移除按钮或页面已有明确反馈的冗余提示，彻底避免遮挡底部导航与播放操作",
                "【修复】修复歌手列表与搜索结果中歌手歌曲数、专辑数一直显示为 0 的问题，补全 Jellyfin 计数拉取并联动已加载曲库与歌手详情自动回填真实数量"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.19",
            title = "播放页一键换源试听与无缝热切续播、同名歌曲入库判定修复",
            highlights = listOf(
                "【新特性】全屏音乐播放页右上角新增「换源」入口（需配置音乐扩展服务），打开毛玻璃换源面板可自动带入歌名与歌手检索候选音源并支持编辑重搜",
                "【新特性】换源面板支持独立流式试听候选音源（不打断当前播放队列与歌词），一键「替换」后自动强制重下并确认替换旧文件、迁移歌单",
                "【新特性】换源完成后自动适配 Jellyfin 异步扫库重试、清理本地音频与歌词旧缓存、静默刷新曲库，并无缝热切当前正在播放的歌曲",
                "【修复】修复搜索外部曲库时同名不同歌手（如翻唱/其他艺人同名作品）被误判为「已入库·无损」的问题，同时严格区分 Live / Remix / 伴奏等版本"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.18",
            title = "详情页零闪屏切换、多库秒切缓存架构与渲染内存全面优化",
            highlights = listOf(
                "【新特性】二级详情页（歌手 / 专辑 / 歌单）状态彻底隔离，搭配 LRU + TTL 详情缓存、骨架屏加载与独立滚动状态，二次进入秒开且切换无残影",
                "【新特性】多媒体库切换升级为按库隔离目录快照 + 后台静默刷新（SWR）机制，自动取消在途旧请求与防竞态覆盖，音乐/有声书/播客切库顺滑无串台",
                "【优化】高频播放进度流精准下沉至播放页与迷你播放条，消除播放时全局页面无效重组；统一 Coil 图片降采样/缓存上限与全局共享 OkHttp 连接池，显著降低内存与线程占用",
                "【修复】修复从歌手列表进入专辑列表瞬间闪现上一列表内容、快速切换详情/榜单时旧请求回写覆盖，以及播放器释放时遗留回调与协程未清理的潜在泄漏问题"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.17",
            title = "榜单详情沉浸式改版、歌手页样式修复与首页精简去冗余",
            highlights = listOf(
                "【新特性】热门榜单详情页同步升级为毛玻璃封面背景 + 黑胶露边封套 + 曲库收录进度条 + 悬浮胶囊功能栏（播放全部 / 仅看已入库 / 存歌单）与无边框圆角榜单列表，并隐藏外层重复顶栏",
                "【优化】移除音乐发现页与有声书首页顶部的「本地已缓存 · 离线可播」卡片，首屏更清爽简洁（缓存查看与清理仍完整保留在设置页）",
                "【修复】修复歌手主页「最新专辑」横条被下方圆角浮起「音乐 / 专辑」栏遮挡裁切的样式问题，并优化专辑/有声书/榜单悬浮胶囊栏的居中对齐间距"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.16",
            title = "沉浸式歌手与专辑/有声书详情页、播放页直达歌手主页及歌词防误触",
            highlights = listOf(
                "【新特性】重构歌手主页为全宽写真头图 + 居中操作按钮 + 最新专辑入口 + 圆角浮起「音乐 / 专辑」分栏列表",
                "【新特性】统一升级音乐专辑、歌单与有声书/播客详情页为毛玻璃背景 + 黑胶露边封套 + 悬浮胶囊功能条 + 圆角曲目/分集列表，支持在专辑页与播放页点击歌手直达歌手主页",
                "【新特性】歌词页升级为滑动浮现居中定位线与「▶ 时间」显式跳转按钮，轻点歌词区任意位置顺畅返回唱片封面页",
                "【修复】修复歌词页单行全宽可点导致轻点返回或滑动浏览时极易误触跳转播放进度的问题"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.15",
            title = "播客标签与筛选栏样式修复、集数单位统一与订阅封面显示优化",
            highlights = listOf(
                "【新特性】播客与有声书卡片、列表及分页统计统一使用「集 / 档播客 / 部有声书」文案，播客顶部子分类筛选升级为统一圆角胶囊样式",
                "【修复】修复 Jellyfin 分号拼接流派（如「英语播客;podcast」）未拆分导致首页卡片与播客筛选标签多出「;podcast」后缀的问题",
                "【修复】修复播客页顶部筛选栏左侧「全部」标签被裁切偏移的问题，并修复订阅更新点播时迷你播放条封面缺失的问题"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.14",
            title = "有声书与播客三栏架构、播客倒序与台词徽章及顶栏极简刷新按钮",
            highlights = listOf(
                "【新特性】有声书库自动切换为「首页 / 播客 / 有声书」三栏布局（普通音乐库保持「发现 / 媒体库」不变）：首页聚合继续收听、最新更新与精选预览，播客栏按 Jellyfin Genres/Tags=podcast 自动聚合与子分类筛选，有声书栏专注长篇听书",
                "【新特性】播客专辑详情默认按最新一期倒序排列（「最新优先」），顶部展示子分类标签，带同步歌词的 AI 播客单集自动显示「台词」徽章，支持从三栏任意页面进入详情后原路返回",
                "【优化】移除首页顶部原有的状态卡片与订阅更新横幅，改为最上方标题栏一枚带在线/离线状态圆点的极简刷新按钮，点击即可一键刷新全库与订阅状态，首屏更清爽",
                "【修复】修复有声书库此前底部「发现」与「媒体库」内容重复、从不同入口打开有声书详情后返回未留在原标签页，以及顶部双卡片占用过高首屏空间的问题"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.13",
            title = "轻量化本地缓存与离线播放、首页状态与总体刷新栏、设置缓存管理及有声书订阅提醒",
            highlights = listOf(
                "【新特性】支持轻量化元数据与歌词本地缓存 + Media3 边听边存音频缓存：连不上 Jellyfin 时自动进入离线缓存模式，已完整缓存的曲目与歌词可直接本地离线播放",
                "【新特性】音乐首页与有声书首页顶部新增实时状态栏与总体「刷新 / 重连」按钮，直观展示在线/同步/离线状态、本地可播曲目数与最近同步时间，一键全局刷新",
                "【新特性】设置页新增「本地音频与元数据缓存」管理卡片：支持查看空间占用、切换缓存上限（512MB~5GB）、逐首查看/播放/删除已缓存曲目以及一键清理缓存",
                "【新特性】新增有声书专辑订阅与更新提醒（仅配置 music-bridge 时显示）：支持专辑订阅、启动与切回前台自动拉取更新、未读角标与更新列表一键点播并同步已读",
                "【修复】修复网络临时中断或 Jellyfin 暂不可达时首页列表空白且无法播放已听曲目的问题，离线切歌自动跳过未缓存曲目并保留离线歌词显示"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.12",
            title = "补全审核与任务操作全适配、防重复提交拦截与多项界面样式修复",
            highlights = listOf(
                "【新特性】补全入库进度页全面接入审核与任务操作接口：支持元数据待审核「确认入库 / 编辑元数据并入库（含服务端识别建议一键填入）/ 取消」、重名冲突「替换旧歌 / 改名保留两首 / 取消」、进行中任务「取消」与失败/已取消任务「重试」，审核入库后继续自动切换试听曲目为无损",
                "【新特性】移除多余的直接按关键词提交入口，新增多层防重复提交拦截（请求锁、在途/待审核/已入库任务检测及曲库预匹配），防止同一歌曲重复排队",
                "【修复】修复全屏歌曲播放页点「喜欢」与「加歌单」时提示条未显示、需退出播放页才弹出，以及按钮状态与歌单计数更新不即时的问题",
                "【修复】修复播放队列循环按钮、左侧抽屉及搜索标签的双层边框样式问题，以及补全进度页「异常」筛选标签折行显示问题"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.11",
            title = "音乐搜索接入外部曲库补全、红心收藏同步修复与多项样式优化",
            highlights = listOf(
                "【新特性】音乐搜索接入外部曲库检索与一键补全（严格区分开源）：仅在配置自建扩展服务时显示，Jellyfin 曲库未搜到时自动展示外部搜索结果与平台来源徽章，支持试听、一键「补全」及关键词直提入库",
                "【修复】修复「我喜欢的」红心收藏写入与同步至 Jellyfin 异常的问题：优先调用标准收藏接口、补充纯 Audio 递归查询、防止旧状态倒置或并发覆盖，并展示真实同步报错",
                "【修复】修复底部导航栏双重安全区留白过高、播放条队列角标遮挡图标，以及发现页「热门榜单」副标题重复与「已收录」文本截断的样式问题"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.10",
            title = "经典左侧抽屉交互、播放条队列弹窗、试听补全自动切无损与搜索插播逻辑",
            highlights = listOf(
                "【新特性】试听榜单歌曲时点击「补全」，后台入库完成后自动定位无损音源并无缝切换续播，同步替换队列里的试听项",
                "【新特性】搜索单曲点击播放升级为主流播放器逻辑：不再清空原播放列表，改为插入当前歌曲后立即播放（已在队列则直接跳转）；加入队列升级为「下一首播放」",
                "【新特性】底部迷你播放条精简清爽：移除多余全屏与语音按钮（点播放条直接进全屏），新增右侧「播放列表」按钮一键弹出当前队列面板",
                "【新特性】采用经典安卓左侧滑出抽屉（左边缘滑出或点左上角菜单打开），收纳定时关闭/倍速、媒体库切换、补全进度、日夜模式与应用设置；AI 助手移至右上角快捷入口",
                "【修复】修复榜单曲目补全完成显示「无损」但服务端暂未返回曲目 ID 时点击播放误报未入库的问题"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.9",
            title = "可选榜单扩展服务（music-bridge）、独立补全进度页与发现页重排",
            highlights = listOf(
                "【新特性】设置页新增可选「榜单扩展服务 (music-bridge)」配置（未配置时完全隐藏），支持可选 Bearer Token 鉴权、?refresh=1 强制刷新、连通验证与加密配置备份同步",
                "【新特性】全新榜单详情页支持已入库 Jellyfin 无损直连、代理试听、「仅看已入库」筛选、一键「补全」入库与一键同步为 Jellyfin 歌单",
                "【新特性】新增独立「补全入库进度」中心页面，支持 6 阶段流水线进度条（排队→下载→打标→归档→扫描→入库）、状态筛选、一键刷新、失败重试、重启持久追踪及入库后一键无损播放",
                "【新特性】优化音乐发现页内容排布：将「热门榜单」与「今日推荐单曲」置顶展示，「最近播放 · 续播」下移至歌单板块下方",
                "【修复】修复榜单试听代理流在播放上报、收藏/加歌单及冷启动会话恢复时误走 Jellyfin 接口导致异常的问题",
                "【修复】修复修改榜单服务地址时未自动清空旧 Token，以及补全中间态与跨页轮询同步问题"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.8",
            title = "启动自动检查更新、内置更新详情选择与首页一次性更新日志",
            highlights = listOf(
                "【新特性】每次启动应用自动静默检查 GitHub Releases 新版本，检测到新版本时在首页弹出提醒，支持「稍后再说」或「忽略此版本」",
                "【新特性】应用内新增「更新详情与架构包选择」弹窗，可直接查看完整更新说明、切换本机推荐架构包、复制直链并通过系统浏览器零权限下载",
                "【新特性】首页新增一次性「本版更新与修复」弹窗，新版本首次打开自动展示新特性与 Bug 修复清单，看过一次后自动记住不再重复打扰",
                "【修复】修复启动自动检查更新在离线或限流状态下产生多余报错横幅或弹窗干扰的问题"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.7",
            title = "退出自动恢复页面、媒体库与播放队列状态",
            highlights = listOf(
                "【新特性】重启自动恢复上次停留的页面、媒体库分栏（专辑/歌手/歌单/喜欢）及所选 Jellyfin 媒体库（音乐/有声书/影视）",
                "【新特性】持久化保存每个媒体库各自的播放队列、当前曲目、精确播放进度、播放模式、倍速与有声书分页窗口，再次打开暂停还原，点击播放即无缝续播",
                "【新特性】支持播放中每 5 秒本地进度落盘、切后台与退出即时落盘，暂停态还原后也支持直接拖动进度条",
                "【修复】修复冷启动时自动加载媒体库早于会话恢复导致有声书库被重置为默认音乐库的竞态问题",
                "【修复】修复音乐模式与视频模式来回切换时丢失音乐播放进度快照的问题"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.6",
            title = "独立媒体库队列、歌单权限分区与喜欢持久化彻底修复",
            highlights = listOf(
                "【新特性】音乐库与有声书库播放队列独立隔离：切换媒体库自动暂停播放并保存当前队列与进度，切回后保持暂停等待手动续播",
                "【新特性】搜索页移除跨库切换栏与混排逻辑，严格按当前所选媒体库范围精准检索",
                "【新特性】新建歌单支持选择「私有歌单 / 共享歌单」权限与可选歌单简介",
                "【新特性】「我的歌单」与「共享歌单」在发现页、媒体库与加入歌单弹窗分区展示，对只读共享歌单自动禁用删除并给出明确权限提示",
                "【修复】彻底修复「喜欢歌曲」在搜索页、重启与服务端同步后无法持久化的问题（同步刷新搜索/有声书状态、严格服务端回读校验、未确认前防误删合并与账号键平滑迁移）"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.5",
            title = "个性化渐变视觉微调、服务登录体验统一与内置更新源",
            highlights = listOf(
                "【新特性】外观设置新增「个性化视觉微调」：支持纯色 / 线性渐变 / 氛围光晕 / 极光双辉背景、主色调（自动保底对比度）、圆角、描边与卡片通透度安全调节及实时预览",
                "【新特性】内置默认 GitHub Releases 更新仓库地址（CI 构建自动同步当前仓库），开箱即可一键检查新版本",
                "【新特性】Jellyfin、OpenList/WebDAV 与 AI 服务配置统一支持验证成功自动关闭弹窗、一键清空 Token/Key 与加载状态提示",
                "【修复】修复 Jellyfin 账号密码登录成功后误显示红色「连接异常」且未自动退出配置弹窗的问题",
                "【修复】修复修改用户名/密码/服务地址时未自动清空旧 AccessToken 导致仍复用旧账号登录的问题（三类服务同步统一保护）"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.4",
            title = "两段式搜索、有声书选集与统一图文详情页",
            highlights = listOf(
                "【新特性】全局搜索升级为两段式中转体验：输入先出高亮联想词确认，支持按 Jellyfin 媒体库区分普通音乐与有声书",
                "【新特性】全新极简有声书详情页：自适应 50/100 集分段选集、正倒序切换、书内搜集与正序静默续载队列",
                "【新特性】移除「全部曲目」分栏，有声书媒体库主页与列表页精简为纯专辑视图",
                "【新特性】专辑、歌单、歌手详情页统一为顶部图文封面信息卡 + 下方歌曲列表布局",
                "【修复】修复 4000+ 集有声书翻页断层、文件夹剧目搜索直播无法续播队列及倒序点击播放顺序异常问题"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.3",
            title = "NeonAuraPlay 品牌焕新、全局主题与收藏持久化",
            highlights = listOf(
                "正式启用 NeonAuraPlay 品牌名称与全新自适应应用图标，内部版本与 GitHub Releases 统一对齐 v1.0.3",
                "全局明暗主题与样式包全面覆盖观影/K歌大厅、全屏视频播放器控制栏、音轨与选集抽屉",
                "修复 Jellyfin「我喜欢」重启丢失问题：支持多版本收藏接口校验与本地持久化待同步队列",
                "支持横屏 TV 感多列大海报、可收起侧边栏、独立聚合搜索页及 Android 实况/灵动岛歌词适配"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.2",
            title = "合规规范与版本管理更新",
            highlights = listOf(
                "设置页新增版本管理模块：支持查看完整构建/ABI 架构信息、GitHub Releases 在线检查更新与诊断信息一键复制",
                "设置页新增开源项目与许可清单：完整列举所有已集成开源组件、版本号、版权声明与许可协议全文",
                "新增多架构 GitHub Actions 自动发版流水线（Universal / arm64-v8a / armeabi-v7a / x86_64 / AAB）"
            )
        ),
        AppReleaseEntry(
            versionName = "v1.0.1",
            title = "沉浸毛玻璃全屏播放器与双模式统一架构",
            highlights = listOf(
                "全屏音乐播放页重构为专辑色调沉浸毛玻璃交互，统一当前播放队列、定时与倍速、加入歌单三大抽屉",
                "接入 Android Media3 MediaSession 系统媒体中心通知与后台播放保活，支持单任务定时播停计划",
                "新增 AES-256-GCM 应用专属加密配置导出与导入，支持多设备安全迁移服务配置"
            )
        )
    )
}

/**
 * Complete inventory of third-party open-source projects actively compiled into this application
 * (mirrors enabled dependencies in `app/build.gradle.kts` & `gradle/libs.versions.toml`).
 */
object OpenSourceLicenseCatalog {
    val projects: List<OpenSourceProjectInfo> = listOf(
        OpenSourceProjectInfo(
            id = "jetpack-compose",
            name = "Jetpack Compose & Material 3",
            artifact = "androidx.compose:compose-bom",
            version = "2024.09.00",
            author = "The Android Open Source Project (Google)",
            licenseType = OpenSourceLicenseType.APACHE_2_0,
            purpose = "现代声明式 UI 框架、Material Design 3 组件库、动画系统与矢量图标集",
            websiteUrl = "https://developer.android.com/jetpack/compose",
            copyrightNotice = "Copyright (C) The Android Open Source Project"
        ),
        OpenSourceProjectInfo(
            id = "androidx-media3",
            name = "AndroidX Media3 (ExoPlayer & MediaSession)",
            artifact = "androidx.media3:media3-exoplayer / ui / common / session",
            version = "1.5.1",
            author = "The Android Open Source Project (Google)",
            licenseType = OpenSourceLicenseType.APACHE_2_0,
            purpose = "音视频播放引擎、多音轨/原伴唱切换、倍速播放与系统媒体中心后台保活控制",
            websiteUrl = "https://github.com/androidx/media",
            copyrightNotice = "Copyright (C) The Android Open Source Project"
        ),
        OpenSourceProjectInfo(
            id = "jellyfin-media3-ffmpeg",
            name = "Jellyfin Media3 FFmpeg Decoder",
            artifact = "org.jellyfin.media3:media3-ffmpeg-decoder",
            version = "1.5.0+1",
            author = "Jellyfin Contributors & FFmpeg Developers",
            licenseType = OpenSourceLicenseType.GPL_3_0_LGPL_2_1,
            purpose = "基于 FFmpeg 的软解音频扩展，支持 FLAC、ALAC、Vorbis、Opus、AC-3、DTS 等无损与多声道格式",
            websiteUrl = "https://github.com/jellyfin/jellyfin-androidx-media",
            copyrightNotice = "Copyright (C) Jellyfin Contributors & FFmpeg Project"
        ),
        OpenSourceProjectInfo(
            id = "kotlin-stdlib",
            name = "Kotlin & Compose Compiler Plugin",
            artifact = "org.jetbrains.kotlin",
            version = "2.4.21",
            author = "JetBrains s.r.o. and Kotlin Contributors",
            licenseType = OpenSourceLicenseType.APACHE_2_0,
            purpose = "应用主体开发语言、标准库与 Jetpack Compose 编译器插件",
            websiteUrl = "https://kotlinlang.org",
            copyrightNotice = "Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors"
        ),
        OpenSourceProjectInfo(
            id = "kotlinx-coroutines",
            name = "Kotlinx Coroutines",
            artifact = "org.jetbrains.kotlinx:kotlinx-coroutines-android / core",
            version = "1.10.2",
            author = "JetBrains s.r.o.",
            licenseType = OpenSourceLicenseType.APACHE_2_0,
            purpose = "结构化异步并发、StateFlow 状态流与后台网络/下载/定时任务调度",
            websiteUrl = "https://github.com/Kotlin/kotlinx.coroutines",
            copyrightNotice = "Copyright 2016-2026 JetBrains s.r.o."
        ),
        OpenSourceProjectInfo(
            id = "androidx-room",
            name = "AndroidX Room Persistence Library",
            artifact = "androidx.room:room-runtime / room-ktx / room-compiler",
            version = "2.7.0",
            author = "The Android Open Source Project (Google)",
            licenseType = OpenSourceLicenseType.APACHE_2_0,
            purpose = "本地 SQLite 持久化数据库，存储媒体源、排麦队列、本地缓存索引与常唱歌单",
            websiteUrl = "https://developer.android.com/training/data-storage/room",
            copyrightNotice = "Copyright (C) The Android Open Source Project"
        ),
        OpenSourceProjectInfo(
            id = "androidx-datastore",
            name = "AndroidX DataStore Preferences",
            artifact = "androidx.datastore:datastore-preferences",
            version = "1.1.7",
            author = "The Android Open Source Project (Google)",
            licenseType = OpenSourceLicenseType.APACHE_2_0,
            purpose = "协程安全键值持久化存储，用于保存主题外观、定时计划、服务配置与更新仓库设置",
            websiteUrl = "https://developer.android.com/topic/libraries/architecture/datastore",
            copyrightNotice = "Copyright (C) The Android Open Source Project"
        ),
        OpenSourceProjectInfo(
            id = "androidx-core-lifecycle",
            name = "AndroidX Core KTX, Activity & Lifecycle",
            artifact = "androidx.core / activity-compose / lifecycle-viewmodel-compose",
            version = "1.18.0 / 1.10.1 / 2.8.7",
            author = "The Android Open Source Project (Google)",
            licenseType = OpenSourceLicenseType.APACHE_2_0,
            purpose = "Edge-to-Edge 沉浸式适配、生命周期感知状态订阅、ViewModel 架构与系统返回手势拦截",
            websiteUrl = "https://developer.android.com/jetpack/androidx",
            copyrightNotice = "Copyright (C) The Android Open Source Project"
        ),
        OpenSourceProjectInfo(
            id = "okhttp",
            name = "OkHttp",
            artifact = "com.squareup.okhttp3:okhttp",
            version = "4.10.0",
            author = "Square, Inc.",
            licenseType = OpenSourceLicenseType.APACHE_2_0,
            purpose = "HTTP/HTTPS 网络通信客户端，驱动 Jellyfin、OpenList/WebDAV、AI 接口、歌词检索与版本检查",
            websiteUrl = "https://square.github.io/okhttp/",
            copyrightNotice = "Copyright 2019 Square, Inc."
        ),
        OpenSourceProjectInfo(
            id = "coil-compose",
            name = "Coil (Coroutine Image Loader)",
            artifact = "io.coil-kt:coil-compose",
            version = "2.7.0",
            author = "Coil Contributors",
            licenseType = OpenSourceLicenseType.APACHE_2_0,
            purpose = "专辑封面、歌手海报与歌单缩略图的异步加载、内存/磁盘缓存及主色取样",
            websiteUrl = "https://coil-kt.github.io/coil/",
            copyrightNotice = "Copyright 2024 Coil Contributors"
        ),
        OpenSourceProjectInfo(
            id = "zxing-core",
            name = "ZXing (Zebra Crossing) Core",
            artifact = "com.google.zxing:core",
            version = "3.5.3",
            author = "ZXing Authors",
            licenseType = OpenSourceLicenseType.APACHE_2_0,
            purpose = "纯本地二维码矩阵编码，用于生成家庭 KTV 局域网手机扫码点歌二维码",
            websiteUrl = "https://github.com/zxing/zxing",
            copyrightNotice = "Copyright (C) ZXing Authors"
        ),
        OpenSourceProjectInfo(
            id = "material-icons-extended",
            name = "AndroidX Material Icons Extended",
            artifact = "androidx.compose.material:material-icons-extended",
            version = "Compose BOM 2024.09.00",
            author = "Google Material Design Authors",
            licenseType = OpenSourceLicenseType.APACHE_2_0,
            purpose = "播放控制、设置分类、音频波形、歌单与主题切换等矢量图标资源",
            websiteUrl = "https://fonts.google.com/icons",
            copyrightNotice = "Copyright (C) Google LLC"
        )
    )

    fun countByLicense(): Map<OpenSourceLicenseType, Int> =
        projects.groupingBy { it.licenseType }.eachCount()

    fun formatCompactSummary(): String {
        val counts = countByLicense()
        val apache = counts[OpenSourceLicenseType.APACHE_2_0] ?: 0
        val gpl = counts[OpenSourceLicenseType.GPL_3_0_LGPL_2_1] ?: 0
        return "共收录 ${projects.size} 个开源组件（Apache 2.0: $apache 个，GPLv3/LGPLv2.1+: $gpl 个）"
    }
}
