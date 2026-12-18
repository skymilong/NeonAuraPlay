# NeonAuraPlay

**NeonAuraPlay** 是一款面向 Android 手机、平板与 TV 盒子的原生 **音乐 + 视频** 一体化影音播放工具（基于 Kotlin 与 Jetpack Compose），支持接入自托管媒体服务与本地文件，并在视频首页一键无缝切换 **观影模式** 与 **K 歌模式**。

---

## 界面预览

| 音乐发现与每日推荐 | 媒体库与歌手网格 | 全屏黑胶沉浸播放 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/music-discover.jpg" width="230" alt="音乐发现页" /> | <img src="docs/screenshots/music-library.jpg" width="230" alt="媒体库网格" /> | <img src="docs/screenshots/music-player-portrait.jpg" width="230" alt="全屏黑胶播放" /> |

| AI 智能影音管家 | 多主题样式包与模式切换 |
| :---: | :---: |
| <img src="docs/screenshots/ai-assistant.jpg" width="230" alt="AI 智能影音管家" /> | <img src="docs/screenshots/settings-themes.jpg" width="230" alt="主题与样式包" /> |

<p align="center">
  <img src="docs/screenshots/music-player-landscape.jpg" width="760" alt="横屏全屏双栏沉浸播放" />
  <br />
  <sub>横屏双栏沉浸播放：黑胶转盘 + 滚动同步歌词 + 全面屏无边框氛围光晕</sub>
</p>

---

## 核心特性

### 1. 纯净音乐与有声书模式（Jellyfin）
- **多媒体库与独立搜索页**：自由切换 Jellyfin 音乐库与有声书库；内置类似 QQ 音乐的独立全屏搜索页，支持持久化搜索历史、综合/曲目/歌手/专辑/歌单分类筛选以及网格/列表一键切换。
- **全面屏沉浸播放页**：真正 Edge-to-Edge 铺满异形屏与刘海挖孔区域，根据专辑封面提取柔和氛围色，支持旋转黑胶转盘、滚动同步歌词、音轨/码率标签与横屏双栏自适应布局。
- **后台播放与灵动岛/状态栏歌词**：集成 Android Media3 `MediaSessionService` 后台保活与锁屏控制；支持 Android 16 原生 Live Updates 实况通知胶囊以及 ColorOS 流体云 / HyperOS 超级岛 / OriginOS 原子岛 / Flyme 状态栏同步歌词（均可在设置中按需开关）。

### 2. 全源视频观影模式（Jellyfin / OpenList / 本地视频）
- **三源统一片库与 TV 海报墙**：
  - **Jellyfin 影视**：电影与剧集海报墙、季/集详情抽屉与断点续播。
  - **OpenList / WebDAV**：目录浏览、全局秒搜，支持多列 16:9 卡片墙与列表自由切换，默认流式秒播并可手动离线缓存。
  - **本地视频**：基于 Android 系统安全文件选择器（SAF）导入单个视频或整目录，**零存储权限**。
- **统一深色影院播控与电视级横屏体验**：
  - 独立暗色影院 HUD，不受日间主题影响；支持 0.5x–2.0x 倍速、跨源自动断点续播、亮度/音量/进度手势、锁屏防误触、多音轨/外挂字幕切换与画面比例缩放。
  - 横屏 / 平板 / TV 左侧导航栏支持三态一键切换（**展开 → 极简图标栏 → 隐藏收起**），最大化展示多列大海报内容区。

### 3. 首页一键无缝切换 K 歌子模式
- **不断流切换**：在视频首页顶栏或侧边栏随时一键切换「观影 / K歌」，播放进度与当前片源不中断，播放器内保持纯净观影控件。
- **包厢级 K 歌能力**：支持实时原伴唱切换（多音轨 / 左右声道人声抑制）、离线缓存防卡顿、公平轮唱排麦队列、个人常唱歌单管理，以及内置 HTTP 服务的 **局域网手机扫码点歌**。

### 4. 内置 AI 助手与自定义主题样式包
- **统一能力注册表**：接入自定义 OpenAI / Gemini 兼容接口，支持自然语言语音或文字控制播控、搜片点歌、音视频解码体检与运行日志分析。
- **AI 主题样式设计与导入**：内置日间/夜间/跟随系统模式及多套精选主题，支持 JSON 样式包导入/导出；可直接让 AI 读取当前样式色值与圆角，按描述生成并一键导入应用新主题。
- **加密配置迁移与版本管理**：支持口令加密导出/导入完整服务配置与主题设置；设置页内置运行架构查看、开源许可声明与 GitHub Releases 更新检查。

