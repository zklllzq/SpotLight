package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** 旧版整集合键，仅作一次性导入源。 */
private val Context.favoritesDataStore: DataStore<Preferences> by preferencesDataStore(name = "favorites")

/** 收藏 link 集合：[ListSqlStore] 命名空间 [NS] 一行一条（ts = 收藏时间）。 */
class FavoritesDataStore(private val context: Context, private val db: ListSqlStore) {

    companion object {
        private val FAVORITE_LINKS = stringSetPreferencesKey("favorite_links")
        private const val NS = "favorites"
    }

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = NS,
        touched = listOf(NS),
        readLegacy = {
            val links = context.favoritesDataStore.data.first()[FAVORITE_LINKS].orEmpty()
            if (links.isEmpty()) null else {
                { links.forEach { upsert(NS, it) } }
            }
        },
        clearLegacy = {
            if (context.favoritesDataStore.data.first()[FAVORITE_LINKS] != null) {
                context.favoritesDataStore.edit { it.remove(FAVORITE_LINKS) }
            }
        },
    )

    val favoriteLinks: Flow<Set<String>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(NS)) { it.keys(NS) })
    }

    suspend fun getFavoriteLinks(): Set<String> {
        legacy.ensure()
        return db.query { it.keys(NS) }
    }

    suspend fun addFavorite(link: String) {
        legacy.ensure()
        db.edit(listOf(NS)) { tx ->
            if (!tx.contains(NS, link)) tx.upsert(NS, link, ts = System.currentTimeMillis())
        }
    }

    suspend fun removeFavorite(link: String) {
        legacy.ensure()
        db.edit(listOf(NS)) { it.delete(NS, link) }
    }

    suspend fun setFavoriteLinks(links: Set<String>) {
        legacy.ensure()
        db.edit(listOf(NS)) { tx ->
            val existing = tx.keys(NS)
            tx.deleteAll(NS, existing - links)
            val now = System.currentTimeMillis()
            (links - existing).forEach { tx.upsert(NS, it, ts = now) }
        }
    }

    suspend fun isFavorite(link: String): Boolean {
        legacy.ensure()
        return db.query { it.contains(NS, link) }
    }
}
