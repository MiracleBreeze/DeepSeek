package com.deepseek.android.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * M647：**备份与还原**。
 *
 * 产物是一个 zip（`.dsbak`），里面是"按项打包"的原始数据：
 *
 * ```
 * meta.json                 {format, createdAt, includes[]}
 * files/sessions.json       会话（含消息）
 * files/attachments/…       附件文件（可选）
 * prefs/dsgoog_tone.xml     预设
 * prefs/dsgoog_settings.xml 设置
 * prefs/dsgoog_mcp.xml      MCP 配置
 * prefs/api_providers.xml   模型供应商
 * prefs/api_credentials.xml API Key
 * ```
 *
 * 为什么直接存 SharedPreferences 的 XML：
 * - 设置项太多了（几十个 key），逐项映射容易漏；
 * - 原始 XML 是 AOSP 的稳定格式，还原后**重启应用**即可全量生效。
 *
 * 例外是会话：它是 `files/sessions.json`（原子写 + `.bak`），还原时直接覆盖并清掉 `.bak`，
 * 这样下次 `load()` 读到的就是备份内容。
 */
object BackupManager {

    const val EXTENSION = "dsbak"
    private const val FORMAT = 1

    const val META = "meta.json"
    const val SESSIONS = "files/sessions.json"
    const val TONE = "prefs/dsgoog_tone.xml"
    const val SETTINGS = "prefs/dsgoog_settings.xml"
    const val MCP = "prefs/dsgoog_mcp.xml"
    const val PROVIDERS = "prefs/api_providers.xml"
    const val CREDENTIALS = "prefs/api_credentials.xml"
    /** M649：开放平台登录态（token + 上次导入时间）。用户反馈"勾了全部却没恢复平台登录"，就是因为之前没打包这个。 */
    const val ACCOUNT = "prefs/official_account.xml"
    /** M668：聊天背景图（勾选「设置」时一并导出）。 */
    const val CHAT_BG = "files/chat_bg.jpg"
    const val ATTACHMENTS_DIR = "files/attachments/"

    /** 备份项选择。默认**不含**密钥与附件（体积大 / 敏感）。 */
    data class Selection(
        val sessions: Boolean = true,
        val presets: Boolean = true,
        val settings: Boolean = true,
        val mcp: Boolean = true,
        val providers: Boolean = false,
        val attachments: Boolean = false,
    ) {
        fun labels(): List<String> = buildList {
            if (sessions) add("会话历史")
            if (presets) add("预设")
            if (settings) add("设置")
            if (mcp) add("MCP 配置")
            if (providers) add("API 供应商与密钥 / 平台登录")
            if (attachments) add("附件文件")
        }

        fun isEmpty(): Boolean = labels().isEmpty()
    }

    /** 还原结果：实际恢复了哪些分区。 */
    data class RestoreResult(val restored: List<String>, val needsRestart: Boolean)

    // ---------------------------------------------------------------- 打包

    fun export(context: Context, out: OutputStream, selection: Selection): Int {
        require(!selection.isEmpty()) { "至少选择一项" }
        val entries = LinkedHashMap<String, ByteArray>()

        val meta = JSONObject().apply {
            put("format", FORMAT)
            put("app", "DeepSeek")
            put("createdAt", System.currentTimeMillis())
            put("includes", JSONArray(selection.labels()))
        }
        entries[META] = meta.toString().toByteArray(Charsets.UTF_8)

        val filesDir = context.filesDir
        val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs")

        if (selection.sessions) {
            File(filesDir, "sessions.json").takeIf { it.exists() }?.let { entries[SESSIONS] = it.readBytes() }
        }
        if (selection.presets) {
            File(prefsDir, "dsgoog_tone.xml").takeIf { it.exists() }?.let { entries[TONE] = it.readBytes() }
        }
        if (selection.settings) {
            File(prefsDir, "dsgoog_settings.xml").takeIf { it.exists() }?.let { entries[SETTINGS] = it.readBytes() }
                // M668：聊天背景图（和设置一起走，避免"还原后背景没了"）
                File(filesDir, "chat_bg.jpg").takeIf { it.exists() }?.let { entries[CHAT_BG] = it.readBytes() }
        }
        if (selection.mcp) {
            File(prefsDir, "dsgoog_mcp.xml").takeIf { it.exists() }?.let { entries[MCP] = it.readBytes() }
        }
        if (selection.providers) {
            File(prefsDir, "api_providers.xml").takeIf { it.exists() }?.let { entries[PROVIDERS] = it.readBytes() }
            File(prefsDir, "api_credentials.xml").takeIf { it.exists() }?.let { entries[CREDENTIALS] = it.readBytes() }
            File(prefsDir, "official_account.xml").takeIf { it.exists() }?.let { entries[ACCOUNT] = it.readBytes() }
        }
        if (selection.attachments) {
            val dir = File(filesDir, "attachments")
            if (dir.exists()) {
                dir.walkTopDown().filter { it.isFile }.forEach { f ->
                    val rel = f.relativeTo(filesDir).path.replace('\\', '/')
                    entries["files/$rel"] = f.readBytes()
                }
            }
        }

        writeZip(out, entries)
        return entries.size
    }

