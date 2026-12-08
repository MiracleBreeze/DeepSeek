package com.deepseek.android.ui.chat.math

import com.deepseek.android.ui.chat.math.MathSymbols.Kind

/** 排版样式：字号比例与上下标规则都跟着它走（TeX 的 display/text/script/scriptscript）。 */
internal enum class MathStyleKind {
    DISPLAY, TEXT, SCRIPT, SCRIPTSCRIPT;

    /** 上标/下标用的样式。 */
    val script: MathStyleKind
        get() = when (this) {
            DISPLAY, TEXT -> SCRIPT
            else -> SCRIPTSCRIPT
        }

    /** 分式的分子/分母用的样式。 */
    val fracPart: MathStyleKind
        get() = when (this) {
            DISPLAY -> TEXT
            TEXT -> SCRIPT
            else -> SCRIPTSCRIPT
        }

    /** 字号倍率。 */
    val scale: Float
        get() = when (this) {
            DISPLAY, TEXT -> 1f
            SCRIPT -> 0.7f
            SCRIPTSCRIPT -> 0.5f
        }
}

/** 解析出来的公式树。 */
internal sealed interface MNode

internal class MRow(val items: List<MNode>) : MNode

/** 单个字形：字体由符号表决定。 */
internal class MGlyph(
    val font: MathFont,
    val code: Int,
    val kind: Kind = Kind.ORD,
    /** 大算符的上下限：display 时放上下（∑），否则放右侧（∫） */
    val limits: Boolean = false,
) : MNode

/** `\text{}` / 未知命令兜底：整段交给系统字体画（能吃中文）。 */
internal class MTextRun(val text: String, val italic: Boolean = false) : MNode

internal class MSpace(val em: Float) : MNode

/** 字体覆盖组（\mathrm / \mathbf / \mathbb / \mathcal …）；子节点里的字母已在解析时换字体。 */
internal class MFrac(val num: List<MNode>, val den: List<MNode>, val bar: Boolean = true) : MNode

internal class MSqrt(val body: List<MNode>, val index: List<MNode>?) : MNode

internal class MScripts(val base: List<MNode>, val sub: List<MNode>?, val sup: List<MNode>?) : MNode

/** `\left…\right`：内容里的括号按内容高度拉伸。 */
internal class MDelimited(val left: MGlyph?, val right: MGlyph?, val body: List<MNode>) : MNode

/** 重音（\hat \vec \bar \tilde \dot \ddot \overline \underline …）。 */
internal class MAccent(val accent: MGlyph, val body: List<MNode>, val under: Boolean = false) : MNode

/** 矩阵/对齐/cases：行内按列对齐。 */
internal class MMatrix(
    val rows: List<List<List<MNode>>>,
    val left: MGlyph?,
    val right: MGlyph?,
) : MNode

/** 直立函数名（\sin \log \lim …）；[limits] 为 true 时 display 下把上下标排在下方。 */
internal class MOpName(val text: String, val limits: Boolean = false) : MNode

/** `\not=` / `\notin`：在原符号上叠一道斜杠（官方宏  = `\not\equals`）。 */
internal class MNegated(val base: MNode) : MNode

/** \overline / \underline：整段铺一条横线（不是重音字形）。 */
internal class MOverline(val body: List<MNode>, val under: Boolean) : MNode

/**
 * TeX 子集解析器。
 *
 * 支持：`\frac \dfrac \tfrac \binom`、`\sqrt[n]{}`、`^ _`、`\left…\right`、`\overline \underline`、
 * `\hat \bar \vec \tilde \dot \ddot \widehat \widetilde`、`\text \mathrm \mathbf \mathit \mathbb \mathcal \operatorname`、
 * `\sum \prod \int \oint \lim \max \min …`（含上下限）、矩阵族（`matrix/pmatrix/bmatrix/Bmatrix/vmatrix/Vmatrix/cases/aligned/array`）、
 * 间距命令（`\, \: \; \! \quad \qquad`）以及符号表里的 480 个符号。
 *
 * 解析失败（括号不配对、未知环境等）返回 null，调用方回落到原文 —— 与官方 公开说明 的
 * fallback 行为一致（`MathFormula.tsx`：渲染失败显示原文）。
 */
internal class TexParser private constructor(private val src: String) {

    private var pos = 0
    private var letterFont: MathFont = MathFont.MI

