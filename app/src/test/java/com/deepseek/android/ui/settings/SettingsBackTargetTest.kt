package com.deepseek.android.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * M543：设置页的「上一级」去向表。
 *
 * 回归背景：设置里以前没有 BackHandler，系统返回（含返回手势）不管在第几层都直接 finish()
 * 回到聊天页；页内「‹」箭头却是对的。现在两者共用这张表。
 */
class SettingsBackTargetTest {

    @Test
    fun accountChildGoesBackToAccount() {
        // M547：登录设备管理 / 未成年人模式 / 我共享的链接 已删除，只剩注销账号这一层
        assertEquals("account", settingsBackTarget("deleteAccount"))
    }

    @Test
    fun firstLevelPagesGoBackToSettingsRoot() {
        listOf("account", "data", "providers", "tone", "context", "font", "personalize", "agreement", "help", "advanced", "features")
            .forEach { assertNull("$it 应回到设置首页", settingsBackTarget(it)) }
    }

    @Test
    fun unknownPageFallsBackToRoot() {
        // 新增页面忘了登记时，至少是「回到首页」而不是崩/留在原地
        assertNull(settingsBackTarget("somethingNew"))
        assertNull(settingsBackTarget(null))
    }
}
