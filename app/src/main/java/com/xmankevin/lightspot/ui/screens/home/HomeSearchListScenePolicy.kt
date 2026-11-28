package com.xmankevin.lightspot.ui.screens.home

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 首页资讯↔搜索列表场景。
 *
 * 进入搜索必须回顶（方案 A）：已在顶部则不滚，走完整 placement；
 * 已滚动则 [requestScrollToItem] instant 一次，禁止走 380ms 统一回顶。
 */
object HomeSearchListScenePolicy {
    const val DebounceWhileInSessionMs = 200L

    fun shouldInstantSnapFeedToTopOnSearchEnter(
        firstVisibleItemIndex: Int,
        firstVisibleItemScrollOffset: Int,
    ): Boolean = firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > 0

    /** 输入框仍有字才发检索；空白不得清会话/抢焦点（输入法组字会短暂空白）。 */
    fun shouldSearchOnFieldText(text: String): Boolean = text.isNotBlank()

    /** 第一次进搜索不得再等防抖，否则匹配晚到、位移动画窗口已经没了。 */
    fun searchDebounceMs(alreadySearchMode: Boolean): Long =
        if (alreadySearchMode) DebounceWhileInSessionMs else 0L

    fun shouldShowSearchHistoryChrome(
        searchFocused: Boolean,
        isSearchMode: Boolean,
        queryShown: Boolean = false,
    ): Boolean = searchFocused || isSearchMode || queryShown

    fun shouldShowHomeSearchSecondRow(
        searchFocused: Boolean,
        isSearchMode: Boolean,
        hasHistory: Boolean,
        queryShown: Boolean = false,
    ): Boolean {
        val inSearchChrome = shouldShowSearchHistoryChrome(searchFocused, isSearchMode, queryShown)
        val showFilter = !inSearchChrome
        val showHistory = hasHistory && inSearchChrome
        return showFilter || showHistory
    }

    /**
     * 列表顶距跟顶栏实测高度走。
     * 退出搜索时估算高度会立刻变成「筛选行已展开」，若和实测取较大值，摘要卡、分页符和列表会先跳到位，筛选行还在长出来。
     */
    fun resolvedFeedTopBarHeight(measured: Dp, estimated: Dp): Dp =
        if (measured > 0.dp) measured else estimated
}
