package com.deepseek.android.core.mcp

import com.deepseek.android.data.McpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** M602：MCP 工具名映射与定义汇总的纯逻辑测试。 */
class McpToolBridgeTest {

    @Test
    fun encodeAndDecodeRoundTrip() {
        val id = "0b7c1f5e-1111-2222-3333-444455556666"
        val name = McpToolNames.encode(id, "read_file")
        assertEquals("mcp__${id}__read_file", name)
        assertTrue(McpToolNames.isMcp(name))
        assertEquals(id to "read_file", McpToolNames.decode(name))
    }

    @Test
    fun toolNameWithDoubleUnderscoreStillDecodes() {
        assertEquals("srv" to "a__b", McpToolNames.decode(McpToolNames.encode("srv", "a__b")))
    }

    @Test
    fun foreignNamesAreNotMcp() {
        assertFalse(McpToolNames.isMcp("read_link"))
        assertNull(McpToolNames.decode("read_link"))
        assertNull(McpToolNames.decode("mcp__"))
        assertNull(McpToolNames.decode("mcp__onlyid"))
    }

    @Test
    fun onlyEnabledServersContributeTools() {
        val on = McpServer(id = "a", name = "MT", url = "http://127.0.0.1:8787/mcp", enabled = true)
        val off = McpServer(id = "b", name = "X", url = "http://x/mcp", enabled = false)
        val tools = mapOf(
            "a" to listOf(McpTool("read_file", "读文件", "{\"type\":\"object\"}")),
            "b" to listOf(McpTool("write_file", "写文件", "{\"type\":\"object\"}")),
        )
        val defs = buildMcpToolDefs(listOf(on, off), tools)
        assertEquals(1, defs.size)
        assertEquals("mcp__a__read_file", defs[0].name)
        assertEquals("读文件", defs[0].description)
    }

    @Test
    fun blankDescriptionFallsBackToName() {
        val on = McpServer(id = "a", name = "MT", url = "u", enabled = true)
        val defs = buildMcpToolDefs(listOf(on), mapOf("a" to listOf(McpTool("t", "", "{}"))))
        assertEquals("t", defs[0].description)
    }
}
