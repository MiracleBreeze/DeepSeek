package com.deepseek.android.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

/**
 * M321：录音后处理（裁静音 + 峰值归一化）。
 * 真机数据：用户录音 peak 仅 48..301（-40..-56dBFS），原样上传时公共 ASR 偶尔返回空；
 * 处理后同一批全部识别成功。
 */
class VoiceAudioPostProcessorTest {

    private fun writeWav(file: File, samples: ShortArray, sampleRate: Int = 16000) {
        val data = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            data[i * 2] = (samples[i].toInt() and 0xFF).toByte()
            data[i * 2 + 1] = (samples[i].toInt() shr 8 and 0xFF).toByte()
        }
        val out = ByteArray(44 + data.size)
        "RIFF".toByteArray().copyInto(out, 0)
        writeInt(out, 4, out.size - 8)
        "WAVE".toByteArray().copyInto(out, 8)
        "fmt ".toByteArray().copyInto(out, 12)
        writeInt(out, 16, 16)
        out[20] = 1; out[22] = 1
        writeInt(out, 24, sampleRate)
        writeInt(out, 28, sampleRate * 2)
        out[32] = 2; out[34] = 16
        "data".toByteArray().copyInto(out, 36)
        writeInt(out, 40, data.size)
        data.copyInto(out, 44)
        file.writeBytes(out)
    }

    private fun writeInt(out: ByteArray, offset: Int, value: Int) {
        out[offset] = (value and 0xFF).toByte()
        out[offset + 1] = (value shr 8 and 0xFF).toByte()
        out[offset + 2] = (value shr 16 and 0xFF).toByte()
        out[offset + 3] = (value shr 24 and 0xFF).toByte()
    }

    private fun readSamples(file: File): ShortArray {
        val bytes = file.readBytes()
        val n = (bytes.size - 44) / 2
        val out = ShortArray(n)
        for (i in 0 until n) {
            out[i] = (((bytes[44 + i * 2 + 1].toInt() and 0xFF) shl 8) or (bytes[44 + i * 2].toInt() and 0xFF)).toShort()
        }
        return out
    }

    @Test
    fun `trims silence and normalizes a quiet utterance`() {
        val sr = 16000
        val silence = ShortArray(sr / 2) // 0.5s
        val speech = ShortArray(sr / 2) { i ->
            // 1kHz，振幅只有 300（约 -41dBFS，接近真机录音电平）
            (300 * sin(2.0 * PI * 1000 * i / sr)).toInt().toShort()
        }
        val input = ShortArray(silence.size + speech.size + silence.size)
        silence.copyInto(input, 0)
        speech.copyInto(input, silence.size)
        silence.copyInto(input, silence.size + speech.size)
        val file = File.createTempFile("rec", ".wav").apply { deleteOnExit() }
        writeWav(file, input, sr)

        val out = VoiceAudioPostProcessor.process(file, sr)
        val samples = readSamples(out)

        assertTrue("应裁掉静音: ${input.size} -> ${samples.size}", samples.size < input.size * 3 / 4)
        assertTrue("应保留语音主体", samples.size >= sr / 8)
        val peak = samples.maxOf { kotlin.math.abs(it.toInt()) }
        assertTrue("应放大（受 40x 上限）: peak=$peak", peak in 11000..16600)
        // 头里的 data size 必须与实际一致
        val bytes = out.readBytes()
        val dataSize = (bytes[40].toInt() and 0xFF) or ((bytes[41].toInt() and 0xFF) shl 8) or
            ((bytes[42].toInt() and 0xFF) shl 16) or ((bytes[43].toInt() and 0xFF) shl 24)
        assertEquals(samples.size * 2, dataSize)
    }

    @Test
    fun `all silence is left untouched`() {
        val file = File.createTempFile("rec", ".wav").apply { deleteOnExit() }
        writeWav(file, ShortArray(16000))
        val out = VoiceAudioPostProcessor.process(file)
        assertEquals(file.absolutePath, out.absolutePath)
    }

    @Test
    fun `non wav input is returned as is`() {
        val file = File.createTempFile("rec", ".bin").apply {
            writeBytes(ByteArray(5000))
            deleteOnExit()
        }
        val out = VoiceAudioPostProcessor.process(file)
        assertEquals(file.absolutePath, out.absolutePath)
    }
}
