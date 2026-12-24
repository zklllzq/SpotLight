package com.xmankevin.lightspot.ui.unified

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun UnifiedHabitSummaryCard(
    kicker: String,
    title: String,
    subtitle: String,
    readCount: String,
    depth: String,
    blindSpotCount: String,
    legend: List<UnifiedAuroraLegendItem>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    animateAurora: Boolean = true,
) {
    UnifiedAuroraHabitCard(
        kicker = kicker,
        title = title,
        subtitle = subtitle,
        metrics = listOf(
            UnifiedAuroraMetric(readCount, "本周读过"),
            UnifiedAuroraMetric(depth, "平均深度"),
            UnifiedAuroraMetric(blindSpotCount, "盲点"),
        ),
        modifier = modifier,
        legend = legend,
        onClick = onClick,
        anchorKey = "my_ai_profile",
        layout = UnifiedAuroraHabitLayout.Shelf,
        animateAurora = animateAurora,
    )
}
