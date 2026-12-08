package com.deepseek.android.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay

/**
 * 统一 toast。
 *
 * 官方 toast 是自绘深色胶囊（深灰底、白字、无图标，见 `re/orig_update_toast.png`），
 * Android 13 的系统 Toast 是白色胶囊+应用图标，样式不一致，所以这里做自绘宿主。
 * 各 Activity 在内容根部放一个 [DsToastHost]，业务侧只调 [DsToast.show]。
 */
object DsToast {
    var message by mutableStateOf<String?>(null)
    var tick by mutableIntStateOf(0)

    fun show(text: String) {
        message = text
        tick++
    }
}

@Composable
fun DsToastHost() {
    val text = DsToast.message ?: return
    LaunchedEffect(DsToast.tick) {
        val myTick = DsToast.tick
        delay(1800)
        if (DsToast.tick == myTick) DsToast.message = null
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        DsSnackbar(text)
    }
}
