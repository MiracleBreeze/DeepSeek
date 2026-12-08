package com.deepseek.android.data

import com.deepseek.android.core.backend.ChatTurn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M539：压缩摘要的输入整形。
 *
 * 两个回归点：
 * 1. 早期轮次被压掉时 **联网来源不能丢**（以前只喂 `content`，`searches`/`openedLinks` 直接消失）；
 * 2. 摘要规则只在 `system` 出现一次，末尾只留 `CompactionInput.META` 一句
 *    —— M536 实测过「模型把指令本身写进摘要」。
 */
class CompactionInputTest {

    @Test
    fun sourcesAreAppendedToAssistantTurnsOnly() {
        val turns = listOf(
            ChatTurn("user", "查一下今天的新闻", sources = listOf("不该出现在 user 上 — https://x")),
            ChatTurn("assistant", "今天有三条新闻。", sources = listOf("A — https://a.com", "B — https://b.com")),
        )
        val out = CompactionInput.render(turns)
        assertEquals(2, out.size)
        // user 轮次不附来源
        assertEquals("查一下今天的新闻", out[0].content)
        // assistant 轮次附在正文末尾，且带固定前缀
        assertTrue(out[1].content.startsWith("今天有三条新闻。"))
        assertTrue(out[1].content.contains(CompactionInput.SOURCE_PREFIX))
        assertTrue(out[1].content.contains("https://a.com"))
        assertTrue(out[1].content.contains("https://b.com"))
    }

    @Test
    fun noSourcesMeansContentUnchanged() {
        val turns = listOf(ChatTurn("user", "你好"), ChatTurn("assistant", "你好呀"))
        val out = CompactionInput.render(turns)
        assertEquals("你好", out[0].content)
        assertEquals("你好呀", out[1].content)
        assertFalse(out[1].content.contains(CompactionInput.SOURCE_PREFIX))
    }

    @Test
    fun blankTurnsAreDropped() {
        val turns = listOf(
            ChatTurn("user", "问题一"),
            ChatTurn("assistant", ""),
            ChatTurn("user", "问题二"),
        )
        val out = CompactionInput.render(turns)
        assertEquals(listOf("问题一", "问题二"), out.map { it.content })
    }

    @Test
    fun leadingAssistantIsDroppedSoRequestStartsWithUser() {
        // 有开场白的会话：历史以 assistant 开头；摘要请求必须从 user 起（M535 的 400 规则）
        val turns = listOf(
            ChatTurn("assistant", "我是开场白"),
            ChatTurn("user", "问一"),
            ChatTurn("assistant", "答一"),
        )
        val out = CompactionInput.render(turns)
        assertEquals("user", out.first().role)
        assertEquals(listOf("问一", "答一"), out.map { it.content })
    }

    @Test
    fun sourceLineDedupesAndCaps() {
        val many = (1..9).map { "t$it — https://e$it.com" }
        val line = CompactionInput.sourceLine(many + many.take(2))
        // 9 条去重后仍超上限 → 只留 6 条
        assertTrue(line.startsWith(CompactionInput.SOURCE_PREFIX))
        assertEquals(CompactionInput.MAX_SOURCES_PER_TURN, line.removePrefix(CompactionInput.SOURCE_PREFIX).removeSuffix("〕").split("；").size)
        assertTrue(line.contains("https://e1.com"))
        assertFalse(line.contains("https://e7.com"))
    }

    @Test
    fun sourceOfFallsBackToUrlAndSkipsBlank() {
        assertEquals("标题 — https://a.com", CompactionInput.sourceOf("标题", "https://a.com"))
        assertEquals("https://a.com", CompactionInput.sourceOf(null, " https://a.com "))
        assertEquals(null, CompactionInput.sourceOf("只有标题", ""))
        assertEquals(null, CompactionInput.sourceOf("只有标题", null))
    }

    @Test
    fun sourcesOfPrefersSearchesThenOpenedAndDedupes() {
        val searches = listOf(
            StoredSearch(
                queries = listOf("q"),
                results = listOf(
                    StoredSearchResult(url = "https://a.com", title = "A"),
                    StoredSearchResult(url = "https://b.com", title = "B"),
                ),
            ),
        )
        val opened = listOf(
            StoredOpenLink(url = "https://b.com", title = "B"),
            StoredOpenLink(url = "https://c.com", title = "C"),
            StoredOpenLink(url = null, title = "没有网址"),
        )
        val out = CompactionInput.sourcesOf(searches, opened)
        assertEquals(listOf("A — https://a.com", "B — https://b.com", "C — https://c.com"), out)
    }

    @Test
    fun metaLineIsShortAndNotAnInstructionDuplicate() {
        // 只是一句「请输出摘要。」，规则不重复出现在 user 里
        assertTrue(CompactionInput.META.length < 12)
        assertEquals("请输出摘要。", CompactionInput.META)
    }
}
