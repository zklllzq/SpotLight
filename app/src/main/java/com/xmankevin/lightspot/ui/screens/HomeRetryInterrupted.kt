package com.xmankevin.lightspot.ui.screens

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.core.startup.FeedCacheWarmupCoordinator
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.topic.TopicClassificationRunGuard
import com.xmankevin.lightspot.data.insight.triage.absorbUncategorizedIntoIncomingHeaps
import com.xmankevin.lightspot.data.insight.triage.buildInboxTriageHeapCandidates
import com.xmankevin.lightspot.data.insight.triage.buildInboxTriagePendingForLlm
import com.xmankevin.lightspot.data.insight.triage.inboxTriageAssignedLinks
import com.xmankevin.lightspot.data.insight.triage.inboxTriageCandidateKey
import com.xmankevin.lightspot.data.insight.anomaly.mergeInboxTriageAnomalyAlerts
import com.xmankevin.lightspot.data.insight.triage.mergeInboxTriageHeapRecords
import com.xmankevin.lightspot.data.insight.triage.orOrdinaryIfDisabled
import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import com.xmankevin.lightspot.data.llm.ForegroundWorkOutcome
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundSchedulingContext
import com.xmankevin.lightspot.data.llm.InboxTriageDuplicateException
import com.xmankevin.lightspot.data.llm.orchestration.InboxTriageResumeGate
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.aisearch.AI_SEARCH_TASK_TYPE
import com.xmankevin.lightspot.data.llm.commitInboxTriageBatchForegroundStats
import com.xmankevin.lightspot.data.llm.orchestration.isInboxTriageTerminalBatchResumeReason
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.disabledActionToast
import com.xmankevin.lightspot.data.prefs.ConfigExportImport
import com.xmankevin.lightspot.data.prefs.InboxTriageHomeSnapshot
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_COMPLETED
import com.xmankevin.lightspot.data.prefs.shouldRestoreToHomeUi
import com.xmankevin.lightspot.data.prefs.usableAsHeapSnapshot
import com.xmankevin.lightspot.data.remote.CloudModelResolver
import com.xmankevin.lightspot.data.remote.SummaryCloudModelDisplayLabels
import com.xmankevin.lightspot.data.article.autocache.ArticleContentAutoCache
import com.xmankevin.lightspot.data.source.feedLinkSetsEqual
import com.xmankevin.lightspot.data.source.isFeedUnchangedForRefresh
import com.xmankevin.lightspot.data.source.shouldDeferFeedCacheReplaceDuringRefresh
import com.xmankevin.lightspot.data.source.uiIsAheadOfFeedSnapshot
import com.xmankevin.lightspot.data.article.ReadLinksUiUpdateGate
import com.xmankevin.lightspot.data.article.ArticleBlockCachePolicy
import com.xmankevin.lightspot.util.image.FeedCoverLoadCoordinator
import com.xmankevin.lightspot.data.llm.translate.LanguageDetector
import com.xmankevin.lightspot.util.time.getDateLabel
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import java.util.concurrent.atomic.AtomicBoolean

import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.llm.orchestration.InterruptedTaskIdentity
import com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard
import com.xmankevin.lightspot.data.llm.translate.ArticleBlocksTranslationSource

