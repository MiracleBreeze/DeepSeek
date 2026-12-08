package com.deepseek.android.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.core.model.ContextBudget
import com.deepseek.android.data.SettingsStore
import com.deepseek.android.ui.theme.LocalDsColors

/**
 * M532：上下文管理（设置页）。
 *
 * 背景：我们走公开 API，**窗口大小查不到**（官方 App 是服务端硬编码 1,015,808），
 * 所以这里给用户自己选一个保守值，并说明自动压缩什么时候触发。
 */
@Composable
fun ContextSettingsPage(onBack: () -> Unit, onToast: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    var window by remember { mutableStateOf(store.contextWindowTokens) }
    var autoCompact by remember { mutableStateOf(store.autoCompact) }
    val colors = LocalDsColors.current

    val options = listOf(32_000, 64_000, 128_000)

    SettingsSubScaffold(title = "上下文管理", onBack = onBack) {
        // 注意：SettingsSubScaffold 内部已经是 verticalScroll 的 Column，
        // 这里**不能再套一层滚动**（会触发 "infinity maximum height" 崩溃，M532 踩过）。
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(8.dp))
            Text(
                "官方 App 的上下文由服务端管理（窗口 1,015,808 tokens，客户端改不了）。我们走公开 API，" +
                    "窗口大小查不到，所以给一个保守值；聊到阈值附近会自动把早期对话压成摘要。",
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
            )

            Spacer(Modifier.height(16.dp))
            SubSectionLabel("上下文窗口")
            SubCard {
                options.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable {
                                window = option
                                store.contextWindowTokens = option
                                onToast("上下文窗口已设为 ${option / 1000}k")
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "${option / 1000}k tokens",
                            fontSize = 15.sp,
                            color = colors.textPrimary,
                        )
                        Text(
                            if (window == option) "●" else "○",
                            fontSize = 13.sp,
                            color = if (window == option) colors.textPrimary else colors.textSecondary,
                        )
                    }
                }
            }
            Text(
                "不确定选哪个就保持 64k。如果遇到「上下文过长」报错，我们也会自动降到更小的档位。",
                fontSize = 11.sp,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 6.dp),
            )

            Spacer(Modifier.height(20.dp))
            SubSectionLabel("自动压缩")
            SubCard {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("长对话自动压缩", fontSize = 15.sp, color = colors.textPrimary)
                    Text(
                        if (autoCompact) "已开启" else "已关闭",
                        fontSize = 13.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.clickable {
                            autoCompact = !autoCompact
                            store.autoCompact = autoCompact
                            onToast(if (autoCompact) "已开启自动压缩" else "已关闭自动压缩")
                        },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                buildString {
                    append("触发规则：占用达到窗口的 ")
                    append((ContextBudget.COMPACT_RATIO * 100).toInt())
                    append("% 时，把早期对话压成摘要（保留最近 ")
                    append((ContextBudget.KEEP_RECENT_RATIO * 100).toInt())
                    append("% 原文）；超过 ")
                    append((ContextBudget.HARD_RATIO * 100).toInt())
                    append("% 且压缩失败时，会直接丢弃最早的对话，避免请求被服务端拒绝。")
                },
                fontSize = 11.sp,
                lineHeight = 17.sp,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}