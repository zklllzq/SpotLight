package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阶段 1 · 3.2：竖屏设置 L2 必须接入共享 [SettingsL2Content]，
 * MainActivity 不得再保留二十余块页面副本。
 * 横竖屏两处宿主都经 [SettingsL2PageStore] 取同一份可搬家内容，转屏时页面换宿主不重建。
 */
class SettingsL2SingleTreeGuardTest {

    @Test
    fun portraitHost_usesSharedSettingsL2Content() {
        val host = SourceGuard.readExact("ui/adaptive/PortraitSettingsL2Host.kt")
        val content = SourceGuard.readExact("ui/adaptive/SettingsL2Content.kt")
        val landscape = SourceGuard.readFamily("ui/LightSpotHomeTabPagerLayers.kt")
        // MainActivity 族：Host 接入点在 LightSpotAppBackAndL2.kt；禁止性断言扫整族
        val main = SourceGuard.readFamily("MainActivity.kt")
        assertTrue("竖屏 Host 经共用实例", host.hasCode("pages.page("))
        assertTrue("横屏右栏经共用实例", landscape.hasCode("settingsL2Pages.page("))
        assertFalse("竖屏 Host 不得另起一份内容表", host.hasCode("SettingsL2Content("))
        assertFalse("横屏右栏不得另起一份内容表", landscape.hasCode("SettingsL2Content("))
        assertTrue(
            "共用实例必须是可搬家内容，且内部只组合共享内容表",
            content.hasCode("movableContentOf") && content.hasCode("SettingsL2Content("),
        )
        SourceGuard.requireContains(host, "DenseTagSubPageSlide(", "关注主题竖屏进场")
        SourceGuard.requireContains(content, "fun SettingsL2Content(", "共享内容表")
        SourceGuard.requireContains(
            SourceGuard.readExact("LightSpotAppBackAndL2.kt"),
            "PortraitSettingsL2Host(",
            "LightSpotAppBackAndL2 接入 Host",
        )
        assertFalse(
            "MainActivity 不得再直接组合 CloudLlmSettingsScreen",
            main.hasCode("CloudLlmSettingsScreen("),
        )
        assertFalse(
            "MainActivity 不得再直接组合 InferenceTaskListScreen",
            main.hasCode("InferenceTaskListScreen("),
        )
        assertFalse(
            "MainActivity 不得再直接组合 TopicClassificationScreen",
            main.hasCode("TopicClassificationScreen("),
        )
        assertTrue(
            "页面本体只应在 SettingsL2Content 出现",
            content.hasCode("CloudLlmSettingsScreen(") &&
                content.hasCode("InferenceTaskListScreen(") &&
                content.hasCode("TopicClassificationScreen("),
        )
    }
}
