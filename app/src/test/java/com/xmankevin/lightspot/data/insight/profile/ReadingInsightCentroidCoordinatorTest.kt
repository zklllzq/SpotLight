package com.xmankevin.lightspot.data.insight.profile

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.fakes.FakeVectorStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 对照平均只重取换过向量的那几篇；向量删掉后不再算进平均。 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReadingInsightCentroidCoordinatorTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val db = ListSqlStore(app)
    private val vectors = FakeVectorStore()
    private val profileStore = AiUserProfileDataStore(app)
    private val stores = ReadingInsightMatchStores(
        favorites = FavoritesDataStore(app, db),
        favoriteSummaries = FavoriteAutoSummaryDataStore(app, db),
        topicClassification = TopicClassificationDataStore(app, db),
        inboxTriage = InboxTriageDataStore(app, db),
        vectors = vectors,
    )
    private val coordinator = ReadingInsightCentroidCoordinator(profileStore, stores)

    @After
    fun tearDown() = runBlocking {
        ReadingInsightCentroidStore.save(emptyMap())
        profileStore.clearAll()
        db.close()
        app.deleteDatabase(ListSqlStore.DB_NAME)
        Unit
    }

    @Test
    fun onlyChangedArticlesAreReadAgain() = runBlocking {
        profileStore.setProfile(AiUserProfile(topFollowTags = listOf("芯片")))
        val links = listOf("a", "b", "c")
        stores.favorites.setFavoriteLinks(links.toSet())
        links.forEach { link ->
            stores.favoriteSummaries.set(link, FavoriteAutoSummaryEntry("摘要", listOf("芯片"), generatedAt = 1L))
        }
        vectors.insert("a", floatArrayOf(1f, 0f))
        vectors.insert("b", floatArrayOf(1f, 0f))

        coordinator.refresh()
        assertArrayEquals(floatArrayOf(1f, 0f), average(), 1e-5f)
        assertEquals(setOf("a", "b"), vectors.vectorReads.last())

        vectors.insert("无关资讯", floatArrayOf(0f, 1f))
        vectors.vectorReads.clear()
        coordinator.refresh()
        assertTrue("普通资讯写入向量不得重读收藏向量", vectors.vectorReads.isEmpty())

        vectors.insert("b", floatArrayOf(0f, 1f))
        coordinator.refresh()
        assertEquals("只取换过的那一篇", listOf(setOf("b")), vectors.vectorReads)
        assertArrayEquals(floatArrayOf(0.5f, 0.5f), average(), 1e-5f)

        vectors.removeIds(setOf("b"))
        coordinator.refresh()
        assertTrue("只剩一篇有向量时不再有平均", ReadingInsightCentroidStore.current().isEmpty())
    }

    private fun average(): FloatArray = ReadingInsightCentroidStore.current().getValue("芯片")
}
