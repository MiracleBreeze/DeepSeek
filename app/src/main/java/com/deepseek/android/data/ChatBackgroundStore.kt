package com.deepseek.android.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * M668：**聊天背景图**（本地图片，全局生效）。
 *
 * 存储设计：
 * - 图片本体：`files/chat_bg.jpg`（只能存私有目录 —— 相册 URI 的读权限重启后可能失效）；
 * - 遮罩强度 / 模糊开关：写进 `dsgoog_settings.xml`（这样备份勾「设置」时一并带走）；
 * - 图片本体在备份里走 `files/chat_bg.jpg` 这一条（见 BackupManager.CHAT_BG）。
 *
 * 图片在导入时就被压缩到长边 ≤ [MAX_EDGE]、JPEG 88，避免大图 OOM；
 * 渲染时用 `BitmapFactory` 直接解码这份已经压缩过的文件，开销可控。
 */
/**
 * M669：换图后要让**已经打开的聊天页**重组，否则用户"换完图看不到变化"。
 * 用一个 Compose 可观察的全局版本号，Store 改动时 bump。
 */
object ChatBackgroundBus {
    private val state = androidx.compose.runtime.mutableStateOf(0)

    /** 读它即可在 Compose 里订阅变化（换图后聊天页自动刷新）。 */
    val version: Int get() = state.value

    fun bump() {
        state.value = state.value + 1
    }
}

class ChatBackgroundStore(context: Context) {

    private val ctx = context.applicationContext
    private val prefs = ctx.getSharedPreferences("dsgoog_settings", Context.MODE_PRIVATE)

    /** 背景图文件（不存在 = 未设置）。 */
    val file: File get() = File(ctx.filesDir, NAME)

    fun has(): Boolean = file.isFile && file.length() > 0

    /** 遮罩强度 0..80（百分比），默认 40 —— 太低正文会看不清，太高背景就看不见了。 */
    var dim: Int
        get() = prefs.getInt("chat_bg_dim", 40).coerceIn(0, 80)
        set(v) { prefs.edit().putInt("chat_bg_dim", v.coerceIn(0, 80)).apply(); ChatBackgroundBus.bump() }

    /**
     * 模糊强度 0..100（0 = 不模糊）。Android 12+ 才有 Modifier.blur，低版本自动退化为不模糊。
     * 旧版本存的是布尔 `chat_bg_blur`，这里做一次迁移（true → 60）。
     */
    var blurAmount: Int
        get() {
            if (!prefs.contains(KEY_BLUR_AMOUNT)) {
                val legacy = prefs.getBoolean("chat_bg_blur", false)
                val migrated = if (legacy) 60 else 0
                prefs.edit().putInt(KEY_BLUR_AMOUNT, migrated).apply()
                return migrated
            }
            return prefs.getInt(KEY_BLUR_AMOUNT, 0).coerceIn(0, 100)
        }
        set(v) { prefs.edit().putInt(KEY_BLUR_AMOUNT, v.coerceIn(0, 100)).apply(); ChatBackgroundBus.bump() }

    /**
     * M672：聊天页是否用**沉浸式**（隐藏状态栏）。
     * 原因：部分 ROM（实测 ColorOS）会在状态栏位置画自己的底色，App 无法透出背景图，
     * 只能整条隐藏才能让背景图铺满。默认关。
     */
    var immersive: Boolean
        get() = prefs.getBoolean("chat_bg_immersive", false)
        set(v) { prefs.edit().putBoolean("chat_bg_immersive", v).apply(); ChatBackgroundBus.bump() }

    /** 每次换图 +1，用来让 Compose 的 remember 失效、重新解码。 */
    var version: Int
        get() = prefs.getInt("chat_bg_version", 0)
        private set(v) = prefs.edit().putInt("chat_bg_version", v).apply()

    /**
     * 从相册 Uri 导入：解码 → 按 [MAX_EDGE] 等比缩小 → 存成 JPEG。
     * 失败（打不开 / 不是图片 / 写盘失败）返回 false，调用方给提示即可。
     */
    fun import(uri: Uri): Boolean = runCatching {
        val resolver = ctx.contentResolver
        // 第一遍只读尺寸，算采样率，避免把整张大图读进内存
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_EDGE && bounds.outHeight / (sample * 2) >= MAX_EDGE) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return false

