package com.deepseek.android.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * 原版密度刻度。
 *
 * 原版通过
 * (FontSizeManager.kt:76) / `OverrideDensity` (:94) 覆写 Compose 密度，
 * 采集时实际按 2.75 px/dp 渲染（系统 480dpi × 11/12）。
 *
 * 证据：component-constants.tsv 中 ChatPageTopBar.NavigationIcon = 盒 44dp / 图标 24dp，
 * 而 home.xml 实测节点 121px / 66px → 121/44 = 66/24 = 2.75。
 * 因此代码里一律写真值 dp/sp，由这里统一缩放，才能既结构正确又像素一致。
 */
const val DS_UI_SCALE = 11f / 12f

/**
 * 字体大小档位数：**7 档**（0..6，索引 2 = 标准）。
 *
 * 依据：官方  关掉「跟随系统」后滑块有 **7 个刻度**
 * （：拇指中心 87/234/387/539/691/844/991，间距 152.3px；
 * 对照  的 `-2..4` 也是 7 档）。
 */
const val FONT_STEP_COUNT = 7

/**
 * 7 档倍率；索引 2 = 标准（1.0）。
 *
 * 数值来自官方逐档截图实测（，量「预览文字大小」墨迹宽度，
 * 以标准档 277px 为 1.0 归一）：252/277=0.91、264/277=0.95、1.0、306/277=1.10、
 * 330/277=1.19、378/277=1.365、420/277=1.52。
 */
private val FONT_STEP_SCALES = floatArrayOf(0.91f, 0.95f, 1.0f, 1.10f, 1.19f, 1.365f, 1.52f)

/** 字体大小档位 → 倍率；跟随系统时不调用（直接用系统 fontScale）。 */
fun fontStepToScale(step: Int): Float = FONT_STEP_SCALES[step.coerceIn(0, FONT_STEP_COUNT - 1)]

/** 每 dp 对应多少 px（原版采集时）。仅用于把截图 px 换算回真值 dp：dp = px / DS_PX_PER_DP。 */
const val DS_PX_PER_DP = 2.75f

/**
 * 原版里不落在 Material 语义色上的颜色。
 * 全部来自  目录下的截图取色 + `res/values/colors.xml`，
 * 标注 assumed 的是深色缺样本、按同族推断，待补深色会话页截图后复核。
 */
