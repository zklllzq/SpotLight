package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry

/** 进场转场与磁盘读取都完成后，由会话一次提交的开篇数据。 */
internal data class StagedArticleOpenPayload(
    val link: String,
    val displayBlocks: List<ArticleBlock>?,
    val isFullTextVersion: Boolean,
    val nativeEnabled: Boolean,
    val autoSummary: FavoriteAutoSummaryEntry?,
    val preloadedTranslatedBlocks: List<ArticleBlock>?,
    val suppressSnapshotFastPath: Boolean,
    val effectiveEarlyTranslation: TranslationCacheEntry?,
    val earlyShowOriginal: Boolean?,
    val feedItem: FeedItem,
    val rawBlocksForFullText: List<ArticleBlock>,
)

data class ArticleState(
    val selectedArticle: FeedItem? = null,
    val presentationTab: Int? = null,
    val selectedArticleWasReadBeforeOpen: Boolean = false,
    val navigateToArticle: Boolean = false,
    val currentArticleAutoSummary: FavoriteAutoSummaryEntry? = null,
    val isArticleClosing: Boolean = false,
    /** 收回位移已到位：描边可以开始淡，文章会话仍保留到卸载。 */
    val selectionBorderReleased: Boolean = false,
    val inPlaceArticleSwitch: Boolean = false,
    val cachedArticleHtml: Map<String, String> = emptyMap(),
    val itemTranslations: Map<String, TranslationCacheEntry> = emptyMap(),
    val itemTitleShowOriginal: Map<String, Boolean> = emptyMap(),
    val itemBodyShowOriginal: Map<String, Boolean> = emptyMap(),
    val preloadedBlocks: List<ArticleBlock>? = null,
    val preloadedBlocksIsFullText: Boolean = false,
    /** 正在检查本地正文，或已命中、等待进场错峰提交。此时不能把未挂载误报成网络加载。 */
    val openingBodyCachePending: Boolean = false,
    /** 本次开篇的磁盘与常规全文请求均已结束；浏览器接力另看 wafUnlockInProgress。 */
    val preloadedBlocksSettled: Boolean = false,
    val bodyLoadFailed: Boolean = false,
    val preloadedNativeArticleEnabled: Boolean? = null,
    val translationHydratedFromDisk: Boolean = false,
    val preloadedTranslatedBlocks: List<ArticleBlock>? = null,
    val suppressHeavyContentOverlayHoldForSnapshot: Boolean = false,
    val contentReloadGeneration: Int = 0,
    val isArticleReloading: Boolean = false,
    val wafUnlockInProgress: Boolean = false,
    val wafUnlockDeadlineUptimeMs: Long? = null,
    /** 当前浏览器通道任务是「渲染客户端渲染空壳」而非解 WAF；决定进度提示文案。 */
    val wafUnlockClientRender: Boolean = false,
    /** 文章链接是文件而非网页时的正文面；null 表示普通网页正文。 */
    val fileBody: ArticleFileBody? = null,
)

/** 文章链接指向的文件类型：PDF 应用内阅读；其它文件应用内不打开。 */
enum class ArticleFileKind { PDF, UNSUPPORTED }

/** 文件正文面的状态。 */
sealed interface ArticleFileBody {
    /** [cached]：本地已有这份 PDF；还没查完为 null。 */
    data class PdfLoading(val cached: Boolean? = null) : ArticleFileBody
    /** [uri]：本地 FileProvider content Uri 字符串。 */
    data class PdfReady(
        val uri: String,
        val translation: PdfTranslation? = null,
        val showTranslation: Boolean = false,
        val translating: Boolean = false,
        val translationFailed: Boolean = false,
    ) : ArticleFileBody {
        val displayedUri: String get() = translation?.uri?.takeIf { showTranslation } ?: uri
    }
    data object PdfFailed : ArticleFileBody
    data object Unsupported : ArticleFileBody
}

/** 从原页顶端起算的 PDF 点坐标；原段 [top] 到 [bottom] 在译本中增加 [extra] 点高度。 */
data class PdfPageExpansion(val top: Float, val bottom: Float, val extra: Float)

/** 译本与原文件各自保持完整；续页映射用于阅读线定位，不把 PDF 路径当作 HTML 译文。 */
data class PdfTranslation(
    val uri: String,
    val sourcePageIndices: List<Int>,
    val skippedPages: List<Int>,
    /** PDF 点。原页高度不含页脚与补译；输出高度按实际写出的页面排列，含续页。 */
    val sourceHeights: List<Int> = emptyList(),
    val pageHeights: List<Int> = emptyList(),
    /** 按原页排列，每页各段有序且不重叠；页脚、补译和续页不参与正文扩展。 */
    val pageExpansions: List<List<PdfPageExpansion>> = emptyList(),
)

data class TranslationState(
    /** 这份译文属于哪一篇。对不上当前这篇时，正文标题不得拿来用。 */
    val forLink: String = "",
    val translatedTitle: String = "",
    val translatedBody: String = "",
    val isTranslating: Boolean = false,
    val showOriginal: Boolean = true,
    val translationFailed: Boolean = false,
    val translationPartial: Boolean = false,
)

data class ArticleSessionUiState(
    val article: ArticleState = ArticleState(),
    val translation: TranslationState = TranslationState(),
)
