package com.deepseek.android.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 分享图是纯文本渲染，Markdown 记号会原样画出来（线上曾出现 `**2026年5月7日**`）。
 * 这里锁住清理规则，避免以后改动解析器时把它带回来。
 */
class ShareImageTextTest {

    @Test
    fun stripsBoldItalicAndInlineCodeMarkers() {
        assertEquals("今天是 2026年5月7日，星期四。", ShareImage.stripMarkdown("今天是 **2026年5月7日**，星期四。"))
        assertEquals("粗体", ShareImage.stripMarkdown("__粗体__"))
        assertEquals("代码", ShareImage.stripMarkdown("`代码`"))
    }

    @Test
    fun stripsLeadingHeadingMarks() {
        assertEquals("标题", ShareImage.stripMarkdown("## 标题"))
        assertEquals("标题", ShareImage.stripMarkdown("# 标题"))
    }

    @Test
    fun stripsLeadingBlockquoteMarks() {
        assertEquals("引用的内容", ShareImage.stripMarkdown("> 引用的内容"))
    }

    @Test
    fun keepsPlainTextUntouched() {
        val plain = "你好呀！很高兴见到你。有什么我可以帮你的吗？"
        assertEquals(plain, ShareImage.stripMarkdown(plain))
    }
}
