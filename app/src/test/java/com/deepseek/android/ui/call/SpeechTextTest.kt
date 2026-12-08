package com.deepseek.android.ui.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTextTest {

    @Test
    fun `strips markdown emphasis and code`() {
        assertEquals("把大象放进冰箱需要三步。", SpeechText.forTts("把大象放进冰箱需要**三步**。"))
        assertEquals("打开门", SpeechText.forTts("`打开门`"))
    }

    @Test
    fun `strips list markers and headings`() {
        assertEquals("打开冰箱门 把大象放进去", SpeechText.forTts("- 打开冰箱门\n- 把大象放进去"))
        assertEquals("步骤", SpeechText.forTts("## 步骤"))
        assertEquals("引用", SpeechText.forTts("> 引用"))
    }

    @Test
    fun `strips emoji but keeps text`() {
        val out = SpeechText.forTts("✅ 能做的：读取文字（OCR）")
        assertFalse(out.contains("✅"))
        assertTrue(out.contains("能做的"))
    }

    @Test
    fun `keeps normal punctuation`() {
        assertEquals("你好，今天天气不错。", SpeechText.forTts("你好，今天天气不错。"))
    }

    @Test
    fun `links keep their label`() {
        assertEquals("看这个", SpeechText.forTts("看[这个](https://example.com)"))
    }
}
