package com.deepseek.android.ui.chat

import com.deepseek.android.core.model.Attachment

/**
 * M430：把附件拼进「发给模型」的文本。
 *
 * 当前后端是 `api.deepseek.com`（OpenAI 兼容、纯文本），所以：
 * - 文本类附件（txt/md/json/csv/代码…）把内容内联成代码块，模型能真的读到；
 * - 其它二进制（PDF/Word/PPT…）只报元信息，不假装能读；
 * - 图片不再拼进文本：M431 起按官方「图像理解」以 image_url 内容块单独发送。
 */
internal object AttachmentPrompt {

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "json", "csv", "log", "kt", "java", "py", "js", "ts", "tsx", "jsx",
        "xml", "yml", "yaml", "html", "css", "c", "cpp", "h", "go", "rs", "sh", "toml", "ini",
    )

    fun isTextLike(a: Attachment): Boolean =
        !a.isImage && (
            a.mime.startsWith("text/") ||
                a.mime in setOf("application/json", "application/xml", "application/javascript") ||
                a.name.substringAfterLast('.', "").lowercase() in TEXT_EXTENSIONS
            )

    /**
     * @param readText 读取文本类附件内容（由调用方负责 IO 与大小上限）；返回 null 表示没读到。
     */
    fun build(text: String, attachments: List<Attachment>, readText: (Attachment) -> String?): String {
        if (attachments.isEmpty()) return text
        val sb = StringBuilder()
        attachments.filter { !it.isImage }.forEach { a ->
            sb.append("【附件：").append(a.name).append("】")
            val inline = if (isTextLike(a)) readText(a) else null
            if (inline != null) {
                sb.append("\n```\n").append(inline).append("\n```\n\n")
            } else {
                sb.append("（").append(a.mime.ifBlank { "未知类型" })
                    .append("，").append(a.size).append(" 字节，内容未内联）\n\n")
            }
        }
        if (text.isNotBlank()) sb.append(text)
        return sb.toString().trim().ifBlank { text }
    }
}
