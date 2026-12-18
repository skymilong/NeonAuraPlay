package com.example.ai

import com.example.data.model.AppMode
import com.example.diagnostics.DiagCategory
import com.example.diagnostics.KtvDiagnosticsLog
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

enum class CapabilityDomain(val order: Int, val displayTitle: String) {
    DIAGNOSTICS(1, "一、连接实测、诊断与日志"),
    SETTINGS(2, "二、模式、外观样式与全局设置"),
    MUSIC(3, "三、纯净音乐、有声书与定时倍速 (Jellyfin)"),
    KTV(4, "四、视频观影、K歌点歌、队列、歌单、字幕、缓存与局域网"),
    NAVIGATION(5, "五、显式页面导航与兜底 UI 操控")
}

/**
 * Single Source of Truth for every executable feature/capability in the app.
 *
 * Registering a feature as an [AppCapability] automatically exposes it to:
 * 1. Dynamic AI tool catalog prompt generation ([AppCapabilityRegistry.renderToolsPrompt])
 * 2. Live AI state perception ([AppCapabilityRegistry.renderStateSnapshot])
 * 3. Agent Loop duplicate-read guard ([AppCapabilityRegistry.isReadOnlyCall])
 * 4. Unified execution & diagnostics logging ([AppCapabilityRegistry.dispatch])
 */
data class AppCapability(
    val id: String,
    val domain: CapabilityDomain,
    val paramsHint: String = "{}",
    val description: String,
    val applicableModes: Set<AppMode> = setOf(AppMode.MUSIC, AppMode.VIDEO),
    val isReadOnly: Boolean = false,
    val readOnlySubActions: Set<String> = emptySet(),
    val stateContributor: (() -> String?)? = null,
    val execute: suspend (JSONObject) -> String
)

class AppCapabilityRegistry {

    private val capabilities = ConcurrentHashMap<String, AppCapability>()
    private val registrationOrder = mutableListOf<String>()
    private val lock = Any()

    fun register(capability: AppCapability) {
        val key = capability.id.trim().lowercase()
        require(key.isNotEmpty()) { "Capability id must not be blank" }
        synchronized(lock) {
            if (!capabilities.containsKey(key)) {
                registrationOrder.add(key)
            }
            capabilities[key] = capability.copy(id = key)
        }
    }

    fun registerAll(vararg items: AppCapability) {
        items.forEach(::register)
    }

    fun get(id: String): AppCapability? = capabilities[id.trim().lowercase()]

    fun hasCapability(id: String): Boolean = capabilities.containsKey(id.trim().lowercase())

    fun allCapabilities(): List<AppCapability> = synchronized(lock) {
        registrationOrder.mapNotNull { capabilities[it] }
    }

    fun isReadOnlyCall(tool: String, args: JSONObject): Boolean {
        val cap = get(tool) ?: return false
        if (cap.isReadOnly) return true
        if (cap.readOnlySubActions.isNotEmpty()) {
            val sub = args.optString("action", "").trim().lowercase()
            if (sub in cap.readOnlySubActions) return true
        }
        return false
    }

    /**
     * Dynamically renders the full AI tool catalog from all registered capabilities.
     * Guarantees zero prompt drift whenever new features are added.
     */
    fun renderToolsPrompt(activeMode: AppMode? = null): String {
        val all = allCapabilities()
        if (all.isEmpty()) return "（暂无已注册能力）"

        val grouped = all.groupBy { it.domain }.toSortedMap(compareBy { it.order })
        val sb = StringBuilder()
        var index = 1
        grouped.forEach { (domain, list) ->
            val modeTag = when {
                activeMode == AppMode.MUSIC && domain == CapabilityDomain.MUSIC -> " [当前模式]"
                activeMode == AppMode.VIDEO && domain == CapabilityDomain.KTV -> " [当前模式]"
                else -> ""
            }
            if (sb.isNotEmpty()) sb.append("\n\n")
            sb.append("【").append(domain.displayTitle).append(modeTag).append("】")
            list.forEach { cap ->
                sb.append('\n')
                    .append(index++)
                    .append(". ")
                    .append(cap.id)
                    .append(": ")
                    .append(cap.paramsHint)
                    .append(' ')
                    .append(cap.description)
            }
        }
        return sb.toString()
    }

    /**
     * Collects live state lines contributed by registered capabilities for the active mode,
     * ensuring newly added capabilities are automatically visible in AI context and inspect_app_state.
     */
    fun renderStateSnapshot(activeMode: AppMode? = null): String {
        val lines = allCapabilities()
            .filter { cap -> activeMode == null || activeMode in cap.applicableModes }
            .mapNotNull { cap ->
                runCatching { cap.stateContributor?.invoke()?.trim() }.getOrNull()
                    ?.takeIf { it.isNotEmpty() }
            }
            .distinct()
        return lines.joinToString("\n")
    }

    suspend fun dispatch(tool: String, args: JSONObject = JSONObject()): String {
        val key = tool.trim().lowercase()
        val cap = capabilities[key]
            ?: return "未找到已注册的能力接口：$tool"
        return try {
            val result = cap.execute(args)
            KtvDiagnosticsLog.info(
                DiagCategory.AI,
                "Capability[$key] -> ${result.lineSequence().firstOrNull().orEmpty().take(120)}"
            )
            result
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            val errMsg = "执行能力 [$key] 失败：${t.message ?: t.javaClass.simpleName}"
            KtvDiagnosticsLog.error(DiagCategory.AI, errMsg)
            errMsg
        }
    }
}
