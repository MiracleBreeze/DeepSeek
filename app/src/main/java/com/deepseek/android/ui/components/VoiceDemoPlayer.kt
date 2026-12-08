package com.deepseek.android.ui.components

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.deepseek.android.R

/**
 * M415：切换朗读音色时播一段官方 demo（音色自我介绍）。
 *
 * **官方做法**（实证）：`GET /api/v0/chat/tts/voices` 每个音色带 `demo_urls{lang: mp3}`，
 * 指向 `https://cdn.deepseek.com/chat/tts/voice-demos/<voice>_<lang>.<contenthash>.mp3`；
 * 切页后按 `Locale.getLanguage()` 取对应语言（取不到回退 zh/en），交给播放器播。
 * 也就是说**这是固定预录音频，不是现场合成**——文件名里带内容 hash，同一条永远不会变。
 * 实测四条中文 demo：24kHz 单声道 64kbps MPEG-2 L3，时长 3.10 / 4.44 / 4.87 / 7.66 s。
 *
 * **我们的选择**（2026-11-22 用户拍板选 B）：把 4 条中文 demo 打包进 `res/raw`（共 157KB），
 * 离线可播、零延迟、不依赖 CDN；代价是内容冻结在参考版 这一版，官方换 demo 我们不知道。
 * 只备了 （本 App 没有多语言 UI，官方那里也是按系统语言取）。
 */
object VoiceDemoTracks {
    private const val TAG = "VoiceDemo"

    /** voice_id → 打包的 demo 音频；未知 id 回退海星。 */
    fun resId(voiceId: String): Int = when (voiceId) {
        "mira" -> R.raw.voice_demo_mira
        "echo" -> R.raw.voice_demo_echo
        "tide" -> R.raw.voice_demo_tide
        else -> R.raw.voice_demo_stella
    }
}

/** 一次只播一条：换音色会立刻掐掉上一条（官方也是这个行为）。 */
class VoiceDemoPlayer(private val context: Context) {
    private var player: MediaPlayer? = null

    fun play(voiceId: String) {
        stop()
        runCatching {
            val mp = MediaPlayer.create(context, VoiceDemoTracks.resId(voiceId))
                ?: throw IllegalStateException("create returned null")
            mp.setOnCompletionListener { done ->
                runCatching { done.release() }
                if (player === done) player = null
            }
            mp.start()
            player = mp
            Log.i("VoiceDemo", "play id=$voiceId dur=${mp.duration}ms res=${VoiceDemoTracks.resId(voiceId)}")
        }.onFailure {
            Log.w("VoiceDemo", "play failed id=$voiceId: ${it.message}")
        }
    }

    fun stop() {
        player?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        player = null
    }
}

/**
 * 弹层里用：[play] 只在**音色真的换了**的时候播（打开弹层不播）。
 * 离开组合（弹层关掉）自动释放。
 */
@Composable
fun rememberVoiceDemoPlayer(initialVoiceId: String): (String) -> Unit {
    val context = LocalContext.current
    val player = remember { VoiceDemoPlayer(context.applicationContext) }
    val lastPlayed = remember { arrayOf(initialVoiceId) }
    DisposableEffect(player) {
        onDispose { player.stop() }
    }
    return remember(player) {
        { voiceId: String ->
            if (voiceId != lastPlayed[0]) {
                lastPlayed[0] = voiceId
                player.play(voiceId)
            }
        }
    }
}
