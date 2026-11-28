package com.xmankevin.lightspot.data.article.autocache

import com.xmankevin.lightspot.data.article.ArticleContentEngine
import com.xmankevin.lightspot.data.image.ImageCacheCoordinator
import com.xmankevin.lightspot.data.llm.orchestration.AiInsightBatchScheduler
import com.xmankevin.lightspot.data.llm.engine.ResourcePressureState
import com.xmankevin.lightspot.data.prefs.ArticleAutoCacheSettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.image.ImageCacheRepository
internal object ArticleContentAutoCacheGraph {
    @Volatile
    var runtime: ArticleContentAutoCacheRuntime? = null

    fun require(): ArticleContentAutoCacheRuntime =
        checkNotNull(runtime) { "ArticleContentAutoCacheGraph 尚未装配" }
}

class ArticleContentAutoCacheRuntime(
    val appScope: CoroutineScope,
    val uiPerformanceProtected: StateFlow<Boolean>,
    val appForeground: StateFlow<Boolean>,
    val resourcePressureState: StateFlow<ResourcePressureState>,
    val articleAutoCacheSettingsDataStore: ArticleAutoCacheSettingsDataStore,
    val imageCacheCoordinator: ImageCacheCoordinator,
    val isArticleOpenForPreVectorization: () -> Boolean,
    val imageCacheRepository: ImageCacheRepository,
    private val feedRepositoryProvider: () -> FeedRepository,
    private val articleContentEngineProvider: () -> ArticleContentEngine,
    private val aiInsightBatchSchedulerProvider: () -> AiInsightBatchScheduler,
) {
    val feedRepository get() = feedRepositoryProvider()
    val articleContentEngine get() = articleContentEngineProvider()
    val aiInsightBatchScheduler get() = aiInsightBatchSchedulerProvider()
}
