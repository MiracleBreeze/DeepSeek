package com.deepseek.android.core.protocol

import com.deepseek.android.core.model.ChatMessage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

data class ReadyInfo(
    val requestMessageId: Long,
    val responseMessageId: Long,
    val modelType: String?,
    val requestContent: String?,
)

/**
 * 把一条 SSE 流归约成完整消息状态。
 *
 * 服务端事件里只有  行的都是补丁，交给 [JsonPatch]；
 * 具名事件（ready / title / update_session / update_file / close 等）单独记录。
 */
class ChatStreamReducer {

    private var root: JsonObject = JsonObject(emptyMap())

    var ready: ReadyInfo? = null
        private set
    var title: String? = null
        private set
    var updatedAt: Double? = null
        private set
    var closed: Boolean = false
        private set
    val files: MutableList<JsonObject> = mutableListOf()
    val unknownEvents: MutableList<String> = mutableListOf()

    fun consume(event: SseEvent) {
        val json = parse(event.data)
        when (event.name) {
            null -> if (json != null) root = JsonPatch.apply(root, json)
            "ready" -> if (json != null) ready = readReady(json)
            "title" -> title = json?.str("content")
            "update_session" -> updatedAt = (json?.get("updated_at") as? JsonPrimitive)?.content?.toDoubleOrNull()
            "update_file" -> if (json != null) files += json
            "close" -> closed = true
            "auto_tts_capability" -> Unit
            else -> unknownEvents += (event.name ?: "data")
        }
    }

    fun consumeAll(events: List<SseEvent>) = events.forEach(::consume)

    fun responseJson(): JsonObject? = root["response"] as? JsonObject

    fun message(): ChatMessage? = responseJson()?.let(MessageMapper::toMessage)

    private fun readReady(json: JsonObject): ReadyInfo = ReadyInfo(
        requestMessageId = json.long("request_message_id"),
        responseMessageId = json.long("response_message_id"),
        modelType = json.str("model_type"),
        requestContent = json.str("request_content"),
    )

    private fun parse(data: String): JsonObject? {
        if (data.isBlank()) return null
        return try {
            Json.parseToJsonElement(data).jsonObject
        } catch (_: Exception) {
            null
        }
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.long(key: String): Long =
        (this[key] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L
}
