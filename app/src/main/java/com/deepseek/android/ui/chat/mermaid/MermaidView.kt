package com.deepseek.android.ui.chat.mermaid

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deepseek.android.R
import com.deepseek.android.ui.theme.LocalDsColors
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

/**
 * M497–M502：Mermaid 图表。
 *
 * **证据**：官方 DeepSeek 当前版（Android）用
 * ，
 * 资源是 `assets/viewer.html` + `assets/viewer.js`(4,439 B) + `assets/vendors.js`(2,595,849 B，
 * 内含 mermaid 本体)。我们把这份官方 bundle 原样放进 `assets/mermaid/`，
 * 只把宿主页换成自己的（透明背景 + 主题由原生传入 + 保留官方 `JSBridge` 入口）。
 *
 * 页内展示用「官方导出通道」产出的位图 + `ContentScale.Fit`（M500 起）：
 * 直接在页面里缩放 SVG 在真机上会只显示半张/白屏（M501 留档两种失败尝试）。
 *
 * M502 对齐官方观感：
 * - 渲染视口比展示盒子宽 1.35 倍 → mermaid 换行更少、图更扁宽，Fit 后节点接近官方大小；
 * - **点图任意位置就能放大**（不再只有「全屏」按钮；隐形 WebView 会吃掉触摸，所以把点击层放在最上面）；
 * - 全屏按官方样式：无标题栏、左上 ✕、右下浮动「保存」、图满宽（可上下滚）。
 */
internal sealed interface MermaidState {
    data object Loading : MermaidState
    data object Done : MermaidState
    data class Failed(val reason: String) : MermaidState
}

/** 图表的对外句柄（「保存」按钮要用）。 */
internal class MermaidHandle {
    var export: (() -> Unit)? = null
    var onPng: ((String?) -> Unit)? = null
}

/** 官方 viewer.js 回调用的桥。 */
private class MermaidBridge(
    private val onResult: (String) -> Unit,
    private val onPng: (String?) -> Unit,
) {

    @JavascriptInterface
    fun onMermaidRendered(result: String?, id: Int) {
        onResult(result.orEmpty())
    }

    @JavascriptInterface
    fun onPngBase64Exported(data: String?, error: String?, id: Int) {
        onPng(if (error.isNullOrBlank()) data else null)
    }
}

