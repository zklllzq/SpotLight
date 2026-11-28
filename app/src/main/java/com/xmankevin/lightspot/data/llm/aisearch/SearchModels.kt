package com.xmankevin.lightspot.data.llm.aisearch

import com.xmankevin.lightspot.data.model.FeedItem

data class SearchState(

    val searchQuery: String = "",
    val searchResults: List<FeedItem> = emptyList(),
    val aiSearchResults: List<FeedItem> = emptyList(),
    /** 当前 [aiSearchResults] 对应的关键词；为空表示未执行过或已清空。用于在用户改关键词后展示「可重新使用 AI 搜索」提示。 */
    val aiSearchQuery: String? = null,
    val aiSearchLoading: Boolean = false,
    val aiSemanticSearchEnabled: Boolean = true,
    val isSearchMode: Boolean = false,
    val searchHistory: List<String> = emptyList(),
    /** 当前关键词的搜索结果已写回（含空结果），用于避免搜索进行中闪一下「未找到」空状态。 */
    val searchResultsSettled: Boolean = true,
    /** 当语义搜索无结果时用关键字兜底。组标题走 [aiSearchResultMode]，本旗标仅兼容旧调用。 */
    val aiSearchFallback: Boolean = false,
    val aiSearchResultMode: com.xmankevin.lightspot.data.llm.aisearch.AiSearchResultMode? = null,
    /** 当前 AI 搜索结果相关性较低（纯向量且 top-1 分数低），卡片副标题显示「该结果相关性较低」。 */
    val aiSearchLowRelevance: Boolean = false,
    /** 当语义搜索端侧 Embedding 加载/编码失败时为非 null；禁止 silent 关键词兜底。 */
    val aiSearchFailureMessage: String? = null,
)
