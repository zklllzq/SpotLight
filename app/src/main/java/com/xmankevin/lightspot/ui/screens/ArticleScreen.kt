package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.article.readableTranslatedBlocks
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.model.orderedMediaGalleryItems
import com.xmankevin.lightspot.ui.article.ArticleBlockList
import com.xmankevin.lightspot.data.article.resolveArticlePdfTopBarTitleVisible
import com.xmankevin.lightspot.data.article.resolveArticleTopBarTitleVisible
import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.data.article.ArticleWafUnlockPolicy
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryAnchorRegistry
import com.xmankevin.lightspot.data.article.SummaryOnlyArticlePolicy
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptiveInfo
import androidx.compose.foundation.layout.widthIn
import com.xmankevin.lightspot.ui.article.ArticleDetailWindowDebugTracker
import com.xmankevin.lightspot.data.article.collectInlineArticleLinks
import com.xmankevin.lightspot.ui.navigation.NavTransitions
import com.xmankevin.lightspot.ui.theme.ProvideUiWidthDensity
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.CompositionLocalProvider
import com.xmankevin.lightspot.ui.unified.InferenceTaskListGroupPlacementDurationMs
import com.xmankevin.lightspot.ui.unified.ProvideListScrollFlags
import com.xmankevin.lightspot.ui.screens.home.LocalFeedBackToTopLitePresentation
import com.xmankevin.lightspot.ui.unified.UnifiedBackHandler
import com.xmankevin.lightspot.ui.article.ArticleListChromeHost
import com.xmankevin.lightspot.ui.article.ArticleListChromeStore
import com.xmankevin.lightspot.ui.article.LocalArticleListChromeStore
import com.xmankevin.lightspot.ui.unified.glass.TopBarFrostedBackdropHost
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateAlpha
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateThresholdPx
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.Dp
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.ProvideUnifiedListScroll
import com.xmankevin.lightspot.ui.business.VideoPlayerView
import com.xmankevin.lightspot.ui.business.ArticlePdfBackToTop
import com.xmankevin.lightspot.ui.business.ArticlePdfFastScroller
import com.xmankevin.lightspot.ui.business.rememberArticlePdfChrome
import com.xmankevin.lightspot.ui.business.rememberArticlePdfScrollStore
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.ui.article.ArticleHeavyContentGateMemory
import com.xmankevin.lightspot.data.article.ArticleImageRatioCache
import com.xmankevin.lightspot.data.article.TransitionGate
import androidx.compose.material3.ExperimentalMaterial3Api
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue




