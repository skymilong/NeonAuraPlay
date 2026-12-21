package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.data.model.AppMode
import com.example.data.model.ChartBridgeConfig
import com.example.data.model.ChartHubUiState
import com.example.data.model.ChartImportStatus
import com.example.data.model.ChartImportTaskItem
import com.example.data.model.JellyfinTrack
import com.example.data.model.MediaFileParser
import com.example.data.model.MusicChartDetail
import com.example.data.model.MusicChartSummary
import com.example.data.model.MusicChartTrack
import com.example.data.model.ServiceTestState
import com.example.data.network.ChartBridgeClient
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.KtvDiagnosticsLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure JSON codec for persisting submitted chart import tasks across app restarts.
 */
object ChartImportTasksCodec {
    private const val MAX_TASKS = 80

    fun encode(tasks: List<ChartImportTaskItem>): String {
        val arr = JSONArray()
        tasks.take(MAX_TASKS).forEach { task ->
            arr.put(
                JSONObject().apply {
                    put("taskId", task.taskId)
                    put("trackKey", task.trackKey)
                    put("title", task.title)
                    put("artist", task.artist)
                    put("album", task.album)
                    put("coverUrl", task.coverUrl.orEmpty())
                    put("sourceChartId", task.sourceChartId)
                    put("sourceChartName", task.sourceChartName)
                    put("sourceRef", task.sourceRef.orEmpty())
                    put("status", task.status.wireValue)
                    if (task.progress != null) put("progress", task.progress)
                    put("message", task.message)
                    put("errorMessage", task.errorMessage)
                    put("jellyfinItemId", task.jellyfinItemId.orEmpty())
                    put("createdAtMs", task.createdAtMs)
                    put("updatedAtMs", task.updatedAtMs)
                }
            )
        }
        return arr.toString()
    }

    fun decode(rawJson: String?): List<ChartImportTaskItem> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val taskId = obj.optString("taskId").trim()
                    val title = obj.optString("title").trim()
                    if (taskId.isEmpty() || title.isEmpty()) continue
                    val parsedStatus = ChartImportStatus.fromWire(obj.optString("status"))
                    val jfId = obj.optString("jellyfinItemId").trim().takeIf { it.isNotEmpty() }
                    add(
                        ChartImportTaskItem(
                            taskId = taskId,
                            trackKey = obj.optString("trackKey").trim().ifEmpty { "${title}_${obj.optString("artist")}" },
                            title = title,
                            artist = obj.optString("artist").trim().ifEmpty { "未知歌手" },
                            album = obj.optString("album").trim(),
                            coverUrl = obj.optString("coverUrl").trim().takeIf { it.isNotEmpty() },
                            sourceChartId = obj.optString("sourceChartId").trim(),
                            sourceChartName = obj.optString("sourceChartName").trim(),
                            sourceRef = obj.optString("sourceRef").trim().takeIf { it.isNotEmpty() },
                            status = if (!jfId.isNullOrBlank() && parsedStatus != ChartImportStatus.FAILED) ChartImportStatus.DONE else parsedStatus,
                            progress = if (obj.has("progress") && !obj.isNull("progress")) obj.optInt("progress") else null,
                            message = obj.optString("message").trim(),
                            errorMessage = obj.optString("errorMessage").trim(),
                            jellyfinItemId = jfId,
                            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                            updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
                        )
                    )
                }
            }.take(MAX_TASKS)
        }.getOrDefault(emptyList())
    }
}

/**
 * Extension methods on [KtvViewModel] for configurable music-bridge Chart integration:
 * - Zero hardcoded private server addresses; completely hidden when unconfigured.
 * - Matches live music-bridge API:
 *   - GET  /api/v1/charts[?refresh=1]
 *   - GET  /api/v1/charts/{id}[?refresh=1]
 *   - POST /api/v1/requests
 *   - GET  /api/v1/requests/{taskId}
 * - Global persistent Import Tasks center with 5-stage progress tracking (`pending -> downloading -> tagging -> moving -> scanning -> done`).
 */

