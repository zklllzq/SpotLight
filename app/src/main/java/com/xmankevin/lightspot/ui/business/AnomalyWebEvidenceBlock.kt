package com.xmankevin.lightspot.ui.business

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.evidenceChainNodes
import com.xmankevin.lightspot.data.insight.anomaly.formatEvidenceTimeLabel
import com.xmankevin.lightspot.data.insight.anomaly.toEvidenceChainMembers
import com.xmankevin.lightspot.data.insight.triage.HomeTopicHeapArticle
import com.xmankevin.lightspot.data.insight.triage.inboxTriageBucketDisplayLabel
import com.xmankevin.lightspot.ui.business.feed.LocalFeedDisplayCopy
import com.xmankevin.lightspot.ui.business.feed.rememberForLink
import com.xmankevin.lightspot.ui.unified.EvidenceCardGap
import com.xmankevin.lightspot.ui.unified.EvidenceChainCardModel
import com.xmankevin.lightspot.ui.unified.EvidenceChainFoldButton
import com.xmankevin.lightspot.ui.unified.EvidenceChainListCard
import com.xmankevin.lightspot.ui.unified.EvidenceChainPreviewCount
import com.xmankevin.lightspot.ui.unified.ListItemMotionSpecs
import com.xmankevin.lightspot.ui.unified.cardListSoftAnimateItemModifier
import com.xmankevin.lightspot.ui.unified.evidenceChainCardMotionKey
import com.xmankevin.lightspot.ui.unified.cardListSoftVisual
import com.xmankevin.lightspot.ui.unified.rememberCardListSoftVisual
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind

/**
 * 异常组标题下的证据链。每张可见卡是列表项，整项挂着和资讯卡相同的列表动画。
 * 时间轴由列表外的 [EvidenceChainLineHost] 按实测圆点延伸/收缩；圆点画在卡轨上。
 */
fun LazyListScope.anomalyEvidenceLazyItems(
    heapId: String,
    evidence: List<AnomalyAlert.EvidenceSource>,
    timeline: List<AnomalyAlert.TimelinePoint>,
    groupTitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpen: (String) -> Unit,
    onBrowse: (String) -> Unit,
    itemMotion: (String) -> ListItemMotionSpecs,
    articles: List<HomeTopicHeapArticle> = emptyList(),
    readLinks: Set<String> = emptySet(),
    favoriteLinks: Set<String> = emptySet(),
    podcastLinks: Set<String> = emptySet(),
    memberCliId: String? = null,
    nowMillis: Long = System.currentTimeMillis(),
    motionSuppress: Boolean = false,
) {
    val nodes = evidenceChainNodes(
        evidence,
        timeline,
        nowMillis,
        groupTitle,
        articles.toEvidenceChainMembers(),
    )
    if (nodes.isEmpty()) return
    val shown = if (expanded) nodes else nodes.take(EvidenceChainPreviewCount)
    shown.forEachIndexed { index, node ->
        val motionKey = evidenceChainCardMotionKey(heapId, node.key)
        item(key = motionKey, contentType = "anomaly_card") {
            val card = evidenceChainCardModel(
                heapId = heapId,
                index = index,
                node = node,
                readLinks = readLinks,
                favoriteLinks = favoriteLinks,
                podcastLinks = podcastLinks,
                memberCliId = memberCliId,
            )
            val motion = itemMotion(motionKey)
            Column(
                cardListSoftAnimateItemModifier(
                    motion = motion,
                    motionSuppress = motionSuppress,
                    base = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    visualLayer = false,
                ),
            ) {
                EvidenceChainListCard(
                    model = card,
                    lead = index == 0,
                    onOpen = { onOpen(it.link) },
                    onBrowse = { onBrowse(it.link) },
                    modifier = Modifier.fillMaxWidth(),
                    cardModifier = Modifier.cardListSoftVisual(rememberCardListSoftVisual(motion)),
                )
                if (index < shown.lastIndex) {
                    Spacer(Modifier.height(EvidenceCardGap))
                }
            }
        }
    }
    if (nodes.size > EvidenceChainPreviewCount) {
        val foldKey = "anomaly_fold_$heapId"
        item(key = foldKey, contentType = "anomaly_fold") {
            val motion = itemMotion(foldKey)
            Column(
                cardListSoftAnimateItemModifier(
                    motion = motion,
                    motionSuppress = motionSuppress,
                    base = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = EvidenceCardGap),
                    visualLayer = false,
                ),
            ) {
                EvidenceChainFoldButton(
                    expanded = expanded,
                    hiddenCount = nodes.size - EvidenceChainPreviewCount,
                    onClick = onToggle,
                    cliId = "home.anomaly.evidence.fold.$heapId",
                )
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun evidenceChainCardModel(
    heapId: String,
    index: Int,
    node: com.xmankevin.lightspot.data.insight.anomaly.EvidenceChainNode,
    readLinks: Set<String>,
    favoriteLinks: Set<String>,
    podcastLinks: Set<String>,
    memberCliId: String?,
): EvidenceChainCardModel {
    val cached = node.cachedArticleLink.isNotBlank()
    val stateLink = if (cached) node.cachedArticleLink else ""
    val browse = !cached && evidenceHttpUrl(node.link)
    val sidecarTitle = LocalFeedDisplayCopy.current
        .rememberForLink(if (cached) node.cachedArticleLink else "evidence-unmatched|$heapId|$index")
        .formattedTitle
    return EvidenceChainCardModel(
        whenLabel = if (cached) evidenceTimeLabel(node.cachedArticlePubDate) else evidenceTimeLabel(node.whenLabel),
        title = if (cached) {
            sidecarTitle?.takeIf { it.isNotBlank() } ?: evidenceTitleLabel(node.title)
        } else {
            evidenceTitleLabel(node.title)
        },
        site = if (cached) node.cachedArticleSource else node.site,
        link = if (cached) node.cachedArticleLink else node.link,
        emphasizeDot = node.emphasizeDot,
        showJump = cached,
        openInBrowser = browse,
        anchorKey = "anomaly.evidence|$heapId|$index|${node.link}",
        cliId = when {
            cached -> "article.card.${node.cachedArticleLink}"
            browse -> "home.evidence.browse.${node.link}"
            else -> null
        },
        extraCliId = if (cached) memberCliId else null,
        bucketLabel = if (cached && node.bucket.isNotBlank()) {
            inboxTriageBucketDisplayLabel(node.bucket)
        } else {
            ""
        },
        dimmed = stateLink.isNotEmpty() && stateLink in readLinks,
        favorited = stateLink.isNotEmpty() && stateLink in favoriteLinks,
        hasPodcast = stateLink.isNotEmpty() && stateLink in podcastLinks,
        motionKey = evidenceChainCardMotionKey(heapId, node.key),
    )
}

private fun evidenceHttpUrl(url: String): Boolean {
    val text = url.trim().lowercase()
    return text.startsWith("https://") || text.startsWith("http://")
}

private fun evidenceTitleLabel(raw: String): String {
    val text = raw.trim()
    if (text.isEmpty()) return ""
    return displayCopyForUi(text, DisplayTextKind.Title)
}

private fun evidenceTimeLabel(raw: String): String {
    val formatted = formatEvidenceTimeLabel(raw)
    if (formatted.isEmpty()) return ""
    return displayCopyForUi(formatted, DisplayTextKind.Tag)
}
