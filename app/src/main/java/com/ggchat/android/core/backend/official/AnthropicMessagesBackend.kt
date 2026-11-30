package com.ggchat.android.core.backend.official

import com.ggchat.android.core.backend.ChatBackend
import com.ggchat.android.core.backend.ChatRequest
import com.ggchat.android.core.backend.ChatTurn
import com.ggchat.android.core.backend.StreamChunk
import com.ggchat.android.data.TonePreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * M490：**API 官方近似模式** —— 用官方 Web 客户端（公开说明）的协议调 `api.deepseek.com`。
 *
 * 不碰 `chat.deepseek.com`（不转发、不冒充客户端），完全走官方公开 API：
 * ```
 * POST {origin}/anthropic/v1/messages
 * headers: x-api-key
 * body: model, system, messages[latest_reminder, ...], thinking{type},
 *       tools[read_url(, web_search)], safety_check{level:high}, stream:true
 * ```
 *
 * 官方源码里 `system` 只有一句身份，真正影响"体感"的是 `latest_reminder`
 * （日期/星期/地点/平台/语言）与 `thinking`/`tools`。
 *
 * M495：声明 `deepseek_web_search` 后服务端会进「扩展模式」，回流
 * `server_tool_use` / `web_search_tool_result` / `web_fetch_tool_result` /
 * `citations_delta`。这里把它们翻译成 UI 已经认识的两种事件：
 * - 工具步骤 → `StreamChunk.ToolEvent`（与第三方接口的 `server_tool_event` 同一套 JSON，
 *   复用 `StreamPatchBuilder` + `ChatStreamReducer`，落到 `ToolSearchFragment`/`ToolOpenFragment`）
 * - 引用 → `StreamChunk.Annotations`（`url_citation` 数组，end_index 取该文本块结束时的正文长度）
 */
