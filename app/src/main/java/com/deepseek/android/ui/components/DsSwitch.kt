package com.deepseek.android.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.deepseek.android.ui.theme.LocalDsColors

/**
 * M649：**统一开关样式**（官方那个绿色）。
 *
 * 之前各页面的 `Switch` 各写各的：有的是 Material 默认蓝、有的 `#23C55E`、有的 `#22C55E`、
 * 有的是 `#00B747`。用户要求统一成「个性化」页里那个官方绿色。
 *
 * 颜色取值：
 * - 官方真实值来自设备截图采样（2026-11-29，个性化页开关）：`#01B748 / #00B848`，
 *   取整为 **`#00B747`**（与早期 `m239_official_font.png` 的采样一致）；
 * - 未选中轨道用主题里的 `borderMuted`，拇指跟随白色、描边透明（避免默认描边看着像灰边）。
 */
@Composable
fun DsSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = LocalDsColors.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = Color(0xFF00B747),
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = colors.borderMuted,
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}

/** 官方开关尺寸（Material 默认已是 52×32dp，这里只是给需要显式指定的地方用）。 */
val DsSwitchSize = Modifier.size(width = 52.dp, height = 32.dp)
