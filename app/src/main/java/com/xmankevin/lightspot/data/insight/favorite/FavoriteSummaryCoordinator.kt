package com.xmankevin.lightspot.data.insight.favorite
import android.util.Log
import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.insight.favorite.FavoriteOneLineBatchInput
import com.xmankevin.lightspot.data.insight.favorite.FavoriteTopicSync
import com.xmankevin.lightspot.data.insight.follow.FollowAttentionRank
import com.xmankevin.lightspot.data.insight.topic.TopicClassificationRunGuard
import com.xmankevin.lightspot.data.insight.topic.TopicTagSelectionRepository
import org.jsoup.Jsoup
import com.xmankevin.lightspot.data.insight.favorite.buildFavoriteInsightContextForPrompt
import com.xmankevin.lightspot.data.insight.favorite.reusableOneLineSummaryForFavorite
import com.xmankevin.lightspot.data.llm.FavoriteSummaryDuplicateException
import com.xmankevin.lightspot.data.llm.policy.InferenceEnqueuePolicy
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.orchestration.InterruptedTaskIdentity
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorRepository
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.FAV_AUTO_FAIL_EMPTY_OUTPUT
import com.xmankevin.lightspot.data.prefs.FAV_AUTO_FAIL_NONE
import com.xmankevin.lightspot.data.prefs.FAV_AUTO_FAIL_OTHER
import com.xmankevin.lightspot.data.prefs.FAV_AUTO_FAIL_QUOTA
import com.xmankevin.lightspot.data.prefs.FAV_AUTO_FAIL_TIMEOUT
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.NotInterestedEntry
import com.xmankevin.lightspot.data.prefs.NotInterestedReasonType
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_RUNNING
import com.xmankevin.lightspot.data.prefs.disabledActionToast
import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

