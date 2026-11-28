package com.xmankevin.lightspot.core.graph

import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.core.migration.LightSpotMigrationFactory
import com.xmankevin.lightspot.core.migration.LightSpotV14903MigrationStores
import com.xmankevin.lightspot.core.migration.MigrationBootstrapResult
import com.xmankevin.lightspot.core.migration.MigrationBootstrapSource
import com.xmankevin.lightspot.core.migration.VersionAwareMigrationEngine

/** 迁移域装配：用 [AppContainer] 已就绪的各 DataStore 与引导结果创建版本感知迁移引擎；须在 `init` 尾部各 store 赋值之后调用。 */
internal fun assembleMigrationEngine(container: AppContainer): VersionAwareMigrationEngine =
    LightSpotMigrationFactory.createEngine(
        context = container.appContext,
        v14903Stores = LightSpotV14903MigrationStores(
            podcastDataStore = container.podcastDataStore,
            podcastPlaybackPositionStore = container.podcastPlaybackPositionStore,
            onDeviceLlmDataStore = container.onDeviceLlmDataStore,
            articleInsightDataStore = container.articleInsightDataStore,
            inferenceTaskHistoryDataStore = container.inferenceTaskHistoryDataStore,
        ),
        bootstrapFailed = { container.lastBootstrapResult is MigrationBootstrapResult.PersistFailed },
        originVersion = {
            (container.lastBootstrapResult as? MigrationBootstrapResult.Success)?.record?.originVersion ?: 0
        },
        bootstrapSource = {
            (container.lastBootstrapResult as? MigrationBootstrapResult.Success)?.record?.bootstrapSource
                ?: MigrationBootstrapSource.LEGACY_BASELINE_14807
        },
    )
