package com.deepseek.android.core.mcp

import com.deepseek.android.data.McpServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * M604：把「MCP 工具循环」接到真实 API。
 *
 * 与主对话链路（流式 `AnthropicMessagesBackend`）**完全独立**：这里用 `stream=false` 的普通请求，
 * 目的只有一个 —— 先证明「模型愿意调我们的工具、我们能把结果回填、模型据此作答」这条链路成立。
 *
 * 端点与鉴权沿用现有后端：`{origin}/anthropic/v1/messages` + `x-api-key`。
 */
class McpChatRunner(
    apiBaseUrl: String,
    private val apiKey: String,
    private val model: String = "deepseek-chat",
    private val system: String = """
        你可以使用 MT（MCP 服务器）提供的工具读取手机文件、分析 APK。
        规则：
        1. 需要事实（文件内容、APK 结构、dex 数量等）时**先调用工具**，不要凭印象回答；
        1.1 **同一个工具不要反复调用**；拿到足够信息就立刻给结论，不要为了"更全"无限试探；
        2. **最终回答直接给结论**，不要只说"我分析了/我去看看"，也不要把过程复述一遍；
        3. 除非目标真的无法确定（例如设备上有多个同名应用且无法区分），否则**不要反问用户**，按最合理的目标直接做完；
        4. 结论用简洁列表或短段落，路径/数字要给准确。
    """.trimIndent(),
    private val maxTokens: Int = 2048,
    private val client: OkHttpClient = com.deepseek.android.core.backend.HttpClients.shared,
    /** M610：文本增量回调（非空时走流式，逐字回传给 UI）。 */
    private val onTextDelta: ((String) -> Unit)? = null,
) {

    private val endpoint: String = run {
        val base = apiBaseUrl.trim().trimEnd('/')
        val origin = when {
            base.endsWith("/v1") -> base.removeSuffix("/v1")
            base.contains("/anthropic") -> base.substringBefore("/anthropic")
            else -> base
        }
        "$origin/anthropic/v1/messages"
    }

    private val media = "application/json; charset=utf-8".toMediaType()

    /** M623：只有"最终回答"那一次请求才允许流式；工具阶段强制 stream=false。 */
    private var allowStream = false

    /**
     * 跑一轮"带工具"的对话。
     *
     * @param prompt 用户这句话
     * @param servers 已启用的 MCP 服务器（用于定位执行工具）
     * @param toolDefs 需要暴露给模型的工具定义（通常是 buildMcpToolDefs 的结果）
     * @param maxRounds 最多几轮（每轮一次请求）
     */
    fun run(
        prompt: String,
        servers: List<McpServer>,
        toolDefs: List<McpToolDef>,
        maxRounds: Int = 16,
        /** M618：把这轮之前的对话带上，否则模型看不到上下文（"继续"这种指令就废了）。 */
        history: List<Pair<String, String>> = emptyList(),
    ): ToolLoopResult {
        val messages = JSONArray()
        history.forEach { (role, text) ->
            if (text.isBlank()) return@forEach
            if (role != "user" && role != "assistant") return@forEach
            messages.put(
                JSONObject().apply {
                    put("role", role)
                    put("content", text)
                },
            )
        }
        messages.put(
            JSONObject().apply {
                put("role", "user")
                put("content", prompt)
            },
        )
        val byId = servers.associateBy { it.id }
        val toolsJson = toolsToJson(toolDefs)

        val loop = McpToolLoop(
            sendBody = { body -> post(body) },
            executeTool = { serverId, toolName, argsJson ->
                val server = byId[serverId] ?: error("找不到服务器：$serverId")
                McpClient(server).callTool(toolName, argsJson)
            },
            maxRounds = maxRounds,
        )
        val first = loop.run(messages) { msgs ->
            JSONObject().apply {
                put("model", model)
                put("max_tokens", maxTokens)
                put("stream", false)
                put("system", system)
                put("messages", msgs)
                if (toolsJson.length() > 0) put("tools", toolsJson)
            }.toString()
        }
        // M619：轮数用满时最后一句往往还是"我准备去做…"。再发一次**不带工具**的收尾请求，强制给结论。
        if (true) {   // M623：无论轮数是否用满，都补一次最终回答请求
            messages.put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", "以上工具结果已经足够。不要再调用任何工具，直接给出最终回答（列表或短段落），不要复述过程。")
                },
            )
            val body = JSONObject().apply {
                put("model", model)
                put("max_tokens", maxTokens)
                put("stream", false)
                put("system", system)
                put("messages", messages)
            }.toString()
            val postResult = runCatching { post(body) }
        val raw = postResult.getOrNull()
        if (com.deepseek.android.BuildConfig.DEBUG) {
            android.util.Log.d("McpRunner", "final ok=" + postResult.isSuccess + " len=" + (raw?.length ?: 0))
            postResult.exceptionOrNull()?.let { android.util.Log.d("McpRunner", "final fail: " + it.message) }
        }
        val finalText = raw
                ?.let { raw -> runCatching { JSONObject(raw) }.getOrNull() }
                ?.optJSONArray("content")
                ?.let { arr ->
                    (0 until arr.length()).joinToString("\n") { i ->
                        val b = arr.optJSONObject(i)
                        if (b?.optString("type") == "text") b.optString("text") else ""
                    }.trim()
                }
            if (!finalText.isNullOrBlank()) {
                return first.copy(
                    text = listOf(first.text, finalText).filter { it.isNotBlank() }.joinToString("\n\n"),
                )
            }
        }
        return first
    }

    private fun toolsToJson(defs: List<McpToolDef>): JSONArray {
        val arr = JSONArray()
        defs.forEach { d ->
            val schema = runCatching { JSONObject(d.inputSchemaJson) }.getOrNull()
                ?: JSONObject().put("type", "object")
            arr.put(
                JSONObject().apply {
                    put("name", d.name)
                    put("description", d.description)
                    put("input_schema", schema)
                },
            )
        }
        return arr
    }

    private fun post(body: String): String {
        val streaming = allowStream && onTextDelta != null
        val requestBody = if (streaming) {
            // 流式：把 body 里 stream 改成 true
            val obj = JSONObject(body).put("stream", true)
            obj.toString()
        } else {
            body
        }
        val req = Request.Builder()
            .url(endpoint)
            .header("x-api-key", apiKey)
            .header("content-type", "application/json")
            .header("accept", if (streaming) "text/event-stream" else "application/json")
            .post(requestBody.toRequestBody(media))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val err = resp.body?.string().orEmpty()
                throw McpToolLoop.LoopException("HTTP ${resp.code}：${err.take(300)}")
            }
            if (!streaming) return resp.body?.string().orEmpty()
            return readStream(resp)
        }
    }

    /**
     * M610：把 SSE 流**重建成一份普通响应 JSON**，交给 [McpToolLoop] 继续处理；
     * 文本增量通过 [onTextDelta] 实时回传（UI 逐字显示）。
     *
     * 事件：`message_start` / `content_block_start` / `content_block_delta` /
     * `content_block_stop` / `message_delta`(含 stop_reason) / `message_stop`。
     */
    private fun readStream(resp: okhttp3.Response): String {
        val blocks = sortedMapOf<Int, JSONObject>()
        val textBuf = HashMap<Int, StringBuilder>()
        val inputBuf = HashMap<Int, StringBuilder>()
        var stopReason = "end_turn"
        val src = resp.body?.source() ?: throw McpToolLoop.LoopException("流为空")
        while (true) {
            val line = src.readUtf8Line() ?: break
            if (!line.startsWith("data:")) continue
            val payload = line.removePrefix("data:").trim()
            if (payload.isEmpty() || payload == "[DONE]") continue
            val ev = runCatching { JSONObject(payload) }.getOrNull() ?: continue
            when (ev.optString("type")) {
                "message_delta" -> {
                    ev.optJSONObject("delta")?.optString("stop_reason")?.takeIf { it.isNotBlank() }?.let {
                        stopReason = it
                    }
                }
                "content_block_start" -> {
                    val idx = ev.optInt("index")
                    val block = ev.optJSONObject("content_block") ?: continue
                    blocks[idx] = block
                    if (block.optString("type") == "text") textBuf[idx] = StringBuilder(block.optString("text"))   // M624：start 可能自带首段文本
                    if (block.optString("type") == "tool_use") inputBuf[idx] = StringBuilder()
                }
                "content_block_delta" -> {
                    val idx = ev.optInt("index")
                    val delta = ev.optJSONObject("delta") ?: continue
                    when (delta.optString("type")) {
                        "text_delta" -> {
                            val piece = delta.optString("text")
                            if (piece.isNotEmpty()) {
                                textBuf.getOrPut(idx) { StringBuilder() }.append(piece)
                                onTextDelta?.invoke(piece)
                            }
                        }
                        "input_json_delta" -> {
                            inputBuf.getOrPut(idx) { StringBuilder() }.append(delta.optString("partial_json"))
                        }
                    }
                }
                "content_block_stop" -> {
                    val idx = ev.optInt("index")
                    val block = blocks[idx] ?: continue
                    when (block.optString("type")) {
                        "text" -> block.put("text", textBuf[idx]?.toString().orEmpty())
                        "tool_use" -> {
                            val raw = inputBuf[idx]?.toString().orEmpty()
                            block.put("input", runCatching { JSONObject(raw) }.getOrElse { JSONObject() })
                        }
                    }
                }
            }
        }
        val content = JSONArray()
        blocks.toSortedMap().forEach { (_, b) -> content.put(b) }
        return JSONObject().apply {
            put("content", content)
            put("stop_reason", stopReason)
        }.toString()
    }
}
