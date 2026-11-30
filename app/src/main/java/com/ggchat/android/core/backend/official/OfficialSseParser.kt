package com.ggchat.android.core.backend.official

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * M484：官方 `chat.deepseek.com` 协议的 SSE 解析（JSON Patch， /  / ）。
 *
 * 抓包实证（capture 9426）：
 * ```
 * event: ready
 * data: {"request_message_id":5,"response_message_id":6,"model_type":"default"}
 * data: {"v":{"response":{...,"fragments":[{"id":2,"type":"THINK","content":"我们需要"}]}}}
 * data: {"p":"response/fragments/-1/content","o":"APPEND","v":"回答"}
 * data: {"p":"response/status","o":"SET","v":"FINISHED"}
 * event: close
 * ```
 * `-1` = 最后一个 fragment。
 */
object OfficialSseParser {

    private val json = Json { ignoreUnknownKeys = true }

    data class Patch(val path: String, val op: String, val value: JsonElement?)

    data class Fragment(
        val id: Int,
        val type: String,
        val content: String,
        val elapsedSecs: Double?,
    )

    fun parse(data: String): JsonObject? =
        runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull()

    /** 把 `{"p":...,"o":...,"v":...}` 或 `{"p":"response","o":"BATCH","v":[...]}` 展开成若干 patch。 */
    fun toPatches(obj: JsonObject): List<Patch> {
        val p = (obj["p"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() } ?: return emptyList()
        val op = (obj["o"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() } ?: "SET"
        val v = obj["v"] ?: return emptyList()
        if (op == "BATCH" && v is JsonArray) {
            return v.mapNotNull { item ->
                val o = item as? JsonObject ?: return@mapNotNull null
                val sub = (o["p"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                Patch("$p/$sub", "SET", o["v"])
            }
        }
        return listOf(Patch(p, op, v))
    }

    fun fragmentsOf(response: JsonObject): List<Fragment> {
        val arr = response["fragments"] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { element ->
            val f = element as? JsonObject ?: return@mapNotNull null
            Fragment(
                id = (f["id"] as? JsonPrimitive)?.intOrNull ?: 0,
                type = (f["type"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                content = (f["content"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                elapsedSecs = (f["elapsed_secs"] as? JsonPrimitive)?.takeIf { it is JsonPrimitive && it.contentOrNull != "null" }?.doubleOrNull,
            )
        }
    }

    /**
     * 在 fragment 列表上应用一个 patch，返回（新列表, 新 status）。
     * 只处理实际会遇到的路径：`fragments/-1/content`、`fragments/-1/elapsed_secs`、`response/status`。
     */
    fun apply(fragments: List<Fragment>, status: String?, patch: Patch): Pair<List<Fragment>, String?> {
        val list = fragments.toMutableList()
        when {
            patch.path.endsWith("fragments/-1/content") -> {
                if (list.isEmpty()) return fragments to status
                val idx = list.lastIndex
                val add = (patch.value as? JsonPrimitive)?.contentOrNull.orEmpty()
                list[idx] = list[idx].copy(content = list[idx].content + add)
            }
            patch.path.endsWith("fragments/-1/elapsed_secs") -> {
                if (list.isEmpty()) return fragments to status
                val idx = list.lastIndex
                val secs = (patch.value as? JsonPrimitive)?.doubleOrNull
                list[idx] = list[idx].copy(elapsedSecs = secs)
            }
            patch.path.endsWith("/status") -> {
                val s = (patch.value as? JsonPrimitive)?.contentOrNull
                return fragments to (s ?: status)
            }
        }
        return list to status
    }
}
