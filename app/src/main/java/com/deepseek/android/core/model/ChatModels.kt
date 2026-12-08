package com.deepseek.android.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

enum class Role { USER, ASSISTANT, SYSTEM, UNKNOWN }

data class SessionInfo(
    val id: String,
    val title: String?,
    val modelType: String?,
)

/**
 * 与服务端 `chat_session` / `chat_messages` 结构对齐的消息模型。
 * 字段名保持服务端语义，映射在 MessageMapper 里完成。
 */
data class ChatMessage(
    val messageId: Long,
    val parentId: Long?,
    val role: Role,
    val status: String,
    val thinkingEnabled: Boolean,
    val searchEnabled: Boolean,
    val searchTriggered: Boolean,
    val accumulatedTokenUsage: Long,
    val conversationMode: String?,
    val hasPendingFragment: Boolean,
    val fragments: List<Fragment>,
    val citations: List<Citation> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    /** M427：同一轮回答的版本数（>1 时显示 < 2/2 > 切换器） */
    val versionCount: Int = 0,
    val versionIndex: Int = 0,
    /** M509：这一轮用量的明细（参考版 「本轮消耗额度」面板的数据）。 */
    val usageBreakdown: UsageBreakdown? = null,
) {
    val isFinished: Boolean get() = status == "FINISHED"
    val isStreaming: Boolean get() = status == "WIP"

    val answerText: String
        get() = fragments.filterIsInstance<ResponseFragment>().joinToString("") { it.content }

    val thinkingText: String
        get() = fragments.filterIsInstance<ThinkFragment>().joinToString("") { it.content }

    val searches: List<ToolSearchFragment>
        get() = fragments.filterIsInstance<ToolSearchFragment>()

    val openedLinks: List<ToolOpenFragment>
        get() = fragments.filterIsInstance<ToolOpenFragment>()
}

sealed interface Fragment {
    val id: Long
    val stageId: Long?
}

data class ThinkFragment(
    override val id: Long,
    override val stageId: Long?,
    val content: String,
    val elapsedSecs: Double?,
    val references: List<FragmentReference>,
) : Fragment

data class ResponseFragment(
    override val id: Long,
    override val stageId: Long?,
    val content: String,
    val references: List<FragmentReference>,
) : Fragment

data class RequestFragment(
    override val id: Long,
    override val stageId: Long?,
    val content: String,
) : Fragment

data class ToolSearchFragment(
    override val id: Long,
    override val stageId: Long?,
    val status: String?,
    val content: String?,
    val queries: List<String>,
    val results: List<SearchResult>,
    /** M495：`search` / `deep_search` / `image_search` …，决定文案是「已阅读」还是「已搜索到」。 */
    val kind: String? = null,
) : Fragment

data class ToolOpenFragment(
    override val id: Long,
    override val stageId: Long?,
    val status: String?,
    val result: SearchResult?,
) : Fragment

data class UnknownFragment(
    override val id: Long,
    override val stageId: Long?,
    val type: String,
    val raw: JsonObject,
) : Fragment

data class SearchResult(
    val url: String,
    val title: String?,
    val snippet: String?,
    val siteName: String?,
    val siteIcon: String?,
    val publishedAt: Double?,
)

data class Citation(
    val url: String,
    val title: String?,
    val startIndex: Int?,
    val endIndex: Int?,
)

@Serializable
data class Attachment(
    val uri: String,
    val name: String,
    val size: Long,
    val mime: String,
    /** M432：Files API 上传后的 `file-api-...`，后续请求直接引用，不用重复上传。 */
    val remoteId: String? = null,
) {
    val isImage: Boolean get() = mime.startsWith("image/")
}

data class FragmentReference(
    val id: Long,
    val type: String?,
)