class AnthropicMessagesBackend(
    apiBaseUrl: String,
    private val apiKey: String,
    private val preset: TonePreset,
) : ChatBackend {

    private val endpoint: String = run {
        val base = apiBaseUrl.trim().trimEnd('/')
        val origin = when {
            base.endsWith("/v1") -> base.removeSuffix("/v1")
            base.contains("/anthropic") -> base.substringBefore("/anthropic")
            else -> base
        }
        "$origin/anthropic/v1/messages"
    }

    // M529：共享全局 client（连接复用），不再每条消息新建
    private val client: OkHttpClient = com.ggchat.android.core.backend.HttpClients.shared

    private val media = "application/json; charset=utf-8".toMediaType()
    private val json = Json { ignoreUnknownKeys = true }

    /** 流里每个 content block 的状态（服务端按 index 区分）。 */
    private class BlockState {
        var type: String = ""
        var toolId: String? = null
        var toolName: String? = null
        var action: String? = null
        var kind: String = "search"
        var queries: List<String> = emptyList()
        var pageUrl: String? = null
        var pageTitle: String? = null
        var resultPages: List<Pair<String, String>> = emptyList()
        val pendingCitations = mutableListOf<Pair<String, String?>>()
        val citationKeys = HashSet<String>()
    }

    override fun chat(request: ChatRequest): Flow<StreamChunk> = flow {
        val body = buildMessagesBody(request, preset)
        // M508 调试：确认阅读链接块（含 signature）确实进了请求体
        if (com.ggchat.android.BuildConfig.DEBUG) {
            val text = body.toString()
            android.util.Log.d(
                "M508Dbg",
                "hasReadLinkBlock=${text.contains("\"web_fetch_tool_result\"")}" +
                    " hasSignature=${text.contains("\"signature\":\"")}" +
                    " msgs=${request.messages.size}",
            )
        }

        val req = Request.Builder()
            .url(endpoint)
            .header("x-api-key", apiKey)
            .header("content-type", "application/json")
            .header("accept", "text/event-stream")
            // M676：文档块（PDF/Office）需要 Files API 的 beta 头，否则服务端 400
            .header("anthropic-beta", "files-api-2025-04-14")
            .post(body.toString().toRequestBody(media))
            .build()

        val blocks = HashMap<Int, BlockState>()
        // 已发出的引用（url/title/end_index），每次 citations 结束就整批发给 UI
        val citations = mutableListOf<Triple<String, String?, Int>>()
        var answerLength = 0
        var stopped = false
        // M505：`stop_reason`（`max_tokens` = 被输出上限截断，官方据此允许「继续生成」）
        var stopReason: String? = null
        // M509：用量（message_start 的先存着，message_delta 的覆盖它）
        var lastUsage: StreamChunk.Usage? = null
        var firstUsage: StreamChunk.Usage? = null

        fun stateOf(index: Int): BlockState = blocks.getOrPut(index) { BlockState() }

        suspend fun flushCitations() {
            if (citations.isEmpty()) return
            emit(StreamChunk.Annotations(citationsJson(citations)))
        }

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                emit(StreamChunk.Failure("HTTP ${resp.code}: ${resp.body?.string()?.take(300)}"))
                return@use
            }
            val source = resp.body?.source() ?: return@use
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val payload = line.removePrefix("data:").trim()
                if (payload.isEmpty()) continue
                val obj = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: continue
                val type = (obj["type"] as? JsonPrimitive)?.contentOrNull
                val index = (obj["index"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: -1
                when (type) {
                    "message_start" -> {
                        // M509：message_start 只带第一步的输入用量，最终以 message_delta 为准
                        val u = (obj["message"] as? JsonObject)?.get("usage") as? JsonObject
                        if (u != null) firstUsage = parseUsage(u)
                    }
                    "content_block_start" -> {
                        val block = (obj["content_block"] as? JsonObject) ?: continue
                        val blockType = (block["type"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                        val state = stateOf(index)
                        state.type = blockType
                        when (blockType) {
                            "thinking" -> (block["thinking"] as? JsonPrimitive)?.contentOrNull
                                ?.takeIf { it.isNotEmpty() }?.let { emit(StreamChunk.Reasoning(it)) }
                            "text" -> (block["text"] as? JsonPrimitive)?.contentOrNull
                                ?.takeIf { it.isNotEmpty() }?.let {
                                    answerLength += it.length
                                    emit(StreamChunk.Content(it))
                                }
                            "server_tool_use" -> {
                                state.toolId = block.str("id")
                                state.toolName = block.str("name")
                                state.kind = block.str("kind") ?: "search"
                                val input = block["input"] as? JsonObject
                                state.action = input?.str("action")
                                state.queries = (input?.get("queries") as? JsonArray)
                                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                                    .orEmpty()
                                state.pageUrl = input?.str("url")
                                // 官方只回传 read_link；按 action 判定最稳（kind 有时缺省）
                                if (state.action == "read_link" || state.kind == "read_link") {
                                    if (com.ggchat.android.BuildConfig.DEBUG) {
                                        android.util.Log.d("ReadLinkDbg", "use id=${state.toolId}")
                                    }
                                    emit(StreamChunk.ReadLink(useJson = block.toString()))
                                }
                                emit(StreamChunk.ToolEvent(toolStartedJson(state)))
                            }
                            "web_search_tool_result" -> {
                                state.toolId = block.str("tool_use_id")
                                emit(StreamChunk.ToolEvent(toolCompletedSearchJson(block)))
                            }
                            "web_fetch_tool_result" -> {
                                state.toolId = block.str("tool_use_id")
                                // 深度思考搜索里 open_page 的抓取 kind=deep_search，不回传；其余按 read_link 处理
                                if (block.str("kind") != "deep_search") {
                                    if (com.ggchat.android.BuildConfig.DEBUG) {
                                        android.util.Log.d(
                                            "ReadLinkDbg",
                                            "result id=${block.str("tool_use_id")} kind=${block.str("kind")}" +
                                                " sigLen=${block.str("signature")?.length ?: 0}",
                                        )
                                    }
                                    emit(StreamChunk.ReadLink(resultJson = block.toString()))
                                }
                                emit(StreamChunk.ToolEvent(toolCompletedFetchJson(block)))
                            }
                        }
                    }
                    "content_block_delta" -> {
                        val delta = (obj["delta"] as? JsonObject) ?: continue
                        when ((delta["type"] as? JsonPrimitive)?.contentOrNull) {
                            "thinking_delta" -> (delta["thinking"] as? JsonPrimitive)?.contentOrNull
                                ?.takeIf { it.isNotEmpty() }?.let { emit(StreamChunk.Reasoning(it)) }
                            "text_delta" -> (delta["text"] as? JsonPrimitive)?.contentOrNull
                                ?.takeIf { it.isNotEmpty() }?.let {
                                    answerLength += it.length
                                    emit(StreamChunk.Content(it))
                                }
                            "citations_delta" -> {
                                val citation = delta["citation"] as? JsonObject ?: continue
                                val url = citation.str("url") ?: continue
                                val state = stateOf(index)
                                if (state.citationKeys.add(url)) {
                                    state.pendingCitations += url to citation.str("title")
                                }
                            }
                        }
                    }
                    "content_block_stop" -> {
                        val state = blocks[index] ?: continue
                        // 服务端约定：引用位置 = 挂了引用的文本块末尾（官方 公开说明 view.ts 的 joinTextBlocks）
                        if (state.pendingCitations.isNotEmpty()) {
                            state.pendingCitations.forEach { (url, title) ->
                                citations += Triple(url, title, answerLength)
                            }
                            state.pendingCitations.clear()
                            flushCitations()
                        }
                    }
                    "message_delta" -> {
                        val delta = obj["delta"] as? JsonObject
                        // M509：最终 usage 在 message_delta 里（计费用量，官方文档 billing 一节）
                        (obj["usage"] as? JsonObject)?.let { lastUsage = parseUsage(it) }
                        // M496：标题（仅首轮带 title:{enabled:true} 时下发）
                        (delta?.get("title") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                            ?.trim()?.takeIf { it.isNotEmpty() }?.let { emit(StreamChunk.Title(it)) }
                        stopReason = delta?.str("stop_reason")
                        if (delta?.str("stop_reason") == "refusal") {
                            // 官方：拒答时 stop_details.type=refusal，正文为空
                            stopped = true
                        }
                    }
                    "message_stop" -> {
                        // M509：先把最终用量发出去（官方文档：以 message_delta 的 usage 为准）
                        (lastUsage ?: firstUsage)?.let { emit(it) }
                        emit(StreamChunk.Done(stopReason = stopReason))
                        break
                    }
                    "error" -> {
                        emit(StreamChunk.Failure(payload.take(300)))
                        break
                    }
                }
            }
        }
        if (stopped) return@flow
    }.flowOn(Dispatchers.IO)
        // M542：官方通道以前**没有** `.catch` —— DNS 解析失败 / 连接被掐时 `execute()` 抛的
        // IOException 会一路冒到 `viewModelScope`（Dispatchers.Main.immediate）→ FATAL EXCEPTION。
        // 真机 dropbox 里 5 条 `data_app_crash` 全是这个：`UnknownHostException` / `SocketException`，
        // 栈顶 `AnthropicMessagesBackend$chat$1.invokeSuspend(...:129)`。
        // 这里补上和第三方通道一致的出口：转成 `StreamChunk.Failure`，让 UI 走正常报错路径。
        .catch { error ->
            if (error is kotlinx.coroutines.CancellationException) throw error
            emit(StreamChunk.Failure(networkFailureText(error)))
        }

    /** 工具调用开始：与第三方接口 `server_tool_event` 的 `call_started` 同构。 */
    private fun toolStartedJson(state: BlockState): String = buildJsonObject {
        put("type", "call_started")
        putJsonObject("call") {
            putJsonObject("action") {
                when (state.action) {
                    "search" -> {
                        put("type", "search")
                        put("kind", state.kind)
                        putJsonArray("queries") { state.queries.forEach { add(JsonPrimitive(it)) } }
                    }
                    "find_in_page" -> {
                        put("type", "find_in_page")
                        put("url", state.pageUrl ?: "")
                        put("pattern", state.queries.firstOrNull() ?: "")
                    }
                    else -> {
                        put("type", "open_page")
                        put("url", state.pageUrl ?: "")
                    }
                }
            }
        }
    }.toString()

    /** 搜索结果：`content` 里既有结果项也可能有错误项。 */
    private fun toolCompletedSearchJson(block: JsonObject): String {
        val content = (block["content"] as? JsonArray).orEmpty()
        val failed = content.any { (it as? JsonObject)?.str("type") == "web_search_tool_result_error" }
        val sources = buildJsonArray {
            content.forEach { item ->
                val result = item as? JsonObject ?: return@forEach
                if (result.str("type") != "web_search_result") return@forEach
                val url = result.str("url") ?: return@forEach
                addJsonObject {
                    put("url", url)
                    put("title", result.str("title") ?: "")
                    result.str("snippet")?.let { snippet -> put("snippet", snippet) }
                    result.str("site_name")?.let { site -> put("site_name", site) }
                    result.str("site_icon")?.let { icon -> put("site_icon", icon) }
                }
            }
        }
        return buildJsonObject {
            put("type", "call_completed")
            putJsonObject("call") {
                put("status", if (failed) "failed" else "finished")
                put("sources", sources)
            }
        }.toString()
    }

    /** M509：解析 `usage` 对象（字段见官方文档 billing 一节）。 */
    private fun parseUsage(u: JsonObject): StreamChunk.Usage {
        val details = u["output_tokens_details"] as? JsonObject
        val tools = u["server_tool_use"] as? JsonObject
        fun num(o: JsonObject?, key: String): Long =
            ((o?.get(key) as? JsonPrimitive)?.contentOrNull)?.toLongOrNull() ?: 0L
        return StreamChunk.Usage(
            inputTokens = num(u, "input_tokens"),
            cacheReadTokens = num(u, "cache_read_input_tokens"),
            cacheCreationTokens = num(u, "cache_creation_input_tokens"),
            outputTokens = num(u, "output_tokens"),
            thinkingTokens = num(details, "thinking_tokens"),
            webSearchRequests = num(tools, "web_search_requests"),
            webFetchRequests = num(tools, "web_fetch_requests"),
        )
    }
    private fun toolCompletedFetchJson(block: JsonObject): String {
        val content = block["content"] as? JsonObject
        val ok = content?.str("type") == "web_fetch_result"
        val url = if (ok) content?.str("url") else null
        val title = if (ok) (content?.get("content") as? JsonObject)?.str("title") else null
        return buildJsonObject {
            put("type", "call_completed")
            putJsonObject("call") {
                put("status", if (ok) "finished" else "failed")
                if (ok) {
                    putJsonObject("page") {
                        put("url", url ?: "")
                        put("title", title ?: url ?: "")
                        put("snippet", "")
                    }
                }
            }
        }.toString()
    }

    /** `url_citation` 数组，字段与官方 OpenAI 兼容接口的 annotations 一致（UI 直接复用）。 */
    private fun citationsJson(list: List<Triple<String, String?, Int>>): String = buildJsonArray {
        list.forEach { (url, title, end) ->
            addJsonObject {
                putJsonObject("url_citation") {
                    put("url", url)
                    if (title != null) put("title", title)
                    put("start_index", end)
                    put("end_index", end)
                }
            }
        }
    }.toString()

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
}

/**
 * M496：请求体构造。
 *
 * 单独提出来是为了能上 JVM 单测（断言 `title:{enabled:true}`、reminder、tools 这些
 * 「发出去的到底是什么」），backend 本体的 SSE 需要 OkHttp/Android。
 */
internal fun buildMessagesBody(request: ChatRequest, preset: TonePreset): JsonObject = buildJsonObject {
    put("model", request.model)
    val systemText = buildString {
        // M519：请求里显式给了 system（第三方通道统一组装预设）就优先用它
        append(request.system?.takeIf { it.isNotBlank() } ?: preset.systemPrompt.ifBlank { OfficialTone.SYSTEM_PROMPT })
        if (request.system.isNullOrBlank() && preset.extra.isNotBlank()) {
            append("\n\n")
            append(preset.extra)
        }
    }
    put("system", systemText)
    put("max_tokens", request.maxTokens ?: 8192)
    // M525：采样参数（预设里没设就不发，保持官方默认行为）
    request.temperature?.let { put("temperature", it) }
    request.topP?.let { put("top_p", it) }
    put("stream", true)
    // M642：`deepseek-v4-pro` **不支持**服务端工具（deepseek_web_search / deepseek_read_url）
    // 和自动标题功能，带上这两个字段服务端会直接 400：
    //   "The server-side tool calls (deepseek_web_search, deepseek_read_url) and the title
    //    generation feature are unavailable for model deepseek-v4-pro. Please use deepseek-flash instead."
    // 所以按模型能力裁剪：只有支持服务端工具的模型才发 tools / title。
    val supportsServerTools = !request.model.startsWith("deepseek-v4")
    // M496：官方只在会话还没有标题时请求自动标题（公开说明 reply.ts）
    if (request.wantTitle && supportsServerTools) {
        putJsonObject("title") { put("enabled", true) }
    }
    putJsonObject("thinking") { put("type", if (request.thinking) "enabled" else "disabled") }
    putJsonObject("safety_check") { put("level", "high") }
    if (supportsServerTools) {
        putJsonArray("tools") {
            addJsonObject { put("type", "deepseek_read_url"); put("name", "deepseek_read_url") }
            if (request.search) {
                addJsonObject { put("type", "deepseek_web_search"); put("name", "deepseek_web_search") }
            }
        }
    }
    putJsonArray("messages") {
        // M643：`latest_reminder` 同样是"服务端扩展"，v4-pro 会直接 400：
        //   "The latest_reminder message is unavailable for model deepseek-v4-pro."
        if (preset.useReminder && supportsServerTools) {
            addJsonObject {
                put("role", "latest_reminder")
                put("content", OfficialTone.reminder(preset))
            }
        }
        request.messages.forEach { turn ->
            addJsonObject {
                put("role", turn.role)
                val rawBlocks = turn.blocksJson
                if (turn.role == "assistant" && !rawBlocks.isNullOrBlank()) {
                    // M508：阅读链接的历史要**原样回传**（含 signature），否则服务端拼不回网页正文
                    val blocks = runCatching { Json.parseToJsonElement(rawBlocks).jsonArray }.getOrNull()
                    if (blocks != null) {
                        putJsonArray("content") {
                            blocks.forEach { add(it) }
                            // 正文仍作为最后一个 text 块（服务端只用它做上下文）
                            if (turn.content.isNotEmpty()) {
                                addJsonObject { put("type", "text"); put("text", turn.content) }
                            }
                        }
                        return@addJsonObject
                    }
                }
                // M641：user 轮的图片必须作为 **image 内容块**发出去。
                // 之前这里只放一个 text 块，图片被完全忽略 —— 所以模型"读不到图片"。
                // Anthropic 格式：{"type":"image","source":{"type":"base64","media_type":"image/jpeg","data":"..."}}
                putJsonArray("content") {
                // M676：PDF / Word / PPT 通过 Files API 上传后用 document 块引用 ——
                // 之前只把 file_id 存下来、从没写进请求，所以模型"读不到文档内容"。
                turn.fileIds.forEach { fid ->
                    if (fid.isNotBlank()) {
                        addJsonObject {
                            put("type", "document")
                            putJsonObject("source") {
                                put("type", "file")
                                put("file_id", fid)
                            }
                        }
                    }
                }
                    turn.imageDataUrls.forEach { dataUrl ->
                        val comma = dataUrl.indexOf(',')
                        if (comma > 0) {
                            val header = dataUrl.substring(0, comma)
                            val mime = header.substringAfter("data:", "image/jpeg").substringBefore(";")
                            val payload = dataUrl.substring(comma + 1)
                            if (payload.isNotEmpty()) {
                                addJsonObject {
                                    put("type", "image")
                                    putJsonObject("source") {
                                        put("type", "base64")
                                        put("media_type", mime.ifBlank { "image/jpeg" })
                                        put("data", payload)
                                    }
                                }
                            }
                        }
                    }
                    addJsonObject { put("type", "text"); put("text", turn.content) }
                }
            }
        }
    }
}

/**
 * M496：官方 Anthropic 兼容接口里「非正文」的几个字段。
 *
 * 单独拎出来是为了能上 JVM 单测（backend 本体要 OkHttp/Android）。
 */
internal object AnthropicEvents {

    /** 从 `message_delta` 的原始 data 帧里取标题（只有首轮带 `title:{enabled:true}` 才有）。 */
    fun title(data: String): String? = runCatching {
        val obj = Json.parseToJsonElement(data).jsonObject
        ((obj["delta"] as? JsonObject)?.get("title") as? JsonPrimitive)
            ?.takeIf { it.isString }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }.getOrNull()
}

/**
 * M542：把后端抛出的网络异常翻译成给用户看的一句话。
 *
 * 抽成顶层函数是为了能上 JVM 单测（backend 本体要 OkHttp/Android）。
 */
internal fun networkFailureText(error: Throwable): String = when (error) {
    is java.net.UnknownHostException -> "网络连接失败（无法解析域名），请检查网络后重试"
    is java.io.IOException -> "网络中断（${error.javaClass.simpleName}），请重试"
    else -> "请求失败（${error.javaClass.simpleName}）：${error.message.orEmpty()}"
}
