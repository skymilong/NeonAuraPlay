package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.data.model.AppMode
import com.example.data.model.ChartBridgeConfig
import com.example.data.model.ChartHubUiState
import com.example.data.model.ChartImportMetadata
import com.example.data.model.ChartImportReviewType
import com.example.data.model.ChartImportStatus
import com.example.data.model.ChartImportSuggestion
import com.example.data.model.ChartImportTaskItem
import com.example.data.model.JellyfinTrack
import com.example.data.model.MediaFileParser
import com.example.data.model.MusicChartDetail
import com.example.data.model.MusicChartSummary
import com.example.data.model.MusicChartTrack
import com.example.data.model.ServiceTestState
import com.example.data.network.ChartBridgeClient
import com.example.data.network.ExternalSearchEndpointUnavailableException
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
                    put("reviewType", task.reviewType.wireValue)
                    put("existingLibraryPath", task.existingLibraryPath)
                    task.reviewMeta?.let { meta ->
                        put(
                            "reviewMeta",
                            JSONObject().apply {
                                put("title", meta.title)
                                put("artist", meta.artist)
                                put("album", meta.album)
                            }
                        )
                    }
                    task.reviewSuggestion?.let { suggestion ->
                        put(
                            "reviewSuggestion",
                            JSONObject().apply {
                                put("title", suggestion.title)
                                put("artist", suggestion.artist)
                                put("album", suggestion.album)
                                if (suggestion.confidence != null) put("confidence", suggestion.confidence)
                                put("reason", suggestion.reason)
                            }
                        )
                    }
                    put("createdAtMs", task.createdAtMs)
                    put("updatedAtMs", task.updatedAtMs)
                    if (task.isReplaceSource) put("isReplaceSource", true)
                    if (!task.replaceTargetTrackId.isNullOrBlank()) {
                        put("replaceTargetTrackId", task.replaceTargetTrackId)
                    }
                    if (!task.replaceTargetContainer.isNullOrBlank()) {
                        put("replaceTargetContainer", task.replaceTargetContainer)
                    }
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
                    val reviewMetaObj = obj.optJSONObject("reviewMeta")
                    val reviewMeta = reviewMetaObj?.let { m ->
                        ChartImportMetadata(
                            title = m.optString("title").trim(),
                            artist = m.optString("artist").trim(),
                            album = m.optString("album").trim()
                        ).takeIf { it.hasAnyField }
                    }
                    val reviewSugObj = obj.optJSONObject("reviewSuggestion")
                    val reviewSuggestion = reviewSugObj?.let { s ->
                        val conf = if (s.has("confidence") && !s.isNull("confidence")) s.optDouble("confidence") else null
                        ChartImportSuggestion(
                            title = s.optString("title").trim(),
                            artist = s.optString("artist").trim(),
                            album = s.optString("album").trim(),
                            confidence = conf?.takeIf { !it.isNaN() },
                            reason = s.optString("reason").trim()
                        ).takeIf { it.hasAnyField }
                    }
                    val safeStatus = if (!jfId.isNullOrBlank() && parsedStatus != ChartImportStatus.FAILED && parsedStatus != ChartImportStatus.CANCELED) {
                        ChartImportStatus.DONE
                    } else {
                        parsedStatus
                    }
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
                            status = safeStatus,
                            progress = if (obj.has("progress") && !obj.isNull("progress")) obj.optInt("progress") else null,
                            message = obj.optString("message").trim(),
                            errorMessage = obj.optString("errorMessage").trim(),
                            jellyfinItemId = jfId,
                            reviewType = ChartImportReviewType.fromWire(obj.optString("reviewType")),
                            existingLibraryPath = obj.optString("existingLibraryPath").trim(),
                            reviewMeta = reviewMeta,
                            reviewSuggestion = reviewSuggestion,
                            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                            updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()),
                            isReplaceSource = obj.optBoolean("isReplaceSource", false),
                            replaceTargetTrackId = obj.optString("replaceTargetTrackId").trim().takeIf { it.isNotEmpty() },
                            replaceTargetContainer = obj.optString("replaceTargetContainer").trim().takeIf { it.isNotEmpty() }
                        )
                    )
                }
            }.take(MAX_TASKS)
        }.getOrDefault(emptyList())
    }
}

/**
 * Pure matching helper used when music-bridge marks a track `done` before returning its
 * `jellyfinItemId`, or when resolving a chart track directly against Jellyfin search results.
 */
