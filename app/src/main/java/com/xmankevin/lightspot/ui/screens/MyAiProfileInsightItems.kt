package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightPeriod
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.ListItemFadeInSpec
import com.xmankevin.lightspot.ui.unified.ListItemFadeOutSpec
import com.xmankevin.lightspot.ui.unified.ListItemPlacementAnimationSpec
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedInsightTopicBar
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedInsightMetricGrid
import com.xmankevin.lightspot.ui.unified.UnifiedInsightMetricTile
import com.xmankevin.lightspot.ui.unified.UnifiedInsightBlindAccent
import com.xmankevin.lightspot.ui.unified.UnifiedInsightSignalCard
import com.xmankevin.lightspot.ui.unified.insightDriftAccent
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelItem
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelSpacerItem
import com.xmankevin.lightspot.ui.unified.UnifiedSelectableLargeTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagFlow
import com.xmankevin.lightspot.ui.unified.UnifiedTipBanner
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeClipEscapeHost
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

/** 独立统一卡片之间的间距，与设置页独立卡一致。 */
private val InsightIndependentCardGap = 12.dp

internal fun LazyListScope.myAiProfileInsightItems(
    uiState: MyAiProfileUiState,
    viewModel: MyAiProfileViewModel,
) {
    val periodKey = uiState.selectedInsightPeriod.name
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
    item(key = "insight_period_spacer") {
        UnifiedSectionLabelSpacerItem(modifier = insightItemMotion().fillMaxWidth())
    }
    item(key = "insight_period_label") {
        UnifiedSectionLabelItem(
            text = "阅读洞察",
            modifier = insightItemMotion().fillMaxWidth(),
        )
    }
    val visiblePeriods = uiState.availableInsightPeriods
    if (visiblePeriods.size > 1) {
        item(key = "insight_period_tabs") {
            UnifiedInteractiveChromeClipEscapeHost(
                modifier = insightItemMotion().fillMaxWidth(),
            ) {
                UnifiedTagFlow {
                    if (ReadingInsightPeriod.THIS_WEEK in visiblePeriods) {
                        UnifiedSelectableLargeTag(
                            text = "本周",
                            selected = uiState.selectedInsightPeriod == ReadingInsightPeriod.THIS_WEEK,
                            onClick = { viewModel.selectInsightPeriod(ReadingInsightPeriod.THIS_WEEK) },
                            cliId = "settings.profile.insight.this_week",
                        )
                    }
                    if (ReadingInsightPeriod.LAST_WEEK in visiblePeriods) {
                        UnifiedSelectableLargeTag(
                            text = "上周",
                            selected = uiState.selectedInsightPeriod == ReadingInsightPeriod.LAST_WEEK,
                            onClick = { viewModel.selectInsightPeriod(ReadingInsightPeriod.LAST_WEEK) },
                            cliId = "settings.profile.insight.last_week",
                        )
                    }
                    if (ReadingInsightPeriod.LAST_30_DAYS in visiblePeriods) {
                        UnifiedSelectableLargeTag(
                            text = "近 30 天",
                            selected = uiState.selectedInsightPeriod == ReadingInsightPeriod.LAST_30_DAYS,
                            onClick = { viewModel.selectInsightPeriod(ReadingInsightPeriod.LAST_30_DAYS) },
                            cliId = "settings.profile.insight.last_30_days",
                        )
                    }
                }
            }
        }
        item(key = "insight_period_gap") {
            Spacer(
                modifier = insightItemMotion()
                    .fillMaxWidth()
                    .height(InsightIndependentCardGap),
            )
        }
    } else {
        item(key = "insight_period_gap") {
            Spacer(
                modifier = insightItemMotion()
                    .fillMaxWidth()
                    .height(InsightIndependentCardGap),
            )
        }
    }
    val showTopicBars = uiState.insightEmptyLabel == null && uiState.insightTopicShares.isNotEmpty()
    item(key = "insight_period_card_$periodKey") {
        UnifiedCard(
            onClick = {},
            modifier = insightItemMotion().fillMaxWidth(),
            groupPosition = if (showTopicBars) {
                UnifiedCardGroupPosition.First
            } else {
                UnifiedCardGroupPosition.Single
            },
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        InsightBigNumber("${uiState.insightReadCount}", "读过")
                        InsightBigNumber(
                            "${"%.0f".format(uiState.insightAverageDepth * 100)}%",
                            "平均深度",
                        )
                        InsightBigNumber("${uiState.insightBlindSpots.size}", "盲点")
                    }
                }
            }
        }
    }
    if (showTopicBars) {
        item(key = "insight_topic_bars_$periodKey") {
            UnifiedCard(
                onClick = {},
                modifier = insightItemMotion().fillMaxWidth(),
                groupPosition = UnifiedCardGroupPosition.Last,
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
        item(key = "insight_drift_gap_$periodKey") {
            Spacer(
                modifier = insightItemMotion()
                    .fillMaxWidth()
                    .height(InsightIndependentCardGap),
            )
        }
        val driftRows = uiState.insightDriftRows
        val spots = uiState.insightBlindSpots
        if (driftRows.isEmpty() && spots.isEmpty()) {
            item(key = "insight_drift_empty_$periodKey") {
                UnifiedCard(
                    onClick = {},
                    modifier = insightItemMotion().fillMaxWidth(),
                    groupPosition = UnifiedCardGroupPosition.Single,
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
            if (driftRows.isNotEmpty()) {
                item(key = "insight_drift_grid_$periodKey") {
                    UnifiedInsightMetricGrid(
                        tiles = driftRows.map { row ->
                            UnifiedInsightMetricTile(
                                kind = row.label,
                                value = row.value,
                                detail = row.detail,
                                accent = insightDriftAccent(row.label),
                            )
                        },
                        modifier = insightItemMotion(),
                    )
                }
            }
            if (driftRows.isNotEmpty() && spots.isNotEmpty()) {
                item(key = "insight_drift_blind_gap_$periodKey") {
                    Spacer(
                        modifier = insightItemMotion()
                            .fillMaxWidth()
                            .height(InsightIndependentCardGap),
                    )
                }
            }
            spots.forEachIndexed { index, spot ->
                item(key = "insight.blind.$periodKey.$index") {
                    UnifiedInsightSignalCard(
                        kind = "盲点",
                        title = spot,
                        detail = "这个周期的阅读还没覆盖到这里",
                        accent = UnifiedInsightBlindAccent,
                        groupPosition = insightGroupPosition(index, spots.size),
                        modifier = insightItemMotion(),
                        trailing = {
                            val fillLink = uiState.insightFillLinks.getOrNull(index)
                            if (fillLink != null) {
                                UnifiedCapsuleButton(
                                    onClick = { viewModel.onFillArticleClick(fillLink) },
                                    text = "补一篇",
                                    icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    cliId = "settings.profile.insight.fill",
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun insightGroupPosition(index: Int, total: Int): UnifiedCardGroupPosition = when {
    total <= 1 -> UnifiedCardGroupPosition.Single
    index == 0 -> UnifiedCardGroupPosition.First
    index == total - 1 -> UnifiedCardGroupPosition.Last
    else -> UnifiedCardGroupPosition.Middle
}

private fun LazyItemScope.insightItemMotion(): Modifier =
    Modifier.animateItem(
        fadeInSpec = ListItemFadeInSpec,
        fadeOutSpec = ListItemFadeOutSpec,
        placementSpec = ListItemPlacementAnimationSpec,
    )

@Composable
private fun InsightBigNumber(value: String, label: String) {
    Column {
        DisplayText(
            text = value,
            kind = DisplayTextKind.Title,
            style = MaterialTheme.typography.headlineSmall,
        )
        DisplayText(
            text = label,
            kind = DisplayTextKind.Description,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
