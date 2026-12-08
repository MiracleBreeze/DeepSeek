package com.deepseek.android.core.backend.official

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M496：自动标题的解析。
 *
 * 官方协议：请求体带 `title:{enabled:true}`（首轮）时，`message_delta` 的 `delta.title`
 * 才会下发（见 公开说明  与 `services/api/types.ts`）。
 */
class AnthropicEventsTest {

    @Test
    fun readsTitleFromMessageDelta() {
        val data = """{"type":"message_delta","delta":{"stop_reason":"end_turn",
            "title":"SpaceX 获准部署百万颗算力卫星"},"usage":{"output_tokens":278}}"""
        assertEquals("SpaceX 获准部署百万颗算力卫星", AnthropicEvents.title(data))
    }

    @Test
    fun trimsAndIgnoresBlankTitle() {
        assertEquals("标题", AnthropicEvents.title("""{"delta":{"title":"  标题  "}}"""))
        assertNull(AnthropicEvents.title("""{"delta":{"title":"   "}}"""))
    }

    @Test
    fun nullWhenServerDidNotSendTitle() {
        assertNull(AnthropicEvents.title("""{"delta":{"stop_reason":"end_turn"}}"""))
        // 只有非字符串（异常）时不崩
        assertNull(AnthropicEvents.title("""{"delta":{"title":123}}"""))
        assertNull(AnthropicEvents.title("not json"))
    }

    // ------------------------------------------------------------ 请求体

    private val preset = com.deepseek.android.data.TonePreset(
        id = "p",
        name = "p",
        systemPrompt = "该助手为DeepSeek，由深度求索公司创造。",
        useReminder = true,
        location = "中国",
        platform = "App",
        language = "中文",
        extra = "",
    )

    private fun request(wantTitle: Boolean, search: Boolean = false) = com.deepseek.android.core.backend.ChatRequest(
        model = "deepseek-flash",
        thinking = true,
        messages = listOf(com.deepseek.android.core.backend.ChatTurn("user", "你好")),
        search = search,
        wantTitle = wantTitle,
    )

    @Test
    fun firstRoundAsksForTitle() {
        val body = buildMessagesBody(request(wantTitle = true), preset)
        val title = body["title"] as kotlinx.serialization.json.JsonObject
        assertEquals("true", (title["enabled"] as kotlinx.serialization.json.JsonPrimitive).content)
    }

    /**
     * M642：`deepseek-v4-pro` 不支持服务端工具与自动标题，带上就 400。
     * 服务端原话（真机复现）：
     *   "The server-side tool calls (deepseek_web_search, deepseek_read_url) and the title
     *    generation feature are unavailable for model deepseek-v4-pro."
     */
    @Test
    fun v4ProDoesNotCarryServerToolsOrTitle() {
        val req = com.deepseek.android.core.backend.ChatRequest(
            model = "deepseek-v4-pro",
            thinking = true,
            messages = listOf(com.deepseek.android.core.backend.ChatTurn("user", "你好")),
            search = true,
            wantTitle = true,
        )
        val body = buildMessagesBody(req, preset)
        assertNull("v4-pro 不能带 tools", body["tools"])
        // M643：latest_reminder 也不行
        val msgs = body["messages"] as kotlinx.serialization.json.JsonArray
        val firstRole = ((msgs.first() as kotlinx.serialization.json.JsonObject)["role"] as kotlinx.serialization.json.JsonPrimitive).content
        assertEquals("user", firstRole)
        assertNull("v4-pro 不能请求标题", body["title"])
        // 其余字段照旧
        assertEquals("deepseek-v4-pro", (body["model"] as kotlinx.serialization.json.JsonPrimitive).content)
    }

    @Test
    fun flashStillCarriesServerToolsAndTitle() {
        val body = buildMessagesBody(request(wantTitle = true, search = true), preset)
        assertNotNull(body["title"])
        assertNotNull(body["tools"])
    }

