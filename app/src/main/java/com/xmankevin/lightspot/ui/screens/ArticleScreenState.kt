package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.article.isRepeatableArticleToast
import com.xmankevin.lightspot.ui.article.isTranslationOrLanguageToast
import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.parser.ArticleContentQualityGate
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FeedCacheItemsPersistence
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.data.article.ARTICLE_BLOCK_CACHE_VERSION
import com.xmankevin.lightspot.data.article.ArticleBodyReadabilityPolicy
import com.xmankevin.lightspot.data.article.readableSummaryBody
import com.xmankevin.lightspot.data.article.readableCachedBody
import com.xmankevin.lightspot.data.article.SummaryOnlyArticlePolicy
import com.xmankevin.lightspot.ui.article.ArticleTitleView
import android.view.View
import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import com.xmankevin.lightspot.ui.unified.SelectableCopyText
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import com.xmankevin.lightspot.ui.unified.readingContentTransition
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import com.xmankevin.lightspot.ui.unified.LocalProgrammaticScrollInProgress
import androidx.compose.foundation.layout.size
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.data.article.ArticleTranslatedDisplayCopy
import com.xmankevin.lightspot.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import androidx.compose.runtime.setValue
import com.xmankevin.lightspot.util.display.resolveArticleBlocksForUi
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable



internal data class ArticleBlocksStateHolder(
    val articleBlocks: List<ArticleBlock>?,
    /** 会话原文正文；与页面正文内容相同时是同一个对象。看图与译文对齐都取这一份。 */
    val sessionBlocks: List<ArticleBlock>?,
    val translatedArticleBlocks: MutableState<List<ArticleBlock>?>,
    val nativeArticleEnabled: MutableState<Boolean>,
    /** 当前正文块是否为全文版本（与 [FeedItem.preloadedBlocksIsFullText] / 磁盘缓存对齐）。 */
    val isFullTextVersion: Boolean,
    val cachePending: Boolean,
    val pending: Boolean,
    val failed: Boolean,
)

internal fun buildQuickPreviewBlocks(description: String?): List<ArticleBlock> {
    val plain = description
        ?.replace(Regex("<[^>]+>"), " ")
        .orEmpty()
    val normalized = if ('&' in plain) org.jsoup.parser.Parser.unescapeEntities(plain, false) else plain
    if (normalized.isBlank()) return emptyList()
    val lines = normalized
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .filterNot(ArticleBodyReadabilityPolicy::isFeedLinkField)
        .take(3)
    return lines.map { line ->
        ArticleBlock.ParagraphBlock(
            spans = listOf(SpanSegment.TextSpan(line.take(280)))
        )
    }.toList()
}

/**
 * 浏览器解锁产出的 DOM 未通过质量门控时，是否还值得带 WAF token 走一次 OkHttp。
 * 需已握有可复用 token，且每篇仅重试一次，避免 WebView 与 OkHttp 互相触发。
 */
internal fun shouldRetryFullTextWithWafToken(
    alreadyRetried: Boolean,
    hasReusableWafToken: Boolean,
): Boolean = !alreadyRetried && hasReusableWafToken

internal fun shouldAttemptBackgroundFullFetch(
    baseBlocksResolved: Boolean,
    isFullTextVersion: Boolean,
    currentBlocks: List<ArticleBlock>,
    session: ArticleState? = null,
): Boolean {
    if (!baseBlocksResolved) return false
    if (isFullTextVersion) return false
    // RSS 预览与文件缓存并行读取。预览先就绪不能抢在 PDF 分流前发起网页请求。
    if (session != null && (session.openingBodyCachePending || session.fileBody != null ||
            session.preloadedBlocksSettled || session.wafUnlockInProgress)
    ) return false
    return true
}

internal data class ArticleScreenState(
    val feed: FeedState, val article: ArticleState, val translation: TranslationState,
    val favoriteToastMessage: String? = null, val toastMessage: String? = null,
    val favoriteAutoSummaryGenerating: Boolean = false, val favoriteAutoSummarySkipReason: String? = null,
)

