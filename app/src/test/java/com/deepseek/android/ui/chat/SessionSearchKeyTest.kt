package com.deepseek.android.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * M685：会话搜索结果在 LazyColumn 里的 key 必须唯一。
 *
 * 线上崩过：同一会话里两条消息的摘要一模一样（两条都只发了一张图 / 正文截断后前缀相同），
 * 旧 key（`sessionId + snippet`）撞车 → `Key "…" was already used` 直接闪退。
 */
class SessionSearchKeyTest {

    private fun hit(
        sessionId: String = "s1",
        snippet: String? = "看这张图 https://example.com/a.png",
        messageIndex: Int = 0,
    ) = SearchHit(
        sessionId = sessionId,
        title = "标题",
        updatedAt = 0L,
        snippet = snippet,
        messageIndex = messageIndex,
    )

    @Test
    fun `same snippet in the same session still gets unique keys`() {
        val a = hit(messageIndex = 3)
        val b = hit(messageIndex = 7)
        assertEquals(a.snippet, b.snippet)
        assertNotEquals(searchHitKey(a), searchHitKey(b))
    }

    @Test
    fun `same message always maps to the same key`() {
        assertEquals(searchHitKey(hit(messageIndex = 2)), searchHitKey(hit(messageIndex = 2)))
    }

    @Test
    fun `same message index in different sessions does not collide`() {
        assertNotEquals(
            searchHitKey(hit(sessionId = "a", messageIndex = 1)),
            searchHitKey(hit(sessionId = "b", messageIndex = 1)),
        )
    }

    @Test
    fun `null snippets do not collapse into one key`() {
        val a = hit(snippet = null, messageIndex = 0)
        val b = hit(snippet = null, messageIndex = 1)
        assertNotEquals(searchHitKey(a), searchHitKey(b))
    }
}
