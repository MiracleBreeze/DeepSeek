package com.deepseek.android.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Api
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.R
import com.deepseek.android.data.SessionStore
import com.deepseek.android.data.SettingsStore
import com.deepseek.android.ui.theme.DsSize
import com.deepseek.android.ui.theme.DsgoogTheme
import com.deepseek.android.ui.theme.rememberDsAdaptive
import com.deepseek.android.ui.components.DsAlertDialog
import com.deepseek.android.ui.theme.LocalDsColors
import com.deepseek.android.ui.theme.LocalDsType
import com.deepseek.android.ui.theme.applyWindowTheme
import com.deepseek.android.ui.theme.fontStepToScale
import com.deepseek.android.ui.theme.FONT_STEP_COUNT
import com.deepseek.android.ui.theme.isSystemDark
import com.deepseek.android.ui.theme.resolveColorMode
import kotlin.math.roundToInt

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = SettingsStore(this)
        val dark = resolveColorMode(settings.themeMode, isSystemDark(this))
        // M132：设置页窗口底色用 settingsPageBg（官方顶部 #F8F8F8 / 深色 #1E1E1E）
        applyWindowTheme(
            this,
            dark,
            background = if (dark) com.deepseek.android.ui.theme.DarkDsColors.settingsPageBg else com.deepseek.android.ui.theme.LightDsColors.settingsPageBg,
        )
        // M142：Splash 退出后会覆盖窗口底色，首帧后再设一次状态栏/窗口底色
        window.decorView.post {
            val bg = (if (dark) com.deepseek.android.ui.theme.DarkDsColors else com.deepseek.android.ui.theme.LightDsColors).settingsPageBg
            @Suppress("DEPRECATION")
            window.statusBarColor = bg.toArgb()
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bg.toArgb()))
        }
        setContent {
            // M262：与 MainActivity 保持一致 —— 「跟随系统」ON 时 UI 倍率必须是 1（直用系统 fontScale）。
            // 之前这里无条件用档位倍率，导致 跟随系统=ON 且档位≠标准 时整个设置页文字被放大
            // （实测 16sp 标题渲染成 ≈19.6sp：官方 `m239_official_font.png` 标题 176×58px，clone 212×79px）。
            // 只在开关切换时抬高 state，拖动滑块不触发（避免整页密度变化把 Slider 手势状态重置，M240 的坑）。
            // 设置页不套用档位倍率：官方 7 档实测里，字体页的标题/开关在任何档位都不缩放
            // 。档位只作用于「预览 + 两段说明」，由 FontSizePage 自己算。
            DsgoogTheme(darkTheme = dark) {
                // M186：DsgoogTheme 的 LaunchedEffect 会把 statusBarColor 重设成 pageBg（#FFFFFF），
                // 子级 LaunchedEffect 更晚执行，这里再按 settingsPageBg 覆盖一次（浅色 #F8F8F8 / 深色 #1E1E1E）
                val barColor = LocalDsColors.current.settingsPageBg
                androidx.compose.runtime.LaunchedEffect(dark) {
                    @Suppress("DEPRECATION")
                    window.statusBarColor = barColor.toArgb()
                }
                Surface(color = LocalDsColors.current.settingsPageBg, modifier = Modifier.fillMaxSize()) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                        // 平板/折叠屏：设置内容按屏宽自适应限宽并居中
                        val dsAdaptive = rememberDsAdaptive()
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            androidx.compose.foundation.layout.Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .widthIn(max = dsAdaptive.contentMaxWidth)
                                    .fillMaxWidth(),
                            ) { SettingsScreen() }
                        }
                        com.deepseek.android.ui.components.DsToastHost()
                    }
                }
            }
        }
}

/**
 * 设置页。
 *
 * 真值（截图 px ÷ 2.75）：页面底色 #F8F8F8 / #1E1E1E，卡片 #FFFFFF / #292929 圆角 16dp；
 * 条目高 48dp（132px）、图标 20dp、图标↔文字 12dp、标题 16sp、右侧值 14sp；
 * 分节标题 13sp/18sp #8E9094；返回按钮 32dp 圆、底 #EDEDED / #3C3C3D；标题 16sp。
 */
