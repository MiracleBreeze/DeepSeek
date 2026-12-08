package com.deepseek.android.ui.chat.voice

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.ui.theme.DS_UI_SCALE
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 录音浮层（M317）。
 *
 * 视觉全部来自 `DeepSeek语音输入_交付` 与官方真机取证：
 * - 着色器：`res/raw/voice_mask.agsl`（官方原文，），SDK>=33 走 `RuntimeShader`（ 路径①）。
 * - 驱动量： 的逐帧积分器：dt 钳 0.1s、1-exp(-f·dt) 核、
 *   audio 24/8、glow 18/6、speed 30/3.5、cancel 10Hz、touch 24Hz（g<0.02 一步到位）。
 * - 入场/呼吸：`v0a.d = y0a(spring(0.2,1000), spring(1.0,130), spring(0.8,300))`
 *   → entranceScale = 1/max(m.a,0.01)（  / `axb.b()`），breathLevel = 弹簧跟随 audioLevel。
 * - uniform 绑定： 的 float[27]，AGSL 路径的 `spacingPx` 是**常量 13.0f**（ 两条路径的差异）。
 * - 布局：`v0a.a = ShaderVoiceInputLayout(351, 12, 272, 54, 96, 33, 0)`；
 *   （VoiceInputOverlay 的 MeasurePolicy）证明：
 *     waveform 中心线 y = H - toPx(m98.a() + fallbackBottomOffset(96dp))
 *     label 底边      = waveform 中心 - waveformHeight/2 - labelWaveformSpacing(33dp)
 *   官方真机（1080×2400，密度 2.75）实测：waveform 中心 2095、label 文本框 [366,1865..1930]，
 *   反推 m98.a() = 16dp（= 系统导航栏 48px ÷ 系统密度 3.0），本机导航栏 48px → 按 11/12 缩放即 44px。
 * - 文案：官方 strings.xml `recording_label`「松手发送，上滑取消」、
 *   `record_swiped_up_label`「松手取消」、`record_remaining_second(s)`「录音将在 %d 秒后结束」；
 *   （VoiceInputOverlay.kt）逻辑：剩余 ≤5000ms 时显示倒计时，否则显示 recording_label。
 * - labelStyle：14sp / lineHeight 22sp / Normal / 白色；
 *   官方 node 高度 61px = 22sp×2.75。
 * - 条纹：官方静音录音截图逐像素量得 44 根，宽 2dp、间距 6dp、高 6.2dp，
 *   横向白色渐变（边缘 alpha≈0.08、中段 0.8，25%/75% 处到顶）。
 */

/** ：AGSL 路径 spacingPx 为常量 13.0f（GLES 路径才是 13×density）。 */
private const val AGSL_SPACING_PX = 13f

/**  idx26：vmAudioLift 恒 0.1f。 */
private const val VM_AUDIO_LIFT = 0.1f

/**
 *  逐帧积分器。
 *
 * 没有用 Compose 的 Animatable：官方是**同一个 dt 推进所有量**，且弹簧的
 * 目标是逐帧变化的 audioLevel；这里统一用半隐式欧拉推进，dt 同样钳 0.1s。
 */
class VoiceMaskIntegrator {
    var audio = 0f
        private set
    var time = 0f
        private set
    var flow = 0f
        private set
    var speed = 0f
        private set
    var glow = 0f
        private set
    var cancel = 0f
        private set
    var touchX = 0f
        private set
    var touchY = 0f
        private set

    /** ：entranceScale = 1 / max(m.a, 0.01)；m.a 从 0.8 弹到 1。 */
    var entrance = 1.25f
        private set

    /**  idx19：breathLevel = n.a。 */
    var breath = 0f
        private set

    // m = Zwb(0.8f)（入场弹簧），n = Zwb(0f)（呼吸弹簧）
    private var m = 0.8f
    private var mv = 0f
    private var n = 0f
    private var nv = 0f

    private fun k(freq: Float, dt: Float) = 1f - exp(-freq * dt)

    /**  三段折线速度映射：x=audio → (0..t)→(0..120)、(t..0.25)→(120..200)、(0.25..1)→(200..360)。 */
    private fun speedTarget(x: Float): Float {
        val t = 0.025f
        return when {
            x < t -> x * 120f / t
            x < 0.25f -> (x - t) * 80f / 0.15f + 120f
            else -> (x - 0.25f) * 160f / 0.75f + 200f
        }
    }

