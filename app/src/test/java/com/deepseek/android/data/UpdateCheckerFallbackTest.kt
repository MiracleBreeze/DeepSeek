package com.deepseek.android.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M682：更新检查的**多地址回退**与节流规则。
 *
 * 真机上 `raw.githubusercontent.com` 在国内时通时不通，只打一个地址等于"永远查不到更新"。
 * 这里用注入的假 fetch 验证回退顺序（不开 socket，单测稳定）。
 */
class UpdateCheckerFallbackTest {

    private val sample = UpdateChecker.Info(
        versionCode = 10004,
        versionName = "1.0.4",
        apkUrl = "https://example.com/app.apk",
        sha256 = null,
        size = null,
        notes = "修了点东西",
        force = false,
    )

    @Test
    fun `falls back to the next url when the first one fails`() = runBlocking {
        val calls = mutableListOf<String>()
        val result = UpdateChecker.fetchFrom(listOf("primary", "mirror1", "mirror2")) { url ->
            calls += url
            if (url == "primary") Result.failure(RuntimeException("HTTP 500")) else Result.success(sample)
        }
        assertTrue(result.isSuccess)
        assertEquals(10004, result.getOrThrow().versionCode)
        // 第一个失败后立刻用镜像，且成功后不再往下试
        assertEquals(listOf("primary", "mirror1"), calls)
    }

    @Test
    fun `first success wins even if later urls would be broken`() = runBlocking {
        val calls = mutableListOf<String>()
        val result = UpdateChecker.fetchFrom(listOf("good", "broken")) { url ->
            calls += url
            Result.success(sample)
        }
        assertTrue(result.isSuccess)
        assertEquals(listOf("good"), calls)
    }

    @Test
    fun `returns failure when every url fails`() = runBlocking {
        val result = UpdateChecker.fetchFrom(listOf("a", "b")) { Result.failure(RuntimeException("no network")) }
        assertTrue("全失败要如实返回失败（调用方据此静默）", result.isFailure)
    }

    @Test
    fun `blank urls are skipped and an empty list fails`() = runBlocking {
        val calls = mutableListOf<String>()
        val result = UpdateChecker.fetchFrom(listOf("", "  ", "good")) { url ->
            calls += url
            Result.success(sample)
        }
        assertTrue(result.isSuccess)
        assertEquals(listOf("good"), calls)
        assertTrue(UpdateChecker.fetchFrom(emptyList()).isFailure)
    }

    @Test
    fun `mirror list is ordered primary first and has no blanks`() {
        val urls = SupportLinks.updateUrls()
        assertTrue(urls.isNotEmpty())
        assertEquals(SupportLinks.UPDATE_URL, urls.first())
        assertTrue(urls.none { it.isBlank() })
    }
}
