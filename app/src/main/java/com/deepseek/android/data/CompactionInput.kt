package com.deepseek.android.data

import com.deepseek.android.core.backend.ChatTurn

/**
 * M539：压缩摘要的**输入整形** —— 决定「发给摘要器的对话」长什么样。
 *
 * 两个动过手的地方：
 *
 * 1. **来源不能丢**：早期轮次被压掉以后，`searches` / `openedLinks` 会一起消失（摘要只看正文），
 *    做深度搜索的长会话会明显感觉"来源没了"。这里把每一轮检索/打开过的来源以一行
 *    〔本轮检索/打开的来源：…〕附在 assistant 正文末尾 —— **只进摘要请求**，不进主请求
 *    （`ChatTurn.sources` 不会被 [com.deepseek.android.core.backend.official.buildMessagesBody] 序列化）。
 *
 * 2. **指令不能混进内容**：M536 实测发现摘要把「请把以上对话压缩成摘要」这句指令本身写进了摘要。
 *    现在规则全部写在 `system`（`ChatViewModel.compactionSystem`），末尾只留 [META] 这一句，
 *    并在 system 里明确说明「最后一条 user 只是指令，不属于对话内容」。
 */
object CompactionInput {

    /** 末尾那条 user 轮次的内容（唯一一处指令，且被 system 声明为"非对话内容"）。 */
    const val META = "请输出摘要。"

    /** 每轮最多保留几条来源（防止一次检索把摘要输入撑爆）。 */
    const val MAX_SOURCES_PER_TURN = 6

    /** 来源行的前缀，方便在日志/测试里识别。 */
    const val SOURCE_PREFIX = "〔本轮检索/打开的来源："

    /**
     * 把待压缩的轮次整理成摘要器输入：
     * - assistant 轮次若有来源，正文末尾附一行来源；
     * - 去掉开头的非 user 轮次（`latest_reminder` 后必须紧跟 user，M535 的规则）；
     * - 过滤空正文（空 text 块会被服务端拒绝）。
     */
    fun render(turns: List<ChatTurn>): List<ChatTurn> {
        val usable = turns
            .filter { it.content.isNotBlank() }
            .map { turn ->
                if (turn.role == "assistant" && turn.sources.isNotEmpty()) {
                    turn.copy(content = turn.content + "\n\n" + sourceLine(turn.sources))
                } else {
                    turn
                }
            }
        return if (usable.firstOrNull()?.role == "user") usable else usable.dropWhile { it.role != "user" }
    }

    /** 一行来源：`〔本轮检索/打开的来源：标题 — URL；…〕`（去重、限 [MAX_SOURCES_PER_TURN] 条）。 */
    fun sourceLine(sources: List<String>): String =
        SOURCE_PREFIX + sources.filter { it.isNotBlank() }.distinct().take(MAX_SOURCES_PER_TURN).joinToString("；") + "〕"

    /** 把一条搜索结果/打开的页面压成 `标题 — URL`（标题缺失时只留 URL）。 */
    fun sourceOf(title: String?, url: String?): String? {
        val u = url?.trim().orEmpty()
        if (u.isEmpty()) return null
        val t = title?.trim().orEmpty()
        return if (t.isEmpty()) u else "$t — $u"
    }

    /**
     * 从落盘的一轮回答里收集来源：先搜索结果（标题更全），再"打开过的网页"，去重。
     *
     * 不取 `citations`（那是正文角标，URL 与搜索结果重复）。
     */
    fun sourcesOf(
        searches: List<StoredSearch>,
        opened: List<StoredOpenLink>,
    ): List<String> {
        val out = LinkedHashSet<String>()
        searches.forEach { s -> s.results.forEach { r -> sourceOf(r.title, r.url)?.let { out += it } } }
        opened.forEach { o -> sourceOf(o.title, o.url)?.let { out += it } }
        return out.toList()
    }
}