object ChartTrackMatchHelper {
    private fun normalizeTitle(raw: String): String =
        raw.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "")

    private fun normalizeBaseTitle(raw: String): String {
        val stripped = raw
            .replace(Regex("[（(][^）)]*(?:live|版|remix|feat|ft\\.|伴奏|纯音乐|dj)[^）)]*[)）]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*-\\s*(?:live|remix).*$", RegexOption.IGNORE_CASE), "")
        return normalizeTitle(stripped).ifEmpty { normalizeTitle(raw) }
    }

    private fun extractArtistTokens(raw: String): List<String> =
        raw.split('/', ',', '、', '&', '×', ';', '，')
            .map { it.trim().lowercase().replace("未知歌手", "").replace(Regex("[^\\p{L}\\p{N}]"), "") }
            .filter { it.isNotEmpty() }

    private fun extractVariantMarkers(raw: String): Set<String> {
        val lower = raw.lowercase()
        return buildSet {
            if (lower.contains("live") || lower.contains("现场")) add("live")
            if (lower.contains("remix")) add("remix")
            if (Regex("(?<![a-z])dj(?![a-z])").containsMatchIn(lower)) add("dj")
            if (lower.contains("伴奏") || lower.contains("instrumental")) add("instrumental")
            if (lower.contains("纯音乐")) add("pure")
            if (lower.contains("acoustic") || lower.contains("不插电")) add("acoustic")
            if (lower.contains("翻唱") || lower.contains("cover")) add("cover")
            if (lower.contains("demo")) add("demo")
        }
    }

    private fun containsCjk(text: String): Boolean =
        text.any { ch -> Character.UnicodeScript.of(ch.code) == Character.UnicodeScript.HAN }

    /**
     * Checks whether two artist strings refer to the same or overlapping artist(s).
     * Returns 40 for exact artist token match, 30 for meaningful substring overlap (>= 2 chars),
     * or 0 when they have no artist overlap.
     */
    fun artistMatchScore(targetArtist: String, candidateArtist: String): Int {
        val targetArtists = extractArtistTokens(targetArtist)
        val candArtists = extractArtistTokens(candidateArtist)
        if (targetArtists.isEmpty() || candArtists.isEmpty()) return 0
        if (targetArtists.any { ta -> candArtists.any { ca -> ca == ta } }) return 40
        val hasMeaningfulSubstring = targetArtists.any { ta ->
            candArtists.any { ca ->
                val shorterLen = minOf(ta.length, ca.length)
                shorterLen >= 2 && (ca.contains(ta) || ta.contains(ca))
            }
        }
        return if (hasMeaningfulSubstring) 30 else 0
    }

    /**
     * Guard against server-side title-only false positives (e.g. a cover by "懵懵的柳叶琴"
     * being linked to "陈粒" solely because both are titled "易燃易爆炸").
     * Still permits legitimate cross-script aliases like "周杰伦" <-> "Jay Chou".
     */
    fun isServerMatchArtistConflict(externalArtist: String, localArtist: String): Boolean {
        val extTokens = extractArtistTokens(externalArtist)
        val localTokens = extractArtistTokens(localArtist)
        if (extTokens.isEmpty() || localTokens.isEmpty()) return false
        if (artistMatchScore(externalArtist, localArtist) > 0) return false
        val extCjk = containsCjk(externalArtist)
        val localCjk = containsCjk(localArtist)
        // Same script (both Chinese/CJK or both non-CJK) with zero artist overlap => distinct artists
        return extCjk == localCjk
    }

    fun findBestJellyfinMatch(
        targetTitle: String,
        targetArtist: String,
        candidates: List<JellyfinTrack>
    ): JellyfinTrack? {
        val cleanTitle = normalizeTitle(targetTitle)
        if (cleanTitle.isEmpty()) return null
        val baseTitle = normalizeBaseTitle(targetTitle)
        val targetArtists = extractArtistTokens(targetArtist)
        val targetVariants = extractVariantMarkers(targetTitle)

        var bestTrack: JellyfinTrack? = null
        var bestScore = 0

        for (candidate in candidates) {
            if (candidate.isAudiobook || candidate.isChartPreview) continue
            val candTitle = normalizeTitle(candidate.title)
            val candBaseTitle = normalizeBaseTitle(candidate.title)
            if (candTitle.isEmpty()) continue

            // Never conflate Studio vs Live / Remix / 伴奏 / DJ / Cover variants
            val candVariants = extractVariantMarkers(candidate.title)
            if (targetVariants != candVariants) continue

            val titleScore = when {
                candTitle == cleanTitle -> 60
                candBaseTitle == baseTitle && baseTitle.length >= 2 -> 50
                (candTitle.contains(cleanTitle) || cleanTitle.contains(candTitle)) &&
                    minOf(candTitle.length, cleanTitle.length) >= 2 -> 35
                else -> 0
            }
            if (titleScore == 0) continue

            val candArtists = extractArtistTokens(candidate.artist)
            val artistScore = when {
                targetArtists.isEmpty() && candArtists.isEmpty() -> {
                    // Only allow artist-less matching on exact title
                    if (titleScore == 60) 20 else continue
                }
                targetArtists.isEmpty() || candArtists.isEmpty() -> {
                    // One side specifies an artist while the other is unknown -> do not falsely mark as existing
                    continue
                }
                else -> {
                    val score = artistMatchScore(targetArtist, candidate.artist)
                    // Strict artist requirement: same title with a different artist is NOT the same song!
                    if (score == 0) continue
                    score
                }
            }

            // Require exact artist match when title is only a fuzzy substring
            if (titleScore < 50 && artistScore < 40) continue

            val total = titleScore + artistScore
            if (total > bestScore) {
                bestScore = total
                bestTrack = candidate
            }
        }
        return if (bestScore >= 75) bestTrack else null
    }

    /**
     * Returns an existing import task that should block duplicate submission for the same song
     * (in-flight, already done, or pending manual review). Failed tasks do NOT block retries.
     */
    fun findBlockingExistingImportTask(
        tasks: List<ChartImportTaskItem>,
        title: String,
        artist: String,
        sourceRef: String? = null
    ): ChartImportTaskItem? {
        val targetNorm = MediaFileParser.normalizeSongKey(title, artist)
        val cleanRef = sourceRef?.trim().orEmpty()
        return tasks.firstOrNull { task ->
            val blocksDuplicate = task.status.isInFlight ||
                task.status == ChartImportStatus.DONE ||
                task.status == ChartImportStatus.NEEDS_REVIEW
            if (!blocksDuplicate) return@firstOrNull false
            val matchesRef = cleanRef.isNotEmpty() &&
                !task.sourceRef.isNullOrBlank() &&
                task.sourceRef.trim().equals(cleanRef, ignoreCase = true)
            val matchesSong = targetNorm.isNotBlank() &&
                MediaFileParser.normalizeSongKey(task.title, task.artist) == targetNorm
            matchesRef || matchesSong
        }
    }
}

/**
 * Pure, unit-testable playback queue operations implementing mainstream music player semantics:
 * - Single search click: insert after current track & play immediately (or jump if already present),
 *   preserving the user's existing playback queue.
 * - Add to queue ("下一首播放"): insert/move right after current track without duplicates.
 * - Preview-to-lossless hot swap: seamlessly replace chart preview entries in-place when import finishes.
 */
object MusicQueueOperations {
    data class PreviewReplacementResult(
        val queue: List<JellyfinTrack>,
        val currentIndex: Int,
        val replacedAny: Boolean,
        val replacedCurrent: Boolean
    )

    fun insertAndPlay(
        queue: List<JellyfinTrack>,
        currentIndex: Int,
        track: JellyfinTrack
    ): Pair<List<JellyfinTrack>, Int> {
        if (queue.isEmpty()) return listOf(track) to 0
        val existingIdx = queue.indexOfFirst { it.id == track.id }
        if (existingIdx >= 0) {
            return queue to existingIdx
        }
        val insertIdx = if (currentIndex in queue.indices) currentIndex + 1 else 0
        val mutable = queue.toMutableList()
        mutable.add(insertIdx, track)
        return mutable to insertIdx
    }

    fun insertNextUp(
        queue: List<JellyfinTrack>,
        currentIndex: Int,
        track: JellyfinTrack
    ): Pair<List<JellyfinTrack>, Int> {
        if (queue.isEmpty()) return listOf(track) to 0
        if (currentIndex in queue.indices && queue[currentIndex].id == track.id) {
            return queue to currentIndex
        }
        val mutable = queue.toMutableList()
        var adjustedCur = currentIndex
        val existingIdx = mutable.indexOfFirst { it.id == track.id }
        if (existingIdx >= 0) {
            mutable.removeAt(existingIdx)
            if (existingIdx < adjustedCur) {
                adjustedCur--
            }
        }
        val insertIdx = if (adjustedCur in mutable.indices) adjustedCur + 1 else mutable.size
        mutable.add(insertIdx.coerceIn(0, mutable.size), track)
        return mutable to adjustedCur.coerceIn(0, mutable.lastIndex)
    }

