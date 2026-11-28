package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.prefs.sql.ListSqlTransactionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** 旧版整集合键，仅作一次性导入源。 */
private val Context.notInterestedDataStore: DataStore<Preferences> by preferencesDataStore(name = "not_interested")

/**
 * 持久化用户标记为「不感兴趣」的文章链接及元数据：[ListSqlStore] 命名空间 [NS] 一行一条，
 * ts = 标记时间，值为单条编码（[serializeEntry] / [parseSingleEntry]）。
 */
class NotInterestedDataStore(private val context: Context, private val db: ListSqlStore) {

    companion object {
        private val NOT_INTERESTED_LINKS = stringSetPreferencesKey("not_interested_links")
        private const val SEP = "\u0001"
        private const val NS = "not_interested"
    }

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = NS,
        touched = listOf(NS),
        readLegacy = {
            val raw = context.notInterestedDataStore.data.first()[NOT_INTERESTED_LINKS].orEmpty()
            if (raw.isEmpty()) null else {
                val entries = parseEntries(raw)
                ({ entries.values.forEach { putEntry(it) } })
            }
        },
        clearLegacy = {
            if (context.notInterestedDataStore.data.first()[NOT_INTERESTED_LINKS] != null) {
                context.notInterestedDataStore.edit { it.remove(NOT_INTERESTED_LINKS) }
            }
        },
    )

    private fun ListSqlTransactionStore.putEntry(entry: NotInterestedEntry) {
        upsert(NS, entry.link, serializeEntry(entry), ts = entry.markedAtMillis)
    }

    private fun ListSqlTransactionStore.allEntries(): Map<String, NotInterestedEntry> =
        rows(NS).mapNotNull { row -> row.value?.let { parseSingleEntry(it, row.ts) } }.associateBy { it.link }

    val notInterestedLinksFlow: Flow<Set<String>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(NS)) { it.keys(NS) })
    }

    val entriesFlow: Flow<Map<String, NotInterestedEntry>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(NS)) { it.allEntries() })
    }

    suspend fun getNotInterestedLinks(): Set<String> {
        legacy.ensure()
        return db.query { it.keys(NS) }
    }

    suspend fun getEntry(link: String): NotInterestedEntry? {
        legacy.ensure()
        return db.query { tx -> tx.row(NS, link)?.let { row -> row.value?.let { parseSingleEntry(it, row.ts) } } }
    }

    suspend fun getAllEntries(): Map<String, NotInterestedEntry> {
        legacy.ensure()
        return db.query { it.allEntries() }
    }

    /** 标记为不感兴趣；若已存在则更新时间戳与 metadata。 */
    suspend fun add(
        link: String,
        reasonTypes: Set<NotInterestedReasonType> = NotInterestedReasonType.LEGACY_DEFAULT,
        note: String = "",
    ) {
        val types = reasonTypes.ifEmpty { NotInterestedReasonType.LEGACY_DEFAULT }
        legacy.ensure()
        db.edit(listOf(NS)) { tx ->
            tx.putEntry(
                NotInterestedEntry(
                    link = link,
                    markedAtMillis = System.currentTimeMillis(),
                    reasonTypes = types,
                    note = note.trim(),
                ),
            )
        }
    }

    /** 兼容旧调用：仅 link，默认 CONTENT 方向。 */
    suspend fun add(link: String) {
        add(link, NotInterestedReasonType.LEGACY_DEFAULT, "")
    }

    suspend fun remove(link: String) {
        legacy.ensure()
        db.edit(listOf(NS)) { it.delete(NS, link) }
    }

    suspend fun isNotInterested(link: String): Boolean {
        legacy.ensure()
        return db.query { it.contains(NS, link) }
    }

    /** 配置导入：整体覆盖不感兴趣条目。 */
    suspend fun replaceAllForImport(entries: Map<String, NotInterestedEntry>) {
        legacy.ensure()
        db.edit(listOf(NS)) { tx ->
            tx.clear(NS)
            entries.values.forEach { tx.putEntry(it) }
        }
    }

    /** 配置导入兼容：link -> 时间戳（无 metadata 时 CONTENT 兜底）。 */
    suspend fun replaceAllTimestampsForImport(timestamps: Map<String, Long>) {
        replaceAllForImport(timestamps.mapValues { (link, ts) -> legacyDefaultEntry(link, ts) })
    }

    /** 与旧 API 合并导入：保留已有 metadata，仅补新 link 的时间戳。 */
    suspend fun mergeTimestampsForImport(timestamps: Map<String, Long>) {
        if (timestamps.isEmpty()) return
        legacy.ensure()
        db.edit(listOf(NS)) { tx ->
            timestamps.forEach { (link, ts) ->
                if (!tx.contains(NS, link)) tx.putEntry(legacyDefaultEntry(link, ts))
            }
        }
    }

    suspend fun mergeEntriesForImport(incoming: Map<String, NotInterestedEntry>) {
        if (incoming.isEmpty()) return
        legacy.ensure()
        db.edit(listOf(NS)) { tx -> incoming.values.forEach { tx.putEntry(it) } }
    }

    /** 返回 link -> 标记时间戳（ms）。 */
    suspend fun getAllWithTimestamps(): Map<String, Long> {
        legacy.ensure()
        return db.query { tx -> tx.rows(NS).associate { it.key to it.ts } }
    }

    private fun legacyDefaultEntry(link: String, ts: Long) = NotInterestedEntry(
        link = link,
        markedAtMillis = ts,
        reasonTypes = NotInterestedReasonType.LEGACY_DEFAULT,
        note = "",
    )

    internal fun parseEntries(raw: Set<String>): Map<String, NotInterestedEntry> {
        val now = System.currentTimeMillis()
        return raw.mapNotNull { entry ->
            parseSingleEntry(entry, now)
        }.associateBy { it.link }
    }

    internal fun parseSingleEntry(entry: String, fallbackMillis: Long = System.currentTimeMillis()): NotInterestedEntry? {
        if (entry.isBlank()) return null
        val parts = entry.split(SEP)
        return when (parts.size) {
            1 -> NotInterestedEntry(
                link = parts[0],
                markedAtMillis = fallbackMillis,
                reasonTypes = NotInterestedReasonType.LEGACY_DEFAULT,
                note = "",
            )
            2 -> NotInterestedEntry(
                link = parts[0],
                markedAtMillis = parts[1].toLongOrNull() ?: fallbackMillis,
                reasonTypes = NotInterestedReasonType.LEGACY_DEFAULT,
                note = "",
            )
            3 -> NotInterestedEntry(
                link = parts[0],
                markedAtMillis = parts[1].toLongOrNull() ?: fallbackMillis,
                reasonTypes = NotInterestedReasonType.parseCsv(parts[2])
                    .ifEmpty { NotInterestedReasonType.LEGACY_DEFAULT },
                note = "",
            )
            else -> NotInterestedEntry(
                link = parts[0],
                markedAtMillis = parts[1].toLongOrNull() ?: fallbackMillis,
                reasonTypes = NotInterestedReasonType.parseCsv(parts[2])
                    .ifEmpty { NotInterestedReasonType.LEGACY_DEFAULT },
                note = parts.subList(3, parts.size).joinToString(SEP),
            )
        }
    }

    internal fun serializeEntries(entries: Map<String, NotInterestedEntry>): Set<String> =
        entries.values.map(::serializeEntry).toSet()

    internal fun serializeEntry(e: NotInterestedEntry): String = buildString {
        append(e.link)
        append(SEP)
        append(e.markedAtMillis)
        append(SEP)
        append(NotInterestedReasonType.toCsv(e.reasonTypes))
        if (e.note.isNotBlank()) {
            append(SEP)
            append(e.note.replace(SEP, " "))
        }
    }
}
