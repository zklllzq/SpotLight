package com.xmankevin.lightspot.data.prefs

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ConfigExportImportInsightSubsetTest {

    private val snapshot = ReadingInsightSnapshot(
        id = "week-1",
        periodLabel = "本周",
        generatedAt = 1_700_000_000_000L,
        focusTopics = listOf("芯片"),
    )

    @Test
    fun export_includesInsightSubset() {
        val profile = AiUserProfile(
            readerSummary = "偏好芯片",
            generatedAtMillis = 1_700_000_000_000L,
            readingInsightSnapshots = listOf(snapshot),
        )
        val exported = ExportedAiUserProfile.from(profile)
        val json = ConfigExportImport.toJson(ExportedConfig(version = 1, aiUserProfile = exported))
        assertNotNull(json)
        val parsed = ConfigExportImport.fromJson(json)
        val round = parsed!!.aiUserProfile!!.toProfile()
        assertEquals(listOf(snapshot), round.readingInsightSnapshots)
        assertEquals(1, parsed.version)
    }

    @Test
    fun oldPackage_keepsLocalInsightSubset() = runBlocking {
        val store = AiUserProfileDataStore(ApplicationProvider.getApplicationContext())
        store.setProfile(AiUserProfile(readerSummary = "本机画像", generatedAtMillis = 1_700_000_000_000L))
        store.upsertInsightSnapshots(listOf(snapshot))
        val oldPackage = ExportedAiUserProfile(
            readerSummary = "旧包画像",
            generatedAtMillis = 1_699_000_000_000L,
        )
        store.mergeImported(oldPackage.toProfile())
        assertEquals("旧包画像", store.getProfile()?.readerSummary)
        assertEquals(listOf(snapshot), store.getInsightSnapshots())
        assertTrue(store.getInsightSnapshots().isNotEmpty())
    }
}
