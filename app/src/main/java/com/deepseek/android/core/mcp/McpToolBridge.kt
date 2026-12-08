package com.deepseek.android.core.mcp

/**
 * M602（第 1 步）：把 MCP 工具映射成「发给模型的自定义工具」，以及把模型回传的工具名还原。
 *
 * 命名规则：`mcp__<serverId>__<toolName>`。
 * 用双下划线分隔，serverId 是 UUID（不含下划线），所以还原时按前两个 `__` 切分即可；
 * 工具名里即使含 `__` 也不会切错（只切前两处）。
 *
 * 这是纯逻辑，不依赖 Android，便于单测。
 */
object McpToolNames {

    const val PREFIX = "mcp__"

    /** 组装模型侧工具名。 */
    fun encode(serverId: String, toolName: String): String = "$PREFIX${serverId}__$toolName"

    /** 是否是我们注入的 MCP 工具。 */
    fun isMcp(name: String): Boolean = name.startsWith(PREFIX)

    /** 还原成 (serverId, toolName)；不是 MCP 名字返回 null。 */
    fun decode(name: String): Pair<String, String>? {
        if (!isMcp(name)) return null
        val rest = name.removePrefix(PREFIX)
        val sep = rest.indexOf("__")
        if (sep <= 0 || sep + 2 >= rest.length) return null
        return rest.substring(0, sep) to rest.substring(sep + 2)
    }
}

/** 一条要发给模型的工具定义。 */
data class McpToolDef(
    val name: String,
    val description: String,
    /** 原样来自 MCP 的 inputSchema（JSON 文本）。 */
    val inputSchemaJson: String,
)

/**
 * 汇总启用服务器上的工具，生成模型侧定义。
 *
 * @param servers 已启用的 MCP 服务器
 * @param toolsByServer serverId → 工具列表（由 McpClient.listTools 得到）
 */
fun buildMcpToolDefs(
    servers: List<com.deepseek.android.data.McpServer>,
    toolsByServer: Map<String, List<McpTool>>,
): List<McpToolDef> =
    servers.filter { it.enabled }.flatMap { server ->
        (toolsByServer[server.id] ?: emptyList()).map { t ->
            McpToolDef(
                name = McpToolNames.encode(server.id, t.name),
                description = t.description.ifBlank { t.name },
                inputSchemaJson = t.schemaJson,
            )
        }
    }
