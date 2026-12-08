package com.deepseek.android.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.R
import com.deepseek.android.ui.theme.LocalDsColors

/**
 * 账号管理（官方实测 `re/orig_account.xml`）：
 * 账户[手机号 / 微信]、未成年人模式、安全[登录设备管理]、底部居中「注销账号」。
 */
/**
 * 服务协议（官方实测 `re/orig_agreement.xml`）：一页 5 行，每行右侧 chevron。
 * 用户协议 / 隐私政策 / 第三方信息共享清单 / 个人信息收集清单 / 应用权限。
 */

/**
 * M544：**我们自己的《使用协议》**。
 *
 * 以前这里挂的是官方 5 个法律文件（`cdn.deepseek.com/policies/` 下那几份），那不是我们的协议，
 * 而且会把用户导向别家的法律文本。现在改成原生文本页，写清：
 * 本地运行 / 免费 / 不收集数据 / 非官方 / API Key 与费用 / 开源许可（AGPL-3.0 + 第三方 Apache-2.0）。
 */
@Composable
fun AgreementPage(onBack: () -> Unit) {
    val colors = LocalDsColors.current
    SettingsSubScaffold(title = "服务协议", onBack = onBack) {
        Spacer(Modifier.height(12.dp))
        SubCard {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                AgreementSection(
                    colors = colors,
                    title = "一、关于本应用",
                    body = "DeepSeek 是一个**本地运行**的 DeepSeek API 客户端：界面与交互参考官方 App，" +
                        "但**不是官方应用**，与深度求索公司没有隶属或合作关系；DeepSeek 名称与模型归深度求索公司所有。\n" +
                        "对话由你**自己填写的 API Key** 直连接口（默认 api.deepseek.com），本应用不提供任何中转服务器。",
                )
                AgreementSection(
                    colors = colors,
                    title = "二、免费与费用",
                    body = "本应用**完全免费**：无内购、无订阅、无广告，我们不对软件本身收取任何费用。\n" +
                        "调用 API 产生的**接口费用由你与接口提供方直接结算**（例如在 DeepSeek 开放平台充值），本应用不代收、不抽成。",
                )
                AgreementSection(
                    colors = colors,
                    title = "三、数据与隐私",
                    body = "你的会话、预设、附件路径等**只保存在本机**（应用私有目录），我们不上传、不收集、不统计。\n" +
                        "唯一的对外请求是：你主动发起的对话请求、以及你主动登录官方账号/打开官方页面时的请求。\n" +
                        "卸载应用即删除本地数据；需要保留请先用「设置 → 数据管理 → 导出」。",
                )
                AgreementSection(
                    colors = colors,
                    title = "四、开源许可",
                    body = "本项目以 **AGPL-3.0** 发布：任何人分发本软件或其修改版，必须同样以 AGPL-3.0 开源并提供完整源码；" +
                        "通过修改版提供网络服务的，也必须向使用者提供源码。\n" +
                        "第三方组件：AndroidX / Jetpack Compose（Apache-2.0）、OkHttp（Apache-2.0）、" +
                        "kotlinx.serialization 与 Kotlin 标准库（Apache-2.0）。\n" +
                        "完整协议文本：https://www.gnu.org/licenses/agpl-3.0.txt",
                )
                AgreementSection(
                    colors = colors,
                    title = "五、使用限制与免责",
                    body = "不得将本应用用于违法用途，或规避接口提供方的使用条款与额度限制。\n" +
                        "AI 生成内容可能不准确，仅供参考；因使用本应用产生的任何后果由使用者自行承担。",
                )
                Text(
                    text = "最后更新：2026-11-28",
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** 协议页的一段：加粗小标题 + 正文（正文支持 `**加粗**` 的极简解析）。 */
@Composable
private fun AgreementSection(
    colors: com.deepseek.android.ui.theme.DsColors,
    title: String,
    body: String,
) {
    Text(
        text = title,
        fontSize = 14.sp,
        lineHeight = 22.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        color = colors.textPrimary,
        modifier = Modifier.padding(top = if (title.startsWith("一")) 0.dp else 14.dp),
    )
    Text(
        text = rememberSimpleBold(body),
        fontSize = 13.sp,
        lineHeight = 21.sp,
        color = colors.textSecondary,
        modifier = Modifier.padding(top = 6.dp),
    )
}

/** 把 `**xxx**` 解析成加粗片段（协议文案里只用到这一种标记）。 */
private fun rememberSimpleBold(text: String): androidx.compose.ui.text.AnnotatedString =
    androidx.compose.ui.text.buildAnnotatedString {
        var rest = text
        while (true) {
            val i = rest.indexOf("**")
            if (i < 0) { append(rest); break }
            val j = rest.indexOf("**", i + 2)
            if (j < 0) { append(rest); break }
            append(rest.substring(0, i))
            withStyle(
                androidx.compose.ui.text.SpanStyle(
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                ),
            ) { append(rest.substring(i + 2, j)) }
            rest = rest.substring(j + 2)
        }
    }

@Composable
fun AccountManagementPage(
    onBack: () -> Unit,
    onToast: (String) -> Unit,
    onOpenDevices: () -> Unit = {},
    onOpenMinor: () -> Unit = {},
    onOpenDeleteAccount: () -> Unit = {},
) {
    val colors = LocalDsColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val store = remember { com.deepseek.android.data.OfficialAccountStore.get(context) }
    var refresh by remember { mutableStateOf(0) }
    var chatToken by remember { mutableStateOf(store.chatToken) }
    var name by remember { mutableStateOf(store.chatName) }
    var avatarUrl by remember { mutableStateOf(store.chatAvatar) }
    var mobile by remember { mutableStateOf(store.chatMobile) }
    var platformToken by remember { mutableStateOf(store.platformToken) }
    var confirmPlatformLogin by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf("") }
    var lastImportAt by remember { mutableStateOf(store.lastImportAt) }
    var lastExportDate by remember { mutableStateOf(store.lastExportDate) }
    var chatActions by remember { mutableStateOf(false) }
    var platformActions by remember { mutableStateOf(false) }
    // M479：官方接口的 API Key 挪到账号管理里（第三方接口页只放第三方）
    val apiKeys = remember { com.deepseek.android.data.ApiKeyStore(context) }
    var keyEditing by remember { mutableStateOf(false) }
    // M661：小白引导（4 步拿 Key + 测试连接）
    var showKeyGuide by remember { mutableStateOf(false) }
    var keyVersion by remember { mutableStateOf(0) }
    var keyInput by remember { mutableStateOf("") }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var balance by remember { mutableStateOf<com.deepseek.android.core.backend.official.OfficialApi.Balance?>(null) }
    var avatarBmp by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    val login = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        // M464：登录 Activity 在 :web 进程，token 通过 Intent 结果带回，这里在主进程落库
        val data = res.data
        val token = data?.getStringExtra("token")
        if (res.resultCode == android.app.Activity.RESULT_OK && !token.isNullOrEmpty()) {
            val target = data.getStringExtra("target") ?: "chat"
            if (target == "platform") {
                store.platformToken = token
            } else {
                store.chatToken = token
                store.chatName = data.getStringExtra("name")
                store.chatAvatar = data.getStringExtra("avatar")
                store.chatMobile = data.getStringExtra("mobile")
            }
            onToast(if (target == "platform") "开放平台已登录" else "官方 App 已登录")
        }
        refresh++
    }

    // M469：用量/充值页在 :web 里，若网页会话已登录会把平台 token 带回来，账号页据此显示「已登录开放平台」
    val openPlatformWeb = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        res.data?.getStringExtra("platform_token")?.takeIf { it.isNotEmpty() }?.let {
            store.platformToken = it
            platformToken = it
        }
        refresh++
    }

    // M472：真正退出开放平台（清 :web 里平台的 localStorage + cookie）
    val logoutPlatform = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            store.clearPlatform()
            platformToken = null
            refresh++
            onToast("已退出开放平台")
        }
    }

    // 每次回到本页（登录/退出/刷余额后 refresh 变化）重新读登录态与余额
    androidx.compose.runtime.LaunchedEffect(refresh) {
        platformToken = store.platformToken
        balance = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.deepseek.android.core.backend.official.OfficialApi.balance(
                com.deepseek.android.data.ApiKeyStore(context).effectiveKey(),
            )
        }
    }

    // M648：导入原版聊天记录 —— 选官方导出的 zip（不再用账号 token 拉站内接口）
    val importPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null || importing) return@rememberLauncherForActivityResult
        importing = true
        progressText = "导入中…"
        runHistoryImport(
            context,
            { context.contentResolver.openInputStream(uri) ?: error("无法读取所选文件") },
        ) { msg ->
            importing = false
            onToast(msg)
            com.deepseek.android.data.SessionStoreBus.bump()
        }
    }
    fun openLogin(target: String) {
        login.launch(
            android.content.Intent(context, com.deepseek.android.ui.account.WebLoginActivity::class.java)
                .putExtra("target", target),
        )
    }

    SettingsSubScaffold(
        title = "账号管理",
        onBack = onBack,
    ) {
        Spacer(Modifier.height(12.dp))
        // M544：两个登录入口各自**只干什么**要说清（用户明确要求）：
        // 官方 App 登录 = 同步头像 / 导入聊天记录；开放平台登录 = 充值、查看用量与账单。
        Text(
            text = "开放平台登录只用于充值、查看用量与账单；本 App 不使用官方账号凭证访问任何站内接口。" +
                "两者都不影响对话：对话走你自己填写的 API Key。",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = LocalDsColors.current.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        SubSectionLabel("账号")
        SubCard {
            // M648：原「官方 App 登录」已移除（它用账号 token 访问 chat.deepseek.com 站内接口，
            // 属于冒用官方客户端身份；该账号已被封一年）。这里只保留本机说明。
            SubRow("本机账号", "不联网 · 数据只在本机", chevron = false)
            SubRow(
                title = "开放平台",
                value = if (platformToken == null) "未登录 · 点击登录" else "已登录 · 点击退出",
                chevron = false,
            ) {
                if (platformToken == null) {
                    // 用户提醒：开放平台登录会挤掉其它设备/网页端的登录，先确认再登
                    confirmPlatformLogin = true
                } else {
                    platformActions = true
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        SubSectionLabel("API 计费")
        SubCard {
            SubRow(
                title = "余额（API Key）",
                value = balance?.let { "${it.total} ${it.currency}" } ?: "读取中…",
            ) {
                // M469：点余额 → 官方「用量信息」页（累计消费、按天/按 Key 用量）
                if (platformToken == null) {
                    confirmPlatformLogin = true
                } else {
                    openPlatformWeb.launch(
                        android.content.Intent(context, com.deepseek.android.ui.account.RechargeActivity::class.java)
                            .putExtra("path", "/usage"),
                    )
                }
            }
            SubRow(
                title = "充值（开放平台）",
                value = if (platformToken == null) "需先登录开放平台" else "支付宝/微信二维码",
            ) {
                if (platformToken == null) {
                    confirmPlatformLogin = true
                } else {
                    openPlatformWeb.launch(
                        android.content.Intent(context, com.deepseek.android.ui.account.RechargeActivity::class.java)
                            .putExtra("path", "/top_up"),
                    )
                }
            }
            SubRow(
                title = "API Key",
                value = run {
                    keyVersion
                    if (apiKeys.usingBuiltIn()) "内置（未自定义）" else apiKeys.masked()
                },
            ) { keyInput = ""; keyEditing = true }
        }
        // M478：把两套凭证讲清楚，避免「余额能看、平台却显示未登录」的困惑
        Text(
            text = "对话和余额用的是 API Key（api.deepseek.com）；充值、用量、账单需要另外登录开放平台网页。" +
                "两者是独立的。",
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = LocalDsColors.current.textSecondary,
            modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 10.dp),
        )
        Spacer(Modifier.height(28.dp))
        SubSectionLabel("数据")
        SubCard {
            val importValue = if (importing) "导入中…" else "选择官方导出的 zip"
            SubRow(title = "导入原版聊天记录", value = importValue) {
                if (!importing) {
                    importPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                }
            }
        }
        // M472：登录/退出入口合并到上面的账号卡（点头像/开放平台），不再单独占一段
        Spacer(Modifier.height(24.dp))
    }

    if (showKeyGuide) {
        ApiKeyGuideDialog(onDismiss = { showKeyGuide = false })
    } 
    if (keyEditing) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { keyEditing = false },
            title = { Text("DeepSeek API Key", fontSize = 17.sp) },
            text = {
                Column {
                    Text(
                        "对话和余额用它（api.deepseek.com）。" +
                            "点「获取 API Key」会打开官方开放平台的密钥页：在那里创建/复制 Key，回来点「从剪贴板填入」。",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = LocalDsColors.current.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    com.deepseek.android.ui.components.DsTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        placeholder = "sk-...",
                    )
                    Spacer(Modifier.height(10.dp))
                    Row {
                        androidx.compose.material3.TextButton(onClick = {
                            // M480：API Key 页需要开放平台登录；没登录先引导登录
                            if (platformToken == null) {
                                keyEditing = false
                                confirmPlatformLogin = true
                                onToast("获取 API Key 需要先登录开放平台")
                            } else {
                                context.startActivity(
                                    android.content.Intent(context, com.deepseek.android.ui.account.RechargeActivity::class.java)
                                        .putExtra("path", "/api_keys")
                                        .putExtra("pc", false),
                                )
                            }
                        }) { Text("获取 API Key") }
                        androidx.compose.material3.TextButton(onClick = {
                            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                            val text = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                                ?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                            if (text.startsWith("sk-")) {
                                keyInput = text
                                onToast("已从剪贴板填入")
                            } else {
                                onToast("剪贴板里没有 API Key")
                            }
                        }) { Text("从剪贴板填入") }
                    androidx.compose.material3.TextButton(onClick = { keyEditing = false; showKeyGuide = true }) { Text("第一次用？看 4 步") }
                    }
                    Text(
                        "官方接口固定用：快速 = deepseek-flash，专家 = deepseek-v4-pro。",
                        fontSize = 11.sp,
                        color = LocalDsColors.current.textSecondary,
                    )
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val key = keyInput.trim()
                    apiKeys.officialKey = key.ifBlank { null }
                    keyVersion++
                    keyEditing = false
                    onToast(if (key.isBlank()) "已恢复内置 Key" else "已保存 API Key")
                    if (key.startsWith("sk-")) {
                        scope.launch {
                            val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                com.deepseek.android.core.backend.openai.ModelListApi.fetch(
                                    com.deepseek.android.BuildConfig.API_BASE_URL,
                                    key,
                                )
                            }
                            when (r) {
                                is com.deepseek.android.core.backend.openai.ModelListApi.Result.Ok ->
                                    onToast("Key 可用，模型 ${r.models.size} 个")
                                is com.deepseek.android.core.backend.openai.ModelListApi.Result.Error ->
                                    onToast("Key 验证失败：${r.message}")
                            }
                        }
                    }
                }) { Text("保存") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { keyEditing = false }) { Text("取消") }
            },
        )
    }

    if (importing) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {},
            title = { Text("正在导入聊天记录", fontSize = 17.sp) },
            text = { Text(progressText, fontSize = 14.sp) },
            confirmButton = {},
        )
    }


    if (platformActions) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { platformActions = false },
            title = { Text("开放平台", fontSize = 17.sp) },
            text = { Text("当前已登录。退出会同时清掉本机网页端的平台会话。", fontSize = 14.sp) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    platformActions = false
                    logoutPlatform.launch(
                        android.content.Intent(context, com.deepseek.android.ui.account.PlatformLogoutActivity::class.java),
                    )
                }) { Text("退出登录") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { platformActions = false }) { Text("取消") }
            },
        )
    }

    if (confirmPlatformLogin) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmPlatformLogin = false },
            title = { Text("登录开放平台？", fontSize = 17.sp) },
            text = {
                Text(
                    "同账号在开放平台的网页登录可能互相挤掉（其它设备的平台页面会被登出）。" +
                        "这里登录只用于余额/充值/账单，不影响官方 App 的登录。",
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmPlatformLogin = false
                    openLogin("platform")
                }) { Text("继续登录") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmPlatformLogin = false }) { Text("取消") }
            },
        )
    }
}

