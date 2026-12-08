package com.deepseek.android.ui.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import java.io.FileOutputStream
import com.deepseek.android.R

/**
 * 分享图片生成（官方实测 `re/r67_official_share_image.png` / `re/r69_official_preview_final.png`）：
 * - 白底，顶部左侧鲸鱼 logo + 「deepseek」字标
 * - 之后依次是：用户气泡（右对齐、浅蓝底、大圆角）→「已思考（用时 n 秒）›」行 → 回答正文
 * - 一条细分隔线 → 左下「扫码继续聊」+「回答由 AI 生成，仅供参考」，右下 **二维码**
 *
 * 尺寸口径（M76 修正）：图片宽度取 **800px = 291dp**（即预览卡片宽度），这样在预览层里 1:1 显示，
 * 字号可直接用官方 `ShareViewDefaults` 的值：正文 17sp、扫码提示 14sp/500、免责 12sp。
 * 之前用 1080px 宽 + 26–46px 字，实际显示时被缩小到 0.65 倍，文字明显偏小。
 *
 * clone **不生成二维码**（官方二维码编码的是服务端签发的分享链接，clone 无分享服务端），右下留白。
 */
object ShareImage {

    private const val W = 800
    private const val PAD = 44
    private const val CONTENT_W = W - PAD * 2

    /** 屏幕密度 2.75 px/dp（与 App 内 DS_UI_SCALE 一致）。 */
    private const val DENSITY = 2.75f

    private fun sp(v: Float) = v * DENSITY

    data class Block(val question: String, val answer: String, val think: String? = null)

    fun render(context: Context, title: String, blocks: List<Block>): File {
        val wordmarkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#426EFE")
            textSize = sp(17f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = -0.02f
        }
        val bubblePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#191B23")
            textSize = sp(17f)
        }
        val thinkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7D7F85")
            textSize = sp(13f)
        }
        val answerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#191B23")
            textSize = sp(17f)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8A8C90")
            textSize = sp(14f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val disclaimerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B0B2B6")
            textSize = sp(12f)
        }

        val logoHeight = 66
        // chat_welcome_logo 是矢量 XML，BitmapFactory 解不出来，必须用 Drawable 绘制
        val logo = runCatching {
            androidx.core.content.ContextCompat.getDrawable(context, R.drawable.chat_welcome_logo)
        }.getOrNull()

        val bubbleMaxW = (CONTENT_W * 0.72f).toInt()
        data class Part(
            val bubble: StaticLayout,
            val think: StaticLayout?,
            val answer: StaticLayout,
        )
        val parts = blocks.map { b ->
            Part(
                bubble = layout(b.question, bubblePaint, bubbleMaxW),
                think = b.think?.takeIf { it.isNotBlank() }?.let { layout(it, thinkPaint, CONTENT_W) },
                answer = layout(b.answer, answerPaint, CONTENT_W),
            )
        }

        var h = PAD + logoHeight + 44
        parts.forEach { p ->
            // 气泡实际高度 = 文本高度 + 上下内边距 38（之前漏算这 38，导致多段会话时底部被裁）
            h += p.bubble.height + 38 + 55
            p.think?.let { h += it.height + 22 }
            h += p.answer.height + 60
        }
        val footerLine = layout("扫码继续聊", footerPaint, CONTENT_W)
        val disclaimerLine = layout("回答由 AI 生成，仅供参考", disclaimerPaint, CONTENT_W)
        h += 1 + 33 + footerLine.height + 8 + disclaimerLine.height + PAD + 22

        val bmp = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        var y = PAD.toFloat()
        // 顶部 logo：鲸鱼图标 + 官方字标矢量（M176：原用 17sp 文本绘制，比官方字标窄 30%+）
        val wordmark = runCatching {
            androidx.core.content.ContextCompat.getDrawable(context, R.drawable.deepseek_logo_title)
        }.getOrNull()
        logo?.let {
            val lw = (it.intrinsicWidth.toFloat() / it.intrinsicHeight * logoHeight).toInt()
            it.setBounds(PAD, y.toInt(), PAD + lw, y.toInt() + logoHeight)
            it.draw(canvas)
            wordmark?.let { wm ->
                val wmH = (logoHeight * 0.83f).toInt()
                val wmW = (wm.intrinsicWidth.toFloat() / wm.intrinsicHeight * wmH).toInt()
                val top = y.toInt() + (logoHeight - wmH) / 2
                wm.setBounds(PAD + lw + 12, top, PAD + lw + 12 + wmW, top + wmH)
                wm.draw(canvas)
            }
        }
        y += logoHeight + 44

        parts.forEach { p ->
            // 用户气泡：右对齐、浅蓝底、圆角
            val bubbleW = p.bubble.width + 56
            val bubbleH = p.bubble.height + 38
            val left = (W - PAD - bubbleW).toFloat()
            val rect = RectF(left, y, left + bubbleW, y + bubbleH)
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EDF3FE") }
            canvas.drawRoundRect(rect, 40f, 40f, bg)
            canvas.save()
            canvas.translate(left + 28, y + 19)
            p.bubble.draw(canvas)
            canvas.restore()
            y += bubbleH + 55

            p.think?.let { t ->
                canvas.save()
                canvas.translate(PAD.toFloat(), y)
                t.draw(canvas)
                canvas.restore()
                y += t.height + 22
            }

            canvas.save()
            canvas.translate(PAD.toFloat(), y)
            p.answer.draw(canvas)
            canvas.restore()
            y += p.answer.height + 60
        }

        // 分隔线 + 页脚
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EDEDED") }
        canvas.drawRect(PAD.toFloat(), y, (W - PAD).toFloat(), y + 1f, line)
        y += 33

        canvas.save()
        canvas.translate(PAD.toFloat(), y)
        layout("扫码继续聊", footerPaint, CONTENT_W).draw(canvas)
        canvas.restore()
        y += footerLine.height + 8

        canvas.save()
        canvas.translate(PAD.toFloat(), y)
        layout("回答由 AI 生成，仅供参考", disclaimerPaint, CONTENT_W).draw(canvas)
        canvas.restore()

        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "share_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }

    private fun layout(text: String, paint: TextPaint, width: Int): StaticLayout {
        val clean = stripMarkdown(text)
        return StaticLayout.Builder.obtain(clean, 0, clean.length, paint, width.coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(8f, 1f)
            .setIncludePad(false)
            .build()
    }

    /**
     * 分享图是纯文本渲染，直接画会带出 Markdown 记号（实测出现 `**2026年5月7日**`）。
     * 这里只做保守清理：粗体/斜体/行内代码标记、行首 # 和 >。
     */
    internal fun stripMarkdown(text: String): String = text
        .replace("**", "")
        .replace("__", "")
        .replace("`", "")
        .replace(Regex("(?m)^#{1,6}\\s*"), "")
        .replace(Regex("(?m)^>\\s*"), "")
}
