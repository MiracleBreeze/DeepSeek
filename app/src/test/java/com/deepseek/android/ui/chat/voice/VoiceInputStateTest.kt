package com.deepseek.android.ui.chat.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 语音输入交互阈值（M317/M318）。
 *
 * 数字来源：
 * - 取消线：官方真机实测（1080×2400 / 2.75）为 **y=1850 = 窗口底部 200dp**，
 *   三个按下点（2050/2091/2130）都落在同一条线上，且回到线下立即恢复 → 无迟滞。
 * -  按住 <400ms 丢弃。
 * -  /  剩余 ≤5000ms 才显示倒计时，秒数取 `ceil(remaining/1000)`。
 */
class VoiceInputStateTest {

    private val line = VoiceInputSpec.cancelLineY(windowHeightPx = 2400f, density = 2.75f)

    @Test
    fun `cancel line is 200dp above the window bottom`() {
        // 官方实测 1850 = 2400 − 200×2.75
        assertEquals(1850f, line, 0.01f)
    }

    @Test
    fun `pointer above the line is in the cancel zone`() {
        assertTrue(isInCancelZone(1849f, line))
        assertTrue(isInCancelZone(1200f, line))
        assertFalse(isInCancelZone(1850f, line)) // 恰好压线不算
        assertFalse(isInCancelZone(2091f, line))
    }

    @Test
    fun `hold under 400ms is discarded`() {
        assertEquals(VoiceRelease.Discard, resolveRelease(heldMs = 399, inCancelZone = false))
        assertEquals(VoiceRelease.Discard, resolveRelease(heldMs = 0, inCancelZone = true))
    }

    @Test
    fun `hold 400ms or longer outside the zone sends`() {
        assertEquals(VoiceRelease.Send, resolveRelease(heldMs = 400, inCancelZone = false))
        assertEquals(VoiceRelease.Send, resolveRelease(heldMs = 2000, inCancelZone = false))
    }

    @Test
    fun `release inside the cancel zone cancels`() {
        assertEquals(VoiceRelease.Cancel, resolveRelease(heldMs = 1000, inCancelZone = true))
    }

    @Test
    fun `short hold wins over the cancel zone`() {
        // 服务端 先做 <400ms 丢弃，再看松手相位
        assertEquals(VoiceRelease.Discard, resolveRelease(heldMs = 300, inCancelZone = true))
    }

    @Test
    fun `cancel target drives the shader mix`() {
        assertEquals(0f, cancelTarget(false), 0.0001f)
        assertEquals(1f, cancelTarget(true), 0.0001f)
    }

    @Test
    fun `countdown uses ceil of remaining seconds`() {
        assertEquals(5, countdownSeconds(5000))
        assertEquals(5, countdownSeconds(4001))
        assertEquals(4, countdownSeconds(4000))
        assertEquals(2, countdownSeconds(1500))
        assertEquals(1, countdownSeconds(1))
        assertEquals(0, countdownSeconds(0))
        assertEquals(0, countdownSeconds(-10))
    }

    @Test
    fun `countdown window is the last 5 seconds`() {
        assertFalse(shouldShowCountdown(0))
        assertFalse(shouldShowCountdown(VoiceInputSpec.MAX_DURATION_MS - 5001))
        assertTrue(shouldShowCountdown(VoiceInputSpec.MAX_DURATION_MS - 5000))
        assertTrue(shouldShowCountdown(VoiceInputSpec.MAX_DURATION_MS))
    }

    @Test
    fun `spec constants match the measurements`() {
        assertEquals(200f, VoiceInputSpec.CANCEL_LINE_FROM_BOTTOM_DP, 0f)
        assertEquals(400L, VoiceInputSpec.MIN_HOLD_MS)
        assertEquals(120_000L, VoiceInputSpec.MAX_DURATION_MS)
        assertEquals(5_000L, VoiceInputSpec.COUNTDOWN_WINDOW_MS)
    }
}
