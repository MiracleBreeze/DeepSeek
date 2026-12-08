package com.deepseek.android.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/**
 * 频谱分析器（M319）——参考实现 对照链路：2048 点 Hann+FFT → 频段加权 →
 * 前 20% 频谱重采样成 45 根 → dB 映射（-100..0dB → 0..1）。
 */
class VoiceSpectrumAnalyzerTest {

    private fun sine(freq: Float, amplitude: Float = 0.8f, n: Int = 2048): ShortArray {
        val out = ShortArray(n)
        for (i in 0 until n) {
            val v = amplitude * 32767.0 * sin(2.0 * PI * freq * i / 16000.0)
            out[i] = v.toInt().toShort()
        }
        return out
    }

    private fun analyze(samples: ShortArray): FloatArray {
        val analyzer = VoiceSpectrumAnalyzer()
        val out = FloatArray(VoiceSpectrumAnalyzer.BAR_COUNT)
        val updated = analyzer.analyze(samples, samples.size, out)
        assertTrue("第一帧应该产出结果", updated)
        return out
    }

    @Test
    fun `silence keeps every bar at zero`() {
        val bars = analyze(ShortArray(2048))
        assertEquals(VoiceSpectrumAnalyzer.BAR_COUNT, bars.size)
        bars.forEach { assertEquals(0f, it, 0.0001f) }
    }

    @Test
    fun `1kHz tone peaks on the mirrored bars near 1kHz`() {
        val bars = analyze(sine(1000f))
        // 0..1594Hz 映射到 23 个半侧点（中心 22）；1kHz 约在第 14 个半侧点
        val center = VoiceSpectrumAnalyzer.BAR_COUNT / 2
        val right = center + 14
        val left = center - 14
        assertTrue("右侧镜像条应很高: ${bars[right]}", bars[right] > 0.5f)
        assertTrue("左侧镜像条应很高: ${bars[left]}", bars[left] > 0.5f)
        // 低频端（<60Hz，权重 0.08）应明显更低
        assertTrue("中心条应低: ${bars[center]}", bars[center] < bars[right])
    }

    @Test
    fun `higher tone moves the peak`() {
        val lowBars = analyze(sine(400f))
        val highBars = analyze(sine(1400f))
        val center = VoiceSpectrumAnalyzer.BAR_COUNT / 2
        fun peakIndex(bars: FloatArray): Int {
            var best = center
            for (i in center until bars.size) if (bars[i] > bars[best]) best = i
            return best - center
        }
        val lowPeak = peakIndex(lowBars)
        val highPeak = peakIndex(highBars)
        assertTrue("高频的峰值应更靠外: low=$lowPeak high=$highPeak", highPeak > lowPeak)
    }

    @Test
    fun `frequency weighting follows the official curve`() {
        assertEquals(0.08f, VoiceSpectrumAnalyzer.weight(30f), 0.0001f)
        assertEquals(0.08f, VoiceSpectrumAnalyzer.weight(59f), 0.0001f)
        // 150..4000Hz 权重 1.0
        assertEquals(1f, VoiceSpectrumAnalyzer.weight(150f), 0.0001f)
        assertEquals(1f, VoiceSpectrumAnalyzer.weight(2000f), 0.0001f)
        assertEquals(1f, VoiceSpectrumAnalyzer.weight(4000f), 0.0001f)
        // 5000Hz：1 - 0.88 * smoothstep(0.5) = 0.56
        assertEquals(0.56f, VoiceSpectrumAnalyzer.weight(5000f), 0.001f)
        assertEquals(0.12f, VoiceSpectrumAnalyzer.weight(7000f), 0.0001f)
    }

    @Test
    fun `bars stay within zero and one`() {
        val bars = analyze(sine(1500f, amplitude = 1f))
        bars.forEach { assertTrue("bar out of range: $it", it in 0f..1f) }
    }
}
