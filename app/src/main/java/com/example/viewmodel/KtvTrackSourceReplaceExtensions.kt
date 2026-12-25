package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.data.model.ChartBridgeConfig
import com.example.data.model.ChartImportReviewType
import com.example.data.model.ChartImportStatus
import com.example.data.model.ChartImportTaskItem
import com.example.data.model.JellyfinTrack
import com.example.data.model.MediaFileParser
import com.example.data.model.MusicChartTrack
import com.example.data.network.ChartBridgeClient
import com.example.data.network.ExternalSearchEndpointUnavailableException
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.KtvDiagnosticsLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * In-player Audio Source Replacement ("换源") workflow:
 * 1. Opens frosted replacement sheet pre-filled with the playing track's title + artist.
 * 2. Searches external candidates via `music-bridge` (`GET /api/v1/search`) and allows isolated
 *    inline audition without disturbing the main playback queue/position/lyrics.
 * 3. Submits `POST /api/v1/requests` with `"force": true` + candidate `sourceRef`.
 * 4. Automatically confirms `needs_review` (`duplicate_conflict`) via `POST /resolve` (`action = "replace"`).
 * 5. Handles the 2~5s async Jellyfin rescan window by re-polling `GET /requests/{taskId}` and
 *    checking `fetchTrackById` / Jellyfin search up to 3 retries (2s interval).
 * 6. Evicts old & new IDs from local Media3 audio cache and cached lyrics, refreshes the Jellyfin
 *    library silently, preserves favorite state, and seamlessly hot-swaps live playback.
 */

fun KtvViewModel.openTrackSourceReplaceSheet(track: JellyfinTrack) {
    val cfg = settings.value.chartBridgeConfig
    if (!cfg.isConfigured) {
        showToast("请先在设置中配置音乐扩展服务")
        return
    }
    if (track.isAudiobook || track.isChartPreview) {
        showToast("当前曲目不支持替换音源")
        return
    }
    stopSourcePreviewIfActive()
    val cleanArtist = track.artist.trim().takeUnless { it == "未知歌手" }.orEmpty()
    val defaultQuery = listOf(track.title.trim(), cleanArtist)
        .filter { it.isNotEmpty() }
        .joinToString(" ")
    _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
        targetTrack = track,
        query = defaultQuery,
        candidates = emptyList(),
        availableSources = emptyList(),
        selectedSourceGroup = "all",
        isSearching = false,
        searchAttempted = false,
        searchError = null,
        searchUnsupported = false,
        previewCandidateKey = null,
        isPreviewBuffering = false,
        isPreviewPlaying = false
    )
    if (defaultQuery.isNotBlank()) {
        searchReplacementCandidates(defaultQuery)
    }
}

fun KtvViewModel.closeTrackSourceReplaceSheet() {
    replaceSourceSearchJob?.cancel()
    replaceSourceSearchJob = null
    stopSourcePreviewIfActive()
    _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
        targetTrack = null,
        isSearching = false,
        previewCandidateKey = null,
        isPreviewBuffering = false,
        isPreviewPlaying = false
    )
}

fun KtvViewModel.updateReplaceSourceQuery(query: String) {
    _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(query = query)
}

fun KtvViewModel.selectReplaceSourceGroup(sourceGroup: String) {
    val normalized = sourceGroup.trim().lowercase().ifEmpty { "all" }
    val cur = _trackSourceReplaceState.value
    if (cur.selectedSourceGroup == normalized) return
    _trackSourceReplaceState.value = cur.copy(selectedSourceGroup = normalized)

    if (normalized == "all") return
    val cleanQuery = cur.query.trim()
    val cfg = settings.value.chartBridgeConfig
    if (cleanQuery.isEmpty() || !cfg.isConfigured) return
    val reportedCount = cur.availableSources
        .firstOrNull { it.key.equals(normalized, ignoreCase = true) }
        ?.count ?: 0
    val localCount = cur.candidates.count { it.resolvedSourceGroup == normalized }
    if (localCount > 0 && (reportedCount <= 0 || localCount >= reportedCount)) return

    viewModelScope.launch {
        val resp = chartBridgeClient.searchExternalTracks(
            config = cfg,
            query = cleanQuery,
            limit = 50,
            sourceFilter = normalized
        ).getOrNull() ?: return@launch
        val latest = _trackSourceReplaceState.value
        if (latest.query.trim() != cleanQuery) return@launch
        if (resp.tracks.isEmpty()) return@launch
        val existingKeys = latest.candidates.mapTo(HashSet()) {
            "${it.sourceRef.orEmpty()}|${it.resolvedSourceGroup}|${it.title}|${it.artist}"
        }
        val fresh = resp.tracks.filter { track ->
            existingKeys.add("${track.sourceRef.orEmpty()}|${track.resolvedSourceGroup}|${track.title}|${track.artist}")
        }
        if (fresh.isNotEmpty()) {
            _trackSourceReplaceState.value = latest.copy(
                candidates = latest.candidates + fresh
            )
        }
    }
}

