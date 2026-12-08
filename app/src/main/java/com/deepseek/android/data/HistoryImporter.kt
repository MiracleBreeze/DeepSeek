package com.deepseek.android.data

import com.deepseek.android.core.model.Attachment
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * M417：导入官方导出的聊天记录 `deepseek_data-*.zip`（`export_format_version: 3`）。
 *
 * 格式来自官方开源仓库 （`src/services/chat/history/`），
 * 归档结构：
 *
 * ```
 * manifest.json                                  {"export_format_version":3}
 * chat_sessions/{session_id}.json                会话 + 消息树
 * chat_session_index.json                        索引（我们不依赖，跳过）
 * chat_sessions/{session_id}_files/{id}_{name}   图片原件
 * ```
 *
 * 消息是**树**：`parent_id` 串起来，`current_message_id` 决定当前分支 →
 * 沿 parent 回溯到 null 再反转，得到线性列表（官方 公开说明 也是这么做的）。
 *
 * 本轮（L1）映射：提问 / 正文 / 思考（含耗时）/ 图片附件 / 标题 / 置顶 / 时间。
 * **未映射**：搜索步骤、打开网页、读链接、
 * 模板/错误/拒答状态、每条消息的 id 与时间。
 */
object HistoryImporter {

    const val FORMAT_VERSION = 3

    /** 单个条目上限（防止坏包/轰炸包写满磁盘）。 */
    private const val MAX_ENTRY_BYTES = 64L * 1024 * 1024

    class ImportException(message: String) : Exception(message)

