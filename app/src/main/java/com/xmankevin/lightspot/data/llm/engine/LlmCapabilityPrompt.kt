package com.xmankevin.lightspot.data.llm.engine

import android.util.Log
import com.xmankevin.lightspot.data.llm.AiCapabilityDisabledException
import com.xmankevin.lightspot.data.llm.CloudLlmOutput
import com.xmankevin.lightspot.data.llm.CloudLlmTimeout
import com.xmankevin.lightspot.data.llm.DeepSeekCloudEngine
import com.xmankevin.lightspot.data.llm.InboxTriageDuplicateException
import com.xmankevin.lightspot.data.llm.InferenceBatchTelemetry
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.generateWithTimeout
import com.xmankevin.lightspot.data.llm.engine.resolveCloudPipelineLabelForCapability
import com.xmankevin.lightspot.data.llm.engine.resolveDeepSeekModelForCapability
import com.xmankevin.lightspot.data.llm.engine.resolveEffectiveDeepSeekKey
import com.xmankevin.lightspot.data.llm.PREFIX_CACHE_KEY_ARTICLE
import com.xmankevin.lightspot.data.llm.withInferenceContext
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class LlmCapabilityPrompt(
    private val router: LlmTaskRouter,
) {
        internal suspend fun invokeCloudLlmForCapability(
        capability: AiCapability,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
        articleLink: String? = null,
        output: CloudLlmOutput? = null,
        timeout: CloudLlmTimeout? = null,
        temperature: Float? = null,
        modelOverride: String? = null,
        jsonRetryCap: Int? = null,
    ): Result<String> {
        val key = router.resolveEffectiveDeepSeekKey()
        val model = modelOverride ?: router.resolveDeepSeekModelForCapability(capability)
        val resolvedOutput = output ?: when (capability) {
            AiCapability.ARTICLE_QUICK_READ,
            AiCapability.FAVORITE_SUMMARY,
            AiCapability.AI_USER_PROFILE,
            -> CloudLlmOutput.JSON
            else -> CloudLlmOutput.TEXT
        }
        val resolvedTimeout = timeout ?: when (capability) {
            AiCapability.ARTICLE_QUICK_READ -> CloudLlmTimeout.INSIGHT
            else -> CloudLlmTimeout.DEFAULT
        }
        val resolvedTemp = temperature ?: when {
            capability == AiCapability.ARTICLE_QUICK_READ -> 0.2f
            capability == AiCapability.FAVORITE_SUMMARY -> 0.4f
            capability == AiCapability.AI_USER_PROFILE -> 0.35f
            capability == AiCapability.HOME_INBOX_TRIAGE -> 0.2f
            capability == AiCapability.SEMANTIC_SEARCH -> 0.2f
            capability == AiCapability.TRANSLATION -> 0.3f
            capability == AiCapability.AI_TOPIC_CLASSIFY -> 0.3f
            capability == AiCapability.PODCAST -> 0.6f
            capability == AiCapability.MULTI_SUMMARY -> 0.6f
            resolvedOutput == CloudLlmOutput.JSON -> 0.2f
            else -> 0.3f
        }
        return when (resolvedOutput) {
            CloudLlmOutput.JSON -> {
                val tokens = if (capability == AiCapability.ARTICLE_QUICK_READ) {
                    maxTokens.coerceIn(128, 512)
                } else {
                    maxTokens.coerceAtLeast(1)
                }
                DeepSeekCloudEngine.chatJson(
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    apiKey = key,
                    maxTokens = tokens,
                    temperature = resolvedTemp,
                    model = model,
                    articleLink = articleLink,
                    timeout = resolvedTimeout,
                    taskLabel = capability.name.lowercase(),
                    retryCap = jsonRetryCap ?: if (capability == AiCapability.FAVORITE_SUMMARY) 576 else 768,
                )
            }
            CloudLlmOutput.TEXT -> DeepSeekCloudEngine.chatText(
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                apiKey = key,
                maxTokens = maxTokens,
                temperature = resolvedTemp,
                model = model,
                timeout = resolvedTimeout,
            )
        }
    }

    internal suspend fun runCapabilityPrompt(
        capability: AiCapability,
        taskLabel: String,
        userPrompt: String,
        articleTitle: String? = null,
        articleLink: String? = null,
        taskType: LlmTaskRouter.TaskType = LlmTaskRouter.TaskType.ARTICLE_SUMMARY,
        maxNewTokens: Int = 768,
        /** 为 false 时不向 [InferenceTaskCoordinator] / 云端队列上报（如 [AiCapability.AI_USER_PROFILE] 由 Scheduler 单卡表示）。 */
        reportToInferenceTaskList: Boolean = true,
        /** 端侧 [generateWithTimeout] 上限（毫秒）；null 用默认 300s。大批量 AI 分流等需放宽墙钟上限。 */
        generateTimeoutMs: Long? = null,
    ): Result<String> {
        if (router.isCapabilityDisabled(capability)) {
            Log.i(TAG, "runCapabilityPrompt: skipped DISABLED capability=$capability")
            return Result.failure(AiCapabilityDisabledException())
        }
        val useOnDevice = router.willUseOnDeviceForCapability(capability)
        val systemPrompt = "你是资讯阅读助手。请根据输入直接输出结果，禁止输出思考过程。${LlmTaskRouter.NO_THINK}"
        if (useOnDevice) {
            suspend fun executeOnDevice(): Result<String> {
                val fl = router.resolveForcedLevel(capability)
                val loaded = router.ensureEngineLoaded(
                    ModelSlot.SUMMARY,
                    includeDraft = false,
                    taskType = taskType,
                    forcedLevel = fl,
                    capability = capability,
                ) || router.ensureEngineLoaded(
                    ModelSlot.SUMMARY,
                    includeDraft = false,
                    taskType = taskType,
                    forcedLevel = fl,
                )
                if (!loaded) {
                    return Result.failure(RuntimeException("主模型已部署但加载失败，请从设置中重新部署或重试"))
                }
                router.setDraftLengthForTaskType(taskType)
                router.configureThinkingForTaskType(taskType)
                val wallMs = generateTimeoutMs ?: 300_000L
                return router.generateWithTimeout(
                    systemPrompt,
                    userPrompt,
                    prefixCacheKey = PREFIX_CACHE_KEY_ARTICLE,
                    maxNewTokens = maxNewTokens,
                    timeoutMs = wallMs,
                )
            }
            if (reportToInferenceTaskList) {
                // 与翻译/播客/收藏等一致：端侧 JNI 必须经 OnDeviceTaskQueue 单线程执行；协调器入队/开始/完成由队列 worker 统一回调。
                return try {
                    router.runtime.onDeviceTaskQueue.run(
                        slot = ModelSlot.SUMMARY,
                        taskType = taskLabel,
                        isBackgroundBatch = false,
                        articleTitle = articleTitle,
                        articleLink = articleLink,
                    ) {
                        executeOnDevice()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: InboxTriageDuplicateException) {
                    Result.failure(e)
                } catch (e: RuntimeException) {
                    if (e.message == "推理任务入队被拒绝") {
                        Result.failure(e)
                    } else {
                        throw e
                    }
                }
            }
            // 批量 AI 速览 / AI 画像等不上报协调器时：若挂 batch taskId 则走前台队列串行，否则仍用后台 batch 槽。
            val batchTaskId = InferenceBatchTelemetry.currentTaskId()
            return if (batchTaskId != null) {
                router.runtime.onDeviceTaskQueue.run(
                    slot = ModelSlot.SUMMARY,
                    taskType = taskLabel,
                    isBackgroundBatch = false,
                    articleTitle = articleTitle,
                    articleLink = articleLink,
                    taskIdOverride = batchTaskId,
                    externalCoordinatorLifecycle = true,
                ) {
                    executeOnDevice()
                }
            } else {
                router.runtime.onDeviceTaskQueue.run(
                    slot = ModelSlot.SUMMARY,
                    taskType = taskLabel,
                    isBackgroundBatch = true,
                    articleTitle = articleTitle,
                    articleLink = articleLink,
                ) {
                    executeOnDevice()
                }
            }
        }
        val cloudMaxTokens = when (capability) {
            // AI 速览云端：V4 Pro 在复杂正文 + 读者上下文下，320 容易触发 length 截断导致 JSON 不完整。
            AiCapability.ARTICLE_QUICK_READ -> maxNewTokens.coerceIn(256, 512)
            // 首页 AI 分流：输出为「每条一行」，条数多时须放大上限，否则截断导致大量条目未分类。
            AiCapability.HOME_INBOX_TRIAGE -> maxNewTokens.coerceIn(512, 262_144)
            else -> maxNewTokens.coerceIn(256, 4096)
        }
        if (!reportToInferenceTaskList) {
            val batchTaskId = InferenceBatchTelemetry.currentTaskId()
            val coordinator = router.progressReporter as? InferenceTaskCoordinator
            if (batchTaskId != null) {
                if (coordinator != null &&
                    router.foregroundTaskExecutor != null &&
                    !coordinator.holdsForegroundLease(batchTaskId)
                ) {
                    val inQueue = (coordinator.queueState.value.runningTasks + coordinator.queueState.value.queuedTasks)
                        .any { it.taskId == batchTaskId }
                    if (inQueue) {
                        router.foregroundTaskExecutor.ensureTurnOrHeld(batchTaskId, "准备中")
                    }
                }
                return withInferenceContext(batchTaskId) {
                    withContext(Dispatchers.IO) {
                        invokeCloudLlmForCapability(
                            capability,
                            systemPrompt,
                            userPrompt,
                            cloudMaxTokens,
                            articleLink = articleLink,
                        )
                    }
                }
            }
            val contextTaskId = router.getCurrentTaskId()
            return if (contextTaskId != null && router.foregroundTaskExecutor != null) {
                router.foregroundTaskExecutor.runWithLease(contextTaskId, "请求中") {
                    withContext(Dispatchers.IO) {
                        invokeCloudLlmForCapability(
                            capability,
                            systemPrompt,
                            userPrompt,
                            cloudMaxTokens,
                            articleLink = articleLink,
                        )
                    }
                }
            } else {
                router.reportCloudTask(
                    taskLabel,
                    articleTitle = articleTitle,
                    articleLink = articleLink,
                    cloudPipelineDescription = router.resolveCloudPipelineLabelForCapability(capability),
                ) {
                    withContext(Dispatchers.IO) {
                        invokeCloudLlmForCapability(
                            capability,
                            systemPrompt,
                            userPrompt,
                            cloudMaxTokens,
                            articleLink = articleLink,
                        )
                    }
                }
            }
        }
        return router.reportCloudTask(
            taskLabel,
            articleTitle = articleTitle,
            articleLink = articleLink,
            cloudPipelineDescription = router.resolveCloudPipelineLabelForCapability(capability),
        ) {
            withContext(Dispatchers.IO) {
                invokeCloudLlmForCapability(capability, systemPrompt, userPrompt, cloudMaxTokens, articleLink = articleLink)
            }
        }
    }


    companion object {
        private const val TAG = "LlmTaskRouter"
    }
}
