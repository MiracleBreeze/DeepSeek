package com.deepseek.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 扁平导出（无 manifest.json，根目录/子目录直接放会话 JSON）的导入测试。
 * 结构对齐用户给的 `ds_output.zip`：user.json + chat_session_index.json + <id>.json。
 */
class HistoryImporterFlatTest {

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

    @Test
    fun importsFlatExportWithoutManifest() {
        val session = """
            {"id":"c6b67466","title":"双马尾的英文表达","pinned":false,"current_message_id":5,
             "inserted_at":"2025-03-22T10:55:19.743Z","updated_at":"2025-03-22T10:59:44.555Z",
             "messages":[
              {"id":1,"parent_id":null,"role":"USER","status":"FINISHED",
               "fragments":[{"type":"REQUEST","content":"双马尾的英文"}]},
              {"id":2,"parent_id":1,"role":"ASSISTANT","status":"FINISHED",
               "fragments":[{"type":"RESPONSE","content":"pigtails"}]},
              {"id":4,"parent_id":2,"role":"USER","status":"FINISHED",
               "fragments":[{"type":"REQUEST","content":"风衣的英文"}]},
              {"id":5,"parent_id":4,"role":"ASSISTANT","status":"FINISHED",
               "fragments":[{"type":"THINKING","content":"先想一下"},
                            {"type":"RESPONSE","content":"trench coat"}]}
             ]}
        """.trimIndent()
        val index = """[{"id":"c6b67466","title":"双马尾的英文表达","pinned":false,"message_count":4}]"""
        val bytes = zip(
            "ds_output/user.json" to "{\"user_id\":\"u\"}".toByteArray(),
            "ds_output/chat_session_index.json" to index.toByteArray(),
            "ds_output/c6b67466.json" to session.toByteArray(),
        )

        val outcome = HistoryImporter.read(
            tmp.newFile("flat.zip").apply { writeBytes(bytes) },
            tmp.newFolder("img"),
            emptySet(),
        )

        assertEquals(1, outcome.sessions)
        assertEquals(4, outcome.messages)
        val s = outcome.newSessions.single()
        assertEquals("c6b67466", s.id)
        assertEquals("双马尾的英文表达", s.title)
        assertEquals("双马尾的英文", s.messages[0].text)
        assertEquals("pigtails", s.messages[1].text)
        assertEquals("先想一下", s.messages[3].thinking)
        assertEquals("trench coat", s.messages[3].text)
        assertTrue(s.thinking)
    }

    @Test
    fun reportsFriendlyErrorForUnknownZip() {
        val bytes = zip("hello.txt" to "hi".toByteArray())
        val error = runCatching {
            HistoryImporter.read(tmp.newFile("bad.zip").apply { writeBytes(bytes) }, tmp.newFolder("img2"), emptySet())
        }.exceptionOrNull()
        assertTrue("应给出可读错误，实际：${error?.message}", error is HistoryImporter.ImportException)
    }
}