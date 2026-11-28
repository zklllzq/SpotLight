package com.xmankevin.lightspot.data.prefs

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionDetail
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlTransactionStore
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

/**
 * 推理历史存储：[ListSqlStore] 中记录、执行详情各一个命名空间，一行一条（键 = [recordKey]）。
 *
 * 旧形态一次性导入：
 * - 1.4.9.03 文件分片目录 → 导入后删分片（坏分片留在各自 `corrupt/` 取证）；
 * - 更早的 DataStore 整表键 → 可读则导入后删键；不可读则原文落 [quarantineDir] 再删键，迁移必须收敛。
 */
internal class InferenceTaskHistorySqlStore(
    context: Context,
    private val db: ListSqlStore,
    private val json: Json,
    private val prefsStore: DataStore<Preferences>,
) {
    private val records = ListRowJsonEngine(NS_RECORDS, InferenceTaskRecord.serializer(), json)
    private val details = ListRowJsonEngine(NS_DETAILS, InferenceExecutionDetail.serializer(), json)
    private val touched = listOf(NS_RECORDS, NS_DETAILS)

    private val aiDataDir = File(context.filesDir, "app_ai_data")
    private val legacyRecordShardDir = File(aiDataDir, "inference_history_shards")
    private val legacyDetailShardDir = File(aiDataDir, "inference_history_detail_shards")
    private val legacyRecordShards = KeyedJsonShardStore(
        baseDir = legacyRecordShardDir,
        json = json,
        valueSerializer = InferenceTaskRecord.serializer(),
    )
    private val legacyDetailShards = KeyedJsonShardStore(
        baseDir = legacyDetailShardDir,
        json = json,
        valueSerializer = InferenceExecutionDetail.serializer(),
    )
    private val quarantineDir = File(aiDataDir, "inference_history_corrupt")

    private val recordListSerializer = JsonPreferenceStore.serializerOf<List<InferenceTaskRecord>>()
    private val detailMapSerializer = JsonPreferenceStore.serializerOf<Map<String, InferenceExecutionDetail>>()
    private val mutex = Mutex()

    suspend fun needsStorageMigration(): Boolean {
        val raw = prefsStore.data.first()[KEY_RECORDS]
        return (!raw.isNullOrBlank() && raw != "[]") || hasLegacyShards()
    }

    suspend fun migrateIfNeeded() = mutex.withLock { migrateUnlocked() }

    suspend fun load(): Pair<List<InferenceTaskRecord>, Map<String, InferenceExecutionDetail>> = mutex.withLock {
        migrateUnlocked()
        snapshotUnlocked()
    }

    /**
     * 写路径：库内已有数据优先；DataStore 整表不可读时用 [lastReadable]；
     * 否则尝试从 DataStore 导入。冷启动无副本且 JSON 损坏时返回 null（放弃本次写入，不得以空表覆盖）。
     */
    suspend fun loadForMutation(
        lastReadable: List<InferenceTaskRecord>,
    ): Pair<List<InferenceTaskRecord>, Map<String, InferenceExecutionDetail>>? = mutex.withLock {
        importLegacyShardsUnlocked()
        if (db.query { it.keys(NS_RECORDS).isNotEmpty() }) return@withLock snapshotUnlocked()
        val raw = prefsStore.data.first()[KEY_RECORDS]
        if (raw.isNullOrBlank() || raw == "[]") {
            return@withLock emptyList<InferenceTaskRecord>() to db.query { details.readMap(it) }
        }
        val decoded = decodeRecordList(raw)
        if (decoded == null) {
            if (lastReadable.isEmpty()) {
                Log.e(TAG, "abort mutation: records JSON unreadable and no in-memory copy")
                return@withLock null
            }
            Log.e(TAG, "records JSON unreadable; rewriting from last readable copy size=${lastReadable.size}")
            return@withLock lastReadable to db.query { details.readMap(it) }
        }
        persistUnlocked(decoded, parseDetailMap(prefsStore.data.first()[KEY_DETAILS]))
        prefsStore.edit {
            it.remove(KEY_RECORDS)
            it.remove(KEY_DETAILS)
        }
        snapshotUnlocked()
    }

    suspend fun persist(list: List<InferenceTaskRecord>, detailMap: Map<String, InferenceExecutionDetail>) {
        mutex.withLock { persistUnlocked(list, detailMap) }
    }

    suspend fun clearRecordsAndDetails() {
        mutex.withLock {
            db.edit(touched) { tx ->
                tx.clear(NS_RECORDS)
                tx.clear(NS_DETAILS)
            }
            if (hasLegacyShards()) {
                legacyRecordShards.clear()
                legacyDetailShards.clear()
            }
            prefsStore.edit {
                it.remove(KEY_RECORDS)
                it.remove(KEY_DETAILS)
            }
        }
    }

    suspend fun overwriteRawRecordsJsonForTest(raw: String) {
        mutex.withLock {
            db.edit(touched) { tx ->
                tx.clear(NS_RECORDS)
                tx.clear(NS_DETAILS)
            }
            prefsStore.edit { it[KEY_RECORDS] = raw }
        }
    }

    suspend fun rawRecordsJsonForTest(): String? {
        mutex.withLock {
            val stored = db.query { records.readList(it) }
            if (stored.isNotEmpty()) {
                return json.encodeToString(recordListSerializer, stored.sortedByDescending { it.completedAt })
            }
            return prefsStore.data.first()[KEY_RECORDS]
        }
    }

    internal fun corruptFilesForTest(): List<File> =
        listOf(quarantineDir, File(legacyRecordShardDir, KeyedJsonShardStore.CORRUPT_DIR), File(legacyDetailShardDir, KeyedJsonShardStore.CORRUPT_DIR))
            .flatMap { dir -> dir.listFiles { f -> f.isFile }.orEmpty().toList() }

    private suspend fun snapshotUnlocked(): Pair<List<InferenceTaskRecord>, Map<String, InferenceExecutionDetail>> =
        db.query { tx -> records.readList(tx).sortedByDescending { it.completedAt } to details.readMap(tx) }

    private suspend fun migrateUnlocked() {
        importLegacyShardsUnlocked()
        val prefs = prefsStore.data.first()
        val raw = prefs[KEY_RECORDS] ?: return
        if (raw.isNotBlank() && raw != "[]") {
            val list = decodeRecordList(raw)
            if (list == null) {
                quarantine("records", raw)
                prefs[KEY_DETAILS]?.let { quarantine("execution_details", it) }
            } else {
                persistUnlocked(list, parseDetailMap(prefs[KEY_DETAILS]))
            }
        }
        prefsStore.edit {
            it.remove(KEY_RECORDS)
            it.remove(KEY_DETAILS)
        }
    }

    /** 1.4.9.03 分片目录 → 库；导入提交后才删分片文件。 */
    private suspend fun importLegacyShardsUnlocked() {
        if (!hasLegacyShards()) return
        val shardRecords = legacyRecordShards.getAll()
        val shardDetails = legacyDetailShards.getAll()
        db.edit(touched) { tx ->
            shardRecords.forEach { (key, record) -> putRecord(tx, key, record) }
            shardDetails.forEach { (key, detail) -> details.put(tx, key, detail) }
        }
        legacyRecordShards.clear()
        legacyDetailShards.clear()
        Log.i(TAG, "imported legacy shards records=${shardRecords.size} details=${shardDetails.size}")
    }

    /** 只看目录、不建目录：新装机不应留下空的旧分片目录。 */
    private fun hasLegacyShards(): Boolean =
        listOf(legacyRecordShardDir, legacyDetailShardDir).any { dir ->
            dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }?.isNotEmpty() == true
        }

    private fun putRecord(tx: ListSqlTransactionStore, key: String, record: InferenceTaskRecord) {
        records.put(tx, key, record, ts = record.completedAt)
    }

    private suspend fun persistUnlocked(
        list: List<InferenceTaskRecord>,
        detailMap: Map<String, InferenceExecutionDetail>,
    ) {
        val keyed = LinkedHashMap<String, InferenceTaskRecord>()
        list.forEach { rec -> keyed[recordKey(rec)] = rec }
        db.edit(touched) { tx ->
            syncNamespace(tx, NS_RECORDS, keyed.mapValues { (_, rec) -> records.encode(rec) }) { key ->
                keyed.getValue(key).completedAt
            }
            val keptDetails = detailMap.filterKeys { it in keyed }
            syncNamespace(tx, NS_DETAILS, keptDetails.mapValues { (_, detail) -> details.encode(detail) }) { 0L }
        }
    }

    /** 增量同步：只写 JSON 变化的行、只删多出的行。 */
    private fun syncNamespace(tx: ListSqlTransactionStore, ns: String, encoded: Map<String, String>, tsOf: (String) -> Long) {
        val existing = tx.rows(ns).associate { it.key to it.value }
        for ((key, value) in encoded) {
            if (existing[key] != value) tx.upsert(ns, key, value, ts = tsOf(key))
        }
        tx.deleteAll(ns, existing.keys - encoded.keys)
    }

    private fun quarantine(label: String, raw: String) {
        runCatching {
            if (!quarantineDir.isDirectory) quarantineDir.mkdirs()
            val target = File(quarantineDir, "$label-${System.currentTimeMillis()}.json")
            target.writeText(raw)
            Log.w(TAG, "quarantined unreadable table label=$label bytes=${raw.length} → ${target.name}")
        }.onFailure { Log.e(TAG, "quarantine failed label=$label", it) }
    }

    private fun decodeRecordList(raw: String): List<InferenceTaskRecord>? {
        return try {
            json.decodeFromString(recordListSerializer, raw)
        } catch (e: Exception) {
            Log.e(TAG, "decode records JSON failed len=${raw.length}", e)
            null
        }
    }

    private fun parseDetailMap(raw: String?): Map<String, InferenceExecutionDetail> =
        try {
            if (raw.isNullOrBlank()) emptyMap() else json.decodeFromString(detailMapSerializer, raw)
        } catch (_: Exception) {
            emptyMap()
        }

    companion object {
        private const val TAG = "InferenceTaskHistory"
        private const val NS_RECORDS = "inference_records"
        private const val NS_DETAILS = "inference_details"
        val KEY_RECORDS = stringPreferencesKey("records")
        val KEY_DETAILS = stringPreferencesKey("execution_details")
        fun recordKey(record: InferenceTaskRecord): String = "${record.taskId}_${record.completedAt}"
    }
}
