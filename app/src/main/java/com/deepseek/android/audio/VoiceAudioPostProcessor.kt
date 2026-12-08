package com.deepseek.android.audio

import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * M321：上传前处理录音——去掉首尾静音 + 峰值归一化。
 *
 * 依据：
 * - 用户同一音量下官方能识别、clone 识别不到；把 clone 的录音拉出来看，峰值只有
 *   -40..-56 dBFS（`rec_*` 的 peak 48..301），而官方录音路径同样用
 *   `AudioRecord(1 /*MIC*/, 16000, 16, 2, minBuf)`，电平差异来自设备/环境；
 * - 公共 ASR 端点对这种低电平录音会返回空，**把同一批录音裁掉静音并放大后全部识别成功**；
 * - 顺带把首尾静音裁掉，上传更小、识别更快（实测 2.56s → 1.73s）。
 *
 * 只做「裁剪 + 线性增益」，不改采样率/编码，失败时原样返回。
 */
object VoiceAudioPostProcessor {

    private const val HEADER_BYTES = 44
    private const val FRAME_MS = 20
    private const val HEAD_MARGIN_MS = 120
    private const val TAIL_MARGIN_MS = 150
    private const val TARGET_PEAK = 0.5f * 32767f
    private const val MAX_GAIN = 40f
    private const val MIN_KEPT_MS = 250

    /**
     * @return 处理后的新文件；任何异常/格式不符时返回原文件。
     */
    fun process(file: File, sampleRate: Int = 16000): File {
        return runCatching {
            val bytes = file.readBytes()
            if (bytes.size <= HEADER_BYTES + 2) return@runCatching file
            if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE"
            ) {
                return@runCatching file
            }
            val dataBytes = bytes.size - HEADER_BYTES
            val count = dataBytes / 2
            if (count < sampleRate / 4) return@runCatching file // < 250ms 不处理
            val samples = ShortArray(count)
            for (i in 0 until count) {
                samples[i] = (
                    ((bytes[HEADER_BYTES + i * 2 + 1].toInt() and 0xFF) shl 8) or
                        (bytes[HEADER_BYTES + i * 2].toInt() and 0xFF)
                    ).toShort()
            }

            val frame = max(1, sampleRate * FRAME_MS / 1000)
            val frameCount = (count + frame - 1) / frame
            val frameRms = FloatArray(frameCount)
            var globalSum = 0.0
            var maxFrame = 0f
            for (f in 0 until frameCount) {
                val from = f * frame
                val to = min(count, from + frame)
                var sum = 0.0
                for (i in from until to) {
                    val v = samples[i].toDouble()
                    sum += v * v
                }
                globalSum += sum
                val rms = sqrt(sum / max(1, to - from)).toFloat()
                frameRms[f] = rms
                if (rms > maxFrame) maxFrame = rms
            }
            // 没有语音级能量（纯底噪）就别放大，避免把噪声放大成幻听
            if (maxFrame < 40f) return@runCatching file
            val globalRms = sqrt(globalSum / count).toFloat()
            val threshold = max(16f, max(globalRms * 0.5f, maxFrame * 0.08f))
            var first = -1
            var last = -1
            for (f in 0 until frameCount) {
                if (frameRms[f] > threshold) {
                    if (first < 0) first = f
                    last = f
                }
            }
            if (first < 0) return@runCatching file

            val headMargin = sampleRate * HEAD_MARGIN_MS / 1000
            val tailMargin = sampleRate * TAIL_MARGIN_MS / 1000
            var start = max(0, first * frame - headMargin)
            var end = min(count, (last + 1) * frame + tailMargin)
            if (end - start < sampleRate * MIN_KEPT_MS / 1000) {
                start = 0
                end = count
            }

            var peak = 0
            for (i in start until end) {
                val v = abs(samples[i].toInt())
                if (v > peak) peak = v
            }
            val gain = if (peak > 0) min(MAX_GAIN, TARGET_PEAK / peak) else 1f

            val outCount = end - start
            val out = ByteArray(HEADER_BYTES + outCount * 2)
            System.arraycopy(bytes, 0, out, 0, HEADER_BYTES)
            writeInt(out, 4, out.size - 8)
            writeInt(out, 40, outCount * 2)
            for (i in 0 until outCount) {
                val v = (samples[start + i] * gain).toInt().coerceIn(-32768, 32767)
                out[HEADER_BYTES + i * 2] = (v and 0xFF).toByte()
                out[HEADER_BYTES + i * 2 + 1] = (v shr 8 and 0xFF).toByte()
            }
            val target = File(file.parentFile, file.nameWithoutExtension + "_proc.wav")
            target.writeBytes(out)
            target
        }.getOrDefault(file)
    }

    private fun writeInt(out: ByteArray, offset: Int, value: Int) {
        out[offset] = (value and 0xFF).toByte()
        out[offset + 1] = (value shr 8 and 0xFF).toByte()
        out[offset + 2] = (value shr 16 and 0xFF).toByte()
        out[offset + 3] = (value shr 24 and 0xFF).toByte()
    }
}
