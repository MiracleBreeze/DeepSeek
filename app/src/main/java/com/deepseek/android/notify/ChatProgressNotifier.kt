package com.deepseek.android.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.deepseek.android.MainActivity
import com.deepseek.android.R

/**
 * M680：通知栏「实时对话进度」。
 *
 * 一条常驻通知跟着正在生成的那一轮回答走：
 * 标题 = 会话标题，正文 = 生成文本的尾部预览，subText = 已生成字数 + 计时，进度条 = 不确定态。
 * 收尾时前台直接撤掉，后台则换成一条「回答完成」的一次性通知（点一下回到会话）。
 *
 * 边界（别过度承诺）：这里**没有**前台服务，所以它只是"把已经发生的事显示出来"，
 * 不保证进程被系统回收后回答还能继续跑 —— 那一轮的协程本来就挂在 Activity 的 viewModelScope 上。
 */
class ChatProgressNotifier(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "chat_progress"
        private const val ONGOING_ID = 6800
        private const val DONE_ID = 6801
        private const val CHANNEL_NAME = "对话进度"
        private const val CHANNEL_DESC = "生成回答时在通知栏显示实时字数与用时"
    }

    private val manager = NotificationManagerCompat.from(context)

    /** 能不能发通知：系统总开关 + Android 13 的运行时权限都要有。 */
    fun canPost(): Boolean {
        if (!manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    /** 渠道是幂等的，每次发之前建一遍最省心（用户能在系统里单独关掉它）。 */
    fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            // LOW：进通知栏但不响、不弹横幅 —— 用户正在看别的页面时才需要瞄一眼
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = CHANNEL_DESC
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            // 锁屏只显示"有通知"，正文不落到锁屏上
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }

    @SuppressLint("MissingPermission")
    fun start(title: String, startedAt: Long) {
        if (!canPost()) return
        ensureChannel()
        manager.notify(ONGOING_ID, build(title, "正在生成…", "", startedAt, ongoing = true, done = false))
    }

    @SuppressLint("MissingPermission")
    fun update(title: String, body: String, line: String, startedAt: Long) {
        if (!canPost()) return
        ensureChannel()
        manager.notify(ONGOING_ID, build(title, body, line, startedAt, ongoing = true, done = false))
    }

    /**
     * 一轮结束。常驻通知一定撤掉；只有 App 在后台时才额外留一条「回答完成」——
     * 用户正盯着聊天页时再弹一条"回答完成"是噪音。
     */
    @SuppressLint("MissingPermission")
    fun finish(title: String, body: String, line: String) {
        cancelOngoing()
        if (doneIdSuppressed()) return
        if (!canPost()) return
        ensureChannel()
        manager.notify(
            DONE_ID,
            build(
                title = title,
                body = body.ifBlank { "回答已生成" },
                line = line,
                startedAt = System.currentTimeMillis(),
                ongoing = false,
                done = true,
            ),
        )
    }

    fun cancel() {
        cancelOngoing()
        runCatching { manager.cancel(DONE_ID) }
    }

    private fun cancelOngoing() {
        runCatching { manager.cancel(ONGOING_ID) }
    }

    /** 前台时不留「完成」通知。 */
    private fun doneIdSuppressed(): Boolean = AppForeground.visible

    private fun build(
        title: String,
        body: String,
        line: String,
        startedAt: Long,
        ongoing: Boolean,
        done: Boolean,
    ): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_chat)
            .setColor(ContextCompat.getColor(context, R.color.primary))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setSubText(line.takeIf { it.isNotBlank() })
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(true)
            .setWhen(startedAt)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(
                if (done) NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_PROGRESS,
            )
            .setContentIntent(openAppIntent())
        if (!done) {
            // 不确定态进度条：总字数要等收尾才知道，不编百分比
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            // 回到已有的那个聊天页，不要再叠一个 MainActivity
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** 设置页里的「去系统设置开启通知」。 */
    fun openSystemSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            )
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}

/**
 * App 是否在前台（只在 MainActivity 的 onStart/onStop 里翻）。
 *
 * 不引 `lifecycle-process`：为了"前台就不弹完成通知"这一个判断加一个依赖不划算，
 * 而聊天页就是 MainActivity —— 它可见 = 用户正看着回答。
 */
object AppForeground {
    @Volatile
    var visible: Boolean = false
}
