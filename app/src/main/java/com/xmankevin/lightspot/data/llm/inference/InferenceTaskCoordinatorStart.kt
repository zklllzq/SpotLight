package com.xmankevin.lightspot.data.llm.inference
import android.util.Log


import com.xmankevin.lightspot.data.llm.ForegroundDependencyChainRequest
import com.xmankevin.lightspot.data.llm.ForegroundWorkSlot
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.shouldEvictForDependencyChainReplace
    /**
     * 任务开始执行：当任务从队列中取出开始执行时调用。
     * **唯一**可将前台任务移入 runningTasks 的路径（运行组不变量）。
     */
fun InferenceTaskCoordinator.taskStarted(taskId: String, phase: String) {
        InferenceTaskCoordinator.traceTaskLog(taskId, Log.DEBUG, "taskStarted: taskId=$taskId, phase=$phase")
        lastProgressUpdateMs = System.currentTimeMillis()
        updateQueueStateWithDiff { state ->
            val fromRunning = state.runningTasks.firstOrNull { it.taskId == taskId }
            val fromQueue = state.queuedTasks.firstOrNull { it.taskId == taskId }
            val base = (fromRunning ?: fromQueue) ?: return@updateQueueStateWithDiff state
            base.dependencyPhase?.let { dependencyPhase ->
                return@updateQueueStateWithDiff finalizeForegroundQueueState(
                    state.copy(
                        runningTasks = state.runningTasks.filter { it.taskId != taskId },
                        queuedTasks = state.queuedTasks.map {
                            if (it.taskId == taskId) {
                                it.copy(
                                    status = InferenceTaskState.TaskStatus.Queued,
                                    phase = dependencyPhase,
                                    queuePosition = it.queuePosition.coerceAtLeast(1),
                                )
                            } else {
                                it
                            }
                        },
                    ),
                )
            }
            if (!base.isBackgroundBatch) {
                val otherRunning = state.runningTasks.filter {
                    it.taskId != taskId &&
                        !it.isBackgroundBatch &&
                        it.taskId in stateManager.activeTaskIds &&
                        foregroundLaneIsCloud(it.backend) == foregroundLaneIsCloud(base.backend)
                }
                val sameLaneCloud = foregroundLaneIsCloud(base.backend)
                val foregroundActuallyRunning = if (!sameLaneCloud) {
                    !com.xmankevin.lightspot.data.llm.aisearch.allowsConcurrentOnDeviceRunning(
                        incomingTaskType = base.taskType,
                        runningTaskTypes = otherRunning.map { it.taskType },
                    ) && otherRunning.isNotEmpty()
                } else {
                    otherRunning.isNotEmpty()
                }
                if (foregroundActuallyRunning) {
                    val queued = base.copy(
                        status = InferenceTaskState.TaskStatus.Queued,
                        phase = "排队中",
                        queuePosition = state.queuedTasks.count { it.taskId != taskId } + 1,
                    )
                    return@updateQueueStateWithDiff finalizeForegroundQueueState(
                        state.copy(
                            runningTasks = state.runningTasks.filter { it.taskId != taskId },
                            queuedTasks = state.queuedTasks.filter { it.taskId != taskId } + queued,
                        ),
                    )
                }
            }
            stateManager.addActiveTaskId(taskId)
            durationTracker.recordStartedIfAbsent(taskId, lastProgressUpdateMs)
            val task = base.copy(
                status = InferenceTaskState.TaskStatus.Running,
                phase = decorateSummaryTaskPhase(taskId, phase).also { decorated ->
                    if (isSourceSelectionPhase(decorated)) markSourceSelectionPhaseShown(taskId)
                },
                queuePosition = 0,
            )
            finalizeForegroundQueueState(
                state.copy(
                    runningTasks = state.runningTasks.filter { it.taskId != taskId } + task,
                    queuedTasks = state.queuedTasks.filter { it.taskId != taskId },
                ),
            )
        }
        captureWorkTerminalSnapshot(taskId)
    }

    /**
     * 任务误被提升为「运行中」但仍有业务依赖时，强制退回排队组并展示依赖原因（如 AI 速览等待 AI 分流）。
     */
