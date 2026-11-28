package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v14810 优化6：阅读洞察/研究简报/问题盒子/关注对象 仅 debug 可见（全部入口统一门控）。
 */
class ExperimentalFeatureVisibilityTest {

    @Test
    fun `research tools flag follows debug build`() {
        assertEquals(BuildConfig.DEBUG, FeatureFlags.showResearchTools)
    }

    private fun readSrc(path: String): String = SourceGuard.readFamily(path)

    @Test
    fun `settings screen gates four entries`() {
        val src = readSrc("ui/screens/SettingsScreen.kt")
        assertTrue(src.hasCode("FeatureFlags.showResearchTools"))
    }

    @Test
    fun `settings L2 gates four subpages`() {
        val src = readSrc("ui/adaptive/SettingsL2Content.kt")
        assertTrue(src.hasCode("FeatureFlags.showResearchTools"))
    }

    @Test
    fun `main activity portrait overlay gates four subpages`() {
        val src = readSrc("ui/adaptive/PortraitSettingsL2Host.kt")
        assertTrue(src.hasCode("FeatureFlags.showResearchTools"))
    }

    @Test
    fun `unfinished capability rows and topic cards are debug only`() {
        val rows = readSrc("ui/screens/AiCapabilitySettingsRows.kt")
        val topic = readSrc("ui/screens/TopicClassificationScreen.kt")
        assertTrue(rows.hasCode("FeatureFlags.showResearchTools"))
        val stack = topic.substringAfter("topic_insight_stack")
        val flagAt = stack.indexOf("FeatureFlags.showResearchTools")
        val timelineAt = stack.indexOf("主题时间线 / 事件跟进")
        assertTrue("两张主题卡必须包在调试开关里", flagAt in 0 until timelineAt)
    }

    @Test
    fun `topic classification capsules gated`() {
        val src = readSrc("ui/screens/TopicClassificationScreen.kt")
        assertTrue(src.hasCode("FeatureFlags.showResearchTools"))
    }

    @Test
    fun `article menu question box entry gated`() {
        val src = readSrc("ui/screens/ArticleScreen.kt")
        assertTrue(src.hasCode("FeatureFlags.showResearchTools"))
    }

    @Test
    fun `only topic watchlist analysis is experimental capability`() {
        assertEquals(
            listOf(AiCapability.TOPIC_WATCHLIST_ANALYSIS),
            AiCapability.entries.filter { it.experimental },
        )
    }

    @Test
    fun `llm settings view model subscribes only non experimental capabilities`() {
        val src = readSrc("ui/screens/LlmSettingsViewModel.kt")
        assertTrue(
            "设置页能力订阅须过滤 experimental",
            src.hasCode("AiCapability.entries.filter { !it.experimental }"),
        )
    }
}