@Composable
private fun SettingsScreen() {
    val colors = LocalDsColors.current
    val type = LocalDsType.current
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    val sessionStore = remember { SessionStore(context) }
    var themeMode by remember { mutableStateOf(store.themeMode) }
    var voiceId by remember { mutableStateOf(store.voiceId) }
    var language by remember { mutableStateOf(store.language) }
    var fontStep by remember { mutableStateOf(store.fontSizeStep) }
    var followSystem by remember { mutableStateOf(store.fontFollowSystem) }
    var autoFold by remember { mutableStateOf(store.autoFoldThinking) }
    // M680：通知栏实时对话进度
    var progressNotify by remember { mutableStateOf(store.chatProgressNotify) }
    val notifyPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            com.deepseek.android.ui.components.DsToast.show("没有通知权限，可在系统设置里允许")
        }
    }
    var dataOptimize by remember { mutableStateOf(store.dataForOptimization) }
    var page by remember { mutableStateOf<String?>(null) }
    // M675：检查更新弹窗
    var showUpdate by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var tonePresetName by remember { mutableStateOf(com.deepseek.android.data.TonePresetStore(context).active().name) }
    // M545：高级功能开关（默认关 = 普通模式）。打开后才出现「第三方接口 / 预设 / 上下文管理」
    var advancedMode by remember { mutableStateOf(store.advancedMode) }

    // M543：**系统返回键（含返回手势）在设置里只回上一层**。
    // 以前这里没有任何 BackHandler —— 不管进了几层，系统返回都直接 finish() 回到聊天页
    //（用户看到的还是打开着的抽屉），而页内那个「‹」箭头是正确的。现在两者共用同一张去向表。
    fun leavePage() {
        val from = page
        page = settingsBackTarget(from)
        // 「字体大小」页离开时要重建 Activity 让字号生效（与页内返回箭头的旧行为保持一致）
        if (from == "font") (context as? android.app.Activity)?.recreate()
    }
    androidx.activity.compose.BackHandler(enabled = page != null) {
        leavePage()
    }

    // M417 调试入口（不用手点文件选择器，方便真机验证）：
    //   adb shell su -c "am start -n com.deepseek.android/.ui.settings.SettingsActivity --es import_path /sdcard/Download/t.zip"
    var debugImportDone by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (debugImportDone) return@LaunchedEffect
        val path = (context as? android.app.Activity)?.intent?.getStringExtra("import_path")
        if (!path.isNullOrBlank()) {
            debugImportDone = true
            page = "data"
            runHistoryImport(context, { java.io.File(path).inputStream() }) { msg ->
                com.deepseek.android.ui.components.DsToast.show(msg)
            }
        }
    }

    // 官方包「字体大小」是整页（返回钮+标题+预览气泡+说明+跟随系统开关+全宽滑块），
    // 不是弹窗；证据见 re/font-size-sheet-evidence.md。
    // M550：为"新旧两页同时在场"做准备 —— 渲染按参数 p 取页，导航动作仍改 state.page
    @Composable
    fun Body(p: String?) {
    if (p == "agreement") {
        // M544：换成我们自己的《使用协议》（原来挂的是官方 cdn.deepseek.com 的 5 个法律文件）
        AgreementPage(onBack = { leavePage() })
        return
    }
    if (p == "help") {
        // M544：换成我们自己的常见问题页（原来是 WebView 打开官方 FAQ）
        HelpFaqPage(onBack = { leavePage() })
        return
    }
    // M647：备份与还原（可按项选择）
    if (page == "backup") {
        BackupPage(onBack = { leavePage() }, onToast = { msg -> com.deepseek.android.ui.components.DsToast.show(msg) })
        return
    }
    // M596：MCP 服务器（高级功能）
    if (page == "mcp") {
        McpServersPage(onBack = { leavePage() }, onToast = { msg -> com.deepseek.android.ui.components.DsToast.show(msg) })
        return
    }
    // M546：功能与限制（只读说明页）
    if (p == "features") {
        FeatureLimitsPage(onBack = { leavePage() })
        return
    }
    // M545：高级功能开关页
    if (p == "advanced") {
        AdvancedFeaturesPage(
            advanced = advancedMode,
            onToggle = {
                advancedMode = it
                store.advancedMode = it
            },
            onBack = { leavePage() },
        )
        return
    }
    if (p == "account") {
        AccountManagementPage(
            onBack = { leavePage() },
            onToast = { msg -> com.deepseek.android.ui.components.DsToast.show(msg) },
            onOpenDeleteAccount = { page = "deleteAccount" },
        )
        return
    }
    // M519：预设（身份 / 角色 / 思考模式）—— 从第三方接口页里提出来做一级入口
    if (p == "tone") {
        com.deepseek.android.ui.settings.TonePresetPage(
            onBack = {
                leavePage()
                // 回到设置首页时刷新「预设」行显示的当前预设名
                tonePresetName = com.deepseek.android.data.TonePresetStore(context).active().name
            },
            onToast = { msg -> com.deepseek.android.ui.components.DsToast.show(msg) },
        )
        return
    }

    // M473：第三方 OpenAI 兼容接口（快速/专家各绑一个模型）
    // M532：上下文管理（窗口 + 自动压缩）
    if (p == "context") {
        ContextSettingsPage(
            onBack = { leavePage() },
            onToast = { msg -> com.deepseek.android.ui.components.DsToast.show(msg) },
        )
        return
    }

    if (p == "providers") {
        com.deepseek.android.ui.settings.ApiProvidersPage(
            onBack = { leavePage() },
            onToast = { msg -> com.deepseek.android.ui.components.DsToast.show(msg) },
        )
        return
    }
    if (p == "deleteAccount") {
        AccountDeletionPage(
            onBack = { leavePage() },
            onToast = { msg -> com.deepseek.android.ui.components.DsToast.show(msg) },
        )
        return
    }
    if (p == "data") {
        // M417：导入官方导出的 deepseek_data-*.zip（export_format_version 3）
        val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            runHistoryImport(
                context = context,
                openStream = { context.contentResolver.openInputStream(uri) ?: error("无法打开文件") },
                onResult = { msg -> com.deepseek.android.ui.components.DsToast.show(msg) },
            )
        }
        DataManagementPage(
            onBack = { leavePage() },
            onToast = { msg -> com.deepseek.android.ui.components.DsToast.show(msg) },
            onImport = {
                // 官方导出包是 application/zip；部分文件管理器会报 octet-stream，所以都放开
                importPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
            },
            onExport = {
                // M419：官方是服务端生成 7 天有效下载链接（要官方账号）；clone 改为本地按**同一套 v3 格式**打包
                // （官方 公开说明 能直接导入我们的包，我们也能再导回来）
                runHistoryExport(context) { msg -> com.deepseek.android.ui.components.DsToast.show(msg) }
            },
            onBackup = { page = "backup" },
            onDeleteAll = {
                // M420：删完必须 bump，否则聊天页观察不到变化，内存里的旧会话还会把文件写回去
                val sessionStore = SessionStore(context)
                sessionStore.save(emptyList())
                com.deepseek.android.data.SessionStoreBus.bump()
                com.deepseek.android.ui.components.DsToast.show("删除成功")
                (context as? android.app.Activity)?.recreate()
            },
        )
        return
    }
    if (p == "personalize") {
        PersonalizationPage(
            onBack = { leavePage() },
            autoFold = autoFold,
            onToggle = {
                autoFold = it
                store.autoFoldThinking = it
            },
            progressNotify = progressNotify,
            onToggleProgressNotify = { on ->
                progressNotify = on
                store.chatProgressNotify = on
                // M680：打开时顺手把 Android 13+ 的运行时权限要一下；
                // 上次已经问过（或用户勾了"不再询问"）就直接带去系统设置，避免点了没反应
                if (on) {
                    val notifier = com.deepseek.android.notify.ChatProgressNotifier(context)
                    if (!notifier.canPost()) {
                        val canPrompt = android.os.Build.VERSION.SDK_INT >=
                            android.os.Build.VERSION_CODES.TIRAMISU && !store.notifyPermissionAsked
                        if (canPrompt) {
                            store.notifyPermissionAsked = true
                            notifyPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            notifier.openSystemSettings()
                        }
                    }
                }
            },
            onOpenNotifySettings = {
                com.deepseek.android.notify.ChatProgressNotifier(context).openSystemSettings()
            },
        )
        return
    }
    if (p == "font") {
        FontSizePage(
            step = fontStep,
            followSystem = followSystem,
            onStepChange = {
                fontStep = it
                followSystem = false
                store.fontSizeStep = it
                store.fontFollowSystem = false

            },
            onToggleFollow = {
                followSystem = it
                store.fontFollowSystem = it

            },
            onBack = {
                page = null
                (context as? android.app.Activity)?.recreate()
            },
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.settingsPageBg)
            .statusBarsPadding(),
    ) {
        // 顶栏
        Box(modifier = Modifier.fillMaxWidth().height(DsSize.settingsTopBarHeight)) {
            Surface(
                onClick = { (context as? android.app.Activity)?.finish() },
                shape = CircleShape,
                color = colors.backCircle,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 13.dp)
                    .size(DsSize.settingsBackCircle),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Image(
                        painter = painterResource(R.drawable.ic_chevron_left_outline_20),
                        contentDescription = "返回",
                        modifier = Modifier.size(18.dp),
                        colorFilter = ColorFilter.tint(colors.textPrimary),
                    )
                }
            }
            Text(
                text = "设置",
                fontSize = 16.sp,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = DsSize.pagePadding, end = DsSize.pagePadding, top = 12.dp, bottom = 4.dp),
        ) {
            SectionLabel("账户")
            SettingsCard {
                SettingItem(R.drawable.ic_user_regular, "账号管理") { page = "account" }
                // M233：官方原始矢量（res 里已导入）直接用，不再手绘
            SettingItem(R.drawable.ic_data_regular, "数据管理") { page = "data" }
            }

            Spacer(Modifier.height(28.dp))
            SectionLabel("模型接口")
            SettingsCard {
                // M545：高级功能关闭时，这三项**不显示**（普通模式 = 只保留官方那套功能）
                if (advancedMode) {
                    SettingItem(R.drawable.ic_globe_language_regular, "第三方接口", vector = Icons.Outlined.Api) { page = "providers" }
                    // M519：预设从「第三方接口」里挪到一级入口（原来要点三层才到，太不方便）
                    SettingItem(
                        R.drawable.ic_globe_language_regular,
                        "预设（身份 / 角色 / 思考模式）",
            vector = Icons.Outlined.Face,
                        value = tonePresetName,
                    ) { page = "tone" }
                    // M599：按用户要求把入口放回来（他亲自复现并抓崩溃栈）
                    SettingItem(
                        R.drawable.ic_globe_language_regular,
                        "MCP 服务器",
            vector = Icons.Outlined.Extension,
                        value = if (com.deepseek.android.data.McpServerStore(context).load().any { it.enabled }) "已启用" else "未配置",
                    ) { page = "mcp" }
                    // M532：上下文管理（窗口大小 / 自动压缩）
                    SettingItem(
                        R.drawable.ic_globe_language_regular,
                        "上下文管理",
            vector = Icons.Outlined.UnfoldLess,
                        value = "${com.deepseek.android.data.SettingsStore(context).contextWindowTokens / 1000}k",
                    ) { page = "context" }
                }
                SettingItem(
                    R.drawable.ic_globe_language_regular,
                    "高级功能",
            vector = Icons.Outlined.FlashOn,
                    value = if (advancedMode) "已开启" else "未开启",
                ) { page = "advanced" }
            }

            Spacer(Modifier.height(28.dp))
            SectionLabel("应用")
            SettingsCard {
                SettingItem(
                    R.drawable.ic_globe_language_regular,
                    "语言",
                    // 官方包实测：中文 (简体中文)，半角空格 + 半角括号；语言=English 时显示 English
                    value = if (language == "en") "English" else "中文 (简体中文)",
                ) { dialog = "language" }
                SettingItem(
                    R.drawable.ic_sun_regular,
                    "外观",
                    value = when (themeMode) {
                        "light" -> "浅色"
                        "dark" -> "深色"
                        else -> "系统"
                    },
                ) { dialog = "theme" }
                // 官方包设置页「字体大小」右侧无 value；点进整页调（见 FontSizePage）
                SettingItem(R.drawable.ic_size_regular, "字体大小") { page = "font" }
                // M280：官方 SettingsPage.kt:427 用 ic_wand（20dp 固有尺寸，24dp 盒内按原尺寸绘制）
                SettingItem(R.drawable.ic_wand, "个性化", iconSize = 20.dp) { page = "personalize" }
            }

            Spacer(Modifier.height(28.dp))
            SectionLabel("语音")
            SettingsCard {
                // M280：官方 SettingsPage.kt:455 用 ic_play_media_outline_20（扬声器，20dp）
                SettingItem(
                    R.drawable.ic_play_media_outline_20,
                    "朗读音色",
                    iconSize = 20.dp,
                    // 官方主设置页该行没有右侧数值
                ) { dialog = "voice" }
            }

            Spacer(Modifier.height(28.dp))
            SectionLabel("关于")
            SettingsCard {
                // M544：右侧显示**我们自己的版本号**（原来是官方的 当前版）。
                // M675：手动触发检查更新（不做启动静默检查）；流程见 ui/settings/UpdateSheet.kt
                SettingItem(
                    R.drawable.ic_info_outline,
                    "检查更新",
                    value = com.deepseek.android.BuildConfig.VERSION_NAME,
                ) {
                    showUpdate = true
                }
                // M230：官方「服务协议」图标是"文档 + 笔"（不是外链方框）
            SettingItem(R.drawable.ic_list_pen_regular, "服务协议") { page = "agreement" }
                // M546：功能与限制（说明书）
                SettingItem(R.drawable.ic_help_outline, "功能与限制") { page = "features" }
            // M661：自愿赞助入口（只放设置页，不做开屏/弹窗；赞助不换取任何功能）
            SettingItem(R.drawable.ic_like_outline, "支持这个项目", iconSize = 20.dp) {
                val url = com.deepseek.android.data.SupportLinks.SPONSOR_URL
                if (url.isBlank()) {
                    com.deepseek.android.ui.components.DsToast.show("赞助链接还没配置")
                } else {
                    runCatching {
                        startActivity(
                            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)),
                        )
                    }
                }
            }
            }

            // 官方「关于」卡与「帮助与反馈」卡间距更大：实测需 37dp（28dp 时该行整体偏高 22px）
            Spacer(Modifier.height(37.dp))
            SettingsCard {
                // M544：改成我们自己的常见问题页（原来是 WebView 打开官方 FAQ）
                SettingItem(R.drawable.ic_help_outline, "帮助与反馈") { page = "help" }
            }

            // M280：官方「帮助与反馈」卡 → 「退出登录」卡的间距与「关于」→「帮助」相同。
            // 实测官方两处行中心距 231.5 / 230.5px；我们原来 28dp 只有 208.5px（差 22px ≈ 8dp），
            // 改成 36dp 后与官方对齐（37dp 那处实测 +3px，保留原值）。
            Spacer(Modifier.height(36.dp))
            SettingsCard {
                // M230：官方「退出登录」图标是**黑色**（danger 只体现在弹窗里的红色按钮），不是红色图标
                SettingItem(R.drawable.ic_exit_out_regular, "退出登录", danger = false) { dialog = "logout" }
            }

            // M544：底部灰字改成**我们自己的**信息块。
            // 原来这 4 行是官方备案（模型名称：Deepseek Chat / 备案号：Beijing-DeepseekChat-… / 浙ICP备…），
            // 那是别家公司的备案与主体信息，不能出现在我们的包里；我们自己也没有备案号，就不写。
            Spacer(Modifier.height(20.dp))
            Text(
                text = "DeepSeek ${com.deepseek.android.BuildConfig.VERSION_NAME}（开源 · AGPL-3.0）\n" +
                    "本地运行，不收集数据；对话由你自己的 API Key 直连接口\n" +
                    "非官方客户端，与 DeepSeek 官方无隶属关系\n" +
                    "内容由 AI 生成，请仔细甄别，并合法使用",
                // TSV 里 ComplianceInfoFooters 标的是 13sp，但同一段文字用 13sp 会折成 6 行（官方实测 4 行 / 220px 高），
                // 说明该 13sp 属于同组件内另一段文本；这里以官方实测几何为准，保持 12sp
                fontSize = 12.sp,
                lineHeight = 20.sp,
                color = colors.textTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 52.dp),
            )

            // 底部留白：官方备案块结束于 y2220（手势条上方）；13sp 四行后需 44dp 才能让块底对齐 2220
            Spacer(Modifier.height(44.dp))
        }
    }

            // M675：检查更新弹窗（手动触发）
            if (showUpdate) {
                UpdateSheet(onDismiss = { showUpdate = false })
            }

    when (dialog) {
        "theme" -> ThemeDialog(
            selected = themeMode,
            onConfirm = {
                themeMode = it
                store.themeMode = it
                dialog = null
                (context as? android.app.Activity)?.recreate()
            },
            onDismiss = { dialog = null },
        )
        "voice" -> VoiceSheet(
            currentId = voiceId,
            onConfirm = {
                voiceId = it
                store.voiceId = it
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        "language" -> LanguageDialog(
            selected = language,
            onConfirm = {
                language = it
                store.language = it
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        "account" -> InfoDialog("账号管理", "当前版本使用 API Key，不包含 DeepSeek 账号登录。") { dialog = null }
        "data" -> InfoDialog("数据管理", "导出内容中将包含你的账号信息和所有历史对话。导出可能需要一段时间，下载链接的有效期为 7 天。") { dialog = null }
        "update" -> InfoDialog("检查更新", "当前版本 ${com.deepseek.android.BuildConfig.VERSION_NAME}。非官方客户端，与 DeepSeek 官方无隶属关系。") { dialog = null }
        "help" -> InfoDialog("帮助", "这是本地版本，反馈请直接联系开发者。") { dialog = null }
        "logout" -> DsAlertDialog(
            onDismissRequest = { dialog = null },
            // strings.xml: logout_alert_title = 确认退出登录？
            title = "确认退出登录？",
            message = "退出登录不会丢失任何数据，你仍可以登录此账号。",
            // 官方按钮文案：右侧是「退出登录」（profile_logout），不是「确定」
            confirmText = "退出登录",
            onConfirm = {
                // M544：修一个**数据丢失**的 bug —— 原来这里 `sessionStore.save(emptyList())` 会把所有本地
                // 会话删光，而弹窗文案却写着「不会丢失任何数据」。
                // 退出登录只清「官方账号登录态」（头像/昵称/token），本地会话一律不动。
                com.deepseek.android.data.OfficialAccountStore.get(context).clearChat()
                com.deepseek.android.data.OfficialAccountStore.get(context).clearPlatform()
                dialog = null
                (context as? android.app.Activity)?.recreate()
            },
            dismissText = "取消",
            onDismiss = { dialog = null },
            centerLayout = true,
        )
    }
    }

    // M550：官方2.10实测（用户实机确认）：新页**从右侧一点点挤压进来 + 淡入**，旧页**同时淡出并向左轻移**；
    // 返回方向相反。曲线仍是官方的 spring(1.0f, 1400f)；位移取屏宽 1/4（用户观感"一点点"，待真机对拍校准）。
    // M551：位移改成**固定 16dp**（用户反馈：官方"肉眼几乎看不出、只有感觉"，1/4 屏太夸张）
    val pushDp = with(androidx.compose.ui.platform.LocalDensity.current) { 16.dp.roundToPx() }
    androidx.compose.animation.AnimatedContent(
        targetState = page,
        transitionSpec = {
            // M556：按 v2 实测的**静态**结论重写 —— 设置子页转场是**纯整页水平 Slide**：
            //   enter = Slide(起始 +W)，exit = Slide(起始 −W)，两侧同为 spring(dampingRatio=1.0, stiffness=1400)，
            //   同时启动、零 delay，fade/scale 全为 null，SizeTransform(clip=true)。
            //   （v1 的"纯 alpha、无位移"已作废；v1 的"旧页 16ms 消失"也与推式量级不闭合，按静态证据走。）
            val back = settingsBackTarget(initialState) == targetState
            val spec = androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(
                dampingRatio = 1.0f,
                stiffness = 1400.0f / SettingsPageTransition.slowMotionScale,
            )
            val enter = androidx.compose.animation.slideInHorizontally(spec) { if (back) -it else it }
            val exit = androidx.compose.animation.slideOutHorizontally(spec) { if (back) it else -it }
            enter togetherWith exit
        },
        label = "settingsPage",
    ) { p -> Body(p) }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = LocalDsType.current.settingSection,
        color = LocalDsColors.current.textSecondary,
        // docs: 分节标题 13sp/18sp；官方包实测文本节点高 50px（18sp×2.75=49.5）。
        // 不显式给 minHeight 时 Compose 首行不吃 lineHeight，只量到 46px，导致每个分节累积上移 4px。
        modifier = Modifier
            .padding(start = DsSize.settingsSectionStartInset, bottom = 8.dp)
            .heightIn(min = 18.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    val colors = LocalDsColors.current
    Surface(
        color = colors.surfaceSettings,
        shape = RoundedCornerShape(DsSize.settingsCardRadius),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column { content() }
    }
}

@Composable
private fun SettingItem(
    icon: Int,
    title: String,
    // M234：部分图标是 Compose Material 图标（官方同样用 Material Icons），用 ImageVector 传
    vector: androidx.compose.ui.graphics.vector.ImageVector? = null,
    // M235：个别图标（如朗读音色的 26 视口）需要更大的盒子，用 iconSize 覆盖
    iconSize: androidx.compose.ui.unit.Dp = DsSize.settingsItemIcon,
    value: String? = null,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    // M558：官方设置行按下就是"变黑"（Q5：App 没有覆盖 indication，走 Material 默认 ripple；
    // 颜色 = 文字色 × pressed alpha ≈ 黑）。我们 M530 全局关掉了 LocalIndication，这里自绘按压层。
    val pressSource = remember { MutableInteractionSource() }
    val pressed by pressSource.collectIsPressedAsState()
    val colors = LocalDsColors.current
    val type = LocalDsType.current
    val titleColor = if (danger) DangerRed else colors.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(DsSize.settingsRowHeight)
            .clickable(interactionSource = pressSource, indication = null, onClick = onClick)
            .drawBehind { if (pressed) drawRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.10f)) }
            .padding(start = DsSize.settingsRowPaddingStart, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // M280：官方图标槽固定 24dp，20dp 的固有图（个性化 ic_wand、朗读音色 ic_play_media_outline_20）
        // 在槽内**居中**绘制（实测官方墨迹左缘 x=94，我们原来贴左 x=88，差 6px = (24−20)/2）。
        Box(
            modifier = Modifier.size(DsSize.settingsItemIcon),
            contentAlignment = Alignment.Center,
        ) {
            if (vector != null) {
                androidx.compose.material3.Icon(
                    imageVector = vector,
                    contentDescription = null,
                    tint = titleColor,
                    modifier = Modifier.size(iconSize),
                )
            } else {
                Image(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                    colorFilter = ColorFilter.tint(titleColor),
                )
            }
        }
        Spacer(Modifier.width(DsSize.settingsIconGap))
        Text(text = title, style = type.settingItem, color = titleColor)
        Spacer(Modifier.weight(1f))
        if (value != null) {
            Text(
                text = value,
                style = type.settingValue,
                color = colors.textSecondary,
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
        }
        Image(
            painter = painterResource(R.drawable.ic_chevron_right_fill),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            colorFilter = ColorFilter.tint(colors.textSecondary),
        )
    }
}

/** 原版「退出登录」用红色；未截到该行，沿用旧值，标注待核。 */
private val DangerRed = androidx.compose.ui.graphics.Color(0xFFE05B5B)

@Composable
private fun OptionDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalDsColors.current
    DsAlertDialog(
        onDismissRequest = onDismiss,
        title = title,
        confirmText = "取消",
        onConfirm = onDismiss,
        content = {
            options.forEach { (key, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(key) }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.weight(1f))
                    if (key == selected) {
                        Text("✓", style = TextStyle(fontSize = 16.sp, lineHeight = 20.sp), color = colors.brand)
                    }
                }
            }
        },
    )
}

