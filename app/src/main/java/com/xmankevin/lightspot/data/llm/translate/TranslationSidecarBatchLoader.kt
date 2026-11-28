package com.xmankevin.lightspot.data.llm.translate

import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * 首页可见条目译文的分片读取：按 link 分批读 [FeedRepository.getTranslationsForLinks]，
 * 每批前等 UI 性能保护窗 / 文章打开态清空，避免与转场和预向量化抢 IO。不持有全量内存缓存。
 */
internal class TranslationSidecarBatchLoader(
    private val feedRepo: FeedRepository,
    private val uiPerformanceProtected: StateFlow<Boolean>,
    private val isArticleOpenForPreVectorization: () -> Boolean,
) {
    private val loadBatchSize = 120
    private val uiProtectionRetryDelayMs = 500L

    private suspend fun waitUntilUiWindowClear() {
        while (
            uiPerformanceProtected.value ||
                isArticleOpenForPreVectorization()
        ) {
            withContext(Dispatchers.IO) { kotlinx.coroutines.delay(uiProtectionRetryDelayMs) }
        }
    }

    /** 非空 [links] 的译文分片；调用方负责合并进会话状态。 */
    suspend fun loadForLinks(links: List<String>): Map<String, TranslationCacheEntry> {
        waitUntilUiWindowClear()
        // B1 issue-1 选项 A：热路径只读当前可见 link 的译文分片，不再遍历全量。
        val trans = LinkedHashMap<String, TranslationCacheEntry>(links.size)
        links.asSequence().chunked(loadBatchSize).forEach { batch ->
            waitUntilUiWindowClear()
            val loaded = withContext(Dispatchers.IO) { feedRepo.getTranslationsForLinks(batch) }
            loaded.forEach { (link, entry) -> trans[link] = entry }
        }
        return trans
    }
}
