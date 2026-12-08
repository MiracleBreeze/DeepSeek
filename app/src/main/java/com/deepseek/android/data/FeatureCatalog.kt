package com.deepseek.android.data

/** M546：功能状态（说明书的唯一数据源，App 内「功能与限制」页直接渲染它）。 */
enum class FeatureStatus(val label: String) {
    FULL("可用"),
    LIMITED("有限制"),
    PLANNED("暂未支持"),
}

/** 一条功能说明。 */
data class FeatureEntry(
    val name: String,
    val status: FeatureStatus,
    val note: String,
)

/**
 * M546：**功能与限制**清单（单一数据源）。
 *
 *  与本表一一对应；改这里就要同步那份文档（AGENTS.md 里也写了这条规矩）。
 * 状态只有三档：可用 / 有限制 / 暂未支持 —— 不要写"即将上线"这种没有排期的话。
 */
object FeatureCatalog {

    val entries: List<FeatureEntry> = listOf(
        FeatureEntry("对话（DeepSeek 官方 API）", FeatureStatus.FULL, "填自己的 API Key，默认走 api.deepseek.com 的 Anthropic 兼容接口"),
        FeatureEntry("第三方接口", FeatureStatus.FULL, "高级功能：任意 OpenAI / Anthropic 兼容接口，快速/专家各绑一个模型"),
        FeatureEntry("思考过程", FeatureStatus.FULL, "深度思考开关；思考内容可展开/折叠"),
        FeatureEntry("智能搜索与来源", FeatureStatus.FULL, "搜索步骤、来源胶囊、正文角标；深度搜索/普通搜索会区分显示"),
        FeatureEntry("打开网页（read_link）", FeatureStatus.FULL, "正文里的链接可在应用内打开，链接签名会随历史回传"),
        FeatureEntry("公式渲染", FeatureStatus.FULL, "自研 TeX 子集 + 官方 CM 字体；大定界符用缩放近似，个别宏未实现"),
        FeatureEntry("Mermaid 图表", FeatureStatus.FULL, "复用官方 viewer 渲染；可保存 PNG 到相册、全屏查看"),
        FeatureEntry("代码高亮 / 表格", FeatureStatus.LIMITED, "GFM 表格的全屏查看暂未做（点击只提示）"),
        FeatureEntry("预设（身份/角色/思考模式）", FeatureStatus.FULL, "高级功能：身份提示词、日期提醒、开场白、采样参数，可按会话绑定"),
        FeatureEntry("会话级预设", FeatureStatus.FULL, "侧边栏长按会话 →「预设」"),
        FeatureEntry("上下文管理", FeatureStatus.FULL, "高级功能：窗口 32k/64k/128k、自动压缩、手动「立即压缩」"),
        FeatureEntry("MCP 工具（实验性）", FeatureStatus.LIMITED, "高级功能：可连 Streamable HTTP 的 MCP 服务器、列工具、在对话里调用；暂未完善——工具阶段无界面反馈、长任务可能中断"),
        FeatureEntry("上下文用量显示", FeatureStatus.FULL, "用量面板里显示窗口与已用百分比（任何模式都有）"),
        FeatureEntry("通知栏对话进度", FeatureStatus.FULL, "生成回答时在通知栏显示实时字数与用时，切到后台也能看；前台完成不打扰（设置 → 个性化可关）"),
        FeatureEntry("语音输入", FeatureStatus.LIMITED, "按住说话，识别后会先转文字；识别中切后台会中断，不保留录音"),
        FeatureEntry("朗读（TTS）", FeatureStatus.LIMITED, "4 个官方音色中只有「海星 / 暗潮」可用，另两个标注「官方暂未开放」"),
        FeatureEntry("语音通话", FeatureStatus.LIMITED, "回合制（ASR → 模型 → 分句 TTS），不是官方的实时双向；无声纹/评分"),
        FeatureEntry("附件（图片 / 文档）", FeatureStatus.FULL, "图片与文档走官方 Files API；带附件时会强制使用快速模式（官方同款限制）"),
        FeatureEntry("导入 / 导出聊天记录", FeatureStatus.FULL, "兼容官方导出的 zip（v3 格式），导入只在本机解析"),
        FeatureEntry("分享 / 生成长图", FeatureStatus.LIMITED, "分享长图可用；二维码暂未支持"),
        FeatureEntry("字体大小 / 深色 / 语言", FeatureStatus.LIMITED, "字体 7 档、深色跟随系统；语言目前只有中文与英文"),
        FeatureEntry("账号（官方 App / 开放平台）", FeatureStatus.LIMITED, "登录只用于同步头像、导入聊天记录、查看余额/充值；不影响对话"),
        FeatureEntry("检查更新", FeatureStatus.FULL, "设置 → 关于 → 检查更新：读 latest.json，下载新版本 APK 并校验 SHA256，再交给系统安装器（手动触发，不做启动检查）"),
        FeatureEntry("登录 / 注册全套页面", FeatureStatus.PLANNED, "本应用不提供账号体系，只用你自己的 API Key"),
    )

    fun grouped(): List<Pair<FeatureStatus, List<FeatureEntry>>> =
        FeatureStatus.entries.map { status -> status to entries.filter { it.status == status } }
}