    // ---------------------------------------------------------------- 还原

    /**
     * 还原。**只恢复备份里真实存在、且格式受支持的分区**（不会因为备份里没有某项就清空它）。
     */
    fun restore(context: Context, input: InputStream): RestoreResult {
        val entries = readZip(input)
        val metaBytes = entries[META] ?: error("不是有效的备份文件（缺少 meta.json）")
        val meta = runCatching { JSONObject(String(metaBytes, Charsets.UTF_8)) }.getOrElse { error("meta.json 解析失败") }
        if (meta.optInt("format", 0) != FORMAT) error("备份格式版本不支持（${meta.optInt("format")}）")

        val filesDir = context.filesDir
        val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs").apply { mkdirs() }
        val restored = mutableListOf<String>()
        var needsRestart = false

        entries[SESSIONS]?.let {
            AtomicJsonFile.write(File(filesDir, "sessions.json"), String(it, Charsets.UTF_8))
            AtomicJsonFile.backupFileFor(File(filesDir, "sessions.json")).delete()
            restored += "会话历史"
        }
        fun restorePref(name: String, entry: String, label: String) {
            entries[entry]?.let {
                File(prefsDir, name).writeBytes(it)
                restored += label
                needsRestart = true
            }
        }
        restorePref("dsgoog_tone.xml", TONE, "预设")
        restorePref("dsgoog_settings.xml", SETTINGS, "设置")
        restorePref("dsgoog_mcp.xml", MCP, "MCP 配置")
        restorePref("api_providers.xml", PROVIDERS, "API 供应商")
        restorePref("api_credentials.xml", CREDENTIALS, "API Key")
        restorePref("official_account.xml", ACCOUNT, "开放平台登录")

    // M668：聊天背景图
    entries[CHAT_BG]?.let {
        File(filesDir, "chat_bg.jpg").writeBytes(it)
        restored += "聊天背景"
    }

        // 附件：按原相对路径落回 files/
        entries.keys.filter { it.startsWith(ATTACHMENTS_DIR) }.forEach { key ->
            val rel = key.removePrefix("files/")
            val dst = File(filesDir, rel)
            dst.parentFile?.mkdirs()
            dst.writeBytes(entries.getValue(key))
            if (!restored.contains("附件文件")) restored += "附件文件"
        }

        return RestoreResult(restored, needsRestart)
    }

    // ---------------------------------------------------------------- zip 读写（纯 JVM，可单测）

    fun writeZip(out: OutputStream, entries: Map<String, ByteArray>) {
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    fun readZip(input: InputStream): Map<String, ByteArray> {
        val out = LinkedHashMap<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (e.isDirectory) continue
                val buf = ByteArrayOutputStream()
                zip.copyTo(buf)
                // 单条目上限 64MB，避免恶意/损坏备份把内存撑爆
                if (buf.size() <= 64 * 1024 * 1024) out[e.name] = buf.toByteArray()
                zip.closeEntry()
            }
        }
        return out
    }

    /** 读取备份里的 meta（UI 用来预览"这份备份包含什么"）。 */
    fun peekMeta(input: InputStream): JSONObject? = runCatching {
        val entries = readZip(input)
        entries[META]?.let { JSONObject(String(it, Charsets.UTF_8)) }
    }.getOrNull()
}