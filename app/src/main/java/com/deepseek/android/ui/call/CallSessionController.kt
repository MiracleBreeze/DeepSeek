package com.deepseek.android.ui.call

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 通话状态机（P1 骨架）。
 *
 * 设计原则：
 * - **纯状态迁移**，不做 IO、不起协程 —— 录音/ASR/对话/TTS 的副作用由调用方（Activity / 后续 SessionRunner）驱动，
 *   所以这个类可以脱离 Compose、脱离网络直接单测；
 * - 球态只用官方那三档：
 *   "正在思考"**不改变球的档位**，只有"接通中"用 Connecting、静音/异常落 Idle；
 * - 状态槽位的文案与"说话或轻触打断"胶囊互斥：胶囊只在 Thinking / Speaking 显示。
 */
enum class CallPhase {
    /** 进页面、等权限/首次连接。球 = Connecting，文案「接通中」。 */
    Entering,

    /** 等用户说话（麦克风开）。球 = Listening，文案「正在聆听」。 */
    Listening,

    /** 已断句、正在上传识别。球 = Listening，文案「正在聆听」。 */
    Recognizing,

    /** 已发出请求、等首句。球 = Listening，文案「正在思考」+ 胶囊。 */
    Thinking,

    /** TTS 播放中（半双工，麦克风关）。球 = Listening，只显示胶囊。 */
    Speaking,

    /** 通话结束（挂断）。 */
    Ended,

    /** 失败（权限/网络）。球 = Idle，文案「网络暂时无法连接」。 */
    Error,
}

class CallSessionController {

    var phase by mutableStateOf(CallPhase.Entering)
        private set

    var muted by mutableStateOf(false)
        private set

    /** 已经说过的轮次（P1 只用于字幕区显示，P2 起由真实识别写入）。 */
    val turns = mutableStateListOf<CallTurn>()

    val isActive: Boolean
        get() = phase != CallPhase.Ended

    /** 状态槽位要显示的文案（Speaking 时返回 null → 改画胶囊）。 */
    val statusText: String?
        get() = when {
            muted -> MUTED_TEXT
            else -> when (phase) {
                CallPhase.Entering -> "接通中"
                CallPhase.Listening -> "正在聆听"
                CallPhase.Recognizing -> "正在聆听"
                CallPhase.Thinking -> "正在思考"
                CallPhase.Speaking -> null
                CallPhase.Ended -> null
                CallPhase.Error -> "网络暂时无法连接"
            }
        }

    /** 是否显示「说话或轻触打断」胶囊。 */
    val showsInterruptHint: Boolean
        get() = !muted && (phase == CallPhase.Thinking || phase == CallPhase.Speaking)

    /** 状态行右侧的三点 loading：只有"等"的时候显示。 */
    val showsDots: Boolean
        get() = !muted && phase in setOf(CallPhase.Entering, CallPhase.Listening, CallPhase.Recognizing, CallPhase.Thinking)

    // ---- 迁移 ----

    fun onConnected() = move(CallPhase.Entering, CallPhase.Listening)

    fun onUserTurnStarted() = move(CallPhase.Listening, CallPhase.Recognizing)

    /** 识别出文本（P2 起由 ASR 调用）。 */
    fun onUserText(text: String) {
        if (phase != CallPhase.Recognizing || text.isBlank()) return
        turns += CallTurn(role = USER, text = text.trim())
        phase = CallPhase.Thinking
    }

    /** 首句回来了，开始播报（P4 起由 TTS 驱动）。 */
    fun onAssistantStarted() = move(CallPhase.Thinking, CallPhase.Speaking)

    fun onAssistantText(text: String) {
        if (text.isBlank()) return
        turns += CallTurn(role = ASSISTANT, text = text.trim())
        if (phase == CallPhase.Thinking) phase = CallPhase.Speaking
    }

    /** 一句播完；整段结束时调用 [onAssistantFinished]。 */
    fun onAssistantFinished() = move(CallPhase.Speaking, CallPhase.Listening)

    /** 打断（点球 / 点胶囊）。Thinking 与 Speaking 都可以打断，回到聆听。 */
    fun interrupt() {
        if (phase == CallPhase.Thinking || phase == CallPhase.Speaking) phase = CallPhase.Listening
    }

    fun toggleMute(): Boolean {
        muted = !muted
        return muted
    }

    fun fail() {
        if (phase != CallPhase.Ended) phase = CallPhase.Error
    }

    fun retry() = move(CallPhase.Error, CallPhase.Listening)

    /** 识别为空：回到聆听，不产生轮次。 */
    fun onEmptyRecognition() = move(CallPhase.Recognizing, CallPhase.Listening)

    fun end() {
        phase = CallPhase.Ended
    }

    private fun move(from: CallPhase, to: CallPhase) {
        if (phase == from) phase = to
    }

    companion object {
        const val MUTED_TEXT = "你已静音"
        const val USER = "user"
        const val ASSISTANT = "assistant"
    }
}

data class CallTurn(val role: String, val text: String)