@Immutable
data class DsColors(
    /** 强调蓝 accent.b：选中态文字/图标（light #426EFE / dark #6799FE），不是 ColorScheme.primary。 */
    val brand: Color,
    /** 品牌主色 `color/primary`（light #426EFE / dark #507BF2）；首页欢迎鲸鱼用。 */
    val brandPrimary: Color,
    /** 首页底色 / 顶栏底色（light #FFFFFF / dark #0F0F0F）。 */
    val pageBg: Color,
    /** 设置页页面底色（浅色 #F8F8F8 与卡片的 #FFFFFF 区分开）。 */
    val settingsPageBg: Color,
    /** 卡片（首页模式胶囊未选中段）。 */
    val surface: Color,
    /** 首页模式胶囊轨道填充（截图实测 light #FFFFFF / dark #1E1E1E）。 */
    val modeTrack: Color,
    /** 首页模式胶囊轨道 1dp 描边（light #EDEDED / dark #292929）。 */
    val modeTrackBorder: Color,
    /** 设置页卡片（深色与 surface 不同：#292929 vs #1E1E1E）。 */
    val surfaceSettings: Color,
    val inputCard: Color,
    /** 弹窗底色：浅色 #FFFFFF / 深色 #333333（实测官方深色「语言」弹窗 51,51,51）。 */
    val dialogBg: Color,
    /** 单选圆点未选中时的描边：浅色 #D4D4D4 / 深色 #C2C6D6。 */
    val radioOutline: Color,
    /** 长按上下文菜单底色：浅色 #FFFFFF / 深色 #3C3C3D（实测官方深色会话菜单 60,60,61）。 */
    val menuBg: Color,
    val codeKeyword: Color,
    val codeBuiltin: Color,
    val codeNumber: Color,
    val codeString: Color,
    val codeComment: Color,
    /** 底部弹层底色：浅色 #FFFFFF / 深色 #292929（实测官方深色「朗读音色」弹层 41,41,41）。 */
    val sheetBg: Color,
    val inputCardBorder: Color,
    /** 输入卡阴影色（截图拟合：12dp 扩散、约 25% 黑；color-usage.tsv 无对应行）。 */
    val cardShadow: Color,
    val chipSelectedBg: Color,
    /** 侧边栏选中行底：浅 #DEEAFF / 深 #242C3A（官方深色抽屉实测 36,44,58） */
    val drawerActiveBg: Color,
    val chipSelectedBorder: Color,
    /** 1dp 细边框：模式胶囊外框、设置页返回圆。 */
    val hairline: Color,
    /** 侧栏左下账号头像底：浅色实测 #E5E5E5（比 hairline 深一点）。 */
    val avatarBg: Color,
    /** 工具胶囊未选中态边框：浅色 #EDEDED，深色 #474747（截图实测）。 */
    val pillBorder: Color,
    /** 设置页返回按钮圆底。 */
    val backCircle: Color,
    val drawerSearchBg: Color,
    /** 主文字（设置页标题、抽屉会话标题）。 */
    val textPrimary: Color,
    /** 正文（AI 回答）。 */
    val textBody: Color,
    /** 次要文字：设置分节、右侧值、操作图标。 */
    val textSecondary: Color,
    /** 「已思考」行 + 思考正文（原版同色）：浅 #7D7F85 / 深 #BBBBBB。 */
    val thinkTitle: Color,
    /** 思考块左侧竖条：浅 #E5E5E5 / 深 #474747，宽 1.5dp。 */
    val thinkBar: Color,
    /** 思考块圆点：浅 #A2A4A6 / 深 #B9BABB（官方截图采样）。 */
    val thinkDot: Color,
    /** 附件面板卡片底：浅 #F5F5F5 / 深 #242424（官方截图采样）。 */
    val attachCardBg: Color,
    val hint: Color,
    val disclaimer: Color,
    val userBubble: Color,
    val codeBg: Color,
    /** 行内代码底色：官方 MarkdownColors.c，与代码块底同值。 */
    val inlineCodeBg: Color,
    /** 引用块左侧竖条：官方 MarkdownColors.e。 */
    val quoteBar: Color,
    /** 引用块正文：官方 MarkdownColors.d。 */
    val quoteText: Color,
    /** 代码块头部语言名与复制图标：弱化文字。 */
    val codeLabel: Color,
    val tableBg: Color,
    /** GFM 表格外框与网格线：浅色官方截图实测 #E5E5E5；深色按同族推断 #3C3C3D。 */
    val tableBorder: Color,
    val divider: Color,
    /** 弱化文字：56 个未命中视觉色里的 #A2A4A6/#8E9094。 */
    val textTertiary: Color,
    /** 强调文字：#545557/#E5E5E5。 */
    val textEmphasis: Color,
    /** 弱背景：#F5F5F5/#333333。 */
    val surfaceMuted: Color,
    /** 强边框：#D4D4D4/#5E6063。 */
    val borderMuted: Color,
    /** 次表面：#F5F5F5/#3C3C3D。 */
    val surfaceAlt: Color,
    /** 浅强调底：#DEEAFF/#283142。 */
    val accentMuted: Color,
    /** 反白表面：#FFFFFF/#474849。 */
    val onLight: Color,
    /** Toast 胶囊底色：官方浅色实测 #333333（M116 采集）；深色沿用反白 #F8F8F8（未核）。 */
    val toastBg: Color,
    /** 「回到底部」浮钮底色：深色官方实测 #292929（r66），浅色推断 #FFFFFF。 */
    val scrollBtnBg: Color,
    /** 「回到底部」浮钮描边：深色官方实测 #3C3C3D（r66），浅色推断 #EDEDED。 */
    val scrollBtnBorder: Color,
    /** 多选/全选未选中描边：浅色官方实测 #D4D4D4（orig_share.png），深色推断 #5A5A5C。 */
    val checkBorder: Color,
    /** 「修改输入」✕ 圆底：浅色官方渲染实测 #E9E9E9；深色无证据，按同族推断 #3D3D3D。 */
    val tipCloseBg: Color,
    /** 长按菜单底色：浅色 #FFFFFF，深色官方实测 #3C3C3D（r62_official_menu_dark.png）。 */
)

