package com.example.ai

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ElectricCyan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

enum class AiNodeType {
    BUTTON,
    TEXT_INPUT,
    TOGGLE,
    TAB
}

data class AiUiNode(
    val id: String,
    val label: String,
    val type: AiNodeType,
    val screen: String,
    val currentValue: String = "",
    val onClick: (() -> Unit)? = null,
    val onInput: ((String) -> Unit)? = null
)

class AiUiRegistry {
    private val nodes = ConcurrentHashMap<String, AiUiNode>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _highlightedNodeId = MutableStateFlow<String?>(null)
    val highlightedNodeId: StateFlow<String?> = _highlightedNodeId.asStateFlow()

    private val _lastActionBanner = MutableStateFlow<String?>(null)
    val lastActionBanner: StateFlow<String?> = _lastActionBanner.asStateFlow()

    fun register(node: AiUiNode) {
        nodes[node.id] = node
    }

    fun unregister(id: String) {
        nodes.remove(id)
    }

    fun getAllNodes(): List<AiUiNode> = nodes.values.sortedBy { it.id }

    fun buildNodesSnapshotJson(): String {
        return getAllNodes().joinToString(separator = ",", prefix = "[", postfix = "]") { node ->
            val fields = buildList {
                add("\"id\":\"${escapeJson(node.id)}\"")
                add("\"label\":\"${escapeJson(node.label)}\"")
                add("\"type\":\"${escapeJson(node.type.name)}\"")
                add("\"screen\":\"${escapeJson(node.screen)}\"")
                if (node.currentValue.isNotBlank()) {
                    add("\"value\":\"${escapeJson(node.currentValue.take(60))}\"")
                }
            }
            "{${fields.joinToString(",")}}"
        }
    }

    private fun escapeJson(raw: String): String = buildString(raw.length + 8) {
        raw.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    fun performClick(nodeIdOrLabel: String): Result<String> {
        val node = findNode(nodeIdOrLabel)
            ?: return Result.failure(IllegalArgumentException("未在当前界面找到控件：$nodeIdOrLabel"))
        val handler = node.onClick
            ?: return Result.failure(IllegalStateException("控件「${node.label}」不支持点击操作"))
        flashHighlight(node.id, "AI 点击：${node.label}")
        handler.invoke()
        return Result.success("已点击「${node.label}」")
    }

    fun performInput(nodeIdOrLabel: String, text: String): Result<String> {
        val node = findNode(nodeIdOrLabel)
            ?: return Result.failure(IllegalArgumentException("未在当前界面找到输入框：$nodeIdOrLabel"))
        val handler = node.onInput
            ?: return Result.failure(IllegalStateException("控件「${node.label}」不支持文本输入"))
        flashHighlight(node.id, "AI 输入「${node.label}」：$text")
        handler.invoke(text)
        return Result.success("已在「${node.label}」输入：$text")
    }

    private fun findNode(query: String): AiUiNode? {
        nodes[query]?.let { return it }
        val lower = query.trim().lowercase()
        return nodes.values.firstOrNull { it.id.equals(lower, true) }
            ?: nodes.values.firstOrNull { it.label.lowercase() == lower }
            ?: nodes.values.firstOrNull { it.label.lowercase().contains(lower) || it.id.lowercase().contains(lower) }
    }

    private fun flashHighlight(nodeId: String, banner: String) {
        scope.launch {
            _highlightedNodeId.value = nodeId
            _lastActionBanner.value = banner
            delay(2200L)
            if (_highlightedNodeId.value == nodeId) {
                _highlightedNodeId.value = null
            }
            if (_lastActionBanner.value == banner) {
                _lastActionBanner.value = null
            }
        }
    }
}

val LocalAiUiRegistry = compositionLocalOf { AiUiRegistry() }

fun Modifier.aiControllable(
    id: String,
    label: String,
    type: AiNodeType,
    screen: String,
    currentValue: String = "",
    cornerRadius: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    onInput: ((String) -> Unit)? = null
): Modifier = composed {
    val registry = LocalAiUiRegistry.current
    val latestClick by rememberUpdatedState(onClick)
    val latestInput by rememberUpdatedState(onInput)
    val highlightedId by registry.highlightedNodeId.collectAsState()

    LaunchedEffect(id, label, type, screen, currentValue) {
        registry.register(
            AiUiNode(
                id = id,
                label = label,
                type = type,
                screen = screen,
                currentValue = currentValue,
                onClick = { latestClick?.invoke() },
                onInput = { value -> latestInput?.invoke(value) }
            )
        )
    }

    DisposableEffect(id) {
        onDispose {
            registry.unregister(id)
        }
    }

    if (highlightedId == id) {
        val transition = rememberInfiniteTransition(label = "ai_highlight")
        val alpha by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(380),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ai_border_alpha"
        )
        this.border(
            width = 2.5.dp,
            color = ElectricCyan.copy(alpha = alpha),
            shape = RoundedCornerShape(cornerRadius)
        )
    } else {
        this
    }
}
