package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xmankevin.lightspot.data.insight.profile.FollowAttentionMatchSnapshot
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.prefs.sql.SqlRow
import com.xmankevin.lightspot.data.prefs.sql.ListSqlTransactionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

private val Context.topicClassificationDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "topic_classification",
)

private const val KEY_TAG_TO_TOPIC = "tag_to_topic"
private const val KEY_STATUS = "classification_status"
private const val KEY_MIGRATION_DONE = "topic_classification_migration_done"
private const val KEY_CUSTOM_TOPICS = "custom_topics"
private const val KEY_HIDDEN_TAGS = "hidden_tags"
private const val KEY_LAST_INCREMENTAL_SIGNATURE = "last_incremental_request_signature"
private const val KEY_FOLLOW_ATTENTION_SNAPSHOT = "follow_attention_match_snapshot"
private const val KEY_TAG_RENAME_ALIASES = "tag_rename_aliases"

/** 分类状态：idle / running / completed / failed */
const val TOPIC_STATUS_IDLE = "idle"
const val TOPIC_STATUS_RUNNING = "running"
const val TOPIC_STATUS_COMPLETED = "completed"
const val TOPIC_STATUS_FAILED = "failed"

private const val NS_TAG_TO_TOPIC = "topic_tag_to_topic"
private const val NS_TAG_RENAME_ALIASES = "topic_tag_rename_aliases"
private const val NS_CUSTOM_TOPICS = "topic_custom_topics"
private const val NS_HIDDEN_TAGS = "topic_hidden_tags"

/**
 * 主题分类：四个集合（标签→主题、改名别名、自定义主题、隐藏标签）在 [ListSqlStore] 各占一个命名空间、一行一条；
 * 状态 / 迁移旗标 / 增量签名 / 关注快照是单值，仍在 DataStore。旧四个 JSON 键仅作一次性导入源。
 */
class TopicClassificationDataStore(private val context: Context, private val db: ListSqlStore) {
    private val legacyTagToTopic = legacyMapStore(KEY_TAG_TO_TOPIC)
    private val legacyTagRenameAliases = legacyMapStore(KEY_TAG_RENAME_ALIASES)
    private val legacyCustomTopics = legacySetStore(KEY_CUSTOM_TOPICS)
    private val legacyHiddenTags = legacySetStore(KEY_HIDDEN_TAGS)

    private fun legacyMapStore(key: String) = JsonPreferenceStore<Map<String, String>>(
        dataStore = context.topicClassificationDataStore,
        keyName = key,
        serializer = JsonPreferenceStore.serializerOf<Map<String, String>>(),
        default = emptyMap(),
    )

