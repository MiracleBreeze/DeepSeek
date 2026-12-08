package com.deepseek.android.ui.call

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deepseek.android.BuildConfig
import com.deepseek.android.R
import com.deepseek.android.audio.SpeechClient
import com.deepseek.android.audio.WavRecorder
import kotlin.coroutines.resume
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.channels.Channel
import com.deepseek.android.audio.TtsStreamPlayer
import com.deepseek.android.core.backend.ChatRequest
import com.deepseek.android.core.backend.ChatTurn
import com.deepseek.android.core.backend.StreamChunk
import com.deepseek.android.core.backend.openai.OpenAiCompatBackend
import com.deepseek.android.ui.chat.ChatMode
import com.deepseek.android.ui.components.FluidBlob
import com.deepseek.android.ui.components.FluidBlobParams
import com.deepseek.android.data.SessionStore
import com.deepseek.android.data.SettingsStore
import com.deepseek.android.data.StoredMessage
import com.deepseek.android.ui.settings.DS_VOICES
import com.deepseek.android.ui.settings.DsVoice
import com.deepseek.android.ui.theme.DsgoogTheme
import com.deepseek.android.ui.theme.LocalDsColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * 语音通话页。
 *
 * 结构/动效依据官方实测交付：
 * - 折叠是**单 progress 驱动的几何插值**（CallTransitionContent / CallMorphGeometry）；
 * - 拖拽：橡皮筋 `tanh(±3x)·12%`，翻面判据 `0.15·v + h > 0.5`，弹簧 `stiffness=506.25`、阻尼 0.9(收)/0.8(展)；
 * - 收球态小球 52/64dp（本实现取 57dp 与实拍一致），展开/收起都是连续的尺寸+位移插值，不再整页硬切；
 * - 光球颜色 = 当前朗读音色调色板（服务端下发，四套已闭合）。
 *
 * 媒体层（真实语音）是腾讯 MLVB，需服务端 userSig，无法照搬；这里只做 UI/动效。
 * 说话脉冲由本机麦克风电平驱动（只读电平，不上传、不落文件）。
 */
class CallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 官方通话页是 edge-to-edge：底部免责声明/收起把手画在系统导航条区域里
        // （真机实测：免责声明字底距物理底边 45px、把手墨迹 119..152px），
        // 所以这里关掉 decorFitsSystemWindows，改由 Compose 的 statusBarsPadding 让开状态栏。
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "语音通话" }
        val voiceId = SettingsStore(this).voiceId
        val sessionId = intent.getStringExtra(EXTRA_SESSION_ID)
        val messages = runCatching {
            SessionStore(this@CallActivity).load()
                .firstOrNull { it.id == sessionId }?.messages?.toList().orEmpty()
        }.getOrDefault(emptyList())

        // M393：无麦克风自测入口（只调试用）。走与真实回合相同的「分句 → 净化 → 合成 → 播放」，
        // 只是没有录音和 LLM，方便用 adb 反复量段内停顿/段间空隙，不必每次找真人说话。
        if (intent.getBooleanExtra(EXTRA_AEC_PROBE, false)) {
            runAecProbe()
            return
        }
        if (intent.getBooleanExtra(EXTRA_SELFTEST, false)) {
            runSelfTest(voiceId)
            return
        }

        setContent {
            // M187：官方通话页固定浅色（系统深色也不变），状态栏/导航栏都是 #F8F8F8
            DsgoogTheme(darkTheme = false, windowBackground = Color(0xFFF8F8F8)) {
                CallScreen(
                    title = title,
                    voiceId = voiceId,
                    messages = messages,
                    onHangUp = { newTurns ->
                        // 官方：通话内容就是该会话里的普通消息 —— 挂断时并进同一会话，聊天页可见。
                        SessionStore(this@CallActivity).appendMessages(sessionId, title, newTurns)
                        finish()
                    },
                    openSettingsOnStart = intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false),
                    demoSounding = intent.getBooleanExtra(EXTRA_DEMO_SOUNDING, false),
                    recordThenSpeak = intent.getBooleanExtra(EXTRA_RECORD_THEN_SPEAK, false),
                )
            }
        }
    }

    /**
     * M393 自测：`am start -n com.deepseek.android/.ui.call.CallActivity --ez selftest true`
     * 可选 `--es selftest_text "..."`。输出 `CallTts SELFTEST ...` 日志，结束后自动 finish。
     */
    private fun runSelfTest(voiceId: String) {
        val reply = intent.getStringExtra(EXTRA_SELFTEST_TEXT).orEmpty().ifBlank {
            "今天天气还不错呢，我觉得我们可以出去走走，顺便去那家新开的咖啡店坐一会儿。" +
                "听说他们家的手冲咖啡用的是云南的豆子，酸度不高，口感挺柔和的。" +
                "如果你有空的话，我们可以下午三点左右出发，走到那边大概二十分钟。" +
                "路上会经过一个小公园，秋天的时候银杏叶铺满地，踩着挺舒服的。" +
                "不过要是你不喜欢走路，我们也可以打车过去，十分钟就能到。" +
                "到了之后可以先点两杯喝的，坐下来慢慢聊，不着急回去。" +
                "我最近还在看一本讲城市散步的书，里面提到很多有意思的小巷子。" +
                "说不定我们喝完咖啡还能顺着那几条巷子随便绕一圈，看到什么算什么。" +
                "反正今天也没有别的安排，就当给自己放个假，走累了再找个地方坐坐。"
        }
        val player = TtsStreamPlayer(BuildConfig.API_BASE_URL, { com.deepseek.android.data.ApiKeyStore(this).effectiveKey() }, this)
        val voice = if (voiceId == "tide") "tide" else "stella"
        kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch {
            val t0 = System.currentTimeMillis()
            val chunker = TtsChunker()
            val buf = StringBuilder(reply)
            val segs = mutableListOf<String>()
            while (true) segs += chunker.take(buf) ?: break
            chunker.flush(buf)?.let { segs += it }
            android.util.Log.i("CallTts", "SELFTEST start voice=$voice chars=${reply.length} segs=${segs.size}")
            var carry = ""
            // M406：先把整段回答按播放端的合并规则切成「真正要播的段」，再播放，
            // 这样预取的 key 和播放的 key 一定一致（自测才量得出真实段间空隙）。
            val speakables = mutableListOf<String>()
            var mergeCarry = ""
            for (seg in segs) {
                val merged = SpeechText.forTts(mergeCarry + seg)
                if (merged.length < 8) {
                    mergeCarry = merged
                } else {
                    mergeCarry = ""
                    speakables += merged
                }
            }
            if (mergeCarry.isNotBlank()) speakables += mergeCarry
            for ((i, speakable) in speakables.withIndex()) {
                android.util.Log.i(
                    "CallTts",
                    "SELFTEST seg #${i + 1} len=${speakable.length} at +${System.currentTimeMillis() - t0}ms",
                )
                val nextText = speakables.getOrNull(i + 1)
                if (nextText != null) player.prefetch(nextText, voice)
                withTimeoutOrNull(segBudgetMs(speakable)) { speakSentence(player, speakable, voice) {} }
            }

            android.util.Log.i("CallTts", "SELFTEST done at +${System.currentTimeMillis() - t0}ms")
            finish()
        }
    }

    /**
     * M405 probe: for each capture source, play a TTS clip through the speaker and
     * measure how loud our own audio is in the microphone.  Low leakage => real
     * barge-in is cheap; high leakage => drop the idea.
     */
    private fun runAecProbe() {
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            val am = getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
            android.util.Log.i("CallAec", "aecAvailable=" + android.media.audiofx.AcousticEchoCanceler.isAvailable())
            val text = "这是用来测回声的一段话，内容和音量都保持一致，方便比较不同采集源听不听得见自己的声音。"
            for (src in intArrayOf(
                MediaRecorder.AudioSource.MIC,
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            )) {
                val minBuf = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                val rec = AudioRecord(src, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf * 4, 32000))
                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    android.util.Log.w("CallAec", "src=$src init failed")
                    continue
                }
                var aec: android.media.audiofx.AcousticEchoCanceler? = null
                if (src == MediaRecorder.AudioSource.VOICE_COMMUNICATION) {
                    aec = runCatching { android.media.audiofx.AcousticEchoCanceler.create(rec.audioSessionId) }.getOrNull()
                    aec?.enabled = true
                }
                rec.startRecording()
                val buf = ShortArray(1600)
                var quietPeak = 0.0
                for (i in 0 until 15) { // 600ms 静音本底
                    val n = rec.read(buf, 0, buf.size)
                    if (n > 0) for (k in 0 until n) {
                        val v = Math.abs(buf[k].toInt()).toDouble() / 32768.0
                        if (v > quietPeak) quietPeak = v
                    }
                }
                val player = TtsStreamPlayer(BuildConfig.API_BASE_URL, { com.deepseek.android.data.ApiKeyStore(this@CallActivity).effectiveKey() }, this@CallActivity)
                player.play(text, "stella", onStart = {}, onEnd = {}, onError = {})
                var playPeak = 0.0
                var sum = 0.0
                var cnt = 0L
                val startAt = System.currentTimeMillis()
                while (System.currentTimeMillis() - startAt < 6000) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n > 0) for (k in 0 until n) {
                        val v = Math.abs(buf[k].toInt()).toDouble() / 32768.0
                        if (v > playPeak) playPeak = v
                        sum += v * v
                        cnt++
                    }
                }
                val playRms = kotlin.math.sqrt(sum / cnt.coerceAtLeast(1))
                android.util.Log.i(
                    "CallAec",
                    "src=" + src + " aec=" + (aec?.enabled ?: false) +
                        " quietPeak=" + "%.4f".format(quietPeak) +
                        " playPeak=" + "%.4f".format(playPeak) +
                        " playRms=" + "%.4f".format(playRms) +
                        " leakage=x" + "%.1f".format(playPeak / quietPeak.coerceAtLeast(1e-4)),
                )
                player.stop()
                runCatching { aec?.release() }
                runCatching { rec.stop(); rec.release() }
                kotlinx.coroutines.delay(500)
            }
            finish()
        }
    }
    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_SESSION_ID = "session_id"
        const val EXTRA_SELFTEST = "selftest"
        const val EXTRA_AEC_PROBE = "aec_probe"
        const val EXTRA_SELFTEST_TEXT = "selftest_text"
        const val EXTRA_OPEN_SETTINGS = "open_settings"
        const val EXTRA_RECORD_THEN_SPEAK = "record_then_speak"
        const val EXTRA_DEMO_SOUNDING = "demo_speaking"
    }
}

