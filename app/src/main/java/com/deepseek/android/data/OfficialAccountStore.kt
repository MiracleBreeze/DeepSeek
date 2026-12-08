package com.deepseek.android.data

import android.content.Context

/**
 * M464：官方账号登录态（chat.deepseek.com / platform.deepseek.com）。
 *
 * token 由 WebView 登录官方网页后，从 `localStorage.userToken` 读出（见 [com.deepseek.android.ui.account.WebLoginActivity]）。
 * 只存 token 和拉到的公开资料，**不保存密码**。存放位置是应用私有 SharedPreferences。
 */
class OfficialAccountStore private constructor(context: Context) {

    private val p = context.applicationContext.getSharedPreferences("official_account", Context.MODE_PRIVATE)

    var chatToken: String?
        get() = p.getString("chat_token", null)
        set(v) = p.edit().putString("chat_token", v).apply()

    var chatName: String?
        get() = p.getString("chat_name", null)
        set(v) = p.edit().putString("chat_name", v).apply()

    var chatAvatar: String?
        get() = p.getString("chat_avatar", null)
        set(v) = p.edit().putString("chat_avatar", v).apply()

    var chatMobile: String?
        get() = p.getString("chat_mobile", null)
        set(v) = p.edit().putString("chat_mobile", v).apply()

    var platformToken: String?
        get() = p.getString("platform_token", null)
        set(v) = p.edit().putString("platform_token", v).apply()

    /** M468：上次导入完成的时间（毫秒）。 */
    var lastImportAt: Long
        get() = p.getLong("last_import_at", 0L)
        set(v) = p.edit().putLong("last_import_at", v).apply()

    /** M468：导入所用导出包的服务端生成日期（`deepseek_data-YYYY-MM-DD.zip` 里的日期）。 */
    var lastExportDate: String?
        get() = p.getString("last_export_date", null)
        set(v) = p.edit().putString("last_export_date", v).apply()

    fun clearChat() {
        p.edit().remove("chat_token").remove("chat_name").remove("chat_avatar").remove("chat_mobile").apply()
    }

    fun clearPlatform() {
        p.edit().remove("platform_token").apply()
    }

    companion object {
        @Volatile private var instance: OfficialAccountStore? = null

        fun get(context: Context): OfficialAccountStore =
            instance ?: synchronized(this) {
                instance ?: OfficialAccountStore(context).also { instance = it }
            }
    }
}
