package com.deepseek.android.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import com.deepseek.android.ui.components.DsSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.ui.theme.LocalDsColors

/**
 * M545：**高级功能**开关页。
 *
 * 普通模式（默认）只保留"原汁原味"的官方功能；打开这个开关后才会出现：
 * - 设置里的「第三方接口 / 预设（身份·角色·思考模式）/ 上下文管理」；
 * - 对话「本轮消耗额度」面板里的「查看摘要 / 立即压缩」。
 *
 * **不受开关影响**的：上下文用量（已用/窗口百分比）—— 官方 App 本来就有这个显示。
 * 关闭开关只是隐藏入口，不删除任何数据（会话、预设、已生成的摘要都保留）。
 */
@Composable
fun AdvancedFeaturesPage(
    advanced: Boolean,
    onToggle: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val colors = LocalDsColors.current
    SettingsSubScaffold(title = "高级功能", onBack = onBack) {
        Spacer(Modifier.height(12.dp))
        SubCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("启用高级功能", fontSize = 15.sp, color = colors.textPrimary)
                    Text(
                        if (advanced) "已开启：设置里可以看到第三方接口、预设、上下文管理" else "未开启：只保留官方那套基础功能",
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                DsSwitch(checked = advanced, onCheckedChange = onToggle)
            }
        }

        Spacer(Modifier.height(20.dp))
        SubSectionLabel("打开后会出现")
        SubCard {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                FeatureLine("第三方接口", "接入任意 OpenAI / Anthropic 兼容接口，快速/专家各绑一个模型")
                FeatureLine("预设（身份 / 角色 / 思考模式）", "改身份提示词、日期提醒、开场白、采样参数；可按会话绑定")
                FeatureLine("上下文管理", "上下文窗口 32k/64k/128k、自动压缩开关")
                FeatureLine("对话里的压缩入口", "「本轮消耗额度」面板中的「查看摘要 / 立即压缩」")
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = "上下文用量（已用 / 窗口百分比）在任何模式下都会显示，那是官方 App 本来就有的信息。\n" +
                "关闭高级功能只是隐藏上面这些入口，**不会删除**你已有的会话、预设或摘要。",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun FeatureLine(title: String, desc: String) {
    val colors = LocalDsColors.current
    Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = colors.textPrimary,
        modifier = Modifier.padding(top = 6.dp),
    )
    Text(
        text = desc,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        color = colors.textSecondary,
        modifier = Modifier.padding(top = 2.dp),
    )
}
