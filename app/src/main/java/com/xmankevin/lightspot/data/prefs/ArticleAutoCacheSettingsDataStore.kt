package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.articleAutoCacheDataStore: DataStore<Preferences> by preferencesDataStore(name = "article_auto_cache")

/**
 * 资讯正文自动缓存：三档（关 / 仅 WLAN / 始终含蜂窝）。
 * 兼容旧版 boolean [LEGACY_AUTO_CACHE_ARTICLE_CONTENT]：曾为 true 则视为 [ArticleAutoCacheMode.WLAN_ONLY]。
 */
class ArticleAutoCacheSettingsDataStore(private val context: Context) {

    companion object {
        private val ARTICLE_AUTO_CACHE_MODE = stringPreferencesKey("article_auto_cache_mode")
        private val LEGACY_AUTO_CACHE_ARTICLE_CONTENT = booleanPreferencesKey("auto_cache_article_content")
    }

    val articleAutoCacheMode: Flow<ArticleAutoCacheMode> =
        context.articleAutoCacheDataStore.data.map { prefs ->
            val raw = prefs[ARTICLE_AUTO_CACHE_MODE]
            if (raw != null) {
                ArticleAutoCacheMode.fromStorage(raw)
            } else if (prefs[LEGACY_AUTO_CACHE_ARTICLE_CONTENT] == true) {
                ArticleAutoCacheMode.WLAN_ONLY
            } else {
                ArticleAutoCacheMode.OFF
            }
        }

    suspend fun setArticleAutoCacheMode(mode: ArticleAutoCacheMode) {
        context.articleAutoCacheDataStore.edit { prefs ->
            prefs[ARTICLE_AUTO_CACHE_MODE] = mode.name
            prefs.remove(LEGACY_AUTO_CACHE_ARTICLE_CONTENT)
        }
    }
}
