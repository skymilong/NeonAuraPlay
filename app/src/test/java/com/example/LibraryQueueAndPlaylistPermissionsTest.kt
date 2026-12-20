package com.example

import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.MusicPlayMode
import com.example.data.network.JellyfinApiClient
import com.example.data.network.PlaylistShareEntry
import com.example.viewmodel.LibraryPlaybackSnapshot
import com.example.viewmodel.PerLibraryQueueIsolationStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LibraryQueueAndPlaylistPermissionsTest {

    private fun sampleTrack(id: String, title: String, isAudiobook: Boolean = false) = JellyfinTrack(
        id = id,
        title = title,
        artist = "Artist $id",
        album = "Album $id",
        albumId = "alb-$id",
        durationMs = 240_000L,
        imageUrl = null,
        streamUrl = "https://media.example.com/Audio/$id/stream",
        authHeader = "",
        container = "flac",
        hasLyrics = false,
        itemType = if (isAudiobook) "AudioBook" else "Audio",
        isFavorite = false
    )

    @Test
    fun switchingLibrariesIsolatesQueuesAndRestoresSavedProgress() {
        val store = PerLibraryQueueIsolationStore()
        val musicTrack1 = sampleTrack("m1", "Letting Go")
        val musicTrack2 = sampleTrack("m2", "夜曲")
        val bookEp1 = sampleTrack("b1", "第001集", isAudiobook = true)

        val musicOutgoing = LibraryPlaybackSnapshot(
            queue = listOf(musicTrack1, musicTrack2),
            currentIndex = 1,
            playMode = MusicPlayMode.SHUFFLE,
            playbackSpeed = 1.0f,
            savedPositionMs = 83_500L
        )

        // Switch Music -> Audiobook: returns empty audiobook queue, saves Music snapshot
        val enteringBook = store.switchLibrary(
            fromLibraryId = "lib-music",
            toLibraryId = "lib-book",
            outgoingSnapshot = musicOutgoing
        )
        assertTrue(enteringBook.queue.isEmpty())
        assertEquals(-1, enteringBook.currentIndex)
        assertEquals(0L, enteringBook.savedPositionMs)

        // User plays episode 1 in Audiobook at 1.5x speed, pauses at 420s, switches back to Music
        val bookOutgoing = LibraryPlaybackSnapshot(
            queue = listOf(bookEp1),
            currentIndex = 0,
            playMode = MusicPlayMode.LOOP_ALL,
            playbackSpeed = 1.5f,
            savedPositionMs = 420_000L
        )
        val restoredMusic = store.switchLibrary(
            fromLibraryId = "lib-book",
            toLibraryId = "lib-music",
            outgoingSnapshot = bookOutgoing
        )
        assertEquals(listOf("m1", "m2"), restoredMusic.queue.map { it.id })
        assertEquals(1, restoredMusic.currentIndex)
        assertEquals(MusicPlayMode.SHUFFLE, restoredMusic.playMode)
        assertEquals(83_500L, restoredMusic.savedPositionMs)

        // Switching back to Audiobook restores episode 1 independently
        val restoredBook = store.switchLibrary(
            fromLibraryId = "lib-music",
            toLibraryId = "lib-book",
            outgoingSnapshot = restoredMusic
        )
        assertEquals(listOf("b1"), restoredBook.queue.map { it.id })
        assertEquals(0, restoredBook.currentIndex)
        assertEquals(1.5f, restoredBook.playbackSpeed, 0.001f)
        assertEquals(420_000L, restoredBook.savedPositionMs)
    }

    @Test
    fun playlistPermissionsAndSectionGroupingWorkForPrivatePublicAndReadOnlyPlaylists() {
        val myUid = "11111111-2222-3333-4444-555555555555"
        val otherUid = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"

        // 1. Owned private playlist -> "我的歌单" (canEdit=true, canDelete=true)
        val privateAccess = JellyfinApiClient.resolvePlaylistPermissions(
            currentUserId = myUid,
            itemCanDelete = true,
            dtoForbidden = false,
            dtoOpenAccess = false,
            dtoOwnerUserId = myUid,
            dtoShares = emptyList(),
            directUserCanEdit = null,
            directUserForbidden = false
        )
        val privatePl = JellyfinPlaylist(
            id = "p1",
            name = "深夜独享",
            songCount = 12,
            imageUrl = null,
            isPublic = privateAccess.isPublic,
            canEdit = privateAccess.canEdit,
            canDelete = privateAccess.canDelete,
            isOwnedByCurrentUser = privateAccess.isOwnedByCurrentUser
        )
        assertFalse(privatePl.isSharedSection)
        assertTrue(privatePl.canEdit)
        assertTrue(privatePl.canDelete)
        assertEquals("私有", privatePl.visibilityLabel)

        // 2. Owned public playlist -> "共享歌单" (canEdit=true, canDelete=true)
        val ownedPublicAccess = JellyfinApiClient.resolvePlaylistPermissions(
            currentUserId = myUid,
            itemCanDelete = true,
            dtoForbidden = false,
            dtoOpenAccess = true,
            dtoOwnerUserId = myUid,
            dtoShares = emptyList(),
            directUserCanEdit = null,
            directUserForbidden = false
        )
        val ownedPublicPl = JellyfinPlaylist(
            id = "p2",
            name = "家庭客厅精选",
            songCount = 20,
            imageUrl = null,
            isPublic = ownedPublicAccess.isPublic,
            canEdit = ownedPublicAccess.canEdit,
            canDelete = ownedPublicAccess.canDelete,
            isOwnedByCurrentUser = ownedPublicAccess.isOwnedByCurrentUser
        )
        assertTrue(ownedPublicPl.isSharedSection)
        assertTrue(ownedPublicPl.canEdit)
        assertTrue(ownedPublicPl.canDelete)
        assertEquals("我共享的", ownedPublicPl.visibilityLabel)

        // 3. Another user's shared read-only playlist (HTTP 403 on /Playlists/{id}) -> "共享歌单" (canEdit=false, canDelete=false)
        val readOnlyAccess = JellyfinApiClient.resolvePlaylistPermissions(
            currentUserId = myUid,
            itemCanDelete = false,
            dtoForbidden = true,
            dtoOpenAccess = null,
            dtoOwnerUserId = null,
            dtoShares = emptyList(),
            directUserCanEdit = null,
            directUserForbidden = true
        )
        val readOnlyPl = JellyfinPlaylist(
            id = "p3",
            name = "室友的歌单",
            songCount = 35,
            imageUrl = null,
            isPublic = readOnlyAccess.isPublic,
            canEdit = readOnlyAccess.canEdit,
            canDelete = readOnlyAccess.canDelete,
            isOwnedByCurrentUser = readOnlyAccess.isOwnedByCurrentUser
        )
        assertTrue(readOnlyPl.isSharedSection)
        assertFalse(readOnlyPl.canEdit)
        assertFalse(readOnlyPl.canDelete)
        assertEquals("共享 · 只读", readOnlyPl.visibilityLabel)

        // 4. Another user's shared collaborative playlist (Shares has CanEdit=true) -> "共享歌单" (canEdit=true, canDelete=false)
        val collabAccess = JellyfinApiClient.resolvePlaylistPermissions(
            currentUserId = myUid,
            itemCanDelete = false,
            dtoForbidden = false,
            dtoOpenAccess = false,
            dtoOwnerUserId = otherUid,
            dtoShares = listOf(PlaylistShareEntry(userId = myUid.replace("-", ""), canEdit = true)),
            directUserCanEdit = true,
            directUserForbidden = false
        )
        val collabPl = JellyfinPlaylist(
            id = "p4",
            name = "共建周榜",
            songCount = 18,
            imageUrl = null,
            isPublic = collabAccess.isPublic,
            canEdit = collabAccess.canEdit,
            canDelete = collabAccess.canDelete,
            isOwnedByCurrentUser = collabAccess.isOwnedByCurrentUser
        )
        assertTrue(collabPl.isSharedSection)
        assertTrue(collabPl.canEdit)
        assertFalse(collabPl.canDelete)
        assertEquals("共享 · 可编辑", collabPl.visibilityLabel)
    }
}
