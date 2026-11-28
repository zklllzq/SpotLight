package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.buildFeedVisibleRefreshSignature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSectionsDateMapTest {

    @Test
    fun `首页分组输入快照应只保留分组所需字段`() {
        val feed = feed("a", "2026-03-21 12:00:00")
        val search = SearchState(
            isSearchMode = true,
            searchQuery = "芯片",
            searchResults = listOf(feed),
            aiSearchResults = listOf(feed),
            aiSearchFallback = true,
            aiSearchLoading = true
        )
        val state = FeedState(
            items = listOf(feed),
            readLinks = setOf("r"),
            favoriteLinks = setOf("f"),
            selectedSources = setOf("src"),
            selectedDateLabels = setOf("今天"),
            selectedFilterModes = setOf(FilterMode.UNREAD)
        )

        val inputs = HomeSectionInputs.from(search, state)

        assertEquals(true, inputs.isSearchMode)
        assertEquals("芯片", inputs.searchQuery)
        assertEquals(true, inputs.aiSearchFallback)
        assertEquals(listOf(feed), inputs.searchResults)
        assertEquals(listOf(feed), inputs.aiSearchResults)
        assertEquals(listOf(feed), inputs.feedItems)
        assertEquals(setOf("r"), inputs.readLinks)
        assertEquals(setOf("f"), inputs.favoriteLinks)
        assertEquals(setOf("src"), inputs.selectedSources)
        assertEquals(setOf("今天"), inputs.selectedDateLabels)
        assertEquals(setOf(FilterMode.UNREAD), inputs.selectedFilterModes)
    }

    @Test
    fun `构建日期映射应为每条资讯提供时间戳`() {
        val items = listOf(
            feed("a", "2026-03-21 12:00:00"),
            feed("b", "2026-03-20 12:00:00"),
            feed("c", "bad-date")
        )

        val map = buildPubDateEpochMap(items)

        assertEquals(3, map.size)
        assertTrue((map["a"] ?: 0L) > 0L)
        assertTrue((map["b"] ?: 0L) > 0L)
        assertEquals(0L, map["c"] ?: -1L)
    }

    @Test
    fun `冷启动分组只应在无筛选且可见签名未变时复用`() {
        val item = feed("a", "2026-03-21 12:00:00")
        val base = HomeSectionInputs.from(SearchState(), FeedState(items = listOf(item)))
        val seedSig = buildFeedVisibleRefreshSignature(listOf(item))

        assertEquals(true, canReuseColdStartSectionsSeed(base, seedItemCount = 1, seedItemsSignature = seedSig))
        assertEquals(
            false,
            canReuseColdStartSectionsSeed(
                base.copy(selectedSources = setOf("src")),
                seedItemCount = 1,
                seedItemsSignature = seedSig,
            ),
        )
        assertEquals(
            false,
            canReuseColdStartSectionsSeed(
                base.copy(selectedDateLabels = setOf("今天")),
                seedItemCount = 1,
                seedItemsSignature = seedSig,
            ),
        )
        assertEquals(
            false,
            canReuseColdStartSectionsSeed(
                base.copy(selectedFilterModes = setOf(FilterMode.UNREAD)),
                seedItemCount = 1,
                seedItemsSignature = seedSig,
            ),
        )
        assertEquals(false, canReuseColdStartSectionsSeed(base, seedItemCount = 2, seedItemsSignature = seedSig))
        // 同条数但标题变了：必须重算，禁止列表不刷新
        val renamed = item.copy(title = "changed-title")
        assertEquals(
            false,
            canReuseColdStartSectionsSeed(
                base.copy(feedItems = listOf(renamed)),
                seedItemCount = 1,
                seedItemsSignature = seedSig,
            ),
        )
    }

    @Test
    fun `首页筛选激活态应覆盖来源日期和状态多选`() {
        val item = feed("a", "2026-03-21 12:00:00")
        val base = HomeSectionInputs.from(SearchState(), FeedState(items = listOf(item)))

        assertEquals(false, hasActiveHomeFeedFilter(base))
        assertEquals(false, hasActiveHomeFeedFilter(base.copy(selectedFilterModes = setOf(FilterMode.ALL))))
        assertEquals(true, hasActiveHomeFeedFilter(base.copy(selectedSources = setOf("src"))))
        assertEquals(true, hasActiveHomeFeedFilter(base.copy(selectedDateLabels = setOf("今天"))))
        assertEquals(true, hasActiveHomeFeedFilter(base.copy(selectedFilterModes = setOf(FilterMode.UNREAD))))
        assertEquals(true, hasActiveHomeFeedFilter(base.copy(filterMode = FilterMode.FAVORITES)))
        assertEquals(true, hasActiveHomeFeedFilter(base.copy(selectedFilterModes = setOf(FilterMode.ALL, FilterMode.UNREAD))))
    }

    @Test
    fun `来源筛选结果不应写入首页全量分组缓存`() {
        val item = feed("a", "2026-03-21 12:00:00")
        val base = HomeSectionInputs.from(SearchState(), FeedState(items = listOf(item)))

        assertEquals(true, shouldUpdateHomeSectionsCache(base))
        assertEquals(false, shouldUpdateHomeSectionsCache(base.copy(selectedSources = setOf("爱范儿"))))
        assertEquals(true, shouldUpdateHomeSectionsCache(base.copy(selectedSources = emptySet())))
    }

    @Test
    fun `状态筛选同时含 ALL 和具体状态时应忽略 ALL`() {
        val unread = feed("unread", "2026-03-21 12:00:00")
        val read = feed("read", "2026-03-21 11:00:00")
        val inputs = HomeSectionInputs.from(
            SearchState(),
            FeedState(
                items = listOf(unread, read),
                readLinks = setOf("read"),
                selectedFilterModes = setOf(FilterMode.ALL, FilterMode.UNREAD),
            ),
        )

        assertEquals(setOf(FilterMode.UNREAD), normalizedHomeFilterModes(inputs.selectedFilterModes, inputs.filterMode))
        assertEquals(
            false,
            canReuseColdStartSectionsSeed(
                inputs,
                seedItemCount = 2,
                seedItemsSignature = buildFeedVisibleRefreshSignature(listOf(unread, read)),
            ),
        )
        val sections = computeHomeFeedSections(inputs).first
        val links = sections.flatMap { it.second }.map { it.link }
        assertEquals(listOf("unread"), links)
    }

    @Test
    fun `全部状态菜单四项不得带 leadingIcon`() {
        val src = locateHomeScreenFeed().readCode()
        val block = src.substringAfter("HomeFilterModeItems.forEach { (mode, pair) ->")
            .substringBefore("            },")
        assertTrue(block.hasCode("UnifiedMenuItem("))
        assertTrue("状态菜单选项不得再挂未读/已读/全部/收藏 leadingIcon", !block.hasCode("leadingIcon"))
    }

    @Test
    fun `AI 搜索组标签走四档互斥且禁止旧字面量相等`() {
        val src = locateHomeScreen().readCode()
        assertTrue(src.hasCode("isAiSearchSectionLabel"))
        assertTrue(!src.hasCode("label == \"AI 搜索结果\""))
        val keyword = computeHomeFeedSections(
            HomeSectionInputs.from(
                SearchState(
                    isSearchMode = true,
                    searchQuery = "芯片",
                    searchResults = listOf(feed("a", "2026-03-21 12:00:00")),
                    aiSearchResults = listOf(feed("a", "2026-03-21 12:00:00")),
                    aiSearchFallback = true,
                    aiSearchResultMode = com.xmankevin.lightspot.data.llm.aisearch.AiSearchResultMode.KEYWORD,
                ),
                FeedState(items = listOf(feed("a", "2026-03-21 12:00:00"))),
            ),
        ).first.map { it.first }
        assertTrue(keyword.contains("关键词匹配搜索结果"))
        val enhanced = computeHomeFeedSections(
            HomeSectionInputs.from(
                SearchState(
                    isSearchMode = true,
                    searchQuery = "芯片",
                    aiSearchResults = listOf(feed("a", "2026-03-21 12:00:00")),
                    aiSearchResultMode = com.xmankevin.lightspot.data.llm.aisearch.AiSearchResultMode.ON_DEVICE_ENHANCED,
                ),
                FeedState(),
            ),
        ).first.map { it.first }
        assertTrue(enhanced.contains("端侧增强语义搜索结果"))
    }

    private fun locateHomeScreen(): java.io.File = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreen.kt"),
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreen.kt"),
        java.io.File("../app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreen.kt"),
    ).firstOrNull { it.isFile } ?: error("找不到 HomeScreen.kt")

    private fun locateHomeScreenFeed(): java.io.File = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreenFeed.kt"),
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreenFeed.kt"),
        java.io.File("../app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreenFeed.kt"),
    ).firstOrNull { it.isFile } ?: error("找不到 HomeScreenFeed.kt")

    private fun feed(link: String, pubDate: String): FeedItem = FeedItem(
        title = link,
        link = link,
        description = "",
        pubDate = pubDate,
        source = "src"
    )
}
