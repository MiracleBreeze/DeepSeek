package com.deepseek.android.ui.settings

import android.annotation.SuppressLint
import android.os.Build
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.deepseek.android.R
import com.deepseek.android.ui.theme.DsSize
import com.deepseek.android.ui.theme.DsgoogTheme
import com.deepseek.android.ui.theme.LocalDsColors
import java.util.Locale

/**
 * 帮助与反馈：官方是 **WebView** 打开 FAQ 页（实测 URL 形如
 * `https://static.deepseek.com/faq/index.html?lang=zh&uid=…&source=app_android&app_version=当前版&
 * os_version=Android 13 (SDK 33)&device_brand=OnePlus&device_model=KB2000&app_locale=zh-CN&screen_resolution=1080x2400`）。
 *
 * clone 不带 uid（无云端账号），其余参数按官方格式带上；页面自带返回钮与标题。
 */
class HelpActivity : ComponentActivity() {
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 多进程 WebView：本进程先隔离数据目录（否则 :web 进程活着时主进程一建 WebView 就崩）
        com.deepseek.android.util.WebViewProcess.ensure()
        // 通用 WebView 页：默认帮助中心，也可由调用方指定标题与 URL（服务协议 5 个链接复用本页）
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "帮助与反馈"
        // M681：只加载 http/https。聊天正文 / 引用 / 导入归档里的 URL 都可能带
        // javascript:/file:/intent: 这类 scheme，直接丢进 WebView 是不安全的。
        val requestedUrl = intent.getStringExtra(EXTRA_URL)
        val customUrl = requestedUrl?.takeIf { com.deepseek.android.util.Urls.isWebUrl(it) }
        val blockedUrl = requestedUrl != null && customUrl == null
        // M423：聊天里的网页链接走「应用内打开」——顶部是 ✕ / 标题 / 分享，分享才跳系统浏览器
        val linkMode = intent.getBooleanExtra(EXTRA_LINK_MODE, false)
        setContent {
            DsgoogTheme {
                Surface(color = LocalDsColors.current.settingsPageBg, modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.fillMaxSize().background(LocalDsColors.current.settingsPageBg).statusBarsPadding()) {
                        var pageTitle by remember { mutableStateOf(title) }
                        var currentUrl by remember { mutableStateOf(customUrl.orEmpty()) }
                        var loadFailed by remember { mutableStateOf(false) }
                        if (linkMode) {
                            LinkTopBar(
                                title = pageTitle,
                                onClose = { finish() },
                                onShare = { shareExternally(currentUrl) },
                            )
                        } else {
                            HelpTopBar(title) { finish() }
                        }
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (blockedUrl) {
                                Text(
                                    "这个链接不是网页地址，已阻止打开",
                                    fontSize = 15.sp,
                                    color = LocalDsColors.current.textSecondary,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            } else AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        webChromeClient = object : WebChromeClient() {
                                            override fun onReceivedTitle(view: WebView?, t: String?) {
                                                if (!t.isNullOrBlank()) pageTitle = t
                                            }
                                        }
                                        webViewClient = object : WebViewClient() {
                                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                                if (!url.isNullOrBlank()) currentUrl = url
                                                loadFailed = false
                                            }

                                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                                if (!url.isNullOrBlank()) currentUrl = url
                                            }

                                            override fun onReceivedError(
                                                view: WebView?,
                                                request: android.webkit.WebResourceRequest?,
                                                error: android.webkit.WebResourceError?,
                                            ) {
                                                // 某些机型/环境（如被 Xposed 改了 TrustManager）WebView 会 ERR_FAILED，
                                                // 这时给一个「在浏览器中打开」的出口，别让用户看到一张白屏。
                                                if (request?.isForMainFrame == true) loadFailed = true
                                            }
                                        }
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        loadUrl(customUrl ?: buildUrl())
                                    }
                                },
                            )
                            if (loadFailed && linkMode) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text("网页打不开", fontSize = 16.sp, color = LocalDsColors.current.textPrimary)
                                    Spacer(Modifier.height(14.dp))
                                    Surface(
                                        onClick = { shareExternally(currentUrl) },
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                                        color = LocalDsColors.current.tableBg,
                                    ) {
                                        Text(
                                            "在浏览器中打开",
                                            fontSize = 15.sp,
                                            color = LocalDsColors.current.brand,
                                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun shareExternally(url: String) {
        if (url.isBlank()) return
        // M681：同一套白名单 —— 分享出去也是交给别的 App 打开
        if (!com.deepseek.android.util.Urls.isWebUrl(url)) return
        runCatching {
            startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
        }
    }

    private fun buildUrl(): String {
        val versionName = packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0.0"
        return "https://static.deepseek.com/faq/index.html" +
            "?lang=zh" +
            "&source=app_android" +
            "&app_version=$versionName" +
            "&os_version=${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})" +
            "&device_brand=${Build.BRAND}" +
            "&device_model=${Build.MODEL}" +
            "&app_locale=${Locale.getDefault()}" +
            "&screen_resolution=${resources.displayMetrics.widthPixels}x${resources.displayMetrics.heightPixels}"
    }

    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_URL = "url"
        const val EXTRA_LINK_MODE = "link_mode"

        /** M423：聊天里点网页链接 → 应用内打开（官方行为；顶部「分享」才跳系统浏览器）。 */
        fun linkIntent(context: android.content.Context, url: String): android.content.Intent =
            android.content.Intent(context, HelpActivity::class.java)
                .putExtra(EXTRA_LINK_MODE, true)
                .putExtra(EXTRA_URL, url)

        /** 政策页地址（集中于此，便于更换）。 */
        fun policyIntent(
            context: android.content.Context,
            title: String,
            url: String,
        ): android.content.Intent = android.content.Intent(context, HelpActivity::class.java)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_URL, url)
    }
}

@Composable
private fun HelpTopBar(title: String, onBack: () -> Unit) {
    val colors = LocalDsColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(DsSize.settingsTopBarHeight)
            .background(colors.settingsPageBg)
            // WebView 是独立图层，不抬高会被它盖住（实测标题/返回钮被压在白底下面）
            .zIndex(1f),
    ) {
        Surface(
            onClick = onBack,
            shape = CircleShape,
            color = colors.backCircle,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 13.dp)
                .size(DsSize.settingsBackCircle),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(R.drawable.ic_chevron_left_outline_20),
                    contentDescription = "返回",
                    modifier = Modifier.size(18.dp),
                    colorFilter = ColorFilter.tint(colors.textPrimary),
                )
            }
        }
        Text(
            text = title,
            fontSize = 16.sp,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

/** M423：应用内网页顶栏 —— 官方是「✕ 左 / 标题居中 / 分享（跳系统浏览器）右」。 */
@Composable
private fun LinkTopBar(title: String, onClose: () -> Unit, onShare: () -> Unit) {
    val colors = LocalDsColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(DsSize.settingsTopBarHeight)
            .background(colors.settingsPageBg)
            .zIndex(1f),
    ) {
        Surface(
            onClick = onClose,
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp).size(28.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(R.drawable.ic_close_mid_outline_20),
                    contentDescription = "关闭",
                    modifier = Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(colors.textPrimary),
                )
            }
        }
        Text(
            text = title,
            fontSize = 16.sp,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp),
        )
        Surface(
            onClick = onShare,
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(28.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(R.drawable.ic_share_outline_20),
                    contentDescription = "分享",
                    modifier = Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(colors.textPrimary),
                )
            }
        }
    }
}
