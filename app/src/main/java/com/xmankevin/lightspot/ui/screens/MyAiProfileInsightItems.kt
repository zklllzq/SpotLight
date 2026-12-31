package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightPeriod
import com.xmankevin.lightspot.data.insight.profile.snapshotLabel
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.ListItemFadeInSpec
import com.xmankevin.lightspot.ui.unified.ListItemFadeOutSpec
import com.xmankevin.lightspot.ui.unified.ListItemPlacementAnimationSpec
import com.xmankevin.lightspot.ui.unified.UnifiedInsightTopicBar
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedInsightMetricGrid
import com.xmankevin.lightspot.ui.unified.UnifiedInsightMetricTile
import com.xmankevin.lightspot.ui.unified.UnifiedMetricGrid
import com.xmankevin.lightspot.ui.unified.UnifiedMetricGridItem
import com.xmankevin.lightspot.ui.unified.UnifiedInsightBlindAccent
import com.xmankevin.lightspot.ui.unified.UnifiedInsightDisclosureCard
import com.xmankevin.lightspot.ui.unified.UnifiedInsightRelationCluster
import com.xmankevin.lightspot.ui.unified.UnifiedInsightRelationEdge
import com.xmankevin.lightspot.ui.unified.insightDriftAccent
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelItem
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelMenuItem
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelSpacerItem
import com.xmankevin.lightspot.ui.unified.UnifiedTipBanner
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

/** 独立统一卡片之间的间距，与设置页独立卡一致。 */
private val InsightIndependentCardGap = 12.dp

