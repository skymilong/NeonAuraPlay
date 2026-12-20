package com.example

import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinTrack
import com.example.data.settings.LocalFavoritesStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalFavoritesStoreTest {

    private val sampleConfig = JellyfinConfig(
        serverUrl = "https://media.example.com/",
        username = "alice",
        userId = "user-42",
        apiKey = "tok-123"
    )

    private fun sampleTrack(id: String, title: String, isFav: Boolean = false) = JellyfinTrack(
        id = id,
        title = title,
        artist = "Artist $id",
        album = "Album $id",
        albumId = "alb-$id",
        durationMs = 210_000L,
        imageUrl = "https://media.example.com/Items/$id/Images/Primary?api_key=old",
        streamUrl = "https://media.example.com/Audio/$id/stream?static=true&api_key=old",
        authHeader = "",
        container = "flac",
        hasLyrics = true,
        itemType = "Audio",
        isFavorite = isFav
    )

    @Test
    fun pendingFavoriteSurvivesAppRestartAndMergesWithServer() {
        val key = LocalFavoritesStore.accountKey(sampleConfig)
        val trackA = sampleTrack("t1", "夜曲")
        val trackB = sampleTrack("t2", "七里香")

        // User favorites trackA offline / sync failed -> stored locally with pendingAdd
        val storedJson = LocalFavoritesStore.recordToggle(
            rawJson = "",
            accountKey = key,
            track = trackA,
            favorite = true,
            syncedToServer = false
        )

        // App restarts: hydrate snapshot from JSON
        val hydrated = LocalFavoritesStore.getSnapshot(storedJson, key)
        assertEquals(listOf("t1"), hydrated.savedTracks.map { it.id })
        assertEquals(setOf("t1"), hydrated.pendingAddIds)

        // Server returns trackB only (trackA hasn't synced yet): merge keeps BOTH trackA and trackB
        val (mergedJson, mergedList) = LocalFavoritesStore.mergeWithServer(
            rawJson = storedJson,
            accountKey = key,
            serverFavorites = listOf(trackB.copy(isFavorite = true)),
            serverFetchSucceeded = true
        )
        assertEquals(listOf("t1", "t2"), mergedList.map { it.id })
        assertTrue(mergedList.all { it.isFavorite })
        assertEquals(setOf("t1"), LocalFavoritesStore.getSnapshot(mergedJson, key).pendingAddIds)

        // Once server includes t1, pendingAdd clears cleanly
        val (afterSyncJson, afterSyncList) = LocalFavoritesStore.mergeWithServer(
            rawJson = mergedJson,
            accountKey = key,
            serverFavorites = listOf(trackA.copy(isFavorite = true), trackB.copy(isFavorite = true)),
            serverFetchSucceeded = true
        )
        assertEquals(listOf("t1", "t2"), afterSyncList.map { it.id })
        assertTrue(LocalFavoritesStore.getSnapshot(afterSyncJson, key).pendingAddIds.isEmpty())
    }

    @Test
    fun failedServerFetchNeverWipesLocalFavorites() {
        val key = LocalFavoritesStore.accountKey(sampleConfig)
        val trackA = sampleTrack("t1", "晴天")
        val storedJson = LocalFavoritesStore.recordToggle(
            rawJson = "",
            accountKey = key,
            track = trackA,
            favorite = true,
            syncedToServer = true
        )

        val (_, merged) = LocalFavoritesStore.mergeWithServer(
            rawJson = storedJson,
            accountKey = key,
            serverFavorites = emptyList(),
            serverFetchSucceeded = false,
            rebuildUrls = { it.copy(streamUrl = "https://media.example.com/Audio/${it.id}/stream?api_key=new") }
        )
        assertEquals(listOf("t1"), merged.map { it.id })
        assertEquals("https://media.example.com/Audio/t1/stream?api_key=new", merged.first().streamUrl)
    }

    @Test
    fun pendingRemovalSuppressesStaleServerFavoriteUntilSynced() {
        val key = LocalFavoritesStore.accountKey(sampleConfig)
        val trackA = sampleTrack("t1", "稻香", isFav = true)
        var json = LocalFavoritesStore.recordToggle("", key, trackA, favorite = true, syncedToServer = true)
        json = LocalFavoritesStore.recordToggle(json, key, trackA, favorite = false, syncedToServer = false)

        val (mergedJson, merged) = LocalFavoritesStore.mergeWithServer(
            rawJson = json,
            accountKey = key,
            serverFavorites = listOf(trackA),
            serverFetchSucceeded = true
        )
        assertTrue(merged.isEmpty())
        assertEquals(setOf("t1"), LocalFavoritesStore.getSnapshot(mergedJson, key).pendingRemoveIds)
    }

    @Test
    fun locallyLikedTrackIsNeverWipedBeforeServerConfirmsIt() {
        val key = LocalFavoritesStore.accountKey(sampleConfig)
        val trackA = sampleTrack("t1", "红豆")
        // User likes trackA and server write returned ok, but server's IsFavorite query
        // has not returned t1 yet (e.g., proxy quirk or eventual consistency)
        val storedJson = LocalFavoritesStore.recordToggle(
            rawJson = "",
            accountKey = key,
            track = trackA,
            favorite = true,
            syncedToServer = true
        )

        val (mergedJson1, merged1) = LocalFavoritesStore.mergeWithServer(
            rawJson = storedJson,
            accountKey = key,
            serverFavorites = emptyList(),
            serverFetchSucceeded = true
        )
        assertEquals(listOf("t1"), merged1.map { it.id })
        assertTrue(LocalFavoritesStore.getSnapshot(mergedJson1, key).pendingAddIds.contains("t1"))

        // Once server actually returns t1, it becomes serverConfirmed
        val (mergedJson2, merged2) = LocalFavoritesStore.mergeWithServer(
            rawJson = mergedJson1,
            accountKey = key,
            serverFavorites = listOf(trackA.copy(isFavorite = true)),
            serverFetchSucceeded = true
        )
        assertEquals(listOf("t1"), merged2.map { it.id })
        assertTrue(LocalFavoritesStore.getSnapshot(mergedJson2, key).serverConfirmedIds.contains("t1"))

        // If user later unlikes t1 on another device (server stops returning a serverConfirmed track),
        // it is cleanly removed locally
        val (_, merged3) = LocalFavoritesStore.mergeWithServer(
            rawJson = mergedJson2,
            accountKey = key,
            serverFavorites = emptyList(),
            serverFetchSucceeded = true
        )
        assertTrue(merged3.isEmpty())
    }

    @Test
    fun accountKeyAliasesMigrateLegacyUsernameFavoritesToResolvedUserId() {
        val beforeAuth = JellyfinConfig(
            serverUrl = "https://media.example.com/",
            username = "alice",
            userId = "",
            apiKey = "tok-123"
        )
        val afterAuth = beforeAuth.copy(userId = "user-42", displayName = "Alice")
        val legacyKey = LocalFavoritesStore.accountKey(beforeAuth)
        val trackA = sampleTrack("t99", "晴天")

        val storedUnderUsername = LocalFavoritesStore.recordToggle(
            rawJson = "",
            accountKey = legacyKey,
            track = trackA,
            favorite = true,
            syncedToServer = false
        )

        val hydrated = LocalFavoritesStore.getSnapshotForConfig(storedUnderUsername, afterAuth)
        assertEquals(listOf("t99"), hydrated.savedTracks.map { it.id })
        assertTrue(hydrated.pendingAddIds.contains("t99"))
    }
}

