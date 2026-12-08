package com.deepseek.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * M417：导入官方导出包（`export_format_version: 3`）的解析测试。
 * 用**内存里现造的 zip** 跑，不依赖真实导出包；真实包的字段缺省/图片原件等，
 * 等用户给了样本再补一轮。
 */
class HistoryImporterTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((name, bytes) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(bytes)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun manifest(v: Int) = "{\"export_format_version\":$v}".toByteArray()

    private fun session(
        id: String,
        currentId: Int,
        messages: String,
        title: String? = "标题",
        pinned: Boolean = false,
    ) = """
        {"id":"$id","title":${title?.let { "\"$it\"" } ?: "null"},"pinned":$pinned,
         "current_message_id":$currentId,
         "inserted_at":"2026-11-11T02:33:23Z","updated_at":"2026-11-11T02:34:00.5Z",
         "messages":[$messages]}
    """.trimIndent().toByteArray()

    private fun user(id: Int, parent: Int?, text: String) = """
        {"id":$id,"parent_id":${parent ?: "null"},"role":"USER","status":"FINISHED",
         "thinking_enabled":false,"search_enabled":false,"accumulated_token_usage":0,
         "inserted_at":"2026-11-11T02:33:23Z",
         "fragments":[{"type":"REQUEST","content":"$text"}]}
    """.trimIndent()

    private fun assistant(id: Int, parent: Int, text: String, think: String? = null) = """
        {"id":$id,"parent_id":$parent,"role":"ASSISTANT","status":"FINISHED",
         "thinking_enabled":${think != null},"search_enabled":false,"accumulated_token_usage":0,
         "inserted_at":"2026-11-11T02:33:30Z",
         "fragments":[${if (think != null) """{"type":"THINK","content":"$think","elapsed_secs":1.5},""" else ""}
                      {"type":"RESPONSE","content":"$text"}]}
    """.trimIndent()

    @Test
    fun followsCurrentBranchAndKeepsThinking() {
        // 1 → 2（当前）/ 3（另一条分支，不应导入）
        val messages = listOf(user(1, null, "问"), assistant(2, 1, "答", "想"), assistant(3, 1, "被丢弃"))
            .joinToString(",")
        val bytes = zip(
            "manifest.json" to manifest(3),
            "chat_sessions/s1.json" to session("s1", 2, messages),
        )
        val outcome = HistoryImporter.read(tmp.newFile("img.zip").apply { writeBytes(bytes) }, tmp.newFolder("img"), emptySet())
        assertEquals(1, outcome.sessions)
        assertEquals(2, outcome.messages)
        val s = outcome.newSessions.single()
        assertEquals("s1", s.id)
        assertEquals("标题", s.title)
        assertEquals("问", s.messages[0].text)
        assertEquals("答", s.messages[1].text)
        assertEquals("想", s.messages[1].thinking)
        assertEquals(1.5, s.messages[1].elapsed!!, 0.0001)
        assertTrue(s.thinking)
    }

    @Test
    fun imageAttachmentIsWrittenAndLinked() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0, 0, 0, 0)
        val userMsg = """
            {"id":1,"parent_id":null,"role":"USER","status":"FINISHED","thinking_enabled":false,
             "search_enabled":false,"accumulated_token_usage":0,"inserted_at":"2026-11-11T02:33:23Z",
             "fragments":[{"type":"REQUEST","content":"看图"},
               {"type":"FILE","files":[{"id":"f1","file_name":"cat.png","file_size":8,
                 "token_usage":null,"inserted_at":"2026-11-11T02:33:23Z",
                 "export_path":"chat_sessions/s2_files/f1_cat.png","is_image":true,
                 "width":8,"height":8}]}]}
        """.trimIndent()
        val bytes = zip(
            "manifest.json" to manifest(3),
            "chat_sessions/s2.json" to session("s2", 2, listOf(userMsg, assistant(2, 1, "看到")).joinToString(",")),
            "chat_sessions/s2_files/f1_cat.png" to png,
        )
        val dir = tmp.newFolder("img2")
        val outcome = HistoryImporter.read(tmp.newFile("s2.zip").apply { writeBytes(bytes) }, dir, emptySet())
        assertEquals(1, outcome.images)
        val att = outcome.newSessions.single().messages[0].attachments.single()
        assertEquals("cat.png", att.name)
        assertTrue("uri 要指向落盘文件: ${att.uri}", att.uri.startsWith("file:"))
        val file = java.io.File(java.net.URI(att.uri))
        assertTrue(file.exists())
        assertEquals(8L, file.length())
    }

    @Test
    fun skipsExistingSessions() {
        val bytes = zip(
            "manifest.json" to manifest(3),
            "chat_sessions/s1.json" to session("s1", 1, user(1, null, "旧")),
            "chat_sessions/s2.json" to session("s2", 1, user(1, null, "新")),
        )
        val outcome = HistoryImporter.read(tmp.newFile("img3.zip").apply { writeBytes(bytes) }, tmp.newFolder("img3"), setOf("s1"))
        assertEquals(1, outcome.sessions)
        assertEquals(1, outcome.skipped)
        assertEquals("s2", outcome.newSessions.single().id)
    }

    @Test(expected = HistoryImporter.ImportException::class)
    fun rejectsWrongVersion() {
        val bytes = zip("manifest.json" to manifest(2))
        HistoryImporter.read(tmp.newFile("img4.zip").apply { writeBytes(bytes) }, tmp.newFolder("img4"), emptySet())
    }

    @Test(expected = HistoryImporter.ImportException::class)
    fun rejectsMissingManifest() {
        val bytes = zip("chat_sessions/s1.json" to session("s1", 1, user(1, null, "x")))
        HistoryImporter.read(tmp.newFile("img5.zip").apply { writeBytes(bytes) }, tmp.newFolder("img5"), emptySet())
    }

    @Test
    fun parsesOfficialTimestamps() {
        assertEquals(1794364403270L, HistoryImporter.isoToMillis("2026-11-11T02:33:23.270Z"))
        assertEquals(1794364403000L, HistoryImporter.isoToMillis("2026-11-11T02:33:23Z"))
        assertNotNull(HistoryImporter.isoToMillis("2026-11-11T02:33:23.5Z"))
    }

    @Test
    fun mapsSearchOpenReadLinkAndStatus() {
        val searchMsg = """
            {"id":2,"parent_id":1,"role":"ASSISTANT","status":"FINISHED","thinking_enabled":false,
             "search_enabled":true,"accumulated_token_usage":0,"inserted_at":"2026-11-11T02:33:30Z",
             "fragments":[
               {"type":"TOOL_SEARCH","queries":["deepseek"],"status":"FINISHED",
                "results":[{"url":"https://x.test","title":"标题","snippet":"片段",
                            "published_at":null,"site_name":"站点"}]},
               {"type":"TOOL_OPEN","status":"FINISHED","url":"https://y.test","title":"页面","published_at":null},
               {"type":"READ_LINK","results":[{"url":"https://z.test","title":"链接","signature":"sig"}]},
               {"type":"RESPONSE","content":"答"}]}
        """.trimIndent()
        val bytes = zip(
            "manifest.json" to manifest(3),
            "chat_sessions/s3.json" to session("s3", 2, listOf(user(1, null, "问"), searchMsg).joinToString(",")),
        )
        val msg = HistoryImporter.read(tmp.newFile("img6.zip").apply { writeBytes(bytes) }, tmp.newFolder("img6"), emptySet())
            .newSessions.single().messages[1]
        assertEquals("FINISHED", msg.status)
        assertEquals(1, msg.searches.size)
        assertEquals(listOf("deepseek"), msg.searches[0].queries)
        assertEquals("标题", msg.searches[0].results.single().title)
        assertEquals("站点", msg.searches[0].results.single().siteName)
        assertEquals(1, msg.openedLinks.size)
        assertEquals("https://y.test", msg.openedLinks[0].url)
        assertEquals("sig", msg.readLinks.single().signature)
        assertEquals("答", msg.text)
    }

    @Test
    fun keepsFailedStatusAndTemplateText() {
        val failed = """
            {"id":2,"parent_id":1,"role":"ASSISTANT","status":"CONTENT_FILTER","thinking_enabled":false,
             "search_enabled":false,"accumulated_token_usage":0,"inserted_at":"2026-11-11T02:33:30Z",
             "fragments":[{"type":"TEMPLATE_RESPONSE","content":"这个回答被内容过滤了"}]}
        """.trimIndent()
        val bytes = zip(
            "manifest.json" to manifest(3),
            "chat_sessions/s4.json" to session("s4", 2, listOf(user(1, null, "问"), failed).joinToString(",")),
        )
        val msg = HistoryImporter.read(tmp.newFile("img7.zip").apply { writeBytes(bytes) }, tmp.newFolder("img7"), emptySet())
            .newSessions.single().messages[1]
        assertEquals("CONTENT_FILTER", msg.status)
        assertEquals("这个回答被内容过滤了", msg.text)
    }
}
