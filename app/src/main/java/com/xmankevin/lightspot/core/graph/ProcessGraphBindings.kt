package com.xmankevin.lightspot.core.graph

import com.xmankevin.lightspot.AppContainer

/**
 * 进程级 `XxxGraph` 装配清单：只在这里列 `bind*Runtime(container)`，[AppContainer.init] 不再逐行散写。
 * 各 `bind*Runtime` 按域放在本包 `LlmProcessGraph` / `InsightProcessGraph` / `ArticleProcessGraph` /
 * `PodcastProcessGraph` / `CleanupProcessGraph` / `FeedProcessGraph` / `ConfigProcessGraph`；data / util / service 不再认识 AppContainer。
 * 顺序有依赖（PreVec 依赖须先于 `createBoundPreVecScheduler`；[bindLateProcessGraphs] 须在
 * `aiProfileScheduler` 赋值之后，因为 ForegroundWorkResumeRuntime 会立即读它）。
 * 新增 Graph 时把 bind 加到对应阶段；缺装配由 `RuntimeBindWiringGuardTest` 直接判红。
 */
internal fun bindEarlyProcessGraphs(container: AppContainer) {
    bindUsageDurationRuntime(container)
    bindPreVecDependencies(container)
    bindForegroundCapabilityRuntime(container)
    bindFeedCacheCleanupRuntime(container)
    bindCacheCleanerRuntime(container)
    bindConfigExportImportRuntime(container)
    bindArticleContentAutoCacheRuntime(container)
    bindPreVecHistoryWriterRuntime(container)
    bindArticleWafUnlockRuntime(container)
    bindPodcastPlaybackRuntime(container)
    bindAiRunnerRuntime(container)
    bindInsightStoreRuntime(container)
    bindInferenceQueueBindingsRuntime(container)
    bindEmbeddingAccessRuntime(container)
    bindInferenceExecutionRuntime(container)
    bindProcessHooksRuntime(container)
    bindAiCapabilityRunModeCoordinator(container)
}

/** 依赖 PreVecKeepAliveGraph 已装配（`createBoundPreVecScheduler` 之后）。 */
internal fun bindSchedulerProcessGraphs(container: AppContainer) {
    bindAiProfileRuntime(container)
}

/** 依赖 `aiProfileScheduler` 已赋值。 */
internal fun bindLateProcessGraphs(container: AppContainer) {
    bindForegroundWorkResumeRuntime(container)
}
