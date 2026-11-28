package com.xmankevin.lightspot.data.llm.orchestration

import com.xmankevin.lightspot.data.llm.ForegroundDependencyChainRequest
import com.xmankevin.lightspot.data.llm.ForegroundWorkSlot
import com.xmankevin.lightspot.data.llm.InferenceTaskState
/**
 * 首页前台 AI 流水线编排：分流触发、速览调度、冷却与 batch 代际策略。
 * Screen / ViewModel 仅调用此处，禁止散落 LaunchedEffect + VM 内 if 补丁。
 */
object HomeForegroundPipeline {

    const val TRIAGE_BUMP_DEBOUNCE_MS = 7_000L
    const val TRIAGE_AUTO_COOLDOWN_AFTER_RUN_MS = 45_000L
    const val TRIAGE_FEED_STABLE_DELAY_MS = 4_500L
    /** 上一轮没收尾（runPending）时，资讯就绪后等这么久再续跑，让冷启动首屏先落稳。 */
    const val TRIAGE_RESUME_DELAY_MS = 2_500L
    /** 分流空闲后静默 N ms 才放行速览（STOP_3 用户选定 N=3s），防止分流刚结束新文章涌入抢占速览。 */
    const val AI_INSIGHT_IDLE_WINDOW_MS = 3_000L

    /**
     * [rejectReason] 为被拒的闸名；[retryAfterMs] 非 null 表示闸是按时间放开的（防抖 / 冷却），到点可再试。
     * 因「正在跑」被拒时为 null：跑完后的状态变化会重新触发计划。
     */
    data class TriageBumpDecision(
        val shouldBump: Boolean,
        val applyAutoCooldown: Boolean,
        val bypassCooldownForNewCandidates: Boolean,
        val rejectReason: String? = null,
        val retryAfterMs: Long? = null,
    )

    /** 自动分流计划的输入：全部来自首页分流状态与资讯表，候选与分流运行同一份资讯表算出。 */
    data class TriageAutoRunInputs(
        val restoreFinished: Boolean,
        val feedReady: Boolean,
        val isRefreshing: Boolean,
        val triageRunning: Boolean,
        val runPending: Boolean,
        val capabilityEnabled: Boolean,
        val candidateKey: String,
        val lastAutoBumpKey: String?,
        val candidatesEmpty: Boolean,
    )

    sealed interface TriageAutoRunPlan {
        /** [reason] 为挡住的闸名；输入变了会重新出计划。 */
        data class Hold(val reason: String) : TriageAutoRunPlan
        /** 上一轮没收尾：不论候选是否为空都要跑一次，空候选时由运行侧清掉 runPending。 */
        data object ResumePending : TriageAutoRunPlan
        data object RunNewCandidates : TriageAutoRunPlan
    }

    data class InsightScheduleDecision(
        val shouldWaitForTriage: Boolean,
        val shouldRequestTriageBump: Boolean,
        val shouldSkipQueueMerge: Boolean,
        val shouldBumpBatchGeneration: Boolean,
        /**
         * worker 因分流阻塞而 skip merge 时必须抢占：退回排队并释放 cloud lane 租约。
         * 不得绑在 [shouldBumpBatchGeneration] 上（候选 key 未变时只 skip、不 bump，租约会悬挂）。
         */
        val shouldPreemptInsightForIncomingTriage: Boolean,
        val shouldStartWorker: Boolean,
    )

    fun evaluateTriageBump(
        force: Boolean,
        applyAutoCooldown: Boolean,
        nowElapsedMs: Long,
        lastBumpElapsedMs: Long,
        lastAutoRunFinishedElapsedMs: Long,
        triageCandidateKey: String,
        lastAutoBumpKey: String?,
        triageRunning: Boolean = false,
    ): TriageBumpDecision {
        if (!force && triageRunning) {
            return TriageBumpDecision(
                shouldBump = false,
                applyAutoCooldown = applyAutoCooldown,
                bypassCooldownForNewCandidates = false,
                rejectReason = "running",
            )
        }
        if (!force) {
            val sinceBump = nowElapsedMs - lastBumpElapsedMs
            if (sinceBump < TRIAGE_BUMP_DEBOUNCE_MS) {
                return TriageBumpDecision(
                    shouldBump = false,
                    applyAutoCooldown = applyAutoCooldown,
                    bypassCooldownForNewCandidates = false,
                    rejectReason = "debounce",
                    retryAfterMs = TRIAGE_BUMP_DEBOUNCE_MS - sinceBump,
                )
            }
            val bypass = shouldBypassTriageAutoCooldownForNewCandidates(triageCandidateKey, lastAutoBumpKey)
            val sinceRunFinished = nowElapsedMs - lastAutoRunFinishedElapsedMs
            if (applyAutoCooldown && !bypass && sinceRunFinished < TRIAGE_AUTO_COOLDOWN_AFTER_RUN_MS) {
                return TriageBumpDecision(
                    shouldBump = false,
                    applyAutoCooldown = true,
                    bypassCooldownForNewCandidates = false,
                    rejectReason = "cooldown",
                    retryAfterMs = TRIAGE_AUTO_COOLDOWN_AFTER_RUN_MS - sinceRunFinished,
                )
            }
            return TriageBumpDecision(shouldBump = true, applyAutoCooldown = applyAutoCooldown, bypassCooldownForNewCandidates = bypass)
        }
        return TriageBumpDecision(shouldBump = true, applyAutoCooldown = false, bypassCooldownForNewCandidates = true)
    }

