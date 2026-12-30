package com.xmankevin.lightspot.data.insight.profile

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 关页写阅读、改组回写组名、画像任务落库可能同时发生，谁也不能冲掉谁。 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AiProfileReadingFactsAtomicWriteTest {

    private val store = AiUserProfileDataStore(ApplicationProvider.getApplicationContext())

    @Before
    fun clear() = runBlocking { store.clearAll() }

    @Test
    fun concurrentWrites_keepEveryFact() = runBlocking {
        (1..20).map { index ->
            async(Dispatchers.Default) {
                store.updateProfile { current ->
                    val base = current ?: AiUserProfile()
                    base.copy(readingFacts = base.readingFacts + fact("https://$index"))
                }
            }
        }.awaitAll()
        assertEquals(20, store.getProfile()!!.readingFacts.size)
    }

    @Test
    fun profileRun_neverWritesBackItsStartingFacts() = runBlocking {
        val started = AiUserProfile(readerSummary = "旧总结", readingFacts = listOf(fact("https://before")))
        store.setProfile(
            started.copy(
                readingFacts = listOf(fact("https://before").copy(heapId = "h", heapTitle = "新组名"), fact("https://during")),
                readingFactsUpdatedAtMillis = 9L,
            ),
        )
        val written = store.writeKeepingLiveFacts(started.copy(readerSummary = "新总结"), emptySet(), factsAsOf = 2L)
        assertEquals("新总结", written.readerSummary)
        assertEquals(listOf("新组名", ""), written.readingFacts.map { it.heapTitle })
        assertEquals(9L, written.readingFactsUpdatedAtMillis)
        assertEquals(written, store.getProfile())
        val runner = SourceGuard.read("data/llm/aiprofile/AiProfileRunner.kt")
        assertFalse(runner.hasCode("setProfile("))
        assertTrue(runner.hasCode("writeKeepingLiveFacts("))
        assertFalse(SourceGuard.read("data/insight/follow/FollowLayerSync.kt").hasCode("setProfile("))
    }

    private fun fact(link: String) = AiProfileReadingFactRecord(
        link = link,
        title = "标题",
        lastReadAtMillis = 1L,
        totalDwellMs = 4_000L,
        wordCount = 80,
        engagementRatio = 0.4f,
    )
}
