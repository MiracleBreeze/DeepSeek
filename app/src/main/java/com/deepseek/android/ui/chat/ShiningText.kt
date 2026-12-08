package com.deepseek.android.ui.chat

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.core.model.Attachment
import com.deepseek.android.ui.theme.LocalDsColors

/**
 * M453：官方「正在分析图片」等待态指示器。
 *
 * 依据 ：
 * - 不是呼吸、不是打字机，是 **shimmer（亮带扫过）**；
 * - 周期 **1500ms** = 扫动 **1300ms** + 停顿 **200ms**，`LinearEasing`，`RepeatMode.Restart`（不往返）；
 * - 亮带宽 **120dp**；高光色：暗色 `#CC0F0F0F`、亮色 `#CCFFFFFF`（alpha 0.8）；
 * - 文字 17sp / 行高 26sp；容器固定 **26dp** 高、`Alignment.CenterStart`；无图标、无骨架；
 * - 三态 `Dots` / `ReadingFiles` / `ParsingImages` 互斥、可空（null 不渲染），共用 1500ms 周期。
 */
enum class MessageStatus { Dots, ReadingFiles, ParsingImages }

/**
 * M458：等待态由**这一轮用户消息的附件**决定，规则逐行对齐官方 （WIP 占位消息的构造器）。
 *
 * 官方对照实现（`03_修复源码/sources/defpackage/bdc.java:318-344`）：
 *
 * ```java
 * ix2 ix2Var = ix2.a;                       // Dots
 * if (z2) {                                 // z2 = 是否在等首字
 *     for (ls f : files) if (!f.k) { ix2Var = ix2.b; break; }   // 任意 !isImage → ReadingFiles
 *     if (files 不为空) ix2Var = ix2.c;                          // 有文件但全是图 → ParsingImages
 * }
 * ```
 *
 *  = 官方 `AppChatFile`，其 `toString()` 写着 `isImage=" + this.k`，所以  就是 `isImage`。
 * 调用点  是 `bdc.j(..., 用户消息.p(), true)`，`zr.p()` 取的是用户消息里那条文件
 * fragment 的附件列表 —— 即**「被回答的那条用户消息」挂了什么**。
 *
 * 由此得到三条分支（顺序不能反）：
 * 1. 附件里有**任意非图片**（PDF/Word/PPT/代码/文本…）→ `ReadingFiles`「正在阅读」；
 * 2. 有附件且全是图片 → `ParsingImages`「正在分析图片」；
 * 3. 没有附件 → `Dots` 三点。
 *
 * 注意第 1 条优先于第 2 条：图片 + 文档混挂时官方显示「正在阅读」，不是「正在分析图片」。
 */
fun waitStatusFor(attachments: List<Attachment>): MessageStatus = when {
    attachments.any { !it.isImage } -> MessageStatus.ReadingFiles
    attachments.isNotEmpty() -> MessageStatus.ParsingImages
    else -> MessageStatus.Dots
}

/** 三态分发；state 为 null 时什么都不画（官方 `if-eqz v10, :cond_3e`）。 */
@Composable
fun MessageStatusIndicator(
    state: MessageStatus?,
    modifier: Modifier = Modifier,
) {
    when (state) {
        null -> Unit
        MessageStatus.Dots -> DotsIndicator(modifier = modifier)
        MessageStatus.ReadingFiles -> ShiningTextIndicator(text = "正在阅读", modifier = modifier)
        MessageStatus.ParsingImages -> ShiningTextIndicator(text = "正在分析图片", modifier = modifier)
    }
}

/** 固定 26dp 高、左对齐（官方 `ShiningTextIndicator`）。 */
@Composable
fun ShiningTextIndicator(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.height(26.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        ShiningText(text = text)
    }
}

/** 文字 + 扫过的亮带。 */
@Composable
fun ShiningText(text: String, modifier: Modifier = Modifier) {
    val colors = LocalDsColors.current
    val dark = isSystemInDarkTheme()
    val highlight = if (dark) Color(0xCC0F0F0F) else Color(0xCCFFFFFF)
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1500
                0f at 0 using LinearEasing
                1f at 1300 using LinearEasing
                // 1300~1500 停在 1f（官方 200ms 停顿）
            },
            repeatMode = RepeatMode.Restart,
        ),
        label = "Shimmer",
    )
    Text(
        text = text,
        fontSize = 17.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp,
        // M457：官方这条是**灰色**（不是品牌蓝），用户实测对比后确认
        color = colors.textSecondary,
        // 亮带必须画在**文字之上**（drawWithContent 之后），否则白底主题下白亮带被文字遮住、看不到扫光
        modifier = modifier.drawWithContent {
            drawContent()
            val bandPx = 120.dp.toPx()
            val startX = (size.width + bandPx) * progress - bandPx
            drawRect(
                brush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0f to highlight.copy(alpha = 0f),
                        0.5f to highlight,
                        1f to highlight.copy(alpha = 0f),
                    ),
                    startX = startX,
                    endX = startX + bandPx,
                ),
                topLeft = Offset.Zero,
            )
        },
    )
}

/**
 * `Dots` 态（官方 `StreamingTextLoadingIndicator`）：3 个 6dp 圆点、间距 4.5dp，
 * 1500ms 周期；alpha 1.0→0.3（0-500）→保持 0.3（500-1000）→0.3→1.0（1000-1500）；
 * 三点相位错峰 0 / -100 / -200ms（`initialStartOffset`）。
 */
@Composable
private fun DotsIndicator(modifier: Modifier = Modifier) {
    val colors = LocalDsColors.current
    val transition = rememberInfiniteTransition(label = "PulsatingDotsInfiniteTransition")

    fun spec(offsetMs: Int) = infiniteRepeatable(
        animation = keyframes {
            durationMillis = 1500
            1f at 0 using LinearEasing
            0.3f at 500 using LinearEasing
            0.3f at 1000 using LinearEasing
            1f at 1500 using LinearEasing
        },
        repeatMode = RepeatMode.Restart,
        initialStartOffset = StartOffset(offsetMs),
    )

    val a1 by transition.animateFloat(1f, 1f, spec(0), label = "Dot1Alpha")
    val a2 by transition.animateFloat(1f, 1f, spec(-100), label = "Dot2Alpha")
    val a3 by transition.animateFloat(1f, 1f, spec(-200), label = "Dot3Alpha")
    Row(
        modifier = modifier.height(26.dp),
        horizontalArrangement = Arrangement.spacedBy(4.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(a1, a2, a3).forEachIndexed { index, alpha ->
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(colors.textSecondary.copy(alpha = alpha)),
            )
        }
    }
}
