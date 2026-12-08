package com.deepseek.android.core.backend.official

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M542：官方通道缺 `.catch` 导致网络异常直接崩 App（真机 dropbox 里 5 条 `data_app_crash`：
 * `UnknownHostException` / `SocketException`，栈顶 `AnthropicMessagesBackend$chat$1.invokeSuspend`）。
 *
 * 这里钉住「异常 → 给用户看的一句话」的翻译；真正的 `catch` 在 flow 上（要 OkHttp/Android，不上单测）。
 */
class NetworkFailureTextTest {

    @Test
    fun unknownHostExplainsNetworkProblem() {
        val msg = networkFailureText(java.net.UnknownHostException("Unable to resolve host \"api.deepseek.com\""))
        assertTrue("要说明网络/域名问题，实际：$msg", msg.contains("网络连接失败"))
        assertTrue(msg.contains("重试"))
    }

    @Test
    fun ioErrorsKeepTheClassSimpleName() {
        val msg = networkFailureText(java.net.SocketException("Software caused connection abort"))
        assertTrue(msg.contains("网络中断"))
        assertTrue(msg.contains("SocketException"))
    }

    @Test
    fun otherThrowablesKeepMessage() {
        val msg = networkFailureText(IllegalStateException("boom"))
        assertEquals("请求失败（IllegalStateException）：boom", msg)
    }
}
