package com.deepseek.android.core.model

import com.deepseek.android.core.backend.StreamChunk
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M515：峰谷判定（含法定节假日）+ 第三方「只显示 token」面板。
 */
class PeakAndTokensOnlyTest {

    private fun ts(y: Int, m: Int, d: Int, h: Int, min: Int = 0): Long =
        Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
            clear()
            set(y, m - 1, d, h, min, 0)
        }.timeInMillis

    // ---- 峰谷 ----

    @Test
    fun weekdayMorningIsPeak() {
        // 2026-11-26 是周四
        assertTrue(UsageBreakdownFactory.isPeak(ts(2026, 11, 26, 10)))
    }

    @Test
    fun weekdayLunchBreakIsIdle() {
        assertFalse(UsageBreakdownFactory.isPeak(ts(2026, 11, 26, 12, 30)))
        assertFalse(UsageBreakdownFactory.isPeak(ts(2026, 11, 26, 13, 59)))
    }

    @Test
    fun weekdayAfternoonPeakBoundary() {
        assertTrue(UsageBreakdownFactory.isPeak(ts(2026, 11, 26, 14, 0)))
        assertTrue(UsageBreakdownFactory.isPeak(ts(2026, 11, 26, 17, 59)))
        assertFalse(UsageBreakdownFactory.isPeak(ts(2026, 11, 26, 18, 0)))
        assertFalse(UsageBreakdownFactory.isPeak(ts(2026, 11, 26, 8, 59)))
    }

    @Test
    fun weekendIsIdle() {
        // 2026-11-28 周六 / 11-29 周日
        assertFalse(UsageBreakdownFactory.isPeak(ts(2026, 11, 28, 10)))
        assertFalse(UsageBreakdownFactory.isPeak(ts(2026, 11, 29, 15)))
    }

    @Test
    fun nationalDayIsIdleAllDay() {
        // 2026 国庆 10/1–10/7（公告：国务院办公厅 2025 年第 32 号）
        assertTrue(CnHolidays.isHoliday(ts(2026, 10, 1, 10)))
        assertFalse(UsageBreakdownFactory.isPeak(ts(2026, 10, 1, 10)))
        assertFalse(UsageBreakdownFactory.isPeak(ts(2026, 10, 6, 15)))
        // 假期结束后的工作日恢复高峰
        assertTrue(UsageBreakdownFactory.isPeak(ts(2026, 10, 8, 10)))
    }

    @Test
    fun springFestivalIsIdleAllDay() {
        // 2026 春节 2/15–2/23
        assertTrue(CnHolidays.isHoliday(ts(2026, 2, 17, 10)))
        assertFalse(UsageBreakdownFactory.isPeak(ts(2026, 2, 17, 10)))
        assertTrue(UsageBreakdownFactory.isPeak(ts(2026, 2, 24, 10)))
    }

    @Test
    fun holidayPriceIsIdlePrice() {
        // 国庆上午：按空闲价（1 元 / 4 元），不是高峰价（2 元 / 8 元）
        val breakdown = UsageBreakdownFactory.build(
            usage = StreamChunk.Usage(inputTokens = 60, outputTokens = 168),
            model = "deepseek-flash",
            nowMillis = ts(2026, 10, 2, 10),
        )
        assertEquals("按「空闲时段」价格估算", breakdown.description)
        assertEquals("1 元 / 百万 tokens", breakdown.sections[0].items[0].unitPrice)
        assertEquals("0.000732\u00A0元", breakdown.cost.single().value)
    }

    // ---- 第三方：只显示 token ----

    @Test
    fun tokensOnlyHasNoPriceOrCost() {
        val breakdown = UsageBreakdownFactory.buildTokensOnly(
            usage = StreamChunk.Usage(
                inputTokens = 320,
                cacheReadTokens = 128,
                outputTokens = 96,
                thinkingTokens = 40,
            ),
            cumulativeOutputTokens = 96,
        )
        assertEquals("本轮 token 用量", breakdown.title)
        assertTrue(breakdown.cost.isEmpty())
        val items = breakdown.sections.single().items
        assertEquals(3, items.size)
        // 缓存命中 / 缓存未命中 / 输出
        assertEquals("缓存命中", items[0].subtitle)
        assertEquals("128 tokens", items[0].quantity)
        assertEquals("缓存未命中", items[1].subtitle)
        assertEquals("320 tokens", items[1].quantity)
        assertEquals("96 tokens", items[2].quantity)
        items.forEach { item ->
            assertNull(item.unitPrice)
            assertNull(item.cost)
        }
    }

    @Test
    fun tokensOnlyKeepsOfficialContextDenominator() {
        val breakdown = UsageBreakdownFactory.buildTokensOnly(
            usage = StreamChunk.Usage(inputTokens = 10, outputTokens = 101_580),
            cumulativeOutputTokens = 101_580,
        )
        val progress = breakdown.footer!!.progress!!
        // 101580 / 1015808 ≈ 0.09999...
        assertEquals(0.09999, progress, 0.001)
                // 101580 / 1015808 = 0.0999994 → 四舍五入 10%
        assertTrue(breakdown.footer!!.text!!.contains("上下文已占用 10%"))
    }
}
