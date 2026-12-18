package com.example.data.repo

import android.content.Context
import android.net.Uri
import com.example.data.local.CachedSongEntity
import com.example.data.local.IndexedMediaEntity
import com.example.data.local.KtvDatabase
import com.example.data.local.LocalVideoEntity
import com.example.data.local.LocalVideoImporter
import com.example.data.local.MediaServerEntity
import com.example.data.local.PersonalPlaylistItemEntity
import com.example.data.local.QueueItemEntity
import com.example.data.local.SingerSongStatEntity
import com.example.data.local.VideoWatchHistoryEntity
import com.example.data.model.AppSettings
import com.example.data.model.DownloadStatus
import com.example.data.model.LibraryIndexStatus
import com.example.data.model.MediaFileParser
import com.example.data.model.ProtocolMode
import com.example.data.model.QueueItemStatus
import com.example.data.model.RemoteMediaItem
import com.example.data.model.SingerSummary
import com.example.data.model.SubtitleCandidate
import com.example.data.network.OpenListWebDavClient
import com.example.data.network.ServerConnectionResult
import com.example.data.settings.SettingsStore
import com.example.data.subtitle.SubtitleSearchService
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.KtvDiagnosticsLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

class KtvRepository(
    context: Context,
    private val db: KtvDatabase,
    val settingsStore: SettingsStore,
    val openListClient: OpenListWebDavClient,
    val subtitleSearchService: SubtitleSearchService
) {
    private val appContext = context.applicationContext
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadMutex = Mutex()
    private val queueMutex = Mutex()

    val cacheRootDir: File by lazy {
        val base = appContext.getExternalFilesDir("ktv_cache")
            ?: File(appContext.filesDir, "ktv_cache")
        base.apply { mkdirs() }
    }

    private val videoCacheDir: File by lazy { File(cacheRootDir, "videos").apply { mkdirs() } }
    private val subtitleCacheDir: File by lazy { File(cacheRootDir, "subtitles").apply { mkdirs() } }

    val serversFlow: Flow<List<MediaServerEntity>> = db.mediaServerDao().observeAll()
    val cachedSongsFlow: Flow<List<CachedSongEntity>> = db.cachedSongDao().observeAll()
    val activeQueueFlow: Flow<List<QueueItemEntity>> = db.queueDao().observeActiveQueue()
    val allSingerStatsFlow: Flow<List<SingerSongStatEntity>> = db.singerStatsDao().observeAllStats()
    val allPersonalPlaylistsFlow: Flow<List<PersonalPlaylistItemEntity>> = db.personalPlaylistDao().observeAll()
    val localVideosFlow: Flow<List<LocalVideoEntity>> = db.localVideoDao().observeAll()
    val videoWatchHistoryFlow: Flow<List<VideoWatchHistoryEntity>> = db.videoWatchHistoryDao().observeRecent(30)
    val settingsFlow: Flow<AppSettings> = settingsStore.settingsFlow

    val singerSummariesFlow: Flow<List<SingerSummary>> = allSingerStatsFlow.map { stats ->
        stats.groupBy { it.username }
            .map { (user, entries) ->
                SingerSummary(
                    username = user,
                    totalSings = entries.sumOf { it.singCount },
                    distinctSongs = entries.size,
                    lastSungAt = entries.maxOfOrNull { it.lastSungAt } ?: 0L
                )
            }
            .sortedByDescending { it.totalSings }
    }

    private val _activeDownloadSongId = MutableStateFlow<Long?>(null)
    val activeDownloadSongId: StateFlow<Long?> = _activeDownloadSongId.asStateFlow()

    private val _indexStatus = MutableStateFlow(LibraryIndexStatus())
    val indexStatus: StateFlow<LibraryIndexStatus> = _indexStatus.asStateFlow()

    private var downloadJob: Job? = null
    private var indexingJob: Job? = null

    init {
        // Recover interrupted downloads and silently warm up local media index for active server
        repoScope.launch {
            db.cachedSongDao().getCompleted()
            kickDownloadScheduler()
            val active = db.mediaServerDao().getActiveServer()
            if (active != null) {
                val existingCount = db.indexedMediaDao().getCountForServer(active.id)
                _indexStatus.value = LibraryIndexStatus(
                    isIndexing = false,
                    indexedCount = existingCount,
                    message = if (existingCount > 0) "已索引 $existingCount 首曲目" else null
                )
                if (existingCount == 0) {
                    startSilentLibraryIndexing(active, force = false)
                }
            }
        }
    }

    // --- Media Servers ---

    suspend fun getActiveServer(): MediaServerEntity? = db.mediaServerDao().getActiveServer()

    suspend fun saveServer(server: MediaServerEntity, setActive: Boolean = true): Long {
        if (setActive) db.mediaServerDao().clearActiveFlags()
        val id = if (server.id == 0L) {
            db.mediaServerDao().insert(server.copy(isActive = setActive))
        } else {
            db.mediaServerDao().update(server.copy(isActive = setActive))
            server.id
        }
        if (setActive) {
            db.mediaServerDao().markActive(id)
            db.mediaServerDao().getById(id)?.let { saved ->
                startSilentLibraryIndexing(saved, force = true)
            }
        }
        return id
    }

    suspend fun setActiveServer(id: Long) {
        db.mediaServerDao().clearActiveFlags()
        db.mediaServerDao().markActive(id)
        db.mediaServerDao().getById(id)?.let { active ->
            val count = db.indexedMediaDao().getCountForServer(active.id)
            _indexStatus.value = LibraryIndexStatus(indexedCount = count)
            if (count == 0) startSilentLibraryIndexing(active, force = false)
        }
    }

    suspend fun deleteServer(id: Long) {
        db.indexedMediaDao().deleteByServer(id)
        db.mediaServerDao().deleteById(id)
    }

    suspend fun getAllServers(): List<MediaServerEntity> = db.mediaServerDao().getAll()

    suspend fun replaceImportedServers(importedServers: List<MediaServerEntity>) {
        val existing = db.mediaServerDao().getAll()
        existing.forEach { db.indexedMediaDao().deleteByServer(it.id) }
        db.mediaServerDao().deleteAll()
        if (importedServers.isEmpty()) {
            _indexStatus.value = LibraryIndexStatus()
            return
        }
        val activeIndex = importedServers.indexOfFirst { it.isActive }.let { if (it >= 0) it else 0 }
        var activeSavedId: Long? = null
        importedServers.forEachIndexed { idx, srv ->
            val shouldBeActive = idx == activeIndex
            val newId = db.mediaServerDao().insert(
                srv.copy(id = 0L, isActive = shouldBeActive, createdAt = System.currentTimeMillis() + idx)
            )
            if (shouldBeActive) activeSavedId = newId
        }
        activeSavedId?.let { id ->
            db.mediaServerDao().markActive(id)
            db.mediaServerDao().getById(id)?.let { active ->
                startSilentLibraryIndexing(active, force = true)
            }
        }
    }

    suspend fun testServer(server: MediaServerEntity): ServerConnectionResult {
        return openListClient.testConnection(server)
    }

    // --- Seamless Background Auto-Indexing for OpenList & Pure WebDAV ---

    fun startSilentLibraryIndexing(server: MediaServerEntity, force: Boolean = false) {
        indexingJob?.cancel()
        indexingJob = repoScope.launch {
            runCatching {
                val existingCount = db.indexedMediaDao().getCountForServer(server.id)
                if (!force && existingCount > 0) {
                    _indexStatus.value = LibraryIndexStatus(
                        isIndexing = false,
                        indexedCount = existingCount,
                        message = "已索引 $existingCount 首"
                    )
                    return@launch
                }
                if (force) {
                    db.indexedMediaDao().deleteByServer(server.id)
                }
                _indexStatus.value = LibraryIndexStatus(
                    isIndexing = true,
                    indexedCount = 0,
                    scannedDirs = 0,
                    message = "后台静默扫描曲库中..."
                )
                KtvDiagnosticsLog.info(DiagCategory.NETWORK, "开始静默建立本地曲库索引: ${server.name} (${server.rootFolder})")

                val queue = ArrayDeque<Pair<String, Int>>()
                val visited = HashSet<String>()
                queue.add(server.rootFolder.ifBlank { "/" } to 0)

                var totalIndexed = 0
                var scannedDirs = 0
                val maxDirs = 65
                val maxDepth = 4
                val maxItems = 2500

                while (queue.isNotEmpty() && scannedDirs < maxDirs && totalIndexed < maxItems) {
                    val (dirPath, depth) = queue.removeFirst()
                    if (!visited.add(dirPath)) continue
                    scannedDirs++

                    val items = runCatching { openListClient.listDirectory(server, dirPath) }
                        .getOrDefault(emptyList())

                    val videoEntities = items
                        .filter { !it.isDirectory && it.isVideo }
                        .map { it.toIndexedEntity() }

                    if (videoEntities.isNotEmpty()) {
                        db.indexedMediaDao().upsertAll(videoEntities)
                        totalIndexed = db.indexedMediaDao().getCountForServer(server.id)
                    }

                    if (depth < maxDepth) {
                        items.filter { it.isDirectory }.forEach { folder ->
                            if (folder.remotePath !in visited) {
                                queue.add(folder.remotePath to (depth + 1))
                            }
                        }
                    }

                    _indexStatus.value = LibraryIndexStatus(
                        isIndexing = true,
                        indexedCount = totalIndexed,
                        scannedDirs = scannedDirs,
                        message = "已扫描 $scannedDirs 个目录 · 收录 $totalIndexed 首"
                    )
                }

                val finalCount = db.indexedMediaDao().getCountForServer(server.id)
                _indexStatus.value = LibraryIndexStatus(
                    isIndexing = false,
                    indexedCount = finalCount,
                    scannedDirs = scannedDirs,
                    lastIndexedAt = System.currentTimeMillis(),
                    message = "已收录 $finalCount 首曲目"
                )
                KtvDiagnosticsLog.info(DiagCategory.NETWORK, "本地曲库索引完成: ${server.name} 共收录 $finalCount 首 (扫描 $scannedDirs 目录)")
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val currentCount = runCatching { db.indexedMediaDao().getCountForServer(server.id) }.getOrDefault(0)
                _indexStatus.value = LibraryIndexStatus(
                    isIndexing = false,
                    indexedCount = currentCount,
                    message = "索引中断 (${err.message ?: "网络异常"})"
                )
            }
        }
    }

    private fun RemoteMediaItem.toIndexedEntity(): IndexedMediaEntity {
        val searchText = "$title $artist $name $parentPath".lowercase()
        return IndexedMediaEntity(
            serverId = serverId,
            remotePath = remotePath,
            name = name,
            parentPath = parentPath,
            sizeBytes = sizeBytes,
            title = title,
            artist = artist,
            searchText = searchText,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun IndexedMediaEntity.toRemoteMediaItem(): RemoteMediaItem {
        return RemoteMediaItem(
            serverId = serverId,
            remotePath = remotePath,
            name = name,
            isDirectory = false,
            sizeBytes = sizeBytes,
            title = title,
            artist = artist,
            parentPath = parentPath,
            isVideo = true,
            isSubtitle = false
        )
    }

    // --- OpenList / WebDAV Seamless Search & Browse ---

    suspend fun getIndexedPreviewSongs(limit: Int = 120): List<RemoteMediaItem> {
        val server = getActiveServer() ?: return emptyList()
        return db.indexedMediaDao().getRecentByServer(server.id, limit).map { it.toRemoteMediaItem() }
    }

    suspend fun searchLocalIndexOnly(keyword: String, limit: Int = 150): List<RemoteMediaItem> {
        val server = getActiveServer() ?: return emptyList()
        val q = keyword.trim().lowercase()
        val rows = if (q.isEmpty()) {
            db.indexedMediaDao().getRecentByServer(server.id, limit)
        } else {
            db.indexedMediaDao().searchByServer(server.id, q, limit)
        }
        return rows.map { it.toRemoteMediaItem() }
    }

    suspend fun browseDirectory(path: String): Result<List<RemoteMediaItem>> = runCatching {
        val server = getActiveServer() ?: error("尚未配置 OpenList / WebDAV 服务器")
        val items = openListClient.listDirectory(server, path)
        // Opportunistically cache discovered videos into local index
        val videos = items.filter { !it.isDirectory && it.isVideo }.map { it.toIndexedEntity() }
        if (videos.isNotEmpty()) {
            db.indexedMediaDao().upsertAll(videos)
            val count = db.indexedMediaDao().getCountForServer(server.id)
            if (!_indexStatus.value.isIndexing) {
                _indexStatus.value = _indexStatus.value.copy(indexedCount = count)
            }
        }
        items
    }

    suspend fun searchRemoteSongs(keyword: String, videosOnly: Boolean = true): Result<List<RemoteMediaItem>> = runCatching {
        val server = getActiveServer() ?: error("尚未配置 OpenList / WebDAV 服务器")
        val q = keyword.trim()
        val localHits = if (q.isEmpty()) {
            db.indexedMediaDao().getRecentByServer(server.id, 150).map { it.toRemoteMediaItem() }
        } else {
            db.indexedMediaDao().searchByServer(server.id, q.lowercase(), 150).map { it.toRemoteMediaItem() }
        }

        // For pure WebDAV with an existing local index, return instant local index hits without slow remote crawl
        val mode = runCatching { ProtocolMode.valueOf(server.protocolMode) }.getOrDefault(ProtocolMode.OPENLIST_AUTO)
        if (mode == ProtocolMode.WEBDAV_ONLY && localHits.isNotEmpty()) {
            return@runCatching localHits
        }

        val remoteHits = runCatching {
            openListClient.searchMedia(server, q, server.rootFolder, videosOnly)
        }.getOrElse { err ->
            if (localHits.isNotEmpty()) return@runCatching localHits
            throw err
        }

        // Persist newly discovered remote videos into local index for future instant search
        val newEntities = remoteHits.filter { !it.isDirectory && it.isVideo }.map { it.toIndexedEntity() }
        if (newEntities.isNotEmpty()) {
            db.indexedMediaDao().upsertAll(newEntities)
            if (!_indexStatus.value.isIndexing) {
                val count = db.indexedMediaDao().getCountForServer(server.id)
                _indexStatus.value = _indexStatus.value.copy(indexedCount = count)
            }
        }

        // Merge & deduplicate by remotePath, prioritizing exact matches
        val merged = LinkedHashMap<String, RemoteMediaItem>()
        localHits.forEach { merged[it.remotePath] = it }
        remoteHits.forEach { merged.putIfAbsent(it.remotePath, it) }
        merged.values.toList()
    }

    // --- Enqueue with Fair Round-Robin ("一人一首") & Full Local Cache Download ---

    suspend fun enqueueRemoteSong(
        item: RemoteMediaItem,
        orderedBy: String,
        pinToTop: Boolean = false
    ): QueueItemEntity = queueMutex.withLock {
        val singer = orderedBy.trim().take(24).ifEmpty { settingsStore.getCurrentSettings().defaultUsername }
        val existingSong = db.cachedSongDao().getByRemote(item.serverId, item.remotePath)
        val cachedSongId = if (existingSong != null) {
            val fileOk = !existingSong.localVideoPath.isNullOrBlank() && File(existingSong.localVideoPath).exists()
            if (!fileOk && existingSong.downloadStatus != DownloadStatus.DOWNLOADING.name) {
                db.cachedSongDao().updateDownloadProgress(
                    id = existingSong.id,
                    status = DownloadStatus.QUEUED.name,
                    progress = 0,
                    downloadedBytes = 0L,
                    speed = 0L,
                    error = null
                )
            }
            existingSong.id
        } else {
            db.cachedSongDao().insert(
                CachedSongEntity(
                    serverId = item.serverId,
                    remotePath = item.remotePath,
                    fileName = item.name,
                    title = item.title,
                    artist = item.artist,
                    sizeBytes = item.sizeBytes,
                    downloadStatus = DownloadStatus.QUEUED.name
                )
            )
        }

        val queueId = db.queueDao().insert(
            QueueItemEntity(
                cachedSongId = cachedSongId,
                serverId = item.serverId,
                remotePath = item.remotePath,
                title = item.title,
                artist = item.artist,
                orderedBy = singer,
                roundIndex = if (pinToTop) 0 else 999,
                isPinned = pinToTop,
                status = QueueItemStatus.WAITING.name
            )
        )

        recomputeQueueRoundsLocked()
        recordOrderStat(singer, item.title, item.artist, item.remotePath, item.serverId)
        kickDownloadScheduler()
        db.queueDao().getById(queueId)!!
    }

    suspend fun enqueueCachedSong(
        song: CachedSongEntity,
        orderedBy: String,
        pinToTop: Boolean = false
    ): QueueItemEntity = queueMutex.withLock {
        val singer = orderedBy.trim().take(24).ifEmpty { settingsStore.getCurrentSettings().defaultUsername }
        val fileOk = !song.localVideoPath.isNullOrBlank() && File(song.localVideoPath).exists()
        if (!fileOk) {
            db.cachedSongDao().updateDownloadProgress(
                id = song.id,
                status = DownloadStatus.QUEUED.name,
                progress = 0,
                downloadedBytes = 0L,
                speed = 0L,
                error = null
            )
        }
        val queueId = db.queueDao().insert(
            QueueItemEntity(
                cachedSongId = song.id,
                serverId = song.serverId,
                remotePath = song.remotePath,
                title = song.title,
                artist = song.artist,
                orderedBy = singer,
                roundIndex = if (pinToTop) 0 else 999,
                isPinned = pinToTop,
                status = QueueItemStatus.WAITING.name
            )
        )
        recomputeQueueRoundsLocked()
        recordOrderStat(singer, song.title, song.artist, song.remotePath, song.serverId)
        kickDownloadScheduler()
        db.queueDao().getById(queueId)!!
    }

    suspend fun pinQueueItem(queueItemId: Long) = queueMutex.withLock {
        db.queueDao().pinItem(queueItemId)
        recomputeQueueRoundsLocked()
        kickDownloadScheduler()
    }

    suspend fun removeQueueItem(queueItemId: Long) = queueMutex.withLock {
        db.queueDao().deleteById(queueItemId)
        recomputeQueueRoundsLocked()
    }

    suspend fun clearQueue() = queueMutex.withLock {
        db.queueDao().clearActiveQueue()
    }

    suspend fun markQueueItemPlaying(queueItemId: Long) = queueMutex.withLock {
        val active = db.queueDao().getActiveQueue()
        active.forEach { item ->
            if (item.id == queueItemId && item.status != QueueItemStatus.PLAYING.name) {
                db.queueDao().updateStatus(item.id, QueueItemStatus.PLAYING.name)
                db.cachedSongDao().updateLastPlayed(item.cachedSongId)
            } else if (item.id != queueItemId && item.status == QueueItemStatus.PLAYING.name) {
                db.queueDao().updateStatus(item.id, QueueItemStatus.COMPLETED.name)
            }
        }
        recomputeQueueRoundsLocked()
    }

    suspend fun finishCurrentAndAdvance(): QueueItemEntity? = queueMutex.withLock {
        val active = db.queueDao().getActiveQueue()
        val current = active.firstOrNull { it.status == QueueItemStatus.PLAYING.name } ?: active.firstOrNull()
        if (current != null) {
            db.queueDao().updateStatus(current.id, QueueItemStatus.COMPLETED.name)
        }
        recomputeQueueRoundsLocked()
        val next = db.queueDao().getActiveQueue().firstOrNull()
        kickDownloadScheduler()
        next
    }

    suspend fun toggleFairRoundRobin(enabled: Boolean) = queueMutex.withLock {
        settingsStore.setFairRoundRobin(enabled)
        recomputeQueueRoundsLocked()
        kickDownloadScheduler()
    }

    /**
     * Deterministic Fair Round-Robin ("一人一首") Scheduler:
     * When enabled: for all WAITING non-pinned items ordered by createdAt,
     * assigns roundIndex = 1 for each user's 1st pending song, 2 for their 2nd, etc.
     * Result: A1 -> B1 -> C1 -> A2 -> B2 -> A3.
     * When disabled (FIFO): all non-pinned items get roundIndex = 1 so ORDER BY createdAt ASC applies.
     */
    private suspend fun recomputeQueueRoundsLocked() {
        val fairEnabled = settingsStore.getCurrentSettings().fairRoundRobinEnabled
        val waiting = db.queueDao().getWaitingByCreatedAt()
        if (waiting.isEmpty()) return

        val perUserCount = mutableMapOf<String, Int>()
        val updated = waiting.map { item ->
            if (item.isPinned) {
                item.copy(roundIndex = 0)
            } else if (fairEnabled) {
                val userKey = item.orderedBy.trim().lowercase().ifEmpty { "房主" }
                val nextRound = (perUserCount[userKey] ?: 0) + 1
                perUserCount[userKey] = nextRound
                item.copy(roundIndex = nextRound)
            } else {
                item.copy(roundIndex = 1)
            }
        }
        db.queueDao().updateAll(updated)
    }

    // --- Singer Statistics & Personal Repertoire -> OpenList Quick-Match Order ---

    private suspend fun recordOrderStat(
        username: String,
        title: String,
        artist: String,
        remotePath: String?,
        serverId: Long?
    ) {
        val normalized = MediaFileParser.normalizeSongKey(title, artist)
        val existing = db.singerStatsDao().getByUserAndKey(username, normalized)
        val now = System.currentTimeMillis()
        if (existing != null) {
            db.singerStatsDao().update(
                existing.copy(
                    singCount = existing.singCount + 1,
                    lastSungAt = now,
                    lastRemotePath = remotePath ?: existing.lastRemotePath,
                    lastServerId = serverId ?: existing.lastServerId
                )
            )
        } else {
            db.singerStatsDao().insert(
                SingerSongStatEntity(
                    username = username,
                    normalizedKey = normalized,
                    title = title,
                    artist = artist,
                    lastRemotePath = remotePath,
                    lastServerId = serverId,
                    singCount = 1,
                    lastSungAt = now
                )
            )
        }
    }

    suspend fun addPersonalPlaylistItem(username: String, title: String, artist: String = "", note: String = "") {
        val cleanUser = username.trim().take(24).ifEmpty { settingsStore.getCurrentSettings().defaultUsername }
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        db.personalPlaylistDao().insert(
            PersonalPlaylistItemEntity(
                username = cleanUser,
                title = cleanTitle,
                artist = artist.trim(),
                note = note.trim()
            )
        )
    }

    suspend fun importPersonalPlaylistBulk(username: String, multilineText: String): Int {
        val cleanUser = username.trim().take(24).ifEmpty { settingsStore.getCurrentSettings().defaultUsername }
        var count = 0
        multilineText.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty()) {
                val (parsedTitle, parsedArtist) = MediaFileParser.parseTitleAndArtist(trimmed)
                val artist = if (parsedArtist == "未知歌手") "" else parsedArtist
                db.personalPlaylistDao().insert(
                    PersonalPlaylistItemEntity(
                        username = cleanUser,
                        title = parsedTitle,
                        artist = artist
                    )
                )
                count++
            }
        }
        return count
    }

    suspend fun deletePersonalPlaylistItem(id: Long) {
        db.personalPlaylistDao().deleteById(id)
    }

    suspend fun deleteSingerStat(id: Long) {
        db.singerStatsDao().deleteById(id)
    }

    /**
     * Quick-order a song from a user's frequent-sing list or custom repertoire:
     * 1. Check local completed cache first (instant play!)
     * 2. Otherwise search active OpenList / WebDAV for best MV match, enqueue & download locally!
     */
    suspend fun quickOrderByNameFromOpenList(
        title: String,
        artist: String,
        orderedBy: String,
        pinToTop: Boolean = false
    ): Result<QueueItemEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTitle = title.trim()
            val cleanArtist = artist.trim().takeIf { it != "未知歌手" }.orEmpty()

            // Step 1: check local cache first
            val localMatches = db.cachedSongDao().searchLocal(cleanTitle)
            val bestLocal = localMatches.firstOrNull { song ->
                val fileExists = !song.localVideoPath.isNullOrBlank() && File(song.localVideoPath).exists()
                fileExists && (cleanArtist.isEmpty() || song.artist.contains(cleanArtist, ignoreCase = true))
            }
            if (bestLocal != null) {
                return@runCatching enqueueCachedSong(bestLocal, orderedBy, pinToTop)
            }

            // Step 2: search OpenList / WebDAV online
            val server = getActiveServer() ?: error("尚未配置 OpenList / WebDAV 服务器")
            val query = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
            var candidates = openListClient.searchMedia(server, query, server.rootFolder, videosOnly = true)
            if (candidates.isEmpty() && cleanArtist.isNotEmpty()) {
                candidates = openListClient.searchMedia(server, cleanTitle, server.rootFolder, videosOnly = true)
            }
            if (candidates.isEmpty()) {
                error("在 OpenList 曲库中未找到《$cleanTitle》的 MV 视频")
            }

            val bestRemote = candidates.maxBy { item -> scoreRemoteMatch(item, cleanTitle, cleanArtist) }
            enqueueRemoteSong(bestRemote, orderedBy, pinToTop)
        }
    }

    private fun scoreRemoteMatch(item: RemoteMediaItem, title: String, artist: String): Int {
        var score = 0
        val hay = "${item.title} ${item.artist} ${item.name}".lowercase()
        if (item.title.equals(title, ignoreCase = true)) score += 60
        else if (hay.contains(title.lowercase())) score += 35
        if (artist.isNotBlank() && hay.contains(artist.lowercase())) score += 30
        val ext = item.name.substringAfterLast('.', "").lowercase()
        when (ext) {
            "mp4" -> score += 15
            "mkv" -> score += 12
            "mov", "webm" -> score += 8
        }
        if (hay.contains("ktv") || hay.contains("mv")) score += 10
        return score
    }

    // --- Queue-Driven Complete Local Cache Download Engine ---

    fun kickDownloadScheduler() {
        repoScope.launch {
            if (downloadJob?.isActive == true) return@launch
            downloadJob = repoScope.launch {
                runDownloadLoop()
            }
        }
    }

    private suspend fun runDownloadLoop() {
        while (true) {
            val nextSong = pickNextSongToDownload() ?: break
            downloadSongCompletely(nextSong)
        }
        _activeDownloadSongId.value = null
    }

    private suspend fun pickNextSongToDownload(): CachedSongEntity? {
        // Priority 1: Active queue in exact fair-ordered sequence (front of queue downloads FIRST!)
        val activeQueue = db.queueDao().getActiveQueue()
        for (q in activeQueue) {
            val song = db.cachedSongDao().getById(q.cachedSongId) ?: continue
            val localOk = song.downloadStatus == DownloadStatus.COMPLETED.name &&
                !song.localVideoPath.isNullOrBlank() && File(song.localVideoPath).exists()
            if (!localOk && song.downloadStatus != DownloadStatus.FAILED.name) {
                return song
            }
        }
        // Priority 2: Any manually queued song not in active queue
        val allCached = db.cachedSongDao().searchLocal("")
        return allCached.firstOrNull {
            it.downloadStatus == DownloadStatus.QUEUED.name || it.downloadStatus == DownloadStatus.DOWNLOADING.name
        }
    }

    suspend fun retryDownload(cachedSongId: Long) {
        db.cachedSongDao().updateDownloadProgress(
            id = cachedSongId,
            status = DownloadStatus.QUEUED.name,
            progress = 0,
            downloadedBytes = 0L,
            speed = 0L,
            error = null
        )
        kickDownloadScheduler()
    }

    private suspend fun downloadSongCompletely(song: CachedSongEntity) = downloadMutex.withLock {
        val server = db.mediaServerDao().getById(song.serverId) ?: db.mediaServerDao().getActiveServer()
        if (server == null) {
            db.cachedSongDao().updateDownloadProgress(
                id = song.id,
                status = DownloadStatus.FAILED.name,
                progress = 0,
                downloadedBytes = 0L,
                speed = 0L,
                error = "未找到对应的 OpenList/WebDAV 服务器配置"
            )
            return@withLock
        }

        _activeDownloadSongId.value = song.id
        db.cachedSongDao().updateDownloadProgress(
            id = song.id,
            status = DownloadStatus.DOWNLOADING.name,
            progress = 1,
            downloadedBytes = 0L,
            speed = 0L,
            error = null
        )

        val ext = song.fileName.substringAfterLast('.', "mp4").lowercase().replace(Regex("[^a-z0-9]"), "").ifEmpty { "mp4" }
        val safeHash = sha256Short("${song.serverId}:${song.remotePath}")
        val targetFile = File(videoCacheDir, "mv_${safeHash}.$ext")

        try {
            val downloaded = openListClient.downloadFile(
                server = server,
                remotePath = song.remotePath,
                targetFile = targetFile,
                allowedRootDir = cacheRootDir
            ) { percent, downloadedBytes, _, speed ->
                db.cachedSongDao().updateDownloadProgress(
                    id = song.id,
                    status = DownloadStatus.DOWNLOADING.name,
                    progress = percent,
                    downloadedBytes = downloadedBytes,
                    speed = speed,
                    error = null
                )
            }
            db.cachedSongDao().markDownloadCompleted(
                id = song.id,
                videoPath = downloaded.absolutePath,
                sizeBytes = downloaded.length()
            )
            // Automatically try matching and caching a same-directory subtitle on OpenList/WebDAV
            if (song.localSubtitlePath.isNullOrBlank()) {
                autoMatchAndCacheSubtitle(song.id, server, song.remotePath)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            db.cachedSongDao().updateDownloadProgress(
                id = song.id,
                status = DownloadStatus.FAILED.name,
                progress = 0,
                downloadedBytes = 0L,
                speed = 0L,
                error = e.message ?: "下载出错"
            )
        } finally {
            _activeDownloadSongId.value = null
        }
    }

    private suspend fun autoMatchAndCacheSubtitle(
        cachedSongId: Long,
        server: MediaServerEntity,
        videoRemotePath: String
    ) {
        val candidates = runCatching {
            subtitleSearchService.findSameDirectorySubtitles(server, videoRemotePath)
        }.getOrDefault(emptyList())
        val best = candidates.firstOrNull() ?: return
        runCatching { mountSubtitleCandidate(cachedSongId, best) }
    }

    // --- Subtitle Search & Local Cache Mounting ---

    suspend fun searchSubtitlesForSong(
        song: CachedSongEntity,
        customQuery: String
    ): List<SubtitleCandidate> = withContext(Dispatchers.IO) {
        val results = mutableListOf<SubtitleCandidate>()
        val server = db.mediaServerDao().getById(song.serverId) ?: getActiveServer()

        if (server != null) {
            val sameDir = subtitleSearchService.findSameDirectorySubtitles(server, song.remotePath)
            results.addAll(sameDir)
            val searchKeyword = customQuery.ifBlank { song.title }
            val openListSubs = subtitleSearchService.searchOpenListSubtitles(server, searchKeyword)
                .filter { cand -> results.none { it.remotePath == cand.remotePath } }
            results.addAll(openListSubs)
        }

        val onlineQuery = customQuery.ifBlank {
            listOf(song.title, song.artist.takeIf { it != "未知歌手" }.orEmpty())
                .filter { it.isNotBlank() }
                .joinToString(" ")
        }
        results.addAll(subtitleSearchService.searchLrcLibOnline(onlineQuery))
        results
    }

    suspend fun mountSubtitleCandidate(
        cachedSongId: Long,
        candidate: SubtitleCandidate
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val text = when {
                !candidate.rawContent.isNullOrBlank() -> candidate.rawContent
                !candidate.remotePath.isNullOrBlank() -> {
                    val server = candidate.serverId?.let { db.mediaServerDao().getById(it) }
                        ?: getActiveServer()
                        ?: error("未找到 OpenList 服务器")
                    openListClient.downloadSubtitleText(server, candidate.remotePath)
                }
                else -> error("字幕内容为空")
            }

            val safeExt = candidate.format.lowercase().replace(Regex("[^a-z0-9]"), "").ifEmpty { "lrc" }
            val file = File(subtitleCacheDir, "sub_${cachedSongId}_${System.currentTimeMillis()}.$safeExt")
            val canonicalRoot = cacheRootDir.canonicalFile
            require(file.canonicalFile.path.startsWith(canonicalRoot.path + File.separator)) {
                "字幕路径非法"
            }
            file.writeText(text, Charsets.UTF_8)

            db.cachedSongDao().updateSubtitle(
                id = cachedSongId,
                subPath = file.absolutePath,
                format = safeExt,
                source = "${candidate.sourceType.label} · ${candidate.title}"
            )
            file
        }
    }

    suspend fun updateSubtitleOffset(cachedSongId: Long, offsetMs: Long) {
        db.cachedSongDao().updateSubtitleOffset(cachedSongId, offsetMs)
    }

    suspend fun removeSubtitle(cachedSongId: Long) {
        val song = db.cachedSongDao().getById(cachedSongId)
        song?.localSubtitlePath?.let { runCatching { File(it).delete() } }
        db.cachedSongDao().updateSubtitle(cachedSongId, null, null, null)
    }

    // --- Cache Management ---

    suspend fun deleteCachedSongFiles(cachedSongId: Long) = withContext(Dispatchers.IO) {
        val song = db.cachedSongDao().getById(cachedSongId) ?: return@withContext
        song.localVideoPath?.let { runCatching { File(it).delete() } }
        song.localSubtitlePath?.let { runCatching { File(it).delete() } }
        db.cachedSongDao().deleteById(cachedSongId)
    }

    suspend fun clearAllCache(): Int = withContext(Dispatchers.IO) {
        val all = db.cachedSongDao().searchLocal("")
        var count = 0
        all.forEach { song ->
            song.localVideoPath?.let { runCatching { File(it).delete() } }
            song.localSubtitlePath?.let { runCatching { File(it).delete() } }
            db.cachedSongDao().deleteById(song.id)
            count++
        }
        count
    }

    suspend fun getCachedSongById(id: Long): CachedSongEntity? = db.cachedSongDao().getById(id)

    suspend fun getActiveQueueSnapshot(): List<QueueItemEntity> = db.queueDao().getActiveQueue()

    suspend fun getAllSingerStatsSnapshot(): List<SingerSongStatEntity> = db.singerStatsDao().getAll()

    suspend fun getAllPersonalPlaylistsSnapshot(): List<PersonalPlaylistItemEntity> = db.personalPlaylistDao().getAll()

    suspend fun getCompletedCachedSongsSnapshot(): List<CachedSongEntity> = db.cachedSongDao().getCompleted()

    // --- OpenList Direct Stream & Standalone Offline Cache ---

    suspend fun resolveOpenListStreamEndpoint(serverId: Long, remotePath: String): Result<Pair<String, String?>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val server = db.mediaServerDao().getById(serverId)
                    ?: getActiveServer()
                    ?: error("未找到可用的 OpenList / WebDAV 服务器")
                openListClient.resolveStreamEndpoint(server, remotePath)
            }
        }

    suspend fun getCachedSongByRemote(serverId: Long, remotePath: String): CachedSongEntity? =
        db.cachedSongDao().getByRemote(serverId, remotePath)

    /**
     * Enqueues an OpenList/WebDAV video for background offline caching WITHOUT inserting into the KTV queue.
     */
    suspend fun cacheRemoteVideoWithoutQueue(item: RemoteMediaItem): CachedSongEntity {
        val existing = db.cachedSongDao().getByRemote(item.serverId, item.remotePath)
        val song = if (existing != null) {
            if (existing.downloadStatus == DownloadStatus.COMPLETED.name &&
                !existing.localVideoPath.isNullOrBlank() &&
                File(existing.localVideoPath).exists()
            ) {
                return existing
            }
            val reset = existing.copy(
                downloadStatus = DownloadStatus.QUEUED.name,
                downloadProgress = 0,
                errorMessage = null,
                updatedAt = System.currentTimeMillis()
            )
            db.cachedSongDao().update(reset)
            reset
        } else {
            val fresh = CachedSongEntity(
                serverId = item.serverId,
                remotePath = item.remotePath,
                fileName = item.name,
                title = item.title,
                artist = item.artist,
                sizeBytes = item.sizeBytes,
                downloadStatus = DownloadStatus.QUEUED.name
            )
            val newId = db.cachedSongDao().insert(fresh)
            fresh.copy(id = newId)
        }
        kickDownloadScheduler()
        return song
    }

    // --- Zero-Permission Local Videos (SAF) ---

    suspend fun importLocalVideoUris(uris: List<Uri>): Int {
        val imported = LocalVideoImporter.importDocumentUris(appContext, uris)
        if (imported.isNotEmpty()) {
            db.localVideoDao().upsertAll(imported)
        }
        return imported.size
    }

    suspend fun importLocalVideoFolder(treeUri: Uri): Int {
        val imported = LocalVideoImporter.importFolderTree(appContext, treeUri)
        if (imported.isNotEmpty()) {
            db.localVideoDao().upsertAll(imported)
        }
        return imported.size
    }

    suspend fun attachLocalSubtitle(localVideoId: Long, subtitleUri: String?) {
        db.localVideoDao().updateSubtitleUri(localVideoId, subtitleUri)
    }

    suspend fun deleteLocalVideo(id: Long) {
        db.localVideoDao().deleteById(id)
    }

    suspend fun clearLocalVideos() {
        db.localVideoDao().deleteAll()
    }

    suspend fun getLocalVideoByUri(uri: String): LocalVideoEntity? = db.localVideoDao().getByUri(uri)

    // --- Unified Video Watch History & Resume Memory ---

    suspend fun saveVideoWatchProgress(entry: VideoWatchHistoryEntity) {
        db.videoWatchHistoryDao().upsert(entry)
    }

    suspend fun getVideoWatchHistory(mediaKey: String): VideoWatchHistoryEntity? =
        db.videoWatchHistoryDao().getByKey(mediaKey)

    suspend fun deleteVideoWatchHistory(mediaKey: String) {
        db.videoWatchHistoryDao().deleteByKey(mediaKey)
    }

    suspend fun clearVideoWatchHistory() {
        db.videoWatchHistoryDao().deleteAll()
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
