package com.deepseek.android.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M531：上下文预算（要不要压缩 / 压到哪 / 硬裁剪从哪开始）。
 *
 * 窗口默认取 64k（公开 API 的保守值）；官方 App 的窗口是 1,015,808，
 * 但那个数字只在官方服务端有效，这里不能用。
 */
class ContextBudgetTest {

    private val w = ContextBudget.DEFAULT_WINDOW_TOKENS

    @Test
    fun estimateCountsCjkAsOneToken() {
        assertEquals(3, ContextBudget.estimateTokens("你好呀"))
        // 4 个 ASCII = 1 token
        assertEquals(1, ContextBudget.estimateTokens("abcd"))
        assertEquals(0, ContextBudget.estimateTokens(""))
    }

    @Test
    fun shortConversationNeedsNothing() {
        val plan = ContextBudget.plan(listOf(100, 100, 100), w)
        assertFalse(plan.needsCompaction)
        assertEquals(0, plan.keepFrom)
    }

    @Test
    fun longConversationTriggersCompaction() {
        // 每轮 1000 token × 50 轮 = 50k > 55% × 64k = 35.2k
        val turns = List(50) { 1000 }
        val plan = ContextBudget.plan(turns, w)
        assertTrue(plan.needsCompaction)
        // 保留最近 25%（16k）→ 保留最后 16 轮，前面的 34 轮进摘要
        assertEquals(34, plan.keepFrom)
        assertEquals(34, plan.summarizeCount)
    }

    @Test
    fun hardThresholdFlag() {
        // 40k 触发压缩但不是硬阈值；60k 超过 80%（51.2k）→ hard
        assertFalse(ContextBudget.plan(List(40) { 1000 }, w).hard)
        assertTrue(ContextBudget.plan(List(60) { 1000 }, w).hard)
    }

    @Test
    fun trimDropsOldestUntilUnderBudget() {
        val turns = List(100) { 1000 } // 100k
        val from = ContextBudget.trimFrom(turns, w)
        assertTrue("应裁掉大部分", from > 0)
        val remaining = turns.drop(from).sum()
        assertTrue("裁剪后应在预算内", remaining <= (w * ContextBudget.COMPACT_RATIO).toInt() + 1000)
    }

    @Test
    fun keepsAtLeastLastTurn() {
        // 单轮就超预算时也不能把最后一轮丢掉
        val plan = ContextBudget.plan(listOf(w * 2), w)
        assertEquals(0, plan.keepFrom)
        assertEquals(0, ContextBudget.trimFrom(listOf(w * 2), w))
    }

    // ---------------- M535：压缩边界必须落在 user 轮次上 ----------------

    @Test
    fun firstUserIndexWalksForward() {
        val roles = listOf("assistant", "user", "assistant", "user")
        assertEquals(1, ContextBudget.firstUserIndex(roles, 0, roles.size))
        assertEquals(3, ContextBudget.firstUserIndex(roles, 2, roles.size))
        assertEquals(-1, ContextBudget.firstUserIndex(listOf("assistant", "assistant"), 0, 2))
    }

    @Test
    fun alignPrefersNearestEarlierUser() {
        val roles = listOf("user", "assistant", "user", "assistant")
        // 3 = assistant → 往前找最近的 user（2），保守：多留原文
        assertEquals(2, ContextBudget.alignToUserBoundary(roles, 3, 0))
        // 本来就落在 user 上就不动
        assertEquals(2, ContextBudget.alignToUserBoundary(roles, 2, 0))
    }

    @Test
    fun alignFallsForwardWhenNoUserAfterFloor() {
        // [user, assistant, assistant, user]：desired=2 往前找不到 > floor 的 user → 往后到 3
        val roles = listOf("user", "assistant", "assistant", "user")
        assertEquals(3, ContextBudget.alignToUserBoundary(roles, 2, 0))
    }

    @Test
    fun alignGivesUpWhenNothingToAlign() {
        assertEquals(-1, ContextBudget.alignToUserBoundary(listOf("assistant", "assistant"), 1, 0))
        // desired 越过末尾 → 表示可以全丢
        assertEquals(2, ContextBudget.alignToUserBoundary(listOf("user", "assistant"), 5, 0))
    }

