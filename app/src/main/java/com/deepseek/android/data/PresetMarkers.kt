package com.deepseek.android.data

import com.deepseek.android.core.backend.ChatTurn

/**
 * M519：思考过程的「模式 marker」——注入到**首轮 user 消息末尾**。
 *
 * ## 为什么放 user 首轮而不是 system
 * 依据 `deepseek_v4_rolepaly_instruct`（<https://github.com/victorchen96/deepseek_v4_rolepaly_instruct>）README 的 FAQ：
 * > Q：指令放在 system prompt 里可以吗？
 * > A：建议放在第一轮 user 消息末尾，**这是训练时的注入位置**，效果最稳定。
 *
 * 该仓库针对 DeepSeek-V4 给出两套互斥 marker（角色沉浸 / 纯分析），只约束 `<think>` 段内的
 * CoT 文风，不约束正文。原文参照（未改写），另附 badcase 报告里高频口癖清单作为「禁止项」默认值。
 *
 * 注意：作者自述**不保证 100% 触发**（"可以多 roll 几次"），所以这属于概率性增强，
 * 效果不好时应引导用户重试或换模式，而不是当 bug 处理。
 */
enum class ThinkingMode(val label: String) {
    DEFAULT("默认（不加约束）"),
    IMMERSIVE("角色沉浸（思考里写内心戏）"),
    ANALYTIC("纯分析（思考里不写内心戏）");

    /** 是否需要在首轮 user 消息末尾追加 marker。 */
    val injects: Boolean get() = this != DEFAULT

    /** marker 标题（标签行）。 */
    val markerTitle: String
        get() = when (this) {
            IMMERSIVE -> "【角色沉浸要求】"
            ANALYTIC -> "【思维模式要求】"
            DEFAULT -> ""
        }

    /** marker 正文（逐字参照上游 README）。 */
    val markerBody: String
        get() = when (this) {
            IMMERSIVE -> """
                在你的思考过程（<think>标签内）中，请遵守以下规则：
                1. 请以角色第一人称进行内心独白，用括号包裹内心活动，例如"（心想：……）"或"(内心OS：……)"
                2. 用第一人称描写角色的内心感受，例如"我心想""我觉得""我暗自"等
                3. 思考内容应沉浸在角色中，通过内心独白分析剧情和规划回复
            """.trimIndent()
            ANALYTIC -> """
                在你的思考过程（<think>标签内）中，请遵守以下规则：
                1. 禁止使用圆括号包裹内心独白，例如"（心想：……）"或"(内心OS：……)"，所有分析内容直接陈述即可
                2. 禁止以角色第一人称描写内心活动，例如"我心想""我觉得""我暗自"等，请用分析性语言替代
                3. 思考内容应聚焦于剧情走向分析和回复内容规划，不要在思考中进行角色扮演式的内心戏表演
            """.trimIndent()
            DEFAULT -> ""
        }

    companion object {
        fun fromName(name: String?): ThinkingMode =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

object PresetMarkers {

    /** 上游 badcase 报告里的高频口癖（可作「禁止项」默认值）。 */
    val DEFAULT_BANNED_PHRASES = listOf(
        "不是…而是…",
        "这就够了",
        "稳稳接住",
        "总而言之",
        "是…的基石",
        "是…的关键",
        "很…但很…",
    )

    /**
     * 把 marker 追加到**首轮 user 消息**末尾；已经贴过就不重复贴（幂等）。
     *
     * @param turns 完整对话（history + 本轮用户输入）
     * @return 新列表（不改原对象）
     */
    fun markerText(mode: ThinkingMode): String =
        if (!mode.injects) "" else mode.markerTitle + "\n" + mode.markerBody

    fun applyToFirstUserTurn(
        turns: List<ChatTurn>,
        mode: ThinkingMode,
    ): List<ChatTurn> {
        if (!mode.injects) return turns
        val idx = turns.indexOfFirst { it.role == "user" }
        if (idx < 0) return turns
        val target = turns[idx]
        val marker = markerText(mode)
        if (target.content.contains(mode.markerTitle)) return turns   // 幂等
        val replaced = ArrayList(turns)
        replaced[idx] = target.copy(content = target.content.trimEnd() + "\n\n" + marker)
        return replaced
    }
}

