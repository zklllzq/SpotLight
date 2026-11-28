package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** 迁移旗标仍在此；两个 link 集合的旧键仅作一次性导入源。 */
private val Context.vectorizedLinksDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "vectorized_links",
)

/** 旧版独立 enhanced_links 文件，仅作一次性导入源。 */
private val Context.enhancedLinksDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "enhanced_links",
)

/**
 * 存储已向量化的资讯 link 集合及已增强预向量化的 link 集合；与文章绑定。
 * 两个集合在 [ListSqlStore] 中各占一个命名空间、一行一条：增删只动涉及的行，
 * 常驻订阅 [vectorizedLinksFlow] 不再随 enhanced 集合增长而变重。
 * 用于卡片展示「向量化」标签、增强调度去重及配置导入导出。
 */
class VectorizedLinksDataStore(private val context: Context, private val db: ListSqlStore) {

    companion object {
        private val VECTORIZED_LINKS = stringSetPreferencesKey("vectorized_links")
        private val ENHANCED_LINKS = stringSetPreferencesKey("enhanced_links")
        private val MIGRATION_FROM_STORE_DONE = booleanPreferencesKey("vectorized_links_migration_from_store_done")
        private const val NS_VECTORIZED = "vectorized_links"
        private const val NS_ENHANCED = "enhanced_links"
    }

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = NS_VECTORIZED,
        touched = listOf(NS_VECTORIZED, NS_ENHANCED),
        readLegacy = {
            val vectorizedPrefs = context.vectorizedLinksDataStore.data.first()
            val vectorized = vectorizedPrefs[VECTORIZED_LINKS].orEmpty()
            val enhanced = vectorizedPrefs[ENHANCED_LINKS].orEmpty() +
                context.enhancedLinksDataStore.data.first()[ENHANCED_LINKS].orEmpty()
            if (vectorized.isEmpty() && enhanced.isEmpty()) null else ({
                vectorized.forEach { upsert(NS_VECTORIZED, it) }
                enhanced.forEach { upsert(NS_ENHANCED, it) }
            })
        },
        clearLegacy = {
            val vectorizedPrefs = context.vectorizedLinksDataStore.data.first()
            if (vectorizedPrefs[VECTORIZED_LINKS] != null || vectorizedPrefs[ENHANCED_LINKS] != null) {
                context.vectorizedLinksDataStore.edit {
                    it.remove(VECTORIZED_LINKS)
                    it.remove(ENHANCED_LINKS)
                }
            }
            if (context.enhancedLinksDataStore.data.first().asMap().isNotEmpty()) {
                context.enhancedLinksDataStore.edit { it.clear() }
            }
        },
    )

    suspend fun addVectorized(links: Set<String>) {
        val valid = links.filter { it.isNotBlank() }
        if (valid.isEmpty()) return
        legacy.ensure()
        db.edit(listOf(NS_VECTORIZED)) { tx -> valid.forEach { tx.upsert(NS_VECTORIZED, it) } }
    }

    suspend fun removeVectorized(links: Set<String>) {
        if (links.isEmpty()) return
        legacy.ensure()
        db.edit(listOf(NS_VECTORIZED, NS_ENHANCED)) { tx ->
            tx.deleteAll(NS_VECTORIZED, links)
            tx.deleteAll(NS_ENHANCED, links)
        }
    }

    val vectorizedLinksFlow: Flow<Set<String>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(NS_VECTORIZED)) { it.keys(NS_VECTORIZED) })
    }

    suspend fun getVectorizedLinks(): Set<String> {
        legacy.ensure()
        return db.query { it.keys(NS_VECTORIZED) }
    }

    /** 已做过「增强预向量化」的 link 集合，用于启动后不再重复增强。 */
    suspend fun getEnhancedLinks(): Set<String> {
        legacy.ensure()
        return db.query { it.keys(NS_ENHANCED) }
    }

    suspend fun addEnhancedLinks(links: Set<String>) {
        val valid = links.filter { it.isNotBlank() }
        if (valid.isEmpty()) return
        legacy.ensure()
        db.edit(listOf(NS_ENHANCED)) { tx -> valid.forEach { tx.upsert(NS_ENHANCED, it) } }
    }

    /** 从已增强集合中移除指定 link（收藏摘要生成成功后调用，使文章可用新摘要+标签重新增强向量）。 */
    suspend fun removeEnhancedLinks(links: Set<String>) {
        if (links.isEmpty()) return
        legacy.ensure()
        db.edit(listOf(NS_ENHANCED)) { it.deleteAll(NS_ENHANCED, links) }
    }

    /** 一次性写入完整已增强集合（循环结束前收尾同步）。 */
    suspend fun setEnhancedLinks(links: Set<String>) {
        val valid = links.filter { it.isNotBlank() }.toSet()
        legacy.ensure()
        db.edit(listOf(NS_ENHANCED)) { tx ->
            val existing = tx.keys(NS_ENHANCED)
            tx.deleteAll(NS_ENHANCED, existing - valid)
            (valid - existing).forEach { tx.upsert(NS_ENHANCED, it) }
        }
    }

    /** 清空向量化与增强预向量化数据；与 [com.xmankevin.lightspot.data.llm.prevec.VectorStore.clear] 配合使用。 */
    suspend fun clearAll() {
        legacy.ensure()
        db.edit(listOf(NS_VECTORIZED, NS_ENHANCED)) { tx ->
            tx.clear(NS_VECTORIZED)
            tx.clear(NS_ENHANCED)
        }
    }

    /** 是否已完成从 VectorStore 的迁移（升级用户首次启动时执行一次） */
    suspend fun isMigrationFromStoreDone(): Boolean =
        context.vectorizedLinksDataStore.data.map { it[MIGRATION_FROM_STORE_DONE] ?: false }.first()

    suspend fun setMigrationFromStoreDone(done: Boolean = true) {
        context.vectorizedLinksDataStore.edit { prefs ->
            prefs[MIGRATION_FROM_STORE_DONE] = done
        }
    }
}
