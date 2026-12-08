package com.deepseek.android.ui.chat

import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.deepseek.android.R
import com.deepseek.android.ui.chat.math.InlineMathPlaceholder
import com.deepseek.android.ui.chat.math.MathBlockView
import com.deepseek.android.ui.chat.math.MathScanner
import com.deepseek.android.ui.chat.math.MathSegment
import com.deepseek.android.ui.chat.math.MathStyleKind
import com.deepseek.android.ui.chat.math.inlineMathContent
import com.deepseek.android.ui.chat.math.layoutFormula
import com.deepseek.android.ui.chat.math.measureInlineMath
import com.deepseek.android.ui.chat.math.rememberMathMetrics
import com.deepseek.android.ui.components.DsToast
import com.deepseek.android.ui.theme.DsType
import com.deepseek.android.ui.theme.LocalDsColors
import java.io.File

internal sealed interface Block {
    data class Prose(val text: String) : Block
    data class Code(val code: String, val language: String) : Block
    data class Table(val rows: List<List<String>>) : Block

    /** 引用块：`lines` 已剥掉 `>` 标记，保留块内空行。 */
    data class Quote(val lines: List<String>) : Block

    /** M494：块级公式（`$$…$$` / `\[…\]`），已剥掉定界符。 */
    data class Math(val tex: String) : Block
}

private val fence = Regex("```(\\w*)\\n([\\s\\S]*?)```")
private val quotePrefix = Regex("^\\s{0,3}>")
private val lst = 0.01.em

/** 引用块竖条宽度（官方 MarkdownBlockQuote 未取到明确 dp，按 4dp 推断，见证据文件）。 */
private val QuoteBarWidth = 4.dp

/** 引用块竖条与正文间距。 */
private val QuoteBarGap = 12.dp

/**
 * Markdown 渲染。
 *
 * 字号取自 docs/phone-re/round3/text-style.tsv 的 markdownTypographyV2：
 * 正文 17/28、H1–H4 = 23/34、21/30、19/28、17/26（M77 修正为官方 defaultMarkdownTypography）、
 * 代码 13/20。颜色取自官方 MarkdownColors。
 */
@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    bodyColor: Color = LocalDsColors.current.textBody,
    fontSize: androidx.compose.ui.unit.TextUnit = 17.sp,
    lineHeight: androidx.compose.ui.unit.TextUnit = 28.sp,
    showCodeHeader: Boolean = true,
    chips: List<CitationChip> = emptyList(),
    onChipClick: (String) -> Unit = {},
    /** M437：双击选中的段落（官方双击选整段，不是选词） */
    selectedBlock: String? = null,
    selectedBlockColor: Color = LocalDsColors.current.brandPrimary.copy(alpha = 0.18f),
    onDoubleTapBlock: (String, Float) -> Unit = { _, _ -> },
    /** M462：单击正文 = 取消整段选中 */
    onTap: () -> Unit = {},
) {
    val colors = LocalDsColors.current
    // M216：官方文本里带有 <erased></erased> 协议标记（存档时脱敏），渲染时应剥掉，不能原样显示
    val blocks = remember(text) { splitBlocks(stripErasedTags(text)) }
    // M425：角标挂在「最后一段散文」的最后一行（调用方已按段落把正文切好）
    val lastProse = blocks.indexOfLast { it is Block.Prose }
    Column(modifier = modifier.fillMaxWidth()) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is Block.Code -> CodeBlock(block.code.trimEnd(), block.language, showCodeHeader, bodyColor)
                is Block.Table -> TableBlock(block.rows)
                is Block.Quote -> QuoteBlock(block.lines, colors.quoteText, fontSize, lineHeight, showCodeHeader)
                is Block.Math -> {
                    // M494：块级公式。解析失败（残缺 LaTeX）时回落成原文，与官方 demo 的 fallback 一致
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        MathBlockView(tex = block.tex, fontSize = fontSize, color = bodyColor) {
                            ProseLines(
                                text = block.tex,
                                color = bodyColor,
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                showCodeHeader = showCodeHeader,
                            )
                        }
                    }
                }
                is Block.Prose -> ProseLines(
                    text = block.text,
                    color = bodyColor,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    showCodeHeader = showCodeHeader,
                    chips = if (index == lastProse) chips else emptyList(),
                    onChipClick = onChipClick,
                    selectedBlock = selectedBlock,
                    selectedBlockColor = selectedBlockColor,
                    onDoubleTapBlock = onDoubleTapBlock,
                    onTap = onTap,
                )
            }
        }
    }
}