private val CALL_BG = Color(0xFFF8F8F8)
private val INK = Color(0xFF1A1A1A)

/**
 * 圆形按钮里图案的颜色（M366 实测）：官方麦克风 / 「文」是深灰 #545557
 * （截图暗部 RGB 84,85,87），不是页面的正文黑；挂断的红色两边本来就一致。
 */
private val BTN_GLYPH = Color(0xFF545557)

/** 几何常量。 */
private const val ORB_FULL_CENTER_Y = 349f
private const val ORB_COMPACT_CENTER_Y = 729.8f
private const val ORB_FULL_SIZE = 195f
private const val ORB_COMPACT_SIZE = 57f
private const val STATUS_FULL_Y = 552.6f   // M364：官方展开态状态行墨迹 1609..1645，改前低 8px
private const val STATUS_COMPACT_Y = 648.8f
private const val BUTTONS_FULL_Y = 723.6f
private const val BUTTONS_COMPACT_Y = 729.6f
private const val BTN_FULL = 80f
private const val BTN_COMPACT = 64f

/**
 * orb 视图 → 可见球的换算（M364 实拍校准，用来算状态行的 20dp 淡入带）：
 * - 可见球直径 = 视图边长 × 0.5（全屏实测 538px，视图 393dp）；
 * - 球心比视图中心更低：展开 25dp / 折叠 37dp（两个分量都随 progress 线性插值）。
 * 因为视图中心常量是「按可见球位置」标定出来的，这两个偏移量的存在是实测结果，不是笔误。
 */
private const val ORB_BALL_VIEW_RATIO = 0.5f
private const val ORB_BALL_DY_FULL = 25f
private const val ORB_BALL_DY_COMPACT = 37f

/** 单次聆听窗口上限：超时就换一段录音，避免一整段无限增长。 */
private const val LISTEN_WINDOW_MS = 90_000L

/** M404: 真插话开关。麦克风会收到自己的扬声器声，未做回声消除前先关掉。 */
private const val BARGE_IN_ENABLED = false

