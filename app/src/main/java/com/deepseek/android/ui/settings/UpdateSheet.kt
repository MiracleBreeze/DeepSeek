package com.deepseek.android.ui.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepseek.android.BuildConfig
import com.deepseek.android.data.SupportLinks
import com.deepseek.android.data.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * M675：「检查更新」的完整流程（**手动触发**，不做启动静默检查）。
 *
 * 状态机：检查中 → 已是最新 / 发现新版（可下载）/ 失败 / 未配置更新通道。
 * 下载完成后校验 SHA256，然后交给系统安装器（Android 不允许静默安装）。
 */
/** M675：检查更新的状态机（放在顶层——Kotlin 不允许在函数里声明 object/类型）。 */
private sealed interface UpdateState {
    data object Checking : UpdateState
    data object Latest : UpdateState
    data object NoChannel : UpdateState
    data class Failed(val message: String) : UpdateState
    data class Found(val info: UpdateChecker.Info) : UpdateState
    data class Downloading(val info: UpdateChecker.Info, val progress: Int) : UpdateState
    data class Downloaded(val info: UpdateChecker.Info, val file: File) : UpdateState
    data class DownloadFailed(val info: UpdateChecker.Info, val message: String) : UpdateState
}

/**
 * @param known M682：启动检查已经拿到的版本信息。传了就直接进「发现新版本」，
 *   不再为同一个版本多打一次网络请求（真机上 raw.githubusercontent 慢的时候，
 *   用户点了「查看」却先看到 4 秒"正在检查…"，很不像话）。
 */
