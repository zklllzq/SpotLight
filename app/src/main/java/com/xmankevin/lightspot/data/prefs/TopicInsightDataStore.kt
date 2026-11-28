package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xmankevin.lightspot.data.insight.store.TopicInsight
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** 旧版整表 JSON 键，仅作一次性导入源。 */
private val Context.topicInsightDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "topic_insight",
)

private const val LEGACY_KEY = "topic_insight_map"

/** 主题洞察：[ListSqlStore] 命名空间一行一条（键 = [TopicInsight.topicKey]）。 */
class TopicInsightDataStore(private val context: Context, private val db: ListSqlStore) {

    private val rows = ListRowJsonEngine("topic_insight", TopicInsight.serializer())

    private val legacyStore = JsonPreferenceStore<Map<String, TopicInsight>>(
        dataStore = context.topicInsightDataStore,
        keyName = LEGACY_KEY,
        serializer = JsonPreferenceStore.serializerOf<Map<String, TopicInsight>>(),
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
            if (context.topicInsightDataStore.data.first()[key] != null) {
                context.topicInsightDataStore.edit { it.remove(key) }
            }
        },
    )

    val allEntriesFlow: Flow<Map<String, TopicInsight>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(rows.ns)) { rows.readMap(it) })
    }

    /** 只查这一个主题的行；其它主题变更时重查但值不变不下发。 */
    fun observe(topicKey: String): Flow<TopicInsight?> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(rows.ns)) { rows.get(it, topicKey) })
    }

    suspend fun getAll(): Map<String, TopicInsight> {
        legacy.ensure()
        return db.query { rows.readMap(it) }
    }

    suspend fun upsert(entry: TopicInsight) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { rows.putKeepingOrder(it, entry.topicKey, entry) }
    }
}
