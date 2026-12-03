package com.xmankevin.lightspot.ui.article
import com.xmankevin.lightspot.data.article.ArticleLeadingTitlePolicy
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.ui.unified.UnifiedTipBanner
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.ArticleInsightLlmPolicy
import com.xmankevin.lightspot.data.insight.article.buildMergedArticleInsightDisplay
import com.xmankevin.lightspot.data.insight.article.resolveFavoriteInsightCardLines
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.ui.business.UnifiedPodcastCard
import com.xmankevin.lightspot.ui.business.ArticleTableBlockView
import com.xmankevin.lightspot.ui.unified.ContentAreaHorizontalPadding
import com.xmankevin.lightspot.ui.business.UnifiedAiInsightCard
import com.xmankevin.lightspot.ui.unified.LocalProgrammaticScrollInProgress
import com.xmankevin.lightspot.ui.unified.LocalListScrollInProgress
import com.xmankevin.lightspot.ui.unified.ListItemMotionSpecs
import com.xmankevin.lightspot.ui.unified.rememberListItemMotionSpecs
import com.xmankevin.lightspot.data.article.ArticleWafResolveTimeoutMs
// 首屏按“内容重量预算”挂载：重媒体块更少、纯文本可更多，避免进入详情时首帧被重组件挤爆。
private const val INITIAL_RENDER_SCORE_BUDGET = 5
// 空闲自动预补齐，分多帧摊平压力；目标上限 IDLE_TARGET
private const val IDLE_APPEND_CHUNK = 4
private const val IDLE_TARGET = 24
// 用户滚动到接近底部时每次追加 12；避免单次扩容再次形成大卡帧
private const val LOAD_MORE_CHUNK = 12

private fun initialRenderWeight(block: ArticleBlock): Int = when (block) {
    is ArticleBlock.EmbedWebBlock -> 4
    is ArticleBlock.EventCardBlock -> 1
    is ArticleBlock.VideoBlock -> 4
    is ArticleBlock.ImageBlock -> 4
    is ArticleBlock.TableBlock -> 3
    is ArticleBlock.CollapsibleBlock -> 2
    is ArticleBlock.QuoteBlock -> 2
    else -> 1
}

internal fun computeInitialRenderBlockCount(blocks: List<ArticleBlock>): Int {
    if (blocks.isEmpty()) return 0
    var score = 0
    var count = 0
    for (block in blocks) {
        score += initialRenderWeight(block)
        count += 1
        if (score >= INITIAL_RENDER_SCORE_BUDGET) break
    }
    return count.coerceIn(1, blocks.size)
}

/** 文章页：正文大标题（ArticleTitleView）与下方首块元信息（收藏标签/总结等）之间的额外竖向间距。 */
private val ArticleMetaSpacingBelowTitle = 12.dp

/**
 * WAF 浏览器解锁进度文案。剩余秒数由 [ArticleWafResolveTimeoutMs] 预算换算；
 * 预算耗尽（判定失败前的最后一轮）不再报数，避免出现「还需 0 秒」。
 */
internal fun articleFullTextUnlockTipText(remainingSeconds: Int, clientRender: Boolean = false): String {
    val action = if (clientRender) "正在渲染原网页并加载全文" else "正在通过源站验证并加载全文"
    return if (remainingSeconds > 0) "$action，预计还需 $remainingSeconds 秒" else "$action，请稍候"
}

/**
 * 文章页：元信息区块（AI 速览 / AI 收藏 / AI 播客）之间，以及末块与 [ArticleSummaryDivider]、分割线与正文之间的统一竖向间距。
 */
private val ArticleMetaSpacingAboveMetaDivider = 20.dp

internal fun articleBlockStableKey(block: ArticleBlock, occurrenceIndex: Int): String =
    com.xmankevin.lightspot.data.article.articleBlockStableKey(block, occurrenceIndex)

/** 正文跨段落选区文档内须排除的块（图/视频/嵌入等）；文本块留在同一 SelectionContainer。 */
internal fun ArticleBlock.excludesArticleBodyTextSelection(): Boolean = when (this) {
    is ArticleBlock.VideoBlock,
    is ArticleBlock.SvgBlock,
    is ArticleBlock.AudioBlock,
    is ArticleBlock.EmbedWebBlock,
    is ArticleBlock.MiniProgramBlock,
    is ArticleBlock.EventCardBlock,
    is ArticleBlock.AuthorCardBlock,
    is ArticleBlock.DividerBlock -> true
    else -> false
}

