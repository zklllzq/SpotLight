package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.SqlRow
import com.xmankevin.lightspot.data.prefs.sql.ListSqlTransactionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** 旧版三键（条目 JSON / 顺序 JSON / 上次整理时间），仅作一次性导入源。 */
private val Context.readLaterDataStore: DataStore<Preferences> by preferencesDataStore(name = "read_later")

private const val LEGACY_ENTRIES_KEY = "read_later_map"
private const val LEGACY_ORDER_KEY = "read_later_link_order_json"

/**
 * 稍后阅读：[ListSqlStore] 中条目、AI 整理顺序各一个命名空间（一行一条），上次整理时间存 meta；
 * 跨三者的写入在同一事务内完成。
 */
class ReadLaterDataStore(private val context: Context, private val db: ListSqlStore) {

    companion object {
        /** 稍后阅读条目保留时长；与 [ReadLinksDataStore.READ_LINK_RETENTION_MS] 一致。 */
        const val READ_LATER_RETENTION_MS = ReadLinksDataStore.READ_LINK_RETENTION_MS

        fun entryRetentionAgeMs(entry: ReadLaterEntry): Long =
            ReadLaterPrunePolicy.entryRetentionAgeMs(entry)

        private const val NS_ORDER = "read_later_order"
        private const val META_LAST_ORGANIZE_AT = "read_later_last_organize_at"
        private val KEY_LAST_ORGANIZE_AT = longPreferencesKey("read_later_last_organize_at")
    }

    private val entries = ListRowJsonEngine("read_later", ReadLaterEntry.serializer())
    private val touched = listOf(entries.ns, NS_ORDER)