@Composable
fun UpdateSheet(onDismiss: () -> Unit, known: UpdateChecker.Info? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var state by remember { mutableStateOf<UpdateState>(known?.let { UpdateState.Found(it) } ?: UpdateState.Checking) }

    LaunchedEffect(Unit) {
        if (known != null) return@LaunchedEffect
        if (SupportLinks.updateUrls().isEmpty()) {
            state = UpdateState.NoChannel
            return@LaunchedEffect
        }
        // M682：手动检查也走「首选 + 镜像」，国内只打 raw.githubusercontent 经常直接超时
        state = UpdateChecker.fetchBest().fold(
            onSuccess = { info ->
                if (UpdateChecker.isNewer(BuildConfig.VERSION_CODE, info)) UpdateState.Found(info) else UpdateState.Latest
            },
            onFailure = { UpdateState.Failed(it.message ?: "网络错误") },
        )
    }

    fun startDownload(info: UpdateChecker.Info) {
        state = UpdateState.Downloading(info, 0)
        scope.launch {
            val result = withContext(Dispatchers.IO) { download(context, info) { p -> state = UpdateState.Downloading(info, p) } }
            state = result.fold(
                onSuccess = { file -> UpdateState.Downloaded(info, file) },
                onFailure = { UpdateState.DownloadFailed(info, it.message ?: "下载失败") },
            )
        }
    }

    val title: String
    val body: @Composable () -> Unit
    val confirm: (@Composable () -> Unit)?
    val dismiss: (@Composable () -> Unit)

    when (val s = state) {
        UpdateState.Checking -> {
            title = "检查更新"
            body = { Text("正在检查…", fontSize = 14.sp) }
            confirm = null
            dismiss = { TextButton(onClick = onDismiss) { Text("关闭") } }
        }
        UpdateState.Latest -> {
            title = "检查更新"
            body = { Text("已是最新版本 ${BuildConfig.VERSION_NAME}", fontSize = 14.sp) }
            confirm = null
            dismiss = { TextButton(onClick = onDismiss) { Text("好") } }
        }
        UpdateState.NoChannel -> {
            title = "检查更新"
            body = {
                Text(
                    "更新通道还没配置（仓库就绪后可用）。\n当前版本 ${BuildConfig.VERSION_NAME}",
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
            confirm = null
            dismiss = { TextButton(onClick = onDismiss) { Text("好") } }
        }
        is UpdateState.Failed -> {
            title = "检查更新"
            body = { Text("检查失败：${s.message}\n\n当前版本 ${BuildConfig.VERSION_NAME}", fontSize = 14.sp, lineHeight = 20.sp) }
            confirm = null
            dismiss = { TextButton(onClick = onDismiss) { Text("好") } }
        }
        is UpdateState.Found -> {
            title = "发现新版本 ${s.info.versionName}"
            body = { Notes(s.info, "当前版本 ${BuildConfig.VERSION_NAME}") }
            confirm = {
                TextButton(onClick = { startDownload(s.info) }) { Text("下载并安装") }
            }
            dismiss = { TextButton(onClick = onDismiss) { Text("稍后") } }
        }
        is UpdateState.Downloading -> {
            title = "正在下载 ${s.info.versionName}"
            body = {
                Column {
                    Text("${s.progress}%", fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { s.progress / 100f }, modifier = Modifier.fillMaxWidth())
                }
            }
            confirm = null
            dismiss = { TextButton(onClick = onDismiss) { Text("后台继续") } }
        }
        is UpdateState.Downloaded -> {
            title = "下载完成"
            body = { Text("已校验安装包，点击「安装」后按系统提示完成。", fontSize = 14.sp, lineHeight = 20.sp) }
            confirm = {
                TextButton(onClick = {
                    installApk(context, s.file)
                    onDismiss()
                }) { Text("安装") }
            }
            dismiss = { TextButton(onClick = onDismiss) { Text("稍后") } }
        }
        is UpdateState.DownloadFailed -> {
            title = "下载失败"
            body = { Text("${s.message}\n\n可以稍后再试，或到发布页手动下载。", fontSize = 14.sp, lineHeight = 20.sp) }
            confirm = { TextButton(onClick = { startDownload(s.info) }) { Text("重试") } }
            dismiss = { TextButton(onClick = onDismiss) { Text("关闭") } }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontSize = 17.sp) },
        text = { body() },
        confirmButton = { confirm?.invoke() },
        dismissButton = { dismiss() },
    )
}

@Composable
private fun Notes(info: UpdateChecker.Info, subtitle: String) {
    Column {
        Text(subtitle, fontSize = 13.sp)
        if (info.notes.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(info.notes, fontSize = 13.sp, lineHeight = 19.sp)
        }
        if (info.size != null) {
            Spacer(Modifier.height(8.dp))
            Text("安装包 ${info.size / 1024 / 1024} MB", fontSize = 12.sp)
        }
    }
}

/** 下载到 cache/update/，边下边回报百分比；返回校验过 SHA256 的文件。 */
private suspend fun download(
    context: android.content.Context,
    info: UpdateChecker.Info,
    onProgress: (Int) -> Unit,
): Result<File> = runCatching {
    val dir = File(context.cacheDir, "update").apply { mkdirs() }
    val target = File(dir, "deepseek-${info.versionName}.apk")
    if (target.exists()) target.delete()
    val client = okhttp3.OkHttpClient()
    val req = okhttp3.Request.Builder().url(info.apkUrl).build()
    client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) error("HTTP ${resp.code}")
        val body = resp.body ?: error("响应为空")
        val total = body.contentLength()
        body.byteStream().use { input ->
            target.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var read = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    read += n
                    if (total > 0) onProgress(((read * 100) / total).toInt().coerceIn(0, 100))
                }
            }
        }
    }
    // 有 sha256 就校验，防止下载到损坏/被替换的包
    info.sha256?.let { expected ->
        val actual = withContext(Dispatchers.IO) { UpdateChecker.sha256(target) }
        if (!actual.equals(expected, ignoreCase = true)) {
            target.delete()
            error("安装包校验失败（SHA256 不匹配）")
        }
    }
    target
}

/** 用 FileProvider 拉起系统安装器（Android 不允许静默安装）。 */
private fun installApk(context: android.content.Context, file: File) {
    runCatching {
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        com.deepseek.android.ui.components.DsToast.show("打不开安装器：${it.message}")
    }
}
