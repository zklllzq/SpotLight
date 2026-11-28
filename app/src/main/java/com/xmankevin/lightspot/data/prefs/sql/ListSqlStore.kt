package com.xmankevin.lightspot.data.prefs.sql

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.database.sqlite.SQLiteStatement
import com.xmankevin.lightspot.util.perf.PerfTrace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * 列表型数据（收藏 / 已读 / 稍后读 / 播客 / 推理历史等）的单库存储：一行一条，按命名空间 [SqlRow] 分区。
 * 取代「整张表塞进一个 DataStore 键、每次写入重写整文件」的旧形态；增删改只动涉及的行。
 *
 * 观察语义对齐 DataStore：每个命名空间一个修订号，[edit] 提交后递增，[observe] 据此重新查询。
 */
class ListSqlStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, VERSION) {

    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS entry (" +
                "ns TEXT NOT NULL, k TEXT NOT NULL, ord INTEGER NOT NULL DEFAULT 0, " +
                "ts INTEGER NOT NULL DEFAULT 0, v TEXT, PRIMARY KEY (ns, k)) WITHOUT ROWID",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS entry_ns_ord ON entry (ns, ord)")
        db.execSQL("CREATE TABLE IF NOT EXISTS meta (k TEXT PRIMARY KEY NOT NULL, v TEXT) WITHOUT ROWID")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private val revisions = ConcurrentHashMap<String, MutableStateFlow<Long>>()

    internal fun revision(ns: String): StateFlow<Long> = revisionOf(ns)

    private fun revisionOf(ns: String): MutableStateFlow<Long> = revisions.getOrPut(ns) { MutableStateFlow(0L) }

    internal suspend fun <R> query(block: (ListSqlTransactionStore) -> R): R = withContext(Dispatchers.IO) {
        PerfTrace.section("ListSql.Query") { block(ListSqlTransactionStore(readableDatabase)) }
    }

    /** 单事务写入；提交后递增 [touched] 各命名空间的修订号。 */
    internal suspend fun <R> edit(touched: Collection<String>, block: (ListSqlTransactionStore) -> R): R = withContext(Dispatchers.IO) {
        val raw = writableDatabase
        raw.beginTransaction()
        val result = try {
            val tx = ListSqlTransactionStore(raw)
            PerfTrace.section("ListSql.Edit") { block(tx) }.also {
                tx.close()
                raw.setTransactionSuccessful()
            }
        } finally {
            raw.endTransaction()
        }
        touched.forEach { ns -> revisionOf(ns).update { it + 1 } }
        result
    }

    /** 任一 [namespaces] 变更即重查；首次订阅立即查询一次。 */
    internal fun <T> observe(namespaces: Collection<String>, block: (ListSqlTransactionStore) -> T): Flow<T> {
        val signals = namespaces.map { revisionOf(it) }
        val trigger: Flow<Any> = if (signals.size == 1) signals.single() else combine(signals) { it.toList() }
        return trigger
            .map {
                PerfTrace.section("ListSql.Observe") {
                    block(ListSqlTransactionStore(readableDatabase))
                }
            }
            .flowOn(Dispatchers.IO)
            .distinctUntilChanged()
    }

    companion object {
        const val DB_NAME = "lightspot_lists.db"
        private const val VERSION = 1
    }
}

internal data class SqlRow(val key: String, val ord: Long, val ts: Long, val value: String?)

/** 事务内 / 只读快照内的行级操作；写语句在一次事务内复用编译结果。 */
internal class ListSqlTransactionStore(private val db: SQLiteDatabase) {

    private var upsertStmt: SQLiteStatement? = null
    private var deleteStmt: SQLiteStatement? = null

    fun rows(ns: String): List<SqlRow> = PerfTrace.section("ListSql.Rows") {
        db.rawQuery("SELECT k, ord, ts, v FROM entry WHERE ns = ? ORDER BY ord, k", arrayOf(ns)).use { c ->
            val out = ArrayList<SqlRow>(c.count)
            while (c.moveToNext()) {
                out.add(SqlRow(c.getString(0), c.getLong(1), c.getLong(2), if (c.isNull(3)) null else c.getString(3)))
            }
            out
        }
    }

    fun keys(ns: String): Set<String> =
        db.rawQuery("SELECT k FROM entry WHERE ns = ?", arrayOf(ns)).use { c ->
            val out = LinkedHashSet<String>(c.count)
            while (c.moveToNext()) out.add(c.getString(0))
            out
        }

    /** 只读键与 ts，不取值列；大行（如资讯正文 JSON）只要时间戳时用。 */
    fun keyTimestamps(ns: String): Map<String, Long> =
        db.rawQuery("SELECT k, ts FROM entry WHERE ns = ?", arrayOf(ns)).use { c ->
            val out = HashMap<String, Long>(c.count)
            while (c.moveToNext()) out[c.getString(0)] = c.getLong(1)
            out
        }