    private val legacyEntries = JsonPreferenceStore<Map<String, ReadLaterEntry>>(
        dataStore = context.readLaterDataStore,
        keyName = LEGACY_ENTRIES_KEY,
        serializer = JsonPreferenceStore.serializerOf<Map<String, ReadLaterEntry>>(),
        default = emptyMap(),
    )
    private val legacyOrder = JsonPreferenceStore<List<String>>(
        dataStore = context.readLaterDataStore,
        keyName = LEGACY_ORDER_KEY,
        serializer = JsonPreferenceStore.serializerOf<List<String>>(),
        default = emptyList(),
    )

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = entries.ns,
        touched = touched,
        readLegacy = {
            val map = legacyEntries.read()
            val order = legacyOrder.read()
            val lastOrganizeAt = context.readLaterDataStore.data.first()[KEY_LAST_ORGANIZE_AT]
            if (map.isEmpty() && order.isEmpty() && lastOrganizeAt == null) null else ({
                writeAll(this, map, order, lastOrganizeAt ?: 0L)
            })
        },
        clearLegacy = {
            val prefs = context.readLaterDataStore.data.first()
            if (prefs.asMap().isNotEmpty()) {
                context.readLaterDataStore.edit {
                    it.remove(stringPreferencesKey(LEGACY_ENTRIES_KEY))
                    it.remove(stringPreferencesKey(LEGACY_ORDER_KEY))
                    it.remove(KEY_LAST_ORGANIZE_AT)
                }
            }
        },
    )

    private fun putEntry(tx: ListSqlTransactionStore, entry: ReadLaterEntry, ord: Long) {
        entries.put(tx, entry.link, entry, ts = entry.addedAt, ord = ord)
    }

    private fun readEntries(tx: ListSqlTransactionStore): Map<String, ReadLaterEntry> = entries.readMap(tx)

    private fun readOrder(tx: ListSqlTransactionStore): List<String> = tx.orderedKeys(NS_ORDER)

    private val sharedEntries = db.sharedRead(listOf(entries.ns)) { readEntries(it) }
    private val sharedOrder = db.sharedRead(listOf(NS_ORDER)) { readOrder(it) }

    /** [candidates] 中在库里的条目行；整表可能很大、要改的通常只有几条，先比键再取值。 */
    private fun entryRowsIn(tx: ListSqlTransactionStore, candidates: Set<String>): List<SqlRow> =
        tx.rowsFor(entries.ns, tx.keys(entries.ns).filter { it in candidates })

    private fun writeOrder(tx: ListSqlTransactionStore, order: List<String>) {
        tx.replaceAll(NS_ORDER, order.distinct().mapIndexed { index, link -> SqlRow(link, index.toLong(), 0L, null) })
    }

    private fun writeEntries(tx: ListSqlTransactionStore, map: Map<String, ReadLaterEntry>) {
        entries.replaceOrdered(tx, map.entries.map { it.key to it.value }, tsOf = { it.addedAt })
    }

    private fun writeAll(tx: ListSqlTransactionStore, map: Map<String, ReadLaterEntry>, order: List<String>, lastOrganizeAt: Long) {
        writeEntries(tx, map)
        writeOrder(tx, order)
        tx.setMeta(META_LAST_ORGANIZE_AT, lastOrganizeAt.toString())
    }

    val allEntriesFlow: Flow<Map<String, ReadLaterEntry>> = flow {
        legacy.ensure()
        emitAll(sharedEntries.observe())
    }

    /** AI 整理后的链接顺序（仅含曾成功整理过的条目子集；与 [allEntriesFlow] 合并解析）。 */
    val orderedLinksFlow: Flow<List<String>> = flow {
        legacy.ensure()
        emitAll(sharedOrder.observe())
    }

    val lastOrganizeAtFlow: Flow<Long> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(NS_ORDER)) { it.meta(META_LAST_ORGANIZE_AT)?.toLongOrNull() ?: 0L })
    }

    suspend fun getAll(): Map<String, ReadLaterEntry> {
        legacy.ensure()
        return sharedEntries.get()
    }

    suspend fun clearAll() {
        legacy.ensure()
        db.edit(touched) { tx ->
            tx.clear(entries.ns)
            tx.clear(NS_ORDER)
            tx.setMeta(META_LAST_ORGANIZE_AT, null)
        }
    }

    suspend fun addOrUpdate(entry: ReadLaterEntry) {
        legacy.ensure()
        db.edit(listOf(entries.ns)) { tx ->
            val ord = tx.row(entries.ns, entry.link)?.ord ?: (tx.maxOrd(entries.ns) + 1)
            putEntry(tx, entry, ord)
        }
    }

    suspend fun archive(link: String, archived: Boolean) {
        legacy.ensure()
        db.edit(listOf(entries.ns)) { tx ->
            val row = tx.row(entries.ns, link) ?: return@edit
            val old = entries.decode(row) ?: return@edit
            putEntry(tx, old.copy(archived = archived), row.ord)
        }
    }

    /**
     * 应用 AI 整理结果：持久化顺序、全局「上次整理时间」，并将参与整理的条目 [organizedAt] 更新为 [timestamp]。
     * [linksOrganizedThisRun] 非空时仅更新该子集（增量整理）；为空时更新 [orderedLinks] 全部 link。
     */
    suspend fun applyOrganizeResult(
        orderedLinks: List<String>,
        timestamp: Long,
        linksOrganizedThisRun: Set<String>? = null,
    ) {
        legacy.ensure()
        db.edit(touched) { tx ->
            writeOrder(tx, orderedLinks)
            tx.setMeta(META_LAST_ORGANIZE_AT, timestamp.toString())
            val markSet = linksOrganizedThisRun ?: orderedLinks.toSet()
            for (row in entryRowsIn(tx, markSet)) {
                val entry = entries.decode(row) ?: continue
                putEntry(tx, entry.copy(organizedAt = timestamp), row.ord)
            }
        }
    }

    /** 配置导入：整体覆盖稍后阅读数据。 */
    suspend fun replaceAllForImport(
        entries: Map<String, ReadLaterEntry>,
        orderedLinks: List<String>,
        lastOrganizeAt: Long,
    ) {
        legacy.ensure()
        db.edit(touched) { tx -> writeAll(tx, entries, orderedLinks, lastOrganizeAt) }
    }

    /** 移除发布时间早于 [maxAgeDays] 的条目（含已归档）；返回被删 link。 */
    suspend fun pruneOlderThan(
        maxAgeDays: Int = 7,
        anchorNowMs: Long = System.currentTimeMillis(),
        entryAgeMs: (ReadLaterEntry) -> Long,
    ): Set<String> {
        val cutoff = anchorNowMs - maxAgeDays * 24L * 60 * 60 * 1000L
        legacy.ensure()
        return db.edit(touched) { tx ->
            val (keep, removedLinks) = ReadLaterPrunePolicy.partitionByAge(readEntries(tx), cutoff, entryAgeMs)
            if (removedLinks.isNotEmpty()) {
                tx.deleteAll(entries.ns, removedLinks)
                writeOrder(tx, ReadLaterPrunePolicy.filterOrderedLinks(readOrder(tx), keep.keys))
            }
            removedLinks
        }
    }

    /** 将当前已读链接对应的稍后读条目归档（批量清理已处理）。 */
    suspend fun archiveEntriesInReadSet(readLinks: Set<String>) {
        if (readLinks.isEmpty()) return
        legacy.ensure()
        db.edit(listOf(entries.ns)) { tx ->
            for (row in entryRowsIn(tx, readLinks)) {
                val entry = entries.decode(row) ?: continue
                if (!entry.archived) putEntry(tx, entry.copy(archived = true), row.ord)
            }
        }
    }

    /**
     * 分流重跑前清空由 AI 分流自动写入的「稍后阅读」条目，避免历史累积污染本轮 NOW/SKIP 过滤与 LATER 展示。
     * 保留 [ReadLaterEntry.origin] == "manual" 的手动加入条目；旧版本写入的条目 origin 为空，视为可清理。
     */
    suspend fun removeAiTriageLaterEntries(): Set<String> {
        legacy.ensure()
        return db.edit(touched) { tx ->
            val removed = readEntries(tx).filterValues { it.origin != "manual" }.keys
            if (removed.isNotEmpty()) {
                tx.deleteAll(entries.ns, removed)
                tx.deleteAll(NS_ORDER, removed)
            }
            removed
        }
    }
}
