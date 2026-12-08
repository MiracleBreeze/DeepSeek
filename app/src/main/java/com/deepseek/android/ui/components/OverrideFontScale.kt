package com.deepseek.android.ui.components

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.fontscaling.FontScaleConverter
import androidx.compose.ui.unit.fontscaling.FontScaleConverterFactory
import androidx.compose.ui.unit.sp

/**
 * M518：参照官方行为的 `OverrideFontScale`——
 * 让字号走**平台的非线性字体缩放曲线**，而不是 Compose 默认的线性 `sp × fontScale`。
 *
 * ## 官方证据
 * - `13_字号定标实验结论.md` ：dex 里有
 *   （`Compose.kt:12`），落在 `Lj40;->q()` case 2 / `Lld;->case 1`；实现 // 是
 *   LayoutModifierNode，用 （Density）改写度量，**外层倍率常量 `1.0f`**（不额外放大，只接管换算）。
 * - 同包内有 （`FontScaleConverter`：`a[]` fromSp、`b[]` toDp）与 /
 *   （`LinearFontScaleConverter`）→ 官方**已适配非线性缩放**。
 * -  实测：font_scale 1.15/1.2/1.3/1.4 渲染完全相同（ROM 档位量化），
 *   小字号（12–13sp）被放大 ×1.37–1.40、大字号只 ×1.18。
 *
 * ## 为什么不能直接包 Density
 * Compose 的 `Density.toPx(TextUnit)` 是接口里的成员扩展默认实现（`sp × fontScale × density`），
 * 实现方**无法拦截**。所以这里改成：**把每个字号先按非线性曲线换算成 dp，再交给 Compose**
 * （`TextUnit` 的 Dp 类型只乘 density，不再乘 fontScale）。
 *
 * 目标像素：`px = converter.convertSpToDp(sp) × density`（与 Android 14 平台 `DensityWithConverter` 同公式）。
 * 由于 Compose 的 `TextUnit` 只有 sp/em 两种类型，本实现把目标 px 反解成等效 sp：
 * `fakeSp = convertSpToDp(sp) / fontScale`，交给 Compose 再做线性换算后正好等于目标 px。
 *
 * ## 生效范围
 * 通过 [DsOverrideFontScale] 提供、用 [dsSp] 读取，只作用于**显式套了的**组件（当前：用量面板）。
 * 证据只覆盖面板，没有证据说官方对所有界面都套，所以不擅自全局生效。
 *
 * ## API 34+
 * Android 14 起平台已做非线性换算，这里 [dsSp] 直接返回原始 sp，避免二次缩放。
 */
val LocalDsTypeScale = compositionLocalOf<(Float) -> TextUnit> { { it.sp } }

/** 非线性放大的整体倍率（以 [reference] 号字为基准），用于让「固定 dp 的表格列宽」也跟着放大。 */
val LocalDsFontRatio = compositionLocalOf { 1f }

@Composable
fun DsOverrideFontScale(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val convert = remember(density.fontScale) { buildConverter(density.fontScale, Build.VERSION.SDK_INT) }
    val ratio = remember(density.fontScale) { fontRatio(14f, density.fontScale, Build.VERSION.SDK_INT) }
    CompositionLocalProvider(
        LocalDsTypeScale provides convert,
        LocalDsFontRatio provides ratio,
        content = content,
    )
}

/** 面板里所有字号都过它：是 sp，但在非线性缩放下先折算成 dp。 */
@Composable
fun dsSp(value: Float): TextUnit = LocalDsTypeScale.current(value)

internal fun buildConverter(fontScale: Float, sdkInt: Int): (Float) -> TextUnit {
    val identity: (Float) -> TextUnit = { it.sp }
    if (sdkInt >= 34) return identity           // 平台已非线性
    if (fontScale == 1f) return identity        // 1.0 时曲线≈线性，无需折算
    val converter: FontScaleConverter =
        runCatching { FontScaleConverterFactory.forScale(fontScale) }.getOrNull() ?: return identity
    // Compose 只有 sp/em 两种 TextUnit，没有 dp 型字号 → 折算成「等效 sp」：
    //   fakeSp × fontScale × density = convertSpToDp(sp) × density
    return { sp -> (converter.convertSpToDp(sp) / fontScale).sp }
}

/** 非线性放大倍率：reference 号字在该 fontScale 下的实际放大比（无转换表时 1.0）。 */
fun fontRatio(reference: Float, fontScale: Float, sdkInt: Int): Float {
    if (sdkInt >= 34 || fontScale == 1f) return 1f
    val dp = nonlinearDp(reference, fontScale) ?: return 1f
    return dp / reference
}

/** 纯函数版，便于单测：返回该字号折算后的 dp 值（无转换表时返回 null）。 */
fun nonlinearDp(sp: Float, fontScale: Float): Float? =
    runCatching { FontScaleConverterFactory.forScale(fontScale)?.convertSpToDp(sp) }.getOrNull()

