package com.example.viewmodel

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalVideoEntity
import com.example.data.local.LocalVideoImporter
import com.example.data.local.VideoWatchHistoryEntity
import com.example.data.model.AppMode
import com.example.data.model.AppTab
import com.example.data.model.DownloadStatus
import com.example.data.model.JellyfinVideoItem
import com.example.data.model.JellyfinVideoLibrary
import com.example.data.model.RemoteMediaItem
import com.example.data.model.UnifiedVideoItem
import com.example.data.model.VideoSourceTab
import com.example.data.model.VideoSourceType
import com.example.data.model.VideoSubMode
import com.example.data.model.VocalChannelMode
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.KtvDiagnosticsLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class VideoHubUiState(
    val activeSource: VideoSourceTab = VideoSourceTab.JELLYFIN,
    val jellyfinLibraries: List<JellyfinVideoLibrary> = emptyList(),
    val selectedJellyfinLibraryId: String? = null,
    val jellyfinItems: List<JellyfinVideoItem> = emptyList(),
    val jellyfinResumeItems: List<JellyfinVideoItem> = emptyList(),
    val selectedSeries: JellyfinVideoItem? = null,
    val seriesSeasons: List<JellyfinVideoItem> = emptyList(),
    val selectedSeasonId: String? = null,
    val seasonEpisodes: List<JellyfinVideoItem> = emptyList(),
    val jellyfinSearchQuery: String = "",
    val localSearchQuery: String = "",
    val isLoadingJellyfin: Boolean = false,
    val isLoadingEpisodes: Boolean = false,
    val jellyfinError: String? = null,
    val currentVideo: UnifiedVideoItem? = null,
    val activePlaylist: List<UnifiedVideoItem> = emptyList(),
    val activePlaylistIndex: Int = -1,
    val resumeNoticeMs: Long = 0L
)

private var jellyfinVideoSearchDebounceJob: Job? = null

fun KtvViewModel.switchVideoSubMode(subMode: VideoSubMode) {
    val currentSub = settings.value.videoSubMode
    viewModelScope.launch {
        if (settings.value.appMode != AppMode.VIDEO) {
            settingsStore.updateAppMode(AppMode.VIDEO)
        }
        if (currentSub == subMode) return@launch
        settingsStore.updateVideoSubMode(subMode)

        if (subMode == VideoSubMode.CINEMA) {
            // Reset vocal isolation to clean stereo when leaving KTV without interrupting video playback
            if (playerState.value.vocalChannelMode != VocalChannelMode.STEREO) {
                playerController.setVocalChannelMode(VocalChannelMode.STEREO)
            }
            if (selectedTab.value == AppTab.SINGERS) {
                selectTab(AppTab.DISCOVER)
            }
            KtvDiagnosticsLog.info(DiagCategory.UI, "视频子模式切换 → 观影模式（不断流）")
            showToast("已切换至观影模式")
        } else {
            // Reset speed to 1.0x for comfortable singing if currently sped up
            if (playerState.value.playbackSpeed != 1.0f) {
                playerController.setPlaybackSpeed(1.0f)
            }
            KtvDiagnosticsLog.info(DiagCategory.UI, "视频子模式切换 → K歌模式（不断流）")
            showToast("已切换至 K 歌模式 · 原伴唱与点歌排麦已就绪")
        }
    }
}

fun KtvViewModel.selectVideoSourceTab(tab: VideoSourceTab) {
    _videoHubState.value = _videoHubState.value.copy(activeSource = tab)
    schedulePersistSession(immediate = false)
    if (tab == VideoSourceTab.JELLYFIN &&
        settings.value.jellyfinConfig.isConfigured &&
        _videoHubState.value.jellyfinItems.isEmpty() &&
        !_videoHubState.value.isLoadingJellyfin
    ) {
        loadJellyfinVideoHub()
    }
}

fun KtvViewModel.updateLocalVideoSearchQuery(query: String) {
    _videoHubState.value = _videoHubState.value.copy(localSearchQuery = query)
}

