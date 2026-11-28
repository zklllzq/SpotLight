package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.prefs.sql.SqlRow
import com.xmankevin.lightspot.data.prefs.sql.ListSqlTransactionStore
import com.xmankevin.lightspot.data.source.FeedSource
import com.xmankevin.lightspot.data.source.FeedSources
import com.xmankevin.lightspot.util.source.SourceLogoCache
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** 旧版「url\u0001name\u0001…」单串键，仅作一次性导入源。 */
private val Context.rssSourceDataStore: DataStore<Preferences> by preferencesDataStore(name = "rss_sources")

/**
 * RSS 订阅源列表：[ListSqlStore] 命名空间 [NS] 按下标一行（值 = url\u0001name）。
 * 「从未配置」与「用户清空」须区分：前者回落 [FeedSources.FIXED_SOURCES]，以 meta [CONFIGURED_META] 标记后者。
 */
class RssSourceDataStore(private val context: Context, private val db: ListSqlStore) {

    companion object {
        private val SOURCES_JSON = stringPreferencesKey("sources")
        private const val SEP = "\u0001"
        private const val NS = "rss_sources"
        private const val CONFIGURED_META = "rss_sources_configured"

        internal fun parseLegacySources(json: String): List<FeedSource> =
            json.split(SEP).chunked(2).mapNotNull { parts ->
                if (parts.size == 2) FeedSource(parts[0].trim(), parts[1].trim()) else null
            }.filter { it.url.isNotBlank() }
    }

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = NS,
        touched = listOf(NS),
        readLegacy = {
            val raw = context.rssSourceDataStore.data.first()[SOURCES_JSON]
            if (raw == null) null else ({ writeSources(this, if (raw.isEmpty()) emptyList() else parseLegacySources(raw)) })
        },
        clearLegacy = {
            if (context.rssSourceDataStore.data.first()[SOURCES_JSON] != null) {
                context.rssSourceDataStore.edit { it.remove(SOURCES_JSON) }
            }
        },
    )

    private fun readSources(tx: ListSqlTransactionStore): List<FeedSource> {
        if (tx.meta(CONFIGURED_META) == null) return FeedSources.FIXED_SOURCES
        return tx.rows(NS).mapNotNull { row ->
            val parts = row.value?.split(SEP, limit = 2) ?: return@mapNotNull null
            if (parts.size == 2) FeedSource(parts[0].trim(), parts[1].trim()) else null
        }.filter { it.url.isNotBlank() }
    }

    private fun writeSources(tx: ListSqlTransactionStore, sources: List<FeedSource>) {
        tx.replaceAll(
            NS,
            sources.mapIndexed { index, source ->
                SqlRow(index.toString().padStart(6, '0'), index.toLong(), 0L, "${source.url}$SEP${source.name}")
            },
        )
        tx.setMeta(CONFIGURED_META, "1")
    }

    val sources: Flow<List<FeedSource>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(NS)) { readSources(it) })
    }

    suspend fun getSources(): List<FeedSource> {
        legacy.ensure()
        return db.query { readSources(it) }
    }

    suspend fun setSources(sources: List<FeedSource>) {
        legacy.ensure()
        db.edit(listOf(NS)) { writeSources(it, sources) }
    }

    suspend fun addSource(url: String, name: String) {
        setSources(getSources() + FeedSource(url, name))
    }

    suspend fun updateSource(index: Int, url: String, name: String) {
        val current = getSources().toMutableList()
        if (index in current.indices) {
            val oldUrl = current[index].url
            current[index] = FeedSource(url, name)
            setSources(current)
            if (oldUrl != url) SourceLogoCache.removeCacheForRssUrl(context, oldUrl)
        }
    }

    suspend fun removeSource(index: Int) {
        val current = getSources().toMutableList()
        if (index in current.indices) {
            val removedUrl = current[index].url
            current.removeAt(index)
            setSources(current)
            SourceLogoCache.removeCacheForRssUrl(context, removedUrl)
        }
    }

    suspend fun clearAll() {
        SourceLogoCache.clearAllRssLogoCache(context)
        setSources(emptyList())
    }
}
