package com.xmankevin.lightspot.data.insight.favorite

import com.xmankevin.lightspot.data.insight.follow.FollowAttentionRank
import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.insight.topic.TopicTagSelectionRepository
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler
import com.xmankevin.lightspot.data.llm.orchestration.InterruptedTaskIdentity
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.InterruptedTaskDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.data.prefs.disabledActionToast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 资讯收藏变更的唯一写路径（DataStore + 摘要任务取消 + 主题同步 + AI 画像触发）。
 * UI toast / 静默摘要入队 / Session 清摘要由 hooks 注入；禁止 Screen/VM 再直写 [FavoritesDataStore]。
 */
class FavoriteMutationService(
    private val appScope: CoroutineScope,
    private val favoritesDataStore: FavoritesDataStore,
    private val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    private val topicClassificationDataStore: TopicClassificationDataStore,
    private val interruptedTaskDataStore: InterruptedTaskDataStore,
    private val inferenceTaskCoordinator: InferenceTaskCoordinator,
    private val llmTaskRouter: LlmTaskRouter,
    private val onDeviceTaskQueue: OnDeviceTaskQueue,
    private val cancelFavoriteSummaryJob: (String) -> Unit,
    private val enqueueFavoriteSummaryAfterUserAction: (String) -> Unit,
    private val runMigrationBatchIfNeeded: (String) -> Unit,
    private val isAiProfileSchedulerInitialized: () -> Boolean,
    private val aiProfileScheduler: AiProfileScheduler,
    private val onFavoriteToast: (String, Set<String>) -> Unit = { _, _ -> },
    private val onArticleAutoSummaryCleared: (String) -> Unit = {},
    private val onBecameFavorite: suspend (String) -> Unit = {},
) {
    suspend fun isFavorite(link: String): Boolean = favoritesDataStore.isFavorite(link)

    suspend fun favoriteLinks(): Set<String> = favoritesDataStore.getFavoriteLinks()

    /** AI 收藏关闭时，手动加藏不得写入收藏，也不得挂上文章 / PDF 收藏态。取消收藏仍允许。 */
    private suspend fun blockAddWhenFavoriteCapabilityDisabled(): Boolean {
        if (!llmTaskRouter.isCapabilityDisabled(AiCapability.FAVORITE_SUMMARY)) return false
        onFavoriteToast(
            AiCapability.FAVORITE_SUMMARY.disabledActionToast(),
            favoritesDataStore.getFavoriteLinks(),
        )
        return true
    }

    /** 显式加藏；已收藏时仍刷新 toast / 触发摘要侧效应由 [ensureFavoriteWithSilentSummary] 承担。 */
    suspend fun addFavorite(link: String) {
        if (!favoritesDataStore.isFavorite(link) && blockAddWhenFavoriteCapabilityDisabled()) return
        favoritesDataStore.addFavorite(link)
        onFavoriteToast("已收藏", favoritesDataStore.getFavoriteLinks())
        onBecameFavorite(link)
        enqueueFavoriteSummaryAfterUserAction(link)
        runMigrationBatchIfNeeded(link)
    }

    /** 加藏（若尚未收藏）并触发静默摘要；已收藏时只刷 toast。 */
    suspend fun ensureFavoriteWithSilentSummary(link: String) {
        val alreadyFavorite = favoritesDataStore.isFavorite(link)
        if (!alreadyFavorite && blockAddWhenFavoriteCapabilityDisabled()) return
        if (!alreadyFavorite) favoritesDataStore.addFavorite(link)
        onFavoriteToast("已收藏", favoritesDataStore.getFavoriteLinks())
        if (!alreadyFavorite) {
            onBecameFavorite(link)
            enqueueFavoriteSummaryAfterUserAction(link)
            runMigrationBatchIfNeeded(link)
        }
    }

    /**
     * 资讯域收藏翻转的唯一实现。
     * @return 翻转后是否为已收藏
     */
    suspend fun toggleFavorite(link: String): Boolean {
        return if (favoritesDataStore.isFavorite(link)) {
            removeFavorite(link)
            false
        } else {
            if (blockAddWhenFavoriteCapabilityDisabled()) return false
            favoritesDataStore.addFavorite(link)
            onFavoriteToast("已收藏", favoritesDataStore.getFavoriteLinks())
            onBecameFavorite(link)
            enqueueFavoriteSummaryAfterUserAction(link)
            runMigrationBatchIfNeeded(link)
            true
        }
    }

    /** 稍后读等已知目标态的入口；内部仍走本服务写路径。 */
    suspend fun setFavorite(link: String, favorite: Boolean) {
        val currently = favoritesDataStore.isFavorite(link)
        when {
            favorite && !currently -> {
                if (blockAddWhenFavoriteCapabilityDisabled()) return
                favoritesDataStore.addFavorite(link)
                onFavoriteToast("已收藏", favoritesDataStore.getFavoriteLinks())
                enqueueFavoriteSummaryAfterUserAction(link)
                runMigrationBatchIfNeeded(link)
            }
            !favorite && currently -> removeFavorite(link)
        }
    }

    suspend fun removeFavorite(link: String) {
        val removedTags = withContext(Dispatchers.IO) {
            favoriteAutoSummaryDataStore.get(link)?.tags.orEmpty()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toSet()
        }
        cancelFavoriteSummaryTasksForLink(link)
        favoritesDataStore.removeFavorite(link)
        favoriteAutoSummaryDataStore.remove(link)
        withContext(Dispatchers.IO) { completeFavoriteRemovalAfterUnfavorite(removedTags) }
        TopicTagSelectionRepository.summaryTagsByLink =
            TopicTagSelectionRepository.summaryTagsByLink - link
        TopicTagSelectionRepository.cachedFeedByLink =
            TopicTagSelectionRepository.cachedFeedByLink - link
        onFavoriteToast("已取消收藏", favoritesDataStore.getFavoriteLinks())
        onArticleAutoSummaryCleared(link)
    }

    /**
     * 用户中途取消收藏 AI 摘要任务：加藏与 AI 摘要是同一动作，取消即撤销收藏（清摘要 / 标签、同步主题，
     * 资讯卡片经 [FavoritesDataStore.favoriteLinks] 订阅刷新「已收藏」）。先同步取消任务让卡片立即进入已取消，
     * 撤销在进程级 [appScope] 完成，离开任务列表页不中断。
     */
    fun undoFavoriteForCancelledSummary(link: String) {
        cancelFavoriteSummaryTasksForLink(link)
        appScope.launch {
            if (favoritesDataStore.isFavorite(link)) removeFavorite(link)
        }
    }

    fun cancelFavoriteSummaryTasksForLink(link: String) {
        cancelFavoriteSummaryJob(link)
        val q = inferenceTaskCoordinator.queueState.value
        val toCancel = (q.runningTasks + q.queuedTasks)
            .filter { it.articleLink == link && InferenceTaskCoordinator.isFavoriteSummaryTaskType(it.taskType) }
        toCancel.forEach { task ->
            if (task.backend.contains("云端")) {
                llmTaskRouter.cancelCloudTask(task.taskId)
                inferenceTaskCoordinator.requestTaskCancelled(task.taskId)
            } else {
                onDeviceTaskQueue.cancelTask(task.taskId)
            }
        }
        appScope.launch(Dispatchers.IO) {
            interruptedTaskDataStore.removeWhere {
                it.articleLink == link && InterruptedTaskIdentity.isFavoriteSummaryFamily(it.taskType)
            }
        }
    }

    private suspend fun completeFavoriteRemovalAfterUnfavorite(removedTags: Set<String>) {
        val favoriteLinks = favoritesDataStore.getFavoriteLinks()
        val summaryTagsByLink = favoriteAutoSummaryDataStore.getAll().mapValues { it.value.tags }
        val referencedTags = FavoriteTopicSync.computeReferencedTagsInFavorites(
            summaryTagsByLink = summaryTagsByLink,
            favoriteLinks = favoriteLinks,
        )
        val tagToTopic = topicClassificationDataStore.getTagToTopic()
        val impact = FavoriteTopicSync.computeRemovalImpact(removedTags, tagToTopic, referencedTags)
        if (impact.tagToTopicChanged) {
            topicClassificationDataStore.setTagToTopic(impact.prunedTagToTopic)
        }
        FollowAttentionRank.refreshTopicSnapshot()
        if (isAiProfileSchedulerInitialized()) {
            aiProfileScheduler.enqueueAiProfileRefresh(AiProfileRefreshTrigger.IncrementalFavoriteRemoval)
        }
    }
}
