package com.example.data.settings

import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinTrack
import org.json.JSONArray
import org.json.JSONObject

data class AccountFavoritesSnapshot(
    val savedTracks: List<JellyfinTrack> = emptyList(),
    val pendingAddIds: Set<String> = emptySet(),
    val pendingRemoveIds: Set<String> = emptySet()
)

/**
 * Pure per-account durable favorites store with offline/pending reconciliation.
 * Serialized into DataStore via SettingsStore so "我喜欢" survives app restarts,
 * reverse-proxy quirks, and transient Jellyfin sync failures.
 */
object LocalFavoritesStore {

    fun accountKey(config: JellyfinConfig): String {
        val server = config.serverUrl.trim().trimEnd('/').lowercase()
        val user = config.userId.ifBlank { config.username }.trim().lowercase()
        return "$server|$user"
    }

    fun parseAll(rawJson: String): MutableMap<String, AccountFavoritesSnapshot> {
        val result = LinkedHashMap<String, AccountFavoritesSnapshot>()
        if (rawJson.isBlank()) return result
        runCatching {
            val root = JSONObject(rawJson)
            val accountsObj = root.optJSONObject("accounts") ?: return@runCatching
            val keys = accountsObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val accObj = accountsObj.optJSONObject(key) ?: continue
                val tracksArr = accObj.optJSONArray("tracks") ?: JSONArray()
                val savedTracks = buildList {
                    for (i in 0 until tracksArr.length()) {
                        val t = tracksArr.optJSONObject(i) ?: continue
                        val id = t.optString("id").trim()
                        if (id.isEmpty()) continue
                        add(
                            JellyfinTrack(
                                id = id,
                                title = t.optString("title", "未知曲目"),
                                artist = t.optString("artist", "未知艺术家"),
                                album = t.optString("album", ""),
                                albumId = t.optString("albumId").takeIf { it.isNotBlank() },
                                durationMs = t.optLong("durationMs", 0L),
                                imageUrl = t.optString("imageUrl").takeIf { it.isNotBlank() },
                                streamUrl = t.optString("streamUrl", ""),
                                authHeader = "",
                                container = t.optString("container").takeIf { it.isNotBlank() },
                                hasLyrics = t.optBoolean("hasLyrics", false),
                                itemType = t.optString("itemType", "Audio").ifBlank { "Audio" },
                                isFavorite = true,
                                playCount = t.optInt("playCount", 0),
                                playbackPositionMs = t.optLong("playbackPositionMs", 0L),
                                overview = t.optString("overview", "")
                            )
                        )
                    }
                }
                val pendingAdd = readStringSet(accObj.optJSONArray("pendingAdd"))
                val pendingRemove = readStringSet(accObj.optJSONArray("pendingRemove"))
                result[key] = AccountFavoritesSnapshot(
                    savedTracks = savedTracks,
                    pendingAddIds = pendingAdd,
                    pendingRemoveIds = pendingRemove
                )
            }
        }
        return result
    }

    fun encodeAll(accounts: Map<String, AccountFavoritesSnapshot>): String {
        val root = JSONObject()
        val accountsObj = JSONObject()
        accounts.forEach { (key, snapshot) ->
            if (key.isBlank()) return@forEach
            val accObj = JSONObject()
            val tracksArr = JSONArray()
            snapshot.savedTracks.forEach { track ->
                tracksArr.put(
                    JSONObject().apply {
                        put("id", track.id)
                        put("title", track.title)
                        put("artist", track.artist)
                        put("album", track.album)
                        put("albumId", track.albumId.orEmpty())
                        put("durationMs", track.durationMs)
                        put("imageUrl", track.imageUrl.orEmpty())
                        put("streamUrl", track.streamUrl)
                        put("container", track.container.orEmpty())
                        put("hasLyrics", track.hasLyrics)
                        put("itemType", track.itemType)
                        put("playCount", track.playCount)
                        put("playbackPositionMs", track.playbackPositionMs)
                        put("overview", track.overview)
                    }
                )
            }
            accObj.put("tracks", tracksArr)
            accObj.put("pendingAdd", JSONArray(snapshot.pendingAddIds.toList()))
            accObj.put("pendingRemove", JSONArray(snapshot.pendingRemoveIds.toList()))
            accountsObj.put(key, accObj)
        }
        root.put("version", 1)
        root.put("accounts", accountsObj)
        return root.toString()
    }

    fun getSnapshot(rawJson: String, accountKey: String): AccountFavoritesSnapshot {
        val all = parseAll(rawJson)
        return all[accountKey] ?: AccountFavoritesSnapshot()
    }

    fun recordToggle(
        rawJson: String,
        accountKey: String,
        track: JellyfinTrack,
        favorite: Boolean,
        syncedToServer: Boolean
    ): String {
        val all = parseAll(rawJson)
        val cur = all[accountKey] ?: AccountFavoritesSnapshot()
        val nextTracks = if (favorite) {
            listOf(track.copy(isFavorite = true)) + cur.savedTracks.filterNot { it.id == track.id }
        } else {
            cur.savedTracks.filterNot { it.id == track.id }
        }
        val nextPendingAdd = cur.pendingAddIds.toMutableSet()
        val nextPendingRemove = cur.pendingRemoveIds.toMutableSet()
        if (syncedToServer) {
            nextPendingAdd.remove(track.id)
            nextPendingRemove.remove(track.id)
        } else if (favorite) {
            nextPendingAdd.add(track.id)
            nextPendingRemove.remove(track.id)
        } else {
            nextPendingRemove.add(track.id)
            nextPendingAdd.remove(track.id)
        }
        all[accountKey] = AccountFavoritesSnapshot(
            savedTracks = nextTracks,
            pendingAddIds = nextPendingAdd,
            pendingRemoveIds = nextPendingRemove
        )
        return encodeAll(all)
    }

    fun markSynced(rawJson: String, accountKey: String, trackId: String): String {
        val all = parseAll(rawJson)
        val cur = all[accountKey] ?: return rawJson
        all[accountKey] = cur.copy(
            pendingAddIds = cur.pendingAddIds - trackId,
            pendingRemoveIds = cur.pendingRemoveIds - trackId
        )
        return encodeAll(all)
    }

    /**
     * Reconciles server favorites with durable local favorites & pending ops.
     * - When server fetch succeeds:
     *   - Drops tracks that are still pending removal locally.
     *   - Keeps tracks that are still pending addition locally (prepended).
     *   - Also keeps server-returned favorites (with fresh metadata/URLs).
     *   - Persists the merged result back into JSON so subsequent restarts stay consistent.
     * - When server fetch fails:
     *   - Never wipes local favorites; returns locally persisted tracks (minus pending removals).
     */
    fun mergeWithServer(
        rawJson: String,
        accountKey: String,
        serverFavorites: List<JellyfinTrack>,
        serverFetchSucceeded: Boolean,
        rebuildUrls: (JellyfinTrack) -> JellyfinTrack = { it }
    ): Pair<String, List<JellyfinTrack>> {
        val all = parseAll(rawJson)
        val cur = all[accountKey] ?: AccountFavoritesSnapshot()

        val mergedList: List<JellyfinTrack> = if (serverFetchSucceeded) {
            val serverIds = serverFavorites.map { it.id }.toSet()
            val mergedMap = LinkedHashMap<String, JellyfinTrack>()
            // 1. Keep any locally pending additions at the top
            cur.savedTracks
                .filter { it.id in cur.pendingAddIds && it.id !in cur.pendingRemoveIds }
                .forEach { localTrack ->
                    val serverMatch = serverFavorites.firstOrNull { it.id == localTrack.id }
                    val resolved = serverMatch?.copy(isFavorite = true)
                        ?: rebuildUrls(localTrack).copy(isFavorite = true)
                    mergedMap[resolved.id] = resolved
                }
            // 2. Add all server favorites not pending removal
            serverFavorites
                .filterNot { it.id in cur.pendingRemoveIds }
                .forEach { track ->
                    mergedMap.putIfAbsent(track.id, track.copy(isFavorite = true))
                }
            // Any pendingAdd already present on server is now confirmed synced;
            // any pendingRemove absent from server is also confirmed synced.
            val remainingPendingAdd = cur.pendingAddIds.filterNot { it in serverIds }.toSet()
            val remainingPendingRemove = cur.pendingRemoveIds.filter { it in serverIds }.toSet()
            val finalList = mergedMap.values.toList()
            all[accountKey] = AccountFavoritesSnapshot(
                savedTracks = finalList,
                pendingAddIds = remainingPendingAdd,
                pendingRemoveIds = remainingPendingRemove
            )
            finalList
        } else {
            val preserved = cur.savedTracks
                .filterNot { it.id in cur.pendingRemoveIds }
                .map { rebuildUrls(it).copy(isFavorite = true) }
            all[accountKey] = cur.copy(savedTracks = preserved)
            preserved
        }

        return encodeAll(all) to mergedList
    }

    private fun readStringSet(arr: JSONArray?): Set<String> {
        if (arr == null) return emptySet()
        val set = LinkedHashSet<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotEmpty()) set.add(s)
        }
        return set
    }
}
