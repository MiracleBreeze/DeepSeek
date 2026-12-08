package com.deepseek.android.core.protocol

import com.deepseek.android.core.model.ThinkFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatStreamReducerTest {

    private fun load(name: String): String {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "fixture $name not found"
        }
        return stream.bufferedReader().use { it.readText() }
    }

    private fun reduce(name: String): ChatStreamReducer {
        val reducer = ChatStreamReducer()
        reducer.consumeAll(SseParser.parse(load(name)))
        return reducer
    }

    @Test
    fun allFixturesEndFinishedWithFragments() {
        for (index in 1..6) {
            val reducer = reduce("fixture$index.sse")
            val message = reducer.message()
            assertNotNull("fixture$index 没有归约出消息", message)
            assertEquals("fixture$index 状态", "FINISHED", message!!.status)
            assertTrue("fixture$index 没有片段", message.fragments.isNotEmpty())
            assertTrue("fixture$index 没有收到 close", reducer.closed)
        }
    }

    @Test
    fun plainAnswerHasResponseText() {
        val message = reduce("fixture4.sse").message()!!
        assertTrue("普通回答内容为空", message.answerText.isNotBlank())
    }

    @Test
    fun thinkingFixtureHasThinkFragment() {
        val message = reduce("fixture3.sse").message()!!
        val think = message.fragments.filterIsInstance<ThinkFragment>().firstOrNull()
        assertNotNull("没有 THINK 片段", think)
        assertTrue("思考内容为空", think!!.content.isNotBlank())
    }

    @Test
    fun searchFixtureHasToolSearchAndOpen() {
        val message = reduce("fixture1.sse").message()!!
        val search = message.searches.firstOrNull()
        assertNotNull("没有 TOOL_SEARCH 片段", search)
        assertTrue("搜索结果为空", search!!.results.isNotEmpty())
        assertTrue("搜索来源 URL 异常", search.results.first().url.startsWith("http"))
        assertTrue("没有 TOOL_OPEN 片段", message.openedLinks.isNotEmpty())
    }
}
