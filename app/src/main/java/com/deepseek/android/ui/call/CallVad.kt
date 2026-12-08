package com.deepseek.android.ui.call

/**
 * 通话用的 VAD（端点检测），**纯 Kotlin、无第三方库**。
 *
 * 逐帧喂 RMS（0..1），吐出三种事件：开口 / 说完 / 太短丢弃。
 * 判定用四个量，全部有明确物理含义：
 * 1. **自适应噪声底**：安静时用慢速 EMA 跟踪环境噪声，阈值 = max(噪声底 × [SPEECH_RATIO], [MIN_THRESHOLD])，
 *    这样空调声大的房间不会一直误触发，安静房间又能听到很小的声音；
 * 2. **起始确认**：连续 [START_FRAMES] 帧超过阈值才算开口（防单帧爆音）；
 * 3. **收尾迟滞**：连续静音 [END_SILENCE_MS] 才算说完（防词间停顿被切断）；
 * 4. **最短/最长语音**：短于 [MIN_SPEECH_MS] 当噪声丢弃；超过 [MAX_SPEECH_MS] 强制收尾。
 *
 * 不含任何 IO，所以可以按"帧序列"直接单测（见 `CallVadTest`）。
 */
class CallVad(
    private val frameMs: Int = FRAME_MS,
    private val startFrames: Int = START_FRAMES,
    private val endSilenceMs: Int = END_SILENCE_MS,
    private val minSpeechMs: Int = MIN_SPEECH_MS,
    private val maxSpeechMs: Int = MAX_SPEECH_MS,
    private val warmupMs: Int = WARMUP_MS,
    private val speechRatio: Double = SPEECH_RATIO,
    private val minThreshold: Double = MIN_THRESHOLD,
) {

    sealed interface Event {
        /** 检测到开口（调用方可以开始画"用户在说话"）。 */
        data object SpeechStarted : Event

        /** 说完了，且语音时长够 —— 可以上传识别。 */
        data object SpeechEnded : Event

        /** 说完了但太短（咳嗽/触碰），当噪声丢弃。 */
        data object TooShort : Event

        /** 说太久，强制收尾（避免无限录）。 */
        data object TooLong : Event
    }

    /** 环境噪声底（安静态 EMA）。 */
    var noiseFloor: Double = INITIAL_NOISE_FLOOR
        private set

    /** 是否已判定开口（"正在说话"）。 */
    var speaking: Boolean = false
        private set

    private var aboveRun = 0
    private var silenceMs = 0
    private var speechMs = 0
    private var totalMs = 0

    fun reset() {
        speaking = false
        aboveRun = 0
        silenceMs = 0
        speechMs = 0
        totalMs = 0
        noiseFloor = INITIAL_NOISE_FLOOR
    }

    /** 收尾：清掉本轮计数，但保留噪声底（下一轮继续用同一环境的估计）。 */
    private fun finish() {
        speaking = false
        aboveRun = 0
        silenceMs = 0
        speechMs = 0
    }

    private val threshold: Double
        get() = maxOf(noiseFloor * speechRatio, minThreshold)

    /**
     * 喂一帧（时长 [frameMs]）的 RMS。
     * @return 本帧产生的事件，没有则 null。
     */
    fun onFrame(rms: Double): Event? {
        totalMs += frameMs

        // 预热：进页面最初 [WARMUP_MS] 只用来估噪声底，绝不触发。
        // 否则"一上来环境就有点吵"的房间会被误判成开口。
        if (totalMs <= warmupMs) {
            noiseFloor = noiseFloor * (1 - NOISE_EMA) + rms * NOISE_EMA
            return null
        }

        val loud = rms >= threshold

        if (!speaking) {
            if (loud) {
                aboveRun++
                if (aboveRun >= startFrames) {
                    speaking = true
                    speechMs = aboveRun * frameMs
                    silenceMs = 0
                    return Event.SpeechStarted
                }
            } else {
                aboveRun = 0
                // 只在安静时更新噪声底（被语音污染时不更新）
                noiseFloor = noiseFloor * (1 - NOISE_EMA) + rms * NOISE_EMA
            }
            return null
        }

        // 说话中
        if (loud) {
            speechMs += frameMs
            silenceMs = 0
        } else {
            silenceMs += frameMs
        }

        if (speechMs >= maxSpeechMs) {
            finish()
            return Event.TooLong
        }
        if (silenceMs >= endSilenceMs) {
            val enough = speechMs >= minSpeechMs
            finish()
            return if (enough) Event.SpeechEnded else Event.TooShort
        }
        return null
    }

    companion object {
        const val FRAME_MS = 20
        const val START_FRAMES = 2
        const val END_SILENCE_MS = 700
        const val MIN_SPEECH_MS = 250
        const val MAX_SPEECH_MS = 60_000
        /** 进页面后的预热窗口：只估噪声底、不触发（300ms）。 */
        const val WARMUP_MS = 300
        /** M386：真机录音电平只有 −40..−56 dBFS（≈0.0016..0.005 RMS，见 M321），原来阈值 0.006 比正常说话还高，
 * 所以"必须嘴对着麦克风字正腔圆"才能触发。改成 ×2 且绝对下限 0.0012。 */
        const val SPEECH_RATIO = 2.0
        /** 绝对下限：避免噪声底趋近 0 时一颗针掉地上就触发。 */
        const val MIN_THRESHOLD = 0.0012
        const val INITIAL_NOISE_FLOOR = 0.0006
        /** 噪声底跟踪速度：约 1s 收敛。 */
        const val NOISE_EMA = 0.05
    }
}
