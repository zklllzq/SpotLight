package com.xmankevin.lightspot.core.migration

import android.content.Context
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.profile.loadReadingFactHeapLookup
import com.xmankevin.lightspot.data.insight.profile.rewriteReadingFactsForCurrentHeaps
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 1.5.1.06：阅读事实记下分流组编号和组名，并不再把档位当一年字段。
 * 仍在分流组里的旧阅读补当前组名；已经离开组的不补。没有阅读事实则跳过。
 */
object LightSpotV15106Migration {
    const val READING_FACT_HEAP_STEP_ID = "reading_fact_heap_v15106"

    fun declaration(): MigrationReleaseDeclaration = MigrationReleaseDeclaration(
        versionCode = 15106,
        changes = listOf(
            MigrationStepDescriptor(
                READING_FACT_HEAP_STEP_ID,
                15106,
                affectedStores = listOf("ai_user_profile", "inbox_triage"),
            ),
        ),
    )

    fun steps(
        context: Context,
        io: CoroutineDispatcher = Dispatchers.IO,
        profileStore: AiUserProfileDataStore = AppContainer.aiUserProfileDataStore,
        triageStore: InboxTriageDataStore = AppContainer.inboxTriageDataStore,
    ): List<MigrationStep> = listOf(
        ReadingFactHeapStep(io, profileStore, triageStore),
    )

    private class ReadingFactHeapStep(
        private val io: CoroutineDispatcher,
        private val profileStore: AiUserProfileDataStore,
        private val triageStore: InboxTriageDataStore,
    ) : MigrationStep {
        override val id = READING_FACT_HEAP_STEP_ID
        override val label = "给阅读事实补上分流组名"

        override suspend fun inspect(context: MigrationStepContext): StepInspection =
            withContext(io) {
                val facts = profileStore.getProfile()?.readingFacts.orEmpty()
                if (facts.isEmpty()) {
                    return@withContext StepInspection(requiresWork = false, reason = "没有阅读事实")
                }
                val pending = rewriteReadingFactsForCurrentHeaps(facts, loadReadingFactHeapLookup(triageStore)) != facts
                StepInspection(
                    requiresWork = pending,
                    reason = if (pending) "" else "阅读事实已记下组名",
                )
            }

        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ): StepExecuteResult {
            context.assertWriterLease(context.runId)
            val moved = withContext(io) {
                val profile = profileStore.getProfile() ?: return@withContext 0
                val next = rewriteReadingFactsForCurrentHeaps(
                    profile.readingFacts,
                    loadReadingFactHeapLookup(triageStore),
                )
                if (next != profile.readingFacts) {
                    profileStore.updateProfile { current -> (current ?: profile).copy(readingFacts = next) }
                }
                next.size
            }
            reporter.onUnits(moved.coerceAtLeast(1))
            return StepExecuteResult(done = true, completedUnits = moved.coerceAtLeast(1))
        }

        override suspend fun validate(context: MigrationStepContext): Boolean =
            withContext(io) {
                val facts = profileStore.getProfile()?.readingFacts.orEmpty()
                if (facts.isEmpty()) return@withContext true
                rewriteReadingFactsForCurrentHeaps(facts, loadReadingFactHeapLookup(triageStore)) == facts
            }
    }
}
