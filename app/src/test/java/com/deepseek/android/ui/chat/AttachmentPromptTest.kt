package com.deepseek.android.ui.chat

import com.deepseek.android.core.model.Attachment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** M430：附件拼进请求文本的规则（文本内联 / 二进制只报元信息 / 图片给说明）。 */
class AttachmentPromptTest {

    private fun file(name: String, mime: String, size: Long = 10) =
        Attachment(uri = "file:///tmp/$name", name = name, size = size, mime = mime)

    @Test
    fun `no attachments leaves text untouched`() {
        assertEquals("你好", AttachmentPrompt.build("你好", emptyList()) { null })
    }

    @Test
    fun `text file is inlined`() {
        val out = AttachmentPrompt.build("看看这个", listOf(file("note.txt", "text/plain")), { "预算 42 万" })
        assertTrue(out.contains("【附件：note.txt】"))
        assertTrue(out.contains("预算 42 万"))
        assertTrue(out.trimEnd().endsWith("看看这个"))
    }

    @Test
    fun `binary file reports metadata only`() {
        val out = AttachmentPrompt.build("", listOf(file("report.pdf", "application/pdf", 1024)), { "不应被读到" })
        assertTrue(out.contains("application/pdf"))
        assertTrue(out.contains("内容未内联"))
        assertTrue(!out.contains("不应被读到"))
    }

    @Test
    fun `image is not inlined into the text prompt`() {
        // M431：图片改走 image_url 内容块，提示词里不再出现「不支持图片」之类的说明
        val out = AttachmentPrompt.build("这是什么", listOf(file("a.jpg", "image/jpeg")), { null })
        assertEquals("这是什么", out)
    }

    @Test
    fun `attachment only message still produces a body`() {
        val out = AttachmentPrompt.build("", listOf(file("note.md", "text/markdown")), { "# 标题" })
        assertTrue(out.contains("# 标题"))
        assertTrue(out.isNotBlank())
    }

    @Test
    fun `extension without mime is still treated as text`() {
        val out = AttachmentPrompt.build("", listOf(file("Main.kt", "application/octet-stream")), { "fun main() {}" })
        assertTrue(out.contains("fun main() {}"))
    }
}
