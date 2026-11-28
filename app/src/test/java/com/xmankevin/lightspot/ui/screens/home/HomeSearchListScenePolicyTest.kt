package com.xmankevin.lightspot.ui.screens.home

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.data.llm.aisearch.SearchHighlightQueryPolicy
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.unit.dp

class HomeSearchListScenePolicyTest {

    @Test
    fun enterSearch_atTopKeepsPlacement_scrolledSnapsInstant() {
        assertFalse(
            HomeSearchListScenePolicy.shouldInstantSnapFeedToTopOnSearchEnter(
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 0,
            ),
        )
        assertTrue(
            HomeSearchListScenePolicy.shouldInstantSnapFeedToTopOnSearchEnter(
                firstVisibleItemIndex = 3,
                firstVisibleItemScrollOffset = 0,
            ),
        )
        assertTrue(
            HomeSearchListScenePolicy.shouldInstantSnapFeedToTopOnSearchEnter(
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 80,
            ),
        )
    }

    @Test
    fun highlightFollowsTypedNeedle_notFrozenToLastResults() {
        val home = SourceGuard.read("ui/screens/HomeScreen.kt")
        val coordinator = SourceGuard.read("data/llm/aisearch/SearchCoordinator.kt")
        val highlight = SourceGuard.read("util/display/DisplayCopyHighlight.kt")
        assertTrue(home.hasCode("HomeSearchHighlightProvider(homeSearch.highlightQuery)"))
        assertFalse(
            "高亮不得钉在 searchResults remember 上",
            home.hasCode("val searchHighlightQuery = remember("),
        )
        assertTrue(coordinator.hasCode("SearchHighlightQueryPolicy.shouldPublishNeedle(_highlightQuery.value, typed)"))
        assertTrue(coordinator.hasCode("fun noteTypedQuery"))
        val searchFn = coordinator.substring(
            coordinator.indexOf("suspend fun search("),
            coordinator.indexOf("suspend fun runSemanticSearch"),
        )
        assertFalse(
            "打字进入不得先发空搜索场景",
            searchFn.hasCode("isSearchMode = trimmed.isNotBlank()"),
        )
        assertTrue(searchFn.hasCode("runKeywordSearch(keyword, forceWrite = !_search.value.isSearchMode)"))
        assertFalse(
            "withStyle 不得错位缩进",
            highlight.contains("                                withStyle"),
        )
        assertTrue(
            highlight.contains("                withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold)) {"),
        )
    }

    @Test
    fun searchFocus_followsImeWithoutResizingWindow() {
        val home = SourceGuard.read("ui/screens/HomeScreen.kt")
        val row = SourceGuard.read("ui/screens/HomeScreenSearchRow.kt")
        val lazy = SourceGuard.read("ui/screens/home/HomeFeedLazySection.kt")
        assertTrue(home.hasCode("HomeSearchImeInsetPolicy.shouldFollowImeBottomInset(searchFocused)"))
        assertTrue(home.hasCode("followImeBottomInset"))
        assertTrue(row.hasCode("HomeSearchImeWindowEffect(enabled = searchFocused)"))
        assertTrue(lazy.hasCode("WindowInsets.ime.only(WindowInsetsSides.Bottom)"))
        assertTrue(lazy.hasCode("HomeSearchImeInsetPolicy.chromeBottomWhileIme"))
        assertTrue(SourceGuard.read("ui/screens/home/HomeSearchImeWindowEffect.kt").hasCode("SOFT_INPUT_ADJUST_NOTHING"))
    }

    @Test
    fun blankField_doesNotSearchAndDoesNotExitSession() {
        assertFalse(HomeSearchListScenePolicy.shouldSearchOnFieldText(""))
        assertFalse(HomeSearchListScenePolicy.shouldSearchOnFieldText("   "))
        assertTrue(HomeSearchListScenePolicy.shouldSearchOnFieldText("芯片"))
        val row = SourceGuard.read("ui/screens/HomeScreenSearchRow.kt")
        val vm = SourceGuard.read("ui/screens/HomeSearchViewModel.kt")
        assertFalse("输入空白不得 clearSearch / 抢焦点", row.hasCode("homeSearch.clearSearch()"))
        assertTrue(row.hasCode("homeSearch.search(next.text)"))
        assertTrue(vm.hasCode("noteTypedQuery(keyword)"))
        assertTrue(vm.hasCode("HomeSearchListScenePolicy.shouldSearchOnFieldText(keyword)"))
        assertTrue(vm.hasCode("HomeSearchListScenePolicy.searchDebounceMs("))
        assertEquals(0L, HomeSearchListScenePolicy.searchDebounceMs(alreadySearchMode = false))
        assertEquals(
            HomeSearchListScenePolicy.DebounceWhileInSessionMs,
            HomeSearchListScenePolicy.searchDebounceMs(alreadySearchMode = true),
        )
        assertTrue(
            SearchHighlightQueryPolicy.shouldPublishNeedle(previous = "芯", typed = ""),
        )
        assertFalse(HomeSearchListScenePolicy.shouldSearchOnFieldText(""))
    }

