package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.core.motion.ArticleTransitionTiming
import android.os.SystemClock
import com.xmankevin.lightspot.data.llm.translate.canonicalTranslationOrNull
import com.xmankevin.lightspot.data.llm.translate.translatedBodyToHtml
import com.xmankevin.lightspot.data.insight.article.ArticleReadingSessionTracker
import com.xmankevin.lightspot.data.insight.article.ArticleReadingSessionSnapshot
import com.xmankevin.lightspot.data.insight.article.articleBlocksPlainTextCharCount
import com.xmankevin.lightspot.data.insight.profile.buildPeerMatchTextForReadingFact
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
import com.xmankevin.lightspot.data.prefs.ArticleOpenObservability
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.FAV_AUTO_FAIL_EMPTY_OUTPUT
import com.xmankevin.lightspot.data.prefs.FAV_AUTO_FAIL_NONE
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.NativeArticleDataStore
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import com.xmankevin.lightspot.data.prefs.SearchHistoryDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalTitleInListDataStore
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.article.pdf.ArticlePdfDocumentStore
import com.xmankevin.lightspot.data.article.pdf.PdfArticleRepository
import com.xmankevin.lightspot.data.article.pdf.launchArticleFileBody
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import kotlinx.coroutines.yield
import com.xmankevin.lightspot.data.llm.aisearch.SearchState

