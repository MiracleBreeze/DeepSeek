package com.deepseek.android.core.backend.openai

import com.deepseek.android.core.backend.ChatBackend
import com.deepseek.android.core.backend.ChatRequest
import com.deepseek.android.core.backend.StreamChunk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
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
 * OpenAI 兼容协议的流式后端。DeepSeek 官方 API 走的就是这套。
 */
class OpenAiCompatBackend(
    private val baseUrl: String,
    private val apiKey: String,
    /** M474：只有 DeepSeek 官方认 `deepseek_web_search` 这类 server tools；第三方传 false。 */
    private val supportsServerTools: Boolean = true,
    /** M475：思考参数风格（NONE 表示不发，靠模型默认）。 */
    private val thinkingStyle: com.deepseek.android.data.ThinkingStyle = com.deepseek.android.data.ThinkingStyle.DEEPSEEK,
    // M529：共享全局 client（连接复用）
    private val client: OkHttpClient = com.deepseek.android.core.backend.HttpClients.shared,
) : ChatBackend {

    override fun chat(request: ChatRequest): Flow<StreamChunk> = flow {
        val payload = buildChatCompletionsPayload(
            request = request,
            supportsServerTools = supportsServerTools,
            thinkingStyle = thinkingStyle,
        )

        val httpRequest = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(httpRequest).execute().use { response ->
            if (!response.isSuccessful) {
                val detail = response.body?.string().orEmpty().take(300)
                emit(StreamChunk.Failure("请求失败（HTTP ${response.code}）$detail"))
                return@flow
            }

            val source = response.body?.source()
            if (source == null) {
                emit(StreamChunk.Failure("响应为空"))
                return@flow
            }

            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue

                val data = line.removePrefix("data:").trim()
                if (data == "[DONE]") break
                if (data.isEmpty()) continue

                val chunk = runCatching { Json.parseToJsonElement(data).jsonObject }.getOrNull() ?: continue
                // M515：usage 帧（choices 为空）—— 第三方只用来显示 token 数，不算钱
                (chunk["usage"] as? JsonObject)?.let { u ->
                    val prompt = u["prompt_tokens"]?.jsonPrimitive?.intOrNull ?: 0
                    val completion = u["completion_tokens"]?.jsonPrimitive?.intOrNull ?: 0
                    val cached = ((u["prompt_tokens_details"] as? JsonObject)
                        ?.get("cached_tokens") as? JsonPrimitive)?.intOrNull ?: 0
                    val reasoning = ((u["completion_tokens_details"] as? JsonObject)
                        ?.get("reasoning_tokens") as? JsonPrimitive)?.intOrNull ?: 0
                    if (prompt > 0 || completion > 0) {
                        emit(
                            StreamChunk.Usage(
                                inputTokens = (prompt - cached).coerceAtLeast(0).toLong(),
                                cacheReadTokens = cached.toLong(),
                                outputTokens = completion.toLong(),
                                thinkingTokens = reasoning.toLong(),
                            ),
                        )
                    }
                }
                val choice = (chunk["choices"] as? JsonArray)?.firstOrNull() as? JsonObject ?: continue
                val delta = choice["delta"] as? JsonObject
                (choice["server_tool_event"] as? JsonObject)?.let { emit(StreamChunk.ToolEvent(it.toString())) }
                (delta?.get("annotations") as? JsonArray)?.takeIf { it.isNotEmpty() }?.let { emit(StreamChunk.Annotations(it.toString())) }

                delta?.get("reasoning_content")?.text()?.takeIf { it.isNotEmpty() }?.let {
                    emit(StreamChunk.Reasoning(it))
                }
                delta?.get("content")?.text()?.takeIf { it.isNotEmpty() }?.let {
                    emit(StreamChunk.Content(it))
                }
            }
            emit(StreamChunk.Done())
        }
    }.flowOn(Dispatchers.IO).catch { error ->
        emit(StreamChunk.Failure(error.message ?: "网络异常"))
    }

    private fun kotlinx.serialization.json.JsonElement.text(): String? =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    /** M519：把 payload 构造抽出来，便于单测验证 system 消息确实被发出。 */
    internal fun buildChatCompletionsPayload(
        request: ChatRequest,
        supportsServerTools: Boolean,
        thinkingStyle: com.deepseek.android.data.ThinkingStyle,
    ): JsonObject = buildJsonObject {
            put("model", request.model)
            put("stream", true)
            // M525：采样参数（null 不发送）
            request.temperature?.let { put("temperature", it) }
            request.topP?.let { put("top_p", it) }
            request.maxTokens?.let { put("max_tokens", it) }
            // M515：让兼容接口在流末尾回一段 usage（OpenAI 规范：choices 为空、带 usage 对象）
            putJsonObject("stream_options") { put("include_usage", true) }
            when (thinkingStyle) {
                com.deepseek.android.data.ThinkingStyle.DEEPSEEK ->
                    put("thinking", buildJsonObject { put("type", if (request.thinking) "enabled" else "disabled") })
                com.deepseek.android.data.ThinkingStyle.OPENAI ->
                    if (request.thinking) put("reasoning_effort", "medium")
                com.deepseek.android.data.ThinkingStyle.QWEN ->
                    put("enable_thinking", request.thinking)
                com.deepseek.android.data.ThinkingStyle.NONE -> Unit
            }
            if (request.search && supportsServerTools) {
                putJsonArray("tools") {
                    addJsonObject { put("type", "deepseek_web_search") }
                    addJsonObject { put("type", "deepseek_read_url") }
                }
            }
            putJsonArray("messages") {
                // M519：把预设的 system 提示词作为第一条消息发出去（原先这里完全没有 system，
                // 导致「预设」在第三方接口下不生效）
                request.system?.takeIf { it.isNotBlank() }?.let { sys ->
                    addJsonObject {
                        put("role", "system")
                        put("content", sys)
                    }
                }
                request.messages.forEach { turn ->
                    addJsonObject {
                        put("role", turn.role)
                        if (turn.imageDataUrls.isEmpty() && turn.fileIds.isEmpty()) {
                            put("content", turn.content)
                        } else {
                            // M431/M432：官方「图像理解」+「Files API」——content 用块数组：
                            // 文本 + image_url(data URL，兜底) + file(file_id，图片/文档)
                            putJsonArray("content") {
                                if (turn.content.isNotBlank()) {
                                    addJsonObject {
                                        put("type", "text")
                                        put("text", turn.content)
                                    }
                                }
                                turn.imageDataUrls.forEach { url ->
                                    addJsonObject {
                                        put("type", "image_url")
                                        putJsonObject("image_url") {
                                            put("url", url)
                                            put("detail", "auto")
                                        }
                                    }
                                }
                                turn.fileIds.forEach { id ->
                                    addJsonObject {
                                        put("type", "file")
                                        put("file_id", id)
                                    }
                                }
                            }
                        }
                    }
                }
            }
    }
}
