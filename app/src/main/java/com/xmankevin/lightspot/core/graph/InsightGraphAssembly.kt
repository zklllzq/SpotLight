package com.xmankevin.lightspot.core.graph

import android.util.Log
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.topic.TopicCoordinator
import kotlinx.coroutines.CoroutineExceptionHandler

/** 洞察域装配：主题分类动作唯一实例（进程级 scope）；由 [AppContainer.topicCoordinator] 的 lazy 委托调用。 */
internal fun assembleTopicCoordinator(container: AppContainer): TopicCoordinator =
    TopicCoordinator(
        container.appScope,
        CoroutineExceptionHandler { _, t -> Log.e("AppContainer", "TopicCoordinator", t) },
        container.favoritesDataStore,
        container.favoriteAutoSummaryDataStore,
        container.topicClassificationDataStore,
        container.feedRepository,
        container.llmTaskRouter,
        container.onDeviceTaskQueue,
        container.inferenceTaskCoordinator,
        container.aiRunners,
        container.deepSeekDataStore,
    )
