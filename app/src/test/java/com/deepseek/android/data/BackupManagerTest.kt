package com.deepseek.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * M647：备份包的 zip 读写与 meta 校验（纯 JVM，不依赖 Android）。
 *
 * Android 侧的 `export/restore` 需要 Context，无法在 JVM 单测里跑；
 * 但"备份包能不能正确写出/读回/识别格式"这层是能钉住的，而它正是最容易出错的地方
 * （zip 条目名、meta 版本、坏包处理）。
 */
class BackupManagerTest {

    @Test
    fun `zip round trip keeps entries and bytes`() {
        val entries = linkedMapOf(
            "meta.json" to """{"format":1}""".toByteArray(),
            "files/sessions.json" to "[{\"id\":\"a\"}]".toByteArray(),
            "prefs/dsgoog_tone.xml" to "<map/>".toByteArray(),
        )
        val out = ByteArrayOutputStream()
        BackupManager.writeZip(out, entries)

        val back = BackupManager.readZip(ByteArrayInputStream(out.toByteArray()))
        assertEquals(entries.keys, back.keys)
        entries.forEach { (k, v) -> assertTrue("内容应一致：$k", v.contentEquals(back.getValue(k))) }
    }

    @Test
    fun `peekMeta reads format and includes`() {
        val meta = """{"format":1,"app":"DeepSeek","includes":["会话历史","预设"]}"""
        val out = ByteArrayOutputStream()
        BackupManager.writeZip(out, linkedMapOf(BackupManager.META to meta.toByteArray()))

        val parsed = BackupManager.peekMeta(ByteArrayInputStream(out.toByteArray()))
        assertNotNull(parsed)
        assertEquals(1, parsed!!.optInt("format"))
        assertEquals(2, parsed.optJSONArray("includes")!!.length())
    }

    @Test
    fun `peekMeta returns null for a non backup zip`() {
        val out = ByteArrayOutputStream()
        BackupManager.writeZip(out, linkedMapOf("random.txt" to "x".toByteArray()))
        assertEquals(null, BackupManager.peekMeta(ByteArrayInputStream(out.toByteArray())))
    }

    @Test
    fun `readZip ignores directory entries`() {
        val out = ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry("dir/"))
            zip.closeEntry()
            zip.putNextEntry(java.util.zip.ZipEntry("dir/a.txt"))
            zip.write("hi".toByteArray())
            zip.closeEntry()
        }
        val back = BackupManager.readZip(ByteArrayInputStream(out.toByteArray()))
        assertEquals(setOf("dir/a.txt"), back.keys)
    }

    @Test
    fun `selection labels reflect the checkboxes`() {
        val sel = BackupManager.Selection(sessions = true, presets = false, settings = false, mcp = false)
        assertEquals(listOf("会话历史"), sel.labels())

        val all = BackupManager.Selection(
            sessions = true, presets = true, settings = true, mcp = true, providers = true, attachments = true,
        )
        assertEquals(6, all.labels().size)
        assertTrue(all.labels().contains("API 供应商与密钥 / 平台登录"))
    }

    @Test
    fun `empty selection is reported as empty`() {
        val none = BackupManager.Selection(
            sessions = false, presets = false, settings = false, mcp = false, providers = false, attachments = false,
        )
        assertTrue(none.isEmpty())
    }
}
