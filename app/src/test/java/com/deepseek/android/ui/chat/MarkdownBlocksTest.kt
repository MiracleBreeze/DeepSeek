package com.deepseek.android.ui.chat

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownBlocksTest {

    @Test
    fun fenceBecomesCodeBlockWithLanguage() {
        val blocks = splitBlocks("看代码：\n```python\nprint(1)\n```\n结束")
        assertEquals(3, blocks.size)
        assertTrue((blocks[0] as Block.Prose).text.startsWith("看代码："))
        val code = blocks[1] as Block.Code
        assertEquals("python", code.language)
        assertEquals("print(1)\n", code.code)
        assertTrue((blocks[2] as Block.Prose).text.contains("结束"))
    }

    @Test
    fun fenceWithoutLanguageHasBlankLanguage() {
        val blocks = splitBlocks("```\na\n```")
        assertEquals(1, blocks.size)
        assertEquals("", (blocks[0] as Block.Code).language)
    }

    @Test
    fun unclosedFenceStaysProse() {
        val blocks = splitBlocks("```\na\n")
        assertTrue(blocks.all { it is Block.Prose })
        assertTrue((blocks.single() as Block.Prose).text.contains("```"))
    }

    @Test
    fun consecutiveQuoteLinesMergeAndStripMarker() {
        val blocks = splitBlocks("前\n> 第一行\n> 第二行\n后")
        assertEquals(3, blocks.size)
        val quote = blocks[1] as Block.Quote
        assertEquals(listOf("第一行", "第二行"), quote.lines)
    }

    @Test
    fun blankQuoteLineIsKeptInsideBlock() {
        val blocks = splitBlocks("> a\n>\n> b")
        val quote = blocks.single() as Block.Quote
        assertEquals(listOf("a", "", "b"), quote.lines)
    }

    @Test
    fun blankLineEndsQuote() {
        val blocks = splitBlocks("> a\n\n普通段落")
        assertEquals(2, blocks.size)
        assertEquals(listOf("a"), (blocks[0] as Block.Quote).lines)
        assertTrue((blocks[1] as Block.Prose).text.contains("普通段落"))
    }

    @Test
    fun nestedQuoteDegradesToSingleLevel() {
        val blocks = splitBlocks(">> 深层引用")
        val quote = blocks.single() as Block.Quote
        assertEquals(listOf("深层引用"), quote.lines)
    }

    @Test
    fun tableInsideProseStillDetected() {
        val blocks = splitBlocks("| a | b |\n|---|---|\n| 1 | 2 |")
        assertEquals(1, blocks.size)
        assertEquals(2, (blocks.single() as Block.Table).rows.size)
    }

    @Test
    fun tableWithoutOuterPipesIsDetected() {
        val blocks = splitBlocks("特性 | 说明\n--- | ---\n函数定义 | 带 docstring 的 Python 函数")
        assertEquals(1, blocks.size)
        val table = blocks.single() as Block.Table
        assertEquals(2, table.rows.size)
        assertEquals(listOf("特性", "说明"), table.rows[0])
        assertEquals(listOf("函数定义", "带 docstring 的 Python 函数"), table.rows[1])
    }

    @Test
    fun tableSeparatorNeedsThreeDashesPerColumn() {
        val blocks = splitBlocks("a | b\n-- | ---\n1 | 2")
        assertTrue(blocks.all { it is Block.Prose })
    }

    @Test
    fun tableEscapedPipeStaysInCell() {
        val blocks = splitBlocks("a | b\n--- | ---\n1 \\| 2 | 3")
        val table = blocks.single() as Block.Table
        assertEquals(listOf("1 | 2", "3"), table.rows[1])
    }

    @Test
    fun tableAlignmentMarkersAccepted() {
        val blocks = splitBlocks("a | b\n:--- | ---:\n1 | 2")
        assertEquals(2, (blocks.single() as Block.Table).rows.size)
    }

    @Test
    fun quoteDoesNotEatFollowingTable() {
        val blocks = splitBlocks("> 引用\n| a |\n|---|\n| 1 |")
        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is Block.Quote)
        assertTrue(blocks[1] is Block.Table)
    }

    @Test
    fun codeCopyTextEqualsRawContent() {
        val blocks = splitBlocks("```kotlin\nval a = 1\n\nval b = 2\n```")
        // 复制走原始内容（含行尾换行），UI 侧才 trimEnd
        assertEquals("val a = 1\n\nval b = 2\n", (blocks.single() as Block.Code).code)
    }

    @Test
    fun inlineCodeUsesMonospaceAndGivenBackground() {
        val bg = Color(0xFFEDEDED)
        val s = inline("看 `x` 和 `y`", Color(0xFF191B23), inlineCodeBg = bg)
        assertEquals("看 x 和 y", s.text)
        assertEquals(2, s.spanStyles.count { it.item.fontFamily == FontFamily.Monospace })
        assertTrue(s.spanStyles.all { it.item.background == bg })
    }

    @Test
    fun linkUsesGivenLinkColor() {
        val link = Color(0xFF6799FE)
        val s = inline("见 [官网](https://www.deepseek.com)", Color(0xFFE1E2EC), linkColor = link)
        assertTrue(s.spanStyles.any { it.item.color == link })
    }
}
