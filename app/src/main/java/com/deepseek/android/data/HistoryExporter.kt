package com.deepseek.android.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * M419：按官方 `export_format_version: 3` 导出聊天记录，目标是**能被官方 公开说明 直接导入**
 * （也就等于能被我们自己的 [HistoryImporter] 再导回来，做 round-trip 自证）。
 *
 * 归档顺序与官方一致：`manifest.json` → `chat_sessions/{id}.json` → `chat_session_index.json`
 * → `chat_sessions/{id}_files/{fileId}_{name}`（图片原件）。
 *
 * 我们是线性会话，所以消息树直接按 1..n 串成链：`parent_id = 上一条`，`current_message_id = 最后一条`。
 * 错误/拒答类回复（status 不是 FINISHED）按官方约定写成 `TEMPLATE_RESPONSE`（官方导出本来就不保留结构化错误信息）。
 */
object HistoryExporter {

    const val FORMAT_VERSION = 3

    data class Counts(val sessions: Int, val messages: Int, val images: Int)

    /** 官方 ZIP 里不带文件头的图片/附件读取器：返回 null 表示原件拿不到（导出只留元数据）。 */
    fun interface BlobLoader {
        fun load(uri: String): ByteArray?
    }

    fun write(sessions: List<StoredSession>, out: OutputStream, blobs: BlobLoader): Counts {
        val pendingImages = mutableListOf<Triple<String, String, ByteArray>>() // exportPath, name, bytes
        var messageCount = 0

        ZipOutputStream(out).use { zip ->
            put(zip, "manifest.json", """{"export_format_version":$FORMAT_VERSION}""")

            val indexEntries = mutableListOf<kotlinx.serialization.json.JsonObject>()
            for (session in sessions) {
                if (session.messages.isEmpty()) continue
                val messagesJson = buildJsonArray {
                    session.messages.forEachIndexed { i, message ->
                        val id = i + 1
                        messageCount++
                        add(
                            buildJsonObject {
                                put("id", id)
                                put("parent_id", if (i == 0) null else i)
                                put("role", if (message.role == "user") "USER" else "ASSISTANT")
                                put("status", message.status)
                                put("thinking_enabled", message.thinking.isNotBlank())
                                put("search_enabled", message.searches.isNotEmpty())
                                put("accumulated_token_usage", 0)
                                put("inserted_at", iso(message.insertedAt ?: session.updatedAt))
                                putJsonArray("fragments") {
                                    if (message.role == "user") {
                                        add(buildJsonObject { put("type", "REQUEST"); put("content", message.text) })
                                        if (message.attachments.isNotEmpty()) {
                                            add(filesFragment(session, message, pendingImages, blobs))
                                        }
                                    } else {
                                        if (message.thinking.isNotBlank()) {
                                            add(
                                                buildJsonObject {
                                                    put("type", "THINK")
                                                    put("content", message.thinking)
                                                    put("elapsed_secs", message.elapsed)
                                                },
                                            )
                                        }
                                        for (search in message.searches) {
                                            add(
                                                buildJsonObject {
                                                    put("type", "TOOL_SEARCH")
                                                    put("status", search.status ?: "FINISHED")
                                                    // M506：导出也带上 kind（官方导出里有这个字段）
                                                    if (search.kind != null) put("kind", search.kind)
                                                    putJsonArray("queries") { search.queries.forEach { add(JsonPrimitive(it)) } }
                                                    putJsonArray("results") {
                                                        search.results.forEach { r ->
                                                            add(
                                                                buildJsonObject {
                                                                    put("url", r.url)
                                                                    put("title", r.title)
                                                                    put("snippet", r.snippet)
                                                                    put("site_name", r.siteName)
                                                                    put("site_icon", r.siteIcon)
                                                                    put("published_at", null)
                                                                },
                                                            )
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                        for (open in message.openedLinks) {
                                            add(
                                                buildJsonObject {
                                                    put("type", "TOOL_OPEN")
                                                    put("status", open.status ?: "FINISHED")
                                                    put("url", open.url)
                                                    put("title", open.title)
                                                    put("published_at", null)
                                                },
                                            )
                                        }
                                        if (message.readLinks.isNotEmpty()) {
                                            add(
                                                buildJsonObject {
                                                    put("type", "READ_LINK")
                                                    putJsonArray("results") {
                                                        message.readLinks.forEach { link ->
                                                            add(
                                                                buildJsonObject {
                                                                    put("url", link.url)
                                                                    put("title", link.title)
                                                                    put("signature", link.signature)
                                                                },
                                                            )
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                        val asTemplate = message.status != "FINISHED"
                                        if (message.text.isNotBlank()) {
                                            add(
                                                buildJsonObject {
                                                    put("type", if (asTemplate) "TEMPLATE_RESPONSE" else "RESPONSE")
                                                    put("content", message.text)
                                                },
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    }
                }

                val sessionJson = buildJsonObject {
                    put("id", session.id)
                    put("title", session.title)
                    put("pinned", session.pinned)
                    put("current_message_id", session.messages.size)
                    put("inserted_at", iso(session.updatedAt))
                    put("updated_at", iso(session.updatedAt))
                    put("messages", messagesJson)
                }
                put(zip, "chat_sessions/${session.id}.json", Json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), sessionJson))
                indexEntries += buildJsonObject {
                    put("id", session.id)
                    put("title", session.title)
                    put("pinned", session.pinned)
                    put("message_count", session.messages.size)
                    put("inserted_at", iso(session.updatedAt))
                    put("updated_at", iso(session.updatedAt))
                }
            }

            put(
                zip,
                "chat_session_index.json",
                Json.encodeToString(kotlinx.serialization.json.JsonArray.serializer(), kotlinx.serialization.json.JsonArray(indexEntries)),
            )

            // 图片原件放在最后（官方顺序）
            for ((exportPath, _, bytes) in pendingImages) {
                zip.putNextEntry(ZipEntry(exportPath))
                zip.write(bytes)
                zip.closeEntry()
            }
        }

        return Counts(
            sessions = sessions.count { it.messages.isNotEmpty() },
            messages = messageCount,
            images = pendingImages.size,
        )
    }

    private fun filesFragment(
        session: StoredSession,
        message: StoredMessage,
        pending: MutableList<Triple<String, String, ByteArray>>,
        blobs: BlobLoader,
    ) = buildJsonObject {
        put("type", "FILE")
        putJsonArray("files") {
            message.attachments.forEach { attachment ->
                val bytes = if (attachment.isImage) blobs.load(attachment.uri) else null
                val fileId = UUID.randomUUID().toString().replace("-", "")
                val exportPath = bytes?.let { "chat_sessions/${session.id}_files/${fileId}_${safeName(attachment.name)}" }
                if (bytes != null && exportPath != null) {
                    pending += Triple(exportPath, attachment.name, bytes)
                }
                add(
                    buildJsonObject {
                        put("id", fileId)
                        put("file_name", attachment.name)
                        put("file_size", attachment.size)
                        put("token_usage", null)
                        put("inserted_at", iso(System.currentTimeMillis()))
                        put("export_path", exportPath)
                        put("is_image", attachment.isImage)
                        put("width", null)
                        put("height", null)
                    },
                )
            }
        }
    }

    private fun safeName(name: String): String = name.replace(Regex("[^A-Za-z0-9._\\-\\u4e00-\\u9fff]"), "_").ifBlank { "file" }

    private fun put(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    fun iso(ms: Long): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date(ms))
}
