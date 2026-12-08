package com.deepseek.android.ui.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** P1：通话状态机是纯迁移，不碰网络/录音，所以可以直接单测。 */
class CallSessionControllerTest {

    private fun listening(): CallSessionController =
        CallSessionController().apply { onConnected() }

    @Test
    fun `entering shows connecting with dots`() {
        val c = CallSessionController()
        assertEquals(CallPhase.Entering, c.phase)
        assertEquals("接通中", c.statusText)
        assertTrue(c.showsDots)
        assertFalse(c.showsInterruptHint)
    }

    @Test
    fun `connected goes to listening`() {
        val c = listening()
        assertEquals(CallPhase.Listening, c.phase)
        assertEquals("正在聆听", c.statusText)
        assertTrue(c.showsDots)
        assertNull(c.turns.firstOrNull())
    }

    @Test
    fun `full turn walks recognizing thinking speaking listening`() {
        val c = listening()
        c.onUserTurnStarted()
        assertEquals(CallPhase.Recognizing, c.phase)

        c.onUserText("  你好  ")
        assertEquals(CallPhase.Thinking, c.phase)
        assertEquals("正在思考", c.statusText)
        assertTrue(c.showsInterruptHint)
        assertEquals("你好", c.turns.last().text)

        c.onAssistantStarted()
        assertEquals(CallPhase.Speaking, c.phase)
        assertNull(c.statusText)                     // Speaking 只显示胶囊
        assertTrue(c.showsInterruptHint)

        c.onAssistantText("在的")
        assertEquals(2, c.turns.size)
        assertEquals(CallSessionController.ASSISTANT, c.turns.last().role)

        c.onAssistantFinished()
        assertEquals(CallPhase.Listening, c.phase)
        assertFalse(c.showsInterruptHint)
        assertTrue(c.showsDots)
    }

    @Test
    fun `empty recognition returns to listening without a turn`() {
        val c = listening()
        c.onUserTurnStarted()
        c.onUserText("   ")
        assertEquals(CallPhase.Recognizing, c.phase)  // 空文本不推进
        assertEquals(0, c.turns.size)
        c.onEmptyRecognition()
        assertEquals(CallPhase.Listening, c.phase)
    }

    @Test
    fun `interrupt only from thinking or speaking`() {
        val c = listening()
        c.interrupt()
        assertEquals(CallPhase.Listening, c.phase)    // 聆听态点球不改变状态

        c.onUserTurnStarted()
        c.onUserText("在吗")
        c.interrupt()
        assertEquals(CallPhase.Listening, c.phase)
        assertFalse(c.showsInterruptHint)
    }

    @Test
    fun `mute overrides text and hides dots and hint`() {
        val c = listening()
        assertTrue(c.toggleMute())
        assertEquals(CallSessionController.MUTED_TEXT, c.statusText)
        assertFalse(c.showsDots)
        assertFalse(c.showsInterruptHint)
        assertFalse(c.toggleMute())
        assertEquals("正在聆听", c.statusText)
    }

    @Test
    fun `mute wins over thinking hint`() {
        val c = listening()
        c.onUserTurnStarted()
        c.onUserText("你好")
        c.toggleMute()
        assertFalse(c.showsInterruptHint)            // 静音时不显示"说话或轻触打断"
        assertEquals(CallSessionController.MUTED_TEXT, c.statusText)
    }

    @Test
    fun `fail and retry`() {
        val c = listening()
        c.fail()
        assertEquals(CallPhase.Error, c.phase)
        assertEquals("网络暂时无法连接", c.statusText)
        assertFalse(c.showsDots)
        c.retry()
        assertEquals(CallPhase.Listening, c.phase)
    }

    @Test
    fun `end stops everything`() {
        val c = listening()
        c.end()
        assertEquals(CallPhase.Ended, c.phase)
        assertFalse(c.isActive)
        assertNull(c.statusText)
        assertFalse(c.showsInterruptHint)
    }
}