    @Test
    fun homeScreen_consultsSchemeAAndKeepsSingleLazyColumn() {
        val home = SourceGuard.read("ui/screens/HomeScreen.kt")
        val lazy = SourceGuard.read("ui/screens/home/HomeFeedLazySection.kt")
        assertTrue(home.hasCode("HomeSearchListScenePolicy.shouldInstantSnapFeedToTopOnSearchEnter("))
        assertTrue(home.hasCode("enteringSearch"))
        assertTrue(home.hasCode("listState.requestScrollToItem(0)"))
        assertFalse(home.hasCode("val searchScrollKey"))
        assertFalse(home.hasCode("listIdentity = searchState.isSearchMode"))
        assertTrue(home.hasCode("summaryMotion.fadeInSpec"))
        assertTrue(home.hasCode("summaryMotion.fadeOutSpec"))
        assertTrue(home.hasCode("searchHighlightQuery"))
        assertTrue(home.hasCode("freezeToIdle = homeFeedShouldFreezeMotionToIdle("))
        assertTrue(home.hasCode("!homeFeedListAppearAnimationsReady && !searchState.isSearchMode"))
        assertFalse(
            "输入框 TextFieldValue 不得 by 订阅到 HomeScreen 整树",
            home.hasCode("var searchTextFieldValue by"),
        )
        assertTrue(lazy.hasCode("listIdentity: Any = Unit"))
        assertFalse(
            "资讯↔搜索不得再跟 isSearchMode 整表重建",
            lazy.hasText("搜索态与资讯态必须分开 identity"),
        )
    }

    @Test
    fun historyKeyword_hidesIme_andTypingEnterSharesRankedWrite() {
        val extras = SourceGuard.read("ui/screens/HomeScreenTopBarExtras.kt")
        val vm = SourceGuard.read("ui/screens/HomeSearchViewModel.kt")
        val coordinator = SourceGuard.read("data/llm/aisearch/SearchCoordinator.kt")
        assertTrue(extras.hasCode("focusManager.clearFocus()"))
        assertTrue(extras.hasCode("keyboardController?.hide()"))
        val applyFn = vm.substring(
            vm.indexOf("fun applySearchHistoryKeyword"),
            vm.indexOf("fun runSemanticSearch"),
        )
        assertTrue(applyFn.hasCode("deps.search.applySearchHistoryKeyword(keyword)"))
        assertTrue(coordinator.hasCode("suspend fun applySearchHistoryKeyword"))
        assertTrue(coordinator.hasCode("runKeywordSearch(keyword, forceWrite = true)"))
        val row = SourceGuard.read("ui/screens/HomeScreenSearchRow.kt")
        val onValueChange = row.substring(
            row.indexOf("onValueChange = { next ->"),
            row.indexOf("placeholder = \"搜索资讯"),
        )
        assertFalse("打字不得收键盘", onValueChange.hasCode("keyboardController?.hide()"))
        assertFalse("打字不得清焦点", onValueChange.hasCode("focusManager.clearFocus()"))
        assertFalse(
            HomeSearchListScenePolicy.shouldShowSearchHistoryChrome(
                searchFocused = false,
                isSearchMode = false,
            ),
        )
        assertTrue(
            HomeSearchListScenePolicy.shouldShowSearchHistoryChrome(
                searchFocused = true,
                isSearchMode = false,
            ),
        )
        assertTrue(
            HomeSearchListScenePolicy.shouldShowSearchHistoryChrome(
                searchFocused = false,
                isSearchMode = true,
            ),
        )
        assertTrue(
            HomeSearchListScenePolicy.shouldShowSearchHistoryChrome(
                searchFocused = false,
                isSearchMode = false,
                queryShown = true,
            ),
        )
        val button = SourceGuard.read("ui/unified/UnifiedButton.kt")
        assertTrue(button.hasCode("UnifiedCircleButtonIconCrossfadeMs"))
        assertTrue(button.hasCode("label = \"circleButtonIcon\""))
        assertFalse(row.hasCode("Crossfade("))
        assertFalse(row.hasCode("content = {"))
    }

    @Test
    fun scrolledSearchEnter_keepsUnifiedBackToTopAt380() {
        val home = SourceGuard.read("ui/screens/HomeScreen.kt")
        val backToTop = SourceGuard.read("ui/unified/UnifiedBackToTopScroll.kt")
        assertTrue(home.hasCode("HomeSearchListScenePolicy.shouldInstantSnapFeedToTopOnSearchEnter("))
        assertTrue(home.hasCode("listState.requestScrollToItem(0)"))
        assertFalse(home.hasCode("BackToTopScrollDurationMs"))
        assertTrue(backToTop.hasCode("BackToTopScrollDurationMs = 380"))
    }

    @Test
    fun searchFieldMorph_livesOnUnifiedCircleFieldMorph() {
        val row = SourceGuard.read("ui/screens/HomeScreenSearchRow.kt")
        val policy = SourceGuard.read("ui/screens/home/HomeSearchListScenePolicy.kt")
        assertTrue(row.hasCode("UnifiedCircleFieldMorph("))
        assertTrue(row.hasCode("UnifiedCircleButton("))
        assertTrue(row.hasCode("UnifiedSearchField("))
        assertFalse(row.hasCode("clipToBounds()"))
        assertFalse(row.hasCode("animateFloatAsState"))
        assertFalse(row.hasCode("graphicsLayer { clip = false }"))
        assertFalse(row.hasCode("homeSearchFieldRevealFrame"))
        assertFalse(policy.hasCode("HomeSearchFieldRevealDurationMs"))
        assertFalse(policy.hasCode("unifiedCircleFieldMorphFrame"))
    }

    @Test
    fun exitSearch_feedTopFollowsMeasuredBar_notTheExpandedEstimate() {
        assertEquals(
            48.dp,
            HomeSearchListScenePolicy.resolvedFeedTopBarHeight(measured = 48.dp, estimated = 104.dp),
        )
        assertEquals(
            104.dp,
            HomeSearchListScenePolicy.resolvedFeedTopBarHeight(measured = 0.dp, estimated = 104.dp),
        )
    }
}
