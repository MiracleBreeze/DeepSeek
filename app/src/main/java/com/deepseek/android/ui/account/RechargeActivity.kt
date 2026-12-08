package com.deepseek.android.ui.account

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

/**
 * M464/M469：App 内打开官方「充值」「用量」页。
 *
 * - 充值（`/top_up`）：桌面 UA，点「去支付」出官方支付宝/微信二维码（用户截屏后从相册扫码）；
 * - 用量（`/usage`）：手机 UA，官方用量信息页（充值余额/累计消费/按天/按 Key）。
 *
 * M469b：去掉我们自己加的那条「返回 + 标题 + 提示」工具栏，同时**隐藏官方页面自带的 header**
 * （`<header>` 里的 deepseek logo + 汉堡）和顶部蓝色更新公告，让页面看起来像我们 App 的一部分。
 * 返回用系统返回键/手势。
 *
 * 必须跑在独立进程 `:web`（主进程 WebView 被 LSPosed 注入搞坏 TLS，见 WebLoginActivity 注释）。
 */
class RechargeActivity : Activity() {

    private lateinit var web: WebView
    private val handler = Handler(Looper.getMainLooper())
    private var resultSet = false
    /** M471：当前是否已经切到桌面 UA（用量页里点「去充值」时要换成 PC 收银台，否则是手机端跳转） */
    private var desktopNow = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 多进程 WebView：本进程先隔离数据目录（否则 :web 进程活着时主进程一建 WebView 就崩）
        com.deepseek.android.util.WebViewProcess.ensure()
        val path = intent?.getStringExtra("path") ?: "/top_up"
        val isUsage = path.contains("usage")
        val desktop = intent?.getBooleanExtra("pc", !isUsage) == true
        desktopNow = desktop

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.userAgentString = if (desktop) {
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
            } else {
                null
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean {
                    // M471：用量页（手机 UA）里点「去充值」→ 换成桌面 UA 重新加载，才会出现带二维码的 PC 收银台
                    if (!desktopNow && request.url.toString().contains("/top_up")) {
                        switchToDesktop(request.url.toString())
                        return true
                    }
                    return false
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    // 隐藏官方 header / 公告，让页面像我们 App 的一部分
                    view?.evaluateJavascript(HIDE_HEADER_JS, null)
                    maybeSwitchToDesktop(url)
                    // 未登录时平台会跳到 sign_in：等用户登录完再回来
                    schedulePoll()
                }
            }
            loadUrl("https://platform.deepseek.com$path")
        }

        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        val topPad = if (resId > 0) resources.getDimensionPixelSize(resId) else 0
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.WHITE)
            setPadding(0, topPad, 0, 0)
        }
        root.addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)

        // M470：第一次打开时说明「这是官方页面、钱和账单都不经我们手」，避免误会
        // M472：标记写独立文件（:web 进程写主进程的 prefs 会把登录态覆盖掉）
        val store = com.deepseek.android.data.OfficialWebPrefs.get(this)
        if (!store.officialPageNoticeShown) {
            android.app.AlertDialog.Builder(this)
                .setTitle("这是 DeepSeek 官方页面")
                .setMessage(
                    "充值、余额、用量、账单与发票都由 DeepSeek 官方提供并处理，" +
                        "支付也在官方收银台完成；本应用只提供入口，不参与支付、不经手资金。",
                )
                .setPositiveButton("知道了") { d, _ -> d.dismiss() }
                .setOnDismissListener { store.officialPageNoticeShown = true }
                .show()
        }
    }

    private fun schedulePoll() {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ poll() }, 1000)
    }

    /** SPA 里 pushState 不会触发 shouldOverrideUrlLoading，轮询时再兜一次。 */
    private fun maybeSwitchToDesktop(url: String?) {
        if (!desktopNow && url != null && url.contains("/top_up")) switchToDesktop(url)
    }

    private fun switchToDesktop(url: String) {
        if (desktopNow) return
        desktopNow = true
        web.settings.userAgentString =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        web.loadUrl(url)
    }

    private fun poll() {
        if (isFinishing) return
        val url = web.url ?: ""
        maybeSwitchToDesktop(url)
        val target = "https://platform.deepseek.com" + (intent?.getStringExtra("path") ?: "/top_up")
        web.evaluateJavascript("localStorage.getItem('userToken')") { raw ->
            val loggedIn = raw != null && raw != "null" && raw.length > 40
            val onSignIn = url.contains("/sign_in")
            // 把网页会话里的平台 token 带回主进程，账号页据此显示「已登录开放平台」
            if (loggedIn && !resultSet) {
                resultSet = true
                val token = runCatching {
                    org.json.JSONObject(org.json.JSONTokener(raw).nextValue().toString()).optString("value")
                }.getOrNull()
                if (!token.isNullOrEmpty()) {
                    setResult(RESULT_OK, android.content.Intent().putExtra("platform_token", token))
                }
            }
            if (loggedIn && onSignIn) {
                web.loadUrl(target)
            } else {
                schedulePoll()
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        /**
         * M469b：隐藏官方页面的 header（`<header>`，里面是 deepseek logo + 汉堡）和顶部蓝色更新公告。
         * 公告不是稳定 class，按「顶部 + 含『已更新至』」特征识别。
         */
        private const val HIDE_HEADER_JS = """
            (function(){
              if (document.getElementById('ds-hide-top')) return;
              var s = document.createElement('style');
              s.id = 'ds-hide-top';
              s.textContent = 'header{display:none!important}';
              (document.head || document.documentElement).appendChild(s);
              var nodes = document.querySelectorAll('div');
              for (var i = 0; i < nodes.length; i++) {
                var d = nodes[i];
                var r = d.getBoundingClientRect();
                var t = (d.innerText || '').trim();
                if (r.top < 260 && r.height > 40 && r.height < 260 && t.indexOf('\u5df2\u66f4\u65b0\u81f3') >= 0) {
                  d.style.display = 'none';
                }
              }
              window.scrollTo(0, 0);
            })()
        """
    }
}
