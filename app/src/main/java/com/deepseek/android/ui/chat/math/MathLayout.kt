package com.deepseek.android.ui.chat.math

import android.graphics.Canvas
import com.deepseek.android.ui.chat.math.MathSymbols.Kind
import kotlin.math.max
import kotlin.math.min

/** 画一条公式的一个动作（都是相对公式盒子左缘与基线的坐标）。 */
internal sealed interface MOp {
    /** y 轴向下：baseline 为相对基线的偏移（负数在基线上方）。 */
    class Glyph(
        val font: MathFont?,
        val text: String,
        val size: Float,
        val x: Float,
        val baseline: Float,
        val scaleX: Float = 1f,
        val scaleY: Float = 1f,
    ) : MOp

    class Rule(val x: Float, val top: Float, val width: Float, val height: Float) : MOp
}

/** 排好的公式盒子：[ascent] 在基线上方，[descent] 在下方。 */
internal class MBox(
    val width: Float,
    val ascent: Float,
    val descent: Float,
    val ops: List<MOp>,
) {
    fun draw(draw: DrawContext, originX: Float, baselineY: Float, color: Int) {
        for (op in ops) {
            when (op) {
                is MOp.Glyph -> draw.glyph(op, originX, baselineY, color)
                is MOp.Rule -> draw.rule(op, originX, baselineY, color)
            }
        }
    }

    companion object {
        val EMPTY = MBox(0f, 0f, 0f, emptyList())

        fun of(width: Float, ascent: Float, descent: Float, ops: List<MOp>) =
            MBox(width, ascent, descent, ops)

        /** 把若干带偏移的子盒子合成一个盒子。 */
        fun composite(children: List<Pair<MBox, Float>>): MBox {
            if (children.isEmpty()) return EMPTY
            var width = 0f
            var ascent = 0f
            var descent = 0f
            val ops = ArrayList<MOp>()
            for ((box, dy) in children) {
                width = max(width, box.width)
                ascent = max(ascent, box.ascent - dy)
                descent = max(descent, box.descent + dy)
                for (op in box.ops) {
                    ops += when (op) {
                        is MOp.Glyph -> MOp.Glyph(
                            op.font, op.text, op.size, op.x, op.baseline + dy, op.scaleX, op.scaleY,
                        )
                        is MOp.Rule -> MOp.Rule(op.x, op.top + dy, op.width, op.height)
                    }
                }
            }
            return MBox(width, ascent, descent, ops)
        }
    }
}

/** 渲染回调：由 Compose 层实现（真机走 Canvas，单测走记录器）。 */
internal interface DrawContext {
    fun glyph(op: MOp.Glyph, originX: Float, baselineY: Float, color: Int)
    fun rule(op: MOp.Rule, originX: Float, baselineY: Float, color: Int)
}

/**
 * M494：TeX 子集排版。
 *
 * 规则参照 TeX 的经典算法（间距表/上下标提升量/分式与根号几何），
 * 单位一律用 em×字号，所以任何字号下比例一致。
 */
