package com.example.viewmodel

import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinArtist
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.MusicChartDetail

/**
 * Isolated per-library catalog snapshot cached in memory for zero-flicker multi-library switching
 * (e.g., Music <-> Audiobook <-> Podcasts) with stale-while-revalidate refresh semantics.
 */
internal data class LibraryCatalogSnapshot(
    val libraryId: String?,
    val playlists: List<JellyfinPlaylist> = emptyList(),
    val dailyPicks: List<JellyfinTrack> = emptyList(),
    val recentTracks: List<JellyfinTrack> = emptyList(),
    val latestAlbums: List<JellyfinAlbum> = emptyList(),
    val artists: List<JellyfinArtist> = emptyList(),
    val artistsTotalCount: Int = 0,
    val albums: List<JellyfinAlbum> = emptyList(),
    val albumsTotalCount: Int = 0,
    val tracks: List<JellyfinTrack> = emptyList(),
    val tracksTotalCount: Int = 0,
    val cachedAtMs: Long = System.currentTimeMillis()
) {
    val hasContent: Boolean
        get() = albums.isNotEmpty() || artists.isNotEmpty() || tracks.isNotEmpty() || dailyPicks.isNotEmpty()
}

/**
 * Isolated drill-down detail snapshot (Artist / Album / Playlist) cached in memory so
 * navigating between Artist -> Album -> Back never flashes the previous screen's tracks.
 */
internal data class CollectionDetailSnapshot(
    val key: String,
    val tracks: List<JellyfinTrack>,
    val totalCount: Int,
    val artistAlbums: List<JellyfinAlbum> = emptyList(),
    val cachedAtMs: Long = System.currentTimeMillis()
)

/**
 * Bounded LRU in-memory cache with access-order eviction and TTL staleness check.
 * Thread-safe via synchronization so background IO & Main coroutines never race.
 */
internal class BoundedLruTtlCache<V>(
    private val maxEntries: Int,
    private val staleAfterMs: Long,
    private val timestampExtractor: (V) -> Long,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val lock = Any()
    private val map = object : LinkedHashMap<String, V>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>?): Boolean {
            return size > maxEntries
        }
    }

    fun get(key: String): V? = synchronized(lock) { map[key] }

    fun isStale(value: V): Boolean = (nowProvider() - timestampExtractor(value)) >= staleAfterMs

    fun put(key: String, value: V) = synchronized(lock) {
        map[key] = value
    }

    fun remove(key: String) = synchronized(lock) {
        map.remove(key)
    }

    fun removeByPrefix(prefix: String) = synchronized(lock) {
        val iter = map.keys.iterator()
        while (iter.hasNext()) {
            if (iter.next().startsWith(prefix)) iter.remove()
        }
    }

    fun clear() = synchronized(lock) {
        map.clear()
    }

    fun size(): Int = synchronized(lock) { map.size }
}

internal data class CachedChartDetailEntry(
    val detail: MusicChartDetail,
    val cachedAtMs: Long = System.currentTimeMillis()
)

internal object MediaCacheKeys {
    fun accountScope(serverUrl: String, userId: String): String =
        "${serverUrl.trim().trimEnd('/').lowercase()}|${userId.trim()}"

    fun libraryKey(accountScope: String, libraryId: String?): String =
        "$accountScope|lib:${libraryId.orEmpty().ifBlank { "__default__" }}"

    fun artistKey(accountScope: String, artistId: String, sortKey: String = "RATING"): String =
        "$accountScope|artist:$artistId|sort:$sortKey"

    fun albumKey(accountScope: String, albumId: String, sortKey: String = "RATING"): String =
        "$accountScope|album:$albumId|sort:$sortKey"

    fun playlistKey(accountScope: String, playlistId: String): String =
        "$accountScope|playlist:$playlistId"

    fun chartKey(bridgeBaseUrl: String, chartId: String): String =
        "${bridgeBaseUrl.trim().trimEnd('/').lowercase()}|chart:$chartId"
}
