package com.deepseek.android.data

import android.content.Context

class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("dsgoog_settings", Context.MODE_PRIVATE)

    /**
     * M545：**高级功能开关**（默认关闭 = 普通模式）。
     *
     * 普通模式只保留"原汁原味"的官方功能：API Key、账号、数据、外观、字体、音色、关于。
     * 打开后才会出现「第三方接口 / 预设 / 上下文管理」，以及对话里的「查看摘要 / 立即压缩」。
     * 「上下文用量」不受此开关影响（官方 App 本来就有）。
     */
    var advancedMode: Boolean
        get() = prefs.getBoolean("advanced_mode", false)
        set(v) = prefs.edit().putBoolean("advanced_mode", v).apply()

    /** M545：首启向导是否已完成（普通模式第一次打开要走一遍：欢迎 → 填 API Key → 完成）。 */
    /** M650：首次进入的引导 + 免责声明是否已同意（只出现一次）。 */
    var introAccepted: Boolean
        get() = prefs.getBoolean("intro_accepted", false)
        set(v) = prefs.edit().putBoolean("intro_accepted", v).apply()

    /** M663：首页空态的 3 个新手提示是否已用过（用过/点过就永不再显示）。 */
    var tipsDone: Boolean
        get() = prefs.getBoolean("tips_done", false)
        set(v) = prefs.edit().putBoolean("tips_done", v).apply()

    var onboardingDone: Boolean
        get() = prefs.getBoolean("onboarding_done", false)
        set(v) = prefs.edit().putBoolean("onboarding_done", v).apply()

    /**
     * M545：**老用户迁移** —— 这个版本之前装过（已经有 API Key / 预设 / 会话）的人，
     * 说明在用高级功能，直接置为高级模式，不让他们突然"功能消失"。
     *
     * 只跑一次（`advanced_mode_migrated`）。
     */
    fun migrateAdvancedModeOnce(hasLegacyUsage: Boolean) {
        if (prefs.getBoolean("advanced_mode_migrated", false)) return
        if (hasLegacyUsage) prefs.edit().putBoolean("advanced_mode", true).apply()
        prefs.edit()
            .putBoolean("advanced_mode_migrated", true)
            .putBoolean("onboarding_done", true)   // 老用户不再走首启向导
            .apply()
    }

    /** M527：上一次显示「时段问候」的日期（yyyy-MM-dd）。当天首次打开用时段问候，之后用「欢迎回来」。 */
    var lastGreetingDate: String
        get() = prefs.getString("last_greeting_date", "") ?: ""
        set(v) = prefs.edit().putString("last_greeting_date", v).apply()

    /** M532：上下文窗口（tokens）。公开 API 的窗口查不到 → 用户可调，默认 64000。 */
    var contextWindowTokens: Int
        get() = prefs.getInt("context_window_tokens", 64_000)
        set(v) = prefs.edit().putInt("context_window_tokens", v).apply()

    /** M607：**在对话中使用 MCP 工具**（默认关）。开启后主对话的那一轮走 MCP 工具循环（非流式）。 */
    var mcpInChat: Boolean
        get() = prefs.getBoolean("mcp_in_chat", false)
        set(v) = prefs.edit().putBoolean("mcp_in_chat", v).apply()

    /** M680：通知栏实时对话进度（默认开；Android 13+ 还需要系统通知权限）。 */
    var chatProgressNotify: Boolean
        get() = prefs.getBoolean("chat_progress_notify", true)
        set(v) = prefs.edit().putBoolean("chat_progress_notify", v).apply()

    /** M680：通知权限是否已经问过一次（只在首次发送时问，拒绝后不再骚扰；设置页还能手动再开）。 */
    var notifyPermissionAsked: Boolean
        get() = prefs.getBoolean("notify_permission_asked", false)
        set(v) = prefs.edit().putBoolean("notify_permission_asked", v).apply()

    /** M682：启动时静默检查更新（默认开；24 小时最多查一次，失败不提示）。 */
    var autoCheckUpdate: Boolean
        get() = prefs.getBoolean("auto_check_update", true)
        set(v) = prefs.edit().putBoolean("auto_check_update", v).apply()

    /** M682：上次静默检查的时间（毫秒时间戳），用来做 24 小时节流。 */
    var lastUpdateCheckAt: Long
        get() = prefs.getLong("last_update_check_at", 0L)
        set(v) = prefs.edit().putLong("last_update_check_at", v).apply()

    /** M682：用户点过「跳过」的版本（versionCode）——同一个版本不再提示，下个版本照常提示。 */
    var skippedUpdateCode: Int
        get() = prefs.getInt("skipped_update_code", 0)
        set(v) = prefs.edit().putInt("skipped_update_code", v).apply()

    /** M532：是否自动压缩长对话。 */
    var autoCompact: Boolean
        get() = prefs.getBoolean("auto_compact", true)
        set(v) = prefs.edit().putBoolean("auto_compact", v).apply()

    var themeMode: String
        get() = prefs.getString("theme_mode", "system") ?: "system"
        set(value) = prefs.edit().putString("theme_mode", value).apply()    // M490: official-tone mode for the API path (system prompt + latest_reminder + anthropic/messages)
    // M491: 默认开启（用户要求把官方风格做成默认）
    var officialTone: Boolean
        get() = prefs.getBoolean("official_tone", true)
        set(value) = prefs.edit().putBoolean("official_tone", value).apply()

    /** 朗读音色 id：官方 4 个音色 shell/wave/star/tide（旧值 stella 迁移到 shell）。 */
    /**
     * 朗读音色 id（官方 id：mira/echo/stella/tide）。
     *
     * 2026-11-20：官方 4 音色里只有 stella（海星）/ tide（暗潮）能真正合成任意文本——公共 `/v1/tools/tts`
     * 只认这两个，官方内部服务是 message_id 绑定（读官方后端消息）。mira/echo 在设置页标「官方暂未开放」，
     * 这里把旧值（shell/wave/star 以及 mira）统一回落到 stella，避免选中一个不可用的音色。
     */
    var voiceId: String
        get() {
            val saved = prefs.getString("voice_id", "stella") ?: "stella"
            return when (saved) {
                "tide" -> "tide"
                "stella" -> "stella"
                // 旧占位 id（shell=贝壳、wave=白浪、star=海星）与目前不可用的 mira/echo
                else -> "stella"
            }
        }
        set(value) = prefs.edit().putString("voice_id", value).apply()

    /** 通话设置弹层里的「智能搜索」开关（官方 call/update 的 search_enabled）。 */
    var callSearchEnabled: Boolean
        get() = prefs.getBoolean("call_search_enabled", true)
        set(value) = prefs.edit().putBoolean("call_search_enabled", value).apply()

    var readAloudAuto: Boolean
        get() = prefs.getBoolean("read_aloud_auto", false)
        set(value) = prefs.edit().putBoolean("read_aloud_auto", value).apply()

    /** 字体大小档位 0..6（7 档，默认 2=标准）；配合 fontFollowSystem 使用。 */
    var fontSizeStep: Int
        get() = prefs.getInt("font_size_step_v2", 2)
        set(value) = prefs.edit().putInt("font_size_step_v2", value).apply()

    /** 跟随系统字体大小；官方“字体大小”页默认开启。 */
    var fontFollowSystem: Boolean
        get() = prefs.getBoolean("font_follow_system", true)
        set(value) = prefs.edit().putBoolean("font_follow_system", value).apply()

    /** 思考内容自动折叠（设置→个性化）。 */
    var autoFoldThinking: Boolean
        get() = prefs.getBoolean("auto_fold_thinking", true)
        set(value) = prefs.edit().putBoolean("auto_fold_thinking", value).apply()

    /** 界面语言：system / zh / en（官方完整语言表是 Android per-app language，clone 暂只内置中英）。 */
    var language: String
        get() = prefs.getString("language", "system") ?: "system"
        set(value) = prefs.edit().putString("language", value).apply()

    /** 出生年月（设置→账号管理→未成年人模式，本地保存，用于年龄判断）。 */
    var birthYear: Int
        get() = prefs.getInt("birth_year", 2000)
        set(value) = prefs.edit().putInt("birth_year", value).apply()

    var birthMonth: Int
        get() = prefs.getInt("birth_month", 1)
        set(value) = prefs.edit().putInt("birth_month", value).apply()

    /** 数据用于优化体验（设置→数据管理，官方默认开启）。 */
    var dataForOptimization: Boolean
        get() = prefs.getBoolean("data_for_optimization", true)
        set(value) = prefs.edit().putBoolean("data_for_optimization", value).apply()
}