val LightDsColors = DsColors(
    // color-usage.tsv: colorSchemeV2.accent.b @  (ModelCapsuleTab 选中文字)
    brand = Color(0xFF426EFE),
    // color-usage.tsv: primary @  (DeepSeekTheme)
    brandPrimary = Color(0xFF426EFE),
    // color-usage.tsv: paletteV2:so3.d.c @  (ChatPageTopBar 背景)
    pageBg = Color(0xFFFFFFFF),
    settingsPageBg = Color(0xFFF8F8F8),
    surface = Color(0xFFFFFFFF),
    // colors.tsv: #ffffff @ （color-usage.tsv 未收；截图 x=900,y=1200）
    modeTrack = Color(0xFFFFFFFF),
    // colors.tsv: #ededed @ （color-usage.tsv 未收；截图 x=900,y=1156）
    modeTrackBorder = Color(0xFFEDEDED),
    surfaceSettings = Color(0xFFFFFFFF),
    // colors.tsv: #ffffff @ （截图 540,2100）
    inputCard = Color(0xFFFFFFFF),
    dialogBg = Color(0xFFFFFFFF),
    // M238：官方「外观」弹窗未选中单选圈实测 (82,86,98)
        radioOutline = Color(0xFF45484F),
    menuBg = Color(0xFFFFFFFF),
    codeKeyword = Color(0xFFA626A4),
    codeBuiltin = Color(0xFF4078F2),
    codeNumber = Color(0xFF986801),
    codeString = Color(0xFF50A14F),
    codeComment = Color(0xFFA0A1A7),
    sheetBg = Color(0xFFFFFFFF),
    // colors.tsv: #f0f0f0 @ （截图 540,2016）
    inputCardBorder = Color(0xFFF0F0F0),
    // 截图拟合：12dp 大扩散、约 25% 黑（原版卡底阴影 2308..2369 由 #F1 渐隐到 #FE）
    cardShadow = Color(0x40000000),
    // color-usage.tsv: chart.a @
    chipSelectedBg = Color(0xFFEDF3FE),
    drawerActiveBg = Color(0xFFDEEAFF),
    // color-usage.tsv: colorSchemeV2.accent.d @
    chipSelectedBorder = Color(0xFFD3E2FF),
    hairline = Color(0xFFEDEDED),
    avatarBg = Color(0xFFE5E5E5),
    // 截图实测 #EDEDED；colors.tsv 只有 #474849（深色）
    pillBorder = Color(0xFFEDEDED),
    backCircle = Color(0xFFEDEDED),
    drawerSearchBg = Color(0xFFF5F5F5),
    // color-usage.tsv: colorSchemeV2.palette.f @  (ModelCapsuleTab 未选文字)
    textPrimary = Color(0xFF0F0F0F),
    // color-usage.tsv: material3:onSurface @  (#191B23/#E1E2EC)
    textBody = Color(0xFF191B23),
    textSecondary = Color(0xFF8E9094),
    // color-usage.tsv: colorSchemeV2.palette.a @  (#7D7F85/#B9BABB)
    thinkTitle = Color(0xFF7D7F85),
    // 截图实测 #E5E5E5/#474747；color-usage.tsv 无直接行
    thinkBar = Color(0xFFE5E5E5),
    thinkDot = Color(0xFFA2A4A6),
    attachCardBg = Color(0xFFF5F5F5),
    // 输入框语音占位文字（palette.c）
    hint = Color(0xFFB9BABB),
    // 截图实测（深色会话）#DCDCDC/#444444
    disclaimer = Color(0xFFDCDCDC),
    // color-usage.tsv: chart.a @
    userBubble = Color(0xFFEDF3FE),
    // M116：官方同屏图逐像素采样 #FAFAFA
    // M114 的 #EDEDED 取自 MarkdownColors 常量，实际渲染对不上，改为截图实测值
    codeBg = Color(0xFFFAFAFA),
    // 行内代码底：官方截图未出现行内代码，保留 M114 的 #EDEDED 待验
    inlineCodeBg = Color(0xFFEDEDED),
    // M116：官方引用竖条采样 #E5E5E5（official_light.jpg x67..74,y1400）
    quoteBar = Color(0xFFDCDCDC),
    // M116：官方引用正文是正文色（采样核 #1B1B1B，JPEG 偏移自 #191B23），不是弱化灰
    quoteText = Color(0xFF191B23),
    // M116：代码块头部语言名 / 复制图标 / 「复制」文字（官方同屏图实测 #7D7F85）
    codeLabel = Color(0xFF7D7F85),
    // M114：官方 MarkdownColors.f
    tableBg = Color(0xFFFAFAFA),
    // M241：官方表格网格实测 #E5E5E5（GFMTable 截图）
    tableBorder = Color(0xFFE5E5E5),
    // spec  分隔线 = outlineVariant #C2C6D6/#424754；实际落点用 MaterialTheme.colorScheme.outlineVariant
    divider = Color(0xFFE3E5EA),
    textTertiary = Color(0xFFA2A4A6),
    textEmphasis = Color(0xFF545557),
    surfaceMuted = Color(0xFFF5F5F5),
    borderMuted = Color(0xFFD4D4D4),
    surfaceAlt = Color(0xFFF5F5F5),
    accentMuted = Color(0xFFDEEAFF),
    onLight = Color(0xFFFFFFFF),
    toastBg = Color(0xFF333333),
    scrollBtnBg = Color(0xFFFFFFFF),
    scrollBtnBorder = Color(0xFFEDEDED),
    checkBorder = Color(0xFFD4D4D4),
    // M283：「修改输入」✕ 圆底（官方渲染实测 #E9E9E9 = #F5F5F5 上约 5% 黑；调色板无同名常量）
    tipCloseBg = Color(0xFFE9E9E9),
)