    fun shouldBypassTriageAutoCooldownForNewCandidates(
        triageCandidateKey: String,
        lastAutoBumpKey: String?,
    ): Boolean = triageCandidateKey.isNotEmpty() && triageCandidateKey != lastAutoBumpKey

    /**
     * 自动分流出计划：上一轮没收尾优先续跑；否则资讯稳定、有新候选（候选键还没被入队记下）才跑。
     * 候选键只在任务真入队后才记下，所以「键相同」一定是这批已经入过队。
     */
    fun planTriageAutoRun(inputs: TriageAutoRunInputs, autoRunSuppressed: Boolean): TriageAutoRunPlan =
        when {
            !inputs.capabilityEnabled -> TriageAutoRunPlan.Hold("capability-disabled")
            autoRunSuppressed -> TriageAutoRunPlan.Hold("auto-run-suppressed")
            !inputs.restoreFinished -> TriageAutoRunPlan.Hold("restore-pending")
            !inputs.feedReady -> TriageAutoRunPlan.Hold("feed-empty")
            inputs.triageRunning -> TriageAutoRunPlan.Hold("running")
            inputs.runPending -> TriageAutoRunPlan.ResumePending
            inputs.isRefreshing -> TriageAutoRunPlan.Hold("refreshing")
            inputs.candidatesEmpty || inputs.candidateKey.isEmpty() -> TriageAutoRunPlan.Hold("no-candidates")
            inputs.lastAutoBumpKey == inputs.candidateKey -> TriageAutoRunPlan.Hold("already-enqueued")
            else -> TriageAutoRunPlan.RunNewCandidates
        }

    /**
     * 是否应推迟 AI 速览 worker 启动 / 合并队列（仅看分流是否仍在跑或仍在前台队列 / runPending）。
     * **不得**用 candidateKey 与 lastAutoBumpKey 不一致推断——分流已结束后 key 漂移仍应启动速览。
     */
    fun shouldDeferInsightWorkerForActiveTriage(
        triageRunning: Boolean,
        triageInForegroundQueue: Boolean,
        triageRunPending: Boolean,
    ): Boolean = triageRunning || triageInForegroundQueue || triageRunPending

    /** 分流已结束但 feed 出现新未分流候选时，应请求新一轮分流 bump（与速览 worker 是否启动无关）。 */
    fun shouldRequestTriageBumpForNewCandidates(
        triageCandidateKey: String,
        lastAutoBumpKey: String?,
        triageRunning: Boolean,
        triageCapabilityDisabled: Boolean,
    ): Boolean =
        !triageCapabilityDisabled &&
            !triageRunning &&
            triageCandidateKey.isNotEmpty() &&
            lastAutoBumpKey != triageCandidateKey

    fun shouldScheduleInsightNow(
        isRefreshing: Boolean,
        triageRunning: Boolean,
        hasPendingTriageCandidates: Boolean,
        candidateKey: String,
        lastAutoBumpKey: String?,
    ): Boolean {
        if (isRefreshing || triageRunning) return false
        if (hasPendingTriageCandidates && lastAutoBumpKey != candidateKey) return false
        return true
    }

