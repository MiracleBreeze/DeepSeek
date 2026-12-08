package com.deepseek.android.notify

import java.util.Locale

/**
 * M680：对话进度通知的**纯文本规则**（无 Android 依赖，可单测）。
 *
 * 这些数字不是装饰：
 * - 字数 = 已生成的**非空白字符数**（中文没有空格，按长度算就是字数；英文按字符算，比按词更保守）；
 * - 计时 = 从点发送到当前时刻，`mm:ss`（超过 1 小时才补小时位）。
 *
 * 通知栏里**不做百分比**：整轮要生成多少字，服务端在收尾前不会告诉我们
 * （`StreamChunk.Usage` 只在收尾下发，见 ChatViewModel 的 usage 分支），编一个假进度不如给真实字数。
 */
object ChatProgressText {

    /** 正文预览最多保留多少个字符（通知栏展开后大约 4 行）。 */
    const val PREVIEW_CHARS = 120

    /** 折叠换行/连续空白，取**尾部**最多 [limit] 个字符（越新的内容越有用），前面补「…」。 */
    fun preview(raw: CharSequence?, limit: Int = PREVIEW_CHARS): String {
        if (raw.isNullOrBlank() || limit <= 0) return ""
        val flat = raw.toString().replace(WHITESPACE, " ").trim()
        if (flat.isEmpty()) return ""
        if (flat.length <= limit) return flat
        var start = flat.length - limit
        // 不要把一个 emoji（代理对）劈成两半：落到低位代理上就往前退一位，宁可多一个字
        if (start > 0 && flat[start].isLowSurrogate()) start -= 1
        return "…" + flat.substring(start).trimStart()
    }

    /** 已生成字数：数非空白字符，不把 markdown 的换行/缩进算进去。 */
    fun charCount(raw: CharSequence?): Int {
        val text = raw?.toString() ?: return 0
        var n = 0
        for (c in text) if (!c.isWhitespace()) n++
        return n
    }

    /** `mm:ss`；到小时才显示 `h:mm:ss`。负数按 0 处理。 */
    fun clock(elapsedMs: Long): String {
        val total = (elapsedMs.coerceAtLeast(0L)) / 1000
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    /**
     * 进度行（通知的 subText）。一个字都还没出来时说明还在思考/首包没到，
     * 不要显示「已生成 0 字」那种让人以为卡住的话。
     */
    fun progressLine(chars: Int, elapsedMs: Long): String =
        if (chars <= 0) {
            "正在思考… · ${clock(elapsedMs)}"
        } else {
            "已生成 ${grouped(chars)} 字 · ${clock(elapsedMs)}"
        }

    /** 收尾行（只在后台时随「回答完成」通知出现）。 */
    fun doneLine(chars: Int, elapsedMs: Long): String =
        "已完成 · ${grouped(chars)} 字 · 用时 ${clock(elapsedMs)}"

    private fun grouped(n: Int): String = String.format(Locale.US, "%,d", n)

    private val WHITESPACE = Regex("\\s+")
}
