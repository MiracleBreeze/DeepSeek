package com.deepseek.android.ui.chat

import com.deepseek.android.core.model.Attachment
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * M458：等待态三态规则（对齐官方  + `AppChatFile.isImage`）。
 *
 * 分支顺序是关键：**任意非图片附件优先于图片**（官方 `files.any { !it.isImage }` 先判），
 * 所以「图片 + PDF」混挂必须是 `ReadingFiles`（正在阅读），不是 `ParsingImages`。
 */
class WaitStatusTest {

    private fun file(name: String, mime: String) =
        Attachment(uri = "file:///tmp/$name", name = name, size = 10, mime = mime)

    @Test
    fun `no attachment shows dots`() {
        assertEquals(MessageStatus.Dots, waitStatusFor(emptyList()))
    }

    @Test
    fun `single image parses images`() {
        assertEquals(
            MessageStatus.ParsingImages,
            waitStatusFor(listOf(file("a.jpg", "image/jpeg"))),
        )
    }

    @Test
    fun `several images still parse images`() {
        assertEquals(
            MessageStatus.ParsingImages,
            waitStatusFor(
                listOf(
                    file("a.jpg", "image/jpeg"),
                    file("b.png", "image/png"),
                    file("c.webp", "image/webp"),
                ),
            ),
        )
    }

    @Test
    fun `pdf reads files`() {
        assertEquals(
            MessageStatus.ReadingFiles,
            waitStatusFor(listOf(file("report.pdf", "application/pdf"))),
        )
    }

    @Test
    fun `word reads files`() {
        assertEquals(
            MessageStatus.ReadingFiles,
            waitStatusFor(
                listOf(file("spec.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")),
            ),
        )
    }

    @Test
    fun `text file counts as a file to read`() {
        // 官方只看 isImage，不看是否文本（文本类在我们这边内联，但仍是附件）
        assertEquals(
            MessageStatus.ReadingFiles,
            waitStatusFor(listOf(file("Main.kt", "text/x-kotlin"))),
        )
    }

    @Test
    fun `image plus document reads files - document wins`() {
        assertEquals(
            MessageStatus.ReadingFiles,
            waitStatusFor(
                listOf(
                    file("a.jpg", "image/jpeg"),
                    file("report.pdf", "application/pdf"),
                ),
            ),
        )
    }

    @Test
    fun `document plus image in the other order still reads files`() {
        assertEquals(
            MessageStatus.ReadingFiles,
            waitStatusFor(
                listOf(
                    file("report.pdf", "application/pdf"),
                    file("a.jpg", "image/jpeg"),
                ),
            ),
        )
    }
}
