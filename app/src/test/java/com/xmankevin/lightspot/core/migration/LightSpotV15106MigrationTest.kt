package com.xmankevin.lightspot.core.migration

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactRecord
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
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
class LightSpotV15106MigrationTest {

    private val app: Application = ApplicationProvider.getApplicationContext()

    private val ctx = object : MigrationStepContext {
        override val originVersion = 15105
        override val targetVersion = 15106
        override val runId = "run-v15106"
        override fun hasWriterLease(runId: String) = true
    }

    @Before
    fun clearStores() = runBlocking {
        AiUserProfileDataStore(app).clearAll()
    }

    @Test
    fun overlay15105to15106_declaresHeapBackfillAfter15105() {
        val codes = LightSpotMigrationManifest.declarations().map { it.versionCode }
        assertTrue("清单必须登记 15106", 15106 in codes)
        assertEquals("15106 必须接在 15105 后面", 15105, codes[codes.indexOf(15106) - 1])
        assertTrue("清单必须登记 15107", 15107 in codes)
        assertEquals("15107 必须接在 15106 后面", 15106, codes[codes.indexOf(15107) - 1])
        val decl107 = LightSpotMigrationManifest.declarations().first { it.versionCode == 15107 }
        assertTrue(decl107.noStorageChanges)

        val decl = LightSpotV15106Migration.declaration()
        assertFalse(decl.noStorageChanges)
        assertEquals(listOf("ai_user_profile", "inbox_triage"), decl.changes.single().affectedStores)

        val plan = LightSpotMigrationManifest.registry().plan(15105, 15106)
        assertEquals(listOf(15106), plan.mergedVersionCodes)
        assertEquals(listOf(LightSpotV15106Migration.READING_FACT_HEAP_STEP_ID), plan.candidateStepIds)
    }

    @Test
    fun factory_wiresTheStepWithContext() {
        val factory = SourceGuard.read("core/migration/LightSpotMigrationFactory.kt")
        assertTrue(factory.hasCode("LightSpotV15106Migration.steps(ctx)"))
    }

    @Test
    fun stillInNamedHeap_backfillsHeapAndDropsYearTriageLabel() = runBlocking {
        val profileStore = AiUserProfileDataStore(app)
        val triageStore = InboxTriageDataStore(app, ListSqlStore(app))
        val kept = item("https://kept", "仍在组里")
        val gone = item("https://gone", "已离开组")
        triageStore.saveHomeDisplaySnapshot(
            buckets = mapOf(InboxTriageBucketsResult.BUCKET_NOW to listOf(kept)),
            heaps = listOf(
                InboxTriageHeapRecord(
                    heapId = "heap-chip",
                    title = "芯片",
                    members = listOf(InboxTriageHeapMember(kept.link, "NOW")),
                ),
            ),
            memberItems = listOf(kept),
        )
        profileStore.setProfile(
            AiUserProfile(
                readingFacts = listOf(
                    fact(kept.link, kept.title, InboxTriageLabelAtRead.NOW),
                    fact(gone.link, gone.title, InboxTriageLabelAtRead.LATER),
                ),
            ),
        )
        val step = LightSpotV15106Migration.steps(
            context = app,
            io = Dispatchers.Unconfined,
            profileStore = profileStore,
            triageStore = triageStore,
        ).single()
        assertTrue(step.inspect(ctx).requiresWork)
        step.execute(ctx, null) {}
        val facts = profileStore.getProfile()?.readingFacts.orEmpty().associateBy { it.link }
        assertEquals("heap-chip", facts.getValue(kept.link).heapId)
        assertEquals("芯片", facts.getValue(kept.link).heapTitle)
        assertEquals("", facts.getValue(gone.link).heapId)
        assertEquals("", facts.getValue(gone.link).heapTitle)
        assertTrue(step.validate(ctx))
        assertFalse(step.inspect(ctx).requiresWork)
    }

    @Test
    fun emptyFactsSkipUpgradePage() = runBlocking {
        val profileStore = AiUserProfileDataStore(app)
        val triageStore = InboxTriageDataStore(app, ListSqlStore(app))
        val step = LightSpotV15106Migration.steps(
            context = app,
            io = Dispatchers.Unconfined,
            profileStore = profileStore,
            triageStore = triageStore,
        ).single()
        assertFalse(step.inspect(ctx).requiresWork)
    }

    private fun fact(link: String, title: String, label: InboxTriageLabelAtRead) =
        AiProfileReadingFactRecord(
            link = link,
            title = title,
            lastReadAtMillis = 1L,
            totalDwellMs = 3_000L,
            wordCount = 80,
            engagementRatio = 0.3f,
        )

    private fun item(link: String, title: String) = FeedItem(
        title = title,
        link = link,
        description = "",
        pubDate = "",
        source = "源",
    )
}