@Composable
internal fun rememberArticleBlocksState(
    article: FeedItem,
    state: ArticleScreenState,
    enableHeavyArticleContent: Boolean,
    articleSession: com.xmankevin.lightspot.ui.article.ArticleSessionViewModel,
): ArticleBlocksStateHolder {
    val articleMedia = com.xmankevin.lightspot.ui.business.media.LocalArticleMedia.current
    val reloadGen = state.article.contentReloadGeneration
    val quickPreviewBlocks = remember(article.link, article.description, article.title, reloadGen) {
        buildQuickPreviewBlocks(article.description).takeIf { ArticleBodyReadabilityPolicy.hasContent(it, article.title) }
    }
    val blocksBelongToThisArticle = state.article.selectedArticle?.link == article.link
    val sessionPreloaded = remember(article.link, article.title, blocksBelongToThisArticle, state.article.preloadedBlocks) {
        state.article.preloadedBlocks?.takeIf {
            blocksBelongToThisArticle && ArticleBodyReadabilityPolicy.hasContent(it, article.title)
        }
    }
    val articleBlocks = remember(article.link, reloadGen) {
        mutableStateOf(sessionPreloaded ?: quickPreviewBlocks)
    }
    // 会话正文与页面已读出的正文内容相同时沿用页面那份对象。Compose 判参数和副作用键时内容相等即视为未变，
    // 不会换存下的旧对象；换成内容相同的新对象后，每次重组都要逐块比完整篇正文，开篇还会整篇重组一遍。
    val preloaded = remember(sessionPreloaded) {
        val local = articleBlocks.value
        if (sessionPreloaded != null && local != null && sessionPreloaded !== local && sessionPreloaded == local) {
            local
        } else {
            sessionPreloaded
        }
    }
    val translatedArticleBlocks = remember(article.link, reloadGen) { mutableStateOf<List<ArticleBlock>?>(null) }
    LaunchedEffect(article.link, reloadGen, state.article.preloadedTranslatedBlocks, state.article.selectedArticle?.link) {
        if (state.article.selectedArticle?.link != article.link) return@LaunchedEffect
        val pre = state.article.preloadedTranslatedBlocks
        translatedArticleBlocks.value = if (pre != null) pre else null
    }
    val nativeArticleEnabled = remember(article.link, reloadGen) {
        mutableStateOf(state.article.preloadedNativeArticleEnabled ?: true)
    }
    var baseBlocksResolved by remember(article.link, reloadGen) {
        mutableStateOf(preloaded != null)
    }
    val isFullTextVersion = remember(article.link, reloadGen) {
        mutableStateOf(preloaded != null && state.article.preloadedBlocksIsFullText)
    }
    var fetchComplete by remember(article.link, reloadGen) { mutableStateOf(false) }
    var fetchFailed by remember(article.link, reloadGen) { mutableStateOf(false) }
    LaunchedEffect(article.link, reloadGen, preloaded, state.article.preloadedBlocksIsFullText) {
        if (preloaded != null && (!isFullTextVersion.value || state.article.preloadedBlocksIsFullText)) {
            articleBlocks.value = preloaded
            baseBlocksResolved = true
            if (state.article.preloadedBlocksIsFullText) isFullTextVersion.value = true
        }
    }
    // 转场期间即启动磁盘解析（与 slide 动画并行），重正文 UI 仍由 enableHeavyArticleContent 门控。
    LaunchedEffect(article.link, reloadGen, state.article.isArticleReloading) {
        if (state.article.isArticleReloading) return@LaunchedEffect
        if (baseBlocksResolved) return@LaunchedEffect
        yield()
        if (baseBlocksResolved) return@LaunchedEffect
        val result = com.xmankevin.lightspot.util.perf.PerfTrace.ioSection("Article.blocks.diskResolve") {
            runCatchingCancellable {
                resolveDiskBlocks(articleSession, article, articleMedia)
            }
        }.getOrElse {
            Log.w(ARTICLE_DEBUG_TAG, "disk body resolution failed", it)
            emptyList<ArticleBlock>() to false
        }
        if (baseBlocksResolved) return@LaunchedEffect
        baseBlocksResolved = true
        com.xmankevin.lightspot.util.perf.PerfLog.mark("openArticle", "blocksResolved n=${result.first.size}")
        if (ArticleBodyReadabilityPolicy.hasContent(result.first, article.title)) {
            articleBlocks.value = result.first
            if (result.second) isFullTextVersion.value = true
        }
    }
    // 页面只为已解析的预览补全文；会话已完成或进入网页/文件通道时不再发起第二次请求。
    val current = articleBlocks.value
    val needsFetch = current != null && shouldAttemptBackgroundFullFetch(
        baseBlocksResolved, isFullTextVersion.value, current,
        session = state.article.takeIf { blocksBelongToThisArticle },
    )
    LaunchedEffect(
        article.link,
        reloadGen,
        current,
        needsFetch,
        enableHeavyArticleContent,
        state.article.isArticleReloading,
    ) {
        if (state.article.isArticleReloading || !enableHeavyArticleContent ||
            !needsFetch || fetchComplete
        ) return@LaunchedEffect
        delay(80)
        val result = runCatchingCancellable {
            val mergeAttempt = com.xmankevin.lightspot.util.perf.PerfTrace.ioSection("Article.blocks.fullFetch") {
                articleSession.mergeAndPersistArticleFullTextIfBetter(
                    link = article.link,
                    title = article.title,
                    currentBlocks = current,
                )
            }
            mergeAttempt.outcome?.let { outcome ->
                val display = withContext(Dispatchers.IO) {
                    resolveArticleDisplayBlocksForUi(article.link, outcome.blocks, articleMedia)
                } ?: outcome.blocks
                if (!isFullTextVersion.value && ArticleBodyReadabilityPolicy.hasContent(display, article.title)) {
                    articleBlocks.value = display
                    if (outcome.isFullTextVersion) {
                        isFullTextVersion.value = true
                        SummaryOnlyArticlePolicy.markFullTextResolved(article.link)
                    }
                }
            }
            mergeAttempt.fetchFailed
        }.onFailure { Log.w(ARTICLE_DEBUG_TAG, "background body resolution failed", it) }
        fetchFailed = result.getOrDefault(true)
        fetchComplete = true
    }
    LaunchedEffect(
        article.link,
        state.translation.showOriginal,
        state.translation.translatedBody,
        enableHeavyArticleContent,
        articleBlocks.value,
        preloaded,
    ) {
        if (!enableHeavyArticleContent) return@LaunchedEffect
        if (state.translation.translatedBody.isBlank() || state.translation.forLink != article.link) {
            translatedArticleBlocks.value = null
            return@LaunchedEffect
        }
        if (state.translation.showOriginal) return@LaunchedEffect
        val blocksForAlign = preloaded ?: articleBlocks.value
        translatedArticleBlocks.value = runCatchingCancellable {
            resolveTranslationBlocks(articleSession, article, state.translation.translatedBody, blocksForAlign)
        }.getOrElse {
            Log.w(ARTICLE_DEBUG_TAG, "translated body resolution failed", it)
            emptyList()
        }
    }
    LaunchedEffect(Unit) {
        if (state.article.preloadedNativeArticleEnabled == null) {
            nativeArticleEnabled.value = articleSession.isNativeArticleEnabled()
        }
    }
    // 浏览器正文与停止加载在同一帧生效，不等 LaunchedEffect 再用全文替换旧预览。
    val usePreloaded = preloaded != null && (!isFullTextVersion.value || state.article.preloadedBlocksIsFullText)
    val chosenBlocks = if (usePreloaded) preloaded else articleBlocks.value
    return ArticleBlocksStateHolder(
        articleBlocks = chosenBlocks,
        sessionBlocks = preloaded,
        translatedArticleBlocks = translatedArticleBlocks,
        nativeArticleEnabled = nativeArticleEnabled,
        isFullTextVersion = if (usePreloaded) state.article.preloadedBlocksIsFullText else isFullTextVersion.value,
        cachePending = !state.article.isArticleReloading && !baseBlocksResolved && preloaded == null,
        pending = !baseBlocksResolved || (needsFetch && !fetchComplete),
        failed = fetchFailed,
    )
}

