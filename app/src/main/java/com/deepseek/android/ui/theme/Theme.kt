package com.deepseek.android.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * Material3 ColorScheme 是**原版真值**，
 * 但它并不等于界面实际用色：
 *   - 品牌蓝是资源 color/primary = #426EFE（dark #507BF2），不是 primary(#004CA7)
 *   - 页面底色是 #FFFFFF / #0F0F0F，不是 background(#F9F9FF)
 * 界面实际用色见 [DsColors]，这里只保留 M3 语义色供少数 Material 组件使用。
 */
private val LightColors = lightColorScheme(
    primary = Color(0xFF004CA7),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF2170E4),
    onPrimaryContainer = Color(0xFFFFFFFF),
    inversePrimary = Color(0xFFADC6FF),
    secondary = Color(0xFF004CA7),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF2170E4),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFF004CA7),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF2170E4),
    onTertiaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFFF9F9FF),
    onBackground = Color(0xFF191B23),
    surface = Color(0xFFF9F9FF),
    onSurface = Color(0xFF191B23),
    surfaceVariant = Color(0xFFDEE2F2),
    onSurfaceVariant = Color(0xFF424754),
    surfaceTint = Color(0xFF004CA7),
    inverseSurface = Color(0xFF2E3038),
    inverseOnSurface = Color(0xFFEFF0FA),
    error = Color(0xFFEF4444),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF727785),
    outlineVariant = Color(0xFFC2C6D6),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF9F9FF),
    surfaceDim = Color(0xFFD8D9E3),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFADC6FF),
    onPrimary = Color(0xFF002E6A),
    primaryContainer = Color(0xFF2170E4),
    onPrimaryContainer = Color(0xFFFFFFFF),
    inversePrimary = Color(0xFF005AC2),
    secondary = Color(0xFFADC6FF),
    onSecondary = Color(0xFF002E6A),
    secondaryContainer = Color(0xFF2170E4),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFFADC6FF),
    onTertiary = Color(0xFF002E6A),
    tertiaryContainer = Color(0xFF2170E4),
    onTertiaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFF10131A),
    onBackground = Color(0xFFE1E2EC),
    surface = Color(0xFF10131A),
    onSurface = Color(0xFFE1E2EC),
    surfaceVariant = Color(0xFF424754),
    onSurfaceVariant = Color(0xFFC2C6D6),
    surfaceTint = Color(0xFFADC6FF),
    inverseSurface = Color(0xFFE1E2EC),
    inverseOnSurface = Color(0xFF2E3038),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF8C909F),
    outlineVariant = Color(0xFF424754),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF363941),
    surfaceDim = Color(0xFF10131A),
    surfaceContainer = Color(0xFF171717),
    surfaceContainerHigh = Color(0xFF171717),
    surfaceContainerHighest = Color(0xFF171717),
    surfaceContainerLow = Color(0xFF171717),
    surfaceContainerLowest = Color(0xFF171717),
)

/** 基础 token 的 letterSpacing 被原版统一覆写为 0.01em（typography.tsv LIMITATIONS#3）。 */
private val Ls = 0.01.em

/**
 * Material3 Typography：15 个基础 token，字重只有 400/500
 * （原版另有 15 个 *Emphasized，M3 公开 API 无此字段，用 [DsType] 逐处替代）。
 */
private val DsMaterialTypography = Typography(
    displayLarge = TextStyle(fontSize = 57.sp, lineHeight = 64.sp, letterSpacing = Ls, fontWeight = FontWeight.Normal),
    displayMedium = TextStyle(fontSize = 45.sp, lineHeight = 52.sp, letterSpacing = Ls, fontWeight = FontWeight.Normal),
    displaySmall = TextStyle(fontSize = 36.sp, lineHeight = 44.sp, letterSpacing = Ls, fontWeight = FontWeight.Normal),
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, letterSpacing = Ls, fontWeight = FontWeight.Normal),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, letterSpacing = Ls, fontWeight = FontWeight.Normal),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, letterSpacing = Ls, fontWeight = FontWeight.Normal),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = Ls, fontWeight = FontWeight.Normal),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = Ls, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = Ls, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = Ls, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = Ls, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = Ls, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = Ls, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = Ls, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = Ls, fontWeight = FontWeight.Medium),
)

/**
 * 三条主题路径的纯解析：
 *  - "system" → 跟随系统 uiMode
 *  - "dark"   → 应用内强制深色（**不写 uiMode / 不调 AppCompatDelegate**，对应原版 Theme.kt:56 的 ForceDark）
 *  - "light"  → 应用内强制浅色
 */
fun resolveColorMode(mode: String, systemDark: Boolean): Boolean = when (mode) {
    "dark" -> true
    "light" -> false
    else -> systemDark
}

fun isSystemDark(context: Context): Boolean =
    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

