package com.xmankevin.lightspot.data.prefs.sql

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.insight.store.TopicInsight
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackPositionRecord
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackPositionStore
import com.xmankevin.lightspot.data.podcast.SqlPodcastPlaybackPositionStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.ReadingInsightsDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalDataStore
import com.xmankevin.lightspot.data.prefs.TopicInsightDataStore
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastStyle
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import com.xmankevin.lightspot.data.prefs.SearchHistoryDataStore
import com.xmankevin.lightspot.data.source.FeedSource
import com.xmankevin.lightspot.data.source.FeedSources
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 列表型 store 迁 SQLite：一次性导入机制 + 旧格式解析 + 行存储下的业务语义。
 * 不经各 store 私有 `preferencesDataStore` 委托写旧数据：该委托在 JVM 内单例，跨测试会指向首个测试的文件。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ListStoreLegacyImportTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Test
    fun legacyImport_runsOnceCommitsFlagWithDataAndClearsAfter() = runBlocking {
        val db = ListSqlStore(app)
        var legacy: Set<String>? = setOf("a", "b")
        var reads = 0
        val events = mutableListOf<String>()
        val import = LegacyListImportCoordinator(
            db = db,
            id = "t1",
            touched = listOf("t1"),
            readLegacy = {
                reads++
                legacy?.let { links -> { links.forEach { upsert("t1", it) } } }
            },
            clearLegacy = {
                events += "clear:" + db.query { it.keys("t1") }.size
                legacy = null
            },
        )
        import.ensure()
        import.ensure()
        assertEquals(setOf("a", "b"), db.query { it.keys("t1") })
        assertEquals("只读一次旧数据", 1, reads)
        assertEquals("清理发生在数据已入库之后", listOf("clear:2"), events)

        val again = LegacyListImportCoordinator(db, "t1", listOf("t1"), readLegacy = { reads++; null }, clearLegacy = {})
        again.ensure()
        assertEquals("库内已有标记：新进程不再读旧数据", 1, reads)
    }

    @Test
    fun legacyImport_clearFailureRetriesClearWithoutReimporting() = runBlocking {
        val db = ListSqlStore(app)
        var clearAttempts = 0
        var reads = 0
        val readLegacy: suspend () -> (ListSqlTransactionStore.() -> Unit)? = {
            reads++
            { upsert("t2", "x") }
        }
        val failing = LegacyListImportCoordinator(db, "t2", listOf("t2"), readLegacy, clearLegacy = {
            clearAttempts++
            error("disk full")
        })
        runCatching { failing.ensure() }
        val retry = LegacyListImportCoordinator(db, "t2", listOf("t2"), readLegacy, clearLegacy = { clearAttempts++ })
        retry.ensure()
        assertEquals(1, reads)
        assertEquals(2, clearAttempts)
        assertEquals(setOf("x"), db.query { it.keys("t2") })
    }

    @Test
    fun observe_emitsOnCommitOfTouchedNamespaceOnly() = runBlocking {
        val db = ListSqlStore(app)
        val flow = db.observe(listOf("o1")) { it.keys("o1") }
        assertEquals(emptySet<String>(), flow.first())
        db.edit(listOf("o1")) { it.upsert("o1", "k") }
        assertEquals(setOf("k"), flow.first())
    }

    @Test
    fun replaceAll_writesOnlyChangedRowsAndDeletesExtras() = runBlocking {
        val db = ListSqlStore(app)
        db.edit(listOf("r")) { tx ->
            tx.upsert("r", "keep", "1", ord = 0)
            tx.upsert("r", "drop", "2", ord = 1)
        }
        db.edit(listOf("r")) { tx ->
            tx.replaceAll("r", listOf(SqlRow("keep", 0, 0, "1"), SqlRow("new", 1, 0, "3")))
        }
        assertEquals(listOf("keep", "new"), db.query { tx -> tx.rows("r").map { it.key } })
    }

    @Test
    fun readLinks_legacyFormatParsing() {
        val parsed = ReadLinksDataStore.parseLegacyEntries(setOf("a\u00015", "b", " "), now = 100L)
        assertEquals(mapOf("a" to 5L, "b" to 100L), parsed)
    }

    @Test
    fun rssSources_legacyFormatParsing() {
        assertEquals(
            listOf(FeedSource("u1", "n1"), FeedSource("u2", "n2")),
            RssSourceDataStore.parseLegacySources(" u1 \u0001n1\u0001u2\u0001n2\u0001dangling"),
        )
    }

    @Test
    fun readLinks_pruneKeepsFavoritesAndRecent() = runBlocking {
        val store = ReadLinksDataStore(app, ListSqlStore(app))
        store.mergeLinksForImport(mapOf("old" to 1L, "oldFav" to 1L, "fresh" to System.currentTimeMillis()))
        store.pruneOldReads(favoriteLinks = setOf("oldFav"))
        assertEquals(setOf("oldFav", "fresh"), store.getReadLinks())
    }

    @Test
    fun rssSources_neverConfiguredFallsBackToFixed_clearedStaysEmpty_orderKept() = runBlocking {
        val store = RssSourceDataStore(app, ListSqlStore(app))
        assertEquals(FeedSources.FIXED_SOURCES, store.getSources())
        store.setSources(emptyList())
        assertEquals(emptyList<FeedSource>(), store.getSources())
        store.setSources(listOf(FeedSource("u1", "n1"), FeedSource("u2", "n2")))
        store.removeSource(0)
        assertEquals(listOf(FeedSource("u2", "n2")), store.sources.first())
    }

    @Test
    fun readLater_crossNamespaceWritesStayConsistent() = runBlocking {
        val entries = mapOf(
            "l1" to ReadLaterEntry(link = "l1", title = "t1", source = "s", addedAt = 10L),
            "l2" to ReadLaterEntry(link = "l2", title = "t2", source = "s", addedAt = 20L, origin = "manual"),
        )
        val store = ReadLaterDataStore(app, ListSqlStore(app))
        store.replaceAllForImport(entries, listOf("l2", "l1"), lastOrganizeAt = 99L)
        assertEquals(entries, store.getAll())
        assertEquals(listOf("l2", "l1"), store.orderedLinksFlow.first())
        assertEquals(99L, store.lastOrganizeAtFlow.first())

        store.applyOrganizeResult(listOf("l1", "l2"), timestamp = 123L, linksOrganizedThisRun = setOf("l1"))
        assertEquals(123L, store.getAll().getValue("l1").organizedAt)
        assertEquals(0L, store.getAll().getValue("l2").organizedAt)
        assertEquals(123L, store.lastOrganizeAtFlow.first())

        assertEquals(setOf("l1"), store.removeAiTriageLaterEntries())
        assertEquals(setOf("l2"), store.getAll().keys)
        assertEquals(listOf("l2"), store.orderedLinksFlow.first())
    }

    @Test
    fun podcasts_saveMovesEntryToEnd_likeLegacyList() = runBlocking {
        val store = PodcastDataStore(app, ListSqlStore(app))
        fun entry(id: String) = PodcastEntry(
            id = id,
            type = PodcastType.ARTICLE,
            style = PodcastStyle.SINGLE_NARRATE,
            title = id,
            status = PodcastStatus.SUCCESS,
            createdAt = 1L,
        )
        store.save(entry("a"))
        store.save(entry("b"))
        store.save(entry("a").copy(title = "a2"))
        val all = store.getAll().first()
        assertEquals(listOf("b", "a"), all.map { it.id })
        assertEquals("a2", all.last().title)
        assertTrue(store.toggleFavorite("b"))
        assertEquals(listOf("b", "a"), store.getAll().first().map { it.id })
    }

    @Test
    fun putKeepingOrder_existingKeyStaysInPlaceNewKeyAppends() = runBlocking {
        val store = ShowOriginalDataStore(app, ListSqlStore(app))
        store.setShowOriginal("a", true)
        store.setShowOriginal("b", false)
        store.setShowOriginal("a", false)
        store.setShowOriginalMap(mapOf("c" to true, "b" to true))
        assertEquals(linkedMapOf("a" to false, "b" to true, "c" to true).toList(), store.getAllShowOriginal().toList())
        assertEquals(true, store.getShowOriginal("c"))
        store.clearAll()
        assertNull(store.getShowOriginal("a"))
    }

    @Test
    fun readingInsights_newestFirstCappedAtFifty() = runBlocking {
        val store = ReadingInsightsDataStore(app, ListSqlStore(app))
        for (i in 1..52) store.upsertByPeriod(ReadingInsightSnapshot(id = "s$i", periodLabel = "p$i", generatedAt = i.toLong()))
        val all = store.getAll()
        assertEquals(50, all.size)
        assertEquals("s52", all.first().id)
        assertEquals("s3", all.last().id)
        assertEquals(all, store.snapshotsFlow.first())
    }

    @Test
    fun favoriteAutoSummary_cacheFollowsWritesAndPruneKeepsFavoritesAndRecent() = runBlocking {
        val store = FavoriteAutoSummaryDataStore(app, ListSqlStore(app))
        val now = System.currentTimeMillis()
        val old = now - 30L * 24 * 60 * 60 * 1000
        store.set("old", FavoriteAutoSummaryEntry("o", listOf("t"), generatedAt = old))
        store.set("oldFav", FavoriteAutoSummaryEntry("f", emptyList(), generatedAt = old))
        assertEquals(setOf("old", "oldFav"), store.getAll().keys)
        store.set("fresh", FavoriteAutoSummaryEntry("n", emptyList(), generatedAt = now))
        assertEquals("写入后缓存失效", setOf("old", "oldFav", "fresh"), store.getAll().keys)
        assertEquals("n", store.get("fresh")?.oneLineSummary)

        store.pruneEntriesNotInFavoritesOlderThan(setOf("oldFav"), maxAgeDays = 7, isFavoriteListReady = true)
        assertEquals(setOf("oldFav", "fresh"), store.getAll().keys)
        assertNull(store.get("old"))

        store.remove("fresh")
        assertEquals(setOf("oldFav"), store.allEntriesFlow.first().keys)
    }

    @Test
    fun topicInsight_observeSingleKey() = runBlocking {
        val store = TopicInsightDataStore(app, ListSqlStore(app))
        assertNull(store.observe("k").first())
        store.upsert(TopicInsight(topicKey = "k", timelineSummary = "v1"))
        store.upsert(TopicInsight(topicKey = "other"))
        assertEquals("v1", store.observe("k").first()?.timelineSummary)
        assertEquals(listOf("k", "other"), store.getAll().keys.toList())
    }

    @Test
    fun podcastPositions_sqlBackendPersistsPerRecord() = runBlocking {
        val db = ListSqlStore(app)
        val first = PodcastPlaybackPositionStore(SqlPodcastPlaybackPositionStore(app, db), clockMs = { 7L })
        first.upsert("a", 1_000L, completed = false)
        first.upsert("b", 2_000L, completed = false)
        first.delete("a")
        val reloaded = PodcastPlaybackPositionStore(SqlPodcastPlaybackPositionStore(app, db))
        assertNull(reloaded.get("a"))
        assertEquals(PodcastPlaybackPositionRecord("b", 2_000L, 7L, false), reloaded.get("b"))
    }

    @Test
    fun searchHistory_caseInsensitiveDedupKeepsLatest() = runBlocking {
        val store = SearchHistoryDataStore(app, ListSqlStore(app))
        store.add("Kotlin")
        store.add("kotlin")
        assertEquals(listOf("kotlin"), store.getHistory().map { it.keyword })
        store.remove("Kotlin")
        assertEquals("大小写不同不删", 1, store.getHistory().size)
        store.remove("kotlin")
        assertTrue(store.history.first().isEmpty())
    }
}
