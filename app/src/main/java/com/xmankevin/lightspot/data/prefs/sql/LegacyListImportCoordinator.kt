package com.xmankevin.lightspot.data.prefs.sql

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 旧存储（DataStore 整表键 / 分片文件）→ [ListSqlStore] 的一次性导入，首次读写前惰性执行。
 *
 * 写入新表与完成标记同一事务提交；旧数据在提交后才清理，中途崩溃下次重来不丢数据。
 * 标记已在库中时只做 [clearLegacy]（幂等，实现方须先判断旧数据是否还在再写）。
 */
internal class LegacyListImportCoordinator(
    private val db: ListSqlStore,
    id: String,
    private val touched: Collection<String>,
    private val readLegacy: suspend () -> (ListSqlTransactionStore.() -> Unit)?,
    private val clearLegacy: suspend () -> Unit,
) {
    private val flag = "imported:$id"
    private val mutex = Mutex()

    @Volatile
    private var done = false

    suspend fun ensure() {
        if (done) return
        mutex.withLock {
            if (done) return
            if (db.query { it.meta(flag) } == null) {
                val writer = readLegacy()
                db.edit(touched) { tx ->
                    writer?.invoke(tx)
                    tx.setMeta(flag, System.currentTimeMillis().toString())
                }
            }
            clearLegacy()
            done = true
        }
    }
}
