package com.xmankevin.lightspot.core.migration

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigImportMigrationReinspectTest {

    @Test
    fun afterTerminalUpgrade_importReinspectsAndRunsDirtyStep() = runBlocking {
        val executions = AtomicInteger(0)
        val cleanups = AtomicInteger(0)
        val created = engine(
            step = object : MigrationStep {
                override val id = "podcast_settings_v14807"
                override val label = id
                override suspend fun inspect(context: MigrationStepContext): StepInspection {
                    return StepInspection(context.fromVersion < 14807, 1)
                }
                override suspend fun execute(
                    context: MigrationStepContext,
                    checkpoint: String?,
                    reporter: MigrationReporter,
                ): StepExecuteResult {
                    executions.incrementAndGet()
                    reporter.onUnits(1)
                    return StepExecuteResult(done = true, completedUnits = 0)
                }
                override suspend fun cleanup(
                    context: MigrationStepContext,
                    reporter: MigrationReporter,
                ) {
                    cleanups.incrementAndGet()
                }
            },
        )
        assertEquals(MigrationRunResult.Succeeded, created.run())
        assertEquals(1, executions.get())
        assertEquals(MigrationRunResult.Succeeded, created.run())
        assertEquals(1, executions.get())

        val percents = mutableListOf<Int>()
        val result = created.runAfterConfigImport { percent, _ -> percents += percent }
        assertTrue(result == MigrationRunResult.Succeeded || result == MigrationRunResult.NothingToDo)
        assertEquals(2, executions.get())
        assertEquals(2, cleanups.get())
        assertFalse(created.ui.value.blockingHome)
        assertFalse(created.ui.value.showProgressChrome)
        assertFalse(created.ui.value.failed)
        assertTrue(percents.isNotEmpty())
        assertEquals(100, percents.last())
    }

    @Test
    fun importTrigger_doesNotShowUpgradeChromeWhileRunning() = runBlocking {
        val importing = java.util.concurrent.atomic.AtomicBoolean(false)
        lateinit var created: VersionAwareMigrationEngine
        created = engine(
            step = object : MigrationStep {
                override val id = "podcast_settings_v14807"
                override val label = id
                override suspend fun inspect(context: MigrationStepContext) = StepInspection(true, 1)
                override suspend fun execute(
                    context: MigrationStepContext,
                    checkpoint: String?,
                    reporter: MigrationReporter,
                ): StepExecuteResult {
                    if (importing.get()) {
                        assertFalse(created.ui.value.showProgressChrome)
                        assertFalse(created.ui.value.blockingHome)
                    }
                    reporter.onUnits(1)
                    return StepExecuteResult(done = true)
                }
            },
        )
        created.run()
        importing.set(true)
        created.runAfterConfigImport()
        assertFalse(created.ui.value.showProgressChrome)
        assertFalse(created.ui.value.blockingHome)
    }

    private fun engine(step: MigrationStep): VersionAwareMigrationEngine {
        val registry = sampleRegistry()
        return VersionAwareMigrationEngine(
            registry = registry,
            store = MigrationVersionStore(
                backend = InMemoryMigrationSlotBackend(),
                manifestFingerprint = registry.manifestFingerprint(),
            ),
            steps = mapOf(
                step.id to step,
                "inference_history_v14807" to object : MigrationStep {
                    override val id = "inference_history_v14807"
                    override val label = id
                    override suspend fun inspect(context: MigrationStepContext) = StepInspection(false)
                    override suspend fun execute(
                        context: MigrationStepContext,
                        checkpoint: String?,
                        reporter: MigrationReporter,
                    ) = StepExecuteResult()
                },
            ),
            targetVersionProvider = { 14807 },
            bootstrapSource = { MigrationBootstrapSource.LEGACY_BASELINE_14807 },
            originVersion = { 14806 },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }

    private fun sampleRegistry(): MigrationRegistry = MigrationRegistry.fromDeclarations(
        listOf(
            MigrationReleaseDeclaration(
                versionCode = 14807,
                changes = listOf(
                    MigrationStepDescriptor(
                        id = "podcast_settings_v14807",
                        introducedIn = 14807,
                    ),
                    MigrationStepDescriptor(
                        id = "inference_history_v14807",
                        introducedIn = 14807,
                        dependsOn = listOf("podcast_settings_v14807"),
                    ),
                ),
            ),
        ),
    )
}
