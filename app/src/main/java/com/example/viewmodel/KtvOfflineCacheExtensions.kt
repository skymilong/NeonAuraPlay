package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.data.local.OfflineMusicCatalogSnapshot
import com.example.data.local.OfflineMusicCatalogStore
import com.example.data.model.HomeConnectionStatus
import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinTrack
import com.example.data.model.MediaFileParser
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.KtvDiagnosticsLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun KtvViewModel.currentOfflineServerKey(cfg: JellyfinConfig = settings.value.jellyfinConfig): String =
    OfflineMusicCatalogStore.buildServerKey(
        serverUrl = cfg.serverUrl,
        userIdOrName = cfg.userId.ifBlank { cfg.username }
    )

/**
 * Hydrates cached Jellyfin catalog metadata immediately so cold start and offline fallback
 * display meaningful playlists, albums, favorites, and tracks without blank loading states.
 */
internal suspend fun KtvViewModel.hydrateOfflineCatalogSnapshot(
    cfg: JellyfinConfig,
    forceReplaceEmptyOnly: Boolean = true
): OfflineMusicCatalogSnapshot? = withContext(Dispatchers.IO) {
    if (!cfg.isConfigured) return@withContext null
    val serverKey = currentOfflineServerKey(cfg)
    val snapshot = offlineCatalogStore.loadSnapshot(expectedServerKey = serverKey)
        ?: offlineCatalogStore.loadSnapshot(expectedServerKey = null)
        ?: return@withContext null

    val cur = _musicState.value
    val shouldHydrate = !forceReplaceEmptyOnly || (
        cur.libraries.isEmpty() &&
            cur.albums.isEmpty() &&
            cur.tracks.isEmpty() &&
            cur.dailyPicks.isEmpty()
        )
    if (shouldHydrate) {
        val rebuiltDaily = snapshot.dailyPicks.map { jellyfinClient.rebuildTrackUrls(cfg, it) }
        val rebuiltRecent = snapshot.recentTracks.map { jellyfinClient.rebuildTrackUrls(cfg, it) }
        val rebuiltTracks = snapshot.tracks.map { jellyfinClient.rebuildTrackUrls(cfg, it) }
        _musicState.value = cur.copy(
            libraries = cur.libraries.ifEmpty { snapshot.libraries },
            selectedLibraryId = cur.selectedLibraryId ?: snapshot.selectedLibraryId,
            playlists = cur.playlists.ifEmpty { snapshot.playlists },
            dailyPicks = cur.dailyPicks.ifEmpty { rebuiltDaily },
            recentTracks = cur.recentTracks.ifEmpty { rebuiltRecent },
            latestAlbums = cur.latestAlbums.ifEmpty { snapshot.latestAlbums },
            albums = cur.albums.ifEmpty { snapshot.albums },
            albumsTotalCount = cur.albumsTotalCount.coerceAtLeast(snapshot.albums.size),
            artists = cur.artists.ifEmpty { snapshot.artists },
            artistsTotalCount = cur.artistsTotalCount.coerceAtLeast(snapshot.artists.size),
            tracks = cur.tracks.ifEmpty { rebuiltTracks },
            tracksTotalCount = cur.tracksTotalCount.coerceAtLeast(rebuiltTracks.size),
            lastSyncAtMs = cur.lastSyncAtMs.coerceAtLeast(snapshot.savedAtMs)
        )
    }
    snapshot
}

/**
 * Persists a lightweight snapshot of the currently loaded Jellyfin music/audiobook metadata.
 */
