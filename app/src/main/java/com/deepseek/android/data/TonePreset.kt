package com.deepseek.android.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * M492：官方风格预设（给用户自己调）。
 *
 * 一个预设 = 一组「官方风格」参数：
 * - systemPrompt：身份提示词（默认为官方公开的那句）
 * - useReminder：是否发送 latest_reminder
 * - location / platform / language：reminder 的三个字段
 * - extra：追加到 system 末尾的自定义指令
 *
 * 软件当前的调参结果就是内置的「默认（当前）」预设。
 */
data class TonePreset(
    val id: String,
    val name: String,
    val systemPrompt: String,
    val useReminder: Boolean,
    val location: String,
    val platform: String,
    val language: String,
    val extra: String,
    /** M519：思考过程 mode marker（注入首轮 user 末尾）。 */
    val thinkingMode: ThinkingMode = ThinkingMode.DEFAULT,
    /** M519：{{char}} 与 {{user}} 的替换值。 */
    val charName: String = "DeepSeek",
    val userName: String = "用户",
    /** M525：开场白（新会话时作为第一条 assistant 消息插入，支持变量）。 */
    val openingMessage: String = "",
    /** M525：采样参数；null 表示不发送，用服务端默认。 */
    val temperature: Float? = null,
    val topP: Float? = null,
    val maxTokens: Int? = null,
    /** M525：带给模型的历史消息条数上限；0 = 不限制。 */
    val contextMessages: Int = 0,
    val builtin: Boolean = false,
) {
    /** M519：最终要发给模型的 system 文本（身份 + 追加指令，空行分隔）。 */
    fun effectiveSystem(): String = buildString {
        append(PromptVars.expand(systemPrompt, charName, userName))
        if (extra.isNotBlank()) {
            if (systemPrompt.isNotBlank()) append("\n\n")
            append(PromptVars.expand(extra, charName, userName))
        }
    }

    /** M525：展开变量后的开场白；空串表示没有开场白。 */
    fun openingText(): String = PromptVars.expand(openingMessage, charName, userName).trim()

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("system", systemPrompt)
        .put("reminder", useReminder)
        .put("location", location)
        .put("platform", platform)
        .put("language", language)
        .put("extra", extra)
        .put("thinkingMode", thinkingMode.name)
        .put("charName", charName)
        .put("userName", userName)
        .put("openingMessage", openingMessage)
        .put("temperature", temperature ?: JSONObject.NULL)
        .put("topP", topP ?: JSONObject.NULL)
        .put("maxTokens", maxTokens ?: JSONObject.NULL)
        .put("contextMessages", contextMessages)
        .put("builtin", builtin)

    companion object {
        fun fromJson(o: JSONObject): TonePreset = TonePreset(
            id = o.optString("id").ifEmpty { UUID.randomUUID().toString() },
            name = o.optString("name"),
            systemPrompt = o.optString("system"),
            useReminder = o.optBoolean("reminder", true),
            location = o.optString("location"),
            platform = o.optString("platform", "App"),
            language = o.optString("language", "中文"),
            extra = o.optString("extra"),
            thinkingMode = ThinkingMode.fromName(o.optString("thinkingMode")),
            charName = o.optString("charName").ifBlank { "DeepSeek" },
            userName = o.optString("userName").ifBlank { "用户" },
            openingMessage = o.optString("openingMessage"),
            temperature = if (o.isNull("temperature")) null else o.optDouble("temperature").toFloat(),
            topP = if (o.isNull("topP")) null else o.optDouble("topP").toFloat(),
            maxTokens = if (o.isNull("maxTokens")) null else o.optInt("maxTokens").takeIf { it > 0 },
            contextMessages = o.optInt("contextMessages", 0),
            builtin = o.optBoolean("builtin", false),
        )
    }
}

class TonePresetStore(context: Context) {

    private val prefs = context.getSharedPreferences("dsgoog_tone", Context.MODE_PRIVATE)

    fun load(): List<TonePreset> {
        val raw = prefs.getString("presets", null) ?: return listOf(defaultPreset())
        val list = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(TonePreset::fromJson) }
        }.getOrDefault(emptyList())
        if (list.isEmpty()) return listOf(defaultPreset())
        // 内置默认始终在最前面且保持最新（版本升级时同步）
        val without = list.filter { !it.builtin }
        return listOf(defaultPreset()) + without
    }

    fun save(list: List<TonePreset>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("presets", arr.toString()).apply()
    }

    /** 当前选中的预设 id；null/失效时回落到默认。 */
    var activeId: String?
        get() = prefs.getString("active_id", null)
        set(value) = prefs.edit().putString("active_id", value).apply()

    fun active(): TonePreset {
        val list = load()
        val id = activeId
        return list.firstOrNull { it.id == id } ?: list.first()
    }

    fun upsert(preset: TonePreset) {
        val list = load().toMutableList()
        val idx = list.indexOfFirst { it.id == preset.id }
        if (idx >= 0) list[idx] = preset else list.add(preset)
        save(list)
    }

    fun delete(id: String) {
        val list = load().filter { it.id != id && !it.builtin }
        save(list)
        if (activeId == id) activeId = null
    }

    /**
     * M544：一次性清理存量预设里 M493 追加的身份段（只保留官方那一句）。
     *
     * 用 prefs 里的开关保证只跑一次；用户后面自己改写的提示词不受影响（见 [PresetIdentity.stripAddedIdentity]）。
     */
    fun migrateIdentityOnce() {
        if (prefs.getBoolean("identity_v2_migrated", false)) return
        val list = load().map { preset ->
            if (PresetIdentity.needsMigration(preset.systemPrompt)) {
                preset.copy(systemPrompt = PresetIdentity.stripAddedIdentity(preset.systemPrompt))
            } else {
                preset
            }
        }
        save(list)
        prefs.edit().putBoolean("identity_v2_migrated", true).apply()
    }

    companion object {
        /**
         * M496：latest_reminder 的「地点」默认值。
         *
         * 官方 Web 客户端（公开说明 ）拿不到城市时会退到**国家名**
         * （`getRegionName(region, locale)`）。我们只从设备国家推导国家名，**不猜城市**——
         * 猜错城市会把错误地点灌进模型上下文（同一个时区可能跨很多城市）。
         */
        fun defaultLocation(locale: java.util.Locale = java.util.Locale.getDefault()): String {
            val country = locale.country
            if (country.isBlank() || country == "ZZ") return ""
            val display = java.util.Locale("", country)
            val target = if (locale.language.startsWith("zh")) java.util.Locale.CHINA else java.util.Locale.US
            return runCatching { display.getDisplayCountry(target) }.getOrDefault("")
        }

        /** 内置默认 = 我们当前调参得到的「官方风格」。 */
        fun defaultPreset(): TonePreset = TonePreset(
            id = "builtin-default",
            name = "默认（官方风格）",
            // M544：**只保留官方那一句身份**（用户要求）。M493 曾追加「你是…最新版 AI 助手，
            // 和 DeepSeek-V3、R1 同属…」那段，已被删掉；存量预设由 [migrateIdentityOnce] 清理。
            systemPrompt = PresetIdentity.OFFICIAL_IDENTITY,
            useReminder = true,
            // M496：地点不再留空（官方 reminder 的第三项是地点，拿不到城市时是国家名）
            location = defaultLocation(),
            platform = "App",
            language = "中文",
            extra = "",
            builtin = true,
        )
    }
}
