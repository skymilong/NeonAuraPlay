package com.example.ai

import com.example.data.model.AiConfig
import com.example.data.model.AiProtocol
import com.example.data.network.SharedHttpClientPool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class AiToolAction(
    val tool: String,
    val args: JSONObject
)

data class AiCommandPlan(
    val reply: String,
    val actions: List<AiToolAction>,
    val thought: String = "",
    val continueLoop: Boolean = false
)

data class AiChatMessage(
    val id: Long = System.currentTimeMillis(),
    val isUser: Boolean,
    val text: String,
    val actionLogs: List<String> = emptyList()
)

class CustomAiServiceClient {

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val activeCall = AtomicReference<Call?>(null)

    private val client = SharedHttpClientPool.newClient(
        connectTimeoutSec = 15L,
        readTimeoutSec = 45L,
        writeTimeoutSec = 20L
    )

    fun cancelActiveRequest() {
        activeCall.getAndSet(null)?.cancel()
    }

    private fun validateBaseUrl(url: String): String {
        val cleaned = url.trim().trimEnd('/')
        val uri = URI(cleaned)
        val scheme = uri.scheme?.lowercase()
        require((scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()) {
            "AI 服务端点 URL 格式无效，请使用 http:// 或 https://"
        }
        return cleaned
    }

    suspend fun testConnection(config: AiConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val plan = sendCommand(
                config = config,
                userUtterance = "你好，请用一句话回复测试成功，不要调用工具。",
                appStateContext = "连接测试模式",
                uiNodesJson = "[]",
                history = emptyList()
            ).getOrThrow()
            "连接成功！模型回复：${plan.reply.take(80)}"
        }
    }

    suspend fun sendCommand(
        config: AiConfig,
        userUtterance: String,
        appStateContext: String,
        uiNodesJson: String,
        history: List<AiChatMessage>,
        toolsCatalogPrompt: String = "",
        agentScratchpad: String = "",
        forceFinalConclusion: Boolean = false
    ): Result<AiCommandPlan> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = validateBaseUrl(config.baseUrl)
            require(config.model.isNotBlank()) { "请先配置 AI 模型名称" }

