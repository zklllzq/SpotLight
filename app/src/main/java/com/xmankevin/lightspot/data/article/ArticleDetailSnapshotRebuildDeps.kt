package com.xmankevin.lightspot.data.article
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.prefs.NativeArticleDataStore
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.ShowOriginalDataStore
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry

/**
 * [ArticleDetailSnapshotRepository] 重建快照所需的外部数据与门控，便于单测替身与分层。
 */
interface ArticleDetailSnapshotRebuildDeps {
    fun isUiPerformanceProtected(): Boolean

    suspend fun getArticleBlockCache(link: String): ArticleBlockCacheEntry?

    suspend fun getCachedFeedItems(): List<FeedItem>

    /** 按 link 单条回查 FeedItem（避免重建快照时整包解析 feed_items，B4）。 */
    suspend fun getFeedItemForLink(link: String): FeedItem?

    suspend fun getTranslationCache(link: String): TranslationCacheEntry?

    suspend fun getShowOriginal(link: String): Boolean?

    suspend fun getFavoriteLinks(): Set<String>

    suspend fun getFavoriteAutoSummary(link: String): FavoriteAutoSummaryEntry?

    suspend fun getPodcastByArticleLink(link: String): PodcastEntry?

    suspend fun isNativeArticleEnabled(): Boolean
}

/**
 * 生产默认：读 Feed 缓存与各 DataStore，门控由调用方注入（通常为 uiPerformanceProtected）。
 */
class DefaultArticleDetailSnapshotRebuildDeps(
    private val feedCacheStore: FeedCacheDataStore,
    private val showOriginalDataStore: ShowOriginalDataStore,
    private val favoritesDataStore: FavoritesDataStore,
    private val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    private val podcastDataStore: PodcastDataStore,
    private val nativeArticleDataStore: NativeArticleDataStore,
    private val uiPerformanceProtected: () -> Boolean,
) : ArticleDetailSnapshotRebuildDeps {

    override fun isUiPerformanceProtected(): Boolean = uiPerformanceProtected()

    override suspend fun getArticleBlockCache(link: String): ArticleBlockCacheEntry? =
        feedCacheStore.getArticleBlockCache(link)

    override suspend fun getCachedFeedItems(): List<FeedItem> =
        feedCacheStore.getCachedItems()

    override suspend fun getFeedItemForLink(link: String): FeedItem? =
        feedCacheStore.getFeedItemForLink(link)

    override suspend fun getTranslationCache(link: String): TranslationCacheEntry? =
        feedCacheStore.getTranslationCache(link)

    override suspend fun getShowOriginal(link: String): Boolean? =
        showOriginalDataStore.getShowOriginal(link)

    override suspend fun getFavoriteLinks(): Set<String> =
        favoritesDataStore.getFavoriteLinks()

    override suspend fun getFavoriteAutoSummary(link: String): FavoriteAutoSummaryEntry? =
        favoriteAutoSummaryDataStore.get(link)

    override suspend fun getPodcastByArticleLink(link: String): PodcastEntry? =
        podcastDataStore.getByArticleLink(link)

    override suspend fun isNativeArticleEnabled(): Boolean =
        nativeArticleDataStore.isNativeArticleEnabled()
}
