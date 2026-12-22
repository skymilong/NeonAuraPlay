package com.example

import com.example.data.local.OfflineMusicCatalogSnapshot
import com.example.data.local.OfflineMusicCatalogStore
import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinArtist
import com.example.data.model.JellyfinLibraryView
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.MusicCacheUiState
import com.example.data.model.SubtitleCue
import com.example.player.AudioStreamCacheManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineMusicCacheTest {

    @Test
    fun audioStreamCacheKey_roundTripsTrackIdAndIgnoresForeignKeys() {
        val key = AudioStreamCacheManager.cacheKeyForTrack("item-abc-123")
        assertEquals("jf_audio_item-abc-123", key)
        assertEquals("item-abc-123", AudioStreamCacheManager.trackIdFromCacheKey(key))
        assertNull(AudioStreamCacheManager.trackIdFromCacheKey("other_prefix_123"))
        assertNull(AudioStreamCacheManager.trackIdFromCacheKey("jf_audio_"))
    }

    @Test
    fun offlineCatalogSnapshot_encodeAndDecodeRoundTripPreservesMetadata() {
        val track = JellyfinTrack(
            id = "trk-1",
            title = "看见",
            artist = "陈鸿宇",
            album = "黑神话：悟空",
            albumId = "alb-1",
            durationMs = 245_000L,
            streamUrl = "https://jf.example/Audio/trk-1/universal?api_key=abc",
            imageUrl = "https://jf.example/Items/trk-1/Images/Primary",
            container = "flac",
            hasLyrics = true,
            itemType = "Audio",
            isFavorite = true
        )
        val snapshot = OfflineMusicCatalogSnapshot(
            serverKey = OfflineMusicCatalogStore.buildServerKey("https://jf.example/", "gudong"),
            savedAtMs = 1_760_000_000_000L,
            libraries = listOf(JellyfinLibraryView("lib-1", "音乐", "music")),
            selectedLibraryId = "lib-1",
            playlists = listOf(
                JellyfinPlaylist(
                    id = "pl-1",
                    name = "我的常听",
                    songCount = 12,
                    canDelete = true,
                    canEdit = true,
                    isPublic = false,
                    isOwnedByCurrentUser = true
                )
            ),
            dailyPicks = listOf(track),
            recentTracks = listOf(track),
            latestAlbums = listOf(JellyfinAlbum(id = "alb-1", name = "黑神话：悟空", artist = "游戏科学", year = 2024, imageUrl = null, songCount = 15)),
            albums = listOf(JellyfinAlbum(id = "alb-1", name = "黑神话：悟空", artist = "游戏科学", year = 2024, imageUrl = null, songCount = 15)),
            artists = listOf(JellyfinArtist(id = "art-1", name = "陈鸿宇", imageUrl = null, albumCount = 3, songCount = 20)),
            tracks = listOf(track),
            playedTracksMeta = listOf(track)
        )

        val encoded = OfflineMusicCatalogStore.encodeSnapshot(snapshot)
        val decoded = OfflineMusicCatalogStore.decodeSnapshot(encoded)

        assertNotNull(decoded)
        assertEquals("https://jf.example|gudong", decoded!!.serverKey)
        assertEquals("lib-1", decoded.selectedLibraryId)
        assertEquals(1, decoded.libraries.size)
        assertEquals("音乐", decoded.libraries.first().name)
        assertEquals(1, decoded.playlists.size)
        assertEquals("我的常听", decoded.playlists.first().name)
        assertEquals(1, decoded.dailyPicks.size)
        assertEquals("看见", decoded.dailyPicks.first().title)
        assertEquals("flac", decoded.dailyPicks.first().container)
        assertTrue(decoded.dailyPicks.first().hasLyrics)
        assertTrue(decoded.dailyPicks.first().isFavorite)
        assertEquals(1, decoded.playedTracksMeta.size)
    }

    @Test
    fun offlineLyrics_encodeAndDecodeRoundTripPreservesTimestampsAndText() {
        val cues = listOf(
            SubtitleCue(startMs = 0L, endMs = 4_200L, text = "第一句歌词"),
            SubtitleCue(startMs = 4_200L, endMs = 9_500L, text = "第二句歌词")
        )
        val encoded = OfflineMusicCatalogStore.encodeLyrics(cues)
        val decoded = OfflineMusicCatalogStore.decodeLyrics(encoded)

        assertEquals(2, decoded.size)
        assertEquals(0L, decoded[0].startMs)
        assertEquals(4_200L, decoded[0].endMs)
        assertEquals("第一句歌词", decoded[0].text)
        assertEquals("第二句歌词", decoded[1].text)
    }

    @Test
    fun offlineStore_diskSaveLoadAndClearAllWorksEndToEnd() {
        val store = OfflineMusicCatalogStore(RuntimeEnvironment.getApplication())
        store.clearAll()
        val serverKey = OfflineMusicCatalogStore.buildServerKey("https://jf.local:8096", "gudong")
        val track = JellyfinTrack(
            id = "disk-trk-1",
            title = "离线测试曲",
            artist = "歌手",
            album = "专辑",
            albumId = "alb-x",
            durationMs = 180_000L,
            streamUrl = "https://jf.local:8096/Audio/disk-trk-1/universal",
            imageUrl = null
        )
        store.saveSnapshot(
            OfflineMusicCatalogSnapshot(
                serverKey = serverKey,
                dailyPicks = listOf(track),
                playedTracksMeta = listOf(track)
            )
        )
        store.saveLyrics(track.id, listOf(SubtitleCue(0L, 3000L, "离线歌词")))

        assertTrue(store.computeStorageBytes() > 0L)
        assertEquals("离线测试曲", store.loadSnapshot(serverKey)?.dailyPicks?.firstOrNull()?.title)
        assertNull(store.loadSnapshot("https://other.server|user"))
        assertEquals("离线歌词", store.loadLyrics(track.id).firstOrNull()?.text)

        val cleared = store.clearAll()
        assertTrue(cleared > 0L)
        assertEquals(0L, store.computeStorageBytes())
        assertNull(store.loadSnapshot(serverKey))
        assertTrue(store.loadLyrics(track.id).isEmpty())
    }

    @Test
    fun mergePlayedTracksMeta_deduplicatesPutsIncomingFirstAndSkipsPreviews() {
        val t1 = JellyfinTrack(id = "t1", title = "旧版歌名", artist = "A", album = "", albumId = null, durationMs = 1000L, streamUrl = "u1", imageUrl = null)
        val t1Updated = t1.copy(title = "新版歌名")
        val t2 = JellyfinTrack(id = "t2", title = "第二首", artist = "B", album = "", albumId = null, durationMs = 2000L, streamUrl = "u2", imageUrl = null)
        val preview = JellyfinTrack(id = "p1", title = "试听", artist = "C", album = "", albumId = null, durationMs = 1000L, streamUrl = "u3", imageUrl = null, itemType = "ChartPreview")

        val merged = OfflineMusicCatalogStore.mergePlayedTracksMeta(
            existing = listOf(t1, t2),
            incoming = listOf(preview, t1Updated)
        )

        assertEquals(listOf("t1", "t2"), merged.map { it.id })
        assertEquals("新版歌名", merged.first().title)
    }

    @Test
    fun musicCacheUiState_computesUsageRatioAndPlayableStatusAccurately() {
        val track = JellyfinTrack(id = "cached-1", title = "已缓存", artist = "A", album = "", albumId = null, durationMs = 180_000L, streamUrl = "u", imageUrl = null)
        val state = MusicCacheUiState(
            audioUsedBytes = 512L * 1024L * 1024L,
            metadataUsedBytes = 12L * 1024L * 1024L,
            maxBytes = 1024L * 1024L * 1024L,
            fullyCachedTrackIds = setOf("cached-1"),
            partialCachedCount = 1,
            cachedTracks = listOf(track),
            perTrackBytes = mapOf("cached-1" to 25L * 1024L * 1024L)
        )

        assertEquals(524L * 1024L * 1024L, state.totalUsedBytes)
        assertEquals(0.5f, state.usageRatio, 0.001f)
        assertEquals(1, state.playableCount)
        assertTrue(state.isTrackPlayableOffline("cached-1"))
        assertFalse(state.isTrackPlayableOffline("uncached-2"))
    }

    @Test
    fun podcastClassification_recognizesPodcastGenresTagsAndExtractsSubGenres() {
        val newsPodcast = JellyfinAlbum(
            id = "pod-1",
            name = "每日新闻 · 国内早报",
            artist = "每日新闻",
            genres = listOf("新闻播客", "podcast"),
            tags = listOf("podcast")
        )
        val englishPodcast = JellyfinAlbum(
            id = "pod-2",
            name = "每日英语 · BBC 6 Minute English",
            artist = "BBC Learning English",
            genres = listOf("英语播客", "podcast"),
            tags = listOf("podcast")
        )
        val regularBook = JellyfinAlbum(
            id = "book-1",
            name = "三体有声剧",
            artist = "8082Audio",
            genres = listOf("有声书"),
            tags = emptyList()
        )
        val tagOnlyPodcast = JellyfinAlbum(
            id = "pod-3",
            name = "Tech Talk",
            artist = "Host",
            genres = listOf("Technology"),
            tags = listOf("Podcast")
        )

        assertTrue(newsPodcast.isPodcast)
        assertEquals(listOf("新闻播客"), newsPodcast.podcastSubGenres)
        assertTrue(englishPodcast.isPodcast)
        assertEquals(listOf("英语播客"), englishPodcast.podcastSubGenres)
        assertFalse(regularBook.isPodcast)
        assertTrue(tagOnlyPodcast.isPodcast)
        assertEquals(listOf("Technology"), tagOnlyPodcast.podcastSubGenres)

        val semicolonPodcast = JellyfinAlbum(
            id = "pod-4",
            name = "每日英语 · BBC Global News",
            artist = "BBC World Service",
            genres = listOf("英语播客;podcast"),
            tags = listOf("podcast")
        )
        assertTrue(semicolonPodcast.isPodcast)
        assertEquals(listOf("英语播客"), semicolonPodcast.podcastSubGenres)

        val encoded = OfflineMusicCatalogStore.encodeSnapshot(
            OfflineMusicCatalogSnapshot(
                serverKey = "https://jf.local|gudong",
                albums = listOf(newsPodcast, regularBook, semicolonPodcast)
            )
        )
        val decoded = OfflineMusicCatalogStore.decodeSnapshot(encoded)!!
        assertTrue(decoded.albums[0].isPodcast)
        assertEquals(listOf("新闻播客"), decoded.albums[0].podcastSubGenres)
        assertFalse(decoded.albums[1].isPodcast)
        assertTrue(decoded.albums[2].isPodcast)
        assertEquals(listOf("英语播客"), decoded.albums[2].podcastSubGenres)
    }

    @Test
    fun artistCandidates_extractsSingleMultiAndPreservesKnownBandNames() {
        assertEquals(
            listOf("周杰伦"),
            com.example.data.model.extractArtistCandidates("周杰伦")
        )
        assertEquals(
            listOf("周杰伦", "费玉清"),
            com.example.data.model.extractArtistCandidates("周杰伦 / 费玉清")
        )
        assertEquals(
            listOf("Jay Chou", "Lara"),
            com.example.data.model.extractArtistCandidates("Jay Chou feat. Lara")
        )
        assertEquals(
            listOf("AC/DC"),
            com.example.data.model.extractArtistCandidates("AC/DC", knownArtistNames = listOf("AC/DC", "Queen"))
        )
    }
}
