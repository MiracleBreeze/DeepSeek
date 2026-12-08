package com.deepseek.android.data

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

/** M519：预设变量替换。 */
class PromptVarsTest {

    private val now = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
        clear()
        set(2026, 10, 27, 14, 5, 0) // 2026-11-27 14:05（周五）
    }.time

    private fun expand(t: String) = PromptVars.expand(
        text = t,
        charName = "小深",
        userName = "主人",
        now = now,
        locale = Locale.CHINA,
    )

    @Test
    fun charAndUser() {
        assertEquals("你是小深，对面是主人。", expand("你是{{char}}，对面是{{user}}。"))
    }

    @Test
    fun caseInsensitiveAndSpaces() {
        assertEquals("小深主人", expand("{{CHAR}}{{ User }}"))
    }

    @Test
    fun dateTimeWeekday() {
        assertEquals("2026-11-27", expand("{{date}}"))
        assertEquals("14:05", expand("{{time}}"))
        assertEquals("星期五", expand("{{weekday}}"))
        assertEquals("2026-11-27 14:05", expand("{{datetime}}"))
    }

    @Test
    fun unknownPlaceholderIsKept() {
        assertEquals("{{unknown}}", expand("{{unknown}}"))
        assertEquals("前缀 {{foo}} 后缀", expand("前缀 {{foo}} 后缀"))
    }

    @Test
    fun escapedBracesAreLiteral() {
        assertEquals("字面量 {{char}}", expand("字面量 \\{{char}}"))
    }

    @Test
    fun noPlaceholderIsUntouched() {
        val s = "普通提示词，没有任何占位符。"
        assertEquals(s, expand(s))
        assertEquals("", expand(""))
    }
}