val DarkDsColors = DsColors(
    // color-usage.tsv: colorSchemeV2.accent.b @  (ModelCapsuleTab 选中文字)
    // color-usage.tsv: colorSchemeV2.accent.b @  (high)
    brand = Color(0xFF6799FE),
    // color-usage.tsv: primary @  (DeepSeekTheme；首页鲸鱼)
    brandPrimary = Color(0xFF507BF2),
    // color-usage.tsv: paletteV2:so3.d.c @  (ChatPageTopBar 背景)
    pageBg = Color(0xFF0F0F0F),
    settingsPageBg = Color(0xFF1E1E1E),
    surface = Color(0xFF1E1E1E),
    // colors.tsv: #1e1e1e @ （color-usage.tsv 未收；截图 x=900,y=1200）
    modeTrack = Color(0xFF1E1E1E),
    // colors.tsv: #292929 @ （截图 x=900,y=1156）
    modeTrackBorder = Color(0xFF292929),
    surfaceSettings = Color(0xFF292929),
    // colors.tsv: #242424 @ （截图 540,2100）
    inputCard = Color(0xFF242424),
    // 实测官方深色弹窗底色 #333333（re/r62_official_lang_dark.png 采样 51,51,51）
    dialogBg = Color(0xFF333333),
    radioOutline = Color(0xFFC2C6D6),
    menuBg = Color(0xFF3C3C3D),
    codeKeyword = Color(0xFFC678DD),
    codeBuiltin = Color(0xFF61AFEF),
    codeNumber = Color(0xFFD19A66),
    codeString = Color(0xFF98C379),
    codeComment = Color(0xFF5C6370),
    sheetBg = Color(0xFF292929),
    // colors.tsv: #333333 @ （截图 540,2016）
    inputCardBorder = Color(0xFF333333),
    // 深色底上黑阴影不可见；与浅色同 token，保持表驱动
    cardShadow = Color(0x40000000),
    // accent.c
    chipSelectedBg = Color(0xFF283142),
    drawerActiveBg = Color(0xFF242C3A),
    // color-usage.tsv: colorSchemeV2.accent.d @
    chipSelectedBorder = Color(0xFF33436B),
    hairline = Color(0xFF292929),
    // 深色头像底暂无官方采样，先用中性深灰；浅色已按 #E5E5E5 对齐
    avatarBg = Color(0xFF333333),
    // 截图实测 #474747；colors.tsv 有 #474849 @ （AA 差 2，会话页已对齐，保留）
    pillBorder = Color(0xFF474747),
    backCircle = Color(0xFF3C3C3D),
    drawerSearchBg = Color(0xFF292929),
    // color-usage.tsv: colorSchemeV2.palette.f @  (ModelCapsuleTab 未选文字)
    textPrimary = Color(0xFFF8F8F8),
    // color-usage.tsv: material3:onSurface @  (#191B23/#E1E2EC)
    textBody = Color(0xFFE1E2EC),
    textSecondary = Color(0xFF8E9094),
    // color-usage.tsv: colorSchemeV2.palette.a @  (#7D7F85/#B9BABB)
    thinkTitle = Color(0xFFB9BABB),
    // 截图实测 #E5E5E5/#474747；color-usage.tsv 无直接行
    thinkBar = Color(0xFF474849),
    thinkDot = Color(0xFFB9BABB),
    attachCardBg = Color(0xFF242424),
    // 输入框语音占位文字（palette.c）
    hint = Color(0xFF7D7F85),
    // 截图实测（深色会话）#444444
    disclaimer = Color(0xFF444444),
    // colors.tsv: #333333 @ （深色气泡；浅色是 chart.a #EDF3FE）
    userBubble = Color(0xFF333333),
    // M114：官方 MarkdownColors.b 深色 #333333
    codeBg = Color(0xFF1E1E1E),
    // M114：官方 MarkdownColors.c（与 codeBg 同值）
    inlineCodeBg = Color(0xFF333333),
    // M114：官方 MarkdownColors.e 深色 #3C3C3D
    quoteBar = Color(0xFF202021),
    // M114：官方 MarkdownColors.d 深色 #B9BABB
    quoteText = Color(0xFFB9BABB),
    // M114：代码块头部语言名/复制图标（推断）
    codeLabel = Color(0xFFB9BABB),
    // M114：官方 MarkdownColors.f 深色 #1E1E1E
    tableBg = Color(0xFF1E1E1E),
    // M241：深色无官方表格截图，按同族推断
    tableBorder = Color(0xFF3C3C3D),
    // spec  分隔线 = outlineVariant #C2C6D6/#424754；实际落点用 MaterialTheme.colorScheme.outlineVariant
    divider = Color(0xFF2D2D2D),
    textTertiary = Color(0xFF8E9094),
    textEmphasis = Color(0xFFE5E5E5),
    surfaceMuted = Color(0xFF333333),
    borderMuted = Color(0xFF5E6063),
    surfaceAlt = Color(0xFF3C3C3D),
    accentMuted = Color(0xFF283142),
    onLight = Color(0xFF474849),
    toastBg = Color(0xFFF8F8F8),
    scrollBtnBg = Color(0xFF292929),
    scrollBtnBorder = Color(0xFF3C3C3D),
    checkBorder = Color(0xFF5A5A5C),
    // M285：官方深色渲染实测 (72,72,72)=#484848（深色「修改输入」截图取色；调色板里没有同名常量）
    tipCloseBg = Color(0xFF484848),
)