    /**
     * 按键分批取值列：先只读各行字节数，再把键按 [maxBytesPerQuery] 分组逐批查询，
     * 单次查询结果不撑满游标窗口；每批交给 [block] 后即可丢弃。库里没有的键不出现。
     */
    fun forEachValueBatch(
        ns: String,
        keys: Collection<String>,
        maxBytesPerQuery: Long = VALUE_BATCH_BYTES,
        block: (Map<String, String>) -> Unit,
    ) {
        if (keys.isEmpty()) return
        val wanted = keys as? Set<String> ?: keys.toHashSet()
        val sizes = db.rawQuery(
            "SELECT k, length(CAST(v AS BLOB)) FROM entry WHERE ns = ? AND v IS NOT NULL",
            arrayOf(ns),
        ).use { c ->
            val out = ArrayList<Pair<String, Long>>()
            while (c.moveToNext()) {
                val key = c.getString(0)
                if (key in wanted) out.add(key to c.getLong(1))
            }
            out
        }
        var batch = ArrayList<String>()
        var batchBytes = 0L
        fun flush() {
            if (batch.isEmpty()) return
            val placeholders = batch.joinToString(",") { "?" }
            val args = arrayOf(ns) + batch.toTypedArray()
            val values = db.rawQuery("SELECT k, v FROM entry WHERE ns = ? AND k IN ($placeholders)", args).use { c ->
                val out = HashMap<String, String>(batch.size * 2)
                while (c.moveToNext()) if (!c.isNull(1)) out[c.getString(0)] = c.getString(1)
                out
            }
            block(values)
            batch = ArrayList()
            batchBytes = 0L
        }
        for ((key, bytes) in sizes) {
            if (batch.isNotEmpty() && (batchBytes + bytes > maxBytesPerQuery || batch.size >= VALUE_BATCH_MAX_KEYS)) flush()
            batch.add(key)
            batchBytes += bytes
        }
        flush()
    }

    fun valuesFor(ns: String, keys: Collection<String>): Map<String, String> {
        val out = HashMap<String, String>()
        forEachValueBatch(ns, keys) { out.putAll(it) }
        return out
    }

    fun row(ns: String, key: String): SqlRow? =
        db.rawQuery("SELECT k, ord, ts, v FROM entry WHERE ns = ? AND k = ?", arrayOf(ns, key)).use { c ->
            if (!c.moveToFirst()) null
            else SqlRow(c.getString(0), c.getLong(1), c.getLong(2), if (c.isNull(3)) null else c.getString(3))
        }

    fun contains(ns: String, key: String): Boolean =
        db.rawQuery("SELECT 1 FROM entry WHERE ns = ? AND k = ? LIMIT 1", arrayOf(ns, key)).use { it.moveToFirst() }

    fun maxOrd(ns: String): Long =
        db.rawQuery("SELECT MAX(ord) FROM entry WHERE ns = ?", arrayOf(ns)).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
        }

    fun upsert(ns: String, key: String, value: String? = null, ts: Long = 0L, ord: Long = 0L) {
        val stmt = upsertStmt ?: db.compileStatement(
            "INSERT OR REPLACE INTO entry (ns, k, ord, ts, v) VALUES (?, ?, ?, ?, ?)",
        ).also { upsertStmt = it }
        stmt.clearBindings()
        stmt.bindString(1, ns)
        stmt.bindString(2, key)
        stmt.bindLong(3, ord)
        stmt.bindLong(4, ts)
        if (value == null) stmt.bindNull(5) else stmt.bindString(5, value)
        stmt.executeInsert()
    }

    fun delete(ns: String, key: String): Boolean {
        val stmt = deleteStmt ?: db.compileStatement("DELETE FROM entry WHERE ns = ? AND k = ?").also { deleteStmt = it }
        stmt.clearBindings()
        stmt.bindString(1, ns)
        stmt.bindString(2, key)
        return stmt.executeUpdateDelete() > 0
    }

    fun deleteAll(ns: String, keys: Collection<String>): Int = keys.count { delete(ns, it) }

    fun clear(ns: String): Int = db.delete("entry", "ns = ?", arrayOf(ns))

    /** 整表覆盖：只写变化的行、只删多出的行。 */
    fun replaceAll(ns: String, rows: List<SqlRow>) {
        val existing = rows(ns).associateBy { it.key }
        val incomingKeys = HashSet<String>(rows.size)
        for (row in rows) {
            incomingKeys.add(row.key)
            if (existing[row.key] != row) upsert(ns, row.key, row.value, row.ts, row.ord)
        }
        for (key in existing.keys) if (key !in incomingKeys) delete(ns, key)
    }

    fun meta(key: String): String? =
        db.rawQuery("SELECT v FROM meta WHERE k = ?", arrayOf(key)).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        }

    fun setMeta(key: String, value: String?) {
        if (value == null) {
            db.delete("meta", "k = ?", arrayOf(key))
        } else {
            db.execSQL("INSERT OR REPLACE INTO meta (k, v) VALUES (?, ?)", arrayOf(key, value))
        }
    }

    internal fun close() {
        upsertStmt?.close()
        deleteStmt?.close()
    }

    private companion object {
        /** 游标窗口默认 2MB；单批取值留一半余量。 */
        const val VALUE_BATCH_BYTES = 1L shl 20

        /** SQLite 单条语句绑定参数上限 999，留出命名空间那一个。 */
        const val VALUE_BATCH_MAX_KEYS = 500
    }
}
