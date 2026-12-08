package com.deepseek.android.ui.chat.math

/**
 * M494：识别正文里的公式定界符。
 *
 * 官方 公开说明 用 `micromark-extension-llm-math`（`singleDollarTextMath: true`），
 * 也就是四种定界符都吃：`$$…$$`、`\[…\]`（块级）、`\(…\)`、`$…$`（行内）。
 * 我们的正文是逐行渲染的，所以这里只做纯文本切分，交给上层排版。
 *
 * 单 `$` 要避免把「$5 和 $10」当公式：开符后面不能是空白/数字，闭符前面不能是空白、
 * 后面不能紧跟数字。
 */
internal sealed interface MathSegment {
    data class Text(val text: String) : MathSegment
    data class Math(val tex: String) : MathSegment
}

internal object MathScanner {

    /** 块级公式：`$$…$$`（可跨行）与 `\[…\]`。 */
    fun splitDisplay(source: String): List<MathSegment> {
        val out = mutableListOf<MathSegment>()
        var cursor = 0
        val text = StringBuilder()
        var i = 0
        while (i < source.length) {
            val rest = source
            if (rest.startsWith("$$", i) || rest.startsWith("\\[", i)) {
                val closeMarker = if (rest.startsWith("$$", i)) "$$" else "\\]"
                val start = i + 2
                val end = indexOfClosing(source, start, closeMarker)
                if (end >= 0) {
                    val tex = source.substring(start, end)
                    if (tex.isNotBlank()) {
                        if (text.isNotEmpty()) {
                            out += MathSegment.Text(text.toString())
                            text.clear()
                        }
                        out += MathSegment.Math(tex)
                        i = end + closeMarker.length
                        cursor = i
                        continue
                    }
                }
            }
            // 跳过代码围栏里的内容（``` 之间的 $ 不是公式）
            if (rest.startsWith("```", i)) {
                val end = source.indexOf("```", i + 3)
                if (end >= 0) {
                    text.append(source, i, end + 3)
                    i = end + 3
                    continue
                }
            }
            text.append(source[i])
            i++
        }
        if (text.isNotEmpty()) out += MathSegment.Text(text.toString())
        if (out.isEmpty()) out += MathSegment.Text(source)
        return out
    }

    /** 行内公式：`\(…\)` 与 `$…$`（`$$` 已在块级处理，这里也接受单行 `$$…$$`）。 */
    fun splitInline(line: String): List<MathSegment> {
        val out = mutableListOf<MathSegment>()
        val text = StringBuilder()
        var i = 0
        while (i < line.length) {
            val c = line[i]
            // 行内代码里的 $ 不算公式
            if (c == '`') {
                val end = line.indexOf('`', i + 1)
                if (end > i) {
                    text.append(line, i, end + 1)
                    i = end + 1
                    continue
                }
            }
            if (c == '\\' && i + 1 < line.length && line[i + 1] == '(') {
                val end = line.indexOf("\\)", i + 2)
                if (end > i) {
                    val tex = line.substring(i + 2, end)
                    if (tex.isNotBlank()) {
                        flush(text, out)
                        out += MathSegment.Math(tex)
                        i = end + 2
                        continue
                    }
                }
            }
            if (c == '$') {
                val double = i + 1 < line.length && line[i + 1] == '$'
                val start = if (double) i + 2 else i + 1
                if (start < line.length && !line[start].isWhitespace() && !line[start].isDigit()) {
                    val close = findClosingDollar(line, start, double)
                    if (close > start) {
                        val tex = line.substring(start, close)
                        if (tex.isNotBlank()) {
                            flush(text, out)
                            out += MathSegment.Math(tex)
                            i = close + (if (double) 2 else 1)
                            continue
                        }
                    }
                }
            }
            text.append(c)
            i++
        }
        flush(text, out)
        return out
    }

    private fun flush(text: StringBuilder, out: MutableList<MathSegment>) {
        if (text.isEmpty()) return
        out += MathSegment.Text(text.toString())
        text.clear()
    }

    private fun findClosingDollar(line: String, from: Int, double: Boolean): Int {
        var i = from
        while (i < line.length) {
            if (line[i] == '\\') {
                i += 2
                continue
            }
            if (line[i] == '$') {
                if (double) {
                    if (i + 1 < line.length && line[i + 1] == '$') return i
                } else {
                    val previous = if (i > 0) line[i - 1] else ' '
                    val next = if (i + 1 < line.length) line[i + 1] else ' '
                    if (!previous.isWhitespace() && !next.isDigit()) return i
                }
            }
            i++
        }
        return -1
    }

    private fun indexOfClosing(source: String, from: Int, marker: String): Int {
        var i = from
        while (i < source.length) {
            if (source.startsWith(marker, i)) return i
            i++
        }
        return -1
    }
}
