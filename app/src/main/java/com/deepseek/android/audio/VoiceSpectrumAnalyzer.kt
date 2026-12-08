package com.deepseek.android.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 录音波形（频谱）分析器——照参考实现 的对照链路移植。
 *
 * 官方链路（ + ，源码锚点
 * `VoiceMaskInputContent.kt` / `VoiceInputOverlay.kt:379`）：
 * 1. 16k 单声道 PCM → float，取 2048 点、乘 Hann 窗；
 * 2. 2048 点 FFT → `magnitude[k] = hypot(re, im) / 2048`（ 末尾 ×`0x3a000000`=1/2048）；
 * 3. 频段加权（ 的常量，见 [weight]）：<60Hz 0.08；60..150Hz 平滑升到 1.0；
 *    150..4000Hz 1.0；4000..6000Hz 降到 0.12；>6000Hz 0.12；
 * 4. 只取频谱前 **20%**（0..~1600Hz）重采样成半侧波形（ 的 `0.2f`），再镜像成整条；
 * 5. 每根高度 = `clamp((20*log10(max(mag,1e-9)) + 100) / 100, 0, 1)`（ 的 dB 映射）；
 * 6. 每根再乘一个随机抖动：靠中间的 10 根 [0.7,1.3]，外侧 [0.8,1.2]。
 *
 * 视觉几何用本轮官方截图逐像素量到的值：**45 根、宽 2dp、间距 6dp、静音高 6.2dp**
 * （见 `VoiceMaskView` 的 WaveformSpec）。
 */
class VoiceSpectrumAnalyzer(private val sampleRate: Int = 16000) {

    private val fftSize = FFT_SIZE
    private val bins = fftSize / 2 // 1024
    private val halfBars = (BAR_COUNT + 1) / 2 // 23
    private val bandBins = max(1, (bins * BAND_FRACTION).toInt()) // 204

    private val window = FloatArray(fftSize) { i ->
        // Hann：0.5 - 0.5cos(2πn/(N-1))
        (0.5 - 0.5 * cos(2.0 * PI * i / (fftSize - 1))).toFloat()
    }
    private val re = FloatArray(fftSize)
    private val im = FloatArray(fftSize)
    private val cosTable = FloatArray(fftSize / 2) { i -> cos(-2.0 * PI * i / fftSize).toFloat() }
    private val sinTable = FloatArray(fftSize / 2) { i -> sin(-2.0 * PI * i / fftSize).toFloat() }
    private val weights = FloatArray(bins) { k -> weight(k.toFloat() * sampleRate / fftSize) }

    private val ring = ShortArray(fftSize)
    private var ringPos = 0
    private var sinceAnalyze = 0
    private val random = Random(0x5EED)

    /** 分析最近 2048 个采样，输出 [BAR_COUNT] 根 0..1 的目标高度。 */
    /** @return true 表示本次产生了新的一帧（调用方可据此更新 UI 状态）。 */
    fun analyze(samples: ShortArray, count: Int, out: FloatArray): Boolean {
        if (count <= 0 || out.size < BAR_COUNT) return false
        var i = 0
        while (i < count) {
            val n = min(count - i, fftSize - ringPos)
            System.arraycopy(samples, i, ring, ringPos, n)
            ringPos += n
            if (ringPos == fftSize) ringPos = 0
            i += n
        }
        sinceAnalyze += count

        // 官方按 buffer/2 的通知周期更新（约 64ms @16k），这里每 512 点（32ms）算一次
        if (sinceAnalyze < ANALYZE_STRIDE) return false
        sinceAnalyze = 0

        // 按环形缓冲的当前起点展开成时间序
        for (k in 0 until fftSize) {
            re[k] = ring[(ringPos + k) % fftSize] * window[k] / 32768f
            im[k] = 0f
        }
        fft(re, im)

        val half = FloatArray(halfBars)
        for (b in 0 until halfBars) {
            val pos = if (halfBars == 1) 0f else b * bandBins.toFloat() / (halfBars - 1)
            val i0 = floor(pos).toInt().coerceIn(0, bins - 1)
            val i1 = (i0 + 1).coerceAtMost(bins - 1)
            val t = pos - i0
            val mag = (magnitude(i0) * (1f - t) + magnitude(i1) * t) * weights[i0]
            half[b] = levelOf(mag) * jitter(b)
        }

        val center = BAR_COUNT / 2
        for (b in 0 until BAR_COUNT) {
            val d = abs(b - center)
            out[b] = half[d.coerceAtMost(halfBars - 1)]
        }
        return true
    }

    private fun magnitude(k: Int): Float {
        val r = re[k]
        val imv = im[k]
        // ka0.a：sqrt(re²+im²) 后再 × 1/2048（0x3a000000 = 0.00048828125）
        return sqrt(r * r + imv * imv) * (1f / fftSize)
    }

    /** gua.G 的 dB 映射：-100dB..0dB → 0..1。 */
    private fun levelOf(mag: Float): Float {
        val db = 20.0 * log10(max(mag, 1e-9f).toDouble())
        val v = ((db + 100.0) / 100.0).toFloat()
        return v.coerceIn(0f, 1f)
    }

    /** mz2：中间的 10 根随机 ±30%，外侧 ±20%（官方用它让波形"活"起来）。 */
    private fun jitter(barFromCenter: Int): Float {
        val lo = if (barFromCenter <= 10) 0.7f else 0.8f
        val hi = if (barFromCenter <= 10) 1.3f else 1.2f
        return lo + (hi - lo) * random.nextFloat()
    }

    private fun fft(re: FloatArray, im: FloatArray) {
        val n = fftSize
        // bit reversal
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val half = len / 2
            val step = n / len
            for (start in 0 until n step len) {
                var k = 0
                while (k < half) {
                    val tw = k * step
                    val wr = cosTable[tw]
                    val wi = sinTable[tw]
                    val a = start + k
                    val b = a + half
                    val xr = re[b] * wr - im[b] * wi
                    val xi = re[b] * wi + im[b] * wr
                    re[b] = re[a] - xr
                    im[b] = im[a] - xi
                    re[a] += xr
                    im[a] += xi
                    k++
                }
            }
            len = len shl 1
        }
    }

    companion object {
        const val FFT_SIZE = 2048
        const val BAR_COUNT = 45
        const val BAND_FRACTION = 0.2f
        private const val ANALYZE_STRIDE = 512

        /**  的频段权重曲线（60/150/4000/6000Hz 断点）。 */
        fun weight(freq: Float): Float {
            fun smooth(t: Float): Float {
                val x = t.coerceIn(0f, 1f)
                return x * x * (3f - 2f * x)
            }
            return when {
                freq < 60f -> 0.08f
                freq < 150f -> 0.08f + 0.92f * smooth((freq - 60f) / 90f)
                freq <= 4000f -> 1f
                freq < 6000f -> 1f - 0.88f * smooth((freq - 4000f) / 2000f)
                else -> 0.12f
            }
        }
    }
}
