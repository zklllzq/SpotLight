package com.xmankevin.lightspot.data.remote.websearch

import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore

/**
 * 联网搜索只走 DeepSeek Search。密钥走 [DeepSeekDataStore.getEffectiveApiKey]。
 * 调用结束后由 [DeepSeekWebSearchEngine] 更新现有余额缓存。
 */
object WebSearchProviderFactory {
    fun getProvider(deepSeekDataStore: DeepSeekDataStore): WebSearchProvider {
        return object : WebSearchProvider {
            override suspend fun search(query: String, count: Int): Result<List<WebSearchResult>> {
                return DeepSeekWebSearchEngine.search(query, deepSeekDataStore, count)
            }
        }
    }
}
