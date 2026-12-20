package com.example.data.settings

import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinTrack
import org.json.JSONArray
import org.json.JSONObject

data class AccountFavoritesSnapshot(
    val savedTracks: List<JellyfinTrack> = emptyList(),
    val pendingAddIds: Set<String> = emptySet(),
    val pendingRemoveIds: Set<String> = emptySet(),
    val serverConfirmedIds: Set<String> = emptySet()
)

/**
 * Pure per-account durable favorites store with offline/pending reconciliation.
 * Serialized into DataStore via SettingsStore so "我喜欢" survives app restarts,
 * account-key transitions (username -> resolved userId), reverse-proxy quirks,
 * and transient or empty Jellyfin sync responses.
 */
object LocalFavoritesStore {

    fun accountKey(config: JellyfinConfig): String {
        val server = config.serverUrl.trim().trimEnd('/').lowercase()
        val user = config.userId.ifBlank { config.username }.trim().lowercase()
        return "$server|$user"
    }

    /**
     * Returns all candidate keys for the same Jellyfin account (canonical key first,
     * followed by legacy username / displayName keys on the same server) so favorites
     * saved before userId resolution are never orphaned.
     */
    fun accountKeyAliases(config: JellyfinConfig): List<String> {
        val server = config.serverUrl.trim().trimEnd('/').lowercase()
        if (server.isEmpty()) return emptyList()
        val keys = LinkedHashSet<String>()
        keys.add(accountKey(config))
        val uid = config.userId.trim().lowercase()
        val uname = config.username.trim().lowercase()
        val dname = config.displayName.trim().lowercase()
        if (uid.isNotEmpty()) keys.add("$server|$uid")
        if (uname.isNotEmpty()) keys.add("$server|$uname")
        if (dname.isNotEmpty()) keys.add("$server|$dname")
        return keys.toList()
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
                val serverConfirmed = readStringSet(accObj.optJSONArray("serverConfirmed"))
                result[key] = AccountFavoritesSnapshot(
                    savedTracks = savedTracks,
                    pendingAddIds = pendingAdd,
                    pendingRemoveIds = pendingRemove,
                    serverConfirmedIds = serverConfirmed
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
            accObj.put("serverConfirmed", JSONArray(snapshot.serverConfirmedIds.toList()))
            accountsObj.put(key, accObj)
        }
        root.put("version", 2)
        root.put("accounts", accountsObj)
        return root.toString()
    }

    fun getSnapshot(rawJson: String, accountKey: String, aliases: List<String> = emptyList()): AccountFavoritesSnapshot {
        val all = parseAll(rawJson)
        return resolveMergedSnapshot(all, accountKey, aliases)
    }

    fun getSnapshotForConfig(rawJson: String, config: JellyfinConfig): AccountFavoritesSnapshot {
        val key = accountKey(config)
        val aliases = accountKeyAliases(config).filterNot { it == key }
        return getSnapshot(rawJson, key, aliases)
    }

    private fun resolveMergedSnapshot(
        all: MutableMap<String, AccountFavoritesSnapshot>,
        canonicalKey: String,
        aliases: List<String>
    ): AccountFavoritesSnapshot {
        val candidateKeys = (listOf(canonicalKey) + aliases).distinct().filter { it.isNotBlank() }
        val snapshots = candidateKeys.mapNotNull { key -> all[key]?.let { key to it } }
        if (snapshots.isEmpty()) return AccountFavoritesSnapshot()
        if (snapshots.size == 1 && snapshots.first().first == canonicalKey) {
            return snapshots.first().second
        }
        val mergedTracks = LinkedHashMap<String, JellyfinTrack>()
        val mergedPendingAdd = LinkedHashSet<String>()
        val mergedPendingRemove = LinkedHashSet<String>()
        val mergedConfirmed = LinkedHashSet<String>()
        snapshots.forEach { (_, snap) ->
            snap.savedTracks.forEach { t -> mergedTracks.putIfAbsent(t.id, t) }
            mergedPendingAdd.addAll(snap.pendingAddIds)
            mergedPendingRemove.addAll(snap.pendingRemoveIds)
            mergedConfirmed.addAll(snap.serverConfirmedIds)
        }
        // Pending remove wins only if not pending add
        mergedPendingRemove.removeAll(mergedPendingAdd)
        val merged = AccountFavoritesSnapshot(
            savedTracks = mergedTracks.values.filterNot { it.id in mergedPendingRemove },
            pendingAddIds = mergedPendingAdd,
            pendingRemoveIds = mergedPendingRemove,
            serverConfirmedIds = mergedConfirmed
        )
        // Consolidate legacy aliases into canonical key in map
        aliases.forEach { if (it != canonicalKey) all.remove(it) }
        all[canonicalKey] = merged
        return merged
    }

