package com.deepseek.android.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.core.backend.official.OfficialApi
import com.deepseek.android.data.ApiKeyStore
import com.deepseek.android.ui.components.DsTextField
import com.deepseek.android.ui.theme.LocalDsColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * M661：**给"连 API 都没接过"的小白用的 4 步引导**。
 *
 * 从两处进入：
 * - 首启向导（填 Key 那页下方的「还没有 API Key？」）；
 * - 设置 → 账号管理 → API Key 弹窗里的「第一次用？」。
 *
 * 自带「测试连接」：直接打 `/user/balance`，把 401（Key 错）/ 402（余额不足）翻成中文，
 * 这样用户不会拿着一个错误 Key 去聊天、只看到一句 401。
 */
@Composable
fun ApiKeyGuideDialog(onDismiss: () -> Unit) {
    val colors = LocalDsColors.current
    val context = LocalContext.current
    val keyStore = remember { ApiKeyStore(context) }
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(keyStore.officialKey.orEmpty()) }
    var testing by remember { mutableStateOf(false) }
    var resultText by remember { mutableStateOf<String?>(null) }
    var resultOk by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("第一次用？按这 4 步走", fontSize = 17.sp, fontWeight = FontWeight.Medium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Step(1, "打开开放平台注册", "浏览器打开 platform.deepseek.com，用手机号或邮箱注册（和聊天 App 的账号不是一回事）。")
                Step(2, "充值一点余额", "在「充值」里充几块钱就够用很久。不充值会提示余额不足（402）。")
                Step(3, "创建 API Key 并复制", "进入「API Keys」→ 创建 → Key 只显示一次，马上复制。")
                Step(4, "粘贴到这里并测试", "粘贴后点下面的「测试连接」，能读到余额就说明配好了。")

                Spacer(Modifier.height(12.dp))
                DsTextField(
                    value = key,
                    onValueChange = { key = it; resultText = null },
                    placeholder = "sk-...",
                )
                Spacer(Modifier.height(6.dp))
                Row {
                    TextButton(onClick = {
                        openUrl(context, "https://platform.deepseek.com/api_keys")
                    }) { Text("打开申请页面") }
                    TextButton(onClick = {
                        val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                        val text = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                        if (text.startsWith("sk-")) {
                            key = text
                            resultText = null
                        } else {
                            resultText = "剪贴板里没有 sk- 开头的 Key"
                            resultOk = false
                        }
                    }) { Text("从剪贴板填入") }
                }

                resultText?.let {
                    Text(
                        text = it,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = if (resultOk) colors.textPrimary else colors.brand,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !testing,
                onClick = {
                    testing = true
                    scope.launch {
                        val (ok, message) = withContext(Dispatchers.IO) { OfficialApi.testKey(key.trim()) }
                        resultOk = ok
                        resultText = message
                        if (ok) keyStore.officialKey = key.trim()
                        testing = false
                    }
                },
            ) { Text(if (testing) "测试中…" else "测试连接") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("稍后再说") }
        },
    )
}

@Composable
private fun Step(index: Int, title: String, body: String) {
    val colors = LocalDsColors.current
    Row(Modifier.padding(top = 10.dp)) {
        Text("$index.", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.brand)
        Column(Modifier.padding(start = 8.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
            Text(body, fontSize = 12.sp, lineHeight = 18.sp, color = colors.textSecondary)
        }
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
