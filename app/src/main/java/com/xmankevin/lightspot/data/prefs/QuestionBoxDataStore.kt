package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xmankevin.lightspot.data.insight.store.QuestionBoxEntry
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** 旧版整表 JSON 键，仅作一次性导入源。 */
private val Context.questionBoxDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "question_box",
)

private const val LEGACY_KEY = "question_box_map"

/** 问题盒子：[ListSqlStore] 命名空间一行一条（键 = [QuestionBoxEntry.id]）。 */
class QuestionBoxDataStore(private val context: Context, private val db: ListSqlStore) {

    private val rows = ListRowJsonEngine("question_box", QuestionBoxEntry.serializer())

    private val legacyStore = JsonPreferenceStore<Map<String, QuestionBoxEntry>>(
        dataStore = context.questionBoxDataStore,
        keyName = LEGACY_KEY,
        serializer = JsonPreferenceStore.serializerOf<Map<String, QuestionBoxEntry>>(),
        default = emptyMap(),
    )

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = rows.ns,
        touched = listOf(rows.ns),
        readLegacy = {
            val map = legacyStore.read()
            if (map.isEmpty()) null else ({ rows.replaceOrdered(this, map.entries.map { it.key to it.value }) })
        },
        clearLegacy = {
            val key = stringPreferencesKey(LEGACY_KEY)
            if (context.questionBoxDataStore.data.first()[key] != null) {
                context.questionBoxDataStore.edit { it.remove(key) }
            }
        },
    )

    val allEntriesFlow: Flow<Map<String, QuestionBoxEntry>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(rows.ns)) { rows.readMap(it) })
    }

    suspend fun getAll(): Map<String, QuestionBoxEntry> {
        legacy.ensure()
        return db.query { rows.readMap(it) }
    }

    suspend fun upsert(entry: QuestionBoxEntry) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { rows.putKeepingOrder(it, entry.id, entry, ts = entry.createdAt) }
    }

    suspend fun remove(id: String) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { it.delete(rows.ns, id) }
    }
}
