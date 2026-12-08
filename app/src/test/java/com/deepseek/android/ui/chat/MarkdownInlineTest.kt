package com.deepseek.android.ui.chat

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownInlineTest {
    @Test
    fun linkRendersLabelInBrandBlueAndHidesUrl() {
        val s = inline("见 [DeepSeek](https://www.deepseek.com) 官网", Color(0xFF191B23))
        assertEquals("见 DeepSeek 官网", s.text)
        assertTrue(s.spanStyles.any { it.item.color == Color(0xFF426EFE) })
    }

    @Test
    fun boldAndCodeStillWork() {
        val s = inline("**粗体** 和 `代码`", Color(0xFF191B23))
        assertEquals("粗体 和 代码", s.text)
        assertTrue(s.spanStyles.any { it.item.fontWeight == FontWeight.Bold })
        assertTrue(s.spanStyles.any { it.item.fontFamily == FontFamily.Monospace })
    }
}
