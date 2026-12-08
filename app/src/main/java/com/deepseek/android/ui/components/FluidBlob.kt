package com.deepseek.android.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity

/**
 * M324：官方流体 blob（朗读音色卡 / 通话页光球）。
 *
 * shader 为官方原版（`assets/shaders/fluid_blob.agsl`，拷到 `res/raw/fluid_blob.agsl`），
 * 18 个 uniform 与官方一一对应；这里只做「Compose Canvas + RuntimeShader + 每帧喂 time」的壳。
 * 各场景的具体 uniform 值等实测交付表，先用 [FluidBlobParams] 承载。
 */
data class FluidBlobParams(
    val color1: Color = Color(0xFFE9F7FF),
    val color2: Color = Color(0xFFA1D0F5),
    val color3: Color = Color(0xFF698FD5),
    val colorCount: Float = 3f,
    /** 服务端 = 1.74 */
    val scale: Float = 1.74f,
    /** 服务端 = 0.23333333；单位是 π/2（shader 里 rotation*0.5*PI） */
    val rotation: Float = 0.23333333f,
    /** 服务端 */
    val grain: Float = 0f,
    /** 服务端 */
    val proportion: Float = 0.45f,
    /** 服务端 */
    val softness: Float = 1f,
    /** 服务端：0=CHECKS 1=STRIPES 2=SPHERE */
    val shape: Float = 0f,
    /** 服务端 */
    val shapeScale: Float = 0.18f,
    /** 服务端 */
    val distortion: Float = 0.55f,
    /** 服务端 */
    val swirl: Float = 0.08f,
    /** 服务端 = 10 */
    val swirlIterations: Float = 10f,
    /** 服务端/e：offset = (0 + drag, 0.8) */
    val offsetX: Float = 0f,
    val offsetY: Float = 0.8f,
    /** 官方 pixelRatio（480dpi）；若观感偏大/偏小再调 2.75 */
    val pixelRatio: Float = 2f,
)

@Composable
fun FluidBlob(
    params: FluidBlobParams,
    // M582: bump the phase a little whenever phaseJumpKey changes
    phaseJumpKey: Int = 0,
    phaseJump: Float = 0.3f,
    modifier: Modifier = Modifier,
    /** 播放速度倍率（1=官方节奏）；测试页可调 */
    speed: Float = 1f,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val shader = remember {
        if (Build.VERSION.SDK_INT < 33) return@remember null
        runCatching {
            val text = context.resources.openRawResource(com.deepseek.android.R.raw.fluid_blob)
                .bufferedReader().use { it.readText() }
            RuntimeShader(text)
        }.getOrNull()
    }
    var time by remember { mutableFloatStateOf(0f) }
    // M331：按帧累加相位，speed 变化（例如按住色块流速加快）时不会跳变
    val speedState = rememberUpdatedState(speed)
    androidx.compose.runtime.LaunchedEffect(phaseJumpKey) {
        if (phaseJumpKey != 0) time += phaseJump
    }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = (now - last) / 1_000_000_000f
                    time += dt * 1.6f * speedState.value

                }
                last = now
            }
        }
    }

    Canvas(modifier = modifier) {
        val s = shader ?: return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        runCatching {
            s.setFloatUniform("color1", params.color1.red, params.color1.green, params.color1.blue, 1f)
            s.setFloatUniform("color2", params.color2.red, params.color2.green, params.color2.blue, 1f)
            s.setFloatUniform("color3", params.color3.red, params.color3.green, params.color3.blue, 1f)
            s.setFloatUniform("resolution", w, h)
            s.setFloatUniform("offset", params.offsetX, params.offsetY)
            s.setFloatUniform("time", time)
            s.setFloatUniform("pixelRatio", params.pixelRatio)
            s.setFloatUniform("scale", params.scale)
            s.setFloatUniform("rotation", params.rotation)
            s.setFloatUniform("colorCount", params.colorCount)
            s.setFloatUniform("grain", params.grain)
            s.setFloatUniform("proportion", params.proportion)
            s.setFloatUniform("softness", params.softness)
            s.setFloatUniform("shape", params.shape)
            s.setFloatUniform("shapeScale", params.shapeScale)
            s.setFloatUniform("distortion", params.distortion)
            s.setFloatUniform("swirl", params.swirl)
            s.setFloatUniform("swirlIterations", params.swirlIterations)
            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint()
                paint.setShader(s)
                canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
            }
        }
    }
}