    fun recordToggle(
        rawJson: String,
        accountKey: String,
        track: JellyfinTrack,
        favorite: Boolean,
        syncedToServer: Boolean,
        aliases: List<String> = emptyList()
    ): String {
        val all = parseAll(rawJson)
        val cur = resolveMergedSnapshot(all, accountKey, aliases)
        val nextTracks = if (favorite) {
            listOf(track.copy(isFavorite = true)) + cur.savedTracks.filterNot { it.id == track.id }
        } else {
            cur.savedTracks.filterNot { it.id == track.id }
        }
        val nextPendingAdd = cur.pendingAddIds.toMutableSet()
        val nextPendingRemove = cur.pendingRemoveIds.toMutableSet()
        val nextConfirmed = cur.serverConfirmedIds.toMutableSet()
        if (favorite) {
            nextPendingRemove.remove(track.id)
            if (syncedToServer) {
                nextPendingAdd.remove(track.id)
                // Do NOT add to serverConfirmed until fetchFavoriteTracks actually observes it,
                // so a server query quirk can never silently wipe a newly-favorited song!
            } else {
                nextPendingAdd.add(track.id)
            }
        } else {
            nextPendingAdd.remove(track.id)
            nextConfirmed.remove(track.id)
            if (syncedToServer) {
                nextPendingRemove.remove(track.id)
            } else {
                nextPendingRemove.add(track.id)
            }
        }
        all[accountKey] = AccountFavoritesSnapshot(
            savedTracks = nextTracks,
            pendingAddIds = nextPendingAdd,
            pendingRemoveIds = nextPendingRemove,
            serverConfirmedIds = nextConfirmed
        )
        return encodeAll(all)
    }

    fun markSynced(
        rawJson: String,
        accountKey: String,
        trackId: String,
        aliases: List<String> = emptyList()
    ): String {
        val all = parseAll(rawJson)
        val cur = resolveMergedSnapshot(all, accountKey, aliases)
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
     *   - Keeps tracks that are still pending addition locally OR were liked locally in this app
     *     and have not yet been observed in serverFavorites (preventing silent disappearance when
     *     a Jellyfin server / proxy returns an empty or partial IsFavorite query!).
     *   - Drops a track only if it was previously observed in serverFavorites (`serverConfirmedIds`)
     *     and is now absent from serverFavorites (meaning it was genuinely unliked on another device).
     *   - Persists the merged result back into JSON so subsequent restarts stay consistent.
     * - When server fetch fails:
     *   - Never wipes local favorites; returns locally persisted tracks (minus pending removals).
     */
    fun mergeWithServer(
        rawJson: String,
        accountKey: String,
        serverFavorites: List<JellyfinTrack>,
        serverFetchSucceeded: Boolean,
        rebuildUrls: (JellyfinTrack) -> JellyfinTrack = { it },
        aliases: List<String> = emptyList()
    ): Pair<String, List<JellyfinTrack>> {
        val all = parseAll(rawJson)
        val cur = resolveMergedSnapshot(all, accountKey, aliases)

        val mergedList: List<JellyfinTrack> = if (serverFetchSucceeded) {
            val serverIds = serverFavorites.map { it.id }.toSet()
            val mergedMap = LinkedHashMap<String, JellyfinTrack>()
            val remainingPendingAdd = LinkedHashSet<String>()

            // 1. Preserve local favorites that are either explicitly pending add
            //    OR have never yet been observed in fetchFavoriteTracks (unconfirmed local saves).
            cur.savedTracks
                .filter { track ->
                    track.id !in cur.pendingRemoveIds &&
                        (track.id in cur.pendingAddIds || track.id !in cur.serverConfirmedIds)
                }
                .forEach { localTrack ->
                    val serverMatch = serverFavorites.firstOrNull { it.id == localTrack.id }
                    val resolved = serverMatch?.copy(isFavorite = true)
                        ?: rebuildUrls(localTrack).copy(isFavorite = true)
                    mergedMap[resolved.id] = resolved
                    if (localTrack.id !in serverIds) {
                        // Still missing from server's IsFavorite query: keep queued for retry
                        remainingPendingAdd.add(localTrack.id)
                    }
                }

            // 2. Add all server favorites not pending removal
            serverFavorites
                .filterNot { it.id in cur.pendingRemoveIds }
                .forEach { track ->
                    mergedMap.putIfAbsent(track.id, track.copy(isFavorite = true))
                }

            // Also keep any pendingAddIds whose metadata wasn't in savedTracks yet (defensive)
            cur.pendingAddIds.filterNot { it in serverIds || it in cur.pendingRemoveIds }
                .forEach { remainingPendingAdd.add(it) }

            val remainingPendingRemove = cur.pendingRemoveIds.filter { it in serverIds }.toSet()
            val nextConfirmed = serverIds.filterNot { it in cur.pendingRemoveIds }.toSet()
            val finalList = mergedMap.values.toList()
            all[accountKey] = AccountFavoritesSnapshot(
                savedTracks = finalList,
                pendingAddIds = remainingPendingAdd,
                pendingRemoveIds = remainingPendingRemove,
                serverConfirmedIds = nextConfirmed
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
