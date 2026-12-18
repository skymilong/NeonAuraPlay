package com.example.viewmodel

import com.example.ai.AiToolAction
import com.example.ai.AppCapability
import com.example.ai.AppCapabilityRegistry
import com.example.ai.CapabilityDomain
import com.example.data.model.AppMode
import com.example.data.model.MusicPlaybackSchedule
import com.example.data.model.VideoSourceTab
import com.example.data.model.VideoSubMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Registers all application capabilities into the unified [AppCapabilityRegistry].
 *
 * Adding any new feature as an [AppCapability] here immediately makes it:
 * - Discoverable in the AI System Prompt (auto-generated catalog)
 * - Observable in live AI state & `inspect_app_state` (via `stateContributor`)
 * - Executable through the unified `dispatch` pipeline (shared by AI Agent & UI)
 */
internal fun KtvViewModel.registerAllAppCapabilities(registry: AppCapabilityRegistry) {
    fun legacy(
        id: String,
        domain: CapabilityDomain,
        paramsHint: String,
        description: String,
        applicableModes: Set<AppMode> = setOf(AppMode.MUSIC, AppMode.VIDEO),
        isReadOnly: Boolean = false,
        readOnlySubActions: Set<String> = emptySet(),
        stateContributor: (() -> String?)? = null
    ) = AppCapability(
        id = id,
        domain = domain,
        paramsHint = paramsHint,
        description = description,
        applicableModes = applicableModes,
        isReadOnly = isReadOnly,
        readOnlySubActions = readOnlySubActions,
        stateContributor = stateContributor,
        execute = { args -> executeLegacyAiAction(AiToolAction(id, args)) }
    )

    registry.registerAll(
        // ================= 一、连接实测、诊断与日志 =================
        legacy(
            id = "inspect_app_state",
            domain = CapabilityDomain.DIAGNOSTICS,
            paramsHint = "{}",
            description = "获取当前模式、外观/样式包、Jellyfin/OpenList/AI 配置、定时任务、倍速、媒体库、队列、缓存与播放器完整实时快照",
            isReadOnly = true
        ),
        legacy(
            id = "read_runtime_logs",
            domain = CapabilityDomain.DIAGNOSTICS,
            paramsHint = """{"category": "ALL|PLAYER|AUDIO|NETWORK|CACHE|QUEUE|UI|AI|ERROR", "limit": 50, "clear": false}""",
            description = "查看实时运行日志（clear=true 可清空日志）",
            isReadOnly = true
        ),
        legacy(
            id = "test_jellyfin_connection",
            domain = CapabilityDomain.DIAGNOSTICS,
            paramsHint = """{"server_url": "(可选)", "username": "(可选)", "password": "(可选)", "api_key": "(可选)"}""",
            description = "直接底层实测 Jellyfin 鉴权与媒体库读取，返回精确 HTTP 状态与诊断日志；传参时顺便保存",
            isReadOnly = true
        ),
        legacy(
            id = "test_openlist_connection",
            domain = CapabilityDomain.DIAGNOSTICS,
            paramsHint = """{"server_id": 1, "url": "(可选)"}""",
            description = "直接底层实测 OpenList / WebDAV 连通性与条目数（默认测当前启用源）",
            isReadOnly = true
        ),
        legacy(
            id = "test_ai_connection",
            domain = CapabilityDomain.DIAGNOSTICS,
            paramsHint = "{}",
            description = "直接实测当前 AI 服务端点连通性",
            isReadOnly = true
        ),
        legacy(
            id = "diagnose_audio_video",
            domain = CapabilityDomain.DIAGNOSTICS,
            paramsHint = "{}",
            description = "检测 ExoPlayer 音视频轨编码支持度、媒体音量与声道状态",
            isReadOnly = true
        ),
        legacy(
            id = "fix_audio_playback",
            domain = CapabilityDomain.DIAGNOSTICS,
            paramsHint = """{"action": "restore_normal_audio|mute|stereo|left_channel|right_channel|reload_current|repeat_one_on|repeat_one_off|resize_fit|resize_zoom|resize_fill"}""",
            description = "底层修复音量/声道/重载/画面比例"
        ),

        // ================= 二、模式、外观样式与全局设置 =================
        legacy(
            id = "switch_mode",
            domain = CapabilityDomain.SETTINGS,
            paramsHint = """{"mode": "MUSIC|VIDEO|KTV"}""",
            description = "底层切换音乐模式 / 视频模式（传 KTV 会进入视频模式并切到 K 歌子模式）"
        ),
        legacy(
            id = "configure_app_settings",
            domain = CapabilityDomain.SETTINGS,
            paramsHint = """{"appearance": "LIGHT|DARK|SYSTEM|TOGGLE", "style_pack": "包ID或名称", "ui_scale": 0.92, "hd_force_mode": false, "subtitle_font_size": 24, "tts_enabled": true, "fast_path_enabled": true, "wake_guard_enabled": true, "continuous_standby": false, "wake_word": "星幕"}""",
            description = "直接修改日夜间主题、样式包、UI缩放、HD分屏、字幕字号与 AI 语音开关"
        ),
        AppCapability(
            id = "manage_style_packs",
            domain = CapabilityDomain.SETTINGS,
            paramsHint = """{"action": "list|inspect|create_or_import|tweak_current|apply|delete|reset_default", "pack_id": "(可选)", "pack_json": "(可选完整JSON)", "name": "(新主题名)", "description": "(简介)", "light": {"background":"#FBF9F6","surface":"#FFFFFF","accent":"#C96442"}, "dark": {"background":"#171513","surface":"#211E1B","accent":"#E08A68"}, "shapes": {"cardCornerDp":16,"buttonCornerDp":12,"inputCornerDp":24,"dialogCornerDp":22,"borderWidthDp":1.0}, "apply": true}""",
            description = "查看/导出当前样式包完整色值与圆角配置、由 AI 生成并直接导入新主题样式包、微调优化当前样式包的日/夜配色与圆角、切换或删除自定义样式包",
            readOnlySubActions = setOf("list", "inspect"),
            stateContributor = {
                val s = settings.value
                val custom = com.example.ui.theme.StylePackManager.parseCustomPacksList(s.customStylePacksJson)
                val all = com.example.ui.theme.StylePackManager.allAvailablePacks(custom)
                val active = all.firstOrNull { it.id == s.activeStylePackId }
                    ?: com.example.ui.theme.StylePackManager.builtInPacks.first()
                "外观=${s.themeAppearanceMode.label}, 当前样式包=${active.name}(id=${active.id}, 自定义${custom.size}个, 卡片圆角=${active.shapes.cardCornerDp.toInt()}dp, 按钮圆角=${active.shapes.buttonCornerDp.toInt()}dp)"
            },
            execute = { args ->
                val action = args.optString("action", "list").trim().lowercase()
                val applyImmediately = args.optBoolean("apply", true)
                val s = settings.value
                val customPacks = com.example.ui.theme.StylePackManager.parseCustomPacksList(s.customStylePacksJson)
                val allPacks = com.example.ui.theme.StylePackManager.allAvailablePacks(customPacks)
                val activePack = allPacks.firstOrNull { it.id == s.activeStylePackId }
                    ?: com.example.ui.theme.StylePackManager.builtInPacks.first()

                fun findPack(query: String): com.example.ui.theme.KtvStylePack? {
                    if (query.isBlank()) return null
                    return allPacks.firstOrNull { it.id.equals(query, ignoreCase = true) }
                        ?: allPacks.firstOrNull { it.name.equals(query, ignoreCase = true) }
                        ?: allPacks.firstOrNull { it.name.contains(query, ignoreCase = true) || it.id.contains(query, ignoreCase = true) }
                }

                when (action) {
                    "list" -> {
                        val summary = allPacks.joinToString("\n") { p ->
                            val mark = if (p.id == activePack.id) " [当前启用]" else ""
                            val tag = if (p.isBuiltIn) "内置" else "自定义"
                            "- ${p.name} (id=${p.id}, $tag)$mark：${p.description.ifBlank { "无简介" }}"
                        }
                        "当前共 ${allPacks.size} 个样式包（外观模式=${s.themeAppearanceMode.label}）：\n$summary"
                    }

                    "inspect", "export", "get" -> {
                        val targetKey = args.optString("pack_id", args.optString("name", "")).trim()
                        val target = findPack(targetKey) ?: activePack
                        val json = com.example.ui.theme.StylePackManager.exportPackJson(target)
                        "样式包「${target.name}」(id=${target.id}, ${if (target.isBuiltIn) "内置" else "自定义"}) 当前完整配置如下（可直接局部覆写 light/dark 任意色值与 shapes 圆角）：\n$json"
                    }

                    "create_or_import", "import", "create", "generate" -> {
                        val rawJson = args.optString("pack_json", args.optString("json", "")).trim()
                        if (rawJson.isNotEmpty()) {
                            val imported = importStylePackJsonSuspend(rawJson, activateImmediately = applyImmediately)
                            imported.fold(
                                onSuccess = { pack ->
                                    val appliedText = if (applyImmediately) "并已立即生效" else "（未立即切换）"
                                    "已成功导入样式包「${pack.name}」(id=${pack.id})$appliedText。卡片圆角=${pack.shapes.cardCornerDp.toInt()}dp，按钮圆角=${pack.shapes.buttonCornerDp.toInt()}dp。"
                                },
                                onFailure = { err ->
                                    "导入样式包失败：${err.message ?: "JSON 格式错误"}。请检查字段格式（#RRGGBB 色值与必填 name）后重试。"
                                }
                            )
                        } else {
                            val baseKey = args.optString("base_pack_id", args.optString("pack_id", "")).trim()
                            val basePack = findPack(baseKey) ?: activePack
                            val built = com.example.ui.theme.StylePackManager.mergeStylePackPatch(
                                base = basePack,
                                patch = args,
                                preferKeepCustomId = false
                            )
                            built.fold(
                                onSuccess = { pack ->
                                    persistImportedStylePack(pack, activateImmediately = applyImmediately)
                                    val appliedText = if (applyImmediately) "并已立即生效" else "（已保存到样式库）"
                                    "已基于「${basePack.name}」生成并导入新样式包「${pack.name}」(id=${pack.id})$appliedText。"
                                },
                                onFailure = { err ->
                                    "生成样式包失败：${err.message ?: "参数不合法"}。请提供合法的 #RRGGBB 色值或 shapes 圆角。"
                                }
                            )
                        }
                    }

                    "tweak_current", "tweak", "optimize", "adjust", "patch" -> {
                        val baseKey = args.optString("pack_id", "").trim()
                        val targetPack = findPack(baseKey) ?: activePack
                        val patched = com.example.ui.theme.StylePackManager.mergeStylePackPatch(
                            base = targetPack,
                            patch = args,
                            preferKeepCustomId = true
                        )
                        patched.fold(
                            onSuccess = { pack ->
                                persistImportedStylePack(pack, activateImmediately = applyImmediately)
                                val appliedText = if (applyImmediately) "并已立即应用到界面" else "（已保存）"
                                "已优化并保存样式包「${pack.name}」(id=${pack.id})$appliedText（卡片圆角=${pack.shapes.cardCornerDp.toInt()}dp，按钮圆角=${pack.shapes.buttonCornerDp.toInt()}dp）。"
                            },
                            onFailure = { err ->
                                "微调样式包失败：${err.message ?: "参数不合法"}"
                            }
                        )
                    }

                    "apply", "select", "switch" -> {
                        val key = args.optString("pack_id", args.optString("name", "")).trim()
                        val matched = findPack(key)
                        if (matched == null) {
                            "未找到样式包「$key」，可用样式包：${allPacks.joinToString("、") { "${it.name}(${it.id})" }}"
                        } else {
                            withContext(Dispatchers.Main.immediate) { selectStylePack(matched.id) }
                            "已切换当前样式包为「${matched.name}」"
                        }
                    }

                    "delete", "remove" -> {
                        val key = args.optString("pack_id", args.optString("name", "")).trim()
                        val matched = findPack(key)
                        when {
                            matched == null -> "未找到要删除的样式包「$key」"
                            matched.isBuiltIn -> "「${matched.name}」是内置样式包，不可删除"
                            else -> {
                                withContext(Dispatchers.Main.immediate) { deleteCustomStylePack(matched.id) }
                                "已删除自定义样式包「${matched.name}」"
                            }
                        }
                    }

                    "reset_default", "reset" -> {
                        withContext(Dispatchers.Main.immediate) {
                            selectStylePack(com.example.ui.theme.StylePackManager.DEFAULT_PACK_ID)
                        }
                        "已恢复默认内置样式包"
                    }

                    else -> "不支持的样式包操作「$action」，可用 action：list / inspect / create_or_import / tweak_current / apply / delete / reset_default"
                }
            }
        ),
        legacy(
            id = "manage_openlist_server",
            domain = CapabilityDomain.SETTINGS,
            paramsHint = """{"action": "list|activate|delete|save", "server_id": 1, "name": "...", "url": "...", "username": "...", "password": "...", "token": "...", "webdav_path": "/dav", "root_folder": "/", "protocol": "OPENLIST_AUTO|WEBDAV_ONLY"}""",
            description = "查看、切换、新增/更新或删除 OpenList/WebDAV 媒体源",
            readOnlySubActions = setOf("list")
        ),
        legacy(
            id = "rebuild_ktv_index",
            domain = CapabilityDomain.SETTINGS,
            paramsHint = "{}",
            description = "后台全量重建 OpenList/WebDAV 无感本地搜歌索引"
        ),
        AppCapability(
            id = "app_version_and_licenses",
            domain = CapabilityDomain.SETTINGS,
            paramsHint = """{"action": "info|licenses|check_update|set_repo", "repo": "owner/repo(可选)"}""",
            description = "查询当前应用版本号/构建/ABI信息、列举全部已集成开源项目与许可协议、配置 GitHub 更新仓库或在线检查新版本",
            readOnlySubActions = setOf("info", "licenses", "check_update"),
            stateContributor = {
                val info = com.example.data.settings.AppRuntimeBuildInfo()
                val repo = settings.value.githubReleaseRepo.ifBlank { "未配置" }
                "应用版本=v${info.versionName}(Build ${info.versionCode}, ${info.primaryAbi}), 更新仓库=$repo, 开源组件=${com.example.data.settings.OpenSourceLicenseCatalog.projects.size}项"
            },
            execute = { args ->
                val action = args.optString("action", "info").trim().lowercase()
                val repoArg = args.optString("repo", "").trim()
                when (action) {
                    "licenses", "opensource", "list_licenses" -> {
                        val list = com.example.data.settings.OpenSourceLicenseCatalog.projects
                            .joinToString("；") { "${it.name}(${it.version}, ${it.licenseType.shortLabel})" }
                        "${com.example.data.settings.OpenSourceLicenseCatalog.formatCompactSummary()}：$list"
                    }
                    "set_repo" -> {
                        val normalized = com.example.data.network.GitHubReleaseChecker.normalizeRepoSlug(repoArg)
                        if (normalized == null) {
                            "仓库格式无效，请提供 owner/repo 或完整 GitHub 仓库链接"
                        } else {
                            saveGithubReleaseRepo(normalized)
                            "已保存 GitHub 更新仓库：$normalized"
                        }
                    }
                    "check_update", "update" -> {
                        if (repoArg.isNotEmpty()) {
                            val normalized = com.example.data.network.GitHubReleaseChecker.normalizeRepoSlug(repoArg)
                            if (normalized != null) {
                                saveGithubReleaseRepo(normalized)
                            }
                        }
                        checkForAppUpdatesSuspend(repoArg.ifEmpty { null })
                    }
                    else -> {
                        val info = com.example.data.settings.AppRuntimeBuildInfo()
                        info.formatDiagnosticReport(settings.value.githubReleaseRepo) +
                            "\n${com.example.data.settings.OpenSourceLicenseCatalog.formatCompactSummary()}"
                    }
                }
            }
        ),

        // ================= 三、纯净音乐、有声书与定时倍速 (Jellyfin) =================
        AppCapability(
            id = "music_sleep_timer",
            domain = CapabilityDomain.MUSIC,
            paramsHint = """{"minutes": 30}""",
            description = "设置或关闭音乐倒计时停止播放（minutes=0 关闭，1~60 表示定时多少分钟后自动暂停）",
            applicableModes = setOf(AppMode.MUSIC),
            stateContributor = {
                val ms = musicState.value
                if (ms.sleepTimerRemainingSec > 0) {
                    val m = ms.sleepTimerRemainingSec / 60
                    val s = ms.sleepTimerRemainingSec % 60
                    "音乐倒计时停止：已开启（剩余 ${String.format("%02d:%02d", m, s)}，预设 ${ms.sleepTimerPresetMinutes} 分钟）"
                } else {
                    "音乐倒计时停止：未开启"
                }
            },
            execute = { args ->
                val rawMins = when {
                    args.has("minutes") -> args.optInt("minutes", 0)
                    args.optBoolean("cancel", false) || args.optString("action", "").equals("off", true) -> 0
                    else -> 0
                }.coerceIn(0, 60)
                withContext(Dispatchers.Main.immediate) {
                    setMusicSleepTimer(rawMins)
                }
                if (rawMins == 0) {
                    "已关闭音乐倒计时停止"
                } else {
                    "已设置音乐倒计时停止：${rawMins} 分钟后自动暂停播放"
                }
            }
        ),
        AppCapability(
            id = "music_playback_schedule",
            domain = CapabilityDomain.MUSIC,
            paramsHint = """{"enabled": true, "start_enabled": true, "start_time": "08:00", "stop_enabled": true, "stop_time": "09:00", "repeat_daily": true}""",
            description = "配置单任务定时开始/停止连续播放计划（播放器运行状态下到点自动一首接一首续播、到点自动暂停；enabled=false 关闭计划）",
            applicableModes = setOf(AppMode.MUSIC),
            stateContributor = {
                val sched = settings.value.musicPlaybackSchedule
                if (sched.hasActiveRule) {
                    val repeatText = if (sched.repeatDaily) "每天重复" else "仅执行一次"
                    "定时开始/停止计划（单任务）：已启用 [${sched.shortBadgeLabel()} · $repeatText]"
                } else {
                    "定时开始/停止计划（单任务）：未启用（上次预设 ${sched.formatStartTime()}-${sched.formatStopTime()}）"
                }
            },
            execute = { args ->
                val current = settings.value.musicPlaybackSchedule
                val actionStr = args.optString("action", "").trim().lowercase()
                val explicitlyDisable = (args.has("enabled") && !args.optBoolean("enabled", true)) ||
                    actionStr in setOf("off", "disable", "cancel", "clear", "stop")

                if (explicitlyDisable) {
                    withContext(Dispatchers.Main.immediate) { clearMusicPlaybackSchedule() }
                    "已关闭单任务定时开始/停止播放计划"
                } else {
                    val parsedStart = parseScheduleTime(
                        raw = args.optString("start_time", ""),
                        hourArg = if (args.has("start_hour")) args.optInt("start_hour", current.startHour) else null,
                        minArg = if (args.has("start_minute")) args.optInt("start_minute", current.startMinute) else null
                    )
                    val parsedStop = parseScheduleTime(
                        raw = args.optString("stop_time", ""),
                        hourArg = if (args.has("stop_hour")) args.optInt("stop_hour", current.stopHour) else null,
                        minArg = if (args.has("stop_minute")) args.optInt("stop_minute", current.stopMinute) else null
                    )

                    val startOn = when {
                        args.has("start_enabled") -> args.optBoolean("start_enabled", current.startEnabled)
                        parsedStart != null -> true
                        parsedStop != null && !args.has("start_time") && !current.enabled -> false
                        else -> current.startEnabled
                    }
                    val stopOn = when {
                        args.has("stop_enabled") -> args.optBoolean("stop_enabled", current.stopEnabled)
                        parsedStop != null -> true
                        parsedStart != null && !args.has("stop_time") && !current.enabled -> false
                        else -> current.stopEnabled
                    }
                    val repeat = if (args.has("repeat_daily")) args.optBoolean("repeat_daily", current.repeatDaily) else current.repeatDaily

                    val updated = MusicPlaybackSchedule(
                        enabled = true,
                        startEnabled = if (!startOn && !stopOn) true else startOn,
                        startHour = (parsedStart?.first ?: current.startHour).coerceIn(0, 23),
                        startMinute = (parsedStart?.second ?: current.startMinute).coerceIn(0, 59),
                        stopEnabled = stopOn,
                        stopHour = (parsedStop?.first ?: current.stopHour).coerceIn(0, 23),
                        stopMinute = (parsedStop?.second ?: current.stopMinute).coerceIn(0, 59),
                        repeatDaily = repeat
                    )
                    withContext(Dispatchers.Main.immediate) {
                        saveMusicPlaybackSchedule(updated)
                    }
                    val desc = buildList {
                        if (updated.startEnabled) add("${updated.formatStartTime()} 自动连续播放")
                        if (updated.stopEnabled) add("${updated.formatStopTime()} 自动暂停")
                        add(if (updated.repeatDaily) "每天重复" else "仅一次")
                    }.joinToString("，")
                    "已启用单任务定时播放计划：$desc"
                }
            }
        ),
        AppCapability(
            id = "music_playback_speed",
            domain = CapabilityDomain.MUSIC,
            paramsHint = """{"speed": 1.25}""",
            description = "设置音乐或有声书播放倍速（支持 0.5 ~ 2.0，1.0 为原速）",
            applicableModes = setOf(AppMode.MUSIC),
            stateContributor = {
                val spd = musicState.value.playbackSpeed
                val clean = (spd * 100).toInt()
                val label = when {
                    clean % 100 == 0 -> "${clean / 100}.0x"
                    clean % 10 == 0 -> "${clean / 100}.${(clean % 100) / 10}x"
                    else -> "${spd}x"
                }
                "音乐/有声书播放倍速：$label"
            },
            execute = { args ->
                val raw = args.optDouble("speed", 1.0).toFloat().coerceIn(0.5f, 2.0f)
                withContext(Dispatchers.Main.immediate) {
                    setMusicPlaybackSpeed(raw)
                }
                "播放倍速已调整为 ${String.format("%.2fx", raw).replace(".00x", ".0x").replace("0x", "x")}"
            }
        ),
        AppCapability(
            id = "jellyfin_playlist_manage",
            domain = CapabilityDomain.MUSIC,
            paramsHint = """{"action": "list|create|add_track|remove_track|delete", "playlist_name": "歌单名", "track_title": "(可选，默认当前播放曲目)"}""",
            description = "管理 Jellyfin 个人歌单：列出歌单、新建歌单、向歌单添加曲目、移除曲目或删除歌单",
            applicableModes = setOf(AppMode.MUSIC),
            readOnlySubActions = setOf("list"),
            execute = { args -> executeJellyfinPlaylistManage(args) }
        ),
        legacy(
            id = "jellyfin_library",
            domain = CapabilityDomain.MUSIC,
            paramsHint = """{"action": "list|switch", "library": "有声书|音乐|媒体库ID或名称"}""",
            description = "列出或切换 Jellyfin 多媒体库视图（音乐库 / 有声书库）",
            applicableModes = setOf(AppMode.MUSIC),
            readOnlySubActions = setOf("list")
        ),
        legacy(
            id = "jellyfin_search_play",
            domain = CapabilityDomain.MUSIC,
            paramsHint = """{"keyword": "歌名或作者", "action": "play|search|enqueue", "index": 1}""",
            description = "搜歌/搜有声书并直接播放、查看列表或加入播放列表",
            applicableModes = setOf(AppMode.MUSIC),
            readOnlySubActions = setOf("search")
        ),
        legacy(
            id = "jellyfin_collection",
            domain = CapabilityDomain.MUSIC,
            paramsHint = """{"type": "daily|playlists|albums|favorites|recent", "action": "list|play|refresh_daily", "name": "(可选歌单/专辑名)", "index": 1}""",
            description = "获取或直接播放每日推荐、歌单、专辑、我喜欢、最近/有声书断点续播",
            applicableModes = setOf(AppMode.MUSIC),
            readOnlySubActions = setOf("list")
        ),
        legacy(
            id = "jellyfin_favorite",
            domain = CapabilityDomain.MUSIC,
            paramsHint = """{"action": "toggle|like|unlike", "title": "(可选，默认当前播放曲目)"}""",
            description = "同步收藏或取消喜欢到 Jellyfin 服务器",
            applicableModes = setOf(AppMode.MUSIC)
        ),
        legacy(
            id = "music_control",
            domain = CapabilityDomain.MUSIC,
            paramsHint = """{"action": "play_pause|next|previous|roam|refresh_library|cycle_play_mode|section_all|section_artists|section_albums|section_playlists|section_favorites|layout_grid|layout_list|toggle_layout"}""",
            description = "音乐播控、开启私人漫游(InstantMix)、切播放模式、刷新库、切媒体库分栏（含歌手/专辑）或切换方块/列表视图",
            applicableModes = setOf(AppMode.MUSIC)
        ),
        AppCapability(
            id = "music_artist_browse",
            domain = CapabilityDomain.MUSIC,
            paramsHint = """{"action": "list|search|open", "keyword": "歌手名(可选)"}""",
            description = "浏览或搜索 Jellyfin 歌手栏目，或直接打开某位歌手的专辑与全部曲目页",
            applicableModes = setOf(AppMode.MUSIC),
            readOnlySubActions = setOf("list", "search"),
            stateContributor = {
                val ms = musicState.value
                val artistLabel = ms.selectedArtist?.name?.let { "当前查看歌手=$it" } ?: "当前未选歌手"
                "媒体库歌手数=${ms.artists.size}, 专辑数=${ms.albums.size}, 视图=${ms.libraryDisplayLayout.label}, $artistLabel"
            },
            execute = { args ->
                val action = args.optString("action", "list").trim().lowercase()
                val keyword = args.optString("keyword", args.optString("artist", "")).trim()
                when (action) {
                    "open" -> {
                        if (keyword.isBlank()) return@AppCapability "请提供要打开的歌手名称"
                        val matched = musicState.value.artists.firstOrNull {
                            it.name.contains(keyword, ignoreCase = true)
                        }
                        if (matched != null) {
                            withContext(Dispatchers.Main.immediate) { selectJellyfinArtist(matched) }
                            "已打开歌手「${matched.name}」主页"
                        } else {
                            withContext(Dispatchers.Main.immediate) {
                                selectMusicLibrarySection(MusicLibrarySection.ARTISTS)
                                updateMusicSearchQuery(keyword)
                            }
                            "已在媒体库歌手栏目中搜索「$keyword」"
                        }
                    }
                    "search" -> {
                        withContext(Dispatchers.Main.immediate) {
                            selectMusicLibrarySection(MusicLibrarySection.ARTISTS)
                            updateMusicSearchQuery(keyword)
                        }
                        if (keyword.isBlank()) "已切换到媒体库歌手栏目" else "已在媒体库歌手栏目中搜索「$keyword」"
                    }
                    else -> {
                        val names = musicState.value.artists.take(20).joinToString("、") { it.name }
                        if (names.isBlank()) "当前媒体库暂无已加载歌手，可先刷新媒体库"
                        else "当前媒体库共有 ${musicState.value.artists.size} 位歌手（前20位）：$names"
                    }
                }
            }
        ),

        // ================= 四、视频观影、K歌点歌、队列、歌单、字幕、缓存与局域网 =================
        AppCapability(
            id = "switch_video_sub_mode",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"sub_mode": "CINEMA|KTV"}""",
            description = "在视频模式内无中断一键切换「观影」或「K歌」子模式（播放中不断流）",
            applicableModes = setOf(AppMode.VIDEO),
            stateContributor = {
                val sub = settings.value.videoSubMode
                val hub = videoHubState.value
                val curTitle = hub.currentVideo?.title ?: currentQueueItem.value?.title ?: "无"
                "视频子模式=${sub.label}(${sub.name}), 片源Tab=${hub.activeSource.label}, 当前视频=$curTitle, 倍速=${formatVideoSpeedLabel(playerState.value.playbackSpeed)}, 自动续播=${if (settings.value.videoAutoResume) "开" else "关"}"
            },
            execute = { args ->
                val raw = args.optString("sub_mode", args.optString("mode", "CINEMA")).trim().uppercase()
                val target = if (raw == "KTV" || raw.contains("歌")) VideoSubMode.KTV else VideoSubMode.CINEMA
                withContext(Dispatchers.Main.immediate) {
                    switchVideoSubMode(target)
                }
                "已无中断切换至视频·${target.label}子模式"
            }
        ),
        AppCapability(
            id = "switch_video_source",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"source": "JELLYFIN|OPENLIST|LOCAL", "keyword": "(可选搜索词)"}""",
            description = "切换视频库三源标签页（Jellyfin 影视 / OpenList / 本地视频），可选同时搜索影片",
            applicableModes = setOf(AppMode.VIDEO),
            execute = { args ->
                val raw = args.optString("source", "JELLYFIN").trim().uppercase()
                val tab = when {
                    raw.contains("OPEN") || raw.contains("DAV") -> VideoSourceTab.OPENLIST
                    raw.contains("LOCAL") || raw.contains("本地") -> VideoSourceTab.LOCAL
                    else -> VideoSourceTab.JELLYFIN
                }
                val kw = args.optString("keyword", "").trim()
                withContext(Dispatchers.Main.immediate) {
                    if (settings.value.videoSubMode != VideoSubMode.CINEMA) {
                        switchVideoSubMode(VideoSubMode.CINEMA)
                    }
                    selectVideoSourceTab(tab)
                    if (kw.isNotBlank()) {
                        when (tab) {
                            VideoSourceTab.JELLYFIN -> updateJellyfinVideoSearchQuery(kw)
                            VideoSourceTab.OPENLIST -> updateSearchQuery(kw)
                            VideoSourceTab.LOCAL -> updateLocalVideoSearchQuery(kw)
                        }
                    }
                }
                if (kw.isNotBlank()) "已切换至${tab.label}并搜索「$kw」" else "已切换视频片源至${tab.label}"
            }
        ),
        AppCapability(
            id = "video_playback_control",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"action": "set_speed|next|previous|restart|cache_current|auto_resume|select_audio_track|select_subtitle_track|disable_subtitle", "speed": 1.25, "enabled": true, "track_index": 1}""",
            description = "观影播控：调节倍速(0.5~2.0)、上下集、从头播放、手动缓存当前 OpenList 视频、开关自动断点续播、切换内嵌音轨或字幕轨",
            applicableModes = setOf(AppMode.VIDEO),
            execute = { args ->
                val action = args.optString("action", "").trim().lowercase()
                when {
                    action == "set_speed" || args.has("speed") -> {
                        val spd = args.optDouble("speed", 1.0).toFloat().coerceIn(0.5f, 2.0f)
                        withContext(Dispatchers.Main.immediate) { setVideoPlaybackSpeed(spd) }
                        "视频播放倍速已调整为 ${formatVideoSpeedLabel(spd)}"
                    }
                    action == "next" -> {
                        withContext(Dispatchers.Main.immediate) { playNextCinemaVideo() }
                        "已切换下一集/下一个视频"
                    }
                    action == "previous" || action == "prev" -> {
                        withContext(Dispatchers.Main.immediate) { playPreviousCinemaVideo() }
                        "已切换上一集/上一个视频"
                    }
                    action == "restart" -> {
                        withContext(Dispatchers.Main.immediate) { restartCurrentVideoFromBeginning() }
                        "已从头开始播放当前视频"
                    }
                    action == "cache_current" -> {
                        withContext(Dispatchers.Main.immediate) { cacheCurrentOpenListVideo() }
                        "已触发当前 OpenList 视频离线缓存"
                    }
                    action == "auto_resume" -> {
                        val on = args.optBoolean("enabled", true)
                        withContext(Dispatchers.Main.immediate) { setVideoAutoResume(on) }
                        if (on) "已开启视频自动断点续播" else "已关闭视频自动断点续播"
                    }
                    action == "select_audio_track" -> {
                        val tracks = playerState.value.audioTracks
                        val idx = (args.optInt("track_index", 1) - 1).coerceIn(0, (tracks.size - 1).coerceAtLeast(0))
                        val chosen = tracks.getOrNull(idx) ?: return@AppCapability "当前影片无可选多音轨"
                        val ok = withContext(Dispatchers.Main.immediate) { playerController.selectAudioTrack(chosen) }
                        if (ok) "已切换音轨：${chosen.label}" else "设备不支持该音轨：${chosen.label}"
                    }
                    action == "select_subtitle_track" -> {
                        val subs = playerState.value.subtitleTracks
                        val idx = (args.optInt("track_index", 1) - 1).coerceIn(0, (subs.size - 1).coerceAtLeast(0))
                        val chosen = subs.getOrNull(idx) ?: return@AppCapability "当前影片无内嵌字幕轨"
                        withContext(Dispatchers.Main.immediate) { playerController.selectSubtitleTrack(chosen) }
                    }
                    action == "disable_subtitle" -> {
                        withContext(Dispatchers.Main.immediate) { playerController.selectSubtitleTrack(null) }
                    }
                    else -> "请指定有效的观影控制 action（set_speed/next/previous/restart/cache_current/auto_resume/select_audio_track/select_subtitle_track/disable_subtitle）"
                }
            }
        ),
        legacy(
            id = "search_songs",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"keyword": "关键词", "open_page": false}""",
            description = "无感搜索 OpenList MV/视频曲库并直接返回匹配列表（默认不跳转页面）",
            applicableModes = setOf(AppMode.VIDEO),
            isReadOnly = true
        ),
        legacy(
            id = "ktv_browse",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"action": "list|open_folder|up|exit_to_search|only_cached", "path": "/", "enabled": true}""",
            description = "浏览 OpenList 目录或切换仅看本地已缓存过滤",
            applicableModes = setOf(AppMode.VIDEO),
            readOnlySubActions = setOf("list")
        ),
        legacy(
            id = "search_and_order",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"keyword": "歌名或歌手", "username": "(可选)", "pin": false}""",
            description = "搜歌点播并自动触发本地缓存下载（K歌子模式）",
            applicableModes = setOf(AppMode.VIDEO)
        ),
        legacy(
            id = "manage_repertoire",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"action": "list|add|delete|quick_order", "username": "(可选)", "title": "歌名", "artist": "(可选)", "item_id": 1, "pin": false}""",
            description = "查看常唱歌榜与个人收藏歌单、增删个人歌单曲目或按常唱歌单点播",
            applicableModes = setOf(AppMode.VIDEO),
            readOnlySubActions = setOf("list")
        ),
        legacy(
            id = "quick_order_repertoire",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"username": "用户名", "title": "(可选)", "pin": false}""",
            description = "按某人常唱歌单快速点播",
            applicableModes = setOf(AppMode.VIDEO)
        ),
        legacy(
            id = "playback_control",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"action": "play|pause|toggle|next|previous|replay|toggle_vocal|repeat_one|fullscreen|exit_fullscreen|mini_stage|expand_stage|resize_cycle|volume_up|volume_down|mute"}""",
            description = "通用播控（自动适配音乐/视频观影/K歌）、原伴唱切换、全屏/小窗与音量"
        ),
        legacy(
            id = "seek",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"seconds": 60}""",
            description = "跳转播放进度至指定秒数"
        ),
        legacy(
            id = "queue_control",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"action": "list|pin_top|remove|clear|play_index|cycle_mode", "index": 1}""",
            description = "模式感知队列管理（K歌支持list/pin_top/remove/clear；音乐支持list/play_index/remove/clear/cycle_mode，index从1开始）",
            readOnlySubActions = setOf("list")
        ),
        legacy(
            id = "set_fair_round_robin",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"enabled": true}""",
            description = "开启或关闭「一人一首」公平轮唱",
            applicableModes = setOf(AppMode.VIDEO)
        ),
        legacy(
            id = "set_username",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"username": "小明"}""",
            description = "切换当前本机点歌用户名",
            applicableModes = setOf(AppMode.VIDEO)
        ),
        legacy(
            id = "search_mount_subtitle",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"action": "mount|remove|open_sheet", "query": "(可选)", "auto_mount_first": true}""",
            description = "搜索并挂载歌词字幕，或卸载当前字幕",
            applicableModes = setOf(AppMode.VIDEO)
        ),
        legacy(
            id = "adjust_subtitle_offset",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"delta_ms": -200}""",
            description = "调整字幕时间轴偏移（毫秒）",
            applicableModes = setOf(AppMode.VIDEO)
        ),
        legacy(
            id = "manage_cache",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"action": "list|retry|delete|clear_all", "song_id": 1, "title": "(可选歌名)"}""",
            description = "查看本地缓存状态、重试失败下载、删除单首缓存或清空全部缓存",
            applicableModes = setOf(AppMode.VIDEO),
            readOnlySubActions = setOf("list")
        ),
        legacy(
            id = "clear_cache",
            domain = CapabilityDomain.KTV,
            paramsHint = "{}",
            description = "一键清空全部本地视频缓存",
            applicableModes = setOf(AppMode.VIDEO)
        ),
        legacy(
            id = "manage_lan_server",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"action": "status|start|stop|save|open_qr|close_qr", "port": 8899, "passcode": "", "auto_start": true}""",
            description = "查看状态、启停局域网扫码点歌服务、改端口/口令或开关二维码弹窗",
            applicableModes = setOf(AppMode.VIDEO),
            readOnlySubActions = setOf("status")
        ),
        legacy(
            id = "toggle_lan_qr",
            domain = CapabilityDomain.KTV,
            paramsHint = """{"open": true}""",
            description = "打开或关闭局域网扫码点歌二维码",
            applicableModes = setOf(AppMode.VIDEO)
        ),

        // ================= 五、显式页面导航与兜底 UI 操控 =================
        legacy(
            id = "navigate",
            domain = CapabilityDomain.NAVIGATION,
            paramsHint = """{"tab": "DISCOVER|MUSIC_LIBRARY|QUEUE|SINGERS|CACHE|SETTINGS|AI_AGENT"}""",
            description = "仅当用户明确要求打开/跳转到某页面时使用"
        ),
        legacy(
            id = "ui_click",
            domain = CapabilityDomain.NAVIGATION,
            paramsHint = """{"node_id": "控件ID或名称"}""",
            description = "点击当前可见屏幕上已注册控件"
        ),
        legacy(
            id = "ui_input",
            domain = CapabilityDomain.NAVIGATION,
            paramsHint = """{"node_id": "输入框ID或名称", "text": "文本"}""",
            description = "向当前可见输入框填写文本"
        )
    )
}

internal fun parseScheduleTime(raw: String, hourArg: Int?, minArg: Int?): Pair<Int, Int>? {
    if (hourArg != null || minArg != null) {
        return (hourArg ?: 0).coerceIn(0, 23) to (minArg ?: 0).coerceIn(0, 59)
    }
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val match = Regex("""(\d{1,2})\s*[:：点时]\s*(\d{1,2})?""").find(trimmed) ?: return null
    val h = match.groupValues[1].toIntOrNull() ?: return null
    val m = match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
    if (h !in 0..23 || m !in 0..59) return null
    return h to m
}