---

## 技术栈

| 模块 | 技术选型 |
| :--- | :--- |
| 语言与界面 | Kotlin, Jetpack Compose, Material Design 3 |
| 音视频引擎 | AndroidX Media3 (ExoPlayer, UI, MediaSession) + Jellyfin FFmpeg Audio Decoder |
| 数据持久化 | Room Database, Jetpack DataStore Preferences |
| 网络与图片 | OkHttp 4, Coil Compose |
| 局域网与工具 | 内置轻量化 LAN Web 服务, ZXing 二维码生成 |
| 测试 | JUnit 4, Robolectric, Compose UI Test |

---

## 目录结构

```text
app/src/main/java/com/example/
├── MainActivity.kt              # 主框架、自适应顶栏/侧边栏导航与全局弹窗调度
├── ai/                          # 统一 AI 能力注册表、快捷指令匹配、语音打断与接口客户端
├── data/
│   ├── local/                   # Room 数据库（缓存、排麦队列、观看进度、本地视频等）
│   ├── model/                   # 核心数据模型、文件与容器格式解析器
│   ├── network/                 # Jellyfin / OpenList WebDAV / GitHub Release 客户端
│   ├── repo/                    # 数据仓库与离线下载缓存管理
│   ├── settings/                # DataStore 设置存储、加密配置备份与开源许可目录
│   └── subtitle/                # LRC / SRT / VTT / ASS 字幕解析与搜索挂载引擎
├── diagnostics/                 # 分级实时运行日志
├── lan/                         # 局域网扫码点歌 Web 服务与二维码生成
├── player/                      # Media3 播放控制器、人声声道处理器与前台播放服务
├── ui/
│   ├── components/              # 全屏音乐/视频舞台、手势层、毛玻璃面板与快捷弹窗
│   ├── screens/                 # 音乐发现/媒体库、视频中心、K歌点歌台、AI 助手与设置页
│   └── theme/                   # Material 3 主题、动态样式包解析与局部覆写引擎
└── viewmodel/                   # 全局状态管理与 AI 能力注册
```

---

## 本地构建与测试

### 环境要求
- JDK 21
- Android SDK（`compileSdk 36`，`minSdk 24`）

### 常用命令

```bash
# 运行全部 JVM 与 Robolectric 单元测试
./gradlew :app:testDebugUnitTest

# 构建 Debug APK
./gradlew :app:assembleDebug

# 构建多架构 Release APK（universal / arm64-v8a / armeabi-v7a / x86_64）
./gradlew :app:assembleRelease -PciSplitAbis=true
```

### GitHub Actions 自动发版
仓库已内置 `.github/workflows/android-release.yml`：推送 `v*` 标签或手动触发 workflow 后，会自动执行单元测试并打包多架构 APK、AAB 与 `SHA256SUMS.txt` 发布到 GitHub Releases。如需后续版本覆盖升级，建议在仓库 Secrets 中配置：
- `ANDROID_KEYSTORE_BASE64`
- `STORE_PASSWORD`
- `KEY_PASSWORD`

---

## 权限说明

- **零存储权限**：本地视频、字幕文件与 JSON 样式包导入均通过 Android 系统 SAF 文件选择器完成，不申请 `READ_EXTERNAL_STORAGE` 或 `READ_MEDIA_*` 权限。
- **网络与局域网**（`INTERNET` / `ACCESS_NETWORK_STATE` / `ACCESS_WIFI_STATE`）：用于连接自托管 Jellyfin / OpenList 服务及局域网扫码点歌。
- **后台播放与灵动岛实况通知**（`FOREGROUND_SERVICE_MEDIA_PLAYBACK` / `POST_NOTIFICATIONS` / `POST_PROMOTED_NOTIFICATIONS` / `WAKE_LOCK`）：用于锁屏后台音频播放、Android 16 实况通知胶囊与状态栏歌词推送。
- **麦克风**（`RECORD_AUDIO`，按需动态申请）：仅在使用语音助手时请求。

---

## 开源致谢

本项目集成并感谢以下开源项目（完整版本号、版权声明与协议全文可在应用内 **设置 → 开源项目与许可声明** 中查阅）：
- **AndroidX / Jetpack Compose / Room / DataStore / Media3**（Apache License 2.0）
- **OkHttp / Coil / ZXing**（Apache License 2.0）
- **Jellyfin Media3 FFmpeg Decoder & FFmpeg**（GNU GPL v3.0 / LGPL v2.1+）
