package com.deepseek.android.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import kotlinx.coroutines.delay
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import com.deepseek.android.R
import com.deepseek.android.ui.components.DsModalBottomSheet
import com.deepseek.android.core.model.Attachment
import com.deepseek.android.core.model.ChatMessage
import com.deepseek.android.core.model.Citation
import com.deepseek.android.core.model.RequestFragment
import com.deepseek.android.core.model.ResponseFragment
import com.deepseek.android.core.model.Role
import com.deepseek.android.core.model.SearchResult
import com.deepseek.android.core.model.ThinkFragment
import com.deepseek.android.core.model.ToolOpenFragment
import com.deepseek.android.core.model.ToolSearchFragment
import com.deepseek.android.ui.theme.DsSize
import com.deepseek.android.ui.theme.LocalDsColors
import com.deepseek.android.ui.theme.LocalDsType
import java.net.URI
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * 会话页消息列表。
 *
 * 真值：列表水平内边距 16dp；AI 列再 +8dp（正文左 24dp、右 24dp）；
 * 用户气泡右 margin 16dp、圆角 22dp、内边距 16/11dp、填充 #EDF3FE；
 * 操作图标 20dp、间距 20dp（中心距 40.4dp）；已思考 17sp/26sp、chevron 20dp。
 */
@Composable
fun MessageList(
    state: ChatUiState,
    onRegenerate: () -> Unit,
    onCopy: (ChatMessage) -> Unit,
    onReadAloud: (String) -> Unit,
    onStopSpeak: () -> Unit,
    onEditUser: (Int) -> Unit,
    /** M441：编辑 AI 回答（结果存成新版本） */
    onEditAnswer: (Int) -> Unit = {},
    shareMode: Boolean = false,
    selected: Set<Int> = emptySet(),
    onToggleSelect: (Int) -> Unit = {},
    onShare: (Int) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    /** M217：从搜索结果进入时的命中消息下标（只用于定位/禁止自动滚底；M461 起不再画 ‹n/m› 导航条） */
    searchHighlightIndex: Int? = null,
    /** M427：切换同一轮回答的版本（messageId, 版本下标） */
    onSwitchVersion: (Long, Int) -> Unit = { _, _ -> },
    /** M505：继续生成（assistant prefill 续写，官方 `continueReply`） */
    onContinue: () -> Unit = {},
    /** M505：最后一条回答是否可续写（由 ChatViewModel.canContinue 判定） */
    canContinue: Boolean = false,
    /** M536：上下文压缩状态（用量面板里显示「早期 N 条已摘要」+ 立即压缩入口） */
    compaction: UsageCompaction = UsageCompaction(),
    onCompactNow: () -> Unit = {},
    onShowCompactionSummary: () -> Unit = {},
    /** M622：正在生成的文本（局部 state）—— 只有流式气泡读它，避免整页失效。 */
    streamingText: () -> String = { "" },
) {
    val total = state.messages.size + if (state.streaming != null) 1 else 0
    val colors = LocalDsColors.current

    val streamingLength = state.streaming?.fragments?.sumOf { fragment ->
        when (fragment) {
            is ThinkFragment -> fragment.content.length
            is ResponseFragment -> fragment.content.length
            is ToolSearchFragment -> fragment.results.size
            else -> 1
        }
    } ?: 0

    // M680：滚动"跟手"。
    // 以前这里只要 `total` 或正文长度变化就无条件 `scrollToItem(total)`：生成中每来一段正文
    // （主链路每个 chunk 都更新 state.streaming，见 ChatViewModel 的 StreamChunk.Content 分支）
    // 就把列表拽回底部 —— 用户正往上翻的时候，手指被一遍遍抢走，就是"不跟手"。
    //
    // 现在只有"用户自己停在底部"时才跟随：
    //   · 用户拖动/惯性结束后还**能继续往下滚** → 说明他翻上去了，停止跟随；
    //   · 滚动停在全底 → 恢复跟随（包括拖回来、点右下角「转至底部」、自己发消息）。
    // 程序自己的 scrollToItem 不会把跟随关掉（只在"手指刚离开且惯性停了"那一刻判断）。
    var followBottom by remember(listState) { mutableStateOf(true) }
    val dragging by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(listState) {
        var wasDragging = false
        androidx.compose.runtime.snapshotFlow { dragging to listState.isScrollInProgress }
            .collect { (isDrag, scrolling) ->
                if (isDrag) {
                    wasDragging = true
                    // 拖动过程中只要贴到底就立刻恢复跟随
                    if (!listState.canScrollForward) followBottom = true
                } else if (!scrolling) {
                    if (!listState.canScrollForward) {
                        // 停在全底 → 恢复跟随（自己拖回来 / 点「转至底部」/ 程序跟随都算）
                        followBottom = true
                    } else if (wasDragging) {
                        // 手指抬起 + 惯性也停了，却还能往下滚 = 用户停在中间，不要再抢
                        followBottom = false
                    }
                    wasDragging = false
                }
            }
    }
    // 自己发消息 = 明确要回到最新（不受上面的"翻上去了"影响）
    LaunchedEffect(state.messages.count { it.role == Role.USER }) {
        followBottom = true
    }

    LaunchedEffect(total, streamingLength, searchHighlightIndex) {
        // M217：搜索跳转定位时禁止自动滚到底（否则会覆盖掉命中位置）
        if (searchHighlightIndex != null) return@LaunchedEffect
        if (total <= 0) return@LaunchedEffect
        // M680：用户正用手指拖，或已经翻在中间 → 不抢滚动
        if (dragging || !followBottom) return@LaunchedEffect
        listState.scrollToItem(total)
    }

    // M462：整段选中后点「别的地方」要能取消（官方行为）。列表里任意一次点击都发一次 tick，
    // 每条消息各自监听 tick 清掉自己的选中态；点消息本身时由 AssistantMessage 的 onTap 直接清。
    var selectionTick by remember { mutableStateOf(0) }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { selectionTick++ })
            },
        contentPadding = PaddingValues(
            start = DsSize.messageListPaddingH,
            end = DsSize.messageListPaddingH,
            top = DsSize.messageListPaddingTop,
            // M160：官方（长会话滚到底）动作行 y1863..1918，clone 1847 → 列表底部内边距 8dp→2dp
            bottom = 2.dp,
        ),
    ) {
        // M620：加稳定 key，流式更新时未变化的消息可被 Compose 跳过（否则整列表重组，帧时间 25-30ms）
        itemsIndexed(state.messages, key = { _, m -> m.messageId }) { index, message ->
            if (shareMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SelectCircle(selected = index in selected) { onToggleSelect(index) }
                    Box(modifier = Modifier.weight(1f)) {
                        MessageItem(
                            message = message,
                            isLast = false,
                            onRegenerate = {},
                            onCopy = {},
                            onReadAloud = {},
                            speaking = false,
                            onStopSpeak = {},
                            onEditUser = {},
                            onEditAnswer = {},
                            shareMode = true,
                            onShare = { onToggleSelect(index) },
                        )
                    }
                }
            } else {
                val inset = 0.dp
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.padding(horizontal = inset)) {
                    MessageItem(
                        message = message,
                        isLast = index == state.messages.lastIndex && state.streaming == null,
                        onRegenerate = onRegenerate,
                        onCopy = { onCopy(message) },
                        onReadAloud = onReadAloud,
                        speaking = state.speaking && message.messageId == state.speakingMessageId,
                        speechPlaying = state.speechPlaying,
                        onStopSpeak = onStopSpeak,
                        onEditUser = { onEditUser(index) },
                        onEditAnswer = { onEditAnswer(index) },
                        onShare = { onShare(index) },
                        onSwitchVersion = onSwitchVersion,
                        onContinue = onContinue,
                        canContinue = canContinue,
                        // M458：等待态按这一轮用户消息的附件分流（官方 ）：任意非图片 →
                        // 「正在阅读」，只有图片 →「正在分析图片」，无附件 → 三点
                        waitStatus = state.messages.getOrNull(index - 1)
                            ?.takeIf { it.role == Role.USER }
                            ?.attachments?.let { waitStatusFor(it) } ?: MessageStatus.Dots,
                        dismissTick = selectionTick,
                        onDismissSelection = { selectionTick++ },
                        // M536：压缩状态只挂在真正的会话列表上（分享态是多选，不需要）
                        compaction = compaction,
                        onCompactNow = onCompactNow,
                        onShowCompactionSummary = onShowCompactionSummary,
                    )
                    }
                }
            }
        }
        state.streaming?.let { streaming ->
            // M455：流式那条消息是独立 item，之前没传等待态标志 → 带图等待时显示的是三点而不是
            // 「正在分析图片」。这里按这一轮用户消息的附件传进去。
            // M458：改成完整三态规则（文档 →「正在阅读」）；取「最后一条用户消息」而不是「最后一条消息」，
            // 因为重新生成时 messages 末尾是被重生成的 AI 消息。
            val waitStatus = state.messages.lastOrNull { it.role == Role.USER }
                ?.attachments?.let { waitStatusFor(it) } ?: MessageStatus.Dots
            item(key = "streaming") {
                // M622：文本取自局部 state（`streamingText()`），只有这个 item 会因它重组
                val live = streamingText()
                val shown = if (live.isEmpty()) {
                    streaming
                } else {
                    streaming.copy(
                        fragments = listOf(
                            com.deepseek.android.core.model.ResponseFragment(0, 1, live, emptyList()),
                        ),
                    )
                }
                MessageItem(
                    shown, false, onRegenerate, {}, {}, false, false, {}, {},
                    waitStatus = waitStatus,
                )
            }
        }
        item(key = "tail") { Spacer(Modifier.height(1.dp)) }
    }
}

