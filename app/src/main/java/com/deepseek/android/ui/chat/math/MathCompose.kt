package com.deepseek.android.ui.chat.math

import android.content.res.AssetManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.max

/** 全局只建一次（每个字体只加载一次 Typeface）。 */
private object MathMetricsHolder {
    @Volatile
    private var instance: AndroidMathMetrics? = null

    fun of(assets: AssetManager): AndroidMathMetrics =
        instance ?: synchronized(this) {
            instance ?: AndroidMathMetrics(assets).also { instance = it }
        }
}

@Composable
internal fun rememberMathMetrics(): AndroidMathMetrics {
    val assets = LocalContext.current.assets
    return remember(assets) { MathMetricsHolder.of(assets) }
}

/** 把 [MBox] 画到 Compose 画布上。 */
internal class DrawScopeContext(
    private val metrics: AndroidMathMetrics,
    private val scope: DrawScope,
) : DrawContext {
    override fun glyph(op: MOp.Glyph, originX: Float, baselineY: Float, color: Int) {
        metrics.draw(
            scope.drawContext.canvas.nativeCanvas,
            op.font,
            op.text,
            op.size,
            originX + op.x,
            baselineY + op.baseline,
            color,
            op.scaleX,
            op.scaleY,
        )
    }

    override fun rule(op: MOp.Rule, originX: Float, baselineY: Float, color: Int) {
        metrics.rect(
            scope.drawContext.canvas.nativeCanvas,
            originX + op.x,
            baselineY + op.top,
            originX + op.x + op.width,
            baselineY + op.top + op.height,
            color,
        )
    }
}

/** 解析 + 排版；解析失败返回 null（调用方回落到原文，与官方 demo 的 fallback 一致）。 */
internal fun layoutFormula(
    tex: String,
    metrics: MathMetrics,
    sizePx: Float,
    style: MathStyleKind,
): MBox? {
    val node = TexParser.parse(tex) ?: return null
    val box = MathLayout(metrics, sizePx).layout(node, style)
    if (box.width <= 0f || box.ascent + box.descent <= 0f) return null
    return box
}

/**
 * 块级公式：居中显示；比可用宽度还宽时横向滚动（官方 公开说明 也是
 * `overflow-x: auto`，见 `markdown.css` 的 `.ds-markdown-math.katex-display`）。
 */
@Composable
internal fun MathBlockView(
    tex: String,
    fontSize: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit,
) {
    val metrics = rememberMathMetrics()
    val density = LocalDensity.current
    val sizePx = with(density) { fontSize.toPx() }
    val box = remember(tex, sizePx) { layoutFormula(tex, metrics, sizePx, MathStyleKind.DISPLAY) }
    if (box == null) {
        fallback()
        return
    }
    val colorInt = color.toArgb()
    val widthDp = with(density) { box.width.toDp() }
    val heightDp = with(density) { (box.ascent + box.descent).toDp() }
    // 注意：**不能用 BoxWithConstraints** —— 思考区/消息区用 IntrinsicSize 量高度，
    // SubcomposeLayout 系（BoxWithConstraints、LazyList…）被问 intrinsic 会直接崩
    // （M494 真机踩过：IllegalStateException: Asking for intrinsic measurements…）。
    // 居中交给 Box 的 contentAlignment，超宽时靠 horizontalScroll。
    Box(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.width(widthDp).height(heightDp)) {
            box.draw(DrawScopeContext(metrics, this), 0f, box.ascent, colorInt)
        }
    }
}

/** 行内公式的占位信息（宽、基线上方高度都是 sp）。 */
internal class InlineMathPlaceholder(
    val id: String,
    val box: MBox,
    val widthSp: TextUnit,
    val heightSp: TextUnit,
)

@Composable
internal fun inlineMathContent(
    placeholders: List<InlineMathPlaceholder>,
    metrics: AndroidMathMetrics,
    color: Color,
): Map<String, InlineTextContent> {
    if (placeholders.isEmpty()) return emptyMap()
    val colorInt = color.toArgb()
    val density = LocalDensity.current
    return placeholders.associate { placeholder ->
        placeholder.id to InlineTextContent(
            // 高度只取「基线上方」的部分：底边正好落在文字基线上（官方行内公式同样是基线对齐）
            Placeholder(
                width = placeholder.widthSp,
                height = placeholder.heightSp,
                placeholderVerticalAlign = PlaceholderVerticalAlign.AboveBaseline,
            ),
            children = {
                Canvas(Modifier.fillMaxSize()) {
                    placeholder.box.draw(DrawScopeContext(metrics, this), 0f, size.height, colorInt)
                }
            },
        )
    }
}

/** 给行内公式算占位尺寸（px → sp）。 */
internal fun measureInlineMath(
    box: MBox,
    density: Density,
    idPrefix: String,
    index: Int,
): InlineMathPlaceholder {
    val widthSp = with(density) { ceil(max(box.width, 1f)).toSp() }
    val heightSp = with(density) { ceil(max(box.ascent, 1f)).toSp() }
    return InlineMathPlaceholder("$idPrefix$index", box, widthSp, heightSp)
}
