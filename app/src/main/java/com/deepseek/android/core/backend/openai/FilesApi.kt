package com.deepseek.android.core.backend.openai

import com.deepseek.android.core.model.Attachment
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * M432：官方 Files API（`POST /files`，multipart）。
 *
 * 用途（`purpose`）按官方表格：
 * - 图片 → `user_data`
 * - PDF / Word / PowerPoint → `rich_layout_recognition`（文档图文解析，`user_data` 会 400）
 * - 其余（纯文本、表格、电子书）→ `user_data`
 *
 * 上传成功返回 `file-api-...`，之后在 chat/completions 里用 `{"type":"file","file_id":...}` 引用。
 */
class FilesApi(private val baseUrl: String, private val apiKey: String) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        // 官方：PDF/Word/PPT 上传解析最长 120 秒
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    fun purposeFor(a: Attachment): String = when {
        a.isImage -> USER_DATA
        a.name.substringAfterLast('.', "").lowercase() in LAYOUT_EXTS -> RICH_LAYOUT
        else -> USER_DATA
    }

    /** 上传失败返回 null（调用方自行降级或提示），不抛异常打断发送。 */
    fun upload(file: File, a: Attachment): String? = runCatching {
        val mime = a.mime.ifBlank { guessMime(a.name) }
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            // 官方要求 purpose 必须排在 file 之前
            .addFormDataPart("purpose", purposeFor(a))
            .addFormDataPart("file", a.name, file.asRequestBody(mime.toMediaTypeOrNull()))
            .build()
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/files")
            .header("Authorization", "Bearer $apiKey")
            .post(body)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val text = response.body?.string() ?: return null
            json.parseToJsonElement(text).jsonObject["id"]?.jsonPrimitive?.content
        }
    }.getOrNull()

    private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "pdf" -> "application/pdf"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        else -> "application/octet-stream"
    }

    companion object {
        const val USER_DATA = "user_data"
        const val RICH_LAYOUT = "rich_layout_recognition"
        private val LAYOUT_EXTS = setOf("pdf", "doc", "docx", "ppt", "pptx")
    }
}