class FavoriteSummaryCoordinator(
    private val host: FavoriteSummaryHost,
) {
    /** 每 link 一份收藏摘要任务 Job；由本协调器唯一持有，取消入口见 [cancelJobForLink]。 */
    private val favoriteSummaryJobs = mutableMapOf<String, Job>()

    fun cancelJobForLink(link: String) {
        favoriteSummaryJobs.remove(link)?.cancel()
    }

    private suspend fun notifyFavoriteKept(link: String) {
        if (host.favoritesDataStore.isFavorite(link)) host.onFavoriteKept(link)
    }

    companion object {
        private const val TAG = "FavoriteSummary"
    }
    internal fun refreshAggregatedFavoriteTags(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteSummaryCoordinator.refreshAggregatedFavoriteTags") {
        host.scope.launch(host.exceptionHandler) {
            val links = host.favoriteLinks()
            val allEntries = withContext(Dispatchers.IO) { host.favoriteAutoSummaryDataStore.getAll() }
            val hidden = withContext(Dispatchers.IO) { host.topicClassificationDataStore.hiddenTags.first() }
            val tags = withContext(Dispatchers.Default) {
                links.flatMap { link -> allEntries[link]?.tags.orEmpty() }
                    .filter { it.isNotBlank() && it !in hidden }
                    .distinct()
                    .sorted()
            }
            host.setAggregatedFavoriteTags(tags)
        }
    }

    /**
     * 存在可复用 AI 速览时：必须写入 [FavoriteAutoSummaryEntry.oneLineSummary]（与 [reusableOneLineSummaryForFavorite] 一致），
     * 不得仅依赖模型返回的 summary 字符串，以便导入/导出 [ExportedFavoriteAutoSummary.summary]、语义检索与文章页展示同源。
     */
    internal fun oneLineSummaryForFavoriteStore(
        reusableInsightSummary: String?,
        modelSummary: String,
    ): String {
        val fromInsight = reusableInsightSummary?.trim()?.takeIf { it.isNotBlank() }
        return fromInsight ?: modelSummary
    }

    /** 收藏 AI 标签落库前：按用户重命名 alias 将旧名归一为 canonical 新名。 */
    internal suspend fun normalizeFavoriteTagsForStore(tags: List<String>): List<String> {
        val aliases = host.topicClassificationDataStore.getTagRenameAliases()
        val renamed = FavoriteTopicSync.applyTagRenameAliases(tags, aliases)
        return com.xmankevin.lightspot.data.insight.favorite.FavoriteTagCharset.sanitizeStoredTags(renamed)
    }

    /** 用户主动收藏 / 重收藏：绕过打开文章用的 30s 冷却，并保证「补跑其它无摘要收藏」不依赖本次是否立刻入队。 */
    internal fun enqueueFavoriteSummaryAfterUserAction(link: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteSummaryCoordinator.enqueueFavoriteSummaryAfterUserAction") {
        val job = runSilentAutoSummaryIfNeeded(link, bypassCooldown = true) {
            runRetryOtherFavoritesWithoutSummary(exceptLink = link)
        }
        if (job == null) {
            runRetryOtherFavoritesWithoutSummary(exceptLink = link)
        }
    }

    /** 静默生成收藏的一句话摘要+标签，不弹 Toast；失败时写入 lastFailureType 供重试。取消收藏时会取消本次生成。已有缓存时直接复用，不重复请求 DeepSeek。完成后调用 onComplete。使用 appScope 确保离开文章页后任务仍继续执行。 */
    internal fun runSilentAutoSummaryIfNeeded(
        link: String,
        bypassCooldown: Boolean = false,
        onComplete: (() -> Unit)? = null,
    ): Job? = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteSummaryCoordinator.runSilentAutoSummaryIfNeeded") {
        val now = System.currentTimeMillis()
        val lastMs = host.silentAutoSummaryLastTriggerMs[link] ?: 0L
        if (!bypassCooldown && now - lastMs < host.silentAutoSummaryRetryCooldownMs) {
            Log.i(TAG, "runSilentAutoSummaryIfNeeded: skip link=$link, cooldown ${(now - lastMs)}ms < ${host.silentAutoSummaryRetryCooldownMs}ms")
            return null
        }
        favoriteSummaryJobs[link]?.let { existing ->
            if (existing.isActive) {
                Log.i(TAG, "runSilentAutoSummaryIfNeeded: already running link=$link, skip duplicate launch")
                return existing
            }
            existing.cancel()
        }
        val job = host.appScope.launch {
            try {
            val existing = host.favoriteAutoSummaryDataStore.get(link)
            if (existing?.oneLineSummary?.isNotBlank() == true) {
                if (host.articleSessionState.value.article.selectedArticle?.link == link) {
                    host.articleSessionState.update { it.copy(article = it.article.copy(currentArticleAutoSummary = existing)) }
                }
                refreshAggregatedFavoriteTags()
                notifyFavoriteKept(link)
                return@launch
            }
            if (host.llmTaskRouter.isCapabilityDisabled(AiCapability.FAVORITE_SUMMARY)) {
                Log.i(TAG, "runSilentAutoSummaryIfNeeded: skip link=$link, FAVORITE_SUMMARY disabled")
                notifyFavoriteKept(link)
                return@launch
            }
            host.silentAutoSummaryLastTriggerMs[link] = System.currentTimeMillis()
            host.markFavoriteGenerating(link, true)
            host.applyFavoriteGeneratingUi()
            val useOnDevice = host.llmTaskRouter.willUseOnDeviceForFavoriteSummary()
            val apiKey = withContext(Dispatchers.IO) { host.deepSeekDataStore.getEffectiveApiKey() }.takeIf { it.isNotBlank() }
            if (!useOnDevice) {
                if (apiKey == null) {
                    host.markFavoriteGenerating(link, false)
                    host.applyFavoriteGeneratingUi(skipReason = "无 API Key")
                    return@launch
                }
                if (!DeepSeekCallGuard.checkBalanceAndSync(host.deepSeekDataStore).let { it is DeepSeekCallGuard.BalanceCheckResult.CanProceed }) {
                    host.markFavoriteGenerating(link, false)
                    host.applyFavoriteGeneratingUi(skipReason = "额度不足或未同步")
                    return@launch
                }
            }
            var item = host.feedItems().find { it.link == link }
                ?: host.articleSessionState.value.article.selectedArticle?.takeIf { it.link == link }
            if (item == null) {
                item = withContext(Dispatchers.IO) { host.feedRepo.getCachedItemByLink(link) }
            }
            if (item == null) {
                item = withContext(Dispatchers.IO) {
                    host.feedRepo.recoverFeedItemsForLinks(setOf(link)).firstOrNull()
                }
            }
            if (item == null) {
                host.markFavoriteGenerating(link, false)
                host.applyFavoriteGeneratingUi(skipReason = "未找到文章")
                return@launch
            }
            val plainBody = withContext(Dispatchers.IO) {
                com.xmankevin.lightspot.data.insight.article.resolveArticlePagePlainBodyForInsightThreshold(item, host.feedRepo)
            }
            val desc = item.description.ifBlank {
                item.descriptionHtml?.let { org.jsoup.Jsoup.parse(it).text() } ?: ""
            }
            val body = plainBody.trim().ifBlank { desc.trim() }
            val content = when {
                body.isBlank() -> item.title.trim()
                else -> "${item.title} $body".trim()
            }
            if (content.isBlank()) {
                host.markFavoriteGenerating(link, false)
                host.applyFavoriteGeneratingUi(skipReason = "内容为空")
                return@launch
            }
            Log.i(
                TAG,
                "runSilentAutoSummaryIfNeeded: contentLen=${content.length} plainBodyLen=${plainBody.length} descLen=${desc.length} link=$link",
            )
            val insight = withContext(Dispatchers.IO) { host.articleInsightDataStore.get(link) }
            val prefilled = insight?.reusableOneLineSummaryForFavorite()
            val tagToTopic = withContext(Dispatchers.IO) { host.topicClassificationDataStore.getTagToTopic() }
            val customTopics = withContext(Dispatchers.IO) { host.topicClassificationDataStore.getCustomTopics() }
            val insightContext = insight?.let { buildFavoriteInsightContextForPrompt(it, tagToTopic, customTopics) }
            // 已有 AI 速览时仍用 prefilled 走「仅抽标签」等推理路径，但不在任务完成前写入 currentArticleAutoSummary，
            // 避免一句话总结单独抢先于标签出现在文章页；与标签在同一轮 consumeFavoriteResult 中一并展示。
            // Fix 37 D3: 入队前队列去重（云/端一致），避免左滑收藏+进入文章页重复入队
            val favTaskType = if (prefilled != null) {
                InferenceTaskCoordinator.TASK_TYPE_FAVORITE_TAGS_REUSE
            } else {
                InferenceTaskCoordinator.TASK_TYPE_FAVORITE_SUMMARY_FULL
            }
            val q = host.inferenceTaskCoordinator.queueState.value
            if ((q.runningTasks + q.queuedTasks).any {
                    it.articleLink == link && InferenceTaskCoordinator.isFavoriteSummaryTaskType(it.taskType)
                }
            ) {
                Log.i(TAG, "runSilentAutoSummaryIfNeeded: skip link=$link, favorite task already queued/running")
                host.markFavoriteGenerating(link, false)
                host.applyFavoriteGeneratingUi()
                return@launch
            }
            Log.i(TAG, "runSilentAutoSummaryIfNeeded: enqueue favorite summary link=$link taskType=$favTaskType onDevice=$useOnDevice")
            // 禁止在 runWithTaskId 之前 warm/load：否则协调器无任务，首页 Tip/推理卡空白，观感像未触发 AI。
            // 加载改在 worker taskStarted("准备中") 之后由 generateFavorite… → ensureEngineLoaded 完成，并可 reportPhase("加载模型中")。
            suspend fun consumeFavoriteResult(result: Result<Pair<String, List<String>>>) {
                result
                    .onSuccess { (summary, tags) ->
                        val normalizedTags = withContext(Dispatchers.IO) { normalizeFavoriteTagsForStore(tags) }
                        val summaryStored = oneLineSummaryForFavoriteStore(prefilled, summary)
                        if (summaryStored.isBlank() && normalizedTags.isEmpty()) {
                            val count = (host.emptyOutputCounts[link] ?: 0) + 1
                            host.emptyOutputCounts[link] = count
                            val failType = if (count >= 3) FAV_AUTO_FAIL_EMPTY_OUTPUT else FAV_AUTO_FAIL_OTHER
                            host.favoriteAutoSummaryDataStore.set(
                                link,
                                FavoriteAutoSummaryEntry(
                                    oneLineSummary = "",
                                    tags = emptyList(),
                                    generatedAt = 0L,
                                    lastFailureType = failType
                                )
                            )
                            host.markFavoriteGenerating(link, false)
                            host.applyFavoriteGeneratingUi(
                                toast = if (count >= 3) "收藏摘要连续 $count 次为空，已停止自动重试" else "收藏摘要未生成内容，请重试",
                            )
                            if (host.articleSessionState.value.article.selectedArticle?.link == link) {
                                host.articleSessionState.update { s -> s.copy(article = s.article.copy(currentArticleAutoSummary = null)) }
                            }
                            return@onSuccess
                        }
                        host.emptyOutputCounts.remove(link)
                        host.favoriteAutoSummaryDataStore.set(
                            link,
                            FavoriteAutoSummaryEntry(
                                oneLineSummary = summaryStored,
                                tags = normalizedTags,
                                generatedAt = System.currentTimeMillis(),
                                lastFailureType = FAV_AUTO_FAIL_NONE
                            )
                        )
                        if (host.articleSessionState.value.article.selectedArticle?.link == link) {
                            host.articleSessionState.update {
                                it.copy(article = it.article.copy(
                                    currentArticleAutoSummary = FavoriteAutoSummaryEntry(summaryStored, normalizedTags, System.currentTimeMillis(), FAV_AUTO_FAIL_NONE)
                                ))
                            }
                        }
                        // 摘要一落库就算收藏成立：可跳过升现在读不等后面的增量主题分类（端侧可能跑几十秒）。
                        notifyFavoriteKept(link)
                        refreshAggregatedFavoriteTags()
                        withContext(Dispatchers.IO) { host.refreshTopicTagSelectionCache() }
                        val newTags = withContext(Dispatchers.IO) {
                            val hiddenTags = host.topicClassificationDataStore.getHiddenTags()
                            val currentMap = host.topicClassificationDataStore.tagToTopic.first()
                            normalizedTags.filter { tag ->
                                val t = tag.trim()
                                t.isNotBlank() && t !in hiddenTags && t !in currentMap
                            }
                        }
                        // 须在收藏 PerItem 出队后再入队主题分类（禁止在 OnDeviceTaskQueue worker block 内嵌套 run）
                        if (newTags.isNotEmpty()) {
                            host.runIncrementalTopicClassificationSuspending(newTags)
                        }
                        host.markFavoriteGenerating(link, false)
                        host.applyFavoriteGeneratingUi(favoriteToast = "")
                        onComplete?.invoke()
                        host.triggerPreVectorizationAfterFavoriteSummary(setOf(link))
                    }
                    .onFailure { e ->
                        if (e is FavoriteSummaryDuplicateException) {
                            host.markFavoriteGenerating(link, false)
                            host.applyFavoriteGeneratingUi()
                            return@onFailure
                        }
                        if (e.message == "生成内容为空") {
                            withContext(Dispatchers.IO) {
                                host.favoritesDataStore.removeFavorite(link)
                                host.favoriteAutoSummaryDataStore.remove(link)
                            }
                            TopicTagSelectionRepository.summaryTagsByLink = TopicTagSelectionRepository.summaryTagsByLink - link
                            TopicTagSelectionRepository.cachedFeedByLink = TopicTagSelectionRepository.cachedFeedByLink - link
                            host.markFavoriteGenerating(link, false)
                            host.applyFavoriteGeneratingUi(
                                favoriteToast = "摘要生成失败，已自动取消收藏",
                                favoriteLinks = host.favoriteLinks() - link,
                            )
                            if (host.articleSessionState.value.article.selectedArticle?.link == link) {
                                host.articleSessionState.update {
                                    it.copy(article = it.article.copy(currentArticleAutoSummary = null))
                                }
                            }
                            return@onFailure
                        }
                        val failType = when {
                            DeepSeekCallGuard.isQuotaFailure(e) -> FAV_AUTO_FAIL_QUOTA
                            DeepSeekCallGuard.isTimeoutFailure(e) -> FAV_AUTO_FAIL_TIMEOUT
                            else -> FAV_AUTO_FAIL_OTHER
                        }
                        host.favoriteAutoSummaryDataStore.set(
                            link,
                            FavoriteAutoSummaryEntry(
                                oneLineSummary = "",
                                tags = emptyList(),
                                generatedAt = 0L,
                                lastFailureType = failType
                            )
                        )
                        host.markFavoriteGenerating(link, false)
                        host.applyFavoriteGeneratingUi(
                            toast = DeepSeekCallGuard.failureToUserMessage(e) ?: e.message ?: "收藏一句话生成失败",
                        )
                    }
            }
            if (useOnDevice) {
                // 插队优先于普通 channel 中的「主题分类」等任务，避免生成区同时突出收藏补跑与主题分类
                try {
                    val r = host.onDeviceTaskQueue.runWithTaskId(
                        ModelSlot.SUMMARY,
                        favTaskType,
                        articleTitle = item.title,
                        articleLink = link,
                        insertAtFront = InferenceEnqueuePolicy.insertAtFront(explicitHoldBack = true),
                    ) { _ ->
                        host.aiRunners.favoriteSummary.generateFavoriteOneLineSummaryAndTags(
                            item.title,
                            content,
                            apiKey,
                            articleLink = link,
                            insightContext = insightContext,
                            prefilledOneLineSummary = prefilled
                        )
                    }
                    consumeFavoriteResult(r)
                } catch (e: FavoriteSummaryDuplicateException) {
                    host.markFavoriteGenerating(link, false)
                    host.applyFavoriteGeneratingUi()
                    return@launch
                }
            } else {
                host.aiRunners.favoriteSummary.generateFavoriteOneLineSummaryAndTags(
                    item.title,
                    content,
                    apiKey,
                    articleLink = link,
                    insightContext = insightContext,
                    prefilledOneLineSummary = prefilled
                ).also { consumeFavoriteResult(it) }
            }
            } finally {
                favoriteSummaryJobs.remove(link)
                host.markFavoriteGenerating(link, false)
                host.applyFavoriteGeneratingUi()
            }
        }
        favoriteSummaryJobs[link] = job
        return job
    }

    /** 对目前已收藏但未有标签和一句话总结的文章逐个重试摘要（先完成当前收藏的摘要后再执行）。 */
    internal fun runRetryOtherFavoritesWithoutSummary(exceptLink: String): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FavoriteSummaryCoordinator.runRetryOtherFavoritesWithoutSummary") {
        host.scope.launch(host.exceptionHandler) {
            val links = host.favoriteLinks().filter { it != exceptLink }
            val existing = host.favoriteAutoSummaryDataStore.getAll()
            val toFill = links.filter { existing[it]?.oneLineSummary?.isNotBlank() != true }
            for (otherLink in toFill) {
                runSilentAutoSummaryIfNeeded(otherLink, bypassCooldown = true)?.join()
            }
        }
    }

    /** 1.0.7 升级后首次收藏动作时，对历史收藏中缺少摘要的 link 批量补跑（一次性）；排除刚添加的 link 避免重复调用。
     * 端侧且多条目时走 batch decode（一次 decode 多序列），否则逐个执行。 */
    internal fun runMigrationBatchIfNeeded(justAddedLink: String? = null) {
        host.appScope.launch {
            if (host.favoriteAutoSummaryDataStore.isMigrationDone()) return@launch
            if (host.llmTaskRouter.isCapabilityDisabled(AiCapability.FAVORITE_SUMMARY)) return@launch
            host.favoriteAutoSummaryDataStore.setMigrationDone()
            val links = withContext(Dispatchers.IO) { host.favoritesDataStore.getFavoriteLinks() }
            val existing = withContext(Dispatchers.IO) { host.favoriteAutoSummaryDataStore.getAll() }
            val toFill = links.filter { it != justAddedLink && (existing[it]?.oneLineSummary?.isNotBlank() != true) }
            val apiKey = withContext(Dispatchers.IO) { host.deepSeekDataStore.getEffectiveApiKey() }
                .takeIf { it.isNotBlank() } ?: return@launch
            val useOnDeviceFav = host.llmTaskRouter.willUseOnDeviceForFavoriteSummary()
            if (!useOnDeviceFav && !DeepSeekCallGuard.checkBalanceAndSync(host.deepSeekDataStore).let { it is DeepSeekCallGuard.BalanceCheckResult.CanProceed }) return@launch
            val feedItems = host.feedItems().associateBy { it.link }
            val insightsByLink = withContext(Dispatchers.IO) { host.articleInsightDataStore.getAll() }
            val tagToTopic = withContext(Dispatchers.IO) { host.topicClassificationDataStore.getTagToTopic() }
            val customTopics = withContext(Dispatchers.IO) { host.topicClassificationDataStore.getCustomTopics() }
            val toProcess = toFill.mapNotNull { link ->
                val item = feedItems[link] ?: return@mapNotNull null
                val plainBody = withContext(Dispatchers.IO) {
                    com.xmankevin.lightspot.data.insight.article.resolveArticlePagePlainBodyForInsightThreshold(item, host.feedRepo)
                }
                val desc = item.description.ifBlank { item.descriptionHtml?.let { org.jsoup.Jsoup.parse(it).text() } ?: "" }
                val body = plainBody.trim().ifBlank { desc.trim() }
                val content = when {
                    body.isBlank() -> item.title.trim()
                    else -> "${item.title} $body".trim()
                }
                if (content.isBlank()) null else Triple(link, item.title, content)
            }
            if (toProcess.isEmpty()) return@launch
            if (useOnDeviceFav && toProcess.size > 1) {
                val result = host.onDeviceTaskQueue.runWithTaskId(
                    ModelSlot.SUMMARY,
                    "收藏一句话+标签",
                    articleTitle = toProcess.first().second,
                    articleLink = toProcess.first().first,
                    insertAtFront = InferenceEnqueuePolicy.insertAtFront(explicitHoldBack = true),
                ) { _ ->
                    host.aiRunners.favoriteSummary.generateFavoriteOneLineSummaryAndTagsBatch(
                        toProcess.map { (link, t, c) ->
                            val ins = insightsByLink[link]
                            FavoriteOneLineBatchInput(
                                title = t,
                                content = c,
                                insightContext = ins?.let { buildFavoriteInsightContextForPrompt(it, tagToTopic, customTopics) },
                                prefilledSummary = ins?.reusableOneLineSummaryForFavorite()
                            )
                        },
                        apiKey
                    )
                }
                result.onSuccess { results ->
                    host.scope.launch(host.exceptionHandler) {
                        // S7: 批量条数不足时对已返回的写入成功、不足部分写入失败占位便于重试
                        val succeededLinks = mutableSetOf<String>()
                        toProcess.forEachIndexed { index, triple ->
                            yield()
                            val (link, _, _) = triple
                            if (index < results.size) {
                                val (summary, tags) = results[index]
                                val prefilledLink = insightsByLink[link]?.reusableOneLineSummaryForFavorite()
                                val summaryStored = oneLineSummaryForFavoriteStore(prefilledLink, summary)
                                val normalizedTags = withContext(Dispatchers.IO) { normalizeFavoriteTagsForStore(tags) }
                                host.favoriteAutoSummaryDataStore.set(link, FavoriteAutoSummaryEntry(summaryStored, normalizedTags, System.currentTimeMillis(), FAV_AUTO_FAIL_NONE))
                                succeededLinks.add(link)
                            } else {
                                host.favoriteAutoSummaryDataStore.set(link, FavoriteAutoSummaryEntry("", emptyList(), 0L, FAV_AUTO_FAIL_OTHER))
                            }
                        }
                        host.triggerPreVectorizationAfterFavoriteSummary(succeededLinks)
                    }
                }
            } else {
                for ((link, title, content) in toProcess) {
                    yield()
                    val ins = insightsByLink[link]
                    val insightCtx = ins?.let { buildFavoriteInsightContextForPrompt(it, tagToTopic, customTopics) }
                    val prefilled = ins?.reusableOneLineSummaryForFavorite()
                    val result = if (useOnDeviceFav) host.onDeviceTaskQueue.runWithTaskId(
                        ModelSlot.SUMMARY,
                        "收藏一句话+标签",
                        articleTitle = title,
                        articleLink = link,
                        insertAtFront = InferenceEnqueuePolicy.insertAtFront(explicitHoldBack = true),
                    ) { _ ->
                        host.aiRunners.favoriteSummary.generateFavoriteOneLineSummaryAndTags(
                            title,
                            content,
                            apiKey,
                            insightContext = insightCtx,
                            prefilledOneLineSummary = prefilled
                        )
                    } else host.aiRunners.favoriteSummary.generateFavoriteOneLineSummaryAndTags(
                        title,
                        content,
                        apiKey,
                        insightContext = insightCtx,
                        prefilledOneLineSummary = prefilled
                    )
                    result.onSuccess { (summary, tags) ->
                        host.scope.launch(host.exceptionHandler) {
                            val summaryStored = oneLineSummaryForFavoriteStore(prefilled, summary)
                            val normalizedTags = withContext(Dispatchers.IO) { normalizeFavoriteTagsForStore(tags) }
                            host.favoriteAutoSummaryDataStore.set(link, FavoriteAutoSummaryEntry(summaryStored, normalizedTags, System.currentTimeMillis(), FAV_AUTO_FAIL_NONE))
                            host.triggerPreVectorizationAfterFavoriteSummary(setOf(link))
                        }
                    }
                }
            }
        }
    }
}
