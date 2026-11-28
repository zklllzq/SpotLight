package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.json.stream.JsonStreamReadEngine
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRebuildDeps
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.core.ConfigImportResult
import com.xmankevin.lightspot.data.prefs.core.ExportableStoreRegistry
import com.xmankevin.lightspot.data.prefs.core.SchemaDispatch
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.source.FeedSource
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 导入导出快照：注册表驱动分派、未知 store 跳过；**真实**导出（`writeExportToStream`）→ zip → 真实流式导入
 * （`parseAndApplyConfigImportStream`）往返，断言 favorites / read_links / rss_sources / show_original 落库值相等。
 *
 * 导入后的引擎 CONVERT 阶段（`convertStoresAfterConfigImport`）依赖进程级 `ProcessHooksGraph.runtime.migrationEngine`，
 * 单测不装配进程运行时，所以往返只覆盖到「解析 + 写库」这一层。
 */
@RunWith(RobolectricTestRunner::class)
class ConfigExportImportCharacterizationTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun streamImport_dispatchesViaRegistryAndCountsUnknownStores() {
        val stream = SourceGuard.read("data/prefs/ConfigExportImportStreamImport.kt")
        assertTrue(stream.hasCode("ConfigImportStoreRegistry.registry"))
        assertTrue(stream.hasCode("registry.handlerFor(name)"))
        assertTrue(stream.hasCode("state.skippedUnknownStores++"))
        assertTrue(stream.hasCode("dispatchSchemaVersion(state.version, CONFIG_VERSION)"))
        val prefsDir = SourceGuard.listUnder("data/prefs")
        val whenName = prefsDir.filter { it.readCode().hasCode("when (name)") }.map { it.name }
        assertTrue("data/prefs 不得再 when(name) 枚举顶层键: $whenName", whenName.isEmpty())
        assertFalse(prefsDir.any { it.name == "ConfigImportStreamKeysA.kt" || it.name == "ConfigImportStreamKeysB.kt" })
        val handlerFiles = listOf(
            "data/prefs/ConfigImportContentHandlers.kt",
            "data/prefs/ConfigImportAiHandlers.kt",
            "data/prefs/ConfigImportPodcastHandlers.kt",
        )
        for (rel in handlerFiles) {
            SourceGuard.lineBudget(rel, 700)
            assertTrue("$rel 必须登记 ConfigImportKeyHandler", SourceGuard.read(rel).hasCode("ConfigImportKeyHandler(\""))
        }
        val export = SourceGuard.read("data/prefs/ConfigExportImport.kt")
        assertTrue(export.hasCode("fun importFromStream"))
        assertTrue(export.hasCode("runtime: ConfigExportImportRuntime"))
        val vm = SourceGuard.read("ui/screens/ConfigImportExportViewModel.kt")
        assertTrue(vm.hasCode("ConfigExportImportGraph.require()"))
        assertFalse(vm.hasCode("AppContainer"))
    }

    @Test
    fun registry_skipsUnknownAndKeepsCurrentSchema() {
        assertEquals(SchemaDispatch.Current, ExportableStoreRegistry.dispatchSchemaVersion(1, 1))
        assertEquals(SchemaDispatch.Unsupported, ExportableStoreRegistry.dispatchSchemaVersion(9, 1))
        val registry = ConfigImportStoreRegistry.registry
        assertFalse(registry.isKnownTopLevelKey("future_store_xyz"))
        assertTrue(registry.isKnownTopLevelKey("article_summaries"))
        assertNull(registry.handlerFor("article_summaries"))
        assertEquals(
            "已导入配置并覆盖，跳过 3 项未知配置",
            ConfigImportResult.ok(3).finishMessage(),
        )
    }

    @Test
    fun legacyZipFixture_exposesSchemaVersionForRegistryDispatch() {
        val zip = SourceGuard.repoFile("app/src/test/resources/legacy-fixtures/config-schema-v1.zip")
        assertTrue("缺少旧 zip fixture", zip.isFile)
        ZipInputStream(zip.inputStream()).use { zis ->
            val entry = generateSequence { zis.nextEntry }.first { !it.isDirectory }
            assertEquals("config.json", entry.name)
            val json = zis.readBytes().decodeToString()
            assertTrue(json.contains("\"schema_version\""))
            assertEquals(
                SchemaDispatch.Current,
                ExportableStoreRegistry.dispatchSchemaVersion(1, 1),
            )
        }
    }

    @Test
    fun realExport_zip_thenRealStreamImport_roundTripsFourStoreFamilies() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val favLink = "https://a.example/fav-1"
        val readOnlyLink = "https://b.example/read-2"
        val rssUrl = "https://rss.example/feed.xml"
        // 相对 now：已读保留 7 天，写死日历日会随时间自行变红（unit-test-guard-conventions）
        val readAt = System.currentTimeMillis() - 60_000L
        val config = ExportedConfig(
            version = CONFIG_VERSION,
            schemaVersion = CONFIG_VERSION,
            favoriteLinks = listOf(favLink),
            favoriteArticles = listOf(
                ExportedFavoriteArticle(
                    link = favLink,
                    isRead = true,
                    title = "收藏文章",
                    description = "d",
                    pubDate = "",
                    source = "S",
                    showOriginal = true,
                ),
            ),
            rssSources = listOf(RssSourceEntry(rssUrl, "示例源")),
            showOriginalByLink = mapOf(favLink to true),
            readLinks = mapOf(readOnlyLink to readAt),
        )
        val feedRepository = feedRepository(ctx)

        // 真实导出：与 exportToDownloads 同一 writeExportToStream，再按 exportZipToDownloads 的形态打进 zip。
        val jsonBytes = ByteArrayOutputStream().also { out ->
            ConfigExportMedia.writeExportToStream(ctx, config, out, ImageCacheDataStore(ctx), feedRepository)
        }.toByteArray()
        val zipBytes = ByteArrayOutputStream().also { buf ->
            ZipOutputStream(buf).use { zos ->
                zos.putNextEntry(ZipEntry(ZIP_CONFIG_ENTRY))
                zos.write(jsonBytes)
                zos.closeEntry()
            }
        }.toByteArray()

        val exportedJson = ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            val entry = generateSequence { zis.nextEntry }.first { !it.isDirectory }
            assertEquals(ZIP_CONFIG_ENTRY, entry.name)
            zis.readBytes().decodeToString()
        }
        assertTrue(exportedJson.contains("\"version\":1"))
        assertTrue(exportedJson.contains("\"schema_version\":1"))

        // 真实流式导入：注册表分派 + 落库。
        val favoritesDataStore = FavoritesDataStore(ctx, ListSqlStore(ctx))
        val readLinksDataStore = ReadLinksDataStore(ctx, ListSqlStore(ctx))
        val rssSourceDataStore = RssSourceDataStore(ctx, ListSqlStore(ctx))
        val showOriginalDataStore = ShowOriginalDataStore(ctx, ListSqlStore(ctx))
        val deps = ConfigImportStreamDependencies(
            context = ctx,
            content = ConfigImportContentStores(
                favoritesDataStore = favoritesDataStore,
                readLinksDataStore = readLinksDataStore,
                rssSourceDataStore = rssSourceDataStore,
                showOriginalDataStore = showOriginalDataStore,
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
            ),
            podcast = ConfigImportPodcastStores(
                podcastSettingsDataStore = PodcastSettingsDataStore(ctx),
                volcEngineTtsDataStore = VolcEngineTtsDataStore(ctx),
                podcastDataStore = PodcastDataStore(ctx, ListSqlStore(ctx)),
            ),
        )
        try {
            val result = InputStreamReader(ByteArrayInputStream(exportedJson.toByteArray()), Charsets.UTF_8).use { reader ->
                parseAndApplyConfigImportStream(JsonStreamReadEngine(reader), deps)
            }
            assertTrue(result.success)
            assertEquals("真实导出的顶层键必须全部被注册表认识", 0, result.skippedUnknownStores)

            assertEquals(setOf(favLink), favoritesDataStore.getFavoriteLinks())
            val readLinks = readLinksDataStore.getReadLinksWithTimestamps()
            assertEquals(readAt, readLinks[readOnlyLink])
            assertTrue("收藏文章 is_read=true 必须落已读", readLinks.containsKey(favLink))
            assertEquals(listOf(FeedSource(rssUrl, "示例源")), rssSourceDataStore.getSources())
            assertEquals(true, showOriginalDataStore.getShowOriginal(favLink))
            assertEquals(
                listOf(favLink),
                FeedCacheDataStore(ctx, ListSqlStore(ctx)).getCachedItems().filter { it.link == favLink }.map { it.link },
            )
        } finally {
            // `preferencesDataStore` 委托是进程级单例：导入写进的 RSS 源会泄漏到同 JVM 后续测试
            // （FeedRepository 按源名找 RSS 会找不到「IT之家」而回退旧条目），必须清掉。
            rssSourceDataStore.clearAll()
            favoritesDataStore.removeFavorite(favLink)
        }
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