        // 再按长边精确缩到 MAX_EDGE
        val longEdge = maxOf(decoded.width, decoded.height)
        val scaled = if (longEdge > MAX_EDGE) {
            val ratio = MAX_EDGE.toFloat() / longEdge
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * ratio).toInt().coerceAtLeast(1),
                (decoded.height * ratio).toInt().coerceAtLeast(1),
                true,
            ).also { if (it !== decoded) decoded.recycle() }
        } else {
            decoded
        }

        val tmp = File(ctx.filesDir, "$NAME.tmp")
        FileOutputStream(tmp).use { out -> scaled.compress(Bitmap.CompressFormat.JPEG, 88, out) }
        scaled.recycle()
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        version += 1
        ChatBackgroundBus.bump()
        true
    }.getOrDefault(false)

    /**
     * M674：按**显示宽度**采样解码，避免把 2000px 的整张图（约 16MB）常驻内存。
     * 屏幕 1080 宽时解码约 1080×1920（约 8MB），肉眼无差。
     */
    fun decodeForScreen(maxWidthPx: Int): android.graphics.Bitmap? {
        if (!has() || maxWidthPx <= 0) return null
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        // 保证采样后宽度仍 ≥ 目标宽度（宁可大一点，不要糊）
        while (bounds.outWidth / (sample * 2) >= maxWidthPx) sample *= 2
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = runCatching { android.graphics.BitmapFactory.decodeFile(file.absolutePath, opts) }
            .getOrNull() ?: return null
        // M674：采样后还可能比屏幕宽（例如 4000px 图采样后是 2000px）→ 再精确缩到目标宽度并回收，
        // 否则 GPU 纹理按位图尺寸分配，常驻内存会多出一个 12MB。
        if (decoded.width <= maxWidthPx) return decoded
        val ratio = maxWidthPx.toFloat() / decoded.width
        val scaled = android.graphics.Bitmap.createScaledBitmap(
            decoded,
            maxWidthPx,
            (decoded.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    /**
     * 背景图顶部 6% 的平均色（用于把状态栏染成同色，避免出现一条白条）。
     * 结果按 version 缓存在 prefs 里，避免每次 onResume 都解码整张图。
     */
    fun topColor(): Int? {
        if (!has()) return null
        val cached = prefs.getInt("chat_bg_top_color", Int.MIN_VALUE)
        val cachedVersion = prefs.getInt("chat_bg_top_color_version", -1)
        if (cached != Int.MIN_VALUE && cachedVersion == version) return cached
        val bmp = runCatching {
            android.graphics.BitmapFactory.decodeFile(
                file.absolutePath,
                android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 },
            )
        }.getOrNull() ?: return null
        val h = bmp.height
        val w = bmp.width
        val topH = (h * 0.06f).toInt().coerceAtLeast(1)
        val stepX = (w / 24).coerceAtLeast(1)
        val stepY = (topH / 6).coerceAtLeast(1)
        var r = 0L; var g = 0L; var b = 0L; var n = 0L
        var y = 0
        while (y < topH) {
            var x = 0
            while (x < w) {
                val px = bmp.getPixel(x, y)
                r += android.graphics.Color.red(px)
                g += android.graphics.Color.green(px)
                b += android.graphics.Color.blue(px)
                n++
                x += stepX
            }
            y += stepY
        }
        bmp.recycle()
        if (n == 0L) return null
        val color = android.graphics.Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
        prefs.edit().putInt("chat_bg_top_color", color).putInt("chat_bg_top_color_version", version).apply()
        return color
    }

    fun clear() {
        runCatching { file.delete() }
        version += 1
        ChatBackgroundBus.bump()
    }

    companion object {
        private const val NAME = "chat_bg.jpg"
        private const val KEY_BLUR_AMOUNT = "chat_bg_blur_amount"

        /** 长边上限：2K 屏也够清晰，内存约 8~12MB。 */
        private const val MAX_EDGE = 2000
    }
}
