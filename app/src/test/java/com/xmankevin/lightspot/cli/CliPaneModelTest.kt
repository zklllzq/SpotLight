package com.xmankevin.lightspot.cli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CliPaneModelTest {

    @Test
    fun railLeftoverKeepsHomeListOnTheLeft() {
        val layout = CliPaneModel.layout(
            route = "tab=0;sub=ai_capability_settings",
            hitLayer = "rail",
            viewportNames = setOf("news"),
            articleOpen = false,
        )
        assertEquals("news", layout.left)
        assertEquals("ai_capability_settings", layout.right)
        assertTrue(layout.leftover)
        assertTrue(CliPaneModel.homeListReady(layout))
        assertEquals(
            listOf("news"),
            CliPaneModel.searchSurfacesForArticle("https://example.com/a.htm", layout),
        )
    }

    @Test
    fun phoneHomeHasNoLeftover() {
        val layout = CliPaneModel.layout(
            route = "tab=0;sub=null",
            hitLayer = "bar",
            viewportNames = setOf("news"),
            articleOpen = false,
        )
        assertEquals("news", layout.left)
        assertFalse(layout.leftover)
    }

    @Test
    fun railHomeTopicHeapIsChildNotLeftover() {
        val layout = CliPaneModel.layout(
            route = "tab=0;sub=topic_heap",
            hitLayer = "rail",
            viewportNames = setOf("news", "topic_heap"),
            articleOpen = false,
        )
        assertEquals("news", layout.left)
        assertEquals("topic_heap", layout.right)
        assertFalse(layout.leftover)
        assertEquals(
            listOf("topic_heap", "news"),
            CliPaneModel.searchSurfacesForArticle("https://example.com/a.htm", layout),
        )
    }

    @Test
    fun inferPaneCoversPrefixesForFutureCommands() {
        assertEquals(CliPane.RIGHT, CliPaneModel.inferPane("home.inbox.triage"))
        assertEquals(CliPane.LEFT, CliPaneModel.inferPane("home.search"))
        assertEquals(CliPane.LEFT, CliPaneModel.inferPane("list.scroll.home"))
        assertEquals(CliPane.RIGHT, CliPaneModel.inferPane("settings.more.hdr"))
        assertEquals(CliPane.RIGHT, CliPaneModel.inferPane("list.scroll.read_later"))
        assertEquals(CliPane.OVERLAY, CliPaneModel.inferPane("dialog.dismiss"))
        assertEquals(CliPane.OVERLAY, CliPaneModel.inferPane("panel.dismiss"))
        assertEquals(CliPane.OVERLAY, CliPaneModel.inferPane("article.menu.favorite"))
        assertEquals(CliPane.WINDOW, CliPaneModel.inferPane("handbook"))
    }

    @Test
    fun catalogEntriesCarryInferredPane() {
        CliCatalog.entries.forEach { entry ->
            assertEquals(entry.id, CliPaneModel.inferPane(entry.id).name.lowercase(), entry.pane)
        }
        assertTrue(CliCatalog.get("dialog.dismiss") != null)
        assertTrue(CliCatalog.get("dialog.confirm") != null)
    }
}
