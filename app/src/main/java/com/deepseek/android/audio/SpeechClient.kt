package com.deepseek.android.audio

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/** 官方语音接口：ASR（音频转文字）与 TTS（文字转语音）。 */
class SpeechClient(
    private val baseUrl: String,
    /** M653：运行时取 key（release 包 BuildConfig.API_KEY 为空）。 */
    private val apiKeyProvider: () -> String,
    private val cacheDir: File,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build(),
) {

    fun transcribe(wav: File): Result<String> = runCatching {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", wav.name, wav.asRequestBody("audio/wav".toMediaType()))
            .build()

        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/tools/asr")
            .header("Authorization", "Bearer ${apiKeyProvider()}")
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("识别失败（HTTP ${response.code}）$text")
            Json.parseToJsonElement(text).jsonObject["text"]?.jsonPrimitive?.content.orEmpty()
        }
    }

    /** M321：官方 App 音色 id → 公共 TTS 支持的 id（stella / tide）。 */
    private fun publicVoiceId(id: String): String = if (id == "tide") "tide" else "stella"

    fun synthesize(text: String, voiceId: String): Result<File> = runCatching {
        val payload = buildJsonObject {
            put("text", text)
            // M321/M325：官方 App 的 4 个音色（mira/echo/stella/tide）是内部服务，公共 /tools/tts
            // 只认 stella/tide（用 shell 会 400 invalid voice_id）；这里做一次兜底映射，
            // 否则默认音色 shell 下「朗读」必失败。
            put("voice_id", publicVoiceId(voiceId))
            put("format", "wav")
        }.toString()

        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/tools/tts")
            .header("Authorization", "Bearer ${apiKeyProvider()}")
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("朗读失败（HTTP ${response.code}）")
            val file = File(cacheDir, "tts_${System.currentTimeMillis()}.wav")
            response.body?.byteStream()?.use { input -> file.outputStream().use { input.copyTo(it) } }
                ?: error("朗读响应为空")
            file
        }
    }
}
