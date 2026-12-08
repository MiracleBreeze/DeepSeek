package com.deepseek.android.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.data.TonePreset
import com.deepseek.android.data.TonePresetStore
import com.deepseek.android.ui.components.DsTextField
import com.deepseek.android.ui.theme.LocalDsColors
import java.util.UUID

/**
 * M492：官方风格预设管理。
 *
 * 默认预设 = 我们当前调参得到的「官方风格」；用户可以新建/编辑自己的预设并切换。
 * 预设只影响「官方 Key + 官方风格开」的 API 请求，不涉及任何官方 chat 接口。
 */
@Composable
fun TonePresetPage(onBack: () -> Unit, onToast: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { TonePresetStore(context) }
    var presets by remember { mutableStateOf(store.load()) }
    var activeId by remember { mutableStateOf(store.active().id) }
    var editing by remember { mutableStateOf<TonePreset?>(null) }
    val colors = LocalDsColors.current

    SettingsSubScaffold(title = "官方风格预设", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        // M528：说明「会话级预设」在侧边栏长按菜单里设有入口
        Text(
            "提示：想让某个会话用别的预设，在侧边栏长按那条会话，菜单里选「预设」；这里改的是全局默认。",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
        )
        Text(
            "预设决定「官方风格」请求里的身份提示词与日期提醒。默认预设就是当前调好的官方风格；" +
                "你可以复制一份改成自己的。所有请求仍然只发到 api.deepseek.com。",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(16.dp))
        SubSectionLabel("预设")
        SubCard {
            presets.forEach { p ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { editing = p }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.fillMaxWidth(0.72f)) {
                        Text(p.name, fontSize = 15.sp, color = colors.textPrimary)
                        Text(
                            buildString {
                                append(if (p.useReminder) "带日期提醒" else "不带日期提醒")
                                append(" · ")
                                append(if (p.platform.isBlank()) "App" else p.platform)
                                append(" · ")
                                append(if (p.language.isBlank()) "中文" else p.language)
                                if (p.builtin) append(" · 内置")
                            },
                            fontSize = 11.sp,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        if (p.useReminder) {
                            // M496：把真正发出去的 latest_reminder 显示出来（含地点），方便核对
                            Text(
                                "提醒：" + com.deepseek.android.core.backend.official.OfficialTone.reminder(p),
                                fontSize = 11.sp,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                    TextButton(onClick = {
                        store.activeId = p.id
                        activeId = p.id
                        onToast("已切换到「${p.name}」")
                    }) {
                        Text(if (p.id == activeId) "使用中" else "设为当前", fontSize = 13.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        SubSectionLabel("导入 / 导出")
        SubCard {
            SubRow("复制当前预设（JSON）", "粘贴给别人或做备份", chevron = false) {
                val clip = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                    as android.content.ClipboardManager
                clip.setPrimaryClip(
                    android.content.ClipData.newPlainText("dsgoog-preset", store.active().toJson().toString()),
                )
                onToast("已复制「${store.active().name}」")
            }
            SubRow("从剪贴板导入", "会生成一份新预设（不覆盖现有）", chevron = false) {
                val clip = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                    as android.content.ClipboardManager
                val text = clip.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                runCatching { org.json.JSONObject(text) }.onSuccess { o ->
                    val p = TonePreset.fromJson(o)
                    val copy = p.copy(
                        id = UUID.randomUUID().toString(),
                        name = (p.name.ifBlank { "导入的预设" }) + "（导入）",
                        builtin = false,
                    )
                    store.upsert(copy)
                    presets = store.load()
                    onToast("已导入「${copy.name}」")
                }.onFailure {
                    onToast("剪贴板不是有效的预设 JSON")
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        // M592：把「官方风格（API 近似）」开关从「第三方接口」挪到预设页 —— 它影响的是 system/latest_reminder，
        // 跟"用哪个接口"没关系，放在接口页里没人找得到（用户反馈）。
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val behaviorSettings = androidx.compose.runtime.remember { com.deepseek.android.data.SettingsStore(ctx) }
        var officialTone by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(behaviorSettings.officialTone) }
        SubSectionLabel("回复风格")
        SubCard {
            SubRow(
                title = "官方风格（API 近似）",
                value = if (officialTone) "已开启" else "已关闭",
                chevron = false,
            ) {
                val next = !officialTone
                behaviorSettings.officialTone = next
                officialTone = next
                onToast(if (next) "已开启：system 只发身份句 + 每轮日期提醒" else "已关闭：system 只发你预设里写的内容")
            }
            Text(
                "开启 = 像官方网页那样：system 只有一句身份，另加每轮的日期/平台提醒（对我们仿的界面更像官方，但会和你的角色设定抢身份）。\n" +
                    "关闭 = 只把你预设里的提示词当 system 发出去，不加任何额外身份。",
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = LocalDsColors.current.textSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        SubSectionLabel("新建")
        SubCard {
            SubRow("新建预设", "从空白开始调", chevron = false) {
                editing = TonePreset(
                    id = UUID.randomUUID().toString(),
                    name = "我的预设",
                    // M591：新建预设**不再预填**身份提示词 —— 留空时的实际行为与预填完全一致
                    // （effectiveSystem() 为空会回落到 OfficialTone.SYSTEM_PROMPT），但字段不再一打开就"有东西"，用户更看得懂。
                    systemPrompt = "",
                    useReminder = true,
                    location = "",
                    platform = "App",
                    language = "中文",
                    extra = "",
                )
            }
        }
    }

    editing?.let { preset ->
        var draft by remember(preset.id) { mutableStateOf(preset) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (preset.builtin) "编辑预设（保存为副本）" else "编辑预设") },
            text = {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                    // M523：简化版 —— 主界面只留「名称 + 提示词 + 思考模式」，其余收进「高级」
                    Field("名称", draft.name) { v -> draft = draft.copy(name = v) }
                    Field("提示词（发给模型的 system）", draft.systemPrompt) { v -> draft = draft.copy(systemPrompt = v) }
                    // M593：一键清空（留空 = 不额外注入身份，见预设页「回复风格」说明）
                    TextButton(
                        onClick = { draft = draft.copy(systemPrompt = "") },
                        modifier = Modifier.padding(top = 0.dp),
                    ) {
                        Text("清空提示词", fontSize = 12.sp)
                    }

                    // 思考过程模式（用户明确要的能力：控制思维链）
                    Text(
                        "思考过程模式",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    com.deepseek.android.data.ThinkingMode.entries.forEach { m ->
                        Row(
                            Modifier.fillMaxWidth().clickable { draft = draft.copy(thinkingMode = m) }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(m.label, fontSize = 13.sp, color = colors.textPrimary)
                            Text(
                                if (draft.thinkingMode == m) "●" else "○",
                                fontSize = 13.sp,
                                color = if (draft.thinkingMode == m) colors.textPrimary else colors.textSecondary,
                            )
                        }
                    }

                    var advanced by remember(draft.id) { mutableStateOf(false) }
                    TextButton(onClick = { advanced = !advanced }, modifier = Modifier.padding(top = 4.dp)) {
                        Text(if (advanced) "收起高级" else "高级（附加指令 / 变量名字 / 日期提醒）", fontSize = 13.sp)
                    }
                    if (advanced) {
                        Field("附加指令（追加到提示词末尾）", draft.extra) { v -> draft = draft.copy(extra = v) }
                        Text(
                            "可用变量：{{char}} 助手名、{{user}} 用户名、{{date}} 日期、{{time}} 时间、{{weekday}} 星期。",
                            fontSize = 11.sp,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        Field("助手名（{{char}}）", draft.charName) { v -> draft = draft.copy(charName = v) }
                        Field("用户名（{{user}}）", draft.userName) { v -> draft = draft.copy(userName = v) }
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("发送日期提醒", fontSize = 14.sp, color = colors.textPrimary)
                            TextButton(onClick = { draft = draft.copy(useReminder = !draft.useReminder) }) {
                                Text(if (draft.useReminder) "已开启" else "已关闭")
                            }
                        }
                        Field("平台字段（App / Web）", draft.platform) { v -> draft = draft.copy(platform = v) }
                        Field("语言字段（中文 / English）", draft.language) { v -> draft = draft.copy(language = v) }
                        Field("地点字段（可留空）", draft.location) { v -> draft = draft.copy(location = v) }
                    }

                    // M525：开场白 + 采样参数（决定「角色稳不稳」）
                    Text(
                        "开场白（新会话时由角色先说一句；可留空）",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Field("", draft.openingMessage) { v -> draft = draft.copy(openingMessage = v) }
                    if (advanced) {
                    Text(
                        "采样参数（留空 = 用服务端默认）",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    NumberField("温度 temperature（0~2，越小越稳）", "例如 0.7", draft.temperature?.toString() ?: "") { v ->
                        draft = draft.copy(temperature = v.toFloatOrNull()?.coerceIn(0f, 2f))
                    }
                    NumberField("top_p（0~1）", "例如 0.95", draft.topP?.toString() ?: "") { v ->
                        draft = draft.copy(topP = v.toFloatOrNull()?.coerceIn(0f, 1f))
                    }
                    NumberField("单次最大输出 tokens", "例如 4096", draft.maxTokens?.toString() ?: "") { v ->
                        draft = draft.copy(maxTokens = v.toIntOrNull()?.takeIf { n -> n > 0 })
                    }
                    NumberField("带给模型的历史条数（0 = 不限制）", "0", draft.contextMessages.toString()) { v ->
                        draft = draft.copy(contextMessages = (v.toIntOrNull() ?: 0).coerceAtLeast(0))
                    }
                    }
                    // M521：把「实际会发出去的东西」摊开给用户看 —— 否则预设到底有没有生效全凭感觉
                    var showPreview by remember(draft.id) { mutableStateOf(false) }
                    TextButton(
                        onClick = { showPreview = !showPreview },
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Text(if (showPreview) "收起预览" else "预览实际发送内容", fontSize = 13.sp)
                    }
                    if (showPreview) {
                        val sysText = draft.effectiveSystem().ifBlank { com.deepseek.android.core.backend.official.OfficialTone.SYSTEM_PROMPT }
                        val marker = com.deepseek.android.data.PresetMarkers.markerText(draft.thinkingMode)
                        Text(
                            "① system（约 ${estimateTokens(sysText)} tokens）",
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Text(
                            sysText,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = colors.textPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceMuted)
                                .padding(10.dp),
                        )
                        Text(
                            if (marker.isBlank()) "② 首轮用户消息：不追加任何内容（默认模式）"
                            else "② 首轮用户消息末尾追加（约 ${estimateTokens(marker)} tokens）",
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                        if (marker.isNotBlank()) {
                            Text(
                                marker,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = colors.textPrimary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceMuted)
                                    .padding(10.dp),
                            )
                        }
                    }
                    if (draft.thinkingMode.injects) {
                        Text(
                            "该模式会在首轮用户消息末尾追加一段「" + draft.thinkingMode.markerTitle + "」（官方训练时的注入位置，效果更稳，但不保证 100% 触发）。",
                            fontSize = 11.sp,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("发送日期提醒", fontSize = 14.sp, color = colors.textPrimary)
                        TextButton(onClick = { draft = draft.copy(useReminder = !draft.useReminder) }) {
                            Text(if (draft.useReminder) "已开启" else "已关闭")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    // 内置预设不允许原地改（load() 会重建内置），保存时生成一份副本并设为当前
                    val toSave = if (preset.builtin) {
                        draft.copy(
                            id = UUID.randomUUID().toString(),
                            name = draft.name + " 副本",
                            builtin = false,
                        )
                    } else {
                        draft
                    }
                    store.upsert(toSave)
                    if (preset.builtin) {
                        store.activeId = toSave.id
                        activeId = toSave.id
                    }
                    presets = store.load()
                    editing = null
                    onToast("已保存「${toSave.name}」")
                }) { Text("保存") }
            },
            dismissButton = {
                Row {
                    if (!preset.builtin) {
                        TextButton(onClick = {
                            // M540：先清掉绑定（否则会话会静默回落到全局，用户看不出来）
                            val sessionStore = com.deepseek.android.data.SessionStore(context)
                            val (cleaned, bound) = com.deepseek.android.data.PresetBindings.clearBinding(
                                sessionStore.load(),
                                preset.id,
                            )
                            if (bound > 0) sessionStore.save(cleaned)
                            store.delete(preset.id)
                            presets = store.load()
                            activeId = store.active().id
                            editing = null
                            onToast(
                                if (bound > 0) "已删除；$bound 个会话改回跟随全局预设"
                                else "已删除",
                            )
                        }) { Text("删除") }
                    }
                    TextButton(onClick = { editing = null }) { Text("取消") }
                }
            },
        )
    }
}

/** 粗略 token 估算：CJK 约 1 字/token，其余约 4 字符/token。 */
private fun estimateTokens(text: String): Int {
    if (text.isEmpty()) return 0
    var cjk = 0
    var other = 0
    text.forEach { ch -> if (ch.code in 0x2E80..0x9FFF || ch.code in 0xFF00..0xFFEF) cjk++ else other++ }
    return cjk + (other + 3) / 4
}

/** M525：数字输入（空字符串表示「不设置」= null）。 */
@Composable
private fun NumberField(label: String, hint: String, value: String, onChange: (String) -> Unit) {
    val colors = LocalDsColors.current
    Text(label, fontSize = 12.sp, color = colors.textSecondary, modifier = Modifier.padding(top = 8.dp))
    Spacer(Modifier.height(6.dp))
    DsTextField(
        value = value,
        onValueChange = { s -> if (s.isEmpty() || s.matches(Regex("^\\d*\\.?\\d*$"))) onChange(s) },
        placeholder = hint,
    )
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) {
    Text(label, fontSize = 12.sp, color = LocalDsColors.current.textSecondary, modifier = Modifier.padding(top = 8.dp))
    Spacer(Modifier.height(6.dp))
    DsTextField(value = value, onValueChange = onChange, placeholder = "")
    Spacer(Modifier.height(6.dp))
}