/** M464：已登录时顶部的头像 + 名称 + 脱敏手机号。 */
@Composable
private fun AccountHeader(name: String?, mobile: String?, avatar: android.graphics.Bitmap?) {
    val colors = LocalDsColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(colors.hairline),
            contentAlignment = Alignment.Center,
        ) {
            if (avatar != null) {
                Image(
                    bitmap = avatar.asImageBitmap(),
                    contentDescription = "头像",
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.width(40.dp).height(40.dp),
                )
            } else {
                Text("头", fontSize = 14.sp, color = colors.textSecondary)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = name ?: "已登录",
                fontSize = 16.sp,
                color = colors.textPrimary,
            )
            if (mobile != null) {
                Text(
                    text = mobile,
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/**
 * 我共享的链接（官方实测 `re/r81_official_shared_links.png`）：
 * 顶部标题 + 返回，下面是**卡片列表**：每张卡第一行标题（会话标题），第二行灰色「共享于2026/11/17」，
 * 右侧一个「⋮」更多按钮（官方点击后的菜单未采到）。
 *
 * clone 没有分享服务端，永远不会有共享记录，所以列表恒为空；空态文案为**推断**（官方空态未采到）。
 */
/**
 * 注销账号（官方实测 `re/r74_official_delete_account.png`）：
 * 无标题、居中粗体「确认注销我的账号？」+ 四组「粗体小标题 + 灰色正文」，
 * 底部整宽**白底红字**胶囊「注销我的账号」。
 */
@Composable
fun AccountDeletionPage(onBack: () -> Unit, onToast: (String) -> Unit) {
    val colors = LocalDsColors.current
    SettingsSubScaffold(
        title = "",
        onBack = onBack,
        // 官方把「注销我的账号」白底红字胶囊固定在页面底部
        footer = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 28.dp)
                    .height(56.dp)
                    .background(Color.White, RoundedCornerShape(percent = 50))
                    .border(1.dp, colors.hairline, RoundedCornerShape(percent = 50))
                    .clickable { onToast("本地版本没有云端账号，无需注销") },
                contentAlignment = Alignment.Center,
            ) {
                Text("注销我的账号", fontSize = 18.sp, color = Color(0xFFEF4444))
            }
        },
    ) {
        Text(
            text = "确认注销我的账号？",
            fontSize = 25.sp,
            lineHeight = 34.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 29.dp, bottom = 28.dp),
        )
        DeletionBlock(
            title = "服务将无法访问",
            body = "账号一经注销，你将无法访问 DeepSeek 的所有服务，包括对话服务和开放平台。",
        )
        DeletionBlock(
            title = "历史对话将被删除",
            body = "当前账号在 APP 和网页端的所有历史对话将会被永久删除，无法找回。",
        )
        DeletionBlock(
            title = "充值余额无法恢复",
            body = "如您的开放平台账户中尚有未消费的充值余额，注销即视为放弃金额。",
        )
        DeletionBlock(
            title = "请勿频繁重复注销",
            body = "频繁重复注销可能会被系统判定为异常行为，导致账号受限或永久封禁。",
        )
    }
}

