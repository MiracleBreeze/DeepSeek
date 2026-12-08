package com.deepseek.android.core.backend.openai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * 把 OpenAI 兼容的增量 delta 与 server_tool_event 翻译成 DeepSeek 的 `p/o/v` 补丁，
 * 让 UI 复用原生协议的归约器。
 */
class StreamPatchBuilder(
    private val thinkingEnabled: Boolean,
    private val messageId: Long,
) {
    private var nextFragmentId = 1L
    private var lastType: String? = null
    private var thinkStartedAt: Long = 0L
    private var lastToolFragmentIndex: Int = -1
    private var thinkElapsedPatched = false

    fun start(): JsonObject = buildJsonObject {
        put(
            "v",
            buildJsonObject {
                put(
                    "response",
                    buildJsonObject {
                        put("message_id", messageId)
                        put("parent_id", JsonNull)
                        put("model", "")
                        put("role", "ASSISTANT")
                        put("thinking_enabled", thinkingEnabled)
                        put("status", "WIP")
                        put("fragments", JsonArray(emptyList()))
                        put("accumulated_token_usage", 0)
                        put("has_pending_fragment", false)
                        put("auto_continue", false)
                        put("search_triggered", false)
                    },
                )
            },
        )
    }

    fun reasoning(text: String): List<JsonObject> {
        val patches = mutableListOf<JsonObject>()
        if (lastType != "THINK") {
            thinkStartedAt = System.currentTimeMillis()
            thinkElapsedPatched = false
            patches += appendFragment("THINK")
            lastType = "THINK"
        }
        patches += appendContent(text)
        return patches
    }

    fun content(text: String): List<JsonObject> {
        val patches = mutableListOf<JsonObject>()
        if (lastType != "RESPONSE") {
            patches += appendFragment("RESPONSE")
            lastType = "RESPONSE"
        }
        patches += appendContent(text)
        return patches
    }

    fun toolStarted(event: JsonObject): List<JsonObject> {
        val call = event["call"] as? JsonObject ?: return emptyList()
        val action = call["action"] as? JsonObject ?: return emptyList()
        return when (action.str("type")) {
            "search" -> {
                val queries = (action["queries"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    .orEmpty()
                val kind = action.str("kind") ?: "search"
                lastType = "TOOL"
                val newId = nextFragmentId++
                lastToolFragmentIndex = (newId - 1).toInt()
                listOf(
                    buildJsonObject {
                        put("p", "response/fragments")
                        put("o", "APPEND")
                        put(
                            "v",
                            buildJsonObject {
                                put("id", newId)
                                put("type", "TOOL_SEARCH")
                                put("status", "WIP")
                                put("content", JsonNull)
                                put("stage_id", 1)
                                put("kind", kind)
                                put(
                                    "queries",
                                    JsonArray(queries.map { JsonObject(mapOf("query" to JsonPrimitive(it))) }),
                                )
                                put("results", JsonArray(emptyList()))
                            },
                        )
                    },
                )
            }
            "open_page", "read_link" -> {
                lastType = "TOOL"
                val newId = nextFragmentId++
                lastToolFragmentIndex = (newId - 1).toInt()
                listOf(
                    buildJsonObject {
                        put("p", "response/fragments")
                        put("o", "APPEND")
                        put(
                            "v",
                            buildJsonObject {
                                put("id", newId)
                                put("type", "TOOL_OPEN")
                                put("status", "WIP")
                                put("stage_id", 1)
                                put(
                                    "result",
                                    buildJsonObject {
                                        put("url", action.str("url") ?: "")
                                        put("title", "")
                                        put("snippet", "")
                                    },
                                )
                            },
                        )
                    },
                )
            }
            else -> emptyList()
        }
    }

    fun toolCompleted(event: JsonObject): List<JsonObject> {
        val call = event["call"] as? JsonObject ?: return emptyList()
        val index = if (lastToolFragmentIndex >= 0) lastToolFragmentIndex else -1
        val base = "response/fragments/$index"

        val sources = call["sources"] as? JsonArray
        val page = call["page"] as? JsonObject
        val failed = call.str("status") == "failed"

        return when {
            sources != null -> listOf(
                patch("$base/results", "SET", sources),
                patch(
                    "$base/content",
                    "SET",
                    JsonPrimitive(if (failed) "搜索失败" else "搜索到 ${sources.size} 个网页"),
                ),
                patch("$base/status", "SET", JsonPrimitive("FINISHED")),
            )
            page != null -> {
                val result = buildJsonObject {
                    put("url", page.str("url") ?: "")
                    put("title", page.str("title") ?: "")
                    put("snippet", "")
                }
                listOf(
                    patch("$base/result", "SET", result),
                    patch("$base/status", "SET", JsonPrimitive("FINISHED")),
                )
            }
            failed -> listOf(patch("$base/status", "SET", JsonPrimitive("FINISHED")))
            else -> emptyList()
        }
    }

    fun finish(tokenUsage: Long, promptTokens: Long): List<JsonObject> {
        val patches = mutableListOf<JsonObject>()
        if (lastType == "THINK" && !thinkElapsedPatched) {
            patches += setThinkElapsed()
        }
        patches += patch("response/status", "SET", JsonPrimitive("FINISHED"))
        patches += patch(
            "response/accumulated_token_usage",
            "SET",
            JsonPrimitive(if (tokenUsage > 0) tokenUsage else promptTokens),
        )
        patches += patch("response/has_pending_fragment", "SET", JsonPrimitive(false))
        return patches
    }

    val hasThinking: Boolean get() = lastType == "THINK"

    fun markThinkingDone() {
        if (lastType == "THINK" && !thinkElapsedPatched) {
            thinkElapsedPatched = true
        }
    }

    private fun appendFragment(type: String): JsonObject = buildJsonObject {
        put("p", "response/fragments")
        put("o", "APPEND")
        put(
            "v",
            buildJsonObject {
                put("id", nextFragmentId++)
                put("type", type)
                put("content", "")
                put("stage_id", 1)
                if (type == "THINK") {
                    put("elapsed_secs", JsonNull)
                    put("references", JsonArray(emptyList()))
                } else {
                    put("references", JsonArray(emptyList()))
                }
            },
        )
    }

    private fun appendContent(text: String): JsonObject = buildJsonObject {
        put("p", "response/fragments/-1/content")
        put("o", "APPEND")
        put("v", text)
    }

    private fun setThinkElapsed(): JsonObject {
        thinkElapsedPatched = true
        val seconds = (System.currentTimeMillis() - thinkStartedAt) / 1000.0
        return buildJsonObject {
            put("p", "response/fragments/-2/elapsed_secs")
            put("o", "SET")
            put("v", seconds)
        }
    }

    private fun patch(path: String, op: String, value: JsonElement): JsonObject = buildJsonObject {
        put("p", path)
        put("o", op)
        put("v", value)
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    companion object {
        fun parseEvent(json: String): JsonObject? =
            runCatching { Json.parseToJsonElement(json).jsonObject }.getOrNull()
    }
}
