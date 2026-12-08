package com.deepseek.android.notify

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * M680：通知栏进度文案的规则。
 *
 * 这几条是通知上真正显示的字符串，改动会直接影响用户体验，所以钉死：
 * 预览取**尾部**（流式里越新的越有用）、空白折叠、不要劈开 emoji、字数不含空白、计时 mm:ss。
 */
class ChatProgressTextTest {

    @Test
    fun `blank preview is empty`() {
        assertEquals("", ChatProgressText.preview(null))
        assertEquals("", ChatProgressText.preview(""))
        assertEquals("", ChatProgressText.preview("   \n\t "))
    }

    @Test
    fun `short text is kept as is`() {
        assertEquals("你好", ChatProgressText.preview("你好"))
    }

    @Test
    fun `newlines and runs of spaces collapse to one space`() {
        assertEquals(
            "第一段 第二段 第三段",
            ChatProgressText.preview("第一段\n\n第二段   第三段"),
        )
    }

    @Test
    fun `long text keeps the tail with an ellipsis`() {
        val text = "a".repeat(200) + "TAIL"
        val out = ChatProgressText.preview(text, limit = 20)
        assertEquals("…" + "a".repeat(16) + "TAIL", out)
        assertEquals(21, out.length)   // 20 个字符 + 前面的省略号
    }

    @Test
    fun `exactly limit long text is not truncated`() {
        val text = "1234567890"
        assertEquals(text, ChatProgressText.preview(text, limit = 10))
    }

    @Test
    fun `preview does not split a surrogate pair`() {
        // "abc😀def"：😀 占两个 char。limit=4 时如果按 char 硬切，会只剩半个代理对（渲染成方块）
        assertEquals("…😀def", ChatProgressText.preview("abc😀def", limit = 4))
        // 不需要退位时照常切尾部
        assertEquals("…def", ChatProgressText.preview("abc😀def", limit = 3))
    }

    @Test
    fun `non positive limit yields empty`() {
        assertEquals("", ChatProgressText.preview("abc", limit = 0))
        assertEquals("", ChatProgressText.preview("abc", limit = -5))
    }

    @Test
    fun `char count ignores whitespace`() {
        assertEquals(0, ChatProgressText.charCount(null))
        assertEquals(0, ChatProgressText.charCount(" \n\t"))
        assertEquals(4, ChatProgressText.charCount("你好世界"))
        assertEquals(4, ChatProgressText.charCount("a b\nc d"))
    }

    @Test
    fun `clock renders minutes and seconds`() {
        assertEquals("0:00", ChatProgressText.clock(0))
        assertEquals("0:00", ChatProgressText.clock(-1000))
        assertEquals("0:07", ChatProgressText.clock(7_400))
        assertEquals("0:59", ChatProgressText.clock(59_999))
        assertEquals("1:00", ChatProgressText.clock(60_000))
        assertEquals("59:59", ChatProgressText.clock(3_599_000))
    }

    @Test
    fun `clock adds hours only when needed`() {
        assertEquals("1:00:00", ChatProgressText.clock(3_600_000))
        assertEquals("2:03:04", ChatProgressText.clock((2 * 3600 + 3 * 60 + 4) * 1000L))
    }

    @Test
    fun `progress line says thinking before any text arrives`() {
        // 一个字都没有时不要显示「已生成 0 字」——看起来像卡死了
        assertEquals("正在思考… · 0:03", ChatProgressText.progressLine(0, 3_200))
    }

    @Test
    fun `progress line groups the character count`() {
        assertEquals("已生成 1,234 字 · 0:12", ChatProgressText.progressLine(1234, 12_000))
        assertEquals("已生成 7 字 · 1:05", ChatProgressText.progressLine(7, 65_000))
    }

    @Test
    fun `done line reports chars and elapsed`() {
        assertEquals("已完成 · 1,234 字 · 用时 0:12", ChatProgressText.doneLine(1234, 12_400))
    }
}
