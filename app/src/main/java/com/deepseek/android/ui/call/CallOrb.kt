package com.deepseek.android.ui.call

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sqrt

/** 官方 orb 的四种状态（r51：Idle/Listening/Connecting/Stopped）。 */
enum class OrbState { Idle, Listening, Connecting, Stopped }

/**
 * 官方  二级弹簧平滑器。
 */
class OrbSmoother {
    var a = 0f
    var b = 0f
    var c = 0f
    var d = 0f
    var e = 0f
    var f = 0f
    var g = 0.25f
    private var h = 0f
    private var i = 0f

    fun reset(mode: OrbState) {
        c = if (mode == OrbState.Listening) 1f else 0f
        d = if (mode == OrbState.Connecting) 1f else 0f
        h = 0f
        i = 0f
        e = 0f
        g = when (mode) {
            OrbState.Listening -> 0.45f
            OrbState.Connecting -> 0.15f
            else -> 0.25f
        }
    }

    fun update(dtIn: Float, mode: OrbState, audio: Float) {
        if (mode == OrbState.Stopped || dtIn <= 0f) return
        val targetAmp = if (mode == OrbState.Listening) audio.coerceIn(0f, 1f) else 0f
        var remaining = min(dtIn, 0.05f)
        val k = (sqrt(60.0) * 2.0 * 0.9).toFloat()
        while (remaining > 0f) {
            val step = min(remaining, 0.008333334f)
            remaining -= step
            a += step
            val tList = if (mode == OrbState.Listening) 1f else 0f
            val tConn = if (mode == OrbState.Connecting) 1f else 0f

            val vL = h
            val pL = c
            h = ((tList - pL) * 60f - vL * k) * step + vL
            c = (h * step + pL).coerceIn(0f, 1f)

            val vC = i
            i = ((tConn - d) * 60f - k * vC) * step + vC
            d = (i * step + d).coerceIn(0f, 1f)

            val prevE = e
            e = prevE + (targetAmp - prevE) * (1f - exp(-(if (targetAmp > prevE) 14f else 4f) * step))

            f = ((((e * 13.8f + 0.2f) * step) * c) + f) % 6.2831855f

            var rest = (1f - c) - d
            if (rest < 0f) rest = 0f
            val gTarget = d * 0.15f + (e * 0.45f + 0.45f) * c + rest * 0.25f
            g = g + (gTarget - g) * (1f - exp(-3f * step))

            b += ((1f - c) * abs(cos(a * 2.2f)) * 1.2f + 1f) * (g * 1.4f + 0.5f) * step
        }
    }
}

/**
 * 官方通话页光球：**官方 OpenGL ES 3.0 渲染管线**（`res/raw/orb_vertex.glsl` + `orb_fragment.glsl` 原文）。
 *
 * 依据 ：
 * - `TextureView`（`setOpaque(false)`）+ 独立渲染线程 + EGL，`EGL_ALPHA_SIZE=8`；
 * - 每帧 `glUniform4fv(uOrb, 24 floats)` + `glDrawArrays(GL_TRIANGLES, 0, 3)`（全屏大三角，无 VBO）；
 * - shader 输出 **premultiplied alpha**，直接 swap 即可，不要反预乘；
 * - TextureView 不吃触摸（dispatchTouchEvent 恒 false），手势交给 Compose。
 */
@Composable
fun CallOrb(
    state: OrbState,
    audio: Float,
    color1: Int,
    color2: Int,
    color3: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = remember {
        OrbTextureView(context).apply {
            isOpaque = false
            renderer = OrbGlRenderer(context, state, audio, color1, color2, color3)
            surfaceTextureListener = renderer
        }
    }
    DisposableEffect(Unit) {
        onDispose { view.renderer?.release(); view.renderer = null }
    }
    LaunchedEffect(state, audio, color1, color2, color3) {
        view.renderer?.let {
            it.state = state
            it.audio = audio
            it.c1 = color1
            it.c2 = color2
            it.c3 = color3
        }
    }
    AndroidView(factory = { view }, modifier = modifier)
}

// LaunchedEffect needs this import; keep at bottom to avoid clutter? Kotlin imports must be top.
private class OrbTextureView(context: Context) : TextureView(context) {
    var renderer: OrbGlRenderer? = null
    override fun dispatchTouchEvent(event: MotionEvent): Boolean = false
}

/**
 * EGL + GLES30 渲染线程：跑官方 shader 原文，喂 24 个 uniform。
 */
