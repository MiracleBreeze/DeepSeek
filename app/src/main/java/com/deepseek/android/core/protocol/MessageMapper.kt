package com.deepseek.android.core.protocol

import com.deepseek.android.core.model.ChatMessage
import com.deepseek.android.core.model.Fragment
import com.deepseek.android.core.model.FragmentReference
import com.deepseek.android.core.model.RequestFragment
import com.deepseek.android.core.model.ResponseFragment
import com.deepseek.android.core.model.Role
import com.deepseek.android.core.model.SearchResult
import com.deepseek.android.core.model.ThinkFragment
import com.deepseek.android.core.model.ToolOpenFragment
import com.deepseek.android.core.model.ToolSearchFragment
import com.deepseek.android.core.model.UnknownFragment
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

object MessageMapper {

    fun toMessage(json: JsonObject): ChatMessage = ChatMessage(
        messageId = json.long("message_id"),
        parentId = json.longOrNull("parent_id"),
        role = when (json.str("role")) {
            "USER" -> Role.USER
            "ASSISTANT" -> Role.ASSISTANT
            "SYSTEM" -> Role.SYSTEM
            else -> Role.UNKNOWN
        },
        status = json.str("status").orEmpty(),
        thinkingEnabled = json.bool("thinking_enabled"),
        searchEnabled = json.bool("search_enabled"),
        searchTriggered = json.bool("search_triggered"),
        accumulatedTokenUsage = json.long("accumulated_token_usage"),
        conversationMode = json.str("conversation_mode"),
        hasPendingFragment = json.bool("has_pending_fragment"),
        fragments = json.arr("fragments").mapNotNull { (it as? JsonObject)?.let(::toFragment) },
    )

    fun toFragment(json: JsonObject): Fragment {
        val id = json.long("id")
        val stageId = json.longOrNull("stage_id")
        return when (json.str("type")) {
            "THINK" -> ThinkFragment(
                id = id,
                stageId = stageId,
                content = json.str("content").orEmpty(),
                elapsedSecs = json.doubleOrNull("elapsed_secs"),
                references = json.references(),
            )
            "RESPONSE" -> ResponseFragment(
                id = id,
                stageId = stageId,
                content = json.str("content").orEmpty(),
                references = json.references(),
            )
            "REQUEST" -> RequestFragment(id, stageId, json.str("content").orEmpty())
            "TOOL_SEARCH" -> ToolSearchFragment(
                id = id,
                stageId = stageId,
                status = json.str("status"),
                content = json.str("content"),
                queries = json.arr("queries").mapNotNull { (it as? JsonObject)?.str("query") },
                results = json.arr("results").mapNotNull { (it as? JsonObject)?.let(::toSearchResult) },
                kind = json.str("kind"),
            )
            "TOOL_OPEN" -> ToolOpenFragment(
                id = id,
                stageId = stageId,
                status = json.str("status"),
                result = (json["result"] as? JsonObject)?.let(::toSearchResult),
            )
            else -> UnknownFragment(id, stageId, json.str("type").orEmpty(), json)
        }
    }

    fun toSearchResult(json: JsonObject): SearchResult = SearchResult(
        url = json.str("url").orEmpty(),
        title = json.str("title"),
        snippet = json.str("snippet"),
        siteName = json.str("site_name"),
        siteIcon = json.str("site_icon"),
        publishedAt = json.doubleOrNull("published_at"),
    )

    private fun JsonObject.references(): List<FragmentReference> =
        arr("references").mapNotNull { element ->
            (element as? JsonObject)?.let {
                FragmentReference(id = it.long("id"), type = it.str("type"))
            }
        }

    private fun JsonObject.arr(key: String): JsonArray = this[key] as? JsonArray ?: JsonArray(emptyList())

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.long(key: String): Long =
        (this[key] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L

    private fun JsonObject.longOrNull(key: String): Long? =
        (this[key] as? JsonPrimitive)?.content?.toLongOrNull()

    private fun JsonObject.doubleOrNull(key: String): Double? =
        (this[key] as? JsonPrimitive)?.content?.toDoubleOrNull()

    private fun JsonObject.bool(key: String): Boolean =
        (this[key] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: false
}