@Composable
private fun MessageItem(
    message: ChatMessage,
    isLast: Boolean,
    onRegenerate: () -> Unit,
    onCopy: () -> Unit,
    onReadAloud: (String) -> Unit,
    speaking: Boolean,
    speechPlaying: Boolean = false,
    onStopSpeak: () -> Unit,
    onEditUser: () -> Unit,
    onEditAnswer: () -> Unit = {},
    shareMode: Boolean = false,
    onShare: () -> Unit = {},
    onSwitchVersion: (Long, Int) -> Unit = { _, _ -> },
    /** M505：继续生成 */
    onContinue: () -> Unit = {},
    canContinue: Boolean = false,
    /** M458：等待态（附件决定），默认三点 */
    waitStatus: MessageStatus = MessageStatus.Dots,
    /** M462：任意外部点击都会 +1，消息自己监听它来取消「整段选中」 */
    dismissTick: Int = 0,
    onDismissSelection: () -> Unit = {},
    /** M536：上下文压缩状态（用量面板） */
    compaction: UsageCompaction = UsageCompaction(),
    onCompactNow: () -> Unit = {},
    onShowCompactionSummary: () -> Unit = {},
    /** M622：正在生成的文本（局部 state）—— 只有流式气泡读它，避免整页失效。 */
    streamingText: () -> String = { "" },
) {
    if (message.role == Role.USER) {
        UserMessage(message, onEditUser)
    } else {
        AssistantMessage(
            message, isLast, onRegenerate, onCopy, onReadAloud, speaking, speechPlaying, onStopSpeak,
            shareMode = shareMode,
            onShare = onShare,
            onSwitchVersion = onSwitchVersion,
            onContinue = onContinue,
            canContinue = canContinue,
            onEditAnswer = onEditAnswer,
            waitStatus = waitStatus,
            dismissTick = dismissTick,
            onDismissSelection = onDismissSelection,
            compaction = compaction,
            onCompactNow = onCompactNow,
            onShowCompactionSummary = onShowCompactionSummary,
        )
    }
}

