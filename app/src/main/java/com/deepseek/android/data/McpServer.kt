package com.deepseek.android.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * M589：MCP（Model Context Protocol）服务器配置。
 *
 * 目前只支持 **Streamable HTTP** 一种传输（MT 管理器等远程 MCP 服务都走这个）。
 * 设计取舍（用户拍板）：只做**全局启用**，不做会话级开关；**不做逐次调用审批**，
 * 但在启用时给一次风险提示（MCP 工具可能修改文件/打包 APK，属于不可逆操作）。
 */
data class McpServer(
    val id: String,
    val name: String,
    val url: String,
    /** 可选 Bearer 令牌；空 = 不认证（MT 默认关闭认证）。 */
    val token: String = "",
    /** 额外的自定义请求头（"名: 值" 每行一条）。 */
    val headers: String = "",
    val enabled: Boolean = true,
) {
    /** 实际请求用的头：Authorization: Bearer <token>（若填了）。 */
    fun authHeader(): String? = token.trim().takeIf { it.isNotEmpty() }?.let { "Bearer $it" }

    /** 把多行 "名: 值" 解析成 key/value。 */
    fun extraHeaders(): List<Pair<String, String>> =
        headers.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.contains(':') }
            .map { line -> line.substringBefore(':').trim() to line.substringAfter(':').trim() }
            .toList()
}

/** 简单持久化：SharedPreferences 里存一个 JSON 数组（数量少，不值得上数据库）。 */
class McpServerStore(context: Context) {
    private val prefs = context.getSharedPreferences("dsgoog_mcp", Context.MODE_PRIVATE)

    fun load(): List<McpServer> {
        val raw = prefs.getString("servers", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                McpServer(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    url = o.optString("url"),
                    token = o.optString("token"),
                    headers = o.optString("headers"),
                    enabled = o.optBoolean("enabled", true),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(list: List<McpServer>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("url", s.url)
                    put("token", s.token)
                    put("headers", s.headers)
                    put("enabled", s.enabled)
                },
            )
        }
        prefs.edit().putString("servers", arr.toString()).apply()
    }
}
