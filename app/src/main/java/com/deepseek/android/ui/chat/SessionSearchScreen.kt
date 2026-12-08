package com.deepseek.android.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.R
import com.deepseek.android.data.SessionStore
import com.deepseek.android.ui.theme.LocalDsColors
import java.util.Calendar

/**
 * 会话搜索页。
 *
 * 官方实测（`re/r59_search.png`）：
 * - 顶部一行：左侧返回箭头 + 圆角搜索框（灰底、内嵌放大镜、右侧灰色圆形 ✕ 清除）
 * - 结果行：左侧 40dp 圆形会话图标；标题 17sp；右侧相对日期（今天/昨天/…）灰色；
 *   第二行命中片段（灰字，命中词加粗变深色）；命中用户消息时图标右下角叠一个小人像角标
 * - 无分组标题，行距约 160px
 *
 * clone 目前只做本地搜索：在已保存的会话标题与消息正文里匹配，不区分“搜索历史”。
 */
@Composable
fun SessionSearchScreen(onBack: () -> Unit, onOpen: (SearchTarget) -> Unit = {}) {
    val colors = LocalDsColors.current
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val stored = remember { SessionStore(context).load() }

    // M209：官方是""每条命中消息一行""（同一会话多次命中时带 N/M 计数），不是每个会话一行
    val results = remember(query, stored) {
        if (query.isBlank()) {
            emptyList()
        } else {
            buildList {
                stored.sortedByDescending { it.updatedAt }.forEach { session ->
                    val matches = session.messages.withIndex()
                        .filter { it.value.text.contains(query, ignoreCase = true) }
                    val total = matches.size
                    val matchIndices = matches.map { it.index }
                    // 官方列表里最新命中排在前，计数按时间正序编号 → 最新的是 total/total
                    matches.asReversed().forEachIndexed { index, entry ->
                        add(
                            SearchHit(
                                sessionId = session.id,
                                title = session.title,
                                updatedAt = session.updatedAt,
                                // M442：摘要先剥掉 Markdown 标记（官方摘要里没有 ** / # 这类符号）
                                snippet = snippetAround(stripMarkdown(entry.value.text), query),
                                counter = if (total > 1) "${total - index}/$total" else null,
                                isUser = entry.value.role == "user",
                                messageIndex = entry.index,
                                ordinal = total - index,
                                total = total,
                                matchIndices = matchIndices,
                            ),
                        )
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            // M206：官方搜索页右侧 91% 之后渐暗到 #EFEFEF（x≈985..1079），用横向渐变一次画完
            .background(
                Brush.horizontalGradient(
                    0.00f to colors.pageBg,
                    0.91f to colors.pageBg,
                    // M213：深色下官方右侧**没有**渐隐（实测整条 15），浅色才是 239
                    1.00f to if (colors.pageBg.luminance() < 0.5f) colors.pageBg else Color(0xFFEFEFEF),
                ),
            )
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // M204：官方搜索框 x135..1017、高 131px(48dp)；clone 143..1035、143px
                .padding(start = 8.dp, end = 23.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                // 官方搜索页左侧是**关闭**图标（desc=取消，节点 [58,172][113,227] 55px），不是返回箭头
                // 官方图标在 [58,172]，比默认位置右 8px；只移图标、不动搜索框
                modifier = Modifier.size(40.dp).offset(x = (-2).dp, y = (-0.7).dp).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                // M205：官方左侧是**返回箭头**（ink 17×31 @ (61,184)），不是 ×
                androidx.compose.foundation.Image(
                    painter = painterResource(R.drawable.ic_chevron_left_outline_20),
                    contentDescription = "取消",
                    modifier = Modifier.size(19.dp),
                    colorFilter = ColorFilter.tint(colors.textPrimary),
                )
            }
            Spacer(Modifier.width(1.dp))
            Surface(
                color = colors.drawerSearchBg,
                shape = RoundedCornerShape(percent = 50),
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    modifier = Modifier.height(48.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.foundation.Image(
                        painter = painterResource(R.drawable.ic_search_outline_16),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        colorFilter = ColorFilter.tint(colors.textPrimary),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text("搜索对话内容...", fontSize = 16.sp, color = colors.textSecondary)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontSize = 16.sp,
                                color = colors.textPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                        )
                    }
                    if (query.isNotEmpty()) {
                        // M207：官方清除按钮是 20dp 实心灰圆 + 白色 ×（实测圆 55px、填充 #A2A4A6）
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .offset(x = 6.5.dp)
                                .background(
                                    if (colors.pageBg.luminance() < 0.5f) Color(0xFF8E9094) else Color(0xFFA2A4A6),
                                    CircleShape,
                                )
                                .clickable { query = "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("✕", fontSize = 13.sp, color = Color.White)
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(results, key = { searchHitKey(it) }) { hit ->
                    SearchRow(hit = hit, query = query, onOpen = onOpen)
                }
            }
            // M207：官方空态「暂无相关结果」15sp #808288，屏内垂直居中（ink y1196..1234）
            if (query.isNotBlank() && results.isEmpty()) {
                Text(
                    "暂无相关结果",
                    fontSize = 15.sp,
                    // M214：官方空态文字 浅色 #808288 / 深色 (159,160,161)
                    color = if (colors.pageBg.luminance() < 0.5f) Color(0xFFBABBBC) else Color(0xFF808288),
                    modifier = Modifier.align(Alignment.Center).offset(y = EMPTY_STATE_DY),
                )
            }
        }
    }
}

data class SearchHit(
    val sessionId: String,
    val title: String,
    val updatedAt: Long,
    val snippet: String?,
    /** 同一会话多次命中时的「N/M」标记（官方在预览前显示）。 */
    val counter: String? = null,
    /** 该命中来自用户消息时，图标右下角会多一个"人"小徽标。 */
    val isUser: Boolean = false,
    /** 该命中在会话消息数组中的下标（用于跳转定位）。 */
    val messageIndex: Int = 0,
    /** 会话内第几个命中 / 命中总数（官方的 N/M）。 */
    val ordinal: Int = 1,
    val total: Int = 1,
    val matchIndices: List<Int> = emptyList(),
)

/**
 * 搜索结果在 LazyColumn 里的稳定 key。
 *
 * 以前用 `sessionId + snippet`：同一会话里两条消息的摘要可能完全一样（都只发了一张图 /
 * 正文截断后前缀相同），key 撞了会让 LazyColumn 抛 "Key ... was already used" 直接闪退。
 * 加上消息下标才是同一会话内唯一、跨重组稳定的 key。
 */
internal fun searchHitKey(hit: SearchHit): String = hit.sessionId + "#" + hit.messageIndex

@Composable
private fun SearchRow(hit: SearchHit, query: String, onOpen: (SearchTarget) -> Unit) {
    val colors = LocalDsColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // M133：官方搜索结果可点进会话（此前 clone 无 clickable）
            .clickable { onOpen(SearchTarget(hit.sessionId, hit.messageIndex, hit.ordinal, hit.total, query, hit.matchIndices)) }
            // M208：官方行距 204px（clone 213）→ 垂直 padding 14dp → 12dp
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // M212：官方图标比标题文字低约 6px（图标 top 332 / 标题 326），clone 之前两者齐平
        Box(modifier = Modifier.size(40.dp).offset(y = 2.dp)) {
            // 官方：40dp 灰色描边圆 + 圆内「对话气泡 + 两条线」图形（re/r59_search_icon.png）
            androidx.compose.foundation.Canvas(modifier = Modifier.size(40.dp)) {
                val stroke = 1.dp.toPx()
                val c = androidx.compose.ui.geometry.Offset(size.width / 2, size.height / 2)
                drawCircle(colors.hairline, radius = size.minDimension / 2 - stroke / 2, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                // M211：官方图标 = 细圆环 + 圆形气泡（内两条线）+ 气泡下方波浪线
                val bubbleR = 8.2.dp.toPx()
                // M212：官方气泡中心相对圆环偏右下 (+4.5,+5.5)px，clone 之前偏左上 → 校正
                val bubbleC = androidx.compose.ui.geometry.Offset(c.x + 1.0.dp.toPx(), c.y + 1.4.dp.toPx())
                drawCircle(
                    color = colors.textSecondary,
                    radius = bubbleR,
                    center = bubbleC,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()),
                )
                val lineX0 = bubbleC.x - bubbleR * 0.55f
                val lineX1 = bubbleC.x + bubbleR * 0.45f
                val lineX1s = bubbleC.x - bubbleR * 0.05f
                drawLine(colors.textSecondary, androidx.compose.ui.geometry.Offset(lineX0, bubbleC.y - bubbleR * 0.22f), androidx.compose.ui.geometry.Offset(lineX1, bubbleC.y - bubbleR * 0.22f), strokeWidth = 1.5.dp.toPx())
                drawLine(colors.textSecondary, androidx.compose.ui.geometry.Offset(lineX0, bubbleC.y + bubbleR * 0.20f), androidx.compose.ui.geometry.Offset(lineX1s, bubbleC.y + bubbleR * 0.20f), strokeWidth = 1.5.dp.toPx())
                // 波浪线
                val wave = androidx.compose.ui.graphics.Path().apply {
                    val x0 = bubbleC.x - bubbleR * 0.95f
                    val y0 = bubbleC.y + bubbleR * 0.95f
                    moveTo(x0, y0)
                    val step = 3.4.dp.toPx()
                    var x = x0
                    var up = true
                    repeat(3) {
                        quadraticTo(x + step / 2, y0 + if (up) -1.5.dp.toPx() else 1.5.dp.toPx(), x + step, y0)
                        x += step
                        up = !up
                    }
                }
                drawPath(wave, colors.textSecondary, style = androidx.compose.ui.graphics.drawscope.Stroke(1.4.dp.toPx()))
            }
            // M210：用户消息命中时，图标右下角叠一个「人像」小徽标（官方 #EDEDED 圆 + 灰人像）
            if (hit.isUser) {
                androidx.compose.foundation.Canvas(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 5.dp, y = 4.dp)
                        .size(22.dp),
                ) {
                    val c2 = androidx.compose.ui.geometry.Offset(size.width / 2, size.height / 2)
                    val darkBg = colors.pageBg.luminance() < 0.5f
                    drawCircle(
                        if (darkBg) Color(0xFF3C3C3D) else Color(0xFFEDEDED),
                        radius = size.minDimension / 2,
                        center = c2,
                    )
                    val ink = if (colors.pageBg.luminance() < 0.5f) Color(0xFF8E9094) else colors.textSecondary
                    drawCircle(
                        color = ink,
                        radius = 3.1.dp.toPx(),
                        center = androidx.compose.ui.geometry.Offset(c2.x, c2.y - 2.6.dp.toPx()),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.3.dp.toPx()),
                    )
                    drawArc(
                        color = ink,
                        startAngle = 205f,
                        sweepAngle = 130f,
                        useCenter = false,
                        topLeft = androidx.compose.ui.geometry.Offset(c2.x - 5.2.dp.toPx(), c2.y + 0.4.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(10.4.dp.toPx(), 9.dp.toPx()),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.3.dp.toPx()),
                    )
                }
            }
        }
        // M208：官方结果行文字起点 x=199（clone 187）→ 间距 +12px
        Spacer(Modifier.width(16.5.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = hit.title,
                    fontSize = 17.sp,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = dayLabel(hit.updatedAt),
                    fontSize = 13.sp,
                    color = colors.textSecondary,
                )
            }
            if (hit.snippet != null) {
                Spacer(Modifier.height(4.dp))
                if (hit.counter != null) {
                    // M209：官方多命中行 = 「N/M」药丸 + 「…」 + 单行摘要
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CounterChip(hit.counter)
                        Spacer(Modifier.width(6.dp))
                        Text("…", fontSize = 15.sp, color = colors.textSecondary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            // 药丸行前面已有一个「…」，片段自带的省略号去掉，避免出现两遍
                            text = highlight(hit.snippet.trimStart('…'), query, colors.textSecondary, colors.textPrimary),
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Text(
                        text = highlight(hit.snippet, query, colors.textSecondary, colors.textPrimary),
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        // M208：官方摘要固定单行（超长省略）
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun highlight(
    text: String,
    query: String,
    base: androidx.compose.ui.graphics.Color,
    hit: androidx.compose.ui.graphics.Color,
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    while (true) {
        val index = text.indexOf(query, cursor, ignoreCase = true)
        if (index < 0) {
            withStyle(SpanStyle(color = base)) { append(text.substring(cursor)) }
            break
        }
        withStyle(SpanStyle(color = base)) { append(text.substring(cursor, index)) }
        withStyle(SpanStyle(color = hit, fontWeight = FontWeight.Medium)) {
            append(text.substring(index, index + query.length))
        }
        cursor = index + query.length
    }
}

/** 取命中词前后各 18 个字符，两端加省略号。 */
private fun snippetAround(text: String, query: String): String {
    // 官方片段是纯文本，stored text 里是原始 markdown，先把标记去掉再截取
    val flat = stripMarkdown(text).replace('\n', ' ')
    val index = flat.indexOf(query, ignoreCase = true)
    if (index < 0) return flat.take(48)
    val start = (index - 18).coerceAtLeast(0)
    val end = (index + query.length + 18).coerceAtMost(flat.length)
    return (if (start > 0) "…" else "") + flat.substring(start, end) + (if (end < flat.length) "…" else "")
}

private fun stripMarkdown(text: String): String = text
    .replace("**", "")
    .replace("__", "")
    .replace("`", "")
    .replace(Regex("(?m)^#{1,6}\\s*"), "")
    .replace(Regex("(?m)^>\\s*"), "")
    .replace(Regex("(?m)^[-*]\\s+"), "")

private fun dayLabel(millis: Long): String {
    val calendar = Calendar.getInstance()
    val today = calendar.clone() as Calendar
    today.set(Calendar.HOUR_OF_DAY, 0)
    today.set(Calendar.MINUTE, 0)
    today.set(Calendar.SECOND, 0)
    today.set(Calendar.MILLISECOND, 0)
    val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    return when {
        millis >= today.timeInMillis -> "今天"
        millis >= yesterday.timeInMillis -> "昨天"
        else -> {
            val c = Calendar.getInstance().apply { timeInMillis = millis }
            "${c.get(Calendar.MONTH) + 1}月${c.get(Calendar.DAY_OF_MONTH)}日"
        }
    }
}

/** M207：空态文字相对容器中心的垂直偏移（先按 0 测，再按实测校正）。 */
private val EMPTY_STATE_DY = (-47.6f).dp

/** M209：官方「N/M」计数药丸（1dp 描边 + 24dp 高 + 圆角）。 */
@Composable
private fun CounterChip(text: String) {
    val colors = LocalDsColors.current
    Row(
        modifier = Modifier
            .border(1.dp, colors.hairline, RoundedCornerShape(percent = 50))
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // M211：官方药丸图标是「折线 + 两个小圆点」的计数符号（不是圆形箭头）
        androidx.compose.foundation.Canvas(modifier = Modifier.size(13.dp)) {
            val ink = colors.textSecondary
            val w = size.width
            val h = size.height
            val x0 = 0.16f * w
            val y0 = 0.22f * h
            val x1 = 0.78f * w
            val x2 = 0.66f * w
            val y2 = 0.84f * h
            val sw = 1.0.dp.toPx()
            drawLine(ink, androidx.compose.ui.geometry.Offset(x0, y0), androidx.compose.ui.geometry.Offset(x1 - 0.10f * w, y0), strokeWidth = sw)
            drawLine(ink, androidx.compose.ui.geometry.Offset(x0, y0), androidx.compose.ui.geometry.Offset(x2, y2 - 0.10f * h), strokeWidth = sw)
            // 官方端点是**空心**小圆（细描边），不是实心点
            drawCircle(
                ink,
                radius = 1.15.dp.toPx(),
                center = androidx.compose.ui.geometry.Offset(x1, y0),
                style = androidx.compose.ui.graphics.drawscope.Stroke(0.9.dp.toPx()),
            )
            drawCircle(
                ink,
                radius = 1.15.dp.toPx(),
                center = androidx.compose.ui.geometry.Offset(x2, y2),
                style = androidx.compose.ui.graphics.drawscope.Stroke(0.9.dp.toPx()),
            )
        }
        Spacer(Modifier.width(3.dp))
        Text(text, fontSize = 11.sp, color = colors.textSecondary, lineHeight = 15.sp)
    }
}

/** M216：从搜索结果跳回会话时携带的定位信息（官方会滚到命中处并高亮 + 显示 N/M 导航）。 */
data class SearchTarget(
    val sessionId: String,
    val messageIndex: Int,
    val ordinal: Int,
    val total: Int,
    val query: String,
    /** 该会话内所有命中的消息下标（升序），用于 ‹ N/M › 前后跳转。 */
    val matchIndices: List<Int> = emptyList(),
)
