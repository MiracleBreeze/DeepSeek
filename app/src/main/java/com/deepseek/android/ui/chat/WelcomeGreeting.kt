package com.deepseek.android.ui.chat

import java.util.Calendar

/**
 * M527：空对话页的问候语。
 *
 * 依据参考版 实测：
 * 官方空态显示「**下午好，我能帮什么忙吗？**」——**按时段变化**，且与是否有历史无关。
 * （旧版我们用的是固定的「欢迎回来，想从哪里开始？」，M434 时抓的是更早版本的文案。）
 *
 * 时段划分目前只有「17:22 → 下午好」这一条实测样本，其余按常识给：
 * - 05:00–10:59 早上好
 * - 11:00–12:59 中午好
 * - 13:00–17:59 下午好
 * - 18:00–22:59 晚上好
 * - 23:00–04:59 夜深了
 *
 * 若后续拿到其它时段的官方截图，只需改这张表。
 */
object WelcomeGreeting {

    private const val TAIL = "，我能帮什么忙吗？"

    fun text(now: Calendar = Calendar.getInstance()): String = greeting(now) + TAIL

    fun greeting(now: Calendar = Calendar.getInstance()): String =
        when (now.get(Calendar.HOUR_OF_DAY)) {
            in 5..10 -> "早上好"
            in 11..12 -> "中午好"
            in 13..17 -> "下午好"
            in 18..22 -> "晚上好"
            else -> "夜深了"
        }
}
