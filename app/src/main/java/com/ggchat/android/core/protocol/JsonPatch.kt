package com.ggchat.android.core.protocol

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * DeepSeek 流式补丁协议：`{"p": 路径, "o": SET|APPEND|BATCH, "v": 值}`。
 *
 * 语义要点（来自抓包实证）：
 * - 无  且  是对象 → 整体快照替换根节点
 * - 无  且  是字符串 → 追加到最后一个片段的 content
 * -  用 `/` 分段，`-1` / `-2` 表示倒数第 1 / 第 2 个元素
 * -  缺省为 SET；BATCH 的每个子补丁路径相对当前
 */
object JsonPatch {

    fun apply(root: JsonObject, patch: JsonObject): JsonObject = applyAt(root, emptyList(), patch)

    private fun applyAt(root: JsonObject, prefix: List<String>, patch: JsonObject): JsonObject {
        val p = patch["p"]?.str()
        val op = (patch["o"]?.str() ?: "SET").uppercase()
        val v = patch["v"] ?: JsonNull

        if (prefix.isEmpty() && p.isNullOrEmpty()) {
            return when {
                v is JsonPrimitive && v.isString -> appendToLastFragment(root, v.content)
                v is JsonObject -> v
                else -> root
            }
        }

        val path = if (p.isNullOrEmpty()) prefix else prefix + splitPath(p)

        return when (op) {
            "BATCH" -> {
                var current = root
                (v as? JsonArray)?.forEach { child ->
                    if (child is JsonObject) current = applyAt(current, path, child)
                }
                current
            }
            "APPEND" -> updateAsObject(root, path) { old -> append(old, v) }
            else -> updateAsObject(root, path) { v }
        }
    }

    private fun updateAsObject(root: JsonObject, path: List<String>, transform: (JsonElement?) -> JsonElement): JsonObject = update(root, path, transform) as? JsonObject ?: root

    private fun appendToLastFragment(root: JsonObject, text: String): JsonObject {
        val response = root["response"] as? JsonObject ?: return root
        val fragments = response["fragments"] as? JsonArray ?: return root
        if (fragments.isEmpty()) return root

        val index = fragments.size - 1
        val fragment = fragments[index] as? JsonObject ?: return root
        val old = fragment["content"]?.str() ?: ""

        val newFragment = JsonObject(
            fragment.toMutableMap().apply { put("content", JsonPrimitive(old + text)) },
        )
        val newFragments = JsonArray(fragments.toMutableList().apply { set(index, newFragment) })
        return JsonObject(
            root.toMutableMap().apply {
                put(
                    "response",
                    JsonObject(response.toMutableMap().apply { put("fragments", newFragments) }),
                )
            },
        )
    }

    private fun update(
        node: JsonElement,
        path: List<String>,
        transform: (JsonElement?) -> JsonElement,
    ): JsonElement {
        if (path.isEmpty()) return transform(node)

        val head = path.first()
        val rest = path.drop(1)

        return when (node) {
            is JsonObject -> JsonObject(
                node.toMutableMap().apply {
                    put(head, update(node[head] ?: JsonNull, rest, transform))
                },
            )
            is JsonArray -> {
                val index = resolveIndex(head, node.size)
                val list = node.toMutableList()
                while (list.size <= index) list.add(JsonNull)
                list[index] = update(list[index], rest, transform)
                JsonArray(list)
            }
            else -> {
                val container = if (looksLikeIndex(rest.firstOrNull())) JsonArray(emptyList()) else JsonObject(emptyMap())
                update(container, path, transform)
            }
        }
    }

    private fun append(old: JsonElement?, value: JsonElement): JsonElement = when (old) {
        is JsonArray -> JsonArray(old.toMutableList().apply { add(value) })
        is JsonPrimitive -> JsonPrimitive(
            (old.contentOrNull ?: "") + (value as? JsonPrimitive)?.contentOrNull.orEmpty(),
        )
        else -> JsonPrimitive((value as? JsonPrimitive)?.contentOrNull.orEmpty())
    }

    private fun resolveIndex(segment: String, size: Int): Int = when {
        segment == "-1" -> if (size == 0) 0 else size - 1
        segment.startsWith("-") -> (size + (segment.toIntOrNull() ?: 0)).coerceAtLeast(0)
        else -> segment.toIntOrNull() ?: 0
    }

    private fun looksLikeIndex(segment: String?): Boolean {
        if (segment == null) return false
        return segment.startsWith("-") || segment.toIntOrNull() != null
    }

    private fun splitPath(path: String): List<String> = path.split('/').filter { it.isNotEmpty() }

    private fun JsonElement.str(): String? =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.content
}