@Composable
private fun DeletionBlock(title: String, body: String) {
    val colors = LocalDsColors.current
    // 官方正文左边距 99px（36dp）
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 12.dp)) {
        Text(
            text = title,
            fontSize = 18.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(8.dp))
        Text(text = body, fontSize = 15.sp, lineHeight = 22.sp, color = colors.textSecondary)
    }
}

/**
 * 数据管理。
 *
 * M417（用户要求）：**删掉**「数据用于优化体验」开关行 + 下面那段隐私说明；
 * 把「我共享的链接」换成**导入聊天记录**入口。
 * 现在这张页只有三行：导入聊天记录 / 导出所有历史对话 / 删除所有历史对话。
 */
@Composable
fun DataManagementPage(
    onBack: () -> Unit,
    onToast: (String) -> Unit,
    onImport: () -> Unit = {},
    onExport: () -> Unit = {},
    onDeleteAll: () -> Unit = {},
    onBackup: () -> Unit = {},
) {
    val colors = LocalDsColors.current
    var confirmDelete by remember { mutableStateOf(false) }
    SettingsSubScaffold(title = "数据管理", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        SubCard {
            SubRow("导入聊天记录") { onImport() }
        }
        Spacer(Modifier.height(28.dp))
        SubCard {
            SubRow("导出所有历史对话") { onExport() }
            // M647：备份与还原（可按项选择）
            SubRow("备份与还原") { onBackup() }
        }
        Spacer(Modifier.height(28.dp))
        SubCard {
            SubRow("删除所有历史对话") { confirmDelete = true }
        }
    }

    if (confirmDelete) {
        // 官方实测（用户截图 2026-11-23）：卡片 797×671px、红按钮 663×123px、标题两行 + 灰副标题 + 文字取消。
        // 注意：**对话框窗口里的 dp 是按 3.0 密度渲染的**（页面本身是 2.75），
        // 所以这里的 dp 值 = 官方 px ÷ 3.0（291dp 会渲染成 873px，比官方大一圈就是踩了这个坑）。
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { confirmDelete = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = colors.dialogBg,
                    // 官方实测中心 = 屏幕中心 + 27px（9.8dp@2.75 ≈ 9dp@3.0）；用 3.0 密度换算后
                    // 这里**不加 offset** 正好落在 1227px（盒子本身居中）
                    modifier = Modifier.width(266.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 22.dp, end = 22.dp, top = 19.dp, bottom = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "删除后，所有对话将都被清空且无法找回",
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(9.dp))
                        Text(
                            text = "由对话生成的分享链接也将失效",
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(24.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(41.dp)
                                .background(Color(0xFFF5273A), RoundedCornerShape(percent = 50))
                                .clickable {
                                    confirmDelete = false
                                    onDeleteAll()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("删除所有对话", fontSize = 15.sp, color = Color.White)
                        }
                        Spacer(Modifier.height(22.dp))
                        Text(
                            text = "取消",
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            color = colors.textSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { confirmDelete = false },
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 个性化（官方实测 `re/orig_personalize.xml`）：只有一项「思考内容自动折叠」开关，
 * 说明文案 `thinking_auto_fold_desc = 开启后，思考结束后将自动折叠思考内容`。
 */
@Composable
fun PersonalizationPage(
    onBack: () -> Unit,
    autoFold: Boolean,
    onToggle: (Boolean) -> Unit,
    progressNotify: Boolean,
    onToggleProgressNotify: (Boolean) -> Unit,
    onOpenNotifySettings: () -> Unit,
) {
    val colors = LocalDsColors.current
    // M680：开关开着、系统里却没给权限时，给一个能直接过去的入口（不然用户以为坏了）。
    // 从系统设置改完回来（ON_RESUME）要重新查一次，否则提示会一直挂着。
    val notifyContext = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var notifyTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) notifyTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationAllowed = remember(notifyTick, progressNotify) {
        com.deepseek.android.notify.ChatProgressNotifier(notifyContext).canPost()
    }
    SettingsSubScaffold(title = "个性化", onBack = onBack) {
        // M152：官方卡片顶 257px(93dp)、标题→卡片间距 64px(23dp)、行内左内边距 16dp
        Spacer(Modifier.height(2.dp))
        SubCard {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("思考内容自动折叠", fontSize = 16.sp, color = colors.textPrimary)
                Spacer(Modifier.weight(1f))
                Switch(
                    checked = autoFold,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF00B747),
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = colors.borderMuted,
                    ),
                )
            }
            Text(
                text = "开启后，思考结束后将自动折叠思考内容",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.textSecondary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp),
            )
        }

        // M680：通知栏实时对话进度
        Spacer(Modifier.height(16.dp))
        SubCard {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("对话进度通知", fontSize = 16.sp, color = colors.textPrimary)
                Spacer(Modifier.weight(1f))
                com.deepseek.android.ui.components.DsSwitch(
                    checked = progressNotify,
                    onCheckedChange = onToggleProgressNotify,
                )
            }
            Text(
                text = "生成回答时在通知栏显示实时字数与用时，切到别的应用也能看到进度；生成完自动收起。",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.textSecondary,
                modifier = Modifier.padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = if (progressNotify && !notificationAllowed) 2.dp else 16.dp,
                ),
            )
            if (progressNotify && !notificationAllowed) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "系统里还没允许本应用发通知",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.TextButton(onClick = onOpenNotifySettings) {
                        Text("去开启")
                    }
                }
            }
        }

        // M668：聊天背景（全局）
        Spacer(Modifier.height(16.dp))
        ChatBackgroundCard()
    }
}

