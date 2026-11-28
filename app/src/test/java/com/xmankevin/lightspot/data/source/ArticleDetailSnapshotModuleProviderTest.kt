package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.prefs.NativeArticleDataStore
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotModuleProvider
@RunWith(RobolectricTestRunner::class)
class ArticleDetailSnapshotModuleProviderTest {

    @Test
    fun `provider wires repository with same rebuild deps instance`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val module = ArticleDetailSnapshotModuleProvider.create(
            context = ctx,
            json = LightSpotJsonEngine.shared,
            appScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            feedCacheStore = FeedCacheDataStore(ctx, ListSqlStore(ctx)),
            showOriginalDataStore = ShowOriginalDataStore(ctx, ListSqlStore(ctx)),
            favoritesDataStore = FavoritesDataStore(ctx, ListSqlStore(ctx)),
            favoriteAutoSummaryDataStore = FavoriteAutoSummaryDataStore(ctx, ListSqlStore(ctx)),
            podcastDataStore = PodcastDataStore(ctx, ListSqlStore(ctx)),
            nativeArticleDataStore = NativeArticleDataStore(ctx),
            uiPerformanceProtected = { false },
        )

        val depsField = module.repository.javaClass.getDeclaredField("deps").apply { isAccessible = true }
        val repoDeps = depsField.get(module.repository)
        assertSame(module.rebuildDeps, repoDeps)
    }
}
