package com.xmankevin.lightspot.data.llm.aiprofile
import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.insight.profile.AiProfilePendingChanges
import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.insight.profile.resolveAiProfileTriggerAfterClassification
import com.xmankevin.lightspot.data.insight.profile.resolveAiProfileTriggerAfterNiConsolidation
import com.xmankevin.lightspot.data.insight.profile.resolveDailyBeforeInboxTriageTrigger
import com.xmankevin.lightspot.data.insight.profile.shouldSkipAiProfileRefresh
import com.xmankevin.lightspot.data.insight.profile.toPendingDelta
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.AiProfileDebounceTier
import com.xmankevin.lightspot.data.prefs.AiProfileSettingsSnapshot
import com.xmankevin.lightspot.data.prefs.isProfileRefreshCapExempt
import com.xmankevin.lightspot.data.prefs.shouldBlockAutoProfileRefreshForSettings
import com.xmankevin.lightspot.data.remote.DeepSeekModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicReference
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.ForegroundTaskExecutor
import com.xmankevin.lightspot.data.llm.InferenceBatchTelemetry
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVectorizationHistoryWriter
import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskExecutionLogCapture
import com.xmankevin.lightspot.data.llm.inference.taskFailed
private const val TAG = "LightSpot/AiProfileScheduler"
private const val DEBOUNCE_MS = 30_000L
/** 同一批 pending 连续失败上限：达到后丢弃，避免确定性失败靠 resume 反复重试烧 token。 */
private const val MAX_CONSECUTIVE_RUN_FAILURES = 2
class AiProfileScheduler(
    private val foregroundTaskExecutor: ForegroundTaskExecutor,
    private val runnerFactory: () -> AiProfileRunner = { AiProfileRunner(AiProfileGraph.require().llmTaskRouter) },
    internal val debounceMs: Long = DEBOUNCE_MS,
    internal val scopeProvider: () -> CoroutineScope = { AiProfileGraph.require().appScope },
    /** 单测注入：非 null 时跳过 suspend 能力检查。 */
    internal val isProfileCapabilityDisabledSync: (() -> Boolean)? = null,
    internal val canStartRunCheck: ((AiProfileRefreshTrigger) -> Boolean)? = null,
    /** 单测注入：非 null 时跳过真实 Runner / 前台状态写入。 */
    internal val testExecuteRun: (suspend (AiProfileRefreshTrigger) -> Boolean)? = null,
    /** 单测注入：非 null 时覆盖 [shouldSkipProfileRefresh] 的 DataStore 判定。 */
    internal val testShouldSkipProfileRefresh: (suspend (AiProfileRefreshTrigger) -> Boolean)? = null,
    /** 画像刷新频率设置；null 时使用 [debounceMs] 构造参数。 */
    internal val settingsProvider: (suspend () -> AiProfileSettingsSnapshot)? = null,
    /** 每日 cap 触顶时回调（UI 提示）。 */
    internal val onDailyCapReached: (() -> Unit)? = null,
    /** 成功完成一次计入 cap 的自动增量刷新后回调。 */
    internal val onAutoIncrementRecorded: (suspend () -> Unit)? = null,
) {
    private val runtime get() = AiProfileGraph.require()
    private val debounceJob = AtomicReference<Job?>(null)
    /** 等待启动的下一次推理（debounce 窗口内合并）。 */
    private val pendingBeforeRun = AtomicReference(AiProfilePendingChanges())
    /** 当前推理进行中到达的变更；完成后合回 [pendingBeforeRun] 走统一防抖，禁止立即补跑连发。 */
    private val deferredDuringRun = AtomicReference(AiProfilePendingChanges())
    private val runMutex = Mutex()
    private var activeRunJob: Job? = null
    private var consecutiveRunFailures: Int = 0
    @Volatile
    private var activeForegroundTaskId: String? = null

    /** 每日首次分流前：skip debounce，同步 await 画像刷新（无变化则跳过）。 */
    suspend fun runSynchronouslyBeforeInboxTriage(foregroundTaskId: String? = null): Boolean {
        if (isProfileDisabled()) return false
        debounceJob.get()?.cancel()
        debounceJob.set(null)
        return runMutex.withLock {
            activeRunJob?.join()
            activeRunJob = null
            val profile = runtime.aiUserProfileDataStore.getProfile()
            // 先取出 pending：trigger 已代表其全部内容，运行成功后即视为消费，
            // 否则残留 pending 会在下一次 debounce/resume 再触发一次重复运行。
            val pending = pendingBeforeRun.getAndSet(AiProfilePendingChanges())
            val trigger = resolveDailyBeforeInboxTriageTrigger(profile, pending) ?: return@withLock false
            if (!checkCanStartRun(trigger)) {
                pendingBeforeRun.updateAndGet { it.merge(pending) }
                return@withLock false
            }
            if (shouldSkipAiProfileRefresh(trigger, profile)) {
                if (trigger == AiProfileRefreshTrigger.IncrementalReadingFacts) {
                    clearReadingFactsPending()
                }
                return@withLock false
            }
            if (trigger == AiProfileRefreshTrigger.IncrementalReadingFacts) {
                clearReadingFactsPending()
            }
            val success = executeSingleRun(trigger, foregroundTaskId = foregroundTaskId)
            if (success) {
                mergeDeferredIntoPending()
                if (!pendingBeforeRun.get().isEmpty) scheduleDebounceOnly()
            } else {
                pendingBeforeRun.updateAndGet { it.merge(pending) }
            }
            success
        }
    }

    /**
     * 构建分流链中的 AI 画像任务状态（**不入队**）；由 [InferenceTaskCoordinator.enqueueHomeInboxDependencyChain] 与分流/速览一并写入。
     * 真正执行复用同一 [InferenceTaskState.taskId]（见 [runSynchronouslyBeforeInboxTriage]）。
     */
    suspend fun buildForegroundTaskStateForTriage(): InferenceTaskState? {
        if (isProfileDisabled()) return null
        val profile = runtime.aiUserProfileDataStore.getProfile()
        val pending = pendingBeforeRun.get()
        val trigger = resolveDailyBeforeInboxTriageTrigger(profile, pending) ?: return null
        if (!checkCanStartRun(trigger)) return null
        if (shouldSkipAiProfileRefresh(trigger, profile)) return null
        val state = buildAiProfileTriageForegroundTaskState(runtime, trigger)
        activeForegroundTaskId = state.taskId
        return state
    }

    private fun clearReadingFactsPending() {
        pendingBeforeRun.updateAndGet { it.copy(readingFactsSide = false) }
        deferredDuringRun.updateAndGet { it.copy(readingFactsSide = false) }
    }

    /** NI 向量整理完成后：默认增量刷新画像；仅清理后 pending 全量时走 [AfterCleanup]。 */
    suspend fun enqueueAfterNiConsolidation() {
        val ds = runtime.aiUserProfileDataStore
        val pending = ds.getPendingFullRefreshAfterCleanup()
        val trigger = resolveAiProfileTriggerAfterNiConsolidation(pending)
        if (pending) {
            ds.consumePendingFullRefreshAfterCleanup()
        }
        enqueueAiProfileRefresh(trigger)
    }

    /** M2：手动全量重算，跳过 debounce 立即执行。 */
    fun enqueueManualProfileRefresh() {
        debounceJob.get()?.cancel()
        debounceJob.set(null)
        pendingBeforeRun.set(
            AiProfilePendingChanges(fullRebuild = AiProfileRefreshTrigger.ManualRefresh),
        )
        scopeProvider().launch {
            if (isProfileDisabled()) return@launch
            flushPendingBeforeRun()
        }
    }

    suspend fun enqueueAfterTopicClassification() {
        val ds = runtime.aiUserProfileDataStore
        val pendingCleanup = ds.getPendingFullRefreshAfterCleanup()
        val profile = ds.getProfile()
        val trigger = resolveAiProfileTriggerAfterClassification(
            profile = profile,
            pendingFullRefreshAfterCleanup = pendingCleanup,
        )
        if (pendingCleanup) {
            ds.consumePendingFullRefreshAfterCleanup()
        }
        enqueueAiProfileRefresh(trigger)
    }

    fun enqueueAiProfileRefresh(trigger: AiProfileRefreshTrigger) {
        if (trigger == AiProfileRefreshTrigger.IncrementalReadingFacts) {
            scopeProvider().launch {
                val profile = runtime.aiUserProfileDataStore.getProfile()
                if (shouldSkipAiProfileRefresh(trigger, profile)) {
                    clearReadingFactsPending()
                    return@launch
                }
                enqueueAiProfileRefreshInternal(trigger)
            }
            return
        }
        enqueueAiProfileRefreshInternal(trigger)
    }

    /** 单测：绕过阅读事实 enqueue 的异步 gate，直接 merge + debounce。 */
    internal fun enqueueAiProfileRefreshInternalForTest(trigger: AiProfileRefreshTrigger) {
        enqueueAiProfileRefreshInternal(trigger)
    }

    private fun enqueueAiProfileRefreshInternal(trigger: AiProfileRefreshTrigger) {
        mergePending(trigger)
        if (activeRunJob?.isActive == true) {
            return
        }
        debounceJob.get()?.cancel()
        debounceJob.set(
            scopeProvider().launch {
                if (isProfileDisabled()) {
                    return@launch
                }
                val settings = resolveSettings()
                if (
                    !trigger.isProfileRefreshCapExempt() &&
                    settings.debounceTier == AiProfileDebounceTier.MANUAL_ONLY
                ) {
                    return@launch
                }
                delay(effectiveDebounceMs(settings))
                flushPendingBeforeRun()
            },
        )
    }

    /** M4：能力从「不运行」恢复且仍有排队变更时，重新启动 debounce（不丢 pending）。 */
    fun resumePendingIfAny() {
        if (!hasPendingWork()) return
        if (activeRunJob?.isActive == true) return
        if (debounceJob.get()?.isActive == true) return
        scopeProvider().launch {
            if (isProfileDisabled()) return@launch
            scheduleDebounceOnly()
        }
    }

    /** [ForegroundWorkResumeProvider] / 统一续跑：debounce 窗口或运行中 defer 是否仍有待合并变更。 */
    fun hasPendingWork(): Boolean =
        !pendingBeforeRun.get().isEmpty || !deferredDuringRun.get().isEmpty

    /** 数据清理或推理列表取消：停止当前画像推理并复位前台卡片（由 worker finally 统一 taskCancelled）。 */
    suspend fun cancelRunningFromCleanup() {
        debounceJob.get()?.cancel()
        debounceJob.set(null)
        pendingBeforeRun.set(AiProfilePendingChanges())
        deferredDuringRun.set(AiProfilePendingChanges())
        consecutiveRunFailures = 0
        val batchId = activeForegroundTaskId
        batchId?.let { id ->
            runtime.onDeviceTaskQueue.cancelTask(id)
            runtime.llmTaskRouter.cancelCloudTask(id)
        }
        activeRunJob?.cancel()
        activeRunJob?.join()
        activeRunJob = null
    }

    private fun mergePending(trigger: AiProfileRefreshTrigger) {
        val delta = trigger.toPendingDelta()
        if (activeRunJob?.isActive == true) {
            deferredDuringRun.updateAndGet { it.merge(delta) }
        } else {
            pendingBeforeRun.updateAndGet { it.merge(delta) }
        }
    }

    private suspend fun flushPendingBeforeRun() {
        debounceJob.set(null)
        runMutex.withLock {
            if (activeRunJob?.isActive == true) return@withLock
            drainPendingBeforeRun()
        }
    }

    private suspend fun drainPendingBeforeRun() {
        while (true) {
            if (activeRunJob?.isActive == true) return
            val changes = pendingBeforeRun.getAndSet(AiProfilePendingChanges())
            if (changes.isEmpty) return
            val trigger = changes.toTrigger() ?: continue
            if (!checkCanStartRun(trigger)) {
                pendingBeforeRun.updateAndGet { it.merge(changes) }
                scheduleDebounceOnly()
                return
            }
            if (shouldSkipProfileRefresh(trigger)) {
                if (trigger == AiProfileRefreshTrigger.IncrementalReadingFacts) {
                    clearReadingFactsPending()
                }
                continue
            }
            val settings = resolveSettings()
            if (shouldBlockAutoProfileRefreshForSettings(trigger, settings)) {
                onDailyCapReached?.invoke()
                pendingBeforeRun.updateAndGet { it.merge(changes) }
                return
            }
            val success = executeSingleRun(trigger)
            if (!success) {
                consecutiveRunFailures++
                if (consecutiveRunFailures >= MAX_CONSECUTIVE_RUN_FAILURES) {
                    if (BuildConfig.DEBUG) {
                        Log.w(
                            TAG,
                            "drop pending profile refresh after $consecutiveRunFailures " +
                                "consecutive failures trigger=$trigger",
                        )
                    }
                    consecutiveRunFailures = 0
                    return
                }
                pendingBeforeRun.updateAndGet { it.merge(changes) }
                return
            }
            consecutiveRunFailures = 0
            mergeDeferredIntoPending()
            if (pendingBeforeRun.get().isEmpty) return
            // 运行期间/之后到达的变更走统一防抖合并，禁止无窗口连跑；
            // 下一轮 drain 会重新过每日 cap / 仅手动档并计数。
            scheduleDebounceOnly()
            return
        }
    }

    private fun mergeDeferredIntoPending() {
        val deferred = deferredDuringRun.getAndSet(AiProfilePendingChanges())
        if (!deferred.isEmpty) {
            pendingBeforeRun.updateAndGet { it.merge(deferred) }
        }
    }

    /** 单次推理；运行期间到达的变更留在 [deferredDuringRun]，由调用方合回 pending 走统一防抖。 */
    private suspend fun executeSingleRun(
        trigger: AiProfileRefreshTrigger,
        foregroundTaskId: String? = null,
    ): Boolean {
        activeRunJob = scopeProvider().launch {
            executeRun(trigger, foregroundTaskId = foregroundTaskId)
        }
        activeRunJob?.join()
        activeRunJob = null
        val success = lastRunSucceeded
        if (!success) return false
        if (!trigger.isProfileRefreshCapExempt()) {
            onAutoIncrementRecorded?.invoke()
        }
        if (trigger == AiProfileRefreshTrigger.IncrementalReadingFacts) {
            clearReadingFactsPending()
        }
        return true
    }

    private suspend fun shouldSkipProfileRefresh(trigger: AiProfileRefreshTrigger): Boolean {
        testShouldSkipProfileRefresh?.let { return it(trigger) }
        if (testExecuteRun != null) return false
        val profile = runtime.aiUserProfileDataStore.getProfile()
        return shouldSkipAiProfileRefresh(trigger, profile)
    }

    @Volatile
    private var lastRunSucceeded: Boolean = false

    private fun scheduleDebounceOnly() {
        if (debounceJob.get()?.isActive == true) return
        debounceJob.set(
            scopeProvider().launch {
                delay(effectiveDebounceMs(resolveSettings()))
                flushPendingBeforeRun()
            },
        )
    }

    private suspend fun resolveSettings(): AiProfileSettingsSnapshot =
        settingsProvider?.invoke() ?: AiProfileSettingsSnapshot.default()

    private fun effectiveDebounceMs(settings: AiProfileSettingsSnapshot): Long =
        settingsProvider?.let { settings.debounceMs } ?: debounceMs

    private suspend fun registerForegroundTask(
        taskId: String,
        initialPhase: String,
        trigger: AiProfileRefreshTrigger,
    ): Boolean {
        if (!enqueueAiProfileForegroundTaskOnly(runtime, taskId, trigger)) return false
        foregroundTaskExecutor.awaitTurn(taskId, initialPhase)
        return true
    }

    private suspend fun executeRun(
        trigger: AiProfileRefreshTrigger,
        foregroundTaskId: String? = null,
    ) {
        if (shouldSkipProfileRefresh(trigger)) {
            lastRunSucceeded = true
            Log.i(TAG, "skip executeRun: reading facts already synced trigger=$trigger")
            dismissAiProfileChainPlaceholderIfStillQueued(runtime, foregroundTaskId)
            return
        }
        testExecuteRun?.let { hook ->
            lastRunSucceeded = hook(trigger)
            return
        }
        val taskId = foregroundTaskId ?: "ai_profile_${System.currentTimeMillis()}"
        activeForegroundTaskId = taskId
        var completedNormally = false
        var finishReason: AiProfileFinishReason? = null
        InferenceTaskExecutionLogCapture.append(taskId, Log.INFO, TAG, "start trigger=$trigger")
        try {
            val coordinator = runtime.inferenceTaskCoordinator
            val alreadyTracked = (coordinator.queueState.value.runningTasks + coordinator.queueState.value.queuedTasks)
                .any { it.taskId == taskId }
            if (!alreadyTracked) {
                if (!registerForegroundTask(taskId, "收集特征⋯", trigger)) {
                    Log.i(TAG, "executeRun skipped duplicate foreground task trigger=$trigger")
                    lastRunSucceeded = false
                    return
                }
            } else {
                foregroundTaskExecutor.awaitTurn(taskId, "收集特征⋯")
            }
            val result = InferenceBatchTelemetry.withBatchTask(taskId) {
                runnerFactory().run(trigger, foregroundTaskId = taskId)
            }
            lastRunSucceeded = result.success
            if (result.success && result.noVisibleChange) {
                Log.i(TAG, "executeRun no visible profile change trigger=$trigger, still write history")
            }
            BackgroundPreVectorizationHistoryWriter.flushAiUserProfileRun(
                durationMs = result.durationMs.coerceAtLeast(1L),
                usedCloud = result.usedCloud,
                stageCollectMs = result.stageCollectMs,
                stageNiMs = result.stageNiMs,
                stageLlmMs = result.stageLlmMs,
                captureTaskId = taskId,
                success = result.success,
                profileBefore = result.profileBefore,
                profileAfter = if (result.success) result.profile else null,
                cloudPipelineDescription = result.cloudPipelineDescription,
            )
            if (result.success) {
                runtime.inferenceTaskCoordinator.taskCompleted(taskId)
            } else {
                runtime.inferenceTaskCoordinator.taskFailed(taskId)
            }
            completedNormally = true
        } catch (e: CancellationException) {
            lastRunSucceeded = false
            finishReason = AiProfileFinishReason.Cancelled
            throw e
        } catch (e: Exception) {
            lastRunSucceeded = false
            finishReason = AiProfileFinishReason.Failed
            Log.e(TAG, "executeRun failed", e)
            val durationMs = 1L
            val usedCloud = !runtime.llmTaskRouter.willUseOnDeviceForCapability(AiCapability.AI_USER_PROFILE)
            BackgroundPreVectorizationHistoryWriter.flushAiUserProfileRun(
                durationMs = durationMs,
                usedCloud = usedCloud,
                stageCollectMs = 0L,
                stageNiMs = 0L,
                stageLlmMs = 0L,
                captureTaskId = taskId,
                success = false,
                cloudPipelineDescription = if (usedCloud) {
                    DeepSeekModel.displayNameForAiProfileCloudRefresh(trigger)
                } else {
                    null
                },
            )
            runtime.inferenceTaskCoordinator.taskFailed(taskId)
            completedNormally = true
        } finally {
            activeForegroundTaskId = null
            if (!completedNormally) {
                when (finishReason) {
                    AiProfileFinishReason.Cancelled ->
                        runtime.inferenceTaskCoordinator.taskCancelled(taskId)
                    AiProfileFinishReason.Failed ->
                        runtime.inferenceTaskCoordinator.taskFailed(taskId)
                    null -> Unit
                }
            }
        }
    }

    private enum class AiProfileFinishReason { Cancelled, Failed }

    private suspend fun isProfileDisabled(): Boolean =
        isProfileCapabilityDisabledSync?.invoke()
            ?: runtime.llmTaskRouter.isCapabilityDisabled(AiCapability.AI_USER_PROFILE)

    private fun checkCanStartRun(trigger: AiProfileRefreshTrigger): Boolean =
        canStartRunCheck?.invoke(trigger) ?: canStartRun(trigger)

    private fun canStartRun(trigger: AiProfileRefreshTrigger): Boolean {
        val state = runtime.backgroundPreVectorizationState.value
        if (state.notInterestedVectors.status == BackgroundPreVectorizationStatus.Running) {
            return false
        }
        return true
    }
}