fun KtvViewModel.searchReplacementCandidates(rawQuery: String = _trackSourceReplaceState.value.query) {
    val cleanQuery = rawQuery.trim()
    if (cleanQuery.isEmpty()) return
    val cfg = settings.value.chartBridgeConfig
    if (!cfg.isConfigured) {
        showToast("请先在设置中配置音乐扩展服务")
        return
    }
    replaceSourceSearchJob?.cancel()
    stopSourcePreviewIfActive()
    _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
        query = cleanQuery,
        selectedSourceGroup = "all",
        isSearching = true,
        searchAttempted = true,
        searchError = null,
        searchUnsupported = false
    )
    replaceSourceSearchJob = viewModelScope.launch {
        chartBridgeClient.searchExternalTracks(
            config = cfg,
            query = cleanQuery,
            limit = 50
        ).fold(
            onSuccess = { response ->
                if (_trackSourceReplaceState.value.query.trim() != cleanQuery) return@fold
                _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
                    candidates = response.tracks,
                    availableSources = response.availableSources,
                    selectedSourceGroup = "all",
                    isSearching = false,
                    searchAttempted = true,
                    searchError = null,
                    searchUnsupported = false
                )
            },
            onFailure = { err ->
                if (_trackSourceReplaceState.value.query.trim() != cleanQuery) return@fold
                if (err is ExternalSearchEndpointUnavailableException) {
                    _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
                        candidates = emptyList(),
                        availableSources = emptyList(),
                        selectedSourceGroup = "all",
                        isSearching = false,
                        searchAttempted = true,
                        searchError = null,
                        searchUnsupported = true
                    )
                } else {
                    _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
                        isSearching = false,
                        searchAttempted = true,
                        searchError = err.message ?: "检索候选音源失败",
                        searchUnsupported = false
                    )
                }
            }
        )
    }
}

fun KtvViewModel.togglePreviewReplacementCandidate(candidate: MusicChartTrack) {
    val streamUrl = candidate.streamUrl?.trim().orEmpty()
    if (streamUrl.isEmpty()) {
        showToast("该候选源暂不支持在线试听，可直接点击「替换」")
        return
    }
    val curKey = _trackSourceReplaceState.value.previewCandidateKey
    if (curKey == candidate.uniqueKey) {
        stopSourcePreviewIfActive()
        return
    }
    // Pause main player so candidate audition never overlaps with main audio
    if (playerController.state.value.isPlaying) {
        playerController.pause()
    }
    ensureSourcePreviewObserver()
    val bearer = ChartBridgeClient.buildBearerAuthHeader(settings.value.chartBridgeConfig.token)
        .takeIf { it.isNotEmpty() }
    sourcePreviewPlayer.togglePreview(
        candidateKey = candidate.uniqueKey,
        streamUrl = streamUrl,
        authHeader = bearer
    )
}

