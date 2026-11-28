package com.xmankevin.lightspot.data.prefs

import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FeedDescriptionHtmlPolicy.forListRow
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.prefs.sql.ListSqlTransactionStore
import com.xmankevin.lightspot.data.prefs.sql.SqlRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 资讯列表：[ListSqlStore] 四个命名空间。
 * - 正文：一行一条（键 = link，ts = [FeedItem.firstSeenAt]，值 = FeedItem JSON，ord 恒 0）。
 *   有摘要的条目不带 [FeedItem.descriptionHtml]（见 [FeedDescriptionHtmlPolicy.forListRow]），整表读只解码列表要用的字段。
 * - 顺序：一行一条（键 = link，ord = 列表下标，无值）。
 * - HTML：一行一条（键 = link，ts = HTML 指纹，值 = RSS 正文 HTML）；要读正文的地方按 link 取。
 * - 搜索文字：一行一条（键 = link，值 = 去标签正文），只给关键词搜索用。
 * 新资讯插到最前只改顺序小行；正文行只在这条内容真变了才重写，HTML 只在指纹变了才重写。
 * 写入时这条没带 HTML 的，已存的 HTML 保留（与刷新合并「新数据没正文就沿用旧正文」一致）。整表写入一个事务，崩溃不留半截。
 *
 * 1.4.9.10 以前的 `feed_cache_items_v2.json`（及其 `.bak` / `.tmp` 恢复候选）与更早的 Preferences 大键仅作一次性导入源。
 */