    companion object {
        fun parse(source: String): MNode? = try {
            TexParser(source).parseAll()
        } catch (_: Throwable) {
            null
        }

        /** 只判断能不能解析（单测/降级用）。 */
        fun canParse(source: String): Boolean = parse(source) != null

        private val ACCENTS = mapOf(
            "hat" to "hat",
            "vec" to "vec",
            "bar" to "bar",
            "tilde" to "tilde",
            "dot" to "dot",
            "ddot" to "ddot",
            "check" to "check",
            "acute" to "acute",
            "grave" to "grave",
            "breve" to "breve",
            "widehat" to "widehat",
            "widetilde" to "widetilde",
        )

        /** 字体切换命令。 */
        private val FONT_SWITCH = mapOf(
            "mathrm" to MathFont.RM,
            "mathbf" to MathFont.BF,
            "mathit" to MathFont.MI,
            "mathbb" to MathFont.BB,
            "mathcal" to MathFont.SY,
            "mathscr" to MathFont.SY,
            "mathsf" to MathFont.RM,
            "mathtt" to MathFont.RM,
            "mathnormal" to MathFont.MI,
        )

        private val SPACES = mapOf(
            "," to 0.1667f,
            ":" to 0.2222f,
            ";" to 0.2778f,
            "!" to -0.1667f,
            " " to 0.25f,
            "quad" to 1f,
            "qquad" to 2f,
            "enspace" to 0.5f,
            "thinspace" to 0.1667f,
        )

        /** 上/下限型函数名：直立显示，display 时上下限排在下方。 */
        private val LIMIT_OPS = setOf("lim", "max", "min", "sup", "inf", "det", "gcd", "Pr", "limsup", "liminf")

        private val OP_NAMES = setOf(
            "sin", "cos", "tan", "cot", "sec", "csc", "arcsin", "arccos", "arctan",
            "sinh", "cosh", "tanh", "coth", "log", "ln", "lg", "exp", "deg", "dim",
            "ker", "hom", "arg", "bmod",
        )

        /** 让 [parseList] 停下来的命令：环境内的换行/换列与 \right、\end。 */
        private val TERMINATORS = setOf("right", "end", "middle", "cr", "\\")

        /** 积分符号的上下限永远排右侧（TeX: \int 是 \nolimits）。 */
        private val INTEGRALS = setOf("int", "oint", "iint", "iiint", "oiint", "smallint")
    }

    private fun parseAll(): MNode {
        val body = parseList(terminator = null)
        return MRow(body)
    }

    // ---------------------------------------------------------------- 扫描

    private fun eof() = pos >= src.length

    private fun peek(): Char = if (eof()) '\u0000' else src[pos]

    private fun skipSpaces() {
        while (!eof() && src[pos].isWhitespace()) pos++
    }

    /** 读一段 {…}；没有花括号时按单个 token 处理（TeX 的 \frac12 也合法）。 */
    private fun parseArg(): List<MNode> {
        skipSpaces()
        if (eof()) return emptyList()
        return if (peek() == '{') {
            pos++
            val body = parseList(terminator = '}')
            if (!eof() && peek() == '}') pos++
            body
        } else {
            listOfNotNull(parseAtom())
        }
    }

    /**
     * 解析到终止符为止。终止符包括 `}`、`&`、`\\`、`\right`、`\end{…}`、`\middle`。
     */
    private fun parseList(terminator: Char?): List<MNode> {
        val out = mutableListOf<MNode>()
        while (true) {
            skipSpaces()
            if (eof()) break
            val c = peek()
            if (terminator != null && c == terminator) break
            if (c == '&') break
            if (c == '\\') {
                val save = pos
                val command = readCommand()
                pos = save
                if (command in TERMINATORS) break
            }
            if (c == '_' || c == '^') {
                pos++
                val script = parseArg()
                val base = if (out.isNotEmpty()) out.removeAt(out.lastIndex) else MRow(emptyList())
                out += attachScript(base, c, script)
                continue
            }
            val atom = parseAtom() ?: continue
            out += atom
        }
        return out
    }

    /** 把 `_`/`^` 挂到前一个原子上；`a^2_b` 与 `a_b^2` 都并到同一组。 */
    private fun attachScript(base: MNode, marker: Char, script: List<MNode>): MNode {
        val existing = base as? MScripts
        return when {
            existing == null && marker == '_' -> MScripts(listOf(base), script, null)
            existing == null -> MScripts(listOf(base), null, script)
            marker == '_' && existing.sub == null -> MScripts(existing.base, script, existing.sup)
            marker == '^' && existing.sup == null -> MScripts(existing.base, existing.sub, script)
            else -> base
        }
    }