/** 设置项 "系统 / 浅色 / 深色" → 是否深色。 */
@Composable
fun resolveDarkTheme(mode: String): Boolean = resolveColorMode(mode, isSystemInDarkTheme())

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 把解析后的明暗同步到窗口层：窗口底色 + 状态栏/导航栏图标明暗。
 * 强制深色时 uiMode 仍是系统值，这里必须显式改，否则状态栏图标会跟系统反着来。
 */
fun applyWindowTheme(activity: Activity, dark: Boolean, background: Color? = null) {
    val colors = if (dark) DarkDsColors else LightDsColors
    val bg = (background ?: colors.pageBg).toArgb()
    activity.window.setBackgroundDrawable(ColorDrawable(bg))
    @Suppress("DEPRECATION")
    activity.window.statusBarColor = bg
    // M286：导航栏必须保持透明（不能填页面色）。原来填成 bg 等于在底部盖了一条不透明色带，
    // 把输入栏下方「回答由 AI 生成，仅供参考」的下半截整块挡住（官方是 edge-to-edge，文字能画进手势区）。
    @Suppress("DEPRECATION")
    activity.window.navigationBarColor = android.graphics.Color.TRANSPARENT
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
        activity.window.isNavigationBarContrastEnforced = false
    }
    WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
        isAppearanceLightStatusBars = !dark
        isAppearanceLightNavigationBars = !dark
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DsgoogTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    /** 可选的窗口/系统栏底色（用于个别页面，如通话页官方固定 #F8F8F8）。 */
    windowBackground: Color? = null,
    /** 用户选择的字体大小倍率（1.0/1.1/1.2），叠加在 DS_UI_SCALE 之上。 */
    uiScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkDsColors else LightDsColors
    val base = LocalDensity.current
    // 参照原版 FontSizeManager.ProvideDensity：只缩放 px/dp 刻度，
    // 文字随之等比缩放（Compose 里 sp→px = value × density × fontScale，fontScale 保持不动）。
    val scaled = remember(base, uiScale) {
        // DS_UI_SCALE 参照原版全局刻度；用户“字体大小”只放大字体，所以乘在 fontScale 上（不缩 dp）。
        Density(density = base.density * DS_UI_SCALE, fontScale = base.fontScale * uiScale)
    }
    // 主题切换（含强制深色/浅色）时同步窗口底色与系统栏图标；跟随系统时随重组自动生效。
    val view = LocalView.current
    LaunchedEffect(darkTheme) {
        if (!view.isInEditMode) {
            view.context.findActivity()?.let { applyWindowTheme(it, darkTheme, windowBackground) }
        }
    }
    CompositionLocalProvider(
        LocalDsColors provides colors,
        LocalDsType provides DsType,
        LocalDsEmphasized provides DsEmphasized,
        LocalDensity provides scaled,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = DsMaterialTypography,
        ) {
            // 官方全局 RippleAlpha(0.06f)：按压 0.06，focus/hover 0.03；Material 默认更重
            CompositionLocalProvider(
                LocalRippleConfiguration provides RippleConfiguration(
                    rippleAlpha = RippleAlpha(
                        draggedAlpha = 0.06f,
                        focusedAlpha = 0.03f,
                        hoveredAlpha = 0.03f,
                        pressedAlpha = 0.06f,
                    ),
                ),
            ) {
                // M530：全局关掉「点按水波纹/按压黑影」——官方几乎看不到这种反馈，
                // 我们在多选、抽屉行、消息动作等处都能看到明显黑影。
                // 注意：Material3 的 Button/TextButton 用的是组件内部 ripple()，不受这里影响，
                // 仍保留 0.06 的轻微按压反馈。
                CompositionLocalProvider(LocalIndication provides DsNoIndication) {
                    content()
                }
            }
        }
    }
}

/**
 * M530：什么都不画的 Indication —— 彻底去掉 `Modifier.clickable/selectable` 的默认水波纹。
 *
 * Compose 1.7 起旧的 `Indication`/`IndicationInstance` 已废弃（编译按错误处理），
 * 要用 `IndicationNodeFactory` + 一个只画内容的 `DrawModifierNode`。
 */
private class DsNoIndicationNode : androidx.compose.ui.Modifier.Node(),
    androidx.compose.ui.node.DrawModifierNode {
    override fun androidx.compose.ui.graphics.drawscope.ContentDrawScope.draw() {
        drawContent()
    }
}

private object DsNoIndication : androidx.compose.foundation.IndicationNodeFactory {
    override fun create(
        interactionSource: androidx.compose.foundation.interaction.InteractionSource,
    ): androidx.compose.ui.node.DelegatableNode = DsNoIndicationNode() // 每次都要新实例：Modifier.Node 不能共享

    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 0
}
