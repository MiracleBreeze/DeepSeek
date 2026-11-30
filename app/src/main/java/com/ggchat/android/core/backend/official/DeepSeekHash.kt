package com.ggchat.android.core.backend.official

import java.util.Base64

/**
 * M485：`DeepSeekHashV1` 的纯 Kotlin 实现（官方 原生库 的等价物）。
 *
 * 来自实测（用户的 PoW 报告，三个样本已用真库 + 自实现交叉验证）：
 * - 标准 SHA3-256 的 sponge（rate=136、pad=0x06/0x80、输出 32 字节、小端 lane），
 * - **唯一区别：keccak-f 只跑第 1..23 轮，跳过第 0 轮**（RC[0] 不用）；
 * - 求 PoW 时：`message = base || decimal(counter)`，`base = salt + "_" + expire_at + "_"`，
 *   摘要**整段 32 字节等于 challenge 的 hex 解码值**，`counter` 从 0 开始，最多 `difficulty` 次。
 */
object DeepSeekHash {

    private val RC: LongArray = arrayOf(
        "0000000000000001", "0000000000008082", "800000000000808a", "8000000080008000",
        "000000000000808b", "0000000080000001", "8000000080008081", "8000000000008009",
        "000000000000008a", "0000000000000088", "0000000080008009", "000000008000000a",
        "000000008000808b", "800000000000008b", "8000000000008089", "8000000000008003",
        "8000000000008002", "8000000000000080", "000000000000800a", "800000008000000a",
        "8000000080008081", "8000000000008080", "0000000080000001", "8000000080008008",
    ).map { java.lang.Long.parseUnsignedLong(it, 16) }.toLongArray()

    // rho 旋转量，索引 x + 5*y
    private val ROT = intArrayOf(
        0, 1, 62, 28, 27,
        36, 44, 6, 55, 20,
        3, 10, 43, 25, 39,
        41, 45, 15, 21, 8,
        18, 2, 61, 56, 14,
    )

    private const val RATE = 136
    private const val HASH_BYTES = 32

    private fun keccakF(a: LongArray) {
        val c = LongArray(5)
        val b = LongArray(25)
        // 跳过第 0 轮：从 RC[1] 开始
        for (round in 1 until 24) {
            // theta
            for (x in 0 until 5) {
                c[x] = a[x] xor a[x + 5] xor a[x + 10] xor a[x + 15] xor a[x + 20]
            }
            for (x in 0 until 5) {
                val d = c[(x + 4) % 5] xor java.lang.Long.rotateLeft(c[(x + 1) % 5], 1)
                for (y in 0 until 5) a[x + 5 * y] = a[x + 5 * y] xor d
            }
            // rho + pi
            for (x in 0 until 5) {
                for (y in 0 until 5) {
                    b[y + 5 * ((2 * x + 3 * y) % 5)] =
                        java.lang.Long.rotateLeft(a[x + 5 * y], ROT[x + 5 * y])
                }
            }
            // chi
            for (x in 0 until 5) {
                for (y in 0 until 5) {
                    a[x + 5 * y] = b[x + 5 * y] xor
                        (b[(x + 1) % 5 + 5 * y].inv() and b[(x + 2) % 5 + 5 * y])
                }
            }
            // iota
            a[0] = a[0] xor RC[round]
        }
    }

    /** 标准 SHA3-256 的 sponge，但置换跳过第 0 轮。 */
    fun hash(message: ByteArray): ByteArray {
        val state = LongArray(25)
        var offset = 0
        while (offset + RATE <= message.size) {
            for (i in 0 until RATE) {
                val lane = i / 8
                val shift = (i % 8) * 8
                state[lane] = state[lane] xor ((message[offset + i].toLong() and 0xFFL) shl shift)
            }
            keccakF(state)
            offset += RATE
        }
        // 末块 + padding（0x06 ... 0x80）
        val rem = message.size - offset
        for (i in 0 until rem) {
            val lane = i / 8
            val shift = (i % 8) * 8
            state[lane] = state[lane] xor ((message[offset + i].toLong() and 0xFFL) shl shift)
        }
        state[rem / 8] = state[rem / 8] xor (0x06L shl ((rem % 8) * 8))
        state[RATE / 8 - 1] = state[RATE / 8 - 1] xor (0x80L shl 56)
        keccakF(state)

        val out = ByteArray(HASH_BYTES)
        for (i in 0 until HASH_BYTES) {
            out[i] = ((state[i / 8] ushr ((i % 8) * 8)) and 0xFF).toByte()
        }
        return out
    }

    /** 对 `base + decimal(counter)` 找与 challenge 完全相等的摘要；返回 counter，失败 -1。 */
    fun solve(base: String, challengeHex: String, difficulty: Long): Long {
        val target = challengeHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        if (target.size != HASH_BYTES) return -1
        val baseBytes = base.toByteArray(Charsets.UTF_8)
        var counter = 0L
        while (counter < difficulty) {
            val suffix = counter.toString().toByteArray(Charsets.UTF_8)
            val msg = ByteArray(baseBytes.size + suffix.size)
            System.arraycopy(baseBytes, 0, msg, 0, baseBytes.size)
            System.arraycopy(suffix, 0, msg, baseBytes.size, suffix.size)
            if (hash(msg).contentEquals(target)) return counter
            counter++
        }
        return -1
    }

    /** 组装 `x-ds-pow-response`：base64(JSON)。 */
    fun powHeader(
        algorithm: String,
        challenge: String,
        salt: String,
        signature: String,
        answer: Long,
        targetPath: String,
    ): String {
        val json = buildString {
            append("{")
            append("\"algorithm\":\"").append(algorithm).append("\",")
            append("\"challenge\":\"").append(challenge).append("\",")
            append("\"salt\":\"").append(salt).append("\",")
            append("\"signature\":\"").append(signature).append("\",")
            append("\"answer\":").append(answer).append(",")
            append("\"target_path\":\"").append(targetPath).append("\"")
            append("}")
        }
        return Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))
    }
}