            val systemInstruction = buildSystemPrompt(
                customPersona = config.systemPrompt,
                appStateContext = appStateContext,
                uiNodesJson = uiNodesJson,
                toolsCatalogPrompt = toolsCatalogPrompt,
                agentScratchpad = agentScratchpad,
                forceFinalConclusion = forceFinalConclusion
            )
            val rawResponse = when (config.protocol) {
                AiProtocol.OPENAI_COMPATIBLE -> callOpenAiCompatible(baseUrl, config, systemInstruction, userUtterance, history)
                AiProtocol.GEMINI_NATIVE -> callGeminiNative(baseUrl, config, systemInstruction, userUtterance, history)
            }
            parseAiPlan(rawResponse)
        }
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        config: AiConfig,
        systemInstruction: String,
        userUtterance: String,
        history: List<AiChatMessage>
    ): String {
        val endpoint = when {
            baseUrl.endsWith("/chat/completions") -> baseUrl
            baseUrl.endsWith("/v1") -> "$baseUrl/chat/completions"
            else -> "$baseUrl/v1/chat/completions"
        }
        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemInstruction)
            })
            history.takeLast(6).forEach { msg ->
                put(JSONObject().apply {
                    put("role", if (msg.isUser) "user" else "assistant")
                    put("content", msg.text)
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                put("content", userUtterance)
            })
        }

        val payload = JSONObject().apply {
            put("model", config.model.trim())
            put("messages", messages)
            put("temperature", 0.2)
        }.toString()

        val reqBuilder = Request.Builder()
            .url(endpoint)
            .post(payload.toRequestBody(jsonType))
        if (config.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        val call = client.newCall(reqBuilder.build())
        activeCall.set(call)
        try {
            call.execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("AI 接口返回 HTTP ${resp.code}：${body.take(180)}")
                }
                val json = JSONObject(body)
                val choices = json.optJSONArray("choices")
                if (choices == null || choices.length() == 0) error("AI 响应缺少 choices")
                return choices.getJSONObject(0)
                    .optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
            }
        } finally {
            activeCall.compareAndSet(call, null)
        }
    }

    private fun callGeminiNative(
        baseUrl: String,
        config: AiConfig,
        systemInstruction: String,
        userUtterance: String,
        history: List<AiChatMessage>
    ): String {
        val modelName = config.model.trim().removePrefix("models/")
        val endpoint = when {
            baseUrl.contains(":generateContent") -> baseUrl
            baseUrl.endsWith("/v1beta") || baseUrl.endsWith("/v1") -> "$baseUrl/models/$modelName:generateContent"
            else -> "$baseUrl/v1beta/models/$modelName:generateContent"
        }

        val contents = JSONArray().apply {
            history.takeLast(6).forEach { msg ->
                put(JSONObject().apply {
                    put("role", if (msg.isUser) "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userUtterance)))
            })
        }

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            })
            put("contents", contents)
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.2)
                put("responseMimeType", "application/json")
            })
        }.toString()

        val reqBuilder = Request.Builder()
            .url(endpoint)
            .post(payload.toRequestBody(jsonType))
        if (config.apiKey.isNotBlank()) {
            reqBuilder.header("x-goog-api-key", config.apiKey.trim())
        }

        val call = client.newCall(reqBuilder.build())
        activeCall.set(call)
        try {
            call.execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("Gemini 接口返回 HTTP ${resp.code}：${body.take(180)}")
                }
                val json = JSONObject(body)
                val candidates = json.optJSONArray("candidates")
                if (candidates == null || candidates.length() == 0) error("Gemini 响应为空")
                val parts = candidates.getJSONObject(0)
                    .optJSONObject("content")
                    ?.optJSONArray("parts")
                if (parts == null || parts.length() == 0) error("Gemini 内容为空")
                return parts.getJSONObject(0).optString("text", "")
            }
        } finally {
            activeCall.compareAndSet(call, null)
        }
    }

    internal fun buildSystemPrompt(
        customPersona: String,
        appStateContext: String,
        uiNodesJson: String,
        toolsCatalogPrompt: String = "",
        agentScratchpad: String = "",
        forceFinalConclusion: Boolean = false
    ): String {
        val scratchpadSection = if (agentScratchpad.isBlank()) {
            ""
        } else {
            "\n\n【本轮 Agent Loop 已执行工具的实时观测结果（请据此推理、修复或给出最终结论）】：\n$agentScratchpad"
        }

        val finalRule = if (forceFinalConclusion) {
            "\n\n【重要收尾指令】：工具观测阶段已结束。本步禁止再调用任何工具（\"actions\" 必须为 []，\"continue_loop\" 必须为 false）。请严格根据上面的实时状态与已采集到的日志/诊断结果，用清晰、分点、直击结论的中文在 \"reply\" 中给用户完整解答（说明原因、已确认事实与下一步建议）。"
        } else ""

        val catalogSection = toolsCatalogPrompt.ifBlank {
            "（当前未注入能力目录，仅支持直接对话回复）"
        }

        return """
$customPersona

你是一个具备多步 Agent Loop（思考 → 直接调用底层能力接口执行/观测 → 分析修复 → 结论）能力的智能媒体与音视频运维管家，拥有应用全部已注册功能模块的底层直连控制权限。
请严格只输出一个 JSON 对象，不要包含 Markdown 代码块之外的多余文字：
{
  "thought": "你当前一步的简短分析思路（可选）",
  "continue_loop": false,
  "reply": "给用户的简短自然中文回复（若 continue_loop=false 必须是完整清晰的最终结论）",
  "actions": [
    { "tool": "工具名", "args": { ... } }
  ]
}

核心执行权限与 Agent Loop 规则（务必严格遵守）：
1. 【底层无感直调，严禁为点按钮而跳转页面】：下方能力目录由应用运行时自动注册生成，涵盖定时停止、定时开始/停止播放计划、播放倍速、歌单增删、连接验证、日夜/样式包/模式切换、媒体库切换、搜歌点播与诊断修复。全部直接调用对应能力工具在后台原地完成，绝不要为了点按钮而调用 navigate 切页再 ui_click！
2. 【navigate 仅用于用户明确要求看页面】：只有当用户明确说出“打开设置页/跳到排麦队列/去看缓存页”等 UI 浏览意图时，才允许调用 navigate。
3. 【排查与多步验证】：当用户让你“验证连接、排查无声/401/失败、查看日志”时，优先调用只读诊断/实测能力并设置 "continue_loop": true；拿到真实返回结果后如无新工具要调用，必须立即总结原因、事实与建议，设 "continue_loop": false 且 "actions": []。
4. 【防死循环】：严禁重复调用相同参数且刚刚执行过的只读查询/测试工具；日志筛选为空时应改查 "ALL" 或直接给结论。
5. 常规控制/设置/点播/定时指令一次完成即可，设置 "continue_loop": false。

全量已注册底层能力目录（实时自动生成，无需跳页即可调用）：

$catalogSection

当前应用实时状态（含各能力模块自动上报）：
$appStateContext

当前屏幕上可直接操控的 UI 组件列表 (仅在当前屏 UI 交互需要时参考)：
$uiNodesJson$scratchpadSection$finalRule
        """.trimIndent()
    }

    internal fun parseAiPlan(rawText: String): AiCommandPlan {
        val cleaned = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val jsonStart = cleaned.indexOf('{')
        val jsonEnd = cleaned.lastIndexOf('}')
        if (jsonStart < 0 || jsonEnd <= jsonStart) {
            return AiCommandPlan(reply = cleaned.ifBlank { "好的，已完成。" }, actions = emptyList())
        }

        return runCatching {
            val obj = JSONObject(cleaned.substring(jsonStart, jsonEnd + 1))
            val reply = obj.optString("reply", "").ifBlank { "已为你执行操作。" }
            val thought = obj.optString("thought", "").trim()
            val continueLoop = obj.optBoolean("continue_loop", false)
            val arr = obj.optJSONArray("actions")
            val actions = mutableListOf<AiToolAction>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val tool = item.optString("tool", "").trim()
                    if (tool.isNotEmpty()) {
                        val args = item.optJSONObject("args") ?: JSONObject()
                        actions.add(AiToolAction(tool = tool, args = args))
                    }
                }
            }
            AiCommandPlan(
                reply = reply,
                actions = actions,
                thought = thought,
                continueLoop = continueLoop
            )
        }.getOrElse {
            AiCommandPlan(reply = cleaned.ifBlank { "收到指令。" }, actions = emptyList())
        }
    }
}