internal fun KtvViewModel.persistCurrentMusicCatalogSnapshot(cfg: JellyfinConfig) {
    if (!cfg.isConfigured) return
    val st = _musicState.value
    val serverKey = currentOfflineServerKey(cfg)
    val snapshot = OfflineMusicCatalogSnapshot(
        serverKey = serverKey,
        savedAtMs = System.currentTimeMillis(),
        libraries = st.libraries,
        selectedLibraryId = st.selectedLibraryId,
        playlists = st.playlists,
        dailyPicks = st.dailyPicks,
        recentTracks = st.recentTracks,
        latestAlbums = st.latestAlbums,
        albums = st.albums,
        artists = st.artists,
        tracks = st.tracks,
        playedTracksMeta = buildList {
            st.currentTrack?.takeIf { !it.isChartPreview }?.let { add(it) }
            addAll(st.recentTracks.filterNot { it.isChartPreview })
            addAll(st.favoriteTracks.filterNot { it.isChartPreview })
            addAll(st.queue.filterNot { it.isChartPreview })
        }
    )
    viewModelScope.launch(Dispatchers.IO) {
        offlineCatalogStore.saveSnapshot(snapshot)
        refreshAudioCacheStatsInternal()
    }
}

internal fun KtvViewModel.recordTrackPlayedForOfflineCache(track: JellyfinTrack) {
    if (track.isChartPreview || track.id.isBlank()) return
    val cfg = settings.value.jellyfinConfig
    val serverKey = currentOfflineServerKey(cfg)
    viewModelScope.launch(Dispatchers.IO) {
        offlineCatalogStore.recordPlayedTrack(serverKey, track)
    }
}

/**
 * Refreshes local audio stream cache + metadata/lyrics cache statistics and updates
 * [musicCacheState] with the ordered list of fully cached, offline-playable tracks.
 */
fun KtvViewModel.refreshAudioCacheStats() {
    viewModelScope.launch(Dispatchers.IO) {
        refreshAudioCacheStatsInternal()
    }
}

internal fun KtvViewModel.refreshAudioCacheStatsInternal() {
    val maxBytes = settings.value.audioCacheMaxMb.coerceIn(256, 16384).toLong() * 1024L * 1024L
    val stats = audioStreamCache.inspectStats(maxBytesOverride = maxBytes)
    val metaBytes = offlineCatalogStore.computeStorageBytes()

    val cfg = settings.value.jellyfinConfig
    val snapshot = offlineCatalogStore.loadSnapshot(expectedServerKey = null)
    val st = _musicState.value

    // Build lookup map of known track metadata so every fully cached track displays its real title/artist/cover
    val trackById = LinkedHashMap<String, JellyfinTrack>()
    val orderedCandidates = buildList {
        st.currentTrack?.let { add(it) }
        addAll(st.queue)
        addAll(st.recentTracks)
        addAll(st.favoriteTracks)
        addAll(st.dailyPicks)
        addAll(st.tracks)
        if (snapshot != null) {
            addAll(snapshot.playedTracksMeta)
            addAll(snapshot.recentTracks)
            addAll(snapshot.dailyPicks)
            addAll(snapshot.tracks)
        }
    }
    for (t in orderedCandidates) {
        if (t.id.isNotBlank() && !t.isChartPreview && t.id !in trackById) {
            trackById[t.id] = if (cfg.isConfigured) jellyfinClient.rebuildTrackUrls(cfg, t) else t
        }
    }

    val fullyCachedList = buildList {
        // First add cached tracks in metadata recency order
        trackById.forEach { (id, track) ->
            if (id in stats.fullyCachedTrackIds) {
                add(track)
            }
        }
        // Fallback placeholder for any cached audio resource whose metadata was evicted
        stats.fullyCachedTrackIds.forEach { id ->
            if (id !in trackById) {
                add(
                    JellyfinTrack(
                        id = id,
                        title = "已缓存曲目 (${id.take(8)})",
                        artist = "本地缓存",
                        album = "",
                        streamUrl = "http://offline.local/Audio/$id/stream"
                    )
                )
            }
        }
    }

    _musicCacheState.value = _musicCacheState.value.copy(
        audioUsedBytes = stats.usedBytes,
        metadataUsedBytes = metaBytes,
        maxBytes = stats.maxBytes,
        fullyCachedTrackIds = stats.fullyCachedTrackIds,
        partialCachedCount = stats.partialCachedCount,
        cachedTracks = fullyCachedList,
        perTrackBytes = stats.perTrackBytes,
        isRefreshing = false,
        isClearing = false
    )
}

