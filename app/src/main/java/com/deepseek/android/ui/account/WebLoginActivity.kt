package com.deepseek.android.ui.account

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.deepseek.android.data.OfficialAccountStore
import org.json.JSONObject
import org.json.JSONTokener

/**
 * M464：官方网页登录（chat / 开放平台）。
 *
 * 为什么用 WebView：官方登录端点被 GuestPoW + 请求体加密保护（APK  /  两个集合），
 * 自己实现等于重写一套实测；WebView 里官方 JS 自己算，登录完我们只从 `localStorage.userToken` 取凭证。
 *
 * **必须独立进程 `:web`**：本机 LSPosed 模块注入主进程后会把 X509TrustManager 弄坏，
 * 主进程里 WebView 加载任何 https 都是 ERR_FAILED（`cr_X509Util`）。
 *
 * 用法：`Intent(context, WebLoginActivity::class.java).putExtra("target", "chat" | "platform")`
 */
class WebLoginActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var status: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var target = "platform"
    private var finished = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 多进程 WebView：本进程先隔离数据目录（否则 :web 进程活着时主进程一建 WebView 就崩）
        com.deepseek.android.util.WebViewProcess.ensure()
        // M648：只支持开放平台登录（官方 App 登录已整体移除）
        target = "platform"
        val title = "登录开放平台"
        val startUrl = "https://platform.deepseek.com/sign_in"

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.WHITE)
            setPadding(24, 24, 24, 16)
        }
        bar.addView(Button(this).apply {
            text = "返回"
            setOnClickListener { finish() }
        })
        bar.addView(TextView(this).apply {
            text = title
            textSize = 16f
            setPadding(24, 24, 0, 0)
        })
        status = TextView(this).apply {
            text = "在下方官方页面用手机号登录，登录成功后会自动返回"
            textSize = 11f
            setTextColor(Color.GRAY)
            setPadding(24, 0, 24, 12)
        }
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.userAgentString = null // 手机 UA：平台/聊天都是移动版页面
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    // 登录成功后官方页面会跳到首页；轮询会把 token 抓到
                    schedulePoll()
                }
            }
            loadUrl(startUrl)
        }

        root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(status, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    private fun schedulePoll() {
        if (finished) return
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ poll() }, 800)
    }

    private fun poll() {
        if (finished || isFinishing) return
        web.evaluateJavascript("localStorage.getItem('userToken')") { raw ->
            android.util.Log.i("M464", "poll raw=${raw?.take(80)}")
            val token = parseToken(raw)
            if (token != null) {
                onToken(token)
            } else {
                schedulePoll()
            }
        }
    }

    private fun parseToken(raw: String?): String? {
        if (raw == null || raw == "null") return null
        val value = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull() ?: return null
        val token = runCatching { JSONObject(value).optString("value") }.getOrNull() ?: return null
        return token.takeIf { it.length >= 20 }
    }

    private fun onToken(token: String) {
        finished = true
        handler.removeCallbacksAndMessages(null)
        // 本 Activity 在独立进程 :web，SharedPreferences 跨进程不同步；
        // 所以把 token/资料通过 Intent 结果交回调用方，由主进程落库。
        // M648：不再支持"官方 App 登录"（那是用账号 token 访问 chat.deepseek.com 站内接口，
        // 属于冒用官方客户端身份，已整体移除）。这里只处理开放平台登录。
        if (target != "platform") {
            setResult(RESULT_CANCELED)
            finish()
            return
        }
        val result = Intent().putExtra("target", target).putExtra("token", token)
        runOnUiThread {
            setResult(RESULT_OK, result)
            finish()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
