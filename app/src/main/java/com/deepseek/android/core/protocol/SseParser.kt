package com.deepseek.android.core.protocol

/** 一条 SSE 事件； 为空表示只有 data 行的补丁。 */
data class SseEvent(
    val name: String?,
    val data: String,
)

object SseParser {

    fun parse(text: String): List<SseEvent> {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val events = mutableListOf<SseEvent>()

        for (block in normalized.split("\n\n")) {
            if (block.isBlank()) continue

            var name: String? = null
            val data = StringBuilder()

            for (line in block.split('\n')) {
                when {
                    line.startsWith("event:") -> name = line.removePrefix("event:").trim()
                    line.startsWith("data:") -> {
                        if (data.isNotEmpty()) data.append('\n')
                        data.append(line.removePrefix("data:").trimStart())
                    }
                }
            }

            if (name != null || data.isNotEmpty()) {
                events += SseEvent(name, data.toString())
            }
        }
        return events
    }
}