internal fun KtvViewModel.observeChartBridgeAutoLoad() {
    viewModelScope.launch {
        val savedTasks = runCatching {
            ChartImportTasksCodec.decode(settingsStore.getChartImportTasksJson())
        }.getOrDefault(emptyList())
        if (savedTasks.isNotEmpty()) {
            _chartHubState.value = _chartHubState.value.copy(importTasks = savedTasks)
        }

        settings
            .map { Triple(it.appMode, it.chartBridgeConfig.baseUrl.trim(), it.chartBridgeConfig.token.trim()) }
            .distinctUntilChanged()
            .collect { (mode, baseUrl, token) ->
                if (baseUrl.isEmpty()) {
                    chartAutoLoadKey = null
                    cancelAllChartImportPolls()
                    _chartHubState.value = ChartHubUiState()
                    return@collect
                }
                val cfg = settings.value.chartBridgeConfig
                // Resume background polling for any restored in-flight tasks
                _chartHubState.value.importTasks
                    .filter { it.status.isInFlight && it.taskId.isNotBlank() && !chartImportPollJobs.containsKey(it.taskId) }
                    .forEach { task ->
                        startPollingChartImportTask(
                            config = cfg,
                            taskId = task.taskId,
                            trackKey = task.trackKey,
                            trackTitle = task.title
                        )
                    }

                val key = "$baseUrl|$token"
                if (mode == AppMode.MUSIC && (chartAutoLoadKey != key || _chartHubState.value.charts.isEmpty())) {
                    chartAutoLoadKey = key
                    loadMusicCharts(
                        configOverride = cfg,
                        force = false
                    )
                }
            }
    }
}

internal fun KtvViewModel.cancelAllChartImportPolls() {
    chartImportPollJobs.values.forEach { it.cancel() }
    chartImportPollJobs.clear()
}

private fun KtvViewModel.persistChartImportTasks(tasks: List<ChartImportTaskItem>) {
    viewModelScope.launch {
        runCatching {
            settingsStore.updateChartImportTasksJson(ChartImportTasksCodec.encode(tasks))
        }
    }
}

fun KtvViewModel.clearChartBridgeTestStatus() {
    _chartHubState.value = _chartHubState.value.copy(
        isTesting = false,
        testState = ServiceTestState.IDLE,
        testStatus = null
    )
}

fun KtvViewModel.testAndSaveChartBridgeConfig(config: ChartBridgeConfig) {
    val rawUrl = config.baseUrl.trim()
    if (rawUrl.isEmpty()) {
        _chartHubState.value = _chartHubState.value.copy(
            isTesting = false,
            testState = ServiceTestState.ERROR,
            testStatus = "连接失败：请先填写榜单服务地址"
        )
        return
    }
    val normalized = runCatching { ChartBridgeClient.normalizeBaseUrl(rawUrl) }.getOrElse { err ->
        _chartHubState.value = _chartHubState.value.copy(
            isTesting = false,
            testState = ServiceTestState.ERROR,
            testStatus = "连接失败：${err.message ?: "服务地址格式不正确"}"
        )
        return
    }
    val cleanConfig = config.copy(
        baseUrl = normalized,
        token = config.token.trim(),
        serviceName = config.serviceName.trim().ifEmpty { "热门榜单服务" }
    )
    _chartHubState.value = _chartHubState.value.copy(
        isTesting = true,
        testState = ServiceTestState.TESTING,
        testStatus = "正在连接榜单服务并校验接口..."
    )
    viewModelScope.launch {
        chartBridgeClient.fetchCharts(cleanConfig, forceRefresh = false).fold(
            onSuccess = { charts ->
                settingsStore.updateChartBridgeConfig(cleanConfig)
                chartAutoLoadKey = "${cleanConfig.baseUrl}|${cleanConfig.token}"
                val msg = if (charts.isEmpty()) {
                    "已连接榜单服务（当前暂无启用榜单）"
                } else {
                    "已连接 · 获取到 ${charts.size} 个精选榜单"
                }
                _chartHubState.value = _chartHubState.value.copy(
                    charts = charts,
                    isLoadingCharts = false,
                    chartsError = null,
                    isTesting = false,
                    testState = ServiceTestState.SUCCESS,
                    testStatus = msg
                )
                KtvDiagnosticsLog.info(DiagCategory.NETWORK, "榜单服务连通成功：${cleanConfig.baseUrl} (${charts.size} 个榜单)")
                showToast("榜单扩展服务已保存：$msg")
            },
            onFailure = { err ->
                val msg = err.message ?: "连接失败，请检查地址与 Bearer Token"
                _chartHubState.value = _chartHubState.value.copy(
                    isTesting = false,
                    testState = ServiceTestState.ERROR,
                    testStatus = "连接失败：$msg"
                )
                showToast("榜单服务连接失败：$msg")
            }
        )
    }
}

fun KtvViewModel.clearChartBridgeConfig() {
    viewModelScope.launch {
        cancelAllChartImportPolls()
        chartAutoLoadKey = null
        settingsStore.updateChartBridgeConfig(ChartBridgeConfig())
        settingsStore.updateChartImportTasksJson("[]")
        _chartHubState.value = ChartHubUiState()
        showToast("已清除榜单扩展服务配置")
    }
}

