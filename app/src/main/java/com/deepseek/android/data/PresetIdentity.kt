package com.deepseek.android.data

/**
 * M544：官方身份提示词「还原成官方那一句」。
 *
 * 背景：M493 为了让模型不被 API 默认 system 带偏，在身份句后面追加了一段
 * 「你是深度求索开发的 DeepSeek 最新版 AI 助手，和 DeepSeek-V3、R1 同属 DeepSeek 模型系列，
 * 但你是更新版本，并非二者本身。」——用户要求**只保留官方那一句**：
 * 「该助手为DeepSeek，由深度求索公司创造。」
 *
 * 这里提供纯函数 + 一次性的存量迁移（老版本存下来的预设里可能带着那段）。
 */
object PresetIdentity {

    /** 官方公开的那一句（与 `core/backend/official/OfficialTone.SYSTEM_PROMPT` 一致）。 */
    const val OFFICIAL_IDENTITY = "该助手为DeepSeek，由深度求索公司创造。"

    /** M493 追加段的特征串；命中即认为需要清理。 */
    private const val ADDED_MARK = "同属 DeepSeek 模型系列"

    fun needsMigration(systemPrompt: String): Boolean = systemPrompt.contains(ADDED_MARK)

    /**
     * 去掉 M493 追加的那段，只留第一句；**不碰**用户自己改写的提示词
     * （只有含特征串的才整段替换，避免误删用户的自定义内容）。
     */
    fun stripAddedIdentity(systemPrompt: String): String =
        if (needsMigration(systemPrompt)) OFFICIAL_IDENTITY else systemPrompt
}
