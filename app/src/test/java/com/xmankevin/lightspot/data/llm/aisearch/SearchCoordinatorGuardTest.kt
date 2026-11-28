package com.xmankevin.lightspot.data.llm.aisearch

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchCoordinatorGuardTest {

    @Test
    fun coordinator_hasNoAppContainerOrUiImport() {
        val text = readMain("data/llm/aisearch/SearchCoordinator.kt")
        assertTrue(text.hasCode("class SearchCoordinator("))
        assertTrue("SearchCoordinator 须自持 SearchState（Home 只订阅 state）", text.hasCode("val state: StateFlow<SearchState>"))
        assertFalse("禁止再从外部注入 MutableStateFlow<SearchState>", text.hasCode("_search: MutableStateFlow<SearchState>"))
        assertFalse(text.hasCode("AppContainer"))
        assertFalse(text.hasCode("import com.xmankevin.lightspot.ui."))
        assertFalse(text.hasCode("HomeUiState"))
        assertTrue("SearchCoordinator 同 link 序列不得整表写回", text.hasCode("SearchResultWritePolicy.shouldReplaceResults"))
        assertTrue("列表场景未变不得发 SearchState", text.hasCode("SearchListScenePolicy.shouldEmitListScene"))
        assertTrue("打字原文与列表场景分流", text.hasCode("fun noteTypedQuery"))
        assertTrue("高亮针单独 StateFlow，不经 SearchState 整树", text.hasCode("val highlightQuery: StateFlow<String>"))
        assertTrue(text.hasCode("SearchHighlightQueryPolicy.shouldPublishNeedle"))
        val searchFn = text.substring(
            text.indexOf("suspend fun search("),
            text.indexOf("suspend fun runSemanticSearch"),
        )
        assertFalse(
            "打字进入不得先发空搜索场景",
            searchFn.hasCode("isSearchMode = trimmed.isNotBlank()"),
        )
        assertTrue(
            "第一次进搜索须 forceWrite",
            searchFn.hasCode("runKeywordSearch(keyword, forceWrite = !_search.value.isSearchMode)"),
        )
        assertTrue(text.hasCode("suspend fun applySearchHistoryKeyword"))
        assertTrue(text.hasCode("runKeywordSearch(keyword, forceWrite = true)"))
        assertFalse(text.hasCode("fastFirstPaint"))
        assertFalse(text.hasCode("shouldSkipQuickPreviewOnEnter"))
        assertFalse(text.hasCode("shouldWriteQuickPreview"))
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
