package com.deepseek.android.core.mcp

import org.json.JSONArray
import org.json.JSONObject

/** 一次工具调用的记录（用于对话里展示 / 排错）。 */
data class ToolCallRecord(
    val serverId: String,
    val toolName: String,
    val argumentJson: String,
    val result: String,
    val isError: Boolean,
)

/** 一轮工具循环的最终结果。 */
data class ToolLoopResult(
    val text: String,
    val calls: List<ToolCallRecord>,
    val rounds: Int,
)

/**
 * M603：MCP 工具调用循环（**客户端 function calling**）。
 *
 * 我们的后端原来只处理服务端工具（web_search / read_link），这是第一次由客户端自己执行工具：
 * 1. 发请求（带 tools、stream=false）；
 * 2. 响应里若有 `tool_use` 块 → 本地执行（MCP）→ 追加 `assistant` 原响应 +  的 `tool_result`；
 * 3. 再发一轮，直到 `stop_reason != "tool_use"` 或达到 [maxRounds]。
 *
 * 依赖注入：`sendBody` 负责真正的 HTTP 发送（body 文本入、响应文本出），`executeTool` 负责执行一个工具。
 * 这样循环逻辑可以完全用单测覆盖，不需要网络与 Android。
 */
class McpToolLoop(
    private val sendBody: (body: String) -> String,
    private val executeTool: (serverId: String, toolName: String, argumentJson: String) -> String,
    private val maxRounds: Int = 3,
    private val maxResultChars: Int = 32_000,
) {

    class LoopException(message: String) : RuntimeException(message)

    /**
     * @param messages 初始对话（可被就地修改，调用方如需保留请自行深拷贝）
     * @param buildBody 用当前 messages 组装完整请求体（模型/system/tools 由调用方负责）
     */
    fun run(messages: JSONArray, buildBody: (JSONArray) -> String): ToolLoopResult {
        val calls = mutableListOf<ToolCallRecord>()
        var rounds = 0
        var lastText = ""
        while (true) {
            // 轮数用满：上一轮已执行完工具并回填，不再发新请求
            if (rounds >= maxRounds) return ToolLoopResult(lastText, calls, rounds)
            rounds++
            val raw = sendBody(buildBody(messages))
            val resp = parse(raw)
            resp.optJSONObject("error")?.let { err ->
                throw LoopException("模型返回错误：${err.optString("message")}")
            }
            val content = resp.optJSONArray("content") ?: JSONArray()
            lastText = collectText(content)

            val toolUses = collectToolUses(content)
            if (toolUses.isEmpty()) return ToolLoopResult(lastText, calls, rounds)

            // assistant 原样回填（Anthropic 要求把 tool_use 块带回）
            messages.put(
                JSONObject().apply {
                    put("role", "assistant")
                    put("content", content)
                },
            )
            val results = JSONArray()
            toolUses.forEach { tu ->
                val fullName = tu.name
                val args = tu.inputJson
                val decoded = McpToolNames.decode(fullName)
                val resultText: String
                val isError: Boolean
                if (decoded == null) {
                    resultText = "未知工具：$fullName（只支持 MCP 注入的 mcp__ 前缀工具）"
                    isError = true
                } else {
                    val (serverId, toolName) = decoded
                    val out = runCatching { executeTool(serverId, toolName, args) }
                    resultText = out.getOrElse { e -> "工具执行失败：${e.message}" }
                    isError = out.isFailure
                }
                val clipped = if (resultText.length > maxResultChars) {
                    resultText.take(maxResultChars) + "\n…（结果已截断）"
                } else {
                    resultText
                }
                calls += ToolCallRecord(
                    serverId = decoded?.first ?: "",
                    toolName = decoded?.second ?: fullName,
                    argumentJson = args,
                    result = clipped,
                    isError = isError,
                )
                results.put(
                    JSONObject().apply {
                        put("type", "tool_result")
                        put("tool_use_id", tu.id)
                        put("content", JSONArray().put(JSONObject().apply {
                            put("type", "text")
                            put("text", clipped)
                        }))
                        if (isError) put("is_error", true)
                    },
                )
            }
            messages.put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", results)
                },
            )
        }
    }

    private class ToolUse(val id: String, val name: String, val inputJson: String)

    private fun parse(raw: String): JSONObject {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) throw LoopException("响应为空")
        return runCatching { JSONObject(trimmed) }
            .getOrElse { throw LoopException("响应不是 JSON：${trimmed.take(200)}") }
    }

    private fun collectText(content: JSONArray): String {
        val sb = StringBuilder()
        for (i in 0 until content.length()) {
            val b = content.optJSONObject(i) ?: continue
            if (b.optString("type") == "text") {
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(b.optString("text"))
            }
        }
        return sb.toString()
    }

    private fun collectToolUses(content: JSONArray): List<ToolUse> {
        val out = mutableListOf<ToolUse>()
        for (i in 0 until content.length()) {
            val b = content.optJSONObject(i) ?: continue
            if (b.optString("type") != "tool_use") continue
            val id = b.optString("id")
            val name = b.optString("name")
            if (id.isBlank() || name.isBlank()) continue
            val input = b.optJSONObject("input")?.toString() ?: "{}"
            out += ToolUse(id, name, input)
        }
        return out
    }
}