/**
 * @param fullscreen  时是「全屏查看」（图满宽、可上下滚）；默认是页内固定盒子。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun MermaidDiagram(
    code: String,
    modifier: Modifier = Modifier,
    streaming: Boolean = false,
    handle: MermaidHandle? = null,
    onOpenFullscreen: (() -> Unit)? = null,
    /** true = 全屏模式（图满宽、可上下滚）；false = 页内固定盒子。 */
    fullscreen: Boolean = false,
) {
    val colors = LocalDsColors.current
    val dark = colors.codeBg.luminance() < 0.5f
    val screen = LocalConfiguration.current
    val inline = !fullscreen
    val heightDp = (screen.screenHeightDp * BOX_HEIGHT_RATIO).toInt().coerceIn(220, 520)
    val renderWidthDp = (screen.screenWidthDp * BOX_WIDTH_RATIO * RENDER_WIDTH_FACTOR).toInt()
    val renderHeightDp = (heightDp * RENDER_HEIGHT_FACTOR).toInt()
    // 多进程 WebView：API<28 没有 setDataDirectorySuffix，低版本不渲染图（否则会崩在多进程 WebView 上）
    if (!com.deepseek.android.util.WebViewProcess.canUseWebViewInMainProcess()) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("图表渲染需要 Android 9 及以上", fontSize = 13.sp, color = colors.textSecondary)
        }
        return
    }


    var state by remember { mutableStateOf<MermaidState>(MermaidState.Loading) }
    var ready by remember(dark) { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var bitmap by remember(code) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var exportPending by remember { mutableStateOf(false) }
    /** 用户点了「保存」才为 true；展示用的导出不落盘（M501 修复自动进相册）。 */
    var saveRequested by remember { mutableStateOf(false) }
    val token = remember { AtomicInteger(1) }

    DisposableEffect(Unit) {
        onDispose {
            webView?.let { view ->
                view.removeJavascriptInterface("NativeBridge")
                view.stopLoading()
                view.destroy()
            }
            webView = null
            handle?.export = null
        }
    }

    val content: @Composable () -> Unit = {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                // 页内：整张缩进固定盒子；全屏：满宽（可能超出屏幕，靠滚动看）
                contentScale = if (inline) ContentScale.Fit else ContentScale.FillWidth,
                modifier = if (inline) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            )
        }
    }

    // 渲染器 + 展示
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // 隐形 WebView：只负责渲染 + 导出（尺寸可大于展示区，alpha=0 不影响视觉）
        AndroidView(
            modifier = Modifier
                .width(renderWidthDp.dp)
                .height(renderHeightDp.dp)
                .alpha(0f),
            factory = { ctx ->
                com.deepseek.android.util.WebViewProcess.ensure()
                WebView(ctx).apply {
                    // 官方 WebSettings 就是这几项（全 APK 三 dex 零调用
                    // useWideViewPort / loadWithOverviewMode / setInitialScale，见 docs/RE/mermaid）
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    // 注意：这里**不能**开 builtInZoomControls —— 开了 WebView 会把触摸吃掉，
                    // 卡片上的点击（= 打开全屏）就失效了。它本身不可见、也不需要交互。
                    settings.builtInZoomControls = false
                    settings.displayZoomControls = false
                    settings.textZoom = 100
                    // 本地资源必需
                    settings.allowFileAccess = true
                    settings.allowContentAccess = false
                    settings.loadsImagesAutomatically = true
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    isLongClickable = false
                    isClickable = false
                    isFocusable = false
                    addJavascriptInterface(
                        MermaidBridge(
                            onResult = { result ->
                                post {
                                    if (result == "FINISHED") {
                                        exportPending = true
                                        evaluateJavascript("window.JSBridge.exportPngBase64(1)", null)
                                    } else {
                                        state = MermaidState.Failed(result)
                                    }
                                }
                            },
                            onPng = { data ->
                                post {
                                    val bmp = data?.let { trimInk(decodePng(it)) }
                                    if (bmp != null) bitmap = bmp
                                    if (exportPending) {
                                        exportPending = false
                                        state = if (bmp != null) MermaidState.Done else MermaidState.Failed("BAD_PNG")
                                    }
                                    // M501：只有用户点了保存才落盘
                                    if (saveRequested) {
                                        saveRequested = false
                                        handle?.onPng?.invoke(data)
                                    }
                                }
                            },
                        ),
                        "NativeBridge",
                    )
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String?) {
                            ready = true
                        }
                    }
                    loadUrl("file:///android_asset/mermaid/host.html?dark=" + if (dark) "1" else "0")
                    webView = this
                    handle?.export = {
                        saveRequested = true
                        evaluateJavascript("window.JSBridge.exportPngBase64(1)", null)
                    }
                }
            },
        )

        if (inline) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heightDp.dp)
                    .padding(vertical = 6.dp)
                    // M502：点击层放在最上面 —— 隐形 WebView 会吃掉触摸，之前只有「全屏」按钮能点
                    .then(if (onOpenFullscreen != null) Modifier.clickable { onOpenFullscreen() } else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                content()
                StatusOverlay(state, ready, code, streaming, bitmap != null)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
            ) {
                content()
            }
            StatusOverlay(state, ready, code, streaming, bitmap != null)
        }
    }

    // 渲染触发：代码稳定 250ms 后画一次
    LaunchedEffect(code, ready, dark, webView) {
        val view = webView ?: return@LaunchedEffect
        if (!ready || code.isBlank()) return@LaunchedEffect
        if (state !is MermaidState.Done) state = MermaidState.Loading
        delay(250)
        val quoted = JSONObject.quote(code)
        view.evaluateJavascript("window.JSBridge.requestRenderMermaid($quoted, ${token.incrementAndGet()})", null)
    }
}

@Composable
private fun StatusOverlay(
    state: MermaidState,
    ready: Boolean,
    code: String,
    streaming: Boolean,
    hasBitmap: Boolean,
) {
    val colors = LocalDsColors.current
    val status = when {
        code.isBlank() && !streaming -> "图表为空"
        state is MermaidState.Failed -> if (streaming) "图表生成中..." else "渲染失败"
        state is MermaidState.Loading || !ready || !hasBitmap -> "图表生成中..."
        else -> null
    }
    if (status != null) {
        Text(
            text = status,
            fontSize = 14.sp,
            color = colors.textSecondary,
            modifier = Modifier
                .background(colors.codeBg)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

/**
 * M502：全屏图表 —— 按官方样式：**无标题栏**、左上 ✕、右下浮动「保存」，图满宽可滚。
 */
@Composable
internal fun MermaidFullscreenDialog(
    code: String,
    onDismiss: () -> Unit,
    onSave: (String?) -> Unit,
) {
    val colors = LocalDsColors.current
    val handle = remember { MermaidHandle() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().background(colors.surface)) {
            MermaidDiagram(
                code = code,
                modifier = Modifier.fillMaxSize(),
                handle = handle,
                fullscreen = true,
            )
            // 左上关闭
            Box(
                modifier = Modifier
                    .padding(12.dp)
                    .size(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surface.copy(alpha = 0.9f))
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_close_outline_24),
                    contentDescription = "关闭",
                    colorFilter = ColorFilter.tint(colors.textPrimary),
                    modifier = Modifier.size(20.dp),
                )
            }
            // 右下浮动「保存」
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(percent = 50),
                shadowElevation = 0.dp,
                border = androidx.compose.foundation.BorderStroke(0.5.dp, colors.hairline),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .clickable { handle.export?.invoke() },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_download_outline_20),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(colors.textPrimary),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("保存", fontSize = 15.sp, color = colors.textPrimary)
                }
            }
        }
    }
    DisposableEffect(handle) {
        handle.onPng = { data -> onSave(data) }
        onDispose { handle.onPng = null }
    }
}