    @Test
    fun laterRoundsDoNotAskForTitle() {
        // 官方只在会话没有标题时带 title（公开说明 reply.ts），后续轮次不再请求
        assertNull(buildMessagesBody(request(wantTitle = false), preset)["title"])
    }

    @Test
    fun bodyCarriesReminderLocationAndTools() {
        val body = buildMessagesBody(request(wantTitle = false, search = true), preset)
        val messages = body["messages"] as kotlinx.serialization.json.JsonArray
        val first = messages.first() as kotlinx.serialization.json.JsonObject
        assertEquals("latest_reminder", (first["role"] as kotlinx.serialization.json.JsonPrimitive).content)
        val reminder = (first["content"] as kotlinx.serialization.json.JsonPrimitive).content
        assertEquals("中国", reminder.split(',')[2])
        val tools = body["tools"] as kotlinx.serialization.json.JsonArray
        assertTrue(tools.toString().contains("deepseek_web_search"))
        assertTrue(tools.toString().contains("deepseek_read_url"))
    }

    /**
     * M508：阅读链接的历史必须**原样回传**（含 `signature`），否则服务端拼不回网页正文。
     *
     * 官方文档 `guides/web_tools/#多轮对话`：网页正文由 `signature` 还原；
     * 官方 公开说明 该逻辑：只回传 `kind == read_link` 的工具块。
     */
    @Test
    fun readLinkBlocksAreReplayedWithSignature() {
        val use = """{"type":"server_tool_use","id":"srvtoolu_rl_00_1","name":"deepseek_read_url",""" +
            """"input":{"action":"read_link","url":"https://example.com"},"caller":{"type":"direct"},"kind":"read_link"}"""
        val result = """{"type":"web_fetch_tool_result","tool_use_id":"srvtoolu_rl_00_1","content":{"type":"web_fetch_result",""" +
            """"url":"https://example.com","content":{"type":"document","source":{"type":"text","media_type":"text/plain","data":""},""" +
            """"title":"Example Domain"},"published_at":null},"kind":"read_link","signature":"SIG-ABC"}"""
        val blocksJson = kotlinx.serialization.json.JsonArray(
            listOf(
                kotlinx.serialization.json.Json.parseToJsonElement(use),
                kotlinx.serialization.json.Json.parseToJsonElement(result),
            ),
        ).toString()
        val body = buildMessagesBody(
            com.deepseek.android.core.backend.ChatRequest(
                model = "deepseek-flash",
                thinking = false,
                messages = listOf(
                    com.deepseek.android.core.backend.ChatTurn("user", "用一句话总结 https://example.com/"),
                    com.deepseek.android.core.backend.ChatTurn(
                        "assistant",
                        "example.com 是文档示例域名。",
                        blocksJson = blocksJson,
                    ),
                ),
            ),
            preset,
        )
        val messages = body["messages"] as kotlinx.serialization.json.JsonArray
        val assistant = messages.last() as kotlinx.serialization.json.JsonObject
        assertEquals("assistant", (assistant["role"] as kotlinx.serialization.json.JsonPrimitive).content)
        val content = assistant["content"] as kotlinx.serialization.json.JsonArray
        // 两块工具原文 + 末尾正文 text 块
        assertEquals(3, content.size)
        assertTrue(content.toString().contains("SIG-ABC"))
        assertTrue(content.toString().contains("web_fetch_tool_result"))
        assertTrue(content.toString().contains("example.com 是文档示例域名。"))
    }

    /** M508：没有 blocksJson 的普通历史仍按单个 text 块发（不改变原有行为）。 */
    @Test
    fun plainHistoryStillUsesSingleTextBlock() {
        val body = buildMessagesBody(request(wantTitle = false), preset)
        val messages = body["messages"] as kotlinx.serialization.json.JsonArray
        val user = messages.last() as kotlinx.serialization.json.JsonObject
        val content = user["content"] as kotlinx.serialization.json.JsonArray
        assertEquals(1, content.size)
    }
}