fun KtvViewModel.loadJellyfinVideoHub(force: Boolean = false) {
    val cfg = settings.value.jellyfinConfig
    if (!cfg.isConfigured) {
        _videoHubState.value = _videoHubState.value.copy(
            isLoadingJellyfin = false,
            jellyfinError = "尚未配置 Jellyfin 服务器"
        )
        return
    }
    if (_videoHubState.value.isLoadingJellyfin && !force) return

    viewModelScope.launch {
        _videoHubState.value = _videoHubState.value.copy(isLoadingJellyfin = true, jellyfinError = null)
        val libsResult = jellyfinClient.fetchVideoLibraries(cfg)
        val libs = libsResult.getOrDefault(emptyList())
        val selectedLib = _videoHubState.value.selectedJellyfinLibraryId?.takeIf { id ->
            libs.any { it.id == id }
        }
        val itemsResult = jellyfinClient.fetchVideoItems(
            config = cfg,
            parentId = selectedLib,
            searchTerm = _videoHubState.value.jellyfinSearchQuery.takeIf { it.isNotBlank() }
        )
        val resumeResult = jellyfinClient.fetchResumeVideoItems(cfg, limit = 16)

        if (itemsResult.isSuccess) {
            _videoHubState.value = _videoHubState.value.copy(
                jellyfinLibraries = libs,
                selectedJellyfinLibraryId = selectedLib,
                jellyfinItems = itemsResult.getOrDefault(emptyList()),
                jellyfinResumeItems = resumeResult.getOrDefault(emptyList()),
                isLoadingJellyfin = false,
                jellyfinError = null
            )
        } else {
            _videoHubState.value = _videoHubState.value.copy(
                jellyfinLibraries = libs,
                isLoadingJellyfin = false,
                jellyfinError = itemsResult.exceptionOrNull()?.message ?: "加载 Jellyfin 影视库失败"
            )
        }
    }
}

fun KtvViewModel.selectJellyfinVideoLibrary(libraryId: String?) {
    _videoHubState.value = _videoHubState.value.copy(
        selectedJellyfinLibraryId = libraryId,
        selectedSeries = null,
        seriesSeasons = emptyList(),
        seasonEpisodes = emptyList()
    )
    schedulePersistSession(immediate = false)
    loadJellyfinVideoHub(force = true)
}

fun KtvViewModel.updateJellyfinVideoSearchQuery(query: String) {
    _videoHubState.value = _videoHubState.value.copy(jellyfinSearchQuery = query)
    jellyfinVideoSearchDebounceJob?.cancel()
    jellyfinVideoSearchDebounceJob = viewModelScope.launch {
        delay(320L)
        loadJellyfinVideoHub(force = true)
    }
}

fun KtvViewModel.openJellyfinSeries(series: JellyfinVideoItem) {
    val cfg = settings.value.jellyfinConfig
    if (!cfg.isConfigured) return
    viewModelScope.launch {
        _videoHubState.value = _videoHubState.value.copy(
            selectedSeries = series,
            seriesSeasons = emptyList(),
            selectedSeasonId = null,
            seasonEpisodes = emptyList(),
            isLoadingEpisodes = true
        )
        val seasons = jellyfinClient.fetchSeriesSeasons(cfg, series.id).getOrDefault(emptyList())
        val firstSeasonId = seasons.firstOrNull()?.id
        val episodes = jellyfinClient.fetchSeasonEpisodes(cfg, series.id, firstSeasonId).getOrDefault(emptyList())
        _videoHubState.value = _videoHubState.value.copy(
            seriesSeasons = seasons,
            selectedSeasonId = firstSeasonId,
            seasonEpisodes = episodes,
            isLoadingEpisodes = false
        )
    }
}

fun KtvViewModel.selectJellyfinSeason(seasonId: String) {
    val series = _videoHubState.value.selectedSeries ?: return
    val cfg = settings.value.jellyfinConfig
    if (!cfg.isConfigured) return
    viewModelScope.launch {
        _videoHubState.value = _videoHubState.value.copy(
            selectedSeasonId = seasonId,
            isLoadingEpisodes = true
        )
        val episodes = jellyfinClient.fetchSeasonEpisodes(cfg, series.id, seasonId).getOrDefault(emptyList())
        _videoHubState.value = _videoHubState.value.copy(
            seasonEpisodes = episodes,
            isLoadingEpisodes = false
        )
    }
}

