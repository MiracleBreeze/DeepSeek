package com.deepseek.android.ui.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** VAD 是纯逻辑，按"帧序列"直接测，不需要麦克风。 */
class CallVadTest {

    /** 喂 n 帧固定 RMS，收集事件。 */
    private fun CallVad.feed(n: Int, rms: Double): List<CallVad.Event> {
        val out = mutableListOf<CallVad.Event>()
        repeat(n) { onFrame(rms)?.let { out += it } }
        return out
    }

    @Test
    fun `silence never triggers`() {
        val v = CallVad()
        assertTrue(v.feed(500, 0.001).isEmpty())   // 10s 静音
        assertFalse(v.speaking)
    }

    @Test
    fun `speech then silence produces one started and one ended`() {
        val v = CallVad()
        v.feed(50, 0.001)                          // 先跑 1s 静音，让噪声底收敛
        val started = v.feed(50, 0.05)             // 1s 说话
        assertEquals(listOf(CallVad.Event.SpeechStarted), started)
        val ended = v.feed(40, 0.001)              // 0.8s 静音 > 700ms
        assertEquals(listOf(CallVad.Event.SpeechEnded), ended)
        assertFalse(v.speaking)
    }

    @Test
    fun `short burst is dropped as too short`() {
        val v = CallVad()
        v.feed(50, 0.001)
        v.feed(5, 0.05)                            // 100ms 太短
        val ev = v.feed(40, 0.001)
        assertEquals(listOf(CallVad.Event.TooShort), ev)
    }

    @Test
    fun `word gaps shorter than hangover do not end the turn`() {
        val v = CallVad()
        v.feed(50, 0.001)
        v.feed(25, 0.05)                           // 500ms
        assertTrue(v.feed(20, 0.001).isEmpty())    // 400ms 停顿 < 700ms
        assertTrue(v.speaking)
        val ev = v.feed(20, 0.05)                  // 继续说话
        assertTrue(ev.isEmpty())
        val end = v.feed(40, 0.001)
        assertEquals(listOf(CallVad.Event.SpeechEnded), end)
    }

    @Test
    fun `loud room raises the noise floor and stays quiet`() {
        val v = CallVad()
        v.feed(500, 0.02)                          // 10s 稳定环境噪声 0.02
        assertTrue(v.noiseFloor > 0.01)            // 噪声底跟上去了
        assertFalse(v.speaking)                    // 没有误触发
        // 0.06 仍高于阈值（0.02*3=0.06 附近），继续说话能触发
        val started = v.feed(30, 0.09)
        assertEquals(listOf(CallVad.Event.SpeechStarted), started)
    }

    @Test
    fun `very long speech is force ended`() {
        val v = CallVad(frameMs = 100, maxSpeechMs = 1000)
        val all = mutableListOf<CallVad.Event>()
        all += v.feed(20, 0.001)                   // 预热 + 安静
        all += v.feed(15, 0.05)                    // 1.5s > 1s 上限 → 强制收尾
        all += v.feed(3, 0.05)
        assertTrue(all.contains(CallVad.Event.TooLong))
    }

    @Test
    fun `reset returns to idle state`() {
        val v = CallVad()
        v.feed(50, 0.001)
        v.feed(50, 0.05)
        assertTrue(v.speaking)
        v.reset()
        assertFalse(v.speaking)
        assertEquals(CallVad.INITIAL_NOISE_FLOOR, v.noiseFloor, 1e-9)
    }
}