/** 图表盒子高度 = 屏幕高 × 该比例（官方也是固定区域）。 */
private const val BOX_HEIGHT_RATIO = 0.40f

/** 内容宽度 = 屏幕宽 × 该比例（留左右边距）。 */
private const val BOX_WIDTH_RATIO = 0.86f

/** 渲染视口相对盒子的倍数：>1 会改变 mermaid 排版宽度，实测 resize 后导出会缺上半截（M502 回退为 1.0）。 */
private const val RENDER_WIDTH_FACTOR = 1.0f

/** 渲染视口高度倍数（同步放大，保证分辨率足够导出）。 */
private const val RENDER_HEIGHT_FACTOR = 1.0f


/**
 * M503：按「有墨迹的包围盒」裁掉空白（正常路径下官方导出的 PNG 已经很紧凑，等于不改图）。
 * 背景判据：四角 alpha=0 → 透明背景（官方导出就是透明）；否则按与四角颜色的差异判。
 */
private fun trimInk(bmp: android.graphics.Bitmap?): android.graphics.Bitmap? {
    if (bmp == null) return null
    val w = bmp.width
    val h = bmp.height
    if (w < 8 || h < 8) return bmp
    val bg = bmp.getPixel(0, 0)
    val transparentBg = ((bg ushr 24) and 0xFF) < 32
    val br = (bg shr 16) and 0xFF
    val bgG = (bg shr 8) and 0xFF
    val bb = bg and 0xFF
    val threshold = 12
    var minX = w
    var minY = h
    var maxX = -1
    var maxY = -1
    val step = 2
    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val c = bmp.getPixel(x, y)
            val isInk = if (transparentBg) {
                ((c ushr 24) and 0xFF) > 32
            } else {
                kotlin.math.abs(((c shr 16) and 0xFF) - br) > threshold ||
                    kotlin.math.abs(((c shr 8) and 0xFF) - bgG) > threshold ||
                    kotlin.math.abs((c and 0xFF) - bb) > threshold
            }
            if (isInk) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
            x += step
        }
        y += step
    }
    if (maxX <= minX || maxY <= minY) return bmp
    val pad = 8
    val left = (minX - pad).coerceAtLeast(0)
    val top = (minY - pad).coerceAtLeast(0)
    val right = (maxX + pad).coerceAtMost(w - 1)
    val bottom = (maxY + pad).coerceAtMost(h - 1)
    val cw = right - left + 1
    val ch = bottom - top + 1
    if (cw > w * 0.95f && ch > h * 0.95f) return bmp
    return runCatching { android.graphics.Bitmap.createBitmap(bmp, left, top, cw, ch) }.getOrDefault(bmp)
}

private fun decodePng(dataUrl: String): android.graphics.Bitmap? = runCatching {
    val base64 = dataUrl.substringAfter("base64,", dataUrl)
    val bytes = Base64.decode(base64, Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}.getOrNull()

/**
 * 把 viewer.js 导出的 PNG data URL 存进系统相册（`Pictures/DeepSeek`）。
 * 与分享图落盘同一套 MediaStore 写法（见 ShareImagePreview.kt）。
 */
internal fun saveMermaidPng(context: Context, dataUrl: String?): Boolean {
    if (dataUrl.isNullOrBlank()) return false
    val base64 = dataUrl.substringAfter("base64,", dataUrl)
    val bytes = runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull() ?: return false
    return runCatching {
        val name = "mermaid_${System.currentTimeMillis()}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/DeepSeek")
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
        true
    }.getOrDefault(false)
}
