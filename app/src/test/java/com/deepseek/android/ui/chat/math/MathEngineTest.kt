package com.deepseek.android.ui.chat.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M494：公式引擎单测（JVM 侧）。
 *
 * 排版需要的度量用固定比例的假实现，所以断言的是**结构比例**而不是像素：
 * 真机像素对照见 。
 */
class MathEngineTest {

    /** 假度量：每个字形 0.5em 宽、0.7em 高、0.2em 深。 */
    private class FakeMetrics : MathMetrics {
        override fun advance(font: MathFont, code: Int, size: Float) = size * 0.5f
        override fun ascent(font: MathFont, code: Int, size: Float) = size * 0.7f
        override fun descent(font: MathFont, code: Int, size: Float) = size * 0.2f
        override fun textAdvance(text: String, size: Float) = size * 0.5f * text.length
        override fun textInk(text: String, size: Float) = size * 0.7f to size * 0.2f
        override fun xHeight(size: Float) = size * 0.45f
        override fun rule(size: Float) = size * 0.045f
        override fun axis(size: Float) = size * 0.25f
    }

    private fun layout(tex: String, style: MathStyleKind = MathStyleKind.TEXT, size: Float = 100f): MBox =
        layoutFormula(tex, FakeMetrics(), size, style) ?: error("排版失败：$tex")

    // ------------------------------------------------------------ 解析

    @Test
    fun fractionHasTwoLevels() {
        val node = TexParser.parse("\\frac{1}{2}")
        assertTrue(node is MRow)
        val frac = (node as MRow).items.single()
        assertTrue("应为分式", frac is MFrac)
        assertTrue(frac is MFrac && frac.bar)
    }

    @Test
    fun scriptsAttachToPreviousAtom() {
        val node = TexParser.parse("x^2") as MRow
        val scripts = node.items.single()
        assertTrue(scripts is MScripts)
        assertNotNull((scripts as MScripts).sup)
        assertNull(scripts.sub)
    }

    @Test
    fun subThenSuperMerge() {
        val node = TexParser.parse("a_1^2") as MRow
        val scripts = node.items.single() as MScripts
        assertNotNull(scripts.sub)
        assertNotNull(scripts.sup)
    }

    @Test
    fun superThenSubMerge() {
        val node = TexParser.parse("a^2_1") as MRow
        val scripts = node.items.single() as MScripts
        assertNotNull(scripts.sub)
        assertNotNull(scripts.sup)
    }

    @Test
    fun sqrtWithIndex() {
        val node = TexParser.parse("\\sqrt[3]{x}") as MRow
        val sqrt = node.items.single() as MSqrt
        assertNotNull(sqrt.index)
    }

    @Test
    fun leftRightDelimiters() {
        val node = TexParser.parse("\\left(\\frac{a}{b}\\right)") as MRow
        val delimited = node.items.single() as MDelimited
        assertNotNull(delimited.left)
        assertNotNull(delimited.right)
    }

    @Test
    fun matrixEnvironment() {
        val node = TexParser.parse("\\begin{pmatrix}1&2\\\\3&4\\end{pmatrix}") as MRow
        val matrix = node.items.single() as MMatrix
        assertEquals(2, matrix.rows.size)
        assertEquals(2, matrix.rows[0].size)
        assertNotNull("pmatrix 有左右括号", matrix.left)
    }

    @Test
    fun casesEnvironment() {
        val node = TexParser.parse("\\begin{cases}x&x>0\\\\-x&x\\le 0\\end{cases}") as MRow
        val matrix = node.items.single() as MMatrix
        assertEquals(2, matrix.rows.size)
        assertNull("cases 没有右括号", matrix.right)
    }

    @Test
    fun textKeepsNonAscii() {
        val node = TexParser.parse("\\text{其中 }x\\text{ 为正}") as MRow
        val texts = node.items.filterIsInstance<MTextRun>().map { it.text }
        assertTrue(texts.any { it.contains("其中") })
        assertTrue(texts.any { it.contains("为正") })
    }

    @Test
    fun sumInDisplayHasLimits() {
        val node = TexParser.parse("\\sum_{i=1}^{n} i") as MRow
        val scripts = node.items.first() as MScripts
        val base = scripts.base.single() as MGlyph
        assertTrue("∑ 应是带上下限的大算符", base.limits)
        assertEquals(MathSymbols.Kind.OP, base.kind)
    }

    @Test
    fun integralHasNoLimits() {
        val node = TexParser.parse("\\int_0^1 x") as MRow
        val scripts = node.items.first() as MScripts
        val base = scripts.base.single() as MGlyph
        assertTrue("∫ 的上下限在右侧", !base.limits)
    }

    @Test
    fun greekFromOfficialTable() {
        val node = TexParser.parse("\\alpha") as MRow
        val glyph = node.items.single() as MGlyph
        assertEquals(MathFont.MI, glyph.font)
        // 官方 jlm_base.map.xml: alpha -> jlm_cmmi10_unchanged 174
        assertEquals(174, glyph.code)
    }

    @Test
    fun operatorNamesAreUpright() {
        val node = TexParser.parse("\\sin x") as MRow
        val op = node.items.first()
        assertTrue(op is MOpName)
        assertEquals("sin", (op as MOpName).text)
    }

    @Test
    fun unknownCommandFallsBackToText() {
        val node = TexParser.parse("\\notacommand") as MRow
        val text = node.items.single() as MTextRun
        assertTrue(text.text.contains("notacommand"))
    }

    @Test
    fun unbalancedBracesDoNotThrow() {
        assertNotNull(TexParser.parse("\\frac{1}{"))
        assertNotNull(TexParser.parse("\\left( x"))
        assertNotNull(TexParser.parse("x^"))
    }

