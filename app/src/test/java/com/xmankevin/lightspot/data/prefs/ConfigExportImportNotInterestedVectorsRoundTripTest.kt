package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.json.stream.JsonStreamReadEngine
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRebuildDeps
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.fakes.FakeVectorStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ConfigExportImportNotInterestedVectorsRoundTripTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun niVectorEntries_roundTripJsonAndKeepVersion() {
        val link = "https://news.example/ni/1"
        val config = ExportedConfig(
            notInterestedVectorStoreDim = 2,
            notInterestedVectorStoreEntries = mapOf(link to listOf(0.25f, 0.75f)),
        )
        val json = ConfigExportImport.toJson(config)
        assertNotNull(json)
        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.version)
        assertEquals(2, parsed.notInterestedVectorStoreDim)
        assertEquals(listOf(0.25f, 0.75f), parsed.notInterestedVectorStoreEntries!![link])
    }

    @Test
    fun legacyPackage_leavesNiVectorFieldsNull() {
        val json = """
            {
              "version": 1,
              "favorite_links": [],
              "rss_sources": [],
              "deepseek_api_key": ""
            }
        """.trimIndent()
        val parsed = ConfigExportImport.fromJson(json)
        assertNotNull(parsed)
        assertNull(parsed!!.notInterestedVectorStoreDim)
        assertNull(parsed.notInterestedVectorStoreEntries)
    }

    @Test
    fun streamImport_writesNiVectorsOnlyIntoNiStore() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val link = "https://news.example/ni/stream"
        val config = ExportedConfig(
            favoriteLinks = emptyList(),
            rssSources = emptyList(),
            notInterestedVectorStoreDim = 2,
            notInterestedVectorStoreEntries = mapOf(link to listOf(0.1f, 0.9f)),
        )
        val jsonBytes = ByteArrayOutputStream().also { out ->
            runBlocking {
                ConfigExportMedia.writeExportToStream(
                    ctx,
                    config,
                    out,
                    ImageCacheDataStore(ctx),
                    feedRepository(ctx),
                )
            }
        }.toByteArray()
        val niStore = FakeVectorStore()
        val mainStore = FakeVectorStore()
        val deps = ConfigImportStreamDependencies(
            context = ctx,
            content = ConfigImportContentStores(
                favoritesDataStore = FavoritesDataStore(ctx, ListSqlStore(ctx)),
                readLinksDataStore = ReadLinksDataStore(ctx, ListSqlStore(ctx)),
                rssSourceDataStore = RssSourceDataStore(ctx, ListSqlStore(ctx)),
                showOriginalDataStore = ShowOriginalDataStore(ctx, ListSqlStore(ctx)),
                showOriginalTitleInListDataStore = ShowOriginalTitleInListDataStore(ctx, ListSqlStore(ctx)),
                feedRepository = feedRepository(ctx),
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
                vectorStore = mainStore,
                notInterestedVectorStore = niStore,
            ),
            podcast = ConfigImportPodcastStores(
                podcastSettingsDataStore = PodcastSettingsDataStore(ctx),
                volcEngineTtsDataStore = VolcEngineTtsDataStore(ctx),
                podcastDataStore = PodcastDataStore(ctx, ListSqlStore(ctx)),
            ),
        )
        val result = runBlocking {
            InputStreamReader(ByteArrayInputStream(jsonBytes), Charsets.UTF_8).use { reader ->
                parseAndApplyConfigImportStream(JsonStreamReadEngine(reader), deps)
            }
        }
        assertTrue(result.success)
        assertEquals(0, result.skippedUnknownStores)
        val restored = runBlocking { niStore.getVectorsByIds(setOf(link))[link] }
        assertNotNull(restored)
        assertArrayEquals(floatArrayOf(0.1f, 0.9f), restored!!, 0.0001f)
        assertTrue(runBlocking { mainStore.getAllIds() }.isEmpty())
    }

    private fun feedRepository(ctx: Context): FeedRepository {
        val favorites = FavoritesDataStore(ctx, ListSqlStore(ctx))
        val rss = RssSourceDataStore(ctx, ListSqlStore(ctx))
        val snapshotRepo = ArticleDetailSnapshotRepository(ctx, configExportJson, EmptyRebuildDeps, scope)
        return FeedRepository(FeedCacheDataStore(ctx, ListSqlStore(ctx)), favorites, rss, snapshotRepo)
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
