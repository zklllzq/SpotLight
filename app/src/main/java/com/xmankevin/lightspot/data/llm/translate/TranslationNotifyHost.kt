package com.xmankevin.lightspot.data.llm.translate

import com.xmankevin.lightspot.core.lifecycle.ProcessLifecycleCoordinator
import kotlinx.coroutines.flow.MutableSharedFlow

/** 列表刷新 / 缓存清空 / 低内存翻译回落通知。从进程装配层抽出。 */
class TranslationNotifyHost(
    private val processLifecycle: ProcessLifecycleCoordinator,
) {
    @Volatile
    private var translationLowMemoryFallback: Boolean = false

    fun setTranslationLowMemoryFallback() {
        translationLowMemoryFallback = true
    }

    fun consumeTranslationLowMemoryFallback(): Boolean =
        translationLowMemoryFallback.also { translationLowMemoryFallback = false }

    val translationCompletedForListRefresh = MutableSharedFlow<Unit>(replay = 0)

    fun notifyTranslationCompletedForListRefresh() {
        processLifecycle.launchDefault { translationCompletedForListRefresh.emit(Unit) }
    }

    val translationCacheClearedEvents = MutableSharedFlow<Unit>(replay = 0, extraBufferCapacity = 1)

    suspend fun notifyTranslationCacheCleared() {
        translationCacheClearedEvents.emit(Unit)
    }
}
