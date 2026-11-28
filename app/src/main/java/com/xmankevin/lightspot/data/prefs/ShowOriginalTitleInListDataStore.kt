package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.serializer

/** 旧版整表 JSON 键，仅作一次性导入源。 */
private val Context.showOriginalTitleInListDataStore: DataStore<Preferences> by preferencesDataStore(name = "show_original_title_in_list")

private const val LEGACY_KEY = "show_original_title_in_list_by_link"

/**
 * 列表卡片标题显示模式（原文/译文）记忆，独立于文章内容页的 showOriginal。
 * 仅对有译文的文章有意义；支持个人配置导入/导出（仅收藏文章）。
 * [ListSqlStore] 命名空间一行一条（键 = 文章 link）。
 */
class ShowOriginalTitleInListDataStore(private val context: Context, private val db: ListSqlStore) {

    private val rows = ListRowJsonEngine("show_original_title_in_list", Boolean.serializer())

    private val legacyStore = JsonPreferenceStore<Map<String, Boolean>>(
        dataStore = context.showOriginalTitleInListDataStore,
        keyName = LEGACY_KEY,
        serializer = JsonPreferenceStore.serializerOf<Map<String, Boolean>>(),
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
            if (context.showOriginalTitleInListDataStore.data.first()[key] != null) {
                context.showOriginalTitleInListDataStore.edit { it.remove(key) }
            }
        },
    )

    suspend fun getShowOriginalTitleInList(link: String): Boolean? {
        legacy.ensure()
        return db.query { rows.get(it, link) }
    }

    suspend fun setShowOriginalTitleInList(link: String, show: Boolean) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { rows.putKeepingOrder(it, link, show) }
    }

    suspend fun getAllShowOriginalTitleInList(): Map<String, Boolean> {
        legacy.ensure()
        return db.query { rows.readMap(it) }
    }

    suspend fun setShowOriginalTitleInListMap(map: Map<String, Boolean>) {
        if (map.isEmpty()) return
        legacy.ensure()
        db.edit(listOf(rows.ns)) { tx -> map.forEach { (link, show) -> rows.putKeepingOrder(tx, link, show) } }
    }

    suspend fun clearAll() {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { it.clear(rows.ns) }
    }
}
