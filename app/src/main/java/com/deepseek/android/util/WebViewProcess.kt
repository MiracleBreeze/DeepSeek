package com.deepseek.android.util

import android.app.Application
import android.os.Build
import android.webkit.WebView

/**
 * M683：多进程 WebView 的数据目录隔离。
 *
 * 我们的登录/充值/注销页跑在 `:web` 进程（M464：主进程被注入后 WebView TLS 不可用），
 * 而聊天页的 Mermaid 渲染和应用内网页（HelpActivity）在**主进程**。
 * Android 的 WebView 不允许两个进程共用同一个数据目录（crbug.com/558377），
 * 后创建 WebView 的进程会直接崩：
 *
 * ```
 * RuntimeException: Using WebView from more than one process at once with the same data directory
 *   is not supported. Current process com.deepseek.android, lock owner com.deepseek.android:web
 * ```
 *
 * 解决：每个进程在**第一次创建 WebView 之前**给自己一个数据目录后缀（API 28+）。
 * 用户复现路径：先在「账号管理」里打开过登录页（`:web` 进程活着并持有锁），再回聊天点搜索结果 →
 * 主进程建 WebView → 崩。
 */
object WebViewProcess {

    @Volatile
    private var configured = false

    /** 在 onCreate / WebView 工厂里调用；重复调用无副作用。 */
    fun ensure() {
        if (configured) return
        configured = true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        runCatching {
            WebView.setDataDirectorySuffix(suffixFor(Application.getProcessName().orEmpty()))
        }
    }

    /** 进程名 → WebView 数据目录后缀（纯函数，便于单测）。 */
    fun suffixFor(processName: String): String =
        if (processName.endsWith(":web")) "web" else "main"

    /**
     * API 28 以下没有 [WebView.setDataDirectorySuffix]，两个进程不能同时用 WebView。
     * 这种机型上主进程一律不建 WebView（应用内网页改走系统浏览器、Mermaid 退化为文字提示）。
     */
    fun canUseWebViewInMainProcess(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
}
