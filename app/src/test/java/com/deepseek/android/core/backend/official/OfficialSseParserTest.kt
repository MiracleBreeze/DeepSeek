package com.deepseek.android.core.backend.official

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** M484：官方 SSE（JSON Patch）解析的最小回归。 */
class OfficialSseParserTest {

    @Test
    fun `first snapshot yields think fragment`() {
        val obj = OfficialSseParser.parse(
            """{"v":{"response":{"fragments":[{"id":2,"type":"THINK","content":"我们需要","elapsed_secs":null}]}}}""",
        )!!
        val resp = obj["v"]!!.jsonObject["response"]!!.jsonObject
        val frags = OfficialSseParser.fragmentsOf(resp)
        assertEquals(1, frags.size)
        assertEquals("THINK", frags[0].type)
        assertEquals("我们需要", frags[0].content)
        assertEquals(null, frags[0].elapsedSecs)
    }

    @Test
    fun `append patch appends to last fragment`() {
        var frags = listOf(OfficialSseParser.Fragment(2, "THINK", "我们需要", null))
        var status: String? = null
        val p1 = OfficialSseParser.parse("""{"p":"response/fragments/-1/content","o":"APPEND","v":"回答"}""")!!
        OfficialSseParser.toPatches(p1).forEach {
            val (f, s) = OfficialSseParser.apply(frags, status, it)
            frags = f
            status = s
        }
        assertEquals("我们需要回答", frags[0].content)
    }

    @Test
    fun `status set and batch patches are handled`() {
        val frags = listOf(OfficialSseParser.Fragment(3, "RESPONSE", "好呀", null))
        var status: String? = null
        val pStatus = OfficialSseParser.parse("""{"p":"response/status","o":"SET","v":"FINISHED"}""")!!
        OfficialSseParser.toPatches(pStatus).forEach {
            status = OfficialSseParser.apply(frags, status, it).second
        }
        assertEquals("FINISHED", status)

        val batch = OfficialSseParser.parse(
            """{"p":"response","o":"BATCH","v":[{"p":"accumulated_token_usage","v":259},{"p":"quasi_status","v":"FINISHED"}]}""",
        )!!
        val patches = OfficialSseParser.toPatches(batch)
        assertEquals(2, patches.size)
        assertEquals("response/accumulated_token_usage", patches[0].path)
        assertEquals(259, (patches[0].value as JsonPrimitive).content.toInt())
    }
}
