package com.xmankevin.lightspot.data.llm
import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.data.llm.policy.InferenceEnqueuePolicy
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.InterruptedTaskDataStore
import com.xmankevin.lightspot.service.InferenceService
import com.xmankevin.lightspot.data.llm.prevec.PreVecRunMode
import com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate
import com.xmankevin.lightspot.native.MnnNative
import com.xmankevin.lightspot.data.llm.withInferenceContext
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.triage.OnDeviceTriageRunOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

import com.xmankevin.lightspot.data.llm.inference.InferenceDiskLog
import com.xmankevin.lightspot.data.llm.orchestration.DeferredBackgroundWorkResume
import com.xmankevin.lightspot.data.llm.orchestration.OnDeviceTaskQueueRuntime
import com.xmankevin.lightspot.data.llm.policy.OnDeviceResumeStuckPolicy
import com.xmankevin.lightspot.data.llm.queue.OnDeviceInterruptedTaskLedger
import com.xmankevin.lightspot.data.llm.queue.waitInterInferenceGapIfNeeded
import com.xmankevin.lightspot.data.llm.residency.V14717ResidencyDebugLog
import com.xmankevin.lightspot.data.llm.translate.OnDeviceTranslateOutcome
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
import com.xmankevin.lightspot.data.llm.inference.taskFailed
/** SUMMARY 任务完成后延迟卸载的等待时间（毫秒）；缩短延迟以便更快释放内存，新任务开始前会 cancel。 */
private const val IDLE_UNLOAD_DELAY_MS = 25_000L

/**
 * 端侧模型任务队列（槽位感知）：多个摘要/翻译等端侧任务排队逐个执行。
 * 支持按 [ModelSlot] 分组批量执行，显著减少模型切换次数。
 *
 * Fix 7b: worker 运行在独立的低优先级单线程上。
 * Fix 10: 集成 ForegroundService 保活 + 取消广播支持。
 * 1.1.7: 集成 InferenceTaskCoordinator 进度上报，支持单任务取消。
 * 方案 A: SUMMARY 用后延迟卸载，仅基于空闲；scheduler(slot) 在任务 finally 中调用，新任务开始前 cancel。
 */