    /** 阻尼弹簧一步：a = -k(x-target) - 2ζ√k·v（Compose spring 的力模型）。 */
    private fun spring(x0: Float, v0: Float, target: Float, stiffness: Float, damping: Float, dt: Float): Pair<Float, Float> {
        val v = v0 + (-stiffness * (x0 - target) - 2f * damping * sqrt(stiffness) * v0) * dt
        return (x0 + v * dt) to v
    }

    /** 按下瞬间重置（ 里 p6=true 的分支）。 */
    fun press() {
        m = 0.8f
        mv = 0f
        n = 0f
        nv = 0f
        audio = 0f
        glow = 0f
        cancel = 0f
        entrance = 1.25f
    }

    fun update(
        rawDt: Float,
        targetAudio: Float,
        targetCancel: Float,
        pressing: Boolean,
        targetTouchX: Float,
        targetTouchY: Float,
    ) {
        // dt = coerceIn(0f, 0.1f)，NaN/Inf → 0
        val dt = if (rawDt.isNaN() || rawDt.isInfinite()) 0f else rawDt.coerceIn(0f, 0.1f)
        if (dt <= 0f) return
        val ta = if (targetAudio.isNaN()) 0f else targetAudio.coerceIn(0f, 1f)

        // i：audioLevel（上升 24Hz / 回落 8Hz）
        audio += (ta - audio) * k(if (ta > audio) 24f else 8f, dt)

        // h：cancelMix（10Hz）
        cancel += (targetCancel.coerceIn(0f, 1f) - cancel) * k(10f, dt)

        // g：glow（18/6 不对称）
        val gTarget = if (pressing) 1f else 0f
        glow += (gTarget - glow) * k(if (pressing) 18f else 6f, dt)

        // l：speedPx（30/3.5 不对称）
        val sTarget = speedTarget(audio)
        speed += (sTarget - speed) * k(if (sTarget > speed) 30f else 3.5f, dt)

        // j：time 相位
        time += (1f - 0.8f * cancel) * (0.5f * audio.pow(1.5f) + 1f) * 1.1f * dt

        // k：flowOffset
        flow += dt * speed * (1f - 0.8f * cancel)

        // e/f：touch（g<0.02 时一步到位，避免松手拖尾）
        val lerp = if (glow < 0.02f) 1f else k(24f, dt)
        touchX += (targetTouchX - touchX) * lerp
        touchY += (targetTouchY - touchY) * lerp

        // m：入场弹簧（spring(0.2, 1000)），目标恒 1
        val (nm, nmv) = spring(m, mv, 1f, 1000f, 0.2f, dt)
        m = nm
        mv = nmv
        entrance = 1f / m.coerceAtLeast(0.01f)

        // n：呼吸弹簧（spring(0.8, 300)），目标 = audioLevel，负值归零
        val (nn, nnv) = spring(n, nv, ta, 300f, 0.8f, dt)
        n = if (nn < 0f) 0f else nn
        nv = if (nn < 0f) nnv.coerceAtLeast(0f) else nnv
        breath = n
    }
}

/**
 * 波形几何：官方静音录音截图逐像素量得 **45 根、宽 2dp、间距 6dp、静音高 17px=6.2dp**；
 * 最大高度取 `v0a.a.waveformHeight = 54dp`（official 的 barHeight = min + (H-min)*progress）。
 */
private object WaveformSpec {
    const val COUNT = 45
    const val DASH_W_DP = 2f
    const val MIN_H_DP = 6.2f
    const val MAX_H_DP = 54f
    const val PITCH_DP = 6f
    const val PEAK_ALPHA = 0.8f
    const val EDGE_ALPHA = 0.08f

    /** 每帧向目标高度逼近的速率（Hz）；官方每根 bar 用 `animateFloatAsState`。 */
    const val EASE_HZ = 14f
}