private suspend fun resolveDiskBlocks(
    articleSession: com.xmankevin.lightspot.ui.article.ArticleSessionViewModel,
    article: FeedItem,
    articleMedia: com.xmankevin.lightspot.ui.business.media.ArticleMediaFacade,
): Pair<List<ArticleBlock>, Boolean> {
    val cachedEntry = articleSession.getArticleBlockCacheEntry(article.link)
    val cached = cachedEntry?.let {
        article.readableCachedBody(it.blockVersion, it.blockJson, it.isFullTextVersion)
    }?.takeUnless { (blocks, _) ->
        com.xmankevin.lightspot.data.article.ArticleWafUnlockPolicy.isOriginErrorDocument(
            com.xmankevin.lightspot.data.insight.article.articleBlocksPlainTextForLlm(blocks, 2_000),
        )
    }
    if (cached != null) {
        val (resolved, fullText) = cached
        val display = resolveArticleDisplayBlocksForUi(article.link, resolved, articleMedia) ?: resolved
        return display to fullText
    }
    val html = articleSession.getFeedDescriptionHtml(article)
        ?: cachedEntry?.rawContentBackup?.takeIf {
            it.isNotBlank() && !com.xmankevin.lightspot.data.article.ArticleWafUnlockPolicy.isOriginErrorDocument(it)
        }
    val (normalized, resolved) = article.readableSummaryBody(html) ?: return emptyList<ArticleBlock>() to false
    // 旧解析器的全文即使暂时读不了也不能被摘要覆盖。
    if (cachedEntry?.isFullTextVersion != true) {
        articleSession.saveArticleBlockCacheEntry(
            article.link,
            ArticleBlockCacheEntry(
                blockJson = ArticleBlockJson.toJson(resolved),
                blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
                normalizeStatus = normalized.status.name,
                normalizeErrorCode = normalized.errorCode,
                migratedAt = System.currentTimeMillis(),
                rawContentBackup = (html ?: cachedEntry?.rawContentBackup)
                    ?.take(FeedCacheItemsPersistence.MAX_FEED_DESCRIPTION_HTML_CHARS),
                isFullTextVersion = false,
                contentSource = "rss_summary",
                qualityScore = ArticleContentQualityGate.evaluate(resolved, article.title).score,
            ),
        )
    }
    val display = resolveArticleDisplayBlocksForUi(article.link, resolved, articleMedia) ?: resolved
    return display to false
}

