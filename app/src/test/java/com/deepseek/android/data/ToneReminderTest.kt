package com.deepseek.android.data

import com.deepseek.android.core.backend.official.OfficialTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * M496：latest_reminder 的「地点」与「每轮更新」。
 *
 * 官方格式（公开说明 ）：
 * `date,weekday,location,platform,language`，日期/星期用本地时区。
 */
class ToneReminderTest {

    private fun preset(location: String, language: String = "中文") = TonePreset(
        id = "t",
        name = "t",
        systemPrompt = "s",
        useReminder = true,
        location = location,
        platform = "App",
        language = language,
        extra = "",
    )

    private fun at(text: String): Date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(text)!!

    @Test
    fun reminderHasLocationInThirdSlot() {
        val value = OfficialTone.reminder(preset("中国"), at("2026-11-26 10:00"))
        val parts = value.split(',')
        assertEquals("2026-11-26", parts[0])
        assertEquals("星期四", parts[1])
        assertEquals("中国", parts[2])
        assertEquals("App", parts[3])
        assertEquals("中文", parts[4])
        assertEquals(5, parts.size)
    }

    @Test
    fun englishPresetUsesEnglishWeekdayAndLanguage() {
        val value = OfficialTone.reminder(preset("China", "English"), at("2026-11-26 10:00"))
        val parts = value.split(',')
        assertEquals("Thursday", parts[1])
        assertEquals("English", parts[4])
    }

    @Test
    fun reminderIsRebuiltForEachRound() {
        // 「每轮更新」= 每次请求都重新生成，日期变了内容就变
        val first = OfficialTone.reminder(preset("中国"), at("2026-11-26 23:59"))
        val next = OfficialTone.reminder(preset("中国"), at("2026-11-27 00:01"))
        assertNotEquals(first, next)
        assertTrue(next.startsWith("2026-11-27"))
    }

    @Test
    fun defaultLocationFallsBackToCountryNameNeverCity() {
        // 只从设备国家推国家名（官方拿不到城市时的退路）；不猜城市
        assertEquals("中国", TonePresetStore.defaultLocation(Locale("zh", "CN")))
        assertEquals("United States", TonePresetStore.defaultLocation(Locale("en", "US")))
        assertEquals("", TonePresetStore.defaultLocation(Locale("", "")))
    }

    @Test
    fun builtinDefaultPresetCarriesALocation() {
        // 默认预设不再留空（M496）；具体值取决于运行环境国家，这里只要求非空或有国家可推
        val preset = TonePresetStore.defaultPreset()
        val expected = TonePresetStore.defaultLocation()
        assertEquals(expected, preset.location)
    }
}
