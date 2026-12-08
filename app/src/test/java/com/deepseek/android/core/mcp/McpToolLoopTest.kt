package com.deepseek.android.core.mcp

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** M603：工具调用循环的单测（用假 HTTP + 假执行器，不联网）。 */
class McpToolLoopTest {

    private val serverId = "srv1"

    private fun toolUseResponse(id: String, tool: String, args: String): String =
        JSONObject().apply {
            put("stop_reason", "tool_use")
            put(
                "content",
                JSONArray().put(
                    JSONObject().apply {
                        put("type", "tool_use")
                        put("id", id)
                        put("name", McpToolNames.encode(serverId, tool))
                        put("input", JSONObject(args))
                    },
                ),
            )
        }.toString()

    private fun textResponse(text: String): String =
        JSONObject().apply {
            put("stop_reason", "end_turn")
            put(
                "content",
                JSONArray().put(JSONObject().apply { put("type", "text"); put("text", text) }),
            )
        }.toString()

    private fun run(
        responses: MutableList<String>,
        executed: MutableList<Triple<String, String, String>>,
        maxRounds: Int = 3,
    ): ToolLoopResult {
        val loop = McpToolLoop(
            sendBody = { responses.removeAt(0) },
            executeTool = { s, t, a -> executed += Triple(s, t, a); "结果:$t" },
            maxRounds = maxRounds,
        )
        return loop.run(JSONArray()) { "{}" }
    }

    @Test
    fun singleToolRoundThenAnswer() {
        val executed = mutableListOf<Triple<String, String, String>>()
        val result = run(
            mutableListOf(
                toolUseResponse("t1", "read_file", "{\"path\":\"a.txt\"}"),
                textResponse("文件里是 hello"),
            ),
            executed,
        )
        assertEquals("文件里是 hello", result.text)
        assertEquals(1, result.calls.size)
        assertEquals("read_file", result.calls[0].toolName)
        assertFalse(result.calls[0].isError)
        assertEquals(listOf(Triple(serverId, "read_file", "{\"path\":\"a.txt\"}")), executed)
        assertEquals(2, result.rounds)
    }

    @Test
    fun twoToolRounds() {
        val executed = mutableListOf<Triple<String, String, String>>()
        val result = run(
            mutableListOf(
                toolUseResponse("t1", "list_dir", "{}"),
                toolUseResponse("t2", "read_file", "{\"path\":\"b\"}"),
                textResponse("完成"),
            ),
            executed,
        )
        assertEquals("完成", result.text)
        assertEquals(2, result.calls.size)
        assertEquals(3, result.rounds)
    }

    @Test
    fun stopsAtMaxRounds() {
        val executed = mutableListOf<Triple<String, String, String>>()
        val result = run(
            mutableListOf(
                toolUseResponse("t1", "a", "{}"),
                toolUseResponse("t2", "b", "{}"),
                toolUseResponse("t3", "c", "{}"),
            ),
            executed,
            maxRounds = 3,
        )
        assertEquals(3, result.rounds)
        assertEquals(3, result.calls.size)
    }

    @Test
    fun toolFailureIsReportedAsError() {
        var first = true
        val loop = McpToolLoop(
            sendBody = {
                if (first) { first = false; toolUseResponse("t1", "boom", "{}") } else textResponse("好")
            },
            executeTool = { _, _, _ -> error("炸了") },
            maxRounds = 3,
        )
        val result = loop.run(JSONArray()) { "{}" }
        assertTrue(result.calls[0].isError)
        assertTrue(result.calls[0].result.contains("炸了"))
        assertEquals("好", result.text)
    }

    @Test
    fun foreignToolNameBecomesErrorWithoutExecuting() {
        val executed = mutableListOf<Triple<String, String, String>>()
        val responses = mutableListOf(
            JSONObject().apply {
                put("stop_reason", "tool_use")
                put(
                    "content",
                    JSONArray().put(
                        JSONObject().apply {
                            put("type", "tool_use")
                            put("id", "t1")
                            put("name", "read_link")
                            put("input", JSONObject())
                        },
                    ),
                )
            }.toString(),
            textResponse("忽略"),
        )
        val result = run(responses, executed)
        assertTrue(result.calls[0].isError)
        assertTrue(result.calls[0].result.contains("未知工具"))
        assertTrue(executed.isEmpty())
    }

    @Test
    fun longResultIsClipped() {
        val long = "x".repeat(40_000)
        val loop = McpToolLoop(
            sendBody = { _ -> textResponse("ok") },
            executeTool = { _, _, _ -> long },
            maxRounds = 3,
            maxResultChars = 100,
        )
        // 构造一次工具调用再回答
        var first = true
        val loop2 = McpToolLoop(
            sendBody = { if (first) { first = false; toolUseResponse("t1", "big", "{}") } else textResponse("ok") },
            executeTool = { _, _, _ -> long },
            maxRounds = 3,
            maxResultChars = 100,
        )
        val result = loop2.run(JSONArray()) { "{}" }
        assertTrue(result.calls[0].result.endsWith("（结果已截断）"))
        assertEquals(100 + "\n…（结果已截断）".length, result.calls[0].result.length)
        // 未使用，仅防未引用
        loop.hashCode()
    }
}