fun KtvViewModel.loadMusicCharts(
    configOverride: ChartBridgeConfig? = null,
    force: Boolean = false
) {
    val cfg = configOverride ?: settings.value.chartBridgeConfig
    if (!cfg.isConfigured) {
        _chartHubState.value = _chartHubState.value.copy(
            charts = emptyList(),
            isLoadingCharts = false,
            chartsError = null
        )
        return
    }
    if (!force && _chartHubState.value.isLoadingCharts) return
    _chartHubState.value = _chartHubState.value.copy(
        isLoadingCharts = true,
        chartsError = null
    )
    viewModelScope.launch {
        chartBridgeClient.fetchCharts(cfg, forceRefresh = force).fold(
            onSuccess = { charts ->
                _chartHubState.value = _chartHubState.value.copy(
                    charts = charts,
                    isLoadingCharts = false,
                    chartsError = null
                )
            },
            onFailure = { err ->
                _chartHubState.value = _chartHubState.value.copy(
                    isLoadingCharts = false,
                    chartsError = err.message ?: "获取榜单列表失败"
                )
            }
        )
    }
}

fun KtvViewModel.openMusicChart(summary: MusicChartSummary) {
    val cfg = settings.value.chartBridgeConfig
    if (!cfg.isConfigured) return
    _chartHubState.value = _chartHubState.value.copy(
        showImportTasksScreen = false,
        selectedChart = MusicChartDetail(
            id = summary.id,
            name = summary.name,
            source = summary.source,
            coverUrl = summary.coverUrl,
            updatedAt = summary.updatedAt,
            trackCount = summary.trackCount,
            matchedCount = summary.matchedCount,
            tracks = emptyList()
        ),
        isLoadingDetail = true,
        detailError = null,
        onlyMatchedFilter = false
    )
    fetchChartDetailInternal(cfg, summary.id, forceRefresh = false)
}

fun KtvViewModel.refreshSelectedChart() {
    val cfg = settings.value.chartBridgeConfig
    val activeId = _chartHubState.value.selectedChart?.id ?: return
    if (!cfg.isConfigured) return
    _chartHubState.value = _chartHubState.value.copy(
        isLoadingDetail = true,
        detailError = null
    )
    fetchChartDetailInternal(cfg, activeId, forceRefresh = true)
}

fun KtvViewModel.closeMusicChart() {
    // Keep background import polls running so progress updates continuously in the Import Progress Center!
    _chartHubState.value = _chartHubState.value.copy(
        selectedChart = null,
        isLoadingDetail = false,
        detailError = null,
        onlyMatchedFilter = false
    )
}

fun KtvViewModel.openChartImportTasksScreen() {
    _chartHubState.value = _chartHubState.value.copy(showImportTasksScreen = true)
    refreshAllChartImportTasks(silentIfEmpty = true)
}

fun KtvViewModel.closeChartImportTasksScreen() {
    _chartHubState.value = _chartHubState.value.copy(showImportTasksScreen = false)
}

fun KtvViewModel.toggleChartOnlyMatchedFilter() {
    _chartHubState.value = _chartHubState.value.copy(
        onlyMatchedFilter = !_chartHubState.value.onlyMatchedFilter
    )
}

private fun KtvViewModel.fetchChartDetailInternal(
    cfg: ChartBridgeConfig,
    chartId: String,
    forceRefresh: Boolean
) {
    viewModelScope.launch {
        chartBridgeClient.fetchChartDetail(cfg, chartId, forceRefresh = forceRefresh).fold(
            onSuccess = { detail ->
                val enriched = enrichChartWithLocalAndTaskState(detail)
                val updatedSummaries = _chartHubState.value.charts.map { summary ->
                    if (summary.id == enriched.id) {
                        summary.copy(
                            trackCount = enriched.effectiveTrackCount,
                            matchedCount = enriched.effectiveMatchedCount,
                            updatedAt = enriched.updatedAt.ifBlank { summary.updatedAt }
                        )
                    } else {
                        summary
                    }
                }
                _chartHubState.value = _chartHubState.value.copy(
                    charts = updatedSummaries,
                    selectedChart = enriched,
                    isLoadingDetail = false,
                    detailError = null
                )
            },
            onFailure = { err ->
                _chartHubState.value = _chartHubState.value.copy(
                    isLoadingDetail = false,
                    detailError = err.message ?: "加载榜单详情失败"
                )
            }
        )
    }
}

/**
 * Enriches server chart detail with:
 * 1. Local Jellyfin library fallback match (normalized title + artist).
 * 2. Live/persisted import tasks (so in-flight or freshly completed imports stay reflected).
 */
