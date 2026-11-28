package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 14903 两条整表→分片迁移：坏 JSON 必须隔离后收敛，不能永远 requiresWork，也不能静默丢弃。 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ShardMigrationConvergenceTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Test
    fun inferenceHistory_unreadableTable_isQuarantinedAndMigrationConverges() = runBlocking {
        val store = InferenceTaskHistoryDataStore(app, ListSqlStore(app))
        store.overwriteRawRecordsJsonForTest("{not-json")
        assertTrue(store.needsStorageMigration())

        store.migrateStorageIfNeeded()

        assertFalse("坏 JSON 迁移后不得再 requiresWork", store.needsStorageMigration())
        assertTrue(store.corruptShardFilesForTest().any { it.readCode() == "{not-json" })
        assertTrue(store.getRecords().isEmpty())

        store.migrateStorageIfNeeded()
        assertFalse(store.needsStorageMigration())
    }

    @Test
    fun articleInsight_unreadableTable_isQuarantinedNotSilentlyDropped() = runBlocking {
        val store = ArticleInsightDataStore(app)
        store.overwriteRawMapJsonForTest("{not-json")
        assertTrue(store.needsWholeMapShardMigration())

        store.migrateWholeMapToShardsIfNeeded()

        assertFalse(store.needsWholeMapShardMigration())
        assertEquals(1, store.corruptFilesForTest().count { it.readCode() == "{not-json" })
        assertTrue(store.getAll().isEmpty())
    }

    @Test
    fun articleInsight_readableTable_migratesToShardsOnce() = runBlocking {
        val store = ArticleInsightDataStore(app)
        val insight = ArticleInsight(link = "https://lightspot.test/x")
        store.overwriteRawMapJsonForTest(
            com.xmankevin.lightspot.data.json.LightSpotJsonEngine.shared.encodeToString(
                kotlinx.serialization.builtins.MapSerializer(kotlinx.serialization.serializer<String>(), ArticleInsight.serializer()),
                mapOf(insight.link to insight),
            ),
        )

        store.migrateWholeMapToShardsIfNeeded()

        assertFalse(store.needsWholeMapShardMigration())
        assertEquals(insight.link, store.get(insight.link)?.link)
        assertTrue(store.corruptFilesForTest().isEmpty())
    }
}
