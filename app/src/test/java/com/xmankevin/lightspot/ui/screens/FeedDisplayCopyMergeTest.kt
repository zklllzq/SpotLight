package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedDisplayCopyMergeTest {

    @Test
    fun merge_keepsExistingTitlesWhenPartialMapsArrive() {
        val current = DisplayCopyState(
            formattedTitles = mapOf("a" to "A", "b" to "B"),
            formattedDescSnippets = mapOf("a" to "da"),
        )
        val maps = FeedDisplayCopySidecarSync.DisplayMaps(
            formattedTitles = mapOf("c" to "C"),
            formattedDescSnippets = mapOf("c" to "dc"),
        )
        val merged = mergeDisplayCopyState(current, maps)
        assertEquals(mapOf("a" to "A", "b" to "B", "c" to "C"), merged.formattedTitles)
        assertEquals(mapOf("a" to "da", "c" to "dc"), merged.formattedDescSnippets)
    }

    @Test
    fun merge_overwritesSameLink() {
        val current = DisplayCopyState(formattedTitles = mapOf("a" to "旧"))
        val maps = FeedDisplayCopySidecarSync.DisplayMaps(
            formattedTitles = mapOf("a" to "新"),
            formattedDescSnippets = emptyMap(),
        )
        assertEquals("新", mergeDisplayCopyState(current, maps).formattedTitles["a"])
    }

    @Test
    fun buildInitialDisplayCopy_usesSeededTitles() {
        val state = buildInitialDisplayCopyForFeed(mapOf("a" to "标题"))
        assertEquals("标题", state.formattedTitles["a"])
    }

    @Test
    fun searchMode_putsAiResultsAheadOfKeywordHits() {
        val keywordOnly = sample("https://k", "关键词卡")
        val aiOnly = sample("https://ai", "语义卡")
        val both = sample("https://both", "重叠")
        val items = feedItemsForDisplayCopyRefresh(
            isSearchMode = true,
            searchQuery = "芯片",
            searchResults = listOf(keywordOnly, both),
            aiSearchResults = listOf(aiOnly, both),
            feedItems = listOf(sample("https://feed", "资讯流")),
        )
        assertEquals(listOf("https://ai", "https://both", "https://k"), items.map { it.link })
    }

    @Test
    fun browseMode_usesFeedItems() {
        val feed = sample("https://feed", "资讯流")
        val items = feedItemsForDisplayCopyRefresh(
            isSearchMode = false,
            searchQuery = "",
            searchResults = listOf(sample("https://k", "搜")),
            aiSearchResults = listOf(sample("https://ai", "语义")),
            feedItems = listOf(feed),
        )
        assertEquals(listOf("https://feed"), items.map { it.link })
    }

    @Test
    fun displayCopyRefresh_ignoresSearchQueryWhenLinksUnchanged() {
        val item = sample("https://a", "标题")
        val a = DisplayCopyRefreshInputs(
            itemLinks = listOf("https://a"),
            items = listOf(item),
            searchQuery = "芯",
            translations = emptyMap(),
            perItemShowOriginal = emptyMap(),
        )
        val b = a.copy(searchQuery = "芯片")
        assertEquals(true, displayCopyRefreshInputsEquivalent(a, b))
        val c = a.copy(itemLinks = listOf("https://b"), items = listOf(sample("https://b", "另一篇")))
        assertEquals(false, displayCopyRefreshInputsEquivalent(a, c))
        val boot = a.copy(completeReady = false)
        assertEquals(false, displayCopyRefreshInputsEquivalent(boot, a))
    }

    @Test
    fun extrasOutsideFirstScreen_skipsDatePrefixLinks() {
        val first = listOf(sample("https://a", "A"), sample("https://b", "B"))
        val extras = listOf(sample("https://b", "B"), sample("https://c", "C"))
        assertEquals(listOf("https://c"), extrasOutsideFirstScreen(first, extras).map { it.link })
    }

    private fun sample(link: String, title: String) = com.xmankevin.lightspot.data.model.FeedItem(
        title = title,
        link = link,
        description = "摘要",
        pubDate = "Mon, 01 Jan 2024 00:00:00 GMT",
        source = "测试",
    )
}