    private fun readCommand(): String {
        // 调用时 pos 指向 '\\'
        pos++
        if (eof()) return ""
        if (src[pos].isLetter()) {
            val sb = StringBuilder()
            while (!eof() && src[pos].isLetter()) sb.append(src[pos++])
            return sb.toString()
        }
        if (src[pos] == '\\') {
            pos++
            return "\\"
        }
        return src[pos++].toString()
    }

    // ---------------------------------------------------------------- 原子

    private fun parseAtom(): MNode? {
        skipSpaces()
        if (eof()) return null
        val c = peek()
        return when {
            c == '{' -> {
                pos++
                val body = parseList(terminator = '}')
                if (!eof() && peek() == '}') pos++
                MRow(body)
            }
            c == '}' -> {
                pos++
                null
            }
            c == '\\' -> parseCommand()
            c == '~' -> {
                pos++
                MSpace(0.25f)
            }
            c == '&' -> null
            c.isDigit() -> {
                // 连续的十进制数字整体做一个原子，间距更自然
                val start = pos
                while (!eof() && (src[pos].isDigit() || (src[pos] == '.' && pos + 1 < src.length && src[pos + 1].isDigit()))) pos++
                MRow(src.substring(start, pos).map { MGlyph(MathFont.RM, it.code, Kind.ORD) })
            }
            c.isLetter() -> {
                pos++
                MGlyph(letterFont, c.code, Kind.ORD)
            }
            else -> {
                pos++
                plainCharGlyph(c)
            }
        }
    }

    /**
     * 非字母字符的字形。
     *
     * 注意：CM 字体的码位是 **TeX 编码（OT1）而不是 ASCII**，`<` `>` `"` `` ` `` 这些位置放的是别的字形
     * （OT1 的 0x3C 是 ¡、0x3E 是 ¿；`<`/`>` 在 cmmi10 的 0x3C/0x3E）。
     * 所以这里查官方 `TeXFormulaSettings.xml` 的「字符 → 符号名」表（[MathSymbols.forChar]）。
     */
    private fun plainCharGlyph(c: Char): MNode {
        when (c) {
            '{', '}', '"', '`' -> return MSpace(0f)
            '$', '%', '#', '_', '&' -> return MTextRun(c.toString())
        }
        val sym = MathSymbols.forChar(c)
        if (sym != null) return MGlyph(sym.font, sym.code, sym.kind)
        return when (c) {
            '\'' -> glyph("prime") ?: MTextRun("'")
            '|' -> glyph("vert") ?: MGlyph(MathFont.RM, '|'.code, Kind.ORD)
            '<' -> glyph("lt") ?: MTextRun("<")
            '>' -> glyph("gt") ?: MTextRun(">")
            '-' -> glyph("minus") ?: MGlyph(MathFont.RM, '-'.code, Kind.BIN)
            else -> MTextRun(c.toString())
        }
    }

