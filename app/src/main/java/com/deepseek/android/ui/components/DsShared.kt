package com.deepseek.android.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deepseek.android.R
import com.deepseek.android.ui.theme.DsComponentType
import com.deepseek.android.ui.theme.DsSize
import com.deepseek.android.ui.theme.LocalDsColors
import com.deepseek.android.ui.theme.LocalDsType

/**
 * P1 共享组件（原版 AppButton/AppModalBottomSheet 的 2.75 版本）。
 * 值来自 docs2/component-constants + docs3/corner-radius/text-style；供 auth/settings/voice/share 等页面用。
 */
@Composable
fun DsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
) {
    val colors = LocalDsColors.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        color = if (primary) colors.brand else colors.surfaceMuted,
        contentColor = if (primary) Color.White else colors.textPrimary,
        modifier = modifier.height(44.dp),
    ) {
        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(text = text, style = DsComponentType.buttonMedium)
        }
    }
}

/** 原版 StartAlignedFilledAppTopBar/AppTopBar 的 2.75 版本。 */
@Composable
fun DsTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = LocalDsColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(DsSize.topBarHeight)
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            androidx.compose.foundation.Image(
                painter = painterResource(R.drawable.ic_chevron_left_outline_20),
                contentDescription = "返回",
                modifier = Modifier
                    .size(20.dp)
                    .clickable { onBack() },
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = title,
            style = LocalDsType.current.topBarTitle,
            color = colors.textPrimary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

/** 原版 AppChip 的 2.75 版本。 */
@Composable
fun DsChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDsColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) colors.chipSelectedBg else colors.surfaceMuted,
        contentColor = if (selected) colors.brand else colors.textPrimary,
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = DsComponentType.chip,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
@Composable
fun DsModalBottomSheet(
    onDismissRequest: () -> Unit,
    /** 容器底色；默认沿用主题的 sheetBg（浅色白 / 深色 #292929），通话设置弹层要传 #F8F8F8。 */
    containerColor: Color = LocalDsColors.current.sheetBg,
    /** M395：底部留白（含系统导航栏 inset 之外的那段）。通话设置弹层实测官方只留 26.5dp，比默认少 8dp。 */
    bottomPadding: androidx.compose.ui.unit.Dp = 16.dp,
    /** M654：内容超屏时允许内部滚动（音色弹层在窄高屏上会被裁）。默认关，不影响其它弹层。 */
    scrollable: Boolean = false,
    /** M656：底部固定操作区（如「确认」按钮）——不随内容滚动，任何屏幕都可见。 */
    footer: (@Composable () -> Unit)? = null,
    /** M658：**固定高度（dp）**。官方音色弹层实测 539dp（1240x2772@3.5x → 1888px）。 */
    height: androidx.compose.ui.unit.Dp? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    // 官方：卡片可以往下拖着关掉（松手超过阈值就 dismiss），点后面灰色遮罩也能关。
    val dragOffset = remember { androidx.compose.animation.core.Animatable(0f) }
    // 官方是"从底部升起 / 回落"，不是淡入淡出：用位移做入/出场，并关掉系统 Dialog 的窗口动画
    val enterOffset = remember { androidx.compose.animation.core.Animatable(1f) }
    var dismissing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { enterOffset.animateTo(0f, androidx.compose.animation.core.tween(220)) }
        // M658：**不要用 LocalConfiguration.screenHeightDp** —— 在 Dialog 里它可能只报告"窗口可用高度"
        // （实测我们这台机器它只给到 ~489dp，导致 height 被 coerceAtMost 压到 450dp，永远比官方矮）。
        // 用 displayMetrics 拿真实屏幕高度，再换算成 dp。
        val screenH = with(LocalDensity.current) {
            androidx.compose.ui.platform.LocalContext.current.resources.displayMetrics.heightPixels.toDp()
        }
    fun dismiss() {
        if (dismissing) return
        dismissing = true
        scope.launch {
            enterOffset.animateTo(1f, androidx.compose.animation.core.tween(200))
            onDismissRequest()
        }
    }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // 关掉系统 Dialog 自带的那层 dim，否则会和下面的 0.32 遮罩叠成 0.6（实测 67 vs 官方 168）
        val dialogWindowProvider = androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider
        androidx.compose.runtime.SideEffect {
            // M395：原来把系统 dim 关成 0、自己画一层 0.32 遮罩 —— 后果是 **Dialog 窗口从状态栏下沿开始**，
            // 状态栏那块根本没被压暗（官方整屏 168，我们 y<100 还是 #F8F8F8）。
            // 现在反过来：遮罩交回系统 dim（0.32 → 248×0.68 = 168，正好官方值），背景那层 Box 只留点击。
            dialogWindowProvider?.window?.setDimAmount(0.32f)
            // 关掉系统 Dialog 默认的淡入淡出，位移由下面 enterOffset 负责
            dialogWindowProvider?.window?.setWindowAnimations(0)
            // M659：Dialog 窗口会被系统栏扣掉高度（实测少 ~74dp），导致弹层最高只有 465dp。
            // 两步解决：
            // 1) FLAG_LAYOUT_NO_LIMITS 允许窗口铺到系统栏区域之外；
            // 2) 显式按 **displayMetrics 的整屏像素** setLayout（MATCH_PARENT 仍会扣 inset）。
            dialogWindowProvider?.window?.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            )
            // M659：窗口不再由系统"居中"摆放 —— Dialog 默认居中，NO_LIMITS 后窗口比屏幕高时
            // 会整体下移（实测底部超出屏 41px）。改成贴底对齐，弹层底边就正好等于屏幕底边。
            dialogWindowProvider?.window?.setGravity(android.view.Gravity.BOTTOM)
            val dm = dialogWindowProvider?.window?.context?.resources?.displayMetrics
            if (dm != null) {
                dialogWindowProvider?.window?.setLayout(dm.widthPixels, dm.heightPixels)
            } else {
                dialogWindowProvider?.window?.setLayout(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            // 遮罩已经交给系统 dim（见上面的 setDimAmount(0.32f)）；这层只负责"点空白处关闭"。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { dismiss() },
            )
            CompositionLocalProvider(LocalDensity provides density) {
                Surface(
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    // 官方弹层底色：浅 #FFFFFF / 深 #292929（re/r64_official_voice_dark.png 采样 41,41,41）；
                    // 通话设置弹层是 #F8F8F8，由调用方传 containerColor 覆盖
                    color = containerColor,
                    modifier = Modifier
                        .offset {
                            androidx.compose.ui.unit.IntOffset(
                                0,
                                (dragOffset.value + enterOffset.value * screenH.toPx()).roundToInt(),
                            )
                        }
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dragOffset.value > 120.dp.toPx()) {
                                        dismiss()
                                    } else {
                                        scope.launch { dragOffset.animateTo(0f) }
                                    }
                                },
                                onDragCancel = { scope.launch { dragOffset.animateTo(0f) } },
                            ) { _, dy ->
                                scope.launch {
                                    dragOffset.snapTo((dragOffset.value + dy).coerceAtLeast(0f))
                                }
                            }
                        },
                ) {
                    Column(
                        // M656：外层只负责"高度上限 + 内边距"，内容滚动放到内层，
                        // 底部操作区（footer）固定不滚 —— 任何屏幕比例下按钮都完整可见。
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .then(
                                when {
                                    // M658：给了固定高度就按它（官方量出来的 dp），但不超过屏高 92%
                                    height != null -> Modifier.requiredHeight(height.coerceAtMost(screenH * 0.92f))
                                    scrollable -> Modifier.heightIn(max = (screenH * 0.86f).coerceAtLeast(260.dp))
                                    else -> Modifier
                                },
                            )
                            .padding(top = 16.dp, bottom = bottomPadding),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (scrollable) Modifier.weight(1f) else Modifier)
                                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                        ) {
                            content()
                        }
                        footer?.invoke()
                    }
                }
            }
        }
    }
}