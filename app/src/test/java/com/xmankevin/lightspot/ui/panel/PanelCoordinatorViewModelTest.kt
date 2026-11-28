package com.xmankevin.lightspot.ui.panel

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.NotInterestedFeedItemRecovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelCoordinatorViewModelTest {

    @Test
    fun refreshDerivedLists_appliesNotInterestedFilter() {
        val vm = PanelCoordinatorViewModel()
        val ok = sample("https://ok", "OK")
        val blocked = sample("https://blocked", "Blocked")
        vm.setFeedItems(listOf(ok, blocked))
        vm.setNotInterestedLinks(setOf("https://blocked"))
        assertEquals(listOf("https://ok"), vm.uiState.value.selectableFeedItems.map { it.link })
    }

    @Test
    fun insightScopeItems_usesCoordinatorFeedCache() {
        val vm = PanelCoordinatorViewModel()
        val a = sample("https://a", "A")
        vm.setFeedItems(listOf(a))
        assertEquals(listOf(a), vm.insightScopeItems(listOf("https://a")))
    }

    @Test
    fun refreshDerivedLists_excludesPlaceholderItems() {
        val vm = PanelCoordinatorViewModel()
        val stub = NotInterestedFeedItemRecovery.buildLinkOnlyFeedItem("https://stub")
        val ok = sample("https://ok", "OK")
        vm.setFeedItems(listOf(stub, ok))
        vm.setNotInterestedLinks(emptySet())
        assertEquals(1, vm.uiState.value.selectableFeedItems.size)
        assertTrue(vm.uiState.value.selectableFeedItems.single().link == "https://ok")
    }

    @Test
    fun setReadLinks_updatesUiState() {
        val vm = PanelCoordinatorViewModel()
        vm.setReadLinks(setOf("https://read"))
        assertEquals(setOf("https://read"), vm.uiState.value.readLinks)
    }

    private fun sample(link: String, title: String) = FeedItem(
        title = title,
        link = link,
        description = "d",
        pubDate = "Wed, 01 Apr 2026 10:00:00 +0800",
        source = "x",
    )
}