fun InferenceTaskCoordinator.taskForceDependencyWait(
        taskId: String,
        dependencyPhase: String,
        insertAfterTaskId: String? = null,
    ) {
        InferenceTaskCoordinator.traceTaskLog(taskId, Log.DEBUG, "taskForceDependencyWait: taskId=$taskId, phase=$dependencyPhase")
        stateManager.removeActiveTaskId(taskId)
        releaseForegroundLease(taskId)
        updateQueueStateWithDiff { state ->
            val base = (state.runningTasks + state.queuedTasks).firstOrNull { it.taskId == taskId } ?: return@updateQueueStateWithDiff state
            val waiting = base.copy(
                status = InferenceTaskState.TaskStatus.Queued,
                phase = dependencyPhase,
                dependencyPhase = dependencyPhase,
                dependencyPredecessorTaskId = insertAfterTaskId ?: base.dependencyPredecessorTaskId,
            )
            val without = state.copy(
                runningTasks = state.runningTasks.filter { it.taskId != taskId },
                queuedTasks = state.queuedTasks.filter { it.taskId != taskId },
            )
            val queued = insertQueuedTaskAfter(
                queuedTasks = without.queuedTasks,
                runningTasks = without.runningTasks,
                newTask = waiting,
                afterTaskId = insertAfterTaskId,
            )
            finalizeForegroundQueueState(without.copy(queuedTasks = queued))
        }
    }

    /**
     * 声明式依赖链入队：仅替换 [ForegroundDependencyChainRequest.replaceSlots] 中、
     * 且不在 [activeTaskIds] 的排队任务；**永不**驱逐正在执行的前台任务。
     */
fun InferenceTaskCoordinator.enqueueDependencyChain(request: ForegroundDependencyChainRequest): Boolean {
        val chain = resolveEnabledDependencyChain(request.chain)
        if (chain.isEmpty()) return false
        val effectiveRequest = request.copy(chain = chain)
        var added = false
        val preemptedActiveIds = mutableListOf<String>()
        var replacedTaskIds = emptySet<String>()
        updateQueueStateWithDiff { state ->
            val chainIds = effectiveRequest.chain.map { it.taskId }.toSet()
            if (ForegroundWorkSlot.HomeInboxTriage in effectiveRequest.replaceSlots) {
                val blockingTriage = state.runningTasks.any {
                    it.taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE &&
                        !it.isBackgroundBatch &&
                        it.taskId in stateManager.activeTaskIds &&
                        it.taskId !in chainIds
                }
                if (blockingTriage) {
                    InferenceTaskCoordinator.traceTaskLog(
                        effectiveRequest.chain.first().taskId,
                        Log.WARN,
                        "enqueueDependencyChain: blocked, active inbox triage still running",
                    )
                    return@updateQueueStateWithDiff state
                }
            }
            added = true
            val activeSnapshot = stateManager.snapshotActiveTaskIds()
            var workingState = state
            for (chainTask in effectiveRequest.chain) {
                val running = workingState.runningTasks.firstOrNull { it.taskId == chainTask.taskId }
                    ?: continue
                if (running.taskId !in activeSnapshot) continue
                preemptedActiveIds.add(running.taskId)
                stateManager.removeActiveTaskId(running.taskId)
                workingState = workingState.copy(
                    runningTasks = workingState.runningTasks.filter { it.taskId != running.taskId },
                    queuedTasks = workingState.queuedTasks.filter { it.taskId != running.taskId },
                )
                InferenceTaskCoordinator.traceTaskLog(
                    running.taskId,
                    Log.INFO,
                    "enqueueDependencyChain: preempt active running for chain dependency wait " +
                        "type=${running.taskType}",
                )
            }
            val runningWithout = workingState.runningTasks.filter { task ->
                !shouldEvictForDependencyChainReplace(task, chainIds, effectiveRequest.replaceSlots, activeSnapshot)
            }
            val queuedWithout = workingState.queuedTasks.filter { task ->
                !shouldEvictForDependencyChainReplace(task, chainIds, effectiveRequest.replaceSlots, activeSnapshot)
            }
            val merged = queuedWithout + effectiveRequest.chain.mapIndexed { index, task ->
                task.copy(queuePosition = index + 1)
            }
            val next = workingState.copy(
                runningTasks = runningWithout,
                queuedTasks = merged,
            )
            val ordered = finalizeForegroundQueueState(next)
            replacedTaskIds = (state.runningTasks + state.queuedTasks).map { it.taskId }.toSet() -
                (ordered.runningTasks + ordered.queuedTasks).map { it.taskId }.toSet()
            InferenceTaskCoordinator.traceTaskLog(
                effectiveRequest.chain.first().taskId,
                Log.INFO,
                "enqueueDependencyChain: slots=${effectiveRequest.replaceSlots} order=${ordered.queuedTasks.map { it.taskType }}",
            )
            ordered
        }
        if (added) {
            // 被新链顶替的旧卡不走取消或完成，快照在这里撤掉，否则会留成「进程被杀」。
            interruptedLedger.removeAll(replacedTaskIds)
            effectiveRequest.chain.forEach { task ->
                markInterruptedSnapshot(task)
                registerForegroundWork(task.taskId, task.taskType)
            }
            preemptedActiveIds.forEach { releaseForegroundLease(it) }
        }
        return added
    }
