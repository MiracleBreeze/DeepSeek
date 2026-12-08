package com.deepseek.android.data

import com.deepseek.android.core.backend.ChatTurn

/**
 * M525：按预设限制带给模型的历史消息条数。
 *
 * 目的：角色扮演聊久了，早期消息会稀释设定、也让请求变贵。预设里可设「上下文条数」，
 * 超过就只带最后 N 条（0 = 不限制）。
 *
 * 规则：
 * - 从最新往前取 N 条；
 * - 若截断后第一条是 assistant（用户看不到提问的开头），继续往后丢，直到以 user 开头
 *   —— 避免模型看到"没有提问的回答"；
 * - 全部都是 assistant 时退回空列表（极端情况）。
 */
object ContextLimit {

    fun apply(history: List<ChatTurn>, limit: Int): List<ChatTurn> {
        if (limit <= 0 || history.size <= limit) return history
        var start = history.size - limit
        while (start < history.size && history[start].role != "user") start++
        if (start >= history.size) return emptyList()
        return history.subList(start, history.size).toList()
    }
}
