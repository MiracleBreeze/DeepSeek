package com.deepseek.android.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * M333：朗读 PCM 流拼包。真实 chunked 响应里 chunk 长度经常是奇数（实测 25 个里 11 个），
 * 只要有一个奇数 chunk 没被拼回完整采样，后面整条流都会错位 → “呲呲”声。
 */
class Pcm16AssemblerTest {

    private fun run(chunks: List<ByteArray>): ByteArray {
        val a = Pcm16Assembler()
        val out = ByteArrayOutputStream()
        for (c in chunks) out.write(a.push(c))
        assertFalse("no dangling half-sample expected", a.hasPending())
        return out.toByteArray()
    }

    @Test
    fun oddSizedChunksAreReassembledExactly() {
        val pcm = ByteArray(4000) { (it * 31).toByte() }
        // 真实抓到的 chunk 长度序列（含大量奇数）
        val sizes = listOf(1080, 1447, 783, 399, 2808, 875, 43, 1442, 69, 126, 1)
        val chunks = mutableListOf<ByteArray>()
        var off = 0
        for (s in sizes) {
            val n = minOf(s, pcm.size - off)
            chunks.add(pcm.copyOfRange(off, off + n))
            off += n
            if (off >= pcm.size) break
        }
        chunks.add(pcm.copyOfRange(off, pcm.size))
        assertArrayEquals(pcm, run(chunks))
    }

    @Test
    fun singleByteSlicesStillRebuildTheStream() {
        val pcm = ByteArray(100) { it.toByte() }
        val chunks = pcm.map { byteArrayOf(it) }
        assertArrayEquals(pcm, run(chunks))
    }

    @Test
    fun oneByteCarryIsReportedAtEnd() {
        val a = Pcm16Assembler()
        val first = a.push(byteArrayOf(1, 2, 3, 4, 5))
        assertEquals(4, first.size)
        assertTrue(a.hasPending())
        val rest = a.push(byteArrayOf(6, 7))
        assertEquals(2, rest.size)
        assertArrayEquals(byteArrayOf(5, 6), rest)
        assertTrue(a.hasPending())
        assertArrayEquals(byteArrayOf(7, 8), a.push(byteArrayOf(8)))
        assertFalse(a.hasPending())
    }

    @Test
    fun partialBufferUsesOnlyTheGivenLength() {
        val a = Pcm16Assembler()
        val buf = ByteArray(16) { it.toByte() }
        assertArrayEquals(byteArrayOf(0, 1, 2, 3, 4, 5), a.push(buf, 6))
        assertArrayEquals(byteArrayOf(0, 1, 2, 3), a.push(buf, 5))
        assertTrue(a.hasPending())
        assertArrayEquals(byteArrayOf(4, 0, 1, 2, 3, 4), a.push(buf, 5))
        assertFalse(a.hasPending())
    }

    @Test
    fun evenSlicesPassThrough() {
        val pcm = byteArrayOf(1, 2, 3, 4, 5, 6)
        assertArrayEquals(pcm, run(listOf(pcm.copyOfRange(0, 2), pcm.copyOfRange(2, 6))))
    }
}
