package com.ggchat.android.core.backend.official

import com.ggchat.android.BuildConfig
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * M648：**只保留公开文档里的余额接口**。
 *
 * 之前这里还有 `GET https://chat.deepseek.com/api/v0/users/current`（用 WebView 登录拿到的
 * Bearer token 读账号资料），并且为了通过校验还带上了**伪装成官方客户端的请求头**：
 *
 * ```
 * x-client-platform: android
 * x-client-version: 当前版
 * x-client-bundle-id: com.deepseek.chat   ← 我们的包名是 com.ggchat.android
 * user-agent: DeepSeek/当前版 Android/33
 * ```
 *
 * 这类"非官方客户端冒用官方身份访问站内接口"的行为违反服务条款，且极易被风控判定为
 * 客户端伪造 / 数据抓取（实测该账号已被封禁一年）。**已整体删除**，
 * 同时删掉的还有 `OfficialHistoryImport`（批量拉取会话与全量导出）。
 *
 * 现在只剩：`GET {apiBase}/user/balance` —— 这是公开文档里的接口，用使用者自己的 API Key，
 * 不涉及任何账号凭证。
 */
object OfficialApi {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    data class Balance(
        val available: Boolean,
        val currency: String,
        val total: String,
        val granted: String,
        val toppedUp: String,
    )

    /** 只在 IO 线程调用。失败返回 null（页面显示"读取失败"而不是崩）。 */

    /**
     * M661：给「小白引导」用的 Key 体检。
     * 返回（是否可用, 给用户看的中文说明）——把 401/402 这类状态码翻译成人话。
     */
    fun testKey(apiKey: String): Pair<Boolean, String> {
        if (apiKey.isBlank()) return false to "还没有填 Key"
        val base = BuildConfig.API_BASE_URL.trim().trimEnd('/')
        val origin = when {
            base.endsWith("/v1") -> base.removeSuffix("/v1")
            base.contains("/anthropic") -> base.substringBefore("/anthropic")
            else -> base
        }
        val req = Request.Builder()
            .url("$origin/user/balance")
            .header("authorization", "Bearer $apiKey")
            .header("accept", "application/json")
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                when {
                    resp.isSuccessful -> {
                        val info = runCatching {
                            org.json.JSONObject(body).optJSONArray("balance_infos")?.let { arr ->
                                if (arr.length() > 0) arr.optJSONObject(0) else null
                            }
                        }.getOrNull()
                        val total = info?.optString("total_balance").orEmpty()
                        val currency = info?.optString("currency").orEmpty()
                        if (total.isBlank()) true to "Key 可用（已能访问余额接口）"
                        else true to "连接正常，余额 $total $currency"
                    }
                    resp.code == 401 -> false to "Key 无效或已被删除（401）—— 请重新创建一个再试"
                    resp.code == 402 -> false to "Key 是对的，但账户余额不足（402）—— 充值后即可使用"
                    resp.code == 403 -> false to "这个 Key 没有权限（403）"
                    resp.code == 429 -> false to "请求太频繁（429），稍后再试"
                    else -> false to "接口返回 ${resp.code}，请稍后再试"
                }
            }
        }.getOrElse { e -> false to "网络失败：${e.message?.take(60) ?: "未知错误"}" }
    }

    fun balance(apiKey: String = BuildConfig.API_KEY): Balance? = runCatching {
        if (apiKey.isBlank()) return null
        val base = BuildConfig.API_BASE_URL.trim().trimEnd('/')
        val origin = when {
            base.endsWith("/v1") -> base.removeSuffix("/v1")
            base.contains("/anthropic") -> base.substringBefore("/anthropic")
            else -> base
        }
        val req = Request.Builder()
            .url("$origin/user/balance")
            .header("authorization", "Bearer $apiKey")
            .header("accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return null
            val info = org.json.JSONObject(body).optJSONArray("balance_infos")?.let { arr ->
                if (arr.length() > 0) arr.optJSONObject(0) else null
            } ?: return null
            Balance(
                available = org.json.JSONObject(body).optBoolean("is_available", true),
                currency = info.optString("currency"),
                total = info.optString("total_balance"),
                granted = info.optString("granted_balance"),
                toppedUp = info.optString("topped_up_balance"),
            )
        }
    }.getOrNull()
}
