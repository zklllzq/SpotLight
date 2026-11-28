package com.xmankevin.lightspot.data.llm.prevec
import android.util.Log
import com.xmankevin.lightspot.data.llm.prevec.NativeInferenceContentionPolicy
import com.xmankevin.lightspot.data.llm.prevec.PreVecGraph
import com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate
import com.xmankevin.lightspot.data.llm.prevec.PreVecTimeouts
import com.xmankevin.lightspot.data.llm.prevec.PreVecWorkBlockers
import com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot
import com.xmankevin.lightspot.native.MnnEmbeddingNative
import com.xmankevin.lightspot.native.MnnNative
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

import com.xmankevin.lightspot.data.llm.InferenceContext
/**
 * Embedding JNI（load/encode/unload）与端侧 LLM 生成错峰的门禁。
 * 互斥层级（重构后仅两层）：本类 [standaloneMutex]（Kotlin 串行）+ native g_emb_mutex（JNI 串行）。
 *
 * **generation idle**：仅当 [NativeInferenceContentionPolicy] 判定 Embedding 与主 LLM **档位相同**
 * 时才 [MnnNative.waitForGenerationIdle]；OpenCL 向量化 + CPU LLM 等异档组合直接放行。
 *
 * 两条路径（显式选择，不再按协程上下文隐式分流）：
 * - [withStandaloneNpuEmbedding]：通用路径（AI 搜索/语义去重/设置页校验）——先等「无端侧前台任务」，
 *   再按争用策略决定是否 waitForGenerationIdle，再进入互斥区；在 [InferenceContext] 内时仅走互斥锁。
 * - [withPreVecEmbeddingLock] / [withPreVecEmbeddingLoadLock]：预向量化专用快路径——
 *   同档短等 generation idle + tryLock 轮询，拿不到锁返回 null（调度层稍后重试），暂停态立即让出。
 */
object EmbeddingNpuGate {
    private val stores get() = PreVecGraph.requireStores()
    private val runtime get() = PreVecGraph.requireRuntime()
    private val notifier get() = PreVecGraph.requireNotifier()
    private const val TAG = "EmbeddingNpuGate"
    private val standaloneMutex = Mutex()

    /** 供调度层在「加载模型」文案之外轮询 Kotlin 互斥锁（与 [com.xmankevin.lightspot.native.MnnEmbeddingNative.queryEmbeddingState] 的 BUSY 互补）。 */
    fun isStandaloneEmbeddingMutexLocked(): Boolean = standaloneMutex.isLocked

    /** 预向量化 encode 专用：短等生成 idle → tryLock 轮询；超时/暂停返回 null。 */
    suspend fun <T> withPreVecEmbeddingLock(block: suspend () -> T): T? {
        if (!awaitGenerationIdleForPreVecEmbedding()) {
            Log.w(TAG, "withPreVecEmbeddingLock: generation not idle, defer")
            return null
        }
        if (!releaseResidentHexagonMainModel()) {
            Log.i(TAG, "withPreVecEmbeddingLock: 前台端侧任务还在，Hexagon 主模型留着，预向量化继续让路")
            return null
        }
        return acquirePreVecEmbeddingMutex(phase = "encode", block = block)
    }

    /** 预向量化 load/unload 专用：拿不到锁返回 null（调度层 gate 等待重试，不挂「加载模型」）。 */
    suspend fun <T> withPreVecEmbeddingLoadLock(block: suspend () -> T): T? {
        if (!awaitGenerationIdleForPreVecEmbedding()) {
            Log.w(TAG, "withPreVecEmbeddingLoadLock: generation not idle, defer load")
            return null
        }
        if (!releaseResidentHexagonMainModel()) {
            Log.i(TAG, "withPreVecEmbeddingLoadLock: 前台端侧任务还在，Hexagon 主模型留着，预向量化继续让路")
            return null
        }
        return acquirePreVecEmbeddingMutex(phase = "load", block = block)
    }