/**
 * M668：聊天背景设置卡片（全局生效）。
 * 只存一张图到私有目录，遮罩强度/模糊写进设置；备份勾「设置」时会带上 files/chat_bg.jpg。
 */
@Composable
private fun ChatBackgroundCard() {
    val colors = LocalDsColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val store = remember { com.deepseek.android.data.ChatBackgroundStore(context) }
    var version by remember { androidx.compose.runtime.mutableIntStateOf(store.version) }
    var dim by remember { androidx.compose.runtime.mutableIntStateOf(store.dim) }
    var blurAmount by remember { androidx.compose.runtime.mutableIntStateOf(store.blurAmount) }
    var immersive by remember { androidx.compose.runtime.mutableStateOf(store.immersive) }

    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = store.import(uri)
        version = store.version
        com.deepseek.android.ui.components.DsToast.show(if (ok) "背景已更新" else "这张图片读取失败")
    }

    val bitmap = remember(version) {
        if (store.has()) android.graphics.BitmapFactory.decodeFile(store.file.absolutePath) else null
    }

    SubCard {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("聊天背景", fontSize = 16.sp, color = colors.textPrimary)
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (bitmap != null) "已设置" else "未设置",
                    fontSize = 14.sp,
                    color = colors.textSecondary,
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier
                            .width(56.dp)
                            .height(40.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                }
                androidx.compose.material3.TextButton(onClick = { picker.launch("image/*") }) {
                    Text(if (bitmap != null) "更换图片" else "选择图片")
                }
                if (bitmap != null) {
                    androidx.compose.material3.TextButton(onClick = {
                        store.clear()
                        version = store.version
                    }) { Text("恢复默认") }
                }
            }

            if (bitmap == null) {
                Text(
                    text = "选一张图片作为所有会话的背景。建议用浅色、低对比的图，正文更清楚；也可以开启模糊。",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            } else {
                Spacer(Modifier.height(6.dp))
                Text("遮罩强度 $dim%", fontSize = 13.sp, color = colors.textSecondary)
                androidx.compose.material3.Slider(
                    value = dim.toFloat(),
                    onValueChange = {
                        dim = it.toInt()
                        store.dim = dim
                    },
                    valueRange = 0f..80f,
                    // M668：和全 App 品牌蓝统一（Material 默认是 #004CA7 深藏蓝）
                    colors = androidx.compose.material3.SliderDefaults.colors(
                        thumbColor = colors.brandPrimary,
                        activeTrackColor = colors.brandPrimary,
                        inactiveTrackColor = colors.borderMuted,
                    ),
                )
                // M672：部分 ROM 会在状态栏位置画底色，背景图透不上去 → 提供"隐藏状态栏"选项
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("全屏显示背景", fontSize = 14.sp, color = colors.textPrimary)
                        Text(
                            "隐藏状态栏，让背景图铺到屏幕最顶（部分机型状态栏会盖住图片）",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = colors.textSecondary,
                        )
                    }
                    com.deepseek.android.ui.components.DsSwitch(
                        checked = immersive,
                        onCheckedChange = {
                            immersive = it
                            store.immersive = it
                        },
                    )
                }
                Spacer(Modifier.height(6.dp))
                // M670：模糊改成可调强度（0 = 不模糊）
                Text("模糊强度 $blurAmount%", fontSize = 13.sp, color = colors.textSecondary)
                androidx.compose.material3.Slider(
                    value = blurAmount.toFloat(),
                    onValueChange = {
                        blurAmount = it.toInt()
                        store.blurAmount = blurAmount
                    },
                    valueRange = 0f..100f,
                    colors = androidx.compose.material3.SliderDefaults.colors(
                        thumbColor = colors.brandPrimary,
                        activeTrackColor = colors.brandPrimary,
                        inactiveTrackColor = colors.borderMuted,
                    ),
                )
            }
        }
    }
}