package com.deepseek.android.ui.chat.voice

/**
 * 语音输入的界面/交互状态机（M317/M318）。
 *
 * 只负责「外观 + 输入交互」，不碰 ASR 协议与发送逻辑（那部分沿用 SpeechClient + 自动发送）。
 *
 * 阈值来源：
 * - 上滑取消：**官方真机实测是「绝对线」而不是按下点位移**——手指进入窗口底部 200dp 以内
 *   才切「松手取消」。1080×2400 / 2.75 下实测 y=1850 = H−200dp，三个不同按下点
 *   （2050 / 2091 / 2130）都落在同一条线上；同时进入该线以下后原路返回会立刻恢复蓝色（无迟滞）。
 *   （交付  写的「120px」经本轮真机复测不成立，以实测为准，见 CHANGELOG M318。）
 * - 按住 <400ms：不发送（，`0x190`）
 * - 录音上限：**120s**（，真机下发 `max_duration_ms`）
 * - 剩余 ≤5s 开始逐秒提示
 *
 * 浮层布局与着色器常量见 `VoiceMaskView.kt`。
 */
object VoiceInputSpec {
    /** 取消线：窗口底部以上 200dp（官方实测 y=1850 @2400、2.75）。 */
    const val CANCEL_LINE_FROM_BOTTOM_DP = 200f
    const val MIN_HOLD_MS = 400L
    const val GESTURE_HOLD_MS = 250L
    const val MAX_DURATION_MS = 120_000L
    const val COUNTDOWN_WINDOW_MS = 5_000L

    /** 浮层布局常量，来自 `v0a.a = ShaderVoiceInputLayout(351, 12, 272, 54, 96, 33, 0)`（竖屏） */
    const val MASK_HEIGHT_DP = 351
    const val LABEL_H_PADDING_DP = 12
    const val WAVEFORM_WIDTH_DP = 272
    const val WAVEFORM_HEIGHT_DP = 54
    const val FALLBACK_BOTTOM_OFFSET_DP = 96
    const val LABEL_WAVEFORM_SPACING_DP = 33
    const val SHADER_BOTTOM_OFFSET_DP = 0

    /** 取消线在窗口坐标系里的 y（px）。 */
    fun cancelLineY(windowHeightPx: Float, density: Float): Float =
        windowHeightPx - CANCEL_LINE_FROM_BOTTOM_DP * density
}

/** 输入区两态：文字 / 语音。录音是「语音态」下的子状态，不单独成态。 */
enum class VoiceMode { Text, Voice }

/** 一次按住手势的生命周期（仅用于渲染，取消判定用 [isInCancelZone]）。 */
enum class VoiceGesturePhase { Idle, Pressing, ReleaseToCancel }

/** 手指是否在取消区（线以下）。 */
fun isInCancelZone(windowY: Float, cancelLineY: Float): Boolean = windowY < cancelLineY

/**
 * 手势判定：与官方  的分支一一对应。
 * 先判短按丢弃，再看松手时手指是否在取消区。
 */
sealed interface VoiceRelease {
    /** 按住不足 400ms：丢弃，不发送 */
    data object Discard : VoiceRelease

    /** 松手时手指在取消线以上（取消区）：丢弃并取消 */
    data object Cancel : VoiceRelease

    /** 正常松手：停录 → 识别 → 自动发送 */
    data object Send : VoiceRelease
}

fun resolveRelease(heldMs: Long, inCancelZone: Boolean): VoiceRelease = when {
    heldMs < VoiceInputSpec.MIN_HOLD_MS -> VoiceRelease.Discard
    inCancelZone -> VoiceRelease.Cancel
    else -> VoiceRelease.Send
}

/** 浮层 cancelMix 的目标值（0/1），由积分器按 10Hz 平滑。 */
fun cancelTarget(inCancelZone: Boolean): Float = if (inCancelZone) 1f else 0f

/** 倒计时秒数：官方  RecordingLabel 用 `ceil(remaining/1000)`（剩余 ≤1000ms 显示 1 秒）。 */
fun countdownSeconds(remainingMs: Long): Int =
    ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L).toInt()

/** 剩余秒数（用于 ≤5s 的倒计时文案）。 */
fun remainingSeconds(elapsedMs: Long): Int =
    countdownSeconds(VoiceInputSpec.MAX_DURATION_MS - elapsedMs)

/** 是否进入倒计时提示窗口。 */
fun shouldShowCountdown(elapsedMs: Long): Boolean =
    (VoiceInputSpec.MAX_DURATION_MS - elapsedMs) <= VoiceInputSpec.COUNTDOWN_WINDOW_MS
