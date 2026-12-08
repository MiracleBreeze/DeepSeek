package com.deepseek.android.ui.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * 侧栏值：Closed=偏移 0，Open=偏移 = 抽屉宽（px）。
 */
enum class DsDrawerValue { Closed, Open }

/** 锚点还没设好时 offset 是 NaN，layout 里不能直接 round。 */
private fun safeOffset(v: Float): Float = if (v.isNaN()) 0f else v

/** M537：官方方向锁 `atan2(|Δy|,|Δx|) ≤ 30°` 等价于 `|Δy| ≤ |Δx| × tan30°`。 */
private const val TAN_30_DEG = 0.57735026f

/** 不接管这次手势时，把这一轮指针事件读完（不消费），避免影响子组件。 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.drainUntilUp(
    id: androidx.compose.ui.input.pointer.PointerId,
) {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == id } ?: return
        if (!change.pressed) return
    }
}

/**
 * 侧栏 host（M287）。
 *
 * 官方 P2B 实测（`08_P2_侧栏开合/P2_补测_拖拽跟手与边缘手势.md`）：
 * - 按住拖拽：**严格 1:1 跟手**（斜率 1.0019，残差 0.27px），不插值不加弹簧；
 * - 松手吸附：按**面板半宽**判据（AnchoredDraggable 默认 50%）；
 * - 松手 fling：`ExponentialDecay(frictionMultiplier = 20f, absVelocityThreshold = 0.1f)`；
 * - 点击开合：`spring(0.9, 1500)`；
 * - 起手区：App 自己的手势带 = **[24dp, 40dp)**；x<24dp 归系统返回手势（官方没做 gesture exclusion）；
 * - 宽度：`min(326dp, 屏宽 × 0.8)`。
 *
 * 两个实现要点（M287 踩过）：
 * 1. 手势识别挂在**不移动的根节点**上。挂在会跟着位移的内容盒上时，读到的坐标被自身位移抵消，
 *    实测拖动只有约 0.49 倍速（不是 1:1）。
 * 2. 起手带：官方 P2B 只验到 [24dp,40dp) 这条带能起手；但用户现场要求「聊天页任意位置右滑也能开」（M287 首版\n *    只留 24–40dp，被判定为功能退化），所以这里放开为整页右滑（向左拖由锚点自然钳住）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DsDrawerHost(
    state: AnchoredDraggableState<DsDrawerValue>,
    drawerWidth: Dp,
    gesturesEnabled: Boolean = true,
    /** M449：这个矩形内的手势不归抽屉（图片行自己横滑），其余区域照常右滑开抽屉。 */
    gestureExclusion: androidx.compose.ui.geometry.Rect? = null,
    drawerContent: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val widthPx = with(density) { drawerWidth.toPx() }
    val open = state.currentValue == DsDrawerValue.Open
    val scope = rememberCoroutineScope()
    // M318：录音时手势要禁用，但**不能把 pointerInput 从链上摘掉**：摘掉会让 Compose 取消
    // 子节点（「按住说话」）正在进行的指针流（实测第一次 MOVE 就收到 pressed=false，录音立即结束）。
    // 所以关闭态始终安装同一个 pointerInput，只在其内部按最新 enabled 决定是否接管。
    val enabledState = androidx.compose.runtime.rememberUpdatedState(gesturesEnabled)
    // M450：排除矩形会随面板高度变化，pointerInput 只以宽度为 key，必须用 rememberUpdatedState 读最新值，
    // 否则闭包里永远是首次组合时的 null → 图片行照样带动整页（M449 的回归）。
    val exclusionState = androidx.compose.runtime.rememberUpdatedState(gestureExclusion)

    Box(
        modifier = Modifier
            .fillMaxSize()
            // M537：**开/关共用同一套手势**（官方  的状态机也只挂一次 pointerInput）。
            // 旧实现打开态走库的 `anchoredDraggable`、关闭态走自写循环 —— 两套识别器导致
            // 「打开能拖、关闭拖不动 / 松手方向不对」的手感差异，正是用户报的问题。
            .pointerInput(widthPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // M449：图片行那一条不归抽屉（LazyRow 自己横滑），其余区域照常右滑开抽屉
                    if (exclusionState.value?.contains(down.position) == true) {
                        drainUntilUp(down.id)
                        return@awaitEachGesture
                    }
                    if (!enabledState.value || state.offset.isNaN()) {
                        // 录音中：让手势留在输入区，自己不消费任何事件，只等这一轮结束
                        drainUntilUp(down.id)
                        return@awaitEachGesture
                    }
                    var locked = false
                    var accumulatedX = 0f
                    var accumulatedY = 0f
                    var lastX = down.position.x
                    var lastY = down.position.y
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    while (true) {
                        // 录音开始后立即放弃这次抽屉手势（不消费、不位移），把指针留给输入区
                        if (!enabledState.value) break
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val dx = change.position.x - lastX
                        val dy = change.position.y - lastY
                        lastX = change.position.x
                        lastY = change.position.y
                        tracker.addPosition(change.uptimeMillis, change.position)
                        if (!locked) {
                            accumulatedX += dx
                            accumulatedY += dy
                            // 方向锁：官方  用 `atan2(|Δy|,|Δx|)×180/π ≤ 30°` 才接管横向抽屉，
                            // 超过 30° 交还给列表纵向滚动。旧实现是 `|dx| > |dy|×1.2`（≈39.8°），
                            // 比官方更容易把斜滑吃掉。
                            if (kotlin.math.hypot(accumulatedX, accumulatedY) > viewConfiguration.touchSlop) {
                                if (abs(accumulatedY) <= abs(accumulatedX) * TAN_30_DEG) {
                                    locked = true
                                    // 1:1 跟手：滑到锁定的这段位移一次性补上（官方也是累加 clamp）
                                    state.dispatchRawDelta(accumulatedX)
                                    change.consume()
                                } else {
                                    break
                                }
                            }
                        } else {
                            state.dispatchRawDelta(dx)
                            change.consume()
                        }
                        if (!change.pressed) break
                    }
                    // 松手：库按 positionalThreshold(distance×0.5) / velocityThreshold(326dp) 决定吸附
                    if (locked) {
                        val velocity = tracker.calculateVelocity().x
                        scope.launch { state.settle(velocity) }
                    }
                }
            },
    ) {
        // 主内容：推入式（跟着抽屉右移）
        // M481/M538：按官方实测（02_阴影与遮罩实现）的三层视觉：
        //   scrim = 纯黑 (1-p)×0.2 画在内容层（不是面板上）
        //   内容整体 alpha = 1 - p×0.5
        //   M538 补上内容缩放 = 1 - p×0.05（官方  的 closeScale）
        val progress = (safeOffset(state.offset) / widthPx).coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(safeOffset(state.offset).roundToInt().coerceAtLeast(0), 0) }
                // M674：抽屉关闭时不挂离屏图层（alpha/scale 会强制整个内容走离屏缓冲，
                // 1080×2400 一帧约 10MB；关闭态 alpha=1/scale=1 视觉等价，只是省这层缓冲）。
                .then(
                    if (progress > 0.001f) {
                        Modifier.graphicsLayer {
                            alpha = 1f - progress * 0.5f
                            val scale = 1f - progress * 0.05f
                            scaleX = scale
                            scaleY = scale
                        }
                    } else {
                        Modifier
                    },
                )
                .drawBehind {
                    if (progress < 0.999f) {
                        drawRect(color = androidx.compose.ui.graphics.Color(0xFF000000), alpha = (1f - progress) * 0.2f)
                    }
                },
        ) {
            content()
        }

        // M328：把左侧边缘条排除出系统返回手势，否则从屏幕最左缘起手会被系统「返回」吃掉、
        // 抽屉根本收不到事件（官方也是靠这条排除区才能从边缘拉开）。
        if (!open) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(48.dp)
                    .fillMaxHeight()
                    .systemGestureExclusion(),
            )
        }

        // 抽屉面板：贴在屏幕左侧外，随偏移滑入
        Box(
            modifier = Modifier
                .width(drawerWidth)
                .fillMaxHeight()
                .offset { IntOffset((safeOffset(state.offset) - widthPx).roundToInt(), 0) },
        ) {
            drawerContent()
        }
    }
}
