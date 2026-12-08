package com.deepseek.android.core.backend.official

import com.deepseek.android.core.backend.ChatRequest
import com.deepseek.android.core.backend.ChatTurn
import com.deepseek.android.data.TonePresetStore
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * M525：预设的采样参数要真的进请求体；没设的时候不要发（保持官方默认行为）。
 */
class SamplingParamsTest {

    private fun body(
        temperature: Float? = null,
        topP: Float? = null,
        maxTokens: Int? = null,
    ) = buildMessagesBody(
        ChatRequest(
            model = "deepseek-flash",
            temperature = temperature,
            topP = topP,
            maxTokens = maxTokens,
            thinking = false,
            messages = listOf(ChatTurn("user", "你好")),
        ),
        TonePresetStore.defaultPreset(),
    )

    @Test
    fun sendsParametersWhenSet() {
        val b = body(temperature = 0.3f, topP = 0.9f, maxTokens = 2048)
        assertEquals("0.3", b["temperature"]!!.jsonPrimitive.content)
        assertEquals("0.9", b["top_p"]!!.jsonPrimitive.content)
        assertEquals("2048", b["max_tokens"]!!.jsonPrimitive.content)
    }

    @Test
    fun omitsParametersWhenUnset() {
        val b = body()
        assertNull(b["temperature"])
        assertNull(b["top_p"])
        // max_tokens 始终有值：默认 8192
        assertEquals("8192", b["max_tokens"]!!.jsonPrimitive.content)
    }
}
