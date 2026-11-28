package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry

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
    val preloadedBlocksSettled: Boolean = false,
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
