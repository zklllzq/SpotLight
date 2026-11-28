package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlTransactionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

/** 旧版整表 JSON 键，仅作一次性导入源。 */
private val Context.searchHistoryDataStore: DataStore<Preferences> by preferencesDataStore(name = "search_history")

@Serializable
data class SearchHistoryEntry(val keyword: String, val timestamp: Long)

private const val LEGACY_KEY = "entries"
private const val MAX_AGE_MS = 7 * 24L * 60 * 60 * 1000

/** 搜索历史：[ListSqlStore] 一行一条，键 = 关键词小写（忽略大小写去重），ts = 搜索时间。 */
class SearchHistoryDataStore(private val context: Context, private val db: ListSqlStore) {

    private val rows = ListRowJsonEngine("search_history", SearchHistoryEntry.serializer())

    private val legacyStore = JsonPreferenceStore<List<SearchHistoryEntry>>(
        dataStore = context.searchHistoryDataStore,
        keyName = LEGACY_KEY,
        serializer = JsonPreferenceStore.serializerOf<List<SearchHistoryEntry>>(),
        default = emptyList(),
    )

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = rows.ns,
        touched = listOf(rows.ns),
        readLegacy = {
            val list = legacyStore.read()
            if (list.isEmpty()) null else ({ writeAll(this, list) })
        },
        clearLegacy = {
            val key = stringPreferencesKey(LEGACY_KEY)
            if (context.searchHistoryDataStore.data.first()[key] != null) {
                context.searchHistoryDataStore.edit { it.remove(key) }
            }
        },
    )

    private fun key(keyword: String) = keyword.lowercase()

    private fun readSorted(tx: ListSqlTransactionStore): List<SearchHistoryEntry> =
        rows.readList(tx).sortedByDescending { it.timestamp }

    private fun withinMaxAge(list: List<SearchHistoryEntry>, now: Long = System.currentTimeMillis()) =
        list.filter { now - it.timestamp < MAX_AGE_MS }

    /** 同一关键词（忽略大小写）只留最新一条。 */
    private fun writeAll(tx: ListSqlTransactionStore, entries: List<SearchHistoryEntry>) {
        tx.clear(rows.ns)
        entries.sortedBy { it.timestamp }.forEach { rows.put(tx, key(it.keyword), it, ts = it.timestamp) }
    }

    val history: Flow<List<SearchHistoryEntry>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(rows.ns)) { readSorted(it) }.map { withinMaxAge(it) })
    }

    suspend fun getHistory(): List<SearchHistoryEntry> {
        legacy.ensure()
        return withinMaxAge(db.query { readSorted(it) })
    }

    suspend fun add(keyword: String) {
        val k = keyword.trim()
        if (k.isBlank()) return
        legacy.ensure()
        val now = System.currentTimeMillis()
        db.edit(listOf(rows.ns)) { tx ->
            rows.put(tx, key(k), SearchHistoryEntry(k, now), ts = now)
            val expired = rows.readList(tx).filter { now - it.timestamp >= MAX_AGE_MS }
            tx.deleteAll(rows.ns, expired.map { key(it.keyword) })
        }
    }

    suspend fun remove(keyword: String) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { tx ->
            if (rows.get(tx, key(keyword))?.keyword == keyword) tx.delete(rows.ns, key(keyword))
        }
    }

    /**
     * 完全覆盖已有搜索历史。
     * @param filterByMaxAge 为 true 时仅保留 7 天内记录；为 false 时保留全部（用于配置导入）。
     */
    suspend fun replaceAll(entries: List<SearchHistoryEntry>, filterByMaxAge: Boolean = true) {
        var cleaned = entries
            .filter { it.keyword.isNotBlank() }
            .sortedByDescending { it.timestamp }
            .distinctBy { it.keyword.lowercase() }
        if (filterByMaxAge) cleaned = withinMaxAge(cleaned)
        legacy.ensure()
        db.edit(listOf(rows.ns)) { writeAll(it, cleaned) }
    }

    /** 配置导入：与本地合并去重（keyword 忽略大小写，保留较新 timestamp）。 */
    suspend fun mergeForImport(imported: List<SearchHistoryEntry>) {
        if (imported.isEmpty()) return
        val merged = mergeSearchHistoryForImport(
            existing = getHistory(),
            imported = imported,
            maxAgeDays = Int.MAX_VALUE,
        )
        replaceAll(merged, filterByMaxAge = false)
    }
}
