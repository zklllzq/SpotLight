package com.xmankevin.lightspot.core.lifecycle

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.core.migration.MigrationRunResult
import com.xmankevin.lightspot.core.migration.VersionAwareMigrationEngine
import com.xmankevin.lightspot.core.startup.ColdStartFeedHost
import com.xmankevin.lightspot.core.startup.OnDeviceBackgroundQuietGate
import com.xmankevin.lightspot.core.startup.StartupGate
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightCentroidCoordinator
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot
import com.xmankevin.lightspot.data.llm.OnDeviceLlmEngine
import com.xmankevin.lightspot.data.llm.OnDeviceLlmManager
import com.xmankevin.lightspot.data.llm.residency.OnDeviceModelResidencyController
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.engine.HexagonDeviceSupportCoordinator
import com.xmankevin.lightspot.data.llm.engine.OpenClDeviceSupportCoordinator
import com.xmankevin.lightspot.data.llm.residency.V14717ResidencyDebugLog
import com.xmankevin.lightspot.data.llm.engine.MnnRuntimeBootstrap
import com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph
import com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate
import com.xmankevin.lightspot.data.llm.prevec.PreVecWorkBlockers
import com.xmankevin.lightspot.data.llm.engine.resetEngineAfterStuck
import com.xmankevin.lightspot.data.prefs.AnomalyDismissStore
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import com.xmankevin.lightspot.native.QnnLegacyLogCleanup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable

/**
 * 进程生命周期副作用的唯一所有者：冷启动预热 / 预载、idle 卸载、常驻延迟启动、
 * 引擎运维、迁移后续、预向量化门控订阅。
 *
 * AppContainer.init 只装配并按名调用这里的函数，禁止在 AppContainer 内出现带块体的 `launch*`。
 * [launchIo] / [launchDefault] 仅供 [com.xmankevin.lightspot.core.startup.deferred.LightSpotDeferredRuntime]
 * 与 [ColdStartFeedHost] 等同层宿主使用。
 */