    /**
     * 主模型要上 Hexagon 时，先卸掉已经占着 DSP 的向量化模型。
     * 收藏结束后主题分类和增强预向量化会紧挨着跑，两套权重不能同时留在同一块 DSP 上。
     */
    suspend fun releaseHexagonEmbeddingForMainLlm() {
        if (!hexagonEmbeddingLoaded()) return
        standaloneMutex.withLock {
            withContext(Dispatchers.IO) {
                if (hexagonEmbeddingLoaded()) {
                    Log.i(TAG, "unload Hexagon embedding so main LLM can take the DSP")
                    MnnEmbeddingNative.unloadModel()
                }
            }
        }
    }

    /**
     * 按 [NativeInferenceContentionPolicy]：Embedding 与主 LLM 同档且 LLM 已加载时才等待 generation idle。
     */
    private suspend fun awaitGenerationIdleForPreVecEmbedding(): Boolean {
        val mode = stores.onDeviceLlmDataStore.getEmbeddingBackendMode()
        if (!NativeInferenceContentionPolicy.shouldWaitForGenerationIdleBeforeEmbedding(mode)) {
            return true
        }
        return withContext(Dispatchers.IO) {
            MnnNative.waitForGenerationIdle(timeoutMs = PreVecTimeouts.GENERATION_IDLE_WAIT_MS)
        }
    }

