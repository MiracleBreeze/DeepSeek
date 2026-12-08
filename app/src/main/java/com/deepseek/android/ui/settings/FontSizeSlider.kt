package com.deepseek.android.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.ui.theme.FONT_STEP_COUNT
import com.deepseek.android.ui.theme.LocalDsColors
import kotlin.math.roundToInt

/**
 * 字体大小滑块：
 * - **上一行**：小「A」、居中「标准」、大「A」（三者同一基线）
 * - **下一行**：细灰轨道 + 短刻度 + **白色圆形拇指（直径 26dp）**
 *   - 官方 `Thumb (FontSizeSlider.kt:172)`：`kr1.e(26.0f, 26.0f)`，按下时 1.2 倍（`nk.b(1.2f/1.0f)`）
 *   - 外圈有柔和投影（官方截图拇指外缘 #ADAEAF、正下方 #E6E6E6；投影常数被混淆，按像素拟合 = assumed）
 * - 刻度数：**7 个**（官方实测 ：拇指中心 87/234/387/539/691/844/991，
 *   间距 152.3px）。
 * - 轨道颜色（截图像素采样）：浅色 **#B9BABB**、深色 **#7D7F85**，刻度同色
 * - 没有 Material3 那种蓝色填充/竖条拇指
 */
@Composable
fun FontSizeSlider(
    step: Int,
    onStepChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDsColors.current
    val last = FONT_STEP_COUNT - 1
    // 深色判定用页面底色亮度，避免再往下传一层参数
    val trackColor = if (colors.settingsPageBg.luminance() < 0.5f) Color(0xFF7D7F85) else Color(0xFFB9BABB)

    // M262：官方拇指按下放大 1.2 倍（`Thumb (FontSizeSlider.kt:172)`，`nk.b(!pressed?1.0f:1.2f)`）。
    // 用 Final 通道被动观察按下状态，不消费事件，避免抢掉现有的 tap / drag 手势。
    var pressed by remember { mutableStateOf(false) }
    val thumbScale by animateFloatAsState(if (pressed) 1.2f else 1f, label = "fontThumbScale")

    Column(modifier = modifier.fillMaxWidth()) {
        // 官方「标准」是**固定在标准档那一格**的文字（不是跟着拇指走）：实测跟随系统 ON 时拇指在 539、标签仍在 386；
        // OFF 拉到第 3 档时同样 386。
        var labelW by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
        // 与下面 Canvas 用同一套几何（左右 24dp + 轨道内缩 6dp），标签中心才能落在官方 386
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            // 两个 A 在官方实测里比 24dp 还外一点（左 A 墨迹 x=55），用 -4dp/+4dp 补出去
            Text("A", fontSize = 18.sp, color = colors.textPrimary,
                modifier = Modifier.align(Alignment.CenterStart).offset(x = (-4).dp))
            Text("A", fontSize = 26.sp, color = colors.textPrimary,
                modifier = Modifier.align(Alignment.CenterEnd).offset(x = 4.dp))
            val trackLeft = 6.dp
            val trackW = maxWidth - 12.dp
            // 固定在第 3 格（索引 2 = 标准），与拇指位置解耦
            val ratio = if (last == 0) 0f else 2f / last
            Text(
                text = "标准",
                fontSize = 14.sp,
                color = colors.textPrimary,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .onSizeChanged { labelW = it.width }
                    .offset(
                        x = (trackLeft + trackW * ratio).coerceAtLeast(0.dp) -
                            with(androidx.compose.ui.platform.LocalDensity.current) { (labelW / 2).toDp() },
                    ),
            )
        }
        Spacer(Modifier.height(0.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 24.dp)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val ratio = (offset.x / size.width).coerceIn(0f, 1f)
                        onStepChange((ratio * last).roundToInt())
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        val ratio = (change.position.x / size.width).coerceIn(0f, 1f)
                        onStepChange((ratio * last).roundToInt())
                    }
                }
                // 被动观察按下状态（Final 通道，不消费、不影响上面两个手势）
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            val down = event.changes.any { it.pressed }
                            if (down != pressed) pressed = down
                        }
                    }
                },
        ) {
            drawFontSizeTrack(step, last, trackColor, thumbScale)
        }
    }
}

private fun DrawScope.drawFontSizeTrack(step: Int, last: Int, trackColor: Color, thumbScale: Float) {
    val trackHeight = 3.dp.toPx()
    val centerY = size.height / 2f
    val inset = 6.dp.toPx()
    val left = inset
    val right = size.width - inset
    val width = right - left

    drawRoundRect(
        color = trackColor,
        topLeft = Offset(left, centerY - trackHeight / 2f),
        size = Size(width, trackHeight),
        cornerRadius = CornerRadius(trackHeight / 2f),
    )

    // 刻度（含两端），与轨道同色。官方是 7 个（间距 152.3px），clone 暂 6 个，见 D5
    for (i in 0 until FONT_STEP_COUNT) {
        val x = left + width * i / (FONT_STEP_COUNT - 1).toFloat()
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(x - 1.dp.toPx(), centerY - 8.dp.toPx()),
            size = Size(2.dp.toPx(), 16.dp.toPx()),
            cornerRadius = CornerRadius(1.dp.toPx()),
        )
    }

    // 白色拇指：官方 26dp（`Thumb (FontSizeSlider.kt:172)` → `kr1.e(26.0f, 26.0f)`），
    // 官方截图轨道缺口 352..423 = 72px ≈ 26dp。按下时 ×1.2（官方同上，1.0f↔1.2f 动画）。
    val center = Offset(left + width * step / last.toFloat(), centerY)
    val radius = 13.dp.toPx() * thumbScale
    // 柔和投影：官方外缘 #ADAEAF（轨道 #B9BABB 上压暗 ~5%），正下方 #E6E6E6（偏下 2dp）。
    // 对照里的投影常数（i44.a / a13.b）被混淆无法解码 → 本实现按像素拟合，标注 assumed。
    val shadowRadius = radius + 4.dp.toPx()
    val shadowCenter = Offset(center.x, center.y + 2.dp.toPx())
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.00f to Color.Black.copy(alpha = 0.08f),
                0.76f to Color.Black.copy(alpha = 0.055f),
                1.00f to Color.Transparent,
            ),
            center = shadowCenter,
            radius = shadowRadius,
        ),
        radius = shadowRadius,
        center = shadowCenter,
    )
    // 官方拇指是纯白 + 投影，没有描边（描边会把纯白区域吃小约 4px，实测 67px vs 官方 72px）
    drawCircle(color = Color.White, radius = radius, center = center)
}
