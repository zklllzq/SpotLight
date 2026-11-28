package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.core.diagnostics.AppStructuredDiagnostics
import com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticSink
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable

class VersionAwareMigrationEngine(
    private val registry: MigrationRegistry,
    private val store: MigrationVersionStore,
    private val steps: Map<String, MigrationStep>,
    private val targetVersionProvider: () -> Int,
    private val originVersion: () -> Int,
    private val bootstrapSource: () -> MigrationBootstrapSource = { MigrationBootstrapSource.RESUME_OR_NORMAL_UPGRADE },
    private val bootstrapFailed: () -> Boolean = { false },
    private val scope: CoroutineScope,
    private val availableBytes: () -> Long = { Long.MAX_VALUE },
    private val spaceBudgetBytes: () -> Long = { 0L },
    private val stallAcknowledged: () -> Boolean = { true },
    private val diagnostics: StructuredDiagnosticSink = AppStructuredDiagnostics.shared,
    private val onTerminalGc: () -> Unit = {},
) {
    private val mutex = Mutex()
    private val tracker = MigrationProgressTracker()
    private val _ui = MutableStateFlow(MigrationPublicUi())
    val ui: StateFlow<MigrationPublicUi> = _ui.asStateFlow()

    private val targetVersion: Int get() = targetVersionProvider()

    @Volatile
    private var writerLeaseRunId: String? = null

    @Volatile
    private var boundTarget: Int? = null

    @Volatile
    private var boundFingerprint: String? = null

    @Volatile
    private var boundTrigger: MigrationTrigger? = null

    private var inFlight: Deferred<MigrationRunResult>? = null

    @Volatile
    private var processTerminal: MigrationRunResult? = null

    @Volatile
    private var exposeUpgradeChrome: Boolean = true

    @Volatile
    private var upgradeChromeLatched: Boolean = false

    /** 配置导入时的进度中转（CONFLATED，只保留最新）；由 [run] 内子协程转给挂起回调，publish* 保持同步可在 Application 初始化路径调用。 */
    private var importProgress: Channel<Pair<Int, String>>? = null

    fun hasWriterLease(runId: String): Boolean = writerLeaseRunId == runId

    /** 进程内已确认无需升级页时，首页可在首帧进树，不必再等 LaunchedEffect。 */
    fun peekSucceededOrNothingToDo(): Boolean {
        val done = processTerminal
        return done is MigrationRunResult.Succeeded || done is MigrationRunResult.NothingToDo
    }

    /**
     * Application 初始化时同步轻量探账本。已是目标终态则立刻放行首页，不必等 IO 上的 [run]。
     * 禁止在这里 inspect / execute / commit。
     */
    fun primeColdStartIfAlreadyTerminal(): Boolean = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("VersionAwareMigrationEngine.primeColdStartIfAlreadyTerminal") {
        if (peekSucceededOrNothingToDo()) return true
        if (bootstrapFailed()) return false
        val load = runCatchingCancellable { store.load() }.getOrNull() ?: return false
        val previous = when (load) {
            is MigrationStoreLoad.Ok -> load.snapshot.payload
            is MigrationStoreLoad.RebuildRequired -> store.recoveredPayloadFromWatermark() ?: return false
            is MigrationStoreLoad.CheckpointIncompatible -> return false
        }
        if (!alreadyTerminal(previous)) return false
        MigrationEngineLog.info(
            "prime alreadyTerminal=true lastApplied=${previous.lastAppliedVersionCode} " +
                "completed=${previous.completedStepIds.size}",
        )
        publishIdleOrDone()
        rememberTerminal(MigrationRunResult.NothingToDo)
        return true
    }

    fun revokeWriterLease() {
        writerLeaseRunId = null
    }

    suspend fun run(): MigrationRunResult = run(MigrationTrigger.COLD_START)

    /**
     * 个人配置写入后走与升级页相同的 step：重检、执行、校验、清理旧数据。
     * 不占用升级页 chrome；进度由 [onProgress] 接到导入弹窗（引擎 0–100 对应导入转换段）。
     */
    suspend fun runAfterConfigImport(
        onProgress: suspend (enginePercent: Int, label: String) -> Unit = { _, _ -> },
    ): MigrationRunResult = run(MigrationTrigger.CONFIG_IMPORT, onProgress)

    private suspend fun run(
        trigger: MigrationTrigger,
        onProgress: suspend (Int, String) -> Unit = { _, _ -> },
    ): MigrationRunResult {
        if (trigger == MigrationTrigger.COLD_START) {
            processTerminal?.let { done ->
                if (done is MigrationRunResult.Succeeded || done is MigrationRunResult.NothingToDo) {
                    MigrationEngineLog.info("result=$done cached")
                    return done
                }
            }
        }
        if (bootstrapFailed()) {
            if (trigger == MigrationTrigger.COLD_START) {
                publishFailed(MigrationFailureKind.PERMANENT, null, "启动门闩写入失败")
            }
            return MigrationRunResult.Failed(MigrationFailureKind.PERMANENT, null, "启动门闩写入失败")
        }
        val shared = mutex.withLock {
            val existing = inFlight
            val fingerprint = registry.manifestFingerprint()
            if (existing != null) {
                if (boundTrigger != trigger ||
                    boundTarget != targetVersion ||
                    boundFingerprint != fingerprint
                ) {
                    return@withLock null to MigrationRunResult.RejectedDifferentTarget
                }
                return@withLock existing to null
            }
            boundTarget = targetVersion
            boundFingerprint = fingerprint
            boundTrigger = trigger
            val deferred = scope.async {
                val previousChrome = exposeUpgradeChrome
                val previousImport = importProgress
                exposeUpgradeChrome = trigger == MigrationTrigger.COLD_START
                val progressChannel = if (trigger == MigrationTrigger.CONFIG_IMPORT) {
                    Channel<Pair<Int, String>>(Channel.CONFLATED)
                } else {
                    null
                }
                val progressRelay = progressChannel?.let { channel ->
                    launch { for ((percent, label) in channel) onProgress(percent, label) }
                }
                importProgress = progressChannel
                try {
                    runInternal(UUID.randomUUID().toString(), trigger)
                } finally {
                    exposeUpgradeChrome = previousChrome
                    importProgress = previousImport
                    progressChannel?.close()
                    progressRelay?.join()
                }
            }
            inFlight = deferred
            deferred to null
        }
        val rejected = shared.second
        if (rejected != null) return rejected
        val deferred = shared.first ?: return MigrationRunResult.Failed(
            MigrationFailureKind.PERMANENT,
            null,
            "无法启动迁移",
        )
        return suspendCancellableCoroutine { cont ->
            val waiter = scope.async {
                try {
                    val result = deferred.await()
                    if (cont.isActive) cont.resume(result)
                } catch (e: CancellationException) {
                    if (cont.isActive) cont.resumeWithException(e)
                    throw e
                } catch (t: Throwable) {
                    if (cont.isActive) cont.resumeWithException(t)
                }
            }
            cont.invokeOnCancellation { waiter.cancel() }
        }
    }

    private suspend fun runInternal(
        runId: String,
        trigger: MigrationTrigger = MigrationTrigger.COLD_START,
    ): MigrationRunResult {
        writerLeaseRunId = runId
        tracker.resetForNewRun()
        val origin = originVersion()
        val load = store.load()
        if (load is MigrationStoreLoad.CheckpointIncompatible) {
            persistWriterStopped(runId, lastPayload())
            publishFailed(MigrationFailureKind.PERMANENT, null, load.reason)
            return MigrationRunResult.Failed(MigrationFailureKind.PERMANENT, null, load.reason)
        }
        if (load is MigrationStoreLoad.RebuildRequired && load.catalogInspect.cleanupAuthorized) {
            persistWriterStopped(runId, lastPayload())
            publishFailed(MigrationFailureKind.PERMANENT, null, "损坏状态不得进入清理")
            return MigrationRunResult.Failed(MigrationFailureKind.PERMANENT, null, "损坏状态不得进入清理")
        }
        val previous = when (load) {
            is MigrationStoreLoad.Ok -> load.snapshot.payload
            is MigrationStoreLoad.RebuildRequired -> {
                val recovered = store.recoveredPayloadFromWatermark()
                MigrationEngineLog.info(
                    "ledger RebuildRequired recovered lastApplied=" +
                        "${recovered?.lastAppliedVersionCode ?: 0} completed=${recovered?.completedStepIds?.size ?: 0}",
                )
                recovered ?: MigrationPayload()
            }
            is MigrationStoreLoad.CheckpointIncompatible -> MigrationPayload()
        }
        if (trigger == MigrationTrigger.COLD_START && alreadyTerminal(previous)) {
            MigrationEngineLog.info(
                "plan window=SAME_VERSION_RECOVERY from=$targetVersion to=$targetVersion " +
                    "candidates=0 toRun=0 skipped=0 cached=terminal",
            )
            writerLeaseRunId = null
            clearFlight()
            publishIdleOrDone()
            return rememberTerminal(MigrationRunResult.NothingToDo)
        }
        if (trigger == MigrationTrigger.COLD_START &&
            bootstrapSource() == MigrationBootstrapSource.FRESH_INSTALL &&
            previous.lastAppliedVersionCode == 0 &&
            previous.completedStepIds.isEmpty()
        ) {
            MigrationEngineLog.info("plan window=FRESH_INSTALL from=0 to=$targetVersion candidates=0 toRun=0 skipped=${steps.size}")
            val committed = commitTerminal(runId, previous, steps.keys.toSet())
            clearFlight()
            return if (committed) {
                MigrationEngineLog.info("result=NothingToDo window=FRESH_INSTALL completed=${steps.size}")
                publishIdleOrDone()
                onTerminalGc()
                rememberTerminal(MigrationRunResult.NothingToDo)
            } else {
                publishFailed(MigrationFailureKind.RECOVERABLE, null, "终态提交失败")
                MigrationRunResult.Failed(MigrationFailureKind.RECOVERABLE, null, "终态提交失败")
            }
        }
        val plan = if (trigger == MigrationTrigger.CONFIG_IMPORT) {
            registry.planForConfigImport(targetVersion)
        } else {
            val fromVersion = when {
                previous.lastAppliedVersionCode > 0 -> previous.lastAppliedVersionCode
                else -> origin
            }
            registry.plan(fromVersion, targetVersion, previous.completedStepIds)
        }
        val fromVersion = plan.fromVersion
        val inspections = LinkedHashMap<String, StepInspection>()
        MigrationEngineLog.info(
            "inspect start window=${plan.windowKind} from=$fromVersion to=$targetVersion " +
                "candidates=${plan.candidateStepIds.size}",
        )
        if (plan.candidateStepIds.isNotEmpty()) {
            tracker.enterPlanning(0, plan.candidateStepIds.size, "正在检查 0/${plan.candidateStepIds.size}")
            publishFromTracker(blocking = true)
        }
        plan.candidateStepIds.forEachIndexed { index, id ->
            val step = steps[id] ?: return failPermanent(runId, previous, id, "未知 step $id")
            val ctx = context(runId, origin, fromVersion)
            inspections[id] = step.inspect(ctx)
            tracker.enterPlanning(
                checkedSteps = index + 1,
                totalSteps = plan.candidateStepIds.size,
                label = "正在检查 ${index + 1}/${plan.candidateStepIds.size}",
            )
            publishFromTracker(blocking = true)
        }
        val toRun = plan.candidateStepIds.filter { id -> inspections[id]?.requiresWork == true }
        val skippedIds = plan.candidateStepIds.filterNot { it in toRun }.toSet()
        MigrationEngineLog.info(
            "plan window=${plan.windowKind} from=$fromVersion to=$targetVersion " +
                "candidates=${plan.candidateStepIds.size} toRun=${toRun.size} skipped=${skippedIds.size}",
        )
        if (toRun.isEmpty()) {
            val committed = commitTerminal(runId, previous, previous.completedStepIds + skippedIds)
            clearFlight()
            return if (committed) {
                MigrationEngineLog.info("result=NothingToDo window=${plan.windowKind}")
                publishIdleOrDone()
                onTerminalGc()
                rememberTerminal(MigrationRunResult.NothingToDo)
            } else {
                publishFailed(MigrationFailureKind.RECOVERABLE, null, "终态提交失败")
                MigrationRunResult.Failed(MigrationFailureKind.RECOVERABLE, null, "终态提交失败")
            }
        }
        if (availableBytes() < spaceBudgetBytes()) {
            persistWriterStopped(runId, previous)
            publishFailed(MigrationFailureKind.INSUFFICIENT_SPACE, null, "磁盘空间不足")
            clearFlight()
            return MigrationRunResult.Failed(
                MigrationFailureKind.INSUFFICIENT_SPACE,
                null,
                "磁盘空间不足",
                writerReleased = true,
            )
        }
        val totalUnits = toRun.sumOf { id -> inspections.getValue(id).estimatedUnits.coerceAtLeast(1) } +
            toRun.size + 2
        tracker.freezePlan(totalUnits)
        publishFromTracker(blocking = true)
        var unitsAcc = 0
        val completed = (previous.completedStepIds + skippedIds).toMutableSet()
        var payload = previous.copy(
            runId = runId,
            writerLeaseRunId = runId,
            targetVersion = targetVersion,
        )
        if (!store.commit(payload, runId)) {
            return failRecoverable(runId, payload, null, "状态写入失败")
        }
        diagnostics.emitMigration("run_started", runId, phase = "Running")
        for (id in toRun) {
            if (!hasWriterLease(runId)) {
                diagnostics.emitMigration("writer_lease_rejected", runId, stepId = id, errorClass = "StaleWriter")
                return failPermanent(runId, payload, id, "writer lease 已丢失")
            }
            val step = steps.getValue(id)
            payload = payload.copy(activeStepId = id, attempt = payload.attempt + 1)
            if (!store.commit(payload, runId)) {
                return failRecoverable(runId, payload, id, "checkpoint 写入失败")
            }
            val ctx = context(runId, origin, fromVersion)
            var batchDone = false
            var previousCheckpoint: String? = payload.checkpoint
            while (!batchDone) {
                if (!hasWriterLease(runId)) {
                    diagnostics.emitMigration("writer_lease_rejected", runId, stepId = id, errorClass = "StaleWriter")
                    return failPermanent(runId, payload, id, "writer lease 已丢失")
                }
                val result = try {
                    step.execute(ctx, payload.checkpoint) { delta ->
                        unitsAcc += delta
                        tracker.reportCompletedUnits(unitsAcc)
                        publishFromTracker(blocking = true)
                    }
                } catch (stale: StaleWriterException) {
                    diagnostics.emitMigration("writer_lease_rejected", runId, stepId = id, errorClass = "StaleWriter")
                    return failPermanent(runId, payload, id, stale.message ?: "stale writer")
                } catch (e: CancellationException) {
                    // 进程 / 作用域取消不是步骤失败；下次启动由写锁恢复续跑。
                    throw e
                } catch (t: Throwable) {
                    diagnostics.emitMigration(
                        "step_failed",
                        runId,
                        stepId = id,
                        errorClass = t::class.simpleName,
                    )
                    return failRecoverable(runId, payload, id, t.message ?: "step 失败")
                }
                payload = payload.copy(checkpoint = result.checkpoint)
                if (!store.commit(payload, runId)) {
                    return failRecoverable(runId, payload, id, "checkpoint 写入失败")
                }
                diagnostics.emitMigration(
                    "batch_committed",
                    runId,
                    stepId = id,
                    phase = "Running",
                    checkpoint = result.checkpoint,
                    attempt = payload.attempt,
                    completedUnits = unitsAcc,
                )
                if (result.writerStopped) {
                    payload = payload.copy(writerStopped = true, checkpoint = result.checkpoint)
                    val persisted = store.commit(payload, runId)
                    persistWriterStopped(runId, payload)
                    return failStall(
                        runId,
                        payload,
                        id,
                        "写入者已停止",
                        writerReleased = persisted && stallAcknowledged(),
                    )
                }
                unitsAcc += result.completedUnits
                tracker.reportCompletedUnits(unitsAcc)
                publishFromTracker(blocking = true)
                if (result.done) {
                    batchDone = true
                } else if (result.checkpoint == previousCheckpoint) {
                    return failRecoverable(runId, payload, id, "checkpoint 未前进")
                } else {
                    previousCheckpoint = result.checkpoint
                }
            }
            tracker.enterValidating("正在校验 ${step.label}")
            publishFromTracker(blocking = true)
            diagnostics.emitMigration("validating", runId, stepId = id, phase = "Validating")
            val valid = step.validate(ctx)
            if (!valid) {
                return failRecoverable(runId, payload, id, "校验失败")
            }
            completed += id
            payload = payload.copy(
                completedStepIds = completed.toSet(),
                activeStepId = null,
                checkpoint = null,
            )
            if (!store.commit(payload, runId)) {
                return failRecoverable(runId, payload, id, "完成标记写入失败")
            }
        }
        tracker.enterCleaning("正在清理")
        publishFromTracker(blocking = true)
        diagnostics.emitMigration("cleanup_prepared", runId, phase = "Cleaning")
        payload = payload.copy(cleanupPhase = CleanupPhase.CLEANUP_PREPARED)
        if (!store.commit(payload, runId)) {
            return failRecoverable(runId, payload, null, "清理游标写入失败")
        }
        for (id in toRun) {
            steps.getValue(id).cleanup(context(runId, origin, fromVersion)) { }
            payload = payload.copy(cleanupPhase = CleanupPhase.ITEM_DONE, cleanupCursor = id)
            store.commit(payload, runId)
        }
        payload = payload.copy(cleanupPhase = CleanupPhase.VALIDATED)
        store.commit(payload, runId)
        diagnostics.emitMigration("cleanup_validated", runId, phase = "Cleaning")
        val committed = commitTerminal(runId, payload, completed)
        clearFlight()
        return if (committed) {
            diagnostics.emitMigration("terminal_committed", runId, phase = "Succeeded")
            MigrationEngineLog.info("result=Succeeded window=${plan.windowKind} completed=${completed.size}")
            val ctx = context(runId, origin, fromVersion)
            for (id in toRun) {
                steps.getValue(id).gcAfterCommit(ctx)
            }
            onTerminalGc()
            tracker.markTerminalCommitComplete()
            publishFromTracker(blocking = false)
            rememberTerminal(MigrationRunResult.Succeeded)
        } else {
            publishFailed(MigrationFailureKind.RECOVERABLE, null, "终态提交失败")
            MigrationRunResult.Failed(MigrationFailureKind.RECOVERABLE, null, "终态提交失败")
        }
    }

    private fun commitTerminal(
        runId: String,
        previous: MigrationPayload,
        completed: Set<String>,
    ): Boolean {
        val payload = previous.copy(
            lastAppliedVersionCode = targetVersion,
            completedStepIds = completed,
            activeStepId = null,
            checkpoint = null,
            cleanupPhase = CleanupPhase.TERMINAL_COMMITTED,
            runId = runId,
            writerLeaseRunId = runId,
            targetVersion = targetVersion,
            writerStopped = true,
        )
        val ok = store.commit(payload, runId)
        writerLeaseRunId = null
        return ok
    }

    private fun context(runId: String, origin: Int, fromVersion: Int) = object : MigrationStepContext {
        override val originVersion: Int = origin
        override val targetVersion: Int = this@VersionAwareMigrationEngine.targetVersion
        override val fromVersion: Int = fromVersion
        override val runId: String = runId
        override fun hasWriterLease(runId: String): Boolean =
            this@VersionAwareMigrationEngine.hasWriterLease(runId)
    }

    private fun alreadyTerminal(previous: MigrationPayload): Boolean {
        return previous.lastAppliedVersionCode == targetVersion &&
            previous.cleanupPhase == CleanupPhase.TERMINAL_COMMITTED &&
            previous.completedStepIds.containsAll(steps.keys)
    }

    private fun publishFromTracker(blocking: Boolean) {
        val message = tracker.publicMessage()
        notifyImportProgress(tracker.overallPercent, message)
        if (!exposeUpgradeChrome) return
        val showChrome = ColdStartHomeGate.shouldShowUpgradeChrome(tracker.state, upgradeChromeLatched)
        if (showChrome) upgradeChromeLatched = true
        _ui.value = tracker.runningPublicUi(blocking, message, showChrome, writerLeaseRunId)
    }

    private fun publishIdleOrDone() {
        tracker.markTerminalCommitComplete()
        notifyImportProgress(100, "")
        upgradeChromeLatched = false
        if (!exposeUpgradeChrome) return
        _ui.value = succeededPublicUi(writerLeaseRunId)
    }

    private fun publishFailed(kind: MigrationFailureKind, stepId: String?, message: String) {
        tracker.fail(stepId, 1, kind == MigrationFailureKind.RECOVERABLE, message)
        notifyImportProgress(tracker.overallPercent, message)
        MigrationEngineLog.warn("result=Failed kind=$kind step=$stepId msg=$message percent=${tracker.overallPercent}")
        upgradeChromeLatched = true
        if (!exposeUpgradeChrome) return
        _ui.value = tracker.failedPublicUi(kind, message, writerLeaseRunId)
    }

    private fun notifyImportProgress(percent: Int, label: String) {
        importProgress?.trySend(percent to label)
    }

    private fun rememberTerminal(result: MigrationRunResult): MigrationRunResult {
        if (!exposeUpgradeChrome && result is MigrationRunResult.Failed) {
            return result
        }
        processTerminal = result
        return result
    }

    private fun lastPayload(): MigrationPayload =
        (store.load() as? MigrationStoreLoad.Ok)?.snapshot?.payload ?: MigrationPayload()

    private fun persistWriterStopped(runId: String, payload: MigrationPayload) {
        store.commit(
            payload.copy(writerStopped = true, writerLeaseRunId = runId, runId = runId),
            runId,
        )
        writerLeaseRunId = null
    }

    private fun failPermanent(
        runId: String,
        payload: MigrationPayload,
        stepId: String?,
        message: String,
    ): MigrationRunResult {
        persistWriterStopped(runId, payload.copy(lastFailure = message, activeStepId = stepId))
        publishFailed(MigrationFailureKind.PERMANENT, stepId, message)
        clearFlight()
        return MigrationRunResult.Failed(MigrationFailureKind.PERMANENT, stepId, message, writerReleased = true)
    }

    private fun failRecoverable(
        runId: String,
        payload: MigrationPayload,
        stepId: String?,
        message: String,
    ): MigrationRunResult {
        persistWriterStopped(runId, payload.copy(lastFailure = message, activeStepId = stepId))
        publishFailed(MigrationFailureKind.RECOVERABLE, stepId, message)
        clearFlight()
        return MigrationRunResult.Failed(MigrationFailureKind.RECOVERABLE, stepId, message, writerReleased = true)
    }

    private fun failStall(
        runId: String,
        payload: MigrationPayload,
        stepId: String?,
        message: String,
        writerReleased: Boolean = true,
    ): MigrationRunResult {
        persistWriterStopped(runId, payload.copy(lastFailure = message, activeStepId = stepId))
        publishFailed(MigrationFailureKind.STALL, stepId, message)
        clearFlight()
        return MigrationRunResult.Failed(MigrationFailureKind.STALL, stepId, message, writerReleased = writerReleased)
    }

    private fun clearFlight() {
        inFlight = null
        boundTarget = null
        boundFingerprint = null
        boundTrigger = null
    }

    companion object {
        fun createProcessScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
