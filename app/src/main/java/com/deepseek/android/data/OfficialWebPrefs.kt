package com.deepseek.android.data

import android.content.Context

/**
 * M472：只给 `:web` 进程写的轻量偏好（目前只有「官方页面提示已展示」）。
 *
 * 为什么单独一个文件：Android 的 SharedPreferences **不支持多进程**——每个进程各自缓存一份，
 * 谁写谁把整份文件按自己的缓存重写。实测 :web 进程写一个标记时，把主进程后来写入的 `chat_token`
 * 等键**覆盖没了**（账号页从「已登录」变回「未登录」）。所以 :web 进程只写自己的文件，
 * 主进程的 `OfficialAccountStore` 不受影响。
 */
class OfficialWebPrefs(context: Context) {

    private val p = context.getSharedPreferences("official_web", Context.MODE_PRIVATE)

    /** 充值/用量页的「官方页面」提示是否已展示过。 */
    var officialPageNoticeShown: Boolean
        get() = p.getBoolean("official_page_notice", false)
        set(v) = p.edit().putBoolean("official_page_notice", v).apply()

    companion object {
        fun get(context: Context): OfficialWebPrefs = OfficialWebPrefs(context)
    }
}