@Composable
private fun CallScreen(
    title: String,
    voiceId: String,
    messages: List<StoredMessage>,
    onHangUp: (List<StoredMessage>) -> Unit,
    /** M395：调试用——直接带着「通话设置」弹层进来，方便纯像素对比。 */
    openSettingsOnStart: Boolean = false,
    /** M396：调试用——把状态强制停在「播报」，用来量 AI 说话时球的样子。 */
    demoSounding: Boolean = false,
    /** M400: record mic first, then speak in the same process (audio-mode test). */
    recordThenSpeak: Boolean = false,
) {
    var seconds by remember { mutableIntStateOf(0) }
    var captions by remember { mutableStateOf(false) }
    var askHangUp by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val density = LocalDensity.current
    var voiceIdState by remember { mutableStateOf(voiceId) }
    var showSettings by remember { mutableStateOf(openSettingsOnStart) }
    // M403：连续两次失败后不再默默重试，改成给用户一个可点的重试入口
    var retryPrompt by remember { mutableStateOf(false) }
    val voice = DS_VOICES.firstOrNull { it.id == voiceIdState } ?: DS_VOICES.last()
    // TTS 播放器放到 composable 作用域：聆听循环与「挂断」都要能停下它
    val player = remember { TtsStreamPlayer(BuildConfig.API_BASE_URL, { com.deepseek.android.data.ApiKeyStore(context).effectiveKey() }, context) }

    // P1：状态机（纯迁移，副作用由下方 LaunchedEffect / 调试驱动注入）
    val session = remember { CallSessionController() }
    val phase = session.phase
    val muted = session.muted
    // 字幕区：进页面时载入历史快照，通话过程中追加本次轮次
    val transcript = remember { mutableStateListOf<StoredMessage>().apply { addAll(messages) } }
    val initialCount = remember { messages.size }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            seconds++
        }
    }

    // 入场：官方首帧 ~750px（=1.344×）→ 约 1s 后开始收，≈560ms 收到 203dp
    val entry = remember { Animatable(1.344f) }
    LaunchedEffect(Unit) {
        delay(1000)
        session.onConnected()
        entry.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 260f))
    }

    // M400：调试用——先让聆听循环开麦录 9 秒（和真实回合一样），再在**同一个进程**里播一句，
    // 并打印播放前后的 AudioManager.mode。用来验证"录音之后音频模式被切走导致媒体静音"。
    LaunchedEffect(Unit) {
        if (!recordThenSpeak) return@LaunchedEffect
        delay(9000)
        val am = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        android.util.Log.i("CallProbe", "before speak: mode=${am.mode} streamVol=" +
            am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC))
        val voice = if (voiceIdState == "tide") "tide" else "stella"
        speakSentence(player, "这是录音之后、在同一个进程里播放的一句。", voice) {}
        android.util.Log.i("CallProbe", "after speak: mode=${am.mode}")
    }

    // P2：聆听循环（自动 VAD 断句 → 上传识别）。整轮跑在**一个**长生命周期协程里，
    // 不按 phase 建 LaunchedEffect —— 否则自己把 phase 改掉会把自身 job 取消掉。
    // 切后台：停止录音与播放（不在后台偷听、也不在后台突然说话），回前台自动继续。
    var foreground by remember { mutableStateOf(true) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> foreground = true
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> foreground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.stop()
        }
    }
    // M396/M403：调试用 —— 把状态停在「播报」，并用通话页自己的 player 播一句
    LaunchedEffect(Unit) {
        if (!demoSounding) return@LaunchedEffect
        delay(1400)
        session.onUserTurnStarted()
        session.onUserText("演示")
        session.onAssistantStarted()
        delay(600)
        val voice = if (voiceIdState == "tide") "tide" else "stella"
        speakSentence(player, "这是通话页里直接播放的一句，用来验证播放通道。", voice) {}
    }
    // M403：播报中监听人声 —— 听到你说话就立刻停播、回到聆听（真·插话）。
    // 防误触：先量 400ms 本底噪声，之后要求「连续 6 帧（约 150ms）明显高于本底」才算开口，
    // 门槛 max(0.006, 本底×3)。房间里一点动静不会把它打断。
    LaunchedEffect(phase == CallPhase.Speaking, foreground, muted) {
        if (!BARGE_IN_ENABLED) return@LaunchedEffect
        if (phase != CallPhase.Speaking || !foreground || muted) return@LaunchedEffect
        // M405：重新打开真插话。M404 那次误打断的根因是**轮询太快**：
        // WavRecorder.level 每 ~128ms 才刷新一次，原来每 25ms 读一次，一次噪声尖峰会被数成
        // 8 个「连续命中」。现在改成每 130ms 读一次、要 3 次不同帧（≈400ms 人声）才算开口。
        // 探头实测：MIC 源几乎听不到自己的扬声器（leakage x1.0，本底峰值 0.0015）。
        val rec = WavRecorder(context)
        if (!rec.start()) return@LaunchedEffect
        try {
            delay(500) // 起播瞬间的爆音不参与判定
            var floor = 0.0
            repeat(4) {
                delay(130)
                if (rec.level > floor) floor = rec.level.toDouble()
            }
            val threshold = maxOf(0.003, floor * 2.2)
            android.util.Log.i("CallTts", "barge-in listen floor=$floor threshold=$threshold")
            var hits = 0
            while (isActive && session.phase == CallPhase.Speaking) {
                delay(130)
                val lv = rec.level.toDouble()
                if (lv > threshold) {
                    hits += 1
                    if (hits >= 3) {
                        android.util.Log.i("CallTts", "barge-in: lv=$lv threshold=$threshold, stop playback")
                        player.stop()
                        session.interrupt()
                        break
                    }
                } else {
                    hits = 0
                }
            }
        } finally {
            runCatching { rec.stop() }
        }
    }
    var micLevel by remember { mutableFloatStateOf(0f) }
    var lastLevelLogAt = remember { 0L }
    LaunchedEffect(Unit) {
        val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return@LaunchedEffect
        val speech = SpeechClient(BuildConfig.API_BASE_URL, { com.deepseek.android.data.ApiKeyStore(context).effectiveKey() }, context.cacheDir)
        val backend = OpenAiCompatBackend(BuildConfig.API_BASE_URL, com.deepseek.android.data.ApiKeyStore(context).effectiveKey())
        var failureStreak = 0
        while (session.isActive) {
            if (!foreground || session.phase != CallPhase.Listening || session.muted) {
                micLevel = 0f
                delay(80)
                continue
            }
            // 录音 + VAD 断句
            val rec = WavRecorder(context)
            if (!rec.start()) {
                delay(500)
                continue
            }
            val vad = CallVad()
            val startedAt = System.currentTimeMillis()
            var verdict: CallVad.Event? = null
            while (isActive && foreground && session.phase == CallPhase.Listening && !session.muted &&
                System.currentTimeMillis() - startedAt < LISTEN_WINDOW_MS
            ) {
                delay(CallVad.FRAME_MS.toLong())
                micLevel = (rec.level * 6f).coerceIn(0f, 1f)
                // M397：临时观测量程（下一轮真机日志用）——每 ~1s 记一次真实电平
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastLevelLogAt > 1000) {
                    lastLevelLogAt = nowMs
                    android.util.Log.i(
                        "CallOrb",
                        "mic raw=${"%.4f".format(rec.level)} scaled=${"%.4f".format(micLevel)}",
                    )
                }
                val ev = vad.onFrame(rec.level.toDouble())
                if (ev is CallVad.Event.SpeechEnded || ev is CallVad.Event.TooLong || ev is CallVad.Event.TooShort) {
                    verdict = ev
                    break
                }
            }
            micLevel = 0f
            val wav = rec.stop()
            // M401：录完把音频模式拉回 NORMAL。真机日志里 TTS 播放时 audio_hw 还在
            // `spkr-vi-record` + `vi-feedback`（语音识别环回）那条路径上，ROM 会按"语音助手"
            // 处理扬声器，媒体声被压掉 —— 真实回合听不到、而自测能听到的差别就在这里。
            runCatching {
                val am = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
                if (am.mode != android.media.AudioManager.MODE_NORMAL) {
                    am.mode = android.media.AudioManager.MODE_NORMAL
                    android.util.Log.i("CallTts", "audio mode reset to NORMAL after record")
                }
            }
            if (verdict == null || verdict is CallVad.Event.TooShort || wav == null) continue

            session.onUserTurnStarted()
            val text = withContext(Dispatchers.IO) { speech.transcribe(wav).getOrNull() }.orEmpty()
            if (text.isBlank()) {
                session.onEmptyRecognition()
                continue
            }
            session.onUserText(text)
            transcript += StoredMessage(role = "user", text = text)

            // P3+P4：真实流式对话 + 逐句 TTS 播放。
            // 状态语义按官方：**第一句真正开始出声**才从「正在思考」进「播报」（`onAssistantStarted`），
            // 播报中显示「说话或轻触打断」胶囊；点胶囊 → phase 变 Listening → 停播 + 取消流。
            val replyIndex = transcript.size
            transcript += StoredMessage(role = "assistant", text = "")
            var accumulated = ""
            var finished = false
            var failed = false
            val history = transcript
                .take(replyIndex)
                .filter { it.role == "user" || it.role == "assistant" }
                .map { ChatTurn(it.role, it.text) }

            val chunker = TtsChunker()
            val ttsBuffer = StringBuilder()
            val sentences = Channel<String>(Channel.UNLIMITED)
            // 公共 TTS 只认 stella / tide，其余音色回落成 stella
            val ttsVoice = if (voiceIdState == "tide") "tide" else "stella"
            var carry = ""
            var segNo = 0
            val speaker = launch {
                for (sentence in sentences) {
                    if (session.phase != CallPhase.Thinking && session.phase != CallPhase.Speaking) break
                    // 每段单独超时：TTS 单次请求卡住时不要拖死整轮（原来 readTimeout 30s → 听起来像"卡住很久"）
                    // 送去合成前先去掉 Markdown 记号与 emoji：带 emoji 的片段会长时间停顿甚至整段失败
                    val speakable = SpeechText.forTts(carry + sentence)
                    // 太短的段落（净化后 <8 字，例如只有"你好呀！"）TTS 可能返回 0 帧，
                    // 实测就是"第一句完全没声音"——攒到下一段一起发。
                    if (speakable.length < 8) {
                        carry = speakable
                        continue
                    }
                    carry = ""
                    android.util.Log.i("CallTts", "seg #${++segNo} len=${speakable.length} text=${speakable.take(40)}")
                    val started = { if (session.phase == CallPhase.Thinking) session.onAssistantStarted() }
                    val ok = withTimeoutOrNull(segBudgetMs(speakable)) {
                        speakSentence(player, speakable, ttsVoice, started)
                    }
                    if (ok == null) {
                        // 超时/失败：把这段按逗号拆两半各再试一次，尽量不丢字
                        val parts = speakable.split('，', '、', ',')
                            .filter { it.isNotBlank() }
                        if (parts.size >= 2) {
                            val mid = parts.size / 2
                            val head = parts.take(mid).joinToString("，") + "，"
                            val tail = parts.drop(mid).joinToString("，")
                            withTimeoutOrNull(segBudgetMs(head)) { speakSentence(player, head, ttsVoice, started) }
                            if (session.phase != CallPhase.Listening) {
                                withTimeoutOrNull(segBudgetMs(tail)) { speakSentence(player, tail, ttsVoice, started) }
                            }
                        }
                    }
                }
                if (carry.isNotBlank()) {
                    withTimeoutOrNull(segBudgetMs(carry)) {
                        speakSentence(player, carry, ttsVoice) {
                            if (session.phase == CallPhase.Thinking) session.onAssistantStarted()
                        }
                    }
                }
            }
            var prefetchCount = 0
            var prefCarry = ""
            val job = launch {
                try {
                    backend.chat(
                        ChatRequest(model = ChatMode.FAST.model, thinking = false, messages = history),
                    ).collect { chunk ->
                        when (chunk) {
                            is StreamChunk.Content -> {
                                accumulated += chunk.text
                                transcript[replyIndex] = StoredMessage(role = "assistant", text = accumulated)
                                ttsBuffer.append(chunk.text)
                                while (true) {
                                    val piece = chunker.take(ttsBuffer) ?: break
                                    // M394：当前段还在播的时候就把下一段的 PCM 预取回来，
                                    // 段间那 1.3s 的首字节等待（"隔一段停一下"）就没了。
                                    // 第一段不预取：它本来就要立刻出声，预取只会多花一次请求。
                                    // M406：预取必须和播放端用**同一段文本**当 key。
                                    // 播放端是 forTts(carry + piece)，这里把 carry 逻辑参照一份，
                                    // 否则短句进了 carry 就对不上，第二段起每次都预取落空（相差 2.8~3.0s）。
                                    val merged = SpeechText.forTts(prefCarry + piece)
                                    if (merged.length < 8) {
                                        prefCarry = merged
                                    } else {
                                        prefCarry = ""
                                        if (prefetchCount++ > 0) player.prefetch(merged, ttsVoice)
                                    }
                                    sentences.trySend(piece)
                                }
                            }
                            is StreamChunk.Failure -> failed = true
                            else -> Unit
                        }
                    }
                } finally {
                    chunker.flush(ttsBuffer)?.let { piece ->
                        val merged = SpeechText.forTts(prefCarry + piece)
                        if (prefetchCount > 0 && merged.length >= 8) player.prefetch(merged, ttsVoice)
                        sentences.trySend(piece)
                    }
                    sentences.close()
                    finished = true
                }
            }
            // 等"文本流结束 + 句子全部播完"，或者用户打断
            while (!finished && session.phase != CallPhase.Listening) delay(100)
            job.cancel()
            if (session.phase != CallPhase.Listening) {
                // 文本已结束：等播放队列真正消费完。
                // 原来这里套了 30s 总超时 —— 长回复（多段 TTS）超过 30s 就会被掐断，
                // 表现正是说着说着突然中断本次播报。每段自身有 12s 超时，不会无限挂。
                speaker.join()
            }
            speaker.cancel()
            player.stop()
            player.cancelPrefetches()
            if (failed) {
                transcript.removeAt(replyIndex)
                session.fail()
                failureStreak += 1
                if (failureStreak >= 2) {
                    // 第二次连续失败：停在错误态等用户点重试（原来会无限 auto-retry，用户什么都看不到）
                    retryPrompt = true
                    while (session.phase == CallPhase.Error && session.isActive) delay(200)
                    retryPrompt = false
                } else {
                    delay(1600)
                    session.retry()
                }
            } else {
                failureStreak = 0
                if (session.phase == CallPhase.Speaking) session.onAssistantFinished()
            }
        }
    }

    // 聆听呼吸：±1.4%，2.6s
    val breath by rememberInfiniteTransition(label = "callBreath").animateFloat(
        initialValue = 0.986f,
        targetValue = 1.014f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "callBreathScale",
    )
    // M397（用户反馈"我说话时光球一直在轻微发抖"）：
    // 麦克风 `level` 是每 ~128ms 一包的**瞬时 RMS**，本来就一包一个样；再叠上
    //   pulse = 1 + 0.33·level 去改**视图尺寸**（整颗球连描边一起缩放、还会触发布局），
    // 就成了肉眼可见的抖动。官方那颗球的直径是固定的（radius × 屏宽），"跟着说话动"靠的是
    // shader 内部的形变（uOrb 的 listening 系数与 amplitude），所以这里：
    //   ① 去掉视图缩放，球的大小只由状态（Idle/Listening）决定；
    //   ② 喂给 shader 的电平先做 160ms 线性平滑 + 8% 噪声门，起伏跟着语速，不再一格一格跳。
    val levelTarget by animateFloatAsState(
        targetValue = micLevel,
        animationSpec = tween(durationMillis = 240, easing = LinearEasing),
        label = "callLevelSmooth",
    )
    // 只压掉底噪那一档（这台机器录音电平很低：说话时 micLevel ≈ 0.01~0.03），不要动幅度映射
    val level = (levelTarget - 0.003f).coerceAtLeast(0f)
    val orbState = when {
        phase == CallPhase.Entering -> OrbState.Connecting
        muted -> OrbState.Idle          // 07 文档：静音/异常都落到 Idle（球变大并继续呼吸）
        phase == CallPhase.Error -> OrbState.Idle
        // M396（用户实测）：AI 说话时官方那颗球是**变大并在动**的，跟静音态一个样子，
        // 不是"聆听态但没电平"那种静止小球。所以播报也落到 Idle。
        phase == CallPhase.Speaking -> OrbState.Idle
        else -> OrbState.Listening      // 正在聆听/正在思考保持 Listening
    }

    // ---- 单 progress 折叠（0=全屏，1=收球）----
    val progress = remember { Animatable(0f) }
    var raw by remember { mutableFloatStateOf(0f) }
    var lastY by remember { mutableFloatStateOf(0f) }
    var lastT by remember { mutableFloatStateOf(0f) }
    var vel by remember { mutableFloatStateOf(0f) }
    val travelPx = with(density) { (ORB_COMPACT_CENTER_Y - ORB_FULL_CENTER_Y).dp.toPx() }

    fun settle(collapse: Boolean, v: Float) {
        val gain = if (collapse) 0.8f else 1.1f
        val base = 0.5f + kotlin.math.abs(if (collapse) 1f - progress.value else progress.value) * 22.5f * gain
        val velocity = (v * 22.5f * gain).coerceIn(-base, base)
        scope.launch {
            progress.animateTo(
                targetValue = if (collapse) 1f else 0f,
                animationSpec = spring(
                    dampingRatio = if (collapse) 0.9f else 0.8f,
                    stiffness = 506.25f,
                    visibilityThreshold = 0.002f,
                ),
                initialVelocity = velocity,
            )
            raw = progress.value
        }
    }

    /** 橡皮筋：拖过端点只溢出 12%（tanh 软饱和）。 */
    fun rubber(x: Float): Float = when {
        x < 0f -> tanh(-x * 3f) * -0.12f
        x > 1f -> 1f + tanh((x - 1f) * 3f) * 0.12f
        else -> x
    }

    BackHandler {
        if (progress.value > 0.5f) {
            settle(collapse = false, v = -1f)
        } else {
            askHangUp = true
        }
    }

    val p = progress.value
    val orbCenterY = ORB_FULL_CENTER_Y + (ORB_COMPACT_CENTER_Y - ORB_FULL_CENTER_Y) * p
    // M397：不再乘 pulse —— 视图尺寸只跟入场动画和呼吸走（与官方一致：直径恒定）
    val orbScale = ((entry.value * breath) - 1f) * (1f - p) + 1f
    val statusY = STATUS_FULL_Y + (STATUS_COMPACT_Y - STATUS_FULL_Y) * p
    val buttonsY = BUTTONS_FULL_Y + (BUTTONS_COMPACT_Y - BUTTONS_FULL_Y) * p
    val btnSize = BTN_FULL + (BTN_COMPACT - BTN_FULL) * p
    val micX = 78f + (79f - 78f) * p
    val hangX = 196f + (313f - 196f) * p
    val textX = 315f
    val captionAlpha = ((p - 0.55f) / 0.25f).coerceIn(0f, 1f)

    // 官方通话页是 edge-to-edge：底部把手/免责声明不避让系统导航条（真机实测
    // 免责声明字底距物理底边 45px≈16dp、把手墨迹 119..152px），所以这里只避让状态栏。
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CALL_BG)
            .statusBarsPadding(),
    ) {
        // 顶部：标题 + 计时 / 设置
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 24.dp, top = 8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 20.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    color = INK,
                    maxLines = 1,
                )
                Text(
                    text = "通话中 " + formatDuration(seconds),
                    fontSize = 14.sp,
                    lineHeight = 16.sp,
                    color = Color(0xFF8A8C90),
                )
            }
            // M586：官方就是 24dp 的 vector（ic_checklist_outline_24），不是手绘近似。
            // 实测（当前版）：Icon(painterResource, size 24dp) + AppSurface 内边距 8/10 → 热区 40×44dp，按压走 indication。
            val settingsPress = remember { MutableInteractionSource() }
            val settingsPressed by settingsPress.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .padding(top = 8.dp)
                    // 官方热区 = 24dp 图标 + (8,10,8,10) padding = 40×44dp
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .clickable(
                        interactionSource = settingsPress,
                        indication = null,
                    ) { showSettings = true }
                    .drawBehind {
                        if (settingsPressed) drawRect(Color.Black.copy(alpha = 0.08f))
                    }
                    .semantics { contentDescription = "通话设置" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(com.deepseek.android.R.drawable.ic_checklist_outline_24),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = Color(0xFF3C3C3C),
                )
            }

        }
        // 折叠态聊天记录（官方：完整渲染 + 滚到底 + 固定高度 clip + 底部渐隐，不裁剪条数）
        if (captionAlpha > 0f) {
            val scroll = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = 64.dp)
                    // M399：官方最后一条墨迹到 y=1706（真机截图实测），我们只到 1418 —— 可视区矮了约 105dp。
                    // 高度改成 615dp（底边落在 y≈1868，状态行上沿），底部渐隐 59dp 正好从最后一条下沿开始。
                    .height(615.dp)
                    .clipToBounds()
                    .alpha(captionAlpha),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scroll)
                        .padding(horizontal = 24.dp),
                ) {
                    transcript.forEach { m ->
                        if (m.text.isBlank()) return@forEach
                        if (m.role == "user") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Text(
                                    text = m.text,
                                    fontSize = 17.sp,
                                    lineHeight = 26.sp,
                                    color = Color(0xFF191B23),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Color(0xFFEDF3FE))
                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                )
                            }
                        } else {
                            // 官方通话字幕就是该会话里的普通 AI 消息 → 用聊天页同一个 Markdown 渲染器，
                            // 否则 `**加粗**`、列表、代码块会原样露出星号（M375 用户实测）
                            com.deepseek.android.ui.chat.MarkdownText(
                                text = m.text,
                                bodyColor = Color(0xFF191B23),
                                fontSize = 17.sp,
                                lineHeight = 28.sp,
                                showCodeHeader = false,
                            )
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                    // M398：底部渐隐是 64dp，压在最上面。留够 56dp（+每条消息 20dp）让**最后一条**
                    // 完全落在渐隐之上 —— 否则最新那句会被淡掉，看起来像"没显示出来"。
                    Spacer(Modifier.height(70.dp))
                }
                // 底部渐隐（官方 BottomFade 槽位）
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(59.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, CALL_BG, CALL_BG),
                            ),
                        ),
                )
            }
            // M398：原来只跟 `messages.size` 走 —— 流式回答的**同一句在变长**时不会触发，
            // 而且刚展开时布局还没量完，`maxValue` 是旧的，结果停在"差一点到底"，
            // 最新一句正好被底部渐隐吃掉。现在跟内容指纹走，并且隔帧再补滚一次。
            LaunchedEffect(transcript.size, transcript.lastOrNull()?.text, p > 0.55f) {
                scroll.scrollTo(scroll.maxValue)
                kotlinx.coroutines.delay(60)
                scroll.scrollTo(scroll.maxValue)
            }
        }

        // 光球：位置/尺寸全部由 progress 插值（下滑收球、上滑展开都是连续 morph）
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset { androidx.compose.ui.unit.IntOffset(0, ((orbCenterY - 393f * (1f - 0.706f * p) * orbScale / 2f).dp.toPx()).roundToInt()) }
                // 官方 orb 视图 ≈1.088×屏宽（427dp@1080）；可见直径 = radius×屏宽（聆听 540px）
                .size(393.dp * (1f - 0.706f * p) * orbScale)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { raw = progress.value; vel = 0f; lastT = 0f },
                        onDragEnd = {
                            val collapse = 0.15f * vel + raw > 0.5f
                            settle(collapse, vel)
                        },
                        onDragCancel = { settle(collapse = raw > 0.5f, v = vel) },
                    ) { change, dy ->
                        change.consume()
                        val now = System.nanoTime() / 1e9f
                        if (lastT > 0f) {
                            val dt = (now - lastT).coerceAtLeast(0.008f)
                            vel = vel * 0.6f + (dy / travelPx / dt) * 0.4f
                        }
                        lastT = now
                        raw += dy / travelPx
                        scope.launch { progress.snapTo(rubber(raw)) }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            CallOrb(
                state = orbState,
                audio = if (muted) 0f else level,
                color1 = voice.c1.toArgb(),
                color2 = voice.c2.toArgb(),
                color3 = voice.c3.toArgb(),
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = p > 0.9f) { settle(collapse = false, v = -1f) }
                    .semantics { if (p > 0.9f) contentDescription = "收起通话字幕" },
            )

        }
        // 状态行：官方是**两个固定槽位**（展开态 stageStatusTop / 折叠态 compactStatusTop），
        // 位置**不随 morph 插值**，各自用 20dp 渐变带跟球的上/下沿联动 —— 服务端：
        //   compactStatusAlpha = clamp((orbTop - (compactOrbTop - 20)) / 20, 0, 1)
        // 展开行没有单独的 alpha 字段，但真机观感是「碰到球一上滑就消失、球过中部再渐显、
        // 到顶最清晰」，即同一条 20dp 带作用在球的**下沿**上：
        //   stageStatusAlpha  = clamp((stageStatusTop - orbBottom) / 20, 0, 1)
        // 于是 morph 中间两行都淡出，文字再也不会压在球上。
        val orbViewDp = 393f * (1f - 0.706f * p)          // orb 视图边长（不含呼吸，官方带子用原始 bounds）
        val orbBallDp = orbViewDp * ORB_BALL_VIEW_RATIO    // 可见球直径 = 视图 × 0.5（实测 538px@全屏）
        val orbBallCenterY = orbCenterY + ORB_BALL_DY_FULL + (ORB_BALL_DY_COMPACT - ORB_BALL_DY_FULL) * p
        val orbTopDp = orbBallCenterY - orbBallDp / 2f
        val orbBottomDp = orbBallCenterY + orbBallDp / 2f
        val compactOrbTopDp = ORB_COMPACT_CENTER_Y + ORB_BALL_DY_COMPACT -
            (393f * (1f - 0.706f) * ORB_BALL_VIEW_RATIO) / 2f
        val stageStatusAlpha = ((STATUS_FULL_Y - orbBottomDp) / 20f).coerceIn(0f, 1f)
        val compactStatusAlpha = ((orbTopDp - (compactOrbTopDp - 20f)) / 20f).coerceIn(0f, 1f)

        // 状态槽位：官方 AI 回复时这里显示「说话或轻触打断」胶囊，**取代**状态行（不是叠加）。
        // 真机实测见 ：胶囊中心与状态行文字中心重合（591dp）。
        // 文案/胶囊/三点全部由状态机派生（CallSessionController），别在这里写死分支。
        val statusText = session.statusText
        if (retryPrompt) {
            // M403：可点的重试胶囊（和「说话或轻触打断」同一槽位）
            Box(modifier = Modifier.align(Alignment.TopCenter).offset(y = (statusY - 21.5f).dp)) {
                RetryHint { session.retry() }
            }
        } else if (session.showsInterruptHint) {
            Box(modifier = Modifier.align(Alignment.TopCenter).offset(y = (statusY - 21.5f).dp)) {
                ReplyHint { session.interrupt() }
            }
        } else if (statusText != null) {
            if (stageStatusAlpha > 0.01f) {
                Box(modifier = Modifier.align(Alignment.TopCenter).offset(y = (STATUS_FULL_Y - 10f).dp)) {
                    CallStatusRow(
                        compact = false,
                        text = statusText,
                        alpha = stageStatusAlpha,
                        dots = session.showsDots,
                    ) {}
                }
            }
            if (compactStatusAlpha > 0.01f) {
                Box(modifier = Modifier.align(Alignment.TopCenter).offset(y = (STATUS_COMPACT_Y - 10f).dp)) {
                    CallStatusRow(
                        compact = true,
                        text = statusText,
                        alpha = compactStatusAlpha,
                        dots = session.showsDots,
                    ) {}
                }
            }
        }

        // 底部按钮：麦克风 / 挂断 / 字幕（字幕键随 progress 淡出）
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { androidx.compose.ui.unit.IntOffset(0, ((buttonsY - btnSize / 2).dp.toPx()).roundToInt()) }
                .fillMaxWidth()
                .height(btnSize.dp),
        ) {
            MicButton(
                muted = muted,
                size = btnSize.dp,
                modifier = Modifier.align(Alignment.CenterStart).offset(x = (micX - btnSize / 2).dp),
            ) { session.toggleMute() }
            HangUpButton(
                { askHangUp = true },
                size = btnSize.dp,
                modifier = Modifier.align(Alignment.CenterStart).offset(x = (hangX - btnSize / 2).dp),
            )
            if (p < 0.99f) {
                CaptionsButton(
                    size = btnSize.dp,
                    alpha = 1f - p,
                    modifier = Modifier.align(Alignment.CenterStart).offset(x = (textX - btnSize / 2).dp),
                ) {
                    captions = true
                    settle(collapse = true, v = 1f)
                }
            }
        }

        // 底部收起把手（服务端：64×48dp 点击区 + ic_call_collapse_vector 64×24dp 图标）。
        // 官方行为：向下拖球时渐显、往上提时渐隐 —— alpha 跟 progress 走。
        // 位置取自真机实测：图标墨迹底 2280px、顶 2248px（距物理底边 119..152px）。
        if (p > 0.02f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 25.5.dp)
                    .size(width = 64.dp, height = 48.dp)
                    .alpha(p.coerceIn(0f, 1f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { settle(collapse = p < 0.5f, v = 1f) }
                    .semantics { contentDescription = "收起通话" },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_call_collapse_vector),
                    contentDescription = null,
                    modifier = Modifier.size(width = 64.dp, height = 24.dp),
                )
            }
        }

        // 底部免责声明（官方：12sp，字底距物理底边 45px≈16dp；本体 box 底再多留 11dp
        // 抵消 12sp 的行高/下沉），文字与收起把手都不避让系统导航条。
        Text(
            text = "回答由 AI 生成，仅供参考",
            fontSize = 12.sp,
            color = Color(0xFFE2E2E2),
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 11.dp),
        )
    }

    if (showSettings) {
        CallSettingsSheet(
            currentVoiceId = voiceIdState,
            currentSearchEnabled = LocalContext.current.let { com.deepseek.android.data.SettingsStore(it).callSearchEnabled },
            onConfirm = { newVoice, searchEnabled ->
                // 官方对应 CallUpdateRequest{voiceId, searchEnabled} → POST /api/v0/call/update；
                // 自建方案没有官方会话，落在本地设置里（并在 CALL-DIFF 里记录这个差异）
                val store = com.deepseek.android.data.SettingsStore(context)
                store.voiceId = newVoice
                store.callSearchEnabled = searchEnabled
                voiceIdState = newVoice
                showSettings = false
            },
            onDismiss = { showSettings = false },
        )
    }

    if (askHangUp) {
        HangUpDialog(
            onCancel = { askHangUp = false },
            onConfirm = {
                askHangUp = false
                session.end()
                player.stop()
                // 挂断：把本次通话新增的轮次并进同一会话（官方挂断后聊天页能看到）
                onHangUp(transcript.drop(initialCount))
            },
        )
    }
}

