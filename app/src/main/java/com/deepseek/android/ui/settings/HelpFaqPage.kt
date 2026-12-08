package com.deepseek.android.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.ui.theme.LocalDsColors

/**
 * M544：**我们自己的「帮助与反馈」**。
 *
 * 以前这一行是 WebView 打开官方 FAQ（`static.deepseek.com/faq/index.html`）——那是别家的帮助页。
 * 现在改成原生常见问题页，只讲本应用真正会遇到的问题（填 Key、401、搜索、导入、上下文压缩…）。
 */
@Composable
fun HelpFaqPage(onBack: () -> Unit) {
    val colors = LocalDsColors.current
    SettingsSubScaffold(title = "帮助与反馈", onBack = onBack) {
        Spacer(Modifier.height(12.dp))
        SubCard {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                FAQS.forEachIndexed { index, (q, a) ->
                    Text(
                        text = "${index + 1}. $q",
                        fontSize = 14.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(top = if (index == 0) 0.dp else 14.dp),
                    )
                    Text(
                        text = a,
                        fontSize = 13.sp,
                        lineHeight = 21.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Text(
                    text = "反馈渠道",
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(top = 18.dp),
                )
                Text(
                    text = "问题与建议请在项目仓库的 Issues 或发布帖下留言；" +
                        "提交时请附上：应用版本号（设置 → 关于 → 检查更新）、Android 版本、" +
                        "以及能复现的操作步骤。",
                    fontSize = 13.sp,
                    lineHeight = 21.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        // M663：联系方式 + 防诈骗提醒（只放公开工作邮箱/仓库/爱发电，不放私人号码）
        Spacer(Modifier.height(16.dp))
        Text(
            text = "联系开发者",
            fontSize = 14.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            modifier = Modifier.padding(top = 4.dp),
        )
        SubCard {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                ContactRow("邮箱", com.deepseek.android.data.SupportLinks.CONTACT_EMAIL)
                if (com.deepseek.android.data.SupportLinks.REPO_URL.isNotBlank()) {
                    ContactRow("GitHub", com.deepseek.android.data.SupportLinks.REPO_URL)
                }
                ContactRow("爱发电", com.deepseek.android.data.SupportLinks.SPONSOR_URL)
            }
        }
        Text(
            text = "作者不会主动向你索要 API Key、验证码或任何转账。任何以「DeepSeek 作者」名义联系你、" +
                "要求提供 Key 或付款的，都是冒充。",
            fontSize = 12.sp,
            lineHeight = 19.sp,
            color = colors.brand,
            modifier = Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp),
        )

        Spacer(Modifier.height(24.dp))
    }
}

/** 常见问题（问答成对，顺序即展示顺序）。 */
private val FAQS: List<Pair<String, String>> = listOf(
    "怎么开始用？" to
        "设置 → 账号管理 → API Key 填你自己的 Key（api.deepseek.com 的 Key 即可）。" +
        "接口余额需要在 DeepSeek 开放平台充值，本应用不代收费用。",
    "提示 401 / 403 怎么办？" to
        "通常是 Key 填错、已失效、或余额不足。先到开放平台确认 Key 与余额；" +
        "如果改了 Key 仍报错，把 Key 删掉重填一次。",
    "提示「网络连接失败（无法解析域名）」？" to
        "本机断网或 DNS 异常。检查网络后重发即可；这类失败只会报错，不会丢历史。",
    "搜索没有结果 / 没有来源？" to
        "需要在输入框下方打开「智能搜索」。部分账号或模型不具备联网能力，此时只会正常回答、不给来源。",
    "怎么导入官方 App 的聊天记录？" to
        "设置 → 数据管理 → 导入聊天记录，选择官方导出的 zip（export_format_version 3）。" +
        "导入只在本机解析，不会上传。",
    "「上下文已压缩」是什么意思？" to
        "长对话超过窗口阈值时，早期内容会被压成摘要继续带着走（入口在「本轮消耗额度」面板）。" +
        "你也可以在那里手动点「立即压缩」，或查看现有摘要。",
    "数据存在哪里？换机会丢吗？" to
        "全部存在应用私有目录（sessions.json 等），卸载即删除。换机前请先在「数据管理」导出，再在新机导入。",
    "为什么回复口吻像官方 App？" to
        "本应用默认使用官方公开的身份提示词（「该助手为DeepSeek，由深度求索公司创造。」），" +
        "以便贴近官方体验；你可以在「预设」里改成自己的身份与附加指令。",
)

/** M663：一行「名称 + 值」，点击用外部 App 打开（邮箱走 mailto，网址走浏览器）。 */
@Composable
private fun ContactRow(label: String, value: String) {
    val colors = LocalDsColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    if (value.isBlank()) return
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                val uri = if (value.contains("@")) "mailto:$value" else value
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(uri))
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
            .padding(vertical = 10.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = colors.textSecondary,
            modifier = Modifier.width(64.dp),
        )
        Text(text = value, fontSize = 13.sp, color = colors.brand)
    }
}