fun KtvViewModel.closeJellyfinSeries() {
    _videoHubState.value = _videoHubState.value.copy(
        selectedSeries = null,
        seriesSeasons = emptyList(),
        selectedSeasonId = null,
        seasonEpisodes = emptyList(),
        isLoadingEpisodes = false
    )
}

private fun JellyfinVideoItem.toUnifiedVideoItem(): UnifiedVideoItem {
    val label = if (isEpisode && !seriesName.isNullOrBlank()) {
        val code = buildString {
            seasonNumber?.let { append("S%02d".format(it)) }
            episodeNumber?.let { append("E%02d".format(it)) }
        }
        if (code.isNotBlank()) "$seriesName · $code $title" else "$seriesName · $title"
    } else title

    return UnifiedVideoItem(
        mediaKey = "jellyfin:$id",
        sourceType = VideoSourceType.JELLYFIN,
        title = label,
        subtitle = displaySubtitle.ifBlank { "Jellyfin 影视" },
        streamUrl = streamUrl,
        authHeader = authHeader,
        artworkUrl = backdropUrl ?: imageUrl,
        durationMs = durationMs,
        jellyfinItemId = id
    )
}

fun KtvViewModel.playJellyfinVideo(
    item: JellyfinVideoItem,
    siblings: List<JellyfinVideoItem> = emptyList(),
    startFromBeginning: Boolean = false
) {
    if (item.isSeries) {
        openJellyfinSeries(item)
        return
    }
    viewModelScope.launch {
        persistCurrentVideoProgress(force = true)
        if (settings.value.appMode != AppMode.VIDEO) {
            settingsStore.updateAppMode(AppMode.VIDEO)
        }
        val unified = item.toUnifiedVideoItem()
        val playlist = if (siblings.isNotEmpty()) {
            siblings.filter { !it.isSeries }.map { it.toUnifiedVideoItem() }
        } else {
            listOf(unified)
        }
        val idx = playlist.indexOfFirst { it.mediaKey == unified.mediaKey }.coerceAtLeast(0)

        val localHist = repository.getVideoWatchHistory(unified.mediaKey)
        val autoResume = settings.value.videoAutoResume && !startFromBeginning
        val bestResumeMs = if (autoResume) {
            val localPos = if (localHist != null && !localHist.completed) localHist.positionMs else 0L
            val serverPos = item.playbackPositionMs
            maxOf(localPos, serverPos).takeIf { it >= 5_000L } ?: 0L
        } else 0L
        val targetSpeed = localHist?.playbackSpeed ?: settings.value.videoDefaultSpeed

        _currentSubtitleCues.value = emptyList()
        _videoHubState.value = _videoHubState.value.copy(
            currentVideo = unified,
            activePlaylist = playlist,
            activePlaylistIndex = idx,
            resumeNoticeMs = bestResumeMs
        )
        playerController.playVideoStream(
            streamUrl = item.streamUrl,
            displayTitle = unified.title,
            authHeader = item.authHeader,
            forceReload = startFromBeginning,
            resumePositionMs = bestResumeMs,
            title = unified.title,
            subtitle = unified.subtitle,
            artworkUrl = unified.artworkUrl,
            playbackSpeed = targetSpeed
        )
        setStageFullscreen(true)
        if (bestResumeMs > 0L) {
            showToast("已从 ${com.example.data.model.MediaFileParser.formatDurationMs(bestResumeMs)} 续播")
        }
        if (settings.value.jellyfinConfig.isConfigured) {
            jellyfinClient.reportPlaybackProgress(
                config = settings.value.jellyfinConfig,
                itemId = item.id,
                positionMs = bestResumeMs,
                isPaused = false,
                isStart = true
            )
        }
    }
}