    data class Outcome(
        val newSessions: List<StoredSession>,
        val messages: Int,
        val images: Int,
        val skipped: Int,
        val warnings: List<String>,
    ) {
        val sessions: Int get() = newSessions.size

        fun summary(): String = buildString {
            append("导入完成：$sessions 个会话 · $messages 条消息 · $images 张图片")
            if (skipped > 0) append(" · 跳过 $skipped 个已存在会话")
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 读一个导出包。[imageDir] 用来落图片原件；[existingIds] 里的会话按"已存在"跳过
     * （默认保守策略，绝不覆盖、绝不删除）。
     *
     * **必须走 [java.util.zip.ZipFile]（中央目录），不能用 ZipInputStream**：
     * 官方导出的条目是 **STORE（不压缩）+ 数据描述符**，`ZipInputStream` 读到这种条目会抛
     * `ZipException: only DEFLATED entries can have EXT descriptor`（真机上表现为"读到图片区就停了"，
     * 所以 6.7MB 的真实包只进了 1 张图）。ZipFile 读中央目录，STORE/DEFLATE 都能正确处理。
     */
    fun read(archive: File, imageDir: File, existingIds: Set<String>): Outcome {
        var version: Int? = null
        val sessionObjects = mutableListOf<JsonObject>()
        // 兼容两种导出：
        // - 官方新版：manifest.json + chat_sessions/{id}.json
        // - 旧版/扁平：根目录（或任意子目录）直接放 {id}.json，带 messages，无 manifest
        val officialObjects = mutableListOf<JsonObject>()
        val flatObjects = mutableListOf<JsonObject>()
        val imagesOnDisk = mutableMapOf<String, File>()
        val warnings = mutableListOf<String>()
        imageDir.mkdirs()

        java.util.zip.ZipFile(archive).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val name = entry.name.replace('\\', '/')
                val base = name.substringAfterLast('/')
                if (entry.isDirectory) continue
                runCatching {
                    when {
                        base == "manifest.json" -> {
                            val obj = json.parseToJsonElement(
                                zip.getInputStream(entry).use { it.readBytes() }.toString(Charsets.UTF_8),
                            ).jsonObject
                            version = obj["export_format_version"]?.jsonPrimitive?.intOrNull
                        }
                        base == "user.json" || base == "chat_session_index.json" -> Unit
                        name.contains("chat_sessions/") && name.endsWith(".json") -> {
                            val obj = json.parseToJsonElement(
                                zip.getInputStream(entry).use { it.readBytes() }.toString(Charsets.UTF_8),
                            ).jsonObject
                            officialObjects += obj
                        }
                        name.contains("chat_sessions/") && name.contains("_files/") -> {
                            // 单条目上限 64MB：防止恶意/坏包把磁盘写满
                            if (entry.size in 0..MAX_ENTRY_BYTES) {
                                val rel = name.substringAfter("chat_sessions/")
                                val file = File(imageDir, rel)
                                file.parentFile?.mkdirs()
                                zip.getInputStream(entry).use { input ->
                                    file.outputStream().use { out -> input.copyTo(out) }
                                }
                                imagesOnDisk[name] = file
                                // 允许包外多一层目录时，export_path 仍是 chat_sessions/...
                                imagesOnDisk["chat_sessions/$rel"] = file
                            } else {
                                warnings += "图片过大已跳过：$name"
                            }
                        }
                        // 扁平导出：除 user/索引/manifest 外的任意 JSON，只要有 messages 就当作会话
                        name.endsWith(".json", ignoreCase = true) -> {
                            val obj = json.parseToJsonElement(
                                zip.getInputStream(entry).use { it.readBytes() }.toString(Charsets.UTF_8),
                            ).jsonObject
                            if (obj["messages"] != null) flatObjects += obj
                        }
                        else -> Unit
                    }
                }.onFailure { warnings += "$name 读取失败：${it.message}" }
            }
        }

        // 官方 v3 结构仍严格校验：缺 manifest 或版本不符直接报错。
        if (officialObjects.isNotEmpty()) {
            if (version == null) throw ImportException("这个 zip 缺少 manifest.json，不是官方 v$FORMAT_VERSION 导出包")
            if (version != FORMAT_VERSION) {
                throw ImportException("导出格式是 v$version，本 App 只支持 v$FORMAT_VERSION")
            }
        }

        sessionObjects += officialObjects
        sessionObjects += flatObjects
        val distinct = sessionObjects.distinctBy { it.str("id") ?: it.toString() }
        if (distinct.isEmpty()) {
            val detail = if (version != null && version != FORMAT_VERSION) {
                "导出格式是 v$version，本 App 支持 v$FORMAT_VERSION 与旧版扁平格式，但没找到会话 JSON"
            } else {
                "没找到会话 JSON（需要 manifest.json + chat_sessions/，或根目录带 messages 的会话 JSON）"
            }
            throw ImportException("不是可导入的 DeepSeek 历史对话导出包：$detail")
        }

        return importObjects(distinct, imagesOnDisk, existingIds, warnings)
    }