/** 多选模式的圆形勾选框：20dp 圆，选中变品牌色 + 白勾（官方为蓝色实心圆）。 */
@Composable
private fun SelectCircle(selected: Boolean, onClick: () -> Unit) {
    val colors = LocalDsColors.current
    Box(
        modifier = Modifier
            // M167：官方多选行复选框 x61（clone 72）
            .padding(start = 6.dp, end = 12.dp)
            .size(20.dp)
            .clip(CircleShape)
            .background(if (selected) colors.brand else Color.Transparent)
            .border(1.5.dp, if (selected) colors.brand else colors.pillBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Text(text = "✓", fontSize = 12.sp, color = Color.White)
        }
    }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun UserMessage(message: ChatMessage, onEdit: () -> Unit) {
    val colors = LocalDsColors.current
    val type = LocalDsType.current
    val text = message.fragments.filterIsInstance<RequestFragment>().joinToString("") { it.content }
    // M459：这里原来有一段「搜索命中词给用户气泡加粗」的代码（M444 写的），但 `Text` 一直渲染纯文本，
    // 从来没生效过；官方真机取证（参考版，同一会话分别从搜索/侧边栏进入）两边笔画宽度都是 4px、
    // 正文墨迹差 2.1%，说明**官方在会话内根本不做命中词加粗**。所以整段删掉，不留死代码。
    // 证据：
    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val menuGapPx = with(density) { DsSize.userMenuGap.roundToPx() }
    val menuTopPx = with(density) { DsSize.userMenuTopOffset.roundToPx() }
    val menuPosition = remember(menuGapPx, menuTopPx) { UserMenuPositionProvider(menuGapPx, menuTopPx) }
    // Popup 是独立子组合，会退回系统密度 3.0；把 DsgoogTheme 的 2.75 显式带进去，
    // 否则菜单行高/字号会比原版大 9%（行距 147 vs 133、标签 192 vs 176）。
    val appDensity = density
    var menuOpen by remember { mutableStateOf(false) }
    var selectable by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = DsSize.messageRowPaddingV),
        horizontalAlignment = Alignment.End,
    ) {
        message.attachments.forEach { a ->
            if (a.isImage) {
                MessageImage(a)
            } else {
                FileCard(a)
            }
        }
        if (text.isNotEmpty()) {
            Box {
                Surface(
                    // color-usage.tsv: chart.a #EDF3FE @
                    color = colors.userBubble,
                    // 官方user气泡右下角是小圆角（消息气泡的"尾巴"侧），其余三角 22dp
            shape = RoundedCornerShape(
                topStart = DsSize.userBubbleRadius,
                topEnd = DsSize.userBubbleRadius,
                bottomStart = DsSize.userBubbleRadius,
                bottomEnd = 4.5.dp,
            ),
                    modifier = Modifier.combinedClickable(
                        // 官方：点用户气泡 = 进入「修改输入」态；选择态下点一下只退出选择
                        onClick = { if (selectable) selectable = false else onEdit() },
                        onLongClick = if (selectable) null else ({ menuOpen = true }),
                        // M433：官方长按没有整块灰/黑块，去掉涟漪（那块「大黑块」就是涟漪）
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                    ),
                ) {
                    val bubble: @Composable () -> Unit = {
                        Text(
                            text = text,
                            style = type.bubble,
                            color = colors.textBody,
                            modifier = Modifier
                                .widthIn(max = 300.dp)
                                .padding(
                                    horizontal = DsSize.userBubblePaddingH,
                                    vertical = DsSize.userBubblePaddingV,
                                )
                                // 原版 Text 节点高 72px（26sp 行盒）；高度约束放在 padding 内侧
                                .heightIn(min = 26.dp),
                        )
                    }
                    if (selectable) SelectionContainer { bubble() } else bubble()
                }
                if (menuOpen) {
                    Popup(
                        popupPositionProvider = menuPosition,
                        onDismissRequest = { menuOpen = false },
                        properties = androidx.compose.ui.window.PopupProperties(focusable = true),
                    ) {
                        CompositionLocalProvider(LocalDensity provides appDensity) {
                            Surface(
                                shape = RoundedCornerShape(DsSize.userMenuRadius),
                                color = colors.menuBg,
                                shadowElevation = 8.dp,
                                modifier = Modifier.width(DsSize.userMenuWidth),
                            ) {
                                Column {
                                    UserMenuRow(R.drawable.ic_copy_outline, "复制") {
                                        clipboard.setText(AnnotatedString(text))
                                        menuOpen = false
                                    }
                                    HorizontalDivider(color = colors.hairline, thickness = 0.4.dp)
                                    UserMenuRow(R.drawable.ic_select_outline, "选择文本") {
                                        selectable = true
                                        menuOpen = false
                                    }
                                    HorizontalDivider(color = colors.hairline, thickness = 0.4.dp)
                                    UserMenuRow(R.drawable.ic_edit_outline_20, "修改") {
                                        menuOpen = false
                                        onEdit()
                                    }
                                    HorizontalDivider(color = colors.hairline, thickness = 0.4.dp)
                                    UserMenuRow(R.drawable.ic_share_outline_20, "分享") {
                                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                            this.type = "text/plain"
                                            putExtra(android.content.Intent.EXTRA_TEXT, text)
                                        }
                                        ctx.startActivity(android.content.Intent.createChooser(intent, "分享"))
                                        menuOpen = false
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 用户消息长按菜单：原版是气泡左侧的浮层（卡宽 122dp、4 行 × 48dp、16dp 圆角），
 * 不是 M3 默认的右下 DropdownMenu。
 */
private class UserMenuPositionProvider(
    private val gapPx: Int,
    private val topOffsetPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        // M171：官方用户消息菜单靠右（菜单右缘距屏右 35px ≈ 12.7dp），不是左对齐
        val rightMargin = (35f / (11f / 12f)).toInt()
        val x = (windowSize.width - popupContentSize.width - rightMargin)
            .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val maxY = (windowSize.height - popupContentSize.height).coerceAtLeast(0)
        val y = (anchorBounds.top + topOffsetPx).coerceIn(0, maxY)
        return IntOffset(x, y)
    }
}

@Composable
private fun UserMenuRow(icon: Int, label: String, onClick: () -> Unit) {
    val colors = LocalDsColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(DsSize.userMenuRowHeight)
            .clickable(onClick = onClick)
            .padding(start = DsSize.userMenuStartPadding, end = DsSize.userMenuEndPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(DsSize.userMenuIcon),
            colorFilter = ColorFilter.tint(colors.textPrimary),
        )
        Spacer(Modifier.width(DsSize.userMenuIconGap))
        Text(
            text = label,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            letterSpacing = 0.sp,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            modifier = Modifier.heightIn(min = 24.dp),
        )
    }
}

@Composable
private fun AssistantMessage(
    message: ChatMessage,
    isLast: Boolean,
    onRegenerate: () -> Unit,
    onCopy: () -> Unit,
    onReadAloud: (String) -> Unit,
    speaking: Boolean,
    speechPlaying: Boolean = false,
    onStopSpeak: () -> Unit,
    shareMode: Boolean = false,
    onShare: () -> Unit = {},
    onSwitchVersion: (Long, Int) -> Unit = { _, _ -> },
    /** M505：继续生成 */
    onContinue: () -> Unit = {},
    canContinue: Boolean = false,
    /** M441：编辑回答（存成新版本） */
    /* M458：等待态三选一（Dots / ReadingFiles / ParsingImages），由这一轮用户消息的附件决定 */
    waitStatus: MessageStatus = MessageStatus.Dots,
    onEditAnswer: () -> Unit = {},
    /** M462：外部点击取消整段选中 */
    dismissTick: Int = 0,
    onDismissSelection: () -> Unit = {},
    /** M536：用量面板里的上下文压缩状态与入口 */
    compaction: UsageCompaction = UsageCompaction(),
    onCompactNow: () -> Unit = {},
    onShowCompactionSummary: () -> Unit = {},
    /** M622：正在生成的文本（局部 state）—— 只有流式气泡读它，避免整页失效。 */
    streamingText: () -> String = { "" },
) {
    val colors = LocalDsColors.current
    val density = LocalDensity.current
    val context = LocalContext.current
    // M424：来源登记表 —— 全条回复按 URL 首次出现编号（先搜索结果、后打开的页面，再补角标里出现过的），
    // 角标数字与「来源」列表第几行是同一套编号
    val sources = remember(message.fragments, message.citations) { buildSourceRegistry(message) }
    var showSources by remember(message.messageId) { mutableStateOf(false) }
    // M424：官方标题是状态机：正在思考 → 正在搜索 → 正在浏览网页；中途停止显示「已停止」
    val liveStatusTitle = run {
        val streamingNow = message.status == "WIP"
        val answered = message.fragments.any { it is ResponseFragment && it.content.isNotEmpty() }
        when {
            !streamingNow && !answered -> "已停止"
            streamingNow && !answered -> when (val tail = message.fragments.lastOrNull()) {
                is ToolSearchFragment -> if (tail.status == "WIP") "正在搜索" else null
                is ToolOpenFragment -> if (tail.status == "WIP") "正在浏览网页" else null
                else -> null
            }
            else -> null
        }
    }
    var menuOpen by remember { mutableStateOf(false) }
    // M509：用量明细弹层（参考版：Footer 上的⛁按钮 → BottomSheet）
    var showUsage by remember(message.messageId) { mutableStateOf(false) }
    var selectable by remember { mutableStateOf(false) }
    var boxOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    // M437：官方双击选中的是**整段**（不是词），选中后浮出 复制 / 全选 / 分享
    var selectedBlock by remember { mutableStateOf<String?>(null) }
    var selectedBlockTop by remember { mutableStateOf(0f) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val onDoubleTapBlock: (String, Float) -> Unit = { text, topInRoot ->
        selectedBlock = text
        selectedBlockTop = topInRoot - boxOriginInRoot.y
    }
    // M462：列表里任何一次点击都会让 dismissTick +1 → 取消整段选中（官方：点别的地方就取消）
    LaunchedEffect(dismissTick) {
        if (dismissTick > 0 && selectedBlock != null) selectedBlock = null
    }
    // M436：双击选词 —— 先切到选择态，再给这个位置补一次「合成长按」，让 Compose 选中那个词
    var pendingSelectAt by remember { mutableStateOf<Offset?>(null) }
    // 合成事件期间要屏蔽我们自己的「单击退出选择态」，否则合成 UP 会被当成单击，刚建立的选区立刻被清掉
    var syntheticSelectActive by remember { mutableStateOf(false) }
    val view = LocalView.current
    // 官方选中高亮是浅蓝（主题色），不是深色块；这里显式给 SelectionContainer 一套颜色
    val selectionColors = TextSelectionColors(
        handleColor = colors.brandPrimary,
        backgroundColor = colors.brandPrimary.copy(alpha = 0.24f),
    )
    LaunchedEffect(pendingSelectAt) {
        val p = pendingSelectAt ?: return@LaunchedEffect
        // 等 SelectionContainer 真的挂上再发事件：太快会打给 combinedClickable，反而弹出长按菜单
        delay(600L)
        val pos = boxOriginInRoot + p
        val downTime = android.os.SystemClock.uptimeMillis()
        // 用 PointerProperties 构造，才能带上 toolType=FINGER / source=TOUCHSCREEN；
        // 直接 obtain(x,y) 造出来的事件 toolType 是 UNKNOWN，Compose 会当非触摸事件丢掉
        fun ev(action: Int, time: Long): android.view.MotionEvent {
            val props = android.view.MotionEvent.PointerProperties().apply {
                id = 0
                toolType = android.view.MotionEvent.TOOL_TYPE_FINGER
            }
            val coords = android.view.MotionEvent.PointerCoords().apply {
                x = pos.x
                y = pos.y
                pressure = 1f
                size = 1f
            }
            return android.view.MotionEvent.obtain(
                downTime, time, action, 1,
                arrayOf(props), arrayOf(coords),
                0, 0, 1f, 1f, 0, 0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN, 0,
            )
        }
        syntheticSelectActive = true
        view.dispatchTouchEvent(ev(android.view.MotionEvent.ACTION_DOWN, downTime))
        delay(700L) // 超过长按阈值，SelectionContainer 会选中该词并弹出工具条
        view.dispatchTouchEvent(ev(android.view.MotionEvent.ACTION_UP, android.os.SystemClock.uptimeMillis()))
        delay(120L)
        syntheticSelectActive = false
        pendingSelectAt = null
    }
    var liked by remember(message.messageId) { mutableStateOf(false) }
    var disliked by remember(message.messageId) { mutableStateOf(false) }
    // M170：官方菜单与长按点间距 82px≈30dp
    val menuOffsetPx = with(density) { 56.dp.roundToPx() }
    // M170：官方菜单在长按点下方 gap 处，放不下则翻到上方
    var pressLocalY by remember { mutableStateOf(0f) }
    var pressLocalX by remember { mutableStateOf(0f) }

    Box {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DsSize.messageColumnExtraInset)
                .padding(vertical = DsSize.messageRowPaddingV),
        ) {
            val body: @Composable () -> Unit = {
                val thinkFragment = message.fragments.filterIsInstance<ThinkFragment>().firstOrNull()
                val searchFragments = message.fragments.filterIsInstance<ToolSearchFragment>()
                val openFragments = message.fragments.filterIsInstance<ToolOpenFragment>()
                val answerText = message.fragments.filterIsInstance<ResponseFragment>()
                    .joinToString("") { it.content }
                val hasAnswer = answerText.isNotEmpty()
                val hasThink = thinkFragment != null
                // M425：官方把「搜索到 N 个网页 / 已浏览 N 个页面」折进思考区（收起时看不到），
                // 只有快速模式（没有思考片段）才把它们直接摆在正文前面。
                val toolRows: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
                    searchFragments.forEach { SearchCard(it) }
                    if (openFragments.isNotEmpty()) OpenGroup(openFragments)
                }
                if (thinkFragment != null) {
                    ThinkBlock(
                        think = thinkFragment,
                        streaming = message.status == "WIP",
                        answerStarted = hasAnswer,
                        liveTitle = liveStatusTitle,
                        tools = toolRows,
                    )
                } else {
                    toolRows()
                }
                if (hasAnswer) {
                    // M424：官方把引用角标挂在段落末尾，编号与「来源」列表同一套
                    MarkdownWithCitations(
                        text = answerText,
                        // M621：生成中（WIP）先按纯文本画，避免每 120ms 重新解析整段 Markdown（27ms/帧的主因）
                        plain = message.status == "WIP",
                        citations = message.citations,
                        sources = sources,
                        onOpen = { openInApp(context, it) },
                        selectedBlock = selectedBlock,
                        onDoubleTapBlock = onDoubleTapBlock,
                        onTap = onDismissSelection,
                    )
                }
                // M423：官方在回答末尾有一个「N 个网页」来源胶囊（带站点图标），点开是来源列表
                if (sources.isNotEmpty() && message.status != "WIP") {
                    Spacer(Modifier.height(12.dp))
                    SourcesPill(sources) { showSources = true }
                }
                if (showSources) {
                    SourceListSheet(
                        sources = sources,
                        onDismiss = { showSources = false },
                        onOpen = { url ->
                            showSources = false
                            openInApp(context, url)
                        },
                    )
                }
                // M455：官方把等待态放在内容区最上方。带图时**总是**显示「正在分析图片」
                // （即使开了深度思考，也压在上面）；纯文字且没思考片段时才用三点。
                // M458：带文档时同理显示「正在阅读」—— 文件/图片都压过思考块（官方状态是独立枚举，
                // 与 ThinkBlock 并行渲染）。
                // 正文已经在流式输出时，末尾再给一个三点：用户在生成过程中始终能看到「AI 还在写」。
                if (hasAnswer && message.status == "WIP") {
                    MessageStatusIndicator(MessageStatus.Dots)
                }
                if (!hasAnswer && message.status == "WIP") {
                    when {
                        waitStatus != MessageStatus.Dots -> MessageStatusIndicator(waitStatus)
                        !hasThink -> MessageStatusIndicator(MessageStatus.Dots)
                        // hasThink && 非图片：ThinkBlock 自己在显示「正在思考」，这里不重复
                    }
                }
            }
            // 官方：长按 AI 消息弹 8 项菜单（复制/选择文本/重新生成/喜欢/不喜欢/朗读/分享/举报）
            // M436：改用 detectTapGestures 一个手势器同时判 单击 / 双击 / 长按，
            // 否则 combinedClickable 与双击检测会互相抢事件（双击会被当成单击，selectable 又被置回 false）。
            Box(
                modifier = Modifier
                    // 只记录按下位置，供菜单定位使用
                    .onGloballyPositioned { boxOriginInRoot = it.positionInRoot() }
                    .pointerInput(selectable, shareMode) {
                        detectTapGestures(
                            onPress = { offset ->
                                pressLocalX = offset.x
                                pressLocalY = offset.y
                                tryAwaitRelease()
                            },
                            onTap = {
                                // 点一下：退出选择态 / 取消整段选中（M462：同时通知列表，别的消息的选中也清掉）
                                if (selectable) selectable = false
                                if (selectedBlock != null) {
                                    selectedBlock = null
                                    onDismissSelection()
                                }
                            },
                            onDoubleTap = {
                                // M437：段落级双击由每一段自己处理（ProseLines），这里不做事
                            },
                            onLongPress = { offset ->
                                if (!selectable && !shareMode) {
                                    pressLocalX = offset.x
                                    pressLocalY = offset.y
                                    menuOpen = true
                                }
                            },
                        )
                    },
            ) {
                // 关键：body() 会依次产出 ThinkBlock / MarkdownText 等多个兄弟节点，
                // 直接放进 Box 会互相叠在一起（Box 是堆叠布局）→ 必须用 Column 垂直排列。
                if (selectable) {
                    // M436：官方选中是浅蓝高亮 + 蓝色把手；默认颜色取主题 primary，深色下看起来就是黑块
                    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                        SelectionContainer { Column { body() } }
                    }
                } else {
                    Column { body() }
                }
                // M437：双击选中整段后浮出「复制 / 全选 / 分享」（位置贴近选中段上方）
                selectedBlock?.let { block ->
                    BlockSelectionBar(
                        topPx = selectedBlockTop,
                        onCopy = {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(block))
                            selectedBlock = null
                        },
                        onSelectAll = {
                            val all = message.fragments
                                .filterIsInstance<ResponseFragment>()
                                .joinToString("") { it.content }
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(all.trim()))
                            selectedBlock = null
                        },
                        onShare = {
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, block)
                            }
                            context.startActivity(
                                android.content.Intent.createChooser(send, "分享").addFlags(
                                    android.content.Intent.FLAG_ACTIVITY_NEW_TASK,
                                ),
                            )
                            selectedBlock = null
                        },
                    )
                }
            }

            // 官方实测（re/orig_session.xml）：只有**最后一条**助手消息下面有动作行
            // （复制/喜欢/不喜欢/朗读/分享 + 靠右的重新生成），历史消息没有动作行，靠长按菜单操作。
            // M505：被停止/被截断的回答状态是 INCOMPLETE，动作行同样要显示（官方也一样），
            //       否则「继续生成」按钮会跟着一起消失。
            if ((message.isFinished || message.status == "INCOMPLETE") && isLast && !shareMode) {
                Spacer(Modifier.height(8.dp))
                ActionRow(
                    message = message,
                    isLast = isLast,
                    speaking = speaking,
                    speechPlaying = speechPlaying,
                    liked = liked,
                    disliked = disliked,
                    // M441：动作行的点赞/点踩换成「编辑回答」（铅笔）
                    onEditAnswer = onEditAnswer,
                    onCopy = onCopy,
                    onRegenerate = onRegenerate,
                    onReadAloud = onReadAloud,
                    onStopSpeak = onStopSpeak,
                    onShare = onShare,
                    onSwitchVersion = onSwitchVersion,
                    // M509：有用量明细时才显示入口按钮
                    onShowUsage = { showUsage = true },
                    showUsage = message.usageBreakdown != null,
                )
            }

            // M505：官方「继续生成」—— 最后一条回答且"被截断/被停止"时，动作行下方再给一个描边小按钮
            // （公开说明 `AssistantMessage.tsx`：`isLast && canContinueReply(message)` 时渲染 outlined Button）
            if (isLast && canContinue && !shareMode) {
                Spacer(Modifier.height(10.dp))
                ContinueButton(onClick = onContinue)
            }

            // M509：用量明细弹层（参考版 的 MessageUsageBreakdownSheet）
            val breakdown = message.usageBreakdown
            if (showUsage && breakdown != null) {
                UsageSheetContent(
                    breakdown = breakdown,
                    onDismiss = { showUsage = false },
                    // M536：上下文压缩入口收进这个面板（原来那条永久横条已去掉）
                    compaction = compaction,
                    onCompactNow = onCompactNow,
                    onShowSummary = {
                        showUsage = false
                        onShowCompactionSummary()
                    },
                )
            }

        }

        if (menuOpen) {
            Popup(
                // M428：完全照官方 z4b.java（ContextMenu 的 PopupPositionProvider）：
                //   锚点 = 长按点（零尺寸矩形）；anchorBottom - menuHeight >= 180px 就往上弹，否则贴长按点往下；
                //   LTR 下菜单**右边缘对齐长按点**（不是居中）；两轴都 coerceIn 到窗口内。
                popupPositionProvider = remember(pressLocalX, pressLocalY) {
                    object : PopupPositionProvider {
                        override fun calculatePosition(
                            anchorBounds: IntRect,
                            windowSize: IntSize,
                            layoutDirection: LayoutDirection,
                            popupContentSize: IntSize,
                        ): IntOffset {
                            val ax = anchorBounds.left + pressLocalX.toInt()
                            val ay = anchorBounds.top + pressLocalY.toInt()
                            val menuW = popupContentSize.width
                            val menuH = popupContentSize.height
                            val above = ay - menuH >= 180
                            val desiredY = if (above) ay - menuH else ay
                            val desiredX = if (layoutDirection == LayoutDirection.Ltr) ax - menuW else ax
                            val maxX = (windowSize.width - menuW).coerceAtLeast(0)
                            val maxY = (windowSize.height - menuH).coerceAtLeast(0)
                            val x = desiredX.coerceIn(0, maxX)
                            var y = desiredY.coerceIn(0, maxY)
                            // 官方兜底：本想往下弹但下方放不下、且上方也盖不住锚点 → 往上顶
                            if (!above && ay + menuH > windowSize.height && ay - menuH < y) {
                                y = (ay - menuH).coerceIn(0, maxY)
                            }
                            return IntOffset(x, y)
                        }
                    }
                },
                onDismissRequest = { menuOpen = false },
                properties = androidx.compose.ui.window.PopupProperties(focusable = true),
            ) {
                CompositionLocalProvider(LocalDensity provides density) {
                    // M428：
                    //   缩放 0.8→1.0 用 spring(dampingRatio=0.75, stiffness=3000)（首次出现有轻微回弹）
                    //   透明度 0.0→1.0 用 spring(dampingRatio=1.0, stiffness=10000)
                    // 注意：官方菜单**没有 tween**，tween 只在 TTS 指示器（800ms/1600ms Linear）。
                    var menuShown by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { menuShown = true }
                    val menuScale by animateFloatAsState(
                        targetValue = if (menuShown) 1f else 0.8f,
                        animationSpec = spring(dampingRatio = 0.75f, stiffness = 3000f),
                        label = "menuScale",
                    )
                    val menuAlpha by animateFloatAsState(
                        targetValue = if (menuShown) 1f else 0f,
                        animationSpec = spring(dampingRatio = 1f, stiffness = 10000f),
                        label = "menuAlpha",
                    )
                    // M429：官方菜单的阴影只有 60% 透明度、半径 14，几乎看不出来；
                    // 原来 8dp elevation 会糊一圈灰晕，这里按"视觉无阴影"处理，只留官方同样有的细边框。
                    Surface(
                        shape = RoundedCornerShape(DsSize.userMenuRadius),
                        color = colors.menuBg,
                        shadowElevation = 0.dp,
                        border = androidx.compose.foundation.BorderStroke(0.5.dp, colors.hairline),
                        // 官方 AppContextMenuDefaults：菜单项最小宽 208dp
                        modifier = Modifier
                            .width(DsSize.userMenuWidth)
                            .graphicsLayer {
                                alpha = menuAlpha
                                scaleX = menuScale
                                scaleY = menuScale
                            },
                    ) {
                        Column {
                            UserMenuRow(R.drawable.ic_copy_outline, "复制") {
                                menuOpen = false
                                onCopy()
                            }
                            HorizontalDivider(color = colors.hairline, thickness = 0.4.dp)
                            UserMenuRow(R.drawable.ic_select_outline, "选择文本") {
                                menuOpen = false
                                selectable = true
                            }
                            HorizontalDivider(color = colors.hairline, thickness = 0.4.dp)
                            // M441：官方菜单里的「喜欢/不喜欢」换成「编辑回答」，并去掉「举报」
                            UserMenuRow(R.drawable.ic_edit_outline_20, "编辑回答") {
                                menuOpen = false
                                onEditAnswer()
                            }
                            HorizontalDivider(color = colors.hairline, thickness = 0.4.dp)
                            UserMenuRow(R.drawable.ic_regenerate_web_24, "重新生成") {
                                menuOpen = false
                                onRegenerate()
                            }
                            HorizontalDivider(color = colors.hairline, thickness = 0.4.dp)
                            UserMenuRow(R.drawable.ic_play_media_outline_20, "朗读") {
                                menuOpen = false
                                onReadAloud(message.answerText)
                            }
                            HorizontalDivider(color = colors.hairline, thickness = 0.4.dp)
                            UserMenuRow(R.drawable.ic_share_outline_20, "分享") {
                                menuOpen = false
                                onShare()
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * M505：「继续生成」按钮。
 *
 * 官方 公开说明（`AssistantMessage.tsx`）用的是 `Button variant="outlined" size="s"`：
 * 描边、小号、圆角，文字 `t('continueGenerating')` = 「继续生成」。
 */
@Composable
private fun ContinueButton(onClick: () -> Unit) {
    val colors = LocalDsColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(0.5.dp, colors.pillBorder),
        modifier = Modifier.height(32.dp),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "继续生成", fontSize = 14.sp, color = colors.textPrimary)
        }
    }
}

@Composable
private fun ActionRow(
    message: ChatMessage,
    isLast: Boolean,
    speaking: Boolean,
    speechPlaying: Boolean,
    liked: Boolean,
    disliked: Boolean,
    onEditAnswer: () -> Unit,
    onCopy: () -> Unit,
    onRegenerate: () -> Unit,
    onReadAloud: (String) -> Unit,
    onStopSpeak: () -> Unit,
    onShare: () -> Unit,
    onSwitchVersion: (Long, Int) -> Unit = { _, _ -> },
    /** M509：打开「本轮消耗额度」明细弹层 */
    onShowUsage: () -> Unit = {},
    showUsage: Boolean = false,
) {
    val colors = LocalDsColors.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val answerText = message.answerText
    Row(
        verticalAlignment = Alignment.CenterVertically,
        // 原版动作栏首图标中心 99.5px；AI 列左 66px + 2.2dp → 72..127，中心 99.5
        modifier = Modifier.fillMaxWidth().padding(start = 2.0.dp),
    ) {
        // M427：多个版本时，官方在这条回答左下角显示 < 2/2 >
        if (message.versionCount > 1) {
            VersionSwitcher(
                count = message.versionCount,
                index = message.versionIndex,
                onSelect = { onSwitchVersion(message.messageId, it) },
            )
            Spacer(Modifier.width(DsSize.actionGap))
        }
        ActionIcon(R.drawable.ic_copy_outline, "复制", colors.textSecondary, onClick = onCopy)
        Spacer(Modifier.width(DsSize.actionGap))
        // M441：点赞/点踩 → 编辑回答（铅笔），编辑结果存成新版本
        ActionIcon(R.drawable.ic_edit_outline_20, "编辑", colors.textSecondary, onClick = onEditAnswer)
        Spacer(Modifier.width(DsSize.actionGap))
        if (speaking) {
            // M338：官方播放态是蓝色 Lottie 示波器（playing.json，24×24 / 1200ms 循环），不是静态停止图标
            SpeechBars(loading = !speechPlaying) { onStopSpeak() }
        } else {
            ActionIconLarge(
                // M343：官方用的是 `ic_play_media_outline_24` 画在 20dp（ + AssistantTtsButton.kt:85），
                // 不是 _20 变体；实测墨迹 47×45px（_20 版只有 45×45）。
                R.drawable.ic_play_media_outline_24,
                "朗读",
                colors.textSecondary,
            ) { onReadAloud(answerText) }
        }
        Spacer(Modifier.width(DsSize.actionGap))
        ActionIcon(R.drawable.ic_share_outline_20, "分享", colors.textSecondary, onClick = onShare)
        if (showUsage) {
            Spacer(Modifier.width(DsSize.actionGap))
            // M509：参考版 在 Footer 上加了「用量明细」入口（`ic_usage_outline_20`，我们复用 database 图标）
            ActionIcon(R.drawable.ic_usage_outline_20, "用量", colors.textSecondary, onClick = onShowUsage)
        }
        Spacer(Modifier.weight(1f))
        if (isLast) {
            // M180：官方「重新生成」墨迹 43×43px（clone web 版在 20dp 下 53px 偏大）→ 16dp
            ActionIcon(R.drawable.ic_regenerate_web_24, "重新生成", colors.textSecondary, size = 16.dp, onClick = onRegenerate)
        }
    }
}

@Composable
private fun VersionSwitcher(count: Int, index: Int, onSelect: (Int) -> Unit) {
    val colors = LocalDsColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        // M440：官方这一组比原来的大一圈（箭头 24dp、文字 15sp）
        Image(
            painter = painterResource(R.drawable.ic_chevron_left_outline_20),
            contentDescription = "上一个版本",
            modifier = Modifier
                .size(24.dp)
                .clickable(enabled = index > 0) { onSelect(index - 1) }
                .padding(2.dp),
            colorFilter = ColorFilter.tint(if (index > 0) colors.textSecondary else colors.hairline),
        )
        Text(
            text = "${index + 1} / $count",
            fontSize = 15.sp,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 5.dp),
        )
        Image(
            painter = painterResource(R.drawable.ic_chevron_right_outline_20),
            contentDescription = "下一个版本",
            modifier = Modifier
                .size(24.dp)
                .clickable(enabled = index < count - 1) { onSelect(index + 1) }
                .padding(2.dp),
            colorFilter = ColorFilter.tint(if (index < count - 1) colors.textSecondary else colors.hairline),
        )
    }
}

@Composable
private fun ActionIcon(
    drawable: Int,
    description: String,
    tint: Color,
    size: Dp = DsSize.actionIcon,
    onClick: () -> Unit,
) {
    Image(
        painter = painterResource(drawable),
        contentDescription = description,
        // 官方这些动作图标语义节点是 20dp（55px）且 clickable=false；
        // Modifier.clickable 会扩容到 48dp，所以用 pointerInput 响应点击
        modifier = Modifier
            .size(size)
            .pointerInput(Unit) { detectTapGestures { onClick() } },
        colorFilter = ColorFilter.tint(tint),
    )
}

/**
 * 「朗读 / 停止」比其它动作图标大：官方语义节点 111×132（约 40×48dp）且 `clickable=true`。
 * 用 pointerInput 控制实际尺寸、再用 semantics 的 onClick 让 dump 里 clickable 为 true（不扩容）。
 */
@Composable
private fun ActionIconLarge(
    drawable: Int,
    description: String,
    tint: Color,
    onClick: () -> Unit,
) {
    // 官方节点 111×132 且 clickable=true。M3 的最小触摸尺寸补偿无法在本版本关闭，
    // 用 pointerInput + semantics.onClick 可得到 clickable=true，但宽度仍是 48dp（132）；
    // 比官方宽 21px，记录为已知差异。
    Box(
        modifier = Modifier
            .size(width = DsSize.actionIcon, height = 48.dp)
            .pointerInput(Unit) { detectTapGestures { onClick() } }
            .semantics {
                contentDescription = description
                onClick { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(drawable),
            contentDescription = null,
            modifier = Modifier.size(DsSize.actionIcon),
            colorFilter = ColorFilter.tint(tint),
        )
    }
}

/**
 * M343：两种朗读指示动画都是 **Canvas 画的**（不是 Lottie），逐值对齐：
 * `AssistantTtsPlayingIndicator`，绘制体在 `pw.java` / ），不是 Lottie。
 * 逐值对齐：
 * - **加载中**（还没出声）：4 根等高 **2×4dp** 圆角条、间距 **2.5dp**、圆角 1dp，
 *   底色 **#D4D4D4**（`borderMuted`），黑色高亮 alpha = `exp(-d²·30)·0.4`（`d = phase − i/3`），
 *   **800ms** 线性循环 —— 视觉上是「等高条 + 深色高亮横移」；
 * - **播放中**：同几何，高度 `4dp + (sin(2π(phase + i·0.25))·6dp + 6dp) · k` → **4↔16dp**，
 *   颜色 **#426EFE**（`brand`），**1600ms** 循环；入场 k 0→1。
 * 实测包围盒：加载 **43×11px**、播放 **43×45px**。
 */
@Composable
private fun SpeechBars(loading: Boolean, onClick: () -> Unit) {
    if (loading) {
        LoadingBars(onClick)
    } else {
        PlayingBars(onClick)
    }
}

/** 加载中：四根等高灰条 + 深色高亮横移（官方 pw.java case 2）。 */
@Composable
private fun LoadingBars(onClick: () -> Unit) {
    val colors = LocalDsColors.current
    val transition = rememberInfiniteTransition(label = "loadingBars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "loadingBarsPhase",
    )
    Box(
        modifier = Modifier
            .size(width = DsSize.actionIcon, height = 48.dp)
            .pointerInput(Unit) { detectTapGestures { onClick() } }
            .semantics {
                contentDescription = "停止"
                onClick { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val barW = 2.dp.toPx()
            val gap = 2.5.dp.toPx()
            val barH = 4.dp.toPx()
            val radius = CornerRadius(1.dp.toPx())
            val left = (size.width - (barW * 4 + gap * 3)) / 2f
            val top = (size.height - barH) / 2f
            repeat(4) { i ->
                val x = left + i * (barW + gap)
                drawRoundRect(colors.borderMuted, Offset(x, top), Size(barW, barH), radius)
                val d = phase - i / 3f
                val a = (exp((-d * d * 30f).toDouble()).toFloat() * 0.4f).coerceIn(0f, 0.4f)
                if (a > 0.004f) {
                    drawRoundRect(
                        color = Color.Black,
                        topLeft = Offset(x, top),
                        size = Size(barW, barH),
                        cornerRadius = radius,
                        alpha = a,
                    )
                }
            }
        }
    }
}

/** 播放中：四根高度波动的蓝条（官方  case 1）。 */
@Composable
private fun PlayingBars(onClick: () -> Unit) {
    val colors = LocalDsColors.current
    val transition = rememberInfiniteTransition(label = "playingBars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "playingBarsPhase",
    )
    // 官方入场 k：0→1
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        grow.animateTo(1f, tween(durationMillis = 200, easing = FastOutSlowInEasing))
    }
    Box(
        modifier = Modifier
            .size(width = DsSize.actionIcon, height = 48.dp)
            .pointerInput(Unit) { detectTapGestures { onClick() } }
            .semantics {
                contentDescription = "停止"
                onClick { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val barW = 2.dp.toPx()
            val gap = 2.5.dp.toPx()
            val minH = 4.dp.toPx()
            val amp = 6.dp.toPx()   // (16dp − 4dp) / 2
            val left = (size.width - (barW * 4 + gap * 3)) / 2f
            val centerY = size.height / 2f
            repeat(4) { i ->
                val s = sin(2.0 * PI * (phase + i * 0.25f)).toFloat()
                val h = minH + (s * amp + amp) * grow.value
                drawRoundRect(
                    color = colors.brand,
                    topLeft = Offset(left + i * (barW + gap), centerY - h / 2f),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f),
                )
            }
        }
    }
}

@Composable
private fun ThinkBlock(
    think: ThinkFragment,
    streaming: Boolean,
    answerStarted: Boolean,
    liveTitle: String? = null,
    // M425：官方把「搜索到 N 个网页 / 已浏览 N 个页面」这些工具步骤也折在思考区里
    tools: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {},
) {
    val colors = LocalDsColors.current
    val type = LocalDsType.current
    // 官方行为：
    //   思考中 → 标题「正在思考」、内容自动展开并流式追加、不显示 chevron、不可折叠
    //   正文开始 → 自动收起为「已思考（用时 N 秒）」+ chevron（≈110ms 过渡，10x 实测）
    val thinkingNow = streaming && !answerStarted
    var expanded by remember { mutableStateOf(thinkingNow) }
    LaunchedEffect(thinkingNow) { expanded = thinkingNow }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(110),
        label = "thinkChevron",
    )
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Row(
            modifier = Modifier.clickable(enabled = !thinkingNow) { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = liveTitle ?: if (thinkingNow) "正在思考" else buildString {
                    append("已思考")
                    think.elapsedSecs?.let { append("（用时 ${"%.0f".format(it)} 秒）") }
                },
                style = type.thinkTitle,
                color = colors.thinkTitle,
                modifier = Modifier.heightIn(min = 26.dp),
            )
            if (!thinkingNow) {
                Spacer(Modifier.width(4.dp))
                Image(
                    painter = painterResource(R.drawable.ic_chevron_right_outline_20),
                    contentDescription = if (expanded) "折叠" else "展开",
                    modifier = Modifier
                        .size(DsSize.thinkChevron)
                        .rotate(chevronRotation),
                    colorFilter = ColorFilter.tint(colors.thinkTitle),
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = tween(110), expandFrom = Alignment.Top) +
                fadeIn(animationSpec = tween(110)),
            exit = shrinkVertically(animationSpec = tween(110), shrinkTowards = Alignment.Top) +
                fadeOut(animationSpec = tween(110)),
        ) {
            // 官方：
            //   竖条 1dp #E5E5E5（x≈31.8dp）；圆点 6dp #A2A4A6，与竖条同轴；
            //   正文 #7D7F85、15/24，左缘 x=132px（距竖条 16.2dp），内容是 markdown（内部代码块无头部）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(start = 7.dp, top = 11.dp, bottom = 6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        // M122：官方竖条从小球**下方**开始（dot 底 + ≈9dp 间隙），不要穿过小球
                        // 官方实测：文本顶 747、小球 770–786、竖条 811 起（= 文本顶 +23.3dp）
                        .padding(top = 23.dp)
                        .background(colors.thinkBar),
                )
                Box(
                    modifier = Modifier
                        .offset(x = (-3).dp)
                        .padding(top = 9.dp)
                        .size(6.dp)
                        .background(colors.thinkDot, CircleShape),
                )
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    Column {
                        MarkdownText(
                            text = think.content.trim(),
                            bodyColor = colors.thinkTitle,
                            fontSize = 15.sp,
                            lineHeight = 24.sp,
                            showCodeHeader = false,
                        )
                        // M425：官方把「搜索到 N 个网页 / 已浏览 N 个页面」折在思考区里
                        tools()
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchCard(fragment: ToolSearchFragment) {
    val colors = LocalDsColors.current
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    val results = fragment.results
    val count = results.size
    // M495：文案按官方 strings.xml 分档 —— 普通智能搜索是「已阅读 N 个网页」(message_search_result)，
    // 边想边搜/深度搜索是「已搜索到 N 个网页」(merge_tool_search_result)；失败「未搜索到合适的内容」
    val deep = fragment.kind == "deep_search" || fragment.kind == "deep_image_search"
    val title = when {
        fragment.status == "WIP" -> fragment.queries.firstOrNull()?.let { "搜索 $it" } ?: "正在搜索"
        count > 0 -> if (deep) "已搜索到 $count 个网页" else "已阅读 $count 个网页"
        else -> fragment.content ?: "未搜索到合适的内容"
    }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = count > 0) { expanded = !expanded }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_search_web),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(colors.textSecondary),
            )
            Spacer(Modifier.width(6.dp))
            Text(title, fontSize = 15.sp, color = colors.textSecondary)
            if (count > 0) {
                Spacer(Modifier.width(8.dp))
                FaviconStrip(results.take(4).map { it.siteIcon })
                Spacer(Modifier.width(4.dp))
                Image(
                    painter = painterResource(
                        if (expanded) R.drawable.ic_chevron_up_fill else R.drawable.ic_chevron_down_outline_20,
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    colorFilter = ColorFilter.tint(colors.textSecondary),
                )
            }
        }
        if (expanded) {
            results.forEach { result ->
                SearchResultCard(result, onClick = { openInApp(context, result.url) })
            }
        }
    }
}

/** 展开后的一条搜索结果：favicon + 标题 + 站点，整行可点 → 打开浏览器。 */
@Composable
private fun SearchResultCard(result: SearchResult, onClick: () -> Unit) {
    val colors = LocalDsColors.current
    Surface(
        color = colors.tableBg,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clickable(onClick = onClick),
    ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
            Favicon(result.siteIcon, 16.dp)
            Spacer(Modifier.width(8.dp))
            Column {
                Text(result.title ?: result.url, fontSize = 15.sp, maxLines = 2, color = colors.textBody)
                Text(
                    result.siteName ?: hostOf(result.url),
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 官方把「已浏览 N 个页面」合并成一行（带 favicon），点开才列出链接。 */
@Composable
private fun OpenGroup(opens: List<ToolOpenFragment>) {
    val colors = LocalDsColors.current
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    val links = opens.mapNotNull { it.result }.filter { it.url.isNotBlank() }
    if (links.isEmpty()) return
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_search_web),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(colors.textSecondary),
            )
            Spacer(Modifier.width(6.dp))
            Text("已浏览 ${links.size} 个页面", fontSize = 15.sp, color = colors.textSecondary)
            Spacer(Modifier.width(8.dp))
            FaviconStrip(links.take(4).map { it.siteIcon })
            Spacer(Modifier.width(4.dp))
            Image(
                painter = painterResource(
                    if (expanded) R.drawable.ic_chevron_up_fill else R.drawable.ic_chevron_down_outline_20,
                ),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                colorFilter = ColorFilter.tint(colors.textSecondary),
            )
        }
        if (expanded) {
            links.forEach { link ->
                SearchResultCard(link, onClick = { openInApp(context, link.url) })
            }
        }
    }
}

/**
 * M426：站点图标叠放 —— 照 `公开说明` 的 SiteLogo.module.css：
 * 16px 圆形、相邻 -4px 叠压、外面 1px 底色描边把图标隔开（描边在图标外，不缩小图标）。
 */
@Composable
private fun FaviconStrip(icons: List<String?>, size: Dp = 16.dp) {
    if (icons.isEmpty()) return
    val colors = LocalDsColors.current
    val step = size - 4.dp          // 官方 margin-left: -4px
    val slot = size + 1.dp          // 外圈 1px 描边
    Box(modifier = Modifier.width(slot + step * (icons.size - 1)).height(slot)) {
        icons.forEachIndexed { index, icon ->
            Box(
                modifier = Modifier
                    .offset(x = step * index)
                    .size(slot)
                    .background(colors.surface, CircleShape)
                    .padding(1.dp),
            ) {
                Favicon(icon, size, fallback = false)
            }
        }
    }
}

@Composable
private fun Favicon(iconUrl: String?, size: Dp, fallback: Boolean = true) {
    val colors = LocalDsColors.current
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, iconUrl) {
        value = iconUrl?.takeIf { it.isNotBlank() }?.let { withContext(Dispatchers.IO) { SiteIconCache.load(it) } }
    }
    val bmp = bitmap
    when {
        bmp != null -> Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.size(size).clip(CircleShape),
        )
        // 官方 SiteLogo 的兜底：没有图标/加载失败时显示一个链接图标
        fallback -> Box(
            modifier = Modifier.size(size).background(colors.tableBg, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_link_outline_20),
                contentDescription = null,
                modifier = Modifier.size(size * 0.7f),
                colorFilter = ColorFilter.tint(colors.textSecondary),
            )
        }
    }
}

