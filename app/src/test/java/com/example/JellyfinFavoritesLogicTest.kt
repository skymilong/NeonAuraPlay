package com.example

import com.example.data.network.JellyfinApiClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JellyfinFavoritesLogicTest {

    @Test
    fun favoriteWriteEndpointsPrioritizeStandardUserAndRootRoutes() {
        val endpoints = JellyfinApiClient.buildFavoriteWriteEndpoints(
            base = "http://100.65.151.99:8096/",
            userId = "u123",
            itemId = "item456"
        )
        assertEquals(4, endpoints.size)
        assertEquals("http://100.65.151.99:8096/Users/u123/FavoriteItems/item456", endpoints[0].url)
        assertFalse(endpoints[0].useUserDataJson)
        assertEquals("http://100.65.151.99:8096/UserFavoriteItems/item456", endpoints[1].url)
        assertFalse(endpoints[1].useUserDataJson)
        assertEquals("http://100.65.151.99:8096/UserFavoriteItems/item456?userId=u123", endpoints[2].url)
        assertFalse(endpoints[2].useUserDataJson)
        assertEquals("http://100.65.151.99:8096/UserItems/item456/UserData?userId=u123", endpoints[3].url)
        assertTrue(endpoints[3].useUserDataJson)
    }

    @Test
    fun favoriteFetchUrlsAlwaysIncludeRecursiveTrueAndStandardAudioQuery() {
        val urls = JellyfinApiClient.buildFavoriteFetchUrls(
            base = "http://100.65.151.99:8096",
            userId = "u123",
            parentId = null,
            limit = 200
        )
        assertTrue(urls.all { it.contains("Recursive=true") })
        assertTrue(urls.any {
            it.startsWith("http://100.65.151.99:8096/Users/u123/Items?") &&
                it.contains("Filters=IsFavorite") &&
                it.contains("IncludeItemTypes=Audio&") &&
                it.contains("Recursive=true")
        })
        assertTrue(urls.any {
            it.startsWith("http://100.65.151.99:8096/Items?UserId=u123&") &&
                it.contains("IsFavorite=true") &&
                it.contains("Recursive=true")
        })
    }

    @Test
    fun parseFavoriteFlagHandlesPascalAndCamelCaseJson() {
        assertEquals(true, JellyfinApiClient.parseFavoriteFlagFromJson(JSONObject("""{"IsFavorite": true}""")))
        assertEquals(false, JellyfinApiClient.parseFavoriteFlagFromJson(JSONObject("""{"IsFavorite": false}""")))
        assertEquals(true, JellyfinApiClient.parseFavoriteFlagFromJson(JSONObject("""{"isFavorite": true}""")))
        assertNull(JellyfinApiClient.parseFavoriteFlagFromJson(JSONObject("""{"PlayCount": 3}""")))
    }

    @Test
    fun authHeaderIncludesMediaBrowserAndTrimmedToken() {
        val client = JellyfinApiClient()
        val header = client.buildEmbyAuthHeader("  abc123token  ")
        assertTrue(header.startsWith("MediaBrowser "))
        assertTrue(header.contains("""Token="abc123token""""))
    }
}
