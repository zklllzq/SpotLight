package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRebuildDeps
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule
import com.xmankevin.lightspot.data.insight.triage.InboxTriageLockedHeapTitle
import com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules
import com.xmankevin.lightspot.data.json.stream.JsonStreamReadEngine
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.util.time.epochMillisToRfc822PubDate
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** AI 分流组内次序落库 / 覆盖安装清洗 / 个人配置导入导出（分组、列表模式、分流标签）。 */
@RunWith(RobolectricTestRunner::class)
class InboxTriageHeapOrderAndImportTest {

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val dayMs = 24L * 60L * 60L * 1000L

    /** 2026-03-03 12:00 UTC；只比相对天数，不与墙钟比较。 */
    private val anchorMs = 1_772_539_200_000L

    private fun item(link: String, dayOffset: Int) = FeedItem(
        title = link,
        link = link,
        description = "",
        pubDate = epochMillisToRfc822PubDate(anchorMs + dayOffset * dayMs),
        source = "S",
    )

    private val oldNow = item("https://old-now", -3)
    private val todaySkip = item("https://today-skip", 0)
    private val yesterdayLater = item("https://yesterday-later", -1)

    private fun legacyOrderHeap() = InboxTriageHeapRecord(
        heapId = "evt-mix",
        title = "混档议题",
        members = listOf(
            InboxTriageHeapMember(oldNow.link, "NOW"),
            InboxTriageHeapMember(yesterdayLater.link, "LATER"),
            InboxTriageHeapMember(todaySkip.link, "SKIP"),
        ),
    )

    private val expectedOrder = listOf(todaySkip.link, yesterdayLater.link, oldNow.link)

    @After
    fun tearDown() = runBlocking {
        val store = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        store.clearAll()
        store.setHomeListMode(HomeFeedListMode.ORDINARY)
        scope.cancel()
    }

    @Test
    fun save_ordersMembersByWeightedDay() = runBlocking {
        val store = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        store.saveHomeDisplaySnapshot(
            buckets = emptyMap(),
            heaps = listOf(legacyOrderHeap()),
            memberItems = listOf(oldNow, todaySkip, yesterdayLater),
        )
        assertEquals(expectedOrder, InboxTriageDataStore(ctx, ListSqlStore(ctx)).loadHomeHeapRecords().single().members.map { it.link })
    }

    @Test
    fun legacyPersistedOrder_isCleanedOnceAndStaysClean() = runBlocking {
        val store = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        store.replaceAllForImport(
            doneLinks = emptySet(),
            snapshot = null,
            importedHeaps = listOf(legacyOrderHeap()),
        )
        val feed = listOf(oldNow, todaySkip, yesterdayLater)
        val reader = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        assertTrue(reader.heapMembersNeedReorder(feed))
        assertEquals(1, reader.reorderHeapMembers(feed))
        val fresh = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        assertEquals(expectedOrder, fresh.loadHomeHeapRecords().single().members.map { it.link })
        assertEquals(listOf("SKIP", "LATER", "NOW"), fresh.loadHomeHeapRecords().single().members.map { it.bucket })
        assertFalse(fresh.heapMembersNeedReorder(feed))
        assertEquals(0, fresh.reorderHeapMembers(feed))
    }

    @Test
    fun legacyMergeRulesWithoutTitles_areTitledByMigrationOnce_andNewWritesCarryTitles() = runBlocking {
        val store = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        store.setUserRules(InboxTriageUserRules(merges = listOf(InboxTriageHeapMergeRule("evt-a", "evt-b"))))
        assertFalse("没有分组时无从补组名", store.mergeRulesNeedTitles())
        store.saveHomeDisplaySnapshot(
            buckets = emptyMap(),
            heaps = listOf(
                InboxTriageHeapRecord("evt-a", "甲议题", listOf(InboxTriageHeapMember(oldNow.link, "NOW"))),
                InboxTriageHeapRecord("evt-b", "乙议题", listOf(InboxTriageHeapMember(todaySkip.link, "SKIP"))),
            ),
            memberItems = listOf(oldNow, todaySkip),
        )
        val reader = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        assertTrue(reader.mergeRulesNeedTitles())
        assertEquals(1, reader.fillMergeRuleTitles())
        val fresh = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        assertEquals(
            InboxTriageHeapMergeRule("evt-a", "evt-b", "甲议题", "乙议题"),
            fresh.getUserRules().merges.single(),
        )
        assertFalse(fresh.mergeRulesNeedTitles())
        assertEquals(0, fresh.fillMergeRuleTitles())

        fresh.setUserRules(
            InboxTriageUserRules(merges = listOf(InboxTriageHeapMergeRule("evt-b", "evt-a"))),
        )
        assertEquals(
            InboxTriageHeapMergeRule("evt-b", "evt-a", "乙议题", "甲议题"),
            InboxTriageDataStore(ctx, ListSqlStore(ctx)).getUserRules().merges.single(),
        )
    }