class OnDeviceTaskQueue(
    private val context: Context,
    private val coordinator: InferenceTaskCoordinator? = null,
    private val interruptedTaskStore: InterruptedTaskDataStore? = null,
    /**
     * SUMMARY 完成后调度的延迟卸载；[summarySucceeded] 为 true 且驻留策略要求保留模型时，调度器可跳过卸载。
     */
    private val idleUnloadScheduler: ((ModelSlot, Boolean) -> kotlinx.coroutines.Job)? = null,
    /** 为 true 时不得 stop InferenceService（后台预向量化仍占用同一前台服务）。 */
    private val shouldRetainInferenceService: () -> Boolean = { false },
    /** 本队列 start InferenceService 后回调，便于预向量化立即刷回 x/y 通知。 */
    private val onSharedInferenceServiceStarted: () -> Unit = {},
    private val foregroundTaskExecutor: ForegroundTaskExecutor? = null,
    /** 驻留开启时 onAppResumed 跳过 resetEngine（驻留期模型已加载，120s 无进度属正常空闲）。 */
    private val modelResidencyEnabled: () -> Boolean = { false }, private val runtime: OnDeviceTaskQueueRuntime? = null,
) {
    private val rt get() = runtime ?: error("OnDeviceTaskQueueRuntime 尚未装配")

    private fun persistFailureReason(task: QueuedTask, error: Throwable) {
        interruptedLedger.persistFailure(
            taskId = task.taskId,
            slot = task.slot,
            taskType = task.taskType,
            articleTitle = task.articleTitle,
            articleLink = task.articleLink,
            error = error,
        )
    }

    /** 带槽位信息和任务 ID 的排队任务。[blockWithTaskId] 非空时优先执行，便于任务内上报 pipeline（如语义搜索）。 */
    private data class QueuedTask(
        val taskId: String,
        val slot: ModelSlot,
        val taskType: String,
        val articleTitle: String?,
        val articleLink: String?,
        val isBackgroundBatch: Boolean,
        /** 为 true 时协调器生命周期由外部（如首页批量 AI 速览）管理，worker 不 taskStarted/taskCompleted。 */
        val externalCoordinatorLifecycle: Boolean = false,
        val block: suspend () -> Any?,
        val deferred: CompletableDeferred<Any?>,
        val job: kotlinx.coroutines.Job? = null,
        val blockWithTaskId: (suspend (String) -> Any?)? = null
    )

    /** 低优先级单线程：推理任务专用，避免抢占 UI 线程 CPU 时间片 */
    private val inferenceDispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "on-device-llm-worker").apply {
            priority = Thread.MIN_PRIORITY
        }
    }.asCoroutineDispatcher()

    private val scope = CoroutineScope(SupervisorJob() + inferenceDispatcher)

    /** 「已中断任务」登记 / 失败原因 / 移除，异步写 [interruptedTaskStore]。 */
    private val interruptedLedger = OnDeviceInterruptedTaskLedger(interruptedTaskStore, scope)
    private val channel = Channel<QueuedTask>(Channel.UNLIMITED)
    /** AI 搜索等插队任务优先取用，worker 优先从此 channel 取任务 */
    private val priorityChannel = Channel<QueuedTask>(Channel.UNLIMITED)
    internal val pendingCount = AtomicInteger(0)

    /** 2.4：端侧非后台任务（摘要/翻译/播客等）执行中为 true，后台任务（预向量化等）启动前需等待为 false。 */
    private val _backgroundTasksPaused = MutableStateFlow(false)
    val backgroundTasksPaused: StateFlow<Boolean> = _backgroundTasksPaused.asStateFlow()

    private fun updateBackgroundTasksPaused(paused: Boolean) {
        if (_backgroundTasksPaused.value == paused) return
        _backgroundTasksPaused.value = paused
        if (rt.isInferenceTaskCoordinatorInitialized()) {
            // 禁止在 Main（Compose 点取消）同步跑 PreVec 调度：其路径曾读 MnnNative 抢 g_llm_mutex → ANR
            scope.launch(Dispatchers.Default) {
                rt.syncPreVectorizationLaneStatusesForCurrentUi()
            }
        }
    }

    /** 取消标志（全局取消） */
    private val cancelled = AtomicBoolean(false)

    /** 当前执行的任务（用于 cancelCurrent） */
    @Volatile
    private var currentTask: QueuedTask? = null

    /** 任务 ID 到任务的映射（用于 cancelTask） */
    private val taskMap = mutableMapOf<String, QueuedTask>()

    /** 已在取消时扣过 pendingCount 的任务 ID，worker finally 中不再重复扣减 */
    private val cancelledCountAlreadyDecremented = ConcurrentHashMap.newKeySet<String>()
    /** 已拿到端侧执行权、正在调用方协程里跑的立即任务（AI 搜索）；取消时须像 [cancelCurrent] 一样通知原生层。 */
    private val immediateExecutingTaskIds = ConcurrentHashMap.newKeySet<String>()
    /** SUMMARY 完成后调度的延迟卸载 Job；新任务开始前 cancel。 */
    @Volatile
    private var idleUnloadJob: kotlinx.coroutines.Job? = null

    /** D1：应用从后台恢复且检测到任务卡死时调用，用于释放引擎（safeUnloadForRetry）。由 core/graph 装配层设置。 */
    @Volatile
    var onAppResumedStuckCallback: (() -> Unit)? = null

    init {
        scope.launch {
            // 方案 A：跨 batch 持久化——如果上一 batch 最后一个任务被取消，下一 batch 首个任务仍需等待 JNI 空闲
            var lastTaskWasCancelled = false
            /** 上一段端侧任务结束时刻（elapsedRealtime），用于「仅补足未满 3 秒」的间隔，避免空闲后仍再等满 3 秒 */
            var lastOnDeviceTaskEndedElapsed = 0L
            /** 上一批完成的任务槽位；若下一任务同槽位则取消延迟卸载，减少模型加载/卸载频次 */
            var lastCompletedSlot: ModelSlot? = null
            // 按槽位分组批量执行：优先取插队任务，再取普通队列；用 select 同时等待两路，避免阻塞在普通队列时收不到优先队任务（产品优先级：AI 搜索/摘要/翻译 > 主题分类 >> 后台预向量化）
            while (true) {
                var firstTask = priorityChannel.tryReceive().getOrNull()
                    ?: select<QueuedTask> {
                        priorityChannel.onReceive { it }
                        channel.onReceive { it }
                    }
                // 2.3 主题分类排队末尾：若取到的是主题分类且 channel 中还有非主题分类任务，将主题分类放回队尾
                if (firstTask.taskType == InferenceTaskCoordinator.TASK_TYPE_TOPIC_CLASSIFY) {
                    val next = channel.tryReceive().getOrNull()
                    if (next != null && next.taskType != InferenceTaskCoordinator.TASK_TYPE_TOPIC_CLASSIFY) {
                        channel.send(firstTask)
                        firstTask = next
                    }
                }
                if (firstTask.taskId !in taskMap) continue
                if (firstTask.slot == lastCompletedSlot) {
                    idleUnloadJob?.cancel()
                    idleUnloadJob = null
                }
                lastCompletedSlot = null
                // 收集当前批次：同 slot 的任务
                val batch = mutableListOf(firstTask)
                val deferred = mutableListOf<QueuedTask>() // 不同 slot，放回待处理
                while (true) {
                    val next = channel.tryReceive().getOrNull() ?: break
                    if (next.slot == firstTask.slot) {
                        batch.add(next)
                    } else {
                        deferred.add(next)
                    }
                }
                // 3.1 批处理 decode：isBackgroundBatch 任务靠后执行，优先用户即时等待的前台任务
                batch.sortBy { it.isBackgroundBatch }
                // 2.1 主题分类任务移到 batch 末尾，减少对摘要/翻译等即时任务的影响
                batch.sortBy { it.taskType == InferenceTaskCoordinator.TASK_TYPE_TOPIC_CLASSIFY }
                // 将不同 slot 的任务放回 channel
                for (task in deferred) {
                    channel.send(task)
                }

                // 排除已取消（cancelTask 移除出 taskMap）的任务，避免执行已取消的排队任务
                val batchFiltered = batch.filter { it.taskId in taskMap }
                if (batchFiltered.isEmpty()) continue
                for (t in batchFiltered) {
                    if (t.taskType == "AI 搜索") {
                        Log.i("LightSpot/AiSemanticSearch", "worker_picked_task taskId=${t.taskId} (before_cooldown_idle)")
                    }
                }

                // 执行当前批次（保持入队顺序）；批内第 2+ 任务跳过 3s 间隔（同槽位 batch 连续 decode）
                for ((index, task) in batchFiltered.withIndex()) {
                    val skipIdleForAiSearch = task.taskType == com.xmankevin.lightspot.data.llm.aisearch.AI_SEARCH_TASK_TYPE &&
                        !com.xmankevin.lightspot.data.llm.aisearch.interactiveSearchMayWaitForGenerationIdle()
                    if (index == 0) {
                        if (!skipIdleForAiSearch) {
                            waitInterInferenceGapIfNeeded(
                                coordinator,
                                task.taskId,
                                lastOnDeviceTaskEndedElapsed,
                                task.isBackgroundBatch,
                            )
                            if (lastOnDeviceTaskEndedElapsed > 0L) {
                                withContext(Dispatchers.IO) {
                                    MnnNative.waitForGenerationIdle(5_000L)
                                    MnnNative.resetLlmSession()
                                }
                            }
                        }
                    } else if (!skipIdleForAiSearch) {
                        withContext(Dispatchers.IO) {
                            MnnNative.waitForGenerationIdle(5_000L)
                            MnnNative.resetLlmSession()
                        }
                    }
                    lastCompletedSlot = task.slot
                    var shouldRemoveInterruptedAfterRun = false
                    try {
                        var waitSucceeded = true
                        val skipGenerationIdleWait = task.taskType == com.xmankevin.lightspot.data.llm.aisearch.AI_SEARCH_TASK_TYPE &&
                            !com.xmankevin.lightspot.data.llm.aisearch.interactiveSearchMayWaitForGenerationIdle()
                        if (skipGenerationIdleWait) {
                            waitSucceeded = true
                        } else withContext(Dispatchers.IO) {
                            val waitMs = if (lastTaskWasCancelled) 120_000L else 15_000L
                            var idle = MnnNative.waitForGenerationIdle(timeoutMs = waitMs)
                            if (!idle) {
                                android.util.Log.w("OnDeviceTaskQueue", "Previous JNI call not idle, retrying wait (timeout=${waitMs}ms)")
                                idle = MnnNative.waitForGenerationIdle(timeoutMs = 5_000L)
                            }
                            if (!idle) {
                                android.util.Log.e("OnDeviceTaskQueue", "Previous JNI call didn't complete after retry, failing task")
                                waitSucceeded = false
                            } else {
                                MnnNative.resetCancelFlag()
                            }
                        }
                        if (!waitSucceeded) {
                            task.deferred.completeExceptionally(RuntimeException("上一推理任务尚未结束，请稍后重试"))
                            if (!task.externalCoordinatorLifecycle) {
                                coordinator?.taskFailed(task.taskId)
                            }
                            lastTaskWasCancelled = false
                            lastOnDeviceTaskEndedElapsed = SystemClock.elapsedRealtime()
                            currentTask = null
                            taskMap.remove(task.taskId)
                            if (!cancelledCountAlreadyDecremented.remove(task.taskId)) {
                                if (pendingCount.decrementAndGet() <= 0) updateBackgroundTasksPaused(false)
                            }
                            continue
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("OnDeviceTaskQueue", "pre-run idle wait failed task=${task.taskId}", e)
                    }
                    lastTaskWasCancelled = false
                    idleUnloadJob?.cancel()
                    idleUnloadJob = null
                    currentTask = task
                    if (task.taskType.contains("播客")) {
                        Log.i("OnDeviceTaskQueue", "[播客-端侧] 播客任务开始执行: taskId=${task.taskId}, taskType=${task.taskType}, slot=${task.slot}")
                    }
                    if (task.externalCoordinatorLifecycle) {
                        // 卡片的入队、开工和完成由外部所有者独占（文章播客是 PodcastService）。
                        // 工人再登记一次会把已经在运行组的卡片打回排队，离开资讯页后列表就看不到。
                        if (!task.isBackgroundBatch) updateBackgroundTasksPaused(true)
                    } else if (!task.isBackgroundBatch) {
                        coordinator?.prepareForegroundTaskForLease(task.taskId)
                        val exec = foregroundTaskExecutor
                        if (exec != null) {
                            exec.ensureTurnOrHeld(task.taskId, "准备中")
                        } else {
                            coordinator?.taskStarted(task.taskId, "准备中")
                        }
                        updateBackgroundTasksPaused(true)
                    } else {
                        coordinator?.taskStarted(task.taskId, "准备中")
                    }
                    InferenceDiskLog.mirror(
                        android.util.Log.INFO,
                        "OnDeviceTaskQueue",
                        "worker_executing taskId=${task.taskId} taskType=${task.taskType} slot=${task.slot}",
                    )
                    var summaryRunSucceeded = false
                    try {
                        if (cancelled.get() || task.job?.isCancelled == true) {
                            task.deferred.completeExceptionally(CancellationException("端侧推理已取消"))
                            if (!task.externalCoordinatorLifecycle) {
                                coordinator?.taskCancelled(task.taskId)
                            }
                            shouldRemoveInterruptedAfterRun = true
                        } else {
                            val job = task.job
                            if (job == null) {
                                task.deferred.completeExceptionally(IllegalStateException("task.job is null"))
                            } else {
                                // 确认真实原因：worker 开始执行任务时打点，便于区分「未执行」与「执行后超时/无结果」
                                if (task.taskType == "AI 搜索") {
                                    Log.i("LightSpot/AiSemanticSearch", "worker_executing_task taskId=${task.taskId} taskType=${task.taskType}")
                                }
                                // 在 task.job 子协程中执行 block，使 cancelTask(taskId) 取消 job 时能中断执行
                                @Suppress("DEPRECATION")
                                val result = scope.async(job) {
                                    withInferenceContext(task.taskId) {
                                        val withId = task.blockWithTaskId
                                        if (withId != null) withId(task.taskId) else task.block()
                                    }
                                }.await()
                                task.deferred.complete(result)
                                val resultWrapper = result as? kotlin.Result<*>
                                val isFailure = resultWrapper?.isFailure == true
                                summaryRunSucceeded = task.slot == ModelSlot.SUMMARY && !isFailure
                                if (task.taskType.contains("播客")) {
                                    Log.i("OnDeviceTaskQueue", "[播客-端侧] 播客任务执行结束: taskId=${task.taskId}, success=${!isFailure}")
                                }
                                if (isFailure) {
                                    if (!task.externalCoordinatorLifecycle) {
                                        resultWrapper.exceptionOrNull()?.let { persistFailureReason(task, it) }
                                        coordinator?.taskFailed(task.taskId)
                                    }
                                } else {
                                    val bucketResult = resultWrapper?.getOrNull() as? InboxTriageBucketsResult
                                    val translateOutcome = resultWrapper?.getOrNull() as? OnDeviceTranslateOutcome
                                    val partial = bucketResult?.onDeviceRunOutcome is OnDeviceTriageRunOutcome.Partial ||
                                        translateOutcome?.partialSuccess == true
                                    // 先乐观隐藏已中断卡，再清 active，避免完成瞬间闪红「进程被杀」原因文案。
                                    if (!task.externalCoordinatorLifecycle) interruptedLedger.remove(task.taskId)
                                    if (!task.externalCoordinatorLifecycle &&
                                        !shouldDeferCoordinatorCompletionForBatch(task.taskType)
                                    ) {
                                        coordinator?.taskCompleted(task.taskId, partialSuccess = partial)
                                    }
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        lastTaskWasCancelled = true
                        task.deferred.completeExceptionally(e)
                        if (!task.externalCoordinatorLifecycle) {
                            coordinator?.taskCancelled(task.taskId)
                        }
                        shouldRemoveInterruptedAfterRun = !task.externalCoordinatorLifecycle
                        // 单任务取消后 worker 继续取下一项；worker 自身被取消时在此退出循环。
                        currentCoroutineContext().ensureActive()
                    } catch (e: Throwable) {
                        if (!task.externalCoordinatorLifecycle) {
                            persistFailureReason(task, e)
                            coordinator?.taskFailed(task.taskId)
                        }
                        task.deferred.completeExceptionally(e)
                    } finally {
                        if (!task.isBackgroundBatch && !task.externalCoordinatorLifecycle) {
                            val exec = foregroundTaskExecutor
                            val coord = coordinator
                            if (exec != null && coord != null && coord.holdsForegroundLease(task.taskId)) {
                                exec.releaseTurn(task.taskId)
                            }
                        }
                        currentTask = null
                        taskMap.remove(task.taskId)
                        if (task.slot == ModelSlot.SUMMARY) {
                            val residencyReady =
                                rt.isOnDeviceModelResidencyControllerInitialized()
                            V14717ResidencyDebugLog.emit(
                                "task_end",
                                mapOf(
                                    "taskType" to task.taskType,
                                    "taskId" to task.taskId,
                                    "slot" to task.slot.name,
                                    "summarySucceeded" to summaryRunSucceeded,
                                    "skipIdleUnload" to (
                                        residencyReady &&
                                            rt.onDeviceModelResidencyController
                                                .shouldSkipSummaryIdleUnload()
                                        ),
                                    "effective" to (
                                        residencyReady &&
                                            rt.onDeviceModelResidencyController
                                                .isCpuResidencyEffective()
                                        ),
                                    "actualBackend" to runCatching {
                                        MnnNative.getLastLoadBackend()
                                    }.getOrDefault(""),
                                    "loaded" to runCatching {
                                        MnnNative.isLoaded()
                                    }.getOrDefault(false),
                                ),
                            )
                            idleUnloadJob = idleUnloadScheduler?.invoke(task.slot, summaryRunSucceeded)
                        }
                        if (shouldRemoveInterruptedAfterRun) {
                            interruptedLedger.remove(task.taskId)
                        }
                        // 取消时已在 cancelCurrent/cancelTask 中扣减过，此处不再重复扣减
                        if (!cancelledCountAlreadyDecremented.remove(task.taskId)) {
                            val remaining = pendingCount.decrementAndGet()
                            if (remaining <= 0) {
                                updateBackgroundTasksPaused(false)
                                scope.launch(Dispatchers.Main.immediate) {
                                    rt.releaseInferenceServiceIfIdle()
                                }
                            }
                        }
                        lastOnDeviceTaskEndedElapsed = SystemClock.elapsedRealtime()
                        com.xmankevin.lightspot.core.startup.OnDeviceBackgroundQuietGate.markOnDeviceInferenceEnded()
                        DeferredBackgroundWorkResume.notifyInferenceWorkStateChanged("on-device-queue-task-end")
                    }
                }
            }
        }
    }

    /** 取消 SUMMARY 延迟卸载 Job（例如云端推理进行时），避免端侧模型被卸导致下次同档推理重复 warmup。 */
    fun cancelPendingIdleUnload() {
        idleUnloadJob?.cancel()
        idleUnloadJob = null
    }

    /**
     * 将任务加入队列并等待执行结果（带槽位信息和任务类型）。
     * 同槽位任务会被批量执行，减少模型切换。
     * @param slot 模型槽位
     * @param taskType 任务类型描述（用于 UI 展示）
     * @param isBackgroundBatch 是否为后台批量任务（静默收藏补跑、每日/每周摘要补全等）；为 true 时调度优先级较低，待 batch API 可用时可走 batch decode
     * @param articleTitle 关联文章标题（可选，用于翻译/收藏摘要等）
     * @param articleLink 关联文章链接（可选）
     * @param block 任务执行块
     *
     * 说明：端侧「AI 分流」与收藏、翻译、播客等一致，经本队列串行执行 JNI（[isBackgroundBatch]=false 时为前台端侧任务）。
     * 若 [InferenceTaskCoordinator.taskEnqueued] 返回 false 但协调器里已有相同 `taskId`（如 [com.xmankevin.lightspot.data.podcast.generation.PodcastService] 已预注册），则继续执行而不报错。
     */
    @Suppress("UNCHECKED_CAST")
    suspend fun <T> run(
        slot: ModelSlot,
        taskType: String,
        isBackgroundBatch: Boolean = false,
        articleTitle: String? = null,
        articleLink: String? = null,
        taskIdOverride: String? = null,
        /** 协调器卡片由外部整批任务管理（如首页 AI 速览 batchRecordId）；worker 不 taskStarted/taskCompleted。 */
        externalCoordinatorLifecycle: Boolean = false,
        block: suspend () -> T
    ): T {
        cancelled.set(false)
        val taskId = taskIdOverride ?: UUID.randomUUID().toString()
        val totalAfterEnqueue = pendingCount.incrementAndGet()
        val tasksAhead = totalAfterEnqueue - 1

        // 创建 Job 用于取消
        val job = kotlinx.coroutines.Job()
        val deferred = CompletableDeferred<Any?>()

        val task = QueuedTask(
            taskId = taskId,
            slot = slot,
            taskType = taskType,
            articleTitle = articleTitle,
            articleLink = articleLink,
            isBackgroundBatch = isBackgroundBatch,
            externalCoordinatorLifecycle = externalCoordinatorLifecycle,
            block = { block() as Any? },
            deferred = deferred,
            job = job
        )
        if (!externalCoordinatorLifecycle) {
            val enqueued = coordinator?.taskEnqueued(
                taskId = taskId,
                taskType = taskType,
                backend = "端侧",
                queuePosition = tasksAhead,
                articleTitle = articleTitle,
                articleLink = articleLink,
                isBackgroundBatch = isBackgroundBatch,
            ) ?: true
            if (!enqueued) {
                // PodcastService 等已用同一 taskId 调用 coordinator.taskEnqueued/taskStarted；此处再入队会因 taskId 重复失败。
                val snap = coordinator.queueState.value
                val alreadyTracked = (snap.runningTasks + snap.queuedTasks).any { it.taskId == taskId }
                if (!alreadyTracked) {
                    pendingCount.decrementAndGet()
                    if (taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE) {
                        throw InboxTriageDuplicateException()
                    }
                    if (InferenceTaskCoordinator.isFavoriteSummaryTaskType(taskType)) {
                        throw FavoriteSummaryDuplicateException()
                    }
                    throw RuntimeException("推理任务入队被拒绝")
                }
                Log.d(
                    "OnDeviceTaskQueue",
                    "run: taskId=$taskId already in coordinator, skip duplicate enqueue (e.g. podcast pre-enqueued)"
                )
            }
        }

        taskMap[taskId] = task
        if (!externalCoordinatorLifecycle) {
            interruptedLedger.markEnqueued(taskId, slot, taskType, articleTitle, articleLink)
        }

        // 必须在任何推理 block 执行前启动前台 Service，保证应用在后台时通知常驻、推理可继续跑
        startSharedInferenceServiceOnMain()

        // 上一任务 finally 里已调度延迟卸载；新 SUMMARY 任务入队时立即取消，避免「排队/冷却尚未执行 worker」窗口内已卸载导致重复全量 warmup。
        if (slot == ModelSlot.SUMMARY) cancelPendingIdleUnload()

        channel.send(task)
        return deferred.await() as T
    }

    /**
     * 与 [run] 相同，但将 [taskId] 传入 [block]，便于任务内上报 pipeline（如语义搜索历史「使用模型：Embedding → Reranker」）。
     * @param insertAtFront 为 true 时任务插队到排队首位（送入优先 channel，当前任务结束后下一个即执行）
     * @param onEnqueued 入队时回调（便于调用方记录 taskId，退出搜索时取消）
     */
    @Suppress("UNCHECKED_CAST")
    suspend fun <T> runWithTaskId(
        slot: ModelSlot,
        taskType: String,
        isBackgroundBatch: Boolean = false,
        articleTitle: String? = null,
        articleLink: String? = null,
        insertAtFront: Boolean = false,
        onEnqueued: (taskId: String) -> Unit = {},
        block: suspend (taskId: String) -> T
    ): T {
        cancelled.set(false)
        val taskId = UUID.randomUUID().toString()
        val totalAfterEnqueue = pendingCount.incrementAndGet()
        val tasksAhead = totalAfterEnqueue - 1
        val job = kotlinx.coroutines.Job()
        val deferred = CompletableDeferred<Any?>()
        val task = QueuedTask(
            taskId = taskId,
            slot = slot,
            taskType = taskType,
            articleTitle = articleTitle,
            articleLink = articleLink,
            isBackgroundBatch = isBackgroundBatch,
            block = { null },
            deferred = deferred,
            job = job,
            blockWithTaskId = { id -> block(id) as Any? }
        )
        val enqueued = coordinator?.taskEnqueued(
            taskId = taskId,
            taskType = taskType,
            backend = "端侧",
            queuePosition = tasksAhead,
            articleTitle = articleTitle,
            articleLink = articleLink,
            insertAtFront = insertAtFront,
            isBackgroundBatch = isBackgroundBatch,
        ) ?: true
        if (!enqueued) {
            val snap = coordinator.queueState.value
            val alreadyTracked = (snap.runningTasks + snap.queuedTasks).any { it.taskId == taskId }
            if (!alreadyTracked) {
                pendingCount.decrementAndGet()
                if (taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE) {
                    throw InboxTriageDuplicateException()
                }
                if (InferenceTaskCoordinator.isFavoriteSummaryTaskType(taskType)) {
                    throw FavoriteSummaryDuplicateException()
                }
                throw RuntimeException("推理任务入队被拒绝")
            }
            Log.d(
                "OnDeviceTaskQueue",
                "runWithTaskId: taskId=$taskId already in coordinator, skip duplicate enqueue"
            )
        }

        taskMap[taskId] = task
        interruptedLedger.markEnqueued(taskId, slot, taskType, articleTitle, articleLink)
        onEnqueued(taskId)
        startSharedInferenceServiceOnMain()
        if (slot == ModelSlot.SUMMARY) cancelPendingIdleUnload()
        if (insertAtFront) priorityChannel.send(task) else channel.send(task)
        return deferred.await() as T
    }

    /**
     * 立刻执行端侧 AI 搜索：不进 SUMMARY 串行工人、不等待整段生成结束。
     */
    @Suppress("UNCHECKED_CAST")
    suspend fun <T> runImmediateWithTaskId(
        slot: ModelSlot,
        taskType: String,
        articleTitle: String? = null,
        articleLink: String? = null,
        onEnqueued: (taskId: String) -> Unit = {},
        block: suspend (taskId: String) -> T,
    ): T {
        cancelled.set(false)
        val taskId = UUID.randomUUID().toString()
        pendingCount.incrementAndGet()
        val job = kotlinx.coroutines.Job()
        val deferred = CompletableDeferred<Any?>()
        val task = QueuedTask(
            taskId = taskId,
            slot = slot,
            taskType = taskType,
            articleTitle = articleTitle,
            articleLink = articleLink,
            isBackgroundBatch = false,
            block = { null },
            deferred = deferred,
            job = job,
            blockWithTaskId = { id -> block(id) as Any? },
        )
        val enqueued = coordinator?.taskEnqueued(
            taskId = taskId,
            taskType = taskType,
            backend = "端侧",
            queuePosition = 0,
            articleTitle = articleTitle,
            articleLink = articleLink,
            insertAtFront = InferenceEnqueuePolicy.insertAtFront(onDeviceImmediate = true),
            isBackgroundBatch = false,
        ) ?: true
        if (!enqueued) {
            pendingCount.decrementAndGet()
            throw RuntimeException("推理任务入队被拒绝")
        }
        taskMap[taskId] = task
        onEnqueued(taskId)
        startSharedInferenceServiceOnMain()
        coordinator?.prepareForegroundTaskForLease(taskId)
        val exec = foregroundTaskExecutor
        if (exec != null) {
            exec.ensureTurnOrHeld(taskId, "准备中")
        } else {
            coordinator?.taskStarted(taskId, "准备中")
        }
        immediateExecutingTaskIds.add(taskId)
        return try {
            val result = withInferenceContext(taskId) { block(taskId) }
            coordinator?.taskCompleted(taskId)
            result
        } catch (e: CancellationException) {
            coordinator?.taskCancelled(taskId)
            throw e
        } catch (e: Throwable) {
            coordinator?.taskFailed(taskId)
            throw e
        } finally {
            immediateExecutingTaskIds.remove(taskId)
            if (exec != null && coordinator?.holdsForegroundLease(taskId) == true) {
                exec.releaseTurn(taskId)
            }
            taskMap.remove(taskId)
            if (pendingCount.decrementAndGet() <= 0) updateBackgroundTasksPaused(false)
        }
    }

    /**
     * 播客生成任务入队：使用 SUMMARY 槽位、任务类型「播客」，获得排队、3 秒冷却与 InferenceService 前台保护。
     */
    suspend fun <T> runPodcast(
        articleTitle: String? = null,
        articleLink: String? = null,
        taskIdOverride: String? = null,
        /** 推理列表展示用，与 PodcastService 的「文章播客/每日播客/话题播客」一致 */
        taskTypeLabel: String = "播客",
        externalCoordinatorLifecycle: Boolean = false,
        block: suspend () -> T
    ): T = run(
        slot = ModelSlot.SUMMARY,
        taskType = taskTypeLabel,
        isBackgroundBatch = false,
        articleTitle = articleTitle,
        articleLink = articleLink,
        taskIdOverride = taskIdOverride,
        externalCoordinatorLifecycle = externalCoordinatorLifecycle,
        block = block
    )

    /** 兼容：无 slot 参数时默认 SUMMARY */
    @Suppress("UNCHECKED_CAST")
    suspend fun <T> run(block: suspend () -> T): T = run(ModelSlot.SUMMARY, "摘要", isBackgroundBatch = false, articleTitle = null, articleLink = null, taskIdOverride = null, block = block)

    /** 兼容：无 taskType 参数时使用默认描述 */
    @Suppress("UNCHECKED_CAST")
    suspend fun <T> run(slot: ModelSlot, block: suspend () -> T): T {
        val taskType = when (slot) {
            ModelSlot.SUMMARY -> "摘要"
            ModelSlot.EMBED -> "Embedding"
            ModelSlot.TTS -> "TTS"
        }
        return run(slot, taskType, isBackgroundBatch = false, articleTitle = null, articleLink = null, taskIdOverride = null, block = block)
    }


    /**
     * 取消当前正在执行的任务。
     * 立即扣减 pendingCount 并移出 taskMap，避免用户停止后再新增任务时仍提示「前面还有 N 个任务」。
     */
    fun cancelCurrent() {
        val task = currentTask
        if (task != null) {
            cancelledCountAlreadyDecremented.add(task.taskId)
            if (pendingCount.decrementAndGet() <= 0) updateBackgroundTasksPaused(false)
            taskMap.remove(task.taskId)
            currentTask = null
            MnnNative.requestCancelGeneration() // Fix 8: notify native layer
            task.job?.cancel()
            if (!task.externalCoordinatorLifecycle) {
                coordinator?.taskCancelled(task.taskId)
            }
            // 取消时立即从已中断任务列表中移除，避免任务被取消后仍显示在"已中断"中
            interruptedLedger.remove(task.taskId)
        }
    }

    /**
     * 取消指定任务 ID 的任务。
     * 立即扣减 pendingCount 并移出 taskMap，避免用户停止后再新增任务时仍提示「前面还有 N 个任务」。
     * @param taskId 任务 ID
     * @return true 表示任务已找到并取消，false 表示任务不存在
     */
    fun cancelTask(taskId: String): Boolean {
        val task = taskMap[taskId] ?: return false
        if (task == currentTask) {
            cancelCurrent()
            return true
        } else {
            // 排队中的任务：立即从计数与映射中移除，worker 取到该任务时仅做跳过处理；让调用方 await 抛出
            cancelledCountAlreadyDecremented.add(taskId)
            if (pendingCount.decrementAndGet() <= 0) {
                updateBackgroundTasksPaused(false)
                if (currentTask == null) {
                    rt.releaseInferenceServiceIfIdle()
                }
            }
            taskMap.remove(taskId)
            // 立即任务正在加载 / 生成（持有执行权，同时只有一个端侧任务），原生层阻塞调用须靠标志位打断。
            if (immediateExecutingTaskIds.remove(taskId)) MnnNative.requestCancelGeneration()
            task.job?.cancel()
            task.deferred.completeExceptionally(CancellationException("任务已取消"))
            if (!task.externalCoordinatorLifecycle) {
                coordinator?.taskCancelled(taskId)
            }
            // 取消时立即从已中断任务列表中移除，避免任务被取消后仍显示在"已中断"中
            interruptedLedger.remove(taskId)
            return true
        }
    }

    /**
     * 取消所有任务。
     */
    fun cancelAll() {
        cancelled.set(true)
        MnnNative.requestCancelGeneration() // Fix 8: notify native layer
        InferenceService.stop(context)
        coordinator?.clearAll()

        // 当前任务：标记为已扣减，避免 worker finally 重复扣减
        currentTask?.let { cancelledCountAlreadyDecremented.add(it.taskId) }
        currentTask?.job?.cancel()

        val tasksToCancel = taskMap.values.toList()
        val taskIdsToRemove = tasksToCancel.map { it.taskId }.toSet() + (currentTask?.taskId?.let { setOf(it) } ?: emptySet())
        taskMap.clear()
        for (task in tasksToCancel) {
            task.job?.cancel()
            task.deferred.completeExceptionally(CancellationException("端侧推理已取消"))
            if (pendingCount.decrementAndGet() <= 0) updateBackgroundTasksPaused(false)
        }

        val channelTaskIds = mutableSetOf<String>()
        while (true) {
            val task = channel.tryReceive().getOrNull() ?: break
            channelTaskIds.add(task.taskId)
            task.deferred.completeExceptionally(CancellationException("端侧推理已取消"))
            if (pendingCount.decrementAndGet() <= 0) updateBackgroundTasksPaused(false)
        }
        
        // 取消所有任务时，从已中断任务列表中移除所有相关任务
        interruptedLedger.removeAll(taskIdsToRemove + channelTaskIds)
    }

    fun isCancelled(): Boolean = cancelled.get()

    /** 是否存在阻塞 Embedding 加载的前台端侧任务（摘要/翻译等）。 */
    fun hasForegroundOnDeviceWork(): Boolean =
        backgroundTasksPaused.value && pendingCount.get() > 0

    /**
     */
    fun reconcileBackgroundTasksPausedIfStuck(): Boolean {
        if (_backgroundTasksPaused.value && pendingCount.get() <= 0) {
            Log.w("OnDeviceTaskQueue", "reconcileBackgroundTasksPausedIfStuck: reset paused=true with pendingCount=0")
            updateBackgroundTasksPaused(false)
            return true
        }
        return false
    }

    /**
     * D1：应用从后台恢复到前台时调用。生成类任务若超过进度阈值则判定卡死并卸引擎。
     * OpenCL 分块冷编译等长 JNI 不得按「无 phase」误杀，判定见 [OnDeviceResumeStuckPolicy]。
     */
    fun onAppResumed() {
        val task = currentTask
        val lastProgress = coordinator?.getLastProgressUpdateMs() ?: 0L
        val nowMs = System.currentTimeMillis()
        val decision = OnDeviceResumeStuckPolicy.decide(
            residencyEnabled = modelResidencyEnabled(),
            taskType = task?.taskType,
            lastProgressUpdateMs = lastProgress,
            nowMs = nowMs,
        )
        if (!OnDeviceResumeStuckPolicy.shouldCancelCurrent(decision)) {
            when (decision) {
                OnDeviceResumeStuckPolicy.Decision.SKIP_RESIDENCY ->
                    android.util.Log.d("OnDeviceTaskQueue", "onAppResumed: model residency enabled, skip stuck reset")
                OnDeviceResumeStuckPolicy.Decision.SKIP_LONG_NATIVE_COMPILE ->
                    android.util.Log.d(
                        "OnDeviceTaskQueue",
                        "onAppResumed: long native compile (${task?.taskType}), skip stuck reset",
                    )
                else -> Unit
            }
            return
        }
        val ageSec = if (lastProgress > 0L) (nowMs - lastProgress) / 1000 else -1L
        android.util.Log.w(
            "OnDeviceTaskQueue",
            "onAppResumed: task ${task?.taskId} stuck (no progress for ${ageSec}s), cancelling and resetting engine",
        )
        cancelCurrent()
        onAppResumedStuckCallback?.invoke()
    }

    /** 启动失败（如后台不允许起前台 Service）只记日志不阻断入队；调用方已被取消则上抛。 */
    private suspend fun startSharedInferenceServiceOnMain() {
        try {
            withContext(Dispatchers.Main.immediate) { startSharedInferenceService() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("OnDeviceTaskQueue", "startSharedInferenceService failed", e)
        }
    }

    private fun startSharedInferenceService() {
        // 与预向量化同一套门控：仅 RUNNING_FULL（退后台 / 息屏 / 锁屏）挂共享推理通知。
        if (PreVecRunModeGate.mode.value != PreVecRunMode.RUNNING_FULL) return
        InferenceService.start(context)
        onSharedInferenceServiceStarted()
    }
}
