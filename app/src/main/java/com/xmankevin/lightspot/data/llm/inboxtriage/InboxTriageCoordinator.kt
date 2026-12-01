package com.xmankevin.lightspot.data.llm.inboxtriage

import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline.TriageAutoRunInputs
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline.TriageAutoRunPlan
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * 首页 AI 分流触发：bump 冷却、自动分流计划、候选 key、能力开关。
 * UI 状态留在 Home；本协调器只读快照回调与输入流，禁止依赖 `ui.*`。
 *
 * - 入队记忆轨 [claimCandidateKey]：只写内存 lastAutoBumpKey，禁止 DataStore。
 * - 持久完成轨：成功落盘后由 [markCandidatePersisted] 写 DataStore；取消走 [unclaimIncomplete]。
 * - bump 不记 key，避免「触发了但没入队」把这批永久当成已分流。
 * - 自动分流由 [driveAutoRun] 按输入出计划；按时间被拒（防抖 / 冷却）到点补发，每道闸都留日志。
 */
class InboxTriageCoordinator(
    private val llmTaskRouter: LlmTaskRouter,
    private val inboxTriageDataStore: InboxTriageDataStore,
    private val scope: CoroutineScope,
    private val exceptionHandler: CoroutineExceptionHandler,
    private val capabilityEnabled: () -> Boolean,
    private val triageRunning: () -> Boolean,
    private val lastAutoBumpKey: () -> String?,
    private val onClaimCandidateKey: (String) -> Unit,
    private val onUnclaimCandidateKey: (String) -> Unit = {},
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _triggerGeneration = MutableStateFlow(0L)
    val triggerGeneration: StateFlow<Long> = _triggerGeneration.asStateFlow()

    private var lastBumpElapsedMs = 0L
    private var lastAutoRunFinishedElapsedMs = 0L
    private val persistedCandidateKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun markAutoRunFinished() {
        lastAutoRunFinishedElapsedMs = SystemClock.elapsedRealtime()
    }

    fun isCapabilityEnabledNow(): Boolean =
        capabilityEnabled() &&
            !llmTaskRouter.isCapabilityDisabledNow(AiCapability.HOME_INBOX_TRIAGE)

    fun bump(
        force: Boolean = false,
        applyAutoCooldown: Boolean = true,
        triageCandidateKey: String = "",
        lastAutoBumpKey: String? = this.lastAutoBumpKey(),
    ): Boolean = attemptBump(force, applyAutoCooldown, triageCandidateKey, lastAutoBumpKey).shouldBump

    private fun attemptBump(
        force: Boolean,
        applyAutoCooldown: Boolean,
        triageCandidateKey: String,
        lastAutoBumpKey: String?,
    ): HomeForegroundPipeline.TriageBumpDecision =
        com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InboxTriageCoordinator.bump") {
            val rejectedBeforePolicy = when {
                !isCapabilityEnabledNow() -> "capability-disabled"
                !force && inboxTriageDataStore.isAutoRunSuppressed() -> "auto-run-suppressed"
                else -> null
            }
            if (rejectedBeforePolicy != null) {
                logGate("bump rejected: reason=$rejectedBeforePolicy force=$force")
                return@asyncSection HomeForegroundPipeline.TriageBumpDecision(
                    shouldBump = false,
                    applyAutoCooldown = applyAutoCooldown,
                    bypassCooldownForNewCandidates = false,
                    rejectReason = rejectedBeforePolicy,
                )
            }
            val now = SystemClock.elapsedRealtime()
            val decision = HomeForegroundPipeline.evaluateTriageBump(
                force = force,
                applyAutoCooldown = applyAutoCooldown,
                nowElapsedMs = now,
                lastBumpElapsedMs = lastBumpElapsedMs,
                lastAutoRunFinishedElapsedMs = lastAutoRunFinishedElapsedMs,
                triageCandidateKey = triageCandidateKey,
                lastAutoBumpKey = lastAutoBumpKey,
                triageRunning = triageRunning(),
            )
            if (!decision.shouldBump) {
                logGate(
                    "bump rejected: reason=${decision.rejectReason} force=$force " +
                        "retryAfterMs=${decision.retryAfterMs} ${keyLabel(triageCandidateKey)}",
                )
                return@asyncSection decision
            }
            lastBumpElapsedMs = now
            _triggerGeneration.value = System.currentTimeMillis()
            logGate(
                "bump accepted: force=$force cooldown=${decision.applyAutoCooldown} " +
                    "newCandidates=${decision.bypassCooldownForNewCandidates} ${keyLabel(triageCandidateKey)}",
            )
            decision
        }

    fun notifyAfterFeedRefresh(candidateKey: String? = null): Boolean {
        val key = candidateKey.orEmpty()
        val lastKey = lastAutoBumpKey()
        val bypassCooldown = HomeForegroundPipeline.shouldBypassTriageAutoCooldownForNewCandidates(key, lastKey)
        return bump(
            force = false,
            applyAutoCooldown = !bypassCooldown,
            triageCandidateKey = key,
            lastAutoBumpKey = lastKey,
        )
    }

    /**
     * 自动分流驱动：输入一变就重出计划（旧计划的等待随之取消）。
     * 续跑与新候选都先等一段让资讯落稳；按时间被拒的到点补发，因「正在跑」被拒的等跑完后的输入变化再来。
     */
    suspend fun driveAutoRun(inputs: Flow<TriageAutoRunInputs>) {
        inputs.distinctUntilChanged().collectLatest { snapshot ->
            val plan = HomeForegroundPipeline.planTriageAutoRun(
                inputs = snapshot.copy(capabilityEnabled = snapshot.capabilityEnabled && isCapabilityEnabledNow()),
                autoRunSuppressed = inboxTriageDataStore.isAutoRunSuppressed(),
            )
            when (plan) {
                is TriageAutoRunPlan.Hold -> logGate(
                    "autoRun hold: reason=${plan.reason} ${keyLabel(snapshot.candidateKey)} " +
                        "claimed=${snapshot.lastAutoBumpKey == snapshot.candidateKey}",
                )
                TriageAutoRunPlan.ResumePending -> {
                    logGate("autoRun resume: runPending wait=${HomeForegroundPipeline.TRIAGE_RESUME_DELAY_MS}ms")
                    delay(HomeForegroundPipeline.TRIAGE_RESUME_DELAY_MS)
                    bumpUntilAccepted(applyAutoCooldown = false, candidateKey = "", lastKey = snapshot.lastAutoBumpKey)
                }
                TriageAutoRunPlan.RunNewCandidates -> {
                    logGate(
                        "autoRun new candidates: ${keyLabel(snapshot.candidateKey)} " +
                            "wait=${HomeForegroundPipeline.TRIAGE_FEED_STABLE_DELAY_MS}ms",
                    )
                    delay(HomeForegroundPipeline.TRIAGE_FEED_STABLE_DELAY_MS)
                    bumpUntilAccepted(
                        applyAutoCooldown = !HomeForegroundPipeline.shouldBypassTriageAutoCooldownForNewCandidates(
                            snapshot.candidateKey,
                            snapshot.lastAutoBumpKey,
                        ),
                        candidateKey = snapshot.candidateKey,
                        lastKey = snapshot.lastAutoBumpKey,
                    )
                }
            }
        }
    }

    private suspend fun bumpUntilAccepted(applyAutoCooldown: Boolean, candidateKey: String, lastKey: String?) {
        while (true) {
            val decision = attemptBump(
                force = false,
                applyAutoCooldown = applyAutoCooldown,
                triageCandidateKey = candidateKey,
                lastAutoBumpKey = lastKey,
            )
            if (decision.shouldBump) return
            val retryAfterMs = decision.retryAfterMs ?: return
            logGate("autoRun retry: reason=${decision.rejectReason} afterMs=$retryAfterMs ${keyLabel(candidateKey)}")
            delay(retryAfterMs)
        }
    }

    fun claimCandidateKey(key: String?) {
        if (key.isNullOrEmpty()) return
        onClaimCandidateKey(key)
        logGate("claim memory: ${keyLabel(key)}")
    }

    /**
     * 分流结果已成功落盘：写入持久完成轨，并记下本进程已完成证据（取消时不得回滚 DataStore）。
     */
    fun markCandidatePersisted(key: String?) {
        if (key.isNullOrEmpty()) return
        persistedCandidateKeys.add(key)
        scope.launch(ioDispatcher + exceptionHandler) {
            inboxTriageDataStore.setLastTriagedCandidateKey(key)
            logGate("durable persist: ${keyLabel(key)}")
        }
    }

    /**
     * 取消/未完成：回滚入队记忆轨；若 DataStore 完成 key 等于该 key 且无成功落盘证据（脏数据）则一并回滚。
     */
    fun unclaimIncomplete(key: String?) {
        if (key.isNullOrEmpty()) return
        onUnclaimCandidateKey(key)
        logGate("unclaim memory: ${keyLabel(key)}")
        if (persistedCandidateKeys.contains(key)) {
            logGate("unclaim skip durable: already-persisted ${keyLabel(key)}")
            return
        }
        scope.launch(ioDispatcher + exceptionHandler) {
            val durable = inboxTriageDataStore.getLastTriagedCandidateKey()
            if (durable == key) {
                inboxTriageDataStore.setLastTriagedCandidateKey(null)
                logGate("unclaim durable dirty: ${keyLabel(key)}")
            }
        }
    }

    private fun keyLabel(key: String): String =
        "keyLinks=${if (key.isEmpty()) 0 else key.count { it == '\u0001' } + 1} keyHash=${key.hashCode()}"

    private fun logGate(message: String) {
        Log.i("LS.Home.Session", "inboxTriageGate: $message")
    }
}
