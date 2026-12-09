package com.deepseek.android.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 宽窄档位。断点取 Android 官方「窗口大小类别」的五个宽度类，
 * 不针对某一台设备写死：<600 / 600–839 / 840–1199 / 1200–1599 / ≥1600。
 */
enum class DsWidthClass { Compact, Medium, Expanded, Large, ExtraLarge }

/**
 * 由屏幕宽度实时算出来的布局参数。
 *
 * 所有值都是「屏宽的比例 + 一个合理上下限」，不是针对某台机器的固定 dp：
 * 手机（<600dp）保持原有像素不动，中屏（600~839dp，多数竖屏平板）按比例放到接近满宽，
 * 大屏（≥840dp，横屏平板/桌面）限制阅读宽度并居中。
 */
@Immutable
data class DsAdaptive(
    val widthClass: DsWidthClass,
    /** 聊天/设置内容列的最大宽度 */
    val contentMaxWidth: Dp,
    /** 侧栏宽度 */
    val drawerWidth: Dp,
    /** 空态鲸鱼尺寸 */
    val heroLogo: Dp,
    val heroFontSize: TextUnit,
    val heroLineHeight: TextUnit,
)

@Composable
fun rememberDsAdaptive(): DsAdaptive {
    val w = LocalConfiguration.current.screenWidthDp
    val widthClass = when {
        w >= 1600 -> DsWidthClass.ExtraLarge
        w >= 1200 -> DsWidthClass.Large
        w >= 840 -> DsWidthClass.Expanded
        w >= 600 -> DsWidthClass.Medium
        else -> DsWidthClass.Compact
    }
    // 手机（Compact）必须逐像素保持原样：内容列 = 屏宽，不额外加边距。
    // 官方手机端就是贴边的（顶栏汉堡/图标贴屏幕两侧、输入卡只留自己的 12dp），
    // 早先在这一档也减了 32dp 边距，把整屏内容压窄、输入卡右侧被挤掉一截。
    val margin = when (widthClass) {
        DsWidthClass.Compact -> 0.dp
        DsWidthClass.Medium -> 24.dp
        DsWidthClass.Expanded -> 24.dp
        DsWidthClass.Large -> 32.dp
        DsWidthClass.ExtraLarge -> 32.dp
    }
    val readableCap = when (widthClass) {
        DsWidthClass.Compact -> Dp.Infinity
        DsWidthClass.Medium -> Dp.Infinity
        DsWidthClass.Expanded -> 920.dp
        DsWidthClass.Large -> 1040.dp
        DsWidthClass.ExtraLarge -> 1040.dp
    }
    val contentMaxWidth = minOf(w.dp - margin * 2, readableCap)
    // 抽屉：手机上保持原观感；平板上按屏宽取比例，但不超过 M3 模态抽屉的 400dp 上限
    val drawerWidth = when (widthClass) {
        DsWidthClass.Compact -> minOf(326.dp, (w * 0.8f).dp)
        DsWidthClass.Medium -> (w * 0.46f).dp
        else -> minOf((w * 0.34f).dp, 400.dp)
    }
    // Compact 一律照抄 Tokens 里的原始值（鲸鱼 40dp、正文 19sp/28sp），
    // 手机端连行高都不能浮点化，否则空态文案会比官方高半像素、整块往下漂。
    val heroLogo = when (widthClass) {
        DsWidthClass.Compact -> 40.dp
        DsWidthClass.Medium -> 56.dp
        DsWidthClass.Expanded -> 64.dp
        DsWidthClass.Large -> 72.dp
        DsWidthClass.ExtraLarge -> 72.dp
    }
    val heroFont = when (widthClass) {
        DsWidthClass.Compact -> 19f
        DsWidthClass.Medium -> 21f
        DsWidthClass.Expanded -> 23f
        DsWidthClass.Large -> 24f
        DsWidthClass.ExtraLarge -> 24f
    }
    return DsAdaptive(
        widthClass = widthClass,
        contentMaxWidth = contentMaxWidth,
        drawerWidth = drawerWidth,
        heroLogo = heroLogo,
        heroFontSize = heroFont.sp,
        heroLineHeight = if (widthClass == DsWidthClass.Compact) 28.sp else (heroFont * 1.45f).sp,
    )
}
