package com.ggchat.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest

/**
 * M675：**应用内检查更新**。
 *
 * 数据源是一个纯静态 JSON（不依赖 GitHub API，避免限流）：
 *
 * ```json
 * {
 *   "versionCode": 10003,
 *   "versionName": "1.0.3",
 *   "apkUrl": "https://github.com/owner/repo/releases/download/v1.0.3/ggchat-1.0.3.apk",
 *   "sha256": "…",
 *   "size": 4031842,
 *   "notes": "修复 …\n新增 …",
 *   "force": false
 * }
 * ```
 *
 * 只做三件事：解析、比较版本、下载后校验 SHA256。安装交给系统安装器
 * （Android 不允许静默安装，只能"下载 → 拉起 Intent"）。
 */
object UpdateChecker {

    /** 更新元数据。 */
    data class Info(
        val versionCode: Int,
        val versionName: String,
        val apkUrl: String,
        val sha256: String?,
        val size: Long?,
        val notes: String,
        val force: Boolean,
    )

    private val client = OkHttpClient()

    /**
     * 解析 latest.json。字段缺失或非法返回 null（调用方按"更新信息无效"处理，不要崩）。
     * 纯函数，便于单测。
     */
    fun parse(json: String): Info? = runCatching {
        val o = org.json.JSONObject(json)
        val code = o.optInt("versionCode", -1)
        val name = o.optString("versionName").trim()
        val url = o.optString("apkUrl").trim()
        if (code <= 0 || name.isEmpty() || url.isEmpty()) return null
        Info(
            versionCode = code,
            versionName = name,
            apkUrl = url,
            sha256 = o.optString("sha256").trim().takeIf { it.length == 64 },
            size = o.optLong("size", 0L).takeIf { it > 0 },
            notes = o.optString("notes").trim(),
            force = o.optBoolean("force", false),
        )
    }.getOrNull()

    /** 是否比当前版本新（只比 versionCode，字符串版本号不可靠）。 */
    fun isNewer(currentCode: Int, remote: Info): Boolean = remote.versionCode > currentCode

    /** 拉取并解析更新信息。网络/JSON 失败都返回 failure，由调用方提示"检查失败"。 */
    suspend fun fetch(url: String): Result<Info> = withContext(Dispatchers.IO) {
        runCatching {
            require(url.isNotBlank()) { "更新地址未配置" }
            val req = Request.Builder().url(url).header("accept", "application/json").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                parse(body) ?: error("更新信息格式不正确")
            }
        }
    }

    /** 计算文件 SHA256（小写十六进制）。 */
    fun sha256(file: java.io.File): String = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")
}
