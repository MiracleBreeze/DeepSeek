package com.deepseek.android.util

/**
 * M681：链接白名单。
 *
 * 聊天里的链接有三个来源，**都不能当可信输入**：
 * 1. 模型的 markdown 正文（`[文字](链接)`）；
 * 2. 服务端下发的引用 / 搜索结果 / 打开网页的 URL；
 * 3. 用户导入的历史归档（第三方 zip，里面的 URL 可以任意伪造）。
 *
 * 这些链接最后都会进 WebView（应用内打开）或交给系统的 UriHandler。只放行 http/https，
 * `javascript:` / `file:` / `content:` / `intent:` 一律不打开 —— 这也是同类客户端的通行做法。
 *
 * 故意不引 `android.net.Uri`/`java.net.URI`：只要 scheme 对不对，手写判断不会因为
 * 中文域名、空格、未编码字符而误判成"不是网页链接"（那会让正常链接点不开）。
 */
object Urls {

    /** 是不是可以安全交给 WebView / 浏览器的网页地址。 */
    fun isWebUrl(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val text = value.trim()
        val colon = text.indexOf(':')
        if (colon <= 0) return false
        // scheme 只可能是 [A-Za-z][A-Za-z0-9+.-]*，这里只关心前几位
        val scheme = text.substring(0, colon).lowercase()
        if (scheme != "http" && scheme != "https") return false
        // 光有 "https:" 不算，后面必须有东西（避免 "https:" 这种半截串被丢进 WebView）
        return text.length > colon + 1
    }
}