/**
 * 「字体大小」整页（官方包结构，证据 `re/font-size-sheet-evidence.md`）。
 *
 * 结构：返回圆钮 + 居中标题 / 右上预览气泡 / 两段说明 / 底部面板（跟随系统开关 + 全宽滑块 + 两侧 A）。
 * 与原版一致：没有确定/取消，拖动即时生效。
 * 缩放范围：**只有「预览 + 两段说明」随档位缩放**，
 * 标题、开关、面板、滑块 chrome 在任何档位都不变（标题恒 173×42、开关恒 144×89）。
 * 档位：7 档，默认 2 = 标准。
 */
@Composable
private fun FontSizePage(
    step: Int,
    followSystem: Boolean,
    onStepChange: (Int) -> Unit,
    onToggleFollow: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val colors = LocalDsColors.current
    val base = LocalDensity.current
    // 官方 7 档实测：只有「预览 + 两段说明」随档位缩放，标题/开关/面板/滑块 chrome 不变。
    // 设置页本身不再套档位倍率（Activity 的 uiScale=1），所以这里直接乘在本页正文上。
    val stepScale = if (followSystem) 1f else fontStepToScale(step)


    Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.settingsPageBg)
                .statusBarsPadding(),
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(DsSize.settingsTopBarHeight)) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = colors.backCircle,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 13.dp)
                        .size(DsSize.settingsBackCircle),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(R.drawable.ic_chevron_left_outline_20),
                            contentDescription = "返回",
                            modifier = Modifier.size(18.dp),
                            colorFilter = ColorFilter.tint(colors.textPrimary),
                        )
                    }
                }
                Text(
                    text = "字体大小",
                    fontSize = 16.sp,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            // 左右不等距：官方预览气泡右缘 x=1036（=1080−16dp×2.75，`re/orig_font_dialog.xml` 容器
            // [668,323][1036,451]、`m239_official_font.png` 实测 668..1035），说明文字左缘仍是 x=66（24dp）
            Column(modifier = Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp, end = 16.dp)) {
                Spacer(Modifier.height(34.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    // 官方预览气泡：右下角是小圆角（≈4dp），其余三角 18dp（实测底部右缘只内缩 11px，左缘内缩 28px）
                    Surface(
                        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 4.dp, bottomStart = 18.dp),
                        color = colors.chipSelectedBg,
                    ) {
                        Text(
                            text = "预览文字大小",
                            fontSize = (17f * stepScale).sp,
                            lineHeight = (24f * stepScale).sp,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
                // 官方 `FontSizePage.textStyle` = 17sp / lineHeight 26sp（docs2/text-style.tsv:198，high）；
                // 段间距 24dp：官方 XML 气泡底 451→首段 517（66px）、首段 589→次段 655（66px）
                Spacer(Modifier.height(24.dp))
                Text(
                    text = "你可以拖动滑块来调整字体大小。",
                    fontSize = (17f * stepScale).sp,
                    lineHeight = (26f * stepScale).sp,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(24.dp))
                Text(
                    text = "如果在使用过程中存在问题或建议，可在项目仓库的 Issues 或发布帖下反馈。",
                    fontSize = (17f * stepScale).sp,
                    lineHeight = (26f * stepScale).sp,
                    color = colors.textPrimary,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 官方面板深色是 #292929（页面底 #1E1E1E），用 sheetBg 而非 inputCard(#242424)
                    .background(colors.sheetBg)
                    .navigationBarsPadding()
                    // 官方底部面板上缘 y=1831（`m239_official_font.png` x=5 列实测；M262 前 clone 是 1813）。
                    // 高度与上内边距同时减 6.5dp：面板上缘下移 18px，而开关行/滑块位置不变（差值由 weight 吸收）。
                    .height(189.5.dp)
                    .padding(top = 10.5.dp, bottom = 34.dp),
            ) {
                Row(
                    // 官方行首字墨 x=80 → 布局起 ≈77px = 28dp；开关右缘 1036 = 1080 − 16dp×2.75
                    // （`m239_official_font.png` y=1928 逐列扫描；`re/orig_font_dialog.xml` 开关可点区 [893,1862][1036,1994]）
                    modifier = Modifier.fillMaxWidth().padding(start = 28.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("跟随系统", fontSize = 16.sp, color = colors.textPrimary, modifier = Modifier.weight(1f))
                    Switch(
                        checked = followSystem,
                        onCheckedChange = onToggleFollow,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            // 官方开关轨道绿 #22C55E（`m239_official_font.png` 1928 行采样 960..1024 为拇指白，
                            // 两侧 22C55E；M240 记的 #00B747 是误采样）。深色沿用同值（官方深色样本未单独采样，assumed）
                            checkedTrackColor = Color(0xFF00B747),
                            // 官方 OFF 是**平色 #E5E5E5、没有描边**（实测开关区最暗像素 229；我们原来被 M3 默认加了
                            // #727785 描边，最暗像素 122）。两个状态的描边都设透明，轨道色写死官方采样值。
                            checkedBorderColor = Color.Transparent,
                            uncheckedBorderColor = Color.Transparent,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color(0xFFE5E5E5),
                        ),
                    )
                }
                Spacer(Modifier.weight(1f))
                // 「标准」标签与两端 A 一起由 FontSizeSlider 渲染（官方同一行）
                Spacer(Modifier.height(14.dp))
                // 官方滑块：细灰轨道 + 7 个刻度 + 26dp 白色拇指，两端 A 字在轨道外侧
                FontSizeSlider(
                    step = step,
                    onStepChange = onStepChange,
                )
            }
        }
}

@Composable
private fun InfoDialog(title: String, message: String, onDismiss: () -> Unit) {
    DsAlertDialog(
        onDismissRequest = onDismiss,
        title = title,
        message = message,
        confirmText = "知道了",
        onConfirm = onDismiss,
    )
}
}

/**
 * M417：导入官方导出的聊天记录。
 *
 * IO 线程读 zip（`deepseek_data-*.zip` / export_format_version 3）→ 只追加新会话
 * （同 id 跳过，绝不覆盖/删除）→ 图片落到 `filesDir/attachments/imported/` → 主线程回报结果。
 */
internal fun runHistoryImport(
    context: android.content.Context,
    openStream: () -> java.io.InputStream,
    onResult: (String) -> Unit,
) {
    Thread {
        val message = runCatching {
            val store = com.deepseek.android.data.SessionStore(context)
            val existing = store.load().map { it.id }.toSet()
            val imageDir = java.io.File(context.filesDir, "attachments/imported")
            // M421：官方包是 STORE + 数据描述符，**必须落成文件后用 ZipFile 读**
            // （ZipInputStream 会抛 "only DEFLATED entries can have EXT descriptor"，真机上表现为读到图片区就停）
            val archive = java.io.File(context.cacheDir, "import_archive.zip")
            openStream().use { input -> archive.outputStream().use { out -> input.copyTo(out) } }
            val outcome = try {
                com.deepseek.android.data.HistoryImporter.read(archive, imageDir, existing)
            } finally {
                archive.delete()
            }
            store.appendSessions(outcome.newSessions)
            android.util.Log.i(
                "HistoryImport",
                "sessions=${outcome.sessions} messages=${outcome.messages} images=${outcome.images} " +
                    "skipped=${outcome.skipped} warnings=${outcome.warnings}",
            )
            outcome.summary()
        }.getOrElse { e ->
            android.util.Log.w("HistoryImport", "failed", e)
            "导入失败：" + (e.message ?: "文件无法读取")
        }
        android.os.Handler(android.os.Looper.getMainLooper()).post { onResult(message) }
    }.start()
}

/**
 * M419：导出聊天记录为服务端 zip（`deepseek_data-YYYY-MM-DD.zip`）并走系统分享。
 *
 * 官方那条是服务端任务（`/api/v0/export_all` → 7 天下载链接，需要官方账号），我们没有服务端，
 * 所以本地按**同一套格式**打包：官方 公开说明 能直接导入它，我们自己的导入器也能导回来（round-trip 自证）。
 */
private fun runHistoryExport(
    context: android.content.Context,
    onResult: (String) -> Unit,
) {
    Thread {
        val outcome = runCatching {
            val sessions = com.deepseek.android.data.SessionStore(context).load()
            val dir = java.io.File(context.cacheDir, "export").apply { mkdirs() }
            val stamp = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            val file = java.io.File(dir, "deepseek_data-$stamp.zip")
            val counts = file.outputStream().use { out ->
                com.deepseek.android.data.HistoryExporter.write(sessions, out) { uri ->
                    runCatching {
                        if (uri.startsWith("file:")) {
                            java.io.File(java.net.URI(uri)).readBytes()
                        } else {
                            context.contentResolver.openInputStream(android.net.Uri.parse(uri))?.use { it.readBytes() }
                        }
                    }.getOrNull()
                }
            }
            Triple(counts, file, sessions.size)
        }
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            outcome.onSuccess { (counts, file, total) ->
                runCatching {
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file,
                    )
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        setType("application/zip")
                        putExtra(android.content.Intent.EXTRA_STREAM, uri)
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(android.content.Intent.createChooser(send, "导出历史对话"))
                }
                android.util.Log.i("HistoryExport", "sessions=${counts.sessions}/$total messages=${counts.messages} images=${counts.images}")
                onResult("已导出 ${counts.sessions}/$total 个会话 · ${counts.messages} 条消息 · ${counts.images} 张图片")
            }.onFailure { e ->
                android.util.Log.w("HistoryExport", "failed", e)
                onResult("导出失败：" + (e.message ?: "请稍候重试"))
            }
        }
    }.start()
}

/**
 * M543：设置页「上一级」的去向表 —— **页内「‹」箭头与系统返回键共用**。
 *
 * 返回  表示回到设置首页（首页再返才 finish）：
 * - `deleteAccount`（注销账号）是「账号管理」的子页（M547 已删掉 登录设备 / 未成年人 / 我共享的链接）
 * - `sharedLinks`（我共享的链接）是「数据管理」的子页；
 * - 其余页面（账号管理 / 数据管理 / 第三方接口 / 预设 / 上下文管理 / 字体大小 / 个性化 / 服务协议）都是一级页。
 */
internal fun settingsBackTarget(page: String?): String? = when (page) {
    "deleteAccount" -> "account"

    else -> null
}