@Composable
fun VoiceMaskView(
    audioLevel: Float,
    bars: FloatArray,
    cancelActive: Boolean,
    remainingMs: Long,
    touch: Offset,
    modifier: Modifier = Modifier,
    /** M320：松手后进入「识别中」（服务端 状态），浮层保留、400ms 后显示「识别中」 */
    recognizing: Boolean = false,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    // 用 App 解析后的主题（LocalDsColors）判断明暗，不能用 isSystemInDarkTheme：
    // 用户可在设置里强制浅色/深色，shader 的 darkAppearance / cancelAlphaScale 必须跟随 App 主题。
    val dark = com.deepseek.android.ui.theme.LocalDsColors.current.pageBg.luminance() < 0.5f

    val shaderText = remember {
        runCatching {
            context.resources.openRawResource(com.deepseek.android.R.raw.voice_mask)
                .bufferedReader().use { it.readText() }
        }.getOrDefault("")
    }
    val runtimeShader = remember(shaderText) {
        if (Build.VERSION.SDK_INT >= 33 && shaderText.isNotBlank()) {
            runCatching { android.graphics.RuntimeShader(shaderText) }.getOrNull()
        } else {
            null
        }
    }

    // 服务端()：导航栏高度按**系统密度**换算成 dp（48px ÷ 3.0 = 16dp），再用 App 密度 2.75 绘制。
    // WindowInsets 给的是物理 px，这里先除以基础密度得到 dp，再乘 App 密度（等价 ×11/12）。
    val baseDensity = density.density / DS_UI_SCALE
    val navInsetPx = WindowInsets.navigationBars.getBottom(density)
    val navDp = if (baseDensity > 0f) navInsetPx / baseDensity else 0f
    val navPx = with(density) { navDp.dp.toPx() }

    val integrator = remember { VoiceMaskIntegrator() }
    var frame by remember { mutableIntStateOf(0) }
    val audioState = rememberUpdatedState(audioLevel)
    val barsState = rememberUpdatedState(bars)
    val cancelState = rememberUpdatedState(cancelActive)
    val touchState = rememberUpdatedState(touch)
    val recognizingState = rememberUpdatedState(recognizing)
    // 波形每根的显示高度（0..1），逐帧向频谱目标逼近
    val displayed = remember { FloatArray(WaveformSpec.COUNT) }
    // M320：「识别中」的起算时刻（进入该状态的时刻）与已持续时长
    var recognizingSince by remember { mutableLongStateOf(0L) }
    var recognizingElapsed by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        integrator.press()
        // touch 初值 = 按下点，避免第一帧光晕跳到 (0,0)
        val t0 = touchState.value
        integrator.update(1f / 60f, audioState.value, cancelTarget(cancelState.value), true, t0.x, t0.y)
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = (now - last) / 1_000_000_000f
                last = now
                val t = touchState.value
                integrator.update(
                    rawDt = dt,
                    targetAudio = audioState.value,
                    targetCancel = cancelTarget(cancelState.value),
                    pressing = !recognizingState.value,
                    targetTouchX = t.x,
                    targetTouchY = t.y,
                )
                val target = barsState.value
                val k = 1f - exp(-WaveformSpec.EASE_HZ * dt.coerceIn(0f, 0.1f))
                for (i in 0 until WaveformSpec.COUNT) {
                    val goal = target.getOrElse(i) { 0f }.coerceIn(0f, 1f)
                    displayed[i] += (goal - displayed[i]) * k
                }
                if (recognizingState.value) {
                    if (recognizingSince == 0L) recognizingSince = now
                    recognizingElapsed = (now - recognizingSince) / 1_000_000L
                } else {
                    recognizingSince = 0L
                    recognizingElapsed = 0L
                }
                frame++
            }
        }
    }

    // 服务端：识别态（aa2）超过 400ms 才显示「识别中」，避免一闪而过
    val label = when {
        recognizing -> if (recognizingElapsed >= 400L) "识别中" else ""
        cancelActive -> "松手取消"
        remainingMs <= VoiceInputSpec.COUNTDOWN_WINDOW_MS ->
            "录音将在 ${countdownSeconds(remainingMs)} 秒后结束"
        else -> "松手发送，上滑取消"
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_EXPRESSION") frame

            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val cancel = integrator.cancel
            val shader = runtimeShader
            if (shader != null && Build.VERSION.SDK_INT >= 33) {
                runCatching {
                    //  uniform 表；float[27] 逐项对应
                    shader.setFloatUniform("resolution", w, h)
                    shader.setFloatUniform("touch", integrator.touchX, integrator.touchY)
                    shader.setFloatUniform("time", integrator.time)
                    shader.setFloatUniform("glow", integrator.glow)
                    shader.setFloatUniform("cancelMix", cancel)
                    shader.setFloatUniform("intensity", 1f)
                    // ：AGSL 路径 spacingPx = 13.0f（常量），不是 13×density
                    shader.setFloatUniform("spacingPx", AGSL_SPACING_PX)
                    shader.setFloatUniform("pixelScale", density.density)
                    shader.setFloatUniform("audioLevel", integrator.audio)
                    shader.setFloatUniform("breathLevel", integrator.breath)
                    shader.setFloatUniform("cancelAlphaScale", if (dark) 0.9f else 0.7f)
                    shader.setFloatUniform("baselineOffset", navPx)
                    shader.setFloatUniform("entranceScale", integrator.entrance)
                    //  arcRadius：以 w 为弦、矢高 min(0.06h, w/4) 的圆弧外接半径
                    val halfW = (w * 0.5f).coerceAtLeast(1f)
                    val sag = (0.06f * h).coerceAtMost(0.5f * halfW).coerceAtLeast(1f)
                    shader.setFloatUniform("arcRadius", hypot(halfW, halfW * halfW / (2f * sag)))
                    shader.setFloatUniform("flowOffsetPx", integrator.flow * density.density)
                    shader.setFloatUniform("darkAppearance", if (dark) 1f else 0f)
                    shader.setFloatUniform("vmAudioLift", VM_AUDIO_LIFT)
                    // ：focusColor #FF0066FF；取消态 #FF6565（HANDOFF  /  深色值）
                    shader.setColorUniform("focusColor", android.graphics.Color.parseColor("#0066FF"))
                    shader.setColorUniform("cancelColor", android.graphics.Color.parseColor("#FF6565"))
                }
                val paint = android.graphics.Paint().apply { this.shader = shader }
                drawIntoCanvas { canvas -> canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint) }
            } else {
                // SDK<33 兜底：同一套积分器驱动的弧形渐变（官方走 GLES/legacy，不在本机路径上）
                val lift = 40f + integrator.audio * 120f
                val top = h - 160f - lift
                val path = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, top)
                    quadraticBezierTo(w * 0.5f, top - 80f, w, top)
                    lineTo(w, h)
                    close()
                }
                val base = androidx.compose.ui.graphics.lerp(Color(0xFF0066FF), Color(0xFFFF6565), cancel)
                drawPath(
                    path = path,
                    brush = Brush.verticalGradient(
                        colors = listOf(base.copy(alpha = 0f), base.copy(alpha = 0.75f)),
                        startY = top - 80f,
                        endY = h,
                    ),
                )
            }

            // 波形（M319）：45 根、宽 2dp、间距 6dp；静音 6.2dp、最大 54dp。
            // 高度来自 FFT 频谱（VoiceSpectrumAnalyzer），逐帧向目标逼近。
            val centerY = h - navPx - 96.dp.toPx()
            val dashW = WaveformSpec.DASH_W_DP.dp.toPx()
            val minH = WaveformSpec.MIN_H_DP.dp.toPx()
            val maxH = WaveformSpec.MAX_H_DP.dp.toPx()
            val pitch = WaveformSpec.PITCH_DP.dp.toPx()
            val totalW = WaveformSpec.COUNT * pitch - (pitch - dashW)
            val startX = (w - totalW) / 2f
            val dashPath = Path()
            for (i in 0 until WaveformSpec.COUNT) {
                val level = displayed[i].coerceIn(0f, 1f)
                val barH = minH + (maxH - minH) * level
                val x = startX + i * pitch
                dashPath.addRect(Rect(x, centerY - barH / 2f, x + dashW, centerY + barH / 2f))
            }
            drawPath(
                path = dashPath,
                brush = Brush.horizontalGradient(
                    0f to Color.White.copy(alpha = WaveformSpec.EDGE_ALPHA),
                    0.25f to Color.White.copy(alpha = WaveformSpec.PEAK_ALPHA),
                    0.75f to Color.White.copy(alpha = WaveformSpec.PEAK_ALPHA),
                    1f to Color.White.copy(alpha = WaveformSpec.EDGE_ALPHA),
                    startX = startX,
                    endX = startX + totalW,
                ),
            )
        }

        Text(
            text = label,
            color = Color.White,
            style = TextStyle(fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                // label 底边 = waveform 中心 - 27dp - 33dp（t0a 的排布）
                .padding(bottom = with(density) { (navPx + 156.dp.toPx()).toDp() }),
        )
    }
}
