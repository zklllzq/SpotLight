package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v14810 优化7：横屏开关 release 生效 + 与 HDR 同组「界面显示」。
 */
class InterfaceDisplayGroupTest {

    private fun readSrc(path: String): String = (
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$path").takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$path")
        ).readCode()

    @Test
    fun `group label renamed to 界面显示`() {
        val src = readSrc("ui/screens/MoreSettingsScreen.kt")
        assertTrue(src.hasCode("\"界面显示\""))
        assertFalse("旧组标签「视觉效果」应移除", src.hasCode("\"视觉效果\""))
    }

    @Test
    fun `landscape card lives in display group not debug section`() {
        val src = readSrc("ui/screens/MoreSettingsScreen.kt")
        assertFalse(
            "横屏卡不得再挂在调试区",
            src.hasCode("debug_force_candybar_landscape_card"),
        )
        assertTrue(src.hasText("force_candybar_landscape_card"))
        assertTrue(
            "大屏 / 折叠屏须按 shouldShowCandybarLandscapeSwitch 隐藏直板机横屏开关",
            src.hasCode("shouldShowCandybarLandscapeSwitch") &&
                src.hasCode("showCandybarLandscapeSwitch"),
        )
    }

    @Test
    fun `landscape switch effective in release`() {
        val src = readSrc("MainActivity.kt")
        val anchor = Regex("""val forceCandybarLandscapeUi\s*(=|by)""").find(src)
        assertTrue("锚点失效：MainActivity 未找到 forceCandybarLandscapeUi 声明", anchor != null)
        val block = src.substring(anchor!!.range.last + 1).substringBefore("val adaptiveInfo")
        assertFalse(
            "release 不得再被 BuildConfig.DEBUG 清零",
            block.hasCode("BuildConfig.DEBUG"),
        )
    }
}