private suspend fun resolveTranslationBlocks(
    articleSession: com.xmankevin.lightspot.ui.article.ArticleSessionViewModel,
    article: FeedItem,
    translatedBody: String,
    blocksForAlign: List<ArticleBlock>?,
) = withContext(Dispatchers.IO) {
    ArticleTranslatedDisplayCopy.resolveForUi(
        link = article.link,
        translatedBody = translatedBody,
        originalBlocks = blocksForAlign,
        sidecarEntry = articleSession.getArticleDisplayCopySidecarEntry(article.link),
        persist = { json, fp -> articleSession.saveArticleTranslatedDisplayCopy(article.link, json, fp) },
    )
}

/** 正文 block 经 DCS Gateway + sidecar（与 [com.xmankevin.lightspot.data.article.ArticleSessionCoordinator] openArticle 路径一致）。 */
internal suspend fun resolveArticleDisplayBlocksForUi(
    link: String,
    rawBlocks: List<ArticleBlock>?,
    media: com.xmankevin.lightspot.ui.business.media.ArticleMediaFacade,
): List<ArticleBlock>? = DisplayCopyGateway.resolveArticleBlocksForUi(
    rawBlocks = rawBlocks,
    sidecarEntry = media.articleDisplayCopySidecar(link),
    persistSidecar = { displayJson, rawFingerprint ->
        media.saveArticleDisplayCopy(link, displayJson, rawFingerprint)
    },
)