    fun replaceMatchingPreviewInQueue(
        queue: List<JellyfinTrack>,
        currentIndex: Int,
        targetSongKey: String,
        losslessTrack: JellyfinTrack
    ): PreviewReplacementResult {
        if (queue.isEmpty() || targetSongKey.isBlank()) {
            return PreviewReplacementResult(queue, currentIndex, replacedAny = false, replacedCurrent = false)
        }
        var replacedAny = false
        var replacedCurrent = false
        val nextQueue = queue.mapIndexed { idx, item ->
            val matchesPreview = item.isChartPreview &&
                MediaFileParser.normalizeSongKey(item.title, item.artist) == targetSongKey
            if (matchesPreview) {
                replacedAny = true
                if (idx == currentIndex) replacedCurrent = true
                losslessTrack
            } else {
                item
            }
        }
        return PreviewReplacementResult(
            queue = nextQueue,
            currentIndex = currentIndex,
            replacedAny = replacedAny,
            replacedCurrent = replacedCurrent
        )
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
    chartDetailLoadJob?.cancel()
    val cacheKey = MediaCacheKeys.chartKey(cfg.baseUrl, summary.id)
    val cached = chartDetailCache.get(cacheKey)
    if (cached != null) {
        val enriched = enrichChartWithLocalAndTaskState(cached.detail)
        _chartHubState.value = _chartHubState.value.copy(
            showImportTasksScreen = false,
            selectedChart = enriched,
            isLoadingDetail = false,
            detailError = null,
            onlyMatchedFilter = false
        )
        if (!chartDetailCache.isStale(cached)) return
        // Stale-while-revalidate quietly in the background
        fetchChartDetailInternal(cfg, summary.id, forceRefresh = false, silentBackground = true)
        return
    }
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
    fetchChartDetailInternal(cfg, summary.id, forceRefresh = false, silentBackground = false)
}

fun KtvViewModel.refreshSelectedChart() {
    val cfg = settings.value.chartBridgeConfig
    val activeId = _chartHubState.value.selectedChart?.id ?: return
    if (!cfg.isConfigured) return
    chartDetailCache.remove(MediaCacheKeys.chartKey(cfg.baseUrl, activeId))
    _chartHubState.value = _chartHubState.value.copy(
        isLoadingDetail = true,
        detailError = null
    )
    fetchChartDetailInternal(cfg, activeId, forceRefresh = true, silentBackground = false)
}

fun KtvViewModel.closeMusicChart() {
    chartDetailLoadJob?.cancel()
    chartDetailLoadEpoch.incrementAndGet()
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
    forceRefresh: Boolean,
    silentBackground: Boolean = false
) {
    chartDetailLoadJob?.cancel()
    val requestEpoch = chartDetailLoadEpoch.incrementAndGet()
    chartDetailLoadJob = viewModelScope.launch {
        chartBridgeClient.fetchChartDetail(cfg, chartId, forceRefresh = forceRefresh).fold(
            onSuccess = { detail ->
                chartDetailCache.put(
                    MediaCacheKeys.chartKey(cfg.baseUrl, chartId),
                    CachedChartDetailEntry(detail = detail)
                )
                if (chartDetailLoadEpoch.get() != requestEpoch) return@fold
                if (_chartHubState.value.selectedChart?.id != chartId) return@fold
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
                if (chartDetailLoadEpoch.get() != requestEpoch) return@fold
                if (_chartHubState.value.selectedChart?.id != chartId) return@fold
                if (!silentBackground) {
                    _chartHubState.value = _chartHubState.value.copy(
                        isLoadingDetail = false,
                        detailError = err.message ?: "加载榜单详情失败"
                    )
                }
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

internal suspend fun KtvViewModel.resolveTrackFromJellyfinServer(
    title: String,
    artist: String,
    album: String = "",
    durationMs: Long = 0L,
    coverUrl: String? = null,
    preferredItemId: String? = null
): JellyfinTrack? {
    val jfCfg = settings.value.jellyfinConfig
    if (!jfCfg.isConfigured) return null
    val favIds = _musicState.value.favoriteTracks.map { it.id }.toSet()

    // 1. If we already have a Jellyfin ItemId, build lossless stream (resolving token if needed)
    val cleanId = preferredItemId?.trim()
    if (!cleanId.isNullOrEmpty()) {
        val existing = (_musicState.value.tracks + _musicState.value.dailyPicks + _musicState.value.favoriteTracks)
            .firstOrNull { it.id == cleanId && !it.isChartPreview }
        if (existing != null) {
            return existing.copy(isFavorite = existing.isFavorite || cleanId in favIds)
        }
        jellyfinClient.buildDirectTrackResolved(
            config = jfCfg,
            itemId = cleanId,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            fallbackImageUrl = coverUrl,
            isFavorite = cleanId in favIds
        )?.let { return it }
    }

    // 2. Live Jellyfin search fallback (handles completed imports whose jellyfinItemId was not yet returned)
    val selectedLibId = _musicState.value.selectedLibraryId
    val primaryCandidates = jellyfinClient.fetchTracks(
        config = jfCfg,
        parentId = selectedLibId,
        searchTerm = title.trim(),
        limit = 25
    ).getOrDefault(emptyList())
    val matchedPrimary = ChartTrackMatchHelper.findBestJellyfinMatch(title, artist, primaryCandidates)
    if (matchedPrimary != null) {
        return matchedPrimary.copy(isFavorite = matchedPrimary.isFavorite || matchedPrimary.id in favIds)
    }

    // 3. Retry across all Jellyfin music libraries if active library filter missed it
    if (!selectedLibId.isNullOrBlank()) {
        val globalCandidates = jellyfinClient.fetchTracks(
            config = jfCfg,
            parentId = null,
            searchTerm = title.trim(),
            limit = 25
        ).getOrDefault(emptyList())
        val matchedGlobal = ChartTrackMatchHelper.findBestJellyfinMatch(title, artist, globalCandidates)
        if (matchedGlobal != null) {
            return matchedGlobal.copy(isFavorite = matchedGlobal.isFavorite || matchedGlobal.id in favIds)
        }
    }

    return null
}

internal fun KtvViewModel.backfillResolvedJellyfinId(
    trackKey: String,
    title: String,
    artist: String,
    jellyfinItemId: String,
    taskId: String? = null
) {
    val cleanId = jellyfinItemId.trim()
    if (cleanId.isEmpty()) return
    updateChartTrackInSelected(trackKey, title, artist) { cur ->
        cur.copy(
            jellyfinItemId = cleanId,
            importStatus = ChartImportStatus.DONE
        )
    }
    val targetNorm = MediaFileParser.normalizeSongKey(title, artist)
    val curTasks = _chartHubState.value.importTasks
    var changed = false
    val nextTasks = curTasks.map { t ->
        val matches = (taskId != null && t.taskId == taskId) ||
            (targetNorm.isNotBlank() && MediaFileParser.normalizeSongKey(t.title, t.artist) == targetNorm)
        if (matches && t.jellyfinItemId != cleanId) {
            changed = true
            t.copy(
                jellyfinItemId = cleanId,
                status = ChartImportStatus.DONE,
                progress = 100,
                updatedAtMs = System.currentTimeMillis()
            )
        } else {
            t
        }
    }
    if (changed) {
        _chartHubState.value = _chartHubState.value.copy(importTasks = nextTasks)
        persistChartImportTasks(nextTasks)
    }
}

fun KtvViewModel.playChartTrack(chartTrack: MusicChartTrack) {
    val detail = _chartHubState.value.selectedChart
    val resolvedTarget = resolvePlayableChartTrack(chartTrack)
    if (resolvedTarget != null) {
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
        return
    }

    // Fallback: if track is marked matched/DONE (or Jellyfin is configured), actively resolve via Jellyfin API
    val jfCfg = settings.value.jellyfinConfig
    if (!jfCfg.isConfigured) {
        showToast(
            if (chartTrack.isMatchedInLibrary) "请先在设置中连接 Jellyfin 服务，即可无损直连播放"
            else "《${chartTrack.title}》暂未入库，请点击右侧「补全」提交下载入库"
        )
        return
    }

    if (!chartTrack.isMatchedInLibrary) {
        showToast("《${chartTrack.title}》暂未入库，请点击右侧「补全」提交下载入库")
        return
    }

    viewModelScope.launch {
        val found = resolveTrackFromJellyfinServer(
            title = chartTrack.title,
            artist = chartTrack.artist,
            album = chartTrack.album,
            durationMs = chartTrack.durationMs,
            coverUrl = chartTrack.coverUrl,
            preferredItemId = chartTrack.jellyfinItemId
        )
        if (found != null) {
            backfillResolvedJellyfinId(
                trackKey = chartTrack.uniqueKey,
                title = chartTrack.title,
                artist = chartTrack.artist,
                jellyfinItemId = found.id,
                taskId = chartTrack.importTaskId
            )
            val filterMatched = _chartHubState.value.onlyMatchedFilter
            val latestDetail = _chartHubState.value.selectedChart
            val sourceTracks = latestDetail?.tracks.orEmpty().let { list ->
                if (filterMatched) list.filter { it.isMatchedInLibrary } else list
            }
            val playableQueue = sourceTracks.mapNotNull { t ->
                if (t.uniqueKey == chartTrack.uniqueKey) found else resolvePlayableChartTrack(t)
            }
            val finalQueue = if (playableQueue.any { it.id == found.id }) playableQueue else listOf(found)
            playJellyfinTrack(track = found, contextList = finalQueue, resumeIfAvailable = false)
        } else {
            showToast("《${chartTrack.title}》刚完成入库，Jellyfin 媒体库仍在刷新索引，请稍等几秒再试或点右上角刷新")
        }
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
        val doneWithoutId = sourceTracks.firstOrNull { it.isMatchedInLibrary && it.jellyfinItemId.isNullOrBlank() }
        if (doneWithoutId != null && settings.value.jellyfinConfig.isConfigured) {
            playChartTrack(doneWithoutId)
            return
        }
        showToast(
            if (onlyMatched) "该榜单当前暂无已入库曲目，可先点击「补全」入库"
            else "该榜单暂无可播放曲目，请先点击「补全」提交入库"
        )
        return
    }
    playJellyfinTrack(
        track = playableQueue.first(),
        contextList = playableQueue,
        resumeIfAvailable = false
    )
}

fun KtvViewModel.playCompletedImportTask(task: ChartImportTaskItem) {
    val jfCfg = settings.value.jellyfinConfig
    if (!jfCfg.isConfigured) {
        showToast("请先在设置中配置 Jellyfin 服务")
        return
    }
    viewModelScope.launch {
        val track = resolveTrackFromJellyfinServer(
            title = task.title,
            artist = task.artist,
            album = task.album,
            coverUrl = task.coverUrl,
            preferredItemId = task.jellyfinItemId
        )
        if (track != null) {
            backfillResolvedJellyfinId(
                trackKey = task.trackKey,
                title = task.title,
                artist = task.artist,
                jellyfinItemId = track.id,
                taskId = task.taskId
            )
            playTrackFromSearch(track = track, resumeIfAvailable = false)
        } else {
            showToast("未在 Jellyfin 曲库检索到《${task.title}》，媒体库可能仍在扫描中，请稍后重试")
        }
    }
}

private suspend fun KtvViewModel.resolveCompletedImportAndAutoUpgrade(
    taskId: String,
    trackKey: String,
    title: String,
    artist: String,
    album: String,
    coverUrl: String?,
    preferredItemId: String?,
    maxAttempts: Int = 3
): Boolean {
    if (!settings.value.jellyfinConfig.isConfigured) return false
    var resolved: JellyfinTrack? = null
    for (attempt in 0 until maxAttempts) {
        if (attempt > 0) delay(2_500L)
        resolved = resolveTrackFromJellyfinServer(
            title = title,
            artist = artist,
            album = album,
            coverUrl = coverUrl,
            preferredItemId = preferredItemId
        )
        if (resolved != null) break
    }
    if (resolved == null) return false
    backfillResolvedJellyfinId(
        trackKey = trackKey,
        title = title,
        artist = artist,
        jellyfinItemId = resolved.id,
        taskId = taskId
    )
    return upgradeCurrentOrQueuedPreviewTrack(
        targetTitle = title,
        targetArtist = artist,
        losslessTrack = resolved
    )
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

internal fun KtvViewModel.setImportTaskBusy(taskId: String, busy: Boolean) {
    if (taskId.isBlank()) return
    val current = _chartHubState.value.busyTaskIds
    val next = if (busy) current + taskId else current - taskId
    if (next != current) {
        _chartHubState.value = _chartHubState.value.copy(busyTaskIds = next)
    }
}

fun KtvViewModel.retryChartImportTask(task: ChartImportTaskItem) {
    if (task.taskId in _chartHubState.value.busyTaskIds) return
    val cfg = settings.value.chartBridgeConfig
    if (!cfg.isConfigured) {
        showToast("请先在设置中配置榜单扩展服务")
        return
    }
    if (task.taskId.isBlank() || task.taskId.startsWith("local_")) {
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
        return
    }
    setImportTaskBusy(task.taskId, true)
    viewModelScope.launch {
        try {
            chartBridgeClient.retryImportTaskById(cfg, task.taskId).fold(
                onSuccess = { poll ->
                    applyPollResultToState(
                        taskId = task.taskId,
                        trackKey = task.trackKey,
                        trackTitle = task.title,
                        trackArtist = task.artist,
                        poll = poll
                    )
                    when {
                        poll.status == ChartImportStatus.DONE -> {
                            val switched = resolveCompletedImportAndAutoUpgrade(
                                taskId = task.taskId,
                                trackKey = task.trackKey,
                                title = task.title,
                                artist = task.artist,
                                album = task.album,
                                coverUrl = task.coverUrl,
                                preferredItemId = poll.jellyfinItemId ?: task.jellyfinItemId,
                                maxAttempts = 2
                            )
                            showToast(
                                if (switched) "《${task.title}》补全完成，已自动切换为无损音源"
                                else "《${task.title}》已完成入库"
                            )
                        }
                        poll.status.isInFlight -> {
                            startPollingChartImportTask(cfg, task.taskId, task.trackKey, task.title)
                        }
                        else -> Unit
                    }
                },
                onFailure = { err ->
                    val msg = err.message.orEmpty()
                    if (msg.contains("404") || msg.contains("不存在", ignoreCase = true)) {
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
                    } else {
                        showToast("重试补全失败：${msg.ifBlank { "请稍后重试" }}")
                    }
                }
            )
        } finally {
            setImportTaskBusy(task.taskId, false)
        }
    }
}

/**
 * Approves a `needs_review` (`metadata`) import task, optionally supplying edited `title`, `artist`, `album`.
 */
fun KtvViewModel.approveChartImportTask(
    task: ChartImportTaskItem,
    title: String? = null,
    artist: String? = null,
    album: String? = null
) {
    if (task.taskId in _chartHubState.value.busyTaskIds) return
    val cfg = settings.value.chartBridgeConfig
    if (!cfg.isConfigured) {
        showToast("请先在设置中配置榜单扩展服务")
        return
    }
    if (task.taskId.isBlank() || task.taskId.startsWith("local_")) {
        showToast("该任务缺少服务端 ID，请尝试重新提交补全")
        return
    }
    val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
    val cleanArtist = artist?.trim()?.takeIf { it.isNotEmpty() }
    val cleanAlbum = album?.trim()?.takeIf { it.isNotEmpty() }
    val effectiveTitle = cleanTitle ?: task.preferredReviewTitle
    val effectiveArtist = cleanArtist ?: task.preferredReviewArtist
    val effectiveAlbum = cleanAlbum ?: task.preferredReviewAlbum

    setImportTaskBusy(task.taskId, true)
    viewModelScope.launch {
        try {
            chartBridgeClient.approveImportTask(
                config = cfg,
                taskId = task.taskId,
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum
            ).fold(
                onSuccess = { poll ->
                    updateChartImportTaskById(task.taskId) { cur ->
                        cur.copy(
                            title = poll.meta?.title?.takeIf { it.isNotBlank() } ?: effectiveTitle,
                            artist = poll.meta?.artist?.takeIf { it.isNotBlank() } ?: effectiveArtist,
                            album = poll.meta?.album?.takeIf { it.isNotBlank() } ?: effectiveAlbum
                        )
                    }
                    applyPollResultToState(
                        taskId = task.taskId,
                        trackKey = task.trackKey,
                        trackTitle = effectiveTitle,
                        trackArtist = effectiveArtist,
                        poll = poll
                    )
                    when {
                        poll.status == ChartImportStatus.DONE -> {
                            val switched = resolveCompletedImportAndAutoUpgrade(
                                taskId = task.taskId,
                                trackKey = task.trackKey,
                                title = effectiveTitle,
                                artist = effectiveArtist,
                                album = effectiveAlbum,
                                coverUrl = task.coverUrl,
                                preferredItemId = poll.jellyfinItemId ?: task.jellyfinItemId,
                                maxAttempts = 3
                            )
                            showToast(
                                if (switched) "《$effectiveTitle》审核通过，已自动切换为无损音源"
                                else "《$effectiveTitle》审核通过，已入库无损曲库"
                            )
                        }
                        poll.status.isInFlight -> {
                            startPollingChartImportTask(cfg, task.taskId, task.trackKey, effectiveTitle)
                        }
                        poll.status == ChartImportStatus.NEEDS_REVIEW -> {
                            val detail = poll.errorMessage ?: poll.message ?: "请检查元数据或重名冲突"
                            showToast("《$effectiveTitle》仍需处理：$detail")
                        }
                        else -> Unit
                    }
                },
                onFailure = { err ->
                    showToast("审核入库失败：${err.message ?: "请稍后重试"}")
                }
            )
        } finally {
            setImportTaskBusy(task.taskId, false)
        }
    }
}

/**
 * Resolves a `needs_review` (`duplicate_conflict`) import task using `"replace"`, `"keep"`, or `"cancel"`.
 */
fun KtvViewModel.resolveChartImportConflict(
    task: ChartImportTaskItem,
    action: String,
    title: String? = null,
    artist: String? = null,
    album: String? = null
) {
    if (task.taskId in _chartHubState.value.busyTaskIds) return
    val cfg = settings.value.chartBridgeConfig
    if (!cfg.isConfigured) {
        showToast("请先在设置中配置榜单扩展服务")
        return
    }
    if (task.taskId.isBlank() || task.taskId.startsWith("local_")) {
        showToast("该任务缺少服务端 ID，请尝试重新提交补全")
        return
    }
    val cleanAction = action.trim().lowercase()
    val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
    val cleanArtist = artist?.trim()?.takeIf { it.isNotEmpty() }
    val cleanAlbum = album?.trim()?.takeIf { it.isNotEmpty() }
    val effectiveTitle = cleanTitle ?: task.preferredReviewTitle
    val effectiveArtist = cleanArtist ?: task.preferredReviewArtist
    val effectiveAlbum = cleanAlbum ?: task.preferredReviewAlbum

    setImportTaskBusy(task.taskId, true)
    viewModelScope.launch {
        try {
            chartBridgeClient.resolveImportConflict(
                config = cfg,
                taskId = task.taskId,
                action = cleanAction,
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum
            ).fold(
                onSuccess = { poll ->
                    if (cleanAction == "cancel" || poll.status == ChartImportStatus.CANCELED) {
                        chartImportPollJobs.remove(task.taskId)?.cancel()
                        applyPollResultToState(
                            taskId = task.taskId,
                            trackKey = task.trackKey,
                            trackTitle = task.title,
                            trackArtist = task.artist,
                            poll = poll.copy(status = ChartImportStatus.CANCELED)
                        )
                        return@fold
                    }
                    if (cleanAction == "keep") {
                        updateChartImportTaskById(task.taskId) { cur ->
                            cur.copy(
                                title = poll.meta?.title?.takeIf { it.isNotBlank() } ?: effectiveTitle,
                                artist = poll.meta?.artist?.takeIf { it.isNotBlank() } ?: effectiveArtist,
                                album = poll.meta?.album?.takeIf { it.isNotBlank() } ?: effectiveAlbum
                            )
                        }
                    }
                    applyPollResultToState(
                        taskId = task.taskId,
                        trackKey = task.trackKey,
                        trackTitle = effectiveTitle,
                        trackArtist = effectiveArtist,
                        poll = poll
                    )
                    when {
                        poll.status == ChartImportStatus.DONE -> {
                            val switched = resolveCompletedImportAndAutoUpgrade(
                                taskId = task.taskId,
                                trackKey = task.trackKey,
                                title = effectiveTitle,
                                artist = effectiveArtist,
                                album = effectiveAlbum,
                                coverUrl = task.coverUrl,
                                preferredItemId = poll.jellyfinItemId ?: task.jellyfinItemId,
                                maxAttempts = 3
                            )
                            val baseMsg = when (cleanAction) {
                                "replace" -> "《$effectiveTitle》已替换旧歌并保留原歌单引用"
                                "keep" -> "《$effectiveTitle》已改名保留两首并完成入库"
                                else -> "《$effectiveTitle》冲突处理完成"
                            }
                            showToast(if (switched) "$baseMsg，已切换无损音源" else baseMsg)
                        }
                        poll.status.isInFlight -> {
                            startPollingChartImportTask(cfg, task.taskId, task.trackKey, effectiveTitle)
                        }
                        else -> Unit
                    }
                },
                onFailure = { err ->
                    showToast("处理重名冲突失败：${err.message ?: "请稍后重试"}")
                }
            )
        } finally {
            setImportTaskBusy(task.taskId, false)
        }
    }
}

/**
 * Cancels an in-flight or `needs_review` import task (`POST /api/v1/requests/{taskId}/cancel`).
 */
fun KtvViewModel.cancelChartImportTask(task: ChartImportTaskItem) {
    if (task.taskId in _chartHubState.value.busyTaskIds) return
    val cfg = settings.value.chartBridgeConfig
    if (task.taskId.isBlank() || task.taskId.startsWith("local_") || !cfg.isConfigured) {
        chartImportPollJobs.remove(task.taskId)?.cancel()
        applyPollResultToState(
            taskId = task.taskId,
            trackKey = task.trackKey,
            trackTitle = task.title,
            trackArtist = task.artist,
            poll = com.example.data.model.ChartImportPollResult(
                taskId = task.taskId,
                status = ChartImportStatus.CANCELED,
                message = "已取消"
            )
        )
        return
    }
    setImportTaskBusy(task.taskId, true)
    viewModelScope.launch {
        try {
            chartBridgeClient.cancelImportTask(cfg, task.taskId).fold(
                onSuccess = { poll ->
                    chartImportPollJobs.remove(task.taskId)?.cancel()
                    applyPollResultToState(
                        taskId = task.taskId,
                        trackKey = task.trackKey,
                        trackTitle = task.title,
                        trackArtist = task.artist,
                        poll = poll.copy(status = ChartImportStatus.CANCELED)
                    )
                },
                onFailure = { err ->
                    showToast("取消任务失败：${err.message ?: "请稍后重试"}")
                }
            )
        } finally {
            setImportTaskBusy(task.taskId, false)
        }
    }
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
        showToast("《$title》正在${inFlightStatus.label}，请勿重复提交")
        return
    }

    // 1. Block duplicate submission if already tracked in importTasks (in-flight / done / needs_review)
    if (replaceTaskId == null) {
        val existingTask = ChartTrackMatchHelper.findBlockingExistingImportTask(
            tasks = _chartHubState.value.importTasks,
            title = title,
            artist = artist,
            sourceRef = sourceRef
        )
        if (existingTask != null) {
            updateChartTrackInSelected(trackKey, title, artist) { cur ->
                cur.copy(
                    jellyfinItemId = existingTask.jellyfinItemId ?: cur.jellyfinItemId,
                    importStatus = existingTask.status,
                    importProgress = existingTask.progress ?: cur.importProgress,
                    importTaskId = existingTask.taskId,
                    importMessage = existingTask.message.takeIf { it.isNotBlank() } ?: cur.importMessage
                )
            }
            val msg = when {
                existingTask.status == ChartImportStatus.DONE ->
                    "《$title》已补全入库，无需重复提交"
                existingTask.status == ChartImportStatus.NEEDS_REVIEW ->
                    "《$title》已提交且等待服务端审核，请在「补全进度」查看"
                else ->
                    "《$title》已在补全队列中（${existingTask.status.label}），请勿重复提交"
            }
            showToast(msg)
            return
        }

        // 2. Block duplicate submission if already present in loaded Jellyfin library
        val knownLocalTracks = (
            _musicSearchState.value.tracks +
                _musicState.value.tracks +
                _musicState.value.favoriteTracks +
                _musicState.value.dailyPicks
            ).filter { !it.isChartPreview }
        val localMatch = ChartTrackMatchHelper.findBestJellyfinMatch(title, artist, knownLocalTracks)
        if (localMatch != null) {
            backfillResolvedJellyfinId(
                trackKey = trackKey,
                title = title,
                artist = artist,
                jellyfinItemId = localMatch.id
            )
            showToast("《$title》已在 Jellyfin 曲库中，无需重复补全")
            return
        }
    }

    // 3. Atomic in-memory lock to block rapid double-tap duplicate POSTs
    val submitLockKey = MediaFileParser.normalizeSongKey(title, artist)
        .ifBlank { sourceRef?.trim().orEmpty() }
        .ifBlank { trackKey }
    if (!inFlightImportSubmitKeys.add(submitLockKey)) {
        showToast("《$title》正在提交中，请勿重复点击")
        return
    }

    updateChartTrackInSelected(trackKey, title, artist) {
        it.copy(importStatus = ChartImportStatus.PENDING, importProgress = null, importMessage = "提交中...")
    }

    viewModelScope.launch {
        try {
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

                    val isImmediatelyDone = result.alreadyInLibrary || result.status == ChartImportStatus.DONE
                    val autoSwitched = if (isImmediatelyDone) {
                        resolveCompletedImportAndAutoUpgrade(
                            taskId = resolvedTaskId,
                            trackKey = trackKey,
                            title = title,
                            artist = artist,
                            album = album,
                            coverUrl = coverUrl,
                            preferredItemId = result.jellyfinItemId,
                            maxAttempts = 1
                        )
                    } else {
                        false
                    }

                    val toastText: String? = when {
                        autoSwitched ->
                            "《$title》已在曲库中，已自动切换为无损音源"
                        result.status == ChartImportStatus.NEEDS_REVIEW ->
                            result.message.ifBlank { "《$title》需人工审核确认（已记录到补全进度）" }
                        result.status == ChartImportStatus.FAILED ->
                            "《$title》补全失败：${result.errorMessage.ifBlank { result.message }}"
                        else -> null // Button pill immediately switches to 排队中 / 下载中 / 已入库
                    }
                    if (!toastText.isNullOrBlank()) {
                        showToast(toastText)
                    }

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
        } finally {
            inFlightImportSubmitKeys.remove(submitLockKey)
        }
    }
}

internal fun KtvViewModel.upsertChartImportTask(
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
            if (poll.status == ChartImportStatus.DONE) {
                if (task.isReplaceSource) {
                    completeTrackSourceReplacement(cfg, task, poll.jellyfinItemId)
                } else {
                    val switched = resolveCompletedImportAndAutoUpgrade(
                        taskId = task.taskId,
                        trackKey = task.trackKey,
                        title = task.title,
                        artist = task.artist,
                        album = task.album,
                        coverUrl = task.coverUrl,
                        preferredItemId = poll.jellyfinItemId ?: task.jellyfinItemId,
                        maxAttempts = 2
                    )
                    if (switched) {
                        showToast("《${task.title}》补全完成，已自动切换为无损音源")
                    }
                }
            } else if (poll.status == ChartImportStatus.NEEDS_REVIEW && task.isReplaceSource) {
                val updatedTask = _chartHubState.value.importTasks.firstOrNull { it.taskId == task.taskId } ?: task
                if (updatedTask.effectiveReviewType == ChartImportReviewType.DUPLICATE_CONFLICT ||
                    !poll.existingLibraryPath.isNullOrBlank()
                ) {
                    autoResolveReplaceConflict(cfg, updatedTask)
                }
            } else if (poll.status.isInFlight && !chartImportPollJobs.containsKey(task.taskId)) {
                startPollingChartImportTask(cfg, task.taskId, task.trackKey, task.title)
            }
        }
        _chartHubState.value = _chartHubState.value.copy(isRefreshingImportTasks = false)
    }
}

fun KtvViewModel.clearFinishedChartImportTasks() {
    val cur = _chartHubState.value.importTasks
    val remaining = cur.filter { it.status.isInFlight }
    val removed = cur.size - remaining.size
    if (removed <= 0) return
    _chartHubState.value = _chartHubState.value.copy(importTasks = remaining)
    persistChartImportTasks(remaining)
}

internal fun KtvViewModel.startPollingChartImportTask(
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
                val latestTask = _chartHubState.value.importTasks.firstOrNull { it.taskId == taskId } ?: taskRef
                when (poll.status) {
                    ChartImportStatus.DONE -> {
                        if (latestTask?.isReplaceSource == true) {
                            completeTrackSourceReplacement(config, latestTask, poll.jellyfinItemId)
                            return@launch
                        }
                        val effectiveTitle = latestTask?.title ?: trackTitle
                        val switched = resolveCompletedImportAndAutoUpgrade(
                            taskId = taskId,
                            trackKey = trackKey,
                            title = effectiveTitle,
                            artist = latestTask?.artist.orEmpty(),
                            album = latestTask?.album.orEmpty(),
                            coverUrl = latestTask?.coverUrl,
                            preferredItemId = poll.jellyfinItemId ?: latestTask?.jellyfinItemId,
                            maxAttempts = 3
                        )
                        showToast(
                            if (switched) "《$effectiveTitle》补全完成，已自动切换为无损音源"
                            else "《$effectiveTitle》补全入库完成，已解锁无损播放"
                        )
                        return@launch
                    }
                    ChartImportStatus.NEEDS_REVIEW -> {
                        if (latestTask?.isReplaceSource == true &&
                            (latestTask.effectiveReviewType == ChartImportReviewType.DUPLICATE_CONFLICT ||
                                !poll.existingLibraryPath.isNullOrBlank())
                        ) {
                            autoResolveReplaceConflict(config, latestTask)
                            return@launch
                        }
                        showToast("《$trackTitle》需要服务端审核确认")
                        return@launch
                    }
                    ChartImportStatus.FAILED -> {
                        val reason = poll.errorMessage ?: poll.message ?: "未找到可用音源"
                        if (latestTask?.isReplaceSource == true) {
                            showToast("《$trackTitle》换源失败：$reason")
                        } else {
                            showToast("《$trackTitle》补全失败：$reason")
                        }
                        return@launch
                    }
                    ChartImportStatus.CANCELED -> {
                        showToast("《$trackTitle》任务已取消")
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

internal fun KtvViewModel.applyPollResultToState(
    taskId: String,
    trackKey: String,
    trackTitle: String,
    trackArtist: String,
    poll: com.example.data.model.ChartImportPollResult
) {
    val now = System.currentTimeMillis()
    updateChartImportTaskById(taskId) { cur ->
        val nextStatus = if (poll.status != ChartImportStatus.NONE) poll.status else cur.status
        val isReviewState = nextStatus == ChartImportStatus.NEEDS_REVIEW
        val nextReviewType = when {
            !isReviewState -> ChartImportReviewType.NONE
            poll.reviewType != ChartImportReviewType.NONE -> poll.reviewType
            else -> cur.reviewType
        }
        cur.copy(
            status = nextStatus,
            progress = poll.progress ?: if (nextStatus == ChartImportStatus.DONE) 100 else cur.progress,
            jellyfinItemId = poll.jellyfinItemId ?: cur.jellyfinItemId,
            message = poll.message ?: cur.message,
            errorMessage = poll.errorMessage
                ?: if (nextStatus != ChartImportStatus.FAILED && nextStatus != ChartImportStatus.NEEDS_REVIEW) "" else cur.errorMessage,
            reviewType = nextReviewType,
            existingLibraryPath = if (isReviewState) {
                poll.existingLibraryPath?.takeIf { it.isNotBlank() } ?: cur.existingLibraryPath
            } else {
                ""
            },
            reviewMeta = if (isReviewState) (poll.meta ?: cur.reviewMeta) else null,
            reviewSuggestion = if (isReviewState) (poll.suggestion ?: cur.reviewSuggestion) else null,
            updatedAtMs = now
        )
    }
    updateChartTrackInSelected(trackKey, trackTitle, trackArtist) { cur ->
        if (poll.status == ChartImportStatus.CANCELED) {
            cur.copy(
                importStatus = ChartImportStatus.NONE,
                importProgress = null,
                importMessage = null
            )
        } else {
            cur.copy(
                jellyfinItemId = poll.jellyfinItemId ?: cur.jellyfinItemId,
                importStatus = if (poll.status != ChartImportStatus.NONE) poll.status else cur.importStatus,
                importProgress = poll.progress ?: cur.importProgress,
                importMessage = poll.errorMessage ?: poll.message ?: cur.importMessage
            )
        }
    }
    val curReplace = _trackSourceReplaceState.value
    if (curReplace.activeTaskId == taskId) {
        val nextStatus = if (poll.status != ChartImportStatus.NONE) poll.status else curReplace.activeStatus
        _trackSourceReplaceState.value = curReplace.copy(
            activeStatus = nextStatus,
            activeProgress = poll.progress ?: if (nextStatus == ChartImportStatus.DONE) 100 else curReplace.activeProgress,
            activeMessage = poll.errorMessage?.takeIf { it.isNotBlank() }
                ?: poll.message?.takeIf { it.isNotBlank() }
                ?: curReplace.activeMessage
        )
    }
}

private fun KtvViewModel.updateChartTrackInSelected(
    trackKey: String,
    title: String,
    artist: String,
    transform: (MusicChartTrack) -> MusicChartTrack
) {
    val targetNorm = MediaFileParser.normalizeSongKey(title, artist)

    val curDetail = _chartHubState.value.selectedChart
    if (curDetail != null) {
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

    // Keep external music search results in live sync with import progress & Jellyfin ID backfill
    val curExternal = _musicSearchState.value.externalTracks
    if (curExternal.isNotEmpty()) {
        var externalChanged = false
        val updatedExternal = curExternal.map { track ->
            val matches = track.uniqueKey == trackKey ||
                (targetNorm.isNotBlank() && MediaFileParser.normalizeSongKey(track.title, track.artist) == targetNorm)
            if (matches) {
                externalChanged = true
                transform(track)
            } else {
                track
            }
        }
        if (externalChanged) {
            _musicSearchState.value = _musicSearchState.value.copy(externalTracks = updatedExternal)
        }
    }
}

fun KtvViewModel.selectExternalSearchSourceGroup(sourceGroup: String) {
    val normalized = sourceGroup.trim().lowercase().ifEmpty { "all" }
    val cur = _musicSearchState.value
    if (cur.selectedExternalSourceGroup == normalized) return
    _musicSearchState.value = cur.copy(selectedExternalSourceGroup = normalized)

    if (normalized == "all") return
    val cleanQuery = cur.query.trim()
    val cfg = settings.value.chartBridgeConfig
    if (cleanQuery.isEmpty() || !cfg.isConfigured) return
    val reportedCount = cur.externalAvailableSources
        .firstOrNull { it.key.equals(normalized, ignoreCase = true) }
        ?.count ?: 0
    val localCount = cur.externalTracks.count { it.resolvedSourceGroup == normalized }
    if (localCount > 0 && (reportedCount <= 0 || localCount >= reportedCount)) return

    viewModelScope.launch {
        val resp = chartBridgeClient.searchExternalTracks(
            config = cfg,
            query = cleanQuery,
            limit = 50,
            sourceFilter = normalized
        ).getOrNull() ?: return@launch
        val latest = _musicSearchState.value
        if (latest.query.trim() != cleanQuery) return@launch
        if (resp.tracks.isEmpty()) return@launch
        val existingKeys = latest.externalTracks.mapTo(HashSet()) {
            "${it.sourceRef.orEmpty()}|${it.resolvedSourceGroup}|${it.title}|${it.artist}"
        }
        val fresh = resp.tracks.filter { track ->
            existingKeys.add("${track.sourceRef.orEmpty()}|${track.resolvedSourceGroup}|${track.title}|${track.artist}")
        }
        if (fresh.isNotEmpty()) {
            _musicSearchState.value = latest.copy(
                externalTracks = latest.externalTracks + fresh
            )
        }
    }
}

/**
 * Searches external music sources through the optional user-configured music-bridge service.
 * Strictly gated behind `chartBridgeConfig.isConfigured` to keep open-source mode pure Jellyfin.
 */
fun KtvViewModel.searchExternalMusicTracks(
    rawQuery: String = _musicSearchState.value.query,
    force: Boolean = false
) {
    val cleanQuery = rawQuery.trim()
    if (cleanQuery.isEmpty()) return
    if (isSelectedLibrarySpecificallyAudiobook()) return
    val cfg = settings.value.chartBridgeConfig
    if (!cfg.isConfigured) return

    val cur = _musicSearchState.value
    if (!force && cur.isSearchingExternal && cur.query.trim() == cleanQuery) return

    externalMusicSearchJob?.cancel()
    _musicSearchState.value = cur.copy(
        isSearchingExternal = true,
        externalSearchAttempted = true,
        externalSearchError = null,
        externalSearchUnsupported = false
    )

    externalMusicSearchJob = viewModelScope.launch {
        chartBridgeClient.searchExternalTracks(
            config = cfg,
            query = cleanQuery,
            limit = 50
        ).fold(
            onSuccess = { response ->
                val latest = _musicSearchState.value
                if (latest.query.trim() != cleanQuery) return@fold

                val rawTracks = response.tracks
                val tasksByKey = _chartHubState.value.importTasks.associateBy {
                    MediaFileParser.normalizeSongKey(it.title, it.artist)
                }
                val knownJellyfinTracks = (
                    latest.tracks +
                        _musicState.value.tracks +
                        _musicState.value.favoriteTracks +
                        _musicState.value.dailyPicks
                    ).filter { !it.isChartPreview }
                val knownJellyfinById = knownJellyfinTracks.associateBy { it.id }

                val hydrated = rawTracks.map { track ->
                    val songKey = MediaFileParser.normalizeSongKey(track.title, track.artist)
                    val matchedTask = tasksByKey[songKey]
                    val serverIdRaw = track.jellyfinItemId?.trim()?.takeIf { it.isNotEmpty() }
                    val validatedServerId = serverIdRaw?.takeUnless { sid ->
                        val localById = knownJellyfinById[sid]
                        localById != null &&
                            ChartTrackMatchHelper.isServerMatchArtistConflict(track.artist, localById.artist)
                    }
                    val localMatchId = if (validatedServerId == null) {
                        ChartTrackMatchHelper.findBestJellyfinMatch(
                            targetTitle = track.title,
                            targetArtist = track.artist,
                            candidates = knownJellyfinTracks
                        )?.id
                    } else {
                        null
                    }
                    val resolvedJfId = validatedServerId
                        ?: matchedTask?.jellyfinItemId?.takeIf { it.isNotBlank() }
                        ?: localMatchId
                    val resolvedStatus = when {
                        !resolvedJfId.isNullOrBlank() -> ChartImportStatus.DONE
                        matchedTask != null &&
                            matchedTask.status != ChartImportStatus.NONE &&
                            matchedTask.status != ChartImportStatus.CANCELED -> matchedTask.status
                        // If server returned a conflicted jellyfinItemId that we rejected, reset status to NONE
                        serverIdRaw != null && validatedServerId == null -> ChartImportStatus.NONE
                        else -> track.importStatus
                    }
                    track.copy(
                        jellyfinItemId = resolvedJfId,
                        importStatus = resolvedStatus,
                        importProgress = matchedTask?.progress ?: track.importProgress,
                        importTaskId = matchedTask?.taskId ?: track.importTaskId,
                        importMessage = matchedTask?.errorMessage?.ifBlank { matchedTask.message }
                            ?.takeIf { it.isNotBlank() } ?: track.importMessage
                    )
                }

                val currentSelection = latest.selectedExternalSourceGroup.trim().lowercase().ifEmpty { "all" }
                val validSelection = if (currentSelection == "all" ||
                    response.availableSources.any { it.key.equals(currentSelection, ignoreCase = true) }
                ) {
                    currentSelection
                } else {
                    "all"
                }

                _musicSearchState.value = latest.copy(
                    externalTracks = hydrated,
                    externalAvailableSources = response.availableSources,
                    selectedExternalSourceGroup = validSelection,
                    isSearchingExternal = false,
                    externalSearchAttempted = true,
                    externalSearchError = null,
                    externalSearchUnsupported = false
                )
            },
            onFailure = { err ->
                val latest = _musicSearchState.value
                if (latest.query.trim() != cleanQuery) return@fold
                if (err is ExternalSearchEndpointUnavailableException) {
                    _musicSearchState.value = latest.copy(
                        externalTracks = emptyList(),
                        externalAvailableSources = emptyList(),
                        selectedExternalSourceGroup = "all",
                        isSearchingExternal = false,
                        externalSearchAttempted = true,
                        externalSearchError = null,
                        externalSearchUnsupported = true
                    )
                } else {
                    _musicSearchState.value = latest.copy(
                        isSearchingExternal = false,
                        externalSearchAttempted = true,
                        externalSearchError = err.message ?: "外部扩展源检索失败",
                        externalSearchUnsupported = false
                    )
                }
            }
        )
    }
}

/**
 * Plays a track from external search results using mainstream single-track playback
 * (inserting into the current queue without wiping it):
 * - Direct Jellyfin lossless playback if already matched in library.
 * - Proxy preview stream if `streamUrl` is available (auto-upgrades to lossless once import completes).
 */
fun KtvViewModel.playExternalSearchTrack(chartTrack: MusicChartTrack) {
    val resolvedTarget = resolvePlayableChartTrack(chartTrack)
    if (resolvedTarget != null) {
        playTrackFromSearch(
            track = resolvedTarget,
            resumeIfAvailable = false
        )
        return
    }

    val jfCfg = settings.value.jellyfinConfig
    if (!jfCfg.isConfigured) {
        showToast(
            if (chartTrack.isMatchedInLibrary) "请先在设置中连接 Jellyfin 服务，即可无损直连播放"
            else "《${chartTrack.title}》暂未入库，请点击右侧「补全」提交下载入库"
        )
        return
    }

    if (!chartTrack.isMatchedInLibrary) {
        showToast("《${chartTrack.title}》暂未入库，请点击右侧「补全」提交下载入库")
        return
    }

    viewModelScope.launch {
        val found = resolveTrackFromJellyfinServer(
            title = chartTrack.title,
            artist = chartTrack.artist,
            album = chartTrack.album,
            durationMs = chartTrack.durationMs,
            coverUrl = chartTrack.coverUrl,
            preferredItemId = chartTrack.jellyfinItemId
        )
        if (found != null) {
            backfillResolvedJellyfinId(
                trackKey = chartTrack.uniqueKey,
                title = chartTrack.title,
                artist = chartTrack.artist,
                jellyfinItemId = found.id,
                taskId = chartTrack.importTaskId
            )
            playTrackFromSearch(track = found, resumeIfAvailable = false)
        } else {
            showToast("《${chartTrack.title}》刚完成入库，Jellyfin 媒体库仍在刷新索引，请稍后重试")
        }
    }
}

/**
 * Submits an external search result track to music-bridge for lossless library import.
 */
fun KtvViewModel.requestExternalTrackImport(chartTrack: MusicChartTrack) {
    val sourceLabel = chartTrack.source.trim().ifEmpty { "外部扩展搜索" }
    submitChartImportInternal(
        trackKey = chartTrack.uniqueKey,
        title = chartTrack.title,
        artist = chartTrack.artist,
        album = chartTrack.album,
        coverUrl = chartTrack.coverUrl,
        sourceChartId = "external_search",
        sourceChartName = "搜索 · $sourceLabel",
        sourceRef = chartTrack.sourceRef,
        alreadyMatched = chartTrack.isMatchedInLibrary,
        inFlightStatus = chartTrack.importStatus.takeIf { it.isInFlight }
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
