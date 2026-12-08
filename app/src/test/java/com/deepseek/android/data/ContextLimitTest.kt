package com.deepseek.android.data

import com.deepseek.android.core.backend.ChatTurn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M525：上下文条数限制 + 开场白。
 */
class ContextLimitTest {

    private fun turns(vararg roles: String) = roles.map { ChatTurn(it, "$it-内容") }

    @Test
    fun zeroMeansUnlimited() {
        val h = turns("user", "assistant", "user", "assistant")
        assertEquals(h, ContextLimit.apply(h, 0))
    }

    @Test
    fun shorterThanLimitIsUntouched() {
        val h = turns("user", "assistant")
        assertEquals(h, ContextLimit.apply(h, 10))
    }

    @Test
    fun keepsLastNMessages() {
        val h = turns("user", "assistant", "user", "assistant", "user", "assistant")
        val out = ContextLimit.apply(h, 4)
        assertEquals(4, out.size)
        assertEquals("user", out.first().role)
        assertEquals(h.last(), out.last())
    }

    @Test
    fun neverStartsWithAssistant() {
        // 取最后 3 条会以 assistant 开头 → 继续往后丢，直到以 user 开头
        val h = turns("user", "assistant", "user", "assistant")
        val out = ContextLimit.apply(h, 3)
        assertEquals("user", out.first().role)
        assertTrue(out.size <= 3)
    }

    @Test
    fun openingTextExpandsVariablesAndTrims() {
        val p = TonePresetStore.defaultPreset().copy(
            openingMessage = "  （{{char}}抬头看你）又来赊账？{{user}}  ",
            charName = "王掌柜",
            userName = "客人",
        )
        assertEquals("（王掌柜抬头看你）又来赊账？客人", p.openingText())
    }

    @Test
    fun emptyOpeningStaysEmpty() {
        val p = TonePresetStore.defaultPreset().copy(openingMessage = "   ")
        assertEquals("", p.openingText())
    }
}
