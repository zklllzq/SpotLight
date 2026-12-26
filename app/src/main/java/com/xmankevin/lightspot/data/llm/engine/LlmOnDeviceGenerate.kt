package com.xmankevin.lightspot.data.llm.engine

import android.util.Log
import com.xmankevin.lightspot.data.llm.favoritesummary.FavoriteEmptyShellRecoveryPolicy
import com.xmankevin.lightspot.data.llm.policy.GpuPrefixCachePolicy
import com.xmankevin.lightspot.data.llm.policy.PrefixCacheKeyPolicy
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.autoClearMmapIfGarbage
import com.xmankevin.lightspot.data.llm.engine.prepareNpuSessionBeforeStructuredGenerate
import com.xmankevin.lightspot.data.llm.engine.safeUnloadForRetry
import com.xmankevin.lightspot.data.llm.policy.OnDeviceFailureMessages
import com.xmankevin.lightspot.data.llm.getInferenceTaskId
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.native.MnnNative
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.coroutineContext

internal class LlmOnDeviceGenerate(
    private val router: LlmTaskRouter,
) {
        internal suspend fun generateWithTimeout(
        systemPrompt: String,
        userPrompt: String,
        prefixCacheKey: String? = null,
        maxNewTokens: Int = -1,
        timeoutMs: Long = 300_000L,
        /** 收藏 JSON / 主题逐行等：JNI 内对单次生成临时切 greedy 采样，缓解 mixed 采样链的多语言乱码。 */
        structuredJsonDecode: Boolean = false,
        /** 翻译：与 structured 相同 JNI 机制，避免 mixed 采样导致译文乱码。 */
        translationGreedyDecode: Boolean = false,
        /** 自由文本摘要：临时切 greedy，缓解 mixed 采样导致的多语种乱码。 */
        freeformSummaryGreedyDecode: Boolean = false,
        /**
         * 历史：JNI 曾对 NOW/LATER/SKIP JSON 数组做 logits 约束。活路径已改为三列文本，调用方须保持 null。
         */
        inboxTriageExpectedBuckets: Int? = null,
        /** 交互 AI 搜索扩词：禁止 generate 前冷编译 OpenCL 分块。 */
        skipOpenClChunkWarmup: Boolean = false,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (structuredJsonDecode) MnnNative.setStructuredJsonDecode(true)
        if (translationGreedyDecode) MnnNative.setTranslationGreedyDecode(true)
        if (freeformSummaryGreedyDecode) MnnNative.setFreeformSummaryGreedyDecode(true)
        val triageN = inboxTriageExpectedBuckets?.takeIf { it > 0 }
        if (triageN != null) MnnNative.setInboxTriageExpectedBuckets(triageN)
        try {
        val heartbeatTaskId = coroutineContext.getInferenceTaskId()
        val heartbeatJob = if (heartbeatTaskId != null) {
            launch {
                while (isActive) {
                    delay(10_000L)
                    (router.progressReporter as? InferenceTaskCoordinator)?.touchTaskProgress(heartbeatTaskId)
                }
            }
        } else null
        // JNI 生成是阻塞调用，协程取消传不进去：作用域一被取消就在另一 IO 线程通知原生层停止
        //（显式取消 / AI 搜索页关闭等；超时由 timerJob 负责）。正常结束前置位，不误触发。
        val generationSettled = AtomicBoolean(false)
        val nativeCancelOnCoroutineCancel = launch {
            try {
                awaitCancellation()
            } finally {
                if (!generationSettled.get()) MnnNative.requestCancelGeneration()
            }
        }
        try {
            router.ensureOpenClSerialChunkCacheIfNeeded(allowWarmup = !skipOpenClChunkWarmup)
            PrefixCacheKeyPolicy.sweepLegacyFilesOnce(java.io.File(router.context.filesDir, "mnn_data/prefixcache"))
            val genJob = async {
            val keyed = prefixCacheKey?.let { PrefixCacheKeyPolicy.key(it, systemPrompt) }
            val effectivePrefixKey = GpuPrefixCachePolicy.effectivePrefixCacheKey(
                MnnNative.getLastLoadBackend(),
                keyed,
            )
            router.engine.generateComplete(systemPrompt, userPrompt, effectivePrefixKey, maxNewTokens)
            }
            val timeoutGate = OnDeviceGenerateTimeoutGate(timeoutMs) {
                Log.w(TAG, "generateWithTimeout: timeout, requesting cancel")
                MnnNative.requestCancelGeneration()
            }
            timeoutGate.start(this)
            try {
            val result = genJob.await()
            if (timeoutGate.finishAndWasTimedOut()) {
                MnnNative.waitForGenerationIdle()
                MnnNative.resetCancelFlag()
                return@withContext Result.failure(RuntimeException(OnDeviceFailureMessages.forTimeout()))
            }
            val outText = result.getOrNull()
            if (result.isSuccess && outText.isNullOrBlank()) {
                Log.w(TAG, "generateWithTimeout: empty output, retrying once without unload")
                MnnNative.waitForGenerationIdle(10_000L)
                MnnNative.resetCancelFlag()
                if (structuredJsonDecode) MnnNative.setStructuredJsonDecode(true)
                if (translationGreedyDecode) MnnNative.setTranslationGreedyDecode(true)
                if (freeformSummaryGreedyDecode) MnnNative.setFreeformSummaryGreedyDecode(true)
                if (triageN != null) MnnNative.setInboxTriageExpectedBuckets(triageN)
                val retryPrefixKey = GpuPrefixCachePolicy.effectivePrefixCacheKey(
                    MnnNative.getLastLoadBackend(),
                    prefixCacheKey?.let { PrefixCacheKeyPolicy.key(it, systemPrompt) },
                )
                val retry = withTimeoutOrNull(timeoutMs) {
                    router.engine.generateComplete(systemPrompt, userPrompt, retryPrefixKey, maxNewTokens)
                }
                if (retry != null) {
                    val retryOutput = retry.getOrNull()
                    if (retryOutput != null && retryOutput.isNotBlank()) return@withContext retry
                    Log.w(TAG, "generateWithTimeout: retry also returned empty output, failing")
                    return@withContext Result.failure(RuntimeException(OnDeviceFailureMessages.forEmptyOutput()))
                }
                MnnNative.requestCancelGeneration()
                MnnNative.waitForGenerationIdle()
                return@withContext Result.failure(RuntimeException(OnDeviceFailureMessages.forTimeout()))
            }
            val ctxMetrics = InferenceTaskCoordinator.parseMnnContextMetrics(MnnNative.getLastContextJson())
            val tpsStr = ctxMetrics.tokensPerSec?.let { "%.2f".format(it) } ?: "n/a"
            val genBackend = MnnNative.getLastLoadBackend()
            router.logMmapSnapshot("generate_done", genBackend, router.lastLoadedMmapDir.get())
            Log.i(
                TAG,
                "generateWithTimeout done ok backend=$genBackend " +
                    "tokens_s=$tpsStr gen_seq_len=${ctxMetrics.genSeqLen ?: 0} " +
                    "prefill_us=${ctxMetrics.prefillUs ?: 0} decode_us=${ctxMetrics.decodeUs ?: 0} " +
                    "modelErr=${MnnNative.getLastLoadModelErrorCode()} wasGarbage=${MnnNative.wasLastGenerationGarbage()} " +
                    "structured=$structuredJsonDecode translationGreedy=$translationGreedyDecode freeformSummaryGreedy=$freeformSummaryGreedyDecode triageBuckets=${inboxTriageExpectedBuckets ?: 0}",
            )
            if (result.isSuccess) {
                router.captureMnnContextJsonForCurrentTask()
            }
            return@withContext result
            } catch (e: CancellationException) {
                timeoutGate.cancel()
                throw e
            } catch (e: Exception) {
                timeoutGate.cancel()
                return@withContext Result.failure(e)
            }
        } finally {
            generationSettled.set(true)
            nativeCancelOnCoroutineCancel.cancel()
            heartbeatJob?.cancel()
        }
        } finally {
            if (triageN != null) MnnNative.setInboxTriageExpectedBuckets(0)
            if (structuredJsonDecode) MnnNative.setStructuredJsonDecode(false)
            if (translationGreedyDecode) MnnNative.setTranslationGreedyDecode(false)
            if (freeformSummaryGreedyDecode) MnnNative.setFreeformSummaryGreedyDecode(false)
        }
    }

    /**
     * 收藏 / 速览 / 画像共用：成功只跑一轮；空壳同会话再生成一次；
     * 最近一次仍是空壳则停（不重装、不去 CPU）；已有正文却仍解析失败则按强制档再 load 一次。
     */
    internal suspend fun <T> generateOnDeviceWithEmptyShellRecovery(
        logLabel: String,
        capability: AiCapability,
        taskType: LlmTaskRouter.TaskType,
        systemPrompt: String,
        userPrompt: String,
        maxNewTokens: Int,
        prefixCacheKey: String?,
        timeoutMs: Long = 300_000L,
        structuredJsonDecode: Boolean = false,
        isEmptyShell: (String) -> Boolean,
        parse: suspend (String) -> Result<T>,
    ): Result<T> {
        suspend fun generateOnce(): Result<String> = generateWithTimeout(
            systemPrompt,
            userPrompt,
            prefixCacheKey = prefixCacheKey,
            maxNewTokens = maxNewTokens,
            timeoutMs = timeoutMs,
            structuredJsonDecode = structuredJsonDecode,
        )
        val first = generateOnce()
        if (first.isFailure) return Result.failure(first.exceptionOrNull()!!)
        val firstRaw = first.getOrThrow()
        val firstParse = parse(firstRaw)
        if (firstParse.isSuccess) return firstParse

        val fl = router.resolveForcedLevel(capability)
        val backend = MnnNative.getLastLoadBackend()
        router.warnAndCaptureToDisk(
            "$logLabel: parse failed on first attempt, backend=$backend, " +
                "rawLen=${firstRaw.length}, rawSnippet=${firstRaw.take(300)}",
        )
        router.autoClearMmapIfGarbage(firstRaw, ModelSlot.SUMMARY)
        var cheapRetryRaw: String? = null
        if (isEmptyShell(firstRaw)) {
            Log.i(
                TAG,
                "$logLabel: empty-shell cheap retry once (no unload, no backend change) " +
                    "max=${FavoriteEmptyShellRecoveryPolicy.MAX_CHEAP_SAME_SESSION_RETRIES}",
            )
        }
        withContext(Dispatchers.IO) { MnnNative.waitForGenerationIdle() }
        MnnNative.resetLlmSession()
        router.reportPhase("生成中（重新生成）")
        val retry = generateOnce()
        if (retry.isSuccess) {
            val retryRaw = retry.getOrThrow()
            cheapRetryRaw = retryRaw
            val retryParse = parse(retryRaw)
            if (retryParse.isSuccess) return retryParse
            router.warnAndCaptureToDisk(
                "$logLabel: parse still failed after same-backend retry, backend=$backend, " +
                    "rawLen=${retryRaw.length}, rawSnippet=${retryRaw.take(300)}",
            )
            router.autoClearMmapIfGarbage(retryRaw, ModelSlot.SUMMARY)
        }
        val skipExpensiveReload = FavoriteEmptyShellRecoveryPolicy.shouldSkipExpensiveReloadAfterCheapRetry(
            firstRaw,
            cheapRetryRaw,
            isEmptyShell,
        )
        if (skipExpensiveReload) {
            Log.i(TAG, "$logLabel: skip expensive reload because latest raw is still empty-shell")
        } else if (isEmptyShell(firstRaw) && cheapRetryRaw != null) {
            Log.i(TAG, "$logLabel: cheap retry produced non-empty raw, continue forced-tier reload (no backend change)")
        }
        if (!skipExpensiveReload) {
            if (router.engine.isLoaded()) {
                // 非空壳解析失败：驻留下也必须 forceUnload，禁止仅 resetSession
                router.safeUnloadForRetry(forceUnload = true)
            }
            if (router.ensureEngineLoaded(
                    ModelSlot.SUMMARY,
                    includeDraft = false,
                    taskType = taskType,
                    forcedLevel = fl,
                    capability = capability,
                )
            ) {
                router.configureThinkingForTaskType(taskType)
                router.prepareNpuSessionBeforeStructuredGenerate()
                router.reportPhase("生成中（重新生成）")
                val reloaded = generateOnce()
                if (reloaded.isSuccess) {
                    val reloadRaw = reloaded.getOrThrow()
                    val reloadParse = parse(reloadRaw)
                    if (reloadParse.isSuccess) return reloadParse
                    router.warnAndCaptureToDisk(
                        "$logLabel: parse failed after forced-tier reload retry, " +
                            "backend=${MnnNative.getLastLoadBackend()}, rawLen=${reloadRaw.length}, " +
                            "rawSnippet=${reloadRaw.take(300)}",
                    )
                    router.autoClearMmapIfGarbage(reloadRaw, ModelSlot.SUMMARY)
                }
            }
        }
        Log.i(TAG, "$logLabel: skip CPU parse retry (forced-tier recovery stays on user backend)")
        return firstParse
    }

    /**
     * Fix 10: retry / 超时路径中安全卸载模型：先取消 + 等待 JNI 空闲，再按 [ResidencyRetryUnloadPolicy] 决定 unload 或仅 resetSession。
     */

    companion object {
        private const val TAG = "LlmTaskRouter"
    }
}