val LocalDsColors = staticCompositionLocalOf { LightDsColors }

/** 1em 的 letterSpacing（原版基础 token 统一 0.01em）。 */
private val Ls = 0.01.em

/** 原版会话页文本的行盒包含 Android 字体 padding（节点高 72px）；只对已实测的三类文本开启。 */
private val Ifp = PlatformTextStyle(includeFontPadding = true)

/** 首行也计入 lineHeight（Compose 默认只把 lineHeight 当行距，首行少 ~8px）。 */
private val Lhs = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/**
 * 组件级文本样式。
 * 来源：docs/phone-re/round3/text-style.tsv。
 */
@Immutable
data class DsTypography(
    /** AI 正文：MarkdownTypography.kt:96（V2 17/28）。 */
    val body: TextStyle,
    /** 用户气泡：UserChatMessageBubble.kt:214。 */
    val bubble: TextStyle,
    /** 输入框：ChatInputField.kt:105。 */
    val input: TextStyle,
    /** 工具胶囊：ToolButton.kt:80。 */
    val toolPill: TextStyle,
    /** 模式胶囊：ModelCapsuleTab.kt:53（字号由 157px/4 字反推 14sp）。 */
    val capsule: TextStyle,
    /** 欢迎语：ChatWelcome.kt:298（19sp）+ ChatWelcome.kt:251（lineHeight 28sp），letterSpacing 0。 */
    val welcome: TextStyle,
    /** 已思考：聊天内联样式 17/26。 */
    val thinkTitle: TextStyle,
    /** 免责：ChatAIComplianceHeader.kt:16。 */
    val disclaimer: TextStyle,
    /** 侧边栏会话行：ChatSessionItem.kt:85。 */
    val sessionItem: TextStyle,
    /** 侧边栏分组：SessionDateHeader（像素反推 14sp）。 */
    val sectionHeader: TextStyle,
    /** 顶栏标题。 */
    val topBarTitle: TextStyle,
    /** 设置项标题：SettingItem.kt:184。 */
    val settingItem: TextStyle,
    /** 设置项右侧值：SettingItem.kt:111。 */
    val settingValue: TextStyle,
    /** 设置分节标题：SettingItem.kt:94。 */
    val settingSection: TextStyle,
)

