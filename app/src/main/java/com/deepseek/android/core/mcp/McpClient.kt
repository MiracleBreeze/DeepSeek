package com.deepseek.android.core.mcp

import com.deepseek.android.data.McpServer
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** MCP 工具（来自服务器的 tools/list）。schemaJson 原样保存，直接塞进模型的 tools 定义。 */
data class McpTool(
    val name: String,
    val description: String,
    val schemaJson: String,
)

/**
 * M595：MCP 客户端 —— 只实现 **Streamable HTTP**（MT 管理器等远程服务都走这个）。
 *
 * 协议流程：`initialize` → `notifications/initialized` → `tools/list` → `tools/call`。
 * 会话：服务器可在响应头返回 `Mcp-Session-Id`，后续请求带回去。
 * 响应可能是 `application/json` 或 `text/event-stream`（SSE 分块），两种都解析。
 *
 * 注意：这里用 `HttpURLConnection` + `org.json`，不引入任何新依赖。
 * 调用必须放在 Dispatchers.IO 上执行（内部是阻塞 IO）。
 */
class McpClient(private val server: McpServer) {

    private var sessionId: String? = null
    private var nextId = 1
    private var initialized = false

    class McpException(message: String) : RuntimeException(message)

    /** 建立会话并握手。返回服务器自报的 name/version（用于状态显示）。 */
    fun initialize(): String {
        val result = request(
            method = "initialize",
            params = JSONObject().apply {
                put("protocolVersion", "2025-06-18")
                put("capabilities", JSONObject())
                put(
                    "clientInfo",
                    JSONObject().apply {
                        put("name", "deepseek")
                        put("version", "0.1.0")
                    },
                )
            },
        )
        runCatching {
            notify("notifications/initialized")
        }
        initialized = true
        val info = result.optJSONObject("serverInfo")
        return listOfNotNull(
            info?.optString("name")?.takeIf { it.isNotBlank() },
            info?.optString("version")?.takeIf { it.isNotBlank() },
        ).joinToString(" ")
    }

    /** 拉工具列表（自动跟随 cursor 分页）。 */
    fun listTools(): List<McpTool> {
        ensureInitialized()
        val out = mutableListOf<McpTool>()
        var cursor: String? = null
        var guard = 0
        while (guard++ < 20) {
            val params = JSONObject()
            cursor?.let { params.put("cursor", it) }
            val result = request("tools/list", params)
            val arr = result.optJSONArray("tools") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name")
                if (name.isBlank()) continue
                out += McpTool(
                    name = name,
                    description = o.optString("description"),
                    schemaJson = o.optJSONObject("inputSchema")?.toString() ?: "{\"type\":\"object\"}",
                )
            }
            cursor = result.optString("nextCursor").takeIf { it.isNotBlank() }
            if (cursor == null) break
        }
        return out
    }

    /** 调用工具，返回拼接后的文本结果。 */
    fun callTool(name: String, argumentsJson: String): String {
        ensureInitialized()
        val args = runCatching { JSONObject(argumentsJson.ifBlank { "{}" }) }.getOrElse { JSONObject() }
        val result = request(
            "tools/call",
            JSONObject().apply {
                put("name", name)
                put("arguments", args)
            },
        )
        if (result.optBoolean("isError", false)) {
            return "工具返回错误：" + contentText(result)
        }
        return contentText(result)
    }

    private fun contentText(result: JSONObject): String {
        val content = result.optJSONArray("content") ?: return result.toString()
        val sb = StringBuilder()
        for (i in 0 until content.length()) {
            val item = content.optJSONObject(i) ?: continue
            when (item.optString("type")) {
                "text" -> sb.append(item.optString("text"))
                else -> sb.append(item.toString())
            }
            if (i != content.length() - 1) sb.append('\n')
        }
        return sb.toString()
    }

    private fun ensureInitialized() {
        if (!initialized) initialize()
    }

    private fun notify(method: String) {
        post(
            JSONObject().apply {
                put("jsonrpc", "2.0")
                put("method", method)
            },
        )
    }

    private fun request(method: String, params: JSONObject): JSONObject {
        val id = nextId++
        val body = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", params)
        }
        val text = post(body)
        val obj = parseResponse(text, id)
        obj.optJSONObject("error")?.let { err ->
            throw McpException("MCP 错误 ${err.optInt("code")}: ${err.optString("message")}")
        }
        return obj.optJSONObject("result") ?: JSONObject()
    }

    /** 把 JSON 或 SSE 响应解析成匹配 id 的那个 JSON-RPC 对象。 */
    private fun parseResponse(text: String, id: Int): JSONObject {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) throw McpException("服务器返回空响应")
        if (trimmed.startsWith("{")) return JSONObject(trimmed)
        // SSE：逐行取 data:，找 id 匹配的响应
        var last: JSONObject? = null
        trimmed.lineSequence().forEach { line ->
            val l = line.trim()
            if (!l.startsWith("data:")) return@forEach
            val payload = l.removePrefix("data:").trim()
            if (!payload.startsWith("{")) return@forEach
            val o = runCatching { JSONObject(payload) }.getOrNull() ?: return@forEach
            if (o.optInt("id", -1) == id) last = o
        }
        return last ?: throw McpException("SSE 响应里没有 id=$id 的结果")
    }

    private fun post(body: JSONObject): String {
        val conn = (URL(server.url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json, text/event-stream")
            server.authHeader()?.let { setRequestProperty("Authorization", it) }
            server.extraHeaders().forEach { (k, v) -> setRequestProperty(k, v) }
            sessionId?.let { setRequestProperty("Mcp-Session-Id", it) }
        }
        return try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            conn.getHeaderField("Mcp-Session-Id")?.takeIf { it.isNotBlank() }?.let { sessionId = it }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                throw McpException("HTTP $code：${text.take(200)}")
            }
            text
        } finally {
            conn.disconnect()
        }
    }
}
