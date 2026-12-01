package com.xmankevin.lightspot.data.llm.summary

import android.util.Log
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.disabledActionToast
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.SummaryCache
import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.ForegroundTaskExecutor
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbedding
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.prefs.InboxTriageHomeSnapshot
import com.xmankevin.lightspot.util.time.formatDailyDatePickerLabel
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.util.time.last7DaysDatesYmd
import com.xmankevin.lightspot.util.time.migrateDailySummaryDateLabelToYmd
import com.xmankevin.lightspot.util.time.resolveSummaryContentDateYmd
import com.xmankevin.lightspot.util.time.todayDateYmd
import com.xmankevin.lightspot.util.search.KeywordParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class SummaryCoordinator(
    initialState: SummaryState,
    private val feedItems: () -> List<com.xmankevin.lightspot.data.model.FeedItem>,
    private val favoriteLinks: () -> Set<String>,
    private val aggregatedFavoriteTags: () -> List<String>,
    private val onToast: (String) -> Unit,
    private val feedRepo: FeedRepository,
    private val llmTaskRouter: LlmTaskRouter,
    private val multiSummary: MultiSummaryRunner,
    private val onDeviceTaskQueue: OnDeviceTaskQueue,
    private val deepSeekDataStore: DeepSeekDataStore,
    private val inferenceTaskCoordinator: InferenceTaskCoordinator,
    private val foregroundTaskExecutor: ForegroundTaskExecutor,
    private val inboxTriageDataStore: InboxTriageDataStore,
    private val vectorStore: VectorStore,
    private val onDeviceEmbedding: OnDeviceEmbedding,
    private val checkBalanceAndSync: suspend () -> Boolean,
    /** D2：按任务类型取消端侧队列中的任务，使首页取消与任务列表同步 */
    private val cancelOnDeviceTasksByType: (String) -> Unit = {},
    /** F2：收藏摘要时传入已有一句话+标签，减少 token 与提升质量 */
    private val getExistingFavoriteSummaries: suspend () -> Map<String, FavoriteAutoSummaryEntry> = { emptyMap() },
) {
    /** 摘要域状态唯一所有者；Home 只订阅 [state]，不得再持有另一份 MutableStateFlow。 */
    private val _summary = MutableStateFlow(initialState)
    val state: StateFlow<SummaryState> = _summary.asStateFlow()

    /** 推理任务列表页停止/取消任务后，队列中不再含该类型任务时，对应摘要卡恢复为「生成」状态。 */
    fun releaseLoadingForIdleTaskTypes(runningOrQueuedTypes: Set<String>) {
        _summary.update { cur ->
            var next = cur
            if (!runningOrQueuedTypes.contains("每日简报")) next = next.copy(summaryLoading = false)
            if (!runningOrQueuedTypes.contains("7 天档案")) next = next.copy(weeklySummaryLoading = false)
            if (!runningOrQueuedTypes.contains("收藏摘要")) next = next.copy(favoriteSummaryLoading = false)
            next = next.clearWaitingWhenIdle()
            if (next == cur) cur else next
        }
    }

    var summaryGenerationJob: Job? = null
    var weeklySummaryGenerationJob: Job? = null

    private fun formatSummaryBody(text: String): String =
        DisplayCopyGateway.formatForDisplay(text, DisplayTextKind.Body)

    /** 字段相等则不 copy，避免冷启动/缓存回填把首页摘要卡再重组一帧。 */
    private fun emitSummary(transform: (SummaryState) -> SummaryState) {
        _summary.update { cur ->
            val next = transform(cur).clearWaitingWhenIdle()
            if (next == cur) cur else next
        }
    }

    /** 入队并按队列是否有前序任务标 waiting；云端余额不足时取消任务并返回 null。 */
    private suspend fun beginSelectionTask(kind: MultiSummaryKind, useOnDevice: Boolean): String? {
        val begin = selectionTask.begin(kind.taskType, useOnDevice)
        emitSummary { it.withWaiting(kind, begin.waitingBehindOtherTasks) }
        if (useOnDevice || checkBalanceAndSync()) return begin.taskId
        selectionTask.cancel(begin.taskId)
        return null
    }
    var favoriteSummaryGenerationJob: Job? = null
    private val yesterdayCheckInProgress = AtomicBoolean(false)
    private val selectionTask = SummarySourceSelectionTask(llmTaskRouter, inferenceTaskCoordinator, foregroundTaskExecutor)
    private val sourceItems = SummarySourceItemResolver(feedRepo, vectorStore, onDeviceEmbedding, feedItems, favoriteLinks)

    suspend fun loadSummaryCache(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("SummaryCoordinator.loadSummaryCache") {
        val cached = feedRepo.getCachedSummary() ?: return
        val generatedAt = cached.generatedAt.takeIf { it > 0L }
        val migratedYmd = migrateDailySummaryDateLabelToYmd(cached.dateLabel, generatedAt)
        val effective = if (migratedYmd != null && migratedYmd != cached.dateLabel?.trim()) {
            val updated = cached.copy(dateLabel = migratedYmd)
            feedRepo.saveSummaryCache(updated)
            Log.d(
                "LightSpot/Summary",
                "loadSummaryCache: migrated dateLabel ${cached.dateLabel} -> $migratedYmd",
            )
            updated
        } else {
            cached
        }
        val formatted = formatSummaryBody(effective.text)
        emitSummary { cur ->
            cur.copy(
                dailySummary = formatted,
                summaryForDate = effective.dateLabel,
                summaryGeneratedAt = effective.generatedAt,
                summaryUsedOnDevice = effective.usedOnDevice,
            )
        }
    }

    /** 检查昨天的每日简报，如果未生成则自动生成（异步执行，不影响启动速度） */
    suspend fun checkAndGenerateYesterdaySummary(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("SummaryCoordinator.checkAndGenerateYesterdaySummary") {
        if (!yesterdayCheckInProgress.compareAndSet(false, true)) {
            Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: already in progress, skip")
            return
        }
        try {
            Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: called")
            if (llmTaskRouter.isCapabilityDisabled(AiCapability.MULTI_SUMMARY)) {
                Log.i("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: skip, MULTI_SUMMARY disabled")
                return
            }
            withContext(Dispatchers.IO) {
            val cached = feedRepo.getCachedSummary()
            val yesterdayYmd = last7DaysDatesYmd().getOrNull(1) ?: run {
                val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.time)
            }
            if (cached != null) {
                val contentYmd = resolveSummaryContentDateYmd(
                    cached.dateLabel,
                    cached.generatedAt.takeIf { it > 0L },
                )
                val todayYmd = todayDateYmd()
                if (contentYmd == todayYmd || contentYmd == yesterdayYmd) {
                    Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: skip, contentYmd=$contentYmd")
                    return@withContext
                }
            }
            val triageSnapshot = inboxTriageDataStore.loadHomeBucketsSnapshot()
            var yesterdayItems = feedRepo.getDailySourceItemsForDate(yesterdayYmd, triageSnapshot)
            Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: yesterdayYmd=$yesterdayYmd, yesterdayItems=${yesterdayItems.size}")
            var retries = 0
            while (yesterdayItems.isEmpty() && retries < 2) {
                delay(5000)
                yesterdayItems = feedRepo.getDailySourceItemsForDate(yesterdayYmd, triageSnapshot)
                retries++
                Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: retry#$retries yesterdayItems=${yesterdayItems.size}")
            }
            if (yesterdayItems.isNotEmpty()) {
                val apiKey = deepSeekDataStore.getEffectiveApiKey()
                val useOnDevice = llmTaskRouter.willUseOnDeviceForMultiSummary()
                val canProceed = useOnDevice || (apiKey.isNotBlank() && checkBalanceAndSync())
                Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: apiKeyBlank=${apiKey.isBlank()}, useOnDevice=$useOnDevice")
                if (canProceed) {
                    emitSummary { it.copy(summaryLoading = true, summaryForDate = yesterdayYmd) }
                    val themeTags = aggregatedFavoriteTags()
                    val result = if (useOnDevice) onDeviceTaskQueue.run(ModelSlot.SUMMARY, "每日简报") {
                        multiSummary.generateDailySummary(
                            yesterdayItems,
                            keywords = emptyList(),
                            themeConstraintTags = themeTags,
                            apiKey = apiKey.ifBlank { null }
                        )
                    } else multiSummary.generateDailySummary(
                        yesterdayItems,
                        keywords = emptyList(),
                        themeConstraintTags = themeTags,
                        apiKey = apiKey.ifBlank { null }
                    )
                    result
                        .onSuccess { generation ->
                            val text = generation.text
                            val finalText = appendDailyClosingIfMissing(text, useOnDevice, apiKey)
                            val genTime = System.currentTimeMillis()
                            emitSummary { it.copy(dailySummary = formatSummaryBody(finalText),
                                    summaryLoading = false,
                                    summaryLastFailed = false,
                                    summaryForDate = yesterdayYmd,
                                    summaryGeneratedAt = genTime,
                                    summaryUsedOnDevice = useOnDevice) }
                            feedRepo.saveSummaryCache(
                                SummaryCache(
                                    text = finalText,
                                    dateLabel = yesterdayYmd,
                                    generatedAt = genTime,
                                    usedOnDevice = useOnDevice,
                                    promptVersion = generation.promptVersion,
                                )
                            )
                            Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: generated OK")
                        }
                        .onFailure { e ->
                            if (e !is CancellationException) {
                                emitSummary { it.copy(summaryLoading = false, summaryLastFailed = true) }
                                onToast(DeepSeekCallGuard.failureToUserMessage(e) ?: e.message ?: "昨日简报生成失败")
                            } else {
                                emitSummary { it.copy(summaryLoading = false) }
                            }
                        }
                } else {
                    if (!useOnDevice && apiKey.isBlank()) {
                        onToast("请在设置中配置 API Key 以自动生成昨日简报")
                    }
                    Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: skip generate (apiKey blank or balance fail)")
                }
            } else {
                Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: no yesterdayItems for ymd=$yesterdayYmd")
            }
        }
        } finally {
            yesterdayCheckInProgress.set(false)
        }
    }

    suspend fun loadWeeklySummaryCache(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("SummaryCoordinator.loadWeeklySummaryCache") {
        val cached = feedRepo.getWeeklySummaryCache() ?: return
        val formatted = formatSummaryBody(cached.text)
        val generatedAt = cached.generatedAt.takeIf { t -> t > 0L }
        val dateLabel = cached.dateLabel?.takeIf { lb -> lb.isNotBlank() }
        emitSummary { cur ->
            cur.copy(
                weeklySummary = formatted,
                weeklySummaryGeneratedAt = generatedAt,
                weeklySummaryDateLabel = dateLabel,
                weeklySummaryUsedOnDevice = cached.usedOnDevice,
            )
        }
    }

    suspend fun loadFavoriteSummaryCache(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("SummaryCoordinator.loadFavoriteSummaryCache") {
        val cached = feedRepo.getFavoriteSummaryCache() ?: return
        val formatted = formatSummaryBody(cached.text)
        val generatedAt = cached.generatedAt.takeIf { t -> t > 0L }
        val dateLabel = cached.dateLabel?.takeIf { lb -> lb.isNotBlank() }
        emitSummary { cur ->
            cur.copy(
                favoriteSummary = formatted,
                favoriteSummaryGeneratedAt = generatedAt,
                favoriteSummaryDateLabel = dateLabel,
                favoriteSummaryUsedOnDevice = cached.usedOnDevice,
            )
        }
    }

    fun cancelSummaryGeneration() {
        summaryGenerationJob?.cancel()
        summaryGenerationJob = null
        cancelOnDeviceTasksByType("每日简报")
        emitSummary { it.copy(summaryLoading = false) }
        onToast("已停止新的摘要生成")
    }

    fun cancelWeeklySummaryGeneration() {
        weeklySummaryGenerationJob?.cancel()
        weeklySummaryGenerationJob = null
        cancelOnDeviceTasksByType("7 天档案")
        emitSummary { it.copy(weeklySummaryLoading = false) }
        onToast("已停止新的摘要生成")
    }

    fun cancelFavoriteSummaryGeneration() {
        favoriteSummaryGenerationJob?.cancel()
        favoriteSummaryGenerationJob = null
        cancelOnDeviceTasksByType("收藏摘要")
        emitSummary { it.copy(favoriteSummaryLoading = false) }
        onToast("已停止新的摘要生成")
    }

    /**
     * 每日简报缺少「总结」段时，基于实际内容做一次短重生成补一段真总结（替代旧的硬编码套话兜底）。
     * 端侧走 onDeviceTaskQueue，云端走 MultiSummaryRunner 云分支；补全失败时原样返回，不塞套话。
     */
    private suspend fun appendDailyClosingIfMissing(text: String, useOnDevice: Boolean, apiKey: String): String {
        if (text.contains("总结：")) return text
        val fallback = if (useOnDevice) {
            onDeviceTaskQueue.run(ModelSlot.SUMMARY, "总结补全") {
                multiSummary.generateDailyClosingOnly(text)
            }
        } else {
            multiSummary.generateDailyClosingOnly(text)
        }
        return fallback.getOrNull()?.text?.takeIf { it.isNotBlank() }?.let { "$text\n\n$it" } ?: text
    }

    /** 7 天档案 / 收藏摘要：结尾统一为「未来展望」；联网可用时注入检索结果，否则本地生成展望。 */
    private suspend fun appendOutlookOrSummaryClosing(
        bodyText: String,
        keywords: List<String>,
        items: List<com.xmankevin.lightspot.data.model.FeedItem>,
        useOnDevice: Boolean,
        apiKey: String,
    ): String = MultiSummaryOutlookAppender.appendOutlookClosing(
        bodyText = bodyText,
        keywords = keywords,
        corpusTexts = items.map { "${it.title}\n${it.description}" },
        resolveSearchPrefix = { query -> llmTaskRouter.resolveWebSearchAugmentPrefix(query) },
        generateWebAugmentedOutlook = { text, prefix ->
            if (useOnDevice) {
                onDeviceTaskQueue.run(ModelSlot.SUMMARY, "未来展望补全") {
                    multiSummary.generateWebAugmentedFutureOutlook(text, prefix).map { it.text }
                }
            } else {
                multiSummary.generateWebAugmentedFutureOutlook(text, prefix).map { it.text }
            }
        },
        generateLocalOutlook = { text ->
            if (useOnDevice) {
                onDeviceTaskQueue.run(ModelSlot.SUMMARY, "未来展望补全") {
                    multiSummary.generateFutureOutlookOnly(text).map { it.text }
                }
            } else {
                multiSummary.generateFutureOutlookOnly(text).map { it.text }
            }
        },
    )

    private suspend fun loadTriageSnapshot(): InboxTriageHomeSnapshot? = withContext(Dispatchers.IO) {
        inboxTriageDataStore.loadHomeBucketsSnapshot()
    }

    suspend fun generateWeeklySummary(customTopic: String? = null) {
        if (llmTaskRouter.isCapabilityDisabled(AiCapability.MULTI_SUMMARY)) {
            onToast(AiCapability.MULTI_SUMMARY.disabledActionToast())
            return
        }
        val keywords = KeywordParser.parseToKeywords(customTopic)
        val themeTags = aggregatedFavoriteTags()
        val apiKey = deepSeekDataStore.getEffectiveApiKey()
        val useOnDevice = llmTaskRouter.willUseOnDeviceForMultiSummary()
        if (!useOnDevice && apiKey.isBlank()) {
            onToast("API Key 未配置")
            return
        }
        emitSummary { it.copy(weeklySummaryLoading = true) }
        val selectionTaskId = beginSelectionTask(MultiSummaryKind.WEEKLY, useOnDevice) ?: run {
            emitSummary { it.copy(weeklySummaryLoading = false) }
            return
        }
        try {
            selectionTask.runMultiSummaryForegroundTask(selectionTaskId, { emitSummary { it.withWaiting(MultiSummaryKind.WEEKLY, false) } }) {
        val triageSnapshot = loadTriageSnapshot()
        val items = try {
            selectionTask.runEmbeddingSourceSelection(selectionTaskId, keywords, useOnDevice) { stageRecorder ->
                sourceItems.resolveWeeklySourceItems(keywords, triageSnapshot, stageRecorder)
            }
        } catch (e: CancellationException) {
            selectionTask.cancel(selectionTaskId)
            throw e
        }
        if (items.isEmpty()) {
            selectionTask.cancel(selectionTaskId)
            emitSummary { it.copy(weeklySummaryLoading = false) }
            onToast(if (keywords.isNotEmpty()) "无与主题匹配的近 7 天资讯" else "近 7 天暂无可用资讯，请先刷新首页加载内容")
            return@runMultiSummaryForegroundTask
        }
        val endDateLabel = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val weeklyResult = if (useOnDevice) {
            onDeviceTaskQueue.run(ModelSlot.SUMMARY, "7 天档案", taskIdOverride = selectionTaskId) {
                multiSummary.generateWeeklySummary(
                    items,
                    keywords = keywords,
                    themeConstraintTags = themeTags,
                    apiKey = apiKey.ifBlank { null },
                )
            }
        } else {
            multiSummary.generateWeeklySummary(
                items,
                keywords = keywords,
                themeConstraintTags = themeTags,
                apiKey = apiKey.ifBlank { null },
                taskIdOverride = selectionTaskId,
            )
        }
        weeklyResult
            .onSuccess { generation ->
                val text = generation.text
                val finalText = appendOutlookOrSummaryClosing(text, keywords, items, useOnDevice, apiKey)
                val genTime = System.currentTimeMillis()
                val dateLabel = "截止至 $endDateLabel"
                val topicDisplay = customTopic?.trim()?.takeIf { it.isNotBlank() }?.let { t ->
                    KeywordParser.parseToKeywords(t).joinToString("、").ifBlank { null }
                }
                emitSummary { it.copy(weeklySummary = formatSummaryBody(finalText),
                        weeklySummaryLoading = false,
                        weeklySummaryLastFailed = false,
                        weeklySummaryGeneratedAt = genTime,
                        weeklySummaryDateLabel = dateLabel,
                        lastWeeklySummaryTopic = topicDisplay,
                        weeklySummaryUsedOnDevice = useOnDevice) }
                feedRepo.saveWeeklySummaryCache(
                    SummaryCache(
                        text = finalText,
                        dateLabel = dateLabel,
                        generatedAt = genTime,
                        usedOnDevice = useOnDevice,
                        promptVersion = generation.promptVersion,
                    )
                )
            }
            .onFailure { e ->
                if (e !is CancellationException) {
                    emitSummary { it.copy(weeklySummaryLoading = false, weeklySummaryLastFailed = true) }
                    onToast(DeepSeekCallGuard.failureToUserMessage(e) ?: e.message ?: "周报生成失败")
                } else {
                    emitSummary { it.copy(weeklySummaryLoading = false) }
                }
            }
            }
        } catch (e: CancellationException) {
            selectionTask.cancel(selectionTaskId)
            throw e
        }
    }

    suspend fun generateFavoriteSummary(customTopic: String? = null) {
        if (llmTaskRouter.isCapabilityDisabled(AiCapability.MULTI_SUMMARY)) {
            onToast(AiCapability.MULTI_SUMMARY.disabledActionToast())
            return
        }
        val keywords = KeywordParser.parseToKeywords(customTopic)
        if (keywords.isEmpty()) {
            onToast("请先输入或选择主题/标签")
            return
        }
        val favoriteLinks = favoriteLinks()
        if (favoriteLinks.isEmpty()) {
            onToast("暂无收藏资讯，无法生成摘要")
            return
        }
        val apiKey = deepSeekDataStore.getEffectiveApiKey()
        val useOnDevice = llmTaskRouter.willUseOnDeviceForMultiSummary()
        if (!useOnDevice && apiKey.isBlank()) {
            onToast("API Key 未配置")
            return
        }
        emitSummary { it.copy(favoriteSummaryLoading = true) }
        val themeTags = aggregatedFavoriteTags()
        val selectionTaskId = beginSelectionTask(MultiSummaryKind.FAVORITE, useOnDevice) ?: run {
            emitSummary { it.copy(favoriteSummaryLoading = false) }
            return
        }
        try {
            selectionTask.runMultiSummaryForegroundTask(selectionTaskId, { emitSummary { it.withWaiting(MultiSummaryKind.FAVORITE, false) } }) {
        val items = try {
            selectionTask.runEmbeddingSourceSelection(selectionTaskId, keywords, useOnDevice) { stageRecorder ->
                sourceItems.resolveFavoriteSourceItems(keywords, themeTags, stageRecorder)
            }
        } catch (e: CancellationException) {
            selectionTask.cancel(selectionTaskId)
            throw e
        }
        if (items.isEmpty()) {
            selectionTask.cancel(selectionTaskId)
            emitSummary { it.copy(favoriteSummaryLoading = false) }
            onToast("无与主题匹配的收藏")
            return@runMultiSummaryForegroundTask
        }
        val existingSummaries = getExistingFavoriteSummaries()
        val favSummaryResult = if (useOnDevice) {
            onDeviceTaskQueue.run(ModelSlot.SUMMARY, "收藏摘要", taskIdOverride = selectionTaskId) {
                multiSummary.generateFavoriteSummary(
                    items,
                    keywords = keywords,
                    themeConstraintTags = themeTags,
                    apiKey = apiKey.ifBlank { null },
                    existingSummaries = existingSummaries,
                )
            }
        } else {
            multiSummary.generateFavoriteSummary(
                items,
                keywords = keywords,
                themeConstraintTags = themeTags,
                apiKey = apiKey.ifBlank { null },
                existingSummaries = existingSummaries,
                taskIdOverride = selectionTaskId,
            )
        }
        favSummaryResult
            .onSuccess { generation ->
                val text = generation.text
                val finalText = appendOutlookOrSummaryClosing(text, keywords, items, useOnDevice, apiKey)
                val genTime = System.currentTimeMillis()
                val endDateLabel = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(genTime))
                val dateLabel = "截止至 $endDateLabel"
                emitSummary { it.copy(favoriteSummary = formatSummaryBody(finalText),
                        favoriteSummaryLoading = false,
                        favoriteSummaryLastFailed = false,
                        favoriteSummaryGeneratedAt = genTime,
                        favoriteSummaryDateLabel = dateLabel,
                        favoriteSummaryUsedOnDevice = useOnDevice) }
                feedRepo.saveFavoriteSummaryCache(
                    SummaryCache(
                        text = finalText,
                        dateLabel = dateLabel,
                        generatedAt = genTime,
                        usedOnDevice = useOnDevice,
                        promptVersion = generation.promptVersion,
                    )
                )
            }
            .onFailure { e ->
                if (e !is CancellationException) {
                    emitSummary { it.copy(favoriteSummaryLoading = false, favoriteSummaryLastFailed = true) }
                    onToast(DeepSeekCallGuard.failureToUserMessage(e) ?: e.message ?: "收藏摘要生成失败")
                } else {
                    emitSummary { it.copy(favoriteSummaryLoading = false) }
                }
            }
            }
        } catch (e: CancellationException) {
            selectionTask.cancel(selectionTaskId)
            throw e
        }
    }

    suspend fun generateSummary(customTopic: String? = null, forDateYmd: String? = null) {
        if (llmTaskRouter.isCapabilityDisabled(AiCapability.MULTI_SUMMARY)) {
            onToast(AiCapability.MULTI_SUMMARY.disabledActionToast())
            return
        }
        val dateYmd = forDateYmd?.trim()?.takeIf { it.isNotBlank() } ?: todayDateYmd()
        val keywords = KeywordParser.parseToKeywords(customTopic)
        val themeTags = aggregatedFavoriteTags()
        val apiKey = deepSeekDataStore.getEffectiveApiKey()
        val useOnDevice = llmTaskRouter.willUseOnDeviceForMultiSummary()
        if (!useOnDevice && apiKey.isBlank()) {
            onToast("API Key 未配置")
            return
        }
        emitSummary { it.copy(summaryLoading = true, summaryForDate = dateYmd) }
        val selectionTaskId = beginSelectionTask(MultiSummaryKind.DAILY, useOnDevice) ?: run {
            emitSummary { it.copy(summaryLoading = false) }
            return
        }
        try {
            selectionTask.runMultiSummaryForegroundTask(selectionTaskId, { emitSummary { it.withWaiting(MultiSummaryKind.DAILY, false) } }) {
        val triageSnapshot = loadTriageSnapshot()
        val items = try {
            selectionTask.runEmbeddingSourceSelection(selectionTaskId, keywords, useOnDevice) { stageRecorder ->
                sourceItems.resolveDailySourceItems(dateYmd, keywords, triageSnapshot, stageRecorder)
            }
        } catch (e: CancellationException) {
            selectionTask.cancel(selectionTaskId)
            throw e
        }
        if (items.isEmpty()) {
            selectionTask.cancel(selectionTaskId)
            emitSummary { it.copy(summaryLoading = false) }
            onToast(if (keywords.isNotEmpty()) {
                        "该日（${formatDailyDatePickerLabel(dateYmd)}）无与主题匹配的资讯"
                    } else {
                        "该日（${formatDailyDatePickerLabel(dateYmd)}）暂无可用资讯，请先刷新首页加载内容"
                    })
            return@runMultiSummaryForegroundTask
        }
        val dailyResult = if (useOnDevice) {
            onDeviceTaskQueue.run(ModelSlot.SUMMARY, "每日简报", taskIdOverride = selectionTaskId) {
                multiSummary.generateDailySummary(
                    items,
                    keywords = keywords,
                    themeConstraintTags = themeTags,
                    apiKey = apiKey.ifBlank { null },
                    taskIdOverride = selectionTaskId,
                )
            }
        } else {
            multiSummary.generateDailySummary(
                items,
                keywords = keywords,
                themeConstraintTags = themeTags,
                apiKey = apiKey.ifBlank { null },
                taskIdOverride = selectionTaskId,
            )
        }
        dailyResult
            .onSuccess { generation ->
                val text = generation.text
                val finalText = appendDailyClosingIfMissing(text, useOnDevice, apiKey)
                val genTime = System.currentTimeMillis()
                val topicDisplay = customTopic?.trim()?.takeIf { it.isNotBlank() }?.let { t ->
                    KeywordParser.parseToKeywords(t).joinToString("、").ifBlank { null }
                }
                emitSummary { it.copy(dailySummary = formatSummaryBody(finalText),
                        summaryLoading = false,
                        summaryLastFailed = false,
                        summaryForDate = dateYmd,
                        summaryGeneratedAt = genTime,
                        lastDailySummaryTopic = topicDisplay,
                        summaryUsedOnDevice = useOnDevice) }
                feedRepo.saveSummaryCache(
                    SummaryCache(
                        text = finalText,
                        dateLabel = dateYmd,
                        generatedAt = genTime,
                        usedOnDevice = useOnDevice,
                        promptVersion = generation.promptVersion,
                    )
                )
            }
            .onFailure { e ->
                if (e !is CancellationException) {
                    emitSummary { it.copy(summaryLoading = false, summaryLastFailed = true) }
                    onToast(DeepSeekCallGuard.failureToUserMessage(e) ?: e.message ?: "每日简报生成失败")
                } else {
                    emitSummary { it.copy(summaryLoading = false) }
                }
            }
            }
        } catch (e: CancellationException) {
            selectionTask.cancel(selectionTaskId)
            throw e
        }
    }

    fun startWeeklySummary(
        scope: kotlinx.coroutines.CoroutineScope,
        handler: kotlinx.coroutines.CoroutineExceptionHandler,
        customTopic: String? = null,
    ) {
        weeklySummaryGenerationJob?.cancel()
        weeklySummaryGenerationJob = scope.launch(handler) { generateWeeklySummary(customTopic) }
    }
    fun startFavoriteSummary(
        scope: kotlinx.coroutines.CoroutineScope,
        handler: kotlinx.coroutines.CoroutineExceptionHandler,
        customTopic: String? = null,
    ) {
        favoriteSummaryGenerationJob?.cancel()
        favoriteSummaryGenerationJob = scope.launch(handler) { generateFavoriteSummary(customTopic) }
    }
    fun startDailySummary(
        scope: kotlinx.coroutines.CoroutineScope,
        handler: kotlinx.coroutines.CoroutineExceptionHandler,
        customTopic: String? = null,
        forDateYmd: String? = null,
    ) {
        summaryGenerationJob?.cancel()
        summaryGenerationJob = scope.launch(handler) { generateSummary(customTopic, forDateYmd) }
    }
}