/** 状态行（三点 loading + 文案）。官方展开/折叠各有一个固定槽位，本组件只负责内容 + alpha。 */
/**
 * 播完一句 TTS；首包真正出声时回调一次 [onStarted]（用来把状态从「正在思考」推进到「播报」）。
 * 取消协程时会 stop 播放器，避免"打断了声音还在响"。
 */
private suspend fun speakSentence(
    player: TtsStreamPlayer,
    text: String,
    voiceId: String,
    onStarted: () -> Unit,
) = suspendCancellableCoroutine { cont ->
    player.play(
        text = text,
        voiceId = voiceId,
        onStart = onStarted,
        onEnd = { if (cont.isActive) cont.resume(Unit) },
        onError = { if (cont.isActive) cont.resume(Unit) },
    )
    cont.invokeOnCancellation { player.stop() }
}

/**
 * M393：单段 TTS 的超时预算。
 *
 * 原来固定 12s，但一段 91 字的回复念出来就是 14s —— 自测里 12s 一到就把还在播的段掐了，
 * 用户听到的是「说到一半突然没了」。按字数给预算（中文约 5~6 字/秒，取 4 字/秒保守值），
 * 再加 12s 给请求/起播，上限 60s 兜底；真正的卡死由 OkHttp 的 30s readTimeout 收住。
 */
