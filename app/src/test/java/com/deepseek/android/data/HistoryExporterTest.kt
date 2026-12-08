package com.deepseek.android.data

import com.deepseek.android.core.model.Attachment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

/**
 * M419：导出 → 再导入（round-trip）。
 *
 * 这条测试同时守住两件事：
 * 1) 我们产出的 zip 至少能被**我们自己的导入器**完整读回来（字段不丢）；
 * 2) 格式是我们理解的服务端（如果哪天字段写错，导入器那边会报错或丢字段）。
 * 真正"官方 公开说明 能读"要等用户拿真实包/浏览器验一次。
 */
class HistoryExporterTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /**
     * M506：搜索步骤的  必须能往返 —— 深度搜索重开会话/导入导出后仍显示「已搜索到 N 个网页」，
     * 不会被当成普通搜索退回「已阅读」。
     */
    @Test
    fun exportThenImportKeepsSearchKind() {
        val session = StoredSession(
            id = "s2",
            title = "kind 往返",
            updatedAt = 1794364403000L,
            messages = mutableListOf(
                StoredMessage(role = "user", text = "今天有什么科技新闻", insertedAt = 1L),
                StoredMessage(
                    role = "assistant",
                    text = "答",
                    insertedAt = 2L,
                    searches = listOf(
                        StoredSearch(
                            queries = listOf("科技新闻"),
                            status = "FINISHED",
                            kind = "deep_search",
                            results = listOf(StoredSearchResult(url = "https://a.com", title = "A", snippet = "s")),
                        ),
                    ),
                ),
            ),
        )
        val out = java.io.File(tmp.root, "kind.zip")
        val bytes = ByteArrayOutputStream().also { stream ->
            HistoryExporter.write(listOf(session), stream) { null }
        }.toByteArray()
        val outcome = HistoryImporter.read(tmp.newFile("kind.zip").apply { writeBytes(bytes) }, tmp.newFolder("kind"), emptySet())
        val search = outcome.newSessions.single().messages.last().searches.firstOrNull()
        assertEquals("deep_search", search?.kind)
        assertEquals("FINISHED", search?.status)
    }
    @Test
    fun exportThenImportKeepsEverything() {
        val image = tmp.newFile("cat.png").apply { writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)) }
        val session = StoredSession(
            id = "s1",
            title = "往返测试",
            updatedAt = 1794364403000L,
            thinking = true,
            pinned = true,
            messages = mutableListOf(
                StoredMessage(
                    role = "user",
                    text = "看图并搜一下",
                    insertedAt = 1794364403270L,
                    attachments = listOf(
                        Attachment(uri = image.toURI().toString(), name = "cat.png", size = 4, mime = "image/png"),
                    ),
                ),
                StoredMessage(
                    role = "assistant",
                    text = "这是答案",
                    thinking = "先想",
                    elapsed = 1.5,
                    status = "FINISHED",
                    searches = listOf(
                        StoredSearch(
                            queries = listOf("q1"),
                            status = "FINISHED",
                            results = listOf(StoredSearchResult("https://a.test", "标题A", "摘要", "站点A")),
                        ),
                    ),
                    openedLinks = listOf(StoredOpenLink("FINISHED", "https://b.test", "页面B")),
                    readLinks = listOf(StoredReadLink("https://c.test", "链接C", "sigC")),
                ),
                StoredMessage(role = "assistant", text = "被过滤了", status = "CONTENT_FILTER"),
            ),
        )

        val bytes = ByteArrayOutputStream().also { out ->
            HistoryExporter.write(listOf(session), out) { uri ->
                if (uri == image.toURI().toString()) image.readBytes() else null
            }
        }.toByteArray()

        assertTrue("zip 应该有内容", bytes.size > 100)

        val outcome = HistoryImporter.read(tmp.newFile("img.zip").apply { writeBytes(bytes) }, tmp.newFolder("img"), emptySet())
        assertEquals(1, outcome.sessions)
        assertEquals(3, outcome.messages)
        assertEquals(1, outcome.images)

        val s = outcome.newSessions.single()
        assertEquals("往返测试", s.title)
        assertTrue(s.pinned)
        assertEquals(3, s.messages.size)

        val user = s.messages[0]
        assertEquals("看图并搜一下", user.text)
        assertEquals("cat.png", user.attachments.single().name)

        val assistant = s.messages[1]
        assertEquals("先想", assistant.thinking)
        assertEquals(1.5, assistant.elapsed!!, 0.0001)
        assertEquals("这是答案", assistant.text)
        assertEquals(listOf("q1"), assistant.searches.single().queries)
        assertEquals("标题A", assistant.searches.single().results.single().title)
        assertEquals("https://b.test", assistant.openedLinks.single().url)
        assertEquals("sigC", assistant.readLinks.single().signature)

        val filtered = s.messages[2]
        assertEquals("CONTENT_FILTER", filtered.status)
        assertEquals("被过滤了", filtered.text)
    }

    @Test
    fun zipEntriesStayInOfficialOrder() {
        val session = StoredSession(
            id = "s2",
            title = "顺序",
            messages = mutableListOf(StoredMessage(role = "user", text = "hi")),
        )
        val bytes = ByteArrayOutputStream().also { out -> HistoryExporter.write(listOf(session), out) { null } }.toByteArray()
        val names = mutableListOf<String>()
        java.util.zip.ZipInputStream(bytes.inputStream()).use { zin ->
            var e = zin.nextEntry
            while (e != null) {
                names += e.name
                e = zin.nextEntry
            }
        }
        assertEquals("manifest.json", names.first())
        assertEquals("chat_session_index.json", names.last())
        assertTrue(names.contains("chat_sessions/s2.json"))
    }
}