class ArticleSessionCoordinator(
    internal val host: ArticleSessionHost,
    private val translatedDisplayCopy: TranslatedDisplayCopyResolver,
    private val searchState: StateFlow<SearchState>,
    internal val _session: ArticleSessionStateWriter,
    private val feedRepo: FeedRepository,
    private val onDeviceTaskQueue: OnDeviceTaskQueue,
    private val deepSeekDataStore: DeepSeekDataStore,
    private val readLinksDataStore: ReadLinksDataStore,
    internal val showOriginalDataStore: ShowOriginalDataStore,
    internal val showOriginalTitleInListDataStore: ShowOriginalTitleInListDataStore,
    private val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    private val searchHistoryDataStore: SearchHistoryDataStore,
    private val checkBalanceAndSync: suspend () -> Boolean,
    internal val runSilentAutoSummaryIfNeeded: (String, bypassCooldown: Boolean) -> Job?,
    internal val reloadArticleFromNetwork: suspend (FeedItem) -> FeedRepository.ArticleReloadOutcome =
        { item -> feedRepo.reloadArticleFromNetwork(item) },
    internal val isNetworkAvailable: () -> Boolean,
    private val nativeArticleDataStore: NativeArticleDataStore,
    private val articleDetailSnapshotRepository: ArticleDetailSnapshotRepository,
    private val readLaterDataStore: ReadLaterDataStore,
    private val articleContentEngine: ArticleContentEngine,
    private val appScope: CoroutineScope,
    private val appContext: android.content.Context,
    private val appendReadingFacts: suspend (ArticleReadingSessionSnapshot, Set<String>) -> Unit,
    private val setArticleOpenForPreVectorization: (Boolean) -> Unit,
    private val pdfRepository: PdfArticleRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val activePdfTranslation: (String) -> Job? = { null },
) {
    var translationJob: Job? = null
    var closeArticleJob: Job? = null
    private var fileBodyJob: Job? = null
    private val closeAnimation = ArticleCloseAnimationGate()

    /** 文件正文面的唯一入口：打开文章与补全文都走这里，同一篇不重复下载。 */
    @Synchronized
    fun openArticleFileBody(link: String, kind: ArticleFileKind) {
        val current = _session.value.article
        if (current.selectedArticle?.link != link || current.isArticleClosing) return
        val pdfInFlightOrReady = fileBodyJob?.isActive == true || current.fileBody is ArticleFileBody.PdfReady
        if (kind == ArticleFileKind.PDF && pdfInFlightOrReady) return
        fileBodyJob?.cancel()
        fileBodyJob = launchArticleFileBody(appScope, ioDispatcher, appContext, _session, link, kind, pdfRepository, activePdfTranslation) {
            showOriginalDataStore.getShowOriginal(link) == true
        }
    }

    fun onCloseAnimationFinished() {
        _session.update { it.copy(article = it.article.copy(selectionBorderReleased = true)) }
        closeAnimation.finish()
    }
    private var pendingReadingFactsFlush: Pair<ArticleReadingSessionSnapshot, Set<String>>? = null
    internal var openArticleHeavyIOJob: Job? = null
    private var lastOpenedArticleLink: String? = null
    private var lastOpenedArticleTime: Long = 0L
    /** 用户关页时译文仍在跑：阻止翻译完成后的迟到 openArticle 在资讯 Tab 子级 pane 自动弹回该篇。 */
    private var suppressReopenAfterTranslationDismissLink: String? = null

    fun shouldBlockReopenAfterTranslationDismiss(link: String): Boolean =
        ArticleSessionCoordinator.shouldBlockReopenAfterTranslationDismiss(
            link, suppressReopenAfterTranslationDismissLink,
            _session.value.article.selectedArticle == null, _session.value.article.isArticleClosing,
        )

    fun shouldBlockOpenArticle(
        link: String,
        intent: com.xmankevin.lightspot.data.article.OpenArticleIntent,
    ): Boolean = com.xmankevin.lightspot.data.article.shouldBlockAutomaticArticleOpen(
        intent = intent,
        suppressLinkMatches = link == suppressReopenAfterTranslationDismissLink,
        hasSelectedArticle = _session.value.article.selectedArticle != null,
        isArticleClosing = _session.value.article.isArticleClosing,
    )

    fun clearSuppressReopenAfterTranslationDismiss() {
        suppressReopenAfterTranslationDismissLink = null
    }

    fun onTranslationFinishedForLink(link: String) {
        if (ArticleSessionCoordinator.shouldClearSuppressOnTranslationFinished(suppressReopenAfterTranslationDismissLink, link)) {
            suppressReopenAfterTranslationDismissLink = null
        }
    }

    /** 转场 idle 前仅暂存正文块；由 [commitStagedArticleBlocks] 在转场 idle 后首帧提交。 */
    private var stagedArticleOpen: StagedArticleOpenPayload? = null
    // 冷磁盘上转场可能先结束。记下同一篇的放行信号，不依赖正文块发生变化再触发一次。
    private var postOpenRequestedFor: String? = null

    /**
     * Opens an article. Manages state updates, cached data loading, and HTML generation.
     *
     * @param item The feed item to open
     * @param isDark Whether dark mode is active
     * @param launchIO A function to launch background IO work on viewModelScope
     * @param launchDefault A function to launch background Default work on viewModelScope
     */
    suspend fun openArticle(
        item: FeedItem,
        isDark: Boolean,
        presentationTab: Int = com.xmankevin.lightspot.data.article.ArticlePresentationTab.HOME,
        intent: com.xmankevin.lightspot.data.article.OpenArticleIntent =
            com.xmankevin.lightspot.data.article.OpenArticleIntent.User,
        launchIO: (suspend () -> Unit) -> Unit,
        launchDefault: (suspend () -> Unit) -> Job,
    ) {
        val now = System.currentTimeMillis()
        val selectedNull = _session.value.article.selectedArticle == null
        val debounceHit = item.link == lastOpenedArticleLink && now - lastOpenedArticleTime < 500
        if (debounceHit &&
            !(intent == com.xmankevin.lightspot.data.article.OpenArticleIntent.User && selectedNull)
        ) {
            return
        }
        ArticleOpenObservability.recordOpenAttempt()
        val totalCookie = com.xmankevin.lightspot.util.perf.PerfTrace.asyncBegin("Article.openArticle.total")
        com.xmankevin.lightspot.util.perf.PerfTrace.section("Article.openArticle.entry") {
            // 文章页进入动画 + 正文首帧排版较重，延长 boost 覆盖进入动画与首帧，减轻掉帧
            // 资讯正文：高通 perfLock 扩展 hint + ColorOS slideSceneBegin(1000)；超时自动 onNavigationEnd
            com.xmankevin.lightspot.util.perf.NavigationPerfBooster.onNavigationStart(
                boostDurationMs = 2200,
                articleContentTransition = true,
            )
        }
        // 仅在进场转场窗内让后台预向量化（及其它后台重任务）让路；转场结束进入稳定阅读态后立即恢复，
        // 避免用户长时间停留文章页时后台预向量化无法推进。不使用整段「文章打开」状态作为暂停条件。
        host.setUiPerformanceProtected(true)
        lastOpenedArticleLink = item.link
        lastOpenedArticleTime = now
        val articleOpenUptimeMs = SystemClock.uptimeMillis()
        val current = _session.value
        searchState.value.takeIf { it.isSearchMode }?.searchQuery?.trim()?.takeIf { it.isNotBlank() }?.let { q ->
            launchIO { searchHistoryDataStore.add(q) }
        }
        // 非用户路径：关页中同链早退，避免迟到 restore / 栈同步把 isArticleClosing 清掉后 duplicate。
        // 用户点卡：abort 后退场并重新打开。
        val wasClosingSameLink =
            current.article.isArticleClosing && current.article.selectedArticle?.link == item.link
        if (wasClosingSameLink &&
            intent != com.xmankevin.lightspot.data.article.OpenArticleIntent.User
        ) {
            ArticleOpenObservability.recordDuplicateSkip()
            ArticleOpenObservability.recordOpenCompleted(
                totalMs = SystemClock.uptimeMillis() - articleOpenUptimeMs,
                earlyIoMs = 0L,
            )
            com.xmankevin.lightspot.util.perf.PerfTrace.asyncEnd("Article.openArticle.total", totalCookie)
            return
        }
        // 取消待处理的关闭动画作业（须同步清 isArticleClosing，否则底层误拦触摸）
        abortArticleCloseJob()
        if (!wasClosingSameLink &&
            current.article.selectedArticle?.link == item.link &&
            !current.article.isArticleClosing
        ) {
            lastOpenedArticleLink = item.link
            lastOpenedArticleTime = now
            ArticleOpenObservability.recordDuplicateSkip()
            ArticleOpenObservability.recordOpenCompleted(
                totalMs = SystemClock.uptimeMillis() - articleOpenUptimeMs,
                earlyIoMs = 0L,
            )
            com.xmankevin.lightspot.util.perf.PerfTrace.asyncEnd("Article.openArticle.total", totalCookie)
            return
        }
        // 重复打开同一篇会在上面直接返回，不能清掉仍在读的这一篇的暂存或请求。
        stagedArticleOpen = null
        stagedArticleOpenPostWork = null
        postOpenRequestedFor = null
        openArticleHeavyIOJob?.cancel()
        val isFavorited = host.favoriteLinks.contains(item.link)
        // 零等待首帧：先让 MainActivity AnimatedVisibility 立刻进入横向滑入，再跑磁盘 IO。
        // 否则 earlyIO 结束才 set selectedArticle，用户只能看到转场后半段、卡片回弹与滑入叠在同一 busy 窗口易掉帧。
        val memTrans = current.article.itemTranslations[item.link]
        // 首帧正文态只读「正文偏好」内存水合 map（ShowOriginalDataStore）；禁止读列表标题偏好 map——
        // 它会被关闭时的瞬态回写污染，曾导致已译文章反复「先原文后译文」。
        val rememberedShowOriginalInMemory = current.article.itemBodyShowOriginal[item.link]
        // 列表展示结论（DCS，与列表卡片同源）：内存译文未水合时，首帧标题/译文态与列表所见对齐，
        // 禁止默认回退原文标题（冷启动 itemTranslations 未水合时曾先闪原文标题）。
        val listDisplayTitle = host.formattedTitle(item.link)
        val listShowingTranslatedTitle = !listDisplayTitle.isNullOrBlank() &&
            listDisplayTitle != com.xmankevin.lightspot.util.display.DisplayCopyGateway.formatForDisplay(
                item.title,
                com.xmankevin.lightspot.util.display.DisplayTextKind.Title,
            )
        android.util.Log.i(
            "LightSpot/ArticleOpen",
            "openArticle firstFrameState link=${item.link} memTrans=${memTrans != null} " +
                "memBodyLen=${memTrans?.translatedBody?.length ?: -1} remembered=$rememberedShowOriginalInMemory " +
                "listTranslated=$listShowingTranslatedTitle",
        )
        // 勿在首次 navigate 前 await Default 上的 normalizeFromHtml：会推迟 selectedArticle 提交，点击→滑入体感迟滞。
        // 正文语言还没确定时由进场占位等待，避免原文冒充译文，也不把本地解析当成网络加载。
        val pendingMemTranslatedBlocks =
            memTrans != null &&
                memTrans.translatedBody.isNotBlank() &&
                !(rememberedShowOriginalInMemory ?: false)
        // 换篇/重新打开：清空「正文已展示」记忆，确保本次进入仍按转场门控错峰挂载（旋转重挂载不会走到此处）。
        host.resetHeavyContentGateMemory()
        val inPlaceArticleSwitch = shouldTreatAsInPlaceSwitch(
            prevSelectedLink = current.article.selectedArticle?.link,
            isClosing = current.article.isArticleClosing,
            newLink = item.link,
        )
        com.xmankevin.lightspot.util.perf.PerfTrace.begin("Article.openArticle.instantNavigateCommit")
        fileBodyJob?.cancel()
        fileBodyJob = null
        _session.update {
            it.copy(
                    article = it.article.copy(
                    selectedArticle = item,
                    presentationTab = presentationTab,
                    navigateToArticle = false,
                    isArticleClosing = false,
                    selectionBorderReleased = false,
                    inPlaceArticleSwitch = inPlaceArticleSwitch,
                    isArticleReloading = false,
                    preloadedBlocks = null,
                    preloadedBlocksIsFullText = false,
                    openingBodyCachePending = true,
                    preloadedBlocksSettled = false,
                    bodyLoadFailed = false,
                    wafUnlockInProgress = false,
                    wafUnlockDeadlineUptimeMs = null,
                    wafUnlockClientRender = false,
                    preloadedNativeArticleEnabled = null,
                    currentArticleAutoSummary = null,
                    preloadedTranslatedBlocks = null,
                    suppressHeavyContentOverlayHoldForSnapshot = false,
                    fileBody = null,
                    // 无内存译文：须等磁盘 IO 合并后再展示正文。有内存译文且要展示译文正文：异步生成块期间保持 false，避免原文块冒充译文。
                    translationHydratedFromDisk = !pendingMemTranslatedBlocks && memTrans != null,
                ),
                    translation = it.translation.copy(
                    forLink = item.link,
                    translatedTitle = memTrans?.translatedTitle.orEmpty().ifBlank {
                        // 列表在显示译文标题：首帧标题与列表所见一致。
                        if (listShowingTranslatedTitle) listDisplayTitle.orEmpty() else ""
                    },
                    translatedBody = memTrans?.translatedBody.orEmpty(),
                    showOriginal = when {
                        memTrans == null -> !listShowingTranslatedTitle
                        rememberedShowOriginalInMemory != null -> rememberedShowOriginalInMemory
                        else -> false
                    },
                    isTranslating = false,
                    translationPartial = memTrans?.partialSuccess == true,
                ),
                )
            }
        com.xmankevin.lightspot.util.perf.PerfTrace.end()
        val directPdf = ArticleWafUnlockPolicy.isPdfArticleUrl(item.link)
        if (directPdf) openArticleFileBody(item.link, ArticleFileKind.PDF)
        var earlyTranslation: TranslationCacheEntry? = null
        var earlyShowOriginal: Boolean? = null
        var earlyBlocks: Pair<List<ArticleBlock>, Boolean>? = null
        var earlyNativeEnabled = true
        var earlyAutoSummary: FavoriteAutoSummaryEntry? = null
        var suppressHeavyContentOverlayHoldForSnapshot = false
        val earlyIoStartUptimeMs = SystemClock.uptimeMillis()
        val earlyIoCookie = com.xmankevin.lightspot.util.perf.PerfTrace.asyncBegin("Article.openArticle.earlyIO")
        val memTransForEarlyBlocks = memTrans
        var memTranslatedEarly: List<ArticleBlock>? = null
        // 早期读取失败按无缓存继续，后面照常清掉开篇等待，交给页面读取与全文请求，不能停在空白的进场等待。
        com.xmankevin.lightspot.util.coroutines.runCatchingCancellable { coroutineScope {
            // 无后缀链接也可能已缓存原件。与正文 IO 并行，在结束开篇静默期前同步占住文件正文面。
            if (!directPdf) launch {
                if (ArticlePdfDocumentStore.isCached(appContext, item.link, ioDispatcher)) {
                    openArticleFileBody(item.link, ArticleFileKind.PDF)
                }
            }
            val memTranslatedEarlyDeferred = async(Dispatchers.Default) {
                if (!pendingMemTranslatedBlocks) return@async null
                ArticleContentNormalizer.normalizeFromHtml(
                    translatedBodyToHtml(memTransForEarlyBlocks.translatedBody),
                    item.link,
                ).blocks.takeIf { it.isNotEmpty() }
            }
            withContext(ioDispatcher) {
                coroutineScope {
                    val t = async { feedRepo.getTranslationCache(item.link) }
                    val s = async { showOriginalDataStore.getShowOriginal(item.link) }
                    val b = async {
                        feedRepo.getArticleBlockCache(item.link)?.let {
                            item.readableCachedBody(it.blockVersion, it.blockJson, it.isFullTextVersion)
                        }
                    }
                    val n = async { nativeArticleDataStore.isNativeArticleEnabled() }
                    val a = async { if (isFavorited) favoriteAutoSummaryDataStore.get(item.link) else null }
                    val z = async { com.xmankevin.lightspot.util.coroutines.runCatchingCancellable { articleDetailSnapshotRepository.read(item.link) }.getOrNull() }
                    earlyTranslation = canonicalTranslationOrNull(t.await())
                    earlyShowOriginal = s.await()
                    val blockCacheBlocks = b.await()
                    ArticleOpenObservability.recordBlockCacheHit(blockCacheBlocks != null)
                    earlyBlocks = blockCacheBlocks
                    earlyNativeEnabled = n.await()
                    earlyAutoSummary = a.await()
                    val snap = z.await()
                    val snapBlocks = snap?.let { item.readableCachedBody(it.blockVersion, it.blockJson, it.isFullTextVersion) }
                    when {
                        snapBlocks != null -> {
                            ArticleOpenObservability.recordSnapshotOutcome(
                                ArticleOpenObservability.SnapshotOutcome.HIT_BLOCKS,
                            )
                            if (snapBlocks.second || blockCacheBlocks?.second != true) earlyBlocks = snapBlocks
                            suppressHeavyContentOverlayHoldForSnapshot = true
                        }
                        snap != null -> {
                            ArticleOpenObservability.recordSnapshotOutcome(
                                ArticleOpenObservability.SnapshotOutcome.PRESENT_NO_BLOCKS,
                            )
                        }
                        else -> {
                            ArticleOpenObservability.recordSnapshotOutcome(
                                ArticleOpenObservability.SnapshotOutcome.MISS,
                            )
                        }
                    }
                    if (earlyTranslation == null && snap?.hasTranslation == true && snap.translatedBody.isNotBlank()) {
                        android.util.Log.i(
                            "LightSpot/Translate",
                            "openArticle: ignore stale snapshot translation link=${item.link}",
                        )
                    }
                    if (earlyShowOriginal == null) {
                        earlyShowOriginal = snap?.showOriginal
                    }
                    if (earlyAutoSummary == null && isFavorited) {
                        val ol = snap?.favoriteOneLine.orEmpty()
                        if (ol.isNotBlank() && snap != null) {
                            earlyAutoSummary = FavoriteAutoSummaryEntry(
                                oneLineSummary = ol,
                                tags = snap.favoriteTags,
                                generatedAt = snap.updatedAt,
                                lastFailureType = FAV_AUTO_FAIL_NONE,
                            )
                        }
                    }
                    earlyBlocks = item.preferRicherRssBody(earlyBlocks, feedRepo)
                }
            }
            memTranslatedEarly = memTranslatedEarlyDeferred.await()
        } }.onFailure { android.util.Log.w("LightSpot/ArticleOpen", "early body read failed: ${it.javaClass.simpleName}") }
        val earlyIoMs = SystemClock.uptimeMillis() - earlyIoStartUptimeMs
        com.xmankevin.lightspot.util.perf.PerfTrace.asyncEnd("Article.openArticle.earlyIO", earlyIoCookie)
        if (com.xmankevin.lightspot.BuildConfig.DEBUG) {
            android.util.Log.d(
                "LightSpot/ArticleOpen",
                "openArticle earlyIO=${earlyIoMs}ms link=${item.link.takeLast(48)} " +
                    "blocks=${earlyBlocks?.first?.size ?: 0} fav=$isFavorited",
            )
        }
        // 稍后阅读：进资讯页并完成转场 + 重正文门控后再 archive，列表才隐藏卡片/重排，避免与 slide 进页叠帧卡顿。
        launchIO {
            delay(readLaterArchiveDeferAfterArticleEnterMs(suppressHeavyContentOverlayHoldForSnapshot))
            if (_session.value.article.selectedArticle?.link != item.link) return@launchIO
            val existing = readLaterDataStore.getAll()[item.link]
            if (existing != null && !existing.archived) {
                readLaterDataStore.archive(item.link, archived = true)
            }
        }
        // 磁盘无译文时不得用内存 map 回灌（清理译文缓存后 itemTranslations/快照会落后于分片库）。
        val effectiveEarly = earlyTranslation
        val displayEarlyBlocks = com.xmankevin.lightspot.util.coroutines.runCatchingCancellable {
            withContext(ioDispatcher) {
                resolveDisplayBlocksForUi(feedRepo, item.link, earlyBlocks?.first)
                    ?.takeIf { ArticleBodyReadabilityPolicy.hasContent(it, item.title) }
            }
        }.onFailure { android.util.Log.w("LightSpot/ArticleOpen", "early display blocks failed: ${it.javaClass.simpleName}") }
            .getOrNull()
        val resolvedShowOriginal = if (effectiveEarly != null) earlyShowOriginal ?: false else true
        val preloadedTranslatedBlocks: List<ArticleBlock>? = when {
            effectiveEarly != null &&
                effectiveEarly.translatedBody.isNotBlank() &&
                !resolvedShowOriginal -> com.xmankevin.lightspot.util.coroutines.runCatchingCancellable {
                withContext(ioDispatcher) {
                    val sidecar = feedRepo.getArticleDisplayCopySidecarEntry(item.link)
                    translatedDisplayCopy.resolveForUi(
                        link = item.link,
                        translatedBody = effectiveEarly.translatedBody,
                        originalBlocks = displayEarlyBlocks ?: earlyBlocks?.first,
                        sidecarEntry = sidecar,
                        persist = { json, fp ->
                            feedRepo.saveArticleTranslatedDisplayCopy(item.link, json, fp)
                        },
                    ).takeIf { it.isNotEmpty() }
                }
            }.onFailure { android.util.Log.w("LightSpot/ArticleOpen", "early translated blocks failed: ${it.javaClass.simpleName}") }
                .getOrNull()
            memTranslatedEarly != null -> memTranslatedEarly
            else -> null
        }
        if (effectiveEarly != null) {
            com.xmankevin.lightspot.util.coroutines.runCatchingCancellable {
                withContext(ioDispatcher) {
                    showOriginalTitleInListDataStore.setShowOriginalTitleInList(item.link, resolvedShowOriginal)
                    FeedDisplayCopySidecarSync.persistFromFeedItem(
                        feedRepo.feedDisplayCopySidecarStore(),
                        item,
                        translatedTitle = effectiveEarly.translatedTitle,
                    )
                }
            }.onFailure { android.util.Log.w("LightSpot/ArticleOpen", "early title prefs write failed: ${it.javaClass.simpleName}") }
        }
        // 转场期间仅合并译文/顶栏所需轻量态；正文块暂存，转场 idle 后由 ArticleScreen 分阶段提交与挂载。
        com.xmankevin.lightspot.util.perf.PerfTrace.begin("Article.openArticle.postEarlyIoTranslationMerge")
        _session.update { st ->
            if (st.article.selectedArticle?.link != item.link) return@update st
            val mergedTranslations = if (effectiveEarly != null) {
                st.article.itemTranslations + (item.link to effectiveEarly)
            } else {
                st.article.itemTranslations
            }
            val translationMerge = if (effectiveEarly != null) {
                st.translation.copy(
                    forLink = item.link,
                    translatedTitle = effectiveEarly.translatedTitle,
                    translatedBody = effectiveEarly.translatedBody,
                    showOriginal = earlyShowOriginal ?: false,
                    isTranslating = false,
                    translationPartial = effectiveEarly.partialSuccess,
                    translationFailed = false,
                )
            } else if (st.translation.isTranslating) {
                st.translation
            } else {
                android.util.Log.w(
                    "LightSpot/ArticleOpen",
                    "translation reset by postEarlyIoMerge effectiveEarlyNull link=${item.link}",
                )
                st.translation.copy(
                    translatedTitle = "",
                    translatedBody = "",
                    showOriginal = true,
                    isTranslating = false,
                    translationPartial = false,
                )
            }
            st.copy(
                article = st.article.copy(
                    itemTranslations = mergedTranslations,
                    itemTitleShowOriginal = if (effectiveEarly != null) {
                        st.article.itemTitleShowOriginal + (item.link to resolvedShowOriginal)
                    } else {
                        st.article.itemTitleShowOriginal
                    },
                    itemBodyShowOriginal = if (effectiveEarly != null) {
                        st.article.itemBodyShowOriginal + (item.link to resolvedShowOriginal)
                    } else {
                        st.article.itemBodyShowOriginal
                    },
                    translationHydratedFromDisk = true,
                    openingBodyCachePending = displayEarlyBlocks != null || !preloadedTranslatedBlocks.isNullOrEmpty(),
                    suppressHeavyContentOverlayHoldForSnapshot = suppressHeavyContentOverlayHoldForSnapshot,
                ),
                translation = translationMerge,
            )
        }
        com.xmankevin.lightspot.util.perf.PerfTrace.end()
        val staged = StagedArticleOpenPayload(
            link = item.link,
            displayBlocks = displayEarlyBlocks,
            isFullTextVersion = earlyBlocks?.second == true && displayEarlyBlocks != null,
            nativeEnabled = earlyNativeEnabled,
            autoSummary = earlyAutoSummary,
            preloadedTranslatedBlocks = preloadedTranslatedBlocks,
            suppressSnapshotFastPath = suppressHeavyContentOverlayHoldForSnapshot,
            effectiveEarlyTranslation = effectiveEarly,
            earlyShowOriginal = earlyShowOriginal,
            feedItem = item,
            rawBlocksForFullText = earlyBlocks?.first.orEmpty(),
        )
        val stillOpenForItem = _session.value.article.selectedArticle?.link == item.link &&
            !_session.value.article.isArticleClosing
        if (stillOpenForItem) {
            if (inPlaceArticleSwitch || postOpenRequestedFor == item.link) {
                applyStagedArticleOpenPayload(staged)
                schedulePostOpenArticleWork(staged, launchDefault, articleOpenUptimeMs, isFavorited)
            } else {
                stagedArticleOpen = staged
            }
        }
        scheduleUiPerformanceProtectionRelease(
            launchDefault = launchDefault,
            fastSnapshotPath = suppressHeavyContentOverlayHoldForSnapshot,
            inPlaceArticleSwitch = inPlaceArticleSwitch,
        )
        ArticleOpenObservability.recordOpenCompleted(
            totalMs = SystemClock.uptimeMillis() - articleOpenUptimeMs,
            earlyIoMs = earlyIoMs,
        )
        com.xmankevin.lightspot.util.perf.PerfTrace.asyncEnd("Article.openArticle.total", totalCookie)
        yield()
        launchIO {
            delay(readLaterArchiveDeferAfterArticleEnterMs(suppressHeavyContentOverlayHoldForSnapshot))
            if (_session.value.article.selectedArticle?.link != item.link) return@launchIO
            if (item.link !in host.readLinks) {
                readLinksDataStore.addRead(item.link)
            }
        }
    }
    /** blocks 已提交、待启动 idle 后全文抓取等重任务。 */
    private var stagedArticleOpenPostWork: StagedArticleOpenPayload? = null
    /**
     * 转场 idle 后首帧：仅将暂存正文块写入 state，不与 LazyColumn 首 measure 同帧。
     */
    fun commitStagedArticleBlocks(link: String): Boolean {
        if (stagedArticleOpenPostWork?.link == link) return true
        val staged = stagedArticleOpen?.takeIf { it.link == link } ?: return false
        stagedArticleOpen = null
        applyStagedArticleOpenPayload(staged)
        stagedArticleOpenPostWork = staged
        return true
    }
    /** blocks 提交后启动 idle 全文抓取、收藏摘要等后台任务（可与 UI 挂载并行）。 */
    fun startStagedArticlePostOpenWork(
        link: String,
        launchDefault: (suspend () -> Unit) -> Job,
    ): Boolean {
        if (_session.value.article.selectedArticle?.link == link) postOpenRequestedFor = link
        val staged = stagedArticleOpenPostWork?.takeIf { it.link == link } ?: return false
        stagedArticleOpenPostWork = null
        schedulePostOpenArticleWork(
            staged = staged,
            launchDefault = launchDefault,
            articleOpenUptimeMs = SystemClock.uptimeMillis(),
            isFavorited = host.favoriteLinks.contains(link),
        )
        return true
    }
    private fun startReadingSessionForItem(item: FeedItem, blocks: List<ArticleBlock>?) {
        val wordCount = if (blocks != null && blocks.isNotEmpty()) {
            articleBlocksPlainTextCharCount(blocks)
        } else {
            item.description.length.coerceAtLeast(item.title.length)
        }
        ArticleReadingSessionTracker.startSession(
            link = item.link,
            title = item.title,
            source = item.source,
            wordCount = wordCount,
            peerMatchText = buildPeerMatchTextForReadingFact(item.title, item.description),
        )
    }
    private fun applyStagedArticleOpenPayload(staged: StagedArticleOpenPayload) {
        startReadingSessionForItem(staged.feedItem, staged.displayBlocks)
        _session.update { st ->
            if (st.article.selectedArticle?.link != staged.link) return@update st
            val effectiveEarly = staged.effectiveEarlyTranslation
            val mergedTranslations = if (effectiveEarly != null) {
                st.article.itemTranslations + (staged.link to effectiveEarly)
            } else {
                st.article.itemTranslations
            }
            val existing = st.article.preloadedBlocks
            val existingComplete = isCompleteFullBody(existing, st.article.preloadedBlocksIsFullText, st.article.selectedArticle.title)
            val stagedComplete = isCompleteFullBody(staged.displayBlocks, staged.isFullTextVersion, staged.feedItem.title)
            st.copy(
                article = st.article.copy(
                    preloadedBlocks = if (existingComplete) existing else staged.displayBlocks,
                    preloadedBlocksIsFullText = existingComplete || stagedComplete,
                    preloadedNativeArticleEnabled = staged.nativeEnabled,
                    currentArticleAutoSummary = st.article.currentArticleAutoSummary ?: staged.autoSummary,
                    itemTranslations = mergedTranslations,
                    selectedArticleWasReadBeforeOpen = staged.link in host.readLinks,
                    preloadedTranslatedBlocks = staged.preloadedTranslatedBlocks,
                    openingBodyCachePending = false,
                    preloadedBlocksSettled = existingComplete || stagedComplete || st.article.fileBody != null,
                    suppressHeavyContentOverlayHoldForSnapshot = staged.suppressSnapshotFastPath,
                    translationHydratedFromDisk = true,
                ),
            )
        }
        staged.displayBlocks?.takeIf { it.isNotEmpty() }?.let {
            ArticleReadingSessionTracker.updateWordCount(articleBlocksPlainTextCharCount(it))
        }
    }
    private fun scheduleUiPerformanceProtectionRelease(
        launchDefault: (suspend () -> Unit) -> Job,
        fastSnapshotPath: Boolean,
        inPlaceArticleSwitch: Boolean,
    ) {
        val releaseDelayMs = if (inPlaceArticleSwitch) {
            ArticleTransitionTiming.DETAIL_TRANSITION_DURATION_MS.toLong() + 200L
        } else {
            readLaterArchiveDeferAfterArticleEnterMs(fastSnapshotPath)
        }
        launchDefault {
            delay(releaseDelayMs)
            if (!_session.value.article.isArticleClosing) {
                host.setUiPerformanceProtected(false)
            }
        }
    }

    private fun schedulePostOpenArticleWork(
        staged: StagedArticleOpenPayload,
        launchDefault: (suspend () -> Unit) -> Job,
        articleOpenUptimeMs: Long,
        isFavorited: Boolean,
    ) {
        openArticleHeavyIOJob?.cancel()
        openArticleHeavyIOJob = launchDefault {
            val item = staged.feedItem
            if (_session.value.article.preloadedBlocks?.let { ArticleWafUnlockPolicy.isCompleteDisplayedBody(it, item.title) } != true &&
                _session.value.article.fileBody == null &&
                ArticleEnterIdleCommitGate.shouldCommitMerge(
                    stateLink = _session.value.article.selectedArticle?.link,
                    targetLink = item.link,
                    isArticleClosing = _session.value.article.isArticleClosing,
                )
            ) {
                val result = com.xmankevin.lightspot.util.coroutines.runCatchingCancellable {
                    resolveOpenBody(staged)
                }.onFailure { android.util.Log.w("LightSpot/ArticleOpen", "open body failed", it) }
                _session.update { st ->
                    if (st.article.selectedArticle?.link != item.link || st.article.isArticleClosing ||
                        st.article.isArticleReloading || st.article.fileBody != null
                    ) return@update st
                    st.copy(article = st.article.copy(
                        preloadedBlocksSettled = true,
                        bodyLoadFailed = st.article.bodyLoadFailed || result.getOrNull() != true,
                    ))
                }
            }
            val autoSummary = staged.autoSummary
            val file = _session.value.article.fileBody
            val needsPdfSource = (file is ArticleFileBody.PdfReady || file is ArticleFileBody.PdfLoading) &&
                autoSummary?.fromPdf != true
            if (isFavorited && (autoSummary == null || autoSummary.oneLineSummary.isBlank() || needsPdfSource)) {
                val isEmptyOutputFailure = autoSummary?.lastFailureType == FAV_AUTO_FAIL_EMPTY_OUTPUT
                if (!isEmptyOutputFailure) {
                    val sinceOpenMs = SystemClock.uptimeMillis() - articleOpenUptimeMs
                    val animDoneMs = readLaterArchiveDeferAfterArticleEnterMs(staged.suppressSnapshotFastPath)
                    val waitMs = (animDoneMs - sinceOpenMs).coerceAtLeast(0L)
                    if (waitMs > 0L) delay(waitMs)
                    if (_session.value.article.selectedArticle?.link == item.link) {
                        runSilentAutoSummaryIfNeeded(item.link, false)
                    }
                }
            }
        }
    }

    /** 首次开篇与用户重新加载共用；没有可读预览时补齐同源缓存，再决定是否需要网页接手。 */
    internal suspend fun routeOpenedBody(
        item: FeedItem, attempt: ArticleContentEngine.FullTextFetchAttempt, opened: List<ArticleBlock>?,
    ) = routeUserOpenFullTextAttempt(item.link, item.title, attempt, _session, visibleBlocks = {
        withContext(ioDispatcher) { resolveBlocksForBrowserChannelEscalate(feedRepo, item, opened) }
    }) { kind -> openArticleFileBody(item.link, kind) }

    private suspend fun resolveOpenBody(staged: StagedArticleOpenPayload): Boolean {
        val item = staged.feedItem
        val fullTextAttempt = withContext(ioDispatcher) {
            articleContentEngine.fetchAndMergeFullTextIfNeeded(
                link = item.link, title = item.title,
                currentBlocks = staged.rawBlocksForFullText,
                isFullTextAlready = false,
            )
        }
        routeOpenedBody(item, fullTextAttempt, _session.value.article.preloadedBlocks ?: staged.displayBlocks)
        val outcome = fullTextAttempt.outcome ?: return !fullTextAttempt.fetchFailed
        // 请求成功但没有可读正文是「暂无正文」，与重新加载同一终态；只有请求失败或抛异常才算失败。
        val display = withContext(ioDispatcher) {
            resolveDisplayBlocksForUi(feedRepo, item.link, outcome.blocks.takeIf { it.isNotEmpty() })
                ?.takeIf { ArticleBodyReadabilityPolicy.hasContent(it, item.title) }
        } ?: return true
        _session.update { st ->
            if (!ArticleEnterIdleCommitGate.shouldCommitMerge(
                    stateLink = st.article.selectedArticle?.link, targetLink = item.link,
                    isArticleClosing = st.article.isArticleClosing,
                )
            ) return@update st
            st.copy(article = st.article.copy(
                preloadedBlocks = display,
                preloadedBlocksIsFullText = outcome.isFullTextVersion,
            ))
        }
        return true
    }

    fun closeArticle(
        launchClose: (suspend () -> Unit) -> Job,
        onFinalize: () -> Unit,
    ) {
        if (_session.value.article.isArticleClosing || _session.value.article.selectedArticle == null) return
        openArticleHeavyIOJob?.cancel()
        openArticleHeavyIOJob = null
        stagedArticleOpen = null
        stagedArticleOpenPostWork = null
        // 与 openArticle 对齐：高通扩展 perfLock + ColorOS slideScene，避免「只开进场、关场无 scene」导致返回掉帧
        com.xmankevin.lightspot.util.perf.NavigationPerfBooster.onNavigationStart(
            boostDurationMs = 2200,
            articleContentTransition = true,
        )
        // 退场转场窗内同样让后台预向量化让路，转场收尾（finalizeCloseArticle）即恢复。
        host.setUiPerformanceProtected(true)
        val link = _session.value.article.selectedArticle?.link
        val pdf = _session.value.article.fileBody as? ArticleFileBody.PdfReady
        val showOriginal = pdf?.let { !it.showTranslation } ?: _session.value.translation.showOriginal
        // 不取消翻译 job：关闭文章后让端侧翻译在后台完成，结果会写入缓存，再次打开文章时从缓存展示
        translationJob = null
        if (link != null) {
            // 仅本次打开的显示态已水合稳定时才回写偏好：快速进出时 translation.showOriginal
            // 可能仍是水合前的原文瞬态，回写会把它固化成偏好，造成下次打开「先原文后译文」。
            val displayStateSettled = _session.value.article.translationHydratedFromDisk
            if (pdf?.translation != null) {
                launchClose { showOriginalDataStore.setShowOriginal(link, showOriginal) }
            } else if (displayStateSettled && _session.value.article.fileBody == null) {
                launchClose {
                    withContext(ioDispatcher) {
                        showOriginalDataStore.setShowOriginal(link, showOriginal)
                        showOriginalTitleInListDataStore.setShowOriginalTitleInList(link, showOriginal)
                    }
                }
                _session.update {
                    it.copy(
                    article = it.article.copy(
                            itemTitleShowOriginal = it.article.itemTitleShowOriginal + (link to showOriginal),
                            itemBodyShowOriginal = it.article.itemBodyShowOriginal + (link to showOriginal),
                        ),
                )
            }
            }
        }
        _session.update { it.copy(article = it.article.copy(isArticleClosing = true)) }
        if (link != null && _session.value.translation.isTranslating) {
            suppressReopenAfterTranslationDismissLink = link
        }
        val sessionSnapshot = link?.let { ArticleReadingSessionTracker.snapshotForClose(it) }
        if (sessionSnapshot != null) {
            pendingReadingFactsFlush = sessionSnapshot to host.readLinks
        }
        val animationRound = closeAnimation.arm()
        closeArticleJob = launchClose {
            // 不得在 ArticleScreen DisposableEffect 里先于本协程 finalize：否则会 cancel 本 Job，
            // 「先卸 preload / forgot 再清空 selectedArticle」整条链永远不会执行，整棵 LazyColumn+块数据在dispose 瞬时卸载 → 按钮返回与手势返回同样巨卡。
            val stagingLeadMs = ArticleTransitionTiming.DETAIL_CLOSE_UNLOAD_LEAD_MS.toLong()
            if (!closeAnimation.await(animationRound, ArticleTransitionTiming.DETAIL_CLOSE_ANIMATION_WAIT_MAX_MS.toLong())) {
                android.util.Log.w("LightSpot/ArticleOpen", "close animation not reported, finishing by timeout")
            }
            withContext(Dispatchers.Main.immediate) {
                yield()
                _session.update { it.copy(article = it.article.copy(
                            preloadedBlocks = null,
                            preloadedBlocksIsFullText = false,
                            openingBodyCachePending = false,
                            preloadedBlocksSettled = false,
                            preloadedNativeArticleEnabled = null,
                            currentArticleAutoSummary = null,
                            preloadedTranslatedBlocks = null,
                            translationHydratedFromDisk = false,
                            suppressHeavyContentOverlayHoldForSnapshot = false,
                        )) }
                yield()
            }
            delay(stagingLeadMs + ArticleTransitionTiming.DETAIL_HEAVY_CONTENT_TAIL_STAGGER_MS.toLong())
            withContext(Dispatchers.Main.immediate) {
                yield()
                onFinalize()
            }
        }
        closeArticleJob?.invokeOnCompletion { cause ->
            if (cause == null) return@invokeOnCompletion
            if (!_session.value.article.isArticleClosing) return@invokeOnCompletion
            host.setUiPerformanceProtected(false)
            _session.update { it.copy(article = it.article.copy(isArticleClosing = false)) }
        }
    }

    /**
     * 统一收敛关闭：勿在 dispose 回调里先于本方法与 [closeArticle] 尾部协程再调一次，
     * 否则曾会 cancel [closeArticleJob]，导致 preload 卸载链失效。
     * [openArticle] 抢开新文章时仍会 cancel Job，在此处仅将 [closeArticleJob] 置 null，不再对整个 Job cancel，
     * 以免从关闭协程内 finalize 时误伤自身。
     */
    fun finalizeCloseArticle() {
        closeArticleJob = null
        // 文章彻底关闭：清空「正文已展示」记忆，避免随后重新打开同一篇时误跳过转场门控。
        host.resetHeavyContentGateMemory()
        setArticleOpenForPreVectorization(false)
        com.xmankevin.lightspot.util.perf.NavigationPerfBooster.onNavigationEnd()
        // 退场转场结束，恢复后台预向量化让路开关（与开/退场起始的置位成对收口）。
        host.setUiPerformanceProtected(false)
        if (_session.value.article.selectedArticle == null && !_session.value.article.isArticleClosing) return
        android.util.Log.w(
            "LightSpot/ArticleOpen",
            "translation reset by finalizeCloseArticle selected=${_session.value.article.selectedArticle?.link} closing=${_session.value.article.isArticleClosing}",
        )
        _session.update {
            it.copy(
                    article = it.article.copy(
                    selectedArticle = null,
                    presentationTab = null,
                    isArticleClosing = false,
                    inPlaceArticleSwitch = false,
                    selectedArticleWasReadBeforeOpen = false,
                    navigateToArticle = false,
                    currentArticleAutoSummary = null,
                    preloadedBlocks = null,
                    preloadedBlocksIsFullText = false,
                    openingBodyCachePending = false,
                    preloadedBlocksSettled = false,
                    preloadedNativeArticleEnabled = null,
                    preloadedTranslatedBlocks = null,
                    translationHydratedFromDisk = false,
                    suppressHeavyContentOverlayHoldForSnapshot = false,
                ),
                    translation = it.translation.copy(
                    translatedTitle = "",
                    translatedBody = "",
                    isTranslating = false,
                    showOriginal = true,
                    translationFailed = false,
                    translationPartial = false,
                ),
                )
            }
            host.showToast(null)
        val pendingFlush = pendingReadingFactsFlush
        pendingReadingFactsFlush = null
        if (pendingFlush != null) {
            val (snapshot, memReadLinks) = pendingFlush
            appScope.launch(ioDispatcher) {
                val diskLinks = readLinksDataStore.getReadLinks()
                appendReadingFacts(snapshot, memReadLinks union diskLinks)
            }
        }
        ArticleReadingSessionTracker.clearSession()
    }

    fun consumeNavigateToArticle() {
        _session.update { it.copy(article = it.article.copy(navigateToArticle = false)) }
    }

    fun setCachedArticleHtml(link: String, html: String) {
        _session.update { it.copy(article = it.article.copy(cachedArticleHtml = it.article.cachedArticleHtml + (link to html))) }
    }

    companion object {
        const val KEY_OPEN_ARTICLE_LINK = "home.open_article_link"
        const val KEY_OPEN_ARTICLE_PRESENTATION_TAB = "home.open_article_presentation_tab"

        fun persistableLink(link: String): String? = link.trim().takeIf { it.isNotBlank() }

        fun shouldBlockReopenAfterTranslationDismiss(
            link: String,
            suppressLink: String?,
            selectedNull: Boolean,
            isClosing: Boolean,
        ): Boolean = link == suppressLink && selectedNull && !isClosing

        fun shouldClearSuppressOnTranslationFinished(suppressLink: String?, finishedLink: String): Boolean =
            suppressLink == finishedLink
    }
}

/** 与 [rememberArticleHeavyContentReady] 门控对齐后再留出列表 animateItem 窗口，避免 archive 与进页叠帧。 */
private const val READ_LATER_LIST_MUTATION_AFTER_HEAVY_BUFFER_MS = 180L

private fun readLaterArchiveDeferAfterArticleEnterMs(fastSnapshotPath: Boolean): Long =
    TransitionGate.enterIdleCommitDelayMs(fastSnapshotPath) + READ_LATER_LIST_MUTATION_AFTER_HEAVY_BUFFER_MS
