package com.xmankevin.lightspot.data.insight.topic
import com.xmankevin.lightspot.data.llm.AiCapabilityRunners
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_COMPLETED
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_RUNNING
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.data.prefs.disabledActionToast
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

import com.xmankevin.lightspot.data.insight.favorite.FavoriteTopicSync
/** 主题分类：重试 / 增量 / 全量重分 / 标签重命名。不认识进程容器、无 ui import。 */
class TopicCoordinator(
    private val scope: CoroutineScope,
    private val exceptionHandler: CoroutineExceptionHandler,
    private val favoritesDataStore: FavoritesDataStore,
    private val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    private val topicClassificationDataStore: TopicClassificationDataStore,
    private val feedRepository: FeedRepository,
    private val llmTaskRouter: LlmTaskRouter,
    private val onDeviceTaskQueue: OnDeviceTaskQueue,
    private val inferenceTaskCoordinator: InferenceTaskCoordinator,
    private val aiRunners: AiCapabilityRunners,
    private val deepSeekDataStore: DeepSeekDataStore,
) {
    /** 动作结果提示；持有 VM（首页 / 关注主题页）各自收集到自己的 toast 状态。进程内单实例，禁止各 VM 再 new。 */
    private val migrationMutex = Mutex()
    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()
    private fun onToast(message: String) {
        _toasts.tryEmit(message)
    }

    suspend fun prepareTopicClassificationInputs(): List<String> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TopicCoordinator.prepareTopicClassificationInputs") {
        val favoriteLinks = favoritesDataStore.getFavoriteLinks()
        val hiddenTags = topicClassificationDataStore.getHiddenTags()
        val summaryTagsByLink = favoriteAutoSummaryDataStore.getAll().mapValues { it.value.tags }
        val referencedTags = FavoriteTopicSync.computeReferencedTagsInFavorites(
            summaryTagsByLink = summaryTagsByLink,
            favoriteLinks = favoriteLinks,
        )
        val tagToTopic = topicClassificationDataStore.getTagToTopic()
        val pruned = FavoriteTopicSync.pruneTagToTopic(tagToTopic, referencedTags)
        if (pruned != tagToTopic) {
            topicClassificationDataStore.setTagToTopic(pruned)
        }
        return FavoriteTopicSync.collectTagsForClassification(
            summaryTagsByLink = summaryTagsByLink,
            favoriteLinks = favoriteLinks,
            hiddenTags = hiddenTags,
        )
    }

    suspend fun refreshTopicTagSelectionCache(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TopicCoordinator.refreshTopicTagSelectionCache") {
        TopicTagSelectionRepository.refreshSummaryCache(
            favoriteAutoSummaryDataStore,
            feedRepository,
        )
    }

    /**
     * 升级迁移：首次若有收藏标签则跑一次主题分类。挂进程级 [scope]，离开首页 / 首页 VM 重建都不中断、不重复。
     * 「查 migrationDone → 置位 → beginRun」在锁内完成，多个触发方并发进来只跑一次。
     */
    fun runMigrationClassificationIfNeeded(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TopicCoordinator.runMigrationClassificationIfNeeded") {
        scope.launch(exceptionHandler) {
            val tags = migrationMutex.withLock {
                if (topicClassificationDataStore.migrationDone.first()) return@launch
                val inputs = withContext(Dispatchers.IO) { prepareTopicClassificationInputs() }
                if (inputs.isEmpty()) {
                    withContext(Dispatchers.IO) { topicClassificationDataStore.setMigrationDone(true) }
                    return@launch
                }
                if (llmTaskRouter.isCapabilityDisabled(AiCapability.AI_TOPIC_CLASSIFY)) {
                    withContext(Dispatchers.IO) {
                        topicClassificationDataStore.setMigrationDone(true)
                        topicClassificationDataStore.setClassificationStatus(TOPIC_STATUS_COMPLETED)
                    }
                    return@launch
                }
                withContext(Dispatchers.IO) {
                    topicClassificationDataStore.setMigrationDone(true)
                    TopicClassificationRunGuard.beginRun(topicClassificationDataStore)
                }
                inputs
            }
            runClassification(tags, customTopics = null)
        }
    }

    fun retryTopicClassification(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TopicCoordinator.retryTopicClassification") {
        scope.launch(exceptionHandler) {
            if (llmTaskRouter.isCapabilityDisabled(AiCapability.AI_TOPIC_CLASSIFY)) {
                onToast(AiCapability.AI_TOPIC_CLASSIFY.disabledActionToast())
                return@launch
            }
            withContext(Dispatchers.IO) { TopicClassificationRunGuard.beginRun(topicClassificationDataStore) }
            val tags = withContext(Dispatchers.IO) { prepareTopicClassificationInputs() }
            runClassification(tags, customTopics = null)
        }
    }

    fun runIncrementalTopicClassification(tags: List<String>): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TopicCoordinator.runIncrementalTopicClassification") {
        if (tags.isEmpty()) return
        scope.launch(exceptionHandler) {
            runIncrementalTopicClassificationSuspending(tags)
        }
    }

    suspend fun runIncrementalTopicClassificationSuspending(tags: List<String>): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TopicCoordinator.runIncrementalTopicClassificationSuspending") {
        if (tags.isEmpty()) return
        if (llmTaskRouter.isCapabilityDisabled(AiCapability.AI_TOPIC_CLASSIFY)) return
        val q = inferenceTaskCoordinator.queueState.value
        if ((q.runningTasks + q.queuedTasks).any { it.taskType == "主题分类" }) return
        val currentStatus = withContext(Dispatchers.IO) {
            topicClassificationDataStore.classificationStatus.first()
        }
        if (currentStatus == TOPIC_STATUS_RUNNING) return
        withContext(Dispatchers.IO) { TopicClassificationRunGuard.beginRun(topicClassificationDataStore) }
        val customTopicsRef = withContext(Dispatchers.IO) {
            topicClassificationDataStore.customTopics.first().toList().takeIf { it.isNotEmpty() }
        }
        runClassification(tags, customTopicsRef)
    }

    fun reclassifyAllWithCustomTopics(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TopicCoordinator.reclassifyAllWithCustomTopics") {
        scope.launch(exceptionHandler) {
            if (llmTaskRouter.isCapabilityDisabled(AiCapability.AI_TOPIC_CLASSIFY)) {
                onToast(AiCapability.AI_TOPIC_CLASSIFY.disabledActionToast())
                return@launch
            }
            val q = inferenceTaskCoordinator.queueState.value
            if ((q.runningTasks + q.queuedTasks).any { it.taskType == "主题分类" }) return@launch
            withContext(Dispatchers.IO) {
                TopicClassificationRunGuard.beginRun(topicClassificationDataStore)
                val hiddenTags = topicClassificationDataStore.getHiddenTags()
                val current = topicClassificationDataStore.getTagToTopic()
                val preserved = FavoriteTopicSync.preserveHiddenTagMappingsOnReclassify(current, hiddenTags)
                topicClassificationDataStore.setTagToTopic(preserved)
            }
            val tags = withContext(Dispatchers.IO) { prepareTopicClassificationInputs() }
            val customTopicsRef = withContext(Dispatchers.IO) {
                topicClassificationDataStore.customTopics.first().toList().sorted().takeIf { it.isNotEmpty() }
            }
            runClassification(tags, customTopicsRef)
        }
    }

    fun renameFavoriteTag(oldTag: String, newTag: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TopicCoordinator.renameFavoriteTag") {
        scope.launch(exceptionHandler) {
            val plan = withContext(Dispatchers.IO) {
                val hidden = topicClassificationDataStore.getHiddenTags()
                val favorites = favoritesDataStore.getFavoriteLinks()
                val summaries = favoriteAutoSummaryDataStore.getAll().mapValues { (_, entry) -> entry.tags }
                FavoriteTopicSync.planRename(
                    oldTag = oldTag,
                    newTag = newTag,
                    summaryTagsByLink = summaries,
                    favoriteLinks = favorites,
                    tagToTopic = topicClassificationDataStore.getTagToTopic(),
                    hiddenTags = hidden,
                    tagRenameAliases = topicClassificationDataStore.getTagRenameAliases(),
                )
            } ?: return@launch
            withContext(Dispatchers.IO) {
                val allEntries = favoriteAutoSummaryDataStore.getAll()
                for ((link, newTags) in plan.updatedSummaryTagsByLink) {
                    val entry = allEntries[link] ?: continue
                    if (entry.tags != newTags) {
                        favoriteAutoSummaryDataStore.set(link, entry.copy(tags = newTags))
                    }
                }
                topicClassificationDataStore.setTagToTopic(plan.updatedTagToTopic)
                topicClassificationDataStore.setTagRenameAliases(plan.updatedTagRenameAliases)
                refreshTopicTagSelectionCache()
            }
            if (plan.shouldRunClassification) {
                runIncrementalTopicClassification(listOf(plan.newTag))
            }
        }
    }

    private suspend fun runClassification(tags: List<String>, customTopics: List<String>?) {
        val useOnDevice = llmTaskRouter.willUseOnDeviceForTopicClassify()
        val apiKey = withContext(Dispatchers.IO) {
            deepSeekDataStore.getEffectiveApiKey()
        }.takeIf { it.isNotBlank() }
        if (useOnDevice) {
            onDeviceTaskQueue.run(ModelSlot.SUMMARY, "主题分类") {
                aiRunners.topicClassification.runTopicClassification(tags, apiKey, customTopics)
            }
        } else {
            aiRunners.topicClassification.runTopicClassification(tags, apiKey, customTopics)
        }
    }
}
