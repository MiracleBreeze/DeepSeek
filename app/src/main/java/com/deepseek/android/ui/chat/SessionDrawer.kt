package com.deepseek.android.ui.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.PopupPositionProvider
import com.deepseek.android.R
import com.deepseek.android.ui.components.DsContextMenu
import com.deepseek.android.ui.components.DsMenuItem
import com.deepseek.android.ui.theme.DsSize
import com.deepseek.android.ui.theme.LocalDsColors
import com.deepseek.android.ui.theme.LocalDsType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 侧边栏。
 *
 * 真值：抽屉宽 864px = 314dp（屏宽 80%）；搜索框 776×132px、左右 margin 16dp、圆角 pill；
 * 分组标题行 48dp；会话行 48dp（内层 44dp、圆角 16dp）；底部账号行。
 * 分组：今天 / 昨天 / 30天内 / 年月。
 */
@Composable
fun SessionDrawer(
    state: ChatUiState,
    onOpen: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onPin: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit = {},
    /** M528：长按会话 → 菜单里的「预设」，切换该会话使用的预设。 */
    onPickPresetFor: (String) -> Unit = {},
) {
    val colors = LocalDsColors.current
    var renameTarget by remember { mutableStateOf<SessionSummary?>(null) }
    var renameText by remember { mutableStateOf("") }
    // 官方：长按会话 →「多选」进入多选态（re/r58_multiselect.png）
    var selectMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    val groups = remember(state.sessions) { groupedSessions(state.sessions) }

    ModalDrawerSheet(
        // 官方抽屉宽约 765px（278dp）；右缘是约 100px 的极淡渐变（255→245）。
        // Compose 的 shadow 会形成更暗更窄的暗边，故不加阴影（渐变未实现，记录在 CHANGELOG）
        // M130：官方抽屉宽 314dp（864px，r61_official_dark_drawer 量测）
        modifier = Modifier.width(DsSize.drawerWidth),
        drawerShape = androidx.compose.ui.graphics.RectangleShape,
        drawerContainerColor = colors.pageBg,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            if (selectMode) {
                // 「已选择 N 个对话」+ 右侧圆形 ✕
                SelectHeader(
                    count = selected.size,
                    onClose = {
                        selectMode = false
                        selected = emptySet()
                    },
                )
            } else {
                DrawerSearchField(onClick = onOpenSearch)
            }

            LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 10.dp)) {
                groups.entries.forEachIndexed { groupIndex, entry ->
                    val (label, list) = entry
                    item(key = "header-$label") {
            SectionHeader(
                text = label,
                // 官方只在第一个分组（今天/最上）右上角放一个选择按钮
                showAction = !selectMode && groupIndex == 0,
                onEnterSelect = { selectMode = true; selected = emptySet() },
            )
        }
                    items(list, key = { it.id }) { session ->
                        SessionRow(
                            session = session,
                            currentId = if (selectMode) null else state.currentSessionId,
                            selectMode = selectMode,
                            checked = selected.contains(session.id),
                            onToggleSelect = {
                                selected = if (selected.contains(session.id)) selected - session.id else selected + session.id
                            },
                            onClick = { if (!selectMode) onOpen(session.id) },
                            onEnterSelect = { selectMode = true; selected = setOf(session.id) },
                            onRename = { renameTarget = session; renameText = session.title },
                            onPin = { onPin(session.id) },
                            onDelete = { onDelete(session.id) },
                            onPickPreset = { onPickPresetFor(session.id) },
                        )
                    }
                }
            }

            if (selectMode) {
                SelectBottomBar(
                    enabled = selected.isNotEmpty(),
                    onPin = {
                        // 已置顶的不再切换，避免把置顶的取消掉
                        state.sessions.filter { selected.contains(it.id) && !it.pinned }
                            .forEach { onPin(it.id) }
                        selectMode = false
                        selected = emptySet()
                    },
                    onDelete = {
                        selected.forEach { onDelete(it) }
                        selectMode = false
                        selected = emptySet()
                    },
                )
            } else {
                AccountFooter(onOpenSettings)
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("重命名对话", style = LocalDsType.current.settingItem) },
            text = {
                BasicTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    textStyle = TextStyle(fontSize = 16.sp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRename(target.id, renameText)
                    renameTarget = null
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("取消") } },
        )
    }
}

