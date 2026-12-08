package com.deepseek.android.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import com.deepseek.android.ui.components.DsSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.core.mcp.McpChatRunner
import com.deepseek.android.core.mcp.McpClient
import com.deepseek.android.core.mcp.buildMcpToolDefs
import com.deepseek.android.core.mcp.McpTool
import com.deepseek.android.data.McpServer
import com.deepseek.android.data.McpServerStore
import com.deepseek.android.ui.theme.LocalDsColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * M596：MCP 服务器管理（高级功能里的一级入口）。\n *\n * **M626：实验性功能，暂未完善。** 用户已决定先在此收尾：\n * 能连接 / 列工具 / 在对话里调用，但工具阶段无界面反馈、长任务可能中断、部分结果可能不完整。\n * 后续若要继续，从这里接手。
 *
 * 只支持 Streamable HTTP；列表 → 编辑 → 测试连接 → 工具清单。
 * 用户决定：**全局启用、不做逐次调用审批**，所以这里只在“启用”时提示一次风险。
 */
@Composable
fun McpServersPage(onBack: () -> Unit, onToast: (String) -> Unit) {
    val colors = LocalDsColors.current
    val context = LocalContext.current
    val store = remember { McpServerStore(context) }
    var servers by remember { mutableStateOf(store.load()) }
    var editing by remember { mutableStateOf<McpServer?>(null) }
    var tools by remember { mutableStateOf<List<McpTool>>(emptyList()) }
    var status by remember { mutableStateOf("") }
    // M606：试跑用的提示词（可编辑，默认让它去读 MT 的 Home/test.txt）
    var trialPrompt by remember {
        mutableStateOf("用 MT 读一下 Home 里的 test.txt，说说里面写了什么。")
    }
    val scope = rememberCoroutineScope()

    fun persist(next: List<McpServer>) {
        servers = next
        store.save(next)
    }

    val current = editing
    if (current != null) {
        SettingsSubScaffold(title = "MCP 服务器", onBack = { editing = null }) {
            // M600：**不要再加 verticalScroll** —— SettingsSubScaffold 的 content 本身已经是竖向滚动的，
            // 再套一层会导致 "Vertically scrollable component was measured with an infinity maximum height
            // constraints" 崩溃（用户抓到的 FATAL 栈就是这个）。
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = current.name,
                    onValueChange = { v -> editing = current.copy(name = v) },
                    label = { Text("名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = current.url,
                    onValueChange = { v -> editing = current.copy(url = v) },
                    label = { Text("地址（含 /mcp）") },
                    placeholder = { Text("http://127.0.0.1:8787/mcp") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = current.token,
                    onValueChange = { v -> editing = current.copy(token = v) },
                    label = { Text("Bearer 令牌（可留空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = current.headers,
                    onValueChange = { v -> editing = current.copy(headers = v) },
                    label = { Text("自定义请求头（每行 名: 值）") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("启用", fontSize = 14.sp, color = colors.textPrimary, modifier = Modifier.weight(1f))
                    DsSwitch(
                        checked = current.enabled,
                        onCheckedChange = { on ->
                            editing = current.copy(enabled = on)
                            if (on) onToast("已启用：它的工具会出现在对话里（能读写文件/打包 APK，请自行确认服务器可信）")
                        },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "说明：MCP 工具由外部服务执行，返回值属于不可信内容；启用即表示你信任该服务器。",
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(12.dp))
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = trialPrompt,
                    onValueChange = { trialPrompt = it },
                    label = { Text("试跑提示词（发给模型的话）") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
                    TextButton(onClick = {
                        val idx = servers.indexOfFirst { it.id == current.id }
                        val next = if (idx >= 0) servers.toMutableList().also { it[idx] = current } else servers + current
                        persist(next)
                        editing = null
                        onToast("已保存")
                    }) { Text("保存") }
                    TextButton(onClick = {
                        status = "连接中…"
                        scope.launch {
                            val r = withContext(Dispatchers.IO) {
                                runCatching {
                                    val client = McpClient(current)
                                    val info = client.initialize()
                                    val list = client.listTools()
                                    (info.ifBlank { "已连接" }) to list
                                }
                            }
                            r.onSuccess { (info, list) ->
                                tools = list
                                status = "已连接：$info，工具 ${list.size} 个"
                            }.onFailure { e ->
                                status = "连接失败：${e.message}"
                            }
                        }
                    }) { Text("测试连接") }
                    // M604：试跑 —— 走完整的「模型 → 工具调用 → 回填 → 回答」链路（独立于主对话流）
                    TextButton(onClick = {
                        status = "试跑中…"
                        scope.launch {
                            val r = withContext(Dispatchers.IO) {
                                runCatching {
                                    val c = McpClient(current)
                                    c.initialize()
                                    val list = c.listTools()
                                    val defs = buildMcpToolDefs(listOf(current), mapOf(current.id to list))
                                    val runner = McpChatRunner(
                                        apiBaseUrl = com.deepseek.android.BuildConfig.API_BASE_URL,
                                        apiKey = com.deepseek.android.data.ApiKeyStore(context).effectiveKey(),
                                    )
                                    Triple(
                                        list,
                                        defs.size,
                                        runner.run(
                                            trialPrompt,
                                            listOf(current),
                                            defs,
                                        ),
                                    )
                                }
                            }
                            r.onSuccess { (list, defCount, res) ->
                                tools = list
                                val trace = res.calls.joinToString("\n") {
                                    "· ${it.toolName}${if (it.isError) "（失败）" else ""}"
                                }
                                status = buildString {
                                    append("试跑完成：${res.rounds} 轮 / ${res.calls.size} 次工具（暴露 $defCount 个）")
                                    if (trace.isNotBlank()) append("\n").append(trace)
                                    append("\n\n").append(res.text.take(600))
                                }
                            }.onFailure { e ->
                                status = "试跑失败：${e.message}"
                            }
                        }
                    }) { Text("试跑") }
                    TextButton(onClick = {
                        persist(servers.filterNot { it.id == current.id })
                        editing = null
                    }) { Text("删除") }
                }
                if (status.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(status, fontSize = 12.sp, color = colors.textPrimary)
                }
                if (tools.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    SubSectionLabel("工具（${tools.size}）")
                    SubCard {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            tools.forEach { t ->
                                Text(t.name, fontSize = 13.sp, color = colors.textPrimary)
                                if (t.description.isNotBlank()) {
                                    Text(
                                        t.description.take(120),
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                        color = colors.textSecondary,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        return
    }

    SettingsSubScaffold(title = "MCP 服务器", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        Text(
            "把支持 MCP 的工具接到 App。目前只支持 Streamable HTTP。" +
                "\n\n注意：**MCP 功能暂未完善**（实验性）。能连上、能列出工具、能在对话里调用，" +
                "但工具调用的过程没有界面反馈、长任务可能中途停下、部分工具的返回可能不完整。",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        // M608：对话内使用 MCP 的开关（默认关）。开了以后聊天里的这一轮会走工具循环（非流式）。
        val settings = remember { com.deepseek.android.data.SettingsStore(context) }
        var inChat by remember { mutableStateOf(settings.mcpInChat) }
        SubCard {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("在对话中使用 MCP 工具", fontSize = 14.sp, color = colors.textPrimary)
                    Text(
                        if (inChat) "已开启：聊天里的一轮会先让模型调用 MT 工具（这一轮非流式，等完整回答）"
                        else "已关闭：聊天不受影响，只能在上面的编辑页「试跑」",
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                DsSwitch(
                    checked = inChat,
                    onCheckedChange = { on ->
                        settings.mcpInChat = on
                        inChat = on
                        onToast(if (on) "已开启：对话中可使用 MCP 工具" else "已关闭：对话不再调用 MCP 工具")
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        SubCard {
            servers.forEach { s ->
                SubRow(
                    title = s.name.ifBlank { s.url },
                    value = if (s.enabled) "已启用" else "未启用",
                    chevron = false,
                ) { editing = s; tools = emptyList(); status = "" }
            }
            SubRow("添加服务器", null, chevron = false) {
                // M626：不再预填 MT 的名称/地址（用户要求去掉对 MT 的指向）
                editing = McpServer(
                    id = UUID.randomUUID().toString(),
                    name = "我的服务器",
                    url = "",
                    enabled = true,
                )
                tools = emptyList()
                status = ""
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
