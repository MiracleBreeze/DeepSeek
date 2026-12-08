package com.deepseek.android.ui.account

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView

/**
 * M472：真正退出「开放平台」。
 *
 * 只清本地 token 是假退出——WebView 里的平台会话还在，下次打开用量/充值页会被自动回填成已登录。
 * 这里在 `:web` 进程里加载 platform 域，执行 `localStorage.clear()` + `sessionStorage.clear()`，
 * 再 `removeAllCookies()`（WebView 的 cookie 是 App 级共享的），完成后 `RESULT_OK` 返回，
 * 调用方再清本地存的 platformToken。
 */
class PlatformLogoutActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var web: WebView
    private var done = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 多进程 WebView：本进程先隔离数据目录（否则 :web 进程活着时主进程一建 WebView 就崩）
        com.deepseek.android.util.WebViewProcess.ensure()
        val label = TextView(this).apply {
            text = "正在退出开放平台…"
            textSize = 14f
            setTextColor(Color.GRAY)
            setPadding(48, 200, 48, 0)
        }
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    Log.i(TAG, "page finished: $url")
                    clearPlatformSession()
                }
            }
            loadUrl("https://platform.deepseek.com/")
        }
        val root = FrameLayout(this).apply { setBackgroundColor(Color.WHITE) }
        root.addView(label)
        root.addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1))
        setContentView(root)
        // 兜底：12 秒后无论如何收尾
        handler.postDelayed({
            Log.w(TAG, "timeout, finishing anyway")
            finishOk()
        }, 12_000)
    }

    private fun clearPlatformSession() {
        if (done) return
        Log.i(TAG, "clearing localStorage/cookies")
        web.evaluateJavascript(
            "try{localStorage.clear();sessionStorage.clear();}catch(e){};'ok'",
        ) { v ->
            Log.i(TAG, "js cleared: $v")
            val cm = CookieManager.getInstance()
            cm.removeAllCookies {
                Log.i(TAG, "cookies cleared, left=" + cm.getCookie("https://platform.deepseek.com"))
                cm.flush()
                finishOk()
            }
        }
    }

    private fun finishOk() {
        if (done) return
        done = true
        runOnUiThread {
            setResult(RESULT_OK)
            finish()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PlatformLogout"
    }
}