/** 站点图标来自 `cdn.deepseek.com/site-icons/<domain>`，内存 LRU 缓存，失败就留空。 */
private object SiteIconCache {
    private val client = okhttp3.OkHttpClient()
    private val mem = object : LinkedHashMap<String, android.graphics.Bitmap?>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, android.graphics.Bitmap?>?): Boolean = size > 64
    }

    fun load(url: String): android.graphics.Bitmap? {
        synchronized(mem) { if (mem.containsKey(url)) return mem[url] }
        val bitmap = runCatching {
            val request = okhttp3.Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                val bytes = response.body?.bytes() ?: return@use null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        }.getOrNull()
        synchronized(mem) { mem[url] = bitmap }
        return bitmap
    }
}

/** M423：官方是**应用内 WebView** 打开（顶栏 ✕/标题/分享，点分享才跳系统浏览器），不是直接跳浏览器。 */
private fun openInApp(context: android.content.Context, url: String?) {
    if (url.isNullOrBlank()) return
    // M681：只放行 http/https —— 正文引用、搜索结果、导入归档里的 URL 都不可信
    if (!com.deepseek.android.util.Urls.isWebUrl(url)) {
        com.deepseek.android.ui.components.DsToast.show("这个链接不是网页地址，已阻止打开")
        return
    }
    runCatching {
        context.startActivity(com.deepseek.android.ui.settings.HelpActivity.linkIntent(context, url))
    }
}