    private fun parseCommand(): MNode? {
        val name = readCommand()
        if (name.isEmpty()) return null
        // 大括号/百分号等转义
        when (name) {
            "{", "}", "%", "#", "$", "_", "&", "|" -> {
                val sym = MathSymbols.table[name]
                if (sym != null) return MGlyph(sym.font, sym.code, sym.kind)
                return MTextRun(name)
            }
        }
        SPACES[name]?.let { return MSpace(it) }
        if (name == "\\") return MSpace(0f)
        if (name == " ") return MSpace(0.25f)

        when (name) {
            "frac", "dfrac", "tfrac", "cfrac" -> {
                val num = parseArg()
                val den = parseArg()
                return MFrac(num, den, bar = true)
            }
            "binom", "dbinom", "tbinom" -> {
                val num = parseArg()
                val den = parseArg()
                return MFrac(num, den, bar = false)
            }
            "sqrt" -> {
                skipSpaces()
                var index: List<MNode>? = null
                if (!eof() && peek() == '[') {
                    pos++
                    index = parseList(terminator = ']')
                    if (!eof() && peek() == ']') pos++
                }
                return MSqrt(parseArg(), index)
            }
            "left" -> return parseLeft()
            "right" -> {
                // 没有配对的 \right：吃掉它的定界符，避免原文泄漏
                readDelimiter()
                return null
            }
            "overline" -> return MOverline(parseArg(), under = false)
            "underline" -> return MOverline(parseArg(), under = true)
            "text", "textrm", "textnormal", "mbox", "hbox" -> return MTextRun(readRawGroup())
            "operatorname" -> return MOpName(readRawGroup(), limits = false)
            "begin" -> return parseEnvironment(readRawGroup())
            "end" -> {
                readRawGroup()
                return null
            }
            "limits", "nolimits", "displaystyle", "textstyle", "scriptstyle", "scriptscriptstyle" -> return null
            else -> Unit
        }

        ACCENTS[name]?.let { symName ->
            val sym = MathSymbols.table[symName] ?: return null
            return accentOf(sym, under = false, body = parseArg())
        }

        FONT_SWITCH[name]?.let { font ->
            val previous = letterFont
            letterFont = font
            val body = parseArg()
            letterFont = previous
            return MRow(body)
        }

        if (name in LIMIT_OPS) return MOpName(name, limits = true)
        if (name in OP_NAMES) return MOpName(name, limits = false)

        when (name) {
            // 官方 TeXFormulaSettings：/ = `\not\equals`
            "ne", "neq" -> return negate(glyph("equals") ?: MGlyph(MathFont.RM, '='.code, Kind.REL))
            "notin" -> return negate(glyph("in") ?: return MTextRun("\\notin"))
            "not" -> return negate(namedAtom(parseArg()))
            "le" -> return glyph("leq")?.let { MGlyph(it.font, it.code, it.kind) } ?: return null
            "ge" -> return glyph("geq")?.let { MGlyph(it.font, it.code, it.kind) } ?: return null
            "ldots", "dots", "dotsc", "hdots" -> return dots("normaldot", 0.1667f)
            "cdots", "dotsb", "dotsi" -> return dots("cdotp", 0.1667f)
            "asterisk" -> return glyph("ast")
            // M533：官方表里只有短箭头名，模型常写长箭头/常用别名 → 映射到短箭头（否则原样显示 `\Longrightarrow`）
            // 用 Unicode 文本节点兜底：不依赖符号表里是否有长箭头名（之前用 glyph() 返回 null 导致整条公式只剩前缀）
            "Longrightarrow", "longrightarrow", "implies" -> return MTextRun("⟹")
            "longleftarrow" -> return MTextRun("⟸")
            "longleftrightarrow", "iff" -> return MTextRun("⟺")
        }

        val sym = MathSymbols.table[name] ?: return MTextRun("\\$name")
        return when (sym.kind) {
            Kind.OP -> MGlyph(sym.font, sym.code, Kind.OP, limits = name !in INTEGRALS)
            Kind.ACC -> {
                // 单独的 \hat 之类：作用到下一组
                accentOf(sym, under = false, body = parseArg())
            }
            else -> MGlyph(sym.font, sym.code, sym.kind)
        }
    }

    private fun accentOf(name: String, under: Boolean, body: List<MNode>): MNode {
        val sym = MathSymbols.table[name] ?: return MRow(body)
        return accentOf(sym, under, body)
    }

    private fun accentOf(sym: MathSymbols.Sym, under: Boolean, body: List<MNode>): MNode =
        MAccent(MGlyph(sym.font, sym.code, sym.kind), body, under)

