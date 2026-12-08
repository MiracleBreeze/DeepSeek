package com.deepseek.android.ui.chat.math

import android.content.res.AssetManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.max

/**
 * M494：公式渲染用的字体。
 *
 * **证据**：官方 DeepSeek 当前版（Android）自带 jlatexmath + Computer Modern 字体，
 * 见 `re/.../sources/ru/noties/jlatexmath/JLatexMathInitProvider.java` 与 APK 里的
 * `assets/org/scilab/forge/jlatexmath/fonts/` 目录。我们把同一套 TTF 拷进 `assets/fonts/`
 * （共 160 KB），不引入 jlatexmath 代码（红线：不许用第三方库），排版由本项目自研。
 *
 * 字体里的码位不是 Unicode，而是 TeX 编码（0x20–0x7E + 0xA0–0xC5），
 * 符号名 → 字体 + 码位的对照表由 `tools/gen_math_symbols.py` 从官方 fonts 目录下的
 * map.xml 生成到 [MathSymbols]。
 */
internal enum class MathFont(val asset: String) {
    /** cmr10：数字、标点、直立大写希腊、\mathrm */
    RM("fonts/jlm_cmr10.ttf"),

    /** cmmi10：数学斜体字母、小写希腊、\partial */
    MI("fonts/jlm_cmmi10.ttf"),

    /** cmsy10：二元/关系算符、箭头、\infty、\sqrt */
    SY("fonts/jlm_cmsy10.ttf"),

    /** cmex10：大算符（∑ ∫ ∏）、大帽子 */
    EX("fonts/jlm_cmex10.ttf"),

    /** msam10：AMS 符号 */
    AM("fonts/jlm_msam10.ttf"),

    /** msbm10：\mathbb 黑板体 */
    BB("fonts/jlm_msbm10.ttf"),

    /** cmbx10：\mathbf */
    BF("fonts/jlm_cmbx10.ttf"),
}

/** 排版需要的度量。JVM 单测用假实现（见 `MathLayoutTest`），真机用 [AndroidMathMetrics]。 */
internal interface MathMetrics {
    /** 一个字形的前进宽度（px）。 */
    fun advance(font: MathFont, code: Int, size: Float): Float

    /** 字形墨迹在基线上方的高度（px，≥0）。 */
    fun ascent(font: MathFont, code: Int, size: Float): Float

    /** 字形墨迹在基线下方的高度（px，≥0）。 */
    fun descent(font: MathFont, code: Int, size: Float): Float

    /** 系统字体里一段文字（`\text{}` 里的中文等）的宽度。 */
    fun textAdvance(text: String, size: Float): Float

    /** 系统字体里一段文字的墨迹高度。 */
    fun textInk(text: String, size: Float): Pair<Float, Float>

    /** x 高度（px），用来定轴高与上下标位置。 */
    fun xHeight(size: Float): Float

    /** 分数线/根号横线的厚度（px）。 */
    fun rule(size: Float): Float

    /** 数学轴高度（px）：分数线、大算符、\left( 的垂直中心都对齐到它。 */
    fun axis(size: Float): Float
}

/**
 * 真机实现：每个 (字体, 字号) 一个 [Paint]，度量直接问 Skia。
 *
 * 字号会被量化到 0.25px，避免流式过程中每个标点都新建 Paint。
 */
internal class AndroidMathMetrics(assets: AssetManager) : MathMetrics {

    private val typefaces: Map<MathFont, Typeface> = MathFont.entries.associateWith {
        runCatching { Typeface.createFromAsset(assets, it.asset) }.getOrElse { Typeface.SERIF }
    }

    private val paints = HashMap<Long, Paint>()
    private val systemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isSubpixelText = true
        textSize = 16f
    }
    private val rect = android.graphics.Rect()

    /** 取（或建）一支笔；[font] 为 null 表示系统字体（`\text{中文}` 用）。 */
    fun paint(font: MathFont?, size: Float, color: Int? = null): Paint {
        val quantized = (size * 4f).toInt().coerceAtLeast(1)
        val key = ((font?.ordinal ?: 99).toLong() shl 40) or quantized.toLong()
        val p = paints.getOrPut(key) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                isSubpixelText = true
                textSize = quantized / 4f
                typeface = if (font != null) typefaces.getValue(font) else Typeface.SERIF
            }
        }
        if (color != null) p.color = color
        return p
    }

    private fun str(code: Int): String = String(Character.toChars(code))

    override fun advance(font: MathFont, code: Int, size: Float): Float =
        paint(font, size).measureText(str(code))

    override fun ascent(font: MathFont, code: Int, size: Float): Float {
        val p = paint(font, size)
        val s = str(code)
        p.getTextBounds(s, 0, s.length, rect)
        return max(0f, -rect.top.toFloat())
    }

    override fun descent(font: MathFont, code: Int, size: Float): Float {
        val p = paint(font, size)
        val s = str(code)
        p.getTextBounds(s, 0, s.length, rect)
        return max(0f, rect.bottom.toFloat())
    }

    override fun textAdvance(text: String, size: Float): Float {
        systemPaint.textSize = size
        return systemPaint.measureText(text)
    }

    override fun textInk(text: String, size: Float): Pair<Float, Float> {
        systemPaint.textSize = size
        systemPaint.getTextBounds(text, 0, text.length, rect)
        // 系统字体用行高兜底：墨迹框对纯空格/标点会返回空盒，撑不起行高
        val fm = systemPaint.fontMetrics
        return max(-rect.top.toFloat(), -fm.ascent * 0.78f) to max(rect.bottom.toFloat(), 0.06f * size)
    }

    override fun xHeight(size: Float): Float = ascent(MathFont.MI, 'x'.code, size)

    override fun rule(size: Float): Float = max(1f, size * 0.045f)

    override fun axis(size: Float): Float = size * 0.25f

    /** 直接把字形画到画布上；[scaleX]/[scaleY] 用来拉伸根号、大括号与宽帽子。 */
    fun draw(
        canvas: Canvas,
        font: MathFont?,
        text: String,
        size: Float,
        x: Float,
        baseline: Float,
        color: Int,
        scaleX: Float = 1f,
        scaleY: Float = 1f,
    ) {
        val p = paint(font, size, color)
        p.textSize = size
        if (scaleX == 1f && scaleY == 1f) {
            canvas.drawText(text, x, baseline, p)
        } else {
            canvas.save()
            canvas.scale(scaleX, scaleY, x, baseline)
            canvas.drawText(text, x, baseline, p)
            canvas.restore()
        }
    }

    /** 画矩形（分数线、根号横线、\overline）。 */
    fun rect(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, color: Int) {
        systemPaint.color = color
        canvas.drawRect(left, top, right, bottom, systemPaint)
    }
}