    /**
     * 回归：M534 那次「第二次压缩失败」的形状。
     *
     * 旧代码直接把 `plan.keepFrom` 当压缩边界；当它落在 assistant 上时，下一轮摘要请求变成
     * `[latest_reminder, assistant, …]` → 服务端 400
     * `messages.0: a latest_reminder message must be immediately followed by a user message`。
     */
    @Test
    fun compactionBoundaryStaysOnUserTurn() {
        val roles = listOf("user", "assistant", "user", "assistant")
        val plan = ContextBudget.plan(listOf(10, 80, 10, 80), window = 100)
        assertEquals("小窗口下 old code 的边界正好落在 assistant", 3, plan.keepFrom)

        val start = ContextBudget.firstUserIndex(roles, 0, roles.size)
        assertEquals(0, start)
        val to = ContextBudget.alignToUserBoundary(roles, plan.keepFrom.coerceAtLeast(start + 1), start)
        assertEquals(2, to)
        assertEquals("user", roles[to])

        // 第二轮：covered=2 之后 keepFrom 又落在 assistant，边界必须仍然回到 user
        val roles2 = roles + listOf("user", "assistant")
        val plan2 = ContextBudget.plan(listOf(10, 80, 10, 80, 10, 80), window = 100)
        assertEquals(5, plan2.keepFrom)
        val start2 = ContextBudget.firstUserIndex(roles2, to, roles2.size)
        assertEquals(2, start2)
        val to2 = ContextBudget.alignToUserBoundary(roles2, plan2.keepFrom.coerceAtLeast(start2 + 1), start2)
        assertTrue("切片起点必须仍是 user", roles2[to2] == "user")
        assertTrue("至少要压掉一轮", to2 > start2)
    }

    @Test
    fun legacyAssistantBoundaryIsRebasedToUser() {
        // 旧数据：coveredCount 停在 assistant（3）上 → 有效起点往后挪到 4，
        // 丢掉的那条 orphan assistant 本来就没有可配对的提问
        val roles = listOf("user", "assistant", "user", "assistant", "user", "assistant")
        assertEquals(4, ContextBudget.firstUserIndex(roles, 3, roles.size))
    }

    // ---------------- M536：手动「立即压缩」的边界 ----------------

    @Test
    fun manualBoundaryKeepsTheLastExchange() {
        // [u,a,u,a] → 压到最后一个 user（下标 2）之前：只把第一问一答压掉，保留最近一问一答
        assertEquals(2, ContextBudget.manualBoundary(listOf("user", "assistant", "user", "assistant")))
        assertEquals(4, ContextBudget.manualBoundary(listOf("user", "assistant", "user", "assistant", "user", "assistant")))
    }

    @Test
    fun manualBoundaryWithoutUserIsMinusOne() {
        // 只有开场白（assistant）的会话没有可压的提问
        assertEquals(-1, ContextBudget.manualBoundary(listOf("assistant", "assistant")))
        assertEquals(-1, ContextBudget.manualBoundary(emptyList()))
    }

    @Test
    fun manualCompactionCoversUpToLastUserAndKeepsUserFirst() {
        val roles = listOf("user", "assistant", "user", "assistant", "user", "assistant")
        // 假设已经压到 0，手动压缩的切片 [0, 4) 必须以 user 开头、以 assistant 结尾
        val start = ContextBudget.firstUserIndex(roles, 0, roles.size)
        val to = ContextBudget.alignToUserBoundary(roles, ContextBudget.manualBoundary(roles), start)
        assertEquals(0, start)
        assertEquals(4, to)
        assertEquals("user", roles[start])
        assertEquals("assistant", roles[to - 1])
    }

    // ---------------- M540：压缩判定只看「真正会发出去的量」 ----------------

    @Test
    fun summaryTokensCountTowardTheBudget() {
        // 摘要本身拼进 system，也吃窗口：extraTokens 必须计入
        val turns = List(10) { 100 }              // 1000
        assertFalse(ContextBudget.plan(turns, 2000).needsCompaction)          // 50% < 55%
        assertTrue(ContextBudget.plan(turns, 2000, extraTokens = 200).needsCompaction) // 60% ≥ 55%
    }

    @Test
    fun afterCompactionTheEffectiveHistoryDecides() {
        // 参照「压缩完还每轮重压」的旧 bug：整段历史 2000（≥55%），但压缩后只剩最近 25% + 摘要
        val full = List(20) { 100 }               // 2000
        val effective = List(5) { 100 }           // 500 = 保留区
        assertTrue("整段历史会触发", ContextBudget.plan(full, 2000).needsCompaction)
        assertFalse(
            "压缩后应按有效历史判定：500 + 摘要 100 = 600 < 1100（55%）",
            ContextBudget.plan(effective, 2000, measuredTotal = 0, extraTokens = 100).needsCompaction,
        )
    }

    @Test
    fun staleMeasuredTotalCanStillForceACompaction() {
        // measured 只在「晚于上次压缩」时才该用；调用方传 0 表示不可信 —— 这里固定住 API 语义
        val effective = List(12) { 50 }   // 600 < 55%×2000=1100；但保留区预算 500 能被填满 → keepFrom > 0
        assertFalse(ContextBudget.plan(effective, 2000, measuredTotal = 0, extraTokens = 0).needsCompaction)
        assertTrue(ContextBudget.plan(effective, 2000, measuredTotal = 1500, extraTokens = 0).needsCompaction)
    }
}
