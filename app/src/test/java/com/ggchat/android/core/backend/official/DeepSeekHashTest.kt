package com.ggchat.android.core.backend.official

import org.junit.Assert.assertEquals
import org.junit.Test

/** M485：DeepSeekHashV1 的向量与 PoW 锚点。 */
class DeepSeekHashTest {

    private fun head(bytes: ByteArray): String =
        bytes.take(8).joinToString("") { "%02x".format(it) }

    @Test
    fun `digest vectors match the native oracle`() {
        // 真库 oracle 只 dump 了前 8 字节，这里同样只比前 8 字节
        assertEquals("e594808bc5b7151a", head(DeepSeekHash.hash(ByteArray(0))))
        assertEquals("f841106c601ce9be", head(DeepSeekHash.hash("abc".toByteArray())))
        assertEquals("ab5bb82626e69a3b", head(DeepSeekHash.hash("abc0".toByteArray())))
        assertEquals("1ea8f301448b9067", head(DeepSeekHash.hash("abc1".toByteArray())))
    }

    @Test
    fun `pow anchor returns 63428`() {
        val answer = DeepSeekHash.solve(
            base = "c5e72e07a9cfb5d96ed4_1795618066784_",
            challengeHex = "886c0ee790f3319b038fa809b47782d9fc98b0c7888c687a8c1ebcbf02d11059",
            difficulty = 144000,
        )
        assertEquals(63428L, answer)
    }
}
