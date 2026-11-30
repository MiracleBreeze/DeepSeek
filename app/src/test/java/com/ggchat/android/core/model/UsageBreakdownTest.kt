package com.ggchat.android.core.model

import com.ggchat.android.core.backend.StreamChunk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * M509：用量面板的数值口径。
 *
 * 断言基准来自实测记录里的**真实抓包样本**（当前版，`你好` 一轮）：
 * 输入 60 tokens @1 元/百万 = 0.00006 元；输出 168 tokens @4 元/百万 = 0.000672 元；
 * 合计 0.000732 元；`footer.progress = 82 / 1015808 = 8.072391633064516e-05`。
 */
class UsageBreakdownTest {

    private fun usage(input: Long = 0, cacheRead: Long = 0, output: Long = 0) =
        StreamChunk.Usage(inputTokens = input, cacheReadTokens = cacheRead, outputTokens = output)

    /** 北京时间 2026-11-26（周四）23:00 → 空闲时段。 */
    private fun idleTime(): Long = beijing("2026-11-26T23:00:00")

    /** 北京时间 2026-11-26（周四）10:00 → 高峰时段。 */
    private fun peakTime(): Long = beijing("2026-11-26T10:00:00")

    private fun beijing(iso: String): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"))
        cal.clear()
        cal.set(
            iso.substring(0, 4).toInt(),
            iso.substring(5, 7).toInt() - 1,
            iso.substring(8, 10).toInt(),
            iso.substring(11, 13).toInt(),
            iso.substring(14, 16).toInt(),
            0,
        )
        return cal.timeInMillis
    }

    @Test
    fun `official sample matches item costs and total`() {
        val u = usage(input = 60, output = 168)
        val price = UsageBreakdownFactory.price("deepseek-flash", peak = false)
        assertEquals(0.00006, 60 * price.inputMiss / 1_000_000.0, 1e-12)
        assertEquals(0.000672, 168 * price.output / 1_000_000.0, 1e-12)
        assertEquals(0.000732, UsageBreakdownFactory.totalCost(u, price), 1e-12)
    }

    @Test
    fun `footer progress uses 1Mi minus 32Ki as the denominator`() {
        // 官方样本：accumulated_token_usage = 82 → progress 8.072391633064516e-05
        val progress = 82.0 / UsageBreakdownFactory.CONTEXT_WINDOW
        assertEquals(8.072391633064516e-05, progress, 0.0)
    }

    @Test
    fun `money formatting matches the official capture strings`() {
        assertEquals("0.00006", UsageBreakdownFactory.money(0.00006))
        assertEquals("0.000672", UsageBreakdownFactory.money(0.000672))
        assertEquals("0.000732", UsageBreakdownFactory.money(0.000732))
        assertEquals("0", UsageBreakdownFactory.money(0.0))
    }

    @Test
    fun `peak window is weekday 9-12 and 14-18 beijing time`() {
        assertTrue(UsageBreakdownFactory.isPeak(peakTime()))
        assertFalse(UsageBreakdownFactory.isPeak(idleTime()))
        // 周六 10:00 也是空闲
        assertFalse(UsageBreakdownFactory.isPeak(beijing("2026-11-28T10:00:00")))
    }

    @Test
    fun `build produces the official layout for a plain round`() {
        val breakdown = UsageBreakdownFactory.build(
            usage = usage(input = 60, output = 168),
            model = "deepseek-flash",
            nowMillis = idleTime(),
            cumulativeOutputTokens = 82,
        )
        assertEquals("本轮消耗额度", breakdown.title)
        assertEquals("按「空闲时段」价格估算", breakdown.description)
        val items = breakdown.sections.single().items
        assertEquals(2, items.size)
        assertEquals("输入", items[0].title)
        assertEquals("缓存未命中", items[0].subtitle)
        assertEquals("1 元 / 百万 tokens", items[0].unitPrice)
        assertEquals("60 tokens", items[0].quantity)
        assertEquals("0.00006\u00A0元", items[0].cost)
        assertEquals("输出", items[1].title)
        assertEquals("4 元 / 百万 tokens", items[1].unitPrice)
        assertEquals("168 tokens", items[1].quantity)
        assertEquals("0.000672\u00A0元", items[1].cost)
        assertEquals("0.000732\u00A0元", breakdown.cost.single().value)
        assertEquals("截止到本轮，上下文已占用 0%", breakdown.footer?.text)
        assertEquals(8.072391633064516e-05, breakdown.footer?.progress ?: 0.0, 0.0)
        // 「免费」徽章我们拿不到（服务端按账号额度下发）
        assertTrue(breakdown.badges.isEmpty())
    }

    @Test
    fun `cache hit becomes its own item with the cache price`() {
        val breakdown = UsageBreakdownFactory.build(
            usage = usage(input = 100, cacheRead = 2000, output = 50),
            model = "deepseek-flash",
            nowMillis = peakTime(),
        )
        val items = breakdown.sections.single().items
        assertEquals(3, items.size)
        assertEquals("缓存命中", items[0].subtitle)
        assertEquals("0.04 元 / 百万 tokens", items[0].unitPrice)
        assertEquals("2000 tokens", items[0].quantity)
        assertEquals("2 元 / 百万 tokens", items[1].unitPrice)
        assertEquals("按「高峰时段」价格估算", breakdown.description)
    }
}
