package com.deepseek.android.ui.chat.mermaid

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.R
import com.deepseek.android.ui.components.DsToast
import com.deepseek.android.ui.theme.LocalDsColors

/**
 * M498：Mermaid 代码块外壳（对齐官方截图里的头部）。
 *
 * 官方头部布局（用户真机截图对照）：
 * 左侧是**分段控件「图表 / 代码」**（当前项白底、圆角、细边），右侧是**「保存」+「全屏」**；
 * 切到代码态时右侧换成「复制」。图表本身点一下也能进全屏。
 */
@Composable
internal fun MermaidBlock(
    code: String,
    modifier: Modifier = Modifier,
    /** 代码态的内容（由 Markdown 侧提供，复用原有高亮/样式）。 */
    codeContent: @Composable () -> Unit,
) {
    val colors = LocalDsColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showDiagram by remember(code) { mutableStateOf(true) }
    var fullscreen by remember { mutableStateOf(false) }
    val handle = remember { MermaidHandle() }

    DisposableEffect(handle) {
        handle.onPng = { data ->
            val ok = saveMermaidPng(context, data)
            DsToast.show(if (ok) "已保存到相册" else "保存失败")
        }
        onDispose { handle.onPng = null }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .background(colors.codeBg, RoundedCornerShape(12.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(start = 8.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SegmentedDiagramSwitch(showDiagram) { showDiagram = it }
            Spacer(Modifier.weight(1f))
            if (showDiagram) {
                HeaderAction(R.drawable.ic_download_outline_20, "保存") { handle.export?.invoke() }
                Spacer(Modifier.width(14.dp))
                HeaderAction(R.drawable.ic_fullscreen_outline, "全屏") { fullscreen = true }
            } else {
                HeaderAction(R.drawable.ic_copy_outline, "复制") {
                    clipboard.setText(AnnotatedString(code))
                    DsToast.show("已复制")
                }
            }
        }
        if (showDiagram) {
            MermaidDiagram(
                code = code,
                handle = handle,
                onOpenFullscreen = { fullscreen = true },
            )
        } else {
            codeContent()
        }
    }

    if (fullscreen) {
        MermaidFullscreenDialog(
            code = code,
            onDismiss = { fullscreen = false },
            onSave = { data ->
                val ok = saveMermaidPng(context, data)
                DsToast.show(if (ok) "已保存到相册" else "保存失败")
            },
        )
    }
}

/** 官方 `md-code-block-switch`：两格分段控件，选中项白底 + 细边。 */
@Composable
private fun SegmentedDiagramSwitch(diagram: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalDsColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.tableBg)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SegmentItem("图表", diagram) { onChange(true) }
        SegmentItem("代码", !diagram) { onChange(false) }
    }
}

@Composable
private fun SegmentItem(text: String, active: Boolean, onClick: () -> Unit) {
    val colors = LocalDsColors.current
    Text(
        text = text,
        fontSize = 13.sp,
        color = if (active) colors.textPrimary else colors.textSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) colors.surface else androidx.compose.ui.graphics.Color.Transparent)
            .then(if (active) Modifier.border(0.5.dp, colors.hairline, RoundedCornerShape(6.dp)) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 5.dp),
    )
}

/** 头部右侧的图标 + 文字动作（保存 / 全屏 / 复制）。 */
@Composable
private fun HeaderAction(icon: Int, label: String, onClick: () -> Unit) {
    val colors = LocalDsColors.current
    Row(
        modifier = Modifier.clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.Image(
            painter = painterResource(icon),
            contentDescription = null,
            colorFilter = ColorFilter.tint(colors.codeLabel),
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(label, fontSize = 13.sp, color = colors.codeLabel)
    }
}