fun KtvViewModel.playOpenListVideoCinema(
    item: RemoteMediaItem,
    siblings: List<RemoteMediaItem> = emptyList(),
    startFromBeginning: Boolean = false
) {
    viewModelScope.launch {
        persistCurrentVideoProgress(force = true)
        if (settings.value.appMode != AppMode.VIDEO) {
            settingsStore.updateAppMode(AppMode.VIDEO)
        }
        val mediaKey = "openlist:${item.serverId}:${item.remotePath}"
        val cached = repository.getCachedSongByRemote(item.serverId, item.remotePath)
        val localFile = cached?.localVideoPath?.takeIf {
            cached.downloadStatus == DownloadStatus.COMPLETED.name && File(it).exists()
        }

        val localHist = repository.getVideoWatchHistory(mediaKey)
        val autoResume = settings.value.videoAutoResume && !startFromBeginning
        val resumeMs = if (autoResume && localHist != null && !localHist.completed && localHist.positionMs >= 5_000L) {
            localHist.positionMs
        } else 0L
        val targetSpeed = localHist?.playbackSpeed ?: settings.value.videoDefaultSpeed

        val playlist = (if (siblings.isNotEmpty()) siblings.filter { !it.isDirectory && it.isVideo } else listOf(item))
            .map { sib ->
                UnifiedVideoItem(
                    mediaKey = "openlist:${sib.serverId}:${sib.remotePath}",
                    sourceType = VideoSourceType.OPENLIST,
                    title = sib.title,
                    subtitle = sib.artist.takeIf { it != "未知歌手" }.orEmpty().ifBlank { sib.parentPath },
                    serverId = sib.serverId,
                    remotePath = sib.remotePath
                )
            }
        val idx = playlist.indexOfFirst { it.mediaKey == mediaKey }.coerceAtLeast(0)

        if (localFile != null) {
            val unified = UnifiedVideoItem(
                mediaKey = mediaKey,
                sourceType = VideoSourceType.OPENLIST,
                title = item.title,
                subtitle = "已缓存 · ${item.artist.takeIf { it != "未知歌手" } ?: "OpenList"}",
                localFilePath = localFile,
                cachedSongId = cached.id,
                serverId = item.serverId,
                remotePath = item.remotePath
            )
            _videoHubState.value = _videoHubState.value.copy(
                currentVideo = unified,
                activePlaylist = playlist,
                activePlaylistIndex = idx,
                resumeNoticeMs = resumeMs
            )
            loadExternalSubtitleForCached(cached.localSubtitlePath, cached.subtitleFormat)
            playerController.playLocalFile(
                localPath = localFile,
                forceReload = startFromBeginning,
                title = item.title,
                artist = item.artist,
                resumePositionMs = resumeMs,
                playbackSpeed = targetSpeed
            )
            setStageFullscreen(true)
            if (resumeMs > 0L) {
                showToast("已从本地缓存 ${com.example.data.model.MediaFileParser.formatDurationMs(resumeMs)} 续播")
            }
            return@launch
        }

        // Not cached yet -> Cinema mode streams directly without waiting for full download!
        val endpoint = repository.resolveOpenListStreamEndpoint(item.serverId, item.remotePath)
        endpoint.onSuccess { (streamUrl, authHeader) ->
            val unified = UnifiedVideoItem(
                mediaKey = mediaKey,
                sourceType = VideoSourceType.OPENLIST,
                title = item.title,
                subtitle = "流式直连 · ${item.artist.takeIf { it != "未知歌手" } ?: "OpenList"}",
                streamUrl = streamUrl,
                authHeader = authHeader,
                cachedSongId = cached?.id,
                serverId = item.serverId,
                remotePath = item.remotePath
            )
            _videoHubState.value = _videoHubState.value.copy(
                currentVideo = unified,
                activePlaylist = playlist,
                activePlaylistIndex = idx,
                resumeNoticeMs = resumeMs
            )
            _currentSubtitleCues.value = emptyList()
            playerController.playVideoStream(
                streamUrl = streamUrl,
                displayTitle = item.title,
                authHeader = authHeader,
                forceReload = startFromBeginning,
                resumePositionMs = resumeMs,
                title = item.title,
                subtitle = unified.subtitle,
                playbackSpeed = targetSpeed
            )
            setStageFullscreen(true)
            if (resumeMs > 0L) {
                showToast("流式秒播 · 已从 ${com.example.data.model.MediaFileParser.formatDurationMs(resumeMs)} 续播")
            }
        }.onFailure { err ->
            showToast("无法解析视频直链：${err.message ?: "请检查 OpenList 配置"}")
        }
    }
}