/** 多选态顶部：0 选中显示「选择对话」，选中后「已选择 N 个对话」+ 右侧圆形 ✕
 *  （官方截图：进入选择态标题就是「选择对话」，M124 用户截图核对）。 */
@Composable
private fun SelectHeader(count: Int, onClose: () -> Unit) {
    val colors = LocalDsColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(start = 20.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (count == 0) "选择对话" else "已选择 $count 个对话",
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(36.dp)
                .shadow(3.dp, CircleShape)
                .background(colors.inputCard, CircleShape)
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_close_outline_20),
                // 官方多选态右上角关闭按钮的无障碍标签是「取消」
                contentDescription = "取消",
                modifier = Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(colors.textPrimary),
            )
        }
    }
}

/** 多选态底部：官方「置顶 | 删除」两个动作，删除为红色（re/r58_multiselect.png）。 */
@Composable
private fun SelectBottomBar(enabled: Boolean, onPin: () -> Unit, onDelete: () -> Unit) {
    val colors = LocalDsColors.current
    val danger = androidx.compose.ui.graphics.Color(0xFFEF4444)
    // 官方未选中任何对话时两个操作都是禁用灰；选中后才变黑/红
    val pinColor = if (enabled) colors.textPrimary else colors.textTertiary
    val deleteColor = if (enabled) danger else colors.textTertiary
    Column {
        // 官方底栏上缘与“置顶 | 删除”之间的灰线都约 3px（1080 下≈1dp），比 0.5dp 明显
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.hairline))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(64.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clickable(enabled = enabled, onClick = onPin),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_pin_outline_20),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(pinColor),
                )
                Spacer(Modifier.width(8.dp))
                Text("置顶", fontSize = 16.sp, color = pinColor)
            }
            Box(Modifier.width(1.dp).height(24.dp).background(colors.hairline))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clickable(enabled = enabled, onClick = onDelete),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_trash_outline_20),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(deleteColor),
                )
                Spacer(Modifier.width(8.dp))
                Text("删除", fontSize = 16.sp, color = deleteColor)
            }
        }
    }
}

@Composable
private fun DrawerSearchField(onClick: () -> Unit = {}) {
    val colors = LocalDsColors.current
    Box(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 3.dp)) {
        Surface(color = colors.drawerSearchBg, shape = RoundedCornerShape(percent = 50), modifier = androidx.compose.ui.Modifier.clickable(onClick = onClick)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(DsSize.drawerSearchHeight).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_search_outline_16),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    colorFilter = ColorFilter.tint(colors.textSecondary),
                )
                Spacer(Modifier.width(12.dp))
                // strings.xml: search_hint = 搜索对话内容...（官方包实测同：三个半角点）
            Text("搜索对话内容...", fontSize = 15.sp, color = colors.textSecondary)
            }
        }
    }
}

