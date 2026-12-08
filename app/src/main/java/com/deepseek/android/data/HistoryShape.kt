package com.deepseek.android.data

/**
 * M531：决定「哪些历史消息要进上下文」。
 *
 * 依据官方开源的 Web 客户端：
 * `src/services/chat/reply.ts` 里的 `getContextRounds` 只把「提问 + 可用回答」成对放进请求，
 * `isUsableReply` 的条件是：`status` 为 /`stopped`、不是 refusal、不是模板消息、正文非空。
 *
 * 我们原来 `restore()` 是**无过滤全塞**，会带来两个真实问题：
 * 1. 失败/超时/被内容过滤的助手消息正文为空 → 请求里出现 `{"type":"text","text":""}`，
 *    服务端可能直接 400；
 * 2. 末尾那条「已经没有回答的提问」（上一次请求失败）会和本轮新提问连在一起发出去。
 *
 * 这里只做**保守过滤**：能正常显示的消息一律保留，只丢掉明显不可用的。
 * 与官方的差异：官方严格按「成对」丢，会把连续的多个用户消息里靠前的也丢掉；我们保留它们
 * （同角色连续消息服务端允许，丢掉反而损失用户内容）。
 */
data class HistoryEntry(
    val role: String,
    val text: String,
    val status: String = "FINISHED",
    /** 是否带可回传的块（例如阅读链接的 tool_use，正文为空的纯工具轮次也需要保留）。 */
    val hasBlocks: Boolean = false,
    /** 是否带可复用的附件（Files API 的 remoteId）。 */
    val hasFiles: Boolean = false,
)

object HistoryShape {

    /** 可以进上下文的助手状态：正常完成 / 用户中途停止（官方对应 done / stopped）。 */
    private val USABLE_ASSISTANT_STATUS = setOf("FINISHED", "INCOMPLETE")

    fun isUsable(entry: HistoryEntry): Boolean = when (entry.role) {
        "user" -> entry.text.isNotBlank() || entry.hasFiles
        else -> entry.status in USABLE_ASSISTANT_STATUS && (entry.text.isNotBlank() || entry.hasBlocks)
    }

    /**
     * 返回**保留下来的下标**（升序），供调用方按原消息构建请求轮次。
     *
     * 规则：
     * 1. 逐条按 [isUsable] 过滤；
     * 2. 去掉末尾连续的 user（上一次请求没产出可用回答），避免和新提问连在一起。
     */
    fun filterIndices(entries: List<HistoryEntry>): List<Int> {
        val kept = mutableListOf<Int>()
        for (index in entries.indices) {
            if (!isUsable(entries[index])) continue
            if (entries[index].role == "user") {
                kept += index
            } else if (kept.isNotEmpty() && entries[kept.last()].role == "user") {
                // 助手消息必须跟在一条保留下来的提问之后（否则请求里会出现"没有提问的回答"）
                kept += index
            }
        }
        // 去掉末尾没拿到回答的提问
        while (kept.isNotEmpty() && entries[kept.last()].role == "user") kept.removeAt(kept.lastIndex)
        return kept
    }

    /** 方便单测/预览的列表版本。 */
    fun filterForContext(entries: List<HistoryEntry>): List<HistoryEntry> =
        filterIndices(entries).map { entries[it] }
}