internal fun buildArticleBlockStableKeys(blocks: List<ArticleBlock>): List<String> =
    com.xmankevin.lightspot.data.article.buildArticleBlockStableKeys(blocks)

/**
 * 是否展示文章页 AI 速览卡：无速览数据则不展示；若收藏已生成**标签与一句话总结**则隐藏，避免与上方收藏区重复。
 */
fun shouldShowArticleInsightCard(
    articleInsight: ArticleInsight?,
    autoSummaryEntry: FavoriteAutoSummaryEntry?,
): Boolean {
    if (articleInsight == null) return false
    if (ArticleInsightLlmPolicy.isInsightDisplaySuppressedStaleness(articleInsight.meta.stalenessHint)) return false
    val tags = autoSummaryEntry?.tags.orEmpty()
    val line = com.xmankevin.lightspot.data.llm.favoritesummary.stripFavoriteWordCountTail(
        autoSummaryEntry?.oneLineSummary?.trim().orEmpty(),
    )
    if (tags.isNotEmpty() && line.isNotBlank()) return false
    return true
}

/** 计算原生文章列表总项数（标题 + 收藏洞察槽 + 播客槽 + AI 速览槽 + 分割线槽 + 正文选区文档 1 项）。 */
@Suppress("UNUSED_PARAMETER")
fun itemCount(
    blocksSize: Int,
    displayTitle: String?,
    autoSummaryEntry: FavoriteAutoSummaryEntry?,
    podcastEntry: PodcastEntry? = null,
    articleInsight: ArticleInsight? = null
): Int {
    var n = if (blocksSize > 0) 1 else 0
    if (!displayTitle.isNullOrBlank()) n += 1
    n += 4 // article_favorite_insight、article_podcast、article_insight_merged、article_meta_divider 四槽固定（无内容时高度为 0）
    return n
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class)
@Composable
fun ArticleBlockList(
    blocks: List<ArticleBlock>,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(bottom = 16.dp),
    displayTitle: String? = null,
    /** WAF 浏览器 challenge 执行期间，在标题下方展示非阻塞进度提示。 */
    fullTextLoading: Boolean = false,
    fullTextLoadingClientRender: Boolean = false,
    /**
     * 解锁预算剩余秒数（≤0 表示未知/已耗尽）。以 lambda 形式延迟读取：
     * 1Hz 倒计时只重组提示条所在 item，正文块不受影响。
     */
    fullTextLoadingRemainingSeconds: () -> Int = { 0 },
    autoSummaryEntry: FavoriteAutoSummaryEntry? = null,
    podcastEntry: PodcastEntry? = null,
    playbackState: PlaybackState = PlaybackState(),
    onPodcastPlayPause: () -> Unit = {},
    onPodcastSeek: (Long) -> Unit = {},
    onPodcastExpand: () -> Unit = {},
    onPodcastRetry: () -> Unit = {},
    podcastCardSelected: Boolean = false,
    onPodcastCardSelect: () -> Unit = {},
    onToggleFavorite: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    onImageClick: ((String, IntRect) -> Unit)? = null,
    onSvgClick: ((Int, IntRect) -> Unit)? = null,
    onLinkClick: ((String) -> Unit)? = null,
    /** 视频 Unsupported / cleartext 分支降级为系统浏览器时使用；未提供则回退到 [onLinkClick] */
    onOpenExternalUrl: ((String) -> Unit)? = null,
    cachedArticles: Map<String, FeedItem>? = null,
    readLinks: Set<String> = emptySet(),
    favoriteLinks: Set<String> = emptySet(),
    onOpenArticle: ((FeedItem) -> Unit)? = null,
    currentArticle: FeedItem? = null,
    articleInsight: ArticleInsight? = null,
    /** 正文内嵌资讯卡片与其它 link 的 AI 速览；与首页资讯列表同源 */
    articleInsights: Map<String, ArticleInsight> = emptyMap(),
    /** 首个媒体真正就绪（首图解码成功/视频首帧可见）时回调，用于详情页进入分段耗时埋点。 */
    onFirstMediaReady: ((String) -> Unit)? = null,
    relevanceAnchorTagToTopic: Map<String, String> = emptyMap(),
    relevanceAnchorCustomTopics: Set<String> = emptySet(),
    /** 文章关闭动画期（isArticleClosing=true）开始时提前 destroy 嵌入 WebView pool，
     *  把 WebView.destroy() 的开销从 finalizeCloseArticle 的 onForgotten 抠出来，分摊到关闭动画 400ms 内。
     *  关闭期屏面由 HomeSnapshotLayer 覆盖，不会影响用户可见画面。 */
    isArticleClosing: Boolean = false,
    /** 全文 merge 等原地换块时抑制元信息/标题区 animateItem，避免预览→全文整页闪一下。 */
    suppressBodyListMotion: Boolean = false,
    /** false 时暂缓首图/视频封面解码，与 LazyColumn 首 measure 错峰。 */
    allowMediaDecode: Boolean = true,
) {
    val context = LocalContext.current
    val blocks = remember(displayTitle, blocks) {
        ArticleLeadingTitlePolicy.dropDuplicateLeadingHeadings(displayTitle, blocks)
    }
    val embedWebViewPool = remember { ArticleEmbedWebViewPool(context) }
    DisposableEffect(currentArticle?.link) {
        onDispose { embedWebViewPool.destroyAll() }
    }
    LaunchedEffect(isArticleClosing) {
        if (isArticleClosing) embedWebViewPool.destroyAll()
    }
    // 超长文章分段加载：初始按内容重量预算挂载，滚动到底部时追加 LOAD_MORE_CHUNK 个
    val tableHorizontalScrollStates = remember { mutableMapOf<String, ScrollState>() }
    val listMotion = rememberListItemMotionSpecs()
    val programmaticScrollInProgress = LocalProgrammaticScrollInProgress.current
    val listScrollInProgress = LocalListScrollInProgress.current
    // 全文 merge、回到顶部、用户滑动期间：正文块禁用 Lazy animateItem，避免位移与解码叠帧抖动。
    val skipBodyListMotion = suppressBodyListMotion || programmaticScrollInProgress || listScrollInProgress
    // Fix Bug 1/4: 不用 remember(link) 缓存，直接响应实时数据。
    // remember(link) 会在 autoSummaryEntry/articleInsight 到达后仍返回首帧的 false，导致动画意外播放。
    val skipMetaItemMotion = programmaticScrollInProgress ||
        listScrollInProgress ||
        suppressBodyListMotion ||
        !autoSummaryEntry?.tags.isNullOrEmpty() ||
        autoSummaryEntry?.oneLineSummary?.isNotBlank() == true ||
        articleInsight != null
    val metaEnter = if (skipMetaItemMotion) EnterTransition.None else articleMetaVerticalEnter
    val metaExit = if (skipMetaItemMotion) ExitTransition.None else articleMetaVerticalExit
    val totalBlocks = blocks.size
    // 标题槽同时承载全文加载提示；无标题但正在解锁时仍需该槽，故与 headerSlotCount 共用同一判定。
    val hasTitleSlot = !displayTitle.isNullOrBlank() || fullTextLoading
    // 元信息固定槽：标题（可选）+ 收藏/播客/AI 速览/分割线 四槽；正文为 1 个跨段落选区文档项。
    val headerSlotCount = (if (hasTitleSlot) 1 else 0) + 4
    val bodyItemIndex = headerSlotCount
    // 按文章 link 记忆 loadedCount：全文 merge 时块数变化不得重置，否则标题/正文 LazyColumn 整表重挂载闪变。
    val chunkRememberKey = currentArticle?.link
    var loadedCount by remember(chunkRememberKey) {
        // 大屏横竖屏切换会 dispose 并在另一子树重建本组件，loadedCount 随之重置；
        // 但 listState 由 MainActivity 单点 rememberSaveable 跨旋转保留。若仅按初始预算挂载，
        // 已恢复的深位（firstVisibleItemIndex）因对应正文块尚未挂载而被 LazyColumn 截断到顶部，表现为「回顶」。
        // 故初始挂载量按已保存滚动位置对应的正文块下标补齐，使深位可被立即恢复。
        val restoredFirstBlock = if (listState.firstVisibleItemIndex > headerSlotCount) {
            // 旧版每块一项的下标
            (listState.firstVisibleItemIndex - headerSlotCount).coerceAtLeast(0)
        } else {
            0
        }
        val restoreFloor = when {
            listState.firstVisibleItemIndex > headerSlotCount ->
                restoredFirstBlock + LOAD_MORE_CHUNK
            listState.firstVisibleItemIndex == headerSlotCount &&
                listState.firstVisibleItemScrollOffset > 0 ->
                maxOf(IDLE_TARGET, computeInitialRenderBlockCount(blocks))
            else -> 0
        }
        val mountedBefore = ArticleMountedBlockCountStore.recall(listState, chunkRememberKey, restoreFloor)
        mutableIntStateOf(maxOf(computeInitialRenderBlockCount(blocks), restoreFloor, mountedBefore).coerceAtMost(totalBlocks))
    }
    androidx.compose.runtime.SideEffect { ArticleMountedBlockCountStore.record(listState, chunkRememberKey, loadedCount) }
    // remount 时 LazyListState 内部仍保留旧 firstVisibleItemIndex/Offset，但 LazyColumn 全新 attach
    // 后自动恢复可能失败（items 高度/contentPadding 变化），导致 firstVisibleItemIndex 被重置为 0。
    // 此处捕获 attach 前的滚动位置，挂载后主动 scrollToItem 恢复，避免「回顶」。
    val restoredScrollOnMount = remember(chunkRememberKey) {
        listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
    }
    LaunchedEffect(chunkRememberKey) {
        val (idx, off) = restoredScrollOnMount
        if (idx <= 0) return@LaunchedEffect
        val targetIndex = if (idx > headerSlotCount) headerSlotCount else idx
        val targetOffset = if (idx > headerSlotCount) 0 else off
        if (listState.firstVisibleItemIndex < targetIndex) {
            listState.scrollToItem(targetIndex, targetOffset)
        }
    }
    LaunchedEffect(totalBlocks) {
        if (loadedCount > totalBlocks) {
            loadedCount = totalBlocks
        } else if (totalBlocks > loadedCount) {
            // 全文就绪：分帧扩至 idle 上限，避免一次性替换全部 item key 造成硬切。
            loadedCount = maxOf(loadedCount, minOf(IDLE_TARGET, totalBlocks))
        }
    }
    val displayBlocks = if (loadedCount < totalBlocks) blocks.subList(0, loadedCount) else blocks
    val blockKeys = remember(displayBlocks) { buildArticleBlockStableKeys(displayBlocks) }
    val splitBodyRows = rememberArticleSplitBody(displayBlocks, blockKeys)
    val splitBody = splitBodyRows != null
    val inlineReach = remember(currentArticle?.link) { ArticleInlineReachStore() }
    val nearEnd by remember(loadedCount, totalBlocks, bodyItemIndex, splitBody) {
        derivedStateOf {
            if (loadedCount >= totalBlocks) return@derivedStateOf false
            val info = listState.layoutInfo
            if (splitBody) {
                val last = info.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf false
                return@derivedStateOf last.index >= info.totalItemsCount - 1
            }
            val body = info.visibleItemsInfo.firstOrNull { it.index == bodyItemIndex }
                ?: return@derivedStateOf false
            val remainingBelow = (body.offset + body.size) - info.viewportEndOffset
            remainingBelow < 1200
        }
    }
    LaunchedEffect(currentArticle?.link, totalBlocks) {
        snapshotFlow { nearEnd }
            .distinctUntilChanged()
            .filter { it }
            .collect {
                loadedCount = (loadedCount + LOAD_MORE_CHUNK).coerceAtMost(totalBlocks)
            }
    }
    // 空闲预补齐：用户未主动滚动时，分多帧把 loadedCount 摊平补到 IDLE_TARGET，
    // 避免 nearEnd 触发时再集中扩容一次造成二次卡顿。每批间隔 2 帧，保证上一批 measure 完成。
    LaunchedEffect(currentArticle?.link, totalBlocks, loadedCount, skipBodyListMotion) {
        if (skipBodyListMotion) return@LaunchedEffect
        val idleCap = kotlin.math.min(IDLE_TARGET, totalBlocks)
        if (loadedCount >= idleCap) return@LaunchedEffect
        repeat(2) { withFrameNanos { } }
        loadedCount = (loadedCount + IDLE_APPEND_CHUNK).coerceAtMost(idleCap)
    }
    val showArticleInsightCard = remember(articleInsight, autoSummaryEntry) {
        shouldShowArticleInsightCard(articleInsight, autoSummaryEntry)
    }
    var rememberedPodcast by remember { mutableStateOf<PodcastEntry?>(null) }
    LaunchedEffect(podcastEntry) {
        if (podcastEntry != null) {
            rememberedPodcast = podcastEntry
        }
    }
    var rememberedInsight by remember { mutableStateOf<ArticleInsight?>(null) }
    var firstMediaReadyReported by remember(currentArticle?.link) { mutableStateOf(false) }
    LaunchedEffect(articleInsight, showArticleInsightCard) {
        if (showArticleInsightCard && articleInsight != null) {
            rememberedInsight = articleInsight
        }
    }

    val bodyBlockContent: @Composable (Int, Modifier) -> Unit = { index, blockModifier ->
        val block = displayBlocks[index]
        val blockKey = blockKeys[index]
        if (block is ArticleBlock.TableBlock) {
            val hScroll = tableHorizontalScrollStates.getOrPut(blockKey) {
                ScrollState(0)
            }
            ArticleTableBlockView(
                block = block,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TableBlockHorizontalPadding),
                horizontalScrollState = hScroll,
                onLinkClick = onLinkClick,
                cachedArticles = cachedArticles,
                articleLink = currentArticle?.link,
                onImageClick = onImageClick,
            )
        } else {
            RenderBlock(
                block = block,
                modifier = blockModifier,
                onImageClick = onImageClick,
                onSvgClick = onSvgClick,
                onLinkClick = onLinkClick,
                cachedArticles = cachedArticles,
                readLinks = readLinks,
                favoriteLinks = favoriteLinks,
                onOpenArticle = onOpenArticle,
                currentArticle = currentArticle,
                articleInsights = articleInsights,
                embedWebViewPool = embedWebViewPool,
                listState = listState,
                blockId = blockKey,
                blockIndexInList = index,
                onOpenExternalUrl = onOpenExternalUrl ?: onLinkClick,
                onMediaRenderReady = { mediaType ->
                    if (!firstMediaReadyReported) {
                        firstMediaReadyReported = true
                        onFirstMediaReady?.invoke(mediaType)
                    }
                },
                // 进页错峰只看 allowMediaDecode。禁止用 listScrollInProgress
                // 拆正文 SDR 图（会把 Coil 换成灰块，松手再挂 → GC/弹簧与回顶动画卡死）。
                // 视频封面拆不拆由 VideoBlock.shouldKeepArticleVideoCoverChrome 决定。
                mediaDecodeAllowed = allowMediaDecode,
                suppressBodyListMotion = skipBodyListMotion,
            )
        }
    }

    // 正文跨段落选区：整篇已加载正文共用一份 SelectionContainer，不得包住 LazyColumn；
    // 含行内图时两图之间的文字各合成一项、共用一份（[groupArticleBodyRows]）。
    // 图/视频等走 DisableSelection；AI 速览/收藏在文档外各自 SelectableCopyText。
    val articleTextToolbar = rememberClampedArticleTextToolbar()
    CompositionLocalProvider(
        LocalBringIntoViewSpec provides ArticleBodyBringIntoViewSpec,
        LocalTextToolbar provides articleTextToolbar,
    ) {
    if (splitBodyRows != null) {
        ArticleInlineLookahead(
            urls = splitBodyRows.imageUrls,
            listState = listState,
            articleLink = currentArticle?.link,
            reach = inlineReach,
            mediaDecodeAllowed = allowMediaDecode,
        )
    }
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .articleDismissSelectionOnTap(),
        contentPadding = contentPadding,
        content = {
            // 顺序：大标题 → 收藏标签 + 一句话总结 → 文章播客 → AI 速览 → 分割线 → 正文
            if (hasTitleSlot) {
                item(key = "article_title_${currentArticle?.link}", contentType = "title") {
                    Column(
                        modifier = articleListItemMotionModifier(
                            skipMotion = skipBodyListMotion,
                            listMotion = listMotion,
                            base = Modifier.fillMaxWidth(),
                        ),
                    ) {
                        displayTitle?.takeIf { it.isNotBlank() }?.let { ArticleTitleView(title = it) }
                        // 水平内边距与标题/正文内容区对齐；上下留白对称到 [ArticleMetaSpacingBelowTitle]：
                        // 上 = 标题自带 8dp + 本条 top，下 = 下一槽 top 12dp。
                        // 显隐由 UnifiedTipBanner 统一 280ms 淡入+顶展开 / 淡出+顶收起驱动，收起时正文随之上移。
                        UnifiedTipBanner(
                            visible = fullTextLoading,
                            text = articleFullTextUnlockTipText(fullTextLoadingRemainingSeconds(), fullTextLoadingClientRender),
                            icon = Icons.Default.Refresh,
                            modifier = Modifier
                                .padding(top = ArticleMetaSpacingBelowTitle - ArticleTitleVerticalPadding)
                                .padding(horizontal = ContentAreaHorizontalPadding),
                        )
                    }
                }
            }
            item(key = "article_favorite_insight", contentType = "favorite_insight") {
                val hasTags = !autoSummaryEntry?.tags.isNullOrEmpty()
                val hasSummary = autoSummaryEntry?.oneLineSummary?.isNotBlank() == true
                val showFavoriteInsight = hasTags || hasSummary
                Column(
                    modifier = articleListItemMotionModifier(
                        skipMotion = skipBodyListMotion,
                        listMotion = listMotion,
                        base = Modifier
                            .fillMaxWidth()
                            .padding(top = if (hasTitleSlot) ArticleMetaSpacingBelowTitle else 0.dp),
                    ),
                ) {
                    AnimatedVisibility(
                        visible = showFavoriteInsight,
                        enter = if (skipBodyListMotion || skipMetaItemMotion) EnterTransition.None else metaEnter,
                        exit = if (skipBodyListMotion || skipMetaItemMotion) ExitTransition.None else metaExit
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            val (favoriteBodyLines, favoriteRelevanceLines) = resolveFavoriteInsightCardLines(
                                autoSummaryEntry = autoSummaryEntry,
                                articleInsight = articleInsight,
                            )
                            UnifiedAiInsightCard(
                                title = AiCapability.FAVORITE_SUMMARY.displayName,
                                titleIcon = Icons.Default.Star,
                                metaTags = emptyList(),
                                bodyLines = favoriteBodyLines,
                                relevanceLines = favoriteRelevanceLines,
                                footer = autoSummaryEntry?.tags?.takeIf { it.isNotEmpty() }?.let { tags ->
                                    {
                                        FavoriteInsightTagsFooter(
                                            tags = tags,
                                            animateTagAppearances = !skipBodyListMotion && !skipMetaItemMotion,
                                        )
                                    }
                                },
                            )
                            Spacer(Modifier.height(ArticleMetaSpacingAboveMetaDivider))
                        }
                    }
                }
            }
            item(key = "article_podcast", contentType = "podcast") {
                val articleMetaByLink = remember(currentArticle, cachedArticles) {
                    (listOfNotNull(currentArticle) + (cachedArticles?.values?.toList() ?: emptyList()))
                        .associate { it.link to (it.source to it.pubDate) }
                }
                Column(
                    modifier = articleListItemMotionModifier(
                        skipMotion = skipBodyListMotion,
                        listMotion = listMotion,
                        base = Modifier.fillMaxWidth(),
                    ),
                ) {
                    AnimatedVisibility(
                        visible = podcastEntry != null,
                        enter = if (skipBodyListMotion || skipMetaItemMotion) EnterTransition.None else articleMetaVerticalEnter,
                        exit = if (skipBodyListMotion || skipMetaItemMotion) ExitTransition.None else articleMetaVerticalExit
                    ) {
                        val entry = podcastEntry ?: rememberedPodcast
                        if (entry != null) {
                            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                UnifiedPodcastCard(
                                    entry = entry,
                                    playbackState = playbackState,
                                    onPlayPause = onPodcastPlayPause,
                                    onSeek = onPodcastSeek,
                                    onExpand = onPodcastExpand,
                                    onRetry = onPodcastRetry,
                                    showSkipControls = false, // 文章页不展示上一首/下一首，仅保留播放/进度/10秒/全屏
                                    articleMetaByLink = articleMetaByLink,
                                    isSelected = podcastCardSelected,
                                    onSelect = onPodcastCardSelect,
                                    useCompactTitleForArticlePodcast = true, // 文章页内仅显示「文章播客」，不重复文章标题
                                    showArticleMetaInHeader = false, // 文章内容页不显示来源、时间，仅保留标题与收藏
                                    onToggleFavorite = onToggleFavorite,
                                    isFavorite = isFavorite,
                                    registerEntryAnchor = false,
                                )
                                Spacer(Modifier.height(ArticleMetaSpacingAboveMetaDivider))
                            }
                        }
                    }
                }
            }
            item(key = "article_insight_merged", contentType = "article_insight") {
                Column(
                    modifier = articleListItemMotionModifier(
                        skipMotion = skipBodyListMotion,
                        listMotion = listMotion,
                        base = Modifier.fillMaxWidth(),
                    ),
                ) {
                    if (showArticleInsightCard) {
                        val insight = articleInsight ?: rememberedInsight
                        if (insight != null) {
                            val mergedInsight = buildMergedArticleInsightDisplay(
                                insight,
                                relevanceAnchorTagToTopic,
                                relevanceAnchorCustomTopics,
                                currentTitle = currentArticle?.title.orEmpty(),
                                currentDescription = currentArticle?.description.orEmpty(),
                            )
                            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                UnifiedAiInsightCard(
                                    title = mergedInsight.title,
                                    titleIcon = Icons.SpeedRead,
                                    body = "",
                                    footer = null,
                                    metaTags = mergedInsight.metaTags,
                                    bodyLines = mergedInsight.bodyLines,
                                    relevanceLines = mergedInsight.relevanceLines,
                                )
                                Spacer(Modifier.height(ArticleMetaSpacingAboveMetaDivider))
                            }
                        }
                    }
                }
            }
            item(key = "article_meta_divider", contentType = "divider") {
                Column(
                    modifier = articleListItemMotionModifier(
                        skipMotion = skipBodyListMotion,
                        listMotion = listMotion,
                        base = Modifier.fillMaxWidth(),
                    ),
                ) {
                    val showMetaDivider =
                        !autoSummaryEntry?.tags.isNullOrEmpty() ||
                            autoSummaryEntry?.oneLineSummary?.isNotBlank() == true ||
                            podcastEntry != null ||
                            showArticleInsightCard
                    if (showMetaDivider) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ArticleSummaryDivider()
                            Spacer(Modifier.height(ArticleMetaSpacingAboveMetaDivider))
                        }
                    }
                }
            }
            if (displayBlocks.isNotEmpty() && !splitBody) {
                item(key = ArticleBodyDocumentItemKey, contentType = "body_document") {
                    key(currentArticle?.link) {
                        SelectionContainer {
                            Column(
                                modifier = articleBodyItemMotionModifier(
                                    skipMotion = skipBodyListMotion,
                                    listMotion = listMotion,
                                    base = Modifier.fillMaxWidth(),
                                ).articleBodyAnchorBody(listState, currentArticle?.link),
                            ) {
                                displayBlocks.forEachIndexed { index, block ->
                                    val blockKey = blockKeys[index]
                                    key(blockKey) {
                                        val blockModifier = Modifier
                                            .articleBodyAnchorBlock(listState, currentArticle?.link, index)
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                        if (block.excludesArticleBodyTextSelection()) {
                                            DisableSelection { bodyBlockContent(index, blockModifier) }
                                        } else {
                                            bodyBlockContent(index, blockModifier)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (splitBodyRows != null) {
                articleSplitBodyItems(
                    split = splitBodyRows,
                    reach = inlineReach,
                    skipMotion = skipBodyListMotion,
                    listMotion = listMotion,
                    excludesSelection = { displayBlocks[it].excludesArticleBodyTextSelection() },
                    blockContent = bodyBlockContent,
                    onLinkClick = onLinkClick,
                    cachedArticles = cachedArticles,
                    articleLink = currentArticle?.link,
                    onImageClick = onImageClick,
                    mediaDecodeAllowed = allowMediaDecode,
                )
            }
        }
    )
    }
}

/** 正文表格块与 [ArticleBlockList] 列宽测算共用的水平内边距。 */
private val TableBlockHorizontalPadding = 16.dp

