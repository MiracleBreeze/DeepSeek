package com.deepseek.android.ui.onboarding

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.ui.theme.LocalDsColors
import kotlinx.coroutines.delay

/**
 * M664：**首次进入的说明页**（介绍 + 上手 3 步 + 免责声明）。
 *
 * 与上一版的区别：
 * - 补了「三步开始用」的上手说明（原来只有一句"需要 API Key"）；
 * - 免责声明拆得更细（AI 内容、违法用途、Key 泄露、担保、费用）；
 * - **强制阅读 20 秒**：倒计时结束前「同意并继续」不可点（防止有人不看就过）。
 *
 * 顺序：本页 → 填 API Key 向导 → 聊天页。
 * 调试入口：`adb shell am start -n com.deepseek.android/.MainActivity --ez force_intro true`（仅 debug）。
 */
@Composable
fun IntroScreen(onAccept: () -> Unit) {
    val colors = LocalDsColors.current
    var agreed by remember { mutableStateOf(false) }

    // M664：强制阅读 20 秒
    var secondsLeft by remember { mutableIntStateOf(20) }
    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1000L)
            secondsLeft -= 1
        }
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        // 内容区可滚动；底部「同意」区固定，任何屏幕都不会被裁
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.height(48.dp))
            Text(
                "欢迎使用 DeepSeek",
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "一个第三方 DeepSeek 客户端：界面按官方使用习惯重做，代码为独立实现。",
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = colors.textSecondary,
            )

            Spacer(Modifier.height(26.dp))
            Section("这是什么") {
                "• 一个照着 DeepSeek 官方 App 做的第三方客户端：页面布局与动效尽量保持一致，" +
                    "代码为独立实现\n" +
                    "• 默认直连官方 API（api.deepseek.com）：模型能力、联网搜索、文件解析、语音合成都来自官方服务，" +
                    "填上你自己的 API Key 就能用，体验与原版基本一致\n" +
                    "• 模式划分与官方一致：快速模式 = deepseek-flash（日常够用，支持联网搜索）；" +
                    "专家模式 = deepseek-v4-pro（推理更强，暂不支持联网搜索）\n" +
                    "• 完全免费、无内购、无广告、开源（AGPL-3.0）\n" +
                    "• 最推荐的还是官方：官方 App 与官方 API 直接可用，体验最完整；" +
                    "本项目只是把同样的体验做成可以自己换接口的开源客户端\n" +
                    "• 与 DeepSeek 官方没有隶属关系，也不是官方产品"
            }

            Spacer(Modifier.height(22.dp))
            Section("三步开始用") {
                "1. 在 platform.deepseek.com 注册并充值，到「API Keys」创建一个 Key、复制。\n" +
                    "2. 首次进入会引导你填写；也可以随时到「设置 → 账号管理 → API Key」粘贴，" +
                    "再点「测试连接」检查对不对。\n" +
                    "3. 回到对话直接提问：输入框下方可开「深度思考」「智能搜索」，右侧话筒可语音输入。"
            }

            Spacer(Modifier.height(22.dp))
            Section("你的数据在哪里") {
                "• 会话、设置、预设只保存在本机，不上传、不收集\n" +
                    "• 发送给模型的内容会经网络发往你自己配置的接口\n" +
                    "• 卸载应用会删除本机数据，重要内容请先「设置 → 数据管理 → 备份与还原」"
            }

            Spacer(Modifier.height(22.dp))
            Section("免责声明") {
                "• AI 生成内容可能有误，仅供参考，请自行判断；涉及医疗、法律、金融等决策请咨询专业人士\n" +
                    "• 请勿用于违法违规用途，由此产生的后果由使用者自行承担\n" +
                    "• 同一 Key 请勿在不可信的应用或网页里使用，泄露风险自负\n" +
                    "• 模型调用费用由你的 DeepSeek 账户承担，本应用不代收、不抽成\n" +
                    "• 本软件按「现状」提供，不附带任何明示或暗示的担保；作者不对使用后果承担责任"
            }

            Spacer(Modifier.height(20.dp))
        }

        // ---- 底部固定区 ----
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clickable { agreed = !agreed },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = agreed,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(
                        // M666：和按钮统一用品牌蓝（原来用官方绿，导致同屏两个强调色）
                        checkedColor = colors.brandPrimary,
                        uncheckedColor = colors.textSecondary,
                    ),
                )
                Text(
                    "我已阅读并同意上述说明",
                    fontSize = 14.sp,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onAccept,
                enabled = agreed && secondsLeft <= 0,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    // M666：全 App 的 CTA 都是品牌蓝 #426EFE，这里原来错用了 Material primary(#004CA7)
                    containerColor = colors.brandPrimary,
                    contentColor = Color.White,
                ),
            ) {
                Text(
                    text = if (secondsLeft > 0) "请阅读说明（${secondsLeft}s）" else "同意并继续",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun Section(title: String, body: () -> String) {
    val colors = LocalDsColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
        Text(body(), fontSize = 13.sp, lineHeight = 21.sp, color = colors.textSecondary)
    }
}