package com.xmankevin.lightspot.ui.screens

import android.content.Intent
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.llm.translate.shouldToggleBackToCachedTranslation
import android.view.View
import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.util.display.DisplayTextKind
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xmankevin.lightspot.ui.unified.TopBarHomeSearchRowHeight
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.Dp
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.data.llm.translate.ArticleBlocksTranslationSource
import com.xmankevin.lightspot.R
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.data.article.ArticleWafUnlockPolicy



@Composable
internal fun ArticleOverflowMenuItems(
    article: FeedItem,
    state: ArticleScreenState,
    resolvedBlocksForTranslation: List<ArticleBlock>?,
    onDismissMenu: () -> Unit,
    viewModel: HomeViewModel,
    onGeneratePodcast: () -> Unit,
    onAddQuestion: () -> Unit,
    onAddReadLater: () -> Unit,
    onToggleNotInterested: () -> Unit,
    isNotInterested: Boolean,
    isArticleReloading: Boolean,
) {
    val articleSession = com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel()
    val context = LocalContext.current
    val file = state.article.takeIf { it.selectedArticle?.link == article.link }?.fileBody
    val pdf = file as? ArticleFileBody.PdfReady
    val isPdf = pdf != null || file is ArticleFileBody.PdfLoading || file == ArticleFileBody.PdfFailed ||
        ArticleWafUnlockPolicy.isPdfArticleUrl(article.link)
    val translating = if (isPdf) pdf?.translating == true else state.translation.isTranslating
    val failed = if (isPdf) pdf?.translationFailed == true else state.translation.translationFailed
    val showingTranslation = if (isPdf) pdf?.showTranslation == true
        else state.translation.translatedTitle.isNotBlank() && !state.translation.showOriginal
    UnifiedMenuItem(
        modifier = Modifier.cliHit("article.menu.favorite"),
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UnifiedIcon(
                    if (article.link in state.feed.favoriteLinks) Icons.Default.Star else Icons.Outlined.StarBorder,
                    contentDescription = null,
                    tint = LocalContentColor.current,
                    size = UnifiedIconSize.Dp18,
                )
                Spacer(Modifier.size(8.dp))
                DisplayText(if (article.link in state.feed.favoriteLinks) "取消收藏" else "收藏", kind = DisplayTextKind.Button)
            }
        },
        onClick = {
            viewModel.toggleFavorite(article.link)
            onDismissMenu()
        }
    )
    UnifiedMenuItem(
        modifier = Modifier.cliHit("article.menu.translate"),
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (translating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    UnifiedIcon(
                        when {
                            failed -> Icons.Default.Refresh
                            showingTranslation -> Icons.Default.Source
                            else -> Icons.Default.Translate
                        },
                        contentDescription = null,
                        tint = if (failed) MaterialTheme.colorScheme.error else LocalContentColor.current,
                        size = UnifiedIconSize.Dp18,
                    )
                }
                Spacer(Modifier.size(8.dp))
                DisplayText(
                    text = if (isPdf) when {
                        translating -> "取消翻译"
                        failed -> "翻译失败，点击重试"
                        showingTranslation -> "查看原文"
                        pdf?.translation != null -> if (pdf.translation.skippedPages.isEmpty()) "查看译文" else "查看部分译文"
                        else -> "翻译"
                    } else articleOverflowTranslateMenuLabel(
                        isTranslating = state.translation.isTranslating,
                        translationFailed = state.translation.translationFailed,
                        translatedTitle = state.translation.translatedTitle,
                        translatedBody = state.translation.translatedBody,
                        showOriginal = state.translation.showOriginal,
                        translationPartial = state.translation.translationPartial,
                    ),
                    kind = DisplayTextKind.Button,
                    color = if (failed) MaterialTheme.colorScheme.error else LocalContentColor.current
                )
            }
        },
        onClick = {
            when {
                isPdf -> {
                    articleSession.translatePdf(article)
                    onDismissMenu()
                }
                state.translation.isTranslating -> {
                    articleSession.cancelTranslate()
                    onDismissMenu()
                }
                state.translation.translatedTitle.isNotBlank() && !state.translation.showOriginal -> {
                    articleSession.setShowOriginal(true)
                    onDismissMenu()
                }
                shouldToggleBackToCachedTranslation(
                    isTranslating = state.translation.isTranslating,
                    showOriginal = state.translation.showOriginal,
                    translatedTitle = state.translation.translatedTitle,
                    translatedBody = state.translation.translatedBody,
                ) -> {
                    articleSession.setShowOriginal(false)
                    onDismissMenu()
                }
                else -> {
                    // 全文已缓存时优先译 blocks；仅有 RSS 摘要时译摘要（反爬无法抓全文仍可翻译）
                    val blockCount =
                        resolvedBlocksForTranslation?.let { ArticleBlocksTranslationSource.toPlainText(it).length }
                            ?: 0
                    val useBlocks = ArticleBlocksTranslationSource.shouldPreferBlocksForTranslation(
                        article,
                        resolvedBlocksForTranslation,
                        blockCount,
                    )
                    val blocksSource = if (
                        useBlocks &&
                        resolvedBlocksForTranslation != null &&
                        resolvedBlocksForTranslation.isNotEmpty()
                    ) {
                        val plain = ArticleBlocksTranslationSource.toPlainText(resolvedBlocksForTranslation)
                        val html = ArticleBlocksTranslationSource.toHtml(resolvedBlocksForTranslation)
                        (plain to html).takeIf { plain.isNotBlank() && html.isNotBlank() }
                    } else {
                        null
                    }
                    val bodyPlain = blocksSource?.first ?: fallbackTranslationSourceFromFeed(article).first
                    if (bodyPlain.isBlank()) {
                        showDisplayToast(context, "暂无可翻译的摘要或正文", Toast.LENGTH_SHORT)
                        onDismissMenu()
                        return@UnifiedMenuItem
                    }
                    if (blocksSource != null) {
                        articleSession.translateArticle(article.link, article.title, blocksSource.first, blocksSource.second)
                    } else {
                        articleSession.translateArticleFromFeed(article, ::fallbackTranslationSourceFromFeed)
                    }
                    onDismissMenu()
                }
            }
        }
    )
    UnifiedMenuItem(
        modifier = Modifier.cliHit("article.menu.podcast"),
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UnifiedIcon(
                    Icons.HearOutline,
                    contentDescription = null,
                    tint = LocalContentColor.current,
                    size = UnifiedIconSize.Dp18,
                )
                Spacer(Modifier.size(8.dp))
                DisplayText("生成播客", kind = DisplayTextKind.Button)
            }
        },
        onClick = {
            onGeneratePodcast()
            onDismissMenu()
        }
    )
    UnifiedMenuItem(
        modifier = Modifier.cliHit("article.menu.read_later"),
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UnifiedIcon(
                    Icons.ReadLater,
                    contentDescription = null,
                    tint = LocalContentColor.current,
                    size = UnifiedIconSize.Dp18,
                )
                Spacer(Modifier.size(8.dp))
                DisplayText("加入稍后阅读", kind = DisplayTextKind.Button)
            }
        },
        onClick = {
            onAddReadLater()
            onDismissMenu()
        }
    )
    // v14810 优化6：问题盒子仅 debug 可见
    if (com.xmankevin.lightspot.ui.FeatureFlags.showResearchTools) {
        UnifiedMenuItem(
            modifier = Modifier.cliHit("article.menu.question_box"),
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UnifiedIcon(
                        Icons.QuestionBox,
                        contentDescription = null,
                        tint = LocalContentColor.current,
                        size = UnifiedIconSize.Dp18,
                    )
                    Spacer(Modifier.size(8.dp))
                    DisplayText("加入问题盒子", kind = DisplayTextKind.Button)
                }
            },
            onClick = {
                onAddQuestion()
                onDismissMenu()
            }
        )
    }
    UnifiedMenuItem(
        modifier = Modifier.cliHit("article.menu.not_interested"),
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UnifiedIcon(
                    Icons.Outlined.ThumbDown,
                    contentDescription = null,
                    tint = if (isNotInterested) MaterialTheme.colorScheme.error else LocalContentColor.current,
                    size = UnifiedIconSize.Dp18,
                )
                Spacer(Modifier.size(8.dp))
                DisplayText(
                    text = if (isNotInterested) "移出不感兴趣" else "不感兴趣",
                    kind = DisplayTextKind.Button,
                    color = if (isNotInterested) MaterialTheme.colorScheme.error else LocalContentColor.current
                )
            }
        },
        onClick = {
            onToggleNotInterested()
            onDismissMenu()
        }
    )
    UnifiedMenuItem(
        modifier = Modifier.cliHit("article.menu.reload"),
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isArticleReloading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    UnifiedIcon(
                        Icons.Default.Refresh,
                        contentDescription = null,
                        tint = LocalContentColor.current,
                        size = UnifiedIconSize.Dp18,
                    )
                }
                Spacer(Modifier.size(8.dp))
                DisplayText(
                    text = if (isArticleReloading) "重新加载中" else "重新加载",
                    kind = DisplayTextKind.Button,
                )
            }
        },
        onClick = {
            if (isArticleReloading) {
                onDismissMenu()
                return@UnifiedMenuItem
            }
            articleSession.reloadCurrentArticle()
            onDismissMenu()
        },
    )
    UnifiedMenuItem(
        modifier = Modifier.cliHit("article.menu.share"),
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UnifiedIcon(
                    Icons.Default.Share,
                    contentDescription = null,
                    tint = LocalContentColor.current,
                    size = UnifiedIconSize.Dp18,
                )
                Spacer(Modifier.size(8.dp))
                DisplayText("分享", kind = DisplayTextKind.Button)
            }
        },
        onClick = {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("url", article.link))
            showDisplayToast(context, "已复制链接", Toast.LENGTH_SHORT)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, article.link)
            }
            context.startActivity(Intent.createChooser(shareIntent, null))
            onDismissMenu()
        }
    )
}

@Composable
internal fun ArticleTopBarActions(
    overflowExpanded: Boolean,
    onOpenOverflowMenu: () -> Unit,
    onOverflowDismiss: () -> Unit,
    overflowMenu: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    Box(Modifier.size(TopBarHomeSearchRowHeight)) {
        UnifiedCircleButton(
            onClick = onOpenOverflowMenu,
            icon = Icons.Default.MoreVert,
            contentDescription = "更多",
            modifier = Modifier
                .size(TopBarHomeSearchRowHeight)
                .cliHit("article.menu"),
        )
        UnifiedMenu(
            expanded = overflowExpanded,
            onDismissRequest = onOverflowDismiss,
            content = overflowMenu,
        )
    }
}

