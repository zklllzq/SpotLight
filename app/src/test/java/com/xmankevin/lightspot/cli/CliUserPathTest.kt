package com.xmankevin.lightspot.cli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CliUserPathTest {

    @Test
    fun hdrSwitchArrivesAtMoreSettings() {
        val journey = CliUserPath.resolve("settings.more.hdr", mapOf("enabled" to "1"))
        assertNotNull(journey)
        assertEquals(CliArriveKind.SETTINGS, journey?.arrive)
        assertEquals("more_settings", journey?.settingsPage)
        assertEquals(CliHitKind.SWITCH, journey?.steps?.single()?.kind)
        assertEquals("settings.more.hdr", journey?.steps?.single()?.hitId)
        assertEquals(true, journey?.steps?.single()?.toOn)
    }

    @Test
    fun favoriteAddWithoutLinkSwipesFirstCardThenTapsReveal() {
        val journey = CliUserPath.resolve("home.favorite.add", emptyMap())
        assertEquals(CliArriveKind.TAB_HOME, journey?.arrive)
        assertEquals(listOf("article.card.", "home.favorite.add."), journey?.steps?.map { it.hitId })
        assertEquals(CliHitKind.SWIPE, journey?.steps?.first()?.kind)
        assertEquals(CliHitKind.TAP, journey?.steps?.last()?.kind)
        assertEquals(true, journey?.steps?.last()?.waitForHit)
    }

    @Test
    fun homeSearchTypesQuery() {
        val journey = CliUserPath.resolve("home.search", mapOf("q" to "hello"))
        assertEquals(CliArriveKind.TAB_HOME, journey?.arrive)
        assertEquals(CliHitKind.TYPE, journey?.steps?.single()?.kind)
        assertEquals("hello", journey?.steps?.single()?.text)
    }

    @Test
    fun cleanupTapsButtonThenConfirm() {
        val journey = CliUserPath.resolve("data.cleanup.mmap", emptyMap())
        assertEquals(listOf("data.cleanup.mmap", "dialog.confirm"), journey?.steps?.map { it.hitId })
        assertTrue(journey?.steps?.last()?.waitForHit == true)
    }

    @Test
    fun exportAliasHitsLogSave() {
        val journey = CliUserPath.resolve("debug.inference.export", emptyMap())
        assertEquals("debug.log.save", journey?.steps?.single()?.hitId)
        assertEquals("debug_settings", journey?.settingsPage)
    }

    @Test
    fun conventionSwitchDoesNotNeedSpecialWhen() {
        val journey = CliUserPath.resolve("settings.llm.web_search", mapOf("enabled" to "0"))
        assertEquals(CliHitKind.SWITCH, journey?.steps?.single()?.kind)
        assertEquals(false, journey?.steps?.single()?.toOn)
        assertEquals("deepseek", journey?.settingsPage)
    }

    @Test
    fun podcastSpeedOpensMenuThenOption() {
        val journey = CliUserPath.resolve("settings.podcast.speed", mapOf("speed" to "1.25"))
        assertEquals("settings.podcast.speed", journey?.steps?.first()?.hitId)
        assertEquals("settings.podcast.speed.option.1.25", journey?.steps?.last()?.hitId)
    }

    @Test
    fun playerSpeedIsTwoStepMenu() {
        val journey = CliUserPath.resolve("podcast.player.speed", mapOf("speed" to "1.0"))
        assertEquals(listOf("podcast.player.speed", "podcast.player.speed.option.1.0"), journey?.steps?.map { it.hitId })
    }

    @Test
    fun rssNameTypesByConvention() {
        val journey = CliUserPath.resolve("settings.rss.add.name", mapOf("name" to "科技"))
        assertEquals(CliHitKind.TYPE, journey?.steps?.single()?.kind)
        assertEquals("科技", journey?.steps?.single()?.text)
        assertEquals("rss", journey?.settingsPage)
    }

    @Test
    fun podcastGeneratePicksItemThenConfirms() {
        val journey = CliUserPath.resolve("podcast.generate", emptyMap())
        assertEquals(CliArriveKind.TAB_PODCAST, journey?.arrive)
        assertEquals(
            listOf("podcast.add", "panel.show.info_selection", "panel.info.item.", "panel.info.confirm"),
            journey?.steps?.map { it.hitId },
        )
        assertTrue(journey?.steps?.drop(1)?.all { it.waitForHit } == true)
    }

    @Test
    fun panelConfirmStaysOnOpenPanel() {
        val journey = CliUserPath.resolve("panel.tag.confirm", emptyMap())
        assertEquals(CliArriveKind.NONE, journey?.arrive)
        assertEquals("panel.tag.confirm", journey?.steps?.single()?.hitId)
    }

    @Test
    fun heapMergeHereStaysOnOpenCatalog() {
        val journey = CliUserPath.resolve("panel.heap.merge_here", mapOf("id" to "rocket"))
        assertEquals(CliArriveKind.NONE, journey?.arrive)
        assertEquals(listOf("panel.heap.merge_here.rocket"), journey?.steps?.map { it.hitId })
        assertEquals("panel.heap.merge_here.", journey?.steps?.single()?.coverageNeedle)
        assertEquals(true, journey?.steps?.single()?.waitForHit)
    }

    @Test
    fun debugHeapOpensMoreSettingsAndTapsScenario() {
        val journey = CliUserPath.resolve("debug.heap", mapOf("scenario" to "SURGE"))
        assertEquals(CliArriveKind.SETTINGS, journey?.arrive)
        assertEquals("debug_settings", journey?.settingsPage)
        assertEquals("debug.heap.SURGE", journey?.steps?.single()?.hitId)
        assertEquals("debug.heap.", journey?.steps?.single()?.coverageNeedle)
    }

    @Test
    fun panelInfoPickUsesLinkPrefix() {
        val journey = CliUserPath.resolve("panel.info.pick", mapOf("link" to "https://x"))
        assertEquals("panel.info.item.https://x", journey?.steps?.single()?.hitId)
        assertEquals("panel.info.item.", journey?.steps?.single()?.coverageNeedle)
    }

    @Test
    fun insightBatchIsExemptHostHook() {
        assertTrue("ai.home.insight.batch" in CliHitCoverage.exemptIds)
        assertEquals(null, CliUserPath.resolve("ai.home.insight.batch", emptyMap()))
    }

    @Test
    fun hiddenTagsUnhideLongPressesThenTapsMenu() {
        val journey = CliUserPath.resolve("panel.hidden_tags.unhide", mapOf("tag" to "科技"))
        assertEquals(CliArriveKind.SETTINGS, journey?.arrive)
        assertEquals("topic_classification", journey?.settingsPage)
        assertEquals(
            listOf(
                "settings.topic.more",
                "panel.show.hidden_tags",
                "panel.hidden_tags.item.科技",
                "panel.hidden_tags.unhide.科技",
            ),
            journey?.steps?.map { it.hitId },
        )
        assertEquals(CliHitKind.LONG_PRESS, journey?.steps?.get(2)?.kind)
    }

    @Test
    fun listTopHomeArrivesHomeAndTapsBackToTop() {
        val journey = CliUserPath.resolve("list.top.home", emptyMap())
        assertEquals(CliArriveKind.TAB_HOME, journey?.arrive)
        assertEquals("list.top.home", journey?.steps?.single()?.hitId)
        val search = CliUserPath.resolve("list.top.ai_search_result", emptyMap())
        assertEquals(CliArriveKind.TAB_HOME, search?.arrive)
        assertEquals("list.top.ai_search_result", search?.steps?.single()?.hitId)
        val cleanup = CliUserPath.resolve("list.top.data_cleanup", emptyMap())
        assertEquals(CliArriveKind.SETTINGS, cleanup?.arrive)
        assertEquals("data_cleanup", cleanup?.settingsPage)
        assertEquals("list.top.data_cleanup", cleanup?.steps?.single()?.hitId)
    }

    @Test
    fun hiddenTagsCloseTapsPanelClose() {
        val journey = CliUserPath.resolve("panel.hidden_tags.close", emptyMap())
        assertEquals("panel.hidden_tags.close", journey?.steps?.last()?.hitId)
        assertEquals(CliArriveKind.SETTINGS, journey?.arrive)
    }

    @Test
    fun newsL2BackTapsTheBackButtonWithoutSwitchingTabs() {
        val journey = CliUserPath.resolve("home.news_l2.back", emptyMap())
        assertEquals(CliArriveKind.NONE, journey?.arrive)
        assertEquals("home.news_l2.back", journey?.steps?.single()?.hitId)
        assertEquals(CliHitKind.TAP, journey?.steps?.single()?.kind)
    }

    @Test
    fun miniStopDoubleTapsTheBead() {
        val journey = CliUserPath.resolve("podcast.mini.stop", emptyMap())
        assertEquals(CliArriveKind.TAB_PODCAST, journey?.arrive)
        assertEquals("podcast.mini.toggle", journey?.steps?.single()?.hitId)
        assertEquals(CliHitKind.DOUBLE_TAP, journey?.steps?.single()?.kind)
    }
}