fun KtvViewModel.cacheOpenListVideoOffline(item: RemoteMediaItem) {
    viewModelScope.launch {
        val song = repository.cacheRemoteVideoWithoutQueue(item)
        if (song.downloadStatus == DownloadStatus.COMPLETED.name) {
            showToast("「${item.title}」已在本地缓存")
        } else {
            showToast("已加入后台离线缓存：${item.title}")
        }
    }
}

fun KtvViewModel.cacheCurrentOpenListVideo() {
    val cur = _videoHubState.value.currentVideo ?: return
    val srvId = cur.serverId ?: return
    val path = cur.remotePath ?: return
    val fileName = path.substringAfterLast('/').ifBlank { "${cur.title}.mp4" }
    cacheOpenListVideoOffline(
        RemoteMediaItem(
            serverId = srvId,
            remotePath = path,
            name = fileName,
            isDirectory = false,
            sizeBytes = 0L,
            title = cur.title,
            artist = cur.subtitle,
            parentPath = path.substringBeforeLast('/', "/").ifEmpty { "/" },
            isVideo = true,
            isSubtitle = false
        )
    )
}

/**
 * Fallback in KTV sub-mode when the current queued MV is still downloading:
 * lets the user start streaming immediately without blocking on full offline cache.
 */
fun KtvViewModel.streamCurrentKtvSongNow() {
    val head = currentQueueItem.value ?: return
    viewModelScope.launch {
        val endpoint = repository.resolveOpenListStreamEndpoint(head.serverId, head.remotePath)
        endpoint.onSuccess { (url, authHeader) ->
            val unified = UnifiedVideoItem(
                mediaKey = "openlist:${head.serverId}:${head.remotePath}",
                sourceType = VideoSourceType.OPENLIST,
                title = head.title,
                subtitle = "${head.orderedBy} · 流式试播中",
                streamUrl = url,
                authHeader = authHeader,
                cachedSongId = head.cachedSongId,
                serverId = head.serverId,
                remotePath = head.remotePath
            )
            _videoHubState.value = _videoHubState.value.copy(currentVideo = unified)
            playerController.playVideoStream(
                streamUrl = url,
                displayTitle = head.title,
                authHeader = authHeader,
                forceReload = true,
                title = head.title,
                subtitle = head.artist,
                playbackSpeed = 1.0f
            )
            showToast("已开启流式直连试播，后台继续为您缓存")
        }.onFailure { err ->
            showToast("流式直连失败：${err.message}")
        }
    }
}

fun KtvViewModel.importLocalVideos(uris: List<Uri>) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
        val count = repository.importLocalVideoUris(uris)
        showToast(if (count > 0) "已导入 $count 个本地视频" else "未检测到可导入的视频文件")
    }
}

fun KtvViewModel.importLocalVideoFolder(treeUri: Uri) {
    viewModelScope.launch {
        showToast("正在扫描所选目录中的视频...")
        val count = repository.importLocalVideoFolder(treeUri)
        showToast(if (count > 0) "已从目录导入 $count 个本地视频" else "该目录内未找到支持的视频文件")
    }
}

fun KtvViewModel.deleteLocalVideo(id: Long) {
    viewModelScope.launch {
        repository.deleteLocalVideo(id)
        showToast("已从本地视频列表移除")
    }
}

fun KtvViewModel.clearLocalVideos() {
    viewModelScope.launch {
        repository.clearLocalVideos()
        showToast("已清空本地视频列表")
    }
}