    @Test
    fun importWithoutHeaps_keepsLocalHeaps_andHeapsLabelsMergeLocalFirst() = runBlocking {
        val store = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        store.saveHomeDisplaySnapshot(
            buckets = mapOf(InboxTriageBucketsResult.BUCKET_NOW to listOf(oldNow)),
            heaps = listOf(
                InboxTriageHeapRecord("evt-local", "本地组", listOf(InboxTriageHeapMember(oldNow.link, "NOW"))),
            ),
            memberItems = listOf(oldNow),
        )
        store.upsertTriageLabels(mapOf(InboxTriageBucketsResult.BUCKET_NOW to listOf(oldNow)))

        store.replaceAllForImport(
            doneLinks = setOf(todaySkip.link),
            snapshot = InboxTriageHomeSnapshot(
                buckets = mapOf(InboxTriageBucketsResult.BUCKET_SKIP to listOf(todaySkip)),
            ),
        )
        val afterOldPack = InboxTriageDataStore(ctx, ListSqlStore(ctx)).loadHomeDisplaySnapshot()
        assertEquals(listOf("evt-local"), afterOldPack?.heapsOrEmpty?.map { it.heapId })
        assertTrue(afterOldPack!!.usableAsHeapSnapshot())

        store.replaceAllForImport(
            doneLinks = emptySet(),
            snapshot = null,
            importedHeaps = listOf(
                InboxTriageHeapRecord(
                    "evt-remote",
                    "导入组",
                    listOf(
                        InboxTriageHeapMember(oldNow.link, "SKIP"),
                        InboxTriageHeapMember(todaySkip.link, "SKIP"),
                    ),
                ),
            ),
            listMode = HomeFeedListMode.AI,
            labelByLink = mapOf(oldNow.link to "SKIP", todaySkip.link to "skip", "https://bad" to "MAYBE"),
        )
        val reader = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        val heaps = reader.loadHomeHeapRecords()
        assertEquals(listOf("evt-local", "evt-remote"), heaps.map { it.heapId })
        assertEquals(listOf(todaySkip.link), heaps.last().members.map { it.link })
        assertEquals(HomeFeedListMode.AI, reader.getHomeListMode())
        assertEquals(
            mapOf(oldNow.link to "NOW", todaySkip.link to "SKIP"),
            reader.loadTriageLabelsForExport(),
        )
    }

    @Test
    fun realExport_thenStreamImport_carriesHeapsListModeAndLabels() = runBlocking {
        val config = ExportedConfig(
            inboxTriage = ExportedInboxTriage(
                doneLinks = listOf(oldNow.link, todaySkip.link),
                buckets = mapOf(InboxTriageBucketsResult.BUCKET_NOW to listOf(oldNow)),
                heaps = listOf(legacyOrderHeap()),
                homeListMode = HomeFeedListMode.AI.name.lowercase(),
                labelByLink = mapOf(oldNow.link to "NOW", todaySkip.link to "SKIP"),
            ),
        )
        val feedRepository = feedRepository()
        val json = ByteArrayOutputStream().also { out ->
            ConfigExportMedia.writeExportToStream(ctx, config, out, ImageCacheDataStore(ctx), feedRepository)
        }.toByteArray().decodeToString()
        assertTrue(json.contains("\"heaps\""))
        assertTrue(json.contains("\"home_list_mode\""))
        assertTrue(json.contains("\"label_by_link\""))

        val inbox = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        val result = InputStreamReader(ByteArrayInputStream(json.toByteArray()), Charsets.UTF_8).use { reader ->
            parseAndApplyConfigImportStream(JsonStreamReadEngine(reader), deps(feedRepository, inbox))
        }
        assertTrue(result.success)
        assertEquals(0, result.skippedUnknownStores)
        val reader = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        assertEquals(listOf("evt-mix"), reader.loadHomeHeapRecords().map { it.heapId })
        assertEquals(3, reader.loadHomeHeapRecords().single().members.size)
        assertEquals(HomeFeedListMode.AI, reader.getHomeListMode())
        assertEquals(mapOf(oldNow.link to "NOW", todaySkip.link to "SKIP"), reader.loadTriageLabelsForExport())
        assertTrue(reader.heapMembersNeedReorder(listOf(oldNow, todaySkip, yesterdayLater)))
    }

