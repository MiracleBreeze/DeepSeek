package com.deepseek.android.core.backend.official

import com.deepseek.android.data.TonePreset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * M490：公开协议里「身份 + 上下文提醒」的结构。
 * M492：改成由「预设」（[TonePreset]）驱动，用户可以自己调。
 *
 * 约定：
 * - `SYSTEM_PROMPT = "该助手为DeepSeek，由深度求索公司创造。"`
 * - `latest_reminder = "<date>,<weekday>,<location>,<platform>,<language>"`，
 *   日期/星期用本地时区，platform 为 `App`/`Web`，语言是本地语言名。
 */
object OfficialTone {

    const val SYSTEM_PROMPT = "该助手为DeepSeek，由深度求索公司创造。"

    /** 生成 latest_reminder。location 允许为空（实测服务端接受 `2026-11-26,星期四,,App,中文`）。 */
    fun reminder(preset: TonePreset, now: Date = Date()): String {
        val chinese = preset.language != "English"
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
        val weekday = SimpleDateFormat("EEEE", if (chinese) Locale.CHINA else Locale.US).format(now)
        val language = preset.language.ifBlank { if (chinese) "中文" else "English" }
        val platform = preset.platform.ifBlank { "App" }
        return "$date,$weekday,${preset.location},$platform,$language"
    }
}