val DsType = DsTypography(
    // 原版会话页文本节点高 72px（已思考/气泡）；Compose 1.7 默认 includeFontPadding=false 会少 ~12px，
    // 仅对已实测的三类文本打开，避免影响已对齐的胶囊/顶栏/输入。
    body = TextStyle(fontSize = 17.sp, lineHeight = 28.sp, letterSpacing = Ls, platformStyle = Ifp, lineHeightStyle = Lhs),
    bubble = TextStyle(fontSize = 17.sp, lineHeight = 26.sp, letterSpacing = Ls, platformStyle = Ifp, lineHeightStyle = Lhs),
    input = TextStyle(fontSize = 17.sp, lineHeight = 26.sp, letterSpacing = Ls),
    // M288：官方 ToolButton 标签是 FontWeight.Medium(500)，不是默认 400（实测同 bbox 暗像素 2291 vs 1935）
    toolPill = TextStyle(fontSize = 14.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium),
    // M288：官方 ModelCapsuleTab 的文字用 vs4.d = Medium(500)
    capsule = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, letterSpacing = Ls, fontWeight = FontWeight.Medium),
    welcome = TextStyle(fontSize = 19.sp, lineHeight = 28.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium),
    thinkTitle = TextStyle(fontSize = 17.sp, lineHeight = 26.sp, letterSpacing = Ls, platformStyle = Ifp, lineHeightStyle = Lhs),
    // M286：官方输入栏免责行是 12sp，
    // 并且要跟正文一样 includeFontPadding=true，否则 12sp 的 CJK 字形会被紧贴的 text box 裁掉下半截。
    disclaimer = TextStyle(
        fontSize = 12.sp,
        lineHeight = 18.sp,
        letterSpacing = Ls,
        platformStyle = Ifp,
        lineHeightStyle = Lhs,
    ),
    sessionItem = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = Ls),
    // M289：侧栏分组标题（今天/昨天/30天内）官方是 Medium(500)，不是默认 400。
    // 实测同色 #8E9094、同 bbox 下官方暗像素 813 vs 我们 641（笔画覆盖多 27%），放大看官方明显更粗。
    sectionHeader = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = Ls,
        fontWeight = FontWeight.Medium,
    ),
    topBarTitle = TextStyle(fontSize = 17.sp, lineHeight = 20.sp, letterSpacing = Ls),
    settingItem = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = Ls),
    settingValue = TextStyle(fontSize = 14.sp, lineHeight = 21.sp, letterSpacing = Ls),
    settingSection = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = Ls),
)

val LocalDsType = staticCompositionLocalOf { DsType }