/** 回答末尾的「N 个网页」来源胶囊（官方：左侧 3 个站点图标 + 文字，点开是来源列表）。 */
@Composable
private fun SourcesPill(sources: List<SearchResult>, onClick: () -> Unit) {
    val colors = LocalDsColors.current
    val icons = sources.take(4).map { it.siteIcon }
    Surface(
        color = colors.tableBg,
        shape = RoundedCornerShape(percent = 50),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FaviconStrip(icons)
            if (icons.isNotEmpty()) Spacer(Modifier.width(8.dp))
            Text("${sources.size} 个网页", fontSize = 14.sp, color = colors.textSecondary)
        }
    }
}

/** 点来源胶囊弹的列表：每条 = favicon + 标题 + 站点，点一下进应用内浏览。 */
@Composable
private fun SourceListSheet(
    sources: List<SearchResult>,
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val colors = LocalDsColors.current
    DsModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = "来源",
            fontSize = 17.sp,
            color = colors.textPrimary,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            sources.forEach { result ->
                SearchResultCard(result, onClick = { onOpen(result.url) })
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * M424：来源登记表 —— 按 URL 首次出现排序（先搜索结果、后打开页面、再补角标里出现但前两者没有的），
 * 下标 + 1 就是官方那套引用编号。角标和「来源」列表共用这一份。
 */
private fun buildSourceRegistry(message: ChatMessage): List<SearchResult> {
    val out = mutableListOf<SearchResult>()
    val seen = HashSet<String>()
    fun add(result: SearchResult) {
        if (result.url.isBlank()) return
        if (seen.add(result.url)) out += result
    }
    message.fragments.filterIsInstance<ToolSearchFragment>().forEach { search -> search.results.forEach(::add) }
    message.fragments.filterIsInstance<ToolOpenFragment>().forEach { open -> open.result?.let(::add) }
    message.citations.forEach { citation ->
        add(
            SearchResult(
                url = citation.url,
                title = citation.title,
                snippet = null,
                siteName = null,
                siteIcon = null,
                publishedAt = null,
            ),
        )
    }
    return out
}

/**
 * 角标按段落归组：官方服务端在「挂了引用的文本块」之后另起新块，所以引用位置就是块尾。
 * 我们用 url_citation 的 endIndex 找到所在段落（下一个空行）的末尾，把角标挂在那一行下面。
 */
internal fun citationGroups(text: String, citations: List<Citation>): List<Pair<Int, List<Citation>>> {
    if (citations.isEmpty() || text.isEmpty()) return emptyList()
    val groups = LinkedHashMap<Int, MutableList<Citation>>()
    for (citation in citations) {
        val at = (citation.endIndex ?: citation.startIndex ?: 0).coerceIn(0, text.length)
        val nextBreak = text.indexOf("\n\n", at)
        val paraEnd = if (nextBreak < 0) text.length else nextBreak
        groups.getOrPut(paraEnd) { mutableListOf() } += citation
    }
    return groups.entries.sortedBy { it.key }.map { it.key to it.value.toList() }
}

/** 正文 + 段尾角标。没有引用时就是普通 Markdown，行为完全不变。 */
@Composable
private fun MarkdownWithCitations(
    text: String,
    /** true = 只画纯文本（流式期间用），false = 正常 Markdown。 */
    plain: Boolean = false,
    citations: List<Citation>,
    sources: List<SearchResult>,
    onOpen: (String) -> Unit,
    selectedBlock: String? = null,
    onDoubleTapBlock: (String, Float) -> Unit = { _, _ -> },
    /** M462：单击正文 = 取消整段选中 */
    onTap: () -> Unit = {},
) {
    if (plain) {
        androidx.compose.material3.Text(
            text = text,
            fontSize = 15.sp,
            lineHeight = 24.sp,
            color = LocalDsColors.current.textPrimary,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    if (citations.isEmpty()) {
        MarkdownText(
            text,
            selectedBlock = selectedBlock,
            onDoubleTapBlock = onDoubleTapBlock,
            onTap = onTap,
        )
        return
    }
    val groups = remember(text, citations) { citationGroups(text, citations) }
    Column(modifier = Modifier.fillMaxWidth()) {
        var cursor = 0
        groups.forEach { (rawEnd, groupCitations) ->
            val end = rawEnd.coerceIn(cursor, text.length)
            // 段间空行已经由「拆成多个 MarkdownText」表达，再留着会多出一整段空白
            val chunk = text.substring(cursor, end).trimStart('\n')
            // M425：角标是行内内容，贴着这一段最后一行文字，不另起一行
            val chips = groupCitations.distinctBy { it.url }.mapNotNull { citation ->
                val number = sources.indexOfFirst { it.url == citation.url } + 1
                if (number > 0) CitationChip(number = number, url = citation.url) else null
            }
            if (chunk.isNotBlank()) MarkdownText(
                chunk,
                chips = chips,
                onChipClick = onOpen,
                selectedBlock = selectedBlock,
                onDoubleTapBlock = onDoubleTapBlock,
                onTap = onTap,
            )
            cursor = end
        }
        if (cursor < text.length) {
            MarkdownText(
                text.substring(cursor).trimStart('\n'),
                selectedBlock = selectedBlock,
                onDoubleTapBlock = onDoubleTapBlock,
                onTap = onTap,
            )
        }
    }
}

/**
 * M437：官方双击选中整段后浮出的三个按钮（复制 / 全选 / 分享），图标在上、文案在下。
 * 位置按选中段在消息里的 y 坐标往上贴，靠近顶部时贴住顶部。
 */
@Composable
private fun BlockSelectionBar(
    topPx: Float,
    onCopy: () -> Unit,
    onSelectAll: () -> Unit,
    onShare: () -> Unit,
) {
    val colors = LocalDsColors.current
    val density = LocalDensity.current
    val barHeightPx = with(density) { 56.dp.toPx() }
    val y = (topPx - barHeightPx - with(density) { 8.dp.toPx() }).coerceAtLeast(0f)
    androidx.compose.material3.Surface(
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 0.dp,
        border = BorderStroke(0.5.dp, colors.hairline),
        modifier = Modifier
            .offset { IntOffset(0, y.toInt()) }
            .width(232.dp),
    ) {
        Row(
            modifier = Modifier.padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarItem(R.drawable.ic_copy_outline, "复制", onCopy)
            BarItem(R.drawable.ic_select_all_outline_20, "全选", onSelectAll)
            BarItem(R.drawable.ic_share_outline_20, "分享", onShare)
        }
    }
}

@Composable
private fun BarItem(icon: Int, label: String, onClick: () -> Unit) {
    val colors = LocalDsColors.current
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(icon),
            contentDescription = label,
            modifier = Modifier.size(20.dp),
            colorFilter = ColorFilter.tint(colors.textPrimary),
        )
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 12.sp, color = colors.textPrimary)
    }
}

@Composable
private fun FileCard(a: Attachment) {
    val colors = LocalDsColors.current
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.hairline),
        modifier = Modifier.width(232.dp).padding(bottom = 6.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // M433：按官方图标集（pdf/pic/text/xls）选图标；docx/pptx 走蓝色 text 图标
            Image(
                painter = painterResource(FileIcons.iconFor(a.name, a.mime)),
                contentDescription = null,
                modifier = Modifier.size(40.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(a.name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.textPrimary)
                Text(formatSize(a.size), fontSize = 11.sp, color = colors.textSecondary)
            }
        }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes <= 0 -> ""
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format("%.1fKB", bytes / 1024.0)
    else -> String.format("%.2fMB", bytes / 1024.0 / 1024.0)
}

private fun hostOf(url: String): String = runCatching {
    URI(url).host?.removePrefix("www.") ?: url
}.getOrDefault(url)

/**
 * M417：用户消息里的图片附件。
 *
 * 以前这里是个空灰块占位（我们本来不发图），但导入官方聊天记录后必须真的把图显示出来，
 * 所以按 uri 解码：`file://` 直接读文件（导入落盘的），其它走 contentResolver（相册选的）。
 */
@Composable
private fun MessageImage(attachment: Attachment) {
    val context = LocalContext.current
    var bitmap by remember(attachment.uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(attachment.uri) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                // M421：导出包里的原图可能是 3–4MB 的手机照片，直接解码会吃掉几十 MB 内存
                // （而且只有 120dp 的显示区域），统一按 ~480px 降采样。
                val uri = Uri.parse(attachment.uri)
                if (uri.scheme == "file") {
                    decodeSampledFile(uri.path!!)
                } else {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val bytes = stream.readBytes()
                        decodeSampledBytes(bytes)
                    }
                }
            }.getOrNull()
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = attachment.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .padding(bottom = 6.dp)
                .size(120.dp)
                .clip(RoundedCornerShape(12.dp)),
        )
    } else {
        // 解不出来（文件丢了/格式不支持）时退回原来的占位块，至少不破坏布局
        Surface(
            color = LocalDsColors.current.hairline,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.padding(bottom = 6.dp).size(96.dp),
        ) {}
    }
}

private const val IMAGE_TARGET_PX = 480

/** 只读边界算 inSampleSize，避免把整张原图读进内存。 */
private fun decodeSampledFile(path: String): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSizeFor(bounds) }
    return BitmapFactory.decodeFile(path, opts)
}

private fun decodeSampledBytes(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSizeFor(bounds) }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}

private fun sampleSizeFor(bounds: BitmapFactory.Options): Int {
    var sample = 1
    var w = bounds.outWidth
    var h = bounds.outHeight
    while (w / (sample * 2) >= IMAGE_TARGET_PX && h / (sample * 2) >= IMAGE_TARGET_PX) sample *= 2
    return sample
}

