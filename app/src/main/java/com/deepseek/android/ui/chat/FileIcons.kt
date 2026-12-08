package com.deepseek.android.ui.chat

import com.deepseek.android.R

/**
 * M433：附件类型图标 —— 官方只有 4 种（pdf / pic / text / xls），
 * doc/docx/ppt/pptx/txt/md/code 全部用 **text 图标**（蓝色文档），不是 PDF 图标。
 */
internal object FileIcons {

    fun iconFor(name: String, mime: String): Int {
        if (mime.startsWith("image/")) return R.drawable.ic_type_pic
        return when (name.substringAfterLast('.', "").lowercase()) {
            "pdf" -> R.drawable.ic_type_pdf
            "xls", "xlsx", "csv" -> R.drawable.ic_type_xls
            "png", "jpg", "jpeg", "webp", "gif", "bmp", "heic" -> R.drawable.ic_type_pic
            else -> R.drawable.ic_type_text
        }
    }

    /** 官方卡片里的文件大小：B / KB / MB，保留一位小数。 */
    fun sizeLabel(bytes: Long): String = when {
        bytes <= 0 -> ""
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(java.util.Locale.US, "%.1fKB", bytes / 1024.0)
        else -> String.format(java.util.Locale.US, "%.2fMB", bytes / 1024.0 / 1024.0)
    }
}
