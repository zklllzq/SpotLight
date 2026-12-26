package com.xmankevin.lightspot.core.migration

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class LightSpotV15105MigrationTest {

    private val app: Application = ApplicationProvider.getApplicationContext()

    private val ctx = object : MigrationStepContext {
        override val originVersion = 15104
        override val targetVersion = 15105
        override val runId = "run-v15105"
        override fun hasWriterLease(runId: String) = true
    }

    /** 画像存储按进程共用一份文件，每个用例从空画像开始。 */
    @Before
    fun clearProfileStore() = runBlocking { AiUserProfileDataStore(app).clearAll() }

    @Test
    fun overlay15104to15105_declaresInsightMergeAfter15104() {
        val codes = LightSpotMigrationManifest.declarations().map { it.versionCode }
        assertTrue("清单必须登记 15105", 15105 in codes)
        assertEquals("15105 必须接在 15104 后面", 15104, codes[codes.indexOf(15105) - 1])

        val decl = LightSpotV15105Migration.declaration()
        assertFalse(decl.noStorageChanges)
        assertEquals(listOf("reading_insights", "ai_user_profile"), decl.changes.single().affectedStores)

        val plan = LightSpotMigrationManifest.registry().plan(15104, 15105)
        assertEquals(listOf(15105), plan.mergedVersionCodes)
        assertEquals(listOf(LightSpotV15105Migration.INSIGHT_MERGE_STEP_ID), plan.candidateStepIds)
    }

    @Test
    fun factory_wiresTheStepWithContext() {
        val factory = SourceGuard.read("core/migration/LightSpotMigrationFactory.kt")
        assertTrue(factory.hasCode("LightSpotV15105Migration.steps(ctx)"))
    }

    @Test
    fun legacySnapshotsRequireWorkAndMergeIntoProfile() = runBlocking {
        val profileStore = AiUserProfileDataStore(app)
        val db = ListSqlStore(app)
        val legacy = LegacyReadingInsightSnapshotStore(app, db)
        profileStore.setProfile(AiUserProfile(readerSummary = "偏好芯片", generatedAtMillis = 1_700_000_000_000L))
        db.putLegacyReadingInsights(
            ReadingInsightSnapshot(
                id = "legacy-week",
                periodLabel = "本周",
                generatedAt = 1_700_000_100_000L,
                focusTopics = listOf("芯片"),
            ),
        )
        val step = LightSpotV15105Migration.steps(
            context = app,
            io = Dispatchers.Unconfined,
            legacyStore = legacy,
            profileStore = profileStore,
        ).single()
        assertTrue(step.inspect(ctx).requiresWork)
        step.execute(ctx, null) {}
        assertEquals("legacy-week", profileStore.getInsightSnapshots().single().id)
        assertEquals("偏好芯片", profileStore.getProfile()?.readerSummary)
        assertTrue(step.validate(ctx))
        assertTrue("校验成功前旧库还在，校验后才清", legacy.getAll().isEmpty())
        assertFalse(step.inspect(ctx).requiresWork)
    }

    @Test
    fun repeatedPeriodsInLegacyStore_mergeNewestAndPassValidation() = runBlocking {
        val profileStore = AiUserProfileDataStore(app)
        val db = ListSqlStore(app)
        val legacy = LegacyReadingInsightSnapshotStore(app, db)
        db.putLegacyReadingInsights(
            ReadingInsightSnapshot(id = "week-old", periodLabel = "本周", generatedAt = 100L),
            ReadingInsightSnapshot(id = "week-new", periodLabel = "本周", generatedAt = 300L),
            ReadingInsightSnapshot(id = "last-week", periodLabel = "上周", generatedAt = 200L),
        )
        val step = LightSpotV15105Migration.steps(app, Dispatchers.Unconfined, legacy, profileStore).single()
        assertTrue(step.inspect(ctx).requiresWork)
        step.execute(ctx, null) {}
        assertEquals(listOf("week-new", "last-week"), profileStore.getInsightSnapshots().map { it.id })
        assertTrue("早先版本同一周期攒下多份时，升级不得卡在校验", step.validate(ctx))
        assertFalse(step.inspect(ctx).requiresWork)
    }

    @Test
    fun newerProfileSnapshot_isNotOverwrittenByLegacyOne() = runBlocking {
        val profileStore = AiUserProfileDataStore(app)
        val db = ListSqlStore(app)
        val legacy = LegacyReadingInsightSnapshotStore(app, db)
        profileStore.upsertInsightSnapshots(
            listOf(ReadingInsightSnapshot(id = "fresh", periodLabel = "本周", generatedAt = 900L)),
        )
        db.putLegacyReadingInsights(ReadingInsightSnapshot(id = "stale", periodLabel = "本周", generatedAt = 100L))
        val step = LightSpotV15105Migration.steps(app, Dispatchers.Unconfined, legacy, profileStore).single()
        step.execute(ctx, null) {}
        assertEquals("fresh", profileStore.getInsightSnapshots().single().id)
        assertTrue(step.validate(ctx))
    }

    @Test
    fun noLegacySnapshotsSkipUpgradePage() = runBlocking {
        val profileStore = AiUserProfileDataStore(app)
        val legacy = LegacyReadingInsightSnapshotStore(app, ListSqlStore(app))
        val step = LightSpotV15105Migration.steps(
            context = app,
            io = Dispatchers.Unconfined,
            legacyStore = legacy,
            profileStore = profileStore,
        ).single()
        assertFalse(step.inspect(ctx).requiresWork)
    }
}
