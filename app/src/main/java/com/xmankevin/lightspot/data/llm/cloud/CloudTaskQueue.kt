package com.xmankevin.lightspot.data.llm.cloud

import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.data.llm.FavoriteSummaryDuplicateException
import com.xmankevin.lightspot.data.llm.ForegroundTaskExecutor
import com.xmankevin.lightspot.data.llm.InboxTriageDuplicateException
import com.xmankevin.lightspot.data.llm.InferenceBatchTelemetry
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.inference.InferenceDiskLog
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
import com.xmankevin.lightspot.data.llm.policy.InferenceEnqueuePolicy
import com.xmankevin.lightspot.data.llm.shouldDeferCoordinatorCompletionForBatch
import com.xmankevin.lightspot.data.llm.withInferenceContext
import com.xmankevin.lightspot.data.llm.inference.taskFailed
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class CloudTaskItem(
    val taskId: String,
    val taskType: String,
    val run: suspend () -> Unit,
    val onSkipped: (() -> Unit)? = null,
)

/**
 * 云端 LLM 串行队列：main 优先、主题分类入 tail、跨任务 3 秒冷却。
 * 租约走 [ForegroundTaskExecutor]；Router 只转发 [reportCloudTask] / [cancelCloudTask]。
 */
class CloudTaskQueue(
    private val cloudTaskScope: CoroutineScope?,
    private val foregroundTaskExecutor: ForegroundTaskExecutor?,
    private val coordinatorProvider: () -> InferenceTaskCoordinator?,
    private val onKeepAlive: () -> Unit,
    private val onCancelPendingIdleUnload: () -> Unit,
    private val nowElapsed: () -> Long = { SystemClock.elapsedRealtime() },
    private val workerDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    companion object {
        const val CLOUD_COOLDOWN_MS = 3_000L
        private const val TAG = "CloudTaskQueue"
    }

    private val cloudTaskMutex = Mutex()
    private val lastCloudTaskCompletedAt = AtomicLong(0L)
    private val cloudMainChannel = Channel<CloudTaskItem>(Channel.UNLIMITED)
    private val cloudTailChannel = Channel<CloudTaskItem>(Channel.UNLIMITED)
    private val cloudTaskCount = AtomicInteger(0)
    private val cloudJobByTaskId = ConcurrentHashMap<String, kotlinx.coroutines.Job>()
    private val cloudCancelledTaskIds = Collections.synchronizedSet(mutableSetOf<String>())

    val pendingCount: Int get() = cloudTaskCount.get()

    init {
        cloudTaskScope?.launch(workerDispatcher) {
            while (isActive) {
                val item = cloudMainChannel.tryReceive().getOrNull()
                    ?: cloudTailChannel.tryReceive().getOrNull()
                    ?: select {
                        cloudMainChannel.onReceive { it }
                        cloudTailChannel.onReceive { it }
                    }
                if (cloudCancelledTaskIds.remove(item.taskId)) {
                    cloudTaskCount.decrementAndGet()
                    item.onSkipped?.invoke()
                    continue
                }
                onKeepAlive()
                val job = launch(workerDispatcher) { item.run() }
                cloudJobByTaskId[item.taskId] = job
                try {
                    job.join()
                } finally {
                    cloudJobByTaskId.remove(item.taskId)
                    cloudTaskCount.decrementAndGet()
                    onKeepAlive()
                    runCatching {
                        com.xmankevin.lightspot.data.llm.orchestration.DeferredBackgroundWorkResume
                            .notifyInferenceWorkStateChanged("cloud-queue-task-end")
                    }
                }
            }
        }
    }

    fun cancelCloudTask(taskId: String) {
        cloudCancelledTaskIds.add(taskId)
        cloudJobByTaskId.remove(taskId)?.cancel()
    }

    suspend fun <T> reportCloudTask(
        taskType: String,
        articleTitle: String? = null,
        articleLink: String? = null,
        taskIdOverride: String? = null,
        cloudPipelineDescription: String? = null,
        block: suspend () -> Result<T>,
    ): Result<T> {
        val coordinator = coordinatorProvider() ?: return block()
        val taskId = taskIdOverride ?: UUID.randomUUID().toString()
        val currentState = coordinator.queueState.value
        val cloudPending = (currentState.runningTasks + currentState.queuedTasks).count { it.backend.contains("云端") }
        val appendToEnd = InferenceEnqueuePolicy.appendToCloudTail(taskType)
        if (!coordinator.taskEnqueued(taskId, taskType, "云端", cloudPending, articleTitle, articleLink, appendToEnd = appendToEnd)) {
            val snapAfterReject = coordinator.queueState.value
            val alreadyTracked = (snapAfterReject.runningTasks + snapAfterReject.queuedTasks).any { it.taskId == taskId }
            if (alreadyTracked) {
                Log.d(TAG, "reportCloudTask: taskId=$taskId already registered, skip duplicate enqueue")
            } else {
                if (taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE) {
                    Log.w(TAG, "reportCloudTask: duplicate $taskType, skip enqueue")
                    return Result.failure(InboxTriageDuplicateException())
                }
                if (InferenceTaskCoordinator.isFavoriteSummaryTaskType(taskType)) {
                    Log.w(TAG, "reportCloudTask: duplicate favorite summary taskType=$taskType link=$articleLink, skip enqueue")
                    return Result.failure(FavoriteSummaryDuplicateException())
                }
                Log.w(TAG, "reportCloudTask: enqueue rejected and taskId=$taskId not in coordinator state")
                return Result.failure(RuntimeException("推理任务入队被拒绝"))
            }
        }

        val deferred = CompletableDeferred<Result<T>>()
        val fallbackCloudPipelineDesc = cloudPipelineDescription
            ?: CloudPipelineLabel.fallbackPipelineForTaskType(taskType)
        val runOne: suspend () -> Unit = {
            try {
                deferred.complete(
                    executeQueued(
                        coordinator = coordinator,
                        taskId = taskId,
                        taskType = taskType,
                        fallbackCloudPipelineDesc = fallbackCloudPipelineDesc,
                        skipPipelineIfSpecific = true,
                        block = block,
                    ),
                )
            } catch (e: CancellationException) {
                deferred.complete(Result.failure(e))
                throw e
            } catch (e: Throwable) {
                deferred.completeExceptionally(e)
            }
        }
        val onSkipped: () -> Unit = { deferred.complete(Result.failure(CancellationException("Cancelled by user"))) }
        val item = CloudTaskItem(taskId, taskType, runOne, onSkipped)

        if (cloudTaskScope != null) {
            cloudTaskCount.incrementAndGet()
            if (appendToEnd) cloudTailChannel.send(item) else cloudMainChannel.send(item)
            onKeepAlive()
            return deferred.await()
        }

        return cloudTaskMutex.withLock {
            onKeepAlive()
            try {
                executeQueued(
                    coordinator = coordinator,
                    taskId = taskId,
                    taskType = taskType,
                    fallbackCloudPipelineDesc = fallbackCloudPipelineDesc,
                    skipPipelineIfSpecific = false,
                    block = block,
                )
            } finally {
                onKeepAlive()
            }
        }
    }

    private suspend fun <T> executeQueued(
        coordinator: InferenceTaskCoordinator,
        taskId: String,
        taskType: String,
        fallbackCloudPipelineDesc: String,
        skipPipelineIfSpecific: Boolean,
        block: suspend () -> Result<T>,
    ): Result<T> {
        foregroundTaskExecutor?.ensureTurnOrHeld(taskId, "准备中")
        onCancelPendingIdleUnload()
        applyCooldown(coordinator, taskId)
        coordinator.taskStarted(taskId, "请求中")
        val existingTask = coordinator.queueState.value.runningTasks.firstOrNull { it.taskId == taskId }
            ?: coordinator.queueState.value.queuedTasks.firstOrNull { it.taskId == taskId }
        val cloudRunModeLabel = if (InferenceBackendLabels.isHybridBackend(existingTask?.backend.orEmpty())) {
            InferenceBackendLabels.HYBRID_BACKEND
        } else {
            "云端"
        }
        val hasSpecificPipeline = !CloudPipelineLabel.isPlaceholderOrUnset(existingTask?.pipelineDescription)
        if (!skipPipelineIfSpecific || !hasSpecificPipeline) {
            coordinator.updateModelPipeline(taskId, cloudRunModeLabel, fallbackCloudPipelineDesc)
        }
        return try {
            val batchTelemetryId = InferenceBatchTelemetry.taskIdFromContext(coroutineContext)
                ?.takeIf { it.isNotBlank() }
            val metricsTaskId = batchTelemetryId ?: taskId
            val result = withInferenceContext(metricsTaskId) { block() }
            if (result.isSuccess) {
                if (!shouldDeferCoordinatorCompletionForBatch(taskType)) {
                    coordinator.taskCompleted(taskId)
                }
            } else {
                val err = result.exceptionOrNull()
                if (err is CancellationException) {
                    if (!shouldDeferCoordinatorCompletionForBatch(taskType)) {
                        coordinator.taskCancelled(taskId)
                    }
                } else {
                    err?.let { e ->
                        val msg = "reportCloudTask failed: taskType=$taskType error=${e.message}"
                        Log.w(TAG, msg, e)
                        InferenceDiskLog.mirror(Log.WARN, TAG, msg)
                    }
                    val reason = CloudCredentialFailurePolicy.userFacingOrNull(err)
                        ?: err?.message?.takeIf { it.isNotBlank() }?.take(160)
                    coordinator.taskFailed(taskId, failureReason = reason)
                }
            }
            lastCloudTaskCompletedAt.set(nowElapsed())
            result
        } catch (e: CancellationException) {
            if (!shouldDeferCoordinatorCompletionForBatch(taskType)) {
                coordinator.taskCancelled(taskId)
            }
            lastCloudTaskCompletedAt.set(nowElapsed())
            throw e
        } catch (e: Throwable) {
            val reason = CloudCredentialFailurePolicy.userFacingOrNull(e)
                ?: e.message?.takeIf { it.isNotBlank() }?.take(160)
            coordinator.taskFailed(taskId, failureReason = reason)
            lastCloudTaskCompletedAt.set(nowElapsed())
            throw e
        }
    }

    private suspend fun applyCooldown(coordinator: InferenceTaskCoordinator, taskId: String) {
        val now = nowElapsed()
        val last = lastCloudTaskCompletedAt.get()
        if (last <= 0L || now - last >= CLOUD_COOLDOWN_MS) return
        var remaining = CLOUD_COOLDOWN_MS - (now - last)
        val bufferStart = System.currentTimeMillis()
        val secs = ((remaining + 999) / 1000).toInt().coerceAtLeast(1)
        coordinator.taskStarted(taskId, "缓冲中⋯$secs 秒")
        for (s in secs - 1 downTo 1) {
            delay(1000L)
            remaining -= 1000L
            coordinator.updatePhase(taskId, "缓冲中⋯$s 秒")
        }
        delay(remaining.coerceAtLeast(0))
        val bufferMs = (System.currentTimeMillis() - bufferStart).coerceAtLeast(1L)
        coordinator.recordStage(taskId, "cloud_buffer", "云端缓冲", bufferMs)
    }
}
