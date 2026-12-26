package com.xmankevin.lightspot.data.prefs

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.core.migration.LegacyReadingInsightSnapshotStore
import com.xmankevin.lightspot.core.migration.ReadingInsightProfileMigration
import com.xmankevin.lightspot.core.migration.putLegacyReadingInsights
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.test.guard.KotlinAst
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 阅读洞察是画像子集：快照写入同一份画像存储；清理画像连坐清洞察；
 * 习惯页和书房不得再订独立洞察库。不感兴趣向量库仍独立（本测不碰那份库）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AiUserProfileInsightSubsetTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    /** 画像存储按进程共用一份文件，每个用例从空画像开始。 */
    @Before
    fun clearProfileStore() = runBlocking { AiUserProfileDataStore(app).clearAll() }

    @Test
    fun profileStore_persistsInsightSnapshotsAsSubset() = runBlocking {
        val store = AiUserProfileDataStore(app)
        val snapshot = ReadingInsightSnapshot(
            id = "week-1",
            periodLabel = "本周",
            generatedAt = 1_700_000_000_000L,
            focusTopics = listOf("芯片"),
        )
        store.setProfile(AiUserProfile(readerSummary = "偏好芯片", generatedAtMillis = 1_700_000_000_000L))
        store.upsertInsightSnapshots(listOf(snapshot))
        assertEquals(listOf(snapshot), store.getInsightSnapshots())
        assertEquals(listOf(snapshot), store.insightSnapshotsFlow.first())
        assertEquals("偏好芯片", store.getProfile()?.readerSummary)
    }

    @Test
    fun setProfile_withStaleCopyKeepsNewerSnapshots() = runBlocking {
        val store = AiUserProfileDataStore(app)
        store.upsertInsightSnapshots(listOf(ReadingInsightSnapshot(id = "old", periodLabel = "本周", generatedAt = 100L)))
        val staleCopy = store.getProfile()!!
        store.upsertInsightSnapshots(listOf(ReadingInsightSnapshot(id = "new", periodLabel = "本周", generatedAt = 200L)))
        store.setProfile(staleCopy.copy(readerSummary = "关页时写阅读事实"))
        assertEquals("new", store.getInsightSnapshots().single().id)
        assertEquals("关页时写阅读事实", store.getProfile()?.readerSummary)
    }

    @Test
    fun clearProfile_alsoClearsInsightSnapshots() = runBlocking {
        val store = AiUserProfileDataStore(app)
        store.setProfile(AiUserProfile(readerSummary = "偏好芯片", generatedAtMillis = 1_700_000_000_000L))
        store.upsertInsightSnapshots(
            listOf(ReadingInsightSnapshot(id = "week-1", periodLabel = "本周", generatedAt = 1_700_000_000_000L)),
        )
        store.clearAll()
        assertTrue(store.getInsightSnapshots().isEmpty())
        assertEquals(null, store.getProfile())
    }

    @Test
    fun migrateLegacyInsightSnapshots_intoProfileStore() = runBlocking {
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
        val moved = ReadingInsightProfileMigration.migrateSnapshots(legacy.getAll(), profileStore)
        assertEquals(1, moved)
        assertEquals("legacy-week", profileStore.getInsightSnapshots().single().id)
        assertEquals("偏好芯片", profileStore.getProfile()?.readerSummary)
    }

    @Test
    fun habitAndStudyViewModels_doNotDependOnIndependentInsightStore() {
        val habit = KotlinAst.parseMain("ui/screens/MyAiProfileViewModel.kt")
        val study = KotlinAst.parseMain("ui/screens/SettingsViewModel.kt")
        assertEquals(0, KotlinAst.referenceCount(habit, "ReadingInsightsDataStore"))
        assertEquals(0, KotlinAst.referenceCount(study, "ReadingInsightsDataStore"))
        assertEquals(0, KotlinAst.referenceCount(habit, "insightsStore"))
        assertEquals(0, KotlinAst.referenceCount(study, "insightsStore"))
    }
}
