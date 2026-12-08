package com.deepseek.android

import com.deepseek.android.ui.chat.CodeHighlight
import com.deepseek.android.ui.theme.DarkDsColors
import com.deepseek.android.ui.theme.LightDsColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** M133：代码高亮词法单测（颜色对齐官方浅色/深色采样）。 */
class CodeHighlightTest {

    private fun colorAt(text: CharSequence, index: Int, colors: androidx.compose.ui.text.AnnotatedString) =
        colors.spanStyles.filter { index in it.start until it.end }.map { it.item.color }

    @Test
    fun pythonKeywordAndBuiltinColored() {
        val code = "def quicksort(a):\n    return len(a) // 2"
        val styled = CodeHighlight.highlight(code, "python", LightDsColors)
        val defIdx = code.indexOf("def")
        val retIdx = code.indexOf("return")
        val lenIdx = code.indexOf("len")
        assertTrue("def 应有关键字色", styled.spanStyles.any { defIdx in it.start until it.end })
        assertTrue("return 应有关键字色", styled.spanStyles.any { retIdx in it.start until it.end })
        assertTrue("len 应有内置色", styled.spanStyles.any { lenIdx in it.start until it.end })
        val defColor = styled.spanStyles.first { defIdx in it.start until it.end }.item.color
        assertEquals(LightDsColors.codeKeyword, defColor)
        val lenColor = styled.spanStyles.first { lenIdx in it.start until it.end }.item.color
        assertEquals(LightDsColors.codeBuiltin, lenColor)
    }

    @Test
    fun darkUsesOneDarkColors() {
        val code = "if a == 1: pass"
        val styled = CodeHighlight.highlight(code, "python", DarkDsColors)
        val ifIdx = code.indexOf("if")
        val color = styled.spanStyles.first { ifIdx in it.start until it.end }.item.color
        assertEquals(DarkDsColors.codeKeyword, color)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFC678DD), color)
    }

    @Test
    fun stringsAndCommentsBlockKeywords() {
        val code = "# def not keyword\ns = 'def also not'"
        val styled = CodeHighlight.highlight(code, "python", LightDsColors)
        val idx = code.indexOf("def")
        val color = styled.spanStyles.first { idx in it.start until it.end }.item.color
        assertEquals(LightDsColors.codeComment, color)
        val sIdx = code.indexOf("def also")
        assertEquals(LightDsColors.codeString, styled.spanStyles.first { sIdx in it.start until it.end }.item.color)
    }
}
