package com.xmankevin.lightspot.data.article

import android.content.Context
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.CoroutineScope

internal object ArticleWafUnlockGraph {
    @Volatile
    var runtime: ArticleWafUnlockRuntime? = null

    fun require(): ArticleWafUnlockRuntime =
        checkNotNull(runtime) { "ArticleWafUnlockGraph 尚未装配" }
}

class ArticleWafUnlockRuntime(
    val appScope: CoroutineScope,
    val appContext: Context,
    private val articleContentEngineProvider: () -> ArticleContentEngine,
    private val feedRepositoryProvider: () -> FeedRepository,
) {
    val articleContentEngine get() = articleContentEngineProvider()
    val feedRepository get() = feedRepositoryProvider()
}
