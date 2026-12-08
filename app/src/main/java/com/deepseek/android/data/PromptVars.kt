package com.deepseek.android.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * M519：预设里的**变量替换**。
 *
 * 支持的占位符（大小写不敏感）：
 * - `{{char}}`    助手名字（如「小深」）
 * - `{{user}}`    用户名字（如「主人」）
 * - `{{date}}`    yyyy-MM-dd
 * - `{{time}}`    HH:mm
 * - `{{weekday}}` 星期X（中文）/ Monday（英文）
 * - `{{datetime}}` yyyy-MM-dd HH:mm
 *
 * 未知占位符**原样保留**（便于用户自己写模板时不被吞掉）。
 * `{{` 转义：写 `\{{` 会输出字面量 `{{`。
 */
object PromptVars {

    fun expand(
        text: String,
        charName: String = "DeepSeek",
        userName: String = "用户",
        now: Date = Date(),
        locale: Locale = Locale.getDefault(),
    ): String {
        if (text.isEmpty() || !text.contains("{{")) return text
        val chinese = locale.language.startsWith("zh")
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
        val time = SimpleDateFormat("HH:mm", Locale.US).format(now)
        val weekday = SimpleDateFormat("EEEE", if (chinese) Locale.CHINA else Locale.US).format(now)

        val sb = StringBuilder(text.length + 32)
        var i = 0
        while (i < text.length) {
            // 转义：\{{ → 字面量 {{
            if (text.startsWith("\\{{", i)) {
                sb.append("{{")
                i += 3
                continue
            }
            if (text.startsWith("{{", i)) {
                val end = text.indexOf("}}", i + 2)
                if (end > 0) {
                    val key = text.substring(i + 2, end).trim().lowercase(Locale.US)
                    val value = when (key) {
                        "char", "char_name" -> charName
                        "user", "user_name" -> userName
                        "date" -> date
                        "time" -> time
                        "weekday" -> weekday
                        "datetime" -> "$date $time"
                        else -> null
                    }
                    if (value != null) {
                        sb.append(value)
                        i = end + 2
                        continue
                    }
                }
            }
            sb.append(text[i])
            i++
        }
        return sb.toString()
    }
}
