package com.example.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.KtvDiagnosticsLog
import java.io.File

data class AudioStreamCacheSnapshot(
    val usedBytes: Long = 0L,
    val maxBytes: Long = AudioStreamCacheManager.DEFAULT_MAX_BYTES,
    val fullyCachedTrackIds: Set<String> = emptySet(),
    val partialCachedCount: Int = 0,
    val perTrackBytes: Map<String, Long> = emptyMap()
)

/**
 * Process-wide Media3 [SimpleCache] manager enabling seamless "stream-and-cache"
 * audio playback for Jellyfin music and audiobooks.
 *
 * Uses stable `jf_audio_<itemId>` cache keys (decoupled from volatile `api_key` query
 * parameters) so cached tracks survive re-login / token rotation and play 100% locally
 * when Jellyfin is unreachable.
 */
@OptIn(UnstableApi::class)
class AudioStreamCacheManager private constructor(
    appContext: Context,
    initialMaxBytes: Long
) {
    private val cacheDir = File(appContext.cacheDir, CACHE_DIR_NAME)
    @Volatile
    private var maxBytesLimit: Long = initialMaxBytes.coerceAtLeast(MIN_MAX_BYTES)

    private val databaseProvider = StandaloneDatabaseProvider(appContext)
    private val simpleCache: SimpleCache? = runCatching {
        if (!cacheDir.exists()) cacheDir.mkdirs()
        SimpleCache(
            cacheDir,
            LeastRecentlyUsedCacheEvictor(maxBytesLimit),
            databaseProvider
        )
    }.onFailure { err ->
        KtvDiagnosticsLog.warn(DiagCategory.PLAYER, "初始化音频边听边存缓存失败: ${err.message}")
    }.getOrNull()

    fun createCacheDataSourceFactory(upstreamFactory: DataSource.Factory): DataSource.Factory {
        val cache = simpleCache ?: return upstreamFactory
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setCacheWriteDataSinkFactory(
                CacheDataSink.Factory()
                    .setCache(cache)
                    .setFragmentSize(CACHE_FRAGMENT_BYTES)
            )
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun isTrackFullyCached(trackId: String): Boolean {
        val cache = simpleCache ?: return false
        val key = cacheKeyForTrack(trackId)
        return isKeyFullyCached(cache, key)
    }

    fun inspectStats(maxBytesOverride: Long? = null): AudioStreamCacheSnapshot {
        if (maxBytesOverride != null && maxBytesOverride >= MIN_MAX_BYTES) {
            maxBytesLimit = maxBytesOverride
        }
        val cache = simpleCache ?: return AudioStreamCacheSnapshot(maxBytes = maxBytesLimit)
        return runCatching {
            val keys = cache.keys.toList()
            val fullIds = LinkedHashSet<String>()
            val perTrack = LinkedHashMap<String, Long>()
            var partialCount = 0
            for (key in keys) {
                val trackId = trackIdFromCacheKey(key) ?: continue
                val spans = runCatching { cache.getCachedSpans(key) }.getOrDefault(emptySet())
                val cachedSize = spans.sumOf { it.length.coerceAtLeast(0L) }
                if (cachedSize > 0L) {
                    perTrack[trackId] = cachedSize
                }
                if (isKeyFullyCached(cache, key)) {
                    fullIds.add(trackId)
                } else if (cachedSize > 0L) {
                    partialCount++
                }
            }
            AudioStreamCacheSnapshot(
                usedBytes = cache.cacheSpace.coerceAtLeast(0L),
                maxBytes = maxBytesLimit,
                fullyCachedTrackIds = fullIds,
                partialCachedCount = partialCount,
                perTrackBytes = perTrack
            )
        }.getOrElse { err ->
            KtvDiagnosticsLog.warn(DiagCategory.PLAYER, "读取音频缓存统计异常: ${err.message}")
            AudioStreamCacheSnapshot(maxBytes = maxBytesLimit)
        }
    }

    fun removeTrack(trackId: String): Long {
        val cache = simpleCache ?: return 0L
        val key = cacheKeyForTrack(trackId)
        return runCatching {
            val before = cache.cacheSpace
            cache.removeResource(key)
            (before - cache.cacheSpace).coerceAtLeast(0L)
        }.getOrDefault(0L)
    }

    fun clearAll(): Long {
        val cache = simpleCache ?: return 0L
        return runCatching {
            val before = cache.cacheSpace
            val keys = cache.keys.toList()
            keys.forEach { key ->
                runCatching { cache.removeResource(key) }
            }
            (before - cache.cacheSpace).coerceAtLeast(0L).coerceAtLeast(before)
        }.getOrDefault(0L)
    }

    /**
     * Updates the effective cache cap and immediately evicts oldest cached keys if
     * current cache usage exceeds the new limit.
     */
    fun updateMaxBytes(newMaxBytes: Long): Long {
        val safeLimit = newMaxBytes.coerceAtLeast(MIN_MAX_BYTES)
        maxBytesLimit = safeLimit
        val cache = simpleCache ?: return 0L
        return runCatching {
            if (cache.cacheSpace <= safeLimit) return@runCatching 0L
            val before = cache.cacheSpace
            val keysByOldest = cache.keys
                .map { key ->
                    val lastTouch = runCatching {
                        cache.getCachedSpans(key).maxOfOrNull { it.lastTouchTimestamp } ?: 0L
                    }.getOrDefault(0L)
                    key to lastTouch
                }
                .sortedBy { it.second }
            for ((key, _) in keysByOldest) {
                if (cache.cacheSpace <= safeLimit) break
                runCatching { cache.removeResource(key) }
            }
            (before - cache.cacheSpace).coerceAtLeast(0L)
        }.getOrDefault(0L)
    }

    private fun isKeyFullyCached(cache: SimpleCache, key: String): Boolean {
        val contentLength = runCatching {
            ContentMetadata.getContentLength(cache.getContentMetadata(key))
        }.getOrDefault(C.LENGTH_UNSET.toLong())
        if (contentLength <= 0L) return false
        val cachedBytes = runCatching {
            cache.getCachedBytes(key, 0L, contentLength)
        }.getOrDefault(0L)
        return cachedBytes >= contentLength
    }

    companion object {
        private const val CACHE_DIR_NAME = "media3_audio_stream_cache"
        private const val CACHE_KEY_PREFIX = "jf_audio_"
        private const val CACHE_FRAGMENT_BYTES = 5L * 1024L * 1024L // 5 MB per cache chunk
        const val MIN_MAX_BYTES = 256L * 1024L * 1024L
        const val DEFAULT_MAX_BYTES = 2048L * 1024L * 1024L

        @Volatile
        private var instance: AudioStreamCacheManager? = null

        fun getInstance(context: Context, initialMaxMb: Int = 2048): AudioStreamCacheManager {
            return instance ?: synchronized(this) {
                instance ?: AudioStreamCacheManager(
                    appContext = context.applicationContext,
                    initialMaxBytes = initialMaxMb.coerceIn(256, 16384).toLong() * 1024L * 1024L
                ).also { instance = it }
            }
        }

        fun cacheKeyForTrack(trackId: String): String =
            "$CACHE_KEY_PREFIX${trackId.trim()}"

        fun trackIdFromCacheKey(cacheKey: String): String? =
            cacheKey.takeIf { it.startsWith(CACHE_KEY_PREFIX) }
                ?.removePrefix(CACHE_KEY_PREFIX)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
    }
}
