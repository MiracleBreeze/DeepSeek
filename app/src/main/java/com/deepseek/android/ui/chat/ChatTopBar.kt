package com.deepseek.android.ui.chat

import androidx.compose.foundation.Image
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.airbnb.lottie.compose.rememberLottieAnimatable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.animation.core.animateFloatAsState
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.rememberLottieComposition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.deepseek.android.R
import com.deepseek.android.ui.theme.DsSize
import com.deepseek.android.ui.theme.LocalDsColors
import com.deepseek.android.ui.theme.LocalDsType

/**
 * 顶栏（首页与会话页共用）。
 *
 * 真值：高 143px = 52dp；图标 66px = 24dp；图标盒 121px = 44dp；
 * 右侧三按钮中心距 143px = 52dp（44dp 盒 + 8dp 间隔），末位图标中心距右边缘 22dp。
 * 第三个按钮是「自动朗读」开关（AutoTtsButton.kt:134），不是通知静音。
 */
@Composable
fun ChatTopBar(
    title: String,
    autoTts: Boolean,
    onMenu: () -> Unit,
    onCall: () -> Unit,
    onToggleAutoTts: () -> Unit,
    onNewChat: () -> Unit,
    /** M338：正在朗读时顶栏「自动朗读」图标变蓝并循环播放声音动效（官方行为）。 */
    speaking: Boolean = false,
    /** M343：官方 loading 用同一份 playing.json 但着色 #D4D4D4，出声后才变 #426EFE。 */
    speechPlaying: Boolean = false,
) {
    val colors = LocalDsColors.current
    val type = LocalDsType.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(DsSize.topBarHeight)
            .padding(start = DsSize.topBarStartPadding, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onMenu, modifier = Modifier.size(DsSize.topBarIconBox)) {
            Image(
                painter = painterResource(R.drawable.ic_menu_outline_24),
                contentDescription = "打开侧边栏",
                modifier = Modifier.size(DsSize.topBarIcon),
                colorFilter = ColorFilter.tint(colors.textPrimary),
            )
        }
        Spacer(Modifier.width(12.dp))
        val showTitle = title.isNotBlank() && title != "新对话"
        if (showTitle) {
            Text(
                text = title,
                style = type.topBarTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Box(Modifier.weight(1f))
        }
        IconButton(onClick = onCall, modifier = Modifier.size(DsSize.topBarIconBox)) {
            Image(
                painter = painterResource(R.drawable.ic_phone_outline_24),
                contentDescription = "打电话",
                modifier = Modifier.size(DsSize.topBarIcon),
                colorFilter = ColorFilter.tint(colors.textPrimary),
            )
        }
        Spacer(Modifier.width(DsSize.topBarGap))
        // 官方这个开关的语义节点是 48dp（132px），比同排其它图标的 66px 大；
        // 把 desc 放到 48dp 的 IconButton 上即可（Image 不再单独暴露）
        // 官方 AutoTtsButton（AutoTtsButton.kt:134）：AutoOn/AutoOff 是 Lottie 的 Trim Path 描边动画
        // （auto_play_off.json，25×24 画布 / 100fps / op=40 → 400ms，缓动 cubic-bezier(0.5,0,0,1)）。
        // 两态颜色都是深灰 #0F0F0F（用户截图取色中位 (15,15,15)）；点击只有这条线在动，不显示灰色圆圈。
        // 依据：
        // 官方双文件结构（thb.f 按 ordinal 选 composition）：
        //   auto_play_off：e 0→100，线从左上长出来 → 播完 = 「已关闭」姿态（有斜线）
        //   auto_play_on ：s 100→0，线从右下收回 → 播完 = 「已开启」姿态（无斜线）
        // 两份都**正向**播 0→1；反向帧区间在 LottieAnimatable.animate() 里播不动（实测停在 1），
        // 这正是之前「两态长一样、永远显示斜线」的根因。依据  v3 + 手机端根因定论。
        val offComp by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.auto_play_off))
        val onComp by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.auto_play_on))
        // M338：播放中使用官方 playing.json（蓝色扬声器 + 声波脉冲，1200ms 循环）
        val playingComp by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.playing))
        val comp = when {
            speaking -> playingComp
            autoTts -> onComp
            else -> offComp
        }
        // M343：官方 AutoTtsButtonState.tint（–293 + 真机取色）：
        //   静止 on/off → #0F0F0F（textPrimary）；loading → #D4D4D4（borderMuted）；playing → #426EFE（brand）。
        // 三种状态里 loading/playing 都用 playing.json，只有 tint 不同；auto_play_on/off 只在静止态与切换动画用。
        val tint = when {
            speaking && speechPlaying -> colors.brand
            speaking -> colors.borderMuted
            else -> colors.textPrimary
        }
        // LottieAnimatable.animate() 在本机 lottie 6.4 上会自己来回播（manifest 成弹簧伸缩），
        // 改用受控的 Animatable：progress 只能由我们推动，绝不自己跑。
        // 双 composition + 正向播（0→1），播完停在 1 = 该状态的稳态。
        // M588：斜线与声波拆成**两个** progress。
        // 之前共用一个 ttsAnim 且 key 含 speaking → 朗读开始/结束都会重启斜线动画（snapTo(0) 再重播）= 用户看到的"抽搐"。
        // 官方数据：斜线 400ms + cubic-bezier(0.5,0,0,1)，无旋转/无淡入；声波是独立 playing.json 1.2s 循环。
        val slashAnim = remember { Animatable(1f) }
        val waveAnim = remember { Animatable(0f) }
        var ttsFirst by remember { mutableStateOf(true) }
        // 斜线：只在 autoTts 变化时播一次；时长在协程内按系统动画缩放反算（保证视觉 400ms）
        LaunchedEffect(autoTts) {
            if (ttsFirst) {
                ttsFirst = false
                slashAnim.snapTo(1f)
                return@LaunchedEffect
            }
            val scale = kotlin.coroutines.coroutineContext[androidx.compose.ui.MotionDurationScale]?.scaleFactor ?: 1f
            val ms = if (scale > 0f) (400f / scale).toInt() else 400
            slashAnim.snapTo(0f)
            slashAnim.animateTo(1f, tween(durationMillis = ms, easing = CubicBezierEasing(0.5f, 0f, 0f, 1f)))
        }
        // 声波：只在 speaking 变化时启停，独立 progress，不干扰斜线
        LaunchedEffect(speaking) {
            if (!speaking) {
                waveAnim.snapTo(0f)
                return@LaunchedEffect
            }
            while (true) {
                waveAnim.snapTo(0f)
                waveAnim.animateTo(1f, tween(durationMillis = 1200, easing = androidx.compose.animation.core.LinearEasing))
            }
        }
        val ttsProgress = if (speaking) waveAnim.value else slashAnim.value
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleAutoTts,
                )
                .semantics { contentDescription = "自动朗读" },
            contentAlignment = Alignment.Center,
        ) {
            if (comp != null) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .drawWithContent {
                            drawIntoCanvas { canvas ->
                                val paint = androidx.compose.ui.graphics.Paint().apply {
                                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(
                                        tint,
                                        androidx.compose.ui.graphics.BlendMode.SrcAtop,
                                    )
                                }
                                canvas.saveLayer(
                                    androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                                    paint,
                                )
                                drawContent()
                                canvas.restore()
                            }
                        },
                ) {
                    LottieAnimation(
                        composition = comp,
                        progress = { ttsProgress },
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillWidth,
                        clipToCompositionBounds = false,
                    )
                }
            } else {
                Image(
                    painter = painterResource(
                        if (autoTts) R.drawable.ic_play_media_outline_24 else R.drawable.ic_mute_audio_outline_24,
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(23.dp),
                    colorFilter = ColorFilter.tint(tint),
                )
            }
        }
        Spacer(Modifier.width(DsSize.topBarGap))
        IconButton(onClick = onNewChat, modifier = Modifier.size(DsSize.topBarIconBox)) {
            Image(
                painter = painterResource(R.drawable.ic_new_chat_web_24),
                contentDescription = "开启新对话",
                // M179：官方该图标墨迹 54px，web 矢量在同尺寸下偏大 → 21dp
                modifier = Modifier.size(21.dp),
                colorFilter = ColorFilter.tint(colors.textPrimary),
            )
        }
    }
}
