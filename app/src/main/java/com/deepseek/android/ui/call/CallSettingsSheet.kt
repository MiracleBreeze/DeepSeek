package com.deepseek.android.ui.call

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.R
import com.deepseek.android.ui.components.DsModalBottomSheet
import com.deepseek.android.ui.components.FluidBlob
import com.deepseek.android.ui.components.FluidBlobParams
import com.deepseek.android.ui.components.rememberVoiceDemoPlayer
import com.deepseek.android.ui.settings.DS_VOICES
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 通话设置弹层（官方 `CallSettingsBottomSheet` / ）。
 *
 * 几何与颜色按官方真机截图校准：
 * 底色 #F8F8F8、无把手无大标题、小节标题 15sp/23sp/#7D7F85 左边距 32dp、
 * orb 预览 180×92 胶囊、名称 18sp/28 + 描述 16sp/24、指示器 4 点（选中品牌蓝）、
 * 智能搜索行 48dp/圆角16/白底/左右20dp、M3 Switch（选中 #23C55E 绿）、
 * 确认按钮 47dp 胶囊 #426EFE。
 *
 * **切换手感（M381 用户指出）**：可滑动区域 = 「色块顶边 → 描述底边」整段；
 * 滑动时**色块固定在原地只做三色过渡**，只有「名称 + 描述」1:1 跟手横移
 * （和设置页朗读音色弹层同一套手感，不是整页滑动）。
 */
@Composable
fun CallSettingsSheet(
    currentVoiceId: String,
    currentSearchEnabled: Boolean,
    onConfirm: (voiceId: String, searchEnabled: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val initial = DS_VOICES.indexOfFirst { it.id == currentVoiceId }.coerceAtLeast(0)
    var index by remember { mutableIntStateOf(initial) }
    var drag by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableFloatStateOf(1080f) }
    var searchEnabled by remember { mutableStateOf(currentSearchEnabled) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var animating by remember { mutableStateOf(false) }
    // 速度：注入/真人事件都用「时间差 + 位移」自己估（VelocityTracker 对注入事件会算 0）
    var vx by remember { mutableFloatStateOf(0f) }
    var lastT by remember { mutableFloatStateOf(0f) }
    var dragStartT by remember { mutableFloatStateOf(0f) }
    var dragEndT by remember { mutableFloatStateOf(0f) }
    // M415：切到另一个音色就播它的官方 demo（打开弹层不播，只有真的换了才播）
    val playDemo = rememberVoiceDemoPlayer(DS_VOICES[initial].id)

    DsModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFF8F8F8),
        bottomPadding = 16.dp,
        scrollable = true,
        // M659：与设置页音色弹层统一高度（官方卡面 539dp；外层会再扣 footer 45dp）
        height = 584.dp,
        footer = {
            val dirty = DS_VOICES[index].id != currentVoiceId || searchEnabled != currentSearchEnabled
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(47.dp)
                        .clip(RoundedCornerShape(23.5.dp))
                        .background(Color(0xFF426EFE))
                        .clickable(enabled = dirty) { onConfirm(DS_VOICES[index].id, searchEnabled) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("确认", fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, color = Color.White)
                }
            }
        },
    ) {
        SectionTitle("朗读音色")
        Spacer(Modifier.height(10.dp))

        // 色块 palette：跟当前页走，**350ms** 过渡（M414：官方 animateFluidPaletteAsState = tween(350)，
        // 见 docs/call-re-v2/05_交付文档/03 ；原 240ms 是估的）
        val c1 by animateColorAsState(DS_VOICES[index].c1, tween(350), label = "callBlob1")
        val c2 by animateColorAsState(DS_VOICES[index].c2, tween(350), label = "callBlob2")
        val c3 by animateColorAsState(DS_VOICES[index].c3, tween(350), label = "callBlob3")
        // M395：官方这张弹层里的预览比通话页那颗球**淡**得多（同一套 palette）：
        //   官方胶囊内部均值 (255,236,208)、饱和度 46.5；克隆 (253,221,164)、饱和度 89.7。
        // 向白 lerp 0.45 正好把饱和度和亮度都拉到官方那一档。只作用于弹层预览，通话页的球不动。
        val p1 = lerp(c1, Color.White, PALER)
        val p2 = lerp(c2, Color.White, PALER)
        val p3 = lerp(c3, Color.White, PALER)

        fun settle() {
            if (animating) return
            animating = true
            val w = widthPx
            val from = drag
            val base = index
            scope.launch {
                val span = (dragEndT - dragStartT).coerceAtLeast(0.02f)
                val v = from / span
                val target = when {
                    from < -w / 5f || v < -350f -> (base + 1).coerceAtMost(DS_VOICES.lastIndex)
                    from > w / 5f || v > 350f -> (base - 1).coerceAtLeast(0)
                    else -> base
                }
                drag = from
                val anim = Animatable(from)
                anim.animateTo((base - target) * w, animationSpec = tween(200)) { drag = value }
                index = target
                playDemo(DS_VOICES[target].id)
                drag = 0f
                lastT = 0f
                animating = false
            }
        }

        // 官方 fluid 的 offset = (0 + drag, 0.8)：拖动时液体跟着手指流，
        // 视觉上就是"左边那团液体把右边推过去"（M382 用户描述的推挤感）
        val flowOffset = (drag / widthPx).coerceIn(-1f, 1f)

        // 可滑区域：色块顶边 → 描述底边
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { widthPx = it.width.toFloat() },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 180.dp, height = 92.dp)
                        .clip(RoundedCornerShape(46.dp)),
                ) {
                    FluidBlob(
                        params = FluidBlobParams(
                            color1 = p1,
                            color2 = p2,
                            color3 = p3,
                            offsetX = flowOffset,
                        ),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.height(16.dp))
                // 文字：当前页 + 左右两页，跟手横移
                Box(modifier = Modifier.fillMaxWidth().height(54.dp).clipToBounds()) {
                    listOf(index - 1, index, index + 1).forEach { i ->
                        if (i in DS_VOICES.indices) {
                            val voice = DS_VOICES[i]
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset { IntOffset(((i - index) * widthPx + drag).roundToInt(), 0) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = voice.name,
                                    fontSize = 18.sp,
                                    lineHeight = 28.sp,
                                    color = Color(0xFF0F0F0F),
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = voice.desc,
                                    fontSize = 16.sp,
                                    lineHeight = 24.sp,
                                    color = Color(0xFF8E9094),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            // 覆盖层：FluidBlob 是 TextureView（AndroidView），会先吞掉触摸；
            // 官方可滑动区域是「色块顶边 → 描述底边」，所以把整块盖住来收横滑手势
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = { settle() },
                            onDragCancel = { settle() },
                        ) { _, dx ->
                            val now = System.nanoTime() / 1_000_000_000f
                            if (lastT <= 0f) lastT = now
                            drag += dx
                            dragStartT = lastT
                            dragEndT = now
                            // 官方：拖过**半页**就切到下一个音色（palette/指示器当场换），
                            // 不等松手。之前只在松手时提交，所以显得滑到底才切。
                            if (drag < -widthPx / 2f && index < DS_VOICES.lastIndex) {
                                index += 1
                                drag += widthPx
                            } else if (drag > widthPx / 2f && index > 0) {
                                index -= 1
                                drag -= widthPx
                            }
                        }
                    },
            )
        }

        Spacer(Modifier.height(16.dp))
        VoiceIndicator(total = DS_VOICES.size, current = index)
        Spacer(Modifier.height(24.dp))

        SectionTitle("回答设置")
        Spacer(Modifier.height(10.dp))
        SearchSettingRow(checked = searchEnabled) { searchEnabled = !searchEnabled }
        Spacer(Modifier.height(35.dp))

    }
}

