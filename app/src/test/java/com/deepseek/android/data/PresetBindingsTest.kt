package com.deepseek.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M540：预设被删除时，绑定它的会话要显式清理并告知用户
 * （以前是 `currentPreset()` 静默回落到全局，用户完全看不出来）。
 */
class PresetBindingsTest {

    private fun session(id: String, presetId: String?) =
        StoredSession(id = id, presetId = presetId)

    @Test
    fun countsOnlyBoundSessions() {
        val list = listOf(session("a", "p1"), session("b", "p2"), session("c", null), session("d", "p1"))
        assertEquals(2, PresetBindings.countBound(list, "p1"))
        assertEquals(1, PresetBindings.countBound(list, "p2"))
        assertEquals(0, PresetBindings.countBound(list, "p3"))
    }

    @Test
    fun clearsOnlyTheDeletedPreset() {
        val list = listOf(session("a", "p1"), session("b", "p2"), session("c", "p1"))
        val (out, changed) = PresetBindings.clearBinding(list, "p1")
        assertEquals(2, changed)
        assertNull(out.first { it.id == "a" }.presetId)
        assertNull(out.first { it.id == "c" }.presetId)
        // 其它预设的绑定不受影响（「A 会话猫娘、B 会话奸商」不能互相串）
        assertEquals("p2", out.first { it.id == "b" }.presetId)
    }

    @Test
    fun noBindingMeansNoChange() {
        val list = listOf(session("a", null), session("b", "other"))
        val (out, changed) = PresetBindings.clearBinding(list, "p1")
        assertEquals(0, changed)
        assertEquals(list.map { it.presetId }, out.map { it.presetId })
        assertTrue(out.size == list.size)
    }
}
