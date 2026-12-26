package com.xmankevin.lightspot.data.llm.engine

import android.util.Log
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.llm.prevec.EmbeddingNpuGate
import com.xmankevin.lightspot.data.llm.residency.EmbeddingResidencyHelper
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot
import com.xmankevin.lightspot.data.llm.residency.ResidencyPreloadPolicy
import com.xmankevin.lightspot.data.llm.residency.V14717ResidencyDebugLog
import com.xmankevin.lightspot.data.llm.prevec.EmbeddingBackendPlan
import com.xmankevin.lightspot.data.llm.prevec.EmbeddingBackendPolicy
import com.xmankevin.lightspot.data.llm.prevec.NativeInferenceContentionPolicy
import com.xmankevin.lightspot.data.llm.prevec.PreVecExecutionProfile
import com.xmankevin.lightspot.data.llm.prevec.PreVecWorkBlockers
import com.xmankevin.lightspot.data.prefs.EmbeddingBackendMode
import com.xmankevin.lightspot.data.prefs.ForcedBackendTier
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.native.MnnEmbeddingNative
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Embedding 加载 / 预向量化加载 / 驻留预载。MnnNative 只经注入 lambda，不新增调用点。
 */
internal class LlmEmbeddingLoad(
    private val router: LlmTaskRouter,
    private val waitForGenerationIdle: (timeoutMs: Long) -> Boolean,
    private val isMainLlmLoaded: () -> Boolean,
    private val lastLoadBackend: () -> String,
) {
    @Volatile
    private var appliedPreVecProfile: PreVecExecutionProfile? = null

    private fun embeddingBackendMatchesConfiguredMode(loadedBackend: String, configuredMode: String): Boolean {
        val backend = loadedBackend.lowercase()
        return when (EmbeddingBackendMode.normalize(configuredMode)) {
            EmbeddingBackendMode.CPU -> backend.contains("cpu")
            EmbeddingBackendMode.OPENCL -> backend.contains("opencl")
            EmbeddingBackendMode.HEXAGON -> backend.contains("hexagon")
            else -> true
        }
    }

    fun isEmbeddingLoadedForConfiguredBackend(configuredMode: String): Boolean {
        if (!MnnEmbeddingNative.isLoaded()) return false
        return embeddingBackendMatchesConfiguredMode(
            MnnEmbeddingNative.getEmbeddingBackend(),
            configuredMode,
        )
    }

    /**
     * 主题选材 / 多文摘要等交互式 Embedding：严格跟随 [OnDeviceLlmDataStore.embeddingBackendMode]，
     * 经 [EmbeddingBackendPolicy] 解析后加载；加载失败或后端与档位不符时由调用方回退关键词选材。
     *
     * [withInferenceContext] 仅跳过与端侧生成的并发门禁，**不会**改变此后端策略。
     */
    suspend fun ensureEmbeddingReadyForTopicSelection(): Boolean = withContext(Dispatchers.IO) {
        val backendMode = router.dataStore.getEmbeddingBackendMode()
        unloadEmbeddingIfBackendMismatch(backendMode)
        if (!ensureEmbeddingLoaded()) return@withContext false
        if (!isEmbeddingLoadedForConfiguredBackend(backendMode)) {
            Log.w(
                TAG,
                "ensureEmbeddingReadyForTopicSelection: loaded backend=${MnnEmbeddingNative.getEmbeddingBackend()} " +
                    "does not match configuredMode=$backendMode",
            )
            return@withContext false
        }
        true
    }

    suspend fun ensureEmbeddingLoaded(
        interactiveUserSearch: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        val defer = com.xmankevin.lightspot.data.llm.aisearch.shouldDeferEmbeddingLoad(
            interactiveUserSearch = interactiveUserSearch,
            quietGateDefer = com.xmankevin.lightspot.core.startup.OnDeviceBackgroundQuietGate.shouldDeferBackgroundWork(),
            uiPerformanceProtected = router.runtime.uiPerformanceCoordinator.isProtected,
            foregroundOnDeviceBusy = router.runtime.flags.isOnDeviceTaskQueueInitialized() &&
                router.runtime.onDeviceTaskQueue.hasForegroundOnDeviceWork(),
        )
        if (defer) {
            Log.d(TAG, "ensureEmbeddingLoaded: defer (gate) interactive=$interactiveUserSearch")
            return@withContext false
        }
        val path = router.manager.getDeployedModelPath(ModelSlot.EMBED) ?: run {
            Log.w(TAG, "ensureEmbeddingLoaded: path=null (not deployed)")
            return@withContext false
        }
        // 检查文件是否存在和可读
        val file = java.io.File(path)
        if (!file.exists()) {
            Log.e(TAG, "ensureEmbeddingLoaded: file not exists: $path")
            return@withContext false
        }
        if (!file.canRead()) {
            Log.e(TAG, "ensureEmbeddingLoaded: file not readable: $path")
            return@withContext false
        }
        val backendMode = router.dataStore.getEmbeddingBackendMode()
        val plan = com.xmankevin.lightspot.data.llm.prevec.EmbeddingBackendPolicy.resolve(
            backendMode,
            openClSupported = router.dataStore.getOpenClSupported(),
            hexagonSupported = router.dataStore.getHexagonSupported(),
        )
        if (MnnEmbeddingNative.isLoaded()) {
            val loadedBackend = MnnEmbeddingNative.getEmbeddingBackend()
            if (embeddingBackendMatchesConfiguredMode(loadedBackend, backendMode)) {
                return@withContext true
            }
            Log.i(
                TAG,
                "ensureEmbeddingLoaded: backend mismatch loaded=$loadedBackend mode=$backendMode, unloading for reload",
            )
            if (!EmbeddingResidencyHelper.unloadModelIfNeeded(backendMismatch = true)) {
                Log.w(TAG, "ensureEmbeddingLoaded: unload deferred (gate busy)")
                return@withContext false
            }
        }
        Log.d(TAG, "ensureEmbeddingLoaded: loading from $path order=${plan.order}")
        val loaded = try {
            EmbeddingNpuGate.withStandaloneNpuEmbedding {
                MnnEmbeddingNative.loadModel(path, plan.order)
            }
        } catch (e: Exception) {
            Log.e(TAG, "ensureEmbeddingLoaded: loadModel threw exception", e)
            false
        }
        if (loaded) {
            Log.i(TAG, "ensureEmbeddingLoaded: loaded successfully backend=${MnnEmbeddingNative.getEmbeddingBackend()} mode=$backendMode")
        } else {
            Log.e(TAG, "ensureEmbeddingLoaded: loadModel returned false mode=$backendMode")
        }
        loaded
    }

    /**
     * 驻留释放时主动卸载 SUMMARY（demand 掉线 / 关驻留开关）。
     * 与空闲卸载同源，走引擎 unload，并刷新 [MainLlmStatusSnapshot]。
     */
    suspend fun unloadSummaryForResidencyRelease(reason: String) = withContext(Dispatchers.IO) {
        if (!router.engine.isLoaded() && !MainLlmStatusSnapshot.isLoaded()) {
            V14717ResidencyDebugLog.emit(
                "release_unload",
                mapOf("action" to "noop", "reason" to reason, "detail" to "already_unloaded"),
            )
            return@withContext
        }
        Log.i(TAG, "unloadSummaryForResidencyRelease: reason=$reason")
        runCatching { router.engine.unloadModel() }
            .onFailure { e -> Log.w(TAG, "unloadSummaryForResidencyRelease failed", e) }
        MainLlmStatusSnapshot.markUnloaded()
        V14717ResidencyDebugLog.emit(
            "release_unload",
            mapOf("action" to "unloaded", "reason" to reason),
        )
    }

    /**
     * 模型驻留在开启且无资源压力时由 [OnDeviceModelResidencyController] 触发：
     * 预载摘要槽 Main 与 Embedding；实现仅委托既有 [ensureEngineLoaded]/[ensureEmbeddingLoaded]，不复制加载逻辑。
     */
    suspend fun preloadSummaryForResidency() {
        if (!router.dataStore.getCpuResidencyConfigDemand()) {
            Log.i(TAG, "preloadSummaryForResidency: skip (no always-on-device CPU demand)")
            com.xmankevin.lightspot.util.power.PowerThermalTelemetry.emitPreloadSkip("no_cpu_demand")
            V14717ResidencyDebugLog.emit(
                "preload",
                mapOf("action" to "skip", "reason" to "no_cpu_demand"),
            )
            return
        }
        if (router.runtime.flags.isOnDeviceTaskQueueInitialized() &&
            router.runtime.onDeviceTaskQueue.pendingCount.get() > 0
        ) {
            Log.i(TAG, "preloadSummaryForResidency: skip while on-device queue has pending user tasks")
            com.xmankevin.lightspot.util.power.PowerThermalTelemetry.emitPreloadSkip("queue_busy")
            V14717ResidencyDebugLog.emit(
                "preload",
                mapOf("action" to "skip", "reason" to "queue_busy"),
            )
            return
        }
        if (router.runtime.flags.isPreVectorizationEncodeActive() ||
            router.runtime.flags.isPreVectorizationEmbeddingLoadActive()
        ) {
            Log.i(TAG, "preloadSummaryForResidency: skip (pre-vectorization encode/load active)")
            com.xmankevin.lightspot.util.power.PowerThermalTelemetry.emitPreloadSkip("prevec_busy")
            V14717ResidencyDebugLog.emit(
                "preload",
                mapOf("action" to "skip", "reason" to "prevec_busy"),
            )
            return
        }
        if (com.xmankevin.lightspot.core.startup.OnDeviceBackgroundQuietGate.shouldDeferBackgroundWork()) {
            Log.i(TAG, "preloadSummaryForResidency: skip (background quiet gate)")
            com.xmankevin.lightspot.util.power.PowerThermalTelemetry.emitPreloadSkip("quiet_window")
            V14717ResidencyDebugLog.emit(
                "preload",
                mapOf("action" to "skip", "reason" to "quiet_window"),
            )
            return
        }
        val fl = router.resolveForcedLevel(AiCapability.MULTI_SUMMARY)
        val openCl = router.dataStore.getOpenClSupported()
        val loaded = isMainLlmLoaded()
        val backend = if (loaded) {
            lastLoadBackend()
        } else {
            ""
        }
        when (ResidencyPreloadPolicy.decide(loaded = loaded, backend = backend)) {
            ResidencyPreloadPolicy.Decision.SKIP_OPENCL_BLOCK -> {
                Log.i(
                    TAG,
                    "preloadSummaryForResidency: skip (OpenCL/GPU occupying) " +
                        "loaded=$loaded backend=$backend fl=$fl openCl=$openCl",
                )
                com.xmankevin.lightspot.util.power.PowerThermalTelemetry.emitPreloadSkip("opencl_block")
                V14717ResidencyDebugLog.emit(
                    "preload",
                    mapOf(
                        "action" to "skip",
                        "reason" to "opencl_block",
                        "loaded" to loaded,
                        "actualBackend" to backend,
                        "fl" to fl,
                        "openCl" to openCl,
                    ),
                )
                return
            }
            ResidencyPreloadPolicy.Decision.PRELOAD_FORCE_CPU -> {
                Log.i(
                    TAG,
                    "preloadSummaryForResidency: force CPU load " +
                        "loaded=$loaded backend=$backend fl=$fl openCl=$openCl",
                )
                V14717ResidencyDebugLog.emit(
                    "preload",
                    mapOf(
                        "action" to "force_cpu",
                        "reason" to "cpu_or_unloaded",
                        "loaded" to loaded,
                        "actualBackend" to backend,
                        "fl" to fl,
                        "openCl" to openCl,
                    ),
                )
                router.ensureEngineLoaded(
                    ModelSlot.SUMMARY,
                    forcedLevel = ForcedBackendTier.CPU,
                    capability = AiCapability.MULTI_SUMMARY,
                )
                ensureEmbeddingLoaded()
            }
        }
    }

    /**
     * 当前 loaded backend 与用户档位不一致时卸载，避免卡片/encode 读到上一档位的旧后端。
     */
    fun unloadEmbeddingIfBackendMismatch(configuredMode: String) {
        if (!MnnEmbeddingNative.isLoaded()) return
        val loadedBackend = MnnEmbeddingNative.getEmbeddingBackend()
        if (!embeddingBackendMatchesConfiguredMode(loadedBackend, configuredMode)) {
            Log.i(
                TAG,
                "unloadEmbeddingIfBackendMismatch: unloading loaded=$loadedBackend configuredMode=$configuredMode",
            )
            MnnEmbeddingNative.unloadModel()
        }
    }


    /** 预向量化已应用的执行档位（thread_num/power 为加载期配置，档位变化需 unload+reload 生效）。 */

    private fun planMatchesLoadedBackend(
        plan: com.xmankevin.lightspot.data.llm.prevec.EmbeddingBackendPlan,
        loadedBackend: String,
    ): Boolean {
        val backend = loadedBackend.lowercase()
        if (backend.isBlank()) return false
        return when (plan.order.singleOrNull()) {
            EmbeddingBackendPlan.BACKEND_CPU -> backend.contains("cpu")
            EmbeddingBackendPlan.BACKEND_OPENCL -> backend.contains("opencl")
            EmbeddingBackendPlan.BACKEND_HEXAGON -> backend.contains("hexagon")
            else -> true // auto：计划内任一已加载后端都可接受
        }
    }

    /**
     * 预向量化专用 Embedding 加载（产品目标 1/2/3 统一入口）：
     * - 后端顺序由调用方解析的 [plan] 显式给出，**不再有「临时切 CPU 再切回」的模式翻转**；
     * - [profile] 为执行档位（CONCESSION/FULL）：档位变化时先写 native 再 unload+reload（chunk 边界调用）；
     * - 互斥走预向量化快路径（短等生成 idle + tryLock 轮询），拿不到锁返回 [LlmTaskRouter.PreVecEmbeddingLoadResult.DEFER]。
     */
    suspend fun ensureEmbeddingLoadedForPreVectorization(
        plan: com.xmankevin.lightspot.data.llm.prevec.EmbeddingBackendPlan,
        profile: com.xmankevin.lightspot.data.llm.prevec.PreVecExecutionProfile,
    ): LlmTaskRouter.PreVecEmbeddingLoadResult = withContext(Dispatchers.IO) {
        if (router.runtime.flags.isOnDeviceTaskQueueInitialized() &&
            router.runtime.onDeviceTaskQueue.hasForegroundOnDeviceWork() &&
            com.xmankevin.lightspot.data.llm.prevec.PreVecWorkBlockers
                .shouldYieldPreVectorizationToOnDeviceLlmQueue()
        ) {
            Log.i(TAG, "ensureEmbeddingLoadedForPreVectorization: defer (foreground on-device queue busy, same tier)")
            return@withContext LlmTaskRouter.PreVecEmbeddingLoadResult.DEFER
        }
        if (router.runtime.flags.isOnDeviceTaskQueueInitialized() &&
            router.runtime.onDeviceTaskQueue.pendingCount.get() > 0 &&
            com.xmankevin.lightspot.data.llm.prevec.PreVecWorkBlockers
                .shouldYieldPreVectorizationToOnDeviceLlmQueue()
        ) {
            Log.i(TAG, "ensureEmbeddingLoadedForPreVectorization: defer (on-device queue pending, same tier)")
            return@withContext LlmTaskRouter.PreVecEmbeddingLoadResult.DEFER
        }
        if (NativeInferenceContentionPolicy.shouldWaitForGenerationIdleBeforeEmbedding(plan) &&
            !waitForGenerationIdle(com.xmankevin.lightspot.data.llm.prevec.PreVecTimeouts.GENERATION_IDLE_WAIT_MS)
        ) {
            Log.i(TAG, "ensureEmbeddingLoadedForPreVectorization: defer (LLM generation active, same tier as embedding)")
            return@withContext LlmTaskRouter.PreVecEmbeddingLoadResult.DEFER
        }
        val path = router.manager.getDeployedModelPath(ModelSlot.EMBED) ?: run {
            Log.w(TAG, "ensureEmbeddingLoadedForPreVectorization: path=null (not deployed)")
            return@withContext LlmTaskRouter.PreVecEmbeddingLoadResult.FAILED
        }
        val file = java.io.File(path)
        if (!file.exists() || !file.canRead()) return@withContext LlmTaskRouter.PreVecEmbeddingLoadResult.FAILED
        if (plan.order.isEmpty()) return@withContext LlmTaskRouter.PreVecEmbeddingLoadResult.FAILED
        val profileChanged = appliedPreVecProfile != profile
        if (profileChanged) {
            com.xmankevin.lightspot.data.llm.prevec.applyEmbeddingComputeProfileToNative(profile)
        }
        when (MnnEmbeddingNative.queryEmbeddingState()) {
            MnnEmbeddingNative.EMBED_STATE_BUSY -> {
                Log.i(TAG, "ensureEmbeddingLoadedForPreVectorization: embedding mutex busy, defer")
                return@withContext LlmTaskRouter.PreVecEmbeddingLoadResult.DEFER
            }
            MnnEmbeddingNative.EMBED_STATE_NOT_LOADED -> Unit
            else -> {
                val loadedBackend = MnnEmbeddingNative.getEmbeddingBackend()
                if (planMatchesLoadedBackend(plan, loadedBackend)) {
                    if (profileChanged && isMainLlmLoaded()) {
                        // thread_num/power 须 reload 才生效；LLM 常驻时无法 unload Embedding。
                        // nice/affinity 已在上方写入 native，encodeBatch 入口会按新档位施加——继续 encode 勿无限 defer。
                        Log.i(
                            TAG,
                            "ensureEmbeddingLoadedForPreVectorization: profile soft-switch while LLM resident " +
                                "backend=$loadedBackend profile=$profile (nice/affinity active, thread_num on next reload)",
                        )
                        appliedPreVecProfile = profile
                        return@withContext LlmTaskRouter.PreVecEmbeddingLoadResult.SUCCESS
                    }
                    if (!profileChanged) {
                        appliedPreVecProfile = profile
                        return@withContext LlmTaskRouter.PreVecEmbeddingLoadResult.SUCCESS
                    }
                }
                Log.i(
                    TAG,
                    "ensureEmbeddingLoadedForPreVectorization: unload for reload " +
                        "loaded=$loadedBackend planOrder=${plan.order} profileChanged=$profileChanged",
                )
                val unloaded = try {
                    EmbeddingResidencyHelper.unloadModelIfNeeded(
                        forceUnload = profileChanged,
                        backendMismatch = !planMatchesLoadedBackend(plan, loadedBackend),
                        usePreVecLoadLock = true,
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "ensureEmbeddingLoadedForPreVectorization: unloadModel threw", e)
                    null
                }
                if (unloaded != true) {
                    Log.w(TAG, "ensureEmbeddingLoadedForPreVectorization: unload mutex timeout, defer")
                    return@withContext LlmTaskRouter.PreVecEmbeddingLoadResult.DEFER
                }
            }
        }
        Log.i(
            TAG,
            "ensureEmbeddingLoadedForPreVectorization: loading order=${plan.order} profile=$profile",
        )
        val loaded = try {
            EmbeddingNpuGate.withPreVecEmbeddingLoadLock {
                router.runtime.flags.setPreVectorizationEmbeddingLoadActive(true)
                try {
                    MnnEmbeddingNative.loadModel(path, plan.order)
                } finally {
                    router.runtime.flags.setPreVectorizationEmbeddingLoadActive(false)
                    router.runtime.flags.refreshPreVectorizationNotificationIfKeepAlive()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "ensureEmbeddingLoadedForPreVectorization: loadModel threw", e)
            false
        }
        when (loaded) {
            true -> {
                appliedPreVecProfile = profile
                Log.i(
                    TAG,
                    "ensureEmbeddingLoadedForPreVectorization: loaded backend=${MnnEmbeddingNative.getEmbeddingBackend()} profile=$profile",
                )
                LlmTaskRouter.PreVecEmbeddingLoadResult.SUCCESS
            }
            false -> {
                Log.e(TAG, "ensureEmbeddingLoadedForPreVectorization: load failed order=${plan.order}")
                LlmTaskRouter.PreVecEmbeddingLoadResult.FAILED
            }
            null -> {
                Log.w(TAG, "ensureEmbeddingLoadedForPreVectorization: load mutex timeout, defer")
                LlmTaskRouter.PreVecEmbeddingLoadResult.DEFER
            }
        }
    }

    companion object {
        private const val TAG = "LlmTaskRouter"
    }
}