private fun KtvViewModel.enrichChartWithLocalAndTaskState(detail: MusicChartDetail): MusicChartDetail {
    val ms = _musicState.value
    val pool = buildList {
        addAll(ms.tracks)
        addAll(ms.dailyPicks)
        addAll(ms.favoriteTracks)
        addAll(ms.recentTracks)
    }.filterNot { it.isChartPreview || it.isAudiobook }

    val keyToId = HashMap<String, String>(pool.size)
    pool.forEach { t ->
        val k = MediaFileParser.normalizeSongKey(t.title, t.artist)
        if (k.isNotBlank() && !keyToId.containsKey(k)) {
            keyToId[k] = t.id
        }
    }

    val tasksBySongKey = HashMap<String, ChartImportTaskItem>()
    _chartHubState.value.importTasks.forEach { task ->
        val k = MediaFileParser.normalizeSongKey(task.title, task.artist)
        if (k.isNotBlank() && !tasksBySongKey.containsKey(k)) {
            tasksBySongKey[k] = task
        }
    }

    val patchedTracks = detail.tracks.map { ct ->
        val songKey = MediaFileParser.normalizeSongKey(ct.title, ct.artist)
        var current = ct
        if (current.jellyfinItemId.isNullOrBlank()) {
            val localId = keyToId[songKey]
            if (!localId.isNullOrBlank()) {
                current = current.copy(jellyfinItemId = localId, importStatus = ChartImportStatus.DONE)
            }
        }
        val task = tasksBySongKey[songKey]
        if (task != null && current.jellyfinItemId.isNullOrBlank()) {
            current = current.copy(
                jellyfinItemId = task.jellyfinItemId ?: current.jellyfinItemId,
                importStatus = if (task.status != ChartImportStatus.NONE) task.status else current.importStatus,
                importProgress = task.progress,
                importTaskId = task.taskId,
                importMessage = task.errorMessage.ifBlank { task.message }.takeIf { it.isNotBlank() }
            )
        }
        current
    }
    val matchedCount = patchedTracks.count { !it.jellyfinItemId.isNullOrBlank() }
    return detail.copy(
        tracks = patchedTracks,
        matchedCount = maxOf(detail.matchedCount, matchedCount)
    )
}

private fun KtvViewModel.resolvePlayableChartTrack(chartTrack: MusicChartTrack): JellyfinTrack? {
    val jfCfg = settings.value.jellyfinConfig
    val chartCfg = settings.value.chartBridgeConfig
    val favIds = _musicState.value.favoriteTracks.map { it.id }.toSet()

    // Tier 1: Direct Jellyfin lossless playback when pre-matched
    val jfId = chartTrack.jellyfinItemId?.trim()
    if (!jfId.isNullOrEmpty() && jfCfg.isConfigured) {
        val existing = (_musicState.value.tracks + _musicState.value.dailyPicks + _musicState.value.favoriteTracks)
            .firstOrNull { it.id == jfId && !it.isChartPreview }
        if (existing != null) {
            return existing.copy(isFavorite = existing.isFavorite || jfId in favIds)
        }
        jellyfinClient.buildDirectTrack(
            config = jfCfg,
            itemId = jfId,
            title = chartTrack.title,
            artist = chartTrack.artist,
            album = chartTrack.album,
            durationMs = chartTrack.durationMs,
            fallbackImageUrl = chartTrack.coverUrl,
            isFavorite = jfId in favIds
        )?.let { return it }
    }

    // Tier 2: Fallback preview stream via music-bridge proxy (optional Bearer header)
    val streamUrl = chartTrack.streamUrl?.trim()
    if (!streamUrl.isNullOrEmpty()) {
        val bearer = ChartBridgeClient.buildBearerAuthHeader(chartCfg.token).takeIf { it.isNotEmpty() }
        return JellyfinTrack(
            id = "chart_preview:${chartTrack.uniqueKey}",
            title = chartTrack.title,
            artist = chartTrack.artist,
            album = chartTrack.album.ifBlank { _chartHubState.value.selectedChart?.name ?: "榜单试听" },
            durationMs = chartTrack.durationMs,
            imageUrl = chartTrack.coverUrl ?: _chartHubState.value.selectedChart?.coverUrl,
            streamUrl = streamUrl,
            authHeader = bearer,
            container = "试听",
            itemType = "ChartPreview",
            isFavorite = false
        )
    }

    return null
}

