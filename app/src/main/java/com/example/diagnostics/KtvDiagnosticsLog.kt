package com.example.diagnostics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class DiagLevel(val tag: String) {
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERR")
}

enum class DiagCategory(val label: String) {
    PLAYER("播放器"),
    AUDIO("音频"),
    NETWORK("网络"),
    CACHE("缓存"),
    QUEUE("队列"),
    UI("界面"),
    AI("AI")
}

data class DiagLogEntry(
    val id: Long,
    val timeText: String,
    val level: DiagLevel,
    val category: DiagCategory,
    val message: String
)

/**
 * Thread-safe in-memory ring buffer capturing real KTV runtime telemetry
 * (player tracks, audio codecs, AudioManager volume/mode, network errors, AI agent loop)
 * so both users and the built-in AI Agent can inspect and diagnose live issues.
 */
object KtvDiagnosticsLog {

    private const val MAX_ENTRIES = 300
    private val idGen = AtomicLong(1L)
    private val lock = Any()
    private val buffer = ArrayDeque<DiagLogEntry>(MAX_ENTRIES + 8)
    private val _entries = MutableStateFlow<List<DiagLogEntry>>(emptyList())
    val entries: StateFlow<List<DiagLogEntry>> = _entries.asStateFlow()

    private fun nowTime(): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return fmt.format(Date())
    }

    fun log(level: DiagLevel, category: DiagCategory, message: String) {
        val entry = DiagLogEntry(
            id = idGen.getAndIncrement(),
            timeText = nowTime(),
            level = level,
            category = category,
            message = message.take(500)
        )
        synchronized(lock) {
            if (buffer.size >= MAX_ENTRIES) {
                buffer.removeFirst()
            }
            buffer.addLast(entry)
            _entries.value = buffer.toList()
        }
    }

    fun info(category: DiagCategory, message: String) = log(DiagLevel.INFO, category, message)
    fun warn(category: DiagCategory, message: String) = log(DiagLevel.WARN, category, message)
    fun error(category: DiagCategory, message: String) = log(DiagLevel.ERROR, category, message)

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _entries.value = emptyList()
        }
    }

    fun queryFormatted(categoryFilter: String? = null, limit: Int = 40): String {
        val safeLimit = limit.coerceIn(5, 120)
        val filterNorm = categoryFilter?.trim()?.uppercase().orEmpty()
        val snapshot = synchronized(lock) { buffer.toList() }
        val filtered = when {
            filterNorm.isBlank() || filterNorm == "ALL" -> snapshot
            filterNorm == "ERROR" || filterNorm == "ERR" -> snapshot.filter { it.level == DiagLevel.ERROR || it.level == DiagLevel.WARN }
            else -> snapshot.filter { it.category.name == filterNorm }
        }
        val slice = filtered.takeLast(safeLimit)
        if (slice.isEmpty()) {
            return "暂无匹配的运行日志（筛选=${filterNorm.ifEmpty { "ALL" }}）"
        }
        return slice.joinToString("\n") {
            "[${it.timeText}][${it.level.tag}][${it.category.name}] ${it.message}"
        }
    }
}
