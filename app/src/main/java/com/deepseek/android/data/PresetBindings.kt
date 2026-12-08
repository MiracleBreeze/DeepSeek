package com.deepseek.android.data

/**
 * M540：预设 ⇄ 会话绑定的清理。
 *
 * 预设被删除时，原来绑定它的会话会**静默**回落到全局预设（`ChatViewModel.currentPreset()`
 * 找不到 id 就用全局），用户完全看不出来。现在删除时先把绑定清掉并告诉用户影响了几个会话。
 *
 * 做成纯函数（不碰 Context），方便单测。
 */
object PresetBindings {

    /** 有多少会话绑定在这个预设上。 */
    fun countBound(sessions: List<StoredSession>, presetId: String): Int =
        sessions.count { it.presetId == presetId }

    /**
     * 把所有绑定该预设的会话改回「跟随全局」。
     *
     * @return 清理后的列表 + 被改动的会话数（0 表示没人绑定，调用方不必落盘）
     */
    fun clearBinding(sessions: List<StoredSession>, presetId: String): Pair<List<StoredSession>, Int> {
        var changed = 0
        val out = sessions.map { s ->
            if (s.presetId == presetId) {
                changed++
                s.copy(presetId = null)
            } else {
                s
            }
        }
        return out to changed
    }
}
