package com.example.data.network

import com.example.data.model.ChartBridgeConfig
import com.example.data.model.ChartImportMetadata
import com.example.data.model.ChartImportPollResult
import com.example.data.model.ChartImportReviewType
import com.example.data.model.ChartImportStatus
import com.example.data.model.ChartImportSuggestion
import com.example.data.model.ChartImportTaskResult
import com.example.data.model.ChartPreviewTrack
import com.example.data.model.MusicChartDetail
import com.example.data.model.MusicChartSummary
import com.example.data.model.MusicChartTrack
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
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Thrown when the configured music-bridge service responds with 404/405/501 on all
 * external search endpoints (so the UI can cleanly offer direct keyword import fallback).
 */
class ExternalSearchEndpointUnavailableException(message: String) : IllegalStateException(message)

/**
 * Client for the optional music-bridge extension service protocol:
 * - Optional Authorization: Bearer <token>
 * - GET  /api/v1/charts[?refresh=1]
 * - GET  /api/v1/charts/{id}[?refresh=1]
 * - GET  /api/v1/search?q={query}&limit={limit} (with fallback to /api/v1/charts/search and /search on 404)
 * - POST /api/v1/requests   (with fallback to /api/v1/charts/requests and /requests on 404)
 * - GET  /api/v1/requests/{taskId} (with fallback to /api/v1/charts/requests/{taskId} and /requests/{taskId} on 404)
 */
class ChartBridgeClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchCharts(
        config: ChartBridgeConfig,
        forceRefresh: Boolean = false
    ): Result<List<MusicChartSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(config.baseUrl)
            val suffix = if (forceRefresh) "?refresh=1" else ""
            val body = executeGetWithFallbacks(
                urls = listOf(
                    "$base/api/v1/charts$suffix",
                    "$base/charts$suffix"
                ),
                token = config.token,
                actionLabel = "获取榜单列表"
            )
            parseChartsJson(body, base)
        }
    }

    suspend fun fetchChartDetail(
        config: ChartBridgeConfig,
        chartId: String,
        forceRefresh: Boolean = false
    ): Result<MusicChartDetail> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(config.baseUrl)
            val encodedId = URLEncoder.encode(chartId.trim(), "UTF-8").replace("+", "%20")
            val suffix = if (forceRefresh) "?refresh=1" else ""
            val body = executeGetWithFallbacks(
                urls = listOf(
                    "$base/api/v1/charts/$encodedId$suffix",
                    "$base/charts/$encodedId$suffix"
                ),
                token = config.token,
                actionLabel = "获取榜单详情"
            )
            parseChartDetailJson(body, base, fallbackId = chartId)
        }
    }

    suspend fun requestTrackImport(
        config: ChartBridgeConfig,
        title: String,
        artist: String,
        album: String? = null,
        sourceRef: String? = null
    ): Result<ChartImportTaskResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(config.baseUrl)
            val payload = JSONObject().apply {
                put("title", title.trim())
                artist.trim().takeIf { it.isNotEmpty() && it != "未知歌手" }?.let { put("artist", it) }
                album?.trim()?.takeIf { it.isNotEmpty() }?.let { put("album", it) }
                sourceRef?.trim()?.takeIf { it.isNotEmpty() }?.let { put("sourceRef", it) }
            }.toString()

            val body = executePostWithFallbacks(
                urls = listOf(
                    "$base/api/v1/requests",
                    "$base/api/v1/charts/requests",
                    "$base/requests"
                ),
                token = config.token,
                jsonBody = payload,
                actionLabel = "提交补全任务"
            )
            parseImportResponseJson(body)
        }
    }

    suspend fun pollImportTask(
        config: ChartBridgeConfig,
        taskId: String
    ): Result<ChartImportPollResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(config.baseUrl)
            val encodedId = URLEncoder.encode(taskId.trim(), "UTF-8").replace("+", "%20")
            val body = executeGetWithFallbacks(
                urls = listOf(
                    "$base/api/v1/requests/$encodedId",
                    "$base/api/v1/charts/requests/$encodedId",
                    "$base/requests/$encodedId"
                ),
                token = config.token,
                actionLabel = "查询补全进度"
            )
            parseImportPollJson(body, fallbackTaskId = taskId)
        }
    }

    /**
     * Approves a metadata review task (`POST /api/v1/requests/{taskId}/approve`).
     * All metadata fields are optional; omitted fields fall back to server meta / AI suggestion.
     */
    suspend fun approveImportTask(
        config: ChartBridgeConfig,
        taskId: String,
        title: String? = null,
        artist: String? = null,
        album: String? = null
    ): Result<ChartImportPollResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(config.baseUrl)
            val encodedId = URLEncoder.encode(taskId.trim(), "UTF-8").replace("+", "%20")
            val payload = JSONObject().apply {
                title?.trim()?.takeIf { it.isNotEmpty() }?.let { put("title", it) }
                artist?.trim()?.takeIf { it.isNotEmpty() }?.let { put("artist", it) }
                album?.trim()?.takeIf { it.isNotEmpty() }?.let { put("album", it) }
            }.toString()
            val body = executePostWithFallbacks(
                urls = listOf(
                    "$base/api/v1/requests/$encodedId/approve",
                    "$base/api/v1/charts/requests/$encodedId/approve",
                    "$base/requests/$encodedId/approve"
                ),
                token = config.token,
                jsonBody = payload,
                actionLabel = "审核通过入库"
            )
            if (body.isBlank()) {
                ChartImportPollResult(taskId = taskId, status = ChartImportStatus.SCANNING)
            } else {
                parseImportPollJson(body, fallbackTaskId = taskId)
            }
        }
    }

    /**
     * Resolves a duplicate conflict review task (`POST /api/v1/requests/{taskId}/resolve`).
     * `action` must be `"replace"`, `"keep"`, or `"cancel"`.
     */
    suspend fun resolveImportConflict(
        config: ChartBridgeConfig,
        taskId: String,
        action: String,
        title: String? = null,
        artist: String? = null,
        album: String? = null
    ): Result<ChartImportPollResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(config.baseUrl)
            val encodedId = URLEncoder.encode(taskId.trim(), "UTF-8").replace("+", "%20")
            val cleanAction = action.trim().lowercase()
            val payload = JSONObject().apply {
                put("action", cleanAction)
                if (cleanAction == "keep") {
                    title?.trim()?.takeIf { it.isNotEmpty() }?.let { put("title", it) }
                    artist?.trim()?.takeIf { it.isNotEmpty() }?.let { put("artist", it) }
                    album?.trim()?.takeIf { it.isNotEmpty() }?.let { put("album", it) }
                }
            }.toString()
            val body = executePostWithFallbacks(
                urls = listOf(
                    "$base/api/v1/requests/$encodedId/resolve",
                    "$base/api/v1/charts/requests/$encodedId/resolve",
                    "$base/requests/$encodedId/resolve"
                ),
                token = config.token,
                jsonBody = payload,
                actionLabel = "处理重名冲突"
            )
            if (body.isBlank()) {
                val fallbackStatus = if (cleanAction == "cancel") ChartImportStatus.CANCELED else ChartImportStatus.SCANNING
                ChartImportPollResult(taskId = taskId, status = fallbackStatus)
            } else {
                val parsed = parseImportPollJson(body, fallbackTaskId = taskId)
                if (cleanAction == "cancel" && parsed.status == ChartImportStatus.NONE) {
                    parsed.copy(status = ChartImportStatus.CANCELED)
                } else {
                    parsed
                }
            }
        }
    }

    /**
     * Cancels an in-flight or pending-review import task (`POST /api/v1/requests/{taskId}/cancel`).
     */
    suspend fun cancelImportTask(
        config: ChartBridgeConfig,
        taskId: String
    ): Result<ChartImportPollResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(config.baseUrl)
            val encodedId = URLEncoder.encode(taskId.trim(), "UTF-8").replace("+", "%20")
            val body = executePostWithFallbacks(
                urls = listOf(
                    "$base/api/v1/requests/$encodedId/cancel",
                    "$base/api/v1/charts/requests/$encodedId/cancel",
                    "$base/requests/$encodedId/cancel"
                ),
                token = config.token,
                jsonBody = "{}",
                actionLabel = "取消补全任务"
            )
            if (body.isBlank()) {
                ChartImportPollResult(taskId = taskId, status = ChartImportStatus.CANCELED, message = "已取消")
            } else {
                val parsed = parseImportPollJson(body, fallbackTaskId = taskId)
                if (parsed.status == ChartImportStatus.NONE) {
                    parsed.copy(status = ChartImportStatus.CANCELED)
                } else {
                    parsed
                }
            }
        }
    }

    /**
     * Retries a failed or canceled import task in-place (`POST /api/v1/requests/{taskId}/retry`).
     */
    suspend fun retryImportTaskById(
        config: ChartBridgeConfig,
        taskId: String
    ): Result<ChartImportPollResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(config.baseUrl)
            val encodedId = URLEncoder.encode(taskId.trim(), "UTF-8").replace("+", "%20")
            val body = executePostWithFallbacks(
                urls = listOf(
                    "$base/api/v1/requests/$encodedId/retry",
                    "$base/api/v1/charts/requests/$encodedId/retry",
                    "$base/requests/$encodedId/retry"
                ),
                token = config.token,
                jsonBody = "{}",
                actionLabel = "重试补全任务"
            )
            if (body.isBlank()) {
                ChartImportPollResult(taskId = taskId, status = ChartImportStatus.PENDING, message = "已重新排队")
            } else {
                val parsed = parseImportPollJson(body, fallbackTaskId = taskId)
                if (parsed.status == ChartImportStatus.NONE) {
                    parsed.copy(status = ChartImportStatus.PENDING)
                } else {
                    parsed
                }
            }
        }
    }

    /**
     * Queries external music sources via the user-configured music-bridge service.
     * Supports `/api/v1/search?q=...`, `/api/v1/charts/search?q=...`, and `/search?q=...`.
     */
    suspend fun searchExternalTracks(
        config: ChartBridgeConfig,
        query: String,
        limit: Int = 25
    ): Result<List<MusicChartTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQuery = query.trim()
            if (cleanQuery.isEmpty()) return@runCatching emptyList()
            val base = normalizeBaseUrl(config.baseUrl)
            val encodedQuery = URLEncoder.encode(cleanQuery, "UTF-8").replace("+", "%20")
            val safeLimit = limit.coerceIn(1, 50)
            val candidates = listOf(
                "$base/api/v1/search?q=$encodedQuery&limit=$safeLimit",
                "$base/api/v1/charts/search?q=$encodedQuery&limit=$safeLimit",
                "$base/search?q=$encodedQuery&limit=$safeLimit"
            ).distinct()

            var lastCode = 0
            var lastBody = ""
            var lastUrl = candidates.first()
            var allNotImplemented = true

            for ((idx, url) in candidates.withIndex()) {
                lastUrl = url
                val req = Request.Builder().url(url).applyBearerAuth(config.token).get().build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val trimmedBody = body.trim()
                    if (resp.isSuccessful) {
                        val isJsonBody = trimmedBody.startsWith("{") || trimmedBody.startsWith("[")
                        if (isJsonBody) {
                            return@runCatching parseExternalSearchJson(trimmedBody, base)
                        }
                        // Non-JSON 200 response (e.g. SPA index.html catch-all) means search route is not implemented
                        lastCode = 404
                        lastBody = body
                        if (idx == candidates.lastIndex && allNotImplemented) {
                            KtvDiagnosticsLog.info(
                                DiagCategory.NETWORK,
                                "ChartBridge 外部搜索返回非 JSON 响应 ($lastUrl)，判定为暂未开放外部搜索接口"
                            )
                            throw ExternalSearchEndpointUnavailableException(
                                "当前扩展服务暂未提供外部搜索接口"
                            )
                        }
                        continue
                    }
                    lastCode = resp.code
                    lastBody = body
                    val isMissingRoute = resp.code == 404 || resp.code == 405 || resp.code == 501
                    if (!isMissingRoute) {
                        allNotImplemented = false
                        logHttpError("外部扩展搜索", url, resp.code, body)
                        error(buildHttpErrorMessage("外部扩展搜索", resp.code, body))
                    }
                    if (idx == candidates.lastIndex && allNotImplemented) {
                        KtvDiagnosticsLog.info(
                            DiagCategory.NETWORK,
                            "ChartBridge 外部搜索接口未启用 (HTTP $lastCode: $lastUrl)"
                        )
                        throw ExternalSearchEndpointUnavailableException(
                            "当前扩展服务暂未提供外部搜索接口 (HTTP $lastCode)"
                        )
                    }
                }
            }
            logHttpError("外部扩展搜索", lastUrl, lastCode, lastBody)
            error(buildHttpErrorMessage("外部扩展搜索", lastCode, lastBody))
        }
    }

    private fun Request.Builder.applyBearerAuth(token: String): Request.Builder {
        header("Accept", "application/json")
        val cleanToken = token.trim()
        if (cleanToken.isNotEmpty()) {
            header("Authorization", buildBearerAuthHeader(cleanToken))
        }
        return this
    }

    private fun executeGetWithFallbacks(
        urls: List<String>,
        token: String,
        actionLabel: String
    ): String {
        val candidates = urls.distinct()
        var lastCode = 0
        var lastBody = ""
        var lastUrl = candidates.firstOrNull().orEmpty()
        for ((idx, url) in candidates.withIndex()) {
            lastUrl = url
            val req = Request.Builder().url(url).applyBearerAuth(token).get().build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) return body
                lastCode = resp.code
                lastBody = body
                if (resp.code != 404 || idx == candidates.lastIndex) {
                    logHttpError(actionLabel, url, resp.code, body)
                    error(buildHttpErrorMessage(actionLabel, resp.code, body))
                }
            }
        }
        logHttpError(actionLabel, lastUrl, lastCode, lastBody)
        error(buildHttpErrorMessage(actionLabel, lastCode, lastBody))
    }

    private fun executePostWithFallbacks(
        urls: List<String>,
        token: String,
        jsonBody: String,
        actionLabel: String
    ): String {
        val candidates = urls.distinct()
        var lastCode = 0
        var lastBody = ""
        var lastUrl = candidates.firstOrNull().orEmpty()
        for ((idx, url) in candidates.withIndex()) {
            lastUrl = url
            val req = Request.Builder()
                .url(url)
                .applyBearerAuth(token)
                .post(jsonBody.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) return body
                lastCode = resp.code
                lastBody = body
                if (resp.code != 404 || idx == candidates.lastIndex) {
                    logHttpError(actionLabel, url, resp.code, body)
                    error(buildHttpErrorMessage(actionLabel, resp.code, body))
                }
            }
        }
        logHttpError(actionLabel, lastUrl, lastCode, lastBody)
        error(buildHttpErrorMessage(actionLabel, lastCode, lastBody))
    }

    private fun logHttpError(actionLabel: String, url: String, code: Int, body: String) {
        KtvDiagnosticsLog.error(
            DiagCategory.NETWORK,
            "ChartBridge $actionLabel 失败 HTTP $code ($url) body=${body.take(160)}"
        )
    }

    private fun buildHttpErrorMessage(actionLabel: String, code: Int, body: String): String {
        val serverMsg = runCatching {
            val obj = JSONObject(body)
            obj.optString("errorMessage")
                .ifBlank { obj.optString("message") }
                .ifBlank { obj.optString("error") }
        }.getOrDefault("").trim()
        return when {
            code == 401 || code == 403 -> "$actionLabel 鉴权失败 (HTTP $code)，请检查 Bearer Token"
            serverMsg.isNotEmpty() -> "$actionLabel 失败：$serverMsg (HTTP $code)"
            else -> "$actionLabel 失败 (HTTP $code)"
        }
    }

    companion object {
        fun buildBearerAuthHeader(token: String): String {
            val clean = token.trim()
            if (clean.isEmpty()) return ""
            return if (clean.startsWith("Bearer ", ignoreCase = true)) clean else "Bearer $clean"
        }

        /**
         * Normalizes user-entered service URL, automatically stripping trailing slashes and
         * accidental `/api/v1`, `/api/v1/charts`, or `/api/v1/requests` suffixes so endpoints
         * are never duplicated (supports both `http://host:5290` and `http://host:5290/api/v1`).
         */
        fun normalizeBaseUrl(raw: String): String {
            var cleaned = raw.trim()
            require(cleaned.isNotEmpty()) { "请输入榜单服务地址" }
            if (!cleaned.startsWith("http://", ignoreCase = true) &&
                !cleaned.startsWith("https://", ignoreCase = true)
            ) {
                cleaned = "http://$cleaned"
            }
            cleaned = cleaned.trimEnd('/')
            val lower = cleaned.lowercase()
            cleaned = when {
                lower.endsWith("/api/v1/charts/search") -> cleaned.dropLast("/api/v1/charts/search".length)
                lower.endsWith("/api/v1/charts") -> cleaned.dropLast("/api/v1/charts".length)
                lower.endsWith("/api/v1/requests") -> cleaned.dropLast("/api/v1/requests".length)
                lower.endsWith("/api/v1/search") -> cleaned.dropLast("/api/v1/search".length)
                lower.endsWith("/api/v1") -> cleaned.dropLast("/api/v1".length)
                lower.endsWith("/charts") -> cleaned.dropLast("/charts".length)
                lower.endsWith("/search") -> cleaned.dropLast("/search".length)
                else -> cleaned
            }.trimEnd('/')
            return cleaned
        }

        fun resolveSourceDisplayName(sourceName: String?, source: String?): String {
            val explicit = sourceName?.trim().orEmpty()
            if (explicit.isNotEmpty() && !explicit.equals("null", ignoreCase = true)) return explicit
            val code = source?.trim().orEmpty()
            return when (code.lowercase()) {
                "netease", "wy", "ncm" -> "网易云音乐"
                "qq", "qqmusic", "tx" -> "QQ音乐"
                "migu", "mg" -> "咪咕音乐"
                "kuwo", "kw" -> "酷我音乐"
                "kugou", "kg" -> "酷狗音乐"
                "apple", "applemusic" -> "Apple Music"
                "spotify" -> "Spotify"
                else -> code
            }
        }

        fun formatUpdatedAt(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return ""
            // Parse ISO-8601 UTC timestamps such as "2026-12-21T03:45:00Z" into local "MM-dd HH:mm"
            if (trimmed.contains('T')) {
                val patterns = listOf(
                    "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                    "yyyy-MM-dd'T'HH:mm:ss'Z'",
                    "yyyy-MM-dd'T'HH:mm:ssXXX",
                    "yyyy-MM-dd'T'HH:mm:ss.SSSXXX"
                )
                for (pattern in patterns) {
                    val parsed = runCatching {
                        val sdf = SimpleDateFormat(pattern, Locale.US)
                        if (pattern.endsWith("'Z'")) {
                            sdf.timeZone = TimeZone.getTimeZone("UTC")
                        }
                        sdf.parse(trimmed)
                    }.getOrNull()
                    if (parsed != null) {
                        val out = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                        return out.format(parsed)
                    }
                }
            }
            return trimmed
        }

        /**
         * Resolves relative paths returned by music-bridge (e.g. `/api/v1/charts/stream?...`)
         * against the normalized base URL while preserving absolute http(s) URLs.
         */
        fun resolveUrl(baseUrl: String, rawUrl: String?): String? {
            val trimmed = rawUrl?.trim().orEmpty()
            if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return null
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                return trimmed
            }
            val cleanBase = baseUrl.trim().trimEnd('/')
            if (cleanBase.isEmpty()) return trimmed
            if (trimmed.startsWith("//")) {
                val scheme = if (cleanBase.startsWith("https://", ignoreCase = true)) "https:" else "http:"
                return "$scheme$trimmed"
            }
            return if (trimmed.startsWith("/")) {
                val origin = runCatching {
                    val uri = URI(cleanBase)
                    val portPart = if (uri.port > 0) ":${uri.port}" else ""
                    "${uri.scheme}://${uri.host}$portPart"
                }.getOrDefault(cleanBase)
                "$origin$trimmed"
            } else {
                "$cleanBase/$trimmed"
            }
        }

        fun parseChartsJson(body: String, baseUrl: String): List<MusicChartSummary> {
            val trimmed = body.trim()
            if (trimmed.isEmpty()) return emptyList()
            val array: JSONArray = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val root = JSONObject(trimmed)
                root.optJSONArray("charts")
                    ?: root.optJSONObject("data")?.optJSONArray("charts")
                    ?: root.optJSONArray("items")
                    ?: JSONArray()
            }
            return buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    if (id.isEmpty() || name.isEmpty()) continue
                    val previewsArr = obj.optJSONArray("previewTracks")
                        ?: obj.optJSONArray("preview_tracks")
                        ?: obj.optJSONArray("previews")
                    val previews = buildList {
                        if (previewsArr != null) {
                            for (p in 0 until previewsArr.length()) {
                                val pObj = previewsArr.optJSONObject(p) ?: continue
                                val pTitle = pObj.optString("title").trim()
                                if (pTitle.isEmpty()) continue
                                add(
                                    ChartPreviewTrack(
                                        rank = pObj.optInt("rank", p + 1).coerceAtLeast(1),
                                        title = pTitle,
                                        artist = pObj.optString("artist").trim().ifEmpty { "未知歌手" }
                                    )
                                )
                            }
                        }
                    }.take(4)

                    val displaySource = resolveSourceDisplayName(
                        sourceName = obj.optString("sourceName").ifBlank { obj.optString("source_name") },
                        source = obj.optString("source")
                    )

                    add(
                        MusicChartSummary(
                            id = id,
                            name = name,
                            source = displaySource,
                            coverUrl = resolveUrl(
                                baseUrl,
                                obj.optString("coverUrl").ifBlank { obj.optString("cover_url") }
                            ),
                            updatedAt = formatUpdatedAt(
                                obj.optString("updatedAt").ifBlank { obj.optString("updated_at") }
                            ),
                            trackCount = obj.optInt("trackCount", obj.optInt("track_count", 0)).coerceAtLeast(0),
                            matchedCount = obj.optInt("matchedCount", obj.optInt("matched_count", 0)).coerceAtLeast(0),
                            previewTracks = previews
                        )
                    )
                }
            }
        }

        private fun parseChartTrackObject(
            obj: JSONObject,
            index: Int,
            baseUrl: String,
            defaultSource: String = ""
        ): MusicChartTrack? {
            val title = obj.optString("title").ifBlank { obj.optString("name") }.trim()
            if (title.isEmpty()) return null
            val rawJfId = obj.optString("jellyfinItemId")
                .ifBlank { obj.optString("jellyfin_item_id") }
                .trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            val rawStream = resolveUrl(
                baseUrl,
                obj.optString("streamUrl").ifBlank { obj.optString("stream_url") }
            )
            val rawStatus = ChartImportStatus.fromWire(
                obj.optString("importStatus").ifBlank { obj.optString("import_status") }
            )
            val effectiveStatus = if (!rawJfId.isNullOrBlank()) ChartImportStatus.DONE else rawStatus
            val rawDurationMs = when {
                obj.has("durationMs") -> obj.optLong("durationMs", 0L)
                obj.has("duration_ms") -> obj.optLong("duration_ms", 0L)
                obj.has("duration") -> {
                    val d = obj.optLong("duration", 0L)
                    if (d in 1..10_000L) d * 1000L else d
                }
                else -> 0L
            }.coerceAtLeast(0L)
            val trackSource = resolveSourceDisplayName(
                sourceName = obj.optString("sourceName").ifBlank { obj.optString("source_name") },
                source = obj.optString("source").ifBlank { obj.optString("platform") }
            ).ifBlank { defaultSource }

            return MusicChartTrack(
                rank = obj.optInt("rank", index + 1).coerceAtLeast(1),
                title = title,
                artist = obj.optString("artist").trim().ifEmpty { "未知歌手" },
                album = obj.optString("album").trim(),
                durationMs = rawDurationMs,
                coverUrl = resolveUrl(
                    baseUrl,
                    obj.optString("coverUrl").ifBlank { obj.optString("cover_url") }
                ),
                jellyfinItemId = rawJfId,
                streamUrl = rawStream,
                importStatus = effectiveStatus,
                sourceRef = obj.optString("sourceRef")
                    .ifBlank { obj.optString("source_ref") }
                    .trim()
                    .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) },
                source = trackSource
            )
        }

        fun parseExternalSearchJson(body: String, baseUrl: String): List<MusicChartTrack> {
            val trimmed = body.trim()
            if (trimmed.isEmpty()) return emptyList()
            val array: JSONArray = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val root = JSONObject(trimmed)
                val dataObj = root.optJSONObject("data")
                root.optJSONArray("tracks")
                    ?: root.optJSONArray("results")
                    ?: root.optJSONArray("items")
                    ?: root.optJSONArray("songs")
                    ?: dataObj?.optJSONArray("tracks")
                    ?: dataObj?.optJSONArray("results")
                    ?: dataObj?.optJSONArray("items")
                    ?: dataObj?.optJSONArray("songs")
                    ?: root.optJSONArray("data")
                    ?: JSONArray()
            }
            return buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    parseChartTrackObject(obj = obj, index = i, baseUrl = baseUrl)?.let { add(it) }
                }
            }
        }

        /**
         * Splits a raw user search query into `(title, artist)` when explicit separators
         * like `" - "` or `" / "` are present, preserving plain song titles with spaces intact.
         */
        fun parseDirectImportQuery(rawQuery: String): Pair<String, String> {
            val clean = rawQuery.trim()
            if (clean.isEmpty()) return "" to ""
            val delimiters = listOf(" - ", " — ", " – ", " / ", " | ", "｜")
            for (sep in delimiters) {
                val idx = clean.indexOf(sep)
                if (idx > 0 && idx + sep.length < clean.length) {
                    val left = clean.substring(0, idx).trim()
                    val right = clean.substring(idx + sep.length).trim()
                    if (left.isNotEmpty() && right.isNotEmpty()) {
                        return left to right
                    }
                }
            }
            return clean to ""
        }

        fun parseChartDetailJson(
            body: String,
            baseUrl: String,
            fallbackId: String = ""
        ): MusicChartDetail {
            val rawObj = JSONObject(body)
            val root = rawObj.optJSONObject("data")
                ?.takeIf { it.has("tracks") || it.has("id") }
                ?: rawObj
            val displaySource = resolveSourceDisplayName(
                sourceName = root.optString("sourceName").ifBlank { root.optString("source_name") },
                source = root.optString("source")
            )
            val tracksArr = root.optJSONArray("tracks") ?: root.optJSONArray("items") ?: JSONArray()
            val tracks = buildList {
                for (i in 0 until tracksArr.length()) {
                    val obj = tracksArr.optJSONObject(i) ?: continue
                    parseChartTrackObject(
                        obj = obj,
                        index = i,
                        baseUrl = baseUrl,
                        defaultSource = displaySource
                    )?.let { add(it) }
                }
            }
            val matchedFromTracks = tracks.count { !it.jellyfinItemId.isNullOrBlank() }
            return MusicChartDetail(
                id = root.optString("id").trim().ifEmpty { fallbackId },
                name = root.optString("name").trim().ifEmpty { "热门榜单" },
                source = displaySource,
                coverUrl = resolveUrl(
                    baseUrl,
                    root.optString("coverUrl").ifBlank { root.optString("cover_url") }
                ),
                updatedAt = formatUpdatedAt(
                    root.optString("updatedAt").ifBlank { root.optString("updated_at") }
                ),
                trackCount = root.optInt("trackCount", root.optInt("track_count", tracks.size))
                    .takeIf { it > 0 } ?: tracks.size,
                matchedCount = root.optInt("matchedCount", root.optInt("matched_count", matchedFromTracks))
                    .coerceAtLeast(matchedFromTracks),
                tracks = tracks
            )
        }

        fun parseImportResponseJson(body: String): ChartImportTaskResult {
            val rawObj = JSONObject(body)
            val root = rawObj.optJSONObject("data") ?: rawObj
            val taskId = root.optString("taskId").ifBlank { root.optString("task_id") }.trim()
            val rawStatusStr = root.optString("status").trim()
            val alreadyInLib = rawStatusStr.equals("already_in_library", ignoreCase = true) ||
                root.optBoolean("alreadyInLibrary", false) ||
                root.optBoolean("already_in_library", false)
            val jfId = root.optString("jellyfinItemId")
                .ifBlank { root.optString("jellyfin_item_id") }
                .trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            val parsedStatus = ChartImportStatus.fromWire(rawStatusStr)
            val effectiveStatus = when {
                alreadyInLib || !jfId.isNullOrBlank() -> ChartImportStatus.DONE
                parsedStatus != ChartImportStatus.NONE -> parsedStatus
                else -> ChartImportStatus.PENDING
            }
            val errMsg = root.optString("errorMessage")
                .ifBlank { root.optString("error_message") }
                .trim()
            return ChartImportTaskResult(
                taskId = taskId,
                status = effectiveStatus,
                message = root.optString("message").trim(),
                errorMessage = errMsg,
                jellyfinItemId = jfId,
                alreadyInLibrary = alreadyInLib
            )
        }

        fun parseImportPollJson(body: String, fallbackTaskId: String = ""): ChartImportPollResult {
            val rawObj = JSONObject(body)
            val root = rawObj.optJSONObject("data") ?: rawObj
            val taskId = root.optString("taskId").ifBlank { root.optString("task_id") }.trim()
                .ifEmpty { fallbackTaskId }
            val jfId = root.optString("jellyfinItemId")
                .ifBlank { root.optString("jellyfin_item_id") }
                .trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            val rawProgress = if (root.has("progress") && !root.isNull("progress")) {
                val p = root.optDouble("progress", -1.0)
                when {
                    p in 0.0..1.0 && p > 0.0 -> (p * 100.0).toInt().coerceIn(0, 100)
                    p >= 0.0 -> p.toInt().coerceIn(0, 100)
                    else -> null
                }
            } else {
                null
            }
            val parsedStatus = ChartImportStatus.fromWire(root.optString("status"))
            val effectiveStatus = if (!jfId.isNullOrBlank() && parsedStatus != ChartImportStatus.FAILED) {
                ChartImportStatus.DONE
            } else {
                parsedStatus
            }
            val errMsg = root.optString("errorMessage")
                .ifBlank { root.optString("error_message") }
                .trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            val reviewType = ChartImportReviewType.fromWire(
                root.optString("reviewType").ifBlank { root.optString("review_type") }
            )
            val existingLibraryPath = root.optString("existingLibraryPath")
                .ifBlank { root.optString("existing_library_path") }
                .trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            val meta = root.optJSONObject("meta")?.let { mObj ->
                ChartImportMetadata(
                    title = mObj.optString("title").trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty(),
                    artist = mObj.optString("artist").trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty(),
                    album = mObj.optString("album").trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty()
                ).takeIf { it.hasAnyField }
            }
            val suggestion = root.optJSONObject("suggestion")?.let { sObj ->
                val conf = if (sObj.has("confidence") && !sObj.isNull("confidence")) {
                    sObj.optDouble("confidence", Double.NaN).takeIf { !it.isNaN() }
                } else {
                    null
                }
                ChartImportSuggestion(
                    title = sObj.optString("title").trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty(),
                    artist = sObj.optString("artist").trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty(),
                    album = sObj.optString("album").trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty(),
                    confidence = conf,
                    reason = sObj.optString("reason").trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty()
                ).takeIf { it.hasAnyField }
            }
            return ChartImportPollResult(
                taskId = taskId,
                status = effectiveStatus,
                progress = rawProgress,
                jellyfinItemId = jfId,
                message = root.optString("message").trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) },
                errorMessage = errMsg,
                reviewType = reviewType,
                existingLibraryPath = existingLibraryPath,
                meta = meta,
                suggestion = suggestion
            )
        }
    }
}
