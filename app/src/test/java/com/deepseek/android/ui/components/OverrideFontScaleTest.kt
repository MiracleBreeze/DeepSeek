package com.deepseek.android.ui.components

import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M518：非线性字体缩放（参照官方行为 `OverrideFontScale`）。
 *
 * 依据：`取证2/13_字号定标实验结论.md` —— 官方打包 `FontScaleConverter`/`LinearFontScaleConverter`，
 * 且该 ROM 上小字号放大 ×1.37–1.40（非线性），Compose 默认是线性 `sp × fontScale`。
 */
class OverrideFontScaleTest {

    @Test
    fun fontScaleOneIsIdentity() {
        // font_scale = 1.0：不做任何折算
        assertEquals(14f, buildConverter(1f, 33).invoke(14f).value, 0.001f)
        assertEquals(1f, fontRatio(14f, 1f, 33), 0.0001f)
    }

    @Test
    fun android14AndAboveIsIdentity() {
        // API 34+ 平台自己就是非线性，不再包装，避免二次缩放
        assertEquals(14f, buildConverter(1.3f, 34).invoke(14f).value, 0.001f)
        assertEquals(1f, fontRatio(14f, 1.3f, 34), 0.0001f)
    }

    @Test
    fun largeFontScaleIsNotLinear() {
        // 1.3 档：非线性曲线给出的等效字号应大于线性值 14×1.3=18.2 的「换算口径」比较方式：
        // 这里比较 convertSpToDp(14) 相对 14 的倍率，必须 > 1.3（非线性 > 线性），且小于 1.6
        val ratio = fontRatio(14f, 1.3f, 33)
        assertTrue("ratio=$ratio 应大于线性 1.3", ratio > 1.3f)
        assertTrue("ratio=$ratio 不应离谱", ratio < 1.6f)
    }

    @Test
    fun smallTextScalesMoreThanLargeText() {
        // 非线性特征：小字号倍率 > 大字号倍率
        val small = fontRatio(12f, 1.3f, 33)
        val large = fontRatio(28f, 1.3f, 33)
        assertTrue("小字号 $small 应大于 大字号 $large", small > large)
    }

    @Test
    fun unknownScaleFallsBackToIdentity() {
        // 1.05 这种不在转换表里的档位 → 退回线性，不崩
        val tu: TextUnit = buildConverter(1.05f, 33).invoke(14f)
        assertTrue(tu.value > 0f)
        assertEquals(TextUnitType.Sp, tu.type)
    }
}