fun KtvViewModel.submitTrackSourceReplacement(
    targetTrack: JellyfinTrack,
    candidate: MusicChartTrack
) {
    val cfg = settings.value.chartBridgeConfig
    if (!cfg.isConfigured) {
        showToast("请先在设置中配置音乐扩展服务")
        return
    }
    val curState = _trackSourceReplaceState.value
    if (curState.isSubmitting) return
    if (curState.isReplacingTrack(targetTrack.id)) {
        showToast("《${targetTrack.title}》正在换源中，请稍候")
        return
    }

    stopSourcePreviewIfActive()
    val effectiveArtist = targetTrack.artist.trim()
        .takeUnless { it.isEmpty() || it == "未知歌手" }
        ?: candidate.artist.trim()
    val effectiveAlbum = targetTrack.album.trim().ifEmpty { candidate.album.trim() }

    _trackSourceReplaceState.value = curState.copy(
        isSubmitting = true,
        activeTargetTrackId = targetTrack.id,
        activeCandidateTitle = candidate.title.ifBlank { targetTrack.title },
        activeStatus = ChartImportStatus.PENDING,
        activeProgress = null,
        activeMessage = "正在提交换源请求..."
    )

    viewModelScope.launch {
        try {
            chartBridgeClient.requestTrackImport(
                config = cfg,
                title = targetTrack.title,
                artist = effectiveArtist,
                album = effectiveAlbum.takeIf { it.isNotBlank() },
                sourceRef = candidate.sourceRef,
                force = true
            ).fold(
                onSuccess = { result ->
                    val resolvedTaskId = result.taskId.ifBlank {
                        "local_replace_${System.currentTimeMillis()}_${targetTrack.id.hashCode()}"
                    }
                    val now = System.currentTimeMillis()
                    val sourceLabel = candidate.source.trim().ifEmpty { "外部音源" }
                    val taskItem = ChartImportTaskItem(
                        taskId = resolvedTaskId,
                        trackKey = "replace:${targetTrack.id}:${candidate.uniqueKey}",
                        title = targetTrack.title,
                        artist = effectiveArtist.ifBlank { targetTrack.artist },
                        album = effectiveAlbum,
                        coverUrl = targetTrack.imageUrl ?: candidate.coverUrl,
                        sourceChartId = "replace_source",
                        sourceChartName = "换源 · $sourceLabel",
                        sourceRef = candidate.sourceRef,
                        status = result.status,
                        progress = if (result.status == ChartImportStatus.DONE) 100 else null,
                        message = result.message.ifBlank { "已提交强制换源任务" },
                        errorMessage = result.errorMessage,
                        jellyfinItemId = result.jellyfinItemId,
                        createdAtMs = now,
                        updatedAtMs = now,
                        isReplaceSource = true,
                        replaceTargetTrackId = targetTrack.id,
                        replaceTargetContainer = targetTrack.container
                    )
                    upsertChartImportTask(taskItem)
                    autoResolvedReplaceTaskIds.remove(resolvedTaskId)
                    completedReplaceTaskIds.remove(resolvedTaskId)

                    _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
                        isSubmitting = false,
                        activeTaskId = resolvedTaskId,
                        activeTargetTrackId = targetTrack.id,
                        activeCandidateTitle = candidate.title.ifBlank { targetTrack.title },
                        activeStatus = result.status,
                        activeProgress = taskItem.progress,
                        activeMessage = result.errorMessage.ifBlank {
                            result.message.ifBlank { "正在下载并打标签..." }
                        }
                    )

                    KtvDiagnosticsLog.info(
                        DiagCategory.NETWORK,
                        "已提交换源任务：《${targetTrack.title}》(${targetTrack.id}) -> ${candidate.sourceRef ?: candidate.title}，taskId=$resolvedTaskId，status=${result.status.wireValue}"
                    )

                    when {
                        result.status == ChartImportStatus.DONE -> {
                            completeTrackSourceReplacement(cfg, taskItem, result.jellyfinItemId)
                        }
                        result.status == ChartImportStatus.NEEDS_REVIEW -> {
                            autoResolveReplaceConflict(cfg, taskItem)
                        }
                        result.status == ChartImportStatus.FAILED -> {
                            val reason = result.errorMessage.ifBlank { result.message.ifBlank { "提交失败" } }
                            showToast("《${targetTrack.title}》换源失败：$reason")
                        }
                        result.taskId.isNotBlank() && result.status.isInFlight -> {
                            startPollingChartImportTask(
                                config = cfg,
                                taskId = result.taskId,
                                trackKey = taskItem.trackKey,
                                trackTitle = taskItem.title
                            )
                        }
                        else -> Unit
                    }
                },
                onFailure = { err ->
                    val reason = err.message ?: "请稍后重试"
                    _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
                        isSubmitting = false,
                        activeStatus = ChartImportStatus.FAILED,
                        activeMessage = reason
                    )
                    showToast("提交换源失败：$reason")
                }
            )
        } catch (t: Throwable) {
            _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
                isSubmitting = false,
                activeStatus = ChartImportStatus.FAILED,
                activeMessage = t.message ?: "换源异常"
            )
            throw t
        }
    }
}

/**
 * Automatically confirms `duplicate_conflict` with `{"action": "replace"}` when a force-replace
 * task finishes downloading and tagging on the server.
 */
