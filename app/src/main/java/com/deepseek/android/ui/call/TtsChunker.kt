package com.deepseek.android.ui.call

/**
 * 把流式回答切成「送给 TTS 的小段」（M389）。
 *
 * 为什么不是一句一请求（M386 的做法）：一句一请求 = 每句一次网络往返 + 首包，
 * 句间有明显空隙、句子越多空隙越多、任何一句失败就丢一句。官方（实时 bot）没有这个问题。
 *
 * 现在的策略：
 * - **首段**只要攒到 ~10 字、遇到句末标点就发 → 首声快；
 * - **之后每段攒到 ~70 字**（M403：120→70，配合 MediaPlayer 整段下载与预取，，在最后一个标点处切开 → 请求数从"每句一次"降到"每 3~5 句一次"，
 *   空隙更小、单段失败影响更小；且整段下载的等待时间随段长变短而缩短；
 * - 文本流结束时 `flush()` 把剩余一次发完。
 */
class TtsChunker(
    private val firstMin: Int = 10,
    private val nextMin: Int = 70,
) {

    var emitted = 0
        private set

    /** 从缓冲区切出可发的一段（切掉的部分会从 [buffer] 删除）；不够长返回 null。 */
    fun take(buffer: StringBuilder): String? {
        val min = if (emitted == 0) firstMin else nextMin
        if (buffer.length < min) return null
        // 在 min..min*2 之间找最后一个句末标点，找不到就硬切。
        // 注意下界是 0 而不是 min-1：首段要"遇到第一个句末就发"（首声快），
        // 代价是会切出"你呢？"这种碎段 —— 碎段的静音问题在播放器侧修（M398 eof flush）。
        val limit = minOf(buffer.length, min * 2)
        var cut = -1
        if (emitted == 0) {
            // 首段：窗口内最后一个句末（尽量把完整句子一次发出去，首声快）
            for (i in limit - 1 downTo 0) {
                if (buffer[i] in ENDINGS) {
                    cut = i
                    break
                }
            }
        } else {
            // 之后：从 min 往后找**第一个**句末 —— 段短一点，整段下载更快、段间更密
            for (i in (min - 1) until limit) {
                if (buffer[i] in ENDINGS) {
                    cut = i
                    break
                }
            }
        }
        if (cut < 0) {
            if (buffer.length < limit) return null
            cut = min - 1
        }
        val piece = buffer.substring(0, cut + 1).trim()
        buffer.delete(0, cut + 1)
        if (piece.isNotEmpty()) emitted += 1
        return piece.ifEmpty { null }
    }

    /** 文本结束：剩余全给（可能很短，也发）。 */
    fun flush(buffer: StringBuilder): String? {
        val rest = buffer.toString().trim()
        buffer.setLength(0)
        return rest.ifEmpty { null }
    }

    private companion object {
        val ENDINGS = charArrayOf('。', '！', '？', '!', '?', '；', ';', '…', '，', ',', '\n')
    }
}
