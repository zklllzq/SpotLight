package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.util.display.DisplayTextKind

internal val UnifiedInsightWarmAccent = UnifiedAuroraBlobAmber
internal val UnifiedInsightCoolAccent = UnifiedAuroraBlobBlue
val UnifiedInsightBlindAccent = Color(0xFFF472B6)

fun insightDriftAccent(label: String): Color =
    if (label == "在升温") UnifiedInsightWarmAccent else UnifiedInsightCoolAccent

data class UnifiedInsightMetricTile(
    val kind: String,
    val value: String,
    val detail: String,
    val accent: Color,
)

internal fun insightMetricGridColumns(widthDp: Float, count: Int): Int {
    if (count <= 0) return 1
    val maxByWidth = when {
        widthDp >= 720f -> 4
        widthDp >= 520f -> 3
        widthDp >= 300f -> 2
        else -> 1
    }
    return minOf(count, maxByWidth).coerceAtLeast(1)
}

@Composable
fun UnifiedInsightMetricGrid(
    tiles: List<UnifiedInsightMetricTile>,
    modifier: Modifier = Modifier,
) {
    if (tiles.isEmpty()) return
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = insightMetricGridColumns(maxWidth.value, tiles.size)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            tiles.chunked(columns).forEach { rowTiles ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rowTiles.forEach { tile ->
                        UnifiedInsightMetricCard(
                            tile = tile,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedInsightMetricCard(
    tile: UnifiedInsightMetricTile,
    modifier: Modifier = Modifier,
) {
    UnifiedCard(
        onClick = {},
        modifier = modifier,
        groupPosition = UnifiedCardGroupPosition.Single,
        animateContentSize = false,
        fillIncomingHeight = true,
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(tile.accent),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Top,
            ) {
                DisplayText(
                    text = tile.kind,
                    kind = DisplayTextKind.Tag,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DisplayText(
                    text = tile.value,
                    kind = DisplayTextKind.Title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tile.accent,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (tile.detail.isNotBlank()) {
                    DisplayText(
                        text = tile.detail,
                        kind = DisplayTextKind.Description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun UnifiedInsightSignalCard(
    kind: String,
    title: String,
    detail: String,
    accent: Color,
    modifier: Modifier = Modifier,
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single,
    anchorKey: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    UnifiedCard(
        onClick = {},
        modifier = modifier.fillMaxWidth(),
        groupPosition = groupPosition,
        anchorKey = anchorKey,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent),
            )
            Column(modifier = Modifier.weight(1f)) {
                DisplayText(
                    text = kind,
                    kind = DisplayTextKind.Tag,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                )
                DisplayText(
                    text = title,
                    kind = DisplayTextKind.Body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 2.dp),
                )
                DisplayText(
                    text = detail,
                    kind = DisplayTextKind.Description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            trailing?.invoke()
        }
    }
}
