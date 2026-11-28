package com.xmankevin.lightspot.data.prefs.sql

import android.util.Log
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/** 命名空间 [ns] 内「键 → JSON 值」的行编解码；单行损坏只跳过该行，不拖垮整表。 */
internal class ListRowJsonEngine<V>(
    val ns: String,
    private val serializer: KSerializer<V>,
    private val json: Json = LightSpotJsonEngine.shared,
) {
    fun encode(value: V): String = json.encodeToString(serializer, value)

    fun decode(row: SqlRow): V? {
        val raw = row.value ?: return null
        return try {
            json.decodeFromString(serializer, raw)
        } catch (e: Exception) {
            Log.w(TAG, "skip unreadable row ns=$ns key=${row.key.take(80)}", e)
            null
        }
    }

    fun get(tx: ListSqlTransactionStore, key: String): V? = tx.row(ns, key)?.let(::decode)

    /** 按 ord 顺序的「键 → 值」。 */
    fun readMap(tx: ListSqlTransactionStore): LinkedHashMap<String, V> {
        val out = LinkedHashMap<String, V>()
        for (row in tx.rows(ns)) decode(row)?.let { out[row.key] = it }
        return out
    }

    fun readList(tx: ListSqlTransactionStore): List<V> = tx.rows(ns).mapNotNull(::decode)

    fun put(tx: ListSqlTransactionStore, key: String, value: V, ts: Long = 0L, ord: Long = 0L) {
        tx.upsert(ns, key, encode(value), ts = ts, ord = ord)
    }

    /** 已有键留在原位，新键排到末尾；与旧整表 `map + (key to value)` 的顺序一致。 */
    fun putKeepingOrder(tx: ListSqlTransactionStore, key: String, value: V, ts: Long = 0L) {
        val ord = tx.row(ns, key)?.ord ?: (tx.maxOrd(ns) + 1)
        put(tx, key, value, ts = ts, ord = ord)
    }

    /** 整表按给定顺序覆盖（ord = 下标），只写变化的行。 */
    fun replaceOrdered(tx: ListSqlTransactionStore, entries: List<Pair<String, V>>, tsOf: (V) -> Long = { 0L }) {
        tx.replaceAll(
            ns,
            entries.mapIndexed { index, (key, value) -> SqlRow(key, index.toLong(), tsOf(value), encode(value)) },
        )
    }

    private companion object {
        /** 与分片存储同属持久化领域，沿用已登记标签。 */
        const val TAG = "KeyedJsonShardStore"
    }
}
