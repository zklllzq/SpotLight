package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.prefs.sql.ListSqlTransactionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** 旧版整表 JSON 键，仅作一次性导入源。 */
private val Context.readingInsightsDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "reading_insights",
)

private const val LEGACY_KEY = "reading_insights_list"

/**
 * 阅读洞察快照：[ListSqlStore] 命名空间一行一条（键 = [ReadingInsightSnapshot.id]）。
 * 行序 = 生成时间倒序（ord 取 -generatedAt），只留最近 [MAX_SNAPSHOTS] 份。
 */
class ReadingInsightsDataStore(private val context: Context, private val db: ListSqlStore) {

    private companion object {
        const val MAX_SNAPSHOTS = 50
    }

    private val rows = ListRowJsonEngine("reading_insights", ReadingInsightSnapshot.serializer())

    private val legacyStore = JsonPreferenceStore<List<ReadingInsightSnapshot>>(
        dataStore = context.readingInsightsDataStore,
        keyName = LEGACY_KEY,
        serializer = JsonPreferenceStore.serializerOf<List<ReadingInsightSnapshot>>(),
        default = emptyList(),
    )

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = rows.ns,
        touched = listOf(rows.ns),
        readLegacy = {
            val list = legacyStore.read()
            if (list.isEmpty()) null else ({ list.forEach { putSnapshot(this, it) } })
        },
        clearLegacy = {
            val key = stringPreferencesKey(LEGACY_KEY)
            if (context.readingInsightsDataStore.data.first()[key] != null) {
                context.readingInsightsDataStore.edit { it.remove(key) }
            }
        },
    )

    private fun putSnapshot(tx: ListSqlTransactionStore, snapshot: ReadingInsightSnapshot) {
        rows.put(tx, snapshot.id, snapshot, ts = snapshot.generatedAt, ord = -snapshot.generatedAt)
    }

    val snapshotsFlow: Flow<List<ReadingInsightSnapshot>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(rows.ns)) { rows.readList(it) })
    }

    suspend fun getAll(): List<ReadingInsightSnapshot> {
        legacy.ensure()
        return db.query { rows.readList(it) }
    }

    /** 同一周期只留最新一份；读旧行和写新行在同一个事务里。 */
    suspend fun upsertByPeriod(snapshot: ReadingInsightSnapshot) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { tx ->
            rows.readList(tx)
                .filter { it.periodLabel == snapshot.periodLabel }
                .forEach { tx.delete(rows.ns, it.id) }
            putSnapshot(tx, snapshot)
            tx.deleteAll(rows.ns, tx.rows(rows.ns).drop(MAX_SNAPSHOTS).map { it.key })
        }
    }
}
