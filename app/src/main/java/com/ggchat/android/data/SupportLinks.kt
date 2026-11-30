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
     * 选型（2026-11-30 实测）：githack 跟着仓库即时更新；jsDelivr 缓存很久，
     * **改完 latest.json 必须 purge**（见 docs/UPDATE-FLOW.md），所以放最后一位。
     */
    val UPDATE_MIRRORS: List<String> = listOf(
        "https://raw.githack.com/ikunboy982688/ggchat/main/latest.json",
        "https://cdn.jsdelivr.net/gh/ikunboy982688/ggchat@main/latest.json",
    )

    /** 按「首选 → 镜像」顺序给出要尝试的地址（空串自动跳过）。 */
    fun updateUrls(): List<String> = (listOf(UPDATE_URL) + UPDATE_MIRRORS).filter { it.isNotBlank() }

    /** M663：项目仓库地址（留空 = 不显示 GitHub 一行）。 */
    const val REPO_URL: String = "https://github.com/ikunboy982688/ggchat"
}
