package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 列表型数据必须一行一条存 [com.xmankevin.lightspot.data.prefs.sql.ListSqlStore]，
 * 不得回退到「整张表塞进一个 DataStore 键、每次写入重写整文件」；旧键只许作一次性导入源（只读 + 导入后清理）。
 */
class ListStoreSqlGuardTest {

    private val sqlBackedStores = listOf(
        "data/prefs/FavoritesDataStore.kt",
        "data/prefs/ReadLinksDataStore.kt",
        "data/prefs/NotInterestedDataStore.kt",
        "data/prefs/NotInterestedFeedItemSnapshotStore.kt",
        "data/prefs/VectorizedLinksDataStore.kt",
        "data/prefs/ReadLaterDataStore.kt",
        "data/prefs/SearchHistoryDataStore.kt",
        "data/prefs/PodcastDataStore.kt",
        "data/prefs/RssSourceDataStore.kt",
        "data/prefs/WatchlistDataStore.kt",
        "data/prefs/InterruptedTaskDataStore.kt",
        "data/prefs/TopicClassificationDataStore.kt",
        "data/prefs/ShowOriginalDataStore.kt",
        "data/prefs/ShowOriginalTitleInListDataStore.kt",
        "data/prefs/QuestionBoxDataStore.kt",
        "data/prefs/TopicInsightDataStore.kt",
        "data/prefs/BriefBuilderDataStore.kt",
        "data/prefs/ReadingInsightsDataStore.kt",
        "data/prefs/FavoriteAutoSummaryDataStore.kt",
        "data/podcast/PodcastPlaybackPositionStore.kt",
        "data/prefs/InboxTriageDataStore.kt",
        "data/prefs/FeedItemsSqlStore.kt",
    )

    @Test
    fun listStores_useSqlRowsWithOneShotLegacyImport() {
        for (rel in sqlBackedStores) {
            val src = SourceGuard.read(rel)
            assertTrue("$rel 须经构造注入 ListSqlStore", src.hasCode("private val db: ListSqlStore"))
            assertFalse("$rel 不得自建库实例", src.hasCode("ListSqlStore("))
            assertTrue("$rel 须经 LegacyListImportCoordinator 一次性导入旧 DataStore", src.hasCode("LegacyListImportCoordinator("))
            assertFalse("$rel 不得再整表写回 DataStore", Regex("""legacy\w*\.(write|update)\(""").containsMatchIn(src))
            assertFalse("$rel 不得再继承整表 JsonPreferenceStore", src.hasCode(": JsonPreferenceStore<"))
        }
    }

    /** 一个库一个所有者：进程内只在装配处建一次，经构造注入给各 Store。 */
    @Test
    fun listSqlStore_constructedOnlyInAppContainer() {
        val builders = SourceGuard.relativePaths { rel, text ->
            rel != "data/prefs/sql/ListSqlStore.kt" && Regex("""\bListSqlStore\(""").containsMatchIn(text)
        }
        assertEquals(setOf("AppContainer.kt"), builders)
        assertFalse(SourceGuard.read("data/prefs/sql/ListSqlStore.kt").hasCode("WeakHashMap"))
    }

    @Test
    fun inferenceHistory_usesSqlTablesAndImportsLegacyShards() {
        val store = SourceGuard.read("data/prefs/InferenceTaskHistoryDataStore.kt")
        val tables = SourceGuard.read("data/prefs/InferenceTaskHistorySqlStore.kt")
        val step = SourceGuard.read("core/migration/LightSpotV14903Migration.kt")
        assertTrue(tables.hasCode("private val db: ListSqlStore"))
        assertFalse(tables.hasCode("ListSqlStore("))
        assertTrue("1.4.9.03 分片目录须导入后清理", tables.hasText("inference_history_shards") && tables.hasCode("importLegacyShardsUnlocked"))
        assertTrue("坏整表须隔离再收敛", tables.hasCode("quarantine(\"records\", raw)"))
        assertTrue(store.hasCode("InferenceTaskHistorySqlStore("))
        assertTrue(store.hasCode("migrateStorageIfNeeded"))
        assertFalse(store.hasCode("stringPreferencesKey(\"records\")"))
        assertFalse(store.hasCode("stringPreferencesKey(\"execution_details\")"))
        assertTrue("已登记的 14903 step id 不得改名", step.hasText("inference_history_shard_v14903"))
        assertTrue(step.hasCode("migrateStorageIfNeeded()"))
    }

    @Test
    fun legacyImport_commitsFlagWithDataBeforeClearingSource() {
        val src = SourceGuard.read("data/prefs/sql/LegacyListImportCoordinator.kt")
        val editAt = src.indexOf("db.edit(touched)")
        val flagAt = src.indexOf("tx.setMeta(flag")
        val clearAt = src.indexOf("clearLegacy()")
        assertTrue("导入数据与完成标记须同一事务", editAt in 0 until flagAt)
        assertTrue("旧数据须在提交后才清理", clearAt > flagAt)
    }
}