/**
 * 原版 docs3/typography.tsv 的 15 个 `*Emphasized` token。
 * Material3 的 `Typography` 没有这些字段；P1 的组件级映射（text-style 217 行）用它们。
 * 数值全部来自 docs3/typography.tsv；letterSpacing 为 sp（不是基础 token 的 0.01em）。
 */
object DsEmphasized {
    val displayLarge = TextStyle(fontSize = 57.sp, lineHeight = 64.sp, letterSpacing = (-0.2).sp, fontWeight = FontWeight.Normal)
    val displayMedium = TextStyle(fontSize = 45.sp, lineHeight = 52.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Normal)
    val displaySmall = TextStyle(fontSize = 36.sp, lineHeight = 44.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Normal)
    val headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Normal)
    val headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Normal)
    val headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Normal)
    val titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Normal)
    val titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.2.sp, fontWeight = FontWeight.Medium)
    val titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp, fontWeight = FontWeight.Medium)
    val bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.5.sp, fontWeight = FontWeight.Normal)
    val bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.2.sp, fontWeight = FontWeight.Normal)
    val bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp, fontWeight = FontWeight.Normal)
    val labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp, fontWeight = FontWeight.Medium)
    val labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.5.sp, fontWeight = FontWeight.Medium)
    val labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.5.sp, fontWeight = FontWeight.Medium)
}

val LocalDsEmphasized = staticCompositionLocalOf { DsEmphasized }

/**
 * 尺寸常量。数值均为真值 dp（截图 px ÷ 2.75），来源见 。
 */
object DsSize {
    // 顶栏
    val topBarHeight = 52.dp
    val topBarIcon = 24.dp
    val topBarIconBox = 44.dp
    val topBarStartPadding = 4.dp
    val topBarGap = 6.dp                                   // M157：官方顶部图标中心间距 143px=52dp（原 8dp→6dp）

    // 通用
    val pagePadding = 16.dp

    // 平板/折叠屏：聊天内容列的最大宽度。手机上 360~430dp 永远小于它，等于不生效；
    // 平板横屏时不至于把一行字拉成 1000dp 长。
    val contentMaxWidth = 760.dp
    // 首页
    val welcomeRowHeight = 48.dp                       // 132px 行容器 [0,955][1080,1087]
    val welcomeGap = (60f / DS_PX_PER_DP).dp           // 21.82dp：欢迎行底 1087 → 滑块顶 1147
    val welcomeLogo = 40.dp
    val welcomeLogoWide = 64.dp                       // 平板/宽屏空态鲸鱼                            // 官方空态鲸鱼约屏宽 10%（≈40dp）
    val welcomeLogoGap = 20.dp                         // 鲸鱼底 → 文案顶 ≈20dp（竖排）
    val modeRowWidth = (842f / DS_PX_PER_DP).dp        // 306.18dp：轨道 [119,1155][961,1271]
    val modeRowHeight = 48.dp                          // 132px：滑块/段高
    val modeTrackHeight = (116f / DS_PX_PER_DP).dp     // 42.18dp：轨道高
    val modeSegmentWidth = (413f / DS_PX_PER_DP).dp    // 150.18dp：段宽
    val modeThumbWidth = (443f / DS_PX_PER_DP).dp      // 161.09dp：滑块宽 [112,1147][555,1278]
    val modeThumbOverhangX = (15f / DS_PX_PER_DP).dp   // 5.45dp：滑块相对段左右外扩
    val modeTrackInset = (8f / DS_PX_PER_DP).dp        // 2.91dp：轨道相对滑块内缩
    val modeIcon = 14.dp
    val modeIconGap = 5.dp

