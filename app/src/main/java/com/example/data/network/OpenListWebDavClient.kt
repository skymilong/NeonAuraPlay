package com.example.data.network

import android.util.Xml
import com.example.data.local.MediaServerEntity
import com.example.data.model.MediaFileParser
import com.example.data.model.ProtocolMode
import com.example.data.model.RemoteMediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class ServerConnectionResult(
    val success: Boolean,
    val message: String,
    val detectedProtocol: String = "",
    val itemCount: Int = 0
)

class OpenListWebDavClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val xmlMediaType = "application/xml; charset=utf-8".toMediaType()

    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    // In-memory JWT token cache per serverId
    private val tokenCache = ConcurrentHashMap<Long, String>()

    fun isValidHttpUrl(url: String): Boolean {
        return try {
            val uri = URI(url.trim())
            val scheme = uri.scheme?.lowercase()
            (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    private fun normalizedBaseUrl(server: MediaServerEntity): String {
        val raw = server.baseUrl.trim().trimEnd('/')
        require(isValidHttpUrl(raw)) { "服务器地址无效，请使用 http:// 或 https:// 开头" }
        return raw
    }

    private fun normalizePath(path: String): String {
        val cleaned = path.trim().replace("\\", "/")
        if (cleaned.isEmpty() || cleaned == "/") return "/"
        return "/" + cleaned.trim('/')
    }

    private fun encodeUrlPath(path: String): String {
        val normalized = normalizePath(path)
        if (normalized == "/") return "/"
        return normalized.split("/")
            .filter { it.isNotEmpty() }
            .joinToString("/", prefix = "/") { segment ->
                URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
            }
    }

    private fun buildWebDavUrl(server: MediaServerEntity, remotePath: String): String {
        val base = normalizedBaseUrl(server)
        val davPrefix = server.webDavPath.trim().trimEnd('/')
        val encodedPath = encodeUrlPath(remotePath)
        return when {
            davPrefix.isEmpty() || davPrefix == "/" -> "$base$encodedPath"
            base.endsWith(davPrefix) -> "$base$encodedPath"
            else -> "$base/${davPrefix.trimStart('/')}$encodedPath"
        }
    }

    private fun basicAuthHeader(server: MediaServerEntity): String? {
        if (server.username.isBlank() && server.password.isBlank()) return null
        return Credentials.basic(server.username, server.password, Charsets.UTF_8)
    }

    suspend fun ensureOpenListToken(server: MediaServerEntity): String? = withContext(Dispatchers.IO) {
        if (server.token.isNotBlank()) return@withContext server.token.trim()
        tokenCache[server.id]?.let { return@withContext it }
        if (server.username.isBlank()) return@withContext null

        val base = normalizedBaseUrl(server)
        val payload = JSONObject().apply {
            put("username", server.username)
            put("password", server.password)
        }.toString()

        val request = Request.Builder()
            .url("$base/api/auth/login")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        runCatching {
            apiClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@runCatching null
                val json = JSONObject(body)
                if (json.optInt("code", -1) == 200) {
                    val token = json.optJSONObject("data")?.optString("token").orEmpty()
                    if (token.isNotBlank()) {
                        tokenCache[server.id] = token
                        return@runCatching token
                    }
                }
                null
            }
        }.getOrNull()
    }

    suspend fun testConnection(server: MediaServerEntity): ServerConnectionResult = withContext(Dispatchers.IO) {
        if (!isValidHttpUrl(server.baseUrl)) {
            return@withContext ServerConnectionResult(false, "地址格式错误，需以 http:// 或 https:// 开头")
        }
        val mode = runCatching { ProtocolMode.valueOf(server.protocolMode) }
            .getOrDefault(ProtocolMode.OPENLIST_AUTO)

        if (mode == ProtocolMode.OPENLIST_AUTO) {
            val openListResult = runCatching {
                val items = listViaOpenList(server, server.rootFolder)
                ServerConnectionResult(
                    success = true,
                    message = "已连接 OpenList REST + WebDAV，根目录发现 ${items.size} 项",
                    detectedProtocol = "OpenList + WebDAV",
                    itemCount = items.size
                )
            }
            if (openListResult.isSuccess) return@withContext openListResult.getOrThrow()
        }

        val davResult = runCatching {
            val items = listViaWebDav(server, server.rootFolder)
            ServerConnectionResult(
                success = true,
                message = "已连接标准 WebDAV，根目录发现 ${items.size} 项",
                detectedProtocol = "WebDAV",
                itemCount = items.size
            )
        }
        davResult.getOrElse { err ->
            ServerConnectionResult(
                success = false,
                message = "连接失败：${err.message ?: "请检查地址、端口、路径或账号密码"}"
            )
        }
    }

    suspend fun listDirectory(server: MediaServerEntity, path: String): List<RemoteMediaItem> =
        withContext(Dispatchers.IO) {
            val mode = runCatching { ProtocolMode.valueOf(server.protocolMode) }
                .getOrDefault(ProtocolMode.OPENLIST_AUTO)
            val targetPath = normalizePath(path)

            if (mode == ProtocolMode.OPENLIST_AUTO) {
                val openListAttempt = runCatching { listViaOpenList(server, targetPath) }
                if (openListAttempt.isSuccess) return@withContext openListAttempt.getOrThrow()
            }
            listViaWebDav(server, targetPath)
        }

    suspend fun searchMedia(
        server: MediaServerEntity,
        keyword: String,
        parentPath: String = server.rootFolder,
        videosOnly: Boolean = true
    ): List<RemoteMediaItem> = withContext(Dispatchers.IO) {
        val query = keyword.trim()
        val mode = runCatching { ProtocolMode.valueOf(server.protocolMode) }
            .getOrDefault(ProtocolMode.OPENLIST_AUTO)
        val root = normalizePath(parentPath)

        if (query.isEmpty()) {
            return@withContext listDirectory(server, root)
        }

        if (mode == ProtocolMode.OPENLIST_AUTO) {
            val openListSearch = runCatching {
                searchViaOpenList(server, query, root, videosOnly)
            }
            if (openListSearch.isSuccess) {
                return@withContext openListSearch.getOrThrow()
            }
        }

        // Fallback: WebDAV breadth-first scan up to depth 2
        searchViaWebDavFallback(server, query, root, videosOnly)
    }

    private suspend fun searchViaOpenList(
        server: MediaServerEntity,
        keyword: String,
        parentPath: String,
        videosOnly: Boolean
    ): List<RemoteMediaItem> {
        val base = normalizedBaseUrl(server)
        val token = ensureOpenListToken(server)
        val payload = JSONObject().apply {
            put("parent", parentPath)
            put("keywords", keyword)
            put("scope", 0)
            put("page", 1)
            put("per_page", 80)
            put("password", "")
        }.toString()

        val reqBuilder = Request.Builder()
            .url("$base/api/fs/search")
            .post(payload.toRequestBody(jsonMediaType))
        if (!token.isNullOrBlank()) {
            reqBuilder.header("Authorization", token)
        }

        apiClient.newCall(reqBuilder.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val json = JSONObject(body)
            val code = json.optInt("code", -1)
            if (code != 200) error(json.optString("message", "OpenList 搜索失败"))

            val content = json.optJSONObject("data")?.optJSONArray("content") ?: return emptyList()
            val items = mutableListOf<RemoteMediaItem>()
            for (i in 0 until content.length()) {
                val obj = content.getJSONObject(i)
                val parent = normalizePath(obj.optString("parent", "/"))
                val name = obj.optString("name", "")
                val isDir = obj.optBoolean("is_dir", false)
                val size = obj.optLong("size", 0L)
                if (name.isBlank()) continue
                val fullPath = if (parent == "/") "/$name" else "$parent/$name"
                val isVideo = !isDir && MediaFileParser.isVideoFile(name)
                val isSub = !isDir && MediaFileParser.isSubtitleFile(name)
                if (videosOnly && !isVideo) continue
                val (title, artist) = MediaFileParser.parseTitleAndArtist(name)
                items.add(
                    RemoteMediaItem(
                        serverId = server.id,
                        remotePath = fullPath,
                        name = name,
                        isDirectory = isDir,
                        sizeBytes = size,
                        title = title,
                        artist = artist,
                        parentPath = parent,
                        isVideo = isVideo,
                        isSubtitle = isSub
                    )
                )
            }
            return items
        }
    }

    private suspend fun listViaOpenList(
        server: MediaServerEntity,
        path: String
    ): List<RemoteMediaItem> {
        val base = normalizedBaseUrl(server)
        val token = ensureOpenListToken(server)
        val payload = JSONObject().apply {
            put("path", path)
            put("password", "")
            put("page", 1)
            put("per_page", 200)
            put("refresh", false)
        }.toString()

        val reqBuilder = Request.Builder()
            .url("$base/api/fs/list")
            .post(payload.toRequestBody(jsonMediaType))
        if (!token.isNullOrBlank()) {
            reqBuilder.header("Authorization", token)
        }

        apiClient.newCall(reqBuilder.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val json = JSONObject(body)
            val code = json.optInt("code", -1)
            if (code != 200) error(json.optString("message", "OpenList 列表获取失败"))

            val content = json.optJSONObject("data")?.optJSONArray("content") ?: return emptyList()
            val items = mutableListOf<RemoteMediaItem>()
            for (i in 0 until content.length()) {
                val obj = content.getJSONObject(i)
                val name = obj.optString("name", "")
                if (name.isBlank()) continue
                val isDir = obj.optBoolean("is_dir", false)
                val size = obj.optLong("size", 0L)
                val fullPath = if (path == "/") "/$name" else "$path/$name"
                val isVideo = !isDir && MediaFileParser.isVideoFile(name)
                val isSub = !isDir && MediaFileParser.isSubtitleFile(name)
                val (title, artist) = MediaFileParser.parseTitleAndArtist(name)
                items.add(
                    RemoteMediaItem(
                        serverId = server.id,
                        remotePath = fullPath,
                        name = name,
                        isDirectory = isDir,
                        sizeBytes = size,
                        title = title,
                        artist = artist,
                        parentPath = path,
                        isVideo = isVideo,
                        isSubtitle = isSub
                    )
                )
            }
            return items.sortedWith(compareByDescending<RemoteMediaItem> { it.isDirectory }.thenBy { it.name.lowercase() })
        }
    }

    private suspend fun listViaWebDav(
        server: MediaServerEntity,
        path: String
    ): List<RemoteMediaItem> {
        val url = buildWebDavUrl(server, path)
        val propfindXml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <D:propfind xmlns:D="DAV:">
              <D:prop>
                <D:displayname/>
                <D:getcontentlength/>
                <D:resourcetype/>
              </D:prop>
            </D:propfind>
        """.trimIndent()

        val reqBuilder = Request.Builder()
            .url(url)
            .method("PROPFIND", propfindXml.toRequestBody(xmlMediaType))
            .header("Depth", "1")
        basicAuthHeader(server)?.let { reqBuilder.header("Authorization", it) }

        apiClient.newCall(reqBuilder.build()).execute().use { resp ->
            val xmlText = resp.body?.string().orEmpty()
            if (resp.code !in listOf(200, 207)) {
                error("WebDAV PROPFIND 失败 (HTTP ${resp.code})")
            }
            return parseWebDavPropfind(xmlText, server, path)
        }
    }

    private fun parseWebDavPropfind(
        xmlText: String,
        server: MediaServerEntity,
        requestedPath: String
    ): List<RemoteMediaItem> {
        val items = mutableListOf<RemoteMediaItem>()
        val davPrefix = normalizePath(server.webDavPath).trimEnd('/')
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(StringReader(xmlText))

        var inResponse = false
        var href = ""
        var displayName = ""
        var contentLength = 0L
        var isCollection = false
        var currentTag = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name?.lowercase().orEmpty()
                    currentTag = tag
                    if (tag == "response") {
                        inResponse = true
                        href = ""
                        displayName = ""
                        contentLength = 0L
                        isCollection = false
                    } else if (inResponse && tag == "collection") {
                        isCollection = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inResponse) {
                        val text = parser.text?.trim().orEmpty()
                        when (currentTag) {
                            "href" -> if (text.isNotEmpty()) href += text
                            "displayname" -> if (text.isNotEmpty()) displayName = text
                            "getcontentlength" -> contentLength = text.toLongOrNull() ?: 0L
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name?.lowercase().orEmpty()
                    if (tag == "response" && inResponse) {
                        inResponse = false
                        val rawPath = runCatching {
                            val parsed = if (href.startsWith("http")) URI(href).rawPath ?: "/" else href
                            URLDecoder.decode(parsed, "UTF-8")
                        }.getOrDefault(href)

                        var relPath = rawPath.trimEnd('/')
                        if (davPrefix.isNotEmpty() && davPrefix != "/" && relPath.startsWith(davPrefix)) {
                            relPath = relPath.removePrefix(davPrefix)
                        }
                        val normalizedRel = normalizePath(relPath)
                        if (normalizedRel != normalizePath(requestedPath)) {
                            val name = displayName.ifBlank {
                                normalizedRel.substringAfterLast('/')
                            }
                            if (name.isNotBlank()) {
                                val isVideo = !isCollection && MediaFileParser.isVideoFile(name)
                                val isSub = !isCollection && MediaFileParser.isSubtitleFile(name)
                                val (title, artist) = MediaFileParser.parseTitleAndArtist(name)
                                val parent = normalizedRel.substringBeforeLast('/', "").ifEmpty { "/" }
                                items.add(
                                    RemoteMediaItem(
                                        serverId = server.id,
                                        remotePath = normalizedRel,
                                        name = name,
                                        isDirectory = isCollection,
                                        sizeBytes = contentLength,
                                        title = title,
                                        artist = artist,
                                        parentPath = parent,
                                        isVideo = isVideo,
                                        isSubtitle = isSub
                                    )
                                )
                            }
                        }
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return items.sortedWith(compareByDescending<RemoteMediaItem> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private suspend fun searchViaWebDavFallback(
        server: MediaServerEntity,
        keyword: String,
        rootPath: String,
        videosOnly: Boolean
    ): List<RemoteMediaItem> {
        val terms = keyword.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        val results = mutableListOf<RemoteMediaItem>()
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(rootPath to 0)
        val visited = mutableSetOf<String>()

        while (queue.isNotEmpty() && results.size < 60 && visited.size < 25) {
            coroutineContext.ensureActive()
            val (dir, depth) = queue.removeFirst()
            if (!visited.add(dir)) continue
            val entries = runCatching { listViaWebDav(server, dir) }.getOrDefault(emptyList())
            for (entry in entries) {
                if (entry.isDirectory && depth < 2) {
                    queue.add(entry.remotePath to depth + 1)
                } else if (!entry.isDirectory) {
                    if (videosOnly && !entry.isVideo) continue
                    val hay = "${entry.name} ${entry.title} ${entry.artist}".lowercase()
                    if (terms.all { hay.contains(it) }) {
                        results.add(entry)
                    }
                }
            }
        }
        return results
    }

    /**
     * Resolves a direct HTTP streaming URL and optional Authorization header for ExoPlayer
     * without downloading the file first (prefers OpenList raw_url, falls back to WebDAV Basic Auth).
     */
    suspend fun resolveStreamEndpoint(
        server: MediaServerEntity,
        remotePath: String
    ): Pair<String, String?> = withContext(Dispatchers.IO) {
        val mode = runCatching { ProtocolMode.valueOf(server.protocolMode) }
            .getOrDefault(ProtocolMode.OPENLIST_AUTO)

        if (mode == ProtocolMode.OPENLIST_AUTO) {
            val rawUrl = runCatching { fetchOpenListRawUrl(server, remotePath) }.getOrNull()
            if (!rawUrl.isNullOrBlank() && isValidHttpUrl(rawUrl)) {
                return@withContext rawUrl to null
            }
        }

        val davUrl = buildWebDavUrl(server, remotePath)
        davUrl to basicAuthHeader(server)
    }

    private suspend fun resolveDirectDownloadRequest(
        server: MediaServerEntity,
        remotePath: String
    ): Request {
        val (url, authHeader) = resolveStreamEndpoint(server, remotePath)
        val builder = Request.Builder().url(url).get()
        authHeader?.let { builder.header("Authorization", it) }
        return builder.build()
    }

    private suspend fun fetchOpenListRawUrl(server: MediaServerEntity, remotePath: String): String? {
        val base = normalizedBaseUrl(server)
        val token = ensureOpenListToken(server)
        val payload = JSONObject().apply {
            put("path", normalizePath(remotePath))
            put("password", "")
        }.toString()

        val reqBuilder = Request.Builder()
            .url("$base/api/fs/get")
            .post(payload.toRequestBody(jsonMediaType))
        if (!token.isNullOrBlank()) {
            reqBuilder.header("Authorization", token)
        }

        apiClient.newCall(reqBuilder.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return null
            val json = JSONObject(body)
            if (json.optInt("code", -1) != 200) return null
            val data = json.optJSONObject("data") ?: return null
            val raw = data.optString("raw_url", "")
            return raw.takeIf { it.isNotBlank() }
        }
    }

    suspend fun downloadFile(
        server: MediaServerEntity,
        remotePath: String,
        targetFile: File,
        allowedRootDir: File,
        onProgress: suspend (percent: Int, downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val canonicalRoot = allowedRootDir.canonicalFile
        val canonicalTarget = targetFile.canonicalFile
        require(canonicalTarget.path.startsWith(canonicalRoot.path + File.separator)) {
            "缓存路径安全校验失败"
        }
        canonicalTarget.parentFile?.mkdirs()

        val partFile = File(canonicalTarget.parentFile, "${canonicalTarget.name}.part")
        val request = resolveDirectDownloadRequest(server, remotePath)

        downloadClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("下载失败 (HTTP ${resp.code})")
            }
            val body = resp.body ?: error("远端文件响应为空")
            val totalBytes = body.contentLength()
            var downloaded = 0L
            var lastTickTime = System.currentTimeMillis()
            var lastTickBytes = 0L
            var lastEmittedPercent = -1

            body.byteStream().use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        val elapsedMs = now - lastTickTime
                        val percent = if (totalBytes > 0L) {
                            ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99)
                        } else {
                            ((downloaded / (1024 * 512)).toInt()).coerceIn(1, 95)
                        }

                        if (elapsedMs >= 400L || percent != lastEmittedPercent) {
                            val speed = if (elapsedMs > 0L) {
                                ((downloaded - lastTickBytes) * 1000L) / elapsedMs
                            } else 0L
                            lastTickTime = now
                            lastTickBytes = downloaded
                            lastEmittedPercent = percent
                            onProgress(percent, downloaded, totalBytes.coerceAtLeast(downloaded), speed)
                        }
                    }
                    output.flush()
                }
            }

            if (canonicalTarget.exists()) canonicalTarget.delete()
            if (!partFile.renameTo(canonicalTarget)) {
                partFile.copyTo(canonicalTarget, overwrite = true)
                partFile.delete()
            }
            onProgress(100, canonicalTarget.length(), canonicalTarget.length(), 0L)
            canonicalTarget
        }
    }

    suspend fun downloadSubtitleText(server: MediaServerEntity, remotePath: String): String =
        withContext(Dispatchers.IO) {
            val request = resolveDirectDownloadRequest(server, remotePath)
            apiClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("字幕下载失败 (HTTP ${resp.code})")
                val bytes = resp.body?.bytes() ?: error("字幕内容为空")
                decodeTextBytes(bytes)
            }
        }

    private fun decodeTextBytes(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        // Heuristic fallback to GB18030 if UTF-8 replacement characters appear (common for Chinese SRT/LRC)
        return if (utf8.contains('\uFFFD')) {
            runCatching { String(bytes, Charset.forName("GB18030")) }.getOrDefault(utf8)
        } else {
            utf8
        }
    }
}
