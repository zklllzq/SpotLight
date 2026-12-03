package com.xmankevin.lightspot.ui.screens

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
import com.xmankevin.lightspot.data.parser.NormalizeStatus
import com.xmankevin.lightspot.data.parser.ArticleContentQualityGate
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FeedCacheItemsPersistence
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.data.article.ARTICLE_BLOCK_CACHE_VERSION
import com.xmankevin.lightspot.data.article.ArticleBlockCachePolicy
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



internal data class ArticleBlocksStateHolder(
    val articleBlocks: MutableState<List<ArticleBlock>?>,
    val translatedArticleBlocks: MutableState<List<ArticleBlock>?>,
    val nativeArticleEnabled: MutableState<Boolean>,
    /** 当前正文块是否为全文版本（与 [FeedItem.preloadedBlocksIsFullText] / 磁盘缓存对齐）。 */
    val isFullTextVersion: MutableState<Boolean>,
)

internal fun buildQuickPreviewBlocks(description: String?): List<ArticleBlock> {
    val normalized = description
        ?.replace(Regex("<[^>]+>"), " ")
        ?.replace("&nbsp;", " ")
        ?.replace('\u3000', ' ')
        ?.trim()
        .orEmpty()
    if (normalized.isBlank()) return emptyList()
    val lines = normalized
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toList()
    val paragraphs = if (lines.isNotEmpty()) lines.take(3) else listOf(normalized)
    return paragraphs.map { line ->
        ArticleBlock.ParagraphBlock(
            spans = listOf(SpanSegment.TextSpan(line.take(280)))
        )
    }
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
    currentBlocks: List<ArticleBlock>
): Boolean {
    if (!baseBlocksResolved) return false
    if (isFullTextVersion) return false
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
    val quickPreviewBlocks = remember(article.link, article.description, reloadGen) {
        buildQuickPreviewBlocks(article.description)
    }
    val blocksBelongToThisArticle = state.article.selectedArticle?.link == article.link
    val articleBlocks = remember(article.link, reloadGen) {
        mutableStateOf<List<ArticleBlock>?>(
            if (blocksBelongToThisArticle) {
                state.article.preloadedBlocks ?: quickPreviewBlocks.takeIf { it.isNotEmpty() }
            } else {
                quickPreviewBlocks.takeIf { it.isNotEmpty() }
            }
        )
    }
    val translatedArticleBlocks = remember(article.link, reloadGen) { mutableStateOf<List<ArticleBlock>?>(null) }
    LaunchedEffect(article.link, reloadGen, state.article.preloadedTranslatedBlocks, state.article.selectedArticle?.link) {
        if (state.article.selectedArticle?.link != article.link) return@LaunchedEffect
        val pre = state.article.preloadedTranslatedBlocks
        translatedArticleBlocks.value = if (pre != null) pre else null
    }
    val nativeArticleEnabled = remember(reloadGen) {
        mutableStateOf(state.article.preloadedNativeArticleEnabled ?: true)
    }
    var baseBlocksResolved by remember(article.link, reloadGen) {
        mutableStateOf(state.article.preloadedBlocks != null)
    }
    val isFullTextVersion = remember(article.link, reloadGen) {
        mutableStateOf(state.article.preloadedBlocksIsFullText)
    }
    LaunchedEffect(article.link, reloadGen, state.article.preloadedBlocks, state.article.selectedArticle?.link) {
        if (state.article.selectedArticle?.link != article.link) return@LaunchedEffect
        if (state.article.preloadedBlocks != null) {
            articleBlocks.value = state.article.preloadedBlocks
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
        if (state.article.selectedArticle?.link == article.link && state.article.preloadedBlocks != null) {
            articleBlocks.value = state.article.preloadedBlocks
            baseBlocksResolved = true
            if (state.article.preloadedBlocksIsFullText) isFullTextVersion.value = true
            return@LaunchedEffect
        }
        val result = withContext(Dispatchers.IO) {
            com.xmankevin.lightspot.util.perf.PerfTrace.begin("Article.blocks.diskResolve")
            val cachedEntry = articleSession.getArticleBlockCacheEntry(article.link)
            val cachedBlocks = if (cachedEntry != null && ArticleBlockCachePolicy.isReadable(cachedEntry.blockVersion, cachedEntry.blockJson)) {
                ArticleBlockJson.fromJson(cachedEntry.blockJson)
            } else {
                null
            }
            val cachedIsOriginError = !cachedBlocks.isNullOrEmpty() &&
                com.xmankevin.lightspot.data.article.ArticleWafUnlockPolicy.isOriginErrorDocument(
                    com.xmankevin.lightspot.data.insight.article.articleBlocksPlainTextForLlm(cachedBlocks, 2_000),
                )
            when {
                !cachedBlocks.isNullOrEmpty() && !cachedIsOriginError -> {
                    val resolved = ArticleContentNormalizer.resolveBlockMediaUrls(cachedBlocks, article.link)
                    resolved to (cachedEntry?.isFullTextVersion == true)
                }
                else -> {
                    val html = articleSession.getFeedDescriptionHtml(article)
                        ?: cachedEntry?.rawContentBackup?.takeIf {
                            it.isNotBlank() &&
                                !com.xmankevin.lightspot.data.article.ArticleWafUnlockPolicy.isOriginErrorDocument(it)
                        }
                    val normalized = ArticleContentNormalizer.normalizeFromHtml(html, article.link)
                    val resolved = ArticleContentNormalizer.resolveBlockMediaUrls(normalized.blocks, article.link)
                    // 旧解析器存下的全文只是读不了，不能拿摘要盖掉：重抓成功会按质量覆盖，重抓失败（离线 / 要人工验证）还留着它。
                    if (resolved.isNotEmpty() && cachedEntry?.isFullTextVersion != true) {
                        val statusStr = when (normalized.status) {
                            NormalizeStatus.SUCCESS -> "SUCCESS"
                            NormalizeStatus.PARTIAL -> "PARTIAL"
                            NormalizeStatus.FAILED -> "FAILED"
                        }
                        articleSession.saveArticleBlockCacheEntry(
                            article.link,
                            ArticleBlockCacheEntry(
                                blockJson = ArticleBlockJson.toJson(resolved),
                                blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
                                normalizeStatus = statusStr,
                                normalizeErrorCode = normalized.errorCode,
                                migratedAt = System.currentTimeMillis(),
                                rawContentBackup = (html ?: cachedEntry?.rawContentBackup)
                                    ?.take(FeedCacheItemsPersistence.MAX_FEED_DESCRIPTION_HTML_CHARS),
                                isFullTextVersion = false,
                                contentSource = "rss_summary",
                                qualityScore = ArticleContentQualityGate.evaluate(resolved, article.title).score
                            )
                        )
                    }
                    resolved to false
                }
            }
            .also { com.xmankevin.lightspot.util.perf.PerfTrace.end() }
            .let { (rawBlocks, isFullText) ->
                val display = resolveArticleDisplayBlocksForUi(article.link, rawBlocks, articleMedia) ?: rawBlocks
                display to isFullText
            }
        }
        baseBlocksResolved = true
        com.xmankevin.lightspot.util.perf.PerfLog.mark("openArticle", "blocksResolved n=${result.first.size}")
        if (result.first.isNotEmpty()) {
            articleBlocks.value = result.first
        } else if (articleBlocks.value == null && quickPreviewBlocks.isNotEmpty()) {
            articleBlocks.value = quickPreviewBlocks
        }
        if (result.second) isFullTextVersion.value = true
    }
    // 全文抓取轻量错峰后尽快启动：80ms 兼顾首帧流畅与正文到达速度。
    LaunchedEffect(
        article.link,
        reloadGen,
        articleBlocks.value,
        baseBlocksResolved,
        enableHeavyArticleContent,
        state.article.isArticleReloading,
    ) {
        if (state.article.isArticleReloading) return@LaunchedEffect
        if (!enableHeavyArticleContent) return@LaunchedEffect
        val current = articleBlocks.value ?: return@LaunchedEffect
        if (!shouldAttemptBackgroundFullFetch(baseBlocksResolved, isFullTextVersion.value, current)) return@LaunchedEffect
        delay(80)
        val mergeAttempt = withContext(Dispatchers.IO) {
            com.xmankevin.lightspot.util.perf.PerfTrace.section("Article.blocks.fullFetch") {
                articleSession.mergeAndPersistArticleFullTextIfBetter(
                    link = article.link,
                    title = article.title,
                    currentBlocks = current,
                )
            }
        }
        val mergeOutcome = mergeAttempt.outcome
        if (mergeOutcome == null) return@LaunchedEffect
        if (mergeOutcome.isFullTextVersion) {
            isFullTextVersion.value = true
            SummaryOnlyArticlePolicy.markFullTextResolved(article.link)
        }
        articleBlocks.value = withContext(Dispatchers.IO) {
            resolveArticleDisplayBlocksForUi(article.link, mergeOutcome.blocks, articleMedia)
        } ?: mergeOutcome.blocks
    }
    LaunchedEffect(
        article.link,
        state.translation.showOriginal,
        state.translation.translatedBody,
        enableHeavyArticleContent,
        articleBlocks.value,
        state.article.preloadedBlocks,
    ) {
        if (!enableHeavyArticleContent) return@LaunchedEffect
        if (state.translation.showOriginal || state.translation.translatedBody.isBlank()) {
            translatedArticleBlocks.value = null
            return@LaunchedEffect
        }
        val blocksForAlign = state.article.preloadedBlocks ?: articleBlocks.value
        translatedArticleBlocks.value = withContext(Dispatchers.IO) {
            val sidecar = articleSession.getArticleDisplayCopySidecarEntry(article.link)
            ArticleTranslatedDisplayCopy.resolveForUi(
                link = article.link,
                translatedBody = state.translation.translatedBody,
                originalBlocks = blocksForAlign,
                sidecarEntry = sidecar,
                persist = { json, fp ->
                    articleSession.saveArticleTranslatedDisplayCopy(article.link, json, fp)
                },
            )
        }
    }
    LaunchedEffect(Unit) {
        // 若早期 IO 已预读到值，直接跳过 DataStore 异步读；否则补读（极少情况：首次打开前 IO 未完成）
        if (state.article.preloadedNativeArticleEnabled == null) {
            nativeArticleEnabled.value = articleSession.isNativeArticleEnabled()
        }
    }
    return ArticleBlocksStateHolder(
        articleBlocks = articleBlocks,
        translatedArticleBlocks = translatedArticleBlocks,
        nativeArticleEnabled = nativeArticleEnabled,
        isFullTextVersion = isFullTextVersion,
    )
}

/** 正文 block 经 DCS Gateway + sidecar（与 [com.xmankevin.lightspot.data.article.ArticleSessionCoordinator] openArticle 路径一致）。 */
internal suspend fun resolveArticleDisplayBlocksForUi(
    link: String,
    rawBlocks: List<ArticleBlock>?,
    media: com.xmankevin.lightspot.ui.business.media.ArticleMediaFacade,
): List<ArticleBlock>? {
    if (rawBlocks.isNullOrEmpty()) return rawBlocks
    return DisplayCopyGateway.resolveArticleBlocksForUi(
        rawBlocks = rawBlocks,
        sidecarEntry = media.articleDisplayCopySidecar(link),
        persistSidecar = { displayJson, rawFingerprint ->
            media.saveArticleDisplayCopy(link, displayJson, rawFingerprint)
        },
    )
}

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
            if (msg != lastShownToastForMessage) {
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
    val translationIsThisArticle = state.translation.forLink == article.link
    val displayTitle = displayCopyForUi(
        resolveArticleDisplayTitle(
            state.translation.showOriginal || !translationIsThisArticle,
            if (translationIsThisArticle) state.translation.translatedTitle else "",
            article.title,
        ),
        DisplayTextKind.Title,
    )
    SelectableCopyText {
    DisplayText(
        text = displayTitle,
        kind = DisplayTextKind.Title,
        precomputed = true,
        // 与 [ArticleTitleView]（NativeArticleRenderer）同源：titleLarge + 统一标题字重，避免顶栏↔正文标题字号/字重漂移。
        style = MaterialTheme.typography.titleLarge.copy(
            fontWeight = com.xmankevin.lightspot.ui.article.ArticleTitleFontWeight,
            shadow = null,
            lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified,
        ),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .graphicsLayer { alpha = titleAlpha },
        textAlign = TextAlign.Start
    )
    }
}

/** 文章顶栏「更多」菜单项；由 [ArticleTopBarActions] 内 [UnifiedMenu] 承载（全局 overlay 层绘制）。 */