    @Test
    fun overlineAndUnderline() {
        val over = (TexParser.parse("\\overline{AB}") as MRow).items.single()
        assertTrue(over is MOverline && !over.under)
        val under = (TexParser.parse("\\underline{AB}") as MRow).items.single()
        assertTrue(under is MOverline && under.under)
    }

    @Test
    fun accentsProduceAccentNodes() {
        val node = (TexParser.parse("\\hat{x}") as MRow).items.single()
        assertTrue(node is MAccent)
        assertTrue(!(node as MAccent).under)
    }

    @Test
    fun fontSwitchChangesLetters() {
        val bb = ((TexParser.parse("\\mathbb{R}") as MRow).items.single() as MRow).items.single() as MGlyph
        assertEquals(MathFont.BB, bb.font)
        assertEquals('R'.code, bb.code)
        val bf = ((TexParser.parse("\\mathbf{v}") as MRow).items.single() as MRow).items.single() as MGlyph
        assertEquals(MathFont.BF, bf.font)
    }

    // ------------------------------------------------------------ 排版

    @Test
    fun fractionBoxIsTallerThanItsParts() {
        val frac = layout("\\frac{1}{2}")
        val single = layout("1")
        assertTrue("分式应更高", frac.ascent + frac.descent > single.ascent + single.descent)
        assertTrue("分式应有宽度", frac.width > 0f)
        // 分数线是一条矩形
        assertTrue(frac.ops.any { it is MOp.Rule })
    }

    @Test
    fun superscriptRaisesAscent() {
        val base = layout("x")
        val scripted = layout("x^2")
        assertTrue("上标应让盒子上缘更高", scripted.ascent > base.ascent)
        assertTrue("上标应更宽", scripted.width > base.width)
    }

    @Test
    fun subscriptLowersDescent() {
        val scripted = layout("x_2")
        assertTrue("下标应让盒子下缘更低", scripted.descent > 0f)
    }

    @Test
    fun sqrtHasRadicalAndBar() {
        val sqrt = layout("\\sqrt{x+1}")
        assertTrue(sqrt.ops.count { it is MOp.Rule } >= 1)
        assertTrue(sqrt.ops.any { it is MOp.Glyph })
    }

    @Test
    fun displaySumPutsLimitsAboveAndBelow() {
        val display = layout("\\sum_{i=1}^{n} i", MathStyleKind.DISPLAY)
        val text = layout("\\sum_{i=1}^{n} i", MathStyleKind.TEXT)
        // display 的上下限在上下方 → 更高；text 的在右侧 → 更宽更矮
        assertTrue(display.ascent + display.descent > text.ascent + text.descent)
    }

    @Test
    fun matrixKeepsTwoRowsTall() {
        val matrix = layout("\\begin{pmatrix}1&2\\\\3&4\\end{pmatrix}")
        val single = layout("1")
        assertTrue(matrix.ascent + matrix.descent > 2f * (single.ascent + single.descent))
        assertTrue(matrix.ops.any { it is MOp.Glyph })
    }

    @Test
    fun scriptStyleIsSmaller() {
        val text = layout("x^2", MathStyleKind.TEXT)
        val script = layout("x^2", MathStyleKind.SCRIPT)
        assertTrue("脚本样式整体更小", script.width < text.width)
    }

    @Test
    fun binaryOperatorGetsSpacing() {
        val spaced = layout("a+b")
        val tight = layout("ab")
        assertTrue("二元算符两侧要有间距", spaced.width > tight.width + 50f)
    }

    @Test
    fun delimitersStretchToTallContent() {
        val small = layout("\\left(x\\right)")
        val tall = layout("\\left(\\frac{\\frac{1}{2}}{3}\\right)")
        assertTrue("高内容时括号要变高", tall.ascent + tall.descent > small.ascent + small.descent)
    }

    @Test
    fun emptyInputIsEmptyBox() {
        val box = layoutFormula(" ", FakeMetrics(), 100f, MathStyleKind.TEXT)
        assertNull("空公式应回落原文", box)
    }

    // ------------------------------------------------------------ 定界符扫描

    @Test
    fun inlineDollarMath() {
        val segments = MathScanner.splitInline("设 \$x=1\$ 则成立")
        assertEquals(3, segments.size)
        assertEquals("x=1", (segments[1] as MathSegment.Math).tex)
    }

    @Test
    fun inlineParenMath() {
        val segments = MathScanner.splitInline("其中 \\(a+b\\) 为和")
        assertTrue(segments.any { it is MathSegment.Math && it.tex == "a+b" })
    }

    @Test
    fun currencyIsNotMath() {
        val segments = MathScanner.splitInline("售价 \$5 和 \$10 两种")
        assertTrue("货币符号不该当公式", segments.none { it is MathSegment.Math })
    }

    @Test
    fun codeSpanIsNotMath() {
        val segments = MathScanner.splitInline("命令 `\$HOME` 是变量")
        assertTrue(segments.none { it is MathSegment.Math })
    }

    @Test
    fun displayBlockDoubleDollar() {
        val segments = MathScanner.splitDisplay("前面\n\$\$\nx=1\n\$\$\n后面")
        val math = segments.filterIsInstance<MathSegment.Math>()
        assertEquals(1, math.size)
        assertEquals("x=1", math[0].tex.trim())
    }

    @Test
    fun displayBlockBracket() {
        val segments = MathScanner.splitDisplay("\\[E=mc^2\\]")
        assertEquals("E=mc^2", (segments.single() as MathSegment.Math).tex)
    }

    @Test
    fun displayBlockInsideFenceIsIgnored() {
        val segments = MathScanner.splitDisplay("```\n\$\$x\$\$\n```")
        assertTrue(segments.none { it is MathSegment.Math })
    }
}