internal fun LazyListScope.myAiProfileInsightItems(
    uiState: MyAiProfileUiState,
    viewModel: MyAiProfileViewModel,
) {
    uiState.insightStoppedReason?.let { reason ->
        item(key = "insight_stopped") {
            UnifiedTipBanner(
                visible = true,
                text = reason,
                modifier = insightItemMotion().fillMaxWidth(),
                bottomSpacing = 12.dp,
                icon = Icons.Default.Schedule,
            )
        }
    }
    val visiblePeriods = uiState.availableInsightPeriods
    item(key = "insight_period_spacer") {
        UnifiedSectionLabelSpacerItem(modifier = insightItemMotion().fillMaxWidth())
    }
    item(key = "insight_period_label") {
        UnifiedSectionLabelItem(
            text = "阅读洞察",
            modifier = insightItemMotion().fillMaxWidth(),
            trailingMenuLabel = if (uiState.insightPeriodRefreshing) {
                "刷新中"
            } else {
                uiState.selectedInsightPeriod.snapshotLabel
            },
            trailingMenuLoading = uiState.insightPeriodRefreshing,
            trailingMenuItems = visiblePeriods.map { period ->
                when (period) {
                    ReadingInsightPeriod.THIS_WEEK -> UnifiedSectionLabelMenuItem(
                        id = period.name,
                        label = period.snapshotLabel,
                        cliId = "settings.profile.insight.this_week",
                    )
                    ReadingInsightPeriod.LAST_WEEK -> UnifiedSectionLabelMenuItem(
                        id = period.name,
                        label = period.snapshotLabel,
                        cliId = "settings.profile.insight.last_week",
                    )
                    ReadingInsightPeriod.LAST_30_DAYS -> UnifiedSectionLabelMenuItem(
                        id = period.name,
                        label = period.snapshotLabel,
                        cliId = "settings.profile.insight.last_30_days",
                    )
                    ReadingInsightPeriod.LAST_90_DAYS -> UnifiedSectionLabelMenuItem(
                        id = period.name,
                        label = period.snapshotLabel,
                        cliId = "settings.profile.insight.last_90_days",
                    )
                    ReadingInsightPeriod.LAST_HALF_YEAR -> UnifiedSectionLabelMenuItem(
                        id = period.name,
                        label = period.snapshotLabel,
                        cliId = "settings.profile.insight.last_half_year",
                    )
                }
            },
            trailingMenuSelectedId = uiState.selectedInsightPeriod.name,
            onTrailingMenuSelect = { id ->
                ReadingInsightPeriod.entries.firstOrNull { it.name == id }?.let(viewModel::selectInsightPeriod)
            },
            trailingMenuCliId = "settings.profile.insight.period",
            trailingMenuExpanded = uiState.insightPeriodMenuExpanded,
            onTrailingMenuExpandedChange = viewModel::setInsightPeriodMenuExpanded,
        )
    }
    val showTopicBars = uiState.insightEmptyLabel == null && uiState.insightTopicShares.isNotEmpty()
    item(key = "insight_period_card") {
        UnifiedCard(
            onClick = {},
            modifier = insightItemMotion().fillMaxWidth(),
            groupPosition = if (showTopicBars) {
                UnifiedCardGroupPosition.First
            } else {
                UnifiedCardGroupPosition.Single
            },
            animateContentSize = false,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val empty = uiState.insightEmptyLabel
                if (empty != null) {
                    DisplayText(
                        text = empty,
                        kind = DisplayTextKind.Body,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    if (uiState.insightConclusion.isNotBlank()) {
                        DisplayText(
                            text = uiState.insightConclusion,
                            kind = DisplayTextKind.Title,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    UnifiedMetricGrid(
                        items = listOf(
                            UnifiedMetricGridItem("${uiState.insightReadCount}", "读过"),
                            UnifiedMetricGridItem(
                                "${"%.0f".format(uiState.insightAverageDepth * 100)}%",
                                "平均深度",
                            ),
                            UnifiedMetricGridItem("${uiState.insightBlindSpots.size}", "盲点"),
                        ),
                    )
                }
            }
        }
    }
    if (showTopicBars) {
        item(key = "insight_topic_bars") {
            UnifiedCard(
                onClick = {},
                modifier = insightItemMotion().fillMaxWidth(),
                groupPosition = UnifiedCardGroupPosition.Last,
                animateContentSize = false,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    uiState.insightTopicShares.forEachIndexed { index, share ->
                        UnifiedInsightTopicBar(
                            topic = share.topic,
                            percent = share.percent,
                            colorIndex = index,
                        )
                    }
                }
            }
        }
    }
    if (uiState.insightEmptyLabel == null) {
        item(key = "insight_drift_gap") {
            Spacer(
                modifier = insightItemMotion()
                    .fillMaxWidth()
                    .height(InsightIndependentCardGap),
            )
        }
        val driftRows = uiState.insightDriftRows
        val spots = uiState.insightBlindSpots
        if (driftRows.isEmpty() && spots.isEmpty()) {
            item(key = "insight_drift_empty") {
                UnifiedCard(
                    onClick = {},
                    modifier = insightItemMotion().fillMaxWidth(),
                    groupPosition = UnifiedCardGroupPosition.Single,
                    animateContentSize = false,
                ) {
                    DisplayText(
                        text = "这个周期还没有兴趣漂移或盲点",
                        kind = DisplayTextKind.Body,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
            }
        } else {
            item(key = "insight_drift_grid") {
                UnifiedInsightMetricGrid(
                    tiles = buildList {
                        driftRows.forEach { row ->
                            add(
                                UnifiedInsightMetricTile(
                                    kind = row.label,
                                    value = row.value,
                                    detail = row.detail,
                                    accent = insightDriftAccent(row.label),
                                ),
                            )
                        }
                        spots.forEachIndexed { index, spot ->
                            val fillLink = uiState.insightFillLinks.getOrNull(index)
                            val tile = UnifiedInsightMetricTile(
                                kind = "盲点",
                                value = spot,
                                detail = "这个周期没有阅读",
                                accent = UnifiedInsightBlindAccent,
                                anchorKey = "insight.blind.$index",
                            )
                            add(
                                if (fillLink == null) {
                                    tile
                                } else {
                                    tile.copy(showTrailingArrow = true, cliId = "settings.profile.insight.fill")
                                },
                            )
                        }
                    },
                    modifier = insightItemMotion(),
                    onTileClick = { index, _ ->
                        val blindIndex = index - driftRows.size
                        val fillLink = uiState.insightFillLinks.getOrNull(blindIndex)
                        if (blindIndex >= 0 && fillLink != null) {
                            viewModel.onFillArticleClick(fillLink)
                        }
                    },
                )
            }
        }
    }
    val graph = uiState.insightRelationGraph
    if (graph != null && !graph.isEmpty()) {
        item(key = "tendency_spacer") {
            UnifiedSectionLabelSpacerItem(modifier = insightItemMotion().fillMaxWidth())
        }
        item(key = "tendency_label") {
            UnifiedSectionLabelItem(
                text = "关注和排斥倾向",
                modifier = insightItemMotion().fillMaxWidth(),
            )
        }
        item(key = "insight_disclosure") {
            UnifiedInsightDisclosureCard(
                clusters = graph.clusters.map { cluster ->
                    UnifiedInsightRelationCluster(topic = cluster.topic, tags = cluster.tags)
                },
                orphanTags = graph.orphanTags,
                topicTagEdges = graph.topicTagEdges.map { edge ->
                    UnifiedInsightRelationEdge(from = edge.from, to = edge.to)
                },
                tagEdges = graph.tagEdges.map { edge ->
                    UnifiedInsightRelationEdge(from = edge.from, to = edge.to)
                },
                niThemes = graph.avoids,
                modifier = insightItemMotion(),
            )
        }
    }
}

internal fun LazyItemScope.insightItemMotion(): Modifier =
    Modifier.animateItem(
        fadeInSpec = ListItemFadeInSpec,
        fadeOutSpec = ListItemFadeOutSpec,
        placementSpec = ListItemPlacementAnimationSpec,
    )
