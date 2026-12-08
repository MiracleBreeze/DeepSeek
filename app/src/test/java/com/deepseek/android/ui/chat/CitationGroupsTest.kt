package com.deepseek.android.ui.chat

import com.deepseek.android.core.model.Citation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M424：角标按「引用所在段落的末尾」归组。
 * 官方服务端在挂过引用的文本块之后另起新块，所以引用位置就是块尾；我们用 url_citation 的 endIndex 找段尾。
 */
class CitationGroupsTest {
    private fun cite(url: String, start: Int?, end: Int?) = Citation(url = url, title = null, startIndex = start, endIndex = end)

    @Test
    fun `citation lands at the end of its paragraph`() {
        val text = "第一段。\n\n第二段。"
        val groups = citationGroups(text, listOf(cite("https://a.com", 0, 4)))
        assertEquals(1, groups.size)
        assertEquals(4, groups[0].first)
    }

    @Test
    fun `citations in the same paragraph share one group`() {
        val text = "第一段。\n\n第二段。"
        val groups = citationGroups(
            text,
            listOf(cite("https://a.com", 0, 3), cite("https://b.com", 1, 4)),
        )
        assertEquals(1, groups.size)
        assertEquals(2, groups[0].second.size)
    }

    @Test
    fun `citations in different paragraphs split`() {
        val text = "第一段。\n\n第二段。"
        val groups = citationGroups(
            text,
            listOf(cite("https://a.com", 0, 4), cite("https://b.com", 8, 12)),
        )
        assertEquals(2, groups.size)
        assertEquals(4, groups[0].first)
        assertEquals(text.length, groups[1].first)
    }

    @Test
    fun `missing offsets fall back to the first paragraph`() {
        val text = "第一段。\n\n第二段。"
        val groups = citationGroups(text, listOf(cite("https://a.com", null, null)))
        assertEquals(1, groups.size)
        assertEquals(4, groups[0].first)
    }

    @Test
    fun `no citations means no groups`() {
        assertTrue(citationGroups("正文", emptyList()).isEmpty())
        assertTrue(citationGroups("", listOf(cite("https://a.com", 0, 1))).isEmpty())
    }
}
