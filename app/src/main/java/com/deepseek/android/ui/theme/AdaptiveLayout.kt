package com.deepseek.android.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 宽窄档位。断点用 Material 3 的通用值（600dp / 840dp），不针对某一台设备写死。
 */
enum class DsWidthClass { Compact, Medium, Expanded }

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
        w >= 840 -> DsWidthClass.Expanded
        w >= 600 -> DsWidthClass.Medium
        else -> DsWidthClass.Compact
    }
    val contentMaxWidth = when (widthClass) {
        DsWidthClass.Compact -> w.dp
        // 中屏：留 3% 边距，视觉上接近官方平板的「卡片几乎贴边」
        DsWidthClass.Medium -> (w * 0.94f).dp
        // 大屏：单行文字不超过约 70 个汉字，超出部分居中留白
        DsWidthClass.Expanded -> (w * 0.72f).dp.coerceIn(640.dp, 1040.dp)
    }
    val drawerWidth = when (widthClass) {
        DsWidthClass.Compact -> minOf(326.dp, (w * 0.8f).dp)
        DsWidthClass.Medium -> (w * 0.46f).dp
        DsWidthClass.Expanded -> (w * 0.32f).dp.coerceIn(320.dp, 460.dp)
    }
    val heroLogo = when (widthClass) {
        DsWidthClass.Compact -> 40.dp
        DsWidthClass.Medium -> 56.dp
        DsWidthClass.Expanded -> 64.dp
    }
    val heroFont = when (widthClass) {
        DsWidthClass.Compact -> 19f
        DsWidthClass.Medium -> 21f
        DsWidthClass.Expanded -> 23f
    }
    return DsAdaptive(
        widthClass = widthClass,
        contentMaxWidth = contentMaxWidth,
        drawerWidth = drawerWidth,
        heroLogo = heroLogo,
        heroFontSize = heroFont.sp,
        heroLineHeight = (heroFont * 1.45f).sp,
    )
}
