package com.deepseek.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M531：历史过滤（对齐官方 公开说明 的 `isUsableReply`）。
 *
 * 官方出处：`公开说明/src/services/chat/reply.ts`
 * `message.status === 'done' || 'stopped'` 且非 refusal、非模板、正文非空才进上下文。
 */
class HistoryShapeTest {

    private fun u(text: String, files: Boolean = false) =
        HistoryEntry(role = "user", text = text, hasFiles = files)

    private fun a(text: String, status: String = "FINISHED", blocks: Boolean = false) =
        HistoryEntry(role = "assistant", text = text, status = status, hasBlocks = blocks)

    @Test
    fun normalPairIsKept() {
        val list = listOf(u("你好"), a("你好呀"))
        assertEquals(list, HistoryShape.filterForContext(list))
    }

    @Test
    fun failedAssistantIsDroppedWithItsQuestion() {
        // 失败回复正文为空 → 不进上下文；它前面那条提问变成「末尾孤立 user」也被丢掉
        val list = listOf(u("第一问"), a("第一答"), u("第二问"), a("", status = "FAILED"))
        val out = HistoryShape.filterForContext(list)
        assertEquals(2, out.size)
        assertEquals("第一问", out[0].text)
    }

    @Test
    fun stoppedReplyStillCounts() {
        // 官方把 stopped 也算可用（用户中途停止，已有内容要带回去）
        val list = listOf(u("问"), a("答了一半", status = "INCOMPLETE"))
        assertEquals(2, HistoryShape.filterForContext(list).size)
    }

    @Test
    fun emptyUserWithoutFilesIsDropped() {
        val list = listOf(u(""), a("答"))
        assertTrue(HistoryShape.filterForContext(list).isEmpty())
    }

    @Test
    fun userWithFilesIsKept() {
        // 只带附件、没有文字的提问要保留（服务端靠 file_id 读内容）
        val list = listOf(u("", files = true), a("我看到图了"))
        assertEquals(2, HistoryShape.filterForContext(list).size)
    }

    @Test
    fun assistantWithOnlyBlocksIsKept() {
        // 纯工具轮次（正文为空但有 tool_use 块）要保留，否则阅读链接拼不回去
        val list = listOf(u("读这个链接"), a("", blocks = true))
        assertEquals(2, HistoryShape.filterForContext(list).size)
    }

    @Test
    fun trailingUserIsDropped() {
        val list = listOf(u("问"), a("答"), u("又问但没回答"))
        val out = HistoryShape.filterForContext(list)
        assertEquals(2, out.size)
        assertEquals("答", out[1].text)
    }

    @Test
    fun contentFilterReplyIsDropped() {
        val list = listOf(u("问"), a("", status = "CONTENT_FILTER"))
        assertTrue(HistoryShape.filterForContext(list).isEmpty())
    }

    @Test
    fun consecutiveUsersAreKeptExceptTrailing() {
        // 我们比官方宽松：中间连续的用户消息保留（丢掉会损失用户内容）
        val list = listOf(u("第一句"), u("第二句"), a("一起回答"))
        val out = HistoryShape.filterForContext(list)
        assertEquals(3, out.size)
    }
}
