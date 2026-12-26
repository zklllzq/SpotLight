package com.xmankevin.lightspot.core.migration

import android.content.Context
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 1.5.1.05：阅读洞察周期快照从独立洞察库并进画像同一份存储。
 * 有旧快照才干活；校验成功后才清旧库。没有旧库或已经迁完则跳过，不弹升级页。
 */
object LightSpotV15105Migration {
    const val INSIGHT_MERGE_STEP_ID = "reading_insight_profile_v15105"

    fun declaration(): MigrationReleaseDeclaration = MigrationReleaseDeclaration(
        versionCode = 15105,
        changes = listOf(
            MigrationStepDescriptor(
                INSIGHT_MERGE_STEP_ID,
                15105,
                affectedStores = listOf("reading_insights", "ai_user_profile"),
            ),
        ),
    )

    fun steps(
        context: Context,
        io: CoroutineDispatcher = Dispatchers.IO,
        legacyStore: LegacyReadingInsightSnapshotStore = LegacyReadingInsightSnapshotStore(context, AppContainer.listSqlStore),
        profileStore: AiUserProfileDataStore = AppContainer.aiUserProfileDataStore,
    ): List<MigrationStep> = listOf(
        InsightMergeStep(io, legacyStore, profileStore),
    )

    private class InsightMergeStep(
        private val io: CoroutineDispatcher,
        private val legacyStore: LegacyReadingInsightSnapshotStore,
        private val profileStore: AiUserProfileDataStore,
    ) : MigrationStep {
        override val id = INSIGHT_MERGE_STEP_ID
        override val label = "把阅读洞察并进画像"

        override suspend fun inspect(context: MigrationStepContext): StepInspection =
            withContext(io) {
                val legacy = legacyStore.getAll()
                if (legacy.isEmpty()) {
                    return@withContext StepInspection(requiresWork = false, reason = "没有旧洞察快照")
                }
                val pending = !ReadingInsightProfileMigration.isMerged(legacy, profileStore.getInsightSnapshots())
                StepInspection(
                    requiresWork = pending,
                    reason = if (pending) "" else "洞察快照已在画像存储",
                )
            }

        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ): StepExecuteResult {
            context.assertWriterLease(context.runId)
            val moved = withContext(io) {
                ReadingInsightProfileMigration.migrateSnapshots(legacyStore.getAll(), profileStore)
            }
            reporter.onUnits(moved.coerceAtLeast(1))
            return StepExecuteResult(done = true, completedUnits = moved.coerceAtLeast(1))
        }

        override suspend fun validate(context: MigrationStepContext): Boolean =
            withContext(io) {
                val legacy = legacyStore.getAll()
                if (legacy.isEmpty()) return@withContext true
                val ok = ReadingInsightProfileMigration.isMerged(legacy, profileStore.getInsightSnapshots())
                if (ok) legacyStore.clearAll()
                ok && legacyStore.getAll().isEmpty()
            }
    }
}
