package com.deepseek.android.ui.chat

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sin

/**
 * 「按住说话」录音浮层。
 *
 * 官方实测（`re/r63_official_recording.png`）：
 * - 屏幕下半部升起**蓝色竖向渐变**（顶部近似白透明 → 底部 `#6BA6FF`，采样 107,166,255）
 * - 居中白字提示「松手发送，上滑取消」（约 y1862）
 * - 下方一排细竖条波形（浅蓝、宽度约 3px、高度随时间起伏）
 * - 上滑超过阈值时提示改为「松开取消」
 */
@Composable
fun RecordingOverlay(cancelHint: Boolean) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wavePhase",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(296.dp)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0x00FFFFFF),
                        Color(0x66BBD4FF),
                        Color(0xEE89B8FF),
                        Color(0xFF6BA6FF),
                    ),
                ),
            ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = if (cancelHint) "松开取消" else "松手发送，上滑取消",
                fontSize = 17.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(40.dp))
            Canvas(modifier = Modifier.fillMaxWidth().height(40.dp)) {
                val barWidth = 3.dp.toPx()
                val gap = 6.dp.toPx()
                val count = 36
                val total = count * barWidth + (count - 1) * gap
                val startX = (size.width - total) / 2f
                for (i in 0 until count) {
                    val wave = abs(sin(phase + i * 0.35f))
                    val h = (6.dp.toPx() + wave * 20.dp.toPx())
                    val x = startX + i * (barWidth + gap)
                    drawLine(
                        color = Color(0xCCFFFFFF),
                        start = Offset(x + barWidth / 2, (size.height - h) / 2),
                        end = Offset(x + barWidth / 2, (size.height + h) / 2),
                        strokeWidth = barWidth,
                    )
                }
            }
        }
    }
}
