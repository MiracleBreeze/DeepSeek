package com.deepseek.android.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deepseek.android.R
import com.deepseek.android.ui.theme.LocalDsColors

/**
 * 单选弹窗（官方「语言」与「外观」共用同一套样式）。
 *
 * 真值（`re/orig_lang.png`、`re/orig_theme.png`）：
 * 291dp 宽、28dp 圆角、标题 17sp 居中 + 分割线 + 单选行（24dp 圆点、选中黑实心）+ 分割线 + 蓝色「确认」。
 * 语言有顶部地球图标、行距 52dp；外观无图标、行距 56dp。
 */
@Composable
fun RadioListDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    iconRes: Int? = null,
    rowHeight: Dp = 52.dp,
    rowPaddingH: Dp = 16.dp,
    maxListHeight: Dp = 292.dp,
) {
    val colors = LocalDsColors.current
    val density = LocalDensity.current
    var sel by remember { mutableStateOf(selected) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalDensity provides density) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                // 官方深色弹窗底色 #333333（与输入卡 #242424 不同），浅色同为 #FFFFFF
                color = colors.dialogBg,
                modifier = Modifier.width(291.dp),
            ) {
                Column {
                    Spacer(Modifier.height(20.dp))
                    if (iconRes != null) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Image(
                                painter = painterResource(iconRes),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                colorFilter = ColorFilter.tint(colors.textPrimary),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    Text(
                        text = title,
                        fontSize = 17.sp,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = colors.hairline, thickness = 0.5.dp)

                    Column(modifier = Modifier.heightIn(max = maxListHeight).verticalScroll(rememberScrollState())) {
                        options.forEach { (id, label) ->
                            RadioRow(label, sel == id, rowHeight, rowPaddingH) { sel = id }
                        }
                    }

                    HorizontalDivider(color = colors.hairline, thickness = 0.5.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clickable { onConfirm(sel) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "确认", fontSize = 16.sp, color = colors.brand)
                    }
                }
            }
        }
    }
}

@Composable
private fun RadioRow(label: String, selected: Boolean, rowHeight: Dp, rowPaddingH: Dp, onClick: () -> Unit) {
    val colors = LocalDsColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .clickable(onClick = onClick)
            .padding(horizontal = rowPaddingH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .then(
                    if (selected) {
                        // 官方：选中 = 描边圆环 + 圆心实心点（浅色黑、深色白，re/r62_radio_dark.png）
                        Modifier.border(2.dp, colors.textPrimary, CircleShape)
                    } else {
                        Modifier.border(1.5.dp, colors.radioOutline, CircleShape)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(Modifier.size(10.dp).background(colors.textPrimary, CircleShape))
            }
        }
        Spacer(Modifier.width(16.dp))
        // 官方 SingleChoiceItem：15sp / 500
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
            color = colors.textPrimary,
        )
    }
}

/**
 * 语言选择弹窗。
 *
 * 官方列表是 Android 13 per-app language 的完整语言表（系统/中文简繁/English/አማርኛ/العربية/…）。
 * clone 目前只内置中文文案，因此只列 **系统 / 中文 (简体中文) / English**，其余语言待引入语言包后再补。
 */
@Composable
fun LanguageDialog(selected: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    RadioListDialog(
        title = "语言",
        options = listOf(
            "system" to "系统",
            "zh" to "中文 (简体中文)",
            "en" to "English",
        ),
        selected = selected,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        iconRes = R.drawable.ic_globe_language_outline_20,
        rowHeight = 52.dp,
    )
}

/** 外观选择弹窗（官方：无图标、行距 56dp、系统/浅色/深色）。 */
@Composable
fun ThemeDialog(selected: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    RadioListDialog(
        title = "外观",
        options = listOf(
            "system" to "系统",
            "light" to "浅色",
            "dark" to "深色",
        ),
        selected = selected,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        iconRes = null,
        rowHeight = 56.dp,
        rowPaddingH = 20.dp,
    )
}
