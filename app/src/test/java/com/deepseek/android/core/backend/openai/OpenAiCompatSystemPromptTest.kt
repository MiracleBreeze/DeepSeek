package com.deepseek.android.core.backend.openai

import com.deepseek.android.core.backend.ChatRequest
import com.deepseek.android.core.backend.ChatTurn
import com.deepseek.android.data.ThinkingStyle
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M519：第三方 OpenAI 兼容接口的 system 消息。
 *
 * 背景（真 bug）：`ChatRequest` 原先没有 system 字段，`OpenAiCompatBackend` 只发
 * `messages = 历史(user/assistant)`，**从不发 system** —— 于是「预设」在第三方通道下完全无效，
 * 用户配好的提示词一条都没进模型。
 */
class OpenAiCompatSystemPromptTest {

    private fun payload(system: String?) = OpenAiCompatBackend("https://example.com/v1", "k")
        .buildChatCompletionsPayload(
            request = ChatRequest(
                model = "deepseek-v4-pro-0813",
                system = system,
                thinking = false,
                messages = listOf(ChatTurn("user", "你好")),
            ),
            supportsServerTools = false,
            thinkingStyle = ThinkingStyle.NONE,
        )

    private fun firstMessage(p: JsonObject): JsonObject =
        (p["messages"] as JsonArray)[0] as JsonObject

    @Test
    fun presetIsSentAsFirstSystemMessage() {
        val messages = payload("你是测试助手。").let { it["messages"] as JsonArray }
        assertEquals(2, messages.size)
        val sys = messages[0] as JsonObject
        assertEquals("system", sys["role"]!!.jsonPrimitive.content)
        assertEquals("你是测试助手。", sys["content"]!!.jsonPrimitive.content)
        val user = messages[1] as JsonObject
        assertEquals("user", user["role"]!!.jsonPrimitive.content)
    }

    @Test
    fun blankSystemSendsNoSystemMessage() {
        val messages = payload("   ").let { it["messages"] as JsonArray }
        assertEquals(1, messages.size)
        assertEquals("user", (messages[0] as JsonObject)["role"]!!.jsonPrimitive.content)
    }

    @Test
    fun nullSystemSendsNoSystemMessage() {
        val messages = payload(null).let { it["messages"] as JsonArray }
        assertEquals(1, messages.size)
        assertNull((messages[0] as JsonObject)["content"]?.let { null })
    }

    @Test
    fun streamUsageIsRequested() {
        // M515 的回归保护：第三方面板要靠流末尾的 usage
        val opts = payload(null)["stream_options"] as JsonObject
        assertTrue(opts["include_usage"]!!.jsonPrimitive.content.toBoolean())
    }
}
