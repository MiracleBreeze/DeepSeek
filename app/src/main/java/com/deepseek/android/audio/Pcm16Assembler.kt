package com.deepseek.android.audio

/**
 * M333：把任意切分的 16bit PCM 字节流拼回「按采样对齐」的数据。
 *
 * 背景：朗读走 `audio/pcm` 的 chunked 响应，服务端 chunk 长度不保证是 2 字节的倍数
 * （实测 25 个 chunk 里有 11 个奇数长度）。`InputStream.read()` 会把这些 chunk 原样吐出来，
 * 如果直接 `n/2` 转 short，多出来的那半个采样就被丢掉，**之后所有采样整体错位一个字节**，
 * 听感就是刺耳的“呲呲”声。
 *
 * 这里把落单的那个字节留到下一次 [push] 拼上，保证输出永远是完整采样。
 */
internal class Pcm16Assembler {
    /** 上一次落单的字节（0..255）；-1 表示没有。 */
    private var carry = -1

    /** 追加一段字节，返回本次可以写出的完整采样字节（长度必为偶数，可能为空）。 */
    fun push(bytes: ByteArray, len: Int = bytes.size): ByteArray {
        if (len <= 0) return EMPTY
        val src: ByteArray
        val n: Int
        if (carry >= 0) {
            src = ByteArray(len + 1)
            src[0] = carry.toByte()
            System.arraycopy(bytes, 0, src, 1, len)
            n = len + 1
            carry = -1
        } else {
            src = bytes
            n = len
        }
        val usable = n - (n and 1)
        if (usable < n) {
            carry = src[n - 1].toInt() and 0xFF
        }
        // 注意：无 carry 时 src 就是调用方那个（可能更大的）缓冲区，必须按 usable 截断，
        // 否则调用方会把缓冲区尾部上一次的旧数据也写出去（听起来就是电流音 + 时长变长）。
        return if (usable == src.size) src else src.copyOf(usable)
    }

    /** 流结束时是否还有落单的半个采样（正常数据不会出现）。 */
    fun hasPending(): Boolean = carry >= 0

    private companion object {
        val EMPTY = ByteArray(0)
    }
}
