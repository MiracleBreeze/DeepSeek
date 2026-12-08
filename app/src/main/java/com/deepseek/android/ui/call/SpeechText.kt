package com.deepseek.android.ui.call

/**
 * 把模型输出的 Markdown 文本转成"能读"的纯文本（M387）。
 *
 * 为什么需要：TTS 收到的是原文，里面夹着
 * - Markdown 记号：`**加粗**`、``  ``、`#` 标题、`- ` / `1. ` 列表、`> ` 引用、链接语法；
 * - **emoji**（✅ ❌ 😊 📁 这类）。实测：带 emoji 的片段 TTS 会**长时间停顿甚至整段失败**，
 *   表现就是"读到表情符号就卡住、后面那句话没读"。
 *
 * 处理：去标记、去 emoji、把换行/多空白压成一个空格，标点保留（朗读需要停顿感）。
 */
object SpeechText {

    private val markdownPatterns = listOf(
        Regex("!\\[[^\\]]*]\\([^)]*\\)"),          // ![alt](url)
        Regex("\\[([^\\]]*)]\\([^)]*\\)"),          // [text](url) → text
        Regex("```[\\s\\S]*?```"),                  // 代码块整体去掉
        Regex("`([^`]*)`"),                         // 行内 code → 内容
        Regex("\\*\\*([^*]*)\\*\\*"),               // **bold**
        Regex("__([^_]*)__"),                       // __bold__
        Regex("\\*([^*]*)\\*"),                     // *italic*
        Regex("~~([^~]*)~~"),                       // ~~删除线~~
        Regex("^\\s{0,3}#{1,6}\\s*", RegexOption.MULTILINE),   // 标题记号
        Regex("^\\s{0,3}>\\s?", RegexOption.MULTILINE),        // 引用记号
        Regex("^\\s{0,3}[-*+]\\s+", RegexOption.MULTILINE),    // 无序列表
        Regex("^\\s{0,3}\\d+[.)]\\s+", RegexOption.MULTILINE), // 有序列表
    )

    /** emoji / 符号区（含变体选择符与零宽连接符）。 */
    private val emojiRegex = Regex(
        "[" +
            "\\u2190-\\u21FF" +      // 箭头
            "\\u2300-\\u23FF" +      // 技术符号
            "\\u2460-\\u24FF" +      // 带圈数字
            "\\u25A0-\\u27BF" +      // 几何图形 / 符号 / 装饰
            "\\u2B00-\\u2BFF" +      // 杂项符号箭头
            "\\uFE00-\\uFE0F" +      // 变体选择符
            "\\u200D" +              // 零宽连接符
            "\\u20E3" +              // 组合键帽
            "\\uD800-\\uDFFF" +      // 代理对（emoji 基本都在这里）
            "\\u00A9\\u00AE\\u203C\\u2049\\u2122\\u2139\\u3030\\u303D\\u3297\\u3299" +
            "]",
    )

    /** 只保留"读出来有意义"的字符：汉字、字母数字、常用标点。 */
    fun forTts(raw: String): String {
        var t = raw
        markdownPatterns.forEach { re ->
            // 有的 pattern 没有捕获组（标题/列表记号），所以不能用 "$1"，统一按"取组 1，没有就删掉"
            t = re.replace(t) { m -> m.groupValues.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: "" }
        }
        t = filterReadable(t)
        t = t.replace(Regex("[ \\t]+"), " ")
        t = t.replace(Regex("\\n{2,}"), "。")
        t = t.replace("\n", " ")
        t = t.replace(Regex("[、,]{2,}"), "，")
        t = t.replace(Regex("。{2,}"), "。")
        return t.trim()
    }

    /**
     * 按 **code point** 过滤：emoji 是代理对（U+1F60A 之类），Java 正则的 `[\uD800-\uDFFF]`
     * 匹配不到它们（那是码位不是码元），实测 `😊` 会漏过去 —— 所以这里逐码位判断。
     */
    private fun filterReadable(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val len = Character.charCount(cp)
            if (keep(cp)) out.appendCodePoint(cp)
            i += len
        }
        return out.toString()
    }

    private fun keep(cp: Int): Boolean = when {
        cp == '\n'.code || cp == ' '.code -> true
        // 常用中英文标点
        cp in 0x0021..0x002F || cp in 0x003A..0x0040 || cp in 0x005B..0x0060 || cp in 0x007B..0x007E -> true
        cp in 0x3000..0x303F -> true                 // 中文标点
        cp in 0xFF01..0xFF65 -> true                 // 全角标点/字母数字
        // 汉字
        cp in 0x4E00..0x9FFF || cp in 0x3400..0x4DBF -> true
        // 其余按字符类型：只留字母和数字（含中英文）
        else -> {
            val type = Character.getType(cp)
            type == Character.UPPERCASE_LETTER.toInt() ||
                type == Character.LOWERCASE_LETTER.toInt() ||
                type == Character.OTHER_LETTER.toInt() ||
                type == Character.DECIMAL_DIGIT_NUMBER.toInt() ||
                type == Character.LETTER_NUMBER.toInt() ||
                type == Character.SPACE_SEPARATOR.toInt()
        }
    }
}