// 文章顶栏高度 Activity 级 holder：旋转重 mount 时复用上次测量值。
internal val articleTopBarHeightByOrientation = mutableStateMapOf<Int, Dp>()
internal var lastMeasuredArticleTopBarHeight: Dp = 54.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleScreen(
    viewModel: HomeViewModel,
    onBack: () -> Unit,
    backEnabled: Boolean = true,
    /**
     * 为 false 时正文 [ArticleBlockList] 暂不挂载，并与 [rememberArticleBlocksState] 内磁盘/全文/译文协程错峰；
     * MainActivity 在 [com.xmankevin.lightspot.ui.navigation.NavTransitions.DETAIL_TRANSITION_DURATION_MS] 结束后再置 true。顶栏不受影响。
     */
    enableHeavyArticleContent: Boolean = true,
    podcastEntry: PodcastEntry? = null,
    playbackState: PlaybackState = PlaybackState(),
    onGeneratePodcast: () -> Unit = {},
    onPodcastPlayPause: () -> Unit = {},
    onPodcastSeek: (Long) -> Unit = {},
    onPodcastExpand: () -> Unit = {},
    onPodcastRetry: () -> Unit = {},
    /** 收藏/取消收藏播客（与播客列表、全屏页一致：收藏播客；文章播客收藏时同步收藏文章并执行标签/一句话任务；取消播客收藏不取消文章收藏）。为 {} 时不显示卡片收藏按钮。 */
    onTogglePodcastFavorite: (PodcastEntry) -> Unit = {},
    /** 正文列表滚动态：唯一真源为导航所有者进程内 Store（[com.xmankevin.lightspot.ui.adaptive.rememberHomePaneArticleScrollState] / 子栈 [com.xmankevin.lightspot.ui.adaptive.ChildPaneScrollStates]），宿主必传。 */
    articleListState: LazyListState,
    /** 横屏父子级右栏等场景须 false，避免覆盖左栏 shell 顶栏采样注册。 */
    reportShellChrome: Boolean = true,
    /**
     * 子栏同时留着上一篇和下一篇时，这一层固定画传入的那一篇。
     * 不传则跟着会话里的当前篇（竖屏只有一层）。
     */
    displayArticle: com.xmankevin.lightspot.data.model.FeedItem? = null,
) {
    val articleMedia = com.xmankevin.lightspot.ui.business.media.LocalArticleMedia.current
    val adaptiveInfo = LocalAdaptiveInfo.current
    val maxContentWidth = adaptiveInfo?.maxContentWidth ?: androidx.compose.ui.unit.Dp.Unspecified
    val articleSession = com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel()
    val articleMeta by articleSession.article.collectAsStateWithLifecycle()
    val translationSub by articleSession.translation.collectAsStateWithLifecycle()
    val pdfFavoriteSummary by articleSession.pdfFavoriteSummary.collectAsStateWithLifecycle()
    val feedSub by viewModel.feedState.collectAsStateWithLifecycle()
    val toastSub by viewModel.toastState.collectAsStateWithLifecycle()
    val state = remember(articleMeta, translationSub, feedSub, toastSub) {
        ArticleScreenState(feedSub, articleMeta, translationSub, toastSub.favoriteToastMessage, toastSub.toastMessage, toastSub.favoriteAutoSummaryGenerating, toastSub.favoriteAutoSummarySkipReason)
    }
    val article = displayArticle ?: articleMeta.selectedArticle
    // 按需加载 insight：轻量正文仅当前篇 get；高压正文对「当前篇 ∪ 正文嵌套卡片 link」单次 getBatch（ArticleInsightDataStore 会话快照避免重复 JSON 解码）。
    var articleInsight by remember(article?.link) { mutableStateOf<ArticleInsight?>(null) }
    var articleInsights by remember { mutableStateOf<Map<String, ArticleInsight>>(emptyMap()) }
    val articleInsightsRef = rememberUpdatedState(articleInsights)
    LaunchedEffect(article?.link) {
        if (article?.link == null) {
            articleInsight = null
            articleInsights = emptyMap()
        }
    }
    var tagToTopic by remember { mutableStateOf(emptyMap<String, String>()) }
    var customTopics by remember { mutableStateOf(emptySet<String>()) }
    var aiUserProfile by remember { mutableStateOf<AiUserProfile?>(null) }
    var relevanceAnchorTagToTopic by remember { mutableStateOf(tagToTopic) }
    var relevanceAnchorCustomTopics by remember { mutableStateOf(customTopics) }
    LaunchedEffect(tagToTopic, customTopics, aiUserProfile) {
        val (t, c) = AiUserProfileConsumer.relevanceAnchorsForUi(tagToTopic, customTopics)
        relevanceAnchorTagToTopic = t
        relevanceAnchorCustomTopics = c
    }
    val isPaneActive = com.xmankevin.lightspot.ui.adaptive.LocalPaneActive.current

    val transitionReady = enableHeavyArticleContent && isPaneActive
    // 转屏重挂载时正文此前已展示：首帧就按完整正文出，否则先出轻正文再换，图片闪一下、正文高度也跟着跳。
    var heavyUiReady by remember(article?.link) {
        mutableStateOf(ArticleHeavyContentGateMemory.isPresented(article?.link))
    }
    var mediaDecodeReady by remember(article?.link) {
        mutableStateOf(ArticleHeavyContentGateMemory.isPresented(article?.link))
    }
    val transitionReadyRef = rememberUpdatedState(transitionReady)
    val articleLinkRef = rememberUpdatedState(article?.link)
    LaunchedEffect(transitionReady, article?.link, state.article.inPlaceArticleSwitch, state.article.preloadedBlocks) {
        val link = article?.link
        if (link.isNullOrBlank()) {
            heavyUiReady = false
            mediaDecodeReady = false
            return@LaunchedEffect
        }
        // 横屏切走 TAB：LocalPaneActive=false 只卸 HDR Surface / 视频，不得把已挂载正文打回
        // overlay_enter_hold，否则 LazyColumn 先闪默认位置再跳回记忆下标。
        if (!transitionReady) {
            return@LaunchedEffect
        }
        val hasCachedImageRatios = state.article.preloadedBlocks
            ?.let { ArticleImageRatioCache.hasAnyIn(it) } == true
        val skipStagger = state.article.inPlaceArticleSwitch ||
            ArticleHeavyContentGateMemory.isPresented(link) ||
            hasCachedImageRatios
        if (skipStagger) {
            articleSession.commitStagedArticleBlocks(link)
            articleSession.startStagedArticlePostOpenWork(link)
            heavyUiReady = true
            mediaDecodeReady = true
            ArticleHeavyContentGateMemory.markPresented(link)
            return@LaunchedEffect
        }
        withFrameNanos { }
        if (!transitionReadyRef.value || articleLinkRef.value != link) return@LaunchedEffect
        articleSession.commitStagedArticleBlocks(link)
        articleSession.startStagedArticlePostOpenWork(link)
        repeat(TransitionGate.heavyUiMountDeferFrames) { withFrameNanos { } }
        if (!transitionReadyRef.value || articleLinkRef.value != link) return@LaunchedEffect
        heavyUiReady = true
        ArticleHeavyContentGateMemory.markPresented(link)
        if (hasCachedImageRatios) {
            mediaDecodeReady = true
        } else {
            delay(TransitionGate.firstMediaDecodeDeferMs)
            if (transitionReadyRef.value && articleLinkRef.value == link) {
                mediaDecodeReady = true
            }
        }
    }
    val effectiveHeavy = heavyUiReady
    val heavyContentRef = rememberUpdatedState(effectiveHeavy)
    LaunchedEffect(Unit) {
        com.xmankevin.lightspot.util.perf.PerfLog.mark("openArticle", "screenComposed")
    }
    LaunchedEffect(effectiveHeavy) {
        if (effectiveHeavy) {
            com.xmankevin.lightspot.util.perf.PerfLog.mark("openArticle", "heavyEnabled")
        }
    }
    LaunchedEffect(effectiveHeavy) {
        if (!effectiveHeavy) {
            tagToTopic = emptyMap()
            customTopics = emptySet()
            return@LaunchedEffect
        }
        kotlinx.coroutines.yield()
        androidx.compose.runtime.withFrameNanos { }
        val (t, c) = withContext(Dispatchers.IO) {
            articleSession.getArticleTagToTopicSnapshot() to
                articleSession.getArticleCustomTopicsSnapshot()
        }
        if (heavyContentRef.value) {
            tagToTopic = t
            customTopics = c
        }
    }
    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                viewModel.topicClassificationTagToTopic.collect { t ->
                    if (heavyContentRef.value) tagToTopic = t
                }
            }
            launch {
                viewModel.topicClassificationCustomTopics.collect { c ->
                    if (heavyContentRef.value) customTopics = c
                }
            }
            launch {
                viewModel.aiUserProfile.collect { profile ->
                    if (heavyContentRef.value) aiUserProfile = profile
                }
            }
        }
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun addQuestionToBox() = articleAddQuestionToBox(scope, article, articleInsight, articleSession)
    fun addArticleToReadLater() = articleAddToReadLater(scope, article, articleSession, context)
    var showTitleInBar by remember { mutableStateOf(false) }
    val articleFullscreenGallery = LocalArticleFullscreenGalleryController.current
    var galleryBoundArticleLink by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(article?.link) {
        val (shouldDismiss, nextBound) = shouldDismissFullscreenGalleryOnArticleLinkChange(
            previousBoundLink = galleryBoundArticleLink,
            currentLink = article?.link,
        )
        if (shouldDismiss) {
            articleFullscreenGallery.dismissImmediately()
        }
        galleryBoundArticleLink = nextBound
    }
    LaunchedEffect(article?.link) {
        if (article == null) showTitleInBar = false
    }
    var moreExpanded by remember { mutableStateOf(false) }
    androidx.compose.runtime.SideEffect {
        com.xmankevin.lightspot.cli.CliHost.bind("article.menu") {
            if (article == null) {
                "缺少真实内容"
            } else {
                moreExpanded = true
                null
            }
        }
        com.xmankevin.lightspot.cli.CliHost.bind("article.menu.share") {
            val current = article ?: return@bind "缺少真实内容"
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("url", current.link))
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, current.link)
            }
            context.startActivity(Intent.createChooser(shareIntent, null))
            null
        }
        com.xmankevin.lightspot.cli.CliHost.bind("article.menu.read_later") {
            if (article == null) "缺少真实内容" else {
                addArticleToReadLater()
                null
            }
        }
        com.xmankevin.lightspot.cli.CliHost.bind("article.menu.question_box") {
            if (article == null) "缺少真实内容" else {
                addQuestionToBox()
                null
            }
        }
    }
    val translationBlocksSnapshot = remember(article?.link) { mutableStateOf<List<ArticleBlock>?>(null) }
    ArticleToastEffects(state = state, article = article, viewModel = viewModel)
    // AI 速览：仅由首页 [HomeViewModel.scheduleAiInsightForFeedItems] 批量生成/升级（RSS→全文）；文章页打开不触发 ensureFromFeedItem，避免阅读时二次生成。
    // 系统返回（手势/导航键）与点击返回键一致，均调用 onBack，由上层统一播放从左往右退出动画
    UnifiedBackHandler(enabled = article != null && backEnabled && moreExpanded) {
        moreExpanded = false
    }
    com.xmankevin.lightspot.ui.unified.UnifiedPageBackHandler(
        enabled = article != null && backEnabled && !moreExpanded,
        onBack = onBack,
    )
    LaunchedEffect(article?.link) {
        moreExpanded = false
    }

    val articleOrientation = LocalConfiguration.current.orientation
    var topBarHeightDp by remember {
        mutableStateOf(articleTopBarHeightByOrientation[articleOrientation] ?: lastMeasuredArticleTopBarHeight)
    }
    val articleLinkKey = article?.link
    val nativeListState = articleListState
    val restoreVeiled = rememberArticleReadingRestore(nativeListState, articleLinkKey, articleOrientation)
    val pdfSession = rememberArticlePdfScrollStore(articleLinkKey.orEmpty())
    val pdfScrollStore = pdfSession.activeEdition
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var backToTopScrollInProgress by remember(articleLinkKey) { mutableStateOf(false) }
    var backToTopMotionSuppress by remember(articleLinkKey) { mutableStateOf(false) }
    var backToTopMotionSuppressJob by remember(articleLinkKey) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val articleBackToTopBusy = backToTopScrollInProgress || backToTopMotionSuppress
    val topBarBackplateAlphaValue = topBarBackplateAlpha(
        contentOffsetPx = 0,
        thresholdPx = topBarBackplateThresholdPx(),
    )
    val listChrome = remember { ArticleListChromeStore() }
    CompositionLocalProvider(LocalArticleListChromeStore provides listChrome) {
    TopBarFrostedBackdropHost(
        backplateAlpha = topBarBackplateAlphaValue,
        reportShellChrome = reportShellChrome,
        modifier = Modifier
            .fillMaxSize()
            .testTag("article_screen")
            .background(com.xmankevin.lightspot.ui.theme.contentAreaBackground()),
        backgroundContent = {
        // 内容层（在topbar下层，可以滚动传过）
        Scaffold(
            // 与 AdaptiveScaffold / UnifiedPanel 同一沉浸契约：外层不吃 navigationBars，
            // 背板+正文延伸到屏底；末段可达性由列表 contentPadding 自管。
            contentWindowInsets = WindowInsets(0),
            topBar = { Spacer(modifier = Modifier.height(0.dp)) },  // 占位，保持Scaffold结构
            content = { padding ->
                if (article != null) {
                    val lifecycleOwner = LocalLifecycleOwner.current
                    val blocksHolder = rememberArticleBlocksState(
                        article = article,
                        state = state,
                        enableHeavyArticleContent = transitionReady,
                        articleSession = articleSession,
                    )
                    val holderFullText = blocksHolder.isFullTextVersion
                    val articleBlocks = blocksHolder.articleBlocks
                    val currentSession = state.article.takeIf { it.selectedArticle?.link == article.link }
                    // 协调器 Running 只表示 WebView 槽还在；正文已是全文就不再倒计时。
                    val wafUnlockInProgress = currentSession?.wafUnlockInProgress == true && !holderFullText
                    // 会话 VM 订协调器；统一空页按同一份 deadline 显示进度。
                    val wafRemainingSeconds = remember(article.link) { mutableIntStateOf(0) }
                    LaunchedEffect(
                        article.link,
                        wafUnlockInProgress,
                        state.article.wafUnlockDeadlineUptimeMs,
                    ) {
                        val deadline = state.article.wafUnlockDeadlineUptimeMs
                        if (!wafUnlockInProgress || deadline == null) {
                            wafRemainingSeconds.intValue = 0
                            return@LaunchedEffect
                        }
                        while (true) {
                            val leftMs = deadline - SystemClock.uptimeMillis()
                            wafRemainingSeconds.intValue =
                                ((leftMs + 999) / 1000).coerceAtLeast(0L).toInt()
                            if (leftMs <= 0) break
                            delay(1_000)
                        }
                    }
                    var suppressBodyListMotion by remember(article.link) { mutableStateOf(false) }
                    var holderFullTextSeen by remember(article.link) { mutableStateOf(holderFullText) }
                    LaunchedEffect(holderFullText) {
                        if (holderFullText) {
                            SummaryOnlyArticlePolicy.markFullTextResolved(article.link)
                        }
                        if (!holderFullTextSeen && holderFullText) {
                            suppressBodyListMotion = true
                            delay(320)
                            suppressBodyListMotion = false
                        }
                        holderFullTextSeen = holderFullText
                    }
                    LaunchedEffect(article.link, articleBlocks) {
                        translationBlocksSnapshot.value = articleBlocks
                    }
                    val translatedArticleBlocks = blocksHolder.translatedArticleBlocks.value
                    val nativeArticleEnabled = blocksHolder.nativeArticleEnabled.value
                    val backToTopInProgressState = rememberUpdatedState(backToTopScrollInProgress)
                    val pdfBodyReady = state.article.fileBody is ArticleFileBody.PdfReady
                    LaunchedEffect(nativeListState, articleBlocks, effectiveHeavy, pdfBodyReady, pdfScrollStore) {
                        if (pdfBodyReady) {
                            snapshotFlow { resolveArticlePdfTopBarTitleVisible(pdfScrollStore.scrolledPx) }
                                .collect { showTitleInBar = it }
                            return@LaunchedEffect
                        }
                        if (!effectiveHeavy) return@LaunchedEffect
                        if (articleBlocks?.isNotEmpty() == true) {
                            snapshotFlow {
                                nativeListState.firstVisibleItemIndex to nativeListState.firstVisibleItemScrollOffset
                            }.collect { pair ->
                                showTitleInBar = resolveArticleTopBarTitleVisible(
                                    backToTopInProgress = backToTopInProgressState.value,
                                    firstVisibleItemIndex = pair.first,
                                )
                            }
                        } else {
                            showTitleInBar = false
                        }
                    }
                    ArticleDebugScrollAndImageStatsLogs(
                        nativeListState = nativeListState,
                        effectiveHeavy = effectiveHeavy,
                        article = article,
                        articleBlocks = articleBlocks,
                    )
                    // 未读首次进入与已读一致：正文首帧就绪后再结束导航性能提升；须晚于外层 slide+fade（[NavTransitions.DETAIL_TRANSITION_DURATION_MS]），
                    // 否则轻量正文在转场末段提前挂载时原 50ms 即 onNavigationEnd，会提前 slideSceneEnd / 关 sustained mode，与 300ms 转场末段重叠易掉帧。
                    LaunchedEffect(article.link, state.article.preloadedBlocks, articleBlocks, effectiveHeavy) {
                        if (!effectiveHeavy) return@LaunchedEffect
                        val blocks = state.article.preloadedBlocks ?: articleBlocks
                        if (blocks != null && blocks.isNotEmpty()) {
                            val transitionMs = NavTransitions.DETAIL_TRANSITION_DURATION_MS.toLong()
                            val tailMs = NavTransitions.DETAIL_HEAVY_CONTENT_TAIL_STAGGER_MS.toLong()
                            val elapsed =
                                com.xmankevin.lightspot.util.perf.NavigationPerfBooster.msSinceArticleNavigationStart()
                            val waitAfterSlide =
                                (transitionMs + tailMs - elapsed).coerceAtLeast(0L)
                            kotlinx.coroutines.delay(waitAfterSlide)
                            repeat(2) { withFrameNanos { } }
                            com.xmankevin.lightspot.util.perf.NavigationPerfBooster.onNavigationEnd()
                        }
                    }
                    val isFavorited = article.link in state.feed.favoriteLinks
                    val initialFavoritedAtOpen = remember(article.link) { isFavorited }
                    val isRead = state.article.selectedArticleWasReadBeforeOpen
                    val isDark = isSystemInDarkTheme()
                    val translationIsThisArticle = state.translation.forLink == article.link
                    val displayBlocks = if (
                        translationIsThisArticle &&
                        !state.translation.showOriginal &&
                        state.translation.translatedBody.isNotBlank()
                    ) {
                        translatedArticleBlocks?.takeIf { it.isNotEmpty() }
                            ?: state.article.preloadedTranslatedBlocks?.takeIf { it.isNotEmpty() }
                    } else {
                        articleBlocks
                    }
                    val galleryBlocks = if (translationIsThisArticle) {
                        state.article.preloadedBlocks ?: displayBlocks
                    } else {
                        displayBlocks
                    }
                    val mediaGalleryItems = remember(galleryBlocks, article.link) {
                        galleryBlocks?.orderedMediaGalleryItems(article.link).orEmpty()
                    }
                    val articlePodcastCardSelectedState = remember { mutableStateOf(false) }
                    var articlePodcastCardSelected by articlePodcastCardSelectedState
                    var fullScreenVideoUrl by remember { mutableStateOf<String?>(null) }
                    var fullScreenVideoCover by remember { mutableStateOf<String?>(null) }
                    ArticleDetailWindowDebugEffects(
                        article = article,
                        articleSession = articleSession,
                        lifecycleOwner = lifecycleOwner,
                        isArticleClosing = state.article.isArticleClosing,
                        effectiveHeavy = effectiveHeavy,
                        articleFullscreenGallery = articleFullscreenGallery,
                        fullScreenVideoUrl = fullScreenVideoUrl,
                    )
                    val cachedArticleMapState = remember(article.link) { mutableStateOf(emptyMap<String, FeedItem>()) }
                    var cachedArticleMap by cachedArticleMapState
                    LaunchedEffect(article.link, articleBlocks, state.feed.items, effectiveHeavy) {
                        val link = article.link
                        suspend fun loadInsightCurrentOnly() {
                            val insight = withContext(Dispatchers.IO) {
                                articleSession.getArticleInsight(link)
                            }
                            articleInsight = insight
                            articleInsights = if (insight != null) mapOf(link to insight) else emptyMap()
                        }
                        if (!effectiveHeavy) {
                            loadInsightCurrentOnly()
                            return@LaunchedEffect
                        }
                        val blocks = articleBlocks
                        if (blocks.isNullOrEmpty()) {
                            cachedArticleMap = emptyMap()
                            loadInsightCurrentOnly()
                            return@LaunchedEffect
                        }
                        val needed = collectInlineArticleLinks(blocks)
                        if (needed.isEmpty()) {
                            cachedArticleMap = emptyMap()
                            loadInsightCurrentOnly()
                            return@LaunchedEffect
                        }
                        cachedArticleMap = withContext(Dispatchers.Default) {
                            val out = LinkedHashMap<String, FeedItem>()
                            for (item in state.feed.items) {
                                if (item.link in needed) out[item.link] = item
                                if (out.size == needed.size) break
                            }
                            out
                        }
                        val batchLinks = LinkedHashSet<String>().apply {
                            add(link)
                            addAll(cachedArticleMap.keys)
                        }
                        val batch = withContext(Dispatchers.IO) {
                            articleSession.getArticleInsightsBatch(batchLinks)
                        }
                        articleInsights = batch
                        articleInsight = batch[link]
                    }
                    // cachedArticleMap 异步补上条目（如 getCachedItemByLink）后，只为缺失的嵌套 link 增量拉 insight 并合并，避免嵌套卡片晚到却无速览。
                    // 须先已有当前篇 insight（主 LaunchedEffect 已写完），否则 insightsRef 可能仍是上一篇文章快照，合并会串数据。
                    LaunchedEffect(cachedArticleMap, effectiveHeavy, article.link) {
                        if (!effectiveHeavy) return@LaunchedEffect
                        val link = article.link
                        val nestedKeys = cachedArticleMap.keys
                        if (nestedKeys.isEmpty()) return@LaunchedEffect
                        val base = articleInsightsRef.value
                        if (base[link] == null) return@LaunchedEffect
                        val missing = nestedKeys.filter { base[it] == null }
                        if (missing.isEmpty()) return@LaunchedEffect
                        val delta = withContext(Dispatchers.IO) {
                            articleSession.getArticleInsightsBatch(missing)
                        }
                        if (delta.isEmpty()) return@LaunchedEffect
                        articleInsights = articleInsightsRef.value + delta
                    }
                    val contentBg = com.xmankevin.lightspot.ui.theme.contentAreaBackground()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                start = padding.calculateLeftPadding(LocalLayoutDirection.current),
                                end = padding.calculateRightPadding(LocalLayoutDirection.current),
                            )
                    ) {
                        UnifiedBackHandler(enabled = articleFullscreenGallery.isVisible || fullScreenVideoUrl != null) {
                            when {
                                fullScreenVideoUrl != null -> { fullScreenVideoUrl = null; fullScreenVideoCover = null }
                                else -> { articleFullscreenGallery.dismiss() }
                            }
                        }
                        fullScreenVideoUrl?.let { videoUrl ->
                            Dialog(
                                onDismissRequest = { fullScreenVideoUrl = null; fullScreenVideoCover = null },
                                properties = DialogProperties(usePlatformDefaultWidth = true)
                            ) {
                                ProvideUiWidthDensity {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.95f)
                                            .aspectRatio(16f / 9f)
                                            .clip(RoundedCornerShape(12.dp))
                                    ) {
                                        VideoPlayerView(
                                            videoUrl = videoUrl,
                                            coverUrl = fullScreenVideoCover,
                                            onDismiss = { fullScreenVideoUrl = null; fullScreenVideoCover = null }
                                        )
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(contentBg)
                                    .then(
                                        if (maxContentWidth != androidx.compose.ui.unit.Dp.Unspecified) {
                                            Modifier.widthIn(max = maxContentWidth)
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                // 直接使用单一 source-of-truth，避免本地过渡态导致进入文章页出现「先显示再闪一下」。
                                val displayedShowOriginal = state.translation.showOriginal
                                val effectiveBlocks = articleBlocks
                                val wantsTranslation = !displayedShowOriginal && state.translation.translatedBody.isNotBlank() &&
                                    state.translation.forLink == article.link
                                // 译文解析期间保留已可读的原文，等标题和正文可以一同切换时再换帧。
                                val usingTranslation = wantsTranslation && (effectiveBlocks.isNullOrEmpty() ||
                                    !translatedArticleBlocks.isNullOrEmpty() || !currentSession?.preloadedTranslatedBlocks.isNullOrEmpty())
                                val translationIsThisArticle =
                                    state.translation.forLink == article.link
                                val displayedTitleForBody = resolveArticleDisplayTitle(
                                    displayedShowOriginal || !translationIsThisArticle || (wantsTranslation && !usingTranslation),
                                    if (translationIsThisArticle) state.translation.translatedTitle else "",
                                    article.title,
                                )
                                val displayedBlocks = if (usingTranslation) {
                                    remember(translatedArticleBlocks, currentSession?.preloadedTranslatedBlocks, displayedTitleForBody) {
                                        readableTranslatedBlocks(translatedArticleBlocks, currentSession?.preloadedTranslatedBlocks, displayedTitleForBody)
                                    }
                                } else {
                                    effectiveBlocks
                                }
                                val translationPending = translationIsThisArticle && !displayedShowOriginal &&
                                    state.translation.isTranslating && state.translation.translatedBody.isEmpty() && displayedBlocks.isNullOrEmpty()
                                val baseContentKey = buildArticleContentKey(
                                    articleLink = article.link,
                                    nativeArticleEnabled = nativeArticleEnabled,
                                    translationPending = translationPending,
                                    blocks = displayedBlocks,
                                    usingTranslatedBody = usingTranslation,
                                    translationDiskHydrationPending = currentSession?.translationHydratedFromDisk == false,
                                    settled = articleBodySettled(currentSession, blocksHolder.pending, usingTranslation && translatedArticleBlocks == null),
                                    failed = currentSession?.bodyLoadFailed == true || blocksHolder.failed ||
                                        (usingTranslation && translatedArticleBlocks != null && displayedBlocks == null),
                                    cachePending = currentSession?.openingBodyCachePending == true ||
                                        (blocksHolder.cachePending && displayedBlocks == null),
                                    browserPending = wafUnlockInProgress,
                                    clientRenderFailed = currentSession?.wafUnlockClientRender == true && currentSession.bodyLoadFailed,
                                    heavyReady = effectiveHeavy,
                                )
                                var firstFrameReported by remember(article.link) { mutableStateOf(false) }
                                LaunchedEffect(article.link, baseContentKey, currentSession?.fileBody) {
                                    if (firstFrameReported) return@LaunchedEffect
                                    if (!baseContentKey.startsWith("blocks_") || currentSession?.fileBody != null) return@LaunchedEffect
                                    val firstFrameSource = when {
                                        usingTranslation -> "translated"
                                        holderFullText -> "original"
                                        else -> "fallback"
                                    }
                                    ArticleDetailWindowDebugTracker.markFirstFrameSource(
                                        article.link,
                                        firstFrameSource
                                    )
                                    ArticleDetailWindowDebugTracker.markFirstBodyReady(
                                        article.link,
                                        uptimeMs = SystemClock.uptimeMillis()
                                    )
                                    val firstFrameCompleteness = if (holderFullText) "full" else "partial"
                                    Log.i(
                                        ARTICLE_DEBUG_TAG,
                                        "firstFrameSource=$firstFrameSource firstFrameCompleteness=$firstFrameCompleteness " +
                                            "showOriginal=$displayedShowOriginal transBodyLen=${state.translation.translatedBody.length} " +
                                            "hydrated=${state.article.translationHydratedFromDisk} link=${article.link}",
                                    )
                                    firstFrameReported = true
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .background(contentBg),
                                ) {
                                    val blocks = displayedBlocks
                                    val uiState = state
                                    val usingTranslatedBody = usingTranslation
                                    val fileBodyKey = when (currentSession?.fileBody) {
                                        is ArticleFileBody.PdfReady -> "file_pdf_"
                                        is ArticleFileBody.PdfLoading -> "file_pdf_loading_"
                                        ArticleFileBody.PdfFailed -> "file_failed_"
                                        ArticleFileBody.Unsupported -> "file_unsupported_"
                                        null -> if (ArticleWafUnlockPolicy.isPdfArticleUrl(article.link)) "file_pdf_loading_" else null
                                    }
                                    val contentKey = when {
                                        fileBodyKey != null -> fileBodyKey + article.link.hashCode()
                                        else -> baseContentKey
                                    }
                                    ProvideListScrollFlags(programmaticScrolling = { articleBackToTopBusy }) {
                                    CompositionLocalProvider(
                                        LocalFeedBackToTopLitePresentation provides backToTopScrollInProgress,
                                    ) {
                                    ProvideUnifiedListScroll(listState = nativeListState, surface = "article") {
                                    ArticleScreenAnimatedBody(
                                        contentKey = contentKey,
                                        article = article,
                                        uiState = uiState,
                                        blocks = blocks,
                                        nativeListState = nativeListState,
                                        pdfScrollStore = pdfSession,
                                        navBarBottom = navBarBottom,
                                        topBarHeightDp = topBarHeightDp,
                                        displayedTitleForBody = displayedTitleForBody,
                                        sourceTitleForBody = article.title.takeIf { usingTranslatedBody },
                                        sourceBlocksForBody = effectiveBlocks.takeIf { usingTranslatedBody },
                                        wafUnlockInProgress = wafUnlockInProgress,
                                        wafRemainingSeconds = wafRemainingSeconds,
                                        podcastEntry = podcastEntry,
                                        playbackState = playbackState,
                                        onPodcastPlayPause = onPodcastPlayPause,
                                        onPodcastSeek = onPodcastSeek,
                                        onPodcastExpand = onPodcastExpand,
                                        onPodcastRetry = onPodcastRetry,
                                        onTogglePodcastFavorite = onTogglePodcastFavorite,
                                        articlePodcastCardSelectedState = articlePodcastCardSelectedState,
                                        articleFullscreenGallery = articleFullscreenGallery,
                                        mediaGalleryItems = mediaGalleryItems,
                                        galleryBlocks = galleryBlocks,
                                        articleInsight = articleInsight,
                                        articleInsights = articleInsights,
                                        relevanceAnchorTagToTopic = relevanceAnchorTagToTopic,
                                        relevanceAnchorCustomTopics = relevanceAnchorCustomTopics,
                                        suppressBodyListMotion = suppressBodyListMotion,
                                        backToTopMotionSuppress = backToTopMotionSuppress,
                                        mediaDecodeReady = mediaDecodeReady,
                                        scope = scope,
                                        viewModel = viewModel,
                                        articleSession = articleSession,
                                        isDark = isDark,
                                        cachedArticleMapState = cachedArticleMapState,
                                        restoreVeiled = restoreVeiled,
                                    )
                                    }
                                    }
                                    }
                                }
                            }
                        }
                    }
                } else {
                        // 文章为空时的占位
                    }
                }  // 结束content lambda
            )  // 结束Scaffold
        },
        overlayContent = {
        // 列表采样层外的圆钮，与顶栏同一条玻璃；须画在顶栏之下，滑到顶栏后面时被顶栏盖住。
        ArticleListChromeHost()
        // TopBar层（在内容上层）；正文主干仍在上方 Scaffold lambda，组合边界见 [ArticleScreenTopChrome]
        ArticleScreenTopChrome(
            article = article,
            onBack = onBack,
            onTopBarHeightChange = { h ->
                topBarHeightDp = h
                articleTopBarHeightByOrientation[articleOrientation] = h
                lastMeasuredArticleTopBarHeight = h
            },
            onTopBarBottomInWindowPx = { bottomPx ->
                ArticleFullscreenGalleryAnchorRegistry.updateContentViewportTopInWindow(bottomPx)
            },
            titleContent = if (article != null) {
                { ArticleTopBarTitle(article = article, state = state, showTitleInBar = showTitleInBar) }
            } else null,
            actions = if (article != null) {
                {
                    androidx.compose.runtime.key(article.link) {
                        ArticleTopBarActions(
                            overflowExpanded = moreExpanded,
                            onOpenOverflowMenu = { moreExpanded = true },
                            onOverflowDismiss = { moreExpanded = false },
                            overflowMenu = {
                                ArticleOverflowMenuItems(
                                    article = article,
                                    state = state,
                                    resolvedBlocksForTranslation = translationBlocksSnapshot.value,
                                    onDismissMenu = { moreExpanded = false },
                                    viewModel = viewModel,
                                    onGeneratePodcast = onGeneratePodcast,
                                    onAddQuestion = ::addQuestionToBox,
                                    onAddReadLater = ::addArticleToReadLater,
                                    onToggleNotInterested = { viewModel.toggleNotInterested(article.link) },
                                    isNotInterested = article.link in state.feed.notInterestedLinks,
                                    isArticleReloading = state.article.isArticleReloading,
                                )
                            },
                        )
                    }
                }
            } else null,
        )
        if (article != null && state.article.fileBody is ArticleFileBody.PdfReady) {
            val pdfChrome = rememberArticlePdfChrome(pdfSession)
            if (state.article.selectedArticle?.link == article.link && pdfScrollStore.firstContentDrawn) {
                com.xmankevin.lightspot.ui.business.ArticlePdfFavoriteOverlay(
                    entry = pdfFavoriteSummary,
                    scrollStore = pdfSession,
                    chrome = pdfChrome,
                    modifier = Modifier.align(Alignment.TopCenter)
                        .then(if (maxContentWidth != Dp.Unspecified) Modifier.widthIn(max = maxContentWidth) else Modifier)
                        .padding(top = topBarHeightDp, bottom = navBarBottom),
                )
            }
            ArticlePdfFastScroller(
                scrollStore = pdfScrollStore,
                chrome = pdfChrome,
                cliId = "article.pdf.scrub",
                trackCliId = "article.pdf.scrub.track",
            )
            ArticlePdfBackToTop(
                scrollStore = pdfScrollStore,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp),
                cliId = "list.top.article",
            )
        } else if (article != null) {
            UnifiedBackToTop(
                listState = nativeListState,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp),
                cliId = "list.top.article",
                // 滚动结束后立即清 programmatic，以便顶栏标题马上消失；
                // animateItem 抑制改由 [backToTopMotionSuppress] 单独延长（≥320ms，见 spec）。
                postScrollMotionSuppressMs = 0L,
                onBackToTopScrollInProgressChange = { inProgress ->
                    if (inProgress) {
                        backToTopMotionSuppressJob?.cancel()
                        backToTopScrollInProgress = true
                        backToTopMotionSuppress = true
                        showTitleInBar = false
                    } else {
                        backToTopScrollInProgress = false
                        backToTopMotionSuppressJob = scope.launch {
                            delay(InferenceTaskListGroupPlacementDurationMs.toLong())
                            backToTopMotionSuppress = false
                        }
                        showTitleInBar = resolveArticleTopBarTitleVisible(
                            backToTopInProgress = false,
                            firstVisibleItemIndex = nativeListState.firstVisibleItemIndex,
                        )
                    }
                },
            )
        }
        },
    )
    }
}
