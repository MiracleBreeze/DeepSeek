package com.deepseek.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M675：检查更新的解析/比较逻辑（纯 JVM，不联网）。
 */
class UpdateCheckerTest {

    private val valid = """
        {
          "versionCode": 10001,
          "versionName": "1.0.1",
          "apkUrl": "https://example.com/deepseek-1.0.1.apk",
          "sha256": "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
          "size": 4031842,
          "notes": "修复若干问题",
          "force": false
        }
    """.trimIndent()

    @Test
    fun parseValidJson() {
        val info = UpdateChecker.parse(valid)!!
        assertEquals(10001, info.versionCode)
        assertEquals("1.0.1", info.versionName)
        assertEquals("https://example.com/deepseek-1.0.1.apk", info.apkUrl)
        assertEquals(4031842L, info.size)
        assertEquals("修复若干问题", info.notes)
        assertFalse(info.force)
    }

    @Test
    fun parseRejectsMissingFields() {
        assertNull(UpdateChecker.parse("""{"versionName":"1.0.1"}"""))       // 缺 versionCode/apkUrl
        assertNull(UpdateChecker.parse("""{"versionCode":10001}"""))          // 缺 name/url
        assertNull(UpdateChecker.parse("""not a json"""))
        assertEquals("", UpdateChecker.parse("{}")?.versionName ?: "")
    }

    @Test
    fun sha256IgnoredWhenNot64Chars() {
        val info = UpdateChecker.parse(
            """{"versionCode":2,"versionName":"1.0.2","apkUrl":"https://x/y.apk","sha256":"abc"}""",
        )!!
        assertNull(info.sha256)
    }

    @Test
    fun newerOnlyWhenVersionCodeGreater() {
        val remote = UpdateChecker.parse(valid)!!
        assertTrue(UpdateChecker.isNewer(10000, remote))
        assertFalse(UpdateChecker.isNewer(10001, remote))
        assertFalse(UpdateChecker.isNewer(10002, remote))
    }

    @Test
    fun forceFlagParsed() {
        val info = UpdateChecker.parse(
            """{"versionCode":10005,"versionName":"1.0.5","apkUrl":"https://x/y.apk","force":true}""",
        )!!
        assertTrue(info.force)
    }
}
