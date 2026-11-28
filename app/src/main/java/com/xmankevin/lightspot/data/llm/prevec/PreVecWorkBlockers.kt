package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.data.llm.InferenceBackendLabels

/**
 * 「预向量化是否被端侧工作阻塞」的**唯一**判定实现。
 * 取代原先三处复制（Scheduler / EmbeddingNpuGate / 装配层通知版）且互不一致的逻辑；
 * 后端类型判定统一走 [InferenceBackendLabels.isCloudLikeBackend]，废除中文字符串包含匹配。
 *
 * Embedding 与主 LLM 的档位争用判定见 [NativeInferenceContentionPolicy]；本对象只缓存用户向量化档位
 * （[cacheEmbeddingBackendMode]），供同步 gate 路径读取，不再持有任何「Embedding 是否触及 NPU」配置位。
 */
object PreVecWorkBlockers {

    /** 最近一次刷新的用户向量化档位（供同步争用判定，避免在 gate 路径 runBlocking 读 DataStore）。 */
    @Volatile
    private var cachedEmbeddingBackendMode: String = ""

    /**
     * 缓存当前 Embedding 档位；由 `ProcessLifecycleCoordinator.bindPreVecGatesToSettings`
     * 收集 `embeddingBackendMode` flow 时调用（已归一化，无需再读 DataStore）。
     */
    fun cacheEmbeddingBackendMode(mode: String) {
        cachedEmbeddingBackendMode = mode
    }

    /**
     * 主 LLM 正在 loadModelNative / warmup 时，仅同档争用才阻塞预向量化（mem-034）。
     */
    fun isBlockedByMainLlmModelLoad(): Boolean {
        val runtime = PreVecGraph.runtime ?: return false
        if (!runtime.isMainLlmModelLoadActive()) return false
        // 端侧队列已有待跑前台任务时，任何 Embedding 档位均须让路。
        if (runtime.isOnDeviceTaskQueueInitialized() &&
            runtime.onDeviceTaskQueue.pendingCount.get() > 0
        ) {
            return true
        }
        val mode = cachedEmbeddingBackendMode
        if (mode.isBlank()) return false
        return NativeInferenceContentionPolicy.shouldWaitForGenerationIdleBeforeEmbedding(mode)
    }

    /** 正在运行的非云端、非后台批量任务（须仍在 activeTaskIds，避免残留 running 组永久挡住预向量化）。 */
    private fun hasRunningForegroundOnDeviceTask(): Boolean {
        val runtime = PreVecGraph.runtime ?: return false
        if (!runtime.isInferenceTaskCoordinatorInitialized()) return false
        return runtime.inferenceTaskCoordinator.hasActiveForegroundOnDeviceRunning()
    }

    /** 队列暂停且有待执行端侧任务。 */
    private fun hasPausedQueueWithPending(): Boolean {
        val runtime = PreVecGraph.runtime ?: return false
        if (!runtime.isOnDeviceTaskQueueInitialized()) return false
        runtime.onDeviceTaskQueue.reconcileBackgroundTasksPausedIfStuck()
        return runtime.onDeviceTaskQueue.backgroundTasksPaused.value &&
            runtime.onDeviceTaskQueue.pendingCount.get() > 0
    }

    /**
     * 统一判定。
     * @param includeAiSummary 是否把「端侧摘要 Map-Reduce 占 JNI」计为阻塞。
     * 云端摘要排队/HTTP 不算端侧工作，不得挡住预向量化。
     *
     * 前台端侧 LLM / 队列暂停 **一律**让路（含 OpenCL 向量化 + CPU 主题分类/收藏），
     * 档位争用仅用于 [NativeInferenceContentionPolicy.shouldWaitForGenerationIdleBeforeEmbedding]。
     */
    fun isBlockedByOnDeviceWork(includeAiSummary: Boolean): Boolean {
        if (isBlockedByMainLlmModelLoad()) return true
        if (hasRunningForegroundOnDeviceTask()) return true
        if (hasPausedQueueWithPending()) return true
        val stores = PreVecGraph.stores ?: return false
        if (shouldPreVecYieldToAiSummary(
                includeAiSummary = includeAiSummary,
                onDeviceAiSummaryRunning = stores.llmTaskRouter.isAiSummaryTaskRunning(),
            )
        ) {
            return true
        }
        return false
    }

    /** 预向量化是否须让路于端侧 LLM 队列（同档争用才 true）。 */
    internal fun shouldYieldPreVectorizationToOnDeviceLlmQueue(): Boolean {
        val mode = cachedEmbeddingBackendMode
        if (mode.isBlank()) return false
        return NativeInferenceContentionPolicy.shouldPreVectorizationYieldToOnDeviceWork(mode)
    }

    /** 后台 gate 专用：仅阻塞于正在跑的端侧推理/队列暂停（不因摘要排队卡「准备中」）。 */
    fun isBlockedForBackgroundGate(): Boolean =
        isBlockedByOnDeviceWork(includeAiSummary = false)
}

/**
 * 预向量化让路只认端侧摘要 JNI 占用，不认「任意摘要函数已进入」（云端等租约不算）。
 */
internal fun shouldPreVecYieldToAiSummary(
    includeAiSummary: Boolean,
    onDeviceAiSummaryRunning: Boolean,
): Boolean = includeAiSummary && onDeviceAiSummaryRunning