internal class MathLayout(
    private val metrics: MathMetrics,
    /** 基准字号（px），DISPLAY/TEXT 用它，上标用它的 0.7 倍… */
    private val baseSize: Float,
) {

    fun layout(node: MNode, style: MathStyleKind = MathStyleKind.TEXT): MBox = when (node) {
        is MRow -> layoutList(node.items, style)
        is MGlyph -> layoutGlyph(node, style)
        is MTextRun -> layoutText(node, style)
        is MOpName -> layoutOpName(node, style)
        is MNegated -> layoutNegated(node, style)
        is MOverline -> layoutOverline(node, style)
        is MSpace -> MBox(max(0f, node.em * size(style)), 0f, 0f, emptyList())
        is MFrac -> layoutFrac(node, style)
        is MSqrt -> layoutSqrt(node, style)
        is MScripts -> layoutScripts(node, style)
        is MDelimited -> layoutDelimited(node, style)
        is MAccent -> layoutAccent(node, style)
        is MMatrix -> layoutMatrix(node, style)
        else -> MBox.EMPTY
    }

    private fun size(style: MathStyleKind) = baseSize * style.scale

    private fun em(style: MathStyleKind) = size(style)

    private companion object {
        /**
         * TeXbook 第 18 章的原子间距表（单位：0 无、1 thin/3mu、2 medium/4mu、3 thick/5mu）。
         * 行是左原子、列是右原子，顺序同 [order]：ORD OP BIN REL OPEN CLOSE PUNCT INNER。
         */
        val TABLE = intArrayOf(
            0, 1, 2, 3, 0, 0, 0, 1,
            1, 1, 0, 3, 0, 0, 0, 1,
            2, 2, 0, 0, 2, 0, 0, 2,
            3, 3, 0, 0, 3, 0, 0, 3,
            0, 0, 0, 0, 0, 0, 0, 0,
            0, 1, 2, 3, 0, 0, 0, 1,
            1, 1, 0, 1, 1, 1, 1, 1,
            1, 1, 2, 3, 1, 0, 1, 1,
        )
    }

    // ---------------------------------------------------------------- 基本

    private fun layoutGlyph(glyph: MGlyph, style: MathStyleKind): MBox {
        val size = size(style)
        val text = String(Character.toChars(glyph.code))
        val advance = metrics.advance(glyph.font, glyph.code, size)
        var ascent = metrics.ascent(glyph.font, glyph.code, size)
        var descent = metrics.descent(glyph.font, glyph.code, size)
        var baseline = 0f
        if (glyph.kind == Kind.OP) {
            // 大算符（∑ ∫ ∏）的**中心**要落在数学轴上（轴在基线上方 axis 处）
            baseline = -metrics.axis(size) + (ascent - descent) / 2f
            ascent = max(0f, ascent - baseline)
            descent = max(0f, descent + baseline)
        }
        return MBox(advance, ascent, descent, listOf(MOp.Glyph(glyph.font, text, size, 0f, baseline)))
    }

    private fun layoutText(run: MTextRun, style: MathStyleKind): MBox {
        val size = size(style)
        if (run.text.isEmpty()) return MBox.EMPTY
        val advance = metrics.textAdvance(run.text, size)
        val (ascent, descent) = metrics.textInk(run.text, size)
        return MBox(advance, ascent, descent, listOf(MOp.Glyph(null, run.text, size, 0f, 0f)))
    }

    /** 行内序列：按 TeX 的原子类别插间距。 */
    fun layoutList(nodes: List<MNode>, style: MathStyleKind): MBox {
        if (nodes.isEmpty()) return MBox.EMPTY
        val ops = ArrayList<MOp>()
        var x = 0f
        var ascent = 0f
        var descent = 0f
        var previousKind: Kind? = null
        for (node in nodes) {
            if (node is MSpace) {
                x += node.em * em(style)
                continue
            }
            val kind = kindOf(node)
            val gap = spacing(previousKind, kind, style) * em(style) / 18f
            if (gap != 0f) x += gap
            val box = layout(node, style)
            for (op in box.ops) {
                ops += when (op) {
                    is MOp.Glyph -> MOp.Glyph(op.font, op.text, op.size, op.x + x, op.baseline, op.scaleX, op.scaleY)
                    is MOp.Rule -> MOp.Rule(op.x + x, op.top, op.width, op.height)
                }
            }
            ascent = max(ascent, box.ascent)
            descent = max(descent, box.descent)
            x += box.width
            previousKind = if (kind == Kind.OP) Kind.ORD else kind
        }
        return MBox(x, ascent, descent, ops)
    }

    private fun kindOf(node: MNode): Kind = when (node) {
        is MGlyph -> node.kind
        is MOpName -> Kind.OP
        is MNegated -> Kind.REL
        is MScripts -> node.base.firstOrNull()?.let { kindOf(it) } ?: Kind.ORD
        is MTextRun -> Kind.ORD
        else -> Kind.ORD
    }

    /** TeXbook 第 18 章间距表：0 无、1 thin(3mu)、2 medium(4mu)、3 thick(5mu)。 */
    private fun spacing(left: Kind?, right: Kind, style: MathStyleKind): Int {
        if (left == null) return 0
        val script = style == MathStyleKind.SCRIPT || style == MathStyleKind.SCRIPTSCRIPT
        val l = order(left)
        val r = order(right)
        var v = TABLE[l * 8 + r]
        // 上/下标（脚本样式）里，Punct 与 Bin/Rel 的间距归零
        if (script && (left == Kind.PUNCT || right == Kind.PUNCT)) v = 0
        // 二元算符在行首/紧跟开括号时不按二元处理
        if (right == Kind.BIN && (left == Kind.OPEN || left == Kind.BIN || left == Kind.REL || left == Kind.PUNCT)) v = 0
        if (left == Kind.BIN && right == Kind.CLOSE) v = 0
        return when (v) {
            1 -> 3
            2 -> 4
            3 -> 5
            else -> 0
        }
    }

    private fun order(kind: Kind): Int = when (kind) {
        Kind.ORD -> 0
        Kind.OP -> 1
        Kind.BIN -> 2
        Kind.REL -> 3
        Kind.OPEN -> 4
        Kind.CLOSE -> 5
        Kind.PUNCT -> 6
        Kind.ACC -> 0
    }

    // ---------------------------------------------------------------- 分式

    private fun layoutFrac(frac: MFrac, style: MathStyleKind): MBox {
        val partStyle = style.fracPart
        val num = layoutList(frac.num, partStyle)
        val den = layoutList(frac.den, partStyle)
        val size = em(style)
        val rule = metrics.rule(size)
        val axis = metrics.axis(size)
        val gap = if (style == MathStyleKind.DISPLAY) 0.16f * size else 0.1f * size
        val padding = 0.12f * size
        val width = max(num.width, den.width) + padding * 2f

        val numY: Float
        val denY: Float
        if (frac.bar) {
            numY = -(axis + rule / 2f + gap + num.descent)
            denY = -axis + rule / 2f + gap + den.ascent
        } else {
            // \binom：没有横线，两层紧凑堆叠
            numY = -(gap + num.descent)
            denY = gap + den.ascent
        }
        val ops = ArrayList<MOp>()
        for (op in num.ops) ops += shift(op, (width - num.width) / 2f, numY)
        for (op in den.ops) ops += shift(op, (width - den.width) / 2f, denY)
        if (frac.bar) {
            ops += MOp.Rule(0f, -axis - rule / 2f, width, rule)
        }
        val ascent = maxOf(-(numY - num.ascent), -(denY - den.ascent), axis + rule / 2f)
        val descent = maxOf(numY + num.descent, denY + den.descent, rule, 0f)
        return MBox(width, ascent, descent, ops)
    }

    // ---------------------------------------------------------------- 根号

    private fun layoutSqrt(sqrt: MSqrt, style: MathStyleKind): MBox {
        val body = layoutList(sqrt.body, style)
        val size = em(style)
        val rule = metrics.rule(size)
        val surd = MathSymbols.table["sqrt"]
        // 根号的「屋顶」比内容高出一个线厚 + 一点空隙
        val roofY = -(body.ascent + rule + 0.08f * size)
        val bottom = body.descent
        val needHeight = -roofY + bottom
        var surdWidth = size * 0.55f
        val ops = ArrayList<MOp>()
        if (surd != null) {
            val glyphAdvance = metrics.advance(surd.font, surd.code, size)
            val glyphAscent = metrics.ascent(surd.font, surd.code, size)
            val glyphDescent = metrics.descent(surd.font, surd.code, size)
            // cmsy10 的根号字形几乎整个挂在基线**下方**（实测 ascent≈2px / descent≈44px @46.75px），
            // 所以缩放要按「墨迹总高」算，基线位置由「墨迹顶 = 屋顶」反推。
            val inkHeight = glyphAscent + glyphDescent
            val scaleY = if (inkHeight > 1f) max(1f, needHeight / inkHeight) else 1f
            surdWidth = glyphAdvance
            ops += MOp.Glyph(
                surd.font,
                String(Character.toChars(surd.code)),
                size,
                0f,
                roofY + glyphAscent * scaleY,
                scaleX = 1f,
                scaleY = scaleY,
            )
        }
        val contentX = surdWidth * 0.96f
        for (op in body.ops) ops += shift(op, contentX, 0f)
        ops += MOp.Rule(contentX - surdWidth * 0.04f, roofY, body.width + surdWidth * 0.06f, rule)
        var ascent = -roofY
        var width = contentX + body.width
        var descent = max(body.descent, 0f)
        sqrt.index?.let { indexNodes ->
            val index = layoutList(indexNodes, MathStyleKind.SCRIPTSCRIPT)
            val indexY = roofY - index.descent - 0.05f * size
            for (op in index.ops) ops += shift(op, 0f, indexY)
            ascent = max(ascent, -(indexY - index.ascent))
            width = max(width, index.width)
        }
        return MBox(width, ascent, descent, ops)
    }

    // ---------------------------------------------------------------- 上下标

    private fun layoutScripts(scripts: MScripts, style: MathStyleKind): MBox {
        val baseNodes = scripts.base
        // 限额算符：∑ ∏ lim 在 display 里上下排；∫ 一直是右侧
        val single = baseNodes.singleOrNull()
        if (single is MGlyph && single.kind == Kind.OP && single.limits && style == MathStyleKind.DISPLAY) {
            return layoutLimits(single, scripts.sub, scripts.sup, style)
        }
        if (single is MOpName && single.limits && style == MathStyleKind.DISPLAY) {
            return layoutLimitsText(single, scripts.sub, scripts.sup, style)
        }
        val base = layoutList(baseNodes, style)
        val size = em(style)
        val scriptStyle = style.script
        val supBox = scripts.sup?.let { layoutList(it, scriptStyle) }
        val subBox = scripts.sub?.let { layoutList(it, scriptStyle) }
        if (supBox == null && subBox == null) return base

        var supShift = 0f
        var subShift = 0f
        if (supBox != null) {
            supShift = max(0.42f * size, base.ascent - 0.28f * size)
        }
        if (subBox != null) {
            subShift = max(0.2f * size, base.descent * 0.55f + 0.12f * size)
        }
        if (supBox != null && subBox != null) {
            val gap = 0.12f * size
            val need = supBox.descent + subBox.ascent + gap - subShift
            if (supShift < need) supShift = need
        }
        val ops = ArrayList<MOp>()
        for (op in base.ops) ops += op
        val scriptX = base.width + 0.02f * size
        if (supBox != null) {
            for (op in supBox.ops) ops += shift(op, scriptX, -supShift)
        }
        if (subBox != null) {
            for (op in subBox.ops) ops += shift(op, scriptX, subShift)
        }
        val width = scriptX + max(supBox?.width ?: 0f, subBox?.width ?: 0f)
        val ascent = max(base.ascent, supBox?.let { supShift + it.ascent } ?: 0f)
        val descent = max(base.descent, subBox?.let { subShift + it.descent } ?: 0f)
        return MBox(width, ascent, descent, ops)
    }

    private fun layoutOpName(node: MOpName, style: MathStyleKind): MBox {
        val size = size(style)
        val advance = metrics.textAdvance(node.text, size)
        val (ascent, descent) = metrics.textInk(node.text, size)
        return MBox(advance, ascent, descent, listOf(MOp.Glyph(null, node.text, size, 0f, 0f)))
    }

    /** `\not=` / `\notin`：在原符号上叠一道关系斜杠（cmsy10 0x36），按符号高度拉伸。 */
    private fun layoutNegated(node: MNegated, style: MathStyleKind): MBox {
        val base = layout(node.base, style)
        val size = size(style)
        val slashCode = 0x36
        val slashAscent = metrics.ascent(MathFont.SY, slashCode, size)
        val slashDescent = metrics.descent(MathFont.SY, slashCode, size)
        val height = base.ascent + base.descent
        val natural = slashAscent + slashDescent
        // 斜杠要真的「划过」符号：太短的符号（=）按 0.62em 兜底，别只盖住框高
        val target = max(height, 0.62f * size)
        val scaleY = if (natural > 1f) (target / natural).coerceIn(0.55f, 2.2f) else 1f
        // 斜杠中心对齐符号中心
        val center = (base.descent - base.ascent) / 2f
        val baseline = center - (slashDescent - slashAscent) / 2f * scaleY
        val slashWidth = metrics.advance(MathFont.SY, slashCode, size)
        val ops = ArrayList<MOp>(base.ops)
        ops += MOp.Glyph(
            MathFont.SY,
            String(Character.toChars(slashCode)),
            size,
            (base.width - slashWidth) / 2f,
            baseline,
            scaleX = 1f,
            scaleY = scaleY,
        )
        return MBox(base.width, base.ascent, base.descent, ops)
    }

    private fun layoutLimits(op: MGlyph, sub: List<MNode>?, sup: List<MNode>?, style: MathStyleKind): MBox {
        val body = layoutGlyph(op, style)
        return layoutLimitsCommon(body, sub, sup, style)
    }

    private fun layoutLimitsText(op: MOpName, sub: List<MNode>?, sup: List<MNode>?, style: MathStyleKind): MBox {
        val body = layoutOpName(op, style)
        return layoutLimitsCommon(body, sub, sup, style)
    }

    private fun layoutLimitsCommon(
        body: MBox,
        sub: List<MNode>?,
        sup: List<MNode>?,
        style: MathStyleKind,
    ): MBox {
        val size = em(style)
        val scriptStyle = style.script
        val supBox = sup?.let { layoutList(it, scriptStyle) }
        val subBox = sub?.let { layoutList(it, scriptStyle) }
        val width = max(body.width, max(supBox?.width ?: 0f, subBox?.width ?: 0f))
        val ops = ArrayList<MOp>()
        val bodyX = (width - body.width) / 2f
        for (op in body.ops) ops += shift(op, bodyX, 0f)
        var ascent = body.ascent
        var descent = body.descent
        if (supBox != null) {
            val supY = -(body.ascent + 0.16f * size + supBox.descent)
            for (op in supBox.ops) ops += shift(op, (width - supBox.width) / 2f, supY)
            ascent = max(ascent, -(supY - supBox.ascent))
        }
        if (subBox != null) {
            val subY = body.descent + 0.18f * size + subBox.ascent
            for (op in subBox.ops) ops += shift(op, (width - subBox.width) / 2f, subY)
            descent = max(descent, subY + subBox.descent)
        }
        return MBox(width, ascent, descent, ops)
    }

    // ---------------------------------------------------------------- 定界符

    private fun layoutDelimited(delimited: MDelimited, style: MathStyleKind): MBox {
        val body = layoutList(delimited.body, style)
        val size = em(style)
        val needTop = body.ascent * 1.02f + 0.05f * size
        val needBottom = body.descent * 1.02f + 0.05f * size
        val ops = ArrayList<MOp>()
        var x = 0f
        var ascent = body.ascent
        var descent = body.descent
        delimited.left?.let { glyph ->
            val (op, w) = stretchedGlyph(glyph, size, needTop, needBottom)
            ops += shift(op, 0f, 0f)
            x = w + 0.04f * size
            ascent = max(ascent, needTop)
            descent = max(descent, needBottom)
        }
        for (op in body.ops) ops += shift(op, x, 0f)
        x += body.width
        delimited.right?.let { glyph ->
            val (op, w) = stretchedGlyph(glyph, size, needTop, needBottom)
            ops += shift(op, x + 0.04f * size, 0f)
            x += 0.04f * size + w
        }
        return MBox(x, ascent, descent, ops)
    }

    /** 把定界符纵向拉伸到覆盖 [top]（上方）/ [bottom]（下方），并让它的**墨迹中心**对齐内容中心。 */
    private fun stretchedGlyph(glyph: MGlyph, size: Float, top: Float, bottom: Float): Pair<MOp, Float> {
        val advance = metrics.advance(glyph.font, glyph.code, size)
        val glyphAscent = metrics.ascent(glyph.font, glyph.code, size)
        val glyphDescent = metrics.descent(glyph.font, glyph.code, size)
        val natural = glyphAscent + glyphDescent
        val needed = top + bottom
        // 内容中心相对基线的偏移（向下为正）
        val contentCenter = (bottom - top) / 2f
        val scaleY = if (natural > 1f && needed > natural * 1.02f) min(needed / natural, 6f) else 1f
        // 缩放是绕基线做的：墨迹中心在基线下方 (descent - ascent)/2 * scale，反推出基线位置
        val baseline = contentCenter - (glyphDescent - glyphAscent) / 2f * scaleY
        return MOp.Glyph(
            glyph.font,
            String(Character.toChars(glyph.code)),
            size,
            0f,
            baseline,
            scaleX = 1f,
            scaleY = scaleY,
        ) to advance
    }

    // ---------------------------------------------------------------- 重音

    private fun layoutAccent(accent: MAccent, style: MathStyleKind): MBox {
        val body = layoutList(accent.body, style)
        val size = em(style)
        val width = max(body.width, metrics.advance(accent.accent.font, accent.accent.code, size))
        val ops = ArrayList<MOp>()
        val bodyX = (width - body.width) / 2f
        for (op in body.ops) ops += shift(op, bodyX, 0f)
        val glyphAdvance = metrics.advance(accent.accent.font, accent.accent.code, size)
        val glyphAscent = metrics.ascent(accent.accent.font, accent.accent.code, size)
        val glyphDescent = metrics.descent(accent.accent.font, accent.accent.code, size)
        if (accent.under) {
            val y = body.descent + 0.06f * size + glyphAscent
            ops += MOp.Glyph(
                accent.accent.font,
                String(Character.toChars(accent.accent.code)),
                size,
                (width - glyphAdvance) / 2f,
                y,
            )
            return MBox(width, body.ascent, max(body.descent, y + glyphDescent), ops)
        }
        val y = -(body.ascent + 0.06f * size) - glyphDescent
        val targetWidth = if (width > glyphAdvance * 1.3f) width else glyphAdvance
        val scaleX = if (glyphAdvance > 1f) max(1f, targetWidth / glyphAdvance) else 1f
        ops += MOp.Glyph(
            accent.accent.font,
            String(Character.toChars(accent.accent.code)),
            size,
            (width - glyphAdvance * scaleX) / 2f,
            y,
            scaleX = scaleX,
        )
        return MBox(width, max(body.ascent, -(y - glyphAscent)), body.descent, ops)
    }

    // ---------------------------------------------------------------- 划线

    private fun layoutOverline(node: MOverline, style: MathStyleKind): MBox {
        val body = layoutList(node.body, style)
        val size = em(style)
        val rule = metrics.rule(size)
        val ops = ArrayList<MOp>(body.ops)
        return if (node.under) {
            val y = body.descent + 0.1f * size
            ops += MOp.Rule(0f, y, body.width, rule)
            MBox(body.width, body.ascent, y + rule, ops)
        } else {
            val y = -(body.ascent + 0.1f * size + rule)
            ops += MOp.Rule(0f, y, body.width, rule)
            MBox(body.width, -y, body.descent, ops)
        }
    }

    // ---------------------------------------------------------------- 矩阵

    private fun layoutMatrix(matrix: MMatrix, style: MathStyleKind): MBox {
        val cellStyle = if (style == MathStyleKind.DISPLAY) MathStyleKind.TEXT else style
        val size = em(style)
        val laid = matrix.rows.map { row -> row.map { layoutList(it, cellStyle) } }
        val columns = laid.maxOfOrNull { it.size } ?: 0
        if (columns == 0) return MBox.EMPTY
        val colWidth = FloatArray(columns)
        for (row in laid) {
            row.forEachIndexed { index, box -> colWidth[index] = max(colWidth[index], box.width) }
        }
        val colGap = 0.7f * size
        val rowGap = 0.42f * size
        val totalWidth = colWidth.sum() + colGap * (columns - 1)
        val ops = ArrayList<MOp>()
        // 每一行相对「第一行基线」的偏移（向下为正）；行距 = 上一行深度 + 行距 + 本行高度
        var baseline = 0f
        var ascent = 0f
        var descent = 0f
        var previousDescent = 0f
        laid.forEachIndexed { rowIndex, row ->
            val rowAscent = row.maxOfOrNull { it.ascent } ?: 0f
            val rowDescent = row.maxOfOrNull { it.descent } ?: 0f
            if (rowIndex > 0) baseline += previousDescent + rowGap + rowAscent
            var x = 0f
            row.forEachIndexed { index, box ->
                val dx = x + (colWidth[index] - box.width) / 2f
                for (op in box.ops) ops += shift(op, dx, baseline)
                x += colWidth[index] + colGap
            }
            ascent = max(ascent, rowAscent - baseline)
            descent = max(descent, baseline + rowDescent)
            previousDescent = rowDescent
        }
        val height = ascent + descent
        val centre = (ascent - descent) / 2f
        // 整块以数学轴为中心
        val axis = metrics.axis(size)
        val dy = -axis - centre
        val centred = ops.map { shift(it, 0f, dy) }
        val boxAscent = height / 2f + axis
        val boxDescent = height / 2f - axis

        val out = ArrayList<MOp>()
        var leftWidth = 0f
        matrix.left?.let { glyph ->
            val (op, w) = stretchedGlyph(glyph, size, boxAscent, boxDescent)
            out += shift(op, 0f, 0f)
            leftWidth = w + 0.05f * size
        }
        for (op in centred) out += shift(op, leftWidth, 0f)
        var width = leftWidth + totalWidth
        matrix.right?.let { glyph ->
            val (op, w) = stretchedGlyph(glyph, size, boxAscent, boxDescent)
            out += shift(op, width + 0.05f * size, 0f)
            width += 0.05f * size + w
        }
        return MBox(width, boxAscent, boxDescent, out)
    }

    // ---------------------------------------------------------------- 工具

    private fun shift(op: MOp, dx: Float, dy: Float): MOp = when (op) {
        is MOp.Glyph -> MOp.Glyph(op.font, op.text, op.size, op.x + dx, op.baseline + dy, op.scaleX, op.scaleY)
        is MOp.Rule -> MOp.Rule(op.x + dx, op.top + dy, op.width, op.height)
    }
}
