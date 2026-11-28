package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import kotlinx.coroutines.flow.first

/** 旧版整表 JSON 键，仅作一次性导入源。 */
private val Context.notInterestedFeedItemSnapshotDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "not_interested_feed_item_snapshots",
)

private const val LEGACY_KEY = "snapshots_by_link"

/**
 * 标记「不感兴趣」时持久化的 [FeedItem] 最小快照；feed retention prune 后仍可后台预向量化。
 * [ListSqlStore] 命名空间一行一条（键 = link）。
 */
class NotInterestedFeedItemSnapshotStore(private val context: Context, private val db: ListSqlStore) {

    private val rows = ListRowJsonEngine("ni_feed_snapshots", FeedItem.serializer())

    private val legacyStore = JsonPreferenceStore<Map<String, FeedItem>>(
        dataStore = context.notInterestedFeedItemSnapshotDataStore,
        keyName = LEGACY_KEY,
        serializer = JsonPreferenceStore.serializerOf<Map<String, FeedItem>>(),
        default = emptyMap(),
    )

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = rows.ns,
        touched = listOf(rows.ns),
        readLegacy = {
            val map = legacyStore.read()
            if (map.isEmpty()) null else ({ map.forEach { (link, item) -> rows.put(this, link, item) } })
        },
        clearLegacy = {
            val key = stringPreferencesKey(LEGACY_KEY)
            if (context.notInterestedFeedItemSnapshotDataStore.data.first()[key] != null) {
                context.notInterestedFeedItemSnapshotDataStore.edit { it.remove(key) }
            }
        },
    )

    suspend fun get(link: String): FeedItem? {
        if (link.isBlank()) return null
        legacy.ensure()
        return db.query { rows.get(it, link) }
    }

    suspend fun getAll(): Map<String, FeedItem> {
        legacy.ensure()
        return db.query { rows.readMap(it) }
    }

    /** v14810：清理数据页「不感兴趣数据」卡片联动清空。 */
    suspend fun clearAll() {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { it.clear(rows.ns) }
    }

    suspend fun save(link: String, item: FeedItem) {
        if (link.isBlank()) return
        legacy.ensure()
        db.edit(listOf(rows.ns)) { rows.put(it, link, item) }
    }

    suspend fun saveAll(items: Map<String, FeedItem>) {
        if (items.isEmpty()) return
        legacy.ensure()
        db.edit(listOf(rows.ns)) { tx -> items.forEach { (link, item) -> rows.put(tx, link, item) } }
    }

    suspend fun remove(link: String) {
        if (link.isBlank()) return
        legacy.ensure()
        db.edit(listOf(rows.ns)) { it.delete(rows.ns, link) }
    }
}
