package com.xmankevin.lightspot.core.graph

import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.prefs.ConfigExportImportGraph
import com.xmankevin.lightspot.data.prefs.ConfigExportImportRuntime
import com.xmankevin.lightspot.data.prefs.ConfigImportAiStores
import com.xmankevin.lightspot.data.prefs.ConfigImportContentStores
import com.xmankevin.lightspot.data.prefs.ConfigImportPodcastStores

/*
 * 个人配置导入/导出（data/prefs）进程级 Graph 装配：
 * 店清单与进程 scope 只在这里收口一次，ViewModel Factory 只订 Graph.require()。
 */

internal fun bindConfigExportImportRuntime(container: AppContainer) {
    ConfigExportImportGraph.runtime = ConfigExportImportRuntime(
        appScope = container.appScope,
        content = ConfigImportContentStores(
            favoritesDataStore = container.favoritesDataStore,
            readLinksDataStore = container.readLinksDataStore,
            rssSourceDataStore = container.rssSourceDataStore,
            showOriginalDataStore = container.showOriginalDataStore,
            showOriginalTitleInListDataStore = container.showOriginalTitleInListDataStore,
            feedRepository = container.feedRepository,
            imageCacheDataStore = container.imageCacheDataStore,
            favoriteAutoSummaryDataStore = container.favoriteAutoSummaryDataStore,
            searchHistoryDataStore = container.searchHistoryDataStore,
            articleAutoCacheSettingsDataStore = container.articleAutoCacheSettingsDataStore,
            readLaterDataStore = container.readLaterDataStore,
            notInterestedDataStore = container.notInterestedDataStore,
            notInterestedFeedItemSnapshotStore = container.notInterestedFeedItemSnapshotStore,
            hdrDisplaySettingsDataStore = container.hdrDisplaySettingsDataStore,
        ),
        ai = ConfigImportAiStores(
            deepSeekDataStore = container.deepSeekDataStore,
            topicClassificationDataStore = container.topicClassificationDataStore,
            onDeviceLlmDataStore = container.onDeviceLlmDataStore,
            articleInsightDataStore = container.articleInsightDataStore,
            vectorStore = container.vectorStore,
            notInterestedVectorStore = container.notInterestedVectorStore,
            vectorizedLinksDataStore = container.vectorizedLinksDataStore,
            inboxTriageDataStore = container.inboxTriageDataStore,
            inferenceTaskHistoryDataStore = container.inferenceTaskHistoryDataStore,
            aiUserProfileDataStore = container.aiUserProfileDataStore,
            aiProfileSettingsDataStore = container.aiProfileSettingsDataStore,
        ),
        podcast = ConfigImportPodcastStores(
            podcastSettingsDataStore = container.podcastSettingsDataStore,
            volcEngineTtsDataStore = container.volcEngineTtsDataStore,
            podcastDataStore = container.podcastDataStore,
        ),
        usageDuration = UsageDurationGraph.requireRuntime(),
    )
}