/** 按围栏代码块先切，再在散文里切表格与引用块。测试入口（internal）。 */
internal fun splitBlocks(text: String): List<Block> {
    val blocks = mutableListOf<Block>()
    var cursor = 0
    for (match in fence.findAll(text)) {
        emitProse(text.substring(cursor, match.range.first), blocks)
        blocks += Block.Code(match.groupValues[2], match.groupValues[1])
        cursor = match.range.last + 1
    }
    emitProse(text.substring(cursor), blocks)
    if (blocks.isEmpty()) blocks += Block.Prose(text)
    return blocks
}

private fun emitProse(text: String, out: MutableList<Block>) {
    if (text.isBlank()) return
    // M494：先把块级公式切出来（`$$…$$` / `\[…\]`，可跨行），剩下的散文再按行切表格/引用
    for (segment in MathScanner.splitDisplay(text)) {
        when (segment) {
            is MathSegment.Text -> emitProseLines(segment.text, out)
            is MathSegment.Math -> out += Block.Math(segment.tex.trim())
        }
    }
}

private fun emitProseLines(text: String, out: MutableList<Block>) {
    if (text.isBlank()) return
    val lines = text.split('\n')
    val buffer = mutableListOf<String>()
    var index = 0

    fun flush() {
        if (buffer.isNotEmpty()) {
            out += Block.Prose(buffer.joinToString("\n"))
            buffer.clear()
        }
    }

    while (index < lines.size) {
        val table = tryParseTable(lines, index)
        if (table != null) {
            flush()
            out += Block.Table(table.rows)
            index = table.nextIndex
            continue
        }
        val line = lines[index].trim()
        when {
            quotePrefix.containsMatchIn(line) -> {
                flush()
                val quoteLines = mutableListOf<String>()
                while (index < lines.size) {
                    val current = lines[index].trim()
                    if (!quotePrefix.containsMatchIn(current)) break
                    quoteLines += stripQuoteMarks(current)
                    index++
                }
                out += Block.Quote(quoteLines)
            }
            else -> {
                buffer += lines[index]
                index++
            }
        }
    }
    flush()
}

/** 解析 GFM 表格（允许首尾不写 `|`，这是官方模型最常见的输出形态）。 */
private data class ParsedTable(val rows: List<List<String>>, val nextIndex: Int)

private fun tryParseTable(lines: List<String>, index: Int): ParsedTable? {
    if (index + 1 >= lines.size) return null
    val headerLine = lines[index].trim()
    val separatorLine = lines[index + 1].trim()
    if (!headerLine.contains('|') || !separatorLine.contains('|')) return null
    if (headerLine.startsWith(">") || headerLine.startsWith("```")) return null
    val header = splitRow(headerLine)
    val separator = splitRow(separatorLine)
    if (header.isEmpty() || header.size != separator.size) return null
    if (!isSeparatorCells(separator)) return null

    val rows = mutableListOf(header)
    var cursor = index + 2
    while (cursor < lines.size) {
        val raw = lines[cursor]
        val current = raw.trim()
        if (current.isEmpty() || !current.contains('|')) break
        if (current.startsWith(">") || current.startsWith("```")) break
        val cells = splitRow(current)
        // 下一张表的表头/分隔线：结束当前表，交给外层继续解析
        if (isSeparatorCells(cells)) break
        rows += cells
        cursor++
    }
    return ParsedTable(rows, cursor)
}

