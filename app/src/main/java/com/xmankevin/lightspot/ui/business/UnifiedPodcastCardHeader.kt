package com.xmankevin.lightspot.ui.business

import androidx.compose.foundation.layout.Arrangement
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.insight.topic.TopicPodcastSourceMetaFormatter
import com.xmankevin.lightspot.data.llm.orchestration.dailyPodcastDisplayTitle
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.ui.unified.UnifiedFavoriteCircleButton
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTextActionButton
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeProfile
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.time.formatPubDateDisplay

/** 播客卡头部：标题（按类型解析）+ 文章来源 / 时间 / 「阅读文章」或话题来源副标题 + 收藏圆钮。 */
@Composable
internal fun PodcastCardHeader(
    entry: PodcastEntry,
    articleMetaByLink: Map<String, Pair<String, String>>?,
    onOpenArticle: (() -> Unit)? = null,
    useCompactTitleForArticlePodcast: Boolean = false,
    showArticleMetaInHeader: Boolean = true,
    onToggleFavorite: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    favoriteCliId: String? = null,
) {
    val entryScope = com.xmankevin.lightspot.ui.unified.LocalEntryScope.current
    val rawTitle = when (entry.type) {
        PodcastType.ARTICLE -> if (useCompactTitleForArticlePodcast) "文章播客" else (entry.articleTitle?.takeIf { it.isNotBlank() } ?: entry.title)
        PodcastType.DAILY -> dailyPodcastDisplayTitle(entry.dailyDate)
        PodcastType.TOPIC -> entry.topicQuery?.let { "关于「$it」的话题播客" } ?: entry.title
    }
    val displayTitle = remember(rawTitle) { displayCopyForUi(rawTitle, DisplayTextKind.Title) }
    val resolvedSource = entry.articleSource?.takeIf { it.isNotBlank() }
        ?: entry.articleLink?.let { articleMetaByLink?.get(it)?.first }?.takeIf { it.isNotBlank() }
    val resolvedPubDate = entry.articlePubDate?.takeIf { it.isNotBlank() }
        ?: entry.articleLink?.let { articleMetaByLink?.get(it)?.second }?.takeIf { it.isNotBlank() }

    val hasFavoriteButton = onToggleFavorite != null
    val titleSubtitleGap = 6.dp

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            DisplayText(
                text = displayTitle,
                kind = DisplayTextKind.Title,
                precomputed = true,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            when (entry.type) {
                PodcastType.ARTICLE -> {
                    if (showArticleMetaInHeader) {
                        Spacer(Modifier.height(titleSubtitleGap))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            resolvedSource?.let { source ->
                                UnifiedTag(
                                    text = source,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            resolvedPubDate?.let { pubDate ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    UnifiedIcon(
                                        Icons.Default.AccessTime,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                        size = UnifiedIconSize.Dp12,
                                    )
                                    DisplayText(
                                        formatPubDateDisplay(pubDate),
                                        kind = DisplayTextKind.Tag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                    )
                                }
                            }
                            if (onOpenArticle != null) {
                                UnifiedTextActionButton(
                                    text = "阅读文章",
                                    onClick = {
                                        com.xmankevin.lightspot.ui.unified.FluxGrowOriginStore.noteOpenedAnchor(
                                            com.xmankevin.lightspot.ui.unified.EntryAnchorStore.scoped(entryScope, entry.id),
                                        )
                                        onOpenArticle()
                                    },
                                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                                    cliId = "podcast.open.article.${entry.id}",
                                )
                            }
                        }
                    }
                }
                PodcastType.DAILY, PodcastType.TOPIC -> {
                    Spacer(Modifier.height(titleSubtitleGap))
                    PodcastSourceMetaSubtitle(
                        cutoffEpochMs = entry.topicSourceCutoffEpochMs,
                        sourceNames = entry.topicSourceNames,
                    )
                }
            }
        }
        if (hasFavoriteButton) {
            Spacer(Modifier.width(8.dp))
            UnifiedFavoriteCircleButton(
                isFavorite = isFavorite,
                onClick = onToggleFavorite,
                chromeProfile = UnifiedChromeProfile.PodcastTransport,
                cliId = favoriteCliId,
            )
        }
    }
}

@Composable
private fun PodcastSourceMetaSubtitle(
    cutoffEpochMs: Long?,
    sourceNames: List<String>?,
) {
    TopicPodcastSourceMetaFormatter.formatSubtitleLines(cutoffEpochMs, sourceNames)?.let { lines ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            DisplayText(
                text = displayCopyForUi(lines.cutoffLine, DisplayTextKind.Description),
                kind = DisplayTextKind.Description,
                precomputed = true,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DisplayText(
                text = displayCopyForUi(lines.sourceLine, DisplayTextKind.Description),
                kind = DisplayTextKind.Description,
                precomputed = true,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