fun KtvViewModel.playLocalVideo(
    video: LocalVideoEntity,
    allLocal: List<LocalVideoEntity> = emptyList(),
    startFromBeginning: Boolean = false
) {
    viewModelScope.launch {
        persistCurrentVideoProgress(force = true)
        if (!LocalVideoImporter.isUriReadable(getApplication(), video.contentUri)) {
            showToast("该本地视频访问授权已失效，请重新导入")
            return@launch
        }
        if (settings.value.appMode != AppMode.VIDEO) {
            settingsStore.updateAppMode(AppMode.VIDEO)
        }
        val mediaKey = "local:${video.contentUri}"
        val localHist = repository.getVideoWatchHistory(mediaKey)
        val autoResume = settings.value.videoAutoResume && !startFromBeginning
        val resumeMs = if (autoResume && localHist != null && !localHist.completed && localHist.positionMs >= 5_000L) {
            localHist.positionMs
        } else 0L
        val targetSpeed = localHist?.playbackSpeed ?: settings.value.videoDefaultSpeed

        val unified = UnifiedVideoItem(
            mediaKey = mediaKey,
            sourceType = VideoSourceType.LOCAL,
            title = video.title,
            subtitle = video.folderName,
            contentUri = video.contentUri,
            durationMs = video.durationMs,
            localSubtitleUri = video.subtitleUri
        )
        val playlist = (if (allLocal.isNotEmpty()) allLocal else listOf(video)).map { lv ->
            UnifiedVideoItem(
                mediaKey = "local:${lv.contentUri}",
                sourceType = VideoSourceType.LOCAL,
                title = lv.title,
                subtitle = lv.folderName,
                contentUri = lv.contentUri,
                durationMs = lv.durationMs,
                localSubtitleUri = lv.subtitleUri
            )
        }
        val idx = playlist.indexOfFirst { it.mediaKey == mediaKey }.coerceAtLeast(0)

        _videoHubState.value = _videoHubState.value.copy(
            currentVideo = unified,
            activePlaylist = playlist,
            activePlaylistIndex = idx,
            resumeNoticeMs = resumeMs
        )
        if (!video.subtitleUri.isNullOrBlank()) {
            val cues = LocalVideoImporter.parseSubtitleFromUri(getApplication(), Uri.parse(video.subtitleUri))
            _currentSubtitleCues.value = cues
        } else {
            _currentSubtitleCues.value = emptyList()
        }

        playerController.playContentUri(
            uriString = video.contentUri,
            displayTitle = video.title,
            forceReload = startFromBeginning,
            resumePositionMs = resumeMs,
            playbackSpeed = targetSpeed
        )
        setStageFullscreen(true)
        if (resumeMs > 0L) {
            showToast("已从 ${com.example.data.model.MediaFileParser.formatDurationMs(resumeMs)} 续播")
        }
    }
}

fun KtvViewModel.attachLocalSubtitleToCurrentVideo(subtitleUri: Uri) {
    viewModelScope.launch {
        val cues = LocalVideoImporter.parseSubtitleFromUri(getApplication(), subtitleUri)
        if (cues.isEmpty()) {
            showToast("未能解析该字幕文件（支持 SRT / ASS / LRC / VTT）")
            return@launch
        }
        _currentSubtitleCues.value = cues
        // Disable embedded subtitle track so external overlay won't double-render
        playerController.selectSubtitleTrack(null)
        val cur = _videoHubState.value.currentVideo
        if (cur != null && cur.sourceType == VideoSourceType.LOCAL && !cur.contentUri.isNullOrBlank()) {
            repository.getLocalVideoByUri(cur.contentUri)?.let { entity ->
                repository.attachLocalSubtitle(entity.id, subtitleUri.toString())
            }
            _videoHubState.value = _videoHubState.value.copy(
                currentVideo = cur.copy(localSubtitleUri = subtitleUri.toString())
            )
        }
        showToast("已挂载本地外挂字幕（共 ${cues.size} 条）")
    }
}