/** 重试已中断任务：若需关联文章则从缓存取内容并依当前大模型设置（云端/端侧）重试；无缓存则 Toast 并移除。 */
fun HomeViewModel.retryInterruptedTaskImpl(descriptor: InterruptedTaskDescriptor) {
    viewModelScope.launch(exceptionHandler) {
        val blocked = com.xmankevin.lightspot.data.llm.orchestration.ForegroundTaskCapabilityGate
            .capabilityForTaskType(descriptor.taskType)
        if (blocked != null && llmTaskRouter.isCapabilityDisabled(blocked)) {
            _state.update { it.copy(toastMessage = blocked.disabledActionToast()) }
            return@launch
        }
        when (descriptor.taskType) {
            InferenceTaskCoordinator.TASK_TYPE_FAVORITE_SUMMARY_FULL,
            InferenceTaskCoordinator.TASK_TYPE_FAVORITE_TAGS_REUSE,
            "翻译" -> {
                val link = descriptor.articleLink
                if (link.isNullOrBlank()) {
                    _state.update { it.copy(toastMessage = "无法重试：无关联文章") }
                    return@launch
                }
                val items = withContext(Dispatchers.IO) { feedRepo.getCachedOnly() }
                val item = items.find { it.link == link }
                if (item == null) {
                    withContext(Dispatchers.IO) { deps.llm.interruptedTaskDataStore.remove(descriptor) }
                    _state.update { it.copy(toastMessage = "此文章已清理，无法重试") }
                    return@launch
                }
                Log.i(TAG, "retryInterruptedTask: type=${descriptor.taskType} link=$link taskId=${descriptor.taskId}")
                when {
                    InterruptedTaskIdentity.isFavoriteSummaryFamily(descriptor.taskType) -> {
                        // 用户点重试必须绕过 30s 冷却；先删卡再 skip 会让待重试整组消失且不进队。
                        val job = runSilentAutoSummaryIfNeeded(link, bypassCooldown = true, notifyIfDisabled = true)
                        if (job == null) {
                            withContext(Dispatchers.IO) { deps.llm.interruptedTaskDataStore.remove(descriptor) }
                        }
                    }
                    descriptor.taskType == "翻译" -> {
                        withContext(Dispatchers.IO) { deps.llm.interruptedTaskDataStore.remove(descriptor) }
                        val article = feedRepo.withDescriptionHtml(item)
                        val cachedEntry = withContext(Dispatchers.IO) { feedRepo.getArticleBlockCache(link) }
                        val cachedBlocks =
                            if (cachedEntry != null && ArticleBlockCachePolicy.isReadable(cachedEntry.blockVersion, cachedEntry.blockJson)) {
                                ArticleBlockJson.fromJson(cachedEntry.blockJson)
                                    .takeIf { it.isNotEmpty() }
                            } else {
                                null
                            }
                        val resolvedBlocks = cachedBlocks?.let {
                            ArticleContentNormalizer.resolveBlockMediaUrls(it, link)
                        }
                        val blockPlainLen =
                            resolvedBlocks?.let { ArticleBlocksTranslationSource.toPlainText(it).length } ?: 0
                        val useBlocks = ArticleBlocksTranslationSource.shouldPreferBlocksForTranslation(
                            article,
                            resolvedBlocks,
                            blockPlainLen,
                        )
                        val (bodyPlain, bodyHtml) =
                            if (useBlocks && resolvedBlocks != null) {
                                val p = ArticleBlocksTranslationSource.toPlainText(resolvedBlocks)
                                val h = ArticleBlocksTranslationSource.toHtml(resolvedBlocks)
                                if (p.isNotBlank() && h.isNotBlank()) p to h else {
                                    article.description.ifBlank {
                                        article.descriptionHtml?.let { org.jsoup.Jsoup.parse(it).text() } ?: ""
                                    } to (
                                        article.descriptionHtml?.takeIf { it.isNotBlank() }
                                            ?: "<p>${article.description.ifBlank { "暂无更多内容" }.replace("\n", "<br>")}</p>"
                                        )
                                }
                            } else {
                                article.description.ifBlank {
                                    article.descriptionHtml?.let { org.jsoup.Jsoup.parse(it).text() } ?: ""
                                } to (
                                    article.descriptionHtml?.takeIf { it.isNotBlank() }
                                        ?: "<p>${article.description.ifBlank { "暂无更多内容" }.replace("\n", "<br>")}</p>"
                                    )
                            }
                        translationHelper.translateArticle(link, article.title, bodyPlain, bodyHtml)
                    }
                }
            }
            "每日简报" -> {
                withContext(Dispatchers.IO) { deps.llm.interruptedTaskDataStore.remove(descriptor) }
                summaryHelper.summaryGenerationJob?.cancel()
                summaryHelper.summaryGenerationJob = viewModelScope.launch(exceptionHandler) { summaryHelper.checkAndGenerateYesterdaySummary() }
            }
            "7 天档案" -> {
                withContext(Dispatchers.IO) { deps.llm.interruptedTaskDataStore.remove(descriptor) }
                summaryHelper.weeklySummaryGenerationJob?.cancel()
                summaryHelper.weeklySummaryGenerationJob = viewModelScope.launch(exceptionHandler) { summaryHelper.generateWeeklySummary(null) }
            }
            "收藏摘要" -> {
                withContext(Dispatchers.IO) { deps.llm.interruptedTaskDataStore.remove(descriptor) }
                _state.update { it.copy(toastMessage = "收藏摘要需重新填写主题/标签后再生成") }
            }
            InferenceTaskCoordinator.TASK_TYPE_TOPIC_CLASSIFY -> {
                withContext(ioDispatcher) { deps.llm.interruptedTaskDataStore.remove(descriptor) }
                topicActions.retryTopicClassification()
            }
            InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE -> {
                withContext(ioDispatcher) { deps.llm.interruptedTaskDataStore.remove(descriptor) }
                if (deps.insight.isAiProfileSchedulerInitialized()) {
                    deps.insight.aiProfileScheduler.enqueueManualProfileRefresh()
                } else {
                    _state.update { it.copy(toastMessage = "画像任务暂不可重试") }
                }
            }
            InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE -> {
                withContext(ioDispatcher) { deps.llm.interruptedTaskDataStore.remove(descriptor) }
                forceInboxTriageFromUser()
            }
            InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT -> {
                withContext(ioDispatcher) { deps.llm.interruptedTaskDataStore.remove(descriptor) }
                deps.insight.aiInsightBatchScheduler.scheduleForFeedItems(feedItemsForWork())
            }
            AI_SEARCH_TASK_TYPE -> {
                val query = descriptor.articleTitle?.trim().orEmpty()
                withContext(ioDispatcher) { deps.llm.interruptedTaskDataStore.remove(descriptor) }
                if (query.isBlank() || !homeSearch.retryInterruptedSemanticSearch(query)) {
                    _state.update { it.copy(toastMessage = "无法重试：无搜索词") }
                }
            }
            "文章播客", "每日播客", "话题播客" -> {
                val entry = withContext(ioDispatcher) {
                    deps.library.podcastDataStore.getEntryById(descriptor.taskId).first()
                        ?: descriptor.articleLink?.let { deps.library.podcastDataStore.getByArticleLink(it) }
                }
                withContext(ioDispatcher) { deps.llm.interruptedTaskDataStore.remove(descriptor) }
                if (entry == null) {
                    _state.update { it.copy(toastMessage = "无法重试：播客条目已不存在") }
                } else {
                    deps.library.generatePodcast(entry)
                }
            }
            else -> {
                if (OpenClChunkCompileMetrics.isTask(descriptor.taskType)) {
                    val isMainLite = OpenClChunkCompileMetrics.isMainLiteTitle(descriptor.articleTitle)
                    withContext(Dispatchers.IO) { deps.llm.interruptedTaskDataStore.remove(descriptor) }
                    Log.i(
                        TAG,
                        "retryInterruptedTask: type=${descriptor.taskType} " +
                            "title=${descriptor.articleTitle} mainLite=$isMainLite taskId=${descriptor.taskId}",
                    )
                    val result = withContext(Dispatchers.IO) {
                        llmTaskRouter.retryOpenClChunkWarmup(isMainLite)
                    }
                    if (!result.startsWith("ok")) {
                        val toast = when {
                            result.contains("not_deployed") -> "请先部署 Main"
                            else -> "OpenCL 预编译失败：$result"
                        }
                        _state.update { it.copy(toastMessage = toast) }
                    }
                } else {
                    withContext(Dispatchers.IO) { deps.llm.interruptedTaskDataStore.remove(descriptor) }
                    _state.update { it.copy(toastMessage = "请从对应入口重新发起") }
                }
            }
        }
    }
}
