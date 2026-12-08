package com.deepseek.android.ui.call

/**
 * 把流式到达的回答文本切成"可以立刻合成的一句"（P4 用，纯 Kotlin、可单测）。
 *
 * 为什么要切句：`/v1/tools/tts` 是**按请求合成**的流，等整段回答生成完再合成，首声会被拉长 1~3s；
 * 边生成边按句送进去，第一句到就能出声。
 *
 * 规则：
 * - 句末标点 `。！？!?；;…`、逗号顿号之外的换行都算断句点；
 * - 片段短于 [minChars] 时继续往后并到下一个断句点，避免"嗯。""好。"这种碎句各发一次请求；
 * - [flush] 把剩余尾巴吐出来（回答结束时调用）。
 */
class SentenceChunker(private val minChars: Int = 24) {

    private val buffer = StringBuilder()

    fun push(delta: String): List<String> {
        buffer.append(delta)
        val out = mutableListOf<String>()
        while (true) {
            val end = findEnd(from = 0)
            if (end < 0) break
            if (end + 1 >= minChars) {
                out += buffer.substring(0, end + 1).trim()
                buffer.delete(0, end + 1)
                continue
            }
            // 当前片段太短：找一个更靠后的断句点合并；找不到就等更多文本
            val next = findEnd(from = end + 1)
            if (next < 0) break
            out += buffer.substring(0, next + 1).trim()
            buffer.delete(0, next + 1)
        }
        return out
    }

    fun flush(): String? {
        val rest = buffer.toString().trim()
        buffer.setLength(0)
        return rest.ifEmpty { null }
    }

    private fun findEnd(from: Int): Int {
        for (i in from until buffer.length) {
            if (buffer[i] in ENDINGS) return i
        }
        return -1
    }

    companion object {
        private val ENDINGS = charArrayOf('。', '！', '？', '!', '?', '；', ';', '…', '\n')
    }
}