fun KtvViewModel.playFromWatchHistory(entry: VideoWatchHistoryEntity) {
    viewModelScope.launch {
        when (runCatching { VideoSourceType.valueOf(entry.sourceType) }.getOrDefault(VideoSourceType.OPENLIST)) {
            VideoSourceType.JELLYFIN -> {
                val itemId = entry.jellyfinItemId ?: entry.mediaKey.removePrefix("jellyfin:")
                val cfg = settings.value.jellyfinConfig
                if (!cfg.isConfigured) {
                    showToast("请先配置 Jellyfin 服务器")
                    return@launch
                }
                val detail = jellyfinClient.fetchVideoItemDetail(cfg, itemId)
                detail.onSuccess { playJellyfinVideo(it) }
                    .onFailure { showToast("无法恢复 Jellyfin 影片：${it.message}") }
            }
            VideoSourceType.OPENLIST -> {
                val srvId = entry.serverId ?: repository.getActiveServer()?.id
                val remotePath = entry.remotePath
                if (srvId == null || remotePath.isNullOrBlank()) {
                    showToast("无法恢复网盘影片路径")
                    return@launch
                }
                val name = remotePath.substringAfterLast('/').ifBlank { entry.title }
                playOpenListVideoCinema(
                    RemoteMediaItem(
                        serverId = srvId,
                        remotePath = remotePath,
                        name = name,
                        isDirectory = false,
                        sizeBytes = 0L,
                        title = entry.title,
                        artist = entry.subtitle,
                        parentPath = remotePath.substringBeforeLast('/', "/").ifEmpty { "/" },
                        isVideo = true,
                        isSubtitle = false
                    )
                )
            }
            VideoSourceType.LOCAL -> {
                val uri = entry.streamOrUri.ifBlank { entry.mediaKey.removePrefix("local:") }
                val existing = repository.getLocalVideoByUri(uri) ?: LocalVideoEntity(
                    contentUri = uri,
                    title = entry.title,
                    folderName = entry.subtitle.ifBlank { "本地视频" },
                    durationMs = entry.durationMs
                )
                playLocalVideo(existing)
            }
        }
    }
}

fun KtvViewModel.deleteWatchHistoryItem(mediaKey: String) {
    viewModelScope.launch {
        repository.deleteVideoWatchHistory(mediaKey)
    }
}

fun KtvViewModel.playCinemaPlaylistIndex(index: Int) {
    val list = _videoHubState.value.activePlaylist
    val target = list.getOrNull(index) ?: return
    viewModelScope.launch {
        persistCurrentVideoProgress(force = true)
        when (target.sourceType) {
            VideoSourceType.JELLYFIN -> {
                val itemId = target.jellyfinItemId ?: return@launch
                val cfg = settings.value.jellyfinConfig
                jellyfinClient.fetchVideoItemDetail(cfg, itemId).onSuccess { detail ->
                    val unified = detail.toUnifiedVideoItem()
                    _videoHubState.value = _videoHubState.value.copy(
                        currentVideo = unified,
                        activePlaylistIndex = index,
                        resumeNoticeMs = 0L
                    )
                    playerController.playVideoStream(
                        streamUrl = detail.streamUrl,
                        displayTitle = unified.title,
                        authHeader = detail.authHeader,
                        forceReload = true,
                        resumePositionMs = 0L,
                        title = unified.title,
                        subtitle = unified.subtitle,
                        artworkUrl = unified.artworkUrl,
                        playbackSpeed = playerState.value.playbackSpeed
                    )
                }.onFailure { showToast("切集失败：${it.message}") }
            }
            VideoSourceType.OPENLIST -> {
                val srvId = target.serverId ?: return@launch
                val path = target.remotePath ?: return@launch
                val remote = RemoteMediaItem(
                    serverId = srvId,
                    remotePath = path,
                    name = path.substringAfterLast('/'),
                    isDirectory = false,
                    sizeBytes = 0L,
                    title = target.title,
                    artist = target.subtitle,
                    parentPath = path.substringBeforeLast('/', "/").ifEmpty { "/" },
                    isVideo = true,
                    isSubtitle = false
                )
                playOpenListVideoCinema(remote, startFromBeginning = true)
                _videoHubState.value = _videoHubState.value.copy(activePlaylistIndex = index)
            }
            VideoSourceType.LOCAL -> {
                val uri = target.contentUri ?: return@launch
                val entity = repository.getLocalVideoByUri(uri) ?: LocalVideoEntity(
                    contentUri = uri,
                    title = target.title,
                    folderName = target.subtitle,
                    durationMs = target.durationMs
                )
                playLocalVideo(entity, startFromBeginning = true)
                _videoHubState.value = _videoHubState.value.copy(activePlaylistIndex = index)
            }
        }
    }
}

fun KtvViewModel.playNextCinemaVideo() {
    val st = _videoHubState.value
    if (st.activePlaylist.isEmpty()) return
    val next = st.activePlaylistIndex + 1
    if (next in st.activePlaylist.indices) {
        playCinemaPlaylistIndex(next)
    } else {
        showToast("已是播放列表最后一项")
    }
}