private fun segBudgetMs(text: String): Long = (12_000L + text.length * 250L).coerceAtMost(60_000L)

@Composable
private fun CallStatusRow(compact: Boolean, text: String, alpha: Float, dots: Boolean, onLongPress: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(alpha)
            .pointerInput(Unit) { detectTapGestures(onLongPress = { onLongPress() }) },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dots) {
            LoadingDots(compact = compact)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            fontSize = 14.5.sp,
            lineHeight = 20.sp,
            color = Color(0xFF7E8085),
        )
    }
}

/** 三点 loading（服务端/wh）：展开/紧凑两套尺寸与节奏。 */@Composable
private fun LoadingDots(compact: Boolean) {
    val dotColor = Color(0xFFD4D4D4)
    val period = if (compact) 1000 else 1500
    val stagger = if (compact) 500f else 200f
    val tr = rememberInfiniteTransition(label = "loadingDots")
    val phase by tr.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(period, easing = LinearEasing), RepeatMode.Restart),
        label = "dotsPhase",
    )
    Box(
        modifier = Modifier.size(width = (if (compact) 21.6f else 36f).dp, height = (if (compact) 16f else 23f).dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy((if (compact) 3.6f else 7f).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(3) { i ->
                val ph = ((phase - i * stagger / period) % 1f + 1f) % 1f
                if (compact) {
                    val a = 0.35f + 0.65f * (0.5f + 0.5f * kotlin.math.sin(2.0 * Math.PI * ph).toFloat())
                    Box(Modifier.size(5.4.dp).background(dotColor.copy(alpha = a), CircleShape))
                } else {
                    val k = kotlin.math.sin(Math.PI * ph).toFloat()
                    Box(Modifier.size((4f + 3f * k).dp).background(dotColor, CircleShape))
                }
            }
        }
    }
}

