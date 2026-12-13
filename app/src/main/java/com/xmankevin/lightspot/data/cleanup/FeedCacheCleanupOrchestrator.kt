package com.xmankevin.lightspot.data.cleanup

import android.content.Context
import android.util.Log
import coil3.SingletonImageLoader
import com.xmankevin.lightspot.data.article.pdf.ArticlePdfDocumentStore
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val rt: FeedCacheCleanupRuntime get() = FeedCacheCleanupGraph.require()

/** 先取消在途，再清资讯关联数据；不清 RSS 源。进度回调给 UI，不直接弹窗。 */
object FeedCacheCleanupOrchestrator {
    private const val TAG = "FeedCacheCleanup"

    suspend fun cancelThenClear(
        appContext: Context,
        onProgress: (label: String, fraction: Float) -> Unit = { _, _ -> },
    ) = withContext(Dispatchers.IO) {
        suspend fun step(label: String, fraction: Float, block: suspend () -> Unit) {
            onProgress(label, fraction)
            try {
                block()
            } catch (error: Throwable) {
                Log.e(TAG, "step failed: $label", error)
                throw error
            }
        }

        onProgress("停止进行中的任务", 0.05f)
        runCatching { rt.requestCancelAiInsightBatchFromCleanup() }
            .onFailure { Log.w(TAG, "cancel insight failed", it) }
        if (rt.isPreVecSchedulerInitialized()) {
            runCatching { rt.preVecScheduler.cancelActiveBatch() }
                .onFailure { Log.w(TAG, "cancel prevec failed", it) }
        }

        val items = runCatching { rt.stores.feedRepository.getCachedOnly() }.getOrDefault(emptyList())
        val links = items.map { it.link }.toSet()
        Log.i(TAG, "clear start links=${links.size}")

        step("清理正文与侧缓存", 0.15f) {
            rt.stores.feedRepository.purgeArticleSideCaches(links)
            rt.stores.feedRepository.clearAllFeedDisplayCopySidecars()
            rt.stores.feedRepository.clearAllTranslationCache()
            ArticlePdfDocumentStore.deleteAll(appContext)
        }
        step("清空资讯列表", 0.30f) {
            rt.stores.feedRepository.saveItemsEmptyForCleanup()
            rt.stores.feedRepository.setLastRefreshCompletedAt(0L)
            rt.stores.feedRepository.setPendingManualRefreshAfterCleanup(true)
            rt.clearFeedCacheWarmupAfterCleanup()
        }
        step("清空收藏与已读", 0.45f) {
            rt.stores.favoritesDataStore.setFavoriteLinks(emptySet())
            rt.stores.favoriteAutoSummaryDataStore.setAll(emptyMap())
            rt.stores.readLinksDataStore.replaceAllFromImport(emptyMap())
        }
        step("清空分流与稍后读", 0.60f) {
            rt.stores.inboxTriageDataStore.clearAll()
            rt.stores.readLaterDataStore.clearAll()
        }
        step("清空习惯与不感兴趣", 0.72f) {
            rt.stores.aiUserProfileDataStore.clearAll()
            rt.stores.notInterestedDataStore.replaceAllForImport(emptyMap())
            rt.stores.articleInsightDataStore.clearAll()
        }
        step("清空向量与图片缓存", 0.88f) {
            if (rt.stores.vectorStore.isAvailable()) rt.stores.vectorStore.clear()
            rt.stores.vectorizedLinksDataStore.clearAll()
            NotInterestedVectorRepository.clearAllVectors()
            val loader = SingletonImageLoader.get(appContext)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
            rt.stores.imageCacheRepository.clear()
        }
        if (HomeFeedFilterResetPolicy.shouldResetFilters(cleanupSucceeded = true)) {
            step("复位资讯筛选", 0.96f) {
                resetHomeFeedFiltersAfterSuccessfulCleanup()
            }
        }
        onProgress("清理完成", 1f)
        Log.i(TAG, "clear done")
    }
}

internal suspend fun resetHomeFeedFiltersAfterSuccessfulCleanup() {
    rt.stores.selectedSourceFilterDataStore.clearSelectedSources()
    rt.markHomeFeedFiltersResetAfterCleanup()
}
