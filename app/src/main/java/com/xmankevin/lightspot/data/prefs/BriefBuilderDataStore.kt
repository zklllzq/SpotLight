package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xmankevin.lightspot.data.insight.store.BriefDraftEntry
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** 旧版整表 JSON 键，仅作一次性导入源。 */
private val Context.briefBuilderDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "brief_builder",
)

private const val LEGACY_KEY = "brief_builder_map"

/** 研究简报草稿：[ListSqlStore] 命名空间一行一条（键 = [BriefDraftEntry.id]）。 */
class BriefBuilderDataStore(private val context: Context, private val db: ListSqlStore) {

    private val rows = ListRowJsonEngine("brief_builder", BriefDraftEntry.serializer())

    private val legacyStore = JsonPreferenceStore<Map<String, BriefDraftEntry>>(
        dataStore = context.briefBuilderDataStore,
        keyName = LEGACY_KEY,
        serializer = JsonPreferenceStore.serializerOf<Map<String, BriefDraftEntry>>(),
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
            if (context.briefBuilderDataStore.data.first()[key] != null) {
                context.briefBuilderDataStore.edit { it.remove(key) }
            }
        },
    )

    val allEntriesFlow: Flow<Map<String, BriefDraftEntry>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(rows.ns)) { rows.readMap(it) })
    }

    suspend fun getAll(): Map<String, BriefDraftEntry> {
        legacy.ensure()
        return db.query { rows.readMap(it) }
    }

    suspend fun upsert(entry: BriefDraftEntry) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { rows.putKeepingOrder(it, entry.id, entry, ts = entry.generatedAt) }
    }
}
