package com.deepseek.android.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M415：4 条官方 demo 打包进 `res/raw` 后，`voice_id → 资源` 的映射必须一一对上。
 * 这个测试的价值：资源名写错是在**构建期**就炸的，但"某个音色悄悄回退到海星"只会在运行时
 * 播错声音——那种错误没人会注意到，所以在这儿钉住。
 */
class VoiceDemoTracksTest {

    private val ids = listOf("mira", "echo", "stella", "tide")

    @Test
    fun everyVoiceHasItsOwnTrack() {
        val res = ids.map { VoiceDemoTracks.resId(it) }
        assertTrue("所有 id 都要有资源", res.all { it != 0 })
        assertEquals("4 条 demo 必须互不相同", 4, res.toSet().size)
    }

    @Test
    fun tideIsNotTheFallback() {
        // 之前最容易出的错：tide 忘了映射，静默回退成海星
        assertNotEquals(VoiceDemoTracks.resId("stella"), VoiceDemoTracks.resId("tide"))
    }

    @Test
    fun unknownVoiceFallsBackToStella() {
        assertEquals(VoiceDemoTracks.resId("stella"), VoiceDemoTracks.resId("nope"))
    }
}