private fun isSeparatorCells(cells: List<String>): Boolean =
    cells.isNotEmpty() && cells.all { it.matches(Regex("^:?-{3,}:?$")) }

/** 逐层剥掉 `>`（`>>` 嵌套降级为单层，记入证据文件的近似项）。 */
private fun stripQuoteMarks(line: String): String {
    var text = line
    while (true) {
        val match = quotePrefix.find(text) ?: break
        text = text.removeRange(match.range)
        if (text.startsWith(" ")) text = text.substring(1)
    }
    return text
}

private fun splitRow(line: String): List<String> {
    var text = line.trim()
    if (text.startsWith("|")) text = text.substring(1)
    if (text.endsWith("|") && !text.endsWith("\\|")) text = text.dropLast(1)
    val cells = mutableListOf<String>()
    val cell = StringBuilder()
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        when {
            ch == '\\' && i + 1 < text.length && text[i + 1] == '|' -> {
                cell.append('|')
                i += 2
            }
            ch == '|' -> {
                cells += cell.toString().trim()
                cell.clear()
                i++
            }
            else -> {
                cell.append(ch)
                i++
            }
        }
    }
    cells += cell.toString().trim()
    return cells
}

@Composable
private fun TableBlock(rows: List<List<String>>) {
    if (rows.isEmpty()) return
    val colors = LocalDsColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val columns = rows.maxOf { it.size }
    if (columns == 0) return
    val normalized = rows.map { row -> List(columns) { row.getOrElse(it) { "" } } }
    val cellStyle = TextStyle(fontSize = 17.sp, lineHeight = 26.sp, letterSpacing = lst)
    val headerStyle = cellStyle.copy(fontWeight = FontWeight.Medium)
    val border = colors.tableBorder
    val shape = RoundedCornerShape(12.dp)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        val available = maxWidth
        val widths = remember(normalized, cellStyle, measurer, density, available) {
            val desired = (0 until columns).map { col ->
                val textWidth = normalized.maxOf { row ->
                    measurer.measure(AnnotatedString(row[col]), cellStyle).size.width
                }
                (with(density) { textWidth.toDp() } + 16.dp).coerceIn(72.dp, 240.dp)
            }
            val desiredTotal = desired.fold(0.dp) { acc, width -> acc + width }
            if (desiredTotal > 0.dp && desiredTotal < available) {
                val scale = available.value / desiredTotal.value
                desired.map { it * scale }
            } else {
                desired
            }
        }
        val widthsTotal = widths.fold(0.dp) { acc, width -> acc + width }
        val totalWidth = if (widthsTotal < available) available else widthsTotal + 1.dp
        val scrollState = rememberScrollState()
        Box(Modifier.fillMaxWidth().horizontalScroll(scrollState)) {
            Column(
                modifier = Modifier
                    .width(totalWidth)
                    .clip(shape)
                    .background(colors.pageBg)
                    .border(1.dp, border, shape),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(colors.tableBg)
                        .padding(start = 8.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("表格", fontSize = 13.sp, color = colors.codeLabel)
                    Spacer(Modifier.weight(1f))
                    TableToolbarIcon(R.drawable.ic_copy_outline, "复制表格", colors.codeLabel) {
                        clipboard.setText(
                            AnnotatedString(normalized.joinToString("\n") { it.joinToString("\t") }),
                        )
                        DsToast.show("已复制")
                    }
                    Spacer(Modifier.width(8.dp))
                    TableToolbarIcon(R.drawable.ic_download_outline, "导出表格", colors.codeLabel) {
                        if (exportTableCsv(context, normalized)) {
                            DsToast.show("已导出 CSV")
                        } else {
                            DsToast.show("导出失败")
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    TableToolbarIcon(R.drawable.ic_fullscreen_outline, "全屏查看表格", colors.codeLabel) {
                        DsToast.show("全屏查看开发中")
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(border))
                normalized.forEachIndexed { rowIndex, row ->
                    Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                        repeat(columns) { col ->
                            val isHeader = rowIndex == 0
                            Box(
                                modifier = Modifier
                                    .width(widths[col])
                                    .heightIn(min = 44.dp)
                                    .fillMaxHeight()
                                    .background(if (isHeader) colors.tableBg else colors.pageBg)
                                    .drawBehind {
                                        if (col < columns - 1) {
                                            drawRect(
                                                color = border,
                                                topLeft = Offset(size.width - 1.dp.toPx(), 0f),
                                                size = Size(1.dp.toPx(), size.height),
                                            )
                                        }
                                        if (rowIndex < normalized.lastIndex) {
                                            drawRect(
                                                color = border,
                                                topLeft = Offset(0f, size.height - 1.dp.toPx()),
                                                size = Size(size.width, 1.dp.toPx()),
                                            )
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 9.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = inline(row[col], colors.textBody, colors.brand, colors.inlineCodeBg),
                                    style = if (isHeader) headerStyle else cellStyle,
                                    color = colors.textBody,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TableToolbarIcon(iconRes: Int, description: String, tint: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .semantics { contentDescription = description }
            .pointerInput(description) { detectTapGestures { onClick() } },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            colorFilter = ColorFilter.tint(tint),
        )
    }
}

private fun exportTableCsv(context: Context, rows: List<List<String>>): Boolean = runCatching {
    val csv = "\uFEFF" + rows.joinToString("\n") { row -> row.joinToString(",") { escapeCsv(it) } }
    val name = "deepseek_table_${System.currentTimeMillis()}.csv"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "text/csv")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/DeepSeek")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: return false
        context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
        true
    } else {
        val dir = File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
        File(dir, name).writeText(csv, Charsets.UTF_8)
        true
    }
}.getOrDefault(false)

private fun escapeCsv(value: String): String {
    val quoted = value.replace("\"", "\"\"")
    return if (quoted.any { it == ',' || it == '"' || it == '\n' }) "\"$quoted\"" else quoted
}

@Composable
private fun CodeBlock(code: String, language: String, showHeader: Boolean = true, textColor: Color? = null) {
    val colors = LocalDsColors.current
    val clipboard = LocalClipboardManager.current
    // M497/M498：```mermaid 交给图表外壳（官方也是默认图表 + 头部「图表/代码」+ 保存/全屏）
    if (showHeader && language.equals("mermaid", ignoreCase = true)) {
        com.deepseek.android.ui.chat.mermaid.MermaidBlock(code = code) {
            val highlighted = remember(code, language, colors) { CodeHighlight.highlight(code, language, colors) }
            Text(
                text = highlighted,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = textColor ?: colors.textBody,
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            )
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .background(colors.codeBg, RoundedCornerShape(12.dp)),
    ) {
        // 官方有独立头部组件（MarkdownCodeBlockHeader + copyActionModel，见证据文件 §三）
        // M116：官方右侧是「图标 + 复制」一组（official_light.jpg：icon x851-886、文字 x905-968），
        // 组右缘距代码块右边约 16dp；文字 13sp、色同 codeLabel（#7D7F85）。
        // M119：思考块内的代码块没有头部
        if (showHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(start = 12.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
            Box(modifier = Modifier.weight(1f)) {
                if (language.isNotBlank()) {
                    Text(language, fontSize = 12.sp, color = colors.codeLabel)
                }
            }
            // 整组可点：pointerInput 不扩语义边界（M108/M109 结论），desc 取官方 markdown_code_copy_label「代码」
            Row(
                modifier = Modifier
                    .semantics { contentDescription = "代码" }
                    .pointerInput(code) {
                        detectTapGestures {
                            clipboard.setText(AnnotatedString(code))
                            DsToast.show("已复制")
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_copy_outline),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(colors.codeLabel),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "复制",
                    fontSize = 13.sp,
                    // 与图标同为 16sp 行高，避免把头部撑高
                    lineHeight = 16.sp,
                    color = colors.codeLabel,
                )
            }
            }
        }
        // M133：带头部的代码块（正文围栏）走高亮；思考块内围栏（无头部）保持纯色
        val highlighted = androidx.compose.runtime.remember(code, language, showHeader, colors) {
            if (showHeader) CodeHighlight.highlight(code, language, colors) else null
        }
        Text(
            text = highlighted ?: androidx.compose.ui.text.AnnotatedString(code),
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = textColor ?: colors.textBody,
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        )
    }
}

@Composable
private fun QuoteBlock(
    lines: List<String>,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit = 17.sp,
    lineHeight: androidx.compose.ui.unit.TextUnit = 28.sp,
    showCodeHeader: Boolean = true,
) {
    val colors = LocalDsColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .height(IntrinsicSize.Min),
    ) {
        Box(
            modifier = Modifier
                .width(QuoteBarWidth)
                .fillMaxHeight()
                .background(colors.quoteBar, RoundedCornerShape(QuoteBarWidth / 2)),
        )
        Spacer(Modifier.width(QuoteBarGap))
        Column(modifier = Modifier.weight(1f)) {
            ProseLines(lines.joinToString("\n"), color, fontSize, lineHeight, showCodeHeader)
        }
    }
}

/** 逐行渲染：每个源行一段 Text，行高与整段渲染等价，但可以按行套不同字号。 */
@Composable
private fun ProseLines(
    text: String,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit = 17.sp,
    lineHeight: androidx.compose.ui.unit.TextUnit = 28.sp,
    showCodeHeader: Boolean = true,
    chips: List<CitationChip> = emptyList(),
    onChipClick: (String) -> Unit = {},
    /** M437：双击选中的段落（官方双击选整段，不是选词） */
    selectedBlock: String? = null,
    selectedBlockColor: Color = LocalDsColors.current.brandPrimary.copy(alpha = 0.18f),
    onDoubleTapBlock: (String, Float) -> Unit = { _, _ -> },
    /** M462：单击正文 = 取消整段选中（官方行为；这一层的 pointerInput 会吃掉单击，必须自己上报） */
    onTap: () -> Unit = {},
) {
    val colors = LocalDsColors.current
    val base = DsType.body.copy(color = color, fontSize = fontSize, lineHeight = lineHeight)
    val lines = remember(text) { text.split('\n') }
    val lastLine = remember(lines) { lines.indexOfLast { it.isNotBlank() } }
    Column(modifier = Modifier.fillMaxWidth()) {
        lines.forEachIndexed { index, raw ->
            // M433：先按前导空格算缩进层级——嵌套列表（"  - xxx"）以前被当成普通正文，
            // 于是原样显示成「- 」，看起来像黑杠；官方一级是「•」、二级是「◦」并带缩进。
            val leading = raw.length - raw.trimStart(' ').length
            val line = raw.trim()
            if (line.isBlank()) {
                Text(text = " ", style = base, modifier = Modifier.heightIn(min = lineHeight.value.dp))
                return@forEachIndexed
            }
            val nested = leading > 0
            val indentDp = ((leading / 2) * 14).dp
            // M437：官方双击选中的是「整段」——每段自己记位置、自己接双击，选中后用浅蓝底
            var lineTop by remember(index) { mutableStateOf(0f) }
            val isSelected = selectedBlock != null && line == selectedBlock
            // M462：选中态的布局结果用于画两端的蓝色圆点（官方 24dp 圆、位于文字两端外侧）
            var textLayout by remember(line) { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
            val lineModifier = Modifier
                .heightIn(min = lineHeight.value.dp)
                .background(if (isSelected) selectedBlockColor else Color.Transparent)
                .onGloballyPositioned { lineTop = it.positionInRoot().y }
                .pointerInput(line) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onDoubleTap = { onDoubleTapBlock(line, lineTop) },
                    )
                }
                .then(
                    if (isSelected) {
                        Modifier.drawWithContent {
                            drawContent()
                            drawSelectionHandles(textLayout, HandleBlue)
                        }
                    } else {
                        Modifier
                    },
                )
            val onLayout: (androidx.compose.ui.text.TextLayoutResult) -> Unit = { textLayout = it }
            // M494：行内公式走 InlineTextContent 占位（和引用角标同一套机制），文字仍可换行
            val bullets = when {
                line.startsWith("- ") || line.startsWith("* ") -> if (nested) "◦  " else "•  "
                line.matches(Regex("^\\d+[.)]\\s.*")) -> line.substringBefore(' ') + "  "
                else -> ""
            }
            // M625：`bullets` 是**显示**用的标记（"•  " = 3 字符 / "◦  "），却被拿去切**源行**——
            // 源行标记是 "- "（2 字符），用 3 切就会吃掉正文第一个字（"目标路径" → "标路径"）。
            // 有序列表同理：`bullets` = "12.  " 比源标记 "12. " 多一个空格，也会多吃一个字。
            val body = when {
                bullets.isEmpty() -> line
                line.startsWith("- ") || line.startsWith("* ") -> line.substring(2).trimStart()
                line.matches(Regex("^\\d+[.)]\\s.*")) -> line.substringAfter(' ').trimStart()
                else -> line
            }
            val mathLine = rememberInlineMathLine(
                text = body,
                prefix = bullets,
                color = color,
                linkColor = colors.brand,
                inlineCodeBg = colors.inlineCodeBg,
                fontSize = fontSize,
            )
            val inlineContents = chipContent(chips, index == lastLine, onChipClick) + mathLine.second
            when {
                line.startsWith("#### ") -> Heading(4, line.removePrefix("#### "), color, colors.brand, colors.inlineCodeBg, lineModifier, onLayout)
                line.startsWith("### ") -> Heading(3, line.removePrefix("### "), color, colors.brand, colors.inlineCodeBg, lineModifier, onLayout)
                line.startsWith("## ") -> Heading(2, line.removePrefix("## "), color, colors.brand, colors.inlineCodeBg, lineModifier, onLayout)
                line.startsWith("# ") -> Heading(1, line.removePrefix("# "), color, colors.brand, colors.inlineCodeBg, lineModifier, onLayout)
                bullets.isNotEmpty() -> Text(
                    text = mathLine.first.withCitationChips(chips, index == lastLine),
                    style = base,
                    modifier = lineModifier.padding(start = indentDp),
                    inlineContent = inlineContents,
                    onTextLayout = onLayout,
                )
                else -> Text(
                    text = mathLine.first.withCitationChips(chips, index == lastLine),
                    style = base,
                    modifier = lineModifier,
                    inlineContent = inlineContents,
                    onTextLayout = onLayout,
                )
            }
        }
    }
}

/**
 * M462：选中整段后两端的蓝色圆点（官方浅色实测 24dp 圆 / `#6498FC`）。
 *
 * 位置取自官方截图：
 * 左圆 bbox(0,1112)-(64,1176)、右圆 bbox(959,1112)-(1024,1176)，选中行文字 x=68..928；
 * 即圆心在「文字左端 −13dp」「文字右端 +12dp」，纵向在该行中线。
 */
private val HandleBlue = Color(0xFF6498FC)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSelectionHandles(
    layout: androidx.compose.ui.text.TextLayoutResult?,
    color: Color,
) {
    val l = layout ?: return
    if (l.lineCount == 0) return
    val r = 12.dp.toPx()
    val last = l.lineCount - 1
    val startY = (l.getLineTop(0) + l.getLineBottom(0)) / 2f
    val endY = (l.getLineTop(last) + l.getLineBottom(last)) / 2f
    // getLineRight 在这里会返回整行槽宽（多行时和首行相同），取「最后一个可见字符」的水平位置更准
    val endX = l.getHorizontalPosition(l.getLineEnd(last, visibleEnd = true), usePrimaryDirection = true)
    drawCircle(color, r, androidx.compose.ui.geometry.Offset(l.getLineLeft(0) - 13.dp.toPx(), startY))
    drawCircle(color, r, androidx.compose.ui.geometry.Offset(endX + 12.dp.toPx(), endY))
}

/**
 * M425：正文引用角标 —— 官方 CSS `.ds-markdown-cite`：9px/14px、内嵌 0.5px 描边、
 * 圆角 6/6/6/0（贴文字那一角是直角）、上标（position relative; top:-5px）、左右 2px 间距。
 */
data class CitationChip(val number: Int, val url: String)

/** 把角标挂到这一行文字末尾（作为行内内容，不是另起一行）。 */
private fun AnnotatedString.withCitationChips(chips: List<CitationChip>, attach: Boolean): AnnotatedString {
    if (!attach || chips.isEmpty()) return this
    return AnnotatedString.Builder(this).apply {
        chips.forEachIndexed { index, _ ->
            append(" ")
            appendInlineContent(CHIP_ID_PREFIX + index, " ")
        }
    }.toAnnotatedString()
}

private const val CHIP_ID_PREFIX = "cite-chip-"

@Composable
private fun chipContent(
    chips: List<CitationChip>,
    attach: Boolean,
    onChipClick: (String) -> Unit,
): Map<String, InlineTextContent> {
    if (!attach || chips.isEmpty()) return emptyMap()
    return remember(chips) {
        chips.mapIndexed { index, chip ->
            CHIP_ID_PREFIX + index to InlineTextContent(
                // 官方：高 14px、上标，所以贴着行顶部对齐
                Placeholder(width = 17.sp, height = 15.sp, placeholderVerticalAlign = PlaceholderVerticalAlign.TextTop),
                children = {
                    CitationChipView(chip) { onChipClick(chip.url) }
                },
            )
        }.toMap()
    }
}

@Composable
private fun CitationChipView(chip: CitationChip, onClick: () -> Unit) {
    val colors = LocalDsColors.current
    val shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomEnd = 6.dp, bottomStart = 0.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(colors.inlineCodeBg)
            .border(0.5.dp, colors.hairline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = chip.number.toString(),
            fontSize = 10.sp,
            lineHeight = 14.sp,
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun Heading(
    level: Int,
    text: String,
    color: Color,
    linkColor: Color,
    inlineCodeBg: Color,
    /** M462：标题行也要能双击选整段 —— 与正文同一套选中背景/圆点 */
    modifier: Modifier = Modifier,
    onTextLayout: ((androidx.compose.ui.text.TextLayoutResult) -> Unit)? = null,
) {
    // 官方 defaultMarkdownTypography（docs3/text-style.tsv）：h1 23/34/700、h2 21/30/700、h3 19/28/700、h4 17/26/700
    val (size, lineHeight) = when (level) {
        1 -> 23.sp to 34.sp
        2 -> 21.sp to 30.sp
        3 -> 19.sp to 28.sp
        else -> 17.sp to 26.sp
    }
    Text(
        text = inline(text, color, linkColor, inlineCodeBg),
        fontSize = size,
        lineHeight = lineHeight,
        letterSpacing = lst,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = modifier.padding(top = if (level <= 2) 4.dp else 2.dp),
        onTextLayout = onTextLayout ?: {},
    )
}

// color-usage.tsv: accent.b #426EFE @ 链接/强调（chat.md ）
private val LinkBlue = Color(0xFF426EFE)

/** 行内代码底色兜底（浅色 8% 灰）；调用点应传 `DsColors.inlineCodeBg`。 */
private val InlineCodeBgFallback = Color(0x148E9094)

internal fun inline(
    text: String,
    color: Color,
    linkColor: Color = LinkBlue,
    inlineCodeBg: Color = InlineCodeBgFallback,
): AnnotatedString = buildAnnotatedString {
    val pattern = Regex("(\\[[^\\]]+\\]\\([^)]+\\)|`[^`]+`|\\*\\*[^*]+\\*\\*|\\*[^*]+\\*)")
    var cursor = 0
    for (match in pattern.findAll(text)) {
        append(text.substring(cursor, match.range.first))
        val token = match.value
        when {
            token.startsWith("[") -> {
                val close = token.indexOf("](")
                val label = token.substring(1, close)
                val url = token.substring(close + 2, token.length - 1)
                // M681：只有 http/https 才做成可点的链接；javascript:/file:/intent: 只留文字样式
                if (com.deepseek.android.util.Urls.isWebUrl(url)) {
                    withLink(LinkAnnotation.Url(url)) {
                        withStyle(SpanStyle(color = linkColor)) { append(label) }
                    }
                } else {
                    withStyle(SpanStyle(color = linkColor)) { append(label) }
                }
            }
            token.startsWith("`") -> withStyle(
                SpanStyle(fontFamily = FontFamily.Monospace, background = inlineCodeBg),
            ) { append(token.trim('`')) }
            token.startsWith("**") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(token.removePrefix("**").removeSuffix("**"))
            }
            else -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                append(token.trim('*'))
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) append(text.substring(cursor))
}

/** 段落基础样式（供外部复用）。 */
val MarkdownBodyStyle: TextStyle
    get() = TextStyle(fontSize = 17.sp, lineHeight = 28.sp, letterSpacing = lst)

/** 行内公式占位 id 前缀（与引用角标的 `chip-` 区分开）。 */
private const val MathInlineIdPrefix = "math-"

/**
 * M494：一行正文 → 带行内公式的 AnnotatedString + 行内内容表。
 *
 * 定界符按官方 公开说明 的 `micromark-extension-llm-math`（`singleDollarTextMath: true`）：
 * `\(…\)` 与 `$…$`。解析失败时回落成原文（`$…$` 原样显示），不会出现空白洞。
 */
@Composable
internal fun rememberInlineMathLine(
    text: String,
    prefix: String,
    color: Color,
    linkColor: Color,
    inlineCodeBg: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
): Pair<AnnotatedString, Map<String, InlineTextContent>> {
    val segments = remember(text) { MathScanner.splitInline(text) }
    val metrics = rememberMathMetrics()
    val density = LocalDensity.current
    val sizePx = with(density) { fontSize.toPx() }
    val built = remember(segments, sizePx, color, density) {
        var index = 0
        val placeholders = mutableListOf<InlineMathPlaceholder>()
        val builder = AnnotatedString.Builder()
        if (prefix.isNotEmpty()) builder.append(prefix)
        for (segment in segments) {
            when (segment) {
                is MathSegment.Text ->
                    builder.append(inline(segment.text, color, linkColor, inlineCodeBg))
                is MathSegment.Math -> {
                    val box = layoutFormula(segment.tex, metrics, sizePx, MathStyleKind.TEXT)
                    if (box == null) {
                        builder.append(inline("$${segment.tex}$", color, linkColor, inlineCodeBg))
                    } else {
                        val placeholder = measureInlineMath(box, density, MathInlineIdPrefix, index++)
                        placeholders += placeholder
                        builder.appendInlineContent(placeholder.id, "\u200B")
                    }
                }
            }
        }
        builder.toAnnotatedString() to placeholders
    }
    val contents = inlineMathContent(built.second, metrics, color)
    return built.first to contents
}

/** 去掉 <erased> / </erased> 协议标记（官方渲染时不可见）。 */
private fun stripErasedTags(text: String): String =
    text.replace("<erased>", "").replace("</erased>", "")
