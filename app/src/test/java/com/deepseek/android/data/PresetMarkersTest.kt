package com.deepseek.android.data

import com.deepseek.android.core.backend.ChatTurn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M519：思考模式 marker 的注入位置与幂等性。
 *
 * 依据 `deepseek_v4_rolepaly_instruct` README FAQ：marker 应放**首轮 user 消息末尾**
 * （"这是训练时的注入位置，效果最稳定"），且两套 marker 互斥（沉浸 / 纯分析）。
 */
class PresetMarkersTest {

    private fun turns(vararg c: Pair<String, String>) = c.map { ChatTurn(it.first, it.second) }

    @Test
    fun defaultModeInjectsNothing() {
        val t = turns("user" to "你好", "assistant" to "你好呀")
        val out = PresetMarkers.applyToFirstUserTurn(t, ThinkingMode.DEFAULT)
        assertEquals(t, out)
        assertEquals("", PresetMarkers.markerText(ThinkingMode.DEFAULT))
    }

    @Test
    fun markerGoesToFirstUserTurnNotLast() {
        val t = turns(
            "user" to "第一句",
            "assistant" to "回复一",
            "user" to "第二句",
        )
        val out = PresetMarkers.applyToFirstUserTurn(t, ThinkingMode.IMMERSIVE)
        assertTrue(out[0].content.startsWith("第一句"))
        assertTrue(out[0].content.contains("【角色沉浸要求】"))
        // 后面的 user 消息不应被动
        assertEquals("第二句", out[2].content)
    }

    @Test
    fun markerIsIdempotent() {
        val t = turns("user" to "第一句")
        val once = PresetMarkers.applyToFirstUserTurn(t, ThinkingMode.ANALYTIC)
        val twice = PresetMarkers.applyToFirstUserTurn(once, ThinkingMode.ANALYTIC)
        assertEquals(once, twice)
        assertEquals(1, twice[0].content.split("【思维模式要求】").size - 1)
    }

    @Test
    fun twoModesAreMutuallyExclusive() {
        val immersive = PresetMarkers.markerText(ThinkingMode.IMMERSIVE)
        val analytic = PresetMarkers.markerText(ThinkingMode.ANALYTIC)
        assertTrue(immersive.contains("请以角色第一人称进行内心独白"))
        assertTrue(analytic.contains("禁止使用圆括号包裹内心独白"))
        assertFalse(immersive == analytic)
    }

    @Test
    fun markerIsSeparatedByBlankLine() {
        val out = PresetMarkers.applyToFirstUserTurn(
            turns("user" to "场景正文"),
            ThinkingMode.IMMERSIVE,
        )
        assertTrue(out[0].content.contains("场景正文\n\n【角色沉浸要求】"))
    }

    @Test
    fun presetRoundTripKeepsNewFields() {
        // 注意：org.json 在 JVM 单测里是空桩，序列化往返放到设备上验证，
        // 这里只验证非 JSON 的行为：字段保留 + effectiveSystem 展开变量。
        val p = TonePresetStore.defaultPreset().copy(
            id = "x",
            thinkingMode = ThinkingMode.ANALYTIC,
            charName = "小深",
            userName = "主人",
            extra = "称呼我 {{user}}，你是 {{char}}。",
        )
        assertEquals(ThinkingMode.ANALYTIC, p.thinkingMode)
        assertEquals("小深", p.charName)
        assertEquals("主人", p.userName)
        assertTrue(p.effectiveSystem().contains("称呼我 主人，你是 小深。"))
    }
    @Test
    fun markerUsesOpeningThinkTagNotClosing() {
        // 回归：曾经把 "${'<'}think>" 拼成了 "</think>"，畸形指令会让模型陷入超长思考/卡住
        listOf(ThinkingMode.IMMERSIVE, ThinkingMode.ANALYTIC).forEach { mode ->
            val text = PresetMarkers.markerText(mode)
            assertTrue("$mode 应包含 <think>", text.contains("<think>"))
            assertFalse("$mode 不应包含 </think>", text.contains("</think>"))
        }
    }
}
