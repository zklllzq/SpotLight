package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xmankevin.lightspot.data.insight.store.WatchlistEntry
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** 旧版整表 JSON 键，仅作一次性导入源。 */
private val Context.watchlistDataStore: DataStore<Preferences> by preferencesDataStore(name = "watchlist")

private const val LEGACY_KEY = "watchlist_map"

/** 关注清单：[ListSqlStore] 命名空间一行一条（键 = [WatchlistEntry.id]）。 */
class WatchlistDataStore(private val context: Context, private val db: ListSqlStore) {

    private val rows = ListRowJsonEngine("watchlist", WatchlistEntry.serializer())

    private val legacyStore = JsonPreferenceStore<Map<String, WatchlistEntry>>(
        dataStore = context.watchlistDataStore,
        keyName = LEGACY_KEY,
        serializer = JsonPreferenceStore.serializerOf<Map<String, WatchlistEntry>>(),
        default = emptyMap(),
    )

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = rows.ns,
        touched = listOf(rows.ns),
        readLegacy = {
            val map = legacyStore.read()
            if (map.isEmpty()) null else ({ map.forEach { (id, entry) -> rows.put(this, id, entry) } })
        },
        clearLegacy = {
            val key = stringPreferencesKey(LEGACY_KEY)
            if (context.watchlistDataStore.data.first()[key] != null) {
                context.watchlistDataStore.edit { it.remove(key) }
            }
        },
    )

    val allEntriesFlow: Flow<Map<String, WatchlistEntry>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(rows.ns)) { rows.readMap(it) })
    }

    suspend fun getAll(): Map<String, WatchlistEntry> {
        legacy.ensure()
        return db.query { rows.readMap(it) }
    }

    suspend fun upsert(entry: WatchlistEntry) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { rows.put(it, entry.id, entry) }
    }

    suspend fun remove(id: String) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { it.delete(rows.ns, id) }
    }
}
