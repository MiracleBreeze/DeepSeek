package com.deepseek.android.core.backend.openai

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * M473：拉取 OpenAI 兼容接口的模型列表（`GET {baseUrl}/models`）。
 *
 * 真实世界兼容：
 * - 用户填的 baseUrl 可能带 `/v1` 也可能不带 → 两个候选地址都试；
 * - 有的中转不实现 `/models`（404）或 key 错（401）→ 返回可读错误，UI 提示手填模型名。
 */
object ModelListApi {

    sealed interface Result {
        data class Ok(val models: List<String>) : Result
        data class Error(val message: String) : Result
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** 候选地址：先直接拼 `/models`，再试补 `/v1`（或去掉多余的 `/v1`）。 */
    fun candidateUrls(baseUrl: String): List<String> {
        val base = baseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        out += "$base/models"
        if (!base.endsWith("/v1")) out += "$base/v1/models"
        if (base.endsWith("/v1")) out += base.removeSuffix("/v1") + "/models"
        return out.toList()
    }

    fun parseModels(body: String): List<String> = runCatching {
        val data = JSONObject(body).optJSONArray("data") ?: JSONArray()
        (0 until data.length())
            .mapNotNull { data.optJSONObject(it)?.optString("id")?.takeIf(String::isNotBlank) }
            .distinct()
    }.getOrDefault(emptyList())

    fun fetch(baseUrl: String, apiKey: String): Result {
        val urls = candidateUrls(baseUrl)
        if (urls.isEmpty()) return Result.Error("Base URL 为空")
        var lastError = "无法连接"
        for (url in urls) {
            val r = runCatching {
                client.newCall(
                    Request.Builder()
                        .url(url)
                        .header("authorization", "Bearer ${apiKey.trim()}")
                        .header("accept", "application/json")
                        .get()
                        .build(),
                ).execute().use { resp ->
                    when {
                        resp.code == 401 -> Result.Error("认证失败（401）：检查 API Key")
                        resp.code == 404 -> Result.Error("接口不存在（404）：检查 Base URL")
                        !resp.isSuccessful -> Result.Error("HTTP ${resp.code}")
                        else -> {
                            val models = parseModels(resp.body?.string().orEmpty())
                            if (models.isEmpty()) Result.Error("返回里没有模型列表") else Result.Ok(models)
                        }
                    }
                }
            }.getOrElse { Result.Error(it.message ?: "网络错误") }
            if (r is Result.Ok) return r
            lastError = (r as Result.Error).message
        }
        return Result.Error(lastError)
    }
}
