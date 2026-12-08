package com.deepseek.android.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.deepseek.android.ui.theme.LocalDsColors

data class DsMenuItem(
    val label: String,
    val icon: Int? = null,
    val danger: Boolean = false,
    val onClick: () -> Unit,
)

/** 危险项（删除）用的红色，与设置页「注销账号」一致。 */
private val DangerRed = androidx.compose.ui.graphics.Color(0xFFEF4444)

/**
 * 原版 `AppContextMenu` 的 2.75 版本（docs3/corner-radius：AppContextMenuDefaults 16dp；
 * text-style：textStyle 16sp；P1 侧栏/更多菜单共用）。
 *
 * 用自定义 Popup 而不是 M3 `DropdownMenu`：后者的容器/行在 Dialog/Popup 子组合里会退回 3.0。
 */
@Composable
fun DsContextMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    items: List<DsMenuItem>,
    positionProvider: PopupPositionProvider,
    width: androidx.compose.ui.unit.Dp = 122.dp,
) {
    if (!expanded) return
    val colors = LocalDsColors.current
    val density = LocalDensity.current
    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        CompositionLocalProvider(LocalDensity provides density) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.menuBg,
                shadowElevation = 8.dp,
                modifier = Modifier.width(width),
            ) {
                Column {
                    items.forEachIndexed { index, item ->
                        if (index > 0) {
                            HorizontalDivider(color = colors.hairline, thickness = 0.4.dp)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable { item.onClick() }
                                .padding(start = 18.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (item.icon != null) {
                                Image(
                                    painter = painterResource(item.icon),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    colorFilter = ColorFilter.tint(
                                        if (item.danger) DangerRed else colors.textPrimary,
                                    ),
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(
                                text = item.label,
                                fontSize = 16.sp,
                                lineHeight = 24.sp,
                                letterSpacing = 0.sp,
                                color = if (item.danger) DangerRed else colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Clip,
                                modifier = Modifier.heightIn(min = 24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