@Composable
internal fun ArticleToastEffects(state: ArticleScreenState, article: FeedItem?, viewModel: HomeViewModel) {
    val context = LocalContext.current
    var lastShownToast by remember { mutableStateOf<String?>(null) }
    var lastShownToastForMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(article?.link) {
        lastShownToastForMessage = null
    }
    LaunchedEffect(state.favoriteToastMessage) {
        state.favoriteToastMessage?.let { msg ->
            if (msg != lastShownToast) {
                showDisplayToast(context, msg, Toast.LENGTH_SHORT)
                lastShownToast = msg
                viewModel.clearFavoriteToast()
            }
        }
    }
    // 仅翻译/语种类 Toast 在内页展示；其它 toastMessage 由 HomeScreen 统一展示，避免双 LaunchedEffect 各弹一次。
    LaunchedEffect(state.toastMessage) {
        state.toastMessage?.let { msg ->
            if (!isTranslationOrLanguageToast(msg)) return@let
            if (msg != lastShownToastForMessage || isRepeatableArticleToast(msg)) {
                showDisplayToast(context, msg, Toast.LENGTH_SHORT)
                lastShownToastForMessage = msg
            }
            viewModel.clearToastMessage()
        }
    }
    LaunchedEffect(state.favoriteAutoSummaryGenerating) {
        if (state.favoriteAutoSummaryGenerating) {
            viewModel.clearFavoriteAutoSummaryGenerating()
        }
    }
    LaunchedEffect(state.favoriteAutoSummarySkipReason) {
        state.favoriteAutoSummarySkipReason?.let { reason ->
            showDisplayToast(context, "收藏摘要未生成：$reason", Toast.LENGTH_LONG)
            viewModel.clearFavoriteAutoSummarySkipReason()
        }
    }
}

@Composable
internal fun ArticleTopBarTitle(article: FeedItem, state: ArticleScreenState, showTitleInBar: Boolean) {
    val programmaticScroll = LocalProgrammaticScrollInProgress.current
    val titleAlpha by animateFloatAsState(
        targetValue = if (showTitleInBar) 1f else 0f,
        animationSpec = if (programmaticScroll) {
            tween(durationMillis = 0)
        } else {
            tween(200)
        },
        label = "titleAlpha"
    )
    val translationIsThisArticle = state.article.fileBody == null && state.translation.forLink == article.link
    val currentTitle = displayCopyForUi(
        resolveArticleDisplayTitle(
            state.translation.showOriginal || !translationIsThisArticle,
            if (translationIsThisArticle) state.translation.translatedTitle else "",
            article.title,
        ),
        DisplayTextKind.Title,
    )
    AnimatedContent(
        targetState = currentTitle,
        transitionSpec = { readingContentTransition() },
        label = "articleTitleTranslation",
    ) { displayTitle ->
        SelectableCopyText {
            DisplayText(
                text = displayTitle,
                kind = DisplayTextKind.Title,
                precomputed = true,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = com.xmankevin.lightspot.ui.article.ArticleTitleFontWeight,
                    shadow = null,
                    lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).graphicsLayer { alpha = titleAlpha },
                textAlign = TextAlign.Start,
            )
        }
    }
}

/** 文章顶栏「更多」菜单项；由 [ArticleTopBarActions] 内 [UnifiedMenu] 承载（全局 overlay 层绘制）。 */
