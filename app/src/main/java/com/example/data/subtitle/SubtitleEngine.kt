package com.example.data.subtitle

import com.example.data.local.MediaServerEntity
import com.example.data.model.SubtitleCandidate
import com.example.data.model.SubtitleCue
import com.example.data.model.SubtitleSourceType
import com.example.data.network.OpenListWebDavClient
import com.example.data.network.SharedHttpClientPool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object SubtitleParser {

    fun parse(content: String, formatHint: String? = null): List<SubtitleCue> {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return emptyList()
        val ext = formatHint?.lowercase()?.trimStart('.') ?: detectFormat(trimmed)
        return when (ext) {
            "lrc" -> parseLrc(trimmed)
            "srt" -> parseSrt(trimmed)
            "vtt" -> parseVtt(trimmed)
            "ass", "ssa" -> parseAss(trimmed)
            else -> {
                val lrc = parseLrc(trimmed)
                if (lrc.isNotEmpty()) lrc else parseSrt(trimmed)
            }
        }
    }

    private fun detectFormat(text: String): String = when {
        text.startsWith("WEBVTT", ignoreCase = true) -> "vtt"
        text.contains("[Events]", ignoreCase = true) && text.contains("Dialogue:", ignoreCase = true) -> "ass"
        text.contains("-->") -> "srt"
        Regex("\\[\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?]").containsMatchIn(text) -> "lrc"
        else -> "lrc"
    }

    fun parseLrc(text: String): List<SubtitleCue> {
        val timeRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")
        val wordTagRegex = Regex("<\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?>")
        val entries = mutableListOf<Pair<Long, String>>()

        text.lines().forEach { rawLine ->
            val matches = timeRegex.findAll(rawLine).toList()
            if (matches.isEmpty()) return@forEach
            val lyric = rawLine
                .replace(timeRegex, "")
                .replace(wordTagRegex, "")
                .trim()
            if (lyric.isEmpty()) return@forEach

            matches.forEach { m ->
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val startMs = (min * 60_000L) + (sec * 1_000L) + ms
                entries.add(startMs to lyric)
            }
        }

        val sorted = entries.sortedBy { it.first }
        return sorted.mapIndexed { index, (start, lyric) ->
            val nextStart = sorted.getOrNull(index + 1)?.first ?: (start + 6_000L)
            val endMs = (nextStart - 60L).coerceAtLeast(start + 800L)
            SubtitleCue(startMs = start, endMs = endMs, text = lyric)
        }
    }

    fun parseSrt(text: String): List<SubtitleCue> {
        val timeRegex = Regex("(\\d{1,2}):(\\d{2}):(\\d{2})[,.](\\d{1,3})\\s*-->\\s*(\\d{1,2}):(\\d{2}):(\\d{2})[,.](\\d{1,3})")
        val cues = mutableListOf<SubtitleCue>()
        val blocks = text.replace("\r\n", "\n").split(Regex("\n{2,}"))

        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size < 2) continue
            val timeLineIndex = lines.indexOfFirst { it.contains("-->") }
            if (timeLineIndex < 0) continue
            val match = timeRegex.find(lines[timeLineIndex]) ?: continue
            val startMs = toMillis(
                match.groupValues[1],
                match.groupValues[2],
                match.groupValues[3],
                match.groupValues[4]
            )
            val endMs = toMillis(
                match.groupValues[5],
                match.groupValues[6],
                match.groupValues[7],
                match.groupValues[8]
            )
            val body = lines.drop(timeLineIndex + 1)
                .joinToString("\n")
                .replace(Regex("<[^>]+>"), "")
                .trim()
            if (body.isNotEmpty()) {
                cues.add(SubtitleCue(startMs, endMs.coerceAtLeast(startMs + 500L), body))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    fun parseVtt(text: String): List<SubtitleCue> {
        val cleaned = text.replace("\r\n", "\n")
            .replace(Regex("(\\d{2}:\\d{2}\\.\\d{3})\\s*-->\\s*(\\d{2}:\\d{2}\\.\\d{3})")) { m ->
                "00:${m.groupValues[1]} --> 00:${m.groupValues[2]}"
            }
        return parseSrt(cleaned)
    }

    fun parseAss(text: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val assTimeRegex = Regex("(\\d+):(\\d{2}):(\\d{2})[.:](\\d{1,3})")

        text.lines().forEach { line ->
            val trimmed = line.trim()
            if (!trimmed.startsWith("Dialogue:", ignoreCase = true)) return@forEach
            val payload = trimmed.substringAfter(':').trim()
            val parts = payload.split(",", limit = 10)
            if (parts.size < 10) return@forEach

            val startMatch = assTimeRegex.find(parts[1].trim()) ?: return@forEach
            val endMatch = assTimeRegex.find(parts[2].trim()) ?: return@forEach

            val startMs = toAssMillis(startMatch)
            val endMs = toAssMillis(endMatch)
            val rawText = parts[9]
                .replace(Regex("\\{[^}]*}"), "")
                .replace("\\N", "\n")
                .replace("\\n", "\n")
                .replace("\\h", " ")
                .trim()
            if (rawText.isNotEmpty()) {
                cues.add(SubtitleCue(startMs, endMs.coerceAtLeast(startMs + 500L), rawText))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    private fun toMillis(h: String, m: String, s: String, ms: String): Long {
        val hours = h.toLongOrNull() ?: 0L
        val mins = m.toLongOrNull() ?: 0L
        val secs = s.toLongOrNull() ?: 0L
        val millis = ms.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return hours * 3_600_000L + mins * 60_000L + secs * 1_000L + millis
    }

    private fun toAssMillis(match: MatchResult): Long {
        val h = match.groupValues[1].toLongOrNull() ?: 0L
        val m = match.groupValues[2].toLongOrNull() ?: 0L
        val s = match.groupValues[3].toLongOrNull() ?: 0L
        val cs = match.groupValues[4]
        val ms = when (cs.length) {
            1 -> (cs.toLongOrNull() ?: 0L) * 100L
            2 -> (cs.toLongOrNull() ?: 0L) * 10L
            else -> cs.take(3).toLongOrNull() ?: 0L
        }
        return h * 3_600_000L + m * 60_000L + s * 1_000L + ms
    }

    fun findActiveCueIndex(cues: List<SubtitleCue>, positionMs: Long, offsetMs: Long): Int {
        if (cues.isEmpty()) return -1
        val adjusted = positionMs + offsetMs
        var low = 0
        var high = cues.lastIndex
        var candidate = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val cue = cues[mid]
            if (adjusted < cue.startMs) {
                high = mid - 1
            } else {
                candidate = mid
                low = mid + 1
            }
        }
        return if (candidate >= 0 && adjusted <= cues[candidate].endMs + 2500L) candidate else -1
    }
}

class SubtitleSearchService(
    private val openListClient: OpenListWebDavClient
) {
    private val httpClient = SharedHttpClientPool.newClient(
        connectTimeoutSec = 12L,
        readTimeoutSec = 20L,
        writeTimeoutSec = 15L
    )

    suspend fun findSameDirectorySubtitles(
        server: MediaServerEntity,
        videoRemotePath: String
    ): List<SubtitleCandidate> = withContext(Dispatchers.IO) {
        val parentDir = videoRemotePath.substringBeforeLast('/', "").ifEmpty { "/" }
        val videoBaseName = videoRemotePath.substringAfterLast('/').substringBeforeLast('.').lowercase()

        val entries = runCatching { openListClient.listDirectory(server, parentDir) }.getOrDefault(emptyList())
        entries
            .filter { it.isSubtitle }
            .sortedByDescending { sub ->
                val subBase = sub.name.substringBeforeLast('.').lowercase()
                when {
                    subBase == videoBaseName -> 100
                    subBase.startsWith(videoBaseName) || videoBaseName.startsWith(subBase) -> 80
                    else -> 20
                }
            }
            .map { sub ->
                SubtitleCandidate(
                    id = "openlist_dir:${sub.remotePath}",
                    title = sub.name,
                    artist = "OpenList 同目录 (${parentDir})",
                    format = sub.name.substringAfterLast('.', "lrc").lowercase(),
                    sourceType = SubtitleSourceType.OPENLIST_SAME_DIR,
                    remotePath = sub.remotePath,
                    serverId = server.id
                )
            }
    }

    suspend fun searchOpenListSubtitles(
        server: MediaServerEntity,
        keyword: String
    ): List<SubtitleCandidate> = withContext(Dispatchers.IO) {
        if (keyword.isBlank()) return@withContext emptyList()
        val entries = runCatching {
            openListClient.searchMedia(server, keyword, server.rootFolder, videosOnly = false)
        }.getOrDefault(emptyList())

        entries
            .filter { it.isSubtitle }
            .take(20)
            .map { sub ->
                SubtitleCandidate(
                    id = "openlist_search:${sub.remotePath}",
                    title = sub.name,
                    artist = sub.parentPath,
                    format = sub.name.substringAfterLast('.', "lrc").lowercase(),
                    sourceType = SubtitleSourceType.OPENLIST_SEARCH,
                    remotePath = sub.remotePath,
                    serverId = server.id
                )
            }
    }

    suspend fun searchLrcLibOnline(query: String): List<SubtitleCandidate> = withContext(Dispatchers.IO) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return@withContext emptyList()
        val encoded = URLEncoder.encode(cleaned, "UTF-8")
        val request = Request.Builder()
            .url("https://lrclib.net/api/search?q=$encoded")
            .header("User-Agent", "NeonAuraPlay/${com.example.BuildConfig.VERSION_NAME}")
            .get()
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val body = resp.body?.string().orEmpty()
                val array = JSONArray(body)
                val list = mutableListOf<SubtitleCandidate>()
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val synced = obj.optString("syncedLyrics", "").takeIf { it.isNotBlank() && it != "null" }
                    val plain = obj.optString("plainLyrics", "").takeIf { it.isNotBlank() && it != "null" }
                    val content = synced ?: plain ?: continue
                    val track = obj.optString("trackName", cleaned)
                    val artist = obj.optString("artistName", "未知歌手")
                    val duration = obj.optDouble("duration", 0.0).toInt().takeIf { it > 0 }
                    list.add(
                        SubtitleCandidate(
                            id = "lrclib:${obj.optLong("id", i.toLong())}",
                            title = if (synced != null) "$track [时间轴同步]" else "$track [纯文本]",
                            artist = artist,
                            format = "lrc",
                            sourceType = SubtitleSourceType.LRCLIB_ONLINE,
                            rawContent = if (synced != null) synced else convertPlainToSimpleLrc(plain!!),
                            durationSec = duration
                        )
                    )
                }
                list
            }
        }.getOrDefault(emptyList())
    }

    private fun convertPlainToSimpleLrc(plain: String): String {
        return plain.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapIndexed { idx, line ->
                val sec = idx * 4
                val mm = sec / 60
                val ss = sec % 60
                String.format("[%02d:%02d.00]%s", mm, ss, line)
            }
            .joinToString("\n")
    }

    fun loadLocalSubtitleCues(localPath: String?, formatHint: String?): List<SubtitleCue> {
        if (localPath.isNullOrBlank()) return emptyList()
        val file = File(localPath)
        if (!file.exists() || !file.canRead()) return emptyList()
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return emptyList()
        return SubtitleParser.parse(text, formatHint ?: file.extension)
    }
}
