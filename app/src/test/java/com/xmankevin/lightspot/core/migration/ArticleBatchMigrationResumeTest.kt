package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleBatchMigrationResumeTest {

    @Test
    fun articleBlocks_resumeFromCheckpoint_afterInjectedFailure() = runBlocking {
        assertResumesAfterInjectedFailure("article_blocks_v14807")
    }

    @Test
    fun eventCards_resumeFromCheckpoint_afterInjectedFailure() = runBlocking {
        assertResumesAfterInjectedFailure("event_cards_v14807")
    }

    @Test
    fun svgImages_resumeFromCheckpoint_afterInjectedFailure() = runBlocking {
        assertResumesAfterInjectedFailure("svg_images_v14807")
    }

    private suspend fun assertResumesAfterInjectedFailure(stepId: String) {
        val processed = mutableListOf<String>()
        val links = (1..5).map { "l$it" }
        val step = object : MigrationStep {
            override val id = stepId
            override val label = stepId
            override suspend fun inspect(context: MigrationStepContext) = StepInspection(true, links.size)
            override suspend fun execute(
                context: MigrationStepContext,
                checkpoint: String?,
                reporter: MigrationReporter,
            ): StepExecuteResult {
                val batch = ArticleBatchCheckpoint.nextLinks(links, ArticleBatchCheckpoint.decode(checkpoint))
                val item = batch.first()
                if (item == "l3" && "l3" !in processed) {
                    processed += item
                    error("injected failure")
                }
                processed += item
                reporter.onUnits(1)
                return StepExecuteResult(
                    checkpoint = item,
                    completedUnits = 1,
                    done = item == links.last(),
                )
            }
        }
        val registry = MigrationRegistry.fromDeclarations(
            listOf(
                MigrationReleaseDeclaration(
                    versionCode = 14807,
                    changes = listOf(MigrationStepDescriptor(stepId, 14807)),
                ),
            ),
        )
        val store = MigrationVersionStore(
            backend = InMemoryMigrationSlotBackend(),
            manifestFingerprint = registry.manifestFingerprint(),
        )
        fun engine(): VersionAwareMigrationEngine = VersionAwareMigrationEngine(
            registry = registry,
            store = store,
            steps = mapOf(step.id to step),
            targetVersionProvider = { 14807 },
            originVersion = { 14806 },
            bootstrapSource = { MigrationBootstrapSource.LEGACY_BASELINE_14807 },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
        val first = engine().run()
        assertTrue(first is MigrationRunResult.Failed)
        val second = engine().run()
        assertTrue(second is MigrationRunResult.Succeeded)
        assertEquals(links.toSet(), processed.toSet())
    }

    @Test
    fun shrinkingPending_overBatchSize_completesTailInsteadOfValidateFail() = runBlocking {
        val pending = (1..100).map { "https://example.com/$it" }.toMutableList()
        val processed = mutableListOf<String>()
        val step = object : MigrationStep {
            override val id = "article_blocks_v14807"
            override val label = id
            override suspend fun inspect(context: MigrationStepContext) =
                StepInspection(pending.isNotEmpty(), pending.size)
            override suspend fun execute(
                context: MigrationStepContext,
                checkpoint: String?,
                reporter: MigrationReporter,
            ): StepExecuteResult {
                val remaining = pending.toList()
                val batch = ArticleBatchCheckpoint.nextLinks(
                    remaining,
                    ArticleBatchCheckpoint.decode(checkpoint),
                )
                for (link in batch) {
                    processed += link
                    pending.remove(link)
                    reporter.onUnits(1)
                }
                val last = batch.lastOrNull()
                val done = remaining.isEmpty() ||
                    (batch.isNotEmpty() && ArticleBatchCheckpoint.isComplete(batch.size))
                return StepExecuteResult(
                    checkpoint = ArticleBatchCheckpoint.encode(last),
                    completedUnits = batch.size,
                    done = done,
                )
            }
            override suspend fun validate(context: MigrationStepContext): Boolean = pending.isEmpty()
        }
        val registry = MigrationRegistry.fromDeclarations(
            listOf(
                MigrationReleaseDeclaration(
                    versionCode = 14807,
                    changes = listOf(MigrationStepDescriptor(step.id, 14807)),
                ),
            ),
        )
        val store = MigrationVersionStore(
            backend = InMemoryMigrationSlotBackend(),
            manifestFingerprint = registry.manifestFingerprint(),
        )
        val engine = VersionAwareMigrationEngine(
            registry = registry,
            store = store,
            steps = mapOf(step.id to step),
            targetVersionProvider = { 14807 },
            originVersion = { 14806 },
            bootstrapSource = { MigrationBootstrapSource.LEGACY_BASELINE_14807 },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
        val result = engine.run()
        assertTrue(result is MigrationRunResult.Succeeded)
        assertEquals(100, processed.size)
        assertEquals((1..100).map { "https://example.com/$it" }, processed)
    }
}

class ImplicitMigrationEntryGuardTest {

    @Test
    fun appContainer_andStores_doNotScheduleOldWorkers() {
        val roots = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot"),
            File("../app/src/main/java/com/xmankevin/lightspot"),
        )
        val root = roots.first { it.isDirectory }
        val app = File(root, "AppContainer.kt").readCode()
        assertTrue(!app.hasCode("normalizePodcastTtsToSystemOnly()"))
        assertTrue(!app.hasCode("migrateAndPruneExecutionDetailCache()"))
        assertTrue(!app.hasCode("applyEngineOwnedMigrations()"))
        root.walkTopDown()
            .filter { it.name.endsWith("MigrationWorker.kt") }
            .forEach { file ->
                val text = file.readCode()
                assertTrue("${file.name} 仍有 runUntilComplete", !text.hasCode("fun runUntilComplete"))
                assertTrue("${file.name} 仍有 fun schedule", !text.hasCode("fun schedule("))
            }
    }
}
