package com.example

import com.example.data.network.SharedHttpClientPool
import com.example.viewmodel.BoundedLruTtlCache
import com.example.viewmodel.CollectionDetailSnapshot
import com.example.viewmodel.MediaCacheKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSessionCachesTest {

    private data class StampEntry(val id: String, val ts: Long)

    @Test
    fun lruCache_evictsLeastRecentlyAccessedEntry() {
        var now = 1_000L
        val cache = BoundedLruTtlCache<StampEntry>(
            maxEntries = 2,
            staleAfterMs = 60_000L,
            timestampExtractor = { it.ts },
            nowProvider = { now }
        )

        cache.put("a", StampEntry("a", now))
        cache.put("b", StampEntry("b", now))
        // Touch "a" so "b" becomes least-recently-used
        assertEquals("a", cache.get("a")?.id)

        cache.put("c", StampEntry("c", now))

        assertEquals(2, cache.size())
        assertNotNull(cache.get("a"))
        assertNull(cache.get("b"))
        assertNotNull(cache.get("c"))
    }

    @Test
    fun lruCache_reportsStalenessByTtlAndSupportsPrefixRemoval() {
        var now = 10_000L
        val cache = BoundedLruTtlCache<CollectionDetailSnapshot>(
            maxEntries = 10,
            staleAfterMs = 30_000L,
            timestampExtractor = { it.cachedAtMs },
            nowProvider = { now }
        )

        val scopeA = MediaCacheKeys.accountScope("https://Media.Local/", "u1")
        val scopeB = MediaCacheKeys.accountScope("https://other.local", "u2")
        val k1 = MediaCacheKeys.artistKey(scopeA, "art1")
        val k2 = MediaCacheKeys.albumKey(scopeA, "alb1")
        val k3 = MediaCacheKeys.playlistKey(scopeB, "pl1")

        val snap1 = CollectionDetailSnapshot(key = k1, tracks = emptyList(), totalCount = 12, cachedAtMs = now)
        cache.put(k1, snap1)
        cache.put(k2, CollectionDetailSnapshot(key = k2, tracks = emptyList(), totalCount = 8, cachedAtMs = now))
        cache.put(k3, CollectionDetailSnapshot(key = k3, tracks = emptyList(), totalCount = 5, cachedAtMs = now))

        assertFalse(cache.isStale(snap1))
        now += 30_000L
        assertTrue(cache.isStale(snap1))

        cache.removeByPrefix("$scopeA|")
        assertNull(cache.get(k1))
        assertNull(cache.get(k2))
        assertNotNull(cache.get(k3))
        assertEquals(1, cache.size())
    }

    @Test
    fun mediaCacheKeys_normalizeTrailingSlashAndCase() {
        val s1 = MediaCacheKeys.accountScope("https://NAS.Example.com:8096/", "user-1")
        val s2 = MediaCacheKeys.accountScope("https://nas.example.com:8096", "user-1")
        assertEquals(s1, s2)
        assertEquals(
            MediaCacheKeys.libraryKey(s1, null),
            MediaCacheKeys.libraryKey(s2, "")
        )
        assertEquals(
            MediaCacheKeys.chartKey("https://Bridge.Local/", "hot"),
            MediaCacheKeys.chartKey("https://bridge.local", "hot")
        )
    }

    @Test
    fun stableImageCacheKey_stripsVolatileAuthTokensOnly() {
        val raw = "https://nas.local:8096/Items/123/Images/Primary?tag=abc123&api_key=SECRET_1&maxWidth=400&X-Emby-Token=XYZ"
        val rotated = "https://nas.local:8096/Items/123/Images/Primary?tag=abc123&api_key=SECRET_2&maxWidth=400&token=NEW"

        val k1 = SharedHttpClientPool.stableImageCacheKey(raw)
        val k2 = SharedHttpClientPool.stableImageCacheKey(rotated)

        assertEquals(k1, k2)
        assertEquals("https://nas.local:8096/Items/123/Images/Primary?tag=abc123&maxWidth=400", k1)
        assertEquals(
            "https://nas.local:8096/Items/123/Images/Primary",
            SharedHttpClientPool.stableImageCacheKey("https://nas.local:8096/Items/123/Images/Primary?api_key=ONLY")
        )
    }
}