fun KtvViewModel.playChartTrack(chartTrack: MusicChartTrack) {
    val detail = _chartHubState.value.selectedChart
    val resolvedTarget = resolvePlayableChartTrack(chartTrack)
    if (resolvedTarget == null) {
        if (!chartTrack.jellyfinItemId.isNullOrBlank() && !settings.value.jellyfinConfig.isConfigured) {
            showToast("请先在设置中连接 Jellyfin 服务，即可无损直连播放")
        } else {
            showToast("《${chartTrack.title}》暂未入库，请点击右侧「补全」提交下载入库")
        }
        return
    }

    val filterMatched = _chartHubState.value.onlyMatchedFilter
    val sourceTracks = detail?.tracks.orEmpty().let { list ->
        if (filterMatched) list.filter { it.isMatchedInLibrary } else list
    }
    val playableQueue = sourceTracks.mapNotNull { resolvePlayableChartTrack(it) }
    val finalQueue = if (playableQueue.any { it.id == resolvedTarget.id }) {
        playableQueue
    } else {
        listOf(resolvedTarget)
    }
    playJellyfinTrack(
        track = resolvedTarget,
        contextList = finalQueue,
        resumeIfAvailable = false
    )
    if (resolvedTarget.isChartPreview) {
        showToast("正在尝试代理试听《${chartTrack.title}》· 点「补全」可入库无损版")
    }
}

fun KtvViewModel.playAllChartTracks(onlyMatched: Boolean = _chartHubState.value.onlyMatchedFilter) {
    val detail = _chartHubState.value.selectedChart ?: return
    val sourceTracks = if (onlyMatched) {
        detail.tracks.filter { it.isMatchedInLibrary }
    } else {
        detail.tracks
    }
    val playableQueue = sourceTracks.mapNotNull { resolvePlayableChartTrack(it) }
    if (playableQueue.isEmpty()) {
        showToast(
            if (onlyMatched) "该榜单当前暂无已入库曲目，可先点击「补全」入库"
            else "该榜单暂无可播放曲目，请先点击「补全」提交入库"
        )
        return
    }
    val losslessCount = playableQueue.count { !it.isChartPreview }
    val previewCount = playableQueue.size - losslessCount
    playJellyfinTrack(
        track = playableQueue.first(),
        contextList = playableQueue,
        resumeIfAvailable = false
    )
    val summary = when {
        previewCount == 0 -> "已开始无损连播 ${losslessCount} 首榜单曲目"
        losslessCount == 0 -> "已开始试听连播 ${previewCount} 首榜单曲目"
        else -> "已开始播放 ${playableQueue.size} 首（无损 $losslessCount + 试听 $previewCount）"
    }
    showToast(summary)
}

fun KtvViewModel.playCompletedImportTask(task: ChartImportTaskItem) {
    val jfCfg = settings.value.jellyfinConfig
    val jfId = task.jellyfinItemId?.trim()
    if (!jfCfg.isConfigured) {
        showToast("请先在设置中配置 Jellyfin 服务")
        return
    }
    if (jfId.isNullOrEmpty()) {
        showToast("尚未获取到 Jellyfin 曲目 ID，请先点右上角刷新状态")
        return
    }
    val track = jellyfinClient.buildDirectTrack(
        config = jfCfg,
        itemId = jfId,
        title = task.title,
        artist = task.artist,
        album = task.album,
        fallbackImageUrl = task.coverUrl
    )
    if (track == null) {
        showToast("构建 Jellyfin 无损流失败，请检查 Jellyfin 连接状态")
        return
    }
    playJellyfinTrack(track = track, contextList = listOf(track), resumeIfAvailable = false)
    showToast("正在无损播放《${task.title}》")
}

fun KtvViewModel.requestChartTrackImport(chartTrack: MusicChartTrack) {
    val detail = _chartHubState.value.selectedChart
    submitChartImportInternal(
        trackKey = chartTrack.uniqueKey,
        title = chartTrack.title,
        artist = chartTrack.artist,
        album = chartTrack.album,
        coverUrl = chartTrack.coverUrl ?: detail?.coverUrl,
        sourceChartId = detail?.id.orEmpty(),
        sourceChartName = detail?.name.orEmpty(),
        sourceRef = chartTrack.sourceRef,
        alreadyMatched = chartTrack.isMatchedInLibrary,
        inFlightStatus = chartTrack.importStatus.takeIf { it.isInFlight }
    )
}

fun KtvViewModel.retryChartImportTask(task: ChartImportTaskItem) {
    submitChartImportInternal(
        trackKey = task.trackKey,
        title = task.title,
        artist = task.artist,
        album = task.album,
        coverUrl = task.coverUrl,
        sourceChartId = task.sourceChartId,
        sourceChartName = task.sourceChartName,
        sourceRef = task.sourceRef,
        alreadyMatched = false,
        inFlightStatus = null,
        replaceTaskId = task.taskId
    )
}

