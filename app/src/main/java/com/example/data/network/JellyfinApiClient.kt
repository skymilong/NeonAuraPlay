package com.example.data.network

import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinArtist
import com.example.data.model.JellyfinConfig
import com.example.data.model.JellyfinLibraryView
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.JellyfinVideoItem
import com.example.data.model.JellyfinVideoLibrary
import com.example.data.model.SubtitleCue
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.KtvDiagnosticsLog
import kotlinx.coroutines.Dispatchers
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

data class JellyfinAuthResult(
    val resolvedConfig: JellyfinConfig,
    val message: String,
    val trackCount: Int = 0
)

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
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun normalizeBaseUrl(rawUrl: String): String {
        val clean = rawUrl.trim().trimEnd('/')
        val uri = runCatching { URI(clean) }.getOrNull()
        val scheme = uri?.scheme?.lowercase()
        require((scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()) {
            "Jellyfin 地址无效，请以 http:// 或 https:// 开头"
        }
        return clean
    }

    private fun buildEmbyAuthHeader(token: String? = null): String {
        val base = """MediaBrowser Client="NeonMusic", Device="Android", DeviceId="neonmusic-host-01", Version="4.0""""
        return if (!token.isNullOrBlank()) """$base, Token="$token"""" else base
    }

    private fun Request.Builder.applyJellyfinAuth(token: String? = null): Request.Builder {
        val auth = buildEmbyAuthHeader(token)
        header("Authorization", auth)
        header("X-Emby-Authorization", auth)
        header("Accept", "application/json")
        if (!token.isNullOrBlank()) {
            header("X-Emby-Token", token)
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
     * Fetches Jellyfin Playlists (歌单推荐 / 用户歌单).
     */
    suspend fun fetchPlaylists(config: JellyfinConfig, limit: Int = 30): Result<List<JellyfinPlaylist>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val url = "$base/Users/${resolved.userId}/Items?IncludeItemTypes=Playlist&Recursive=true" +
                "&SortBy=DateCreated,SortName&SortOrder=Descending&Fields=PrimaryImageAspectRatio,ChildCount,Overview&Limit=$limit"
            executeAuthedGetWithFallback(url, resolved.apiKey, "获取歌单失败") { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                buildList {
                    for (i in 0 until items.length()) {
                        val obj = items.optJSONObject(i) ?: continue
                        val id = obj.optString("Id")
                        if (id.isBlank()) continue
                        val hasImg = obj.optJSONObject("ImageTags")?.has("Primary") == true
                        add(
                            JellyfinPlaylist(
                                id = id,
                                name = obj.optString("Name", "未命名歌单"),
                                overview = obj.optString("Overview", "").trim(),
                                imageUrl = if (hasImg) buildImageUrl(base, id, resolved.apiKey, maxWidth = 420) else null,
                                songCount = obj.optInt("ChildCount", 0)
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun fetchPlaylistTracks(config: JellyfinConfig, playlistId: String): Result<List<JellyfinTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val url = "$base/Playlists/${URLEncoder.encode(playlistId, "UTF-8")}/Items" +
                "?UserId=${resolved.userId}&Fields=RunTimeTicks,AlbumId,Artists,Container,HasLyrics,UserData,Overview"
            executeAuthedGetWithFallback(url, resolved.apiKey, "获取歌单曲目失败") { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                parseTrackList(items, base, resolved.apiKey)
            }
        }
    }

    /**
     * Creates a new audio playlist on Jellyfin via POST /Playlists.
     */
    suspend fun createPlaylist(
        config: JellyfinConfig,
        name: String,
        initialTrackIds: List<String> = emptyList()
    ): Result<JellyfinPlaylist> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim()
            require(cleanName.isNotEmpty()) { "歌单名称不能为空" }
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)

            val payload = JSONObject().apply {
                put("Name", cleanName)
                put("UserId", resolved.userId)
                put("MediaType", "Audio")
                put("IsPublic", true)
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
                    "MediaType=Audio"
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
            KtvDiagnosticsLog.info(DiagCategory.NETWORK, "Jellyfin 已创建歌单「$cleanName」(id=$parsedId, 初始曲目=${initialTrackIds.size})")
            JellyfinPlaylist(
                id = parsedId.ifBlank { "pl_${System.currentTimeMillis()}" },
                name = cleanName,
                overview = "",
                imageUrl = null,
                songCount = initialTrackIds.size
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
            if (resp.code == 401) {
                client.newCall(buildReq(appendApiKeyQuery(url, token))).execute().use { retryResp ->
                    val retryBody = retryResp.body?.string().orEmpty()
                    if (retryResp.isSuccessful) return@runCatching retryBody
                    val detail = retryBody.take(120).ifBlank { "HTTP ${retryResp.code}" }
                    KtvDiagnosticsLog.warn(DiagCategory.NETWORK, "Jellyfin $actionLabel 失败 (HTTP ${retryResp.code}): $detail")
                    error("$actionLabel 失败 (HTTP ${retryResp.code})")
                }
            }
            val detail = respBody.take(120).ifBlank { "HTTP ${resp.code}" }
            KtvDiagnosticsLog.warn(DiagCategory.NETWORK, "Jellyfin $actionLabel 失败 (HTTP ${resp.code}): $detail")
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
                "Fields=RunTimeTicks,AlbumId,Artists,Container,HasLyrics,UserData,Overview",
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
                    "Fields=RunTimeTicks,AlbumId,Artists,Container,HasLyrics,UserData,Overview",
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
                "Fields=RunTimeTicks,AlbumId,Artists,Container,HasLyrics,UserData,Overview",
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
                "Fields=PrimaryImageAspectRatio,ChildCount",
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
     * Defaults to global scope (no ParentId) so favorited songs stay visible across library switches.
     */
    suspend fun fetchFavoriteTracks(
        config: JellyfinConfig,
        parentId: String? = null,
        limit: Int = 200
    ): Result<List<JellyfinTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val params = mutableListOf(
                "IncludeItemTypes=Audio,AudioBook",
                "Recursive=true",
                "Filters=IsFavorite",
                "SortBy=SortName",
                "SortOrder=Ascending",
                "Fields=RunTimeTicks,AlbumId,Artists,Container,HasLyrics,UserData,Overview",
                "Limit=$limit"
            )
            if (!parentId.isNullOrBlank()) params.add("ParentId=${URLEncoder.encode(parentId, "UTF-8")}")
            executeAuthedGetWithFallback(
                "$base/Users/${resolved.userId}/Items?${params.joinToString("&")}",
                resolved.apiKey,
                "获取我喜欢的曲目失败"
            ) { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                parseTrackList(items, base, resolved.apiKey)
            }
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
                "?UserId=${resolved.userId}&Fields=RunTimeTicks,AlbumId,Artists,Container,HasLyrics,UserData,Overview&Limit=$limit"
            executeAuthedGetWithFallback(url, resolved.apiKey, "生成相似漫游失败") { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                parseTrackList(items, base, resolved.apiKey)
            }
        }
    }

    /**
     * Marks or unmarks an item as Favorite on the Jellyfin server.
     * Supports both Jellyfin 10.9+ (/UserFavoriteItems/{itemId}) and legacy (/Users/{userId}/FavoriteItems/{itemId})
     * using an empty POST body so strict reverse proxies / Jellyfin builds do not reject JSON bodies.
     */
    suspend fun setItemFavorite(
        config: JellyfinConfig,
        itemId: String,
        favorite: Boolean
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val encodedId = URLEncoder.encode(itemId, "UTF-8")
            val encodedUser = URLEncoder.encode(resolved.userId, "UTF-8")

            val candidateUrls = listOf(
                "$base/UserFavoriteItems/$encodedId?userId=$encodedUser",
                "$base/Users/$encodedUser/FavoriteItems/$encodedId"
            )

            var lastError: String? = null
            for (url in candidateUrls) {
                val res = executeFavoriteCall(url, resolved.apiKey, favorite)
                if (res.isSuccess) {
                    val confirmed = res.getOrDefault(favorite)
                    KtvDiagnosticsLog.info(
                        DiagCategory.NETWORK,
                        "Jellyfin 收藏同步成功：item=$itemId, isFavorite=$confirmed (${url.substringAfter(base).substringBefore('?')})"
                    )
                    return@runCatching confirmed
                }
                lastError = res.exceptionOrNull()?.message
            }
            val msg = lastError ?: "更新喜欢状态失败"
            KtvDiagnosticsLog.error(DiagCategory.NETWORK, "Jellyfin 收藏同步失败(item=$itemId)：$msg")
            error(msg)
        }
    }

    private fun executeFavoriteCall(url: String, token: String, favorite: Boolean): Result<Boolean> = runCatching {
        fun buildReq(targetUrl: String): Request {
            val b = Request.Builder().url(targetUrl).applyJellyfinAuth(token)
            return if (favorite) b.post(emptyPostBody).build() else b.delete().build()
        }
        client.newCall(buildReq(url)).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.isSuccessful) {
                val confirmed = runCatching {
                    val json = JSONObject(body)
                    if (json.has("IsFavorite")) json.optBoolean("IsFavorite", favorite) else favorite
                }.getOrDefault(favorite)
                return@runCatching confirmed
            }
            if (resp.code == 401) {
                client.newCall(buildReq(appendApiKeyQuery(url, token))).execute().use { retryResp ->
                    val retryBody = retryResp.body?.string().orEmpty()
                    if (retryResp.isSuccessful) {
                        val confirmed = runCatching {
                            val json = JSONObject(retryBody)
                            if (json.has("IsFavorite")) json.optBoolean("IsFavorite", favorite) else favorite
                        }.getOrDefault(favorite)
                        return@runCatching confirmed
                    }
                    error("HTTP ${retryResp.code}")
                }
            }
            error("HTTP ${resp.code}")
        }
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
    ): Result<List<JellyfinArtist>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val commonParams = mutableListOf(
                "UserId=${resolved.userId}",
                "Recursive=true",
                "SortBy=SortName",
                "SortOrder=Ascending",
                "Fields=PrimaryImageAspectRatio,Overview",
                "Limit=$limit"
            )
            if (!parentId.isNullOrBlank()) {
                commonParams.add("ParentId=${URLEncoder.encode(parentId, "UTF-8")}")
            }
            if (!searchTerm.isNullOrBlank()) {
                commonParams.add("SearchTerm=${URLEncoder.encode(searchTerm.trim(), "UTF-8")}")
            }
            val query = commonParams.joinToString("&")

            // 1. Primary: /Artists (returns both track & album artists on Jellyfin 10.8–10.10)
            val primary = runCatching {
                executeAuthedGetWithFallback("$base/Artists?$query", resolved.apiKey, "获取歌手列表失败") { body ->
                    val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                    parseArtistArray(items, base, resolved.apiKey)
                }
            }.getOrNull()
            if (!primary.isNullOrEmpty()) return@runCatching primary

            // 2. Fallback: /Artists/AlbumArtists
            val albumArtists = runCatching {
                executeAuthedGetWithFallback("$base/Artists/AlbumArtists?$query", resolved.apiKey, "获取专辑歌手失败") { body ->
                    val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                    parseArtistArray(items, base, resolved.apiKey)
                }
            }.getOrNull()
            if (!albumArtists.isNullOrEmpty()) return@runCatching albumArtists

            // 3. Legacy Items fallback: MusicArtist
            val itemParams = mutableListOf(
                "IncludeItemTypes=MusicArtist",
                "Recursive=true",
                "SortBy=SortName",
                "SortOrder=Ascending",
                "Fields=PrimaryImageAspectRatio,Overview",
                "Limit=$limit"
            )
            if (!parentId.isNullOrBlank()) itemParams.add("ParentId=${URLEncoder.encode(parentId, "UTF-8")}")
            if (!searchTerm.isNullOrBlank()) itemParams.add("SearchTerm=${URLEncoder.encode(searchTerm.trim(), "UTF-8")}")
            executeAuthedGetWithFallback(
                "$base/Users/${resolved.userId}/Items?${itemParams.joinToString("&")}",
                resolved.apiKey,
                "获取歌手列表失败"
            ) { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                parseArtistArray(items, base, resolved.apiKey)
            }
        }
    }

    suspend fun fetchAlbums(
        config: JellyfinConfig,
        parentId: String? = null,
        artistId: String? = null,
        searchTerm: String? = null,
        limit: Int = 80
    ): Result<List<JellyfinAlbum>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val params = mutableListOf(
                "IncludeItemTypes=MusicAlbum",
                "Recursive=true",
                "SortBy=DateCreated,SortName",
                "SortOrder=Descending",
                "Fields=PrimaryImageAspectRatio,ChildCount",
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
            executeAuthedGetWithFallback(url, resolved.apiKey, "获取 Jellyfin 专辑失败") { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                parseAlbumArray(items, base, resolved.apiKey)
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
    ): Result<List<JellyfinTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = ensureResolved(config)
            val base = normalizeBaseUrl(resolved.serverUrl)
            val params = mutableListOf(
                "IncludeItemTypes=Audio,AudioBook",
                "Recursive=true",
                "Fields=RunTimeTicks,AlbumId,Artists,Container,HasLyrics,UserData,Overview",
                "Limit=$limit"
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
            if (!albumId.isNullOrBlank()) {
                params.add("SortBy=ParentIndexNumber,IndexNumber,SortName")
            } else {
                params.add("SortBy=SortName")
            }
            if (!searchTerm.isNullOrBlank()) {
                params.add("SearchTerm=${URLEncoder.encode(searchTerm.trim(), "UTF-8")}")
            }

            executeAuthedGetWithFallback(
                "$base/Users/${resolved.userId}/Items?${params.joinToString("&")}",
                resolved.apiKey,
                "获取 Jellyfin 曲目失败"
            ) { body ->
                val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
                parseTrackList(items, base, resolved.apiKey)
            }
        }
    }

    private fun parseArtistArray(items: JSONArray, base: String, token: String): List<JellyfinArtist> {
        val list = mutableListOf<JellyfinArtist>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val id = obj.optString("Id")
            val name = obj.optString("Name", "").trim()
            if (id.isBlank() || name.isBlank()) continue
            val hasImg = obj.optJSONObject("ImageTags")?.has("Primary") == true
            val albumCount = obj.optInt("AlbumCount", 0)
            val songCount = obj.optInt("SongCount", 0).takeIf { it > 0 } ?: obj.optInt("ChildCount", 0)
            list.add(
                JellyfinArtist(
                    id = id,
                    name = name,
                    imageUrl = if (hasImg) buildImageUrl(base, id, token, maxWidth = 420) else null,
                    albumCount = albumCount,
                    songCount = songCount,
                    overview = obj.optString("Overview", "").trim()
                )
            )
        }
        return list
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
            add(
                JellyfinAlbum(
                    id = id,
                    name = name,
                    artist = albumArtist,
                    year = year,
                    imageUrl = if (hasImg) buildImageUrl(base, id, token) else null,
                    songCount = obj.optInt("ChildCount", 0),
                    itemType = obj.optString("Type", "MusicAlbum")
                )
            )
        }
    }

    private fun parseTrackList(items: JSONArray, base: String, token: String): List<JellyfinTrack> {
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
                        playlistItemId = obj.optString("PlaylistItemId").takeIf { it.isNotBlank() }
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
}
