package com.deepseek.android.ui.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SentenceChunkerTest {

    @Test
    fun `splits on chinese full stop`() {
        val c = SentenceChunker(minChars = 4)
        assertEquals(listOf("今天天气不错。"), c.push("今天天气不错。"))
    }

    @Test
    fun `waits for punctuation before emitting`() {
        val c = SentenceChunker(minChars = 4)
        assertEquals(emptyList<String>(), c.push("今天天气"))
        assertEquals(listOf("今天天气不错。"), c.push("不错。"))
    }

    @Test
    fun `merges short fragment with the next one`() {
        val c = SentenceChunker(minChars = 8)
        // "好。"只有 2 个字，不单独发；和后面一句合并
        assertEquals(listOf("好。我明白了。"), c.push("好。我明白了。"))
    }

    @Test
    fun `emits several sentences from one delta`() {
        val c = SentenceChunker(minChars = 4)
        assertEquals(listOf("第一句话。", "第二句话！"), c.push("第一句话。第二句话！"))
    }

    @Test
    fun `flush returns the tail and clears`() {
        val c = SentenceChunker(minChars = 8)
        assertNull(c.flush())
        c.push("没有句号的尾巴")
        assertEquals("没有句号的尾巴", c.flush())
        assertNull(c.flush())
    }

    @Test
    fun `handles newlines as break points`() {
        val c = SentenceChunker(minChars = 4)
        assertEquals(listOf("第一步"), c.push("第一步\n"))
    }
}
