package com.xmankevin.lightspot.data.llm.aisearch

import com.xmankevin.lightspot.data.model.FeedItem

/**
 * 关键词搜索写回：仅当 link 序列变化时替换 [SearchState.searchResults]。
 * 同序列保留原列表实例，避免打字时卡片整表闪。
 */
object SearchResultWritePolicy {
    fun shouldReplaceResults(previous: List<FeedItem>, next: List<FeedItem>): Boolean {
        if (previous.size != next.size) return true
        for (i in previous.indices) {
            if (previous[i].link != next[i].link) return true
        }
        return false
    }
}
