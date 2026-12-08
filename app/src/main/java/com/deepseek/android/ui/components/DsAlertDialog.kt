package com.deepseek.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deepseek.android.ui.theme.LocalDsColors

/**
 * 原版 `AppAlertDialogV2` 的 2.75 版本。
 *
 * 原版值（docs3/text-style.tsv、component-constants.tsv）：
 * - 标题 17/24 / 500，正文 14/20 / 400，动作 16/20 / 500
 * - 内边距 24dp，宽度 280..560dp（AppAlertDialogDefaults.adaptiveWidth=560）
 *
 * M3 `AlertDialog` 的 Dialog 子组合会退回系统 3.0；这里用自定义 Dialog + 显式 2.75 内容。
 */
@Composable
fun DsAlertDialog(
    onDismissRequest: () -> Unit,
    title: String,
    message: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    dismissText: String? = null,
    onDismiss: (() -> Unit)? = null,
    /** 官方「退出登录」这类确认框是居中标题/正文 + 左右分列按钮（实测 取消在左、退出登录在右）。 */
    centerLayout: Boolean = false,
) {
    val colors = LocalDsColors.current
    val density = LocalDensity.current
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxSize().padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalDensity provides density) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.dialogBg,
                    shadowElevation = 24.dp,
                    modifier = (if (centerLayout) Modifier.width(291.dp) else Modifier.widthIn(min = 280.dp, max = 560.dp))
                        // 官方居中确认框视觉中心比屏幕中心低约 11dp（实测退出登录弹窗）
                        .then(if (centerLayout) Modifier.offset(y = 11.dp) else Modifier),
                ) {
                    Column(Modifier.padding(24.dp)) {
                        Text(
                            text = title,
                            style = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
                            color = colors.textPrimary,
                            textAlign = if (centerLayout) TextAlign.Center else TextAlign.Start,
                            modifier = if (centerLayout) Modifier.fillMaxWidth().heightIn(min = 24.dp) else Modifier.heightIn(min = 24.dp),
                        )
                        if (message != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = message,
                                style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
                                color = colors.textSecondary,
                                textAlign = if (centerLayout) TextAlign.Center else TextAlign.Start,
                                modifier = if (centerLayout) Modifier.fillMaxWidth() else Modifier,
                            )
                        }
                        if (content != null) {
                            Spacer(Modifier.height(8.dp))
                            content()
                        }
                        if (confirmText != null || dismissText != null) {
                            Spacer(Modifier.height(20.dp))
                            Row(
                                Modifier.fillMaxWidth()
                                    // 官方按钮文字离卡片边缘更远（取消左内边距 ≈56dp，右侧 ≈39dp）
                                    .padding(start = if (centerLayout) 19.dp else 0.dp, end = if (centerLayout) 3.dp else 0.dp),
                                horizontalArrangement = if (centerLayout) Arrangement.SpaceBetween else Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (dismissText != null) {
                                    TextButton(onClick = { onDismiss?.invoke() ?: onDismissRequest() }) {
                                        Text(dismissText, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                }
                                if (confirmText != null) {
                                    TextButton(onClick = { onConfirm?.invoke() ?: onDismissRequest() }) {
                                        Text(confirmText, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