@Composable
private fun SectionHeader(
    text: String,
    showAction: Boolean = true,
    onEnterSelect: () -> Unit = {},
) {
    val colors = LocalDsColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .padding(start = 12.dp, end = 4.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = LocalDsType.current.sectionHeader,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            if (showAction) {
                // 官方：分组标题右侧「多选」图标点击进入选择对话（用户截图：点一下即变选择模式）
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onEnterSelect),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_checklist_outline_16),
                        contentDescription = "多选",
                        modifier = Modifier.size(16.dp),
                        colorFilter = ColorFilter.tint(colors.textSecondary),
                    )
                }
            }        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SessionRow(
    session: SessionSummary,
    currentId: String?,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit,
    onPickPreset: () -> Unit = {},
    selectMode: Boolean = false,
    checked: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onEnterSelect: () -> Unit = {},
) {
    val colors = LocalDsColors.current
    val density = LocalDensity.current
    val menuProvider = remember(density) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val offsetX = with(density) { 12.dp.roundToPx() }
                val offsetY = with(density) { 4.dp.roundToPx() }
                val x = (anchorBounds.left + offsetX)
                    .coerceAtMost((windowSize.width - popupContentSize.width).coerceAtLeast(0))
                val y = (anchorBounds.bottom + offsetY)
                    .coerceAtMost((windowSize.height - popupContentSize.height).coerceAtLeast(0))
                return IntOffset(x, y)
            }
        }
    }
    val active = session.id == currentId
    var menu by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier.fillMaxWidth().height(DsSize.drawerRowHeight),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(DsSize.drawerRowInnerHeight)
                .background(
                    // M163：官方深色抽屉选中行 #242C3A（与 chip 选中 #283142 不同）
                color = if (active) colors.drawerActiveBg else androidx.compose.ui.graphics.Color.Transparent,
                    shape = RoundedCornerShape(DsSize.drawerRowRadius),
                )
                .combinedClickable(
                    onClick = { if (selectMode) onToggleSelect() else onClick() },
                    onLongClick = { if (!selectMode) menu = true },
                )
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectMode) {
                // 官方多选态：行首圆形勾选（未选=灰描边空心，选中=蓝底白勾）
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .then(
                            if (checked) {
                                Modifier.background(colors.brand, CircleShape)
                            } else {
                                Modifier.border(1.5.dp, colors.borderMuted, CircleShape)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (checked) {
                        Image(
                            painter = painterResource(R.drawable.ic_check_outline_20),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            colorFilter = ColorFilter.tint(colors.inputCard),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
            }
            Text(
                text = session.title,
                style = LocalDsType.current.sessionItem,
                color = if (active) colors.brand else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // M130：官方当前会话行右侧有「•••」入口（点开同一菜单）
            if (active && !selectMode) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { menu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_ellipsis),
                        contentDescription = "更多",
                        modifier = Modifier.size(18.dp),
                        colorFilter = ColorFilter.tint(colors.textSecondary),
                    )
                }
            }
        }
        DsContextMenu(
            expanded = menu,
            onDismissRequest = { menu = false },
            items = listOf(
                DsMenuItem("重命名", R.drawable.ic_edit_outline_20) { menu = false; onRename() },
                DsMenuItem(
                    if (session.pinned) "取消置顶" else "置顶",
                    if (session.pinned) R.drawable.ic_unpin_outline_20 else R.drawable.ic_pin_outline_20,
                ) { menu = false; onPin() },
                // M528：预设不在抽屉底部露出来了（和官方不一样），改到长按菜单里
                DsMenuItem("预设", R.drawable.ic_wand) { menu = false; onPickPreset() },
                DsMenuItem("多选", R.drawable.ic_select_all_outline_20) { menu = false; onEnterSelect() },
                DsMenuItem("删除", R.drawable.ic_trash_outline_20, danger = true) { menu = false; onDelete() },
            ),
            positionProvider = menuProvider,
            width = 200.dp,
        )
    }
}

@Composable
private fun AccountFooter(onOpenSettings: () -> Unit) {
    val colors = LocalDsColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    // M648：不再支持"官方 App 登录"（冒用官方客户端身份访问站内接口，已整体移除），
    // 所以这里固定显示本地账号，不再拉取头像/昵称。
    val name: String? = null
    val avatar: android.graphics.Bitmap? = null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .clickable(onClick = onOpenSettings)
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val bmp = avatar
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "头像",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.size(DsSize.drawerAvatar).clip(CircleShape),
            )
        } else {
            Surface(shape = CircleShape, color = colors.avatarBg) {
                Image(
                    painter = painterResource(R.drawable.ic_profile),
                    contentDescription = null,
                    modifier = Modifier.padding(8.dp).size(16.dp),
                    colorFilter = ColorFilter.tint(colors.textSecondary),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = name ?: "本地账号",
            fontSize = 15.sp,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        Image(
            painter = painterResource(R.drawable.ic_ellipsis),
            contentDescription = "设置",
            modifier = Modifier.size(20.dp),
            colorFilter = ColorFilter.tint(colors.textSecondary),
        )
    }
}

private fun groupedSessions(sessions: List<SessionSummary>): LinkedHashMap<String, List<SessionSummary>> {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val todayStart = cal.timeInMillis
    val yesterdayStart = todayStart - 86_400_000L
    val now = System.currentTimeMillis()
    val monthFmt = SimpleDateFormat("yyyy年M月", Locale.CHINA)
    val out = linkedMapOf<String, MutableList<SessionSummary>>()
    sessions.forEach { s ->
        val label = when {
            s.updatedAt >= todayStart -> "今天"
            s.updatedAt >= yesterdayStart -> "昨天"
            now - s.updatedAt <= 7L * 86_400_000L -> "7天内"
            else -> monthFmt.format(Date(s.updatedAt))
        }
        out.getOrPut(label) { mutableListOf() }.add(s)
    }
    return LinkedHashMap(out)
}