private fun KtvViewModel.submitChartImportInternal(
    trackKey: String,
    title: String,
    artist: String,
    album: String,
    coverUrl: String?,
    sourceChartId: String,
    sourceChartName: String,
    sourceRef: String?,
    alreadyMatched: Boolean,
    inFlightStatus: ChartImportStatus?,
    replaceTaskId: String? = null
) {
    val cfg = settings.value.chartBridgeConfig
    if (!cfg.isConfigured) {
        showToast("请先在设置中配置榜单扩展服务")
        return
    }
    if (alreadyMatched) {
        showToast("《$title》已在 Jellyfin 曲库中，点击即可无损播放")
        return
    }
    if (inFlightStatus != null) {
        showToast("《$title》正在${inFlightStatus.label}，可在「补全进度」页查看详情")
        return
    }

    updateChartTrackInSelected(trackKey, title, artist) {
        it.copy(importStatus = ChartImportStatus.PENDING, importProgress = null, importMessage = "提交中...")
    }

    viewModelScope.launch {
        chartBridgeClient.requestTrackImport(
            config = cfg,
            title = title,
            artist = artist,
            album = album.takeIf { it.isNotBlank() },
            sourceRef = sourceRef
        ).fold(
            onSuccess = { result ->
                val resolvedTaskId = result.taskId.ifBlank {
                    replaceTaskId ?: "local_${System.currentTimeMillis()}_${title.hashCode()}"
                }
                val now = System.currentTimeMillis()
                val taskItem = ChartImportTaskItem(
                    taskId = resolvedTaskId,
                    trackKey = trackKey,
                    title = title,
                    artist = artist,
                    album = album,
                    coverUrl = coverUrl,
                    sourceChartId = sourceChartId,
                    sourceChartName = sourceChartName,
                    sourceRef = sourceRef,
                    status = result.status,
                    progress = if (result.status == ChartImportStatus.DONE) 100 else null,
                    message = result.message.ifBlank {
                        if (result.alreadyInLibrary) "曲库已收录，可直接无损播放" else "已提交后台补全入库"
                    },
                    errorMessage = result.errorMessage,
                    jellyfinItemId = result.jellyfinItemId,
                    createdAtMs = now,
                    updatedAtMs = now
                )
                upsertChartImportTask(taskItem, replaceTaskId = replaceTaskId)

                updateChartTrackInSelected(trackKey, title, artist) { cur ->
                    cur.copy(
                        jellyfinItemId = result.jellyfinItemId ?: cur.jellyfinItemId,
                        importStatus = result.status,
                        importTaskId = resolvedTaskId,
                        importMessage = result.errorMessage.ifBlank { result.message }.takeIf { it.isNotBlank() }
                    )
                }

                val toastText = when {
                    result.alreadyInLibrary || result.status == ChartImportStatus.DONE ->
                        "《$title》已在曲库中，现在可直接无损播放"
                    result.status == ChartImportStatus.NEEDS_REVIEW ->
                        result.message.ifBlank { "《$title》需人工审核确认（已记录到补全进度）" }
                    result.status == ChartImportStatus.FAILED ->
                        "《$title》补全失败：${result.errorMessage.ifBlank { result.message }}"
                    else ->
                        result.message.ifBlank { "已提交《$title》补全任务，可在「补全进度」查看实时阶段" }
                }
                showToast(toastText)

                if (result.taskId.isNotBlank() && result.status.isInFlight) {
                    startPollingChartImportTask(
                        config = cfg,
                        taskId = result.taskId,
                        trackKey = trackKey,
                        trackTitle = title
                    )
                }
            },
            onFailure = { err ->
                updateChartTrackInSelected(trackKey, title, artist) {
                    it.copy(importStatus = ChartImportStatus.NONE, importProgress = null, importMessage = null)
                }
                showToast("提交补全失败：${err.message ?: "请稍后重试"}")
            }
        )
    }
}

private fun KtvViewModel.upsertChartImportTask(
    item: ChartImportTaskItem,
    replaceTaskId: String? = null
) {
    val cur = _chartHubState.value.importTasks
    val targetSongKey = MediaFileParser.normalizeSongKey(item.title, item.artist)
    val filtered = cur.filterNot { existing ->
        existing.taskId == item.taskId ||
            (replaceTaskId != null && existing.taskId == replaceTaskId) ||
            MediaFileParser.normalizeSongKey(existing.title, existing.artist) == targetSongKey
    }
    val nextList = (listOf(item) + filtered).take(80)
    _chartHubState.value = _chartHubState.value.copy(importTasks = nextList)
    persistChartImportTasks(nextList)
}

