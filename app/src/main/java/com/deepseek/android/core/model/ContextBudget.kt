package com.deepseek.android.core.model

/**
 * M531：上下文预算 —— 决定什么时候该压缩、压缩到哪、什么时候必须硬裁剪。
 *
 * ## 数字从哪来
 * - 官方 App 的上下文窗口是**服务端硬编码**的 `1,015,808`；
 *   历史/文件 token 上限 `890,880`（`file_feature.token_limit`，配置可下发）。
 * - **但我们走的是公开 API**（`api.deepseek.com`），窗口比官方 App 小且没有接口可查 →
 *   这里用保守默认 [DEFAULT_WINDOW_TOKENS]（64k），宁可早点压缩，也不要撞 400。
 *
 * ## 阈值
 * - 超过 **55%** → 触发一次压缩（把早期轮次交给模型总结成摘要）；
 * - 压缩后保留最近 **25%** 的预算给原文；
 * - 超过 **80%** 且压缩不可用（失败/没通道）→ 硬裁剪（从最早的轮次开始丢）。
 *
 * 滞回：压缩完成后占用会掉回 55% 以下，只有再次涨过 55% 才会触发，避免每轮都压。
 */
object ContextBudget {

    /** 保守的上下文窗口（公开 API；官方 App 是 1,015,808）。 */
    const val DEFAULT_WINDOW_TOKENS = 64_000

    /** 触发压缩的占比。 */
    const val COMPACT_RATIO = 0.55

    /** 压缩后要保留的最近原文占比。 */
    const val KEEP_RECENT_RATIO = 0.25

    /** 超过这个占比就必须保证不超窗口（压缩失败时用硬裁剪兜底）。 */
    const val HARD_RATIO = 0.80

    data class Plan(
        /** 需要压缩的轮次数（从保留区之前的所有轮次）。 */
        val summarizeCount: Int,
        /** 压缩后从第几条开始保留。 */
        val keepFrom: Int,
        /** 是否已经到"必须处理"的硬阈值。 */
        val hard: Boolean,
    ) {
        val needsCompaction: Boolean get() = summarizeCount > 0
    }

    /**
     * 粗估 token：CJK 约 1 字/token，其余约 4 字符/token。
     * 只用于"要不要压缩"的决策，不追求精确（精确值可以用每轮响应的 `usage.inputTokens` 校准）。
     */
    fun estimateTokens(text: String): Int {
        if (text.isEmpty()) return 0
        var cjk = 0
        var other = 0
        text.forEach { ch ->
            if (ch.code in 0x2E80..0x9FFF || ch.code in 0xFF00..0xFFEF) cjk++ else other++
        }
        return cjk + (other + 3) / 4
    }

    /**
     * @param turnTokens 每一轮的 token 估算（按时间顺序，最早在前）
     * @param window 上下文窗口
     */
    fun plan(
        turnTokens: List<Int>,
        window: Int = DEFAULT_WINDOW_TOKENS,
        /** 实测总量（用上一轮响应的 `usage.inputTokens`），比字符估算准；0 表示不用。 */
        measuredTotal: Int = 0,
        /**
         * M540：额外的固定占用（目前是**摘要本身** —— 它会被拼进 system，同样吃窗口）。
         *
         * 加这个参数是为了让压缩判定看「真正会发出去的量」：被摘要覆盖的前缀已经不发了，
         * 如果再按整段历史算，压缩完成后占用永远掉不下来 → 每一轮都会重新压一次（白花钱）。
         */
        extraTokens: Int = 0,
    ): Plan {
        if (window <= 0) return Plan(0, 0, false)
        val total = maxOf(turnTokens.sum() + extraTokens.coerceAtLeast(0), measuredTotal)
        if (total < window * COMPACT_RATIO) return Plan(0, 0, false)

        // 从末尾往前累计，攒够 KEEP_RECENT_RATIO 的预算 → 这条就是保留区的起点
        val keepBudget = (window * KEEP_RECENT_RATIO).toInt().coerceAtLeast(1)
        var acc = 0
        var keepFrom = turnTokens.size
        for (i in turnTokens.indices.reversed()) {
            if (acc >= keepBudget) break
            acc += turnTokens[i]
            keepFrom = i
        }
        // 保证两件事：至少留下最后一轮；保留区不能以 assistant 开头（调用方负责再对齐）
        if (keepFrom >= turnTokens.size) keepFrom = (turnTokens.size - 1).coerceAtLeast(0)
        val summarize = keepFrom
        return Plan(
            summarizeCount = summarize,
            keepFrom = keepFrom,
            hard = total >= window * HARD_RATIO,
        )
    }

    /**
     * 从 （含）到 （不含）之间找第一条 **user** 轮次的下标；没有返回 -1。
     *
     * M535：摘要切片的**起点**必须是 user —— Anthropic 兼容接口（`/anthropic/v1/messages`）
     * 规定 `latest_reminder` 之后必须紧跟 ，否则直接
     * `400 messages.0: a latest_reminder message must be immediately followed by a user message`。
     */
    fun firstUserIndex(roles: List<String>, from: Int, to: Int): Int {
        var i = from.coerceAtLeast(0)
        val end = to.coerceAtMost(roles.size)
        while (i < end) {
            if (roles[i] == "user") return i
            i++
        }
        return -1
    }

    /**
     * M535：把压缩边界对齐到 user 轮次。
     *
     * `coveredCount` 同时是「摘要切片的起点」和「主请求丢弃的前缀长度」，**两端都必须以 user 开头**，
     * 否则下一次请求的第一条就是 assistant → 400（这正是摘要"偶发失败"的根因：
     * `plan.keepFrom` 落在 assistant 上时，旧代码把它直接当成了压缩边界）。
     *
     * 先往前找最近的 user（保守：多留原文），找不到再往后找（多丢一点但仍合法）。
     *
     * @return 严格大于 [floor] 的 user 下标，或 `roles.size`（表示可以全丢），或 -1（无法对齐）
     */
    fun alignToUserBoundary(roles: List<String>, desired: Int, floor: Int): Int {
        if (desired >= roles.size) return roles.size
        var i = desired.coerceAtLeast(floor + 1)
        while (i > floor) {
            if (roles[i] == "user") return i
            i--
        }
        var j = desired + 1
        while (j < roles.size) {
            if (roles[j] == "user") return j
            j++
        }
        return -1
    }

    /**
     * M536：手动「立即压缩」的边界 —— 覆盖到**最后一条 user 之前**，也就是保留最近一问一答。
     *
     * 手动压缩不看阈值（用户主动要求），但要留够继续对话的原文，所以固定留最近的提问+回答。
     *
     * @return 最后一个 user 的下标；没有 user（例如开场白会话）返回 -1
     */
    fun manualBoundary(roles: List<String>): Int = roles.indexOfLast { it == "user" }

    /**
     * 硬裁剪兜底：把最早的轮次丢到估算总量落回 `window * targetRatio` 以下。
     * @return 新的起始下标（0 表示不用裁）
     */
    fun trimFrom(
        turnTokens: List<Int>,
        window: Int = DEFAULT_WINDOW_TOKENS,
        targetRatio: Double = COMPACT_RATIO,
    ): Int {
        if (window <= 0 || turnTokens.isEmpty()) return 0
        val budget = (window * targetRatio).toInt()
        var total = turnTokens.sum()
        var start = 0
        while (start < turnTokens.size - 1 && total > budget) {
            total -= turnTokens[start]
            start++
        }
        return start
    }
}