    // 输入区（截图 px ÷ 2.75：胶囊填充区 83..321 = 239px 宽，2187..2274 = 88px 高）
    val inputCardMargin = 12.dp
    val inputCardRadius = 28.dp
    val inputCardPanelPaddingH = 12.dp
    val inputCardPanelPaddingEnd = 12.dp
    val inputCardPanelPaddingTop = 4.dp
    val inputCardPanelPaddingBottom = 6.5.dp
    val inputFieldHeight = 50.dp                       // 字段框 [2026..2164] 138px
    val inputFieldTopPadding = 11.5.dp                 // EditText 内部，命中提示墨迹 2069
    val inputFieldStartPadding = 5.4.dp                // 提示墨迹 x=83（行左 66 + 15px + bearing）
    val inputFieldGap = 1.7.dp
    val inputRowHeight = 44.dp
    val toolPillHeight = 32.dp
    val toolPillPaddingH = 12.dp
    val toolPillIcon = 16.dp
    val toolPillGap = 4.dp
    val toolPillSpacing = 8.4.dp
    val inputActionBox = 36.dp
    val inputActionGap = 8.dp
    val inputActionIcon = 26.dp

    // 用户消息长按菜单（原版 longpress_user.xml：卡宽 122dp、行距 133px、左侧浮层）
    // M127：官方长按菜单宽 ≈206dp（AI 566px / 用户 583px 量测）
    val userMenuWidth = 208.dp                // M428：官方 AppContextMenuDefaults 最小宽 208dp
    val userMenuRowHeight = 48.dp
    val userMenuRadius = 16.dp
    val userMenuStartPadding = 15.dp                    // M173：官方菜单图标 x302（18dp→15dp）
    val userMenuEndPadding = 8.dp                        // 原版 10dp；这里留 8dp 保证 16sp「选择文本」4 字不裁
    val userMenuIcon = 20.dp
    val userMenuIconGap = 12.dp                         // M173：官方图标→文字间距 40px（10dp→12dp）
    val userMenuGap = (6f / DS_PX_PER_DP).dp              // 2.18dp：卡右缘距气泡左缘 6px
    val userMenuTopOffset = (19.5f / DS_PX_PER_DP).dp    // M172：官方用户菜单卡顶 = 气泡文本顶 -50px（实测 复制 y357、气泡文本顶 335）

    // 会话页
    val messageListPaddingH = 16.dp
    val messageColumnExtraInset = 8.dp
    // 原版消息行上下各 ~31px=11.27dp；列表顶 10dp：首条气泡顶 = 246+27.5+31.6 ≈ 305px
    val messageRowPaddingV = 12.dp
    val messageListPaddingTop = 10.dp

    // P1：docs3/corner-radius.tsv 未命中 60 行的常用半径（34 个组件）
    val radiusCard = 24.dp          // ChatInputTip top / 卡片
    val radiusSmall = 4.dp          // ChatInputFieldBannerV3 bottom
    val radiusIcon = 10.dp          // ChatFileIconContainer
    val radiusTiny = 3.dp           // DeepSeekTheme 小角
    val radiusScrim = 36.dp         // ContentScrim start
    val radiusBadge = 8.dp          // 徽标
    val radiusSearchResult = 11.dp  // ChatSearchResultIndexItem
    val radiusFileItem = 18.dp      // FileItemScaffold
    val radiusHuge = 100.dp         // 超大圆角
    val userBubbleRadius = 22.dp
    val userBubblePaddingH = 16.dp
    // 官方气泡高 128px：文本行盒 72 + 上下各 28px → 10.25dp（原来 11dp 会高 4px）
    val userBubblePaddingV = 10.25.dp
    val actionIcon = 20.dp
    val actionGap = 20.dp
    val thinkChevron = 20.dp
    val citationRadius = 8.dp

    // 侧边栏
    val drawerWidth = 314.dp
    val drawerSearchHeight = 48.dp
    val drawerRowHeight = 48.dp
    val drawerRowInnerHeight = 44.dp
    val drawerRowRadius = 16.dp
    val drawerItemPaddingH = 22.dp
    val drawerAvatar = 36.dp

    // 设置页
    val settingsCardRadius = 16.dp
    val settingsRowHeight = 48.dp
    val settingsRowPaddingStart = 14.dp
    // M233 试验：官方很可能就是 24dp 图标盒
    val settingsItemIcon = 24.dp
    val settingsIconGap = 12.dp
    val settingsSectionStartInset = 16.dp
    val settingsTopBarHeight = 44.dp
    val settingsBackCircle = 32.dp

    // 弹层
    val dialogRadius = 28.dp
}