class ProcessLifecycleCoordinator(
    private val scope: CoroutineScope,
) {
    /** 冷启动尽早把首屏 peek 拉热，禁止在首帧前读整表 JSON。 */
    fun warmupEarlyFeed(coldStartFeed: ColdStartFeedHost): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ProcessLifecycleCoordinator.warmupEarlyFeed") {
        scope.launch(Dispatchers.IO) {
            runCatchingCancellable {
                coldStartFeed.publishFirstScreenPeekIfAvailable()
                val peek = coldStartFeed.peekColdStartFeedBootstrap()
                Log.i(
                    TAG,
                    "early feed cache warmup: peek items=${peek?.items?.size ?: 0} " +
                        "sections=${peek?.sections != null}",
                )
            }.onFailure { e -> Log.e(TAG, "early feed cache warmup failed", e) }
        }
    }

    /**
     * 首页树首帧之后再读整表，避免与 Splash 底下首帧抢磁盘。
     * 同一条 IO：整表就绪 → 先清过期 → 立刻同步写 24 前缀。禁止另起 prune 与 persist 抢同一份快照。
     */
    fun loadFullFeedAfterHomeFirstFrame(coldStartFeed: ColdStartFeedHost): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ProcessLifecycleCoordinator.loadFullFeedAfterHomeFirstFrame") {
        if (com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.shouldLoadFullFeedCacheBeforeHomeFirstFrame()) {
            return
        }
        scope.launch(Dispatchers.IO) {
            runCatchingCancellable {
                val ready = coldStartFeed.awaitColdStartFeedReadyForHome()
                coldStartFeed.pruneFeedCacheAfterHomeReady()
                val persistReady = coldStartFeed.peekColdStartFeedBootstrap() ?: ready
                if (persistReady.inboxLayout != null) {
                    coldStartFeed.persistFirstScreenSnapshotNow(persistReady, requireFullFeed = true)
                }
                if (persistReady.items.isNotEmpty()) {
                    Log.i(TAG, "full feed after first frame: ${persistReady.items.size} items")
                }
            }.onFailure { e -> Log.e(TAG, "full feed after first frame failed", e) }
        }
    }

    fun preloadInboxSnapshot(
        store: InboxTriageDataStore,
        coldStartFeed: ColdStartFeedHost,
    ): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ProcessLifecycleCoordinator.preloadInboxSnapshot") {
        scope.launch(Dispatchers.IO) {
            runCatchingCancellable { store.preloadHomeDisplaySnapshot() }
                .onFailure { Log.w(TAG, "preload inbox triage snapshot failed", it) }
            if (com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy
                    .shouldPersistFirstScreenSnapshotDuringInboxPreload()
            ) {
                runCatching {
                    val ready = coldStartFeed.peekColdStartFeedBootstrap() ?: return@runCatching
                    if (ready.items.isNotEmpty() && ready.sections != null) {
                        coldStartFeed.persistFirstScreenSnapshot(ready)
                    }
                }.onFailure { Log.w(TAG, "persist first-screen inbox layout failed", it) }
            }
        }
    }

    fun preloadSelectedSourceFilter(store: com.xmankevin.lightspot.data.prefs.SelectedSourceFilterDataStore): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ProcessLifecycleCoordinator.preloadSelectedSourceFilter") {
        scope.launch(Dispatchers.IO) {
            runCatchingCancellable { store.preloadHomeFeedFilter() }
                .onFailure { Log.w(TAG, "preload home feed filter failed", it) }
        }
    }

    fun preloadAnomalyDismiss(store: AnomalyDismissStore): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ProcessLifecycleCoordinator.preloadAnomalyDismiss") {
        scope.launch(Dispatchers.IO) {
            runCatchingCancellable { store.preloadReadSignatures() }
                .onFailure { Log.w(TAG, "preload anomaly dismiss failed", it) }
        }
    }

    fun preloadSummaryCaches(store: FeedCacheDataStore): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ProcessLifecycleCoordinator.preloadSummaryCaches") {
        scope.launch(Dispatchers.IO) {
            runCatchingCancellable { store.preloadSummaryCaches() }
                .onFailure { Log.w(TAG, "preload summary caches failed", it) }
        }
    }

    /** 端侧前台任务数变化 → 同步预向量化车道展示。 */
    fun syncPreVecLanesOnForegroundCount(coordinator: InferenceTaskCoordinator): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ProcessLifecycleCoordinator.syncPreVecLanesOnForegroundCount") {
        scope.launch {
            coordinator.queueState
                .map { state ->
                    state.runningTasks.count {
                        !InferenceBackendLabels.isCloudLikeBackend(it.backend) && !it.isBackgroundBatch
                    }
                }
                .distinctUntilChanged()
                .collect { PreVecKeepAliveGraph.require().syncPreVectorizationLaneStatusesForCurrentUi() }
        }
    }

    fun refreshOpenClSupport(openCl: OpenClDeviceSupportCoordinator) {
        scope.launch(Dispatchers.IO) { runCatchingCancellable { openCl.refresh() } }
    }

    /** Hexagon 探测放在启动静默窗之后，全程在 IO，不占用冷启动首帧和滑动主线程。 */
    fun refreshHexagonAfterStartupQuiet(hexagon: HexagonDeviceSupportCoordinator) {
        Log.i(TAG, "hexagon probe scheduled quietMs=${OnDeviceBackgroundQuietGate.STARTUP_QUIET_MS}")
        scope.launch(Dispatchers.IO) {
            delay(OnDeviceBackgroundQuietGate.STARTUP_QUIET_MS)
            Log.i(TAG, "hexagon probe quiet elapsed")
            runCatchingCancellable { hexagon.refresh() }
                .onFailure { Log.e(TAG, "hexagon probe failed", it) }
        }
    }

    /** 关注名对照平均常驻后台更新。等启动就绪（数据升级已跑完、首页已接手）再开始，不和冷启动抢读。 */
    fun startReadingInsightCentroids(gate: StartupGate, centroids: ReadingInsightCentroidCoordinator) {
        launchIo {
            gate.awaitReady()
            centroids.run()
        }
    }

    fun refreshModelChoiceSnapshot(router: LlmTaskRouter) {
        scope.launch(Dispatchers.IO) {
            runCatchingCancellable {
                router.refreshModelChoiceSnapshot().forEach { cap ->
                    Log.i(TAG, "model choice snapshot ready: backfill capability=${cap.key}")
                    com.xmankevin.lightspot.data.llm.orchestration.ForegroundCapabilityLifecycle.onCapabilityReEnabled(cap)
                }
            }
        }
    }

    fun startResidencyAfterStartupQuiet(residency: OnDeviceModelResidencyController): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ProcessLifecycleCoordinator.startResidencyAfterStartupQuiet") {
        scope.launch {
            delay(OnDeviceBackgroundQuietGate.STARTUP_QUIET_MS)
            residency.start()
        }
    }

    /**
     * 方案 A：SUMMARY 用后延迟卸载；驻留生效时跳过。
     * 走 IO：避免 Main 上读 JNI/快照与 OpenCL load 争锁导致返回手势假死。
     */
    fun scheduleIdleUnload(
        slot: ModelSlot,
        summarySucceeded: Boolean,
        residency: OnDeviceModelResidencyController,
        taskQueue: OnDeviceTaskQueue,
        llmManager: OnDeviceLlmManager,
        engine: OnDeviceLlmEngine,
        coordinator: InferenceTaskCoordinator,
    ): Job = scope.launch(Dispatchers.IO) {
        val skipResidency = slot == ModelSlot.SUMMARY && residency.shouldSkipSummaryIdleUnload()
        val (loadedSnap, actualBackend) = MainLlmStatusSnapshot.snapshot()
        if (skipResidency) {
            Log.d(TAG, "idleUnloadScheduler: skip unload (model residency enabled)")
            V14717ResidencyDebugLog.emit(
                "idle_unload_tick",
                mapOf(
                    "action" to "skip",
                    "reason" to "cpu_residency_effective",
                    "slot" to slot.name,
                    "summarySucceeded" to summarySucceeded,
                    "loaded" to loadedSnap,
                    "actualBackend" to actualBackend,
                    "effective" to true,
                ),
            )
            coordinator.queueState.value.runningTasks
                .firstOrNull { !it.backend.contains("云端") }
                ?.let { task ->
                    coordinator.recordStage(
                        taskId = task.taskId,
                        stageId = "unload_skipped",
                        label = "驻留跳过卸载",
                        durationMs = 0L,
                        status = "skipped",
                        detail = "residency",
                    )
                }
            return@launch
        }
        val freeMb = Runtime.getRuntime().freeMemory() / (1024 * 1024)
        val delayMs = when {
            freeMb < 100 -> 30_000L
            freeMb < 200 -> 45_000L
            else -> 60_000L
        }
        V14717ResidencyDebugLog.emit(
            "idle_unload_tick",
            mapOf(
                "action" to "scheduled",
                "reason" to "allow_idle_unload",
                "slot" to slot.name,
                "summarySucceeded" to summarySucceeded,
                "delayMs" to delayMs,
                "loaded" to loadedSnap,
                "actualBackend" to actualBackend,
                "effective" to residency.isCpuResidencyEffective(),
            ),
        )
        delay(delayMs)
        if (taskQueue.pendingCount.get() > 0) {
            Log.d(TAG, "idleUnloadScheduler: skipping unload, pendingCount=${taskQueue.pendingCount.get()}")
            V14717ResidencyDebugLog.emit(
                "idle_unload_tick",
                mapOf(
                    "action" to "abort",
                    "reason" to "pending_tasks",
                    "pendingCount" to taskQueue.pendingCount.get(),
                ),
            )
            return@launch
        }
        val path = llmManager.getDeployedModelPath(slot)
        if (path != null && engine.currentModelPath() == path) {
            val unloadStart = System.currentTimeMillis()
            engine.unloadModel()
            val unloadMs = (System.currentTimeMillis() - unloadStart).coerceAtLeast(0L)
            V14717ResidencyDebugLog.emit(
                "idle_unload_tick",
                mapOf(
                    "action" to "unload",
                    "reason" to "idle_timeout",
                    "slot" to slot.name,
                    "unloadMs" to unloadMs,
                    "actualBackend" to actualBackend,
                ),
            )
            coordinator.queueState.value.runningTasks
                .firstOrNull { !it.backend.contains("云端") }
                ?.let { task ->
                    coordinator.recordStage(
                        taskId = task.taskId,
                        stageId = "unload",
                        label = "卸载",
                        durationMs = unloadMs.coerceAtLeast(1L),
                    )
                }
        } else {
            V14717ResidencyDebugLog.emit(
                "idle_unload_tick",
                mapOf(
                    "action" to "noop",
                    "reason" to "path_mismatch_or_already_unloaded",
                    "slot" to slot.name,
                    "loaded" to MainLlmStatusSnapshot.isLoaded(),
                ),
            )
        }
    }

    /** D1：应用从后台恢复时若检测到任务卡死，释放引擎以便后续任务干净加载。 */
    fun resetEngineAfterStuck(router: LlmTaskRouter): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ProcessLifecycleCoordinator.resetEngineAfterStuck") {
        scope.launch(Dispatchers.IO) {
            runCatchingCancellable { router.resetEngineAfterStuck() }
                .onFailure { Log.w(TAG, "resetEngineAfterStuck failed", it) }
        }
    }

    fun warmupRssSources(store: RssSourceDataStore) {
        scope.launch(Dispatchers.IO) { runCatchingCancellable { store.sources.first() } }
    }

    /** 清理旧 QNN 日志并初始化 MNN 运行时目录；不阻塞装配。 */
    fun bootstrapNativeRuntime(context: Context): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ProcessLifecycleCoordinator.bootstrapNativeRuntime") {
        scope.launch(Dispatchers.IO) {
            QnnLegacyLogCleanup.deleteStaleFiles(context)
            MnnRuntimeBootstrap.initIfNeeded(context.filesDir, context.applicationInfo.nativeLibraryDir)
        }
    }

    /** 端侧设置 → 预向量化 L1 门控。 */
    fun bindPreVecGatesToSettings(store: OnDeviceLlmDataStore): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ProcessLifecycleCoordinator.bindPreVecGatesToSettings") {
        scope.launch(Dispatchers.IO) {
            store.preVecForegroundAllowed.collect { allowed ->
                PreVecRunModeGate.setForegroundConcessionAllowed(allowed)
            }
        }
        scope.launch(Dispatchers.IO) {
            store.embeddingBackendMode.collect { mode ->
                PreVecWorkBlockers.cacheEmbeddingBackendMode(mode)
            }
        }
    }

    /** 迁移跑完（成功或无事可做）再启动冷启动 feed bootstrap。 */
    fun runMigrationThenBootstrapFeed(engine: VersionAwareMigrationEngine, coldStartFeed: ColdStartFeedHost): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ProcessLifecycleCoordinator.runMigrationThenBootstrapFeed") {
        scope.launch(Dispatchers.IO) {
            val result = runCatchingCancellable { engine.run() }.getOrNull() ?: return@launch
            if (result is MigrationRunResult.Succeeded || result is MigrationRunResult.NothingToDo) {
                coldStartFeed.ensureColdStartFeedBootstrapStarted()
            }
        }
    }

    fun emitAppResumed(flow: MutableSharedFlow<Unit>) {
        scope.launch { flow.emit(Unit) }
    }

    fun launchIo(block: suspend CoroutineScope.() -> Unit): Job {
        return scope.launch(Dispatchers.IO, block = block)
    }

    fun launchDefault(block: suspend CoroutineScope.() -> Unit): Job {
        return scope.launch(block = block)
    }

    companion object {
        private const val TAG = "AppContainer"
    }
}
