package com.example

import com.example.data.model.AppTab
import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinTrack
import com.example.data.model.MusicPlayMode
import com.example.data.model.VideoSourceTab
import com.example.data.settings.AppSessionStateStore
import com.example.data.settings.LocalFavoritesStore
import com.example.data.settings.PersistedAppSessionState
import com.example.data.settings.PersistedAudiobookWindow
import com.example.data.settings.PersistedLibrarySnapshot
import com.example.viewmodel.LibraryPlaybackSnapshot
import com.example.viewmodel.PerLibraryQueueIsolationStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppSessionStateStoreTest {

    private val accountConfig = JellyfinConfig(
        serverUrl = "https://media.example.com:8096",
        username = "hwy",
        userId = "user-99",
        apiKey = "token-abc"
    )

    private fun sampleTrack(id: String, title: String, isAudiobook: Boolean = false) = JellyfinTrack(
        id = id,
        title = title,
        artist = if (isAudiobook) "主播甲" else "那英、蔡健雅",
        album = if (isAudiobook) "凡人修仙传" else "Letting Go",
        albumId = if (isAudiobook) "book-1" else "alb-1",
        durationMs = 600_000L,
        imageUrl = "https://media.example.com:8096/Items/$id/Images/Primary",
        streamUrl = "https://media.example.com:8096/Audio/$id/stream",
        authHeader = "",
        container = "mp3",
        hasLyrics = !isAudiobook,
        itemType = if (isAudiobook) "AudioBook" else "Audio",
        isFavorite = id == "m1",
        playbackPositionMs = 45_000L
    )

    @Test
    fun fullSessionStateRoundTripsPageLibraryAndPerLibraryQueues() {
        val accountKey = LocalFavoritesStore.accountKey(accountConfig)
        val musicSnap = PersistedLibrarySnapshot(
            queue = listOf(sampleTrack("m1", "Letting Go"), sampleTrack("m2", "夜曲")),
            currentIndex = 1,
            playMode = MusicPlayMode.SHUFFLE,
            playbackSpeed = 1.0f,
            savedPositionMs = 123_456L
        )
        val bookSnap = PersistedLibrarySnapshot(
            queue = listOf(
                sampleTrack("ep-258", "第258集", isAudiobook = true),
                sampleTrack("ep-259", "第259集", isAudiobook = true)
            ),
            currentIndex = 0,
            playMode = MusicPlayMode.LOOP_ALL,
            playbackSpeed = 1.5f,
            savedPositionMs = 318_000L,
            audiobookWindow = PersistedAudiobookWindow(
                albumId = "book-1",
                albumTitle = "凡人修仙传",
                totalEpisodes = 4200,
                windowStartIndex = 257,
                windowEndIndex = 407
            )
        )

        val original = PersistedAppSessionState(
            accountKey = accountKey,
            selectedTab = AppTab.MUSIC_LIBRARY,
            musicLibrarySectionName = "PLAYLISTS",
            selectedMusicLibraryId = "lib-book",
            videoSourceTab = VideoSourceTab.OPENLIST,
            selectedVideoLibraryId = "vlib-movies",
            librarySnapshots = mapOf(
                "lib-music" to musicSnap,
                "lib-book" to bookSnap
            ),
            updatedAtMs = 1_700_000_000_000L
        )

        val encoded = AppSessionStateStore.encode(original)
        val decoded = AppSessionStateStore.decode(encoded)
        assertNotNull(decoded)
        decoded!!

        assertEquals(accountKey, decoded.accountKey)
        assertEquals(AppTab.MUSIC_LIBRARY, decoded.selectedTab)
        assertEquals("PLAYLISTS", decoded.musicLibrarySectionName)
        assertEquals("lib-book", decoded.selectedMusicLibraryId)
        assertEquals(VideoSourceTab.OPENLIST, decoded.videoSourceTab)
        assertEquals("vlib-movies", decoded.selectedVideoLibraryId)
        assertEquals(2, decoded.librarySnapshots.size)

        val restoredMusic = decoded.librarySnapshots["lib-music"]!!
        assertEquals(listOf("m1", "m2"), restoredMusic.queue.map { it.id })
        assertEquals(1, restoredMusic.currentIndex)
        assertEquals(MusicPlayMode.SHUFFLE, restoredMusic.playMode)
        assertEquals(123_456L, restoredMusic.savedPositionMs)

        val restoredBook = decoded.librarySnapshots["lib-book"]!!
        assertEquals(listOf("ep-258", "ep-259"), restoredBook.queue.map { it.id })
        assertEquals(0, restoredBook.currentIndex)
        assertEquals(1.5f, restoredBook.playbackSpeed, 0.001f)
        assertEquals(318_000L, restoredBook.savedPositionMs)
        assertEquals("book-1", restoredBook.audiobookWindow?.albumId)
        assertEquals(4200, restoredBook.audiobookWindow?.totalEpisodes)
        assertEquals(257, restoredBook.audiobookWindow?.windowStartIndex)
        assertEquals(407, restoredBook.audiobookWindow?.windowEndIndex)
    }

    @Test
    fun accountMatchingSupportsAliasesAndRejectsDifferentAccounts() {
        val beforeAuth = accountConfig.copy(userId = "")
        val legacyKey = LocalFavoritesStore.accountKey(beforeAuth)
        val canonicalKey = LocalFavoritesStore.accountKey(accountConfig)
        val otherAccount = accountConfig.copy(userId = "user-other", username = "bob")

        assertTrue(AppSessionStateStore.matchesAccount(canonicalKey, accountConfig))
        assertTrue(AppSessionStateStore.matchesAccount(legacyKey, accountConfig))
        assertFalse(AppSessionStateStore.matchesAccount(canonicalKey, otherAccount))
    }

    @Test
    fun hugeAudiobookQueueIsTrimmedAroundCurrentIndexPreservingWindowOffsets() {
        val tracks = (0 until 400).map { i ->
            sampleTrack("ep-${i + 1}", "第${i + 1}集", isAudiobook = true)
        }
        val snap = PersistedLibrarySnapshot(
            queue = tracks,
            currentIndex = 220, // ep-221
            savedPositionMs = 90_000L,
            audiobookWindow = PersistedAudiobookWindow(
                albumId = "book-1",
                albumTitle = "凡人修仙传",
                totalEpisodes = 4000,
                windowStartIndex = 100,
                windowEndIndex = 500
            )
        )

        val trimmed = AppSessionStateStore.trimQueueForStorage(snap)
        assertEquals(250, trimmed.queue.size)
        assertEquals("ep-221", trimmed.queue[trimmed.currentIndex].id)
        // Window start should shift by the number of dropped leading items (220 - 50 = 170 -> wait: 150..400 = 250 items, dropped 150)
        assertEquals(250, trimmed.audiobookWindow?.windowStartIndex)
        assertEquals(500, trimmed.audiobookWindow?.windowEndIndex)
    }

    @Test
    fun perLibraryQueueStoreExportsAndImportsIndependentLibraries() {
        val storeA = PerLibraryQueueIsolationStore()
        storeA.putSnapshot(
            "lib-music",
            LibraryPlaybackSnapshot(
                queue = listOf(sampleTrack("m1", "晴天")),
                currentIndex = 0,
                savedPositionMs = 55_000L
            )
        )
        storeA.putSnapshot(
            "lib-book",
            LibraryPlaybackSnapshot(
                queue = listOf(sampleTrack("b1", "第1集", isAudiobook = true)),
                currentIndex = 0,
                playbackSpeed = 1.25f,
                savedPositionMs = 190_000L
            )
        )

        val storeB = PerLibraryQueueIsolationStore()
        storeB.importAllSnapshots(storeA.exportAllSnapshots())
        assertEquals("m1", storeB.getSnapshot("lib-music")?.queue?.first()?.id)
        assertEquals(55_000L, storeB.getSnapshot("lib-music")?.savedPositionMs)
        assertEquals("b1", storeB.getSnapshot("lib-book")?.queue?.first()?.id)
        assertEquals(1.25f, storeB.getSnapshot("lib-book")?.playbackSpeed ?: 0f, 0.001f)
    }
}
