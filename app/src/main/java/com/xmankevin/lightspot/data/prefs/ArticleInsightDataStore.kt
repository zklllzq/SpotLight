package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 单篇 AI 速览：条目落文件分片（`article_insight_shards/`），DataStore 只保留调度标志。
 *
 * 全进程一份内存快照：分片只在首次加载 / 迁移 / 测试覆写后于 [ioDispatcher] 读一次；
 * 写入在快照上增量改这一条，不再全量重读。[allEntriesFlow] / [observe] 的所有订阅方共用该快照。
 */
private val Context.articleInsightDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "article_insight",
)

class ArticleInsightDataStore(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val json = JsonPreferenceStore.sharedJson
    private val mapType = JsonPreferenceStore.serializerOf<Map<String, ArticleInsight>>()
    private val KEY = stringPreferencesKey("article_insight_map")
    private val KEY_RESCHEDULE_BATCH = booleanPreferencesKey("ai_insight_batch_reschedule_pending")
    private val KEY_BATCH_RUN_PENDING = booleanPreferencesKey("ai_insight_batch_run_pending")

    private val shards = KeyedJsonShardStore<ArticleInsight>(
        baseDir = File(File(context.filesDir, "app_ai_data"), "article_insight_shards"),
        json = json,
        valueSerializer = ArticleInsight.serializer(),
    )

    /** 只保护「首次读分片 → 填快照」。快照已在内存时订阅方不拿它。 */
    private val snapshotMutex = Mutex()
    /** 改分片的操作互斥。两把锁都要时先拿这把，再拿 [snapshotMutex]。 */
    private val writeMutex = Mutex()
    @Volatile
    private var snapshotCache: Map<String, ArticleInsight>? = null
    private val revision = MutableStateFlow(0L)

    private suspend fun invalidateSnapshot() {
        writeMutex.withLock { snapshotMutex.withLock { snapshotCache = null } }
        revision.update { it + 1L }
    }

    /**
     * 在已加载的快照上执行 [write]。分片写入在 [ioDispatcher] 上完成，写盘期间不占着订阅方要拿的锁。
     * 写完再换内存快照并通知订阅方。
     */
    private suspend fun updateSnapshot(
        write: (Map<String, ArticleInsight>) -> Map<String, ArticleInsight>,
    ) {
        writeMutex.withLock {
            val current = snapshotOrLoad()
            val next = withContext(ioDispatcher) { write(current) }
            snapshotCache = next
        }
        revision.update { it + 1L }
    }

    suspend fun migrateWholeMapToShardsIfNeeded() {
        val migrated = writeMutex.withLock {
            snapshotMutex.withLock { migrateWholeMapToShardsIfNeededUnlocked() }
        }
        if (migrated) invalidateSnapshot()
    }

    suspend fun needsWholeMapShardMigration(): Boolean {
        val raw = context.articleInsightDataStore.data.first()[KEY]
        return !raw.isNullOrBlank() && raw != "{}"
    }

    private suspend fun snapshotOrLoad(): Map<String, ArticleInsight> {
        snapshotCache?.let { return it }
        return snapshotMutex.withLock { loadUnlocked() }
    }

    private suspend fun loadUnlocked(): Map<String, ArticleInsight> {
        snapshotCache?.let { return it }
        migrateWholeMapToShardsIfNeededUnlocked()
        val parsed = withContext(ioDispatcher) { shards.getAll() }
        snapshotCache = parsed
        return parsed
    }

    /**
     * 整表键 → 分片；返回是否发生了迁移。
     * 整表 JSON 不可读时先隔离到 `corrupt/` 再删旧键（禁止静默丢弃，也不能让 requiresWork 永挂）。
     */
    private suspend fun migrateWholeMapToShardsIfNeededUnlocked(): Boolean {
        val prefs = context.articleInsightDataStore.data.first()
        val raw = prefs[KEY] ?: return false
        if (raw.isBlank() || raw == "{}") {
            context.articleInsightDataStore.edit { it.remove(KEY) }
            return false
        }
        withContext(ioDispatcher) {
            val parsed = runCatching {
                json.decodeFromString(mapType, raw)
            }.getOrNull()
            if (parsed == null) {
                shards.quarantineRaw("article_insight_map", raw)
            } else if (parsed.isNotEmpty()) {
                shards.syncTo(parsed)
            }
        }
        context.articleInsightDataStore.edit { it.remove(KEY) }
        return true
    }

    internal fun corruptFilesForTest(): List<File> = shards.corruptFilesForTest()

    internal suspend fun overwriteRawMapJsonForTest(json: String) {
        withContext(ioDispatcher) { shards.clear() }
        context.articleInsightDataStore.edit { it[KEY] = json }
        invalidateSnapshot()
    }

    val rescheduleBatchPendingFlow: Flow<Boolean> = context.articleInsightDataStore.data
        .map { prefs -> prefs[KEY_RESCHEDULE_BATCH] == true }
        .distinctUntilChanged()

    val batchRunPendingFlow: Flow<Boolean> = context.articleInsightDataStore.data
        .map { prefs -> prefs[KEY_BATCH_RUN_PENDING] == true }
        .distinctUntilChanged()

    val allEntriesFlow: Flow<Map<String, ArticleInsight>> =
        revision.map { snapshotOrLoad() }.flowOn(ioDispatcher)

    /** 单条订阅：只在这一条变化时下发（其它条目写入不打扰本订阅方）。 */
    fun observe(link: String): Flow<ArticleInsight?> =
        allEntriesFlow.map { it[link] }.distinctUntilChanged().flowOn(ioDispatcher)

    suspend fun getAll(): Map<String, ArticleInsight> = snapshotOrLoad()

    suspend fun get(link: String): ArticleInsight? = snapshotOrLoad()[link]

    suspend fun getBatch(links: Collection<String>): Map<String, ArticleInsight> {
        if (links.isEmpty()) return emptyMap()
        val snap = snapshotOrLoad()
        val out = LinkedHashMap<String, ArticleInsight>()
        for (l in links) {
            snap[l]?.let { out[l] = it }
        }
        return out
    }

    suspend fun upsert(entry: ArticleInsight) = updateSnapshot { current ->
        shards.put(entry.link, entry)
        current + (entry.link to entry)
    }

    suspend fun remove(link: String) = updateSnapshot { current ->
        shards.remove(link)
        current - link
    }

    suspend fun clearAll() {
        // 首次加载可能正读着分片：一起锁住，免得它读完把清掉的速览写回快照。
        writeMutex.withLock {
            snapshotMutex.withLock {
                withContext(ioDispatcher) { shards.clear() }
                snapshotCache = emptyMap()
            }
        }
        context.articleInsightDataStore.edit { prefs ->
            prefs.remove(KEY)
            prefs[KEY_RESCHEDULE_BATCH] = true
            prefs[KEY_BATCH_RUN_PENDING] = false
        }
        revision.update { it + 1L }
    }

    suspend fun consumeRescheduleBatchPendingIfTrue(): Boolean {
        var out = false
        context.articleInsightDataStore.edit { prefs ->
            if (prefs[KEY_RESCHEDULE_BATCH] == true) {
                prefs[KEY_RESCHEDULE_BATCH] = false
                out = true
            }
        }
        return out
    }

    suspend fun markRescheduleBatchPending() {
        context.articleInsightDataStore.edit { prefs ->
            prefs[KEY_RESCHEDULE_BATCH] = true
        }
    }

    suspend fun markAiInsightBatchRunPending() {
        context.articleInsightDataStore.edit { prefs ->
            prefs[KEY_BATCH_RUN_PENDING] = true
        }
    }

    suspend fun clearAiInsightBatchRunPending() {
        context.articleInsightDataStore.edit { prefs ->
            prefs[KEY_BATCH_RUN_PENDING] = false
        }
    }

    suspend fun isAiInsightBatchRunPending(): Boolean =
        context.articleInsightDataStore.data.first()[KEY_BATCH_RUN_PENDING] == true

    suspend fun pruneOldEntries(favoriteLinks: Set<String>, maxAgeDays: Int = 7) {
        val cutoff = System.currentTimeMillis() - maxAgeDays * 24L * 60L * 60L * 1000
        updateSnapshot { current ->
            val kept = current.filter { (link, entry) ->
                link in favoriteLinks || entry.meta.generatedAt <= 0L || entry.meta.generatedAt >= cutoff
            }
            shards.syncTo(kept)
            kept
        }
    }

    suspend fun mergeImported(imported: Map<String, ArticleInsight>) {
        if (imported.isEmpty()) return
        updateSnapshot { snapshot ->
            val merged = snapshot.toMutableMap()
            for ((key, value) in imported) {
                val link = key.trim().ifBlank { value.link.trim() }
                if (link.isBlank()) continue
                merged[link] = if (value.link.isBlank()) value.copy(link = link) else value
            }
            shards.syncTo(merged)
            merged
        }
    }
}
