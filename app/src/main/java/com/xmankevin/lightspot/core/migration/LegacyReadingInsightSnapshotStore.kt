package com.xmankevin.lightspot.core.migration

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.prefs.aiAppPreferencesDataStore
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import kotlinx.coroutines.flow.first

/** 1.4.9.10 之前的整表 JSON 键，仅作一次性导入源。 */
private val Context.legacyReadingInsightsDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "reading_insights",
)

private const val LEGACY_KEY = "reading_insights_list"

/**
 * 升级步专用：只读/清理旧独立洞察库命名空间。产品路径不得再装配这份库。
 * 从 1.4.9.10 之前直接覆盖安装的，旧快照还在整表 JSON 文件里，先导进命名空间再一起迁。
 */
class LegacyReadingInsightSnapshotStore(
    private val context: Context,
    private val db: ListSqlStore,
) {
    private val rows = ListRowJsonEngine(NS, ReadingInsightSnapshot.serializer())

    private val legacyStore = JsonPreferenceStore<List<ReadingInsightSnapshot>>(
        dataStore = context.legacyReadingInsightsDataStore,
        keyName = LEGACY_KEY,
        serializer = JsonPreferenceStore.serializerOf<List<ReadingInsightSnapshot>>(),
        default = emptyList(),
    )

    private val jsonImport = LegacyListImportCoordinator(
        db = db,
        id = NS,
        touched = listOf(NS),
        readLegacy = {
            val list = legacyStore.read()
            if (list.isEmpty()) {
                null
            } else {
                ({ list.forEach { rows.put(this, it.id, it, ts = it.generatedAt, ord = -it.generatedAt) } })
            }
        },
        clearLegacy = {
            val key = stringPreferencesKey(LEGACY_KEY)
            if (context.legacyReadingInsightsDataStore.data.first()[key] != null) {
                context.legacyReadingInsightsDataStore.edit { it.remove(key) }
            }
        },
    )

    suspend fun getAll(): List<ReadingInsightSnapshot> {
        jsonImport.ensure()
        return db.query { rows.readList(it) }
    }

    suspend fun clearAll() {
        db.edit(listOf(NS)) { tx ->
            tx.deleteAll(NS, tx.rows(NS).map { it.key })
        }
    }

    companion object {
        const val NS = "reading_insights"
    }
}
