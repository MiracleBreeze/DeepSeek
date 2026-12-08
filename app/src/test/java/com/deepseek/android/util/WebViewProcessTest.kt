package com.deepseek.android.util

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * M683：多进程 WebView 的数据目录后缀。
 *
 * 登录/充值页在 `:web` 进程，聊天页的 Mermaid 和应用内网页在主进程；
 * 两个进程必须拿到**不同**的后缀，否则后建 WebView 的那个进程直接崩
 * （Using WebView from more than one process at once with the same data directory is not supported）。
 */
class WebViewProcessTest {

    @Test
    fun `web process gets its own suffix`() {
        assertEquals("web", WebViewProcess.suffixFor("com.deepseek.android:web"))
    }

    @Test
    fun `main process gets the main suffix`() {
        assertEquals("main", WebViewProcess.suffixFor("com.deepseek.android"))
    }

    @Test
    fun `unknown or empty process names fall back to main`() {
        assertEquals("main", WebViewProcess.suffixFor(""))
        assertEquals("main", WebViewProcess.suffixFor("com.deepseek.android:sandbox"))
    }

    @Test
    fun `other web-ish suffixes do not collide`() {
        // 只有精确的 ":web" 才算 web 进程，避免以后加别的子进程时撞后缀
        assertEquals("main", WebViewProcess.suffixFor("com.deepseek.android:webview2"))
    }
}
