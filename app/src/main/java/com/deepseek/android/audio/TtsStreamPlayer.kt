package com.deepseek.android.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withPermit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * M324：朗读流式播放（公共 TTS 的 PCM 流 → AudioTrack 边收边播）。
 *
 * 官方 `/v1/tools/tts` 的 PCM 响应：`audio/pcm; rate=24000; encoding=signed-integer; bits=16; channels=1`，
 * chunked；首包到达即出声。
 *
 * 关键修复：
 * - M333：chunk 长度经常是奇数（25 个里 11 个），用 [Pcm16Assembler] 把落单字节留到下一次，避免采样错位；
 * - M336：`Pcm16Assembler.push` 曾经把整个 16KB 读缓冲当有效数据返回，导致播放的是“旧数据反复拼接”
 *   （电流音 + 断断续续）。现在按 usable 截断，单测覆盖；
 * - M334/M335：4s 缓冲 + 1s 预缓冲、每次播放一个 token（旧协程不会继续跑）、track 各管各的、短写重试。
 *
 * M337：数据正确后恢复“边收边播”（此前为了绕开不确定因素临时改成整段下载 + MediaPlayer，
 * 首屏要多等 1–2s；现在流式回归，首声约 1s）。
 */
class TtsStreamPlayer(
    private val baseUrl: String,
    /** M653：改成**运行时取 key** —— release 包的 BuildConfig.API_KEY 是空的（M651 的安全修复），
     *  这里如果继续用编译期常量，请求会带 `Bearer `（空）→ 401 → 界面报"朗读失败（下载为空）"。 */
    private val apiKeyProvider: () -> String,
    /** M399：传了就用它申请 AudioFocus（通话页这么做）；没有的地方传 null，行为不变。 */
    private val appContext: android.content.Context? = null,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private var track: AudioTrack? = null
    private var job: Job? = null
    private val playSeq = AtomicInteger(0)

    /**
     * M399：通话页播放前申请 AudioFocus。
     *
     * 用户反馈"AI 大部分时候不说话，只偶尔回一句"。系统日志里能看到的异常信号是
     * `dumpsys media.audio_flinger` 里我们这条 track 的 **G db = -inf**（等于被静音），
     * 而声道/音量都正常（STREAM_MUSIC 12/30、未静音）。不申请焦点时，ROM 的焦点/独占逻辑
     * 完全可能把一条"没人要焦点"的媒体流压掉，所以这里补上标准做法：
     * 播报前 TRANSIENT_MAY_DUCK 拿焦点，播完/被打断立刻放掉。
     */
    private var focusRequest: android.media.AudioFocusRequest? = null

    private fun grabFocus() {
        val ctx = appContext ?: return
        runCatching {
            val am = ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
            android.util.Log.i(
                "CallTts",
                "streamVol=${am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)}/" +
                    "${am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)}" +
                    " muted=${am.isStreamMute(android.media.AudioManager.STREAM_MUSIC)}",
            )
            val attrs = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = android.media.AudioFocusRequest
                .Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .build()
            val res = am.requestAudioFocus(req)
            android.util.Log.i("CallTts", "requestAudioFocus -> $res")
            focusRequest = req
        }
    }

    private fun dropFocus() {
        val ctx = appContext ?: return
        val req = focusRequest ?: return
        focusRequest = null
        runCatching {
            val am = ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
            am.abandonAudioFocusRequest(req)
        }
    }

    /**
     * M394：预取缓存。当前段还在播的时候就把下一段的整段 PCM 要回来，
     * 下一段开始时直接内存播放 —— 段间那 1.3s 的首字节等待（用户听到的"隔一段停一下"）就没了。
     */
    private data class Clip(val bytes: ByteArray, val rate: Int)

    private val clips = object : LinkedHashMap<String, Clip>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Clip>?): Boolean = size > 6
    }
    private val downloading = HashSet<String>()
    private val prefetchSemaphore = kotlinx.coroutines.sync.Semaphore(2)
    private val prefetchScope = kotlinx.coroutines.CoroutineScope(
        Dispatchers.IO + kotlinx.coroutines.SupervisorJob(),
    )

    /** M652：公开 TTS 接口只认 `stella` / ；界面上其它音色统一落到 stella。 */
    private fun publicVoiceId(id: String): String = if (id == "tide") "tide" else "stella"

    private fun cacheKey(voiceId: String, text: String) = voiceId + "\u0000" + text

    /** M394：预取 [text] 的整段 PCM。重复调用/已在下载/已缓存都直接返回。 */
    fun prefetch(text: String, voiceId: String, sampleRate: Int = 24000) {
        val key = cacheKey(voiceId, text)
        synchronized(clips) {
            if (clips.containsKey(key) || !downloading.add(key)) return
        }
        prefetchScope.launch {
            prefetchSemaphore.withPermit {
            try {
                val clip = downloadPcm(text, voiceId, sampleRate)
                if (clip != null) {
                    synchronized(clips) { clips[key] = clip }
                    android.util.Log.i("CallTts", "prefetch ready ${clip.bytes.size}B audio=${clip.bytes.size * 500L / clip.rate}ms")
                }
            } catch (e: Exception) {
                android.util.Log.w("CallTts", "prefetch failed: ${e.message}")
            } finally {
                synchronized(clips) { downloading.remove(key) }
            }
            }
        }
    }

    /** 整段下载（不播）。给 [prefetch] 用。 */
    private suspend fun downloadPcm(text: String, voiceId: String, sampleRate: Int): Clip? =
        withContext(Dispatchers.IO) {
            // M652：公开 TTS 接口只支持 stella / tide 两个音色（真接口验证：其它 id 直接 400
        //   "Invalid voice_id: supported values are 'stella' (default), 'tide'"），
        // 之前把界面上的音色 id 原样发过去 → 400 → 界面显示"朗读失败（下载为空）"。
        val payload = """{"text":${jsonEscape(text)},"voice_id":"${publicVoiceId(voiceId)}","format":"pcm"}"""
            val request = Request.Builder()
                .url(baseUrl.trimEnd('/') + "/tools/tts")
                .header("Authorization", "Bearer ${apiKeyProvider()}")
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body ?: return@use null
                val ct = response.header("Content-Type").orEmpty()
                val rate = Regex("rate=(\\d+)").find(ct)?.groupValues?.get(1)?.toIntOrNull() ?: sampleRate
                val out = ByteArrayOutputStream(maxOf(64 * 1024, rate * 2))
                val buf = ByteArray(16 * 1024)
                val input = body.byteStream()
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                }
                if (out.size() < 2) null else Clip(trimSilence(out.toByteArray(), rate), rate)
            }
        }

    /** 播放 [text]，首包到达即开始出声；回调只在仍是当前这一轮时触发。 */
    fun play(
        text: String,
        voiceId: String,
        sampleRate: Int = 24000,
        /** 真正开始出声（AudioTrack.play）时回调一次，用于区分「加载中」和「播放中」。 */
        onStart: () -> Unit = {},
        onEnd: () -> Unit,
        onError: (String) -> Unit,
    ) {
        stop()
        val token = playSeq.incrementAndGet()
        val hit = synchronized(clips) { clips.remove(cacheKey(voiceId, text)) }
        if (hit != null) {
            android.util.Log.i("CallTts", "play from prefetch bytes=${hit.bytes.size}")
            if (appContext != null) {
                job = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    playViaMedia(hit, token, onStart, onEnd, onError)
                }
            } else {
                startPcmPlayback(hit, token, onStart, onEnd, onError)
            }
            return
        }
        // M402：有 Context（通话页）时改走 MediaPlayer —— AudioTrack 这条路在这台机器上
        // 日志一切正常（真实 PCM、拿到焦点、state=3、播满全长）但用户听不到，换引擎是唯一可靠解法。
        if (appContext != null) {
            job = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                // M409：先试边下边播；失败则回退到整段下载
                val streamed = runCatching {
                    playStreaming(text, voiceId, sampleRate, token, onStart)
                }.getOrDefault(false)
                if (streamed) {
                    if (token == playSeq.get()) onEnd()
                    return@launch
                }
                val clip = downloadPcm(text, voiceId, sampleRate)
                if (clip == null) {
                    android.util.Log.w("CallTts", "media download failed")
                    if (token == playSeq.get()) onError("朗读失败（下载为空）")
                    return@launch
                }
                playViaMedia(clip, token, onStart, onEnd, onError)
            }
            return
        }
        job = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            var localTrack: AudioTrack? = null
            val alive = { token == playSeq.get() }
            try {
                // M652：公开 TTS 接口只支持 stella / tide 两个音色（真接口验证：其它 id 直接 400
        //   "Invalid voice_id: supported values are 'stella' (default), 'tide'"），
        // 之前把界面上的音色 id 原样发过去 → 400 → 界面显示"朗读失败（下载为空）"。
        val payload = """{"text":${jsonEscape(text)},"voice_id":"${publicVoiceId(voiceId)}","format":"pcm"}"""
                val request = Request.Builder()
                    .url(baseUrl.trimEnd('/') + "/tools/tts")
                    .header("Authorization", "Bearer ${apiKeyProvider()}")
                    .header("Content-Type", "application/json")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        if (alive()) onError("朗读失败（HTTP ${response.code}）")
                        return@use
                    }
                    val body = response.body ?: run {
                        if (alive()) onError("朗读响应为空")
                        return@use
                    }
                    // 以服务端 Content-Type 为准（rate/bits/channels），拿不到再回落
                    val ct = response.header("Content-Type").orEmpty()
                    android.util.Log.i(
                        "CallTts",
                        "resp code=${response.code} ct=$ct len=${response.header("Content-Length")} text=${text.take(24)}",
                    )
                    val rate = Regex("rate=(\\d+)").find(ct)?.groupValues?.get(1)?.toIntOrNull() ?: sampleRate
                    val bits = Regex("bits=(\\d+)").find(ct)?.groupValues?.get(1)?.toIntOrNull() ?: 16
                    val channels = Regex("channels=(\\d+)").find(ct)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                    if (bits != 16 || channels != 1) {
                        if (alive()) onError("朗读返回了不支持的格式（${bits}bit/${channels}ch）")
                        return@use
                    }
                    val t = buildTrack(rate)
                    localTrack = t
                    track = t

                    val input = body.byteStream()
                    val chunk = ByteArray(16 * 1024)
                    // 1s 预缓冲后再出声：起播稳定，又不会像整段下载那样慢
                    val preTarget = maxOf(8192, rate * 2)
                    val pre = ByteArrayOutputStream(preTarget * 2)
                    val assembler = Pcm16Assembler()
                    var endedFlag = false
                    var started = false
                    var framesWritten = 0L
                    var warnedLow = false
                    // M393：段内停顿定位用的时间戳（elapsedRealtime，ms）
                    val tHdr = android.os.SystemClock.elapsedRealtime()
                    var tFirstByte = 0L
                    var tPlay = 0L
                    var lastArrival = 0L
                    var maxGap = 0L
                    var stalls = 0
                    var writeMs = 0L
                    var bytesRead = 0L
                    var reads = 0

                    while (alive()) {
                        val n = input.read(chunk)
                        if (n <= 0) break
                        bytesRead += n
                        reads++
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (tFirstByte == 0L) {
                            tFirstByte = now
                            android.util.Log.i("CallTts", "first byte after ${now - tHdr}ms")
                        } else {
                            val gap = now - lastArrival
                            if (gap > maxGap) maxGap = gap
                            if (gap > 250) {
                                stalls++
                                android.util.Log.w("CallTts", "read stall ${gap}ms at +${now - tHdr}ms")
                            }
                        }
                        lastArrival = now
                        val src = assembler.push(chunk, n)
                        val len = src.size
                        if (len <= 0) continue

                        val w0 = android.os.SystemClock.elapsedRealtime()
                        if (!started) {
                            pre.write(src, 0, len)
                            if (pre.size() < preTarget) continue
                            if (!alive()) break
                            val bytes = pre.toByteArray()
                            pre.reset()
                            framesWritten += writeShorts(t, bytes, 0, bytes.size, alive)
                            grabFocus()
                            t.play()
                            started = true
                            tPlay = android.os.SystemClock.elapsedRealtime()
                            android.util.Log.i(
                                "CallTts",
                                "first audio chunk -> AudioTrack.play state=${t.playState}",
                            )
                    if (alive()) onStart()
                        } else {
                            framesWritten += writeShorts(t, src, 0, len, alive)
                            if (!warnedLow) {
                                val head = runCatching { t.playbackHeadPosition.toLong() }.getOrDefault(0L)
                                if (framesWritten - head < rate / 5) {
                                    warnedLow = true
                                    android.util.Log.w(
                                        "TtsStreamPlayer",
                                        "low playback buffer: ${framesWritten - head} frames",
                                    )
                                }
                            }
                        }
                        writeMs += android.os.SystemClock.elapsedRealtime() - w0
                    }
                    // M398：**短段永远是静音的根因**。预缓冲要求攒满 1s 才开播，
                    // 而"你呢？""hi"这种段总共才 0.76s 音频 → 永远到不了阈值 → 数据读完了也没播，
                    // 表现就是"这句他根本没回我"（日志里 frames=0 started=false，但 bytes=36480 是齐的）。
                    // 所以流结束时把预缓冲里剩下的直接播掉。
                    if (!started && alive() && pre.size() >= 2) {
                        val bytes = pre.toByteArray()
                        pre.reset()
                        framesWritten += writeShorts(t, bytes, 0, bytes.size, alive)
                        grabFocus()
                        t.play()
                        started = true
                        tPlay = android.os.SystemClock.elapsedRealtime()
                        android.util.Log.i("CallTts", "eof flush -> AudioTrack.play (短段 ${bytes.size}B)")
                        if (alive()) onStart()
                    }
                    val tEof = android.os.SystemClock.elapsedRealtime()
                    var drainWait = 0L
                    if (alive() && started) {
                        // M393：实测这台机器 `playbackHeadPosition` 恒为 0（连跑两轮自测都是 head=0），
                        // 靠它判断"播完了"只会白等满上限——就是"说完话到重新开麦一大段死等"。
                        // 改成按墙钟排期：起播时刻 + 这段音频本来该播的时长 + 120ms 尾巴。
                        // 写不阻塞（段短于缓冲）时按真实时长等；写阻塞（段长于缓冲）时 EOF 已经接近播完。
                        val expectMs = framesWritten * 1000L / rate.coerceAtLeast(1)
                        val targetEnd = tPlay + expectMs + 120L
                        while (alive()) {
                            if (android.os.SystemClock.elapsedRealtime() >= targetEnd) break
                            delay(20)
                        }
                        drainWait = android.os.SystemClock.elapsedRealtime() - tPlay - expectMs
                    }
                    android.util.Log.i(
                        "CallTts",
                        "play end frames=" + framesWritten + " started=" + started +
                            " audio=" + (framesWritten * 1000L / rate.coerceAtLeast(1)) + "ms" +
                            " hdr->byte=" + (if (tFirstByte > 0) tFirstByte - tHdr else -1L) + "ms" +
                            " byte->play=" + (if (tPlay > 0) tPlay - tFirstByte else -1L) + "ms" +
                            " byte->eof=" + (if (tFirstByte > 0) tEof - tFirstByte else -1L) + "ms" +
                            " tail=" + drainWait + "ms" +
                            " write=" + writeMs + "ms" +
                            " maxGap=" + maxGap + "ms stalls=" + stalls +
                            " bytes=" + bytesRead + " reads=" + reads,
                    )
        if (alive()) onEnd()
                    endedFlag = true
                }
            } catch (e: Exception) {
                android.util.Log.e("CallTts", "play failed: ${e.message}")
        if (alive()) onError(e.message ?: "朗读失败")
            } finally {
                releaseTrack(localTrack)
            }
        }
    }

    /**
     * M394：播一段已经在内存里的 PCM（预取命中）。先把约 0.4s 填进缓冲再 `play()`，
     * 避免起播瞬间欠载；其余阻塞写完，最后按墙钟等它播完（`playbackHeadPosition` 这台机器恒为 0）。
     */
    private fun startPcmPlayback(
        clip: Clip,
        token: Int,
        onStart: () -> Unit,
        onEnd: () -> Unit,
        onError: (String) -> Unit,
    ) {
        job = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            val alive = { token == playSeq.get() }
            var localTrack: AudioTrack? = null
            try {
                val t = buildTrack(clip.rate)
                localTrack = t
                track = t
                val pre = minOf(clip.bytes.size, (clip.rate * 2 * 4 / 10) / 2 * 2)
                var frames = writeShorts(t, clip.bytes, 0, pre, alive)
                grabFocus()
                t.play()
                onStart()
                val tPlay = android.os.SystemClock.elapsedRealtime()
                frames += writeShorts(t, clip.bytes, pre, clip.bytes.size - pre, alive)
                val expectMs = frames * 1000L / clip.rate.coerceAtLeast(1)
                val targetEnd = tPlay + expectMs + 120L
                while (alive() && android.os.SystemClock.elapsedRealtime() < targetEnd) delay(20)
                android.util.Log.i(
                    "CallTts",
                    "play pcm end frames=$frames audio=${expectMs}ms tail=" +
                        (android.os.SystemClock.elapsedRealtime() - targetEnd) + "ms",
                )
                if (alive()) onEnd()
            } catch (e: Exception) {
                android.util.Log.e("CallTts", "play pcm failed: ${e.message}")
                if (alive()) onError(e.message ?: "朗读失败")
            } finally {
                releaseTrack(localTrack)
            }
        }
    }

    /** 24kHz/mono/16bit 的流式 track，缓冲 4s。 */
    private fun buildTrack(rate: Int): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            rate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferBytes = maxOf(minBuf * 4, rate * 2 * 4)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
            .also { it.setVolume(1f) }
    }

    /** M394：这一轮说完了/被打断了，别再为已经不播的段预取。 */
    fun cancelPrefetches() {
        prefetchScope.coroutineContext.cancelChildren()
        synchronized(clips) { clips.clear() }
    }

    /**
     * M410: 去掉段首/段尾的静音（各留 60ms）。服务端每段前后都带几百毫秒静音，
     * 70 字一段时这些静音会在每个接缝处叠加，正是用户说的"还能明显感到的间隔"。
     */
    private fun trimSilence(pcm: ByteArray, rate: Int): ByteArray {
        val frames = pcm.size / 2
        if (frames < 8) return pcm
        val threshold = 200 // ≈ -44 dBFS
        fun sampleAt(i: Int): Int {
            val off = i * 2
            val v = (((pcm[off + 1].toInt() and 0xFF) shl 8) or (pcm[off].toInt() and 0xFF)).toShort().toInt()
            return if (v < 0) -v else v
        }
        var first = -1
        var last = -1
        for (i in 0 until frames) {
            if (sampleAt(i) > threshold) {
                if (first < 0) first = i
                last = i
            }
        }
        if (first < 0 || last <= first) return pcm
        val pad = rate / 1000 * 60 // 60ms
        val from = (first - pad).coerceAtLeast(0)
        val to = (last + pad).coerceAtMost(frames - 1)
        val newFrames = to - from + 1
        if (newFrames >= frames) return pcm
        android.util.Log.i(
            "CallTts",
            "trim silence: " + ((frames - newFrames) * 1000 / rate) + "ms removed (" + frames + " -> " + newFrames + " frames)",
        )
        return pcm.copyOfRange(from * 2, (to + 1) * 2)
    }
    private var mediaPlayer: MediaPlayer? = null
    private var mediaFileSeq = 0

    /** 把整段 PCM 写成 WAV（44 字节头 + PCM16LE 单声道）。 */
    private fun writeWav(file: java.io.File, pcm: ByteArray, rate: Int) {
        val out = java.io.BufferedOutputStream(file.outputStream(), 64 * 1024)
        try {
            val dataLen = pcm.size
            val hdr = ByteArray(44)
            fun put32(off: Int, v: Int) {
                hdr[off] = (v and 0xFF).toByte()
                hdr[off + 1] = ((v shr 8) and 0xFF).toByte()
                hdr[off + 2] = ((v shr 16) and 0xFF).toByte()
                hdr[off + 3] = ((v shr 24) and 0xFF).toByte()
            }
            fun put16(off: Int, v: Int) {
                hdr[off] = (v and 0xFF).toByte()
                hdr[off + 1] = ((v shr 8) and 0xFF).toByte()
            }
            "RIFF".toByteArray().copyInto(hdr, 0)
            put32(4, 36 + dataLen)
            "WAVE".toByteArray().copyInto(hdr, 8)
            "fmt ".toByteArray().copyInto(hdr, 12)
            put32(16, 16)
            put16(20, 1)
            put16(22, 1)
            put32(24, rate)
            put32(28, rate * 2)
            put16(32, 2)
            put16(34, 16)
            "data".toByteArray().copyInto(hdr, 36)
            put32(40, dataLen)
            out.write(hdr)
            // M403: 25ms 淡入/淡出，段与段之间不再硬切（原来是波形突变的“咔”声）
            val data = pcm.copyOf()
            val frames = data.size / 2
            val fadeFrames = minOf(frames / 4, rate * 25 / 1000)
            for (i in 0 until fadeFrames) {
                val g = i.toFloat() / fadeFrames.coerceAtLeast(1)
                fadeSample(data, i, g)
                fadeSample(data, frames - 1 - i, g)
            }
            out.write(data)
        } finally {
            out.close()
        }
    }

    /** 16bit LE 单声道：把第 [index] 个采样乘以 [gain]。 */
    private fun fadeSample(data: ByteArray, index: Int, gain: Float) {
        val off = index * 2
        if (off < 0 || off + 1 >= data.size) return
        val v = (((data[off + 1].toInt() and 0xFF) shl 8) or (data[off].toInt() and 0xFF)).toShort()
        val scaled = (v * gain).toInt().coerceIn(-32768, 32767).toShort()
        data[off] = (scaled.toInt() and 0xFF).toByte()
        data[off + 1] = ((scaled.toInt() shr 8) and 0xFF).toByte()
    }
    /** 用 MediaPlayer 播一段已经拿到的 PCM（写临时 WAV → 播）。 */
    private suspend fun playViaMedia(
        clip: Clip,
        token: Int,
        onStart: () -> Unit,
        onEnd: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val ctx = appContext ?: return
        val alive = { token == playSeq.get() }
        var mp: MediaPlayer? = null
        try {
            val file = java.io.File(ctx.cacheDir, "tts_" + (mediaFileSeq++ % 4) + ".wav")
            writeWav(file, clip.bytes, clip.rate)
            val player = MediaPlayer()
            mp = player
            mediaPlayer = player
            player.setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            val done = kotlinx.coroutines.CompletableDeferred<Unit>()
            player.setOnCompletionListener { done.complete(Unit) }
            player.setOnErrorListener { _, what, extra ->
                android.util.Log.e("CallTts", "media error what=$what extra=$extra")
                done.complete(Unit)
                true
            }
            player.setDataSource(file.absolutePath)
            player.prepare()
            grabFocus()
            player.start()
            android.util.Log.i("CallTts", "media start dur=${player.duration}ms bytes=${clip.bytes.size}")
            if (alive()) onStart()
            withTimeout(120_000L) { done.await() }
            android.util.Log.i("CallTts", "media end pos=${runCatching { player.currentPosition }.getOrDefault(-1)}")
            if (alive()) onEnd()
        } catch (e: kotlinx.coroutines.CancellationException) {
            android.util.Log.i("CallTts", "media playback cancelled")
            throw e
        } catch (e: Exception) {
            android.util.Log.e("CallTts", "media play failed: ${e.message}")
            if (alive()) onError(e.message ?: "朗读失败")
        } finally {
            runCatching { mp?.release() }
            if (mediaPlayer === mp) mediaPlayer = null
            dropFocus()
        }
    }
    /**
     * M409: 把 HTTP PCM 流当虚拟 WAV 喂给 MediaPlayer。头部声称一个很大的 data 长度，
     * 真正的结束由 [readAt] 返回 -1 决定；没有数据时阻塞等待，所以 MediaPlayer 一有首包就能出声。
     */
    private class PcmStreamSource(private val rate: Int) : android.media.MediaDataSource() {
        private val lock = Object()
        private val chunks = ArrayList<ByteArray>()
        private var dataLen = 0
        private var ended = false
        private var failure: Throwable? = null

        private val header: ByteArray = run {
            val h = ByteArray(44)
            val total = 0x5F000000
            fun p32(o: Int, v: Int) {
                h[o] = (v and 0xFF).toByte()
                h[o + 1] = ((v shr 8) and 0xFF).toByte()
                h[o + 2] = ((v shr 16) and 0xFF).toByte()
                h[o + 3] = ((v shr 24) and 0xFF).toByte()
            }
            fun p16(o: Int, v: Int) {
                h[o] = (v and 0xFF).toByte()
                h[o + 1] = ((v shr 8) and 0xFF).toByte()
            }
            "RIFF".toByteArray().copyInto(h, 0)
            p32(4, total - 8)
            "WAVE".toByteArray().copyInto(h, 8)
            "fmt ".toByteArray().copyInto(h, 12)
            p32(16, 16)
            p16(20, 1)
            p16(22, 1)
            p32(24, rate)
            p32(28, rate * 2)
            p16(32, 2)
            p16(34, 16)
            "data".toByteArray().copyInto(h, 36)
            p32(40, total - 44)
            h
        }

        fun push(buf: ByteArray, len: Int) {
            synchronized(lock) {
                chunks.add(buf.copyOf(len))
                dataLen += len
                lock.notifyAll()
            }
        }

        fun end() {
            synchronized(lock) { ended = true; lock.notifyAll() }
        }

        fun fail(t: Throwable?) {
            synchronized(lock) { failure = t; ended = true; lock.notifyAll() }
        }

        fun buffered(): Int = synchronized(lock) { dataLen }

        override fun getSize(): Long = (header.size + synchronized(lock) { dataLen }).toLong()

        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position < 0) return -1
            var pos = position.toInt()
            synchronized(lock) {
                while (pos >= header.size + dataLen) {
                    if (ended) return -1
                    try {
                        lock.wait(20)
                    } catch (e: InterruptedException) {
                        return -1
                    }
                }
            }
            var written = 0
            if (pos < header.size) {
                val n = minOf(size, header.size - pos)
                System.arraycopy(header, pos, buffer, offset, n)
                written += n
                pos += n
            }
            synchronized(lock) {
                var chunkStart = header.size
                var idx = 0
                while (written < size && idx < chunks.size) {
                    val c = chunks[idx]
                    val chunkEnd = chunkStart + c.size
                    if (pos < chunkEnd) {
                        val from = pos - chunkStart
                        val n = minOf(size - written, c.size - from)
                        System.arraycopy(c, from, buffer, offset + written, n)
                        written += n
                        pos += n
                    }
                    chunkStart = chunkEnd
                    idx++
                }
                if (written == 0 && ended) return -1
                return written
            }
        }

        override fun close() {
            synchronized(lock) {
                chunks.clear()
                ended = true
                lock.notifyAll()
            }
        }
    }

    /**
     * M409: 边下边播。返回 true 表示这条路径被用上了；抛异常/返回 false 时调用方回退到整段下载。
     */
    private suspend fun playStreaming(text: String, voiceId: String, sampleRate: Int, token: Int,
                                      onStart: () -> Unit): Boolean {
        val ctx = appContext ?: return false
        val alive = { token == playSeq.get() }
        // M652：公开 TTS 接口只支持 stella / tide 两个音色（真接口验证：其它 id 直接 400
        //   "Invalid voice_id: supported values are 'stella' (default), 'tide'"），
        // 之前把界面上的音色 id 原样发过去 → 400 → 界面显示"朗读失败（下载为空）"。
        val payload = """{"text":${jsonEscape(text)},"voice_id":"${publicVoiceId(voiceId)}","format":"pcm"}"""
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/tools/tts")
            .header("Authorization", "Bearer ${apiKeyProvider()}")
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        val t0 = android.os.SystemClock.elapsedRealtime()
        val response = client.newCall(request).execute()
        if (!response.isSuccessful) { response.close(); return false }
        val body = response.body ?: run { response.close(); return false }
        val ct = response.header("Content-Type").orEmpty()
        val rate = Regex("rate=(\\d+)").find(ct)?.groupValues?.get(1)?.toIntOrNull() ?: sampleRate
        val source = PcmStreamSource(rate)
        val tFirst = java.util.concurrent.atomic.AtomicLong(0)
        val downloader = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            try {
                val input = body.byteStream()
                val buf = ByteArray(16 * 1024)
                val asm = Pcm16Assembler()
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    val pcm = asm.push(buf, n)
                    if (pcm.isNotEmpty()) {
                        if (tFirst.get() == 0L) tFirst.set(android.os.SystemClock.elapsedRealtime())
                        source.push(pcm, pcm.size)
                    }
                }
                source.end()
            } catch (e: Exception) {
                source.fail(e)
            } finally {
                runCatching { response.close() }
            }
        }
        var mp: MediaPlayer? = null
        try {
            // 等到有点数据再 prepare，避免 extractor 立刻拿到 EOF
            var waited = 0
            while (source.buffered() < rate / 2 && waited < 4000) {
                if (!alive()) break
                delay(20)
                waited += 20
            }
            if (!alive()) { downloader.cancel(); return true }
            val player = MediaPlayer()
            mp = player
            mediaPlayer = player
            player.setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            val done = kotlinx.coroutines.CompletableDeferred<Unit>()
            player.setOnCompletionListener { done.complete(Unit) }
            player.setOnErrorListener { _, what, extra ->
                android.util.Log.w("CallTts", "stream media error what=$what extra=$extra")
                done.complete(Unit)
                true
            }
            player.setDataSource(source)
            player.prepare()
            grabFocus()
            player.start()
            android.util.Log.i(
                "CallTts",
                "stream start buffered=" + source.buffered() + "B rate=" + rate +
                    " sinceRequest=" + (android.os.SystemClock.elapsedRealtime() - t0) + "ms" +
                    " sinceFirstByte=" + (if (tFirst.get() > 0) android.os.SystemClock.elapsedRealtime() - tFirst.get() else -1) + "ms",
            )
            if (alive()) onStart()
            withTimeout(300_000L) { done.await() }
            downloader.join()
            return true
        } catch (e: Exception) {
            android.util.Log.w("CallTts", "stream play failed, falling back: ${e.message}")
            downloader.cancel()
            runCatching { source.close() }
            return false
        } finally {
            runCatching { mp?.release() }
            if (mediaPlayer === mp) mediaPlayer = null
            runCatching { downloader.cancel() }
            dropFocus()
        }
    }
    fun stop() {
        playSeq.incrementAndGet()
        job?.cancel()
        job = null
        releaseTrack(track)
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        dropFocus()
    }

    /** 只释放传进来的这一条 track；不要误伤新一轮播放新建的 track。 */
    private fun releaseTrack(t: AudioTrack?) {
        if (t == null) return
        if (track === t) track = null
        runCatching { t.pause() }
        runCatching { t.flush() }
        runCatching { t.stop() }
        runCatching { t.release() }
    }

    /** 16bit 小端 PCM → ShortArray → 阻塞写入；返回写入的帧数（= 采样数）。 */
    private fun writeShorts(t: AudioTrack, bytes: ByteArray, from: Int, len: Int, alive: () -> Boolean): Long {
        var total = 0L
        val shorts = ShortArray(len / 2) { i ->
            (((bytes[from + i * 2 + 1].toInt() and 0xFF) shl 8) or (bytes[from + i * 2].toInt() and 0xFF)).toShort()
        }
        var off = 0
        var retries = 0
        while (off < shorts.size && alive()) {
            val w = runCatching {
                t.write(shorts, off, shorts.size - off, AudioTrack.WRITE_BLOCKING)
            }.getOrElse { -1 }
            if (w > 0) {
                off += w
                total += w
                retries = 0
                continue
            }
            if (!alive()) break
            if (retries++ > 20) {
                android.util.Log.w("TtsStreamPlayer", "write returned $w, giving up on this chunk")
                break
            }
            Thread.sleep(10)
        }
        return total
    }

    private fun jsonEscape(s: String): String = buildString {
        append('"')
        for (c in s) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
            }
        }
        append('"')
    }
}
