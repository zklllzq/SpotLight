package com.xmankevin.lightspot.data.llm.aisearch

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchListScenePolicyTest {

    @Test
    fun queryOnlyChange_doesNotEmitListScene() {
        val results = listOf(sample("https://a"))
        val previous = SearchState(
            searchQuery = "华为",
            searchResults = results,
            isSearchMode = true,
        )
        val next = previous.copy(searchQuery = "华为手机")
        assertFalse(SearchListScenePolicy.shouldEmitListScene(previous, next))
        assertFalse(SearchListScenePolicy.shouldEmitListScene(previous, previous.copy(searchQuery = "华为 ")))
    }

    @Test
    fun modeOrResultChange_emitsListScene() {
        val a = sample("https://a")
        val idle = SearchState()
        val entered = idle.copy(searchQuery = "华为", isSearchMode = true, searchResults = listOf(a))
        assertTrue(SearchListScenePolicy.shouldEmitListScene(idle, entered))
        assertTrue(
            SearchListScenePolicy.shouldEmitListScene(
                entered,
                entered.copy(searchResults = listOf(a, sample("https://b"))),
            ),
        )
        assertTrue(
            SearchListScenePolicy.shouldEmitListScene(
                entered,
                entered.copy(isSearchMode = false, searchQuery = "", searchResults = emptyList()),
            ),
        )
    }

    private fun sample(link: String) = FeedItem(
        title = "t",
        link = link,
        description = "d",
        pubDate = "Mon, 01 Jan 2024 00:00:00 GMT",
        source = "s",
    )
}
