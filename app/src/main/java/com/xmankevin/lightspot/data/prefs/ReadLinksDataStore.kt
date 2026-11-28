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

/** 旧版「link\u0001时间戳」集合键，仅作一次性导入源。 */
private val Context.readLinksDataStore: DataStore<Preferences> by preferencesDataStore(name = "read_links")

/** 已读 link：[ListSqlStore] 命名空间 [NS] 一行一条（ts = 标记已读时间）。 */
class ReadLinksDataStore(private val context: Context, private val db: ListSqlStore) {

    companion object {
        private val READ_LINKS = stringSetPreferencesKey("read_links")
        private const val SEP = "\u0001"
        private const val NS = "read_links"
        /** 未收藏已读 link 保留时长；与 [pruneOldReads]、[filterRetainedReadEntries] 一致。 */
        const val READ_LINK_RETENTION_MS = 7 * 24 * 60 * 60 * 1000L
        /** AI 速览「近期阅读」块：仅统计该窗口内的已读（不含收藏永久保留例外）。 */
        const val READ_LINK_INSIGHT_RECENT_MS = 3 * 24 * 60 * 60 * 1000L
        private const val MAX_AGE_MS = READ_LINK_RETENTION_MS

        fun filterRetainedReadEntries(
            entries: Map<String, Long>,
            favoriteLinks: Set<String>,
            now: Long = System.currentTimeMillis(),
        ): Map<String, Long> = entries.filter { (link, ts) ->
            link in favoriteLinks || now - ts <= MAX_AGE_MS
        }

        /** 仅 3 天内已读，供 AI 速览 prompt「近期阅读」；超过 3 天的收藏已读不计入。 */
        fun filterRecentReadEntriesForInsight(
            entries: Map<String, Long>,
            now: Long = System.currentTimeMillis(),
        ): Map<String, Long> = entries.filter { (_, ts) ->
            now - ts <= READ_LINK_INSIGHT_RECENT_MS
        }

        internal fun parseLegacyEntries(raw: Set<String>, now: Long): Map<String, Long> =
            raw.mapNotNull { entry ->
                val parts = entry.split(SEP)
                when {
                    parts.size == 2 -> parts[0] to (parts[1].toLongOrNull() ?: now)
                    entry.isNotBlank() -> entry to now
                    else -> null
                }
            }.toMap()
    }

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = NS,
        touched = listOf(NS),
        readLegacy = {
            val raw = context.readLinksDataStore.data.first()[READ_LINKS].orEmpty()
            if (raw.isEmpty()) null else {
                val entries = parseLegacyEntries(raw, System.currentTimeMillis())
                ({ entries.forEach { (link, ts) -> upsert(NS, link, ts = ts) } })
            }
        },
        clearLegacy = {
            if (context.readLinksDataStore.data.first()[READ_LINKS] != null) {
                context.readLinksDataStore.edit { it.remove(READ_LINKS) }
            }
        },
    )

    private fun ListSqlTransactionStore.entries(): Map<String, Long> = rows(NS).associate { it.key to it.ts }

    val readLinks: Flow<Set<String>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(NS)) { it.keys(NS) })
    }

    suspend fun getReadLinks(): Set<String> {
        legacy.ensure()
        return db.query { it.keys(NS) }
    }

    /** 已读链接 → 标记已读时间戳（ms），供 AI 速览等与近期阅读关系提示使用。 */
    suspend fun getReadLinksWithTimestamps(): Map<String, Long> {
        legacy.ensure()
        return db.query { it.entries() }
    }

    /** 7 天内或仍收藏的已读 link→时间戳（与 [pruneOldReads] 规则一致，只读不落盘）。 */
    suspend fun getRetainedReadLinksWithTimestamps(favoriteLinks: Set<String>): Map<String, Long> {
        val now = System.currentTimeMillis()
        return filterRetainedReadEntries(getReadLinksWithTimestamps(), favoriteLinks, now)
    }

    /** 3 天内已读 link→时间戳（AI 速览「近期阅读」专用，只读不落盘）。 */
    suspend fun getRecentReadLinksForInsight(): Map<String, Long> {
        val now = System.currentTimeMillis()
        return filterRecentReadEntriesForInsight(getReadLinksWithTimestamps(), now)
    }

    suspend fun addRead(link: String) {
        legacy.ensure()
        db.edit(listOf(NS)) { it.upsert(NS, link, ts = System.currentTimeMillis()) }
    }

    /** 取消某条资讯的「已读」标记（例如加入稍后阅读时希望信息流恢复为未读）。 */
    suspend fun removeRead(link: String) {
        legacy.ensure()
        db.edit(listOf(NS)) { it.delete(NS, link) }
    }

    /** 配置导入：整体覆盖已读链接（含时间戳）。 */
    suspend fun replaceAllFromImport(entries: Map<String, Long>) {
        legacy.ensure()
        db.edit(listOf(NS)) { tx ->
            tx.clear(NS)
            entries.forEach { (link, ts) -> tx.upsert(NS, link, ts = ts) }
        }
    }

    /** 配置导入流式解析：合并单条或少量已读 link。 */
    suspend fun mergeLinksForImport(links: Map<String, Long>) {
        if (links.isEmpty()) return
        legacy.ensure()
        db.edit(listOf(NS)) { tx -> links.forEach { (link, ts) -> tx.upsert(NS, link, ts = ts) } }
    }

    /** 删除未收藏且超过 [READ_LINK_RETENTION_MS] 的已读 link；[favoriteLinks] 内条目无论多久均保留。 */
    suspend fun pruneOldReads(favoriteLinks: Set<String>) {
        legacy.ensure()
        val now = System.currentTimeMillis()
        val expired = db.query { tx ->
            val entries = tx.entries()
            entries.keys - filterRetainedReadEntries(entries, favoriteLinks, now).keys
        }
        if (expired.isEmpty()) return
        db.edit(listOf(NS)) { it.deleteAll(NS, expired) }
    }
}
