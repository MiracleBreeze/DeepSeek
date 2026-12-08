package com.deepseek.android.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * 会话库的"版本号"总线（M374）。
 *
 * 通话页挂断时会把通话内容并进同一个会话（`SessionStore.appendMessages`），但聊天页是另一个 Activity，
 * 光靠 `ON_RESUME` + 重新读盘**不可靠**：实测回来时 ViewModel 内存里的列表会把新内容顶掉、
 * 列表也不会自动滚到底部，于是用户看到的是"挂断没显示、重启才出现"。
 *
 * 这里用一个进程内的 Compose 状态做显式通知：写库的人 bump，读库的人看到版本变化就重读并滚到底。
 * 不引入任何第三方依赖，也不跨进程。
 */
object SessionStoreBus {
    var version by mutableIntStateOf(0)
        private set

    fun bump() {
        version++
    }
}