internal fun KtvViewModel.autoResolveReplaceConflict(
    cfg: ChartBridgeConfig,
    task: ChartImportTaskItem
) {
    val taskId = task.taskId.trim()
    if (taskId.isEmpty() || taskId.startsWith("local_")) return
    if (!autoResolvedReplaceTaskIds.add(taskId)) return

    if (_trackSourceReplaceState.value.activeTaskId == taskId) {
        _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
            activeStatus = ChartImportStatus.MOVING,
            activeMessage = "新音源下载完成，正在替换旧文件并迁移歌单..."
        )
    }

    viewModelScope.launch {
        setImportTaskBusy(taskId, true)
        try {
            chartBridgeClient.resolveImportConflict(
                config = cfg,
                taskId = taskId,
                action = "replace"
            ).fold(
                onSuccess = { poll ->
                    applyPollResultToState(
                        taskId = taskId,
                        trackKey = task.trackKey,
                        trackTitle = task.title,
                        trackArtist = task.artist,
                        poll = poll
                    )
                    val latestTask = _chartHubState.value.importTasks.firstOrNull { it.taskId == taskId } ?: task
                    when {
                        poll.status == ChartImportStatus.DONE -> {
                            completeTrackSourceReplacement(cfg, latestTask, poll.jellyfinItemId)
                        }
                        poll.status.isInFlight -> {
                            startPollingChartImportTask(cfg, taskId, latestTask.trackKey, latestTask.title)
                        }
                        poll.status == ChartImportStatus.NEEDS_REVIEW &&
                            latestTask.effectiveReviewType == ChartImportReviewType.METADATA -> {
                            showToast("《${task.title}》需要补充元数据审核，请在「补全进度」确认")
                        }
                        else -> {
                            autoResolvedReplaceTaskIds.remove(taskId)
                            val detail = poll.errorMessage ?: poll.message ?: poll.status.label
                            showToast("《${task.title}》换源状态更新：$detail")
                        }
                    }
                },
                onFailure = { err ->
                    autoResolvedReplaceTaskIds.remove(taskId)
                    val reason = err.message ?: "请前往补全进度手动确认替换"
                    if (_trackSourceReplaceState.value.activeTaskId == taskId) {
                        _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
                            activeStatus = ChartImportStatus.NEEDS_REVIEW,
                            activeMessage = "自动替换确认失败：$reason"
                        )
                    }
                    showToast("《${task.title}》自动确认替换失败：$reason")
                }
            )
        } finally {
            setImportTaskBusy(taskId, false)
        }
    }
}

/**
 * Completes an audio source replacement once `music-bridge` reports `done`:
 * - Guards against the 2~5s async Jellyfin rescan window (re-polling `GET /requests/{taskId}` up
 *   to 3 times with 2s delay whenever `jellyfinItemId` is empty, returns 404, or might still point
 *   to the pre-scan old file on format switches).
 * - Evicts old & new track IDs from local Media3 audio cache and cached lyrics.
 * - Replaces the track across all in-memory lists/queue, refreshes Jellyfin library silently,
 *   and seamlessly hot-swaps playback if currently active.
 */