    /** `\text{…}`：原样取内容（保留空格），不吃 `$`。 */
    private fun readRawGroup(): String {
        skipSpaces()
        if (eof() || peek() != '{') {
            if (eof()) return ""
            return src[pos++].toString()
        }
        pos++
        val sb = StringBuilder()
        var depth = 0
        while (!eof()) {
            val c = src[pos++]
            when {
                c == '{' -> {
                    depth++
                    sb.append(c)
                }
                c == '}' && depth > 0 -> {
                    depth--
                    sb.append(c)
                }
                c == '}' -> return sb.toString()
                c == '\\' && !eof() -> {
                    // \text 里允许 \, 之类：直接吃掉命令名
                    val inner = readCommand()
                    when (inner) {
                        " " -> sb.append(' ')
                        "%" -> sb.append('%')
                        "{" -> sb.append('{')
                        "}" -> sb.append('}')
                        "_" -> sb.append('_')
                        "&" -> sb.append('&')
                        "\\" -> sb.append('\n')
                        else -> Unit
                    }
                }
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    /** `\left( … \right)` */
    private fun parseLeft(): MNode? {
        val left = readDelimiter()
        val body = parseList(terminator = null)
        skipSpaces()
        var right: MGlyph? = null
        if (!eof() && peek() == '\\') {
            val save = pos
            if (readCommand() == "right") right = readDelimiter() else pos = save
        }
        return MDelimited(left, right, body)
    }

    /** 读一个定界符 token（普通字符或 `\{` / `\langle` 之类）。 */
    private fun readDelimiter(): MGlyph? {
        skipSpaces()
        if (eof()) return null
        val c = peek()
        if (c == '.' ) {
            pos++
            return null
        }
        if (c == '\\') {
            val name = readCommand()
            when (name) {
                "{", "lbrace" -> return glyph("lbrace")
                "}", "rbrace" -> return glyph("rbrace")
                "|", "Vert" -> return glyph("Vert")
                "vert" -> return glyph("vert")
                "langle" -> return glyph("langle")
                "rangle" -> return glyph("rangle")
                "lfloor" -> return glyph("lfloor")
                "rfloor" -> return glyph("rfloor")
                "lceil" -> return glyph("lceil")
                "rceil" -> return glyph("rceil")
                "lbrack" -> return glyph("lbrack")
                "rbrack" -> return glyph("rbrack")
                "lsqbrack" -> return glyph("lsqbrack")
                "rsqbrack" -> return glyph("rsqbrack")
                else -> MathSymbols.table[name]?.let { return MGlyph(it.font, it.code, it.kind) }
            }
            return null
        }
        pos++
        return when (c) {
            '(' -> glyph("lbrack")
            ')' -> glyph("rbrack")
            '[' -> glyph("lsqbrack")
            ']' -> glyph("rsqbrack")
            '|' -> glyph("vert")
            '/' -> MathSymbols.forChar('/')?.let { MGlyph(it.font, it.code, it.kind) }
            '<' -> glyph("lt")
            '>' -> glyph("gt")
            else -> MathSymbols.forChar(c)?.let { MGlyph(it.font, it.code, it.kind) }
        }
    }

    private fun glyph(name: String): MGlyph? = MathSymbols.table[name]?.let { MGlyph(it.font, it.code, it.kind) }

    /** 把节点包成「叠加斜杠」的否定形式；能识别单个字形节点。 */
    private fun negate(node: MNode?): MNode {
        val inner = when (node) {
            null -> return MRow(emptyList())
            is MRow -> node.items.singleOrNull() ?: node
            else -> node
        }
        return MNegated(inner)
    }

    private fun namedAtom(nodes: List<MNode>): MNode? = nodes.singleOrNull()

    /** 省略号：官方 `\ldots` = 三个 `\ldotp`，`\cdots` = 三个 `\cdotp`。 */
    private fun dots(symbol: String, gap: Float): MNode {
        val item = glyph(symbol) ?: MGlyph(MathFont.RM, '.'.code, Kind.PUNCT)
        return MRow(listOf(item, MSpace(gap), item, MSpace(gap), item))
    }

    // ---------------------------------------------------------------- 环境

    private fun parseEnvironment(env: String): MNode? {
        // 圆括号/方括号直接用 cmr10 的字符（符号表里只有 lbrace/langle 这些名字）
        val (left, right) = when (env) {
            "pmatrix" -> glyph("lbrack") to glyph("rbrack")
            "bmatrix" -> glyph("lsqbrack") to glyph("rsqbrack")
            "Bmatrix" -> glyph("lbrace") to glyph("rbrace")
            "vmatrix" -> glyph("vert") to glyph("vert")
            "Vmatrix" -> glyph("Vert") to glyph("Vert")
            "cases" -> glyph("lbrace") to null
            else -> null to null
        }
        val rows = mutableListOf<List<List<MNode>>>()
        var cells = mutableListOf<List<MNode>>()
        while (true) {
            val cell = parseList(terminator = '}')
            cells += cell
            skipSpaces()
            if (eof()) break
            when {
                peek() == '&' -> {
                    pos++
                }
                peek() == '\\' -> {
                    val save = pos
                    val cmd = readCommand()
                    when (cmd) {
                        "\\", "cr" -> {
                            rows += cells
                            cells = mutableListOf()
                        }
                        "end" -> {
                            readRawGroup()
                            rows += cells
                            return MMatrix(rows.filter { row -> row.any { it.isNotEmpty() } }, left, right)
                        }
                        else -> pos = save
                    }
                }
                else -> {
                    // 容错：丢掉一个字符继续
                    pos++
                }
            }
        }
        rows += cells
        return MMatrix(rows.filter { row -> row.any { it.isNotEmpty() } }, left, right)
    }
}
