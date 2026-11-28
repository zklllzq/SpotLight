package com.xmankevin.lightspot.data.remote.websearch

/**
 * 联网搜索统一接口。实现为 DeepSeek Search。
 * 余额由 [DeepSeekWebSearchEngine] 写回已有的 DeepSeek 余额缓存。
 */
interface WebSearchProvider {
    suspend fun search(query: String, count: Int = 8): Result<List<WebSearchResult>>
}
