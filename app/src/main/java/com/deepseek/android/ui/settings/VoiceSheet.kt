package com.deepseek.android.ui.settings

import androidx.compose.ui.platform.LocalConfiguration

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
import com.deepseek.android.ui.theme.LocalDsColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 朗读音色（官方实测 `re/orig_voice2.png` / `orig_voice_*.xml`，切换过程 2026-11-20 真机慢拖取证）。
 *
 * 官方是底部弹层：标题「朗读音色」+ 右上 ✕、中间一颗 180×102dp 的流体色块（FluidBlob）、
 * 下方音色名（17sp）与描述（14sp 灰）、4 个分页点、底部整宽蓝色「确认」。标题 17sp Medium。
 *
 * 切换行为：
 * - **文字区 1:1 跟手横滑**：拖动时「名称+描述」整体跟着手指走，相邻音色的文字从屏幕边缘进出；
 * - **色块固定在原地**，只做三色过渡（index 越过半页时换色，过渡中间会发白）；
 * - **4 个分页点**跟着 index 变；
 * - 可滑动区域 = 色块顶部到「俏皮甜美」文字底部（整块都可拖）。
 *
 * ===== 音色可用性（重要，2026-11-20 定）=====
 * 官方 4 个音色的 id/名称/描述/配色来自交付包：
 *   mira=贝壳、echo=白浪、stella=海星、tide=暗潮。
 * 但**官方朗读接口不是文本合成**：`GET /api/v0/chat/tts/?chat_session_id&message_id&…`（101 升级 WS），
 * 服务端读「官方后端已存的消息」再合成，请求里没有 text 字段。我们的 clone 聊天走公共 API、消息只在本地，
 * 官方后端没有这些消息 → 即使拿到登录态 token 也用不了官方的 4 音色读我们的文字。
 * 公共 `/v1/tools/tts` 只接受 `stella` / （实测 mira/echo 会 400 invalid voice_id）。
 * 所以：**目前只有 海星(stella) / 暗潮(tide) 能真正朗读任意文本；贝壳(mira) / 白浪(echo) 标记为
 * 「官方暂未开放」——卡面保留（UI 与官方一致、配色来自官方 palette），但确认按钮置灰拦截。**
 *
 * 如果以后官方开放了 mira/echo 的任意文本合成（公共 API 增加 id，或内部服务提供 text 参数），
 * 只需要把下面 `available` 改成 true，并在 `SpeechClient`/`TtsStreamPlayer` 里补上对应的合成路径即可。
 * 官方 demo 试听 MP3（每音色每语言，CDN 公开可下）见交付包 `tts_voices_response.json` 的 `demo_urls`。
 */
data class DsVoice(
    val id: String,
    val name: String,
    val desc: String,
    val c1: Color,
    val c2: Color,
    val c3: Color,
    /** 是否可真正用于朗读（见上方说明）。 */
    val available: Boolean,
)

/** 官方 palette 见交付 ：c1=base / c2=flow / c3=highlight。 */
val DS_VOICES = listOf(
    DsVoice("mira", "贝壳", "百变活泼", Color(0xFFE9F7FF), Color(0xFFA1D0F5), Color(0xFF698FD5), available = false),
    DsVoice("echo", "白浪", "明朗坚定", Color(0xFFC8DBFF), Color(0xFF88ADF2), Color(0xFF4B59B3), available = false),
    DsVoice("stella", "海星", "俏皮甜美", Color(0xFFFFE8CD), Color(0xFFFFE19E), Color(0xFFF7C15E), available = true),
    DsVoice("tide", "暗潮", "低沉浑厚", Color(0xFFB4D1D9), Color(0xFF59889B), Color(0xFF4F6478), available = true),
)

fun voiceName(id: String): String = DS_VOICES.firstOrNull { it.id == id }?.name ?: "海星"

