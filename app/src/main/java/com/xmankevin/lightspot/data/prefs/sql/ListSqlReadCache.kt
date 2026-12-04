package com.xmankevin.lightspot.data.prefs.sql

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * [namespaces] 上的一种整表读法，按修订号缓存结果：同一修订号下多路订阅 / 查询只回库一次。
 * 冷启动时同一张表常有多个页面同时订阅，各自 [ListSqlStore.observe] 会把整表读好几遍。
 *
 * 修订号在读之前取：读期间若有写入，结果只登记在旧修订号下，下一次读会因修订号变化重读。
 */
internal class ListSqlReadCache<T>(
    private val db: ListSqlStore,
    private val namespaces: List<String>,
    private val block: (ListSqlTransactionStore) -> T,
) {
    @Volatile
    private var cached: Pair<List<Long>, T>? = null

    private val lock = Mutex()

    private fun revisions(): List<Long> = namespaces.map { db.revision(it).value }

    suspend fun get(): T {
        cached?.takeIf { it.first == revisions() }?.let { return it.second }
        return lock.withLock {
            val revision = revisions()
            cached?.takeIf { it.first == revision }?.second
                ?: db.query(block).also { cached = revision to it }
        }
    }

    /** 任一写入提交后重新下发；同一修订号的多路订阅共用一次查询。 */
    fun observe(): Flow<T> = db.revisionTrigger(namespaces).map { get() }.distinctUntilChanged()
}