    private fun legacySetStore(key: String) = JsonPreferenceStore<Set<String>>(
        dataStore = context.topicClassificationDataStore,
        keyName = key,
        serializer = JsonPreferenceStore.serializerOf<Set<String>>(),
        default = emptySet(),
    )

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = NS_TAG_TO_TOPIC,
        touched = listOf(NS_TAG_TO_TOPIC, NS_TAG_RENAME_ALIASES, NS_CUSTOM_TOPICS, NS_HIDDEN_TAGS),
        readLegacy = {
            val tagToTopic = legacyTagToTopic.read()
            val aliases = legacyTagRenameAliases.read()
            val custom = legacyCustomTopics.read()
            val hidden = legacyHiddenTags.read()
            if (tagToTopic.isEmpty() && aliases.isEmpty() && custom.isEmpty() && hidden.isEmpty()) null else ({
                writeMap(this, NS_TAG_TO_TOPIC, tagToTopic)
                writeMap(this, NS_TAG_RENAME_ALIASES, aliases)
                writeSet(this, NS_CUSTOM_TOPICS, custom)
                writeSet(this, NS_HIDDEN_TAGS, hidden)
            })
        },
        clearLegacy = {
            val keys = listOf(KEY_TAG_TO_TOPIC, KEY_TAG_RENAME_ALIASES, KEY_CUSTOM_TOPICS, KEY_HIDDEN_TAGS)
                .map { stringPreferencesKey(it) }
            val prefs = context.topicClassificationDataStore.data.first()
            if (keys.any { prefs[it] != null }) {
                context.topicClassificationDataStore.edit { edit -> keys.forEach { edit.remove(it) } }
            }
        },
    )

    private val followAttentionSnapshotStore = JsonPreferenceStore<FollowAttentionMatchSnapshot?>(
        dataStore = context.topicClassificationDataStore,
        keyName = KEY_FOLLOW_ATTENTION_SNAPSHOT,
        serializer = JsonPreferenceStore.serializerOf<FollowAttentionMatchSnapshot>(),
        default = null,
    )

    private fun readMap(tx: ListSqlTransactionStore, ns: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (row in tx.rows(ns)) out[row.key] = row.value.orEmpty()
        return out
    }

    private fun readSet(tx: ListSqlTransactionStore, ns: String): Set<String> = tx.orderedKeys(ns).toCollection(LinkedHashSet())

    private val sharedTagToTopic = db.sharedRead(listOf(NS_TAG_TO_TOPIC)) { readMap(it, NS_TAG_TO_TOPIC) }

    private fun writeMap(tx: ListSqlTransactionStore, ns: String, map: Map<String, String>) {
        tx.replaceAll(ns, map.entries.mapIndexed { index, (k, v) -> SqlRow(k, index.toLong(), 0L, v) })
    }

    private fun writeSet(tx: ListSqlTransactionStore, ns: String, set: Set<String>) {
        tx.replaceAll(ns, set.mapIndexed { index, k -> SqlRow(k, index.toLong(), 0L, null) })
    }

    private fun <T> observe(ns: String, block: (ListSqlTransactionStore) -> T): Flow<T> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(ns), block))
    }

    private suspend fun <T> query(block: (ListSqlTransactionStore) -> T): T {
        legacy.ensure()
        return db.query(block)
    }

    private suspend fun edit(ns: String, block: (ListSqlTransactionStore) -> Unit) {
        legacy.ensure()
        db.edit(listOf(ns), block)
    }

    val tagToTopic: Flow<Map<String, String>> = flow {
        legacy.ensure()
        emitAll(sharedTagToTopic.observe())
    }

    val classificationStatus: Flow<String> =
        context.topicClassificationDataStore.data.map {
            it[stringPreferencesKey(KEY_STATUS)] ?: TOPIC_STATUS_IDLE
        }

    val migrationDone: Flow<Boolean> =
        context.topicClassificationDataStore.data.map {
            it[booleanPreferencesKey(KEY_MIGRATION_DONE)] ?: false
        }

    suspend fun getTagToTopic(): Map<String, String> {
        legacy.ensure()
        return sharedTagToTopic.get()
    }

    suspend fun getCustomTopics(): Set<String> = query { readSet(it, NS_CUSTOM_TOPICS) }

    suspend fun getTagRenameAliases(): Map<String, String> = query { readMap(it, NS_TAG_RENAME_ALIASES) }

    suspend fun setTagRenameAliases(map: Map<String, String>) {
        edit(NS_TAG_RENAME_ALIASES) { writeMap(it, NS_TAG_RENAME_ALIASES, map) }
    }

    suspend fun getHiddenTags(): Set<String> = query { readSet(it, NS_HIDDEN_TAGS) }

    suspend fun setTagToTopic(map: Map<String, String>) {
        edit(NS_TAG_TO_TOPIC) { writeMap(it, NS_TAG_TO_TOPIC, map) }
    }

    suspend fun setClassificationStatus(status: String) {
        context.topicClassificationDataStore.edit { prefs ->
            prefs[stringPreferencesKey(KEY_STATUS)] = status
        }
    }

    suspend fun setMigrationDone(done: Boolean) {
        context.topicClassificationDataStore.edit { prefs ->
            prefs[booleanPreferencesKey(KEY_MIGRATION_DONE)] = done
        }
    }

    suspend fun mergeTagToTopic(updates: Map<String, String>) {
        edit(NS_TAG_TO_TOPIC) { tx ->
            var nextOrd = tx.maxOrd(NS_TAG_TO_TOPIC) + 1
            updates.forEach { (tag, topic) ->
                val ord = tx.row(NS_TAG_TO_TOPIC, tag)?.ord ?: nextOrd++
                tx.upsert(NS_TAG_TO_TOPIC, tag, topic, ord = ord)
            }
        }
    }

    // ── Custom topics ──

    val customTopics: Flow<Set<String>> = observe(NS_CUSTOM_TOPICS) { readSet(it, NS_CUSTOM_TOPICS) }

    suspend fun addCustomTopic(topic: String) = addToSet(NS_CUSTOM_TOPICS, topic)

    suspend fun removeCustomTopic(topic: String) = edit(NS_CUSTOM_TOPICS) { it.delete(NS_CUSTOM_TOPICS, topic) }

    /** 完整写入自定义主题列表（用于配置导入合并）。 */
    suspend fun setCustomTopics(topics: Set<String>) {
        edit(NS_CUSTOM_TOPICS) { writeSet(it, NS_CUSTOM_TOPICS, topics) }
    }

    private suspend fun addToSet(ns: String, value: String) = edit(ns) { tx ->
        if (!tx.contains(ns, value)) tx.upsert(ns, value, ord = tx.maxOrd(ns) + 1)
    }

    // ── Hidden tags ──

    val hiddenTags: Flow<Set<String>> = observe(NS_HIDDEN_TAGS) { readSet(it, NS_HIDDEN_TAGS) }

    suspend fun addHiddenTag(tag: String) = addToSet(NS_HIDDEN_TAGS, tag)

    suspend fun removeHiddenTag(tag: String) = edit(NS_HIDDEN_TAGS) { it.delete(NS_HIDDEN_TAGS, tag) }

    /** 完整写入隐藏标签列表（用于配置导入合并）。 */
    suspend fun setHiddenTags(tags: Set<String>) {
        edit(NS_HIDDEN_TAGS) { writeSet(it, NS_HIDDEN_TAGS, tags) }
    }

    // ── Incremental classification dedup ──

    suspend fun getLastIncrementalSignature(): String? =
        context.topicClassificationDataStore.data.map {
            it[stringPreferencesKey(KEY_LAST_INCREMENTAL_SIGNATURE)]
        }.first()

    suspend fun setLastIncrementalSignature(signature: String?) {
        context.topicClassificationDataStore.edit { prefs ->
            if (signature != null) {
                prefs[stringPreferencesKey(KEY_LAST_INCREMENTAL_SIGNATURE)] = signature
            } else {
                prefs.remove(stringPreferencesKey(KEY_LAST_INCREMENTAL_SIGNATURE))
            }
        }
    }

    suspend fun getFollowAttentionMatchSnapshot(): FollowAttentionMatchSnapshot? =
        followAttentionSnapshotStore.read()

    suspend fun setFollowAttentionMatchSnapshot(snapshot: FollowAttentionMatchSnapshot) {
        followAttentionSnapshotStore.write(snapshot)
    }
}