internal suspend fun KtvViewModel.completeTrackSourceReplacement(
    cfg: ChartBridgeConfig,
    task: ChartImportTaskItem,
    initialItemId: String?
) {
    val taskId = task.taskId.trim()
    if (taskId.isNotEmpty() && !completedReplaceTaskIds.add(taskId)) return

    val jfCfg = settings.value.jellyfinConfig
    if (!jfCfg.isConfigured) {
        showToast("《${task.title}》新音源已入库")
        return
    }

    val oldId = task.replaceTargetTrackId?.trim().orEmpty()
    val oldContainer = task.replaceTargetContainer?.trim().orEmpty()
    var candidateId = initialItemId?.trim()?.takeIf { it.isNotEmpty() }
        ?: task.jellyfinItemId?.trim()?.takeIf { it.isNotEmpty() }

    var resolvedTrack: JellyfinTrack? = null
    val selectedLibId = _musicState.value.selectedLibraryId

    // Async Jellyfin rescan guard: retry up to 3 times spaced 2 seconds apart (total up to 6s)
    for (attempt in 0..3) {
        if (attempt > 0) {
            if (_trackSourceReplaceState.value.activeTaskId == taskId) {
                _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
                    activeStatus = ChartImportStatus.SCANNING,
                    activeMessage = "等待 Jellyfin 扫库索引新音源 ($attempt/3)..."
                )
            }
            delay(2_000L)
            if (taskId.isNotEmpty() && !taskId.startsWith("local_")) {
                val repoll = chartBridgeClient.pollImportTask(cfg, taskId).getOrNull()
                val freshId = repoll?.jellyfinItemId?.trim()?.takeIf { it.isNotEmpty() }
                if (freshId != null) {
                    candidateId = freshId
                }
            }
        }

        // 1. Direct ItemId lookup via Jellyfin Items/{id} (returns null cleanly on 404 during rescan)
        val directTrack = candidateId?.let { id ->
            jellyfinClient.fetchTrackById(jfCfg, id).getOrNull()
        }
        if (directTrack != null) {
            val isNewId = oldId.isEmpty() || directTrack.id != oldId
            val containerChanged = oldContainer.isNotEmpty() &&
                !directTrack.container.orEmpty().equals(oldContainer, ignoreCase = true)
            // If ID or container changed, Jellyfin definitely finished scanning the new file.
            // If ID & container are identical (could be same-format overwrite OR stale pre-scan ID),
            // wait one 2s confirmation cycle before accepting so a format change isn't missed.
            if (isNewId || containerChanged || attempt >= 1) {
                resolvedTrack = directTrack
                break
            }
        }

        // 2. Live Jellyfin search fallback when direct ID is empty or returned 404 during rescan
        if (directTrack == null) {
            val searched = jellyfinClient.fetchTracks(
                config = jfCfg,
                parentId = selectedLibId,
                searchTerm = task.title.trim(),
                limit = 25
            ).getOrDefault(emptyList())
            val preferNewIdPool = if (oldId.isNotEmpty()) {
                searched.filter { it.id != oldId }.ifEmpty { searched }
            } else {
                searched
            }
            val matched = ChartTrackMatchHelper.findBestJellyfinMatch(
                targetTitle = task.title,
                targetArtist = task.artist,
                candidates = preferNewIdPool
            )
            if (matched != null && (oldId.isEmpty() || matched.id != oldId || attempt >= 2)) {
                resolvedTrack = matched
                break
            }
        }
    }

    // Final broad fallback across all libraries
    if (resolvedTrack == null) {
        resolvedTrack = resolveTrackFromJellyfinServer(
            title = task.title,
            artist = task.artist,
            album = task.album,
            coverUrl = task.coverUrl,
            preferredItemId = candidateId
        )
    }

    // Evict local Media3 audio cache and cached lyrics for both old and new track IDs
    withContext(Dispatchers.IO) {
        val idsToEvict = buildSet {
            if (oldId.isNotEmpty()) add(oldId)
            resolvedTrack?.id?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            candidateId?.let { add(it) }
        }
        idsToEvict.forEach { id ->
            runCatching { audioStreamCache.removeTrack(id) }
            runCatching { offlineCatalogStore.removeLyrics(id) }
        }
        runCatching { refreshAudioCacheStatsInternal() }
    }

    if (resolvedTrack == null) {
        if (_trackSourceReplaceState.value.activeTaskId == taskId) {
            _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
                activeStatus = ChartImportStatus.DONE,
                activeProgress = 100,
                activeMessage = "已替换源文件，等待曲库刷新"
            )
        }
        loadJellyfinLibrary(
            libraryIdOverride = selectedLibId,
            userInitiatedRefresh = false,
            silentBackgroundRefresh = true
        )
        showToast("《${task.title}》新音源已归档，Jellyfin 仍在扫库，正在刷新曲库")
        return
    }

    backfillResolvedJellyfinId(
        trackKey = task.trackKey,
        title = task.title,
        artist = task.artist,
        jellyfinItemId = resolvedTrack.id,
        taskId = taskId
    )

    val hotSwapped = applyReplacedTrackEverywhere(
        oldTrackId = oldId.takeIf { it.isNotEmpty() },
        targetTitle = task.title,
        targetArtist = task.artist,
        newTrack = resolvedTrack
    )

    loadJellyfinLibrary(
        libraryIdOverride = selectedLibId,
        userInitiatedRefresh = false,
        silentBackgroundRefresh = true
    )

    if (_trackSourceReplaceState.value.activeTaskId == taskId) {
        _trackSourceReplaceState.value = _trackSourceReplaceState.value.copy(
            activeStatus = ChartImportStatus.DONE,
            activeProgress = 100,
            activeMessage = "换源完成"
        )
    }

    val fmtTag = MediaFileParser.formatShortContainer(resolvedTrack.container, preferAudio = true)
        ?.let { " ($it)" }
        .orEmpty()
    KtvDiagnosticsLog.info(
        DiagCategory.PLAYER,
        "换源完成：《${resolvedTrack.title}》oldId=$oldId -> newId=${resolvedTrack.id}$fmtTag hotSwapped=$hotSwapped"
    )
    showToast(
        if (hotSwapped) "《${resolvedTrack.title}》已替换为新音源$fmtTag 并无缝续播"
        else "《${resolvedTrack.title}》已替换为新音源$fmtTag 并刷新曲库"
    )
}
