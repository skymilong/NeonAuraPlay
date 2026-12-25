package com.example.data.network

import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinArtist
import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinLibraryView
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.JellyfinVideoItem
import com.example.data.model.JellyfinVideoLibrary
import com.example.data.model.MusicSearchSuggestion
import com.example.data.model.SubtitleCue
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.KtvDiagnosticsLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class PlaylistPermissionException(message: String) : IllegalStateException(message)

internal data class PlaylistAccessInfo(
    val isPublic: Boolean,
    val canEdit: Boolean,
    val canDelete: Boolean,
    val isOwnedByCurrentUser: Boolean,
    val ownerName: String = ""
)

internal data class PlaylistShareEntry(
    val userId: String,
    val canEdit: Boolean
)

data class JellyfinAuthResult(
    val resolvedConfig: JellyfinConfig,
    val message: String,
    val trackCount: Int = 0
)

data class JellyfinPage<T>(
    val items: List<T>,
    val totalCount: Int,
    val startIndex: Int = 0
) {
    val nextStartIndex: Int
        get() = startIndex + items.size

    val hasMore: Boolean
        get() = items.isNotEmpty() && nextStartIndex < totalCount
}

/**
 * Full-featured Jellyfin REST API Client supporting:
 * - Modern Jellyfin 10.9/10.10 Authorization: MediaBrowser ..., Token="..." + X-Emby-* + ?api_key fallback
 * - Multi-library view switching (Music, Audiobooks/Books, Playlists, Mixed)
 * - Daily Recommendations (Random), Instant Mix, Recently Played / Audiobook Resume, Latest Additions
 * - Playlists & Playlist items
 * - Real Jellyfin Favorites (POST/DELETE /FavoriteItems) & Playback Progress Reporting
 * - Direct lossless audio streaming + native synced lyrics
 */
class JellyfinApiClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val emptyJsonBody = "{}".toRequestBody(jsonMediaType)
    private val emptyPostBody = ByteArray(0).toRequestBody(null)
    private val emptyJsonPostBody = ByteArray(0).toRequestBody(jsonMediaType)
    private val client = SharedHttpClientPool.newClient(
        connectTimeoutSec = 15L,
        readTimeoutSec = 25L,
        writeTimeoutSec = 20L,
        followRedirects = true
    )

    private fun normalizeBaseUrl(rawUrl: String): String {
        val clean = rawUrl.trim().trimEnd('/')
        val uri = runCatching { URI(clean) }.getOrNull()
        val scheme = uri?.scheme?.lowercase()
        require((scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()) {
            "Jellyfin 地址无效，请以 http:// 或 https:// 开头"
        }
        return clean
    }

    internal fun buildEmbyAuthHeader(token: String? = null): String {
        val cleanToken = token?.trim().orEmpty()
        val base = """MediaBrowser Client="NeonMusic", Device="Android", DeviceId="neonmusic-host-01", Version="4.0""""
        return if (cleanToken.isNotEmpty()) """$base, Token="$cleanToken"""" else base
    }

    private fun Request.Builder.applyJellyfinAuth(token: String? = null): Request.Builder {
        val cleanToken = token?.trim().orEmpty()
        val auth = buildEmbyAuthHeader(cleanToken)
        header("Authorization", auth)
        header("X-Emby-Authorization", auth)
        header("Accept", "application/json")
        if (cleanToken.isNotEmpty()) {
            header("X-Emby-Token", cleanToken)
        }
        return this
    }

    private fun appendApiKeyQuery(url: String, token: String): String {
        if (url.contains("api_key=")) return url
        val encoded = URLEncoder.encode(token, "UTF-8")
        val sep = if ('?' in url) "&" else "?"
        return "$url${sep}api_key=$encoded"
    }

    private fun buildImageUrl(base: String, itemId: String, token: String, maxWidth: Int = 480): String {
        val encodedToken = URLEncoder.encode(token, "UTF-8")
        return "$base/Items/$itemId/Images/Primary?fillWidth=$maxWidth&fillHeight=$maxWidth&quality=90&api_key=$encodedToken"
    }

    private fun buildStreamUrl(base: String, itemId: String, token: String): String {
        val encodedToken = URLEncoder.encode(token, "UTF-8")
        return "$base/Audio/$itemId/stream?static=true&api_key=$encodedToken"
    }

    private fun buildVideoStreamUrl(base: String, itemId: String, token: String): String {
        val encodedToken = URLEncoder.encode(token, "UTF-8")
        return "$base/Videos/$itemId/stream?static=true&api_key=$encodedToken"
    }

    private fun buildBackdropUrl(base: String, itemId: String, token: String, maxWidth: Int = 960): String {
        val encodedToken = URLEncoder.encode(token, "UTF-8")
        return "$base/Items/$itemId/Images/Backdrop/0?maxWidth=$maxWidth&quality=88&api_key=$encodedToken"
    }

    /**
     * Rebuilds stream/image URLs and auth header for a locally persisted track using the
     * currently active Jellyfin server URL and token (preventing stale tokens after restart).
     */
    fun rebuildTrackUrls(config: JellyfinConfig, track: JellyfinTrack): JellyfinTrack {
        val base = runCatching { normalizeBaseUrl(config.serverUrl) }.getOrNull() ?: return track
        val token = config.apiKey.trim()
        if (token.isEmpty()) return track
        val refreshedImage = when {
            !track.imageUrl.isNullOrBlank() -> {
                val imgItemId = track.albumId?.takeIf { track.imageUrl.contains("/Items/$it/") } ?: track.id
                buildImageUrl(base, imgItemId, token, maxWidth = 360)
            }
            !track.albumId.isNullOrBlank() -> buildImageUrl(base, track.albumId, token, maxWidth = 360)
            else -> null
        }
        return track.copy(
            streamUrl = buildStreamUrl(base, track.id, token),
            imageUrl = refreshedImage,
            authHeader = buildEmbyAuthHeader(token)
        )
    }

    /**
     * Builds a directly playable lossless Jellyfin [JellyfinTrack] from a pre-matched Jellyfin ItemId
     * (e.g., returned by music-bridge charts) without extra network round-trips.
     */
    fun buildDirectTrack(
        config: JellyfinConfig,
        itemId: String,
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L,
        fallbackImageUrl: String? = null,
        isFavorite: Boolean = false,
        albumId: String? = null,
        hasLyrics: Boolean = false,
        itemType: String = "Audio"
    ): JellyfinTrack? {
        val cleanId = itemId.trim()
        val token = config.apiKey.trim()
        if (cleanId.isEmpty() || token.isEmpty()) return null
        val base = runCatching { normalizeBaseUrl(config.serverUrl) }.getOrNull() ?: return null
        val primaryImage = fallbackImageUrl?.trim()?.takeIf { it.isNotEmpty() }
            ?: buildImageUrl(base, cleanId, token, maxWidth = 480)
        return JellyfinTrack(
            id = cleanId,
            title = title.trim().ifEmpty { "未知曲目" },
            artist = artist.trim().ifEmpty { "未知歌手" },
            album = album.trim(),
            albumId = albumId?.trim()?.takeIf { it.isNotEmpty() },
            durationMs = durationMs.coerceAtLeast(0L),
            imageUrl = primaryImage,
            streamUrl = buildStreamUrl(base, cleanId, token),
            authHeader = buildEmbyAuthHeader(token),
            itemType = itemType.trim().ifEmpty { "Audio" },
            isFavorite = isFavorite,
            hasLyrics = hasLyrics
        )
    }

    /**
     * Suspend variant of [buildDirectTrack] that resolves credentials via [ensureResolved]
     * if [config.apiKey] is empty (e.g. username/password login not yet hydrated).
     */
    suspend fun buildDirectTrackResolved(
        config: JellyfinConfig,
        itemId: String,
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L,
        fallbackImageUrl: String? = null,
        isFavorite: Boolean = false,
        albumId: String? = null,
        hasLyrics: Boolean = false,
        itemType: String = "Audio"
    ): JellyfinTrack? = withContext(Dispatchers.IO) {
        buildDirectTrack(
            config = config,
            itemId = itemId,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            fallbackImageUrl = fallbackImageUrl,
            isFavorite = isFavorite,
            albumId = albumId,
            hasLyrics = hasLyrics,
            itemType = itemType
        ) ?: runCatching {
            val resolved = ensureResolved(config)
            buildDirectTrack(
                config = resolved,
                itemId = itemId,
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                fallbackImageUrl = fallbackImageUrl,
                isFavorite = isFavorite,
                albumId = albumId,
                hasLyrics = hasLyrics,
                itemType = itemType
            )
        }.getOrNull()
    }

    private fun authedGet(url: String, token: String): Request = Request.Builder()
        .url(url)
        .applyJellyfinAuth(token)
        .get()
        .build()

    private inline fun <T> executeAuthedGetWithFallback(
        url: String,
        token: String,
        actionLabel: String,
        parser: (body: String) -> T
    ): T {
        val pathOnly = url.substringBefore('?')
        client.newCall(authedGet(url, token)).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.isSuccessful) {
                return parser(body)
            }
            val wwwAuth = resp.header("WWW-Authenticate").orEmpty()
            KtvDiagnosticsLog.warn(
                DiagCategory.NETWORK,
                "Jellyfin $actionLabel HTTP ${resp.code} ($pathOnly)" +
                    (if (wwwAuth.isNotBlank()) " WWW-Authenticate=$wwwAuth" else "") +
                    (if (body.isNotBlank()) " body=${body.take(120)}" else "")
            )
            if (resp.code == 401) {
                val fallbackUrl = appendApiKeyQuery(url, token)
                client.newCall(authedGet(fallbackUrl, token)).execute().use { retryResp ->
                    val retryBody = retryResp.body?.string().orEmpty()
                    if (retryResp.isSuccessful) {
                        KtvDiagnosticsLog.info(DiagCategory.NETWORK, "Jellyfin $actionLabel 通过 api_key 参数回退成功 ($pathOnly)")
                        return parser(retryBody)
                    }
                    KtvDiagnosticsLog.error(
                        DiagCategory.NETWORK,
                        "Jellyfin $actionLabel 鉴权失败 HTTP ${retryResp.code} ($pathOnly) body=${retryBody.take(160)}"
                    )
                    error("$actionLabel (HTTP ${retryResp.code})")
                }
            }
            KtvDiagnosticsLog.error(
                DiagCategory.NETWORK,
                "Jellyfin $actionLabel 失败 HTTP ${resp.code} ($pathOnly) body=${body.take(160)}"
            )
            error("$actionLabel (HTTP ${resp.code})")
        }
    }

    suspend fun authenticateAndTest(config: JellyfinConfig): Result<JellyfinAuthResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(config.serverUrl)
            var resolvedToken = config.apiKey.trim()
            var resolvedUserId = if (resolvedToken.isNotBlank()) config.userId.trim() else ""
            var resolvedServerName = config.serverName.ifBlank { "Jellyfin 音乐库" }
            var resolvedDisplayName = config.displayName.trim().ifEmpty { config.username.trim() }

            KtvDiagnosticsLog.info(
                DiagCategory.NETWORK,
                "开始连接 Jellyfin：$base (方式=${if (resolvedToken.isBlank()) "账号:${config.username.trim()}" else "API Key"})"
            )

            if (resolvedToken.isBlank()) {
                require(config.username.isNotBlank()) { "请填写 Jellyfin 用户名或直接填写 API Key" }
                val payload = JSONObject().apply {
                    put("Username", config.username.trim())
                    put("Pw", config.password)
                }.toString()

                val authReq = Request.Builder()
                    .url("$base/Users/AuthenticateByName")
                    .applyJellyfinAuth(null)
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()

                client.newCall(authReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        KtvDiagnosticsLog.error(
                            DiagCategory.NETWORK,
                            "Jellyfin 登录失败 HTTP ${resp.code} ($base/Users/AuthenticateByName) body=${body.take(160)}"
                        )
                        error("Jellyfin 登录失败 (HTTP ${resp.code})，请检查用户名/密码或改用 API Key")
                    }
                    val json = JSONObject(body)
                    resolvedToken = json.optString("AccessToken").ifBlank { error("未返回 AccessToken") }
                    val userObj = json.optJSONObject("User")
                    resolvedUserId = userObj?.optString("Id").orEmpty()
                    val userName = userObj?.optString("Name").orEmpty().trim()
                    if (userName.isNotBlank()) resolvedDisplayName = userName
                    KtvDiagnosticsLog.info(
                        DiagCategory.NETWORK,
                        "Jellyfin 登录认证成功：user=${resolvedDisplayName.ifBlank { "未知" }}, userId=${resolvedUserId.ifBlank { "空" }}, tokenLen=${resolvedToken.length}"
                    )
                }
            }

            runCatching {
                client.newCall(authedGet("$base/System/Info", resolvedToken)).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val info = JSONObject(resp.body?.string().orEmpty())
                        val name = info.optString("ServerName")
                        val ver = info.optString("Version")
                        if (name.isNotBlank()) resolvedServerName = name
                        KtvDiagnosticsLog.info(DiagCategory.NETWORK, "Jellyfin 服务信息：$resolvedServerName (v${ver.ifBlank { "?" }})")
                    } else {
                        KtvDiagnosticsLog.warn(DiagCategory.NETWORK, "Jellyfin /System/Info 返回 HTTP ${resp.code}")
                    }
                }
            }

            if (resolvedUserId.isBlank() || resolvedDisplayName.isBlank()) {
                // Try /Users/Me first for standard user-scoped tokens
                runCatching {
                    executeAuthedGetWithFallback("$base/Users/Me", resolvedToken, "获取当前用户信息失败") { body ->
                        val obj = JSONObject(body)
                        if (resolvedUserId.isBlank()) resolvedUserId = obj.optString("Id")
                        val meName = obj.optString("Name").trim()
                        if (meName.isNotBlank()) resolvedDisplayName = meName
                    }
                }
            }

            if (resolvedUserId.isNotBlank() && resolvedDisplayName.isBlank()) {
                runCatching {
                    executeAuthedGetWithFallback("$base/Users/$resolvedUserId", resolvedToken, "获取用户名称失败") { body ->
                        val fetchedName = JSONObject(body).optString("Name").trim()
                        if (fetchedName.isNotBlank()) resolvedDisplayName = fetchedName
                    }
                }
            }

            if (resolvedUserId.isBlank()) {
                executeAuthedGetWithFallback("$base/Users", resolvedToken, "API Key 验证失败") { body ->
                    val arr = JSONArray(body)
                    if (arr.length() == 0) error("Jellyfin 服务器未返回用户列表")
                    var picked: JSONObject? = null
                    for (i in 0 until arr.length()) {
                        val u = arr.optJSONObject(i) ?: continue
                        if (config.username.isNotBlank() && u.optString("Name").equals(config.username.trim(), true)) {
                            picked = u
                            break
                        }
                    }
                    val target = picked ?: arr.getJSONObject(0)
                    resolvedUserId = target.optString("Id")
                    val targetName = target.optString("Name").trim()
                    if (targetName.isNotBlank()) resolvedDisplayName = targetName
                }
            }

            require(resolvedUserId.isNotBlank()) { "无法获取 Jellyfin 用户 ID" }

            val totalCount = runCatching {
                executeAuthedGetWithFallback(
                    "$base/Users/$resolvedUserId/Items?IncludeItemTypes=Audio,AudioBook&Recursive=true&Limit=1",
                    resolvedToken,
                    "读取媒体库失败"
                ) { body ->
                    JSONObject(body).optInt("TotalRecordCount", 0)
                }
            }.getOrElse { firstErr ->
                // Fallback to Jellyfin 10.9/10.10 root /Items?UserId=... and /Users/{id}/Views before failing
                val rootCount = runCatching {
                    executeAuthedGetWithFallback(
                        "$base/Items?UserId=$resolvedUserId&IncludeItemTypes=Audio,AudioBook&Recursive=true&Limit=1",
                        resolvedToken,
                        "读取媒体库失败"
                    ) { body ->
                        JSONObject(body).optInt("TotalRecordCount", 0)
                    }
                }.getOrNull()
                if (rootCount != null) {
                    rootCount
                } else {
                    val viewsCount = runCatching {
                        executeAuthedGetWithFallback(
                            "$base/Users/$resolvedUserId/Views",
                            resolvedToken,
                            "读取媒体库失败"
                        ) { body ->
                            JSONObject(body).optJSONArray("Items")?.length() ?: 0
                        }
                    }.getOrNull()
                    viewsCount ?: throw firstErr
                }
            }

            val updated = config.copy(
                serverUrl = base,
                apiKey = resolvedToken,
                userId = resolvedUserId,
                serverName = resolvedServerName,
                displayName = resolvedDisplayName.ifBlank { config.username.trim() }
            )
            val userTag = updated.effectiveUserDisplayName.ifBlank { resolvedServerName }
            KtvDiagnosticsLog.info(
                DiagCategory.NETWORK,
                "Jellyfin 连接验证完成：用户「$userTag」@「$resolvedServerName」共 $totalCount 项音频/有声书"
            )
            JellyfinAuthResult(
                resolvedConfig = updated,
                message = "已登录「$userTag」（$resolvedServerName），共发现 $totalCount 项音频/有声书",
                trackCount = totalCount
            )
        }
    }

    /**
     * Fetches the authenticated Jellyfin user's profile display name via /Users/{userId} or /Users/Me.
     */
    suspend fun fetchCurrentUserName(config: JellyfinConfig): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val fromMe = runCatching {
                executeAuthedGetWithFallback("$base/Users/Me", resolved.apiKey, "获取当前用户资料失败") { body ->
                    JSONObject(body).optString("Name").trim()
                }
            }.getOrNull()?.takeIf { it.isNotBlank() }
            if (fromMe != null) return@runCatching fromMe

            if (resolved.userId.isNotBlank()) {
                val fromId = runCatching {
                    executeAuthedGetWithFallback("$base/Users/${resolved.userId}", resolved.apiKey, "获取用户资料失败") { body ->
                        JSONObject(body).optString("Name").trim()
                    }
                }.getOrNull()?.takeIf { it.isNotBlank() }
                if (fromId != null) return@runCatching fromId
            }
            resolved.effectiveUserDisplayName.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    /**
     * Fetches user-accessible Jellyfin Media Libraries (Music, Audiobooks/Books, Playlists, etc.)
     * via GET /Users/{userId}/Views so the user can seamlessly switch between Music & Audiobook libraries.
     */
    suspend fun fetchMediaLibraries(config: JellyfinConfig): Result<List<JellyfinLibraryView>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            executeAuthedGetWithFallback(
                "$base/Users/${resolved.userId}/Views",
                resolved.apiKey,
                "获取媒体库列表失败"
            ) { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                val excludedTypes = setOf(
                    "movies", "tvshows", "boxsets", "homevideos", "photos", "livetv", "trailers", "playlists"
                )
                buildList {
                    for (i in 0 until items.length()) {
                        val obj = items.optJSONObject(i) ?: continue
                        val id = obj.optString("Id")
                        val name = obj.optString("Name")
                        if (id.isBlank() || name.isBlank()) continue
                        val colType = obj.optString("CollectionType", "").lowercase()
                        if (colType in excludedTypes) continue
                        val hasImg = obj.optJSONObject("ImageTags")?.has("Primary") == true
                        add(
                            JellyfinLibraryView(
                                id = id,
                                name = name,
                                collectionType = colType.ifBlank { "music" },
                                imageUrl = if (hasImg) buildImageUrl(base, id, resolved.apiKey, maxWidth = 360) else null
                            )
                        )
                    }
                }.sortedBy { view ->
                    when (view.collectionType) {
                        "music" -> 0
                        "audiobooks", "books" -> 1
                        else -> 2
                    }
                }
            }
        }
    }

    /**
     * Fetches Jellyfin Playlists (我的歌单 + 共享歌单) along with Jellyfin 10.9/10.10+
     * ownership & edit permissions via /Playlists/{id} so read-only shared playlists are
     * separated from personal playlists and guarded against unauthorized edits.
     */
    suspend fun fetchPlaylists(config: JellyfinConfig, limit: Int = 50): Result<List<JellyfinPlaylist>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val url = "$base/Users/${resolved.userId}/Items?IncludeItemTypes=Playlist&Recursive=true" +
                "&SortBy=DateCreated,SortName&SortOrder=Descending&Fields=PrimaryImageAspectRatio,ChildCount,Overview,CanDelete&Limit=$limit"
            val rawItems = executeAuthedGetWithFallback(url, resolved.apiKey, "获取歌单失败") { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                buildList {
                    for (i in 0 until items.length()) {
                        val obj = items.optJSONObject(i) ?: continue
                        val id = obj.optString("Id")
                        if (id.isBlank()) continue
                        add(obj)
                    }
                }
            }

            // Enrich each playlist with Jellyfin 10.9/10.10+ PlaylistDto access info in parallel
            val enriched = coroutineScope {
                rawItems.map { obj ->
                    async {
                        val id = obj.optString("Id")
                        val hasImg = obj.optJSONObject("ImageTags")?.has("Primary") == true
                        val itemCanDelete = if (obj.has("CanDelete")) obj.optBoolean("CanDelete") else null
                        val itemExplicitOwner = obj.optString("UserId").takeIf { it.isNotBlank() }
                        val access = fetchPlaylistAccessInfo(
                            base = base,
                            playlistId = id,
                            currentUserId = resolved.userId,
                            token = resolved.apiKey,
                            itemCanDelete = itemCanDelete,
                            itemOwnerUserId = itemExplicitOwner
                        )
                        JellyfinPlaylist(
                            id = id,
                            name = obj.optString("Name", "未命名歌单"),
                            overview = obj.optString("Overview", "").trim(),
                            imageUrl = if (hasImg) buildImageUrl(base, id, resolved.apiKey, maxWidth = 420) else null,
                            songCount = obj.optInt("ChildCount", 0),
                            isPublic = access.isPublic,
                            canEdit = access.canEdit,
                            canDelete = access.canDelete,
                            isOwnedByCurrentUser = access.isOwnedByCurrentUser,
                            ownerName = access.ownerName
                        )
                    }
                }.awaitAll()
            }
            val ownCount = enriched.count { !it.isSharedSection }
            val sharedCount = enriched.count { it.isSharedSection }
            KtvDiagnosticsLog.info(
                DiagCategory.NETWORK,
                "Jellyfin 歌单已加载：共 ${enriched.size} 个（我的歌单 $ownCount，共享歌单 $sharedCount）"
            )
            enriched
        }
    }

    private fun fetchPlaylistAccessInfo(
        base: String,
        playlistId: String,
        currentUserId: String,
        token: String,
        itemCanDelete: Boolean?,
        itemOwnerUserId: String?
    ): PlaylistAccessInfo {
        val encodedId = URLEncoder.encode(playlistId, "UTF-8")
        val encodedUser = URLEncoder.encode(currentUserId, "UTF-8")

        var dtoForbidden = false
        var dtoOpenAccess: Boolean? = null
        var dtoOwnerId: String? = itemOwnerUserId
        var dtoShares: List<PlaylistShareEntry> = emptyList()

        runCatching {
            val req = authedGet("$base/Playlists/$encodedId", token)
            client.newCall(req).execute().use { resp ->
                if (resp.code == 403) {
                    dtoForbidden = true
                } else if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string().orEmpty())
                    if (json.has("OpenAccess")) {
                        dtoOpenAccess = json.optBoolean("OpenAccess", false)
                    }
                    val ownerCandidate = json.optString("OwnerUserId")
                        .ifBlank { json.optString("UserId") }
                        .takeIf { it.isNotBlank() }
                    if (ownerCandidate != null) dtoOwnerId = ownerCandidate
                    val sharesArr = json.optJSONArray("Shares")
                    if (sharesArr != null) {
                        dtoShares = buildList {
                            for (i in 0 until sharesArr.length()) {
                                val s = sharesArr.optJSONObject(i) ?: continue
                                val uid = s.optString("UserId").trim()
                                if (uid.isNotEmpty()) {
                                    add(PlaylistShareEntry(userId = uid, canEdit = s.optBoolean("CanEdit", false)))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Optional direct user permission check on Jellyfin 10.9/10.10+
        var directUserCanEdit: Boolean? = null
        var directUserForbidden = false
        if (!dtoForbidden && dtoShares.none { normalizeUuid(it.userId) == normalizeUuid(currentUserId) }) {
            runCatching {
                val permReq = authedGet("$base/Playlists/$encodedId/Users/$encodedUser", token)
                client.newCall(permReq).execute().use { resp ->
                    if (resp.code == 403 || resp.code == 404) {
                        directUserForbidden = (resp.code == 403)
                    } else if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        if (json.has("CanEdit")) {
                            directUserCanEdit = json.optBoolean("CanEdit", false)
                        }
                    }
                }
            }
        }

        return resolvePlaylistPermissions(
            currentUserId = currentUserId,
            itemCanDelete = itemCanDelete,
            dtoForbidden = dtoForbidden,
            dtoOpenAccess = dtoOpenAccess,
            dtoOwnerUserId = dtoOwnerId,
            dtoShares = dtoShares,
            directUserCanEdit = directUserCanEdit,
            directUserForbidden = directUserForbidden
        )
    }

    suspend fun fetchPlaylistTracks(config: JellyfinConfig, playlistId: String): Result<List<JellyfinTrack>> =
        fetchPlaylistTracksPaged(config, playlistId, startIndex = 0, limit = 150).map { it.items }

    suspend fun fetchPlaylistTracksPaged(
        config: JellyfinConfig,
        playlistId: String,
        startIndex: Int = 0,
        limit: Int = 150
    ): Result<JellyfinPage<JellyfinTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val safeStart = startIndex.coerceAtLeast(0)
            val url = "$base/Playlists/${URLEncoder.encode(playlistId, "UTF-8")}/Items" +
                "?UserId=${resolved.userId}&EnableUserData=true&StartIndex=$safeStart&Limit=$limit" +
                "&Fields=RunTimeTicks,AlbumId,Artists,Container,HasLyrics,UserData,Overview,CommunityRating"
            executeAuthedGetWithFallback(url, resolved.apiKey, "获取歌单曲目失败") { body ->
                val root = JSONObject(body)
                val items = root.optJSONArray("Items") ?: JSONArray()
                val parsed = parseTrackList(items, base, resolved.apiKey)
                val total = root.optInt("TotalRecordCount", safeStart + parsed.size)
                    .coerceAtLeast(safeStart + parsed.size)
                JellyfinPage(items = parsed, totalCount = total, startIndex = safeStart)
            }
        }
    }

    /**
     * Creates a new audio playlist on Jellyfin via POST /Playlists with configurable
     * privacy (IsPublic / OpenAccess) and optional overview/description.
     */
    suspend fun createPlaylist(
        config: JellyfinConfig,
        name: String,
        initialTrackIds: List<String> = emptyList(),
        isPublic: Boolean = false,
        overview: String = ""
    ): Result<JellyfinPlaylist> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim()
            val cleanOverview = overview.trim()
            require(cleanName.isNotEmpty()) { "歌单名称不能为空" }
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)

            val payload = JSONObject().apply {
                put("Name", cleanName)
                put("UserId", resolved.userId)
                put("MediaType", "Audio")
                put("IsPublic", isPublic)
                if (initialTrackIds.isNotEmpty()) {
                    put("Ids", JSONArray(initialTrackIds))
                }
            }.toString()

            val postUrl = "$base/Playlists"
            val createdId = executePlaylistWrite(
                url = postUrl,
                method = "POST",
                token = resolved.apiKey,
                body = payload.toRequestBody(jsonMediaType),
                actionLabel = "创建歌单"
            ).getOrElse { firstErr ->
                // Fallback to query-param style POST /Playlists for legacy Jellyfin/Emby builds
                val params = mutableListOf(
                    "Name=${URLEncoder.encode(cleanName, "UTF-8")}",
                    "UserId=${URLEncoder.encode(resolved.userId, "UTF-8")}",
                    "MediaType=Audio",
                    "IsPublic=$isPublic"
                )
                if (initialTrackIds.isNotEmpty()) {
                    params.add("Ids=${URLEncoder.encode(initialTrackIds.joinToString(","), "UTF-8")}")
                }
                val fallbackUrl = "$base/Playlists?${params.joinToString("&")}"
                executePlaylistWrite(
                    url = fallbackUrl,
                    method = "POST",
                    token = resolved.apiKey,
                    body = emptyPostBody,
                    actionLabel = "创建歌单(兼容模式)"
                ).getOrElse { throw firstErr }
            }

            val parsedId = runCatching { JSONObject(createdId).optString("Id") }.getOrNull().orEmpty()
            // Best-effort sync of optional Overview description without breaking creation
            if (cleanOverview.isNotBlank() && parsedId.isNotBlank()) {
                runCatching {
                    val encodedId = URLEncoder.encode(parsedId, "UTF-8")
                    val itemBody = executeAuthedGetWithFallback(
                        "$base/Users/${resolved.userId}/Items/$encodedId",
                        resolved.apiKey,
                        "读取新建歌单详情"
                    ) { it }
                    val itemJson = JSONObject(itemBody)
                    itemJson.put("Overview", cleanOverview)
                    executePlaylistWrite(
                        url = "$base/Items/$encodedId",
                        method = "POST",
                        token = resolved.apiKey,
                        body = itemJson.toString().toRequestBody(jsonMediaType),
                        actionLabel = "更新歌单简介"
                    )
                }
            }
            KtvDiagnosticsLog.info(
                DiagCategory.NETWORK,
                "Jellyfin 已创建歌单「$cleanName」(id=$parsedId, isPublic=$isPublic, 初始曲目=${initialTrackIds.size})"
            )
            JellyfinPlaylist(
                id = parsedId.ifBlank { "pl_${System.currentTimeMillis()}" },
                name = cleanName,
                overview = cleanOverview,
                imageUrl = null,
                songCount = initialTrackIds.size,
                isPublic = isPublic,
                canEdit = true,
                canDelete = true,
                isOwnedByCurrentUser = true
            )
        }
    }

    /**
     * Adds one or more audio items to an existing Jellyfin playlist via POST /Playlists/{id}/Items.
     */
    suspend fun addTracksToPlaylist(
        config: JellyfinConfig,
        playlistId: String,
        trackIds: List<String>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanIds = trackIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            require(cleanIds.isNotEmpty()) { "请选择至少一首歌曲" }
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val url = "$base/Playlists/${URLEncoder.encode(playlistId, "UTF-8")}/Items" +
                "?ids=${URLEncoder.encode(cleanIds.joinToString(","), "UTF-8")}" +
                "&userId=${URLEncoder.encode(resolved.userId, "UTF-8")}"
            executePlaylistWrite(
                url = url,
                method = "POST",
                token = resolved.apiKey,
                body = emptyPostBody,
                actionLabel = "添加歌曲到歌单"
            ).getOrThrow()
            KtvDiagnosticsLog.info(DiagCategory.NETWORK, "Jellyfin 已向歌单($playlistId)添加 ${cleanIds.size} 首歌曲")
        }
    }

    /**
     * Removes a track entry from a Jellyfin playlist via DELETE /Playlists/{id}/Items?entryIds=...
     */
    suspend fun removeTrackFromPlaylist(
        config: JellyfinConfig,
        playlistId: String,
        playlistItemId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val url = "$base/Playlists/${URLEncoder.encode(playlistId, "UTF-8")}/Items" +
                "?entryIds=${URLEncoder.encode(playlistItemId, "UTF-8")}"
            executePlaylistWrite(
                url = url,
                method = "DELETE",
                token = resolved.apiKey,
                body = null,
                actionLabel = "从歌单移除歌曲"
            ).getOrThrow()
            KtvDiagnosticsLog.info(DiagCategory.NETWORK, "Jellyfin 已从歌单($playlistId)移除曲目 entry=$playlistItemId")
        }
    }

    /**
     * Deletes a Jellyfin playlist via DELETE /Items/{playlistId}.
     */
    suspend fun deletePlaylist(
        config: JellyfinConfig,
        playlistId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val url = "$base/Items/${URLEncoder.encode(playlistId, "UTF-8")}"
            executePlaylistWrite(
                url = url,
                method = "DELETE",
                token = resolved.apiKey,
                body = null,
                actionLabel = "删除歌单"
            ).getOrThrow()
            KtvDiagnosticsLog.info(DiagCategory.NETWORK, "Jellyfin 已删除歌单($playlistId)")
        }
    }

    private fun executePlaylistWrite(
        url: String,
        method: String,
        token: String,
        body: okhttp3.RequestBody?,
        actionLabel: String
    ): Result<String> = runCatching {
        fun buildReq(targetUrl: String): Request {
            val builder = Request.Builder().url(targetUrl).applyJellyfinAuth(token)
            return when (method) {
                "POST" -> builder.post(body ?: emptyPostBody).build()
                "DELETE" -> builder.delete().build()
                else -> builder.method(method, body).build()
            }
        }
        client.newCall(buildReq(url)).execute().use { resp ->
            val respBody = resp.body?.string().orEmpty()
            if (resp.isSuccessful) return@runCatching respBody
            if (resp.code == 403) {
                KtvDiagnosticsLog.warn(DiagCategory.NETWORK, "Jellyfin $actionLabel 权限不足 (HTTP 403): ${respBody.take(120)}")
                throw PlaylistPermissionException("没有该歌单的编辑权限（可能为他人共享的只读歌单）")
            }
            if (resp.code == 401) {
                client.newCall(buildReq(appendApiKeyQuery(url, token))).execute().use { retryResp ->
                    val retryBody = retryResp.body?.string().orEmpty()
                    if (retryResp.isSuccessful) return@runCatching retryBody
                    if (retryResp.code == 403) {
                        KtvDiagnosticsLog.warn(DiagCategory.NETWORK, "Jellyfin $actionLabel 权限不足 (HTTP 403): ${retryBody.take(120)}")
                        throw PlaylistPermissionException("没有该歌单的编辑权限（可能为他人共享的只读歌单）")
                    }
                    val detail = retryBody.take(120).ifBlank { "HTTP ${retryResp.code}" }
                    KtvDiagnosticsLog.warn(DiagCategory.NETWORK, "Jellyfin $actionLabel 失败 (HTTP ${retryResp.code}): $detail")
                    error("$actionLabel 失败 (HTTP ${retryResp.code})")
                }
            }
            val detail = respBody.take(120).ifBlank { "HTTP ${resp.code}" }
            KtvDiagnosticsLog.warn(DiagCategory.NETWORK, "Jellyfin $actionLabel 失败 (HTTP ${resp.code}): $detail")
            if (respBody.contains("permission", ignoreCase = true) || respBody.contains("forbidden", ignoreCase = true) || respBody.contains("unauthorized", ignoreCase = true)) {
                throw PlaylistPermissionException("没有该歌单的编辑权限（可能为他人共享的只读歌单）")
            }
            error("$actionLabel 失败 (HTTP ${resp.code})")
        }
    }

    /**
     * Daily recommendations (每日推荐) using Jellyfin Random sorting scoped to active media library.
     */
    suspend fun fetchDailyRecommendations(
        config: JellyfinConfig,
        parentId: String? = null,
        limit: Int = 20
    ): Result<List<JellyfinTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val params = mutableListOf(
                "IncludeItemTypes=Audio,AudioBook",
                "Recursive=true",
                "SortBy=Random",
                "EnableUserData=true",
                "Fields=RunTimeTicks,AlbumId,Artists,Container,HasLyrics,UserData,Overview,Genres,Tags",
                "Limit=$limit"
            )
            if (!parentId.isNullOrBlank()) {
                params.add("ParentId=${URLEncoder.encode(parentId, "UTF-8")}")
            }
            val url = "$base/Users/${resolved.userId}/Items?${params.joinToString("&")}"
            executeAuthedGetWithFallback(url, resolved.apiKey, "获取每日推荐失败") { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                parseTrackList(items, base, resolved.apiKey)
            }
        }
    }

    /**
     * Fetches Audiobook resume items (/Items/Resume) merged with Recently Played tracks.
     */
    suspend fun fetchResumeAndRecent(
        config: JellyfinConfig,
        parentId: String? = null,
        limit: Int = 16
    ): Result<List<JellyfinTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val merged = LinkedHashMap<String, JellyfinTrack>()

            // 1. Resumable items (especially Audiobooks with saved PlaybackPositionTicks)
            runCatching {
                val resumeParams = mutableListOf(
                    "MediaTypes=Audio",
                    "EnableUserData=true",
                    "Fields=RunTimeTicks,AlbumId,Artists,Container,HasLyrics,UserData,Overview,Genres,Tags",
                    "Limit=$limit"
                )
                if (!parentId.isNullOrBlank()) resumeParams.add("ParentId=${URLEncoder.encode(parentId, "UTF-8")}")
                executeAuthedGetWithFallback(
                    "$base/Users/${resolved.userId}/Items/Resume?${resumeParams.joinToString("&")}",
                    resolved.apiKey,
                    "获取续播进度失败"
                ) { body ->
                    val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                    parseTrackList(items, base, resolved.apiKey).forEach { merged[it.id] = it }
                }
            }

            // 2. Recently played audio / audiobooks
            val recentParams = mutableListOf(
                "IncludeItemTypes=Audio,AudioBook",
                "Recursive=true",
                "Filters=IsPlayed",
                "SortBy=DatePlayed",
                "SortOrder=Descending",
                "EnableUserData=true",
                "Fields=RunTimeTicks,AlbumId,Artists,Container,HasLyrics,UserData,Overview,Genres,Tags",
                "Limit=$limit"
            )
            if (!parentId.isNullOrBlank()) recentParams.add("ParentId=${URLEncoder.encode(parentId, "UTF-8")}")
            runCatching {
                executeAuthedGetWithFallback(
                    "$base/Users/${resolved.userId}/Items?${recentParams.joinToString("&")}",
                    resolved.apiKey,
                    "获取最近播放失败"
                ) { body ->
                    val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                    parseTrackList(items, base, resolved.apiKey).forEach { merged.putIfAbsent(it.id, it) }
                }
            }

            merged.values.take(limit)
        }
    }

    /**
     * Fetches Latest Additions (最新入库专辑 / 新书速递) via GET /Users/{userId}/Items/Latest.
     */
    suspend fun fetchLatestAdditions(
        config: JellyfinConfig,
        parentId: String? = null,
        limit: Int = 16
    ): Result<List<JellyfinAlbum>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val params = mutableListOf(
                "IncludeItemTypes=MusicAlbum,AudioBook",
                "Fields=PrimaryImageAspectRatio,ChildCount,Overview,Genres,Tags",
                "Limit=$limit"
            )
            if (!parentId.isNullOrBlank()) params.add("ParentId=${URLEncoder.encode(parentId, "UTF-8")}")
            executeAuthedGetWithFallback(
                "$base/Users/${resolved.userId}/Items/Latest?${params.joinToString("&")}",
                resolved.apiKey,
                "获取最新入库失败"
            ) { body ->
                val arr = JSONArray(body)
                parseAlbumArray(arr, base, resolved.apiKey)
            }
        }
    }

    /**
     * Fetches User's Favorite tracks/audiobooks (我喜欢的音乐).
     * Always passes Recursive=true and defaults to global scope (no ParentId) so favorited songs
     * stay visible across library switches. Supports standard /Users/{userId}/Items?Filters=IsFavorite
     * (Audio + AudioBook and pure Audio) as well as Jellyfin 10.10+ /Items?UserId=...&IsFavorite=true.
     */
    suspend fun fetchFavoriteTracks(
        config: JellyfinConfig,
        parentId: String? = null,
        limit: Int = 200
    ): Result<List<JellyfinTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)

            var lastSuccessEmpty: List<JellyfinTrack>? = null
            var lastError: Throwable? = null
            var sawAuthError = false

            suspend fun tryAllUrls(activeCfg: JellyfinConfig): List<JellyfinTrack>? {
                val urls = buildFavoriteFetchUrls(
                    base = normalizeBaseUrl(activeCfg.serverUrl),
                    userId = activeCfg.userId,
                    parentId = parentId,
                    limit = limit
                )
                for ((idx, url) in urls.withIndex()) {
                    val res = runCatching {
                        executeAuthedGetWithFallback(
                            url,
                            activeCfg.apiKey,
                            "获取我喜欢的曲目失败(#${idx + 1})"
                        ) { body ->
                            val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                            parseTrackList(items, normalizeBaseUrl(activeCfg.serverUrl), activeCfg.apiKey)
                                .map { it.copy(isFavorite = true) }
                        }
                    }
                    val list = res.getOrNull()
                    if (list != null) {
                        if (list.isNotEmpty()) return list
                        if (lastSuccessEmpty == null) lastSuccessEmpty = list
                    } else {
                        val err = res.exceptionOrNull()
                        lastError = err
                        if (err?.message?.contains("HTTP 401") == true) {
                            sawAuthError = true
                        }
                    }
                }
                return null
            }

            tryAllUrls(resolved)?.let { return@runCatching it }

            // If token expired (HTTP 401) and credentials exist, re-authenticate once and retry
            if (sawAuthError && config.username.isNotBlank() && config.password.isNotBlank()) {
                val refreshed = runCatching {
                    authenticateAndTest(config.copy(apiKey = "", userId = "")).getOrThrow().resolvedConfig
                }.getOrNull()
                if (refreshed != null) {
                    lastSuccessEmpty = null
                    lastError = null
                    tryAllUrls(refreshed)?.let { return@runCatching it }
                }
            }

            lastSuccessEmpty?.let { return@runCatching it }
            throw (lastError ?: IllegalStateException("获取我喜欢的曲目失败"))
        }
    }

    /**
     * Jellyfin Instant Mix (私人漫游 / 相似歌曲推荐) via GET /Items/{seedItemId}/InstantMix.
     */
    suspend fun fetchInstantMix(
        config: JellyfinConfig,
        seedItemId: String,
        limit: Int = 25
    ): Result<List<JellyfinTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val url = "$base/Items/${URLEncoder.encode(seedItemId, "UTF-8")}/InstantMix" +
                "?UserId=${resolved.userId}&EnableUserData=true&Fields=RunTimeTicks,AlbumId,Artists,Container,HasLyrics,UserData,Overview&Limit=$limit"
            executeAuthedGetWithFallback(url, resolved.apiKey, "生成相似漫游失败") { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                parseTrackList(items, base, resolved.apiKey)
            }
        }
    }

    /**
     * Marks or unmarks an item as Favorite on the Jellyfin server.
     * Prioritizes the two universally supported standard Jellyfin endpoints:
     * 1. POST/DELETE /Users/{userId}/FavoriteItems/{itemId}
     * 2. POST/DELETE /UserFavoriteItems/{itemId}
     * Followed by /UserFavoriteItems/{itemId}?userId={userId} and /UserItems/{itemId}/UserData.
     * Strictly rejects HTML/SPA proxy fallbacks, verifies persisted IsFavorite in response JSON
     * (or server readback), logs per-endpoint diagnostics, and auto-reauthenticates once on 401.
     */
    suspend fun setItemFavorite(
        config: JellyfinConfig,
        itemId: String,
        favorite: Boolean
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanItemId = itemId.trim()
            require(cleanItemId.isNotEmpty() && !cleanItemId.startsWith("chart_preview:")) {
                "无效的 Jellyfin 曲目 ID，无法写入收藏"
            }

            suspend fun attemptWithResolved(resolved: JellyfinConfig): Pair<Boolean?, Pair<String?, Boolean>> {
                val base = normalizeBaseUrl(resolved.serverUrl)
                val endpoints = buildFavoriteWriteEndpoints(base, resolved.userId, cleanItemId)
                val errors = mutableListOf<String>()
                var sawAuthError = false

                for (ep in endpoints) {
                    val res = executeFavoriteCall(
                        url = ep.url,
                        token = resolved.apiKey,
                        favorite = favorite,
                        useUserDataJson = ep.useUserDataJson,
                        verifyReadBack = { verifyItemFavoriteOnServer(base, resolved.userId, resolved.apiKey, cleanItemId) }
                    )
                    if (res.isSuccess) {
                        val confirmed = res.getOrThrow()
                        KtvDiagnosticsLog.info(
                            DiagCategory.NETWORK,
                            "Jellyfin 收藏同步成功：item=$cleanItemId, isFavorite=$confirmed (${ep.url.substringAfter(base).substringBefore('?')})"
                        )
                        return confirmed to (null to false)
                    }
                    val errText = res.exceptionOrNull()?.message ?: "未知错误"
                    val shortPath = ep.url.substringAfter(base)
                    errors.add("$shortPath -> $errText")
                    if (errText.contains("HTTP 401")) sawAuthError = true
                    KtvDiagnosticsLog.warn(
                        DiagCategory.NETWORK,
                        "Jellyfin 收藏接口尝试失败(${if (favorite) "POST" else "DELETE"} $shortPath, item=$cleanItemId)：$errText"
                    )
                }
                return null to (errors.firstOrNull() to sawAuthError)
            }

            val resolved = ensureResolved(config)
            val (firstOk, firstMeta) = attemptWithResolved(resolved)
            if (firstOk != null) return@runCatching firstOk

            // If 401 occurred and username/password are available, refresh access token once and retry
            if (firstMeta.second && config.username.isNotBlank() && config.password.isNotBlank()) {
                KtvDiagnosticsLog.warn(DiagCategory.NETWORK, "Jellyfin 收藏返回 401，尝试使用账号密码重新鉴权并重试")
                val refreshed = runCatching {
                    authenticateAndTest(config.copy(apiKey = "", userId = "")).getOrThrow().resolvedConfig
                }.getOrNull()
                if (refreshed != null) {
                    val (retryOk, retryMeta) = attemptWithResolved(refreshed)
                    if (retryOk != null) return@runCatching retryOk
                    val retryMsg = retryMeta.first ?: firstMeta.first ?: "更新喜欢状态失败"
                    KtvDiagnosticsLog.error(DiagCategory.NETWORK, "Jellyfin 收藏重鉴权后仍失败(item=$cleanItemId)：$retryMsg")
                    error(retryMsg)
                }
            }

            val msg = firstMeta.first ?: "更新喜欢状态失败"
            KtvDiagnosticsLog.error(DiagCategory.NETWORK, "Jellyfin 收藏同步失败(item=$cleanItemId)：$msg")
            error(msg)
        }
    }

    private fun executeFavoriteCall(
        url: String,
        token: String,
        favorite: Boolean,
        useUserDataJson: Boolean,
        verifyReadBack: () -> Boolean?
    ): Result<Boolean> = runCatching {
        fun buildReq(targetUrl: String, useBareEmptyBody: Boolean = false): Request {
            val b = Request.Builder().url(targetUrl).applyJellyfinAuth(token)
            return when {
                useUserDataJson -> {
                    val payload = JSONObject().put("IsFavorite", favorite).toString()
                    b.post(payload.toRequestBody(jsonMediaType)).build()
                }
                favorite -> b.post(if (useBareEmptyBody) emptyPostBody else emptyJsonPostBody).build()
                else -> b.delete().build()
            }
        }

        fun validateSuccessResponse(code: Int, contentType: String?, body: String): Boolean {
            val trimmed = body.trim()
            val lowerCt = contentType?.lowercase().orEmpty()
            // Guard against reverse proxies returning HTTP 200 HTML (e.g. Jellyfin web SPA index.html)
            if (lowerCt.contains("text/html") || trimmed.startsWith("<")) {
                error("服务端返回 HTML 页面而非 API 响应 (HTTP $code)")
            }
            if (trimmed.isNotEmpty()) {
                val json = runCatching { JSONObject(trimmed) }.getOrNull()
                    ?: error("服务端返回非 JSON 响应 (HTTP $code)")
                val parsedFlag = parseFavoriteFlagFromJson(json)
                if (parsedFlag != null) {
                    if (parsedFlag != favorite) {
                        error("服务端返回 IsFavorite=$parsedFlag，与期望($favorite)不符")
                    }
                    return parsedFlag
                }
            }
            // HTTP 204 or JSON without explicit IsFavorite field: MUST verify readback on server
            val readBack = verifyReadBack()
                ?: error("服务端未返回收藏确认状态，无法校验持久化结果 (HTTP $code)")
            if (readBack != favorite) {
                error("服务端校验状态未生效(当前=$readBack, 期望=$favorite)")
            }
            return readBack
        }

        client.newCall(buildReq(url)).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            val ct = resp.header("Content-Type")
            if (resp.isSuccessful) {
                return@runCatching validateSuccessResponse(resp.code, ct, body)
            }
            // Retry with bare empty body on 400/415 if a proxy/server dislikes Content-Type on empty POST
            if (favorite && !useUserDataJson && (resp.code == 400 || resp.code == 415)) {
                client.newCall(buildReq(url, useBareEmptyBody = true)).execute().use { retryBodyResp ->
                    val rBody = retryBodyResp.body?.string().orEmpty()
                    val rCt = retryBodyResp.header("Content-Type")
                    if (retryBodyResp.isSuccessful) {
                        return@runCatching validateSuccessResponse(retryBodyResp.code, rCt, rBody)
                    }
                }
            }
            if (resp.code == 401) {
                client.newCall(buildReq(appendApiKeyQuery(url, token))).execute().use { retryResp ->
                    val retryBody = retryResp.body?.string().orEmpty()
                    val retryCt = retryResp.header("Content-Type")
                    if (retryResp.isSuccessful) {
                        return@runCatching validateSuccessResponse(retryResp.code, retryCt, retryBody)
                    }
                    val snippet = retryBody.trim().take(80)
                    error(if (snippet.isNotEmpty()) "HTTP ${retryResp.code} ($snippet)" else "HTTP ${retryResp.code}")
                }
            }
            val snippet = body.trim().take(80)
            error(if (snippet.isNotEmpty()) "HTTP ${resp.code} ($snippet)" else "HTTP ${resp.code}")
        }
    }

    private fun verifyItemFavoriteOnServer(
        base: String,
        userId: String,
        token: String,
        itemId: String
    ): Boolean? {
        val encodedId = URLEncoder.encode(itemId, "UTF-8")
        val encodedUser = URLEncoder.encode(userId, "UTF-8")
        // 1. Jellyfin 10.9+ /UserItems/{itemId}/UserData?userId=...
        val userDataVal = runCatching {
            executeAuthedGetWithFallback(
                "$base/UserItems/$encodedId/UserData?userId=$encodedUser",
                token,
                "校验收藏状态失败"
            ) { body ->
                parseFavoriteFlagFromJson(JSONObject(body))
            }
        }.getOrNull()
        if (userDataVal != null) return userDataVal

        // 2. Universal /Users/{userId}/Items/{itemId}?EnableUserData=true&Fields=UserData
        val legacyItemVal = runCatching {
            executeAuthedGetWithFallback(
                "$base/Users/$encodedUser/Items/$encodedId?EnableUserData=true&Fields=UserData",
                token,
                "校验条目收藏状态失败"
            ) { body ->
                val root = JSONObject(body)
                val userData = root.optJSONObject("UserData") ?: root.optJSONObject("userData")
                userData?.let { parseFavoriteFlagFromJson(it) }
            }
        }.getOrNull()
        if (legacyItemVal != null) return legacyItemVal

        // 3. Jellyfin 10.10+ /Items/{itemId}?userId=...&EnableUserData=true&Fields=UserData
        return runCatching {
            executeAuthedGetWithFallback(
                "$base/Items/$encodedId?userId=$encodedUser&EnableUserData=true&Fields=UserData",
                token,
                "校验条目收藏状态失败(10.10+)"
            ) { body ->
                val root = JSONObject(body)
                val userData = root.optJSONObject("UserData") ?: root.optJSONObject("userData")
                userData?.let { parseFavoriteFlagFromJson(it) }
            }
        }.getOrNull()
    }

    /**
     * Reports playback start / progress to Jellyfin so PlayCount, Recently Played,
     * and Audiobook resume timestamps stay synced across devices.
     */
    suspend fun reportPlaybackProgress(
        config: JellyfinConfig,
        itemId: String,
        positionMs: Long,
        isPaused: Boolean,
        isStart: Boolean = false
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val endpoint = if (isStart) "$base/Sessions/Playing" else "$base/Sessions/Playing/Progress"
            val payload = JSONObject().apply {
                put("ItemId", itemId)
                put("PositionTicks", positionMs.coerceAtLeast(0L) * 10_000L)
                put("IsPaused", isPaused)
                put("PlayMethod", "DirectStream")
                put("CanSeek", true)
            }.toString()
            val req = Request.Builder()
                .url(endpoint)
                .applyJellyfinAuth(resolved.apiKey)
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().close()
        }
    }

    suspend fun fetchArtists(
        config: JellyfinConfig,
        parentId: String? = null,
        searchTerm: String? = null,
        limit: Int = 100
    ): Result<List<JellyfinArtist>> =
        fetchArtistsPaged(config, parentId, searchTerm, startIndex = 0, limit = limit).map { it.items }

    suspend fun fetchArtistsPaged(
        config: JellyfinConfig,
        parentId: String? = null,
        searchTerm: String? = null,
        startIndex: Int = 0,
        limit: Int = 120,
        sortBy: String? = null,
        sortOrder: String? = null
    ): Result<JellyfinPage<JellyfinArtist>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val safeStart = startIndex.coerceAtLeast(0)
            val effectiveSortBy = sortBy?.trim()?.takeIf { it.isNotEmpty() } ?: "CommunityRating,SortName"
            val effectiveSortOrder = when {
                sortOrder.equals("Descending", ignoreCase = true) -> "Descending"
                sortOrder.equals("Ascending", ignoreCase = true) -> "Ascending"
                effectiveSortBy.startsWith("CommunityRating", ignoreCase = true) -> "Descending"
                else -> "Ascending"
            }
            val commonParams = mutableListOf(
                "UserId=${resolved.userId}",
                "Recursive=true",
                "SortBy=${URLEncoder.encode(effectiveSortBy, "UTF-8")}",
                "SortOrder=$effectiveSortOrder",
                "Fields=PrimaryImageAspectRatio,Overview,ItemCounts,ChildCount,RecursiveItemCount,CommunityRating",
                "StartIndex=$safeStart",
                "Limit=$limit"
            )
            if (!parentId.isNullOrBlank()) {
                commonParams.add("ParentId=${URLEncoder.encode(parentId, "UTF-8")}")
            }
            if (!searchTerm.isNullOrBlank()) {
                commonParams.add("SearchTerm=${URLEncoder.encode(searchTerm.trim(), "UTF-8")}")
            }
            val query = commonParams.joinToString("&")

            // 1. Primary: /Artists (returns both track & album artists on Jellyfin 10.8–10.11)
            val primary = runCatching {
                executeAuthedGetWithFallback("$base/Artists?$query", resolved.apiKey, "获取歌手列表失败") { body ->
                    val root = JSONObject(body)
                    val items = root.optJSONArray("Items") ?: JSONArray()
                    val parsed = parseArtistArray(items, base, resolved.apiKey)
                    val total = root.optInt("TotalRecordCount", safeStart + parsed.size)
                        .coerceAtLeast(safeStart + parsed.size)
                    JellyfinPage(parsed, total, safeStart)
                }
            }.getOrNull()
            if (primary != null && (primary.items.isNotEmpty() || safeStart > 0)) return@runCatching primary

            // 2. Fallback: /Artists/AlbumArtists
            val albumArtists = runCatching {
                executeAuthedGetWithFallback("$base/Artists/AlbumArtists?$query", resolved.apiKey, "获取专辑歌手失败") { body ->
                    val root = JSONObject(body)
                    val items = root.optJSONArray("Items") ?: JSONArray()
                    val parsed = parseArtistArray(items, base, resolved.apiKey)
                    val total = root.optInt("TotalRecordCount", safeStart + parsed.size)
                        .coerceAtLeast(safeStart + parsed.size)
                    JellyfinPage(parsed, total, safeStart)
                }
            }.getOrNull()
            if (albumArtists != null && albumArtists.items.isNotEmpty()) return@runCatching albumArtists

            // 3. Legacy Items fallback: MusicArtist
            val itemParams = mutableListOf(
                "IncludeItemTypes=MusicArtist",
                "Recursive=true",
                "SortBy=${URLEncoder.encode(effectiveSortBy, "UTF-8")}",
                "SortOrder=$effectiveSortOrder",
                "Fields=PrimaryImageAspectRatio,Overview,ItemCounts,ChildCount,RecursiveItemCount,CommunityRating",
                "StartIndex=$safeStart",
                "Limit=$limit"
            )
            if (!parentId.isNullOrBlank()) itemParams.add("ParentId=${URLEncoder.encode(parentId, "UTF-8")}")
            if (!searchTerm.isNullOrBlank()) itemParams.add("SearchTerm=${URLEncoder.encode(searchTerm.trim(), "UTF-8")}")
            executeAuthedGetWithFallback(
                "$base/Users/${resolved.userId}/Items?${itemParams.joinToString("&")}",
                resolved.apiKey,
                "获取歌手列表失败"
            ) { body ->
                val root = JSONObject(body)
                val items = root.optJSONArray("Items") ?: JSONArray()
                val parsed = parseArtistArray(items, base, resolved.apiKey)
                val total = root.optInt("TotalRecordCount", safeStart + parsed.size)
                    .coerceAtLeast(safeStart + parsed.size)
                JellyfinPage(parsed, total, safeStart)
            }
        }
    }

    suspend fun fetchAlbums(
        config: JellyfinConfig,
        parentId: String? = null,
        artistId: String? = null,
        searchTerm: String? = null,
        limit: Int = 80
    ): Result<List<JellyfinAlbum>> =
        fetchAlbumsPaged(config, parentId, artistId, searchTerm, includeFolders = false, startIndex = 0, limit = limit)
            .map { it.items }

    suspend fun fetchAlbumsPaged(
        config: JellyfinConfig,
        parentId: String? = null,
        artistId: String? = null,
        searchTerm: String? = null,
        includeFolders: Boolean = false,
        startIndex: Int = 0,
        limit: Int = 100,
        sortBy: String? = null,
        sortOrder: String? = null
    ): Result<JellyfinPage<JellyfinAlbum>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val safeStart = startIndex.coerceAtLeast(0)
            val effectiveSortBy = sortBy?.trim()?.takeIf { it.isNotEmpty() }
                ?: if (includeFolders) "DateCreated,SortName" else "CommunityRating,SortName"
            val effectiveSortOrder = when {
                sortOrder.equals("Ascending", ignoreCase = true) -> "Ascending"
                sortOrder.equals("Descending", ignoreCase = true) -> "Descending"
                effectiveSortBy.startsWith("SortName", ignoreCase = true) -> "Ascending"
                else -> "Descending"
            }

            fun queryContainers(itemTypes: String, recursive: Boolean): JellyfinPage<JellyfinAlbum> {
                val params = mutableListOf(
                    "IncludeItemTypes=$itemTypes",
                    "Recursive=$recursive",
                    "SortBy=${URLEncoder.encode(effectiveSortBy, "UTF-8")}",
                    "SortOrder=$effectiveSortOrder",
                    "Fields=PrimaryImageAspectRatio,ChildCount,Overview,Genres,Tags,CommunityRating",
                    "StartIndex=$safeStart",
                    "Limit=$limit"
                )
                if (!parentId.isNullOrBlank() && artistId.isNullOrBlank()) {
                    params.add("ParentId=${URLEncoder.encode(parentId, "UTF-8")}")
                }
                if (!artistId.isNullOrBlank()) {
                    params.add("ArtistIds=${URLEncoder.encode(artistId, "UTF-8")}")
                }
                if (!searchTerm.isNullOrBlank()) {
                    params.add("SearchTerm=${URLEncoder.encode(searchTerm.trim(), "UTF-8")}")
                }
                val url = "$base/Users/${resolved.userId}/Items?${params.joinToString("&")}"
                return executeAuthedGetWithFallback(url, resolved.apiKey, "获取 Jellyfin 专辑失败") { body ->
                    val root = JSONObject(body)
                    val items = root.optJSONArray("Items") ?: JSONArray()
                    val parsed = parseAlbumArray(items, base, resolved.apiKey)
                    val total = root.optInt("TotalRecordCount", safeStart + parsed.size)
                        .coerceAtLeast(safeStart + parsed.size)
                    JellyfinPage(parsed, total, safeStart)
                }
            }

            val primaryTypes = if (includeFolders && artistId.isNullOrBlank()) "MusicAlbum,Book" else "MusicAlbum"
            val primary = queryContainers(primaryTypes, recursive = true)
            if (primary.items.isNotEmpty() || !includeFolders || !artistId.isNullOrBlank()) {
                return@runCatching primary
            }
            // Audiobook libraries organized by folders (Books collectionType): show top-level book folders
            val folderRecursive = !searchTerm.isNullOrBlank() || parentId.isNullOrBlank()
            runCatching { queryContainers("Folder,Book,MusicAlbum", recursive = folderRecursive) }
                .getOrDefault(primary)
        }
    }

    suspend fun fetchTrackById(
        config: JellyfinConfig,
        itemId: String
    ): Result<JellyfinTrack?> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanId = itemId.trim()
            if (cleanId.isEmpty()) return@runCatching null
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val encodedId = URLEncoder.encode(cleanId, "UTF-8").replace("+", "%20")
            val fields = "RunTimeTicks,AlbumId,ParentId,Artists,Container,HasLyrics,UserData,Overview,Genres,Tags,CommunityRating"
            val url = "$base/Users/${resolved.userId}/Items/$encodedId?Fields=$fields"
            val req = authedGet(url, resolved.apiKey)
            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) return@runCatching null
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful || body.isBlank()) {
                    return@runCatching null
                }
                val itemObj = JSONObject(body)
                parseTrackList(JSONArray().put(itemObj), base, resolved.apiKey).firstOrNull()
            }
        }
    }

    suspend fun fetchTracks(
        config: JellyfinConfig,
        parentId: String? = null,
        albumId: String? = null,
        artistId: String? = null,
        searchTerm: String? = null,
        limit: Int = 150
    ): Result<List<JellyfinTrack>> =
        fetchTracksPaged(config, parentId, albumId, artistId, searchTerm, startIndex = 0, limit = limit)
            .map { it.items }

    suspend fun fetchTracksPaged(
        config: JellyfinConfig,
        parentId: String? = null,
        albumId: String? = null,
        artistId: String? = null,
        searchTerm: String? = null,
        startIndex: Int = 0,
        limit: Int = 150,
        sortOrder: String = "Ascending",
        sortBy: String? = null
    ): Result<JellyfinPage<JellyfinTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val safeStart = startIndex.coerceAtLeast(0)
            val cleanTerm = searchTerm?.trim()?.takeIf { it.isNotEmpty() }
            val safeOrder = if (sortOrder.equals("Descending", ignoreCase = true)) "Descending" else "Ascending"

            val params = mutableListOf(
                "IncludeItemTypes=Audio,AudioBook",
                "Recursive=true",
                "EnableUserData=true",
                "Fields=RunTimeTicks,AlbumId,ParentId,Artists,Container,HasLyrics,UserData,Overview,Genres,Tags,CommunityRating",
                "StartIndex=$safeStart",
                "Limit=$limit",
                "SortOrder=$safeOrder"
            )
            val effectiveParent = when {
                !albumId.isNullOrBlank() -> albumId
                !artistId.isNullOrBlank() -> null
                else -> parentId?.takeIf { it.isNotBlank() }
            }
            if (effectiveParent != null) {
                params.add("ParentId=${URLEncoder.encode(effectiveParent, "UTF-8")}")
            }
            if (!artistId.isNullOrBlank()) {
                params.add("ArtistIds=${URLEncoder.encode(artistId, "UTF-8")}")
            }
            val effectiveSortBy = sortBy?.trim()?.takeIf { it.isNotEmpty() } ?: if (!albumId.isNullOrBlank()) {
                "ParentIndexNumber,IndexNumber,SortName"
            } else {
                "SortName"
            }
            params.add("SortBy=${URLEncoder.encode(effectiveSortBy, "UTF-8")}")
            if (cleanTerm != null) {
                params.add("SearchTerm=${URLEncoder.encode(cleanTerm, "UTF-8")}")
            }

            val query = params.joinToString("&")
            val primaryPage = executeAuthedGetWithFallback(
                "$base/Users/${resolved.userId}/Items?$query",
                resolved.apiKey,
                "获取 Jellyfin 曲目失败"
            ) { body ->
                val root = JSONObject(body)
                val items = root.optJSONArray("Items") ?: JSONArray()
                val parsed = parseTrackList(items, base, resolved.apiKey)
                val total = root.optInt("TotalRecordCount", safeStart + parsed.size)
                    .coerceAtLeast(safeStart + parsed.size)
                JellyfinPage(parsed, total, safeStart)
            }

            if (primaryPage.items.isNotEmpty() || cleanTerm == null || safeStart > 0) {
                return@runCatching primaryPage
            }

            // Fallback 1: Jellyfin 10.10+ root /Items?UserId=...&SearchTerm=...
            val modernPage = runCatching {
                executeAuthedGetWithFallback(
                    "$base/Items?UserId=${URLEncoder.encode(resolved.userId, "UTF-8")}&$query",
                    resolved.apiKey,
                    "获取 Jellyfin 搜索曲目失败(10.10+)"
                ) { body ->
                    val root = JSONObject(body)
                    val items = root.optJSONArray("Items") ?: JSONArray()
                    val parsed = parseTrackList(items, base, resolved.apiKey)
                    val total = root.optInt("TotalRecordCount", parsed.size).coerceAtLeast(parsed.size)
                    JellyfinPage(parsed, total, 0)
                }
            }.getOrNull()
            if (modernPage != null && modernPage.items.isNotEmpty()) {
                return@runCatching modernPage
            }

            // Fallback 2: Jellyfin /Search/Hints (matches audiobook chapters/albums/paths even when Items SearchTerm misses)
            val hintPage = runCatching {
                searchTracksViaHints(
                    base = base,
                    userId = resolved.userId,
                    token = resolved.apiKey,
                    parentId = effectiveParent,
                    searchTerm = cleanTerm,
                    limit = limit.coerceAtMost(100)
                )
            }.getOrNull()
            if (hintPage != null && hintPage.items.isNotEmpty()) {
                return@runCatching hintPage
            }

            primaryPage
        }
    }

    /**
     * Lightweight autocomplete suggestions for the Step-1 search transit list.
     * Scoped strictly to the active Jellyfin media library (Music vs Audiobook).
     */
    suspend fun fetchSearchSuggestions(
        config: JellyfinConfig,
        query: String,
        parentId: String? = null,
        isAudiobookLibrary: Boolean = false,
        limit: Int = 12
    ): Result<List<MusicSearchSuggestion>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            if (clean.isEmpty()) return@runCatching emptyList()
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val results = mutableListOf<MusicSearchSuggestion>()
            val seenKeys = HashSet<String>()

            fun addSuggestion(item: MusicSearchSuggestion) {
                val key = "${item.keyword.lowercase()}::${item.directAlbum?.id.orEmpty()}"
                if (item.keyword.isNotBlank() && seenKeys.add(key)) {
                    results.add(item)
                }
            }

            if (isAudiobookLibrary) {
                // Prioritize matching audiobook books/folders first so user can jump straight to book detail
                val books = runCatching {
                    fetchAlbumsPaged(
                        config = resolved,
                        parentId = parentId,
                        searchTerm = clean,
                        includeFolders = true,
                        startIndex = 0,
                        limit = 8
                    ).getOrNull()?.items.orEmpty()
                }.getOrDefault(emptyList())
                books.forEach { book ->
                    addSuggestion(
                        MusicSearchSuggestion(
                            keyword = book.name,
                            subtitle = listOfNotNull(
                                book.artist.takeIf { it.isNotBlank() && it != "未知艺术家" },
                                book.songCount.takeIf { it > 0 }?.let { "共 $it 集" }
                            ).joinToString(" · "),
                            typeBadge = "有声书",
                            directAlbum = book
                        )
                    )
                }
                if (results.size < limit) {
                    val epHints = runCatching {
                        fetchTracksPaged(
                            config = resolved,
                            parentId = parentId,
                            searchTerm = clean,
                            startIndex = 0,
                            limit = (limit - results.size).coerceAtLeast(4)
                        ).getOrNull()?.items.orEmpty()
                    }.getOrDefault(emptyList())
                    epHints.forEach { ep ->
                        addSuggestion(
                            MusicSearchSuggestion(
                                keyword = ep.title,
                                subtitle = ep.album.ifBlank { ep.artist },
                                typeBadge = "分集"
                            )
                        )
                    }
                }
            } else {
                // Music library: fast Search/Hints first, supplemented by exact track/artist/album names
                val hintParams = mutableListOf(
                    "UserId=${URLEncoder.encode(resolved.userId, "UTF-8")}",
                    "SearchTerm=${URLEncoder.encode(clean, "UTF-8")}",
                    "IncludeItemTypes=Audio,MusicArtist,MusicAlbum",
                    "Limit=$limit"
                )
                if (!parentId.isNullOrBlank()) {
                    hintParams.add("ParentId=${URLEncoder.encode(parentId, "UTF-8")}")
                }
                runCatching {
                    executeAuthedGetWithFallback(
                        "$base/Search/Hints?${hintParams.joinToString("&")}",
                        resolved.apiKey,
                        "获取搜索联想失败"
                    ) { body ->
                        val hints = JSONObject(body).optJSONArray("SearchHints") ?: JSONArray()
                        for (i in 0 until hints.length()) {
                            val obj = hints.optJSONObject(i) ?: continue
                            val name = obj.optString("Name").trim()
                            if (name.isEmpty()) continue
                            val type = obj.optString("Type", "")
                            val artistsArr = obj.optJSONArray("Artists")
                            val artistName = artistsArr?.optString(0).orEmpty()
                                .ifBlank { obj.optString("AlbumArtist", "") }
                            val badge = when (type) {
                                "MusicArtist" -> "歌手"
                                "MusicAlbum" -> "专辑"
                                else -> "歌曲"
                            }
                            addSuggestion(
                                MusicSearchSuggestion(
                                    keyword = name,
                                    subtitle = artistName,
                                    typeBadge = badge
                                )
                            )
                        }
                    }
                }
                if (results.size < 4) {
                    val tracks = runCatching {
                        fetchTracksPaged(
                            config = resolved,
                            parentId = parentId,
                            searchTerm = clean,
                            startIndex = 0,
                            limit = 8
                        ).getOrNull()?.items.orEmpty()
                    }.getOrDefault(emptyList())
                    tracks.forEach { tr ->
                        addSuggestion(
                            MusicSearchSuggestion(
                                keyword = tr.title,
                                subtitle = tr.artist,
                                typeBadge = "歌曲"
                            )
                        )
                    }
                }
            }

            results.take(limit)
        }
    }

    /**
     * Resolves the exact 0-based ascending offset of [targetTrack] inside [albumId]
     * so playback queues built from in-book search or reversed views ALWAYS play forward
     * in exact book order (e.g., 258 -> 259 -> 260 -> ... -> 4000).
     */
    suspend fun resolveTrackAscendingOffset(
        config: JellyfinConfig,
        albumId: String,
        targetTrack: JellyfinTrack,
        totalCount: Int
    ): Int = withContext(Dispatchers.IO) {
        val resolved = runCatching { ensureResolved(config) }.getOrNull() ?: return@withContext 0
        val base = normalizeBaseUrl(resolved.serverUrl)
        val safeTotal = totalCount.coerceAtLeast(1)

        fun queryIdWindow(startIndex: Int, limit: Int): List<String> {
            val url = "$base/Users/${resolved.userId}/Items" +
                "?IncludeItemTypes=Audio,AudioBook&Recursive=true" +
                "&ParentId=${URLEncoder.encode(albumId, "UTF-8")}" +
                "&SortBy=ParentIndexNumber,IndexNumber,SortName&SortOrder=Ascending" +
                "&StartIndex=${startIndex.coerceAtLeast(0)}&Limit=$limit"
            return runCatching {
                executeAuthedGetWithFallback(url, resolved.apiKey, "定位有声书集数位置失败") { body ->
                    val arr = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                    List(arr.length()) { i -> arr.optJSONObject(i)?.optString("Id").orEmpty() }
                }
            }.getOrDefault(emptyList())
        }

        // 1. Smart probe near IndexNumber or first numeric token in title (handles intro/trailer offset cleanly)
        val titleNumHint = Regex("""(\d{1,5})""").find(targetTrack.title)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val guessNum = targetTrack.indexNumber?.takeIf { it > 0 } ?: titleNumHint
        if (guessNum != null) {
            val probeStart = (guessNum - 25).coerceAtLeast(0).coerceAtMost((safeTotal - 1).coerceAtLeast(0))
            val probeIds = queryIdWindow(probeStart, limit = 80)
            val hit = probeIds.indexOf(targetTrack.id)
            if (hit >= 0) return@withContext probeStart + hit
        }

        // 2. Fallback compact ID scan in batches of 500 (at most 8 fast JSON calls for 4,000 episodes)
        var cursor = 0
        val batchSize = 500
        while (cursor < safeTotal && cursor < 20_000) {
            val ids = queryIdWindow(cursor, batchSize)
            if (ids.isEmpty()) break
            val hit = ids.indexOf(targetTrack.id)
            if (hit >= 0) return@withContext cursor + hit
            if (ids.size < batchSize) break
            cursor += ids.size
        }
        0
    }

    private fun searchTracksViaHints(
        base: String,
        userId: String,
        token: String,
        parentId: String?,
        searchTerm: String,
        limit: Int
    ): JellyfinPage<JellyfinTrack> {
        val hintParams = mutableListOf(
            "UserId=${URLEncoder.encode(userId, "UTF-8")}",
            "SearchTerm=${URLEncoder.encode(searchTerm, "UTF-8")}",
            "IncludeItemTypes=Audio,AudioBook",
            "Limit=$limit"
        )
        if (!parentId.isNullOrBlank()) {
            hintParams.add("ParentId=${URLEncoder.encode(parentId, "UTF-8")}")
        }
        val hintIds = executeAuthedGetWithFallback(
            "$base/Search/Hints?${hintParams.joinToString("&")}",
            token,
            "获取 Jellyfin 搜索提示失败"
        ) { body ->
            val root = JSONObject(body)
            val hints = root.optJSONArray("SearchHints") ?: JSONArray()
            buildList {
                for (i in 0 until hints.length()) {
                    val obj = hints.optJSONObject(i) ?: continue
                    val id = obj.optString("Id").ifBlank { obj.optString("ItemId") }.trim()
                    if (id.isNotEmpty()) add(id)
                }
            }.distinct()
        }
        if (hintIds.isEmpty()) return JellyfinPage(emptyList(), 0, 0)

        val idsParam = URLEncoder.encode(hintIds.take(100).joinToString(","), "UTF-8")
        return executeAuthedGetWithFallback(
            "$base/Users/${URLEncoder.encode(userId, "UTF-8")}/Items?Ids=$idsParam&EnableUserData=true" +
                "&Fields=RunTimeTicks,AlbumId,ParentId,Artists,Container,HasLyrics,UserData,Overview",
            token,
            "加载搜索命中曲目失败"
        ) { body ->
            val root = JSONObject(body)
            val items = root.optJSONArray("Items") ?: JSONArray()
            val parsed = parseTrackList(items, base, token)
            JellyfinPage(parsed, parsed.size, 0)
        }
    }

    internal fun parseArtistArray(items: JSONArray, base: String, token: String): List<JellyfinArtist> {
        val list = mutableListOf<JellyfinArtist>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val id = obj.optString("Id")
            val name = obj.optString("Name", "").trim()
            if (id.isBlank() || name.isBlank()) continue
            val hasImg = obj.optJSONObject("ImageTags")?.has("Primary") == true
            val itemCounts = obj.optJSONObject("ItemCounts")
            val albumCount = obj.optInt("AlbumCount", 0).takeIf { it > 0 }
                ?: itemCounts?.optInt("AlbumCount", 0)?.takeIf { it > 0 }
                ?: 0
            val songCount = obj.optInt("SongCount", 0).takeIf { it > 0 }
                ?: itemCounts?.optInt("SongCount", 0)?.takeIf { it > 0 }
                ?: obj.optInt("RecursiveItemCount", 0).takeIf { it > 0 }
                ?: obj.optInt("ChildCount", 0).takeIf { it > 0 }
                ?: 0
            val communityRating = parseItemRating(obj)
            list.add(
                JellyfinArtist(
                    id = id,
                    name = name,
                    imageUrl = if (hasImg) buildImageUrl(base, id, token, maxWidth = 420) else null,
                    albumCount = albumCount,
                    songCount = songCount,
                    overview = obj.optString("Overview", "").trim(),
                    communityRating = communityRating
                )
            )
        }
        return list
    }

    private fun parseItemRating(obj: JSONObject): Double? {
        val community = obj.optDouble("CommunityRating", Double.NaN)
        if (!community.isNaN() && community > 0.0) return community
        val critic = obj.optDouble("CriticRating", Double.NaN)
        if (!critic.isNaN() && critic > 0.0) return critic
        return null
    }

    suspend fun fetchTrackLyrics(config: JellyfinConfig, itemId: String): List<SubtitleCue> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            executeAuthedGetWithFallback(
                "$base/Audio/$itemId/Lyrics",
                resolved.apiKey,
                "获取歌词失败"
            ) { body ->
                val arr = JSONObject(body).optJSONArray("Lyrics") ?: return@executeAuthedGetWithFallback emptyList()
                val rawCues = mutableListOf<Pair<Long, String>>()
                for (i in 0 until arr.length()) {
                    val line = arr.optJSONObject(i) ?: continue
                    val text = line.optString("Text").trim()
                    if (text.isEmpty()) continue
                    val startTicks = line.optLong("Start", -1L)
                    val startMs = if (startTicks >= 0L) startTicks / 10_000L else (i * 3500L)
                    rawCues.add(startMs to text)
                }
                rawCues.mapIndexed { idx, (startMs, text) ->
                    val endMs = rawCues.getOrNull(idx + 1)?.first ?: (startMs + 5000L)
                    SubtitleCue(startMs = startMs, endMs = endMs.coerceAtLeast(startMs + 500L), text = text)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseStringArrayField(obj: JSONObject, key: String): List<String> {
        val arr = obj.optJSONArray(key) ?: return emptyList()
        val raw = buildList {
            for (i in 0 until arr.length()) {
                val value = arr.optString(i).trim()
                if (value.isNotEmpty()) add(value)
            }
        }
        return com.example.data.model.splitJellyfinMetadataValues(raw)
    }

    private fun parseAlbumArray(items: JSONArray, base: String, token: String): List<JellyfinAlbum> = buildList {
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val id = obj.optString("Id")
            if (id.isBlank()) continue
            val name = obj.optString("Name", "未知专辑")
            val albumArtist = obj.optString("AlbumArtist").ifBlank {
                obj.optJSONArray("Artists")?.optString(0).orEmpty()
            }.ifBlank { "未知艺术家" }
            val year = obj.optInt("ProductionYear", 0).takeIf { it > 0 }
            val hasImg = obj.optJSONObject("ImageTags")?.has("Primary") == true
            val genres = parseStringArrayField(obj, "Genres")
            val tags = parseStringArrayField(obj, "Tags")
            val communityRating = parseItemRating(obj)
            add(
                JellyfinAlbum(
                    id = id,
                    name = name,
                    artist = albumArtist,
                    year = year,
                    imageUrl = if (hasImg) buildImageUrl(base, id, token) else null,
                    songCount = obj.optInt("ChildCount", 0),
                    itemType = obj.optString("Type", "MusicAlbum"),
                    overview = obj.optString("Overview", "").trim(),
                    genres = genres,
                    tags = tags,
                    communityRating = communityRating
                )
            )
        }
    }

    internal fun parseTrackList(items: JSONArray, base: String, token: String): List<JellyfinTrack> {
        val authHeader = buildEmbyAuthHeader(token)
        return buildList {
            for (i in 0 until items.length()) {
                val obj = items.optJSONObject(i) ?: continue
                val id = obj.optString("Id")
                if (id.isBlank()) continue
                val title = obj.optString("Name", "未知曲目")
                val artistsArr = obj.optJSONArray("Artists")
                val artist = buildString {
                    if (artistsArr != null && artistsArr.length() > 0) {
                        for (a in 0 until artistsArr.length()) {
                            if (a > 0) append(" / ")
                            append(artistsArr.optString(a))
                        }
                    }
                }.ifBlank { obj.optString("AlbumArtist", "未知艺术家") }

                val album = obj.optString("Album", "")
                val itemAlbumId = obj.optString("AlbumId").takeIf { it.isNotBlank() }
                    ?: obj.optString("ParentId").takeIf { it.isNotBlank() }
                val ticks = obj.optLong("RunTimeTicks", 0L)
                val durationMs = if (ticks > 0L) ticks / 10_000L else 0L
                val hasPrimary = obj.optJSONObject("ImageTags")?.has("Primary") == true
                val hasAlbumTag = obj.optString("AlbumPrimaryImageTag").isNotBlank()
                val imgId = when {
                    hasPrimary -> id
                    hasAlbumTag && itemAlbumId != null -> itemAlbumId
                    else -> null
                }
                val userData = obj.optJSONObject("UserData")
                val isFavorite = userData?.optBoolean("IsFavorite", false) ?: false
                val playCount = userData?.optInt("PlayCount", 0) ?: 0
                val resumeTicks = userData?.optLong("PlaybackPositionTicks", 0L) ?: 0L
                val resumeMs = if (resumeTicks > 0L) resumeTicks / 10_000L else 0L
                val itemType = obj.optString("Type", "Audio")
                val indexNumber = obj.optInt("IndexNumber", -1).takeIf { it > 0 }
                val parentIndexNumber = obj.optInt("ParentIndexNumber", -1).takeIf { it > 0 }
                val genres = parseStringArrayField(obj, "Genres")
                val tags = parseStringArrayField(obj, "Tags")
                val communityRating = parseItemRating(obj)

                add(
                    JellyfinTrack(
                        id = id,
                        title = title,
                        artist = artist,
                        album = album,
                        albumId = itemAlbumId,
                        durationMs = durationMs,
                        imageUrl = imgId?.let { buildImageUrl(base, it, token, maxWidth = 360) },
                        streamUrl = buildStreamUrl(base, id, token),
                        authHeader = authHeader,
                        container = obj.optString("Container").takeIf { it.isNotBlank() },
                        hasLyrics = obj.optBoolean("HasLyrics", false),
                        itemType = itemType,
                        isFavorite = isFavorite,
                        playCount = playCount,
                        playbackPositionMs = resumeMs,
                        overview = obj.optString("Overview", "").trim(),
                        playlistItemId = obj.optString("PlaylistItemId").takeIf { it.isNotBlank() },
                        indexNumber = indexNumber,
                        parentIndexNumber = parentIndexNumber,
                        genres = genres,
                        tags = tags,
                        communityRating = communityRating
                    )
                )
            }
        }
    }

    // ==================== Jellyfin Video / Movies / TV Shows API ====================

    suspend fun fetchVideoLibraries(config: JellyfinConfig): Result<List<JellyfinVideoLibrary>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val url = "$base/Users/${resolved.userId}/Views"
            executeAuthedGetWithFallback(url, resolved.apiKey, "获取 Jellyfin 影视库失败") { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                val result = mutableListOf<JellyfinVideoLibrary>()
                val videoTypes = setOf("movies", "tvshows", "homevideos", "musicvideos", "boxsets", "mixed", "")
                for (i in 0 until items.length()) {
                    val obj = items.optJSONObject(i) ?: continue
                    val id = obj.optString("Id")
                    val name = obj.optString("Name", "").trim()
                    if (id.isBlank() || name.isBlank()) continue
                    val colType = obj.optString("CollectionType", "").lowercase()
                    if (colType in setOf("music", "books", "audiobooks", "playlists", "photos")) continue
                    if (colType in videoTypes) {
                        val hasImg = obj.optJSONObject("ImageTags")?.has("Primary") == true
                        result.add(
                            JellyfinVideoLibrary(
                                id = id,
                                name = name,
                                collectionType = colType.ifBlank { "movies" },
                                imageUrl = if (hasImg) buildImageUrl(base, id, resolved.apiKey, maxWidth = 480) else null
                            )
                        )
                    }
                }
                result
            }
        }
    }

    suspend fun fetchVideoItems(
        config: JellyfinConfig,
        parentId: String? = null,
        searchTerm: String? = null,
        includeTypes: String = "Movie,Series,Video,MusicVideo",
        limit: Int = 80
    ): Result<List<JellyfinVideoItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val params = mutableListOf(
                "IncludeItemTypes=$includeTypes",
                "Recursive=true",
                "SortBy=DateCreated,SortName",
                "SortOrder=Descending",
                "Fields=Overview,RunTimeTicks,UserData,ProductionYear,CommunityRating,Container,BackdropImageTags,SeriesName",
                "Limit=$limit"
            )
            if (!parentId.isNullOrBlank()) {
                params.add("ParentId=${URLEncoder.encode(parentId, "UTF-8")}")
            }
            if (!searchTerm.isNullOrBlank()) {
                params.add("SearchTerm=${URLEncoder.encode(searchTerm.trim(), "UTF-8")}")
            }
            val url = "$base/Users/${resolved.userId}/Items?${params.joinToString("&")}"
            executeAuthedGetWithFallback(url, resolved.apiKey, "获取 Jellyfin 影视列表失败") { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                parseVideoItems(items, base, resolved.apiKey)
            }
        }
    }

    suspend fun fetchResumeVideoItems(
        config: JellyfinConfig,
        limit: Int = 20
    ): Result<List<JellyfinVideoItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val url = "$base/Users/${resolved.userId}/Items/Resume?MediaTypes=Video&Limit=$limit&Fields=Overview,RunTimeTicks,UserData,ProductionYear,CommunityRating,Container,SeriesName"
            executeAuthedGetWithFallback(url, resolved.apiKey, "获取 Jellyfin 继续观看失败") { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                parseVideoItems(items, base, resolved.apiKey)
            }
        }
    }

    suspend fun fetchSeriesSeasons(
        config: JellyfinConfig,
        seriesId: String
    ): Result<List<JellyfinVideoItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val url = "$base/Shows/${URLEncoder.encode(seriesId, "UTF-8")}/Seasons?UserId=${URLEncoder.encode(resolved.userId, "UTF-8")}&Fields=Overview,UserData"
            executeAuthedGetWithFallback(url, resolved.apiKey, "获取剧集季列表失败") { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                parseVideoItems(items, base, resolved.apiKey)
            }
        }
    }

    suspend fun fetchSeasonEpisodes(
        config: JellyfinConfig,
        seriesId: String,
        seasonId: String? = null
    ): Result<List<JellyfinVideoItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val params = mutableListOf(
                "UserId=${URLEncoder.encode(resolved.userId, "UTF-8")}",
                "Fields=Overview,RunTimeTicks,UserData,Container,SeriesName"
            )
            if (!seasonId.isNullOrBlank()) {
                params.add("SeasonId=${URLEncoder.encode(seasonId, "UTF-8")}")
            }
            val url = "$base/Shows/${URLEncoder.encode(seriesId, "UTF-8")}/Episodes?${params.joinToString("&")}"
            executeAuthedGetWithFallback(url, resolved.apiKey, "获取剧集分集失败") { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                parseVideoItems(items, base, resolved.apiKey)
            }
        }
    }

    suspend fun fetchVideoItemDetail(
        config: JellyfinConfig,
        itemId: String
    ): Result<JellyfinVideoItem> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val url = "$base/Users/${resolved.userId}/Items/${URLEncoder.encode(itemId, "UTF-8")}"
            executeAuthedGetWithFallback(url, resolved.apiKey, "获取影视详情失败") { body ->
                val obj = JSONObject(body)
                parseSingleVideoItem(obj, base, resolved.apiKey)
                    ?: error("无法解析 Jellyfin 影视条目")
            }
        }
    }

    private fun parseVideoItems(items: JSONArray, base: String, token: String): List<JellyfinVideoItem> {
        val list = mutableListOf<JellyfinVideoItem>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            parseSingleVideoItem(obj, base, token)?.let(list::add)
        }
        return list
    }

    private fun parseSingleVideoItem(obj: JSONObject, base: String, token: String): JellyfinVideoItem? {
        val id = obj.optString("Id")
        if (id.isBlank()) return null
        val authHeader = buildEmbyAuthHeader(token)
        val title = obj.optString("Name", "未命名视频").trim().ifEmpty { "未命名视频" }
        val itemType = obj.optString("Type", "Movie")
        val ticks = obj.optLong("RunTimeTicks", 0L)
        val durationMs = if (ticks > 0L) ticks / 10_000L else 0L
        val userData = obj.optJSONObject("UserData")
        val resumeTicks = userData?.optLong("PlaybackPositionTicks", 0L) ?: 0L
        val resumeMs = if (resumeTicks > 0L) resumeTicks / 10_000L else 0L

        val hasPrimary = obj.optJSONObject("ImageTags")?.has("Primary") == true
        val seriesId = obj.optString("SeriesId").takeIf { it.isNotBlank() }
        val imgId = when {
            hasPrimary -> id
            seriesId != null -> seriesId
            else -> null
        }
        val backdropTags = obj.optJSONArray("BackdropImageTags")
        val backdropId = when {
            backdropTags != null && backdropTags.length() > 0 -> id
            seriesId != null -> seriesId
            else -> null
        }

        val ratingRaw = obj.optDouble("CommunityRating", -1.0)
        val rating = if (ratingRaw > 0.0) ratingRaw.toFloat() else null
        val year = obj.optInt("ProductionYear", 0).takeIf { it > 0 }
        val seasonNum = obj.optInt("ParentIndexNumber", -1).takeIf { it >= 0 }
        val episodeNum = obj.optInt("IndexNumber", -1).takeIf { it >= 0 }

        return JellyfinVideoItem(
            id = id,
            title = title,
            originalTitle = obj.optString("OriginalTitle", "").trim(),
            itemType = itemType,
            seriesId = seriesId,
            seriesName = obj.optString("SeriesName").takeIf { it.isNotBlank() },
            seasonId = obj.optString("SeasonId").takeIf { it.isNotBlank() },
            seasonName = obj.optString("SeasonName").takeIf { it.isNotBlank() },
            seasonNumber = seasonNum,
            episodeNumber = episodeNum,
            year = year,
            communityRating = rating,
            durationMs = durationMs,
            playbackPositionMs = resumeMs,
            overview = obj.optString("Overview", "").trim(),
            imageUrl = imgId?.let { buildImageUrl(base, it, token, maxWidth = 480) },
            backdropUrl = backdropId?.let { buildBackdropUrl(base, it, token, maxWidth = 960) },
            streamUrl = buildVideoStreamUrl(base, id, token),
            authHeader = authHeader,
            container = obj.optString("Container").takeIf { it.isNotBlank() }
        )
    }

    private suspend fun ensureResolved(config: JellyfinConfig): JellyfinConfig {
        if (config.apiKey.isNotBlank() && config.userId.isNotBlank()) return config
        return authenticateAndTest(config).getOrThrow().resolvedConfig
    }

    internal data class FavoriteWriteEndpoint(
        val url: String,
        val useUserDataJson: Boolean = false
    )

    companion object {
        internal fun normalizeUuid(raw: String?): String =
            raw.orEmpty().trim().replace("-", "").lowercase()

        /**
         * Builds an authenticated Jellyfin Primary image URL for an item or album,
         * optionally appending `tag` for HTTP cache busting.
         */
        fun buildPrimaryImageUrl(
            config: JellyfinConfig,
            itemId: String,
            imageTag: String? = null,
            maxWidth: Int = 360
        ): String? {
            val cleanBase = config.serverUrl.trim().trimEnd('/')
            val cleanId = itemId.trim()
            if (cleanBase.isEmpty() || cleanId.isEmpty()) return null
            if (!cleanBase.startsWith("http://", ignoreCase = true) &&
                !cleanBase.startsWith("https://", ignoreCase = true)
            ) {
                return null
            }
            val encodedId = URLEncoder.encode(cleanId, "UTF-8")
            val token = config.apiKey.trim()
            val tagPart = imageTag?.trim()?.takeIf { it.isNotEmpty() }?.let {
                "&tag=${URLEncoder.encode(it, "UTF-8")}"
            }.orEmpty()
            val tokenPart = if (token.isNotEmpty()) {
                "&api_key=${URLEncoder.encode(token, "UTF-8")}"
            } else {
                ""
            }
            return "$cleanBase/Items/$encodedId/Images/Primary?fillWidth=$maxWidth&fillHeight=$maxWidth&quality=90$tagPart$tokenPart"
        }

        /**
         * Ordered Jellyfin Favorite write endpoints prioritizing the two universal standard routes:
         * 1. /Users/{userId}/FavoriteItems/{itemId}
         * 2. /UserFavoriteItems/{itemId}
         * followed by /UserFavoriteItems/{itemId}?userId={userId} and /UserItems/{itemId}/UserData.
         */
        internal fun buildFavoriteWriteEndpoints(
            base: String,
            userId: String,
            itemId: String
        ): List<FavoriteWriteEndpoint> {
            val cleanBase = base.trimEnd('/')
            val encodedId = URLEncoder.encode(itemId.trim(), "UTF-8")
            val encodedUser = URLEncoder.encode(userId.trim(), "UTF-8")
            return buildList {
                if (encodedUser.isNotEmpty()) {
                    add(FavoriteWriteEndpoint("$cleanBase/Users/$encodedUser/FavoriteItems/$encodedId"))
                }
                add(FavoriteWriteEndpoint("$cleanBase/UserFavoriteItems/$encodedId"))
                if (encodedUser.isNotEmpty()) {
                    add(FavoriteWriteEndpoint("$cleanBase/UserFavoriteItems/$encodedId?userId=$encodedUser"))
                    add(FavoriteWriteEndpoint("$cleanBase/UserItems/$encodedId/UserData?userId=$encodedUser", useUserDataJson = true))
                } else {
                    add(FavoriteWriteEndpoint("$cleanBase/UserItems/$encodedId/UserData", useUserDataJson = true))
                }
            }
        }

        /**
         * Builds ordered Jellyfin Favorite query URLs, always including Recursive=true.
         * Covers standard /Users/{userId}/Items?Filters=IsFavorite&Recursive=true&IncludeItemTypes=Audio,
         * Audio+AudioBook combined, Jellyfin 10.10+ /Items?UserId=...&IsFavorite=true, and MediaTypes=Audio.
         */
        internal fun buildFavoriteFetchUrls(
            base: String,
            userId: String,
            parentId: String? = null,
            limit: Int = 200
        ): List<String> {
            val cleanBase = base.trimEnd('/')
            val encodedUser = URLEncoder.encode(userId.trim(), "UTF-8")
            val parentParam = parentId?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { "&ParentId=${URLEncoder.encode(it, "UTF-8")}" }
                .orEmpty()
            val commonTail = "Recursive=true&EnableUserData=true&SortBy=CommunityRating,SortName&SortOrder=Descending" +
                "&Fields=RunTimeTicks,AlbumId,Artists,Container,HasLyrics,UserData,Overview,CommunityRating&Limit=$limit$parentParam"
            return listOf(
                "$cleanBase/Users/$encodedUser/Items?Filters=IsFavorite&IncludeItemTypes=Audio,AudioBook&$commonTail",
                "$cleanBase/Users/$encodedUser/Items?Filters=IsFavorite&IncludeItemTypes=Audio&$commonTail",
                "$cleanBase/Items?UserId=$encodedUser&IsFavorite=true&IncludeItemTypes=Audio,AudioBook&$commonTail",
                "$cleanBase/Items?UserId=$encodedUser&IsFavorite=true&IncludeItemTypes=Audio&$commonTail",
                "$cleanBase/Users/$encodedUser/Items?Filters=IsFavorite&MediaTypes=Audio&$commonTail"
            )
        }

        internal fun parseFavoriteFlagFromJson(json: JSONObject): Boolean? {
            if (json.has("IsFavorite")) return json.optBoolean("IsFavorite")
            if (json.has("isFavorite")) return json.optBoolean("isFavorite")
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key.equals("IsFavorite", ignoreCase = true)) {
                    return json.optBoolean(key)
                }
            }
            return null
        }

        /**
         * Pure, unit-testable resolver for Jellyfin 10.9/10.10+ playlist ownership & edit permissions.
         */
        internal fun resolvePlaylistPermissions(
            currentUserId: String,
            itemCanDelete: Boolean?,
            dtoForbidden: Boolean,
            dtoOpenAccess: Boolean?,
            dtoOwnerUserId: String?,
            dtoShares: List<PlaylistShareEntry>,
            directUserCanEdit: Boolean?,
            directUserForbidden: Boolean
        ): PlaylistAccessInfo {
            val myId = normalizeUuid(currentUserId)
            if (dtoForbidden) {
                return PlaylistAccessInfo(
                    isPublic = true,
                    canEdit = false,
                    canDelete = false,
                    isOwnedByCurrentUser = false
                )
            }
            val openAccess = dtoOpenAccess == true
            val myShare = dtoShares.firstOrNull { normalizeUuid(it.userId) == myId }
            val ownerNorm = normalizeUuid(dtoOwnerUserId)

            val isOwner = when {
                ownerNorm.isNotEmpty() -> ownerNorm == myId
                itemCanDelete == false -> false
                directUserForbidden -> false
                myShare != null && !myShare.canEdit -> false
                directUserCanEdit == false -> false
                openAccess && myShare == null && directUserCanEdit == null && itemCanDelete != true -> false
                else -> true
            }

            val canEdit = when {
                isOwner -> true
                myShare != null -> myShare.canEdit
                directUserCanEdit != null -> directUserCanEdit
                directUserForbidden -> false
                openAccess -> false
                else -> itemCanDelete == true
            }

            val canDelete = if (itemCanDelete != null) itemCanDelete else isOwner
            val isPublic = openAccess || !isOwner
            return PlaylistAccessInfo(
                isPublic = isPublic,
                canEdit = canEdit,
                canDelete = canDelete,
                isOwnedByCurrentUser = isOwner
            )
        }
    }
}