/**
 * 「说话或轻触打断」胶囊（官方 CallReplyHint / ）。
 *
 * 交付文档 `07/02`  曾判定它是死代码（`z5 && z6` 恒 false），但**真机上它是会显示的**：
 * 用户 2026-11-21 截到 AI 回复中的实拍，
 * 尺寸按那张图逐像素量（1080×2400 / 密度 2.75）：
 *   胶囊 157.5×45.5dp、圆角 ≈16dp、**纯白填充**（不是渐变）、页面底色 #F8F8F8；
 *   图标 ■ 墨迹 11.6dp、颜色 **#D2D2D2**（很浅）；图标↔文字间距 9dp；
 *   文字 15sp、颜色 **#757575**；左右内边距 ≈17dp；
 *   下方 1–2px 极淡投影（药丸正下方 237 vs 底色 248）。
 * 位置：胶囊中心与状态行文字中心重合（591dp）→ 它是**接在状态行槽位**上的。
 */
/** M403：连续失败两次后的重试入口（沿用「说话或轻触打断」的白胶囊样式）。 */
@Composable
private fun RetryHint(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .height(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(Color.White)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(9.dp).clip(CircleShape).background(Color(0xFFE5484D)),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "网络暂时无法连接 · 点此重试",
            fontSize = 15.sp,
            color = Color(0xFF757575),
        )
    }
}
@Composable
private fun ReplyHint(onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            // 实测官方胶囊**没有投影**（药丸下方仅 1px 抗锯齿 237，其余 248 = 底色），
            // 所以这里不画 shadow，只保留白底 + 圆角。
            .clip(shape)
            .background(Color.White)
            .clickable(onClick = onClick)
            .height(46.dp)
            .padding(horizontal = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.ic_stop_fill_20),
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            colorFilter = ColorFilter.tint(Color(0xFFD2D2D2)),
        )
        Text("说话或轻触打断", fontSize = 15.sp, lineHeight = 20.sp, color = Color(0xFF757575))
    }
}