    /**
     * 设置页等用户操作专用：有界 tryLock（不等生成 idle、不受预向量化暂停态影响）。
     * 拿不到锁返回 null——调用方应把操作降级为「由下一次加载路径的 mismatch 自检完成」，
     * 绝不让用户操作排在无界互斥等待后面（修复：切换后端菜单概率性无响应）。
     */
    suspend fun <T> withBoundedEmbeddingLockOrNull(timeoutMs: Long, block: suspend () -> T): T? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (standaloneMutex.tryLock()) {
                try {
                    return block()
                } finally {
                    standaloneMutex.unlock()
                }
            }
            delay(100L)
        }
        Log.i(TAG, "withBoundedEmbeddingLockOrNull: timeout ${timeoutMs}ms, caller should defer to next-load mismatch check")
        return null
    }

    private suspend fun <T> acquirePreVecEmbeddingMutex(
        phase: String,
        block: suspend () -> T,
    ): T? {
        val setGateWaitUi = phase != "load"
        if (setGateWaitUi) notifier.setPreVectorizationGateWaitActive(true)
        try {
            val deadline = System.currentTimeMillis() + PreVecTimeouts.BACKGROUND_MUTEX_WAIT_MS
            var waited = 0L
            while (System.currentTimeMillis() < deadline) {
                if (PreVecRunModeGate.isPaused()) {
                    Log.i(TAG, "acquirePreVecEmbeddingMutex: abort paused-interactive phase=$phase")
                    return null
                }
                if (standaloneMutex.tryLock()) {
                    try {
                        if (setGateWaitUi) notifier.setPreVectorizationGateWaitActive(false)
                        return block()
                    } finally {
                        standaloneMutex.unlock()
                    }
                }
                delay(100L)
                waited += 100L
                if (waited > 0L && waited % 10_000L == 0L) {
                    Log.i(TAG, "acquirePreVecEmbeddingMutex: waiting phase=$phase waited=${waited}ms")
                }
            }
            Log.w(TAG, "acquirePreVecEmbeddingMutex: timeout phase=$phase waited=${waited}ms")
            return null
        } finally {
            if (setGateWaitUi) notifier.setPreVectorizationGateWaitActive(false)
        }
    }

    /**
     * Embedding JNI（load/encode/unload）通用入口：与端侧生成引擎错峰并互斥。
     */
    suspend fun <T> withStandaloneNpuEmbedding(block: suspend () -> T): T {
        val insideInference = coroutineContext[InferenceContext.Key] != null
        if (!insideInference) {
            awaitResidentHexagonMainReleased()
            val mode = stores.onDeviceLlmDataStore.getEmbeddingBackendMode()
            if (NativeInferenceContentionPolicy.shouldWaitForGenerationIdleBeforeEmbedding(mode)) {
                withContext(Dispatchers.IO) {
                    val idleTimeoutMs = if (isPreVectorizationActive()) {
                        PreVecTimeouts.BACKGROUND_PREVEC_GATE_WAIT_MS
                    } else {
                        180_000L
                    }
                    val idle = MnnNative.waitForGenerationIdle(timeoutMs = idleTimeoutMs)
                    if (!idle) {
                        Log.w(
                            TAG,
                            "waitForGenerationIdle timeout (${idleTimeoutMs}ms) before standalone embedding; proceeding to lock",
                        )
                    }
                }
            }
        }
        return standaloneMutex.withLock { block() }
    }

    private fun isPreVectorizationActive(): Boolean = try {
        !PreVecRunModeGate.isPaused() && runtime.hasActiveBackgroundPreVectorizationWork()
    } catch (_: Exception) {
        false
    }

    /**
     * 先走原来的前台让路，让路放开后再处理 Hexagon 上闲着的主模型。
     * 前台任务还在就继续等，不把这次向量化判失败。
     */
    private suspend fun awaitResidentHexagonMainReleased() {
        while (true) {
            awaitNoConflictingOnDeviceWork()
            if (releaseResidentHexagonMainModel()) return
            delay(200)
        }
    }

    /**
     * 两边都在 Hexagon、且已经没有前台端侧任务时，卸掉闲置主模型。
     * 前台任务还在或生成还没停时返回 false，调用方继续让路。
     */
    private suspend fun releaseResidentHexagonMainModel(): Boolean {
        val (loaded, backend) = MainLlmStatusSnapshot.snapshot()
        if (!loaded) return true
        val embeddingLabel = hexagonEmbeddingLabel()
        if (!NativeInferenceContentionPolicy.residentHexagonMainBlocksEmbedding(backend, embeddingLabel)) {
            return true
        }
        if (PreVecWorkBlockers.isBlockedByOnDeviceWork(includeAiSummary = true)) {
            Log.i(TAG, "releaseResidentHexagonMainModel: foreground on-device work, keep main model")
            return false
        }
        val idle = withContext(Dispatchers.IO) {
            MnnNative.waitForGenerationIdle(timeoutMs = PreVecTimeouts.GENERATION_IDLE_WAIT_MS)
        }
        if (!idle || PreVecWorkBlockers.isBlockedByOnDeviceWork(includeAiSummary = true)) {
            Log.i(TAG, "releaseResidentHexagonMainModel: main generate still active")
            return false
        }
        val stillLoaded = withContext(Dispatchers.IO) {
            if (MnnNative.isLoaded()) {
                Log.i(TAG, "unload resident Hexagon main model before embedding DSP work")
                MnnNative.unloadModel()
            }
            MnnNative.isLoaded()
        }
        if (stillLoaded) return false
        MainLlmStatusSnapshot.markUnloaded()
        return true
    }

    private suspend fun hexagonEmbeddingLabel(): String {
        val loaded = MnnEmbeddingNative.getEmbeddingBackend()
        if (loaded.isNotBlank()) return loaded
        val mode = stores.onDeviceLlmDataStore.getEmbeddingBackendMode()
        return EmbeddingBackendPolicy.resolve(
            mode,
            openClSupported = stores.onDeviceLlmDataStore.getOpenClSupported(),
            hexagonSupported = stores.onDeviceLlmDataStore.getHexagonSupported(),
        ).order.firstOrNull().orEmpty()
    }

    private fun hexagonEmbeddingLoaded(): Boolean {
        if (!MnnEmbeddingNative.isLoaded()) return false
        return MnnEmbeddingNative.getEmbeddingBackend().contains("hexagon", ignoreCase = true)
    }

    private suspend fun awaitNoConflictingOnDeviceWork() {
        val backgroundPreVec = isPreVectorizationActive()
        val deadlineMs = if (backgroundPreVec) {
            System.currentTimeMillis() + PreVecTimeouts.BACKGROUND_PREVEC_GATE_WAIT_MS
        } else {
            null
        }
        var logAt = 0L
        while (true) {
            if (!PreVecWorkBlockers.isBlockedForBackgroundGate()) break
            if (deadlineMs != null && System.currentTimeMillis() >= deadlineMs) {
                Log.w(
                    TAG,
                    "awaitNoConflictingOnDeviceWork: timeout ${PreVecTimeouts.BACKGROUND_PREVEC_GATE_WAIT_MS}ms in prevec context",
                )
                break
            }
            delay(200)
            logAt += 200
            if (logAt % 10_000L == 0L) {
                Log.i(TAG, "awaitNoConflictingOnDeviceWork: waited ${logAt}ms")
            }
        }
    }
}