/** 15sp / 23sp / #7D7F85，左边距 32dp、上下 12dp。 */
@Composable
private fun SectionTitle(text: String) {
    Box(modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)) {
        Text(text = text, fontSize = 15.sp, lineHeight = 23.sp, color = Color(0xFF7D7F85))
    }
}

/** 6dp 圆点、圆心间距 14dp、最多 7 点、选中品牌蓝。 */
@Composable
private fun VoiceIndicator(total: Int, current: Int) {
    val maxDots = 7
    val windowStart = if (total <= maxDots) 0 else (current - maxDots / 2).coerceIn(0, total - maxDots)
    val visible = if (total <= maxDots) total else maxDots
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(visible) { i ->
            val selected = (windowStart + i) == current
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(6.dp)
                    .background(if (selected) Color(0xFF426EFE) else Color(0xFFDADADA), CircleShape),
            )
        }
    }
}

/** 「智能搜索」行：48dp / 圆角 16 / 白底 / 左右 20dp / 图标 22dp #0F0F0F / 文字 16sp w500 / 绿色 Switch。 */
@Composable
private fun SearchSettingRow(checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onToggle() }
            .padding(start = 14.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_search_web),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            colorFilter = ColorFilter.tint(Color(0xFF0F0F0F)),
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = "智能搜索",
            fontSize = 16.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFF0F0F0F),
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF00B747),
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFFE5E5E7),
                uncheckedBorderColor = Color.Transparent,
            ),
            modifier = Modifier.size(width = 52.dp, height = 32.dp),
        )
    }
}

/**
 * M395：弹层预览向白靠的比例。
 * 依据（胶囊内部均值 / 饱和度 / luma）：
 * - 官方  (255,236,208) / 46.5 / 238.3
 * - 改前  (253,221,164) / 89.7 / 224.0
 * - 0.45  (255,242,224) / 31.1 / 244.0  → 过白
 * 线性回推得 0.33。
 */
private const val PALER = 0.33f