@Composable
private fun MicButton(muted: Boolean, size: Dp = 80.dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    CallCircle(label = if (muted) "打开麦克风" else "关闭麦克风", size = size, modifier = modifier, onClick = onClick) {
        Image(
            painter = painterResource(
                if (muted) R.drawable.ic_mute_filled_20 else R.drawable.ic_mic_filled_20,
            ),
            contentDescription = null,
            modifier = Modifier.size(38.dp * (size.value / 80f)),
            colorFilter = ColorFilter.tint(BTN_GLYPH),
        )
    }
}

@Composable
private fun HangUpButton(onClick: () -> Unit, size: Dp = 80.dp, modifier: Modifier = Modifier) {
    CallCircle(label = "结束通话", size = size, modifier = modifier, onClick = onClick) {
        Image(
            painter = painterResource(R.drawable.ic_call_hang_up),
            contentDescription = null,
            modifier = Modifier.size(40.dp * (size.value / 80f)),
            colorFilter = ColorFilter.tint(Color(0xFFEF4444)),
        )
    }
}

@Composable
private fun CaptionsButton(size: Dp = 80.dp, alpha: Float = 1f, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // 服务端 中文是「文」字形；用户要求只把字重加粗，尺寸保持原样
    CallCircle(label = "显示通话字幕", size = size, modifier = modifier, onClick = onClick) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(modifier = Modifier.size(30.dp)) {
                val paint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = android.graphics.Color.parseColor("#545557")
                    this.alpha = (255 * alpha).toInt().coerceIn(0, 255)
                    typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                    textSize = 23.sp.toPx()
                    textAlign = android.graphics.Paint.Align.CENTER
                }
                val fm = paint.fontMetrics
                drawContext.canvas.nativeCanvas.drawText(
                    "文",
                    this.size.width / 2f,
                    this.size.height / 2f - (fm.ascent + fm.descent) / 2f,
                    paint,
                )
            }
        }
    }
}

