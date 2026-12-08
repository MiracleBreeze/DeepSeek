package com.deepseek.android.data

import java.io.File
import java.io.FileOutputStream

/**
 * M632：**原子写文件**。
 *
 * 之前 `SessionStore.save()` 直接 `file.writeText(...)`：先截断再写，
 * 写到一半被系统杀掉（或磁盘满）→ `sessions.json` 变成半截 JSON → 解析失败 →
 * `load()` 的 `getOrElse { mutableListOf() }` 把它当"没有会话"→ **历史全丢**。
 *
 * 这里改成标准做法：
 * 1. 写 ，`flush` + `fd.sync()` 确保真的落盘；
 * 2. 旧文件先复制成 （一份兜底）；
 * 3. `tmp.renameTo(file)` 原子替换（rename 在同一文件系统上是原子的）；
 * 4. rename 不可用时退化为"复制 + 删除"，仍然保留 `.bak`。
 *
 * 纯  实现，**不依赖 Android**，所以可以直接写 JVM 单测
 * （见 `AtomicJsonFileTest`）。
 */
object AtomicJsonFile {

    fun tmpFileFor(file: File): File = File(file.parentFile, "${file.name}.tmp")

    fun backupFileFor(file: File): File = File(file.parentFile, "${file.name}.bak")

    /** 原子写入 UTF-8 文本；失败会抛出，由调用方决定是否吞掉。 */
    fun write(file: File, text: String) {
        val dir = file.parentFile ?: error("文件没有父目录：${file.path}")
        if (!dir.exists()) dir.mkdirs()

        val tmp = tmpFileFor(file)
        FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
            out.fd.sync()
        }

        // 旧文件先留一份备份（失败不影响主流程）
        if (file.exists()) {
            runCatching { file.copyTo(backupFileFor(file), overwrite = true) }
        }

        if (!tmp.renameTo(file)) {
            // 某些存储（FUSE / 外置 SD / 个别 ROM）rename 会失败：退化为覆盖复制
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    /** 读主文件；主文件缺失或内容损坏时回退到 `.bak`。 */
    fun readOrBackup(file: File): String? {
        if (file.exists()) {
            val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
            if (!text.isNullOrBlank()) return text
        }
        val bak = backupFileFor(file)
        if (bak.exists()) {
            return runCatching { bak.readText(Charsets.UTF_8) }.getOrNull()
        }
        return null
    }

    /** 主文件损坏时，把它改名留证（便于排查/人工恢复），返回新路径。 */
    fun quarantine(file: File): File? {
        if (!file.exists()) return null
        val target = File(file.parentFile, "${file.name}.corrupt-${System.currentTimeMillis()}")
        return if (runCatching { file.renameTo(target) }.getOrDefault(false)) target else null
    }
}
