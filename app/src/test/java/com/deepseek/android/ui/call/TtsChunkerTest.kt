package com.deepseek.android.ui.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsChunkerTest {

    @Test
    fun `first chunk goes out at the first sentence end`() {
        val c = TtsChunker()
        val b = StringBuilder("你好呀。后面还有很多内容")
        assertEquals("你好呀。", c.take(b))
        assertEquals("后面还有很多内容", b.toString())
    }

    @Test
    fun `waits when first chunk is too short`() {
        val c = TtsChunker()
        assertNull(c.take(StringBuilder("你好")))
    }

    @Test
    fun `later chunks wait for the bigger limit and split on punctuation`() {
        val c = TtsChunker()
        val b = StringBuilder("你好呀，我是你的助手。")
        // 首段（≥10 字）
        assertEquals("你好呀，我是你的助手。", c.take(b))
        val long = StringBuilder("第二段内容比较长，".repeat(16))   // 144 字
        long.append("收尾。")                                      // 147 > 120
        val piece = c.take(long)
        assertTrue(piece != null)
        // M403: 策略改成「从 min 往后找第一个句末」，长度落在 [70, 140]，且以标点结尾
        assertTrue(piece!!.length in 70..140)
        assertTrue(piece.last() in "。，！？；…")
    }

    @Test
    fun `below the limit returns null and keeps the buffer`() {
        val c = TtsChunker()
        val b = StringBuilder("你好呀，我是你的助手。")
        assertEquals("你好呀，我是你的助手。", c.take(b))
        val short = StringBuilder("第二段只有几十个字，".repeat(3))  // 30 字 < 120
        assertNull(c.take(short))
        assertTrue(short.length > 0)                                // 没被吃掉
    }

    @Test
    fun `flush returns the tail`() {
        val c = TtsChunker()
        assertEquals("尾巴", c.flush(StringBuilder("尾巴")))
        assertNull(c.flush(StringBuilder()))
    }

    @Test
    fun `no text is lost across take plus flush`() {
        val c = TtsChunker()
        val src = "第一句。第二句，第三句！" + "很长的第四句，".repeat(10)
        val b = StringBuilder()
        val out = StringBuilder()
        for (ch in src) {
            b.append(ch)
            while (true) {
                val p = c.take(b) ?: break
                out.append(p)
            }
        }
        c.flush(b)?.let { out.append(it) }
        assertEquals(src, out.toString())
    }
}
