package com.xmankevin.lightspot.data.llm.aisearch

/**
 * 搜索列表场景是否变化。输入框原文不算列表场景：上屏由 Screen 本地 TextFieldValue 负责。
 */
object SearchListScenePolicy {
    fun shouldEmitListScene(previous: SearchState, next: SearchState): Boolean {
        if (previous.isSearchMode != next.isSearchMode) return true
        if (previous.aiSearchLoading != next.aiSearchLoading) return true
        if (previous.searchResultsSettled != next.searchResultsSettled) return true
        if (previous.aiSemanticSearchEnabled != next.aiSemanticSearchEnabled) return true
        if (previous.aiSearchFallback != next.aiSearchFallback) return true
        if (previous.aiSearchResultMode != next.aiSearchResultMode) return true
        if (previous.aiSearchLowRelevance != next.aiSearchLowRelevance) return true
        if (previous.aiSearchFailureMessage != next.aiSearchFailureMessage) return true
        if (previous.aiSearchQuery != next.aiSearchQuery) return true
        if (previous.searchHistory != next.searchHistory) return true
        if (SearchResultWritePolicy.shouldReplaceResults(previous.searchResults, next.searchResults)) {
            return true
        }
        if (SearchResultWritePolicy.shouldReplaceResults(previous.aiSearchResults, next.aiSearchResults)) {
            return true
        }
        return false
    }
}
