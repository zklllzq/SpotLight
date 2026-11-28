package com.xmankevin.lightspot.core.graph

import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.podcast.generation.PodcastServiceRuntime
import com.xmankevin.lightspot.data.podcast.generation.PodcastServiceStores
import com.xmankevin.lightspot.service.PodcastPlaybackGraph
import com.xmankevin.lightspot.service.PodcastPlaybackRuntime

/*
 * 播客域（data/podcast + service）进程级 Graph 装配：播客生成 / 播放服务。
 */

internal fun bindPodcastServiceRuntime(container: AppContainer): PodcastServiceRuntime =
    PodcastServiceRuntime(
        stores = PodcastServiceStores(
            podcastDataStore = container.podcastDataStore,
            podcastSettingsDataStore = container.podcastSettingsDataStore,
            volcEngineTtsDataStore = container.volcEngineTtsDataStore,
            onDeviceLlmDataStore = container.onDeviceLlmDataStore,
            deepSeekDataStore = container.deepSeekDataStore,
            inboxTriageDataStore = container.inboxTriageDataStore,
            favoriteAutoSummaryDataStore = container.favoriteAutoSummaryDataStore,
            articleInsightDataStore = container.articleInsightDataStore,
            vectorStore = container.vectorStore,
        ),
        inferenceTaskCoordinator = container.inferenceTaskCoordinator,
        onDeviceEmbedding = container.onDeviceEmbedding,
        llmTaskRouterProvider = { container.llmTaskRouter },
        aiRunnersProvider = { container.aiRunners },
        onDeviceTaskQueueProvider = { container.onDeviceTaskQueue },
        feedRepositoryProvider = { container.feedRepository },
        articleContentEngineProvider = { container.articleContentEngine },
        requestArticleDetailSnapshotRebuild = { container.requestArticleDetailSnapshotRebuild(it) },
        onArticlePodcastSaved = { link, title, source ->
            com.xmankevin.lightspot.data.insight.triage.SkipToNowPolicy.apply(
                inbox = container.inboxTriageDataStore,
                writer = container.aiProfileReadingFactsWriter,
                link = link,
                title = title,
                source = source,
            )
        },
    )

internal fun bindPodcastPlaybackRuntime(container: AppContainer) {
    PodcastPlaybackGraph.runtime = PodcastPlaybackRuntime(
        podcastPlaybackStateStore = container.podcastPlaybackStateStore,
        podcastPlaybackCommandHub = container.podcastPlaybackCommandHub,
        podcastPlaybackCommandIds = container.podcastPlaybackCommandIds,
        startupGate = container.startupGate,
        podcastSettingsDataStore = container.podcastSettingsDataStore,
        podcastPlaybackPositionStore = container.podcastPlaybackPositionStore,
        podcastMediaItemFactory = container.podcastMediaItemFactory,
        podcastDataStore = container.podcastDataStore,
        podcastPlaybackController = container.podcastPlaybackController,
        appScope = container.appScope,
    )
}
