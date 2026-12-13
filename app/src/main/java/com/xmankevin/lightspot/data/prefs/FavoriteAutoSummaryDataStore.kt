package com.xmankevin.lightspot.data.prefs

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.data.llm.orchestration.ProcessHooksGraph
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** 静默摘要失败类型，用于重试策略 */
const val FAV_AUTO_FAIL_NONE = "NONE"
const val FAV_AUTO_FAIL_QUOTA = "QUOTA"
const val FAV_AUTO_FAIL_TIMEOUT = "TIMEOUT"
const val FAV_AUTO_FAIL_OTHER = "OTHER"
const val FAV_AUTO_FAIL_EMPTY_OUTPUT = "FAV_AUTO_FAIL_EMPTY_OUTPUT"

@Serializable
data class FavoriteAutoSummaryEntry(
    val oneLineSummary: String,
    val tags: List<String>,
    val generatedAt: Long,
    val lastFailureType: String = FAV_AUTO_FAIL_NONE,
    /** 旧缓存可能只用了 RSS 速览；只有实际读过 PDF 正文的摘要才能直接命中 PDF 收藏。 */
    val fromPdf: Boolean = false,
) {
    /**
     * 收藏一句话+标签真正成功才算增强素材。
     * 失败占位（空摘要 + FAV_AUTO_FAIL_*）不得当成「有摘要」去开增强预向量化。
     */
    fun hasSuccessfulEnhancePayload(): Boolean =
        lastFailureType == FAV_AUTO_FAIL_NONE &&
            (oneLineSummary.isNotBlank() || tags.any { it.isNotBlank() })
}

/** 旧版整表 JSON 键仅作一次性导入源；1.0.7 补全标记仍留在此文件。 */
private val Context.favAutoSummaryDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "fav_auto_summary",
)
private const val KEY_SUMMARIES = "summaries"
private const val KEY_MIGRATION_DONE = "migration_1_0_7_done"

/**
 * 收藏一句话摘要 + 标签：[ListSqlStore] 命名空间一行一条（键 = 文章 link，ts = 生成时间）。
 * 整表读取高频，按命名空间修订号缓存解码结果；任一写入提交后修订号递增，下次读取重查。
 */
class FavoriteAutoSummaryDataStore(private val context: Context, private val db: ListSqlStore) {

    private val rows = ListRowJsonEngine("fav_auto_summary", FavoriteAutoSummaryEntry.serializer())

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = rows.ns,
        touched = listOf(rows.ns),
        readLegacy = {
            val raw = context.favAutoSummaryDataStore.data.first()[stringPreferencesKey(KEY_SUMMARIES)]
            val map = raw?.let(::parseLegacy).orEmpty()
            if (map.isEmpty()) null else ({
                map.entries.forEachIndexed { index, (link, entry) ->
                    rows.put(this, link, entry, ts = entry.generatedAt, ord = index.toLong())
                }
            })
        },
        clearLegacy = {
            val key = stringPreferencesKey(KEY_SUMMARIES)
            if (context.favAutoSummaryDataStore.data.first()[key] != null) {
                context.favAutoSummaryDataStore.edit { it.remove(key) }
            }
        },
    )

    @Volatile
    private var cached: Pair<Long, Map<String, FavoriteAutoSummaryEntry>>? = null

    val allEntriesFlow: Flow<Map<String, FavoriteAutoSummaryEntry>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(rows.ns)) { rows.readMap(it) })
    }

    suspend fun get(link: String): FavoriteAutoSummaryEntry? {
        legacy.ensure()
        cached?.takeIf { it.first == db.revision(rows.ns).value }?.let { return it.second[link] }
        return db.query { rows.get(it, link) }
    }

    suspend fun getAll(): Map<String, FavoriteAutoSummaryEntry> {
        legacy.ensure()
        val revision = db.revision(rows.ns).value
        cached?.takeIf { it.first == revision }?.let { return it.second }
        val entries = db.query { rows.readMap(it) }
        cached = revision to entries
        return entries
    }

    suspend fun set(link: String, entry: FavoriteAutoSummaryEntry) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { rows.putKeepingOrder(it, link, entry, ts = entry.generatedAt) }
        ProcessHooksGraph.runtime?.requestArticleDetailSnapshotRebuild(link)
    }

    suspend fun remove(link: String) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { it.delete(rows.ns, link) }
    }

    suspend fun setAll(summaries: Map<String, FavoriteAutoSummaryEntry>) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { tx ->
            rows.replaceOrdered(tx, summaries.entries.map { it.key to it.value }, tsOf = { it.generatedAt })
        }
    }

    suspend fun isMigrationDone(): Boolean =
        context.favAutoSummaryDataStore.data.map { it[stringPreferencesKey(KEY_MIGRATION_DONE)] ?: "0" }.first() == "1"

    suspend fun setMigrationDone() {
        context.favAutoSummaryDataStore.edit { prefs ->
            prefs[stringPreferencesKey(KEY_MIGRATION_DONE)] = "1"
        }
    }

    /**
     * 与「7 天前缓存自动清理」一致：仅删除「当前不在收藏列表」且「生成时间早于 maxAgeDays 天」的条目。
     * 仍在收藏中的条目保留；已取消收藏但未超过 maxAgeDays 天的也保留（重新收藏时可复用），超过后由本方法清理。
     *
     * @param isFavoriteListReady 收藏列表是否已完全加载。为 false 时跳过清理，防止异步竞态导致误删。
     */
    suspend fun pruneEntriesNotInFavoritesOlderThan(
        favoriteLinks: Set<String>,
        maxAgeDays: Int = 7,
        isFavoriteListReady: Boolean = false,
    ) {
        if (!isFavoriteListReady) {
            Log.d(TAG, "pruneEntries: skipped – favorite list not ready yet")
            return
        }
        legacy.ensure()
        val cutoff = System.currentTimeMillis() - maxAgeDays * 24L * 60 * 60 * 1000
        db.edit(listOf(rows.ns)) { tx ->
            val doomed = tx.rows(rows.ns).filter { it.key !in favoriteLinks && it.ts < cutoff }.map { it.key }
            tx.deleteAll(rows.ns, doomed)
        }
    }

    /** 旧整表 JSON 逐条解析，跳过损坏条目而不是整表丢弃。 */
    private fun parseLegacy(json: String): Map<String, FavoriteAutoSummaryEntry> {
        val result = LinkedHashMap<String, FavoriteAutoSummaryEntry>()
        try {
            val rawMap = JsonPreferenceStore.sharedJson.parseToJsonElement(json) as? JsonObject
            rawMap?.forEach { (key, element) ->
                try {
                    result[key] = JsonPreferenceStore.sharedJson.decodeFromJsonElement(FavoriteAutoSummaryEntry.serializer(), element)
                } catch (e: Exception) {
                    Log.w(TAG, "parseLegacy: skipping malformed entry key=$key", e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "parseLegacy: raw map parse failed", e)
        }
        return result
    }

    companion object {
        private const val TAG = "FavAutoSummaryDS"
    }
}
