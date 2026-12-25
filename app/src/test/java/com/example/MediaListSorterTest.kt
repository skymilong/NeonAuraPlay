package com.example

import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinArtist
import com.example.data.model.JellyfinTrack
import com.example.data.model.MediaListSortOption
import com.example.data.model.MediaListSorter
import com.example.data.network.JellyfinApiClient
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaListSorterTest {

    private fun track(
        id: String,
        title: String,
        rating: Double? = null,
        indexNumber: Int? = null,
        playCount: Int = 0
    ) = JellyfinTrack(
        id = id,
        title = title,
        artist = "周杰伦",
        album = "测试专辑",
        streamUrl = "http://localhost/Audio/$id/stream",
        communityRating = rating,
        indexNumber = indexNumber,
        playCount = playCount
    )

    @Test
    fun sortTracks_byRatingDescending_placesRatedFirstAndUnratedByFallback() {
        val input = listOf(
            track("1", "夜曲", rating = null, indexNumber = 2),
            track("2", "晴天", rating = 9.4, indexNumber = 3),
            track("3", "七里香", rating = 8.8, indexNumber = 1),
            track("4", "稻香", rating = null, indexNumber = 1)
        )

        val sorted = MediaListSorter.sortTracks(input, MediaListSortOption.RATING, preferTrackIndexFallback = true)
        assertEquals(listOf("2", "3", "4", "1"), sorted.map { it.id })
    }

    @Test
    fun sortTracks_byNameAscending_ordersAlphabetically() {
        val input = listOf(
            track("1", "Zombie", rating = 9.9),
            track("2", "Alpha", rating = 5.0),
            track("3", "Mojito", rating = 8.0)
        )

        val sorted = MediaListSorter.sortTracks(input, MediaListSortOption.NAME)
        assertEquals(listOf("2", "3", "1"), sorted.map { it.id })
    }

    @Test
    fun sortAlbumsAndArtists_byRatingAndName() {
        val albums = listOf(
            JellyfinAlbum(id = "a1", name = "范特西", artist = "周杰伦", year = 2001, communityRating = 9.7),
            JellyfinAlbum(id = "a2", name = "八度空间", artist = "周杰伦", year = 2002, communityRating = 9.1),
            JellyfinAlbum(id = "a3", name = "叶惠美", artist = "周杰伦", year = 2003, communityRating = 9.8)
        )
        assertEquals(listOf("a3", "a1", "a2"), MediaListSorter.sortAlbums(albums, MediaListSortOption.RATING).map { it.id })

        val artists = listOf(
            JellyfinArtist(id = "ar1", name = "Beta", communityRating = 7.5, songCount = 20),
            JellyfinArtist(id = "ar2", name = "Alpha", communityRating = 9.2, songCount = 10)
        )
        assertEquals(listOf("ar2", "ar1"), MediaListSorter.sortArtists(artists, MediaListSortOption.RATING).map { it.id })
        assertEquals(listOf("ar2", "ar1"), MediaListSorter.sortArtists(artists, MediaListSortOption.NAME).map { it.id })
    }

    @Test
    fun jellyfinParseTrackList_readsCommunityAndCriticRating() {
        val client = JellyfinApiClient()
        val arr = JSONArray(
            """
            [
              {"Id":"t1","Name":"晴天","Artists":["周杰伦"],"CommunityRating":9.6},
              {"Id":"t2","Name":"夜曲","Artists":["周杰伦"],"CriticRating":8.5},
              {"Id":"t3","Name":"未评分","Artists":["周杰伦"]}
            ]
            """.trimIndent()
        )
        val parsed = client.parseTrackList(arr, "http://127.0.0.1:8096", "tok")
        assertEquals(3, parsed.size)
        assertEquals(9.6, parsed[0].communityRating ?: 0.0, 0.001)
        assertEquals(8.5, parsed[1].communityRating ?: 0.0, 0.001)
        assertNull(parsed[2].communityRating)
    }
}
