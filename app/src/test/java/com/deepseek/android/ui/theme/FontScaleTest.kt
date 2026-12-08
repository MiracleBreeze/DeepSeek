package com.deepseek.android.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体大小档位换算：设置页滑块（6 档）与预览气泡共用。
 * 越界时不能抛异常（滑块拖到端点会传 -1/6 这类值）。
 */
class FontScaleTest {

    @Test
    fun standardStepIsOne() {
        assertEquals(1.0f, fontStepToScale(2), 0.0001f)
    }

    @Test
    fun scalesAreMonotonic() {
        val scales = (0 until FONT_STEP_COUNT).map { fontStepToScale(it) }
        assertEquals(scales.sorted(), scales)
        assertTrue(scales.first() < 1.0f)
        assertTrue(scales.last() > 1.0f)
    }

    /** 官方滑块 7 档，档位表不能悄悄退回 6 档。 */
    @Test
    fun hasSevenStepsMatchingOfficial() {
        assertEquals(7, FONT_STEP_COUNT)
        val official = floatArrayOf(0.91f, 0.95f, 1.0f, 1.10f, 1.19f, 1.365f, 1.52f)
        for (i in official.indices) {
            assertEquals(official[i], fontStepToScale(i), 0.0001f)
        }
    }

    @Test
    fun outOfRangeStepsAreClamped() {
        assertEquals(fontStepToScale(0), fontStepToScale(-5), 0.0001f)
        assertEquals(fontStepToScale(FONT_STEP_COUNT - 1), fontStepToScale(99), 0.0001f)
    }
}
