package com.deepseek.android.data

import android.content.Context
import com.deepseek.android.BuildConfig

/**
 * M478：DeepSeek 官方接口的 API Key。
 *
 * 原来 Key 是编译期写死的（`BuildConfig.API_KEY`），用户既看不到也改不了——
 * 这里允许用户在设置里填自己的 Key；没填时回退到内置（构建时的）Key。
 *
 * 注意：它和「开放平台登录」是两套东西：
 * - API Key（sk-...）→ api.deepseek.com：对话、余额；
 * - 开放平台网页登录 → platform.deepseek.com：充值、用量、账单。
 */
class ApiKeyStore(context: Context) {

    private val p = context.getSharedPreferences("api_credentials", Context.MODE_PRIVATE)

    /** 用户自己填的 Key；null 表示没填（用内置）。 */
    var officialKey: String?
        get() = p.getString("official_api_key", null)?.takeIf { it.isNotBlank() }
        set(v) {
            if (v.isNullOrBlank()) p.edit().remove("official_api_key").apply()
            else p.edit().putString("official_api_key", v.trim()).apply()
        }

    /** 实际使用中的 Key：用户填的优先，否则用内置。 */
    fun effectiveKey(): String = officialKey ?: BuildConfig.API_KEY

    fun usingBuiltIn(): Boolean = officialKey == null

    fun masked(key: String = effectiveKey()): String =
        if (key.length <= 10) "未配置" else key.take(6) + "…" + key.takeLast(4)
}
