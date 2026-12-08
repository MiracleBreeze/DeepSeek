package com.deepseek.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * M632：原子写的单测。
 *
 * 这几条对应真实事故面：
 * - 覆盖写必须留下 `.bak`（主文件坏了还能回退）；
 * - 写完不能留下半截 `.tmp`；
 * - 主文件缺失/损坏时必须能读回 `.bak`；
 * - 坏文件要被"隔离"改名，而不是被下一次保存直接覆盖。
 */
class AtomicJsonFileTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun file(name: String = "sessions.json"): File =
        File(tmp.root, name)

    @Test
    fun `write then read returns the same text`() {
        val f = file()
        AtomicJsonFile.write(f, """[{"id":"a"}]""")
        assertEquals("""[{"id":"a"}]""", f.readText())
    }

    @Test
    fun `overwrite keeps the previous content in bak`() {
        val f = file()
        AtomicJsonFile.write(f, "v1")
        AtomicJsonFile.write(f, "v2")

        assertEquals("v2", f.readText())
        val bak = AtomicJsonFile.backupFileFor(f)
        assertTrue("备份文件应存在", bak.exists())
        assertEquals("v1", bak.readText())
    }

    @Test
    fun `no tmp file is left behind`() {
        val f = file()
        AtomicJsonFile.write(f, "v1")
        AtomicJsonFile.write(f, "v2")
        assertFalse("不应残留 .tmp", AtomicJsonFile.tmpFileFor(f).exists())
    }

    @Test
    fun `readOrBackup falls back to bak when main file is missing`() {
        val f = file()
        AtomicJsonFile.write(f, "v1")
        AtomicJsonFile.write(f, "v2")
        // 模拟"主文件被删/没写成"
        assertTrue(f.delete())

        val restored = AtomicJsonFile.readOrBackup(f)
        assertNotNull("应能从 .bak 读回", restored)
        assertEquals("v1", restored)
    }

    @Test
    fun `readOrBackup returns null when nothing exists`() {
        assertNull(AtomicJsonFile.readOrBackup(file("nothing.json")))
    }

    @Test
    fun `quarantine renames the corrupt file aside`() {
        val f = file()
        f.writeText("{半截 JSON")
        val moved = AtomicJsonFile.quarantine(f)

        assertNotNull(moved)
        assertTrue("原文件应消失", !f.exists())
        assertTrue("隔离文件应存在", moved!!.exists())
        assertEquals("{半截 JSON", moved.readText())
    }

    @Test
    fun `write creates parent directory when missing`() {
        val nested = File(File(tmp.root, "sub/dir"), "sessions.json")
        AtomicJsonFile.write(nested, "x")
        assertTrue(nested.exists())
        assertEquals("x", nested.readText())
    }
}
