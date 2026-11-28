package com.xmankevin.lightspot.ui.business.feed

import android.content.Context
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarStore

internal object FeedCoverDependencies {
    suspend fun warmFeedCoverCoilFromRepository(appContext: Context, url: String, sizePx: Int): Boolean =
        AppContainer.imageCacheCoordinator.warmFeedCoverCoilFromRepository(appContext, url, sizePx)

    /** 首页首帧（reportFullyDrawn）之后才放行；冷启动期间列表前方预热不得抢 IO / 解码。 */
    suspend fun awaitHomeReady() = AppContainer.startupGate.awaitReady()

    fun feedDisplayCopySidecarStore(): FeedDisplayCopySidecarStore =
        AppContainer.feedRepository.feedDisplayCopySidecarStore()
}