    fun evaluateInsightSchedule(
        triageCandidateKey: String,
        lastAutoBumpKey: String?,
        triageRunning: Boolean,
        triageCapabilityDisabled: Boolean,
        triageBlockingWorker: Boolean,
        insightWorkerActive: Boolean,
        queueEmptyAfterMerge: Boolean,
        shouldStartWorker: Boolean,
        trigger: AiInsightScheduleTrigger = AiInsightScheduleTrigger.FeedUpdate,
        triageIdleSinceElapsedMs: Long? = null,
        nowElapsedMs: Long = 0L,
        idleWindowMs: Long = AI_INSIGHT_IDLE_WINDOW_MS,
    ): InsightScheduleDecision {
        val effectiveTriageBlocking = if (trigger.bypassesTriageQueueGate) {
            false
        } else {
            triageBlockingWorker
        }
        val shouldRequestTriageBump = shouldRequestTriageBumpForNewCandidates(
            triageCandidateKey = triageCandidateKey,
            lastAutoBumpKey = lastAutoBumpKey,
            triageRunning = triageRunning,
            triageCapabilityDisabled = triageCapabilityDisabled,
        )
        val shouldSkipQueueMerge = insightWorkerActive && effectiveTriageBlocking
        val shouldBumpBatchGeneration = shouldSkipQueueMerge &&
            shouldBypassTriageAutoCooldownForNewCandidates(triageCandidateKey, lastAutoBumpKey)
        val shouldPreemptInsightForIncomingTriage = shouldSkipQueueMerge
        val allowInsightAfterIdle = trigger.bypassesTriageQueueGate ||
            shouldAllowInsightAfterTriageIdle(
                triageRunning = triageRunning,
                triageBlockingWorker = effectiveTriageBlocking,
                triageIdleSinceElapsedMs = triageIdleSinceElapsedMs,
                nowElapsedMs = nowElapsedMs,
                idleWindowMs = idleWindowMs,
            )
        return InsightScheduleDecision(
            shouldWaitForTriage = effectiveTriageBlocking,
            shouldRequestTriageBump = shouldRequestTriageBump,
            shouldSkipQueueMerge = shouldSkipQueueMerge,
            shouldBumpBatchGeneration = shouldBumpBatchGeneration,
            shouldPreemptInsightForIncomingTriage = shouldPreemptInsightForIncomingTriage,
            shouldStartWorker = shouldStartWorker && !effectiveTriageBlocking && !queueEmptyAfterMerge && allowInsightAfterIdle,
        )
    }

    /**
     * 速览放行 idle detection（mem-022/6.6）：分流空闲（非 running + 非 blocking）且静默 [idleWindowMs] 才放行。
     * [triageIdleSinceElapsedMs] 为分流从 running→idle 的 elapsedRealtime 时间戳；null 表示从未空闲。
     */
    fun shouldAllowInsightAfterTriageIdle(
        triageRunning: Boolean,
        triageBlockingWorker: Boolean,
        triageIdleSinceElapsedMs: Long?,
        nowElapsedMs: Long,
        idleWindowMs: Long = AI_INSIGHT_IDLE_WINDOW_MS,
    ): Boolean {
        if (triageRunning || triageBlockingWorker) return false
        val since = triageIdleSinceElapsedMs ?: return false
        return nowElapsedMs - since >= idleWindowMs
    }

    fun homeInboxDependencyChainRequest(
        profileTask: InferenceTaskState?,
        triageTask: InferenceTaskState,
        insightTask: InferenceTaskState?,
    ): ForegroundDependencyChainRequest {
        val replaceSlots = buildSet {
            add(ForegroundWorkSlot.HomeInboxTriage)
            if (insightTask != null) add(ForegroundWorkSlot.HomeAiInsight)
            if (profileTask != null) add(ForegroundWorkSlot.HomeAiProfile)
        }
        val chain = buildList {
            profileTask?.let {
                add(
                    it.copy(
                        status = InferenceTaskState.TaskStatus.Queued,
                        phase = it.phase.ifBlank { "排队中" },
                        dependencyPhase = null,
                        dependencyPredecessorTaskId = null,
                    ),
                )
            }
            add(
                triageTask.copy(
                    status = InferenceTaskState.TaskStatus.Queued,
                    phase = triageTask.dependencyPhase ?: triageTask.phase.ifBlank { "排队中" },
                    dependencyPredecessorTaskId = profileTask?.taskId,
                ),
            )
            insightTask?.let {
                add(
                    it.copy(
                        status = InferenceTaskState.TaskStatus.Queued,
                        phase = it.dependencyPhase ?: it.phase.ifBlank { "排队中" },
                        dependencyPredecessorTaskId = triageTask.taskId,
                    ),
                )
            }
        }
        return ForegroundDependencyChainRequest(chain = chain, replaceSlots = replaceSlots)
    }
}