internal class FeedItemsSqlStore(
    private val db: ListSqlStore,
    private val legacyFiles: FeedCacheItemsFileStore,
    private val readLegacyPreferencesItems: suspend () -> List<FeedItem>,
    private val clearLegacyPreferencesItems: suspend () -> Unit,
) {
    private companion object {
        const val NS_ITEMS = "feed_items"
        const val NS_ORDER = "feed_items_order"
        const val NS_HTML = "feed_items_html"
        const val NS_SEARCH = "feed_items_search"
        const val TAG = "FeedCacheDataStore"
    }

    private val items = ListRowJsonEngine(NS_ITEMS, FeedItem.serializer())
    private val touched = listOf(NS_ITEMS, NS_ORDER, NS_HTML, NS_SEARCH)

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = NS_ITEMS,
        touched = touched,
        readLegacy = {
            val list = legacyFiles.readBestLegacyItems().ifEmpty { readLegacyPreferencesItems() }
            if (list.isEmpty()) null else ({
                writeAll(this, dedupe(list))
                Log.i(TAG, "feed items imported into sqlite count=${list.size}")
            })
        },
        clearLegacy = {
            legacyFiles.deleteAll()
            clearLegacyPreferencesItems()
        },
    )

    /** 早于 HTML 分表写下的正文行：HTML 挪进 HTML 命名空间、行里去掉，与完成标记同一事务。 */
    private val htmlSplit = LegacyListImportCoordinator(
        db = db,
        id = NS_HTML,
        touched = touched,
        readLegacy = { { splitHtmlOutOfRows(this) } },
        clearLegacy = {},
    )

    /**
     * 整表读高频；按顺序命名空间的修订号缓存解码结果。
     * 本类写入提交后直接把刚写下的列表登记为新修订号的结果，整表正文 JSON 不必回库重读。
     */
    @Volatile
    private var cached: Pair<Long, List<FeedItem>>? = null

    /**
     * 正在提交的列表，登记在提交后会出现的修订号下。修订号一变订阅方立刻重读，
     * 必须在修订号可见之前就能按新修订号取到，否则订阅方会抢在登记前回库整表重读。
     */
    @Volatile
    private var pending: Pair<Long, List<FeedItem>>? = null

    /**
     * 整表读互斥：冷启动时多路调用方（首页、分流、清理、调度…）同时缓存未命中，
     * 只放第一路真读，其余等它写入缓存后按同一修订号命中，避免同一份正文 JSON 并发解码几十遍。
     */
    private val readAllLock = Mutex()

    /** 写入互斥：提交前后的修订号只差本次一笔时，才能把刚写的列表登记成新修订号的结果。 */
    private val writeLock = Mutex()

    private suspend fun ready() {
        legacy.ensure()
        htmlSplit.ensure()
    }

    private fun cachedFor(revision: Long): List<FeedItem>? =
        cached?.takeIf { it.first == revision }?.second ?: pending?.takeIf { it.first == revision }?.second

    /** 当前修订号的整表结果已在内存（读不必回库）。 */
    fun hasFreshSnapshot(): Boolean = cachedFor(db.revision(NS_ORDER).value) != null

    /** 只往更新的修订号登记，读期间被写入抢先登记的新列表不会被旧读结果盖掉。 */
    @Synchronized
    private fun remember(revision: Long, list: List<FeedItem>) {
        if ((cached?.first ?: Long.MIN_VALUE) < revision) cached = revision to list
    }

    private fun readAll(tx: ListSqlTransactionStore): List<FeedItem> {
        val payload = HashMap<String, SqlRow>()
        for (row in tx.rows(NS_ITEMS)) payload[row.key] = row
        return tx.rows(NS_ORDER).mapNotNull { order -> payload[order.key]?.let(items::decode) }
    }

    private fun writeAll(tx: ListSqlTransactionStore, unique: List<FeedItem>) {
        tx.replaceAll(NS_ITEMS, unique.map { SqlRow(it.link, 0L, it.firstSeenAt, items.encode(it.forListRow())) })
        writeHtml(tx, unique)
        writeOrder(tx, unique)
    }

    /**
     * 已知库里现有整表（[previous] 是当前修订号的结果）时，在内存里比对，只写内容变了的条目；
     * 要删的条目只读键列判断。避免为「只写变化的行」把整表正文 JSON 再从库里读一遍。
     */
    private fun writeChanged(tx: ListSqlTransactionStore, previous: List<FeedItem>, unique: List<FeedItem>) {
        val before = previous.associateBy { it.link }
        for (item in unique) {
            val row = item.forListRow()
            if (before[item.link] != row) tx.upsert(NS_ITEMS, item.link, items.encode(row), ts = item.firstSeenAt)
        }
        val incoming = unique.mapTo(HashSet(unique.size)) { it.link }
        tx.deleteAll(NS_ITEMS, tx.keys(NS_ITEMS) - incoming)
        writeHtml(tx, unique)
        writeOrder(tx, unique)
    }

    /** 带 HTML 的条目指纹变了才重写 HTML 与搜索文字；没带的保留已存；不在列表里的删掉。 */
    private fun writeHtml(tx: ListSqlTransactionStore, unique: List<FeedItem>) {
        val stored = tx.keyTimestamps(NS_HTML)
        for (item in unique) {
            val html = FeedDescriptionHtmlPolicy.of(item) ?: continue
            val fingerprint = FeedDescriptionHtmlPolicy.fingerprint(html)
            if (stored[item.link] == fingerprint) continue
            tx.upsert(NS_HTML, item.link, html, ts = fingerprint)
            tx.upsert(NS_SEARCH, item.link, FeedDescriptionHtmlPolicy.searchText(html))
        }
        val incoming = unique.mapTo(HashSet(unique.size)) { it.link }
        val gone = stored.keys - incoming
        tx.deleteAll(NS_HTML, gone)
        tx.deleteAll(NS_SEARCH, gone)
    }

    private fun writeOrder(tx: ListSqlTransactionStore, unique: List<FeedItem>) {
        tx.replaceAll(NS_ORDER, unique.mapIndexed { index, item -> SqlRow(item.link, index.toLong(), 0L, null) })
    }

    private fun splitHtmlOutOfRows(tx: ListSqlTransactionStore) {
        val stored = tx.keyTimestamps(NS_HTML)
        var moved = 0
        var slimmed = 0
        tx.forEachValueBatch(NS_ITEMS, tx.keys(NS_ITEMS)) { batch ->
            for ((link, raw) in batch) {
                val item = items.decode(SqlRow(link, 0L, 0L, raw)) ?: continue
                val html = FeedDescriptionHtmlPolicy.of(item)
                if (html != null) {
                    val fingerprint = FeedDescriptionHtmlPolicy.fingerprint(html)
                    if (stored[link] != fingerprint) {
                        tx.upsert(NS_HTML, link, html, ts = fingerprint)
                        tx.upsert(NS_SEARCH, link, FeedDescriptionHtmlPolicy.searchText(html))
                    }
                    moved++
                }
                val row = item.forListRow()
                if (row !== item) {
                    tx.upsert(NS_ITEMS, link, items.encode(row), ts = item.firstSeenAt)
                    slimmed++
                }
            }
        }
        val htmlRows = tx.keys(NS_HTML).size
        check(htmlRows >= moved) { "feed items html split: wrote $moved html rows but found $htmlRows" }
        Log.i(TAG, "feed items html split: moved=$moved slimmed=$slimmed")
    }

    private fun dedupe(list: List<FeedItem>): List<FeedItem> {
        val unique = list.distinctBy { it.link }
        if (unique.size != list.size) Log.w(TAG, "feed items: dropped ${list.size - unique.size} duplicate links")
        return unique
    }

    /**
     * 本类唯一写入口（本类之外不写这几个命名空间）。
     * 提交前把新列表登记在下一个修订号下，修订号一可见即可命中；提交失败或修订号没落在预期上就撤掉。
     * [block] 收到的是写入前当前修订号的整表结果（内存里没有则为 null）。
     */
    private suspend fun commit(list: List<FeedItem>, block: (ListSqlTransactionStore, List<FeedItem>?) -> Unit) {
        val rows = list.map { it.forListRow() }
        writeLock.withLock {
            val before = db.revision(NS_ORDER).value
            val previous = cachedFor(before)
            val expected = before + 1
            pending = expected to rows
            try {
                db.edit(touched) { tx -> block(tx, previous) }
                if (db.revision(NS_ORDER).value == expected) remember(expected, rows)
            } finally {
                pending = null
            }
        }
    }

    /** [caller] 由切线程之前的入口记下；缓存命中时不取调用栈。 */
    suspend fun readAll(caller: String? = null): List<FeedItem> {
        cachedFor(db.revision(NS_ORDER).value)?.let { return it }
        val origin = caller ?: feedItemsCallerFrame()
        ready()
        return readAllLock.withLock {
            // 修订号在读之前取：读期间若有写入，结果只登记在旧修订号下，下一次调用会因修订号变化重读。
            val revision = db.revision(NS_ORDER).value
            cachedFor(revision) ?: readAllFromDb(revision, origin)
        }
    }

    private suspend fun readAllFromDb(revision: Long, caller: String): List<FeedItem> {
        val startedAt = SystemClock.elapsedRealtime()
        val list = db.query { readAll(it) }
        remember(revision, list)
        Log.i(
            TAG,
            "feed items readAll from db: revision=$revision rows=${list.size} " +
                "ms=${SystemClock.elapsedRealtime() - startedAt} thread=${Thread.currentThread().name} caller=$caller",
        )
        return list
    }

    /** 列表内全部 link，按列表顺序；只读键列、不解码正文。当前修订号已有整表缓存时直接取。 */
    suspend fun links(): List<String> {
        ready()
        cachedFor(db.revision(NS_ORDER).value)?.let { list -> return list.map { it.link } }
        return db.query { tx ->
            val stored = tx.keys(NS_ITEMS)
            tx.rows(NS_ORDER).mapNotNull { order -> order.key.takeIf { it in stored } }
        }
    }

    /** 冷启动首屏只要前 [limit] 条：读顺序小行，再按键取这几条正文。 */
    suspend fun readPrefix(limit: Int): List<FeedItem> {
        if (limit <= 0) return emptyList()
        ready()
        return db.query { tx ->
            tx.rows(NS_ORDER).asSequence().take(limit).mapNotNull { items.get(tx, it.key) }.toList()
        }
    }

    /** 单条回查，带上 HTML。 */
    suspend fun get(link: String): FeedItem? {
        ready()
        val item = cachedFor(db.revision(NS_ORDER).value)?.firstOrNull { it.link == link }
            ?: db.query { items.get(it, link) }
            ?: return null
        if (item.descriptionHtml != null) return item
        return descriptionHtml(link)?.let { item.copy(descriptionHtml = it) } ?: item
    }

    suspend fun descriptionHtml(link: String): String? {
        ready()
        return db.query { it.row(NS_HTML, link)?.value }
    }

    /** 分批取，单次查询不撑满游标窗口。没有 HTML 的 link 不出现。 */
    suspend fun descriptionHtmlFor(links: Collection<String>): Map<String, String> {
        if (links.isEmpty()) return emptyMap()
        ready()
        return db.query { it.valuesFor(NS_HTML, links) }
    }

    /** link → 写入时存下的去标签正文（只给关键词搜索用）。 */
    suspend fun searchTextFor(links: Collection<String>): Map<String, String> {
        if (links.isEmpty()) return emptyMap()
        ready()
        return db.query { it.valuesFor(NS_SEARCH, links) }
    }

    /** link → 已存 HTML 的指纹（只读键与时间戳列）。 */
    suspend fun descriptionHtmlFingerprints(): Map<String, Long> {
        ready()
        return db.query { it.keyTimestamps(NS_HTML) }
    }

    /** link → firstSeenAt（只读键与时间戳列，不解码正文）。 */
    suspend fun firstSeenByLink(): Map<String, Long> {
        ready()
        return db.query { it.keyTimestamps(NS_ITEMS) }
    }

    suspend fun replaceAll(list: List<FeedItem>) {
        ready()
        val unique = dedupe(list)
        commit(unique) { tx, previous ->
            if (previous != null) writeChanged(tx, previous, unique) else writeAll(tx, unique)
        }
    }

    /** 先完成导入（导入后删旧文件），再清空；旧文件 / 备份不会在之后把清掉的列表恢复回来。 */
    suspend fun clear() {
        legacy.ensure()
        commit(emptyList()) { tx, _ ->
            tx.clear(NS_ITEMS)
            tx.clear(NS_ORDER)
            tx.clear(NS_HTML)
            tx.clear(NS_SEARCH)
        }
    }

    /** 任一写入提交后重新下发整表（走 [readAll] 缓存）。 */
    fun observeAll(): Flow<List<FeedItem>> = flow {
        ready()
        emitAll(db.revision(NS_ORDER).map { readAll(caller = "observeAll") })
    }.distinctUntilChanged()
}

/** 调用栈里第一个本应用、且不在资讯存储内部的帧；只在整表缓存未命中时取。 */
internal fun feedItemsCallerFrame(): String =
    Throwable().stackTrace.firstOrNull { frame ->
        frame.className.startsWith(FEED_ITEMS_APP_PACKAGE) &&
            !frame.className.startsWith(FeedItemsSqlStore::class.java.name) &&
            !frame.className.startsWith(FeedCacheDataStore::class.java.name) &&
            !frame.className.startsWith(FEED_ITEMS_CALLER_HELPER)
    }?.let { "${it.className.substringAfterLast('.')}.${it.methodName}" } ?: "unknown"

private const val FEED_ITEMS_APP_PACKAGE = "com.xmankevin.lightspot"
private const val FEED_ITEMS_CALLER_HELPER = "com.xmankevin.lightspot.data.prefs.FeedItemsSqlStoreKt"
