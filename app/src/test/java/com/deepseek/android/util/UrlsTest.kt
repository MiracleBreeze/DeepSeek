package com.deepseek.android.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M681：链接白名单。聊天正文 / 服务端引用 / 导入的历史归档都不是可信输入，
 * 只有 http(s) 才允许进 WebView 或交给系统打开（对齐上游 chat-demo v0.1.2 的 `isWebUrl`）。
 */
class UrlsTest {

    @Test
    fun `http and https pass`() {
        assertTrue(Urls.isWebUrl("https://api.deepseek.com/v1"))
        assertTrue(Urls.isWebUrl("http://example.com"))
        assertTrue(Urls.isWebUrl("  https://example.com/a?b=c#d  "))
        assertTrue(Urls.isWebUrl("HTTPS://EXAMPLE.COM"))
    }

    @Test
    fun `dangerous schemes are blocked`() {
        assertFalse(Urls.isWebUrl("javascript:alert(1)"))
        assertFalse(Urls.isWebUrl("JavaScript:alert(1)"))
        assertFalse(Urls.isWebUrl("file:///data/data/com.deepseek.android/shared_prefs/x.xml"))
        assertFalse(Urls.isWebUrl("content://com.android.providers.media/documents/1"))
        assertFalse(Urls.isWebUrl("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(Urls.isWebUrl("data:text/html,<script>alert(1)</script>"))
        assertFalse(Urls.isWebUrl("chrome://settings"))
        assertFalse(Urls.isWebUrl("about:blank"))
    }

    @Test
    fun `blank and garbage are blocked`() {
        assertFalse(Urls.isWebUrl(null))
        assertFalse(Urls.isWebUrl(""))
        assertFalse(Urls.isWebUrl("   "))
        assertFalse(Urls.isWebUrl("not a url"))
        assertFalse(Urls.isWebUrl("example.com"))
        assertFalse(Urls.isWebUrl("://missing-scheme"))
    }

    @Test
    fun `scheme without target is blocked`() {
        assertFalse(Urls.isWebUrl("https:"))
        assertFalse(Urls.isWebUrl("http:"))
    }

    @Test
    fun `chinese host and unicode path still pass`() {
        // 不解析 URL 就是为了这种：正常链接不能因为中文/空格被判死
        assertTrue(Urls.isWebUrl("https://例子.测试/路径/文章?id=1"))
        assertTrue(Urls.isWebUrl("https://example.com/搜索 结果"))
    }
}