    @Test
    fun oldConfigWithoutLockField_keepsLocalLockedHeapTitles() = runBlocking {
        val feedRepository = feedRepository()
        val inbox = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        inbox.setUserRules(
            InboxTriageUserRules(
                followedHeapTitles = listOf("本地关注"),
                lockedHeapTitles = listOf(InboxTriageLockedHeapTitle("t-huawei", "华为三折叠屏")),
            ),
        )
        val oldPack = """
            {"version":1,"inbox_triage":{"heap_merge_rules":[{"source_catalog_id":"evt-a","target_catalog_id":"evt-b","source_title":"甲","target_title":"乙"}]}}
        """.trim()
        val result = InputStreamReader(ByteArrayInputStream(oldPack.toByteArray()), Charsets.UTF_8).use { reader ->
            parseAndApplyConfigImportStream(JsonStreamReadEngine(reader), deps(feedRepository, inbox))
        }
        assertTrue(result.success)
        val after = InboxTriageDataStore(ctx, ListSqlStore(ctx)).getUserRules()
        assertEquals("华为三折叠屏", after.lockedHeapTitles.single().title)
        assertEquals("t-huawei", after.lockedHeapTitles.single().heapId)
        assertEquals(listOf("本地关注"), after.followedHeapTitles)
        assertEquals("甲", after.merges.single().sourceTitle)
    }

    private fun deps(feedRepository: FeedRepository, inbox: InboxTriageDataStore) = ConfigImportStreamDependencies(
        context = ctx,
        content = ConfigImportContentStores(
            favoritesDataStore = FavoritesDataStore(ctx, ListSqlStore(ctx)),
            readLinksDataStore = ReadLinksDataStore(ctx, ListSqlStore(ctx)),
            rssSourceDataStore = RssSourceDataStore(ctx, ListSqlStore(ctx)),
            showOriginalDataStore = ShowOriginalDataStore(ctx, ListSqlStore(ctx)),
            showOriginalTitleInListDataStore = ShowOriginalTitleInListDataStore(ctx, ListSqlStore(ctx)),
            feedRepository = feedRepository,
            imageCacheDataStore = ImageCacheDataStore(ctx),
            favoriteAutoSummaryDataStore = FavoriteAutoSummaryDataStore(ctx, ListSqlStore(ctx)),
            searchHistoryDataStore = SearchHistoryDataStore(ctx, ListSqlStore(ctx)),
            articleAutoCacheSettingsDataStore = ArticleAutoCacheSettingsDataStore(ctx),
        ),
        ai = ConfigImportAiStores(
            deepSeekDataStore = DeepSeekDataStore(ctx),
            topicClassificationDataStore = TopicClassificationDataStore(ctx, ListSqlStore(ctx)),
            onDeviceLlmDataStore = OnDeviceLlmDataStore(ctx),
            articleInsightDataStore = ArticleInsightDataStore(ctx),
            inboxTriageDataStore = inbox,
        ),
        podcast = ConfigImportPodcastStores(
            podcastSettingsDataStore = PodcastSettingsDataStore(ctx),
            volcEngineTtsDataStore = VolcEngineTtsDataStore(ctx),
            podcastDataStore = PodcastDataStore(ctx, ListSqlStore(ctx)),
        ),
    )

    private fun feedRepository(): FeedRepository {
        val snapshotRepo = ArticleDetailSnapshotRepository(ctx, configExportJson, EmptyRebuildDeps, scope)
        return FeedRepository(
            FeedCacheDataStore(ctx, ListSqlStore(ctx)),
            FavoritesDataStore(ctx, ListSqlStore(ctx)),
            RssSourceDataStore(ctx, ListSqlStore(ctx)),
            snapshotRepo,
        )
    }

    private object EmptyRebuildDeps : ArticleDetailSnapshotRebuildDeps {
        override fun isUiPerformanceProtected(): Boolean = false
        override suspend fun getArticleBlockCache(link: String): ArticleBlockCacheEntry? = null
        override suspend fun getCachedFeedItems(): List<FeedItem> = emptyList()
        override suspend fun getFeedItemForLink(link: String): FeedItem? = null
        override suspend fun getTranslationCache(link: String): TranslationCacheEntry? = null
        override suspend fun getShowOriginal(link: String): Boolean? = null
        override suspend fun getFavoriteLinks(): Set<String> = emptySet()
        override suspend fun getFavoriteAutoSummary(link: String): FavoriteAutoSummaryEntry? = null
        override suspend fun getPodcastByArticleLink(link: String): PodcastEntry? = null
        override suspend fun isNativeArticleEnabled(): Boolean = false
    }
}