private fun KtvViewModel.updateChartImportTaskById(
    taskId: String,
    transform: (ChartImportTaskItem) -> ChartImportTaskItem
) {
    val cur = _chartHubState.value.importTasks
    if (cur.none { it.taskId == taskId }) return
    val next = cur.map { if (it.taskId == taskId) transform(it) else it }
    _chartHubState.value = _chartHubState.value.copy(importTasks = next)
    persistChartImportTasks(next)
}

fun KtvViewModel.refreshAllChartImportTasks(silentIfEmpty: Boolean = false) {
    val cfg = settings.value.chartBridgeConfig
    if (!cfg.isConfigured) return
    val inFlight = _chartHubState.value.importTasks.filter {
        it.taskId.isNotBlank() && !it.taskId.startsWith("local_") &&
            (it.status.isInFlight || it.status == ChartImportStatus.NEEDS_REVIEW)
    }
    if (inFlight.isEmpty()) {
        if (!silentIfEmpty) showToast("当前没有进行中的补全任务")
        return
    }
    _chartHubState.value = _chartHubState.value.copy(isRefreshingImportTasks = true)
    viewModelScope.launch {
        var updatedCount = 0
        inFlight.forEach { task ->
            val poll = chartBridgeClient.pollImportTask(cfg, task.taskId).getOrNull() ?: return@forEach
            updatedCount++
            applyPollResultToState(task.taskId, task.trackKey, task.title, task.artist, poll)
            if (poll.status.isInFlight && !chartImportPollJobs.containsKey(task.taskId)) {
                startPollingChartImportTask(cfg, task.taskId, task.trackKey, task.title)
            }
        }
        _chartHubState.value = _chartHubState.value.copy(isRefreshingImportTasks = false)
        if (!silentIfEmpty) {
            showToast("已刷新 $updatedCount 个补全任务的最新进度")
        }
    }
}

fun KtvViewModel.clearFinishedChartImportTasks() {
    val cur = _chartHubState.value.importTasks
    val remaining = cur.filter { it.status.isInFlight }
    val removed = cur.size - remaining.size
    if (removed <= 0) {
        showToast("暂无可清理的已完成或异常记录")
        return
    }
    _chartHubState.value = _chartHubState.value.copy(importTasks = remaining)
    persistChartImportTasks(remaining)
    showToast("已清理 $removed 条历史记录")
}

private fun KtvViewModel.startPollingChartImportTask(
    config: ChartBridgeConfig,
    taskId: String,
    trackKey: String,
    trackTitle: String
) {
    if (taskId.isBlank() || taskId.startsWith("local_")) return
    chartImportPollJobs[taskId]?.cancel()
    chartImportPollJobs[taskId] = viewModelScope.launch {
        try {
            repeat(60) { attempt ->
                delay(if (attempt < 15) 3_000L else 5_000L)
                val poll = chartBridgeClient.pollImportTask(config, taskId).getOrNull() ?: return@repeat
                val taskRef = _chartHubState.value.importTasks.firstOrNull { it.taskId == taskId }
                applyPollResultToState(
                    taskId = taskId,
                    trackKey = trackKey,
                    trackTitle = taskRef?.title ?: trackTitle,
                    trackArtist = taskRef?.artist.orEmpty(),
                    poll = poll
                )
                when (poll.status) {
                    ChartImportStatus.DONE -> {
                        showToast("《$trackTitle》补全入库完成，已解锁无损播放")
                        return@launch
                    }
                    ChartImportStatus.NEEDS_REVIEW -> {
                        showToast("《$trackTitle》需要服务端审核确认")
                        return@launch
                    }
                    ChartImportStatus.FAILED -> {
                        val reason = poll.errorMessage ?: poll.message ?: "未找到可用音源"
                        showToast("《$trackTitle》补全失败：$reason")
                        return@launch
                    }
                    ChartImportStatus.NONE -> {
                        if (!poll.message.isNullOrBlank()) {
                            showToast("《$trackTitle》：${poll.message}")
                        }
                        return@launch
                    }
                    ChartImportStatus.PENDING,
                    ChartImportStatus.DOWNLOADING,
                    ChartImportStatus.TAGGING,
                    ChartImportStatus.MOVING,
                    ChartImportStatus.SCANNING -> Unit
                }
            }
        } finally {
            chartImportPollJobs.remove(taskId)
        }
    }
}

