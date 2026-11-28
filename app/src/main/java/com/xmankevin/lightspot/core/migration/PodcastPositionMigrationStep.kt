package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.core.diagnostics.AppStructuredDiagnostics
import com.xmankevin.lightspot.core.diagnostics.DiagnosticDomain
import com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticEvent
import com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticSink
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackPositionStore
import com.xmankevin.lightspot.data.podcast.PodcastPositionMigration

class PodcastPositionMigrationStep(
    private val loadLegacyById: suspend () -> Map<String, Long>,
    private val loadStoreKeys: suspend () -> Set<String>,
    private val putIfAbsent: suspend (podcastId: String, positionMs: Long) -> Boolean,
    private val diagnostics: StructuredDiagnosticSink = AppStructuredDiagnostics.shared,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    override val id: String = PodcastPositionMigration.STEP_ID,
) : MigrationStep {
    override val label: String = "拷贝播客进度"

    override suspend fun inspect(context: MigrationStepContext): StepInspection {
        val copies = PodcastPositionMigration.copiesToApply(loadLegacyById(), loadStoreKeys())
        return StepInspection(copies.isNotEmpty(), copies.size)
    }

    override suspend fun execute(
        context: MigrationStepContext,
        checkpoint: String?,
        reporter: MigrationReporter,
    ): StepExecuteResult {
        context.assertWriterLease(context.runId)
        val copies = PodcastPositionMigration.copiesToApply(loadLegacyById(), loadStoreKeys())
        if (copies.isEmpty()) {
            diagnostics.emit(
                StructuredDiagnosticEvent(
                    timestampMs = clockMs(),
                    domain = DiagnosticDomain.MIGRATION,
                    event = PodcastPositionMigration.EVENT_NOOP,
                    runId = context.runId,
                    stepId = id,
                    completedUnits = 0,
                ),
            )
            return StepExecuteResult(completedUnits = 0)
        }
        var copied = 0
        var kept = 0
        for ((id, ms) in copies) {
            if (putIfAbsent(id, ms)) copied++ else kept++
            reporter.onUnits(1)
        }
        diagnostics.emit(
            StructuredDiagnosticEvent(
                timestampMs = clockMs(),
                domain = DiagnosticDomain.MIGRATION,
                event = when {
                    copied > 0 -> PodcastPositionMigration.EVENT_COPIED
                    kept > 0 -> PodcastPositionMigration.EVENT_KEPT_STORE
                    else -> PodcastPositionMigration.EVENT_NOOP
                },
                runId = context.runId,
                stepId = id,
                completedUnits = copied,
                totalUnits = copies.size,
            ),
        )
        return StepExecuteResult(completedUnits = 0)
    }

    companion object {
        fun fromStores(
            loadLegacyById: suspend () -> Map<String, Long>,
            positionStore: PodcastPlaybackPositionStore,
            diagnostics: StructuredDiagnosticSink = AppStructuredDiagnostics.shared,
            stepId: String = PodcastPositionMigration.STEP_ID,
        ): PodcastPositionMigrationStep = PodcastPositionMigrationStep(
            loadLegacyById = loadLegacyById,
            loadStoreKeys = { positionStore.ids() },
            putIfAbsent = { id, ms -> positionStore.putIfAbsent(id, ms) },
            diagnostics = diagnostics,
            id = stepId,
        )
    }
}