class OrbGlRenderer(
    private val context: Context,
    @Volatile var state: OrbState,
    @Volatile var audio: Float,
    @Volatile var c1: Int,
    @Volatile var c2: Int,
    @Volatile var c3: Int,
) : TextureView.SurfaceTextureListener {
    private val smoother = OrbSmoother().also { it.reset(state) }
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var running = false
    private var surfaceW = 0
    private var surfaceH = 0

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var program = 0
    private var uOrbLoc = -1
    private var lastFrameNs = 0L

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
        start(st, width, height)
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
        surfaceW = width
        surfaceH = height
    }

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        stop()
        return true
    }

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit

    private fun start(st: SurfaceTexture, width: Int, height: Int) {
        surfaceW = width
        surfaceH = height
        thread = HandlerThread("orb-gl").also { it.start() }
        handler = Handler(thread!!.looper)
        running = true
        handler!!.post {
            if (!initEgl(st)) {
                Log.e("OrbGl", "EGL init failed")
                return@post
            }
            if (!buildProgram()) {
                Log.e("OrbGl", "shader build failed")
                return@post
            }
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
    }

    private fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        handler?.post {
            releaseEgl()
            thread?.quitSafely()
        }
    }

    fun release() = stop()

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            if (lastFrameNs != 0L) {
                val dt = ((frameTimeNanos - lastFrameNs) / 1_000_000_000.0).toFloat()
                smoother.update(dt.coerceAtMost(0.05f), state, audio)
            }
            lastFrameNs = frameTimeNanos
            drawFrame()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun drawFrame() {
        if (eglSurface == EGL14.EGL_NO_SURFACE) return
        GLES30.glViewport(0, 0, surfaceW, surfaceH)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glUseProgram(program)
        val u = FloatArray(24)
        u[0] = surfaceW.toFloat()
        u[1] = surfaceH.toFloat()
        u[2] = smoother.a
        u[3] = smoother.b
        u[4] = smoother.c
        u[5] = smoother.d
        u[6] = smoother.e
        u[7] = smoother.f
        u[8] = smoother.g
        u[9] = 1f
        u[10] = min(surfaceW, surfaceH) / 1.5625f  // 08 实测：可见直径 = radius × 屏宽
        u[11] = 0f
        putColor(u, 12, c1)
        putColor(u, 16, c2)
        putColor(u, 20, c3)
        GLES30.glUniform4fv(uOrbLoc, 6, u, 0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        EGL14.eglSwapBuffers(eglDisplay, eglSurface)
    }

    private fun putColor(u: FloatArray, at: Int, argb: Int) {
        u[at] = ((argb shr 16) and 0xFF) / 255f
        u[at + 1] = ((argb shr 8) and 0xFF) / 255f
        u[at + 2] = (argb and 0xFF) / 255f
        u[at + 3] = ((argb ushr 24) and 0xFF) / 255f
    }

    private fun initEgl(st: SurfaceTexture): Boolean {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) return false
        val version = IntArray(2)
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return false
        val attrs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val num = IntArray(1)
        if (!EGL14.eglChooseConfig(eglDisplay, attrs, 0, configs, 0, 1, num, 0) || num[0] == 0) return false
        val ctxAttrs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttrs, 0)
        if (eglContext == EGL14.EGL_NO_CONTEXT) return false
        eglSurface = EGL14.eglCreateWindowSurface(
            eglDisplay, configs[0], st, intArrayOf(EGL14.EGL_NONE), 0,
        )
        if (eglSurface == EGL14.EGL_NO_SURFACE) return false
        return EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
    }

    private fun buildProgram(): Boolean {
        val vs = compile(GLES30.GL_VERTEX_SHADER, readRaw(context, com.deepseek.android.R.raw.orb_vertex))
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, readRaw(context, com.deepseek.android.R.raw.orb_fragment))
        if (vs == 0 || fs == 0) return false
        program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)
        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] != GLES30.GL_TRUE) {
            Log.e("OrbGl", "link failed: " + GLES30.glGetProgramInfoLog(program))
            return false
        }
        uOrbLoc = GLES30.glGetUniformLocation(program, "uOrb")
        return true
    }

    private fun compile(type: Int, src: String): Int {
        val sh = GLES30.glCreateShader(type)
        GLES30.glShaderSource(sh, src)
        GLES30.glCompileShader(sh)
        val ok = IntArray(1)
        GLES30.glGetShaderiv(sh, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] != GLES30.GL_TRUE) {
            Log.e("OrbGl", "compile failed: " + GLES30.glGetShaderInfoLog(sh))
            GLES30.glDeleteShader(sh)
            return 0
        }
        return sh
    }

    private fun readRaw(context: Context, id: Int): String =
        context.resources.openRawResource(id).bufferedReader().use { it.readText() }

    private fun releaseEgl() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglTerminate(eglDisplay)
        }
        eglDisplay = EGL14.EGL_NO_DISPLAY
        eglContext = EGL14.EGL_NO_CONTEXT
        eglSurface = EGL14.EGL_NO_SURFACE
    }
}