fun KtvViewModel.updateAudioCacheMaxMb(maxMb: Int) {
    val clamped = maxMb.coerceIn(256, 16384)
    viewModelScope.launch {
        settingsStore.updateAudioCacheMaxMb(clamped)
        val freed = withContext(Dispatchers.IO) {
            audioStreamCache.updateMaxBytes(clamped.toLong() * 1024L * 1024L)
        }
        refreshAudioCacheStatsInternal()
        val label = if (clamped >= 1024) "${clamped / 1024} GB" else "$clamped MB"
        val suffix = if (freed > 0L) "，已自动释放 ${MediaFileParser.formatFileSize(freed)}" else ""
        showToast("音频边听边存上限已设为 $label$suffix")
    }
}

fun KtvViewModel.removeCachedMusicTrack(trackId: String) {
    val cleanId = trackId.trim()
    if (cleanId.isEmpty()) return
    viewModelScope.launch {
        val freed = withContext(Dispatchers.IO) {
            offlineCatalogStore.removeLyrics(cleanId)
            audioStreamCache.removeTrack(cleanId)
        }
        withContext(Dispatchers.IO) {
            refreshAudioCacheStatsInternal()
        }
        val sizeText = if (freed > 0L) "（释放 ${MediaFileParser.formatFileSize(freed)}）" else ""
        showToast("已删除该曲目本地缓存$sizeText")
    }
}

fun KtvViewModel.clearAllMusicLocalCache(includeMetadata: Boolean = true) {
    if (_musicCacheState.value.isClearing) return
    _musicCacheState.value = _musicCacheState.value.copy(isClearing = true)
    viewModelScope.launch {
        val freedBytes = withContext(Dispatchers.IO) {
            val audioFreed = audioStreamCache.clearAll()
            val metaFreed = if (includeMetadata) offlineCatalogStore.clearAll() else 0L
            audioFreed + metaFreed
        }
        withContext(Dispatchers.IO) {
            refreshAudioCacheStatsInternal()
        }
        val label = if (freedBytes > 0L) MediaFileParser.formatFileSize(freedBytes) else "0 B"
        KtvDiagnosticsLog.info(DiagCategory.PLAYER, "已清理本地音乐与元数据缓存，释放 $label")
        showToast("已清理本地缓存，共释放 $label")
    }
}

/**
 * Plays a locally cached track (and queues all other offline-playable tracks) immediately,
 * working seamlessly even when Jellyfin is unreachable.
 */
fun KtvViewModel.playOfflineCachedTrack(track: JellyfinTrack) {
    val cachedList = _musicCacheState.value.cachedTracks.ifEmpty { listOf(track) }
    val ordered = if (cachedList.any { it.id == track.id }) cachedList else listOf(track) + cachedList
    playJellyfinTrack(track, ordered)
}

fun KtvViewModel.playAllOfflineCachedTracks() {
    val cachedList = _musicCacheState.value.cachedTracks
    if (cachedList.isEmpty()) {
        showToast("暂无完整缓存到本地的曲目，在线听歌时会自动边听边存")
        return
    }
    playJellyfinTrack(cachedList.first(), cachedList)
}

/**
 * Unified Home "Overall Refresh" button handler:
 * - Refreshes Jellyfin library, views, daily picks, albums & favorites (reconnecting if offline)
 * - Refreshes music-bridge charts & audiobook subscription updates (when configured)
 * - Re-scans local stream-and-cache storage stats
 */
fun KtvViewModel.refreshHomeAll() {
    val jfCfg = settings.value.jellyfinConfig
    if (!jfCfg.isConfigured) {
        showToast("请先配置 Jellyfin 媒体服务器")
        return
    }
    _musicState.value = _musicState.value.copy(
        connectionStatus = HomeConnectionStatus.SYNCING,
        error = null
    )
    loadJellyfinLibrary(
        configOverride = jfCfg,
        libraryIdOverride = _musicState.value.selectedLibraryId,
        userInitiatedRefresh = true
    )
    if (settings.value.chartBridgeConfig.isConfigured) {
        loadMusicCharts(force = true)
        refreshSubscriptionUpdates(silent = true)
    }
    refreshAudioCacheStats()
}
