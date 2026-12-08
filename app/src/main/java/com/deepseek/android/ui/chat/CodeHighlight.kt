package com.deepseek.android.ui.chat

import com.deepseek.android.ui.theme.DsColors
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString

/**
 * M133：代码块语法高亮（官方 App 实测：浅色 Atom One Light / 深色 One Dark）。
 *
 * 取证：
 *  - 浅色（m133_official_light_code.png）：关键字 #A626A4、内置 #4078F2、数字/常量 #C18401/#986801
 *  - 深色（official_dark_think.png）：关键字 #C678DD、数字 #D19A66、常量 #E6C07B
 *  - 正文 #191B23 / #E1E2EC、底 #FAFAFA / #333333（已有 token）
 *
 * 实现为轻量启发式词法：注释 / 字符串 / 数字 / 关键字 / 内置函数，其余走正文色。
 * 不做完整语义解析（官方也是编辑器级高亮，不是编译级）。
 */
object CodeHighlight {

    private val PY_KEYWORDS = setOf(
        "def", "class", "return", "if", "elif", "else", "for", "while", "in", "is", "not",
        "and", "or", "import", "from", "as", "try", "except", "finally", "raise", "with",
        "lambda", "yield", "pass", "break", "continue", "global", "nonlocal", "assert",
        "del", "async", "await", "True", "False", "None",
    )

    private val PY_BUILTINS = setOf(
        "print", "len", "range", "str", "int", "float", "list", "dict", "set", "tuple",
        "sum", "min", "max", "abs", "enumerate", "zip", "map", "filter", "sorted",
        "reversed", "open", "type", "isinstance", "super", "repr", "format", "any", "all",
    )

    private val C_KEYWORDS = setOf(
        "if", "else", "for", "while", "return", "function", "class", "var", "let", "const",
        "new", "import", "export", "default", "public", "private", "protected", "static",
        "final", "void", "int", "long", "float", "double", "char", "bool", "boolean",
        "true", "false", "null", "undefined", "switch", "case", "break", "continue",
        "this", "super", "extends", "implements", "interface", "package", "struct",
        "func", "fn", "impl", "match", "use", "mod", "pub", "async", "await", "try",
        "catch", "finally", "throw", "throws", "instanceof", "typeof", "defer", "go",
        "range", "nil", "type", "enum", "record", "yield", "in", "of", "as", "synchronized",
    )

    private val C_BUILTINS = setOf(
        "console", "log", "print", "println", "printf", "len", "append", "make", "map",
        "filter", "reduce", "parseInt", "parseFloat", "String", "Number", "Math", "JSON",
        "Object", "Array", "Promise", "setTimeout", "setInterval", "require", "module",
        "System", "out", "args", "main", "strlen", "malloc", "free", "memcpy",
    )

    private val WORD = Regex("[A-Za-z_][A-Za-z0-9_]*")
    private val COMMENT = Regex("#[^\\n]*|//[^\\n]*|/\\*[\\s\\S]*?\\*/")
    private val STRING = Regex("\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|`(?:\\\\.|[^`\\\\])*`")
    private val NUMBER = Regex("0[xX][0-9a-fA-F]+|\\b\\d+(?:\\.\\d+)?\\b")

    /** 语言 → 关键字/内置集合；未知语言按 C 系处理。 */
    private fun keywordsOf(language: String): Pair<Set<String>, Set<String>> {
        val lang = language.trim().lowercase()
        return when {
            lang.startsWith("py") -> PY_KEYWORDS to PY_BUILTINS
            lang == "json" -> emptySet<String>() to emptySet()
            else -> C_KEYWORDS to C_BUILTINS
        }
    }

    fun highlight(code: String, language: String, colors: DsColors): AnnotatedString {
        val (keywords, builtins) = keywordsOf(language)
        val spans = mutableListOf<Triple<Int, Int, SpanStyle>>() // start, end, style

        fun add(start: Int, end: Int, color: androidx.compose.ui.graphics.Color) {
            spans += Triple(start, end, SpanStyle(color = color))
        }

        // 先标记注释与字符串（优先级最高），再处理其余区间
        val blocked = BooleanArray(code.length)
        for (m in COMMENT.findAll(code)) {
            add(m.range.first, m.range.last + 1, colors.codeComment)
            for (i in m.range) blocked[i] = true
        }
        for (m in STRING.findAll(code)) {
            if (m.range.any { blocked[it] }) continue
            add(m.range.first, m.range.last + 1, colors.codeString)
            for (i in m.range) blocked[i] = true
        }
        for (m in NUMBER.findAll(code)) {
            if (m.range.any { blocked[it] }) continue
            add(m.range.first, m.range.last + 1, colors.codeNumber)
        }
        for (m in WORD.findAll(code)) {
            if (m.range.any { blocked[it] }) continue
            val w = m.value
            val after = code.getOrNull(m.range.last + 1)
            val isCall = after == '('
            when {
                keywords.contains(w) -> add(m.range.first, m.range.last + 1, colors.codeKeyword)
                builtins.contains(w) || isCall -> add(m.range.first, m.range.last + 1, colors.codeBuiltin)
            }
        }

        return buildAnnotatedString {
            append(code)
            spans.forEach { (s, e, style) -> addStyle(style, s, e) }
        }
    }
}