/**
 * 官方按钮投影（07/01 ，实证 p11:288）：
 * `Modifier.shadow(elevation=40, color=黑 alpha 0.12*shadowFactor, offsetY=8dp, spread=52)`；
 * 浅色页 `shadowFactor = 1.0`，所以是**模糊 40dp + 下移 8dp + 黑 12%**。
 *
 * 为什么不用 `Modifier.shadow` / `Surface(shadowElevation=)`：
 * ① Compose 1.7 的 shadow 不能指定模糊半径和 Y 偏移，做不出官方这种「宽而软、整体偏下」的投影；
 * ② 更要紧的是——我们的调用链里有 `.clip(CircleShape)`，而 Surface 会把 shadow 接在外部 modifier
 *    之后，整块投影被圆裁掉，等于**完全没有阴影**（M362 前就是这个状态，实测按钮下方就是纯底色）。
 * 这里改用 `Paint.setShadowLayer` 自己画：实体填白（被非透明的 Surface 完全盖住），只留投影。
 */
private fun Modifier.liquidGlassShadow(diameter: Dp): Modifier = drawBehind {
    val r = diameter.toPx() / 2f
    val blurPx = 40.dp.toPx()
    val dyPx = 8.dp.toPx()
    drawIntoCanvas { canvas ->
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.color = android.graphics.Color.WHITE
        paint.setShadowLayer(blurPx, 0f, dyPx, android.graphics.Color.argb(27, 0, 0, 0)) // 实测 0.106（官方边缘暗 11.7/248）
        canvas.nativeCanvas.drawCircle(center.x, center.y, r, paint)
    }
}

/**
 * 官方 `LiquidGlassButton`（p11.f）四层叠加，见 docs/call-re-v3/07/01：
 * - 垂直渐变描边 0.5dp：primary alpha 0.8 → 0.06（中点）→ 0.8；
 * - 容器白底、圆形；阴影 blur 40dp、黑 alpha 0.12、offset (0,8dp)；
 * - 按下 1.0→1.08 放大（TouchdownScaleIndication）；图标 alpha 0.5。
 */
@Composable
private fun CallCircle(
    label: String,
    size: Dp = 80.dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = LocalDsColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 1.08f else 1f,
        animationSpec = androidx.compose.animation.core.spring(stiffness = 900f, dampingRatio = 0.6f),
        label = "glassPress",
    )
    // M357：官方那条 primary 渐变描边在 0.5dp 下渲染成一圈蓝边，比官方截图明显，先去掉；
    // 回到之前的「白圆 + 柔和阴影 + 满不透明图标」，仅保留按下 1.08 的触感。
    // M365：阴影按官方参数自己画（liquidGlassShadow），必须放在 .clip 之前才不会被裁掉。
    Surface(
        shape = CircleShape,
        color = Color.White,
        modifier = modifier
            .size(size)
            .liquidGlassShadow(size)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics { contentDescription = label },
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/**
 * 光球（当前线上实现）：官方 `fluid_blob.agsl` + 音色调色板 + 窄亮边。
 * 官方真 shader 的移植版在 `CallOrb.kt` / `res/raw/orb.agsl`（WIP，视觉未对上，暂不启用）。
 */
@Composable
private fun CallBlob(voice: DsVoice, size: Dp, soft: Float = 0f, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(voice.c1),
    ) {
        FluidBlob(
            params = FluidBlobParams(
                color1 = voice.c1,
                color2 = voice.c2,
                color3 = voice.c3,
                scale = 1.45f + 2.2f * soft,
                offsetY = 0.82f,
            ),
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val band = (1.45f + 0.25f * soft) * density
            val glowA = 0.22f + 0.30f * soft
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.72f to Color.Transparent,
                        0.90f to Color(0xFFE9FEFF).copy(alpha = glowA * 0.55f),
                        1.00f to Color.Transparent,
                    ),
                    center = c,
                    radius = r * 1.22f,
                ),
                radius = r * 1.22f,
                center = c,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        ((r - band * 2.2f) / r).coerceIn(0f, 1f) to Color.Transparent,
                        ((r - band) / r).coerceIn(0f, 1f) to Color(0xFFE9FEFF).copy(alpha = 0.92f + 0.08f * soft),
                        ((r - band * 0.35f) / r).coerceIn(0f, 1f) to Color(0xFFF6FFFF).copy(alpha = 0.98f + 0.02f * soft),
                        1.0f to Color.Transparent,
                    ),
                    center = c,
                    radius = r,
                ),
                radius = r,
                center = c,
            )
        }
    }
}

/** 官方「是否挂断当前通话？」确认框（M345 实测：289×124dp、标题区 76dp、按钮行 48dp、1px 分隔线）。 */
@Composable
private fun HangUpDialog(onCancel: () -> Unit, onConfirm: () -> Unit) {
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            shadowElevation = 24.dp,
            modifier = Modifier.width(289.dp).offset(y = 1.dp),
        ) {
            Column {
                Box(
                    modifier = Modifier.fillMaxWidth().height(76.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "是否挂断当前通话？",
                        fontSize = 17.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF0F0F0F),
                        textAlign = TextAlign.Center,
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = Color(0xFFD4D4D4))
                Row(modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onCancel),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("取消", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color(0xFF7D7F85))
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFFD4D4D4)))
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onConfirm),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("确认", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color(0xFFEF4444))
                    }
                }
            }
        }
    }
}

/**
 * 本机麦克风电平（0..1）：只做 RMS，不落文件、不上传。
 * 没有 RECORD_AUDIO 权限时返回 0（球只剩呼吸，不会弹权限框）。
 */
@Composable
private fun rememberMicLevel(enabled: Boolean): Float {
    val context = LocalContext.current
    var level by remember { mutableFloatStateOf(0f) }
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { level = 0f }
        val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return@DisposableEffect onDispose { level = 0f }
        val scope = kotlinx.coroutines.CoroutineScope(Dispatchers.IO)
        val job = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(
                16000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            val rec = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    16000,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    max(minBuf, 4096),
                )
            } catch (t: Throwable) {
                null
            }
            if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
                rec?.release()
                return@launch
            }
            val buf = ShortArray(1024)
            var smooth = 0f
            try {
                rec.startRecording()
                while (isActive) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n > 0) {
                        var sum = 0.0
                        for (i in 0 until n) {
                            val v = buf[i] / 32768f
                            sum += (v * v).toDouble()
                        }
                        val rms = sqrt(sum / n).toFloat()
                        smooth = if (rms > smooth) smooth + (rms - smooth) * 0.6f else smooth * 0.85f
                        level = (smooth * 6f).coerceIn(0f, 1f)
                    }
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { rec.stop() }
                rec.release()
                level = 0f
            }
        }
        onDispose {
            job.cancel()
            level = 0f
        }
    }
    return level
}

private fun formatDuration(totalSeconds: Int): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%02d:%02d".format(m, s)
}
