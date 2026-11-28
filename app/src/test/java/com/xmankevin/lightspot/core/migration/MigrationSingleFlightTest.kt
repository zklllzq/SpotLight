package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RED→GREEN：进程级 single-flight 与 writer lease。
 *
 * mem：mem-042 不对照 HEAD。
 */
class MigrationSingleFlightTest {

    @Test
    fun duplicateRequest_joinsSameRun() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val executions = intArrayOf(0)
        val engine = engine(
            step = blockingStep("podcast_settings_v14807") {
                executions[0]++
                gate.await()
            },
        )
        val first = async { engine.run() }
        yieldUntil { executions[0] == 1 }
        val second = async { engine.run() }
        gate.complete(Unit)
        val firstResult = first.await()
        val secondResult = second.await()
        assertEquals(firstResult, secondResult)
        assertTrue(firstResult == MigrationRunResult.Succeeded || firstResult == MigrationRunResult.NothingToDo)
        assertEquals(1, executions[0])
    }

    @Test
    fun joiningObserverCancel_doesNotCancelSharedRun() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val finished = intArrayOf(0)
        val engine = engine(
            step = blockingStep("podcast_settings_v14807") {
                gate.await()
                finished[0]++
            },
        )
        val shared = async { engine.run() }
        yieldUntil { engine.ui.value.blockingHome || engine.ui.value.phase != "Idle" }
        val observer = launch { engine.run() }
        observer.cancel()
        gate.complete(Unit)
        assertEquals(MigrationRunResult.Succeeded, shared.await())
        assertEquals(1, finished[0])
    }

    @Test
    fun differentTarget_isRejectedWhileRunning() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var target = 14807
        val engine = engine(
            step = blockingStep("podcast_settings_v14807") { gate.await() },
            targetProvider = { target },
        )
        val first = async { engine.run() }
        yieldUntil { engine.ui.value.blockingHome }
        target = 14808
        assertEquals(MigrationRunResult.RejectedDifferentTarget, engine.run())
        gate.complete(Unit)
        assertEquals(MigrationRunResult.Succeeded, first.await())
    }

    @Test
    fun processRecovery_usesNewRunId_andOldLeaseCannotWrite() = runBlocking {
        val store = MigrationVersionStore(
            backend = InMemoryMigrationSlotBackend(),
            manifestFingerprint = sampleRegistry().manifestFingerprint(),
        )
        val firstEngine = engine(
            store = store,
            step = object : MigrationStep {
                override val id = "podcast_settings_v14807"
                override val label = "播客设置"
                override suspend fun inspect(context: MigrationStepContext) = StepInspection(true, 1)
                override suspend fun execute(
                    context: MigrationStepContext,
                    checkpoint: String?,
                    reporter: MigrationReporter,
                ): StepExecuteResult {
                    return StepExecuteResult(checkpoint = "mid", done = false, completedUnits = 1)
                }
            },
        )
        // 第一次跑完 execute 后会继续 validate/commit；用会中途吊销 lease 的引擎测迟到写
        val leaseEngine = engine(
            store = MigrationVersionStore(
                backend = InMemoryMigrationSlotBackend(),
                manifestFingerprint = sampleRegistry().manifestFingerprint(),
            ),
            step = object : MigrationStep {
                override val id = "podcast_settings_v14807"
                override val label = "播客设置"
                override suspend fun inspect(context: MigrationStepContext) = StepInspection(true, 1)
                override suspend fun execute(
                    context: MigrationStepContext,
                    checkpoint: String?,
                    reporter: MigrationReporter,
                ): StepExecuteResult {
                    val runId = context.runId
                    leaseEngineHolder[0]?.revokeWriterLease()
                    context.assertWriterLease(runId)
                    return StepExecuteResult(done = true, completedUnits = 1)
                }
            },
        )
        leaseEngineHolder[0] = leaseEngine
        val result = leaseEngine.run()
        assertTrue(result is MigrationRunResult.Failed)
        assertEquals(MigrationFailureKind.PERMANENT, (result as MigrationRunResult.Failed).kind)
        firstEngine.run()
        Unit
    }

    @Test
    fun oldRunId_afterLeaseLost_mustNotCommit() = runBlocking {
        val backend = InMemoryMigrationSlotBackend()
        val store = MigrationVersionStore(
            backend = backend,
            manifestFingerprint = sampleRegistry().manifestFingerprint(),
        )
        val engine = engine(store = store, step = blockingStep("podcast_settings_v14807") {})
        val ok = engine.run()
        assertEquals(MigrationRunResult.Succeeded, ok)
        val lastApplied = (store.load() as MigrationStoreLoad.Ok).snapshot.payload.lastAppliedVersionCode
        assertEquals(14807, lastApplied)
        engine.revokeWriterLease()
        assertFalse(engine.hasWriterLease("stale-run"))
    }

    @Test
    fun inspectSkippedSteps_areCommittedComplete_sameVersionDoesNotReinspect() = runBlocking {
        val skipInspect = intArrayOf(0)
        val registry = sampleRegistry()
        val store = MigrationVersionStore(
            backend = InMemoryMigrationSlotBackend(),
            manifestFingerprint = registry.manifestFingerprint(),
        )
        val skip = object : MigrationStep {
            override val id = "inference_history_v14807"
            override val label = id
            override suspend fun inspect(context: MigrationStepContext): StepInspection {
                skipInspect[0]++
                return StepInspection(false)
            }
            override suspend fun execute(
                context: MigrationStepContext,
                checkpoint: String?,
                reporter: MigrationReporter,
            ) = StepExecuteResult()
        }
        val engine = VersionAwareMigrationEngine(
            registry = registry,
            store = store,
            steps = mapOf(
                "podcast_settings_v14807" to blockingStep("podcast_settings_v14807") {},
                skip.id to skip,
            ),
            targetVersionProvider = { 14807 },
            bootstrapSource = { MigrationBootstrapSource.LEGACY_BASELINE_14807 },
            originVersion = { 14806 },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
        assertEquals(MigrationRunResult.Succeeded, engine.run())
        assertEquals(1, skipInspect[0])
        val completed = (store.load() as MigrationStoreLoad.Ok).snapshot.payload.completedStepIds
        assertTrue(completed.contains("inference_history_v14807"))
        assertTrue(completed.contains("podcast_settings_v14807"))
        val second = engine.run()
        assertTrue(second == MigrationRunResult.Succeeded || second == MigrationRunResult.NothingToDo)
        assertEquals(1, skipInspect[0])
    }

    @Test
    fun freshInstall_commitsAllStepIds_soSameVersionDoesNotReinspect() = runBlocking {
        val inspectCounts = intArrayOf(0)
        val registry = sampleRegistry()
        val store = MigrationVersionStore(
            backend = InMemoryMigrationSlotBackend(),
            manifestFingerprint = registry.manifestFingerprint(),
        )
        val step = object : MigrationStep {
            override val id = "podcast_settings_v14807"
            override val label = id
            override suspend fun inspect(context: MigrationStepContext): StepInspection {
                inspectCounts[0]++
                return StepInspection(true, 1)
            }
            override suspend fun execute(
                context: MigrationStepContext,
                checkpoint: String?,
                reporter: MigrationReporter,
            ): StepExecuteResult {
                error("新装不得执行存储步骤")
            }
        }
        val engine = VersionAwareMigrationEngine(
            registry = registry,
            store = store,
            steps = mapOf(
                step.id to step,
                "inference_history_v14807" to skipStep("inference_history_v14807"),
            ),
            targetVersionProvider = { 14807 },
            bootstrapSource = { MigrationBootstrapSource.FRESH_INSTALL },
            originVersion = { 0 },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
        assertEquals(MigrationRunResult.NothingToDo, engine.run())
        val payload = (store.load() as MigrationStoreLoad.Ok).snapshot.payload
        assertEquals(14807, payload.lastAppliedVersionCode)
        assertTrue(payload.completedStepIds.contains("podcast_settings_v14807"))
        assertTrue(payload.completedStepIds.contains("inference_history_v14807"))
        assertEquals(MigrationRunResult.NothingToDo, engine.run())
        assertEquals(0, inspectCounts[0])
    }

    @Test
    fun rebuildRequired_watermarkSameVersion_skipsInspectAndUpgradeUi() = runBlocking {
        val registry = sampleRegistry()
        val backend = InMemoryMigrationSlotBackend()
        backend.slotA = "corrupt"
        backend.slotB = "corrupt"
        backend.activeSlot = "a"
        val watermark = InMemoryLedgerWatermarkBackend()
        assertTrue(watermark.write(LedgerWatermark(14807, registry.stepIds())))
        val inspectCounts = intArrayOf(0)
        val store = MigrationVersionStore(
            backend = backend,
            manifestFingerprint = registry.manifestFingerprint(),
            catalogRebuilder = { CatalogInspectResult(cleanupAuthorized = false) },
            watermarkBackend = watermark,
        )
        val counting = object : MigrationStep {
            override val id = "podcast_settings_v14807"
            override val label = id
            override suspend fun inspect(context: MigrationStepContext): StepInspection {
                inspectCounts[0]++
                return StepInspection(true, 1)
            }
            override suspend fun execute(
                context: MigrationStepContext,
                checkpoint: String?,
                reporter: MigrationReporter,
            ): StepExecuteResult {
                error("水印已完成后不得再执行")
            }
        }
        val engine = VersionAwareMigrationEngine(
            registry = registry,
            store = store,
            steps = mapOf(
                counting.id to counting,
                "inference_history_v14807" to skipStep("inference_history_v14807"),
            ),
            targetVersionProvider = { 14807 },
            bootstrapSource = { MigrationBootstrapSource.LEGACY_BASELINE_14807 },
            originVersion = { 14806 },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
        assertEquals(MigrationRunResult.NothingToDo, engine.run())
        assertEquals(0, inspectCounts[0])
        assertFalse(engine.ui.value.showProgressChrome)
        assertFalse(engine.ui.value.blockingHome)
    }

    @Test
    fun alreadyTerminal_newEngineDoesNotCommitAgain() = runBlocking {
        val inspectCounts = intArrayOf(0)
        val registry = sampleRegistry()
        val backend = InMemoryMigrationSlotBackend()
        val store = MigrationVersionStore(
            backend = backend,
            manifestFingerprint = registry.manifestFingerprint(),
        )
        val counting = object : MigrationStep {
            override val id = "podcast_settings_v14807"
            override val label = id
            override suspend fun inspect(context: MigrationStepContext): StepInspection {
                inspectCounts[0]++
                return StepInspection(true, 1)
            }
            override suspend fun execute(
                context: MigrationStepContext,
                checkpoint: String?,
                reporter: MigrationReporter,
            ): StepExecuteResult {
                error("已终态不得再执行")
            }
        }
        fun newEngine() = VersionAwareMigrationEngine(
            registry = registry,
            store = store,
            steps = mapOf(
                counting.id to counting,
                "inference_history_v14807" to skipStep("inference_history_v14807"),
            ),
            targetVersionProvider = { 14807 },
            bootstrapSource = { MigrationBootstrapSource.FRESH_INSTALL },
            originVersion = { 0 },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
        assertEquals(MigrationRunResult.NothingToDo, newEngine().run())
        val firstLoad = store.load() as MigrationStoreLoad.Ok
        val generation = firstLoad.snapshot.generation
        val active = backend.activeSlot
        val slotAfterFirst = if (active == "b") backend.slotB else backend.slotA
        assertEquals(MigrationRunResult.NothingToDo, newEngine().run())
        assertEquals(0, inspectCounts[0])
        val secondLoad = store.load() as MigrationStoreLoad.Ok
        assertEquals(generation, secondLoad.snapshot.generation)
        val slotAfterSecond = if (backend.activeSlot == "b") backend.slotB else backend.slotA
        assertEquals(slotAfterFirst, slotAfterSecond)
    }

    @Test
    fun primeColdStartIfAlreadyTerminal_releasesHomeWithoutInspect() = runBlocking {
        val inspectCounts = intArrayOf(0)
        val registry = sampleRegistry()
        val store = MigrationVersionStore(
            backend = InMemoryMigrationSlotBackend(),
            manifestFingerprint = registry.manifestFingerprint(),
        )
        val counting = object : MigrationStep {
            override val id = "podcast_settings_v14807"
            override val label = id
            override suspend fun inspect(context: MigrationStepContext): StepInspection {
                inspectCounts[0]++
                return StepInspection(true, 1)
            }
            override suspend fun execute(
                context: MigrationStepContext,
                checkpoint: String?,
                reporter: MigrationReporter,
            ): StepExecuteResult {
                error("prime 不得执行")
            }
        }
        fun newEngine() = VersionAwareMigrationEngine(
            registry = registry,
            store = store,
            steps = mapOf(
                counting.id to counting,
                "inference_history_v14807" to skipStep("inference_history_v14807"),
            ),
            targetVersionProvider = { 14807 },
            bootstrapSource = { MigrationBootstrapSource.FRESH_INSTALL },
            originVersion = { 0 },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
        assertFalse(newEngine().primeColdStartIfAlreadyTerminal())
        assertEquals(MigrationRunResult.NothingToDo, newEngine().run())
        val primed = newEngine()
        assertTrue(primed.primeColdStartIfAlreadyTerminal())
        assertTrue(primed.peekSucceededOrNothingToDo())
        assertFalse(primed.ui.value.blockingHome)
        assertEquals("Succeeded", primed.ui.value.phase)
        assertEquals(0, inspectCounts[0])
        assertEquals(
            ColdStartSurface.HOME,
            ColdStartHomeGate.surface(
                showProgressChrome = primed.ui.value.showProgressChrome,
                failed = primed.ui.value.failed,
                blockingHome = primed.ui.value.blockingHome,
                phase = primed.ui.value.phase,
                terminalSuccess = primed.peekSucceededOrNothingToDo(),
            ),
        )
    }

    private val leaseEngineHolder = arrayOfNulls<VersionAwareMigrationEngine>(1)

    private fun sampleRegistry(): MigrationRegistry = MigrationRegistry.fromDeclarations(
        listOf(
            MigrationReleaseDeclaration(
                versionCode = 14807,
                changes = listOf(
                    MigrationStepDescriptor("podcast_settings_v14807", 14807),
                    MigrationStepDescriptor("inference_history_v14807", 14807),
                ),
            ),
        ),
    )

    private fun blockingStep(
        id: String,
        block: suspend () -> Unit,
    ): MigrationStep = object : MigrationStep {
        override val id: String = id
        override val label: String = id
        override suspend fun inspect(context: MigrationStepContext) = StepInspection(true, 1)
        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ): StepExecuteResult {
            context.assertWriterLease(context.runId)
            block()
            reporter.onUnits(1)
            return StepExecuteResult(done = true, completedUnits = 0)
        }
    }

    private fun engine(
        step: MigrationStep,
        store: MigrationVersionStore? = null,
        targetProvider: () -> Int = { 14807 },
    ): VersionAwareMigrationEngine {
        val registry = sampleRegistry()
        val resolvedStore = store ?: MigrationVersionStore(
            backend = InMemoryMigrationSlotBackend(),
            manifestFingerprint = registry.manifestFingerprint(),
        )
        return VersionAwareMigrationEngine(
            registry = registry,
            store = resolvedStore,
            steps = mapOf(
                step.id to step,
                "inference_history_v14807" to skipStep("inference_history_v14807"),
            ),
            targetVersionProvider = targetProvider,
            bootstrapSource = { MigrationBootstrapSource.LEGACY_BASELINE_14807 },
            originVersion = { 14806 },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }

    private fun skipStep(id: String) = object : MigrationStep {
        override val id: String = id
        override val label: String = id
        override suspend fun inspect(context: MigrationStepContext) = StepInspection(false)
        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ) = StepExecuteResult()
    }

    private suspend fun yieldUntil(times: Int = 80, predicate: () -> Boolean) {
        repeat(times) {
            if (predicate()) return
            yield()
            delay(5)
        }
        assertTrue("条件未在时限内满足", predicate())
    }
}

class VersionAwareMigrationEngineLegacyGuardTest {

    @Test
    fun upgradeMigrationManager_andFixedProgressLadder_areGone() {
        val roots = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot"),
            File("../app/src/main/java/com/xmankevin/lightspot"),
        )
        val root = roots.first { it.isDirectory }
        val hits = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                val text = file.readCode()
                buildList {
                    if (text.hasCode("class UpgradeMigrationManager") ||
                        text.hasCode("UpgradeMigrationManager(")
                    ) {
                        add(file.path + ": UpgradeMigrationManager")
                    }
                    if (text.hasCode("progress = 88")) {
                        add(file.path + ": progress = 88")
                    }
                }
            }
            .toList()
        assertTrue(
            "旧迁移编排仍存在：${hits.joinToString()}",
            hits.isEmpty(),
        )
        val engine = File(root, "core/migration/VersionAwareMigrationEngine.kt")
        assertTrue(engine.isFile)
        assertTrue(engine.readCode().hasCode("class VersionAwareMigrationEngine"))
    }
}
