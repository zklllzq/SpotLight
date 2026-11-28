package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.core.migration.VersionAwareMigrationEngine

import com.xmankevin.lightspot.data.llm.LlmTaskRouter
internal object ProcessHooksGraph {
    @Volatile
    var runtime: ProcessHooksRuntime? = null

    fun require(): ProcessHooksRuntime =
        checkNotNull(runtime) { "ProcessHooksGraph 尚未装配" }
}

class ProcessHooksRuntime(
    val requestArticleDetailSnapshotRebuild: (String) -> Unit,
    val isLlmTaskRouterInitialized: () -> Boolean,
    val isInferenceTaskCoordinatorInitialized: () -> Boolean,
    private val llmTaskRouterProvider: () -> LlmTaskRouter,
    private val migrationEngineProvider: () -> VersionAwareMigrationEngine,
) {
    val llmTaskRouter get() = llmTaskRouterProvider()
    val migrationEngine get() = migrationEngineProvider()
}
