package com.ggchat.android.data

/**
 * M661：外部支持渠道。
 *
 * [SPONSOR_URL] 留空时，「设置 → 关于 → 支持这个项目」只弹一句"还没配置"。
 * 填上爱发电主页地址（形如 `https://afdian.com/a/你的ID`）后即可生效。
 *
 * 原则：
 * - 只放设置页，不做开屏、不做弹窗；
 * - **赞助不换取任何功能**，纯自愿；
 * - 不上架 Google Play，因此不涉及 Play 的支付政策。
 */
object SupportLinks {
    const val SPONSOR_URL: String = "https://afdian.com/a/QQ3212648236"

    /** M663：公开反馈邮箱（只放这一个，别混私人邮箱）。空串 = 隐藏该行。 */
    const val CONTACT_EMAIL: String = ""

    /**
     * M675：更新元数据地址（latest.json）。
     * 形如 `https://raw.githubusercontent.com/<owner>/<repo>/main/latest.json`；
     * 留空 = 「检查更新」只显示当前版本（仓库还没建时就是这样）。
     */
    const val UPDATE_URL: String = "https://raw.githubusercontent.com/ikunboy982688/ggchat/main/latest.json"

    /**
     * M682：镜像地址 —— raw.githubusercontent.com 在国内经常连不上，
     * 启动时静默检查如果只打这一个地址，就是"永远静默失败"，用户永远不知道有新版本。
     * 依次回退，全部失败才当没查过（不提示、不打扰）。
     *
     * 选型（2026-11-30 真机实测，OPPO + 国内网络）：
     * - `gh-proxy.com`：**跟着仓库走**，改完 latest.json 立刻能取到，真机能访问 → 放第一镜像；
     * - jsDelivr 的 `@main` 会把分支解析结果缓存很久（purge 之后仍拿旧文件），
     *   镜像反而会把用户带到已删除的旧版本上 → **不用**；
     * - `raw.githack.com` 在这台真机上 TLS 连不上 → 也不用。
     * 以后加镜像前，先在真机上确认「改完 latest.json 几分钟内能看到新内容」，否则别加。
     */
    val UPDATE_MIRRORS: List<String> = listOf(
        "https://gh-proxy.com/https://raw.githubusercontent.com/ikunboy982688/ggchat/main/latest.json",
    )

    /** 按「首选 → 镜像」顺序给出要尝试的地址（空串自动跳过）。 */
    fun updateUrls(): List<String> = (listOf(UPDATE_URL) + UPDATE_MIRRORS).filter { it.isNotBlank() }

    /** M663：项目仓库地址（留空 = 不显示 GitHub 一行）。 */
    const val REPO_URL: String = "https://github.com/ikunboy982688/ggchat"
}