private fun KtvViewModel.applyPollResultToState(
    taskId: String,
    trackKey: String,
    trackTitle: String,
    trackArtist: String,
    poll: com.example.data.model.ChartImportPollResult
) {
    val now = System.currentTimeMillis()
    updateChartImportTaskById(taskId) { cur ->
        cur.copy(
            status = if (poll.status != ChartImportStatus.NONE) poll.status else cur.status,
            progress = poll.progress ?: if (poll.status == ChartImportStatus.DONE) 100 else cur.progress,
            jellyfinItemId = poll.jellyfinItemId ?: cur.jellyfinItemId,
            message = poll.message ?: cur.message,
            errorMessage = poll.errorMessage ?: if (poll.status != ChartImportStatus.FAILED) "" else cur.errorMessage,
            updatedAtMs = now
        )
    }
    updateChartTrackInSelected(trackKey, trackTitle, trackArtist) { cur ->
        cur.copy(
            jellyfinItemId = poll.jellyfinItemId ?: cur.jellyfinItemId,
            importStatus = if (poll.status != ChartImportStatus.NONE) poll.status else cur.importStatus,
            importProgress = poll.progress ?: cur.importProgress,
            importMessage = poll.errorMessage ?: poll.message ?: cur.importMessage
        )
    }
}

private fun KtvViewModel.updateChartTrackInSelected(
    trackKey: String,
    title: String,
    artist: String,
    transform: (MusicChartTrack) -> MusicChartTrack
) {
    val curDetail = _chartHubState.value.selectedChart ?: return
    val targetNorm = MediaFileParser.normalizeSongKey(title, artist)
    val updatedTracks = curDetail.tracks.map { track ->
        val matches = track.uniqueKey == trackKey ||
            (targetNorm.isNotBlank() && MediaFileParser.normalizeSongKey(track.title, track.artist) == targetNorm)
        if (matches) transform(track) else track
    }
    val nextMatched = updatedTracks.count { !it.jellyfinItemId.isNullOrBlank() }
    val updatedDetail = curDetail.copy(
        tracks = updatedTracks,
        matchedCount = maxOf(curDetail.matchedCount, nextMatched)
    )
    val updatedSummaries = _chartHubState.value.charts.map { summary ->
        if (summary.id == updatedDetail.id) {
            summary.copy(matchedCount = updatedDetail.effectiveMatchedCount)
        } else {
            summary
        }
    }
    _chartHubState.value = _chartHubState.value.copy(
        charts = updatedSummaries,
        selectedChart = updatedDetail
    )
}

fun KtvViewModel.syncChartMatchedToJellyfinPlaylist() {
    val jfCfg = settings.value.jellyfinConfig
    val detail = _chartHubState.value.selectedChart ?: return
    if (!jfCfg.isConfigured) {
        showToast("请先在设置中配置 Jellyfin 服务")
        return
    }
    val matchedIds = detail.tracks
        .mapNotNull { it.jellyfinItemId?.trim()?.takeIf { id -> id.isNotEmpty() } }
        .distinct()
    if (matchedIds.isEmpty()) {
        showToast("该榜单暂无已入库 Jellyfin 的曲目，无法创建歌单")
        return
    }
    if (_chartHubState.value.isSyncingPlaylist) return
    _chartHubState.value = _chartHubState.value.copy(isSyncingPlaylist = true)

    viewModelScope.launch {
        val playlistName = "榜单 · ${detail.name}"
        val overview = buildString {
            append("来自 ")
            append(detail.source.ifBlank { "热门榜单" })
            if (detail.updatedAt.isNotBlank()) {
                append(" · 更新于 ")
                append(detail.updatedAt)
            }
            append(" · 收录 ${matchedIds.size} 首")
        }
        jellyfinClient.createPlaylist(
            config = jfCfg,
            name = playlistName,
            initialTrackIds = matchedIds,
            isPublic = false,
            overview = overview
        ).fold(
            onSuccess = { created ->
                val refreshed = jellyfinClient.fetchPlaylists(jfCfg, limit = 80).getOrNull()
                _musicState.value = _musicState.value.copy(
                    playlists = refreshed ?: (listOf(created) + _musicState.value.playlists.filterNot { it.id == created.id })
                )
                _chartHubState.value = _chartHubState.value.copy(isSyncingPlaylist = false)
                showToast("已创建私有歌单「$playlistName」（共 ${matchedIds.size} 首）")
            },
            onFailure = { err ->
                _chartHubState.value = _chartHubState.value.copy(isSyncingPlaylist = false)
                showToast("同步歌单失败：${err.message ?: "请稍后重试"}")
            }
        )
    }
}
