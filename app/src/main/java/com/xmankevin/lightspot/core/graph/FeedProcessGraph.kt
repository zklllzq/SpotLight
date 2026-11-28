package com.xmankevin.lightspot.core.graph

import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.source.FeedRepositoryRuntime

/*
 * Feed 域（data/source）进程级 Graph 装配：Feed 仓库运行时。
 */

internal fun bindFeedRepositoryRuntime(container: AppContainer): FeedRepositoryRuntime =
    FeedRepositoryRuntime(
        notInterestedDataStore = container.notInterestedDataStore,
        articleInsightDataStore = container.articleInsightDataStore,
        favoriteAutoSummaryDataStore = container.favoriteAutoSummaryDataStore,
        inferenceTaskHistoryDataStore = container.inferenceTaskHistoryDataStore,
        podcastDataStore = container.podcastDataStore,
        appContext = container.appContext,
        notInterestedFeedItemSnapshotStore = container.notInterestedFeedItemSnapshotStore,
        articleContentEngineProvider = { container.articleContentEngine },
    )