    /**
     * M465：把「官方 session JSON 数组」转成本地会话。导出包（[read]）和官方接口导入共用这一段，
     * 所以两边对 fragment/消息树的处理完全一致。
     */
    internal fun importObjects(
        sessionObjects: List<JsonObject>,
        imagesOnDisk: Map<String, File>,
        existingIds: Set<String>,
        warnings: MutableList<String>,
    ): Outcome {
        val sessions = mutableListOf<StoredSession>()
        var messageCount = 0
        var imageCount = 0
        var skipped = 0

        for (obj in sessionObjects) {
            val sessionId = obj.str("id") ?: continue
            if (sessionId in existingIds) {
                skipped++
                continue
            }
            val messages = obj["messages"]?.jsonArray?.mapNotNull { it as? JsonObject }.orEmpty()
            val chain = linearize(messages, obj["current_message_id"]?.jsonPrimitive?.intOrNull)
            val storedMessages = mutableListOf<StoredMessage>()
            var hasThinking = false
            var hasSearch = false
            for (message in chain) {
                val fragments = message["fragments"]?.jsonArray?.mapNotNull { it as? JsonObject }.orEmpty()
                if (fragments.any { it.str("type") == "THINK" || it.str("type") == "THINKING" }) hasThinking = true
                if (fragments.any { it.str("type") == "TOOL_SEARCH" }) hasSearch = true
                val stored = toStored(message, fragments, sessionId, imagesOnDisk, { imageCount++ }) ?: continue
                storedMessages += stored
            }
            if (storedMessages.isEmpty()) {
                warnings += "空会话已跳过：$sessionId"
                continue
            }
            messageCount += storedMessages.size
            sessions += StoredSession(
                id = sessionId,
                title = obj.str("title")?.takeIf { it.isNotBlank() }
                    ?: storedMessages.firstOrNull { it.role == "user" }?.text?.take(18)
                    ?: "新对话",
                updatedAt = isoToMillis(obj.str("updated_at")) ?: System.currentTimeMillis(),
                thinking = hasThinking,
                search = hasSearch,
                pinned = obj["pinned"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false,
                messages = storedMessages.toMutableList(),
            )
        }

        return Outcome(sessions, messageCount, imageCount, skipped, warnings)
    }

    /**
     * 把消息树线性化：从 `currentMessageId`（缺省取最大 id）沿 parent 回溯到根，再反转。
     * 断链/成环时停下并返回已收集的部分，不抛异常（坏包尽量能救国一部分）。
     */
    private fun linearize(messages: List<JsonObject>, currentMessageId: Int?): List<JsonObject> {
        val byId = LinkedHashMap<Int, JsonObject>()
        for (m in messages) {
            val id = m["id"]?.jsonPrimitive?.intOrNull ?: continue
            byId[id] = m
        }
        if (byId.isEmpty()) return emptyList()
        var cursor = currentMessageId?.takeIf { it in byId } ?: byId.keys.max()
        val chain = ArrayDeque<JsonObject>()
        val seen = HashSet<Int>()
        while (true) {
            if (!seen.add(cursor)) break
            val node = byId[cursor] ?: break
            chain.addFirst(node)
            val parent = node["parent_id"]?.jsonPrimitive?.intOrNull ?: break
            cursor = parent
        }
        return chain.toList()
    }

    private fun toStored(
        message: JsonObject,
        fragments: List<JsonObject>,
        sessionId: String,
        images: Map<String, File>,
        onImage: () -> Unit,
    ): StoredMessage? {
        val role = message.str("role")?.lowercase(Locale.US) ?: return null
        if (role == "user") {
            val text = fragments.filter { it.str("type") == "REQUEST" }
                .joinToString("") { it.str("content").orEmpty() }
            val attachments = fragments.filter { it.str("type") == "FILE" }
                .flatMap { it["files"]?.jsonArray ?: emptyList() }
                .mapNotNull { it as? JsonObject }
                .mapNotNull { file ->
                    val name = file.str("file_name") ?: "文件"
                    val size = file["file_size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                    val exportPath = file.str("export_path")
                    val isImage = file["is_image"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                    if (!isImage) {
                        // 非图片附件官方导出只有元数据，不落盘
                        return@mapNotNull Attachment(uri = "", name = name, size = size, mime = guessMime(name))
                    }
                    val disk = exportPath?.let { images[it] } ?: return@mapNotNull null
                    onImage()
                    Attachment(
                        uri = disk.toURI().toString(),
                        name = name,
                        size = if (size > 0) size else disk.length(),
                        mime = guessMime(name).takeIf { it.startsWith("image/") } ?: "image/*",
                    )
                }
            if (text.isBlank() && attachments.isEmpty()) return null
            return StoredMessage(
                role = "user",
                text = text,
                attachments = attachments,
                status = message.str("status") ?: "FINISHED",
                insertedAt = isoToMillis(message.str("inserted_at")),
            )
        }
        // ASSISTANT
        val think = fragments.filter { it.str("type") == "THINK" || it.str("type") == "THINKING" }
        val thinking = think.joinToString("") { it.str("content").orEmpty() }
        // 一条回复里可能有多段 THINK（边想边搜），官方「用时」是各段之和（实测 1.43+0.44+1.55 → 显示 3 秒）
        val elapsed = think.mapNotNull { it.get("elapsed_secs")?.jsonPrimitive?.content?.toDoubleOrNull() }
            .takeIf { it.isNotEmpty() }?.sum()
        val response = fragments.filter { it.str("type") == "RESPONSE" }
            .joinToString("") { it.str("content").orEmpty() }
        val template = fragments.filter { it.str("type") == "TEMPLATE_RESPONSE" }
            .joinToString("") { it.str("content").orEmpty() }
        val text = response.ifBlank { template }

        // ---- M418（L2）：搜索步骤 / 打开网页 / 读链接 / 回复状态 ----
        val searches = fragments.filter { it.str("type") == "TOOL_SEARCH" }.map { f ->
            StoredSearch(
                // M506：官方导出里带 kind，导入后要保留（深搜文案靠它）
                kind = f.str("kind"),
                queries = f["queries"]?.jsonArray?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty(),
                status = f.str("status"),
                results = f["results"]?.jsonArray?.mapNotNull { it as? JsonObject }?.map { r ->
                    StoredSearchResult(
                        url = r.str("url").orEmpty(),
                        title = r.str("title").orEmpty(),
                        snippet = r.str("snippet").orEmpty(),
                        siteName = r.str("site_name"),
                        siteIcon = r.str("site_icon"),
                    )
                }.orEmpty(),
            )
        }
        val opened = fragments.filter { it.str("type") == "TOOL_OPEN" }.map { f ->
            StoredOpenLink(status = f.str("status"), url = f.str("url"), title = f.str("title"))
        }
        val readLinks = fragments.filter { it.str("type") == "READ_LINK" }
            .flatMap { f -> f["results"]?.jsonArray?.mapNotNull { it as? JsonObject }.orEmpty() }
            .mapNotNull { r ->
                val signature = r.str("signature") ?: return@mapNotNull null
                StoredReadLink(url = r.str("url"), title = r.str("title"), signature = signature)
            }

        if (text.isBlank() && thinking.isBlank() && searches.isEmpty() && opened.isEmpty()) return null
        return StoredMessage(
            role = "assistant",
            text = text,
            thinking = thinking,
            elapsed = elapsed,
            status = message.str("status") ?: "FINISHED",
            insertedAt = isoToMillis(message.str("inserted_at")),
            searches = searches,
            openedLinks = opened,
            readLinks = readLinks,
        )
    }

    private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.content?.takeIf { it != "null" }

    private fun guessMime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "heic" -> "image/heic"
            "pdf" -> "application/pdf"
            "txt", "md" -> "text/plain"
            else -> "application/octet-stream"
        }
    }

    /** 官方时间是 UTC RFC3339（`2026-11-11T02:33:23.270Z`），小数秒可有可无。
     *  M465：官方接口给的是 **epoch 秒**（`1795401243.768`），这里一并支持。 */
    fun isoToMillis(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val s = raw.trim()
        // epoch 秒（可能带小数）
        if (s.matches(Regex("^\\d+(\\.\\d+)?$"))) {
            val sec = s.toDoubleOrNull() ?: return null
            if (sec > 1_000_000_000) return (sec * 1000).toLong()
        }
        return runCatching {
            val (base, frac) = s.split('.', limit = 2).let { parts ->
                parts[0] to parts.getOrNull(1)
            }
            val clean = base.removeSuffix("Z")
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val millis = fmt.parse(clean)?.time ?: return null
            val fraction = frac?.removeSuffix("Z")?.takeWhile { it.isDigit() }.orEmpty()
            val fracMs = when (fraction.length) {
                0 -> 0L
                1 -> fraction.toLong() * 100
                2 -> fraction.toLong() * 10
                else -> fraction.take(3).toLong()
            }
            millis + fracMs
        }.getOrNull()
    }
}