@Composable
fun VoiceSheet(currentId: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val colors = LocalDsColors.current
    val initial = DS_VOICES.indexOfFirst { it.id == currentId }
        .let { if (it >= 0) it else DS_VOICES.indexOfFirst { v -> v.available } }
        .coerceAtLeast(0)
    var baseIndex by remember { mutableIntStateOf(initial) }
    var drag by remember { mutableFloatStateOf(0f) }
    var pageWidthPx by remember { mutableFloatStateOf(1080f) }
    var animating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // 注入/真实滑动都用「时间差 + 位移」自己估速度：VelocityTracker 在注入事件上会算出 0
    var vx by remember { mutableFloatStateOf(0f) }
    var lastT by remember { mutableLongStateOf(0L) }
    // 分页点/色块颜色在「过半页」时切换（官方实测），但文字位置始终相对 baseIndex 连续
    val index = (baseIndex + when {
        drag < -pageWidthPx / 2f -> 1
        drag > pageWidthPx / 2f -> -1
        else -> 0
    }).coerceIn(0, DS_VOICES.lastIndex)
    val voice = DS_VOICES[index]
    // M415：切到另一个音色就播它的官方 demo（打开弹层不播，只有真的换了才播）
    val playDemo = rememberVoiceDemoPlayer(DS_VOICES[initial].id)

    // 色块只做三色过渡（index 越过半页换色），不跟着横滑
    // M331：按住色块时流速加快（官方实测按住时色块帧间变化约为平时的 2.4 倍）
    val blobInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val blobPressed by blobInteraction.collectIsPressedAsState()
    val blobSpeed by androidx.compose.animation.core.animateFloatAsState(
        if (blobPressed) 6.0f else 1f,
        tween(120),
        label = "blobSpeed",
    )

    // M579：官方 R4.1 的冲量模型里 jp4.e 经过 expLerp(τ≈0.21/0.61) 的滞后才进 f，所以观感是"被推"而不是"一起滑"；
    // 我们用一阶指数追随实现：目标 = -2.2 × (drag/宽)，τ = 0.2s。松手后目标回 0，偏移按同一 τ 平滑回落（不再瞬跳"抽一下"）。
    // M580：用**连续的页面位置**算偏移，避免归位结束（baseIndex+1 且 drag 归 0）时目标从 ±2.2 瞬跳到 0。
    // pos 在归位过程中连续；dev = 距最近整页的偏差（±0.5）→ 落位后 dev=0，目标自然回 0。
    val fracPos = baseIndex - drag / (if (pageWidthPx > 1f) pageWidthPx else 1f)
    val offsetTarget = 0f   // M581：用户决定不再做"推/挤"，去掉位移抖动；切换只保留 350ms 颜色过渡
    val offsetTargetState = androidx.compose.runtime.rememberUpdatedState(offsetTarget)
    var blobOffsetX by remember { mutableFloatStateOf(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
                    val k = 1f - kotlin.math.exp(-dt / 0.2f)
                    blobOffsetX += (offsetTargetState.value - blobOffsetX) * k
                }
                last = now
            }
        }
    }
    // M414：官方 animateFluidPaletteAsState = 三色各自 tween(350)，不是 240（见 05_交付文档/03 ）
    val blobC1 by animateColorAsState(voice.c1, tween(350, easing = androidx.compose.animation.core.CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)), label = "blobC1")
    val blobC2 by animateColorAsState(voice.c2, tween(350, easing = androidx.compose.animation.core.CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)), label = "blobC2")
    val blobC3 by animateColorAsState(voice.c3, tween(350, easing = androidx.compose.animation.core.CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)), label = "blobC3")

    fun settleDrag() {
        // M329：animating 必须在**启动协程之前**同步置位。之前写在协程里，同一帧里
        // onDragEnd + onDragCancel 可能各起一个协程 → 一次滑动连跳 2~3 个音色。
        if (animating) return
        animating = true
        val w = pageWidthPx
        val from = drag
        val base = baseIndex
        val v = vx
        scope.launch {
            // 手感对齐官方：慢拖过 1/5 页（约 216px）才切；快速一划（>350px/s）短距离也切
            val target = when {
                from < -w / 5f || v < -350f -> (base + 1).coerceAtMost(DS_VOICES.lastIndex)
                from > w / 5f || v > 350f -> (base - 1).coerceAtLeast(0)
                else -> base
            }
            animate(from, (base - target) * w, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 1.0f, stiffness = 400f, visibilityThreshold = 1f)) { value, _ ->
                drag = value
            }
            baseIndex = target
            playDemo(DS_VOICES[target].id)
            drag = 0f
            vx = 0f
            animating = false
        }
    }

    DsModalBottomSheet(
        onDismissRequest = onDismiss,
        scrollable = true,
        bottomPadding = 15.dp,
        // M659：官方卡面 539dp；外层 Column 的 requiredHeight 会再扣掉 footer(45dp)，故给 584dp
        height = 584.dp,
        footer = {
            Surface(
                onClick = { onConfirm(voice.id) },
                enabled = voice.available,
                shape = RoundedCornerShape(percent = 50),
                color = if (voice.available) colors.brandPrimary else colors.brandPrimary.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(45.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("确认", fontSize = 16.sp, color = Color.White)
                }
            }
        },
    ) {
        // ---------- 标题行（17sp Medium，官方比 16sp 粗一档）----------
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Text(
                text = "朗读音色",
                fontSize = 17.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(colors.backCircle)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(R.drawable.ic_close_outline_20),
                    contentDescription = "关闭",
                    modifier = Modifier.size(15.dp),
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(colors.textPrimary),
                )
            }
        }

        // 官方实测：标题→色块约 159dp（弹层上方大片留白）
        // M652：不再固定 150dp —— 窄高屏（如 1240x2772/560dpi）上弹层高度不够，内容会被裁掉
        // M655：固定 dp，不按屏高二分（官方那种大留白在窄屏上会导致内容被裁）
        // M658：恢复官方实测留白（标题→色块 150dp）；固定高度后不会再被裁
        Spacer(Modifier.height(150.dp))

        // ---------- 色块 + 文字：整块可拖（对应官方可滑动区域）----------
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            lastT = System.nanoTime()
                            vx = 0f
                        },
                        onHorizontalDrag = { change, delta ->
                            change.consume()
                            if (!animating) {
                                val now = System.nanoTime()
                                val dt = (now - lastT) / 1_000_000_000f
                                if (dt > 0.001f) vx = 0.6f * vx + 0.4f * (delta / dt)
                                lastT = now
                                drag += delta

                                // 官方：拖过半页当场切换（与通话设置弹层一致），不等松手

                                if (drag < -pageWidthPx / 2f && baseIndex < DS_VOICES.lastIndex) {

                                    baseIndex += 1

                                    drag += pageWidthPx

                                } else if (drag > pageWidthPx / 2f && baseIndex > 0) {

                                    baseIndex -= 1

                                    drag -= pageWidthPx

                                }
                            }
                        },
                        onDragEnd = { settleDrag() },
                        onDragCancel = { settleDrag() },
                    )
                },
        ) {
            LaunchedEffect(constraints.maxWidth) {
                pageWidthPx = constraints.maxWidth.toFloat()
            }
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(width = 180.dp, height = 102.dp)
                        .clip(RoundedCornerShape(51.dp))
                        .background(blobC1)
                        .alpha(if (voice.available) 1f else 0.55f)
                        .clickable(
                            interactionSource = blobInteraction,
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    FluidBlob(
                        params = FluidBlobParams(
                            color1 = blobC1,
                            color2 = blobC2,
                            color3 = blobC3,
                                    // M576：官方 R4.1 —— offset.x = 常量 + 冲量积分 jp4.e，由拖拽速度驱动；
                                    // ∫速度dt = 位移 ⇒ 一阶等价于"偏移 ∝ 拖动距离"，松手 drag→0 自然回落。
                                    offsetX = blobOffsetX,
                        ),
                        modifier = Modifier.fillMaxSize(),
                        speed = blobSpeed,
                        phaseJumpKey = baseIndex,
                        phaseJump = 0f,
                    )
                    // M572：官方 blob 之上还有一层 FluidBlobGlassOverlay（白色竖直渐变，alpha = glassIntensity 0.2）
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    0f to androidx.compose.ui.graphics.Color.White.copy(alpha = 0.2f),
                                    1f to androidx.compose.ui.graphics.Color.Transparent,
                                ),
                            ),
                    )
                }
        // M659：官方「色块→音色名」比我们低约 15dp，这里按实测补偿
        Spacer(Modifier.height(32.dp))
                // 文字区：当前/左/右 三页，1:1 跟手，两侧裁切
                Box(
                    modifier = Modifier.fillMaxWidth().height(68.dp).clipToBounds(),
                ) {
                    for (pageOffset in -1..1) {
                        val p = baseIndex + pageOffset
                        if (p !in DS_VOICES.indices) continue
                        val v = DS_VOICES[p]
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset { IntOffset((pageOffset * pageWidthPx + drag).roundToInt(), 0) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // 官方 voice.VoicePage：名称 17sp/22sp、说明 14sp/22sp
                            Text(
                                text = v.name,
                                fontSize = 17.sp,
                                lineHeight = 22.sp,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = v.desc,
                                fontSize = 14.sp,
                                lineHeight = 22.sp,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            // 固定高度占位：可用音色留空，保证切换时下方 dots/按钮不跳动
                            Box(modifier = Modifier.height(20.dp), contentAlignment = Alignment.Center) {
                                if (!v.available) {
                                    Text(
                                        text = "官方暂未开放",
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        color = colors.textSecondary.copy(alpha = 0.7f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // ---------- 4 个分页点：官方 6dp 圆、间距 14dp（实测 16px/38.7px）----------
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            DS_VOICES.indices.forEach { i ->
                val active = i == index
                val dotColor by animateColorAsState(
                    if (active) colors.brand else colors.borderMuted,
                    tween(200),
                    label = "dot$i",
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
        }

        // M652：底部留白同样自适应（原来固定 98dp，会把按钮顶出屏幕）

    }
}