fun KtvViewModel.playPreviousCinemaVideo() {
    val st = _videoHubState.value
    if (st.activePlaylist.isEmpty()) return
    val prev = st.activePlaylistIndex - 1
    if (prev in st.activePlaylist.indices) {
        playCinemaPlaylistIndex(prev)
    } else {
        playerController.replay()
    }
}

fun KtvViewModel.restartCurrentVideoFromBeginning() {
    playerController.replay()
    _videoHubState.value = _videoHubState.value.copy(resumeNoticeMs = 0L)
    showToast("已从头开始播放")
}

fun KtvViewModel.dismissResumeNotice() {
    _videoHubState.value = _videoHubState.value.copy(resumeNoticeMs = 0L)
}

fun KtvViewModel.setVideoPlaybackSpeed(speed: Float) {
    val applied = playerController.setPlaybackSpeed(speed)
    viewModelScope.launch {
        settingsStore.updateVideoDefaultSpeed(applied)
    }
    showToast("视频倍速已设为 ${formatVideoSpeedLabel(applied)}")
}

fun KtvViewModel.setVideoAutoResume(enabled: Boolean) {
    viewModelScope.launch {
        settingsStore.updateVideoAutoResume(enabled)
        showToast(if (enabled) "已开启自动断点续播" else "已关闭自动断点续播")
    }
}

internal fun KtvViewModel.loadExternalSubtitleForCached(subPath: String?, format: String?) {
    viewModelScope.launch {
        if (subPath.isNullOrBlank()) {
            _currentSubtitleCues.value = emptyList()
        } else {
            val cues = withContext(Dispatchers.IO) {
                subtitleSearchService.loadLocalSubtitleCues(subPath, format)
            }
            _currentSubtitleCues.value = cues
        }
    }
}

internal fun KtvViewModel.persistCurrentVideoProgress(force: Boolean = false) {
    val st = settings.value
    if (st.appMode != AppMode.VIDEO) return
    val cur = _videoHubState.value.currentVideo ?: return
    val p = playerState.value
    if (p.isAudioOnlyStream) return
    val pos = p.positionMs.coerceAtLeast(0L)
    val dur = p.durationMs.coerceAtLeast(cur.durationMs).coerceAtLeast(0L)
    if (!force && pos < 2_000L) return

    val completed = dur > 10_000L && pos >= (dur * 0.95).toLong()
    val entry = VideoWatchHistoryEntity(
        mediaKey = cur.mediaKey,
        sourceType = cur.sourceType.name,
        title = cur.title,
        subtitle = cur.subtitle,
        artworkUrl = cur.artworkUrl,
        streamOrUri = cur.contentUri ?: cur.streamUrl ?: cur.localFilePath.orEmpty(),
        serverId = cur.serverId,
        remotePath = cur.remotePath,
        jellyfinItemId = cur.jellyfinItemId,
        positionMs = if (completed) 0L else pos,
        durationMs = dur,
        playbackSpeed = p.playbackSpeed,
        completed = completed,
        lastWatchedAt = System.currentTimeMillis()
    )
    viewModelScope.launch {
        repository.saveVideoWatchProgress(entry)
        if (cur.sourceType == VideoSourceType.JELLYFIN &&
            !cur.jellyfinItemId.isNullOrBlank() &&
            st.jellyfinConfig.isConfigured &&
            pos > 0L
        ) {
            jellyfinClient.reportPlaybackProgress(
                config = st.jellyfinConfig,
                itemId = cur.jellyfinItemId,
                positionMs = pos,
                isPaused = !p.isPlaying,
                isStart = false
            )
        }
    }
}

fun formatVideoSpeedLabel(speed: Float): String {
    return when {
        kotlin.math.abs(speed - 1.0f) < 0.01f -> "1.0x"
        kotlin.math.abs(speed - speed.toInt()) < 0.01f -> "${speed.toInt()}.0x"
        else -> String.format("%.2fx", speed).trimEnd('0').trimEnd('.') + "x"
    }
}
