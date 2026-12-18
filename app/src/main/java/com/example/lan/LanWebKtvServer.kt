package com.example.lan

import com.example.data.model.LanServerStatus
import com.example.data.model.RemoteMediaItem
import com.example.data.repo.KtvRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

interface LanPlaybackBridge {
    fun getPlaybackSnapshot(): JSONObject
    suspend fun handleControlAction(action: String, value: String?): String
}

class LanWebKtvServer(
    private val repository: KtvRepository,
    private val playbackBridge: LanPlaybackBridge
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private val activeGuests = ConcurrentHashMap<String, Long>()

    private val _status = MutableStateFlow(LanServerStatus())
    val status: StateFlow<LanServerStatus> = _status.asStateFlow()

    fun start(port: Int) {
        stop()
        val safePort = port.coerceIn(1024, 65535)
        acceptJob = scope.launch {
            try {
                val socket = ServerSocket(safePort)
                serverSocket = socket
                val ip = resolveLanIpv4Address()
                val settings = repository.settingsStore.getCurrentSettings()
                _status.value = LanServerStatus(
                    isRunning = true,
                    ipAddress = ip,
                    port = safePort,
                    url = "http://$ip:$safePort",
                    passcodeRequired = settings.lanRoomPasscode.isNotBlank(),
                    activeGuestCount = countRecentGuests(),
                    error = null
                )
                while (isActive && !socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    launch { handleClient(client) }
                }
            } catch (e: Exception) {
                _status.value = _status.value.copy(
                    isRunning = false,
                    error = "局域网点歌服务启动失败：${e.message}"
                )
            }
        }
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        _status.value = _status.value.copy(isRunning = false)
    }

    private fun countRecentGuests(): Int {
        val cutoff = System.currentTimeMillis() - 30 * 60_000L
        activeGuests.entries.removeIf { it.value < cutoff }
        return activeGuests.size
    }

    private fun touchGuest(username: String?) {
        val clean = username?.trim()?.take(24).orEmpty()
        if (clean.isNotEmpty()) {
            activeGuests[clean] = System.currentTimeMillis()
            _status.value = _status.value.copy(activeGuestCount = countRecentGuests())
        }
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 15_000
            val input = BufferedInputStream(client.getInputStream())
            val output = client.getOutputStream()

            val request = readHttpRequest(input) ?: return
            val pathOnly = request.path.substringBefore('?')
            val queryParams = parseQueryParams(request.path.substringAfter('?', ""))

            try {
                if (request.method == "OPTIONS") {
                    writeResponse(output, 204, "text/plain", "")
                    return
                }

                // Serve mobile web UI
                if (request.method == "GET" && (pathOnly == "/" || pathOnly == "/index.html")) {
                    writeResponse(output, 200, "text/html; charset=utf-8", MOBILE_WEB_HTML)
                    return
                }

                // Validate optional room passcode for /api/*
                if (pathOnly.startsWith("/api/")) {
                    val settings = repository.settingsStore.getCurrentSettings()
                    if (settings.lanRoomPasscode.isNotBlank()) {
                        val provided = request.headers["x-room-passcode"]
                            ?: queryParams["passcode"]
                            ?: runCatching { JSONObject(request.body).optString("passcode", "") }.getOrDefault("")
                        if (provided != settings.lanRoomPasscode) {
                            val err = JSONObject().apply {
                                put("ok", false)
                                put("requirePasscode", true)
                                put("error", "请输入正确的包厢口令")
                            }
                            writeResponse(output, 401, "application/json; charset=utf-8", err.toString())
                            return
                        }
                    }
                }

                val responseJson = routeApi(request.method, pathOnly, queryParams, request.body)
                writeResponse(output, 200, "application/json; charset=utf-8", responseJson.toString())
            } catch (e: Exception) {
                val err = JSONObject().apply {
                    put("ok", false)
                    put("error", e.message ?: "请求处理失败")
                }
                writeResponse(output, 500, "application/json; charset=utf-8", err.toString())
            }
        }
    }

    private suspend fun routeApi(
        method: String,
        path: String,
        query: Map<String, String>,
        body: String
    ): JSONObject {
        return when {
            method == "GET" && path == "/api/status" -> {
                touchGuest(query["user"])
                buildStatusJson()
            }

            method == "GET" && path == "/api/search" -> {
                val q = query["q"].orEmpty().trim()
                touchGuest(query["user"])
                val cachedList = repository.getCompletedCachedSongsSnapshot()
                val remoteList = if (q.isNotBlank()) {
                    repository.searchRemoteSongs(q, videosOnly = true).getOrDefault(emptyList())
                } else {
                    val server = repository.getActiveServer()
                    if (server != null) {
                        repository.browseDirectory(server.rootFolder).getOrDefault(emptyList())
                            .filter { it.isVideo }
                    } else emptyList()
                }
                val cachedPaths = cachedList.map { it.remotePath }.toSet()
                val arr = JSONArray()
                // Include matching cached songs first
                cachedList.filter {
                    q.isBlank() || it.title.contains(q, true) || it.artist.contains(q, true)
                }.forEach { song ->
                    arr.put(JSONObject().apply {
                        put("source", "cache")
                        put("cachedSongId", song.id)
                        put("serverId", song.serverId)
                        put("remotePath", song.remotePath)
                        put("name", song.fileName)
                        put("title", song.title)
                        put("artist", song.artist)
                        put("cached", true)
                    })
                }
                remoteList.filter { it.remotePath !in cachedPaths }.forEach { item ->
                    arr.put(JSONObject().apply {
                        put("source", "remote")
                        put("serverId", item.serverId)
                        put("remotePath", item.remotePath)
                        put("name", item.name)
                        put("title", item.title)
                        put("artist", item.artist)
                        put("sizeBytes", item.sizeBytes)
                        put("cached", false)
                    })
                }
                JSONObject().apply {
                    put("ok", true)
                    put("items", arr)
                }
            }

            method == "POST" && path == "/api/queue/add" -> {
                val json = JSONObject(body.ifBlank { "{}" })
                val username = json.optString("username", "好友").trim().take(24).ifEmpty { "好友" }
                val pin = json.optBoolean("pin", false)
                touchGuest(username)

                val cachedSongId = json.optLong("cachedSongId", -1L)
                val added = if (cachedSongId > 0L) {
                    val song = repository.getCachedSongById(cachedSongId)
                        ?: error("本地缓存歌曲不存在")
                    repository.enqueueCachedSong(song, username, pin)
                } else {
                    val serverId = json.optLong("serverId", repository.getActiveServer()?.id ?: 0L)
                    val remotePath = json.optString("remotePath", "")
                    val name = json.optString("name", remotePath.substringAfterLast('/'))
                    val title = json.optString("title", name)
                    val artist = json.optString("artist", "未知歌手")
                    val sizeBytes = json.optLong("sizeBytes", 0L)
                    require(remotePath.isNotBlank()) { "缺少歌曲路径" }
                    val item = RemoteMediaItem(
                        serverId = serverId,
                        remotePath = remotePath,
                        name = name,
                        isDirectory = false,
                        sizeBytes = sizeBytes,
                        title = title,
                        artist = artist,
                        parentPath = remotePath.substringBeforeLast('/', "").ifEmpty { "/" },
                        isVideo = true,
                        isSubtitle = false
                    )
                    repository.enqueueRemoteSong(item, username, pin)
                }
                JSONObject().apply {
                    put("ok", true)
                    put("message", "已为 $username 点歌《${added.title}》(第 ${added.roundIndex} 轮)")
                    put("status", buildStatusJson())
                }
            }

            method == "POST" && path == "/api/queue/pin" -> {
                val json = JSONObject(body.ifBlank { "{}" })
                val id = json.optLong("id", -1L)
                require(id > 0L) { "无效的队列编号" }
                repository.pinQueueItem(id)
                JSONObject().apply {
                    put("ok", true)
                    put("message", "已置顶插播")
                    put("status", buildStatusJson())
                }
            }

            method == "POST" && path == "/api/queue/remove" -> {
                val json = JSONObject(body.ifBlank { "{}" })
                val id = json.optLong("id", -1L)
                require(id > 0L) { "无效的队列编号" }
                repository.removeQueueItem(id)
                JSONObject().apply {
                    put("ok", true)
                    put("message", "已移除点歌")
                    put("status", buildStatusJson())
                }
            }

            method == "POST" && path == "/api/control" -> {
                val json = JSONObject(body.ifBlank { "{}" })
                val action = json.optString("action", "")
                val value = json.optString("value", "")
                touchGuest(json.optString("username", ""))
                val msg = playbackBridge.handleControlAction(action, value.ifBlank { null })
                JSONObject().apply {
                    put("ok", true)
                    put("message", msg)
                    put("status", buildStatusJson())
                }
            }

            method == "GET" && path == "/api/singers" -> {
                val filterUser = query["user"]?.trim().orEmpty()
                touchGuest(filterUser)
                val stats = repository.getAllSingerStatsSnapshot()
                val playlists = repository.getAllPersonalPlaylistsSnapshot()

                val statsArr = JSONArray()
                stats.filter { filterUser.isEmpty() || it.username.equals(filterUser, true) }
                    .take(50)
                    .forEach { s ->
                        statsArr.put(JSONObject().apply {
                            put("id", s.id)
                            put("username", s.username)
                            put("title", s.title)
                            put("artist", s.artist)
                            put("singCount", s.singCount)
                            put("lastSungAt", s.lastSungAt)
                        })
                    }

                val playlistArr = JSONArray()
                playlists.filter { filterUser.isEmpty() || it.username.equals(filterUser, true) }
                    .take(80)
                    .forEach { p ->
                        playlistArr.put(JSONObject().apply {
                            put("id", p.id)
                            put("username", p.username)
                            put("title", p.title)
                            put("artist", p.artist)
                        })
                    }

                JSONObject().apply {
                    put("ok", true)
                    put("stats", statsArr)
                    put("playlists", playlistArr)
                }
            }

            method == "POST" && path == "/api/playlist/add" -> {
                val json = JSONObject(body.ifBlank { "{}" })
                val username = json.optString("username", "好友").trim().take(24).ifEmpty { "好友" }
                val title = json.optString("title", "").trim()
                val artist = json.optString("artist", "").trim()
                require(title.isNotEmpty()) { "请输入歌名" }
                touchGuest(username)
                repository.addPersonalPlaylistItem(username, title, artist)
                JSONObject().apply {
                    put("ok", true)
                    put("message", "已加入 $username 的常唱歌单")
                }
            }

            method == "POST" && path == "/api/playlist/quick-order" -> {
                val json = JSONObject(body.ifBlank { "{}" })
                val username = json.optString("username", "好友").trim().take(24).ifEmpty { "好友" }
                val title = json.optString("title", "").trim()
                val artist = json.optString("artist", "").trim()
                val pin = json.optBoolean("pin", false)
                require(title.isNotEmpty()) { "缺少歌名" }
                touchGuest(username)

                val result = repository.quickOrderByNameFromOpenList(title, artist, username, pin)
                result.fold(
                    onSuccess = { queued ->
                        JSONObject().apply {
                            put("ok", true)
                            put("message", "已自动匹配并点播《${queued.title}》(正准备本地缓存)")
                            put("status", buildStatusJson())
                        }
                    },
                    onFailure = { err ->
                        JSONObject().apply {
                            put("ok", false)
                            put("error", err.message ?: "未在 OpenList 找到匹配 MV")
                        }
                    }
                )
            }

            else -> JSONObject().apply {
                put("ok", false)
                put("error", "接口不存在: $path")
            }
        }
    }

    private suspend fun buildStatusJson(): JSONObject {
        val settings = repository.settingsStore.getCurrentSettings()
        val queue = repository.getActiveQueueSnapshot()
        val queueArr = JSONArray()
        for (item in queue) {
            val cached = repository.getCachedSongById(item.cachedSongId)
            queueArr.put(JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("artist", item.artist)
                put("orderedBy", item.orderedBy)
                put("roundIndex", item.roundIndex)
                put("isPinned", item.isPinned)
                put("status", item.status)
                put("downloadStatus", cached?.downloadStatus ?: "QUEUED")
                put("downloadProgress", cached?.downloadProgress ?: 0)
            })
        }
        return JSONObject().apply {
            put("ok", true)
            put("fairRoundRobin", settings.fairRoundRobinEnabled)
            put("guestCount", countRecentGuests())
            put("playback", playbackBridge.getPlaybackSnapshot())
            put("queue", queueArr)
        }
    }

    private data class RawHttpRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: String
    )

    private fun readHttpRequest(input: BufferedInputStream): RawHttpRequest? {
        val headerBytes = ByteArrayOutputStream()
        var state = 0
        while (true) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> 4
                else -> 0
            }
            if (state == 4) break
            if (headerBytes.size() > 32 * 1024) return null
        }

        val headerStr = headerBytes.toString("UTF-8")
        val lines = headerStr.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val parts = lines[0].split(" ")
        if (parts.size < 2) return null
        val method = parts[0].uppercase()
        val path = parts[1]
        val headers = mutableMapOf<String, String>()
        for (i in 1 until lines.size) {
            val idx = lines[i].indexOf(':')
            if (idx > 0) {
                headers[lines[i].substring(0, idx).trim().lowercase()] =
                    lines[i].substring(idx + 1).trim()
            }
        }
        val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 256 * 1024) ?: 0
        val bodyBytes = ByteArray(contentLength)
        var readTotal = 0
        while (readTotal < contentLength) {
            val n = input.read(bodyBytes, readTotal, contentLength - readTotal)
            if (n == -1) break
            readTotal += n
        }
        return RawHttpRequest(method, path, headers, String(bodyBytes, 0, readTotal, Charsets.UTF_8))
    }

    private fun parseQueryParams(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return raw.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                k to v
            }
        }.toMap()
    }

    private fun writeResponse(output: OutputStream, statusCode: Int, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val statusText = when (statusCode) {
            200 -> "OK"
            204 -> "No Content"
            401 -> "Unauthorized"
            else -> "Error"
        }
        val header = buildString {
            append("HTTP/1.1 $statusCode $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(Charsets.UTF_8))
        output.write(bytes)
        output.flush()
    }

    fun resolveLanIpv4Address(): String {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces().toList()
            val candidates = interfaces
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .flatMap { nif ->
                    nif.inetAddresses.toList()
                        .filterIsInstance<Inet4Address>()
                        .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                        .map { nif.name.lowercase() to it.hostAddress.orEmpty() }
                }
            candidates.firstOrNull { (name, _) -> name.startsWith("wlan") || name.startsWith("eth") }?.second
                ?: candidates.firstOrNull { (_, ip) -> ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.") }?.second
                ?: candidates.firstOrNull()?.second
                ?: "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }

    companion object {
        // Self-contained responsive Obsidian Midnight Neon mobile web companion
        // Uses safe textContent DOM construction to avoid any XSS injection
        private val MOBILE_WEB_HTML = """
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
<title>NeonAuraPlay · 手机扫码点歌台</title>
<style>
  :root { --bg:#090910; --card:#131320; --elev:#1c1c2e; --border:#2e2e48; --pink:#ff2e88; --cyan:#00e5ff; --gold:#ffb800; --text:#f4f6ff; --muted:#9498b8; }
  * { box-sizing:border-box; }
  body { margin:0; font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif; background:radial-gradient(circle at top,#1c1028 0%,var(--bg) 48%); color:var(--text); padding-bottom:84px; }
  .header { position:sticky; top:0; z-index:20; background:rgba(9,9,16,.92); backdrop-filter:blur(12px); padding:14px 16px; border-bottom:1px solid var(--border); display:flex; align-items:center; justify-content:space-between; gap:10px; }
  .brand { font-size:18px; font-weight:800; background:linear-gradient(90deg,var(--pink),var(--cyan)); -webkit-background-clip:text; -webkit-text-fill-color:transparent; }
  .user-pill { background:var(--elev); border:1px solid var(--cyan); color:var(--cyan); padding:6px 12px; border-radius:999px; font-size:13px; font-weight:600; cursor:pointer; }
  .now-bar { margin:12px 16px; padding:12px 14px; border-radius:16px; background:linear-gradient(135deg,#24122e,#141b2d); border:1px solid #3c2650; }
  .now-title { font-weight:700; font-size:15px; }
  .now-sub { color:var(--muted); font-size:12px; margin-top:4px; }
  .section { padding:8px 16px; display:none; }
  .section.active { display:block; }
  .search-row { display:flex; gap:8px; margin-bottom:12px; }
  input { flex:1; background:var(--elev); border:1px solid var(--border); color:var(--text); border-radius:12px; padding:11px 14px; font-size:14px; outline:none; }
  input:focus { border-color:var(--pink); }
  button { border:none; border-radius:12px; padding:10px 14px; font-weight:700; font-size:13px; cursor:pointer; color:#fff; background:var(--pink); }
  button.sec { background:var(--elev); border:1px solid var(--border); color:var(--text); }
  button.cyan { background:rgba(0,229,255,.16); border:1px solid var(--cyan); color:var(--cyan); }
  button.gold { background:rgba(255,184,0,.16); border:1px solid var(--gold); color:var(--gold); }
  .card { background:var(--card); border:1px solid var(--border); border-radius:14px; padding:12px 14px; margin-bottom:10px; display:flex; align-items:center; justify-content:space-between; gap:10px; }
  .card-info { min-width:0; flex:1; }
  .song-title { font-weight:700; font-size:15px; white-space:nowrap; overflow:hidden; text-overflow:ellipsis; }
  .song-meta { font-size:12px; color:var(--muted); margin-top:4px; display:flex; flex-wrap:wrap; gap:6px; align-items:center; }
  .badge { font-size:11px; padding:2px 7px; border-radius:999px; font-weight:700; }
  .b-pink { background:rgba(255,46,136,.2); color:#ff74b0; }
  .b-cyan { background:rgba(0,229,255,.18); color:var(--cyan); }
  .b-gold { background:rgba(255,184,0,.2); color:var(--gold); }
  .actions { display:flex; gap:6px; flex-shrink:0; }
  .nav { position:fixed; bottom:0; left:0; right:0; background:rgba(13,13,24,.96); border-top:1px solid var(--border); display:grid; grid-template-columns:repeat(4,1fr); padding:8px 4px; z-index:30; }
  .nav button { background:transparent; color:var(--muted); border-radius:10px; padding:8px 4px; font-size:12px; }
  .nav button.active { color:var(--pink); background:rgba(255,46,136,.12); }
  .ctrl-grid { display:grid; grid-template-columns:repeat(2,1fr); gap:10px; margin-top:10px; }
  .ctrl-grid button { padding:16px 10px; font-size:14px; }
  .toast { position:fixed; top:68px; left:50%; transform:translateX(-50%); background:#18182b; border:1px solid var(--cyan); color:#fff; padding:9px 16px; border-radius:999px; font-size:13px; display:none; z-index:99; }
  .modal-bg { position:fixed; inset:0; background:rgba(0,0,0,.78); display:none; align-items:center; justify-content:center; padding:20px; z-index:100; }
  .modal { width:100%; max-width:360px; background:var(--card); border:1px solid var(--pink); border-radius:20px; padding:20px; }
  .modal h3 { margin:0 0 8px 0; }
  .modal p { margin:0 0 14px 0; font-size:13px; color:var(--muted); }
</style>
</head>
<body>
<div class="header">
  <div class="brand">NeonAuraPlay · 扫码点歌</div>
  <button id="userBtn" class="user-pill" type="button">未设置昵称</button>
</div>
<div class="now-bar">
  <div id="nowTitle" class="now-title">正在连接客厅 KTV 主机...</div>
  <div id="nowSub" class="now-sub">一人一首公平轮唱已就绪</div>
</div>

<div id="tab-search" class="section active">
  <div class="search-row">
    <input id="searchInput" placeholder="搜索 OpenList 曲库歌名 / 歌手..." />
    <button id="searchBtn" type="button">搜索</button>
  </div>
  <div id="searchList"></div>
</div>

<div id="tab-queue" class="section">
  <div class="card">
    <div class="card-info">
      <div class="song-title">排麦模式</div>
      <div id="fairStatus" class="song-meta">加载中...</div>
    </div>
    <button id="toggleFairBtn" class="cyan" type="button">切换模式</button>
  </div>
  <div id="queueList"></div>
</div>

<div id="tab-singers" class="section">
  <div class="search-row">
    <input id="plTitle" placeholder="录入我的常唱歌名（如：十年）" />
    <input id="plArtist" placeholder="歌手(选填)" style="max-width:110px" />
    <button id="addPlBtn" type="button">保存</button>
  </div>
  <div style="font-size:13px;color:var(--gold);font-weight:700;margin:8px 0;">我的常唱 & 想唱歌单（一键 OpenList 找歌下载）</div>
  <div id="playlistBox"></div>
  <div style="font-size:13px;color:var(--cyan);font-weight:700;margin:14px 0 8px;">包厢常唱统计榜</div>
  <div id="statsBox"></div>
</div>

<div id="tab-remote" class="section">
  <div class="ctrl-grid">
    <button id="btnPlayPause" type="button">播放 / 暂停</button>
    <button id="btnNext" class="gold" type="button">切歌（下一首）</button>
    <button id="btnReplay" class="sec" type="button">重唱本首</button>
    <button id="btnVocal" class="cyan" type="button">原唱 / 伴奏</button>
    <button id="btnVolDown" class="sec" type="button">音量 -</button>
    <button id="btnVolUp" class="sec" type="button">音量 +</button>
    <button id="btnSubMinus" class="sec" type="button">字幕提前 0.2s</button>
    <button id="btnSubPlus" class="sec" type="button">字幕延后 0.2s</button>
  </div>
</div>

<div class="nav">
  <button data-tab="search" class="active" type="button">点歌台</button>
  <button data-tab="queue" type="button">排麦队列</button>
  <button data-tab="singers" type="button">常唱歌单</button>
  <button data-tab="remote" type="button">遥控器</button>
</div>

<div id="toast" class="toast"></div>

<div id="userModal" class="modal-bg">
  <div class="modal">
    <h3>欢迎加入 NeonAuraPlay</h3>
    <p>请输入你的昵称，系统将按「一人一首」公平为你排麦并记录你的常唱歌单。</p>
    <div class="search-row"><input id="nickInput" placeholder="输入昵称（如：小明）" maxlength="20" /></div>
    <div id="passcodeWrap" class="search-row" style="display:none"><input id="passInput" placeholder="输入包厢 4 位口令" maxlength="12" /></div>
    <button id="saveUserBtn" style="width:100%" type="button">进入包厢点歌</button>
  </div>
</div>

<script>
const state = {
  user: localStorage.getItem('neon_ktv_user') || '',
  passcode: localStorage.getItem('neon_ktv_pass') || '',
  fair: true
};
function toast(msg){ const t=document.getElementById('toast'); t.textContent=msg; t.style.display='block'; clearTimeout(t._tm); t._tm=setTimeout(()=>t.style.display='none',2600); }
function headers(){ const h={'Content-Type':'application/json'}; if(state.passcode) h['X-Room-Passcode']=state.passcode; return h; }
async function api(url, opts={}){
  opts.headers = Object.assign(headers(), opts.headers || {});
  const res = await fetch(url, opts);
  const data = await res.json();
  if(res.status===401 || data.requirePasscode){
    document.getElementById('passcodeWrap').style.display='flex';
    openUserModal();
    throw new Error(data.error || '需要包厢口令');
  }
  return data;
}
function openUserModal(){
  document.getElementById('nickInput').value = state.user;
  document.getElementById('passInput').value = state.passcode;
  document.getElementById('userModal').style.display='flex';
}
function updateUserBtn(){
  document.getElementById('userBtn').textContent = state.user ? ('🎤 ' + state.user) : '设置昵称';
}
document.getElementById('userBtn').onclick = openUserModal;
document.getElementById('saveUserBtn').onclick = () => {
  const n = document.getElementById('nickInput').value.trim();
  if(!n){ toast('请输入昵称'); return; }
  state.user = n;
  state.passcode = document.getElementById('passInput').value.trim();
  localStorage.setItem('neon_ktv_user', state.user);
  localStorage.setItem('neon_ktv_pass', state.passcode);
  document.getElementById('userModal').style.display='none';
  updateUserBtn();
  refreshStatus(); doSearch(); loadSingers();
};

document.querySelectorAll('.nav button').forEach(btn=>{
  btn.onclick = ()=>{
    document.querySelectorAll('.nav button').forEach(b=>b.classList.remove('active'));
    document.querySelectorAll('.section').forEach(s=>s.classList.remove('active'));
    btn.classList.add('active');
    document.getElementById('tab-'+btn.dataset.tab).classList.add('active');
    if(btn.dataset.tab==='queue') refreshStatus();
    if(btn.dataset.tab==='singers') loadSingers();
  };
});

function el(tag, cls, text){ const e=document.createElement(tag); if(cls) e.className=cls; if(text!==undefined) e.textContent=text; return e; }

async function refreshStatus(){
  try {
    const data = await api('/api/status?user='+encodeURIComponent(state.user));
    state.fair = !!data.fairRoundRobin;
    const pb = data.playback || {};
    document.getElementById('nowTitle').textContent = pb.title ? ('正在演唱：' + pb.title + ' - ' + (pb.artist||'')) : '舞台空闲，快来点第一首歌吧！';
    document.getElementById('nowSub').textContent = (state.fair ? '一人一首公平轮唱' : '先点先唱顺序') + ' · 在线好友 ' + (data.guestCount||1) + ' 人 · ' + (pb.audioLabel||'');
    document.getElementById('fairStatus').textContent = state.fair ? '当前：一人一首轮唱（新朋友自动排入第1轮）' : '当前：按点歌时间顺序播放';
    renderQueue(data.queue || []);
  } catch(e){}
}

function renderQueue(items){
  const box = document.getElementById('queueList');
  box.textContent = '';
  if(!items.length){ box.appendChild(el('div','now-sub','队列暂无歌曲')); return; }
  items.forEach((item, idx)=>{
    const c = el('div','card');
    const info = el('div','card-info');
    info.appendChild(el('div','song-title',(idx+1)+'. '+item.title));
    const meta = el('div','song-meta');
    meta.appendChild(el('span','badge b-pink', item.orderedBy));
    if(item.isPinned) meta.appendChild(el('span','badge b-gold','置顶插播'));
    else meta.appendChild(el('span','badge b-cyan','第 '+item.roundIndex+' 轮'));
    const dlText = item.downloadStatus==='COMPLETED' ? '本地就绪' : (item.downloadStatus==='DOWNLOADING' ? ('下载中 '+item.downloadProgress+'%') : '排队缓存');
    meta.appendChild(el('span','', dlText));
    info.appendChild(meta);
    c.appendChild(info);
    if(item.status!=='PLAYING'){
      const act = el('div','actions');
      const pinBtn = el('button','gold','插播');
      pinBtn.onclick = async ()=>{ const r=await api('/api/queue/pin',{method:'POST',body:JSON.stringify({id:item.id})}); toast(r.message||'已插播'); refreshStatus(); };
      const rmBtn = el('button','sec','删');
      rmBtn.onclick = async ()=>{ const r=await api('/api/queue/remove',{method:'POST',body:JSON.stringify({id:item.id})}); toast(r.message||'已移除'); refreshStatus(); };
      act.appendChild(pinBtn); act.appendChild(rmBtn);
      c.appendChild(act);
    }
    box.appendChild(c);
  });
}

async function doSearch(){
  const q = document.getElementById('searchInput').value.trim();
  const box = document.getElementById('searchList');
  box.textContent = '正在搜索 OpenList 曲库...';
  try {
    const data = await api('/api/search?q='+encodeURIComponent(q)+'&user='+encodeURIComponent(state.user));
    box.textContent = '';
    const items = data.items || [];
    if(!items.length){ box.appendChild(el('div','now-sub','未找到匹配 MV，可在主机配置 OpenList 或更换关键词')); return; }
    items.forEach(item=>{
      const c = el('div','card');
      const info = el('div','card-info');
      info.appendChild(el('div','song-title', item.title));
      const meta = el('div','song-meta');
      meta.appendChild(el('span','', item.artist || '未知歌手'));
      meta.appendChild(el('span', item.cached ? 'badge b-gold' : 'badge b-cyan', item.cached ? '本地已缓存' : 'OpenList 云端'));
      info.appendChild(meta);
      c.appendChild(info);
      const act = el('div','actions');
      const addBtn = el('button','', '点歌');
      addBtn.onclick = ()=> orderItem(item, false);
      const pinBtn = el('button','gold', '插播');
      pinBtn.onclick = ()=> orderItem(item, true);
      act.appendChild(addBtn); act.appendChild(pinBtn);
      c.appendChild(act);
      box.appendChild(c);
    });
  } catch(e){ box.textContent = e.message; }
}
async function orderItem(item, pin){
  if(!state.user){ openUserModal(); return; }
  try {
    const r = await api('/api/queue/add',{method:'POST',body:JSON.stringify({
      username: state.user, pin, cachedSongId: item.cachedSongId || -1,
      serverId: item.serverId, remotePath: item.remotePath, name: item.name,
      title: item.title, artist: item.artist, sizeBytes: item.sizeBytes || 0
    })});
    toast(r.message || '点歌成功'); refreshStatus();
  } catch(e){ toast(e.message); }
}

async function loadSingers(){
  try {
    const data = await api('/api/singers?user='+encodeURIComponent(state.user));
    const allData = await api('/api/singers');
    const plBox = document.getElementById('playlistBox');
    plBox.textContent = '';
    const myPl = data.playlists || [];
    if(!myPl.length){ plBox.appendChild(el('div','now-sub','还没有录入个人歌单，上面输入歌名即可保存')); }
    myPl.forEach(p=>{
      const c = el('div','card');
      const info = el('div','card-info');
      info.appendChild(el('div','song-title', p.title));
      info.appendChild(el('div','song-meta', p.artist || p.username));
      c.appendChild(info);
      const btn = el('button','cyan','OpenList 找歌点播');
      btn.onclick = async ()=>{
        toast('正在从 OpenList 搜索《'+p.title+'》...');
        const r = await api('/api/playlist/quick-order',{method:'POST',body:JSON.stringify({username:state.user||'好友',title:p.title,artist:p.artist})});
        toast(r.ok ? r.message : r.error); refreshStatus();
      };
      c.appendChild(btn); plBox.appendChild(c);
    });
    const stBox = document.getElementById('statsBox');
    stBox.textContent = '';
    (allData.stats || []).forEach(s=>{
      const c = el('div','card');
      const info = el('div','card-info');
      info.appendChild(el('div','song-title', s.title));
      const meta = el('div','song-meta');
      meta.appendChild(el('span','badge b-pink', s.username));
      meta.appendChild(el('span','badge b-gold', '唱过 '+s.singCount+' 次'));
      meta.appendChild(el('span','', s.artist));
      info.appendChild(meta);
      c.appendChild(info);
      const btn = el('button','','再唱一遍');
      btn.onclick = async ()=>{
        toast('正在匹配《'+s.title+'》...');
        const r = await api('/api/playlist/quick-order',{method:'POST',body:JSON.stringify({username:state.user||s.username,title:s.title,artist:s.artist})});
        toast(r.ok ? r.message : r.error); refreshStatus();
      };
      c.appendChild(btn); stBox.appendChild(c);
    });
  } catch(e){}
}

document.getElementById('searchBtn').onclick = doSearch;
document.getElementById('searchInput').onkeydown = e => { if(e.key==='Enter') doSearch(); };
document.getElementById('addPlBtn').onclick = async ()=>{
  const title = document.getElementById('plTitle').value.trim();
  const artist = document.getElementById('plArtist').value.trim();
  if(!title){ toast('请输入歌名'); return; }
  const r = await api('/api/playlist/add',{method:'POST',body:JSON.stringify({username:state.user||'好友',title,artist})});
  document.getElementById('plTitle').value=''; document.getElementById('plArtist').value='';
  toast(r.message||'已保存'); loadSingers();
};
async function sendCtrl(action, value){
  try {
    const r = await api('/api/control',{method:'POST',body:JSON.stringify({action,value,username:state.user})});
    toast(r.message||'已执行'); refreshStatus();
  } catch(e){ toast(e.message); }
}
document.getElementById('toggleFairBtn').onclick = ()=> sendCtrl('toggle_fair', String(!state.fair));
document.getElementById('btnPlayPause').onclick = ()=> sendCtrl('play_pause');
document.getElementById('btnNext').onclick = ()=> sendCtrl('next');
document.getElementById('btnReplay').onclick = ()=> sendCtrl('replay');
document.getElementById('btnVocal').onclick = ()=> sendCtrl('toggle_vocal');
document.getElementById('btnVolDown').onclick = ()=> sendCtrl('volume_down');
document.getElementById('btnVolUp').onclick = ()=> sendCtrl('volume_up');
document.getElementById('btnSubMinus').onclick = ()=> sendCtrl('sub_offset','-200');
document.getElementById('btnSubPlus').onclick = ()=> sendCtrl('sub_offset','200');

updateUserBtn();
if(!state.user) openUserModal();
refreshStatus(); doSearch();
setInterval(refreshStatus, 3500);
</script>
</body>
</html>
        """.trimIndent()
    }
}
