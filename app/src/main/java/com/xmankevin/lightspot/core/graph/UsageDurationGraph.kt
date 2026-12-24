package com.xmankevin.lightspot.core.graph

import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph
import com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate
import com.xmankevin.lightspot.data.usage.AppUsageDurationRuntime
import com.xmankevin.lightspot.data.usage.AppUsageDurationSignals
import com.xmankevin.lightspot.data.usage.AppUsageDurationStore

internal object UsageDurationGraph {
    @Volatile
    var runtime: AppUsageDurationRuntime? = null

    fun requireRuntime(): AppUsageDurationRuntime =
        checkNotNull(runtime) { "UsageDurationGraph 尚未装配" }
}

internal fun bindUsageDurationRuntime(container: AppContainer) {
    val runtime = AppUsageDurationRuntime(
        scope = container.appScope,
        store = AppUsageDurationStore(container.appContext),
        readSignals = {
            val preVecRunning = runCatching {
                PreVecKeepAliveGraph.require().isPreVectorizationEncodeActive()
            }.getOrDefault(false)
            AppUsageDurationSignals(
                foreground = PreVecRunModeGate.appForeground.value,
                podcastAudible = container.podcastPlaybackStateStore.transport.value.isPlaying,
                inferenceRunning = container.inferenceTaskCoordinator.queueState.value.runningTasks.isNotEmpty(),
                preVecRunning = preVecRunning,
            )
        },
    )
    UsageDurationGraph.runtime = runtime
    runtime.start()
}
