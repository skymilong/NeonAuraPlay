package com.example.data.network

import com.example.data.model.ChartBridgeConfig
import com.example.data.model.ChartImportPollResult
import com.example.data.model.ChartImportStatus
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
 * Client for the live music-bridge Chart Service protocol:
 * - Optional Authorization: Bearer <token>
 * - GET  /api/v1/charts[?refresh=1]
 * - GET  /api/v1/charts/{id}[?refresh=1]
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
                lower.endsWith("/api/v1/charts") -> cleaned.dropLast("/api/v1/charts".length)
                lower.endsWith("/api/v1/requests") -> cleaned.dropLast("/api/v1/requests".length)
                lower.endsWith("/api/v1") -> cleaned.dropLast("/api/v1".length)
                lower.endsWith("/charts") -> cleaned.dropLast("/charts".length)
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

        fun parseChartDetailJson(
            body: String,
            baseUrl: String,
            fallbackId: String = ""
        ): MusicChartDetail {
            val rawObj = JSONObject(body)
            val root = rawObj.optJSONObject("data")
                ?.takeIf { it.has("tracks") || it.has("id") }
                ?: rawObj
            val tracksArr = root.optJSONArray("tracks") ?: root.optJSONArray("items") ?: JSONArray()
            val tracks = buildList {
                for (i in 0 until tracksArr.length()) {
                    val obj = tracksArr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    if (title.isEmpty()) continue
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

                    add(
                        MusicChartTrack(
                            rank = obj.optInt("rank", i + 1).coerceAtLeast(1),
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
                                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                        )
                    )
                }
            }
            val matchedFromTracks = tracks.count { !it.jellyfinItemId.isNullOrBlank() }
            val displaySource = resolveSourceDisplayName(
                sourceName = root.optString("sourceName").ifBlank { root.optString("source_name") },
                source = root.optString("source")
            )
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
            return ChartImportPollResult(
                taskId = taskId,
                status = effectiveStatus,
                progress = rawProgress,
                jellyfinItemId = jfId,
                message = root.optString("message").trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) },
                errorMessage = errMsg
            )
        }
    }
}
