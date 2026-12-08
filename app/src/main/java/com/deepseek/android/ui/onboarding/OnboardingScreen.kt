package com.deepseek.android.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.data.ApiKeyStore
import com.deepseek.android.ui.theme.LocalDsColors
import androidx.compose.ui.platform.LocalContext

/**
 * M545：**首启向导（普通模式）**。
 *
 * 目标：第一次装上就能用 —— 只要一个自己的 API Key，不要求任何官方账号登录。
 * 顺手把「本地运行 / 免费 / 不收集数据 / 非官方」讲清楚（用户明确要求写在显眼处）。
 *
 * 页尾有个不显眼的「启用高级功能」开关：打开后才会出现
 * 「第三方接口 / 预设 / 上下文管理」以及对话里的「立即压缩」。
 */
@Composable
fun OnboardingScreen(
    onFinish: (advancedMode: Boolean) -> Unit,
) {
    val colors = LocalDsColors.current
    val context = LocalContext.current
    val keyStore = remember { ApiKeyStore(context) }
    var key by remember { mutableStateOf(keyStore.officialKey.orEmpty()) }
    // M661：小白 4 步引导弹窗
    var showGuide by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.pageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Spacer(Modifier.height(48.dp))
        Text(
            text = "DeepSeek",
            fontSize = 30.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "一个本地运行的 DeepSeek API 客户端。界面参考官方 App，但不是官方应用。",
            fontSize = 14.sp,
            lineHeight = 21.sp,
            color = colors.textSecondary,
        )

        Spacer(Modifier.height(28.dp))
        Text("填一个你自己的 API Key 就能开始", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = key,
            onValueChange = { key = it.trim() },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("sk-…（api.deepseek.com 的 Key）", fontSize = 14.sp, color = colors.textSecondary) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            shape = RoundedCornerShape(12.dp),
        )

        // M661：给「连 API 都不会接」的用户一条明路
        androidx.compose.material3.TextButton(
            onClick = { showGuide = true },
            modifier = Modifier.padding(top = 2.dp),
        ) { Text("还没有 API Key？点这里看 4 步教程", fontSize = 13.sp) }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "Key 只保存在本机；对话会直接发往它对应的接口。充值/用量请到 DeepSeek 开放平台，本应用不代收费用。",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = colors.textSecondary,
        )

        Spacer(Modifier.height(24.dp))
        Box4 {
            Text("关于这个应用", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "• 完全免费，无内购、无订阅、无广告\n" +
                    "• 本地运行：会话只存在本机，不上传、不收集\n" +
                    "• 非官方客户端，与 DeepSeek 官方无隶属关系\n" +
                    "• 开源：AGPL-3.0（可在「设置 → 服务协议」查看全文）",
                fontSize = 13.sp,
                lineHeight = 21.sp,
                color = colors.textSecondary,
            )
        }

        Spacer(Modifier.height(28.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("启用高级功能", fontSize = 14.sp, color = colors.textPrimary)
                Text(
                    "第三方接口、自定义预设、上下文管理（高级用户再用）",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            DsSwitch(checked = advanced, onCheckedChange = { advanced = it })
        }

        Spacer(Modifier.height(24.dp))
        TextButton(
            onClick = {
                // 只保存用户真的填了的 Key；空着也能进（后面在设置里再填）
                keyStore.officialKey = key.takeIf { it.isNotBlank() }
                onFinish(advanced)
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = if (key.isBlank()) "稍后再填，先进入" else "开始使用",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    if (showGuide) {
        com.deepseek.android.ui.settings.ApiKeyGuideDialog(onDismiss = { showGuide = false })
    } 
        Spacer(Modifier.height(40.dp))
    }
}

/** 一段说明的容器（圆角灰底），避免每段都手写一遍修饰符。 */
@Composable
private fun Box4(content: @Composable () -> Unit) {
    val colors = LocalDsColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceMuted, RoundedCornerShape(12.dp))
            .padding(14.dp),
    ) {
        content()
    }
}