package com.deepseek.android.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember

/**
 * M549：设置子页转场。
 *
 * 官方实测（当前版；当前版 同参数）：
 * - 容器 `AnimatedContent` + `fadeIn`/`fadeOut`，曲线 `spring(dampingRatio = 1.0f, stiffness = 1400.0f)`；
 * - 旧页 **16ms 内掉到 0.09**（视觉上瞬时消失）→ 新页淡入约 **177–224ms** 到位；
 * - 全程 **无位移、无缩放**（dy=+0、dx≤6px、s=1.000），背景始终可见、不闪黑/闪白；
 * - **页内箭头返回与系统返回不对称**：系统返回是 **0ms 硬切**。
 *
 * 因此这里只做「新页淡入」（旧页随重组立即消失 = fade-through），
 * 并用 [requestInstant] 让系统返回走硬切，参照官方行为这个不对称行为。
 */
object SettingsPageTransition {

    /** M550：调试用慢动作倍率（--ei anim_slowdown 10 时=10，动画时长×10、位移不变），正常=1。 */
    var slowMotionScale: Float = 1f

    private val state = mutableStateOf(false)

    /** 只读观察（Compose 里读它会订阅变化，保证回到设置首页时能触发重组）。 */
    val instantNext: Boolean
        get() = state.value

    /** 系统返回：下一帧不播动画。 */
    fun requestInstant() {
        state.value = true
    }

    /** 取一次并复位。 */
    fun consumeInstant(): Boolean {
        val v = state.value
        state.value = false
        return v
    }
}

/**
 * 进入页面时的 alpha：0 → 1，用官方那条 `spring(1.0, 1400)`；
 * `instant = true` 时直接为 1（系统返回的硬切）。
 */
@Composable
fun rememberPageEnterAlpha(instant: Boolean = false): State<Float> {
    val anim = remember { Animatable(if (instant) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!instant) {
            anim.animateTo(1f, spring(dampingRatio = 1.0f, stiffness = 1400.0f))
        }
    }
    return remember(anim) { derivedStateOf { anim.value } }
}
