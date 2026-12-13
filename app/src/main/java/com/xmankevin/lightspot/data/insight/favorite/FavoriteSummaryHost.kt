package com.xmankevin.lightspot.data.insight.favorite
import com.xmankevin.lightspot.data.article.ArticleSessionStateWriter
import com.xmankevin.lightspot.data.article.pdf.PdfFavoriteContent
import com.xmankevin.lightspot.data.llm.AiCapabilityRunners
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope

/** 收藏一句话+标签流水线对首页的回调面；实现在 ui/screens，禁止 Coordinator 再订 HomeViewModel。 */
internal interface FavoriteSummaryHost {
    val appScope: CoroutineScope
    val scope: CoroutineScope
    val exceptionHandler: CoroutineExceptionHandler
    val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore
    val favoritesDataStore: FavoritesDataStore
    val topicClassificationDataStore: TopicClassificationDataStore
    val articleInsightDataStore: ArticleInsightDataStore
    val deepSeekDataStore: DeepSeekDataStore
    val llmTaskRouter: LlmTaskRouter
    val onDeviceTaskQueue: OnDeviceTaskQueue
    val aiRunners: AiCapabilityRunners
    val feedRepo: FeedRepository
    val inferenceTaskCoordinator: InferenceTaskCoordinator
    val articleSessionState: ArticleSessionStateWriter
    val silentAutoSummaryLastTriggerMs: MutableMap<String, Long>
    val emptyOutputCounts: MutableMap<String, Int>
    val silentAutoSummaryRetryCooldownMs: Long
    fun markFavoriteGenerating(link: String, generating: Boolean)
    fun applyFavoriteGeneratingUi(
        skipReason: String? = null,
        toast: String? = null,
        favoriteToast: String? = null,
        favoriteLinks: Set<String>? = null,
    )
    fun favoriteLinks(): Set<String>
    fun feedItems(): List<FeedItem>
    /** 只看链接和本地原件判断是否 PDF，不下载、不识别。 */
    suspend fun isPdfFavorite(link: String): Boolean
    /** 仅非 PDF 返回 null；文件读取和提取在 IO 上执行。[localOnly] 为真时不下载，未缓存按读不到返回。 */
    suspend fun pdfFavoriteContent(link: String, localOnly: Boolean = false): PdfFavoriteContent?
    fun setAggregatedFavoriteTags(tags: List<String>)
    suspend fun refreshTopicTagSelectionCache()
    suspend fun runIncrementalTopicClassificationSuspending(tags: List<String>)
    fun triggerPreVectorizationAfterFavoriteSummary(links: Set<String>)
    /** 收藏摘要已经落地，且用户没有在过程中取消收藏。 */
    fun onFavoriteKept(link: String) {}
}
